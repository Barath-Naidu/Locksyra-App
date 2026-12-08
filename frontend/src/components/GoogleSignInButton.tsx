import React, { useEffect, useRef } from 'react';
import { useNavigate } from 'react-router-dom';
import { apiClient } from '@/api/client';
import { useAuth } from '@/context/AuthContext';
import { useToast } from '@/context/ToastContext';
import { extractApiError } from '@/lib/utils';
import type { AuthResponse } from '@/types/api';

declare global {
  interface Window {
    google?: {
      accounts?: {
        id?: {
          initialize: (config: {
            client_id: string;
            callback: (response: { credential: string }) => void;
          }) => void;
          renderButton: (
            el: HTMLElement,
            options: { theme?: string; size?: string; width?: string | number; text?: string }
          ) => void;
        };
      };
    };
  }
}

export const GoogleSignInButton: React.FC<{
  onMfaRequired?: (mfaToken: string) => void;
  onError?: (message: string) => void;
}> = ({ onMfaRequired, onError }) => {
  const clientId = import.meta.env.VITE_GOOGLE_CLIENT_ID as string | undefined;
  const containerRef = useRef<HTMLDivElement>(null);
  const navigate = useNavigate();
  const { applyAuthResponse } = useAuth();
  const { toast } = useToast();

  useEffect(() => {
    if (!clientId || !containerRef.current) return;

    const initGoogle = () => {
      if (!window.google?.accounts?.id || !containerRef.current) return;
      window.google.accounts.id.initialize({
        client_id: clientId,
        callback: async ({ credential }) => {
          try {
            const { data } = await apiClient.post<AuthResponse>('/auth/oauth/google', {
              idToken: credential,
            });
            if (data.requiresTwoFactor && data.mfaToken) {
              onMfaRequired?.(data.mfaToken);
              return;
            }
            applyAuthResponse(data);
            toast('Signed in with Google', { variant: 'success' });
            navigate('/dashboard', { replace: true });
          } catch (err) {
            onError?.(extractApiError(err, 'Google Sign-In failed.'));
          }
        },
      });
      containerRef.current.innerHTML = '';
      window.google.accounts.id.renderButton(containerRef.current, {
        theme: 'outline',
        size: 'large',
        width: 340,
        text: 'continue_with',
      });
    };

    if (window.google?.accounts?.id) {
      initGoogle();
      return;
    }

    const script = document.createElement('script');
    script.src = 'https://accounts.google.com/gsi/client';
    script.async = true;
    script.defer = true;
    script.onload = initGoogle;
    document.head.appendChild(script);
  }, [clientId, applyAuthResponse, navigate, toast, onMfaRequired, onError]);

  if (!clientId) return null;

  return <div ref={containerRef} className="flex justify-center pt-1" />;
};
