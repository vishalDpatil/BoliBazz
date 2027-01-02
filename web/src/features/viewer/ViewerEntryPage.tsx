import { useState, type FormEvent } from 'react';
import { BrandMark } from '../../shared/ui/components';
import { Link, useNavigate } from 'react-router-dom';
import { api, ApiError } from '../../api';
import '../scoring/match-center.css';

function recentTournament() {
  try {
    const recent = JSON.parse(sessionStorage.getItem('recentViewer') || 'null');
    if (typeof recent?.name === 'string' && /^[a-z0-9]{8}$/i.test(recent.code)) {
      return <Link className="button secondary recent-viewer" to={'/v/' + recent.code}>Return to {recent.name} →</Link>;
    }
  } catch { /* Invalid or unavailable storage. */ }
  return null;
}

export function ViewerEntryPage() {
  const [code, setCode] = useState('');
  const [error, setError] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);
  const navigate = useNavigate();

  async function submit(e: FormEvent) {
    e.preventDefault();
    if (busy) return;
    setBusy(true);
    setError(null);
    try {
      await api('/api/v1/viewer/resolve', { method: 'POST', body: { code } });
      navigate(`/v/${code.replace(/[\s-]/g, '').toUpperCase()}`);
    } catch (err) {
      setError(err instanceof ApiError ? err.message : 'Could not check the code.');
    } finally {
      setBusy(false);
    }
  }

  return (
    <main className="page narrow viewer-entry">
      <div className="mc-viewer-hero">
        <svg className="match-ball" viewBox="0 0 160 88" aria-hidden="true">
          <defs>
            <radialGradient id="leather" cx=".3" cy=".2" r=".84">
              <stop stopColor="#ffdc84" /><stop offset=".5" stopColor="#ff932e" /><stop offset="1" stopColor="#ba4209" />
            </radialGradient>
          </defs>
          <path stroke="#ffac47" strokeWidth="3" d="M8 40h39M22 49h28M36 58h17" />
          <g transform="rotate(32 85 44)">
            <circle cx="85" cy="44" r="37" fill="url(#leather)" />
            <path d="M85 7q-22 37 0 74" fill="none" stroke="#803109" strokeWidth="3"/>
            <path d="M80 8q-22 36 0 72M90 8q-22 36 0 72" strokeDasharray="3 2" fill="none" stroke="white" strokeWidth="2"/>
          </g>
        </svg>
        <BrandMark />
        <h1 className="mc-display" style={{ marginTop: 0 }}>Watch a tournament</h1>
        <p className="muted" style={{ marginTop: 0 }}>
          Scan the organizer’s QR code with your camera or enter the 8-character viewer code.
        </p>
      </div>
      <section className="viewer-join">
        {error && <div className="alert error" role="alert" style={{ textAlign: 'left' }}>{error}</div>}
        <form className="card" onSubmit={submit} style={{ textAlign: 'left', marginBottom: 0 }}>
          <div className="field">
            <label htmlFor="vc">Viewer code</label>
            <input
              id="vc"
              className="mc-mono"
              style={{ fontSize: '1.15rem', letterSpacing: '0.12em', textAlign: 'center' }}
              value={code}
              onChange={(e) => setCode(e.target.value.toUpperCase())}
              placeholder="K7MQ X3PA"
              autoCapitalize="characters"
              autoComplete="off"
              maxLength={12}
              required
            />
          </div>
          <button type="submit" disabled={busy || !code.trim()} style={{ width: '100%' }}>
            {busy ? 'Checking…' : 'Watch'}
          </button>
        </form>
        {recentTournament()}
        <Link className="auth-action-link" to="/login">Organizer or scorer sign-in</Link>
      </section>
    </main>
  );
}
