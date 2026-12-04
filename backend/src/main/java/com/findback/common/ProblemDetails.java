package com.findback.common;

import java.net.URI;
import java.util.List;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;

/** Builds the RFC 9457 problem responses used consistently across the API. */
public final class ProblemDetails {

    public record FieldError(String field, String message) {}

    private ProblemDetails() {}

    public static ProblemDetail of(HttpStatusCode status, String code, String detail) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(status, detail);
        problem.setType(URI.create("about:blank"));
        problem.setProperty("code", code);
        return problem;
    }

    public static ProblemDetail validation(List<FieldError> errors) {
        ProblemDetail problem = of(HttpStatusCode.valueOf(400), "VALIDATION_FAILED", "Some fields are invalid");
        problem.setProperty("errors", errors);
        return problem;
    }

    /** Minimal JSON rendering for filters that run before Spring MVC's message converters. */
    public static String toJson(int status, String code, String detail) {
        return "{\"type\":\"about:blank\",\"status\":" + status + ",\"code\":\"" + escape(code)
                + "\",\"detail\":\"" + escape(detail) + "\"}";
    }

    private static String escape(String value) {
        StringBuilder sb = new StringBuilder(value.length());
        for (char c : value.toCharArray()) {
            switch (c) {
                case '"' -> sb.append("\\\"");
                case '\\' -> sb.append("\\\\");
                case '\n' -> sb.append("\\n");
                default -> {
                    if (c < 0x20) {
                        sb.append(String.format("\\u%04x", (int) c));
                    } else {
                        sb.append(c);
                    }
                }
            }
        }
        return sb.toString();
    }
}
