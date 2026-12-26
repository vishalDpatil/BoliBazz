package com.bolibazz.registration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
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
import com.bolibazz.tournament.PriceGroupRepository.PriceGroup;
import com.bolibazz.tournament.RulesRepository;
import com.bolibazz.tournament.RulesRepository.Versioned;
import com.bolibazz.tournament.SetupExtrasService;
import com.bolibazz.tournament.SetupExtrasService.PriceGroupRequest;
import com.bolibazz.tournament.TeamRepository;
import com.bolibazz.tournament.TeamRepository.TeamRow;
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

class ApplicantAndSetupExtrasDeepTest {

    @Test
    void applicantService_coversUpdatePhotoApproveRejectReleaseWithdrawAndListGuards() throws Exception {
        TournamentService tournamentService = mock(TournamentService.class);
        TournamentRepository tournaments = mock(TournamentRepository.class);
        RulesRepository rulesRepo = mock(RulesRepository.class);
        PriceGroupRepository priceGroups = mock(PriceGroupRepository.class);
        ApplicantRepository applicants = mock(ApplicantRepository.class);
        RefundRepository refunds = mock(RefundRepository.class);
        ImageRepository images = mock(ImageRepository.class);
        Audit audit = mock(Audit.class);

        ApplicantService svc = new ApplicantService(tournamentService, tournaments, rulesRepo, priceGroups,
                applicants, refunds, images, audit);

        SessionUser user = new SessionUser(UUID.randomUUID(), "org", false, 0);
        UUID tid = UUID.randomUUID();
        UUID aid = UUID.randomUUID();
        UUID imgId = UUID.randomUUID();
        TournamentRow active = new TournamentRow(tid, user.id(), "Cup", "V1", "R1", 0, "ACTIVE", null, null, null, null, null, Instant.now(), 0);
        when(tournamentService.owned(user, tid)).thenReturn(active);
        when(tournamentService.ownedForUpdate(user, tid)).thenReturn(active);
        when(rulesRepo.find(tid)).thenReturn(Optional.of(new Versioned(Rules.defaults(), 0)));

        // list with invalid status
        assertThatThrownBy(() -> svc.list(user, tid, List.of("BOGUS"))).isInstanceOf(ApiException.class);
        assertThat(svc.list(user, tid, List.of("submitted"))).isEmpty();

        // update stale & success
        ApplicantRow sub = new ApplicantRow(aid, tid, "Aman", "9876543210", true, false, "SELF", imgId,
                "SUBMITTED", null, null, null, null, null, null, null, null, null, Instant.now(), 0, "M");
        when(applicants.findForUpdate(tid, aid)).thenReturn(Optional.of(sub));
        when(applicants.find(tid, aid)).thenReturn(Optional.of(sub));
        assertThatThrownBy(() -> svc.update(user, tid, aid, new UpdateApplicantRequest("B", null, null, null, null), 0))
                .isInstanceOf(ApiException.class);
        when(applicants.updateDetails(eq(tid), eq(aid), any(), any(), eq(true), eq(false), any(), eq(0))).thenReturn(true);
        svc.update(user, tid, aid, new UpdateApplicantRequest(null, null, null, null, null), 0);

        // setPhoto, removePhoto, photo, approvedPhoto
        BufferedImage img = new BufferedImage(32, 32, BufferedImage.TYPE_INT_ARGB);
        ByteArrayOutputStream png = new ByteArrayOutputStream();
        ImageIO.write(img, "png", png);
        svc.setPhoto(user, tid, aid, png.toByteArray());
        verify(images).delete(tid, imgId);
        svc.removePhoto(user, tid, aid);
        assertThatThrownBy(() -> svc.approvedPhoto(tid, aid)).isInstanceOf(ApiException.class);

        // verifyPayment: already verified & rejected
        ApplicantRow verified = new ApplicantRow(aid, tid, "Aman", "9876543210", true, false, "SELF", null,
                "PAYMENT_VERIFIED", Instant.now(), user.id(), null, null, null, null, null, null, null, Instant.now(), 0, "M");
        when(applicants.findForUpdate(tid, aid)).thenReturn(Optional.of(verified));
        assertThat(svc.verifyPayment(user, tid, aid).alreadyRecorded()).isTrue();

        ApplicantRow rejected = new ApplicantRow(aid, tid, "Aman", "9876543210", true, false, "SELF", null,
                "REJECTED", null, null, null, null, null, null, null, null, null, Instant.now(), 0, "M");
        when(applicants.findForUpdate(tid, aid)).thenReturn(Optional.of(rejected));
        assertThatThrownBy(() -> svc.verifyPayment(user, tid, aid)).isInstanceOf(ApiException.class);
        assertThat(svc.reject(user, tid, aid, null).alreadyRecorded()).isTrue();

        // approve: submitted, not declared role, price group not found, full role with alt suggestion
        when(applicants.findForUpdate(tid, aid)).thenReturn(Optional.of(sub));
        assertThatThrownBy(() -> svc.approve(user, tid, aid, new ApproveRequest("BATSMAN", null))).isInstanceOf(ApiException.class);

        ApplicantRow dualVerified = new ApplicantRow(aid, tid, "Aman", "9876543210", true, true, "SELF", null,
                "PAYMENT_VERIFIED", Instant.now(), user.id(), null, null, null, null, null, null, null, Instant.now(), 0, "M");
        when(applicants.findForUpdate(tid, aid)).thenReturn(Optional.of(dualVerified));
        assertThatThrownBy(() -> svc.approve(user, tid, aid, new ApproveRequest("BATSMAN", UUID.randomUUID()))).isInstanceOf(ApiException.class);

        // reject, release, withdraw guards & refund override
        when(applicants.findForUpdate(tid, aid)).thenReturn(Optional.of(verified));
        assertThatThrownBy(() -> svc.reject(user, tid, aid, "x")).isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> svc.release(user, tid, aid, new RefundRequest(-1, "bad"))).isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> svc.release(user, tid, aid, new RefundRequest(100, " "))).isInstanceOf(ApiException.class);
        when(applicants.release(tid, aid, user.id(), "ok")).thenReturn(true);
        assertThat(svc.release(user, tid, aid, new RefundRequest(100, "ok")).alreadyRecorded()).isFalse();

        ApplicantRow approved = new ApplicantRow(aid, tid, "Aman", "9876543210", true, false, "SELF", null,
                "APPROVED", Instant.now(), user.id(), "BATSMAN", Instant.now(), user.id(), null, null, null, null, Instant.now(), 0, "M");
        when(applicants.findForUpdate(tid, aid)).thenReturn(Optional.of(approved));
        when(applicants.withdraw(tid, aid, user.id(), null)).thenReturn(true);
        assertThat(svc.withdraw(user, tid, aid, null).alreadyRecorded()).isFalse();

        TournamentRow started = new TournamentRow(tid, user.id(), "Cup", "V1", "R1", 0, "ACTIVE", Instant.now(), null, null, null, null, Instant.now(), 0);
        when(tournamentService.ownedForUpdate(user, tid)).thenReturn(started);
        assertThatThrownBy(() -> svc.withdraw(user, tid, aid, null)).isInstanceOf(ApiException.class);

        when(applicants.approvedCounts(tid)).thenReturn(RoleCounts.ZERO);
        when(applicants.list(tid, List.of("PAYMENT_VERIFIED"))).thenReturn(List.of(dualVerified));
        assertThat(svc.replacementList(user, tid)).hasSize(1);
    }

    @Test
    void setupExtrasService_coversPriceGroupsAndLogos() throws Exception {
        TournamentService tournamentService = mock(TournamentService.class);
        PriceGroupRepository groups = mock(PriceGroupRepository.class);
        RulesRepository rules = mock(RulesRepository.class);
        TeamRepository teams = mock(TeamRepository.class);
        ImageRepository images = mock(ImageRepository.class);
        Audit audit = mock(Audit.class);

        SetupExtrasService svc = new SetupExtrasService(tournamentService, groups, rules, teams, images, audit);

        SessionUser user = new SessionUser(UUID.randomUUID(), "org", false, 0);
        UUID tid = UUID.randomUUID();
        UUID gid = UUID.randomUUID();
        UUID teamId = UUID.randomUUID();
        UUID oldLogo = UUID.randomUUID();

        TournamentRow active = new TournamentRow(tid, user.id(), "Cup", "V1", "R1", 0, "ACTIVE", null, null, null, null, null, Instant.now(), 0);
        when(tournamentService.owned(user, tid)).thenReturn(active);
        when(tournamentService.ownedForUpdate(user, tid)).thenReturn(active);
        when(rules.find(tid)).thenReturn(Optional.of(new Versioned(Rules.defaults(), 0)));

        PriceGroup pg = new PriceGroup(gid, "Marquee", 1000, 0);
        when(groups.list(tid)).thenReturn(List.of(pg));
        assertThatThrownBy(() -> svc.addGroup(user, tid, new PriceGroupRequest(" ", 1000))).isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> svc.addGroup(user, tid, new PriceGroupRequest("Star", 0))).isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> svc.addGroup(user, tid, new PriceGroupRequest("Marquee", 1000))).isInstanceOf(ApiException.class);

        when(groups.update(tid, gid, "Icon", 1200, 0)).thenReturn(false, true);
        assertThatThrownBy(() -> svc.updateGroup(user, tid, gid, new PriceGroupRequest("Icon", 1200), 0)).isInstanceOf(ApiException.class);
        svc.updateGroup(user, tid, gid, new PriceGroupRequest("Icon", 1200), 0);
        svc.deleteGroup(user, tid, gid);

        TeamRow team = new TeamRow(teamId, tid, 1, "Kings", "KNG", 0, oldLogo, null);
        when(teams.find(tid, teamId)).thenReturn(Optional.of(team));
        BufferedImage img = new BufferedImage(32, 32, BufferedImage.TYPE_INT_ARGB);
        ByteArrayOutputStream png = new ByteArrayOutputStream();
        ImageIO.write(img, "png", png);
        svc.setLogo(user, tid, teamId, png.toByteArray());
        verify(images).delete(tid, oldLogo);
        svc.removeLogo(user, tid, teamId);

        TeamRow noLogo = new TeamRow(teamId, tid, 1, "Kings", "KNG", 0, null, null);
        when(teams.find(tid, teamId)).thenReturn(Optional.of(noLogo));
        assertThatThrownBy(() -> svc.logo(user, tid, teamId)).isInstanceOf(ApiException.class);
    }
}
