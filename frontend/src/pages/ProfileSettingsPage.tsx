import React, { useState } from 'react';
import { CheckCircle2, Mail, AlertTriangle } from 'lucide-react';
import { apiClient } from '@/api/client';
import { AppShell } from '@/components/AppShell';
import { Card, CardContent, CardHeader, CardTitle } from '@/components/ui/Card';
import { Button } from '@/components/ui/Button';
import { Input } from '@/components/ui/Input';
import { Badge } from '@/components/ui/Badge';
import { useAuth } from '@/context/AuthContext';
import { useToast } from '@/context/ToastContext';
import { extractApiError, formatBytes, formatDateTime } from '@/lib/utils';
import { usePageTitle } from '@/lib/usePageTitle';

export const ProfileSettingsPage: React.FC = () => {
  usePageTitle('Profile Settings');
  const { user, refreshUser } = useAuth();
  const { toast } = useToast();

  const [fullName, setFullName] = useState(user?.fullName || '');
  const [avatarUrl, setAvatarUrl] = useState(user?.avatarUrl || '');
  const [saving, setSaving] = useState(false);
  const [resending, setResending] = useState(false);

  const handleSave = async (e: React.FormEvent) => {
    e.preventDefault();
    setSaving(true);
    try {
      await apiClient.put('/users/me', {
        fullName: fullName.trim(),
        avatarUrl: avatarUrl.trim() || null,
      });
      await refreshUser();
      toast('Profile updated', { variant: 'success' });
    } catch (err) {
      toast(extractApiError(err, 'Failed to update profile'), { variant: 'error' });
    } finally {
      setSaving(false);
    }
  };

  const handleResendVerification = async () => {
    setResending(true);
    try {
      await apiClient.post('/auth/resend-verification');
      toast('Verification email dispatched', {
        description: 'Check your inbox (or server logs in dev mode) for the verification link.',
        variant: 'success',
      });
    } catch (err) {
      toast(extractApiError(err, 'Could not resend verification email'), { variant: 'error' });
    } finally {
      setResending(false);
    }
  };

  return (
    <AppShell>
      <div className="mx-auto max-w-3xl space-y-6">
        <div>
          <h1 className="text-2xl font-bold tracking-tight text-slate-900">Profile Settings</h1>
          <p className="mt-1 text-sm text-slate-500">
            Manage your account identity, email verification, and storage allocation.
          </p>
        </div>

        <Card>
          <CardHeader>
            <CardTitle>Personal Information</CardTitle>
          </CardHeader>
          <CardContent>
            <form onSubmit={handleSave} className="space-y-4">
              <Input
                label="Full Name"
                required
                value={fullName}
                onChange={(e) => setFullName(e.target.value)}
              />

              <Input
                label="Email Address"
                value={user?.email || ''}
                disabled
                hint="Primary email address used for authentication and document sharing."
              />

              <Input
                label="Avatar URL (optional)"
                type="url"
                value={avatarUrl}
                onChange={(e) => setAvatarUrl(e.target.value)}
                placeholder="https://example.com/avatar.jpg"
              />

              <div className="flex justify-end pt-2">
                <Button type="submit" variant="accent" loading={saving}>
                  Save Profile
                </Button>
              </div>
            </form>
          </CardContent>
        </Card>

        <Card>
          <CardHeader>
            <CardTitle>Account Status & Quota</CardTitle>
          </CardHeader>
          <CardContent className="space-y-4">
            <div className="flex flex-wrap items-center justify-between gap-3 rounded-xl border border-slate-200 p-4">
              <div className="flex items-center gap-3">
                <Mail className="h-5 w-5 text-slate-500" />
                <div>
                  <p className="text-sm font-medium text-slate-900">Email Verification</p>
                  <p className="text-xs text-slate-500">{user?.email}</p>
                </div>
              </div>
              {user?.emailVerified ? (
                <Badge variant="success">
                  <CheckCircle2 className="h-3.5 w-3.5" />
                  Verified
                </Badge>
              ) : (
                <div className="flex items-center gap-2">
                  <Badge variant="warning">
                    <AlertTriangle className="h-3.5 w-3.5" />
                    Unverified
                  </Badge>
                  <Button size="sm" variant="outline" loading={resending} onClick={handleResendVerification}>
                    Resend Link
                  </Button>
                </div>
              )}
            </div>

            <div className="grid gap-4 text-sm sm:grid-cols-3">
              <div className="rounded-xl bg-slate-50 p-3.5">
                <p className="text-xs text-slate-500">Account Role</p>
                <p className="mt-1 font-semibold text-slate-900">{user?.role}</p>
              </div>
              <div className="rounded-xl bg-slate-50 p-3.5">
                <p className="text-xs text-slate-500">Storage Used</p>
                <p className="mt-1 font-semibold text-slate-900">
                  {formatBytes(user?.storageUsedBytes ?? 0)} / {formatBytes(user?.storageQuotaBytes ?? 0)}
                </p>
              </div>
              <div className="rounded-xl bg-slate-50 p-3.5">
                <p className="text-xs text-slate-500">Member Since</p>
                <p className="mt-1 font-semibold text-slate-900">{formatDateTime(user?.createdAt)}</p>
              </div>
            </div>
          </CardContent>
        </Card>
      </div>
    </AppShell>
  );
};
