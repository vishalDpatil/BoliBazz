package com.bolibazz.scoring.rules;

import java.util.Map;
import java.util.UUID;

/** Recalculated per-innings figures (BR-SCO-17, C-14). Output of {@link CorrectionImpact#recalculate}. */
public record MatchFigures(
        int runs,
        int wickets,
        int legalBalls,
        Map<UUID, BatterFigures> batterFigures,
        Map<UUID, BowlerFigures> bowlerFigures,
        boolean freeHitPending
) {
    /** A wide isn't a ball faced; a no-ball is (BR-SCO-17). */
    public record BatterFigures(int runs, int ballsFaced) {
    }

    /** Wide/no-ball penalties and runs are charged to the bowler; run-outs aren't credited to the bowler. */
    public record BowlerFigures(int legalBalls, int runsConceded, int wickets, int dots) {
    }
}
