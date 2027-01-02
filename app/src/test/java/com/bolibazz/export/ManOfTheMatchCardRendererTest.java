package com.bolibazz.export;

import static org.assertj.core.api.Assertions.assertThat;

import com.bolibazz.registration.ApplicantRepository.ApplicantRow;
import com.bolibazz.standings.rules.LeaderboardCalculator.TopPerformer;
import com.bolibazz.tournament.TeamRepository.TeamRow;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.util.UUID;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;

/** Verifies the Instagram-ready 1080×1350 (4:5) stadium navy & gold Man of the Match poster (C-79). */
class ManOfTheMatchCardRendererTest {

    @Test
    void renders_1080x1350_png_poster_with_batting_and_bowling_cards() throws Exception {
        UUID tid = UUID.randomUUID();
        UUID teamId = UUID.randomUUID();
        UUID playerId = UUID.randomUUID();
        ShareCardRenderer renderer = new ShareCardRenderer(null);

        TopPerformer mom = new TopPerformer(playerId, "Rohan Patil", teamId, "Coastal Titans", 40, 24, 2, 4, true, null);
        TeamRow team = new TeamRow(teamId, tid, 1, "Coastal Titans", "TIT", 1, null, null);
        byte[] png = renderer.manOfTheMatchCard(tid, "Naigaon Cup", "Naigaon Kings v Coastal Titans",
                "Naigaon Kings won by 9 runs", mom, (ApplicantRow) null, team,
                12, 2, 3, 3, 1, 24, 18);

        assertThat(png).isNotEmpty();
        BufferedImage img = ImageIO.read(new ByteArrayInputStream(png));
        assertThat(img.getWidth()).isEqualTo(1080);
        assertThat(img.getHeight()).isEqualTo(1350);
    }

    @Test
    void renders_poster_with_photos_logo_long_name_and_single_discipline_cards() throws Exception {
        UUID tid = UUID.randomUUID();
        UUID teamId = UUID.randomUUID();
        UUID playerId = UUID.randomUUID();
        UUID widePhotoId = UUID.randomUUID();
        UUID tallPhotoId = UUID.randomUUID();
        UUID logoId = UUID.randomUUID();

        var images = org.mockito.Mockito.mock(com.bolibazz.tournament.ImageRepository.class);
        org.mockito.Mockito.when(images.find(tid, widePhotoId)).thenReturn(java.util.Optional.of(
                new com.bolibazz.tournament.ImageRepository.Image(widePhotoId, "image/png", 40, 20, "w", pngOf(40, 20))));
        org.mockito.Mockito.when(images.find(tid, tallPhotoId)).thenReturn(java.util.Optional.of(
                new com.bolibazz.tournament.ImageRepository.Image(tallPhotoId, "image/png", 20, 40, "t", pngOf(20, 40))));
        org.mockito.Mockito.when(images.find(tid, logoId)).thenReturn(java.util.Optional.of(
                new com.bolibazz.tournament.ImageRepository.Image(logoId, "image/png", 16, 16, "l", pngOf(16, 16))));

        ShareCardRenderer renderer = new ShareCardRenderer(images);
        TeamRow teamWithLogo = new TeamRow(teamId, tid, 1, "Coastal Titans", "TIT", 1, logoId, "l");
        ApplicantRow appWide = new ApplicantRow(UUID.randomUUID(), tid, "Very Long Player Name For Scaling Check",
                "9999999999", true, false, "SELF", widePhotoId, "APPROVED", java.time.Instant.now(),
                null, "ALL_ROUNDER", java.time.Instant.now(), null, null, null, null, null, java.time.Instant.now(), 0, null);
        ApplicantRow appTall = new ApplicantRow(UUID.randomUUID(), tid, "Tall",
                "9999999998", true, false, "SELF", tallPhotoId, "APPROVED", java.time.Instant.now(),
                null, "BOWLER", java.time.Instant.now(), null, null, null, null, null, java.time.Instant.now(), 0, null);

        // batting only + wide photo + logo + long name + blank result
        TopPerformer batOnly = new TopPerformer(playerId, "Very Long Player Name For Scaling Check",
                teamId, "Coastal Titans", 25, 25, 0, 0, false, null);
        assertThat(renderer.manOfTheMatchCard(tid, "Championship Trophy", "A v B", "",
                batOnly, appWide, teamWithLogo, 10, 1, 2, 3, 2, 0, 0)).isNotEmpty();

        // bowling only + tall photo + null team + null tournament name
        TopPerformer bowlOnly = new TopPerformer(playerId, "Tall", null, "", 30, 0, 3, 5, false, null);
        assertThat(renderer.manOfTheMatchCard(tid, "", "A v B", "A won",
                bowlOnly, appTall, null, 0, 0, 0, 0, 0, 12, 6)).isNotEmpty();

        // neither batting nor bowling, null applicant
        TopPerformer neither = new TopPerformer(playerId, "Quiet", teamId, "Coastal Titans", 5, 0, 0, 0, false, null);
        assertThat(renderer.manOfTheMatchCard(tid, "Cup", "A v B", null,
                neither, null, teamWithLogo, 0, 0, 0, 0, 0, 0, 0)).isNotEmpty();
    }

    private static byte[] pngOf(int w, int h) throws Exception {
        BufferedImage img = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        var out = new java.io.ByteArrayOutputStream();
        ImageIO.write(img, "png", out);
        return out.toByteArray();
    }
}

