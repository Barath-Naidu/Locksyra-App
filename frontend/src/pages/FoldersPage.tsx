import React, { useCallback, useEffect, useState } from 'react';
import { Link, useNavigate, useParams } from 'react-router-dom';
import {
  FolderPlus,
  Folder as FolderIcon,
  ChevronRight,
  Pencil,
  Trash2,
  Upload,
  Eye,
  Download,
  Share2,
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
import { useAuth } from '@/context/AuthContext';
import { useToast } from '@/context/ToastContext';
import { extractApiError, formatBytes, formatDateTime } from '@/lib/utils';
import { usePageTitle } from '@/lib/usePageTitle';
import { Skeleton } from '@/components/ui/Skeleton';
import type { DocumentItem, DocumentPage, FolderItem } from '@/types/api';

const FOLDER_COLORS = ['#2563eb', '#059669', '#d97706', '#dc2626', '#7c3aed', '#0f172a'];

export const FoldersPage: React.FC = () => {
  usePageTitle('Folders');
  const { folderId } = useParams<{ folderId: string }>();
  const currentFolderId = folderId ? Number(folderId) : null;
  const navigate = useNavigate();
  const { refreshUser } = useAuth();
  const { toast } = useToast();

  const [allFolders, setAllFolders] = useState<FolderItem[]>([]);
  const [childFolders, setChildFolders] = useState<FolderItem[]>([]);
  const [currentFolder, setCurrentFolder] = useState<FolderItem | null>(null);
  const [documents, setDocuments] = useState<DocumentItem[]>([]);
  const [loading, setLoading] = useState(true);

  const [createOpen, setCreateOpen] = useState(false);
  const [newName, setNewName] = useState('');
  const [newColor, setNewColor] = useState(FOLDER_COLORS[0]);

  const [renameTarget, setRenameTarget] = useState<FolderItem | null>(null);
  const [renameName, setRenameName] = useState('');
  const [renameColor, setRenameColor] = useState(FOLDER_COLORS[0]);

  const [deleteTarget, setDeleteTarget] = useState<FolderItem | null>(null);
  const [uploadOpen, setUploadOpen] = useState(false);
  const [previewDoc, setPreviewDoc] = useState<DocumentItem | null>(null);
  const [shareDoc, setShareDoc] = useState<DocumentItem | null>(null);
  const [busy, setBusy] = useState(false);

  const loadFolderView = useCallback(async () => {
    setLoading(true);
    try {
      const [allRes, childRes, docsRes] = await Promise.all([
        apiClient.get<FolderItem[]>('/folders'),
        apiClient.get<FolderItem[]>('/folders', {
          params: currentFolderId ? { parentId: currentFolderId } : { rootOnly: true },
        }),
        apiClient.get<DocumentPage>('/documents', {
          params: currentFolderId
            ? { folderId: currentFolderId, size: 50 }
            : { rootOnly: true, size: 50 },
        }),
      ]);
      setAllFolders(allRes.data);
      setChildFolders(childRes.data);
      setDocuments(docsRes.data.items);

      if (currentFolderId) {
        const cur = allRes.data.find((f) => f.id === currentFolderId) ?? null;
        setCurrentFolder(cur);
      } else {
        setCurrentFolder(null);
      }
    } catch (err) {
      toast(extractApiError(err, 'Failed to load folders'), { variant: 'error' });
    } finally {
      setLoading(false);
    }
  }, [currentFolderId, toast]);

  useEffect(() => {
    loadFolderView();
  }, [loadFolderView]);

  const buildBreadcrumbs = (): FolderItem[] => {
    const crumbs: FolderItem[] = [];
    let ptr = currentFolder;
    const byId = new Map(allFolders.map((f) => [f.id, f]));
    while (ptr) {
      crumbs.unshift(ptr);
      ptr = ptr.parentId ? byId.get(ptr.parentId) ?? null : null;
    }
    return crumbs;
  };

  const handleCreateFolder = async (e: React.FormEvent) => {
    e.preventDefault();
    setBusy(true);
    try {
      await apiClient.post('/folders', {
        name: newName.trim(),
        parentId: currentFolderId,
        color: newColor,
      });
      toast('Folder created', { variant: 'success' });
      setNewName('');
      setCreateOpen(false);
      await loadFolderView();
    } catch (err) {
      toast(extractApiError(err, 'Could not create folder'), { variant: 'error' });
    } finally {
      setBusy(false);
    }
  };

  const handleRenameFolder = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!renameTarget) return;
    setBusy(true);
    try {
      await apiClient.put(`/folders/${renameTarget.id}`, {
        name: renameName.trim(),
        color: renameColor,
      });
      toast('Folder updated', { variant: 'success' });
      setRenameTarget(null);
      await loadFolderView();
    } catch (err) {
      toast(extractApiError(err, 'Rename failed'), { variant: 'error' });
    } finally {
      setBusy(false);
    }
  };

  const handleDeleteFolder = async (force: boolean) => {
    if (!deleteTarget) return;
    setBusy(true);
    try {
      await apiClient.delete(`/folders/${deleteTarget.id}`, { params: { force } });
      await refreshUser();
      toast('Folder deleted', { variant: 'info' });
      setDeleteTarget(null);
      await loadFolderView();
    } catch (err) {
      toast(extractApiError(err, 'Failed to delete folder'), { variant: 'error' });
    } finally {
      setBusy(false);
    }
  };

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

  const breadcrumbs = buildBreadcrumbs();

  return (
    <AppShell onQuickUpload={() => setUploadOpen(true)}>
      <div className="space-y-6">
        <div className="flex flex-wrap items-center justify-between gap-4">
          <div>
            <nav className="flex flex-wrap items-center gap-1.5 text-sm text-slate-500">
              <Link to="/folders" className="font-medium text-slate-700 hover:text-blue-600">
                Root Vault
              </Link>
              {breadcrumbs.map((b) => (
                <React.Fragment key={b.id}>
                  <ChevronRight className="h-4 w-4 text-slate-400" />
                  <Link
                    to={`/folders/${b.id}`}
                    className="font-medium text-slate-700 hover:text-blue-600"
                  >
                    {b.name}
                  </Link>
                </React.Fragment>
              ))}
            </nav>
            <h1 className="mt-1 text-2xl font-bold tracking-tight text-slate-900">
              {currentFolder ? currentFolder.name : 'Folders'}
            </h1>
          </div>
          <div className="flex gap-2">
            <Button variant="outline" onClick={() => setUploadOpen(true)}>
              <Upload className="h-4 w-4" />
              Upload Here
            </Button>
            <Button variant="accent" onClick={() => setCreateOpen(true)}>
              <FolderPlus className="h-4 w-4" />
              New Folder
            </Button>
          </div>
        </div>

        {/* Subfolders Grid */}
        <div>
          <h2 className="mb-3 text-xs font-semibold uppercase tracking-wider text-slate-500">
            Folders ({childFolders.length})
          </h2>
          {loading ? (
            <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-3">
              <Skeleton className="h-20 w-full" />
              <Skeleton className="h-20 w-full" />
              <Skeleton className="h-20 w-full" />
            </div>
          ) : childFolders.length === 0 ? (
            <Card className="p-8 text-center">
              <FolderIcon className="mx-auto h-9 w-9 text-slate-300" />
              <p className="mt-2 text-sm font-medium text-slate-700">No folders here yet</p>
              <p className="mt-1 text-xs text-slate-500">Create a folder to organize documents cleanly.</p>
            </Card>
          ) : (
            <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-3">
              {childFolders.map((folder) => (
                <Card
                  key={folder.id}
                  className="group flex items-center justify-between p-4 transition-shadow hover:shadow-md"
                >
                  <button
                    type="button"
                    onClick={() => navigate(`/folders/${folder.id}`)}
                    className="flex min-w-0 flex-1 items-center gap-3 text-left"
                  >
                    <div
                      className="flex h-11 w-11 shrink-0 items-center justify-center rounded-xl text-white"
                      style={{ backgroundColor: folder.color || '#2563eb' }}
                    >
                      <FolderIcon className="h-5 w-5" />
                    </div>
                    <div className="min-w-0">
                      <p className="truncate text-sm font-semibold text-slate-900 group-hover:text-blue-600">
                        {folder.name}
                      </p>
                      <p className="text-xs text-slate-500">
                        {folder.documentCount} files · {folder.subfolderCount} subfolders
                      </p>
                    </div>
                  </button>
                  <div className="flex shrink-0 items-center gap-1">
                    <Button
                      variant="ghost"
                      size="icon"
                      title="Rename folder"
                      onClick={() => {
                        setRenameTarget(folder);
                        setRenameName(folder.name);
                        setRenameColor(folder.color || FOLDER_COLORS[0]);
                      }}
                    >
                      <Pencil className="h-4 w-4" />
                    </Button>
                    <Button
                      variant="ghost"
                      size="icon"
                      title="Delete folder"
                      className="text-rose-600 hover:bg-rose-50 hover:text-rose-700"
                      onClick={() => setDeleteTarget(folder)}
                    >
                      <Trash2 className="h-4 w-4" />
                    </Button>
                  </div>
                </Card>
              ))}
            </div>
          )}
        </div>

        {/* Documents inside current folder */}
        <div>
          <h2 className="mb-3 text-xs font-semibold uppercase tracking-wider text-slate-500">
            Documents in {currentFolder ? currentFolder.name : 'Root Vault'} ({documents.length})
          </h2>
          <Card className="overflow-hidden">
            {documents.length === 0 ? (
              <div className="p-8 text-center text-sm text-slate-500">
                No documents stored directly in this location.
              </div>
            ) : (
              <div className="divide-y divide-slate-100">
                {documents.map((doc) => (
                  <div
                    key={doc.id}
                    className="flex items-center justify-between gap-3 px-5 py-3.5 hover:bg-slate-50/70"
                  >
                    <div className="flex min-w-0 items-center gap-3">
                      <FileTypeIcon extension={doc.extension} />
                      <div className="min-w-0">
                        <p className="truncate text-sm font-medium text-slate-900">{doc.displayName}</p>
                        <p className="text-xs text-slate-500">
                          {formatBytes(doc.sizeBytes)} · {formatDateTime(doc.createdAt)}
                        </p>
                      </div>
                    </div>
                    <div className="flex shrink-0 items-center gap-1">
                      {doc.previewable && (
                        <Button variant="ghost" size="icon" onClick={() => setPreviewDoc(doc)}>
                          <Eye className="h-4 w-4" />
                        </Button>
                      )}
                      <Button variant="ghost" size="icon" onClick={() => handleDownload(doc)}>
                        <Download className="h-4 w-4" />
                      </Button>
                      <Button variant="ghost" size="icon" onClick={() => setShareDoc(doc)}>
                        <Share2 className="h-4 w-4" />
                      </Button>
                    </div>
                  </div>
                ))}
              </div>
            )}
          </Card>
        </div>
      </div>

      {/* Create Folder Modal */}
      <Modal open={createOpen} onClose={() => setCreateOpen(false)} title="Create New Folder" size="sm">
        <form onSubmit={handleCreateFolder} className="space-y-4">
          <Input
            label="Folder Name"
            required
            placeholder="e.g., Legal Contracts"
            value={newName}
            onChange={(e) => setNewName(e.target.value)}
          />
          <div className="space-y-1.5">
            <label className="block text-sm font-medium text-slate-700">Accent Color</label>
            <div className="flex gap-2">
              {FOLDER_COLORS.map((c) => (
                <button
                  key={c}
                  type="button"
                  onClick={() => setNewColor(c)}
                  className={`h-7 w-7 rounded-full border-2 transition-transform ${
                    newColor === c ? 'scale-110 border-slate-900' : 'border-transparent'
                  }`}
                  style={{ backgroundColor: c }}
                  aria-label={`Select color ${c}`}
                />
              ))}
            </div>
          </div>
          <div className="flex justify-end gap-2 pt-2">
            <Button type="button" variant="outline" onClick={() => setCreateOpen(false)}>
              Cancel
            </Button>
            <Button type="submit" variant="accent" loading={busy}>
              Create Folder
            </Button>
          </div>
        </form>
      </Modal>

      {/* Rename Folder Modal */}
      <Modal open={!!renameTarget} onClose={() => setRenameTarget(null)} title="Rename Folder" size="sm">
        <form onSubmit={handleRenameFolder} className="space-y-4">
          <Input
            label="Folder Name"
            required
            value={renameName}
            onChange={(e) => setRenameName(e.target.value)}
          />
          <div className="flex gap-2">
            {FOLDER_COLORS.map((c) => (
              <button
                key={c}
                type="button"
                onClick={() => setRenameColor(c)}
                className={`h-7 w-7 rounded-full border-2 ${
                  renameColor === c ? 'scale-110 border-slate-900' : 'border-transparent'
                }`}
                style={{ backgroundColor: c }}
              />
            ))}
          </div>
          <div className="flex justify-end gap-2">
            <Button type="button" variant="outline" onClick={() => setRenameTarget(null)}>
              Cancel
            </Button>
            <Button type="submit" variant="accent" loading={busy}>
              Save
            </Button>
          </div>
        </form>
      </Modal>

      {/* Delete Folder Modal */}
      <Modal
        open={!!deleteTarget}
        onClose={() => setDeleteTarget(null)}
        title="Delete Folder"
        size="sm"
      >
        <div className="space-y-4">
          <p className="text-sm text-slate-700">
            Delete folder <strong>{deleteTarget?.name}</strong>?
            {(deleteTarget?.documentCount || 0) > 0 || (deleteTarget?.subfolderCount || 0) > 0
              ? ' This folder contains items; confirming will permanently delete all subfolders and documents inside.'
              : ''}
          </p>
          <div className="flex justify-end gap-2">
            <Button type="button" variant="outline" onClick={() => setDeleteTarget(null)}>
              Cancel
            </Button>
            <Button
              type="button"
              variant="danger"
              loading={busy}
              onClick={() =>
                handleDeleteFolder(
                  (deleteTarget?.documentCount || 0) > 0 || (deleteTarget?.subfolderCount || 0) > 0
                )
              }
            >
              Delete Folder
            </Button>
          </div>
        </div>
      </Modal>

      <UploadModal
        open={uploadOpen}
        onClose={() => setUploadOpen(false)}
        folders={allFolders}
        defaultFolderId={currentFolderId}
        onUploaded={() => loadFolderView()}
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
    </AppShell>
  );
};
