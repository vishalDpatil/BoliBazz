package com.bolibazz.standings.rules;

import static org.assertj.core.api.Assertions.assertThat;

import com.bolibazz.scoring.rules.Ball;
import com.bolibazz.scoring.rules.Control;
import com.bolibazz.standings.rules.LeaderboardCalculator.Leaderboards;
import com.bolibazz.standings.rules.LeaderboardCalculator.MatchBallInput;
import com.bolibazz.standings.rules.LeaderboardCalculator.MatchPlayerCards;
import com.bolibazz.standings.rules.LeaderboardCalculator.MvpConfig;
import com.bolibazz.standings.rules.LeaderboardCalculator.PlayerIdentity;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** Unit tests for C-79: 1D/2D/4B/4R/DOT per-player tracking and Man of the Match auto vs manual override. */
class ManOfTheMatchAndStatsTest {

    @Test
    void tracks_1d_2d_4b_4r_wickets_dots_and_auto_man_of_the_match() {
        UUID teamA = UUID.randomUUID();
        UUID teamB = UUID.randomUUID();
        UUID batter = UUID.randomUUID();
        UUID nonStriker = UUID.randomUUID();
        UUID bowler = UUID.randomUUID();

        Map<UUID, PlayerIdentity> players = Map.of(
                batter, new PlayerIdentity(batter, "Virat", teamA, "Kings"),
                nonStriker, new PlayerIdentity(nonStriker, "Rohit", teamA, "Kings"),
                bowler, new PlayerIdentity(bowler, "Bumrah", teamB, "Titans"));

        List<Ball> balls = List.of(
                new Ball(UUID.randomUUID(), "1", 1, 1, 1, bowler, batter, nonStriker, Control.ONE, 1, 0, true, false, null, null, false, false, null),
                new Ball(UUID.randomUUID(), "1", 1, 2, 2, bowler, batter, nonStriker, Control.TWO, 2, 0, true, false, null, null, false, false, null),
                new Ball(UUID.randomUUID(), "1", 1, 3, 3, bowler, batter, nonStriker, Control.FOUR, 4, 0, true, false, null, null, false, false, null),
                new Ball(UUID.randomUUID(), "1", 1, 4, 4, bowler, batter, nonStriker, Control.RUNS, 4, 0, true, false, null, null, false, false, null),
                new Ball(UUID.randomUUID(), "1", 1, 5, 5, bowler, batter, nonStriker, Control.DOT, 0, 0, true, false, null, null, false, false, null),
                new Ball(UUID.randomUUID(), "1", 1, 6, 6, bowler, batter, nonStriker, Control.WICKET, 0, 0, true, false, batter, "BOWLED", false, false, null)
        );

        Leaderboards lb = LeaderboardCalculator.calculate(
                List.of(new MatchBallInput(UUID.randomUUID(), "KNG v TIT", "LEAGUE", "NORMAL", balls)),
                players, MvpConfig.defaults());

        assertThat(lb.mostRuns()).hasSize(1);
        var bat = lb.mostRuns().getFirst();
        assertThat(bat.runs()).isEqualTo(11);
        assertThat(bat.ones()).isEqualTo(1);
        assertThat(bat.twos()).isEqualTo(1);
        assertThat(bat.fours()).isEqualTo(1);
        assertThat(bat.runningFours()).isEqualTo(1);

        assertThat(lb.mostWickets()).hasSize(1);
        var bowl = lb.mostWickets().getFirst();
        assertThat(bowl.wickets()).isEqualTo(1);
        assertThat(bowl.dots()).isEqualTo(1);

        // Auto MoM: bowler has 12 (wk) + 1 (dot) = 13 MVP > batter 11 MVP
        MatchPlayerCards autoCards = LeaderboardCalculator.matchCards(balls, players, MvpConfig.defaults(), true);
        assertThat(autoCards.topPerformer()).isNotNull();
        assertThat(autoCards.topPerformer().squadMemberId()).isEqualTo(bowler);
        assertThat(autoCards.topPerformer().mvpPoints()).isEqualTo(13);
        assertThat(autoCards.topPerformer().manual()).isFalse();

        // Manual override: organizer picks batter despite lower MVP
        MatchPlayerCards manualCards = LeaderboardCalculator.matchCards(balls, players, MvpConfig.defaults(), true, batter);
        assertThat(manualCards.topPerformer()).isNotNull();
        assertThat(manualCards.topPerformer().squadMemberId()).isEqualTo(batter);
        assertThat(manualCards.topPerformer().runs()).isEqualTo(11);
        assertThat(manualCards.topPerformer().mvpPoints()).isEqualTo(11);
        assertThat(manualCards.topPerformer().manual()).isTrue();
    }
}
