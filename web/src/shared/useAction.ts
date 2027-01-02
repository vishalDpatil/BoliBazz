import { useCallback, useState } from 'react';
import { ApiError } from '../api';

/**
 * Shared state/error wrapper for imperative API mutations (with optimistic-concurrency
 * `If-Match` / `Idempotency-Key` headers handled by the caller via `api()`).
 */
export function useAction() {
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [errorCode, setErrorCode] = useState<string | null>(null);

  const run = useCallback(async <T>(fn: () => Promise<T>, onOk?: (result: T) => void): Promise<T | null> => {
    setBusy(true);
    setError(null);
    setErrorCode(null);
    try {
      const result = await fn();
      onOk?.(result);
      return result;
    } catch (e) {
      setError(e instanceof ApiError ? e.message : 'Something went wrong. Please try again.');
      setErrorCode(e instanceof ApiError ? e.code : null);
      return null;
    } finally {
      setBusy(false);
    }
  }, []);

  return { busy, error, errorCode, setError, setErrorCode, run };
}
