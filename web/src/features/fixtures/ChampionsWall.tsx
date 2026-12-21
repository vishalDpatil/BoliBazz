import { Link } from 'react-router-dom';
import type { MatchView, PublicMatchView } from '../../api';
import { TeamBadge } from '../../shared/ui/components';
import '../scoring/match-center.css';

type AnyMatch = PublicMatchView | MatchView;

export interface ChampionsWallProps {
  matches: AnyMatch[];
  teams?: { name: string; shortCode?: string | null; logoUrl?: string | null }[];
  finalLink?: (matchId: string) => { to: string; label: string };
}

/** Shared Tournament Champions Wall shown whenever the Final match is OFFICIAL with a winner. */
export function ChampionsWall({ matches, teams, finalLink }: ChampionsWallProps) {
  const finalMatch = matches.find(
    (m) => m.slotLabel === 'Final' && m.status === 'OFFICIAL' && m.winnerTeam?.name,
  );
  const championName = finalMatch?.winnerTeam?.name ?? null;
  if (!finalMatch || !championName) return null;

  const championTeam = teams?.find((t) => t.name === championName);
  const runnerUpName =
    (finalMatch.homeTeam?.name === championName ? finalMatch.awayTeam?.name : finalMatch.homeTeam?.name) ?? null;
  const championShortCode =
    championTeam?.shortCode ??
    (championName
      .split(/\s+/)
      .filter(Boolean)
      .map((w) => w[0])
      .join('')
      .slice(0, 3)
      .toUpperCase() || 'CH');

  const resultText = finalMatch.walkoverReason
    ? `Official Final Result · ${finalMatch.walkoverReason}`
    : runnerUpName
      ? `${championName} defeated ${runnerUpName} in the Final`
      : `${championName} crowned Tournament Champions`;

  const action = finalMatch.id && finalLink ? finalLink(finalMatch.id) : null;

  return (
    <section className="mc-champions-wall" aria-label="Tournament Champions Wall">
      <div className="mc-champions-head">
        <span className="mc-champions-crown">Tournament Champions Wall</span>
        {action && (
          <Link className="button secondary sm" to={action.to}>
            {action.label}
          </Link>
        )}
      </div>
      <div className="mc-champions-body">
        <div className="mc-champions-winner">
          <TeamBadge shortCode={championShortCode} logoUrl={championTeam?.logoUrl ?? null} />
          <div style={{ minWidth: 0 }}>
            <h2 className="mc-champions-name">{championName}</h2>
            <p className="mc-champions-result">{resultText}</p>
          </div>
        </div>
        {runnerUpName && (
          <div className="mc-champions-runnerup">
            <span className="mc-stat-label" style={{ marginBottom: 0 }}>Runner-up</span>
            <strong style={{ color: 'var(--ink, #f8fafc)' }}>{runnerUpName}</strong>
          </div>
        )}
      </div>
    </section>
  );
}
