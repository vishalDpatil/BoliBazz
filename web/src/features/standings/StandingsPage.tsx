import { useState } from 'react';
import { useQuery, useQueryClient } from '@tanstack/react-query';
import { Link, useParams } from 'react-router-dom';
import {
  api,
  ApiError,
  type MatchView,
  type QualificationOutlookView,
  type RulesView,
  type StandingsDetailView,
  type StandingsTiedGroupView,
  type Team,
} from '../../api';
import { QueryErrorNotice } from '../../shared/ui/components';
import { useMe } from '../auth/useMe';
import { PlayoffBracket } from '../fixtures/PlayoffBracket';
import { StandingsAndOutlookPanel } from './StandingsPanel';

/** S31: organizer standings, per-match NRR detail, recorded random draw, and qualification outlook. */
export function StandingsPage() {
  const { tid } = useParams();
  const qc = useQueryClient();
  const me = useMe();
  const isAdmin = Boolean(me.data?.roles?.includes('PLATFORM_ADMIN'));
  const rules = useQuery({
    queryKey: ['rules', tid],
    queryFn: () => api<RulesView>(`/api/v1/tournaments/${tid}/rules`),
  });
  const isKnockout = rules.data?.rules.format === 'KNOCKOUT';
  const fixtures = useQuery({
    queryKey: ['fixtures', tid],
    queryFn: () => api<MatchView[]>(`/api/v1/tournaments/${tid}/fixtures`),
    enabled: isKnockout,
  });
  const standings = useQuery({
    queryKey: ['standings-detail', tid],
    queryFn: () => api<StandingsDetailView>(`/api/v1/tournaments/${tid}/standings/detail`),
    enabled: rules.data != null && !isKnockout,
  });
  const outlook = useQuery({
    queryKey: ['outlook', tid],
    queryFn: () => api<QualificationOutlookView>(`/api/v1/tournaments/${tid}/outlook`),
    enabled: rules.data != null && !isKnockout,
  });
  const teams = useQuery({
    queryKey: ['teams', tid],
    queryFn: () => api<Team[]>(`/api/v1/tournaments/${tid}/teams`),
  });
  const teamLogos = new Map((teams.data ?? []).map((t) => [t.id, t.logoUrl]));

  if (!rules.data) {
    if (rules.error) return <QueryErrorNotice error={rules.error} fallback="Could not load tournament rules." retry={rules.refetch} />;
    return <p className="muted">Loading standings…</p>;
  }

  if (isKnockout) {
    return (
      <div className="screen standings-screen">
        <div className="mc-page-header">
          <div>
            <p className="mc-eyebrow">Tournament Progress · Knockout</p>
            <h1 className="mc-display" style={{ margin: 0 }}>Knockout Bracket</h1>
          </div>
          <Link className="button secondary sm" to={`/t/${tid}/fixtures`}>Manage fixtures →</Link>
        </div>
        {fixtures.data ? (
          <PlayoffBracket matches={fixtures.data} mode="organizer" tid={tid} />
        ) : fixtures.error ? (
          <QueryErrorNotice error={fixtures.error} fallback="Could not load the knockout bracket." retry={fixtures.refetch} />
        ) : (
          <p className="muted">Loading bracket…</p>
        )}
      </div>
    );
  }

  if (!standings.data) {
    if (standings.error) return <QueryErrorNotice error={standings.error} fallback="Could not load standings." retry={standings.refetch} />;
    return <p className="muted">Loading standings…</p>;
  }

  const drawSection = !isAdmin && standings.data.unresolvedTiedGroups.length > 0 && (
    <DrawRecorder
      tid={tid!}
      groups={standings.data.unresolvedTiedGroups}
      onRecorded={() => {
        qc.invalidateQueries({ queryKey: ['standings-detail', tid] });
        qc.invalidateQueries({ queryKey: ['outlook', tid] });
        qc.invalidateQueries({ queryKey: ['fixtures', tid] });
      }}
    />
  );

  return (
    <div className="screen standings-screen">
      <StandingsAndOutlookPanel
        standings={standings.data}
        outlook={outlook.data}
        drawSection={drawSection}
        teamLogos={teamLogos}
      />
    </div>
  );
}

function DrawRecorder({
  tid,
  groups,
  onRecorded,
}: {
  tid: string;
  groups: StandingsTiedGroupView[];
  onRecorded: () => void;
}) {
  const group = groups[0];
  const [order, setOrder] = useState<string[]>(group.teamIds);
  const [reason, setReason] = useState('');
  const [error, setError] = useState<string | null>(null);
  const [saving, setSaving] = useState(false);

  const nameOf = (id: string) => {
    const i = group.teamIds.indexOf(id);
    return i >= 0 ? group.teamNames[i] : id;
  };

  function move(idx: number, dir: -1 | 1) {
    const next = [...order];
    const target = idx + dir;
    if (target < 0 || target >= next.length) return;
    [next[idx], next[target]] = [next[target], next[idx]];
    setOrder(next);
  }

  async function submit() {
    setError(null);
    setSaving(true);
    try {
      await api(`/api/v1/tournaments/${tid}/standings/draw`, {
        method: 'POST',
        body: { tiedGroupKey: group.tiedGroupKey, orderedTeamIds: order, reason },
      });
      onRecorded();
    } catch (e) {
      setError(e instanceof ApiError ? e.message : 'Could not record draw.');
    } finally {
      setSaving(false);
    }
  }

  return (
    <section className="card">
      <h2 style={{ marginTop: 0 }}>Record random draw</h2>
      <p className="muted" style={{ marginTop: 0 }}>
        Order the tied teams below as drawn, enter a reason, and save.
      </p>
      {error && <div className="alert error" role="alert">{error}</div>}
      <ul className="teamlist">
        {order.map((id, idx) => (
          <li key={id} className="spread">
            <span><strong>{idx + 1}. {nameOf(id)}</strong></span>
            <div className="row">
              <button type="button" className="secondary" disabled={idx === 0} onClick={() => move(idx, -1)}>Up</button>
              <button type="button" className="secondary" disabled={idx === order.length - 1} onClick={() => move(idx, 1)}>Down</button>
            </div>
          </li>
        ))}
      </ul>
      <div className="field" style={{ marginTop: '0.8rem' }}>
        <label htmlFor="draw-reason">Reason / draw note</label>
        <input id="draw-reason" value={reason} onChange={(e) => setReason(e.target.value)} placeholder="Coin toss by organizer" />
      </div>
      <button type="button" disabled={saving || !reason.trim()} onClick={submit}>
        {saving ? 'Saving…' : 'Save draw result'}
      </button>
    </section>
  );
}
