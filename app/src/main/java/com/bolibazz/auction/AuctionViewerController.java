package com.bolibazz.auction;

import com.bolibazz.auction.PublicAuctionDtos.PublicAuctionView;
import com.bolibazz.auction.PublicAuctionDtos.PublicSquadView;
import com.bolibazz.viewer.ViewerCodeGuard;
import jakarta.servlet.http.HttpServletRequest;
import com.bolibazz.shared.ImageResponses;
import java.time.Duration;
import java.util.List;
import java.util.UUID;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Public viewer endpoints for the auction and squads (LLD §B.5), following {@code ViewerController}'s
 * rate-limiting pattern: no session, viewer code only, failed lookups rate-limited per client address.
 */
@RestController
@RequestMapping("/api/v1/viewer/{code}")
public class AuctionViewerController {

    private final AuctionViewService service;
    private final ViewerCodeGuard guard;

    public AuctionViewerController(AuctionViewService service, ViewerCodeGuard guard) {
        this.service = service;
        this.guard = guard;
    }

    @GetMapping("/auction")
    public ResponseEntity<PublicAuctionView> auction(@PathVariable String code,
                                                      @RequestParam(defaultValue = "0") long afterSeq,
                                                      HttpServletRequest request) {
        PublicAuctionView v = guard.run(request, () -> service.auction(code, afterSeq));
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(v);
    }

    @GetMapping("/squads")
    public ResponseEntity<List<PublicSquadView>> squads(@PathVariable String code, HttpServletRequest request) {
        List<PublicSquadView> v = guard.run(request, () -> service.squads(code));
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(v);
    }

    @GetMapping("/auction/lot-photo")
    public ResponseEntity<byte[]> lotPhoto(@PathVariable String code, HttpServletRequest request) {
        return ImageResponses.of(guard.run(request, () -> service.lotPhoto(code)), CacheControl.maxAge(Duration.ofMinutes(5)).cachePublic());
    }

    @GetMapping("/squads/members/{memberId}/photo")
    public ResponseEntity<byte[]> memberPhoto(@PathVariable String code, @PathVariable UUID memberId,
                                              HttpServletRequest request) {
        return ImageResponses.of(guard.run(request, () -> service.memberPhoto(code, memberId)),
                CacheControl.maxAge(Duration.ofDays(1)).cachePublic());
    }
}
