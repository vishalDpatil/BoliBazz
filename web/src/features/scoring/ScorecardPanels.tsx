import type { ReactNode } from 'react';
import type { DeliveryView, PublicMatchScoringView, StandingsRow } from '../../api';
import { oversDisplay } from './shared';

export type MatchBatterLine = PublicMatchScoringView['battingCard'][number];
export type MatchBowlerLine = PublicMatchScoringView['bowlingCard'][number];

interface SparkPoint {
  ball: number;
  runs: number;
  wicket: boolean;
  overLabel: string;
}

export function buildInningsSeries(rows: DeliveryView[], innings: string) {
  const sorted = rows
    .filter((d) => !d.voided && d.innings === innings)
    .sort((a, b) => a.sequence - b.sequence);
  const points: SparkPoint[] = [{ ball: 0, runs: 0, wicket: false, overLabel: '0.0' }];
  let totalRuns = 0;
  let legalBalls = 0;
  let wickets = 0;
  let runOuts = 0;
  let stumpings = 0;
  sorted.forEach(d => {
    if (d.dismissalType === 'RUN_OUT') runOuts += 1;
    if (d.dismissalType === 'STUMPED') stumpings += 1;
    totalRuns += d.runsBatter + d.runsExtra;
    if (d.isLegal) legalBalls += 1;
    const isWicket = Boolean(d.dismissalType) && d.control !== 'RETIRED_HURT';
    if (isWicket) wickets += 1;
    points.push({
      ball: points.length,
      runs: totalRuns,
      wicket: isWicket,
      overLabel: `${d.overNumber}.${d.ballInOver}`,
    });
  });
  const runRate = legalBalls > 0 ? ((totalRuns * 6) / legalBalls).toFixed(2) : '0.00';
  return { points, totalRuns, wickets, legalBalls, runRate, runOuts, stumpings };
}

export function resolveInningsTeamIds(
  match: PublicMatchScoringView,
  standingsRows: StandingsRow[],
  inn1TeamName?: string | null,
  inn2TeamName?: string | null,
): { inn1TeamId?: string; inn2TeamId?: string } {
  const byName = new Map(standingsRows.map((r) => [r.teamName, r.teamId]));
  let inn1TeamId = inn1TeamName ? byName.get(inn1TeamName) : undefined;
  let inn2TeamId = inn2TeamName ? byName.get(inn2TeamName) : undefined;

  if (match.currentInnings === '1' && match.battingTeamId) {
    inn1TeamId = inn1TeamId ?? match.battingTeamId;
  } else if (match.currentInnings === '2' && match.battingTeamId) {
    inn2TeamId = inn2TeamId ?? match.battingTeamId;
  }

  const distinctIds = Array.from(
    new Set([
      ...match.battingCard.map((b) => b.teamId),
      ...match.bowlingCard.map((b) => b.teamId),
    ].filter(Boolean)),
  );

  if (inn1TeamId && !inn2TeamId) {
    inn2TeamId = distinctIds.find((id) => id !== inn1TeamId);
  } else if (inn2TeamId && !inn1TeamId) {
    inn1TeamId = distinctIds.find((id) => id !== inn2TeamId);
  } else if (!inn1TeamId && !inn2TeamId && distinctIds.length > 0) {
    inn1TeamId = match.battingCard[0]?.teamId ?? distinctIds[0];
    inn2TeamId = distinctIds.find((id) => id !== inn1TeamId);
  }

  return { inn1TeamId, inn2TeamId };
}

export function MomentumSparkline({
  deliveries,
  inn1Name,
  inn2Name,
}: {
  deliveries: DeliveryView[];
  inn1Name?: string | null;
  inn2Name?: string | null;
}) {
  const inn1 = buildInningsSeries(deliveries, '1');
  const inn2 = buildInningsSeries(deliveries, '2');
  if (inn1.points.length <= 1 && inn2.points.length <= 1) return null;

  const width = 600;
  const height = 176;
  const padLeft = 36;
  const padRight = 14;
  const padTop = 14;
  const padBottom = 24;
  const plotW = width - padLeft - padRight;
  const plotH = height - padTop - padBottom;

  const maxBalls = Math.max(inn1.points.length - 1, inn2.points.length - 1, 1);
  const maxRuns = Math.max(10, ...inn1.points.map((p) => p.runs), ...inn2.points.map((p) => p.runs));

  const toX = (ball: number) => padLeft + (ball / maxBalls) * plotW;
  const toY = (runs: number) => padTop + plotH - (runs / maxRuns) * plotH;

  const toLinePath = (pts: SparkPoint[]) =>
    pts.map((p, i) => `${i === 0 ? 'M' : 'L'}${toX(p.ball).toFixed(1)},${toY(p.runs).toFixed(1)}`).join(' ');

  const toAreaPath = (pts: SparkPoint[]) => {
    if (pts.length <= 1) return '';
    const last = pts[pts.length - 1];
    const baseY = (padTop + plotH).toFixed(1);
    return `${toLinePath(pts)} L${toX(last.ball).toFixed(1)},${baseY} L${toX(0).toFixed(1)},${baseY} Z`;
  };

  const gridTicks = [0, Math.round(maxRuns / 2), maxRuns];

  return (
    <section className="mc-sparkline-card" aria-label="Innings run progression sparkline">
      <div className="mc-sparkline-header">
        <div>
          <p className="mc-eyebrow" style={{ marginBottom: '0.1rem' }}>Ball-by-Ball Momentum</p>
          <h2 className="mc-display" style={{ margin: 0, fontSize: '1.15rem' }}>Run Progression</h2>
        </div>
        <div className="mc-sparkline-legend">
          {inn1.points.length > 1 && (
            <span className="mc-legend-item">
              <span className="mc-legend-dot inn1" aria-hidden />
              {inn1Name ? `${inn1Name} (Inn 1)` : 'Inn 1'}: <strong style={{ color: 'var(--ink, #f8fafc)' }}>{inn1.totalRuns}/{inn1.wickets}</strong> ({inn1.runRate} RR)
            </span>
          )}
          {inn2.points.length > 1 && (
            <span className="mc-legend-item">
              <span className="mc-legend-dot inn2" aria-hidden />
              {inn2Name ? `${inn2Name} (Inn 2)` : 'Inn 2'}: <strong style={{ color: 'var(--ink, #f8fafc)' }}>{inn2.totalRuns}/{inn2.wickets}</strong> ({inn2.runRate} RR)
            </span>
          )}
          <span className="mc-legend-item">
            <span className="mc-legend-dot wicket" aria-hidden />
            Wicket
          </span>
        </div>
      </div>

      {[inn1, inn2].map((series, index) => {
        if (series.points.length === 1) return null;
        const innings = index + 1;
        const fielders = index === 0 ? inn2Name : inn1Name;
        return (
          <div className="fielding-line" key={innings}>
            <strong>Fielding · {fielders || 'Innings ' + innings}</strong>
            <span>Run outs {series.runOuts}</span>
            <span>Stumpings {series.stumpings}</span>
          </div>
        );
      })}
      <svg className="mc-sparkline-svg" viewBox={`0 0 ${width} ${height}`} role="img" aria-label="Cumulative runs per ball for innings 1 and 2">
        <defs>
          <linearGradient id="mc-inn1-area" x1="0" y1="0" x2="0" y2="1">
            <stop offset="0%" stopColor="#22d3ee" stopOpacity="0.26" />
            <stop offset="100%" stopColor="#22d3ee" stopOpacity="0" />
          </linearGradient>
          <linearGradient id="mc-inn2-area" x1="0" y1="0" x2="0" y2="1">
            <stop offset="0%" stopColor="#22c55e" stopOpacity="0.24" />
            <stop offset="100%" stopColor="#22c55e" stopOpacity="0" />
          </linearGradient>
        </defs>

        {gridTicks.map((tick) => {
          const y = toY(tick);
          return (
            <g key={tick}>
              <line
                x1={padLeft}
                y1={y}
                x2={width - padRight}
                y2={y}
                stroke="rgba(148, 163, 184, 0.16)"
                strokeDasharray="3 4"
              />
              <text
                x={padLeft - 6}
                y={y + 3}
                textAnchor="end"
                fill="rgba(148, 163, 184, 0.8)"
                fontSize="10"
                className="mc-mono"
              >
                {tick}
              </text>
            </g>
          );
        })}

        {inn1.points.length > 1 && (
          <>
            <path className="mc-sparkline-area" d={toAreaPath(inn1.points)} fill="url(#mc-inn1-area)" />
            <path
              className="mc-sparkline-path"
              d={toLinePath(inn1.points)}
              stroke="#22d3ee"
              pathLength={100}
            />
            {inn1.points.filter((p) => p.wicket).map((p) => (
              <circle
                key={`w1-${p.ball}`}
                className="mc-sparkline-wicket"
                cx={toX(p.ball)}
                cy={toY(p.runs)}
                r={3.8}
                fill="#ef4444"
                stroke="#0c1220"
                strokeWidth="1.5"
              >
                <title>{`Inn 1 Wicket · ${p.overLabel} (${p.runs} runs)`}</title>
              </circle>
            ))}
          </>
        )}

        {inn2.points.length > 1 && (
          <>
            <path className="mc-sparkline-area" d={toAreaPath(inn2.points)} fill="url(#mc-inn2-area)" />
            <path
              className="mc-sparkline-path inn2"
              d={toLinePath(inn2.points)}
              stroke="#22c55e"
              pathLength={100}
            />
            {inn2.points.filter((p) => p.wicket).map((p) => (
              <circle
                key={`w2-${p.ball}`}
                className="mc-sparkline-wicket"
                cx={toX(p.ball)}
                cy={toY(p.runs)}
                r={3.8}
                fill="#ef4444"
                stroke="#0c1220"
                strokeWidth="1.5"
              >
                <title>{`Inn 2 Wicket · ${p.overLabel} (${p.runs} runs)`}</title>
              </circle>
            ))}
          </>
        )}

        <text x={padLeft} y={height - 5} fill="rgba(148, 163, 184, 0.75)" fontSize="10" className="mc-mono">
          Start
        </text>
        <text x={width - padRight} y={height - 5} textAnchor="end" fill="rgba(148, 163, 184, 0.75)" fontSize="10" className="mc-mono">
          {maxBalls} ball{maxBalls === 1 ? '' : 's'}
        </text>
      </svg>
    </section>
  );
}

export function InningsCard({
  inningsLabelText,
  battingTeamName,
  bowlingTeamName,
  scoreText,
  batting,
  bowling,
  footer,
}: {
  inningsLabelText: string;
  battingTeamName?: string | null;
  bowlingTeamName?: string | null;
  scoreText: string | null;
  batting: MatchBatterLine[];
  bowling: MatchBowlerLine[];
  footer?: ReactNode;
}) {
  return (
    <div className="mc-innings-card">
      <div className="mc-innings-head">
        <div className="mc-innings-head-left">
          <span className="mc-meta-chip">{inningsLabelText}</span>
          <h2 className="mc-innings-title">{battingTeamName ?? inningsLabelText}</h2>
        </div>
        {scoreText && <span className="mc-innings-score mc-mono"><strong>{scoreText}</strong></span>}
      </div>

      {batting.length > 0 && (
        <div className="table-scroll">
          <h3 className="mc-innings-subhead">Batting{battingTeamName ? ` · ${battingTeamName}` : ''}</h3>
          <BattingTable rows={batting} />
        </div>
      )}

      {bowling.length > 0 && (
        <div className="table-scroll">
          <h3 className="mc-innings-subhead">Bowling{bowlingTeamName ? ` · ${bowlingTeamName}` : ''}</h3>
          <BowlingTable rows={bowling} />
        </div>
      )}

      {footer && <div className="mc-innings-footer">{footer}</div>}
    </div>
  );
}

export function BattingTable({ rows }: { rows: MatchBatterLine[] }) {
  return (
    <table className="data-table">
      <thead>
        <tr>
          <th>Batter</th>
          <th className="num">R</th>
          <th className="num">B</th>
          <th className="num">1D</th>
          <th className="num">2D</th>
          <th className="num" title="4 Boundary">4B</th>
          <th className="num" title="4 Running between wickets">4R</th>
        </tr>
      </thead>
      <tbody>
        {rows.map((b) => (
          <tr key={b.squadMemberId}>
            <td>
              <strong>{b.playerName}</strong>
              {b.out && b.dismissalSummary && <div className="muted" style={{ fontSize: '0.78rem' }}>{b.dismissalSummary}</div>}
              {!b.out && <div className="muted" style={{ fontSize: '0.78rem' }}>not out</div>}
            </td>
            <td className="num"><strong>{b.runs}</strong></td>
            <td className="num">{b.ballsFaced}</td>
            <td className="num">{b.ones}</td>
            <td className="num">{b.twos}</td>
            <td className="num">{b.fours}</td>
            <td className="num">{b.runningFours}</td>
          </tr>
        ))}
      </tbody>
    </table>
  );
}

export function BowlingTable({ rows }: { rows: MatchBowlerLine[] }) {
  return (
    <table className="data-table">
      <thead>
        <tr>
          <th>Bowler</th>
          <th className="num">O</th>
          <th className="num">R</th>
          <th className="num">W</th>
          <th className="num" title="Dot balls">DOT</th>
          <th className="num">WD</th>
          <th className="num">NB</th>
        </tr>
      </thead>
      <tbody>
        {rows.map((b) => (
          <tr key={b.squadMemberId}>
            <td><strong>{b.playerName}</strong></td>
            <td className="num">{oversDisplay(b.legalBalls)}</td>
            <td className="num">{b.runsConceded}</td>
            <td className="num"><strong>{b.wickets}</strong></td>
            <td className="num">{b.dots}</td>
            <td className="num">{b.wides}</td>
            <td className="num">{b.noBalls}</td>
          </tr>
        ))}
      </tbody>
    </table>
  );
}
