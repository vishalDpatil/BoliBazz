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

    @GetMapping("/cards/matches/{matchId}/mom.png")
    public ResponseEntity<byte[]> manOfTheMatchCard(@PathVariable String code, @PathVariable UUID matchId,
                                                    HttpServletRequest request) {
        byte[] bytes = guard.run(request,
                () -> exports.manOfTheMatchCard(guard.resolve(code, request), matchId));
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .contentType(MediaType.IMAGE_PNG)
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.attachment().filename("man-of-the-match.png").build().toString())
                .body(bytes);
    }
}
