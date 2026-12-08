import React, { useState } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import { useForm } from 'react-hook-form';
import { z } from 'zod';
import { zodResolver } from '@hookform/resolvers/zod';
import { CheckCircle2 } from 'lucide-react';
import { apiClient } from '@/api/client';
import { useAuth } from '@/context/AuthContext';
import { useToast } from '@/context/ToastContext';
import { Button } from '@/components/ui/Button';
import { Input } from '@/components/ui/Input';
import { LocksyraLogo } from '@/components/LocksyraLogo';
import { GoogleSignInButton } from '@/components/GoogleSignInButton';
import { usePageTitle } from '@/lib/usePageTitle';
import { extractApiError } from '@/lib/utils';
import type { AuthResponse } from '@/types/api';

const registerSchema = z
  .object({
    fullName: z.string().min(2, 'Full name must be at least 2 characters').max(120),
    email: z.string().email('Please enter a valid email address'),
    password: z
      .string()
      .min(8, 'Password must be at least 8 characters')
      .regex(/^(?=.*[a-z])(?=.*[A-Z])(?=.*\d).+$/, 'Include uppercase, lowercase, and a number'),
    confirmPassword: z.string(),
  })
  .refine((vals) => vals.password === vals.confirmPassword, {
    message: 'Passwords do not match',
    path: ['confirmPassword'],
  });

type RegisterFormValues = z.infer<typeof registerSchema>;

export const RegisterPage: React.FC = () => {
  usePageTitle('Create Account');
  const navigate = useNavigate();
  const { applyAuthResponse } = useAuth();
  const { toast } = useToast();
  const [serverError, setServerError] = useState<string | null>(null);

  const {
    register,
    handleSubmit,
    watch,
    formState: { errors, isSubmitting },
  } = useForm<RegisterFormValues>({
    resolver: zodResolver(registerSchema),
  });

  const passwordVal = watch('password') || '';

  const onSubmit = async (values: RegisterFormValues) => {
    setServerError(null);
    try {
      const { data } = await apiClient.post<AuthResponse>('/auth/register', {
        fullName: values.fullName,
        email: values.email,
        password: values.password,
      });
      applyAuthResponse(data);
      toast('Vault created successfully', {
        description: 'Check your email or profile settings to verify your address.',
        variant: 'success',
      });
      navigate('/dashboard');
    } catch (err) {
      setServerError(extractApiError(err, 'Registration failed.'));
    }
  };

  return (
    <div className="flex min-h-screen items-center justify-center bg-slate-50 px-4 py-12">
      <div className="w-full max-w-md space-y-6">
        <div className="text-center">
          <Link to="/" className="inline-flex items-center">
            <LocksyraLogo size="lg" />
          </Link>
          <h1 className="mt-4 text-2xl font-bold text-slate-900">Create your Locksyra account</h1>
          <p className="mt-1 text-sm text-slate-500">
            Your Documents. Your Control. Your Security. · Already have an account?{' '}
            <Link to="/login" className="font-medium text-blue-600 hover:text-blue-700">
              Sign in
            </Link>
          </p>
        </div>

        <div className="rounded-2xl border border-slate-200 bg-white p-6 shadow-sm sm:p-8">
          <form onSubmit={handleSubmit(onSubmit)} className="space-y-4" noValidate>
            <Input
              label="Full Name"
              autoComplete="name"
              placeholder="Barath Kumar"
              error={errors.fullName?.message}
              {...register('fullName')}
            />

            <Input
              label="Email Address"
              type="email"
              autoComplete="email"
              placeholder="you@example.com"
              error={errors.email?.message}
              {...register('email')}
            />

            <Input
              label="Password"
              type="password"
              autoComplete="new-password"
              placeholder="••••••••"
              error={errors.password?.message}
              {...register('password')}
            />

            <div className="grid grid-cols-2 gap-2 rounded-lg bg-slate-50 p-3 text-xs text-slate-600">
              <span className={`flex items-center gap-1.5 ${passwordVal.length >= 8 ? 'text-emerald-600' : ''}`}>
                <CheckCircle2 className="h-3.5 w-3.5" /> 8+ characters
              </span>
              <span className={`flex items-center gap-1.5 ${/[A-Z]/.test(passwordVal) ? 'text-emerald-600' : ''}`}>
                <CheckCircle2 className="h-3.5 w-3.5" /> Uppercase letter
              </span>
              <span className={`flex items-center gap-1.5 ${/[a-z]/.test(passwordVal) ? 'text-emerald-600' : ''}`}>
                <CheckCircle2 className="h-3.5 w-3.5" /> Lowercase letter
              </span>
              <span className={`flex items-center gap-1.5 ${/\d/.test(passwordVal) ? 'text-emerald-600' : ''}`}>
                <CheckCircle2 className="h-3.5 w-3.5" /> At least 1 digit
              </span>
            </div>

            <Input
              label="Confirm Password"
              type="password"
              autoComplete="new-password"
              placeholder="••••••••"
              error={errors.confirmPassword?.message}
              {...register('confirmPassword')}
            />

            {serverError && (
              <div className="rounded-lg border border-rose-200 bg-rose-50 px-3.5 py-2.5 text-sm text-rose-700">
                {serverError}
              </div>
            )}

            <Button type="submit" variant="accent" className="w-full" loading={isSubmitting}>
              Create Account
            </Button>
            <GoogleSignInButton onError={(msg) => setServerError(msg)} />
          </form>
        </div>
      </div>
    </div>
  );
};
