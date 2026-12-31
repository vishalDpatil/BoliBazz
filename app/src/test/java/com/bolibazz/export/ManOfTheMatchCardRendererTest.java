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
}

