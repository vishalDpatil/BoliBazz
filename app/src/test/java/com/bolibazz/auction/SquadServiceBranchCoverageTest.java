package com.bolibazz.auction;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.bolibazz.auction.AuctionRepository.AuctionRow;
import com.bolibazz.auction.SquadMemberRepository.MemberRow;
import com.bolibazz.identity.SessionUser;
import com.bolibazz.registration.ApplicantRepository;
import com.bolibazz.registration.ApplicantRepository.ApplicantRow;
import com.bolibazz.registration.RefundRepository;
import com.bolibazz.shared.ApiException;
import com.bolibazz.shared.Audit;
import com.bolibazz.tournament.RulesRepository;
import com.bolibazz.tournament.RulesRepository.Versioned;
import com.bolibazz.tournament.TeamRepository;
import com.bolibazz.tournament.TournamentRow;
import com.bolibazz.tournament.TournamentService;
import com.bolibazz.tournament.rules.Rules;
import com.bolibazz.viewer.TournamentEventService;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class SquadServiceBranchCoverageTest {

    @Test
    void squadService_coversValidationAndErrorBranches() {
        TournamentService tournamentService = mock(TournamentService.class);
        RulesRepository rulesRepo = mock(RulesRepository.class);
        TeamRepository teams = mock(TeamRepository.class);
        ApplicantRepository applicants = mock(ApplicantRepository.class);
        RefundRepository refunds = mock(RefundRepository.class);
        AuctionRepository auctions = mock(AuctionRepository.class);
        AuctionEventRepository events = mock(AuctionEventRepository.class);
        SquadMemberRepository squadMembers = mock(SquadMemberRepository.class);
        PurseEntryRepository purseEntries = mock(PurseEntryRepository.class);
        Audit audit = mock(Audit.class);
        TournamentEventService streamEvents = mock(TournamentEventService.class);

        SquadService svc = new SquadService(tournamentService, rulesRepo, teams, applicants, refunds,
                auctions, events, squadMembers, purseEntries, audit, streamEvents,
                mock(com.bolibazz.tournament.IdempotencyRepository.class),
                mock(com.bolibazz.tournament.PriceGroupRepository.class));

        SessionUser user = new SessionUser(UUID.randomUUID(), "org", false, 0);
        UUID tid = UUID.randomUUID();
        UUID teamId = UUID.randomUUID();
        UUID memberId = UUID.randomUUID();
        UUID appId = UUID.randomUUID();
        TournamentRow tRow = new TournamentRow(tid, user.id(), "Cup", "V1", "R1", 0, "ACTIVE", null, null, null, null, null, null, 0);
        when(tournamentService.ownedForUpdate(user, tid)).thenReturn(tRow);

        // purseHistory team not found
        when(teams.find(tid, teamId)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> svc.purseHistory(user, tid, teamId)).isInstanceOf(ApiException.class);

        // withdrawSold: auction not finished, member not found, negative refund, override without reason
        when(auctions.findForUpdate(tid)).thenReturn(Optional.of(new AuctionRow(tid, "LIVE", 1, List.of(), null, null, 0, Instant.now(), null, 0)));
        assertThatThrownBy(() -> svc.withdrawSold(user, tid, memberId, "r", null)).isInstanceOf(ApiException.class);

        when(auctions.findForUpdate(tid)).thenReturn(Optional.of(new AuctionRow(tid, "FINISHED", 2, List.of(), null, null, 0, Instant.now(), Instant.now(), 0)));
        when(squadMembers.findForUpdate(tid, memberId)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> svc.withdrawSold(user, tid, memberId, "r", null)).isInstanceOf(ApiException.class);

        MemberRow active = new MemberRow(memberId, tid, teamId, appId, "BATSMAN", 500, "BID", 1, null, "ACTIVE", Instant.now(), null, null, null);
        when(squadMembers.findForUpdate(tid, memberId)).thenReturn(Optional.of(active));
        when(rulesRepo.find(tid)).thenReturn(Optional.of(new Versioned(Rules.defaults(), 0)));
        assertThatThrownBy(() -> svc.withdrawSold(user, tid, memberId, "r", -1)).isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> svc.withdrawSold(user, tid, memberId, "   ", 100)).isInstanceOf(ApiException.class);

        // replacementCandidates: not found, not withdrawn
        when(squadMembers.find(tid, memberId)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> svc.replacementCandidates(user, tid, memberId)).isInstanceOf(ApiException.class);
        when(squadMembers.find(tid, memberId)).thenReturn(Optional.of(active));
        assertThatThrownBy(() -> svc.replacementCandidates(user, tid, memberId)).isInstanceOf(ApiException.class);

        // replace: not withdrawn, already replaced, applicant not found, applicant not pending, invalid role, skill mismatch
        assertThatThrownBy(() -> svc.replace(user, tid, memberId, appId, "BATSMAN", null)).isInstanceOf(ApiException.class);
        MemberRow withdrawn = new MemberRow(memberId, tid, teamId, appId, "BATSMAN", 500, "BID", 1, null, "WITHDRAWN", Instant.now(), Instant.now(), "inj", null);
        when(squadMembers.find(tid, memberId)).thenReturn(Optional.of(withdrawn));
        when(squadMembers.alreadyReplaced(tid, memberId)).thenReturn(true);
        assertThatThrownBy(() -> svc.replace(user, tid, memberId, appId, "BATSMAN", null)).isInstanceOf(ApiException.class);

        when(squadMembers.alreadyReplaced(tid, memberId)).thenReturn(false);
        when(applicants.findForUpdate(tid, appId)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> svc.replace(user, tid, memberId, appId, "BATSMAN", null)).isInstanceOf(ApiException.class);

        ApplicantRow submitted = new ApplicantRow(appId, tid, "Bob", "9999999999", true, false, "SELF", null,
                "SUBMITTED", null, null, null, null, null, null, null, null, null, Instant.now(), 0, null);
        when(applicants.findForUpdate(tid, appId)).thenReturn(Optional.of(submitted));
        assertThatThrownBy(() -> svc.replace(user, tid, memberId, appId, "BATSMAN", null)).isInstanceOf(ApiException.class);

        ApplicantRow paid = new ApplicantRow(appId, tid, "Bob", "9999999999", true, false, "SELF", null,
                "PAYMENT_VERIFIED", Instant.now(), user.id(), null, null, null, null, null, null, null, Instant.now(), 0, null);
        when(applicants.findForUpdate(tid, appId)).thenReturn(Optional.of(paid));
        assertThatThrownBy(() -> svc.replace(user, tid, memberId, appId, "BOGUS", null)).isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> svc.replace(user, tid, memberId, appId, "BOWLER", null)).isInstanceOf(ApiException.class);
    }
}
