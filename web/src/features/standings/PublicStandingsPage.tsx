import { useQuery } from '@tanstack/react-query';
import { useParams } from 'react-router-dom';
import { api, type PublicSummary, type QualificationOutlookView, type StandingsDetailView } from '../../api';
import { StandingsAndOutlookPanel } from './StandingsPanel';

/** S35: public viewer standings and qualification outlook (`/v/{code}/standings`). */
export function PublicStandingsPage() {
  const { code } = useParams();
  const enc = encodeURIComponent(code ?? '');
  const standings = useQuery({
    queryKey: ['public-standings-detail', code],
    queryFn: () => api<StandingsDetailView>(`/api/v1/viewer/${enc}/standings/detail`),
  });
  const outlook = useQuery({
    queryKey: ['public-outlook', code],
    queryFn: () => api<QualificationOutlookView>(`/api/v1/viewer/${enc}/outlook`),
  });
  const summary = useQuery({
    queryKey: ['viewer', code],
    queryFn: () => api<PublicSummary>(`/api/v1/viewer/${enc}`),
  });
  const teamLogos = new Map((summary.data?.teams ?? []).map((t) => [t.name, t.logoUrl ?? null]));

  if (!standings.data) return <p className="muted">Loading standings…</p>;

  return (
    <div className="viewer-screen public-standings-screen">
      <div className="mc-page-header">
        <div>
          <p className="mc-eyebrow">Match Center · Viewing (read-only)</p>
          <h1 className="mc-display" style={{ margin: 0 }}>Standings &amp; Outlook</h1>
        </div>
      </div>
      <StandingsAndOutlookPanel standings={standings.data} outlook={outlook.data} teamLogos={teamLogos} />
    </div>
  );
}
