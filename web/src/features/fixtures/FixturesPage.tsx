import { useEffect, useRef, useState } from 'react';
import { useQuery, useQueryClient } from '@tanstack/react-query';
import { Link, useParams } from 'react-router-dom';
import { ApiError, api, type MatchView, type RegenerateResult, type RulesView, type Team } from '../../api';
import { QueryErrorNotice, TeamBadge } from '../../shared/ui/components';
import { ManOfTheMatchModal, markMomPopupDismissed } from '../scoring/ManOfTheMatchModal';
import { ChampionsWall } from './ChampionsWall';
import { PlayoffBracket } from './PlayoffBracket';
import { STAGE_LABEL, STATUS_LABEL } from './shared';
import { MATCH_STATUS_LABEL } from '../scoring/shared';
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
  const [statusFilter, setStatusFilter] = useState<'ALL' | 'LIVE' | 'UPCOMING' | 'OFFICIAL'>('ALL');
  const [momMatch, setMomMatch] = useState<MatchView | null>(null);
  const seenStatusesRef = useRef<Map<string, string> | null>(null);

  useEffect(() => {
    const list = fixtures.data;
    if (!list) return;
    if (seenStatusesRef.current === null) {
      seenStatusesRef.current = new Map(list.map((m) => [m.id, m.status]));
      return;
    }
    const prev = seenStatusesRef.current;
    for (const m of list) {
      const prevStatus = prev.get(m.id);
      if (prevStatus && prevStatus !== 'OFFICIAL' && m.status === 'OFFICIAL' && m.manOfTheMatch) {
        setMomMatch(m);
        break;
      }
    }
    seenStatusesRef.current = new Map(list.map((m) => [m.id, m.status]));
  }, [fixtures.data]);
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

  async function saveSchedule(m: MatchView, date: string, time: string, court: string, reason: string, move: string) {
    setError(null);
    setBusy(true);
    try {
      const updated = await api<MatchView[]>(`/api/v1/tournaments/${tid}/fixtures/${m.id}/reschedule`, {
        method: 'POST',
        body: { date: date || null, time: time || null, court: court || null, reason: reason || null, move },
        headers: { 'If-Match': String(m.version) },
      });
      setMatches(updated);
    } catch (e) {
      setError(e instanceof ApiError ? e.message : 'Something went wrong. Please try again.');
    } finally {
      setBusy(false);
    }
  }

  function onWalkoverDone(m: MatchView) {
    setMatches((fixtures.data ?? []).map((x) => (x.id === m.id ? m : x)));
    setWalkoverMatch(null);
  }

  if (!fixtures.data) {
    if (fixtures.error) return <QueryErrorNotice error={fixtures.error} fallback="Could not load fixtures." retry={fixtures.refetch} />;
    return <p className="muted">Loading fixtures…</p>;
  }

  const matches = fixtures.data;
  const liveMatches = matches.filter((m) => m.status === 'LIVE' || m.status === 'SUPER_OVER' || m.status === 'SUSPENDED' || m.status === 'INNINGS2_SUSPENDED');
  const awaitingMatches = matches.filter((m) => m.status === 'AWAITING_CONFIRMATION' || m.status === 'RETURNED');
  const upcomingMatches = matches.filter((m) => m.status === 'SCHEDULED' || m.status === 'LINEUPS_SET');
  const officialMatches = matches.filter((m) => m.status === 'OFFICIAL' || m.status === 'WALKOVER' || m.status === 'ABANDONED_BOTH_ABSENT' || m.status === 'UNDER_CORRECTION');
  const filteredMatches = statusFilter === 'LIVE'
    ? [...liveMatches, ...awaitingMatches]
    : statusFilter === 'UPCOMING'
      ? upcomingMatches
      : statusFilter === 'OFFICIAL'
        ? officialMatches
        : matches;
  const groups = groupByStageAndRound(filteredMatches);
  const format = rules.data?.rules.format;
  const anyStarted = matches.some((m) => m.status !== 'SCHEDULED');

  return (
    <div className="screen fixtures-screen">
      {error && <div className="alert error" role="alert">{error}</div>}
      <div className="mc-page-header">
        <div>
          <p className="mc-eyebrow">Match Center · Schedule</p>
          <p className="muted" style={{ margin: 0 }}>
            {format ? `Format: ${format.replace(/_/g, ' ')}` : ''} · {matches.length} fixtures
            {anyStarted && ' · sequence fixed (use Reschedule per match)'}
          </p>
        </div>
        <button className="secondary sm" onClick={() => setConfirmRegen(true)} disabled={busy || anyStarted}
          title={anyStarted ? 'Sequence is fixed once a match has started or lineups are set.' : undefined}>
          Regenerate fixtures
        </button>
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

      {matches.length > 0 && (
        <div className="mc-tab-bar" role="tablist" aria-label="Filter fixtures by status" style={{ marginBottom: '0.85rem', flexWrap: 'wrap' }}>
          {([
            ['ALL', `All (${matches.length})`],
            ['LIVE', `Live / Review (${liveMatches.length + awaitingMatches.length})`],
            ['UPCOMING', `Upcoming (${upcomingMatches.length})`],
            ['OFFICIAL', `Official (${officialMatches.length})`],
          ] as const).map(([key, label]) => (
            <button
              key={key}
              type="button"
              role="tab"
              aria-selected={statusFilter === key}
              className={`mc-tab-btn${statusFilter === key ? ' active' : ''}`}
              onClick={() => setStatusFilter(key)}
            >
              {label}
            </button>
          ))}
        </div>
      )}

      {matches.length === 0 && (
        <div className="card">
          <p className="muted" style={{ margin: 0 }}>No fixtures yet. Use Regenerate fixtures to create them.</p>
        </div>
      )}
      {matches.length > 0 && filteredMatches.length === 0 && (
        <div className="card">
          <p className="muted" style={{ margin: 0 }}>No matches in this filter right now.</p>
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
                  <FixtureRow key={m.id} tid={tid!} match={m} allMatches={matches} teamLogos={teamLogos} onSave={saveSchedule} onWalkover={() => setWalkoverMatch(m)} onShowMom={() => setMomMatch(m)} />
                ))}
              </ul>
            </div>
          ))}
        </section>
      ))}

      {walkoverMatch && (
        <WalkoverDialog tid={tid!} match={walkoverMatch} onDone={onWalkoverDone} onCancel={() => setWalkoverMatch(null)} />
      )}
      {momMatch && momMatch.manOfTheMatch && (
        <ManOfTheMatchModal
          mom={momMatch.manOfTheMatch}
          matchTitle={`${momMatch.homeTeam?.name ?? momMatch.homePlaceholder ?? 'TBD'} v ${momMatch.awayTeam?.name ?? momMatch.awayPlaceholder ?? 'TBD'}`}
          winnerName={momMatch.winnerTeam?.name ?? null}
          posterUrl={tid ? `/api/v1/tournaments/${tid}/exports/cards/matches/${momMatch.id}/mom.png` : null}
          onClose={() => {
            markMomPopupDismissed(momMatch.id);
            setMomMatch(null);
          }}
        />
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

function FixtureRow({ tid, match, allMatches, teamLogos, onSave, onWalkover, onShowMom }: {
  tid: string; match: MatchView; allMatches: MatchView[]; teamLogos: Map<string, string | null>;
  onSave: (m: MatchView, date: string, time: string, court: string, reason: string, move: string) => void;
  onWalkover: () => void;
  onShowMom: () => void;
}) {
  const [editing, setEditing] = useState(false);
  const [date, setDate] = useState(match.date ?? '');
  const [time, setTime] = useState(match.time ?? '');
  const [court, setCourt] = useState(match.court ?? '');
  const [reason, setReason] = useState(match.rescheduleReason ?? '');

  const unplayed = match.status === 'SCHEDULED' || match.status === 'LINEUPS_SET';
  const home = match.homeTeam?.name ?? match.homePlaceholder ?? 'TBD';
  const away = match.bye ? 'Bye' : (match.awayTeam?.name ?? match.awayPlaceholder ?? 'TBD');
  const initials = (name: string) => name.split(/\s+/).filter(Boolean).map((w) => w[0]).join('').slice(0, 3).toUpperCase() || 'TB';
  const statusTone = match.status === 'OFFICIAL' || match.status === 'LIVE' || match.status === 'SUPER_OVER' ? 'ok'
    : match.status === 'WALKOVER' || match.status === 'ABANDONED_BOTH_ABSENT' ? 'bad' : 'warn';

  const normalizedTime = time.trim().slice(0, 5);
  const normalizedCourt = court.trim().toLowerCase();
  const overlapMatch = editing && date && normalizedTime && normalizedCourt
    ? allMatches.find((other) =>
        other.id !== match.id &&
        !other.bye &&
        other.date === date &&
        (other.time ?? '').slice(0, 5) === normalizedTime &&
        (other.court ?? '').trim().toLowerCase() === normalizedCourt)
    : undefined;

  const isLive = match.status === 'LIVE' || match.status === 'SUPER_OVER';
  const isAwaiting = match.status === 'AWAITING_CONFIRMATION' || match.status === 'RETURNED';
  const isOfficial = match.status === 'OFFICIAL';
  const accentColor = isLive
    ? '#22c55e'
    : isAwaiting
      ? '#f59e0b'
      : isOfficial
        ? 'var(--navy, #0f172a)'
        : match.status === 'WALKOVER' || match.status === 'ABANDONED_BOTH_ABSENT'
          ? '#ef4444'
          : 'transparent';

  return (
    <li className="mc-fixture-item" style={{ borderLeft: `4px solid ${accentColor}` }}>
      <div className="mc-fixture-head">
        <div className="mc-matchup">
          {match.matchOrder != null && (
            <span className="mc-mono muted" style={{ fontSize: '0.82rem', fontWeight: 800, minWidth: '2rem' }}>M{match.matchOrder}</span>
          )}
          <TeamBadge shortCode={initials(home)} logoUrl={match.homeTeam ? (teamLogos.get(match.homeTeam.teamId) ?? null) : null} size="sm" />
          <strong>{home}</strong>
          <span className="mc-vs-pill">v</span>
          {!match.bye && <TeamBadge shortCode={initials(away)} logoUrl={match.awayTeam ? (teamLogos.get(match.awayTeam.teamId) ?? null) : null} size="sm" />}
          <strong>{away}</strong>
        </div>
        <div className="row" style={{ gap: '0.4rem' }}>
          {match.rescheduled && <span className="status-pill warn">Rescheduled</span>}
          <span className={`status-pill ${statusTone}`}>
            {isLive && <span className="live-dot" aria-hidden />}
            {MATCH_STATUS_LABEL[match.status] ?? STATUS_LABEL[match.status] ?? match.status}
          </span>
        </div>
      </div>

      <div className="mc-meta-row" style={{ gap: '0.6rem' }}>
        {match.date && <span className="mc-mono muted">{match.date}{match.time ? ` · ${match.time}` : ''}</span>}
        {!match.date && match.time && <span className="mc-mono muted">{match.time}</span>}
        {match.court && <span className="muted">· {match.court}</span>}
        {match.rescheduleReason && <span className="muted">· Rescheduled: {match.rescheduleReason}</span>}
        {match.walkoverReason && <span className="muted">· {match.walkoverReason}</span>}
        {match.winnerTeam && <span className="status-pill ok">Winner: {match.winnerTeam.name}</span>}
        {match.status === 'OFFICIAL' && match.manOfTheMatch && (
          <button
            type="button"
            style={{
              display: 'inline-flex',
              alignItems: 'center',
              gap: '0.35rem',
              cursor: 'pointer',
              padding: '0.18rem 0.55rem',
              borderRadius: '999px',
              fontSize: '0.78rem',
              fontWeight: 700,
              background: 'rgba(251, 191, 36, 0.16)',
              border: '1px solid var(--gold, #fbbf24)',
              color: 'inherit',
            }}
            title={`${match.manOfTheMatch.runs}r, ${match.manOfTheMatch.wickets}w, ${match.manOfTheMatch.dots}d (${match.manOfTheMatch.mvpPoints} pts)`}
            onClick={onShowMom}
          >
            {match.manOfTheMatch.photoUrl && (
              <img src={match.manOfTheMatch.photoUrl} alt="" width={18} height={18} style={{ width: 18, height: 18, borderRadius: '50%', objectFit: 'cover' }} />
            )}
            MoM: <strong>{match.manOfTheMatch.playerName}</strong>
          </button>
        )}
        {match.repeatBowlerTeam && <span className="status-pill warn">{match.repeatBowlerTeam.name} need a repeat bowler</span>}
      </div>

      {editing && (
        <div className="card" style={{ background: 'var(--card, #0c1220)', marginBottom: 0 }}>
          <div className="grid2">
            <div className="field"><label>Date</label><input type="date" value={date} onChange={(e) => setDate(e.target.value)} /></div>
            <div className="field"><label>Time</label><input type="time" value={time} onChange={(e) => setTime(e.target.value)} /></div>
            <div className="field"><label>Court</label><input value={court} onChange={(e) => setCourt(e.target.value)} /></div>
            <div className="field"><label>Reason (optional)</label><input value={reason} onChange={(e) => setReason(e.target.value)} placeholder="e.g. Team arriving late" /></div>
          </div>
          {overlapMatch && (
            <div className="alert warn" role="status" style={{ marginTop: '0.6rem', marginBottom: '0.6rem' }}>
              Schedule overlap: {overlapMatch.matchOrder != null ? `M${overlapMatch.matchOrder} (` : ''}
              {overlapMatch.homeTeam?.name ?? overlapMatch.homePlaceholder ?? 'TBD'} v {overlapMatch.awayTeam?.name ?? overlapMatch.awayPlaceholder ?? 'TBD'}
              {overlapMatch.matchOrder != null ? ')' : ''} is already scheduled on {date} at {normalizedTime} on {overlapMatch.court}.
            </div>
          )}
          <div className="row" style={{ flexWrap: 'wrap', gap: '0.45rem' }}>
            <button onClick={() => { onSave(match, date, time, court, reason, 'NONE'); setEditing(false); }}>Save schedule</button>
            <button className="secondary sm" onClick={() => { onSave(match, date, time, court, reason, 'MOVE_EARLIER'); setEditing(false); }}>↑ Move earlier</button>
            <button className="secondary sm" onClick={() => { onSave(match, date, time, court, reason, 'MOVE_LATER'); setEditing(false); }}>↓ Move later</button>
            <button className="secondary sm" onClick={() => { onSave(match, date, time, court, reason, 'MOVE_END'); setEditing(false); }}>Move to end</button>
            <button className="secondary sm" onClick={() => setEditing(false)}>Cancel</button>
          </div>
        </div>
      )}

      <div className="row" style={{ flexWrap: 'wrap', gap: '0.45rem' }}>
        {!editing && unplayed && !match.bye && <button className="secondary sm" onClick={() => setEditing(true)}>Reschedule</button>}
        {match.status === 'AWAITING_CONFIRMATION' && (
          <Link className="button sm" to={`/t/${tid}/matches/${match.id}/corrections`}>
            Review &amp; confirm result
          </Link>
        )}
        {(match.status === 'OFFICIAL' || match.status === 'UNDER_CORRECTION' || match.status === 'RETURNED') && (
          <Link className="button secondary sm" to={`/t/${tid}/matches/${match.id}/corrections`}>
            Review / Reopen
          </Link>
        )}
        {match.homeTeam && !match.bye && (
          <Link className="button secondary sm" to={`/t/${tid}/fixtures/${match.id}/lineup/${match.homeTeam.teamId}`}>{home} lineup</Link>
        )}
        {match.awayTeam && !match.bye && (
          <Link className="button secondary sm" to={`/t/${tid}/fixtures/${match.id}/lineup/${match.awayTeam.teamId}`}>{away} lineup</Link>
        )}
        {match.homeTeam && match.awayTeam && !match.bye && match.status !== 'SCHEDULED' && (
          <Link className={match.status === 'AWAITING_CONFIRMATION' ? 'button secondary sm' : 'button sm'} to={`/t/${tid}/matches/${match.id}/scoring`}>
            {match.status === 'OFFICIAL' ? 'Scorecard' : 'Score match'}
          </Link>
        )}
        {unplayed && !match.bye && <button className="secondary sm" onClick={onWalkover}>Walkover</button>}
      </div>
    </li>
  );
}
