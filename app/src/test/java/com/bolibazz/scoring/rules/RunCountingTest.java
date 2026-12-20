package com.bolibazz.scoring.rules;

import static org.assertj.core.api.Assertions.assertThat;

import org.testng.annotations.Test;

/** AC-MAT-06/07, BR-MAT-09, C-25. */
public class RunCountingTest {

    @Test
    public void AC_MAT_06_pairsOnly_oneCompletedRunScoresZero() {
        assertThat(RunCounting.scoredRuns(1, true)).isZero();
    }

    @Test
    public void AC_MAT_06_pairsOnly_threeCompletedRunsScoreTwo() {
        assertThat(RunCounting.scoredRuns(3, true)).isEqualTo(2);
    }

    @Test
    public void pairsOnly_twoCompletedRunsScoreTwo() {
        assertThat(RunCounting.scoredRuns(2, true)).isEqualTo(2);
    }

    @Test
    public void notPairsOnly_everyCompletedRunCountsInFull() {
        assertThat(RunCounting.scoredRuns(3, false)).isEqualTo(3);
    }
}
