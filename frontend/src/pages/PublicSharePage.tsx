import React, { useEffect, useState } from 'react';
import { Link, useParams } from 'react-router-dom';
import { Download, Eye, Lock, AlertTriangle, Loader2 } from 'lucide-react';
import { apiClient } from '@/api/client';
import { Button } from '@/components/ui/Button';
import { Badge } from '@/components/ui/Badge';
import { LocksyraLogo } from '@/components/LocksyraLogo';
import { FileTypeIcon } from '@/components/FileTypeIcon';
import { PreviewModal } from '@/components/PreviewModal';
import { usePageTitle } from '@/lib/usePageTitle';
import { extractApiError, formatBytes, formatDateTime } from '@/lib/utils';
import type { PublicShareInfo } from '@/types/api';

export const PublicSharePage: React.FC = () => {
  usePageTitle('Shared Document');
  const { token } = useParams<{ token: string }>();
  const [info, setInfo] = useState<PublicShareInfo | null>(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);
  const [previewOpen, setPreviewOpen] = useState(false);

  useEffect(() => {
    if (!token) return;
    setLoading(true);
    apiClient
      .get<PublicShareInfo>(`/shares/public/${token}`)
      .then((res) => setInfo(res.data))
      .catch((err) => setError(extractApiError(err, 'Share link is invalid or expired.')))
      .finally(() => setLoading(false));
  }, [token]);

  const handleDownload = async () => {
    if (!token || !info) return;
    try {
      const { data } = await apiClient.get(`/shares/public/${token}/download`, { responseType: 'blob' });
      const url = URL.createObjectURL(new Blob([data], { type: info.mimeType }));
      const a = document.createElement('a');
      a.href = url;
      a.download = info.documentName;
      document.body.appendChild(a);
      a.click();
      a.remove();
      URL.revokeObjectURL(url);
    } catch (err) {
      setError(extractApiError(err, 'Download failed.'));
    }
  };

  return (
    <div className="flex min-h-screen flex-col items-center justify-center bg-slate-50 px-4 py-12">
      <div className="mb-6 flex items-center gap-3">
        <LocksyraLogo />
        <span className="text-sm font-medium text-slate-500">Shared Document</span>
      </div>

      <div className="w-full max-w-lg rounded-2xl border border-slate-200 bg-white p-6 shadow-sm sm:p-8">
        {loading && (
          <div className="flex flex-col items-center py-10 text-slate-500">
            <Loader2 className="h-7 w-7 animate-spin text-blue-600" />
            <p className="mt-2 text-sm">Verifying secure share token...</p>
          </div>
        )}

        {!loading && error && (
          <div className="space-y-4 py-6 text-center">
            <AlertTriangle className="mx-auto h-10 w-10 text-amber-500" />
            <h1 className="text-lg font-semibold text-slate-900">Access Unavailable</h1>
            <p className="text-sm text-slate-600">{error}</p>
            <Link to="/" className="inline-block pt-2">
              <Button variant="outline">Go to Home</Button>
            </Link>
          </div>
        )}

        {!loading && info && (
          <div className="space-y-6">
            <div className="flex items-start gap-4">
              <FileTypeIcon extension={info.extension} className="h-12 w-12 shrink-0" />
              <div className="min-w-0 flex-1">
                <h1 className="truncate text-lg font-semibold text-slate-900">{info.documentName}</h1>
                <p className="mt-0.5 text-sm text-slate-500">
                  Shared by <span className="font-medium text-slate-700">{info.sharedByName}</span> ·{' '}
                  {formatBytes(info.sizeBytes)}
                </p>
                <div className="mt-2 flex flex-wrap gap-2">
                  <Badge variant={info.permission === 'DOWNLOAD' ? 'info' : 'default'}>
                    <Lock className="h-3 w-3" />
                    {info.permission === 'DOWNLOAD' ? 'View & Download' : 'View Only'}
                  </Badge>
                  {info.expiresAt && (
                    <Badge variant="warning">Expires {formatDateTime(info.expiresAt)}</Badge>
                  )}
                </div>
              </div>
            </div>

            <div className="flex flex-wrap gap-3 pt-2">
              {info.previewable && (
                <Button variant="outline" className="flex-1" onClick={() => setPreviewOpen(true)}>
                  <Eye className="h-4 w-4" />
                  Preview Document
                </Button>
              )}
              {info.permission === 'DOWNLOAD' && (
                <Button variant="accent" className="flex-1" onClick={handleDownload}>
                  <Download className="h-4 w-4" />
                  Download
                </Button>
              )}
            </div>
          </div>
        )}
      </div>

      {info && token && (
        <PreviewModal
          open={previewOpen}
          onClose={() => setPreviewOpen(false)}
          publicToken={token}
          filename={info.documentName}
          extension={info.extension}
          mimeType={info.mimeType}
          canDownload={info.permission === 'DOWNLOAD'}
          onDownload={handleDownload}
        />
      )}
    </div>
  );
};
