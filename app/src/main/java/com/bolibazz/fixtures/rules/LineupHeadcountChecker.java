package com.bolibazz.fixtures.rules;

/**
 * Headcount rules for a lineup (BR-WDR-05/07, AC-MAT-01, AC-WDR-04/05/07, LLD §B.3): full playing side when
 * enough players are available; one short accepted only when short by exactly one; anything short of that is
 * a walkover (the team is too depleted to field a side).
 */
public final class LineupHeadcountChecker {

    private LineupHeadcountChecker() {
    }

    public enum Outcome { FULL_SIDE, ONE_SHORT, WALKOVER_REQUIRED }

    public record Result(Outcome outcome, int requiredSize, String reason) {
        public boolean walkoverRequired() {
            return outcome == Outcome.WALKOVER_REQUIRED;
        }
    }

    public static Result check(int available, int required) {
        if (available >= required) {
            return new Result(Outcome.FULL_SIDE, required, null);
        }
        if (available == required - 1) {
            return new Result(Outcome.ONE_SHORT, available, null);
        }
        return new Result(Outcome.WALKOVER_REQUIRED, available,
                "This team has " + available + " available; a walkover is required.");
    }
}
