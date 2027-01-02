import type { DeliveryView } from '../../api';
import { oversDisplay } from './shared';

/** Builds a map of bowler squadMemberId -> set of overNumbers bowled in the innings. */
export function buildOversByBowler(activeInningsDeliveries: DeliveryView[]): Map<string, Set<number>> {
  const map = new Map<string, Set<number>>();
  for (const d of activeInningsDeliveries) {
    if (!d.bowlerSquadMemberId) continue;
    let set = map.get(d.bowlerSquadMemberId);
    if (!set) {
      set = new Set<number>();
      map.set(d.bowlerSquadMemberId, set);
    }
    set.add(d.overNumber);
  }
  return map;
}

/** Counts overs completed by a bowler (including current over once overJustCompleted is true). */
export function countBowlerOvers(
  oversByBowler: Map<string, Set<number>>,
  bowlerId: string,
  currentOverNumber: number,
  overJustCompleted: boolean,
): number {
  const s = oversByBowler.get(bowlerId);
  if (!s) return 0;
  return [...s].filter((ov) => overJustCompleted || ov < currentOverNumber).length;
}

/** Checks whether a bowler has overs remaining under the tournament's bowling pattern (C-76). */
export function canBowlUnderPattern(
  oversByBowler: Map<string, Set<number>>,
  bowlerId: string,
  currentOverNumber: number,
  overJustCompleted: boolean,
  patternType: string,
  customPattern: number[] | null | undefined,
): boolean {
  const nextCount = countBowlerOvers(oversByBowler, bowlerId, currentOverNumber, overJustCompleted) + 1;
  if (patternType !== 'CUSTOM' || !customPattern || customPattern.length === 0) {
    return nextCount <= 1;
  }
  const maxCap = Math.max(...customPattern);
  if (nextCount > maxCap) return false;
  if (nextCount >= 2) {
    for (let k = 2; k <= nextCount; k++) {
      const allowedSlots = customPattern.filter((cap) => cap >= k).length;
      const usedByOthers = [...oversByBowler.entries()]
        .filter(([otherId]) => otherId !== bowlerId
          && countBowlerOvers(oversByBowler, otherId, currentOverNumber, overJustCompleted) >= k)
        .length;
      if (usedByOthers + 1 > allowedSlots) return false;
    }
  }
  return true;
}

/** Compact "O.B-R-W" stat line for a bowler in the current innings. */
export function bowlerMiniStatForInnings(
  id: string | null | undefined,
  activeInningsDeliveries: DeliveryView[],
): string | null {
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

/** Visual tone class for the scoring keypad button. */
export function scoringKeyTone(control: string): string {
  if (control === 'FOUR') return 'run boundary';
  if (control === 'ONE' || control === 'TWO' || control === 'RUNS') return 'run';
  if (control === 'NO_BALL' || control === 'WIDE' || control === 'RETIRED_HURT') return 'extra';
  if (control === 'WICKET' || control === 'BOX_OUT') return 'wicket';
  return '';
}
