package com.bolibazz.export;

import com.bolibazz.auction.AuctionLotRepository.LotRow;
import com.bolibazz.auction.PurseEntryRepository.EntryRow;
import com.bolibazz.auction.SquadMemberRepository.MemberRow;
import com.bolibazz.registration.ApplicantRepository.ApplicantRow;
import com.bolibazz.tournament.TeamRepository.TeamRow;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.Font;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.stereotype.Component;

/** Renders organizer-only Excel workbook (BR-EXP-02 / 04 / 05, AC-EXP-02). */
@Component
final class AuctionWorkbookExporter {

    byte[] render(String tournamentName, int defaultPurse, String asOf, List<TeamRow> teamList,
                  Map<UUID, ApplicantRow> applicantById, List<MemberRow> allMembers,
                  List<LotRow> allLots, List<EntryRow> allEntries) {
        Map<UUID, TeamRow> teamById = teamList.stream().collect(Collectors.toMap(TeamRow::id, t -> t));
        Map<UUID, MemberRow> memberById = allMembers.stream().collect(Collectors.toMap(MemberRow::id, m -> m));

        try (XSSFWorkbook wb = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            CellStyle bold = wb.createCellStyle();
            Font f = wb.createFont();
            f.setBold(true);
            bold.setFont(f);

            // 1. Squads sheet
            Sheet squadsSheet = wb.createSheet("Squads");
            writeHeaderBanner(squadsSheet, bold, tournamentName + " – Team-wise Squads", asOf);
            writeRow(squadsSheet, 2, bold, "Team", "Player", "Role", "How acquired", "Round", "Price (pts)");
            int rIdx = 3;
            for (TeamRow t : teamList) {
                for (MemberRow m : allMembers) {
                    if (!m.teamId().equals(t.id()) || !"ACTIVE".equals(m.status())) {
                        continue;
                    }
                    ApplicantRow app = applicantById.get(m.applicantId());
                    writeRow(squadsSheet, rIdx++, null, t.name(), app == null ? "" : app.name(),
                            ExportLabels.roleLabel(m.role()), ExportLabels.acquiredLabel(m.acquiredVia()),
                            m.round() == null ? "-" : String.valueOf(m.round()), m.price());
                }
            }

            // 2. Sale Log sheet
            Sheet saleSheet = wb.createSheet("Sale Log");
            writeHeaderBanner(saleSheet, bold, tournamentName + " – Auction Sale Log", asOf);
            writeRow(saleSheet, 2, bold, "Round", "Draw #", "Player", "Role", "Team", "How acquired", "Price (pts)");
            Map<UUID, MemberRow> memberByLot = allMembers.stream()
                    .filter(m -> m.lotId() != null)
                    .collect(Collectors.toMap(MemberRow::lotId, m -> m, (a, b) -> a));
            int sIdx = 3;
            for (LotRow lot : allLots) {
                if (!"SOLD".equals(lot.status())) {
                    continue;
                }
                MemberRow sold = memberByLot.get(lot.id());
                ApplicantRow app = applicantById.get(lot.applicantId());
                String teamName = sold != null && teamById.containsKey(sold.teamId())
                        ? teamById.get(sold.teamId()).name() : "";
                String via = sold == null ? "Bid" : ExportLabels.acquiredLabel(sold.acquiredVia());
                int price = sold == null ? lot.openingPrice() : sold.price();
                writeRow(saleSheet, sIdx++, null, lot.round(), lot.drawSeq(),
                        app == null ? "" : app.name(), ExportLabels.roleLabel(lot.role()), teamName, via, price);
            }

            // 3. Round 1 Unsold sheet
            Sheet unsoldSheet = wb.createSheet("Round 1 Unsold");
            writeHeaderBanner(unsoldSheet, bold, tournamentName + " – Round 1 Unsold", asOf);
            writeRow(unsoldSheet, 2, bold, "Draw #", "Player", "Role", "Price Group", "Opening Price (pts)");
            int uIdx = 3;
            for (LotRow lot : allLots) {
                if (lot.round() == 1 && "UNSOLD".equals(lot.status())) {
                    ApplicantRow app = applicantById.get(lot.applicantId());
                    writeRow(unsoldSheet, uIdx++, null, lot.drawSeq(), app == null ? "" : app.name(),
                            ExportLabels.roleLabel(lot.role()), lot.priceGroupName() == null ? "-" : lot.priceGroupName(),
                            lot.openingPrice());
                }
            }

            // 4. Purse History sheet (reconciles start + topups - spent = remaining; points only, no INR)
            Sheet purseSheet = wb.createSheet("Purse History");
            writeHeaderBanner(purseSheet, bold, tournamentName + " – Purse History", asOf);
            writeRow(purseSheet, 2, bold, "Team", "Starting Purse", "Top-ups", "Replacement Refunds",
                    "Spent", "Remaining");
            int pIdx = 3;
            Map<UUID, List<EntryRow>> entriesByTeam = allEntries.stream().collect(Collectors.groupingBy(EntryRow::teamId));
            for (TeamRow t : teamList) {
                List<EntryRow> teamEntries = entriesByTeam.getOrDefault(t.id(), List.of());
                int start = teamEntries.stream().filter(e -> "START".equals(e.kind())).mapToInt(EntryRow::points).sum();
                if (start == 0 && teamEntries.isEmpty()) {
                    start = defaultPurse;
                }
                int topups = teamEntries.stream().filter(e -> "TOPUP".equals(e.kind())).mapToInt(EntryRow::points).sum();
                int refunds = teamEntries.stream().filter(e -> "REPLACEMENT_REFUND".equals(e.kind()))
                        .mapToInt(EntryRow::points).sum();
                int spent = -teamEntries.stream()
                        .filter(e -> "SALE".equals(e.kind()) || "AUTOMATIC_SALE".equals(e.kind())
                                || "REPLACEMENT_CHARGE".equals(e.kind()))
                        .mapToInt(EntryRow::points).sum();
                int remaining = start + topups + refunds - spent;
                writeRow(purseSheet, pIdx++, null, t.name(), start, topups, refunds, spent, remaining);
            }
            pIdx++;
            writeRow(purseSheet, pIdx++, bold, "Timestamp", "Team", "Entry Kind", "Points", "Player");
            for (EntryRow e : allEntries) {
                String tName = teamById.containsKey(e.teamId()) ? teamById.get(e.teamId()).name() : "";
                String pName = "";
                if (e.squadMemberId() != null && memberById.containsKey(e.squadMemberId())) {
                    ApplicantRow app = applicantById.get(memberById.get(e.squadMemberId()).applicantId());
                    if (app != null) {
                        pName = app.name();
                    }
                }
                writeRow(purseSheet, pIdx++, null, ExportLabels.IST_FMT.format(e.at()), tName, e.kind(), e.points(), pName);
            }

            wb.write(out);
            return out.toByteArray();
        } catch (IOException e) {
            throw new IllegalStateException("Excel workbook generation failed", e);
        }
    }

    private record JerseyRow(UUID teamId, String teamName, String shortCode, String playerName, String role, String size) {
    }

    byte[] renderJerseyOrders(String tournamentName, String asOf, List<TeamRow> teamList,
                              List<ApplicantRow> approvedApplicants, List<MemberRow> allMembers) {
        Map<UUID, TeamRow> teamById = teamList.stream().collect(Collectors.toMap(TeamRow::id, t -> t));
        Map<UUID, MemberRow> activeMemberByApplicant = allMembers.stream()
                .filter(m -> "ACTIVE".equals(m.status()))
                .collect(Collectors.toMap(MemberRow::applicantId, m -> m, (a, b) -> a));

        // Collect all standard even sizes (24..58) in order first, plus any legacy sizes found.
        List<String> sizeOrder = new java.util.ArrayList<>(List.of(
                "24", "26", "28", "30", "32", "34", "36", "38", "40", "42", "44", "46", "48", "50", "52", "54", "56", "58"));
        List<JerseyRow> allRows = new java.util.ArrayList<>();
        Map<String, Integer> overallCounts = new LinkedHashMap<>();
        for (String s : sizeOrder) {
            overallCounts.put(s, 0);
        }

        for (ApplicantRow app : approvedApplicants) {
            MemberRow member = activeMemberByApplicant.get(app.id());
            TeamRow team = member != null ? teamById.get(member.teamId()) : null;
            UUID teamId = team != null ? team.id() : null;
            String teamName = team != null ? team.name() : "Unassigned";
            String shortCode = team != null ? team.shortCode() : "-";
            String rawRole = member != null ? member.role() : app.approvedRole();
            String role = rawRole == null || rawRole.isBlank() ? "-" : ExportLabels.roleLabel(rawRole);
            String size = normalizeJerseySize(app.jerseySize());
            if (!sizeOrder.contains(size)) {
                sizeOrder.add(size);
            }
            overallCounts.merge(size, 1, Integer::sum);
            allRows.add(new JerseyRow(teamId, teamName, shortCode, app.name(), role, size));
        }

        // Group rows by team (preserving teamList order, then Unassigned)
        Map<UUID, List<JerseyRow>> byTeam = new LinkedHashMap<>();
        for (TeamRow t : teamList) {
            byTeam.put(t.id(), new java.util.ArrayList<>());
        }
        List<JerseyRow> unassigned = new java.util.ArrayList<>();
        for (JerseyRow jr : allRows) {
            if (jr.teamId() != null && byTeam.containsKey(jr.teamId())) {
                byTeam.get(jr.teamId()).add(jr);
            } else {
                unassigned.add(jr);
            }
        }

        try (XSSFWorkbook wb = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            CellStyle bold = wb.createCellStyle();
            Font f = wb.createFont();
            f.setBold(true);
            bold.setFont(f);

            // Sheet 0: Flat Jersey Orders List (sorted by team, size, name)
            Sheet flat = wb.createSheet("Jersey Orders");
            writeHeaderBanner(flat, bold, tournamentName + " – Jersey Orders", asOf);
            writeRow(flat, 2, bold, "Player Name", "Team", "Role", "Jersey Size");
            List<JerseyRow> sortedAll = allRows.stream()
                    .sorted(java.util.Comparator.comparing(JerseyRow::teamName)
                            .thenComparing(JerseyRow::size)
                            .thenComparing(JerseyRow::playerName))
                    .toList();
            int fIdx = 3;
            for (JerseyRow jr : sortedAll) {
                writeRow(flat, fIdx++, null, jr.playerName(), jr.teamName(), jr.role(), jr.size());
            }
            fIdx++;
            writeRow(flat, fIdx++, bold, "Size Summary", "Count");
            for (String sz : sizeOrder) {
                writeRow(flat, fIdx++, null, sz, overallCounts.getOrDefault(sz, 0));
            }
            writeRow(flat, fIdx, bold, "Total", allRows.size());
            autoSize(flat, 4);

            // Sheet 1: Team-wise Size Summary Matrix
            Sheet summary = wb.createSheet("Team Summary");
            writeHeaderBanner(summary, bold, tournamentName + " – Team-wise Jersey Size Summary", asOf);
            List<Object> headerCols = new java.util.ArrayList<>();
            headerCols.add("Team Name");
            headerCols.add("Code");
            headerCols.addAll(sizeOrder);
            headerCols.add("Total Jerseys");
            writeRow(summary, 2, bold, headerCols.toArray());

            int sIdx = 3;
            for (TeamRow t : teamList) {
                List<JerseyRow> members = byTeam.get(t.id());
                sIdx = writeTeamSummaryRow(summary, sIdx, null, t.name(), t.shortCode(), members, sizeOrder);
            }
            if (!unassigned.isEmpty()) {
                sIdx = writeTeamSummaryRow(summary, sIdx, null, "Unassigned", "-", unassigned, sizeOrder);
            }
            List<Object> grandTotal = new java.util.ArrayList<>();
            grandTotal.add("Tournament Total");
            grandTotal.add("");
            for (String sz : sizeOrder) {
                grandTotal.add(overallCounts.getOrDefault(sz, 0));
            }
            grandTotal.add(allRows.size());
            writeRow(summary, sIdx, bold, grandTotal.toArray());
            autoSize(summary, headerCols.size());

            // Sheet 2: Grouped Team-by-Team Print List
            Sheet byTeamSheet = wb.createSheet("By Team (Print List)");
            writeHeaderBanner(byTeamSheet, bold, tournamentName + " – Jersey Names & Sizes by Team", asOf);
            int pIdx = 2;
            for (TeamRow t : teamList) {
                List<JerseyRow> members = byTeam.get(t.id());
                pIdx = writeTeamPrintBlock(byTeamSheet, pIdx, bold, t.name() + " (" + t.shortCode() + ")", members, sizeOrder);
            }
            if (!unassigned.isEmpty()) {
                pIdx = writeTeamPrintBlock(byTeamSheet, pIdx, bold, "Unassigned", unassigned, sizeOrder);
            }
            autoSize(byTeamSheet, 4);

            wb.write(out);
            return out.toByteArray();
        } catch (IOException e) {
            throw new IllegalStateException("Jersey orders workbook generation failed", e);
        }
    }

    private static int writeTeamSummaryRow(Sheet sheet, int rowIdx, CellStyle style, String teamName,
                                           String shortCode, List<JerseyRow> members, List<String> sizeOrder) {
        Map<String, Integer> counts = new LinkedHashMap<>();
        for (JerseyRow jr : members) {
            counts.merge(jr.size(), 1, Integer::sum);
        }
        List<Object> row = new java.util.ArrayList<>();
        row.add(teamName);
        row.add(shortCode);
        for (String sz : sizeOrder) {
            row.add(counts.getOrDefault(sz, 0));
        }
        row.add(members.size());
        writeRow(sheet, rowIdx, style, row.toArray());
        return rowIdx + 1;
    }

    private static int writeTeamPrintBlock(Sheet sheet, int rowIdx, CellStyle bold, String heading,
                                           List<JerseyRow> members, List<String> sizeOrder) {
        writeRow(sheet, rowIdx++, bold, heading + " – " + members.size() + " Jerseys");
        writeRow(sheet, rowIdx++, bold, "#", "Jersey Name", "Role", "Jersey Size");
        Map<String, Integer> counts = new LinkedHashMap<>();
        int num = 1;
        for (JerseyRow jr : members) {
            counts.merge(jr.size(), 1, Integer::sum);
            writeRow(sheet, rowIdx++, null, num++, jr.playerName(), jr.role(), jr.size());
        }
        if (members.isEmpty()) {
            writeRow(sheet, rowIdx++, null, "-", "No players assigned yet", "", "");
        }
        StringBuilder summary = new StringBuilder();
        for (String sz : sizeOrder) {
            int c = counts.getOrDefault(sz, 0);
            if (c > 0) {
                if (!summary.isEmpty()) summary.append(", ");
                summary.append(sz).append("=").append(c);
            }
        }
        writeRow(sheet, rowIdx++, bold, "", "Size Summary", summary.isEmpty() ? "None" : summary.toString(), members.size());
        return rowIdx + 1;
    }

    private static void autoSize(Sheet sheet, int colCount) {
        for (int i = 0; i < colCount; i++) {
            sheet.autoSizeColumn(i);
        }
    }

    private static String normalizeJerseySize(String raw) {
        if (raw == null || raw.isBlank()) {
            return "38";
        }
        return raw.trim().toUpperCase(Locale.ENGLISH);
    }

    private static void writeHeaderBanner(Sheet sheet, CellStyle bold, String title, String asOf) {
        Row r0 = sheet.createRow(0);
        r0.createCell(0).setCellValue(safeCellText(title));
        r0.getCell(0).setCellStyle(bold);
        sheet.createRow(1).createCell(0).setCellValue(safeCellText(asOf));
    }

    private static void writeRow(Sheet sheet, int rowIdx, CellStyle style, Object... vals) {
        Row row = sheet.createRow(rowIdx);
        for (int i = 0; i < vals.length; i++) {
            var cell = row.createCell(i);
            Object v = vals[i];
            if (v instanceof Number num) {
                cell.setCellValue(num.doubleValue());
            } else {
                cell.setCellValue(safeCellText(v == null ? "" : v.toString()));
            }
            if (style != null) {
                cell.setCellStyle(style);
            }
        }
    }

    /** Neutralize spreadsheet formula prefixes (=, +, -, @, tab, CR) on text cells. */
    private static String safeCellText(String s) {
        if (s == null || s.isEmpty()) {
            return "";
        }
        char first = s.charAt(0);
        if (first == '=' || first == '+' || first == '-' || first == '@' || first == '\t' || first == '\r') {
            return "'" + s;
        }
        return s;
    }
}
