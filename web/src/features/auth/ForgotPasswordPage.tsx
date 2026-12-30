import { useState, type FormEvent } from 'react';
import { Link } from 'react-router-dom';
import { api, ApiError } from '../../api';
import { BrandMark } from '../../shared/ui/components';

export function ForgotPasswordPage() {
  const [username, setUsername] = useState('');
  const [busy, setBusy] = useState(false);
  const [submitted, setSubmitted] = useState<string | null>(null);
  const [error, setError] = useState<string | null>(null);

  async function submit(e: FormEvent) {
    e.preventDefault();
    setBusy(true);
    setError(null);
    try {
      const r = await api<{ message: string }>('/api/v1/auth/forgot-password', {
        method: 'POST',
        body: { username: username.trim() },
      });
      setSubmitted(r.message);
    } catch (err) {
      setError(err instanceof ApiError ? err.message : 'Could not send reset request. Try again.');
    } finally {
      setBusy(false);
    }
  }

  return (
    <main className="page narrow auth-screen" style={{ paddingTop: '2.5rem' }}>
      <div className="hero-banner" style={{ textAlign: 'center' }}>
        <div style={{ display: 'inline-flex', marginBottom: '0.5rem' }}>
          <BrandMark />
        </div>
        <h1>Forgot password</h1>
        <p className="muted" style={{ margin: 0, fontSize: '0.92rem' }}>
          Enter your organizer username. The platform admin will send you a one-time reset link.
        </p>
      </div>

      {error && <div className="alert error" role="alert">{error}</div>}

      {submitted ? (
        <div className="card card-elevated" style={{ textAlign: 'center' }}>
          <p role="status" style={{ marginTop: 0 }}>{submitted}</p>
          <p className="muted" style={{ fontSize: '0.88rem' }}>
            Once the admin approves it, they will share a one-time link with you (valid for 24 hours).
          </p>
          <Link className="button" to="/login">Back to sign in</Link>
        </div>
      ) : (
        <form onSubmit={submit} className="card card-elevated">
          <div className="field">
            <label htmlFor="forgot-username">Username</label>
            <input
              id="forgot-username"
              name="username"
              autoComplete="username"
              autoCapitalize="none"
              spellCheck={false}
              value={username}
              onChange={(e) => setUsername(e.target.value)}
              required
            />
          </div>
          <button type="submit" disabled={busy || !username.trim()} style={{ width: '100%' }}>
            {busy ? 'Sending…' : 'Request reset'}
          </button>
          <div style={{ textAlign: 'center', marginTop: '0.85rem' }}>
            <Link to="/login" className="muted" style={{ fontSize: '0.9rem' }}>Back to sign in</Link>
          </div>
        </form>
      )}
    </main>
  );
}
