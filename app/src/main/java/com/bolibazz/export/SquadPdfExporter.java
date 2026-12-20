package com.bolibazz.export;

import com.bolibazz.auction.PurseEntryRepository.EntryRow;
import com.bolibazz.auction.SquadMemberRepository.MemberRow;
import com.bolibazz.registration.ApplicantRepository.ApplicantRow;
import com.bolibazz.tournament.ImageRepository;
import com.bolibazz.tournament.TeamRepository.TeamRow;
import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;
import org.openpdf.text.Document;
import org.openpdf.text.Element;
import org.openpdf.text.FontFactory;
import org.openpdf.text.Image;
import org.openpdf.text.PageSize;
import org.openpdf.text.Paragraph;
import org.openpdf.text.Phrase;
import org.openpdf.text.pdf.PdfPCell;
import org.openpdf.text.pdf.PdfPTable;
import org.openpdf.text.pdf.PdfWriter;
import org.springframework.stereotype.Component;

/** Renders team-wise squads PDF (BR-EXP-01 / 05 / 06, E-48). */
@Component
final class SquadPdfExporter {

    private final ImageRepository images;

    SquadPdfExporter(ImageRepository images) {
        this.images = images;
    }

    byte[] render(UUID tid, String tournamentName, int defaultPurse, String asOf, List<TeamRow> teamList,
                  List<MemberRow> activeMembers, Map<UUID, ApplicantRow> applicantById, List<EntryRow> purseEntries) {
        Map<UUID, List<EntryRow>> entriesByTeam = purseEntries.stream()
                .collect(Collectors.groupingBy(EntryRow::teamId));

        try (ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Document doc = new Document(PageSize.A4, 36, 36, 40, 36);
            PdfWriter.getInstance(doc, out);
            doc.open();

            org.openpdf.text.Font titleFont = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 18, Color.DARK_GRAY);
            org.openpdf.text.Font subFont = FontFactory.getFont(FontFactory.HELVETICA, 10, Color.GRAY);
            org.openpdf.text.Font teamFont = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 13, new Color(15, 81, 50));
            org.openpdf.text.Font headFont = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 9, Color.WHITE);
            org.openpdf.text.Font bodyFont = FontFactory.getFont(FontFactory.HELVETICA, 9, Color.BLACK);

            doc.add(new Paragraph(tournamentName + " – Squads", titleFont));
            Paragraph stamp = new Paragraph(asOf, subFont);
            stamp.setSpacingAfter(14);
            doc.add(stamp);

            for (TeamRow team : teamList) {
                List<MemberRow> members = activeMembers.stream()
                        .filter(m -> m.teamId().equals(team.id()))
                        .toList();
                List<EntryRow> teamPurse = entriesByTeam.getOrDefault(team.id(), List.of());
                int left = teamPurse.isEmpty() ? defaultPurse : teamPurse.stream().mapToInt(EntryRow::points).sum();
                int spent = members.stream().mapToInt(MemberRow::price).sum();

                PdfPTable header = new PdfPTable(2);
                header.setWidthPercentage(100);
                header.setWidths(new float[]{1f, 8f});
                header.setSpacingBefore(6);
                header.setSpacingAfter(4);
                PdfPCell logoCell = new PdfPCell();
                logoCell.setBorder(PdfPCell.NO_BORDER);
                Image logoImg = loadPdfImage(tid, team.logoImageId(), 30);
                if (logoImg != null) {
                    logoCell.addElement(logoImg);
                } else {
                    logoCell.addElement(new Phrase(team.shortCode(), teamFont));
                }
                header.addCell(logoCell);

                PdfPCell titleCell = new PdfPCell();
                titleCell.setBorder(PdfPCell.NO_BORDER);
                titleCell.setVerticalAlignment(Element.ALIGN_MIDDLE);
                titleCell.addElement(new Paragraph(team.name(), teamFont));
                titleCell.addElement(new Paragraph(
                        members.size() + " players · Purse spent: " + spent + " pts · Left: " + left + " pts",
                        subFont));
                header.addCell(titleCell);
                doc.add(header);

                PdfPTable table = new PdfPTable(5);
                table.setWidthPercentage(100);
                table.setWidths(new float[]{1.1f, 3.3f, 2f, 1.8f, 1.8f});
                table.setSpacingAfter(10);

                for (String h : List.of("Photo", "Player", "Role", "How acquired", "Price")) {
                    PdfPCell c = new PdfPCell(new Phrase(h, headFont));
                    c.setBackgroundColor(new Color(22, 101, 52));
                    c.setPadding(5);
                    table.addCell(c);
                }

                if (members.isEmpty()) {
                    PdfPCell empty = new PdfPCell(new Phrase("No players assigned yet.", subFont));
                    empty.setColspan(5);
                    empty.setPadding(6);
                    table.addCell(empty);
                } else {
                    for (MemberRow m : members) {
                        ApplicantRow app = applicantById.get(m.applicantId());
                        String name = app == null ? "" : app.name();

                        PdfPCell photoCell = new PdfPCell();
                        photoCell.setPadding(3);
                        photoCell.setHorizontalAlignment(Element.ALIGN_CENTER);
                        Image pImg = app == null ? null : loadPdfImage(tid, app.photoImageId(), 22);
                        if (pImg != null) {
                            photoCell.addElement(pImg);
                        } else {
                            photoCell.addElement(new Phrase(ExportLabels.initials(name), bodyFont));
                        }
                        table.addCell(photoCell);
                        table.addCell(paddedCell(name, bodyFont));
                        table.addCell(paddedCell(ExportLabels.roleLabel(m.role()), bodyFont));
                        table.addCell(paddedCell(ExportLabels.acquiredLabel(m.acquiredVia()), bodyFont));
                        table.addCell(paddedCell(m.price() + " pts", bodyFont));
                    }
                }
                doc.add(table);
            }
            doc.close();
            return out.toByteArray();
        } catch (IOException e) {
            throw new IllegalStateException("PDF generation failed", e);
        }
    }

    private Image loadPdfImage(UUID tid, UUID imageId, float size) {
        if (imageId == null) {
            return null;
        }
        return images.find(tid, imageId).map(img -> {
            try {
                Image pdfImg = Image.getInstance(img.content());
                pdfImg.scaleToFit(size, size);
                return pdfImg;
            } catch (Exception e) {
                return null;
            }
        }).orElse(null);
    }

    private static PdfPCell paddedCell(String text, org.openpdf.text.Font font) {
        PdfPCell c = new PdfPCell(new Phrase(text, font));
        c.setPadding(5);
        c.setVerticalAlignment(Element.ALIGN_MIDDLE);
        return c;
    }
}
