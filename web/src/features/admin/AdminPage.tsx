import { useState, type FormEvent } from 'react';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { Link } from 'react-router-dom';
import { api, ApiError, type ActionLink, type AdminTournament, type OrganizerRow, type ResetRequestRow } from '../../api';
import { ActionLinkDialog, BrandMark, SignOutButton } from '../../shared/ui/components';
import {
  ConfirmActionDialog,
  DeleteResultDialog,
  DeleteTournamentDialog,
  type ConfirmDialogState,
} from './AdminDialogs';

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
  const [confirmDialog, setConfirmDialog] = useState<ConfirmDialogState | null>(null);
  const [deleteTarget, setDeleteTarget] = useState<AdminTournament | null>(null);
  const [deleteResult, setDeleteResult] = useState<{ name: string; exportFile: string; backupFile: string } | null>(null);
  const [organizerSearch, setOrganizerSearch] = useState('');
  const [tournamentSearch, setTournamentSearch] = useState('');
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

  const orgQuery = organizerSearch.trim().toLowerCase();
  const filteredOrganizers = (list.data ?? []).filter((o) =>
    !orgQuery || o.username.toLowerCase().includes(orgQuery) || o.displayName.toLowerCase().includes(orgQuery),
  );
  const tournQuery = tournamentSearch.trim().toLowerCase();
  const filteredTournaments = (all.data ?? []).filter((t) =>
    !tournQuery
    || t.name.toLowerCase().includes(tournQuery)
    || t.ownerUsername.toLowerCase().includes(tournQuery)
    || t.stage.toLowerCase().replaceAll('_', ' ').includes(tournQuery),
  );

  return (
    <>
      <header className="topbar">
        <div className="inner">
          <Link to="/admin" aria-label="BoliBuzz admin home">
            <BrandMark />
          </Link>
          <div className="row">
            <Link className="button secondary sm" to="/change-password">Change password</Link>
            <SignOutButton />
          </div>
        </div>
      </header>
      <main className="page admin-dashboard">
        <div className="admin-dashboard-heading">
          <div>
            <div className="eyebrow">Platform governance</div>
            <h1>Admin overview</h1>
            <p className="muted">A clear view of organizer access, account recovery, and tournaments across BoliBuzz.</p>
          </div>
          <div className="admin-scope-badge"><span aria-hidden="true">◆</span><div><strong>Platform admin</strong><small>Governance access</small></div></div>
        </div>

        <section className="admin-welcome" aria-label="Platform administration">
          <div className="admin-welcome-copy">
            <span className="admin-welcome-kicker">Control room</span>
            <h2>Keep tournament access in good shape.</h2>
            <p>Manage organizer accounts, handle password recovery, and review tournament activity from one place.</p>
          </div>
          <nav className="admin-shortcuts" aria-label="Admin shortcuts">
            <a href="#organizers"><span className="admin-shortcut-icon" aria-hidden="true">♙</span><span><strong>Organizers</strong><small>Review account access</small></span><span className="admin-shortcut-arrow" aria-hidden="true">↘</span></a>
            <a href="#password-resets"><span className="admin-shortcut-icon" aria-hidden="true">⌁</span><span><strong>Password resets</strong><small>Review recovery requests</small></span><span className="admin-shortcut-arrow" aria-hidden="true">↘</span></a>
            <a href="#tournaments"><span className="admin-shortcut-icon" aria-hidden="true">▦</span><span><strong>Tournaments</strong><small>Browse platform activity</small></span><span className="admin-shortcut-arrow" aria-hidden="true">↘</span></a>
          </nav>
        </section>

        <div className="admin-metrics" aria-label="Platform summary">
          <a className="admin-metric" href="#organizers"><span className="admin-metric-icon admin-icon-orange" aria-hidden="true">♙</span><span className="admin-metric-label">Organizer accounts</span><strong>{list.data?.length ?? '—'}</strong><small>{list.data?.filter((o) => !o.platformAdmin && o.status === 'ACTIVE').length ?? '—'} active organizers</small></a>
          <a className={`admin-metric ${(resetRequests.data?.length ?? 0) > 0 ? 'admin-metric-attention' : ''}`} href="#password-resets"><span className="admin-metric-icon admin-icon-gold" aria-hidden="true">⌁</span><span className="admin-metric-label">Reset requests</span><strong>{resetRequests.data?.length ?? '—'}</strong><small>{(resetRequests.data?.length ?? 0) > 0 ? 'Waiting for review' : 'No requests waiting'}</small></a>
          <a className="admin-metric" href="#tournaments"><span className="admin-metric-icon admin-icon-blue" aria-hidden="true">▦</span><span className="admin-metric-label">Tournaments</span><strong>{all.data?.length ?? '—'}</strong><small>Across all organizers</small></a>
          <a className="admin-metric" href="#organizers"><span className="admin-metric-icon admin-icon-green" aria-hidden="true">✓</span><span className="admin-metric-label">Disabled accounts</span><strong>{list.data?.filter((o) => !o.platformAdmin && o.status !== 'ACTIVE').length ?? '—'}</strong><small>Organizer access paused</small></a>
        </div>

        {error && <div className="alert error" role="alert">{error}</div>}
        {shown && <ActionLinkDialog link={shown} onDone={() => setShown(null)} />}
        {confirmDialog && (
          <ConfirmActionDialog dialog={confirmDialog} busy={busy} onCancel={() => setConfirmDialog(null)} />
        )}
        {deleteTarget && (
          <DeleteTournamentDialog
            tournament={deleteTarget}
            busy={busy}
            onCancel={() => setDeleteTarget(null)}
            onConfirm={async (confirmName, reason) => {
              await act(async () => {
                const r = await api<{ exportFile: string; backupFile: string }>(`/api/v1/admin/tournaments/${deleteTarget.id}/delete`, {
                  method: 'POST',
                  body: { confirmName, reason },
                });
                const name = deleteTarget.name;
                setDeleteTarget(null);
                setDeleteResult({ name, exportFile: r.exportFile, backupFile: r.backupFile });
              });
            }}
          />
        )}
        {deleteResult && <DeleteResultDialog result={deleteResult} onDone={() => setDeleteResult(null)} />}

        {(resetRequests.isError || list.isError || all.isError) && (
          <div className="alert error" role="alert">
            {errText(resetRequests.error ?? list.error ?? all.error)}
          </div>
        )}
        <section className="admin-section" id="password-resets">
          <div className="admin-section-heading">
            <div><span className="admin-section-kicker">Account recovery</span><h2>Password reset requests</h2><p>Review organizer requests and issue a secure, one-time reset link.</p></div>
            <span className={`admin-count-pill ${(resetRequests.data?.length ?? 0) > 0 ? 'needs-review' : ''}`}>{resetRequests.data?.length ?? '—'} pending</span>
          </div>
          {(resetRequests.data?.length ?? 0) === 0 && !resetRequests.isLoading && !resetRequests.isError && (
            <div className="admin-empty-panel"><span className="admin-empty-icon" aria-hidden="true">✓</span><div><strong>Recovery queue is clear</strong><p>New organizer password requests will appear here for review.</p></div></div>
          )}
          {resetRequests.data?.map((req) => (
              <div key={req.id} className="admin-record-card admin-reset-card">
                <div className="admin-person"><span className="admin-avatar">{req.displayName.trim().charAt(0).toUpperCase()}</span><div><div className="admin-person-name">{req.displayName}<span className="status-pill warn">Pending</span></div><div className="admin-person-meta"><span className="mono">@{req.username}</span><span>Requested {new Date(req.createdAt).toLocaleString('en-IN')}</span></div></div></div>
                <div className="admin-record-actions">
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
                    onClick={() => setConfirmDialog({
                      title: 'Dismiss reset request?',
                      message: `Dismiss the password reset request for @${req.username}?`,
                      confirmLabel: 'Dismiss',
                      onConfirm: async () => {
                        await act(() => api(`/api/v1/admin/password-reset-requests/${req.id}/dismiss`, { method: 'POST' }));
                        setConfirmDialog(null);
                      },
                    })}
                  >
                    Dismiss
                  </button>
                </div>
              </div>
          ))}
        </section>

        <section className="admin-section" id="organizers">
          <div className="admin-section-heading">
            <div><span className="admin-section-kicker">People and permissions</span><h2>Organizer accounts</h2><p>Account controls for the people who create and run tournaments.</p></div>
            <div className="row" style={{ gap: '0.5rem', flexWrap: 'wrap' }}>
              <input
                type="search"
                aria-label="Search organizers"
                placeholder="Search organizers…"
                value={organizerSearch}
                onChange={(e) => setOrganizerSearch(e.target.value)}
                style={{ width: 'min(220px, 100%)', minHeight: '36px', padding: '0.35rem 0.65rem' }}
              />
              <a className="button secondary sm" href="#add-organizer">＋ Add organizer</a>
            </div>
          </div>
          {list.isLoading && <div className="admin-empty-panel"><span className="admin-loading-dot" aria-hidden="true" /><div><strong>Loading accounts</strong><p>Getting the latest organizer access details.</p></div></div>}
          {list.data?.length === 0 && (
            <div className="admin-empty-panel"><span className="admin-empty-icon" aria-hidden="true">＋</span><div><strong>No organizers yet</strong><p>Create an organizer account to get started.</p></div><a className="button sm" href="#add-organizer">Add organizer</a></div>
          )}
          {(list.data?.length ?? 0) > 0 && filteredOrganizers.length === 0 && (
            <div className="admin-empty-panel"><div><strong>No matching organizers</strong><p>Try a different name or username.</p></div></div>
          )}
          {filteredOrganizers.map((o) => (
            <div key={o.id} className="admin-record-card admin-organizer-card">
              <div className="admin-person"><span className={`admin-avatar ${o.platformAdmin ? 'admin-avatar-gold' : ''}`}>{o.displayName.trim().charAt(0).toUpperCase()}</span><div><div className="admin-person-name">{o.displayName}{o.platformAdmin && <span className="status-pill warn">Platform admin</span>}</div><div className="admin-person-meta"><span className="mono">@{o.username}</span><span>{o.platformAdmin ? 'Governance access' : `${o.tournaments} ${o.tournaments === 1 ? 'tournament' : 'tournaments'}`}</span></div></div></div>
              <div className="admin-account-status"><span className={`admin-status-mark ${o.status === 'ACTIVE' ? 'is-active' : 'is-disabled'}`} /><span>{o.status === 'ACTIVE' ? 'Active' : 'Disabled'}</span></div>
              {!o.platformAdmin && (
              <div className="admin-record-actions">
                <button
                  className="secondary sm"
                  disabled={busy || o.status !== 'ACTIVE'}
                  onClick={() => setConfirmDialog({
                    title: 'Reset organizer password?',
                    message: `Reset @${o.username}'s password? Their open sessions end immediately and you'll get a one-time reset link.`,
                    confirmLabel: 'Reset password',
                    onConfirm: async () => {
                      await act(async () => setShown(await api<ActionLink>(`/api/v1/admin/organizers/${o.id}/reset-password`, { method: 'POST' })));
                      setConfirmDialog(null);
                    },
                  })}
                >
                  Reset password
                </button>
                {o.status === 'ACTIVE'
                  ? (
                    <button
                      className="danger sm"
                      disabled={busy}
                      onClick={() => setConfirmDialog({
                        title: 'Disable organizer?',
                        message: `Disable @${o.username}? They will be signed out immediately and cannot access their tournaments until re-enabled.`,
                        confirmLabel: 'Disable',
                        danger: true,
                        onConfirm: async () => {
                          await act(() => api(`/api/v1/admin/organizers/${o.id}/disable`, { method: 'POST' }));
                          setConfirmDialog(null);
                        },
                      })}
                    >
                      Disable
                    </button>
                  )
                  : <button className="secondary sm" disabled={busy} onClick={() => act(() => api(`/api/v1/admin/organizers/${o.id}/enable`, { method: 'POST' }))}>Enable</button>}
              </div>
              )}
            </div>
          ))}
        </section>

        <section className="admin-create-panel" id="add-organizer">
          <div className="admin-create-copy"><span className="admin-section-kicker">Grow the organizer team</span><h2>Add an organizer</h2><p>Create an account and share its one-time setup link with the organizer. The link expires after 24 hours.</p><div className="admin-security-note"><span aria-hidden="true">⌑</span><span>Setup links are private and can only be used once.</span></div></div>
          <form className="admin-create-form" onSubmit={submit}>
            {create.error && <div className="alert error" role="alert">{errText(create.error)}</div>}
            <div className="field"><label htmlFor="ou">Username</label><input id="ou" autoCapitalize="none" value={form.username} onChange={(e) => setForm({ ...form, username: e.target.value })} required /></div>
            <div className="field"><label htmlFor="od">Name</label><input id="od" value={form.displayName} onChange={(e) => setForm({ ...form, displayName: e.target.value })} required /></div>
            <div className="field admin-phone-field"><label htmlFor="op">Phone <span className="muted">(private, optional)</span></label><input id="op" inputMode="tel" value={form.phone} onChange={(e) => setForm({ ...form, phone: e.target.value })} /></div>
            <button type="submit" disabled={create.isPending}>{create.isPending ? 'Creating account…' : 'Create organizer & get setup link'}</button>
          </form>
        </section>

        <section className="admin-section" id="tournaments">
          <div className="admin-section-heading">
            <div><span className="admin-section-kicker">Platform activity</span><h2>All tournaments</h2><p>Read-only tournament access across organizer accounts.</p></div>
            <div className="row" style={{ gap: '0.5rem', flexWrap: 'wrap' }}>
              <input
                type="search"
                aria-label="Search tournaments"
                placeholder="Search tournaments…"
                value={tournamentSearch}
                onChange={(e) => setTournamentSearch(e.target.value)}
                style={{ width: 'min(220px, 100%)', minHeight: '36px', padding: '0.35rem 0.65rem' }}
              />
              <span className="admin-count-pill">{all.data?.length ?? '—'} total</span>
            </div>
          </div>
          {all.isLoading && <div className="admin-empty-panel"><span className="admin-loading-dot" aria-hidden="true" /><div><strong>Loading tournaments</strong><p>Fetching platform activity.</p></div></div>}
          {all.data?.length === 0 && <div className="admin-empty-panel"><span className="admin-empty-icon" aria-hidden="true">▦</span><div><strong>No tournaments yet</strong><p>Tournaments will appear here after an organizer creates one.</p></div></div>}
          {(all.data?.length ?? 0) > 0 && filteredTournaments.length === 0 && (
            <div className="admin-empty-panel"><div><strong>No matching tournaments</strong><p>Try a different tournament name, owner, or stage.</p></div></div>
          )}
          {filteredTournaments.map((t) => (
            <div key={t.id} className="admin-record-card admin-tournament-card">
              <span className="admin-tournament-icon" aria-hidden="true">▦</span>
              <div className="admin-tournament-main"><strong>{t.name}</strong><div className="admin-person-meta"><span>Owner @{t.ownerUsername}</span><span>{new Date(t.createdAt).toLocaleDateString('en-IN')}</span></div></div>
              <div className="admin-tournament-tags"><span className="status-pill">{t.stage.replaceAll('_', ' ')}</span><span className={`status-pill ${t.status === 'ACTIVE' ? 'ok' : ''}`}>{t.status}</span></div>
              <div className="admin-record-actions"><Link className="button secondary sm" to={`/t/${t.id}`}>View tournament</Link><button className="danger sm" disabled={busy} onClick={() => setDeleteTarget(t)}>Delete</button></div>
            </div>
          ))}
        </section>
      </main>
    </>
  );
}
