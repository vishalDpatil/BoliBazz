# Frontend source: web/src/features/tournaments

Part of the BoliBazz full-source export. Each file below is exact. Recreate with `python docs/rebuild/restore_from_docs.py <folder>` or copy by hand.

| File | Lines |
|---|---|
| `web/src/features/tournaments/TemplatesPage.tsx` | 71 |
| `web/src/features/tournaments/TournamentLayout.tsx` | 157 |
| `web/src/features/tournaments/TournamentsPage.tsx` | 153 |

<!-- FILE: web/src/features/tournaments/TemplatesPage.tsx -->
### `web/src/features/tournaments/TemplatesPage.tsx`
```tsx
import { useState } from 'react';
import { useQuery, useQueryClient } from '@tanstack/react-query';
import { Link } from 'react-router-dom';
import { api, ApiError, type TemplateSummary } from '../../api';
import { BrandMark, SignOutButton } from '../../shared/ui/components';

export function TemplatesPage() {
  const qc = useQueryClient();
  const list = useQuery({ queryKey: ['templates'], queryFn: () => api<TemplateSummary[]>('/api/v1/templates') });
  const [error, setError] = useState<string | null>(null);

  async function act(fn: () => Promise<unknown>) {
    setError(null);
    try {
      await fn();
      qc.invalidateQueries({ queryKey: ['templates'] });
    } catch (e) {
      setError(e instanceof ApiError ? e.message : 'Something went wrong.');
    }
  }

  return (
    <>
      <header className="topbar">
        <div className="inner">
          <Link to="/" aria-label="BoliBazz home">
            <BrandMark />
          </Link>
          <div className="row">
            <Link className="button secondary sm" to="/">← My tournaments</Link>
            <SignOutButton />
          </div>
        </div>
      </header>
      <main className="page">
        <div className="page-header">
          <div>
            <div className="eyebrow">Reusable Presets</div>
            <h1>Settings templates</h1>
          </div>
        </div>

        {error && <div className="alert error" role="alert">{error}</div>}
        {list.data?.length === 0 && (
          <div className="empty-state">
            <strong>No templates yet</strong>
            <p className="muted" style={{ margin: 0 }}>Save one from any tournament's setup.</p>
          </div>
        )}
        {list.data?.map((t) => (
          <div key={t.id} className="card row spread">
            <div>
              <strong style={{ fontSize: '1.05rem' }}>{t.name}</strong>
              <div className="muted" style={{ fontSize: '0.9rem' }}>
                {t.summary}{t.includesTeams ? ' · with teams' : ''}
              </div>
            </div>
            <div className="row">
              <button className="secondary sm" onClick={() => {
                const name = window.prompt('New name', t.name);
                if (name) act(() => api(`/api/v1/templates/${t.id}`, { method: 'PATCH', body: { name } }));
              }}>Rename</button>
              <button className="danger sm" onClick={() => window.confirm(`Delete the template "${t.name}"? Tournaments made from it don't change.`)
                && act(() => api(`/api/v1/templates/${t.id}`, { method: 'DELETE' }))}>Delete</button>
            </div>
          </div>
        ))}
      </main>
    </>
  );
}
```

<!-- FILE: web/src/features/tournaments/TournamentLayout.tsx -->
### `web/src/features/tournaments/TournamentLayout.tsx`
```tsx
import { useState } from 'react';
import { useQuery } from '@tanstack/react-query';
import { Link, NavLink, Outlet, useLocation, useNavigate, useParams } from 'react-router-dom';
import { api, ApiError, type Access, type TournamentDetail, type TournamentSummary } from '../../api';
import { BrandMark, SignOutButton } from '../../shared/ui/components';
import { useTournamentStream } from '../viewer/useTournamentStream';

/** Header with the tournament switcher (S5) and section tabs. The URL carries the current tournament. */
export function TournamentLayout() {
  const { tid } = useParams();
  const navigate = useNavigate();
  const location = useLocation();
  const list = useQuery({ queryKey: ['tournaments'], queryFn: () => api<TournamentSummary[]>('/api/v1/tournaments') });
  const current = useQuery({ queryKey: ['tournament', tid], queryFn: () => api<TournamentDetail>(`/api/v1/tournaments/${tid}`) });
  const access = useQuery({ queryKey: ['access', tid], queryFn: () => api<Access>(`/api/v1/tournaments/${tid}/access`) });
  const streamStatus = useTournamentStream(access.data?.viewerCode, tid);
  const reconnecting = streamStatus === 'reconnecting';
  const [copied, setCopied] = useState<'code' | 'reg' | null>(null);
  const section = location.pathname.split('/')[3] ?? 'setup';

  function copyQuick(kind: 'code' | 'reg', text: string) {
    navigator.clipboard.writeText(text);
    setCopied(kind);
    setTimeout(() => setCopied((c) => (c === kind ? null : c)), 2000);
  }

  if (current.error instanceof ApiError && current.error.status === 404) {
    return (
      <main className="page">
        <div className="empty-state">
          <h1>Tournament not found</h1>
          <p><Link className="button secondary" to="/">Back to my tournaments</Link></p>
        </div>
      </main>
    );
  }

  return (
    <>
      <header className="topbar">
        <div className="inner">
          <Link to="/" aria-label="BoliBazz home">
            <BrandMark />
          </Link>
          <div className="row">
            <label className="row" style={{ margin: 0, fontWeight: 400 }}>
              <span className="sr-only">Current tournament</span>
              <select aria-label="Current tournament" value={tid} onChange={(e) => navigate(`/t/${e.target.value}/${section}`)}>
                {(list.data ?? []).map((t) => <option key={t.id} value={t.id}>{t.name}</option>)}
              </select>
            </label>
            <SignOutButton />
          </div>
        </div>
      </header>
      <main className="page">
        <div className="page-header">
          <div>
            <div className="eyebrow">Tournament Control</div>
            <h1>{current.data?.name ?? '…'}</h1>
          </div>
          <div className="row" style={{ gap: '0.5rem', flexWrap: 'wrap' }}>
            {access.data && (
              <>
                <button
                  type="button"
                  className="secondary sm"
                  title="Copy Tournament / Viewer Code"
                  onClick={() => copyQuick('code', access.data!.viewerCode)}
                  style={{ fontFamily: "'JetBrains Mono', ui-monospace, monospace" }}
                >
                  {copied === 'code' ? 'Code copied!' : `Code: ${access.data.viewerCode}`}
                </button>
                <button
                  type="button"
                  className="secondary sm"
                  title="Copy Player Registration Link"
                  onClick={() => copyQuick('reg', access.data!.registrationUrl)}
                >
                  {copied === 'reg' ? 'Player link copied!' : 'Copy player link'}
                </button>
                <a
                  className="button secondary sm"
                  href={`/v/${encodeURIComponent(access.data.viewerCode)}`}
                  target="_blank"
                  rel="noreferrer"
                >
                  Open viewer
                </a>
                <span className={`status-pill ${reconnecting ? 'warn' : 'live'}`}>
                  <span className={`live-dot${reconnecting ? ' reconnecting' : ''}`} aria-hidden />
                  {reconnecting ? 'Reconnecting…' : 'Live'}
                </span>
              </>
            )}
            {current.data?.stage && (
              <span className="status-pill ok">
                {current.data.stage === 'SETUP' ? 'Setting up' : current.data.stage}
              </span>
            )}
          </div>
        </div>
        <nav className="tabs" aria-label="Tournament sections">
          <NavLink to="setup">Setup</NavLink>
          <NavLink to="teams">Teams</NavLink>
          <NavLink to="applicants">Applicants</NavLink>
          <NavLink to="auction">Auction</NavLink>
          <NavLink to="auction-history">History</NavLink>
          <NavLink to="squads">Squads</NavLink>
          <NavLink to="fixtures">Fixtures</NavLink>
          <NavLink to="standings">Standings</NavLink>
          <NavLink to="leaderboards">Leaderboards</NavLink>
          <NavLink to="exports">Exports</NavLink>
          <NavLink to="access">Share &amp; Access</NavLink>
        </nav>
        <Outlet />
      </main>
      <nav className="mobile-dock" aria-label="Quick organizer navigation">
        <NavLink to="setup">
          <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" aria-hidden>
            <circle cx="12" cy="12" r="3" />
            <path d="M19.4 15a1.65 1.65 0 0 0 .33 1.82l.06.06a2 2 0 1 1-2.83 2.83l-.06-.06a1.65 1.65 0 0 0-1.82-.33 1.65 1.65 0 0 0-1 1.51V21a2 2 0 0 1-4 0v-.09a1.65 1.65 0 0 0-1-1.51 1.65 1.65 0 0 0-1.82.33l-.06.06a2 2 0 1 1-2.83-2.83l.06-.06a1.65 1.65 0 0 0 .33-1.82 1.65 1.65 0 0 0-1.51-1H3a2 2 0 0 1 0-4h.09a1.65 1.65 0 0 0 1.51-1 1.65 1.65 0 0 0-.33-1.82l-.06-.06a2 2 0 1 1 2.83-2.83l.06.06a1.65 1.65 0 0 0 1.82.33H9a1.65 1.65 0 0 0 1-1.51V3a2 2 0 0 1 4 0v.09a1.65 1.65 0 0 0 1 1.51 1.65 1.65 0 0 0 1.82-.33l.06-.06a2 2 0 1 1 2.83 2.83l-.06.06a1.65 1.65 0 0 0-.33 1.82V9c.26.6.79 1.02 1.51 1H21a2 2 0 0 1 0 4h-.09a1.65 1.65 0 0 0-1.51 1z" />
          </svg>
          <span>Setup</span>
        </NavLink>
        <NavLink to="applicants">
          <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" aria-hidden>
            <path d="M16 21v-2a4 4 0 0 0-4-4H6a4 4 0 0 0-4 4v2" />
            <circle cx="9" cy="7" r="4" />
            <path d="M19 8v6M22 11h-6" />
          </svg>
          <span>Players</span>
        </NavLink>
        <NavLink to="auction">
          <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" aria-hidden>
            <path d="m14 5 5 5-8.5 8.5-5-5L14 5z" />
            <path d="m3 21 5-5" />
          </svg>
          <span>Auction</span>
        </NavLink>
        <NavLink to="squads">
          <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" aria-hidden>
            <path d="M12 22s8-4 8-10V5l-8-3-8 3v7c0 6 8 10 8 10z" />
          </svg>
          <span>Squads</span>
        </NavLink>
        <NavLink to="fixtures">
          <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" aria-hidden>
            <rect x="3" y="4" width="18" height="17" rx="2" />
            <path d="M8 2v4M16 2v4M3 10h18" />
          </svg>
          <span>Fixtures</span>
        </NavLink>
      </nav>
    </>
  );
}
```

<!-- FILE: web/src/features/tournaments/TournamentsPage.tsx -->
### `web/src/features/tournaments/TournamentsPage.tsx`
```tsx
import { useState, type FormEvent } from 'react';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { Link, useNavigate } from 'react-router-dom';
import { api, ApiError, newKey, type TemplateSummary, type TournamentDetail, type TournamentSummary } from '../../api';
import { useMe } from '../auth/useMe';
import { BrandMark, SignOutButton } from '../../shared/ui/components';

type SourceType = 'DEFAULTS' | 'TOURNAMENT' | 'TEMPLATE';

export function TournamentsPage() {
  const me = useMe();
  const qc = useQueryClient();
  const navigate = useNavigate();
  const [archived, setArchived] = useState(false);
  const list = useQuery({
    queryKey: ['tournaments', archived],
    queryFn: () => api<TournamentSummary[]>(`/api/v1/tournaments?status=${archived ? 'ARCHIVED' : 'ACTIVE'}`),
  });
  const all = useQuery({ queryKey: ['tournaments'], queryFn: () => api<TournamentSummary[]>('/api/v1/tournaments') });
  const templates = useQuery({ queryKey: ['templates'], queryFn: () => api<TemplateSummary[]>('/api/v1/templates') });
  const [name, setName] = useState('');
  const [sourceType, setSourceType] = useState<SourceType>('DEFAULTS');
  const [sourceId, setSourceId] = useState('');
  const [includeTeams, setIncludeTeams] = useState(false);
  // One key per "Create" attempt: a double tap or a retried request creates only one tournament.
  const [key, setKey] = useState(newKey);
  const create = useMutation({
    mutationFn: () =>
      api<TournamentDetail>('/api/v1/tournaments', {
        method: 'POST',
        body: { name, source: { type: sourceType, id: sourceType === 'DEFAULTS' ? null : sourceId }, includeTeams },
        headers: { 'Idempotency-Key': key },
      }),
    onSuccess: (t) => {
      setKey(newKey());
      setName('');
      qc.invalidateQueries({ queryKey: ['tournaments'] });
      navigate(`/t/${t.id}/setup`);
    },
  });

  function submit(e: FormEvent) {
    e.preventDefault();
    create.mutate();
  }

  const options = sourceType === 'TOURNAMENT'
    ? (all.data ?? []).map((t) => ({ id: t.id, label: t.name }))
    : (templates.data ?? []).map((t) => ({ id: t.id, label: `${t.name} (${t.summary})` }));
  const isAdmin = me.data?.roles.includes('PLATFORM_ADMIN');

  return (
    <>
      <header className="topbar">
        <div className="inner">
          <BrandMark />
          <div className="row">
            <Link className="button secondary sm" to="/templates">Templates</Link>
            {isAdmin && <Link className="button secondary sm" to="/admin">Admin</Link>}
            <SignOutButton />
          </div>
        </div>
      </header>

      <main className="page">
        <div className="page-header">
          <div>
            <div className="eyebrow">Organizer Console</div>
            <h1>{archived ? 'Archived tournaments' : 'My tournaments'}</h1>
          </div>
          <button className="secondary sm" onClick={() => setArchived(!archived)}>
            {archived ? 'Show active' : 'Show archived'}
          </button>
        </div>

        {list.isLoading && <p className="muted">Loading…</p>}
        {list.data && list.data.length === 0 && (
          <div className="empty-state">
            <strong>{archived ? 'No archived tournaments' : 'No tournaments yet'}</strong>
            <p className="muted" style={{ margin: 0 }}>
              {archived ? 'Archived tournaments will appear here.' : 'No tournaments yet. Create your first tournament.'}
            </p>
          </div>
        )}

        {list.data?.map((t) => (
          <div key={t.id} className="card">
            <div className="row spread" style={{ marginBottom: '0.35rem' }}>
              <Link to={`/t/${t.id}/setup`} style={{ fontSize: '1.15rem', fontWeight: 700, textDecoration: 'none' }}>
                <strong>{t.name}</strong>
              </Link>
              <span className={`status-pill ${t.status === 'ARCHIVED' ? '' : 'ok'}`}>
                {t.status === 'ARCHIVED' ? 'Archived' : t.stage === 'SETUP' ? 'Setting up' : t.stage}
              </span>
            </div>
            <div className="muted" style={{ fontSize: '0.92rem' }}>
              Next step: <Link to={t.nextStep.link}>{t.nextStep.label}</Link>
            </div>
          </div>
        ))}

        <h2>New tournament</h2>
        <form onSubmit={submit} className="card card-elevated">
          <div className="card-header">
            <div>
              <div className="eyebrow">Launch Event</div>
              <h3>Create a new tournament</h3>
            </div>
          </div>
          {create.error && (
            <div className="alert error" role="alert">
              {create.error instanceof ApiError ? create.error.message : 'Could not create the tournament.'}
            </div>
          )}
          <div className="field">
            <label htmlFor="tname">Tournament name</label>
            <input id="tname" value={name} onChange={(e) => setName(e.target.value)} placeholder="Diwali Cup" maxLength={60} required />
          </div>
          <div className="field">
            <label htmlFor="tsource">Start from</label>
            <select id="tsource" value={sourceType} onChange={(e) => { setSourceType(e.target.value as SourceType); setSourceId(''); }}>
              <option value="DEFAULTS">Defaults (6 teams of 8, purse 10,000, 5 overs)</option>
              <option value="TOURNAMENT" disabled={!all.data?.length}>Copy from an earlier tournament</option>
              <option value="TEMPLATE" disabled={!templates.data?.length}>A saved template</option>
            </select>
          </div>
          {sourceType !== 'DEFAULTS' && (
            <>
              <div className="field">
                <label htmlFor="tsid">{sourceType === 'TOURNAMENT' ? 'Tournament' : 'Template'}</label>
                <select id="tsid" value={sourceId} onChange={(e) => setSourceId(e.target.value)} required>
                  <option value="">Choose…</option>
                  {options.map((o) => <option key={o.id} value={o.id}>{o.label}</option>)}
                </select>
              </div>
              <label className="row" style={{ fontWeight: 400, marginBottom: '0.4rem' }}>
                <input type="checkbox" style={{ width: 22, minHeight: 22 }} checked={includeTeams}
                       onChange={(e) => setIncludeTeams(e.target.checked)} />
                Also copy team names and logos
              </label>
              <p className="muted" style={{ fontSize: '0.88rem' }}>
                Settings and price groups are copied. Players, payments, scores, the viewer code and the scorer login never are.
              </p>
            </>
          )}
          <button type="submit" disabled={create.isPending || name.trim().length < 3 || (sourceType !== 'DEFAULTS' && !sourceId)}>
            {create.isPending ? 'Creating…' : 'Create tournament'}
          </button>
        </form>
      </main>
    </>
  );
}
```
