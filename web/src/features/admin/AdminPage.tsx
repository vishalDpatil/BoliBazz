import { useState, type FormEvent } from 'react';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { Link } from 'react-router-dom';
import { api, ApiError, type ActionLink, type AdminTournament, type OrganizerRow, type ResetRequestRow } from '../../api';
import { ActionLinkDialog, BrandMark, SignOutButton } from '../../shared/ui/components';

const errText = (e: unknown) => (e instanceof ApiError ? e.message : 'Something went wrong.');

export function AdminPage() {
  const qc = useQueryClient();
  const list = useQuery({ queryKey: ['organizers'], queryFn: () => api<OrganizerRow[]>('/api/v1/admin/organizers') });
  const resetRequests = useQuery({
    queryKey: ['password-reset-requests'],
    queryFn: () => api<ResetRequestRow[]>('/api/v1/admin/password-reset-requests'),
  });
  const all = useQuery({ queryKey: ['admin-tournaments'], queryFn: () => api<AdminTournament[]>('/api/v1/admin/tournaments') });
  const [form, setForm] = useState({ username: '', displayName: '', phone: '' });
  const [shown, setShown] = useState<ActionLink | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);
  const refresh = () => {
    qc.invalidateQueries({ queryKey: ['organizers'] });
    qc.invalidateQueries({ queryKey: ['password-reset-requests'] });
    qc.invalidateQueries({ queryKey: ['admin-tournaments'] });
  };
  const create = useMutation({
    mutationFn: () => api<ActionLink>('/api/v1/admin/organizers', { method: 'POST', body: form }),
    onSuccess: (link) => {
      setShown(link);
      setForm({ username: '', displayName: '', phone: '' });
      refresh();
    },
  });

  async function act(fn: () => Promise<unknown>) {
    if (busy) return;
    setError(null);
    setBusy(true);
    try {
      await fn();
      refresh();
    } catch (e) {
      setError(errText(e));
    } finally {
      setBusy(false);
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
          <Link to="/admin" aria-label="BoliBazz admin home">
            <BrandMark />
          </Link>
          <div className="row">
            <Link className="button secondary sm" to="/change-password">Change password</Link>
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
            <span className="muted" style={{ fontSize: '0.82rem' }}>Reset requests</span>
            <span className="kpi-value warn">{resetRequests.data?.length ?? '—'}</span>
          </div>
          <div className="stat-card">
            <span className="muted" style={{ fontSize: '0.82rem' }}>Tournaments</span>
            <span className="kpi-value gold">{all.data?.length ?? '—'}</span>
          </div>
        </div>

        {error && <div className="alert error" role="alert">{error}</div>}
        {shown && <ActionLinkDialog link={shown} onDone={() => setShown(null)} />}

        {(resetRequests.isError || list.isError || all.isError) && (
          <div className="alert error" role="alert">
            {errText(resetRequests.error ?? list.error ?? all.error)}
          </div>
        )}
        {(resetRequests.data?.length ?? 0) > 0 && (
          <>
            <h2>Password reset requests</h2>
            {resetRequests.data?.map((req) => (
              <div key={req.id} className="card row spread">
                <div>
                  <div className="row" style={{ gap: '0.5rem' }}>
                    <strong>{req.displayName}</strong>
                    <span className="muted mono" style={{ fontSize: '0.85rem' }}>@{req.username}</span>
                    <span className="status-pill warn">Pending</span>
                  </div>
                  <div className="muted" style={{ fontSize: '0.85rem', marginTop: '0.2rem' }}>
                    Requested {new Date(req.createdAt).toLocaleString('en-IN')}
                  </div>
                </div>
                <div className="row">
                  <button
                    className="sm"
                    disabled={busy}
                    onClick={() => act(async () => setShown(await api<ActionLink>(`/api/v1/admin/password-reset-requests/${req.id}/reset`, { method: 'POST' })))}
                  >
                    Generate reset link
                  </button>
                  <button
                    className="secondary sm"
                    disabled={busy}
                    onClick={() => window.confirm(`Dismiss password reset request for ${req.username}?`)
                      && act(() => api(`/api/v1/admin/password-reset-requests/${req.id}/dismiss`, { method: 'POST' }))}
                  >
                    Dismiss
                  </button>
                </div>
              </div>
            ))}
          </>
        )}

        <h2>All accounts</h2>
        {list.isLoading && <p className="muted">Loading accounts…</p>}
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
                {o.platformAdmin ? 'Platform admin' : `${o.tournaments} tournament(s)`}
              </div>
            </div>
            {!o.platformAdmin && (
              <div className="row">
                <button className="secondary sm" disabled={busy || o.status !== 'ACTIVE'} onClick={() => window.confirm(`Reset ${o.username}'s password? Their open sessions end and you'll get a one-time reset link.`)
                  && act(async () => setShown(await api<ActionLink>(`/api/v1/admin/organizers/${o.id}/reset-password`, { method: 'POST' })))}>
                  Reset password
                </button>
                {o.status === 'ACTIVE'
                  ? <button className="danger sm" disabled={busy} onClick={() => window.confirm(`Disable ${o.username}? They are signed out at once.`)
                      && act(() => api(`/api/v1/admin/organizers/${o.id}/disable`, { method: 'POST' }))}>Disable</button>
                  : <button className="secondary sm" disabled={busy} onClick={() => act(() => api(`/api/v1/admin/organizers/${o.id}/enable`, { method: 'POST' }))}>Enable</button>}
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
          <button type="submit" disabled={create.isPending}>Create organizer &amp; get setup link</button>
        </form>

        <h2>All tournaments</h2>
        {all.isLoading && <p className="muted">Loading tournaments…</p>}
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
            <div className="btn-row">
              <Link className="button secondary sm" to={`/t/${t.id}`}>View</Link>
              <button className="danger sm" disabled={busy} onClick={() => permanentDelete(t)}>Delete permanently</button>
            </div>
          </div>
        ))}
      </main>
    </>
  );
}
