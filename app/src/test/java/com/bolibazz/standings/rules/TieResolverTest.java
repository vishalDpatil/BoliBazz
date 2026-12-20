package com.bolibazz.standings.rules;

import static org.assertj.core.api.Assertions.assertThat;

import org.testng.annotations.Test;

/** AC-SO-05/06/07, BR-MAT-10, BR-SO-04/05. */
public class TieResolverTest {

    @Test
    public void AC_SO_07_defaultPolicy_leagueTie_sharedPointNoSuperOver() {
        assertThat(TieResolver.resolve("DEFAULT", "LEAGUE", true)).isEqualTo(TieResolution.SHARED_POINT);
    }

    @Test
    public void everyTiePolicy_leagueTie_goesToSuperOver() {
        assertThat(TieResolver.resolve("SUPER_OVER_FOR_EVERY_TIE", "LEAGUE", true))
                .isEqualTo(TieResolution.SUPER_OVER);
    }

    @Test
    public void everyTiePolicy_leagueTie_playCannotContinue_sharedPoint() {
        assertThat(TieResolver.resolve("SUPER_OVER_FOR_EVERY_TIE", "LEAGUE", false))
                .isEqualTo(TieResolution.SHARED_POINT);
    }

    @Test
    public void defaultPolicy_knockoutTie_stillGoesToSuperOver() {
        assertThat(TieResolver.resolve("DEFAULT", "KNOCKOUT", true)).isEqualTo(TieResolution.SUPER_OVER);
    }

    @Test
    public void AC_SO_05_playoffTie_playCannotContinue_higherSeedAdvances() {
        assertThat(TieResolver.resolve("DEFAULT", "PLAYOFF", false)).isEqualTo(TieResolution.HIGHER_SEED);
    }

    @Test
    public void knockoutTie_playCannotContinue_randomDraw() {
        assertThat(TieResolver.resolve("DEFAULT", "KNOCKOUT", false)).isEqualTo(TieResolution.RANDOM_DRAW);
    }
}
