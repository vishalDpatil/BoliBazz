package com.bolibazz.auction;

import com.bolibazz.auction.AuctionDtos.*;
import com.bolibazz.identity.SessionUser;
import com.bolibazz.shared.ApiException;
import com.bolibazz.shared.RequestHeaders;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

/** Organizer API for module 3 (LLD §B.5). Ownership is checked in the service on every call. */
@RestController
@RequestMapping("/api/v1/tournaments/{tid}/auction")
public class AuctionController {

    private final AuctionService service;
    private final TopUpService topUps;

    public AuctionController(AuctionService service, TopUpService topUps) {
        this.service = service;
        this.topUps = topUps;
    }

    @GetMapping
    public AuctionStateView get(@AuthenticationPrincipal SessionUser user, @PathVariable UUID tid) {
        return service.get(user, tid);
    }

    @PostMapping("/start")
    public AuctionStateView start(@AuthenticationPrincipal SessionUser user, @PathVariable UUID tid) {
        return service.start(user, tid);
    }

    @PostMapping("/next")
    public AuctionStateView next(@AuthenticationPrincipal SessionUser user, @PathVariable UUID tid,
                                 @RequestHeader("If-Match") String ifMatch,
                                 @RequestHeader("Idempotency-Key") String idempotencyKey,
                                 @RequestBody(required = false) AuctionNextRequest body) {
        String role = body == null ? null : body.role();
        Integer basePrice = body == null ? null : body.basePrice();
        return service.next(user, tid, RequestHeaders.parseVersion(ifMatch),
                RequestHeaders.parseIdempotencyKey(idempotencyKey), role, basePrice);
    }

    @PostMapping("/lots/{lotId}/bids")
    public ResponseEntity<AuctionStateView> bid(@AuthenticationPrincipal SessionUser user, @PathVariable UUID tid,
                                                @PathVariable UUID lotId, @RequestHeader("If-Match") String ifMatch,
                                                @RequestHeader("Idempotency-Key") String idempotencyKey,
                                                @RequestBody AuctionBidRequest body) {
        if (body == null || body.teamId() == null || body.amount() == null) {
            throw ApiException.unprocessable("BID_INVALID", "A team and an amount are required.");
        }
        AuctionBidResult r = service.bid(user, tid, lotId, body.teamId(), body.amount(),
                RequestHeaders.parseVersion(ifMatch), RequestHeaders.parseIdempotencyKey(idempotencyKey));
        if (r.blocked()) {
            // P-45: the block was already committed as an event; only the response is a failure.
            throw new ApiException(HttpStatus.UNPROCESSABLE_CONTENT, r.violation().code(), r.violation().message(),
                    List.of(r.violation()), Map.of("state", r.state()));
        }
        return ResponseEntity.status(HttpStatus.CREATED).body(r.state());
    }

    @PostMapping("/lots/{lotId}/undo")
    public AuctionStateView undo(@AuthenticationPrincipal SessionUser user, @PathVariable UUID tid,
                                 @PathVariable UUID lotId, @RequestHeader("If-Match") String ifMatch) {
        return service.undoLastBid(user, tid, lotId, RequestHeaders.parseVersion(ifMatch));
    }

    @PostMapping("/lots/{lotId}/close")
    public AuctionCloseResult close(@AuthenticationPrincipal SessionUser user, @PathVariable UUID tid,
                                    @PathVariable UUID lotId, @RequestHeader("If-Match") String ifMatch,
                                    @RequestHeader("Idempotency-Key") String idempotencyKey) {
        return service.close(user, tid, lotId, RequestHeaders.parseVersion(ifMatch), RequestHeaders.parseIdempotencyKey(idempotencyKey));
    }

    @PostMapping("/topups")
    public AuctionStateView topUp(@AuthenticationPrincipal SessionUser user, @PathVariable UUID tid,
                                  @RequestHeader("If-Match") String ifMatch,
                                  @RequestHeader("Idempotency-Key") String idempotencyKey,
                                  @RequestBody AuctionTopupRequest body) {
        if (body == null || body.teamId() == null) {
            throw ApiException.unprocessable("TEAM_REQUIRED", "A team is required.");
        }
        return topUps.activate(user, tid, body.teamId(), RequestHeaders.parseVersion(ifMatch), RequestHeaders.parseIdempotencyKey(idempotencyKey));
    }

    @PostMapping("/pause")
    public AuctionStateView pause(@AuthenticationPrincipal SessionUser user, @PathVariable UUID tid,
                                  @RequestHeader("If-Match") String ifMatch) {
        return service.pause(user, tid, RequestHeaders.parseVersion(ifMatch));
    }

    @PostMapping("/resume")
    public AuctionStateView resume(@AuthenticationPrincipal SessionUser user, @PathVariable UUID tid,
                                   @RequestHeader("If-Match") String ifMatch) {
        return service.resume(user, tid, RequestHeaders.parseVersion(ifMatch));
    }

    @PostMapping("/reset")
    public ResponseEntity<Void> reset(@AuthenticationPrincipal SessionUser user, @PathVariable UUID tid,
                                      @RequestHeader("If-Match") String ifMatch,
                                      @RequestBody(required = false) ResetAuctionRequest body) {
        service.resetAuction(user, tid, RequestHeaders.parseVersion(ifMatch), body);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/history")
    public List<AuctionEventView> history(@AuthenticationPrincipal SessionUser user, @PathVariable UUID tid,
                                          @RequestParam(defaultValue = "0") long afterSeq,
                                          @RequestParam(defaultValue = "200") int limit) {
        return service.history(user, tid, afterSeq, limit);
    }

    @GetMapping("/topups")
    public List<AuctionTopupActivationView> topups(@AuthenticationPrincipal SessionUser user, @PathVariable UUID tid) {
        return service.topups(user, tid);
    }
}
