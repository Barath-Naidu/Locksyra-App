import React, { useEffect, useState } from 'react';
import { Download, FileWarning, Loader2 } from 'lucide-react';
import { apiClient } from '@/api/client';
import { Modal } from '@/components/ui/Modal';
import { Button } from '@/components/ui/Button';
import { extractApiError } from '@/lib/utils';

interface PreviewModalProps {
  open: boolean;
  onClose: () => void;
  documentId?: number | null;
  publicToken?: string | null;
  filename: string;
  extension: string;
  mimeType: string;
  canDownload?: boolean;
  onDownload?: () => void;
}

export const PreviewModal: React.FC<PreviewModalProps> = ({
  open,
  onClose,
  documentId,
  publicToken,
  filename,
  extension,
  mimeType,
  canDownload = true,
  onDownload,
}) => {
  const [blobUrl, setBlobUrl] = useState<string | null>(null);
  const [textContent, setTextContent] = useState<string | null>(null);
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    if (!open || (!documentId && !publicToken)) return;

    let active = true;
    let createdUrl: string | null = null;

    const loadPreview = async () => {
      setLoading(true);
      setError(null);
      setBlobUrl(null);
      setTextContent(null);

      try {
        const endpoint = publicToken
          ? `/shares/public/${publicToken}/preview`
          : `/documents/${documentId}/preview`;
        const { data } = await apiClient.get(endpoint, { responseType: 'blob' });
        if (!active) return;

        const blob = new Blob([data], { type: mimeType });
        if (extension.toLowerCase() === 'txt') {
          const text = await blob.text();
          if (active) setTextContent(text);
        } else {
          createdUrl = URL.createObjectURL(blob);
          setBlobUrl(createdUrl);
        }
      } catch (err) {
        if (active) setError(extractApiError(err, 'Preview could not be loaded.'));
      } finally {
        if (active) setLoading(false);
      }
    };

    loadPreview();

    return () => {
      active = false;
      if (createdUrl) URL.revokeObjectURL(createdUrl);
    };
  }, [open, documentId, publicToken, mimeType, extension]);

  const ext = extension.toLowerCase();

  return (
    <Modal open={open} onClose={onClose} title={filename} size="xl">
      <div className="space-y-4">
        {loading && (
          <div className="flex h-80 flex-col items-center justify-center gap-2 text-slate-500">
            <Loader2 className="h-7 w-7 animate-spin text-blue-600" />
            <p className="text-sm">Decrypting & loading secure preview...</p>
          </div>
        )}

        {!loading && error && (
          <div className="flex h-72 flex-col items-center justify-center gap-3 rounded-xl border border-slate-200 bg-slate-50 p-6 text-center">
            <FileWarning className="h-10 w-10 text-amber-500" />
            <p className="text-sm font-medium text-slate-800">{error}</p>
            {canDownload && onDownload && (
              <Button variant="outline" onClick={onDownload}>
                <Download className="h-4 w-4" />
                Download File Instead
              </Button>
            )}
          </div>
        )}

        {!loading && !error && textContent !== null && (
          <pre className="max-h-[65vh] overflow-auto rounded-xl border border-slate-200 bg-slate-950 p-5 font-mono text-xs leading-relaxed text-slate-100">
            {textContent}
          </pre>
        )}

        {!loading && !error && blobUrl && ext === 'pdf' && (
          <iframe
            src={blobUrl}
            title={filename}
            className="h-[68vh] w-full rounded-xl border border-slate-200 bg-slate-100"
          />
        )}

        {!loading && !error && blobUrl && (ext === 'png' || ext === 'jpg' || ext === 'jpeg') && (
          <div className="flex max-h-[68vh] items-center justify-center overflow-auto rounded-xl border border-slate-200 bg-slate-900/5 p-4">
            <img src={blobUrl} alt={filename} className="max-h-[62vh] rounded-lg object-contain shadow-sm" />
          </div>
        )}

        <div className="flex justify-end gap-2">
          {canDownload && onDownload && (
            <Button variant="accent" onClick={onDownload}>
              <Download className="h-4 w-4" />
              Download
            </Button>
          )}
          <Button variant="outline" onClick={onClose}>
            Close
          </Button>
        </div>
      </div>
    </Modal>
  );
};
