package com.bolibazz.standings.rules;

import static org.assertj.core.api.Assertions.assertThat;

import com.bolibazz.standings.rules.QualificationOutlookEngine.OutlookReport;
import com.bolibazz.standings.rules.QualificationOutlookEngine.OutlookStatus;
import com.bolibazz.standings.rules.QualificationOutlookEngine.RemainingMatch;
import com.bolibazz.standings.rules.StandingsEngine.DetailedStandings;
import com.bolibazz.standings.rules.StandingsEngine.DetailedTeamRow;
import com.bolibazz.standings.rules.StandingsEngine.PointsConfig;
import com.bolibazz.tournament.rules.Rules.Format;
import com.bolibazz.tournament.rules.Rules.PlayoffFormat;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class QualificationOutlookDeepTest {

    private static DetailedTeamRow row(UUID id, int played, int won, int pts, double nrr, int rank, String tiedKey) {
        TeamStandingsRow s = new TeamStandingsRow(id, played, won, played - won, 0, 0, pts, nrr,
                100, 30.0, 90, 30.0);
        return new DetailedTeamRow(s, rank, 0, 0, 0, 0, tiedKey, false, List.of());
    }

    @Test
    void outlookEngine_coversInactiveCompletedTieFallbackAndFlowBranches() {
        UUID t1 = UUID.randomUUID();
        UUID t2 = UUID.randomUUID();
        UUID t3 = UUID.randomUUID();
        UUID t4 = UUID.randomUUID();
        UUID t5 = UUID.randomUUID();
        UUID t6 = UUID.randomUUID();
        PointsConfig cfg = new PointsConfig(2, 1, 1, 0);
        List<String> tb = List.of("POINTS", "WINS", "NRR", "HEAD_TO_HEAD", "DRAW");
        Map<UUID, String> names = Map.of(t1, "A", t2, "B", t3, "C", t4, "D", t5, "E", t6, "F");

        DetailedStandings twoTeams = new DetailedStandings(List.of(
                row(t1, 1, 1, 2, 1.0, 1, null),
                row(t2, 1, 0, 0, -1.0, 2, null)), false, Map.of());

        // KNOCKOUT & below threshold & n < cutoff
        assertThat(QualificationOutlookEngine.evaluate(Format.KNOCKOUT, PlayoffFormat.TOP4, 50, 5, cfg, tb,
                twoTeams, List.of(), 1, 1, names).active()).isFalse();
        assertThat(QualificationOutlookEngine.evaluate(Format.LEAGUE, PlayoffFormat.TOP4, 50, 5, cfg, tb,
                twoTeams, List.of(), 10, 1, names).active()).isFalse();
        assertThat(QualificationOutlookEngine.evaluate(Format.LEAGUE_PLAYOFFS, PlayoffFormat.TOP4, 50, 5, cfg, tb,
                twoTeams, List.of(), 2, 2, names).active()).isFalse();

        // edges.isEmpty() with MAY_NEED_DRAW, QUALIFIED, ELIMINATED (LEAGUE & LEAGUE_PLAYOFFS)
        DetailedStandings tiedCutoff = new DetailedStandings(List.of(
                row(t1, 3, 2, 4, 1.0, 1, "TIE_1"),
                row(t2, 3, 2, 4, 1.0, 1, "TIE_1"),
                row(t3, 3, 1, 2, 0.0, 3, null),
                row(t4, 3, 0, 0, -1.0, 4, null)), true, Map.of("TIE_1", List.of(t1, t2)));
        OutlookReport leagueTied = QualificationOutlookEngine.evaluate(Format.LEAGUE, PlayoffFormat.TOP4, 50, 5, cfg, tb,
                tiedCutoff, List.of(), 6, 6, names);
        assertThat(leagueTied.teams().get(0).status()).isEqualTo(OutlookStatus.MAY_NEED_DRAW);
        assertThat(leagueTied.teams().get(2).status()).isEqualTo(OutlookStatus.ELIMINATED);

        DetailedStandings resolved = new DetailedStandings(List.of(
                row(t1, 3, 3, 6, 1.5, 1, null),
                row(t2, 3, 2, 4, 0.5, 2, null),
                row(t3, 3, 1, 2, -0.5, 3, null),
                row(t4, 3, 0, 0, -1.5, 4, null)), false, Map.of());
        OutlookReport top2Done = QualificationOutlookEngine.evaluate(Format.LEAGUE_PLAYOFFS, PlayoffFormat.TOP2, 50, 5, cfg, tb,
                resolved, List.of(), 6, 6, names);
        assertThat(top2Done.teams().get(0).status()).isEqualTo(OutlookStatus.QUALIFIED);
        assertThat(top2Done.teams().get(2).status()).isEqualTo(OutlookStatus.ELIMINATED);

        // Active edges: triggers canTeamQualify, isTeamGuaranteed, searchPassSubset, searchAllowedSubsets, tieFallback
        PointsConfig tieLessCfg = new PointsConfig(3, 1, 1, 0);
        DetailedStandings midSeason = new DetailedStandings(List.of(
                row(t1, 4, 4, 12, 2.0, 1, null),
                row(t2, 4, 3, 9, 1.0, 2, null),
                row(t3, 4, 2, 6, 0.2, 3, null),
                row(t4, 4, 2, 6, -0.2, 4, null),
                row(t5, 4, 1, 3, -1.0, 5, null),
                row(t6, 4, 0, 0, -2.0, 6, null)), false, Map.of());
        List<RemainingMatch> rem = List.of(
                new RemainingMatch(UUID.randomUUID(), t2, t3),
                new RemainingMatch(UUID.randomUUID(), t3, t4),
                new RemainingMatch(UUID.randomUUID(), t4, t5),
                new RemainingMatch(UUID.randomUUID(), t5, t6),
                new RemainingMatch(UUID.randomUUID(), t2, t4),
                new RemainingMatch(UUID.randomUUID(), t3, t5));
        OutlookReport midReport = QualificationOutlookEngine.evaluate(Format.LEAGUE_PLAYOFFS, PlayoffFormat.TOP2, 20, 5,
                tieLessCfg, List.of("POINTS", "WINS"), midSeason, rem, 15, 9, names);
        assertThat(midReport.active()).isTrue();
        assertThat(midReport.teams()).hasSize(6);

        // Trigger canSatisfyWithTieFallback: t1 (x) has 3 pts, cutoff=2 (allowedPass=1), t2/t3/t4 each have 1 pt and play each other.
        // Win=3, Tie=1, Loss=0 => 2*1 < 3+0. Uncapping 1 team (t2) leaves t3 vs t4; win gives 4>3, tie gives 2<=3!
        DetailedStandings tieFallbackStandings = new DetailedStandings(List.of(
                row(t1, 3, 1, 3, 1.0, 1, null),
                row(t2, 1, 0, 1, 0.0, 2, null),
                row(t3, 1, 0, 1, 0.0, 3, null),
                row(t4, 1, 0, 1, 0.0, 4, null)), false, Map.of());
        List<RemainingMatch> tieRem = List.of(
                new RemainingMatch(UUID.randomUUID(), t2, t3),
                new RemainingMatch(UUID.randomUUID(), t3, t4),
                new RemainingMatch(UUID.randomUUID(), t2, t4));
        OutlookReport tieFallbackReport = QualificationOutlookEngine.evaluate(Format.LEAGUE_PLAYOFFS, PlayoffFormat.TOP2, 20, 5,
                tieLessCfg, List.of("POINTS", "WINS"), tieFallbackStandings, tieRem, 6, 3, names);
        assertThat(tieFallbackReport.active()).isTrue();
        assertThat(tieFallbackReport.teams().get(0).status()).isNotEqualTo(OutlookStatus.ELIMINATED);
    }
}
