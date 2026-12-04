package com.findback.config;

import com.findback.common.ProblemDetails;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.Set;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * For a shared public demo: when {@code findback.demo.read-only=true}, visitors may sign in with the
 * demo accounts and look around, but no request may change data.
 */
@Component
public class DemoReadOnlyFilter extends OncePerRequestFilter {

    private static final Set<String> SAFE_METHODS = Set.of("GET", "HEAD", "OPTIONS");
    private static final Set<String> ALLOWED_WRITES = Set.of("/api/auth/login", "/api/auth/logout");

    private final boolean readOnly;

    public DemoReadOnlyFilter(FindBackProperties properties) {
        this.readOnly = properties.demo() != null && properties.demo().readOnly();
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return !readOnly
                || !request.getRequestURI().startsWith("/api/")
                || SAFE_METHODS.contains(request.getMethod())
                || ALLOWED_WRITES.contains(request.getRequestURI());
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        response.setStatus(HttpServletResponse.SC_FORBIDDEN);
        response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
        response.getWriter().write(ProblemDetails.toJson(403, "DEMO_READ_ONLY",
                "This public demo is read-only. Run FindBack locally to try every workflow."));
    }
}
