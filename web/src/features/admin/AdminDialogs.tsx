import { useState, type FormEvent } from 'react';
import { Modal } from '../../shared/ui/Modal';
import type { AdminTournament } from '../../api';

export interface ConfirmDialogState {
  title: string;
  message: string;
  confirmLabel: string;
  danger?: boolean;
  onConfirm: () => Promise<void>;
}

/** Accessible confirmation modal replacing native window.confirm. */
export function ConfirmActionDialog({
  dialog,
  busy,
  onCancel,
}: {
  dialog: ConfirmDialogState;
  busy: boolean;
  onCancel: () => void;
}) {


  return (
    <Modal title={dialog.title} busy={busy} onClose={onCancel} className="app-modal-plain">
      <div className="card card-elevated" style={{ width: 'min(440px, 100%)', margin: 0 }}>
        <div className="eyebrow" style={{ color: dialog.danger ? 'var(--danger)' : 'var(--gold)' }}>
          Confirm action
        </div>
        <h2 style={{ margin: '0.2rem 0 0.5rem' }}>{dialog.title}</h2>
        <p className="muted" style={{ margin: '0 0 1.1rem' }}>{dialog.message}</p>
        <div className="btn-row" style={{ justifyContent: 'flex-end' }}>
          <button autoFocus type="button" className="secondary" disabled={busy} onClick={onCancel}>
            Cancel
          </button>
          <button
            type="button"
            className={dialog.danger ? 'danger' : undefined}
            disabled={busy}
            onClick={() => void dialog.onConfirm()}
          >
            {busy ? 'Working…' : dialog.confirmLabel}
          </button>
        </div>
      </div>
    </Modal>
  );
}

/** Typed-name + reason confirmation modal replacing native window.prompt for permanent tournament delete. */
export function DeleteTournamentDialog({
  tournament,
  busy,
  onCancel,
  onConfirm,
}: {
  tournament: AdminTournament;
  busy: boolean;
  onCancel: () => void;
  onConfirm: (confirmName: string, reason: string) => Promise<void>;
}) {
  const [confirmName, setConfirmName] = useState('');
  const [reason, setReason] = useState('');


  const matchesName = confirmName.trim() === tournament.name.trim();
  const canSubmit = matchesName && reason.trim().length > 0 && !busy;

  function submit(e: FormEvent) {
    e.preventDefault();
    if (!canSubmit) return;
    void onConfirm(confirmName.trim(), reason.trim());
  }

  return (
    <Modal title={`Delete ${tournament.name}`} busy={busy} onClose={onCancel} className="app-modal-plain">
      <form className="card card-elevated" style={{ width: 'min(480px, 100%)', margin: 0 }} onSubmit={submit}>
        <div className="eyebrow" style={{ color: 'var(--danger)' }}>Permanent delete</div>
        <h2 style={{ margin: '0.2rem 0 0.5rem' }}>Delete &ldquo;{tournament.name}&rdquo;</h2>
        <p className="muted" style={{ margin: '0 0 1rem' }}>
          An export file and a full database backup are created automatically before deleting. All tournament data,
          payments, and photos will be permanently removed.
        </p>
        <div className="field">
          <label htmlFor="del-confirm-name">
            Type <strong>{tournament.name}</strong> to confirm
          </label>
          <input
            autoFocus
            id="del-confirm-name"
            value={confirmName}
            onChange={(e) => setConfirmName(e.target.value)}
            autoComplete="off"
            disabled={busy}
            required
          />
        </div>
        <div className="field">
          <label htmlFor="del-reason">Reason (kept in the audit record)</label>
          <input
            id="del-reason"
            value={reason}
            onChange={(e) => setReason(e.target.value)}
            placeholder="e.g. Duplicate test tournament"
            disabled={busy}
            required
          />
        </div>
        <div className="btn-row" style={{ justifyContent: 'flex-end' }}>
          <button type="button" className="secondary" disabled={busy} onClick={onCancel}>
            Cancel
          </button>
          <button type="submit" className="danger" disabled={!canSubmit}>
            {busy ? 'Deleting…' : 'Delete permanently'}
          </button>
        </div>
      </form>
    </Modal>
  );
}

/** Confirmation summary modal replacing native window.alert after permanent delete. */
export function DeleteResultDialog({
  result,
  onDone,
}: {
  result: { name: string; exportFile: string; backupFile: string };
  onDone: () => void;
}) {


  return (
    <Modal title="Tournament deleted" onClose={onDone} className="app-modal-plain">
      <div className="card card-elevated" style={{ width: 'min(480px, 100%)', margin: 0 }}>
        <div className="eyebrow" style={{ color: 'var(--emerald)' }}>Deleted</div>
        <h2 style={{ margin: '0.2rem 0 0.5rem' }}>&ldquo;{result.name}&rdquo; removed</h2>
        <p className="muted" style={{ margin: '0 0 0.85rem' }}>
          Safety copies were saved before deletion:
        </p>
        <div style={{ display: 'grid', gap: '0.5rem', marginBottom: '1.1rem', fontSize: '0.88rem' }}>
          <div><strong>Export:</strong> <span className="mono">{result.exportFile}</span></div>
          <div><strong>Backup:</strong> <span className="mono">{result.backupFile}</span></div>
        </div>
        <div className="btn-row" style={{ justifyContent: 'flex-end' }}>
          <button autoFocus type="button" onClick={onDone}>Done</button>
        </div>
      </div>
    </Modal>
  );
}

/** Modal form for creating a new organizer account and receiving its one-time setup link. */
export function AddOrganizerDialog({
  form,
  busy,
  error,
  onChange,
  onCancel,
  onSubmit,
}: {
  form: { username: string; displayName: string; phone: string };
  busy: boolean;
  error: string | null;
  onChange: (next: { username: string; displayName: string; phone: string }) => void;
  onCancel: () => void;
  onSubmit: (e: FormEvent) => void;
}) {
  return (
    <Modal title="Add an organizer" busy={busy} onClose={onCancel} className="app-modal-plain">
      <form className="card card-elevated" style={{ width: 'min(500px, 100%)', margin: 0 }} onSubmit={onSubmit}>
        <div className="eyebrow" style={{ color: 'var(--emerald)' }}>Grow the organizer team</div>
        <h2 style={{ margin: '0.2rem 0 0.35rem' }}>Add an organizer</h2>
        <p className="muted" style={{ margin: '0 0 1rem', fontSize: '0.9rem' }}>
          Create an account and share its one-time setup link. The link expires after 24 hours and can only be used once.
        </p>
        {error && <div className="alert error" role="alert">{error}</div>}
        <div className="grid2">
          <div className="field">
            <label htmlFor="ou">Username</label>
            <input
              autoFocus
              id="ou"
              autoCapitalize="none"
              value={form.username}
              onChange={(e) => onChange({ ...form, username: e.target.value })}
              disabled={busy}
              required
            />
          </div>
          <div className="field">
            <label htmlFor="od">Name</label>
            <input
              id="od"
              value={form.displayName}
              onChange={(e) => onChange({ ...form, displayName: e.target.value })}
              disabled={busy}
              required
            />
          </div>
        </div>
        <div className="field">
          <label htmlFor="op">Phone <span className="muted">(private, optional)</span></label>
          <input
            id="op"
            inputMode="tel"
            value={form.phone}
            onChange={(e) => onChange({ ...form, phone: e.target.value })}
            disabled={busy}
          />
        </div>
        <div className="btn-row" style={{ justifyContent: 'flex-end' }}>
          <button type="button" className="secondary" disabled={busy} onClick={onCancel}>
            Cancel
          </button>
          <button type="submit" disabled={busy}>
            {busy ? 'Creating account…' : 'Create organizer & get setup link'}
          </button>
        </div>
      </form>
    </Modal>
  );
}
