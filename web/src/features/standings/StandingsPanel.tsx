import { Fragment, useState } from 'react';
import type {
  QualificationOutlookView,
  StandingsDetailView,
  StandingsDetailedRowView,
  TeamOutlookView,
} from '../../api';
import { TeamBadge } from '../../shared/ui/components';
import '../scoring/match-center.css';

function ballsToOvers(balls: number): string {
  const b = Math.round(balls);
  return `${Math.floor(b / 6)}.${b % 6}`;
}

function outlookPillClass(status: string): string {
  switch (status) {
    case 'QUALIFIED': return 'status-pill ok';
    case 'ELIMINATED': return 'status-pill bad';
    default: return 'status-pill warn';
  }
}

export function StandingsAndOutlookPanel({
  standings,
  outlook,
  drawSection,
  teamLogos,
}: {
  standings: StandingsDetailView;
  outlook?: QualificationOutlookView;
  drawSection?: React.ReactNode;
  teamLogos?: Map<string, string | null>;
}) {
  const [expandedTeam, setExpandedTeam] = useState<string | null>(null);

  return (
    <div>
      {standings.hasUnresolvedCutoffTie && (
        <div className="alert warn">
          Teams are level on every criterion at the qualification cut-off. Playoff places stay open until the organizer records a random draw.
        </div>
      )}

      {drawSection}

      <section className="card">
        <div className="row spread" style={{ marginBottom: '0.6rem' }}>
          <div>
            <p className="mc-eyebrow" style={{ margin: 0 }}>Standings</p>
            <h2 className="mc-display" style={{ margin: 0 }}>Points table</h2>
          </div>
          {outlook?.active && (
            <span className="status-pill ok">Top {outlook.cutoff} qualify</span>
          )}
        </div>
        {standings.rows.length === 0 ? (
          <p className="muted">No teams configured yet.</p>
        ) : (
          <>
            <p className="muted table-scroll-hint">Swipe table for NRR →</p>
            <div className="table-scroll">
              <table className="data-table standings-table">
            <thead>
              <tr>
                <th>#</th>
                <th>Team</th>
                <th className="num">P</th>
                <th className="num">W</th>
                <th className="num">L</th>
                <th className="num">T</th>
                <th className="num">NR</th>
                <th className="num">Pts</th>
                <th className="num">NRR</th>
              </tr>
            </thead>
            <tbody>
              {standings.rows.map((r: StandingsDetailedRowView) => {
                const open = expandedTeam === r.teamId;
                const inQualZone = outlook?.cutoff != null && r.rank <= outlook.cutoff;
                const flags: string[] = [];
                if (r.soWins > 0 || r.soLosses > 0) flags.push(`${r.soWins}W/${r.soLosses}L (SO)`);
                if (r.woWins > 0 || r.woLosses > 0) flags.push(`${r.woWins}W/${r.woLosses}L (WO)`);
                return (
                  <Fragment key={r.teamId}>
                    <tr className={inQualZone ? 'mc-qual-row' : undefined}>
                      <td className="mc-mono">{r.rank}{r.tiedGroupKey && !r.drawApplied ? '=' : ''}</td>
                      <td>
                        <button
                          type="button"
                          className="secondary"
                          style={{ minHeight: 36, padding: '0.2rem 0.5rem', border: 'none', textAlign: 'left', display: 'inline-flex', alignItems: 'center', gap: '0.45rem' }}
                          onClick={() => setExpandedTeam(open ? null : r.teamId)}
                          aria-expanded={open}
                        >
                          {teamLogos && (
                            <TeamBadge
                              shortCode={r.teamName.slice(0, 3).toUpperCase()}
                              logoUrl={teamLogos.get(r.teamName) ?? teamLogos.get(r.teamId) ?? null}
                              size="sm"
                            />
                          )}
                          <strong>{r.teamName}</strong>{' '}
                          <span className="muted" style={{ fontSize: '0.8rem' }}>
                            {r.nrrDetails.length > 0 ? (open ? '▾' : '▸') : ''}
                          </span>
                        </button>
                        {flags.length > 0 && (
                          <div className="muted" style={{ fontSize: '0.75rem', paddingLeft: '0.5rem' }}>{flags.join(' · ')}</div>
                        )}
                      </td>
                      <td className="num">{r.played}</td>
                      <td className="num">{r.won}</td>
                      <td className="num">{r.lost}</td>
                      <td className="num">{r.tied}</td>
                      <td className="num">{r.noResult}</td>
                      <td className="num"><strong>{r.points}</strong></td>
                      <td className={`num mc-mono ${r.nrr >= 0 ? 'mc-nrr-pos' : 'mc-nrr-neg'}`}>
                        {r.nrr >= 0 ? `+${r.nrr.toFixed(3)}` : r.nrr.toFixed(3)}
                      </td>
                    </tr>
                    {open && (
                      <tr>
                        <td colSpan={9} style={{ background: 'var(--card-2)', padding: '0.6rem' }}>
                          <strong style={{ fontSize: '0.85rem' }}>Per-match NRR breakdown ({r.teamName})</strong>
                          {r.nrrDetails.length === 0 ? (
                            <p className="muted" style={{ margin: '0.3rem 0 0' }}>No Official league matches yet.</p>
                          ) : (
                            <ul className="teamlist" style={{ marginTop: '0.3rem' }}>
                              {r.nrrDetails.map((d) => (
                                <li key={d.matchId} style={{ padding: '0.35rem 0', fontSize: '0.84rem', flexWrap: 'wrap', gap: '0.2rem 0.6rem' }}>
                                  <span style={{ flex: '1 1 140px' }}>
                                    <strong>v {d.opponentName}</strong> · {d.outcomeCode}
                                  </span>
                                  <span className="muted">
                                    {d.excludedFromNrr
                                      ? 'Excluded from NRR'
                                      : `For ${d.runsScored}/${ballsToOvers(d.ballsFaced)}${d.allOutQuotaApplied ? ' (full quota)' : ''} · Agst ${d.runsConceded}/${ballsToOvers(d.ballsBowled)}`}
                                  </span>
                                </li>
                              ))}
                            </ul>
                          )}
                        </td>
                      </tr>
                    )}
                  </Fragment>
                );
              })}
            </tbody>
          </table>
            </div>
          </>
        )}
        {standings.rows.length > 0 && (
          <p className="muted" style={{ margin: '0.65rem 0 0', fontSize: '0.78rem' }}>
            NRR = Runs per over scored − Runs per over conceded. Tap a team name for the per-match breakdown.
          </p>
        )}
      </section>

      {outlook && (
        <section className="card">
          <h2 style={{ marginTop: 0 }}>Qualification outlook</h2>
          {!outlook.active ? (
            <p className="muted">{outlook.inactiveReason}</p>
          ) : (
            <>
              <p className="muted" style={{ marginTop: 0 }}>
                Based on {outlook.officialMatches} of {outlook.totalMatches} Official league matches (top {outlook.cutoff}).
              </p>
              <ul className="teamlist">
                {outlook.teams.map((t: TeamOutlookView) => (
                  <li key={t.teamId} style={{ alignItems: 'flex-start', flexDirection: 'column', gap: '0.35rem' }}>
                    <div className="row spread" style={{ width: '100%' }}>
                      <strong>{t.teamName} <span className="muted">({t.currentPoints} pts · max {t.maxPossiblePoints})</span></strong>
                      <span className={outlookPillClass(t.status)}>{t.statusLabel}</span>
                    </div>
                    {t.summary && <p className="muted" style={{ margin: 0, fontSize: '0.88rem' }}>{t.summary}</p>}
                    {t.nrrMarginHint && (
                      <p className="muted" style={{ margin: 0, fontSize: '0.84rem' }}>
                        NRR target (ref {t.nrrMarginHint.referenceScore}): bat first win by {t.nrrMarginHint.minWinMarginRuns}+ runs, or chase within {t.nrrMarginHint.chaseWithinOvers} overs.
                      </p>
                    )}
                  </li>
                ))}
              </ul>
            </>
          )}
        </section>
      )}
    </div>
  );
}
