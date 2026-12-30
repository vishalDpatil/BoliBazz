package com.bolibazz.registration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.bolibazz.identity.SessionUser;
import com.bolibazz.registration.ApplicantDtos.*;
import com.bolibazz.registration.ApplicantRepository.ApplicantRow;
import com.bolibazz.shared.ApiException;
import com.bolibazz.shared.Audit;
import com.bolibazz.tournament.ImageRepository;
import com.bolibazz.tournament.PriceGroupRepository;
import com.bolibazz.tournament.RulesRepository;
import com.bolibazz.tournament.RulesRepository.Versioned;
import com.bolibazz.tournament.TournamentRepository;
import com.bolibazz.tournament.TournamentRow;
import com.bolibazz.tournament.TournamentService;
import com.bolibazz.tournament.rules.Rules;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class ApplicantServiceBranchCoverageTest {

    @Test
    void applicantService_coversValidationPhotoAndStatusBranches() {
        TournamentService tournamentService = mock(TournamentService.class);
        TournamentRepository tournaments = mock(TournamentRepository.class);
        RulesRepository rulesRepo = mock(RulesRepository.class);
        PriceGroupRepository priceGroups = mock(PriceGroupRepository.class);
        ApplicantRepository applicants = mock(ApplicantRepository.class);
        RefundRepository refunds = mock(RefundRepository.class);
        ImageRepository images = mock(ImageRepository.class);
        Audit audit = mock(Audit.class);

        ApplicantService svc = new ApplicantService(tournamentService, tournaments, rulesRepo,
                priceGroups, applicants, refunds, images, audit);

        UUID tid = UUID.randomUUID();
        UUID id = UUID.randomUUID();
        SessionUser user = new SessionUser(UUID.randomUUID(), "org", false, 0);
        TournamentRow activeT = new TournamentRow(tid, user.id(), "Cup", "V1", "R1", 0, "ACTIVE", null, null, null, null, null, null, 0);
        when(tournamentService.ownedForUpdate(user, tid)).thenReturn(activeT);
        when(rulesRepo.find(tid)).thenReturn(Optional.of(new Versioned(Rules.defaults(), 0)));

        // list invalid status
        assertThatThrownBy(() -> svc.list(user, tid, List.of("BOGUS"))).isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> svc.list(user, tid, java.util.Arrays.asList((String) null))).isInstanceOf(ApiException.class);

        // approvedPhoto missing / not approved
        ApplicantRow pending = new ApplicantRow(id, tid, "Bob", "9999999999", true, false, "SELF", null,
                "SUBMITTED", null, null, null, null, null, null, null, null, null, Instant.now(), 0, null);
        when(applicants.find(tid, id)).thenReturn(Optional.of(pending));
        assertThatThrownBy(() -> svc.approvedPhoto(tid, id)).isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> svc.photo(user, tid, id)).isInstanceOf(ApiException.class);

        // removePhoto when null is a no-op
        when(applicants.findForUpdate(tid, id)).thenReturn(Optional.of(pending));
        assertThat(svc.removePhoto(user, tid, id).id()).isEqualTo(id);

        // update stale version
        when(applicants.updateDetails(tid, id, "Bob", "9999999999", true, false, null, 0)).thenReturn(false);
        assertThatThrownBy(() -> svc.update(user, tid, id, new UpdateApplicantRequest(null, null, null, null, null), 0))
                .isInstanceOf(ApiException.class);

        // verifyPayment on REJECTED
        ApplicantRow rejected = new ApplicantRow(id, tid, "Bob", "9999999999", true, false, "SELF", null,
                "REJECTED", null, null, null, null, null, null, null, null, null, Instant.now(), 0, null);
        when(applicants.findForUpdate(tid, id)).thenReturn(Optional.of(rejected));
        assertThatThrownBy(() -> svc.verifyPayment(user, tid, id)).isInstanceOf(ApiException.class);

        // approve: not pending, invalid role, price group not found
        assertThatThrownBy(() -> svc.approve(user, tid, id, new ApproveRequest("BATSMAN", null)))
                .isInstanceOf(ApiException.class);
        ApplicantRow paid = new ApplicantRow(id, tid, "Bob", "9999999999", true, false, "SELF", null,
                "PAYMENT_VERIFIED", Instant.now(), user.id(), null, null, null, null, null, null, null, Instant.now(), 0, null);
        when(applicants.findForUpdate(tid, id)).thenReturn(Optional.of(paid));
        assertThatThrownBy(() -> svc.approve(user, tid, id, null)).isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> svc.approve(user, tid, id, new ApproveRequest("BOWLER", null)))
                .isInstanceOf(ApiException.class);
        when(priceGroups.list(tid)).thenReturn(List.of());
        assertThatThrownBy(() -> svc.approve(user, tid, id, new ApproveRequest("BATSMAN", UUID.randomUUID())))
                .isInstanceOf(ApiException.class);

        // setPriceGroup: auction started, not approved, group not found, stale
        TournamentRow startedT = new TournamentRow(tid, user.id(), "Cup", "V1", "R1", 0, "ACTIVE", Instant.now(), null, null, null, null, null, 0);
        when(tournamentService.ownedForUpdate(user, tid)).thenReturn(startedT);
        assertThatThrownBy(() -> svc.setPriceGroup(user, tid, id, new SetPriceGroupRequest(null), 0))
                .isInstanceOf(ApiException.class);

        when(tournamentService.ownedForUpdate(user, tid)).thenReturn(activeT);
        assertThatThrownBy(() -> svc.setPriceGroup(user, tid, id, new SetPriceGroupRequest(null), 0))
                .isInstanceOf(ApiException.class);

        ApplicantRow approved = new ApplicantRow(id, tid, "Bob", "9999999999", true, false, "SELF", null,
                "APPROVED", Instant.now(), user.id(), "BATSMAN", Instant.now(), user.id(), null, null, null, null, Instant.now(), 0, null);
        when(applicants.findForUpdate(tid, id)).thenReturn(Optional.of(approved));
        assertThatThrownBy(() -> svc.setPriceGroup(user, tid, id, new SetPriceGroupRequest(UUID.randomUUID()), 0))
                .isInstanceOf(ApiException.class);
        when(applicants.setPriceGroup(tid, id, null, 0)).thenReturn(false);
        assertThatThrownBy(() -> svc.setPriceGroup(user, tid, id, null, 0)).isInstanceOf(ApiException.class);

        // reject: already rejected, not submitted
        when(applicants.findForUpdate(tid, id)).thenReturn(Optional.of(rejected));
        assertThat(svc.reject(user, tid, id, null).alreadyRecorded()).isTrue();
        when(applicants.findForUpdate(tid, id)).thenReturn(Optional.of(approved));
        assertThatThrownBy(() -> svc.reject(user, tid, id, "no")).isInstanceOf(ApiException.class);

        // release: already released, not releasable
        ApplicantRow released = new ApplicantRow(id, tid, "Bob", "9999999999", true, false, "SELF", null,
                "RELEASED", Instant.now(), user.id(), null, null, null, null, null, null, null, Instant.now(), 0, null);
        when(applicants.findForUpdate(tid, id)).thenReturn(Optional.of(released));
        assertThat(svc.release(user, tid, id, null).alreadyRecorded()).isTrue();
        when(applicants.findForUpdate(tid, id)).thenReturn(Optional.of(approved));
        assertThatThrownBy(() -> svc.release(user, tid, id, null)).isInstanceOf(ApiException.class);

        // withdraw: already withdrawn, not approved, auction started
        ApplicantRow withdrawn = new ApplicantRow(id, tid, "Bob", "9999999999", true, false, "SELF", null,
                "WITHDRAWN", Instant.now(), user.id(), "BATSMAN", Instant.now(), user.id(), null, null, null, null, Instant.now(), 0, null);
        when(applicants.findForUpdate(tid, id)).thenReturn(Optional.of(withdrawn));
        assertThat(svc.withdraw(user, tid, id, null).alreadyRecorded()).isTrue();
        when(applicants.findForUpdate(tid, id)).thenReturn(Optional.of(paid));
        assertThatThrownBy(() -> svc.withdraw(user, tid, id, null)).isInstanceOf(ApiException.class);

        when(applicants.findForUpdate(tid, id)).thenReturn(Optional.of(approved));
        when(tournamentService.ownedForUpdate(user, tid)).thenReturn(startedT);
        assertThatThrownBy(() -> svc.withdraw(user, tid, id, null)).isInstanceOf(ApiException.class);
    }
}
