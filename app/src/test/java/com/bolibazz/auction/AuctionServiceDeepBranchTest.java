package com.bolibazz.auction;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bolibazz.auction.AuctionBidRepository.BidRow;
import com.bolibazz.auction.AuctionLotRepository.LotRow;
import com.bolibazz.auction.AuctionRepository.AuctionRow;
import com.bolibazz.auction.rules.AuctionState;
import com.bolibazz.auction.rules.AuctionState.Remaining;
import com.bolibazz.auction.rules.AuctionState.TeamState;
import com.bolibazz.fixtures.MatchLineupRepository;
import com.bolibazz.fixtures.MatchRepository;
import com.bolibazz.identity.SessionUser;
import com.bolibazz.registration.ApplicantRepository;
import com.bolibazz.registration.rules.PoolFeasibilityChecker.Limits;
import com.bolibazz.registration.rules.PoolFeasibilityChecker.Role;
import com.bolibazz.registration.rules.PoolFeasibilityChecker.RoleCounts;
import com.bolibazz.registration.rules.PoolFeasibilityChecker.RoleLimit;
import com.bolibazz.shared.Audit;
import com.bolibazz.tournament.RulesRepository;
import com.bolibazz.tournament.RulesRepository.Versioned;
import com.bolibazz.tournament.TeamRepository;
import com.bolibazz.tournament.TournamentRepository;
import com.bolibazz.tournament.TournamentRow;
import com.bolibazz.tournament.TournamentService;
import com.bolibazz.tournament.rules.Rules;
import com.bolibazz.viewer.TournamentEventService;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class AuctionServiceDeepBranchTest {

    @Test
    void auctionService_coversNextDrawBidUndoCloseAndRound2Completion() {
        TournamentService tournamentService = mock(TournamentService.class);
        TournamentRepository tournaments = mock(TournamentRepository.class);
        RulesRepository rulesRepo = mock(RulesRepository.class);
        TeamRepository teams = mock(TeamRepository.class);
        ApplicantRepository applicants = mock(ApplicantRepository.class);
        AuctionRepository auctions = mock(AuctionRepository.class);
        AuctionLotRepository lots = mock(AuctionLotRepository.class);
        AuctionBidRepository bids = mock(AuctionBidRepository.class);
        SquadMemberRepository squadMembers = mock(SquadMemberRepository.class);
        PurseEntryRepository purseEntries = mock(PurseEntryRepository.class);
        AuctionEventRepository events = mock(AuctionEventRepository.class);
        TopupActivationRepository topups = mock(TopupActivationRepository.class);
        AuctionStateBuilder stateBuilder = mock(AuctionStateBuilder.class);
        MatchRepository matches = mock(MatchRepository.class);
        MatchLineupRepository lineups = mock(MatchLineupRepository.class);
        Audit audit = mock(Audit.class);
        TournamentEventService streamEvents = mock(TournamentEventService.class);

        AuctionService svc = new AuctionService(tournamentService, tournaments, rulesRepo, teams, applicants,
                auctions, lots, bids, squadMembers, purseEntries, events, topups, stateBuilder, matches, lineups,
                audit, streamEvents);

        SessionUser user = new SessionUser(UUID.randomUUID(), "org", false, 0);
        UUID tid = UUID.randomUUID();
        UUID lotId = UUID.randomUUID();
        UUID team1 = UUID.randomUUID();
        UUID team2 = UUID.randomUUID();
        UUID app1 = UUID.randomUUID();
        UUID app2 = UUID.randomUUID();

        TournamentRow started = new TournamentRow(tid, user.id(), "Cup", "V1", "R1", 0, "ACTIVE", Instant.now(), null, null, null, null, null, 0);
        when(tournamentService.ownedForUpdate(user, tid)).thenReturn(started);
        when(rulesRepo.find(tid)).thenReturn(Optional.of(new Versioned(Rules.defaults(), 0)));

        Limits lim = new Limits(2, 1, new RoleLimit(0, 1), new RoleLimit(0, 1), new RoleLimit(0, 1));
        AuctionState r2State = new AuctionState(lim,
                List.of(new TeamState(team1, "Kings", 1000, new RoleCounts(0, 0, 0))),
                List.of(new Remaining(app1, "Aman", Role.BATSMAN, 500, null)));
        when(stateBuilder.build(tid, Rules.defaults())).thenReturn(r2State);

        // next: currentRole != null & pool has player -> drawPlayer
        AuctionRow r1NoLot = new AuctionRow(tid, "LIVE", 1, List.of("BATSMAN"), "BATSMAN", null, 0, Instant.now(), null, 0);
        when(auctions.findForUpdate(tid)).thenReturn(Optional.of(r1NoLot));
        when(auctions.find(tid)).thenReturn(Optional.of(r1NoLot));
        when(stateBuilder.poolForRound(tid, 1, Rules.defaults()))
                .thenReturn(List.of(new Remaining(app1, "Aman", Role.BATSMAN, 500, null)));
        svc.next(user, tid, 0, UUID.randomUUID());
        verify(lots).insert(any(), any(), any(), anyInt(), any(), anyInt(), any(), anyInt());

        // next: round 1 empty, unsold exists -> startRound2
        when(stateBuilder.poolForRound(tid, 1, Rules.defaults())).thenReturn(List.of());
        when(lots.listByStatus(tid, "UNSOLD")).thenReturn(List.of(
                new LotRow(lotId, tid, app1, 1, "BATSMAN", 500, null, 1, "UNSOLD", Instant.now())));
        svc.next(user, tid, 0, UUID.randomUUID());
        verify(auctions).startRound2(tid);

        // next: round 2 exhausted with pending -> randomAllocation -> finishIfComplete
        AuctionRow r2NoLot = new AuctionRow(tid, "LIVE", 2, List.of("BATSMAN"), null, null, 0, Instant.now(), null, 0);
        when(auctions.findForUpdate(tid)).thenReturn(Optional.of(r2NoLot));
        when(auctions.find(tid)).thenReturn(Optional.of(r2NoLot));
        when(stateBuilder.poolForRound(tid, 2, Rules.defaults())).thenReturn(List.of());
        LotRow pendLot = new LotRow(lotId, tid, app1, 2, "BATSMAN", 500, null, 1, "PENDING", Instant.now());
        when(lots.listByStatus(tid, "PENDING")).thenReturn(List.of(pendLot));
        AuctionState completedState = new AuctionState(lim, List.of(new TeamState(team1, "Kings", 500, new RoleCounts(1, 0, 0))), List.of());
        when(stateBuilder.build(tid, Rules.defaults())).thenReturn(r2State, completedState);
        svc.next(user, tid, 0, UUID.randomUUID());
        verify(auctions).finish(tid);
        when(stateBuilder.build(tid, Rules.defaults())).thenReturn(r2State);

        // bid: blocked (BID_BELOW_MINIMUM) vs valid
        AuctionRow liveWithLot = new AuctionRow(tid, "LIVE", 1, List.of("BATSMAN"), "BATSMAN", lotId, 0, Instant.now(), null, 0);
        when(auctions.findForUpdate(tid)).thenReturn(Optional.of(liveWithLot));
        when(auctions.find(tid)).thenReturn(Optional.of(liveWithLot));
        LotRow openLot = new LotRow(lotId, tid, app1, 1, "BATSMAN", 500, null, 1, "OPEN", null);
        when(lots.findForUpdate(tid, lotId)).thenReturn(Optional.of(openLot));
        when(lots.find(tid, lotId)).thenReturn(Optional.of(openLot));
        when(applicants.find(tid, app1)).thenReturn(Optional.of(
                new com.bolibazz.registration.ApplicantRepository.ApplicantRow(
                        app1, tid, "Aman", "9876543210", true, false, "SELF", null,
                        "APPROVED", null, null, "BATSMAN", null, null, null, null, null, null, Instant.now(), 0, null)));
        AuctionState bidState = new AuctionState(lim,
                List.of(new TeamState(team1, "Kings", 1000, new RoleCounts(0, 0, 0)),
                        new TeamState(team2, "Titans", 1000, new RoleCounts(0, 0, 0))),
                List.of(new Remaining(app1, "Aman", Role.BATSMAN, 500, null),
                        new Remaining(app2, "Bala", Role.BOWLER, 500, null)));
        when(stateBuilder.build(tid, Rules.defaults())).thenReturn(bidState);

        var blocked = svc.bid(user, tid, lotId, team1, 400, 0, UUID.randomUUID());
        assertThat(blocked.blocked()).isTrue();
        var ok = svc.bid(user, tid, lotId, team1, 500, 0, UUID.randomUUID());
        assertThat(ok.blocked()).isFalse();

        // undoLastBid success
        when(bids.highestActive(tid, lotId)).thenReturn(Optional.of(
                new BidRow(UUID.randomUUID(), tid, lotId, team1, 500, 1, "ACTIVE", user.id(), Instant.now(), null, null)));
        svc.undoLastBid(user, tid, lotId, 0);
        verify(bids).undo(any(), any(), any());

        // close: unsold in Round 1
        when(bids.highestActive(tid, lotId)).thenReturn(Optional.empty());
        svc.close(user, tid, lotId, 0, UUID.randomUUID());
        verify(lots).close(tid, lotId, "UNSOLD");
    }
}
