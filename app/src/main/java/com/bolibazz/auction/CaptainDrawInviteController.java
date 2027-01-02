package com.bolibazz.auction;

import com.bolibazz.shared.RequestHeaders;
import com.bolibazz.viewer.ViewerCodeGuard;
import jakarta.servlet.http.HttpServletRequest;
import java.util.UUID;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import com.bolibazz.identity.SessionUser;
import org.springframework.web.bind.annotation.*;

@RestController
class CaptainDrawInviteController {
    private final CaptainDrawService service;
    private final ViewerCodeGuard guard;

    CaptainDrawInviteController(CaptainDrawService service, ViewerCodeGuard guard) {
        this.service = service;
        this.guard = guard;
    }

    @GetMapping("/api/v1/viewer/{code}/captain-draw")
    ResponseEntity<CaptainDrawService.PublicCaptainDraw> publicView(@PathVariable String code,
            HttpServletRequest request) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(guard.run(request, () -> service.publicView(code)));
    }

    @PostMapping("/api/v1/tournaments/{tid}/captain-draw/invitations")
    ResponseEntity<CaptainDrawService.Invitation> invite(@AuthenticationPrincipal SessionUser user,
            @PathVariable UUID tid, @RequestHeader("If-Match") String version,
            @RequestHeader("Idempotency-Key") String key) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(service.invite(user, tid, RequestHeaders.parseVersion(version), RequestHeaders.parseIdempotencyKey(key)));
    }

    @GetMapping("/api/v1/owner-draw/{tid}")
    ResponseEntity<CaptainDrawService.OwnerStep> step(@PathVariable UUID tid,
            @RequestHeader("X-Draw-Invitation") UUID token) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(service.ownerStep(tid, token));
    }

    @PostMapping("/api/v1/owner-draw/{tid}")
    ResponseEntity<Void> pick(@PathVariable UUID tid, @RequestHeader("X-Draw-Invitation") UUID token,
            @RequestHeader("If-Match") String version, @RequestHeader("Idempotency-Key") String key) {
        service.pick(tid, token, RequestHeaders.parseVersion(version), RequestHeaders.parseIdempotencyKey(key));
        return ResponseEntity.noContent().build();
    }
}
