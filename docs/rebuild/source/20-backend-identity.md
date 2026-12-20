# Backend source: package com.bolibazz.identity

Part of the BoliBazz full-source export. Each file below is exact. Recreate with `python docs/rebuild/restore_from_docs.py <folder>` or copy by hand.

| File | Lines |
|---|---|
| `app/src/main/java/com/bolibazz/identity/AccountStateFilter.java` | 79 |
| `app/src/main/java/com/bolibazz/identity/AdminBootstrap.java` | 38 |
| `app/src/main/java/com/bolibazz/identity/AdminController.java` | 59 |
| `app/src/main/java/com/bolibazz/identity/AuthController.java` | 171 |
| `app/src/main/java/com/bolibazz/identity/AuthService.java` | 144 |
| `app/src/main/java/com/bolibazz/identity/PasswordCheck.java` | 83 |
| `app/src/main/java/com/bolibazz/identity/Passwords.java` | 54 |
| `app/src/main/java/com/bolibazz/identity/ScorerUser.java` | 19 |
| `app/src/main/java/com/bolibazz/identity/SessionUser.java` | 19 |
| `app/src/main/java/com/bolibazz/identity/UserAccount.java` | 9 |
| `app/src/main/java/com/bolibazz/identity/UserRepository.java` | 104 |

<!-- FILE: app/src/main/java/com/bolibazz/identity/AccountStateFilter.java -->
### `app/src/main/java/com/bolibazz/identity/AccountStateFilter.java`
```java
package com.bolibazz.identity;

import com.bolibazz.shared.ProblemWriter;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import java.io.IOException;
import com.bolibazz.tournament.ScorerRepository;
import java.util.Set;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Re-checks the signed-in account against the database on every API request:
 * a password reset, password change or disable (credential_version bump) ends old sessions at once (AC-ACC-10),
 * and a temporary password blocks everything except changing it (403 PASSWORD_CHANGE_REQUIRED).
 */
public class AccountStateFilter extends OncePerRequestFilter {

    private static final Set<String> ALLOWED_WHILE_PASSWORD_CHANGE = Set.of(
            "/api/v1/auth/me", "/api/v1/auth/change-password", "/api/v1/auth/logout");

    private record AccountState(String status, int credentialVersion, boolean mustChangePassword) {
    }

    private final UserRepository users;
    private final ScorerRepository scorers;
    private final ProblemWriter problems;

    public AccountStateFilter(UserRepository users, ScorerRepository scorers, ProblemWriter problems) {
        this.users = users;
        this.scorers = scorers;
        this.problems = problems;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String path = request.getRequestURI();
        return !path.startsWith("/api/") || path.startsWith("/api/v1/viewer/") || path.equals("/api/v1/auth/login")
                || path.equals("/api/v1/auth/scorer/login");
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        Object principal = auth == null ? null : auth.getPrincipal();
        AccountState state = null;
        if (principal instanceof SessionUser su) {
            state = users.findById(su.id()).map(a -> new AccountState(a.status(), a.credentialVersion(), a.mustChangePassword()))
                    .orElse(null);
            state = state == null || state.credentialVersion() != su.credentialVersion() ? null : state;
        } else if (principal instanceof ScorerUser sc) {
            state = scorers.findById(sc.id()).map(a -> new AccountState(a.status(), a.credentialVersion(), a.mustChangePassword()))
                    .orElse(null);
            state = state == null || state.credentialVersion() != sc.credentialVersion() ? null : state;
        } else {
            chain.doFilter(request, response);
            return;
        }
        if (state == null || !"ACTIVE".equals(state.status())) {
            HttpSession session = request.getSession(false);
            if (session != null) {
                session.invalidate();
            }
            SecurityContextHolder.clearContext();
            problems.write(response, 401, "SESSION_ENDED", "Your session has ended. Please sign in again.");
            return;
        }
        if (state.mustChangePassword() && !ALLOWED_WHILE_PASSWORD_CHANGE.contains(request.getRequestURI())) {
            problems.write(response, 403, "PASSWORD_CHANGE_REQUIRED", "Set a new password to continue.");
            return;
        }
        chain.doFilter(request, response);
    }
}
```

<!-- FILE: app/src/main/java/com/bolibazz/identity/AdminBootstrap.java -->
### `app/src/main/java/com/bolibazz/identity/AdminBootstrap.java`
```java
package com.bolibazz.identity;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

/** Creates the platform admin on first start from BOLIBAZZ_ADMIN_USERNAME / BOLIBAZZ_ADMIN_INITIAL_PASSWORD. */
@Component
public class AdminBootstrap implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(AdminBootstrap.class);

    private final AuthService auth;
    private final String username;
    private final String initialPassword;

    public AdminBootstrap(AuthService auth,
                          @Value("${BOLIBAZZ_ADMIN_USERNAME:}") String username,
                          @Value("${BOLIBAZZ_ADMIN_INITIAL_PASSWORD:}") String initialPassword) {
        this.auth = auth;
        this.username = username;
        this.initialPassword = initialPassword;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (username.isBlank() || initialPassword.isBlank()) {
            log.info("No BOLIBAZZ_ADMIN_USERNAME / BOLIBAZZ_ADMIN_INITIAL_PASSWORD set; skipping platform admin bootstrap.");
            return;
        }
        if (auth.bootstrapAdmin(username, initialPassword)) {
            log.info("Created platform admin '{}'. Sign in and set a new password.", username);
        }
    }
}
```

<!-- FILE: app/src/main/java/com/bolibazz/identity/AdminController.java -->
### `app/src/main/java/com/bolibazz/identity/AdminController.java`
```java
package com.bolibazz.identity;

import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Platform admin only (enforced in SecurityConfig): invite-only organizer accounts (C-51). */
@RestController
@RequestMapping("/api/v1/admin/organizers")
public class AdminController {

    public record CreateOrganizerRequest(String username, String displayName, String phone) {
    }

    private final AuthService auth;
    private final UserRepository users;

    public AdminController(AuthService auth, UserRepository users) {
        this.auth = auth;
        this.users = users;
    }

    @GetMapping
    public List<UserRepository.OrganizerRow> list() {
        return users.listOrganizers();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public AuthService.CreatedAccount create(@AuthenticationPrincipal SessionUser admin,
                                             @RequestBody CreateOrganizerRequest body) {
        return auth.createOrganizer(admin.id(), body.username(), body.displayName(), body.phone());
    }

    @PostMapping("/{id}/disable")
    public org.springframework.http.ResponseEntity<Void> disable(@AuthenticationPrincipal SessionUser admin, @PathVariable UUID id) {
        auth.setOrganizerStatus(admin.id(), id, false);
        return org.springframework.http.ResponseEntity.noContent().build();
    }

    @PostMapping("/{id}/enable")
    public org.springframework.http.ResponseEntity<Void> enable(@AuthenticationPrincipal SessionUser admin, @PathVariable UUID id) {
        auth.setOrganizerStatus(admin.id(), id, true);
        return org.springframework.http.ResponseEntity.noContent().build();
    }

    @PostMapping("/{id}/reset-password")
    public AuthService.CreatedAccount reset(@AuthenticationPrincipal SessionUser admin, @PathVariable UUID id) {
        return auth.resetPassword(admin.id(), id);
    }
}
```

<!-- FILE: app/src/main/java/com/bolibazz/identity/AuthController.java -->
### `app/src/main/java/com/bolibazz/identity/AuthController.java`
```java
package com.bolibazz.identity;

import com.bolibazz.shared.ApiException;
import com.bolibazz.shared.ClientAddress;
import com.bolibazz.shared.FailureRateLimiter;
import com.bolibazz.tournament.ScorerRepository;
import com.bolibazz.tournament.ScorerService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/auth")
public class AuthController {

    public record LoginRequest(String username, String password) {
    }

    public record ChangePasswordRequest(String currentPassword, String newPassword) {
    }

    /** {@code tournamentId} is set only for a scorer, whose login belongs to one tournament. */
    public record Me(UUID id, String username, String displayName, List<String> roles, boolean mustChangePassword,
                     UUID tournamentId) {
    }

    public record ScorerLoginResponse(UUID tournamentId, String tournamentName, boolean mustChangePassword) {
    }

    public record LoginResponse(Me user, boolean mustChangePassword) {
    }

    private final AuthService auth;
    private final UserRepository users;
    private final SecurityContextRepository contexts;
    private final FailureRateLimiter signInLimiter;
    private final ScorerService scorers;
    private final ScorerRepository scorerRows;

    public AuthController(AuthService auth, UserRepository users, SecurityContextRepository contexts,
                          @Qualifier("signInLimiter") FailureRateLimiter signInLimiter, ScorerService scorers,
                          ScorerRepository scorerRows) {
        this.auth = auth;
        this.users = users;
        this.contexts = contexts;
        this.signInLimiter = signInLimiter;
        this.scorers = scorers;
        this.scorerRows = scorerRows;
    }

    @PostMapping("/login")
    public LoginResponse login(@RequestBody LoginRequest body, HttpServletRequest request, HttpServletResponse response) {
        limitSignIns(request);
        UserAccount account = auth.authenticate(body.username(), body.password(), ClientAddress.of(request));
        SessionUser user = new SessionUser(account.id(), account.username(), account.platformAdmin(), account.credentialVersion());
        signIn(user, roles(user), request, response, true);
        Me me = toMe(account);
        return new LoginResponse(me, me.mustChangePassword());
    }

    /** Scorer sign-in: the session is limited to that one tournament (BR-ACC-03). */
    @PostMapping("/scorer/login")
    public ScorerLoginResponse scorerLogin(@RequestBody LoginRequest body, HttpServletRequest request,
                                           HttpServletResponse response) {
        limitSignIns(request);
        ScorerService.ScorerSignIn s = scorers.authenticate(body.username(), body.password(), ClientAddress.of(request));
        ScorerUser scorer = new ScorerUser(s.scorer().id(), s.scorer().tournamentId(), s.scorer().username(),
                s.scorer().credentialVersion());
        signIn(scorer, List.of(new SimpleGrantedAuthority("ROLE_SCORER")), request, response, true);
        return new ScorerLoginResponse(scorer.tournamentId(), s.tournamentName(), s.scorer().mustChangePassword());
    }

    private void limitSignIns(HttpServletRequest request) {
        String client = ClientAddress.of(request);
        if (signInLimiter.isBlocked(client)) {
            throw new ApiException(HttpStatus.TOO_MANY_REQUESTS, "RATE_LIMITED",
                    "Too many sign-in attempts from this device. Wait a minute and try again.");
        }
        signInLimiter.recordAttempt(client);
    }

    @PostMapping("/logout")
    public ResponseEntity<Void> logout(HttpServletRequest request) {
        HttpSession session = request.getSession(false);
        if (session != null) {
            session.invalidate();
        }
        SecurityContextHolder.clearContext();
        return ResponseEntity.noContent().build();
    }

    /** Current account. Also makes sure the XSRF-TOKEN cookie is issued, even before sign-in. */
    @GetMapping("/me")
    public Me me(@AuthenticationPrincipal Object principal, HttpServletRequest request) {
        ((CsrfToken) request.getAttribute(CsrfToken.class.getName())).getToken();
        if (principal instanceof ScorerUser sc) {
            return scorerRows.findById(sc.id())
                    .map(row -> new Me(row.id(), row.username(), "Scorer · " + scorers.tournamentName(row.tournamentId()),
                            List.of("SCORER"), row.mustChangePassword(), row.tournamentId()))
                    .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "UNAUTHENTICATED", "Please sign in."));
        }
        if (!(principal instanceof SessionUser user)) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "UNAUTHENTICATED", "Please sign in.");
        }
        return users.findById(user.id()).map(AuthController::toMe)
                .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "UNAUTHENTICATED", "Please sign in."));
    }

    @PostMapping("/change-password")
    public ResponseEntity<Void> changePassword(@AuthenticationPrincipal Object principal,
                                               @RequestBody ChangePasswordRequest body,
                                               HttpServletRequest request, HttpServletResponse response) {
        // Keep this session; every other session of the account now fails the credential-version check.
        if (principal instanceof ScorerUser sc) {
            int v = scorers.changePassword(sc.id(), body.currentPassword(), body.newPassword());
            signIn(new ScorerUser(sc.id(), sc.tournamentId(), sc.username(), v),
                    List.of(new SimpleGrantedAuthority("ROLE_SCORER")), request, response, false);
        } else if (principal instanceof SessionUser user) {
            int v = auth.changePassword(user.id(), body.currentPassword(), body.newPassword());
            SessionUser updated = new SessionUser(user.id(), user.username(), user.platformAdmin(), v);
            signIn(updated, roles(updated), request, response, false);
        } else {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "UNAUTHENTICATED", "Please sign in.");
        }
        return ResponseEntity.noContent().build();
    }

    private static List<SimpleGrantedAuthority> roles(SessionUser user) {
        List<SimpleGrantedAuthority> roles = new ArrayList<>();
        roles.add(new SimpleGrantedAuthority("ROLE_ORGANIZER"));
        if (user.platformAdmin()) {
            roles.add(new SimpleGrantedAuthority("ROLE_ADMIN"));
        }
        return roles;
    }

    private void signIn(Object user, List<SimpleGrantedAuthority> roles, HttpServletRequest request,
                        HttpServletResponse response, boolean newSessionId) {
        if (newSessionId) {
            request.getSession(true);
            request.changeSessionId(); // prevents session fixation
        }
        SecurityContext context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(UsernamePasswordAuthenticationToken.authenticated(user, null, roles));
        SecurityContextHolder.setContext(context);
        contexts.saveContext(context, request, response);
    }

    static Me toMe(UserAccount a) {
        List<String> roles = a.platformAdmin() ? List.of("ORGANIZER", "PLATFORM_ADMIN") : List.of("ORGANIZER");
        return new Me(a.id(), a.username(), a.displayName(), roles, a.mustChangePassword(), null);
    }
}
```

<!-- FILE: app/src/main/java/com/bolibazz/identity/AuthService.java -->
### `app/src/main/java/com/bolibazz/identity/AuthService.java`
```java
package com.bolibazz.identity;

import com.bolibazz.shared.ApiException;
import com.bolibazz.shared.Audit;
import com.bolibazz.shared.Ids;
import com.bolibazz.shared.Violation;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuthService {

    private static final String USERNAME_PATTERN = "^[a-z0-9._-]{3,30}$";

    private final UserRepository users;
    private final PasswordEncoder encoder;
    private final Audit audit;
    private final PasswordCheck passwords;

    public AuthService(UserRepository users, PasswordEncoder encoder, Audit audit, PasswordCheck passwords) {
        this.users = users;
        this.encoder = encoder;
        this.audit = audit;
        this.passwords = passwords;
    }

    /** Checks the password. Failure counts are saved even though the request is refused. */
    @Transactional
    public UserAccount authenticate(String username, String password, String client) {
        String u = username == null ? "" : username.trim().toLowerCase(Locale.ROOT);
        Optional<UserAccount> found = u.isEmpty() ? Optional.empty() : users.findByUsername(u);
        passwords.verify("org:" + u + "@" + client, password, found.map(UserAccount::passwordHash).orElse(null));
        UserAccount account = found.orElseThrow();
        if (!"ACTIVE".equals(account.status())) {
            throw new ApiException(HttpStatus.FORBIDDEN, "ACCOUNT_DISABLED",
                    "This account is disabled. Contact the platform admin.");
        }
        users.recordSignIn(account.id());
        return account;
    }

    /** Returns the new credential version, which the caller stores in its own session. */
    @Transactional
    public int changePassword(UUID userId, String currentPassword, String newPassword) {
        UserAccount account = users.findById(userId).orElseThrow(PasswordCheck::badCredentials);
        if (currentPassword == null || !encoder.matches(currentPassword, account.passwordHash())) {
            throw new ApiException(HttpStatus.UNPROCESSABLE_CONTENT, "CURRENT_PASSWORD_WRONG",
                    "Your current password is wrong.",
                    List.of(Violation.of("currentPassword", "CURRENT_PASSWORD_WRONG", "Your current password is wrong.")),
                    Map.of());
        }
        Passwords.check(newPassword, account.username()).ifPresent(v -> {
            throw new ApiException(HttpStatus.UNPROCESSABLE_CONTENT, v.code(), v.message(), List.of(v), Map.of());
        });
        if (encoder.matches(newPassword, account.passwordHash())) {
            Violation v = Violation.of("newPassword", "PASSWORD_UNCHANGED", "Choose a password different from the current one.");
            throw new ApiException(HttpStatus.UNPROCESSABLE_CONTENT, v.code(), v.message(), List.of(v), Map.of());
        }
        int version = users.changePassword(userId, encoder.encode(newPassword), false);
        audit.record(null, account.platformAdmin() ? Audit.Actor.ADMIN : Audit.Actor.ORGANIZER, userId,
                "PASSWORD_CHANGED", "app_user", userId, null, null);
        return version;
    }

    public record CreatedAccount(UUID id, String username, String temporaryPassword) {
    }

    @Transactional
    public CreatedAccount createOrganizer(UUID adminId, String username, String displayName, String phone) {
        String u = username == null ? "" : username.trim().toLowerCase(Locale.ROOT);
        if (!u.matches(USERNAME_PATTERN)) {
            throw invalid("username", "USERNAME_INVALID",
                    "Use 3 to 30 characters: lower-case letters, digits, dot, underscore or hyphen.");
        }
        String name = displayName == null ? "" : displayName.trim();
        if (name.isEmpty() || name.length() > 60) {
            throw invalid("displayName", "DISPLAY_NAME_INVALID", "Enter a name of 1 to 60 characters.");
        }
        if (users.findByUsername(u).isPresent()) {
            throw invalid("username", "USERNAME_TAKEN", "The username " + u + " is already taken.");
        }
        String temp = Passwords.temporary();
        UUID id = Ids.newId();
        users.insert(id, u, name, blankToNull(phone), encoder.encode(temp), false);
        audit.record(null, Audit.Actor.ADMIN, adminId, "ORGANIZER_CREATED", "app_user", id, null,
                Map.of("username", u, "displayName", name));
        return new CreatedAccount(id, u, temp);
    }

    @Transactional
    public CreatedAccount resetPassword(UUID adminId, UUID organizerId) {
        UserAccount account = users.findById(organizerId)
                .orElseThrow(() -> ApiException.notFound("ORGANIZER_NOT_FOUND", "Organizer not found."));
        String temp = Passwords.temporary();
        users.changePassword(organizerId, encoder.encode(temp), true);
        audit.record(null, Audit.Actor.ADMIN, adminId, "PASSWORD_RESET", "app_user", organizerId, null, null);
        return new CreatedAccount(organizerId, account.username(), temp);
    }

    @Transactional
    public void setOrganizerStatus(UUID adminId, UUID organizerId, boolean active) {
        UserAccount account = users.findById(organizerId)
                .orElseThrow(() -> ApiException.notFound("ORGANIZER_NOT_FOUND", "Organizer not found."));
        if (account.platformAdmin()) {
            throw ApiException.unprocessable("CANNOT_DISABLE_ADMIN", "The platform admin account can't be disabled.");
        }
        users.setStatus(organizerId, active ? "ACTIVE" : "DISABLED");
        audit.record(null, Audit.Actor.ADMIN, adminId, active ? "ORGANIZER_ENABLED" : "ORGANIZER_DISABLED",
                "app_user", organizerId, null, null);
    }

    /** First start only: creates the platform admin from server settings (LLD §2). */
    @Transactional
    public boolean bootstrapAdmin(String username, String initialPassword) {
        if (users.anyPlatformAdmin()) {
            return false;
        }
        String u = username.trim().toLowerCase(Locale.ROOT);
        if (!u.matches(USERNAME_PATTERN)) {
            throw new IllegalStateException("BOLIBAZZ_ADMIN_USERNAME must be 3-30 characters a-z 0-9 . _ -");
        }
        UUID id = Ids.newId();
        users.insert(id, u, "Platform admin", null, encoder.encode(initialPassword), true);
        audit.record(null, Audit.Actor.SYSTEM, null, "PLATFORM_ADMIN_CREATED", "app_user", id, null,
                Map.of("username", u));
        return true;
    }

    private static ApiException invalid(String field, String code, String message) {
        return new ApiException(HttpStatus.UNPROCESSABLE_CONTENT, code, message,
                List.of(Violation.of(field, code, message)), Map.of());
    }

    private static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }
}
```

<!-- FILE: app/src/main/java/com/bolibazz/identity/PasswordCheck.java -->
### `app/src/main/java/com/bolibazz/identity/PasswordCheck.java`
```java
package com.bolibazz.identity;

import com.bolibazz.shared.ApiException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

/**
 * Password check with lock-out per device (C-65): 5 wrong passwords for one username from one client address
 * lock that pair for 15 minutes. The real user on another phone or network still signs in. Unknown usernames
 * are counted the same way, so the answers never reveal which usernames exist.
 * shortcut: counters live in memory, so a restart clears them; fine for one server (C-52), move to the database
 * if the app ever runs on more than one server.
 */
@Component
public class PasswordCheck {

    static final int MAX_FAILURES = 5;
    static final Duration LOCK_DURATION = Duration.ofMinutes(15);
    private static final ZoneId IST = ZoneId.of("Asia/Kolkata");

    private record Attempts(int failures, Instant firstFailure, Instant lockedUntil) {
    }

    private final PasswordEncoder encoder;
    private final Clock clock;
    private final String dummyHash;
    private final Map<String, Attempts> attempts = new ConcurrentHashMap<>();

    public PasswordCheck(PasswordEncoder encoder, Clock clock) {
        this.encoder = encoder;
        this.clock = clock;
        this.dummyHash = encoder.encode("not-a-real-password-" + UUID.randomUUID());
    }

    /**
     * @param device who is trying: kind, username and client address, e.g. "org:vikas@203.0.113.7"
     * @param hash   the stored hash, or null for an unknown username (same work, same answer)
     */
    public void verify(String device, String password, String hash) {
        Instant now = clock.instant();
        Attempts current = attempts.get(device);
        if (current != null && current.lockedUntil() != null && current.lockedUntil().isAfter(now)) {
            throw lockedOut(current.lockedUntil());
        }
        boolean ok = encoder.matches(password == null ? "" : password, hash == null ? dummyHash : hash) && hash != null;
        if (ok) {
            attempts.remove(device);
            return;
        }
        Attempts next = attempts.compute(device, (k, old) -> {
            boolean fresh = old == null || old.lockedUntil() != null || old.firstFailure().plus(LOCK_DURATION).isBefore(now);
            int failures = fresh ? 1 : old.failures() + 1;
            Instant first = fresh ? now : old.firstFailure();
            return failures >= MAX_FAILURES ? new Attempts(0, now, now.plus(LOCK_DURATION)) : new Attempts(failures, first, null);
        });
        if (attempts.size() > 10_000) {
            attempts.values().removeIf(a -> (a.lockedUntil() == null || a.lockedUntil().isBefore(now))
                    && a.firstFailure().plus(LOCK_DURATION).isBefore(now));
        }
        throw next.lockedUntil() != null ? lockedOut(next.lockedUntil()) : badCredentials();
    }

    public static ApiException badCredentials() {
        return new ApiException(HttpStatus.UNAUTHORIZED, "BAD_CREDENTIALS", "Username or password is wrong.");
    }

    private static ApiException lockedOut(Instant until) {
        String time = DateTimeFormatter.ofPattern("HH:mm").withZone(IST).format(until);
        return new ApiException(HttpStatus.LOCKED, "LOCKED_OUT",
                "Too many wrong passwords from this device. Try again at " + time + ".",
                List.of(), Map.of("retryAt", until.toString()));
    }
}
```

<!-- FILE: app/src/main/java/com/bolibazz/identity/Passwords.java -->
### `app/src/main/java/com/bolibazz/identity/Passwords.java`
```java
package com.bolibazz.identity;

import java.security.SecureRandom;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import com.bolibazz.shared.Violation;

/** Password policy (LLD §2): at least 10 characters, no forced symbols, not a common password. */
public final class Passwords {

    public static final int MIN_LENGTH = 10;
    public static final int MAX_LENGTH = 72; // bcrypt only uses the first 72 bytes

    private static final Set<String> COMMON = Set.of(
            "1234567890", "12345678910", "0123456789", "1111111111", "0000000000", "9876543210",
            "password12", "password123", "password1234", "passw0rd123", "qwertyuiop", "qwerty1234",
            "qwerty12345", "asdfghjkl1", "1q2w3e4r5t", "iloveyou12", "welcome123", "abcdefghij",
            "abcd123456", "admin12345", "letmein123", "cricket123", "cricket1234", "sachin1234",
            "india12345", "football12", "changeme12", "bolibazz12", "bolibazz123");

    private static final char[] TEMP_ALPHABET = "abcdefghjkmnpqrstuvwxyzABCDEFGHJKMNPQRSTUVWXYZ23456789".toCharArray();
    private static final SecureRandom RANDOM = new SecureRandom();

    private Passwords() {
    }

    public static Optional<Violation> check(String password, String username) {
        if (password == null || password.length() < MIN_LENGTH) {
            return Optional.of(Violation.of("newPassword", "PASSWORD_TOO_SHORT",
                    "Use at least " + MIN_LENGTH + " characters."));
        }
        if (password.length() > MAX_LENGTH) {
            return Optional.of(Violation.of("newPassword", "PASSWORD_TOO_LONG",
                    "Use at most " + MAX_LENGTH + " characters."));
        }
        String lower = password.toLowerCase(Locale.ROOT);
        if (COMMON.contains(lower) || lower.chars().distinct().count() <= 2
                || (username != null && lower.contains(username.toLowerCase(Locale.ROOT)))) {
            return Optional.of(Violation.of("newPassword", "PASSWORD_TOO_COMMON",
                    "That password is too easy to guess. Try a short phrase you'll remember."));
        }
        return Optional.empty();
    }

    /** One-time temporary password, readable aloud (no 0/O/1/l/I). */
    public static String temporary() {
        StringBuilder sb = new StringBuilder(12);
        for (int i = 0; i < 12; i++) {
            sb.append(TEMP_ALPHABET[RANDOM.nextInt(TEMP_ALPHABET.length)]);
        }
        return sb.toString();
    }
}
```

<!-- FILE: app/src/main/java/com/bolibazz/identity/ScorerUser.java -->
### `app/src/main/java/com/bolibazz/identity/ScorerUser.java`
```java
package com.bolibazz.identity;

import java.io.Serial;
import java.io.Serializable;
import java.security.Principal;
import java.util.UUID;

/** A scorer session: one tournament only (BR-ACC-03). Checked against the database on every request. */
public record ScorerUser(UUID id, UUID tournamentId, String username, int credentialVersion)
        implements Principal, Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    @Override
    public String getName() {
        return "scorer:" + username;
    }
}
```

<!-- FILE: app/src/main/java/com/bolibazz/identity/SessionUser.java -->
### `app/src/main/java/com/bolibazz/identity/SessionUser.java`
```java
package com.bolibazz.identity;

import java.io.Serial;
import java.io.Serializable;
import java.security.Principal;
import java.util.UUID;

/** What the server keeps in the session for a signed-in account. Checked against the database on every request. */
public record SessionUser(UUID id, String username, boolean platformAdmin, int credentialVersion)
        implements Principal, Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    @Override
    public String getName() {
        return username;
    }
}
```

<!-- FILE: app/src/main/java/com/bolibazz/identity/UserAccount.java -->
### `app/src/main/java/com/bolibazz/identity/UserAccount.java`
```java
package com.bolibazz.identity;

import java.time.Instant;
import java.util.UUID;

public record UserAccount(UUID id, String username, String displayName, String phone, String passwordHash,
                          boolean platformAdmin, boolean mustChangePassword, String status, int credentialVersion,
                          Instant lastSignInAt) {
}
```

<!-- FILE: app/src/main/java/com/bolibazz/identity/UserRepository.java -->
### `app/src/main/java/com/bolibazz/identity/UserRepository.java`
```java
package com.bolibazz.identity;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
public class UserRepository {

    private static final String COLS = """
            id, username, display_name, phone, password_hash, is_platform_admin, must_change_password, status,
            credential_version, last_sign_in_at""";

    private final JdbcClient jdbc;

    public UserRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public Optional<UserAccount> findByUsername(String username) {
        return jdbc.sql("SELECT " + COLS + " FROM app_user WHERE lower(username) = lower(:u)")
                .param("u", username).query(UserRepository::map).optional();
    }

    public Optional<UserAccount> findById(UUID id) {
        return jdbc.sql("SELECT " + COLS + " FROM app_user WHERE id = :id")
                .param("id", id).query(UserRepository::map).optional();
    }

    public boolean anyPlatformAdmin() {
        return jdbc.sql("SELECT EXISTS (SELECT 1 FROM app_user WHERE is_platform_admin)").query(Boolean.class).single();
    }

    public void insert(UUID id, String username, String displayName, String phone, String hash, boolean admin) {
        jdbc.sql("""
                INSERT INTO app_user (id, username, display_name, phone, password_hash, is_platform_admin, must_change_password)
                VALUES (:id, :u, :d, :p, :h, :a, true)
                """)
                .param("id", id).param("u", username).param("d", displayName).param("p", phone)
                .param("h", hash).param("a", admin).update();
    }

    public void recordSignIn(UUID id) {
        jdbc.sql("UPDATE app_user SET last_sign_in_at = now(), updated_at = now() WHERE id = :id").param("id", id).update();
    }

    /** Sets a new password and bumps credential_version, which ends every other session of this account. */
    public int changePassword(UUID id, String hash, boolean mustChange) {
        return jdbc.sql("""
                UPDATE app_user SET password_hash = :h, must_change_password = :m,
                       credential_version = credential_version + 1, updated_at = now(), version = version + 1
                WHERE id = :id RETURNING credential_version""")
                .param("h", hash).param("m", mustChange).param("id", id).query(Integer.class).single();
    }

    /** Disabling bumps credential_version, which ends the account's open sessions at once. */
    public void setStatus(UUID id, String status) {
        jdbc.sql("""
                UPDATE app_user SET status = :s, credential_version = credential_version + 1, updated_at = now(),
                       version = version + 1
                WHERE id = :id""").param("s", status).param("id", id).update();
    }

    public List<OrganizerRow> listOrganizers() {
        return jdbc.sql("""
                SELECT u.id, u.username, u.display_name, u.status, u.is_platform_admin, u.last_sign_in_at,
                       (SELECT count(*) FROM tournament t WHERE t.owner_id = u.id) AS tournaments
                FROM app_user u ORDER BY lower(u.username)""")
                .query((rs, n) -> new OrganizerRow((UUID) rs.getObject("id"), rs.getString("username"),
                        rs.getString("display_name"), rs.getString("status"), rs.getBoolean("is_platform_admin"),
                        instant(rs, "last_sign_in_at"), rs.getInt("tournaments")))
                .list();
    }

    public java.util.Map<UUID, String> usernamesById() {
        java.util.Map<UUID, String> owners = new java.util.LinkedHashMap<>();
        jdbc.sql("SELECT id, username FROM app_user")
                .query((rs, n) -> owners.put((UUID) rs.getObject(1), rs.getString(2)))
                .list();
        return owners;
    }

    public record OrganizerRow(UUID id, String username, String displayName, String status, boolean platformAdmin,
                               Instant lastSignInAt, int tournaments) {
    }

    static UserAccount map(ResultSet rs, int n) throws SQLException {
        return new UserAccount((UUID) rs.getObject("id"), rs.getString("username"), rs.getString("display_name"),
                rs.getString("phone"), rs.getString("password_hash"), rs.getBoolean("is_platform_admin"),
                rs.getBoolean("must_change_password"), rs.getString("status"), rs.getInt("credential_version"),
                instant(rs, "last_sign_in_at"));
    }

    static Instant instant(ResultSet rs, String col) throws SQLException {
        Timestamp ts = rs.getTimestamp(col);
        return ts == null ? null : ts.toInstant();
    }
}
```
