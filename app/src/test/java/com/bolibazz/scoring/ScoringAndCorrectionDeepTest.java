package com.bolibazz.scoring;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bolibazz.auction.SquadMemberRepository;
import com.bolibazz.auction.SquadMemberRepository.MemberRow;
import com.bolibazz.fixtures.FixtureService;
import com.bolibazz.fixtures.MatchLineupRepository;
import com.bolibazz.fixtures.MatchLineupRepository.LineupRow;
import com.bolibazz.scoring.CorrectionRequestRepository.CorrectionRow;
import com.bolibazz.scoring.DeliveryRepository.DeliveryRow;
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
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

class ScoringAndCorrectionDeepTest {

    private static ScoringMatchRow match(UUID tid, UUID mid, UUID t1, UUID t2, String stage, String status,
                                         String innings, UUID wonToss, String decision,
                                         UUID repeatTeam, Integer repeatOver, boolean freeHit,
                                         String sessionId, Integer credVer, int version) {
        return new ScoringMatchRow(mid, tid, stage, "M1", t1, t2, status, null, repeatTeam,
                wonToss, decision, innings, freeHit, null, repeatOver, null, version, null,
                null, sessionId, credVer);
    }

    private static DeliveryRow del(UUID id, UUID tid, UUID mid, String inn, int over, int ballInOver, int seq,
                                 UUID bowler, UUID striker, UUID nonStriker, String outcome,
                                 int runsBat, int runsExt, boolean legal, UUID dismissed, String dismissalType) {
        return new DeliveryRow(id, tid, mid, inn, over, ballInOver, seq, bowler, striker, nonStriker,
                outcome, runsBat, runsExt, legal, false, dismissed, dismissalType, false, false,
                Instant.now(), "org");
    }

    private static Rules customRules(boolean requireApproval) {
        Rules d = Rules.defaults();
        return new Rules(d.format(), d.teamCount(), d.squadSize(), d.playingSide(),
                d.batMin(), d.batMax(), d.bowlMin(), d.bowlMax(), d.arMin(), d.arMax(),
                d.purse(), d.basePrice(), d.minIncrement(), d.topupFeeInr(), d.topupPoints(), d.topupMax(),
                d.oversPerSide(), Rules.BowlingPatternType.CUSTOM, List.of(2, 1, 1, 1),
                d.lastBatterPlaysAlone(), d.soloRunCounting(), d.freeHit(), d.tiePolicy(),
                d.pointsWin(), d.pointsTie(), d.pointsNoResult(), d.pointsLoss(),
                d.tieBreakers(), d.roundRobin(), d.playoffFormat(), d.registrationFeeInr(),
                d.refundBeforeAuction(), d.refundAfterAuctionStart(), d.refundReleasedUnapproved(),
                d.photoRequired(), d.mvpPointsRun(), d.mvpPointsWicket(), d.mvpPointsDot(),
                d.outlookThresholdPct(), requireApproval);
    }

    private static BallRequest ball(int num, String control, Integer runs, String dismissal, UUID dismissedId,
                                    UUID bowler, UUID striker, UUID nonStriker) {
        return new BallRequest(num, control, runs, dismissal, dismissedId, null, null, bowler, striker, nonStriker, null);
    }

    @Test
    void scoringService_coversAllGuardAndTransitionBranches() {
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
        UUID bowler1 = UUID.randomUUID();
        UUID bowler2 = UUID.randomUUID();
        UUID bat1 = UUID.randomUUID();
        UUID bat2 = UUID.randomUUID();
        Audit.Actor actor = Audit.Actor.ORGANIZER;

        when(rulesRepo.find(tid)).thenReturn(Optional.of(new Versioned(customRules(true), 0)));

        // takeoverScoring
        ScoringMatchRow scheduled = match(tid, mid, t1, t2, "LEAGUE", "SCHEDULED", null, null, null, null, null, false, null, null, 0);
        when(matches.findForUpdate(tid, mid)).thenReturn(Optional.of(scheduled));
        assertThatThrownBy(() -> svc.takeoverScoring(tid, mid, 0, actor, actorId, new ScorerDevice("s1", 1)))
                .isInstanceOf(ApiException.class);
        ScoringMatchRow live = match(tid, mid, t1, t2, "LEAGUE", "LIVE", "1", t1, "BAT", null, null, false, "s1", 1, 0);
        when(matches.findForUpdate(tid, mid)).thenReturn(Optional.of(live));
        when(matches.find(tid, mid)).thenReturn(Optional.of(live));
        svc.takeoverScoring(tid, mid, 0, actor, actorId, new ScorerDevice("s2", 1));
        verify(matches).setScoringClaim(tid, mid, "s2", 1);

        // setOvers branches
        when(matches.findForUpdate(tid, mid)).thenReturn(Optional.of(live));
        assertThatThrownBy(() -> svc.setOvers(tid, mid, 0, 2, actor, actorId)).isInstanceOf(ApiException.class);
        when(matches.findForUpdate(tid, mid)).thenReturn(Optional.of(scheduled));
        assertThatThrownBy(() -> svc.setOvers(tid, mid, 0, 0, actor, actorId)).isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> svc.setOvers(tid, mid, 0, 99, actor, actorId)).isInstanceOf(ApiException.class);
        when(matches.setOversOverride(tid, mid, 4, 0)).thenReturn(false, true);
        assertThatThrownBy(() -> svc.setOvers(tid, mid, 0, 4, actor, actorId)).isInstanceOf(ApiException.class);
        svc.setOvers(tid, mid, 0, 4, actor, actorId);

        // startMatch branches
        assertThatThrownBy(() -> svc.startMatch(tid, mid, 0, new TossRequest(t1, "BAT"), actor, actorId, null))
                .isInstanceOf(ApiException.class);
        ScoringMatchRow lineupsSet = match(tid, mid, t1, t2, "LEAGUE", "LINEUPS_SET", null, null, null, null, null, false, null, null, 0);
        when(matches.findForUpdate(tid, mid)).thenReturn(Optional.of(lineupsSet));
        assertThatThrownBy(() -> svc.startMatch(tid, mid, 0, null, actor, actorId, null)).isInstanceOf(ApiException.class);
        when(matches.otherScorerLiveMatch(tid, mid, 1)).thenReturn(Optional.of("Other Match"));
        assertThatThrownBy(() -> svc.startMatch(tid, mid, 0, new TossRequest(t1, "BAT"), actor, actorId, new ScorerDevice("s1", 1)))
                .isInstanceOf(ApiException.class);
        when(matches.otherScorerLiveMatch(tid, mid, 1)).thenReturn(Optional.empty());
        when(matches.recordToss(tid, mid, t1, "BAT", null, 0)).thenReturn(false, true);
        assertThatThrownBy(() -> svc.startMatch(tid, mid, 0, new TossRequest(t1, "BAT"), actor, actorId, null))
                .isInstanceOf(ApiException.class);
        svc.startMatch(tid, mid, 0, new TossRequest(t1, "BAT"), actor, actorId, new ScorerDevice("s1", 1));

        // recordBall validation & guard branches
        assertThatThrownBy(() -> svc.recordBall(tid, mid, null, null, actor, actorId, null)).isInstanceOf(ApiException.class);
        UUID ikey = UUID.randomUUID();
        assertThatThrownBy(() -> svc.recordBall(tid, mid, ikey, ball(1, " ", null, null, null, null, null, null), actor, actorId, null))
                .isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> svc.recordBall(tid, mid, ikey, ball(1, "NOPE", null, null, null, null, null, null), actor, actorId, null))
                .isInstanceOf(ApiException.class);

        when(matches.findForUpdate(tid, mid)).thenReturn(Optional.of(live));
        assertThatThrownBy(() -> svc.recordBall(tid, mid, ikey, ball(1, "DOT", null, null, null, null, null, null),
                actor, actorId, new ScorerDevice("other", 1))).isInstanceOf(ApiException.class);

        ScoringMatchRow susp2 = match(tid, mid, t1, t2, "LEAGUE", "INNINGS2_SUSPENDED", "2", t1, "BAT", null, null, false, null, null, 0);
        when(matches.findForUpdate(tid, mid)).thenReturn(Optional.of(susp2));
        assertThatThrownBy(() -> svc.recordBall(tid, mid, ikey, ball(1, "DOT", null, null, null, null, null, null),
                actor, actorId, null)).isInstanceOf(ApiException.class);

        when(matches.findForUpdate(tid, mid)).thenReturn(Optional.of(scheduled));
        assertThatThrownBy(() -> svc.recordBall(tid, mid, ikey, ball(1, "DOT", null, null, null, null, null, null),
                actor, actorId, null)).isInstanceOf(ApiException.class);

        ScoringMatchRow soNull = match(tid, mid, t1, t2, "LEAGUE", "SUPER_OVER", null, t1, "BAT", null, null, false, null, null, 0);
        when(matches.findForUpdate(tid, mid)).thenReturn(Optional.of(soNull));
        assertThatThrownBy(() -> svc.recordBall(tid, mid, ikey, ball(1, "DOT", null, null, null, null, null, null),
                actor, actorId, null)).isInstanceOf(ApiException.class);

        // idempotency conflict & retry
        when(matches.findForUpdate(tid, mid)).thenReturn(Optional.of(live));
        when(idempotency.claim(eq(actorId), eq(ikey), any())).thenReturn(false);
        when(idempotency.find(actorId, ikey)).thenReturn(Optional.of(new IdempotencyRepository.Entry("different", mid)));
        assertThatThrownBy(() -> svc.recordBall(tid, mid, ikey, ball(1, "DOT", null, null, null, null, null, null),
                actor, actorId, null)).isInstanceOf(ApiException.class);

        BallRequest dotReq = ball(1, "DOT", null, null, null, bowler1, bat1, bat2);
        String dotHash = ikey + "|1|DOT|null|null|null";
        when(idempotency.find(actorId, ikey)).thenReturn(Optional.of(new IdempotencyRepository.Entry(dotHash, mid)));
        assertThat(svc.recordBall(tid, mid, ikey, dotReq, actor, actorId, null)).isEqualTo(live);

        // stale ball number
        when(idempotency.claim(eq(actorId), eq(ikey), any())).thenReturn(true);
        when(deliveries.byMatchAndInnings(tid, mid, "1")).thenReturn(List.of());
        assertThatThrownBy(() -> svc.recordBall(tid, mid, ikey, ball(2, "DOT", null, null, null, bowler1, bat1, bat2),
                actor, actorId, null)).isInstanceOf(ApiException.class);

        // repeat bowler confirmation required (oversOverride=1 so overNumber 1 == oversLimit)
        ScoringMatchRow repeatMatch = new ScoringMatchRow(mid, tid, "LEAGUE", "M1", t1, t2, "LIVE", null, t2,
                t1, "BAT", "1", false, null, null, null, 0, null, 1, null, null);
        when(matches.findForUpdate(tid, mid)).thenReturn(Optional.of(repeatMatch));
        when(squadMembers.find(tid, bowler1)).thenReturn(Optional.of(new MemberRow(bowler1, tid, t2, UUID.randomUUID(), "BOWLER", 100, "AUCTION", 1, UUID.randomUUID(), "ACTIVE", Instant.now(), null, null, null)));
        assertThatThrownBy(() -> svc.recordBall(tid, mid, ikey, dotReq, actor, actorId, null))
                .isInstanceOf(ApiException.class);

        // runs invalid, retired hurt without id, duplicate batter, non-striker bowled, happy path
        when(matches.findForUpdate(tid, mid)).thenReturn(Optional.of(live));
        assertThatThrownBy(() -> svc.recordBall(tid, mid, ikey, ball(1, "RUNS", 0, null, null, bowler1, bat1, bat2),
                actor, actorId, null)).isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> svc.recordBall(tid, mid, ikey, ball(1, "RETIRED_HURT", null, null, null, bowler1, bat1, bat2),
                actor, actorId, null)).isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> svc.recordBall(tid, mid, ikey, ball(1, "DOT", null, null, null, bowler1, bat1, bat1),
                actor, actorId, null)).isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> svc.recordBall(tid, mid, ikey, ball(1, "WICKET", null, "BOWLED", bat2, bowler1, bat1, bat2),
                actor, actorId, null)).isInstanceOf(ApiException.class);

        when(deliveries.nextSequence(tid, mid, "1")).thenReturn(1);
        svc.recordBall(tid, mid, ikey, dotReq, actor, actorId, null);
        verify(deliveries).insert(any(), eq(tid), eq(mid), eq("1"), eq(1), eq(1), eq(1), eq(bowler1), eq(bat1), eq(bat2),
                eq("DOT"), eq(0), eq(0), eq(true), eq(false), eq(null), eq(null), eq(false), any(), eq(null), eq(false));

        // closeInnings1Again
        assertThatThrownBy(() -> svc.closeInnings1Again(tid, mid, 0, actor, actorId)).isInstanceOf(ApiException.class);
        ScoringMatchRow susp1 = match(tid, mid, t1, t2, "LEAGUE", "INNINGS2_SUSPENDED", "1", t1, "BAT", null, null, false, null, null, 0);
        when(matches.findForUpdate(tid, mid)).thenReturn(Optional.of(susp1));
        when(corrections.pendingForMatch(tid, mid)).thenReturn(Optional.of(mock(CorrectionRow.class)));
        assertThatThrownBy(() -> svc.closeInnings1Again(tid, mid, 0, actor, actorId)).isInstanceOf(ApiException.class);
        when(corrections.pendingForMatch(tid, mid)).thenReturn(Optional.empty());
        when(matches.setStatusAndCurrentInnings(tid, mid, "LIVE", "2", 0)).thenReturn(true);
        svc.closeInnings1Again(tid, mid, 0, actor, actorId);

        // endInnings, confirmRepeatBowler, suspend, resume, abandon
        when(matches.findForUpdate(tid, mid)).thenReturn(Optional.of(live));
        when(matches.setStatusAndCurrentInnings(tid, mid, "LIVE", "2", 0)).thenReturn(true);
        svc.endInnings(tid, mid, 0, actor, actorId);
        svc.confirmRepeatBowler(tid, mid, 0, 2, true, actor, actorId);
        svc.confirmRepeatBowler(tid, mid, 0, 2, false, actor, actorId);
        when(matches.setStatus(tid, mid, "SUSPENDED", 0)).thenReturn(true);
        svc.suspend(tid, mid, 0, "rain", actor, actorId);
        ScoringMatchRow suspMatch = match(tid, mid, t1, t2, "LEAGUE", "SUSPENDED", "1", t1, "BAT", null, null, false, null, null, 0);
        when(matches.findForUpdate(tid, mid)).thenReturn(Optional.of(suspMatch));
        when(matches.setStatus(tid, mid, "LIVE", 0)).thenReturn(true);
        svc.resume(tid, mid, 0, actor, actorId);
        when(matches.setStatusAndResult(tid, mid, "OFFICIAL", "ABANDONED", null, 0)).thenReturn(true);
        svc.abandon(tid, mid, 0, "wet", actor, actorId);

        // submitScorecard auto-official & returnScorecard & confirmResult
        when(rulesRepo.find(tid)).thenReturn(Optional.of(new Versioned(customRules(false), 0)));
        ScoringMatchRow awaiting = match(tid, mid, t1, t2, "LEAGUE", "AWAITING_CONFIRMATION", "2", t1, "BAT", null, null, false, null, null, 0);
        when(matches.findForUpdate(tid, mid)).thenReturn(Optional.of(awaiting));
        when(matches.setStatus(tid, mid, "OFFICIAL", 0)).thenReturn(true);
        svc.submitScorecard(tid, mid, 0, actor, actorId);

        when(matches.setStatus(tid, mid, "RETURNED", 0)).thenReturn(true);
        svc.returnScorecard(tid, mid, 0, "fix", actor, actorId);

        ScoringMatchRow koAwaiting = match(tid, mid, t1, t2, "KNOCKOUT", "AWAITING_CONFIRMATION", "2", t1, "BAT", null, null, false, null, null, 0);
        when(matches.findForUpdate(tid, mid)).thenReturn(Optional.of(koAwaiting));
        when(deliveries.byMatchAndInnings(tid, mid, "1")).thenReturn(List.of(del(UUID.randomUUID(), tid, mid, "1", 1, 1, 1, bowler1, bat1, bat2, "FOUR", 4, 0, true, null, null)));
        when(deliveries.byMatchAndInnings(tid, mid, "2")).thenReturn(List.of(del(UUID.randomUUID(), tid, mid, "2", 1, 1, 1, bowler2, bat2, bat1, "DOT", 0, 0, true, null, null)));
        when(matches.setStatusAndResult(tid, mid, "OFFICIAL", "NORMAL", t1, 0)).thenReturn(true);
        svc.confirmResult(tid, mid, 0, actor, actorId);
        verify(fixtures).advanceWinner(tid, mid, t1);

        // Additional ScoringService branches: SO1B target reached, soloBatter PAIRS_ONLY, mid-over bowler change, BOX_OUT, endInnings SO1
        Rules soloPairsRules = new Rules(customRules(true).format(), customRules(true).teamCount(), customRules(true).squadSize(),
                customRules(true).playingSide(), customRules(true).batMin(), customRules(true).batMax(),
                customRules(true).bowlMin(), customRules(true).bowlMax(), customRules(true).arMin(), customRules(true).arMax(),
                customRules(true).purse(), customRules(true).basePrice(), customRules(true).minIncrement(),
                customRules(true).topupFeeInr(), customRules(true).topupPoints(), customRules(true).topupMax(),
                customRules(true).oversPerSide(), Rules.BowlingPatternType.CUSTOM, List.of(2, 1, 1, 1),
                true, Rules.SoloRunCounting.PAIRS_ONLY, true, Rules.TiePolicy.SUPER_OVER_ALWAYS,
                2, 1, 1, 0, Rules.DEFAULT_TIE_BREAKERS, Rules.RoundRobin.SINGLE, Rules.PlayoffFormat.TOP4,
                0, Rules.Refund.FULL, Rules.Refund.NONE, Rules.Refund.FULL, false, 1, 12, 1, 50, true);
        when(rulesRepo.find(tid)).thenReturn(Optional.of(new Versioned(soloPairsRules, 0)));

        ScoringMatchRow so1b = match(tid, mid, t1, t2, "LEAGUE", "SUPER_OVER", "SO1B", t1, "BAT", null, null, false, null, null, 0);
        when(matches.findForUpdate(tid, mid)).thenReturn(Optional.of(so1b));
        when(deliveries.byMatchAndInnings(tid, mid, "SO1")).thenReturn(List.of(
                del(UUID.randomUUID(), tid, mid, "SO1", 1, 1, 1, bowler1, bat1, bat2, "ONE", 1, 0, true, null, null)));
        when(deliveries.byMatchAndInnings(tid, mid, "SO1B")).thenReturn(List.of(
                del(UUID.randomUUID(), tid, mid, "SO1B", 1, 1, 1, bowler2, bat2, bat1, "TWO", 2, 0, true, null, null)));
        assertThatThrownBy(() -> svc.recordBall(tid, mid, ikey, ball(2, "DOT", null, null, null, bowler2, bat2, bat1), actor, actorId, null))
                .isInstanceOf(ApiException.class);

        ScoringMatchRow so1 = match(tid, mid, t1, t2, "LEAGUE", "SUPER_OVER", "SO1", t1, "BAT", null, null, false, null, null, 0);
        when(matches.findForUpdate(tid, mid)).thenReturn(Optional.of(so1));
        svc.endInnings(tid, mid, 0, actor, actorId);

        // soloBatter + PAIRS_ONLY + RETIRED_HURT_NOT_ALLOWED + BOWLER_MID_OVER_CHANGE + BOX_OUT default dismissedId
        when(matches.findForUpdate(tid, mid)).thenReturn(Optional.of(live));
        when(lineups.byMatchAndTeam(tid, mid, t1)).thenReturn(List.of(
                new LineupRow(UUID.randomUUID(), tid, mid, t1, bat1, Instant.now()),
                new LineupRow(UUID.randomUUID(), tid, mid, t1, bat2, Instant.now())));
        DeliveryRow wktBall = del(UUID.randomUUID(), tid, mid, "1", 1, 1, 1, bowler1, bat1, bat2, "WICKET", 0, 0, true, bat1, "BOWLED");
        when(deliveries.byMatchAndInnings(tid, mid, "1")).thenReturn(List.of(wktBall));
        assertThatThrownBy(() -> svc.recordBall(tid, mid, ikey, ball(2, "DOT", null, null, null, bowler2, bat2, null), actor, actorId, null))
                .isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> svc.recordBall(tid, mid, ikey, ball(2, "RETIRED_HURT", null, null, bat2, bowler1, bat2, null), actor, actorId, null))
                .isInstanceOf(ApiException.class);
        when(deliveries.nextSequence(tid, mid, "1")).thenReturn(2);
        svc.recordBall(tid, mid, ikey, ball(2, "RUNS", 1, null, null, bowler1, bat2, null), actor, actorId, null);
        svc.recordBall(tid, mid, ikey, ball(2, "BOX_OUT", null, null, null, bowler1, bat2, null), actor, actorId, null);
    }

    @Test
    void correctionService_coversProposeDecideReopenAndReplaceWinner() {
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
        UUID bowler1 = UUID.randomUUID();
        UUID bat1 = UUID.randomUUID();
        UUID bat2 = UUID.randomUUID();
        UUID actorId = UUID.randomUUID();
        Audit.Actor actor = Audit.Actor.ORGANIZER;

        Rules rules = Rules.defaults();
        when(rulesRepo.find(tid)).thenReturn(Optional.of(new Versioned(rules, 0)));

        DeliveryRow d1 = del(did, tid, mid, "1", 1, 1, 1, bowler1, bat1, bat2, "DOT", 0, 0, true, null, null);
        when(deliveries.find(tid, did)).thenReturn(Optional.of(d1));

        // propose guards & success
        assertThatThrownBy(() -> svc.propose(tid, mid, null, did, Map.of("control", "FOUR"), "fix", "SCORER", actor, actorId))
                .isInstanceOf(ApiException.class);
        UUID ikey = UUID.randomUUID();
        when(idempotency.claim(eq(actorId), eq(ikey), any())).thenReturn(true);
        when(corrections.pendingForMatch(tid, mid)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> svc.propose(tid, mid, ikey, did, Map.of("control", "FOUR"), " ", "SCORER", actor, actorId))
                .isInstanceOf(ApiException.class);
        CorrectionRow pending = new CorrectionRow(cid, tid, mid, did, "{}", "{\"control\":\"FOUR\"}", "typo", "SCORER",
                "PENDING", false, null, null, null, Instant.now());
        ScoringMatchRow liveForPropose = match(tid, mid, t1, t2, "LEAGUE", "LIVE", "1", t1, "BAT", null, null, false, null, null, 0);
        when(matches.find(tid, mid)).thenReturn(Optional.of(liveForPropose));
        when(deliveries.byMatch(tid, mid)).thenReturn(List.of(d1));
        when(corrections.find(eq(tid), any())).thenReturn(Optional.of(pending));
        svc.propose(tid, mid, ikey, did, Map.of("control", "FOUR"), "typo", "SCORER", actor, actorId);

        // decide: reject
        when(corrections.findForUpdate(tid, cid)).thenReturn(Optional.of(pending));
        svc.decide(tid, mid, cid, false, null, actor, actorId);
        verify(corrections).decide(tid, cid, "REJECTED", null, actorId);

        // decide: approve -> NORMAL_RECALC on OFFICIAL match
        ScoringMatchRow official = match(tid, mid, t1, t2, "LEAGUE", "OFFICIAL", "2", t1, "BAT", null, null, false, null, null, 0);
        when(matches.find(tid, mid)).thenReturn(Optional.of(official));
        when(matches.findForUpdate(tid, mid)).thenReturn(Optional.of(official));
        when(deliveries.byMatchAndInnings(tid, mid, "1")).thenReturn(List.of(d1));
        when(deliveries.byMatchAndInnings(tid, mid, "2")).thenReturn(List.of());
        when(lineups.byMatchAndTeam(tid, mid, t1)).thenReturn(List.of(
                new LineupRow(UUID.randomUUID(), tid, mid, t1, bat1, Instant.now()),
                new LineupRow(UUID.randomUUID(), tid, mid, t1, bat2, Instant.now())));
        svc.decide(tid, cid, true, null, actor, actorId);
        verify(deliveries).applyCorrection(eq(tid), eq(did), eq("FOUR"), eq(4), eq(0), eq(true), eq(null), eq(null));
        verify(standings).onResultOfficial(tid, mid);

        // reopenOfficialResult & replaceWinner
        svc.reopenOfficialResult(tid, mid, 0, "review", actor, actorId);
        ScoringMatchRow underCorr = match(tid, mid, t1, t2, "LEAGUE", "UNDER_CORRECTION", "2", t1, "BAT", null, null, false, null, null, 0);
        when(matches.findForUpdate(tid, mid)).thenReturn(Optional.of(underCorr));
        svc.replaceWinner(tid, mid, 0, t2, actor, actorId);
        verify(fixtures).replaceWinner(tid, mid, t2);
    }
}
