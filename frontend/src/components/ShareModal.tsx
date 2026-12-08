import React, { useCallback, useEffect, useState } from 'react';
import { Copy, Link2, Trash2, UserPlus, Check } from 'lucide-react';
import { apiClient } from '@/api/client';
import { Modal } from '@/components/ui/Modal';
import { Button } from '@/components/ui/Button';
import { Input } from '@/components/ui/Input';
import { Badge } from '@/components/ui/Badge';
import { useToast } from '@/context/ToastContext';
import { extractApiError, formatDateTime } from '@/lib/utils';
import type { DocumentItem, ShareItem, SharePermission } from '@/types/api';

interface ShareModalProps {
  open: boolean;
  onClose: () => void;
  document: DocumentItem | null;
}

export const ShareModal: React.FC<ShareModalProps> = ({ open, onClose, document }) => {
  const { toast } = useToast();
  const [tab, setTab] = useState<'user' | 'link'>('user');
  const [recipientEmail, setRecipientEmail] = useState('');
  const [permission, setPermission] = useState<SharePermission>('VIEW');
  const [expiresInHours, setExpiresInHours] = useState<string>('168');
  const [submitting, setSubmitting] = useState(false);
  const [shares, setShares] = useState<ShareItem[]>([]);
  const [loadingShares, setLoadingShares] = useState(false);
  const [copiedId, setCopiedId] = useState<number | null>(null);

  const loadShares = useCallback(async () => {
    if (!document) return;
    setLoadingShares(true);
    try {
      const { data } = await apiClient.get<ShareItem[]>(`/shares/document/${document.id}`);
      setShares(data);
    } catch {
      setShares([]);
    } finally {
      setLoadingShares(false);
    }
  }, [document]);

  useEffect(() => {
    if (open && document) {
      loadShares();
    }
  }, [open, document, loadShares]);

  const handleShareUser = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!document) return;
    setSubmitting(true);
    try {
      await apiClient.post('/shares/user', {
        documentId: document.id,
        recipientEmail: recipientEmail.trim(),
        permission,
        expiresInHours: expiresInHours ? Number(expiresInHours) : null,
      });
      toast('Document shared with user', { variant: 'success' });
      setRecipientEmail('');
      await loadShares();
    } catch (err) {
      toast(extractApiError(err, 'Failed to share document'), { variant: 'error' });
    } finally {
      setSubmitting(false);
    }
  };

  const handleCreateLink = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!document) return;
    setSubmitting(true);
    try {
      const { data } = await apiClient.post<ShareItem>('/shares/link', {
        documentId: document.id,
        permission,
        expiresInHours: expiresInHours ? Number(expiresInHours) : 168,
      });
      if (data.shareToken) {
        const shareUrl = `${window.location.origin}/share/${data.shareToken}`;
        await navigator.clipboard?.writeText(shareUrl).catch(() => {});
      }
      toast('Expiring share link created & copied', { variant: 'success' });
      await loadShares();
    } catch (err) {
      toast(extractApiError(err, 'Failed to create share link'), { variant: 'error' });
    } finally {
      setSubmitting(false);
    }
  };

  const handleRevoke = async (shareId: number) => {
    try {
      await apiClient.delete(`/shares/${shareId}`);
      toast('Share access revoked', { variant: 'info' });
      await loadShares();
    } catch (err) {
      toast(extractApiError(err, 'Could not revoke share'), { variant: 'error' });
    }
  };

  const copyShareUrl = async (share: ShareItem) => {
    if (!share.shareToken) return;
    const url = `${window.location.origin}/share/${share.shareToken}`;
    await navigator.clipboard.writeText(url);
    setCopiedId(share.id);
    toast('Share link copied to clipboard', { variant: 'success' });
    window.setTimeout(() => setCopiedId(null), 2000);
  };

  if (!document) return null;

  return (
    <Modal
      open={open}
      onClose={onClose}
      title={`Share "${document.displayName}"`}
      description="Grant controlled view or download permissions with optional expiration."
      size="lg"
    >
      <div className="space-y-6">
        <div className="flex gap-2 rounded-xl bg-slate-100 p-1">
          <button
            type="button"
            onClick={() => setTab('user')}
            className={`flex flex-1 items-center justify-center gap-2 rounded-lg py-2 text-sm font-medium transition-all ${
              tab === 'user' ? 'bg-white text-slate-900 shadow-xs' : 'text-slate-600 hover:text-slate-900'
            }`}
          >
            <UserPlus className="h-4 w-4" />
            Share with Registered User
          </button>
          <button
            type="button"
            onClick={() => setTab('link')}
            className={`flex flex-1 items-center justify-center gap-2 rounded-lg py-2 text-sm font-medium transition-all ${
              tab === 'link' ? 'bg-white text-slate-900 shadow-xs' : 'text-slate-600 hover:text-slate-900'
            }`}
          >
            <Link2 className="h-4 w-4" />
            Create Expiring Link
          </button>
        </div>

        <form onSubmit={tab === 'user' ? handleShareUser : handleCreateLink} className="space-y-4">
          {tab === 'user' && (
            <Input
              label="Recipient Email"
              type="email"
              required
              value={recipientEmail}
              onChange={(e) => setRecipientEmail(e.target.value)}
              placeholder="colleague@company.com"
            />
          )}

          <div className="grid gap-4 sm:grid-cols-2">
            <div className="space-y-1.5">
              <label className="block text-sm font-medium text-slate-700">Permission</label>
              <select
                value={permission}
                onChange={(e) => setPermission(e.target.value as SharePermission)}
                className="h-10 w-full rounded-lg border border-slate-200 bg-white px-3 text-sm text-slate-900 focus:border-blue-600 focus:outline-none"
              >
                <option value="VIEW">View Only (Read-Only)</option>
                <option value="DOWNLOAD">View & Download</option>
              </select>
            </div>
            <div className="space-y-1.5">
              <label className="block text-sm font-medium text-slate-700">Expiration</label>
              <select
                value={expiresInHours}
                onChange={(e) => setExpiresInHours(e.target.value)}
                className="h-10 w-full rounded-lg border border-slate-200 bg-white px-3 text-sm text-slate-900 focus:border-blue-600 focus:outline-none"
              >
                <option value="1">1 hour</option>
                <option value="24">24 hours</option>
                <option value="168">7 days</option>
                <option value="720">30 days</option>
                {tab === 'user' && <option value="">No expiration</option>}
              </select>
            </div>
          </div>

          <Button type="submit" variant="accent" loading={submitting} className="w-full">
            {tab === 'user' ? 'Grant User Access' : 'Generate Secure Link'}
          </Button>
        </form>

        <div className="border-t border-slate-100 pt-4">
          <h4 className="mb-3 text-xs font-semibold uppercase tracking-wider text-slate-500">
            Active Shares ({shares.length})
          </h4>
          {loadingShares ? (
            <p className="text-sm text-slate-500">Loading shares...</p>
          ) : shares.length === 0 ? (
            <p className="rounded-lg bg-slate-50 p-3 text-center text-sm text-slate-500">
              This document is completely private and has no active shares.
            </p>
          ) : (
            <div className="space-y-2">
              {shares.map((share) => (
                <div
                  key={share.id}
                  className="flex flex-wrap items-center justify-between gap-2 rounded-xl border border-slate-200 p-3"
                >
                  <div className="min-w-0">
                    <div className="flex items-center gap-2">
                      <span className="truncate text-sm font-medium text-slate-900">
                        {share.shareType === 'USER'
                          ? share.sharedWithEmail
                          : 'Secure Expiring Link'}
                      </span>
                      <Badge variant={share.permission === 'DOWNLOAD' ? 'info' : 'default'}>
                        {share.permission === 'DOWNLOAD' ? 'Download' : 'View Only'}
                      </Badge>
                      {share.expired && <Badge variant="danger">Expired</Badge>}
                    </div>
                    <p className="mt-0.5 text-xs text-slate-500">
                      {share.expiresAt ? `Expires ${formatDateTime(share.expiresAt)}` : 'Never expires'}
                      {share.shareType === 'LINK' && ` · ${share.accessCount} views`}
                    </p>
                  </div>
                  <div className="flex items-center gap-1.5">
                    {share.shareType === 'LINK' && share.shareToken && (
                      <Button
                        type="button"
                        size="sm"
                        variant="outline"
                        onClick={() => copyShareUrl(share)}
                      >
                        {copiedId === share.id ? (
                          <Check className="h-3.5 w-3.5 text-emerald-600" />
                        ) : (
                          <Copy className="h-3.5 w-3.5" />
                        )}
                        Copy
                      </Button>
                    )}
                    <Button
                      type="button"
                      size="sm"
                      variant="ghost"
                      className="text-rose-600 hover:bg-rose-50 hover:text-rose-700"
                      onClick={() => handleRevoke(share.id)}
                    >
                      <Trash2 className="h-3.5 w-3.5" />
                      Revoke
                    </Button>
                  </div>
                </div>
              ))}
            </div>
          )}
        </div>
      </div>
    </Modal>
  );
};
