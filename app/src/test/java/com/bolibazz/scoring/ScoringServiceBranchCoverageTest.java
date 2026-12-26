package com.bolibazz.scoring;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.bolibazz.auction.SquadMemberRepository;
import com.bolibazz.fixtures.FixtureService;
import com.bolibazz.fixtures.MatchLineupRepository;
import com.bolibazz.scoring.ScoringDtos.BallRequest;
import com.bolibazz.scoring.ScoringDtos.TossRequest;
import com.bolibazz.scoring.ScoringMatchRepository.ScoringMatchRow;
import com.bolibazz.scoring.ScoringService.ScorerDevice;
import com.bolibazz.shared.ApiException;
import com.bolibazz.shared.Audit;
import com.bolibazz.standings.StandingsService;
import com.bolibazz.tournament.IdempotencyRepository;
import com.bolibazz.tournament.RulesRepository;
import com.bolibazz.tournament.RulesRepository.Versioned;
import com.bolibazz.tournament.rules.Rules;
import com.bolibazz.viewer.TournamentEventService;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class ScoringServiceBranchCoverageTest {

    private static ScoringMatchRow match(UUID tid, UUID mid, UUID t1, UUID t2, String status, String innings, int ver) {
        return new ScoringMatchRow(mid, tid, "LEAGUE", null, t1, t2, status, null, null, t1, "BAT",
                innings, false, null, null, null, ver, null, null, null, null);
    }

    private static BallRequest ballReq(int n, String ctrl, Integer runs, UUID p1, UUID p2, UUID p3) {
        return new BallRequest(n, ctrl, runs, null, null, null, null, p1, p2, p3);
    }

    @Test
    void scoringService_coversTakeoverSetOversStartMatchAndRecordBallGuards() {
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
        UUID actorId = UUID.randomUUID();
        UUID key = UUID.randomUUID();

        when(matches.findForUpdate(tid, mid)).thenReturn(Optional.of(match(tid, mid, t1, t2, "OFFICIAL", "1", 1)));
        assertThatThrownBy(() -> svc.takeoverScoring(tid, mid, 1, Audit.Actor.SCORER, actorId, new ScorerDevice("s1", 1)))
                .isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> svc.takeoverScoring(tid, mid, 99, Audit.Actor.SCORER, actorId, new ScorerDevice("s1", 1)))
                .isInstanceOf(ApiException.class);

        when(matches.findForUpdate(tid, mid)).thenReturn(Optional.of(match(tid, mid, t1, t2, "LIVE", "1", 1)));
        assertThatThrownBy(() -> svc.setOvers(tid, mid, 1, 3, Audit.Actor.ORGANIZER, actorId))
                .isInstanceOf(ApiException.class);
        ScoringMatchRow preToss = new ScoringMatchRow(mid, tid, "LEAGUE", null, t1, t2, "LINEUPS_SET",
                null, null, null, null, null, false, null, null, null, 1, null, null, null, null);
        when(matches.findForUpdate(tid, mid)).thenReturn(Optional.of(preToss));
        when(rulesRepo.find(tid)).thenReturn(Optional.of(new Versioned(Rules.defaults(), 0)));
        assertThatThrownBy(() -> svc.setOvers(tid, mid, 1, 0, Audit.Actor.ORGANIZER, actorId))
                .isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> svc.setOvers(tid, mid, 1, null, Audit.Actor.ORGANIZER, actorId))
                .isInstanceOf(ApiException.class);

        assertThatThrownBy(() -> svc.startMatch(tid, mid, 1, null, Audit.Actor.ORGANIZER, actorId, null))
                .isInstanceOf(ApiException.class);
        when(matches.findForUpdate(tid, mid)).thenReturn(Optional.of(match(tid, mid, t1, t2, "SCHEDULED", null, 1)));
        assertThatThrownBy(() -> svc.startMatch(tid, mid, 1, new TossRequest(t1, "BAT"), Audit.Actor.ORGANIZER, actorId, null))
                .isInstanceOf(ApiException.class);

        BallRequest dot = ballReq(1, "DOT", null, null, null, null);
        assertThatThrownBy(() -> svc.recordBall(tid, mid, null, dot, Audit.Actor.ORGANIZER, actorId, null))
                .isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> svc.recordBall(tid, mid, key, null, Audit.Actor.ORGANIZER, actorId, null))
                .isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> svc.recordBall(tid, mid, key, ballReq(1, "  ", null, null, null, null),
                Audit.Actor.ORGANIZER, actorId, null)).isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> svc.recordBall(tid, mid, key, ballReq(1, "BOGUS", null, null, null, null),
                Audit.Actor.ORGANIZER, actorId, null)).isInstanceOf(ApiException.class);

        when(matches.findForUpdate(tid, mid)).thenReturn(Optional.of(match(tid, mid, t1, t2, "INNINGS2_SUSPENDED", "2", 1)));
        assertThatThrownBy(() -> svc.recordBall(tid, mid, key, dot, Audit.Actor.ORGANIZER, actorId, null))
                .isInstanceOf(ApiException.class);

        when(matches.findForUpdate(tid, mid)).thenReturn(Optional.of(match(tid, mid, t1, t2, "SUSPENDED", "1", 1)));
        assertThatThrownBy(() -> svc.recordBall(tid, mid, key, dot, Audit.Actor.ORGANIZER, actorId, null))
                .isInstanceOf(ApiException.class);

        when(matches.findForUpdate(tid, mid)).thenReturn(Optional.of(match(tid, mid, t1, t2, "SUPER_OVER", null, 1)));
        assertThatThrownBy(() -> svc.recordBall(tid, mid, key, dot, Audit.Actor.ORGANIZER, actorId, null))
                .isInstanceOf(ApiException.class);

        when(matches.findForUpdate(tid, mid)).thenReturn(Optional.of(match(tid, mid, t1, t2, "LIVE", "1", 1)));
        when(idempotency.claim(any(), any(), any())).thenReturn(false);
        when(idempotency.find(actorId, key)).thenReturn(Optional.of(
                new IdempotencyRepository.Entry("different-hash", tid)));
        assertThatThrownBy(() -> svc.recordBall(tid, mid, key, dot, Audit.Actor.ORGANIZER, actorId, null))
                .isInstanceOf(ApiException.class);

        when(idempotency.claim(any(), any(), any())).thenReturn(true);
        when(deliveries.byMatchAndInnings(tid, mid, "1")).thenReturn(List.of());
        assertThatThrownBy(() -> svc.recordBall(tid, mid, key, ballReq(1, "RUNS", 0, null, null, null),
                Audit.Actor.ORGANIZER, actorId, null)).isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> svc.recordBall(tid, mid, key, ballReq(1, "DOT", -1, null, null, null),
                Audit.Actor.ORGANIZER, actorId, null)).isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> svc.recordBall(tid, mid, key, ballReq(1, "RETIRED_HURT", null, null, null, null),
                Audit.Actor.ORGANIZER, actorId, null)).isInstanceOf(ApiException.class);
        UUID p1 = UUID.randomUUID();
        assertThatThrownBy(() -> svc.recordBall(tid, mid, key, ballReq(1, "DOT", null, p1, p1, p1),
                Audit.Actor.ORGANIZER, actorId, null)).isInstanceOf(ApiException.class);

        when(matches.findForUpdate(tid, mid)).thenReturn(Optional.of(match(tid, mid, t1, t2, "OFFICIAL", "1", 1)));
        assertThatThrownBy(() -> svc.suspend(tid, mid, 1, "rain", Audit.Actor.ORGANIZER, actorId))
                .isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> svc.resume(tid, mid, 1, Audit.Actor.ORGANIZER, actorId))
                .isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> svc.walkover(tid, mid, 1, t1, "absent", Audit.Actor.ORGANIZER, actorId))
                .isInstanceOf(ApiException.class);
    }
}
