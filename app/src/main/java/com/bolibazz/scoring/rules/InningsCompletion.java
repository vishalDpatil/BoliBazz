package com.bolibazz.scoring.rules;

import java.util.List;
import java.util.UUID;

/** Innings-completion and solo-last-batter rules (BR-MAT-08/09, BR-WDR-06). */
public final class InningsCompletion {

    private InningsCompletion() {
    }

    /**
     * True when the overs are complete, the target is reached, or enough batters are out (BR-MAT-08).
     * With the default last-batter rule the innings ends with one batter left (lineupSize - 1 wickets); with
     * "last batter plays alone" it ends only when every batter is out (lineupSize wickets).
     */
    public static boolean isInningsOver(
            List<Ball> deliveries, int oversLimit, Integer target, int lineupSize, boolean lastBatterPlaysAlone) {
        int legalBalls = 0;
        int wickets = 0;
        int runs = 0;
        for (Ball ball : deliveries) {
            if (ball.voided()) {
                continue;
            }
            if (ball.legal()) {
                legalBalls++;
            }
            if (ball.isWicket()) {
                wickets++;
            }
            runs += ball.totalRuns();
        }
        if (legalBalls >= oversLimit * 6) {
            return true;
        }
        if (target != null && runs >= target) {
            return true;
        }
        int wicketsToEnd = lastBatterPlaysAlone ? lineupSize : lineupSize - 1;
        return wickets >= wicketsToEnd;
    }

    /**
     * The batter who must be on strike for the next ball when a dismissal leaves only one batter available to
     * continue (BR-MAT-09): that sole survivor, regardless of who was on strike or how many runs were just
     * completed. Returns {@code null} when a new batter is still coming in (not a solo-last-batter situation).
     */
    public static UUID nextBatterOnStrike(
            UUID strikerId, UUID nonStrikerId, UUID dismissedBatterId, boolean soloBatterRemaining) {
        if (!soloBatterRemaining) {
            return null;
        }
        return dismissedBatterId.equals(strikerId) ? nonStrikerId : strikerId;
    }
}
