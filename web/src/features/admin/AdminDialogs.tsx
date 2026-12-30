import { useEffect, useRef, useState, type FormEvent } from 'react';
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
  const cancelRef = useRef<HTMLButtonElement>(null);

  useEffect(() => {
    cancelRef.current?.focus();
    const onKey = (e: KeyboardEvent) => {
      if (e.key === 'Escape' && !busy) onCancel();
    };
    window.addEventListener('keydown', onKey);
    return () => window.removeEventListener('keydown', onKey);
  }, [busy, onCancel]);

  return (
    <div
      className="dialog-backdrop"
      role="dialog"
      aria-modal="true"
      aria-label={dialog.title}
      onClick={(e) => {
        if (e.target === e.currentTarget && !busy) onCancel();
      }}
    >
      <div className="card card-elevated" style={{ width: 'min(440px, 100%)', margin: 0 }}>
        <div className="eyebrow" style={{ color: dialog.danger ? 'var(--red, #f87171)' : 'var(--gold)' }}>
          Confirm action
        </div>
        <h2 style={{ margin: '0.2rem 0 0.5rem' }}>{dialog.title}</h2>
        <p className="muted" style={{ margin: '0 0 1.1rem' }}>{dialog.message}</p>
        <div className="btn-row" style={{ justifyContent: 'flex-end' }}>
          <button ref={cancelRef} type="button" className="secondary" disabled={busy} onClick={onCancel}>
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
    </div>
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
  const nameRef = useRef<HTMLInputElement>(null);

  useEffect(() => {
    nameRef.current?.focus();
    const onKey = (e: KeyboardEvent) => {
      if (e.key === 'Escape' && !busy) onCancel();
    };
    window.addEventListener('keydown', onKey);
    return () => window.removeEventListener('keydown', onKey);
  }, [busy, onCancel]);

  const matchesName = confirmName.trim() === tournament.name.trim();
  const canSubmit = matchesName && reason.trim().length > 0 && !busy;

  function submit(e: FormEvent) {
    e.preventDefault();
    if (!canSubmit) return;
    void onConfirm(confirmName.trim(), reason.trim());
  }

  return (
    <div
      className="dialog-backdrop"
      role="dialog"
      aria-modal="true"
      aria-label={`Delete ${tournament.name}`}
      onClick={(e) => {
        if (e.target === e.currentTarget && !busy) onCancel();
      }}
    >
      <form className="card card-elevated" style={{ width: 'min(480px, 100%)', margin: 0 }} onSubmit={submit}>
        <div className="eyebrow" style={{ color: 'var(--red, #f87171)' }}>Permanent delete</div>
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
            ref={nameRef}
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
    </div>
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
  const doneRef = useRef<HTMLButtonElement>(null);

  useEffect(() => {
    doneRef.current?.focus();
    const onKey = (e: KeyboardEvent) => {
      if (e.key === 'Escape') onDone();
    };
    window.addEventListener('keydown', onKey);
    return () => window.removeEventListener('keydown', onKey);
  }, [onDone]);

  return (
    <div
      className="dialog-backdrop"
      role="dialog"
      aria-modal="true"
      aria-label="Tournament deleted"
      onClick={(e) => {
        if (e.target === e.currentTarget) onDone();
      }}
    >
      <div className="card card-elevated" style={{ width: 'min(480px, 100%)', margin: 0 }}>
        <div className="eyebrow" style={{ color: 'var(--green-2, #43c889)' }}>Deleted</div>
        <h2 style={{ margin: '0.2rem 0 0.5rem' }}>&ldquo;{result.name}&rdquo; removed</h2>
        <p className="muted" style={{ margin: '0 0 0.85rem' }}>
          Safety copies were saved before deletion:
        </p>
        <div style={{ display: 'grid', gap: '0.5rem', marginBottom: '1.1rem', fontSize: '0.88rem' }}>
          <div><strong>Export:</strong> <span className="mono">{result.exportFile}</span></div>
          <div><strong>Backup:</strong> <span className="mono">{result.backupFile}</span></div>
        </div>
        <div className="btn-row" style={{ justifyContent: 'flex-end' }}>
          <button ref={doneRef} type="button" onClick={onDone}>Done</button>
        </div>
      </div>
    </div>
  );
}
