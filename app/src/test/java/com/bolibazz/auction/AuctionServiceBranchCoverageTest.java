package com.bolibazz.auction;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.bolibazz.auction.AuctionDtos.ResetAuctionRequest;
import com.bolibazz.auction.AuctionLotRepository.LotRow;
import com.bolibazz.auction.AuctionRepository.AuctionRow;
import com.bolibazz.auction.rules.AuctionState;
import com.bolibazz.auction.rules.AuctionState.Remaining;
import com.bolibazz.fixtures.MatchLineupRepository;
import com.bolibazz.fixtures.MatchRepository;
import com.bolibazz.identity.SessionUser;
import com.bolibazz.registration.ApplicantRepository;
import com.bolibazz.registration.rules.PoolFeasibilityChecker.Limits;
import com.bolibazz.registration.rules.PoolFeasibilityChecker.Role;
import com.bolibazz.registration.rules.PoolFeasibilityChecker.RoleCounts;
import com.bolibazz.registration.rules.PoolFeasibilityChecker.RoleLimit;
import com.bolibazz.shared.ApiException;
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

class AuctionServiceBranchCoverageTest {

    @Test
    void auctionService_coversStartResetNextBidUndoCloseGuards() {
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
        UUID teamId = UUID.randomUUID();

        TournamentRow active = new TournamentRow(tid, user.id(), "Cup", "V1", "R1", 0, "ACTIVE", null, null, null, null, null, null, 0);
        TournamentRow started = new TournamentRow(tid, user.id(), "Cup", "V1", "R1", 0, "ACTIVE", Instant.now(), null, null, null, null, null, 0);
        when(tournamentService.ownedForUpdate(user, tid)).thenReturn(started);

        // start when already started
        assertThatThrownBy(() -> svc.start(user, tid)).isInstanceOf(ApiException.class);

        // start when pool not full
        when(tournamentService.ownedForUpdate(user, tid)).thenReturn(active);
        when(rulesRepo.find(tid)).thenReturn(Optional.of(new Versioned(Rules.defaults(), 0)));
        when(applicants.approvedCounts(tid)).thenReturn(new RoleCounts(1, 0, 0));
        assertThatThrownBy(() -> svc.start(user, tid)).isInstanceOf(ApiException.class);

        // start when allocation infeasible
        when(applicants.approvedCounts(tid)).thenReturn(new RoleCounts(16, 16, 16));
        when(stateBuilder.build(tid, Rules.defaults())).thenReturn(
                new AuctionState(new Limits(6, 8, new RoleLimit(2, 4), new RoleLimit(2, 4), new RoleLimit(1, 3)),
                        List.of(new AuctionState.TeamState(teamId, "Kings", 10000, new RoleCounts(0, 0, 0))),
                        List.of()));
        assertThatThrownBy(() -> svc.start(user, tid)).isInstanceOf(ApiException.class);

        // resetAuction guards: reason too short, confirm mismatch, matches in progress
        AuctionRow liveAuction = new AuctionRow(tid, "LIVE", 1, List.of(), null, lotId, 0, Instant.now(), null, 0);
        when(auctions.findForUpdate(tid)).thenReturn(Optional.of(liveAuction));
        assertThatThrownBy(() -> svc.resetAuction(user, tid, 0, new ResetAuctionRequest("no", "RESET AUCTION")))
                .isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> svc.resetAuction(user, tid, 0, new ResetAuctionRequest("valid reason", "WRONG")))
                .isInstanceOf(ApiException.class);
        when(matches.anyNonScheduled(tid)).thenReturn(true);
        assertThatThrownBy(() -> svc.resetAuction(user, tid, 0, new ResetAuctionRequest("valid reason", "RESET AUCTION")))
                .isInstanceOf(ApiException.class);

        // next: LOT_OPEN & AUCTION_FINISHED
        assertThatThrownBy(() -> svc.next(user, tid, 0, UUID.randomUUID())).isInstanceOf(ApiException.class);
        AuctionRow finished = new AuctionRow(tid, "FINISHED", 2, List.of(), null, null, 0, Instant.now(), Instant.now(), 0);
        when(auctions.findForUpdate(tid)).thenReturn(Optional.of(finished));
        assertThatThrownBy(() -> svc.next(user, tid, 0, UUID.randomUUID())).isInstanceOf(ApiException.class);

        // bid: LOT_CLOSED
        when(auctions.findForUpdate(tid)).thenReturn(Optional.of(liveAuction));
        LotRow closedLot = new LotRow(lotId, tid, UUID.randomUUID(), 1, "BATSMAN", 500, null, 1, "SOLD", Instant.now());
        when(lots.findForUpdate(tid, lotId)).thenReturn(Optional.of(closedLot));
        assertThatThrownBy(() -> svc.bid(user, tid, lotId, teamId, 500, 0, UUID.randomUUID())).isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> svc.undoLastBid(user, tid, lotId, 0)).isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> svc.close(user, tid, lotId, 0, UUID.randomUUID())).isInstanceOf(ApiException.class);

        // undoLastBid: NO_BID_TO_UNDO
        LotRow openLot = new LotRow(lotId, tid, UUID.randomUUID(), 1, "BATSMAN", 500, null, 1, "OPEN", null);
        when(lots.findForUpdate(tid, lotId)).thenReturn(Optional.of(openLot));
        when(bids.highestActive(tid, lotId)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> svc.undoLastBid(user, tid, lotId, 0)).isInstanceOf(ApiException.class);

        // history clamps limit
        when(applicants.list(tid, null)).thenReturn(List.of());
        when(teams.list(tid)).thenReturn(List.of());
        when(events.listAfter(tid, 0L, 1)).thenReturn(List.of());
        assertThat(svc.history(user, tid, 0L, 0)).isEmpty();
    }
}
