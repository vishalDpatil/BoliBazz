# Frontend source: web/src/features/fixtures

Part of the BoliBazz full-source export. Each file below is exact. Recreate with `python docs/rebuild/restore_from_docs.py <folder>` or copy by hand.

| File | Lines |
|---|---|
| `web/src/features/fixtures/ChampionsWall.tsx` | 70 |
| `web/src/features/fixtures/FixturesPage.tsx` | 221 |
| `web/src/features/fixtures/LineupPickerPage.tsx` | 149 |
| `web/src/features/fixtures/PlayoffBracket.tsx` | 208 |
| `web/src/features/fixtures/PublicFixturesPage.tsx` | 109 |
| `web/src/features/fixtures/WalkoverDialog.tsx` | 64 |
| `web/src/features/fixtures/shared.ts` | 28 |

<!-- FILE: web/src/features/fixtures/ChampionsWall.tsx -->
### `web/src/features/fixtures/ChampionsWall.tsx`
```tsx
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
```

<!-- FILE: web/src/features/fixtures/FixturesPage.tsx -->
### `web/src/features/fixtures/FixturesPage.tsx`
```tsx
import { useState } from 'react';
import { useQuery, useQueryClient } from '@tanstack/react-query';
import { Link, useParams } from 'react-router-dom';
import { ApiError, api, type MatchView, type RegenerateResult, type RulesView } from '../../api';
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
    <div>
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
                  <FixtureRow key={m.id} tid={tid!} match={m} onSave={saveSchedule} onWalkover={() => setWalkoverMatch(m)} />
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

function FixtureRow({ tid, match, onSave, onWalkover }: {
  tid: string; match: MatchView; onSave: (m: MatchView, date: string, time: string, court: string) => void; onWalkover: () => void;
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
          <span className="badge sm" aria-hidden>{initials(home)}</span>
          <strong>{home}</strong>
          <span className="mc-vs-pill">v</span>
          {!match.bye && <span className="badge sm" aria-hidden>{initials(away)}</span>}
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
```

<!-- FILE: web/src/features/fixtures/LineupPickerPage.tsx -->
### `web/src/features/fixtures/LineupPickerPage.tsx`
```tsx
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
```

<!-- FILE: web/src/features/fixtures/PlayoffBracket.tsx -->
### `web/src/features/fixtures/PlayoffBracket.tsx`
```tsx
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

function buildColumns(playoffMatches: BracketMatch[]): BracketColumn[] {
  const bySlot = new Map<string, BracketMatch>();
  for (const m of playoffMatches) {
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

  // TOP2 or generic fallback
  return [{ key: 'playoffs', title: 'Championship', matches: playoffMatches }];
}

/**
 * Visual Playoff Bracket Tree for TOP2, TOP4 (SF1/SF2/Final), and IPL (Q1/Eliminator/Q2/Final) stages.
 */
export function PlayoffBracket({ matches, mode, code, tid }: PlayoffBracketProps) {
  const playoffMatches = matches.filter((m) => m.stage === 'PLAYOFF');
  if (playoffMatches.length === 0) return null;

  const columns = buildColumns(playoffMatches);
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

                    {(m.date || m.time || m.court) && (
                      <div className="mc-bracket-meta">
                        {m.date && (
                          <span className="mc-meta-chip mc-mono">
                            {m.date}
                            {m.time ? ` · ${m.time}` : ''}
                          </span>
                        )}
                        {!m.date && m.time && <span className="mc-meta-chip mc-mono">{m.time}</span>}
                        {m.court && <span className="mc-meta-chip">{m.court}</span>}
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
```

<!-- FILE: web/src/features/fixtures/PublicFixturesPage.tsx -->
### `web/src/features/fixtures/PublicFixturesPage.tsx`
```tsx
import { useQuery } from '@tanstack/react-query';
import { Link, useParams } from 'react-router-dom';
import { api, type PublicFixturesView, type PublicMatchView } from '../../api';
import { PlayoffBracket } from './PlayoffBracket';
import { STAGE_LABEL, STATUS_LABEL } from './shared';
import '../scoring/match-center.css';

/** S26: public fixtures / bracket, `/v/{code}/fixtures`. Read-only version of S24's data; placeholders
 * shown as "1st place v 4th place" / "Winner SF1" until filled. LLD §B.6. */
export function PublicFixturesPage() {
  const { code } = useParams();
  const q = useQuery({
    queryKey: ['public-fixtures', code],
    queryFn: () => api<PublicFixturesView>(`/api/v1/viewer/${encodeURIComponent(code ?? '')}/fixtures`),
  });

  if (!q.data) return <p className="muted">Loading fixtures…</p>;

  const order = ['LEAGUE', 'KNOCKOUT', 'PLAYOFF'];
  const byStage = new Map<string, PublicMatchView[]>();
  for (const m of q.data.matches) {
    if (!byStage.has(m.stage)) byStage.set(m.stage, []);
    byStage.get(m.stage)!.push(m);
  }
  const stages = [...byStage.entries()].sort((a, b) => order.indexOf(a[0]) - order.indexOf(b[0]));

  const initials = (name: string) => name.split(/\s+/).filter(Boolean).map((w) => w[0]).join('').slice(0, 3).toUpperCase() || 'TB';

  return (
    <>
      <div className="mc-page-header">
        <div>
          <p className="mc-eyebrow">Match Center · Viewing (read-only)</p>
          <h1 className="mc-display" style={{ margin: 0 }}>Fixtures</h1>
        </div>
      </div>
      {stages.length === 0 && (
        <div className="card">
          <p className="muted" style={{ margin: 0 }}>Fixtures haven't been generated yet.</p>
        </div>
      )}
      {stages.map(([stage, rows]) => (
        <section key={stage} className="card">
          <div className="row spread" style={{ marginBottom: '0.75rem' }}>
            <h2 className="mc-display" style={{ margin: 0 }}>{STAGE_LABEL[stage] ?? stage}</h2>
            <span className="mc-meta-chip mc-mono">{rows.length} match{rows.length === 1 ? '' : 'es'}</span>
          </div>
          {stage === 'PLAYOFF' ? (
            <PlayoffBracket matches={rows} mode="viewer" code={code} />
          ) : (
            <ul className="mc-fixture-list">
            {rows.map((m, i) => {
              const home = m.homeTeam?.name ?? m.homePlaceholder ?? 'TBD';
              const away = m.awayTeam?.name ?? m.awayPlaceholder ?? 'TBD';
              const statusTone = m.status === 'OFFICIAL' || m.status === 'LIVE' ? 'ok'
                : m.status === 'WALKOVER' || m.status === 'ABANDONED_BOTH_ABSENT' ? 'bad' : 'warn';
              return (
                <li key={i} className="mc-fixture-item">
                  <div className="mc-fixture-head">
                    <div className="mc-matchup">
                      <span className="badge sm" aria-hidden>{initials(home)}</span>
                      {m.bye ? (
                        <strong>{home} (bye)</strong>
                      ) : (
                        <>
                          <strong>{home}</strong>
                          <span className="mc-vs-pill">v</span>
                          <span className="badge sm" aria-hidden>{initials(away)}</span>
                          <strong>{away}</strong>
                        </>
                      )}
                    </div>
                    <span className={`status-pill ${statusTone}`}>
                      {m.status === 'LIVE' && <span className="live-dot" aria-hidden />}
                      {STATUS_LABEL[m.status] ?? m.status}
                    </span>
                  </div>

                  <div className="mc-meta-row">
                    {m.slotLabel && <span className="mc-meta-chip">{m.slotLabel}</span>}
                    {m.date && <span className="mc-meta-chip mc-mono">{m.date}{m.time ? ` · ${m.time}` : ''}</span>}
                    {!m.date && m.time && <span className="mc-meta-chip mc-mono">{m.time}</span>}
                    {m.court && <span className="mc-meta-chip">{m.court}</span>}
                    {m.lineupSet && <span className="status-pill ok">Lineups set</span>}
                    {m.winnerTeam && <span className="status-pill ok">Winner: {m.winnerTeam.name}</span>}
                  </div>

                  {!m.bye && m.id && (
                    <div className="row">
                      <Link className="button secondary sm"
                            to={`/v/${encodeURIComponent(code ?? '')}/matches/${m.id}`}>
                        Scorecard
                      </Link>
                      <Link className="button secondary sm"
                            to={`/v/${encodeURIComponent(code ?? '')}/big-screen?matchId=${m.id}`}>
                        Big screen
                      </Link>
                    </div>
                  )}
                </li>
              );
            })}
          </ul>
          )}
        </section>
      ))}
    </>
  );
}
```

<!-- FILE: web/src/features/fixtures/WalkoverDialog.tsx -->
### `web/src/features/fixtures/WalkoverDialog.tsx`
```tsx
import { useState } from 'react';
import { ApiError, api, type MatchView } from '../../api';

/** Walkover dialog, part of S24. Present team or both-absent, with a reason (BR-INT-05/06). LLD §B.6. */
export function WalkoverDialog({ tid, match, onDone, onCancel }: {
  tid: string; match: MatchView; onDone: (m: MatchView) => void; onCancel: () => void;
}) {
  const [presentTeamId, setPresentTeamId] = useState<string | 'BOTH_ABSENT'>(match.homeTeam?.teamId ?? 'BOTH_ABSENT');
  const [reason, setReason] = useState('');
  const [error, setError] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);

  async function confirm() {
    setBusy(true); setError(null);
    try {
      const m = await api<MatchView>(`/api/v1/tournaments/${tid}/fixtures/${match.id}/walkover`, {
        method: 'POST',
        body: { presentTeamId: presentTeamId === 'BOTH_ABSENT' ? null : presentTeamId, reason: reason || null },
        headers: { 'If-Match': String(match.version) },
      });
      onDone(m);
    } catch (e) {
      setError(e instanceof ApiError ? e.message : 'Something went wrong. Please try again.');
    } finally {
      setBusy(false);
    }
  }

  const teamOptions = [match.homeTeam, match.awayTeam].filter((t): t is NonNullable<typeof t> => t != null);

  return (
    <div className="card" role="dialog" aria-label="Record a walkover" style={{ borderColor: 'var(--amber, #f59e0b)' }}>
      <div className="row spread" style={{ marginBottom: '0.7rem' }}>
        <div>
          <p className="mc-eyebrow" style={{ margin: 0 }}>Fixture Resolution</p>
          <h3 style={{ margin: 0 }}>Record a walkover</h3>
        </div>
        <button className="secondary sm" onClick={onCancel}>Cancel</button>
      </div>
      {error && <div className="alert error" role="alert">{error}</div>}
      {teamOptions.length < 2 ? (
        <p className="muted">Both teams must be known before recording a walkover.</p>
      ) : (
        <>
          <div className="field">
            <label htmlFor="wo-present">Which team is present?</label>
            <select id="wo-present" value={presentTeamId} onChange={(e) => setPresentTeamId(e.target.value)}>
              {teamOptions.map((t) => <option key={t.teamId} value={t.teamId}>{t.name}</option>)}
              <option value="BOTH_ABSENT">Both teams absent</option>
            </select>
          </div>
          <div className="field">
            <label htmlFor="wo-reason">Reason</label>
            <input id="wo-reason" value={reason} onChange={(e) => setReason(e.target.value)} placeholder="Optional" />
          </div>
          <div className="row">
            <button onClick={confirm} disabled={busy}>Confirm walkover</button>
            <button className="secondary" onClick={onCancel} disabled={busy}>Cancel</button>
          </div>
        </>
      )}
    </div>
  );
}
```

<!-- FILE: web/src/features/fixtures/shared.ts -->
### `web/src/features/fixtures/shared.ts`
```ts
/** Shared bits for the module-4 screens (S24-S26), LLD §B.6. */

export const STAGE_LABEL: Record<string, string> = { LEAGUE: 'League', KNOCKOUT: 'Knockout', PLAYOFF: 'Playoff' };

export const STATUS_LABEL: Record<string, string> = {
  SCHEDULED: 'Scheduled', LINEUPS_SET: 'Lineups set', WALKOVER: 'Walkover', ABANDONED_BOTH_ABSENT: 'Abandoned (both absent)',
};

/**
 * Client-side preview of `BowlingPatternChecker` (LLD §B.3/P-54), so the lineup picker can show live feedback
 * while the organizer is still selecting players. The server re-checks the same rule on submit and is
 * authoritative; this is a preview only (shortcut: kept in sync by hand with the Java version, not shared code).
 */
export function previewBowlingFeasibility(
  selectedSize: number, oversPerSide: number, patternType: string, customPattern: number[] | null | undefined,
): 'FEASIBLE' | 'FEASIBLE_NEEDS_REPEAT_BOWLER' | 'REJECTED' {
  const required = patternType === 'FRESH_EVERY_OVER' ? oversPerSide : (customPattern?.length ?? oversPerSide);
  if (selectedSize >= required) return 'FEASIBLE';
  if (selectedSize === required - 1) return 'FEASIBLE_NEEDS_REPEAT_BOWLER';
  return 'REJECTED';
}

/** Client-side preview of `LineupHeadcountChecker` (BR-WDR-05/07). */
export function previewHeadcount(available: number, required: number): { requiredSize: number; walkoverRequired: boolean } {
  if (available >= required) return { requiredSize: required, walkoverRequired: false };
  if (available === required - 1) return { requiredSize: available, walkoverRequired: false };
  return { requiredSize: available, walkoverRequired: true };
}
```
