import { useState } from 'react';
import { useQuery } from '@tanstack/react-query';
import { Link, useParams } from 'react-router-dom';
import {
  api,
  type DeliveryView,
  type PublicMatchScoringView,
  type StandingsRow,
} from '../../api';
import { CONTROL_LABEL, DISMISSAL_LABEL, MATCH_STATUS_LABEL, inningsLabel, oversDisplay } from './shared';
import {
  BattingTable,
  BowlingTable,
  InningsCard,
  MomentumSparkline,
  buildInningsSeries,
  resolveInningsTeamIds,
} from './ScorecardPanels';
import './match-center.css';

/**
 * S30 (enhanced for Module 6): viewer live scorecard + batting/bowling cards (A-07) + Top performer (AC-LDR-06)
 * + ball history, driven by SSE invalidation (ViewerLayout) with 5 s polling fallback.
 */
export function PublicScorecardPage() {
  const { code, matchId } = useParams();
  const [inningsTab, setInningsTab] = useState<'all' | '1' | '2'>('all');
  const enc = encodeURIComponent(code ?? '');
  const base = `/api/v1/viewer/${enc}/matches/${matchId}/scoring`;
  const scoring = useQuery({
    queryKey: ['public-scoring', base],
    queryFn: () => api<PublicMatchScoringView>(base),
  });
  const deliveries = useQuery({
    queryKey: ['public-deliveries', base],
    queryFn: () => api<DeliveryView[]>(`${base}/deliveries`),
  });
  const standings = useQuery({
    queryKey: ['public-standings', code],
    queryFn: () => api<StandingsRow[]>(`/api/v1/viewer/${enc}/standings`),
  });

  if (!scoring.data) return <p className="muted">Loading scorecard…</p>;
  const match = scoring.data;
  const isLive = match.status === 'LIVE' || match.status === 'SUPER_OVER';
  const crr = match.score && match.score.legalBalls > 0
    ? ((match.score.runs * 6) / match.score.legalBalls).toFixed(2)
    : null;
  const inn1Summary = deliveries.data && match.currentInnings !== '1'
    ? buildInningsSeries(deliveries.data, '1')
    : null;
  const inn2Summary = deliveries.data
    ? buildInningsSeries(deliveries.data, '2')
    : null;
  const hasInn1 = inn1Summary && inn1Summary.points.length > 1;
  const inn1TeamName = match.currentInnings === '1' ? match.battingTeamName : match.bowlingTeamName;
  const inn2TeamName = match.currentInnings === '2' ? match.battingTeamName : match.bowlingTeamName;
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

  return (
    <div className="viewer-screen public-scorecard-screen">
      <div className="mc-page-header">
        <div>
          <p className="mc-eyebrow">Match Center · Live Scorecard</p>
          <h1 className="mc-display" style={{ margin: 0 }}>
            {match.homeTeamName && match.awayTeamName
              ? `${match.homeTeamName} v ${match.awayTeamName}`
              : 'Live scorecard'}
          </h1>
        </div>
        <Link className="button secondary sm" to={`/v/${enc}/big-screen?matchId=${matchId}`}>Big screen</Link>
      </div>

      <section className="mc-scorebug">
        <div className="mc-scorebug-top">
          <div className="row">
            <span className={`status-pill ${isLive || match.status === 'OFFICIAL' ? 'ok' : 'warn'}`}>
              {isLive && <span className="live-dot" aria-hidden />}
              {MATCH_STATUS_LABEL[match.status] ?? match.status}
            </span>
            {inningsLabel(match.currentInnings) && (
              <span className="mc-meta-chip">{inningsLabel(match.currentInnings)}</span>
            )}
            {match.battingTeamName && (
              <span className="mc-meta-chip">{match.battingTeamName} batting</span>
            )}
          </div>
          <div className="mc-score-rates">
            {crr && <span className="mc-rate-chip">CRR <strong>{crr}</strong></span>}
            {match.target != null && <span className="mc-rate-chip target">Target <strong>{match.target}</strong></span>}
          </div>
        </div>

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
          {match.score && <span className="mc-score-overs">({oversDisplay(match.score.legalBalls)} ov)</span>}
        </h2>
        {match.freeHitPending && <p className="alert warn" style={{ marginTop: '0.6rem', marginBottom: 0 }}>Free hit</p>}
        {match.lastSixBalls.length > 0 && (
          <div className="ball-strip" style={{ justifyContent: 'flex-start' }}>
            {match.lastSixBalls.map((b, i) => (
              <span key={i} className={`ball-chip${b === 'W' ? ' wicket' : (b.startsWith('NB') || b.startsWith('WD') ? ' extra' : '')}`}>
                {b}
              </span>
            ))}
          </div>
        )}
      </section>

      {deliveries.data && deliveries.data.some((d) => !d.voided && (d.innings === '1' || d.innings === '2')) && (
        <MomentumSparkline deliveries={deliveries.data} inn1Name={inn1TeamName} inn2Name={inn2TeamName} />
      )}

      {match.topPerformer && (
        <section className="mc-cap-card gold">
          <div>
            <span className="status-pill ok" style={{ marginBottom: '0.35rem' }}>Top performer</span>
            <p style={{ margin: '0.25rem 0 0' }}>
              <strong>{match.topPerformer.playerName}</strong> ({match.topPerformer.teamName})
            </p>
            <p className="muted" style={{ margin: '0.15rem 0 0', fontSize: '0.84rem' }}>
              {match.topPerformer.runs} runs, {match.topPerformer.wickets} wkts, {match.topPerformer.dots} dots
            </p>
          </div>
          <div className="mc-cap-stat" style={{ color: 'var(--amber, #fbbf24)' }}>
            {match.topPerformer.mvpPoints} <span style={{ fontSize: '0.9rem', color: 'var(--muted)' }}>MVP pts</span>
          </div>
        </section>
      )}

      {hasAnyCard && canSplitInnings ? (
        <section aria-label="Innings scorecards">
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

      <h2>Ball history</h2>
      <ul className="teamlist">
        {(deliveries.data ?? []).slice().reverse().map((d) => (
          <li key={d.id}>
            <span>
              Inn {d.innings} · Over {d.overNumber}.{d.ballInOver} · {CONTROL_LABEL[d.control] ?? d.control}
              {' '}· {d.runsBatter + d.runsExtra} run{d.runsBatter + d.runsExtra === 1 ? '' : 's'}
              {d.dismissalType && ` · ${DISMISSAL_LABEL[d.dismissalType] ?? d.dismissalType}`}
              {d.voided && ' · voided'}
            </span>
          </li>
        ))}
        {(deliveries.data ?? []).length === 0 && <li className="muted">No balls recorded yet.</li>}
      </ul>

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
