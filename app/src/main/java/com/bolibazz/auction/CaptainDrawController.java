package com.bolibazz.auction;

import com.bolibazz.identity.SessionUser;
import com.bolibazz.shared.RequestHeaders;
import java.util.UUID;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/tournaments/{tid}/captain-draw")
public class CaptainDrawController {
    private final CaptainDrawService service;

    CaptainDrawController(CaptainDrawService service) {
        this.service = service;
    }

    @GetMapping
    public CaptainDraw read(@AuthenticationPrincipal SessionUser user, @PathVariable UUID tid) {
        return service.read(user, tid);
    }

    @PostMapping
    public CaptainDraw change(@AuthenticationPrincipal SessionUser user, @PathVariable UUID tid,
                              @RequestHeader("Idempotency-Key") String key, @RequestHeader("If-Match") String version,
                              @RequestBody CaptainDraw.Command command) {
        return service.change(user, tid, RequestHeaders.parseIdempotencyKey(key),
                RequestHeaders.parseVersion(version), command);
    }

    @PostMapping("/manual-registry")
    public CaptainDraw manualRegistry(@AuthenticationPrincipal SessionUser user, @PathVariable UUID tid,
                                      @RequestHeader("Idempotency-Key") String key, @RequestHeader("If-Match") String version,
                                      @RequestBody CaptainDrawService.ManualRegistryRequest body) {
        return service.registerAll(user, tid, RequestHeaders.parseIdempotencyKey(key),
                RequestHeaders.parseVersion(version), body == null ? null : body.entries());
    }
}
