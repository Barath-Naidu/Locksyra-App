import React, { useCallback, useEffect, useState } from 'react';
import { Copy, Download, Eye, Share2, Trash2, Check, Lock } from 'lucide-react';
import { apiClient } from '@/api/client';
import { AppShell } from '@/components/AppShell';
import { Card } from '@/components/ui/Card';
import { Button } from '@/components/ui/Button';
import { Badge } from '@/components/ui/Badge';
import { Modal } from '@/components/ui/Modal';
import { Skeleton } from '@/components/ui/Skeleton';
import { FileTypeIcon } from '@/components/FileTypeIcon';
import { PreviewModal } from '@/components/PreviewModal';
import { usePageTitle } from '@/lib/usePageTitle';
import { useToast } from '@/context/ToastContext';
import { extractApiError, formatBytes, formatDateTime } from '@/lib/utils';
import type { ShareItem } from '@/types/api';

export const SharedPage: React.FC = () => {
  usePageTitle('Shared Documents');
  const { toast } = useToast();
  const [tab, setTab] = useState<'received' | 'sent'>('received');
  const [received, setReceived] = useState<ShareItem[]>([]);
  const [sent, setSent] = useState<ShareItem[]>([]);
  const [loading, setLoading] = useState(true);
  const [copiedId, setCopiedId] = useState<number | null>(null);
  const [previewItem, setPreviewItem] = useState<ShareItem | null>(null);
  const [revokeTarget, setRevokeTarget] = useState<ShareItem | null>(null);
  const [revoking, setRevoking] = useState(false);

  const loadShares = useCallback(async () => {
    setLoading(true);
    try {
      const [recRes, sentRes] = await Promise.all([
        apiClient.get<ShareItem[]>('/shares/received'),
        apiClient.get<ShareItem[]>('/shares/sent'),
      ]);
      setReceived(recRes.data);
      setSent(sentRes.data);
    } catch (err) {
      toast(extractApiError(err, 'Failed to load shared documents'), { variant: 'error' });
    } finally {
      setLoading(false);
    }
  }, [toast]);

  useEffect(() => {
    loadShares();
  }, [loadShares]);

  const handleDownloadShared = async (share: ShareItem) => {
    try {
      const res = await apiClient.get(`/documents/${share.documentId}/download`, {
        responseType: 'blob',
      });
      const url = URL.createObjectURL(new Blob([res.data], { type: share.documentMimeType }));
      const a = document.createElement('a');
      a.href = url;
      a.download = share.documentName;
      document.body.appendChild(a);
      a.click();
      a.remove();
      URL.revokeObjectURL(url);
    } catch (err) {
      toast(extractApiError(err, 'Download not permitted or failed'), { variant: 'error' });
    }
  };

  const handleRevokeConfirm = async () => {
    if (!revokeTarget) return;
    setRevoking(true);
    try {
      await apiClient.delete(`/shares/${revokeTarget.id}`);
      toast('Share revoked', { variant: 'info' });
      setRevokeTarget(null);
      await loadShares();
    } catch (err) {
      toast(extractApiError(err, 'Could not revoke share'), { variant: 'error' });
    } finally {
      setRevoking(false);
    }
  };

  const handleCopyLink = async (share: ShareItem) => {
    if (!share.shareToken) return;
    await navigator.clipboard.writeText(`${window.location.origin}/share/${share.shareToken}`);
    setCopiedId(share.id);
    toast('Link copied to clipboard', { variant: 'success' });
    window.setTimeout(() => setCopiedId(null), 1800);
  };

  const items = tab === 'received' ? received : sent;

  return (
    <AppShell>
      <div className="space-y-6">
        <div>
          <h1 className="text-2xl font-bold tracking-tight text-slate-900">Shared Documents</h1>
          <p className="mt-1 text-sm text-slate-500">
            Manage documents shared with you and track expiring links or access you granted.
          </p>
        </div>

        <div className="inline-flex rounded-xl bg-slate-200/70 p-1">
          <button
            type="button"
            onClick={() => setTab('received')}
            className={`rounded-lg px-4 py-2 text-sm font-medium transition-all ${
              tab === 'received' ? 'bg-white text-slate-900 shadow-xs' : 'text-slate-600 hover:text-slate-900'
            }`}
          >
            Shared With Me ({received.length})
          </button>
          <button
            type="button"
            onClick={() => setTab('sent')}
            className={`rounded-lg px-4 py-2 text-sm font-medium transition-all ${
              tab === 'sent' ? 'bg-white text-slate-900 shadow-xs' : 'text-slate-600 hover:text-slate-900'
            }`}
          >
            Shared By Me ({sent.length})
          </button>
        </div>

        <Card className="overflow-hidden">
          {loading ? (
            <div className="space-y-3 p-5">
              <Skeleton className="h-14 w-full" />
              <Skeleton className="h-14 w-full" />
            </div>
          ) : items.length === 0 ? (
            <div className="flex flex-col items-center justify-center px-6 py-14 text-center">
              <Share2 className="h-10 w-10 text-slate-300" />
              <p className="mt-3 text-sm font-medium text-slate-800">
                {tab === 'received' ? 'No documents have been shared with you yet' : 'You have not shared any documents yet'}
              </p>
            </div>
          ) : (
            <div className="divide-y divide-slate-100">
              {items.map((share) => (
                <div
                  key={share.id}
                  className="flex flex-wrap items-center justify-between gap-4 px-5 py-4 hover:bg-slate-50/70"
                >
                  <div className="flex min-w-0 items-center gap-3">
                    <FileTypeIcon extension={share.documentExtension} />
                    <div className="min-w-0">
                      <div className="flex flex-wrap items-center gap-2">
                        <p className="truncate text-sm font-semibold text-slate-900">
                          {share.documentName}
                        </p>
                        <Badge variant={share.permission === 'DOWNLOAD' ? 'info' : 'default'}>
                          <Lock className="h-3 w-3" />
                          {share.permission === 'DOWNLOAD' ? 'View & Download' : 'View Only'}
                        </Badge>
                        {share.revoked && <Badge variant="danger">Revoked</Badge>}
                        {!share.revoked && share.expired && <Badge variant="warning">Expired</Badge>}
                      </div>
                      <p className="mt-0.5 text-xs text-slate-500">
                        {formatBytes(share.documentSizeBytes)} ·{' '}
                        {tab === 'received'
                          ? `Shared by ${share.sharedByName} (${share.sharedByEmail})`
                          : share.shareType === 'USER'
                          ? `Shared with ${share.sharedWithEmail}`
                          : `Expiring link · ${share.accessCount} views`}
                        {share.expiresAt ? ` · Expires ${formatDateTime(share.expiresAt)}` : ''}
                      </p>
                    </div>
                  </div>

                  <div className="flex items-center gap-2">
                    {tab === 'received' ? (
                      <>
                        <Button
                          variant="outline"
                          size="sm"
                          onClick={() => setPreviewItem(share)}
                        >
                          <Eye className="h-3.5 w-3.5" />
                          Preview
                        </Button>
                        {share.permission === 'DOWNLOAD' && (
                          <Button
                            variant="accent"
                            size="sm"
                            onClick={() => handleDownloadShared(share)}
                          >
                            <Download className="h-3.5 w-3.5" />
                            Download
                          </Button>
                        )}
                      </>
                    ) : (
                      <>
                        {share.shareType === 'LINK' && share.active && share.shareToken && (
                          <Button
                            variant="outline"
                            size="sm"
                            onClick={() => handleCopyLink(share)}
                          >
                            {copiedId === share.id ? (
                              <Check className="h-3.5 w-3.5 text-emerald-600" />
                            ) : (
                              <Copy className="h-3.5 w-3.5" />
                            )}
                            Copy Link
                          </Button>
                        )}
                        {share.active && (
                          <Button
                            variant="ghost"
                            size="sm"
                            className="text-rose-600 hover:bg-rose-50 hover:text-rose-700"
                            onClick={() => setRevokeTarget(share)}
                          >
                            <Trash2 className="h-3.5 w-3.5" />
                            Revoke
                          </Button>
                        )}
                      </>
                    )}
                  </div>
                </div>
              ))}
            </div>
          )}
        </Card>
      </div>

      {previewItem && (
        <PreviewModal
          open={!!previewItem}
          onClose={() => setPreviewItem(null)}
          documentId={previewItem.documentId}
          filename={previewItem.documentName}
          extension={previewItem.documentExtension}
          mimeType={previewItem.documentMimeType}
          canDownload={previewItem.permission === 'DOWNLOAD'}
          onDownload={() => handleDownloadShared(previewItem)}
        />
      )}

      <Modal
        open={!!revokeTarget}
        onClose={() => setRevokeTarget(null)}
        title="Revoke Share Access"
        description="The recipient or link holder will immediately lose access to this document."
        size="sm"
      >
        <div className="space-y-4">
          <p className="text-sm text-slate-700">
            Revoke sharing for <strong>{revokeTarget?.documentName}</strong>?
          </p>
          <div className="flex justify-end gap-2">
            <Button type="button" variant="outline" onClick={() => setRevokeTarget(null)}>
              Cancel
            </Button>
            <Button type="button" variant="danger" loading={revoking} onClick={handleRevokeConfirm}>
              Revoke Access
            </Button>
          </div>
        </div>
      </Modal>
    </AppShell>
  );
};
