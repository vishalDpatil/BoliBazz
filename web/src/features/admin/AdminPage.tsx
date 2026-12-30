import { useState, type FormEvent } from 'react';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { Link } from 'react-router-dom';
import { api, ApiError, type ActionLink, type AdminTournament, type OrganizerRow, type ResetRequestRow } from '../../api';
import { ActionLinkDialog, BrandMark, SignOutButton } from '../../shared/ui/components';
import { useMe } from '../auth/useMe';
import {
  AddOrganizerDialog,
  ConfirmActionDialog,
  DeleteResultDialog,
  DeleteTournamentDialog,
  type ConfirmDialogState,
} from './AdminDialogs';

const errText = (e: unknown) => (e instanceof ApiError ? e.message : 'Something went wrong.');

function ShieldIcon() {
  return (
    <svg width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true">
      <path d="M12 2 4 5v6c0 5 3.4 9.3 8 11 4.6-1.7 8-6 8-11V5l-8-3z" />
      <path d="m9 12 2 2 4-4" />
    </svg>
  );
}
function UsersIcon() {
  return (
    <svg width="17" height="17" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true">
      <path d="M16 21v-2a4 4 0 0 0-4-4H6a4 4 0 0 0-4 4v2" />
      <circle cx="9" cy="7" r="4" />
      <path d="M22 21v-2a4 4 0 0 0-3-3.87" />
      <path d="M16 3.13a4 4 0 0 1 0 7.75" />
    </svg>
  );
}
function KeyIcon() {
  return (
    <svg width="17" height="17" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true">
      <circle cx="7.5" cy="15.5" r="4.5" />
      <path d="m10.7 12.3 9.3-9.3" />
      <path d="m17 6 3 3" />
      <path d="m14.5 8.5 2.5 2.5" />
    </svg>
  );
}
function TrophyGridIcon() {
  return (
    <svg width="17" height="17" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true">
      <rect x="3" y="3" width="7" height="7" rx="1.5" />
      <rect x="14" y="3" width="7" height="7" rx="1.5" />
      <rect x="3" y="14" width="7" height="7" rx="1.5" />
      <rect x="14" y="14" width="7" height="7" rx="1.5" />
    </svg>
  );
}
function CheckIcon() {
  return (
    <svg width="17" height="17" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2.2" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true">
      <path d="M20 6 9 17l-5-5" />
    </svg>
  );
}
function ArrowRightIcon() {
  return (
    <svg width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true">
      <path d="M7 17 17 7" />
      <path d="M9 7h8v8" />
    </svg>
  );
}
function PlusIcon() {
  return (
    <svg width="15" height="15" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2.2" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true">
      <path d="M12 5v14" />
      <path d="M5 12h14" />
    </svg>
  );
}

export function AdminPage() {
  const qc = useQueryClient();
  const me = useMe();
  const list = useQuery({ queryKey: ['organizers'], queryFn: () => api<OrganizerRow[]>('/api/v1/admin/organizers') });
  const resetRequests = useQuery({
    queryKey: ['password-reset-requests'],
    queryFn: () => api<ResetRequestRow[]>('/api/v1/admin/password-reset-requests'),
  });
  const all = useQuery({ queryKey: ['admin-tournaments'], queryFn: () => api<AdminTournament[]>('/api/v1/admin/tournaments') });
  const [form, setForm] = useState({ username: '', displayName: '', phone: '' });
  const [addOpen, setAddOpen] = useState(false);
  const [shown, setShown] = useState<ActionLink | null>(null);
  const [confirmDialog, setConfirmDialog] = useState<ConfirmDialogState | null>(null);
  const [deleteTarget, setDeleteTarget] = useState<AdminTournament | null>(null);
  const [deleteResult, setDeleteResult] = useState<{ name: string; exportFile: string; backupFile: string } | null>(null);
  const [organizerSearch, setOrganizerSearch] = useState('');
  const [organizerStatus, setOrganizerStatus] = useState<'ALL' | 'ACTIVE' | 'DISABLED'>('ALL');
  const [tournamentSearch, setTournamentSearch] = useState('');
  const [tournamentStatus, setTournamentStatus] = useState<'ALL' | 'ACTIVE' | 'ARCHIVED'>('ALL');
  const [notice, setNotice] = useState<string | null>(null);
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
      setAddOpen(false);
      setShown(link);
      setNotice(`Created @${link.username}. Share the one-time setup link before closing.`);
      setForm({ username: '', displayName: '', phone: '' });
      refresh();
    },
  });

  async function act(fn: () => Promise<unknown>, successMessage?: string) {
    if (busy) return;
    setError(null);
    setNotice(null);
    setBusy(true);
    try {
      await fn();
      if (successMessage) setNotice(successMessage);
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

  function openAddOrganizer() {
    create.reset();
    setAddOpen(true);
  }

  const orgQuery = organizerSearch.trim().toLowerCase();
  const filteredOrganizers = (list.data ?? []).filter((o) => {
    const matchesSearch = !orgQuery || o.username.toLowerCase().includes(orgQuery) || o.displayName.toLowerCase().includes(orgQuery);
    const matchesStatus = organizerStatus === 'ALL'
      || (organizerStatus === 'ACTIVE' && o.status === 'ACTIVE')
      || (organizerStatus === 'DISABLED' && o.status !== 'ACTIVE');
    return matchesSearch && matchesStatus;
  });
  const tournQuery = tournamentSearch.trim().toLowerCase();
  const filteredTournaments = (all.data ?? []).filter((t) => {
    const matchesSearch = !tournQuery
      || t.name.toLowerCase().includes(tournQuery)
      || t.ownerUsername.toLowerCase().includes(tournQuery)
      || t.stage.toLowerCase().replaceAll('_', ' ').includes(tournQuery);
    const matchesStatus = tournamentStatus === 'ALL'
      || (tournamentStatus === 'ACTIVE' && t.status === 'ACTIVE')
      || (tournamentStatus === 'ARCHIVED' && t.status !== 'ACTIVE');
    return matchesSearch && matchesStatus;
  });

  const activeOrganizersCount = list.data?.filter((o) => !o.platformAdmin && o.status === 'ACTIVE').length;
  const disabledOrganizersCount = list.data?.filter((o) => !o.platformAdmin && o.status !== 'ACTIVE').length;

  return (
    <>
      <header className="topbar">
        <div className="inner">
          <Link to="/admin" aria-label="BoliBuzz admin home">
            <BrandMark />
          </Link>
          <div className="row">
            {me.data?.username && <span className="admin-topbar-user mono">@{me.data.username}</span>}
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
          <div className="admin-scope-badge"><span><ShieldIcon /></span><div><strong>Platform admin</strong><small>Governance access</small></div></div>
        </div>

        <section className="admin-welcome" aria-label="Platform administration">
          <div className="admin-welcome-copy">
            <span className="admin-welcome-kicker">Control room</span>
            <h2>Keep tournament access in good shape.</h2>
            <p>Manage organizer accounts, handle password recovery, and review tournament activity from one place.</p>
          </div>
          <nav className="admin-shortcuts" aria-label="Admin shortcuts">
            <a href="#organizers"><span className="admin-shortcut-icon"><UsersIcon /></span><span><strong>Organizers</strong><small>Review account access</small></span><span className="admin-shortcut-arrow"><ArrowRightIcon /></span></a>
            <a href="#password-resets"><span className="admin-shortcut-icon"><KeyIcon /></span><span><strong>Password resets</strong><small>Review recovery requests</small></span><span className="admin-shortcut-arrow"><ArrowRightIcon /></span></a>
            <a href="#tournaments"><span className="admin-shortcut-icon"><TrophyGridIcon /></span><span><strong>Tournaments</strong><small>Browse platform activity</small></span><span className="admin-shortcut-arrow"><ArrowRightIcon /></span></a>
          </nav>
        </section>

        <div className="admin-metrics" aria-label="Platform summary">
          <a className="admin-metric" href="#organizers" onClick={() => setOrganizerStatus('ALL')}><span className="admin-metric-icon admin-icon-orange"><UsersIcon /></span><span className="admin-metric-label">Organizer accounts</span><strong>{list.data?.length ?? '—'}</strong><small>{activeOrganizersCount !== undefined ? `${activeOrganizersCount} active ${activeOrganizersCount === 1 ? 'organizer' : 'organizers'}` : '—'}</small></a>
          <a className={`admin-metric ${(resetRequests.data?.length ?? 0) > 0 ? 'admin-metric-attention' : ''}`} href="#password-resets"><span className="admin-metric-icon admin-icon-gold"><KeyIcon /></span><span className="admin-metric-label">Reset requests</span><strong>{resetRequests.data?.length ?? '—'}</strong><small>{(resetRequests.data?.length ?? 0) > 0 ? 'Waiting for review' : 'No requests waiting'}</small></a>
          <a className="admin-metric" href="#tournaments" onClick={() => setTournamentStatus('ALL')}><span className="admin-metric-icon admin-icon-blue"><TrophyGridIcon /></span><span className="admin-metric-label">Tournaments</span><strong>{all.data?.length ?? '—'}</strong><small>Across all organizers</small></a>
          <a className="admin-metric" href="#organizers" onClick={() => setOrganizerStatus('DISABLED')}><span className="admin-metric-icon admin-icon-green"><CheckIcon /></span><span className="admin-metric-label">Disabled accounts</span><strong>{disabledOrganizersCount ?? '—'}</strong><small>Organizer access paused</small></a>
        </div>

        {notice && (
          <div className="alert ok admin-notice" role="status">
            <span>{notice}</span>
            <button type="button" className="secondary sm" onClick={() => setNotice(null)} aria-label="Dismiss message">Dismiss</button>
          </div>
        )}
        {error && <div className="alert error" role="alert">{error}</div>}
        {shown && <ActionLinkDialog link={shown} onDone={() => setShown(null)} />}
        {addOpen && (
          <AddOrganizerDialog
            form={form}
            busy={create.isPending}
            error={create.error ? errText(create.error) : null}
            onChange={setForm}
            onCancel={() => setAddOpen(false)}
            onSubmit={submit}
          />
        )}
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
                setNotice(`Deleted "${name}". Safety copies saved.`);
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
            <div className="admin-empty-panel"><span className="admin-empty-icon"><CheckIcon /></span><div><strong>Recovery queue is clear</strong><p>New organizer password requests will appear here for review.</p></div></div>
          )}
          {resetRequests.data?.map((req) => (
              <div key={req.id} className="admin-record-card admin-reset-card">
                <div className="admin-person"><span className="admin-avatar">{req.displayName.trim().charAt(0).toUpperCase()}</span><div><div className="admin-person-name">{req.displayName}<span className="status-pill warn">Pending</span></div><div className="admin-person-meta"><span className="mono">@{req.username}</span><span>Requested {new Date(req.createdAt).toLocaleString('en-IN')}</span></div></div></div>
                <div className="admin-record-actions">
                  <button
                    className="sm"
                    disabled={busy}
                    onClick={() => act(
                      async () => setShown(await api<ActionLink>(`/api/v1/admin/password-reset-requests/${req.id}/reset`, { method: 'POST' })),
                      `Reset link generated for @${req.username}.`,
                    )}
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
                        await act(
                          () => api(`/api/v1/admin/password-reset-requests/${req.id}/dismiss`, { method: 'POST' }),
                          `Dismissed reset request for @${req.username}.`,
                        );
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
            <div className="admin-section-toolbar">
              <input
                className="admin-search-input"
                type="search"
                aria-label="Search organizers"
                placeholder="Search organizers…"
                value={organizerSearch}
                onChange={(e) => setOrganizerSearch(e.target.value)}
              />
              <button type="button" className="sm" onClick={openAddOrganizer}><PlusIcon /> Add organizer</button>
            </div>
          </div>
          {(list.data?.length ?? 0) > 0 && (
            <div className="admin-filter-pills" role="group" aria-label="Filter organizers by status">
              {(['ALL', 'ACTIVE', 'DISABLED'] as const).map((status) => (
                <button
                  key={status}
                  type="button"
                  className={`admin-filter-pill ${organizerStatus === status ? 'is-active' : ''}`}
                  aria-pressed={organizerStatus === status}
                  onClick={() => setOrganizerStatus(status)}
                >
                  {status === 'ALL' ? 'All' : status === 'ACTIVE' ? 'Active' : 'Disabled'}
                </button>
              ))}
            </div>
          )}
          {list.isLoading && <div className="admin-empty-panel"><span className="admin-loading-dot" aria-hidden="true" /><div><strong>Loading accounts</strong><p>Getting the latest organizer access details.</p></div></div>}
          {list.data?.length === 0 && (
            <div className="admin-empty-panel"><span className="admin-empty-icon"><PlusIcon /></span><div><strong>No organizers yet</strong><p>Create an organizer account to get started.</p></div><button type="button" className="sm" onClick={openAddOrganizer}>Add organizer</button></div>
          )}
          {(list.data?.length ?? 0) > 0 && filteredOrganizers.length === 0 && (
            <div className="admin-empty-panel"><div><strong>No matching organizers</strong><p>Try a different name, username, or status filter.</p></div></div>
          )}
          {filteredOrganizers.map((o) => {
            const isSelf = Boolean(me.data?.username && o.username === me.data.username);
            return (
            <div key={o.id} className="admin-record-card admin-organizer-card">
              <div className="admin-person"><span className={`admin-avatar ${o.platformAdmin ? 'admin-avatar-gold' : ''}`}>{o.displayName.trim().charAt(0).toUpperCase()}</span><div><div className="admin-person-name">{o.displayName}{o.platformAdmin && <span className="status-pill warn">Platform admin</span>}{isSelf && <span className="admin-you-pill">Your account</span>}</div><div className="admin-person-meta"><span className="mono">@{o.username}</span><span>{o.platformAdmin ? 'Governance access' : `${o.tournaments} ${o.tournaments === 1 ? 'tournament' : 'tournaments'}`}</span></div></div></div>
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
                      await act(
                        async () => setShown(await api<ActionLink>(`/api/v1/admin/organizers/${o.id}/reset-password`, { method: 'POST' })),
                        `Password reset link generated for @${o.username}.`,
                      );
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
                          await act(
                            () => api(`/api/v1/admin/organizers/${o.id}/disable`, { method: 'POST' }),
                            `Disabled @${o.username}.`,
                          );
                          setConfirmDialog(null);
                        },
                      })}
                    >
                      Disable
                    </button>
                  )
                  : <button className="secondary sm" disabled={busy} onClick={() => act(() => api(`/api/v1/admin/organizers/${o.id}/enable`, { method: 'POST' }), `Enabled @${o.username}.`)}>Enable</button>}
              </div>
              )}
            </div>
            );
          })}
        </section>

        <section className="admin-section" id="tournaments">
          <div className="admin-section-heading">
            <div><span className="admin-section-kicker">Platform activity</span><h2>All tournaments</h2><p>Read-only tournament access across organizer accounts.</p></div>
            <div className="admin-section-toolbar">
              <input
                className="admin-search-input"
                type="search"
                aria-label="Search tournaments"
                placeholder="Search tournaments…"
                value={tournamentSearch}
                onChange={(e) => setTournamentSearch(e.target.value)}
              />
              <span className="admin-count-pill">{all.data?.length ?? '—'} total</span>
            </div>
          </div>
          {(all.data?.length ?? 0) > 0 && (
            <div className="admin-filter-pills" role="group" aria-label="Filter tournaments by status">
              {(['ALL', 'ACTIVE', 'ARCHIVED'] as const).map((status) => (
                <button
                  key={status}
                  type="button"
                  className={`admin-filter-pill ${tournamentStatus === status ? 'is-active' : ''}`}
                  aria-pressed={tournamentStatus === status}
                  onClick={() => setTournamentStatus(status)}
                >
                  {status === 'ALL' ? 'All' : status === 'ACTIVE' ? 'Active' : 'Archived'}
                </button>
              ))}
            </div>
          )}
          {all.isLoading && <div className="admin-empty-panel"><span className="admin-loading-dot" aria-hidden="true" /><div><strong>Loading tournaments</strong><p>Fetching platform activity.</p></div></div>}
          {all.data?.length === 0 && <div className="admin-empty-panel"><span className="admin-empty-icon"><TrophyGridIcon /></span><div><strong>No tournaments yet</strong><p>Tournaments will appear here after an organizer creates one.</p></div></div>}
          {(all.data?.length ?? 0) > 0 && filteredTournaments.length === 0 && (
            <div className="admin-empty-panel"><div><strong>No matching tournaments</strong><p>Try a different tournament name, owner, or stage.</p></div></div>
          )}
          {filteredTournaments.map((t) => (
            <div key={t.id} className="admin-record-card admin-tournament-card">
              <span className="admin-tournament-icon"><TrophyGridIcon /></span>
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
