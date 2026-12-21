# Frontend source: web/src/features/scoring

Part of the BoliBazz full-source export. Each file below is exact. Recreate with `python docs/rebuild/restore_from_docs.py <folder>` or copy by hand.

| File | Lines |
|---|---|
| `web/src/features/scoring/BallHistoryList.tsx` | 96 |
| `web/src/features/scoring/CorrectionReviewPage.tsx` | 187 |
| `web/src/features/scoring/LiveScoringPage.tsx` | 515 |
| `web/src/features/scoring/PublicScorecardPage.tsx` | 278 |
| `web/src/features/scoring/ScorecardPanels.tsx` | 328 |
| `web/src/features/scoring/ScorerHomePage.tsx` | 208 |
| `web/src/features/scoring/SuperOverDialog.tsx` | 87 |
| `web/src/features/scoring/TossForm.tsx` | 30 |
| `web/src/features/scoring/match-center.css` | 1038 |
| `web/src/features/scoring/offlineBallQueue.test.ts` | 107 |
| `web/src/features/scoring/offlineBallQueue.ts` | 106 |
| `web/src/features/scoring/shared.test.ts` | 19 |
| `web/src/features/scoring/shared.ts` | 49 |

<!-- FILE: web/src/features/scoring/BallHistoryList.tsx -->
### `web/src/features/scoring/BallHistoryList.tsx`
```tsx
import { useState } from 'react';
import type { DeliveryView } from '../../api';
import { CONTROL_LABEL, DISMISSAL_LABEL } from './shared';

export function BallHistoryList({
  deliveries,
  blocked,
  busy,
  onProposeCorrection,
}: {
  deliveries: DeliveryView[];
  blocked: boolean;
  busy: boolean;
  onProposeCorrection: (delivery: DeliveryView, correctedRuns: number, reason: string) => Promise<boolean>;
}) {
  const [correctingId, setCorrectingId] = useState<string | null>(null);
  const [correctedRuns, setCorrectedRuns] = useState('0');
  const [correctionReason, setCorrectionReason] = useState('');

  async function submit(delivery: DeliveryView) {
    const ok = await onProposeCorrection(delivery, Number(correctedRuns) || 0, correctionReason);
    if (ok) {
      setCorrectingId(null);
      setCorrectionReason('');
    }
  }

  function chipLabel(d: DeliveryView): string {
    if (d.dismissalType) return 'W';
    if (d.control === 'WIDE') return `WD${d.runsExtra > 1 ? d.runsExtra : ''}`;
    if (d.control === 'NO_BALL') return `NB${d.runsBatter > 0 ? `+${d.runsBatter}` : ''}`;
    return String(d.runsBatter + d.runsExtra);
  }

  function chipClass(d: DeliveryView): string {
    if (d.dismissalType) return 'ball-chip wicket';
    if (d.control === 'WIDE' || d.control === 'NO_BALL') return 'ball-chip extra';
    return 'ball-chip';
  }

  const recentActive = deliveries.filter((d) => !d.voided).slice(-12);

  return (
    <section className="card">
      <div className="row spread" style={{ marginBottom: '0.5rem' }}>
        <h3 style={{ margin: 0 }}>Ball history</h3>
        <span className="mc-meta-chip mc-mono">{deliveries.length} deliveries</span>
      </div>
      {recentActive.length > 0 && (
        <div className="ball-strip" style={{ justifyContent: 'flex-start', marginBottom: '0.85rem' }}>
          {recentActive.map((d) => (
            <span key={`chip-${d.id}`} className={chipClass(d)} title={`Over ${d.overNumber}.${d.ballInOver}`}>
              {chipLabel(d)}
            </span>
          ))}
        </div>
      )}
      <ul className="teamlist">
        {deliveries.slice().reverse().map((d) => (
          <li key={d.id} style={d.voided ? { opacity: 0.55 } : undefined}>
            <span className={chipClass(d)} style={{ minWidth: 34, height: 34, fontSize: '0.85rem' }}>
              {chipLabel(d)}
            </span>
            <span className="flex-1">
              <span className="mc-mono" style={{ fontSize: '0.82rem', color: 'var(--muted)' }}>
                Inn {d.innings} · {d.overNumber}.{d.ballInOver}
              </span>{' '}
              <strong>{CONTROL_LABEL[d.control] ?? d.control}</strong>
              {' '}· {d.runsBatter + d.runsExtra} run{d.runsBatter + d.runsExtra === 1 ? '' : 's'}
              {d.dismissalType && ` · ${DISMISSAL_LABEL[d.dismissalType] ?? d.dismissalType}`}
              {d.enteredBy === 'ORGANIZER' && <span className="status-pill warn" style={{ marginLeft: '0.4rem' }}>Organizer-entered</span>}
              {d.voided && <span className="status-pill bad" style={{ marginLeft: '0.4rem' }}>VOIDED</span>}
            </span>
            {!blocked && !d.voided && (
              correctingId === d.id ? (
                <div className="row">
                  <input type="number" min={0} value={correctedRuns} onChange={(e) => setCorrectedRuns(e.target.value)}
                    style={{ width: '4rem' }} aria-label="Corrected runs" />
                  <input value={correctionReason} onChange={(e) => setCorrectionReason(e.target.value)}
                    placeholder="Reason (required)" aria-label="Correction reason" />
                  <button onClick={() => submit(d)} disabled={busy || !correctionReason}>Submit</button>
                  <button className="secondary" onClick={() => setCorrectingId(null)} disabled={busy}>Cancel</button>
                </div>
              ) : (
                <button className="secondary sm" onClick={() => { setCorrectingId(d.id); setCorrectedRuns(String(d.runsBatter)); }}>
                  Correct this ball
                </button>
              )
            )}
          </li>
        ))}
        {deliveries.length === 0 && <li className="muted">No balls recorded yet.</li>}
      </ul>
    </section>
  );
}
```

<!-- FILE: web/src/features/scoring/CorrectionReviewPage.tsx -->
### `web/src/features/scoring/CorrectionReviewPage.tsx`
```tsx
import { useState } from 'react';
import { useQuery, useQueryClient } from '@tanstack/react-query';
import { Link, useParams } from 'react-router-dom';
import { ApiError, api, type CorrectionRequestView, type MatchScoringView } from '../../api';
import { CLASSIFICATION_LABEL, MATCH_STATUS_LABEL } from './shared';
import './match-center.css';

/**
 * S29: organizer correction review. Original vs proposed, approve/reject; a second, distinct void-approval
 * prompt (C-70) when `requiresVoidApproval` is set; return/confirm scorecard; reopen an Official result. LLD §B.6.
 */
export function CorrectionReviewPage() {
  const { tid, matchId } = useParams();
  const qc = useQueryClient();
  const base = `/api/v1/tournaments/${tid}/matches/${matchId}/scoring`;
  const scoring = useQuery({ queryKey: ['scoring', base], queryFn: () => api<MatchScoringView>(base) });

  const [error, setError] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);
  const [voidPrompt, setVoidPrompt] = useState<{ correctionId: string; classification?: string } | null>(null);
  const [reopenReason, setReopenReason] = useState('');
  const [returnReason, setReturnReason] = useState('');
  const [newWinnerTeamId, setNewWinnerTeamId] = useState('');

  function setView(v: MatchScoringView) {
    qc.setQueryData(['scoring', base], v);
  }

  async function post<T>(path: string, body?: unknown): Promise<T | null> {
    setBusy(true); setError(null);
    const version = scoring.data?.version;
    const headers = version != null ? { 'If-Match': String(version) } : undefined;
    try {
      return await api<T>(`${base}${path}`, { method: 'POST', body, headers });
    } catch (e) {
      setError(e instanceof ApiError ? e.message : 'Something went wrong. Please try again.');
      return null;
    } finally {
      setBusy(false);
    }
  }

  async function decide(correctionId: string, approve: boolean, approveVoid?: boolean) {
    setBusy(true); setError(null);
    try {
      const r = await api<CorrectionRequestView>(`${base}/corrections/${correctionId}/decide`, {
        method: 'POST', body: { approve, approveVoid },
      });
      if (approve && r.requiresVoidApproval && approveVoid === undefined) {
        setVoidPrompt({ correctionId, classification: r.classification });
        return;
      }
      setVoidPrompt(null);
      qc.invalidateQueries({ queryKey: ['scoring', base] });
      qc.invalidateQueries({ queryKey: ['deliveries', base] });
    } catch (e) {
      if (e instanceof ApiError && e.code === 'VOID_APPROVAL_REQUIRED') {
        setVoidPrompt({ correctionId, classification: String(e.body.classification ?? '') });
        return;
      }
      setError(e instanceof ApiError ? e.message : 'Something went wrong. Please try again.');
    } finally {
      setBusy(false);
    }
  }

  async function returnScorecard() {
    const v = await post<MatchScoringView>('/return', { reason: returnReason });
    if (v) setView(v);
  }

  async function confirmResult() {
    const v = await post<MatchScoringView>('/confirm');
    if (v) setView(v);
  }

  async function reopen() {
    const v = await post<MatchScoringView>('/reopen', { reason: reopenReason });
    if (v) { setView(v); setReopenReason(''); }
  }

  /** BR-COR-07: picks a new winner for a reopened bracket result - bracket protection via `replaceWinner`. */
  async function replaceWinner() {
    const v = await post<MatchScoringView>('/reopen/winner', { newWinnerTeamId });
    if (v) { setView(v); setNewWinnerTeamId(''); }
  }

  if (!scoring.data) return <p className="muted">Loading…</p>;
  const match = scoring.data;
  const correction = match.pendingCorrection;

  return (
    <div>
      <div className="mc-page-header">
        <div>
          <p className="mc-eyebrow">Match Integrity</p>
          <h2 className="mc-display" style={{ margin: 0, fontSize: '1.6rem' }}>Correction review</h2>
        </div>
        <div className="row">
          <span className="status-pill warn">{MATCH_STATUS_LABEL[match.status] ?? match.status}</span>
          <Link className="button secondary sm" to="../scoring">Back to scoring</Link>
        </div>
      </div>
      {error && <div className="alert error" role="alert">{error}</div>}

      {!correction && (
        <div className="card">
          <p className="muted" style={{ margin: 0 }}>No correction is currently pending.</p>
        </div>
      )}

      {correction && (
        <div className="card" style={{ borderColor: 'var(--amber, #f59e0b)' }}>
          <div className="row spread" style={{ marginBottom: '0.6rem' }}>
            <h3 style={{ margin: 0 }}>Pending correction</h3>
            <span className="status-pill warn">
              Proposed by {correction.proposedBy === 'SCORER' ? 'the scorer' : 'the organizer'}
            </span>
          </div>
          <p style={{ marginTop: 0 }}><strong>Reason:</strong> {correction.reason}</p>
          <div className="grid2">
            <div className="card" style={{ background: 'var(--card-2, #131c31)' }}>
              <h4 style={{ marginTop: 0, color: 'var(--muted)' }}>Original</h4>
              <pre className="mc-mono" style={{ whiteSpace: 'pre-wrap', margin: 0, fontSize: '0.84rem' }}>{JSON.stringify(correction.original, null, 2)}</pre>
            </div>
            <div className="card" style={{ background: 'var(--card-2, #131c31)', borderColor: 'rgba(34, 197, 94, 0.35)' }}>
              <h4 style={{ marginTop: 0, color: 'var(--green-2, #22c55e)' }}>Proposed</h4>
              <pre className="mc-mono" style={{ whiteSpace: 'pre-wrap', margin: 0, fontSize: '0.84rem' }}>{JSON.stringify(correction.proposed, null, 2)}</pre>
            </div>
          </div>

          {voidPrompt?.correctionId === correction.id ? (
            <div className="alert error" role="alert">
              <p>
                This correction {CLASSIFICATION_LABEL[voidPrompt.classification ?? ''] ?? 'changes later balls'} —
                approving it also voids every later ball from this point. This needs its own, separate approval.
              </p>
              <div className="row">
                <button onClick={() => decide(correction.id, true, true)} disabled={busy}>Approve the voiding too</button>
                <button className="secondary" onClick={() => decide(correction.id, true, false)} disabled={busy}>
                  Approve correction, keep later balls
                </button>
                <button className="secondary" onClick={() => setVoidPrompt(null)} disabled={busy}>Cancel</button>
              </div>
            </div>
          ) : (
            <div className="row">
              <button onClick={() => decide(correction.id, true)} disabled={busy}>Approve</button>
              <button className="secondary" onClick={() => decide(correction.id, false)} disabled={busy}>Reject</button>
            </div>
          )}
        </div>
      )}

      {match.status === 'AWAITING_CONFIRMATION' && (
        <div className="card">
          <h3 style={{ marginTop: 0 }}>Scorecard awaiting confirmation</h3>
          <div className="row">
            <input value={returnReason} onChange={(e) => setReturnReason(e.target.value)} placeholder="Return reason" />
            <button className="secondary" onClick={returnScorecard} disabled={busy || !returnReason}>Return for correction</button>
            <button onClick={confirmResult} disabled={busy}>Confirm Official result</button>
          </div>
        </div>
      )}

      {match.status === 'OFFICIAL' && (
        <div className="card">
          <h3 style={{ marginTop: 0 }}>Reopen this Official result</h3>
          <div className="row">
            <input value={reopenReason} onChange={(e) => setReopenReason(e.target.value)} placeholder="Reason (required)" />
            <button onClick={reopen} disabled={busy || !reopenReason}>Reopen</button>
          </div>
        </div>
      )}

      {match.status === 'UNDER_CORRECTION' && !correction && (
        <div className="card">
          <h3 style={{ marginTop: 0 }}>Replace the winner (bracket match)</h3>
          <div className="row">
            <input value={newWinnerTeamId} onChange={(e) => setNewWinnerTeamId(e.target.value)} placeholder="New winner (team id)" />
            <button onClick={replaceWinner} disabled={busy || !newWinnerTeamId}>Replace winner</button>
          </div>
        </div>
      )}
    </div>
  );
}
```

<!-- FILE: web/src/features/scoring/LiveScoringPage.tsx -->
### `web/src/features/scoring/LiveScoringPage.tsx`
```tsx
import { useCallback, useEffect, useState } from 'react';
import { useQuery, useQueryClient } from '@tanstack/react-query';
import { Link, useParams } from 'react-router-dom';
import { ApiError, api, newKey, type CorrectionRequestView, type DeliveryView, type MatchScoringView } from '../../api';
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
    setBallStriker(match?.striker ?? '');
    setBallNonStriker(match?.nonStriker ?? '');
    setBallBowler(match?.bowler ?? '');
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
              <span className="mc-crease-val">{match.striker ?? '—'}</span>
            </div>
            <div className="mc-crease-item">
              <span className="mc-crease-label">Non-striker</span>
              <span className="mc-crease-val">{match.nonStriker ?? '—'}</span>
            </div>
            <div className="mc-crease-item">
              <span className="mc-crease-label">Bowler</span>
              <span className="mc-crease-val">{match.bowler ?? '—'}</span>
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
          <TossForm onSubmit={submitToss} battingTeamId={match.battingTeamId} busy={busy} />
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
              Striker {match.striker ?? '—'} · Non-striker {match.nonStriker ?? '—'} · Bowler {match.bowler ?? '—'}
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
                  <label htmlFor="ball-bowler">Bowler (squad member id)</label>
                  <input id="ball-bowler" value={ballBowler} onChange={(e) => setBallBowler(e.target.value)} />
                </div>
                <div className="field">
                  <label htmlFor="ball-striker">Striker (squad member id)</label>
                  <input id="ball-striker" value={ballStriker} onChange={(e) => setBallStriker(e.target.value)} />
                </div>
                <div className="field">
                  <label htmlFor="ball-non-striker">Non-striker (squad member id)</label>
                  <input id="ball-non-striker" value={ballNonStriker} onChange={(e) => setBallNonStriker(e.target.value)} />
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
                After a wicket, edit the Striker/Non-striker field above to the incoming batter's id before recording the ball.
              </p>
              <div className="row">
                <button onClick={confirmBall} disabled={busy}>Record ball</button>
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
```

<!-- FILE: web/src/features/scoring/PublicScorecardPage.tsx -->
### `web/src/features/scoring/PublicScorecardPage.tsx`
```tsx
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
    <>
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
    </>
  );
}
```

<!-- FILE: web/src/features/scoring/ScorecardPanels.tsx -->
### `web/src/features/scoring/ScorecardPanels.tsx`
```tsx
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
  sorted.forEach((d, idx) => {
    totalRuns += d.runsBatter + d.runsExtra;
    if (d.isLegal) legalBalls += 1;
    const isWicket = Boolean(d.dismissalType);
    if (isWicket) wickets += 1;
    points.push({
      ball: idx + 1,
      runs: totalRuns,
      wicket: isWicket,
      overLabel: `${d.overNumber}.${d.ballInOver}`,
    });
  });
  const runRate = legalBalls > 0 ? ((totalRuns * 6) / legalBalls).toFixed(2) : '0.00';
  return { points, totalRuns, wickets, legalBalls, runRate };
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
}: {
  inningsLabelText: string;
  battingTeamName?: string | null;
  bowlingTeamName?: string | null;
  scoreText: string | null;
  batting: MatchBatterLine[];
  bowling: MatchBowlerLine[];
}) {
  return (
    <div className="mc-innings-card">
      <div className="mc-innings-head">
        <div className="row" style={{ gap: '0.5rem', alignItems: 'center' }}>
          <span className="mc-meta-chip">{inningsLabelText}</span>
          <h2 className="mc-innings-title">{battingTeamName ?? inningsLabelText}</h2>
        </div>
        {scoreText && <span className="mc-rate-chip mc-mono"><strong>{scoreText}</strong></span>}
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
    </div>
  );
}

export function BattingTable({ rows }: { rows: MatchBatterLine[] }) {
  return (
    <table className="data-table">
      <thead>
        <tr><th>Batter</th><th className="num">R</th><th className="num">B</th><th className="num">1D</th><th className="num">2D</th></tr>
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
        <tr><th>Bowler</th><th className="num">O</th><th className="num">R</th><th className="num">W</th><th className="num">WD</th><th className="num">NB</th></tr>
      </thead>
      <tbody>
        {rows.map((b) => (
          <tr key={b.squadMemberId}>
            <td><strong>{b.playerName}</strong></td>
            <td className="num">{oversDisplay(b.legalBalls)}</td>
            <td className="num">{b.runsConceded}</td>
            <td className="num"><strong>{b.wickets}</strong></td>
            <td className="num">{b.wides}</td>
            <td className="num">{b.noBalls}</td>
          </tr>
        ))}
      </tbody>
    </table>
  );
}
```

<!-- FILE: web/src/features/scoring/ScorerHomePage.tsx -->
### `web/src/features/scoring/ScorerHomePage.tsx`
```tsx
import { useQuery } from '@tanstack/react-query';
import { Link, Navigate } from 'react-router-dom';
import { api, type MatchView } from '../../api';
import { BrandMark, SignOutButton } from '../../shared/ui/components';
import { useMe } from '../auth/useMe';
import { ChampionsWall } from '../fixtures/ChampionsWall';
import { PlayoffBracket } from '../fixtures/PlayoffBracket';
import { STAGE_LABEL, STATUS_LABEL } from '../fixtures/shared';
import { useTournamentStream } from '../viewer/useTournamentStream';
import './match-center.css';

interface ScorerHome {
  tournamentId: string;
  tournamentName: string;
  username: string;
  viewerCode?: string | null;
}

const initials = (name: string) =>
  name
    .split(/\s+/)
    .filter(Boolean)
    .map((w) => w[0])
    .join('')
    .slice(0, 3)
    .toUpperCase() || 'TB';

/** S27 entry: Scorer Match Center with live SSE updates, Champions Wall, and direct match scoring links. */
export function ScorerHomePage() {
  const me = useMe();
  const isScorer = Boolean(me.data && !me.data.mustChangePassword && me.data.roles.includes('SCORER'));

  const scorerMe = useQuery({
    queryKey: ['scorer-me'],
    queryFn: () => api<ScorerHome>('/api/v1/scorer/me'),
    enabled: isScorer,
  });

  const fixtures = useQuery({
    queryKey: ['scorer-fixtures'],
    queryFn: () => api<MatchView[]>('/api/v1/scorer/fixtures'),
    enabled: isScorer,
  });

  const viewerCode = scorerMe.data?.viewerCode ?? undefined;
  const streamStatus = useTournamentStream(viewerCode, scorerMe.data?.tournamentId);

  if (me.isLoading) return <p className="page muted">Loading…</p>;
  if (!me.data) return <Navigate to="/login" replace />;
  if (me.data.mustChangePassword) return <Navigate to="/change-password" replace />;
  if (!me.data.roles.includes('SCORER')) return <Navigate to="/" replace />;

  const matches = fixtures.data ?? [];
  const order = ['LEAGUE', 'KNOCKOUT', 'PLAYOFF'];
  const byStage = new Map<string, MatchView[]>();
  for (const m of matches) {
    if (!byStage.has(m.stage)) byStage.set(m.stage, []);
    byStage.get(m.stage)!.push(m);
  }
  const stages = [...byStage.entries()].sort((a, b) => order.indexOf(a[0]) - order.indexOf(b[0]));
  const reconnecting = streamStatus === 'reconnecting';
  const encCode = viewerCode ? encodeURIComponent(viewerCode) : null;

  return (
    <>
      <header className="topbar">
        <div className="inner">
          <div className="row" style={{ gap: '0.55rem', minWidth: 0, flex: 1, flexWrap: 'nowrap' }}>
            <BrandMark />
            <span className="muted" aria-hidden>/</span>
            <strong style={{ overflow: 'hidden', textOverflow: 'ellipsis', whiteSpace: 'nowrap' }}>
              {scorerMe.data?.tournamentName ?? 'Scorer Console'}
            </strong>
          </div>
          <div className="row" style={{ gap: '0.5rem', flexShrink: 0 }}>
            {viewerCode && (
              <span className={`status-pill ${reconnecting ? 'warn' : 'live'}`}>
                <span className={`live-dot${reconnecting ? ' reconnecting' : ''}`} aria-hidden />
                {reconnecting ? 'Reconnecting…' : 'Live'}
              </span>
            )}
            {encCode && (
              <a className="button secondary sm" href={`/v/${encCode}`} target="_blank" rel="noreferrer">
                Viewer portal
              </a>
            )}
            <SignOutButton />
          </div>
        </div>
      </header>

      <main className="page">
        <div className="mc-page-header">
          <div>
            <p className="mc-eyebrow">Match Center · Scorer Console</p>
            <h1 className="mc-display" style={{ margin: 0 }}>
              {scorerMe.data?.tournamentName ?? 'Scorer'}
            </h1>
            <p className="muted" style={{ margin: '0.25rem 0 0', fontSize: '0.9rem' }}>
              Signed in as <strong className="mc-mono">{me.data.username}</strong> · {matches.length} fixture{matches.length === 1 ? '' : 's'}
            </p>
          </div>
        </div>

        <ChampionsWall
          matches={matches}
          finalLink={(matchId) => ({ to: `/scorer/matches/${matchId}/scoring`, label: 'Final Scorecard' })}
        />

        {fixtures.isLoading && <p className="muted">Loading fixtures…</p>}
        {!fixtures.isLoading && stages.length === 0 && (
          <div className="card">
            <p className="muted" style={{ margin: 0 }}>
              No fixtures yet. Once the organizer generates fixtures and sets lineups, matches will appear here for live scoring.
            </p>
          </div>
        )}

        {stages.map(([stage, rows]) => (
          <section key={stage} className="card">
            <div className="row spread" style={{ marginBottom: '0.75rem' }}>
              <h2 className="mc-display" style={{ margin: 0 }}>{STAGE_LABEL[stage] ?? stage}</h2>
              <span className="mc-meta-chip mc-mono">{rows.length} match{rows.length === 1 ? '' : 'es'}</span>
            </div>
            {stage === 'PLAYOFF' ? (
              <PlayoffBracket matches={rows} mode="scorer" />
            ) : (
              <ul className="mc-fixture-list">
                {rows.map((m) => {
                  const home = m.homeTeam?.name ?? m.homePlaceholder ?? 'TBD';
                  const away = m.bye ? 'Bye' : (m.awayTeam?.name ?? m.awayPlaceholder ?? 'TBD');
                  const statusTone =
                    m.status === 'OFFICIAL' || m.status === 'LIVE'
                      ? 'ok'
                      : m.status === 'WALKOVER' || m.status === 'ABANDONED_BOTH_ABSENT'
                        ? 'bad'
                        : 'warn';
                  const canScore = Boolean(m.homeTeam && m.awayTeam && !m.bye && m.status !== 'SCHEDULED');

                  return (
                    <li key={m.id} className="mc-fixture-item">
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
                        {m.date && (
                          <span className="mc-meta-chip mc-mono">
                            {m.date}{m.time ? ` · ${m.time}` : ''}
                          </span>
                        )}
                        {!m.date && m.time && <span className="mc-meta-chip mc-mono">{m.time}</span>}
                        {m.court && <span className="mc-meta-chip">{m.court}</span>}
                        {m.winnerTeam && <span className="status-pill ok">Winner: {m.winnerTeam.name}</span>}
                        {m.walkoverReason && <span className="mc-meta-chip">{m.walkoverReason}</span>}
                      </div>

                      {!m.bye && (
                        <div className="row">
                          {canScore ? (
                            <Link className="button sm" to={`/scorer/matches/${m.id}/scoring`}>
                              {m.status === 'OFFICIAL' ? 'View scorecard' : 'Score match'}
                            </Link>
                          ) : (
                            <span className="muted" style={{ fontSize: '0.84rem' }}>
                              Waiting for organizer to set lineups
                            </span>
                          )}
                          {encCode && (
                            <a
                              className="button secondary sm"
                              href={`/v/${encCode}/matches/${m.id}`}
                              target="_blank"
                              rel="noreferrer"
                            >
                              Public scorecard
                            </a>
                          )}
                        </div>
                      )}
                    </li>
                  );
                })}
              </ul>
            )}
          </section>
        ))}
      </main>
    </>
  );
}
```

<!-- FILE: web/src/features/scoring/SuperOverDialog.tsx -->
### `web/src/features/scoring/SuperOverDialog.tsx`
```tsx
import { useState } from 'react';
import { ApiError, api, type MatchScoringView } from '../../api';

/**
 * S28: Super Over setup, part of the live-scoring screen for a tied match. Nominate 3 batters + 1 bowler per
 * team; called again for each repeat round on a further tie (BR-SO-03) — same form, new nominations. LLD §B.6.
 */
export function SuperOverDialog({ base, version, onDone, onCancel }: {
  base: string; version: number; onDone: (v: MatchScoringView) => void; onCancel: () => void;
}) {
  const [teamABatters, setTeamABatters] = useState(['', '', '']);
  const [teamABowler, setTeamABowler] = useState('');
  const [teamBBatters, setTeamBBatters] = useState(['', '', '']);
  const [teamBBowler, setTeamBBowler] = useState('');
  const [error, setError] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);

  const ready = teamABatters.every(Boolean) && teamBBatters.every(Boolean) && teamABowler && teamBBowler;

  async function start() {
    setBusy(true); setError(null);
    try {
      const v = await api<MatchScoringView>(`${base}/super-over/start`, {
        method: 'POST',
        body: { teamABatters, teamABowler, teamBBatters, teamBBowler },
        headers: { 'If-Match': String(version) },
      });
      onDone(v);
    } catch (e) {
      setError(e instanceof ApiError ? e.message : 'Something went wrong. Please try again.');
    } finally {
      setBusy(false);
    }
  }

  return (
    <div className="card" role="dialog" aria-label="Super Over nominations" style={{ borderColor: 'var(--amber, #f59e0b)' }}>
      <div className="row spread" style={{ marginBottom: '0.75rem' }}>
        <div>
          <p className="mc-eyebrow" style={{ margin: 0 }}>Tie-breaker setup</p>
          <h3 style={{ margin: 0 }}>Super Over: nominate players</h3>
        </div>
        <button className="secondary sm" onClick={onCancel}>Cancel</button>
      </div>
      {error && <div className="alert error" role="alert">{error}</div>}

      <div className="grid2">
        <div className="card" style={{ background: 'var(--card-2, #131c31)', marginBottom: '0.6rem' }}>
          <h4 style={{ marginTop: 0 }}>Team A</h4>
          <BatterInputs idPrefix="a" values={teamABatters} onChange={setTeamABatters} />
          <div className="field" style={{ marginBottom: 0 }}>
            <label htmlFor="bowler-a">Bowler (squad member id)</label>
            <input id="bowler-a" value={teamABowler} onChange={(e) => setTeamABowler(e.target.value)} />
          </div>
        </div>

        <div className="card" style={{ background: 'var(--card-2, #131c31)', marginBottom: '0.6rem' }}>
          <h4 style={{ marginTop: 0 }}>Team B</h4>
          <BatterInputs idPrefix="b" values={teamBBatters} onChange={setTeamBBatters} />
          <div className="field" style={{ marginBottom: 0 }}>
            <label htmlFor="bowler-b">Bowler (squad member id)</label>
            <input id="bowler-b" value={teamBBowler} onChange={(e) => setTeamBBowler(e.target.value)} />
          </div>
        </div>
      </div>

      <div className="row">
        <button onClick={start} disabled={busy || !ready}>Start Super Over</button>
        <button className="secondary" onClick={onCancel} disabled={busy}>Cancel</button>
      </div>
    </div>
  );
}

function BatterInputs({ idPrefix, values, onChange }: { idPrefix: string; values: string[]; onChange: (v: string[]) => void }) {
  return (
    <>
      {values.map((v, i) => (
        <div className="field" key={i}>
          <label htmlFor={`batter-${idPrefix}-${i}`}>Batter {i + 1} (squad member id)</label>
          <input id={`batter-${idPrefix}-${i}`} value={v}
            onChange={(e) => onChange(values.map((x, j) => (j === i ? e.target.value : x)))} />
        </div>
      ))}
    </>
  );
}
```

<!-- FILE: web/src/features/scoring/TossForm.tsx -->
### `web/src/features/scoring/TossForm.tsx`
```tsx
import { useState } from 'react';

export function TossForm({ onSubmit, battingTeamId, busy }: {
  onSubmit: (wonByTeamId: string, decision: string) => void;
  battingTeamId: string | null | undefined;
  busy: boolean;
}) {
  const [wonByTeamId, setWonByTeamId] = useState(battingTeamId ?? '');
  const [decision, setDecision] = useState('BAT');
  return (
    <div className="card">
      <p className="mc-eyebrow">Pre-match setup</p>
      <h3 style={{ marginTop: 0 }}>Toss</h3>
      <div className="grid2">
        <div className="field">
          <label htmlFor="toss-team">Won by (team id)</label>
          <input id="toss-team" value={wonByTeamId} onChange={(e) => setWonByTeamId(e.target.value)} />
        </div>
        <div className="field">
          <label htmlFor="toss-decision">Decision</label>
          <select id="toss-decision" value={decision} onChange={(e) => setDecision(e.target.value)}>
            <option value="BAT">Bat</option>
            <option value="BOWL">Bowl</option>
          </select>
        </div>
      </div>
      <button onClick={() => onSubmit(wonByTeamId, decision)} disabled={busy || !wonByTeamId}>Record toss</button>
    </div>
  );
}
```

<!-- FILE: web/src/features/scoring/match-center.css -->
### `web/src/features/scoring/match-center.css`
```css
/* Stadium Broadcast Dark — Match Center, Scoring, Standings, Exports & Viewer Portal */

.mc-page-header {
  display: flex;
  align-items: flex-end;
  justify-content: space-between;
  gap: 0.75rem;
  flex-wrap: wrap;
  margin-bottom: 1rem;
}

.mc-eyebrow {
  font-size: 0.72rem;
  font-weight: 700;
  letter-spacing: 0.12em;
  text-transform: uppercase;
  color: var(--amber, #fbbf24);
  margin: 0 0 0.2rem;
}

.mc-display {
  font-family: var(--font-display, 'Barlow Condensed', 'Inter', system-ui, sans-serif);
  letter-spacing: 0.01em;
}

.mc-mono {
  font-family: var(--font-mono, 'JetBrains Mono', ui-monospace, monospace);
  font-variant-numeric: tabular-nums;
}

.mc-num {
  font-variant-numeric: tabular-nums;
}

/* ── Live Scorebug Header ─────────────────────────────────────────────────── */
.mc-scorebug {
  position: relative;
  overflow: hidden;
  background: linear-gradient(135deg, rgba(34, 91, 61, 0.3), transparent 64%), var(--card-2, #17251f);
  border: 1px solid var(--line-strong, rgba(69, 190, 131, 0.34));
  border-top: 3px solid var(--green-2, #43c889);
  border-radius: 14px;
  padding: 1.15rem 1.25rem;
  margin-bottom: 0.9rem;
  box-shadow: var(--surface-shadow, 0 8px 24px rgba(0, 0, 0, 0.22));
}

.mc-scorebug-top {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 0.6rem;
  flex-wrap: wrap;
  margin-bottom: 0.65rem;
}

.mc-scorebug-main {
  display: flex;
  align-items: baseline;
  justify-content: space-between;
  gap: 1rem;
  flex-wrap: wrap;
}

.mc-score-hero {
  font-family: var(--font-display, 'Barlow Condensed', 'Inter', system-ui, sans-serif);
  font-size: 2.75rem;
  font-weight: 800;
  line-height: 1;
  color: var(--ink, #f8fafc);
  font-variant-numeric: tabular-nums;
  margin: 0;
}

.mc-score-overs {
  font-family: var(--font-mono, 'JetBrains Mono', ui-monospace, monospace);
  font-size: 1rem;
  font-weight: 600;
  color: var(--muted, #94a3b8);
  margin-left: 0.5rem;
}

.mc-score-rates {
  display: flex;
  gap: 0.5rem;
  flex-wrap: wrap;
  align-items: center;
}

.mc-rate-chip {
  display: inline-flex;
  align-items: center;
  gap: 0.35rem;
  padding: 0.25rem 0.6rem;
  border-radius: 8px;
  background: rgba(15, 23, 42, 0.7);
  border: 1px solid rgba(148, 163, 184, 0.16);
  font-size: 0.8rem;
  font-weight: 600;
  color: var(--muted, #94a3b8);
  font-variant-numeric: tabular-nums;
}

.mc-rate-chip strong {
  color: var(--ink, #f8fafc);
}

.mc-rate-chip.target {
  border-color: rgba(251, 191, 36, 0.4);
  color: #fcd34d;
}

.mc-rate-chip.target strong {
  color: #fde68a;
}

.mc-crease-strip {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 0.5rem;
  margin-top: 0.85rem;
  padding-top: 0.75rem;
  border-top: 1px solid rgba(148, 163, 184, 0.14);
}

@media (max-width: 560px) {
  .mc-crease-strip {
    grid-template-columns: 1fr;
  }
}

.mc-crease-item {
  background: rgba(15, 23, 42, 0.55);
  border: 1px solid rgba(148, 163, 184, 0.12);
  border-radius: 10px;
  padding: 0.45rem 0.65rem;
}

.mc-crease-label {
  display: block;
  font-size: 0.68rem;
  font-weight: 700;
  letter-spacing: 0.08em;
  text-transform: uppercase;
  color: var(--muted, #94a3b8);
}

.mc-crease-val {
  display: block;
  font-size: 0.9rem;
  font-weight: 700;
  color: var(--ink, #f8fafc);
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

/* ── Tactile Scoring Keypad ───────────────────────────────────────────────── */
.mc-keypad-card {
  background: var(--card, #0c1220);
  border: 1px solid var(--line, rgba(148, 163, 184, 0.16));
  border-radius: 16px;
  padding: 1rem 1.1rem;
  margin-bottom: 0.9rem;
}

.mc-keypad {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: 0.55rem;
  margin: 0.75rem 0;
}

.mc-key {
  min-height: 56px;
  border-radius: 12px;
  font-weight: 700;
  font-size: 0.95rem;
  background: var(--card-2, #131c31);
  border: 1px solid rgba(148, 163, 184, 0.22);
  color: var(--ink, #f8fafc);
  box-shadow: 0 2px 0 rgba(0, 0, 0, 0.45);
  transition: transform 120ms ease, border-color 150ms ease, background-color 150ms ease;
}

@media (max-width: 900px) {
  .mc-keypad { grid-template-columns: repeat(3, minmax(0, 1fr)); }
}

@media (max-width: 560px) {
  .mc-keypad { grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 0.65rem; }
  .mc-scorebug { padding: 0.9rem; border-radius: 12px; }
  .mc-score-hero { font-size: clamp(2.2rem, 11vw, 3rem); }
  .mc-key { min-height: 60px; font-size: 1rem; }
}

.mc-key:hover:not(:disabled) {
  background: var(--card-elevated, #18233c);
  border-color: var(--green-2, #22c55e);
}

.mc-key.run {
  border-color: rgba(34, 197, 94, 0.45);
  background: rgba(16, 185, 129, 0.12);
  color: #86efac;
}

.mc-key.run:hover:not(:disabled) {
  background: rgba(16, 185, 129, 0.22);
  border-color: var(--green-2, #22c55e);
}

.mc-key.extra {
  border-color: rgba(245, 158, 11, 0.45);
  background: rgba(245, 158, 11, 0.12);
  color: #fcd34d;
}

.mc-key.extra:hover:not(:disabled) {
  background: rgba(245, 158, 11, 0.22);
  border-color: var(--amber, #f59e0b);
}

.mc-key.wicket {
  border-color: rgba(239, 68, 68, 0.5);
  background: rgba(239, 68, 68, 0.14);
  color: #fca5a5;
}

.mc-key.wicket:hover:not(:disabled) {
  background: rgba(239, 68, 68, 0.24);
  border-color: var(--red, #ef4444);
}

.mc-key.active {
  outline: 2px solid var(--amber, #fbbf24);
  outline-offset: 1px;
}

.mc-ball-drawer {
  background: var(--card-2, #131c31);
  border: 1px solid rgba(34, 197, 94, 0.35);
  border-radius: 14px;
  padding: 1rem;
  margin-top: 0.75rem;
}

.mc-match-actions {
  display: flex;
  gap: 0.55rem;
  flex-wrap: wrap;
  margin-top: 0.85rem;
  padding-top: 0.75rem;
  border-top: 1px solid rgba(148, 163, 184, 0.14);
}

/* ── Broadcast Match / Fixture Cards ──────────────────────────────────────── */
.mc-fixture-list {
  list-style: none;
  padding: 0;
  margin: 0;
  display: flex;
  flex-direction: column;
  gap: 0.65rem;
}

.mc-fixture-item {
  display: flex;
  flex-direction: column;
  gap: 0.6rem;
  background: var(--card-2, #131c31);
  border: 1px solid rgba(148, 163, 184, 0.14);
  border-radius: 12px;
  padding: 0.85rem 1rem;
}

.mc-fixture-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 0.75rem;
  flex-wrap: wrap;
}

.mc-matchup {
  display: flex;
  align-items: center;
  gap: 0.5rem;
  flex-wrap: wrap;
  font-weight: 700;
  font-size: 1rem;
}

.mc-vs-pill {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  padding: 0.1rem 0.45rem;
  border-radius: 999px;
  font-size: 0.68rem;
  font-weight: 800;
  letter-spacing: 0.08em;
  text-transform: uppercase;
  background: rgba(245, 158, 11, 0.14);
  border: 1px solid rgba(245, 158, 11, 0.35);
  color: #fcd34d;
}

.mc-meta-row {
  display: flex;
  align-items: center;
  gap: 0.45rem;
  flex-wrap: wrap;
  font-size: 0.82rem;
  color: var(--muted, #94a3b8);
}

.mc-meta-chip {
  display: inline-flex;
  align-items: center;
  gap: 0.25rem;
  padding: 0.15rem 0.5rem;
  border-radius: 6px;
  background: rgba(15, 23, 42, 0.65);
  border: 1px solid rgba(148, 163, 184, 0.12);
}

/* ── Standings & Leaderboards ─────────────────────────────────────────────── */
.mc-qual-row td:first-child {
  border-left: 3px solid var(--green-2, #22c55e);
}

.mc-nrr-pos {
  color: var(--green-2, #22c55e);
  font-weight: 600;
}

.mc-nrr-neg {
  color: #fca5a5;
}

.mc-cap-card {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 1rem;
  flex-wrap: wrap;
  border-radius: 14px;
  padding: 0.95rem 1.1rem;
  margin-bottom: 0.85rem;
  border: 1px solid rgba(148, 163, 184, 0.18);
  background: var(--card, #0c1220);
}

.mc-cap-card.orange {
  background: radial-gradient(120% 140% at 0% 0%, rgba(249, 115, 22, 0.18) 0%, var(--card, #0c1220) 60%);
  border-color: rgba(249, 115, 22, 0.4);
}

.mc-cap-card.purple {
  background: radial-gradient(120% 140% at 0% 0%, rgba(168, 85, 247, 0.18) 0%, var(--card, #0c1220) 60%);
  border-color: rgba(168, 85, 247, 0.4);
}

.mc-cap-card.gold {
  background: radial-gradient(120% 140% at 0% 0%, rgba(251, 191, 36, 0.18) 0%, var(--card, #0c1220) 60%);
  border-color: rgba(251, 191, 36, 0.45);
}

.mc-cap-stat {
  font-family: var(--font-display, 'Barlow Condensed', 'Inter', system-ui, sans-serif);
  font-size: 2.1rem;
  font-weight: 800;
  line-height: 1;
  font-variant-numeric: tabular-nums;
}

/* ── Viewer Hub & Exports ─────────────────────────────────────────────────── */
.mc-viewer-hero {
  text-align: center;
  background:
    radial-gradient(120% 120% at 50% -20%, rgba(34, 211, 238, 0.18) 0%, transparent 60%),
    radial-gradient(90% 110% at 15% 110%, rgba(16, 185, 129, 0.14) 0%, transparent 60%),
    var(--card, rgba(12, 18, 32, 0.78));
  backdrop-filter: blur(16px);
  -webkit-backdrop-filter: blur(16px);
  border: 1px solid rgba(56, 189, 248, 0.26);
  border-top: 2px solid var(--cyan, #22d3ee);
  border-radius: 20px;
  padding: 1.8rem 1.35rem;
  margin-top: 1.25rem;
  box-shadow: 0 18px 44px rgba(0, 0, 0, 0.52), 0 0 32px rgba(34, 211, 238, 0.08);
  animation: card-reveal 340ms cubic-bezier(0.22, 1, 0.36, 1) backwards;
}

.mc-stat-grid {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(150px, 1fr));
  gap: 0.65rem;
}

.mc-stat-card {
  background: var(--card-2, rgba(19, 28, 49, 0.84));
  border: 1px solid rgba(148, 163, 184, 0.16);
  border-radius: 12px;
  padding: 0.75rem 0.9rem;
  transition: transform 180ms cubic-bezier(0.22, 1, 0.36, 1), border-color 180ms ease;
}
.mc-stat-card:hover {
  transform: translateY(-2px);
  border-color: rgba(34, 211, 238, 0.32);
}

.mc-stat-label {
  display: block;
  font-size: 0.72rem;
  font-weight: 700;
  letter-spacing: 0.06em;
  text-transform: uppercase;
  color: var(--muted, #94a3b8);
  margin-bottom: 0.25rem;
}

.mc-stat-value {
  font-size: 1.05rem;
  font-weight: 700;
  color: var(--ink, #f8fafc);
  font-variant-numeric: tabular-nums;
}

.mc-hub-grid {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(170px, 1fr));
  gap: 0.6rem;
  margin-bottom: 1rem;
}

.mc-hub-link {
  display: flex;
  flex-direction: column;
  gap: 0.2rem;
  padding: 0.9rem 1rem;
  border-radius: 14px;
  background: var(--card, rgba(12, 18, 32, 0.76));
  backdrop-filter: blur(12px);
  border: 1px solid rgba(148, 163, 184, 0.18);
  text-decoration: none;
  color: var(--ink, #f8fafc);
  transition: transform 180ms cubic-bezier(0.22, 1, 0.36, 1), border-color 180ms ease, background-color 180ms ease, box-shadow 180ms ease;
}

.mc-hub-link:hover {
  transform: translateY(-2px);
  border-color: var(--cyan, #22d3ee);
  background: var(--card-2, rgba(19, 28, 49, 0.88));
  box-shadow: 0 10px 24px rgba(0, 0, 0, 0.4), 0 0 18px rgba(34, 211, 238, 0.12);
}

.mc-hub-link strong {
  color: var(--green-2, #22c55e);
  font-size: 0.95rem;
}

.mc-hub-link span {
  font-size: 0.8rem;
  color: var(--muted, #94a3b8);
}

.mc-export-grid {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(220px, 1fr));
  gap: 0.75rem;
}

.mc-export-card {
  display: flex;
  flex-direction: column;
  justify-content: space-between;
  gap: 0.75rem;
  background: var(--card-2, #131c31);
  border: 1px solid rgba(148, 163, 184, 0.16);
  border-radius: 12px;
  padding: 0.95rem;
}

.mc-format-badge {
  display: inline-flex;
  align-items: center;
  padding: 0.15rem 0.45rem;
  border-radius: 6px;
  font-family: var(--font-mono, 'JetBrains Mono', ui-monospace, monospace);
  font-size: 0.7rem;
  font-weight: 700;
  background: rgba(34, 197, 94, 0.14);
  border: 1px solid rgba(34, 197, 94, 0.35);
  color: #86efac;
}

.mc-format-badge.xlsx {
  background: rgba(245, 158, 11, 0.14);
  border-color: rgba(245, 158, 11, 0.35);
  color: #fcd34d;
}

/* ── Tournament Champions Wall ────────────────────────────────────────────── */
.mc-champions-wall {
  position: relative;
  overflow: hidden;
  background:
    radial-gradient(120% 140% at 10% -10%, rgba(251, 191, 36, 0.24) 0%, transparent 58%),
    radial-gradient(90% 120% at 95% 10%, rgba(34, 211, 238, 0.16) 0%, transparent 55%),
    linear-gradient(180deg, rgba(24, 35, 60, 0.9) 0%, rgba(12, 18, 32, 0.88) 100%);
  backdrop-filter: blur(18px);
  -webkit-backdrop-filter: blur(18px);
  border: 1px solid rgba(251, 191, 36, 0.42);
  border-top: 2px solid var(--amber, #fbbf24);
  border-radius: 18px;
  padding: 1.25rem 1.35rem;
  margin-bottom: 1rem;
  box-shadow: 0 16px 40px rgba(0, 0, 0, 0.52), 0 0 32px rgba(251, 191, 36, 0.12);
  animation: card-reveal 340ms cubic-bezier(0.22, 1, 0.36, 1) backwards;
}

.mc-champions-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 0.75rem;
  flex-wrap: wrap;
  margin-bottom: 0.85rem;
}

.mc-champions-crown {
  display: inline-flex;
  align-items: center;
  gap: 0.4rem;
  padding: 0.22rem 0.65rem;
  border-radius: 999px;
  font-size: 0.72rem;
  font-weight: 800;
  letter-spacing: 0.1em;
  text-transform: uppercase;
  background: rgba(251, 191, 36, 0.16);
  border: 1px solid rgba(251, 191, 36, 0.45);
  color: #fde68a;
}

.mc-champions-body {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 1rem;
  flex-wrap: wrap;
}

.mc-champions-winner {
  display: flex;
  align-items: center;
  gap: 0.9rem;
  min-width: 0;
}

.mc-champions-name {
  font-family: var(--font-display, 'Barlow Condensed', 'Inter', system-ui, sans-serif);
  font-size: 1.9rem;
  font-weight: 800;
  line-height: 1.05;
  color: var(--ink, #f8fafc);
  margin: 0;
}

.mc-champions-result {
  margin: 0.25rem 0 0;
  font-size: 0.9rem;
  color: var(--muted, #94a3b8);
}

.mc-champions-runnerup {
  display: flex;
  flex-direction: column;
  align-items: flex-end;
  gap: 0.2rem;
  padding: 0.55rem 0.85rem;
  border-radius: 12px;
  background: rgba(15, 23, 42, 0.65);
  border: 1px solid rgba(148, 163, 184, 0.18);
}

@media (max-width: 560px) {
  .mc-champions-runnerup {
    align-items: flex-start;
    width: 100%;
  }
}

/* ── Ball-by-Ball Momentum Sparkline ──────────────────────────────────────── */
.mc-sparkline-card {
  background:
    radial-gradient(100% 120% at 90% 0%, rgba(34, 211, 238, 0.1) 0%, transparent 55%),
    var(--card, #0c1220);
  border: 1px solid rgba(56, 189, 248, 0.22);
  border-radius: 16px;
  padding: 1rem 1.15rem;
  margin-bottom: 0.9rem;
  animation: card-reveal 320ms cubic-bezier(0.22, 1, 0.36, 1) backwards;
}

.mc-sparkline-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 0.75rem;
  flex-wrap: wrap;
  margin-bottom: 0.75rem;
}

.mc-sparkline-legend {
  display: flex;
  align-items: center;
  gap: 0.85rem;
  flex-wrap: wrap;
  font-size: 0.8rem;
  color: var(--muted, #94a3b8);
}

.mc-legend-item {
  display: inline-flex;
  align-items: center;
  gap: 0.38rem;
  font-variant-numeric: tabular-nums;
}

.mc-legend-dot {
  width: 9px;
  height: 9px;
  border-radius: 999px;
  display: inline-block;
}

.mc-legend-dot.inn1 {
  background: #22d3ee;
  box-shadow: 0 0 8px rgba(34, 211, 238, 0.65);
}

.mc-legend-dot.inn2 {
  background: #22c55e;
  box-shadow: 0 0 8px rgba(34, 197, 94, 0.65);
}

.mc-legend-dot.wicket {
  background: #ef4444;
  box-shadow: 0 0 8px rgba(239, 68, 68, 0.65);
}

.mc-sparkline-svg {
  width: 100%;
  height: auto;
  display: block;
  overflow: visible;
}

.mc-sparkline-path {
  fill: none;
  stroke-width: 2.5;
  stroke-linecap: round;
  stroke-linejoin: round;
  stroke-dasharray: 100;
  stroke-dashoffset: 100;
  will-change: stroke-dashoffset;
  animation: mc-draw-line 950ms cubic-bezier(0.22, 1, 0.36, 1) forwards;
}

.mc-sparkline-path.inn2 {
  animation-delay: 140ms;
}

.mc-sparkline-area {
  opacity: 0;
  will-change: opacity;
  animation: mc-fade-in 650ms ease 250ms forwards;
}

.mc-sparkline-wicket {
  opacity: 0;
  will-change: opacity;
  animation: mc-fade-in 380ms ease 520ms forwards;
}

@keyframes mc-draw-line {
  to {
    stroke-dashoffset: 0;
  }
}

@keyframes mc-fade-in {
  to {
    opacity: 1;
  }
}

@media (prefers-reduced-motion: reduce) {
  .mc-sparkline-path {
    stroke-dashoffset: 0;
    animation: none;
  }
  .mc-sparkline-area,
  .mc-sparkline-wicket {
    opacity: 1;
    animation: none;
  }
}

/* ── Split Innings Tabs & Cards ───────────────────────────────────────────── */
.mc-tab-bar {
  display: inline-flex;
  align-items: center;
  gap: 0.35rem;
  padding: 0.3rem;
  border-radius: 12px;
  background: rgba(12, 18, 32, 0.85);
  border: 1px solid rgba(148, 163, 184, 0.18);
  margin-bottom: 0.9rem;
  flex-wrap: wrap;
}

.mc-tab-btn {
  appearance: none;
  border: 1px solid transparent;
  background: transparent;
  color: var(--muted, #94a3b8);
  font-size: 0.84rem;
  font-weight: 700;
  padding: 0.42rem 0.85rem;
  border-radius: 9px;
  cursor: pointer;
  transition: background-color 140ms ease, color 140ms ease, border-color 140ms ease;
}

.mc-tab-btn:hover:not(:disabled) {
  color: var(--ink, #f8fafc);
  background: rgba(30, 41, 59, 0.65);
}

.mc-tab-btn.active {
  background: linear-gradient(180deg, rgba(34, 211, 238, 0.18) 0%, rgba(16, 185, 129, 0.14) 100%);
  border-color: rgba(34, 211, 238, 0.45);
  color: var(--ink, #f8fafc);
  box-shadow: 0 2px 10px rgba(34, 211, 238, 0.12);
}

.mc-tab-btn:disabled {
  opacity: 0.45;
  cursor: not-allowed;
}

.mc-innings-card {
  background:
    radial-gradient(90% 100% at 100% 0%, rgba(34, 211, 238, 0.08) 0%, transparent 55%),
    var(--card, #0c1220);
  border: 1px solid rgba(148, 163, 184, 0.18);
  border-radius: 16px;
  padding: 1rem 1.15rem;
  margin-bottom: 0.9rem;
}

.mc-innings-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 0.65rem;
  flex-wrap: wrap;
  padding-bottom: 0.7rem;
  margin-bottom: 0.85rem;
  border-bottom: 1px solid rgba(148, 163, 184, 0.14);
}

.mc-innings-title {
  margin: 0;
  font-family: var(--font-display, 'Barlow Condensed', 'Inter', system-ui, sans-serif);
  font-size: 1.25rem;
  font-weight: 800;
  color: var(--ink, #f8fafc);
}

.mc-innings-subhead {
  margin: 0.95rem 0 0.45rem;
  font-size: 0.78rem;
  font-weight: 800;
  letter-spacing: 0.08em;
  text-transform: uppercase;
  color: var(--muted, #94a3b8);
}

.mc-innings-subhead:first-of-type {
  margin-top: 0;
}

/* ── Playoff Bracket Tree ─────────────────────────────────────────────────── */
.mc-bracket {
  position: relative;
  overflow-x: auto;
  padding: 0.35rem 0.1rem 0.5rem;
}

.mc-bracket-grid {
  display: grid;
  gap: 1.5rem;
  align-items: stretch;
  min-width: 0;
}

.mc-bracket-grid.cols-1 {
  grid-template-columns: minmax(260px, 420px);
}

.mc-bracket-grid.cols-2 {
  grid-template-columns: repeat(2, minmax(250px, 1fr));
}

.mc-bracket-grid.cols-3 {
  grid-template-columns: repeat(3, minmax(240px, 1fr));
}

@media (max-width: 820px) {
  .mc-bracket-grid.cols-2,
  .mc-bracket-grid.cols-3 {
    grid-template-columns: 1fr;
    gap: 1rem;
  }
}

.mc-bracket-col {
  display: flex;
  flex-direction: column;
  gap: 0.85rem;
  position: relative;
}

.mc-bracket-col-title {
  font-size: 0.72rem;
  font-weight: 800;
  letter-spacing: 0.11em;
  text-transform: uppercase;
  color: var(--amber, #fbbf24);
  margin: 0;
}

.mc-bracket-col-nodes {
  display: flex;
  flex-direction: column;
  justify-content: space-around;
  gap: 0.85rem;
  flex: 1;
}

.mc-bracket-node {
  position: relative;
  display: flex;
  flex-direction: column;
  gap: 0.55rem;
  padding: 0.85rem 0.95rem;
  border-radius: 14px;
  background:
    radial-gradient(120% 120% at 0% 0%, rgba(34, 211, 238, 0.08) 0%, transparent 60%),
    linear-gradient(180deg, rgba(24, 35, 60, 0.86) 0%, rgba(12, 18, 32, 0.9) 100%);
  backdrop-filter: blur(14px);
  -webkit-backdrop-filter: blur(14px);
  border: 1px solid rgba(148, 163, 184, 0.2);
  box-shadow: 0 10px 24px rgba(0, 0, 0, 0.36);
}

.mc-bracket-node.is-final {
  border-color: rgba(251, 191, 36, 0.42);
  background:
    radial-gradient(120% 120% at 10% 0%, rgba(251, 191, 36, 0.14) 0%, transparent 58%),
    linear-gradient(180deg, rgba(24, 35, 60, 0.9) 0%, rgba(12, 18, 32, 0.92) 100%);
}

.mc-bracket-node.is-live {
  border-color: rgba(34, 211, 238, 0.5);
  box-shadow: 0 10px 28px rgba(0, 0, 0, 0.42), 0 0 18px rgba(34, 211, 238, 0.12);
}

@media (min-width: 821px) {
  .mc-bracket-grid.cols-2 .mc-bracket-col:not(:last-child) .mc-bracket-node::after,
  .mc-bracket-grid.cols-3 .mc-bracket-col:not(:last-child) .mc-bracket-node::after {
    content: '';
    position: absolute;
    top: 50%;
    right: -1.5rem;
    width: 1.5rem;
    height: 1px;
    background: linear-gradient(90deg, rgba(56, 189, 248, 0.45), rgba(148, 163, 184, 0.22));
    pointer-events: none;
  }

  .mc-bracket-grid.cols-2 .mc-bracket-col:not(:first-child) .mc-bracket-node::before,
  .mc-bracket-grid.cols-3 .mc-bracket-col:not(:first-child) .mc-bracket-node::before {
    content: '';
    position: absolute;
    top: 50%;
    left: -0.75rem;
    width: 0.75rem;
    height: 1px;
    background: rgba(56, 189, 248, 0.35);
    pointer-events: none;
  }
}

.mc-bracket-node-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 0.5rem;
  flex-wrap: wrap;
}

.mc-bracket-slot {
  display: inline-flex;
  align-items: center;
  padding: 0.15rem 0.55rem;
  border-radius: 999px;
  font-size: 0.7rem;
  font-weight: 800;
  letter-spacing: 0.08em;
  text-transform: uppercase;
  background: rgba(56, 189, 248, 0.14);
  border: 1px solid rgba(56, 189, 248, 0.35);
  color: #bae6fd;
}

.mc-bracket-node.is-final .mc-bracket-slot {
  background: rgba(251, 191, 36, 0.16);
  border-color: rgba(251, 191, 36, 0.45);
  color: #fde68a;
}

.mc-bracket-teams {
  display: flex;
  flex-direction: column;
  gap: 0.38rem;
}

.mc-bracket-team {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 0.5rem;
  padding: 0.42rem 0.55rem;
  border-radius: 10px;
  background: rgba(15, 23, 42, 0.62);
  border: 1px solid rgba(148, 163, 184, 0.12);
}

.mc-bracket-team.is-winner {
  background: rgba(16, 185, 129, 0.14);
  border-color: rgba(34, 197, 94, 0.45);
}

.mc-bracket-team-left {
  display: flex;
  align-items: center;
  gap: 0.5rem;
  min-width: 0;
}

.mc-bracket-team-name {
  font-size: 0.9rem;
  font-weight: 700;
  color: var(--ink, #f8fafc);
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.mc-bracket-team-name.is-tbd {
  color: var(--muted, #94a3b8);
  font-style: italic;
  font-weight: 500;
}

.mc-bracket-win-tag {
  font-size: 0.68rem;
  font-weight: 800;
  letter-spacing: 0.06em;
  text-transform: uppercase;
  color: #86efac;
  flex-shrink: 0;
}

.mc-bracket-meta {
  display: flex;
  align-items: center;
  gap: 0.4rem;
  flex-wrap: wrap;
}

.mc-bracket-actions {
  display: flex;
  align-items: center;
  gap: 0.4rem;
  flex-wrap: wrap;
  padding-top: 0.3rem;
  border-top: 1px solid rgba(148, 163, 184, 0.12);
}

@media (max-width: 640px) {
  .mc-stat-grid {
    grid-template-columns: repeat(2, minmax(0, 1fr));
    gap: 0.45rem;
  }

  .mc-stat-card {
    padding: 0.58rem 0.68rem;
  }

  .mc-stat-value {
    font-size: 1.05rem;
  }

  .mc-hub-grid {
    grid-template-columns: repeat(2, minmax(0, 1fr));
    gap: 0.5rem;
    margin-bottom: 0.85rem;
  }

  .mc-hub-link {
    padding: 0.68rem 0.75rem;
  }

  .mc-hub-link strong {
    font-size: 0.9rem;
  }

  .mc-hub-link span {
    font-size: 0.74rem;
  }
}
```

<!-- FILE: web/src/features/scoring/offlineBallQueue.test.ts -->
### `web/src/features/scoring/offlineBallQueue.test.ts`
```ts
import { describe, expect, it } from 'vitest';
import { ApiError, type MatchScoringView } from '../../api';
import {
  enqueueOfflineBall,
  flushOfflineQueue,
  isNetworkFailure,
  readOfflineQueue,
  writeOfflineQueue,
  type QueuedBall,
  type StorageLike,
} from './offlineBallQueue';

function memoryStorage(): StorageLike {
  const map = new Map<string, string>();
  return {
    getItem: (k) => map.get(k) ?? null,
    setItem: (k, v) => { map.set(k, v); },
    removeItem: (k) => { map.delete(k); },
  };
}

function ball(key: string, ballNumber: number): QueuedBall {
  return {
    idempotencyKey: key,
    body: { ballNumber, control: 'ONE', runs: 1 },
    queuedAt: '2026-12-17T10:00:00.000Z',
  };
}

function mockView(version: number): MatchScoringView {
  return { version } as unknown as MatchScoringView;
}

describe('offlineBallQueue', () => {
  it('enqueues and reads balls per match base path', () => {
    const storage = memoryStorage();
    const base = '/api/v1/scorer/matches/m1/scoring';

    expect(readOfflineQueue(base, storage)).toEqual([]);
    enqueueOfflineBall(base, ball('k1', 1), storage);
    enqueueOfflineBall(base, ball('k2', 2), storage);

    const items = readOfflineQueue(base, storage);
    expect(items).toHaveLength(2);
    expect(items.map((x) => x.idempotencyKey)).toEqual(['k1', 'k2']);

    writeOfflineQueue(base, [], storage);
    expect(readOfflineQueue(base, storage)).toEqual([]);
  });

  it('distinguishes network failures from server ApiError responses', () => {
    expect(isNetworkFailure(new TypeError('Failed to fetch'))).toBe(true);
    expect(isNetworkFailure(new ApiError(422, 'INVALID_BALL', 'Bad ball'))).toBe(false);
    expect(isNetworkFailure(new ApiError(409, 'STALE', 'Stale version'))).toBe(false);
  });

  it('flushes queued balls in FIFO order and chains If-Match versions', async () => {
    const storage = memoryStorage();
    const base = '/api/v1/scorer/matches/m1/scoring';
    enqueueOfflineBall(base, ball('k1', 1), storage);
    enqueueOfflineBall(base, ball('k2', 2), storage);

    const calls: Array<{ key: string; version: number | undefined }> = [];
    const result = await flushOfflineQueue(
      base,
      10,
      async (item, version) => {
        calls.push({ key: item.idempotencyKey, version });
        return mockView((version ?? 0) + 1);
      },
      storage,
    );

    expect(calls).toEqual([
      { key: 'k1', version: 10 },
      { key: 'k2', version: 11 },
    ]);
    expect(result.flushedCount).toBe(2);
    expect(result.remaining).toEqual([]);
    expect(result.latestView?.version).toBe(12);
    expect(readOfflineQueue(base, storage)).toEqual([]);
  });

  it('preserves remaining items if a flush fails mid-way', async () => {
    const storage = memoryStorage();
    const base = '/api/v1/scorer/matches/m1/scoring';
    enqueueOfflineBall(base, ball('k1', 1), storage);
    enqueueOfflineBall(base, ball('k2', 2), storage);

    const result = await flushOfflineQueue(
      base,
      5,
      async (item) => {
        if (item.idempotencyKey === 'k2') {
          throw new TypeError('Failed to fetch');
        }
        return mockView(6);
      },
      storage,
    );

    expect(result.flushedCount).toBe(1);
    expect(result.remaining.map((x) => x.idempotencyKey)).toEqual(['k2']);
    expect(result.latestView?.version).toBe(6);
    expect(readOfflineQueue(base, storage).map((x) => x.idempotencyKey)).toEqual(['k2']);
  });
});
```

<!-- FILE: web/src/features/scoring/offlineBallQueue.ts -->
### `web/src/features/scoring/offlineBallQueue.ts`
```ts
import { ApiError, type MatchScoringView } from '../../api';

export interface QueuedBall {
  idempotencyKey: string;
  body: Record<string, unknown>;
  queuedAt: string;
}

export interface StorageLike {
  getItem(key: string): string | null;
  setItem(key: string, value: string): void;
  removeItem(key: string): void;
}

const defaultStorage = (): StorageLike | null =>
  typeof window !== 'undefined' && window.localStorage ? window.localStorage : null;

export function queueStorageKey(base: string): string {
  return `bolibazz:offline-balls:${base}`;
}

export function readOfflineQueue(base: string, storage: StorageLike | null = defaultStorage()): QueuedBall[] {
  if (!storage) return [];
  try {
    const raw = storage.getItem(queueStorageKey(base));
    if (!raw) return [];
    const parsed = JSON.parse(raw);
    return Array.isArray(parsed) ? (parsed as QueuedBall[]) : [];
  } catch {
    return [];
  }
}

export function writeOfflineQueue(
  base: string,
  items: QueuedBall[],
  storage: StorageLike | null = defaultStorage(),
): void {
  if (!storage) return;
  const key = queueStorageKey(base);
  if (items.length === 0) {
    storage.removeItem(key);
  } else {
    storage.setItem(key, JSON.stringify(items));
  }
}

export function enqueueOfflineBall(
  base: string,
  item: QueuedBall,
  storage: StorageLike | null = defaultStorage(),
): QueuedBall[] {
  const next = [...readOfflineQueue(base, storage), item];
  writeOfflineQueue(base, next, storage);
  return next;
}

export function isNetworkFailure(err: unknown): boolean {
  if (err instanceof ApiError) return false;
  return err instanceof TypeError || (err instanceof Error && /network|fetch|offline/i.test(err.message));
}

export interface FlushResult {
  flushedCount: number;
  remaining: QueuedBall[];
  latestView?: MatchScoringView;
  error?: string;
}

/**
 * Flushes queued balls in FIFO order using each item's original Idempotency-Key
 * and chaining the latest server version into If-Match.
 */
export async function flushOfflineQueue(
  base: string,
  initialVersion: number | undefined,
  sender: (item: QueuedBall, version: number | undefined) => Promise<MatchScoringView>,
  storage: StorageLike | null = defaultStorage(),
): Promise<FlushResult> {
  const queue = readOfflineQueue(base, storage);
  if (queue.length === 0) {
    return { flushedCount: 0, remaining: [] };
  }

  let version = initialVersion;
  let latestView: MatchScoringView | undefined;
  let flushedCount = 0;

  for (let i = 0; i < queue.length; i++) {
    const item = queue[i];
    try {
      latestView = await sender(item, version);
      version = latestView.version;
      flushedCount += 1;
      writeOfflineQueue(base, queue.slice(i + 1), storage);
    } catch (err) {
      const remaining = queue.slice(i);
      const message = err instanceof ApiError
        ? err.message
        : 'Still offline — queued balls will sync when connection returns.';
      return { flushedCount, remaining, latestView, error: message };
    }
  }

  return { flushedCount, remaining: [], latestView };
}
```

<!-- FILE: web/src/features/scoring/shared.test.ts -->
### `web/src/features/scoring/shared.test.ts`
```ts
import { describe, expect, it } from 'vitest';
import { inningsLabel, oversDisplay } from './shared';

describe('scoring shared helpers', () => {
  it('formats legal balls as cricket overs', () => {
    expect(oversDisplay(0)).toBe('0.0');
    expect(oversDisplay(5)).toBe('0.5');
    expect(oversDisplay(6)).toBe('1.0');
    expect(oversDisplay(14)).toBe('2.2');
  });

  it('formats innings labels including Super Overs', () => {
    expect(inningsLabel('1')).toBe('Innings 1');
    expect(inningsLabel('2')).toBe('Innings 2');
    expect(inningsLabel('SO2')).toBe('Super Over 2 (1st)');
    expect(inningsLabel('SO2B')).toBe('Super Over 2 (2nd)');
    expect(inningsLabel(null)).toBeNull();
  });
});
```

<!-- FILE: web/src/features/scoring/shared.ts -->
### `web/src/features/scoring/shared.ts`
```ts
/** Shared bits for the module-5 screens (S27-S30), LLD §B.6. */

export const CONTROL_LABEL: Record<string, string> = {
  ONE: '1D', TWO: '2D', DOT: 'Dot', BOX_OUT: 'Box Out', NO_BALL: 'No-ball', WIDE: 'Wide', WICKET: 'Wicket',
  RUNS: 'Runs (no zone)',
};

export const CONTROLS = ['ONE', 'TWO', 'DOT', 'BOX_OUT', 'NO_BALL', 'WIDE', 'WICKET', 'RUNS'] as const;

export const DISMISSAL_LABEL: Record<string, string> = {
  BOX_OUT: 'Box out', RUN_OUT: 'Run out', STUMPED_WIDE: 'Stumped (off a wide)',
};

export const MATCH_STATUS_LABEL: Record<string, string> = {
  SCHEDULED: 'Scheduled', LINEUPS_SET: 'Lineups set', LIVE: 'Live', SUSPENDED: 'Suspended',
  INNINGS2_SUSPENDED: 'Innings 2 suspended (innings 1 under correction)', AWAITING_CONFIRMATION: 'Awaiting organizer confirmation',
  RETURNED: 'Returned for correction', OFFICIAL: 'Official', UNDER_CORRECTION: 'Under correction',
  SUPER_OVER: 'Super Over', WALKOVER: 'Walkover', ABANDONED_BOTH_ABSENT: 'Abandoned (both absent)',
};

export const CLASSIFICATION_LABEL: Record<string, string> = {
  NO_DOWNSTREAM_EFFECT: 'No effect on later balls', INNINGS_RESTORED: 'Innings restored',
  LATER_BALLS_NOW_INVALID: 'Later balls are now invalid', BOWLER_NOW_ILLEGAL: 'The over’s bowler is now illegal',
};

/** Matches ScoringViewService.nextOverNumber for the C-69 repeat-bowler confirmation prompt. */
export function nextOverNumber(
  deliveries: { overNumber: number; ballInOver: number; isLegal: boolean; voided?: boolean }[],
): number {
  const active = deliveries.filter((d) => !d.voided);
  if (active.length === 0) return 1;
  const last = active[active.length - 1];
  return last.isLegal && last.ballInOver >= 6 ? last.overNumber + 1 : last.overNumber;
}

export function inningsLabel(innings: string | null | undefined): string | null {
  if (!innings) return null;
  if (innings === '1') return 'Innings 1';
  if (innings === '2') return 'Innings 2';
  if (innings.startsWith('SO')) {
    const round = innings.match(/\d+/)?.[0] ?? '1';
    return innings.endsWith('B') ? `Super Over ${round} (2nd)` : `Super Over ${round} (1st)`;
  }
  return `Innings ${innings}`;
}

export function oversDisplay(legalBalls: number, ballsPerOver = 6): string {
  return `${Math.floor(legalBalls / ballsPerOver)}.${legalBalls % ballsPerOver}`;
}
```
