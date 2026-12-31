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
    <main className="page auth-screen login-screen">
      <div className="login-layout">
        <section className="login-intro" aria-label="BoliBuzz tournament platform">
          <div>
            <div className="login-brand-row"><BrandMark subtitle="Tournament Broadcast & Auction" /></div>
            <div className="login-intro-copy">
              <span className="login-intro-kicker">One place for match day</span>
              <h1>{asScorer ? 'Keep every ball in the story.' : 'Bring your tournament to life.'}</h1>
              <p>{asScorer ? 'Fast live scoring — sign in with the scorer credentials from your organizer.' : 'Set up your tournament, run the auction, and bring the live action to every viewer.'}</p>
            </div>
            <div className="login-feature-list" aria-label="BoliBuzz features">
              <div><span aria-hidden="true">01</span><strong>Organize</strong><small>Teams, players &amp; fixtures</small></div>
              <div><span aria-hidden="true">02</span><strong>Run the game</strong><small>Auction &amp; live scoring</small></div>
              <div><span aria-hidden="true">03</span><strong>Share the action</strong><small>Live viewer experience</small></div>
            </div>
          </div>
          <Link className="button viewer-shortcut login-viewer-shortcut" to="/v">
            <span><strong>Here to follow the match?</strong><small>Open the public viewer portal</small></span>
            <span className="login-viewer-arrow" aria-hidden="true">↗</span>
          </Link>
        </section>

        <section className="login-panel" aria-label="Sign in">
          <div className="login-panel-heading"><span className="login-panel-kicker">Secure access</span><h2>Welcome back</h2><p>{asScorer ? 'Sign in with the credentials shared by your organizer.' : 'Sign in to your BoliBuzz workspace.'}</p></div>
          <div className="tabs sign-in-mode" aria-label="Choose sign-in type">
            <button type="button" aria-pressed={!asScorer} className={asScorer ? '' : 'active'}
                    onClick={() => setAsScorer(false)}>Organizer / Admin</button>
            <button type="button" aria-pressed={asScorer} className={asScorer ? 'active' : ''}
                    onClick={() => setAsScorer(true)}>I'm a scorer</button>
          </div>

          {notice && !asScorer && !error && <div className="alert" role="status">{notice}</div>}
          {error && <div className="alert error" role="alert">{error}</div>}

          <form onSubmit={submit} className="card card-elevated login-form">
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
              <div className="login-recovery-link">
                <Link to="/forgot-password" className="muted auth-action-link">Forgot password?</Link>
              </div>
            )}
          </form>
          <p className="login-private-note">
            <svg width="13" height="13" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2.2" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true">
              <rect x="3" y="11" width="18" height="11" rx="2" />
              <path d="M7 11V7a5 5 0 0 1 10 0v4" />
            </svg>
            Your organizer and scorer access stays private.
          </p>
        </section>
      </div>
    </main>
  );
}
