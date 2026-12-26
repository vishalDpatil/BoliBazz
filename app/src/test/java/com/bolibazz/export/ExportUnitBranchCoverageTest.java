package com.bolibazz.export;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.bolibazz.auction.AuctionLotRepository.LotRow;
import com.bolibazz.auction.PurseEntryRepository.EntryRow;
import com.bolibazz.auction.SquadMemberRepository.MemberRow;
import com.bolibazz.registration.ApplicantRepository.ApplicantRow;
import com.bolibazz.tournament.ImageRepository;
import com.bolibazz.tournament.TeamRepository.TeamRow;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;

class ExportUnitBranchCoverageTest {

    private static byte[] validPng() throws Exception {
        BufferedImage img = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(img, "png", out);
        return out.toByteArray();
    }

    @Test
    void exportLabels_coversAllBranches() {
        assertThat(ExportLabels.initials(null)).isEqualTo("?");
        assertThat(ExportLabels.initials("   ")).isEqualTo("?");
        assertThat(ExportLabels.initials("A")).isEqualTo("A");
        assertThat(ExportLabels.initials("Rahul")).isEqualTo("RA");
        assertThat(ExportLabels.initials("Rahul Kumar Sharma")).isEqualTo("RS");

        assertThat(ExportLabels.roleLabel("BATSMAN")).isEqualTo("Batsman");
        assertThat(ExportLabels.roleLabel("BOWLER")).isEqualTo("Bowler");
        assertThat(ExportLabels.roleLabel("ALL_ROUNDER")).isEqualTo("All-rounder");
        assertThat(ExportLabels.roleLabel("CUSTOM")).isEqualTo("CUSTOM");

        assertThat(ExportLabels.acquiredLabel("AUTOMATIC")).isEqualTo("Automatic sale");
        assertThat(ExportLabels.acquiredLabel("REPLACEMENT")).isEqualTo("Replacement");
        assertThat(ExportLabels.acquiredLabel("BID")).isEqualTo("Bid");
    }

    @Test
    void shareCardRenderer_andSquadPdfExporter_coverImageAndBadgeBranches() throws Exception {
        UUID tid = UUID.randomUUID();
        UUID logoId = UUID.randomUUID();
        UUID photoId = UUID.randomUUID();
        UUID badImgId = UUID.randomUUID();
        byte[] png = validPng();

        ImageRepository images = mock(ImageRepository.class);
        when(images.find(tid, logoId)).thenReturn(Optional.of(new ImageRepository.Image(logoId, "image/png", 16, 16, "sha1", png)));
        when(images.find(tid, photoId)).thenReturn(Optional.of(new ImageRepository.Image(photoId, "image/png", 16, 16, "sha2", png)));
        when(images.find(tid, badImgId)).thenReturn(Optional.of(new ImageRepository.Image(badImgId, "image/png", 16, 16, "sha3", new byte[]{1, 2, 3})));

        TeamRow teamWithLogo = new TeamRow(UUID.randomUUID(), tid, 1, "Kings", "KNG", 0, logoId, "sha1");
        TeamRow teamNoLogo = new TeamRow(UUID.randomUUID(), tid, 2, "Titans", "TTN", 0, null, null);

        UUID app1Id = UUID.randomUUID();
        UUID app2Id = UUID.randomUUID();
        ApplicantRow app1 = new ApplicantRow(app1Id, tid, "Single", "9999999991", true, false, "SELF", photoId,
                "APPROVED", Instant.now(), null, "BATSMAN", Instant.now(), null, null, null, null, null, Instant.now(), 0, "M");
        ApplicantRow app2 = new ApplicantRow(app2Id, tid, "Two Words", "9999999992", false, true, "HELPER", badImgId,
                "APPROVED", Instant.now(), null, "BOWLER", Instant.now(), null, null, null, null, null, Instant.now(), 0, null);
        ApplicantRow appNotApproved = new ApplicantRow(app2Id, tid, "Pending", "9999999993", false, true, "HELPER", photoId,
                "SUBMITTED", null, null, null, null, null, null, null, null, null, Instant.now(), 0, null);

        MemberRow m1 = new MemberRow(UUID.randomUUID(), tid, teamWithLogo.id(), app1Id, "BATSMAN", 500, "AUTOMATIC", 2, UUID.randomUUID(), "ACTIVE", Instant.now(), null, null, null);
        MemberRow m2 = new MemberRow(UUID.randomUUID(), tid, teamWithLogo.id(), app2Id, "BOWLER", 500, "REPLACEMENT", null, null, "ACTIVE", Instant.now(), null, null, null);
        MemberRow mMissingApp = new MemberRow(UUID.randomUUID(), tid, teamWithLogo.id(), UUID.randomUUID(), "ALL_ROUNDER", 500, "BID", 1, null, "ACTIVE", Instant.now(), null, null, null);

        List<EntryRow> entries = List.of(new EntryRow(UUID.randomUUID(), tid, teamWithLogo.id(), "START", 10000, null, null, Instant.now()));

        ShareCardRenderer renderer = new ShareCardRenderer(images);
        assertThat(renderer.playerCard(tid, "Cup", m1, teamWithLogo, app1)).isNotEmpty();
        assertThat(renderer.playerCard(tid, "Cup", m2, teamNoLogo, appNotApproved)).isNotEmpty();
        assertThat(renderer.teamCard(tid, "Cup", 10000, teamWithLogo, List.of(m1, m2, mMissingApp), Map.of(app1Id, app1, app2Id, app2), entries)).isNotEmpty();
        assertThat(renderer.teamCard(tid, "Cup", 10000, teamNoLogo, List.of(), Map.of(), List.of())).isNotEmpty();

        SquadPdfExporter pdf = new SquadPdfExporter(images);
        byte[] pdfBytes = pdf.render(tid, "Cup", 10000, "25 Dec 2026", List.of(teamWithLogo, teamNoLogo),
                List.of(m1, m2, mMissingApp), Map.of(app1Id, app1, app2Id, app2), entries);
        assertThat(pdfBytes).isNotEmpty();
    }

    @Test
    void auctionWorkbookExporter_coversAllSheetsAndBranches() {
        UUID tid = UUID.randomUUID();
        TeamRow t1 = new TeamRow(UUID.randomUUID(), tid, 1, "Kings", "KNG", 0, null, null);
        TeamRow t2 = new TeamRow(UUID.randomUUID(), tid, 2, "Titans", "TTN", 0, null, null);

        UUID a1Id = UUID.randomUUID();
        UUID a2Id = UUID.randomUUID();
        ApplicantRow a1 = new ApplicantRow(a1Id, tid, "Aman", "9999999991", true, false, "SELF", null,
                "APPROVED", Instant.now(), null, "BATSMAN", Instant.now(), null, null, null, null, null, Instant.now(), 0, "L");
        ApplicantRow a2 = new ApplicantRow(a2Id, tid, "Bala", "9999999992", false, true, "SELF", null,
                "APPROVED", Instant.now(), null, "BOWLER", Instant.now(), null, null, null, null, null, Instant.now(), 0, "   ");

        UUID lot1Id = UUID.randomUUID();
        UUID lot2Id = UUID.randomUUID();
        UUID lot3Id = UUID.randomUUID();
        LotRow lotSold = new LotRow(lot1Id, tid, a1Id, 1, "BATSMAN", 500, null, 1, "SOLD", Instant.now());
        LotRow lotUnsoldGroup = new LotRow(lot2Id, tid, a2Id, 1, "BOWLER", 800, "Gold", 2, "UNSOLD", Instant.now());
        LotRow lotUnsoldNoGroup = new LotRow(lot3Id, tid, UUID.randomUUID(), 1, "ALL_ROUNDER", 500, null, 3, "UNSOLD", Instant.now());

        MemberRow m1 = new MemberRow(UUID.randomUUID(), tid, t1.id(), a1Id, "BATSMAN", 600, "BID", 1, lot1Id, "ACTIVE", Instant.now(), null, null, null);
        MemberRow m2 = new MemberRow(UUID.randomUUID(), tid, t1.id(), a2Id, "BOWLER", 500, "REPLACEMENT", null, null, "ACTIVE", Instant.now(), null, null, null);
        MemberRow mWithdrawn = new MemberRow(UUID.randomUUID(), tid, t2.id(), a2Id, "BOWLER", 500, "BID", 1, null, "WITHDRAWN", Instant.now(), Instant.now(), "Out", null);

        List<EntryRow> entries = List.of(
                new EntryRow(UUID.randomUUID(), tid, t1.id(), "START", 10000, null, null, Instant.now()),
                new EntryRow(UUID.randomUUID(), tid, t1.id(), "TOPUP", 1000, null, null, Instant.now()),
                new EntryRow(UUID.randomUUID(), tid, t1.id(), "SALE", -600, m1.id(), null, Instant.now()),
                new EntryRow(UUID.randomUUID(), tid, t1.id(), "REPLACEMENT_REFUND", 600, m1.id(), null, Instant.now()),
                new EntryRow(UUID.randomUUID(), tid, t1.id(), "REPLACEMENT_CHARGE", -500, m2.id(), null, Instant.now()),
                new EntryRow(UUID.randomUUID(), tid, UUID.randomUUID(), "SALE", -500, UUID.randomUUID(), null, Instant.now())
        );

        AuctionWorkbookExporter exporter = new AuctionWorkbookExporter();
        byte[] xlsx = exporter.render("Cup", 10000, "25 Dec 2026", List.of(t1, t2), Map.of(a1Id, a1, a2Id, a2),
                List.of(m1, m2, mWithdrawn), List.of(lotSold, lotUnsoldGroup, lotUnsoldNoGroup), entries);
        assertThat(xlsx).isNotEmpty();

        byte[] jerseyXlsx = exporter.renderJerseyOrders("Cup", "25 Dec 2026", List.of(t1, t2),
                List.of(a1, a2), List.of(m1, m2, mWithdrawn));
        assertThat(jerseyXlsx).isNotEmpty();
    }
}
