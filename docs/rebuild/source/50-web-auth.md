# Frontend source: web/src/features/auth

Part of the BoliBazz full-source export. Each file below is exact. Recreate with `python docs/rebuild/restore_from_docs.py <folder>` or copy by hand.

| File | Lines |
|---|---|
| `web/src/features/auth/ChangePasswordPage.tsx` | 67 |
| `web/src/features/auth/LoginPage.tsx` | 90 |
| `web/src/features/auth/useMe.ts` | 16 |

<!-- FILE: web/src/features/auth/ChangePasswordPage.tsx -->
### `web/src/features/auth/ChangePasswordPage.tsx`
```tsx
import { useState, type FormEvent } from 'react';
import { useQueryClient } from '@tanstack/react-query';
import { Navigate, useNavigate } from 'react-router-dom';
import { api, ApiError } from '../../api';
import { BrandMark } from '../../shared/ui/components';
import { useMe } from '../auth/useMe';

export function ChangePasswordPage() {
  const me = useMe();
  const [current, setCurrent] = useState('');
  const [next, setNext] = useState('');
  const [error, setError] = useState<string | null>(null);
  const navigate = useNavigate();
  const qc = useQueryClient();

  async function submit(e: FormEvent) {
    e.preventDefault();
    setError(null);
    try {
      await api('/api/v1/auth/change-password', { method: 'POST', body: { currentPassword: current, newPassword: next } });
      await qc.invalidateQueries({ queryKey: ['me'] });
      navigate(me.data?.roles.includes('SCORER') ? '/scorer' : '/');
    } catch (err) {
      setError(err instanceof ApiError ? err.message : 'Could not change the password.');
    }
  }

  if (!me.isLoading && !me.data) return <Navigate to="/login" replace />;

  const ready = next.length >= 10;

  return (
    <main className="page narrow" style={{ paddingTop: '2.5rem' }}>
      <div className="hero-banner">
        <div style={{ marginBottom: '0.5rem' }}>
          <BrandMark />
        </div>
        <h1>Set your password</h1>
        <p className="muted" style={{ margin: 0, fontSize: '0.92rem' }}>
          Choose a password of at least 10 characters. A short phrase is easiest to remember.
        </p>
      </div>

      {error && <div className="alert error" role="alert">{error}</div>}

      <form onSubmit={submit} className="card card-elevated">
        <div className="field">
          <label htmlFor="current">Current (temporary) password</label>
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
        <button type="submit" disabled={!ready} style={{ width: '100%' }}>Save password</button>
      </form>
    </main>
  );
}
```

<!-- FILE: web/src/features/auth/LoginPage.tsx -->
### `web/src/features/auth/LoginPage.tsx`
```tsx
import { useState, type FormEvent } from 'react';
import { useQueryClient } from '@tanstack/react-query';
import { useNavigate } from 'react-router-dom';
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
      navigate(r.mustChangePassword ? '/change-password' : '/');
    } catch (err) {
      setError(err instanceof ApiError ? err.message : 'Could not sign in. Check your connection.');
    } finally {
      setBusy(false);
    }
  }

  return (
    <main className="page narrow" style={{ paddingTop: '2.5rem' }}>
      <div className="hero-banner" style={{ textAlign: 'center' }}>
        <div style={{ display: 'inline-flex', marginBottom: '0.5rem' }}>
          <BrandMark subtitle="Tournament Broadcast & Auction" />
        </div>
        <h1 style={{ marginBottom: '0.2rem' }}>BoliBazz sign-in</h1>
        <p className="muted" style={{ margin: 0, fontSize: '0.92rem' }}>
          {asScorer ? 'Enter your match scorer credentials' : 'Organizers & platform admins sign in here'}
        </p>
      </div>

      <div className="tabs sign-in-mode" aria-label="Choose sign-in type">
        <button type="button" aria-pressed={!asScorer} className={asScorer ? '' : 'active'}
                onClick={() => setAsScorer(false)}>Organizer / Admin</button>
        <button type="button" aria-pressed={asScorer} className={asScorer ? 'active' : ''}
                onClick={() => setAsScorer(true)}>I'm a scorer</button>
      </div>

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
      </form>

      <div className="card" style={{ textAlign: 'center', padding: '0.85rem 1rem' }}>
        <p className="muted" style={{ margin: 0 }}>
          Watching a tournament? <a href="/v">Enter a viewer code</a>.
        </p>
      </div>
    </main>
  );
}
```

<!-- FILE: web/src/features/auth/useMe.ts -->
### `web/src/features/auth/useMe.ts`
```ts
import { useQuery } from '@tanstack/react-query';
import { api, ApiError, type Me } from '../../api';

export function useMe() {
  return useQuery<Me | null>({
    queryKey: ['me'],
    queryFn: async () => {
      try {
        return await api<Me>('/api/v1/auth/me');
      } catch (e) {
        if (e instanceof ApiError && e.status === 401) return null;
        throw e;
      }
    },
  });
}
```
