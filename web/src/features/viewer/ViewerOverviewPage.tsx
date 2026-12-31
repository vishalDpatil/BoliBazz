import { useState, type KeyboardEvent } from 'react';
import { useQuery } from '@tanstack/react-query';
import { Link, useNavigate, useParams } from 'react-router-dom';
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
import { copyText } from '../../shared/copyText';
import { ChampionsWall } from '../fixtures/ChampionsWall';
import { PlayoffBracket } from '../fixtures/PlayoffBracket';
import { STATUS_LABEL } from '../fixtures/shared';
import { FORMAT_LABEL } from '../../shared/labels';
import { MATCH_STATUS_LABEL, chaseSummary, inningsLabel, oversDisplay } from '../scoring/shared';
import { StandingsAndOutlookPanel } from '../standings/StandingsPanel';
import { LeaderboardsPanel } from '../standings/LeaderboardsPanel';
import '../scoring/match-center.css';

const LIVE_STATUSES = new Set(['LIVE', 'SUPER_OVER', 'SUSPENDED', 'INNINGS2_SUSPENDED']);
const VIEWER_STATUS_LABEL: Record<string, string> = { ...STATUS_LABEL, ...MATCH_STATUS_LABEL };

function LiveMatchSpotlight({ code, match }: { code: string; match: PublicFixturesView['matches'][number] }) {
  const navigate = useNavigate();
  const enc = encodeURIComponent(code);
  const [copied, setCopied] = useState(false);
  const scoring = useQuery({
    queryKey: ['public-scoring', code, match.id],
    queryFn: () => api<PublicMatchScoringView>(`/api/v1/viewer/${enc}/matches/${match.id}/scoring`),
    enabled: Boolean(code),
    refetchInterval: 5_000,
  });

  const s = scoring.data;
  const home = match.homeTeam?.name ?? match.homePlaceholder ?? 'Home';
  const away = match.awayTeam?.name ?? match.awayPlaceholder ?? 'Away';
  const directPath = `/v/${enc}/matches/${match.id}`;
  const fullLink = `${location.origin}${directPath}`;
  const isSuspended = match.status === 'SUSPENDED' || match.status === 'INNINGS2_SUSPENDED';
  const chase = chaseSummary(s?.target, s?.score, s?.oversLimit, s?.currentInnings);

  const openScorecard = () => navigate(directPath);
  const onCardKeyDown = (e: KeyboardEvent<HTMLElement>) => {
    if (e.target !== e.currentTarget) return;
    if (e.key === 'Enter' || e.key === ' ') {
      e.preventDefault();
      openScorecard();
    }
  };

  return (
    <section
      className="mc-scorebug"
      role="link"
      tabIndex={0}
      onClick={openScorecard}
      onKeyDown={onCardKeyDown}
      style={{
        cursor: 'pointer',
        borderTopColor: isSuspended ? 'var(--amber, #fbbf24)' : 'var(--green-2, #43c889)',
      }}
      aria-label={`Live match activity: ${home} vs ${away}. Click to open live scorecard`}
    >
      <div className="mc-scorebug-top">
        <div className="row" style={{ gap: '0.45rem' }}>
          <span className={`status-pill ${isSuspended ? 'warn' : 'live'}`}>
            <span className="live-dot" aria-hidden />
            {match.status === 'SUPER_OVER' ? 'Super Over Live' : isSuspended ? 'Paused' : 'Live Match'}
          </span>
          {s?.freeHitPending && !isSuspended && <strong className="free-hit">Free hit</strong>}
          {s?.currentInnings && <span className="mc-meta-chip">{inningsLabel(s.currentInnings)}</span>}
          {s?.battingTeamName && <span className="mc-meta-chip">{s.battingTeamName} batting</span>}
        </div>
        <div className="mc-score-rates">
          {s?.score && s.score.legalBalls > 0 && (
            <span className="mc-rate-chip">CRR <strong>{((s.score.runs * 6) / s.score.legalBalls).toFixed(2)}</strong></span>
          )}
          {chase?.rrr && <span className="mc-rate-chip target">RRR <strong>{chase.rrr}</strong></span>}
          {s?.target != null && (
            <span className="mc-rate-chip target">Target <strong>{s.target}</strong></span>
          )}
        </div>
      </div>

      {scoring.isError && <p role="status">Score updates interrupted. Retrying…</p>}
      <div className="mc-scorebug-main" style={{ marginBottom: '0.65rem' }}>
        <div>
          <p className="mc-eyebrow" style={{ marginBottom: '0.2rem' }}>{home} vs {away}</p>
          {s?.currentInnings === '2' && s.target != null && (
            <p className="muted" style={{ margin: '0 0 0.2rem', fontSize: '0.84rem', fontWeight: 600 }}>
              1st Innings: {s.bowlingTeamName ?? 'Batting 1st'} {s.target - 1} · Target {s.target}
            </p>
          )}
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
        {s?.lastSixBalls && s.lastSixBalls.length > 0 && (() => {
          const recentFive = s.lastSixBalls.slice(-5);
          return (
            <div className="ball-strip" style={{ justifyContent: 'flex-start' }} aria-label="Recent five deliveries">
              {recentFive.map((b, idx) => {
                const isLatest = idx === recentFive.length - 1;
                return (
                  <span
                    key={`${match.id}-b-${idx}`}
                    className={`ball-chip${b === 'W' || b.endsWith('+W') ? ' wicket' : b.startsWith('WD') || b.startsWith('NB') || b === 'RH' ? ' extra' : ''}`}
                    title={isLatest ? 'Latest delivery' : undefined}
                    style={isLatest ? { outline: '2px solid var(--gold, #fbbf24)', outlineOffset: '2px', fontWeight: 800 } : undefined}
                  >
                    {b}
                  </span>
                );
              })}
            </div>
          );
        })()}
      </div>

      {(s?.strikerName || s?.nonStrikerName || s?.bowlerName) && (() => {
        const strikerCard = s?.striker ? s.battingCard.find((b) => b.squadMemberId === s.striker) : undefined;
        const nonStrikerCard = s?.nonStriker ? s.battingCard.find((b) => b.squadMemberId === s.nonStriker) : undefined;
        const bowlerCard = s?.bowler ? s.bowlingCard.find((b) => b.squadMemberId === s.bowler) : undefined;
        const fmtBat = (c: typeof strikerCard) =>
          c ? `${c.runs} (${c.ballsFaced})${c.ballsFaced > 0 ? ` · SR ${((c.runs * 100) / c.ballsFaced).toFixed(0)}` : ''}` : null;
        return (
          <div className="mc-crease-strip" style={{ marginBottom: '0.75rem' }}>
            <div className="mc-crease-item">
              <span className="mc-crease-label">Striker *</span>
              <span className="mc-crease-val">{s?.strikerName || '—'}</span>
              {fmtBat(strikerCard) && <span className="mc-crease-stat mc-mono">{fmtBat(strikerCard)}</span>}
            </div>
            <div className="mc-crease-item">
              <span className="mc-crease-label">Non-striker</span>
              <span className="mc-crease-val">{s?.nonStrikerName || '—'}</span>
              {fmtBat(nonStrikerCard) && <span className="mc-crease-stat mc-mono">{fmtBat(nonStrikerCard)}</span>}
            </div>
            <div className="mc-crease-item">
              <span className="mc-crease-label">Bowler</span>
              <span className="mc-crease-val">{s?.bowlerName || '—'}</span>
              {bowlerCard && (
                <span className="mc-crease-stat mc-mono">
                  {bowlerCard.wickets}-{bowlerCard.runsConceded} ({oversDisplay(bowlerCard.legalBalls)})
                </span>
              )}
            </div>
          </div>
        );
      })()}

      <div className="row" style={{ flexWrap: 'wrap', gap: '0.5rem' }} onClick={(e) => e.stopPropagation()}>
        <Link className="button" to={directPath}>Watch live scorecard →</Link>
        <Link className="button secondary" to={`/v/${enc}/big-screen?matchId=${match.id}`}>Open big screen</Link>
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
  const navigate = useNavigate();
  const enc = encodeURIComponent(code ?? '');
  const [auctionCopied, setAuctionCopied] = useState(false);

  const q = useQuery({
    queryKey: ['viewer', code],
    queryFn: () => api<PublicSummary>(`/api/v1/viewer/${enc}`),
    staleTime: 30_000,
  });
  const fixtures = useQuery({
    queryKey: ['public-fixtures', code],
    queryFn: () => api<PublicFixturesView>(`/api/v1/viewer/${enc}/fixtures`),
    enabled: Boolean(q.data),
    staleTime: 5_000,
    refetchInterval: 10_000,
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
    enabled: Boolean(q.data),
    refetchInterval: 5_000,
  });
  const standings = useQuery({
    queryKey: ['public-standings-detail', code],
    queryFn: () => api<StandingsDetailView>(`/api/v1/viewer/${enc}/standings/detail`),
    enabled: Boolean(q.data),
    staleTime: 15_000,
  });
  const outlook = useQuery({
    queryKey: ['public-outlook', code],
    queryFn: () => api<QualificationOutlookView>(`/api/v1/viewer/${enc}/outlook`),
    enabled: Boolean(q.data),
    staleTime: 15_000,
  });
  const leaderboards = useQuery({
    queryKey: ['public-leaderboards', code],
    queryFn: () => api<LeaderboardsView>(`/api/v1/viewer/${enc}/leaderboards`),
    enabled: Boolean(q.data),
    staleTime: 15_000,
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
  const auctionLive = Boolean(
    auction.data && (auction.data.status === 'RUNNING' || auction.data.status === 'LIVE' || auction.data.status === 'PAUSED'),
  );
  const hasChampion = allMatches.some(m => m.slotLabel === 'Final' && m.status === 'OFFICIAL' && m.winnerTeam?.name);
  const hasLiveActivity = hasChampion || liveMatches.length > 0 || auctionLive;
  const auctionPath = `/v/${enc}/auction`;
  const auctionLink = `${location.origin}${auctionPath}`;
  const teamLogos = new Map(s.teams.map((t) => [t.name, t.logoUrl ?? null]));
  const nonByeMatches = allMatches.filter((m) => !m.bye);

  const openPathOnKey = (path: string) => (e: KeyboardEvent<HTMLElement>) => {
    if (e.target !== e.currentTarget) return;
    if (e.key === 'Enter' || e.key === ' ') {
      e.preventDefault();
      navigate(path);
    }
  };

  return (
    <div className="viewer-screen viewer-overview-screen">
      <section className="viewer-hero">
        <div>
          <p className="mc-eyebrow">{FORMAT_LABEL[s.format] ?? s.format} · {s.teamCount} Teams × {s.squadSize} Players</p>
          <h1 className="mc-display viewer-hero-title">{s.tournamentName}</h1>
          <div className="mc-meta-row" style={{ marginBottom: '0.85rem' }}>
            <span className="mc-meta-chip">{s.oversPerSide} overs · {s.playingSide}-a-side</span>
            <span className="mc-meta-chip">{i.totalMatches} matches</span>
            <span className="mc-meta-chip">{s.purse.toLocaleString('en-IN')} pts purse</span>
          </div>
        </div>
      </section>

      {fixtures.data && (
        <ChampionsWall
          matches={fixtures.data.matches}
          teams={s.teams}
          finalLink={(matchId) => ({ to: `/v/${enc}/matches/${matchId}`, label: 'Final Scorecard' })}
        />
      )}


      {hasChampion && <Link className="button secondary" to={`/v/${enc}/awards`}>Champion and awards</Link>}

      {liveMatches.map((m) => (
        <LiveMatchSpotlight key={m.id} code={code ?? ''} match={m} />
      ))}

      {auctionLive && auction.data && (
        <section
          className="mc-scorebug"
          role="link"
          tabIndex={0}
          onClick={() => navigate(auctionPath)}
          onKeyDown={openPathOnKey(auctionPath)}
          style={{ cursor: 'pointer' }}
          aria-label="Live auction activity. Click to open live auction"
        >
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
          <div className="row" style={{ flexWrap: 'wrap', gap: '0.5rem' }} onClick={(e) => e.stopPropagation()}>
            <Link className="button" to={auctionPath}>Open live auction →</Link>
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

      {fixtures.isError && <p role="status" className="alert warn">Match updates unavailable. Retrying…</p>}
      {!hasLiveActivity && !fixtures.isError && !fixtures.isPending && !auction.isPending && (
        <section
          className="card"
          role="link"
          tabIndex={0}
          onClick={() => navigate(nextUpMatch ? `/v/${enc}/matches/${nextUpMatch.id}` : auctionPath)}
          onKeyDown={openPathOnKey(nextUpMatch ? `/v/${enc}/matches/${nextUpMatch.id}` : auctionPath)}
          style={{ cursor: 'pointer', borderColor: 'rgba(67, 200, 137, 0.35)' }}
          aria-label="Live activity status. Click to open"
        >
          <div className="row spread" style={{ marginBottom: '0.45rem', flexWrap: 'wrap', gap: '0.4rem' }}>
            <span className="status-pill warn">
              {nextUpMatch ? 'Next up · no live activity right now' : 'Live activity · waiting to start'}
            </span>
            {nextUpMatch && (nextUpMatch.date || nextUpMatch.time) && (
              <span className="mc-meta-chip mc-mono">
                {[nextUpMatch.date, nextUpMatch.time].filter(Boolean).join(' · ')}
              </span>
            )}
          </div>
          <h2 className="mc-display" style={{ margin: '0 0 0.55rem' }}>
            {nextUpMatch
              ? `${nextUpMatch.homeTeam?.name ?? nextUpMatch.homePlaceholder ?? 'TBD'} v ${nextUpMatch.awayTeam?.name ?? nextUpMatch.awayPlaceholder ?? 'TBD'}`
              : 'Auction & matches will appear here live'}
          </h2>
          <div className="row" style={{ flexWrap: 'wrap', gap: '0.5rem' }} onClick={(e) => e.stopPropagation()}>
            {nextUpMatch ? (
              <Link className="button sm" to={`/v/${enc}/matches/${nextUpMatch.id}`}>Open match page →</Link>
            ) : (
              <Link className="button sm" to={auctionPath}>Open auction →</Link>
            )}
            <Link className="button secondary sm" to={`/v/${enc}/fixtures`}>All fixtures</Link>
            <Link className="button secondary sm" to={`/v/${enc}/big-screen`}>Big screen</Link>
          </div>
        </section>
      )}

      {s.format === 'KNOCKOUT' && fixtures.data && fixtures.data.matches.length > 0 && (
        <section className="card" aria-label="Knockout bracket">
          <div className="row spread" style={{ marginBottom: '0.65rem' }}>
            <div>
              <p className="mc-eyebrow" style={{ margin: 0 }}>Elimination Tree</p>
              <h2 className="mc-display" style={{ margin: 0 }}>Knockout Bracket</h2>
            </div>
            <Link className="button secondary sm" to={`/v/${enc}/standings`}>Full bracket →</Link>
          </div>
          <PlayoffBracket matches={fixtures.data.matches} mode="viewer" code={code} />
        </section>
      )}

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
                      {VIEWER_STATUS_LABEL[m.status] ?? m.status}
                    </span>
                  </div>
                  <div className="row spread" style={{ flexWrap: 'wrap', gap: '0.45rem' }}>
                    <span className="muted" style={{ fontSize: '0.82rem' }}>
                      {[m.date, m.time, m.court].filter(Boolean).join(' · ') || 'Box cricket fixture'}
                      {m.winnerTeam ? ` · Winner: ${m.winnerTeam.name}` : ''}
                    </span>
                    <Link className={isMatchLive ? 'button sm' : 'button secondary sm'} to={`/v/${enc}/matches/${m.id}`}>
                      {isMatchLive ? 'Watch live →' : 'Scorecard'}
                    </Link>
                  </div>
                </li>
              );
            })}
          </ul>
        </section>
      )}

      {s.format !== 'KNOCKOUT' && standings.data && standings.data.rows.length > 0 && (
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

      <p className="muted" style={{ fontSize: '0.82rem' }}>As of {new Date(s.asOf).toLocaleString('en-IN')}</p>
    </div>
  );
}
