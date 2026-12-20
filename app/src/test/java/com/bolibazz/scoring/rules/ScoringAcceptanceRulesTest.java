package com.bolibazz.scoring.rules;

import static org.assertj.core.api.Assertions.assertThat;

import com.bolibazz.scoring.rules.DeliveryOutcome.Derived;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.testng.annotations.Test;

/** AC-SCO-14 / AC-SCO-15 / AC-MAT-04 pure-rule parts. */
public class ScoringAcceptanceRulesTest {

    private static final UUID RAVI = UUID.randomUUID();
    private static final UUID AMAN = UUID.randomUUID();

    private static Ball ball(int over, int ballInOver, UUID bowler) {
        return new Ball(UUID.randomUUID(), "1", over, ballInOver, (over - 1) * 6 + ballInOver, bowler, UUID.randomUUID(),
                UUID.randomUUID(), Control.DOT, 0, 0, true, false, null, null, false, false);
    }

    @Test
    public void AC_SCO_14_afterSixthLegalBall_sameBowlerIsBlockedAndAnotherIsAllowed() {
        List<Ball> over1 = new ArrayList<>();
        for (int b = 1; b <= 6; b++) {
            over1.add(ball(1, b, RAVI));
        }
        assertThat(BowlerEligibility.canBowl(RAVI, over1)).isFalse();
        assertThat(BowlerEligibility.canBowl(AMAN, over1)).isTrue();
    }

    @Test
    public void AC_SCO_15_noBallWithOneCompletedRun_teamGetsTwoBatterGetsOneAndBallDoesNotCount() {
        Derived d = DeliveryOutcome.derive(Control.NO_BALL, 1, null, false);
        assertThat(d.legalBall()).isFalse();
        assertThat(d.teamRuns()).isEqualTo(2);
        assertThat(d.batterRuns()).isEqualTo(1);
        assertThat(d.strikeChanges()).isTrue();
    }

    @Test
    public void AC_SCO_15_completedRunOnNonZoneBall_creditsStrikerCountsTheBallAndChangesEnds() {
        Derived d = DeliveryOutcome.derive(Control.RUNS, 1, null, false);
        assertThat(d.legalBall()).isTrue();
        assertThat(d.teamRuns()).isEqualTo(1);
        assertThat(d.batterRuns()).isEqualTo(1);
        assertThat(d.strikeChanges()).isTrue();
        assertThat(DeliveryOutcome.derive(Control.RUNS, 2, null, false).strikeChanges()).isFalse();
        // The 1D award itself never changes ends (BR-SCO-02).
        assertThat(DeliveryOutcome.derive(Control.ONE, null, null, false).strikeChanges()).isFalse();
    }
}
