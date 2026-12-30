package com.bolibazz.auction;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bolibazz.auction.AuctionDtos.ResetAuctionRequest;
import com.bolibazz.auction.AuctionRepository.AuctionRow;
import com.bolibazz.fixtures.MatchLineupRepository;
import com.bolibazz.fixtures.MatchRepository;
import com.bolibazz.identity.SessionUser;
import com.bolibazz.registration.ApplicantRepository;
import com.bolibazz.shared.ApiException;
import com.bolibazz.shared.Audit;
import com.bolibazz.tournament.LogoImages;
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

class AuctionResetAndLogoExtraTest {

    @Test
    void auctionService_coversResetAndNextGuards() {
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
        TournamentRow started = new TournamentRow(tid, user.id(), "Cup", "V1", "R1", 0, "ACTIVE", Instant.now(), null, null, null, null, null, 0);
        when(tournamentService.ownedForUpdate(user, tid)).thenReturn(started);
        when(rulesRepo.find(tid)).thenReturn(Optional.of(new Versioned(Rules.defaults(), 0)));

        AuctionRow live = new AuctionRow(tid, "LIVE", 1, List.of("BATSMAN"), "BATSMAN", null, 0, Instant.now(), null, 0);
        when(auctions.findForUpdate(tid)).thenReturn(Optional.of(live));

        // resetAuction guards & success
        assertThatThrownBy(() -> svc.resetAuction(user, tid, 0, null)).isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> svc.resetAuction(user, tid, 0, new ResetAuctionRequest("abc", "RESET AUCTION")))
                .isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> svc.resetAuction(user, tid, 0, new ResetAuctionRequest("valid reason", "WRONG")))
                .isInstanceOf(ApiException.class);
        when(matches.anyNonScheduled(tid)).thenReturn(true);
        assertThatThrownBy(() -> svc.resetAuction(user, tid, 0, new ResetAuctionRequest("valid reason", "RESET AUCTION")))
                .isInstanceOf(ApiException.class);
        when(matches.anyNonScheduled(tid)).thenReturn(false);
        when(lineups.existsForTournament(tid)).thenReturn(true);
        assertThatThrownBy(() -> svc.resetAuction(user, tid, 0, new ResetAuctionRequest("valid reason", "RESET AUCTION")))
                .isInstanceOf(ApiException.class);
        when(lineups.existsForTournament(tid)).thenReturn(false);
        svc.resetAuction(user, tid, 0, new ResetAuctionRequest("valid reason", "RESET AUCTION"));
        verify(auctions).resetAuctionData(tid);

        // next: LOT_OPEN and AUCTION_FINISHED
        AuctionRow withLot = new AuctionRow(tid, "LIVE", 1, List.of("BATSMAN"), "BATSMAN", UUID.randomUUID(), 0, Instant.now(), null, 0);
        when(auctions.findForUpdate(tid)).thenReturn(Optional.of(withLot));
        assertThatThrownBy(() -> svc.next(user, tid, 0, UUID.randomUUID())).isInstanceOf(ApiException.class);

        AuctionRow finished = new AuctionRow(tid, "FINISHED", 2, List.of("BATSMAN"), null, null, 0, Instant.now(), Instant.now(), 0);
        when(auctions.findForUpdate(tid)).thenReturn(Optional.of(finished));
        assertThatThrownBy(() -> svc.next(user, tid, 0, UUID.randomUUID())).isInstanceOf(ApiException.class);

        // idempotent retries & undoLastBid with no active bid
        UUID ikey = UUID.randomUUID();
        when(events.existsByIdempotencyKey(tid, ikey)).thenReturn(true);
        when(auctions.findForUpdate(tid)).thenReturn(Optional.of(live));
        when(auctions.find(tid)).thenReturn(Optional.of(live));
        var lim = new com.bolibazz.registration.rules.PoolFeasibilityChecker.Limits(2, 1,
                new com.bolibazz.registration.rules.PoolFeasibilityChecker.RoleLimit(0, 1),
                new com.bolibazz.registration.rules.PoolFeasibilityChecker.RoleLimit(0, 1),
                new com.bolibazz.registration.rules.PoolFeasibilityChecker.RoleLimit(0, 1));
        when(stateBuilder.build(tid, Rules.defaults())).thenReturn(new com.bolibazz.auction.rules.AuctionState(lim, List.of(), List.of()));
        svc.next(user, tid, 0, ikey);
        UUID lotId = UUID.randomUUID();
        UUID team1 = UUID.randomUUID();
        when(lots.findForUpdate(tid, lotId)).thenReturn(Optional.of(new AuctionLotRepository.LotRow(
                lotId, tid, UUID.randomUUID(), 1, "BATSMAN", 500, null, 1, "OPEN", null)));
        svc.bid(user, tid, lotId, team1, 600, 0, ikey);
        svc.close(user, tid, lotId, 0, ikey);
        when(bids.highestActive(tid, lotId)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> svc.undoLastBid(user, tid, lotId, 0)).isInstanceOf(ApiException.class);
    }

    @Test
    void logoImages_coversJpegPngWebpMagicByteBranches() {
        // Short array (<= 3 bytes)
        assertThatThrownBy(() -> LogoImages.process(new byte[]{1, 2})).isInstanceOf(ApiException.class);
        // Partial JPEG prefixes
        assertThatThrownBy(() -> LogoImages.process(new byte[]{(byte) 0xFF, 0, 0, 0})).isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> LogoImages.process(new byte[]{(byte) 0xFF, (byte) 0xD8, 0, 0})).isInstanceOf(ApiException.class);
        // Partial PNG prefixes
        assertThatThrownBy(() -> LogoImages.process(new byte[]{(byte) 0x89, 'X', 'N', 'G', 1, 2, 3, 4, 5})).isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> LogoImages.process(new byte[]{(byte) 0x89, 'P', 'X', 'G', 1, 2, 3, 4, 5})).isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> LogoImages.process(new byte[]{(byte) 0x89, 'P', 'N', 'X', 1, 2, 3, 4, 5})).isInstanceOf(ApiException.class);
        // Partial & full WebP magic bytes (invalid body -> LOGO_UNREADABLE)
        assertThatThrownBy(() -> LogoImages.process(new byte[]{'R', 'X', 'F', 'F', 0, 0, 0, 0, 'W', 'E', 'B', 'P', 0})).isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> LogoImages.process(new byte[]{'R', 'I', 'X', 'F', 0, 0, 0, 0, 'W', 'E', 'B', 'P', 0})).isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> LogoImages.process(new byte[]{'R', 'I', 'F', 'X', 0, 0, 0, 0, 'W', 'E', 'B', 'P', 0})).isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> LogoImages.process(new byte[]{'R', 'I', 'F', 'F', 0, 0, 0, 0, 'X', 'E', 'B', 'P', 0})).isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> LogoImages.process(new byte[]{'R', 'I', 'F', 'F', 0, 0, 0, 0, 'W', 'X', 'B', 'P', 0})).isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> LogoImages.process(new byte[]{'R', 'I', 'F', 'F', 0, 0, 0, 0, 'W', 'E', 'X', 'P', 0})).isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> LogoImages.process(new byte[]{'R', 'I', 'F', 'F', 0, 0, 0, 0, 'W', 'E', 'B', 'X', 0})).isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> LogoImages.process(new byte[]{'R', 'I', 'F', 'F', 0, 0, 0, 0, 'W', 'E', 'B', 'P', 0})).isInstanceOf(ApiException.class);
    }
}
