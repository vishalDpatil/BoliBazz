package com.bolibazz.export;

import com.bolibazz.auction.PurseEntryRepository.EntryRow;
import com.bolibazz.auction.SquadMemberRepository.MemberRow;
import com.bolibazz.registration.ApplicantRepository.ApplicantRow;
import com.bolibazz.standings.rules.LeaderboardCalculator.TopPerformer;
import com.bolibazz.tournament.ImageRepository;
import com.bolibazz.tournament.TeamRepository.TeamRow;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.GradientPaint;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.Ellipse2D;
import java.awt.geom.RoundRectangle2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import javax.imageio.ImageIO;
import org.springframework.stereotype.Component;

/** Renders sold-player and team-squad PNG share cards (BR-EXP-03 / 05 / 06, E-47). */
@Component
final class ShareCardRenderer {

    private final ImageRepository images;

    ShareCardRenderer(ImageRepository images) {
        this.images = images;
    }

    byte[] playerCard(UUID tid, String tournamentName, MemberRow member, TeamRow team, ApplicantRow app) {
        UUID photoId = "APPROVED".equals(app.status()) ? app.photoImageId() : null;
        BufferedImage playerPhoto = loadBufferedImage(tid, photoId);
        BufferedImage teamLogo = loadBufferedImage(tid, team.logoImageId());

        int w = 1080;
        int h = 1080;
        BufferedImage canvas = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = canvas.createGraphics();
        enableQuality(g);

        g.setPaint(new GradientPaint(0, 0, new Color(11, 59, 36), w, h, new Color(22, 101, 52)));
        g.fillRect(0, 0, w, h);

        g.setColor(new Color(255, 255, 255, 245));
        g.fill(new RoundRectangle2D.Double(60, 60, w - 120, h - 120, 44, 44));

        g.setColor(new Color(22, 101, 52));
        g.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 30));
        g.drawString(tournamentName, 110, 140);

        String badge = switch (member.acquiredVia()) {
            case "AUTOMATIC" -> "AUTOMATIC SALE";
            case "REPLACEMENT" -> "REPLACEMENT";
            default -> "SOLD";
        };
        drawPill(g, badge, w - 110 - 280, 102, 280, 52, new Color(22, 101, 52), Color.WHITE);

        int px = (w - 300) / 2;
        int py = 200;
        if (playerPhoto != null) {
            g.setClip(new Ellipse2D.Double(px, py, 300, 300));
            g.drawImage(playerPhoto, px, py, 300, 300, null);
            g.setClip(null);
            g.setColor(new Color(22, 101, 52));
            g.setStroke(new BasicStroke(6));
            g.draw(new Ellipse2D.Double(px, py, 300, 300));
        } else {
            g.setColor(new Color(220, 252, 231));
            g.fill(new Ellipse2D.Double(px, py, 300, 300));
            g.setColor(new Color(22, 101, 52));
            g.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 110));
            drawCentered(g, ExportLabels.initials(app.name()), w / 2, py + 190);
        }

        g.setColor(new Color(15, 23, 42));
        g.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 56));
        drawCentered(g, app.name(), w / 2, 580);

        g.setColor(new Color(71, 85, 105));
        g.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 32));
        drawCentered(g, ExportLabels.roleLabel(member.role()).toUpperCase(Locale.ENGLISH), w / 2, 635);

        g.setColor(new Color(22, 101, 52));
        g.fill(new RoundRectangle2D.Double(220, 680, w - 440, 110, 28, 28));
        g.setColor(Color.WHITE);
        g.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 54));
        drawCentered(g, member.price() + " PTS", w / 2, 752);

        int ty = 835;
        if (teamLogo != null) {
            g.drawImage(teamLogo, 260, ty, 96, 96, null);
        }
        g.setColor(new Color(15, 23, 42));
        g.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 42));
        g.drawString(team.name(), teamLogo != null ? 380 : 260, ty + 62);

        g.setColor(new Color(100, 116, 139));
        g.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 22));
        drawCentered(g, "As of " + ExportLabels.IST_FMT.format(Instant.now()), w / 2, h - 95);

        g.dispose();
        return encodePng(canvas);
    }

    byte[] teamCard(UUID tid, String tournamentName, int defaultPurse, TeamRow team,
                    List<MemberRow> active, Map<UUID, ApplicantRow> applicantById, List<EntryRow> teamEntries) {
        int left = teamEntries.isEmpty() ? defaultPurse : teamEntries.stream().mapToInt(EntryRow::points).sum();
        int spent = active.stream().mapToInt(MemberRow::price).sum();
        BufferedImage logo = loadBufferedImage(tid, team.logoImageId());

        int w = 1080;
        int rowHeight = 42;
        int h = Math.max(960, 420 + active.size() * rowHeight);
        BufferedImage canvas = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = canvas.createGraphics();
        enableQuality(g);

        g.setPaint(new GradientPaint(0, 0, new Color(15, 23, 42), w, h, new Color(22, 101, 52)));
        g.fillRect(0, 0, w, h);

        g.setColor(Color.WHITE);
        g.fill(new RoundRectangle2D.Double(48, 48, w - 96, h - 96, 36, 36));

        g.setColor(new Color(22, 101, 52));
        g.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 26));
        g.drawString(tournamentName, 96, 118);

        if (logo != null) {
            g.drawImage(logo, 96, 145, 96, 96, null);
        }
        g.setColor(new Color(15, 23, 42));
        g.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 48));
        g.drawString(team.name(), logo != null ? 216 : 96, 206);

        g.setColor(new Color(71, 85, 105));
        g.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 26));
        g.drawString(active.size() + " players · Spent " + spent + " pts · Remaining " + left + " pts",
                logo != null ? 216 : 96, 246);

        int y = 305;
        g.setColor(new Color(226, 232, 240));
        g.fillRect(96, y - 30, w - 192, 3);

        for (int i = 0; i < active.size(); i++) {
            MemberRow m = active.get(i);
            ApplicantRow app = applicantById.get(m.applicantId());
            String name = app == null ? "" : app.name();
            if (i % 2 == 0) {
                g.setColor(new Color(248, 250, 252));
                g.fillRoundRect(96, y - 24, w - 192, 36, 10, 10);
            }
            g.setColor(new Color(15, 23, 42));
            g.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 24));
            g.drawString((i + 1) + ". " + name, 114, y);

            g.setColor(new Color(100, 116, 139));
            g.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 22));
            g.drawString(ExportLabels.roleLabel(m.role()) + " · " + ExportLabels.acquiredLabel(m.acquiredVia()), 560, y);

            g.setColor(new Color(22, 101, 52));
            g.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 24));
            String pts = m.price() + " pts";
            FontMetrics fm = g.getFontMetrics();
            g.drawString(pts, w - 114 - fm.stringWidth(pts), y);
            y += rowHeight;
        }

        g.setColor(new Color(100, 116, 139));
        g.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 20));
        drawCentered(g, "As of " + ExportLabels.IST_FMT.format(Instant.now()), w / 2, h - 78);

        g.dispose();
        return encodePng(canvas);
    }

    private static BufferedImage loadPosterTemplate() {
        try (var in = ShareCardRenderer.class.getResourceAsStream("/templates/mom-poster-template.jpg")) {
            if (in == null) {
                return null;
            }
            return ImageIO.read(in);
        } catch (IOException e) {
            return null;
        }
    }

    /** Instagram-ready 1080×1350 (4:5) Man of the Match poster using the exact bundled artwork template (C-79). */
    byte[] manOfTheMatchCard(UUID tid, String tournamentName, String matchTitle, String resultText,
                             TopPerformer mom, ApplicantRow app, TeamRow momTeam,
                             int ballsFaced, int ones, int twos, int fours, int runningFours,
                             int legalBallsBowled, int runsConceded) {
        UUID photoId = app != null && "APPROVED".equals(app.status()) ? app.photoImageId() : null;
        BufferedImage playerPhoto = loadBufferedImage(tid, photoId);
        BufferedImage template = loadPosterTemplate();

        int w = 1080;
        int h = 1350;
        BufferedImage canvas = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = canvas.createGraphics();
        enableQuality(g);

        if (template != null) {
            // Draw the exact artwork poster scaled to fill 1080×1350 cleanly
            drawImageCover(g, template, 0, 0, w, h);
        } else {
            g.setPaint(new GradientPaint(0, 0, new Color(11, 31, 66), w, h, new Color(6, 16, 36)));
            g.fillRect(0, 0, w, h);
        }

        Color navyTop = new Color(13, 38, 76);
        Color navyBot = new Color(5, 16, 36);
        Color goldBright = new Color(254, 232, 134);
        Color goldDeep = new Color(180, 120, 20);
        Color goldBorder = new Color(245, 196, 78);

        // 1. Replace Player Name ("KETAN" region)
        int nameBoxX = 50;
        int nameBoxY = 364;
        int nameBoxW = 556;
        int nameBoxH = 140;
        // Soft navy band covering original name so zero ghosting shows
        g.setPaint(new GradientPaint(nameBoxX, nameBoxY, new Color(15, 42, 82),
                nameBoxX, nameBoxY + nameBoxH, new Color(10, 30, 62)));
        g.fill(new RoundRectangle2D.Double(nameBoxX, nameBoxY, nameBoxW, nameBoxH, 24, 24));
        // Subtle inner blue sheen + hairline gold trim
        g.setColor(new Color(245, 196, 78, 90));
        g.setStroke(new BasicStroke(2));
        g.draw(new RoundRectangle2D.Double(nameBoxX, nameBoxY, nameBoxW, nameBoxH, 24, 24));

        String playerUpper = mom.playerName().toUpperCase(Locale.ENGLISH);
        int nameSize = 84;
        while (nameSize > 38) {
            g.setFont(new Font(Font.SANS_SERIF, Font.BOLD | Font.ITALIC, nameSize));
            if (g.getFontMetrics().stringWidth(playerUpper) <= nameBoxW - 32) {
                break;
            }
            nameSize -= 4;
        }
        int nameBaseline = nameBoxY + (nameBoxH + g.getFontMetrics().getAscent() - g.getFontMetrics().getDescent()) / 2;
        g.setColor(new Color(3, 10, 24, 220));
        drawCentered(g, playerUpper, nameBoxX + nameBoxW / 2 + 3, nameBaseline + 4);
        g.setPaint(new GradientPaint(nameBoxX, nameBoxY + 14, goldBright,
                nameBoxX, nameBoxY + nameBoxH - 12, goldDeep));
        drawCentered(g, playerUpper, nameBoxX + nameBoxW / 2, nameBaseline);

        // 2. Overlay the 4 glossy navy-and-gold stat cards cleanly inside the template's exact boxes
        // BATTING PERFORMANCE row
        String battingSub = "1D:" + ones + " · 2D:" + twos + " · 4B:" + fours + (runningFours > 0 ? " · 4R:" + runningFours : "");
        drawStatCard(g, 34, 568, 284, 190, String.valueOf(mom.runs()), "RUNS", battingSub,
                navyTop, navyBot, goldBright, goldBorder);
        drawStatCard(g, 326, 568, 284, 190, String.valueOf(ballsFaced), "BALLS",
                ballsFaced > 0 ? String.format(Locale.ROOT, "SR %.0f", (mom.runs() * 100.0) / ballsFaced) : "—",
                navyTop, navyBot, goldBright, goldBorder);

        // BOWLING PERFORMANCE row
        String oversText = (legalBallsBowled / 6) + "." + (legalBallsBowled % 6);
        drawStatCard(g, 34, 824, 284, 190, oversText, "OVERS",
                legalBallsBowled > 0 || runsConceded > 0 ? runsConceded + " RUNS" : "—",
                navyTop, navyBot, goldBright, goldBorder);
        drawStatCard(g, 326, 824, 284, 190, String.valueOf(mom.wickets()), "WICKETS",
                mom.dots() + " DOT" + (mom.dots() == 1 ? "" : "S"),
                navyTop, navyBot, goldBright, goldBorder);

        // 3. Replace Player Portrait inside the right gold-framed vertical box
        int fx = 626;
        int fy = 382;
        int fw = 424;
        int fh = 668;
        int arc = 62;
        RoundRectangle2D frame = new RoundRectangle2D.Double(fx, fy, fw, fh, arc, arc);
        g.setClip(frame);
        if (playerPhoto != null) {
            drawImageCover(g, playerPhoto, fx, fy, fw, fh);
        } else {
            g.setPaint(new GradientPaint(fx, fy, new Color(24, 48, 88), fx, fy + fh, new Color(10, 22, 46)));
            g.fillRect(fx, fy, fw, fh);
            g.setColor(goldBright);
            g.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 148));
            drawCentered(g, ExportLabels.initials(mom.playerName()), fx + fw / 2, fy + fh / 2 + 48);
        }
        g.setClip(null);
        // Re-stroke crisp gold frame edge over the replaced portrait
        g.setPaint(new GradientPaint(fx, fy, goldBright, fx + fw, fy + fh, goldDeep));
        g.setStroke(new BasicStroke(7));
        g.draw(frame);
        g.setColor(new Color(255, 245, 200, 160));
        g.setStroke(new BasicStroke(2));
        g.draw(new RoundRectangle2D.Double(fx + 5, fy + 5, fw - 10, fh - 10, arc - 4, arc - 4));

        if (mom.manual()) {
            drawPill(g, "ORGANIZER PICK", fx + (fw - 230) / 2, fy + 18, 230, 40, new Color(240, 185, 58), navyBot);
        }

        g.dispose();
        return encodePng(canvas);
    }

    private static void drawGoldRibbon(Graphics2D g, String text, int x, int y, int w, int h,
                                       Color goldBright, Color goldMid, Color goldDeep, Color textColor) {
        g.setPaint(new GradientPaint(x, y, goldBright, x + w, y + h, goldDeep));
        g.fill(new RoundRectangle2D.Double(x, y, w, h, h, h));
        g.setPaint(new GradientPaint(x, y, new Color(255, 250, 210, 170), x, y + h / 2.0f, goldMid));
        g.fill(new RoundRectangle2D.Double(x + 3, y + 3, w - 6, h / 2.0 - 2, h, h));
        g.setColor(goldDeep);
        g.setStroke(new BasicStroke(2.5f));
        g.draw(new RoundRectangle2D.Double(x, y, w, h, h, h));
        g.setColor(textColor);
        g.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 28));
        FontMetrics fm = g.getFontMetrics();
        g.drawString(text, x + (w - fm.stringWidth(text)) / 2, y + (h + fm.getAscent() - fm.getDescent()) / 2);
    }

    private static void drawStatCard(Graphics2D g, int x, int y, int w, int h,
                                     String value, String label, String subLabel,
                                     Color bgTop, Color bgBottom, Color goldText, Color goldBorder) {
        RoundRectangle2D card = new RoundRectangle2D.Double(x, y, w, h, 36, 36);
        g.setPaint(new GradientPaint(x, y, bgTop, x, y + h, bgBottom));
        g.fill(card);
        // Glossy top sheen
        g.setPaint(new GradientPaint(x, y, new Color(255, 255, 255, 45), x, y + h * 0.45f, new Color(255, 255, 255, 0)));
        g.fill(new RoundRectangle2D.Double(x + 6, y + 6, w - 12, h * 0.45, 28, 28));
        // Double gold rim
        g.setColor(goldBorder);
        g.setStroke(new BasicStroke(5));
        g.draw(card);
        g.setColor(new Color(255, 245, 200, 150));
        g.setStroke(new BasicStroke(1.5f));
        g.draw(new RoundRectangle2D.Double(x + 6, y + 6, w - 12, h - 12, 30, 30));

        // Big gold metric
        g.setFont(new Font(Font.SANS_SERIF, Font.BOLD, value.length() >= 3 ? 66 : 78));
        g.setColor(new Color(0, 0, 0, 140));
        drawCentered(g, value, x + w / 2 + 2, y + 92);
        g.setColor(goldText);
        drawCentered(g, value, x + w / 2, y + 89);

        // White uppercase label
        g.setColor(Color.WHITE);
        g.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 28));
        drawCentered(g, label, x + w / 2, y + 132);

        // Subtle secondary stat breakdown
        if (subLabel != null && !subLabel.isBlank()) {
            g.setColor(new Color(186, 202, 224));
            g.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 16));
            drawCentered(g, subLabel, x + w / 2, y + 160);
        }
    }

    private static void drawCricketBall(Graphics2D g, int cx, int cy, int r, Color light, Color dark, Color seamColor) {
        drawRadialGlow(g, cx, cy, (int) (r * 1.45), new Color(254, 232, 134, 80));
        g.setPaint(new GradientPaint(cx - r, cy - r, light, cx + r, cy + r, dark));
        g.fill(new Ellipse2D.Double(cx - r, cy - r, r * 2, r * 2));
        g.setColor(new Color(255, 255, 255, 80));
        g.fill(new Ellipse2D.Double(cx - r * 0.55, cy - r * 0.65, r * 0.7, r * 0.45));
        g.setColor(seamColor);
        g.setStroke(new BasicStroke(Math.max(2, r / 18f), BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.drawArc(cx - r, cy - r, r * 2, r * 2, 20, 120);
        g.drawArc(cx - r + 6, cy - r + 8, r * 2 - 12, r * 2 - 16, 20, 120);
    }

    private static void drawRadialGlow(Graphics2D g, int cx, int cy, int r, Color color) {
        for (int i = 5; i >= 1; i--) {
            int cr = (r * i) / 5;
            int alpha = color.getAlpha() / (i + 1);
            g.setColor(new Color(color.getRed(), color.getGreen(), color.getBlue(), alpha));
            g.fill(new Ellipse2D.Double(cx - cr, cy - cr, cr * 2, cr * 2));
        }
    }

    private static void drawSpeedStreaks(Graphics2D g, int cx, int cy, int dir, int count, Color color) {
        g.setColor(color);
        for (int i = 0; i < count; i++) {
            float thick = 1.5f + (i % 3);
            g.setStroke(new BasicStroke(thick));
            int dy = -60 + i * 9;
            int len = 70 + (i % 4) * 35;
            g.drawLine(cx, cy + dy, cx + dir * len, cy + dy - dir * (len / 4));
        }
    }

    private static void drawGoldHeadline(Graphics2D g, String text, int cx, int y, int startSize, int maxWidth) {
        int size = startSize;
        while (size > 28) {
            g.setFont(new Font(Font.SANS_SERIF, Font.BOLD, size));
            if (g.getFontMetrics().stringWidth(text) <= maxWidth) {
                break;
            }
            size -= 4;
        }
        g.setColor(new Color(0, 0, 0, 160));
        drawCentered(g, text, cx + 3, y + 4);
        g.setPaint(new GradientPaint(cx - 240, y - size, new Color(254, 232, 134),
                cx + 240, y, new Color(202, 138, 4)));
        drawCentered(g, text, cx, y);
    }

    private static void drawImageCover(Graphics2D g, BufferedImage img, int x, int y, int w, int h) {
        double srcRatio = (double) img.getWidth() / img.getHeight();
        double dstRatio = (double) w / h;
        int sx = 0, sy = 0, sw = img.getWidth(), sh = img.getHeight();
        if (srcRatio > dstRatio) {
            sw = (int) Math.round(img.getHeight() * dstRatio);
            sx = (img.getWidth() - sw) / 2;
        } else {
            sh = (int) Math.round(img.getWidth() / dstRatio);
            sy = (img.getHeight() - sh) / 2;
        }
        g.drawImage(img, x, y, x + w, y + h, sx, sy, sx + sw, sy + sh, null);
    }

    private BufferedImage loadBufferedImage(UUID tid, UUID imageId) {
        if (imageId == null) {
            return null;
        }
        return images.find(tid, imageId).map(img -> {
            try {
                return ImageIO.read(new ByteArrayInputStream(img.content()));
            } catch (IOException e) {
                return null;
            }
        }).orElse(null);
    }

    private static void enableQuality(Graphics2D g) {
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
    }

    private static void drawCentered(Graphics2D g, String text, int cx, int y) {
        FontMetrics fm = g.getFontMetrics();
        g.drawString(text, cx - fm.stringWidth(text) / 2, y);
    }

    private static void drawPill(Graphics2D g, String text, int x, int y, int w, int h, Color bg, Color fg) {
        g.setColor(bg);
        g.fill(new RoundRectangle2D.Double(x, y, w, h, h, h));
        g.setColor(fg);
        g.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 22));
        FontMetrics fm = g.getFontMetrics();
        g.drawString(text, x + (w - fm.stringWidth(text)) / 2, y + (h + fm.getAscent() - fm.getDescent()) / 2);
    }

    private static byte[] encodePng(BufferedImage img) {
        try (ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            ImageIO.write(img, "png", out);
            return out.toByteArray();
        } catch (IOException e) {
            throw new IllegalStateException("PNG encoding failed", e);
        }
    }
}
