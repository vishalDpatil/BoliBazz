import { useEffect, useState } from 'react';
import { api, type Preview, type Rules } from '../../api';

/** Only a response for the current draft may supply impact or validation messages. */
export function useRulesPreview(tid: string | undefined, draft: Rules | null) {
  const [result, setResult] = useState<{ draft: Rules; preview?: Preview; error?: Error }>();
  const [retry, setRetry] = useState(0);
  useEffect(() => {
    if (!draft || !tid) return;
    let active = true;
    const timer = setTimeout(() => {
      api<Preview>(`/api/v1/tournaments/${tid}/rules/preview`, { method: 'POST', body: draft })
        .then(preview => { if (active) setResult({ draft, preview }); })
        .catch((error: unknown) => { if (active) setResult({ draft, error: error instanceof Error ? error : new Error('Could not preview settings.') }); });
    }, 300);
    return () => { active = false; clearTimeout(timer); };
  }, [tid, draft, retry]);
  const current = result?.draft === draft ? result : undefined;
  return { preview: current?.preview, error: current?.error, pending: Boolean(draft) && !current,
    retry: () => { setResult(undefined); setRetry(value => value + 1); } };
}
