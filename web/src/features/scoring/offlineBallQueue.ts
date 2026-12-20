import { ApiError, type MatchScoringView } from '../../api';

export interface QueuedBall {
  idempotencyKey: string;
  body: Record<string, unknown>;
  queuedAt: string;
}

export interface StorageLike {
  getItem(key: string): string | null;
  setItem(key: string, value: string): void;
  removeItem(key: string): void;
}

const defaultStorage = (): StorageLike | null =>
  typeof window !== 'undefined' && window.localStorage ? window.localStorage : null;

export function queueStorageKey(base: string): string {
  return `bolibazz:offline-balls:${base}`;
}

export function readOfflineQueue(base: string, storage: StorageLike | null = defaultStorage()): QueuedBall[] {
  if (!storage) return [];
  try {
    const raw = storage.getItem(queueStorageKey(base));
    if (!raw) return [];
    const parsed = JSON.parse(raw);
    return Array.isArray(parsed) ? (parsed as QueuedBall[]) : [];
  } catch {
    return [];
  }
}

export function writeOfflineQueue(
  base: string,
  items: QueuedBall[],
  storage: StorageLike | null = defaultStorage(),
): void {
  if (!storage) return;
  const key = queueStorageKey(base);
  if (items.length === 0) {
    storage.removeItem(key);
  } else {
    storage.setItem(key, JSON.stringify(items));
  }
}

export function enqueueOfflineBall(
  base: string,
  item: QueuedBall,
  storage: StorageLike | null = defaultStorage(),
): QueuedBall[] {
  const next = [...readOfflineQueue(base, storage), item];
  writeOfflineQueue(base, next, storage);
  return next;
}

export function isNetworkFailure(err: unknown): boolean {
  if (err instanceof ApiError) return false;
  return err instanceof TypeError || (err instanceof Error && /network|fetch|offline/i.test(err.message));
}

export interface FlushResult {
  flushedCount: number;
  remaining: QueuedBall[];
  latestView?: MatchScoringView;
  error?: string;
}

/**
 * Flushes queued balls in FIFO order using each item's original Idempotency-Key
 * and chaining the latest server version into If-Match.
 */
export async function flushOfflineQueue(
  base: string,
  initialVersion: number | undefined,
  sender: (item: QueuedBall, version: number | undefined) => Promise<MatchScoringView>,
  storage: StorageLike | null = defaultStorage(),
): Promise<FlushResult> {
  const queue = readOfflineQueue(base, storage);
  if (queue.length === 0) {
    return { flushedCount: 0, remaining: [] };
  }

  let version = initialVersion;
  let latestView: MatchScoringView | undefined;
  let flushedCount = 0;

  for (let i = 0; i < queue.length; i++) {
    const item = queue[i];
    try {
      latestView = await sender(item, version);
      version = latestView.version;
      flushedCount += 1;
      writeOfflineQueue(base, queue.slice(i + 1), storage);
    } catch (err) {
      const remaining = queue.slice(i);
      const message = err instanceof ApiError
        ? err.message
        : 'Still offline — queued balls will sync when connection returns.';
      return { flushedCount, remaining, latestView, error: message };
    }
  }

  return { flushedCount, remaining: [], latestView };
}
