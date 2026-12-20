# Backend source: package com.bolibazz.shared

Part of the BoliBazz full-source export. Each file below is exact. Recreate with `python docs/rebuild/restore_from_docs.py <folder>` or copy by hand.

| File | Lines |
|---|---|
| `app/src/main/java/com/bolibazz/shared/ApiException.java` | 51 |
| `app/src/main/java/com/bolibazz/shared/AppConfig.java` | 40 |
| `app/src/main/java/com/bolibazz/shared/Audit.java` | 40 |
| `app/src/main/java/com/bolibazz/shared/ClientAddress.java` | 17 |
| `app/src/main/java/com/bolibazz/shared/FailureRateLimiter.java` | 45 |
| `app/src/main/java/com/bolibazz/shared/Ids.java` | 28 |
| `app/src/main/java/com/bolibazz/shared/ImageResponses.java` | 26 |
| `app/src/main/java/com/bolibazz/shared/ProblemHandler.java` | 87 |
| `app/src/main/java/com/bolibazz/shared/ProblemWriter.java` | 35 |
| `app/src/main/java/com/bolibazz/shared/Problems.java` | 31 |
| `app/src/main/java/com/bolibazz/shared/RequestHeaders.java` | 34 |
| `app/src/main/java/com/bolibazz/shared/SecurityConfig.java` | 59 |
| `app/src/main/java/com/bolibazz/shared/SpaController.java` | 14 |
| `app/src/main/java/com/bolibazz/shared/Violation.java` | 11 |

<!-- FILE: app/src/main/java/com/bolibazz/shared/ApiException.java -->
### `app/src/main/java/com/bolibazz/shared/ApiException.java`
```java
package com.bolibazz.shared;

import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;

/** A refused request. Rendered as RFC 9457 Problem Details by {@link ProblemHandler}. */
public class ApiException extends RuntimeException {

    private final HttpStatus status;
    private final String code;
    private final List<Violation> violations;
    private final Map<String, Object> extra;

    public ApiException(HttpStatus status, String code, String message) {
        this(status, code, message, List.of(), Map.of());
    }

    public ApiException(HttpStatus status, String code, String message, List<Violation> violations,
                        Map<String, Object> extra) {
        super(message);
        this.status = status;
        this.code = code;
        this.violations = violations;
        this.extra = extra;
    }

    public static ApiException notFound(String code, String message) {
        return new ApiException(HttpStatus.NOT_FOUND, code, message);
    }

    public static ApiException unprocessable(String code, String message) {
        return new ApiException(HttpStatus.UNPROCESSABLE_CONTENT, code, message);
    }

    public HttpStatus status() {
        return status;
    }

    public String code() {
        return code;
    }

    public List<Violation> violations() {
        return violations;
    }

    public Map<String, Object> extra() {
        return extra;
    }
}
```

<!-- FILE: app/src/main/java/com/bolibazz/shared/AppConfig.java -->
### `app/src/main/java/com/bolibazz/shared/AppConfig.java`
```java
package com.bolibazz.shared;

import java.time.Clock;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

@Configuration
public class AppConfig {

    @Bean
    Clock clock() {
        return Clock.systemUTC();
    }

    @Bean
    PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    /** Failed viewer-code lookups per client address per minute (brute-force protection). */
    @Bean
    FailureRateLimiter viewerCodeLimiter(@Value("${bolibazz.viewer.max-failures-per-minute:20}") int limit, Clock clock) {
        return new FailureRateLimiter(limit, 60_000, clock);
    }

    /** Sign-in attempts per client address per minute (LLD §2). */
    @Bean
    FailureRateLimiter signInLimiter(@Value("${bolibazz.auth.max-sign-ins-per-minute:20}") int limit, Clock clock) {
        return new FailureRateLimiter(limit, 60_000, clock);
    }

    /** Public registration submissions per client address per minute (module 2 LLD §5: so one phone can't flood). */
    @Bean
    FailureRateLimiter registrationLimiter(@Value("${bolibazz.registration.max-submissions-per-minute:5}") int limit, Clock clock) {
        return new FailureRateLimiter(limit, 60_000, clock);
    }
}
```

<!-- FILE: app/src/main/java/com/bolibazz/shared/Audit.java -->
### `app/src/main/java/com/bolibazz/shared/Audit.java`
```java
package com.bolibazz.shared;

import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

/** Append-only audit trail. Runs inside the caller's transaction, so a failed change leaves no record. */
@Component
public class Audit {

    public enum Actor { ADMIN, ORGANIZER, SCORER, SYSTEM }

    private final JdbcClient jdbc;
    private final JsonMapper json;

    public Audit(JdbcClient jdbc, JsonMapper json) {
        this.jdbc = jdbc;
        this.json = json;
    }

    public void record(UUID tournamentId, Actor actorType, UUID actorId, String action, String entity,
                       UUID entityId, Object before, Object after) {
        jdbc.sql("""
                INSERT INTO audit_log (id, tournament_id, actor_type, actor_id, action, entity, entity_id, before, after)
                VALUES (:id, :tid, :actorType, :actorId, :action, :entity, :entityId,
                        CAST(:before AS jsonb), CAST(:after AS jsonb))
                """)
                .param("id", Ids.newId())
                .param("tid", tournamentId)
                .param("actorType", actorType.name())
                .param("actorId", actorId)
                .param("action", action)
                .param("entity", entity)
                .param("entityId", entityId)
                .param("before", before == null ? null : json.writeValueAsString(before))
                .param("after", after == null ? null : json.writeValueAsString(after))
                .update();
    }
}
```

<!-- FILE: app/src/main/java/com/bolibazz/shared/ClientAddress.java -->
### `app/src/main/java/com/bolibazz/shared/ClientAddress.java`
```java
package com.bolibazz.shared;

import jakarta.servlet.http.HttpServletRequest;

/**
 * The client's address for rate limiting. Uses the servlet remote address only; behind Caddy this becomes the
 * real client address once `server.forward-headers-strategy=native` is set for the trusted proxy (module 7).
 */
public final class ClientAddress {

    private ClientAddress() {
    }

    public static String of(HttpServletRequest request) {
        return request.getRemoteAddr();
    }
}
```

<!-- FILE: app/src/main/java/com/bolibazz/shared/FailureRateLimiter.java -->
### `app/src/main/java/com/bolibazz/shared/FailureRateLimiter.java`
```java
package com.bolibazz.shared;

import java.time.Clock;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Small in-memory fixed-window limiter keyed by client address. Enough for one server (C-52);
 * it resets on restart, which is acceptable for brute-force protection of codes and sign-ins.
 */
public class FailureRateLimiter {

    private record Window(long startMillis, int count) {
    }

    private final int limit;
    private final long windowMillis;
    private final Clock clock;
    private final ConcurrentHashMap<String, Window> windows = new ConcurrentHashMap<>();

    public FailureRateLimiter(int limit, long windowMillis, Clock clock) {
        this.limit = limit;
        this.windowMillis = windowMillis;
        this.clock = clock;
    }

    /** True if this key has already used up its attempts in the current window. */
    public boolean isBlocked(String key) {
        Window w = windows.get(key);
        long now = clock.millis();
        return w != null && now - w.startMillis() < windowMillis && w.count() >= limit;
    }

    public void recordAttempt(String key) {
        long now = clock.millis();
        windows.compute(key, (k, w) -> (w == null || now - w.startMillis() >= windowMillis)
                ? new Window(now, 1) : new Window(w.startMillis(), w.count() + 1));
        if (windows.size() > 50_000) {
            windows.entrySet().removeIf(e -> now - e.getValue().startMillis() >= windowMillis);
        }
    }

    public void reset() {
        windows.clear();
    }
}
```

<!-- FILE: app/src/main/java/com/bolibazz/shared/Ids.java -->
### `app/src/main/java/com/bolibazz/shared/Ids.java`
```java
package com.bolibazz.shared;

import java.security.SecureRandom;
import java.util.UUID;

/** UUID version 7 (time-ordered, RFC 9562): IDs can't be guessed or counted, and index well. */
public final class Ids {

    private static final SecureRandom RANDOM = new SecureRandom();

    private Ids() {
    }

    public static UUID newId() {
        long millis = System.currentTimeMillis();
        byte[] rnd = new byte[10];
        RANDOM.nextBytes(rnd);
        long msb = (millis & 0xFFFFFFFFFFFFL) << 16;
        msb |= 0x7000L;                                   // version 7
        msb |= ((rnd[0] & 0x0FL) << 8) | (rnd[1] & 0xFFL); // 12 random bits
        long lsb = 0;
        for (int i = 2; i < 10; i++) {
            lsb = (lsb << 8) | (rnd[i] & 0xFFL);
        }
        lsb = (lsb & 0x3FFFFFFFFFFFFFFFL) | 0x8000000000000000L; // IETF variant
        return new UUID(msb, lsb);
    }
}
```

<!-- FILE: app/src/main/java/com/bolibazz/shared/ImageResponses.java -->
### `app/src/main/java/com/bolibazz/shared/ImageResponses.java`
```java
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
```

<!-- FILE: app/src/main/java/com/bolibazz/shared/ProblemHandler.java -->
### `app/src/main/java/com/bolibazz/shared/ProblemHandler.java`
```java
package com.bolibazz.shared;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MissingRequestHeaderException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

@RestControllerAdvice
public class ProblemHandler {

    private static final Logger log = LoggerFactory.getLogger(ProblemHandler.class);

    @ExceptionHandler(ApiException.class)
    ResponseEntity<ProblemDetail> api(ApiException e) {
        return respond(Problems.of(e.status(), e.code(), e.getMessage(), e.violations(), e.extra()));
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    ResponseEntity<ProblemDetail> unreadable(HttpMessageNotReadableException e) {
        return respond(Problems.of(HttpStatus.BAD_REQUEST, "BAD_REQUEST",
                "The request couldn't be read. Check the values and try again."));
    }

    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    ResponseEntity<ProblemDetail> badPath(MethodArgumentTypeMismatchException e) {
        // A malformed ID is treated exactly like an unknown one, so nothing is revealed.
        return respond(Problems.of(HttpStatus.NOT_FOUND, "NOT_FOUND", "Not found."));
    }

    @ExceptionHandler(MissingRequestHeaderException.class)
    ResponseEntity<ProblemDetail> missingHeader(MissingRequestHeaderException e) {
        String name = e.getHeaderName();
        if ("If-Match".equalsIgnoreCase(name)) {
            return respond(Problems.of(HttpStatus.PRECONDITION_REQUIRED, "VERSION_REQUIRED",
                    "Send the version you are editing in the If-Match header."));
        }
        if ("Idempotency-Key".equalsIgnoreCase(name)) {
            return respond(Problems.of(HttpStatus.BAD_REQUEST, "IDEMPOTENCY_KEY_REQUIRED",
                    "Send an Idempotency-Key header (a new UUID) with this request."));
        }
        return respond(Problems.of(HttpStatus.BAD_REQUEST, "BAD_REQUEST", "Missing header " + name + "."));
    }

    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    ResponseEntity<ProblemDetail> method(HttpRequestMethodNotSupportedException e) {
        return respond(Problems.of(HttpStatus.METHOD_NOT_ALLOWED, "METHOD_NOT_ALLOWED", "That action isn't allowed here."));
    }

    @ExceptionHandler(NoResourceFoundException.class)
    ResponseEntity<ProblemDetail> noResource(NoResourceFoundException e) {
        return respond(Problems.of(HttpStatus.NOT_FOUND, "NOT_FOUND", "Not found."));
    }

    /** Two requests raced past the same uniqueness check (e.g. two tabs creating "Diwali Cup"); the database caught it. */
    @ExceptionHandler(org.springframework.dao.DuplicateKeyException.class)
    ResponseEntity<ProblemDetail> duplicate(org.springframework.dao.DuplicateKeyException e) {
        return respond(Problems.of(HttpStatus.CONFLICT, "CONFLICT",
                "That was just changed somewhere else. Reload and try again."));
    }

    /** Larger than the upload limit: same message as LogoImages, instead of a generic error. */
    @ExceptionHandler(org.springframework.web.multipart.MaxUploadSizeExceededException.class)
    ResponseEntity<ProblemDetail> tooBig(org.springframework.web.multipart.MaxUploadSizeExceededException e) {
        return respond(Problems.of(HttpStatus.UNPROCESSABLE_CONTENT, "LOGO_TOO_BIG",
                "The image is bigger than 5 MB. Choose a smaller one."));
    }

    @ExceptionHandler(Exception.class)
    ResponseEntity<ProblemDetail> unexpected(Exception e) {
        log.error("Unexpected error", e);
        return respond(Problems.of(HttpStatus.INTERNAL_SERVER_ERROR, "INTERNAL_ERROR",
                "Something went wrong on our side. Please try again."));
    }

    private static ResponseEntity<ProblemDetail> respond(ProblemDetail pd) {
        return ResponseEntity.status(pd.getStatus()).contentType(MediaType.APPLICATION_PROBLEM_JSON).body(pd);
    }
}
```

<!-- FILE: app/src/main/java/com/bolibazz/shared/ProblemWriter.java -->
### `app/src/main/java/com/bolibazz/shared/ProblemWriter.java`
```java
package com.bolibazz.shared;

import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

/** Writes the standard Problem Details body from servlet filters (outside Spring MVC). */
@Component
public class ProblemWriter {

    private final JsonMapper json;

    public ProblemWriter(JsonMapper json) {
        this.json = json;
    }

    public void write(HttpServletResponse response, int status, String code, String detail) throws IOException {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("type", "https://bolibazz.app/problems/" + code.toLowerCase().replace('_', '-'));
        body.put("title", code.replace('_', ' '));
        body.put("status", status);
        body.put("detail", detail);
        body.put("code", code);
        body.put("violations", List.of());
        response.setStatus(status);
        response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
        response.setCharacterEncoding("UTF-8");
        response.getWriter().write(json.writeValueAsString(body));
    }
}
```

<!-- FILE: app/src/main/java/com/bolibazz/shared/Problems.java -->
### `app/src/main/java/com/bolibazz/shared/Problems.java`
```java
package com.bolibazz.shared;

import java.net.URI;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;

/** Builds the one error shape used everywhere: { type, title, status, code, detail, violations }. */
public final class Problems {

    private Problems() {
    }

    public static ProblemDetail of(HttpStatusCode status, String code, String detail, List<Violation> violations,
                                   Map<String, Object> extra) {
        ProblemDetail pd = ProblemDetail.forStatusAndDetail(status, detail);
        pd.setType(URI.create("https://bolibazz.app/problems/" + code.toLowerCase().replace('_', '-')));
        pd.setTitle(code.replace('_', ' '));
        pd.setProperty("code", code);
        pd.setProperty("violations", violations == null ? List.of() : violations);
        if (extra != null) {
            extra.forEach(pd::setProperty);
        }
        return pd;
    }

    public static ProblemDetail of(HttpStatusCode status, String code, String detail) {
        return of(status, code, detail, List.of(), Map.of());
    }
}
```

<!-- FILE: app/src/main/java/com/bolibazz/shared/RequestHeaders.java -->
### `app/src/main/java/com/bolibazz/shared/RequestHeaders.java`
```java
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
```

<!-- FILE: app/src/main/java/com/bolibazz/shared/SecurityConfig.java -->
### `app/src/main/java/com/bolibazz/shared/SecurityConfig.java`
```java
package com.bolibazz.shared;

import com.bolibazz.identity.AccountStateFilter;
import com.bolibazz.identity.UserRepository;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.access.intercept.AuthorizationFilter;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.security.web.csrf.CsrfException;

@Configuration
public class SecurityConfig {

    @Bean
    SecurityContextRepository securityContextRepository() {
        return new HttpSessionSecurityContextRepository();
    }

    @Bean
    SecurityFilterChain securityFilterChain(HttpSecurity http, SecurityContextRepository contexts,
                                            ProblemWriter problems, UserRepository users,
                                            com.bolibazz.tournament.ScorerRepository scorers) throws Exception {
        http
                // Cookie-to-header CSRF: XSRF-TOKEN cookie -> X-XSRF-TOKEN header (LLD §2).
                // Viewer and registration endpoints are public and use no session, so they need no CSRF token.
                .csrf(c -> c.spa().ignoringRequestMatchers("/api/v1/viewer/**", "/api/v1/register/**"))
                .securityContext(s -> s.securityContextRepository(contexts))
                .authorizeHttpRequests(a -> a
                        .requestMatchers("/api/v1/auth/login", "/api/v1/auth/scorer/login", "/api/v1/auth/me",
                                "/api/v1/viewer/**", "/api/v1/register/**").permitAll()
                        .requestMatchers("/api/v1/admin/**").hasRole("ADMIN")
                        .requestMatchers("/api/v1/tournaments/**", "/api/v1/templates/**").hasRole("ORGANIZER")
                        .requestMatchers("/api/v1/scorer/**").hasRole("SCORER")
                        .requestMatchers("/api/**").authenticated()
                        .anyRequest().permitAll())
                .exceptionHandling(e -> e
                        .authenticationEntryPoint((req, res, ex) ->
                                problems.write(res, 401, "UNAUTHENTICATED", "Please sign in."))
                        .accessDeniedHandler((req, res, ex) -> {
                            if (ex instanceof CsrfException) {
                                problems.write(res, 403, "CSRF_INVALID",
                                        "Your page is out of date. Reload and try again.");
                            } else {
                                problems.write(res, 403, "FORBIDDEN", "You don't have access to this.");
                            }
                        }))
                .formLogin(f -> f.disable())
                .httpBasic(b -> b.disable())
                .logout(l -> l.disable())
                .requestCache(r -> r.disable())
                .headers(h -> h.referrerPolicy(r -> r.policy(
                        org.springframework.security.web.header.writers.ReferrerPolicyHeaderWriter.ReferrerPolicy.NO_REFERRER)))
                .addFilterAfter(new AccountStateFilter(users, scorers, problems), AuthorizationFilter.class);
        return http.build();
    }
}
```

<!-- FILE: app/src/main/java/com/bolibazz/shared/SpaController.java -->
### `app/src/main/java/com/bolibazz/shared/SpaController.java`
```java
package com.bolibazz.shared;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

/** Serves the React app for its client-side routes (e.g. /t/{id}/setup, /v/{code}). API paths are excluded. */
@Controller
public class SpaController {

    @GetMapping({"/", "/{first:(?!api$|v3$|swagger-ui$|assets$|icons$)[^.]*}", "/{first:(?!api$|v3$|swagger-ui$|assets$|icons$)[^.]*}/**"})
    public String index() {
        return "forward:/index.html";
    }
}
```

<!-- FILE: app/src/main/java/com/bolibazz/shared/Violation.java -->
### `app/src/main/java/com/bolibazz/shared/Violation.java`
```java
package com.bolibazz.shared;

import java.util.Map;

/** One rule problem, tied to a field. {@code message} is the plain-English text shown on screen. */
public record Violation(String field, String code, String message, Map<String, Object> params) {

    public static Violation of(String field, String code, String message) {
        return new Violation(field, code, message, Map.of());
    }
}
```
