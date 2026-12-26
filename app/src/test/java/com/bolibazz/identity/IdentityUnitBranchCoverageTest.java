package com.bolibazz.identity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.bolibazz.shared.ApiException;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

class IdentityUnitBranchCoverageTest {

    @Test
    void passwords_coversAllCheckBranchesAndTemporary() {
        assertThat(Passwords.check(null, "vikas")).isPresent();
        assertThat(Passwords.check("short", "vikas")).isPresent();
        assertThat(Passwords.check("a".repeat(73), "vikas")).isPresent();
        assertThat(Passwords.check("password123", "vikas")).isPresent();
        assertThat(Passwords.check("abababababab", "vikas")).isPresent();
        assertThat(Passwords.check("myvikaspass1", "vikas")).isPresent();
        assertThat(Passwords.check("strong-phrase-2026", null)).isEmpty();
        assertThat(Passwords.temporary()).hasSize(12);
    }

    @Test
    void passwordCheck_coversNullOverMaxAndLockExpiry() {
        AtomicReference<Instant> now = new AtomicReference<>(Instant.parse("2026-12-25T10:00:00Z"));
        Clock clock = new Clock() {
            @Override public ZoneId getZone() { return ZoneId.of("UTC"); }
            @Override public Clock withZone(ZoneId zone) { return this; }
            @Override public Instant instant() { return now.get(); }
        };
        BCryptPasswordEncoder encoder = new BCryptPasswordEncoder(4);
        String hash = encoder.encode("valid-pass-123");
        PasswordCheck check = new PasswordCheck(encoder, clock);

        assertThatThrownBy(() -> check.verify("org:u@1.1.1.1", null, hash))
                .isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> check.verify("org:u@1.1.1.1", "x".repeat(73), hash))
                .isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> check.verify("org:unknown@1.1.1.1", "valid-pass-123", null))
                .isInstanceOf(ApiException.class);

        // Advance past 15-min window -> failure counter resets
        now.set(now.get().plusSeconds(1000));
        check.verify("org:u@1.1.1.1", "valid-pass-123", hash);
    }
}
