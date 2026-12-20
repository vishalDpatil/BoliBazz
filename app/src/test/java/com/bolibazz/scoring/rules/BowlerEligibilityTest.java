package com.bolibazz.scoring.rules;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.UUID;
import org.testng.annotations.Test;

/** AC-MAT-02, AC-MAT-03a, BR-MAT-02/04/05a, C-69. */
public class BowlerEligibilityTest {

    private static final UUID RAVI = UUID.randomUUID();
    private static final UUID AMAN = UUID.randomUUID();
    private static final UUID TEAM_A = UUID.randomUUID();
    private static final UUID TEAM_B = UUID.randomUUID();

    private static Ball ball(int over, UUID bowler) {
        return new Ball(UUID.randomUUID(), "1", over, 1, over, bowler, UUID.randomUUID(), UUID.randomUUID(),
                Control.DOT, 0, 0, true, false, null, null, false, false);
    }

    @Test
    public void AC_MAT_02_raviAmanRaviDev_isAccepted() {
        List<Ball> history = List.of(ball(1, RAVI), ball(2, AMAN));
        assertThat(BowlerEligibility.canBowl(RAVI, history)).isTrue();
    }

    @Test
    public void BR_MAT_04_raviRavi_isBlocked() {
        List<Ball> history = List.of(ball(1, RAVI));
        assertThat(BowlerEligibility.canBowl(RAVI, history)).isFalse();
    }

    @Test
    public void BR_MAT_04_firstOver_anyBowlerAccepted() {
        assertThat(BowlerEligibility.canBowl(RAVI, List.of())).isTrue();
    }

    @Test
    public void AC_MAT_03a_lastOverOfPattern_forFlaggedTeam_needsConfirmation() {
        List<Integer> pattern = List.of(2, 1, 1);
        assertThat(BowlerEligibility.repeatBowlerOverNeedsConfirmation(TEAM_A, TEAM_A, 3, pattern)).isTrue();
    }

    @Test
    public void notTheFlaggedTeam_neverNeedsConfirmation() {
        List<Integer> pattern = List.of(2, 1, 1);
        assertThat(BowlerEligibility.repeatBowlerOverNeedsConfirmation(TEAM_A, TEAM_B, 3, pattern)).isFalse();
    }

    @Test
    public void earlierOvers_ofTheFlaggedTeam_dontNeedConfirmation() {
        List<Integer> pattern = List.of(2, 1, 1);
        assertThat(BowlerEligibility.repeatBowlerOverNeedsConfirmation(TEAM_A, TEAM_A, 2, pattern)).isFalse();
    }

    @Test
    public void noTeamFlagged_neverNeedsConfirmation() {
        assertThat(BowlerEligibility.repeatBowlerOverNeedsConfirmation(null, TEAM_A, 3, List.of(2, 1, 1))).isFalse();
    }
}
