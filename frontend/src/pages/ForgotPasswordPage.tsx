import React, { useState } from 'react';
import { Link } from 'react-router-dom';
import { MailCheck, ArrowLeft } from 'lucide-react';
import { apiClient } from '@/api/client';
import { Button } from '@/components/ui/Button';
import { Input } from '@/components/ui/Input';
import { LocksyraLogo } from '@/components/LocksyraLogo';
import { usePageTitle } from '@/lib/usePageTitle';
import { extractApiError } from '@/lib/utils';

export const ForgotPasswordPage: React.FC = () => {
  usePageTitle('Forgot Password');
  const [email, setEmail] = useState('');
  const [submitted, setSubmitted] = useState(false);
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState<string | null>(null);

  const handleSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    setLoading(true);
    setError(null);
    try {
      await apiClient.post('/auth/forgot-password', { email: email.trim() });
      setSubmitted(true);
    } catch (err) {
      setError(extractApiError(err, 'Could not process request.'));
    } finally {
      setLoading(false);
    }
  };

  return (
    <div className="flex min-h-screen items-center justify-center bg-slate-50 px-4 py-12">
      <div className="w-full max-w-md space-y-6">
        <div className="text-center">
          <Link to="/" className="inline-flex items-center">
            <LocksyraLogo size="lg" />
          </Link>
          <h1 className="mt-4 text-2xl font-bold text-slate-900">Reset your password</h1>
          <p className="mt-1 text-sm text-slate-500">
            Enter your account email and we&apos;ll send reset instructions.
          </p>
        </div>

        <div className="rounded-2xl border border-slate-200 bg-white p-6 shadow-sm sm:p-8">
          {submitted ? (
            <div className="space-y-4 text-center">
              <div className="mx-auto flex h-12 w-12 items-center justify-center rounded-full bg-emerald-50 text-emerald-600">
                <MailCheck className="h-6 w-6" />
              </div>
              <h2 className="text-base font-semibold text-slate-900">Check your inbox</h2>
              <p className="text-sm text-slate-500">
                If an account exists for <span className="font-medium text-slate-800">{email}</span>,
                we&apos;ve sent a password reset link (valid for 1 hour).
              </p>
              <Link to="/login" className="block pt-2">
                <Button variant="outline" className="w-full">
                  <ArrowLeft className="h-4 w-4" />
                  Return to Sign In
                </Button>
              </Link>
            </div>
          ) : (
            <form onSubmit={handleSubmit} className="space-y-4">
              <Input
                label="Email Address"
                type="email"
                required
                value={email}
                onChange={(e) => setEmail(e.target.value)}
                placeholder="you@example.com"
              />
              {error && (
                <div className="rounded-lg border border-rose-200 bg-rose-50 px-3.5 py-2.5 text-sm text-rose-700">
                  {error}
                </div>
              )}
              <Button type="submit" variant="accent" className="w-full" loading={loading}>
                Send Reset Link
              </Button>
              <Link to="/login" className="block text-center text-sm font-medium text-slate-600 hover:text-slate-900">
                Back to Sign In
              </Link>
            </form>
          )}
        </div>
      </div>
    </div>
  );
};
