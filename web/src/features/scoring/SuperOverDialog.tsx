import { useState } from 'react';
import { ApiError, api, type MatchScoringView } from '../../api';

type RosterPlayer = { squadMemberId: string; name: string; teamId: string };
type TeamRef = { teamId: string; name: string };

/**
 * S28: Super Over setup, part of the live-scoring screen for a tied match. Nominate 3 batters + 1 bowler per
 * team; called again for each repeat round on a further tie (BR-SO-03) — same form, new nominations. LLD §B.6.
 */
export function SuperOverDialog({ base, version, roster, teamA, teamB, onDone, onCancel }: {
  base: string;
  version: number;
  roster: RosterPlayer[];
  teamA?: TeamRef;
  teamB?: TeamRef;
  onDone: (v: MatchScoringView) => void;
  onCancel: () => void;
}) {
  const [teamABatters, setTeamABatters] = useState(['', '', '']);
  const [teamABowler, setTeamABowler] = useState('');
  const [teamBBatters, setTeamBBatters] = useState(['', '', '']);
  const [teamBBowler, setTeamBBowler] = useState('');
  const [error, setError] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);

  const distinctTeamIds = [...new Set(roster.map((p) => p.teamId))];
  const teamAId = teamA?.teamId ?? distinctTeamIds[0];
  const teamBId = teamB?.teamId ?? distinctTeamIds[1];
  const teamARoster = teamAId ? roster.filter((p) => p.teamId === teamAId) : roster;
  const teamBRoster = teamBId ? roster.filter((p) => p.teamId === teamBId) : roster;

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
          <h4 style={{ marginTop: 0 }}>{teamA?.name ?? 'Team A'}</h4>
          <BatterSelects idPrefix="a" values={teamABatters} players={teamARoster} onChange={setTeamABatters} />
          <div className="field" style={{ marginBottom: 0 }}>
            <label htmlFor="bowler-a">Bowler</label>
            <select id="bowler-a" value={teamABowler} onChange={(e) => setTeamABowler(e.target.value)}>
              <option value="">Select bowler…</option>
              {teamARoster.map((p) => (
                <option key={p.squadMemberId} value={p.squadMemberId}>{p.name}</option>
              ))}
            </select>
          </div>
        </div>

        <div className="card" style={{ background: 'var(--card-2, #131c31)', marginBottom: '0.6rem' }}>
          <h4 style={{ marginTop: 0 }}>{teamB?.name ?? 'Team B'}</h4>
          <BatterSelects idPrefix="b" values={teamBBatters} players={teamBRoster} onChange={setTeamBBatters} />
          <div className="field" style={{ marginBottom: 0 }}>
            <label htmlFor="bowler-b">Bowler</label>
            <select id="bowler-b" value={teamBBowler} onChange={(e) => setTeamBBowler(e.target.value)}>
              <option value="">Select bowler…</option>
              {teamBRoster.map((p) => (
                <option key={p.squadMemberId} value={p.squadMemberId}>{p.name}</option>
              ))}
            </select>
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

function BatterSelects({ idPrefix, values, players, onChange }: {
  idPrefix: string; values: string[]; players: RosterPlayer[]; onChange: (v: string[]) => void;
}) {
  return (
    <>
      {values.map((v, i) => (
        <div className="field" key={i}>
          <label htmlFor={`batter-${idPrefix}-${i}`}>Batter {i + 1}</label>
          <select
            id={`batter-${idPrefix}-${i}`}
            value={v}
            onChange={(e) => onChange(values.map((x, j) => (j === i ? e.target.value : x)))}
          >
            <option value="">Select batter {i + 1}…</option>
            {players.map((p) => {
              const takenElsewhere = values.some((other, j) => j !== i && other === p.squadMemberId);
              return (
                <option key={p.squadMemberId} value={p.squadMemberId} disabled={takenElsewhere}>
                  {p.name}
                </option>
              );
            })}
          </select>
        </div>
      ))}
    </>
  );
}
