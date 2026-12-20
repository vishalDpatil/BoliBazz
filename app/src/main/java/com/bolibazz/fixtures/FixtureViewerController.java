package com.bolibazz.fixtures;

import com.bolibazz.fixtures.PublicFixtureDtos.PublicFixturesView;
import com.bolibazz.viewer.ViewerCodeGuard;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Public viewer endpoint for fixtures (LLD §B.5), following {@code AuctionViewerController}'s pattern. */
@RestController
@RequestMapping("/api/v1/viewer/{code}")
public class FixtureViewerController {

    private final FixtureViewService service;
    private final ViewerCodeGuard guard;

    public FixtureViewerController(FixtureViewService service, ViewerCodeGuard guard) {
        this.service = service;
        this.guard = guard;
    }

    @GetMapping("/fixtures")
    public ResponseEntity<PublicFixturesView> fixtures(@PathVariable String code, HttpServletRequest request) {
        PublicFixturesView v = guard.run(request, () -> service.fixtures(code));
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(v);
    }
}
