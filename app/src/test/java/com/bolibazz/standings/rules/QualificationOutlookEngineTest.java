package com.bolibazz.standings.rules;

import static org.assertj.core.api.Assertions.assertThat;

import com.bolibazz.scoring.rules.OfficialMatchResult;
import com.bolibazz.standings.rules.StandingsEngine;
import com.bolibazz.standings.rules.StandingsEngine.DetailedStandings;
import com.bolibazz.standings.rules.StandingsEngine.PointsConfig;
import com.bolibazz.standings.rules.QualificationOutlookEngine.OutlookReport;
import com.bolibazz.standings.rules.QualificationOutlookEngine.OutlookStatus;
import com.bolibazz.standings.rules.QualificationOutlookEngine.RemainingMatch;
import com.bolibazz.standings.rules.QualificationOutlookEngine.TeamOutlook;
import com.bolibazz.tournament.rules.Rules;
import com.bolibazz.tournament.rules.Rules.Format;
import com.bolibazz.tournament.rules.Rules.PlayoffFormat;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;
import java.util.stream.Collectors;
import org.testng.annotations.Test;

/** AC-QUA-01 to 07, E-51, E-52, P-20, P-21. */
public class QualificationOutlookEngineTest {

    private static final UUID STRIKERS = UUID.randomUUID();
    private static final UUID KINGS = UUID.randomUUID();
    private static final UUID WARRIORS = UUID.randomUUID();
    private static final UUID PANTHERS = UUID.randomUUID();
    private static final UUID ROYALS = UUID.randomUUID();
    private static final UUID TITANS = UUID.randomUUID();

    private static final List<UUID> SIX_TEAMS = List.of(STRIKERS, KINGS, WARRIORS, PANTHERS, ROYALS, TITANS);
    private static final Map<UUID, String> NAMES = Map.of(
            STRIKERS, "Strikers", KINGS, "Kings", WARRIORS, "Warriors",
            PANTHERS, "Panthers", ROYALS, "Royals", TITANS, "Titans");
    private static final PointsConfig CFG = new PointsConfig(2, 1, 1, 0);

    private static OfficialMatchResult win(UUID a, UUID b, UUID winner, int runsA, int runsB) {
        return new OfficialMatchResult(UUID.randomUUID(), a, b, winner, "NORMAL", false,
                runsA, 30, false, 5, runsB, 30, false, 5);
    }

    /** Worked example from decision-log.md & AC-QUA-02..05 (12 of 15 matches played). */
    private static List<OfficialMatchResult> twelveMatchesResults() {
        return List.of(
                // Strikers (8 pts): beat Kings, Warriors, Panthers, Royals (lost none yet; plays Titans last)
                win(STRIKERS, KINGS, STRIKERS, 60, 50),
                win(STRIKERS, WARRIORS, STRIKERS, 60, 50),
                win(STRIKERS, PANTHERS, STRIKERS, 60, 50),
                win(STRIKERS, ROYALS, STRIKERS, 60, 50),
                // Kings (6 pts): beat Warriors, Royals, Titans (lost to Strikers; plays Panthers last)
                win(KINGS, WARRIORS, KINGS, 55, 50),
                win(KINGS, ROYALS, KINGS, 55, 50),
                win(KINGS, TITANS, KINGS, 55, 50),
                // Warriors (4 pts): beat Panthers, Titans (lost to Strikers, Kings; plays Royals last)
                win(WARRIORS, PANTHERS, WARRIORS, 55, 45),
                win(WARRIORS, TITANS, WARRIORS, 55, 45),
                // Panthers (4 pts): beat Royals, Titans (lost to Strikers, Warriors; plays Kings last)
                win(PANTHERS, ROYALS, PANTHERS, 52, 48),
                win(PANTHERS, TITANS, PANTHERS, 52, 48),
                // Royals (2 pts): beat Titans (lost to Strikers, Kings, Panthers; plays Warriors last)
                win(ROYALS, TITANS, ROYALS, 50, 45));
    }

    @Test
    public void AC_QUA_01_inactiveBeforeThreshold_activeAtThreshold() {
        List<OfficialMatchResult> seven = twelveMatchesResults().subList(0, 7);
        DetailedStandings ds = StandingsEngine.detailedTable(SIX_TEAMS, seven, CFG, Rules.DEFAULT_TIE_BREAKERS, Map.of());
        OutlookReport before = QualificationOutlookEngine.evaluate(
                Format.LEAGUE_PLAYOFFS, PlayoffFormat.TOP4, 50, 5, CFG, Rules.DEFAULT_TIE_BREAKERS,
                ds, List.of(), 15, 7, NAMES);
        assertThat(before.active()).isFalse();
        assertThat(before.requiredMatches()).isEqualTo(8);

        List<OfficialMatchResult> eight = twelveMatchesResults().subList(0, 8);
        DetailedStandings ds8 = StandingsEngine.detailedTable(SIX_TEAMS, eight, CFG, Rules.DEFAULT_TIE_BREAKERS, Map.of());
        OutlookReport at = QualificationOutlookEngine.evaluate(
                Format.LEAGUE_PLAYOFFS, PlayoffFormat.TOP4, 50, 5, CFG, Rules.DEFAULT_TIE_BREAKERS,
                ds8, List.of(new RemainingMatch(UUID.randomUUID(), STRIKERS, TITANS)), 15, 8, NAMES);
        assertThat(at.active()).isTrue();
        assertThat(at.teams()).hasSize(6);
    }

    @Test
    public void AC_QUA_02_03_07_workedExampleTop4_statusesDependenciesAndNrrHint() {
        List<OfficialMatchResult> results = twelveMatchesResults();
        DetailedStandings ds = StandingsEngine.detailedTable(SIX_TEAMS, results, CFG, Rules.DEFAULT_TIE_BREAKERS, Map.of());
        List<RemainingMatch> rem = List.of(
                new RemainingMatch(UUID.randomUUID(), STRIKERS, TITANS),
                new RemainingMatch(UUID.randomUUID(), KINGS, PANTHERS),
                new RemainingMatch(UUID.randomUUID(), WARRIORS, ROYALS));

        OutlookReport report = QualificationOutlookEngine.evaluate(
                Format.LEAGUE_PLAYOFFS, PlayoffFormat.TOP4, 50, 5, CFG, Rules.DEFAULT_TIE_BREAKERS,
                ds, rem, 15, 12, NAMES);
        Map<UUID, TeamOutlook> byTeam = report.teams().stream()
                .collect(Collectors.toMap(TeamOutlook::teamId, t -> t));

        assertThat(byTeam.get(STRIKERS).status()).isEqualTo(OutlookStatus.QUALIFIED);
        assertThat(byTeam.get(KINGS).status()).isEqualTo(OutlookStatus.QUALIFIED);
        assertThat(byTeam.get(TITANS).status()).isEqualTo(OutlookStatus.ELIMINATED);
        assertThat(byTeam.get(WARRIORS).status()).isEqualTo(OutlookStatus.IN_CONTENTION);
        assertThat(byTeam.get(WARRIORS).winsNeededToGuarantee()).isEqualTo(1);
        assertThat(byTeam.get(PANTHERS).status()).isEqualTo(OutlookStatus.IN_CONTENTION);
        assertThat(byTeam.get(PANTHERS).winsNeededToGuarantee()).isEqualTo(1);
        assertThat(byTeam.get(ROYALS).status()).isEqualTo(OutlookStatus.IN_CONTENTION);
        assertThat(byTeam.get(ROYALS).winsNeededToGuarantee()).isNull();
        assertThat(byTeam.get(ROYALS).mayComeDownToNrr()).isTrue();
        // P-20 / AC-QUA-07: Royals behind Warriors/Panthers on NRR gets concrete batting-first & chase margins
        assertThat(byTeam.get(ROYALS).nrrMarginHint()).isNotNull();
        assertThat(byTeam.get(ROYALS).nrrMarginHint().referenceScore()).isEqualTo(50);
    }

    @Test
    public void AC_QUA_04_warriorsVsRoyalsNoResult_qualifiesWarriorsAndEliminatesRoyals() {
        List<OfficialMatchResult> results = new ArrayList<>(twelveMatchesResults());
        results.add(new OfficialMatchResult(UUID.randomUUID(), WARRIORS, ROYALS, null, "ABANDONED", false,
                0, 0, false, 5, 0, 0, false, 5));
        DetailedStandings ds = StandingsEngine.detailedTable(SIX_TEAMS, results, CFG, Rules.DEFAULT_TIE_BREAKERS, Map.of());
        List<RemainingMatch> rem = List.of(
                new RemainingMatch(UUID.randomUUID(), STRIKERS, TITANS),
                new RemainingMatch(UUID.randomUUID(), KINGS, PANTHERS));

        OutlookReport report = QualificationOutlookEngine.evaluate(
                Format.LEAGUE_PLAYOFFS, PlayoffFormat.TOP4, 50, 5, CFG, Rules.DEFAULT_TIE_BREAKERS,
                ds, rem, 15, 13, NAMES);
        Map<UUID, TeamOutlook> byTeam = report.teams().stream()
                .collect(Collectors.toMap(TeamOutlook::teamId, t -> t));

        assertThat(byTeam.get(WARRIORS).status()).isEqualTo(OutlookStatus.QUALIFIED);
        assertThat(byTeam.get(ROYALS).status()).isEqualTo(OutlookStatus.ELIMINATED);
    }

    @Test
    public void AC_QUA_05_top2Final_cutoffTwo_kingsInContention() {
        List<OfficialMatchResult> results = twelveMatchesResults();
        DetailedStandings ds = StandingsEngine.detailedTable(SIX_TEAMS, results, CFG, Rules.DEFAULT_TIE_BREAKERS, Map.of());
        List<RemainingMatch> rem = List.of(
                new RemainingMatch(UUID.randomUUID(), STRIKERS, TITANS),
                new RemainingMatch(UUID.randomUUID(), KINGS, PANTHERS),
                new RemainingMatch(UUID.randomUUID(), WARRIORS, ROYALS));

        OutlookReport report = QualificationOutlookEngine.evaluate(
                Format.LEAGUE_PLAYOFFS, PlayoffFormat.TOP2, 50, 5, CFG, Rules.DEFAULT_TIE_BREAKERS,
                ds, rem, 15, 12, NAMES);
        Map<UUID, TeamOutlook> byTeam = report.teams().stream()
                .collect(Collectors.toMap(TeamOutlook::teamId, t -> t));

        assertThat(byTeam.get(STRIKERS).status()).isEqualTo(OutlookStatus.QUALIFIED);
        assertThat(byTeam.get(KINGS).status()).isEqualTo(OutlookStatus.IN_CONTENTION);
    }

    @Test
    public void AC_QUA_06_levelAtCutoffAfterFinalRound_showsMayNeedDraw() {
        // 4 teams, 2-team final: A(4), D(0), B(2, tied with C on all criteria), C(2)
        List<UUID> four = List.of(STRIKERS, KINGS, WARRIORS, TITANS);
        List<OfficialMatchResult> results = List.of(
                win(STRIKERS, KINGS, STRIKERS, 60, 50),
                win(STRIKERS, WARRIORS, STRIKERS, 60, 50),
                win(STRIKERS, TITANS, STRIKERS, 60, 50),
                win(KINGS, TITANS, KINGS, 60, 50),
                win(WARRIORS, TITANS, WARRIORS, 60, 50),
                new OfficialMatchResult(UUID.randomUUID(), KINGS, WARRIORS, null, "SHARED_POINT", false,
                        50, 30, false, 5, 50, 30, false, 5));
        DetailedStandings ds = StandingsEngine.detailedTable(four, results, CFG, Rules.DEFAULT_TIE_BREAKERS, Map.of());
        OutlookReport report = QualificationOutlookEngine.evaluate(
                Format.LEAGUE_PLAYOFFS, PlayoffFormat.TOP2, 50, 5, CFG, Rules.DEFAULT_TIE_BREAKERS,
                ds, List.of(), 6, 6, NAMES);
        Map<UUID, TeamOutlook> byTeam = report.teams().stream()
                .collect(Collectors.toMap(TeamOutlook::teamId, t -> t));

        assertThat(byTeam.get(KINGS).status()).isEqualTo(OutlookStatus.MAY_NEED_DRAW);
        assertThat(byTeam.get(WARRIORS).status()).isEqualTo(OutlookStatus.MAY_NEED_DRAW);
    }

    @Test
    public void P21_leagueOnlyUsesTitleLabels_knockoutIsInactive() {
        List<OfficialMatchResult> results = twelveMatchesResults();
        DetailedStandings ds = StandingsEngine.detailedTable(SIX_TEAMS, results, CFG, Rules.DEFAULT_TIE_BREAKERS, Map.of());
        List<RemainingMatch> rem = List.of(
                new RemainingMatch(UUID.randomUUID(), STRIKERS, TITANS),
                new RemainingMatch(UUID.randomUUID(), KINGS, PANTHERS),
                new RemainingMatch(UUID.randomUUID(), WARRIORS, ROYALS));

        OutlookReport leagueOnly = QualificationOutlookEngine.evaluate(
                Format.LEAGUE, PlayoffFormat.TOP4, 50, 5, CFG, Rules.DEFAULT_TIE_BREAKERS,
                ds, rem, 15, 12, NAMES);
        Map<UUID, TeamOutlook> byTeam = leagueOnly.teams().stream()
                .collect(Collectors.toMap(TeamOutlook::teamId, t -> t));
        // Before Strikers play Titans, Kings (6 pts, 1 left -> max 8) can still tie Strikers (8 pts).
        assertThat(byTeam.get(STRIKERS).statusLabel()).isEqualTo("Can still finish 1st");
        assertThat(byTeam.get(KINGS).statusLabel()).isEqualTo("Can still finish 1st");
        assertThat(byTeam.get(WARRIORS).statusLabel()).isEqualTo("Can't finish 1st");

        // Once Strikers beat Titans (10 pts > Kings' max 8), Strikers are guaranteed Champions.
        List<OfficialMatchResult> afterWin = new ArrayList<>(results);
        afterWin.add(win(STRIKERS, TITANS, STRIKERS, 60, 45));
        DetailedStandings dsAfter = StandingsEngine.detailedTable(SIX_TEAMS, afterWin, CFG, Rules.DEFAULT_TIE_BREAKERS, Map.of());
        OutlookReport leagueChampions = QualificationOutlookEngine.evaluate(
                Format.LEAGUE, PlayoffFormat.TOP4, 50, 5, CFG, Rules.DEFAULT_TIE_BREAKERS,
                dsAfter, rem.subList(1, 3), 15, 13, NAMES);
        Map<UUID, TeamOutlook> byTeamAfter = leagueChampions.teams().stream()
                .collect(Collectors.toMap(TeamOutlook::teamId, t -> t));
        assertThat(byTeamAfter.get(STRIKERS).statusLabel()).isEqualTo("Champions");

        OutlookReport ko = QualificationOutlookEngine.evaluate(
                Format.KNOCKOUT, PlayoffFormat.TOP4, 50, 5, CFG, Rules.DEFAULT_TIE_BREAKERS,
                ds, List.of(), 5, 3, NAMES);
        assertThat(ko.active()).isFalse();
    }

    @Test
    public void E52_crossChecksBruteForceOnSmallLeagues_andScalesTo32TeamsWithinBudget() {
        // Cross-check max-flow solver against brute-force enumeration across random 5-team mid-league states.
        List<UUID> five = List.of(STRIKERS, KINGS, WARRIORS, PANTHERS, ROYALS);
        Random rng = new Random(42);
        List<int[]> allPairs = new ArrayList<>();
        for (int i = 0; i < 5; i++) {
            for (int j = i + 1; j < 5; j++) {
                allPairs.add(new int[]{i, j});
            }
        }
        for (int trial = 0; trial < 10; trial++) {
            List<OfficialMatchResult> played = new ArrayList<>();
            List<RemainingMatch> rem = new ArrayList<>();
            for (int m = 0; m < allPairs.size(); m++) {
                UUID a = five.get(allPairs.get(m)[0]);
                UUID b = five.get(allPairs.get(m)[1]);
                if (m < 4 + (trial % 3)) {
                    int r = rng.nextInt(3);
                    if (r == 0) played.add(win(a, b, a, 55, 50));
                    else if (r == 1) played.add(win(a, b, b, 50, 55));
                    else played.add(new OfficialMatchResult(UUID.randomUUID(), a, b, null, "SHARED_POINT", false,
                            50, 30, false, 5, 50, 30, false, 5));
                } else {
                    rem.add(new RemainingMatch(UUID.randomUUID(), a, b));
                }
            }
            DetailedStandings ds = StandingsEngine.detailedTable(five, played, CFG, List.of("NRR"), Map.of());
            OutlookReport fast = QualificationOutlookEngine.evaluate(
                    Format.LEAGUE_PLAYOFFS, PlayoffFormat.TOP4, 40, 5, CFG, List.of("NRR"),
                    ds, rem, 10, played.size(), NAMES);
            Map<UUID, OutlookStatus> exact = QualificationOutlookBruteForce.statuses(
                    4, CFG, ds.rows().stream().map(StandingsEngine.DetailedTeamRow::summary).toList(), rem);
            for (TeamOutlook t : fast.teams()) {
                assertThat(t.status()).as("trial %d team %s", trial, t.teamId()).isEqualTo(exact.get(t.teamId()));
            }
        }

        // Performance check at C-63 upper bound: 32 teams, double round-robin (992 matches), 50% Official (496 left).
        List<UUID> thirtyTwo = new ArrayList<>();
        for (int i = 0; i < 32; i++) thirtyTwo.add(UUID.randomUUID());
        List<OfficialMatchResult> played32 = new ArrayList<>();
        List<RemainingMatch> rem32 = new ArrayList<>();
        for (int round = 0; round < 2; round++) {
            for (int i = 0; i < 32; i++) {
                for (int j = i + 1; j < 32; j++) {
                    UUID a = thirtyTwo.get(i);
                    UUID b = thirtyTwo.get(j);
                    if (round == 0) {
                        played32.add(win(a, b, i < j ? a : b, 55, 50));
                    } else {
                        rem32.add(new RemainingMatch(UUID.randomUUID(), a, b));
                    }
                }
            }
        }
        DetailedStandings ds32 = StandingsEngine.detailedTable(
                thirtyTwo, played32, CFG, Rules.DEFAULT_TIE_BREAKERS, Map.of());
        long startNs = System.nanoTime();
        OutlookReport r32 = QualificationOutlookEngine.evaluate(
                Format.LEAGUE_PLAYOFFS, PlayoffFormat.TOP4, 50, 5, CFG, Rules.DEFAULT_TIE_BREAKERS,
                ds32, rem32, 992, 496, Map.of());
        long elapsedMs = (System.nanoTime() - startNs) / 1_000_000;
        assertThat(r32.active()).isTrue();
        assertThat(r32.teams()).hasSize(32);
        assertThat(elapsedMs).isLessThan(1500L);
    }
}
