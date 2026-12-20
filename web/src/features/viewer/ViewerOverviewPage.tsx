import { keepPreviousData, useQuery } from '@tanstack/react-query';
import { Link, useParams } from 'react-router-dom';
import { api, ApiError, type PublicFixturesView, type PublicSummary } from '../../api';
import { TeamBadge } from '../../components';
import { ChampionsWall } from '../fixtures/ChampionsWall';
import { FORMAT_LABEL } from '../../shared/labels';
import '../scoring/match-center.css';

export function ViewerOverviewPage() {
  const { code } = useParams();
  const enc = encodeURIComponent(code ?? '');
  const q = useQuery({
    queryKey: ['viewer', code],
    queryFn: () => api<PublicSummary>(`/api/v1/viewer/${enc}`),
    staleTime: 30_000,
    placeholderData: keepPreviousData,
  });
  const fixtures = useQuery({
    queryKey: ['public-fixtures', code],
    queryFn: () => api<PublicFixturesView>(`/api/v1/viewer/${enc}/fixtures`),
    enabled: Boolean(code),
    staleTime: 30_000,
    placeholderData: keepPreviousData,
  });
  if (q.error) {
    return (
      <div className="narrow">
        <h1>Can't open this tournament</h1>
        <div className="alert error" role="alert">{q.error instanceof ApiError ? q.error.message : 'Something went wrong.'}</div>
        <Link to="/v">Enter another code</Link>
      </div>
    );
  }
  const s = q.data;
  if (!s) return <p className="muted">Loading…</p>;
  const i = s.impact;

  return (
    <>
      <div className="mc-page-header">
        <div>
          <p className="mc-eyebrow">Tournament Hub · Viewing (read-only)</p>
          <h1 className="mc-display" style={{ margin: 0 }}>{s.tournamentName}</h1>
        </div>
        <span className="status-pill ok"><span className="live-dot" aria-hidden /> Live Portal</span>
      </div>

      {fixtures.data && (
        <ChampionsWall
          matches={fixtures.data.matches}
          teams={s.teams}
          finalLink={(matchId) => ({ to: `/v/${enc}/matches/${matchId}`, label: 'Final Scorecard' })}
        />
      )}

      <div className="broadcast-ticker" role="status" aria-live="polite">
        <span className="broadcast-ticker-tag">BROADCAST LIVE</span>
        <span style={{ flex: 1, minWidth: 0, overflow: 'hidden', textOverflow: 'ellipsis', whiteSpace: 'nowrap' }}>
          {s.tournamentName} · {FORMAT_LABEL[s.format] ?? s.format} · {s.teamCount} Teams · {i.totalMatches} Matches · {s.oversPerSide} Overs/Side
        </span>
        <span className="mc-mono" style={{ color: 'var(--cyan)', fontSize: '0.78rem', flexShrink: 0 }}>
          {s.purse.toLocaleString('en-IN')} PTS PURSE
        </span>
      </div>

      <section className="card">
        <div className="mc-stat-grid">
          <div className="mc-stat-card">
            <span className="mc-stat-label">Format</span>
            <span className="mc-stat-value">{FORMAT_LABEL[s.format] ?? s.format}</span>
          </div>
          <div className="mc-stat-card">
            <span className="mc-stat-label">Teams</span>
            <span className="mc-stat-value">{s.teamCount} × {s.squadSize} players</span>
          </div>
          <div className="mc-stat-card">
            <span className="mc-stat-label">Players in the auction</span>
            <span className="mc-stat-value">{i.requiredPool}</span>
          </div>
          <div className="mc-stat-card">
            <span className="mc-stat-label">Matches</span>
            <span className="mc-stat-value">
              {i.totalMatches}
              {i.leagueMatches != null && (
                <span className="muted" style={{ fontSize: '0.8rem', fontWeight: 500 }}>
                  {' '}({i.leagueMatches} league{i.playoffMatches ? ` + ${i.playoffMatches} playoff` : ''})
                </span>
              )}
            </span>
          </div>
          <div className="mc-stat-card">
            <span className="mc-stat-label">Purse per team</span>
            <span className="mc-stat-value">{s.purse.toLocaleString('en-IN')} pts</span>
          </div>
          <div className="mc-stat-card">
            <span className="mc-stat-label">Overs, side</span>
            <span className="mc-stat-value">{s.oversPerSide} overs, {s.playingSide}-a-side</span>
          </div>
        </div>
      </section>

      <div className="mc-hub-grid">
        <Link className="mc-hub-link" to={`/v/${enc}/fixtures`}>
          <strong>Fixtures &amp; Live Scores</strong>
          <span>Schedule, lineups &amp; scorecards</span>
        </Link>
        <Link className="mc-hub-link" to={`/v/${enc}/auction`}>
          <strong>Live Auction</strong>
          <span>Current lot, bids &amp; purses</span>
        </Link>
        <Link className="mc-hub-link" to={`/v/${enc}/standings`}>
          <strong>Standings &amp; Outlook</strong>
          <span>Points table, NRR &amp; cutoff</span>
        </Link>
        <Link className="mc-hub-link" to={`/v/${enc}/leaderboards`}>
          <strong>Leaderboards</strong>
          <span>Most runs, wickets &amp; MVP</span>
        </Link>
      </div>

      <div className="broadcast-ticker" role="status" aria-live="polite">
        <span className="broadcast-ticker-tag">BROADCAST LIVE</span>
        <span style={{ flex: 1, minWidth: 0, overflow: 'hidden', textOverflow: 'ellipsis', whiteSpace: 'nowrap' }}>
          {s.tournamentName} · {FORMAT_LABEL[s.format] ?? s.format} · {s.teamCount} Teams · {i.totalMatches} Matches · {s.oversPerSide} Overs/Side
        </span>
        <span className="mc-mono" style={{ color: 'var(--cyan)', fontSize: '0.78rem', flexShrink: 0 }}>
          {s.purse.toLocaleString('en-IN')} PTS PURSE
        </span>
      </div>

      <section className="card">
        <div className="row spread" style={{ marginBottom: '0.5rem' }}>
          <h2 className="mc-display" style={{ margin: 0 }}>Teams</h2>
          <span className="mc-meta-chip mc-mono">{s.teams.length} teams</span>
        </div>
        <ul className="teamlist">
          {s.teams.map((t) => (
            <li key={t.position}>
              <TeamBadge shortCode={t.shortCode} logoUrl={t.logoUrl} />
              <strong>{t.name}</strong>
              <span className="mc-meta-chip mc-mono" style={{ marginLeft: 'auto' }}>{t.shortCode}</span>
            </li>
          ))}
        </ul>
      </section>
      <p className="muted" style={{ fontSize: '0.82rem' }}>As of {new Date(s.asOf).toLocaleString('en-IN')}</p>
    </>
  );
}
