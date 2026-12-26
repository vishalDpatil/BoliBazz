package com.bolibazz.scoring;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.bolibazz.auction.SquadMemberRepository;
import com.bolibazz.fixtures.FixtureService;
import com.bolibazz.fixtures.MatchLineupRepository;
import com.bolibazz.fixtures.MatchLineupRepository.LineupRow;
import com.bolibazz.scoring.DeliveryRepository.DeliveryRow;
import com.bolibazz.scoring.ScoringDtos.BallRequest;
import com.bolibazz.scoring.ScoringMatchRepository.ScoringMatchRow;
import com.bolibazz.shared.ApiException;
import com.bolibazz.shared.Audit;
import com.bolibazz.standings.StandingsService;
import com.bolibazz.tournament.IdempotencyRepository;
import com.bolibazz.tournament.RulesRepository;
import com.bolibazz.tournament.RulesRepository.Versioned;
import com.bolibazz.tournament.rules.Rules;
import com.bolibazz.viewer.TournamentEventService;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class ScoringAndAuctionExtraMatrixTest {

    @Test
    void scoringService_coversOverRolloverVoidedTailAndSharedPointConfirm() {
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
        UUID bowl2 = UUID.randomUUID();
        UUID actorId = UUID.randomUUID();
        Audit.Actor actor = Audit.Actor.ORGANIZER;

        when(rulesRepo.find(tid)).thenReturn(Optional.of(new Versioned(Rules.defaults(), 0)));

        ScoringMatchRow live1 = new ScoringMatchRow(mid, tid, "LEAGUE", "M1", t1, t2, "LIVE", null, null,
                t1, "BAT", "1", false, null, null, null, 0, null, null, null, null);
        when(matches.findForUpdate(tid, mid)).thenReturn(Optional.of(live1));
        when(matches.find(tid, mid)).thenReturn(Optional.of(live1));
        UUID ikey = UUID.randomUUID();
        when(idempotency.claim(eq(actorId), eq(ikey), any())).thenReturn(true);
        List<DeliveryRow> over1 = List.of(
                new DeliveryRow(UUID.randomUUID(), tid, mid, "1", 1, 1, 1, bowl1, b1, b2, "DOT", 0, 0, true, false, null, null, false, false, Instant.now(), "org"),
                new DeliveryRow(UUID.randomUUID(), tid, mid, "1", 1, 2, 2, bowl1, b1, b2, "DOT", 0, 0, true, false, null, null, false, false, Instant.now(), "org"),
                new DeliveryRow(UUID.randomUUID(), tid, mid, "1", 1, 3, 3, bowl1, b1, b2, "DOT", 0, 0, true, false, null, null, false, false, Instant.now(), "org"),
                new DeliveryRow(UUID.randomUUID(), tid, mid, "1", 1, 4, 4, bowl1, b1, b2, "DOT", 0, 0, true, false, null, null, false, false, Instant.now(), "org"),
                new DeliveryRow(UUID.randomUUID(), tid, mid, "1", 1, 5, 5, bowl1, b1, b2, "DOT", 0, 0, true, false, null, null, false, false, Instant.now(), "org"),
                new DeliveryRow(UUID.randomUUID(), tid, mid, "1", 1, 6, 6, bowl1, b1, b2, "DOT", 0, 0, true, false, null, null, false, false, Instant.now(), "org"),
                new DeliveryRow(UUID.randomUUID(), tid, mid, "1", 2, 1, 7, bowl2, b2, b1, "DOT", 0, 0, true, false, null, null, false, true, Instant.now(), "org"));
        when(deliveries.byMatchAndInnings(tid, mid, "1")).thenReturn(over1);
        when(deliveries.nextSequence(tid, mid, "1")).thenReturn(8);
        svc.recordBall(tid, mid, ikey, new BallRequest(8, "WIDE", 0, null, null, null, null, bowl2, b2, b1), actor, actorId, null);

        ScoringMatchRow susp1 = new ScoringMatchRow(mid, tid, "LEAGUE", "M1", t1, t2, "INNINGS2_SUSPENDED", null, null,
                t1, "BAT", "1", false, null, null, null, 0, null, null, null, null);
        when(matches.findForUpdate(tid, mid)).thenReturn(Optional.of(susp1));
        when(lineups.byMatchAndTeam(tid, mid, t1)).thenReturn(List.of(
                new LineupRow(UUID.randomUUID(), tid, mid, t1, b1, Instant.now()),
                new LineupRow(UUID.randomUUID(), tid, mid, t1, b2, Instant.now())));
        List<DeliveryRow> oneWkt = List.of(
                new DeliveryRow(UUID.randomUUID(), tid, mid, "1", 1, 1, 1, bowl1, b1, b2, "WICKET", 0, 0, true, false, b1, "BOWLED", false, false, Instant.now(), "org"));
        when(deliveries.byMatchAndInnings(tid, mid, "1")).thenReturn(oneWkt);
        assertThatThrownBy(() -> svc.recordBall(tid, mid, ikey, new BallRequest(2, "DOT", null, null, null, null, null, bowl1, b2, b1), actor, actorId, null))
                .isInstanceOf(ApiException.class);

        ScoringMatchRow shared = new ScoringMatchRow(mid, tid, "LEAGUE", "M1", t1, t2, "AWAITING_CONFIRMATION", null, null,
                t1, "BAT", "2", false, null, null, "SHARED_POINT", 0, null, null, null, null);
        when(matches.findForUpdate(tid, mid)).thenReturn(Optional.of(shared));
        when(matches.setStatusAndResult(tid, mid, "OFFICIAL", "SHARED_POINT", null, 0)).thenReturn(true);
        svc.confirmResult(tid, mid, 0, actor, actorId);
    }
}
