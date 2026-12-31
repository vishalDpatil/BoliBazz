package com.bolibazz.scoring.rules;

/**
 * Pure per-delivery outcome computation (BR-SCO-01 to 17, LLD v0.2 §B.2). {@code runs} means different things
 * per control: the fixed award for ONE/TWO, or physically completed running runs (already passed through
 * {@link RunCounting#scoredRuns} by the caller when pairs-only applies) for DOT/NO_BALL/WIDE/WICKET.
 * {@code dismissalType} is null unless this ball produced a wicket (e.g. "RUN_OUT", "STUMPED", "BOWLED").
 * Preview and save call this same method (AGENTS rule 4).
 */
public final class DeliveryOutcome {

    private DeliveryOutcome() {
    }

    public record Derived(
            boolean legalBall,
            int teamRuns,
            int batterRuns,
            int extraRuns,
            boolean strikeChanges,
            boolean wicketFalls,
            boolean wicketToBowler,
            boolean freeHitNext
    ) {
    }

    public static Derived derive(Control control, Integer runs, String dismissalType, boolean freeHitActive) {
        int r = runs == null ? 0 : runs;
        return switch (control) {
            case ONE -> new Derived(true, 1, 1, 0, false, false, false, false);
            case TWO -> new Derived(true, 2, 2, 0, false, false, false, false);
            case FOUR -> new Derived(true, 4, 4, 0, false, false, false, false);
            case DOT -> new Derived(true, 0, 0, 0, false, false, false, false);
            case BOX_OUT -> freeHitActive
                    // BR-SCO-07: direct hit out of the box on a free hit - not out, free hit used up.
                    ? new Derived(true, 0, 0, 0, false, false, false, false)
                    // BR-SCO-03: ordinary legal ball, wicket credited to the bowler.
                    : new Derived(true, 0, 0, 0, false, true, true, false);
            case NO_BALL -> {
                // BR-SCO-04/05 + custom BoliBazz rule: 1 penalty run always, 0 legal balls.
                // Both RUN_OUT and STUMPED are permitted on a no-ball.
                boolean wicket = dismissalType != null;
                if (wicket && !"RUN_OUT".equals(dismissalType) && !"STUMPED".equals(dismissalType)) {
                    throw new IllegalArgumentException("A no-ball can only be dismissed by a run-out or a stumping.");
                }
                boolean isStumped = "STUMPED".equals(dismissalType);
                int scored = isStumped ? 0 : r;
                yield new Derived(false, 1 + scored, scored, 1, !isStumped && scored % 2 == 1, wicket, isStumped, true);
            }
            case WIDE -> {
                // BR-SCO-08: 1 penalty run, 0 legal balls, completed runs added as wide extras.
                boolean wicket = dismissalType != null;
                if (wicket && !"STUMPED".equals(dismissalType) && !"RUN_OUT".equals(dismissalType)) {
                    throw new IllegalArgumentException("A wide can only be dismissed by a stumping or a run-out.");
                }
                if (freeHitActive && wicket && !"RUN_OUT".equals(dismissalType)) {
                    throw new IllegalArgumentException("A wide on a free hit can only be dismissed by a run-out.");
                }
                boolean isStumped = "STUMPED".equals(dismissalType);
                int running = isStumped ? 0 : r;
                // BR-SCO-06: a wide carries a pending free hit forward; it doesn't create a new one.
                yield new Derived(false, 1 + running, 0, 1 + running, running % 2 == 1, wicket, isStumped, freeHitActive);
            }
            // BR-SCO-02a: legal ball, striker gets the completed runs, odd runs change ends.
            case RUNS -> new Derived(true, r, r, 0, r % 2 == 1, false, false, false);
            case RETIRED_HURT -> new Derived(false, 0, 0, 0, false, false, false, freeHitActive);
            case WICKET -> {
                if (dismissalType == null || dismissalType.isBlank()) {
                    throw new IllegalArgumentException("Choose a valid dismissal type.");
                }
                if (!"BOWLED".equals(dismissalType) && !"STUMPED".equals(dismissalType)
                        && !"CAUGHT".equals(dismissalType) && !"RUN_OUT".equals(dismissalType) && !"BOX_OUT".equals(dismissalType)) {
                    throw new IllegalArgumentException("Choose a valid dismissal type (Bowled, Caught, Stumped, Run out, or Box out).");
                }
                if (freeHitActive && !"RUN_OUT".equals(dismissalType)) {
                    throw new IllegalArgumentException("On a free hit, only a run-out is allowed.");
                }
                boolean isRunOut = "RUN_OUT".equals(dismissalType);
                int scored = isRunOut ? r : 0;
                yield new Derived(true, scored, scored, 0, isRunOut && scored % 2 == 1, true, !isRunOut, false);
            }
        };
    }
}
