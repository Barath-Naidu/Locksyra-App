import React, { useEffect, useRef, useState } from 'react';
import { Link, useSearchParams } from 'react-router-dom';
import { CheckCircle2, AlertCircle, Loader2 } from 'lucide-react';
import { apiClient } from '@/api/client';
import { Button } from '@/components/ui/Button';
import { LocksyraLogo } from '@/components/LocksyraLogo';
import { useAuth } from '@/context/AuthContext';
import { usePageTitle } from '@/lib/usePageTitle';
import { extractApiError } from '@/lib/utils';

export const VerifyEmailPage: React.FC = () => {
  usePageTitle('Verify Email');
  const [params] = useSearchParams();
  const { refreshUser } = useAuth();
  const token = params.get('token') || '';
  const [status, setStatus] = useState<'loading' | 'success' | 'error'>('loading');
  const [message, setMessage] = useState('Verifying your email address...');
  const submittedTokenRef = useRef<string | null>(null);

  useEffect(() => {
    if (!token) {
      setStatus('error');
      setMessage('Verification token is missing.');
      return;
    }
    if (submittedTokenRef.current === token) {
      return;
    }
    submittedTokenRef.current = token;

    apiClient
      .post('/auth/verify-email', { token })
      .then(async () => {
        await refreshUser();
        setStatus('success');
        setMessage('Your email address has been verified.');
      })
      .catch((err) => {
        setStatus('error');
        setMessage(extractApiError(err, 'Verification link is invalid or expired.'));
      });
  }, [token, refreshUser]);

  return (
    <div className="flex min-h-screen items-center justify-center bg-slate-50 px-4">
      <div className="w-full max-w-md rounded-2xl border border-slate-200 bg-white p-8 text-center shadow-sm">
        <div className="mb-4 flex justify-center">
          <LocksyraLogo size="lg" />
        </div>
        {status === 'loading' && <Loader2 className="mx-auto h-8 w-8 animate-spin text-blue-600" />}
        {status === 'success' && <CheckCircle2 className="mx-auto h-10 w-10 text-emerald-600" />}
        {status === 'error' && <AlertCircle className="mx-auto h-10 w-10 text-rose-600" />}
        <h1 className="mt-4 text-xl font-bold text-slate-900">Email Verification</h1>
        <p className="mt-2 text-sm text-slate-600">{message}</p>
        <Link to="/dashboard" className="mt-6 block">
          <Button variant="accent" className="w-full">
            Continue to Vault
          </Button>
        </Link>
      </div>
    </div>
  );
};
