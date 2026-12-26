package com.bolibazz.scoring;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bolibazz.auction.SquadMemberRepository;
import com.bolibazz.scoring.ScoringDtos.SuperOverStartRequest;
import com.bolibazz.scoring.ScoringMatchRepository.ScoringMatchRow;
import com.bolibazz.scoring.SuperOverRepository.SuperOverRow;
import com.bolibazz.shared.ApiException;
import com.bolibazz.shared.Audit;
import com.bolibazz.standings.QualificationOutlookService;
import com.bolibazz.standings.StandingsService;
import com.bolibazz.standings.rules.StandingsEngine.DetailedStandings;
import com.bolibazz.tournament.RulesRepository;
import com.bolibazz.tournament.RulesRepository.Versioned;
import com.bolibazz.tournament.TeamRepository;
import com.bolibazz.tournament.TeamRepository.TeamRow;
import com.bolibazz.tournament.rules.Rules;
import com.bolibazz.viewer.TournamentEventService;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class SuperOverAndOutlookServiceTest {

    @Test
    void superOverService_coversStartValidationAndPriorRoundIneligibility() {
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
        Audit.Actor actor = Audit.Actor.ORGANIZER;

        ScoringMatchRow live = new ScoringMatchRow(mid, tid, "LEAGUE", "M1", t1, t2, "LIVE", null, null, t1, "BAT", "2", false, null, null, null, 0, null, null, null, null);
        when(matches.findForUpdate(tid, mid)).thenReturn(Optional.of(live));
        assertThatThrownBy(() -> svc.start(tid, mid, 0, null, actor, actorId)).isInstanceOf(ApiException.class);

        ScoringMatchRow soWait = new ScoringMatchRow(mid, tid, "LEAGUE", "M1", t1, t2, "SUPER_OVER", null, null, t1, "BAT", null, false, null, null, null, 0, null, null, null, null);
        when(matches.findForUpdate(tid, mid)).thenReturn(Optional.of(soWait));
        when(matches.find(tid, mid)).thenReturn(Optional.of(soWait));
        assertThatThrownBy(() -> svc.start(tid, mid, 0, new SuperOverStartRequest(List.of(), null, List.of(), null), actor, actorId))
                .isInstanceOf(ApiException.class);

        UUID a1 = UUID.randomUUID(), a2 = UUID.randomUUID(), a3 = UUID.randomUUID();
        UUID b1 = UUID.randomUUID(), b2 = UUID.randomUUID(), b3 = UUID.randomUUID();
        UUID bowlA = UUID.randomUUID(), bowlB = UUID.randomUUID();
        when(superOvers.byMatch(tid, mid)).thenReturn(List.of(
                new SuperOverRow(UUID.randomUUID(), tid, mid, 1, List.of(a1, a2, a3), List.of(b1, b2, b3), bowlA, bowlB, null)));
        when(deliveries.byMatchAndInnings(tid, mid, "SO1")).thenReturn(List.of());
        when(deliveries.byMatchAndInnings(tid, mid, "SO1B")).thenReturn(List.of());

        // bowlA already bowled in round 1 -> ineligible in round 2
        assertThatThrownBy(() -> svc.start(tid, mid, 0,
                new SuperOverStartRequest(List.of(a1, a2, a3), bowlA, List.of(b1, b2, b3), UUID.randomUUID()),
                actor, actorId)).isInstanceOf(ApiException.class);

        // fresh bowlers succeed
        svc.start(tid, mid, 0,
                new SuperOverStartRequest(List.of(a1, a2, a3), UUID.randomUUID(), List.of(b1, b2, b3), UUID.randomUUID()),
                actor, actorId);
        verify(matches).setCurrentInnings(tid, mid, "SO2");
    }

    @Test
    void qualificationOutlookService_coversFrozenUnderCorrectionAndRemainingMatches() {
        RulesRepository rulesRepo = mock(RulesRepository.class);
        TeamRepository teams = mock(TeamRepository.class);
        ScoringMatchRepository matches = mock(ScoringMatchRepository.class);
        StandingsService standings = mock(StandingsService.class);

        QualificationOutlookService svc = new QualificationOutlookService(rulesRepo, teams, matches, standings);

        UUID tid = UUID.randomUUID();
        UUID t1 = UUID.randomUUID();
        UUID t2 = UUID.randomUUID();
        Rules d = Rules.defaults();
        Rules nullThresholds = new Rules(d.format(), d.teamCount(), d.squadSize(), d.playingSide(),
                d.batMin(), d.batMax(), d.bowlMin(), d.bowlMax(), d.arMin(), d.arMax(),
                d.purse(), d.basePrice(), d.minIncrement(), d.topupFeeInr(), d.topupPoints(), d.topupMax(),
                null, d.bowlingPatternType(), d.bowlingPattern(), d.lastBatterPlaysAlone(),
                d.soloRunCounting(), d.freeHit(), d.tiePolicy(), d.pointsWin(), d.pointsTie(), d.pointsNoResult(),
                d.pointsLoss(), d.tieBreakers(), d.roundRobin(), d.playoffFormat(), d.registrationFeeInr(),
                d.refundBeforeAuction(), d.refundAfterAuctionStart(), d.refundReleasedUnapproved(),
                d.photoRequired(), d.mvpPointsRun(), d.mvpPointsWicket(), d.mvpPointsDot(),
                null, true);
        when(rulesRepo.find(tid)).thenReturn(Optional.of(new Versioned(nullThresholds, 0)));
        when(teams.list(tid)).thenReturn(List.of(new TeamRow(t1, tid, 1, "T1", "#1", 0, null, null)));
        when(matches.listByStage(tid, "LEAGUE")).thenReturn(List.of(
                new ScoringMatchRow(UUID.randomUUID(), tid, "LEAGUE", "M1", t1, t2, "UNDER_CORRECTION", t1, null, t1, "BAT", "2", false, null, null, "NORMAL", 0, "{}", null, null, null),
                new ScoringMatchRow(UUID.randomUUID(), tid, "LEAGUE", "M2", t1, t2, "SCHEDULED", null, null, null, null, null, false, null, null, null, 0, null, null, null, null),
                new ScoringMatchRow(UUID.randomUUID(), tid, "LEAGUE", "M3", null, t2, "SCHEDULED", null, null, null, null, null, false, null, null, null, 0, null, null, null, null)));
        when(standings.computeDetailed(tid, nullThresholds)).thenReturn(new DetailedStandings(List.of(), false, Map.of()));

        var view = svc.outlook(tid);
        assertThat(view.officialMatches()).isEqualTo(1);
    }
}
