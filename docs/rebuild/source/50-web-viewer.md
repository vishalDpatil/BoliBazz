# Frontend source: web/src/features/viewer

Part of the BoliBazz full-source export. Each file below is exact. Recreate with `python docs/rebuild/restore_from_docs.py <folder>` or copy by hand.

| File | Lines |
|---|---|
| `web/src/features/viewer/PublicSquadsPage.tsx` | 318 |
| `web/src/features/viewer/ViewerEntryPage.tsx` | 51 |
| `web/src/features/viewer/ViewerLayout.tsx` | 103 |
| `web/src/features/viewer/ViewerOverviewPage.tsx` | 149 |
| `web/src/features/viewer/squads.css` | 499 |
| `web/src/features/viewer/useTournamentStream.ts` | 77 |

<!-- FILE: web/src/features/viewer/PublicSquadsPage.tsx -->
### `web/src/features/viewer/PublicSquadsPage.tsx`
```tsx
import { useMemo, useState, type CSSProperties } from 'react';
import { keepPreviousData, useQuery } from '@tanstack/react-query';
import { useParams } from 'react-router-dom';
import { api, type PublicSquadView } from '../../api';
import '../scoring/match-center.css';
import './squads.css';

const ROLE_ORDER: Record<string, number> = { BATSMAN: 0, ALL_ROUNDER: 1, BOWLER: 2 };
const SHORT_ROLE: Record<string, string> = { BATSMAN: 'Bat', BOWLER: 'Bowl', ALL_ROUNDER: 'AR' };

const TEAM_PALETTE = [
  { accent: '#10b981', glow: 'rgba(16, 185, 129, 0.16)' },
  { accent: '#38bdf8', glow: 'rgba(56, 189, 248, 0.16)' },
  { accent: '#f59e0b', glow: 'rgba(245, 158, 11, 0.16)' },
  { accent: '#a78bfa', glow: 'rgba(167, 139, 250, 0.16)' },
  { accent: '#fb7185', glow: 'rgba(251, 113, 133, 0.16)' },
  { accent: '#22d3ee', glow: 'rgba(34, 211, 238, 0.16)' },
];

function isMobileViewport() {
  return typeof window !== 'undefined' && window.innerWidth <= 720;
}

/** Public squads view (`/v/{code}/squads`) — mobile-first, low-scroll stadium broadcast roster. */
export function PublicSquadsPage() {
  const { code } = useParams();
  const enc = encodeURIComponent(code ?? '');
  const q = useQuery({
    queryKey: ['public-squads', code],
    queryFn: () => api<PublicSquadView[]>(`/api/v1/viewer/${enc}/squads`),
    staleTime: 60_000,
    placeholderData: keepPreviousData,
  });

  const [selectedTeam, setSelectedTeam] = useState<string>('ALL');
  const [roleFilter, setRoleFilter] = useState<string>('ALL');
  const [search, setSearch] = useState('');
  const [collapsedMap, setCollapsedMap] = useState<Record<string, boolean>>({});
  const [mobileAllExpanded, setMobileAllExpanded] = useState(false);

  const teams = useMemo(() => q.data ?? [], [q.data]);

  const totals = useMemo(() => {
    let activePlayers = 0;
    let totalSpent = 0;
    for (const t of teams) {
      for (const m of t.members) {
        if (m.status === 'ACTIVE') {
          activePlayers += 1;
          totalSpent += m.price;
        }
      }
    }
    return { activePlayers, totalSpent };
  }, [teams]);

  if (!q.data) {
    return (
      <div className="sq-shell" aria-busy="true" aria-label="Loading squads">
        <div className="sq-hero">
          <div>
            <p className="mc-eyebrow">Match Center · Viewing (read-only)</p>
            <h1 className="mc-display" style={{ margin: 0 }}>Squads</h1>
          </div>
        </div>
        <div className="sq-grid">
          <div className="sq-skeleton" />
          <div className="sq-skeleton" />
        </div>
      </div>
    );
  }

  const query = search.trim().toLowerCase();
  const hasFilter = query.length > 0 || roleFilter !== 'ALL' || selectedTeam !== 'ALL';

  const visibleTeams = teams
    .map((t, originalIndex) => ({ team: t, originalIndex }))
    .filter(({ team }) => selectedTeam === 'ALL' || team.teamName === selectedTeam)
    .map(({ team, originalIndex }) => {
      const filteredMembers = team.members
        .filter((m) => roleFilter === 'ALL' || m.role === roleFilter)
        .filter((m) => !query || m.name.toLowerCase().includes(query))
        .slice()
        .sort((a, b) => {
          if (a.status !== b.status) return a.status === 'ACTIVE' ? -1 : 1;
          const rDiff = (ROLE_ORDER[a.role] ?? 9) - (ROLE_ORDER[b.role] ?? 9);
          return rDiff !== 0 ? rDiff : b.price - a.price;
        });
      const active = team.members.filter((m) => m.status === 'ACTIVE');
      const spent = active.reduce((s, m) => s + m.price, 0);
      const counts = {
        BATSMAN: active.filter((m) => m.role === 'BATSMAN').length,
        ALL_ROUNDER: active.filter((m) => m.role === 'ALL_ROUNDER').length,
        BOWLER: active.filter((m) => m.role === 'BOWLER').length,
      };
      return { team, originalIndex, filteredMembers, activeCount: active.length, spent, counts };
    });

  const isTeamOpen = (teamName: string, idx: number) => {
    if (hasFilter) return true;
    if (teamName in collapsedMap) return !collapsedMap[teamName];
    if (mobileAllExpanded) return true;
    return isMobileViewport() ? idx === 0 : true;
  };

  const toggleTeam = (teamName: string, currentlyOpen: boolean) => {
    setCollapsedMap((prev) => ({ ...prev, [teamName]: currentlyOpen }));
  };

  const handleExpandToggleAll = () => {
    const next = !mobileAllExpanded;
    setMobileAllExpanded(next);
    setCollapsedMap({});
  };

  return (
    <div className="sq-shell">
      {/* Compact Hero Header */}
      <div className="sq-hero">
        <div className="sq-title-wrap">
          <p className="mc-eyebrow">Match Center · Viewing (read-only)</p>
          <h1 className="mc-display" style={{ margin: 0 }}>Squads</h1>
        </div>
        <div className="sq-stats-bar">
          <span><strong>{teams.length}</strong> Teams</span>
          <span className="sq-dot" aria-hidden>·</span>
          <span><strong>{totals.activePlayers}</strong> Players</span>
          <span className="sq-dot" aria-hidden>·</span>
          <span><strong>{totals.totalSpent.toLocaleString('en-IN')}</strong> pts</span>
        </div>
      </div>

      {/* Sticky Mobile-First Controls */}
      <div className="sq-controls">
        <div className="sq-search-row">
          <input
            type="search"
            className="sq-search-input"
            aria-label="Search player"
            placeholder="Search player…"
            value={search}
            onChange={(e) => setSearch(e.target.value)}
          />
          <div className="sq-role-pills" role="group" aria-label="Filter by role">
            {(['ALL', 'BATSMAN', 'ALL_ROUNDER', 'BOWLER'] as const).map((r) => (
              <button
                key={r}
                type="button"
                className={`sq-pill${roleFilter === r ? ' active' : ''}`}
                onClick={() => setRoleFilter(r)}
              >
                {r === 'ALL' ? 'All' : SHORT_ROLE[r]}
              </button>
            ))}
          </div>
        </div>

        <div className="sq-team-strip-meta">
          <div className="sq-team-strip" role="group" aria-label="Filter by team">
            <button
              type="button"
              className={`sq-pill${selectedTeam === 'ALL' ? ' active' : ''}`}
              onClick={() => setSelectedTeam('ALL')}
            >
              All ({teams.length})
            </button>
            {teams.map((t) => {
              const count = t.members.filter((m) => m.status === 'ACTIVE').length;
              return (
                <button
                  key={t.teamName}
                  type="button"
                  className={`sq-pill${selectedTeam === t.teamName ? ' active' : ''}`}
                  onClick={() => setSelectedTeam(t.teamName)}
                >
                  {t.logoUrl && (
                    <img src={t.logoUrl} alt="" width={16} height={16} style={{ borderRadius: 4, objectFit: 'cover' }} />
                  )}
                  <span>{t.teamName}</span>
                  <span style={{ opacity: 0.78 }}>{count}</span>
                </button>
              );
            })}
          </div>
          {selectedTeam === 'ALL' && !hasFilter && teams.length > 1 && (
            <button type="button" className="sq-expand-btn" onClick={handleExpandToggleAll}>
              {mobileAllExpanded ? 'Compact' : 'Expand all'}
            </button>
          )}
        </div>
      </div>

      {/* Team Cards Grid */}
      <div className="sq-grid">
        {visibleTeams.map(({ team, originalIndex, filteredMembers, activeCount, spent, counts }, idx) => {
          const palette = TEAM_PALETTE[originalIndex % TEAM_PALETTE.length];
          const open = isTeamOpen(team.teamName, idx);
          const cardStyle = {
            '--team-accent': palette.accent,
            '--team-glow': palette.glow,
          } as CSSProperties;

          return (
            <section className="sq-card" key={team.teamName} style={cardStyle}>
              <div
                className="sq-card-head"
                role="button"
                tabIndex={0}
                aria-expanded={open}
                onClick={() => toggleTeam(team.teamName, open)}
                onKeyDown={(e) => {
                  if (e.key === 'Enter' || e.key === ' ') {
                    e.preventDefault();
                    toggleTeam(team.teamName, open);
                  }
                }}
              >
                <div className="sq-card-id">
                  {team.logoUrl ? (
                    <img src={team.logoUrl} alt="" className="sq-avatar" />
                  ) : (
                    <span className="sq-avatar" aria-hidden>
                      {team.teamName.charAt(0).toUpperCase()}
                    </span>
                  )}
                  <div style={{ minWidth: 0 }}>
                    <h2 className="sq-team-name">{team.teamName}</h2>
                    <div className="sq-team-sub">
                      {activeCount} {activeCount === 1 ? 'player' : 'players'} ·{' '}
                      <strong>{spent.toLocaleString('en-IN')} pts</strong>
                    </div>
                  </div>
                </div>

                <div className="sq-card-actions" onClick={(e) => e.stopPropagation()}>
                  {team.teamCardPath && (
                    <a
                      className="sq-card-btn"
                      href={team.teamCardPath}
                      download={`${team.teamName}-squad-card.png`}
                    >
                      Team card
                    </a>
                  )}
                  <button
                    type="button"
                    className={`sq-chevron${open ? ' open' : ''}`}
                    aria-label={open ? `Collapse ${team.teamName}` : `Expand ${team.teamName}`}
                    onClick={() => toggleTeam(team.teamName, open)}
                  >
                    ▾
                  </button>
                </div>
              </div>

              <div className="sq-balance">
                <span className="sq-role-chip bat">Bat {counts.BATSMAN}</span>
                <span className="sq-role-chip ar">AR {counts.ALL_ROUNDER}</span>
                <span className="sq-role-chip bowl">Bowl {counts.BOWLER}</span>
              </div>

              {open && (
                <ul className="sq-roster">
                  {filteredMembers.map((m, i) => (
                    <li
                      key={`${m.name}-${i}`}
                      className={`sq-player-row${m.status === 'WITHDRAWN' ? ' withdrawn' : ''}`}
                    >
                      <div className="sq-player-left">
                        <span className="sq-num">{String(i + 1).padStart(2, '0')}</span>
                        <div className="sq-player-info">
                          <span className="sq-player-name">{m.name}</span>
                          <div className="sq-player-meta">
                            <span className={`sq-role-tag ${m.role}`}>
                              {SHORT_ROLE[m.role] ?? m.role}
                            </span>
                            {m.status === 'WITHDRAWN' ? (
                              <span className="status-pill bad" style={{ fontSize: '0.65rem', padding: '0.05rem 0.35rem' }}>
                                withdrawn
                              </span>
                            ) : (
                              m.acquiredVia !== 'AUCTION' && (
                                <span className="sq-via">{m.acquiredVia.toLowerCase()}</span>
                              )
                            )}
                          </div>
                        </div>
                      </div>

                      <div className="sq-player-right">
                        <span className="sq-price">{m.price.toLocaleString('en-IN')} pts</span>
                        {m.status === 'ACTIVE' && m.shareCardPath && (
                          <a
                            className="sq-card-btn"
                            href={m.shareCardPath}
                            download={`${m.name}-card.png`}
                          >
                            Card
                          </a>
                        )}
                      </div>
                    </li>
                  ))}
                  {filteredMembers.length === 0 && (
                    <li className="muted" style={{ padding: '0.65rem 0.5rem', fontSize: '0.85rem' }}>
                      {team.members.length === 0 ? 'No players yet.' : 'No players match your filter.'}
                    </li>
                  )}
                </ul>
              )}
            </section>
          );
        })}
      </div>
    </div>
  );
}
```

<!-- FILE: web/src/features/viewer/ViewerEntryPage.tsx -->
### `web/src/features/viewer/ViewerEntryPage.tsx`
```tsx
import { useState, type FormEvent } from 'react';
import { useNavigate } from 'react-router-dom';
import { api, ApiError } from '../../api';
import '../scoring/match-center.css';

export function ViewerEntryPage() {
  const [code, setCode] = useState('');
  const [error, setError] = useState<string | null>(null);
  const navigate = useNavigate();

  async function submit(e: FormEvent) {
    e.preventDefault();
    setError(null);
    try {
      await api('/api/v1/viewer/resolve', { method: 'POST', body: { code } });
      navigate(`/v/${code.replace(/[\s-]/g, '').toUpperCase()}`);
    } catch (err) {
      setError(err instanceof ApiError ? err.message : 'Could not check the code.');
    }
  }

  return (
    <main className="page narrow">
      <div className="mc-viewer-hero">
        <p className="mc-eyebrow">BoliBazz · Viewer Portal</p>
        <h1 className="mc-display" style={{ marginTop: 0 }}>Watch a tournament</h1>
        <p className="muted" style={{ marginTop: 0 }}>
          Enter the 8-character viewer code shared by your tournament organizer for live scores, fixtures, and auction updates.
        </p>
        {error && <div className="alert error" role="alert" style={{ textAlign: 'left' }}>{error}</div>}
        <form className="card" onSubmit={submit} style={{ textAlign: 'left', marginBottom: 0 }}>
          <div className="field">
            <label htmlFor="vc">Viewer code</label>
            <input
              id="vc"
              className="mc-mono"
              style={{ fontSize: '1.15rem', letterSpacing: '0.12em', textAlign: 'center' }}
              value={code}
              onChange={(e) => setCode(e.target.value)}
              placeholder="K7MQ X3PA"
              autoCapitalize="characters"
              autoComplete="off"
              required
            />
          </div>
          <button type="submit" style={{ width: '100%' }}>Watch</button>
        </form>
      </div>
    </main>
  );
}
```

<!-- FILE: web/src/features/viewer/ViewerLayout.tsx -->
### `web/src/features/viewer/ViewerLayout.tsx`
```tsx
import { useQuery } from '@tanstack/react-query';
import { Link, NavLink, Outlet, useParams } from 'react-router-dom';
import { api, ApiError, type PublicSummary } from '../../api';
import { BrandMark } from '../../shared/ui/components';
import { useTournamentStream } from './useTournamentStream';

/** S34: unified viewer portal shell (`/v/{code}/*`) with live SSE status indicator, section tabs, and mobile bottom dock. */
export function ViewerLayout() {
  const { code } = useParams();
  const enc = encodeURIComponent(code ?? '');
  const streamStatus = useTournamentStream(code);
  const summary = useQuery({
    queryKey: ['viewer', code],
    queryFn: () => api<PublicSummary>(`/api/v1/viewer/${enc}`),
    staleTime: 30_000,
  });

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

  const reconnecting = streamStatus === 'reconnecting';

  return (
    <>
      <header className="topbar">
        <div className="inner">
          <Link to={`/v/${enc}`} className="row" style={{ gap: '0.55rem', minWidth: 0, flex: 1, flexWrap: 'nowrap' }}>
            <BrandMark />
            <span className="muted" aria-hidden>/</span>
            <strong style={{ overflow: 'hidden', textOverflow: 'ellipsis', whiteSpace: 'nowrap' }}>
              {summary.data?.tournamentName ?? 'Tournament'}
            </strong>
          </Link>
          <span className={`status-pill ${reconnecting ? 'warn' : 'live'}`} style={{ flexShrink: 0 }}>
            <span className={`live-dot${reconnecting ? ' reconnecting' : ''}`} aria-hidden />
            {reconnecting ? 'Reconnecting…' : 'Live'}
          </span>
        </div>
      </header>
      <main className="page">
        <nav className="tabs" aria-label="Viewer sections">
          <NavLink end to={`/v/${enc}`}>Overview</NavLink>
          <NavLink to={`/v/${enc}/auction`}>Auction</NavLink>
          <NavLink to={`/v/${enc}/squads`}>Squads</NavLink>
          <NavLink to={`/v/${enc}/fixtures`}>Fixtures</NavLink>
          <NavLink to={`/v/${enc}/standings`}>Standings</NavLink>
          <NavLink to={`/v/${enc}/leaderboards`}>Leaderboards</NavLink>
          <NavLink to={`/v/${enc}/exports`}>Exports</NavLink>
          <NavLink to={`/v/${enc}/big-screen`}>Big screen</NavLink>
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
        <NavLink to={`/v/${enc}/standings`}>
          <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" aria-hidden>
            <path d="M6 9H4.5a2.5 2.5 0 0 1 0-5H6M18 9h1.5a2.5 2.5 0 0 0 0-5H18" />
            <path d="M6 4h12v6a6 6 0 0 1-12 0V4z" />
            <path d="M12 16v4M8 20h8" />
          </svg>
          <span>Standings</span>
        </NavLink>
      </nav>
    </>
  );
}
```

<!-- FILE: web/src/features/viewer/ViewerOverviewPage.tsx -->
### `web/src/features/viewer/ViewerOverviewPage.tsx`
```tsx
import { keepPreviousData, useQuery } from '@tanstack/react-query';
import { Link, useParams } from 'react-router-dom';
import { api, ApiError, type PublicFixturesView, type PublicSummary } from '../../api';
import { TeamBadge } from '../../shared/ui/components';
import { ChampionsWall } from '../fixtures/ChampionsWall';
import { FORMAT_LABEL } from '../../shared/labels';
import '../scoring/match-center.css';

export function ViewerOverviewPage() {
  const { code } = useParams();
  const enc = encodeURIComponent(code ?? '');
  const q = useQuery({
    queryKey: ['viewer', code],
    queryFn: () => api<PublicSummary>(`/api/v1/viewer/${enc}`),
    staleTime: 30_000,
    placeholderData: keepPreviousData,
  });
  const fixtures = useQuery({
    queryKey: ['public-fixtures', code],
    queryFn: () => api<PublicFixturesView>(`/api/v1/viewer/${enc}/fixtures`),
    enabled: Boolean(code),
    staleTime: 30_000,
    placeholderData: keepPreviousData,
  });
  if (q.error) {
    return (
      <div className="narrow">
        <h1>Can't open this tournament</h1>
        <div className="alert error" role="alert">{q.error instanceof ApiError ? q.error.message : 'Something went wrong.'}</div>
        <Link to="/v">Enter another code</Link>
      </div>
    );
  }
  const s = q.data;
  if (!s) return <p className="muted">Loading…</p>;
  const i = s.impact;

  return (
    <>
      <div className="mc-page-header">
        <div>
          <p className="mc-eyebrow">Tournament Hub · Viewing (read-only)</p>
          <h1 className="mc-display" style={{ margin: 0 }}>{s.tournamentName}</h1>
        </div>
        <span className="status-pill ok"><span className="live-dot" aria-hidden /> Live Portal</span>
      </div>

      {fixtures.data && (
        <ChampionsWall
          matches={fixtures.data.matches}
          teams={s.teams}
          finalLink={(matchId) => ({ to: `/v/${enc}/matches/${matchId}`, label: 'Final Scorecard' })}
        />
      )}

      <div className="broadcast-ticker" role="status" aria-live="polite">
        <span className="broadcast-ticker-tag">BROADCAST LIVE</span>
        <span style={{ flex: 1, minWidth: 0, overflow: 'hidden', textOverflow: 'ellipsis', whiteSpace: 'nowrap' }}>
          {s.tournamentName} · {FORMAT_LABEL[s.format] ?? s.format} · {s.teamCount} Teams · {i.totalMatches} Matches · {s.oversPerSide} Overs/Side
        </span>
        <span className="mc-mono" style={{ color: 'var(--cyan)', fontSize: '0.78rem', flexShrink: 0 }}>
          {s.purse.toLocaleString('en-IN')} PTS PURSE
        </span>
      </div>

      <section className="card">
        <div className="mc-stat-grid">
          <div className="mc-stat-card">
            <span className="mc-stat-label">Format</span>
            <span className="mc-stat-value">{FORMAT_LABEL[s.format] ?? s.format}</span>
          </div>
          <div className="mc-stat-card">
            <span className="mc-stat-label">Teams</span>
            <span className="mc-stat-value">{s.teamCount} × {s.squadSize} players</span>
          </div>
          <div className="mc-stat-card">
            <span className="mc-stat-label">Players in the auction</span>
            <span className="mc-stat-value">{i.requiredPool}</span>
          </div>
          <div className="mc-stat-card">
            <span className="mc-stat-label">Matches</span>
            <span className="mc-stat-value">
              {i.totalMatches}
              {i.leagueMatches != null && (
                <span className="muted" style={{ fontSize: '0.8rem', fontWeight: 500 }}>
                  {' '}({i.leagueMatches} league{i.playoffMatches ? ` + ${i.playoffMatches} playoff` : ''})
                </span>
              )}
            </span>
          </div>
          <div className="mc-stat-card">
            <span className="mc-stat-label">Purse per team</span>
            <span className="mc-stat-value">{s.purse.toLocaleString('en-IN')} pts</span>
          </div>
          <div className="mc-stat-card">
            <span className="mc-stat-label">Overs, side</span>
            <span className="mc-stat-value">{s.oversPerSide} overs, {s.playingSide}-a-side</span>
          </div>
        </div>
      </section>

      <div className="mc-hub-grid">
        <Link className="mc-hub-link" to={`/v/${enc}/fixtures`}>
          <strong>Fixtures &amp; Live Scores</strong>
          <span>Schedule, lineups &amp; scorecards</span>
        </Link>
        <Link className="mc-hub-link" to={`/v/${enc}/auction`}>
          <strong>Live Auction</strong>
          <span>Current lot, bids &amp; purses</span>
        </Link>
        <Link className="mc-hub-link" to={`/v/${enc}/standings`}>
          <strong>Standings &amp; Outlook</strong>
          <span>Points table, NRR &amp; cutoff</span>
        </Link>
        <Link className="mc-hub-link" to={`/v/${enc}/leaderboards`}>
          <strong>Leaderboards</strong>
          <span>Most runs, wickets &amp; MVP</span>
        </Link>
      </div>

      <div className="broadcast-ticker" role="status" aria-live="polite">
        <span className="broadcast-ticker-tag">BROADCAST LIVE</span>
        <span style={{ flex: 1, minWidth: 0, overflow: 'hidden', textOverflow: 'ellipsis', whiteSpace: 'nowrap' }}>
          {s.tournamentName} · {FORMAT_LABEL[s.format] ?? s.format} · {s.teamCount} Teams · {i.totalMatches} Matches · {s.oversPerSide} Overs/Side
        </span>
        <span className="mc-mono" style={{ color: 'var(--cyan)', fontSize: '0.78rem', flexShrink: 0 }}>
          {s.purse.toLocaleString('en-IN')} PTS PURSE
        </span>
      </div>

      <section className="card">
        <div className="row spread" style={{ marginBottom: '0.5rem' }}>
          <h2 className="mc-display" style={{ margin: 0 }}>Teams</h2>
          <span className="mc-meta-chip mc-mono">{s.teams.length} teams</span>
        </div>
        <ul className="teamlist">
          {s.teams.map((t) => (
            <li key={t.position}>
              <TeamBadge shortCode={t.shortCode} logoUrl={t.logoUrl} />
              <strong>{t.name}</strong>
              <span className="mc-meta-chip mc-mono" style={{ marginLeft: 'auto' }}>{t.shortCode}</span>
            </li>
          ))}
        </ul>
      </section>
      <p className="muted" style={{ fontSize: '0.82rem' }}>As of {new Date(s.asOf).toLocaleString('en-IN')}</p>
    </>
  );
}
```

<!-- FILE: web/src/features/viewer/squads.css -->
### `web/src/features/viewer/squads.css`
```css
/* Mobile-first Stadium Broadcast Squads view */

.sq-shell {
  display: flex;
  flex-direction: column;
  gap: 0.75rem;
}

/* Compact hero header */
.sq-hero {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 0.65rem;
  flex-wrap: wrap;
}

.sq-title-wrap {
  display: flex;
  flex-direction: column;
  gap: 0.1rem;
}

.sq-stats-bar {
  display: inline-flex;
  align-items: center;
  gap: 0.5rem;
  padding: 0.35rem 0.7rem;
  border-radius: 999px;
  background: rgba(15, 23, 42, 0.85);
  border: 1px solid var(--line-strong);
  font-size: 0.78rem;
  color: var(--muted);
  font-variant-numeric: tabular-nums;
}

.sq-stats-bar strong {
  color: #f8fafc;
  font-weight: 700;
}

.sq-stats-bar .sq-dot {
  opacity: 0.4;
}

/* Sticky mobile-friendly filter + team switcher */
.sq-controls {
  position: sticky;
  top: 0.4rem;
  z-index: 20;
  display: flex;
  flex-direction: column;
  gap: 0.55rem;
  padding: 0.65rem 0.75rem;
  border-radius: 14px;
  background: rgba(11, 18, 32, 0.92);
  backdrop-filter: blur(12px);
  -webkit-backdrop-filter: blur(12px);
  border: 1px solid var(--line-strong);
  box-shadow: 0 10px 28px rgba(0, 0, 0, 0.35);
}

.sq-search-row {
  display: flex;
  gap: 0.5rem;
  align-items: center;
  flex-wrap: wrap;
}

.sq-search-input {
  flex: 1 1 160px;
  min-width: 0;
  margin: 0 !important;
  padding: 0.45rem 0.75rem !important;
  font-size: 0.88rem !important;
  border-radius: 10px !important;
}

.sq-role-pills {
  display: flex;
  gap: 0.3rem;
  flex-shrink: 0;
}

.sq-pill {
  flex-shrink: 0;
  appearance: none;
  border: 1px solid var(--line-strong);
  background: rgba(30, 41, 59, 0.65);
  color: #cbd5e1;
  border-radius: 999px;
  padding: 0.36rem 0.68rem;
  font-size: 0.78rem;
  font-weight: 600;
  cursor: pointer;
  white-space: nowrap;
  display: inline-flex;
  align-items: center;
  gap: 0.35rem;
  transition: background 140ms ease, border-color 140ms ease, color 140ms ease, transform 120ms ease;
}

.sq-pill:hover {
  background: rgba(51, 65, 85, 0.8);
  color: #ffffff;
}

.sq-pill:active {
  transform: scale(0.97);
}

.sq-pill.active {
  background: linear-gradient(135deg, #10b981, #059669);
  border-color: #34d399;
  color: #052e16;
  font-weight: 700;
  box-shadow: 0 2px 10px rgba(16, 185, 129, 0.3);
}

/* Horizontal swipeable team strip */
.sq-team-strip {
  flex: 1;
  min-width: 0;
  display: flex;
  gap: 0.4rem;
  overflow-x: auto;
  scrollbar-width: none;
  -ms-overflow-style: none;
  scroll-snap-type: x proximity;
  padding-bottom: 2px;
}

.sq-team-strip::-webkit-scrollbar {
  display: none;
}

.sq-team-strip .sq-pill {
  scroll-snap-align: start;
}

.sq-team-strip-meta {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 0.5rem;
}

.sq-expand-btn {
  flex-shrink: 0;
  appearance: none;
  background: transparent;
  border: 0;
  color: #94a3b8;
  font-size: 0.76rem;
  font-weight: 600;
  cursor: pointer;
  padding: 0.2rem 0.35rem;
  white-space: nowrap;
}

@media (min-width: 721px) {
  .sq-expand-btn {
    display: none;
  }
}

.sq-expand-btn:hover {
  color: #f8fafc;
}

/* Responsive grid */
.sq-grid {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 0.85rem;
  align-items: start;
}

@media (max-width: 720px) {
  .sq-grid {
    grid-template-columns: 1fr;
    gap: 0.7rem;
  }
}

/* Team card */
.sq-card {
  --team-accent: #10b981;
  --team-glow: rgba(16, 185, 129, 0.14);
  border-radius: 16px;
  border: 1px solid var(--line-strong);
  background:
    radial-gradient(120% 80% at 0% 0%, var(--team-glow) 0%, transparent 55%),
    var(--card);
  overflow: hidden;
  transition: border-color 160ms ease, box-shadow 160ms ease;
}

.sq-card::before {
  content: '';
  display: block;
  height: 3px;
  background: linear-gradient(90deg, var(--team-accent), transparent 85%);
}

.sq-card-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 0.65rem;
  padding: 0.75rem 0.85rem 0.6rem;
  cursor: pointer;
  user-select: none;
}

.sq-card-id {
  display: flex;
  align-items: center;
  gap: 0.65rem;
  min-width: 0;
  flex: 1;
}

.sq-avatar {
  width: 38px;
  height: 38px;
  border-radius: 10px;
  object-fit: cover;
  flex-shrink: 0;
  display: grid;
  place-items: center;
  font-weight: 800;
  font-size: 1rem;
  color: #0f172a;
  background: linear-gradient(135deg, var(--team-accent), #e2e8f0);
  box-shadow: 0 4px 12px rgba(0, 0, 0, 0.25);
}

.sq-team-name {
  margin: 0;
  font-size: 1.08rem;
  font-weight: 700;
  letter-spacing: 0.01em;
  color: #f8fafc;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.sq-team-sub {
  font-size: 0.78rem;
  color: #94a3b8;
  font-variant-numeric: tabular-nums;
  margin-top: 0.1rem;
}

.sq-team-sub strong {
  color: var(--team-accent);
  font-weight: 700;
}

.sq-card-actions {
  display: flex;
  align-items: center;
  gap: 0.4rem;
  flex-shrink: 0;
}

.sq-chevron {
  width: 28px;
  height: 28px;
  border-radius: 8px;
  display: grid;
  place-items: center;
  background: rgba(30, 41, 59, 0.7);
  border: 1px solid var(--line);
  color: #cbd5e1;
  font-size: 0.8rem;
  transition: transform 160ms ease;
}

.sq-chevron.open {
  transform: rotate(180deg);
}

/* Role balance strip */
.sq-balance {
  display: flex;
  align-items: center;
  gap: 0.35rem;
  padding: 0 0.85rem 0.65rem;
  flex-wrap: wrap;
}

.sq-role-chip {
  font-size: 0.72rem;
  font-weight: 600;
  padding: 0.16rem 0.48rem;
  border-radius: 6px;
  font-variant-numeric: tabular-nums;
  border: 1px solid transparent;
}

.sq-role-chip.bat {
  background: rgba(245, 158, 11, 0.12);
  border-color: rgba(245, 158, 11, 0.28);
  color: #fcd34d;
}

.sq-role-chip.ar {
  background: rgba(56, 189, 248, 0.12);
  border-color: rgba(56, 189, 248, 0.28);
  color: #7dd3fc;
}

.sq-role-chip.bowl {
  background: rgba(16, 185, 129, 0.12);
  border-color: rgba(16, 185, 129, 0.28);
  color: #6ee7b7;
}

/* Compact player roster list */
.sq-roster {
  list-style: none;
  margin: 0;
  padding: 0 0.55rem 0.6rem;
  display: flex;
  flex-direction: column;
  gap: 0.28rem;
  border-top: 1px solid rgba(148, 163, 184, 0.12);
  padding-top: 0.5rem;
}

.sq-player-row {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 0.5rem;
  padding: 0.42rem 0.5rem;
  border-radius: 10px;
  background: rgba(15, 23, 42, 0.55);
  border: 1px solid rgba(148, 163, 184, 0.08);
  transition: background 120ms ease, border-color 120ms ease;
}

.sq-player-row:hover {
  background: rgba(30, 41, 59, 0.7);
  border-color: rgba(148, 163, 184, 0.2);
}

.sq-player-row.withdrawn {
  opacity: 0.55;
}

.sq-player-left {
  display: flex;
  align-items: center;
  gap: 0.5rem;
  min-width: 0;
  flex: 1;
}

.sq-num {
  width: 22px;
  height: 22px;
  border-radius: 6px;
  display: grid;
  place-items: center;
  font-size: 0.7rem;
  font-weight: 700;
  color: #94a3b8;
  background: rgba(30, 41, 59, 0.85);
  font-variant-numeric: tabular-nums;
  flex-shrink: 0;
}

.sq-player-info {
  min-width: 0;
  flex: 1;
}

.sq-player-name {
  font-size: 0.9rem;
  font-weight: 600;
  color: #f8fafc;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
  display: block;
}

.sq-player-meta {
  display: flex;
  align-items: center;
  gap: 0.35rem;
  margin-top: 0.1rem;
}

.sq-role-tag {
  font-size: 0.68rem;
  font-weight: 700;
  text-transform: uppercase;
  letter-spacing: 0.03em;
  padding: 0.08rem 0.4rem;
  border-radius: 4px;
}

.sq-role-tag.BATSMAN {
  background: rgba(245, 158, 11, 0.15);
  color: #fbbf24;
}

.sq-role-tag.ALL_ROUNDER {
  background: rgba(56, 189, 248, 0.15);
  color: #38bdf8;
}

.sq-role-tag.BOWLER {
  background: rgba(16, 185, 129, 0.15);
  color: #34d399;
}

.sq-via {
  font-size: 0.7rem;
  color: #94a3b8;
  text-transform: capitalize;
}

.sq-player-right {
  display: flex;
  align-items: center;
  gap: 0.45rem;
  flex-shrink: 0;
}

.sq-price {
  font-size: 0.86rem;
  font-weight: 700;
  color: #34d399;
  font-variant-numeric: tabular-nums;
  white-space: nowrap;
}

.sq-card-btn {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  padding: 0.25rem 0.52rem;
  border-radius: 7px;
  font-size: 0.74rem;
  font-weight: 600;
  text-decoration: none;
  color: #cbd5e1;
  background: rgba(30, 41, 59, 0.85);
  border: 1px solid var(--line-strong);
  white-space: nowrap;
}

.sq-card-btn:hover {
  color: #ffffff;
  border-color: #64748b;
  background: rgba(51, 65, 85, 0.9);
}

/* Shimmer skeleton for first load */
.sq-skeleton {
  height: 220px;
  border-radius: 16px;
  border: 1px solid var(--line);
  background: linear-gradient(
    90deg,
    rgba(15, 23, 42, 0.8) 25%,
    rgba(30, 41, 59, 0.85) 50%,
    rgba(15, 23, 42, 0.8) 75%
  );
  background-size: 200% 100%;
  animation: sq-shimmer 1.2s infinite linear;
}

@keyframes sq-shimmer {
  0% { background-position: 200% 0; }
  100% { background-position: -200% 0; }
}

@media (max-width: 480px) {
  .sq-hero {
    gap: 0.45rem;
  }
  .sq-controls {
    padding: 0.55rem 0.65rem;
    gap: 0.45rem;
  }
  .sq-card-head {
    padding: 0.65rem 0.75rem 0.5rem;
  }
  .sq-balance {
    padding: 0 0.75rem 0.55rem;
  }
}
```

<!-- FILE: web/src/features/viewer/useTournamentStream.ts -->
### `web/src/features/viewer/useTournamentStream.ts`
```ts
import { useEffect, useState } from 'react';
import { useQueryClient } from '@tanstack/react-query';

export type StreamStatus = 'connecting' | 'live' | 'reconnecting';

/**
 * C-55 / E-46: subscribes to the public SSE stream for {@code code}, invalidates affected TanStack Query caches
 * on every committed event, and surfaces connection state ("Reconnecting...") if the stream drops.
 */
export function useTournamentStream(code: string | undefined, tournamentId?: string): StreamStatus {
  const qc = useQueryClient();
  const [status, setStatus] = useState<StreamStatus>('connecting');

  useEffect(() => {
    if (!code || typeof EventSource === 'undefined') return;
    const encoded = encodeURIComponent(code);
    const es = new EventSource(`/api/v1/viewer/${encoded}/stream`);

    const invalidateAll = (matchId?: string | null) => {
      qc.invalidateQueries({ queryKey: ['viewer', code] });
      qc.invalidateQueries({ queryKey: ['public-fixtures', code] });
      qc.invalidateQueries({ queryKey: ['public-standings', code] });
      qc.invalidateQueries({ queryKey: ['public-standings-detail', code] });
      qc.invalidateQueries({ queryKey: ['public-outlook', code] });
      qc.invalidateQueries({ queryKey: ['public-leaderboards', code] });
      qc.invalidateQueries({ queryKey: ['public-squads', code] });
      qc.invalidateQueries({ queryKey: ['public-auction', code] });
      qc.invalidateQueries({ queryKey: ['scorer-fixtures'] });
      qc.invalidateQueries({ queryKey: ['scorer-me'] });
      // Organizer + scorer live-scoring and correction screens (prefix match; only mounted queries refetch).
      qc.invalidateQueries({ queryKey: ['scoring'] });
      qc.invalidateQueries({ queryKey: ['deliveries'] });
      if (tournamentId) {
        qc.invalidateQueries({ queryKey: ['tournament', tournamentId] });
        qc.invalidateQueries({ queryKey: ['fixtures', tournamentId] });
        qc.invalidateQueries({ queryKey: ['standings-detail', tournamentId] });
        qc.invalidateQueries({ queryKey: ['outlook', tournamentId] });
        qc.invalidateQueries({ queryKey: ['leaderboards', tournamentId] });
        qc.invalidateQueries({ queryKey: ['squads', tournamentId] });
        qc.invalidateQueries({ queryKey: ['auction', tournamentId] });
        qc.invalidateQueries({ queryKey: ['access', tournamentId] });
        qc.invalidateQueries({ queryKey: ['progress', tournamentId] });
        qc.invalidateQueries({ queryKey: ['applicants', tournamentId] });
        qc.invalidateQueries({ queryKey: ['pool', tournamentId] });
      }
      if (matchId) {
        const base = `/api/v1/viewer/${encoded}/matches/${matchId}/scoring`;
        qc.invalidateQueries({ queryKey: ['public-scoring', base] });
        qc.invalidateQueries({ queryKey: ['public-deliveries', base] });
      }
    };

    es.addEventListener('CONNECTED', () => setStatus('live'));
    es.addEventListener('SNAPSHOT_REQUIRED', () => {
      setStatus('live');
      invalidateAll();
    });
    es.addEventListener('TOURNAMENT_EVENT', (evt) => {
      setStatus('live');
      try {
        const parsed = JSON.parse((evt as MessageEvent).data) as { matchId?: string | null };
        invalidateAll(parsed.matchId);
      } catch {
        invalidateAll();
      }
    });
    es.onerror = () => {
      setStatus('reconnecting');
    };

    return () => {
      es.close();
    };
  }, [code, tournamentId, qc]);

  return status;
}
```
