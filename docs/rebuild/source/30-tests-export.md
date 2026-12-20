# Backend tests: export

Part of the BoliBazz full-source export. Each file below is exact. Recreate with `python docs/rebuild/restore_from_docs.py <folder>` or copy by hand.

| File | Lines |
|---|---|
| `app/src/test/java/com/bolibazz/export/ExportsAndCardsIT.java` | 138 |

<!-- FILE: app/src/test/java/com/bolibazz/export/ExportsAndCardsIT.java -->
### `app/src/test/java/com/bolibazz/export/ExportsAndCardsIT.java`
```java
package com.bolibazz.export;

import static org.assertj.core.api.Assertions.assertThat;

import com.bolibazz.auction.AuctionTestSupport;
import com.bolibazz.support.ApiClient;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.util.UUID;
import javax.imageio.ImageIO;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.openpdf.text.pdf.PdfReader;
import org.openpdf.text.pdf.parser.PdfTextExtractor;
import org.testng.annotations.Test;
import tools.jackson.databind.JsonNode;

/** AC-EXP-01 to 05, E-47, E-48, P-16. */
public class ExportsAndCardsIT extends AuctionTestSupport {

    @Test
    public void AC_EXP_01_to_05_E47_E48_pdfWorkbookAndShareCards() throws Exception {
        MiniAuction m = setupMiniAuction("exp");
        ApiClient api = m.organizer().api();
        String code = viewerCode(api, m.tid());

        // Start auction and check in-progress PDF stamp (E-48) + 404 on random player card (E-47).
        JsonNode started = start(api, m.tid());
        byte[] inProgressPdf = api.getBytes("/api/v1/tournaments/" + m.tid() + "/exports/squads.pdf");
        String inProgressText = extractPdfText(inProgressPdf);
        assertThat(inProgressText).contains("Auction in progress");
        api.get("/api/v1/tournaments/" + m.tid() + "/exports/cards/players/" + UUID.randomUUID() + ".png").expect(404);

        // Complete the mini auction (bid using first eligible team, then close each lot).
        JsonNode state = nextUntilLotOrFinished(api, m.tid(), started);
        while (!"FINISHED".equals(state.get("status").asString())) {
            JsonNode lot = state.get("lot");
            UUID lotId = UUID.fromString(lot.get("lotId").asString());
            int v = state.get("version").asInt();
            UUID bidder = null;
            for (JsonNode team : state.get("teams")) {
                if (team.get("blockedCode").isNull()) {
                    bidder = UUID.fromString(team.get("teamId").asString());
                    break;
                }
            }
            if (bidder != null) {
                JsonNode afterBid = bid(api, m.tid(), lotId, bidder,
                        lot.get("nextValidBid").asInt(), v).expect(201).json();
                v = afterBid.get("version").asInt();
            }
            close(api, m.tid(), lotId, v);
            state = nextUntilLotOrFinished(api, m.tid(),
                    api.get("/api/v1/tournaments/" + m.tid() + "/auction").expect(200).json());
        }

        // 1. Viewer Squads PDF (P-16)
        byte[] viewerPdf = anonymous().getBytes("/api/v1/viewer/" + code + "/exports/squads.pdf");
        String pdfText = extractPdfText(viewerPdf);
        assertThat(pdfText).contains("Squads");
        assertThat(pdfText).doesNotContain("9000000000"); // no phone (AC-EXP-04)

        // 2. Viewer player & team PNG share cards (P-16)
        JsonNode publicSquads = anonymous().get("/api/v1/viewer/" + code + "/squads").expect(200).json();
        String playerCardPath = publicSquads.get(0).get("members").get(0).get("shareCardPath").asString();
        String teamCardPath = publicSquads.get(0).get("teamCardPath").asString();
        BufferedImage playerImg = ImageIO.read(new ByteArrayInputStream(anonymous().getBytes(playerCardPath)));
        BufferedImage teamImg = ImageIO.read(new ByteArrayInputStream(anonymous().getBytes(teamCardPath)));
        assertThat(playerImg.getWidth()).isEqualTo(1080);
        assertThat(playerImg.getHeight()).isEqualTo(1080);
        assertThat(teamImg.getWidth()).isEqualTo(1080);

        // 3. Organizer-only Excel workbook (AC-EXP-02) + blocked for viewer
        anonymous().get("/api/v1/tournaments/" + m.tid() + "/exports/workbook.xlsx").expect(401);
        anonymous().get("/api/v1/viewer/" + code + "/exports/workbook.xlsx").expect(404);
        byte[] xlsxBytes = api.getBytes("/api/v1/tournaments/" + m.tid() + "/exports/workbook.xlsx");
        try (XSSFWorkbook wb = new XSSFWorkbook(new ByteArrayInputStream(xlsxBytes))) {
            assertThat(wb.getNumberOfSheets()).isEqualTo(4);
            assertThat(wb.getSheetName(0)).isEqualTo("Squads");
            assertThat(wb.getSheetName(1)).isEqualTo("Sale Log");
            assertThat(wb.getSheetName(2)).isEqualTo("Round 1 Unsold");
            assertThat(wb.getSheetName(3)).isEqualTo("Purse History");
        }
    }

    @Test
    public void organizerJerseyOrdersXlsxReturnsValidWorkbookAndPublicHasNoJerseyEndpoint() throws Exception {
        MiniAuction m = setupMiniAuction("jers");
        ApiClient api = m.organizer().api();
        String code = viewerCode(api, m.tid());

        // Anonymous cannot access organizer jersey-orders endpoint, and PublicExportController has no jersey endpoint.
        anonymous().get("/api/v1/tournaments/" + m.tid() + "/exports/jersey-orders.xlsx").expect(401);
        anonymous().get("/api/v1/viewer/" + code + "/exports/jersey-orders.xlsx").expect(404);
        assertThat(PublicExportController.class.getDeclaredMethods())
                .noneMatch(method -> method.getName().toLowerCase().contains("jersey"));

        byte[] xlsxBytes = api.getBytes("/api/v1/tournaments/" + m.tid() + "/exports/jersey-orders.xlsx");
        try (XSSFWorkbook wb = new XSSFWorkbook(new ByteArrayInputStream(xlsxBytes))) {
            assertThat(wb.getNumberOfSheets()).isEqualTo(3);
            assertThat(wb.getSheetName(0)).isEqualTo("Jersey Orders");
            assertThat(wb.getSheetName(1)).isEqualTo("Team Summary");
            assertThat(wb.getSheetName(2)).isEqualTo("By Team (Print List)");
            var sheet = wb.getSheetAt(0);
            var header = sheet.getRow(2);
            assertThat(header.getCell(0).getStringCellValue()).isEqualTo("Player Name");
            assertThat(header.getCell(1).getStringCellValue()).isEqualTo("Team");
            assertThat(header.getCell(2).getStringCellValue()).isEqualTo("Role");
            assertThat(header.getCell(3).getStringCellValue()).isEqualTo("Jersey Size");

            // At least one approved player row + Size Summary table
            assertThat(sheet.getRow(3).getCell(0).getStringCellValue()).isNotBlank();
            assertThat(sheet.getRow(3).getCell(1).getStringCellValue()).isEqualTo("Unassigned");
            assertThat(sheet.getRow(3).getCell(3).getStringCellValue()).isIn("S", "M", "L", "XL");

            boolean foundSummary = false;
            for (int r = 4; r <= sheet.getLastRowNum(); r++) {
                var row = sheet.getRow(r);
                if (row != null && row.getCell(0) != null
                        && "Size Summary".equals(row.getCell(0).getStringCellValue())) {
                    foundSummary = true;
                    break;
                }
            }
            assertThat(foundSummary).isTrue();
        }
    }

    private static String extractPdfText(byte[] pdf) throws Exception {
        try (PdfReader reader = new PdfReader(pdf)) {
            PdfTextExtractor extractor = new PdfTextExtractor(reader);
            StringBuilder sb = new StringBuilder();
            for (int p = 1; p <= reader.getNumberOfPages(); p++) {
                sb.append(extractor.getTextFromPage(p)).append('\n');
            }
            return sb.toString();
        }
    }
}
```
