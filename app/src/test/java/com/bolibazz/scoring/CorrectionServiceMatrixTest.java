package com.bolibazz.scoring;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bolibazz.fixtures.FixtureService;
import com.bolibazz.fixtures.MatchLineupRepository;
import com.bolibazz.fixtures.MatchLineupRepository.LineupRow;
import com.bolibazz.scoring.CorrectionRequestRepository.CorrectionRow;
import com.bolibazz.scoring.DeliveryRepository.DeliveryRow;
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
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

class CorrectionServiceMatrixTest {

    private static DeliveryRow del(UUID id, UUID tid, UUID mid, String inn, int over, int ball, int seq,
                                 UUID bowler, UUID striker, UUID nonStriker, String outcome,
                                 int runsBat, int runsExt, boolean legal, UUID dismissed, String dismissal) {
        return new DeliveryRow(id, tid, mid, inn, over, ball, seq, bowler, striker, nonStriker,
                outcome, runsBat, runsExt, legal, false, dismissed, dismissal, false, false,
                Instant.now(), "org");
    }

    @Test
    void correctionService_coversAllRemainingDecisionAndCorrectedBallBranches() {
        CorrectionRequestRepository corrections = mock(CorrectionRequestRepository.class);
        DeliveryRepository deliveries = mock(DeliveryRepository.class);
        ScoringMatchRepository matches = mock(ScoringMatchRepository.class);
        FixtureService fixtures = mock(FixtureService.class);
        StandingsService standings = mock(StandingsService.class);
        RulesRepository rulesRepo = mock(RulesRepository.class);
        MatchLineupRepository lineups = mock(MatchLineupRepository.class);
        IdempotencyRepository idempotency = mock(IdempotencyRepository.class);
        Audit audit = mock(Audit.class);
        JsonMapper json = new JsonMapper();
        TournamentEventService events = mock(TournamentEventService.class);

        CorrectionService svc = new CorrectionService(corrections, deliveries, matches, fixtures, standings,
                rulesRepo, lineups, idempotency, audit, json, events);

        UUID tid = UUID.randomUUID();
        UUID mid = UUID.randomUUID();
        UUID did = UUID.randomUUID();
        UUID cid = UUID.randomUUID();
        UUID t1 = UUID.randomUUID();
        UUID t2 = UUID.randomUUID();
        UUID b1 = UUID.randomUUID();
        UUID b2 = UUID.randomUUID();
        UUID bowl = UUID.randomUUID();
        UUID actorId = UUID.randomUUID();
        Audit.Actor actor = Audit.Actor.ORGANIZER;

        Rules d = Rules.defaults();
        Rules oneOverSolo = new Rules(d.format(), d.teamCount(), d.squadSize(), d.playingSide(),
                d.batMin(), d.batMax(), d.bowlMin(), d.bowlMax(), d.arMin(), d.arMax(),
                d.purse(), d.basePrice(), d.minIncrement(), d.topupFeeInr(), d.topupPoints(), d.topupMax(),
                1, d.bowlingPatternType(), d.bowlingPattern(), true, Rules.SoloRunCounting.PAIRS_ONLY,
                d.freeHit(), d.tiePolicy(), d.pointsWin(), d.pointsTie(), d.pointsNoResult(), d.pointsLoss(),
                d.tieBreakers(), d.roundRobin(), d.playoffFormat(), d.registrationFeeInr(),
                d.refundBeforeAuction(), d.refundAfterAuctionStart(), d.refundReleasedUnapproved(),
                d.photoRequired(), d.mvpPointsRun(), d.mvpPointsWicket(), d.mvpPointsDot(),
                d.outlookThresholdPct(), true);
        when(rulesRepo.find(tid)).thenReturn(Optional.of(new Versioned(oneOverSolo, 0)));

        // propose idempotency retry & reuse conflict
        UUID ikey = UUID.randomUUID();
        String hash = ikey + "|" + mid + "|" + did + "|{control=FOUR}|fix";
        CorrectionRow pending = new CorrectionRow(cid, tid, mid, did, "{}", "{\"control\":\"FOUR\"}", "fix", "SCORER", "PENDING", false, null, null, null, Instant.now());
        when(idempotency.claim(eq(actorId), eq(ikey), any())).thenReturn(false);
        when(idempotency.find(actorId, ikey)).thenReturn(Optional.of(new IdempotencyRepository.Entry(hash, cid)));
        when(corrections.find(tid, cid)).thenReturn(Optional.of(pending));
        assertThat(svc.propose(tid, mid, ikey, did, Map.of("control", "FOUR"), "fix", "SCORER", actor, actorId).id()).isEqualTo(cid);

        when(idempotency.find(actorId, ikey)).thenReturn(Optional.of(new IdempotencyRepository.Entry("other", cid)));
        assertThatThrownBy(() -> svc.propose(tid, mid, ikey, did, Map.of("control", "FOUR"), "fix", "SCORER", actor, actorId))
                .isInstanceOf(ApiException.class);

        // decide: already decided, wrong matchId
        CorrectionRow approvedRow = new CorrectionRow(cid, tid, mid, did, "{}", "{}", "fix", "SCORER", "APPROVED", false, null, null, null, Instant.now());
        when(corrections.findForUpdate(tid, cid)).thenReturn(Optional.of(approvedRow));
        assertThatThrownBy(() -> svc.decide(tid, mid, cid, true, null, actor, actorId)).isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> svc.decide(tid, UUID.randomUUID(), cid, true, null, actor, actorId)).isInstanceOf(ApiException.class);

        // SO1B target + correctedBall runsBatter + WIDE fallback + BOWL toss + soloAtDelivery
        DeliveryRow wideDel = del(did, tid, mid, "SO1B", 1, 0, 1, bowl, b1, b2, "WIDE", 0, 2, false, null, null);
        when(deliveries.find(tid, did)).thenReturn(Optional.of(wideDel));
        when(deliveries.byMatchAndInnings(tid, mid, "SO1")).thenReturn(List.of(
                del(UUID.randomUUID(), tid, mid, "SO1", 1, 1, 1, bowl, b1, b2, "ONE", 1, 0, true, null, null)));
        when(deliveries.byMatchAndInnings(tid, mid, "SO1B")).thenReturn(List.of(wideDel));
        ScoringMatchRow soMatch = new ScoringMatchRow(mid, tid, "LEAGUE", "M1", t1, t2, "AWAITING_CONFIRMATION", null, null, t1, "BOWL", "SO1B", false, null, null, "NORMAL", 0, null, null, null, null);
        when(matches.find(tid, mid)).thenReturn(Optional.of(soMatch));
        when(matches.findForUpdate(tid, mid)).thenReturn(Optional.of(soMatch));

        CorrectionRow wideKeep = new CorrectionRow(cid, tid, mid, did, "{}", "{}", "fix", "SCORER", "PENDING", false, null, null, null, Instant.now());
        when(corrections.findForUpdate(tid, cid)).thenReturn(Optional.of(wideKeep));
        when(corrections.find(tid, cid)).thenReturn(Optional.of(wideKeep));
        svc.decide(tid, cid, true, null, actor, actorId);

        // INNINGS_RESTORED on innings 2 + runsBatter + soloAtDelivery + PAIRS_ONLY
        DeliveryRow w1 = del(UUID.randomUUID(), tid, mid, "2", 1, 1, 1, bowl, b1, b2, "WICKET", 0, 0, true, b1, "BOWLED");
        DeliveryRow ball6 = del(did, tid, mid, "2", 1, 2, 2, bowl, b2, b1, "WICKET", 0, 0, true, b2, "BOWLED");
        when(deliveries.find(tid, did)).thenReturn(Optional.of(ball6));
        when(deliveries.byMatchAndInnings(tid, mid, "1")).thenReturn(List.of(
                del(UUID.randomUUID(), tid, mid, "1", 1, 1, 1, bowl, b1, b2, "FOUR", 4, 0, true, null, null)));
        when(deliveries.byMatchAndInnings(tid, mid, "2")).thenReturn(List.of(w1, ball6));
        when(lineups.byMatchAndTeam(tid, mid, t2)).thenReturn(List.of(
                new LineupRow(UUID.randomUUID(), tid, mid, t2, b1, Instant.now()),
                new LineupRow(UUID.randomUUID(), tid, mid, t2, b2, Instant.now())));
        ScoringMatchRow await2 = new ScoringMatchRow(mid, tid, "LEAGUE", "M1", t1, t2, "AWAITING_CONFIRMATION", t1, null, t1, "BAT", "2", false, null, null, "NORMAL", 0, null, null, null, null);
        when(matches.find(tid, mid)).thenReturn(Optional.of(await2));
        when(matches.findForUpdate(tid, mid)).thenReturn(Optional.of(await2));
        CorrectionRow restore2 = new CorrectionRow(cid, tid, mid, did, "{}",
                "{\"control\":\"RUNS\",\"runsBatter\":1,\"dismissal\":null,\"dismissedSquadMemberId\":null}",
                "not out", "SCORER", "PENDING", false, null, null, null, Instant.now());
        when(corrections.findForUpdate(tid, cid)).thenReturn(Optional.of(restore2));
        svc.decide(tid, cid, true, null, actor, actorId);
        verify(matches).setStatusAndCurrentInnings(tid, mid, "LIVE", "2", 0);

        // approveVoid=true on LATER_BALLS_NOW_INVALID + RETURNED match (inn1=2 -> target=3, so changing d1 to FOUR reaches 4 >= 3!)
        DeliveryRow d1 = del(did, tid, mid, "2", 1, 1, 1, bowl, b1, b2, "DOT", 0, 0, true, null, null);
        DeliveryRow d2 = del(UUID.randomUUID(), tid, mid, "2", 1, 2, 2, bowl, b2, b1, "FOUR", 4, 0, true, null, null);
        when(deliveries.find(tid, did)).thenReturn(Optional.of(d1));
        when(deliveries.byMatchAndInnings(tid, mid, "1")).thenReturn(List.of(
                del(UUID.randomUUID(), tid, mid, "1", 1, 1, 1, bowl, b1, b2, "TWO", 2, 0, true, null, null)));
        when(deliveries.byMatchAndInnings(tid, mid, "2")).thenReturn(List.of(d1, d2));
        ScoringMatchRow ret2 = new ScoringMatchRow(mid, tid, "LEAGUE", "M1", t1, t2, "RETURNED", t1, null, t1, "BAT", "2", false, null, null, "NORMAL", 0, null, null, null, null);
        when(matches.find(tid, mid)).thenReturn(Optional.of(ret2));
        when(matches.findForUpdate(tid, mid)).thenReturn(Optional.of(ret2));
        CorrectionRow voidApprove = new CorrectionRow(cid, tid, mid, did, "{}",
                "{\"control\":\"FOUR\",\"runs\":4}", "4 runs", "SCORER", "PENDING", false, null, null, null, Instant.now());
        when(corrections.findForUpdate(tid, cid)).thenReturn(Optional.of(voidApprove));
        svc.decide(tid, cid, true, true, actor, actorId);
        verify(deliveries).markVoidedFrom(tid, mid, "2", 2);
    }
}
