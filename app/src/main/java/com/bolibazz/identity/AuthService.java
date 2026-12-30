package com.bolibazz.identity;

import com.bolibazz.shared.ApiException;
import com.bolibazz.shared.Audit;
import com.bolibazz.shared.Ids;
import com.bolibazz.shared.Violation;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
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
    private static final Duration ACTION_LINK_TTL = Duration.ofHours(24);
    private static final SecureRandom TOKEN_RANDOM = new SecureRandom();

    private final UserRepository users;
    private final PasswordActionRepository passwordActions;
    private final PasswordEncoder encoder;
    private final Audit audit;
    private final PasswordCheck passwords;
    private final Clock clock;

    public AuthService(UserRepository users, PasswordActionRepository passwordActions, PasswordEncoder encoder,
                       Audit audit, PasswordCheck passwords, Clock clock) {
        this.users = users;
        this.passwordActions = passwordActions;
        this.encoder = encoder;
        this.audit = audit;
        this.passwords = passwords;
        this.clock = clock;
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

    public record ActionLink(UUID id, String username, String purpose, String path, Instant expiresAt) {
    }

    public record ActionInfo(String username, String purpose, Instant expiresAt) {
    }

    @Transactional
    public ActionLink createOrganizer(UUID adminId, String username, String displayName, String phone) {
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
        UUID id = Ids.newId();
        // Store an unguessable random password hash; the organizer sets their real password via the one-time setup link.
        users.insert(id, u, name, blankToNull(phone), encoder.encode(newRawToken()), false);
        audit.record(null, Audit.Actor.ADMIN, adminId, "ORGANIZER_CREATED", "app_user", id, null,
                Map.of("username", u, "displayName", name));
        return issueActionLink(adminId, id, u, "SETUP");
    }

    @Transactional
    public ActionLink resetPassword(UUID adminId, UUID organizerId) {
        UserAccount account = users.findById(organizerId)
                .orElseThrow(() -> ApiException.notFound("ORGANIZER_NOT_FOUND", "Organizer not found."));
        if (account.platformAdmin()) {
            throw ApiException.unprocessable("CANNOT_RESET_ADMIN",
                    "The platform admin account can't be reset from the organizer list.");
        }
        if (!"ACTIVE".equals(account.status())) {
            throw ApiException.unprocessable("ACCOUNT_DISABLED",
                    "Enable this organizer before resetting their password.");
        }
        // Immediately end all open sessions and invalidate any prior password.
        users.changePassword(organizerId, encoder.encode(newRawToken()), true);
        passwordActions.resolvePendingRequestsForUser(organizerId, adminId);
        audit.record(null, Audit.Actor.ADMIN, adminId, "PASSWORD_RESET", "app_user", organizerId, null, null);
        return issueActionLink(adminId, organizerId, account.username(), "RESET");
    }

    /** Public forgot-password submission: always returns quietly to prevent username enumeration. */
    @Transactional
    public void requestPasswordReset(String username) {
        String u = username == null ? "" : username.trim().toLowerCase(Locale.ROOT);
        if (u.isEmpty()) {
            return;
        }
        Optional<UserAccount> found = users.findByUsername(u);
        if (found.isEmpty()) {
            return;
        }
        UserAccount account = found.get();
        if (account.platformAdmin() || !"ACTIVE".equals(account.status())) {
            return;
        }
        if (passwordActions.hasPendingRequest(account.id())) {
            return;
        }
        UUID reqId = Ids.newId();
        if (passwordActions.insertResetRequestIfNonePending(reqId, account.id(), u) > 0) {
            audit.record(null, Audit.Actor.ORGANIZER, account.id(), "PASSWORD_RESET_REQUESTED",
                    "password_reset_request", reqId, null, Map.of("username", account.username()));
        }
    }

    public List<PasswordActionRepository.ResetRequestRow> listPendingResetRequests() {
        return passwordActions.listPendingRequests();
    }

    @Transactional
    public ActionLink resolveResetRequest(UUID adminId, UUID requestId) {
        PasswordActionRepository.ResetRequestRow req = passwordActions.findPendingRequestById(requestId)
                .orElseThrow(() -> ApiException.notFound("RESET_REQUEST_NOT_FOUND", "Reset request not found."));
        return resetPassword(adminId, req.userId());
    }

    @Transactional
    public void dismissResetRequest(UUID adminId, UUID requestId) {
        int updated = passwordActions.dismissRequest(requestId, adminId);
        if (updated == 0) {
            throw ApiException.notFound("RESET_REQUEST_NOT_FOUND", "Reset request not found.");
        }
        audit.record(null, Audit.Actor.ADMIN, adminId, "PASSWORD_RESET_DISMISSED",
                "password_reset_request", requestId, null, null);
    }

    public ActionInfo inspectPasswordAction(String rawToken) {
        TokenContext ctx = validateActionToken(rawToken);
        return new ActionInfo(ctx.account().username(), ctx.token().purpose(), ctx.token().expiresAt());
    }

    @Transactional
    public void completePasswordAction(String rawToken, String newPassword) {
        TokenContext ctx = validateActionToken(rawToken);
        Passwords.check(newPassword, ctx.account().username()).ifPresent(v -> {
            throw new ApiException(HttpStatus.UNPROCESSABLE_CONTENT, v.code(), v.message(), List.of(v), Map.of());
        });
        if (passwordActions.markTokenUsed(ctx.token().id(), clock.instant()) == 0) {
            throw new ApiException(HttpStatus.GONE, "TOKEN_USED",
                    "This link has already been used or expired. Ask the admin for a new link.");
        }
        users.changePassword(ctx.account().id(), encoder.encode(newPassword), false);
        passwordActions.resolvePendingRequestsForUser(ctx.account().id(), null);
        audit.record(null, ctx.account().platformAdmin() ? Audit.Actor.ADMIN : Audit.Actor.ORGANIZER, ctx.account().id(),
                "SETUP".equals(ctx.token().purpose()) ? "PASSWORD_SET_VIA_LINK" : "PASSWORD_RESET_VIA_LINK",
                "app_user", ctx.account().id(), null, null);
    }

    private record TokenContext(PasswordActionRepository.TokenRow token, UserAccount account) {
    }

    private TokenContext validateActionToken(String rawToken) {
        if (rawToken == null || rawToken.isBlank()) {
            throw ApiException.notFound("TOKEN_INVALID", "This link is invalid. Ask the admin for a new link.");
        }
        PasswordActionRepository.TokenRow token = passwordActions.findTokenByHash(sha256Hex(rawToken.trim()))
                .orElseThrow(() -> ApiException.notFound("TOKEN_INVALID", "This link is invalid. Ask the admin for a new link."));
        if (token.usedAt() != null) {
            throw new ApiException(HttpStatus.GONE, "TOKEN_USED",
                    "This link has already been used. Ask the admin for a new link.");
        }
        if (token.expiresAt().isBefore(clock.instant())) {
            throw new ApiException(HttpStatus.GONE, "TOKEN_EXPIRED",
                    "This link has expired. Ask the admin for a new link.");
        }
        UserAccount account = users.findById(token.userId())
                .orElseThrow(() -> ApiException.notFound("TOKEN_INVALID", "This link is invalid. Ask the admin for a new link."));
        if (!"ACTIVE".equals(account.status())) {
            throw new ApiException(HttpStatus.FORBIDDEN, "ACCOUNT_DISABLED",
                    "This account is disabled. Contact the platform admin.");
        }
        return new TokenContext(token, account);
    }

    private ActionLink issueActionLink(UUID adminId, UUID userId, String username, String purpose) {
        passwordActions.invalidateOpenTokens(userId);
        String raw = newRawToken();
        Instant expiresAt = clock.instant().plus(ACTION_LINK_TTL);
        passwordActions.insertToken(Ids.newId(), userId, sha256Hex(raw), purpose, expiresAt, adminId);
        return new ActionLink(userId, username, purpose, "/set-password?token=" + raw, expiresAt);
    }

    private static String newRawToken() {
        byte[] bytes = new byte[32];
        TOKEN_RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    private static String sha256Hex(String value) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(md.digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 not available", e);
        }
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
