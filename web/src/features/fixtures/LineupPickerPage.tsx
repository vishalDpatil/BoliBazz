import { useState } from 'react';
import { useQuery, useQueryClient } from '@tanstack/react-query';
import { Link, useParams } from 'react-router-dom';
import {
  ApiError, api,
  type EligiblePlayerView, type LineupSubmitResult, type MatchView, type RulesView,
} from '../../api';
import { ROLE_LABEL } from '../auction/shared';
import { previewBowlingFeasibility, previewHeadcount } from './shared';
import '../scoring/match-center.css';

/** S25: lineup picker, organizer. Checklist of the team's active squad; live count vs required/accepted
 * size; inline bowling-pattern feedback; submit disabled until feasible. LLD §B.6. */
export function LineupPickerPage() {
  const { tid, matchId, teamId } = useParams();
  const qc = useQueryClient();
  const fixtures = useQuery({ queryKey: ['fixtures', tid], queryFn: () => api<MatchView[]>(`/api/v1/tournaments/${tid}/fixtures`) });
  const rules = useQuery({ queryKey: ['rules', tid], queryFn: () => api<RulesView>(`/api/v1/tournaments/${tid}/rules`) });
  const players = useQuery({
    queryKey: ['eligible-players', tid, matchId, teamId],
    queryFn: () => api<EligiblePlayerView[]>(`/api/v1/tournaments/${tid}/fixtures/${matchId}/lineups/${teamId}/eligible-players`),
  });
  const [selected, setSelected] = useState<Set<string>>(new Set());
  const [error, setError] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);
  const [result, setResult] = useState<LineupSubmitResult | null>(null);

  const match = fixtures.data?.find((m) => m.id === matchId);
  if (!match || !rules.data || !players.data) return <p className="muted">Loading lineup…</p>;

  const teamName = match.homeTeam?.teamId === teamId ? match.homeTeam.name
    : match.awayTeam?.teamId === teamId ? match.awayTeam?.name : 'Team';
  const matchVersion = match.version;

  const available = players.data.length;
  const required = rules.data.rules.playingSide;
  const headcount = previewHeadcount(available, required);
  const bowling = previewBowlingFeasibility(selected.size, rules.data.rules.oversPerSide,
    rules.data.rules.bowlingPatternType, rules.data.rules.bowlingPattern);

  function toggle(id: string) {
    setSelected((s) => {
      const next = new Set(s);
      if (next.has(id)) next.delete(id); else next.add(id);
      return next;
    });
  }

  async function submit() {
    setBusy(true); setError(null);
    try {
      const r = await api<LineupSubmitResult>(`/api/v1/tournaments/${tid}/fixtures/${matchId}/lineups/${teamId}`, {
        method: 'POST', body: { squadMemberIds: [...selected] }, headers: { 'If-Match': String(matchVersion) },
      });
      setResult(r);
      qc.invalidateQueries({ queryKey: ['fixtures', tid] });
    } catch (e) {
      setError(e instanceof ApiError ? e.message : 'Something went wrong. Please try again.');
    } finally {
      setBusy(false);
    }
  }

  if (result) {
    return (
      <div className="card">
        <h2>Lineup submitted</h2>
        <p className="tick">✓ {result.accepted} selected (of {result.requiredSize} required).</p>
        {result.repeatBowlerNeeded && (
          <p className="alert warn">
            {result.accepted} selected — one player will need to bowl a second over, with the batting side's
            confirmation on the day.
          </p>
        )}
        <Link to={`/t/${tid}/fixtures`}>Back to fixtures</Link>
      </div>
    );
  }

  return (
    <div>
      <div className="mc-page-header">
        <div>
          <p className="mc-eyebrow">Match Center · Playing XI</p>
          <h2 className="mc-display" style={{ margin: 0, fontSize: '1.6rem' }}>{teamName}: lineup</h2>
        </div>
        <span className={`status-pill ${selected.size === headcount.requiredSize ? 'ok' : 'warn'} mc-mono`}>
          {selected.size} / {headcount.requiredSize} selected
        </span>
      </div>
      {error && <div className="alert error" role="alert">{error}</div>}

      {headcount.walkoverRequired ? (
        <div className="alert error" role="alert">
          Only {available} players are available ({required} required) — more than one short. Record a walkover
          for this fixture instead of submitting a lineup.
          <div className="row" style={{ marginTop: '0.5rem' }}><Link className="button secondary sm" to={`/t/${tid}/fixtures`}>Back to fixtures</Link></div>
        </div>
      ) : (
        <div className="card">
          <p className="muted" style={{ marginTop: 0 }}>
            {selected.size} selected of {headcount.requiredSize} required ({available} available)
            {headcount.requiredSize < required && ' · playing one short'}
          </p>
          {bowling === 'FEASIBLE_NEEDS_REPEAT_BOWLER' && (
            <p className="alert warn">
              {selected.size} selected — one player will need to bowl a second over, with the batting side's
              confirmation on the day.
            </p>
          )}
          {bowling === 'REJECTED' && selected.size === headcount.requiredSize && (
            <p className="alert error" role="alert">
              This lineup size can't cover the bowling pattern. Record a walkover instead.
            </p>
          )}

          <ul className="teamlist">
            {players.data.map((p) => {
              const checked = selected.has(p.squadMemberId);
              return (
                <li key={p.squadMemberId}>
                  <label className="row" style={{ flex: 1, cursor: 'pointer', margin: 0 }}>
                    <input
                      type="checkbox"
                      style={{ width: 'auto', minHeight: 'auto' }}
                      checked={checked}
                      onChange={() => toggle(p.squadMemberId)}
                    />
                    <span style={{ flex: 1 }}>
                      <strong>{p.name}</strong>
                    </span>
                    <span className="role-pill">{ROLE_LABEL[p.role] ?? p.role}</span>
                  </label>
                </li>
              );
            })}
          </ul>

          <div className="row" style={{ marginTop: '1rem' }}>
            <button onClick={submit} disabled={busy || selected.size !== headcount.requiredSize || bowling === 'REJECTED'}>
              Submit lineup
            </button>
            <Link to={`/t/${tid}/fixtures`} className="button secondary">Cancel</Link>
          </div>
        </div>
      )}
    </div>
  );
}
