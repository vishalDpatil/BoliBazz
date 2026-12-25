import { useState, type FormEvent } from 'react';
import { useQueryClient } from '@tanstack/react-query';
import { Link, useLocation, useNavigate } from 'react-router-dom';
import { api, ApiError, type Me } from '../../api';
import { BrandMark } from '../../shared/ui/components';

export function LoginPage() {
  const [username, setUsername] = useState('');
  const [password, setPassword] = useState('');
  const [show, setShow] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);
  const [asScorer, setAsScorer] = useState(false);
  const navigate = useNavigate();
  const location = useLocation();
  const locationState = location.state as { notice?: string; from?: string } | null;
  const notice = locationState?.notice;
  const rawFrom = locationState?.from;
  const safeFrom = rawFrom && rawFrom.startsWith('/') && !rawFrom.startsWith('//') && rawFrom !== '/login' ? rawFrom : null;
  const qc = useQueryClient();

  async function submit(e: FormEvent) {
    e.preventDefault();
    setBusy(true);
    setError(null);
    try {
      qc.clear(); // never show the previous person's tournaments on a shared phone
      if (asScorer) {
        const r = await api<{ mustChangePassword: boolean }>('/api/v1/auth/scorer/login', { method: 'POST', body: { username, password } });
        navigate(r.mustChangePassword ? '/change-password' : '/scorer');
        return;
      }
      const r = await api<{ user: Me; mustChangePassword: boolean }>('/api/v1/auth/login', {
        method: 'POST',
        body: { username, password },
      });
      qc.setQueryData(['me'], r.user);
      if (r.mustChangePassword) {
        navigate('/change-password');
      } else if (r.user.roles.includes('PLATFORM_ADMIN')) {
        navigate(safeFrom && safeFrom.startsWith('/admin') ? safeFrom : '/admin');
      } else {
        navigate(safeFrom && !safeFrom.startsWith('/admin') && !safeFrom.startsWith('/scorer') ? safeFrom : '/');
      }
    } catch (err) {
      setError(err instanceof ApiError ? err.message : 'Could not sign in. Check your connection.');
    } finally {
      setBusy(false);
    }
  }

  return (
    <main className="page narrow auth-screen login-screen" style={{ paddingTop: '2.5rem' }}>
      <div className="hero-banner" style={{ textAlign: 'center' }}>
        <div style={{ display: 'inline-flex', marginBottom: '0.5rem' }}>
          <BrandMark subtitle="Tournament Broadcast & Auction" />
        </div>
        <h1 style={{ marginBottom: '0.2rem' }}>BoliBazz sign-in</h1>
        <p className="muted" style={{ margin: 0, fontSize: '0.92rem' }}>
          {asScorer ? 'Fast live scoring — sign in with the scorer credentials from your organizer' : 'Organizers & platform admins sign in here'}
        </p>
      </div>

      <div className="tabs sign-in-mode" aria-label="Choose sign-in type">
        <button type="button" aria-pressed={!asScorer} className={asScorer ? '' : 'active'}
                onClick={() => setAsScorer(false)}>Organizer / Admin</button>
        <button type="button" aria-pressed={asScorer} className={asScorer ? 'active' : ''}
                onClick={() => setAsScorer(true)}>I'm a scorer</button>
      </div>

      {notice && !asScorer && !error && <div className="alert" role="status">{notice}</div>}
      {error && <div className="alert error" role="alert">{error}</div>}

      <form onSubmit={submit} className="card card-elevated">
        <div className="field">
          <label htmlFor="username">Username</label>
          <input id="username" name="username" autoComplete="username" autoCapitalize="none" spellCheck={false} value={username}
                 onChange={(e) => setUsername(e.target.value)} required />
        </div>
        <div className="field">
          <label htmlFor="password">Password</label>
          <div className="row">
            <input id="password" name="password" type={show ? 'text' : 'password'} autoComplete="current-password" value={password}
                   onChange={(e) => setPassword(e.target.value)} required style={{ flex: 1 }} />
            <button type="button" className="secondary" onClick={() => setShow(!show)} aria-pressed={show}>
              {show ? 'Hide' : 'Show'}
            </button>
          </div>
        </div>
        <button type="submit" disabled={busy} style={{ width: '100%' }}>
          {busy ? 'Signing in…' : 'Sign in'}
        </button>
        {!asScorer && (
          <div style={{ textAlign: 'center', marginTop: '0.5rem' }}>
            <Link to="/forgot-password" className="muted auth-action-link" style={{ fontSize: '0.9rem' }}>
              Forgot password?
            </Link>
          </div>
        )}
      </form>

      <div className="card" style={{ textAlign: 'center', padding: '0.5rem 1rem' }}>
        <p className="muted" style={{ margin: 0 }}>
          Watching a tournament? <a href="/v" className="auth-action-link">Enter a viewer code</a>.
        </p>
      </div>
    </main>
  );
}
