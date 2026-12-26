import { useQuery } from '@tanstack/react-query';
import { useParams } from 'react-router-dom';
import { ApiError, api, type LeaderboardsView } from '../../api';
import { LeaderboardsPanel } from './LeaderboardsPanel';

/** S36: public viewer leaderboards (`/v/{code}/leaderboards`). */
export function PublicLeaderboardsPage() {
  const { code } = useParams();
  const q = useQuery({
    queryKey: ['public-leaderboards', code],
    queryFn: () => api<LeaderboardsView>(`/api/v1/viewer/${encodeURIComponent(code ?? '')}/leaderboards`),
    refetchInterval: 15_000,
  });

  if (q.isError) {
    return (
      <div className="viewer-screen public-leaderboards-screen">
        <div className="alert error" role="alert">
          {q.error instanceof ApiError ? q.error.message : 'Could not load leaderboards.'}
        </div>
      </div>
    );
  }
  if (!q.data) return <p className="muted">Loading leaderboards…</p>;
  return (
    <div className="viewer-screen public-leaderboards-screen">
      <div className="mc-page-header">
        <div>
          <p className="mc-eyebrow">Match Center</p>
          <h1 className="mc-display" style={{ margin: 0 }}>Leaderboards</h1>
        </div>
      </div>
      <LeaderboardsPanel data={q.data} />
    </div>
  );
}
