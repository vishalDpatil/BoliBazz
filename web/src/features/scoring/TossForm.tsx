import { useState } from 'react';

export function TossForm({ onSubmit, battingTeamId, busy }: {
  onSubmit: (wonByTeamId: string, decision: string) => void;
  battingTeamId: string | null | undefined;
  busy: boolean;
}) {
  const [wonByTeamId, setWonByTeamId] = useState(battingTeamId ?? '');
  const [decision, setDecision] = useState('BAT');
  return (
    <div className="card">
      <p className="mc-eyebrow">Pre-match setup</p>
      <h3 style={{ marginTop: 0 }}>Toss</h3>
      <div className="grid2">
        <div className="field">
          <label htmlFor="toss-team">Won by (team id)</label>
          <input id="toss-team" value={wonByTeamId} onChange={(e) => setWonByTeamId(e.target.value)} />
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
