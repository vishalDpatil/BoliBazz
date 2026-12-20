# Frontend source: web/src/features/applicants

Part of the BoliBazz full-source export. Each file below is exact. Recreate with `python docs/rebuild/restore_from_docs.py <folder>` or copy by hand.

| File | Lines |
|---|---|
| `web/src/features/applicants/ApplicantLedgers.tsx` | 71 |
| `web/src/features/applicants/ApplicantRow.tsx` | 290 |
| `web/src/features/applicants/ApplicantsPage.tsx` | 144 |
| `web/src/features/applicants/RegistrationFormPage.tsx` | 168 |
| `web/src/features/applicants/shared.ts` | 17 |

<!-- FILE: web/src/features/applicants/ApplicantLedgers.tsx -->
### `web/src/features/applicants/ApplicantLedgers.tsx`
```tsx
import { useQuery } from '@tanstack/react-query';
import { api, type RefundView, type ReplacementCandidate } from '../../api';
import { ROLE_LABEL } from '../../shared/labels';

export function ReplacementList({ tid }: { tid: string }) {
  const list = useQuery({
    queryKey: ['replacement-list', tid],
    queryFn: () => api<ReplacementCandidate[]>(`/api/v1/tournaments/${tid}/applicants/replacement-list`),
  });
  if (!list.data || list.data.length === 0) return null;
  return (
    <section className="card" style={{ marginTop: '1rem' }}>
      <div className="card-header">
        <h2 style={{ margin: 0 }}>Replacement candidates</h2>
        <span className="status-pill warn">{list.data.length} waiting</span>
      </div>
      <p className="muted" style={{ marginTop: 0 }}>
        Approved places are full. These paid, declared-eligible applicants are pending behind them.
      </p>
      <ul className="teamlist">
        {list.data.map((c) => (
          <li key={c.id} className="row spread">
            <strong className="flex-1">{c.name}</strong>
            <span className="status-pill">{c.eligibleRoles.map((r) => ROLE_LABEL[r] ?? r).join(', ')}</span>
          </li>
        ))}
      </ul>
    </section>
  );
}

export function RefundsLedger({ tid }: { tid: string }) {
  const refunds = useQuery({
    queryKey: ['refunds', tid],
    queryFn: () => api<RefundView[]>(`/api/v1/tournaments/${tid}/applicants/refunds`),
  });
  if (!refunds.data || refunds.data.length === 0) return null;
  const totalRefunded = refunds.data.reduce((sum, r) => sum + r.recordedAmount, 0);
  return (
    <section className="card" style={{ marginTop: '1rem' }}>
      <div className="card-header">
        <h2 style={{ margin: 0 }}>Refunds</h2>
        <span className="status-pill" style={{ fontFamily: "'JetBrains Mono', ui-monospace, monospace" }}>
          Total ₹{totalRefunded.toLocaleString('en-IN')}
        </span>
      </div>
      <div className="table-scroll">
        <table className="data-table">
          <thead>
            <tr>
              <th>Applicant</th>
              <th>Reason</th>
              <th className="num">Amount</th>
            </tr>
          </thead>
          <tbody>
            {refunds.data.map((r) => (
              <tr key={r.id}>
                <td><strong>{r.applicantName}</strong></td>
                <td className="muted">{r.reasonText || r.reasonCode}</td>
                <td className="num" style={{ fontFamily: "'JetBrains Mono', ui-monospace, monospace", fontWeight: 700 }}>
                  ₹{r.recordedAmount.toLocaleString('en-IN')}
                </td>
              </tr>
            ))}
          </tbody>
        </table>
      </div>
    </section>
  );
}
```

<!-- FILE: web/src/features/applicants/ApplicantRow.tsx -->
### `web/src/features/applicants/ApplicantRow.tsx`
```tsx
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
      <div className="flex-1" style={{ minWidth: 160 }}>
        <strong style={{ fontSize: '1.02rem' }}>{a.name}</strong>
        <p className="muted" style={{ margin: '0.1rem 0 0', fontSize: '0.85rem' }}>
          {[a.declaredBatting && 'Batting', a.declaredBowling && 'Bowling'].filter(Boolean).join(' + ')}
          {a.approvedRole && ` · Approved as ${ROLE_LABEL[a.approvedRole] ?? a.approvedRole}`}
          {` · Jersey: ${a.jerseySize ?? 'M'}`}
        </p>
      </div>
      <span className="status-pill" style={{ fontSize: '0.78rem' }} title="Jersey size">
        {a.jerseySize ?? 'M'}
      </span>
      <span className={`status-pill ${pillKind}`} aria-hidden={false}>{STATUS_LABEL[a.status] ?? a.status}</span>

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
```

<!-- FILE: web/src/features/applicants/ApplicantsPage.tsx -->
### `web/src/features/applicants/ApplicantsPage.tsx`
```tsx
import { useState } from 'react';
import { useQuery, useQueryClient } from '@tanstack/react-query';
import { useParams } from 'react-router-dom';
import { api, type Applicant, type BulkApproveResult, type PoolStatus, type PriceGroup } from '../../api';
import { ROLE_LABEL } from '../../shared/labels';
import { useAction } from '../../shared/useAction';
import { ReplacementList, RefundsLedger } from './ApplicantLedgers';
import { ApplicantRow } from './ApplicantRow';
import { STATUSES, STATUS_LABEL } from './shared';

/** S13-S17: organizer applicant pipeline (list, approval, edit, close, refunds). LLD 07 §6-7. */
export function ApplicantsPage() {
  const { tid } = useParams();
  const qc = useQueryClient();
  const [filter, setFilter] = useState('');
  const [expanded, setExpanded] = useState<string | null>(null);
  const [bulkNotice, setBulkNotice] = useState<string | null>(null);
  const [copiedCsv, setCopiedCsv] = useState(false);
  const { busy: bulkBusy, error: bulkError, run: runBulk } = useAction();

  const pool = useQuery({ queryKey: ['pool', tid], queryFn: () => api<PoolStatus>(`/api/v1/tournaments/${tid}/applicants/pool`) });
  const groups = useQuery({ queryKey: ['price-groups', tid], queryFn: () => api<PriceGroup[]>(`/api/v1/tournaments/${tid}/price-groups`) });
  const applicants = useQuery({
    queryKey: ['applicants', tid, filter],
    queryFn: () => api<Applicant[]>(`/api/v1/tournaments/${tid}/applicants${filter ? `?status=${filter}` : ''}`),
  });

  if (!applicants.data || !pool.data) return <p className="muted">Loading applicants…</p>;
  const pct = pool.data.requiredPool > 0 ? Math.min(100, Math.round((pool.data.approvedCount / pool.data.requiredPool) * 100)) : 0;

  const pendingCount = applicants.data.filter((a) => a.status === 'SUBMITTED' || a.status === 'PAYMENT_VERIFIED').length;
  const jerseyCounts = applicants.data.reduce<Record<string, number>>((acc, a) => {
    const size = a.jerseySize ?? 'M';
    acc[size] = (acc[size] ?? 0) + 1;
    return acc;
  }, {});

  const handleBulkApprove = () => {
    setBulkNotice(null);
    runBulk(
      () => api<BulkApproveResult>(`/api/v1/tournaments/${tid}/applicants/bulk-approve`, { method: 'POST' }),
      (r) => {
        setBulkNotice(`Verified ${r.verifiedCount}, approved ${r.approvedCount}${r.skippedCount > 0 ? `, skipped ${r.skippedCount} (pool limit)` : ''}.`);
        qc.invalidateQueries({ queryKey: ['applicants', tid] });
        qc.invalidateQueries({ queryKey: ['pool', tid] });
        qc.invalidateQueries({ queryKey: ['replacement-list', tid] });
      },
    );
  };

  const copyJerseyCsv = async () => {
    const header = 'Name,Status,Role,JerseySize';
    const rows = applicants.data!.map((a) => {
      const role = a.approvedRole ?? (a.declaredBatting && a.declaredBowling ? 'ALL_ROUNDER' : a.declaredBatting ? 'BATSMAN' : 'BOWLER');
      return `"${a.name.replace(/"/g, '""')}",${a.status},${role},${a.jerseySize ?? 'M'}`;
    });
    await navigator.clipboard.writeText([header, ...rows].join('\n'));
    setCopiedCsv(true);
    setTimeout(() => setCopiedCsv(false), 2000);
  };

  return (
    <div>
      <div className="page-header row spread" style={{ alignItems: 'flex-end', flexWrap: 'wrap', gap: '0.75rem' }}>
        <div>
          <div className="eyebrow">Player Pipeline</div>
          <h1 style={{ marginBottom: 0 }}>Applicants</h1>
        </div>
        <div className="btn-row">
          <button className="secondary sm" onClick={copyJerseyCsv} disabled={applicants.data.length === 0}>
            {copiedCsv ? '✓ Copied Jersey CSV' : 'Copy Jersey CSV'}
          </button>
          <button onClick={handleBulkApprove} disabled={bulkBusy || pendingCount === 0}>
            {bulkBusy ? 'Approving…' : `Verify & Approve All${pendingCount > 0 ? ` (${pendingCount})` : ''}`}
          </button>
        </div>
      </div>

      {bulkError && <div className="alert error" role="alert">{bulkError}</div>}
      {bulkNotice && <p className="tick">✓ {bulkNotice}</p>}

      {Object.keys(jerseyCounts).length > 0 && (
        <div className="row" style={{ gap: '0.5rem', flexWrap: 'wrap', marginBottom: '0.85rem' }}>
          <span className="muted" style={{ fontSize: '0.85rem' }}>Jersey summary:</span>
          {['S', 'M', 'L', 'XL'].filter((s) => jerseyCounts[s]).concat(
            Object.keys(jerseyCounts).filter((s) => !['S', 'M', 'L', 'XL'].includes(s)),
          ).map((size) => (
            <span key={size} className="status-pill" style={{ fontSize: '0.8rem' }}>
              {size}: {jerseyCounts[size]}
            </span>
          ))}
        </div>
      )}

      <aside className="impact" aria-label="Approval pool" style={{ position: 'static', borderRadius: 14, marginTop: 0, marginBottom: '1rem', padding: '1rem 1.1rem' }}>
        <div className="row spread" style={{ marginBottom: '0.5rem' }}>
          <p style={{ margin: 0 }}>
            <strong>{pool.data.approvedCount}</strong> of <strong>{pool.data.requiredPool}</strong> places filled
          </p>
          <span className="status-pill ok" style={{ fontFamily: "'JetBrains Mono', ui-monospace, monospace" }}>{pct}%</span>
        </div>
        <div style={{ height: 6, background: 'var(--card-2)', borderRadius: 999, overflow: 'hidden', marginBottom: '0.8rem' }}>
          <div style={{ width: `${pct}%`, height: '100%', background: 'var(--green-2)', transition: 'width 250ms ease' }} />
        </div>
        <dl className="stat-grid" style={{ margin: 0 }}>
          {Object.entries(pool.data.byRole).map(([role, s]) => (
            <div key={role} className="stat-card" style={{ padding: '0.6rem 0.75rem' }}>
              <dt style={{ fontSize: '0.78rem', textTransform: 'uppercase', letterSpacing: '0.05em' }}>{ROLE_LABEL[role] ?? role}</dt>
              <dd style={{ textAlign: 'left', marginTop: '0.2rem', fontWeight: 600 }}>
                {s.approved} approved <span className="muted" style={{ fontSize: '0.82rem' }}>(needs {s.min}–{s.max})</span>
              </dd>
            </div>
          ))}
        </dl>
      </aside>

      <nav className="tabs" aria-label="Filter by status">
        <button className={filter === '' ? 'active' : ''} onClick={() => setFilter('')}>All</button>
        {STATUSES.map((s) => (
          <button key={s} className={filter === s ? 'active' : ''} onClick={() => setFilter(s)}>{STATUS_LABEL[s]}</button>
        ))}
      </nav>

      {applicants.data.length === 0 && (
        <div className="empty-state">No applicants in this view yet.</div>
      )}
      <ul className="teamlist">
        {applicants.data.map((a) => (
          <ApplicantRow
            key={a.id}
            tid={tid!}
            applicant={a}
            groups={groups.data ?? []}
            expanded={expanded === a.id}
            onToggle={() => setExpanded(expanded === a.id ? null : a.id)}
          />
        ))}
      </ul>

      <ReplacementList tid={tid!} />
      <RefundsLedger tid={tid!} />
    </div>
  );
}
```

<!-- FILE: web/src/features/applicants/RegistrationFormPage.tsx -->
### `web/src/features/applicants/RegistrationFormPage.tsx`
```tsx
import { useState, type FormEvent } from 'react';
import { useQuery } from '@tanstack/react-query';
import { useParams } from 'react-router-dom';
import { ApiError, api, submitMultipart, type RegisterResult, type RegistrationInfo } from '../../api';

/** S11/S12: the public registration form (BR-REG-01, 02, 06). No sign-in; the link token is the only key. */
export function RegistrationFormPage() {
  const { token } = useParams();
  const info = useQuery({
    queryKey: ['registration', token],
    queryFn: () => api<RegistrationInfo>(`/api/v1/register/${encodeURIComponent(token ?? '')}`),
    retry: false,
  });
  const [name, setName] = useState('');
  const [phone, setPhone] = useState('');
  const [declaredBatting, setDeclaredBatting] = useState(false);
  const [declaredBowling, setDeclaredBowling] = useState(false);
  const [submittedBy, setSubmittedBy] = useState<'SELF' | 'HELPER'>('SELF');
  const [photo, setPhoto] = useState<File | null>(null);
  const [photoPreview, setPhotoPreview] = useState<string | null>(null);
  const [jerseySize, setJerseySize] = useState<'S' | 'M' | 'L' | 'XL'>('M');
  const [error, setError] = useState<string | null>(null);
  const [submitting, setSubmitting] = useState(false);
  const [result, setResult] = useState<RegisterResult | null>(null);

  if (info.error instanceof ApiError && info.error.status === 404) {
    return (
      <main className="page narrow">
        <h1>Registration</h1>
        <div className="alert error" role="alert">This registration link isn't active. Check it with the organizer.</div>
      </main>
    );
  }
  if (!info.data) return <p className="page muted">Loading…</p>;

  if (result) {
    return (
      <main className="page narrow">
        <div className="hero-banner" style={{ marginBottom: '1rem' }}>
          <div className="eyebrow">Player Registration</div>
          <h1 style={{ margin: '0.15rem 0 0' }}>{info.data.tournamentName}</h1>
        </div>
        <div className="card card-elevated">
          <p className="tick" style={{ fontSize: '1.1rem', marginTop: 0 }}>✓ {result.message}</p>
          <p className="muted" style={{ marginBottom: 0 }}>
            The organizer will confirm your payment and let you know once you're approved.
          </p>
        </div>
      </main>
    );
  }

  async function submit(e: FormEvent) {
    e.preventDefault();
    setError(null);
    if (!declaredBatting && !declaredBowling) {
      setError('Declare batting, bowling, or both.');
      return;
    }
    if (info.data!.photoRequired && !photo) {
      setError('Add a photo to submit your application.');
      return;
    }
    setSubmitting(true);
    try {
      const r = await submitMultipart<RegisterResult>(`/api/v1/register/${encodeURIComponent(token ?? '')}`, {
        name, phone, declaredBatting: String(declaredBatting), declaredBowling: String(declaredBowling), submittedBy, jerseySize,
      }, photo);
      setResult(r);
    } catch (err) {
      setError(err instanceof ApiError ? err.message : 'Could not submit. Please try again.');
    } finally {
      setSubmitting(false);
    }
  }

  return (
    <main className="page narrow">
      <div className="hero-banner" style={{ marginBottom: '1rem' }}>
        <div className="row spread" style={{ marginBottom: '0.25rem' }}>
          <div className="eyebrow">Player Registration · Active Pool</div>
          <span className="status-pill live"><span className="live-dot" aria-hidden /> Open</span>
        </div>
        <h1 style={{ margin: '0.15rem 0 0.4rem' }}>{info.data.tournamentName}</h1>
        <p className="muted" style={{ margin: 0 }}>
          Registration fee: <strong style={{ color: 'var(--gold, var(--amber))' }}>₹{info.data.registrationFeeInr.toLocaleString('en-IN')}</strong> in cash, paid to the organizer after you submit.
        </p>
      </div>
      {error && <div className="alert error" role="alert">{error}</div>}
      <form className="card card-elevated" onSubmit={submit}>
        <div className="field">
          <label htmlFor="reg-name">Player's name</label>
          <input id="reg-name" value={name} onChange={(e) => setName(e.target.value)} required minLength={2} maxLength={60} placeholder="Full name" />
        </div>
        <div className="field">
          <label htmlFor="reg-phone">Phone number</label>
          <input id="reg-phone" type="tel" value={phone} onChange={(e) => setPhone(e.target.value)} required
                 inputMode="numeric" autoComplete="tel" placeholder="10-digit mobile number" />
        </div>
        <fieldset className="field" style={{ border: '1px solid var(--line-strong)', borderRadius: 12, padding: '0.85rem 0.95rem', background: 'rgba(19, 28, 49, 0.45)' }}>
          <legend style={{ fontWeight: 700, padding: '0 0.4rem', fontSize: '0.88rem', color: 'var(--cyan)' }}>Playing Role &amp; Skills (choose at least one)</legend>
          <div className="row" style={{ gap: '0.75rem' }}>
            <label className="row" style={{
              flex: 1, fontWeight: 600, marginBottom: 0, padding: '0.55rem 0.75rem', borderRadius: 10, cursor: 'pointer',
              border: declaredBatting ? '1px solid var(--green-2)' : '1px solid var(--line)',
              background: declaredBatting ? 'var(--green-bg)' : 'var(--card-2)',
            }}>
              <input type="checkbox" style={{ width: 'auto', minHeight: 'auto' }} checked={declaredBatting}
                     onChange={(e) => setDeclaredBatting(e.target.checked)} /> Batting
            </label>
            <label className="row" style={{
              flex: 1, fontWeight: 600, marginBottom: 0, padding: '0.55rem 0.75rem', borderRadius: 10, cursor: 'pointer',
              border: declaredBowling ? '1px solid var(--cyan)' : '1px solid var(--line)',
              background: declaredBowling ? 'var(--cyan-bg)' : 'var(--card-2)',
            }}>
              <input type="checkbox" style={{ width: 'auto', minHeight: 'auto' }} checked={declaredBowling}
                     onChange={(e) => setDeclaredBowling(e.target.checked)} /> Bowling
            </label>
          </div>
          <p className="muted" style={{ fontSize: '0.8rem', margin: '0.45rem 0 0' }}>
            Role preview: <strong style={{ color: 'var(--ink)' }}>
              {declaredBatting && declaredBowling ? 'All-Rounder' : declaredBatting ? 'Batsman' : declaredBowling ? 'Bowler' : 'Select skill(s)'}
            </strong>
          </p>
        </fieldset>
        <div className="grid2">
          <div className="field">
            <label htmlFor="reg-size">Kit / Jersey size</label>
            <select id="reg-size" value={jerseySize} onChange={(e) => setJerseySize(e.target.value as 'S' | 'M' | 'L' | 'XL')}>
              <option value="S">Small (S)</option>
              <option value="M">Medium (M)</option>
              <option value="L">Large (L)</option>
              <option value="XL">Extra Large (XL)</option>
            </select>
          </div>
          <div className="field">
            <label htmlFor="reg-who">Who is filling this in?</label>
            <select id="reg-who" value={submittedBy} onChange={(e) => setSubmittedBy(e.target.value as 'SELF' | 'HELPER')}>
              <option value="SELF">The player</option>
              <option value="HELPER">A helper, on the player's behalf</option>
            </select>
          </div>
        </div>
        <div className="field">
          <label htmlFor="reg-photo">Photo{info.data.photoRequired ? '' : ' (optional)'}</label>
          <input id="reg-photo" type="file" accept="image/jpeg,image/png,image/webp" capture="environment"
                 onChange={(e) => {
                   const f = e.target.files?.[0] ?? null;
                   setPhoto(f);
                   setPhotoPreview(f ? URL.createObjectURL(f) : null);
                 }} required={info.data.photoRequired} />
          {photoPreview && (
            <div style={{ marginTop: '0.6rem', display: 'flex', alignItems: 'center', gap: '0.75rem' }}>
              <img src={photoPreview} alt="Player preview" style={{ width: 56, height: 56, borderRadius: 12, objectFit: 'cover', border: '2px solid var(--cyan)' }} />
              <span className="muted" style={{ fontSize: '0.82rem' }}>Photo ready for auction card</span>
            </div>
          )}
          <p className="muted" style={{ fontSize: '0.85rem', marginBottom: 0 }}>
            Your photo will be visible to viewers once you're approved. It stays private until then.
          </p>
        </div>
        <button type="submit" disabled={submitting} style={{ width: '100%' }}>
          {submitting ? 'Submitting…' : 'Submit application'}
        </button>
      </form>
    </main>
  );
}
```

<!-- FILE: web/src/features/applicants/shared.ts -->
### `web/src/features/applicants/shared.ts`
```ts
import type { Applicant } from '../../api';

export const STATUSES = ['SUBMITTED', 'PAYMENT_VERIFIED', 'APPROVED', 'REJECTED', 'RELEASED', 'WITHDRAWN'] as const;

export const STATUS_LABEL: Record<string, string> = {
  SUBMITTED: 'Submitted',
  PAYMENT_VERIFIED: 'Payment verified',
  APPROVED: 'Approved',
  REJECTED: 'Rejected',
  RELEASED: 'Released',
  WITHDRAWN: 'Withdrawn',
};

export function eligibleRoles(a: Pick<Applicant, 'declaredBatting' | 'declaredBowling'>): string[] {
  if (a.declaredBatting && a.declaredBowling) return ['BATSMAN', 'BOWLER', 'ALL_ROUNDER'];
  return a.declaredBatting ? ['BATSMAN'] : ['BOWLER'];
}
```
