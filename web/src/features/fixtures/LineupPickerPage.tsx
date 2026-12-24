import { useEffect, useState } from 'react';
import { useQuery, useQueryClient } from '@tanstack/react-query';
import { Link, useParams } from 'react-router-dom';
import {
  ApiError, api,
  type EligiblePlayerView, type LineupSubmitResult, type MatchView, type RulesView,
} from '../../api';
import { ROLE_LABEL } from '../auction/shared';
import { previewBowlingFeasibility, previewHeadcount } from './shared';
import '../scoring/match-center.css';

/** S25: lineup picker for organizer and scorer. Pre-selects available players up to required size so
 * match-day confirmation is one tap when everyone is available. LLD §B.6. */
export function LineupPickerPage({ scope = 'organizer' }: { scope?: 'organizer' | 'scorer' }) {
  const { tid, matchId, teamId } = useParams();
  const qc = useQueryClient();
  const isScorer = scope === 'scorer';
  const fixturesKey = isScorer ? ['scorer-fixtures'] : ['fixtures', tid];
  const backPath = isScorer ? '/scorer' : `/t/${tid}/fixtures`;
  const eligibleUrl = isScorer
    ? `/api/v1/scorer/fixtures/${matchId}/lineups/${teamId}/eligible-players`
    : `/api/v1/tournaments/${tid}/fixtures/${matchId}/lineups/${teamId}/eligible-players`;
  const submitUrl = isScorer
    ? `/api/v1/scorer/fixtures/${matchId}/lineups/${teamId}`
    : `/api/v1/tournaments/${tid}/fixtures/${matchId}/lineups/${teamId}`;

  const fixtures = useQuery({
    queryKey: fixturesKey,
    queryFn: () => api<MatchView[]>(isScorer ? '/api/v1/scorer/fixtures' : `/api/v1/tournaments/${tid}/fixtures`),
  });
  const rules = useQuery({
    queryKey: isScorer ? ['scorer-rules'] : ['rules', tid],
    queryFn: () => api<RulesView>(isScorer ? '/api/v1/scorer/rules' : `/api/v1/tournaments/${tid}/rules`),
  });
  const players = useQuery({
    queryKey: ['eligible-players', scope, tid, matchId, teamId],
    queryFn: () => api<EligiblePlayerView[]>(eligibleUrl),
  });
  const [selected, setSelected] = useState<Set<string>>(new Set());
  const [initialized, setInitialized] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);
  const [result, setResult] = useState<LineupSubmitResult | null>(null);

  useEffect(() => {
    setInitialized(false);
    setSelected(new Set());
    setResult(null);
  }, [matchId, teamId]);

  useEffect(() => {
    if (initialized || !players.data || !rules.data) return;
    const headcount = previewHeadcount(players.data.length, rules.data.rules.playingSide);
    const defaultIds = players.data.slice(0, headcount.requiredSize).map((p) => p.squadMemberId);
    setSelected(new Set(defaultIds));
    setInitialized(true);
  }, [initialized, players.data, rules.data]);

  if (fixtures.isError || rules.isError || players.isError) {
    const err = fixtures.error ?? rules.error ?? players.error;
    return (
      <div className={isScorer ? 'page' : ''}>
        <div className="alert error" role="alert">
          {err instanceof ApiError ? err.message : 'Could not load lineup.'}
        </div>
        <Link className="button secondary" to={backPath}>Back</Link>
      </div>
    );
  }
  const match = fixtures.data?.find((m) => m.id === matchId);
  if (!match || !rules.data || !players.data) return <p className={isScorer ? 'page muted' : 'muted'}>Loading lineup…</p>;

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

  function selectDefaultAll() {
    if (!players.data) return;
    setSelected(new Set(players.data.slice(0, headcount.requiredSize).map((p) => p.squadMemberId)));
  }

  async function submit() {
    setBusy(true); setError(null);
    try {
      const r = await api<LineupSubmitResult>(submitUrl, {
        method: 'POST', body: { squadMemberIds: [...selected] }, headers: { 'If-Match': String(matchVersion) },
      });
      setResult(r);
      qc.invalidateQueries({ queryKey: fixturesKey });
    } catch (e) {
      setError(e instanceof ApiError ? e.message : 'Something went wrong. Please try again.');
    } finally {
      setBusy(false);
    }
  }

  const wrap = (node: React.ReactNode) => (isScorer ? <main className="page">{node}</main> : <>{node}</>);

  if (result) {
    return wrap(
      <div className="card">
        <h2>Lineup submitted</h2>
        <p className="tick">✓ {result.accepted} selected (of {result.requiredSize} required).</p>
        {result.repeatBowlerNeeded && (
          <p className="alert warn">
            {result.accepted} selected — one player will need to bowl a second over, with the batting side's
            confirmation on the day.
          </p>
        )}
        <div className="row">
          {isScorer && result.match.status === 'LINEUPS_SET' && (
            <Link className="button" to={`/scorer/matches/${matchId}/scoring`}>Start pre-match setup</Link>
          )}
          <Link className={isScorer && result.match.status === 'LINEUPS_SET' ? 'button secondary' : 'button'} to={backPath}>
            {isScorer ? 'Back to scorer home' : 'Back to fixtures'}
          </Link>
        </div>
      </div>
    );
  }

  return wrap(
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
          <div className="row" style={{ marginTop: '0.5rem' }}><Link className="button secondary sm" to={backPath}>Back</Link></div>
        </div>
      ) : (
        <div className="card">
          <div className="row spread" style={{ marginBottom: '0.6rem' }}>
            <p className="muted" style={{ margin: 0 }}>
              {selected.size} selected of {headcount.requiredSize} required ({available} available)
              {headcount.requiredSize < required && ' · playing one short'}
            </p>
            <div className="row" style={{ gap: '0.4rem' }}>
              <button type="button" className="secondary sm" onClick={selectDefaultAll}>Select all</button>
              <button type="button" className="secondary sm" onClick={() => setSelected(new Set())}>Clear</button>
            </div>
          </div>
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
              Confirm lineup
            </button>
            <Link to={backPath} className="button secondary">Cancel</Link>
          </div>
        </div>
      )}
    </div>
  );
}
