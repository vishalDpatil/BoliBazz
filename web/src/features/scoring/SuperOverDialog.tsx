import { useState } from 'react';
import { ApiError, api, type MatchScoringView } from '../../api';

/**
 * S28: Super Over setup, part of the live-scoring screen for a tied match. Nominate 3 batters + 1 bowler per
 * team; called again for each repeat round on a further tie (BR-SO-03) — same form, new nominations. LLD §B.6.
 */
export function SuperOverDialog({ base, version, onDone, onCancel }: {
  base: string; version: number; onDone: (v: MatchScoringView) => void; onCancel: () => void;
}) {
  const [teamABatters, setTeamABatters] = useState(['', '', '']);
  const [teamABowler, setTeamABowler] = useState('');
  const [teamBBatters, setTeamBBatters] = useState(['', '', '']);
  const [teamBBowler, setTeamBBowler] = useState('');
  const [error, setError] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);

  const ready = teamABatters.every(Boolean) && teamBBatters.every(Boolean) && teamABowler && teamBBowler;

  async function start() {
    setBusy(true); setError(null);
    try {
      const v = await api<MatchScoringView>(`${base}/super-over/start`, {
        method: 'POST',
        body: { teamABatters, teamABowler, teamBBatters, teamBBowler },
        headers: { 'If-Match': String(version) },
      });
      onDone(v);
    } catch (e) {
      setError(e instanceof ApiError ? e.message : 'Something went wrong. Please try again.');
    } finally {
      setBusy(false);
    }
  }

  return (
    <div className="card" role="dialog" aria-label="Super Over nominations" style={{ borderColor: 'var(--amber, #f59e0b)' }}>
      <div className="row spread" style={{ marginBottom: '0.75rem' }}>
        <div>
          <p className="mc-eyebrow" style={{ margin: 0 }}>Tie-breaker setup</p>
          <h3 style={{ margin: 0 }}>Super Over: nominate players</h3>
        </div>
        <button className="secondary sm" onClick={onCancel}>Cancel</button>
      </div>
      {error && <div className="alert error" role="alert">{error}</div>}

      <div className="grid2">
        <div className="card" style={{ background: 'var(--card-2, #131c31)', marginBottom: '0.6rem' }}>
          <h4 style={{ marginTop: 0 }}>Team A</h4>
          <BatterInputs idPrefix="a" values={teamABatters} onChange={setTeamABatters} />
          <div className="field" style={{ marginBottom: 0 }}>
            <label htmlFor="bowler-a">Bowler (squad member id)</label>
            <input id="bowler-a" value={teamABowler} onChange={(e) => setTeamABowler(e.target.value)} />
          </div>
        </div>

        <div className="card" style={{ background: 'var(--card-2, #131c31)', marginBottom: '0.6rem' }}>
          <h4 style={{ marginTop: 0 }}>Team B</h4>
          <BatterInputs idPrefix="b" values={teamBBatters} onChange={setTeamBBatters} />
          <div className="field" style={{ marginBottom: 0 }}>
            <label htmlFor="bowler-b">Bowler (squad member id)</label>
            <input id="bowler-b" value={teamBBowler} onChange={(e) => setTeamBBowler(e.target.value)} />
          </div>
        </div>
      </div>

      <div className="row">
        <button onClick={start} disabled={busy || !ready}>Start Super Over</button>
        <button className="secondary" onClick={onCancel} disabled={busy}>Cancel</button>
      </div>
    </div>
  );
}

function BatterInputs({ idPrefix, values, onChange }: { idPrefix: string; values: string[]; onChange: (v: string[]) => void }) {
  return (
    <>
      {values.map((v, i) => (
        <div className="field" key={i}>
          <label htmlFor={`batter-${idPrefix}-${i}`}>Batter {i + 1} (squad member id)</label>
          <input id={`batter-${idPrefix}-${i}`} value={v}
            onChange={(e) => onChange(values.map((x, j) => (j === i ? e.target.value : x)))} />
        </div>
      ))}
    </>
  );
}
