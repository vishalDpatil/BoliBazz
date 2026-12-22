import { useState } from 'react';

export function TossForm({ onSubmit, battingTeamId, teams, busy }: {
  onSubmit: (wonByTeamId: string, decision: string) => void;
  battingTeamId: string | null | undefined;
  teams?: { teamId: string; name: string }[];
  busy: boolean;
}) {
  const [wonByTeamId, setWonByTeamId] = useState(battingTeamId ?? '');
  const [decision, setDecision] = useState('BAT');
  const hasTeams = Boolean(teams && teams.length > 0);
  return (
    <div className="card">
      <p className="mc-eyebrow">Pre-match setup</p>
      <h3 style={{ marginTop: 0 }}>Toss</h3>
      <div className="grid2">
        <div className="field">
          <label htmlFor="toss-team">Won by</label>
          {hasTeams ? (
            <div className="row" role="group" aria-label="Toss winner" style={{ gap: '0.5rem' }}>
              {teams!.map((t) => (
                <button
                  key={t.teamId}
                  type="button"
                  className={wonByTeamId === t.teamId ? '' : 'secondary'}
                  aria-pressed={wonByTeamId === t.teamId}
                  onClick={() => setWonByTeamId(t.teamId)}
                >
                  {t.name}
                </button>
              ))}
            </div>
          ) : (
            <input id="toss-team" value={wonByTeamId} onChange={(e) => setWonByTeamId(e.target.value)} />
          )}
        </div>
        <div className="field">
          <label htmlFor="toss-decision">Decision</label>
          <select id="toss-decision" value={decision} onChange={(e) => setDecision(e.target.value)}>
            <option value="BAT">Bat</option>
            <option value="BOWL">Bowl</option>
          </select>
        </div>
      </div>
      <button onClick={() => onSubmit(wonByTeamId, decision)} disabled={busy || !wonByTeamId}>Record toss</button>
    </div>
  );
}
