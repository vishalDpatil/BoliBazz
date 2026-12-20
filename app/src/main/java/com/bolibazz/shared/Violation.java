package com.bolibazz.shared;

import java.util.Map;

/** One rule problem, tied to a field. {@code message} is the plain-English text shown on screen. */
public record Violation(String field, String code, String message, Map<String, Object> params) {

    public static Violation of(String field, String code, String message) {
        return new Violation(field, code, message, Map.of());
    }
}
