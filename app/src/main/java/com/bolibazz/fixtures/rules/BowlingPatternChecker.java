package com.bolibazz.fixtures.rules;

import com.bolibazz.tournament.rules.Rules.BowlingPatternType;
import java.util.List;

/**
 * Bowling-pattern feasibility at lineup submission (BR-MAT-05, new BR-MAT-05a / C-69, LLD §B.3, P-54). A pure
 * function of lineup size and the tournament's pattern fields - no SQL. Preview and save call the same
 * method (AGENTS rule 4).
 */
public final class BowlingPatternChecker {

    private BowlingPatternChecker() {
    }

    public enum Outcome { FEASIBLE, FEASIBLE_NEEDS_REPEAT_BOWLER, REJECTED }

    public record Result(Outcome outcome, String reason) {
        public boolean blocked() {
            return outcome == Outcome.REJECTED;
        }

        public boolean needsRepeatBowler() {
            return outcome == Outcome.FEASIBLE_NEEDS_REPEAT_BOWLER;
        }
    }

    public static Result check(int lineupSize, int oversPerSide, BowlingPatternType patternType, List<Integer> customPattern) {
        int required = patternType == BowlingPatternType.FRESH_EVERY_OVER ? oversPerSide : customPattern.size();
        if (lineupSize >= required) {
            return new Result(Outcome.FEASIBLE, null);
        }
        if (lineupSize == required - 1) {
            return new Result(Outcome.FEASIBLE_NEEDS_REPEAT_BOWLER, null);
        }
        return new Result(Outcome.REJECTED,
                lineupSize + " players can't bowl " + oversPerSide + " fresh-bowler overs.");
    }
}
