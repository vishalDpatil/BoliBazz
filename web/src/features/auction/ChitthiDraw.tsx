import { useState } from 'react';

type Team = { teamId: string; teamName: string };
type Player = { id: string; name: string };
type Pick = { owner: string; team: Team; player: Player };

function choose<T>(pool: T[]) {
  return pool[Math.floor(Math.random() * pool.length)];
}

export function ChitthiDraw({ teams, players, review }: {
  teams: Team[];
  players: Player[];
  review: (team: Team, player: Player) => void;
}) {
  const [names, setNames] = useState('');
  const [picks, setPicks] = useState<Pick[]>([]);
  const owners = [...new Set(names.split('\n').map(n => n.trim()).filter(Boolean))];
  const remaining = owners.filter(o => !picks.some(p => p.owner === o));
  const available = teams.filter(t => !picks.some(p => p.team.teamId === t.teamId));
  const pool = players.filter(a => !picks.some(p => p.player.id === a.id));

  return (
    <details className="card">
      <summary>Chitthi draw · <span lang="mr">चिठ्ठी सोडत</span></summary>
      <p>Preview random pairings without repeats. Owner names stay on this screen. Review each captain below before assigning.</p>
      <label>Owner names (one unique name per line)
        <textarea disabled={!!picks.length} value={names} onChange={e => setNames(e.target.value)} />
      </label>
      <div className="btn-row">
        <button disabled={!remaining.length || !available.length || !pool.length}
          onClick={() => setPicks([...picks, { owner: choose(remaining), team: choose(available), player: choose(pool) }])}>
          Draw next
        </button>
        <button className="secondary" disabled={!picks.length} onClick={() => setPicks([])}>Reset preview</button>
      </div>
      <ol className="draw-results" aria-live="polite">
        {picks.map(({ owner, team, player }) => (
          <li key={team.teamId}>
            {owner} → <strong>{team.teamName}</strong> · {player.name}
            <button className="secondary sm" disabled={!teams.some(t => t.teamId === team.teamId) || !players.some(a => a.id === player.id)}
              onClick={() => review(team, player)}>Review captain</button>
          </li>
        ))}
      </ol>
    </details>
  );
}
