package com.bolibazz.standings;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bolibazz.auction.SquadMemberRepository;
import com.bolibazz.auction.SquadMemberRepository.MemberRow;
import com.bolibazz.fixtures.FixtureService;
import com.bolibazz.fixtures.LineupService;
import com.bolibazz.fixtures.MatchLineupRepository;
import com.bolibazz.fixtures.MatchLineupRepository.LineupRow;
import com.bolibazz.fixtures.MatchRepository;
import com.bolibazz.fixtures.MatchRepository.MatchRow;
import com.bolibazz.identity.PasswordCheck;
import com.bolibazz.identity.SessionUser;
import com.bolibazz.registration.ApplicantRepository;
import com.bolibazz.registration.ApplicantRepository.ApplicantRow;
import com.bolibazz.scoring.DeliveryRepository;
import com.bolibazz.scoring.DeliveryRepository.DeliveryRow;
import com.bolibazz.scoring.ScoringMatchRepository;
import com.bolibazz.scoring.ScoringMatchRepository.ScoringMatchRow;
import com.bolibazz.shared.ApiException;
import com.bolibazz.shared.Audit;
import com.bolibazz.scoring.rules.OfficialMatchResult;
import com.bolibazz.tournament.RulesRepository;
import com.bolibazz.tournament.RulesRepository.Versioned;
import com.bolibazz.tournament.TeamRepository;
import com.bolibazz.tournament.TeamRepository.TeamRow;
import com.bolibazz.tournament.TournamentRow;
import com.bolibazz.tournament.TournamentService;
import com.bolibazz.tournament.rules.ImpactCalculator;
import com.bolibazz.tournament.rules.Rules;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

class SquadLeaderboardLineupPasswordImpactTest {

    @Test
    void leaderboardService_coversUnderCorrectionSnapshotWalkoverAndNullMvpDefaults() {
        ScoringMatchRepository matches = mock(ScoringMatchRepository.class);
        DeliveryRepository deliveries = mock(DeliveryRepository.class);
        SquadMemberRepository squadMembers = mock(SquadMemberRepository.class);
        ApplicantRepository applicants = mock(ApplicantRepository.class);
        TeamRepository teams = mock(TeamRepository.class);
        RulesRepository rulesRepo = mock(RulesRepository.class);
        StandingsService standings = mock(StandingsService.class);
        com.bolibazz.tournament.TournamentRepository tournaments = mock(com.bolibazz.tournament.TournamentRepository.class);

        LeaderboardService svc = new LeaderboardService(matches, deliveries, squadMembers, applicants, teams, rulesRepo, standings, tournaments);

        UUID tid = UUID.randomUUID();
        UUID t1 = UUID.randomUUID();
        UUID t2 = UUID.randomUUID();
        UUID m1 = UUID.randomUUID();
        UUID m2 = UUID.randomUUID();
        UUID m3 = UUID.randomUUID();
        UUID p1 = UUID.randomUUID();
        UUID app1 = UUID.randomUUID();

        Rules d = Rules.defaults();
        Rules nullMvp = new Rules(d.format(), d.teamCount(), d.squadSize(), d.playingSide(),
                d.batMin(), d.batMax(), d.bowlMin(), d.bowlMax(), d.arMin(), d.arMax(),
                d.purse(), d.basePrice(), d.minIncrement(), d.topupFeeInr(), d.topupPoints(), d.topupMax(),
                d.oversPerSide(), d.bowlingPatternType(), d.bowlingPattern(), d.lastBatterPlaysAlone(),
                d.soloRunCounting(), d.freeHit(), d.tiePolicy(), d.pointsWin(), d.pointsTie(), d.pointsNoResult(),
                d.pointsLoss(), d.tieBreakers(), d.roundRobin(), d.playoffFormat(), d.registrationFeeInr(),
                d.refundBeforeAuction(), d.refundAfterAuctionStart(), d.refundReleasedUnapproved(),
                d.photoRequired(), null, null, null, d.outlookThresholdPct(), true);
        when(rulesRepo.find(tid)).thenReturn(Optional.of(new Versioned(nullMvp, 0)));
        when(teams.list(tid)).thenReturn(List.of(
                new TeamRow(t1, tid, 1, "Kings", "#111", 0, null, null),
                new TeamRow(t2, tid, 2, "Titans", "#222", 0, null, null)));
        when(applicants.list(tid, null)).thenReturn(List.of(
                new ApplicantRow(app1, tid, "Aman", "999", true, false, "SELF", null, "APPROVED", null, null, "BATSMAN", null, null, null, null, null, null, Instant.now(), 0, null)));
        when(squadMembers.listByTournament(tid)).thenReturn(List.of(
                new MemberRow(p1, tid, t1, app1, "BATSMAN", 100, "AUCTION", 1, null, "ACTIVE", Instant.now(), null, null, null)));

        ScoringMatchRow underCorr = new ScoringMatchRow(m1, tid, "LEAGUE", "M1", t1, t2, "UNDER_CORRECTION", null, null, t1, "BAT", "2", false, null, null, null, 0, "{}", null, null, null);
        ScoringMatchRow wo = new ScoringMatchRow(m2, tid, "LEAGUE", "M2", t1, null, "WALKOVER", t1, null, null, null, null, false, null, null, null, 0, null, null, null, null);
        ScoringMatchRow ab = new ScoringMatchRow(m3, tid, "LEAGUE", "M3", null, t2, "ABANDONED_BOTH_ABSENT", null, null, null, null, null, false, null, null, null, 0, null, null, null, null);
        when(matches.listOfficial(tid)).thenReturn(List.of(underCorr, wo, ab));
        when(standings.readSnapshot(underCorr)).thenReturn(new OfficialMatchSnapshot(mock(OfficialMatchResult.class), List.of()));
        when(deliveries.byMatch(tid, m2)).thenReturn(List.of());
        when(deliveries.byMatch(tid, m3)).thenReturn(List.of());

        var view = svc.leaderboards(tid);
        assertThat(view.mostRuns()).isEmpty();
        when(deliveries.byMatch(tid, m1)).thenReturn(List.of(
                new DeliveryRow(UUID.randomUUID(), tid, m1, "1", 1, 1, 1, p1, p1, p1, "FOUR", 4, 0, true, false, null, null, false, false, Instant.now(), "org")));
        assertThat(svc.matchCards(tid, underCorr).topPerformer()).isNull();
    }

    @Test
    void lineupService_coversGuardsAndSubmitFlow() {
        TournamentService tournamentService = mock(TournamentService.class);
        RulesRepository rulesRepo = mock(RulesRepository.class);
        TeamRepository teams = mock(TeamRepository.class);
        MatchRepository matches = mock(MatchRepository.class);
        MatchLineupRepository lineups = mock(MatchLineupRepository.class);
        SquadMemberRepository squadMembers = mock(SquadMemberRepository.class);
        ApplicantRepository applicants = mock(ApplicantRepository.class);
        FixtureService fixtureService = mock(FixtureService.class);
        Audit audit = mock(Audit.class);

        LineupService svc = new LineupService(tournamentService, rulesRepo, teams, matches, lineups, squadMembers, applicants, fixtureService, audit);

        UUID tid = UUID.randomUUID();
        UUID mid = UUID.randomUUID();
        UUID t1 = UUID.randomUUID();
        UUID t2 = UUID.randomUUID();
        UUID p1 = UUID.randomUUID();
        UUID p2 = UUID.randomUUID();
        UUID app1 = UUID.randomUUID();
        SessionUser user = new SessionUser(UUID.randomUUID(), "org", false, 0);
        TournamentRow active = new TournamentRow(tid, user.id(), "Cup", "V1", "R1", 0, "ACTIVE", Instant.now(), null, null, null, null, null, 0);
        when(tournamentService.owned(user, tid)).thenReturn(active);
        when(tournamentService.ownedForUpdate(user, tid)).thenReturn(active);

        MatchRow live = new MatchRow(mid, tid, "LEAGUE", 1, null, null, t1, t2, null, null, false, null, null, null, "LIVE", null, null, null, null, 0, 1, false, null);
        when(matches.findForUpdate(tid, mid)).thenReturn(Optional.of(live));
        assertThatThrownBy(() -> svc.submit(user, tid, mid, t1, List.of(p1), 0)).isInstanceOf(ApiException.class);

        MatchRow sched = new MatchRow(mid, tid, "LEAGUE", 1, null, null, t1, t2, null, null, false, null, null, null, "SCHEDULED", null, null, null, null, 0, 1, false, null);
        when(matches.findForUpdate(tid, mid)).thenReturn(Optional.of(sched));
        when(matches.find(tid, mid)).thenReturn(Optional.of(sched));
        assertThatThrownBy(() -> svc.submit(user, tid, mid, t1, List.of(p1), 1)).isInstanceOf(ApiException.class);

        when(teams.find(tid, t1)).thenReturn(Optional.of(new TeamRow(t1, tid, 1, "Kings", "#111", 0, null, null)));
        assertThatThrownBy(() -> svc.submit(user, tid, mid, t1, List.of(p1, p1), 0)).isInstanceOf(ApiException.class);

        when(squadMembers.listByTeam(tid, t1)).thenReturn(List.of(
                new MemberRow(p1, tid, t1, app1, "BATSMAN", 100, "AUCTION", 1, null, "ACTIVE", Instant.now(), null, null, null),
                new MemberRow(p2, tid, t1, UUID.randomUUID(), "BOWLER", 100, "AUCTION", 1, null, "ACTIVE", Instant.now(), null, null, null)));
        assertThatThrownBy(() -> svc.submit(user, tid, mid, t1, List.of(UUID.randomUUID()), 0)).isInstanceOf(ApiException.class);

        Rules d = Rules.defaults();
        Rules twoSide = new Rules(d.format(), d.teamCount(), 2, 2, 0, 2, 0, 2, 0, 2,
                d.purse(), d.basePrice(), d.minIncrement(), d.topupFeeInr(), d.topupPoints(), d.topupMax(),
                2, d.bowlingPatternType(), d.bowlingPattern(), d.lastBatterPlaysAlone(),
                d.soloRunCounting(), d.freeHit(), d.tiePolicy(), d.pointsWin(), d.pointsTie(), d.pointsNoResult(),
                d.pointsLoss(), d.tieBreakers(), d.roundRobin(), d.playoffFormat(), d.registrationFeeInr(),
                d.refundBeforeAuction(), d.refundAfterAuctionStart(), d.refundReleasedUnapproved(),
                d.photoRequired(), d.mvpPointsRun(), d.mvpPointsWicket(), d.mvpPointsDot(),
                d.outlookThresholdPct(), true);
        when(rulesRepo.find(tid)).thenReturn(Optional.of(new Versioned(twoSide, 0)));
        assertThatThrownBy(() -> svc.submit(user, tid, mid, t1, List.of(p1), 0)).isInstanceOf(ApiException.class);

        when(lineups.byMatchAndTeam(tid, mid, t1)).thenReturn(List.of(new LineupRow(UUID.randomUUID(), tid, mid, t1, p1, Instant.now())));
        when(lineups.byMatchAndTeam(tid, mid, t2)).thenReturn(List.of(new LineupRow(UUID.randomUUID(), tid, mid, t2, p2, Instant.now())));
        svc.submit(user, tid, mid, t1, List.of(p1, p2), 0);
        verify(matches).setLineupLocked(tid, mid);

        when(applicants.find(tid, app1)).thenReturn(Optional.of(
                new ApplicantRow(app1, tid, "Aman", "999", true, false, "SELF", UUID.randomUUID(), "APPROVED", null, null, "BATSMAN", null, null, null, null, null, null, Instant.now(), 0, null)));
        assertThat(svc.eligiblePlayers(user, tid, mid, t1)).hasSize(2);
    }

    @Test
    void passwordCheckAndImpactCalculator_coverLockoutAndNullVariants() {
        BCryptPasswordEncoder enc = new BCryptPasswordEncoder(4);
        Instant now = Instant.parse("2026-01-01T10:00:00Z");
        PasswordCheck check = new PasswordCheck(enc, Clock.fixed(now, ZoneOffset.UTC));
        String hash = enc.encode("secret");
        check.verify("dev1", "secret", hash);
        for (int i = 0; i < 5; i++) {
            assertThatThrownBy(() -> check.verify("dev1", "wrong", hash)).isInstanceOf(ApiException.class);
        }
        assertThatThrownBy(() -> check.verify("dev1", "secret", hash)).isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> check.verify("dev2", null, null)).isInstanceOf(ApiException.class);

        Rules partial = new Rules(null, null, null, null, null, null, null, null, null, null,
                null, null, null, null, null, null, null, null, null, null,
                null, null, null, null, null, null, null, null, null, null,
                null, null, null, null, null, null, null, null, null, true);
        assertThat(ImpactCalculator.calculate(partial, null).totalMatches()).isNull();
        Rules oddLeague = Rules.defaults().withTeamCount(5);
        assertThat(ImpactCalculator.calculate(oddLeague, List.of(300, 600)).minimumSpend()).isGreaterThan(0);
    }
}
