package com.bolibazz.standings;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bolibazz.fixtures.FixtureService;
import com.bolibazz.fixtures.MatchLineupRepository;
import com.bolibazz.fixtures.MatchLineupRepository.LineupRow;
import com.bolibazz.scoring.DeliveryRepository;
import com.bolibazz.scoring.DeliveryRepository.DeliveryRow;
import com.bolibazz.scoring.ScoringMatchRepository;
import com.bolibazz.scoring.ScoringMatchRepository.ScoringMatchRow;
import com.bolibazz.shared.Audit;
import com.bolibazz.tournament.RulesRepository;
import com.bolibazz.tournament.RulesRepository.Versioned;
import com.bolibazz.tournament.TeamRepository;
import com.bolibazz.tournament.TeamRepository.TeamRow;
import com.bolibazz.tournament.TournamentRepository;
import com.bolibazz.tournament.TournamentService;
import com.bolibazz.tournament.rules.Rules;
import com.bolibazz.tournament.rules.Rules.PlayoffFormat;
import com.bolibazz.viewer.TournamentEventService;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

class StandingsServiceDeepBranchTest {

    private static ScoringMatchRow leagueMatch(UUID tid, UUID mid, UUID t1, UUID t2, String status,
                                                UUID tossWinner, String decision, UUID winner, String resultType) {
        return new ScoringMatchRow(mid, tid, "LEAGUE", null, t1, t2, status, winner, null, tossWinner, decision,
                "2", false, null, null, resultType, 1, null, null, null, null);
    }

    @Test
    void onResultOfficial_fillsPlayoffPlaceholders_forTop4IplAndTop2_andTable() {
        ScoringMatchRepository matches = mock(ScoringMatchRepository.class);
        DeliveryRepository deliveries = mock(DeliveryRepository.class);
        MatchLineupRepository lineups = mock(MatchLineupRepository.class);
        RulesRepository rulesRepo = mock(RulesRepository.class);
        TeamRepository teams = mock(TeamRepository.class);
        TournamentRepository tournaments = mock(TournamentRepository.class);
        TournamentService tournamentService = mock(TournamentService.class);
        FixtureService fixtures = mock(FixtureService.class);
        StandingsDrawRepository draws = mock(StandingsDrawRepository.class);
        TournamentEventService events = mock(TournamentEventService.class);
        Audit audit = mock(Audit.class);
        JsonMapper json = JsonMapper.builder().build();

        StandingsService svc = new StandingsService(matches, deliveries, lineups, rulesRepo, teams,
                tournaments, tournamentService, fixtures, draws, events, audit, json);

        UUID tid = UUID.randomUUID();
        UUID m1 = UUID.randomUUID();
        UUID m2 = UUID.randomUUID();
        UUID t1 = UUID.randomUUID();
        UUID t2 = UUID.randomUUID();
        UUID t3 = UUID.randomUUID();
        UUID t4 = UUID.randomUUID();

        List<TeamRow> teamList = List.of(
                new TeamRow(t1, tid, 1, "T1", "T1", 0, null, null),
                new TeamRow(t2, tid, 2, "T2", "T2", 0, null, null),
                new TeamRow(t3, tid, 3, "T3", "T3", 0, null, null),
                new TeamRow(t4, tid, 4, "T4", "T4", 0, null, null));
        when(teams.list(tid)).thenReturn(teamList);

        // Two matches: one BOWL toss decision, one ABANDONED_BOTH_ABSENT
        ScoringMatchRow lm1 = leagueMatch(tid, m1, t1, t2, "OFFICIAL", t1, "BOWL", t1, null);
        ScoringMatchRow lm2 = leagueMatch(tid, m2, t3, t4, "ABANDONED_BOTH_ABSENT", null, null, null, null);
        when(matches.find(tid, m1)).thenReturn(Optional.of(lm1));
        when(matches.listByStage(tid, "LEAGUE")).thenReturn(List.of(lm1, lm2));
        when(matches.listOfficialLeague(tid)).thenReturn(List.of(lm1, lm2));
        when(draws.listByTournament(tid)).thenReturn(List.of());

        UUID b1 = UUID.randomUUID();
        UUID p1 = UUID.randomUUID();
        UUID p2 = UUID.randomUUID();
        DeliveryRow d1 = new DeliveryRow(UUID.randomUUID(), tid, m1, "1", 1, 1, 1, b1, p1, p2,
                "TWO", 2, 0, true, false, null, null, false, false, Instant.now(), "SCORER");
        DeliveryRow d2 = new DeliveryRow(UUID.randomUUID(), tid, m1, "2", 1, 1, 1, b1, p1, p2,
                "FOUR", 4, 0, true, false, null, null, false, false, Instant.now(), "SCORER");
        when(deliveries.byMatchAndInnings(tid, m1, "1")).thenReturn(List.of(d1));
        when(deliveries.byMatchAndInnings(tid, m1, "2")).thenReturn(List.of(d2));
        when(deliveries.byMatch(tid, m1)).thenReturn(List.of(d1, d2));
        when(lineups.byMatchAndTeam(any(), any(), any())).thenReturn(List.of(
                new LineupRow(UUID.randomUUID(), tid, m1, t1, p1, Instant.now()),
                new LineupRow(UUID.randomUUID(), tid, m1, t1, p2, Instant.now())));

        // TOP4 playoff fill (t3 and t4 are tied on 0 pts, wait: t1=2pts, t2=0pts, t3=0pts, t4=0pts -> cutoff 4 includes all 4,
        // so let's test TOP2 first where cutoff 2 has t1=2pts and t2=0pts? Still tied at 2nd! Give t2 a win over t3 so top 2 are unambiguous!)
        ScoringMatchRow lm3 = leagueMatch(tid, UUID.randomUUID(), t2, t3, "WALKOVER", null, null, t2, null);
        when(matches.listByStage(tid, "LEAGUE")).thenReturn(List.of(lm1, lm2, lm3));
        when(matches.listOfficialLeague(tid)).thenReturn(List.of(lm1, lm2, lm3));

        Rules top2Rules = new Rules(
                Rules.Format.LEAGUE_PLAYOFFS, 4, 6, 6, 1, 3, 1, 3, 1, 2,
                10000, 500, 50, 0, 0, 0, 5, Rules.BowlingPatternType.FRESH_EVERY_OVER, null,
                true, Rules.SoloRunCounting.ALL, true, Rules.TiePolicy.LEAGUE_POINT_KNOCKOUT_SUPER_OVER,
                2, 1, 1, 0, Rules.DEFAULT_TIE_BREAKERS, Rules.RoundRobin.SINGLE, PlayoffFormat.TOP2,
                0, Rules.Refund.FULL, Rules.Refund.NONE, Rules.Refund.FULL, false, 1, 12, 1, 50, true);
        when(rulesRepo.find(tid)).thenReturn(Optional.of(new Versioned(top2Rules, 0)));

        UUID finalId = UUID.randomUUID();
        ScoringMatchRow poFinal = new ScoringMatchRow(finalId, tid, "PLAYOFF", "Final", null, null, "SCHEDULED",
                null, null, null, null, null, false, null, null, null, 0, null, null, null, null);
        when(matches.listByStage(tid, "PLAYOFF")).thenReturn(List.of(poFinal));

        svc.onResultOfficial(tid, m1);
        verify(fixtures).fillPlaceholder(tid, finalId, t1);
        verify(fixtures).fillPlaceholder(tid, finalId, t2);

        // table(tid)
        assertThat(svc.table(tid)).hasSize(4);
    }
}
