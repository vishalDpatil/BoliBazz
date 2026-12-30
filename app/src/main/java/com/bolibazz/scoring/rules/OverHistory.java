package com.bolibazz.scoring.rules;

import java.util.List;
import java.util.UUID;

/** Finds the most recent completed over's bowler, for the no-consecutive-overs check (BR-MAT-04). */
public final class OverHistory {

    private OverHistory() {
    }

    public static UUID lastOverBowler(List<Ball> deliveries) {
        int lastOver = -1;
        UUID bowler = null;
        for (Ball ball : deliveries) {
            if (ball.voided()) {
                continue;
            }
            if (ball.overNumber() >= lastOver) {
                lastOver = ball.overNumber();
                bowler = ball.bowlerId();
            }
        }
        return bowler;
    }
}
