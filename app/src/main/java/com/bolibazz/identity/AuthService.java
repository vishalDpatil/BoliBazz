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
