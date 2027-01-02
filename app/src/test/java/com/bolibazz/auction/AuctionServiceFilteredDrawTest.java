package com.bolibazz.auction;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.bolibazz.auction.AuctionLotRepository.LotRow;
import com.bolibazz.auction.AuctionRepository.AuctionRow;
import com.bolibazz.auction.rules.AuctionState.Remaining;
import com.bolibazz.fixtures.MatchLineupRepository;
import com.bolibazz.fixtures.MatchRepository;
import com.bolibazz.identity.SessionUser;
import com.bolibazz.registration.ApplicantRepository;
import com.bolibazz.registration.rules.PoolFeasibilityChecker.Role;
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

class AuctionServiceFilteredDrawTest {

    @Test
    void drawNext_coversRoleAndBasePriceFiltersUnsoldReopenAndEmptyGroup() {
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
                auctions, lots, bids, squadMembers, purseEntries, events, topups, stateBuilder,
                matches, lineups, audit, streamEvents);

        UUID ownerId = UUID.randomUUID();
        UUID tid = UUID.randomUUID();
        UUID p1 = UUID.randomUUID();
        UUID lotId = UUID.randomUUID();
        SessionUser user = new SessionUser(ownerId, "org", false, 1);
        TournamentRow tr = new TournamentRow(tid, ownerId, "Cup", "AUCTION", "CODE", 1, "TOK",
                Instant.now(), null, null, null, null, Instant.now(), 1);
        AuctionRow running = new AuctionRow(tid, "LIVE", 1, List.of(), "BATSMAN", null, 0, Instant.now(), null, 0);
        Rules rules = Rules.defaults();

        when(tournamentService.ownedForUpdate(user, tid)).thenReturn(tr);
        when(auctions.findForUpdate(tid)).thenReturn(Optional.of(running));
        when(auctions.find(tid)).thenReturn(Optional.of(running));
        when(rulesRepo.find(tid)).thenReturn(Optional.of(new Versioned(rules, 1)));
        when(stateBuilder.build(tid, rules)).thenReturn(new com.bolibazz.auction.rules.AuctionState(
                new com.bolibazz.registration.rules.PoolFeasibilityChecker.Limits(6, 8,
                        new com.bolibazz.registration.rules.PoolFeasibilityChecker.RoleLimit(2, 4),
                        new com.bolibazz.registration.rules.PoolFeasibilityChecker.RoleLimit(2, 4),
                        new com.bolibazz.registration.rules.PoolFeasibilityChecker.RoleLimit(1, 3)),
                List.of(), List.of()));
        when(stateBuilder.poolForRound(tid, 1, rules)).thenReturn(List.of(
                new Remaining(p1, "B1", Role.BOWLER, 500, "BOWLER")));
        when(lots.listByStatus(tid, "UNSOLD")).thenReturn(List.of());

        // 1. Fresh player matched by role only
        assertThat(svc.next(user, tid, 0, UUID.randomUUID(), "bowler", null)).isNotNull();

        // 2. Fresh player matched by basePrice only
        assertThat(svc.next(user, tid, 0, UUID.randomUUID(), null, 500)).isNotNull();

        // 3. Fresh player matched by both role and basePrice
        assertThat(svc.next(user, tid, 0, UUID.randomUUID(), "BOWLER", 500)).isNotNull();

        // 4. No fresh match, unsold matched by role + basePrice
        when(stateBuilder.poolForRound(tid, 1, rules)).thenReturn(List.of());
        LotRow unsoldBowl = new LotRow(lotId, tid, p1, 1, "BOWLER", 500, null, 1, "UNSOLD", Instant.now());
        when(lots.listByStatus(tid, "UNSOLD")).thenReturn(List.of(unsoldBowl));
        assertThat(svc.next(user, tid, 0, UUID.randomUUID(), "BOWLER", 500)).isNotNull();

        // 5. No fresh match, unsold matched by basePrice only
        assertThat(svc.next(user, tid, 0, UUID.randomUUID(), null, 500)).isNotNull();

        // 6. No fresh match, unsold doesn't match -> POOL_GROUP_EMPTY
        assertThatThrownBy(() -> svc.next(user, tid, 0, UUID.randomUUID(), "BATSMAN", 1000))
                .isInstanceOf(ApiException.class).hasMessageContaining("already sold");
    }
}
