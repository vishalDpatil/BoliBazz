package com.bolibazz.fixtures.rules;

import static org.assertj.core.api.Assertions.assertThat;

import com.bolibazz.fixtures.rules.PlayoffShapeGenerator.PlaceholderSlot;
import com.bolibazz.fixtures.rules.PlayoffShapeGenerator.Result;
import com.bolibazz.tournament.rules.Rules.PlayoffFormat;
import java.util.List;
import org.testng.annotations.Test;

/** AC_FIX_03/04/06: the fixed placeholder shapes per format, and the minimum-team-count violation. */
public class PlayoffShapeGeneratorTest {

    @Test
    public void AC_FIX_03_top4_threeSlotsSeededFromTheTable() {
        Result r = PlayoffShapeGenerator.shape(PlayoffFormat.TOP4, 6);
        assertThat(r.valid()).isTrue();
        assertThat(r.slots()).containsExactly(
                new PlaceholderSlot("SF1", "1st place", "4th place"),
                new PlaceholderSlot("SF2", "2nd place", "3rd place"),
                new PlaceholderSlot("Final", "Winner SF1", "Winner SF2"));
    }

    @Test
    public void AC_FIX_04_ipl_fourSlotsWithTheQualifierShape() {
        Result r = PlayoffShapeGenerator.shape(PlayoffFormat.IPL, 6);
        assertThat(r.valid()).isTrue();
        List<String> labels = r.slots().stream().map(PlaceholderSlot::slotLabel).toList();
        assertThat(labels).containsExactly("Q1", "Eliminator", "Q2", "Final");
    }

    @Test
    public void top2_oneFinalSlot() {
        Result r = PlayoffShapeGenerator.shape(PlayoffFormat.TOP2, 3);
        assertThat(r.valid()).isTrue();
        assertThat(r.slots()).containsExactly(new PlaceholderSlot("Final", "1st place", "2nd place"));
    }

    @Test
    public void AC_FIX_06_top4BelowFourTeams_isRejected() {
        Result r = PlayoffShapeGenerator.shape(PlayoffFormat.TOP4, 3);
        assertThat(r.valid()).isFalse();
        assertThat(r.violation().code()).isEqualTo("PLAYOFF_FORMAT_NEEDS_MORE_TEAMS");
    }

    @Test
    public void AC_FIX_06_top2BelowThreeTeams_isRejected() {
        Result r = PlayoffShapeGenerator.shape(PlayoffFormat.TOP2, 2);
        assertThat(r.valid()).isFalse();
        assertThat(r.violation().code()).isEqualTo("PLAYOFF_FORMAT_NEEDS_MORE_TEAMS");
    }
}
