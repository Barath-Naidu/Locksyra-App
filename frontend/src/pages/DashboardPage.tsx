import React, { useCallback, useEffect, useState } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import {
  FileText,
  FolderOpen,
  Share2,
  HardDrive,
  Upload,
  Eye,
  Download,
  ArrowRight,
  Clock,
} from 'lucide-react';
import { apiClient } from '@/api/client';
import { AppShell } from '@/components/AppShell';
import { Card, CardContent, CardHeader, CardTitle } from '@/components/ui/Card';
import { Button } from '@/components/ui/Button';
import { FileTypeIcon } from '@/components/FileTypeIcon';
import { UploadModal } from '@/components/UploadModal';
import { PreviewModal } from '@/components/PreviewModal';
import { useAuth } from '@/context/AuthContext';
import { useToast } from '@/context/ToastContext';
import { extractApiError, formatBytes, formatRelativeTime } from '@/lib/utils';
import { usePageTitle } from '@/lib/usePageTitle';
import { Skeleton } from '@/components/ui/Skeleton';
import type { DashboardData, DocumentItem, FolderItem } from '@/types/api';

export const DashboardPage: React.FC = () => {
  usePageTitle('Dashboard');
  const { user } = useAuth();
  const { toast } = useToast();
  const navigate = useNavigate();

  const [data, setData] = useState<DashboardData | null>(null);
  const [folders, setFolders] = useState<FolderItem[]>([]);
  const [loading, setLoading] = useState(true);
  const [uploadOpen, setUploadOpen] = useState(false);
  const [previewDoc, setPreviewDoc] = useState<DocumentItem | null>(null);

  const loadDashboard = useCallback(async () => {
    setLoading(true);
    try {
      const [dashRes, foldersRes] = await Promise.all([
        apiClient.get<DashboardData>('/dashboard'),
        apiClient.get<FolderItem[]>('/folders'),
      ]);
      setData(dashRes.data);
      setFolders(foldersRes.data);
    } catch (err) {
      toast(extractApiError(err, 'Failed to load dashboard'), { variant: 'error' });
    } finally {
      setLoading(false);
    }
  }, [toast]);

  useEffect(() => {
    loadDashboard();
  }, [loadDashboard]);

  const handleDownload = async (doc: DocumentItem) => {
    try {
      const res = await apiClient.get(`/documents/${doc.id}/download`, { responseType: 'blob' });
      const url = URL.createObjectURL(new Blob([res.data], { type: doc.mimeType }));
      const a = document.createElement('a');
      a.href = url;
      a.download = doc.displayName;
      document.body.appendChild(a);
      a.click();
      a.remove();
      URL.revokeObjectURL(url);
    } catch (err) {
      toast(extractApiError(err, 'Download failed'), { variant: 'error' });
    }
  };

  const storagePct = data
    ? Math.min(100, Math.round((data.storageUsedBytes / Math.max(1, data.storageQuotaBytes)) * 100))
    : 0;

  return (
    <AppShell
      onQuickUpload={() => setUploadOpen(true)}
      onGlobalSearch={(q) => navigate(`/documents?q=${encodeURIComponent(q.trim())}`)}
    >
      <div className="space-y-6">
        <div className="flex flex-wrap items-center justify-between gap-4">
          <div>
            <h1 className="text-2xl font-bold tracking-tight text-slate-900">
              Welcome back, {user?.fullName?.split(' ')[0]}
            </h1>
            <p className="mt-1 text-sm text-slate-500">
              Overview of your private documents, folders, and recent vault activity.
            </p>
          </div>
          <Button variant="accent" onClick={() => setUploadOpen(true)}>
            <Upload className="h-4 w-4" />
            Upload Document
          </Button>
        </div>

        {/* Stat Cards */}
        <div className="grid gap-4 sm:grid-cols-2 xl:grid-cols-4">
          <Card>
            <CardContent className="flex items-center justify-between p-5">
              <div>
                <p className="text-xs font-medium uppercase tracking-wider text-slate-500">Total Documents</p>
                <p className="mt-2 text-2xl font-bold text-slate-900">
                  {loading ? '—' : data?.totalDocuments ?? 0}
                </p>
              </div>
              <div className="flex h-11 w-11 items-center justify-center rounded-xl bg-blue-50 text-blue-600">
                <FileText className="h-5 w-5" />
              </div>
            </CardContent>
          </Card>

          <Card>
            <CardContent className="flex items-center justify-between p-5">
              <div>
                <p className="text-xs font-medium uppercase tracking-wider text-slate-500">Total Folders</p>
                <p className="mt-2 text-2xl font-bold text-slate-900">
                  {loading ? '—' : data?.totalFolders ?? 0}
                </p>
              </div>
              <div className="flex h-11 w-11 items-center justify-center rounded-xl bg-amber-50 text-amber-600">
                <FolderOpen className="h-5 w-5" />
              </div>
            </CardContent>
          </Card>

          <Card>
            <CardContent className="flex items-center justify-between p-5">
              <div>
                <p className="text-xs font-medium uppercase tracking-wider text-slate-500">Active Shares</p>
                <p className="mt-2 text-2xl font-bold text-slate-900">
                  {loading ? '—' : data?.totalActiveShares ?? 0}
                </p>
              </div>
              <div className="flex h-11 w-11 items-center justify-center rounded-xl bg-emerald-50 text-emerald-600">
                <Share2 className="h-5 w-5" />
              </div>
            </CardContent>
          </Card>

          <Card>
            <CardContent className="p-5">
              <div className="flex items-center justify-between">
                <p className="text-xs font-medium uppercase tracking-wider text-slate-500">Storage Usage</p>
                <HardDrive className="h-4 w-4 text-slate-400" />
              </div>
              <p className="mt-2 text-lg font-bold text-slate-900">
                {loading ? '—' : formatBytes(data?.storageUsedBytes ?? 0)}{' '}
                <span className="text-xs font-normal text-slate-500">
                  / {formatBytes(data?.storageQuotaBytes ?? 0)}
                </span>
              </p>
              <div className="mt-2.5 h-1.5 w-full overflow-hidden rounded-full bg-slate-100">
                <div className="h-full rounded-full bg-blue-600" style={{ width: `${storagePct}%` }} />
              </div>
            </CardContent>
          </Card>
        </div>

        {/* Content Grid */}
        <div className="grid gap-6 lg:grid-cols-3">
          <Card className="lg:col-span-2">
            <CardHeader className="flex-row items-center justify-between">
              <CardTitle>Recently Uploaded</CardTitle>
              <Link
                to="/documents"
                className="inline-flex items-center gap-1 text-xs font-medium text-blue-600 hover:text-blue-700"
              >
                View all
                <ArrowRight className="h-3.5 w-3.5" />
              </Link>
            </CardHeader>
            <CardContent className="p-0">
              {loading ? (
                <div className="space-y-3 p-5">
                  <Skeleton className="h-12 w-full" />
                  <Skeleton className="h-12 w-full" />
                  <Skeleton className="h-12 w-full" />
                </div>
              ) : !data || data.recentDocuments.length === 0 ? (
                <div className="flex flex-col items-center justify-center px-6 py-12 text-center">
                  <FileText className="h-10 w-10 text-slate-300" />
                  <p className="mt-3 text-sm font-medium text-slate-700">Your vault is empty</p>
                  <p className="mt-1 text-xs text-slate-500">
                    Upload your first PDF, Office document, or image to get started.
                  </p>
                  <Button variant="accent" size="sm" className="mt-4" onClick={() => setUploadOpen(true)}>
                    <Upload className="h-3.5 w-3.5" />
                    Upload File
                  </Button>
                </div>
              ) : (
                <div className="divide-y divide-slate-100">
                  {data.recentDocuments.map((doc) => (
                    <div
                      key={doc.id}
                      className="flex items-center justify-between gap-3 px-6 py-3.5 hover:bg-slate-50/70"
                    >
                      <div className="flex min-w-0 items-center gap-3">
                        <FileTypeIcon extension={doc.extension} />
                        <div className="min-w-0">
                          <p className="truncate text-sm font-medium text-slate-900">{doc.displayName}</p>
                          <p className="text-xs text-slate-500">
                            {formatBytes(doc.sizeBytes)} · {doc.folderName || 'Root Vault'} ·{' '}
                            {formatRelativeTime(doc.createdAt)}
                          </p>
                        </div>
                      </div>
                      <div className="flex shrink-0 items-center gap-1">
                        {doc.previewable && (
                          <Button
                            variant="ghost"
                            size="icon"
                            title="Preview"
                            aria-label={`Preview ${doc.displayName}`}
                            onClick={() => setPreviewDoc(doc)}
                          >
                            <Eye className="h-4 w-4" />
                          </Button>
                        )}
                        <Button
                          variant="ghost"
                          size="icon"
                          title="Download"
                          aria-label={`Download ${doc.displayName}`}
                          onClick={() => handleDownload(doc)}
                        >
                          <Download className="h-4 w-4" />
                        </Button>
                      </div>
                    </div>
                  ))}
                </div>
              )}
            </CardContent>
          </Card>

          <Card>
            <CardHeader className="flex-row items-center justify-between">
              <CardTitle>Recent Activity</CardTitle>
              <Link
                to="/activity"
                className="inline-flex items-center gap-1 text-xs font-medium text-blue-600 hover:text-blue-700"
              >
                Full log
                <ArrowRight className="h-3.5 w-3.5" />
              </Link>
            </CardHeader>
            <CardContent className="p-0">
              {loading ? (
                <div className="space-y-3 p-5">
                  <Skeleton className="h-10 w-full" />
                  <Skeleton className="h-10 w-full" />
                  <Skeleton className="h-10 w-full" />
                </div>
              ) : !data || data.recentActivity.length === 0 ? (
                <div className="p-6 text-center text-sm text-slate-500">No recent activity yet.</div>
              ) : (
                <div className="divide-y divide-slate-100">
                  {data.recentActivity.map((item) => (
                    <div key={item.id} className="px-5 py-3">
                      <div className="flex items-center justify-between gap-2">
                        <span className="text-xs font-semibold text-slate-800">
                          {item.action.replace(/_/g, ' ')}
                        </span>
                        <span className="flex items-center gap-1 text-[11px] text-slate-400">
                          <Clock className="h-3 w-3" />
                          {formatRelativeTime(item.createdAt)}
                        </span>
                      </div>
                      {item.details && (
                        <p className="mt-0.5 truncate text-xs text-slate-500">{item.details}</p>
                      )}
                    </div>
                  ))}
                </div>
              )}
            </CardContent>
          </Card>
        </div>
      </div>

      <UploadModal
        open={uploadOpen}
        onClose={() => setUploadOpen(false)}
        folders={folders}
        onUploaded={() => loadDashboard()}
      />

      {previewDoc && (
        <PreviewModal
          open={!!previewDoc}
          onClose={() => setPreviewDoc(null)}
          documentId={previewDoc.id}
          filename={previewDoc.displayName}
          extension={previewDoc.extension}
          mimeType={previewDoc.mimeType}
          onDownload={() => handleDownload(previewDoc)}
        />
      )}
    </AppShell>
  );
};
