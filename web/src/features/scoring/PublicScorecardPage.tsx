import { useEffect, useState } from 'react';
import { useQuery } from '@tanstack/react-query';
import { Link, useLocation, useParams } from 'react-router-dom';
import {
  api,
  type DeliveryView,
  type PublicMatchScoringView,
  type StandingsRow,
} from '../../api';
import { QueryErrorNotice } from '../../shared/ui/components';
import { MATCH_STATUS_LABEL, chaseSummary, inningsLabel, oversDisplay } from './shared';
import {
  computeExtras,
  computeFallOfWickets,
  computeOverSummaries,
  computePartnership,
  computeResultBanner,
  deliveryChipLabel,
  deliveryChipTone,
  deliveryCommentary,
  formatDeliveryOver,
} from './cricbuzzStats';
import {
  BattingTable,
  BowlingTable,
  InningsCard,
  MomentumSparkline,
  buildInningsSeries,
  resolveInningsTeamIds,
} from './ScorecardPanels';
import { OfficialWinner } from './OfficialWinner';
import { ManOfTheMatchModal, isMomPopupDismissed, markMomPopupDismissed } from './ManOfTheMatchModal';
import './match-center.css';

/**
 * S30 (enhanced for Module 6): viewer live scorecard + batting/bowling cards (A-07) + Top performer (AC-LDR-06)
 * + ball history, driven by SSE invalidation (ViewerLayout) with 5 s polling fallback.
 */
export function PublicScorecardPage() {
  const { code, matchId } = useParams();
  const commentaryOnly = useLocation().pathname.endsWith("/commentary");
  const [inningsTab, setInningsTab] = useState<'all' | '1' | '2'>('all');
  const [momPopupOpen, setMomPopupOpen] = useState(false);
  const [showRunProgression, setShowRunProgression] = useState(false);
  const enc = encodeURIComponent(code ?? '');
  const base = `/api/v1/viewer/${enc}/matches/${matchId}/scoring`;
  const scoring = useQuery({
    queryKey: ['public-scoring', base],
    queryFn: () => api<PublicMatchScoringView>(base),
    refetchInterval: 5_000,
  });
  useEffect(() => {
    const m = scoring.data;
    if (m?.status === 'OFFICIAL' && m.topPerformer && matchId && !isMomPopupDismissed(matchId)) {
      setMomPopupOpen(true);
    }
  }, [scoring.data?.status, scoring.data?.topPerformer, matchId]);
  const deliveries = useQuery({
    queryKey: ['public-deliveries', base],
    queryFn: () => api<DeliveryView[]>(`${base}/deliveries`),
    refetchInterval: 5_000,
  });
  const standings = useQuery({
    queryKey: ['public-standings', code],
    queryFn: () => api<StandingsRow[]>(`/api/v1/viewer/${enc}/standings`),
  });

  if (!scoring.data) {
    if (scoring.error) return <QueryErrorNotice error={scoring.error} fallback="Could not load the scorecard." retry={scoring.refetch} />;
    return <p className="muted">Loading scorecard…</p>;
  }
  const match = scoring.data;
  const isLive = match.status === 'LIVE' || match.status === 'SUPER_OVER';
  const crr = match.score && match.score.legalBalls > 0
    ? ((match.score.runs * 6) / match.score.legalBalls).toFixed(2)
    : null;
  const chase = isLive ? chaseSummary(match.target, match.score, match.oversLimit, match.currentInnings) : null;
  const inn1Summary = deliveries.data && match.currentInnings !== '1'
    ? buildInningsSeries(deliveries.data, '1')
    : null;
  const inn2Summary = deliveries.data
    ? buildInningsSeries(deliveries.data, '2')
    : null;
  const hasInn1 = inn1Summary && inn1Summary.points.length > 1;
  const isSuperOverInnings = Boolean(match.currentInnings?.startsWith('SO'));
  const inn1TeamName = match.currentInnings === '1'
    ? match.battingTeamName
    : match.currentInnings === '2'
      ? match.bowlingTeamName
      : isSuperOverInnings
        ? (match.currentInnings?.endsWith('B') ? match.battingTeamName : match.bowlingTeamName)
        : match.homeTeamName;
  const inn2TeamName = match.currentInnings === '2'
    ? match.battingTeamName
    : match.currentInnings === '1'
      ? match.bowlingTeamName
      : isSuperOverInnings
        ? (match.currentInnings?.endsWith('B') ? match.bowlingTeamName : match.battingTeamName)
        : match.awayTeamName;
  const { inn1TeamId, inn2TeamId } = resolveInningsTeamIds(match, standings.data ?? [], inn1TeamName, inn2TeamName);
  const canSplitInnings = Boolean(inn1TeamId);
  const inn1Batting = canSplitInnings ? match.battingCard.filter((b) => b.teamId === inn1TeamId) : match.battingCard;
  const inn1Bowling = canSplitInnings
    ? match.bowlingCard.filter((b) => (inn2TeamId ? b.teamId === inn2TeamId : b.teamId !== inn1TeamId))
    : match.bowlingCard;
  const inn2Batting = canSplitInnings && inn2TeamId ? match.battingCard.filter((b) => b.teamId === inn2TeamId) : [];
  const inn2Bowling = canSplitInnings && inn1TeamId ? match.bowlingCard.filter((b) => b.teamId === inn1TeamId) : [];
  const hasInn2Data = inn2Batting.length > 0 || inn2Bowling.length > 0;
  const hasAnyCard = match.battingCard.length > 0 || match.bowlingCard.length > 0;
  const allDeliveries = deliveries.data ?? [];
  const nameById = new Map<string, string>();
  for (const b of match.battingCard) nameById.set(b.squadMemberId, b.playerName);
  for (const b of match.bowlingCard) nameById.set(b.squadMemberId, b.playerName);
  const nameOf = (id: string | null | undefined) => (id ? (nameById.get(id) ?? 'Batter') : '—');
  const battingLineById = new Map(match.battingCard.map((b) => [b.squadMemberId, b]));
  const bowlingLineById = new Map(match.bowlingCard.map((b) => [b.squadMemberId, b]));
  const strikerLine = match.striker ? battingLineById.get(match.striker) : undefined;
  const nonStrikerLine = match.nonStriker ? battingLineById.get(match.nonStriker) : undefined;
  const bowlerLine = match.bowler ? bowlingLineById.get(match.bowler) : undefined;
  const activeInn = match.currentInnings ?? '1';
  const partnership = computePartnership(allDeliveries, activeInn, nameOf);
  const overSummaries = computeOverSummaries(allDeliveries, activeInn);
  const inn1Extras = computeExtras(allDeliveries, '1');
  const inn2Extras = computeExtras(allDeliveries, '2');
  const inn1Fow = computeFallOfWickets(allDeliveries, '1', nameOf);
  const inn2Fow = computeFallOfWickets(allDeliveries, '2', nameOf);
  const resultBanner = computeResultBanner({
    deliveries: allDeliveries,
    inn1TeamName,
    inn2TeamName,
    oversLimit: match.oversLimit,
    status: match.status,
  });

  const scorecardUrl = `/v/${enc}/matches/${matchId}`;
  const commentaryList = allDeliveries
    .filter((d) => inningsTab === 'all' || d.innings === inningsTab)
    .slice()
    .reverse();
  const commentary = (
    <section className="card">
      <div className="mc-section-head">
        <h2>Ball history</h2>
        {!commentaryOnly && (
          <Link className="button secondary sm" to={scorecardUrl + '/commentary'}>Open match commentary</Link>
        )}
      </div>
      <ul className="teamlist">
        {commentaryList.map((d) => {
          const tone = deliveryChipTone(d);
          return (
            <li key={d.id} style={d.voided ? { opacity: 0.55 } : undefined}>
              <span className={`ball-chip${tone ? ` ${tone}` : ''}`} style={{ minWidth: 34, height: 34, fontSize: '0.8rem' }}>
                {deliveryChipLabel(d)}
              </span>
              <span className="flex-1">
                <span className="mc-mono" style={{ fontSize: '0.8rem', color: 'var(--muted)' }}>
                  Inn {d.innings} · {formatDeliveryOver(d)}
                </span>{' '}
                <strong>{deliveryCommentary(d)}</strong>
                {d.voided && <span className="status-pill bad" style={{ marginLeft: '0.4rem' }}>VOIDED</span>}
              </span>
            </li>
          );
        })}
        {commentaryList.length === 0 && (
          <li className="muted">No balls recorded in this innings yet.</li>
        )}
      </ul>
    </section>
  );

  if (commentaryOnly) {
    return <div className="match-center">
      <header className="mc-page-header viewer-detail-header">
        <Link to={scorecardUrl}>Back to scorecard</Link>
        <h1>Match commentary</h1>
        <p>{match.homeTeamName} v {match.awayTeamName}</p>
        {match.score && <strong>{match.score.runs}/{match.score.wickets} · {oversDisplay(match.score.legalBalls)} ov</strong>}
      </header>
      {commentary}
    </div>;
  }

  return (
    <div className="viewer-screen public-scorecard-screen">
      <section className="mc-scorebug mc-scorebug-unified">
        <div className="mc-scorebug-header">
          <div style={{ minWidth: 0 }}>
            <p className="mc-eyebrow">Match Center · Live Scorecard</p>
            <h1 className="mc-display mc-matchup-title">
              {match.homeTeamName && match.awayTeamName
                ? `${match.homeTeamName} v ${match.awayTeamName}`
                : 'Live scorecard'}
            </h1>
          </div>
          <Link className="button secondary sm mc-back-link" to={`/v/${enc}/fixtures`}>← Fixtures</Link>
        </div>

        <div className="mc-scorebug-top">
          <div className="mc-status-group">
            <span className={`status-pill ${isLive ? 'live' : match.status === 'OFFICIAL' ? 'ok' : 'warn'}`}>
              {isLive && <span className="live-dot" aria-hidden />}
              {MATCH_STATUS_LABEL[match.status] ?? match.status}
            </span>
            {inningsLabel(match.currentInnings) && (
              <span className="mc-meta-chip">{inningsLabel(match.currentInnings)}</span>
            )}
          </div>
          <div className="mc-score-rates">
            {crr && <span className="mc-rate-chip">CRR <strong>{crr}</strong></span>}
            {chase?.rrr && <span className="mc-rate-chip target">RRR <strong>{chase.rrr}</strong></span>}
            {match.target != null && <span className="mc-rate-chip target">Target <strong>{match.target}</strong></span>}
          </div>
        </div>

        {(match.battingTeamName || match.bowlingTeamName) && (
          <p className="mc-innings-context">
            {match.battingTeamName && <><strong>{match.battingTeamName}</strong> batting</>}
            {match.battingTeamName && match.bowlingTeamName && ' · '}
            {match.bowlingTeamName && <>{match.bowlingTeamName} bowling</>}
          </p>
        )}

        {match.status === 'OFFICIAL' && code && matchId && <OfficialWinner code={code} matchId={matchId} />}
        {match.statusMessage && <p className="alert warn">{match.statusMessage}</p>}
        {hasInn1 && inn1Summary && (
          <div className="row" style={{ gap: '0.5rem', marginBottom: '0.45rem', fontSize: '0.9rem', color: 'var(--muted)' }}>
            <span className="mc-meta-chip">1st Innings</span>
            <strong style={{ color: 'var(--ink)' }}>{inn1TeamName ?? '1st Innings'}</strong>
            <span className="mc-mono" style={{ color: 'var(--cyan)', fontWeight: 700 }}>
              {inn1Summary.totalRuns}/{inn1Summary.wickets} ({oversDisplay(inn1Summary.legalBalls)} ov)
            </span>
          </div>
        )}
        <h2 className="mc-score-hero" style={{ margin: 0 }}>
          {match.score ? `${match.score.runs}/${match.score.wickets}` : '—'}
          {match.score && <span className="mc-score-overs">({oversDisplay(match.score.legalBalls)} / {match.oversLimit} ov)</span>}
        </h2>
        {chase && (
          <p
            style={{
              margin: '0.35rem 0 0',
              fontSize: '0.95rem',
              fontWeight: 700,
              color: chase.reached ? '#86efac' : '#fde68a',
            }}
          >
            {chase.text}
          </p>
        )}
        {resultBanner && (
          <div className="alert ok" style={{ marginTop: '0.65rem', marginBottom: 0, fontWeight: 700 }}>
            {resultBanner}
          </div>
        )}
        {(match.strikerName || match.nonStrikerName || match.bowlerName) && (
          <div className="mc-crease-strip" style={{ marginTop: '0.65rem' }}>
            <div className="mc-crease-item">
              <span className="mc-crease-label">Striker *</span>
              <span className={`mc-crease-val${!match.strikerName ? ' is-pending' : ''}`}>
                {match.strikerName || 'New batter due'}
                {strikerLine && <span className="mc-mono muted" style={{ fontSize: '0.78rem', marginLeft: '0.3rem' }}>{strikerLine.runs} ({strikerLine.ballsFaced})</span>}
              </span>
            </div>
            <div className="mc-crease-item">
              <span className="mc-crease-label">Non-striker</span>
              <span className={`mc-crease-val${!match.nonStrikerName ? ' is-pending' : ''}`}>
                {match.nonStrikerName || 'New batter due'}
                {nonStrikerLine && <span className="mc-mono muted" style={{ fontSize: '0.78rem', marginLeft: '0.3rem' }}>{nonStrikerLine.runs} ({nonStrikerLine.ballsFaced})</span>}
              </span>
            </div>
            <div className="mc-crease-item">
              <span className="mc-crease-label">Bowler</span>
              <span className={`mc-crease-val${!match.bowlerName ? ' is-pending' : ''}`}>
                {match.bowlerName || 'Next bowler due'}
                {bowlerLine && <span className="mc-mono muted" style={{ fontSize: '0.78rem', marginLeft: '0.3rem' }}>{bowlerLine.wickets}-{bowlerLine.runsConceded} ({oversDisplay(bowlerLine.legalBalls)})</span>}
              </span>
            </div>
          </div>
        )}
        {allDeliveries.some((d) => !d.voided && d.innings === activeInn) && (
          <div className="mc-meta-strip">
            <span className="mc-meta-chip mc-mono">P’ship: <strong>{partnership.runs} ({partnership.balls})</strong></span>
            {partnership.lastWicket && (
              <span className="mc-meta-chip">
                Last wkt: <strong>{partnership.lastWicket.batterName}</strong> ({partnership.lastWicket.score}-{partnership.lastWicket.wicketNumber}, {partnership.lastWicket.overText} ov)
              </span>
            )}
            {overSummaries.map((ov) => (
              <span key={ov.overNumber} className="mc-meta-chip mc-mono" style={{ fontSize: '0.76rem' }}>
                Ov {ov.overNumber}: <strong>{ov.runs}</strong>r{ov.wickets > 0 ? ` (${ov.wickets}w)` : ''}
              </span>
            ))}
          </div>
        )}
        {match.freeHitPending && <p className="alert warn" style={{ marginTop: '0.6rem', marginBottom: 0 }}>Free hit</p>}
        {match.lastSixBalls.length > 0 && (() => {
          const recentFive = match.lastSixBalls.slice(-5);
          return (
            <div className="ball-strip" style={{ justifyContent: 'flex-start' }} aria-label="Recent five deliveries">
              {recentFive.map((b, i) => {
                const isLatest = i === recentFive.length - 1;
                return (
                  <span
                    key={i}
                    className={`ball-chip${b === 'W' ? ' wicket' : (b.startsWith('NB') || b.startsWith('WD') ? ' extra' : '')}`}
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
      </section>

      {match.topPerformer && (
        <section className="mc-cap-card gold" aria-label="Man of the Match">
          <div className="row" style={{ gap: '0.85rem', alignItems: 'center' }}>
            {match.topPerformer.photoUrl ? (
              <img
                src={match.topPerformer.photoUrl}
                alt={match.topPerformer.playerName}
                width={64}
                height={64}
                style={{ width: 64, height: 64, borderRadius: '50%', objectFit: 'cover', border: '2px solid var(--amber, #fbbf24)', flexShrink: 0 }}
              />
            ) : (
              <span
                aria-hidden
                style={{
                  width: 64, height: 64, borderRadius: '50%', flexShrink: 0,
                  display: 'inline-flex', alignItems: 'center', justifyContent: 'center',
                  fontWeight: 800, fontSize: '1.2rem',
                  border: '2px solid var(--amber, #fbbf24)', background: 'var(--card-2, #1e293b)', color: 'var(--amber, #fbbf24)',
                }}
              >
                {match.topPerformer.playerName.split(/\s+/).filter(Boolean).map((w) => w[0]).join('').slice(0, 2).toUpperCase()}
              </span>
            )}
            <div>
              <div className="row" style={{ gap: '0.4rem', marginBottom: '0.35rem', flexWrap: 'wrap' }}>
                <span className="status-pill ok">Man of the Match</span>
                {match.topPerformer.manual && <span className="mc-meta-chip">Organizer pick</span>}
              </div>
              <p style={{ margin: '0.25rem 0 0' }}>
                <strong>{match.topPerformer.playerName}</strong> ({match.topPerformer.teamName})
              </p>
              <p className="muted" style={{ margin: '0.15rem 0 0', fontSize: '0.84rem' }}>
                {match.topPerformer.runs} runs, {match.topPerformer.wickets} wkts, {match.topPerformer.dots} dots
              </p>
            </div>
          </div>
          <div style={{ textAlign: 'right' }}>
            <div className="mc-cap-stat" style={{ color: 'var(--amber, #fbbf24)' }}>
              {match.topPerformer.mvpPoints} <span style={{ fontSize: '0.9rem', color: 'var(--muted)' }}>MVP pts</span>
            </div>
            <div className="row" style={{ justifyContent: 'flex-end', gap: '0.4rem', marginTop: '0.4rem', flexWrap: 'wrap' }}>
              <button type="button" className="secondary sm" onClick={() => setMomPopupOpen(true)}>
                View popup
              </button>
              {match.status === 'OFFICIAL' && code && matchId && (
                <a
                  className="button secondary sm"
                  href={`/api/v1/viewer/${enc}/exports/cards/matches/${matchId}/mom.png`}
                  download="man-of-the-match.png"
                >
                  Instagram card (PNG)
                </a>
              )}
            </div>
          </div>
        </section>
      )}
      {momPopupOpen && match.status === 'OFFICIAL' && match.topPerformer && (
        <ManOfTheMatchModal
          mom={match.topPerformer}
          matchTitle={match.homeTeamName && match.awayTeamName ? `${match.homeTeamName} v ${match.awayTeamName}` : null}
          posterUrl={code && matchId ? `/api/v1/viewer/${enc}/exports/cards/matches/${matchId}/mom.png` : null}
          onClose={() => {
            if (matchId) markMomPopupDismissed(matchId);
            setMomPopupOpen(false);
          }}
        />
      )}

      {hasAnyCard && canSplitInnings ? (
        <section aria-label="Innings scorecards">
          <div className="mc-scorecard-toolbar">
            <div className="mc-tab-bar" role="tablist" aria-label="Innings filter">
              <button
                type="button"
                role="tab"
                aria-selected={inningsTab === 'all'}
                className={`mc-tab-btn${inningsTab === 'all' ? ' active' : ''}`}
                onClick={() => setInningsTab('all')}
              >
                All
              </button>
              <button
                type="button"
                role="tab"
                aria-selected={inningsTab === '1'}
                className={`mc-tab-btn${inningsTab === '1' ? ' active' : ''}`}
                onClick={() => setInningsTab('1')}
              >
                1st Innings{inn1TeamName ? ` · ${inn1TeamName}` : ''}
              </button>
              <button
                type="button"
                role="tab"
                aria-selected={inningsTab === '2'}
                className={`mc-tab-btn${inningsTab === '2' ? ' active' : ''}`}
                onClick={() => setInningsTab('2')}
                disabled={!hasInn2Data && match.currentInnings === '1'}
              >
                2nd Innings{inn2TeamName ? ` · ${inn2TeamName}` : ''}
              </button>
            </div>
            {deliveries.data && deliveries.data.some((d) => !d.voided && (d.innings === '1' || d.innings === '2')) && (
              <button
                type="button"
                className="secondary sm mc-progression-btn"
                aria-expanded={showRunProgression}
                onClick={() => setShowRunProgression((v) => !v)}
              >
                {showRunProgression ? 'Hide run progression ▴' : 'Show run progression ▾'}
              </button>
            )}
          </div>
          {showRunProgression && deliveries.data && (
            <div style={{ marginBottom: '0.75rem' }}>
              <MomentumSparkline deliveries={deliveries.data} inn1Name={inn1TeamName} inn2Name={inn2TeamName} />
            </div>
          )}

          {(inningsTab === 'all' || inningsTab === '1') && (inn1Batting.length > 0 || inn1Bowling.length > 0) && (
            <InningsCard
              inningsLabelText="1st Innings"
              battingTeamName={inn1TeamName}
              bowlingTeamName={inn2TeamName}
              scoreText={
                hasInn1 && inn1Summary
                  ? `${inn1Summary.totalRuns}/${inn1Summary.wickets} (${oversDisplay(inn1Summary.legalBalls)} ov)`
                  : (match.currentInnings === '1' && match.score
                    ? `${match.score.runs}/${match.score.wickets} (${oversDisplay(match.score.legalBalls)} ov)`
                    : null)
              }
              batting={inn1Batting}
              bowling={inn1Bowling}
              footer={
                <p style={{ margin: 0, fontSize: '0.84rem' }}>
                  <strong>Extras:</strong> <span className="mc-mono">{inn1Extras.label}</span>
                  {inn1Fow.length > 0 && (
                    <>
                      {' · '}
                      <strong>Fall of wickets:</strong>{' '}
                      <span className="muted">
                        {inn1Fow.map((f) => `${f.wicketNumber}-${f.score} (${f.batterName}, ${f.overText})`).join(', ')}
                      </span>
                    </>
                  )}
                </p>
              }
            />
          )}

          {(inningsTab === 'all' || inningsTab === '2') && (hasInn2Data || inningsTab === '2') && (
            hasInn2Data ? (
              <InningsCard
                inningsLabelText="2nd Innings"
                battingTeamName={inn2TeamName}
                bowlingTeamName={inn1TeamName}
                scoreText={
                  match.currentInnings === '2' && match.score
                    ? `${match.score.runs}/${match.score.wickets} (${oversDisplay(match.score.legalBalls)} ov)`
                    : (inn2Summary && inn2Summary.points.length > 1
                      ? `${inn2Summary.totalRuns}/${inn2Summary.wickets} (${oversDisplay(inn2Summary.legalBalls)} ov)`
                      : null)
                }
                batting={inn2Batting}
                bowling={inn2Bowling}
                footer={
                  <p style={{ margin: 0, fontSize: '0.84rem' }}>
                    <strong>Extras:</strong> <span className="mc-mono">{inn2Extras.label}</span>
                    {inn2Fow.length > 0 && (
                      <>
                        {' · '}
                        <strong>Fall of wickets:</strong>{' '}
                        <span className="muted">
                          {inn2Fow.map((f) => `${f.wicketNumber}-${f.score} (${f.batterName}, ${f.overText})`).join(', ')}
                        </span>
                      </>
                    )}
                  </p>
                }
              />
            ) : (
              <div className="mc-innings-card">
                <p className="muted" style={{ margin: 0 }}>2nd innings hasn't started yet.</p>
              </div>
            )
          )}
        </section>
      ) : (
        <>
          {deliveries.data && deliveries.data.some((d) => !d.voided && (d.innings === '1' || d.innings === '2')) && (
            <div style={{ marginBottom: '0.75rem' }}>
              <button
                type="button"
                className="secondary sm mc-progression-btn"
                aria-expanded={showRunProgression}
                onClick={() => setShowRunProgression((v) => !v)}
              >
                {showRunProgression ? 'Hide run progression ▴' : 'Show run progression ▾'}
              </button>
              {showRunProgression && (
                <div style={{ marginTop: '0.5rem' }}>
                  <MomentumSparkline deliveries={deliveries.data} inn1Name={inn1TeamName} inn2Name={inn2TeamName} />
                </div>
              )}
            </div>
          )}
          {match.battingCard.length > 0 && (
            <section className="card table-scroll">
              <h2 style={{ marginTop: 0 }}>Batting</h2>
              <BattingTable rows={match.battingCard} />
            </section>
          )}
          {match.bowlingCard.length > 0 && (
            <section className="card table-scroll">
              <h2 style={{ marginTop: 0 }}>Bowling</h2>
              <BowlingTable rows={match.bowlingCard} />
            </section>
          )}
        </>
      )}

      {commentary}

      <h2>Standings</h2>
      <div className="card table-scroll">
        <table className="data-table">
          <thead>
            <tr>
              <th>Team</th><th className="num">P</th><th className="num">W</th><th className="num">L</th>
              <th className="num">T</th><th className="num">NR</th><th className="num">Pts</th><th className="num">NRR</th>
            </tr>
          </thead>
          <tbody>
            {(standings.data ?? []).map((r) => (
              <tr key={r.teamId}>
                <td>{r.teamName}</td><td className="num">{r.played}</td><td className="num">{r.won}</td>
                <td className="num">{r.lost}</td><td className="num">{r.tied}</td><td className="num">{r.noResult}</td>
                <td className="num">{r.points}</td><td className="num">{r.nrr?.toFixed(3)}</td>
              </tr>
            ))}
          </tbody>
        </table>
      </div>
      {(standings.data ?? []).length === 0 && <p className="muted">No standings yet.</p>}
    </div>
  );
}
