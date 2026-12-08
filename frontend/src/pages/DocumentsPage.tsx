import React, { useCallback, useEffect, useState } from 'react';
import { useSearchParams } from 'react-router-dom';
import {
  Upload,
  Search,
  Eye,
  Download,
  Share2,
  Pencil,
  FolderInput,
  Trash2,
  Star,
  Info,
  FileText,
} from 'lucide-react';
import { apiClient } from '@/api/client';
import { AppShell } from '@/components/AppShell';
import { Card } from '@/components/ui/Card';
import { Button } from '@/components/ui/Button';
import { Input } from '@/components/ui/Input';
import { Modal } from '@/components/ui/Modal';
import { FileTypeIcon } from '@/components/FileTypeIcon';
import { UploadModal } from '@/components/UploadModal';
import { PreviewModal } from '@/components/PreviewModal';
import { ShareModal } from '@/components/ShareModal';
import { DocumentDetailsDrawer } from '@/components/DocumentDetailsDrawer';
import { useAuth } from '@/context/AuthContext';
import { useToast } from '@/context/ToastContext';
import { extractApiError, formatBytes, formatDateTime } from '@/lib/utils';
import { usePageTitle } from '@/lib/usePageTitle';
import { Skeleton } from '@/components/ui/Skeleton';
import type { DocumentItem, DocumentPage, FolderItem } from '@/types/api';

export const DocumentsPage: React.FC = () => {
  usePageTitle('My Documents');
  const [searchParams, setSearchParams] = useSearchParams();
  const { refreshUser } = useAuth();
  const { toast } = useToast();

  const [query, setQuery] = useState(searchParams.get('q') || '');
  const [typeFilter, setTypeFilter] = useState('all');
  const [starredOnly, setStarredOnly] = useState(false);
  const [sortBy, setSortBy] = useState<'date' | 'name' | 'size'>('date');
  const [sortDir, setSortDir] = useState<'asc' | 'desc'>('desc');
  const [page, setPage] = useState(0);

  const [docPage, setDocPage] = useState<DocumentPage | null>(null);
  const [folders, setFolders] = useState<FolderItem[]>([]);
  const [loading, setLoading] = useState(true);

  const [uploadOpen, setUploadOpen] = useState(searchParams.get('upload') === '1');
  const [previewDoc, setPreviewDoc] = useState<DocumentItem | null>(null);
  const [shareDoc, setShareDoc] = useState<DocumentItem | null>(null);
  const [detailsDoc, setDetailsDoc] = useState<DocumentItem | null>(null);

  const [renameDoc, setRenameDoc] = useState<DocumentItem | null>(null);
  const [renameName, setRenameName] = useState('');
  const [renameDesc, setRenameDesc] = useState('');

  const [moveDoc, setMoveDoc] = useState<DocumentItem | null>(null);
  const [moveFolderId, setMoveFolderId] = useState('');

  const [deleteDoc, setDeleteDoc] = useState<DocumentItem | null>(null);
  const [busyAction, setBusyAction] = useState(false);

  const loadData = useCallback(async () => {
    setLoading(true);
    try {
      const [docsRes, foldersRes] = await Promise.all([
        apiClient.get<DocumentPage>('/documents', {
          params: {
            q: query.trim() || undefined,
            type: typeFilter === 'all' ? undefined : typeFilter,
            starred: starredOnly ? true : undefined,
            sortBy,
            sortDir,
            page,
            size: 12,
          },
        }),
        apiClient.get<FolderItem[]>('/folders'),
      ]);
      setDocPage(docsRes.data);
      setFolders(foldersRes.data);
    } catch (err) {
      toast(extractApiError(err, 'Failed to load documents'), { variant: 'error' });
    } finally {
      setLoading(false);
    }
  }, [query, typeFilter, starredOnly, sortBy, sortDir, page, toast]);

  useEffect(() => {
    loadData();
  }, [loadData]);

  useEffect(() => {
    if (searchParams.get('upload') === '1') {
      setUploadOpen(true);
      searchParams.delete('upload');
      setSearchParams(searchParams, { replace: true });
    }
  }, [searchParams, setSearchParams]);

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
      toast(extractApiError(err, 'Failed to download document'), { variant: 'error' });
    }
  };

  const handleStar = async (doc: DocumentItem) => {
    try {
      await apiClient.patch(`/documents/${doc.id}/star`);
      await loadData();
    } catch (err) {
      toast(extractApiError(err, 'Could not update star'), { variant: 'error' });
    }
  };

  const handleRenameSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!renameDoc) return;
    setBusyAction(true);
    try {
      await apiClient.patch(`/documents/${renameDoc.id}/rename`, {
        displayName: renameName.trim(),
        description: renameDesc.trim(),
      });
      toast('Document updated', { variant: 'success' });
      setRenameDoc(null);
      await loadData();
    } catch (err) {
      toast(extractApiError(err, 'Rename failed'), { variant: 'error' });
    } finally {
      setBusyAction(false);
    }
  };

  const handleMoveSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!moveDoc) return;
    setBusyAction(true);
    try {
      await apiClient.patch(`/documents/${moveDoc.id}/move`, {
        folderId: moveFolderId ? Number(moveFolderId) : null,
      });
      toast('Document moved', { variant: 'success' });
      setMoveDoc(null);
      await loadData();
    } catch (err) {
      toast(extractApiError(err, 'Move failed'), { variant: 'error' });
    } finally {
      setBusyAction(false);
    }
  };

  const handleDeleteConfirm = async () => {
    if (!deleteDoc) return;
    setBusyAction(true);
    try {
      await apiClient.delete(`/documents/${deleteDoc.id}`);
      await refreshUser();
      toast('Document deleted', { variant: 'info' });
      setDeleteDoc(null);
      await loadData();
    } catch (err) {
      toast(extractApiError(err, 'Delete failed'), { variant: 'error' });
    } finally {
      setBusyAction(false);
    }
  };

  return (
    <AppShell
      onQuickUpload={() => setUploadOpen(true)}
      onGlobalSearch={(q) => {
        setQuery(q);
        setPage(0);
      }}
    >
      <div className="space-y-6">
        <div className="flex flex-wrap items-center justify-between gap-4">
          <div>
            <h1 className="text-2xl font-bold tracking-tight text-slate-900">My Documents</h1>
            <p className="mt-1 text-sm text-slate-500">
              Search, filter, preview, organize, and securely share your vaulted files.
            </p>
          </div>
          <Button variant="accent" onClick={() => setUploadOpen(true)}>
            <Upload className="h-4 w-4" />
            Upload Document
          </Button>
        </div>

        {/* Filters & Controls */}
        <Card className="p-4">
          <div className="flex flex-wrap items-center gap-3">
            <div className="relative min-w-[220px] flex-1">
              <Search className="pointer-events-none absolute top-1/2 left-3 h-4 w-4 -translate-y-1/2 text-slate-400" />
              <input
                type="search"
                value={query}
                onChange={(e) => {
                  setQuery(e.target.value);
                  setPage(0);
                }}
                placeholder="Filter by filename or description..."
                className="h-9 w-full rounded-lg border border-slate-200 bg-white pr-3 pl-9 text-sm focus:border-blue-600 focus:outline-none"
              />
            </div>

            <select
              aria-label="Filter by file type"
              value={typeFilter}
              onChange={(e) => {
                setTypeFilter(e.target.value);
                setPage(0);
              }}
              className="h-9 rounded-lg border border-slate-200 bg-white px-3 text-sm text-slate-700"
            >
              <option value="all">All Types</option>
              <option value="pdf">PDF</option>
              <option value="image">Images (JPG/PNG)</option>
              <option value="word">Word (DOC/DOCX)</option>
              <option value="excel">Excel (XLS/XLSX)</option>
              <option value="powerpoint">PowerPoint (PPT/PPTX)</option>
              <option value="text">Text (TXT)</option>
            </select>

            <select
              aria-label="Sort documents"
              value={`${sortBy}:${sortDir}`}
              onChange={(e) => {
                const [by, dir] = e.target.value.split(':') as ['date' | 'name' | 'size', 'asc' | 'desc'];
                setSortBy(by);
                setSortDir(dir);
                setPage(0);
              }}
              className="h-9 rounded-lg border border-slate-200 bg-white px-3 text-sm text-slate-700"
            >
              <option value="date:desc">Newest first</option>
              <option value="date:asc">Oldest first</option>
              <option value="name:asc">Name (A–Z)</option>
              <option value="name:desc">Name (Z–A)</option>
              <option value="size:desc">Largest first</option>
              <option value="size:asc">Smallest first</option>
            </select>

            <Button
              type="button"
              size="sm"
              variant={starredOnly ? 'accent' : 'outline'}
              onClick={() => {
                setStarredOnly((v) => !v);
                setPage(0);
              }}
            >
              <Star className={`h-3.5 w-3.5 ${starredOnly ? 'fill-current' : ''}`} />
              Starred
            </Button>
          </div>
        </Card>

        {/* Document Table (Desktop) & Cards (Mobile) */}
        <Card className="overflow-hidden">
          {loading ? (
            <div className="space-y-3 p-5">
              <Skeleton className="h-14 w-full" />
              <Skeleton className="h-14 w-full" />
              <Skeleton className="h-14 w-full" />
              <Skeleton className="h-14 w-full" />
            </div>
          ) : !docPage || docPage.items.length === 0 ? (
            <div className="flex flex-col items-center justify-center px-6 py-16 text-center">
              <FileText className="h-11 w-11 text-slate-300" />
              <p className="mt-3 text-base font-medium text-slate-800">No documents found</p>
              <p className="mt-1 text-sm text-slate-500">
                {query || typeFilter !== 'all' || starredOnly
                  ? 'Try adjusting your search or type filters.'
                  : 'Upload your first document to begin building your vault.'}
              </p>
              <Button variant="accent" size="sm" className="mt-4" onClick={() => setUploadOpen(true)}>
                <Upload className="h-4 w-4" />
                Upload Document
              </Button>
            </div>
          ) : (
            <>
              {/* Mobile Responsive Cards */}
              <div className="divide-y divide-slate-100 md:hidden">
                {docPage.items.map((doc) => (
                  <div key={doc.id} className="space-y-3 p-4">
                    <div className="flex items-start justify-between gap-3">
                      <div className="flex min-w-0 items-center gap-3">
                        <FileTypeIcon extension={doc.extension} />
                        <div className="min-w-0">
                          <button
                            type="button"
                            onClick={() => (doc.previewable ? setPreviewDoc(doc) : setDetailsDoc(doc))}
                            className="block truncate text-left text-sm font-semibold text-slate-900"
                          >
                            {doc.displayName}
                          </button>
                          <p className="text-xs text-slate-500">
                            {formatBytes(doc.sizeBytes)} · {doc.folderName || 'Root Vault'}
                          </p>
                        </div>
                      </div>
                      <Button variant="ghost" size="icon" onClick={() => handleStar(doc)}>
                        <Star className={`h-4 w-4 ${doc.starred ? 'fill-amber-400 text-amber-500' : 'text-slate-400'}`} />
                      </Button>
                    </div>
                    <div className="flex flex-wrap items-center gap-1.5">
                      {doc.previewable && (
                        <Button variant="outline" size="sm" onClick={() => setPreviewDoc(doc)}>
                          <Eye className="h-3.5 w-3.5" /> Preview
                        </Button>
                      )}
                      <Button variant="outline" size="sm" onClick={() => handleDownload(doc)}>
                        <Download className="h-3.5 w-3.5" /> Download
                      </Button>
                      <Button variant="outline" size="sm" onClick={() => setShareDoc(doc)}>
                        <Share2 className="h-3.5 w-3.5" /> Share
                      </Button>
                      <Button
                        variant="ghost"
                        size="sm"
                        className="text-rose-600"
                        onClick={() => setDeleteDoc(doc)}
                      >
                        <Trash2 className="h-3.5 w-3.5" />
                      </Button>
                    </div>
                  </div>
                ))}
              </div>

              <div className="hidden overflow-x-auto md:block">
                <table className="w-full text-left text-sm">
                  <thead className="border-b border-slate-200 bg-slate-50/80 text-xs font-semibold uppercase tracking-wider text-slate-500">
                    <tr>
                      <th className="px-5 py-3">Document</th>
                      <th className="px-4 py-3">Folder</th>
                      <th className="px-4 py-3">Size</th>
                      <th className="px-4 py-3">Uploaded</th>
                      <th className="px-5 py-3 text-right">Actions</th>
                    </tr>
                  </thead>
                  <tbody className="divide-y divide-slate-100">
                    {docPage.items.map((doc) => (
                      <tr key={doc.id} className="hover:bg-slate-50/70">
                        <td className="px-5 py-3.5">
                          <div className="flex items-center gap-3">
                            <FileTypeIcon extension={doc.extension} />
                            <div className="min-w-0">
                              <button
                                type="button"
                                onClick={() => (doc.previewable ? setPreviewDoc(doc) : setDetailsDoc(doc))}
                                className="block max-w-xs truncate text-left font-medium text-slate-900 hover:text-blue-600"
                              >
                                {doc.displayName}
                              </button>
                              <p className="text-xs text-slate-400 uppercase">{doc.extension}</p>
                            </div>
                          </div>
                        </td>
                        <td className="px-4 py-3.5 text-slate-600">{doc.folderName || 'Root Vault'}</td>
                        <td className="px-4 py-3.5 font-mono text-xs text-slate-600">
                          {formatBytes(doc.sizeBytes)}
                        </td>
                        <td className="px-4 py-3.5 text-xs text-slate-500">
                          {formatDateTime(doc.createdAt)}
                        </td>
                        <td className="px-5 py-3.5">
                          <div className="flex items-center justify-end gap-1">
                            <Button
                              variant="ghost"
                              size="icon"
                              title={doc.starred ? 'Unstar' : 'Star'}
                              onClick={() => handleStar(doc)}
                            >
                              <Star
                                className={`h-4 w-4 ${
                                  doc.starred ? 'fill-amber-400 text-amber-500' : 'text-slate-400'
                                }`}
                              />
                            </Button>
                            {doc.previewable && (
                              <Button
                                variant="ghost"
                                size="icon"
                                title="Preview"
                                onClick={() => setPreviewDoc(doc)}
                              >
                                <Eye className="h-4 w-4" />
                              </Button>
                            )}
                            <Button
                              variant="ghost"
                              size="icon"
                              title="Download"
                              onClick={() => handleDownload(doc)}
                            >
                              <Download className="h-4 w-4" />
                            </Button>
                            <Button
                              variant="ghost"
                              size="icon"
                              title="Share"
                              onClick={() => setShareDoc(doc)}
                            >
                              <Share2 className="h-4 w-4" />
                            </Button>
                            <Button
                              variant="ghost"
                              size="icon"
                              title="Details"
                              onClick={() => setDetailsDoc(doc)}
                            >
                              <Info className="h-4 w-4" />
                            </Button>
                            <Button
                              variant="ghost"
                              size="icon"
                              title="Rename"
                              onClick={() => {
                                setRenameDoc(doc);
                                setRenameName(doc.displayName);
                                setRenameDesc(doc.description || '');
                              }}
                            >
                              <Pencil className="h-4 w-4" />
                            </Button>
                            <Button
                              variant="ghost"
                              size="icon"
                              title="Move to folder"
                              onClick={() => {
                                setMoveDoc(doc);
                                setMoveFolderId(doc.folderId ? String(doc.folderId) : '');
                              }}
                            >
                              <FolderInput className="h-4 w-4" />
                            </Button>
                            <Button
                              variant="ghost"
                              size="icon"
                              title="Delete"
                              className="text-rose-600 hover:bg-rose-50 hover:text-rose-700"
                              onClick={() => setDeleteDoc(doc)}
                            >
                              <Trash2 className="h-4 w-4" />
                            </Button>
                          </div>
                        </td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>

              {docPage.totalPages > 1 && (
                <div className="flex items-center justify-between border-t border-slate-100 px-5 py-3 text-xs text-slate-600">
                  <span>
                    Page {docPage.page + 1} of {docPage.totalPages} ({docPage.totalElements} files)
                  </span>
                  <div className="flex gap-2">
                    <Button
                      size="sm"
                      variant="outline"
                      disabled={page === 0}
                      onClick={() => setPage((p) => Math.max(0, p - 1))}
                    >
                      Previous
                    </Button>
                    <Button
                      size="sm"
                      variant="outline"
                      disabled={page + 1 >= docPage.totalPages}
                      onClick={() => setPage((p) => p + 1)}
                    >
                      Next
                    </Button>
                  </div>
                </div>
              )}
            </>
          )}
        </Card>
      </div>

      {/* Modals */}
      <UploadModal
        open={uploadOpen}
        onClose={() => setUploadOpen(false)}
        folders={folders}
        onUploaded={() => loadData()}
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

      <ShareModal open={!!shareDoc} onClose={() => setShareDoc(null)} document={shareDoc} />
      <DocumentDetailsDrawer open={!!detailsDoc} onClose={() => setDetailsDoc(null)} document={detailsDoc} />

      <Modal open={!!renameDoc} onClose={() => setRenameDoc(null)} title="Rename Document" size="sm">
        <form onSubmit={handleRenameSubmit} className="space-y-4">
          <Input
            label="Document Name"
            required
            value={renameName}
            onChange={(e) => setRenameName(e.target.value)}
          />
          <div className="space-y-1.5">
            <label className="block text-sm font-medium text-slate-700">Description</label>
            <textarea
              rows={2}
              value={renameDesc}
              onChange={(e) => setRenameDesc(e.target.value)}
              className="w-full rounded-lg border border-slate-200 px-3 py-2 text-sm focus:border-blue-600 focus:outline-none"
            />
          </div>
          <div className="flex justify-end gap-2">
            <Button type="button" variant="outline" onClick={() => setRenameDoc(null)}>
              Cancel
            </Button>
            <Button type="submit" variant="accent" loading={busyAction}>
              Save Changes
            </Button>
          </div>
        </form>
      </Modal>

      <Modal open={!!moveDoc} onClose={() => setMoveDoc(null)} title="Move Document" size="sm">
        <form onSubmit={handleMoveSubmit} className="space-y-4">
          <div className="space-y-1.5">
            <label className="block text-sm font-medium text-slate-700">Destination Folder</label>
            <select
              value={moveFolderId}
              onChange={(e) => setMoveFolderId(e.target.value)}
              className="h-10 w-full rounded-lg border border-slate-200 bg-white px-3 text-sm"
            >
              <option value="">Root Vault</option>
              {folders.map((f) => (
                <option key={f.id} value={f.id}>
                  {f.name}
                </option>
              ))}
            </select>
          </div>
          <div className="flex justify-end gap-2">
            <Button type="button" variant="outline" onClick={() => setMoveDoc(null)}>
              Cancel
            </Button>
            <Button type="submit" variant="accent" loading={busyAction}>
              Move Document
            </Button>
          </div>
        </form>
      </Modal>

      <Modal
        open={!!deleteDoc}
        onClose={() => setDeleteDoc(null)}
        title="Delete Document"
        description="This action permanently deletes the file and revokes all active shares."
        size="sm"
      >
        <div className="space-y-4">
          <p className="text-sm text-slate-700">
            Are you sure you want to delete <strong className="text-slate-900">{deleteDoc?.displayName}</strong>?
          </p>
          <div className="flex justify-end gap-2">
            <Button type="button" variant="outline" onClick={() => setDeleteDoc(null)}>
              Cancel
            </Button>
            <Button type="button" variant="danger" loading={busyAction} onClick={handleDeleteConfirm}>
              Delete Permanently
            </Button>
          </div>
        </div>
      </Modal>
    </AppShell>
  );
};
