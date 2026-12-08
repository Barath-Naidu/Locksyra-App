import React from 'react';
import { Link } from 'react-router-dom';
import { ShieldOff, ArrowLeft } from 'lucide-react';
import { Button } from '@/components/ui/Button';
import { usePageTitle } from '@/lib/usePageTitle';

export const NotFoundPage: React.FC = () => {
  usePageTitle('Page Not Found');
  return (
  <div className="flex min-h-screen flex-col items-center justify-center bg-slate-50 px-4 text-center">
    <div className="flex h-14 w-14 items-center justify-center rounded-2xl bg-slate-200 text-slate-700">
      <ShieldOff className="h-7 w-7" />
    </div>
    <h1 className="mt-5 text-3xl font-bold text-slate-900">404 — Page Not Found</h1>
    <p className="mt-2 max-w-md text-sm text-slate-500">
      The vault route you requested does not exist or may have been moved.
    </p>
    <div className="mt-6 flex gap-3">
      <Link to="/dashboard">
        <Button variant="accent">
          <ArrowLeft className="h-4 w-4" />
          Back to Dashboard
        </Button>
      </Link>
      <Link to="/">
        <Button variant="outline">Home</Button>
      </Link>
    </div>
  </div>
  );
};
