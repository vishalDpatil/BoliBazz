import { useEffect, useState, type FormEvent } from 'react';
import { Link, useNavigate, useSearchParams } from 'react-router-dom';
import { api, ApiError, type ActionInfo } from '../../api';
import { BrandMark } from '../../shared/ui/components';
import { validatePasswordClient } from './passwordPolicy';

export function SetPasswordPage() {
  const [params] = useSearchParams();
  const token = params.get('token') ?? '';
  const navigate = useNavigate();

  const [info, setInfo] = useState<ActionInfo | null>(null);
  const [loadError, setLoadError] = useState<string | null>(null);
  const [loading, setLoading] = useState(true);

  const [password, setPassword] = useState('');
  const [confirm, setConfirm] = useState('');
  const [error, setError] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);

  useEffect(() => {
    let active = true;
    setInfo(null);
    setLoadError(null);
    setLoading(true);
    if (!token) {
      setLoadError('This link is invalid. Ask the admin for a new link.');
      setLoading(false);
      return;
    }
    api<ActionInfo>(`/api/v1/auth/password-action?token=${encodeURIComponent(token)}`)
      .then((data) => {
        if (active) setInfo(data);
      })
      .catch((err) => {
        if (active) setLoadError(err instanceof ApiError ? err.message : 'This link could not be verified.');
      })
      .finally(() => {
        if (active) setLoading(false);
      });
    return () => {
      active = false;
    };
  }, [token]);

  async function submit(e: FormEvent) {
    e.preventDefault();
    if (password !== confirm) {
      setError('Both passwords must match.');
      return;
    }
    setBusy(true);
    setError(null);
    try {
      await api('/api/v1/auth/password-action/complete', {
        method: 'POST',
        body: { token, newPassword: password },
      });
      navigate('/login', { replace: true, state: { notice: 'Password updated. You can sign in now.' } });
    } catch (err) {
      setError(err instanceof ApiError ? err.message : 'Could not save the password.');
    } finally {
      setBusy(false);
    }
  }

  const pwCheck = validatePasswordClient(password, { username: info?.username });
  const ready = pwCheck.valid && password === confirm;
  const heading = info?.purpose === 'SETUP' ? 'Set up your password' : 'Reset your password';

  return (
    <main className="page narrow auth-screen password-screen" style={{ paddingTop: '2.5rem' }}>
      <div className="hero-banner">
        <div style={{ marginBottom: '0.5rem' }}>
          <BrandMark />
        </div>
        <h1>{loading ? 'Checking link…' : loadError ? 'Link unavailable' : heading}</h1>
        {info && (
          <p className="muted" style={{ margin: 0, fontSize: '0.92rem' }}>
            Account: <strong className="mono">@{info.username}</strong> · Choose at least 10 characters.
          </p>
        )}
      </div>

      {loading && <p className="muted">Checking your link…</p>}

      {!loading && loadError && (
        <div className="card card-elevated">
          <div className="alert error" role="alert">{loadError}</div>
          <Link className="button" to="/login">Go to sign in</Link>
        </div>
      )}

      {!loading && info && (
        <form onSubmit={submit} className="card card-elevated">
          {error && <div className="alert error" role="alert">{error}</div>}
          <div className="field">
            <label htmlFor="new-pw">New password</label>
            <input
              id="new-pw"
              type="password"
              autoComplete="new-password"
              value={password}
              onChange={(e) => setPassword(e.target.value)}
              required
              minLength={10}
            />
            <div className="row spread" style={{ marginTop: '0.35rem', fontSize: '0.84rem' }}>
              <span className={pwCheck.valid ? 'tick' : 'muted'} aria-live="polite">
                {pwCheck.label}
              </span>
              {pwCheck.valid && <span className="status-pill ok">Ready</span>}
            </div>
          </div>
          <div className="field">
            <label htmlFor="confirm-pw">Confirm password</label>
            <input
              id="confirm-pw"
              type="password"
              autoComplete="new-password"
              value={confirm}
              onChange={(e) => setConfirm(e.target.value)}
              aria-describedby={confirm.length > 0 && password !== confirm ? 'confirm-pw-error' : undefined}
              required
              minLength={10}
            />
            {confirm.length > 0 && password !== confirm && (
              <span id="confirm-pw-error" role="alert" style={{ fontSize: '0.84rem', color: 'var(--bad, #f87171)' }}>
                Passwords do not match.
              </span>
            )}
          </div>
          <button type="submit" disabled={busy || !ready} style={{ width: '100%' }}>
            {busy ? 'Saving…' : 'Save password'}
          </button>
        </form>
      )}
    </main>
  );
}
