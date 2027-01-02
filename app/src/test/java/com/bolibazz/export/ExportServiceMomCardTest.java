package com.bolibazz.export;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.bolibazz.auction.AuctionLotRepository;
import com.bolibazz.auction.AuctionRepository;
import com.bolibazz.auction.PurseEntryRepository;
import com.bolibazz.auction.SquadMemberRepository;
import com.bolibazz.auction.SquadMemberRepository.MemberRow;
import com.bolibazz.fixtures.MatchRepository;
import com.bolibazz.fixtures.MatchRepository.MatchRow;
import com.bolibazz.registration.ApplicantRepository;
import com.bolibazz.registration.ApplicantRepository.ApplicantRow;
import com.bolibazz.scoring.ScoringMatchRepository;
import com.bolibazz.scoring.ScoringMatchRepository.ScoringMatchRow;
import com.bolibazz.shared.ApiException;
import com.bolibazz.standings.LeaderboardService;
import com.bolibazz.standings.rules.LeaderboardCalculator.MatchBatterLine;
import com.bolibazz.standings.rules.LeaderboardCalculator.MatchBowlerLine;
import com.bolibazz.standings.rules.LeaderboardCalculator.MatchPlayerCards;
import com.bolibazz.standings.rules.LeaderboardCalculator.TopPerformer;
import com.bolibazz.tournament.RulesRepository;
import com.bolibazz.tournament.TeamRepository;
import com.bolibazz.tournament.TeamRepository.TeamRow;
import com.bolibazz.tournament.TournamentRepository;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class ExportServiceMomCardTest {

    @Test
    void manOfTheMatchCard_coversAllBranches() {
        UUID tid = UUID.randomUUID();
        UUID matchId = UUID.randomUUID();
        UUID t1 = UUID.randomUUID();
        UUID t2 = UUID.randomUUID();
        UUID p1 = UUID.randomUUID();
        UUID appId = UUID.randomUUID();

        TournamentRepository tournaments = mock(TournamentRepository.class);
        RulesRepository rulesRepo = mock(RulesRepository.class);
        TeamRepository teams = mock(TeamRepository.class);
        ApplicantRepository applicants = mock(ApplicantRepository.class);
        AuctionRepository auctions = mock(AuctionRepository.class);
        AuctionLotRepository lots = mock(AuctionLotRepository.class);
        SquadMemberRepository squadMembers = mock(SquadMemberRepository.class);
        PurseEntryRepository purseEntries = mock(PurseEntryRepository.class);
        SquadPdfExporter pdfExporter = mock(SquadPdfExporter.class);
        AuctionWorkbookExporter workbookExporter = mock(AuctionWorkbookExporter.class);
        MatchStatsWorkbookExporter matchStatsExporter = mock(MatchStatsWorkbookExporter.class);
        ShareCardRenderer cardRenderer = mock(ShareCardRenderer.class);
        MatchRepository matches = mock(MatchRepository.class);
        LeaderboardService leaderboards = mock(LeaderboardService.class);
        ScoringMatchRepository scoringMatches = mock(ScoringMatchRepository.class);

        ExportService svc = new ExportService(tournaments, rulesRepo, teams, applicants, auctions, lots,
                squadMembers, purseEntries, pdfExporter, workbookExporter, matchStatsExporter, cardRenderer,
                matches, leaderboards, scoringMatches);

        // match missing
        when(matches.find(tid, matchId)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> svc.manOfTheMatchCard(tid, matchId)).isInstanceOf(ApiException.class);

        // match not official
        MatchRow live = new MatchRow(matchId, UUID.randomUUID(), "LEAGUE", 1, null, "M1", t1, t2,
                null, null, false, null, null, null, "LIVE", null, null, null, null, 1, 1, false, null);
        when(matches.find(tid, matchId)).thenReturn(Optional.of(live));
        assertThatThrownBy(() -> svc.manOfTheMatchCard(tid, matchId))
                .isInstanceOf(ApiException.class).hasMessageContaining("Official");

        // scoring match missing
        MatchRow official = new MatchRow(matchId, UUID.randomUUID(), "LEAGUE", 1, null, "M1", t1, t2,
                null, null, false, null, null, null, "OFFICIAL", t1, null, null, null, 1, 1, false, null);
        when(matches.find(tid, matchId)).thenReturn(Optional.of(official));
        when(scoringMatches.find(tid, matchId)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> svc.manOfTheMatchCard(tid, matchId)).isInstanceOf(ApiException.class);

        // no MoM recorded
        ScoringMatchRow ctx = mock(ScoringMatchRow.class);
        when(scoringMatches.find(tid, matchId)).thenReturn(Optional.of(ctx));
        when(leaderboards.matchCards(tid, ctx)).thenReturn(new MatchPlayerCards(List.of(), List.of(), null));
        assertThatThrownBy(() -> svc.manOfTheMatchCard(tid, matchId))
                .isInstanceOf(ApiException.class).hasMessageContaining("No Man of the Match");

        // happy path with all batting, bowling, team, member, applicant present
        TeamRow team1 = new TeamRow(t1, tid, 1, "Kings", "KNG", 0, null, null);
        TeamRow team2 = new TeamRow(t2, tid, 2, "Titans", "TTN", 0, null, null);
        TopPerformer mom = new TopPerformer(p1, "Virat", t1, "Kings", 30, 15, 1, 3, true);
        MatchBatterLine bat = new MatchBatterLine(p1, "Virat", t1, 15, 8, 1, 1, 2, 1, false, null);
        MatchBowlerLine bowl = new MatchBowlerLine(p1, "Virat", t1, 6, 4, 1, 0, 0, 3);
        MemberRow member = new MemberRow(p1, tid, t1, appId, "BATSMAN", 500, "BID", 1, null, "ACTIVE", Instant.now(), null, null, null);
        ApplicantRow app = new ApplicantRow(appId, tid, "Virat", "9999999999", true, false, "SELF", null,
                "APPROVED", Instant.now(), null, "BATSMAN", Instant.now(), null, null, null, null, null, Instant.now(), 0, null);

        when(tournaments.findName(tid)).thenReturn(Optional.of("Cup"));
        when(teams.list(tid)).thenReturn(List.of(team1, team2));
        when(leaderboards.matchCards(tid, ctx)).thenReturn(new MatchPlayerCards(List.of(bat), List.of(bowl), mom));
        when(squadMembers.find(tid, p1)).thenReturn(Optional.of(member));
        when(applicants.find(tid, appId)).thenReturn(Optional.of(app));
        when(cardRenderer.manOfTheMatchCard(eq(tid), eq("Cup"), eq("Kings v Titans"), eq("Kings won"),
                eq(mom), eq(app), eq(team1), anyInt(), anyInt(), anyInt(), anyInt(), anyInt(), anyInt(), anyInt()))
                .thenReturn(new byte[]{1, 2, 3});
        assertThat(svc.manOfTheMatchCard(tid, matchId)).containsExactly(1, 2, 3);

        // null team IDs, null winner, null member, null bat/bowl, null mom.teamId
        MatchRow officialEmpty = new MatchRow(matchId, UUID.randomUUID(), "LEAGUE", 1, null, "M1", null, null,
                null, null, false, null, null, null, "OFFICIAL", null, null, null, null, 1, 1, false, null);
        TopPerformer momNoTeam = new TopPerformer(p1, "Virat", null, "", 10, 0, 0, 0, false);
        when(matches.find(tid, matchId)).thenReturn(Optional.of(officialEmpty));
        when(leaderboards.matchCards(tid, ctx)).thenReturn(new MatchPlayerCards(List.of(), List.of(), momNoTeam));
        when(squadMembers.find(tid, p1)).thenReturn(Optional.empty());
        when(cardRenderer.manOfTheMatchCard(eq(tid), eq("Cup"), eq("TBD v TBD"), eq(""),
                eq(momNoTeam), eq(null), eq(null), eq(0), eq(0), eq(0), eq(0), eq(0), eq(0), eq(0)))
                .thenReturn(new byte[]{4, 5});
        assertThat(svc.manOfTheMatchCard(tid, matchId)).containsExactly(4, 5);
    }
}
