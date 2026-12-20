package com.bolibazz.shared;

import com.bolibazz.tournament.ImageRepository;
import java.time.Duration;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;

/** Shared response builder for stored images (team logos and applicant photos). */
public final class ImageResponses {

    private ImageResponses() {
    }

    public static ResponseEntity<byte[]> privateCached(ImageRepository.Image img) {
        return of(img, CacheControl.maxAge(Duration.ofDays(1)).cachePrivate());
    }

    public static ResponseEntity<byte[]> of(ImageRepository.Image img, CacheControl cache) {
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(img.mime()))
                .cacheControl(cache)
                .header("X-Content-Type-Options", "nosniff")
                .body(img.content());
    }
}
