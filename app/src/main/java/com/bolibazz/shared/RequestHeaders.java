package com.bolibazz.shared;

import java.util.UUID;
import org.springframework.http.HttpStatus;

/** Shared HTTP header parsers for optimistic concurrency ({@code If-Match}) and idempotency ({@code Idempotency-Key}). */
public final class RequestHeaders {

    private RequestHeaders() {
    }

    public static int parseVersion(String ifMatch) {
        String v = ifMatch.trim();
        if (v.startsWith("W/")) {
            v = v.substring(2);
        }
        v = v.replace("\"", "");
        try {
            return Integer.parseInt(v);
        } catch (NumberFormatException e) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VERSION_INVALID",
                    "The If-Match header must be a version number.");
        }
    }

    public static UUID parseIdempotencyKey(String key) {
        try {
            return UUID.fromString(key.trim());
        } catch (IllegalArgumentException e) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "IDEMPOTENCY_KEY_INVALID",
                    "The Idempotency-Key must be a UUID.");
        }
    }
}
