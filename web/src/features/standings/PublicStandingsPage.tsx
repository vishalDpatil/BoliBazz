import { useQuery } from '@tanstack/react-query';
import { Link, useParams } from 'react-router-dom';
import { ApiError, api, type PublicSummary, type QualificationOutlookView, type StandingsDetailView } from '../../api';
import { StandingsAndOutlookPanel } from './StandingsPanel';

/** S35: public viewer standings and qualification outlook (`/v/{code}/standings`). */
export function PublicStandingsPage() {
  const { code } = useParams();
  const enc = encodeURIComponent(code ?? '');
  const summary = useQuery({
    queryKey: ['viewer', code],
    queryFn: () => api<PublicSummary>(`/api/v1/viewer/${enc}`),
  });
  const isKnockout = summary.data?.format === 'KNOCKOUT';
  const standings = useQuery({
    queryKey: ['public-standings-detail', code],
    queryFn: () => api<StandingsDetailView>(`/api/v1/viewer/${enc}/standings/detail`),
    enabled: summary.data != null && !isKnockout,
    refetchInterval: 15_000,
  });
  const outlook = useQuery({
    queryKey: ['public-outlook', code],
    queryFn: () => api<QualificationOutlookView>(`/api/v1/viewer/${enc}/outlook`),
    enabled: summary.data != null && !isKnockout,
    refetchInterval: 15_000,
  });
  const teamLogos = new Map((summary.data?.teams ?? []).map((t) => [t.name, t.logoUrl ?? null]));

  if (summary.isError || standings.isError) {
    const err = summary.error ?? standings.error;
    return (
      <div className="viewer-screen public-standings-screen">
        <div className="alert error" role="alert">
          {err instanceof ApiError ? err.message : 'Could not load standings.'}
        </div>
      </div>
    );
  }
  if (!summary.data) return <p className="muted">Loading standings…</p>;
  if (isKnockout) {
    return (
      <div className="viewer-screen public-standings-screen">
        <div className="mc-page-header">
          <div>
            <p className="mc-eyebrow">Match Center</p>
            <h1 className="mc-display" style={{ margin: 0 }}>Standings</h1>
          </div>
        </div>
        <div className="card">
          <p className="muted" style={{ marginTop: 0 }}>
            This is a knockout tournament — there is no points table. Follow the elimination bracket under Fixtures.
          </p>
          <Link className="button sm" to={`/v/${enc}/fixtures`}>View knockout bracket →</Link>
        </div>
      </div>
    );
  }
  if (!standings.data) return <p className="muted">Loading standings…</p>;

  return (
    <div className="viewer-screen public-standings-screen">
      <div className="mc-page-header">
        <div>
          <p className="mc-eyebrow">Match Center</p>
          <h1 className="mc-display" style={{ margin: 0 }}>Standings &amp; Outlook</h1>
        </div>
      </div>
      <StandingsAndOutlookPanel standings={standings.data} outlook={outlook.data} teamLogos={teamLogos} />
    </div>
  );
}
