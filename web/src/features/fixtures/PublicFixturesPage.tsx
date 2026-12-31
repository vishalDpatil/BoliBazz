import { useEffect, useRef, useState } from 'react';
import { useQuery } from '@tanstack/react-query';
import { Link, useParams } from 'react-router-dom';
import { ApiError, api, type PublicFixturesView, type PublicMatchView } from '../../api';
import { ManOfTheMatchModal, markMomPopupDismissed } from '../scoring/ManOfTheMatchModal';
import { MATCH_STATUS_LABEL } from '../scoring/shared';
import { PlayoffBracket } from './PlayoffBracket';
import { STAGE_LABEL, STATUS_LABEL } from './shared';
import '../scoring/match-center.css';

const LIVE_STATUSES = new Set(['LIVE', 'SUPER_OVER', 'SUSPENDED', 'INNINGS2_SUSPENDED']);
const VIEWER_STATUS_LABEL: Record<string, string> = { ...STATUS_LABEL, ...MATCH_STATUS_LABEL };

/** S26: public fixtures / bracket, `/v/{code}/fixtures`. */
export function PublicFixturesPage() {
  const { code } = useParams();
  const enc = encodeURIComponent(code ?? '');
  const q = useQuery({
    queryKey: ['public-fixtures', code],
    queryFn: () => api<PublicFixturesView>(`/api/v1/viewer/${enc}/fixtures`),
    refetchInterval: 10_000,
  });
  const [momMatch, setMomMatch] = useState<PublicMatchView | null>(null);
  const seenStatusesRef = useRef<Map<string, string> | null>(null);

  useEffect(() => {
    const list = q.data?.matches;
    if (!list) return;
    if (seenStatusesRef.current === null) {
      seenStatusesRef.current = new Map(list.filter((m) => m.id).map((m) => [m.id!, m.status]));
      return;
    }
    const prev = seenStatusesRef.current;
    for (const m of list) {
      if (!m.id) continue;
      const prevStatus = prev.get(m.id);
      if (prevStatus && prevStatus !== 'OFFICIAL' && m.status === 'OFFICIAL' && m.manOfTheMatch) {
        setMomMatch(m);
        break;
      }
    }
    seenStatusesRef.current = new Map(list.filter((m) => m.id).map((m) => [m.id!, m.status]));
  }, [q.data]);

  if (q.isError) {
    return (
      <div className="viewer-screen public-fixtures-screen">
        <div className="alert error" role="alert">
          {q.error instanceof ApiError ? q.error.message : 'Could not load fixtures.'}
        </div>
      </div>
    );
  }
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
          <p className="mc-eyebrow">Match Center</p>
          <h1 className="mc-display" style={{ margin: 0 }}>Fixtures &amp; Bracket</h1>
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
          {stage === 'PLAYOFF' || stage === 'KNOCKOUT' ? (
            <PlayoffBracket matches={rows} mode="viewer" code={code} />
          ) : (
            <ul className="mc-fixture-list">
            {rows.map((m, i) => {
              const home = m.homeTeam?.name ?? m.homePlaceholder ?? 'TBD';
              const away = m.awayTeam?.name ?? m.awayPlaceholder ?? 'TBD';
              const isMatchLive = LIVE_STATUSES.has(m.status);
              const statusTone = isMatchLive ? 'live'
                : m.status === 'OFFICIAL' ? 'ok'
                : m.status === 'WALKOVER' || m.status === 'ABANDONED_BOTH_ABSENT' ? 'bad' : 'warn';
              return (
                <li key={m.id ?? i} className="mc-fixture-item">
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
                      {isMatchLive && <span className="live-dot" aria-hidden />}
                      {VIEWER_STATUS_LABEL[m.status] ?? m.status}
                    </span>
                  </div>

                  <div className="mc-meta-row">
                    {m.slotLabel && <span className="mc-meta-chip">{m.slotLabel}</span>}
                    {m.date && <span className="mc-meta-chip mc-mono">{m.date}{m.time ? ` · ${m.time}` : ''}</span>}
                    {!m.date && m.time && <span className="mc-meta-chip mc-mono">{m.time}</span>}
                    {m.court && <span className="mc-meta-chip">{m.court}</span>}
                    {m.winnerTeam && <span className="status-pill ok">Winner: {m.winnerTeam.name}</span>}
                    {m.status === 'OFFICIAL' && m.manOfTheMatch && (
                      <button
                        type="button"
                        className="mc-meta-chip"
                        style={{ display: 'inline-flex', alignItems: 'center', gap: '0.35rem', cursor: 'pointer', borderColor: 'var(--gold, #fbbf24)' }}
                        title={`${m.manOfTheMatch.runs}r, ${m.manOfTheMatch.wickets}w, ${m.manOfTheMatch.dots}d (${m.manOfTheMatch.mvpPoints} pts)`}
                        onClick={() => setMomMatch(m)}
                      >
                        {m.manOfTheMatch.photoUrl && (
                          <img src={m.manOfTheMatch.photoUrl} alt="" width={18} height={18} style={{ width: 18, height: 18, borderRadius: '50%', objectFit: 'cover' }} />
                        )}
                        MoM: <strong>{m.manOfTheMatch.playerName}</strong>
                      </button>
                    )}
                  </div>

                  {!m.bye && m.id && (
                    <div className="row">
                      <Link className={isMatchLive ? 'button sm' : 'button secondary sm'}
                            to={`/v/${enc}/matches/${m.id}`}>
                        {isMatchLive ? 'Watch live →' : 'Scorecard'}
                      </Link>
                      <Link className="button secondary sm"
                            to={`/v/${enc}/big-screen?matchId=${m.id}`}>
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
      {momMatch && momMatch.manOfTheMatch && (
        <ManOfTheMatchModal
          mom={momMatch.manOfTheMatch}
          matchTitle={`${momMatch.homeTeam?.name ?? momMatch.homePlaceholder ?? 'TBD'} v ${momMatch.awayTeam?.name ?? momMatch.awayPlaceholder ?? 'TBD'}`}
          winnerName={momMatch.winnerTeam?.name ?? null}
          posterUrl={code && momMatch.id ? `/api/v1/viewer/${enc}/exports/cards/matches/${momMatch.id}/mom.png` : null}
          onClose={() => {
            if (momMatch.id) markMomPopupDismissed(momMatch.id);
            setMomMatch(null);
          }}
        />
      )}
    </div>
  );
}
