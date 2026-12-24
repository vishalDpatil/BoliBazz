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

    /** Forgot-password requests and reset-token checks per client address per minute. */
    @Bean
    FailureRateLimiter passwordResetLimiter(@Value("${bolibazz.auth.max-reset-requests-per-minute:10}") int limit, Clock clock) {
        return new FailureRateLimiter(limit, 60_000, clock);
    }
}
