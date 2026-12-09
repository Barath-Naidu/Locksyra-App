import React, { useCallback, useEffect, useState } from 'react';
import { QRCodeSVG } from 'qrcode.react';
import {
  KeyRound,
  ShieldCheck,
  Fingerprint,
  Trash2,
  LogOut,
  Plus,
} from 'lucide-react';
import { apiClient } from '@/api/client';
import { AppShell } from '@/components/AppShell';
import { Card, CardContent, CardHeader, CardTitle } from '@/components/ui/Card';
import { Button } from '@/components/ui/Button';
import { Input } from '@/components/ui/Input';
import { Badge } from '@/components/ui/Badge';
import { Modal } from '@/components/ui/Modal';
import { useAuth } from '@/context/AuthContext';
import { useToast } from '@/context/ToastContext';
import { usePageTitle } from '@/lib/usePageTitle';
import { extractApiError, formatDateTime } from '@/lib/utils';
import { base64UrlToUint8Array, bufferToBase64Url } from '@/lib/webauthn';
import type { PasskeySummary } from '@/types/api';

interface SessionSummary {
  id: number;
  userAgent: string;
  ipAddress: string;
  expiresAt: string;
  createdAt: string;
}

export const SecuritySettingsPage: React.FC = () => {
  usePageTitle('Security Settings');
  const { user, refreshUser } = useAuth();
  const { toast } = useToast();

  // Password
  const [currentPassword, setCurrentPassword] = useState('');
  const [newPassword, setNewPassword] = useState('');
  const [confirmPassword, setConfirmPassword] = useState('');
  const [pwdLoading, setPwdLoading] = useState(false);

  // 2FA TOTP
  const [totpSetup, setTotpSetup] = useState<{ secret: string; otpAuthUri: string } | null>(null);
  const [totpCode, setTotpCode] = useState('');
  const [disablePassword, setDisablePassword] = useState('');
  const [disableCode, setDisableCode] = useState('');
  const [totpBusy, setTotpBusy] = useState(false);

  // Passkeys & Sessions
  const [passkeys, setPasskeys] = useState<PasskeySummary[]>([]);
  const [sessions, setSessions] = useState<SessionSummary[]>([]);
  const [passkeyLabel, setPasskeyLabel] = useState('MacBook Touch ID');
  const [passkeyBusy, setPasskeyBusy] = useState(false);
  const [deletePasskeyTarget, setDeletePasskeyTarget] = useState<PasskeySummary | null>(null);
  const [confirmRevokeAll, setConfirmRevokeAll] = useState(false);

  const loadSecurityLists = useCallback(async () => {
    try {
      const [pkRes, sessRes] = await Promise.all([
        apiClient.get<PasskeySummary[]>('/users/me/passkeys'),
        apiClient.get<SessionSummary[]>('/users/me/sessions'),
      ]);
      setPasskeys(pkRes.data);
      setSessions(sessRes.data);
    } catch {
      setPasskeys([]);
      setSessions([]);
    }
  }, []);

  useEffect(() => {
    loadSecurityLists();
  }, [loadSecurityLists]);

  const handlePasswordChange = async (e: React.FormEvent) => {
    e.preventDefault();
    if (newPassword !== confirmPassword) {
      toast('New passwords do not match', { variant: 'error' });
      return;
    }
    setPwdLoading(true);
    try {
      await apiClient.put('/users/me/password', {
        currentPassword: currentPassword || undefined,
        newPassword,
      });
      toast('Password updated successfully', { variant: 'success' });
      setCurrentPassword('');
      setNewPassword('');
      setConfirmPassword('');
      await refreshUser();
    } catch (err) {
      toast(extractApiError(err, 'Could not change password'), { variant: 'error' });
    } finally {
      setPwdLoading(false);
    }
  };

  const handleStart2FA = async () => {
    setTotpBusy(true);
    try {
      const { data } = await apiClient.post<{ secret: string; otpAuthUri: string }>('/users/me/2fa/setup');
      setTotpSetup(data);
    } catch (err) {
      toast(extractApiError(err, 'Could not initialize 2FA'), { variant: 'error' });
    } finally {
      setTotpBusy(false);
    }
  };

  const handleEnable2FA = async (e: React.FormEvent) => {
    e.preventDefault();
    setTotpBusy(true);
    try {
      await apiClient.post('/users/me/2fa/enable', { code: totpCode.trim() });
      toast('Two-factor authentication enabled', { variant: 'success' });
      setTotpSetup(null);
      setTotpCode('');
      await refreshUser();
    } catch (err) {
      toast(extractApiError(err, 'Invalid 6-digit code'), { variant: 'error' });
    } finally {
      setTotpBusy(false);
    }
  };

  const handleCancel2FASetup = async () => {
    setTotpBusy(true);
    try {
      await apiClient.post('/users/me/2fa/cancel');
      setTotpSetup(null);
      setTotpCode('');
    } catch (err) {
      toast(extractApiError(err, 'Could not cancel 2FA setup'), { variant: 'error' });
    } finally {
      setTotpBusy(false);
    }
  };

  const handleDisable2FA = async (e: React.FormEvent) => {
    e.preventDefault();
    setTotpBusy(true);
    try {
      await apiClient.post('/users/me/2fa/disable', {
        currentPassword: user?.hasPassword ? disablePassword : undefined,
        code: disableCode.trim(),
      });
      toast('Two-factor authentication disabled', { variant: 'info' });
      setDisablePassword('');
      setDisableCode('');
      await refreshUser();
    } catch (err) {
      toast(extractApiError(err, 'Invalid password or 6-digit code'), { variant: 'error' });
    } finally {
      setTotpBusy(false);
    }
  };

  const handleRegisterPasskey = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!window.PublicKeyCredential) {
      toast('WebAuthn is not supported in this browser', { variant: 'error' });
      return;
    }
    setPasskeyBusy(true);
    try {
      const { data: opts } = await apiClient.post<{
        challenge: string;
        rpId: string;
        rpName: string;
        userId: string;
        userEmail: string;
        userDisplayName: string;
        excludeCredentialIds: string[];
      }>('/users/me/passkeys/register/options');

      const credential = (await navigator.credentials.create({
        publicKey: {
          challenge: base64UrlToUint8Array(opts.challenge),
          rp: { id: opts.rpId, name: opts.rpName },
          user: {
            id: base64UrlToUint8Array(opts.userId),
            name: opts.userEmail,
            displayName: opts.userDisplayName,
          },
          pubKeyCredParams: [
            { alg: -7, type: 'public-key' },
            { alg: -257, type: 'public-key' },
          ],
          excludeCredentials: opts.excludeCredentialIds.map((id) => ({
            id: base64UrlToUint8Array(id),
            type: 'public-key' as const,
          })),
          authenticatorSelection: {
            residentKey: 'preferred',
            userVerification: 'preferred',
          },
          timeout: 60000,
        },
      })) as PublicKeyCredential | null;

      if (!credential) {
        throw new Error('Passkey registration was cancelled.');
      }

      const response = credential.response as AuthenticatorAttestationResponse;
      const transports = typeof response.getTransports === 'function' ? response.getTransports() : [];

      await apiClient.post('/users/me/passkeys/register/verify', {
        challenge: opts.challenge,
        credentialId: bufferToBase64Url(credential.rawId),
        clientDataJSON: bufferToBase64Url(response.clientDataJSON),
        attestationObject: bufferToBase64Url(response.attestationObject),
        label: passkeyLabel.trim() || 'Passkey',
        transports,
      });

      toast('Passkey registered successfully', { variant: 'success' });
      await loadSecurityLists();
    } catch (err) {
      toast(extractApiError(err, 'Passkey registration failed'), { variant: 'error' });
    } finally {
      setPasskeyBusy(false);
    }
  };

  const handleDeletePasskey = async () => {
    if (!deletePasskeyTarget) return;
    try {
      await apiClient.delete(`/users/me/passkeys/${deletePasskeyTarget.id}`);
      toast('Passkey removed', { variant: 'info' });
      setDeletePasskeyTarget(null);
      await loadSecurityLists();
    } catch (err) {
      toast(extractApiError(err, 'Could not remove passkey'), { variant: 'error' });
    }
  };

  const handleRevokeSession = async (sessionId: number) => {
    try {
      await apiClient.delete(`/users/me/sessions/${sessionId}`);
      toast('Session revoked', { variant: 'info' });
      await loadSecurityLists();
    } catch (err) {
      toast(extractApiError(err, 'Failed to revoke session'), { variant: 'error' });
    }
  };

  const handleRevokeAllSessions = async () => {
    try {
      await apiClient.post('/users/me/sessions/revoke-all');
      toast('All refresh sessions revoked', { variant: 'info' });
      setConfirmRevokeAll(false);
      await loadSecurityLists();
    } catch (err) {
      toast(extractApiError(err, 'Failed to revoke sessions'), { variant: 'error' });
    }
  };

  return (
    <AppShell>
      <div className="mx-auto max-w-3xl space-y-6">
        <div>
          <h1 className="text-2xl font-bold tracking-tight text-slate-900">Security Settings</h1>
          <p className="mt-1 text-sm text-slate-500">
            Configure your password, authenticator 2FA, WebAuthn passkeys, and active sessions.
          </p>
        </div>

        {/* Password */}
        <Card>
          <CardHeader>
            <CardTitle className="flex items-center gap-2">
              <KeyRound className="h-4 w-4 text-blue-600" />
              {user?.hasPassword ? 'Change Password' : 'Set Account Password'}
            </CardTitle>
          </CardHeader>
          <CardContent>
            <form onSubmit={handlePasswordChange} className="space-y-4">
              {user?.hasPassword && (
                <Input
                  label="Current Password"
                  type="password"
                  required
                  value={currentPassword}
                  onChange={(e) => setCurrentPassword(e.target.value)}
                />
              )}
              <div className="grid gap-4 sm:grid-cols-2">
                <Input
                  label="New Password"
                  type="password"
                  required
                  value={newPassword}
                  onChange={(e) => setNewPassword(e.target.value)}
                />
                <Input
                  label="Confirm New Password"
                  type="password"
                  required
                  value={confirmPassword}
                  onChange={(e) => setConfirmPassword(e.target.value)}
                />
              </div>
              <div className="flex justify-end">
                <Button type="submit" variant="accent" loading={pwdLoading}>
                  Update Password
                </Button>
              </div>
            </form>
          </CardContent>
        </Card>

        {/* Two-Factor Authentication */}
        <Card>
          <CardHeader className="flex-row items-center justify-between">
            <CardTitle className="flex items-center gap-2">
              <ShieldCheck className="h-4 w-4 text-emerald-600" />
              Two-Factor Authentication (TOTP)
            </CardTitle>
            <Badge variant={user?.twoFactorEnabled ? 'success' : 'default'}>
              {user?.twoFactorEnabled ? 'Enabled' : 'Disabled'}
            </Badge>
          </CardHeader>
          <CardContent className="space-y-4">
            {user?.twoFactorEnabled ? (
              <form onSubmit={handleDisable2FA} className="space-y-3">
                <p className="text-sm text-slate-600">
                  Two-factor authentication is protecting your account. To disable it, confirm your
                  {user.hasPassword ? ' current password and ' : ' '}
                  valid 6-digit authenticator code.
                </p>
                <div className="flex flex-wrap items-end gap-3">
                  {user.hasPassword && (
                    <div className="w-60">
                      <Input
                        id="disable-2fa-password"
                        label="Current Password"
                        type="password"
                        required
                        value={disablePassword}
                        onChange={(e) => setDisablePassword(e.target.value)}
                      />
                    </div>
                  )}
                  <div className="w-48">
                    <Input
                      id="disable-2fa-code"
                      label="6-Digit Code"
                      inputMode="numeric"
                      maxLength={6}
                      required
                      value={disableCode}
                      onChange={(e) => setDisableCode(e.target.value)}
                    />
                  </div>
                  <Button type="submit" variant="danger" loading={totpBusy}>
                    Disable 2FA
                  </Button>
                </div>
              </form>
            ) : totpSetup ? (
              <div className="space-y-4">
                <div className="flex flex-col items-center gap-4 rounded-xl border border-slate-200 bg-slate-50 p-5 sm:flex-row">
                  <div className="rounded-xl bg-white p-3 shadow-xs">
                    <QRCodeSVG value={totpSetup.otpAuthUri} size={140} />
                  </div>
                  <div className="space-y-2 text-sm">
                    <p className="font-medium text-slate-900">
                      Scan with Google Authenticator, 1Password, or Authy
                    </p>
                    <p className="text-xs text-slate-500">
                      Or enter this setup key manually:
                    </p>
                    <code className="block rounded-lg bg-slate-200/80 px-3 py-1.5 font-mono text-xs text-slate-800">
                      {totpSetup.secret}
                    </code>
                  </div>
                </div>
                <form onSubmit={handleEnable2FA} className="flex flex-wrap items-end gap-3">
                  <div className="w-52">
                    <Input
                      label="Verify 6-Digit Code"
                      inputMode="numeric"
                      maxLength={6}
                      placeholder="123456"
                      required
                      value={totpCode}
                      onChange={(e) => setTotpCode(e.target.value)}
                    />
                  </div>
                  <Button type="submit" variant="accent" loading={totpBusy}>
                    Activate 2FA
                  </Button>
                  <Button type="button" variant="outline" disabled={totpBusy} onClick={handleCancel2FASetup}>
                    Cancel
                  </Button>
                </form>
              </div>
            ) : (
              <div className="flex flex-wrap items-center justify-between gap-4">
                <p className="text-sm text-slate-600">
                  Add a second layer of security using a time-based 6-digit verification code.
                </p>
                <Button variant="accent" loading={totpBusy} onClick={handleStart2FA}>
                  Set Up 2FA
                </Button>
              </div>
            )}
          </CardContent>
        </Card>

        {/* Passkeys / WebAuthn */}
        <Card>
          <CardHeader>
            <CardTitle className="flex items-center gap-2">
              <Fingerprint className="h-4 w-4 text-blue-600" />
              Passkeys (WebAuthn / Touch ID)
            </CardTitle>
          </CardHeader>
          <CardContent className="space-y-4">
            <form onSubmit={handleRegisterPasskey} className="flex flex-wrap items-end gap-3">
              <div className="min-w-[220px] flex-1">
                <Input
                  label="Passkey Label"
                  value={passkeyLabel}
                  onChange={(e) => setPasskeyLabel(e.target.value)}
                  placeholder="MacBook Air Touch ID"
                />
              </div>
              <Button type="submit" variant="outline" loading={passkeyBusy}>
                <Plus className="h-4 w-4" />
                Register Passkey
              </Button>
            </form>

            {passkeys.length === 0 ? (
              <p className="text-sm text-slate-500">No passkeys registered yet.</p>
            ) : (
              <div className="divide-y divide-slate-100 rounded-xl border border-slate-200">
                {passkeys.map((pk) => (
                  <div key={pk.id} className="flex items-center justify-between px-4 py-3">
                    <div>
                      <p className="text-sm font-medium text-slate-900">{pk.label}</p>
                      <p className="text-xs text-slate-500">
                        Added {formatDateTime(pk.createdAt)}
                        {pk.lastUsedAt ? ` · Last used ${formatDateTime(pk.lastUsedAt)}` : ''}
                      </p>
                    </div>
                    <Button
                      variant="ghost"
                      size="icon"
                      className="text-rose-600 hover:bg-rose-50"
                      onClick={() => setDeletePasskeyTarget(pk)}
                      aria-label={`Remove passkey ${pk.label}`}
                    >
                      <Trash2 className="h-4 w-4" />
                    </Button>
                  </div>
                ))}
              </div>
            )}
          </CardContent>
        </Card>

        {/* Sessions */}
        <Card>
          <CardHeader className="flex-row items-center justify-between">
            <CardTitle>Active Sessions ({sessions.length})</CardTitle>
            {sessions.length > 0 && (
              <Button variant="outline" size="sm" onClick={() => setConfirmRevokeAll(true)}>
                <LogOut className="h-4 w-4" />
                Revoke All
              </Button>
            )}
          </CardHeader>
          <CardContent className="space-y-3">
            {sessions.length === 0 ? (
              <p className="text-sm text-slate-500">No active refresh sessions recorded.</p>
            ) : (
              <div className="divide-y divide-slate-100 rounded-xl border border-slate-200">
                {sessions.map((s) => (
                  <div key={s.id} className="flex flex-wrap items-center justify-between gap-3 px-4 py-3 text-sm">
                    <div className="min-w-0 flex-1">
                      <p className="truncate font-medium text-slate-900">{s.userAgent || 'Browser Session'}</p>
                      <p className="text-xs text-slate-500">
                        IP: {s.ipAddress} · Started {formatDateTime(s.createdAt)} · Expires {formatDateTime(s.expiresAt)}
                      </p>
                    </div>
                    <Button
                      variant="ghost"
                      size="sm"
                      className="text-rose-600 hover:bg-rose-50"
                      onClick={() => handleRevokeSession(s.id)}
                    >
                      Revoke
                    </Button>
                  </div>
                ))}
              </div>
            )}
          </CardContent>
        </Card>
      </div>

      <Modal
        open={!!deletePasskeyTarget}
        onClose={() => setDeletePasskeyTarget(null)}
        title="Remove Passkey"
        size="sm"
      >
        <div className="space-y-4">
          <p className="text-sm text-slate-700">
            Remove passkey <strong>{deletePasskeyTarget?.label}</strong>? You will no longer be able to sign in with it.
          </p>
          <div className="flex justify-end gap-2">
            <Button variant="outline" onClick={() => setDeletePasskeyTarget(null)}>Cancel</Button>
            <Button variant="danger" onClick={handleDeletePasskey}>Remove Passkey</Button>
          </div>
        </div>
      </Modal>

      <Modal
        open={confirmRevokeAll}
        onClose={() => setConfirmRevokeAll(false)}
        title="Revoke All Active Sessions"
        size="sm"
      >
        <div className="space-y-4">
          <p className="text-sm text-slate-700">
            This will revoke every active refresh token across all browsers and devices.
          </p>
          <div className="flex justify-end gap-2">
            <Button variant="outline" onClick={() => setConfirmRevokeAll(false)}>Cancel</Button>
            <Button variant="danger" onClick={handleRevokeAllSessions}>Revoke All Sessions</Button>
          </div>
        </div>
      </Modal>
    </AppShell>
  );
};
