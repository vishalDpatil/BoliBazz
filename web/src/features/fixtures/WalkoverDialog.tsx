import { useState } from 'react';
import { ApiError, api, type MatchView } from '../../api';

/** Walkover dialog, part of S24. Present team or both-absent, with a reason (BR-INT-05/06). LLD §B.6. */
export function WalkoverDialog({ tid, match, onDone, onCancel }: {
  tid: string; match: MatchView; onDone: (m: MatchView) => void; onCancel: () => void;
}) {
  const [presentTeamId, setPresentTeamId] = useState<string | 'BOTH_ABSENT'>(match.homeTeam?.teamId ?? 'BOTH_ABSENT');
  const [reason, setReason] = useState('');
  const [error, setError] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);

  async function confirm() {
    setBusy(true); setError(null);
    try {
      const m = await api<MatchView>(`/api/v1/tournaments/${tid}/fixtures/${match.id}/walkover`, {
        method: 'POST',
        body: { presentTeamId: presentTeamId === 'BOTH_ABSENT' ? null : presentTeamId, reason: reason || null },
        headers: { 'If-Match': String(match.version) },
      });
      onDone(m);
    } catch (e) {
      setError(e instanceof ApiError ? e.message : 'Something went wrong. Please try again.');
    } finally {
      setBusy(false);
    }
  }

  const teamOptions = [match.homeTeam, match.awayTeam].filter((t): t is NonNullable<typeof t> => t != null);

  return (
    <div className="card" role="dialog" aria-label="Record a walkover" style={{ borderColor: 'var(--amber, #f59e0b)' }}>
      <div className="row spread" style={{ marginBottom: '0.7rem' }}>
        <div>
          <p className="mc-eyebrow" style={{ margin: 0 }}>Fixture Resolution</p>
          <h3 style={{ margin: 0 }}>Record a walkover</h3>
        </div>
        <button className="secondary sm" onClick={onCancel}>Cancel</button>
      </div>
      {error && <div className="alert error" role="alert">{error}</div>}
      {teamOptions.length < 2 ? (
        <p className="muted">Both teams must be known before recording a walkover.</p>
      ) : (
        <>
          <div className="field">
            <label htmlFor="wo-present">Which team is present?</label>
            <select id="wo-present" value={presentTeamId} onChange={(e) => setPresentTeamId(e.target.value)}>
              {teamOptions.map((t) => <option key={t.teamId} value={t.teamId}>{t.name}</option>)}
              <option value="BOTH_ABSENT">Both teams absent</option>
            </select>
          </div>
          <div className="field">
            <label htmlFor="wo-reason">Reason</label>
            <input id="wo-reason" value={reason} onChange={(e) => setReason(e.target.value)} placeholder="Optional" />
          </div>
          <div className="row">
            <button onClick={confirm} disabled={busy}>Confirm walkover</button>
            <button className="secondary" onClick={onCancel} disabled={busy}>Cancel</button>
          </div>
        </>
      )}
    </div>
  );
}
