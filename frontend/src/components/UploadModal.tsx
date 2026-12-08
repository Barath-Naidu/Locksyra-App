import React, { useRef, useState } from 'react';
import { UploadCloud, FileCheck2, X } from 'lucide-react';
import { apiClient } from '@/api/client';
import { Modal } from '@/components/ui/Modal';
import { Button } from '@/components/ui/Button';
import { useToast } from '@/context/ToastContext';
import { useAuth } from '@/context/AuthContext';
import { cn, extractApiError, formatBytes } from '@/lib/utils';
import type { DocumentItem, FolderItem } from '@/types/api';

const ACCEPTED_EXTENSIONS = '.pdf,.doc,.docx,.xls,.xlsx,.ppt,.pptx,.jpg,.jpeg,.png,.txt';

interface UploadModalProps {
  open: boolean;
  onClose: () => void;
  folders: FolderItem[];
  defaultFolderId?: number | null;
  onUploaded: (doc: DocumentItem) => void;
}

export const UploadModal: React.FC<UploadModalProps> = ({
  open,
  onClose,
  folders,
  defaultFolderId = null,
  onUploaded,
}) => {
  const { toast } = useToast();
  const { refreshUser } = useAuth();
  const inputRef = useRef<HTMLInputElement>(null);

  const [file, setFile] = useState<File | null>(null);
  const [folderId, setFolderId] = useState<string>(defaultFolderId ? String(defaultFolderId) : '');
  const [description, setDescription] = useState('');
  const [dragging, setDragging] = useState(false);
  const [uploading, setUploading] = useState(false);
  const [progress, setProgress] = useState(0);
  const [errorMsg, setErrorMsg] = useState<string | null>(null);

  const resetForm = () => {
    setFile(null);
    setDescription('');
    setProgress(0);
    setErrorMsg(null);
  };

  const handleClose = () => {
    if (uploading) return;
    resetForm();
    onClose();
  };

  const handleFileSelect = (selected: File | null) => {
    setErrorMsg(null);
    if (!selected) return;
    if (selected.size > 25 * 1024 * 1024) {
      setErrorMsg('File exceeds the 25 MB maximum upload limit.');
      return;
    }
    setFile(selected);
  };

  const handleUpload = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!file) {
      setErrorMsg('Please select a file to upload.');
      return;
    }

    setUploading(true);
    setProgress(0);
    setErrorMsg(null);

    const formData = new FormData();
    formData.append('file', file);
    if (folderId) formData.append('folderId', folderId);
    if (description.trim()) formData.append('description', description.trim());

    try {
      const { data } = await apiClient.post<DocumentItem>('/documents/upload', formData, {
        headers: { 'Content-Type': 'multipart/form-data' },
        onUploadProgress: (evt) => {
          if (evt.total) {
            setProgress(Math.round((evt.loaded * 100) / evt.total));
          }
        },
      });
      await refreshUser();
      toast('Document uploaded securely', {
        description: `${data.displayName} (${formatBytes(data.sizeBytes)})`,
        variant: 'success',
      });
      onUploaded(data);
      resetForm();
      onClose();
    } catch (err) {
      setErrorMsg(extractApiError(err, 'Failed to upload document.'));
    } finally {
      setUploading(false);
    }
  };

  return (
    <Modal
      open={open}
      onClose={handleClose}
      title="Upload Document"
      description="Files are validated by signature and stored privately in your vault."
    >
      <form onSubmit={handleUpload} className="space-y-4">
        <div
          onDragOver={(e) => {
            e.preventDefault();
            setDragging(true);
          }}
          onDragLeave={() => setDragging(false)}
          onDrop={(e) => {
            e.preventDefault();
            setDragging(false);
            handleFileSelect(e.dataTransfer.files?.[0] ?? null);
          }}
          onClick={() => inputRef.current?.click()}
          className={cn(
            'flex cursor-pointer flex-col items-center justify-center rounded-xl border-2 border-dashed px-6 py-8 text-center transition-colors',
            dragging ? 'border-blue-500 bg-blue-50/70' : 'border-slate-200 bg-slate-50/70 hover:border-slate-300'
          )}
        >
          <input
            ref={inputRef}
            type="file"
            accept={ACCEPTED_EXTENSIONS}
            className="hidden"
            onChange={(e) => handleFileSelect(e.target.files?.[0] ?? null)}
          />
          {file ? (
            <div className="flex items-center gap-3">
              <FileCheck2 className="h-8 w-8 text-emerald-600" />
              <div className="text-left">
                <p className="text-sm font-medium text-slate-900">{file.name}</p>
                <p className="text-xs text-slate-500">{formatBytes(file.size)}</p>
              </div>
              <button
                type="button"
                onClick={(e) => {
                  e.stopPropagation();
                  setFile(null);
                }}
                aria-label="Clear file"
                className="rounded-md p-1 text-slate-400 hover:bg-slate-200 hover:text-slate-700"
              >
                <X className="h-4 w-4" />
              </button>
            </div>
          ) : (
            <>
              <UploadCloud className="h-10 w-10 text-blue-600" />
              <p className="mt-2 text-sm font-medium text-slate-800">
                Drag and drop a file here, or click to browse
              </p>
              <p className="mt-1 text-xs text-slate-500">
                PDF, DOC/DOCX, XLS/XLSX, PPT/PPTX, JPG, PNG, TXT — up to 25 MB
              </p>
            </>
          )}
        </div>

        <div className="space-y-1.5">
          <label htmlFor="upload-folder" className="block text-sm font-medium text-slate-700">
            Destination Folder
          </label>
          <select
            id="upload-folder"
            value={folderId}
            onChange={(e) => setFolderId(e.target.value)}
            className="h-10 w-full rounded-lg border border-slate-200 bg-white px-3 text-sm text-slate-900 focus:border-blue-600 focus:outline-none focus:ring-2 focus:ring-blue-600/20"
          >
            <option value="">Root Vault (No folder)</option>
            {folders.map((f) => (
              <option key={f.id} value={f.id}>
                {f.name}
              </option>
            ))}
          </select>
        </div>

        <div className="space-y-1.5">
          <label htmlFor="upload-desc" className="block text-sm font-medium text-slate-700">
            Description (optional)
          </label>
          <textarea
            id="upload-desc"
            rows={2}
            maxLength={500}
            value={description}
            onChange={(e) => setDescription(e.target.value)}
            placeholder="Add context or notes about this document..."
            className="w-full rounded-lg border border-slate-200 bg-white px-3 py-2 text-sm text-slate-900 placeholder:text-slate-400 focus:border-blue-600 focus:outline-none focus:ring-2 focus:ring-blue-600/20"
          />
        </div>

        {uploading && (
          <div className="space-y-1.5">
            <div className="flex justify-between text-xs font-medium text-slate-600">
              <span>Uploading & verifying signature...</span>
              <span>{progress}%</span>
            </div>
            <div className="h-2 w-full overflow-hidden rounded-full bg-slate-100">
              <div
                className="h-full rounded-full bg-blue-600 transition-all"
                style={{ width: `${progress}%` }}
              />
            </div>
          </div>
        )}

        {errorMsg && (
          <div className="rounded-lg border border-rose-200 bg-rose-50 px-3.5 py-2.5 text-sm text-rose-700">
            {errorMsg}
          </div>
        )}

        <div className="flex justify-end gap-2 pt-2">
          <Button type="button" variant="outline" onClick={handleClose} disabled={uploading}>
            Cancel
          </Button>
          <Button type="submit" variant="accent" loading={uploading} disabled={!file}>
            Upload Securely
          </Button>
        </div>
      </form>
    </Modal>
  );
};
