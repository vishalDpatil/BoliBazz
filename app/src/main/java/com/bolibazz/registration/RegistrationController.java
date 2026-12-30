package com.bolibazz.registration;

import com.bolibazz.shared.ApiException;
import com.bolibazz.shared.ClientAddress;
import com.bolibazz.shared.FailureRateLimiter;
import jakarta.servlet.http.HttpServletRequest;
import java.io.IOException;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/**
 * Public registration endpoints (LLD 07 §5). No session, no account: the registration token is the only
 * key, same pattern as the viewer code. Every submission is rate-limited per client address so one phone
 * can't flood the form.
 */
@RestController
@RequestMapping("/api/v1/register")
public class RegistrationController {

    private final ApplicantService applicants;
    private final FailureRateLimiter limiter;
    private final FailureRateLimiter lookupLimiter;

    public RegistrationController(ApplicantService applicants,
                                  @Qualifier("registrationLimiter") FailureRateLimiter limiter,
                                  @Qualifier("viewerCodeLimiter") FailureRateLimiter lookupLimiter) {
        this.applicants = applicants;
        this.limiter = limiter;
        this.lookupLimiter = lookupLimiter;
    }

    @GetMapping("/{token}")
    public ApplicantDtos.RegistrationInfo info(@PathVariable String token, HttpServletRequest request) {
        String client = ClientAddress.of(request);
        if (lookupLimiter.isBlocked(client)) {
            throw new ApiException(HttpStatus.TOO_MANY_REQUESTS, "RATE_LIMITED",
                    "Too many invalid registration links from this device. Wait a minute and try again.");
        }
        try {
            return applicants.registrationInfo(token);
        } catch (ApiException e) {
            if ("REGISTRATION_LINK_INVALID".equals(e.code())) {
                lookupLimiter.recordAttempt(client);
            }
            throw e;
        }
    }

    @GetMapping("/{token}/status")
    public ResponseEntity<ApplicantDtos.RegistrationStatus> status(
            @PathVariable String token,
            @RequestHeader(value = "X-Status-Token", required = false) String rawStatusToken,
            HttpServletRequest request) {
        String client = ClientAddress.of(request);
        if (lookupLimiter.isBlocked(client)) {
            throw new ApiException(HttpStatus.TOO_MANY_REQUESTS, "RATE_LIMITED",
                    "Too many invalid status lookups from this device. Wait a minute and try again.");
        }
        UUID statusToken;
        try {
            if (rawStatusToken == null || rawStatusToken.isBlank()) {
                throw ApplicantService.statusTokenInvalid();
            }
            statusToken = UUID.fromString(rawStatusToken.trim());
        } catch (IllegalArgumentException e) {
            lookupLimiter.recordAttempt(client);
            throw ApplicantService.statusTokenInvalid();
        }
        try {
            ApplicantDtos.RegistrationStatus s = applicants.registrationStatus(token, statusToken);
            return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(s);
        } catch (ApiException e) {
            if ("REGISTRATION_LINK_INVALID".equals(e.code()) || "STATUS_TOKEN_INVALID".equals(e.code())) {
                lookupLimiter.recordAttempt(client);
            }
            throw e;
        }
    }

    @PostMapping(value = "/{token}", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<ApplicantDtos.RegisterResult> submit(@PathVariable String token, @RequestParam String name,
                                                               @RequestParam String phone,
                                                               @RequestParam(defaultValue = "false") boolean declaredBatting,
                                                               @RequestParam(defaultValue = "false") boolean declaredBowling,
                                                               @RequestParam(defaultValue = "SELF") String submittedBy,
                                                               @RequestParam(defaultValue = "38") String jerseySize,
                                                               @RequestParam(value = "photo", required = false) MultipartFile photo,
                                                               HttpServletRequest request) throws IOException {
        String client = ClientAddress.of(request);
        if (limiter.isBlocked(client)) {
            throw new ApiException(HttpStatus.TOO_MANY_REQUESTS, "RATE_LIMITED",
                    "Too many submissions from this device. Wait a minute and try again.");
        }
        limiter.recordAttempt(client);
        byte[] bytes = photo == null || photo.isEmpty() ? null : photo.getBytes();
        ApplicantDtos.RegisterResult result = applicants.register(token, name, phone, declaredBatting, declaredBowling,
                submittedBy, jerseySize, bytes);
        return ResponseEntity.status(HttpStatus.CREATED).body(result);
    }
}
