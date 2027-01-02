package com.bolibazz.standings.rules;

import static org.assertj.core.api.Assertions.assertThat;

import com.bolibazz.scoring.rules.OfficialMatchResult;
import com.bolibazz.standings.rules.QualificationOutlookEngine.OutlookReport;
import com.bolibazz.standings.rules.QualificationOutlookEngine.RemainingMatch;
import com.bolibazz.standings.rules.StandingsEngine.DetailedStandings;
import com.bolibazz.standings.rules.StandingsEngine.PointsConfig;
import com.bolibazz.tournament.rules.Rules;
import com.bolibazz.tournament.rules.Rules.Format;
import com.bolibazz.tournament.rules.Rules.PlayoffFormat;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class QualificationOutlookExtraBranchTest {

    private static OfficialMatchResult win(UUID a, UUID b, UUID winner, int ra, int rb) {
        return new OfficialMatchResult(UUID.randomUUID(), a, b, winner, "NORMAL", false,
                ra, 30, false, 5, rb, 30, false, 5);
    }

    @Test
    void coversTieFallbackWhenTwoTiesAreLessThanWinPlusLoss() {
        UUID a = UUID.randomUUID();
        UUID b = UUID.randomUUID();
        UUID c = UUID.randomUUID();
        UUID d = UUID.randomUUID();
        UUID e = UUID.randomUUID();
        UUID f = UUID.randomUUID();
        List<UUID> teams = List.of(a, b, c, d, e, f);
        Map<UUID, String> names = Map.of(a, "A", b, "B", c, "C", d, "D", e, "E", f, "F");

        // win=4, tie=1, nr=1, loss=0 -> 2*tie (2) < win+loss (4), triggers canSatisfyWithTieFallback
        PointsConfig cfg = new PointsConfig(4, 1, 1, 0);
        List<OfficialMatchResult> results = List.of(
                win(a, b, a, 60, 50),
                win(a, c, a, 60, 50),
                win(a, d, a, 60, 50),
                win(a, e, a, 60, 50),
                win(b, c, b, 55, 50),
                win(b, d, b, 55, 50),
                win(b, f, b, 55, 50),
                win(c, d, c, 55, 50),
                win(c, f, c, 55, 50),
                win(d, e, d, 55, 50),
                win(d, f, d, 55, 50),
                win(e, f, e, 55, 50));
        DetailedStandings ds = StandingsEngine.detailedTable(teams, results, cfg, Rules.DEFAULT_TIE_BREAKERS, Map.of());
        List<RemainingMatch> rem = List.of(
                new RemainingMatch(UUID.randomUUID(), a, f),
                new RemainingMatch(UUID.randomUUID(), b, e),
                new RemainingMatch(UUID.randomUUID(), c, e));

        OutlookReport report = QualificationOutlookEngine.evaluate(
                Format.LEAGUE_PLAYOFFS, PlayoffFormat.TOP4, 50, 5, cfg, Rules.DEFAULT_TIE_BREAKERS,
                ds, rem, 15, 12, names);
        assertThat(report.teams()).hasSize(6);

        // Tighter top-2 race with same tie-fallback config
        OutlookReport report2 = QualificationOutlookEngine.evaluate(
                Format.LEAGUE_PLAYOFFS, PlayoffFormat.TOP2, 50, 5, cfg, Rules.DEFAULT_TIE_BREAKERS,
                ds, rem, 15, 12, names);
        assertThat(report2.teams()).hasSize(6);
    }

    @Test
    void coversFinishedLeagueWithTies() {
        UUID a = UUID.randomUUID();
        UUID b = UUID.randomUUID();
        UUID c = UUID.randomUUID();
        UUID d = UUID.randomUUID();
        List<UUID> teams = List.of(a, b, c, d);
        Map<UUID, String> names = Map.of(a, "A", b, "B", c, "C", d, "D");
        PointsConfig cfg = new PointsConfig(4, 1, 1, 0);

        List<OfficialMatchResult> done = List.of(
                new OfficialMatchResult(UUID.randomUUID(), a, b, null, "TIE", false, 50, 30, false, 5, 50, 30, false, 5),
                new OfficialMatchResult(UUID.randomUUID(), c, d, null, "TIE", false, 50, 30, false, 5, 50, 30, false, 5),
                new OfficialMatchResult(UUID.randomUUID(), a, c, null, "TIE", false, 50, 30, false, 5, 50, 30, false, 5),
                new OfficialMatchResult(UUID.randomUUID(), b, d, null, "TIE", false, 50, 30, false, 5, 50, 30, false, 5),
                new OfficialMatchResult(UUID.randomUUID(), a, d, null, "TIE", false, 50, 30, false, 5, 50, 30, false, 5),
                new OfficialMatchResult(UUID.randomUUID(), b, c, null, "TIE", false, 50, 30, false, 5, 50, 30, false, 5));
        DetailedStandings ds = StandingsEngine.detailedTable(teams, done, cfg, List.of("WINS", "NRR"), Map.of());
        OutlookReport report = QualificationOutlookEngine.evaluate(
                Format.LEAGUE_PLAYOFFS, PlayoffFormat.TOP2, 50, 5, cfg, List.of("WINS", "NRR"),
                ds, List.of(), 6, 6, names);
        assertThat(report.teams()).hasSize(4);
    }
}
