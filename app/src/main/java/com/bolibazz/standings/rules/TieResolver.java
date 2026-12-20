package com.bolibazz.standings.rules;

/**
 * Tie-policy resolution (BR-MAT-10, BR-SO-04/05). {@code tiePolicy} is {@code "DEFAULT"} or
 * {@code "SUPER_OVER_FOR_EVERY_TIE"} (BR-MAT-10) and only changes LEAGUE behaviour: a knockout or playoff tie
 * always tries a Super Over first, regardless of the league tie policy. {@code stage} is
 * {@code "LEAGUE"}, {@code "PLAYOFF"} or {@code "KNOCKOUT"}.
 */
public final class TieResolver {

    private TieResolver() {
    }

    public static TieResolution resolve(String tiePolicy, String stage, boolean canPlayFurther) {
        return switch (stage) {
            case "LEAGUE" -> "SUPER_OVER_FOR_EVERY_TIE".equals(tiePolicy) && canPlayFurther
                    ? TieResolution.SUPER_OVER
                    : TieResolution.SHARED_POINT;
            case "PLAYOFF" -> canPlayFurther ? TieResolution.SUPER_OVER : TieResolution.HIGHER_SEED;
            case "KNOCKOUT" -> canPlayFurther ? TieResolution.SUPER_OVER : TieResolution.RANDOM_DRAW;
            default -> throw new IllegalArgumentException("Unknown stage: " + stage);
        };
    }
}
