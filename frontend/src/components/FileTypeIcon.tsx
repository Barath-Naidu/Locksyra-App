import React from 'react';
import {
  FileText,
  FileSpreadsheet,
  Presentation,
  Image as ImageIcon,
  File as FileIcon,
} from 'lucide-react';
import { cn } from '@/lib/utils';

export const FileTypeIcon: React.FC<{ extension: string; className?: string }> = ({
  extension,
  className,
}) => {
  const ext = extension.toLowerCase();

  if (ext === 'pdf') {
    return (
      <div className={cn('flex h-10 w-10 items-center justify-center rounded-lg bg-rose-50 text-rose-600', className)}>
        <FileText className="h-5 w-5" />
      </div>
    );
  }
  if (ext === 'doc' || ext === 'docx') {
    return (
      <div className={cn('flex h-10 w-10 items-center justify-center rounded-lg bg-blue-50 text-blue-600', className)}>
        <FileText className="h-5 w-5" />
      </div>
    );
  }
  if (ext === 'xls' || ext === 'xlsx') {
    return (
      <div className={cn('flex h-10 w-10 items-center justify-center rounded-lg bg-emerald-50 text-emerald-600', className)}>
        <FileSpreadsheet className="h-5 w-5" />
      </div>
    );
  }
  if (ext === 'ppt' || ext === 'pptx') {
    return (
      <div className={cn('flex h-10 w-10 items-center justify-center rounded-lg bg-orange-50 text-orange-600', className)}>
        <Presentation className="h-5 w-5" />
      </div>
    );
  }
  if (ext === 'jpg' || ext === 'jpeg' || ext === 'png') {
    return (
      <div className={cn('flex h-10 w-10 items-center justify-center rounded-lg bg-violet-50 text-violet-600', className)}>
        <ImageIcon className="h-5 w-5" />
      </div>
    );
  }
  return (
    <div className={cn('flex h-10 w-10 items-center justify-center rounded-lg bg-slate-100 text-slate-600', className)}>
      <FileIcon className="h-5 w-5" />
    </div>
  );
};
