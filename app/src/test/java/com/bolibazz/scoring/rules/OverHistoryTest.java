package com.bolibazz.scoring.rules;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.UUID;
import org.testng.annotations.Test;

/** BR-SCO-12, BR-MAT-04. */
public class OverHistoryTest {

    private static final UUID RAVI = UUID.randomUUID();
    private static final UUID AMAN = UUID.randomUUID();

    private static Ball ball(int over, UUID bowler) {
        return new Ball(UUID.randomUUID(), "1", over, 1, over, bowler, UUID.randomUUID(), UUID.randomUUID(),
                Control.DOT, 0, 0, true, false, null, null, false, false);
    }

    @Test
    public void lastOverBowler_returnsBowlerOfTheHighestOverNumber() {
        List<Ball> balls = List.of(ball(1, RAVI), ball(1, RAVI), ball(2, AMAN));
        assertThat(OverHistory.lastOverBowler(balls)).isEqualTo(AMAN);
    }

    @Test
    public void lastOverBowler_ignoresVoidedBalls() {
        Ball voided = new Ball(UUID.randomUUID(), "1", 3, 1, 3, AMAN, UUID.randomUUID(), UUID.randomUUID(),
                Control.DOT, 0, 0, true, false, null, null, false, true);
        List<Ball> balls = List.of(ball(1, RAVI), ball(2, AMAN), voided);
        assertThat(OverHistory.lastOverBowler(balls)).isEqualTo(AMAN);
    }

    @Test
    public void lastOverBowler_emptyList_returnsNull() {
        assertThat(OverHistory.lastOverBowler(List.of())).isNull();
    }
}
