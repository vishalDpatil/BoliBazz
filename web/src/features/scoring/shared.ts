/** Shared bits for the module-5 screens (S27-S30), LLD §B.6. */

export const CONTROL_LABEL: Record<string, string> = {
  ONE: '1D', TWO: '2D', DOT: 'Dot', BOX_OUT: 'Box Out', NO_BALL: 'No-ball', WIDE: 'Wide', WICKET: 'Wicket',
  RUNS: 'Runs (no zone)',
};

export const CONTROLS = ['ONE', 'TWO', 'DOT', 'BOX_OUT', 'NO_BALL', 'WIDE', 'WICKET', 'RUNS'] as const;

export const DISMISSAL_LABEL: Record<string, string> = {
  BOX_OUT: 'Box out', RUN_OUT: 'Run out', STUMPED_WIDE: 'Stumped (off a wide)',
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
