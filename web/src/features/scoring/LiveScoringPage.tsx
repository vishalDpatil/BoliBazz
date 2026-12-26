import { useCallback, useEffect, useMemo, useState } from 'react';
import { useQuery, useQueryClient } from '@tanstack/react-query';
import { Link, useParams } from 'react-router-dom';
import { ApiError, api, newKey, type CorrectionRequestView, type DeliveryView, type MatchScoringView, type MatchView, type RulesView } from '../../api';
import { useAction } from '../../shared/useAction';
import { QueryErrorNotice } from '../../shared/ui/components';
import { BallHistoryList, type ProposedDeliveryCorrection } from './BallHistoryList';
import {
  enqueueOfflineBall,
  flushOfflineQueue,
  isNetworkFailure,
  readOfflineQueue,
  writeOfflineQueue,
  type QueuedBall,
} from './offlineBallQueue';
import { CONTROL_LABEL, DISMISSAL_LABEL, MATCH_STATUS_LABEL, chaseSummary, inningsLabel, nextOverNumber, oversDisplay } from './shared';
import { computeExtras, computeOverSummaries, computePartnership } from './cricbuzzStats';
import { SuperOverDialog } from './SuperOverDialog';
import { TossForm } from './TossForm';
import { useTournamentStream } from '../viewer/useTournamentStream';
import './match-center.css';

/**
 * S27: scorer live-scoring screen (also used by the organizer acting as scorer, BR-ACC-03b — same component,
 * only the base path differs). Toss, the 7-control pad, free-hit banner, C-69 repeat-bowler confirmation,
 * suspend/resume, pending-correction banner blocking new balls (BR-COR-02), submit scorecard. LLD §B.6.
 */
export function LiveScoringPage({ scope }: { scope: 'organizer' | 'scorer' }) {
  const { tid, matchId } = useParams();
  const qc = useQueryClient();
  const base = scope === 'organizer'
    ? `/api/v1/tournaments/${tid}/matches/${matchId}/scoring`
    : `/api/v1/scorer/matches/${matchId}/scoring`;

  const scoring = useQuery({ queryKey: ['scoring', base], queryFn: () => api<MatchScoringView>(base) });
  const deliveries = useQuery({ queryKey: ['deliveries', base], queryFn: () => api<DeliveryView[]>(`${base}/deliveries`) });
  const roster = useQuery({
    queryKey: ['roster', base],
    queryFn: () => api<{ squadMemberId: string; name: string; teamId: string }[]>(`${base}/roster`),
  });
  const fixturesList = useQuery({
    queryKey: [scope === 'organizer' ? 'fixtures' : 'scorer-fixtures', scope === 'organizer' ? tid : 'scorer'],
    queryFn: () => api<MatchView[]>(scope === 'organizer' ? `/api/v1/tournaments/${tid}/fixtures` : '/api/v1/scorer/fixtures'),
  });
  const rulesQuery = useQuery({
    queryKey: scope === 'organizer' ? ['rules', tid] : ['scorer-rules'],
    queryFn: () => api<RulesView>(scope === 'organizer' ? `/api/v1/tournaments/${tid}/rules` : '/api/v1/scorer/rules'),
  });
  const currentFixture = fixturesList.data?.find((f) => f.id === matchId);
  const tossTeams = [currentFixture?.homeTeam, currentFixture?.awayTeam]
    .filter((t): t is NonNullable<typeof t> => Boolean(t?.teamId && t?.name))
    .map((t) => ({ teamId: t.teamId, name: t.name }));
  const rosterList = roster.data ?? [];
  const rosterNames = new Map(rosterList.map((r) => [r.squadMemberId, r.name]));
  const playerName = (id: string | null | undefined) => (id ? (rosterNames.get(id) ?? id) : '—');
  const battingTeamId = scoring.data?.battingTeamId ?? null;
  const { battingRoster, bowlingRoster } = useMemo(() => {
    const players = roster.data ?? [];
    if (!battingTeamId) return { battingRoster: players, bowlingRoster: players };
    return {
      battingRoster: players.filter((player) => player.teamId === battingTeamId),
      bowlingRoster: players.filter((player) => player.teamId !== battingTeamId),
    };
  }, [battingTeamId, roster.data]);
  // Scorer route sits outside any layout, so it opens its own live stream; organizer gets it from TournamentLayout.
  const scorerMe = useQuery({
    queryKey: ['scorer-me'],
    queryFn: () => api<{ viewerCode?: string | null; tournamentId?: string }>('/api/v1/scorer/me'),
    enabled: scope === 'scorer',
  });
  useTournamentStream(scorerMe.data?.viewerCode ?? undefined, scorerMe.data?.tournamentId);

  const { busy, error, errorCode, setError, run } = useAction();
  const [pendingControl, setPendingControl] = useState<string | null>(null);
  const [runs, setRuns] = useState('0');
  const [newOvers, setNewOvers] = useState('');
  const [dismissalType, setDismissalType] = useState('RUN_OUT');
  const [dismissedWho, setDismissedWho] = useState<'striker' | 'nonStriker' | ''>('striker');
  const [extraWicket, setExtraWicket] = useState<'NONE' | 'RUN_OUT' | 'STUMPED'>('NONE');
  const [showCustomRuns, setShowCustomRuns] = useState(false);
  const [ballStriker, setBallStriker] = useState('');
  const [ballNonStriker, setBallNonStriker] = useState('');
  const [ballBowler, setBallBowler] = useState('');
  const [specialBowlerPermission, setSpecialBowlerPermission] = useState(false);
  const [editingCrease, setEditingCrease] = useState(false);
  const [showSuperOver, setShowSuperOver] = useState(false);
  const [superOverWinner, setSuperOverWinner] = useState('');
  const [superOverTied, setSuperOverTied] = useState(false);
  const [isOnline, setIsOnline] = useState(() => (typeof navigator === 'undefined' ? true : navigator.onLine));
  const [queuedBalls, setQueuedBalls] = useState<QueuedBall[]>(() => readOfflineQueue(base));
  const [syncBusy, setSyncBusy] = useState(false);
  const [syncNotice, setSyncNotice] = useState<string | null>(null);

  const setView = useCallback((v: MatchScoringView) => qc.setQueryData(['scoring', base], v), [qc, base]);
  const refreshDeliveries = useCallback(() => qc.invalidateQueries({ queryKey: ['deliveries', base] }), [qc, base]);

  const currentMatch = scoring.data;
  const { currentInnings, striker, nonStriker, bowler } = currentMatch ?? {};
  const hasCurrentMatch = currentMatch != null;
  const activeInningsDeliveries = useMemo(
    () => (deliveries.data ?? []).filter((delivery) => delivery.innings === currentInnings && !delivery.voided),
    [currentInnings, deliveries.data],
  );
  const lastActiveDelivery = activeInningsDeliveries.length > 0
    ? activeInningsDeliveries[activeInningsDeliveries.length - 1]
    : null;
  const overJustCompleted = Boolean(lastActiveDelivery && lastActiveDelivery.isLegal && lastActiveDelivery.ballInOver >= 6);
  const lastOverBowlerId = overJustCompleted ? (currentMatch?.bowler ?? null) : null;
  const outBatterIds = useMemo(
    () => new Set(activeInningsDeliveries
      .filter((delivery) => delivery.dismissedSquadMemberId && delivery.control !== 'RETIRED_HURT')
      .map((delivery) => delivery.dismissedSquadMemberId)),
    [activeInningsDeliveries],
  );
  const currentOverNumber = nextOverNumber(activeInningsDeliveries);
  const currentOverDeliveries = activeInningsDeliveries.filter((d) => d.overNumber === currentOverNumber);
  const currentOverLegalCount = currentOverDeliveries.filter((d) => d.isLegal).length;

  // Per-bowler over counts in the current innings (for rule-based bowler filtering, C-76).
  const oversByBowler = new Map<string, Set<number>>();
  for (const d of activeInningsDeliveries) {
    if (!d.bowlerSquadMemberId) continue;
    let set = oversByBowler.get(d.bowlerSquadMemberId);
    if (!set) {
      set = new Set<number>();
      oversByBowler.set(d.bowlerSquadMemberId, set);
    }
    set.add(d.overNumber);
  }
  const patternType = rulesQuery.data?.rules.bowlingPatternType ?? 'FRESH_EVERY_OVER';
  const customPattern = rulesQuery.data?.rules.bowlingPattern ?? null;
  const bowlerOversCount = (id: string) => {
    const s = oversByBowler.get(id);
    if (!s) return 0;
    return [...s].filter((ov) => overJustCompleted || ov < currentOverNumber).length;
  };
  const canBowlUnderRule = (id: string) => {
    const nextCount = bowlerOversCount(id) + 1;
    if (patternType !== 'CUSTOM' || !customPattern || customPattern.length === 0) {
      return nextCount <= 1;
    }
    const maxCap = Math.max(...customPattern);
    if (nextCount > maxCap) return false;
    if (nextCount >= 2) {
      for (let k = 2; k <= nextCount; k++) {
        const allowedSlots = customPattern.filter((cap) => cap >= k).length;
        const usedByOthers = [...oversByBowler.entries()]
          .filter(([otherId]) => otherId !== id && bowlerOversCount(otherId) >= k)
          .length;
        if (usedByOthers + 1 > allowedSlots) return false;
      }
    }
    return true;
  };
  const isNormalInnings = currentMatch?.currentInnings === '1' || currentMatch?.currentInnings === '2';
  const hasUsedUpBowlers = isNormalInnings && bowlingRoster.some((p) => !canBowlUnderRule(p.squadMemberId));
  const visibleBowlers = bowlingRoster.filter((p) => {
    if (!isNormalInnings || specialBowlerPermission) return true;
    if (!overJustCompleted && p.squadMemberId === currentMatch?.bowler) return true;
    return canBowlUnderRule(p.squadMemberId);
  });

  useEffect(() => {
    setBallStriker('');
    setBallNonStriker('');
    setBallBowler('');
    setSpecialBowlerPermission(false);
    setEditingCrease(false);
    setPendingControl(null);
    setExtraWicket('NONE');
    setShowCustomRuns(false);
  }, [currentInnings]);

  useEffect(() => {
    setSpecialBowlerPermission(false);
  }, [currentOverNumber]);

  useEffect(() => {
    if (!hasCurrentMatch) return;
    if (lastActiveDelivery?.dismissedSquadMemberId) {
      // Right after wicket or retired hurt: trust the server's null slot strictly so the old batter cannot stay selected.
      setBallStriker(striker ?? '');
      setBallNonStriker(nonStriker ?? '');
    } else {
      const keepBatter = (id: string) => !outBatterIds.has(id) && battingRoster.some((player) => player.squadMemberId === id);
      setBallStriker((prev) => striker ?? (keepBatter(prev) ? prev : ''));
      setBallNonStriker((prev) => nonStriker ?? (keepBatter(prev) ? prev : ''));
    }
    setBallBowler((prev) => {
      if (overJustCompleted) {
        return prev && prev !== bowler && bowlingRoster.some((player) => player.squadMemberId === prev) ? prev : '';
      }
      return bowler ?? (bowlingRoster.some((player) => player.squadMemberId === prev) ? prev : '');
    });
  }, [battingRoster, bowler, bowlingRoster, currentInnings, hasCurrentMatch, lastActiveDelivery, nonStriker, outBatterIds, overJustCompleted, striker]);

  const syncQueuedBalls = useCallback(async () => {
    if (syncBusy || readOfflineQueue(base).length === 0) return;
    setSyncBusy(true);
    setSyncNotice(null);
    const result = await flushOfflineQueue(base, scoring.data?.version, (item, version) =>
      api<MatchScoringView>(`${base}/balls`, {
        method: 'POST',
        body: item.body,
        headers: {
          ...(version != null ? { 'If-Match': String(version) } : {}),
          'Idempotency-Key': item.idempotencyKey,
        },
      }));
    setQueuedBalls(result.remaining);
    if (result.latestView) {
      setView(result.latestView);
      refreshDeliveries();
    }
    if (result.error) {
      setSyncNotice(result.error);
    } else if (result.flushedCount > 0) {
      setSyncNotice(`Synced ${result.flushedCount} offline ball${result.flushedCount === 1 ? '' : 's'}.`);
    }
    setSyncBusy(false);
  }, [base, refreshDeliveries, scoring.data?.version, setView, syncBusy]);

  useEffect(() => {
    setQueuedBalls(readOfflineQueue(base));
  }, [base]);

  useEffect(() => {
    const onOnline = () => {
      setIsOnline(true);
      void syncQueuedBalls();
    };
    const onOffline = () => setIsOnline(false);
    window.addEventListener('online', onOnline);
    window.addEventListener('offline', onOffline);
    return () => {
      window.removeEventListener('online', onOnline);
      window.removeEventListener('offline', onOffline);
    };
  }, [syncQueuedBalls]);

  function post<T>(path: string, body?: unknown, extraHeaders?: Record<string, string>) {
    const version = scoring.data?.version;
    const headers = version != null ? { 'If-Match': String(version), ...extraHeaders } : extraHeaders;
    return run(() => api<T>(`${base}${path}`, { method: 'POST', body, headers }));
  }

  async function submitToss(wonByTeamId: string, decision: string) {
    const v = await post<MatchScoringView>('/toss', { wonByTeamId, decision });
    if (v) setView(v);
  }

  async function reduceOvers() {
    const v = await post<MatchScoringView>('/overs', { overs: Number(newOvers) });
    if (v) setView(v);
  }

  async function confirmRepeatBowler(confirmed: boolean) {
    const currentDeliveries = (deliveries.data ?? []).filter((d) => d.innings === match?.currentInnings);
    const overNumber = nextOverNumber(currentDeliveries);
    const v = await post<MatchScoringView>('/repeat-bowler-confirmation', { overNumber, confirmed });
    if (v) setView(v);
  }

  async function endInnings() {
    const v = await post<MatchScoringView>('/end-innings', {});
    if (v) { setView(v); setPendingControl(null); refreshDeliveries(); }
  }

  async function closeInnings1() {
    const v = await post<MatchScoringView>('/close-innings-1', {});
    if (v) { setView(v); setPendingControl(null); refreshDeliveries(); }
  }

  async function suspend() {
    const v = await post<MatchScoringView>('/suspend', { reason: null });
    if (v) setView(v);
  }

  async function resume() {
    const v = await post<MatchScoringView>('/resume', {});
    if (v) setView(v);
  }

  async function takeoverScoring() {
    const v = await post<MatchScoringView>('/takeover', {});
    if (v) {
      setView(v);
      refreshDeliveries();
    }
  }

  async function submitScorecard() {
    const v = await post<MatchScoringView>('/submit', {});
    if (v) setView(v);
  }

  function isOneTapControl(control: string) {
    return control === 'ONE' || control === 'TWO' || control === 'FOUR' || control === 'DOT' || control === 'BOX_OUT';
  }

  const effectiveStriker = ballStriker || currentMatch?.striker || '';
  const effectiveNonStriker = ballNonStriker || currentMatch?.nonStriker || '';
  const effectiveBowler = ballBowler || (!overJustCompleted ? (currentMatch?.bowler || '') : '');
  const availableIncomingBatters = battingRoster.filter(
    (p) => !outBatterIds.has(p.squadMemberId) && p.squadMemberId !== effectiveStriker && p.squadMemberId !== effectiveNonStriker,
  );
  const maxOvers = currentMatch?.currentInnings?.startsWith('SO') ? 1 : (currentMatch?.oversLimit ?? 0);
  const oversComplete = Boolean(currentMatch?.score && maxOvers > 0 && currentMatch.score.legalBalls >= maxOvers * 6);
  const needsOpeningPair = !lastActiveDelivery && (!effectiveStriker || !effectiveNonStriker || effectiveStriker === effectiveNonStriker || !effectiveBowler);
  const needsIncomingBatter = Boolean(lastActiveDelivery) && availableIncomingBatters.length > 0 && (!effectiveStriker || !effectiveNonStriker);
  const needsNewBowler = overJustCompleted && !oversComplete && currentOverNumber <= maxOvers && (!ballBowler || ballBowler === lastOverBowlerId);
  const chase = chaseSummary(currentMatch?.target, currentMatch?.score, currentMatch?.oversLimit, currentMatch?.currentInnings);
  const isSecondInnings = currentMatch?.currentInnings === '2' || Boolean(currentMatch?.currentInnings?.endsWith('B'));
  const allOut = Boolean(lastActiveDelivery) && availableIncomingBatters.length === 0 && (!effectiveStriker || !effectiveNonStriker);
  const inningsFinished = Boolean(chase?.reached) || (isSecondInnings && (oversComplete || allOut));
  const scoringLocked = needsOpeningPair || needsIncomingBatter || needsNewBowler || inningsFinished;

  function hasCreaseReady() {
    return !scoringLocked;
  }

  function openBallForm(control: string) {
    if (scoringLocked) return;
    if (isOneTapControl(control)) {
      void submitBall(control, 0, control === 'BOX_OUT' ? 'BOX_OUT' : undefined, control === 'BOX_OUT' ? 'striker' : undefined);
      return;
    }
    setPendingControl(control);
    setRuns(control === 'RUNS' ? '1' : '0');
    setExtraWicket('NONE');
    setShowCustomRuns(false);
    setDismissalType(control === 'BOX_OUT' ? 'BOX_OUT' : control === 'RETIRED_HURT' ? 'RETIRED_HURT' : 'RUN_OUT');
    // Force explicit choice on RUN_OUT (so scorer picks striker vs non-striker consciously).
    setDismissedWho(control === 'WICKET' ? '' : 'striker');
  }

  function swapStrike() {
    setBallStriker(ballNonStriker);
    setBallNonStriker(ballStriker);
  }

  const isWicket = pendingControl === 'WICKET' || pendingControl === 'BOX_OUT';
  const isRetiredHurt = pendingControl === 'RETIRED_HURT';
  const isQuickRunControl = pendingControl === 'RUNS' || pendingControl === 'WIDE' || pendingControl === 'NO_BALL';

  async function submitBall(control: string, runValue: number, dismissal?: string, who?: 'striker' | 'nonStriker') {
    if (!match) return;
    const strikerId = effectiveStriker;
    const nonStrikerId = effectiveNonStriker;
    const bowlerId = effectiveBowler;
    const ballNumber = (deliveries.data ?? []).filter((d) => d.innings === match.currentInnings).length + queuedBalls.length + 1;
    const needsDismissed = control === 'WICKET' || control === 'BOX_OUT' || control === 'RETIRED_HURT' || Boolean(dismissal);
    const chosenWho = who ?? (dismissedWho || 'striker');
    const dismissedSquadMemberId = needsDismissed
      ? (chosenWho === 'striker' ? strikerId : nonStrikerId)
      : undefined;
    const body: Record<string, unknown> = {
      ballNumber, control, runs: runValue,
      strikerSquadMemberId: strikerId || null, nonStrikerSquadMemberId: nonStrikerId || null,
      bowlerSquadMemberId: bowlerId || null,
      ...(specialBowlerPermission ? { specialBowlerPermission: true } : {}),
    };
    if (needsDismissed) {
      body.dismissal = control === 'RETIRED_HURT' ? 'RETIRED_HURT' : (dismissal ?? dismissalType);
      body.dismissedSquadMemberId = dismissedSquadMemberId;
    }
    const idempotencyKey = newKey();
    if (!isOnline) {
      const next = enqueueOfflineBall(base, { idempotencyKey, body, queuedAt: new Date().toISOString() });
      setQueuedBalls(next);
      setPendingControl(null);
      setSyncNotice(`Offline: queued ball #${ballNumber} (${next.length} pending).`);
      return;
    }
    setError(null);
    try {
      const v = await api<MatchScoringView>(`${base}/balls`, {
        method: 'POST',
        body,
        headers: {
          ...(scoring.data?.version != null ? { 'If-Match': String(scoring.data.version) } : {}),
          'Idempotency-Key': idempotencyKey,
        },
      });
      setView(v);
      setPendingControl(null);
      setEditingCrease(false);
      setSyncNotice(null);
      refreshDeliveries();
    } catch (err) {
      if (isNetworkFailure(err)) {
        const next = enqueueOfflineBall(base, { idempotencyKey, body, queuedAt: new Date().toISOString() });
        setQueuedBalls(next);
        setPendingControl(null);
        setIsOnline(false);
        setSyncNotice(`Connection dropped: queued ball #${ballNumber} (${next.length} pending).`);
      } else {
        setError(err instanceof ApiError ? err.message : 'Something went wrong. Please try again.');
      }
    }
  }

  async function confirmBall() {
    if (!pendingControl) return;
    if (isWicket && dismissalType === 'RUN_OUT' && !dismissedWho) {
      setError('Select whether the striker or non-striker was run out.');
      return;
    }
    const extraDismissal = (pendingControl === 'WIDE' || pendingControl === 'NO_BALL') && extraWicket !== 'NONE'
      ? extraWicket : undefined;
    await submitBall(pendingControl, isRetiredHurt ? 0 : (Number(runs) || 0), extraDismissal);
  }

  /** BR-SO-03: records a Super Over round's outcome - tied again opens the next round, else routes to confirm. */
  async function recordSuperOverOutcome() {
    const roundNumber = Number((match?.currentInnings ?? 'SO1').match(/\d+/)?.[0] ?? '1');
    const v = await post<MatchScoringView>('/super-over/outcome', {
      roundNumber, tiedAgain: superOverTied, winnerTeamId: superOverTied ? null : superOverWinner || null,
    });
    if (v) { setView(v); setSuperOverWinner(''); setSuperOverTied(false); refreshDeliveries(); }
  }

  async function proposeCorrection(delivery: DeliveryView, change: ProposedDeliveryCorrection, reason: string) {
    const proposedChange: Record<string, unknown> = {
      control: change.control,
      runs: change.runs,
      dismissal: change.dismissal,
    };
    const r = await post<CorrectionRequestView>('/corrections', {
      deliveryId: delivery.id,
      proposedChange,
      reason,
    }, { 'Idempotency-Key': newKey() });
    if (r) {
      qc.invalidateQueries({ queryKey: ['scoring', base] });
      return true;
    }
    return false;
  }

  if (!scoring.data) {
    if (scoring.error) return <QueryErrorNotice error={scoring.error} fallback="Could not load the match." retry={scoring.refetch} />;
    return <p className="muted">Loading match…</p>;
  }
  const match = scoring.data;
  const blocked = Boolean(match.pendingCorrection);
  const isLive = match.status === 'LIVE' || match.status === 'SUPER_OVER';
  const statusTone = isLive || match.status === 'OFFICIAL' ? 'ok' : 'warn';
  const crr = match.score && match.score.legalBalls > 0
    ? ((match.score.runs * 6) / match.score.legalBalls).toFixed(2)
    : null;

  function bowlerMiniStat(id: string | null | undefined): string | null {
    if (!id) return null;
    let legal = 0;
    let r = 0;
    let w = 0;
    for (const d of activeInningsDeliveries) {
      if (d.bowlerSquadMemberId !== id) continue;
      if (d.isLegal) legal += 1;
      r += d.runsBatter + d.runsExtra;
      if (d.dismissalType && d.control !== 'RETIRED_HURT' && d.dismissalType !== 'RUN_OUT') w += 1;
    }
    return `${oversDisplay(legal)}-${r}-${w}`;
  }

  const prevOverNumber = currentOverNumber - 1;
  const prevOverDeliveries = activeInningsDeliveries.filter((d) => d.overNumber === prevOverNumber);
  const prevOverRuns = prevOverDeliveries.reduce((acc, d) => acc + d.runsBatter + d.runsExtra, 0);
  const prevOverWickets = prevOverDeliveries.filter((d) => d.dismissalType && d.control !== 'RETIRED_HURT').length;

  function keyTone(c: string): string {
    if (c === 'FOUR') return 'run boundary';
    if (c === 'ONE' || c === 'TWO' || c === 'RUNS') return 'run';
    if (c === 'NO_BALL' || c === 'WIDE' || c === 'RETIRED_HURT') return 'extra';
    if (c === 'WICKET' || c === 'BOX_OUT') return 'wicket';
    return '';
  }

  return (
    <div>
      {error && (
        <div className="alert error" role="alert">
          <div>{error}</div>
          {errorCode === 'SCORED_ON_ANOTHER_DEVICE' && scope === 'scorer' && (
            <div className="row" style={{ marginTop: '0.5rem' }}>
              <button type="button" onClick={takeoverScoring} disabled={busy}>
                Take over scoring
              </button>
            </div>
          )}
        </div>
      )}
      {(!isOnline || queuedBalls.length > 0 || syncNotice) && (
        <div className={`alert ${!isOnline || queuedBalls.length > 0 ? 'warn' : 'ok'}`} role="status">
          <div>
            {!isOnline && <strong>Offline mode — </strong>}
            {queuedBalls.length > 0
              ? `${queuedBalls.length} ball${queuedBalls.length === 1 ? '' : 's'} queued offline.`
              : syncNotice}
            {queuedBalls.length > 0 && syncNotice && ` ${syncNotice}`}
          </div>
          {queuedBalls.length > 0 && (
            <div className="row" style={{ marginTop: '0.5rem' }}>
              <button type="button" className="sm" onClick={() => void syncQueuedBalls()} disabled={syncBusy || !isOnline}>
                {syncBusy ? 'Syncing…' : 'Sync now'}
              </button>
              <button
                type="button"
                className="secondary sm"
                onClick={() => {
                  writeOfflineQueue(base, []);
                  setQueuedBalls([]);
                  setSyncNotice(null);
                }}
                disabled={syncBusy}
              >
                Discard queue
              </button>
            </div>
          )}
        </div>
      )}

      <section className="mc-scorebug" aria-label="Live scorebug">
        <div className="mc-scorebug-top">
          <div className="row">
            <span className={`status-pill ${statusTone}`}>
              {isLive && <span className="live-dot" aria-hidden />}
              {MATCH_STATUS_LABEL[match.status] ?? match.status}
            </span>
            {inningsLabel(match.currentInnings) && (
              <span className="mc-meta-chip">{inningsLabel(match.currentInnings)}</span>
            )}
          </div>
          <div className="mc-score-rates">
            {crr && <span className="mc-rate-chip">CRR <strong>{crr}</strong></span>}
            {chase?.rrr && <span className="mc-rate-chip target">RRR <strong>{chase.rrr}</strong></span>}
            {match.target != null && (
              <span className="mc-rate-chip target">Target <strong>{match.target}</strong></span>
            )}
          </div>
        </div>

        <div className="mc-scorebug-main">
          <div>
            <h2 className="mc-score-hero" style={{ margin: 0 }}>
              {match.score ? `${match.score.runs}/${match.score.wickets}` : '0/0'}
              {match.score && (
                <span className="mc-score-overs">({oversDisplay(match.score.legalBalls)} / {match.oversLimit} ov)</span>
              )}
            </h2>
            {chase && (
              <p
                style={{
                  margin: '0.35rem 0 0',
                  fontSize: '0.95rem',
                  fontWeight: 700,
                  color: chase.reached ? '#86efac' : '#fde68a',
                }}
              >
                {chase.text}
              </p>
            )}
          </div>
        </div>

        {match.status === 'RETURNED' && (
          <div className="alert warn" style={{ marginTop: '0.7rem', marginBottom: 0 }}>
            <strong>Scorecard returned for correction.</strong> Review or propose ball corrections below, then re-submit.
            <div className="row" style={{ marginTop: '0.5rem' }}>
              <button type="button" onClick={submitScorecard} disabled={busy}>Re-submit scorecard</button>
            </div>
          </div>
        )}
        {inningsFinished && match.status === 'LIVE' && (
          <div className="alert ok" style={{ marginTop: '0.7rem', marginBottom: 0 }}>
            <strong>{chase?.reached ? 'Target reached!' : 'Innings complete!'}</strong> Submit the scorecard below to finish the match.
            <div className="row" style={{ marginTop: '0.5rem' }}>
              <button type="button" onClick={submitScorecard} disabled={busy}>Submit scorecard</button>
            </div>
          </div>
        )}
        {match.status === 'AWAITING_CONFIRMATION' && (
          <div className="alert warn" style={{ marginTop: '0.7rem', marginBottom: 0 }}>
            <strong>Awaiting organizer confirmation.</strong>{' '}
            {scope === 'organizer'
              ? 'Approve the scorecard to make the result Official and update standings.'
              : 'The organizer needs to confirm this scorecard before standings update.'}
            {scope === 'organizer' && (
              <div className="row" style={{ marginTop: '0.5rem', gap: '0.5rem' }}>
                <button
                  type="button"
                  disabled={busy}
                  onClick={async () => {
                    const v = await post<MatchScoringView>('/confirm');
                    if (v) { setView(v); qc.invalidateQueries({ queryKey: ['fixtures', tid] }); }
                  }}
                >
                  Confirm Official result
                </button>
                <Link className="button secondary sm" to={`/t/${tid}/matches/${matchId}/corrections`}>Open review / return</Link>
              </div>
            )}
          </div>
        )}
        {(match.status === 'AWAITING_CONFIRMATION' || match.status === 'OFFICIAL') && (() => {
          const allFixtures = fixturesList.data ?? [];
          const nextUnplayed = allFixtures.find(
            (f) => f.id !== matchId && !f.bye && f.homeTeam && f.awayTeam && (f.status === 'SCHEDULED' || f.status === 'LINEUPS_SET'),
          );
          const listPath = scope === 'scorer' ? '/scorer' : `/t/${tid}/fixtures`;
          const nextPath = nextUnplayed
            ? (nextUnplayed.status === 'LINEUPS_SET'
                ? (scope === 'scorer' ? `/scorer/matches/${nextUnplayed.id}/scoring` : `/t/${tid}/matches/${nextUnplayed.id}/scoring`)
                : (scope === 'scorer' ? `/scorer/fixtures/${nextUnplayed.id}/lineup/${nextUnplayed.homeTeam!.teamId}` : `/t/${tid}/fixtures/${nextUnplayed.id}/lineup/${nextUnplayed.homeTeam!.teamId}`))
            : null;
          return (
            <div className="alert ok" style={{ marginTop: '0.7rem', marginBottom: 0 }}>
              <strong>{match.status === 'OFFICIAL' ? 'Match Official!' : 'Scorecard submitted!'}</strong>{' '}
              {nextUnplayed
                ? `Next up: ${nextUnplayed.matchOrder != null ? `M${nextUnplayed.matchOrder} · ` : ''}${nextUnplayed.homeTeam?.name ?? 'TBD'} v ${nextUnplayed.awayTeam?.name ?? 'TBD'}`
                : 'No more unplayed matches remaining.'}
              <div className="row" style={{ marginTop: '0.5rem', flexWrap: 'wrap', gap: '0.5rem' }}>
                {nextUnplayed && nextPath && (
                  <Link className="button sm" to={nextPath}>
                    Go to next match →
                  </Link>
                )}
                <Link className="button secondary sm" to={listPath}>Back to all matches</Link>
              </div>
            </div>
          );
        })()}

        {(match.striker || match.nonStriker || match.bowler || effectiveStriker || effectiveNonStriker || effectiveBowler) && (
          <div className="mc-crease-strip">
            <div className="mc-crease-item">
              <span className="mc-crease-label">Striker *</span>
              <span className="mc-crease-val">{playerName(effectiveStriker || match.striker)}</span>
            </div>
            <div className="mc-crease-item">
              <span className="mc-crease-label">Non-striker</span>
              <span className="mc-crease-val">{playerName(effectiveNonStriker || match.nonStriker)}</span>
            </div>
            <div className="mc-crease-item">
              <span className="mc-crease-label">Bowler</span>
              <span className="mc-crease-val">{playerName(effectiveBowler || match.bowler)}</span>
              {bowlerMiniStat(effectiveBowler || match.bowler) && (
                <span className="mc-crease-stat">{bowlerMiniStat(effectiveBowler || match.bowler)}</span>
              )}
            </div>
          </div>
        )}
        {match.currentInnings && activeInningsDeliveries.length > 0 && (() => {
          const ps = computePartnership(deliveries.data ?? [], match.currentInnings, playerName);
          const ex = computeExtras(deliveries.data ?? [], match.currentInnings);
          const ovs = computeOverSummaries(deliveries.data ?? [], match.currentInnings);
          return (
            <>
              <div className="row" style={{ gap: '0.5rem', flexWrap: 'wrap', marginTop: '0.55rem', fontSize: '0.8rem' }}>
                <span className="mc-meta-chip mc-mono">P’ship: <strong>{ps.runs} ({ps.balls})</strong></span>
                <span className="mc-meta-chip mc-mono">Extras: <strong>{ex.label}</strong></span>
                {ps.lastWicket && (
                  <span className="mc-meta-chip">
                    Last wkt: <strong>{ps.lastWicket.batterName}</strong> ({ps.lastWicket.wicketNumber}-{ps.lastWicket.score}, {ps.lastWicket.overText})
                  </span>
                )}
              </div>
              {ovs.length > 0 && (
                <div className="row" style={{ gap: '0.35rem', flexWrap: 'wrap', marginTop: '0.45rem' }}>
                  {ovs.map((ov) => (
                    <span key={ov.overNumber} className="mc-meta-chip mc-mono" style={{ fontSize: '0.75rem' }}>
                      Ov {ov.overNumber}: <strong>{ov.runs}</strong>r{ov.wickets > 0 ? ` (${ov.wickets}w)` : ''}
                    </span>
                  ))}
                </div>
              )}
            </>
          );
        })()}
      </section>

      {blocked && (
        <div className="alert warn" role="alert">
          Correction under review — new balls are blocked until the organizer decides.
          {scope === 'organizer' && <div className="row" style={{ marginTop: '0.5rem' }}><Link className="button secondary sm" to={`/t/${tid}/matches/${matchId}/corrections`}>Review correction</Link></div>}
        </div>
      )}

      {match.status === 'LINEUPS_SET' && (
        <>
          <div className="card">
            <p className="mc-eyebrow">Pre-match setup</p>
            <h3 style={{ marginTop: 0 }}>Overs per side: {match.oversLimit}</h3>
            <p className="muted" style={{ fontSize: '0.82rem' }}>You can reduce the overs for both sides before the toss.</p>
            <div className="row">
              <input type="number" min={1} max={match.oversLimit} aria-label="Reduced overs per side" value={newOvers}
                onChange={(e) => setNewOvers(e.target.value)} style={{ width: '5rem' }} />
              <button className="secondary" onClick={reduceOvers} disabled={busy || !newOvers}>Reduce overs</button>
            </div>
          </div>
          <TossForm onSubmit={submitToss} battingTeamId={match.battingTeamId} teams={tossTeams} busy={busy} />
        </>
      )}

      {match.freeHitPending && <p className="alert warn">Free hit — the next legal ball cannot be out except run out.</p>}

      {match.repeatBowlerConfirmationNeeded && (
        <div className="alert warn" role="alert">
          This over needs the batting side's confirmation of a repeat bowler before the first ball can be recorded.
          <div className="row" style={{ marginTop: '0.5rem' }}>
            <button onClick={() => confirmRepeatBowler(true)} disabled={busy}>Confirmed</button>
            <button className="secondary" onClick={() => confirmRepeatBowler(false)} disabled={busy}>
              Declined — record walkover
            </button>
          </div>
        </div>
      )}

      {match.status === 'SUPER_OVER' && !match.currentInnings && !showSuperOver && (
        <div className="alert warn" role="alert">
          Match tied — a Super Over is needed.
          <div className="row" style={{ marginTop: '0.5rem' }}><button onClick={() => setShowSuperOver(true)} disabled={busy}>Nominate players</button></div>
        </div>
      )}
      {match.status === 'SUPER_OVER' && !match.currentInnings && showSuperOver && (
        <div className="mc-modal-backdrop" role="presentation" onClick={() => setShowSuperOver(false)}>
          <div className="mc-modal-card warn" onClick={(e) => e.stopPropagation()}>
            <SuperOverDialog
              base={base}
              version={match.version}
              roster={rosterList}
              teamA={currentFixture?.homeTeam ?? undefined}
              teamB={currentFixture?.awayTeam ?? undefined}
              onCancel={() => setShowSuperOver(false)}
              onDone={(v) => { setView(v); setShowSuperOver(false); refreshDeliveries(); }}
            />
          </div>
        </div>
      )}

      {match.status === 'INNINGS2_SUSPENDED' && (
        <div className="alert warn" role="alert">
          Innings 2 is suspended while innings 1 is completed. Finish any remaining innings-1 balls below, then close innings 1 to resume innings 2.
          <div className="row" style={{ marginTop: '0.5rem' }}>
            <button onClick={closeInnings1} disabled={busy || blocked}>Close innings 1 &amp; resume innings 2</button>
          </div>
        </div>
      )}

      {(match.status === 'LIVE' || match.status === 'INNINGS2_SUSPENDED' || (match.status === 'SUPER_OVER' && match.currentInnings)) && (
        <div className="mc-keypad-card">
          <div className="row spread" style={{ marginBottom: '0.35rem' }}>
            <p className="mc-eyebrow" style={{ margin: 0 }}>
              {oversComplete ? `Innings complete (${maxOvers} / ${maxOvers} ov)` : `Over ${currentOverNumber} · Ball-by-ball keypad`}
            </p>
            <div className="row" style={{ gap: '0.5rem' }}>
              {hasCreaseReady() && (
                <button
                  type="button"
                  className="secondary sm"
                  onClick={() => setEditingCrease((v) => !v)}
                >
                  {editingCrease ? 'Hide crease edit' : 'Change bowler/batters'}
                </button>
              )}
            </div>
          </div>

          <div className="mc-over-strip" aria-label="Current over progress">
            {currentOverDeliveries.map((d) => {
              const cls = d.dismissalType && d.control !== 'RETIRED_HURT'
                ? 'mc-over-slot wicket'
                : d.control === 'WIDE' || d.control === 'NO_BALL' || d.control === 'RETIRED_HURT'
                  ? 'mc-over-slot extra'
                  : 'mc-over-slot filled';
              const lbl = d.control === 'RETIRED_HURT' ? 'RH'
                : d.dismissalType ? 'W'
                  : d.control === 'WIDE' ? (d.runsExtra > 1 ? `WD+${d.runsExtra - 1}` : 'WD')
                    : d.control === 'NO_BALL' ? (d.runsBatter > 0 ? `NB+${d.runsBatter}` : 'NB')
                      : d.control === 'DOT' ? '•'
                        : String(d.runsBatter + d.runsExtra);
              return <span key={d.id} className={cls}>{lbl}</span>;
            })}
            {Array.from({ length: Math.max(0, 6 - currentOverLegalCount) }).map((_, i) => (
              <span key={`empty-${i}`} className="mc-over-slot" aria-hidden>—</span>
            ))}
          </div>

          {needsIncomingBatter && !needsOpeningPair && (
            <div className="mc-modal-backdrop" role="presentation">
              <div className="mc-modal-card warn" role="dialog" aria-modal="true" aria-label="Select incoming batter">
                <div className="mc-modal-header">
                  <div>
                    <p className="mc-eyebrow" style={{ margin: 0 }}>Crease update</p>
                    <p className="mc-gate-title" style={{ margin: 0 }}>
                      {lastActiveDelivery?.control === 'RETIRED_HURT'
                        ? 'Batter retired hurt — select replacement batter'
                        : `Wicket! Select incoming ${!effectiveStriker ? 'striker' : 'non-striker'}`}
                    </p>
                  </div>
                </div>
                <p className="muted" style={{ margin: 0, fontSize: '0.84rem' }}>
                  No ball can be recorded until the new batter is selected.
                </p>
                <div className="mc-chip-grid">
                  {battingRoster
                    .filter((p) => !outBatterIds.has(p.squadMemberId) && p.squadMemberId !== effectiveStriker && p.squadMemberId !== effectiveNonStriker)
                    .map((p) => (
                      <button
                        key={p.squadMemberId}
                        type="button"
                        className="mc-pick-chip"
                        onClick={() => {
                          if (!effectiveStriker) setBallStriker(p.squadMemberId);
                          else setBallNonStriker(p.squadMemberId);
                        }}
                      >
                        {p.name}
                      </button>
                    ))}
                </div>
              </div>
            </div>
          )}

          {needsNewBowler && !needsIncomingBatter && !needsOpeningPair && (
            <div className="mc-modal-backdrop" role="presentation">
              <div className="mc-modal-card" role="dialog" aria-modal="true" aria-label="Select next bowler">
                <div className="mc-modal-header">
                  <div>
                    <p className="mc-eyebrow" style={{ margin: 0 }}>End of over</p>
                    <p className="mc-gate-title" style={{ margin: 0 }}>
                      Over {prevOverNumber} Complete — select bowler for over {currentOverNumber}
                    </p>
                  </div>
                </div>
                <div className="mc-over-summary-pill">
                  <span>Over {prevOverNumber}: {prevOverRuns} run{prevOverRuns === 1 ? '' : 's'}</span>
                  {prevOverWickets > 0 && <span>· {prevOverWickets} wkt{prevOverWickets === 1 ? '' : 's'}</span>}
                </div>
                {effectiveStriker && (
                  <div className="alert ok" style={{ marginTop: 0, marginBottom: '0.75rem', padding: '0.55rem 0.75rem' }}>
                    <strong>On strike for Over {currentOverNumber}:</strong> {playerName(effectiveStriker)}
                  </div>
                )}
                <p className="muted" style={{ margin: 0, fontSize: '0.84rem' }}>
                  The previous over’s bowler cannot bowl consecutive overs. Tap the next bowler to continue.
                </p>
                <div className="mc-chip-grid">
                  {visibleBowlers.map((p) => {
                    const isPrev = p.squadMemberId === lastOverBowlerId;
                    const usedCount = bowlerOversCount(p.squadMemberId);
                    const overLimitNote = !canBowlUnderRule(p.squadMemberId) ? ` (${usedCount} ov)` : '';
                    return (
                      <button
                        key={p.squadMemberId}
                        type="button"
                        className={`mc-pick-chip${ballBowler === p.squadMemberId ? ' selected' : ''}`}
                        disabled={isPrev}
                        onClick={() => setBallBowler(p.squadMemberId)}
                      >
                        {p.name}{isPrev ? ' (last over)' : overLimitNote}
                      </button>
                    );
                  })}
                </div>
                {hasUsedUpBowlers && (
                  <div className="row" style={{ marginTop: '0.75rem', gap: '0.5rem', flexWrap: 'wrap' }}>
                    <button
                      type="button"
                      className="secondary sm"
                      onClick={() => setSpecialBowlerPermission((v) => !v)}
                    >
                      {specialBowlerPermission
                        ? 'Hide already-bowled players'
                        : 'Special permission: allow already-used bowler'}
                    </button>
                  </div>
                )}
              </div>
            </div>
          )}

          {(needsOpeningPair || editingCrease) && (
            <div
              className="mc-modal-backdrop"
              role="presentation"
              onClick={() => { if (!needsOpeningPair) setEditingCrease(false); }}
            >
              <div
                className="mc-modal-card warn"
                role="dialog"
                aria-modal="true"
                aria-label="Opening crease setup"
                onClick={(e) => e.stopPropagation()}
              >
                <div className="mc-modal-header">
                  <div>
                    <p className="mc-eyebrow" style={{ margin: 0 }}>Crease setup</p>
                    <p className="mc-gate-title" style={{ margin: 0 }}>
                      {needsOpeningPair ? 'Before first ball: set striker, non-striker & bowler' : 'Change bowler / batters'}
                    </p>
                  </div>
                  <div className="row" style={{ gap: '0.4rem' }}>
                    <button type="button" className="secondary sm" onClick={swapStrike} disabled={busy}>Swap strike</button>
                    {!needsOpeningPair && (
                      <button type="button" className="secondary sm" onClick={() => setEditingCrease(false)} disabled={busy}>Done</button>
                    )}
                  </div>
                </div>
                <div className="grid2">
                  <div className="field">
                    <label htmlFor="setup-striker">Striker *</label>
                    <select id="setup-striker" value={ballStriker} onChange={(e) => setBallStriker(e.target.value)}>
                      <option value="">Select striker…</option>
                      {battingRoster
                        .filter((p) => !outBatterIds.has(p.squadMemberId) && p.squadMemberId !== ballNonStriker)
                        .map((p) => (
                          <option key={p.squadMemberId} value={p.squadMemberId}>{p.name}</option>
                        ))}
                    </select>
                  </div>
                  <div className="field">
                    <label htmlFor="setup-non-striker">Non-striker *</label>
                    <select id="setup-non-striker" value={ballNonStriker} onChange={(e) => setBallNonStriker(e.target.value)}>
                      <option value="">Select non-striker…</option>
                      {battingRoster
                        .filter((p) => !outBatterIds.has(p.squadMemberId) && p.squadMemberId !== ballStriker)
                        .map((p) => (
                          <option key={p.squadMemberId} value={p.squadMemberId}>{p.name}</option>
                        ))}
                    </select>
                  </div>
                  <div className="field">
                    <label htmlFor="setup-bowler">Bowler *</label>
                    <select id="setup-bowler" value={ballBowler} onChange={(e) => setBallBowler(e.target.value)}>
                      <option value="">Select bowler…</option>
                      {visibleBowlers.map((p) => {
                        const usedCount = bowlerOversCount(p.squadMemberId);
                        const overLimitNote = !canBowlUnderRule(p.squadMemberId) ? ` (${usedCount} ov)` : '';
                        return (
                          <option
                            key={p.squadMemberId}
                            value={p.squadMemberId}
                            disabled={overJustCompleted && p.squadMemberId === lastOverBowlerId}
                          >
                            {p.name}{overJustCompleted && p.squadMemberId === lastOverBowlerId ? ' (last over)' : overLimitNote}
                          </option>
                        );
                      })}
                    </select>
                    {hasUsedUpBowlers && (
                      <button
                        type="button"
                        className="secondary sm"
                        style={{ marginTop: '0.4rem' }}
                        onClick={() => setSpecialBowlerPermission((v) => !v)}
                      >
                        {specialBowlerPermission ? 'Hide already-bowled players' : 'Special permission: allow already-used bowler'}
                      </button>
                    )}
                  </div>
                </div>
                {needsOpeningPair && (
                  <p className="muted" style={{ margin: '0.4rem 0 0', fontSize: '0.82rem' }}>
                    After ball 1, strike rotates automatically (1D/2D keep strike; odd runs &amp; over end swap).
                  </p>
                )}
              </div>
            </div>
          )}

          <div className="mc-keypad-section">
            <div className="mc-keypad-label">Runs (1-tap)</div>
            <div className="mc-keypad mc-keypad-runs">
              {(['DOT', 'ONE', 'TWO', 'FOUR', 'RUNS'] as const).map((c) => (
                <button
                  key={c}
                  className={`mc-key ${keyTone(c)}${pendingControl === c ? ' active' : ''}`}
                  onClick={() => openBallForm(c)}
                  disabled={busy || blocked || match.repeatBowlerConfirmationNeeded || scoringLocked}
                >
                  {CONTROL_LABEL[c]}
                </button>
              ))}
            </div>
          </div>

          <div className="mc-keypad-section">
            <div className="mc-keypad-label">Extras &amp; Wickets</div>
            <div className="mc-keypad mc-keypad-events">
              {(['WIDE', 'NO_BALL', 'BOX_OUT', 'WICKET'] as const).map((c) => (
                <button
                  key={c}
                  className={`mc-key ${keyTone(c)}${pendingControl === c ? ' active' : ''}`}
                  onClick={() => openBallForm(c)}
                  disabled={busy || blocked || match.repeatBowlerConfirmationNeeded || scoringLocked}
                >
                  {CONTROL_LABEL[c]}
                </button>
              ))}
            </div>
          </div>

          {pendingControl && !scoringLocked && (
            <div className="mc-modal-backdrop" role="presentation" onClick={() => { if (!busy) setPendingControl(null); }}>
              <div
                className={`mc-modal-card${isWicket ? ' warn' : ''}`}
                role="dialog"
                aria-modal="true"
                aria-label={CONTROL_LABEL[pendingControl]}
                onClick={(e) => e.stopPropagation()}
              >
                <div className="mc-modal-header">
                  <div className="row" style={{ gap: '0.5rem' }}>
                    <h3 style={{ margin: 0 }}>{CONTROL_LABEL[pendingControl]}</h3>
                    <span className={`status-pill ${isRetiredHurt ? 'warn' : isWicket ? 'bad' : 'ok'}`}>
                      {isRetiredHurt ? 'Not out · no legal ball' : isWicket ? 'Wicket' : 'One-tap to record'}
                    </span>
                  </div>
                  <button type="button" className="secondary sm" onClick={() => setPendingControl(null)} disabled={busy}>
                    Cancel
                  </button>
                </div>

              {isQuickRunControl && (
                <>
                  {(pendingControl === 'WIDE' || pendingControl === 'NO_BALL') && (
                    <div style={{ marginBottom: '0.65rem' }}>
                      <div className="mc-chip-grid" style={{ marginTop: 0 }}>
                        <button
                          type="button"
                          className={`mc-pick-chip danger${extraWicket === 'RUN_OUT' ? ' selected' : ''}`}
                          onClick={() => {
                            const next = extraWicket === 'RUN_OUT' ? 'NONE' : 'RUN_OUT';
                            setExtraWicket(next);
                            if (next === 'RUN_OUT') setDismissedWho(effectiveNonStriker ? '' : 'striker');
                          }}
                        >
                          + Run out
                        </button>
                        {pendingControl === 'WIDE' && (
                          <button
                            type="button"
                            className={`mc-pick-chip danger${extraWicket === 'STUMPED' ? ' selected' : ''}`}
                            disabled={match.freeHitPending}
                            title={match.freeHitPending ? 'On a free hit, only Run out is allowed.' : undefined}
                            onClick={() => {
                              const next = extraWicket === 'STUMPED' ? 'NONE' : 'STUMPED';
                              setExtraWicket(next);
                              setDismissedWho('striker');
                            }}
                          >
                            + Stumped{match.freeHitPending ? ' (blocked on FH)' : ''}
                          </button>
                        )}
                      </div>
                      {extraWicket === 'STUMPED' && pendingControl === 'WIDE' && (
                        <div className="row" style={{ marginTop: '0.55rem' }}>
                          <button
                            type="button"
                            disabled={busy}
                            onClick={() => void submitBall('WIDE', 0, 'STUMPED', 'striker')}
                          >
                            Record Wide + Stumped ({playerName(effectiveStriker)} out · 1 run)
                          </button>
                        </div>
                      )}
                      {extraWicket === 'RUN_OUT' && (
                        <div style={{ marginTop: '0.55rem' }}>
                          <p className="muted" style={{ margin: '0 0 0.35rem', fontSize: '0.82rem' }}>Who was run out? (required)</p>
                          <div className="mc-chip-grid" style={{ marginTop: 0 }}>
                            <button type="button" className={`mc-pick-chip danger${dismissedWho === 'striker' ? ' selected' : ''}`} onClick={() => setDismissedWho('striker')}>
                              {playerName(effectiveStriker)} (striker)
                            </button>
                            {effectiveNonStriker && (
                              <button type="button" className={`mc-pick-chip danger${dismissedWho === 'nonStriker' ? ' selected' : ''}`} onClick={() => setDismissedWho('nonStriker')}>
                                {playerName(effectiveNonStriker)} (non-striker)
                              </button>
                            )}
                          </div>
                        </div>
                      )}
                    </div>
                  )}

                  {!(extraWicket === 'STUMPED' && pendingControl === 'WIDE') && (
                    <div className="mc-quick-runs">
                      {(pendingControl === 'RUNS'
                        ? [1, 2, 3, 4]
                        : pendingControl === 'NO_BALL'
                          ? [0, 1, 2, 3, 4, 6]
                          : [0, 1, 2, 3]).map((r) => {
                        const tag = pendingControl === 'WIDE'
                          ? (r === 0 ? 'WD' : `WD +${r}`)
                          : pendingControl === 'NO_BALL'
                            ? (r === 0 ? 'NB' : `NB +${r}`)
                            : `${r}`;
                        const sub = pendingControl === 'WIDE'
                          ? (extraWicket === 'RUN_OUT' ? `${1 + r} total · Run out` : `${1 + r} total${r % 2 === 1 ? ' · swap' : ''}`)
                          : pendingControl === 'NO_BALL'
                            ? (extraWicket === 'RUN_OUT' ? `${1 + r} total · Run out` : `${1 + r} total${r % 2 === 1 ? ' · swap' : ''}`)
                            : (r === 4 ? 'running · no swap' : r % 2 === 1 ? 'swap strike' : 'keep strike');
                        const runOutNeedsBatter = extraWicket === 'RUN_OUT' && !dismissedWho;
                        return (
                          <button
                            key={r}
                            type="button"
                            className={`mc-quick-run-btn${pendingControl === 'RUNS' ? '' : ' extra'}`}
                            disabled={busy || runOutNeedsBatter}
                            onClick={() => {
                              const extraDismissal = (pendingControl === 'WIDE' || pendingControl === 'NO_BALL') && extraWicket !== 'NONE'
                                ? extraWicket : undefined;
                              void submitBall(pendingControl, r, extraDismissal, dismissedWho || 'striker');
                            }}
                          >
                            <span>{tag}</span>
                            <small>{sub}</small>
                          </button>
                        );
                      })}
                    </div>
                  )}
                  <div className="row spread" style={{ marginTop: '0.35rem', flexWrap: 'wrap', gap: '0.5rem' }}>
                    {!(extraWicket === 'STUMPED' && pendingControl === 'WIDE') && (
                      <button type="button" className="secondary sm" onClick={() => setShowCustomRuns((v) => !v)}>
                        {showCustomRuns ? 'Hide custom' : 'Custom runs'}
                      </button>
                    )}
                    <button className="secondary sm" onClick={() => setPendingControl(null)} disabled={busy}>Cancel</button>
                  </div>
                  {showCustomRuns && !(extraWicket === 'STUMPED' && pendingControl === 'WIDE') && (
                    <div className="row" style={{ marginTop: '0.65rem' }}>
                      <input
                        id="runs"
                        type="number"
                        min={pendingControl === 'RUNS' ? 1 : 0}
                        value={runs}
                        onChange={(e) => setRuns(e.target.value)}
                        style={{ width: '5rem' }}
                        aria-label="Custom runs"
                      />
                      <button onClick={confirmBall} disabled={busy || (extraWicket === 'RUN_OUT' && !dismissedWho)}>Record ball</button>
                    </div>
                  )}
                </>
              )}

              {isRetiredHurt && (
                <>
                  <p className="muted" style={{ margin: '0 0 0.5rem', fontSize: '0.84rem' }}>
                    Tap the batter who retired hurt. Not counted as a wicket or legal ball — they can return later.
                  </p>
                  <div className="mc-chip-grid">
                    <button type="button" className="mc-pick-chip" disabled={busy} onClick={() => void submitBall('RETIRED_HURT', 0, 'RETIRED_HURT', 'striker')}>
                      {playerName(effectiveStriker)} (striker)
                    </button>
                    {effectiveNonStriker && (
                      <button type="button" className="mc-pick-chip" disabled={busy} onClick={() => void submitBall('RETIRED_HURT', 0, 'RETIRED_HURT', 'nonStriker')}>
                        {playerName(effectiveNonStriker)} (non-striker)
                      </button>
                    )}
                  </div>
                  <div className="row" style={{ marginTop: '0.65rem' }}>
                    <button className="secondary sm" onClick={() => setPendingControl(null)} disabled={busy}>Cancel</button>
                  </div>
                </>
              )}

              {isWicket && (
                <>
                  <div className="field">
                    <label>
                      Dismissal type
                      {match.freeHitPending && <span className="muted"> (Free hit: only Run out allowed)</span>}
                    </label>
                    <div className="mc-chip-grid">
                      {Object.entries(DISMISSAL_LABEL)
                        .filter(([k]) => k !== 'RETIRED_HURT')
                        .map(([k, v]) => {
                          const illegalOnFreeHit = match.freeHitPending && k !== 'RUN_OUT';
                          return (
                            <button
                              key={k}
                              type="button"
                              className={`mc-pick-chip danger${dismissalType === k ? ' selected' : ''}`}
                              disabled={pendingControl === 'BOX_OUT' || illegalOnFreeHit}
                              title={illegalOnFreeHit ? 'On a free hit, only Run out is allowed.' : undefined}
                              onClick={() => {
                                setDismissalType(k);
                                if (k === 'RUN_OUT') {
                                  setDismissedWho(effectiveNonStriker ? '' : 'striker');
                                } else {
                                  // BOWLED, STUMPED, and BOX_OUT can only dismiss the striker, with 0 completed runs.
                                  setDismissedWho('striker');
                                  setRuns('0');
                                }
                              }}
                            >
                              {v}
                            </button>
                          );
                        })}
                    </div>
                  </div>

                  <div className="field" style={{ marginTop: '0.65rem' }}>
                    <label>
                      Who’s out?{' '}
                      {dismissalType === 'RUN_OUT'
                        ? <span className="muted">(required)</span>
                        : <span className="muted">(striker only)</span>}
                    </label>
                    <div className="mc-chip-grid">
                      <button
                        type="button"
                        className={`mc-pick-chip danger${dismissedWho === 'striker' ? ' selected' : ''}`}
                        onClick={() => setDismissedWho('striker')}
                      >
                        {playerName(effectiveStriker)} (striker)
                      </button>
                      {dismissalType === 'RUN_OUT' && effectiveNonStriker && (
                        <button
                          type="button"
                          className={`mc-pick-chip danger${dismissedWho === 'nonStriker' ? ' selected' : ''}`}
                          onClick={() => setDismissedWho('nonStriker')}
                        >
                          {playerName(effectiveNonStriker)} (non-striker)
                        </button>
                      )}
                    </div>
                  </div>

                  {dismissalType === 'RUN_OUT' && (
                    <div className="field" style={{ marginTop: '0.65rem' }}>
                      <label>Completed runs before run-out</label>
                      <div className="mc-quick-runs">
                        {[0, 1, 2, 3].map((r) => (
                          <button
                            key={r}
                            type="button"
                            className={`mc-pick-chip${runs === String(r) ? ' selected' : ''}`}
                            onClick={() => setRuns(String(r))}
                          >
                            {r}
                          </button>
                        ))}
                      </div>
                    </div>
                  )}

                  <div className="row" style={{ marginTop: '0.75rem' }}>
                    <button
                      onClick={confirmBall}
                      disabled={busy || (dismissalType === 'RUN_OUT' && !dismissedWho)}
                    >
                      Record wicket
                    </button>
                    <button className="secondary" onClick={() => setPendingControl(null)} disabled={busy}>Cancel</button>
                  </div>
                </>
              )}
              </div>
            </div>
          )}

          <div className="mc-match-actions">
            <button
              className="secondary"
              onClick={() => openBallForm('RETIRED_HURT')}
              disabled={busy || blocked || match.repeatBowlerConfirmationNeeded || scoringLocked}
            >
              {CONTROL_LABEL.RETIRED_HURT}
            </button>
            <button className="secondary" onClick={suspend} disabled={busy}>Suspend</button>
            {(match.currentInnings === '1' || (match.currentInnings?.startsWith('SO') && !match.currentInnings.endsWith('B'))) && (
              <button className="secondary" onClick={endInnings} disabled={busy}>
                {match.currentInnings === '1' ? 'End innings 1' : 'End Super Over 1st turn'}
              </button>
            )}
            <button className="secondary" onClick={submitScorecard} disabled={busy}>Submit scorecard</button>
          </div>

          {match.status === 'SUPER_OVER' && (
            <div className="card" style={{ marginTop: '0.8rem', marginBottom: 0 }}>
              <h4 style={{ marginTop: 0 }}>Record Super Over outcome</h4>
              <div className="row">
                <label style={{ display: 'inline-flex', alignItems: 'center', gap: '0.4rem', margin: 0 }}>
                  <input type="checkbox" style={{ width: 'auto', minHeight: 'auto' }} checked={superOverTied}
                    onChange={(e) => setSuperOverTied(e.target.checked)} />
                  Tied again (needs another Super Over)
                </label>
                {!superOverTied && (
                  <select
                    aria-label="Super Over winner"
                    value={superOverWinner}
                    onChange={(e) => setSuperOverWinner(e.target.value)}
                    style={{ flex: 1, minWidth: '180px' }}
                  >
                    <option value="">Select winning team…</option>
                    {tossTeams.map((t) => (
                      <option key={t.teamId} value={t.teamId}>{t.name}</option>
                    ))}
                  </select>
                )}
                <button onClick={recordSuperOverOutcome} disabled={busy || (!superOverTied && !superOverWinner)}>
                  Record outcome
                </button>
              </div>
            </div>
          )}
        </div>
      )}

      {match.status === 'SUSPENDED' && (
        <div className="card">
          <p className="muted">Match suspended — ball, batters, bowler and free-hit state are preserved.</p>
          <button onClick={resume} disabled={busy}>Resume</button>
        </div>
      )}

      <BallHistoryList
        deliveries={deliveries.data ?? []}
        currentInnings={match.currentInnings}
        blocked={blocked}
        busy={busy}
        onProposeCorrection={proposeCorrection}
      />
    </div>
  );
}
