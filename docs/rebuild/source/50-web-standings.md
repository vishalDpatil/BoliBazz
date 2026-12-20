# Frontend source: web/src/features/standings

Part of the BoliBazz full-source export. Each file below is exact. Recreate with `python docs/rebuild/restore_from_docs.py <folder>` or copy by hand.

| File | Lines |
|---|---|
| `web/src/features/standings/LeaderboardsPage.tsx` | 16 |
| `web/src/features/standings/LeaderboardsPanel.tsx` | 152 |
| `web/src/features/standings/PublicLeaderboardsPage.tsx` | 26 |
| `web/src/features/standings/PublicStandingsPage.tsx` | 32 |
| `web/src/features/standings/StandingsPage.tsx` | 120 |
| `web/src/features/standings/StandingsPanel.tsx` | 174 |

<!-- FILE: web/src/features/standings/LeaderboardsPage.tsx -->
### `web/src/features/standings/LeaderboardsPage.tsx`
```tsx
import { useQuery } from '@tanstack/react-query';
import { useParams } from 'react-router-dom';
import { api, type LeaderboardsView } from '../../api';
import { LeaderboardsPanel } from './LeaderboardsPanel';

/** S32: organizer leaderboards (Most runs, Most wickets, MVP). */
export function LeaderboardsPage() {
  const { tid } = useParams();
  const q = useQuery({
    queryKey: ['leaderboards', tid],
    queryFn: () => api<LeaderboardsView>(`/api/v1/tournaments/${tid}/leaderboards`),
  });

  if (!q.data) return <p className="muted">Loading leaderboards…</p>;
  return <LeaderboardsPanel data={q.data} />;
}
```

<!-- FILE: web/src/features/standings/LeaderboardsPanel.tsx -->
### `web/src/features/standings/LeaderboardsPanel.tsx`
```tsx
import { useState } from 'react';
import type { LeaderboardsView, PlayerMatchLine } from '../../api';
import '../scoring/match-center.css';

type BoardTab = 'runs' | 'wickets' | 'mvp';

function oversText(balls: number): string {
  return `${Math.floor(balls / 6)}.${balls % 6}`;
}

export function LeaderboardsPanel({ data }: { data: LeaderboardsView }) {
  const [tab, setTab] = useState<BoardTab>('runs');
  const [showAll, setShowAll] = useState(false);
  const [selected, setSelected] = useState<{ name: string; team: string; lines: PlayerMatchLine[] } | null>(null);

  const list = tab === 'runs' ? data.mostRuns : tab === 'wickets' ? data.mostWickets : data.mvp;
  const visible = showAll ? list : list.slice(0, 5);
  const leader = list[0];

  const capTone = tab === 'runs' ? 'orange' : tab === 'wickets' ? 'purple' : 'gold';
  const capLabel = tab === 'runs' ? 'Orange Cap Leader' : tab === 'wickets' ? 'Purple Cap Leader' : 'Tournament MVP Leader';

  return (
    <div>
      <div className="tabs" role="tablist">
        <button type="button" className={tab === 'runs' ? 'active' : ''} onClick={() => { setTab('runs'); setShowAll(false); }}>
          Most runs
        </button>
        <button type="button" className={tab === 'wickets' ? 'active' : ''} onClick={() => { setTab('wickets'); setShowAll(false); }}>
          Most wickets
        </button>
        <button type="button" className={tab === 'mvp' ? 'active' : ''} onClick={() => { setTab('mvp'); setShowAll(false); }}>
          MVP
        </button>
      </div>

      {leader && (
        <section className={`mc-cap-card ${capTone}`}>
          <div>
            <p className="mc-eyebrow" style={{ margin: 0 }}>{capLabel}</p>
            <h2 className="mc-display" style={{ margin: '0.15rem 0 0.1rem', fontSize: '1.5rem' }}>{leader.playerName}</h2>
            <p className="muted" style={{ margin: 0, fontSize: '0.85rem' }}>
              {leader.teamName} · {leader.matches} match{leader.matches === 1 ? '' : 'es'}
            </p>
          </div>
          <div className="mc-cap-stat">
            {tab === 'runs' && 'runs' in leader && <>{leader.runs} <span style={{ fontSize: '0.9rem', color: 'var(--muted)' }}>runs</span></>}
            {tab === 'wickets' && 'wickets' in leader && <>{leader.wickets} <span style={{ fontSize: '0.9rem', color: 'var(--muted)' }}>wkts</span></>}
            {tab === 'mvp' && 'mvpPoints' in leader && <>{leader.mvpPoints} <span style={{ fontSize: '0.9rem', color: 'var(--muted)' }}>pts</span></>}
          </div>
        </section>
      )}

      <section className="card table-scroll">
        {list.length === 0 ? (
          <p className="muted">No Official match statistics recorded yet.</p>
        ) : (
          <>
            <table className="data-table">
              <thead>
                {tab === 'runs' && (
                  <tr>
                    <th>#</th><th>Player</th><th className="num">M</th><th className="num">Runs</th><th className="num">Balls</th><th className="num">SR</th>
                  </tr>
                )}
                {tab === 'wickets' && (
                  <tr>
                    <th>#</th><th>Player</th><th className="num">M</th><th className="num">Wkts</th><th className="num">Ov</th><th className="num">Econ</th>
                  </tr>
                )}
                {tab === 'mvp' && (
                  <tr>
                    <th>#</th><th>Player</th><th className="num">M</th><th className="num">Runs</th><th className="num">Wkts</th><th className="num">Dots</th><th className="num">MVP</th>
                  </tr>
                )}
              </thead>
              <tbody>
                {visible.map((r) => (
                  <tr key={r.squadMemberId}>
                    <td>{r.rank}</td>
                    <td>
                      <button
                        type="button"
                        className="secondary"
                        style={{ minHeight: 36, padding: '0.15rem 0.4rem', border: 'none', textAlign: 'left' }}
                        onClick={() => setSelected({ name: r.playerName, team: r.teamName, lines: r.matchLines })}
                      >
                        <strong>{r.playerName}</strong> <span className="muted" style={{ fontSize: '0.8rem' }}>· {r.teamName}</span>
                      </button>
                    </td>
                    <td className="num">{r.matches}</td>
                    {tab === 'runs' && 'runs' in r && 'ballsFaced' in r && (
                      <>
                        <td className="num"><strong>{r.runs}</strong></td>
                        <td className="num">{r.ballsFaced}</td>
                        <td className="num">{r.strikeRate.toFixed(1)}</td>
                      </>
                    )}
                    {tab === 'wickets' && 'wickets' in r && 'legalBalls' in r && (
                      <>
                        <td className="num"><strong>{r.wickets}</strong></td>
                        <td className="num">{oversText(r.legalBalls)}</td>
                        <td className="num">{r.economy.toFixed(2)}</td>
                      </>
                    )}
                    {tab === 'mvp' && 'mvpPoints' in r && (
                      <>
                        <td className="num">{r.runs}</td>
                        <td className="num">{r.wickets}</td>
                        <td className="num">{r.dots}</td>
                        <td className="num"><strong>{r.mvpPoints}</strong></td>
                      </>
                    )}
                  </tr>
                ))}
              </tbody>
            </table>
            {list.length > 5 && (
              <div style={{ marginTop: '0.8rem' }}>
                <button type="button" className="secondary" onClick={() => setShowAll(!showAll)}>
                  {showAll ? 'Show top 5' : `Show all (${list.length})`}
                </button>
              </div>
            )}
          </>
        )}
      </section>

      {selected && (
        <section className="card">
          <div className="row spread">
            <h2 style={{ margin: 0 }}>{selected.name} ({selected.team})</h2>
            <button type="button" className="secondary" onClick={() => setSelected(null)}>Close</button>
          </div>
          <ul className="teamlist" style={{ marginTop: '0.5rem' }}>
            {selected.lines.map((l) => (
              <li key={l.matchId}>
                <div style={{ flex: 1 }}>
                  <strong>{l.matchLabel}</strong>
                  <p className="muted" style={{ margin: 0, fontSize: '0.85rem' }}>
                    Bat: {l.runs} ({l.ballsFaced}b{l.out && l.dismissalSummary ? `, ${l.dismissalSummary}` : ''}) · Bowl: {l.wickets}/{l.runsConceded} ({oversText(l.legalBallsBowled)} ov, {l.dots} dots)
                  </p>
                </div>
                <strong>{l.mvpPoints} MVP</strong>
              </li>
            ))}
          </ul>
        </section>
      )}
    </div>
  );
}
```

<!-- FILE: web/src/features/standings/PublicLeaderboardsPage.tsx -->
### `web/src/features/standings/PublicLeaderboardsPage.tsx`
```tsx
import { useQuery } from '@tanstack/react-query';
import { useParams } from 'react-router-dom';
import { api, type LeaderboardsView } from '../../api';
import { LeaderboardsPanel } from './LeaderboardsPanel';

/** S36: public viewer leaderboards (`/v/{code}/leaderboards`). */
export function PublicLeaderboardsPage() {
  const { code } = useParams();
  const q = useQuery({
    queryKey: ['public-leaderboards', code],
    queryFn: () => api<LeaderboardsView>(`/api/v1/viewer/${encodeURIComponent(code ?? '')}/leaderboards`),
  });

  if (!q.data) return <p className="muted">Loading leaderboards…</p>;
  return (
    <>
      <div className="mc-page-header">
        <div>
          <p className="mc-eyebrow">Match Center · Viewing (read-only)</p>
          <h1 className="mc-display" style={{ margin: 0 }}>Leaderboards</h1>
        </div>
      </div>
      <LeaderboardsPanel data={q.data} />
    </>
  );
}
```

<!-- FILE: web/src/features/standings/PublicStandingsPage.tsx -->
### `web/src/features/standings/PublicStandingsPage.tsx`
```tsx
import { useQuery } from '@tanstack/react-query';
import { useParams } from 'react-router-dom';
import { api, type QualificationOutlookView, type StandingsDetailView } from '../../api';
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

  if (!standings.data) return <p className="muted">Loading standings…</p>;

  return (
    <>
      <div className="mc-page-header">
        <div>
          <p className="mc-eyebrow">Match Center · Viewing (read-only)</p>
          <h1 className="mc-display" style={{ margin: 0 }}>Standings &amp; Outlook</h1>
        </div>
      </div>
      <StandingsAndOutlookPanel standings={standings.data} outlook={outlook.data} />
    </>
  );
}
```

<!-- FILE: web/src/features/standings/StandingsPage.tsx -->
### `web/src/features/standings/StandingsPage.tsx`
```tsx
import { useState } from 'react';
import { useQuery, useQueryClient } from '@tanstack/react-query';
import { useParams } from 'react-router-dom';
import {
  api,
  ApiError,
  type QualificationOutlookView,
  type StandingsDetailView,
  type StandingsTiedGroupView,
} from '../../api';
import { StandingsAndOutlookPanel } from './StandingsPanel';

/** S31: organizer standings, per-match NRR detail, recorded random draw, and qualification outlook. */
export function StandingsPage() {
  const { tid } = useParams();
  const qc = useQueryClient();
  const standings = useQuery({
    queryKey: ['standings-detail', tid],
    queryFn: () => api<StandingsDetailView>(`/api/v1/tournaments/${tid}/standings/detail`),
  });
  const outlook = useQuery({
    queryKey: ['outlook', tid],
    queryFn: () => api<QualificationOutlookView>(`/api/v1/tournaments/${tid}/outlook`),
  });

  if (!standings.data) return <p className="muted">Loading standings…</p>;

  const drawSection = standings.data.unresolvedTiedGroups.length > 0 && (
    <DrawRecorder
      tid={tid!}
      groups={standings.data.unresolvedTiedGroups}
      onRecorded={() => {
        qc.invalidateQueries({ queryKey: ['standings-detail', tid] });
        qc.invalidateQueries({ queryKey: ['outlook', tid] });
        qc.invalidateQueries({ queryKey: ['fixtures', tid] });
      }}
    />
  );

  return (
    <StandingsAndOutlookPanel
      standings={standings.data}
      outlook={outlook.data}
      drawSection={drawSection}
    />
  );
}

function DrawRecorder({
  tid,
  groups,
  onRecorded,
}: {
  tid: string;
  groups: StandingsTiedGroupView[];
  onRecorded: () => void;
}) {
  const group = groups[0];
  const [order, setOrder] = useState<string[]>(group.teamIds);
  const [reason, setReason] = useState('');
  const [error, setError] = useState<string | null>(null);
  const [saving, setSaving] = useState(false);

  const nameOf = (id: string) => {
    const i = group.teamIds.indexOf(id);
    return i >= 0 ? group.teamNames[i] : id;
  };

  function move(idx: number, dir: -1 | 1) {
    const next = [...order];
    const target = idx + dir;
    if (target < 0 || target >= next.length) return;
    [next[idx], next[target]] = [next[target], next[idx]];
    setOrder(next);
  }

  async function submit() {
    setError(null);
    setSaving(true);
    try {
      await api(`/api/v1/tournaments/${tid}/standings/draw`, {
        method: 'POST',
        body: { tiedGroupKey: group.tiedGroupKey, orderedTeamIds: order, reason },
      });
      onRecorded();
    } catch (e) {
      setError(e instanceof ApiError ? e.message : 'Could not record draw.');
    } finally {
      setSaving(false);
    }
  }

  return (
    <section className="card">
      <h2 style={{ marginTop: 0 }}>Record random draw</h2>
      <p className="muted" style={{ marginTop: 0 }}>
        Order the tied teams below as drawn, enter a reason, and save.
      </p>
      {error && <div className="alert error" role="alert">{error}</div>}
      <ul className="teamlist">
        {order.map((id, idx) => (
          <li key={id} className="spread">
            <span><strong>{idx + 1}. {nameOf(id)}</strong></span>
            <div className="row">
              <button type="button" className="secondary" disabled={idx === 0} onClick={() => move(idx, -1)}>Up</button>
              <button type="button" className="secondary" disabled={idx === order.length - 1} onClick={() => move(idx, 1)}>Down</button>
            </div>
          </li>
        ))}
      </ul>
      <div className="field" style={{ marginTop: '0.8rem' }}>
        <label htmlFor="draw-reason">Reason / draw note</label>
        <input id="draw-reason" value={reason} onChange={(e) => setReason(e.target.value)} placeholder="Coin toss by organizer" />
      </div>
      <button type="button" disabled={saving || !reason.trim()} onClick={submit}>
        {saving ? 'Saving…' : 'Save draw result'}
      </button>
    </section>
  );
}
```

<!-- FILE: web/src/features/standings/StandingsPanel.tsx -->
### `web/src/features/standings/StandingsPanel.tsx`
```tsx
import { Fragment, useState } from 'react';
import type {
  QualificationOutlookView,
  StandingsDetailView,
  StandingsDetailedRowView,
  TeamOutlookView,
} from '../../api';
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
}: {
  standings: StandingsDetailView;
  outlook?: QualificationOutlookView;
  drawSection?: React.ReactNode;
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

      <section className="card table-scroll">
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
          <table className="data-table">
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
                          style={{ minHeight: 36, padding: '0.2rem 0.5rem', border: 'none', textAlign: 'left' }}
                          onClick={() => setExpandedTeam(open ? null : r.teamId)}
                          aria-expanded={open}
                        >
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
                                <li key={d.matchId} style={{ padding: '0.35rem 0', fontSize: '0.84rem' }}>
                                  <span style={{ flex: 1 }}>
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
```
