import { useState } from 'react';
import { useQuery } from '@tanstack/react-query';
import { Link, Navigate } from 'react-router-dom';
import { api, type MatchView, type PublicSummary } from '../../api';
import { BrandMark, SignOutButton, TeamBadge, QueryErrorNotice } from '../../shared/ui/components';
import { useMe } from '../auth/useMe';
import { ChampionsWall } from '../fixtures/ChampionsWall';
import { PlayoffBracket } from '../fixtures/PlayoffBracket';
import { STAGE_LABEL, STATUS_LABEL } from '../fixtures/shared';
import { ManOfTheMatchModal, markMomPopupDismissed } from './ManOfTheMatchModal';
import { MATCH_STATUS_LABEL } from './shared';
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
  const [statusFilter, setStatusFilter] = useState<'ALL' | 'LIVE' | 'UPCOMING' | 'OFFICIAL'>('ALL');
  const [momMatch, setMomMatch] = useState<MatchView | null>(null);

  if (me.isLoading) return <p className="page muted">Loading…</p>;
  if (me.isError) {
    return (
      <main className="page narrow" style={{ paddingTop: '2.5rem' }}>
        <div className="card card-elevated">
          <div className="alert error" role="alert">Could not reach the server. Check your connection and try again.</div>
          <button type="button" onClick={() => me.refetch()}>Retry</button>
        </div>
      </main>
    );
  }
  if (!me.data) return <Navigate to="/login" replace />;
  if (me.data.mustChangePassword) return <Navigate to="/change-password" replace />;
  if (!me.data.roles.includes('SCORER')) return <Navigate to="/" replace />;

  const matches = fixtures.data ?? [];
  const liveMatches = matches.filter((m) => m.status === 'LIVE' || m.status === 'SUPER_OVER' || m.status === 'SUSPENDED' || m.status === 'INNINGS2_SUSPENDED');
  const awaitingMatches = matches.filter((m) => m.status === 'AWAITING_CONFIRMATION' || m.status === 'RETURNED');
  const upcomingMatches = matches.filter((m) => m.status === 'SCHEDULED' || m.status === 'LINEUPS_SET');
  const officialMatches = matches.filter((m) => m.status === 'OFFICIAL' || m.status === 'WALKOVER' || m.status === 'ABANDONED_BOTH_ABSENT' || m.status === 'UNDER_CORRECTION');
  const filteredMatches = statusFilter === 'LIVE'
    ? [...liveMatches, ...awaitingMatches]
    : statusFilter === 'UPCOMING'
      ? upcomingMatches
      : statusFilter === 'OFFICIAL'
        ? officialMatches
        : matches;
  const order = ['LEAGUE', 'KNOCKOUT', 'PLAYOFF'];
  const byStage = new Map<string, MatchView[]>();
  for (const m of filteredMatches) {
    if (!byStage.has(m.stage)) byStage.set(m.stage, []);
    byStage.get(m.stage)!.push(m);
  }
  const stages = [...byStage.entries()].sort((a, b) => order.indexOf(a[0]) - order.indexOf(b[0]));
  const reconnecting = streamStatus === 'reconnecting';
  const nextMatch =
    matches.find((m) => !m.bye && m.homeTeam && m.awayTeam && (m.status === 'LIVE' || m.status === 'SUPER_OVER'))
    ?? matches.find((m) => !m.bye && m.homeTeam && m.awayTeam && (m.status === 'SCHEDULED' || m.status === 'LINEUPS_SET'));

  return (
    <>
      <header className="topbar">
        <div className="inner">
          <div className="row" style={{ gap: '0.55rem', minWidth: 0, flex: '1 1 200px', flexWrap: 'nowrap' }}>
            <BrandMark />
            <span className="muted" aria-hidden>/</span>
            <strong style={{ overflow: 'hidden', textOverflow: 'ellipsis', whiteSpace: 'nowrap' }}>
              {scorerMe.data?.tournamentName ?? 'Scorer Console'}
            </strong>
          </div>
          <div className="row" style={{ gap: '0.4rem', flexShrink: 0, flexWrap: 'wrap' }}>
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

        {nextMatch && (
          <section className="mc-scorebug" aria-label="Next match to score">
            <div className="mc-scorebug-top">
              <div className="row" style={{ gap: '0.45rem' }}>
                <span className="status-pill ok">Next match in sequence</span>
                {nextMatch.matchOrder != null && (
                  <span className="mc-meta-chip mc-mono">M{nextMatch.matchOrder}</span>
                )}
                {nextMatch.rescheduled && <span className="status-pill warn">Rescheduled</span>}
              </div>
              {(nextMatch.date || nextMatch.time) && (
                <span className="mc-meta-chip mc-mono">
                  {[nextMatch.date, nextMatch.time].filter(Boolean).join(' · ')}
                </span>
              )}
            </div>
            <h2 className="mc-display" style={{ margin: '0 0 0.55rem' }}>
              {nextMatch.homeTeam?.name ?? 'TBD'} v {nextMatch.awayTeam?.name ?? 'TBD'}
            </h2>
            {nextMatch.rescheduleReason && (
              <p className="muted" style={{ margin: '0 0 0.55rem', fontSize: '0.84rem' }}>
                Rescheduled: {nextMatch.rescheduleReason}
              </p>
            )}
            <div className="row" style={{ flexWrap: 'wrap', gap: '0.5rem' }}>
              {nextMatch.status === 'LINEUPS_SET' ? (
                <Link className="button" to={`/scorer/matches/${nextMatch.id}/scoring`}>
                  Open pre-match &amp; toss →
                </Link>
              ) : (
                <>
                  <Link className="button" to={`/scorer/fixtures/${nextMatch.id}/lineup/${nextMatch.homeTeam!.teamId}`}>
                    Set {nextMatch.homeTeam!.name} lineup →
                  </Link>
                  <Link className="button secondary" to={`/scorer/fixtures/${nextMatch.id}/lineup/${nextMatch.awayTeam!.teamId}`}>
                    Set {nextMatch.awayTeam!.name} lineup
                  </Link>
                </>
              )}
            </div>
          </section>
        )}

        {scorerMe.error && <QueryErrorNotice error={scorerMe.error} fallback="Could not load your tournament." retry={scorerMe.refetch} />}
        {fixtures.error && <QueryErrorNotice error={fixtures.error} fallback="Could not load fixtures." retry={fixtures.refetch} />}
        {fixtures.isLoading && <p className="muted">Loading fixtures…</p>}
        {!fixtures.isLoading && !fixtures.isError && matches.length > 0 && (
          <div className="mc-tab-bar" role="tablist" aria-label="Filter fixtures by status" style={{ marginBottom: '0.85rem', flexWrap: 'wrap' }}>
            {([
              ['ALL', `All (${matches.length})`],
              ['LIVE', `Live / Review (${liveMatches.length + awaitingMatches.length})`],
              ['UPCOMING', `Upcoming (${upcomingMatches.length})`],
              ['OFFICIAL', `Official (${officialMatches.length})`],
            ] as const).map(([key, label]) => (
              <button
                key={key}
                type="button"
                role="tab"
                aria-selected={statusFilter === key}
                className={`mc-tab-btn${statusFilter === key ? ' active' : ''}`}
                onClick={() => setStatusFilter(key)}
              >
                {label}
              </button>
            ))}
          </div>
        )}
        {!fixtures.isLoading && !fixtures.isError && matches.length === 0 && (
          <div className="card">
            <p className="muted" style={{ margin: 0 }}>
              No fixtures yet. Once the organizer generates fixtures, matches will appear here for lineups, pre-match setup, and live scoring.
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
                  const canScore = Boolean(
                    m.homeTeam && m.awayTeam && !m.bye
                    && m.status !== 'SCHEDULED'
                    && m.status !== 'WALKOVER'
                    && m.status !== 'ABANDONED_BOTH_ABSENT',
                  );

                  const isLive = m.status === 'LIVE' || m.status === 'SUPER_OVER';
                  const isAwaiting = m.status === 'AWAITING_CONFIRMATION' || m.status === 'RETURNED';
                  const accentColor = isLive
                    ? '#22c55e'
                    : isAwaiting
                      ? '#f59e0b'
                      : m.status === 'OFFICIAL'
                        ? 'var(--navy, #0f172a)'
                        : m.status === 'WALKOVER' || m.status === 'ABANDONED_BOTH_ABSENT'
                          ? '#ef4444'
                          : 'transparent';

                  return (
                    <li key={m.id} className="mc-fixture-item" style={{ borderLeft: `4px solid ${accentColor}` }}>
                      <div className="mc-fixture-head">
                        <div className="mc-matchup">
                          {m.matchOrder != null && (
                            <span className="mc-meta-chip mc-mono" style={{ fontWeight: 800 }}>M{m.matchOrder}</span>
                          )}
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
                        <div className="row" style={{ gap: '0.4rem' }}>
                          {m.rescheduled && <span className="status-pill warn">Rescheduled</span>}
                          <span className={`status-pill ${statusTone}`}>
                            {(m.status === 'LIVE' || m.status === 'SUPER_OVER') && <span className="live-dot" aria-hidden />}
                            {MATCH_STATUS_LABEL[m.status] ?? STATUS_LABEL[m.status] ?? m.status}
                          </span>
                        </div>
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
                        {m.status === 'OFFICIAL' && m.manOfTheMatch && (
                          <button
                            type="button"
                            style={{
                              display: 'inline-flex',
                              alignItems: 'center',
                              gap: '0.35rem',
                              cursor: 'pointer',
                              padding: '0.18rem 0.55rem',
                              borderRadius: '999px',
                              fontSize: '0.78rem',
                              fontWeight: 700,
                              background: 'rgba(251, 191, 36, 0.16)',
                              border: '1px solid var(--gold, #fbbf24)',
                              color: 'inherit',
                            }}
                            title={`${m.manOfTheMatch.runs}r, ${m.manOfTheMatch.wickets}w, ${m.manOfTheMatch.dots}d (${m.manOfTheMatch.mvpPoints} pts)`}
                            onClick={() => setMomMatch(m)}
                          >
                            {m.manOfTheMatch.photoUrl && (
                              <img src={m.manOfTheMatch.photoUrl} alt="" width={18} height={18} style={{ width: 18, height: 18, borderRadius: '50%', objectFit: 'cover' }} />
                            )}
                            MoM: <strong>{m.manOfTheMatch.playerName}</strong>
                          </button>
                        )}
                        {m.walkoverReason && <span className="mc-meta-chip">{m.walkoverReason}</span>}
                      </div>

                      {!m.bye && (
                        <div className="row" style={{ flexWrap: 'wrap', gap: '0.45rem' }}>
                          {canScore ? (
                            <Link className="button sm" to={`/scorer/matches/${m.id}/scoring`}>
                              {m.status === 'OFFICIAL' ? 'View scorecard' : m.status === 'LINEUPS_SET' ? 'Pre-match & toss' : 'Score match'}
                            </Link>
                          ) : m.homeTeam && m.awayTeam ? (
                            <>
                              <Link className="button secondary sm" to={`/scorer/fixtures/${m.id}/lineup/${m.homeTeam.teamId}`}>
                                Set {m.homeTeam.name} lineup
                              </Link>
                              <Link className="button secondary sm" to={`/scorer/fixtures/${m.id}/lineup/${m.awayTeam.teamId}`}>
                                Set {m.awayTeam.name} lineup
                              </Link>
                            </>
                          ) : (
                            <span className="muted" style={{ fontSize: '0.84rem' }}>
                              Waiting for teams to be assigned
                            </span>
                          )}
                          {m.status === 'LINEUPS_SET' && m.homeTeam && m.awayTeam && (
                            <>
                              <Link className="button secondary sm" to={`/scorer/fixtures/${m.id}/lineup/${m.homeTeam.teamId}`}>
                                Edit {m.homeTeam.name} lineup
                              </Link>
                              <Link className="button secondary sm" to={`/scorer/fixtures/${m.id}/lineup/${m.awayTeam.teamId}`}>
                                Edit {m.awayTeam.name} lineup
                              </Link>
                            </>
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
      {momMatch && momMatch.manOfTheMatch && (
        <ManOfTheMatchModal
          mom={momMatch.manOfTheMatch}
          matchTitle={`${momMatch.homeTeam?.name ?? momMatch.homePlaceholder ?? 'TBD'} v ${momMatch.awayTeam?.name ?? momMatch.awayPlaceholder ?? 'TBD'}`}
          winnerName={momMatch.winnerTeam?.name ?? null}
          posterUrl={encCode ? `/api/v1/viewer/${encCode}/exports/cards/matches/${momMatch.id}/mom.png` : null}
          onClose={() => {
            markMomPopupDismissed(momMatch.id);
            setMomMatch(null);
          }}
        />
      )}
    </>
  );
}
