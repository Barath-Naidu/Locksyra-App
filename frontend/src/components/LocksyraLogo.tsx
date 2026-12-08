import React from 'react';
import { cn } from '@/lib/utils';

export const LocksyraLogo: React.FC<{
  darkText?: boolean;
  showTagline?: boolean;
  size?: 'sm' | 'md' | 'lg';
  className?: string;
}> = ({ darkText = true, showTagline = false, size = 'md', className }) => {
  const iconSize = size === 'sm' ? 'h-8 w-8' : size === 'lg' ? 'h-11 w-11' : 'h-9 w-9';
  const textSize = size === 'sm' ? 'text-base' : size === 'lg' ? 'text-2xl' : 'text-lg';

  return (
    <div className={cn('inline-flex items-center gap-2.5', className)}>
      <div
        className={cn(
          'flex shrink-0 items-center justify-center rounded-xl bg-gradient-to-br from-blue-600 to-indigo-700 text-white shadow-sm ring-1 ring-white/10',
          iconSize
        )}
      >
        <svg viewBox="0 0 24 24" fill="none" className="h-5 w-5" aria-hidden="true">
          <path
            d="M12 3L19 6V11.5C19 16 16 19.9 12 21C8 19.9 5 16 5 11.5V6L12 3Z"
            stroke="currentColor"
            strokeWidth="2"
            strokeLinejoin="round"
          />
          <rect x="9.5" y="10.5" width="5" height="4.5" rx="1" fill="currentColor" />
          <path d="M10.5 10.5V9a1.5 1.5 0 0 1 3 0v1.5" stroke="currentColor" strokeWidth="1.6" />
        </svg>
      </div>
      <div className="text-left">
        <span
          className={cn(
            'block font-bold tracking-tight',
            textSize,
            darkText ? 'text-slate-900' : 'text-white'
          )}
        >
          Locksyra
        </span>
        {showTagline && (
          <span
            className={cn(
              'block text-[10px] font-medium uppercase tracking-wider',
              darkText ? 'text-slate-500' : 'text-slate-400'
            )}
          >
            Your Documents. Your Control.
          </span>
        )}
      </div>
    </div>
  );
};
