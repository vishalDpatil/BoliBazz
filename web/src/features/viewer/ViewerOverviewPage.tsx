import { useState } from 'react';
import { keepPreviousData, useQuery } from '@tanstack/react-query';
import { Link, useParams } from 'react-router-dom';
import {
  api,
  ApiError,
  type LeaderboardsView,
  type PublicAuctionView,
  type PublicFixturesView,
  type PublicMatchScoringView,
  type PublicSummary,
  type QualificationOutlookView,
  type StandingsDetailView,
} from '../../api';
import { TeamBadge } from '../../shared/ui/components';
import { copyText } from '../../shared/copyText';
import { ChampionsWall } from '../fixtures/ChampionsWall';
import { STATUS_LABEL } from '../fixtures/shared';
import { FORMAT_LABEL } from '../../shared/labels';
import { chaseSummary, inningsLabel, oversDisplay } from '../scoring/shared';
import { StandingsAndOutlookPanel } from '../standings/StandingsPanel';
import { LeaderboardsPanel } from '../standings/LeaderboardsPanel';
import '../scoring/match-center.css';

const LIVE_STATUSES = new Set(['LIVE', 'SUPER_OVER', 'SUSPENDED', 'INNINGS2_SUSPENDED']);

function LiveMatchSpotlight({ code, match }: { code: string; match: PublicFixturesView['matches'][number] }) {
  const enc = encodeURIComponent(code);
  const [copied, setCopied] = useState(false);
  const scoring = useQuery({
    queryKey: ['public-scoring', code, match.id],
    queryFn: () => api<PublicMatchScoringView>(`/api/v1/viewer/${enc}/matches/${match.id}/scoring`),
    enabled: Boolean(code),
    refetchInterval: 5_000,
    placeholderData: keepPreviousData,
  });

  const s = scoring.data;
  const home = match.homeTeam?.name ?? match.homePlaceholder ?? 'Home';
  const away = match.awayTeam?.name ?? match.awayPlaceholder ?? 'Away';
  const directPath = `/v/${enc}/matches/${match.id}`;
  const fullLink = `${location.origin}${directPath}`;
  const isSuspended = match.status === 'SUSPENDED' || match.status === 'INNINGS2_SUSPENDED';
  const chase = chaseSummary(s?.target, s?.score, s?.oversLimit, s?.currentInnings);

  return (
    <section
      className="mc-scorebug"
      style={{ borderTopColor: isSuspended ? 'var(--amber, #fbbf24)' : 'var(--green-2, #43c889)' }}
      aria-label="Live match activity"
    >
      <div className="mc-scorebug-top">
        <div className="row" style={{ gap: '0.45rem' }}>
          <span className={`status-pill ${isSuspended ? 'warn' : 'live'}`}>
            <span className="live-dot" aria-hidden />
            {match.status === 'SUPER_OVER' ? 'Super Over Live' : isSuspended ? 'Paused' : 'Live Match'}
          </span>
          {s?.currentInnings && <span className="mc-meta-chip">{inningsLabel(s.currentInnings)}</span>}
          {s?.battingTeamName && <span className="mc-meta-chip">{s.battingTeamName} batting</span>}
        </div>
        <div className="mc-score-rates">
          {chase?.rrr && <span className="mc-rate-chip target">RRR <strong>{chase.rrr}</strong></span>}
          {s?.target != null && (
            <span className="mc-rate-chip target">Target <strong>{s.target}</strong></span>
          )}
        </div>
      </div>

      <div className="mc-scorebug-main" style={{ marginBottom: '0.65rem' }}>
        <div>
          <p className="mc-eyebrow" style={{ marginBottom: '0.2rem' }}>{home} vs {away}</p>
          <h2 className="mc-score-hero" style={{ margin: 0 }}>
            {s?.score ? `${s.score.runs}/${s.score.wickets}` : 'Live'}
            {s?.score && (
              <span className="mc-score-overs">({oversDisplay(s.score.legalBalls)}{s.oversLimit ? ` / ${s.oversLimit}` : ''} ov)</span>
            )}
          </h2>
          {chase && (
            <p
              style={{
                margin: '0.35rem 0 0',
                fontSize: '0.92rem',
                fontWeight: 700,
                color: chase.reached ? '#86efac' : '#fde68a',
              }}
            >
              {chase.text}
            </p>
          )}
        </div>
        {s?.lastSixBalls && s.lastSixBalls.length > 0 && (
          <div className="ball-strip" style={{ justifyContent: 'flex-start' }}>
            {s.lastSixBalls.map((b, idx) => (
              <span
                key={`${match.id}-b-${idx}`}
                className={`ball-chip${b === 'W' ? ' wicket' : b.startsWith('WD') || b.startsWith('NB') || b === 'RH' ? ' extra' : ''}`}
              >
                {b}
              </span>
            ))}
          </div>
        )}
      </div>

      {(s?.strikerName || s?.bowlerName) && (
        <div className="mc-crease-strip" style={{ marginBottom: '0.75rem' }}>
          <div className="mc-crease-item">
            <span className="mc-crease-label">Striker *</span>
            <span className="mc-crease-val">{s.strikerName || '—'}</span>
          </div>
          <div className="mc-crease-item">
            <span className="mc-crease-label">Non-striker</span>
            <span className="mc-crease-val">{s.nonStrikerName || '—'}</span>
          </div>
          <div className="mc-crease-item">
            <span className="mc-crease-label">Bowler</span>
            <span className="mc-crease-val">{s.bowlerName || '—'}</span>
          </div>
        </div>
      )}

      <div className="row" style={{ flexWrap: 'wrap', gap: '0.5rem' }}>
        <Link className="button" to={directPath}>Watch live scorecard →</Link>
        <Link className="button secondary" to={`/v/${enc}/big-screen`}>Open big screen</Link>
        <button
          type="button"
          className="secondary sm"
          onClick={async () => {
            if (await copyText(fullLink)) {
              setCopied(true);
              setTimeout(() => setCopied(false), 2000);
            }
          }}
        >
          {copied ? 'Live link copied!' : 'Copy live link'}
        </button>
      </div>
    </section>
  );
}

export function ViewerOverviewPage() {
  const { code } = useParams();
  const enc = encodeURIComponent(code ?? '');
  const [auctionCopied, setAuctionCopied] = useState(false);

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
    staleTime: 5_000,
    refetchInterval: 10_000,
    placeholderData: keepPreviousData,
  });
  const auction = useQuery({
    queryKey: ['public-auction', code],
    queryFn: async () => {
      try {
        return await api<PublicAuctionView>(`/api/v1/viewer/${enc}/auction`);
      } catch (e) {
        if (e instanceof ApiError && e.status === 404) return null;
        throw e;
      }
    },
    enabled: Boolean(code),
    refetchInterval: 5_000,
    placeholderData: keepPreviousData,
  });
  const standings = useQuery({
    queryKey: ['public-standings-detail', code],
    queryFn: () => api<StandingsDetailView>(`/api/v1/viewer/${enc}/standings/detail`),
    enabled: Boolean(code),
    staleTime: 15_000,
    placeholderData: keepPreviousData,
  });
  const outlook = useQuery({
    queryKey: ['public-outlook', code],
    queryFn: () => api<QualificationOutlookView>(`/api/v1/viewer/${enc}/outlook`),
    enabled: Boolean(code),
    staleTime: 15_000,
    placeholderData: keepPreviousData,
  });
  const leaderboards = useQuery({
    queryKey: ['public-leaderboards', code],
    queryFn: () => api<LeaderboardsView>(`/api/v1/viewer/${enc}/leaderboards`),
    enabled: Boolean(code),
    staleTime: 15_000,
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

  const allMatches = fixtures.data?.matches ?? [];
  const liveMatches = allMatches.filter((m) => LIVE_STATUSES.has(m.status));
  const nextUpMatch = allMatches.find((m) => !m.bye && (m.status === 'LINEUPS_SET' || m.status === 'SCHEDULED'));
  const auctionLive = Boolean(auction.data && (auction.data.status === 'LIVE' || auction.data.status === 'PAUSED'));
  const hasLiveActivity = liveMatches.length > 0 || auctionLive;
  const auctionLink = `${location.origin}/v/${enc}/auction`;
  const teamLogos = new Map(s.teams.map((t) => [t.name, t.logoUrl ?? null]));
  const nonByeMatches = allMatches.filter((m) => !m.bye);

  return (
    <div className="viewer-screen viewer-overview-screen">
      {/* LIVE ACTIVITY FIRST — always visible immediately when a viewer opens the page */}
      {liveMatches.map((m) => (
        <LiveMatchSpotlight key={m.id} code={code ?? ''} match={m} />
      ))}

      {auctionLive && auction.data && (
        <section className="mc-scorebug" aria-label="Live auction activity">
          <div className="mc-scorebug-top">
            <div className="row" style={{ gap: '0.45rem' }}>
              <span className={`status-pill ${auction.data.status === 'PAUSED' ? 'warn' : 'live'}`}>
                <span className="live-dot" aria-hidden />
                {auction.data.status === 'PAUSED' ? 'Auction Paused' : 'Live Auction'}
              </span>
              <span className="mc-meta-chip">Round {auction.data.round}</span>
            </div>
            {auction.data.lot?.priceGroup && (
              <span className="mc-meta-chip">{auction.data.lot.priceGroup}</span>
            )}
          </div>
          <div className="mc-scorebug-main" style={{ marginBottom: '0.75rem' }}>
            <div>
              <p className="mc-eyebrow" style={{ marginBottom: '0.2rem' }}>
                {auction.data.lot ? 'Now on the block' : 'Auction in progress'}
              </p>
              <h2 className="mc-display" style={{ margin: 0, fontSize: '2rem' }}>
                {auction.data.lot ? auction.data.lot.name : 'Waiting for next player…'}
              </h2>
              {auction.data.lot && (
                <p className="muted" style={{ margin: '0.25rem 0 0', fontSize: '0.9rem' }}>
                  {auction.data.lot.highestBid
                    ? `Current bid: ${auction.data.lot.highestBid.amount.toLocaleString('en-IN')} pts (${auction.data.lot.highestBid.teamName})`
                    : `Opening price: ${auction.data.lot.openingPrice.toLocaleString('en-IN')} pts`}
                </p>
              )}
            </div>
          </div>
          <div className="row" style={{ flexWrap: 'wrap', gap: '0.5rem' }}>
            <Link className="button" to={`/v/${enc}/auction`}>Open live auction →</Link>
            <Link className="button secondary" to={`/v/${enc}/big-screen`}>Open big screen</Link>
            <button
              type="button"
              className="secondary sm"
              onClick={async () => {
                if (await copyText(auctionLink)) {
                  setAuctionCopied(true);
                  setTimeout(() => setAuctionCopied(false), 2000);
                }
              }}
            >
              {auctionCopied ? 'Auction link copied!' : 'Copy live link'}
            </button>
          </div>
        </section>
      )}

      {!hasLiveActivity && nextUpMatch && (
        <section className="card" style={{ borderColor: 'rgba(67, 200, 137, 0.35)' }} aria-label="Next live activity">
          <div className="row spread" style={{ marginBottom: '0.45rem', flexWrap: 'wrap', gap: '0.4rem' }}>
            <span className="status-pill warn">Next up · no live activity right now</span>
            {(nextUpMatch.date || nextUpMatch.time) && (
              <span className="mc-meta-chip mc-mono">
                {[nextUpMatch.date, nextUpMatch.time].filter(Boolean).join(' · ')}
              </span>
            )}
          </div>
          <h2 className="mc-display" style={{ margin: '0 0 0.55rem' }}>
            {nextUpMatch.homeTeam?.name ?? nextUpMatch.homePlaceholder ?? 'TBD'} v{' '}
            {nextUpMatch.awayTeam?.name ?? nextUpMatch.awayPlaceholder ?? 'TBD'}
          </h2>
          <div className="row" style={{ flexWrap: 'wrap', gap: '0.5rem' }}>
            <Link className="button sm" to={`/v/${enc}/matches/${nextUpMatch.id}`}>Open match page →</Link>
            <Link className="button secondary sm" to={`/v/${enc}/fixtures`}>All fixtures</Link>
            <Link className="button secondary sm" to={`/v/${enc}/auction`}>Auction status</Link>
          </div>
        </section>
      )}

      <section className="viewer-hero">
        <div>
          <p className="mc-eyebrow">Tournament hub · live portal</p>
          <h1 className="mc-display viewer-hero-title">{s.tournamentName}</h1>
          <p className="viewer-hero-subtitle">Follow every fixture, squad and score from one place.</p>
          <div className="viewer-hero-actions">
            {liveMatches.length > 0 ? (
              <Link className="button" to={`/v/${enc}/matches/${liveMatches[0].id}`}>Watch live match</Link>
            ) : auctionLive ? (
              <Link className="button" to={`/v/${enc}/auction`}>Watch live auction</Link>
            ) : (
              <Link className="button" to={`/v/${enc}/fixtures`}>View fixtures</Link>
            )}
            <Link className="button secondary" to={`/v/${enc}/standings`}>See standings</Link>
            <Link className="button secondary" to={`/v/${enc}/big-screen`}>Big screen</Link>
          </div>
        </div>
        <div className="viewer-hero-badge">
          <span className="live-dot" aria-hidden />
          <strong>{hasLiveActivity ? 'Live now' : 'Live portal'}</strong>
          <span>Read-only viewing</span>
        </div>
      </section>

      {fixtures.data && (
        <ChampionsWall
          matches={fixtures.data.matches}
          teams={s.teams}
          finalLink={(matchId) => ({ to: `/v/${enc}/matches/${matchId}`, label: 'Final Scorecard' })}
        />
      )}

      <div className="broadcast-ticker" role="status" aria-live="polite">
        <span className="broadcast-ticker-tag">{hasLiveActivity ? 'LIVE NOW' : 'BROADCAST LIVE'}</span>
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

      {nonByeMatches.length > 0 && (
        <section className="card" aria-label="Fixtures and results">
          <div className="row spread" style={{ marginBottom: '0.65rem' }}>
            <div>
              <p className="mc-eyebrow" style={{ margin: 0 }}>Matches</p>
              <h2 className="mc-display" style={{ margin: 0 }}>Fixtures &amp; Results</h2>
            </div>
            <Link className="button secondary sm" to={`/v/${enc}/fixtures`}>All fixtures</Link>
          </div>
          <ul className="mc-fixture-list">
            {nonByeMatches.slice(0, 6).map((m) => {
              const home = m.homeTeam?.name ?? m.homePlaceholder ?? 'TBD';
              const away = m.awayTeam?.name ?? m.awayPlaceholder ?? 'TBD';
              const isMatchLive = LIVE_STATUSES.has(m.status);
              const tone = isMatchLive ? 'live' : m.status === 'OFFICIAL' ? 'ok' : 'warn';
              return (
                <li key={m.id} className="mc-fixture-item">
                  <div className="mc-fixture-head">
                    <div className="mc-matchup">
                      <strong>{home}</strong>
                      <span className="mc-vs-pill">v</span>
                      <strong>{away}</strong>
                    </div>
                    <span className={`status-pill ${tone}`}>
                      {isMatchLive && <span className="live-dot" aria-hidden />}
                      {STATUS_LABEL[m.status] ?? m.status}
                    </span>
                  </div>
                  <div className="row spread" style={{ flexWrap: 'wrap', gap: '0.45rem' }}>
                    <span className="muted" style={{ fontSize: '0.82rem' }}>
                      {[m.date, m.time, m.court].filter(Boolean).join(' · ') || 'Box cricket fixture'}
                      {m.winnerTeam ? ` · Winner: ${m.winnerTeam.name}` : ''}
                    </span>
                    <Link className="button secondary sm" to={`/v/${enc}/matches/${m.id}`}>
                      {isMatchLive ? 'Watch live →' : 'Scorecard'}
                    </Link>
                  </div>
                </li>
              );
            })}
          </ul>
        </section>
      )}

      {standings.data && standings.data.rows.length > 0 && (
        <section aria-label="Tournament standings">
          <StandingsAndOutlookPanel
            standings={standings.data}
            outlook={outlook.data}
            teamLogos={teamLogos}
          />
        </section>
      )}

      {leaderboards.data && (
        <section className="card" aria-label="Tournament leaderboards">
          <div className="row spread" style={{ marginBottom: '0.5rem' }}>
            <div>
              <p className="mc-eyebrow" style={{ margin: 0 }}>Stats</p>
              <h2 className="mc-display" style={{ margin: 0 }}>Leaderboards</h2>
            </div>
            <Link className="button secondary sm" to={`/v/${enc}/leaderboards`}>Full stats</Link>
          </div>
          <LeaderboardsPanel data={leaderboards.data} />
        </section>
      )}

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
    </div>
  );
}
