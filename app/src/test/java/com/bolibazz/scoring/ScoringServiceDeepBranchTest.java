package com.bolibazz.scoring;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bolibazz.auction.SquadMemberRepository;
import com.bolibazz.auction.SquadMemberRepository.MemberRow;
import com.bolibazz.fixtures.FixtureService;
import com.bolibazz.fixtures.MatchLineupRepository;
import com.bolibazz.fixtures.MatchLineupRepository.LineupRow;
import com.bolibazz.scoring.DeliveryRepository.DeliveryRow;
import com.bolibazz.scoring.ScoringDtos.BallRequest;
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
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class ScoringServiceDeepBranchTest {

    private static DeliveryRow del(UUID tid, UUID mid, String inn, int over, int seq, String outcome,
                                   int rb, int re, boolean legal, UUID bowler, UUID striker, UUID nonStriker) {
        return new DeliveryRow(UUID.randomUUID(), tid, mid, inn, over, seq, seq, bowler, striker, nonStriker,
                outcome, rb, re, legal, false, null, null, false, false, Instant.now(), "SCORER");
    }

    private static ScoringMatchRow match(UUID tid, UUID mid, UUID t1, UUID t2, String status, String innings,
                                         UUID repeatTeam, Integer confirmedOver, String stage, String resultType,
                                         UUID winner, String sess, Integer credVer) {
        return new ScoringMatchRow(mid, tid, stage, null, t1, t2, status, winner, repeatTeam, t1, "BAT",
                innings, false, null, confirmedOver, resultType, 1, null, null, sess, credVer);
    }

    @Test
    void recordBall_coversDeviceConflictTargetReachedBowlingAndWicketGuards() {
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
        UUID b1 = UUID.randomUUID();
        UUID b2 = UUID.randomUUID();
        UUID p1 = UUID.randomUUID();
        UUID p2 = UUID.randomUUID();

        when(rulesRepo.find(tid)).thenReturn(Optional.of(new Versioned(Rules.defaults(), 0)));
        when(idempotency.claim(any(), any(), any())).thenReturn(true);

        // SCORED_ON_ANOTHER_DEVICE
        when(matches.findForUpdate(tid, mid)).thenReturn(Optional.of(
                match(tid, mid, t1, t2, "LIVE", "1", null, null, "LEAGUE", null, null, "other-sess", 1)));
        assertThatThrownBy(() -> svc.recordBall(tid, mid, key,
                new BallRequest(1, "DOT", null, null, null, null, null, b1, p1, p2),
                Audit.Actor.SCORER, actorId, new ScorerDevice("my-sess", 1)))
                .isInstanceOf(ApiException.class);

        // TARGET_REACHED in innings 2
        when(matches.findForUpdate(tid, mid)).thenReturn(Optional.of(
                match(tid, mid, t1, t2, "LIVE", "2", null, null, "LEAGUE", null, null, null, null)));
        when(deliveries.byMatchAndInnings(tid, mid, "1")).thenReturn(List.of(
                del(tid, mid, "1", 1, 1, "ONE", 1, 0, true, b1, p1, p2)));
        when(deliveries.byMatchAndInnings(tid, mid, "2")).thenReturn(List.of(
                del(tid, mid, "2", 1, 1, "TWO", 2, 0, true, b1, p1, p2)));
        assertThatThrownBy(() -> svc.recordBall(tid, mid, key,
                new BallRequest(2, "DOT", null, null, null, null, null, b1, p1, p2),
                Audit.Actor.ORGANIZER, actorId, null))
                .isInstanceOf(ApiException.class);

        // STALE_BALL_NUMBER
        when(deliveries.byMatchAndInnings(tid, mid, "2")).thenReturn(List.of());
        assertThatThrownBy(() -> svc.recordBall(tid, mid, key,
                new BallRequest(5, "DOT", null, null, null, null, null, b1, p1, p2),
                Audit.Actor.ORGANIZER, actorId, null))
                .isInstanceOf(ApiException.class);

        // BOWLER_MID_OVER_CHANGE
        when(matches.findForUpdate(tid, mid)).thenReturn(Optional.of(
                match(tid, mid, t1, t2, "LIVE", "1", null, null, "LEAGUE", null, null, null, null)));
        when(deliveries.byMatchAndInnings(tid, mid, "1")).thenReturn(List.of(
                del(tid, mid, "1", 1, 1, "DOT", 0, 0, true, b1, p1, p2)));
        assertThatThrownBy(() -> svc.recordBall(tid, mid, key,
                new BallRequest(2, "DOT", null, null, null, null, null, b2, p1, p2),
                Audit.Actor.ORGANIZER, actorId, null))
                .isInstanceOf(ApiException.class);

        // BOWLER_CONSECUTIVE_OVERS & BOWLER_OVER_LIMIT_REACHED
        List<DeliveryRow> fullOver1 = List.of(
                del(tid, mid, "1", 1, 1, "DOT", 0, 0, true, b1, p1, p2),
                del(tid, mid, "1", 1, 2, "DOT", 0, 0, true, b1, p1, p2),
                del(tid, mid, "1", 1, 3, "DOT", 0, 0, true, b1, p1, p2),
                del(tid, mid, "1", 1, 4, "DOT", 0, 0, true, b1, p1, p2),
                del(tid, mid, "1", 1, 5, "DOT", 0, 0, true, b1, p1, p2),
                del(tid, mid, "1", 1, 6, "DOT", 0, 0, true, b1, p1, p2)
        );
        when(deliveries.byMatchAndInnings(tid, mid, "1")).thenReturn(fullOver1);
        assertThatThrownBy(() -> svc.recordBall(tid, mid, key,
                new BallRequest(7, "DOT", null, null, null, null, null, b1, p1, p2),
                Audit.Actor.ORGANIZER, actorId, null))
                .isInstanceOf(ApiException.class);

        // Over 2 bowled by b2, then over 3 tries b1 again (FRESH_EVERY_OVER) -> BOWLER_OVER_LIMIT_REACHED
        List<DeliveryRow> twoOvers = new java.util.ArrayList<>(fullOver1);
        for (int i = 1; i <= 6; i++) {
            twoOvers.add(del(tid, mid, "1", 2, 6 + i, "DOT", 0, 0, true, b2, p1, p2));
        }
        when(deliveries.byMatchAndInnings(tid, mid, "1")).thenReturn(twoOvers);
        assertThatThrownBy(() -> svc.recordBall(tid, mid, key,
                new BallRequest(13, "DOT", null, null, null, null, null, b1, p1, p2),
                Audit.Actor.ORGANIZER, actorId, null))
                .isInstanceOf(ApiException.class);

        // NON_STRIKER_NOT_ELIGIBLE (BOX_OUT on nonStriker)
        when(deliveries.byMatchAndInnings(tid, mid, "1")).thenReturn(List.of());
        assertThatThrownBy(() -> svc.recordBall(tid, mid, key,
                new BallRequest(1, "BOX_OUT", null, "BOX_OUT", p2, null, null, b1, p1, p2),
                Audit.Actor.ORGANIZER, actorId, null))
                .isInstanceOf(ApiException.class);

        // DISMISSED_BATTER_REQUIRED (striker null on BOX_OUT)
        assertThatThrownBy(() -> svc.recordBall(tid, mid, key,
                new BallRequest(1, "BOX_OUT", null, "BOX_OUT", null, null, null, b1, null, null),
                Audit.Actor.ORGANIZER, actorId, null))
                .isInstanceOf(ApiException.class);
    }

    @Test
    void lifecycleMethods_coverCloseInnings1ConfirmRepeatEndInningsSubmitReturnConfirmAbandon() {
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

        when(rulesRepo.find(tid)).thenReturn(Optional.of(new Versioned(Rules.defaults(), 0)));

        // closeInnings1Again when not INNINGS2_SUSPENDED
        when(matches.findForUpdate(tid, mid)).thenReturn(Optional.of(
                match(tid, mid, t1, t2, "LIVE", "1", null, null, "LEAGUE", null, null, null, null)));
        assertThatThrownBy(() -> svc.closeInnings1Again(tid, mid, 1, Audit.Actor.ORGANIZER, actorId))
                .isInstanceOf(ApiException.class);

        // confirmRepeatBowler when confirmed = true
        when(matches.findForUpdate(tid, mid)).thenReturn(Optional.of(
                match(tid, mid, t1, t2, "OFFICIAL", "1", null, null, "LEAGUE", null, null, null, null)));
        when(matches.find(tid, mid)).thenReturn(Optional.of(
                match(tid, mid, t1, t2, "OFFICIAL", "1", null, 5, "LEAGUE", null, null, null, null)));
        assertThat(svc.confirmRepeatBowler(tid, mid, 1, 5, true, Audit.Actor.ORGANIZER, actorId).repeatBowlerConfirmedOver())
                .isEqualTo(5);

        // confirmRepeatBowler declined -> walkoverFromScoring
        when(matches.findForUpdate(tid, mid)).thenReturn(Optional.of(
                match(tid, mid, t1, t2, "LIVE", "1", t2, null, "LEAGUE", null, null, null, null)));
        when(matches.find(tid, mid)).thenReturn(Optional.of(
                match(tid, mid, t1, t2, "WALKOVER", "1", t2, null, "LEAGUE", "WALKOVER", t1, null, null)));
        svc.confirmRepeatBowler(tid, mid, 1, 5, false, Audit.Actor.ORGANIZER, actorId);
        verify(fixtures).walkoverFromScoring(tid, mid, t1, "Repeat-bowler confirmation declined.");

        // endInnings: wrong status, SO1 -> SO1B
        when(matches.findForUpdate(tid, mid)).thenReturn(Optional.of(
                match(tid, mid, t1, t2, "OFFICIAL", "1", null, null, "LEAGUE", null, null, null, null)));
        assertThatThrownBy(() -> svc.endInnings(tid, mid, 1, Audit.Actor.ORGANIZER, actorId))
                .isInstanceOf(ApiException.class);
        when(matches.findForUpdate(tid, mid)).thenReturn(Optional.of(
                match(tid, mid, t1, t2, "SUPER_OVER", "SO1", null, null, "PLAYOFF", null, null, null, null)));
        svc.endInnings(tid, mid, 1, Audit.Actor.ORGANIZER, actorId);
        verify(matches).setCurrentInnings(tid, mid, "SO1B");

        // submitScorecard / returnScorecard / confirmResult / abandon guards
        when(matches.findForUpdate(tid, mid)).thenReturn(Optional.of(
                match(tid, mid, t1, t2, "OFFICIAL", "2", null, null, "LEAGUE", "NORMAL", t1, null, null)));
        assertThatThrownBy(() -> svc.submitScorecard(tid, mid, 1, Audit.Actor.SCORER, actorId))
                .isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> svc.returnScorecard(tid, mid, 1, "fix", Audit.Actor.ORGANIZER, actorId))
                .isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> svc.confirmResult(tid, mid, 1, Audit.Actor.ORGANIZER, actorId))
                .isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> svc.abandon(tid, mid, 1, "rain", Audit.Actor.ORGANIZER, actorId))
                .isInstanceOf(ApiException.class);
    }
}
