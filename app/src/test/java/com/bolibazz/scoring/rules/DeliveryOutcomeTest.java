package com.bolibazz.scoring.rules;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.bolibazz.scoring.rules.DeliveryOutcome.Derived;
import org.testng.annotations.Test;

/** AC-SCO-01 to 16, BR-SCO-01 to 17. */
public class DeliveryOutcomeTest {

    @Test
    public void AC_SCO_02_oneRun_awardCausesNoStrikeChange() {
        Derived d = DeliveryOutcome.derive(Control.ONE, null, null, false);
        assertThat(d.legalBall()).isTrue();
        assertThat(d.teamRuns()).isEqualTo(1);
        assertThat(d.batterRuns()).isEqualTo(1);
        assertThat(d.strikeChanges()).isFalse();
        assertThat(d.wicketFalls()).isFalse();
    }

    @Test
    public void fourBoundary_legalBallFourRunsNoStrikeChange() {
        Derived d = DeliveryOutcome.derive(Control.FOUR, null, null, false);
        assertThat(d.legalBall()).isTrue();
        assertThat(d.teamRuns()).isEqualTo(4);
        assertThat(d.batterRuns()).isEqualTo(4);
        assertThat(d.strikeChanges()).isFalse();
        assertThat(d.wicketFalls()).isFalse();
    }

    @Test
    public void AC_SCO_16_dot_noRunsNoWicketNoStrikeChange() {
        Derived d = DeliveryOutcome.derive(Control.DOT, null, null, false);
        assertThat(d.legalBall()).isTrue();
        assertThat(d.teamRuns()).isZero();
        assertThat(d.wicketFalls()).isFalse();
        assertThat(d.strikeChanges()).isFalse();
    }

    @Test
    public void AC_SCO_03_boxOut_ordinaryBall_strikerOutWicketToBowler() {
        Derived d = DeliveryOutcome.derive(Control.BOX_OUT, null, null, false);
        assertThat(d.legalBall()).isTrue();
        assertThat(d.teamRuns()).isZero();
        assertThat(d.wicketFalls()).isTrue();
        assertThat(d.wicketToBowler()).isTrue();
    }

    @Test
    public void AC_SCO_06_boxOut_onFreeHit_notOutFreeHitUsedUp() {
        Derived d = DeliveryOutcome.derive(Control.BOX_OUT, null, null, true);
        assertThat(d.wicketFalls()).isFalse();
        assertThat(d.teamRuns()).isZero();
        assertThat(d.freeHitNext()).isFalse();
    }

    @Test
    public void AC_SCO_04_noBallPlus2D_threeTeamRunsZeroLegalBalls() {
        Derived d = DeliveryOutcome.derive(Control.NO_BALL, 2, null, false);
        assertThat(d.legalBall()).isFalse();
        assertThat(d.teamRuns()).isEqualTo(3);
        assertThat(d.batterRuns()).isEqualTo(2);
        assertThat(d.extraRuns()).isEqualTo(1);
        assertThat(d.freeHitNext()).isTrue();
    }

    @Test
    public void BR_SCO_05_noBallPlus1D_twoTeamRuns() {
        Derived d = DeliveryOutcome.derive(Control.NO_BALL, 1, null, false);
        assertThat(d.teamRuns()).isEqualTo(2);
    }

    @Test
    public void AC_SCO_13_noBall_directHitOutOfBox_strikerStaysIn() {
        Derived d = DeliveryOutcome.derive(Control.NO_BALL, 0, null, false);
        assertThat(d.wicketFalls()).isFalse();
        assertThat(d.teamRuns()).isEqualTo(1);
        assertThat(d.legalBall()).isFalse();
    }

    @Test
    public void BR_SCO_04_noBall_allowsRunOutAndCustomStumpingOnly() {
        Derived stumped = DeliveryOutcome.derive(Control.NO_BALL, 0, "STUMPED", false);
        assertThat(stumped.legalBall()).isFalse();
        assertThat(stumped.teamRuns()).isEqualTo(1);
        assertThat(stumped.batterRuns()).isZero();
        assertThat(stumped.extraRuns()).isEqualTo(1);
        assertThat(stumped.wicketFalls()).isTrue();
        assertThat(stumped.wicketToBowler()).isTrue();
        assertThat(stumped.freeHitNext()).isTrue();

        assertThatThrownBy(() -> DeliveryOutcome.derive(Control.NO_BALL, 0, "CAUGHT", false))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    public void AC_SCO_07_wide_oneDAndTwoDDisabled_oneCompletedRunAddsTwoChangesEnds() {
        Derived d = DeliveryOutcome.derive(Control.WIDE, 1, null, false);
        assertThat(d.legalBall()).isFalse();
        assertThat(d.teamRuns()).isEqualTo(2);
        assertThat(d.extraRuns()).isEqualTo(2);
        assertThat(d.batterRuns()).isZero();
        assertThat(d.strikeChanges()).isTrue();
    }

    @Test
    public void AC_SCO_08_wideStumped_strikerOutWicketToBowler() {
        Derived d = DeliveryOutcome.derive(Control.WIDE, 0, "STUMPED", false);
        assertThat(d.wicketFalls()).isTrue();
        assertThat(d.wicketToBowler()).isTrue();
        assertThat(d.teamRuns()).isEqualTo(1);
    }

    @Test
    public void AC_SCO_09_wideRunOut_penaltyPlusCompletedRunsNoBowlerCredit() {
        // BR-SCO-14 worked example: wide, 1 completed run, run-out attempting the second -> 2 team runs added.
        Derived d = DeliveryOutcome.derive(Control.WIDE, 1, "RUN_OUT", false);
        assertThat(d.teamRuns()).isEqualTo(2);
        assertThat(d.wicketFalls()).isTrue();
        assertThat(d.wicketToBowler()).isFalse();
    }

    @Test
    public void AC_SCO_10_wideOnFreeHit_onlyRunOutAllowed() {
        assertThatThrownBy(() -> DeliveryOutcome.derive(Control.WIDE, 0, "STUMPED", true))
                .isInstanceOf(IllegalArgumentException.class);
        Derived d = DeliveryOutcome.derive(Control.WIDE, 0, "RUN_OUT", true);
        assertThat(d.wicketFalls()).isTrue();
        assertThat(d.freeHitNext()).isTrue();
    }

    @Test
    public void AC_SCO_05_freeHit_wideCarriesItForward() {
        Derived d = DeliveryOutcome.derive(Control.WIDE, 0, null, true);
        assertThat(d.freeHitNext()).isTrue();
    }

    @Test
    public void RETIRED_HURT_notWicketNotLegalCarriesFreeHit() {
        Derived d = DeliveryOutcome.derive(Control.RETIRED_HURT, 0, "RETIRED_HURT", true);
        assertThat(d.legalBall()).isFalse();
        assertThat(d.teamRuns()).isZero();
        assertThat(d.batterRuns()).isZero();
        assertThat(d.extraRuns()).isZero();
        assertThat(d.wicketFalls()).isFalse();
        assertThat(d.wicketToBowler()).isFalse();
        assertThat(d.strikeChanges()).isFalse();
        assertThat(d.freeHitNext()).isTrue();
    }

    @Test
    public void CRICKET_RULES_bowledForcesZeroRunsAndRejectsFreeHit() {
        Derived bowled = DeliveryOutcome.derive(Control.WICKET, 2, "BOWLED", false);
        assertThat(bowled.teamRuns()).isZero();
        assertThat(bowled.batterRuns()).isZero();
        assertThat(bowled.wicketToBowler()).isTrue();
        assertThatThrownBy(() -> DeliveryOutcome.derive(Control.WICKET, 0, "BOWLED", true))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> DeliveryOutcome.derive(Control.WICKET, 0, "STUMPED", true))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> DeliveryOutcome.derive(Control.WICKET, 0, "BOX_OUT", true))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    public void CRICKET_RULES_wideRejectsBowledAndStumpedForcesZeroRunningRuns() {
        assertThatThrownBy(() -> DeliveryOutcome.derive(Control.WIDE, 0, "BOWLED", false))
                .isInstanceOf(IllegalArgumentException.class);
        Derived wideStumped = DeliveryOutcome.derive(Control.WIDE, 2, "STUMPED", false);
        assertThat(wideStumped.teamRuns()).isEqualTo(1);
        assertThat(wideStumped.extraRuns()).isEqualTo(1);
        assertThat(wideStumped.strikeChanges()).isFalse();
        assertThat(wideStumped.wicketToBowler()).isTrue();
    }

    @Test
    public void CRICKET_RULES_runOutOddRunsRotatesStrike() {
        Derived d = DeliveryOutcome.derive(Control.WICKET, 1, "RUN_OUT", true);
        assertThat(d.teamRuns()).isEqualTo(1);
        assertThat(d.strikeChanges()).isTrue();
        assertThat(d.wicketFalls()).isTrue();
        assertThat(d.wicketToBowler()).isFalse();
    }

    @Test
    public void BR_SCO_17_wicket_runOutNotCreditedToBowler() {
        Derived d = DeliveryOutcome.derive(Control.WICKET, 1, "RUN_OUT", false);
        assertThat(d.wicketFalls()).isTrue();
        assertThat(d.wicketToBowler()).isFalse();
        assertThat(d.batterRuns()).isEqualTo(1);
    }

    @Test
    public void BR_SCO_17_wicket_bowledCreditedToBowler() {
        Derived d = DeliveryOutcome.derive(Control.WICKET, 0, "BOWLED", false);
        assertThat(d.wicketToBowler()).isTrue();
    }
}
