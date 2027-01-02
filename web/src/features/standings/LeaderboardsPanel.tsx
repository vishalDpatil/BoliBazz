import { useState } from 'react';
import type { LeaderboardsView, PlayerMatchLine } from '../../api';
import '../scoring/match-center.css';

type BoardTab = 'runs' | 'wickets' | 'mvp' | 'fielding';

function oversText(balls: number): string {
  return `${Math.floor(balls / 6)}.${balls % 6}`;
}

function initials(name: string): string {
  return name.split(/\s+/).filter(Boolean).map((w) => w[0]).join('').slice(0, 2).toUpperCase();
}

function PlayerAvatar({ name, photoUrl, size = 'sm', tone }: {
  name: string;
  photoUrl?: string | null;
  size?: 'sm' | 'lg';
  tone?: 'orange' | 'purple' | 'gold';
}) {
  const cls = `mc-lb-avatar${size === 'lg' ? ' lg' : ''}${tone ? ` ${tone}` : ''}`;
  if (photoUrl) {
    return (
      <img
        src={photoUrl}
        alt={name}
        width={size === 'lg' ? 56 : 32}
        height={size === 'lg' ? 56 : 32}
        className={cls}
      />
    );
  }
  return (
    <span aria-hidden className={`${cls} placeholder`}>
      {initials(name)}
    </span>
  );
}

export function LeaderboardsPanel({ data }: { data: LeaderboardsView }) {
  const [tab, setTab] = useState<BoardTab>('runs');
  const [showAll, setShowAll] = useState(false);
  const [selected, setSelected] = useState<{ name: string; team: string; photoUrl?: string | null; lines: PlayerMatchLine[] } | null>(null);

  const list = tab === 'runs' ? data.mostRuns : tab === 'wickets' ? data.mostWickets : data.mvp;
  const visible = showAll ? list : list.slice(0, 5);
  const leader = list[0];

  const capTone = tab === 'runs' ? 'orange' : tab === 'wickets' ? 'purple' : 'gold';
  const capLabel = tab === 'runs' ? 'Orange Cap Leader' : tab === 'wickets' ? 'Purple Cap Leader' : 'Tournament MVP Leader';

  return (
    <div>
      <div className="tabs" role="group" aria-label="Leaderboard category">
        <button type="button" aria-pressed={tab === 'runs'} className={tab === 'runs' ? 'active' : ''} onClick={() => { setTab('runs'); setShowAll(false); }}>
          Most runs
        </button>
        <button type="button" aria-pressed={tab === 'wickets'} className={tab === 'wickets' ? 'active' : ''} onClick={() => { setTab('wickets'); setShowAll(false); }}>
          Most wickets
        </button>
        <button type="button" aria-pressed={tab === 'mvp'} className={tab === 'mvp' ? 'active' : ''} onClick={() => { setTab('mvp'); setShowAll(false); }}>
          MVP
        </button>
        <button type="button" aria-pressed={tab === 'fielding'} className={tab === 'fielding' ? 'active' : ''}
          onClick={() => { setTab('fielding'); setSelected(null); }}>
          Fielding
        </button>
      </div>

      {tab === 'fielding' ? (
        <section className="card">
          <h2>Fielding leaders</h2>
          {!data.fielding?.length ? <p className="muted">No fielding dismissals credited in official matches yet.</p> : (
            <div className="table-scroll">
              <table className="data-table leaderboard-table">
                <caption>Ranked by dismissals. Catches include caught and bowled.</caption>
                <thead><tr><th>Player</th><th>Catches</th><th>C &amp; B</th><th>Stumpings</th><th>Total</th></tr></thead>
                <tbody>{data.fielding.map((row, index) => (
                  <tr key={index}>
                    <th scope="row">
                      <span className="mc-lb-player-cell">
                        <PlayerAvatar name={row.playerName} photoUrl={row.photoUrl} />
                        <span>{row.playerName} <span className="muted">· {row.teamName}</span></span>
                      </span>
                    </th>
                    <td>{row.catches}</td><td>{row.caughtAndBowled}</td><td>{row.stumpings}</td>
                    <td><strong>{row.dismissals}</strong></td>
                  </tr>
                ))}</tbody>
              </table>
            </div>
          )}
        </section>
      ) : <>
      {leader && (
        <section className={`mc-cap-card ${capTone}`}>
          <div className="mc-lb-leader-info">
            <PlayerAvatar name={leader.playerName} photoUrl={leader.photoUrl} size="lg" tone={capTone} />
            <div>
              <p className="mc-eyebrow" style={{ margin: 0 }}>{capLabel}</p>
              <h2 className="mc-display" style={{ margin: '0.15rem 0 0.1rem', fontSize: '1.5rem' }}>{leader.playerName}</h2>
              <p className="muted" style={{ margin: 0, fontSize: '0.85rem' }}>
                {leader.teamName} · {leader.matches} match{leader.matches === 1 ? '' : 'es'}
              </p>
            </div>
          </div>
          <div className="mc-cap-stat">
            {tab === 'runs' && 'runs' in leader && <>{leader.runs} <span style={{ fontSize: '0.9rem', color: 'var(--muted)' }}>runs</span></>}
            {tab === 'wickets' && 'wickets' in leader && <>{leader.wickets} <span style={{ fontSize: '0.9rem', color: 'var(--muted)' }}>wkts</span></>}
            {tab === 'mvp' && 'mvpPoints' in leader && <>{leader.mvpPoints} <span style={{ fontSize: '0.9rem', color: 'var(--muted)' }}>pts</span></>}
          </div>
        </section>
      )}

      <section className="card">
        {list.length === 0 ? (
          <p className="muted">No Official match statistics recorded yet.</p>
        ) : (
          <>
            <p className="muted table-scroll-hint">Swipe table for full stats →</p>
            <div className="table-scroll">
              <table className="data-table leaderboard-table">
              <thead>
                {tab === 'runs' && (
                  <tr>
                    <th>#</th><th>Player</th><th className="num">M</th><th className="num">Runs</th><th className="num">Balls</th>
                    <th className="num">1D</th><th className="num">2D</th><th className="num" title="4 Boundary">4B</th><th className="num" title="4 Running">4R</th>
                    <th className="num">SR</th>
                  </tr>
                )}
                {tab === 'wickets' && (
                  <tr>
                    <th>#</th><th>Player</th><th className="num">M</th><th className="num">Wkts</th><th className="num">Ov</th>
                    <th className="num" title="Dot balls">DOT</th><th className="num">Econ</th>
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
                        className="secondary mc-lb-player-btn"
                        onClick={() => setSelected({ name: r.playerName, team: r.teamName, photoUrl: r.photoUrl, lines: r.matchLines })}
                      >
                        <PlayerAvatar name={r.playerName} photoUrl={r.photoUrl} />
                        <span>
                          <strong>{r.playerName}</strong> <span className="muted" style={{ fontSize: '0.8rem' }}>· {r.teamName}</span>
                        </span>
                      </button>
                    </td>
                    <td className="num">{r.matches}</td>
                    {tab === 'runs' && 'runs' in r && 'ballsFaced' in r && (
                      <>
                        <td className="num"><strong>{r.runs}</strong></td>
                        <td className="num">{r.ballsFaced}</td>
                        <td className="num">{r.ones ?? 0}</td>
                        <td className="num">{r.twos ?? 0}</td>
                        <td className="num">{'fours' in r ? (r.fours ?? 0) : 0}</td>
                        <td className="num">{'runningFours' in r ? (r.runningFours ?? 0) : 0}</td>
                        <td className="num">{r.strikeRate.toFixed(1)}</td>
                      </>
                    )}
                    {tab === 'wickets' && 'wickets' in r && 'legalBalls' in r && (
                      <>
                        <td className="num"><strong>{r.wickets}</strong></td>
                        <td className="num">{oversText(r.legalBalls)}</td>
                        <td className="num">{r.dots ?? 0}</td>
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
            </div>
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

      </>}

      {selected && (
        <section className="card">
          <div className="row spread">
            <div className="mc-lb-player-cell">
              <PlayerAvatar name={selected.name} photoUrl={selected.photoUrl} />
              <h2 style={{ margin: 0 }}>{selected.name} ({selected.team})</h2>
            </div>
            <button type="button" className="secondary" onClick={() => setSelected(null)}>Close</button>
          </div>
          <ul className="teamlist" style={{ marginTop: '0.5rem' }}>
            {selected.lines.map((l) => (
              <li key={l.matchId}>
                <div style={{ flex: 1 }}>
                  <strong>{l.matchLabel}</strong>
                  <p className="muted" style={{ margin: 0, fontSize: '0.85rem' }}>
                    Bat: {l.runs} ({l.ballsFaced}b{l.out && l.dismissalSummary ? `, ${l.dismissalSummary}` : ''}) · 1D:{l.ones} 2D:{l.twos} 4B:{l.fours} 4R:{l.runningFours} · Bowl: {l.wickets}/{l.runsConceded} ({oversText(l.legalBallsBowled)} ov, {l.dots} dots)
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
