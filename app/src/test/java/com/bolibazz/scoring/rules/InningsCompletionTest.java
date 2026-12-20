package com.bolibazz.scoring.rules;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.testng.annotations.Test;

/** AC-MAT-05/07/08, BR-MAT-08/09, BR-WDR-06. */
public class InningsCompletionTest {

    private static Ball legalBall(int over, int ballInOver, int seq, int runs) {
        return new Ball(UUID.randomUUID(), "1", over, ballInOver, seq, UUID.randomUUID(), UUID.randomUUID(),
                UUID.randomUUID(), Control.ONE, runs, 0, true, false, null, null, false, false);
    }

    private static Ball wicketBall(int over, int ballInOver, int seq, UUID dismissed) {
        return new Ball(UUID.randomUUID(), "1", over, ballInOver, seq, UUID.randomUUID(), UUID.randomUUID(),
                UUID.randomUUID(), Control.WICKET, 0, 0, true, false, dismissed, "BOWLED", false, false);
    }

    @Test
    public void AC_MAT_05_defaultLastBatterRule_sixASide_closesAtFiveWickets() {
        List<Ball> balls = new ArrayList<>();
        for (int i = 0; i < 5; i++) {
            balls.add(wicketBall(1, 1, i, UUID.randomUUID()));
        }
        assertThat(InningsCompletion.isInningsOver(balls, 5, null, 6, false)).isTrue();
    }

    @Test
    public void AC_MAT_05_lastBatterPlaysAlone_sixASide_doesNotCloseAtFiveWickets() {
        List<Ball> balls = new ArrayList<>();
        for (int i = 0; i < 5; i++) {
            balls.add(wicketBall(1, 1, i, UUID.randomUUID()));
        }
        assertThat(InningsCompletion.isInningsOver(balls, 5, null, 6, true)).isFalse();
    }

    @Test
    public void AC_MAT_05_lastBatterPlaysAlone_closesAtSixWickets() {
        List<Ball> balls = new ArrayList<>();
        for (int i = 0; i < 6; i++) {
            balls.add(wicketBall(1, 1, i, UUID.randomUUID()));
        }
        assertThat(InningsCompletion.isInningsOver(balls, 5, null, 6, true)).isTrue();
    }

    @Test
    public void oversComplete_endsTheInnings() {
        List<Ball> balls = new ArrayList<>();
        for (int b = 1; b <= 30; b++) {
            balls.add(legalBall(((b - 1) / 6) + 1, ((b - 1) % 6) + 1, b, 0));
        }
        assertThat(InningsCompletion.isInningsOver(balls, 5, null, 6, false)).isTrue();
    }

    @Test
    public void targetReached_endsTheInnings() {
        List<Ball> balls = List.of(legalBall(1, 1, 1, 10), legalBall(1, 2, 2, 10));
        assertThat(InningsCompletion.isInningsOver(balls, 5, 20, 6, false)).isTrue();
    }

    @Test
    public void AC_MAT_07_soloBatter_alwaysStaysOnStrike() {
        UUID striker = UUID.randomUUID();
        UUID nonStriker = UUID.randomUUID();
        UUID result = InningsCompletion.nextBatterOnStrike(striker, nonStriker, nonStriker, true);
        assertThat(result).isEqualTo(striker);
    }

    @Test
    public void soloBatter_strikerWasDismissed_nonStrikerBecomesTheSoleSurvivor() {
        UUID striker = UUID.randomUUID();
        UUID nonStriker = UUID.randomUUID();
        UUID result = InningsCompletion.nextBatterOnStrike(striker, nonStriker, striker, true);
        assertThat(result).isEqualTo(nonStriker);
    }

    @Test
    public void notASoloBatterSituation_returnsNull() {
        UUID result = InningsCompletion.nextBatterOnStrike(
                UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), false);
        assertThat(result).isNull();
    }
}
