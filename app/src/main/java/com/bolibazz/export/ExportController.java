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

    @GetMapping("/match-stats.xlsx")
    public ResponseEntity<byte[]> matchStats(@AuthenticationPrincipal SessionUser user, @PathVariable UUID tid) {
        tournaments.owned(user, tid);
        byte[] bytes = exports.matchStatsWorkbook(tid);
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .contentType(XLSX_TYPE)
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.attachment().filename("match-stats.xlsx").build().toString())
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

    @GetMapping("/cards/matches/{matchId}/mom.png")
    public ResponseEntity<byte[]> manOfTheMatchCard(@AuthenticationPrincipal SessionUser user,
                                                    @PathVariable UUID tid, @PathVariable UUID matchId) {
        tournaments.owned(user, tid);
        byte[] bytes = exports.manOfTheMatchCard(tid, matchId);
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .contentType(MediaType.IMAGE_PNG)
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.attachment().filename("man-of-the-match.png").build().toString())
                .body(bytes);
    }
}
