import { useMemo, useState, type CSSProperties } from 'react';
import { useQuery } from '@tanstack/react-query';
import { Link, useParams } from 'react-router-dom';
import { api, type PublicSquadView } from '../../api';
import { QueryErrorNotice } from '../../shared/ui/components';
import '../scoring/match-center.css';
import './squads.css';

const ROLE_ORDER: Record<string, number> = { BATSMAN: 0, ALL_ROUNDER: 1, BOWLER: 2, FIELDER: 3 };
const SHORT_ROLE: Record<string, string> = { BATSMAN: 'Bat', BOWLER: 'Bowl', ALL_ROUNDER: 'AR', FIELDER: 'Fld' };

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
    if (q.error) return <QueryErrorNotice error={q.error} fallback="Could not load squads." retry={q.refetch} />;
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
        FIELDER: active.filter((m) => m.role === 'FIELDER').length,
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
            {(['ALL', 'BATSMAN', 'ALL_ROUNDER', 'BOWLER', 'FIELDER'] as const).map((r) => (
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
              <div className="sq-card-head">
                <div className="sq-card-id">
                  {team.logoUrl ? (
                    <img src={team.logoUrl} alt="" className="sq-avatar" />
                  ) : (
                    <span className="sq-avatar" aria-hidden>
                      {team.teamName.charAt(0).toUpperCase()}
                    </span>
                  )}
                  <div style={{ minWidth: 0 }}>
                    <h2 className="sq-team-name"><Link to={`/v/${enc}/squads/${encodeURIComponent(team.teamName)}`}>{team.teamName}</Link></h2>
                    <div className="sq-team-sub">
                      {activeCount} {activeCount === 1 ? 'player' : 'players'} ·{' '}
                      <strong>{spent.toLocaleString('en-IN')} pts</strong>
                    </div>
                  </div>
                </div>

                <div className="sq-card-actions">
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
                    aria-expanded={open}
                    onClick={() => toggleTeam(team.teamName, open)}
                  >
                    <span aria-hidden>▾</span>
                  </button>
                </div>
              </div>

              <div className="sq-balance">
                <span className="sq-role-chip bat">Bat {counts.BATSMAN}</span>
                <span className="sq-role-chip ar">AR {counts.ALL_ROUNDER}</span>
                <span className="sq-role-chip bowl">Bowl {counts.BOWLER}</span>
                {counts.FIELDER > 0 && <span className="sq-role-chip fld">Fld {counts.FIELDER}</span>}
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
