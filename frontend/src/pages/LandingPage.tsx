import React from 'react';
import { Link } from 'react-router-dom';
import {
  Shield,
  Lock,
  FileCheck2,
  Share2,
  FolderKanban,
  Activity,
  KeyRound,
  ArrowRight,
  CheckCircle2,
} from 'lucide-react';
import { useAuth } from '@/context/AuthContext';
import { Button } from '@/components/ui/Button';
import { LocksyraLogo } from '@/components/LocksyraLogo';
import { usePageTitle } from '@/lib/usePageTitle';

const FEATURES = [
  {
    icon: Lock,
    title: 'Zero-Trust Access Control',
    description:
      'Every API request derives ownership strictly from verified JWT security contexts with BCrypt-hashed credentials and rotating refresh tokens.',
  },
  {
    icon: FileCheck2,
    title: 'Magic-Byte File Verification',
    description:
      'Uploads are inspected beyond file extensions—verifying actual binary headers and OOXML archive structures to reject spoofed files.',
  },
  {
    icon: Share2,
    title: 'Expiring & Scoped Shares',
    description:
      'Share documents with registered users or via cryptographic time-limited links with strict View-Only or Download permissions.',
  },
  {
    icon: KeyRound,
    title: '2FA & FIDO2 Passkeys',
    description:
      'Protect your vault with RFC 6238 authenticator apps (TOTP) and hardware-backed WebAuthn passkeys.',
  },
  {
    icon: FolderKanban,
    title: 'Structured Folder Hierarchy',
    description:
      'Organize tax records, contracts, and personal IDs into nested folders with instant search, type filters, and inline previews.',
  },
  {
    icon: Activity,
    title: 'Full Audit Trail',
    description:
      'Track every upload, download, preview, share grant, and security setting change with timestamped IP metadata.',
  },
];

export const LandingPage: React.FC = () => {
  const { isAuthenticated } = useAuth();
  usePageTitle('Your Documents. Your Control. Your Security.');

  return (
    <div className="min-h-screen bg-slate-950 text-slate-100">
      <header className="border-b border-slate-800/80 bg-slate-950/90 backdrop-blur-md">
        <div className="mx-auto flex h-16 max-w-6xl items-center justify-between px-4 sm:px-6">
          <Link to="/" className="flex items-center">
            <LocksyraLogo darkText={false} />
          </Link>
          <div className="flex items-center gap-3">
            {isAuthenticated ? (
              <Link to="/dashboard">
                <Button variant="accent">
                  Open Dashboard
                  <ArrowRight className="h-4 w-4" />
                </Button>
              </Link>
            ) : (
              <>
                <Link to="/login">
                  <Button variant="ghost" className="text-slate-300 hover:bg-slate-800 hover:text-white">
                    Sign In
                  </Button>
                </Link>
                <Link to="/register">
                  <Button variant="accent">Create Vault</Button>
                </Link>
              </>
            )}
          </div>
        </div>
      </header>

      <main>
        <section className="relative overflow-hidden border-b border-slate-800/60 py-20 sm:py-28">
          <div className="pointer-events-none absolute inset-0 bg-[radial-gradient(ellipse_at_top,_rgba(37,99,235,0.22),_transparent_60%)]" />
          <div className="relative mx-auto max-w-5xl px-4 text-center sm:px-6">
            <div className="mb-6 inline-flex items-center gap-2 rounded-full border border-blue-500/30 bg-blue-500/10 px-3.5 py-1 text-xs font-medium text-blue-300">
              <Shield className="h-3.5 w-3.5" />
              Your Documents. Your Control. Your Security.
            </div>
            <h1 className="text-4xl font-bold tracking-tight text-white sm:text-6xl">
              Your private documents,
              <span className="block text-blue-400">vaulted with Locksyra.</span>
            </h1>
            <p className="mx-auto mt-6 max-w-2xl text-base leading-relaxed text-slate-300 sm:text-lg">
              Store, organize, preview, and share sensitive PDFs, Office records, and images with
              zero-public-URL private storage, SHA-256 integrity checksums, 2FA, and expiring links.
            </p>
            <div className="mt-9 flex flex-wrap items-center justify-center gap-4">
              <Link to={isAuthenticated ? '/dashboard' : '/register'}>
                <Button variant="accent" size="lg">
                  {isAuthenticated ? 'Go to My Vault' : 'Start Free Vault'}
                  <ArrowRight className="h-4 w-4" />
                </Button>
              </Link>
              {!isAuthenticated && (
                <Link to="/login">
                  <Button
                    variant="outline"
                    size="lg"
                    className="border-slate-700 bg-slate-900 text-slate-200 hover:bg-slate-800 hover:text-white"
                  >
                    Sign In to Existing Account
                  </Button>
                </Link>
              )}
            </div>

            <div className="mt-12 flex flex-wrap items-center justify-center gap-x-8 gap-y-3 text-xs text-slate-400">
              <span className="flex items-center gap-1.5">
                <CheckCircle2 className="h-4 w-4 text-emerald-400" />
                BCrypt + JWT Rotation
              </span>
              <span className="flex items-center gap-1.5">
                <CheckCircle2 className="h-4 w-4 text-emerald-400" />
                Private S3 & Local Vault Storage
              </span>
              <span className="flex items-center gap-1.5">
                <CheckCircle2 className="h-4 w-4 text-emerald-400" />
                WebAuthn Passkeys & TOTP 2FA
              </span>
            </div>
          </div>
        </section>

        <section className="mx-auto max-w-6xl px-4 py-20 sm:px-6">
          <div className="mb-12 text-center">
            <h2 className="text-2xl font-bold text-white sm:text-3xl">
              Built with security engineering at every layer
            </h2>
            <p className="mt-2 text-sm text-slate-400">
              Every upload, preview, and share link passes strict server-side authorization.
            </p>
          </div>
          <div className="grid gap-6 sm:grid-cols-2 lg:grid-cols-3">
            {FEATURES.map(({ icon: Icon, title, description }) => (
              <div
                key={title}
                className="rounded-2xl border border-slate-800 bg-slate-900/60 p-6 transition-colors hover:border-slate-700"
              >
                <div className="flex h-11 w-11 items-center justify-center rounded-xl bg-blue-600/15 text-blue-400">
                  <Icon className="h-5 w-5" />
                </div>
                <h3 className="mt-4 text-base font-semibold text-white">{title}</h3>
                <p className="mt-2 text-sm leading-relaxed text-slate-400">{description}</p>
              </div>
            ))}
          </div>
        </section>
      </main>

      <footer className="border-t border-slate-800/80 py-8 text-center text-xs text-slate-500">
        Locksyra — Your Documents. Your Control. Your Security.
      </footer>
    </div>
  );
};
