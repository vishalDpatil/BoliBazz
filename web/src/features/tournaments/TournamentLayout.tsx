import { useEffect, useRef, useState } from 'react';
import { useQuery } from '@tanstack/react-query';
import { Link, NavLink, Outlet, useLocation, useNavigate, useParams } from 'react-router-dom';
import { api, ApiError, type Access, type MatchView, type TournamentDetail, type TournamentSummary } from '../../api';
import { copyText } from '../../shared/copyText';
import { BrandMark, SignOutButton } from '../../shared/ui/components';
import { useMe } from '../auth/useMe';
import { useTournamentStream } from '../viewer/useTournamentStream';
import { AdminTournamentReadOnly } from '../admin/AdminTournamentReadOnly';

/** Header with the tournament switcher (S5) and section tabs. The URL carries the current tournament. */
export function TournamentLayout() {
  const { tid } = useParams();
  const navigate = useNavigate();
  const location = useLocation();
  const me = useMe();
  const isAdmin = Boolean(me.data?.roles?.includes('PLATFORM_ADMIN'));
  const homePath = isAdmin ? '/admin' : '/';
  const list = useQuery({
    queryKey: ['tournaments'],
    queryFn: () => api<TournamentSummary[]>('/api/v1/tournaments'),
    enabled: !isAdmin,
  });
  const current = useQuery({ queryKey: ['tournament', tid], queryFn: () => api<TournamentDetail>(`/api/v1/tournaments/${tid}`) });
  const access = useQuery({ queryKey: ['access', tid], queryFn: () => api<Access>(`/api/v1/tournaments/${tid}/access`) });
  const fixtures = useQuery({
    queryKey: ['fixtures', tid],
    queryFn: () => api<MatchView[]>(`/api/v1/tournaments/${tid}/fixtures`),
    enabled: Boolean(tid),
    staleTime: 10_000,
    refetchInterval: 15_000,
  });
  const streamStatus = useTournamentStream(access.data?.viewerCode, tid);
  const reconnecting = streamStatus === 'reconnecting';
  const [copied, setCopied] = useState<'code' | 'reg' | null>(null);
  const sidebarRef = useRef<HTMLElement>(null);
  const section = location.pathname.split('/')[3] ?? 'setup';

  useEffect(() => {
    const active = sidebarRef.current?.querySelector('a.active') as HTMLElement | null;
    if (active && typeof active.scrollIntoView === 'function') {
      active.scrollIntoView({ inline: 'center', block: 'nearest' });
    }
  }, [section]);

  const allMatches = fixtures.data ?? [];
  const pendingApproval = allMatches.filter((m) => m.status === 'AWAITING_CONFIRMATION');
  const hasLiveMatch = allMatches.some((m) => m.status === 'LIVE' || m.status === 'SUPER_OVER' || m.status === 'SUSPENDED' || m.status === 'INNINGS2_SUSPENDED');
  const hasPlayedMatch = allMatches.some((m) => m.status === 'OFFICIAL' || m.status === 'LINEUPS_SET' || m.status === 'RETURNED' || m.status === 'UNDER_CORRECTION');
  const stageBadge = hasLiveMatch
    ? { label: 'Live match', tone: 'live' as const }
    : pendingApproval.length > 0
      ? { label: `${pendingApproval.length} awaiting approval`, tone: 'warn' as const }
      : hasPlayedMatch
        ? { label: 'Matches', tone: 'ok' as const }
        : allMatches.length > 0
          ? { label: 'Fixtures ready', tone: 'ok' as const }
          : current.data?.stage === 'AUCTION'
            ? { label: 'Auction', tone: 'ok' as const }
            : { label: 'Setting up', tone: 'ok' as const };

  async function copyQuick(kind: 'code' | 'reg', text: string) {
    const ok = await copyText(text);
    if (!ok) return;
    setCopied(kind);
    setTimeout(() => setCopied((c) => (c === kind ? null : c)), 2000);
  }

  if (current.error instanceof ApiError && current.error.status === 404) {
    return (
      <main className="page">
        <div className="empty-state">
          <h1>Tournament not found</h1>
          <p>
            <Link className="button secondary" to={homePath}>
              {isAdmin ? 'Back to Admin' : 'Back to my tournaments'}
            </Link>
          </p>
        </div>
      </main>
    );
  }

  return (
    <div className="organizer-shell">
      <header className="organizer-topbar">
        <div className="organizer-topbar-inner">
            <Link to={homePath} aria-label={isAdmin ? 'BoliBuzz Admin home' : 'BoliBuzz Organizer home'}>
              <BrandMark subtitle={isAdmin ? 'Admin (read-only)' : 'Organizer'} />
            </Link>
          <div className="organizer-topbar-actions">
            {isAdmin ? (
              <Link className="button secondary sm" to="/admin">← Back to Admin</Link>
            ) : (
              <label className="tournament-switcher">
                <span className="sr-only">Current tournament</span>
                <select aria-label="Current tournament" value={tid} onChange={(e) => navigate(`/t/${e.target.value}/${section}`)}>
                  {(list.data ?? []).map((t) => <option key={t.id} value={t.id}>{t.name}</option>)}
                </select>
              </label>
            )}
            <SignOutButton />
          </div>
        </div>
      </header>
      <div className="organizer-body">
        <aside ref={sidebarRef} className="organizer-sidebar" aria-label="Tournament navigation">
          <div className="sidebar-tournament">
            <span className="sidebar-kicker">{isAdmin ? 'Inspecting tournament' : 'Current tournament'}</span>
            <strong>{current.data?.name ?? 'Loading…'}</strong>
            {current.data && (
              <span className={`status-pill ${stageBadge.tone}`}>
                {stageBadge.tone === 'live' && <span className="live-dot" aria-hidden />}
                {stageBadge.label}
              </span>
            )}
          </div>
          {isAdmin ? (
            <>
              <div className="sidebar-group">
                <span className="sidebar-label">Inspect</span>
                <NavLink to="setup">Settings &amp; rules</NavLink>
                <NavLink to="teams">Teams</NavLink>
                <NavLink to="applicants">Applicants</NavLink>
                <NavLink to="auction">Auction</NavLink>
                <NavLink to="squads">Squads</NavLink>
                <NavLink to="fixtures">Fixtures</NavLink>
              </div>
              <div className="sidebar-group sidebar-group-last">
                <span className="sidebar-label">Results &amp; exports</span>
                <NavLink to="auction-history">Auction history</NavLink>
                <NavLink to="standings">Standings</NavLink>
                <NavLink to="leaderboards">Leaderboards</NavLink>
                <NavLink to="exports">Exports</NavLink>
              </div>
            </>
          ) : (
            <>
              <div className="sidebar-group">
                <span className="sidebar-label">Organize</span>
                <NavLink to="setup">Overview &amp; setup</NavLink>
                <NavLink to="teams">Teams</NavLink>
                <NavLink to="applicants">Applicants</NavLink>
                <NavLink to="access">Share &amp; access</NavLink>
              </div>
              <div className="sidebar-group">
                <span className="sidebar-label">Run tournament</span>
                <NavLink to="auction">Auction</NavLink>
                <NavLink to="auction-history">Auction history</NavLink>
                <NavLink to="squads">Squads</NavLink>
                <NavLink to="fixtures">Fixtures</NavLink>
                <NavLink to="standings">Standings</NavLink>
                <NavLink to="leaderboards">Leaderboards</NavLink>
              </div>
              <div className="sidebar-group sidebar-group-last">
                <span className="sidebar-label">More</span>
                <NavLink to="exports">Exports</NavLink>
              </div>
            </>
          )}
        </aside>
        <main className="page organizer-page">
          <div className="organizer-page-header">
            <div>
              <div className="eyebrow">{isAdmin ? 'Read-only admin view' : section === 'setup' ? 'Start here' : 'Tournament control'}</div>
              <h1>{current.data?.name ?? '…'}</h1>
            </div>
            <div className="organizer-quick-actions">
              {access.data && (
                <>
                  {isAdmin ? (
                    <span className="status-pill warn">Read-only</span>
                  ) : (
                    <>
                      <button type="button" className="secondary sm" title="Copy Tournament / Viewer Code" onClick={() => copyQuick('code', access.data!.viewerCode)} style={{ fontFamily: "'JetBrains Mono', ui-monospace, monospace" }}>
                        {copied === 'code' ? 'Code copied!' : `Code: ${access.data.viewerCode}`}
                      </button>
                      <button type="button" className="secondary sm" title="Copy Player Registration Link" onClick={() => copyQuick('reg', access.data!.registrationUrl)}>
                        {copied === 'reg' ? 'Player link copied!' : 'Copy player link'}
                      </button>
                    </>
                  )}
                  <a className="button secondary sm" href={`/v/${encodeURIComponent(access.data.viewerCode)}`} target="_blank" rel="noreferrer">Open viewer</a>
                  <span className={`status-pill ${reconnecting ? 'warn' : 'live'}`}><span className={`live-dot${reconnecting ? ' reconnecting' : ''}`} aria-hidden />{reconnecting ? 'Reconnecting…' : 'Live'}</span>
                </>
              )}
            </div>
          </div>
          {pendingApproval.length > 0 && (
            <div className="alert warn" role="status" style={{ display: 'flex', flexWrap: 'wrap', alignItems: 'center', justifyContent: 'space-between', gap: '0.6rem', marginBottom: '1rem' }}>
              <span>
                <strong>
                  {pendingApproval.length} match{pendingApproval.length === 1 ? '' : 'es'} awaiting {isAdmin ? 'organizer' : 'your'} approval
                </strong> to become Official and update standings.
              </span>
              {!isAdmin && (
                <Link className="button sm" to={`/t/${tid}/matches/${pendingApproval[0].id}/corrections`}>
                  Review &amp; confirm result →
                </Link>
              )}
            </div>
          )}
          {isAdmin && !['auction-history', 'standings', 'leaderboards', 'exports'].includes(section)
            ? <AdminTournamentReadOnly key={`${tid}:${section}`} tid={tid!} section={section} viewerCode={access.data?.viewerCode} />
            : <Outlet key={tid} />}
        </main>
      </div>
      <nav className="mobile-dock" aria-label="Quick organizer navigation">
        <NavLink to="setup">
          <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" aria-hidden>
            <circle cx="12" cy="12" r="3" />
            <path d="M19.4 15a1.65 1.65 0 0 0 .33 1.82l.06.06a2 2 0 1 1-2.83 2.83l-.06-.06a1.65 1.65 0 0 0-1.82-.33 1.65 1.65 0 0 0-1 1.51V21a2 2 0 0 1-4 0v-.09a1.65 1.65 0 0 0-1-1.51 1.65 1.65 0 0 0-1.82.33l-.06.06a2 2 0 1 1-2.83-2.83l.06-.06a1.65 1.65 0 0 0 .33-1.82 1.65 1.65 0 0 0-1.51-1H3a2 2 0 0 1 0-4h.09a1.65 1.65 0 0 0 1.51-1 1.65 1.65 0 0 0-.33-1.82l-.06-.06a2 2 0 1 1 2.83-2.83l.06.06a1.65 1.65 0 0 0 1.82.33H9a1.65 1.65 0 0 0 1-1.51V3a2 2 0 0 1 4 0v.09a1.65 1.65 0 0 0 1 1.51 1.65 1.65 0 0 0 1.82-.33l.06-.06a2 2 0 1 1 2.83 2.83l-.06.06a1.65 1.65 0 0 0-.33 1.82V9c.26.6.79 1.02 1.51 1H21a2 2 0 0 1 0 4h-.09a1.65 1.65 0 0 0-1.51 1z" />
          </svg>
          <span>{isAdmin ? 'Rules' : 'Setup'}</span>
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
    </div>
  );
}
