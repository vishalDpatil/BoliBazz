import { useState } from 'react';
import { useQuery, useQueryClient } from '@tanstack/react-query';
import { useParams } from 'react-router-dom';
import { api, upload, type Applicant, type BulkApproveResult, type PoolStatus, type PriceGroup, type TournamentDetail } from '../../api';
import { copyText } from '../../shared/copyText';
import { ROLE_LABEL } from '../../shared/labels';
import { useAction } from '../../shared/useAction';
import { QueryErrorNotice } from '../../shared/ui/components';
import { Modal } from '../../shared/ui/Modal';
import { ReplacementList, RefundsLedger } from './ApplicantLedgers';
import { ApplicantRow } from './ApplicantRow';
import { STATUSES, STATUS_LABEL } from './shared';

const STANDARD_JERSEY_SIZES = Array.from({ length: 21 }, (_, i) => String(24 + i * 2));

type ImportRowError = { row: number; name: string; message: string };
type ImportApplicantsResult = { importedCount: number; skippedCount: number; errors: ImportRowError[] };

/** S13-S17: organizer applicant pipeline (list, approval, edit, close, refunds). LLD 07 §6-7. */
export function ApplicantsPage() {
  const { tid } = useParams();
  const qc = useQueryClient();
  const [filter, setFilter] = useState('');
  const [roleFilter, setRoleFilter] = useState('');
  const [search, setSearch] = useState('');
  const [expanded, setExpanded] = useState<string | null>(null);
  const [bulkNotice, setBulkNotice] = useState<string | null>(null);
  const [copyError, setCopyError] = useState<string | null>(null);
  const [copiedCsv, setCopiedCsv] = useState(false);
  const [showAddForm, setShowAddForm] = useState(false);
  const [newName, setNewName] = useState('');
  const [newPhone, setNewPhone] = useState('');
  const [newBatting, setNewBatting] = useState(true);
  const [newBowling, setNewBowling] = useState(false);
  const [newJerseySize, setNewJerseySize] = useState('38');
  const [newPhoto, setNewPhoto] = useState<File | null>(null);
  const [importResult, setImportResult] = useState<ImportApplicantsResult | null>(null);
  const [confirmRemoveAll, setConfirmRemoveAll] = useState(false);
  const { busy: bulkBusy, error: bulkError, run: runBulk } = useAction();
  const { busy: addBusy, error: addError, run: runAdd } = useAction();
  const { busy: importBusy, error: importError, run: runImport } = useAction();
  const { busy: removeAllBusy, error: removeAllError, run: runRemoveAll } = useAction();

  const tournament = useQuery({ queryKey: ['tournament', tid], queryFn: () => api<TournamentDetail>(`/api/v1/tournaments/${tid}`) });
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
  const canRemoveAll = !tournament.data?.milestones?.auctionStartedAt && tournament.data?.status !== 'ARCHIVED';
  const jerseyCounts = applicants.data.reduce<Record<string, number>>((acc, a) => {
    const size = a.jerseySize ?? '38';
    acc[size] = (acc[size] ?? 0) + 1;
    return acc;
  }, {});

  const handleRemoveAll = () => {
    setBulkNotice(null);
    runRemoveAll(
      () => api<{ removedCount: number }>(`/api/v1/tournaments/${tid}/applicants`, { method: 'DELETE' }),
      (r) => {
        setConfirmRemoveAll(false);
        setExpanded(null);
        setBulkNotice(`Removed ${r.removedCount} player${r.removedCount === 1 ? '' : 's'}.`);
        qc.invalidateQueries({ queryKey: ['applicants', tid] });
        qc.invalidateQueries({ queryKey: ['pool', tid] });
        qc.invalidateQueries({ queryKey: ['replacement-list', tid] });
        qc.invalidateQueries({ queryKey: ['refunds', tid] });
      },
    );
  };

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
      const role = a.approvedRole ?? (a.declaredBatting && a.declaredBowling ? 'ALL_ROUNDER' : a.declaredBatting ? 'BATSMAN' : a.declaredBowling ? 'BOWLER' : 'FIELDER');
      return `"${a.name.replace(/"/g, '""')}",${a.status},${role},${a.jerseySize ?? '38'}`;
    });
    const ok = await copyText([header, ...rows].join('\n'));
    if (!ok) {
      setCopyError('Could not copy jersey sizes to clipboard.');
      return;
    }
    setCopyError(null);
    setCopiedCsv(true);
    setTimeout(() => setCopiedCsv(false), 2000);
  };

  const handleAddPlayer = (e: React.FormEvent) => {
    e.preventDefault();
    setBulkNotice(null);
    runAdd(
      async () => {
        const created = await api<Applicant>(`/api/v1/tournaments/${tid}/applicants`, {
          method: 'POST',
          body: {
            name: newName,
            phone: newPhone,
            declaredBatting: newBatting,
            declaredBowling: newBowling,
            jerseySize: newJerseySize,
          },
        });
        if (newPhoto) {
          await upload<Applicant>(`/api/v1/tournaments/${tid}/applicants/${created.id}/photo`, newPhoto);
        }
        return created;
      },
      (created) => {
        setBulkNotice(`Registered ${created.name}.`);
        setNewName('');
        setNewPhone('');
        setNewBatting(true);
        setNewBowling(false);
        setNewJerseySize('38');
        setNewPhoto(null);
        setShowAddForm(false);
        qc.invalidateQueries({ queryKey: ['applicants', tid] });
        qc.invalidateQueries({ queryKey: ['pool', tid] });
      },
    );
  };

  const handleImportExcel = (file: File) => {
    setBulkNotice(null);
    setImportResult(null);
    runImport(
      () => upload<ImportApplicantsResult>(`/api/v1/tournaments/${tid}/applicants/import`, file, 'POST'),
      (res) => {
        setImportResult(res);
        setBulkNotice(`Imported ${res.importedCount} player${res.importedCount === 1 ? '' : 's'}${res.skippedCount > 0 ? `, skipped ${res.skippedCount}` : ''}. Expand any row to add their photo.`);
        qc.invalidateQueries({ queryKey: ['applicants', tid] });
        qc.invalidateQueries({ queryKey: ['pool', tid] });
      },
    );
  };

  return (
    <div className="screen applicants-screen">
      <div className="page-header row spread" style={{ alignItems: 'flex-end', flexWrap: 'wrap', gap: '0.75rem' }}>
        <div>
          <div className="eyebrow">Player Pipeline</div>
          <h1 style={{ marginBottom: 0 }}>Applicants</h1>
        </div>
        <div className="btn-row" style={{ flexWrap: 'wrap' }}>
          <button className="secondary sm" onClick={() => setShowAddForm((v) => !v)}>
            {showAddForm ? 'Close form' : '+ Register Player'}
          </button>
          <a className="button secondary sm" href={`/api/v1/tournaments/${tid}/applicants/import-template`} download="players-template.xlsx">
            Excel Template
          </a>
          <label className="button secondary sm" style={{ margin: 0, fontWeight: 700 }}>
            {importBusy ? 'Importing…' : 'Upload Excel'}
            <input
              type="file"
              accept=".xlsx,application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
              className="sr-only"
              disabled={importBusy}
              onChange={(e) => {
                const f = e.target.files?.[0];
                e.target.value = '';
                if (f) handleImportExcel(f);
              }}
            />
          </label>
          <button className="secondary sm" onClick={copyJerseyCsv} disabled={applicants.data.length === 0}>
            {copiedCsv ? '✓ Copied Jersey CSV' : 'Copy Jersey CSV'}
          </button>
          <button onClick={handleBulkApprove} disabled={bulkBusy || pendingCount === 0}>
            {bulkBusy ? 'Approving…' : `Verify & Approve All${pendingCount > 0 ? ` (${pendingCount})` : ''}`}
          </button>
          {canRemoveAll && applicants.data.length > 0 && (
            <button type="button" className="danger sm" onClick={() => setConfirmRemoveAll(true)} disabled={removeAllBusy}>
              Remove all players
            </button>
          )}
        </div>
      </div>

      {(bulkError || importError || copyError || removeAllError) && (
        <div className="alert error" role="alert">{bulkError || importError || copyError || removeAllError}</div>
      )}
      {bulkNotice && <p className="tick">✓ {bulkNotice}</p>}

      {confirmRemoveAll && (
        <Modal
          title="Remove all players?"
          busy={removeAllBusy}
          onClose={() => setConfirmRemoveAll(false)}
        >
          <div className="modal-card">
            <h2>Remove all players?</h2>
            <p className="muted">
              This will permanently remove all registered players, their uploaded photos, any refund records, and any pre-auction captain or Chitthi draw assignments for this tournament.
              You can only do this before the auction starts.
            </p>
            <div className="btn-row" style={{ justifyContent: 'flex-end', marginTop: '1rem' }}>
              <button type="button" className="secondary sm" disabled={removeAllBusy} onClick={() => setConfirmRemoveAll(false)}>
                Cancel
              </button>
              <button type="button" className="danger sm" disabled={removeAllBusy} onClick={handleRemoveAll}>
                {removeAllBusy ? 'Removing…' : 'Remove all players'}
              </button>
            </div>
          </div>
        </Modal>
      )}

      {importResult && importResult.errors.length > 0 && (
        <div className="alert warn" role="status" style={{ marginBottom: '0.85rem' }}>
          <p style={{ margin: '0 0 0.35rem', fontWeight: 600 }}>Some rows were skipped:</p>
          <ul style={{ margin: 0, paddingLeft: '1.25rem', fontSize: '0.88rem' }}>
            {importResult.errors.map((err, i) => (
              <li key={i}>Row {err.row}{err.name ? ` (${err.name})` : ''}: {err.message}</li>
            ))}
          </ul>
        </div>
      )}

      {showAddForm && (
        <form className="card card-elevated" onSubmit={handleAddPlayer} style={{ marginBottom: '1rem' }}>
          <h2 style={{ marginTop: 0, fontSize: '1.05rem' }}>Register a Player</h2>
          {addError && <div className="alert error" role="alert">{addError}</div>}
          <div className="grid2">
            <div className="field">
              <label htmlFor="add-player-name">Name</label>
              <input id="add-player-name" value={newName} onChange={(e) => setNewName(e.target.value)} required placeholder="Player full name" />
            </div>
            <div className="field">
              <label htmlFor="add-player-phone">Phone</label>
              <input id="add-player-phone" value={newPhone} onChange={(e) => setNewPhone(e.target.value)} required placeholder="10-digit phone number" />
            </div>
          </div>
          <div className="grid2">
            <div className="field">
              <label htmlFor="add-player-jersey">Jersey size</label>
              <select id="add-player-jersey" value={newJerseySize} onChange={(e) => setNewJerseySize(e.target.value)}>
                {STANDARD_JERSEY_SIZES.map((s) => <option key={s} value={s}>{s}</option>)}
              </select>
            </div>
            <div className="field">
              <label htmlFor="add-player-photo">Photo (optional)</label>
              <input
                id="add-player-photo"
                type="file"
                accept="image/jpeg,image/png,image/webp"
                onChange={(e) => setNewPhoto(e.target.files?.[0] ?? null)}
              />
            </div>
          </div>
          <div className="row spread" style={{ alignItems: 'center', flexWrap: 'wrap', gap: '0.75rem' }}>
            <div className="row" style={{ gap: '1rem' }}>
              <label className="row" style={{ fontWeight: 500, marginBottom: 0 }}>
                <input type="checkbox" style={{ width: 'auto', minHeight: 'auto' }} checked={newBatting} onChange={(e) => setNewBatting(e.target.checked)} /> Batting
              </label>
              <label className="row" style={{ fontWeight: 500, marginBottom: 0 }}>
                <input type="checkbox" style={{ width: 'auto', minHeight: 'auto' }} checked={newBowling} onChange={(e) => setNewBowling(e.target.checked)} /> Bowling
              </label>
            </div>
            <div className="btn-row">
              <button type="button" className="secondary sm" onClick={() => setShowAddForm(false)}>Cancel</button>
              <button type="submit" className="sm" disabled={addBusy}>
                {addBusy ? 'Registering…' : 'Register Player'}
              </button>
            </div>
          </div>
        </form>
      )}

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

      <div className="field" style={{ marginBottom: '0.65rem' }}>
        <label htmlFor="applicant-search" className="sr-only">Search players</label>
        <div className="row" style={{ gap: '0.5rem' }}>
          <input
            id="applicant-search"
            type="search"
            placeholder="Search by name, phone, role, or jersey size…"
            value={search}
            onChange={(e) => setSearch(e.target.value)}
            style={{ flex: 1 }}
          />
          {search && (
            <button type="button" className="secondary sm" onClick={() => setSearch('')}>
              Clear
            </button>
          )}
        </div>
      </div>

      <nav className="tabs applicant-filters" aria-label="Filter by status">
        <button className={filter === '' ? 'active' : ''} onClick={() => setFilter('')}>All</button>
        {STATUSES.map((s) => (
          <button key={s} className={filter === s ? 'active' : ''} onClick={() => setFilter(s)}>{STATUS_LABEL[s]}</button>
        ))}
      </nav>

      <nav className="tabs applicant-filters" aria-label="Filter by role" style={{ marginTop: '0.45rem' }}>
        <button className={roleFilter === '' ? 'active' : ''} onClick={() => setRoleFilter('')}>All roles</button>
        {(['BATSMAN', 'BOWLER', 'ALL_ROUNDER', 'FIELDER'] as const).map((r) => (
          <button key={r} className={roleFilter === r ? 'active' : ''} onClick={() => setRoleFilter(r)}>
            {ROLE_LABEL[r] ?? r}
          </button>
        ))}
      </nav>

      {(() => {
        const q = search.trim().toLowerCase();
        const filtered = applicants.data.filter((a) => {
          const role = a.approvedRole ?? (a.declaredBatting && a.declaredBowling ? 'ALL_ROUNDER' : a.declaredBatting ? 'BATSMAN' : a.declaredBowling ? 'BOWLER' : 'FIELDER');
          if (roleFilter && role !== roleFilter) return false;
          if (!q) return true;
          const roleText = (ROLE_LABEL[role] ?? role).toLowerCase();
          return (
            a.name.toLowerCase().includes(q)
            || a.phone.toLowerCase().includes(q)
            || roleText.includes(q)
            || (a.jerseySize ?? '').toLowerCase().includes(q)
          );
        });
        return (
          <>
            {q && (
              <p className="muted" style={{ margin: '0.5rem 0 0', fontSize: '0.85rem' }}>
                Showing {filtered.length} of {applicants.data.length} players
              </p>
            )}
            {filtered.length === 0 && (
              <div className="empty-state">
                {q ? `No applicants match "${search.trim()}".` : 'No applicants in this view yet.'}
              </div>
            )}
            <ul className="teamlist applicant-list">
              {filtered.map((a) => (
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
          </>
        );
      })()}

      <ReplacementList tid={tid!} />
      <RefundsLedger tid={tid!} />
    </div>
  );
}
