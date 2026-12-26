import { useState } from 'react';
import { useQuery, useQueryClient } from '@tanstack/react-query';
import { useParams } from 'react-router-dom';
import { api, type Applicant, type BulkApproveResult, type PoolStatus, type PriceGroup } from '../../api';
import { copyText } from '../../shared/copyText';
import { ROLE_LABEL } from '../../shared/labels';
import { useAction } from '../../shared/useAction';
import { QueryErrorNotice } from '../../shared/ui/components';
import { ReplacementList, RefundsLedger } from './ApplicantLedgers';
import { ApplicantRow } from './ApplicantRow';
import { STATUSES, STATUS_LABEL } from './shared';

const STANDARD_JERSEY_SIZES = Array.from({ length: 18 }, (_, i) => String(24 + i * 2));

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

  if (!applicants.data || !pool.data) {
    if (applicants.error) return <QueryErrorNotice error={applicants.error} fallback="Could not load applicants." retry={applicants.refetch} />;
    if (pool.error) return <QueryErrorNotice error={pool.error} fallback="Could not load the applicant pool." retry={pool.refetch} />;
    return <p className="muted">Loading applicants…</p>;
  }
  const pct = pool.data.requiredPool > 0 ? Math.min(100, Math.round((pool.data.approvedCount / pool.data.requiredPool) * 100)) : 0;

  const pendingCount = applicants.data.filter((a) => a.status === 'SUBMITTED' || a.status === 'PAYMENT_VERIFIED').length;
  const jerseyCounts = applicants.data.reduce<Record<string, number>>((acc, a) => {
    const size = a.jerseySize ?? '38';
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
      return `"${a.name.replace(/"/g, '""')}",${a.status},${role},${a.jerseySize ?? '38'}`;
    });
    const ok = await copyText([header, ...rows].join('\n'));
    if (!ok) {
      setBulkNotice('Could not copy jersey sizes to clipboard.');
      return;
    }
    setCopiedCsv(true);
    setTimeout(() => setCopiedCsv(false), 2000);
  };

  return (
    <div className="screen applicants-screen">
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
          {STANDARD_JERSEY_SIZES.filter((s) => jerseyCounts[s]).concat(
            Object.keys(jerseyCounts).filter((s) => !STANDARD_JERSEY_SIZES.includes(s)),
          ).map((size) => (
            <span key={size} className="status-pill" style={{ fontSize: '0.8rem' }}>
              {size}: {jerseyCounts[size]}
            </span>
          ))}
        </div>
      )}

      <aside className="impact applicant-pool" aria-label="Approval pool" style={{ position: 'static', borderRadius: 14, marginTop: 0, marginBottom: '1rem', padding: '1rem 1.1rem' }}>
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

      <nav className="tabs applicant-filters" aria-label="Filter by status">
        <button className={filter === '' ? 'active' : ''} onClick={() => setFilter('')}>All</button>
        {STATUSES.map((s) => (
          <button key={s} className={filter === s ? 'active' : ''} onClick={() => setFilter(s)}>{STATUS_LABEL[s]}</button>
        ))}
      </nav>

      {applicants.data.length === 0 && (
        <div className="empty-state">No applicants in this view yet.</div>
      )}
      <ul className="teamlist applicant-list">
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
