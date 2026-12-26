package com.bolibazz.scoring;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bolibazz.auction.SquadMemberRepository;
import com.bolibazz.fixtures.FixtureService;
import com.bolibazz.fixtures.MatchLineupRepository;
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
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class ScoringServiceExtraBranchesTest {

    private static ScoringMatchRow row(UUID tid, UUID mid, UUID t1, UUID t2, String stage, String status,
                                       String innings, String resultType, String tieRes, UUID winner) {
        return new ScoringMatchRow(mid, tid, stage, "M1", t1, t2, status, winner, null,
                t1, "BAT", innings, false, tieRes, null, resultType, 0, null, null, null, null);
    }

    private static DeliveryRow del(UUID tid, UUID mid, String inn, int seq, UUID bowler, UUID b1, UUID b2, String out, int runs) {
        return new DeliveryRow(UUID.randomUUID(), tid, mid, inn, 1, seq, seq, bowler, b1, b2,
                out, runs, 0, true, false, null, null, false, false, Instant.now(), "org");
    }

    @Test
    void scoringService_coversSubmitConfirmSuperOverAndAlreadyDecidedGuards() {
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
        UUID bowl = UUID.randomUUID();
        UUID actorId = UUID.randomUUID();
        Audit.Actor actor = Audit.Actor.ORGANIZER;

        when(rulesRepo.find(tid)).thenReturn(Optional.of(new Versioned(Rules.defaults(), 0)));

        // walkover & abandon already decided
        ScoringMatchRow official = row(tid, mid, t1, t2, "LEAGUE", "OFFICIAL", "2", "ABANDONED", null, null);
        when(matches.findForUpdate(tid, mid)).thenReturn(Optional.of(official));
        assertThatThrownBy(() -> svc.walkover(tid, mid, 0, t1, "x", actor, actorId)).isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> svc.abandon(tid, mid, 0, "x", actor, actorId)).isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> svc.suspend(tid, mid, 0, "x", actor, actorId)).isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> svc.resume(tid, mid, 0, actor, actorId)).isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> svc.returnScorecard(tid, mid, 0, "x", actor, actorId)).isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> svc.confirmResult(tid, mid, 0, actor, actorId)).isInstanceOf(ApiException.class);

        // endInnings on innings 2 & invalid
        ScoringMatchRow live2 = row(tid, mid, t1, t2, "LEAGUE", "LIVE", "2", null, null, null);
        when(matches.findForUpdate(tid, mid)).thenReturn(Optional.of(live2));
        when(matches.find(tid, mid)).thenReturn(Optional.of(live2));
        when(deliveries.byMatchAndInnings(tid, mid, "1")).thenReturn(List.of(del(tid, mid, "1", 1, bowl, b1, b2, "FOUR", 4)));
        when(deliveries.byMatchAndInnings(tid, mid, "2")).thenReturn(List.of(del(tid, mid, "2", 1, bowl, b2, b1, "DOT", 0)));
        svc.endInnings(tid, mid, 0, actor, actorId);
        verify(matches).setResultAndTieResolution(tid, mid, "NORMAL", null, t1);

        ScoringMatchRow liveSoB = row(tid, mid, t1, t2, "LEAGUE", "SUPER_OVER", "SO1B", null, null, null);
        when(matches.findForUpdate(tid, mid)).thenReturn(Optional.of(liveSoB));
        assertThatThrownBy(() -> svc.endInnings(tid, mid, 0, actor, actorId)).isInstanceOf(ApiException.class);

        // submitScorecard: tied knockout enters SUPER_OVER
        ScoringMatchRow koLive2 = row(tid, mid, t1, t2, "KNOCKOUT", "LIVE", "2", null, null, null);
        ScoringMatchRow koSo = row(tid, mid, t1, t2, "KNOCKOUT", "SUPER_OVER", null, null, null, null);
        when(matches.findForUpdate(tid, mid)).thenReturn(Optional.of(koLive2), Optional.of(koSo));
        when(deliveries.byMatchAndInnings(tid, mid, "2")).thenReturn(List.of(del(tid, mid, "2", 1, bowl, b2, b1, "FOUR", 4)));
        assertThat(svc.submitScorecard(tid, mid, 0, actor, actorId).status()).isEqualTo("SUPER_OVER");

        // submitScorecard: knockout without winner -> WINNER_REQUIRED
        ScoringMatchRow koNoWinner = row(tid, mid, t1, t2, "KNOCKOUT", "LIVE", "1", null, null, null);
        when(matches.findForUpdate(tid, mid)).thenReturn(Optional.of(koNoWinner));
        assertThatThrownBy(() -> svc.submitScorecard(tid, mid, 0, actor, actorId)).isInstanceOf(ApiException.class);

        // confirmResult: knockout without winner on SO -> SUPER_OVER_OUTCOME_REQUIRED; with HIGHER_SEED -> allowed
        ScoringMatchRow koAwaitSo = row(tid, mid, t1, t2, "PLAYOFF", "AWAITING_CONFIRMATION", "SO1", null, null, null);
        when(matches.findForUpdate(tid, mid)).thenReturn(Optional.of(koAwaitSo));
        assertThatThrownBy(() -> svc.confirmResult(tid, mid, 0, actor, actorId)).isInstanceOf(ApiException.class);

        ScoringMatchRow koHigherSeed = row(tid, mid, t1, t2, "PLAYOFF", "AWAITING_CONFIRMATION", "1", null, "HIGHER_SEED", null);
        when(matches.findForUpdate(tid, mid)).thenReturn(Optional.of(koHigherSeed));
        when(matches.setStatusAndResult(tid, mid, "OFFICIAL", "HIGHER_SEED", null, 0)).thenReturn(true);
        svc.confirmResult(tid, mid, 0, actor, actorId);
        verify(standings).onResultOfficial(tid, mid);
    }
}
