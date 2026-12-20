package com.bolibazz.viewer;

import com.bolibazz.shared.ApiException;
import com.bolibazz.shared.ClientAddress;
import com.bolibazz.shared.FailureRateLimiter;
import jakarta.servlet.http.HttpServletRequest;
import java.util.UUID;
import java.util.function.Supplier;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

/**
 * Centralizes per-client rate limiting for failed viewer-code lookups.
 * Only wrong codes are limited; valid codes are always served so spectators sharing venue Wi-Fi aren't blocked.
 */
@Component
public class ViewerCodeGuard {

    private final ViewerService viewerService;
    private final FailureRateLimiter limiter;

    public ViewerCodeGuard(ViewerService viewerService, @Qualifier("viewerCodeLimiter") FailureRateLimiter limiter) {
        this.viewerService = viewerService;
        this.limiter = limiter;
    }

    public UUID resolve(String code, HttpServletRequest request) {
        return run(request, () -> viewerService.resolve(code).tournamentId());
    }

    public <T> T run(HttpServletRequest request, Supplier<T> action) {
        String client = ClientAddress.of(request);
        try {
            return action.get();
        } catch (ApiException e) {
            if ("VIEWER_CODE_INVALID".equals(e.code())) {
                if (limiter.isBlocked(client)) {
                    throw new ApiException(HttpStatus.TOO_MANY_REQUESTS, "RATE_LIMITED",
                            "Too many wrong codes from this device. Wait a minute and try again.");
                }
                limiter.recordAttempt(client);
            }
            throw e;
        }
    }
}
