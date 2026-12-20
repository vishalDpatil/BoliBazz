import { describe, expect, it } from 'vitest';
import { ApiError, type MatchScoringView } from '../../api';
import {
  enqueueOfflineBall,
  flushOfflineQueue,
  isNetworkFailure,
  readOfflineQueue,
  writeOfflineQueue,
  type QueuedBall,
  type StorageLike,
} from './offlineBallQueue';

function memoryStorage(): StorageLike {
  const map = new Map<string, string>();
  return {
    getItem: (k) => map.get(k) ?? null,
    setItem: (k, v) => { map.set(k, v); },
    removeItem: (k) => { map.delete(k); },
  };
}

function ball(key: string, ballNumber: number): QueuedBall {
  return {
    idempotencyKey: key,
    body: { ballNumber, control: 'ONE', runs: 1 },
    queuedAt: '2026-12-17T10:00:00.000Z',
  };
}

function mockView(version: number): MatchScoringView {
  return { version } as unknown as MatchScoringView;
}

describe('offlineBallQueue', () => {
  it('enqueues and reads balls per match base path', () => {
    const storage = memoryStorage();
    const base = '/api/v1/scorer/matches/m1/scoring';

    expect(readOfflineQueue(base, storage)).toEqual([]);
    enqueueOfflineBall(base, ball('k1', 1), storage);
    enqueueOfflineBall(base, ball('k2', 2), storage);

    const items = readOfflineQueue(base, storage);
    expect(items).toHaveLength(2);
    expect(items.map((x) => x.idempotencyKey)).toEqual(['k1', 'k2']);

    writeOfflineQueue(base, [], storage);
    expect(readOfflineQueue(base, storage)).toEqual([]);
  });

  it('distinguishes network failures from server ApiError responses', () => {
    expect(isNetworkFailure(new TypeError('Failed to fetch'))).toBe(true);
    expect(isNetworkFailure(new ApiError(422, 'INVALID_BALL', 'Bad ball'))).toBe(false);
    expect(isNetworkFailure(new ApiError(409, 'STALE', 'Stale version'))).toBe(false);
  });

  it('flushes queued balls in FIFO order and chains If-Match versions', async () => {
    const storage = memoryStorage();
    const base = '/api/v1/scorer/matches/m1/scoring';
    enqueueOfflineBall(base, ball('k1', 1), storage);
    enqueueOfflineBall(base, ball('k2', 2), storage);

    const calls: Array<{ key: string; version: number | undefined }> = [];
    const result = await flushOfflineQueue(
      base,
      10,
      async (item, version) => {
        calls.push({ key: item.idempotencyKey, version });
        return mockView((version ?? 0) + 1);
      },
      storage,
    );

    expect(calls).toEqual([
      { key: 'k1', version: 10 },
      { key: 'k2', version: 11 },
    ]);
    expect(result.flushedCount).toBe(2);
    expect(result.remaining).toEqual([]);
    expect(result.latestView?.version).toBe(12);
    expect(readOfflineQueue(base, storage)).toEqual([]);
  });

  it('preserves remaining items if a flush fails mid-way', async () => {
    const storage = memoryStorage();
    const base = '/api/v1/scorer/matches/m1/scoring';
    enqueueOfflineBall(base, ball('k1', 1), storage);
    enqueueOfflineBall(base, ball('k2', 2), storage);

    const result = await flushOfflineQueue(
      base,
      5,
      async (item) => {
        if (item.idempotencyKey === 'k2') {
          throw new TypeError('Failed to fetch');
        }
        return mockView(6);
      },
      storage,
    );

    expect(result.flushedCount).toBe(1);
    expect(result.remaining.map((x) => x.idempotencyKey)).toEqual(['k2']);
    expect(result.latestView?.version).toBe(6);
    expect(readOfflineQueue(base, storage).map((x) => x.idempotencyKey)).toEqual(['k2']);
  });
});
