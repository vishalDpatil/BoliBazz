package com.bolibazz.scoring.rules;

import com.bolibazz.tournament.rules.Rules;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Bowler eligibility (BR-MAT-02/04/05a, C-69). Any lineup player may bowl (BR-MAT-02 - lineup membership
 * itself is checked elsewhere, not here); this class only enforces the no-consecutive-overs rule and the
 * repeat-bowler confirmation gate.
 */
public final class BowlerEligibility {

    private BowlerEligibility() {
    }

    /** False only when {@code bowlerId} bowled the immediately preceding over (BR-MAT-04). */
    public static boolean canBowl(UUID bowlerId, List<Ball> deliveries) {
        UUID lastBowler = OverHistory.lastOverBowler(deliveries);
        return lastBowler == null || !lastBowler.equals(bowlerId);
    }

    /**
     * Whether {@code bowlerId} may start a new over under the configured bowling pattern (BR-MAT-05/05b, C-76).
     * In {@code FRESH_EVERY_OVER}, each bowler may bowl at most 1 over; in {@code CUSTOM} (e.g. [2, 2, 1]),
     * no bowler may exceed the pattern's max quota and multi-over bowlers cannot exceed the pattern's slots.
     */
    public static boolean canBowlWithinPattern(
            UUID bowlerId, List<Ball> deliveries, Rules.BowlingPatternType patternType, List<Integer> customPattern) {
        if (bowlerId == null) {
            return true;
        }
        Map<UUID, Set<Integer>> oversByBowler = new HashMap<>();
        for (Ball b : deliveries) {
            if (!b.voided() && b.bowlerId() != null) {
                oversByBowler.computeIfAbsent(b.bowlerId(), k -> new HashSet<>()).add(b.overNumber());
            }
        }
        int nextCount = oversByBowler.getOrDefault(bowlerId, Set.of()).size() + 1;
        if (patternType != Rules.BowlingPatternType.CUSTOM || customPattern == null || customPattern.isEmpty()) {
            return nextCount <= 1;
        }
        int maxCap = customPattern.stream().mapToInt(Integer::intValue).max().orElse(1);
        if (nextCount > maxCap) {
            return false;
        }
        if (nextCount >= 2) {
            for (int k = 2; k <= nextCount; k++) {
                final int threshold = k;
                long allowedSlots = customPattern.stream().filter(cap -> cap >= threshold).count();
                long usedByOthers = oversByBowler.entrySet().stream()
                        .filter(e -> !e.getKey().equals(bowlerId) && e.getValue().size() >= threshold)
                        .count();
                if (usedByOthers + 1 > allowedSlots) {
                    return false;
                }
            }
        }
        return true;
    }

    /**
     * Whether the batting side must confirm, before this over, that a repeat bowler will be used (C-69,
     * BR-MAT-05a). Stays pure: the caller passes the team flagged at lineup time as needing a repeat bowler
     * (from {@code match.repeat_bowler_team_id}, module 4) rather than looking it up here. A shortfall of
     * exactly one bowler always falls on the pattern's last over, since every other over can still be covered
     * by a fresh bowler.
     */
    public static boolean repeatBowlerOverNeedsConfirmation(
            UUID repeatBowlerTeamId, UUID bowlingTeamId, int overNumber, List<Integer> pattern) {
        return repeatBowlerOverNeedsConfirmation(repeatBowlerTeamId, bowlingTeamId, overNumber,
                pattern == null ? 0 : pattern.size());
    }

    public static boolean repeatBowlerOverNeedsConfirmation(
            UUID repeatBowlerTeamId, UUID bowlingTeamId, int overNumber, int oversLimit) {
        if (repeatBowlerTeamId == null || !repeatBowlerTeamId.equals(bowlingTeamId)) {
            return false;
        }
        return oversLimit > 0 && overNumber == oversLimit;
    }
}
