package com.bolibazz.scoring.rules;

import java.util.List;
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
     * Whether the batting side must confirm, before this over, that a repeat bowler will be used (C-69,
     * BR-MAT-05a). Stays pure: the caller passes the team flagged at lineup time as needing a repeat bowler
     * (from {@code match.repeat_bowler_team_id}, module 4) rather than looking it up here. A shortfall of
     * exactly one bowler always falls on the pattern's last over, since every other over can still be covered
     * by a fresh bowler.
     */
    public static boolean repeatBowlerOverNeedsConfirmation(
            UUID repeatBowlerTeamId, UUID bowlingTeamId, int overNumber, List<Integer> pattern) {
        if (repeatBowlerTeamId == null || !repeatBowlerTeamId.equals(bowlingTeamId)) {
            return false;
        }
        return overNumber == pattern.size();
    }
}
