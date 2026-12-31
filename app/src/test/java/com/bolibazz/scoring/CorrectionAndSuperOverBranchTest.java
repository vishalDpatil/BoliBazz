package com.bolibazz.scoring;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.bolibazz.auction.SquadMemberRepository;
import com.bolibazz.auction.SquadMemberRepository.MemberRow;
import com.bolibazz.fixtures.FixtureService;
import com.bolibazz.fixtures.MatchLineupRepository;
import com.bolibazz.scoring.CorrectionRequestRepository.CorrectionRow;
import com.bolibazz.scoring.DeliveryRepository.DeliveryRow;
import com.bolibazz.scoring.ScoringDtos.SuperOverStartRequest;
import com.bolibazz.scoring.ScoringMatchRepository.ScoringMatchRow;
import com.bolibazz.scoring.SuperOverRepository.SuperOverRow;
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
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

class CorrectionAndSuperOverBranchTest {

    @Test
    void correctionService_coversProposeDecideReopenReplaceWinnerAndSoloHelpers() {
        CorrectionRequestRepository corrections = mock(CorrectionRequestRepository.class);
        DeliveryRepository deliveries = mock(DeliveryRepository.class);
        ScoringMatchRepository matches = mock(ScoringMatchRepository.class);
        FixtureService fixtures = mock(FixtureService.class);
        StandingsService standings = mock(StandingsService.class);
        RulesRepository rulesRepo = mock(RulesRepository.class);
        MatchLineupRepository lineups = mock(MatchLineupRepository.class);
        IdempotencyRepository idempotency = mock(IdempotencyRepository.class);
        Audit audit = mock(Audit.class);
        JsonMapper json = JsonMapper.builder().build();
        TournamentEventService events = mock(TournamentEventService.class);

        CorrectionService svc = new CorrectionService(corrections, deliveries, matches, fixtures, standings,
                rulesRepo, lineups, idempotency, audit, json, events);

        UUID tid = UUID.randomUUID();
        UUID mid = UUID.randomUUID();
        UUID did = UUID.randomUUID();
        UUID cid = UUID.randomUUID();
        UUID actorId = UUID.randomUUID();
        UUID key = UUID.randomUUID();
        UUID t1 = UUID.randomUUID();
        UUID t2 = UUID.randomUUID();
        UUID p1 = UUID.randomUUID();
        UUID p2 = UUID.randomUUID();
        UUID b1 = UUID.randomUUID();

        // propose guards: null key, idempotency reused, pending exists, blank reason, delivery not found
        assertThatThrownBy(() -> svc.propose(tid, mid, null, did, Map.of(), "r", "SCORER", Audit.Actor.SCORER, actorId))
                .isInstanceOf(ApiException.class);

        when(idempotency.claim(any(), any(), any())).thenReturn(false);
        when(idempotency.find(actorId, key)).thenReturn(Optional.of(new IdempotencyRepository.Entry("other", cid)));
        assertThatThrownBy(() -> svc.propose(tid, mid, key, did, Map.of(), "r", "SCORER", Audit.Actor.SCORER, actorId))
                .isInstanceOf(ApiException.class);

        when(idempotency.claim(any(), any(), any())).thenReturn(true);
        when(corrections.pendingForMatch(tid, mid)).thenReturn(Optional.of(
                new CorrectionRow(cid, tid, mid, did, "{}", "{}", "r", "SCORER", "PENDING", false, null, null, null, Instant.now())));
        assertThatThrownBy(() -> svc.propose(tid, mid, key, did, Map.of(), "r", "SCORER", Audit.Actor.SCORER, actorId))
                .isInstanceOf(ApiException.class);

        when(corrections.pendingForMatch(tid, mid)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> svc.propose(tid, mid, key, did, Map.of(), "   ", "SCORER", Audit.Actor.SCORER, actorId))
                .isInstanceOf(ApiException.class);
        when(deliveries.find(tid, did)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> svc.propose(tid, mid, key, did, Map.of(), "reason", "SCORER", Audit.Actor.SCORER, actorId))
                .isInstanceOf(ApiException.class);

        // Last-5 correction window: 6th-oldest delivery is rejected during normal live scoring
        DeliveryRow oldest = new DeliveryRow(did, tid, mid, "1", 1, 1, 1, b1, p1, p2, "DOT", 0, 0, true, false, null, null, false, false, Instant.now(), "SCORER");
        List<DeliveryRow> sixBalls = List.of(
                oldest,
                new DeliveryRow(UUID.randomUUID(), tid, mid, "1", 1, 2, 2, b1, p1, p2, "DOT", 0, 0, true, false, null, null, false, false, Instant.now(), "SCORER"),
                new DeliveryRow(UUID.randomUUID(), tid, mid, "1", 1, 3, 3, b1, p1, p2, "DOT", 0, 0, true, false, null, null, false, false, Instant.now(), "SCORER"),
                new DeliveryRow(UUID.randomUUID(), tid, mid, "1", 1, 4, 4, b1, p1, p2, "DOT", 0, 0, true, false, null, null, false, false, Instant.now(), "SCORER"),
                new DeliveryRow(UUID.randomUUID(), tid, mid, "1", 1, 5, 5, b1, p1, p2, "DOT", 0, 0, true, false, null, null, false, false, Instant.now(), "SCORER"),
                new DeliveryRow(UUID.randomUUID(), tid, mid, "1", 1, 6, 6, b1, p1, p2, "DOT", 0, 0, true, false, null, null, false, false, Instant.now(), "SCORER"));
        when(deliveries.find(tid, did)).thenReturn(Optional.of(oldest));
        when(deliveries.byMatch(tid, mid)).thenReturn(sixBalls);
        when(matches.find(tid, mid)).thenReturn(Optional.of(
                new ScoringMatchRow(mid, tid, "LEAGUE", "M1", t1, t2, "LIVE", null, null, t1, "BAT", "1", false, null, null, null, 0, null, null, null, null)));
        assertThatThrownBy(() -> svc.propose(tid, mid, key, did, Map.of("control", "ONE"), "wrong call", "SCORER", Audit.Actor.SCORER, actorId))
                .isInstanceOf(ApiException.class)
                .hasMessageContaining("Only the latest 5 deliveries can be corrected");

        // decide: not found, already decided
        when(corrections.findForUpdate(tid, cid)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> svc.decide(tid, cid, true, null, Audit.Actor.ORGANIZER, actorId))
                .isInstanceOf(ApiException.class);

        CorrectionRow approvedRow = new CorrectionRow(cid, tid, mid, did, "{}", "{}", "r", "SCORER", "APPROVED",
                false, null, actorId, Instant.now(), Instant.now());
        when(corrections.findForUpdate(tid, cid)).thenReturn(Optional.of(approvedRow));
        assertThatThrownBy(() -> svc.decide(tid, cid, true, null, Audit.Actor.ORGANIZER, actorId))
                .isInstanceOf(ApiException.class);

        // decide: SO2B target + WIDE runs fallback + BOX_OUT + OFFICIAL recalculation
        CorrectionRow pendingSo = new CorrectionRow(cid, tid, mid, did, null,
                "{\"control\":\"WIDE\"}", "r", "SCORER", "PENDING", false, null, null, null, Instant.now());
        when(corrections.findForUpdate(tid, cid)).thenReturn(Optional.of(pendingSo));
        DeliveryRow dSo = new DeliveryRow(did, tid, mid, "SO1B", 1, 0, 1, b1, p1, p2,
                "WIDE", 0, 2, false, false, null, null, false, false, Instant.now(), "SCORER");
        when(deliveries.find(tid, did)).thenReturn(Optional.of(dSo));
        when(deliveries.byMatchAndInnings(tid, mid, "SO1B")).thenReturn(List.of(dSo));
        when(deliveries.byMatchAndInnings(tid, mid, "SO1")).thenReturn(List.of());
        ScoringMatchRow mSo = new ScoringMatchRow(mid, tid, "LEAGUE", null, t1, t2, "LIVE", null, null, t1, "BAT",
                "SO1B", false, null, null, null, 1, null, null, null, null);
        when(matches.find(tid, mid)).thenReturn(Optional.of(mSo));
        when(rulesRepo.find(tid)).thenReturn(Optional.of(new Versioned(Rules.defaults(), 0)));
        when(corrections.find(tid, cid)).thenReturn(Optional.of(pendingSo));

        CorrectionDtosView:
        assertThat(svc.decide(tid, mid, cid, true, null, Audit.Actor.ORGANIZER, actorId).status()).isEqualTo("PENDING");

        // reopenOfficialResult & replaceWinner guards
        when(matches.findForUpdate(tid, mid)).thenReturn(Optional.of(mSo));
        assertThatThrownBy(() -> svc.reopenOfficialResult(tid, mid, 1, "fix", Audit.Actor.ORGANIZER, actorId))
                .isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> svc.replaceWinner(tid, mid, 1, t1, Audit.Actor.ORGANIZER, actorId))
                .isInstanceOf(ApiException.class);
    }

    @Test
    void superOverService_coversStartAndRecordOutcomeGuardsAndSuccess() {
        ScoringMatchRepository matches = mock(ScoringMatchRepository.class);
        SuperOverRepository superOvers = mock(SuperOverRepository.class);
        DeliveryRepository deliveries = mock(DeliveryRepository.class);
        SquadMemberRepository squadMembers = mock(SquadMemberRepository.class);
        Audit audit = mock(Audit.class);
        TournamentEventService events = mock(TournamentEventService.class);

        SuperOverService svc = new SuperOverService(matches, superOvers, deliveries, squadMembers, audit, events);

        UUID tid = UUID.randomUUID();
        UUID mid = UUID.randomUUID();
        UUID t1 = UUID.randomUUID();
        UUID t2 = UUID.randomUUID();
        UUID actorId = UUID.randomUUID();
        UUID b1 = UUID.randomUUID();
        UUID b2 = UUID.randomUUID();
        UUID p1 = UUID.randomUUID();
        UUID p2 = UUID.randomUUID();
        UUID p3 = UUID.randomUUID();
        UUID q1 = UUID.randomUUID();
        UUID q2 = UUID.randomUUID();
        UUID q3 = UUID.randomUUID();

        // start: wrong status / currentInnings != null
        ScoringMatchRow live = new ScoringMatchRow(mid, tid, "PLAYOFF", null, t1, t2, "LIVE", null, null, t1, "BAT",
                "2", false, null, null, null, 1, null, null, null, null);
        when(matches.findForUpdate(tid, mid)).thenReturn(Optional.of(live));
        assertThatThrownBy(() -> svc.start(tid, mid, 1, null, Audit.Actor.ORGANIZER, actorId))
                .isInstanceOf(ApiException.class);

        ScoringMatchRow awaitingSo = new ScoringMatchRow(mid, tid, "PLAYOFF", null, t1, t2, "SUPER_OVER", null, null, t1, "BAT",
                null, false, null, null, null, 1, null, null, null, null);
        when(matches.findForUpdate(tid, mid)).thenReturn(Optional.of(awaitingSo));
        assertThatThrownBy(() -> svc.start(tid, mid, 1, null, Audit.Actor.ORGANIZER, actorId))
                .isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> svc.start(tid, mid, 1, new SuperOverStartRequest(List.of(p1), b1, List.of(q1, q2, q3), b2),
                Audit.Actor.ORGANIZER, actorId)).isInstanceOf(ApiException.class);

        // prior round ineligible batter / bowler
        SuperOverRow r1 = new SuperOverRow(UUID.randomUUID(), tid, mid, 1, List.of(p1, p2, p3), List.of(q1, q2, q3), b1, b2, null);
        when(superOvers.byMatch(tid, mid)).thenReturn(List.of(r1));
        when(squadMembers.find(tid, b1)).thenReturn(Optional.of(new MemberRow(b1, tid, t2, UUID.randomUUID(), "BOWLER", 500, "BID", 1, null, "ACTIVE", Instant.now(), null, null, null)));
        when(squadMembers.find(tid, b2)).thenReturn(Optional.of(new MemberRow(b2, tid, t1, UUID.randomUUID(), "BOWLER", 500, "BID", 1, null, "ACTIVE", Instant.now(), null, null, null)));
        DeliveryRow outP1 = new DeliveryRow(UUID.randomUUID(), tid, mid, "SO1", 1, 1, 1, b1, p1, p2,
                "WICKET", 0, 0, true, false, p1, "BOWLED", false, false, Instant.now(), "SCORER");
        DeliveryRow outQ1 = new DeliveryRow(UUID.randomUUID(), tid, mid, "SO1B", 1, 1, 1, b2, q1, q2,
                "WICKET", 0, 0, true, false, q1, "BOWLED", false, false, Instant.now(), "SCORER");
        when(deliveries.byMatchAndInnings(tid, mid, "SO1")).thenReturn(List.of(outP1));
        when(deliveries.byMatchAndInnings(tid, mid, "SO1B")).thenReturn(List.of(outQ1));

        UUID b3 = UUID.randomUUID();
        UUID b4 = UUID.randomUUID();
        // p1 dismissed -> ineligible
        assertThatThrownBy(() -> svc.start(tid, mid, 1, new SuperOverStartRequest(List.of(p1, p2, p3), b3, List.of(q2, q3, b4), b4),
                Audit.Actor.ORGANIZER, actorId)).isInstanceOf(ApiException.class);
        // q1 dismissed -> ineligible
        assertThatThrownBy(() -> svc.start(tid, mid, 1, new SuperOverStartRequest(List.of(p2, p3, b3), b3, List.of(q1, q2, q3), b4),
                Audit.Actor.ORGANIZER, actorId)).isInstanceOf(ApiException.class);
        // b1 bowled prior round -> ineligible
        assertThatThrownBy(() -> svc.start(tid, mid, 1, new SuperOverStartRequest(List.of(p2, p3, b3), b1, List.of(q2, q3, b4), b4),
                Audit.Actor.ORGANIZER, actorId)).isInstanceOf(ApiException.class);

        // recordOutcome guards
        when(matches.findForUpdate(tid, mid)).thenReturn(Optional.of(live));
        assertThatThrownBy(() -> svc.recordOutcome(tid, mid, 1, 1, t1, false, Audit.Actor.ORGANIZER, actorId))
                .isInstanceOf(ApiException.class);

        when(matches.findForUpdate(tid, mid)).thenReturn(Optional.of(awaitingSo));
        assertThatThrownBy(() -> svc.recordOutcome(tid, mid, 1, 1, null, false, Audit.Actor.ORGANIZER, actorId))
                .isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> svc.recordOutcome(tid, mid, 1, 1, UUID.randomUUID(), false, Audit.Actor.ORGANIZER, actorId))
                .isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> svc.recordOutcome(tid, mid, 1, 99, t1, false, Audit.Actor.ORGANIZER, actorId))
                .isInstanceOf(ApiException.class);
    }
}
