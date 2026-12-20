package com.bolibazz.scoring.rules;

import com.bolibazz.standings.rules.TieResolution;
import com.bolibazz.standings.rules.TieResolver;
import com.bolibazz.tournament.rules.Rules;
import com.bolibazz.tournament.rules.Rules.BowlingPatternType;
import com.bolibazz.tournament.rules.Rules.TiePolicy;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

/**
 * Pure-Java normal-match result and tie-policy resolution once innings 2 finishes (BR-MAT-10, BR-SO-04/05).
 * No Spring or SQL.
 */
public final class MatchResultCalculator {

    private MatchResultCalculator() {
    }

    public record Outcome(String resultType, String tieResolution, UUID winnerTeamId, boolean needsSuperOver) {
    }

    /**
     * Resolves a completed two-innings match into a winner or tie outcome.
     * For a tie, delegates to {@link TieResolver} using the tournament's {@link TiePolicy} and match stage.
     */
    public static Outcome resolve(
            int innings1Runs, int innings2Runs, UUID firstBattingTeamId, UUID secondBattingTeamId,
            TiePolicy tiePolicy, String stage, boolean canPlayFurther) {
        if (innings2Runs > innings1Runs) {
            return new Outcome("NORMAL", null, secondBattingTeamId, false);
        }
        if (innings1Runs > innings2Runs) {
            return new Outcome("NORMAL", null, firstBattingTeamId, false);
        }
        String policy = tiePolicy == TiePolicy.SUPER_OVER_ALWAYS ? "SUPER_OVER_FOR_EVERY_TIE" : "DEFAULT";
        TieResolution resolution = TieResolver.resolve(policy, stage, canPlayFurther);
        return switch (resolution) {
            case SUPER_OVER -> new Outcome("SUPER_OVER", "SUPER_OVER", null, true);
            case SHARED_POINT -> new Outcome("SHARED_POINT", "SHARED_POINT", null, false);
            case HIGHER_SEED -> new Outcome("NORMAL", "HIGHER_SEED", null, false);
            case RANDOM_DRAW -> new Outcome("NORMAL", "RANDOM_DRAW", null, false);
        };
    }

    /** Effective per-over bowling pattern list for {@link BowlerEligibility#repeatBowlerOverNeedsConfirmation}. */
    public static List<Integer> bowlingPattern(Rules rules) {
        if (rules.bowlingPatternType() == BowlingPatternType.CUSTOM && rules.bowlingPattern() != null) {
            return rules.bowlingPattern();
        }
        int overs = rules.oversPerSide() == null ? 0 : rules.oversPerSide();
        return overs <= 0 ? List.of() : Collections.nCopies(overs, 1);
    }
}
