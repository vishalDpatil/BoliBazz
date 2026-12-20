# Backend tests: identity

Part of the BoliBazz full-source export. Each file below is exact. Recreate with `python docs/rebuild/restore_from_docs.py <folder>` or copy by hand.

| File | Lines |
|---|---|
| `app/src/test/java/com/bolibazz/identity/PasswordCheckTest.java` | 91 |

<!-- FILE: app/src/test/java/com/bolibazz/identity/PasswordCheckTest.java -->
### `app/src/test/java/com/bolibazz/identity/PasswordCheckTest.java`
```java
package com.bolibazz.identity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.bolibazz.shared.ApiException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

/** C-65: 5 wrong passwords lock that username on that device only. */
class PasswordCheckTest {

    private static final BCryptPasswordEncoder ENCODER = new BCryptPasswordEncoder(4);
    private static final String HASH = ENCODER.encode("right-password-1");

    private static final class MovingClock extends Clock {
        Instant now = Instant.parse("2026-12-20T12:00:00Z");

        @Override
        public ZoneId getZone() {
            return ZoneId.of("UTC");
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return now;
        }
    }

    private final MovingClock clock = new MovingClock();
    private final PasswordCheck check = new PasswordCheck(ENCODER, clock);

    private String code(String device, String password, String hash) {
        return assertThrows(ApiException.class, () -> check.verify(device, password, hash)).code();
    }

    @Test
    void fifthWrongPasswordLocksThatDeviceButNotAnother() {
        String attacker = "org:vikas@198.51.100.9";
        for (int i = 0; i < 4; i++) {
            assertThat(code(attacker, "guess" + i, HASH)).isEqualTo("BAD_CREDENTIALS");
        }
        assertThat(code(attacker, "guess5", HASH)).isEqualTo("LOCKED_OUT");
        assertThat(code(attacker, "right-password-1", HASH)).isEqualTo("LOCKED_OUT"); // even the right one, on that device
        check.verify("org:vikas@203.0.113.7", "right-password-1", HASH); // Vikas on his own phone: fine
    }

    @Test
    void lockEndsAfter15Minutes() {
        String device = "org:vikas@198.51.100.9";
        for (int i = 0; i < 5; i++) {
            code(device, "guess" + i, HASH);
        }
        clock.now = clock.now.plus(Duration.ofMinutes(14));
        assertThat(code(device, "right-password-1", HASH)).isEqualTo("LOCKED_OUT");
        clock.now = clock.now.plus(Duration.ofMinutes(2));
        check.verify(device, "right-password-1", HASH);
    }

    @Test
    void successClearsTheCountAndOldMistakesExpire() {
        String device = "org:vikas@203.0.113.7";
        for (int i = 0; i < 4; i++) {
            code(device, "typo" + i, HASH);
        }
        check.verify(device, "right-password-1", HASH);
        for (int i = 0; i < 4; i++) {
            assertThat(code(device, "typo" + i, HASH)).isEqualTo("BAD_CREDENTIALS");
        }
        clock.now = clock.now.plus(Duration.ofMinutes(16)); // four typos a while ago don't count any more
        assertThat(code(device, "typo", HASH)).isEqualTo("BAD_CREDENTIALS");
    }

    @Test
    void unknownUsernamesLockTheSameWaySoNothingIsRevealed() {
        String device = "org:nobody@198.51.100.9";
        for (int i = 0; i < 4; i++) {
            assertThat(code(device, "guess" + i, null)).isEqualTo("BAD_CREDENTIALS");
        }
        assertThat(code(device, "guess", null)).isEqualTo("LOCKED_OUT");
    }
}
```
