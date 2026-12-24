import { useState, type FormEvent } from 'react';
import { useQueryClient } from '@tanstack/react-query';
import { Link, Navigate, useNavigate } from 'react-router-dom';
import { api, ApiError } from '../../api';
import { BrandMark } from '../../shared/ui/components';
import { useMe } from '../auth/useMe';

export function ChangePasswordPage() {
  const me = useMe();
  const [current, setCurrent] = useState('');
  const [next, setNext] = useState('');
  const [error, setError] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);
  const navigate = useNavigate();
  const qc = useQueryClient();

  const homePath = me.data?.roles.includes('PLATFORM_ADMIN')
    ? '/admin'
    : me.data?.roles.includes('SCORER')
      ? '/scorer'
      : '/';

  async function submit(e: FormEvent) {
    e.preventDefault();
    if (busy) return;
    setBusy(true);
    setError(null);
    try {
      await api('/api/v1/auth/change-password', { method: 'POST', body: { currentPassword: current, newPassword: next } });
      await qc.invalidateQueries({ queryKey: ['me'] });
      navigate(homePath);
    } catch (err) {
      setError(err instanceof ApiError ? err.message : 'Could not change the password.');
    } finally {
      setBusy(false);
    }
  }

  if (me.isLoading) return <p className="page muted">Loading…</p>;
  if (me.isError) {
    return (
      <main className="page narrow" style={{ paddingTop: '2.5rem' }}>
        <div className="card card-elevated">
          <div className="alert error" role="alert">Could not reach the server. Check your connection and try again.</div>
          <button type="button" onClick={() => me.refetch()}>Retry</button>
        </div>
      </main>
    );
  }
  if (!me.data) return <Navigate to="/login" replace />;

  const ready = next.length >= 10;
  const forced = Boolean(me.data?.mustChangePassword);

  return (
    <main className="page narrow auth-screen password-screen" style={{ paddingTop: '2.5rem' }}>
      <div className="hero-banner">
        <div style={{ marginBottom: '0.5rem' }}>
          <BrandMark />
        </div>
        <h1>{forced ? 'Set your password' : 'Change password'}</h1>
        <p className="muted" style={{ margin: 0, fontSize: '0.92rem' }}>
          Choose a password of at least 10 characters. A short phrase is easiest to remember.
        </p>
      </div>

      {error && <div className="alert error" role="alert">{error}</div>}

      <form onSubmit={submit} className="card card-elevated">
        <div className="field">
          <label htmlFor="current">{forced ? 'Current (temporary) password' : 'Current password'}</label>
          <input id="current" type="password" autoComplete="current-password" value={current}
                 onChange={(e) => setCurrent(e.target.value)} required />
        </div>
        <div className="field">
          <label htmlFor="next">New password</label>
          <input id="next" type="password" autoComplete="new-password" value={next}
                 onChange={(e) => setNext(e.target.value)} required minLength={10} />
          <div className="row spread" style={{ marginTop: '0.35rem', fontSize: '0.84rem' }}>
            <span className={ready ? 'tick' : 'muted'} aria-live="polite">
              {next.length} of at least 10 characters
            </span>
            {ready && <span className="status-pill ok">Ready</span>}
          </div>
        </div>
        <button type="submit" disabled={busy || !ready} style={{ width: '100%' }}>
          {busy ? 'Saving…' : 'Save password'}
        </button>
        {!forced && (
          <div style={{ textAlign: 'center', marginTop: '0.85rem' }}>
            <Link to={homePath} className="muted" style={{ fontSize: '0.9rem' }}>Cancel</Link>
          </div>
        )}
      </form>
    </main>
  );
}
