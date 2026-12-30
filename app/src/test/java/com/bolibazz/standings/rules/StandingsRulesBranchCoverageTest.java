package com.bolibazz.standings.rules;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.bolibazz.scoring.rules.Ball;
import com.bolibazz.scoring.rules.Control;
import com.bolibazz.scoring.rules.OfficialMatchResult;
import com.bolibazz.standings.rules.LeaderboardCalculator.Leaderboards;
import com.bolibazz.standings.rules.LeaderboardCalculator.MatchBallInput;
import com.bolibazz.standings.rules.LeaderboardCalculator.MatchPlayerCards;
import com.bolibazz.standings.rules.LeaderboardCalculator.MvpConfig;
import com.bolibazz.standings.rules.LeaderboardCalculator.PlayerIdentity;
import com.bolibazz.standings.rules.QualificationOutlookEngine.OutlookReport;
import com.bolibazz.standings.rules.QualificationOutlookEngine.OutlookStatus;
import com.bolibazz.standings.rules.QualificationOutlookEngine.RemainingMatch;
import com.bolibazz.standings.rules.StandingsEngine.DetailedStandings;
import com.bolibazz.standings.rules.StandingsEngine.PointsConfig;
import com.bolibazz.tournament.rules.Rules.Format;
import com.bolibazz.tournament.rules.Rules.PlayoffFormat;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class StandingsRulesBranchCoverageTest {

    private static final UUID T1 = UUID.fromString("00000000-0000-0000-0000-000000000001");
    private static final UUID T2 = UUID.fromString("00000000-0000-0000-0000-000000000002");
    private static final UUID T3 = UUID.fromString("00000000-0000-0000-0000-000000000003");
    private static final UUID P1 = UUID.fromString("00000000-0000-0000-0000-000000000011");
    private static final UUID P2 = UUID.fromString("00000000-0000-0000-0000-000000000012");
    private static final UUID P3 = UUID.fromString("00000000-0000-0000-0000-000000000013");

    @Test
    void tieResolver_unknownStageThrows() {
        assertThatThrownBy(() -> TieResolver.resolve("DEFAULT", "FINAL", true))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void standingsEngine_coversRemainingBranches() {
        List<UUID> teams = List.of(T1, T2);
        PointsConfig cfg = new PointsConfig(2, 1, 1, 0);
        DetailedStandings empty = StandingsEngine.detailedTable(List.of(), List.of(), cfg, List.of("POINTS", "DRAW"), Map.of());
        assertThat(StandingsEngine.hasUnresolvedCutoffTie(empty, 1)).isFalse();

        String key = "0:" + T1 + "," + T2;
        DetailedStandings badDrawSize = StandingsEngine.detailedTable(
                teams, List.of(), cfg, List.of("POINTS", "RANDOM_DRAW"), Map.of(key, List.of(T1)));
        assertThat(badDrawSize.hasUnresolvedTie()).isTrue();

        DetailedStandings badDrawIds = StandingsEngine.detailedTable(
                teams, List.of(), cfg, List.of("POINTS", "DRAW"), Map.of(key, List.of(T1, T3)));
        assertThat(badDrawIds.hasUnresolvedTie()).isTrue();

        assertThatThrownBy(() -> StandingsEngine.fillPlayoffPlaceholders(List.of(), "UNKNOWN"))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> StandingsEngine.detailedTable(
                teams, List.of(), cfg, List.of("BOGUS"), Map.of()))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void leaderboardCalculator_coversRemainingBranches() {
        MvpConfig mvp0 = new MvpConfig(0, 0, 0);
        Ball b1 = new Ball(UUID.randomUUID(), "1", 1, 1, 1, P2, P1, P3, Control.FOUR, 4, 0, true, false, null, null, false, false);
        Ball b2 = new Ball(UUID.randomUUID(), "1", 1, 2, 2, P2, P1, P3, Control.RUNS, 4, 0, true, false, null, null, false, false);
        Ball b3 = new Ball(UUID.randomUUID(), "1", 1, 3, 3, P2, P1, P3, Control.BOX_OUT, 0, 0, true, false, P1, null, false, false);
        Ball b4 = new Ball(UUID.randomUUID(), "1", 1, 4, 4, P3, P2, null, Control.WIDE, 0, 1, false, false, P2, "OTHER_TYPE", false, false);
        Ball b5 = new Ball(UUID.randomUUID(), "1", 1, 5, 5, P3, P3, null, Control.NO_BALL, 0, 1, false, false, P3, null, false, false);

        Map<UUID, PlayerIdentity> identities = Map.of(
                P1, new PlayerIdentity(P1, "Alpha", T1, "Kings"),
                P2, new PlayerIdentity(P2, "Beta", T2, "Titans"));
        MatchPlayerCards cards = LeaderboardCalculator.matchCards(List.of(b1, b2, b3, b4, b5), identities, mvp0, false);
        assertThat(cards.topPerformer()).isNull();
        assertThat(cards.batters()).hasSize(3);
        assertThat(cards.bowlers()).hasSize(2);

        MatchPlayerCards cardsWithTop = LeaderboardCalculator.matchCards(List.of(b1, b2), identities, new MvpConfig(1, 12, 1), true);
        assertThat(cardsWithTop.topPerformer()).isNotNull();

        UUID m1 = UUID.randomUUID();
        UUID m2 = UUID.randomUUID();
        // P1 scores 8 runs, P2 bowls 1 wide + 1 no-ball (0 legal balls), P3 is not in identities
        Ball lb1 = new Ball(UUID.randomUUID(), "1", 1, 1, 1, P2, P1, P3, Control.FOUR, 4, 0, true, false, null, null, false, false);
        Ball lb2 = new Ball(UUID.randomUUID(), "1", 1, 2, 2, P2, P1, P3, Control.FOUR, 4, 0, true, false, null, null, false, false);
        Ball lb3 = new Ball(UUID.randomUUID(), "1", 1, 3, 3, P2, P2, P3, Control.WIDE, 0, 1, false, false, null, null, false, false);
        Ball lb4 = new Ball(UUID.randomUUID(), "1", 1, 4, 4, P1, P2, P3, Control.NO_BALL, 8, 1, false, false, null, null, false, false);
        Leaderboards lb = LeaderboardCalculator.calculate(
                List.of(
                        new MatchBallInput(m1, "M1", "LEAGUE", "WALKOVER", List.of()),
                        new MatchBallInput(m2, "M2", "LEAGUE", "NORMAL", List.of(lb1, lb2, lb3, lb4))),
                identities,
                new MvpConfig(1, 12, 1));
        assertThat(lb.mostRuns()).hasSize(2);
        assertThat(lb.mostWickets()).hasSize(2); // P1 and P2 both have bowledBalls==0 with wides/noBalls > 0
        assertThat(lb.mvp()).hasSize(2);
        assertThat(lb.mvp().get(0).rank()).isEqualTo(1);
        assertThat(lb.mvp().get(1).rank()).isEqualTo(1);
    }

    @Test
    void qualificationOutlookEngine_andExplanations_coverRemainingBranches() {
        PointsConfig cfg = new PointsConfig(2, 1, 1, 0);
        DetailedStandings twoTeams = StandingsEngine.detailedTable(
                List.of(T1, T2), List.of(), cfg, List.of("POINTS", "DRAW"), Map.of());

        OutlookReport ko = QualificationOutlookEngine.evaluate(
                Format.KNOCKOUT, PlayoffFormat.TOP4, 50, 5, cfg,
                List.of("POINTS", "DRAW"), twoTeams, List.of(), 0, 0, Map.of());
        assertThat(ko.active()).isFalse();

        OutlookReport zeroMatches = QualificationOutlookEngine.evaluate(
                Format.LEAGUE, PlayoffFormat.TOP4, 50, 5, cfg,
                List.of("POINTS", "DRAW"), twoTeams, List.of(), 0, 0, Map.of());
        assertThat(zeroMatches.active()).isFalse();

        OutlookReport tooFew = QualificationOutlookEngine.evaluate(
                Format.LEAGUE_PLAYOFFS, PlayoffFormat.TOP4, 50, 5, cfg,
                List.of("POINTS", "DRAW"), twoTeams, List.of(), 3, 3, Map.of());
        assertThat(tooFew.active()).isFalse();

        OutlookReport leagueTied = QualificationOutlookEngine.evaluate(
                Format.LEAGUE, PlayoffFormat.TOP4, 50, 5, cfg,
                List.of("POINTS", "DRAW"), twoTeams, List.of(), 1, 1, Map.of());
        assertThat(leagueTied.active()).isTrue();
        assertThat(leagueTied.teams().get(0).status()).isEqualTo(OutlookStatus.MAY_NEED_DRAW);

        OfficialMatchResult r1 = new OfficialMatchResult(
                UUID.randomUUID(), T1, T2, T1, "NORMAL", false,
                50, 30, false, 5, 30, 30, false, 5);
        DetailedStandings threeTeams = StandingsEngine.detailedTable(
                List.of(T1, T2, T3), List.of(r1), cfg, List.of("POINTS", "WINS", "NRR", "DRAW"), Map.of());
        List<RemainingMatch> rem = List.of(
                new RemainingMatch(UUID.randomUUID(), T1, T3),
                new RemainingMatch(UUID.randomUUID(), T2, T3));
        OutlookReport leagueInProgress = QualificationOutlookEngine.evaluate(
                Format.LEAGUE, PlayoffFormat.TOP2, 10, 5, cfg,
                List.of("POINTS", "WINS", "NRR", "DRAW"), threeTeams, rem, 3, 1, null);
        assertThat(leagueInProgress.active()).isTrue();

        assertThat(OutlookExplanations.isNrrRelevant(0, 3, new int[]{4, 2, 0}, new int[]{1, 1, 2}, cfg, List.of("POINTS", "DRAW")))
                .isFalse();
        assertThat(OutlookExplanations.computeNrrHint(0, threeTeams.rows(), 0, 1)).isNull();
        assertThat(OutlookExplanations.computeNrrHint(0, threeTeams.rows(), 5, 1)).isNull();
        assertThat(OutlookExplanations.computeNrrHint(1, threeTeams.rows(), 5, 1)).isNotNull();
    }
}
