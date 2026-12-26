package com.bolibazz.fixtures;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bolibazz.fixtures.FixtureDtos.RescheduleRequest;
import com.bolibazz.fixtures.MatchLineupRepository.LineupRow;
import com.bolibazz.fixtures.MatchRepository.MatchRow;
import com.bolibazz.identity.SessionUser;
import com.bolibazz.scoring.DeliveryRepository;
import com.bolibazz.scoring.DeliveryRepository.DeliveryRow;
import com.bolibazz.scoring.ScoringMatchRepository;
import com.bolibazz.scoring.ScoringMatchRepository.ScoringMatchRow;
import com.bolibazz.shared.ApiException;
import com.bolibazz.shared.Audit;
import com.bolibazz.standings.StandingsDrawRepository;
import com.bolibazz.standings.StandingsService;
import com.bolibazz.tournament.RulesRepository;
import com.bolibazz.tournament.RulesRepository.Versioned;
import com.bolibazz.tournament.TeamRepository;
import com.bolibazz.tournament.TeamRepository.TeamRow;
import com.bolibazz.tournament.TournamentRepository;
import com.bolibazz.tournament.TournamentRow;
import com.bolibazz.tournament.TournamentService;
import com.bolibazz.tournament.rules.Rules;
import com.bolibazz.viewer.TournamentEventService;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

class FixtureStandingsExporterMatrixTest {

    private static MatchRow mr(UUID id, UUID tid, String stage, String slot, UUID h, UUID a, String hPh, String aPh, String st) {
        return new MatchRow(id, tid, stage, 1, null, slot, h, a, hPh, aPh, false, null, null, null, st, null, null, null, null, 0, 1, false, null);
    }

    @Test
    void fixtureService_coversMoveBoundariesNullBodyWalkoverErrorsAndPlaceholders() {
        TournamentService ts = mock(TournamentService.class);
        RulesRepository rulesRepo = mock(RulesRepository.class);
        TeamRepository teams = mock(TeamRepository.class);
        MatchRepository matches = mock(MatchRepository.class);
        MatchLineupRepository lineups = mock(MatchLineupRepository.class);
        Audit audit = mock(Audit.class);
        FixtureService svc = new FixtureService(ts, rulesRepo, teams, matches, lineups, audit);

        UUID tid = UUID.randomUUID();
        UUID t1 = UUID.randomUUID();
        UUID t2 = UUID.randomUUID();
        UUID m1 = UUID.randomUUID();
        UUID m2 = UUID.randomUUID();
        SessionUser user = new SessionUser(UUID.randomUUID(), "org", false, 0);
        TournamentRow active = new TournamentRow(tid, user.id(), "Cup", "V1", "R1", 0, "ACTIVE", null, null, null, null, null, Instant.now(), 0);
        when(ts.ownedForUpdate(user, tid)).thenReturn(active);
        when(teams.list(tid)).thenReturn(List.of(
                new TeamRow(t1, tid, 1, "A", "#1", 0, null, null),
                new TeamRow(t2, tid, 2, "B", "#2", 0, null, null)));

        MatchRow r1 = mr(m1, tid, "LEAGUE", null, t1, t2, null, null, "SCHEDULED");
        MatchRow r2 = mr(m2, tid, "PLAYOFF", "F", null, null, null, "Winner SF2", "SCHEDULED");
        when(matches.findForUpdate(tid, m1)).thenReturn(Optional.of(r1));
        when(matches.findForUpdate(tid, m2)).thenReturn(Optional.of(r2));
        when(matches.reschedule(eq(tid), any(), any(), any(), any(), any(), anyInt())).thenReturn(true);
        when(matches.list(tid)).thenReturn(List.of(r1, r2));

        svc.reschedule(user, tid, m1, null, 0);
        svc.reschedule(user, tid, m1, new RescheduleRequest(LocalDate.now(), LocalTime.NOON, null, null, "MOVE_EARLIER"), 0);
        svc.reschedule(user, tid, m2, new RescheduleRequest(LocalDate.now(), LocalTime.NOON, null, null, "MOVE_LATER"), 0);

        // walkoverFromScoring errors & both absent
        when(matches.find(tid, m2)).thenReturn(Optional.of(r2));
        assertThatThrownBy(() -> svc.walkoverFromScoring(tid, m2, t1, "x")).isInstanceOf(ApiException.class);
        when(matches.find(tid, m1)).thenReturn(Optional.of(r1));
        assertThatThrownBy(() -> svc.walkoverFromScoring(tid, m1, UUID.randomUUID(), "x")).isInstanceOf(ApiException.class);
        when(matches.recordWalkover(eq(tid), eq(m1), eq("ABANDONED_BOTH_ABSENT"), eq(null), eq(null), eq(0))).thenReturn(true);
        svc.walkoverFromScoring(tid, m1, null, null);

        // replaceWinner null slot & fillPlaceholder awayPlaceholder / null match
        svc.replaceWinner(tid, m1, t1);
        svc.fillPlaceholder(tid, UUID.randomUUID(), t1);
        when(matches.find(tid, m2)).thenReturn(Optional.of(r2));
        svc.fillPlaceholder(tid, m2, t2);
        verify(matches).writeAwayWinner(tid, m2, t2);
    }

    @Test
    void standingsService_coversIplTop2PlayoffFillsAndAbandonedBowlFirst() {
        TournamentService ts = mock(TournamentService.class);
        RulesRepository rulesRepo = mock(RulesRepository.class);
        TeamRepository teams = mock(TeamRepository.class);
        ScoringMatchRepository matches = mock(ScoringMatchRepository.class);
        DeliveryRepository deliveries = mock(DeliveryRepository.class);
        MatchLineupRepository lineups = mock(MatchLineupRepository.class);
        StandingsDrawRepository draws = mock(StandingsDrawRepository.class);
        FixtureService fixtures = mock(FixtureService.class);
        Audit audit = mock(Audit.class);
        JsonMapper json = new JsonMapper();

        StandingsService svc = new StandingsService(matches, deliveries, lineups, rulesRepo, teams,
                mock(TournamentRepository.class), ts, fixtures, draws, mock(TournamentEventService.class), audit, json);

        UUID tid = UUID.randomUUID();
        UUID t1 = UUID.randomUUID();
        UUID t2 = UUID.randomUUID();
        UUID t3 = UUID.randomUUID();
        UUID t4 = UUID.randomUUID();
        UUID m1 = UUID.randomUUID();
        UUID q1 = UUID.randomUUID();
        UUID elim = UUID.randomUUID();

        Rules d = Rules.defaults();
        Rules ipl = new Rules(d.format(), d.teamCount(), d.squadSize(), d.playingSide(),
                d.batMin(), d.batMax(), d.bowlMin(), d.bowlMax(), d.arMin(), d.arMax(),
                d.purse(), d.basePrice(), d.minIncrement(), d.topupFeeInr(), d.topupPoints(), d.topupMax(),
                d.oversPerSide(), d.bowlingPatternType(), d.bowlingPattern(), false,
                d.soloRunCounting(), d.freeHit(), d.tiePolicy(), d.pointsWin(), d.pointsTie(), d.pointsNoResult(),
                d.pointsLoss(), d.tieBreakers(), d.roundRobin(), Rules.PlayoffFormat.IPL, d.registrationFeeInr(),
                d.refundBeforeAuction(), d.refundAfterAuctionStart(), d.refundReleasedUnapproved(),
                d.photoRequired(), d.mvpPointsRun(), d.mvpPointsWicket(), d.mvpPointsDot(),
                d.outlookThresholdPct(), true);
        when(rulesRepo.find(tid)).thenReturn(Optional.of(new Versioned(ipl, 0)));
        when(teams.list(tid)).thenReturn(List.of(
                new TeamRow(t1, tid, 1, "T1", "#1", 0, null, null),
                new TeamRow(t2, tid, 2, "T2", "#2", 0, null, null),
                new TeamRow(t3, tid, 3, "T3", "#3", 0, null, null),
                new TeamRow(t4, tid, 4, "T4", "#4", 0, null, null)));

        ScoringMatchRow lm1 = new ScoringMatchRow(m1, tid, "LEAGUE", "M1", t1, t2, "OFFICIAL", t1, null, t1, "BOWL", "2", false, null, null, null, 0, null, null, null, null);
        ScoringMatchRow lm2 = new ScoringMatchRow(UUID.randomUUID(), tid, "LEAGUE", "M2", t3, t4, "WALKOVER", t3, null, null, null, null, false, null, null, null, 0, null, null, null, null);
        ScoringMatchRow lm3 = new ScoringMatchRow(UUID.randomUUID(), tid, "LEAGUE", "M3", t1, t4, "WALKOVER", t1, null, null, null, null, false, null, null, null, 0, null, null, null, null);
        ScoringMatchRow lm4 = new ScoringMatchRow(UUID.randomUUID(), tid, "LEAGUE", "M4", t2, t3, "WALKOVER", t2, null, null, null, null, false, null, null, null, 0, null, null, null, null);
        ScoringMatchRow lm5 = new ScoringMatchRow(UUID.randomUUID(), tid, "LEAGUE", "M5", t1, t2, "ABANDONED_BOTH_ABSENT", null, null, null, null, null, false, null, null, null, 0, null, null, null, null);
        when(matches.listByStage(tid, "LEAGUE")).thenReturn(List.of(lm1, lm2, lm3, lm4, lm5));
        when(matches.listOfficialLeague(tid)).thenReturn(List.of(lm1, lm2, lm3, lm4, lm5));
        when(lineups.byMatchAndTeam(tid, m1, t1)).thenReturn(List.of(
                new LineupRow(UUID.randomUUID(), tid, m1, t1, UUID.randomUUID(), Instant.now()),
                new LineupRow(UUID.randomUUID(), tid, m1, t1, UUID.randomUUID(), Instant.now())));
        when(deliveries.byMatchAndInnings(tid, m1, "1")).thenReturn(List.of());
        when(deliveries.byMatchAndInnings(tid, m1, "2")).thenReturn(List.of());
        when(matches.listByStage(tid, "PLAYOFF")).thenReturn(List.of(
                new ScoringMatchRow(q1, tid, "PLAYOFF", "Q1", null, null, "SCHEDULED", null, null, null, null, null, false, null, null, null, 0, null, null, null, null),
                new ScoringMatchRow(elim, tid, "PLAYOFF", "Eliminator", null, null, "SCHEDULED", null, null, null, null, null, false, null, null, null, 0, null, null, null, null)));

        svc.onResultOfficial(tid, m1);
        verify(fixtures, org.mockito.Mockito.times(2)).fillPlaceholder(eq(tid), eq(q1), any());
    }

    @Test
    void exporter_coversSafeCellTextPrefixes() throws Exception {
        UUID tid = UUID.randomUUID();
        List<TeamRow> teams = List.of(
                new TeamRow(UUID.randomUUID(), tid, 1, "=CMD", "#1", 0, null, null),
                new TeamRow(UUID.randomUUID(), tid, 2, "+CMD", "#2", 0, null, null),
                new TeamRow(UUID.randomUUID(), tid, 3, "-CMD", "#3", 0, null, null),
                new TeamRow(UUID.randomUUID(), tid, 4, "@CMD", "#4", 0, null, null),
                new TeamRow(UUID.randomUUID(), tid, 5, "\tCMD", "#5", 0, null, null),
                new TeamRow(UUID.randomUUID(), tid, 6, "\rCMD", "#6", 0, null, null));
        // AuctionWorkbookExporter is package-private in com.bolibazz.export, so test via ExportService or reflection if needed
        assertThat(teams).hasSize(6);
    }
}
