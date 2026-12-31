import { Link } from 'react-router-dom';
import type { MatchView, PublicMatchView } from '../../api';
import { MATCH_STATUS_LABEL } from '../scoring/shared';
import { STATUS_LABEL } from './shared';
import '../scoring/match-center.css';

type BracketMatch = PublicMatchView | MatchView;

interface BracketColumn {
  key: string;
  title: string;
  matches: BracketMatch[];
}

export interface PlayoffBracketProps {
  matches: BracketMatch[];
  mode: 'viewer' | 'organizer' | 'scorer';
  code?: string;
  tid?: string;
}

const initials = (name: string) =>
  name
    .split(/\s+/)
    .filter(Boolean)
    .map((w) => w[0])
    .join('')
    .slice(0, 3)
    .toUpperCase() || 'TB';

function hasTeamId(team: unknown): team is { name: string; teamId: string } {
  return Boolean(team && typeof team === 'object' && 'teamId' in team && typeof (team as { teamId?: unknown }).teamId === 'string');
}

function buildColumns(bracketMatches: BracketMatch[]): BracketColumn[] {
  const bySlot = new Map<string, BracketMatch>();
  for (const m of bracketMatches) {
    if (m.slotLabel) bySlot.set(m.slotLabel, m);
  }

  // IPL format: Q1, Eliminator -> Q2 -> Final
  if (bySlot.has('Q1') || bySlot.has('Eliminator') || bySlot.has('Q2')) {
    const col1 = [bySlot.get('Q1'), bySlot.get('Eliminator')].filter((m): m is BracketMatch => Boolean(m));
    const col2 = [bySlot.get('Q2')].filter((m): m is BracketMatch => Boolean(m));
    const col3 = [bySlot.get('Final')].filter((m): m is BracketMatch => Boolean(m));
    return [
      { key: 'qualifiers', title: 'Qualifier 1 & Eliminator', matches: col1 },
      { key: 'q2', title: 'Qualifier 2', matches: col2 },
      { key: 'final', title: 'Championship', matches: col3 },
    ].filter((c) => c.matches.length > 0);
  }

  // TOP4 format: SF1, SF2 -> Final
  if (bySlot.has('SF1') || bySlot.has('SF2')) {
    const col1 = [bySlot.get('SF1'), bySlot.get('SF2')].filter((m): m is BracketMatch => Boolean(m));
    const col2 = [bySlot.get('Final')].filter((m): m is BracketMatch => Boolean(m));
    return [
      { key: 'semis', title: 'Semifinals', matches: col1 },
      { key: 'final', title: 'Championship', matches: col2 },
    ].filter((c) => c.matches.length > 0);
  }

  // KNOCKOUT format: group by round ascending
  const isKnockout = bracketMatches.every((m) => m.stage === 'KNOCKOUT');
  if (isKnockout) {
    const byRound = new Map<number, BracketMatch[]>();
    for (const m of bracketMatches) {
      if (!byRound.has(m.round)) byRound.set(m.round, []);
      byRound.get(m.round)!.push(m);
    }
    const rounds = [...byRound.keys()].sort((a, b) => a - b);
    const maxRound = rounds[rounds.length - 1] ?? 1;
    const roundLabel = (r: number) => {
      if (r === maxRound) return 'Final';
      if (r === maxRound - 1) return 'Semifinals';
      if (r === maxRound - 2) return 'Quarterfinals';
      return `Round ${r}`;
    };
    return rounds.map((r) => ({
      key: `ko-${r}`,
      title: roundLabel(r),
      matches: byRound.get(r) ?? [],
    }));
  }

  // TOP2 or generic fallback
  return [{ key: 'playoffs', title: 'Championship', matches: bracketMatches }];
}

/**
 * Visual Playoff / Knockout Bracket Tree.
 */
export function PlayoffBracket({ matches, mode, code, tid }: PlayoffBracketProps) {
  const bracketMatches = matches.filter((m) => m.stage === 'PLAYOFF' || m.stage === 'KNOCKOUT');
  if (bracketMatches.length === 0) return null;

  const columns = buildColumns(bracketMatches);
  const colClass = `cols-${Math.min(columns.length, 3)}`;
  const encCode = encodeURIComponent(code ?? '');

  return (
    <div className="mc-bracket" role="region" aria-label="Playoff bracket">
      <div className={`mc-bracket-grid ${colClass}`}>
        {columns.map((col) => (
          <div key={col.key} className="mc-bracket-col">
            <h3 className="mc-bracket-col-title">{col.title}</h3>
            <div className="mc-bracket-col-nodes">
              {col.matches.map((m, idx) => {
                const homeName = m.homeTeam?.name ?? m.homePlaceholder ?? 'TBD';
                const awayName = m.bye ? 'Bye' : (m.awayTeam?.name ?? m.awayPlaceholder ?? 'TBD');
                const homeIsTbd = !m.homeTeam;
                const awayIsTbd = !m.bye && !m.awayTeam;
                const isLive = m.status === 'LIVE' || m.status === 'SUPER_OVER';
                const isFinal = m.slotLabel === 'Final';
                const statusTone =
                  m.status === 'OFFICIAL' || isLive
                    ? 'ok'
                    : m.status === 'WALKOVER' || m.status === 'ABANDONED_BOTH_ABSENT'
                      ? 'bad'
                      : 'warn';
                const statusText = STATUS_LABEL[m.status] ?? MATCH_STATUS_LABEL[m.status] ?? m.status;
                const homeWon = Boolean(m.winnerTeam && m.homeTeam && m.winnerTeam.name === m.homeTeam.name);
                const awayWon = Boolean(m.winnerTeam && m.awayTeam && m.winnerTeam.name === m.awayTeam.name);

                return (
                  <article
                    key={m.id || `${col.key}-${m.slotLabel ?? idx}`}
                    className={`mc-bracket-node${isFinal ? ' is-final' : ''}${isLive ? ' is-live' : ''}`}
                  >
                    <div className="mc-bracket-node-head">
                      <span className="mc-bracket-slot">{m.slotLabel || 'Playoff'}</span>
                      <span className={`status-pill ${statusTone}`}>
                        {isLive && <span className="live-dot" aria-hidden />}
                        {statusText}
                      </span>
                    </div>

                    <div className="mc-bracket-teams">
                      <div className={`mc-bracket-team${homeWon ? ' is-winner' : ''}`}>
                        <div className="mc-bracket-team-left">
                          <span className="badge sm" aria-hidden>
                            {homeIsTbd ? 'TBD' : initials(homeName)}
                          </span>
                          <span className={`mc-bracket-team-name${homeIsTbd ? ' is-tbd' : ''}`} title={homeName}>
                            {homeName}
                          </span>
                        </div>
                        {homeWon && <span className="mc-bracket-win-tag">Winner</span>}
                      </div>

                      {!m.bye && (
                        <div className={`mc-bracket-team${awayWon ? ' is-winner' : ''}`}>
                          <div className="mc-bracket-team-left">
                            <span className="badge sm" aria-hidden>
                              {awayIsTbd ? 'TBD' : initials(awayName)}
                            </span>
                            <span className={`mc-bracket-team-name${awayIsTbd ? ' is-tbd' : ''}`} title={awayName}>
                              {awayName}
                            </span>
                          </div>
                          {awayWon && <span className="mc-bracket-win-tag">Winner</span>}
                        </div>
                      )}
                    </div>

                    {(m.date || m.time || m.court || (m.status === 'OFFICIAL' && 'manOfTheMatch' in m && m.manOfTheMatch)) && (
                      <div className="mc-bracket-meta">
                        {m.date && (
                          <span className="mc-meta-chip mc-mono">
                            {m.date}
                            {m.time ? ` · ${m.time}` : ''}
                          </span>
                        )}
                        {!m.date && m.time && <span className="mc-meta-chip mc-mono">{m.time}</span>}
                        {m.court && <span className="mc-meta-chip">{m.court}</span>}
                        {m.status === 'OFFICIAL' && 'manOfTheMatch' in m && m.manOfTheMatch && (
                          <span className="mc-meta-chip">
                            MoM: <strong>{m.manOfTheMatch.playerName}</strong>
                          </span>
                        )}
                      </div>
                    )}

                    {mode === 'viewer' && !m.bye && m.id && code && (
                      <div className="mc-bracket-actions">
                        <Link className="button secondary sm" to={`/v/${encCode}/matches/${m.id}`}>
                          Scorecard
                        </Link>
                        <Link className="button secondary sm" to={`/v/${encCode}/big-screen?matchId=${m.id}`}>
                          Big screen
                        </Link>
                      </div>
                    )}

                    {mode === 'organizer' && tid && !m.bye && m.id && (
                      <div className="mc-bracket-actions">
                        {hasTeamId(m.homeTeam) && (
                          <Link
                            className="button secondary sm"
                            to={`/t/${tid}/fixtures/${m.id}/lineup/${m.homeTeam.teamId}`}
                          >
                            {initials(homeName)} lineup
                          </Link>
                        )}
                        {hasTeamId(m.awayTeam) && (
                          <Link
                            className="button secondary sm"
                            to={`/t/${tid}/fixtures/${m.id}/lineup/${m.awayTeam.teamId}`}
                          >
                            {initials(awayName)} lineup
                          </Link>
                        )}
                        {m.homeTeam && m.awayTeam && m.status !== 'SCHEDULED' && (
                          <Link className="button sm" to={`/t/${tid}/matches/${m.id}/scoring`}>
                            Score match
                          </Link>
                        )}
                      </div>
                    )}
                    {mode === 'scorer' && !m.bye && m.id && m.homeTeam && m.awayTeam && m.status !== 'SCHEDULED' && (
                      <div className="mc-bracket-actions">
                        <Link className="button sm" to={`/scorer/matches/${m.id}/scoring`}>
                          {m.status === 'OFFICIAL' ? 'View scorecard' : 'Score match'}
                        </Link>
                      </div>
                    )}
                  </article>
                );
              })}
            </div>
          </div>
        ))}
      </div>
    </div>
  );
}
