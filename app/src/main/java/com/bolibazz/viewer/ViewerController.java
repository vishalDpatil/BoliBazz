package com.bolibazz.viewer;

import com.bolibazz.registration.ApplicantService;
import com.bolibazz.shared.ImageResponses;
import jakarta.servlet.http.HttpServletRequest;
import java.time.Duration;
import java.util.UUID;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Public viewer endpoints. No session, no account: the viewer code is the only key, so regenerating it
 * cuts off old links at once (AC-ACC-05). Failed lookups are rate-limited per client address.
 */
@RestController
@RequestMapping("/api/v1/viewer")
public class ViewerController {

    public record ResolveRequest(String code) {
    }

    private final ViewerService viewer;
    private final ViewerCodeGuard guard;
    private final ApplicantService applicants;

    public ViewerController(ViewerService viewer, ViewerCodeGuard guard, ApplicantService applicants) {
        this.viewer = viewer;
        this.guard = guard;
        this.applicants = applicants;
    }

    @PostMapping("/resolve")
    public ViewerService.Resolved resolve(@RequestBody ResolveRequest body, HttpServletRequest request) {
        return guard.run(request, () -> viewer.resolve(body == null ? null : body.code()));
    }

    @GetMapping("/{code}")
    public ResponseEntity<ViewerService.PublicSummary> summary(@PathVariable String code, HttpServletRequest request) {
        ViewerService.PublicSummary s = guard.run(request, () -> viewer.summary(code));
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(s);
    }

    @GetMapping("/{code}/teams/{position}/logo")
    public ResponseEntity<byte[]> logo(@PathVariable String code, @PathVariable int position, HttpServletRequest request) {
        return ImageResponses.of(guard.run(request, () -> viewer.logo(code, position)),
                CacheControl.maxAge(Duration.ofDays(1)).cachePublic());
    }

    /** E-45: only an approved player's photo is ever served here (gated inside {@link ApplicantService#approvedPhoto}). */
    @GetMapping("/{code}/applicants/{id}/photo")
    public ResponseEntity<byte[]> applicantPhoto(@PathVariable String code, @PathVariable UUID id, HttpServletRequest request) {
        return ImageResponses.of(guard.run(request, () -> applicants.approvedPhoto(viewer.resolve(code).tournamentId(), id)),
                CacheControl.maxAge(Duration.ofDays(1)).cachePublic());
    }
}
