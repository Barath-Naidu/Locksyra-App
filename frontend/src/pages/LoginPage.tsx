import React, { useState } from 'react';
import { Link, useLocation, useNavigate } from 'react-router-dom';
import { useForm } from 'react-hook-form';
import { z } from 'zod';
import { zodResolver } from '@hookform/resolvers/zod';
import { Fingerprint, KeyRound } from 'lucide-react';
import { apiClient } from '@/api/client';
import { useAuth } from '@/context/AuthContext';
import { useToast } from '@/context/ToastContext';
import { Button } from '@/components/ui/Button';
import { Input } from '@/components/ui/Input';
import { LocksyraLogo } from '@/components/LocksyraLogo';
import { usePageTitle } from '@/lib/usePageTitle';
import { extractApiError } from '@/lib/utils';
import { base64UrlToUint8Array, bufferToBase64Url } from '@/lib/webauthn';
import { GoogleSignInButton } from '@/components/GoogleSignInButton';
import type { AuthResponse } from '@/types/api';

const loginSchema = z.object({
  email: z.string().email('Please enter a valid email address'),
  password: z.string().min(1, 'Password is required'),
});

type LoginFormValues = z.infer<typeof loginSchema>;

export const LoginPage: React.FC = () => {
  usePageTitle('Sign In');
  const navigate = useNavigate();
  const location = useLocation();
  const { applyAuthResponse } = useAuth();
  const { toast } = useToast();

  const fromPath = (location.state as { from?: { pathname?: string } })?.from?.pathname || '/dashboard';

  const [serverError, setServerError] = useState<string | null>(null);
  const [mfaToken, setMfaToken] = useState<string | null>(null);
  const [mfaCode, setMfaCode] = useState('');
  const [mfaSubmitting, setMfaSubmitting] = useState(false);
  const [passkeyLoading, setPasskeyLoading] = useState(false);

  const {
    register,
    handleSubmit,
    getValues,
    formState: { errors, isSubmitting },
  } = useForm<LoginFormValues>({
    resolver: zodResolver(loginSchema),
  });

  const onSubmit = async (values: LoginFormValues) => {
    setServerError(null);
    try {
      const { data } = await apiClient.post<AuthResponse>('/auth/login', values);
      if (data.requiresTwoFactor && data.mfaToken) {
        setMfaToken(data.mfaToken);
        return;
      }
      applyAuthResponse(data);
      toast('Welcome back', { variant: 'success' });
      navigate(fromPath, { replace: true });
    } catch (err) {
      setServerError(extractApiError(err, 'Invalid email or password.'));
    }
  };

  const handleMfaVerify = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!mfaToken) return;
    setServerError(null);
    setMfaSubmitting(true);
    try {
      const { data } = await apiClient.post<AuthResponse>('/auth/2fa/verify-login', {
        mfaToken,
        code: mfaCode.trim(),
      });
      applyAuthResponse(data);
      toast('Two-factor authentication verified', { variant: 'success' });
      navigate(fromPath, { replace: true });
    } catch (err) {
      setServerError(extractApiError(err, 'Invalid 6-digit code.'));
    } finally {
      setMfaSubmitting(false);
    }
  };

  const handlePasskeySignIn = async () => {
    if (!window.PublicKeyCredential) {
      setServerError('WebAuthn passkeys are not supported in this browser.');
      return;
    }
    setServerError(null);
    setPasskeyLoading(true);
    try {
      const email = getValues('email')?.trim() || undefined;
      const { data: options } = await apiClient.post<{
        challenge: string;
        rpId: string;
        allowCredentialIds: string[];
      }>('/auth/webauthn/login/options', { email });

      const assertion = (await navigator.credentials.get({
        publicKey: {
          challenge: base64UrlToUint8Array(options.challenge),
          rpId: options.rpId,
          allowCredentials: options.allowCredentialIds.map((id) => ({
            id: base64UrlToUint8Array(id),
            type: 'public-key' as const,
          })),
          userVerification: 'preferred',
          timeout: 60000,
        },
      })) as PublicKeyCredential | null;

      if (!assertion) {
        throw new Error('Passkey authentication was cancelled.');
      }

      const response = assertion.response as AuthenticatorAssertionResponse;
      const { data: auth } = await apiClient.post<AuthResponse>('/auth/webauthn/login/verify', {
        challenge: options.challenge,
        credentialId: bufferToBase64Url(assertion.rawId),
        clientDataJSON: bufferToBase64Url(response.clientDataJSON),
        authenticatorData: bufferToBase64Url(response.authenticatorData),
        signature: bufferToBase64Url(response.signature),
      });

      applyAuthResponse(auth);
      toast('Signed in with Passkey', { variant: 'success' });
      navigate(fromPath, { replace: true });
    } catch (err) {
      setServerError(extractApiError(err, 'Passkey sign-in failed.'));
    } finally {
      setPasskeyLoading(false);
    }
  };

  return (
    <div className="flex min-h-screen items-center justify-center bg-slate-50 px-4 py-12">
      <div className="w-full max-w-md space-y-6">
        <div className="text-center">
          <Link to="/" className="inline-flex items-center">
            <LocksyraLogo size="lg" />
          </Link>
          <h1 className="mt-4 text-2xl font-bold text-slate-900">
            {mfaToken ? 'Two-factor verification' : 'Sign in to Locksyra'}
          </h1>
          {!mfaToken && (
            <p className="mt-1 text-sm text-slate-500">
              Don&apos;t have an account?{' '}
              <Link to="/register" className="font-medium text-blue-600 hover:text-blue-700">
                Create one
              </Link>
            </p>
          )}
        </div>

        <div className="rounded-2xl border border-slate-200 bg-white p-6 shadow-sm sm:p-8">
          {mfaToken ? (
            <form onSubmit={handleMfaVerify} className="space-y-4">
              <div className="flex items-center gap-3 rounded-xl bg-blue-50 p-3 text-sm text-blue-800">
                <KeyRound className="h-5 w-5 shrink-0" />
                <span>Enter the 6-digit code from your authenticator app.</span>
              </div>

              <Input
                label="6-Digit Verification Code"
                inputMode="numeric"
                maxLength={6}
                placeholder="123456"
                value={mfaCode}
                onChange={(e) => setMfaCode(e.target.value)}
                required
              />

              {serverError && (
                <div className="rounded-lg border border-rose-200 bg-rose-50 px-3.5 py-2.5 text-sm text-rose-700">
                  {serverError}
                </div>
              )}

              <Button type="submit" variant="accent" className="w-full" loading={mfaSubmitting}>
                Verify & Sign In
              </Button>
              <Button
                type="button"
                variant="ghost"
                className="w-full"
                onClick={() => {
                  setMfaToken(null);
                  setMfaCode('');
                  setServerError(null);
                }}
              >
                Back to password login
              </Button>
            </form>
          ) : (
            <div className="space-y-5">
              <form onSubmit={handleSubmit(onSubmit)} className="space-y-4" noValidate>
                <Input
                  label="Email Address"
                  type="email"
                  autoComplete="email"
                  placeholder="you@example.com"
                  error={errors.email?.message}
                  {...register('email')}
                />

                <div>
                  <Input
                    label="Password"
                    type="password"
                    autoComplete="current-password"
                    placeholder="••••••••"
                    error={errors.password?.message}
                    {...register('password')}
                  />
                  <div className="mt-1.5 text-right">
                    <Link
                      to="/forgot-password"
                      className="text-xs font-medium text-blue-600 hover:text-blue-700"
                    >
                      Forgot password?
                    </Link>
                  </div>
                </div>

                {serverError && (
                  <div className="rounded-lg border border-rose-200 bg-rose-50 px-3.5 py-2.5 text-sm text-rose-700">
                    {serverError}
                  </div>
                )}

                <Button type="submit" variant="accent" className="w-full" loading={isSubmitting}>
                  Sign In
                </Button>
              </form>

              <div className="relative">
                <div className="absolute inset-0 flex items-center">
                  <div className="w-full border-t border-slate-200" />
                </div>
                <div className="relative flex justify-center text-xs uppercase">
                  <span className="bg-white px-2 text-slate-400">Or continue with</span>
                </div>
              </div>

              <Button
                type="button"
                variant="outline"
                className="w-full"
                loading={passkeyLoading}
                onClick={handlePasskeySignIn}
              >
                <Fingerprint className="h-4 w-4 text-blue-600" />
                Sign in with Passkey
              </Button>

              <GoogleSignInButton
                onMfaRequired={(token) => setMfaToken(token)}
                onError={(msg) => setServerError(msg)}
              />
            </div>
          )}
        </div>
      </div>
    </div>
  );
};
