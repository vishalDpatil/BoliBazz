package com.bolibazz.fixtures.rules;

import static org.assertj.core.api.Assertions.assertThat;

import com.bolibazz.fixtures.rules.LineupHeadcountChecker.Outcome;
import com.bolibazz.fixtures.rules.LineupHeadcountChecker.Result;
import org.testng.annotations.Test;

/** AC_MAT_01, AC_WDR_04/05/07 (BR-WDR-05/07). */
public class LineupHeadcountCheckerTest {

    @Test
    public void AC_MAT_01_enoughAvailable_fullSideRequired_smallerLineupNotAccepted() {
        Result r = LineupHeadcountChecker.check(10, 8);
        assertThat(r.outcome()).isEqualTo(Outcome.FULL_SIDE);
        assertThat(r.requiredSize()).isEqualTo(8);
    }

    @Test
    public void AC_WDR_05_exactlyTheRequiredCount_fullSide() {
        Result r = LineupHeadcountChecker.check(8, 8);
        assertThat(r.outcome()).isEqualTo(Outcome.FULL_SIDE);
        assertThat(r.requiredSize()).isEqualTo(8);
    }

    @Test
    public void AC_WDR_04_oneShort_playsWithWhateverIsAvailable() {
        Result r = LineupHeadcountChecker.check(7, 8);
        assertThat(r.outcome()).isEqualTo(Outcome.ONE_SHORT);
        assertThat(r.requiredSize()).isEqualTo(7);
    }

    @Test
    public void AC_WDR_07_twoOrMoreShort_walkoverRequired() {
        Result r = LineupHeadcountChecker.check(6, 8);
        assertThat(r.walkoverRequired()).isTrue();
        assertThat(r.reason()).isEqualTo("This team has 6 available; a walkover is required.");
    }
}
