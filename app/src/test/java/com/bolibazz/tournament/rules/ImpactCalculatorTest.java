package com.bolibazz.tournament.rules;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class ImpactCalculatorTest {

    @Test
    void defaultsGiveTheWorkedExampleNumbers() {
        Impact i = ImpactCalculator.calculate(Rules.defaults());
        assertThat(i.requiredPool()).isEqualTo(48);
        assertThat(i.rolePool().batsman()).isEqualTo(new Impact.Range(12, 24));
        assertThat(i.rolePool().bowler()).isEqualTo(new Impact.Range(12, 24));
        assertThat(i.rolePool().allRounder()).isEqualTo(new Impact.Range(6, 18));
        assertThat(i.leagueMatches()).isEqualTo(15);
        assertThat(i.leagueRounds()).isEqualTo(5);
        assertThat(i.playoffMatches()).isEqualTo(3);
        assertThat(i.totalMatches()).isEqualTo(18);
        assertThat(i.auctionPoints()).isEqualTo(60_000L);
        assertThat(i.minimumSpend()).isEqualTo(24_000L);
        assertThat(i.maxTopupPointsPerTeam()).isZero();
        assertThat(i.bowlersNeeded()).isEqualTo(5);
    }

    @Test
    void AC_SET_01_eightTeamsChangesPoolAndMatches() {
        Impact before = ImpactCalculator.calculate(Rules.defaults());
        Impact after = ImpactCalculator.calculate(Rules.defaults().withTeamCount(8));
        assertThat(after.requiredPool()).isEqualTo(64);
        assertThat(after.leagueMatches()).isEqualTo(28);
        assertThat(after.totalMatches()).isEqualTo(31);
        assertThat(after.rolePool().batsman()).isEqualTo(new Impact.Range(16, 32));
        assertThat(after.auctionPoints()).isEqualTo(80_000L);
        assertThat(after.minimumSpend()).isEqualTo(32_000L);
        Map<String, List<Object>> changes = ImpactCalculator.changes(before, after);
        assertThat(changes.get("requiredPool")).containsExactly(48, 64);
        assertThat(changes.get("leagueMatches")).containsExactly(15, 28);
        assertThat(changes).doesNotContainKey("playoffMatches");
    }

    @ParameterizedTest(name = "knockout of {0}: {1} matches, {2} rounds")
    @CsvSource({"2,1,1", "5,4,3", "6,5,3", "8,7,3", "9,8,4", "32,31,5"})
    void knockoutMatchesAndRounds(int teams, int matches, int rounds) {
        Rules r = RulesValidatorTest.teams(Rules.Format.KNOCKOUT, Rules.PlayoffFormat.TOP4, teams, 8);
        Impact i = ImpactCalculator.calculate(r);
        assertThat(i.knockoutMatches()).isEqualTo(matches);
        assertThat(i.knockoutRounds()).isEqualTo(rounds);
        assertThat(i.totalMatches()).isEqualTo(matches);
        assertThat(i.leagueMatches()).isNull();
    }

    @Test
    void oddLeagueHasOneByePerRound() {
        Impact i = ImpactCalculator.calculate(RulesValidatorTest.teams(Rules.Format.LEAGUE, Rules.PlayoffFormat.TOP4, 5, 8));
        assertThat(i.leagueMatches()).isEqualTo(10);
        assertThat(i.leagueRounds()).isEqualTo(5);
        assertThat(i.playoffMatches()).isNull();
    }

    @Test
    void customPatternNeedsOneBowlerPerEntry() {
        Rules r = RulesValidatorTest.match(8, 8, 4, Rules.BowlingPatternType.CUSTOM, List.of(2, 1, 1));
        assertThat(ImpactCalculator.calculate(r).bowlersNeeded()).isEqualTo(3);
    }

    @Test
    void AC_SET_05_minimumSpendUsesTheCheapestConfiguredPriceGroup() {
        Rules r = Rules.defaults();

        Impact i = ImpactCalculator.calculate(r, Set.of(800, 300));

        assertThat(i.auctionPoints()).isEqualTo(60_000L);
        assertThat(i.minimumSpend()).isEqualTo(14_400L);
    }
}
