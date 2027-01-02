package com.bolibazz.standings.rules;

import static org.assertj.core.api.Assertions.assertThat;

import com.bolibazz.scoring.rules.Ball;
import com.bolibazz.scoring.rules.Control;
import com.bolibazz.standings.rules.LeaderboardCalculator.MatchBallInput;
import com.bolibazz.standings.rules.LeaderboardCalculator.MatchPlayerCards;
import com.bolibazz.standings.rules.LeaderboardCalculator.MvpConfig;
import com.bolibazz.standings.rules.LeaderboardCalculator.PlayerIdentity;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class LeaderboardCalculatorExtraBranchTest {

    private static final UUID TEAM_A = UUID.randomUUID();
    private static final UUID TEAM_B = UUID.randomUUID();
    private static final UUID RAVI = UUID.randomUUID();
    private static final UUID DEV = UUID.randomUUID();
    private static final UUID AMAN = UUID.randomUUID();
    private static final UUID VIRAT = UUID.randomUUID();

    private static final Map<UUID, PlayerIdentity> PLAYERS = Map.of(
            RAVI, new PlayerIdentity(RAVI, "Ravi", TEAM_A, "Kings", "/p1"),
            DEV, new PlayerIdentity(DEV, "Dev", TEAM_B, "Titans"),
            AMAN, new PlayerIdentity(AMAN, "Aman", TEAM_A, "Kings"),
            VIRAT, new PlayerIdentity(VIRAT, "Virat", TEAM_B, "Titans"));

    private static Ball ball(String innings, int seq, UUID bowler, UUID striker, Control control,
                             int runsBatter, int runsExtra, boolean legal, UUID dismissed, String dismissalType,
                             boolean voided, UUID fielder) {
        return new Ball(UUID.randomUUID(), innings, 1, seq, seq, bowler, striker, null,
                control, runsBatter, runsExtra, legal, false, dismissed, dismissalType, false, voided, fielder);
    }

    @Test
    void coversManualMomNullPlayerBoxOutBoundariesAndFieldingEdgeCases() {
        UUID m1 = UUID.randomUUID();
        UUID unknown = UUID.randomUUID();
        List<Ball> balls = List.of(
                ball("1", 1, AMAN, RAVI, Control.FOUR, 4, 0, true, null, null, false, null),
                ball("1", 2, AMAN, RAVI, Control.RUNS, 4, 0, true, null, null, false, null),
                ball("1", 3, AMAN, RAVI, Control.TWO, 2, 0, true, null, null, false, null),
                ball("1", 4, AMAN, RAVI, Control.ONE, 1, 0, true, null, null, false, null),
                ball("1", 5, AMAN, RAVI, Control.DOT, 0, 0, true, null, null, false, null),
                ball("1", 6, AMAN, RAVI, Control.NO_BALL, 0, 1, false, null, null, false, null),
                ball("1", 7, AMAN, RAVI, Control.BOX_OUT, 0, 0, true, RAVI, null, false, null),
                ball("1", 8, AMAN, RAVI, Control.RETIRED_HURT, 0, 0, true, null, null, false, null),
                ball("1", 9, null, null, Control.DOT, 0, 0, true, null, null, false, null),
                ball("1", 10, AMAN, RAVI, Control.DOT, 0, 0, true, null, null, true, null),
                ball("2", 1, DEV, AMAN, Control.DOT, 0, 0, true, null, null, false, null),
                ball("2", 2, DEV, unknown, Control.ONE, 1, 0, true, null, null, false, null));

        // manual MoM who didn't bat/bowl
        MatchPlayerCards cardsManual = LeaderboardCalculator.matchCards(balls, PLAYERS, MvpConfig.defaults(), true, VIRAT);
        assertThat(cardsManual.topPerformer().squadMemberId()).isEqualTo(VIRAT);
        assertThat(cardsManual.topPerformer().manual()).isTrue();
        assertThat(cardsManual.topPerformer().mvpPoints()).isZero();

        // manual MoM with stats and photoUrl
        MatchPlayerCards cardsManualRavi = LeaderboardCalculator.matchCards(balls, PLAYERS, MvpConfig.defaults(), true, RAVI);
        assertThat(cardsManualRavi.topPerformer().runs()).isEqualTo(11);
        assertThat(cardsManualRavi.topPerformer().photoUrl()).isEqualTo("/p1");

        // manual MoM not in players map -> null
        MatchPlayerCards cardsManualMissing = LeaderboardCalculator.matchCards(balls, PLAYERS, MvpConfig.defaults(), true, unknown);
        assertThat(cardsManualMissing.topPerformer()).isNull();

        // auto MoM with includeTopPerformer = false
        MatchPlayerCards cardsNoTop = LeaderboardCalculator.matchCards(balls, PLAYERS, MvpConfig.defaults(), false, null);
        assertThat(cardsNoTop.topPerformer()).isNull();

        // auto MoM tie-break by runs
        List<Ball> tiedBalls = List.of(
                ball("1", 1, AMAN, RAVI, Control.ONE, 1, 0, true, null, null, false, null),
                ball("1", 2, DEV, AMAN, Control.DOT, 0, 0, true, null, null, false, null));
        MatchPlayerCards cardsTie = LeaderboardCalculator.matchCards(tiedBalls, PLAYERS, new MvpConfig(1, 1, 1), true, null);
        assertThat(cardsTie.topPerformer()).isNotNull();

        // fielding with voided, non-fielding dismissal, null fielder, unknown fielder, stumped wide
        Ball runOut = ball("1", 1, AMAN, RAVI, Control.WICKET, 0, 0, true, RAVI, "RUN_OUT", false, VIRAT);
        Ball unknownFielder = ball("1", 2, DEV, RAVI, Control.WICKET, 0, 0, true, RAVI, "CAUGHT", false, unknown);
        Ball stumpedWide = ball("1", 3, DEV, RAVI, Control.WIDE, 0, 1, false, RAVI, "STUMPED_WIDE", false, VIRAT);
        Ball nullFielder = ball("1", 4, DEV, RAVI, Control.WICKET, 0, 0, true, RAVI, "CAUGHT", false, null);
        assertThat(LeaderboardCalculator.fielding(List.of(
                new MatchBallInput(m1, "M1", "LEAGUE", "NORMAL", List.of(runOut, unknownFielder, stumpedWide, nullFielder))), PLAYERS))
                .hasSize(1);
    }
}
