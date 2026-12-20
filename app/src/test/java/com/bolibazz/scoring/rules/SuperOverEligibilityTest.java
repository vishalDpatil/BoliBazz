package com.bolibazz.scoring.rules;

import static org.assertj.core.api.Assertions.assertThat;

import com.bolibazz.scoring.rules.SuperOverEligibility.SuperOverRound;
import java.util.List;
import java.util.UUID;
import org.testng.annotations.Test;

/** AC-SO-04, BR-SO-03. */
public class SuperOverEligibilityTest {

    private static final UUID TEAM = UUID.randomUUID();
    private static final UUID BOWLER = UUID.randomUUID();
    private static final UUID BATTER = UUID.randomUUID();

    @Test
    public void AC_SO_04_previousSuperOverBowler_cannotBowlTheNext() {
        List<SuperOverRound> rounds = List.of(new SuperOverRound(1, TEAM, BOWLER, List.of()));
        assertThat(SuperOverEligibility.canBowl(BOWLER, rounds)).isFalse();
    }

    @Test
    public void newBowler_canBowl() {
        List<SuperOverRound> rounds = List.of(new SuperOverRound(1, TEAM, BOWLER, List.of()));
        assertThat(SuperOverEligibility.canBowl(UUID.randomUUID(), rounds)).isTrue();
    }

    @Test
    public void AC_SO_04_batterDismissedInAnyPreviousSuperOver_cannotBatAgain() {
        List<SuperOverRound> rounds = List.of(new SuperOverRound(1, TEAM, BOWLER, List.of(BATTER)));
        assertThat(SuperOverEligibility.canBat(BATTER, rounds)).isFalse();
    }

    @Test
    public void notDismissedBatter_canBat() {
        List<SuperOverRound> rounds = List.of(new SuperOverRound(1, TEAM, BOWLER, List.of(BATTER)));
        assertThat(SuperOverEligibility.canBat(UUID.randomUUID(), rounds)).isTrue();
    }

    @Test
    public void noPriorRounds_everyoneEligible() {
        assertThat(SuperOverEligibility.canBowl(BOWLER, List.of())).isTrue();
        assertThat(SuperOverEligibility.canBat(BATTER, List.of())).isTrue();
    }
}
