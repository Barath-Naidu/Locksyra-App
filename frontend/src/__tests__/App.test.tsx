import { describe, it, expect, beforeEach, vi } from 'vitest';
import { render, screen, fireEvent, waitFor } from '@testing-library/react';
import { MemoryRouter, Route, Routes } from 'react-router-dom';
import { AuthProvider } from '@/context/AuthContext';
import { ToastProvider } from '@/context/ToastContext';
import { LandingPage } from '@/pages/LandingPage';
import { LoginPage } from '@/pages/LoginPage';
import { RegisterPage } from '@/pages/RegisterPage';
import { NotFoundPage } from '@/pages/NotFoundPage';
import { SecuritySettingsPage } from '@/pages/SecuritySettingsPage';
import { ProtectedRoute } from '@/components/ProtectedRoute';
import { apiClient, setAuthTokens } from '@/api/client';
import { formatBytes } from '@/lib/utils';

describe('Utility formatting', () => {
  it('formats byte sizes cleanly', () => {
    expect(formatBytes(0)).toBe('0 B');
    expect(formatBytes(1024)).toBe('1.0 KB');
    expect(formatBytes(5 * 1024 * 1024)).toBe('5.0 MB');
  });
});

describe('Locksyra Public & Auth Pages', () => {
  beforeEach(() => {
    localStorage.clear();
    vi.restoreAllMocks();
  });

  it('renders LandingPage with Locksyra branding and CTA actions', () => {
    render(
      <MemoryRouter>
        <ToastProvider>
          <AuthProvider>
            <LandingPage />
          </AuthProvider>
        </ToastProvider>
      </MemoryRouter>
    );
    expect(screen.getAllByText(/Locksyra/i).length).toBeGreaterThan(0);
    expect(screen.getAllByText(/Your Documents\. Your Control\. Your Security\./i).length).toBeGreaterThan(0);
    expect(screen.getByText(/Start Free Vault/i)).toBeInTheDocument();
  });

  it('validates RegisterPage form inputs', async () => {
    render(
      <MemoryRouter>
        <ToastProvider>
          <AuthProvider>
            <RegisterPage />
          </AuthProvider>
        </ToastProvider>
      </MemoryRouter>
    );

    fireEvent.click(screen.getByRole('button', { name: /Create Account/i }));

    await waitFor(() => {
      expect(screen.getByText(/Full name must be at least 2 characters/i)).toBeInTheDocument();
      expect(screen.getByText(/Please enter a valid email address/i)).toBeInTheDocument();
    });
  });

  it('validates LoginPage inputs and renders passkey option', async () => {
    render(
      <MemoryRouter>
        <ToastProvider>
          <AuthProvider>
            <LoginPage />
          </AuthProvider>
        </ToastProvider>
      </MemoryRouter>
    );

    expect(screen.getByRole('button', { name: /Sign in with Passkey/i })).toBeInTheDocument();
    fireEvent.click(screen.getByRole('button', { name: /^Sign In$/i }));

    await waitFor(() => {
      expect(screen.getByText(/Please enter a valid email address/i)).toBeInTheDocument();
      expect(screen.getByText(/Password is required/i)).toBeInTheDocument();
    });
  });

  it('redirects unauthenticated users from ProtectedRoute to /login', async () => {
    render(
      <MemoryRouter initialEntries={['/dashboard']}>
        <ToastProvider>
          <AuthProvider>
            <Routes>
              <Route
                path="/dashboard"
                element={
                  <ProtectedRoute>
                    <div>Secret Dashboard</div>
                  </ProtectedRoute>
                }
              />
              <Route path="/login" element={<div>Login Screen</div>} />
            </Routes>
          </AuthProvider>
        </ToastProvider>
      </MemoryRouter>
    );

    await waitFor(() => {
      expect(screen.getByText('Login Screen')).toBeInTheDocument();
    });
  });

  it('renders NotFoundPage cleanly', () => {
    render(
      <MemoryRouter>
        <NotFoundPage />
      </MemoryRouter>
    );
    expect(screen.getByText(/404 — Page Not Found/i)).toBeInTheDocument();
  });

  it('requires current password and TOTP code when disabling 2FA in SecuritySettingsPage', async () => {
    setAuthTokens('access-token-test', 'refresh-token-test');
    vi.spyOn(apiClient, 'get').mockImplementation((url: string) => {
      if (url === '/users/me') {
        return Promise.resolve({
          data: {
            id: 1,
            email: 'user@locksyra.app',
            fullName: 'Vault User',
            avatarUrl: null,
            role: 'USER',
            emailVerified: true,
            twoFactorEnabled: true,
            hasPassword: true,
            oauthProvider: null,
            storageQuotaBytes: 1024,
            storageUsedBytes: 0,
            createdAt: new Date().toISOString(),
          },
        });
      }
      return Promise.resolve({ data: [] });
    });
    const postSpy = vi.spyOn(apiClient, 'post').mockResolvedValue({ data: { twoFactorEnabled: false } });

    render(
      <MemoryRouter>
        <ToastProvider>
          <AuthProvider>
            <SecuritySettingsPage />
          </AuthProvider>
        </ToastProvider>
      </MemoryRouter>
    );

    const codeInput = await screen.findByLabelText(/6-Digit Code/i);
    const passwordInput = document.getElementById('disable-2fa-password') as HTMLInputElement;
    expect(passwordInput).toBeTruthy();
    fireEvent.change(passwordInput, { target: { value: 'VaultPass123' } });
    fireEvent.change(codeInput, { target: { value: '654321' } });
    fireEvent.click(screen.getByRole('button', { name: /Disable 2FA/i }));

    await waitFor(() => {
      expect(postSpy).toHaveBeenCalledWith('/users/me/2fa/disable', {
        currentPassword: 'VaultPass123',
        code: '654321',
      });
    });
  });

  it('calls backend cancel endpoint when cancelling pending 2FA setup in SecuritySettingsPage', async () => {
    setAuthTokens('access-token-test', 'refresh-token-test');
    vi.spyOn(apiClient, 'get').mockImplementation((url: string) => {
      if (url === '/users/me') {
        return Promise.resolve({
          data: {
            id: 1,
            email: 'user@locksyra.app',
            fullName: 'Vault User',
            avatarUrl: null,
            role: 'USER',
            emailVerified: true,
            twoFactorEnabled: false,
            hasPassword: true,
            oauthProvider: null,
            storageQuotaBytes: 1024,
            storageUsedBytes: 0,
            createdAt: new Date().toISOString(),
          },
        });
      }
      return Promise.resolve({ data: [] });
    });

    const postSpy = vi.spyOn(apiClient, 'post').mockImplementation((url: string) => {
      if (url === '/users/me/2fa/setup') {
        return Promise.resolve({
          data: {
            secret: 'JBSWY3DPEHPK3PXP',
            otpAuthUri: 'otpauth://totp/Locksyra:user@locksyra.app?secret=JBSWY3DPEHPK3PXP&issuer=Locksyra',
          },
        });
      }
      return Promise.resolve({ data: { message: 'Pending two-factor setup cancelled.' } });
    });

    render(
      <MemoryRouter>
        <ToastProvider>
          <AuthProvider>
            <SecuritySettingsPage />
          </AuthProvider>
        </ToastProvider>
      </MemoryRouter>
    );

    const startButton = await screen.findByRole('button', { name: /Set Up 2FA/i });
    fireEvent.click(startButton);

    const cancelButton = await screen.findByRole('button', { name: /^Cancel$/i });
    fireEvent.click(cancelButton);

    await waitFor(() => {
      expect(postSpy).toHaveBeenCalledWith('/users/me/2fa/cancel');
      expect(screen.getByRole('button', { name: /Set Up 2FA/i })).toBeInTheDocument();
    });
  });
});
