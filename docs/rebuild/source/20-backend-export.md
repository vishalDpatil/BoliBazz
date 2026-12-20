# Backend source: package com.bolibazz.export

Part of the BoliBazz full-source export. Each file below is exact. Recreate with `python docs/rebuild/restore_from_docs.py <folder>` or copy by hand.

| File | Lines |
|---|---|
| `app/src/main/java/com/bolibazz/export/AuctionWorkbookExporter.java` | 336 |
| `app/src/main/java/com/bolibazz/export/ExportController.java` | 94 |
| `app/src/main/java/com/bolibazz/export/ExportLabels.java` | 43 |
| `app/src/main/java/com/bolibazz/export/ExportService.java` | 157 |
| `app/src/main/java/com/bolibazz/export/PublicExportController.java` | 68 |
| `app/src/main/java/com/bolibazz/export/ShareCardRenderer.java` | 225 |
| `app/src/main/java/com/bolibazz/export/SquadPdfExporter.java` | 159 |

<!-- FILE: app/src/main/java/com/bolibazz/export/AuctionWorkbookExporter.java -->
### `app/src/main/java/com/bolibazz/export/AuctionWorkbookExporter.java`
```java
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

        // Collect all sizes in standard order first, plus any custom sizes found.
        List<String> sizeOrder = new java.util.ArrayList<>(List.of("S", "M", "L", "XL"));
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
            return "M";
        }
        return raw.trim().toUpperCase(Locale.ENGLISH);
    }

    private static void writeHeaderBanner(Sheet sheet, CellStyle bold, String title, String asOf) {
        Row r0 = sheet.createRow(0);
        r0.createCell(0).setCellValue(title);
        r0.getCell(0).setCellStyle(bold);
        sheet.createRow(1).createCell(0).setCellValue(asOf);
    }

    private static void writeRow(Sheet sheet, int rowIdx, CellStyle style, Object... vals) {
        Row row = sheet.createRow(rowIdx);
        for (int i = 0; i < vals.length; i++) {
            var cell = row.createCell(i);
            Object v = vals[i];
            if (v instanceof Number num) {
                cell.setCellValue(num.doubleValue());
            } else {
                cell.setCellValue(v == null ? "" : v.toString());
            }
            if (style != null) {
                cell.setCellStyle(style);
            }
        }
    }
}
```

<!-- FILE: app/src/main/java/com/bolibazz/export/ExportController.java -->
### `app/src/main/java/com/bolibazz/export/ExportController.java`
```java
package com.bolibazz.export;

import com.bolibazz.identity.SessionUser;
import com.bolibazz.tournament.TournamentService;
import java.util.UUID;
import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Organizer endpoints for PDF squads, Excel workbook, and PNG share cards (BR-EXP-01 to 05). */
@RestController
@RequestMapping("/api/v1/tournaments/{tid}/exports")
public class ExportController {

    private static final MediaType XLSX_TYPE =
            MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");

    private final TournamentService tournaments;
    private final ExportService exports;

    public ExportController(TournamentService tournaments, ExportService exports) {
        this.tournaments = tournaments;
        this.exports = exports;
    }

    @GetMapping("/squads.pdf")
    public ResponseEntity<byte[]> squadsPdf(@AuthenticationPrincipal SessionUser user, @PathVariable UUID tid) {
        tournaments.owned(user, tid);
        byte[] bytes = exports.squadsPdf(tid);
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .contentType(MediaType.APPLICATION_PDF)
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.attachment().filename("squads.pdf").build().toString())
                .body(bytes);
    }

    @GetMapping("/workbook.xlsx")
    public ResponseEntity<byte[]> workbook(@AuthenticationPrincipal SessionUser user, @PathVariable UUID tid) {
        tournaments.owned(user, tid);
        byte[] bytes = exports.auctionWorkbook(tid);
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .contentType(XLSX_TYPE)
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.attachment().filename("auction-workbook.xlsx").build().toString())
                .body(bytes);
    }

    @GetMapping("/jersey-orders.xlsx")
    public ResponseEntity<byte[]> jerseyOrders(@AuthenticationPrincipal SessionUser user, @PathVariable UUID tid) {
        tournaments.owned(user, tid);
        byte[] bytes = exports.jerseyOrdersWorkbook(tid);
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .contentType(XLSX_TYPE)
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.attachment().filename("jersey-orders.xlsx").build().toString())
                .body(bytes);
    }

    @GetMapping("/cards/players/{squadMemberId}.png")
    public ResponseEntity<byte[]> playerCard(@AuthenticationPrincipal SessionUser user, @PathVariable UUID tid,
                                             @PathVariable UUID squadMemberId) {
        tournaments.owned(user, tid);
        byte[] bytes = exports.playerShareCard(tid, squadMemberId);
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .contentType(MediaType.IMAGE_PNG)
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.inline().filename("player-card.png").build().toString())
                .body(bytes);
    }

    @GetMapping("/cards/teams/{teamId}.png")
    public ResponseEntity<byte[]> teamCard(@AuthenticationPrincipal SessionUser user, @PathVariable UUID tid,
                                           @PathVariable UUID teamId) {
        tournaments.owned(user, tid);
        byte[] bytes = exports.teamCard(tid, teamId);
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .contentType(MediaType.IMAGE_PNG)
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.inline().filename("team-squad-card.png").build().toString())
                .body(bytes);
    }
}
```

<!-- FILE: app/src/main/java/com/bolibazz/export/ExportLabels.java -->
### `app/src/main/java/com/bolibazz/export/ExportLabels.java`
```java
package com.bolibazz.export;

import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

/** Shared formatting helpers for export renderers. */
final class ExportLabels {

    static final DateTimeFormatter IST_FMT =
            DateTimeFormatter.ofPattern("d MMM yyyy, HH:mm 'IST'", Locale.ENGLISH).withZone(ZoneId.of("Asia/Kolkata"));

    private ExportLabels() {
    }

    static String initials(String name) {
        if (name == null || name.isBlank()) {
            return "?";
        }
        String[] parts = name.trim().split("\\s+");
        if (parts.length == 1) {
            return parts[0].substring(0, Math.min(2, parts[0].length())).toUpperCase(Locale.ENGLISH);
        }
        return (parts[0].substring(0, 1) + parts[parts.length - 1].substring(0, 1)).toUpperCase(Locale.ENGLISH);
    }

    static String roleLabel(String role) {
        return switch (role) {
            case "BATSMAN" -> "Batsman";
            case "BOWLER" -> "Bowler";
            case "ALL_ROUNDER" -> "All-rounder";
            default -> role;
        };
    }

    static String acquiredLabel(String via) {
        return switch (via) {
            case "AUTOMATIC" -> "Automatic sale";
            case "REPLACEMENT" -> "Replacement";
            default -> "Bid";
        };
    }
}
```

<!-- FILE: app/src/main/java/com/bolibazz/export/ExportService.java -->
### `app/src/main/java/com/bolibazz/export/ExportService.java`
```java
package com.bolibazz.export;

import com.bolibazz.auction.AuctionLotRepository;
import com.bolibazz.auction.AuctionRepository;
import com.bolibazz.auction.AuctionRepository.AuctionRow;
import com.bolibazz.auction.PurseEntryRepository;
import com.bolibazz.auction.SquadMemberRepository;
import com.bolibazz.auction.SquadMemberRepository.MemberRow;
import com.bolibazz.registration.ApplicantRepository;
import com.bolibazz.registration.ApplicantRepository.ApplicantRow;
import com.bolibazz.shared.ApiException;
import com.bolibazz.tournament.RulesRepository;
import com.bolibazz.tournament.TeamRepository;
import com.bolibazz.tournament.TeamRepository.TeamRow;
import com.bolibazz.tournament.TournamentRepository;
import com.bolibazz.tournament.rules.Rules;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Team-wise squads PDF, organizer-only Excel workbook, sold-player share cards, and team squad cards
 * (BR-EXP-01 to 06, C-46, P-16, E-47, E-48). Never includes contact details, fees, refunds, pending applicants,
 * or top-up INR cash amounts (BR-EXP-04, AC-EXP-04).
 */
@Service
public class ExportService {

    private final TournamentRepository tournaments;
    private final RulesRepository rulesRepo;
    private final TeamRepository teams;
    private final ApplicantRepository applicants;
    private final AuctionRepository auctions;
    private final AuctionLotRepository lots;
    private final SquadMemberRepository squadMembers;
    private final PurseEntryRepository purseEntries;
    private final SquadPdfExporter pdfExporter;
    private final AuctionWorkbookExporter workbookExporter;
    private final ShareCardRenderer cardRenderer;

    public ExportService(TournamentRepository tournaments, RulesRepository rulesRepo, TeamRepository teams,
                         ApplicantRepository applicants, AuctionRepository auctions, AuctionLotRepository lots,
                         SquadMemberRepository squadMembers, PurseEntryRepository purseEntries,
                         SquadPdfExporter pdfExporter, AuctionWorkbookExporter workbookExporter,
                         ShareCardRenderer cardRenderer) {
        this.tournaments = tournaments;
        this.rulesRepo = rulesRepo;
        this.teams = teams;
        this.applicants = applicants;
        this.auctions = auctions;
        this.lots = lots;
        this.squadMembers = squadMembers;
        this.purseEntries = purseEntries;
        this.pdfExporter = pdfExporter;
        this.workbookExporter = workbookExporter;
        this.cardRenderer = cardRenderer;
    }

    /** BR-EXP-01 / 05 / 06, E-48: team-wise squads PDF (accessible to organizer and viewers). */
    @Transactional(readOnly = true)
    public byte[] squadsPdf(UUID tid) {
        String tournamentName = tournaments.findName(tid).orElse("Tournament");
        Rules rules = rulesRepo.find(tid).orElseThrow().rules();
        List<MemberRow> activeMembers = squadMembers.listByTournament(tid).stream()
                .filter(m -> "ACTIVE".equals(m.status()))
                .toList();
        return pdfExporter.render(tid, tournamentName, rules.purse(), asOfStamp(tid),
                teams.list(tid), activeMembers, approvedApplicantMap(tid), purseEntries.listByTournament(tid));
    }

    /**
     * BR-EXP-02 / 04 / 05, AC-EXP-02: organizer-only Excel workbook (Squads, Sale Log, Round 1 Unsold, Purse History).
     * Never writes phone numbers, INR fees, refunds, pending applicants, or top-up INR fees.
     */
    @Transactional(readOnly = true)
    public byte[] auctionWorkbook(UUID tid) {
        String tournamentName = tournaments.findName(tid).orElse("Tournament");
        Rules rules = rulesRepo.find(tid).orElseThrow().rules();
        return workbookExporter.render(tournamentName, rules.purse(), asOfStamp(tid), teams.list(tid),
                approvedApplicantMap(tid), squadMembers.listByTournament(tid), lots.listByTournament(tid),
                purseEntries.listByTournament(tid));
    }

    /**
     * Organizer-only Jersey Orders Excel workbook: approved players with Team (or Unassigned),
     * Role, Jersey Size, and a Size Summary table. Never exposed on PublicExportController.
     */
    @Transactional(readOnly = true)
    public byte[] jerseyOrdersWorkbook(UUID tid) {
        String tournamentName = tournaments.findName(tid).orElse("Tournament");
        List<ApplicantRow> approved = applicants.list(tid, List.of("APPROVED"));
        return workbookExporter.renderJerseyOrders(tournamentName, asOfStamp(tid),
                teams.list(tid), approved, squadMembers.listByTournament(tid));
    }

    /**
     * BR-EXP-03 / 06, E-47: sold-player share card PNG. Only exists for {@code squad_member} rows (undone/open
     * bids never exist in {@code squad_member} and return 404).
     */
    @Transactional(readOnly = true)
    public byte[] playerShareCard(UUID tid, UUID squadMemberId) {
        MemberRow member = squadMembers.find(tid, squadMemberId)
                .orElseThrow(() -> ApiException.notFound("SQUAD_MEMBER_NOT_FOUND", "Sold player not found."));
        String tournamentName = tournaments.findName(tid).orElse("Tournament");
        TeamRow team = teams.find(tid, member.teamId()).orElseThrow();
        ApplicantRow app = applicants.find(tid, member.applicantId()).orElseThrow();
        return cardRenderer.playerCard(tid, tournamentName, member, team, app);
    }

    /** BR-EXP-03 / 05 / 06: team squad share card PNG. */
    @Transactional(readOnly = true)
    public byte[] teamCard(UUID tid, UUID teamId) {
        TeamRow team = teams.find(tid, teamId)
                .orElseThrow(() -> ApiException.notFound("TEAM_NOT_FOUND", "Team not found."));
        return renderTeamCard(tid, team);
    }

    @Transactional(readOnly = true)
    public byte[] teamCardByPosition(UUID tid, int position) {
        TeamRow team = teams.list(tid).stream()
                .filter(t -> t.position() == position)
                .findFirst()
                .orElseThrow(() -> ApiException.notFound("TEAM_NOT_FOUND", "Team not found."));
        return renderTeamCard(tid, team);
    }

    private byte[] renderTeamCard(UUID tid, TeamRow team) {
        String tournamentName = tournaments.findName(tid).orElse("Tournament");
        Rules rules = rulesRepo.find(tid).orElseThrow().rules();
        List<MemberRow> active = squadMembers.listByTeam(tid, team.id()).stream()
                .filter(m -> "ACTIVE".equals(m.status()))
                .toList();
        return cardRenderer.teamCard(tid, tournamentName, rules.purse(), team, active,
                approvedApplicantMap(tid), purseEntries.listByTeam(tid, team.id()));
    }

    private String asOfStamp(UUID tid) {
        AuctionRow auction = auctions.find(tid).orElse(null);
        String timestamp = ExportLabels.IST_FMT.format(Instant.now());
        return auction != null && "RUNNING".equals(auction.status())
                ? "Auction in progress – as of " + timestamp
                : "As of " + timestamp;
    }

    private Map<UUID, ApplicantRow> approvedApplicantMap(UUID tid) {
        // Privacy (BR-EXP-04): only applicants referenced by squad_member or auction_lot are ever rendered.
        Map<UUID, ApplicantRow> out = new HashMap<>();
        for (ApplicantRow a : applicants.list(tid, List.of("APPROVED", "WITHDRAWN"))) {
            out.put(a.id(), a);
        }
        return out;
    }
}
```

<!-- FILE: app/src/main/java/com/bolibazz/export/PublicExportController.java -->
### `app/src/main/java/com/bolibazz/export/PublicExportController.java`
```java
package com.bolibazz.export;

import com.bolibazz.viewer.ViewerCodeGuard;
import jakarta.servlet.http.HttpServletRequest;
import java.util.UUID;
import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Public viewer export endpoints (P-16, BR-EXP-06): squads PDF and share cards only. The Excel workbook stays
 * organizer-only and is deliberately omitted here.
 */
@RestController
@RequestMapping("/api/v1/viewer/{code}/exports")
public class PublicExportController {

    private final ViewerCodeGuard guard;
    private final ExportService exports;

    public PublicExportController(ViewerCodeGuard guard, ExportService exports) {
        this.guard = guard;
        this.exports = exports;
    }

    @GetMapping("/squads.pdf")
    public ResponseEntity<byte[]> squadsPdf(@PathVariable String code, HttpServletRequest request) {
        byte[] bytes = guard.run(request, () -> exports.squadsPdf(guard.resolve(code, request)));
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .contentType(MediaType.APPLICATION_PDF)
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.attachment().filename("squads.pdf").build().toString())
                .body(bytes);
    }

    @GetMapping("/cards/players/{squadMemberId}.png")
    public ResponseEntity<byte[]> playerCard(@PathVariable String code, @PathVariable UUID squadMemberId,
                                             HttpServletRequest request) {
        byte[] bytes = guard.run(request,
                () -> exports.playerShareCard(guard.resolve(code, request), squadMemberId));
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .contentType(MediaType.IMAGE_PNG)
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.inline().filename("player-card.png").build().toString())
                .body(bytes);
    }

    @GetMapping("/cards/teams/{position}.png")
    public ResponseEntity<byte[]> teamCard(@PathVariable String code, @PathVariable int position,
                                           HttpServletRequest request) {
        byte[] bytes = guard.run(request,
                () -> exports.teamCardByPosition(guard.resolve(code, request), position));
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .contentType(MediaType.IMAGE_PNG)
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.inline().filename("team-squad-card.png").build().toString())
                .body(bytes);
    }
}
```

<!-- FILE: app/src/main/java/com/bolibazz/export/ShareCardRenderer.java -->
### `app/src/main/java/com/bolibazz/export/ShareCardRenderer.java`
```java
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
        BufferedImage playerPhoto = loadBufferedImage(tid, app.photoImageId());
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
```

<!-- FILE: app/src/main/java/com/bolibazz/export/SquadPdfExporter.java -->
### `app/src/main/java/com/bolibazz/export/SquadPdfExporter.java`
```java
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
```
