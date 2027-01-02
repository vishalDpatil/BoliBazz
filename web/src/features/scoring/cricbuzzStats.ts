import type { DeliveryView } from '../../api';
import { oversDisplay } from './shared';

export interface ExtrasBreakdown {
  total: number;
  wides: number;
  noBalls: number;
  label: string;
}

export interface FallOfWicket {
  wicketNumber: number;
  score: number;
  overText: string;
  batterId: string;
  batterName: string;
}

export interface PartnershipSummary {
  runs: number;
  balls: number;
  lastWicket: FallOfWicket | null;
}

export interface OverBallChip {
  label: string;
  tone: 'wicket' | 'extra' | 'boundary' | '';
}

export interface OverSummary {
  overNumber: number;
  runs: number;
  wickets: number;
  legalBalls: number;
  chips: string[];
  chipMeta: OverBallChip[];
  bowlerId?: string | null;
  batterIds?: string[];
  totalRunsAfter: number;
  totalWicketsAfter: number;
}

export function formatDeliveryOver(d: Pick<DeliveryView, 'overNumber' | 'ballInOver'>): string {
  return `${Math.max(0, d.overNumber - 1)}.${d.ballInOver}`;
}

export function deliveryChipLabel(d: Pick<DeliveryView, 'control' | 'dismissalType' | 'runsBatter' | 'runsExtra'>): string {
  if (d.control === 'RETIRED_HURT') return 'RH';
  if (d.dismissalType && d.control === 'NO_BALL') return 'NB+W';
  if (d.dismissalType && d.control === 'WIDE') return 'WD+W';
  if (d.dismissalType) return 'W';
  if (d.control === 'WIDE') return d.runsExtra > 1 ? `WD+${d.runsExtra - 1}` : 'WD';
  if (d.control === 'NO_BALL') return d.runsBatter > 0 ? `NB+${d.runsBatter}` : 'NB';
  if (d.control === 'DOT') return '•';
  return String(d.runsBatter + d.runsExtra);
}

export function deliveryChipTone(
  d: Pick<DeliveryView, 'control' | 'dismissalType'> & { runsBatter?: number },
): OverBallChip['tone'] {
  if (d.control === 'RETIRED_HURT') return 'extra';
  if (d.dismissalType) return 'wicket';
  if (d.control === 'WIDE' || d.control === 'NO_BALL') return 'extra';
  if ((d.runsBatter ?? 0) >= 4) return 'boundary';
  return '';
}

export function deliveryCommentary(d: DeliveryView): string {
  if (d.control === 'RETIRED_HURT') return 'Retired hurt (not out, no legal ball)';
  const total = d.runsBatter + d.runsExtra;
  if (d.control === 'WIDE') {
    const running = Math.max(0, d.runsExtra - 1);
    const extraPart = running > 0 ? ` + ${running} run${running === 1 ? '' : 's'}` : '';
    const wkt = d.dismissalType === 'STUMPED' ? ' · STUMPED!' : d.dismissalType === 'RUN_OUT' ? ' · RUN OUT!' : '';
    return `Wide${extraPart} (${total} total)${wkt}`;
  }
  if (d.control === 'NO_BALL') {
    const extraPart = d.runsBatter > 0 ? ` + ${d.runsBatter} run${d.runsBatter === 1 ? '' : 's'}${d.runsBatter % 2 === 1 ? ' (swap)' : ''}` : '';
    const wkt = d.dismissalType === 'RUN_OUT' ? ' · RUN OUT!' : '';
    return `No-ball${extraPart} · Free hit next${wkt}`;
  }
  if (d.control === 'BOX_OUT') {
    return d.dismissalType ? 'Box out! Wicket to bowler' : 'Direct hit on free hit — NOT OUT';
  }
  if (d.control === 'WICKET') {
    const kind = d.dismissalType === 'BOWLED' ? 'Bowled!' : d.dismissalType === 'BOX_OUT' ? 'Box out!' : d.dismissalType === 'RUN_OUT' ? 'Run out!' : d.dismissalType === 'STUMPED' ? 'Stumped!' : 'Wicket!';
    return total > 0 ? `${kind} (${total} run${total === 1 ? '' : 's'} completed)` : kind;
  }
  if (d.control === 'ONE') return '1D · 1 run, no strike change';
  if (d.control === 'TWO') return '2D · 2 runs, no strike change';
  if (d.control === 'FOUR') return '4 Boundary · 4 runs, no strike change';
  if (d.control === 'DOT') return 'Dot ball · no run';
  if (d.control === 'RUNS') {
    if (total === 4) return '4 runs (running between wickets) · no strike change';
    return `${total} run${total === 1 ? '' : 's'} · ${total % 2 === 1 ? 'strike rotated' : 'no strike change'}`;
  }
  return `${d.control} · ${total} run${total === 1 ? '' : 's'}`;
}

export function activeForInnings(deliveries: DeliveryView[], innings: string): DeliveryView[] {
  return deliveries
    .filter((d) => !d.voided && d.innings === innings)
    .sort((a, b) => a.sequence - b.sequence);
}

export function computeExtras(deliveries: DeliveryView[], innings: string): ExtrasBreakdown {
  let wides = 0;
  let noBalls = 0;
  let total = 0;
  for (const d of activeForInnings(deliveries, innings)) {
    total += d.runsExtra;
    if (d.control === 'WIDE') wides += d.runsExtra;
    else if (d.control === 'NO_BALL') noBalls += d.runsExtra;
  }
  const parts: string[] = [];
  if (wides > 0) parts.push(`w ${wides}`);
  if (noBalls > 0) parts.push(`nb ${noBalls}`);
  return {
    total,
    wides,
    noBalls,
    label: parts.length > 0 ? `${total} (${parts.join(', ')})` : String(total),
  };
}

export function computeFallOfWickets(
  deliveries: DeliveryView[],
  innings: string,
  nameOf: (id: string | null | undefined) => string,
): FallOfWicket[] {
  const out: FallOfWicket[] = [];
  let score = 0;
  let legal = 0;
  for (const d of activeForInnings(deliveries, innings)) {
    score += d.runsBatter + d.runsExtra;
    if (d.isLegal) legal += 1;
    if (d.dismissedSquadMemberId && d.control !== 'RETIRED_HURT') {
      out.push({
        wicketNumber: out.length + 1,
        score,
        overText: oversDisplay(legal),
        batterId: d.dismissedSquadMemberId,
        batterName: nameOf(d.dismissedSquadMemberId),
      });
    }
  }
  return out;
}

export function computePartnership(
  deliveries: DeliveryView[],
  innings: string,
  nameOf: (id: string | null | undefined) => string,
): PartnershipSummary {
  const rows = activeForInnings(deliveries, innings);
  const fow = computeFallOfWickets(deliveries, innings, nameOf);
  let runs = 0;
  let balls = 0;
  for (let i = rows.length - 1; i >= 0; i--) {
    const d = rows[i];
    if (d.dismissedSquadMemberId) break;
    runs += d.runsBatter + d.runsExtra;
    if (d.isLegal) balls += 1;
  }
  return {
    runs,
    balls,
    lastWicket: fow.length > 0 ? fow[fow.length - 1] : null,
  };
}

export function computeOverSummaries(deliveries: DeliveryView[], innings: string): OverSummary[] {
  const byOver = new Map<number, OverSummary>();
  let runningRuns = 0;
  let runningWickets = 0;
  for (const d of activeForInnings(deliveries, innings)) {
    const ballRuns = d.runsBatter + d.runsExtra;
    const isWkt = Boolean(d.dismissedSquadMemberId) && d.control !== 'RETIRED_HURT';
    runningRuns += ballRuns;
    if (isWkt) runningWickets += 1;

    let s = byOver.get(d.overNumber);
    if (!s) {
      s = {
        overNumber: d.overNumber,
        runs: 0,
        wickets: 0,
        legalBalls: 0,
        chips: [],
        chipMeta: [],
        bowlerId: d.bowlerSquadMemberId ?? null,
        batterIds: [],
        totalRunsAfter: runningRuns,
        totalWicketsAfter: runningWickets,
      };
      byOver.set(d.overNumber, s);
    }
    s.runs += ballRuns;
    if (isWkt) s.wickets += 1;
    if (d.isLegal) s.legalBalls += 1;
    if (!s.bowlerId && d.bowlerSquadMemberId) s.bowlerId = d.bowlerSquadMemberId;
    if (d.strikerSquadMemberId && s.batterIds && !s.batterIds.includes(d.strikerSquadMemberId)) {
      s.batterIds.push(d.strikerSquadMemberId);
    }
    s.totalRunsAfter = runningRuns;
    s.totalWicketsAfter = runningWickets;

    const label = deliveryChipLabel(d);
    s.chips.push(label);
    const tone = deliveryChipTone(d);
    s.chipMeta.push({ label, tone });
  }
  return [...byOver.values()].sort((a, b) => a.overNumber - b.overNumber);
}

export function computeResultBanner(params: {
  deliveries: DeliveryView[];
  inn1TeamName?: string | null;
  inn2TeamName?: string | null;
  oversLimit?: number | null;
  playingSide?: number | null;
  status?: string | null;
}): string | null {
  const { deliveries, inn1TeamName, inn2TeamName, oversLimit, playingSide, status } = params;
  const inn1 = activeForInnings(deliveries, '1');
  const inn2 = activeForInnings(deliveries, '2');
  if (inn1.length === 0 || inn2.length === 0) return null;

  const inn1Runs = inn1.reduce((acc, d) => acc + d.runsBatter + d.runsExtra, 0);
  const inn2Runs = inn2.reduce((acc, d) => acc + d.runsBatter + d.runsExtra, 0);
  const inn2Wkts = inn2.filter((d) => d.dismissedSquadMemberId && d.control !== 'RETIRED_HURT').length;
  const inn2Legal = inn2.filter((d) => d.isLegal).length;
  const totalBalls = (oversLimit ?? 0) * 6;
  const ballsLeft = Math.max(0, totalBalls - inn2Legal);
  const wktsLeft = playingSide && playingSide > inn2Wkts ? playingSide - inn2Wkts : null;

  const t1 = inn1TeamName || '1st batting team';
  const t2 = inn2TeamName || 'Chasing team';

  if (inn2Runs > inn1Runs) {
    const wktPart = wktsLeft != null ? ` by ${wktsLeft} wicket${wktsLeft === 1 ? '' : 's'}` : '';
    const ballPart = ballsLeft > 0 ? ` (${ballsLeft} ball${ballsLeft === 1 ? '' : 's'} left)` : '';
    return `${t2} won${wktPart}${ballPart}`;
  }

  const finished = status === 'OFFICIAL' || status === 'AWAITING_CONFIRMATION' || status === 'RETURNED'
    || (totalBalls > 0 && inn2Legal >= totalBalls)
    || (playingSide != null && playingSide > 0 && inn2Wkts >= playingSide);
  if (!finished) return null;

  if (inn1Runs > inn2Runs) {
    const margin = inn1Runs - inn2Runs;
    return `${t1} won by ${margin} run${margin === 1 ? '' : 's'}`;
  }
  const hasSuperOver = status === 'SUPER_OVER'
    || deliveries.some((d) => !d.voided && d.innings.startsWith('SO'));
  if (hasSuperOver) {
    return status === 'OFFICIAL' ? 'Decided by Super Over' : 'Match tied · Super Over';
  }
  return 'Match tied';
}
