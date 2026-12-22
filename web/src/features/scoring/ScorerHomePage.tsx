import { useQuery } from '@tanstack/react-query';
import { Link, Navigate } from 'react-router-dom';
import { api, type MatchView, type PublicSummary } from '../../api';
import { BrandMark, SignOutButton, TeamBadge } from '../../shared/ui/components';
import { useMe } from '../auth/useMe';
import { ChampionsWall } from '../fixtures/ChampionsWall';
import { PlayoffBracket } from '../fixtures/PlayoffBracket';
import { STAGE_LABEL, STATUS_LABEL } from '../fixtures/shared';
import { useTournamentStream } from '../viewer/useTournamentStream';
import './match-center.css';

interface ScorerHome {
  tournamentId: string;
  tournamentName: string;
  username: string;
  viewerCode?: string | null;
}

const initials = (name: string) =>
  name
    .split(/\s+/)
    .filter(Boolean)
    .map((w) => w[0])
    .join('')
    .slice(0, 3)
    .toUpperCase() || 'TB';

/** S27 entry: Scorer Match Center with live SSE updates, Champions Wall, and direct match scoring links. */
export function ScorerHomePage() {
  const me = useMe();
  const isScorer = Boolean(me.data && !me.data.mustChangePassword && me.data.roles.includes('SCORER'));

  const scorerMe = useQuery({
    queryKey: ['scorer-me'],
    queryFn: () => api<ScorerHome>('/api/v1/scorer/me'),
    enabled: isScorer,
  });

  const fixtures = useQuery({
    queryKey: ['scorer-fixtures'],
    queryFn: () => api<MatchView[]>('/api/v1/scorer/fixtures'),
    enabled: isScorer,
  });

  const viewerCode = scorerMe.data?.viewerCode ?? undefined;
  const streamStatus = useTournamentStream(viewerCode, scorerMe.data?.tournamentId);
  const encCode = viewerCode ? encodeURIComponent(viewerCode) : null;
  const viewerSummary = useQuery({
    queryKey: ['viewer', viewerCode],
    queryFn: () => api<PublicSummary>(`/api/v1/viewer/${encCode}`),
    enabled: Boolean(encCode),
  });
  const logoByName = new Map((viewerSummary.data?.teams ?? []).map((t) => [t.name, t.logoUrl ?? null]));

  if (me.isLoading) return <p className="page muted">Loading…</p>;
  if (!me.data) return <Navigate to="/login" replace />;
  if (me.data.mustChangePassword) return <Navigate to="/change-password" replace />;
  if (!me.data.roles.includes('SCORER')) return <Navigate to="/" replace />;

  const matches = fixtures.data ?? [];
  const order = ['LEAGUE', 'KNOCKOUT', 'PLAYOFF'];
  const byStage = new Map<string, MatchView[]>();
  for (const m of matches) {
    if (!byStage.has(m.stage)) byStage.set(m.stage, []);
    byStage.get(m.stage)!.push(m);
  }
  const stages = [...byStage.entries()].sort((a, b) => order.indexOf(a[0]) - order.indexOf(b[0]));
  const reconnecting = streamStatus === 'reconnecting';

  return (
    <>
      <header className="topbar">
        <div className="inner">
          <div className="row" style={{ gap: '0.55rem', minWidth: 0, flex: 1, flexWrap: 'nowrap' }}>
            <BrandMark />
            <span className="muted" aria-hidden>/</span>
            <strong style={{ overflow: 'hidden', textOverflow: 'ellipsis', whiteSpace: 'nowrap' }}>
              {scorerMe.data?.tournamentName ?? 'Scorer Console'}
            </strong>
          </div>
          <div className="row" style={{ gap: '0.5rem', flexShrink: 0 }}>
            {viewerCode && (
              <span className={`status-pill ${reconnecting ? 'warn' : 'live'}`}>
                <span className={`live-dot${reconnecting ? ' reconnecting' : ''}`} aria-hidden />
                {reconnecting ? 'Reconnecting…' : 'Live'}
              </span>
            )}
            {encCode && (
              <a className="button secondary sm" href={`/v/${encCode}`} target="_blank" rel="noreferrer">
                Viewer portal
              </a>
            )}
            <SignOutButton />
          </div>
        </div>
      </header>

      <main className="page utility-screen scorer-home-screen">
        <div className="mc-page-header">
          <div>
            <p className="mc-eyebrow">Match Center · Scorer Console</p>
            <h1 className="mc-display" style={{ margin: 0 }}>
              {scorerMe.data?.tournamentName ?? 'Scorer'}
            </h1>
            <p className="muted" style={{ margin: '0.25rem 0 0', fontSize: '0.9rem' }}>
              Signed in as <strong className="mc-mono">{me.data.username}</strong> · {matches.length} fixture{matches.length === 1 ? '' : 's'}
            </p>
          </div>
        </div>

        <ChampionsWall
          matches={matches}
          finalLink={(matchId) => ({ to: `/scorer/matches/${matchId}/scoring`, label: 'Final Scorecard' })}
        />

        {fixtures.isLoading && <p className="muted">Loading fixtures…</p>}
        {!fixtures.isLoading && stages.length === 0 && (
          <div className="card">
            <p className="muted" style={{ margin: 0 }}>
              No fixtures yet. Once the organizer generates fixtures and sets lineups, matches will appear here for live scoring.
            </p>
          </div>
        )}

        {stages.map(([stage, rows]) => (
          <section key={stage} className="card">
            <div className="row spread" style={{ marginBottom: '0.75rem' }}>
              <h2 className="mc-display" style={{ margin: 0 }}>{STAGE_LABEL[stage] ?? stage}</h2>
              <span className="mc-meta-chip mc-mono">{rows.length} match{rows.length === 1 ? '' : 'es'}</span>
            </div>
            {stage === 'PLAYOFF' ? (
              <PlayoffBracket matches={rows} mode="scorer" />
            ) : (
              <ul className="mc-fixture-list">
                {rows.map((m) => {
                  const home = m.homeTeam?.name ?? m.homePlaceholder ?? 'TBD';
                  const away = m.bye ? 'Bye' : (m.awayTeam?.name ?? m.awayPlaceholder ?? 'TBD');
                  const statusTone =
                    m.status === 'OFFICIAL' || m.status === 'LIVE'
                      ? 'ok'
                      : m.status === 'WALKOVER' || m.status === 'ABANDONED_BOTH_ABSENT'
                        ? 'bad'
                        : 'warn';
                  const canScore = Boolean(m.homeTeam && m.awayTeam && !m.bye && m.status !== 'SCHEDULED');

                  return (
                    <li key={m.id} className="mc-fixture-item">
                      <div className="mc-fixture-head">
                        <div className="mc-matchup">
                          <TeamBadge shortCode={initials(home)} logoUrl={logoByName.get(home) ?? null} size="sm" />
                          {m.bye ? (
                            <strong>{home} (bye)</strong>
                          ) : (
                            <>
                              <strong>{home}</strong>
                              <span className="mc-vs-pill">v</span>
                              <TeamBadge shortCode={initials(away)} logoUrl={logoByName.get(away) ?? null} size="sm" />
                              <strong>{away}</strong>
                            </>
                          )}
                        </div>
                        <span className={`status-pill ${statusTone}`}>
                          {m.status === 'LIVE' && <span className="live-dot" aria-hidden />}
                          {STATUS_LABEL[m.status] ?? m.status}
                        </span>
                      </div>

                      <div className="mc-meta-row">
                        {m.slotLabel && <span className="mc-meta-chip">{m.slotLabel}</span>}
                        {m.date && (
                          <span className="mc-meta-chip mc-mono">
                            {m.date}{m.time ? ` · ${m.time}` : ''}
                          </span>
                        )}
                        {!m.date && m.time && <span className="mc-meta-chip mc-mono">{m.time}</span>}
                        {m.court && <span className="mc-meta-chip">{m.court}</span>}
                        {m.winnerTeam && <span className="status-pill ok">Winner: {m.winnerTeam.name}</span>}
                        {m.walkoverReason && <span className="mc-meta-chip">{m.walkoverReason}</span>}
                      </div>

                      {!m.bye && (
                        <div className="row">
                          {canScore ? (
                            <Link className="button sm" to={`/scorer/matches/${m.id}/scoring`}>
                              {m.status === 'OFFICIAL' ? 'View scorecard' : 'Score match'}
                            </Link>
                          ) : (
                            <span className="muted" style={{ fontSize: '0.84rem' }}>
                              Waiting for organizer to set lineups
                            </span>
                          )}
                          {encCode && (
                            <a
                              className="button secondary sm"
                              href={`/v/${encCode}/matches/${m.id}`}
                              target="_blank"
                              rel="noreferrer"
                            >
                              Public scorecard
                            </a>
                          )}
                        </div>
                      )}
                    </li>
                  );
                })}
              </ul>
            )}
          </section>
        ))}
      </main>
    </>
  );
}
