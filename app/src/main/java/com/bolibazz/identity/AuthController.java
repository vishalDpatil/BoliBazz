package com.bolibazz.identity;

import com.bolibazz.shared.ApiException;
import com.bolibazz.shared.ClientAddress;
import com.bolibazz.shared.FailureRateLimiter;
import com.bolibazz.tournament.ScorerRepository;
import com.bolibazz.tournament.ScorerService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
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
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/auth")
public class AuthController {

    public record LoginRequest(String username, String password) {
    }

    public record ChangePasswordRequest(String currentPassword, String newPassword) {
    }

    public record ForgotPasswordRequest(String username) {
    }

    public record CompletePasswordActionRequest(String token, String newPassword) {
    }

    public record MessageResponse(String message) {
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
    private final FailureRateLimiter passwordResetLimiter;
    private final ScorerService scorers;
    private final ScorerRepository scorerRows;

    public AuthController(AuthService auth, UserRepository users, SecurityContextRepository contexts,
                          @Qualifier("signInLimiter") FailureRateLimiter signInLimiter,
                          @Qualifier("passwordResetLimiter") FailureRateLimiter passwordResetLimiter,
                          ScorerService scorers, ScorerRepository scorerRows) {
        this.auth = auth;
        this.users = users;
        this.contexts = contexts;
        this.signInLimiter = signInLimiter;
        this.passwordResetLimiter = passwordResetLimiter;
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

    @PostMapping("/forgot-password")
    public ResponseEntity<MessageResponse> forgotPassword(@RequestBody ForgotPasswordRequest body,
                                                          HttpServletRequest request) {
        limitPasswordReset(request);
        auth.requestPasswordReset(body == null ? null : body.username());
        return ResponseEntity.accepted().body(new MessageResponse(
                "If that account exists, a reset request has been sent to the admin."));
    }

    @GetMapping("/password-action")
    public AuthService.ActionInfo inspectPasswordAction(@RequestParam String token, HttpServletRequest request) {
        limitPasswordReset(request);
        return auth.inspectPasswordAction(token);
    }

    @PostMapping("/password-action/complete")
    public ResponseEntity<Void> completePasswordAction(@RequestBody CompletePasswordActionRequest body,
                                                       HttpServletRequest request) {
        limitPasswordReset(request);
        auth.completePasswordAction(body == null ? null : body.token(), body == null ? null : body.newPassword());
        return ResponseEntity.noContent().build();
    }

    private void limitPasswordReset(HttpServletRequest request) {
        String client = ClientAddress.of(request);
        if (passwordResetLimiter.isBlocked(client)) {
            throw new ApiException(HttpStatus.TOO_MANY_REQUESTS, "RATE_LIMITED",
                    "Too many password reset requests from this device. Wait a minute and try again.");
        }
        passwordResetLimiter.recordAttempt(client);
    }

    private static List<SimpleGrantedAuthority> roles(SessionUser user) {
        if (user.platformAdmin()) {
            return List.of(new SimpleGrantedAuthority("ROLE_ADMIN"));
        }
        return List.of(new SimpleGrantedAuthority("ROLE_ORGANIZER"));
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
        List<String> roles = a.platformAdmin() ? List.of("PLATFORM_ADMIN") : List.of("ORGANIZER");
        return new Me(a.id(), a.username(), a.displayName(), roles, a.mustChangePassword(), null);
    }
}
