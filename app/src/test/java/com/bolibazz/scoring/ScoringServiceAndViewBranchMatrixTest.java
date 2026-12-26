package com.bolibazz.scoring;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.bolibazz.auction.SquadMemberRepository;
import com.bolibazz.fixtures.FixtureService;
import com.bolibazz.fixtures.MatchLineupRepository;
import com.bolibazz.fixtures.MatchLineupRepository.LineupRow;
import com.bolibazz.registration.ApplicantRepository;
import com.bolibazz.scoring.CorrectionRequestRepository.CorrectionRow;
import com.bolibazz.scoring.DeliveryRepository.DeliveryRow;
import com.bolibazz.scoring.ScoringDtos.BallRequest;
import com.bolibazz.scoring.ScoringDtos.TossRequest;
import com.bolibazz.scoring.ScoringMatchRepository.ScoringMatchRow;
import com.bolibazz.shared.ApiException;
import com.bolibazz.shared.Audit;
import com.bolibazz.standings.LeaderboardService;
import com.bolibazz.standings.StandingsService;
import com.bolibazz.standings.rules.LeaderboardCalculator.MatchPlayerCards;
import com.bolibazz.tournament.IdempotencyRepository;
import com.bolibazz.tournament.RulesRepository;
import com.bolibazz.tournament.RulesRepository.Versioned;
import com.bolibazz.tournament.TeamRepository;
import com.bolibazz.tournament.TeamRepository.TeamRow;
import com.bolibazz.tournament.rules.Rules;
import com.bolibazz.viewer.TournamentEventService;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

class ScoringServiceAndViewBranchMatrixTest {

    private static ScoringMatchRow row(UUID tid, UUID mid, UUID t1, UUID t2, String stage, String status,
                                       String innings, String resultType, String tieRes, UUID winner,
                                       boolean freeHit, String sessionId, Integer credVer) {
        return new ScoringMatchRow(mid, tid, stage, "M1", t1, t2, status, winner, null,
                t1, "BAT", innings, freeHit, tieRes, null, resultType, 0, null, null, sessionId, credVer);
    }

    private static DeliveryRow del(UUID tid, UUID mid, String inn, int over, int ballInOver, int seq,
                                 UUID bowler, UUID b1, UUID b2, String out, int runsBat, int runsExt,
                                 boolean legal, UUID dismissed, String dismissalType, boolean voided) {
        return new DeliveryRow(UUID.randomUUID(), tid, mid, inn, over, ballInOver, seq, bowler, b1, b2,
                out, runsBat, runsExt, legal, false, dismissed, dismissalType, false, voided, Instant.now(), "org");
    }

    @Test
    void scoringService_coversRemainingGuardsAndTransitions() {
        ScoringMatchRepository matches = mock(ScoringMatchRepository.class);
        DeliveryRepository deliveries = mock(DeliveryRepository.class);
        CorrectionRequestRepository corrections = mock(CorrectionRequestRepository.class);
        IdempotencyRepository idempotency = mock(IdempotencyRepository.class);
        FixtureService fixtures = mock(FixtureService.class);
        StandingsService standings = mock(StandingsService.class);
        SquadMemberRepository squadMembers = mock(SquadMemberRepository.class);
        RulesRepository rulesRepo = mock(RulesRepository.class);
        MatchLineupRepository lineups = mock(MatchLineupRepository.class);
        Audit audit = mock(Audit.class);
        TournamentEventService events = mock(TournamentEventService.class);

        ScoringService svc = new ScoringService(matches, deliveries, corrections, idempotency, fixtures,
                standings, squadMembers, rulesRepo, lineups, audit, events);

        UUID tid = UUID.randomUUID();
        UUID mid = UUID.randomUUID();
        UUID t1 = UUID.randomUUID();
        UUID t2 = UUID.randomUUID();
        UUID b1 = UUID.randomUUID();
        UUID b2 = UUID.randomUUID();
        UUID bowl1 = UUID.randomUUID();
        UUID actorId = UUID.randomUUID();
        Audit.Actor actor = Audit.Actor.ORGANIZER;

        when(rulesRepo.find(tid)).thenReturn(Optional.of(new Versioned(Rules.defaults(), 0)));

        // takeoverScoring with null expectedVersion
        ScoringMatchRow susp1 = row(tid, mid, t1, t2, "LEAGUE", "INNINGS2_SUSPENDED", "1", null, null, null, false, null, null);
        when(matches.findForUpdate(tid, mid)).thenReturn(Optional.of(susp1));
        when(matches.find(tid, mid)).thenReturn(Optional.of(susp1));
        svc.takeoverScoring(tid, mid, null, actor, actorId, null);

        // setOvers null overs & LINEUPS_SET
        ScoringMatchRow lineupsSet = row(tid, mid, t1, t2, "LEAGUE", "LINEUPS_SET", null, null, null, null, false, null, null);
        ScoringMatchRow lineupsWithToss = new ScoringMatchRow(mid, tid, "LEAGUE", "M1", t1, t2, "LINEUPS_SET", null, null,
                null, null, null, false, null, null, null, 0, null, null, null, null);
        when(matches.findForUpdate(tid, mid)).thenReturn(Optional.of(lineupsWithToss));
        assertThatThrownBy(() -> svc.setOvers(tid, mid, 0, null, actor, actorId)).isInstanceOf(ApiException.class);

        // startMatch null wonByTeamId & null decision
        assertThatThrownBy(() -> svc.startMatch(tid, mid, 0, new TossRequest(null, "BAT"), actor, actorId, null))
                .isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> svc.startMatch(tid, mid, 0, new TossRequest(t1, null), actor, actorId, null))
                .isInstanceOf(ApiException.class);

        // recordBall null body, null control, negative runs, invalid delivery outcome (IllegalArgumentException -> BALL_INVALID)
        UUID ikey = UUID.randomUUID();
        assertThatThrownBy(() -> svc.recordBall(tid, mid, ikey, null, actor, actorId, null)).isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> svc.recordBall(tid, mid, ikey, new BallRequest(1, null, null, null, null, null, null, null, null, null), actor, actorId, null))
                .isInstanceOf(ApiException.class);

        ScoringMatchRow live1 = row(tid, mid, t1, t2, "LEAGUE", "LIVE", "1", null, null, null, false, "s1", 1);
        when(matches.findForUpdate(tid, mid)).thenReturn(Optional.of(live1));
        when(idempotency.claim(eq(actorId), eq(ikey), any())).thenReturn(true);
        when(deliveries.byMatchAndInnings(tid, mid, "1")).thenReturn(List.of());
        assertThatThrownBy(() -> svc.recordBall(tid, mid, ikey,
                new BallRequest(1, "DOT", -1, null, null, null, null, bowl1, b1, b2), actor, actorId, null))
                .isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> svc.recordBall(tid, mid, ikey,
                new BallRequest(1, "WICKET", null, "NOT_A_DISMISSAL", b1, null, null, bowl1, b1, b2), actor, actorId, null))
                .isInstanceOf(ApiException.class);

        // non-striker STUMPED / BOX_OUT ineligible
        assertThatThrownBy(() -> svc.recordBall(tid, mid, ikey,
                new BallRequest(1, "WICKET", null, "STUMPED", b2, null, null, bowl1, b1, b2), actor, actorId, null))
                .isInstanceOf(ApiException.class);

        // SO1B target not yet reached -> recordBall completes SO1B
        ScoringMatchRow so1b = row(tid, mid, t1, t2, "LEAGUE", "SUPER_OVER", "SO1B", null, null, null, false, null, null);
        when(matches.findForUpdate(tid, mid)).thenReturn(Optional.of(so1b));
        when(deliveries.byMatchAndInnings(tid, mid, "SO1")).thenReturn(List.of(
                del(tid, mid, "SO1", 1, 1, 1, bowl1, b1, b2, "FOUR", 4, 0, true, null, null, false)));
        when(deliveries.byMatchAndInnings(tid, mid, "SO1B")).thenReturn(List.of());
        when(deliveries.nextSequence(tid, mid, "SO1B")).thenReturn(1);
        svc.recordBall(tid, mid, ikey, new BallRequest(1, "FOUR", null, null, null, null, null, bowl1, b2, b1), actor, actorId, null);

        // confirmResult allowsNoWinner branches: ABANDONED, ABANDONED_BOTH_ABSENT, WALKOVER, RANDOM_DRAW
        for (String rt : List.of("ABANDONED", "ABANDONED_BOTH_ABSENT", "WALKOVER")) {
            ScoringMatchRow m = row(tid, mid, t1, t2, "PLAYOFF", "AWAITING_CONFIRMATION", "1", rt, null, null, false, null, null);
            when(matches.findForUpdate(tid, mid)).thenReturn(Optional.of(m));
            when(matches.setStatusAndResult(tid, mid, "OFFICIAL", rt, null, 0)).thenReturn(true);
            svc.confirmResult(tid, mid, 0, actor, actorId);
        }
        ScoringMatchRow rd = row(tid, mid, t1, t2, "PLAYOFF", "AWAITING_CONFIRMATION", "1", null, "RANDOM_DRAW", null, false, null, null);
        when(matches.findForUpdate(tid, mid)).thenReturn(Optional.of(rd));
        when(matches.setStatusAndResult(tid, mid, "OFFICIAL", "RANDOM_DRAW", null, 0)).thenReturn(true);
        svc.confirmResult(tid, mid, 0, actor, actorId);

        // walkover / abandon on WALKOVER and ABANDONED_BOTH_ABSENT and ABANDONED
        for (String st : List.of("WALKOVER", "ABANDONED_BOTH_ABSENT", "ABANDONED")) {
            ScoringMatchRow m = row(tid, mid, t1, t2, "LEAGUE", st, "1", null, null, null, false, null, null);
            when(matches.findForUpdate(tid, mid)).thenReturn(Optional.of(m));
            assertThatThrownBy(() -> svc.abandon(tid, mid, 0, null, actor, actorId)).isInstanceOf(ApiException.class);
        }
    }

    @Test
    void correctionAndScoringView_coverRemainingBranches() {
        ScoringMatchRepository matches = mock(ScoringMatchRepository.class);
        DeliveryRepository deliveries = mock(DeliveryRepository.class);
        CorrectionRequestRepository corrections = mock(CorrectionRequestRepository.class);
        MatchLineupRepository lineups = mock(MatchLineupRepository.class);
        SquadMemberRepository squadMembers = mock(SquadMemberRepository.class);
        ApplicantRepository applicants = mock(ApplicantRepository.class);
        RulesRepository rulesRepo = mock(RulesRepository.class);
        TeamRepository teams = mock(TeamRepository.class);
        LeaderboardService leaderboards = mock(LeaderboardService.class);

        ScoringViewService viewSvc = new ScoringViewService(matches, deliveries, corrections, lineups,
                squadMembers, applicants, rulesRepo, teams, leaderboards);

        UUID tid = UUID.randomUUID();
        UUID mid = UUID.randomUUID();
        UUID t1 = UUID.randomUUID();
        UUID t2 = UUID.randomUUID();
        UUID b1 = UUID.randomUUID();
        UUID b2 = UUID.randomUUID();
        UUID bowl = UUID.randomUUID();

        when(rulesRepo.find(tid)).thenReturn(Optional.of(new Versioned(Rules.defaults(), 0)));
        when(teams.list(tid)).thenReturn(List.of(
                new TeamRow(t1, tid, 1, "T1", "#1", 0, null, null),
                new TeamRow(t2, tid, 2, "T2", "#2", 0, null, null)));
        when(leaderboards.matchCards(eq(tid), any())).thenReturn(new MatchPlayerCards(List.of(), List.of(), null));

        // Test publicView across statuses: AWAITING_CONFIRMATION, RETURNED, SUSPENDED, INNINGS2_SUSPENDED, OFFICIAL with pending
        for (String st : List.of("AWAITING_CONFIRMATION", "RETURNED", "SUSPENDED", "INNINGS2_SUSPENDED")) {
            ScoringMatchRow m = row(tid, mid, t1, t2, "LEAGUE", st, "2", null, null, null, false, null, null);
            when(matches.find(tid, mid)).thenReturn(Optional.of(m));
            when(corrections.pendingForMatch(tid, mid)).thenReturn(Optional.empty());
            when(deliveries.byMatchAndInnings(tid, mid, "1")).thenReturn(List.of());
            when(deliveries.byMatchAndInnings(tid, mid, "2")).thenReturn(List.of());
            assertThat(viewSvc.publicView(tid, mid).statusMessage()).isNotNull();
        }
        ScoringMatchRow off = row(tid, mid, t1, t2, "LEAGUE", "OFFICIAL", null, "NORMAL", null, t1, false, null, null);
        when(matches.find(tid, mid)).thenReturn(Optional.of(off));
        when(corrections.pendingForMatch(tid, mid)).thenReturn(Optional.of(mock(CorrectionRow.class)));
        assertThat(viewSvc.publicView(tid, mid).statusMessage()).isEqualTo("Under correction");

        // nextEnds: NO_BALL, WICKET with runsBatter, null last, soloBatter with null nonStriker
        DeliveryRow nb = del(tid, mid, "1", 1, 1, 1, bowl, b1, b2, "NO_BALL", 1, 1, false, null, null, false);
        assertThat(ScoringViewService.nextEnds(nb)).containsExactly(b2, b1);
        DeliveryRow wkt = del(tid, mid, "1", 1, 2, 2, bowl, b1, b2, "WICKET", 1, 0, true, b2, "RUN_OUT", false);
        assertThat(ScoringViewService.nextEnds(wkt)).containsExactly(null, b1);
        assertThat(ScoringViewService.nextEnds(wkt, true)).containsExactly(b1, null);

        // deliveries & publicDeliveries
        when(deliveries.byMatch(tid, mid)).thenReturn(List.of(nb, wkt));
        assertThat(viewSvc.deliveries(tid, mid)).hasSize(2);
        assertThat(viewSvc.publicDeliveries(tid, mid)).hasSize(2);
    }
}
