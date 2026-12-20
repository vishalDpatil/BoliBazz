package com.bolibazz.scoring.rules;

/**
 * Pairs-only run counting (BR-MAT-09, C-25). Applies only to physically completed running runs (including on
 * wides and no-balls); the caller never applies this to 1D/2D awards or penalty runs, which always count in
 * full - this method just rounds a completed-run count down to the nearest even number when pairs-only is on.
 */
public final class RunCounting {

    private RunCounting() {
    }

    public static int scoredRuns(int completedRuns, boolean pairsOnly) {
        return pairsOnly ? completedRuns - (completedRuns % 2) : completedRuns;
    }

    public static boolean isCompletedRunControl(Control control) {
        return control == Control.RUNS || control == Control.NO_BALL || control == Control.WIDE
                || control == Control.WICKET;
    }
}
