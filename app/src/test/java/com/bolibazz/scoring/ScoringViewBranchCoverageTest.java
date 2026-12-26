package com.bolibazz.scoring;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.bolibazz.auction.SquadMemberRepository;
import com.bolibazz.auction.SquadMemberRepository.MemberRow;
import com.bolibazz.fixtures.MatchLineupRepository;
import com.bolibazz.fixtures.MatchLineupRepository.LineupRow;
import com.bolibazz.registration.ApplicantRepository;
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

class ScoringViewBranchCoverageTest {

    private static DeliveryRow del(UUID tid, UUID mid, String inn, int seq, String outcome,
                                   int rb, int re, boolean legal, UUID bowler, UUID striker, UUID nonStriker,
                                   UUID dismissed, String dismissalType, boolean voided) {
        return new DeliveryRow(UUID.randomUUID(), tid, mid, inn, 1, seq, seq, bowler, striker, nonStriker,
                outcome, rb, re, legal, false, dismissed, dismissalType, false, voided, Instant.now(), "SCORER");
    }

    @Test
    void scoringViewService_coversPublicViewBadgesStatusMessagesAndNextEnds() {
        ScoringMatchRepository matches = mock(ScoringMatchRepository.class);
        DeliveryRepository deliveries = mock(DeliveryRepository.class);
        CorrectionRequestRepository corrections = mock(CorrectionRequestRepository.class);
        RulesRepository rulesRepo = mock(RulesRepository.class);
        TeamRepository teams = mock(TeamRepository.class);
        SquadMemberRepository squadMembers = mock(SquadMemberRepository.class);
        ApplicantRepository applicants = mock(ApplicantRepository.class);
        MatchLineupRepository lineups = mock(MatchLineupRepository.class);
        LeaderboardService leaderboards = mock(LeaderboardService.class);

        ScoringViewService svc = new ScoringViewService(matches, deliveries, corrections, lineups,
                squadMembers, applicants, rulesRepo, teams, leaderboards);

        UUID tid = UUID.randomUUID();
        UUID mid = UUID.randomUUID();
        UUID t1 = UUID.randomUUID();
        UUID t2 = UUID.randomUUID();
        UUID p1 = UUID.randomUUID();
        UUID p2 = UUID.randomUUID();
        UUID b1 = UUID.randomUUID();

        ScoringMatchRow m = new ScoringMatchRow(mid, tid, "LEAGUE", null, t1, t2, "SUSPENDED", null, null, t1, "BAT",
                "1", false, null, null, null, 1, null, null, null, null);
        when(matches.find(tid, mid)).thenReturn(Optional.of(m));
        when(rulesRepo.find(tid)).thenReturn(Optional.of(new Versioned(Rules.defaults(), 0)));
        when(teams.list(tid)).thenReturn(List.of(
                new TeamRow(t1, tid, 1, "Kings", "KNG", 0, null, null),
                new TeamRow(t2, tid, 2, "Titans", "TTN", 0, null, null)));
        when(squadMembers.listByTeam(tid, t1)).thenReturn(List.of(
                new MemberRow(p1, tid, t1, UUID.randomUUID(), "BATSMAN", 500, "BID", 1, null, "ACTIVE", Instant.now(), null, null, null)));
        when(squadMembers.listByTeam(tid, t2)).thenReturn(List.of());
        when(leaderboards.matchCards(tid, m)).thenReturn(new MatchPlayerCards(List.of(), List.of(), null));

        List<DeliveryRow> rows = List.of(
                del(tid, mid, "1", 1, "DOT", 0, 0, true, b1, p1, p2, null, null, false),
                del(tid, mid, "1", 2, "ONE", 1, 0, true, b1, p1, p2, null, null, false),
                del(tid, mid, "1", 3, "TWO", 2, 0, true, b1, p1, p2, null, null, false),
                del(tid, mid, "1", 4, "WIDE", 0, 1, false, b1, p1, p2, null, null, false),
                del(tid, mid, "1", 5, "WIDE", 0, 2, false, b1, p1, p2, null, null, false),
                del(tid, mid, "1", 6, "NO_BALL", 0, 1, false, b1, p1, p2, null, null, false),
                del(tid, mid, "1", 7, "NO_BALL", 2, 1, false, b1, p1, p2, null, null, false),
                del(tid, mid, "1", 8, "RETIRED_HURT", 0, 0, false, b1, p1, p2, p1, null, false),
                del(tid, mid, "1", 9, "BOX_OUT", 0, 0, true, b1, p1, p2, p1, "BOX_OUT", false),
                del(tid, mid, "1", 10, "RUNS", 3, 0, true, b1, p1, p2, null, null, false)
        );
        when(deliveries.byMatchAndInnings(tid, mid, "1")).thenReturn(rows);
        when(corrections.pendingForMatch(tid, mid)).thenReturn(Optional.empty());

        var pub = svc.publicView(tid, mid);
        assertThat(pub.statusMessage()).isEqualTo("Suspended");
        assertThat(pub.lastSixBalls()).hasSize(6);

        // With pending correction on OFFICIAL vs LIVE
        CorrectionRow cr = new CorrectionRow(UUID.randomUUID(), tid, mid, UUID.randomUUID(), "{}", "{}", "r", "SCORER", "PENDING", false, null, null, null, Instant.now());
        when(corrections.pendingForMatch(tid, mid)).thenReturn(Optional.of(cr));
        assertThat(svc.publicView(tid, mid).statusMessage()).isEqualTo("Correction under review");

        ScoringMatchRow official = new ScoringMatchRow(mid, tid, "LEAGUE", null, t1, t2, "OFFICIAL", t1, null, t1, "BAT",
                "2", false, null, null, null, 1, null, null, null, null);
        when(matches.find(tid, mid)).thenReturn(Optional.of(official));
        when(deliveries.byMatchAndInnings(tid, mid, "2")).thenReturn(List.of());
        when(leaderboards.matchCards(tid, official)).thenReturn(new MatchPlayerCards(List.of(), List.of(), null));
        assertThat(svc.publicView(tid, mid).statusMessage()).isEqualTo("Under correction");

        when(corrections.pendingForMatch(tid, mid)).thenReturn(Optional.empty());
        assertThat(svc.publicView(tid, mid).statusMessage()).isNull();

        // nextEnds soloBatter when striker dismissed
        DeliveryRow wicketLast = del(tid, mid, "1", 11, "WICKET", 0, 0, true, b1, p1, p2, p1, "BOWLED", false);
        UUID[] soloEnds = ScoringViewService.nextEnds(wicketLast, true);
        assertThat(soloEnds[0]).isEqualTo(p2);
        assertThat(soloEnds[1]).isNull();
    }
}
