package com.bolibazz.identity;

import java.nio.charset.StandardCharsets;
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
        if (password.getBytes(StandardCharsets.UTF_8).length > MAX_LENGTH) {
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
