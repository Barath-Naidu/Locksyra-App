import React, { createContext, useCallback, useContext, useEffect, useState } from 'react';
import { apiClient, clearAuthTokens, getAccessToken, getRefreshToken, setAuthTokens } from '@/api/client';
import type { AuthResponse, UserProfile } from '@/types/api';

interface AuthContextValue {
  user: UserProfile | null;
  loading: boolean;
  isAuthenticated: boolean;
  applyAuthResponse: (res: AuthResponse) => void;
  refreshUser: () => Promise<void>;
  logout: () => Promise<void>;
}

const AuthContext = createContext<AuthContextValue | undefined>(undefined);

export const AuthProvider: React.FC<{ children: React.ReactNode }> = ({ children }) => {
  const [user, setUser] = useState<UserProfile | null>(null);
  const [loading, setLoading] = useState(true);

  const refreshUser = useCallback(async () => {
    const token = getAccessToken();
    if (!token) {
      setUser(null);
      setLoading(false);
      return;
    }
    try {
      const { data } = await apiClient.get<UserProfile>('/users/me');
      setUser(data);
    } catch {
      clearAuthTokens();
      setUser(null);
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    refreshUser();
  }, [refreshUser]);

  useEffect(() => {
    const handleExpired = () => {
      clearAuthTokens();
      setUser(null);
    };
    window.addEventListener('sv:auth-expired', handleExpired);
    return () => window.removeEventListener('sv:auth-expired', handleExpired);
  }, []);

  const applyAuthResponse = useCallback((res: AuthResponse) => {
    if (res.accessToken && res.refreshToken) {
      setAuthTokens(res.accessToken, res.refreshToken);
    }
    if (res.user) {
      setUser(res.user);
    }
  }, []);

  const logout = useCallback(async () => {
    const refreshToken = getRefreshToken();
    try {
      if (refreshToken) {
        await apiClient.post('/auth/logout', { refreshToken });
      }
    } catch {
      // Ignore logout network errors while clearing local session
    } finally {
      clearAuthTokens();
      setUser(null);
    }
  }, []);

  return (
    <AuthContext.Provider
      value={{
        user,
        loading,
        isAuthenticated: !!user,
        applyAuthResponse,
        refreshUser,
        logout,
      }}
    >
      {children}
    </AuthContext.Provider>
  );
};

export function useAuth() {
  const ctx = useContext(AuthContext);
  if (!ctx) throw new Error('useAuth must be used inside AuthProvider');
  return ctx;
}
