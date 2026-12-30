import { useState } from 'react';
import { useParams } from 'react-router-dom';
import { useQuery } from '@tanstack/react-query';
import { api, newKey } from '../../api';

type OwnerStep = { version: number; owner: string; stage: 'TEAM' | 'CAPTAIN' };

export function OwnerDrawPage() {
  const { tid } = useParams();
  const [token] = useState(() => window.location.hash.slice(1));
  const [busy, setBusy] = useState(false);
  const [done, setDone] = useState(false);
  const [error, setError] = useState('');
  const path = '/api/v1/owner-draw/' + encodeURIComponent(tid ?? '');
  const step = useQuery({
    queryKey: ['owner-step', tid, token],
    queryFn: () => api<OwnerStep>(path, { headers: { 'X-Draw-Invitation': token } }),
    enabled: Boolean(token) && !done,
  });

  async function pick() {
    if (!step.data || busy) return;
    setError('');
    setBusy(true);
    try {
      await api(path, { method: 'POST', headers: {
        'X-Draw-Invitation': token, 'If-Match': String(step.data.version), 'Idempotency-Key': newKey(),
      } });
      setDone(true);
      window.history.replaceState(window.history.state, '', window.location.pathname);
    } catch (failure) {
      setError(failure instanceof Error ? failure.message : 'Check with the organizer before trying again.');
    } finally {
      setBusy(false);
    }
  }

  return <main className="page narrow">
    <h1>Chitthi draw</h1>
    <section className="card">
      {done ? <p role="status">Slip drawn. Look at the organizer’s screen for the result.</p>
        : step.data ? <>
          <p>Invitation for <strong>{step.data.owner}</strong></p>
          <button disabled={busy} onClick={pick}>Draw {step.data.stage.toLowerCase()} slip</button>
          {error && <p role="alert">{error}</p>}
        </> : <p role={step.isFetching ? 'status' : 'alert'}>
          {step.isFetching ? 'Checking invitation…' : 'This invitation is unavailable. Ask the organizer for a new link.'}
        </p>}
    </section>
  </main>;
}
