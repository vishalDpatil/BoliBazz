package com.bolibazz.scoring.rules;

import static org.assertj.core.api.Assertions.assertThat;

import com.bolibazz.scoring.rules.CorrectionImpact.Classification;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.testng.annotations.Test;

/** AC-COR-03/08/10, AC_COR_12/13/14 (C-70/C-71 classification scenarios, not yet in 05-acceptance-criteria.md). */
public class CorrectionImpactTest {

    private static final UUID BOWLER_A = UUID.randomUUID();
    private static final UUID BOWLER_B = UUID.randomUUID();
    private static final UUID STRIKER = UUID.randomUUID();
    private static final UUID NON_STRIKER = UUID.randomUUID();

    private static Ball legal(int seq, UUID bowler, Control control, int runsBatter, UUID dismissed, String dismissalType) {
        int over = ((seq - 1) / 6) + 1;
        int ballInOver = ((seq - 1) % 6) + 1;
        return new Ball(UUID.randomUUID(), "1", over, ballInOver, seq, bowler, STRIKER, NON_STRIKER, control,
                runsBatter, 0, true, false, dismissed, dismissalType, false, false);
    }

    private static Ball wide(int seq, UUID bowler, int runs, UUID dismissed, String dismissalType) {
        return new Ball(UUID.randomUUID(), "1", (seq / 10) + 1, 0, seq, bowler, STRIKER, NON_STRIKER, Control.WIDE,
                0, 1 + runs, false, false, dismissed, dismissalType, false, false);
    }

    /** A correction to {@code original}: same id/position, different outcome - as CorrectionImpact expects. */
    private static Ball corrected(Ball original, UUID bowler, Control control, int runsBatter, UUID dismissed, String dismissalType) {
        return new Ball(original.id(), original.innings(), original.overNumber(), original.ballInOver(),
                original.sequence(), bowler, original.strikerId(), original.nonStrikerId(), control, runsBatter, 0,
                true, false, dismissed, dismissalType, false, false);
    }

    @Test
    public void AC_COR_03_runsOnlyChange_noDownstreamEffect() {
        List<Ball> original = new ArrayList<>();
        for (int s = 1; s <= 20; s++) {
            original.add(legal(s, (((s - 1) / 6) % 2 == 0) ? BOWLER_A : BOWLER_B, Control.DOT, 0, null, null));
        }
        Ball toCorrect = original.get(9);
        Ball corrected = new Ball(toCorrect.id(), toCorrect.innings(), toCorrect.overNumber(), toCorrect.ballInOver(),
                toCorrect.sequence(), toCorrect.bowlerId(), toCorrect.strikerId(), toCorrect.nonStrikerId(),
                Control.TWO, 2, 0, true, false, null, null, false, false);

        Classification result = CorrectionImpact.classify(original, corrected, 5, null, 2, false);
        assertThat(result).isEqualTo(Classification.NO_DOWNSTREAM_EFFECT);
    }

    @Test
    public void AC_COR_08_wideRunOut_correctedCompletedRuns_noDownstreamEffect() {
        UUID sameer = NON_STRIKER;
        Ball originalWide = wide(1, BOWLER_A, 1, sameer, "RUN_OUT");
        List<Ball> original = List.of(originalWide);
        Ball fixed = new Ball(originalWide.id(), originalWide.innings(), originalWide.overNumber(),
                originalWide.ballInOver(), originalWide.sequence(), BOWLER_A, STRIKER, NON_STRIKER, Control.WIDE,
                0, 1, false, false, sameer, "RUN_OUT", false, false);

        Classification result = CorrectionImpact.classify(original, fixed, 5, null, 2, false);
        assertThat(result).isEqualTo(Classification.NO_DOWNSTREAM_EFFECT);
    }

    @Test
    public void AC_COR_10_removingAMistypedFinalWicket_restoresTheInnings() {
        // Six-a-side, default last-batter rule: closes at 5 wickets. Originally ends at 4.5 overs (ball 29)
        // on a mistyped 5th wicket; correcting that ball to not-out shows only 4 down, so the innings wasn't
        // really over and the last ball (4.6) still needs to be played.
        List<Ball> original = new ArrayList<>();
        for (int s = 1; s <= 24; s++) {
            original.add(legal(s, (((s - 1) / 6) % 2 == 0) ? BOWLER_A : BOWLER_B, Control.DOT, 0, null, null));
        }
        for (int s = 25; s <= 28; s++) {
            original.add(legal(s, BOWLER_A, Control.WICKET, 0, UUID.randomUUID(), "BOWLED"));
        }
        Ball mistypedWicket = legal(29, BOWLER_A, Control.WICKET, 0, UUID.randomUUID(), "BOWLED");
        original.add(mistypedWicket);

        Ball fixed = corrected(mistypedWicket, BOWLER_A, Control.DOT, 0, null, null);

        Classification result = CorrectionImpact.classify(original, fixed, 5, null, 6, false);
        assertThat(result).isEqualTo(Classification.INNINGS_RESTORED);
    }

    @Test
    public void AC_COR_12_earlierBallCorrectedToAWicket_laterRecordedBallsNowInvalid() {
        // C-70: lineup of 2 closes at 1 wicket (lineupSize - 1). Ball 10 was originally a dot; correcting it
        // to the first wicket means the innings should have ended right there - the 10 balls recorded after
        // it are now beyond the innings and must be voided.
        List<Ball> original = new ArrayList<>();
        for (int s = 1; s <= 20; s++) {
            original.add(legal(s, (((s - 1) / 6) % 2 == 0) ? BOWLER_A : BOWLER_B, Control.DOT, 0, null, null));
        }
        Ball toCorrect = original.get(9);
        Ball fixed = corrected(toCorrect, toCorrect.bowlerId(), Control.WICKET, 0, UUID.randomUUID(), "BOWLED");

        Classification result = CorrectionImpact.classify(original, fixed, 5, null, 2, false);
        assertThat(result).isEqualTo(Classification.LATER_BALLS_NOW_INVALID);
    }

    @Test
    public void AC_COR_13_bowlerCorrectionCreatesConsecutiveOvers_bowlerNowIllegal() {
        // Over 1 bowled by A, over 2 by B. Correcting over 2's first ball to bowler A makes it A -> A.
        List<Ball> original = new ArrayList<>();
        for (int s = 1; s <= 6; s++) {
            original.add(legal(s, BOWLER_A, Control.DOT, 0, null, null));
        }
        for (int s = 7; s <= 12; s++) {
            original.add(legal(s, BOWLER_B, Control.DOT, 0, null, null));
        }
        Ball toCorrect = original.get(6); // first ball of over 2
        Ball fixed = corrected(toCorrect, BOWLER_A, Control.DOT, 0, null, null);

        Classification result = CorrectionImpact.classify(original, fixed, 5, null, 2, false);
        assertThat(result).isEqualTo(Classification.BOWLER_NOW_ILLEGAL);
    }

    @Test
    public void AC_COR_14_innings1RestoredClassification_isReportedEvenWithInnings2Underway() {
        // The suspension of innings 2 downstream (C-71) is slice B's job; this pure engine just needs to
        // report INNINGS_RESTORED correctly for the innings-1 deliveries it was given.
        List<Ball> original = new ArrayList<>();
        for (int s = 1; s <= 24; s++) {
            original.add(legal(s, (((s - 1) / 6) % 2 == 0) ? BOWLER_A : BOWLER_B, Control.DOT, 0, null, null));
        }
        Ball mistypedWicket = legal(25, BOWLER_A, Control.WICKET, 0, UUID.randomUUID(), "BOWLED");
        original.add(mistypedWicket);
        Ball fixed = corrected(mistypedWicket, BOWLER_A, Control.DOT, 0, null, null);

        Classification result = CorrectionImpact.classify(original, fixed, 5, null, 2, false);
        assertThat(result).isEqualTo(Classification.INNINGS_RESTORED);
    }

    @Test
    public void recalculate_foldsRunsWicketsAndFiguresOverNonVoidedBallsInSequenceOrder() {
        List<Ball> balls = List.of(
                legal(2, BOWLER_A, Control.ONE, 1, null, null),
                legal(1, BOWLER_A, Control.TWO, 2, null, null),
                legal(3, BOWLER_A, Control.WICKET, 0, UUID.randomUUID(), "BOWLED"));

        MatchFigures figures = CorrectionImpact.recalculate(balls);
        assertThat(figures.runs()).isEqualTo(3);
        assertThat(figures.wickets()).isEqualTo(1);
        assertThat(figures.legalBalls()).isEqualTo(3);
        assertThat(figures.bowlerFigures().get(BOWLER_A).wickets()).isEqualTo(1);
    }

    @Test
    public void recalculate_ignoresVoidedBalls() {
        Ball counted = legal(1, BOWLER_A, Control.ONE, 1, null, null);
        Ball voided = new Ball(UUID.randomUUID(), "1", 1, 2, 2, BOWLER_A, STRIKER, NON_STRIKER, Control.TWO, 2, 0,
                true, false, null, null, false, true);

        MatchFigures figures = CorrectionImpact.recalculate(List.of(counted, voided));
        assertThat(figures.runs()).isEqualTo(1);
        assertThat(figures.legalBalls()).isEqualTo(1);
    }

    @Test
    public void recalculate_wideIsNotABallFaced_noBallIsABallFaced() {
        Ball wideBall = wide(1, BOWLER_A, 0, null, null);
        Ball noBall = new Ball(UUID.randomUUID(), "1", 1, 0, 2, BOWLER_A, STRIKER, NON_STRIKER, Control.NO_BALL,
                0, 1, false, false, null, null, false, false);

        MatchFigures figures = CorrectionImpact.recalculate(List.of(wideBall, noBall));
        assertThat(figures.batterFigures().get(STRIKER).ballsFaced()).isEqualTo(1);
    }
}
