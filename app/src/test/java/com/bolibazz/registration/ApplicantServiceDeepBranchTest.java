package com.bolibazz.registration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bolibazz.identity.SessionUser;
import com.bolibazz.registration.ApplicantDtos.ApproveRequest;
import com.bolibazz.registration.ApplicantDtos.RefundRequest;
import com.bolibazz.registration.ApplicantDtos.UpdateApplicantRequest;
import com.bolibazz.registration.ApplicantRepository.ApplicantRow;
import com.bolibazz.registration.rules.PoolFeasibilityChecker.RoleCounts;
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
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;

class ApplicantServiceDeepBranchTest {

    @Test
    void register_bulkApprove_setPhoto_approveSuggestion_andCloseWithRefund() throws Exception {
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
        TournamentRow active = new TournamentRow(tid, user.id(), "Cup", "V1", "REG1", 0, "ACTIVE", null, null, null, null, null, null, 0);
        when(tournaments.findByRegistrationToken("REG1")).thenReturn(Optional.of(active));
        when(tournaments.findByRegistrationToken("BAD")).thenReturn(Optional.empty());
        when(tournamentService.ownedForUpdate(user, tid)).thenReturn(active);

        Rules photoReqRules = new Rules(
                Rules.Format.LEAGUE_PLAYOFFS, 6, 8, 8, 2, 4, 2, 4, 1, 3,
                10000, 500, 50, 0, 0, 0, 5, Rules.BowlingPatternType.FRESH_EVERY_OVER, null,
                false, Rules.SoloRunCounting.ALL, true, Rules.TiePolicy.LEAGUE_POINT_KNOCKOUT_SUPER_OVER,
                2, 1, 1, 0, Rules.DEFAULT_TIE_BREAKERS, Rules.RoundRobin.SINGLE, Rules.PlayoffFormat.TOP4,
                300, Rules.Refund.FULL, Rules.Refund.NONE, Rules.Refund.FULL, true, 1, 12, 1, 50, true);
        when(rulesRepo.find(tid)).thenReturn(Optional.of(new Versioned(photoReqRules, 0)));

        // invalid token, name, phone, skill, jersey, duplicate, photo required
        assertThatThrownBy(() -> svc.registrationInfo("BAD")).isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> svc.register("REG1", "A", "9999999999", true, false, "SELF", null, null))
                .isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> svc.register("REG1", "Rahul", "123", true, false, "SELF", null, null))
                .isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> svc.register("REG1", "Rahul", "9999999999", false, false, "SELF", null, null))
                .isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> svc.register("REG1", "Rahul", "9999999999", true, false, "SELF", "XXL", null))
                .isInstanceOf(ApiException.class);
        when(applicants.existsActiveByNameAndPhone(tid, "Rahul", "9999999999")).thenReturn(true);
        assertThatThrownBy(() -> svc.register("REG1", "Rahul", "9999999999", true, false, "HELPER", "38", null))
                .isInstanceOf(ApiException.class);
        when(applicants.existsActiveByNameAndPhone(tid, "Rahul", "9999999999")).thenReturn(false);
        assertThatThrownBy(() -> svc.register("REG1", "Rahul", "9999999999", true, false, "HELPER", "38", null))
                .isInstanceOf(ApiException.class);

        // valid register with photo
        BufferedImage img = new BufferedImage(16, 16, BufferedImage.TYPE_INT_RGB);
        ByteArrayOutputStream pngOut = new ByteArrayOutputStream();
        ImageIO.write(img, "png", pngOut);
        byte[] png = pngOut.toByteArray();
        assertThat(svc.register("REG1", "Rahul", "9999999999", true, false, "HELPER", "38", png).message())
                .contains("Submitted");

        // update with non-null fields
        ApplicantRow sub = new ApplicantRow(id, tid, "Rahul", "9999999999", true, false, "SELF", UUID.randomUUID(),
                "SUBMITTED", null, null, null, null, null, null, null, null, null, Instant.now(), 0, "38");
        when(applicants.findForUpdate(tid, id)).thenReturn(Optional.of(sub));
        when(applicants.find(tid, id)).thenReturn(Optional.of(sub));
        when(applicants.updateDetails(tid, id, "Rahul B", "8888888888", false, true, "40", 0)).thenReturn(true);
        svc.update(user, tid, id, new UpdateApplicantRequest("Rahul B", "8888888888", false, true, "40"), 0);

        // setPhoto replaces old photo
        svc.setPhoto(user, tid, id, png);
        verify(images).delete(tid, sub.photoImageId());

        // approve dual-skill blocked suggests alternative
        ApplicantRow dualPaid = new ApplicantRow(id, tid, "Priya", "9999999991", true, true, "SELF", null,
                "PAYMENT_VERIFIED", Instant.now(), user.id(), null, null, null, null, null, null, null, Instant.now(), 0, null);
        when(applicants.findForUpdate(tid, id)).thenReturn(Optional.of(dualPaid));
        when(applicants.approvedCounts(tid)).thenReturn(new RoleCounts(24, 10, 4));
        assertThatThrownBy(() -> svc.approve(user, tid, id, new ApproveRequest("BATSMAN", null)))
                .isInstanceOf(ApiException.class)
                .hasMessageContaining("Try approving as");

        // bulkApprove covers SUBMITTED -> verify, dual/bat/bowl roles, and skipped
        ApplicantRow a1 = new ApplicantRow(UUID.randomUUID(), tid, "A1", "9999999901", true, true, "SELF", null,
                "SUBMITTED", null, null, null, null, null, null, null, null, null, Instant.now(), 0, null);
        ApplicantRow a2 = new ApplicantRow(UUID.randomUUID(), tid, "A2", "9999999902", true, false, "SELF", null,
                "PAYMENT_VERIFIED", Instant.now(), user.id(), null, null, null, null, null, null, null, Instant.now(), 0, null);
        ApplicantRow a3 = new ApplicantRow(UUID.randomUUID(), tid, "A3", "9999999903", false, true, "SELF", null,
                "PAYMENT_VERIFIED", Instant.now(), user.id(), null, null, null, null, null, null, null, Instant.now(), 0, null);
        when(applicants.list(tid, List.of("SUBMITTED", "PAYMENT_VERIFIED"))).thenReturn(List.of(a1, a2, a3));
        when(applicants.verifyPayment(tid, a1.id(), user.id())).thenReturn(true);
        when(applicants.approvedCounts(tid)).thenReturn(new RoleCounts(24, 10, 4));
        var bulk = svc.bulkApprove(user, tid);
        assertThat(bulk.verifiedCount()).isEqualTo(1);
        assertThat(bulk.approvedCount()).isEqualTo(2);
        assertThat(bulk.skippedCount()).isEqualTo(1);

        // release: negative refund & override without reason
        when(applicants.findForUpdate(tid, id)).thenReturn(Optional.of(dualPaid));
        assertThatThrownBy(() -> svc.release(user, tid, id, new RefundRequest(-1, "bad")))
                .isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> svc.release(user, tid, id, new RefundRequest(100, "  ")))
                .isInstanceOf(ApiException.class);
    }
}
