import { useState } from 'react';
import { Modal } from '../../shared/ui/Modal';

export function OfflineScoringNotice({ online, count, notice, syncing, onSync, onDiscard }: {
  online: boolean; count: number; notice: string | null; syncing: boolean;
  onSync: () => void; onDiscard: () => void;
}) {
  const [confirm, setConfirm] = useState(false);
  if (online && count === 0 && !notice) return null;
  return <>
    <div className={`alert ${!online || count > 0 ? 'warn' : 'ok'}`} role="status">
      {!online && <strong>Offline mode - </strong>}
      {count > 0 && <p>{count} ball{count === 1 ? '' : 's'} not saved yet. Scoring is paused until synchronization completes.</p>}
      {notice && <p>{notice}</p>}
      {count > 0 && <div className="row">
        <button type="button" onClick={onSync} disabled={syncing || !online}>{syncing ? 'Syncing…' : 'Sync now'}</button>
        <button type="button" className="secondary" disabled={syncing} onClick={() => setConfirm(true)}>Discard queue</button>
      </div>}
    </div>
    {confirm && <Modal title="Discard unsaved deliveries?" busy={syncing} onClose={() => setConfirm(false)}>
      <h2>Discard unsaved deliveries?</h2>
      <p>This removes {count} unsaved ball{count === 1 ? '' : 's'} from this device. Check the server scorecard before entering them again: a lost response may mean a delivery was already saved.</p>
      <div className="btn-row">
        <button type="button" autoFocus className="secondary" onClick={() => setConfirm(false)}>Keep deliveries</button>
        <button type="button" className="danger" disabled={syncing} onClick={() => { onDiscard(); setConfirm(false); }}>Discard unsaved deliveries</button>
      </div>
    </Modal>}
  </>;
}
