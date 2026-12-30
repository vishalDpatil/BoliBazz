package com.bolibazz.identity;

import com.bolibazz.shared.ApiException;
import java.nio.charset.StandardCharsets;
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
        String candidate = password == null ? "" : password;
        boolean ok = candidate.getBytes(StandardCharsets.UTF_8).length <= Passwords.MAX_LENGTH
                && encoder.matches(candidate, hash == null ? dummyHash : hash)
                && hash != null;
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
