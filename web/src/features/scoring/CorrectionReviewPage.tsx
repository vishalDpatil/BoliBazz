import { useState } from 'react';
import { useQuery, useQueryClient } from '@tanstack/react-query';
import { Link, useParams } from 'react-router-dom';
import { ApiError, api, type CorrectionRequestView, type MatchScoringView, type MatchView } from '../../api';
import { QueryErrorNotice } from '../../shared/ui/components';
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
  const roster = useQuery({
    queryKey: ['roster', base],
    queryFn: () => api<Array<{ squadMemberId: string; name: string; teamId: string }>>(`${base}/roster`),
    enabled: Boolean(tid && matchId),
  });
  const fixtures = useQuery({
    queryKey: ['fixtures', tid],
    queryFn: () => api<MatchView[]>(`/api/v1/tournaments/${tid}/fixtures`),
    enabled: Boolean(tid),
  });
  const currentFixture = fixtures.data?.find((f) => f.id === matchId);
  const competingTeams = [currentFixture?.homeTeam, currentFixture?.awayTeam]
    .filter((t): t is NonNullable<typeof t> => Boolean(t?.teamId && t?.name));

  const [error, setError] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);
  const [voidPrompt, setVoidPrompt] = useState<{ correctionId: string; classification?: string } | null>(null);
  const [reopenReason, setReopenReason] = useState('');
  const [returnReason, setReturnReason] = useState('');
  const [newWinnerTeamId, setNewWinnerTeamId] = useState('');
  const [momPick, setMomPick] = useState<string | null>(null);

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

  /** C-79: sets or clears (null) the organizer's Man of the Match override. */
  async function saveManOfTheMatch(squadMemberId: string | null) {
    setBusy(true); setError(null);
    const version = scoring.data?.version;
    const headers = version != null ? { 'If-Match': String(version) } : undefined;
    try {
      const v = await api<MatchScoringView>(`${base}/man-of-the-match`, {
        method: 'PUT', body: { squadMemberId }, headers,
      });
      setView(v);
      setMomPick(null);
    } catch (e) {
      setError(e instanceof ApiError ? e.message : 'Something went wrong. Please try again.');
    } finally {
      setBusy(false);
    }
  }

  if (!scoring.data) {
    if (scoring.error) return <QueryErrorNotice error={scoring.error} fallback="Could not load the scorecard." retry={scoring.refetch} />;
    return <p className="muted">Loading…</p>;
  }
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

      {(match.status === 'AWAITING_CONFIRMATION' || match.status === 'OFFICIAL') && (
        <div className="card">
          <h3 style={{ marginTop: 0 }}>Man of the Match</h3>
          <p className="muted" style={{ marginTop: 0 }}>
            {match.manOfTheMatchOverrideId
              ? 'Organizer override is active. Clear it to return to automatic MVP selection.'
              : 'Currently auto-selected by highest MVP points (runs + wickets + dots). Choose a player below to override.'}
          </p>
          <div className="row">
            <select
              aria-label="Man of the Match"
              value={momPick ?? match.manOfTheMatchOverrideId ?? ''}
              onChange={(e) => setMomPick(e.target.value)}
            >
              <option value="">Auto (highest MVP points)</option>
              {(roster.data ?? []).map((p) => (
                <option key={p.squadMemberId} value={p.squadMemberId}>{p.name}</option>
              ))}
            </select>
            <button
              onClick={() => {
                const chosen = momPick ?? match.manOfTheMatchOverrideId ?? '';
                saveManOfTheMatch(chosen === '' ? null : chosen);
              }}
              disabled={busy}
            >
              Save Man of the Match
            </button>
            {match.manOfTheMatchOverrideId && (
              <button className="secondary" onClick={() => saveManOfTheMatch(null)} disabled={busy}>
                Reset to auto
              </button>
            )}
          </div>
        </div>
      )}

      {match.status === 'UNDER_CORRECTION' && !correction && (
        <div className="card">
          <h3 style={{ marginTop: 0 }}>Replace the winner (bracket match)</h3>
          <div className="row">
            <select
              aria-label="New winner"
              value={newWinnerTeamId}
              onChange={(e) => setNewWinnerTeamId(e.target.value)}
            >
              <option value="">Select winning team…</option>
              {competingTeams.map((t) => (
                <option key={t.teamId} value={t.teamId}>{t.name}</option>
              ))}
            </select>
            <button onClick={replaceWinner} disabled={busy || !newWinnerTeamId}>Replace winner</button>
          </div>
        </div>
      )}
    </div>
  );
}
