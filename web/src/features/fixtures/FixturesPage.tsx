import { useState } from 'react';
import { useQuery, useQueryClient } from '@tanstack/react-query';
import { Link, useParams } from 'react-router-dom';
import { ApiError, api, type MatchView, type RegenerateResult, type RulesView, type Team } from '../../api';
import { TeamBadge } from '../../shared/ui/components';
import { ChampionsWall } from './ChampionsWall';
import { PlayoffBracket } from './PlayoffBracket';
import { STAGE_LABEL, STATUS_LABEL } from './shared';
import { WalkoverDialog } from './WalkoverDialog';
import '../scoring/match-center.css';

/** S24: fixtures list, organizer. Round-robin table or knockout/playoff bracket grouped by round; inline
 * edit of date/time/court; regenerate with impact; walkover per unplayed fixture. LLD §B.6. */
export function FixturesPage() {
  const { tid } = useParams();
  const qc = useQueryClient();
  const fixtures = useQuery({ queryKey: ['fixtures', tid], queryFn: () => api<MatchView[]>(`/api/v1/tournaments/${tid}/fixtures`) });
  const rules = useQuery({ queryKey: ['rules', tid], queryFn: () => api<RulesView>(`/api/v1/tournaments/${tid}/rules`) });
  const teams = useQuery({ queryKey: ['teams', tid], queryFn: () => api<Team[]>(`/api/v1/tournaments/${tid}/teams`) });
  const teamLogos = new Map((teams.data ?? []).map((t) => [t.id, t.logoUrl]));
  const [walkoverMatch, setWalkoverMatch] = useState<MatchView | null>(null);
  const [confirmRegen, setConfirmRegen] = useState(false);
  const [impact, setImpact] = useState<{ added: number; removed: number } | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);

  function setMatches(matches: MatchView[]) {
    qc.setQueryData(['fixtures', tid], matches);
  }

  async function regenerate() {
    setBusy(true); setError(null);
    try {
      const r = await api<RegenerateResult>(`/api/v1/tournaments/${tid}/fixtures/regenerate`, { method: 'POST' });
      setMatches(r.matches);
      setImpact({ added: r.added, removed: r.removed });
      setConfirmRegen(false);
    } catch (e) {
      setError(e instanceof ApiError ? e.message : 'Something went wrong. Please try again.');
    } finally {
      setBusy(false);
    }
  }

  async function saveSchedule(m: MatchView, date: string, time: string, court: string) {
    setError(null);
    try {
      const updated = await api<MatchView>(`/api/v1/tournaments/${tid}/fixtures/${m.id}`, {
        method: 'PATCH', body: { date: date || null, time: time || null, court: court || null },
        headers: { 'If-Match': String(m.version) },
      });
      setMatches((fixtures.data ?? []).map((x) => (x.id === updated.id ? updated : x)));
    } catch (e) {
      setError(e instanceof ApiError ? e.message : 'Something went wrong. Please try again.');
    }
  }

  function onWalkoverDone(m: MatchView) {
    setMatches((fixtures.data ?? []).map((x) => (x.id === m.id ? m : x)));
    setWalkoverMatch(null);
  }

  if (!fixtures.data) return <p className="muted">Loading fixtures…</p>;

  const matches = fixtures.data;
  const groups = groupByStageAndRound(matches);
  const format = rules.data?.rules.format;

  return (
    <div className="screen fixtures-screen">
      {error && <div className="alert error" role="alert">{error}</div>}
      <div className="mc-page-header">
        <div>
          <p className="mc-eyebrow">Match Center · Schedule</p>
          <p className="muted" style={{ margin: 0 }}>
            {format ? `Format: ${format.replace(/_/g, ' ')}` : ''} · {matches.length} fixtures
          </p>
        </div>
        <button className="secondary sm" onClick={() => setConfirmRegen(true)} disabled={busy}>Regenerate fixtures</button>
      </div>

      {confirmRegen && (
        <div className="card" style={{ borderColor: 'var(--amber, #f59e0b)' }}>
          <p style={{ marginTop: 0 }}>This replaces every scheduled fixture (one with a lineup or a walkover is left untouched and blocks
            the regenerate). Continue?</p>
          <div className="row">
            <button onClick={regenerate} disabled={busy}>Regenerate</button>
            <button className="secondary" onClick={() => setConfirmRegen(false)} disabled={busy}>Cancel</button>
          </div>
        </div>
      )}
      {impact && <p className="tick">✓ {impact.added} added, {impact.removed} removed.</p>}

      <ChampionsWall
        matches={matches}
        finalLink={(matchId) => ({ to: `/t/${tid}/matches/${matchId}/scoring`, label: 'Final Scorecard' })}
      />

      {matches.length === 0 && (
        <div className="card">
          <p className="muted" style={{ margin: 0 }}>No fixtures yet. Use Regenerate fixtures to create them.</p>
        </div>
      )}

      {groups.map(([stage, rounds]) => (
        <section key={stage}>
          <h2 className="mc-display" style={{ fontSize: '1.35rem' }}>{STAGE_LABEL[stage] ?? stage}</h2>
          {stage === 'PLAYOFF' && (
            <div className="card">
              <PlayoffBracket matches={matches} mode="organizer" tid={tid} />
            </div>
          )}
          {rounds.map(([round, rows]) => (
            <div className="card" key={`${stage}-${round}`}>
              <div className="row spread" style={{ marginBottom: '0.7rem' }}>
                <h3 style={{ margin: 0 }}>{stage === 'LEAGUE' ? `Round ${round}` : (rows[0].slotLabel ?? `Round ${round}`)}</h3>
                <span className="mc-meta-chip mc-mono">{rows.length} match{rows.length === 1 ? '' : 'es'}</span>
              </div>
              <ul className="mc-fixture-list">
                {rows.map((m) => (
                  <FixtureRow key={m.id} tid={tid!} match={m} teamLogos={teamLogos} onSave={saveSchedule} onWalkover={() => setWalkoverMatch(m)} />
                ))}
              </ul>
            </div>
          ))}
        </section>
      ))}

      {walkoverMatch && (
        <WalkoverDialog tid={tid!} match={walkoverMatch} onDone={onWalkoverDone} onCancel={() => setWalkoverMatch(null)} />
      )}
    </div>
  );
}

function groupByStageAndRound(matches: MatchView[]): [string, [number | string, MatchView[]][]][] {
  const byStage = new Map<string, MatchView[]>();
  for (const m of matches) {
    if (!byStage.has(m.stage)) byStage.set(m.stage, []);
    byStage.get(m.stage)!.push(m);
  }
  const order = ['LEAGUE', 'KNOCKOUT', 'PLAYOFF'];
  return [...byStage.entries()].sort((a, b) => order.indexOf(a[0]) - order.indexOf(b[0])).map(([stage, rows]) => {
    const byRound = new Map<number | string, MatchView[]>();
    for (const m of rows) {
      const key = m.round ?? m.slotLabel ?? 0;
      if (!byRound.has(key)) byRound.set(key, []);
      byRound.get(key)!.push(m);
    }
    const rounds = [...byRound.entries()].sort((a, b) => Number(a[0]) - Number(b[0]));
    return [stage, rounds] as [string, [number | string, MatchView[]][]];
  });
}

function FixtureRow({ tid, match, teamLogos, onSave, onWalkover }: {
  tid: string; match: MatchView; teamLogos: Map<string, string | null>; onSave: (m: MatchView, date: string, time: string, court: string) => void; onWalkover: () => void;
}) {
  const [editing, setEditing] = useState(false);
  const [date, setDate] = useState(match.date ?? '');
  const [time, setTime] = useState(match.time ?? '');
  const [court, setCourt] = useState(match.court ?? '');

  const unplayed = match.status === 'SCHEDULED' || match.status === 'LINEUPS_SET';
  const home = match.homeTeam?.name ?? match.homePlaceholder ?? 'TBD';
  const away = match.bye ? 'Bye' : (match.awayTeam?.name ?? match.awayPlaceholder ?? 'TBD');
  const initials = (name: string) => name.split(/\s+/).filter(Boolean).map((w) => w[0]).join('').slice(0, 3).toUpperCase() || 'TB';
  const statusTone = match.status === 'OFFICIAL' || match.status === 'LIVE' ? 'ok'
    : match.status === 'WALKOVER' || match.status === 'ABANDONED_BOTH_ABSENT' ? 'bad' : 'warn';

  return (
    <li className="mc-fixture-item">
      <div className="mc-fixture-head">
        <div className="mc-matchup">
          <TeamBadge shortCode={initials(home)} logoUrl={match.homeTeam ? (teamLogos.get(match.homeTeam.teamId) ?? null) : null} size="sm" />
          <strong>{home}</strong>
          <span className="mc-vs-pill">v</span>
          {!match.bye && <TeamBadge shortCode={initials(away)} logoUrl={match.awayTeam ? (teamLogos.get(match.awayTeam.teamId) ?? null) : null} size="sm" />}
          <strong>{away}</strong>
        </div>
        <span className={`status-pill ${statusTone}`}>
          {match.status === 'LIVE' && <span className="live-dot" aria-hidden />}
          {STATUS_LABEL[match.status] ?? match.status}
        </span>
      </div>

      <div className="mc-meta-row">
        {match.date && <span className="mc-meta-chip mc-mono">{match.date}{match.time ? ` · ${match.time}` : ''}</span>}
        {!match.date && match.time && <span className="mc-meta-chip mc-mono">{match.time}</span>}
        {match.court && <span className="mc-meta-chip">{match.court}</span>}
        {match.winnerTeam && <span className="status-pill ok">Winner: {match.winnerTeam.name}</span>}
        {match.walkoverReason && <span className="mc-meta-chip">{match.walkoverReason}</span>}
        {match.repeatBowlerTeam && <span className="status-pill warn">{match.repeatBowlerTeam.name} need a repeat bowler</span>}
      </div>

      {editing && (
        <div className="card" style={{ background: 'var(--card, #0c1220)', marginBottom: 0 }}>
          <div className="grid2">
            <div className="field"><label>Date</label><input type="date" value={date} onChange={(e) => setDate(e.target.value)} /></div>
            <div className="field"><label>Time</label><input type="time" value={time} onChange={(e) => setTime(e.target.value)} /></div>
          </div>
          <div className="field"><label>Court</label><input value={court} onChange={(e) => setCourt(e.target.value)} /></div>
          <div className="row">
            <button onClick={() => { onSave(match, date, time, court); setEditing(false); }}>Save</button>
            <button className="secondary" onClick={() => setEditing(false)}>Cancel</button>
          </div>
        </div>
      )}

      <div className="row">
        {!editing && <button className="secondary sm" onClick={() => setEditing(true)}>Edit schedule</button>}
        {match.homeTeam && !match.bye && (
          <Link className="button secondary sm" to={`/t/${tid}/fixtures/${match.id}/lineup/${match.homeTeam.teamId}`}>{home} lineup</Link>
        )}
        {match.awayTeam && !match.bye && (
          <Link className="button secondary sm" to={`/t/${tid}/fixtures/${match.id}/lineup/${match.awayTeam.teamId}`}>{away} lineup</Link>
        )}
        {match.homeTeam && match.awayTeam && !match.bye && match.status !== 'SCHEDULED' && (
          <Link className="button sm" to={`/t/${tid}/matches/${match.id}/scoring`}>Score match</Link>
        )}
        {unplayed && !match.bye && <button className="secondary sm" onClick={onWalkover}>Walkover</button>}
      </div>
    </li>
  );
}
