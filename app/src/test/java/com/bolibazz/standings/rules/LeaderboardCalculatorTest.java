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
import org.testng.annotations.Test;

/** AC-LDR-01 to 06, BR-LDR-01 to 05, P-18, P-19. */
public class LeaderboardCalculatorTest {

    private static final UUID TEAM_A = UUID.randomUUID();
    private static final UUID TEAM_B = UUID.randomUUID();
    private static final UUID RAVI = UUID.randomUUID();
    private static final UUID DEV = UUID.randomUUID();
    private static final UUID AMAN = UUID.randomUUID();
    private static final UUID VIRAT = UUID.randomUUID();

    private static final Map<UUID, PlayerIdentity> PLAYERS = Map.of(
            RAVI, new PlayerIdentity(RAVI, "Ravi", TEAM_A, "Kings"),
            DEV, new PlayerIdentity(DEV, "Dev", TEAM_B, "Titans"),
            AMAN, new PlayerIdentity(AMAN, "Aman", TEAM_A, "Kings"),
            VIRAT, new PlayerIdentity(VIRAT, "Virat", TEAM_B, "Titans"));

    @Test
    public void AC_LDR_07_fieldingPreservedInSnapshotExcludesVoidsWalkoversAndSuperOvers() {
        Ball caught = new Ball(UUID.randomUUID(), "1", 1, 1, 1, DEV, RAVI, AMAN, Control.WICKET, 0, 0,
                true, false, RAVI, "CAUGHT", false, false, DEV);
        Ball frozen = com.bolibazz.standings.OfficialMatchSnapshot.SnapshotBall.fromBall(caught).toBall();
        Ball stumped = new Ball(UUID.randomUUID(), "1", 1, 2, 2, DEV, AMAN, null, Control.WIDE, 0, 1,
                false, false, AMAN, "STUMPED", false, false, VIRAT);
        Ball voided = new Ball(UUID.randomUUID(), "1", 1, 2, 3, DEV, AMAN, null, Control.WICKET, 0, 0,
                true, false, AMAN, "CAUGHT", false, true, DEV);
        Ball extra = new Ball(UUID.randomUUID(), "SO1", 1, 1, 1, DEV, AMAN, RAVI, Control.WICKET, 0, 0,
                true, false, AMAN, "CAUGHT", false, false, VIRAT);
        var rows = LeaderboardCalculator.fielding(List.of(
                new MatchBallInput(UUID.randomUUID(), "A", "LEAGUE", "NORMAL", List.of(frozen, stumped, voided, extra)),
                new MatchBallInput(UUID.randomUUID(), "B", "LEAGUE", "WALKOVER", List.of(caught))), PLAYERS);
        assertThat(rows).hasSize(2);
        assertThat(rows.get(0).dismissals()).isEqualTo(1);
        assertThat(rows.get(0).caughtAndBowled()).isEqualTo(1);
        assertThat(rows.get(1).stumpings()).isEqualTo(1);
        assertThat(rows.get(1).catches()).isZero();
    }

    private static Ball ball(String innings, int seq, UUID bowler, UUID striker, Control control,
                             int runsBatter, int runsExtra, boolean legal, UUID dismissed, String dismissalType) {
        return new Ball(UUID.randomUUID(), innings, 1, seq, seq, bowler, striker, null,
                control, runsBatter, runsExtra, legal, false, dismissed, dismissalType, false, false);
    }

    @Test
    public void AC_LDR_01_02_03_excludesWalkoversAndSuperOvers_creditsOnlyBowlerWickets() {
        UUID m1 = UUID.randomUUID();
        UUID m2 = UUID.randomUUID();
        UUID m3 = UUID.randomUUID();

        // Match 1: Aman gets Box Out, Stumped off wide, and Virat is Run Out (not Aman's wicket).
        // Super Over delivery ("SO1") where Dev scores 9 MUST be excluded.
        List<Ball> m1Balls = List.of(
                ball("1", 1, AMAN, VIRAT, Control.BOX_OUT, 0, 0, true, VIRAT, "BOX_OUT"),
                ball("1", 2, AMAN, DEV, Control.WIDE, 0, 1, false, DEV, "STUMPED_WIDE"),
                ball("1", 3, AMAN, RAVI, Control.ONE, 1, 0, true, RAVI, "RUN_OUT"),
                ball("SO1", 1, AMAN, DEV, Control.TWO, 9, 0, true, null, null));

        // Walkover match: no figures added.
        List<Ball> m2Balls = List.of(
                ball("1", 1, AMAN, DEV, Control.TWO, 2, 0, true, null, null));

        // Official abandoned match with balls actually bowled: counted!
        List<Ball> m3Balls = List.of(
                ball("1", 1, DEV, RAVI, Control.TWO, 2, 0, true, null, null));

        Leaderboards lb = LeaderboardCalculator.calculate(
                List.of(
                        new MatchBallInput(m1, "M1", "LEAGUE", "SUPER_OVER", m1Balls),
                        new MatchBallInput(m2, "M2", "LEAGUE", "WALKOVER", m2Balls),
                        new MatchBallInput(m3, "M3", "LEAGUE", "ABANDONED", m3Balls)),
                PLAYERS, MvpConfig.defaults());

        assertThat(lb.mostWickets()).hasSize(2);
        assertThat(lb.mostWickets().get(0).squadMemberId()).isEqualTo(AMAN);
        assertThat(lb.mostWickets().get(0).wickets()).isEqualTo(2);

        // Dev has 0 batting runs from SO1 (only wide delivery in M1 with 0 batter runs).
        assertThat(lb.mostRuns().stream().filter(r -> r.squadMemberId().equals(DEV))
                .findFirst().map(LeaderboardCalculator.BattingLeaderRow::runs).orElse(0)).isZero();
        // Ravi has 1 (M1) + 2 (M3) = 3 runs.
        assertThat(lb.mostRuns().get(0).squadMemberId()).isEqualTo(RAVI);
        assertThat(lb.mostRuns().get(0).runs()).isEqualTo(3);
    }

    @Test
    public void AC_LDR_05_mostRunsTiesBrokenByHigherStrikeRateThenFewerBalls() {
        // Ravi: 67 runs off 42 balls (SR ~159.5); Dev: 67 runs off 48 balls (SR ~139.6)
        List<Ball> balls = new java.util.ArrayList<>();
        int seq = 1;
        for (int i = 0; i < 41; i++) {
            balls.add(ball("1", seq++, AMAN, RAVI, Control.ONE, 1, 0, true, null, null));
        }
        balls.add(ball("1", seq++, AMAN, RAVI, Control.TWO, 26, 0, true, null, null));
        for (int i = 0; i < 47; i++) {
            balls.add(ball("2", seq++, AMAN, DEV, Control.ONE, 1, 0, true, null, null));
        }
        balls.add(ball("2", seq++, AMAN, DEV, Control.TWO, 20, 0, true, null, null));

        Leaderboards lb = LeaderboardCalculator.calculate(
                List.of(new MatchBallInput(UUID.randomUUID(), "M1", "LEAGUE", "NORMAL", balls)),
                PLAYERS, MvpConfig.defaults());

        assertThat(lb.mostRuns()).hasSize(2);
        assertThat(lb.mostRuns().get(0).squadMemberId()).isEqualTo(RAVI);
        assertThat(lb.mostRuns().get(1).squadMemberId()).isEqualTo(DEV);
    }

    @Test
    public void AC_LDR_06_mvpFormulaAndTopPerformerAndSharedRank() {
        // Aman: 12 runs, 2 wickets (24), 3 dot balls (3) = 39 MVP points.
        List<Ball> balls = List.of(
                ball("1", 1, DEV, AMAN, Control.TWO, 12, 0, true, null, null),
                ball("2", 2, AMAN, VIRAT, Control.BOX_OUT, 0, 0, true, VIRAT, "BOX_OUT"),
                ball("2", 3, AMAN, DEV, Control.BOX_OUT, 0, 0, true, DEV, "BOX_OUT"),
                ball("2", 4, AMAN, RAVI, Control.DOT, 0, 0, true, null, null),
                ball("2", 5, AMAN, RAVI, Control.DOT, 0, 0, true, null, null),
                ball("2", 6, AMAN, RAVI, Control.DOT, 0, 0, true, null, null));

        MatchPlayerCards cards = LeaderboardCalculator.matchCards(balls, PLAYERS, MvpConfig.defaults(), true);
        assertThat(cards.topPerformer()).isNotNull();
        assertThat(cards.topPerformer().squadMemberId()).isEqualTo(AMAN);
        assertThat(cards.topPerformer().mvpPoints()).isEqualTo(39);

        // Also test shared MVP rank (P-18): Ravi and Dev both earn 10 MVP points -> both rank 1, next rank 3.
        List<Ball> tieBalls = List.of(
                ball("1", 1, AMAN, RAVI, Control.TWO, 10, 0, true, null, null),
                ball("1", 2, AMAN, DEV, Control.TWO, 10, 0, true, null, null),
                ball("1", 3, AMAN, VIRAT, Control.TWO, 5, 0, true, null, null));
        Leaderboards lb = LeaderboardCalculator.calculate(
                List.of(new MatchBallInput(UUID.randomUUID(), "M2", "LEAGUE", "NORMAL", tieBalls)),
                PLAYERS, MvpConfig.defaults());
        assertThat(lb.mvp().get(0).rank()).isEqualTo(1);
        assertThat(lb.mvp().get(1).rank()).isEqualTo(1);
        assertThat(lb.mvp().get(2).rank()).isEqualTo(3);
    }

    @Test
    public void propagatesPhotoUrlToAllLeaderboardRows() {
        String raviPhoto = "/api/v1/viewer/abc/applicants/r1/photo";
        String amanPhoto = "/api/v1/viewer/abc/applicants/a1/photo";
        Map<UUID, PlayerIdentity> playersWithPhotos = Map.of(
                RAVI, new PlayerIdentity(RAVI, "Ravi", TEAM_A, "Kings", raviPhoto),
                AMAN, new PlayerIdentity(AMAN, "Aman", TEAM_B, "Titans", amanPhoto));
        List<Ball> balls = List.of(
                ball("1", 1, AMAN, RAVI, Control.FOUR, 4, 0, true, null, null));

        Leaderboards lb = LeaderboardCalculator.calculate(
                List.of(new MatchBallInput(UUID.randomUUID(), "M1", "LEAGUE", "NORMAL", balls)),
                playersWithPhotos, MvpConfig.defaults());

        assertThat(lb.mostRuns().get(0).photoUrl()).isEqualTo(raviPhoto);
        assertThat(lb.mostWickets().get(0).photoUrl()).isEqualTo(amanPhoto);
        assertThat(lb.mvp().get(0).photoUrl()).isEqualTo(raviPhoto);
    }
}
