import { useQuery } from '@tanstack/react-query';
import { useParams } from 'react-router-dom';
import { api, type LeaderboardsView } from '../../api';
import { QueryErrorNotice } from '../../shared/ui/components';
import { LeaderboardsPanel } from './LeaderboardsPanel';

/** S32: organizer leaderboards (Most runs, Most wickets, MVP). */
export function LeaderboardsPage() {
  const { tid } = useParams();
  const q = useQuery({
    queryKey: ['leaderboards', tid],
    queryFn: () => api<LeaderboardsView>(`/api/v1/tournaments/${tid}/leaderboards`),
  });

  if (!q.data) {
    if (q.error) return <QueryErrorNotice error={q.error} fallback="Could not load leaderboards." retry={q.refetch} />;
    return <p className="muted">Loading leaderboards…</p>;
  }
  return <LeaderboardsPanel data={q.data} />;
}
