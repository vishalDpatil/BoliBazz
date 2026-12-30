package com.bolibazz.scoring;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.bolibazz.auction.SquadMemberRepository;
import com.bolibazz.auction.SquadMemberRepository.MemberRow;
import com.bolibazz.fixtures.MatchLineupRepository;
import com.bolibazz.fixtures.MatchLineupRepository.LineupRow;
import com.bolibazz.registration.ApplicantRepository;
import com.bolibazz.registration.ApplicantRepository.ApplicantRow;
import com.bolibazz.scoring.CorrectionRequestRepository.CorrectionRow;
import com.bolibazz.scoring.DeliveryRepository.DeliveryRow;
import com.bolibazz.scoring.ScoringMatchRepository.ScoringMatchRow;
import com.bolibazz.standings.LeaderboardService;
import com.bolibazz.standings.rules.LeaderboardCalculator.MatchPlayerCards;
import com.bolibazz.tournament.RulesRepository;
import com.bolibazz.tournament.RulesRepository.Versioned;
import com.bolibazz.tournament.TeamRepository;
import com.bolibazz.tournament.TeamRepository.TeamRow;
import com.bolibazz.tournament.rules.Rules;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class ScoringViewDeepUnitTest {

    private static DeliveryRow del(UUID id, UUID tid, UUID mid, String inn, int over, int ball, int seq,
                                 UUID bowler, UUID striker, UUID nonStriker, String outcome,
                                 int runsBat, int runsExt, boolean legal, UUID dismissed, String dismissal) {
        return new DeliveryRow(id, tid, mid, inn, over, ball, seq, bowler, striker, nonStriker,
                outcome, runsBat, runsExt, legal, false, dismissed, dismissal, false, false,
                Instant.now(), "org");
    }

    @Test
    void scoringViewService_coversNextEndsPublicViewBadgesAndSuperOverTargets() {
        ScoringMatchRepository matches = mock(ScoringMatchRepository.class);
        DeliveryRepository deliveries = mock(DeliveryRepository.class);
        CorrectionRequestRepository corrections = mock(CorrectionRequestRepository.class);
        MatchLineupRepository lineups = mock(MatchLineupRepository.class);
        SquadMemberRepository squadMembers = mock(SquadMemberRepository.class);
        ApplicantRepository applicants = mock(ApplicantRepository.class);
        RulesRepository rulesRepo = mock(RulesRepository.class);
        TeamRepository teams = mock(TeamRepository.class);
        LeaderboardService leaderboards = mock(LeaderboardService.class);

        ScoringViewService svc = new ScoringViewService(matches, deliveries, corrections, lineups,
                squadMembers, applicants, rulesRepo, teams, leaderboards);

        UUID tid = UUID.randomUUID();
        UUID mid = UUID.randomUUID();
        UUID t1 = UUID.randomUUID();
        UUID t2 = UUID.randomUUID();
        UUID b1 = UUID.randomUUID();
        UUID b2 = UUID.randomUUID();
        UUID bowl = UUID.randomUUID();
        UUID app1 = UUID.randomUUID();

        // nextEnds branches
        assertThat(ScoringViewService.nextEnds(null)).containsExactly(null, null);
        DeliveryRow wideRun = del(UUID.randomUUID(), tid, mid, "1", 1, 1, 1, bowl, b1, b2, "WIDE", 0, 2, false, null, null);
        assertThat(ScoringViewService.nextEnds(wideRun)).containsExactly(b2, b1);
        DeliveryRow overEndOdd = del(UUID.randomUUID(), tid, mid, "1", 1, 6, 6, bowl, b1, b2, "RUNS", 1, 0, true, null, null);
        assertThat(ScoringViewService.nextEnds(overEndOdd)).containsExactly(b1, b2);
        DeliveryRow wicketSolo = del(UUID.randomUUID(), tid, mid, "1", 1, 2, 2, bowl, b1, b2, "WICKET", 0, 0, true, b1, "BOWLED");
        assertThat(ScoringViewService.nextEnds(wicketSolo, true)).containsExactly(b2, null);

        // publicView on SO1B with various ball badges & pending correction
        Rules d = Rules.defaults();
        Rules soloRules = new Rules(d.format(), d.teamCount(), d.squadSize(), d.playingSide(),
                d.batMin(), d.batMax(), d.bowlMin(), d.bowlMax(), d.arMin(), d.arMax(),
                d.purse(), d.basePrice(), d.minIncrement(), d.topupFeeInr(), d.topupPoints(), d.topupMax(),
                d.oversPerSide(), d.bowlingPatternType(), d.bowlingPattern(), true, d.soloRunCounting(),
                d.freeHit(), d.tiePolicy(), d.pointsWin(), d.pointsTie(), d.pointsNoResult(), d.pointsLoss(),
                d.tieBreakers(), d.roundRobin(), d.playoffFormat(), d.registrationFeeInr(),
                d.refundBeforeAuction(), d.refundAfterAuctionStart(), d.refundReleasedUnapproved(),
                d.photoRequired(), d.mvpPointsRun(), d.mvpPointsWicket(), d.mvpPointsDot(),
                d.outlookThresholdPct(), true);
        when(rulesRepo.find(tid)).thenReturn(Optional.of(new Versioned(soloRules, 0)));

        ScoringMatchRow so1b = new ScoringMatchRow(mid, tid, "LEAGUE", "M1", t1, t2, "UNDER_CORRECTION", null,
                t2, t1, "BOWL", "SO1B", false, null, null, null, 0, null, null, null, null);
        when(matches.find(tid, mid)).thenReturn(Optional.of(so1b));
        when(deliveries.byMatchAndInnings(tid, mid, "SO1")).thenReturn(List.of(
                del(UUID.randomUUID(), tid, mid, "SO1", 1, 1, 1, bowl, b1, b2, "FOUR", 4, 0, true, null, null)));
        when(deliveries.byMatchAndInnings(tid, mid, "SO1B")).thenReturn(List.of(
                del(UUID.randomUUID(), tid, mid, "SO1B", 1, 1, 1, bowl, b1, b2, "DOT", 0, 0, true, null, null),
                del(UUID.randomUUID(), tid, mid, "SO1B", 1, 2, 2, bowl, b1, b2, "ONE", 1, 0, true, null, null),
                del(UUID.randomUUID(), tid, mid, "SO1B", 1, 3, 3, bowl, b2, b1, "TWO", 2, 0, true, null, null),
                del(UUID.randomUUID(), tid, mid, "SO1B", 1, 3, 4, bowl, b2, b1, "WIDE", 0, 1, false, null, null),
                del(UUID.randomUUID(), tid, mid, "SO1B", 1, 3, 5, bowl, b2, b1, "NO_BALL", 2, 1, false, null, null),
                del(UUID.randomUUID(), tid, mid, "SO1B", 1, 4, 6, bowl, b2, b1, "RETIRED_HURT", 0, 0, false, b2, "RETIRED_HURT"),
                del(UUID.randomUUID(), tid, mid, "SO1B", 1, 5, 7, bowl, b1, b2, "BOX_OUT", 0, 0, true, b1, "BOX_OUT")));
        when(corrections.pendingForMatch(tid, mid)).thenReturn(Optional.of(mock(CorrectionRow.class)));
        when(teams.list(tid)).thenReturn(List.of(
                new TeamRow(t1, tid, 1, "T1", "#111", 0, null, null),
                new TeamRow(t2, tid, 2, "T2", "#222", 0, null, null)));
        when(squadMembers.listByTeam(tid, t1)).thenReturn(List.of(
                new MemberRow(b1, tid, t1, app1, "BATSMAN", 100, "AUCTION", 1, null, "ACTIVE", Instant.now(), null, null, null)));
        when(squadMembers.listByTeam(tid, t2)).thenReturn(List.of());
        when(applicants.find(tid, app1)).thenReturn(Optional.of(
                new ApplicantRow(app1, tid, "B1", "999", true, false, "SELF", null, "APPROVED", null, null, "BATSMAN", null, null, null, null, null, null, Instant.now(), 0, null)));
        when(leaderboards.matchCards(tid, so1b)).thenReturn(new MatchPlayerCards(List.of(), List.of(), null));

        var pub = svc.publicView(tid, mid);
        assertThat(pub.statusMessage()).isEqualTo("Under correction");
        assertThat(pub.target()).isEqualTo(5);
        assertThat(pub.lastSixBalls()).hasSize(6);

        // view() on innings 2 with repeatBowlerConfirmationNeeded (t1 bowls in innings 2; oversPerSide=1 -> nextOver 1)
        Rules oneOverRules = new Rules(d.format(), d.teamCount(), d.squadSize(), d.playingSide(),
                d.batMin(), d.batMax(), d.bowlMin(), d.bowlMax(), d.arMin(), d.arMax(),
                d.purse(), d.basePrice(), d.minIncrement(), d.topupFeeInr(), d.topupPoints(), d.topupMax(),
                1, d.bowlingPatternType(), d.bowlingPattern(), true, d.soloRunCounting(),
                d.freeHit(), d.tiePolicy(), d.pointsWin(), d.pointsTie(), d.pointsNoResult(), d.pointsLoss(),
                d.tieBreakers(), d.roundRobin(), d.playoffFormat(), d.registrationFeeInr(),
                d.refundBeforeAuction(), d.refundAfterAuctionStart(), d.refundReleasedUnapproved(),
                d.photoRequired(), d.mvpPointsRun(), d.mvpPointsWicket(), d.mvpPointsDot(),
                d.outlookThresholdPct(), true);
        when(rulesRepo.find(tid)).thenReturn(Optional.of(new Versioned(oneOverRules, 0)));
        ScoringMatchRow inn2 = new ScoringMatchRow(mid, tid, "LEAGUE", "M1", t1, t2, "LIVE", null,
                t1, t1, "BAT", "2", false, null, null, null, 0, null, 1, null, null);
        when(matches.find(tid, mid)).thenReturn(Optional.of(inn2));
        when(deliveries.byMatchAndInnings(tid, mid, "2")).thenReturn(List.of());
        when(deliveries.byMatchAndInnings(tid, mid, "1")).thenReturn(List.of());
        when(lineups.byMatchAndTeam(tid, mid, t2)).thenReturn(List.of(
                new LineupRow(UUID.randomUUID(), tid, mid, t2, b1, Instant.now()),
                new LineupRow(UUID.randomUUID(), tid, mid, t2, b2, Instant.now())));
        assertThat(svc.view(tid, mid).repeatBowlerConfirmationNeeded()).isTrue();
    }
}
