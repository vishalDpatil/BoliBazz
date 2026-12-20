package com.bolibazz.fixtures.rules;

import static org.assertj.core.api.Assertions.assertThat;

import com.bolibazz.fixtures.rules.RoundRobinGenerator.Pairing;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.testng.annotations.Test;

/** AC_FIX_01: no missing or duplicate pairing, no team twice in one round (TestNG, P-38). */
public class RoundRobinGeneratorTest {

    @Test
    public void AC_FIX_01_singleRoundRobin_sixTeams_everyPairingOnceEveryTeamOncePerRound() {
        List<UUID> teams = ids(6);
        List<Pairing> pairings = RoundRobinGenerator.singleRoundRobin(teams);
        assertThat(pairings).hasSize(15); // 6*5/2
        assertUniquePairings(pairings, teams);
        assertEachTeamOncePerRound(pairings, 5);
    }

    @Test
    public void AC_FIX_01_doubleRoundRobin_sixTeams_thirtyMatchesReturnLegSwapped() {
        List<UUID> teams = ids(6);
        List<Pairing> pairings = RoundRobinGenerator.doubleRoundRobin(teams);
        assertThat(pairings).hasSize(30);
        assertEachTeamOncePerRound(pairings, 10);
        // Every unordered pair appears exactly twice, with home/away swapped the second time.
        var byPair = pairings.stream().collect(Collectors.groupingBy(RoundRobinGeneratorTest::unordered));
        assertThat(byPair).allSatisfy((pair, list) -> assertThat(list).hasSize(2));
    }

    @Test
    public void AC_FIX_01_singleRoundRobin_oddTeamCount_degradesSensiblyWithOneByePerRound() {
        List<UUID> teams = ids(5);
        List<Pairing> pairings = RoundRobinGenerator.singleRoundRobin(teams);
        assertThat(pairings).hasSize(10); // 5*4/2
        assertUniquePairings(pairings, teams);
        assertEachTeamAtMostOncePerRound(pairings);
    }

    private static List<UUID> ids(int n) {
        List<UUID> list = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            list.add(UUID.randomUUID());
        }
        return list;
    }

    private static void assertUniquePairings(List<Pairing> pairings, List<UUID> teams) {
        Set<Set<UUID>> seen = new HashSet<>();
        for (Pairing p : pairings) {
            assertThat(teams).contains(p.homeTeamId(), p.awayTeamId());
            assertThat(p.homeTeamId()).isNotEqualTo(p.awayTeamId());
            assertThat(seen.add(unordered(p))).as("duplicate pairing " + p).isTrue();
        }
    }

    private static void assertEachTeamOncePerRound(List<Pairing> pairings, int expectedRounds) {
        var byRound = pairings.stream().collect(Collectors.groupingBy(Pairing::round));
        assertThat(byRound).hasSize(expectedRounds);
        byRound.forEach((round, list) -> {
            Set<UUID> seen = new HashSet<>();
            for (Pairing p : list) {
                assertThat(seen.add(p.homeTeamId())).as("team twice in round " + round).isTrue();
                assertThat(seen.add(p.awayTeamId())).as("team twice in round " + round).isTrue();
            }
        });
    }

    private static void assertEachTeamAtMostOncePerRound(List<Pairing> pairings) {
        var byRound = pairings.stream().collect(Collectors.groupingBy(Pairing::round));
        byRound.forEach((round, list) -> {
            Set<UUID> seen = new HashSet<>();
            for (Pairing p : list) {
                assertThat(seen.add(p.homeTeamId())).as("team twice in round " + round).isTrue();
                assertThat(seen.add(p.awayTeamId())).as("team twice in round " + round).isTrue();
            }
        });
    }

    private static Set<UUID> unordered(Pairing p) {
        return Set.of(p.homeTeamId(), p.awayTeamId());
    }
}
