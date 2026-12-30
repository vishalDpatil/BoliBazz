package com.bolibazz.tournament;

import com.bolibazz.identity.PasswordCheck;
import com.bolibazz.identity.Passwords;
import com.bolibazz.identity.SessionUser;
import com.bolibazz.shared.ApiException;
import com.bolibazz.shared.Audit;
import com.bolibazz.shared.Ids;
import com.bolibazz.shared.Violation;
import com.bolibazz.tournament.ScorerRepository.ScorerRow;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** One scorer login per tournament, created and managed by the organizer (BR-ACC-03, BR-ACC-06, C-39). */
@Service
public class ScorerService {

    public record Credentials(String username, String temporaryPassword) {
    }

    public record ScorerSignIn(ScorerRow scorer, String tournamentName) {
    }

    private final TournamentService tournaments;
    private final TournamentRepository tournamentRows;
    private final ScorerRepository scorers;
    private final PasswordEncoder encoder;
    private final PasswordCheck passwords;
    private final Audit audit;

    public ScorerService(TournamentService tournaments, TournamentRepository tournamentRows, ScorerRepository scorers,
                         PasswordEncoder encoder, PasswordCheck passwords, Audit audit) {
        this.tournaments = tournaments;
        this.tournamentRows = tournamentRows;
        this.scorers = scorers;
        this.encoder = encoder;
        this.passwords = passwords;
        this.audit = audit;
    }

    @Transactional
    public Credentials create(SessionUser user, UUID tid, String requestedUsername) {
        TournamentRow t = tournaments.ownedForUpdate(user, tid);
        TournamentService.requireNotArchived(t);
        if (scorers.find(tid).isPresent()) {
            throw ApiException.unprocessable("SCORER_EXISTS", "This tournament already has a scorer login. Reset its password instead.");
        }
        String username;
        if (requestedUsername == null || requestedUsername.isBlank()) {
            username = suggest(t.name());
        } else {
            username = requestedUsername.trim().toLowerCase(Locale.ROOT);
            if (!username.matches("^[a-z0-9._-]{3,30}$")) {
                throw invalid("SCORER_USERNAME_INVALID", "Use 3 to 30 characters: lower-case letters, digits, dot, underscore or hyphen.");
            }
            if (scorers.usernameTaken(username)) {
                throw invalid("SCORER_USERNAME_TAKEN", "The username " + username + " is already taken.");
            }
        }
        String temp = Passwords.temporary();
        UUID id = Ids.newId();
        scorers.insert(id, tid, username, encoder.encode(temp));
        audit.record(tid, Audit.Actor.ORGANIZER, user.id(), "SCORER_CREATED", "scorer_login", id, null,
                Map.of("username", username));
        return new Credentials(username, temp);
    }

    @Transactional
    public Credentials resetPassword(SessionUser user, UUID tid) {
        ScorerRow s = existing(user, tid);
        String temp = Passwords.temporary();
        scorers.setPassword(s.id(), encoder.encode(temp), true);
        audit.record(tid, Audit.Actor.ORGANIZER, user.id(), "SCORER_PASSWORD_RESET", "scorer_login", s.id(), null, null);
        return new Credentials(s.username(), temp);
    }

    @Transactional
    public void setActive(SessionUser user, UUID tid, boolean active) {
        ScorerRow s = existing(user, tid);
        scorers.setStatus(s.id(), active ? "ACTIVE" : "DISABLED");
        audit.record(tid, Audit.Actor.ORGANIZER, user.id(), active ? "SCORER_ENABLED" : "SCORER_DISABLED",
                "scorer_login", s.id(), null, null);
    }

    @Transactional(readOnly = true)
    public ScorerSignIn authenticate(String username, String password, String client) {
        String u = username == null ? "" : username.trim().toLowerCase(Locale.ROOT);
        java.util.Optional<ScorerRow> found = u.isEmpty() ? java.util.Optional.empty() : scorers.findByUsername(u);
        passwords.verify("scorer:" + u + "@" + client, password, found.map(ScorerRow::passwordHash).orElse(null));
        ScorerRow s = found.orElseThrow();
        if (!"ACTIVE".equals(s.status())) {
            throw new ApiException(HttpStatus.FORBIDDEN, "ACCOUNT_DISABLED",
                    "This scorer login is disabled. Ask the organizer to turn it back on.");
        }
        return new ScorerSignIn(s, tournamentName(s.tournamentId()));
    }

    /** Returns the new credential version. */
    @Transactional
    public int changePassword(UUID scorerId, String currentPassword, String newPassword) {
        ScorerRow s = scorers.findById(scorerId).orElseThrow(() -> ApiException.notFound("NOT_FOUND", "Not found."));
        if (currentPassword == null || !encoder.matches(currentPassword, s.passwordHash())) {
            throw invalid("CURRENT_PASSWORD_WRONG", "Your current password is wrong.");
        }
        Passwords.check(newPassword, s.username()).ifPresent(v -> {
            throw new ApiException(HttpStatus.UNPROCESSABLE_CONTENT, v.code(), v.message(), List.of(v), Map.of());
        });
        if (encoder.matches(newPassword, s.passwordHash())) {
            Violation v = Violation.of("newPassword", "PASSWORD_UNCHANGED", "Choose a password different from the current one.");
            throw new ApiException(HttpStatus.UNPROCESSABLE_CONTENT, v.code(), v.message(), List.of(v), Map.of());
        }
        int version = scorers.setPassword(s.id(), encoder.encode(newPassword), false);
        audit.record(s.tournamentId(), Audit.Actor.SCORER, s.id(), "PASSWORD_CHANGED", "scorer_login", s.id(), null, null);
        return version;
    }

    public String tournamentName(UUID tid) {
        return tournamentRows.findName(tid).orElse("");
    }

    public String viewerCode(UUID tid) {
        return tournamentRows.findAny(tid).map(TournamentRow::viewerCode).orElse(null);
    }

    private ScorerRow existing(SessionUser user, UUID tid) {
        TournamentService.requireNotArchived(tournaments.ownedForUpdate(user, tid));
        return scorers.find(tid).orElseThrow(() -> ApiException.notFound("SCORER_NOT_FOUND", "No scorer login yet."));
    }

    /** "Diwali Cup" -> "diwalicup-scorer", "Mumbai Box Cricket League 2026" -> "mumbaiboxcricket-scorer" (whole words <= 20). */
    private String suggest(String tournamentName) {
        String[] words = tournamentName.toLowerCase(Locale.ROOT).split("[^a-z0-9]+");
        StringBuilder sb = new StringBuilder();
        for (String w : words) {
            if (w.isEmpty()) {
                continue;
            }
            if (sb.length() + w.length() <= 20) {
                sb.append(w);
            } else if (sb.isEmpty()) {
                sb.append(w, 0, 20);
                break;
            } else {
                break;
            }
        }
        String slug = sb.length() < 2 ? "bb" : sb.toString();
        String base = slug + "-scorer";
        String candidate = base;
        for (int i = 2; scorers.usernameTaken(candidate); i++) {
            candidate = base + i;
        }
        return candidate;
    }

    private static ApiException invalid(String code, String message) {
        return new ApiException(HttpStatus.UNPROCESSABLE_CONTENT, code, message,
                List.of(Violation.of("username", code, message)), Map.of());
    }
}
