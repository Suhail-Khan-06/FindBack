package com.findback.config;

import com.findback.auth.UserPrincipal;
import com.findback.common.ProblemDetails;
import com.findback.user.UserRepository;
import com.findback.user.UserStatus;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import java.io.IOException;
import org.springframework.http.MediaType;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Ends existing sessions of accounts that a moderator has suspended since they signed in.
 * A single primary-key lookup per authenticated API request keeps suspensions effective immediately.
 */
class ActiveUserFilter extends OncePerRequestFilter {

    private final UserRepository users;

    ActiveUserFilter(UserRepository users) {
        this.users = users;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return !request.getRequestURI().startsWith("/api/");
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.getPrincipal() instanceof UserPrincipal principal) {
            boolean active = users.findById(principal.id()).map(u -> u.getStatus() == UserStatus.ACTIVE).orElse(false);
            if (!active) {
                SecurityContextHolder.clearContext();
                HttpSession session = request.getSession(false);
                if (session != null) {
                    session.invalidate();
                }
                response.setStatus(HttpServletResponse.SC_FORBIDDEN);
                response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
                response.getWriter().write(ProblemDetails.toJson(403, "ACCOUNT_SUSPENDED",
                        "This account has been suspended. Contact the FindBack moderators."));
                return;
            }
        }
        chain.doFilter(request, response);
    }
}
