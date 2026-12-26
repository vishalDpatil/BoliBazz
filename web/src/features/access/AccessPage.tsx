import { useState } from 'react';
import { useQuery, useQueryClient } from '@tanstack/react-query';
import { useParams } from 'react-router-dom';
import { api, ApiError, type Access, type Credentials } from '../../api';
import { copyText } from '../../shared/copyText';
import { QueryErrorNotice, TempPassword } from '../../shared/ui/components';

export function AccessPage() {
  const { tid } = useParams();
  const qc = useQueryClient();
  const access = useQuery({ queryKey: ['access', tid], queryFn: () => api<Access>(`/api/v1/tournaments/${tid}/access`) });
  const [creds, setCreds] = useState<Credentials | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [copied, setCopied] = useState<'viewer' | 'code' | 'reg' | 'scorer' | null>(null);

  async function copy(kind: 'viewer' | 'code' | 'reg' | 'scorer', text: string) {
    const ok = await copyText(text);
    if (!ok) {
      setError('Could not copy automatically. Please select and copy the text manually.');
      return;
    }
    setError(null);
    setCopied(kind);
    setTimeout(() => setCopied((c) => (c === kind ? null : c)), 2000);
  }

  async function scorer(path: string, confirmText?: string) {
    if (confirmText && !window.confirm(confirmText)) return;
    setError(null);
    try {
      const r = await api<Credentials | Access>(`/api/v1/tournaments/${tid}/access/scorer${path}`, { method: 'POST' });
      if ('temporaryPassword' in r) setCreds(r);
      qc.invalidateQueries({ queryKey: ['access', tid] });
      qc.invalidateQueries({ queryKey: ['tournaments'] });
    } catch (e) {
      setError(e instanceof ApiError ? e.message : 'Something went wrong.');
    }
  }
  if (!access.data) {
    if (access.error) return <QueryErrorNotice error={access.error} fallback="Could not load tournament access." retry={access.refetch} />;
    return <p className="muted">Loading…</p>;
  }
  const viewerLink = `${location.origin}/v/${access.data.viewerCode}`;

  async function regenerate() {
    if (!window.confirm('Make a new viewer code? The old code and links stop working immediately.')) return;
    setError(null);
    try {
      const a = await api<Access>(`/api/v1/tournaments/${tid}/access/viewer-code/regenerate`, { method: 'POST' });
      qc.setQueryData(['access', tid], a);
    } catch (e) {
      setError(e instanceof ApiError ? e.message : 'Something went wrong.');
    }
  }

  const sc = access.data.scorer;
  return (
    <div className="screen access-screen">
      <div className="screen-hero page-header">
        <div className="eyebrow">Tournament Code, Player Link &amp; Scorer</div>
        <h1>Share &amp; Access</h1>
      </div>
      {error && <div className="alert error" role="alert">{error}</div>}

      <section className="access-card card card-elevated">
        <div className="card-header">
          <h2 style={{ margin: 0 }}>Viewer code (Tournament code)</h2>
          <span className="status-pill live">Public · Read-only</span>
        </div>
        <p className="muted" style={{ marginTop: 0 }}>Share this 8-character Tournament / Viewer code with spectators so they can watch live at /v (read-only, no private details).</p>
        <div
          style={{
            background: 'var(--bg)',
            border: '1px solid var(--line)',
            borderRadius: 12,
            padding: '0.9rem 1.1rem',
            marginBottom: '0.9rem',
            textAlign: 'center',
          }}
        >
          <p className="code" style={{ margin: 0, color: 'var(--emerald, var(--green-2))' }}>{access.data.viewerCode}</p>
        </div>
        <div className="btn-row">
          <button onClick={() => copy('viewer', viewerLink)}>{copied === 'viewer' ? 'Viewer link copied!' : 'Copy viewer link'}</button>
          <button className="secondary" onClick={() => copy('code', access.data!.viewerCode)}>{copied === 'code' ? 'Code copied!' : 'Copy code only'}</button>
          <a className="button secondary" href={`https://wa.me/?text=${encodeURIComponent('Follow our tournament live: ' + viewerLink)}`}
             target="_blank" rel="noreferrer">Share on WhatsApp</a>
          <a className="button secondary" href={viewerLink} target="_blank" rel="noreferrer">Open viewer page</a>
          <button className="secondary" onClick={regenerate}>Make a new code</button>
        </div>
      </section>

      <section className="access-card card">
        {/* Keep <h2>Registration link</h2> followed immediately by two <p>s for E2E selector `h2:has-text('Registration link') + p + p` */}
        <h2 style={{ marginTop: 0 }}>Registration link</h2>
        <p className="muted">Share this Player Registration Link with players &amp; helpers so they can apply online.</p>
        <p
          style={{
            wordBreak: 'break-all',
            fontFamily: "'JetBrains Mono', ui-monospace, monospace",
            fontSize: '0.88rem',
            background: 'var(--card-2)',
            border: '1px solid var(--line)',
            borderRadius: 10,
            padding: '0.65rem 0.85rem',
          }}
        >
          {access.data.registrationUrl}
        </p>
        <div className="btn-row">
          <button onClick={() => copy('reg', access.data!.registrationUrl)}>{copied === 'reg' ? 'Player link copied!' : 'Copy player link'}</button>
          <a className="button secondary" href={`https://wa.me/?text=${encodeURIComponent('Register for our tournament: ' + access.data.registrationUrl)}`}
             target="_blank" rel="noreferrer">Share on WhatsApp</a>
        </div>
      </section>

      <section className="access-card card">
        <div className="card-header">
          <h2 style={{ margin: 0 }}>Scorer login</h2>
          {sc ? (
            <span className={`status-pill ${sc.status === 'ACTIVE' ? 'ok' : 'bad'}`}>
              {sc.status === 'ACTIVE' ? 'Active' : 'Disabled'}
            </span>
          ) : (
            <span className="status-pill warn">Not created</span>
          )}
        </div>
        <p className="muted" style={{ marginTop: 0 }}>
          One login for whoever scores this tournament's matches. It can't change setup, money or the auction.
        </p>
        {creds && <TempPassword creds={creds} onDone={() => setCreds(null)} />}
        {!sc && (
          <div style={{ background: 'var(--card-2)', border: '1px dashed var(--line)', borderRadius: 10, padding: '0.9rem' }}>
            <p className="muted" style={{ marginTop: 0 }}>No scorer login yet. Create one before match day.</p>
            <button onClick={() => scorer('')}>Create scorer login</button>
          </div>
        )}
        {sc && (
          <>
            <p style={{ background: 'var(--card-2)', border: '1px solid var(--line)', borderRadius: 10, padding: '0.65rem 0.85rem' }}>
              <strong style={{ fontFamily: "'JetBrains Mono', ui-monospace, monospace" }}>{sc.username}</strong> · {sc.status === 'ACTIVE' ? 'Active' : 'Disabled'}
            </p>
            <div className="btn-row">
              <button className="secondary" onClick={() => copy('scorer', sc.username)}>
                {copied === 'scorer' ? 'Username copied!' : 'Copy username'}
              </button>
              <button className="secondary" onClick={() => scorer('/reset-password', 'Reset the scorer password? Anyone signed in as the scorer is signed out at once.')}>
                Reset password
              </button>
              {sc.status === 'ACTIVE'
                ? <button className="secondary" onClick={() => scorer('/disable', 'Disable the scorer login? It is signed out at once.')}>Disable</button>
                : <button className="secondary" onClick={() => scorer('/enable')}>Enable</button>}
            </div>
          </>
        )}
      </section>
    </div>
  );
}
