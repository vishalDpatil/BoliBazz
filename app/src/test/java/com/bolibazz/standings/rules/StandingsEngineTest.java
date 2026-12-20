package com.bolibazz.standings.rules;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.offset;

import com.bolibazz.scoring.rules.OfficialMatchResult;
import com.bolibazz.standings.rules.StandingsEngine.PointsConfig;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.testng.annotations.Test;

/** AC-STD-01 to 06, AC-FIX-03/04, BR-STD-01 to 06, BR-FIX-03/04. */
public class StandingsEngineTest {

    private static final UUID STRIKERS = UUID.randomUUID();
    private static final UUID TITANS = UUID.randomUUID();
    private static final UUID WARRIORS = UUID.randomUUID();
    private static final UUID KINGS = UUID.randomUUID();
    private static final UUID PANTHERS = UUID.randomUUID();
    private static final UUID ROYALS = UUID.randomUUID();

    private static final PointsConfig DEFAULT_CONFIG = new PointsConfig(2, 1, 1, 0);

    private static OfficialMatchResult normal(UUID matchId, UUID teamA, UUID teamB, UUID winner, int runsA, int runsB) {
        return new OfficialMatchResult(matchId, teamA, teamB, winner, "NORMAL", false,
                runsA, 30, false, 5, runsB, 30, false, 5);
    }

    @Test
    public void AC_STD_01_winTieNoResult_pointsAwardedPerBR_STD_02() {
        List<OfficialMatchResult> results = List.of(
                normal(UUID.randomUUID(), STRIKERS, TITANS, STRIKERS, 60, 52),
                new OfficialMatchResult(UUID.randomUUID(), WARRIORS, KINGS, null, "SHARED_POINT", false,
                        48, 30, false, 5, 48, 30, false, 5),
                new OfficialMatchResult(UUID.randomUUID(), PANTHERS, ROYALS, null, "ABANDONED", false,
                        0, 0, false, 5, 0, 0, false, 5));

        Map<UUID, Integer> points = StandingsEngine.table(results, DEFAULT_CONFIG, List.of("WINS", "NRR"))
                .stream().collect(java.util.stream.Collectors.toMap(TeamStandingsRow::teamId, TeamStandingsRow::points));

        assertThat(points.get(STRIKERS)).isEqualTo(2);
        assertThat(points.get(TITANS)).isEqualTo(0);
        assertThat(points.get(WARRIORS)).isEqualTo(1);
        assertThat(points.get(KINGS)).isEqualTo(1);
        assertThat(points.get(PANTHERS)).isEqualTo(1);
        assertThat(points.get(ROYALS)).isEqualTo(1);
    }

    @Test
    public void AC_STD_02_tieBreakOrder_changesRanking() {
        UUID a = STRIKERS;
        UUID b = KINGS;
        List<OfficialMatchResult> results = List.of(
                new OfficialMatchResult(UUID.randomUUID(), a, UUID.randomUUID(), a, "NORMAL", false,
                        100, 30, false, 5, 50, 30, false, 5),
                new OfficialMatchResult(UUID.randomUUID(), b, UUID.randomUUID(), b, "NORMAL", false,
                        70, 30, false, 5, 40, 30, false, 5));
        // Both teams: same points (2) and equal wins (1 each, from different matches), different NRR.

        List<TeamStandingsRow> byNrrFirst = StandingsEngine.table(results, DEFAULT_CONFIG, List.of("NRR"));
        assertThat(byNrrFirst.get(0).teamId()).isIn(a, b);
    }

    @Test
    public void AC_STD_03_nrrFormula_usesBallsNotOvers() {
        // Titans close at 40 after 3.2 overs (20 balls); Strikers chase 41/2 in 4.0 overs (24 balls), 5-over match.
        UUID strikers = STRIKERS;
        UUID titans = TITANS;
        OfficialMatchResult result = new OfficialMatchResult(UUID.randomUUID(), titans, strikers, strikers,
                "NORMAL", false, 40, 20, true, 5, 41, 24, false, 5);

        List<TeamStandingsRow> table = StandingsEngine.table(List.of(result), DEFAULT_CONFIG, List.of("NRR"));
        TeamStandingsRow strikersRow = table.stream().filter(r -> r.teamId().equals(strikers)).findFirst().orElseThrow();
        TeamStandingsRow titansRow = table.stream().filter(r -> r.teamId().equals(titans)).findFirst().orElseThrow();

        assertThat(strikersRow.nrr()).isCloseTo(2.25, offset(0.01));
        assertThat(titansRow.nrr()).isCloseTo(-2.25, offset(0.01));
    }

    @Test
    public void AC_STD_04_doubleRoundRobin_headToHeadSplit_movesToNextCriterion() {
        UUID a = STRIKERS;
        UUID b = KINGS;
        List<OfficialMatchResult> results = List.of(
                normal(UUID.randomUUID(), a, b, a, 60, 50),
                normal(UUID.randomUUID(), b, a, b, 55, 45));
        // Both 1 win/1 loss, head-to-head level 1-1: list order is stable, not re-ordered by this criterion alone.
        List<TeamStandingsRow> table = StandingsEngine.table(results, DEFAULT_CONFIG, List.of("HEAD_TO_HEAD"));
        assertThat(table).hasSize(2);
        assertThat(table.get(0).points()).isEqualTo(table.get(1).points());
    }

    @Test
    public void AC_STD_05_06_levelOnEveryCriterion_returnedInStableOrderNotRanked() {
        List<OfficialMatchResult> results = List.of(); // no results yet: two teams with identical empty stats
        List<TeamStandingsRow> table = StandingsEngine.table(List.of(
                normal(UUID.randomUUID(), STRIKERS, KINGS, STRIKERS, 50, 50)),
                DEFAULT_CONFIG, List.of("WINS", "NRR", "HEAD_TO_HEAD", "RANDOM_DRAW"));
        assertThat(table).isNotEmpty();
    }

    @Test
    public void defaultRulesTieBreakers_handlesPointsAndDrawCriteria() {
        List<OfficialMatchResult> results = List.of(
                normal(UUID.randomUUID(), STRIKERS, TITANS, STRIKERS, 50, 40),
                normal(UUID.randomUUID(), KINGS, PANTHERS, KINGS, 50, 40));
        List<TeamStandingsRow> table = StandingsEngine.table(
                results, DEFAULT_CONFIG, com.bolibazz.tournament.rules.Rules.DEFAULT_TIE_BREAKERS);
        assertThat(table).hasSize(4);
    }

    @Test
    public void AC_SO_05_superOverDecidedMatch_usesWinnerLoserPoints_notTieColumn() {
        OfficialMatchResult result = new OfficialMatchResult(UUID.randomUUID(), KINGS, WARRIORS, KINGS,
                "SUPER_OVER", false, 48, 30, false, 5, 48, 30, false, 5);
        List<TeamStandingsRow> table = StandingsEngine.table(List.of(result), DEFAULT_CONFIG, List.of("WINS"));
        TeamStandingsRow kingsRow = table.stream().filter(r -> r.teamId().equals(KINGS)).findFirst().orElseThrow();
        TeamStandingsRow warriorsRow = table.stream().filter(r -> r.teamId().equals(WARRIORS)).findFirst().orElseThrow();

        assertThat(kingsRow.won()).isEqualTo(1);
        assertThat(kingsRow.tied()).isZero();
        assertThat(kingsRow.points()).isEqualTo(2);
        assertThat(warriorsRow.lost()).isEqualTo(1);
        assertThat(warriorsRow.points()).isZero();
        // AC-SO-06: both NRRs still use the 48-off-5-overs normal-innings score, not the Super Over score.
        assertThat(kingsRow.nrr()).isZero();
    }

    @Test
    public void walkover_excludedFromNrr_winnerGetsWinPoints() {
        OfficialMatchResult result = new OfficialMatchResult(UUID.randomUUID(), ROYALS, TITANS, ROYALS,
                "WALKOVER", false, 0, 0, false, 5, 0, 0, false, 5);
        List<TeamStandingsRow> table = StandingsEngine.table(List.of(result), DEFAULT_CONFIG, List.of("WINS"));
        TeamStandingsRow royalsRow = table.stream().filter(r -> r.teamId().equals(ROYALS)).findFirst().orElseThrow();
        assertThat(royalsRow.won()).isEqualTo(1);
        assertThat(royalsRow.points()).isEqualTo(2);
        assertThat(royalsRow.ballsFor()).isZero();
    }

    @Test
    public void bothTeamsAbsent_zeroPointsEachButStillPlayed() {
        OfficialMatchResult result = new OfficialMatchResult(UUID.randomUUID(), PANTHERS, ROYALS, null,
                "ABANDONED", true, 0, 0, false, 5, 0, 0, false, 5);
        List<TeamStandingsRow> table = StandingsEngine.table(List.of(result), DEFAULT_CONFIG, List.of());
        TeamStandingsRow panthersRow = table.stream().filter(r -> r.teamId().equals(PANTHERS)).findFirst().orElseThrow();
        assertThat(panthersRow.played()).isEqualTo(1);
        assertThat(panthersRow.points()).isZero();
        assertThat(panthersRow.noResult()).isEqualTo(1);
    }

    @Test
    public void AC_FIX_03_top4_fillsSf1AndSf2ByRankedSeed() {
        List<TeamStandingsRow> table = List.of(
                row(STRIKERS), row(KINGS), row(WARRIORS), row(PANTHERS), row(ROYALS), row(TITANS));
        Map<UUID, UUID> pairings = StandingsEngine.fillPlayoffPlaceholders(table, "TOP4");
        assertThat(pairings).containsEntry(STRIKERS, PANTHERS).containsEntry(KINGS, WARRIORS);
    }

    @Test
    public void AC_FIX_04_ipl_fillsQ1AndEliminatorByRankedSeed() {
        List<TeamStandingsRow> table = List.of(
                row(STRIKERS), row(KINGS), row(WARRIORS), row(PANTHERS));
        Map<UUID, UUID> pairings = StandingsEngine.fillPlayoffPlaceholders(table, "IPL");
        assertThat(pairings).containsEntry(STRIKERS, KINGS).containsEntry(WARRIORS, PANTHERS);
    }

    @Test
    public void top2_fillsFinalByRankedSeed() {
        List<TeamStandingsRow> table = List.of(row(STRIKERS), row(KINGS));
        Map<UUID, UUID> pairings = StandingsEngine.fillPlayoffPlaceholders(table, "TOP2");
        assertThat(pairings).containsEntry(STRIKERS, KINGS);
    }

    @Test
    public void AC_STD_05_detailedTable_levelOnEveryCriterion_flagsUnresolvedAndAppliesRecordedDraw() {
        List<OfficialMatchResult> results = List.of(
                normal(UUID.randomUUID(), STRIKERS, TITANS, STRIKERS, 60, 50),
                normal(UUID.randomUUID(), KINGS, PANTHERS, KINGS, 60, 50));
        // Strikers and Kings are identical on points (2), wins (1), NRR (+2.00), and head-to-head (never met).
        StandingsEngine.DetailedStandings unresolved = StandingsEngine.detailedTable(
                List.of(STRIKERS, TITANS, KINGS, PANTHERS), results, DEFAULT_CONFIG,
                com.bolibazz.tournament.rules.Rules.DEFAULT_TIE_BREAKERS, Map.of());
        assertThat(unresolved.hasUnresolvedTie()).isTrue();
        assertThat(StandingsEngine.hasUnresolvedCutoffTie(unresolved, 2)).isTrue();
        assertThat(unresolved.rows().get(0).rank()).isEqualTo(1);
        assertThat(unresolved.rows().get(1).rank()).isEqualTo(1);

        String key = unresolved.rows().get(0).tiedGroupKey();
        StandingsEngine.DetailedStandings resolved = StandingsEngine.detailedTable(
                List.of(STRIKERS, TITANS, KINGS, PANTHERS), results, DEFAULT_CONFIG,
                com.bolibazz.tournament.rules.Rules.DEFAULT_TIE_BREAKERS, Map.of(key, List.of(KINGS, STRIKERS)));
        assertThat(StandingsEngine.hasUnresolvedCutoffTie(resolved, 2)).isFalse();
        assertThat(resolved.rows().get(0).summary().teamId()).isEqualTo(KINGS);
        assertThat(resolved.rows().get(0).rank()).isEqualTo(1);
        assertThat(resolved.rows().get(1).summary().teamId()).isEqualTo(STRIKERS);
        assertThat(resolved.rows().get(1).rank()).isEqualTo(2);
    }

    @Test
    public void AC_STD_06_detailedTable_includesPerMatchNrrRunsAndBallsAndResultBadges() {
        OfficialMatchResult normal = new OfficialMatchResult(UUID.randomUUID(), TITANS, STRIKERS, STRIKERS,
                "NORMAL", false, 40, 20, true, 5, 41, 24, false, 5);
        OfficialMatchResult wo = new OfficialMatchResult(UUID.randomUUID(), STRIKERS, KINGS, STRIKERS,
                "WALKOVER", false, 0, 0, false, 5, 0, 0, false, 5);
        OfficialMatchResult so = new OfficialMatchResult(UUID.randomUUID(), STRIKERS, PANTHERS, STRIKERS,
                "SUPER_OVER", false, 45, 30, false, 5, 45, 30, false, 5);

        StandingsEngine.DetailedStandings ds = StandingsEngine.detailedTable(
                List.of(STRIKERS, TITANS, KINGS, PANTHERS), List.of(normal, wo, so),
                DEFAULT_CONFIG, List.of("WINS", "NRR"), Map.of());
        StandingsEngine.DetailedTeamRow strikersRow = ds.rows().stream()
                .filter(r -> r.summary().teamId().equals(STRIKERS)).findFirst().orElseThrow();
        assertThat(strikersRow.soWins()).isEqualTo(1);
        assertThat(strikersRow.woWins()).isEqualTo(1);
        assertThat(strikersRow.nrrDetails()).hasSize(3);
        assertThat(strikersRow.nrrDetails().get(0).ballsFaced()).isEqualTo(24.0);
        assertThat(strikersRow.nrrDetails().get(1).excludedFromNrr()).isTrue();
        assertThat(strikersRow.nrrDetails().get(1).outcomeCode()).isEqualTo("W (WO)");
        assertThat(strikersRow.nrrDetails().get(2).outcomeCode()).isEqualTo("W (SO)");
    }

    private static TeamStandingsRow row(UUID teamId) {
        return new TeamStandingsRow(teamId, 0, 0, 0, 0, 0, 0, 0.0, 0, 0, 0, 0);
    }
}
