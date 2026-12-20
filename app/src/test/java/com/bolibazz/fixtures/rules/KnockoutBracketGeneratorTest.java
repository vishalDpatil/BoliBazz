package com.bolibazz.fixtures.rules;

import static org.assertj.core.api.Assertions.assertThat;

import com.bolibazz.fixtures.rules.KnockoutBracketGenerator.Bracket;
import com.bolibazz.fixtures.rules.KnockoutBracketGenerator.Slot;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.UUID;
import org.testng.annotations.Test;

/** AC_FIX_07: the C-23 worked examples (5/6/8 teams), plus the teams-1 property across sizes 2-32. */
public class KnockoutBracketGeneratorTest {

    private static final Random RNG = new Random(42);

    @Test
    public void AC_FIX_07_sixTeams_threeMatchesThenOneMatchPlusByeThenFinal() {
        Bracket b = KnockoutBracketGenerator.draw(ids(6), RNG);
        assertThat(matchesIn(b, 1)).isEqualTo(3);
        assertThat(byesIn(b, 1)).isEqualTo(0);
        assertThat(matchesIn(b, 2)).isEqualTo(1);
        assertThat(byesIn(b, 2)).isEqualTo(1);
        assertThat(matchesIn(b, 3)).isEqualTo(1);
        assertThat(byesIn(b, 3)).isEqualTo(0);
        assertThat(totalMatches(b)).isEqualTo(5); // teams - 1
    }

    @Test
    public void AC_FIX_07_fiveTeams_twoMatchesPlusByeThenOneMatchPlusByeThenFinal() {
        Bracket b = KnockoutBracketGenerator.draw(ids(5), RNG);
        assertThat(matchesIn(b, 1)).isEqualTo(2);
        assertThat(byesIn(b, 1)).isEqualTo(1);
        assertThat(matchesIn(b, 2)).isEqualTo(1);
        assertThat(byesIn(b, 2)).isEqualTo(1);
        assertThat(matchesIn(b, 3)).isEqualTo(1);
        assertThat(byesIn(b, 3)).isEqualTo(0);
        assertThat(totalMatches(b)).isEqualTo(4);
    }

    @Test
    public void AC_FIX_07_eightTeams_noByesAtAll() {
        Bracket b = KnockoutBracketGenerator.draw(ids(8), RNG);
        assertThat(b.slots()).noneMatch(Slot::bye);
        assertThat(matchesIn(b, 1)).isEqualTo(4);
        assertThat(matchesIn(b, 2)).isEqualTo(2);
        assertThat(matchesIn(b, 3)).isEqualTo(1);
        assertThat(totalMatches(b)).isEqualTo(7);
    }

    @Test
    public void AC_FIX_07_C24_noFeederGetsASecondByeAcrossRounds() {
        // 5, 11 and 13 teams produce two consecutive odd-sized rounds, the case that used to repeat a bye.
        for (int n : new int[] {5, 6, 7, 8, 11, 13, 17, 19, 21}) {
            for (long seed = 0; seed < 20; seed++) {
                Bracket b = KnockoutBracketGenerator.draw(ids(n), new Random(seed));
                List<Object> byeIdentities = new ArrayList<>();
                for (Slot s : b.slots()) {
                    if (s.bye()) {
                        byeIdentities.add(s.homeTeamId() != null ? s.homeTeamId() : s.homePlaceholder());
                    }
                }
                assertThat(byeIdentities).as("teams=" + n + " seed=" + seed)
                        .doesNotHaveDuplicates();
            }
        }
    }

    @Test
    public void totalMatchesEqualsTeamsMinusOne_forEverySizeFromTwoToThirtyTwo() {
        for (int n = 2; n <= 32; n++) {
            Bracket b = KnockoutBracketGenerator.draw(ids(n), RNG);
            assertThat(totalMatches(b)).as("teams=" + n).isEqualTo(n - 1);
        }
    }

    @Test
    public void everyRealMatchHasTwoDistinctKnownOrPlaceholderSides() {
        Bracket b = KnockoutBracketGenerator.draw(ids(6), RNG);
        for (Slot s : b.slots()) {
            if (s.bye()) {
                continue;
            }
            boolean homeKnown = s.homeTeamId() != null ^ s.homePlaceholder() != null;
            boolean awayKnown = s.awayTeamId() != null ^ s.awayPlaceholder() != null;
            assertThat(homeKnown).isTrue();
            assertThat(awayKnown).isTrue();
        }
    }

    private static List<UUID> ids(int n) {
        List<UUID> list = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            list.add(UUID.randomUUID());
        }
        return list;
    }

    private static long matchesIn(Bracket b, int round) {
        return b.slots().stream().filter(s -> s.round() == round && !s.bye()).count();
    }

    private static long byesIn(Bracket b, int round) {
        return b.slots().stream().filter(s -> s.round() == round && s.bye()).count();
    }

    private static long totalMatches(Bracket b) {
        return b.slots().stream().filter(s -> !s.bye()).count();
    }
}
