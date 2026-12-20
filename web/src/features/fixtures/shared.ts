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
