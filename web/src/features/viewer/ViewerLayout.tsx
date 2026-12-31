import { useEffect } from 'react';
import { useQuery } from '@tanstack/react-query';
import { Link, NavLink, Outlet, useLocation, useParams } from 'react-router-dom';
import { api, ApiError, type PublicSummary } from '../../api';
import { BrandMark } from '../../shared/ui/components';
import { useTournamentStream } from './useTournamentStream';
import { ViewerShare } from './ViewerShare';

const sections = [
  ['', 'Home', 'M3 10.5 12 3l9 7.5V21h-6v-6H9v6H3z'],
  ['fixtures', 'Matches', 'M3 5h18v16H3zM8 2v6M16 2v6M3 11h18'],
  ['squads', 'Teams', 'M2 21v-2a4 4 0 0 1 4-4h6a4 4 0 0 1 4 4v2M5 7a4 4 0 1 0 8 0 4 4 0 1 0-8 0M17 3a4 4 0 0 1 0 8M19 15q3 1 3 6'],
  ['standings', 'Points', 'M6 9H4a2.5 2.5 0 0 1 0-5h2M18 9h2a2.5 2.5 0 0 0 0-5h-2M6 4h12v6a6 6 0 0 1-12 0zM12 16v4M8 20h8'],
  ['leaderboards', 'Stats', 'M3 3v18h18M8 17v-6M13 17V4M18 17V8'],
];

export function ViewerLayout() {
  const { code = '' } = useParams();
  const { pathname } = useLocation();
  const enc = encodeURIComponent(code);
  const base = '/v/' + enc;
  const onMatchDetail = pathname.includes('/matches/');
  const summary = useQuery({
    queryKey: ['viewer', code],
    queryFn: () => api<PublicSummary>('/api/v1/viewer/' + enc),
    staleTime: 30_000,
  });
  const streamStatus = useTournamentStream(summary.data ? code : undefined);
  const name = summary.data?.tournamentName;
  useEffect(() => {
    if (!name || !/^[a-z0-9]{8}$/i.test(code)) return;
    try { sessionStorage.setItem('recentViewer', JSON.stringify({ code, name })); }
    catch { /* Browsing without storage is supported. */ }
  }, [code, name]);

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
  if (!summary.data) return <main className="page narrow"><p role="status">Loading tournament…</p></main>;

  const online = streamStatus === 'live';
  const primary = sections.map(([path, title, icon]) => (
    <NavLink
      key={path}
      end={!path}
      className={path === 'fixtures' && onMatchDetail ? 'active' : undefined}
      to={path ? base + '/' + path : base}
    >
      <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" strokeLinejoin="round" strokeLinecap="round" aria-hidden>
        <path d={icon} />
      </svg>
      <span>{path === 'standings' && summary.data?.format === 'KNOCKOUT' ? 'Bracket' : title}</span>
    </NavLink>
  ));
  return (
    <div className="viewer-shell">
      <header className="viewer-topbar topbar">
        <div className="inner">
          <Link to="/v" aria-label="BoliBuzz · Change tournament"><BrandMark /></Link>
          <Link className="viewer-title" to={base}>{name}</Link>
          <span className={online ? 'status-pill live' : 'status-pill warn'} role="status">
            <span className={online ? 'live-dot' : 'live-dot reconnecting'} aria-hidden />
            {online ? 'Live' : streamStatus === 'connecting' ? 'Connecting' : 'Reconnecting…'}
          </span>
          <ViewerShare key={code} code={code} name={name ?? 'Tournament'} />
        </div>
      </header>
      <main className="page viewer-page">
        <nav className="tabs viewer-tabs" aria-label="Viewer sections">
          {primary}
          <NavLink to={base + '/auction'}>Auction</NavLink>
          <NavLink to={base + '/exports'}>Exports</NavLink>
          <Link to={base + '/big-screen'}>Big screen</Link>
        </nav>
        <Outlet key={code} />
      </main>
      <nav className="mobile-dock" aria-label="Quick viewer navigation">{primary}</nav>
    </div>
  );
}
