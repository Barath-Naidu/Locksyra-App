import React, { useEffect, useState } from 'react';
import { Copy, Check, ShieldCheck } from 'lucide-react';
import { apiClient } from '@/api/client';
import { Modal } from '@/components/ui/Modal';
import { Badge } from '@/components/ui/Badge';
import { formatBytes, formatDateTime } from '@/lib/utils';
import type { ActivityItem, DocumentItem } from '@/types/api';

interface DocumentDetailsDrawerProps {
  open: boolean;
  onClose: () => void;
  document: DocumentItem | null;
}

export const DocumentDetailsDrawer: React.FC<DocumentDetailsDrawerProps> = ({
  open,
  onClose,
  document,
}) => {
  const [activity, setActivity] = useState<ActivityItem[]>([]);
  const [copiedHash, setCopiedHash] = useState(false);

  useEffect(() => {
    if (!open || !document) return;
    apiClient
      .get<ActivityItem[]>(`/documents/${document.id}/activity`)
      .then((res) => setActivity(res.data))
      .catch(() => setActivity([]));
  }, [open, document]);

  if (!document) return null;

  const copyChecksum = async () => {
    await navigator.clipboard.writeText(document.sha256Checksum);
    setCopiedHash(true);
    window.setTimeout(() => setCopiedHash(false), 1800);
  };

  return (
    <Modal open={open} onClose={onClose} title="Document Details" size="lg">
      <div className="space-y-6">
        <div className="grid gap-4 rounded-xl border border-slate-200 bg-slate-50/60 p-4 sm:grid-cols-2">
          <div>
            <p className="text-xs font-medium uppercase tracking-wider text-slate-500">Display Name</p>
            <p className="mt-1 text-sm font-semibold text-slate-900 break-all">{document.displayName}</p>
          </div>
          <div>
            <p className="text-xs font-medium uppercase tracking-wider text-slate-500">Folder</p>
            <p className="mt-1 text-sm text-slate-800">{document.folderName || 'Root Vault'}</p>
          </div>
          <div>
            <p className="text-xs font-medium uppercase tracking-wider text-slate-500">Format & MIME</p>
            <p className="mt-1 text-sm text-slate-800">
              .{document.extension.toUpperCase()} ({document.mimeType})
            </p>
          </div>
          <div>
            <p className="text-xs font-medium uppercase tracking-wider text-slate-500">Size & Storage</p>
            <p className="mt-1 flex items-center gap-2 text-sm text-slate-800">
              {formatBytes(document.sizeBytes)}
              <Badge variant="info">{document.storageProvider}</Badge>
            </p>
          </div>
          <div>
            <p className="text-xs font-medium uppercase tracking-wider text-slate-500">Uploaded</p>
            <p className="mt-1 text-sm text-slate-800">{formatDateTime(document.createdAt)}</p>
          </div>
          <div>
            <p className="text-xs font-medium uppercase tracking-wider text-slate-500">Last Updated</p>
            <p className="mt-1 text-sm text-slate-800">{formatDateTime(document.updatedAt)}</p>
          </div>
        </div>

        <div className="rounded-xl border border-slate-200 p-4">
          <div className="flex items-center justify-between">
            <span className="flex items-center gap-1.5 text-xs font-semibold uppercase tracking-wider text-slate-600">
              <ShieldCheck className="h-4 w-4 text-emerald-600" />
              SHA-256 Integrity Checksum
            </span>
            <button
              type="button"
              onClick={copyChecksum}
              className="inline-flex items-center gap-1 text-xs font-medium text-blue-600 hover:text-blue-700"
            >
              {copiedHash ? <Check className="h-3.5 w-3.5" /> : <Copy className="h-3.5 w-3.5" />}
              {copiedHash ? 'Copied' : 'Copy'}
            </button>
          </div>
          <p className="mt-2 break-all rounded-lg bg-slate-100 p-2.5 font-mono text-xs text-slate-700">
            {document.sha256Checksum}
          </p>
        </div>

        {document.description && (
          <div>
            <h4 className="text-xs font-semibold uppercase tracking-wider text-slate-500">Description</h4>
            <p className="mt-1 text-sm text-slate-700">{document.description}</p>
          </div>
        )}

        <div>
          <h4 className="mb-2 text-xs font-semibold uppercase tracking-wider text-slate-500">
            Document Activity History
          </h4>
          {activity.length === 0 ? (
            <p className="text-sm text-slate-500">No recorded events yet.</p>
          ) : (
            <div className="max-h-52 space-y-2 overflow-y-auto pr-1">
              {activity.map((item) => (
                <div key={item.id} className="flex items-start justify-between gap-3 rounded-lg border border-slate-100 bg-slate-50 px-3 py-2 text-xs">
                  <div>
                    <span className="font-semibold text-slate-800">{item.action.replace(/_/g, ' ')}</span>
                    {item.details && <p className="text-slate-500">{item.details}</p>}
                  </div>
                  <span className="shrink-0 text-slate-400">{formatDateTime(item.createdAt)}</span>
                </div>
              ))}
            </div>
          )}
        </div>
      </div>
    </Modal>
  );
};
