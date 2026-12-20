package com.bolibazz.scoring;

import com.bolibazz.scoring.PublicScoringDtos.PublicDeliveryView;
import com.bolibazz.scoring.PublicScoringDtos.PublicMatchScoringView;
import com.bolibazz.viewer.ViewerCodeGuard;
import jakarta.servlet.http.HttpServletRequest;
import java.util.List;
import java.util.UUID;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Public viewer endpoints for live scoring and standings (LLD §B.5, contract §3/§5): same shapes as the organizer
 * screen, built through an explicit allow-list ({@link ScoringViewService#publicView}, AGENTS rule 3).
 */
@RestController
@RequestMapping("/api/v1/viewer/{code}")
public class ScoringViewerController {

    private final ViewerCodeGuard guard;
    private final ScoringViewService views;

    public ScoringViewerController(ViewerCodeGuard guard, ScoringViewService views) {
        this.guard = guard;
        this.views = views;
    }

    @GetMapping("/matches/{matchId}/scoring")
    public ResponseEntity<PublicMatchScoringView> view(@PathVariable String code, @PathVariable UUID matchId,
                                                       HttpServletRequest request) {
        UUID tid = guard.resolve(code, request);
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(views.publicView(tid, matchId));
    }

    @GetMapping("/matches/{matchId}/scoring/deliveries")
    public ResponseEntity<List<PublicDeliveryView>> deliveries(@PathVariable String code, @PathVariable UUID matchId,
                                                               HttpServletRequest request) {
        UUID tid = guard.resolve(code, request);
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(views.publicDeliveries(tid, matchId));
    }
}
