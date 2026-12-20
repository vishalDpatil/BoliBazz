package com.bolibazz.shared;

import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;

/** A refused request. Rendered as RFC 9457 Problem Details by {@link ProblemHandler}. */
public class ApiException extends RuntimeException {

    private final HttpStatus status;
    private final String code;
    private final List<Violation> violations;
    private final Map<String, Object> extra;

    public ApiException(HttpStatus status, String code, String message) {
        this(status, code, message, List.of(), Map.of());
    }

    public ApiException(HttpStatus status, String code, String message, List<Violation> violations,
                        Map<String, Object> extra) {
        super(message);
        this.status = status;
        this.code = code;
        this.violations = violations;
        this.extra = extra;
    }

    public static ApiException notFound(String code, String message) {
        return new ApiException(HttpStatus.NOT_FOUND, code, message);
    }

    public static ApiException unprocessable(String code, String message) {
        return new ApiException(HttpStatus.UNPROCESSABLE_CONTENT, code, message);
    }

    public HttpStatus status() {
        return status;
    }

    public String code() {
        return code;
    }

    public List<Violation> violations() {
        return violations;
    }

    public Map<String, Object> extra() {
        return extra;
    }
}
