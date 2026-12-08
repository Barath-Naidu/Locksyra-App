import React, { useState } from 'react';
import { Link, NavLink, useNavigate } from 'react-router-dom';
import {
  LayoutDashboard,
  FileText,
  FolderOpen,
  Share2,
  Activity,
  UserCog,
  KeyRound,
  LogOut,
  Search,
  Upload,
  Menu,
  X,
  AlertTriangle,
} from 'lucide-react';
import { useAuth } from '@/context/AuthContext';
import { Button } from '@/components/ui/Button';
import { LocksyraLogo } from '@/components/LocksyraLogo';
import { cn, formatBytes } from '@/lib/utils';

interface AppShellProps {
  children: React.ReactNode;
  onQuickUpload?: () => void;
  onGlobalSearch?: (query: string) => void;
}

const NAV_ITEMS = [
  { to: '/dashboard', label: 'Dashboard', icon: LayoutDashboard },
  { to: '/documents', label: 'My Documents', icon: FileText },
  { to: '/folders', label: 'Folders', icon: FolderOpen },
  { to: '/shared', label: 'Shared Documents', icon: Share2 },
  { to: '/activity', label: 'Recent Activity', icon: Activity },
];

const SETTINGS_ITEMS = [
  { to: '/settings/profile', label: 'Profile Settings', icon: UserCog },
  { to: '/settings/security', label: 'Security Settings', icon: KeyRound },
];

export const AppShell: React.FC<AppShellProps> = ({
  children,
  onQuickUpload,
  onGlobalSearch,
}) => {
  const { user, logout } = useAuth();
  const navigate = useNavigate();
  const [sidebarOpen, setSidebarOpen] = useState(false);
  const [searchValue, setSearchValue] = useState('');

  const usedPct = user
    ? Math.min(100, Math.round((user.storageUsedBytes / Math.max(1, user.storageQuotaBytes)) * 100))
    : 0;

  const handleSearchSubmit = (e: React.FormEvent) => {
    e.preventDefault();
    if (onGlobalSearch) {
      onGlobalSearch(searchValue);
    } else {
      navigate(`/documents?q=${encodeURIComponent(searchValue.trim())}`);
    }
  };

  const handleLogout = async () => {
    navigate('/login', { replace: true });
    await logout();
  };

  const renderSidebarContent = () => (
    <div className="flex h-full flex-col justify-between bg-slate-950 text-slate-200">
      <div>
        <div className="flex h-16 items-center justify-between border-b border-slate-800/80 px-5">
          <Link to="/dashboard" className="flex items-center">
            <LocksyraLogo darkText={false} showTagline />
          </Link>
          <button
            type="button"
            className="rounded-lg p-1 text-slate-400 hover:bg-slate-800 hover:text-white lg:hidden"
            onClick={() => setSidebarOpen(false)}
            aria-label="Close navigation"
          >
            <X className="h-5 w-5" />
          </button>
        </div>

        <div className="p-4">
          <Button
            variant="accent"
            className="w-full justify-center gap-2"
            onClick={() => {
              setSidebarOpen(false);
              if (onQuickUpload) onQuickUpload();
              else navigate('/documents?upload=1');
            }}
          >
            <Upload className="h-4 w-4" />
            Upload Document
          </Button>
        </div>

        <nav className="space-y-1 px-3">
          <p className="px-3 pb-1 text-[11px] font-semibold uppercase tracking-wider text-slate-500">
            Workspace
          </p>
          {NAV_ITEMS.map(({ to, label, icon: Icon }) => (
            <NavLink
              key={to}
              to={to}
              onClick={() => setSidebarOpen(false)}
              className={({ isActive }) =>
                cn(
                  'flex items-center gap-3 rounded-lg px-3 py-2.5 text-sm font-medium transition-colors',
                  isActive
                    ? 'bg-blue-600/15 text-blue-400'
                    : 'text-slate-300 hover:bg-slate-900 hover:text-white'
                )
              }
            >
              <Icon className="h-4 w-4 shrink-0" />
              {label}
            </NavLink>
          ))}

          <p className="px-3 pt-5 pb-1 text-[11px] font-semibold uppercase tracking-wider text-slate-500">
            Account
          </p>
          {SETTINGS_ITEMS.map(({ to, label, icon: Icon }) => (
            <NavLink
              key={to}
              to={to}
              onClick={() => setSidebarOpen(false)}
              className={({ isActive }) =>
                cn(
                  'flex items-center gap-3 rounded-lg px-3 py-2.5 text-sm font-medium transition-colors',
                  isActive
                    ? 'bg-blue-600/15 text-blue-400'
                    : 'text-slate-300 hover:bg-slate-900 hover:text-white'
                )
              }
            >
              <Icon className="h-4 w-4 shrink-0" />
              {label}
            </NavLink>
          ))}
        </nav>
      </div>

      <div className="space-y-4 border-t border-slate-800/80 p-4">
        <div className="rounded-xl bg-slate-900/90 p-3.5">
          <div className="flex items-center justify-between text-xs">
            <span className="font-medium text-slate-300">Vault Storage</span>
            <span className="font-mono text-slate-400">{usedPct}%</span>
          </div>
          <div className="mt-2 h-1.5 w-full overflow-hidden rounded-full bg-slate-800">
            <div
              className={cn(
                'h-full rounded-full transition-all',
                usedPct > 85 ? 'bg-rose-500' : 'bg-blue-500'
              )}
              style={{ width: `${usedPct}%` }}
            />
          </div>
          <p className="mt-2 text-[11px] text-slate-400">
            {formatBytes(user?.storageUsedBytes ?? 0)} of {formatBytes(user?.storageQuotaBytes ?? 0)} used
          </p>
        </div>

        <div className="flex items-center justify-between gap-2">
          <div className="flex min-w-0 items-center gap-2.5">
            {user?.avatarUrl ? (
              <img
                src={user.avatarUrl}
                alt={user.fullName}
                className="h-9 w-9 rounded-full object-cover ring-1 ring-slate-700"
              />
            ) : (
              <div className="flex h-9 w-9 shrink-0 items-center justify-center rounded-full bg-slate-800 text-xs font-semibold text-white ring-1 ring-slate-700">
                {user?.fullName?.slice(0, 2).toUpperCase() || 'SV'}
              </div>
            )}
            <div className="min-w-0">
              <p className="truncate text-sm font-medium text-white">{user?.fullName}</p>
              <p className="truncate text-xs text-slate-400">{user?.email}</p>
            </div>
          </div>
          <button
            type="button"
            onClick={handleLogout}
            title="Sign out"
            aria-label="Sign out"
            className="rounded-lg p-2 text-slate-400 hover:bg-slate-800 hover:text-white"
          >
            <LogOut className="h-4 w-4" />
          </button>
        </div>
      </div>
    </div>
  );

  return (
    <div className="flex min-h-screen bg-slate-50">
      {/* Desktop Sidebar */}
      <aside className="hidden w-64 shrink-0 lg:block">{renderSidebarContent()}</aside>

      {/* Mobile Sidebar */}
      {sidebarOpen && (
        <div className="fixed inset-0 z-50 flex lg:hidden">
          <div
            className="fixed inset-0 bg-slate-900/60"
            onClick={() => setSidebarOpen(false)}
          />
          <aside className="relative z-10 w-72 max-w-[85vw]">{renderSidebarContent()}</aside>
        </div>
      )}

      {/* Main Content */}
      <div className="flex min-w-0 flex-1 flex-col">
        <header className="sticky top-0 z-30 flex h-16 items-center justify-between gap-4 border-b border-slate-200 bg-white/90 px-4 backdrop-blur-sm sm:px-6">
          <div className="flex flex-1 items-center gap-3">
            <button
              type="button"
              onClick={() => setSidebarOpen(true)}
              className="rounded-lg p-2 text-slate-600 hover:bg-slate-100 lg:hidden"
              aria-label="Open menu"
            >
              <Menu className="h-5 w-5" />
            </button>
            <form onSubmit={handleSearchSubmit} className="relative w-full max-w-md">
              <Search className="pointer-events-none absolute top-1/2 left-3 h-4 w-4 -translate-y-1/2 text-slate-400" />
              <input
                type="search"
                value={searchValue}
                onChange={(e) => setSearchValue(e.target.value)}
                placeholder="Search documents by name or description..."
                className="h-9 w-full rounded-lg border border-slate-200 bg-slate-50 pr-3 pl-9 text-sm text-slate-900 placeholder:text-slate-400 focus:border-blue-500 focus:bg-white focus:outline-none focus:ring-2 focus:ring-blue-500/20"
              />
            </form>
          </div>

          <div className="flex items-center gap-3">
            {user && !user.emailVerified && (
              <Link
                to="/settings/profile"
                className="hidden items-center gap-1.5 rounded-full border border-amber-200 bg-amber-50 px-3 py-1 text-xs font-medium text-amber-800 hover:bg-amber-100 sm:inline-flex"
              >
                <AlertTriangle className="h-3.5 w-3.5" />
                Verify Email
              </Link>
            )}
            <Button
              variant="outline"
              size="sm"
              className="hidden sm:inline-flex"
              onClick={() => (onQuickUpload ? onQuickUpload() : navigate('/documents?upload=1'))}
            >
              <Upload className="h-3.5 w-3.5" />
              Quick Upload
            </Button>
          </div>
        </header>

        <main className="mx-auto w-full max-w-7xl flex-1 p-4 sm:p-6 lg:p-8">{children}</main>
      </div>
    </div>
  );
};
