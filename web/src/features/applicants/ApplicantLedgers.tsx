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
