package com.bolibazz.shared;

import java.net.URI;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;

/** Builds the one error shape used everywhere: { type, title, status, code, detail, violations }. */
public final class Problems {

    private Problems() {
    }

    public static ProblemDetail of(HttpStatusCode status, String code, String detail, List<Violation> violations,
                                   Map<String, Object> extra) {
        ProblemDetail pd = ProblemDetail.forStatusAndDetail(status, detail);
        pd.setType(URI.create("https://bolibazz.app/problems/" + code.toLowerCase().replace('_', '-')));
        pd.setTitle(code.replace('_', ' '));
        pd.setProperty("code", code);
        pd.setProperty("violations", violations == null ? List.of() : violations);
        if (extra != null) {
            extra.forEach(pd::setProperty);
        }
        return pd;
    }

    public static ProblemDetail of(HttpStatusCode status, String code, String detail) {
        return of(status, code, detail, List.of(), Map.of());
    }
}
