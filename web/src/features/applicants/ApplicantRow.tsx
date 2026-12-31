import { useState } from 'react';
import { useQueryClient } from '@tanstack/react-query';
import { api, upload, type AlreadyRecorded, type Applicant, type PriceGroup } from '../../api';
import { ROLE_LABEL } from '../../shared/labels';
import { useAction } from '../../shared/useAction';
import { STATUS_LABEL, eligibleRoles } from './shared';

export function ApplicantRow({ tid, applicant, groups, expanded, onToggle }: {
  tid: string; applicant: Applicant; groups: PriceGroup[]; expanded: boolean; onToggle: () => void;
}) {
  const qc = useQueryClient();
  const a = applicant;
  const { busy, error, run: runRaw } = useAction();
  const [notice, setNotice] = useState<string | null>(null);
  const [name, setName] = useState(a.name);
  const [phone, setPhone] = useState(a.phone);
  const [declaredBatting, setDeclaredBatting] = useState(a.declaredBatting);
  const [declaredBowling, setDeclaredBowling] = useState(a.declaredBowling);
  const [role, setRole] = useState(a.approvedRole || eligibleRoles(a)[0]);
  const [priceGroupId, setPriceGroupId] = useState(a.priceGroupId ?? '');
  const [closeReason, setCloseReason] = useState('');
  const [refundAmount, setRefundAmount] = useState('');
  const [addingGroup, setAddingGroup] = useState(false);
  const [newGroupName, setNewGroupName] = useState('');
  const [newGroupPrice, setNewGroupPrice] = useState('');

  const refresh = () => {
    qc.invalidateQueries({ queryKey: ['applicants', tid] });
    qc.invalidateQueries({ queryKey: ['pool', tid] });
    qc.invalidateQueries({ queryKey: ['refunds', tid] });
    qc.invalidateQueries({ queryKey: ['replacement-list', tid] });
  };

  function run<T>(fn: () => Promise<T>, onOk?: (r: T) => void) {
    setNotice(null);
    return runRaw(fn, (r) => {
      onOk?.(r);
      refresh();
    });
  }

  const path = (suffix = '') => `/api/v1/tournaments/${tid}/applicants/${a.id}${suffix}`;

  const saveEdit = () => run(() => api<Applicant>(path(), {
    method: 'PATCH', body: { name, phone, declaredBatting, declaredBowling }, headers: { 'If-Match': String(a.version) },
  }), () => setNotice('Saved.'));

  const verifyPayment = () => run(
    () => api<AlreadyRecorded>(path('/verify-payment'), { method: 'POST' }),
    (r) => setNotice(r.alreadyRecorded ? 'Payment was already verified.' : 'Payment verified.'),
  );

  const approve = () => run(() => api<Applicant>(path('/approve'), {
    method: 'POST', body: { role, priceGroupId: priceGroupId || null },
  }), () => setNotice('Approved.'));

  const savePriceGroup = () => run(() => api<Applicant>(path('/price-group'), {
    method: 'PATCH', body: { priceGroupId: priceGroupId || null }, headers: { 'If-Match': String(a.version) },
  }), () => setNotice('Price group updated.'));

  const createInlinePriceGroup = () => run(
    () => api<PriceGroup>(`/api/v1/tournaments/${tid}/price-groups`, {
      method: 'POST',
      body: { name: newGroupName.trim(), price: Number(newGroupPrice) },
    }),
    (created) => {
      qc.invalidateQueries({ queryKey: ['price-groups', tid] });
      setPriceGroupId(created.id);
      setAddingGroup(false);
      setNewGroupName('');
      setNewGroupPrice('');
      setNotice(`Price group "${created.name}" (${created.price}) added and selected.`);
    },
  );

  const reject = () => run(
    () => api<AlreadyRecorded>(path('/reject'), { method: 'POST', body: { reason: closeReason || null } }),
    (r) => setNotice(r.alreadyRecorded ? 'Already rejected.' : 'Rejected.'),
  );

  const closeWithRefund = (action: 'release' | 'withdraw') => run(
    () => api<AlreadyRecorded>(path(`/${action}`), {
      method: 'POST',
      body: { reason: closeReason || null, refundAmount: refundAmount === '' ? null : Number(refundAmount) },
    }),
    (r) => setNotice(r.alreadyRecorded ? `Already ${action === 'release' ? 'released' : 'withdrawn'}.`
      : action === 'release' ? 'Released, refund recorded.' : 'Withdrawn, refund recorded.'),
  );

  const uploadPhoto = (file: File) => run(() => upload<Applicant>(path('/photo'), file), () => setNotice('Photo updated.'));
  const removePhoto = () => run(() => api<Applicant>(path('/photo'), { method: 'DELETE' }), () => setNotice('Photo removed.'));

  const dirty = name !== a.name || phone !== a.phone || declaredBatting !== a.declaredBatting || declaredBowling !== a.declaredBowling;
  const closed = ['REJECTED', 'RELEASED', 'WITHDRAWN'].includes(a.status);
  const pillKind = a.status === 'APPROVED' ? 'ok' : closed ? 'bad' : 'warn';

  return (
    <li
      className="card"
      style={{
        flexWrap: 'wrap',
        alignItems: 'center',
        padding: '0.85rem 1rem',
        marginBottom: '0.7rem',
        gap: '0.75rem',
      }}
    >
      <button className="secondary sm" style={{ minWidth: 36, padding: 0 }} onClick={onToggle} aria-expanded={expanded}>
        {expanded ? '−' : '+'}
      </button>
      {a.photoUrl ? <img src={a.photoUrl} alt="" width={44} height={44} className="badge" />
                 : <span className="badge" aria-hidden>{a.name.charAt(0).toUpperCase()}</span>}
      <div className="flex-1" style={{ minWidth: 0 }}>
        <strong style={{ fontSize: '1.02rem', overflowWrap: 'anywhere' }}>{a.name}</strong>
        <p className="muted" style={{ margin: '0.1rem 0 0', fontSize: '0.85rem' }}>
          {[a.declaredBatting && 'Batting', a.declaredBowling && 'Bowling'].filter(Boolean).join(' + ') || 'Fielding'}
          {a.approvedRole && ` · Approved as ${ROLE_LABEL[a.approvedRole] ?? a.approvedRole}`}
          {` · Jersey: ${a.jerseySize ?? '38'}`}
        </p>
      </div>
      <div className="applicant-row-meta">
        <span className="status-pill" style={{ fontSize: '0.78rem' }} title="Jersey size">
          {a.jerseySize ?? 'M'}
        </span>
        <span className={`status-pill ${pillKind}`} aria-hidden={false}>{STATUS_LABEL[a.status] ?? a.status}</span>
      </div>

      {expanded && (
        <div
          className="card card-elevated"
          style={{ width: '100%', marginTop: '0.4rem', marginBottom: 0, borderColor: 'var(--line)' }}
        >
          {error && <div className="alert error" role="alert">{error}</div>}
          {notice && <p className="tick" style={{ marginTop: 0 }}>✓ {notice}</p>}

          <div className="grid2">
            <div className="field">
              <label htmlFor={`name-${a.id}`}>Name</label>
              <input id={`name-${a.id}`} value={name} onChange={(e) => setName(e.target.value)} disabled={closed} />
            </div>
            <div className="field">
              <label htmlFor={`phone-${a.id}`}>Phone</label>
              <input id={`phone-${a.id}`} value={phone} onChange={(e) => setPhone(e.target.value)} disabled={closed} />
            </div>
          </div>

          <div className="row spread" style={{ marginBottom: '0.85rem' }}>
            <div className="row" style={{ gap: '1rem' }}>
              <label className="row" style={{ fontWeight: 500, marginBottom: 0 }}>
                <input type="checkbox" style={{ width: 'auto', minHeight: 'auto' }} checked={declaredBatting} disabled={closed}
                       onChange={(e) => setDeclaredBatting(e.target.checked)} /> Batting
              </label>
              <label className="row" style={{ fontWeight: 500, marginBottom: 0 }}>
                <input type="checkbox" style={{ width: 'auto', minHeight: 'auto' }} checked={declaredBowling} disabled={closed}
                       onChange={(e) => setDeclaredBowling(e.target.checked)} /> Bowling
              </label>
            </div>
            <button className="sm" onClick={saveEdit} disabled={busy || !dirty || closed}>Save</button>
          </div>

          <div className="btn-row" style={{ marginBottom: '0.9rem' }}>
            <label className="button secondary sm" style={{ margin: 0, fontWeight: 500 }}>
              {a.photoUrl ? 'Change photo' : 'Add photo'}
              <input type="file" accept="image/jpeg,image/png,image/webp" className="sr-only"
                     onChange={(e) => { const f = e.target.files?.[0]; e.target.value = ''; if (f) uploadPhoto(f); }} />
            </label>
            {a.photoUrl && <button className="secondary sm" onClick={removePhoto} disabled={busy}>Remove photo</button>}
          </div>

          {a.status === 'SUBMITTED' && (
            <div className="alert warn">
              <p style={{ marginTop: 0 }}>Payment not yet verified. The player cannot be approved until payment is verified.</p>
              <button onClick={verifyPayment} disabled={busy}>Mark payment verified</button>
            </div>
          )}

          {a.status === 'PAYMENT_VERIFIED' && (
            <div className="card" style={{ background: 'var(--card)', marginBottom: '0.8rem' }}>
              <div className="grid2">
                <div className="field">
                  <label htmlFor={`role-${a.id}`}>Approve as</label>
                  <select id={`role-${a.id}`} value={role} onChange={(e) => setRole(e.target.value)}>
                    {eligibleRoles(a).map((r) => <option key={r} value={r}>{ROLE_LABEL[r]}</option>)}
                  </select>
                </div>
                <div className="field">
                  <div className="row spread" style={{ marginBottom: '0.25rem' }}>
                    <label htmlFor={`pg-${a.id}`} style={{ marginBottom: 0 }}>Base price / Price group</label>
                    <button type="button" className="secondary sm" style={{ padding: '0.15rem 0.5rem', fontSize: '0.78rem' }}
                            onClick={() => setAddingGroup(!addingGroup)}>
                      {addingGroup ? 'Cancel' : '+ New base price'}
                    </button>
                  </div>
                  <select id={`pg-${a.id}`} value={priceGroupId} onChange={(e) => setPriceGroupId(e.target.value)}>
                    <option value="">Default base price</option>
                    {groups.map((g) => <option key={g.id} value={g.id}>{g.name} ({g.price})</option>)}
                  </select>
                </div>
              </div>
              {addingGroup && (
                <div className="row" style={{ gap: '0.5rem', marginBottom: '0.75rem', alignItems: 'flex-end', flexWrap: 'wrap' }}>
                  <div className="field" style={{ marginBottom: 0, flex: 1, minWidth: 130 }}>
                    <label htmlFor={`ngn-${a.id}`}>Group name</label>
                    <input id={`ngn-${a.id}`} value={newGroupName} onChange={(e) => setNewGroupName(e.target.value)} placeholder="e.g. Marquee" />
                  </div>
                  <div className="field" style={{ marginBottom: 0, width: 120 }}>
                    <label htmlFor={`ngp-${a.id}`}>Base price</label>
                    <input id={`ngp-${a.id}`} type="number" min={1} value={newGroupPrice} onChange={(e) => setNewGroupPrice(e.target.value)} placeholder="1000" />
                  </div>
                  <button type="button" className="secondary sm" disabled={busy || !newGroupName.trim() || !newGroupPrice}
                          onClick={createInlinePriceGroup}>Add &amp; select</button>
                </div>
              )}
              <button onClick={approve} disabled={busy}>Approve</button>
            </div>
          )}

          {a.status === 'APPROVED' && (
            <div className="card" style={{ background: 'var(--card)', marginBottom: '0.8rem' }}>
              <div className="row" style={{ alignItems: 'flex-end', flexWrap: 'wrap', gap: '0.5rem' }}>
                <div className="field flex-1" style={{ marginBottom: 0, minWidth: 180 }}>
                  <div className="row spread" style={{ marginBottom: '0.25rem' }}>
                    <label htmlFor={`pg2-${a.id}`} style={{ marginBottom: 0 }}>Base price / Price group</label>
                    <button type="button" className="secondary sm" style={{ padding: '0.15rem 0.5rem', fontSize: '0.78rem' }}
                            onClick={() => setAddingGroup(!addingGroup)}>
                      {addingGroup ? 'Cancel' : '+ New base price'}
                    </button>
                  </div>
                  <select id={`pg2-${a.id}`} value={priceGroupId} onChange={(e) => setPriceGroupId(e.target.value)}>
                    <option value="">Default base price</option>
                    {groups.map((g) => <option key={g.id} value={g.id}>{g.name} ({g.price})</option>)}
                  </select>
                </div>
                <button onClick={savePriceGroup} disabled={busy}>Save price group</button>
              </div>
              {addingGroup && (
                <div className="row" style={{ gap: '0.5rem', marginTop: '0.75rem', alignItems: 'flex-end', flexWrap: 'wrap' }}>
                  <div className="field" style={{ marginBottom: 0, flex: 1, minWidth: 130 }}>
                    <label htmlFor={`ngn2-${a.id}`}>Group name</label>
                    <input id={`ngn2-${a.id}`} value={newGroupName} onChange={(e) => setNewGroupName(e.target.value)} placeholder="e.g. Marquee" />
                  </div>
                  <div className="field" style={{ marginBottom: 0, width: 120 }}>
                    <label htmlFor={`ngp2-${a.id}`}>Base price</label>
                    <input id={`ngp2-${a.id}`} type="number" min={1} value={newGroupPrice} onChange={(e) => setNewGroupPrice(e.target.value)} placeholder="1000" />
                  </div>
                  <button type="button" className="secondary sm" disabled={busy || !newGroupName.trim() || !newGroupPrice}
                          onClick={createInlinePriceGroup}>Add &amp; select</button>
                </div>
              )}
              <p className="muted" style={{ margin: '0.5rem 0 0', fontSize: '0.85rem' }}>Locked once the auction starts.</p>
            </div>
          )}

          {!closed && (
            <div className="card" style={{ background: 'var(--bg)', marginBottom: 0 }}>
              <p className="muted" style={{ marginTop: 0, fontSize: '0.88rem' }}>
                Reject (unpaid, no refund), release (paid but not needed, refunded), or withdraw (approved player leaving before the auction, refunded).
              </p>
              <div className="grid2">
                <div className="field">
                  <label htmlFor={`reason-${a.id}`}>Reason</label>
                  <input id={`reason-${a.id}`} value={closeReason} onChange={(e) => setCloseReason(e.target.value)}
                         placeholder="Optional unless overriding the refund amount" />
                </div>
                <div className="field">
                  <label htmlFor={`refund-${a.id}`}>Refund override (₹)</label>
                  <input id={`refund-${a.id}`} type="number" min={0} value={refundAmount}
                         onChange={(e) => setRefundAmount(e.target.value)} placeholder="Default amount" />
                </div>
              </div>
              <div className="btn-row">
                {a.status === 'SUBMITTED' && <button className="secondary" onClick={reject} disabled={busy}>Reject</button>}
                {(a.status === 'PAYMENT_VERIFIED' || a.status === 'APPROVED') && (
                  <button className="secondary" onClick={() => closeWithRefund('release')} disabled={busy}>Release (refund)</button>
                )}
                {a.status === 'APPROVED' && (
                  <button className="secondary" onClick={() => closeWithRefund('withdraw')} disabled={busy}>Withdraw (refund)</button>
                )}
              </div>
            </div>
          )}

          {closed && (
            <p className="muted" style={{ margin: 0 }}>
              {STATUS_LABEL[a.status]}{a.closedReason ? `: ${a.closedReason}` : '.'}
            </p>
          )}
        </div>
      )}
    </li>
  );
}
