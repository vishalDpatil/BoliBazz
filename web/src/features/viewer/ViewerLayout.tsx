import { useQuery } from '@tanstack/react-query';
import { Link, NavLink, Outlet, useParams } from 'react-router-dom';
import { api, ApiError, type PublicSummary } from '../../api';
import { BrandMark } from '../../shared/ui/components';
import { useTournamentStream } from './useTournamentStream';

/** S34: unified viewer portal shell (`/v/{code}/*`) with live SSE status indicator, section tabs, and mobile bottom dock. */
export function ViewerLayout() {
  const { code } = useParams();
  const enc = encodeURIComponent(code ?? '');
  const summary = useQuery({
    queryKey: ['viewer', code],
    queryFn: () => api<PublicSummary>(`/api/v1/viewer/${enc}`),
    staleTime: 30_000,
  });
  const streamStatus = useTournamentStream(summary.data ? code : undefined);

  if (summary.error) {
    return (
      <main className="page narrow">
        <h1>Can't open this tournament</h1>
        <div className="alert error" role="alert">
          {summary.error instanceof ApiError ? summary.error.message : 'Invalid viewer code.'}
        </div>
        <Link className="button secondary" to="/v">Enter another code</Link>
      </main>
    );
  }
  if (!summary.data) {
    return (
      <main className="page narrow">
        <p className="muted">Loading tournament…</p>
      </main>
    );
  }

  const reconnecting = streamStatus === 'reconnecting';
  const isKnockout = summary.data?.format === 'KNOCKOUT';

  return (
    <div className="viewer-shell">
      <header className="viewer-topbar topbar">
        <div className="inner">
          <Link to={`/v/${enc}`} className="row" style={{ gap: '0.55rem', minWidth: 0, flex: 1, flexWrap: 'nowrap' }}>
            <BrandMark />
            <span className="muted" aria-hidden>/</span>
            <strong style={{ overflow: 'hidden', textOverflow: 'ellipsis', whiteSpace: 'nowrap' }}>
              {summary.data?.tournamentName ?? 'Tournament'}
            </strong>
          </Link>
          <div className="row" style={{ gap: '0.5rem', flexShrink: 0, flexWrap: 'nowrap' }}>
            <Link className="button secondary sm" to={`/v/${enc}/big-screen`}>Big screen</Link>
            <span className={`status-pill ${reconnecting ? 'warn' : 'live'}`}>
              <span className={`live-dot${reconnecting ? ' reconnecting' : ''}`} aria-hidden />
              {reconnecting ? 'Reconnecting…' : 'Live'}
            </span>
          </div>
        </div>
      </header>
      <main className="page viewer-page">
        <nav className="tabs" aria-label="Viewer sections">
          <NavLink className="mobile-dup" end to={`/v/${enc}`}>Overview</NavLink>
          <NavLink className="mobile-dup" to={`/v/${enc}/auction`}>Auction</NavLink>
          <NavLink className="mobile-dup" to={`/v/${enc}/squads`}>Squads</NavLink>
          <NavLink className="mobile-dup" to={`/v/${enc}/fixtures`}>Fixtures</NavLink>
          {!isKnockout && <NavLink className="mobile-dup" to={`/v/${enc}/standings`}>Standings</NavLink>}
          <NavLink to={`/v/${enc}/leaderboards`}>Leaderboards</NavLink>
          <NavLink to={`/v/${enc}/exports`}>Exports</NavLink>
        </nav>
        <Outlet />
      </main>
      <nav className="mobile-dock" aria-label="Quick viewer navigation">
        <NavLink end to={`/v/${enc}`}>
          <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" aria-hidden>
            <path d="M3 10.5 12 3l9 7.5V20a1 1 0 0 1-1 1h-5v-6H9v6H4a1 1 0 0 1-1-1z" />
          </svg>
          <span>Overview</span>
        </NavLink>
        <NavLink to={`/v/${enc}/auction`}>
          <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" aria-hidden>
            <path d="m14 5 5 5-8.5 8.5-5-5L14 5z" />
            <path d="m3 21 5-5" />
          </svg>
          <span>Auction</span>
        </NavLink>
        <NavLink to={`/v/${enc}/squads`}>
          <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" aria-hidden>
            <path d="M16 21v-2a4 4 0 0 0-4-4H6a4 4 0 0 0-4 4v2" />
            <circle cx="9" cy="7" r="4" />
            <path d="M22 21v-2a4 4 0 0 0-3-3.87" />
            <path d="M16 3.13a4 4 0 0 1 0 7.75" />
          </svg>
          <span>Squads</span>
        </NavLink>
        <NavLink to={`/v/${enc}/fixtures`}>
          <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" aria-hidden>
            <rect x="3" y="4" width="18" height="17" rx="2" />
            <path d="M8 2v4M16 2v4M3 10h18" />
          </svg>
          <span>Fixtures</span>
        </NavLink>
        {!isKnockout && (
          <NavLink to={`/v/${enc}/standings`}>
            <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" aria-hidden>
              <path d="M6 9H4.5a2.5 2.5 0 0 1 0-5H6M18 9h1.5a2.5 2.5 0 0 0 0-5H18" />
              <path d="M6 4h12v6a6 6 0 0 1-12 0V4z" />
              <path d="M12 16v4M8 20h8" />
            </svg>
            <span>Standings</span>
          </NavLink>
        )}
      </nav>
    </div>
  );
}
