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
import com.bolibazz.scoring.rules.OfficialMatchResult;
import com.bolibazz.shared.ApiException;
import com.bolibazz.shared.Audit;
import com.bolibazz.standings.OfficialMatchSnapshot;
import com.bolibazz.standings.StandingsDrawRepository;
import com.bolibazz.standings.StandingsService;
import com.bolibazz.tournament.IdempotencyRepository;
import com.bolibazz.tournament.RulesRepository;
import com.bolibazz.tournament.RulesRepository.Versioned;
import com.bolibazz.tournament.TeamRepository;
import com.bolibazz.tournament.TeamRepository.TeamRow;
import com.bolibazz.tournament.TournamentService;
import com.bolibazz.tournament.rules.Rules;
import com.bolibazz.viewer.TournamentEventService;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

class StandingsAndCorrectionExtraBranchTest {

    private static DeliveryRow del(UUID id, UUID tid, UUID mid, String inn, int over, int ball, int seq,
                                 UUID bowler, UUID striker, UUID nonStriker, String outcome,
                                 int runsBat, int runsExt, boolean legal, UUID dismissed, String dismissal) {
        return new DeliveryRow(id, tid, mid, inn, over, ball, seq, bowler, striker, nonStriker,
                outcome, runsBat, runsExt, legal, false, dismissed, dismissal, false, false,
                Instant.now(), "org");
    }

    @Test
    void correctionService_coversInningsRestoredVoidApprovalDeclineAndCorrectedBallVariants() {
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
        UUID did1 = UUID.randomUUID();
        UUID did2 = UUID.randomUUID();
        UUID cid = UUID.randomUUID();
        UUID t1 = UUID.randomUUID();
        UUID t2 = UUID.randomUUID();
        UUID b1 = UUID.randomUUID();
        UUID b2 = UUID.randomUUID();
        UUID bowl = UUID.randomUUID();
        UUID actorId = UUID.randomUUID();
        Audit.Actor actor = Audit.Actor.ORGANIZER;

        Rules d = Rules.defaults();
        Rules oneOver = new Rules(d.format(), d.teamCount(), d.squadSize(), d.playingSide(),
                d.batMin(), d.batMax(), d.bowlMin(), d.bowlMax(), d.arMin(), d.arMax(),
                d.purse(), d.basePrice(), d.minIncrement(), d.topupFeeInr(), d.topupPoints(), d.topupMax(),
                1, d.bowlingPatternType(), d.bowlingPattern(), true, Rules.SoloRunCounting.PAIRS_ONLY,
                d.freeHit(), d.tiePolicy(), d.pointsWin(), d.pointsTie(), d.pointsNoResult(), d.pointsLoss(),
                d.tieBreakers(), d.roundRobin(), d.playoffFormat(), d.registrationFeeInr(),
                d.refundBeforeAuction(), d.refundAfterAuctionStart(), d.refundReleasedUnapproved(),
                d.photoRequired(), d.mvpPointsRun(), d.mvpPointsWicket(), d.mvpPointsDot(),
                d.outlookThresholdPct(), true);
        when(rulesRepo.find(tid)).thenReturn(Optional.of(new Versioned(oneOver, 0)));

        // 1. INNINGS_RESTORED on innings 1 when innings 2 has deliveries -> INNINGS2_SUSPENDED
        // Ball 6 in over 1 was DOT (legal, completes 1-over innings); proposed change -> WIDE (illegal, restores innings 1!)
        List<DeliveryRow> inn1Rows = List.of(
                del(UUID.randomUUID(), tid, mid, "1", 1, 1, 1, bowl, b1, b2, "DOT", 0, 0, true, null, null),
                del(UUID.randomUUID(), tid, mid, "1", 1, 2, 2, bowl, b1, b2, "DOT", 0, 0, true, null, null),
                del(UUID.randomUUID(), tid, mid, "1", 1, 3, 3, bowl, b1, b2, "DOT", 0, 0, true, null, null),
                del(UUID.randomUUID(), tid, mid, "1", 1, 4, 4, bowl, b1, b2, "DOT", 0, 0, true, null, null),
                del(UUID.randomUUID(), tid, mid, "1", 1, 5, 5, bowl, b1, b2, "DOT", 0, 0, true, null, null),
                del(did1, tid, mid, "1", 1, 6, 6, bowl, b1, b2, "DOT", 0, 0, true, null, null));
        ScoringMatchRow mInn2 = new ScoringMatchRow(mid, tid, "LEAGUE", "M1", t1, t2, "LIVE", null, null, t1, "BAT", "2", false, null, null, null, 0, null, null, null, null);
        when(matches.find(tid, mid)).thenReturn(Optional.of(mInn2));
        when(matches.findForUpdate(tid, mid)).thenReturn(Optional.of(mInn2));
        when(deliveries.find(tid, did1)).thenReturn(Optional.of(inn1Rows.get(5)));
        when(deliveries.byMatchAndInnings(tid, mid, "1")).thenReturn(inn1Rows);
        when(deliveries.byMatchAndInnings(tid, mid, "2")).thenReturn(List.of(
                del(did2, tid, mid, "2", 1, 1, 1, b1, bowl, b2, "DOT", 0, 0, true, null, null)));
        when(lineups.byMatchAndTeam(tid, mid, t1)).thenReturn(List.of(
                new LineupRow(UUID.randomUUID(), tid, mid, t1, b1, Instant.now()),
                new LineupRow(UUID.randomUUID(), tid, mid, t1, b2, Instant.now())));

        CorrectionRow cRestore1 = new CorrectionRow(cid, tid, mid, did1, "{}", "{\"control\":\"WIDE\"}", "noball", "SCORER", "PENDING", false, null, null, null, Instant.now());
        when(corrections.findForUpdate(tid, cid)).thenReturn(Optional.of(cRestore1));
        when(corrections.find(tid, cid)).thenReturn(Optional.of(cRestore1));
        svc.decide(tid, cid, true, null, actor, actorId);
        verify(matches).setStatusAndCurrentInnings(tid, mid, "INNINGS2_SUSPENDED", "1", 0);

        // 2. Same on innings 1 when innings 2 is empty -> LIVE / "1"
        when(deliveries.byMatchAndInnings(tid, mid, "2")).thenReturn(List.of());
        svc.decide(tid, cid, true, null, actor, actorId);
        verify(matches).setStatusAndCurrentInnings(tid, mid, "LIVE", "1", 0);

        // 3. VOID_APPROVAL_REQUIRED & approveVoid=false (decline)
        // Ball 1 of innings 1 is DOT; change to WICKET (all out in 2-player lineup? No, solo batter=true so 2 wickets needed; if 2nd wicket at ball 1 -> ball 2..6 invalid!)
        DeliveryRow firstWkt = del(did1, tid, mid, "1", 1, 1, 1, bowl, b1, b2, "WICKET", 0, 0, true, b1, "BOWLED");
        DeliveryRow secondBall = del(did2, tid, mid, "1", 1, 2, 2, bowl, b2, b1, "DOT", 0, 0, true, null, null);
        DeliveryRow thirdBall = del(UUID.randomUUID(), tid, mid, "1", 1, 3, 3, bowl, b2, b1, "DOT", 0, 0, true, null, null);
        when(deliveries.find(tid, did2)).thenReturn(Optional.of(secondBall));
        when(deliveries.byMatchAndInnings(tid, mid, "1")).thenReturn(List.of(firstWkt, secondBall, thirdBall));
        CorrectionRow cVoid = new CorrectionRow(cid, tid, mid, did2, "{}", "{\"control\":\"BOX_OUT\"}", "out", "SCORER", "PENDING", false, null, null, null, Instant.now());
        when(corrections.findForUpdate(tid, cid)).thenReturn(Optional.of(cVoid));
        assertThatThrownBy(() -> svc.decide(tid, cid, true, null, actor, actorId)).isInstanceOf(ApiException.class);
        svc.decide(tid, cid, true, false, actor, actorId);
        verify(corrections).decide(tid, cid, "REJECTED", false, actorId);
    }

    @Test
    void standingsService_coversPlayoffFillingTop4AndIplAndSnapshots() {
        TournamentService tournamentService = mock(TournamentService.class);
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
                mock(com.bolibazz.tournament.TournamentRepository.class), tournamentService, fixtures,
                draws, mock(TournamentEventService.class), audit, json);

        UUID tid = UUID.randomUUID();
        UUID t1 = UUID.randomUUID();
        UUID t2 = UUID.randomUUID();
        UUID t3 = UUID.randomUUID();
        UUID t4 = UUID.randomUUID();
        UUID m1 = UUID.randomUUID();
        UUID m2 = UUID.randomUUID();
        UUID sf1 = UUID.randomUUID();
        UUID sf2 = UUID.randomUUID();

        when(rulesRepo.find(tid)).thenReturn(Optional.of(new Versioned(Rules.defaults(), 0)));
        when(teams.list(tid)).thenReturn(List.of(
                new TeamRow(t1, tid, 1, "T1", "#1", 0, null, null),
                new TeamRow(t2, tid, 2, "T2", "#2", 0, null, null),
                new TeamRow(t3, tid, 3, "T3", "#3", 0, null, null),
                new TeamRow(t4, tid, 4, "T4", "#4", 0, null, null)));

        ScoringMatchRow lm1 = new ScoringMatchRow(m1, tid, "LEAGUE", "M1", t1, t2, "OFFICIAL", t1, null, t1, "BAT", "2", false, null, null, "NORMAL", 0, null, null, null, null);
        ScoringMatchRow lm2 = new ScoringMatchRow(m2, tid, "LEAGUE", "M2", t3, t4, "WALKOVER", t3, null, null, null, null, false, null, null, null, 0, null, null, null, null);
        ScoringMatchRow lm3 = new ScoringMatchRow(UUID.randomUUID(), tid, "LEAGUE", "M3", t1, t4, "WALKOVER", t1, null, null, null, null, false, null, null, null, 0, null, null, null, null);
        ScoringMatchRow lm4 = new ScoringMatchRow(UUID.randomUUID(), tid, "LEAGUE", "M4", t2, t3, "WALKOVER", t2, null, null, null, null, false, null, null, null, 0, null, null, null, null);
        when(matches.listByStage(tid, "LEAGUE")).thenReturn(List.of(lm1, lm2, lm3, lm4));
        when(matches.listOfficialLeague(tid)).thenReturn(List.of(lm1, lm2, lm3, lm4));

        ScoringMatchRow pSf1 = new ScoringMatchRow(sf1, tid, "PLAYOFF", "SF1", null, null, "SCHEDULED", null, null, null, null, null, false, null, null, null, 0, null, null, null, null);
        ScoringMatchRow pSf2 = new ScoringMatchRow(sf2, tid, "PLAYOFF", "SF2", null, null, "SCHEDULED", null, null, null, null, null, false, null, null, null, 0, null, null, null, null);
        when(matches.listByStage(tid, "PLAYOFF")).thenReturn(List.of(pSf1, pSf2));

        svc.onResultOfficial(tid, m2);
        verify(fixtures, org.mockito.Mockito.times(2)).fillPlaceholder(eq(tid), eq(sf1), any());
        verify(fixtures, org.mockito.Mockito.times(2)).fillPlaceholder(eq(tid), eq(sf2), any());

        // snapshot read & under correction
        String snapJson = json.writeValueAsString(new OfficialMatchSnapshot(
                new OfficialMatchResult(m1, t1, t2, t1, "NORMAL", false, 10, 6, false, 5, 5, 6, false, 5), List.of()));
        ScoringMatchRow uc = new ScoringMatchRow(m1, tid, "LEAGUE", "M1", t1, t2, "UNDER_CORRECTION", t1, null, t1, "BAT", "2", false, null, null, "NORMAL", 0, snapJson, null, null, null);
        assertThat(svc.readSnapshot(uc)).isNotNull();
        assertThat(svc.readSnapshot(lm1)).isNull();
        when(matches.listOfficialLeague(tid)).thenReturn(List.of(uc, lm2));
        assertThat(svc.table(tid)).isNotEmpty();
    }
}
