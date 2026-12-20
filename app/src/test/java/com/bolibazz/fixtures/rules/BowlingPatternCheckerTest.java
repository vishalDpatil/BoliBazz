package com.bolibazz.fixtures.rules;

import static org.assertj.core.api.Assertions.assertThat;

import com.bolibazz.fixtures.rules.BowlingPatternChecker.Outcome;
import com.bolibazz.fixtures.rules.BowlingPatternChecker.Result;
import com.bolibazz.tournament.rules.Rules.BowlingPatternType;
import java.util.List;
import org.testng.annotations.Test;

/** AC_MAT_03/03a, C-69 (BR-MAT-05/05a), P-54. */
public class BowlingPatternCheckerTest {

    @Test
    public void eightPlayers_eightFreshOvers_isFeasible() {
        Result r = BowlingPatternChecker.check(8, 8, BowlingPatternType.FRESH_EVERY_OVER, null);
        assertThat(r.outcome()).isEqualTo(Outcome.FEASIBLE);
    }

    @Test
    public void AC_MAT_03a_sevenPlayers_eightFreshOvers_feasibleButNeedsARepeatBowler() {
        Result r = BowlingPatternChecker.check(7, 8, BowlingPatternType.FRESH_EVERY_OVER, null);
        assertThat(r.outcome()).isEqualTo(Outcome.FEASIBLE_NEEDS_REPEAT_BOWLER);
        assertThat(r.needsRepeatBowler()).isTrue();
    }

    @Test
    public void AC_MAT_03_sixPlayers_eightFreshOvers_isRejected() {
        Result r = BowlingPatternChecker.check(6, 8, BowlingPatternType.FRESH_EVERY_OVER, null);
        assertThat(r.blocked()).isTrue();
        assertThat(r.reason()).isEqualTo("6 players can't bowl 8 fresh-bowler overs.");
    }

    @Test
    public void customPattern_fourPlayers_threeDistinctBowlersNeeded_isFeasible() {
        Result r = BowlingPatternChecker.check(4, 4, BowlingPatternType.CUSTOM, List.of(2, 1, 1));
        assertThat(r.outcome()).isEqualTo(Outcome.FEASIBLE);
    }

    // Deviation from the LLD's prose (which claims 2 players here is "two short, not one" and REJECTED):
    // the LLD's own pseudocode (required = customPattern.size() = 3) makes 2 players exactly one short of
    // 3 distinct bowlers, i.e. FEASIBLE_NEEDS_REPEAT_BOWLER, not REJECTED. Implemented per the pseudocode,
    // since that's the literal spec; flagged in the module 4 report as a genuine LLD self-contradiction.
    @Test
    public void customPattern_twoPlayers_oneShortOfThreeDistinctBowlers_needsRepeatBowler() {
        Result r = BowlingPatternChecker.check(2, 4, BowlingPatternType.CUSTOM, List.of(2, 1, 1));
        assertThat(r.outcome()).isEqualTo(Outcome.FEASIBLE_NEEDS_REPEAT_BOWLER);
    }

    @Test
    public void customPattern_onePlayer_twoShortOfThreeDistinctBowlers_isRejected() {
        Result r = BowlingPatternChecker.check(1, 4, BowlingPatternType.CUSTOM, List.of(2, 1, 1));
        assertThat(r.blocked()).isTrue();
    }
}
