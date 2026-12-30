/** Shared bits for the module-5 screens (S27-S30), LLD §B.6. */

export const CONTROL_LABEL: Record<string, string> = {
  DOT: 'Dot',
  ONE: '1D',
  TWO: '2D',
  FOUR: '4 Boundary',
  RUNS: 'Run (1-4)',
  WIDE: 'Wide',
  NO_BALL: 'No-ball',
  BOX_OUT: 'Box Out',
  WICKET: 'Wicket',
  RETIRED_HURT: 'Retire Hurt',
};

export const CONTROLS = ['DOT', 'ONE', 'TWO', 'FOUR', 'RUNS', 'WIDE', 'NO_BALL', 'BOX_OUT', 'WICKET', 'RETIRED_HURT'] as const;

export const DISMISSAL_LABEL: Record<string, string> = {
  BOWLED: 'Bowled', CAUGHT: 'Caught', BOX_OUT: 'Box out', RUN_OUT: 'Run out', STUMPED: 'Stumped', RETIRED_HURT: 'Retired hurt (not out)',
};

export const MATCH_STATUS_LABEL: Record<string, string> = {
  SCHEDULED: 'Scheduled', LINEUPS_SET: 'Lineups set', LIVE: 'Live', SUSPENDED: 'Suspended',
  INNINGS2_SUSPENDED: 'Innings 2 suspended (innings 1 under correction)', AWAITING_CONFIRMATION: 'Awaiting organizer confirmation',
  RETURNED: 'Returned for correction', OFFICIAL: 'Official', UNDER_CORRECTION: 'Under correction',
  SUPER_OVER: 'Super Over', WALKOVER: 'Walkover', ABANDONED_BOTH_ABSENT: 'Abandoned (both absent)',
};

export const CLASSIFICATION_LABEL: Record<string, string> = {
  NO_DOWNSTREAM_EFFECT: 'No effect on later balls', INNINGS_RESTORED: 'Innings restored',
  LATER_BALLS_NOW_INVALID: 'Later balls are now invalid', BOWLER_NOW_ILLEGAL: 'The over’s bowler is now illegal',
};

/** Matches ScoringViewService.nextOverNumber for the C-69 repeat-bowler confirmation prompt. */
export function nextOverNumber(
  deliveries: { overNumber: number; ballInOver: number; isLegal: boolean; voided?: boolean }[],
): number {
  const active = deliveries.filter((d) => !d.voided);
  if (active.length === 0) return 1;
  const last = active[active.length - 1];
  return last.isLegal && last.ballInOver >= 6 ? last.overNumber + 1 : last.overNumber;
}

export function inningsLabel(innings: string | null | undefined): string | null {
  if (!innings) return null;
  if (innings === '1') return 'Innings 1';
  if (innings === '2') return 'Innings 2';
  if (innings.startsWith('SO')) {
    const round = innings.match(/\d+/)?.[0] ?? '1';
    return innings.endsWith('B') ? `Super Over ${round} (2nd)` : `Super Over ${round} (1st)`;
  }
  return `Innings ${innings}`;
}

export function oversDisplay(legalBalls: number, ballsPerOver = 6): string {
  return `${Math.floor(legalBalls / ballsPerOver)}.${legalBalls % ballsPerOver}`;
}

export interface ChaseSummary {
  runsNeeded: number;
  ballsRemaining: number;
  rrr: string | null;
  reached: boolean;
  tied: boolean;
  text: string;
}

/** Cricbuzz-style 2nd-innings / Super Over chase equation. */
export function chaseSummary(
  target: number | null | undefined,
  score: { runs: number; legalBalls: number } | null | undefined,
  oversLimit: number | null | undefined,
  currentInnings?: string | null,
): ChaseSummary | null {
  if (target == null || !score) return null;
  const effectiveOvers = currentInnings?.startsWith('SO') ? 1 : (oversLimit ?? 0);
  const totalBalls = effectiveOvers > 0 ? effectiveOvers * 6 : 0;
  const ballsRemaining = Math.max(0, totalBalls - score.legalBalls);
  const runsNeeded = target - score.runs;

  if (runsNeeded <= 0) {
    return {
      runsNeeded: 0,
      ballsRemaining,
      rrr: null,
      reached: true,
      tied: false,
      text: 'Target reached!',
    };
  }
  const tied = runsNeeded === 1;
  const rrr = ballsRemaining > 0 ? ((runsNeeded * 6) / ballsRemaining).toFixed(2) : null;
  const runWord = runsNeeded === 1 ? 'run' : 'runs';
  const ballWord = ballsRemaining === 1 ? 'ball' : 'balls';
  const text = ballsRemaining > 0
    ? (tied
        ? `Scores level · Need 1 run in ${ballsRemaining} ${ballWord}`
        : `Need ${runsNeeded} ${runWord} in ${ballsRemaining} ${ballWord}`)
    : (tied ? 'Match tied (scores level)' : `Short by ${runsNeeded - 1} ${runsNeeded - 1 === 1 ? 'run' : 'runs'}`);

  return { runsNeeded, ballsRemaining, rrr, reached: false, tied, text };
}
