import { useCallback, useEffect, useState } from 'react';
import { useQuery, useQueryClient } from '@tanstack/react-query';
import { Link, useParams } from 'react-router-dom';
import { ApiError, api, newKey, type CorrectionRequestView, type DeliveryView, type MatchScoringView, type MatchView } from '../../api';
import { useAction } from '../../shared/useAction';
import { BallHistoryList } from './BallHistoryList';
import {
  enqueueOfflineBall,
  flushOfflineQueue,
  isNetworkFailure,
  readOfflineQueue,
  writeOfflineQueue,
  type QueuedBall,
} from './offlineBallQueue';
import { CONTROLS, CONTROL_LABEL, DISMISSAL_LABEL, MATCH_STATUS_LABEL, inningsLabel, nextOverNumber, oversDisplay } from './shared';
import { SuperOverDialog } from './SuperOverDialog';
import { TossForm } from './TossForm';
import { useTournamentStream } from '../viewer/useTournamentStream';
import './match-center.css';

/**
 * S27: scorer live-scoring screen (also used by the organizer acting as scorer, BR-ACC-03b — same component,
 * only the base path differs). Toss, the 7-control pad, free-hit banner, C-69 repeat-bowler confirmation,
 * suspend/resume, pending-correction banner blocking new balls (BR-COR-02), submit scorecard. LLD §B.6.
 */
export function LiveScoringPage({ scope }: { scope: 'organizer' | 'scorer' }) {
  const { tid, matchId } = useParams();
  const qc = useQueryClient();
  const base = scope === 'organizer'
    ? `/api/v1/tournaments/${tid}/matches/${matchId}/scoring`
    : `/api/v1/scorer/matches/${matchId}/scoring`;

  const scoring = useQuery({ queryKey: ['scoring', base], queryFn: () => api<MatchScoringView>(base) });
  const deliveries = useQuery({ queryKey: ['deliveries', base], queryFn: () => api<DeliveryView[]>(`${base}/deliveries`) });
  const roster = useQuery({
    queryKey: ['roster', base],
    queryFn: () => api<{ squadMemberId: string; name: string; teamId: string }[]>(`${base}/roster`),
  });
  const fixturesList = useQuery({
    queryKey: [scope === 'organizer' ? 'fixtures' : 'scorer-fixtures', scope === 'organizer' ? tid : 'scorer'],
    queryFn: () => api<MatchView[]>(scope === 'organizer' ? `/api/v1/tournaments/${tid}/fixtures` : '/api/v1/scorer/fixtures'),
  });
  const currentFixture = fixturesList.data?.find((f) => f.id === matchId);
  const tossTeams = [currentFixture?.homeTeam, currentFixture?.awayTeam]
    .filter((t): t is NonNullable<typeof t> => Boolean(t?.teamId && t?.name))
    .map((t) => ({ teamId: t.teamId, name: t.name }));
  const rosterList = roster.data ?? [];
  const rosterNames = new Map(rosterList.map((r) => [r.squadMemberId, r.name]));
  const playerName = (id: string | null | undefined) => (id ? (rosterNames.get(id) ?? id) : '—');
  const battingTeamId = scoring.data?.battingTeamId ?? null;
  const battingRoster = battingTeamId ? rosterList.filter((r) => r.teamId === battingTeamId) : rosterList;
  const bowlingRoster = battingTeamId ? rosterList.filter((r) => r.teamId !== battingTeamId) : rosterList;
  // Scorer route sits outside any layout, so it opens its own live stream; organizer gets it from TournamentLayout.
  const scorerMe = useQuery({
    queryKey: ['scorer-me'],
    queryFn: () => api<{ viewerCode?: string | null; tournamentId?: string }>('/api/v1/scorer/me'),
    enabled: scope === 'scorer',
  });
  useTournamentStream(scorerMe.data?.viewerCode ?? undefined, scorerMe.data?.tournamentId);

  const { busy, error, setError, run } = useAction();
  const [pendingControl, setPendingControl] = useState<string | null>(null);
  const [runs, setRuns] = useState('0');
  const [newOvers, setNewOvers] = useState('');
  const [dismissalType, setDismissalType] = useState('RUN_OUT');
  const [dismissedWho, setDismissedWho] = useState<'striker' | 'nonStriker'>('striker');
  const [ballStriker, setBallStriker] = useState('');
  const [ballNonStriker, setBallNonStriker] = useState('');
  const [ballBowler, setBallBowler] = useState('');
  const [showSuperOver, setShowSuperOver] = useState(false);
  const [superOverWinner, setSuperOverWinner] = useState('');
  const [superOverTied, setSuperOverTied] = useState(false);
  const [isOnline, setIsOnline] = useState(() => (typeof navigator === 'undefined' ? true : navigator.onLine));
  const [queuedBalls, setQueuedBalls] = useState<QueuedBall[]>(() => readOfflineQueue(base));
  const [syncBusy, setSyncBusy] = useState(false);
  const [syncNotice, setSyncNotice] = useState<string | null>(null);

  const setView = useCallback((v: MatchScoringView) => qc.setQueryData(['scoring', base], v), [qc, base]);
  const refreshDeliveries = useCallback(() => qc.invalidateQueries({ queryKey: ['deliveries', base] }), [qc, base]);

  const syncQueuedBalls = useCallback(async () => {
    if (syncBusy || readOfflineQueue(base).length === 0) return;
    setSyncBusy(true);
    setSyncNotice(null);
    const result = await flushOfflineQueue(base, scoring.data?.version, (item, version) =>
      api<MatchScoringView>(`${base}/balls`, {
        method: 'POST',
        body: item.body,
        headers: {
          ...(version != null ? { 'If-Match': String(version) } : {}),
          'Idempotency-Key': item.idempotencyKey,
        },
      }));
    setQueuedBalls(result.remaining);
    if (result.latestView) {
      setView(result.latestView);
      refreshDeliveries();
    }
    if (result.error) {
      setSyncNotice(result.error);
    } else if (result.flushedCount > 0) {
      setSyncNotice(`Synced ${result.flushedCount} offline ball${result.flushedCount === 1 ? '' : 's'}.`);
    }
    setSyncBusy(false);
  }, [base, refreshDeliveries, scoring.data?.version, setView, syncBusy]);

  useEffect(() => {
    setQueuedBalls(readOfflineQueue(base));
  }, [base]);

  useEffect(() => {
    const onOnline = () => {
      setIsOnline(true);
      void syncQueuedBalls();
    };
    const onOffline = () => setIsOnline(false);
    window.addEventListener('online', onOnline);
    window.addEventListener('offline', onOffline);
    return () => {
      window.removeEventListener('online', onOnline);
      window.removeEventListener('offline', onOffline);
    };
  }, [syncQueuedBalls]);

  function post<T>(path: string, body?: unknown, extraHeaders?: Record<string, string>) {
    const version = scoring.data?.version;
    const headers = version != null ? { 'If-Match': String(version), ...extraHeaders } : extraHeaders;
    return run(() => api<T>(`${base}${path}`, { method: 'POST', body, headers }));
  }

  async function submitToss(wonByTeamId: string, decision: string) {
    const v = await post<MatchScoringView>('/toss', { wonByTeamId, decision });
    if (v) setView(v);
  }

  async function reduceOvers() {
    const v = await post<MatchScoringView>('/overs', { overs: Number(newOvers) });
    if (v) setView(v);
  }

  async function confirmRepeatBowler(confirmed: boolean) {
    const currentDeliveries = (deliveries.data ?? []).filter((d) => d.innings === match?.currentInnings);
    const overNumber = nextOverNumber(currentDeliveries);
    const v = await post<MatchScoringView>('/repeat-bowler-confirmation', { overNumber, confirmed });
    if (v) setView(v);
  }

  async function endInnings() {
    const v = await post<MatchScoringView>('/end-innings', {});
    if (v) { setView(v); setPendingControl(null); refreshDeliveries(); }
  }

  async function closeInnings1() {
    const v = await post<MatchScoringView>('/close-innings-1', {});
    if (v) { setView(v); setPendingControl(null); refreshDeliveries(); }
  }

  async function suspend() {
    const v = await post<MatchScoringView>('/suspend', { reason: null });
    if (v) setView(v);
  }

  async function resume() {
    const v = await post<MatchScoringView>('/resume', {});
    if (v) setView(v);
  }

  async function submitScorecard() {
    const v = await post<MatchScoringView>('/submit', {});
    if (v) setView(v);
  }

  function openBallForm(control: string) {
    setPendingControl(control);
    setRuns(control === 'RUNS' ? '1' : '0');
    setDismissalType(control === 'BOX_OUT' ? 'BOX_OUT' : 'RUN_OUT');
    setDismissedWho('striker');
    setBallStriker((prev) => match?.striker ?? (battingRoster.some((p) => p.squadMemberId === prev) ? prev : ''));
    setBallNonStriker((prev) => match?.nonStriker ?? (battingRoster.some((p) => p.squadMemberId === prev) ? prev : ''));
    setBallBowler((prev) => match?.bowler ?? (bowlingRoster.some((p) => p.squadMemberId === prev) ? prev : ''));
  }

  function swapStrike() {
    setBallStriker(ballNonStriker);
    setBallNonStriker(ballStriker);
  }

  const isWicket = pendingControl === 'WICKET' || pendingControl === 'BOX_OUT';

  async function confirmBall() {
    if (!pendingControl || !match) return;
    const ballNumber = (deliveries.data ?? []).filter((d) => d.innings === match.currentInnings).length + queuedBalls.length + 1;
    const dismissedSquadMemberId = isWicket
      ? (dismissedWho === 'striker' ? (ballStriker || match.striker) : (ballNonStriker || match.nonStriker))
      : undefined;
    const body: Record<string, unknown> = {
      ballNumber, control: pendingControl, runs: Number(runs) || 0,
      strikerSquadMemberId: ballStriker || null, nonStrikerSquadMemberId: ballNonStriker || null,
      bowlerSquadMemberId: ballBowler || null,
    };
    if (isWicket) {
      body.dismissal = dismissalType;
      body.dismissedSquadMemberId = dismissedSquadMemberId;
    }
    const idempotencyKey = newKey();
    if (!isOnline) {
      const next = enqueueOfflineBall(base, { idempotencyKey, body, queuedAt: new Date().toISOString() });
      setQueuedBalls(next);
      setPendingControl(null);
      setSyncNotice(`Offline: queued ball #${ballNumber} (${next.length} pending).`);
      return;
    }
    setError(null);
    try {
      const v = await api<MatchScoringView>(`${base}/balls`, {
        method: 'POST',
        body,
        headers: {
          ...(scoring.data?.version != null ? { 'If-Match': String(scoring.data.version) } : {}),
          'Idempotency-Key': idempotencyKey,
        },
      });
      setView(v);
      setPendingControl(null);
      setSyncNotice(null);
      refreshDeliveries();
    } catch (err) {
      if (isNetworkFailure(err)) {
        const next = enqueueOfflineBall(base, { idempotencyKey, body, queuedAt: new Date().toISOString() });
        setQueuedBalls(next);
        setPendingControl(null);
        setIsOnline(false);
        setSyncNotice(`Connection dropped: queued ball #${ballNumber} (${next.length} pending).`);
      } else {
        setError(err instanceof ApiError ? err.message : 'Something went wrong. Please try again.');
      }
    }
  }

  /** BR-SO-03: records a Super Over round's outcome - tied again opens the next round, else routes to confirm. */
  async function recordSuperOverOutcome() {
    const roundNumber = Number((match?.currentInnings ?? 'SO1').match(/\d+/)?.[0] ?? '1');
    const v = await post<MatchScoringView>('/super-over/outcome', {
      roundNumber, tiedAgain: superOverTied, winnerTeamId: superOverTied ? null : superOverWinner || null,
    });
    if (v) { setView(v); setSuperOverWinner(''); setSuperOverTied(false); refreshDeliveries(); }
  }

  async function proposeCorrection(delivery: DeliveryView, correctedRuns: number, reason: string) {
    const r = await post<CorrectionRequestView>('/corrections', {
      deliveryId: delivery.id,
      proposedChange: { control: delivery.control, runs: correctedRuns },
      reason,
    }, { 'Idempotency-Key': newKey() });
    if (r) {
      qc.invalidateQueries({ queryKey: ['scoring', base] });
      return true;
    }
    return false;
  }

  if (!scoring.data) return <p className="muted">Loading match…</p>;
  const match = scoring.data;
  const blocked = Boolean(match.pendingCorrection);
  const isLive = match.status === 'LIVE' || match.status === 'SUPER_OVER';
  const statusTone = isLive || match.status === 'OFFICIAL' ? 'ok' : 'warn';
  const crr = match.score && match.score.legalBalls > 0
    ? ((match.score.runs * 6) / match.score.legalBalls).toFixed(2)
    : null;

  function keyTone(c: string): string {
    if (c === 'ONE' || c === 'TWO' || c === 'RUNS') return 'run';
    if (c === 'NO_BALL' || c === 'WIDE') return 'extra';
    if (c === 'WICKET' || c === 'BOX_OUT') return 'wicket';
    return '';
  }

  return (
    <div>
      {error && <div className="alert error" role="alert">{error}</div>}
      {(!isOnline || queuedBalls.length > 0 || syncNotice) && (
        <div className={`alert ${!isOnline || queuedBalls.length > 0 ? 'warn' : 'ok'}`} role="status">
          <div>
            {!isOnline && <strong>Offline mode — </strong>}
            {queuedBalls.length > 0
              ? `${queuedBalls.length} ball${queuedBalls.length === 1 ? '' : 's'} queued offline.`
              : syncNotice}
            {queuedBalls.length > 0 && syncNotice && ` ${syncNotice}`}
          </div>
          {queuedBalls.length > 0 && (
            <div className="row" style={{ marginTop: '0.5rem' }}>
              <button type="button" className="sm" onClick={() => void syncQueuedBalls()} disabled={syncBusy || !isOnline}>
                {syncBusy ? 'Syncing…' : 'Sync now'}
              </button>
              <button
                type="button"
                className="secondary sm"
                onClick={() => {
                  writeOfflineQueue(base, []);
                  setQueuedBalls([]);
                  setSyncNotice(null);
                }}
                disabled={syncBusy}
              >
                Discard queue
              </button>
            </div>
          )}
        </div>
      )}

      <section className="mc-scorebug" aria-label="Live scorebug">
        <div className="mc-scorebug-top">
          <div className="row">
            <span className={`status-pill ${statusTone}`}>
              {isLive && <span className="live-dot" aria-hidden />}
              {MATCH_STATUS_LABEL[match.status] ?? match.status}
            </span>
            {inningsLabel(match.currentInnings) && (
              <span className="mc-meta-chip">{inningsLabel(match.currentInnings)}</span>
            )}
          </div>
          <div className="mc-score-rates">
            {crr && <span className="mc-rate-chip">CRR <strong>{crr}</strong></span>}
            {match.target != null && (
              <span className="mc-rate-chip target">Target <strong>{match.target}</strong></span>
            )}
          </div>
        </div>

        <div className="mc-scorebug-main">
          <div>
            <h2 className="mc-score-hero" style={{ margin: 0 }}>
              {match.score ? `${match.score.runs}/${match.score.wickets}` : '0/0'}
              {match.score && (
                <span className="mc-score-overs">({oversDisplay(match.score.legalBalls)} ov)</span>
              )}
            </h2>
          </div>
        </div>

        {(match.striker || match.nonStriker || match.bowler) && (
          <div className="mc-crease-strip">
            <div className="mc-crease-item">
              <span className="mc-crease-label">Striker *</span>
              <span className="mc-crease-val">{playerName(match.striker)}</span>
            </div>
            <div className="mc-crease-item">
              <span className="mc-crease-label">Non-striker</span>
              <span className="mc-crease-val">{playerName(match.nonStriker)}</span>
            </div>
            <div className="mc-crease-item">
              <span className="mc-crease-label">Bowler</span>
              <span className="mc-crease-val">{playerName(match.bowler)}</span>
            </div>
          </div>
        )}
      </section>

      {blocked && (
        <div className="alert warn" role="alert">
          Correction under review — new balls are blocked until the organizer decides.
          {scope === 'organizer' && <div className="row" style={{ marginTop: '0.5rem' }}><Link className="button secondary sm" to="../corrections">Review correction</Link></div>}
        </div>
      )}

      {match.status === 'LINEUPS_SET' && (
        <>
          {scope === 'organizer' && (
            <div className="card">
              <h3 style={{ marginTop: 0 }}>Overs per side: {match.oversLimit}</h3>
              <p className="muted" style={{ fontSize: '0.82rem' }}>You can reduce the overs for both sides before the toss.</p>
              <div className="row">
                <input type="number" min={1} max={match.oversLimit} aria-label="Reduced overs per side" value={newOvers}
                  onChange={(e) => setNewOvers(e.target.value)} style={{ width: '5rem' }} />
                <button className="secondary" onClick={reduceOvers} disabled={busy || !newOvers}>Reduce overs</button>
              </div>
            </div>
          )}
          <TossForm onSubmit={submitToss} battingTeamId={match.battingTeamId} teams={tossTeams} busy={busy} />
        </>
      )}

      {match.freeHitPending && <p className="alert warn">Free hit — the next legal ball cannot be out except run out.</p>}

      {match.repeatBowlerConfirmationNeeded && (
        <div className="alert warn" role="alert">
          This over needs the batting side's confirmation of a repeat bowler before the first ball can be recorded.
          <div className="row" style={{ marginTop: '0.5rem' }}>
            <button onClick={() => confirmRepeatBowler(true)} disabled={busy}>Confirmed</button>
            <button className="secondary" onClick={() => confirmRepeatBowler(false)} disabled={busy}>
              Declined — record walkover
            </button>
          </div>
        </div>
      )}

      {match.status === 'SUPER_OVER' && !match.currentInnings && !showSuperOver && (
        <div className="alert warn" role="alert">
          Match tied — a Super Over is needed.
          <div className="row" style={{ marginTop: '0.5rem' }}><button onClick={() => setShowSuperOver(true)} disabled={busy}>Nominate players</button></div>
        </div>
      )}
      {match.status === 'SUPER_OVER' && !match.currentInnings && showSuperOver && (
        <SuperOverDialog base={base} version={match.version} onCancel={() => setShowSuperOver(false)}
          onDone={(v) => { setView(v); setShowSuperOver(false); refreshDeliveries(); }} />
      )}

      {match.status === 'INNINGS2_SUSPENDED' && (
        <div className="alert warn" role="alert">
          Innings 2 is suspended while innings 1 is completed. Finish any remaining innings-1 balls below, then close innings 1 to resume innings 2.
          <div className="row" style={{ marginTop: '0.5rem' }}>
            <button onClick={closeInnings1} disabled={busy || blocked}>Close innings 1 &amp; resume innings 2</button>
          </div>
        </div>
      )}

      {(match.status === 'LIVE' || match.status === 'INNINGS2_SUSPENDED' || (match.status === 'SUPER_OVER' && match.currentInnings)) && (
        <div className="mc-keypad-card">
          <div className="row spread">
            <p className="mc-eyebrow" style={{ margin: 0 }}>Ball-by-ball keypad</p>
            <span className="muted" style={{ fontSize: '0.8rem' }}>
              Striker {playerName(match.striker)} · Non-striker {playerName(match.nonStriker)} · Bowler {playerName(match.bowler)}
            </span>
          </div>
          <div className="mc-keypad">
            {CONTROLS.map((c) => (
              <button
                key={c}
                className={`mc-key ${keyTone(c)}${pendingControl === c ? ' active' : ''}`}
                onClick={() => openBallForm(c)}
                disabled={busy || blocked || match.repeatBowlerConfirmationNeeded}
              >
                {CONTROL_LABEL[c]}
              </button>
            ))}
          </div>

          {pendingControl && (
            <div className="mc-ball-drawer">
              <div className="row spread" style={{ marginBottom: '0.6rem' }}>
                <h3 style={{ margin: 0 }}>{CONTROL_LABEL[pendingControl]}</h3>
                <span className="status-pill ok">Confirm delivery</span>
              </div>
              <div className="grid2">
                <div className="field">
                  <label htmlFor="runs">Runs</label>
                  <input id="runs" type="number" min={0} value={runs} onChange={(e) => setRuns(e.target.value)} />
                </div>
                <div className="field">
                  <label htmlFor="ball-bowler">Bowler</label>
                  {bowlingRoster.length > 0 ? (
                    <select id="ball-bowler" value={ballBowler} onChange={(e) => setBallBowler(e.target.value)}>
                      <option value="">Select bowler…</option>
                      {bowlingRoster.map((p) => (
                        <option key={p.squadMemberId} value={p.squadMemberId}>{p.name}</option>
                      ))}
                    </select>
                  ) : (
                    <input id="ball-bowler" value={ballBowler} onChange={(e) => setBallBowler(e.target.value)} />
                  )}
                </div>
                <div className="field">
                  <label htmlFor="ball-striker">Striker</label>
                  {battingRoster.length > 0 ? (
                    <select id="ball-striker" value={ballStriker} onChange={(e) => setBallStriker(e.target.value)}>
                      <option value="">Select striker…</option>
                      {battingRoster.map((p) => (
                        <option key={p.squadMemberId} value={p.squadMemberId}>{p.name}</option>
                      ))}
                    </select>
                  ) : (
                    <input id="ball-striker" value={ballStriker} onChange={(e) => setBallStriker(e.target.value)} />
                  )}
                </div>
                <div className="field">
                  <label htmlFor="ball-non-striker">Non-striker</label>
                  {battingRoster.length > 0 ? (
                    <select id="ball-non-striker" value={ballNonStriker} onChange={(e) => setBallNonStriker(e.target.value)}>
                      <option value="">Select non-striker…</option>
                      {battingRoster.map((p) => (
                        <option key={p.squadMemberId} value={p.squadMemberId}>{p.name}</option>
                      ))}
                    </select>
                  ) : (
                    <input id="ball-non-striker" value={ballNonStriker} onChange={(e) => setBallNonStriker(e.target.value)} />
                  )}
                </div>
                {isWicket && (
                  <>
                    <div className="field">
                      <label htmlFor="dismissal-type">Dismissal</label>
                      <select id="dismissal-type" value={dismissalType} onChange={(e) => setDismissalType(e.target.value)}
                        disabled={pendingControl === 'BOX_OUT'}>
                        {Object.entries(DISMISSAL_LABEL).map(([k, v]) => <option key={k} value={k}>{v}</option>)}
                      </select>
                    </div>
                    <div className="field">
                      <label htmlFor="dismissed-who">Who's out</label>
                      <select id="dismissed-who" value={dismissedWho} onChange={(e) => setDismissedWho(e.target.value as 'striker' | 'nonStriker')}>
                        <option value="striker">Striker</option>
                        <option value="nonStriker">Non-striker</option>
                      </select>
                    </div>
                  </>
                )}
              </div>
              <p className="muted" style={{ fontSize: '0.82rem', marginTop: 0 }}>
                After a wicket, choose the incoming batter above before recording the ball.
              </p>
              <div className="row">
                <button onClick={confirmBall} disabled={busy}>Record ball</button>
                <button type="button" className="secondary" onClick={swapStrike} disabled={busy}>Swap strike</button>
                <button className="secondary" onClick={() => setPendingControl(null)} disabled={busy}>Cancel</button>
              </div>
            </div>
          )}

          <div className="mc-match-actions">
            <button className="secondary" onClick={suspend} disabled={busy}>Suspend</button>
            {(match.currentInnings === '1' || (match.currentInnings?.startsWith('SO') && !match.currentInnings.endsWith('B'))) && (
              <button className="secondary" onClick={endInnings} disabled={busy}>
                {match.currentInnings === '1' ? 'End innings 1' : 'End Super Over 1st turn'}
              </button>
            )}
            <button className="secondary" onClick={submitScorecard} disabled={busy}>Submit scorecard</button>
          </div>

          {match.status === 'SUPER_OVER' && (
            <div className="card" style={{ marginTop: '0.8rem', marginBottom: 0 }}>
              <h4 style={{ marginTop: 0 }}>Record Super Over outcome</h4>
              <div className="row">
                <label style={{ display: 'inline-flex', alignItems: 'center', gap: '0.4rem', margin: 0 }}>
                  <input type="checkbox" style={{ width: 'auto', minHeight: 'auto' }} checked={superOverTied}
                    onChange={(e) => setSuperOverTied(e.target.checked)} />
                  Tied again (needs another Super Over)
                </label>
                {!superOverTied && (
                  <input value={superOverWinner} onChange={(e) => setSuperOverWinner(e.target.value)}
                    placeholder="Winner (team id)" style={{ flex: 1, minWidth: '180px' }} />
                )}
                <button onClick={recordSuperOverOutcome} disabled={busy || (!superOverTied && !superOverWinner)}>
                  Record outcome
                </button>
              </div>
            </div>
          )}
        </div>
      )}

      {match.status === 'SUSPENDED' && (
        <div className="card">
          <p className="muted">Match suspended — ball, batters, bowler and free-hit state are preserved (BR-INT-02).</p>
          <button onClick={resume} disabled={busy}>Resume</button>
        </div>
      )}

      <BallHistoryList
        deliveries={deliveries.data ?? []}
        blocked={blocked}
        busy={busy}
        onProposeCorrection={proposeCorrection}
      />
    </div>
  );
}
