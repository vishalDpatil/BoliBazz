# Frontend source: web/src/features/admin

Part of the BoliBazz full-source export. Each file below is exact. Recreate with `python docs/rebuild/restore_from_docs.py <folder>` or copy by hand.

| File | Lines |
|---|---|
| `web/src/features/admin/AdminPage.tsx` | 169 |

<!-- FILE: web/src/features/admin/AdminPage.tsx -->
### `web/src/features/admin/AdminPage.tsx`
```tsx
import { useState, type FormEvent } from 'react';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { Link } from 'react-router-dom';
import { api, ApiError, type AdminTournament, type Credentials, type OrganizerRow } from '../../api';
import { BrandMark, SignOutButton, TempPassword } from '../../shared/ui/components';

const errText = (e: unknown) => (e instanceof ApiError ? e.message : 'Something went wrong.');

export function AdminPage() {
  const qc = useQueryClient();
  const list = useQuery({ queryKey: ['organizers'], queryFn: () => api<OrganizerRow[]>('/api/v1/admin/organizers') });
  const all = useQuery({ queryKey: ['admin-tournaments'], queryFn: () => api<AdminTournament[]>('/api/v1/admin/tournaments') });
  const [form, setForm] = useState({ username: '', displayName: '', phone: '' });
  const [shown, setShown] = useState<Credentials | null>(null);
  const [error, setError] = useState<string | null>(null);
  const refresh = () => {
    qc.invalidateQueries({ queryKey: ['organizers'] });
    qc.invalidateQueries({ queryKey: ['admin-tournaments'] });
  };
  const create = useMutation({
    mutationFn: () => api<Credentials>('/api/v1/admin/organizers', { method: 'POST', body: form }),
    onSuccess: (c) => {
      setShown(c);
      setForm({ username: '', displayName: '', phone: '' });
      refresh();
    },
  });

  async function act(fn: () => Promise<unknown>) {
    setError(null);
    try {
      await fn();
      refresh();
    } catch (e) {
      setError(errText(e));
    }
  }

  function submit(e: FormEvent) {
    e.preventDefault();
    create.mutate();
  }

  async function permanentDelete(t: AdminTournament) {
    const typed = window.prompt(`Permanently delete "${t.name}"? An export and a full backup are made first.\nType the tournament name to confirm:`);
    if (typed === null) return;
    const reason = window.prompt('Reason for the delete (kept in the record):');
    if (!reason) return;
    await act(async () => {
      const r = await api<{ exportFile: string; backupFile: string }>(`/api/v1/admin/tournaments/${t.id}/delete`, {
        method: 'POST',
        body: { confirmName: typed, reason },
      });
      window.alert(`Deleted. Export: ${r.exportFile}\nBackup: ${r.backupFile}`);
    });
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
            <div className="eyebrow">Platform Governance</div>
            <h1>Organizers</h1>
          </div>
        </div>

        <div className="stat-grid">
          <div className="stat-card">
            <span className="muted" style={{ fontSize: '0.82rem' }}>Organizers</span>
            <span className="kpi-value accent">{list.data?.length ?? '—'}</span>
          </div>
          <div className="stat-card">
            <span className="muted" style={{ fontSize: '0.82rem' }}>Tournaments</span>
            <span className="kpi-value gold">{all.data?.length ?? '—'}</span>
          </div>
        </div>

        {error && <div className="alert error" role="alert">{error}</div>}
        {shown && <TempPassword creds={shown} onDone={() => setShown(null)} />}

        {list.data?.length === 0 && (
          <div className="empty-state">
            <strong>No organizers yet</strong>
            <p className="muted" style={{ margin: 0 }}>Add the first one below.</p>
          </div>
        )}
        {list.data?.map((o) => (
          <div key={o.id} className="card row spread">
            <div>
              <div className="row" style={{ gap: '0.5rem' }}>
                <strong>{o.displayName}</strong>
                <span className="muted mono" style={{ fontSize: '0.85rem' }}>@{o.username}</span>
                {o.platformAdmin && <span className="status-pill warn">admin</span>}
                <span className={`status-pill ${o.status === 'ACTIVE' ? 'ok' : 'bad'}`}>
                  {o.status === 'ACTIVE' ? 'Active' : 'Disabled'}
                </span>
              </div>
              <div className="muted" style={{ fontSize: '0.88rem', marginTop: '0.2rem' }}>
                {o.tournaments} tournament(s)
              </div>
            </div>
            {!o.platformAdmin && (
              <div className="row">
                <button className="secondary sm" onClick={() => window.confirm(`Reset ${o.username}'s password? Their open sessions end.`)
                  && act(async () => setShown(await api<Credentials>(`/api/v1/admin/organizers/${o.id}/reset-password`, { method: 'POST' })))}>
                  Reset password
                </button>
                {o.status === 'ACTIVE'
                  ? <button className="danger sm" onClick={() => window.confirm(`Disable ${o.username}? They are signed out at once.`)
                      && act(() => api(`/api/v1/admin/organizers/${o.id}/disable`, { method: 'POST' }))}>Disable</button>
                  : <button className="secondary sm" onClick={() => act(() => api(`/api/v1/admin/organizers/${o.id}/enable`, { method: 'POST' }))}>Enable</button>}
              </div>
            )}
          </div>
        ))}

        <h2>Add organizer</h2>
        <form className="card card-elevated" onSubmit={submit}>
          {create.error && <div className="alert error" role="alert">{errText(create.error)}</div>}
          <div className="grid2">
            <div className="field">
              <label htmlFor="ou">Username</label>
              <input id="ou" autoCapitalize="none" value={form.username} onChange={(e) => setForm({ ...form, username: e.target.value })} required />
            </div>
            <div className="field">
              <label htmlFor="od">Name</label>
              <input id="od" value={form.displayName} onChange={(e) => setForm({ ...form, displayName: e.target.value })} required />
            </div>
          </div>
          <div className="field">
            <label htmlFor="op">Phone (private, optional)</label>
            <input id="op" inputMode="tel" value={form.phone} onChange={(e) => setForm({ ...form, phone: e.target.value })} />
          </div>
          <button type="submit" disabled={create.isPending}>Add organizer</button>
        </form>

        <h2>All tournaments</h2>
        {all.data?.length === 0 && (
          <div className="empty-state">
            <strong>No tournaments yet</strong>
          </div>
        )}
        {all.data?.map((t) => (
          <div key={t.id} className="card row spread">
            <div>
              <strong>{t.name}</strong>
              <div className="muted" style={{ fontSize: '0.88rem' }}>
                @{t.ownerUsername} · {t.stage} · {t.status} · {new Date(t.createdAt).toLocaleDateString('en-IN')}
              </div>
            </div>
            <button className="danger sm" onClick={() => permanentDelete(t)}>Delete permanently</button>
          </div>
        ))}
      </main>
    </>
  );
}
```
