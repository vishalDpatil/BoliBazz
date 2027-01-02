import { useCallback, useEffect, useMemo, useState } from 'react';
import { useQuery, useQueryClient } from '@tanstack/react-query';
import { Link, useParams } from 'react-router-dom';
import { ApiError, api, newKey, type CorrectionRequestView, type DeliveryView, type MatchScoringView, type MatchView, type RulesView, type Team } from '../../api';
import { useAction } from '../../shared/useAction';
import { Modal } from '../../shared/ui/Modal';
import { QueryErrorNotice, TeamBadge } from '../../shared/ui/components';
import { BallEntryModal } from './BallEntryModal';
import { FieldingCard } from './FieldingCard';
import { BallHistoryList, dismissalCredit, type ProposedDeliveryCorrection } from './BallHistoryList';
import {
  enqueueOfflineBall,
  isNetworkFailure,
  writeOfflineQueue,
} from './offlineBallQueue';
import { useOfflineBallSync } from './useOfflineBallSync';
import { OfflineScoringNotice } from './OfflineScoringNotice';
import {
  bowlerMiniStatForInnings,
  buildOversByBowler,
  canBowlUnderPattern,
  countBowlerOvers,
  scoringKeyTone,
} from './scoringEligibility';
import { CONTROL_LABEL, MATCH_STATUS_LABEL, chaseSummary, inningsLabel, nextOverNumber, oversDisplay } from './shared';
import { computeExtras, computeFallOfWickets, computeOverSummaries, computePartnership } from './cricbuzzStats';
import { SuperOverDialog } from './SuperOverDialog';
import { TossForm } from './TossForm';
import { useTournamentStream } from '../viewer/useTournamentStream';
import { ManOfTheMatchModal, isMomPopupDismissed, markMomPopupDismissed } from './ManOfTheMatchModal';
import { BattingTable, BowlingTable, OverHistoryPanel } from './ScorecardPanels';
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
  const teamsQuery = useQuery({
    queryKey: ['teams', tid],
    queryFn: () => api<Team[]>(`/api/v1/tournaments/${tid}/teams`),
    enabled: scope === 'organizer' && Boolean(tid),
    staleTime: 60_000,
  });
  const teamsList = Array.isArray(teamsQuery.data) ? teamsQuery.data : [];
  const teamMetaById = new Map(
    teamsList.map((t) => [t.id, { name: t.name, shortCode: t.shortCode, logoUrl: t.logoUrl ?? null }]),
  );
  const teamMetaByName = new Map(
    teamsList.map((t) => [t.name, { id: t.id, shortCode: t.shortCode, logoUrl: t.logoUrl ?? null }]),
  );
  const teamInitials = (name: string | null | undefined, id?: string | null) => {
    if (id && teamMetaById.get(id)?.shortCode) return teamMetaById.get(id)!.shortCode;
    if (name && teamMetaByName.get(name)?.shortCode) return teamMetaByName.get(name)!.shortCode;
    if (!name) return '?';
    return name.split(/\s+/).filter(Boolean).map((w) => w[0]).join('').slice(0, 2).toUpperCase();
  };
  const teamLogo = (name: string | null | undefined, id?: string | null) =>
    (id ? teamMetaById.get(id)?.logoUrl : null) ?? (name ? teamMetaByName.get(name)?.logoUrl : null) ?? null;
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

  const { busy: actionBusy, error, errorCode, setError, setErrorCode, run } = useAction();
  const [sendingBall, setSendingBall] = useState(false);
  const [fielder, setFielder] = useState('');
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
  const [momPopupOpen, setMomPopupOpen] = useState(false);
  const [lastBallToast, setLastBallToast] = useState<string | null>(null);
  const [showFullScorecard, setShowFullScorecard] = useState(false);
  const [overInningsTab, setOverInningsTab] = useState<string | null>(null);
  const [scorecardInningsTab, setScorecardInningsTab] = useState<string | null>(null);

  useEffect(() => {
    const m = scoring.data;
    if (m?.status === 'OFFICIAL' && m.topPerformer && matchId && !isMomPopupDismissed(matchId)) {
      setMomPopupOpen(true);
    }
    if (m?.status === 'OFFICIAL') {
      setShowFullScorecard(true);
    }
  }, [scoring.data?.status, scoring.data?.topPerformer, matchId]);

  useEffect(() => {
    if (!lastBallToast) return;
    const t = window.setTimeout(() => setLastBallToast(null), 2200);
    return () => window.clearTimeout(t);
  }, [lastBallToast]);

  const setView = useCallback((v: MatchScoringView) => qc.setQueryData(['scoring', base], v), [qc, base]);
  const refreshDeliveries = useCallback(() => qc.invalidateQueries({ queryKey: ['deliveries', base] }), [qc, base]);
  const onOfflineSynced = useCallback((latestView: MatchScoringView) => {
    setView(latestView);
    refreshDeliveries();
  }, [refreshDeliveries, setView]);
  const {
    isOnline,
    setIsOnline,
    queuedBalls,
    setQueuedBalls,
    syncBusy,
    syncNotice,
    setSyncNotice,
    syncQueuedBalls,
  } = useOfflineBallSync(base, scoring.data?.version, onOfflineSynced);
  const busy = actionBusy || sendingBall || syncBusy || queuedBalls.length > 0;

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
  const oversByBowler = buildOversByBowler(activeInningsDeliveries);
  const patternType = rulesQuery.data?.rules.bowlingPatternType ?? 'FRESH_EVERY_OVER';
  const customPattern = rulesQuery.data?.rules.bowlingPattern ?? null;
  const bowlerOversCount = (id: string) =>
    countBowlerOvers(oversByBowler, id, currentOverNumber, overJustCompleted);
  const canBowlUnderRule = (id: string) =>
    canBowlUnderPattern(oversByBowler, id, currentOverNumber, overJustCompleted, patternType, customPattern);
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
    setOverInningsTab(currentInnings ?? null);
    setScorecardInningsTab(currentInnings ?? null);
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

  function post<T>(path: string, body?: unknown, extraHeaders?: Record<string, string>) {
    if (queuedBalls.length > 0 || syncBusy) return Promise.resolve(null);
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
    setFielder('');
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

  function fielderSelect(catchBall: boolean) {
    return (
      <label className="field">
        {catchBall ? 'Catcher' : 'Wicketkeeper'}
        <select required value={fielder} onChange={(event) => setFielder(event.target.value)} disabled={busy}>
          <option value="">Choose a player</option>
          {bowlingRoster.filter(p => catchBall || p.squadMemberId !== effectiveBowler).map(p => (
            <option key={p.squadMemberId} value={p.squadMemberId}>
              {p.name}{p.squadMemberId === effectiveBowler ? ' · caught and bowled' : ''}
            </option>
          ))}
        </select>
      </label>
    );
  }

  async function submitBall(control: string, runValue: number, dismissal?: string, who?: 'striker' | 'nonStriker', keepStrike?: boolean) {
    if (!match || busy || syncBusy) return;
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
      ...(keepStrike ? { keepStrike: true } : {}),
    };
    if (needsDismissed) {
      body.dismissal = control === 'RETIRED_HURT' ? 'RETIRED_HURT' : (dismissal ?? dismissalType);
      body.dismissedSquadMemberId = dismissedSquadMemberId;
      if (body.dismissal === 'CAUGHT' || body.dismissal === 'STUMPED') {
        if (!fielder) return;
        body.fielderSquadMemberId = fielder;
      }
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
    setErrorCode(null);
    setSendingBall(true);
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
      const label = control === 'NO_BALL'
        ? (dismissal === 'STUMPED' ? 'NB + STUMPED' : dismissal === 'RUN_OUT' ? `NB +${runValue} + RO` : (runValue > 0 ? `NB +${runValue}${keepStrike ? ' (keep)' : ''}` : 'NO BALL'))
        : control === 'WIDE'
          ? (dismissal ? `WD + ${dismissal}` : (runValue > 0 ? `WD +${runValue}` : 'WIDE'))
          : control === 'WICKET'
            ? `WICKET (${dismissal ?? 'OUT'})`
            : `${CONTROL_LABEL[control] ?? control}${control === 'RUNS' ? ` (${runValue})` : ''}`;
      setLastBallToast(`Recorded: ${label}`);
      await refreshDeliveries();
    } catch (err) {
      if (isNetworkFailure(err)) {
        const next = enqueueOfflineBall(base, { idempotencyKey, body, queuedAt: new Date().toISOString() });
        setQueuedBalls(next);
        setPendingControl(null);
        setIsOnline(false);
        setSyncNotice(`Connection dropped: queued ball #${ballNumber} (${next.length} pending).`);
      } else {
        setError(err instanceof ApiError ? err.message : 'Something went wrong. Please try again.');
        setErrorCode(err instanceof ApiError ? err.code : null);
        if (err instanceof ApiError && err.status === 409) await scoring.refetch();
      }
    } finally {
      setSendingBall(false);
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
      ...(change.void ? { void: true } : {}),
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
  const statusTone = isLive ? 'live' : match.status === 'OFFICIAL' ? 'ok' : 'warn';
  const showKeypad = match.status === 'LIVE' || match.status === 'INNINGS2_SUSPENDED' || (match.status === 'SUPER_OVER' && Boolean(match.currentInnings));
  const homeTeamObj = currentFixture?.homeTeam;
  const awayTeamObj = currentFixture?.awayTeam;
  const battingTeamObj = homeTeamObj?.teamId === match.battingTeamId
    ? homeTeamObj
    : awayTeamObj?.teamId === match.battingTeamId
      ? awayTeamObj
      : null;
  const bowlingTeamObj = battingTeamObj
    ? (battingTeamObj.teamId === homeTeamObj?.teamId ? awayTeamObj : homeTeamObj)
    : null;
  const crr = match.score && match.score.legalBalls > 0
    ? ((match.score.runs * 6) / match.score.legalBalls).toFixed(2)
    : null;
  const projectedScore = match.currentInnings === '1' && match.score && match.score.legalBalls > 0 && match.oversLimit > 0
    ? Math.round((match.score.runs * match.oversLimit * 6) / match.score.legalBalls)
    : null;

  const bowlerMiniStat = (id: string | null | undefined): string | null =>
    bowlerMiniStatForInnings(id, activeInningsDeliveries);

  const prevOverNumber = currentOverNumber - 1;
  const prevOverDeliveries = activeInningsDeliveries.filter((d) => d.overNumber === prevOverNumber);
  const prevOverRuns = prevOverDeliveries.reduce((acc, d) => acc + d.runsBatter + d.runsExtra, 0);
  const prevOverWickets = prevOverDeliveries.filter((d) => d.dismissalType && d.control !== 'RETIRED_HURT').length;

  const keyTone = scoringKeyTone;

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
      <OfflineScoringNotice online={isOnline} count={queuedBalls.length} notice={syncNotice}
        syncing={syncBusy} onSync={() => void syncQueuedBalls()} onDiscard={() => {
          try {
            writeOfflineQueue(base, []);
            setQueuedBalls([]);
            setSyncNotice('Queue discarded. Check the server scorecard before recording more balls.');
            void scoring.refetch();
            void refreshDeliveries();
          } catch {
            setSyncNotice('Could not remove the saved queue. Keep this page open and try again.');
          }
        }} />

      <section className="mc-scorebug mc-scorebug-compact" aria-label="Live scorebug">
        <div className="mc-scorebug-top">
          <div className="mc-status-group">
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
            {projectedScore != null && <span className="mc-rate-chip">Proj <strong>{projectedScore}</strong></span>}
            {chase?.rrr && <span className="mc-rate-chip target">RRR <strong>{chase.rrr}</strong></span>}
            {match.target != null && (
              <span className="mc-rate-chip target">Target <strong>{match.target}</strong></span>
            )}
          </div>
        </div>

        <div className="mc-scorebug-main">
          <div style={{ width: '100%' }}>
            {currentFixture && (
              <div className="mc-matchup-teams mc-scorer-matchup">
                {currentFixture.matchOrder != null && (
                  <span className="mc-meta-chip mc-mono" style={{ fontSize: '0.72rem' }}>M{currentFixture.matchOrder}</span>
                )}
                <span className="mc-team-inline">
                  <TeamBadge
                    shortCode={teamInitials(homeTeamObj?.name ?? currentFixture.homePlaceholder, homeTeamObj?.teamId)}
                    logoUrl={teamLogo(homeTeamObj?.name, homeTeamObj?.teamId)}
                    size="sm"
                  />
                  <span>{homeTeamObj?.name ?? currentFixture.homePlaceholder ?? 'TBD'}</span>
                  {isLive && homeTeamObj?.teamId && homeTeamObj.teamId === match.battingTeamId && <span className="mc-role-chip bat">BAT</span>}
                  {isLive && bowlingTeamObj?.teamId && bowlingTeamObj.teamId === homeTeamObj?.teamId && <span className="mc-role-chip bowl">BOWL</span>}
                </span>
                <span className="mc-vs-sep">v</span>
                <span className="mc-team-inline">
                  <TeamBadge
                    shortCode={teamInitials(awayTeamObj?.name ?? currentFixture.awayPlaceholder, awayTeamObj?.teamId)}
                    logoUrl={teamLogo(awayTeamObj?.name, awayTeamObj?.teamId)}
                    size="sm"
                  />
                  <span>{awayTeamObj?.name ?? currentFixture.awayPlaceholder ?? 'TBD'}</span>
                  {isLive && awayTeamObj?.teamId && awayTeamObj.teamId === match.battingTeamId && <span className="mc-role-chip bat">BAT</span>}
                  {isLive && bowlingTeamObj?.teamId && bowlingTeamObj.teamId === awayTeamObj?.teamId && <span className="mc-role-chip bowl">BOWL</span>}
                </span>
                {currentFixture.winnerTeam && (
                  <span className="status-pill ok" style={{ marginLeft: '0.25rem' }}>
                    Winner: {currentFixture.winnerTeam.name}
                  </span>
                )}
              </div>
            )}
            {match.tossWonByTeamName && (
              <p className="mc-toss-pill" style={{ marginBottom: '0.4rem' }}>
                <span aria-hidden>🪙</span>{' '}
                <strong>{match.tossWonByTeamName}</strong> won the toss
                {match.tossDecision ? ` · chose to ${match.tossDecision === 'BAT' ? 'bat' : 'bowl'}` : ''}
              </p>
            )}
            <div className="mc-score-line">
              {battingTeamObj && (
                <div className="mc-batting-hero-team">
                  <TeamBadge shortCode={teamInitials(battingTeamObj.name, battingTeamObj.teamId)} logoUrl={teamLogo(battingTeamObj.name, battingTeamObj.teamId)} size="sm" />
                  <span className="mc-batting-hero-name">{battingTeamObj.name}</span>
                </div>
              )}
              <h2 className="mc-score-hero" style={{ margin: 0 }}>
                {match.score ? `${match.score.runs}/${match.score.wickets}` : '0/0'}
                {match.score && (
                  <span className="mc-score-overs">({oversDisplay(match.score.legalBalls)} / {match.oversLimit} ov)</span>
                )}
              </h2>
            </div>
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

        {lastBallToast && (
          <div
            role="status"
            aria-live="polite"
            style={{
              marginTop: '0.5rem',
              padding: '0.35rem 0.7rem',
              borderRadius: '999px',
              display: 'inline-flex',
              alignItems: 'center',
              gap: '0.35rem',
              fontSize: '0.82rem',
              fontWeight: 700,
              background: 'rgba(34, 197, 94, 0.2)',
              border: '1px solid rgba(34, 197, 94, 0.5)',
              color: '#86efac',
            }}
          >
            ✓ {lastBallToast}
          </div>
        )}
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
        {match.status === 'OFFICIAL' && match.topPerformer && (
          <div
            className="mc-cap-card gold"
            style={{ marginTop: '0.7rem', marginBottom: 0, cursor: 'pointer' }}
            role="button"
            tabIndex={0}
            aria-label="Man of the Match"
            onClick={() => setMomPopupOpen(true)}
            onKeyDown={(e) => { if (e.key === 'Enter' || e.key === ' ') { e.preventDefault(); setMomPopupOpen(true); } }}
          >
            <div className="row" style={{ gap: '0.75rem', alignItems: 'center' }}>
              {match.topPerformer.photoUrl && (
                <img
                  src={match.topPerformer.photoUrl}
                  alt={match.topPerformer.playerName}
                  width={48}
                  height={48}
                  style={{ width: 48, height: 48, borderRadius: '50%', objectFit: 'cover', border: '2px solid var(--gold, #fbbf24)' }}
                />
              )}
              <div>
                <div className="row" style={{ gap: '0.4rem', flexWrap: 'wrap' }}>
                  <span className="status-pill ok">Man of the Match</span>
                  {match.topPerformer.manual && <span className="mc-meta-chip">Organizer pick</span>}
                </div>
                <p style={{ margin: '0.2rem 0 0' }}>
                  <strong>{match.topPerformer.playerName}</strong> ({match.topPerformer.teamName})
                  <span className="muted" style={{ marginLeft: '0.5rem', fontSize: '0.84rem' }}>
                    {match.topPerformer.runs}r · {match.topPerformer.wickets}w · {match.topPerformer.dots}d · {match.topPerformer.mvpPoints} pts
                  </span>
                </p>
              </div>
            </div>
            <button
              type="button"
              className="secondary sm"
              onClick={(e) => { e.stopPropagation(); setMomPopupOpen(true); }}
            >
              View popup
            </button>
          </div>
        )}
        {(match.status === 'AWAITING_CONFIRMATION' || match.status === 'OFFICIAL') && (() => {
          const allFixtures = fixturesList.data ?? [];
          const nextUnplayed =
            allFixtures.find(
              (f) => f.id !== matchId && !f.bye && f.homeTeam && f.awayTeam && (f.status === 'LIVE' || f.status === 'SUPER_OVER'),
            ) ??
            allFixtures.find(
              (f) => f.id !== matchId && !f.bye && f.homeTeam && f.awayTeam && (f.status === 'SCHEDULED' || f.status === 'LINEUPS_SET'),
            );
          const listPath = scope === 'scorer' ? '/scorer' : `/t/${tid}/fixtures`;
          const nextPath = nextUnplayed
            ? (nextUnplayed.status === 'LINEUPS_SET' || nextUnplayed.status === 'LIVE' || nextUnplayed.status === 'SUPER_OVER'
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

        {(match.striker || match.nonStriker || match.bowler || effectiveStriker || effectiveNonStriker || effectiveBowler) && (() => {
          const sId = effectiveStriker || match.striker;
          const nsId = effectiveNonStriker || match.nonStriker;
          const bId = effectiveBowler || match.bowler;
          const sCard = sId ? match.battingCard?.find((b) => b.squadMemberId === sId) : undefined;
          const nsCard = nsId ? match.battingCard?.find((b) => b.squadMemberId === nsId) : undefined;
          const bCard = bId ? match.bowlingCard?.find((b) => b.squadMemberId === bId) : undefined;
          const fmtBat = (c: typeof sCard) =>
            c ? `${c.runs} (${c.ballsFaced})${c.ballsFaced > 0 ? ` · SR ${((c.runs * 100) / c.ballsFaced).toFixed(0)}` : ''}` : null;
          const bStat = bCard
            ? `${bCard.wickets}-${bCard.runsConceded} (${oversDisplay(bCard.legalBalls)})${bCard.legalBalls > 0 ? ` · Econ ${((bCard.runsConceded * 6) / bCard.legalBalls).toFixed(1)}` : ''}`
            : bowlerMiniStat(bId);
          const batTag = battingTeamObj ? ` · ${teamInitials(battingTeamObj.name, battingTeamObj.teamId)}` : '';
          const bowlTag = bowlingTeamObj ? ` · ${teamInitials(bowlingTeamObj.name, bowlingTeamObj.teamId)}` : '';
          return (
            <div className="mc-crease-strip mc-crease-compact">
              <div className="mc-crease-item is-striker">
                <span className="mc-crease-label">Striker *{batTag}</span>
                <span className="mc-crease-val">{playerName(sId)}</span>
                {fmtBat(sCard) && <span className="mc-crease-stat mc-mono">{fmtBat(sCard)}</span>}
              </div>
              <div className="mc-crease-item">
                <span className="mc-crease-label">Non-striker{batTag}</span>
                <span className="mc-crease-val">{playerName(nsId)}</span>
                {fmtBat(nsCard) && <span className="mc-crease-stat mc-mono">{fmtBat(nsCard)}</span>}
              </div>
              <div className="mc-crease-item">
                <span className="mc-crease-label">Bowler{bowlTag}</span>
                <span className="mc-crease-val">{playerName(bId)}</span>
                {bStat && <span className="mc-crease-stat mc-mono">{bStat}</span>}
              </div>
            </div>
          );
        })()}
        {match.currentInnings && activeInningsDeliveries.length > 0 && (() => {
          const ps = computePartnership(deliveries.data ?? [], match.currentInnings, playerName);
          const ex = computeExtras(deliveries.data ?? [], match.currentInnings);
          const ovs = computeOverSummaries(deliveries.data ?? [], match.currentInnings);
          return (
            <div className="mc-meta-strip">
              <span className="mc-meta-chip mc-mono">P’ship: <strong>{ps.runs} ({ps.balls})</strong></span>
              <span className="mc-meta-chip mc-mono">Extras: <strong>{ex.label}</strong></span>
              {ps.lastWicket && (
                <span className="mc-meta-chip">
                  Last wkt: <strong>{ps.lastWicket.batterName}</strong> ({ps.lastWicket.score}-{ps.lastWicket.wicketNumber}, {ps.lastWicket.overText})
                </span>
              )}
              {ovs.map((ov) => (
                <span key={ov.overNumber} className="mc-meta-chip mc-mono" style={{ fontSize: '0.75rem' }}>
                  Ov {ov.overNumber}: <strong>{ov.runs}</strong>r{ov.wickets > 0 ? ` (${ov.wickets}w)` : ''}
                </span>
              ))}
            </div>
          );
        })()}
        {!showKeypad && activeInningsDeliveries.length > 0 && (() => {
          const recentFive = activeInningsDeliveries.slice(-5);
          return (
            <div className="ball-strip" style={{ justifyContent: 'flex-start', marginTop: '0.55rem' }} aria-label="Recent five deliveries">
              {recentFive.map((d, idx) => {
                const isLatest = idx === recentFive.length - 1;
                const label = d.control === 'RETIRED_HURT' ? 'RH'
                  : d.dismissalType && d.control === 'NO_BALL' ? 'NB+W'
                    : d.dismissalType && d.control === 'WIDE' ? 'WD+W'
                      : d.dismissalType ? 'W'
                        : d.control === 'WIDE' ? (d.runsExtra > 1 ? `WD+${d.runsExtra - 1}` : 'WD')
                          : d.control === 'NO_BALL' ? (d.runsBatter > 0 ? `NB+${d.runsBatter}` : 'NB')
                            : d.control === 'DOT' ? '•'
                              : String(d.runsBatter + d.runsExtra);
                const tone = d.dismissalType ? 'wicket' : (d.control === 'WIDE' || d.control === 'NO_BALL' || d.control === 'RETIRED_HURT') ? 'extra' : '';
                return (
                  <span
                    key={d.id}
                    className={tone ? `ball-chip ${tone}` : 'ball-chip'}
                    title={`Over ${d.overNumber}.${d.ballInOver}${isLatest ? ' (latest)' : ''}`}
                    style={isLatest ? { outline: '2px solid var(--gold, #fbbf24)', outlineOffset: '2px', fontWeight: 800 } : undefined}
                  >
                    {label}
                  </span>
                );
              })}
            </div>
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
        <Modal title="Super Over nominations" onClose={() => setShowSuperOver(false)} className="app-modal-plain">
          <div className="mc-modal-card warn">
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
        </Modal>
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
            <Modal title="Select incoming batter" dismissable={false} onClose={() => {}} className="app-modal-plain">
              <div className="mc-modal-card warn">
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
            </Modal>
          )}

          {needsNewBowler && !needsIncomingBatter && !needsOpeningPair && (
            <Modal title="Select next bowler" dismissable={false} onClose={() => {}} className="app-modal-plain">
              <div className="mc-modal-card">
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
            </Modal>
          )}

          {(needsOpeningPair || editingCrease) && (
            <Modal
              title="Opening crease setup"
              dismissable={!needsOpeningPair}
              busy={busy}
              onClose={() => { if (!needsOpeningPair) setEditingCrease(false); }}
              className="app-modal-plain"
            >
              <div className="mc-modal-card warn">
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
            </Modal>
          )}

          <div className="mc-keypad-section">
            <div className="mc-keypad-label" role="status">{sendingBall ? 'Saving delivery…' : 'Runs (1-tap)'}</div>
            <div className="mc-keypad mc-keypad-quick">
              {[1, 2, 3].map(n => (
                <button key={n} className="mc-key" aria-label={'Run ' + n}
                  onClick={() => void submitBall('RUNS', n)}
                  disabled={busy || blocked || match.repeatBowlerConfirmationNeeded || scoringLocked}>
                  {n}
                </button>
              ))}
            </div>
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
            <BallEntryModal
              pendingControl={pendingControl}
              busy={busy}
              isWicket={isWicket}
              isRetiredHurt={isRetiredHurt}
              isQuickRunControl={isQuickRunControl}
              freeHitPending={Boolean(match.freeHitPending)}
              extraWicket={extraWicket}
              setExtraWicket={setExtraWicket}
              dismissalType={dismissalType}
              setDismissalType={setDismissalType}
              dismissedWho={dismissedWho}
              setDismissedWho={setDismissedWho}
              fielder={fielder}
              setFielder={setFielder}
              runs={runs}
              setRuns={setRuns}
              showCustomRuns={showCustomRuns}
              setShowCustomRuns={setShowCustomRuns}
              effectiveStriker={effectiveStriker}
              effectiveNonStriker={effectiveNonStriker}
              playerName={playerName}
              fielderSelect={fielderSelect}
              onSubmitBall={(c, r, d, w, k) => void submitBall(c, r, d, w, k)}
              onConfirmBall={() => void confirmBall()}
              onClose={() => setPendingControl(null)}
            />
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

      {momPopupOpen && match.status === 'OFFICIAL' && match.topPerformer && (
        <ManOfTheMatchModal
          mom={match.topPerformer}
          matchTitle={currentFixture
            ? `${currentFixture.homeTeam?.name ?? currentFixture.homePlaceholder ?? 'TBD'} v ${currentFixture.awayTeam?.name ?? currentFixture.awayPlaceholder ?? 'TBD'}`
            : null}
          winnerName={currentFixture?.winnerTeam?.name ?? null}
          posterUrl={scope === 'organizer' && tid && matchId
            ? `/api/v1/tournaments/${tid}/exports/cards/matches/${matchId}/mom.png`
            : (scope === 'scorer' && scorerMe.data?.viewerCode && matchId
                ? `/api/v1/viewer/${encodeURIComponent(scorerMe.data.viewerCode)}/exports/cards/matches/${matchId}/mom.png`
                : null)}
          onClose={() => {
            if (matchId) markMomPopupDismissed(matchId);
            setMomPopupOpen(false);
          }}
        />
      )}

      <FieldingCard deliveries={deliveries.data ?? []} name={playerName} />
      {((match.battingCard?.length ?? 0) > 0 || (match.bowlingCard?.length ?? 0) > 0) && (() => {
        const allActive = (deliveries.data ?? []).filter((d) => !d.voided);
        const normalInnings = ['1', '2'].filter((inn) => allActive.some((d) => d.innings === inn));
        const defaultCardInn = normalInnings.includes(match.currentInnings ?? '')
          ? (match.currentInnings as string)
          : (normalInnings[normalInnings.length - 1] ?? match.currentInnings ?? '1');
        const selectedCardInn = scorecardInningsTab && normalInnings.includes(scorecardInningsTab)
          ? scorecardInningsTab
          : defaultCardInn;
        const distinctTeamIds = [...new Set([
          ...(match.battingCard ?? []).map((b) => b.teamId),
          ...(match.bowlingCard ?? []).map((b) => b.teamId),
          homeTeamObj?.teamId,
          awayTeamObj?.teamId,
        ].filter((id): id is string => Boolean(id)))];
        const selectedBattingTeamId = selectedCardInn === match.currentInnings && match.battingTeamId
          ? match.battingTeamId
          : (match.currentInnings && (match.currentInnings === '1' || match.currentInnings === '2') && match.battingTeamId
              ? distinctTeamIds.find((id) => id !== match.battingTeamId)
              : undefined);
        const cardBatters = selectedBattingTeamId && normalInnings.length > 1
          ? (match.battingCard ?? []).filter((b) => b.teamId === selectedBattingTeamId)
          : (match.battingCard ?? []);
        const cardBowlers = selectedBattingTeamId && normalInnings.length > 1
          ? (match.bowlingCard ?? []).filter((b) => b.teamId !== selectedBattingTeamId)
          : (match.bowlingCard ?? []);
        const cardDeliveries = allActive.filter((d) => d.innings === selectedCardInn);
        const cardRoster = selectedBattingTeamId
          ? rosterList.filter((p) => p.teamId === selectedBattingTeamId)
          : battingRoster;
        const extrasInfo = cardDeliveries.length > 0
          ? computeExtras(deliveries.data ?? [], selectedCardInn)
          : undefined;
        const fowInfo = cardDeliveries.length > 0
          ? computeFallOfWickets(deliveries.data ?? [], selectedCardInn, playerName)
          : [];
        const battedIds = new Set(cardBatters.map((b) => b.squadMemberId));
        const didNotBat = cardRoster
          .filter((p) => !battedIds.has(p.squadMemberId))
          .map((p) => p.name);
        const dismissalCreditByBatter = new Map<string, string>();
        for (const d of cardDeliveries) {
          if (d.dismissedSquadMemberId && d.control !== 'RETIRED_HURT') {
            const raw = dismissalCredit(d, playerName).replace(/^\s*·\s*/, '').trim();
            if (raw) dismissalCreditByBatter.set(d.dismissedSquadMemberId, raw);
          }
        }
        const cardRuns = cardDeliveries.reduce((acc, d) => acc + d.runsBatter + d.runsExtra, 0);
        const cardWkts = cardDeliveries.filter((d) => d.dismissedSquadMemberId && d.control !== 'RETIRED_HURT').length;
        const cardLegal = cardDeliveries.filter((d) => d.isLegal).length;
        const cardRr = cardLegal > 0 ? ((cardRuns * 6) / cardLegal).toFixed(2) : null;
        const totalInfo = cardDeliveries.length > 0
          ? {
              score: `${cardRuns}/${cardWkts}`,
              oversText: `${oversDisplay(cardLegal)} / ${match.oversLimit} ov`,
              runRate: cardRr,
            }
          : (match.score
              ? {
                  score: `${match.score.runs}/${match.score.wickets}`,
                  oversText: `${oversDisplay(match.score.legalBalls)} / ${match.oversLimit} ov`,
                  runRate: crr,
                }
              : undefined);
        return (
          <section className="card" aria-label="Match scorecard">
            <div className="row spread" style={{ marginBottom: showFullScorecard ? '0.65rem' : 0 }}>
              <h3 style={{ margin: 0 }}>Scorecard</h3>
              <button
                type="button"
                className="secondary sm"
                aria-expanded={showFullScorecard}
                onClick={() => setShowFullScorecard((v) => !v)}
              >
                {showFullScorecard ? 'Hide scorecard ▴' : 'Show scorecard ▾'}
              </button>
            </div>
            {showFullScorecard && (
              <div style={{ display: 'flex', flexDirection: 'column', gap: '0.85rem' }}>
                {normalInnings.length > 1 && (
                  <div className="mc-tab-bar" role="tablist" aria-label="Scorecard innings filter">
                    {normalInnings.map((inn) => (
                      <button
                        key={inn}
                        type="button"
                        role="tab"
                        aria-selected={selectedCardInn === inn}
                        className={`mc-tab-btn${selectedCardInn === inn ? ' active' : ''}`}
                        onClick={() => setScorecardInningsTab(inn)}
                      >
                        {inningsLabel(inn) ?? `Innings ${inn}`}
                      </button>
                    ))}
                  </div>
                )}
                {cardBatters.length > 0 && (
                  <BattingTable
                    rows={cardBatters}
                    extras={extrasInfo}
                    total={totalInfo}
                    didNotBat={didNotBat}
                    fallOfWickets={fowInfo}
                    dismissalCreditByBatter={dismissalCreditByBatter}
                  />
                )}
                {cardBowlers.length > 0 && <BowlingTable rows={cardBowlers} />}
              </div>
            )}
          </section>
        );
      })()}
      {match.currentInnings && (deliveries.data ?? []).some((d) => !d.voided) && (() => {
        const allOverInnings = [...new Set((deliveries.data ?? []).filter((d) => !d.voided).map((d) => d.innings))];
        const selectedOverInn = overInningsTab && allOverInnings.includes(overInningsTab)
          ? overInningsTab
          : (allOverInnings.includes(match.currentInnings) ? match.currentInnings : allOverInnings[allOverInnings.length - 1]);
        const oversForTab = computeOverSummaries(deliveries.data ?? [], selectedOverInn);
        if (oversForTab.length === 0) return null;
        return (
          <section className="card" aria-label="Over-by-over history">
            {allOverInnings.length > 1 && (
              <div className="mc-tab-bar" role="tablist" aria-label="Over-by-over innings filter" style={{ marginBottom: '0.65rem' }}>
                {allOverInnings.map((inn) => (
                  <button
                    key={inn}
                    type="button"
                    role="tab"
                    aria-selected={selectedOverInn === inn}
                    className={`mc-tab-btn${selectedOverInn === inn ? ' active' : ''}`}
                    onClick={() => setOverInningsTab(inn)}
                  >
                    {inningsLabel(inn) ?? `Innings ${inn}`}
                  </button>
                ))}
              </div>
            )}
            <OverHistoryPanel
              overs={oversForTab}
              nameOf={playerName}
              title={`Over-by-over · ${inningsLabel(selectedOverInn) ?? `Innings ${selectedOverInn}`}`}
            />
          </section>
        );
      })()}
      <BallHistoryList
        playerName={playerName}
        deliveries={deliveries.data ?? []}
        currentInnings={match.currentInnings}
        blocked={blocked}
        busy={busy}
        onProposeCorrection={proposeCorrection}
      />
    </div>
  );
}
