package com.bolibazz.export;

import com.bolibazz.auction.PurseEntryRepository.EntryRow;
import com.bolibazz.auction.SquadMemberRepository.MemberRow;
import com.bolibazz.registration.ApplicantRepository.ApplicantRow;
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
