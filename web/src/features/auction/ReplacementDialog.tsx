import { useState } from 'react';
import { useQuery } from '@tanstack/react-query';
import { ApiError, api, newKey, type RulesView, type SquadReplaceResult, type SquadReplacementCandidate } from '../../api';
import { Modal } from '../../shared/ui/Modal';
import { ROLE_LABEL } from './shared';
import './auction.css';

/** S21: replacement dialog. Candidate list with allowed/blocked roles and reasons; confirm shows the
 * refund/charge amounts (BR-WDR-03: refund = the withdrawn member's sale price, charge = the default base
 * price, per SquadService.replace). LLD §B.6. */
export function ReplacementDialog({ tid, memberId, refundAmount, onDone, onCancel }: {
  tid: string; memberId: string; refundAmount: number; onDone: () => void; onCancel: () => void;
}) {
  const candidates = useQuery({
    queryKey: ['replacement-candidates', tid, memberId],
    queryFn: () => api<SquadReplacementCandidate[]>(`/api/v1/tournaments/${tid}/squads/members/${memberId}/replacement-candidates`),
  });
  // Rules carries the default base price charged for the replacement (BR-WDR-03); already fetched
  // elsewhere in the app (e.g. SetupPage). The refund is the withdrawn member's own sale price.
  const rules = useQuery({ queryKey: ['rules', tid], queryFn: () => api<RulesView>(`/api/v1/tournaments/${tid}/rules`) });
  const [picked, setPicked] = useState<{ applicantId: string; role: string } | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);

  async function confirm() {
    if (!picked) return;
    setBusy(true); setError(null);
    try {
      await api<SquadReplaceResult>(`/api/v1/tournaments/${tid}/squads/members/${memberId}/replace`, {
        method: 'POST', body: { applicantId: picked.applicantId, role: picked.role }, headers: { 'Idempotency-Key': newKey() },
      });
      onDone();
    } catch (e) {
      setError(e instanceof ApiError ? e.message : 'Something went wrong. Please try again.');
    } finally {
      setBusy(false);
    }
  }

  const basePrice = rules.data?.rules.basePrice ?? 0;

  return (
    <Modal title="Find a replacement" busy={busy} onClose={onCancel} className="app-modal-plain">
      <div className="card auction-dialog-card">
        <div className="squad-card-header">
          <h3 style={{ margin: 0 }}>Find a replacement</h3>
          <button autoFocus className="secondary sm" onClick={onCancel} disabled={busy}>Cancel</button>
        </div>
        {error && <div className="alert error" role="alert">{error}</div>}

        {picked ? (
          <div style={{ display: 'flex', flexDirection: 'column', gap: '0.85rem' }}>
            <div className="purse-summary-pills" style={{ marginBottom: 0 }}>
              <span className="purse-stat-chip highlight">
                +{refundAmount.toLocaleString('en-IN')} refunded, −{basePrice.toLocaleString('en-IN')} charged
              </span>
            </div>
            <div className="row">
              <button onClick={confirm} disabled={busy}>Confirm replacement</button>
              <button className="secondary" onClick={() => setPicked(null)} disabled={busy}>Back</button>
            </div>
          </div>
        ) : (
          <ul className="teamlist">
            {(candidates.data ?? []).map((c) => (
              <CandidateRow key={c.applicantId} candidate={c} onPick={(role) => setPicked({ applicantId: c.applicantId, role })} />
            ))}
            {candidates.data?.length === 0 && <p className="muted">No paid, eligible applicants are waiting.</p>}
          </ul>
        )}
      </div>
    </Modal>
  );
}

function CandidateRow({ candidate, onPick }: { candidate: SquadReplacementCandidate; onPick: (role: string) => void }) {
  return (
    <li>
      <div style={{ flex: 1 }}>
        <strong>{candidate.name}</strong>
        <p className="muted" style={{ margin: '0.15rem 0 0', fontSize: '0.85rem' }}>
          {candidate.allowedRoles.map((r) => ROLE_LABEL[r] ?? r).join(', ') || 'No role available'}
          {candidate.blockedRoles.length > 0 && (
            <> · {candidate.blockedRoles.map((b) => `${ROLE_LABEL[b.role] ?? b.role}: ${b.reason}`).join('; ')}</>
          )}
        </p>
      </div>
      <div className="row">
        {candidate.allowedRoles.map((r) => (
          <button key={r} className="secondary sm" onClick={() => onPick(r)}>{ROLE_LABEL[r] ?? r}</button>
        ))}
      </div>
    </li>
  );
}
