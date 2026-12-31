package com.bolibazz.scoring.rules;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.bolibazz.tournament.rules.Rules;
import com.bolibazz.tournament.rules.Rules.BowlingPatternType;
import com.bolibazz.tournament.rules.Rules.TiePolicy;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class ScoringRulesBranchCoverageTest {
    @Test
    void AC_SCO_19_catchCreditsBowlerOnOrdinaryLegalBallOnly() {
        var caught = DeliveryOutcome.derive(Control.WICKET, 0, "CAUGHT", false);
        assertThat(caught.legalBall()).isTrue();
        assertThat(caught.teamRuns()).isZero();
        assertThat(caught.wicketToBowler()).isTrue();
        assertThat(caught.wicketFalls()).isTrue();
        assertThatThrownBy(() -> DeliveryOutcome.derive(Control.WICKET, 0, "CAUGHT", true))
                .hasMessage("On a free hit, only a run-out is allowed.");
        assertThatThrownBy(() -> DeliveryOutcome.derive(Control.NO_BALL, 0, "CAUGHT", false))
                .hasMessage("A no-ball can only be dismissed by a run-out or a stumping.");
    }

    @Test
    void noBallSupportsAllTenCustomBoliBazzOutcomesIncludingStumping() {
        // 1. No run
        var nb0 = DeliveryOutcome.derive(Control.NO_BALL, 0, null, false);
        assertThat(nb0.legalBall()).isFalse();
        assertThat(nb0.teamRuns()).isEqualTo(1);
        assertThat(nb0.batterRuns()).isZero();
        assertThat(nb0.extraRuns()).isEqualTo(1);
        assertThat(nb0.freeHitNext()).isTrue();
        assertThat(nb0.wicketFalls()).isFalse();

        // 2-8. Additional runs (1D=1, 2D=2, 4 boundary=4, 1..4 running)
        for (int runs : List.of(1, 2, 3, 4)) {
            var nb = DeliveryOutcome.derive(Control.NO_BALL, runs, null, false);
            assertThat(nb.legalBall()).isFalse();
            assertThat(nb.teamRuns()).isEqualTo(1 + runs);
            assertThat(nb.batterRuns()).isEqualTo(runs);
            assertThat(nb.extraRuns()).isEqualTo(1);
            assertThat(nb.freeHitNext()).isTrue();
            assertThat(nb.strikeChanges()).isEqualTo(runs % 2 == 1);
            assertThat(nb.wicketFalls()).isFalse();
        }

        // 9. No + Run Out
        var nbRo = DeliveryOutcome.derive(Control.NO_BALL, 1, "RUN_OUT", false);
        assertThat(nbRo.legalBall()).isFalse();
        assertThat(nbRo.teamRuns()).isEqualTo(2);
        assertThat(nbRo.batterRuns()).isEqualTo(1);
        assertThat(nbRo.extraRuns()).isEqualTo(1);
        assertThat(nbRo.wicketFalls()).isTrue();
        assertThat(nbRo.wicketToBowler()).isFalse();
        assertThat(nbRo.freeHitNext()).isTrue();

        // 10. No + Stumping (custom BoliBazz rule)
        var nbSt = DeliveryOutcome.derive(Control.NO_BALL, 0, "STUMPED", false);
        assertThat(nbSt.legalBall()).isFalse();
        assertThat(nbSt.teamRuns()).isEqualTo(1);
        assertThat(nbSt.batterRuns()).isZero();
        assertThat(nbSt.extraRuns()).isEqualTo(1);
        assertThat(nbSt.strikeChanges()).isFalse();
        assertThat(nbSt.wicketFalls()).isTrue();
        assertThat(nbSt.wicketToBowler()).isTrue();
        assertThat(nbSt.freeHitNext()).isTrue();
    }


    private static final UUID B1 = UUID.fromString("00000000-0000-0000-0000-000000000001");
    private static final UUID B2 = UUID.fromString("00000000-0000-0000-0000-000000000002");
    private static final UUID B3 = UUID.fromString("00000000-0000-0000-0000-000000000003");
    private static final UUID BAT1 = UUID.fromString("00000000-0000-0000-0000-000000000011");
    private static final UUID BAT2 = UUID.fromString("00000000-0000-0000-0000-000000000012");
    private static final UUID TEAM1 = UUID.fromString("00000000-0000-0000-0000-000000000101");
    private static final UUID TEAM2 = UUID.fromString("00000000-0000-0000-0000-000000000102");

    private static Ball ball(int over, int ballInOver, int seq, UUID bowler, Control control,
                             int runsBatter, int runsExtra, boolean legal,
                             UUID dismissed, String dismissalType, boolean voided) {
        return new Ball(UUID.randomUUID(), "1", over, ballInOver, seq, bowler, BAT1, BAT2,
                control, runsBatter, runsExtra, legal, false, dismissed, dismissalType, false, voided);
    }

    @Test
    void bowlerEligibility_coversFreshCustomAndRepeatConfirmation() {
        assertThat(BowlerEligibility.canBowlWithinPattern(null, List.of(), BowlingPatternType.FRESH_EVERY_OVER, null))
                .isTrue();

        List<Ball> balls = List.of(
                ball(1, 1, 1, B1, Control.DOT, 0, 0, true, null, null, false),
                ball(1, 2, 2, null, Control.DOT, 0, 0, true, null, null, false),
                ball(2, 1, 3, B2, Control.DOT, 0, 0, true, null, null, true)
        );
        // FRESH_EVERY_OVER: B1 already bowled 1 over, B2's over was voided
        assertThat(BowlerEligibility.canBowlWithinPattern(B1, balls, BowlingPatternType.FRESH_EVERY_OVER, null))
                .isFalse();
        assertThat(BowlerEligibility.canBowlWithinPattern(B2, balls, BowlingPatternType.FRESH_EVERY_OVER, List.of()))
                .isTrue();
        assertThat(BowlerEligibility.canBowlWithinPattern(B1, balls, BowlingPatternType.CUSTOM, null))
                .isFalse();
        assertThat(BowlerEligibility.canBowlWithinPattern(B1, balls, BowlingPatternType.CUSTOM, List.of()))
                .isFalse();

        // CUSTOM [2, 1, 1]: only one bowler can bowl 2 overs
        List<Integer> pattern211 = List.of(2, 1, 1);
        List<Ball> customBalls = List.of(
                ball(1, 1, 1, B1, Control.DOT, 0, 0, true, null, null, false),
                ball(2, 1, 2, B2, Control.DOT, 0, 0, true, null, null, false),
                ball(3, 1, 3, B1, Control.DOT, 0, 0, true, null, null, false)
        );
        assertThat(BowlerEligibility.canBowlWithinPattern(B1, customBalls, BowlingPatternType.CUSTOM, pattern211))
                .isFalse(); // exceeds maxCap 2
        assertThat(BowlerEligibility.canBowlWithinPattern(B2, customBalls, BowlingPatternType.CUSTOM, pattern211))
                .isFalse(); // B1 already took the single 2-over slot
        assertThat(BowlerEligibility.canBowlWithinPattern(B3, customBalls, BowlingPatternType.CUSTOM, pattern211))
                .isTrue(); // B3's first over (nextCount = 1)

        // repeatBowlerOverNeedsConfirmation branches
        assertThat(BowlerEligibility.repeatBowlerOverNeedsConfirmation(null, TEAM1, 3, pattern211)).isFalse();
        assertThat(BowlerEligibility.repeatBowlerOverNeedsConfirmation(TEAM1, TEAM2, 3, pattern211)).isFalse();
        assertThat(BowlerEligibility.repeatBowlerOverNeedsConfirmation(TEAM1, TEAM1, 3, (List<Integer>) null)).isFalse();
        assertThat(BowlerEligibility.repeatBowlerOverNeedsConfirmation(TEAM1, TEAM1, 2, 3)).isFalse();
        assertThat(BowlerEligibility.repeatBowlerOverNeedsConfirmation(TEAM1, TEAM1, 3, 3)).isTrue();
    }

    @Test
    void deliveryOutcome_coversFourRetiredHurtAndValidationBranches() {
        DeliveryOutcome.Derived four = DeliveryOutcome.derive(Control.FOUR, null, null, false);
        assertThat(four.teamRuns()).isEqualTo(4);
        assertThat(four.batterRuns()).isEqualTo(4);
        assertThat(four.legalBall()).isTrue();

        DeliveryOutcome.Derived retired = DeliveryOutcome.derive(Control.RETIRED_HURT, null, null, true);
        assertThat(retired.legalBall()).isFalse();
        assertThat(retired.freeHitNext()).isTrue();

        assertThatThrownBy(() -> DeliveryOutcome.derive(Control.NO_BALL, 0, "BOWLED", false))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> DeliveryOutcome.derive(Control.WICKET, 0, null, false))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> DeliveryOutcome.derive(Control.WICKET, 0, "   ", false))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> DeliveryOutcome.derive(Control.WICKET, 0, "UNKNOWN", false))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> DeliveryOutcome.derive(Control.WICKET, 0, "BOWLED", true))
                .isInstanceOf(IllegalArgumentException.class);

        DeliveryOutcome.Derived runOutWicket = DeliveryOutcome.derive(Control.WICKET, 1, "RUN_OUT", true);
        assertThat(runOutWicket.strikeChanges()).isTrue();
        assertThat(runOutWicket.wicketToBowler()).isFalse();
    }

    @Test
    void matchResultCalculator_coversHigherSeedRandomDrawAndBowlingPatterns() {
        MatchResultCalculator.Outcome higherSeed = MatchResultCalculator.resolve(
                50, 50, TEAM1, TEAM2, TiePolicy.LEAGUE_POINT_KNOCKOUT_SUPER_OVER, "PLAYOFF", false);
        assertThat(higherSeed.tieResolution()).isEqualTo("HIGHER_SEED");
        assertThat(higherSeed.needsSuperOver()).isFalse();

        MatchResultCalculator.Outcome randomDraw = MatchResultCalculator.resolve(
                50, 50, TEAM1, TEAM2, TiePolicy.LEAGUE_POINT_KNOCKOUT_SUPER_OVER, "KNOCKOUT", false);
        assertThat(randomDraw.tieResolution()).isEqualTo("RANDOM_DRAW");

        Rules customRules = new Rules(
                Rules.Format.LEAGUE, 4, 6, 10000, 500, 50,
                1, 3, 1, 3, 1, 2,
                0, 0, 0,
                6, 3, BowlingPatternType.CUSTOM, List.of(2, 1),
                false, Rules.SoloRunCounting.ALL, true,
                TiePolicy.LEAGUE_POINT_KNOCKOUT_SUPER_OVER,
                2, 1, 1, 0,
                Rules.DEFAULT_TIE_BREAKERS,
                Rules.RoundRobin.SINGLE, Rules.PlayoffFormat.TOP4,
                0, Rules.Refund.FULL, Rules.Refund.NONE, Rules.Refund.FULL, false,
                1, 12, 1, 50, true);
        assertThat(MatchResultCalculator.bowlingPattern(customRules)).containsExactly(2, 1);

        Rules zeroOversRules = new Rules(
                Rules.Format.LEAGUE, 4, 6, 10000, 500, 50,
                1, 3, 1, 3, 1, 2,
                0, 0, 0,
                6, null, BowlingPatternType.FRESH_EVERY_OVER, null,
                false, Rules.SoloRunCounting.ALL, true,
                TiePolicy.LEAGUE_POINT_KNOCKOUT_SUPER_OVER,
                2, 1, 1, 0,
                Rules.DEFAULT_TIE_BREAKERS,
                Rules.RoundRobin.SINGLE, Rules.PlayoffFormat.TOP4,
                0, Rules.Refund.FULL, Rules.Refund.NONE, Rules.Refund.FULL, false,
                1, 12, 1, 50, true);
        assertThat(MatchResultCalculator.bowlingPattern(zeroOversRules)).isEmpty();
    }

    @Test
    void correctionImpact_andInnings_andOverHistory_andRunCounting_coverRemainingBranches() {
        // Voided balls in CorrectionImpact.classify & recalculate, and bowler illegal before vs at/after
        Ball b1 = new Ball(UUID.randomUUID(), "1", 1, 1, 1, B1, BAT1, BAT2, Control.DOT, 0, 0, true, false, null, null, false, false);
        Ball b2Voided = new Ball(UUID.randomUUID(), "1", 1, 2, 2, B1, BAT1, BAT2, Control.DOT, 0, 0, true, false, null, null, false, true);
        Ball b3 = new Ball(UUID.randomUUID(), "2", 2, 1, 3, B2, BAT1, BAT2, Control.ONE, 1, 0, true, false, null, null, false, false);
        Ball b3ChangedToRetired = new Ball(b3.id(), "1", 2, 1, 3, B2, BAT1, BAT2, Control.RETIRED_HURT, 0, 0, false, false, BAT1, null, false, false);
        assertThat(b3ChangedToRetired.isWicket()).isFalse();

        assertThat(CorrectionImpact.classify(List.of(b1, b2Voided, b3), b3ChangedToRetired, 5, null, 6, false))
                .isEqualTo(CorrectionImpact.Classification.NO_DOWNSTREAM_EFFECT);

        // Bowler illegal only when b.overNumber() >= corrected.overNumber()
        Ball b1Changed = new Ball(b1.id(), "1", 1, 1, 1, B2, BAT1, BAT2, Control.DOT, 0, 0, true, false, null, null, false, false);
        assertThat(CorrectionImpact.classify(List.of(b1, b3), b1Changed, 5, null, 6, false))
                .isEqualTo(CorrectionImpact.Classification.BOWLER_NOW_ILLEGAL);

        MatchFigures figs = CorrectionImpact.recalculate(List.of(b1, b2Voided, b3ChangedToRetired));
        assertThat(figs.runs()).isZero();
        assertThat(figs.wickets()).isZero();

        // InningsCompletion voided ball & nextBatterOnStrike
        assertThat(InningsCompletion.isInningsOver(List.of(b2Voided), 1, null, 2, false)).isFalse();
        assertThat(InningsCompletion.nextBatterOnStrike(BAT1, BAT2, BAT1, false)).isNull();
        assertThat(InningsCompletion.nextBatterOnStrike(BAT1, BAT2, BAT1, true)).isEqualTo(BAT2);
        assertThat(InningsCompletion.nextBatterOnStrike(BAT1, BAT2, BAT2, true)).isEqualTo(BAT1);

        // OverHistory with earlier overNumber after later overNumber in list
        assertThat(OverHistory.lastOverBowler(List.of(b3, b1))).isEqualTo(B2);

        // RunCounting.isCompletedRunControl
        assertThat(RunCounting.isCompletedRunControl(Control.RUNS)).isTrue();
        assertThat(RunCounting.isCompletedRunControl(Control.NO_BALL)).isTrue();
        assertThat(RunCounting.isCompletedRunControl(Control.WIDE)).isTrue();
        assertThat(RunCounting.isCompletedRunControl(Control.WICKET)).isTrue();
        assertThat(RunCounting.isCompletedRunControl(Control.DOT)).isFalse();
    }
}
