import { useQuery } from '@tanstack/react-query';
import { Link, useParams } from 'react-router-dom';
import { api, type PublicFixturesView, type PublicMatchView } from '../../api';
import { PlayoffBracket } from './PlayoffBracket';
import { STAGE_LABEL, STATUS_LABEL } from './shared';
import '../scoring/match-center.css';

/** S26: public fixtures / bracket, `/v/{code}/fixtures`. Read-only version of S24's data; placeholders
 * shown as "1st place v 4th place" / "Winner SF1" until filled. LLD §B.6. */
export function PublicFixturesPage() {
  const { code } = useParams();
  const q = useQuery({
    queryKey: ['public-fixtures', code],
    queryFn: () => api<PublicFixturesView>(`/api/v1/viewer/${encodeURIComponent(code ?? '')}/fixtures`),
  });

  if (!q.data) return <p className="muted">Loading fixtures…</p>;

  const order = ['LEAGUE', 'KNOCKOUT', 'PLAYOFF'];
  const byStage = new Map<string, PublicMatchView[]>();
  for (const m of q.data.matches) {
    if (!byStage.has(m.stage)) byStage.set(m.stage, []);
    byStage.get(m.stage)!.push(m);
  }
  const stages = [...byStage.entries()].sort((a, b) => order.indexOf(a[0]) - order.indexOf(b[0]));

  const initials = (name: string) => name.split(/\s+/).filter(Boolean).map((w) => w[0]).join('').slice(0, 3).toUpperCase() || 'TB';

  return (
    <div className="viewer-screen public-fixtures-screen">
      <div className="mc-page-header">
        <div>
          <p className="mc-eyebrow">Match Center · Viewing (read-only)</p>
          <h1 className="mc-display" style={{ margin: 0 }}>Fixtures</h1>
        </div>
      </div>
      {stages.length === 0 && (
        <div className="card">
          <p className="muted" style={{ margin: 0 }}>Fixtures haven't been generated yet.</p>
        </div>
      )}
      {stages.map(([stage, rows]) => (
        <section key={stage} className="card">
          <div className="row spread" style={{ marginBottom: '0.75rem' }}>
            <h2 className="mc-display" style={{ margin: 0 }}>{STAGE_LABEL[stage] ?? stage}</h2>
            <span className="mc-meta-chip mc-mono">{rows.length} match{rows.length === 1 ? '' : 'es'}</span>
          </div>
          {stage === 'PLAYOFF' ? (
            <PlayoffBracket matches={rows} mode="viewer" code={code} />
          ) : (
            <ul className="mc-fixture-list">
            {rows.map((m, i) => {
              const home = m.homeTeam?.name ?? m.homePlaceholder ?? 'TBD';
              const away = m.awayTeam?.name ?? m.awayPlaceholder ?? 'TBD';
              const statusTone = m.status === 'OFFICIAL' || m.status === 'LIVE' ? 'ok'
                : m.status === 'WALKOVER' || m.status === 'ABANDONED_BOTH_ABSENT' ? 'bad' : 'warn';
              return (
                <li key={i} className="mc-fixture-item">
                  <div className="mc-fixture-head">
                    <div className="mc-matchup">
                      <span className="badge sm" aria-hidden>{initials(home)}</span>
                      {m.bye ? (
                        <strong>{home} (bye)</strong>
                      ) : (
                        <>
                          <strong>{home}</strong>
                          <span className="mc-vs-pill">v</span>
                          <span className="badge sm" aria-hidden>{initials(away)}</span>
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
                    {m.date && <span className="mc-meta-chip mc-mono">{m.date}{m.time ? ` · ${m.time}` : ''}</span>}
                    {!m.date && m.time && <span className="mc-meta-chip mc-mono">{m.time}</span>}
                    {m.court && <span className="mc-meta-chip">{m.court}</span>}
                    {m.lineupSet && <span className="status-pill ok">Lineups set</span>}
                    {m.winnerTeam && <span className="status-pill ok">Winner: {m.winnerTeam.name}</span>}
                  </div>

                  {!m.bye && m.id && (
                    <div className="row">
                      <Link className="button secondary sm"
                            to={`/v/${encodeURIComponent(code ?? '')}/matches/${m.id}`}>
                        Scorecard
                      </Link>
                      <Link className="button secondary sm"
                            to={`/v/${encodeURIComponent(code ?? '')}/big-screen?matchId=${m.id}`}>
                        Big screen
                      </Link>
                    </div>
                  )}
                </li>
              );
            })}
          </ul>
          )}
        </section>
      ))}
    </div>
  );
}
