package com.bolibazz.auction;

import com.bolibazz.auction.TournamentOwnerService.OwnerView;
import com.bolibazz.identity.SessionUser;
import com.bolibazz.shared.ImageResponses;
import com.bolibazz.viewer.ViewerCodeGuard;
import jakarta.servlet.http.HttpServletRequest;
import java.io.IOException;
import java.time.Duration;
import java.util.List;
import java.util.UUID;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

@RestController
public class TournamentOwnerController {

    private final TournamentOwnerService service;
    private final ViewerCodeGuard guard;

    public TournamentOwnerController(TournamentOwnerService service, ViewerCodeGuard guard) {
        this.service = service;
        this.guard = guard;
    }

    @GetMapping("/api/v1/tournaments/{tid}/owners")
    public List<OwnerView> list(@AuthenticationPrincipal SessionUser user, @PathVariable UUID tid) {
        return service.list(user, tid);
    }

    @PostMapping(value = "/api/v1/tournaments/{tid}/owners", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    public OwnerView createMultipart(@AuthenticationPrincipal SessionUser user, @PathVariable UUID tid,
                                     @RequestParam("name") String name,
                                     @RequestParam(value = "photo", required = false) MultipartFile photo) throws IOException {
        byte[] bytes = (photo == null || photo.isEmpty()) ? null : photo.getBytes();
        return service.create(user, tid, name, bytes);
    }

    @PutMapping(value = "/api/v1/tournaments/{tid}/owners/{ownerId}/photo", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public OwnerView setPhoto(@AuthenticationPrincipal SessionUser user, @PathVariable UUID tid, @PathVariable UUID ownerId,
                              @RequestParam("file") MultipartFile file) throws IOException {
        return service.setPhoto(user, tid, ownerId, file.getBytes());
    }

    @DeleteMapping("/api/v1/tournaments/{tid}/owners/{ownerId}/photo")
    public OwnerView removePhoto(@AuthenticationPrincipal SessionUser user, @PathVariable UUID tid, @PathVariable UUID ownerId) {
        return service.removePhoto(user, tid, ownerId);
    }

    @DeleteMapping("/api/v1/tournaments/{tid}/owners/{ownerId}")
    public ResponseEntity<Void> delete(@AuthenticationPrincipal SessionUser user, @PathVariable UUID tid, @PathVariable UUID ownerId) {
        service.delete(user, tid, ownerId);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/api/v1/tournaments/{tid}/owners/{ownerId}/photo")
    public ResponseEntity<byte[]> photo(@AuthenticationPrincipal SessionUser user, @PathVariable UUID tid, @PathVariable UUID ownerId) {
        return ImageResponses.privateCached(service.photo(user, tid, ownerId));
    }

    @GetMapping("/api/v1/viewer/{code}/owners/{ownerId}/photo")
    public ResponseEntity<byte[]> publicPhoto(@PathVariable String code, @PathVariable UUID ownerId, HttpServletRequest request) {
        return ImageResponses.of(guard.run(request, () -> service.publicPhoto(code, ownerId)),
                CacheControl.maxAge(Duration.ofDays(1)).cachePublic());
    }
}
