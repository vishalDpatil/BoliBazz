package com.bolibazz.tournament;

import java.security.SecureRandom;
import java.util.Base64;
import java.util.Locale;
import java.util.Optional;

/** Viewer codes and registration tokens. Viewer codes avoid look-alike characters (no 0/O/1/I/L). */
public final class Codes {

    public static final String VIEWER_ALPHABET = "ABCDEFGHJKMNPQRSTUVWXYZ23456789";
    public static final int VIEWER_CODE_LENGTH = 8;
    private static final SecureRandom RANDOM = new SecureRandom();

    private Codes() {
    }

    public static String newViewerCode() {
        StringBuilder sb = new StringBuilder(VIEWER_CODE_LENGTH);
        for (int i = 0; i < VIEWER_CODE_LENGTH; i++) {
            sb.append(VIEWER_ALPHABET.charAt(RANDOM.nextInt(VIEWER_ALPHABET.length())));
        }
        return sb.toString();
    }

    /** 16 random bytes, URL-safe, 22 characters. */
    public static String newRegistrationToken() {
        byte[] bytes = new byte[16];
        RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    /**
     * Accepts what people actually type or paste: lower case, spaces and hyphens ("k7mq-x3pa").
     * Returns empty when it can't possibly be a viewer code.
     */
    public static Optional<String> normalizeViewerCode(String input) {
        if (input == null || input.length() > 40) {
            return Optional.empty();
        }
        String code = input.replaceAll("[\\s-]", "").toUpperCase(Locale.ROOT);
        if (code.length() != VIEWER_CODE_LENGTH) {
            return Optional.empty();
        }
        for (int i = 0; i < code.length(); i++) {
            if (VIEWER_ALPHABET.indexOf(code.charAt(i)) < 0) {
                return Optional.empty();
            }
        }
        return Optional.of(code);
    }
}
