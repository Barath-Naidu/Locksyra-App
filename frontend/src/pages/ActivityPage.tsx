import React, { useCallback, useEffect, useState } from 'react';
import { Activity, Shield } from 'lucide-react';
import { apiClient } from '@/api/client';
import { AppShell } from '@/components/AppShell';
import { Card } from '@/components/ui/Card';
import { Button } from '@/components/ui/Button';
import { Badge } from '@/components/ui/Badge';
import { useToast } from '@/context/ToastContext';
import { extractApiError, formatDateTime } from '@/lib/utils';
import { usePageTitle } from '@/lib/usePageTitle';
import { Skeleton } from '@/components/ui/Skeleton';
import type { ActivityPage as ActivityPageResponse } from '@/types/api';

const ACTION_OPTIONS = [
  { value: '', label: 'All Events' },
  { value: 'DOCUMENT_UPLOADED', label: 'Document Uploaded' },
  { value: 'DOCUMENT_DOWNLOADED', label: 'Document Downloaded' },
  { value: 'DOCUMENT_PREVIEWED', label: 'Document Previewed' },
  { value: 'DOCUMENT_SHARED', label: 'Document Shared' },
  { value: 'SHARE_ACCESSED', label: 'Share Accessed' },
  { value: 'SHARE_REVOKED', label: 'Share Revoked' },
  { value: 'DOCUMENT_DELETED', label: 'Document Deleted' },
  { value: 'USER_LOGIN', label: 'Sign In' },
  { value: 'TWO_FACTOR_ENABLED', label: '2FA Enabled' },
];

export const ActivityPage: React.FC = () => {
  usePageTitle('Recent Activity');
  const { toast } = useToast();
  const [actionFilter, setActionFilter] = useState('');
  const [page, setPage] = useState(0);
  const [data, setData] = useState<ActivityPageResponse | null>(null);
  const [loading, setLoading] = useState(true);

  const loadActivity = useCallback(async () => {
    setLoading(true);
    try {
      const res = await apiClient.get<ActivityPageResponse>('/activity', {
        params: {
          action: actionFilter || undefined,
          page,
          size: 20,
        },
      });
      setData(res.data);
    } catch (err) {
      toast(extractApiError(err, 'Failed to load activity log'), { variant: 'error' });
    } finally {
      setLoading(false);
    }
  }, [actionFilter, page, toast]);

  useEffect(() => {
    loadActivity();
  }, [loadActivity]);

  return (
    <AppShell>
      <div className="space-y-6">
        <div className="flex flex-wrap items-center justify-between gap-4">
          <div>
            <h1 className="text-2xl font-bold tracking-tight text-slate-900">Recent Activity</h1>
            <p className="mt-1 text-sm text-slate-500">
              Complete security audit trail of logins, file operations, and share accesses.
            </p>
          </div>
          <select
            aria-label="Filter activity by event type"
            value={actionFilter}
            onChange={(e) => {
              setActionFilter(e.target.value);
              setPage(0);
            }}
            className="h-9 rounded-lg border border-slate-200 bg-white px-3 text-sm text-slate-700"
          >
            {ACTION_OPTIONS.map((opt) => (
              <option key={opt.value} value={opt.value}>
                {opt.label}
              </option>
            ))}
          </select>
        </div>

        <Card className="overflow-hidden">
          {loading ? (
            <div className="space-y-3 p-5">
              <Skeleton className="h-10 w-full" />
              <Skeleton className="h-10 w-full" />
              <Skeleton className="h-10 w-full" />
            </div>
          ) : !data || data.items.length === 0 ? (
            <div className="flex flex-col items-center justify-center px-6 py-14 text-center">
              <Activity className="h-10 w-10 text-slate-300" />
              <p className="mt-3 text-sm font-medium text-slate-800">No activity recorded</p>
            </div>
          ) : (
            <>
              <div className="overflow-x-auto">
                <table className="w-full text-left text-sm">
                  <thead className="border-b border-slate-200 bg-slate-50 text-xs font-semibold uppercase tracking-wider text-slate-500">
                    <tr>
                      <th className="px-5 py-3">Event</th>
                      <th className="px-4 py-3">Details</th>
                      <th className="px-4 py-3">IP Address</th>
                      <th className="px-5 py-3 text-right">Timestamp</th>
                    </tr>
                  </thead>
                  <tbody className="divide-y divide-slate-100">
                    {data.items.map((item) => (
                      <tr key={item.id} className="hover:bg-slate-50/70">
                        <td className="px-5 py-3.5">
                          <Badge variant={item.action.includes('DELETED') || item.action.includes('REVOKED') ? 'warning' : 'info'}>
                            <Shield className="h-3 w-3" />
                            {item.action.replace(/_/g, ' ')}
                          </Badge>
                        </td>
                        <td className="px-4 py-3.5 text-slate-700">
                          {item.details || item.documentName || '—'}
                        </td>
                        <td className="px-4 py-3.5 font-mono text-xs text-slate-500">
                          {item.ipAddress || 'unknown'}
                        </td>
                        <td className="px-5 py-3.5 text-right text-xs text-slate-500">
                          {formatDateTime(item.createdAt)}
                        </td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>

              {data.totalPages > 1 && (
                <div className="flex items-center justify-between border-t border-slate-100 px-5 py-3 text-xs text-slate-600">
                  <span>
                    Page {data.page + 1} of {data.totalPages} ({data.totalElements} events)
                  </span>
                  <div className="flex gap-2">
                    <Button
                      size="sm"
                      variant="outline"
                      disabled={page === 0}
                      onClick={() => setPage((p) => Math.max(0, p - 1))}
                    >
                      Previous
                    </Button>
                    <Button
                      size="sm"
                      variant="outline"
                      disabled={page + 1 >= data.totalPages}
                      onClick={() => setPage((p) => p + 1)}
                    >
                      Next
                    </Button>
                  </div>
                </div>
              )}
            </>
          )}
        </Card>
      </div>
    </AppShell>
  );
};
