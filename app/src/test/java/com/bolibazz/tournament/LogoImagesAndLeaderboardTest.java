package com.bolibazz.tournament;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.bolibazz.scoring.rules.Ball;
import com.bolibazz.scoring.rules.Control;
import com.bolibazz.shared.ApiException;
import com.bolibazz.standings.rules.LeaderboardCalculator;
import com.bolibazz.standings.rules.LeaderboardCalculator.Leaderboards;
import com.bolibazz.standings.rules.LeaderboardCalculator.MatchBallInput;
import com.bolibazz.standings.rules.LeaderboardCalculator.MatchPlayerCards;
import com.bolibazz.standings.rules.LeaderboardCalculator.MvpConfig;
import com.bolibazz.standings.rules.LeaderboardCalculator.PlayerIdentity;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;

class LogoImagesAndLeaderboardTest {

    @Test
    void logoImages_coversValidationAndPngJpegDecodePaths() throws Exception {
        assertThatThrownBy(() -> LogoImages.process(null)).isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> LogoImages.process(new byte[0])).isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> LogoImages.process(new byte[LogoImages.MAX_BYTES + 1])).isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> LogoImages.process(new byte[]{1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12}))
                .isInstanceOf(ApiException.class);

        // Invalid PNG magic bytes
        byte[] badPng = new byte[]{(byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 0, 0, 0, 0};
        assertThatThrownBy(() -> LogoImages.process(badPng)).isInstanceOf(ApiException.class);

        // Valid wide PNG (triggers x-cropping) & tall JPEG (triggers y-cropping + JPEG header)
        BufferedImage wide = new BufferedImage(120, 60, BufferedImage.TYPE_INT_ARGB);
        ByteArrayOutputStream pngOut = new ByteArrayOutputStream();
        ImageIO.write(wide, "png", pngOut);
        var resPng = LogoImages.process(pngOut.toByteArray());
        assertThat(resPng.width()).isEqualTo(256);

        BufferedImage tall = new BufferedImage(60, 120, BufferedImage.TYPE_INT_RGB);
        ByteArrayOutputStream jpgOut = new ByteArrayOutputStream();
        ImageIO.write(tall, "jpg", jpgOut);
        var resJpg = LogoImages.process(jpgOut.toByteArray());
        assertThat(resJpg.width()).isEqualTo(256);
    }

    @Test
    void leaderboardCalculator_coversAllControlDismissalAndTieSortBranches() {
        UUID t1 = UUID.randomUUID();
        UUID t2 = UUID.randomUUID();
        UUID p1 = UUID.randomUUID();
        UUID p2 = UUID.randomUUID();
        UUID p3 = UUID.randomUUID();
        UUID b1 = UUID.randomUUID();
        UUID b2 = UUID.randomUUID();
        Map<UUID, PlayerIdentity> players = Map.of(
                p1, new PlayerIdentity(p1, "P1", t1, "T1"),
                p2, new PlayerIdentity(p2, "P2", t1, "T1"),
                p3, new PlayerIdentity(p3, "P3", t1, "T1"),
                b1, new PlayerIdentity(b1, "B1", t2, "T2"),
                b2, new PlayerIdentity(b2, "B2", t2, "T2"));

        List<Ball> balls = List.of(
                new Ball(UUID.randomUUID(), "1", 1, 1, 1, b1, p1, p2, Control.DOT, 0, 0, true, false, null, null, false, false),
                new Ball(UUID.randomUUID(), "1", 1, 2, 2, b1, p1, p2, Control.ONE, 1, 0, true, false, null, null, false, false),
                new Ball(UUID.randomUUID(), "1", 1, 3, 3, b1, p2, p1, Control.TWO, 2, 0, true, false, null, null, false, false),
                new Ball(UUID.randomUUID(), "1", 1, 4, 4, b1, p2, p1, Control.FOUR, 4, 0, true, false, null, null, false, false),
                new Ball(UUID.randomUUID(), "1", 1, 5, 5, b1, p2, p1, Control.RUNS, 4, 0, true, false, null, null, false, false),
                new Ball(UUID.randomUUID(), "1", 1, 5, 6, b1, p2, p1, Control.WIDE, 0, 2, false, false, null, null, false, false),
                new Ball(UUID.randomUUID(), "1", 1, 5, 7, b1, p2, p1, Control.NO_BALL, 1, 1, false, true, null, null, false, false),
                new Ball(UUID.randomUUID(), "1", 1, 6, 8, b1, p1, p2, Control.WICKET, 0, 0, true, false, p1, "BOWLED", false, false),
                new Ball(UUID.randomUUID(), "1", 2, 1, 9, b2, p3, p2, Control.BOX_OUT, 0, 0, true, false, p3, null, false, false),
                new Ball(UUID.randomUUID(), "1", 2, 2, 10, b2, p2, p3, Control.WICKET, 0, 0, true, false, p2, "STUMPED", false, false),
                new Ball(UUID.randomUUID(), "1", 2, 3, 11, b2, p2, p3, Control.WICKET, 0, 0, true, false, p2, "RUN_OUT", false, false),
                new Ball(UUID.randomUUID(), "1", 2, 4, 12, b2, p2, p3, Control.WICKET, 0, 0, true, false, p2, "CAUGHT", false, false),
                new Ball(UUID.randomUUID(), "SO1", 1, 1, 13, b2, p2, p3, Control.FOUR, 4, 0, true, false, null, null, false, false)
        );

        MatchPlayerCards cards = LeaderboardCalculator.matchCards(balls, players, MvpConfig.defaults(), true);
        assertThat(cards.topPerformer()).isNotNull();

        Leaderboards lb = LeaderboardCalculator.calculate(List.of(
                new MatchBallInput(UUID.randomUUID(), "WO", "LEAGUE", "WALKOVER", balls),
                new MatchBallInput(UUID.randomUUID(), "M1", "LEAGUE", "NORMAL", balls)),
                players, MvpConfig.defaults());
        assertThat(lb.mostRuns()).isNotEmpty();
        assertThat(lb.mostWickets()).isNotEmpty();
        assertThat(lb.mvp()).isNotEmpty();
    }
}
