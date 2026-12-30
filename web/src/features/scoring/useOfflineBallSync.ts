import { useCallback, useEffect, useState } from 'react';
import { api, type MatchScoringView } from '../../api';
import {
  flushOfflineQueue,
  readOfflineQueue,
  type QueuedBall,
} from './offlineBallQueue';

/**
 * Manages client-side online/offline state and the FIFO localStorage retry queue
 * for unsent scoring deliveries (C-73).
 */
export function useOfflineBallSync(
  base: string,
  version: number | undefined,
  onSynced: (latestView: MatchScoringView) => void,
) {
  const [isOnline, setIsOnline] = useState(() => (typeof navigator === 'undefined' ? true : navigator.onLine));
  const [queuedBalls, setQueuedBalls] = useState<QueuedBall[]>(() => readOfflineQueue(base));
  const [syncBusy, setSyncBusy] = useState(false);
  const [syncNotice, setSyncNotice] = useState<string | null>(null);

  const syncQueuedBalls = useCallback(async () => {
    if (syncBusy || readOfflineQueue(base).length === 0) return;
    setSyncBusy(true);
    setSyncNotice(null);
    const result = await flushOfflineQueue(base, version, (item, nextVersion) =>
      api<MatchScoringView>(`${base}/balls`, {
        method: 'POST',
        body: item.body,
        headers: {
          ...(nextVersion != null ? { 'If-Match': String(nextVersion) } : {}),
          'Idempotency-Key': item.idempotencyKey,
        },
      }));
    setQueuedBalls(result.remaining);
    if (result.latestView) {
      onSynced(result.latestView);
    }
    if (result.error) {
      setSyncNotice(result.error);
    } else if (result.flushedCount > 0) {
      setSyncNotice(`Synced ${result.flushedCount} offline ball${result.flushedCount === 1 ? '' : 's'}.`);
    }
    setSyncBusy(false);
  }, [base, onSynced, syncBusy, version]);

  useEffect(() => {
    setQueuedBalls(readOfflineQueue(base));
  }, [base]);

  useEffect(() => {
    const onOnline = () => {
      setIsOnline(true);
      void syncQueuedBalls();
    };
    const onOffline = () => setIsOnline(false);
    window.addEventListener('online', onOnline);
    window.addEventListener('offline', onOffline);
    return () => {
      window.removeEventListener('online', onOnline);
      window.removeEventListener('offline', onOffline);
    };
  }, [syncQueuedBalls]);

  return {
    isOnline,
    queuedBalls,
    setQueuedBalls,
    syncBusy,
    syncNotice,
    setSyncNotice,
    syncQueuedBalls,
  };
}
