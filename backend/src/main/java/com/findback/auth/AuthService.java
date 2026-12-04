package com.findback.auth;

import com.findback.audit.AuditService;
import com.findback.common.ApiException;
import com.findback.user.Role;
import com.findback.user.User;
import com.findback.user.UserDto;
import com.findback.user.UserRepository;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.LockedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.authentication.session.SessionAuthenticationStrategy;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuthService {

    private static final Logger log = LoggerFactory.getLogger(AuthService.class);

    private final UserRepository users;
    private final PasswordEncoder passwordEncoder;
    private final AuthenticationManager authenticationManager;
    private final SecurityContextRepository securityContextRepository;
    private final SessionAuthenticationStrategy sessionStrategy;
    private final Clock clock;
    private final AuthRateLimits limits;
    private final AuditService audit;

    public AuthService(UserRepository users, PasswordEncoder passwordEncoder,
            AuthenticationManager authenticationManager, SecurityContextRepository securityContextRepository,
            SessionAuthenticationStrategy sessionStrategy, Clock clock, AuthRateLimits limits, AuditService audit) {
        this.users = users;
        this.passwordEncoder = passwordEncoder;
        this.authenticationManager = authenticationManager;
        this.securityContextRepository = securityContextRepository;
        this.sessionStrategy = sessionStrategy;
        this.clock = clock;
        this.limits = limits;
        this.audit = audit;
    }

    @Transactional
    public UserDto register(AuthRequests.Register request, HttpServletRequest http, HttpServletResponse response) {
        String ip = http.getRemoteAddr();
        limits.registrationsByIp().checkAllowed(ip, "Too many accounts created from this network. Try again later.");
        String email = User.normalizeEmail(request.email());
        if (request.password().getBytes(StandardCharsets.UTF_8).length > 72) {
            throw ApiException.badRequest("PASSWORD_TOO_LONG", "Password must be at most 72 bytes");
        }
        if (users.existsByEmail(email)) {
            throw ApiException.conflict("EMAIL_TAKEN", "An account with this email already exists");
        }
        User user = users.save(new User(email, passwordEncoder.encode(request.password()),
                request.displayName(), Role.USER));
        limits.registrationsByIp().record(ip);
        audit.record(user.getId(), "USER_REGISTERED", "USER", user.getId(), null);
        log.info("Registered user id={}", user.getId());
        establishSession(authenticate(email, request.password()), http, response);
        user.recordLogin(clock.instant());
        return UserDto.from(user);
    }

    @Transactional
    public UserDto login(AuthRequests.Login request, HttpServletRequest http, HttpServletResponse response) {
        String email = User.normalizeEmail(request.email());
        String ip = http.getRemoteAddr();
        String message = "Too many failed sign-in attempts. Please wait and try again.";
        limits.failuresByEmail().checkAllowed(email, message);
        limits.failuresByIp().checkAllowed(ip, message);
        Authentication authentication;
        try {
            authentication = authenticate(email, request.password());
        } catch (LockedException ex) {
            throw new ApiException(HttpStatus.FORBIDDEN, "ACCOUNT_SUSPENDED",
                    "This account has been suspended. Contact the FindBack moderators.");
        } catch (BadCredentialsException ex) {
            limits.failuresByEmail().record(email);
            limits.failuresByIp().record(ip);
            throw new ApiException(HttpStatus.UNAUTHORIZED, "INVALID_CREDENTIALS", "Incorrect email or password");
        } catch (AuthenticationException ex) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "INVALID_CREDENTIALS", "Incorrect email or password");
        }
        limits.failuresByEmail().reset(email);
        establishSession(authentication, http, response);
        UserPrincipal principal = (UserPrincipal) authentication.getPrincipal();
        User user = users.findById(principal.id()).orElseThrow();
        user.recordLogin(clock.instant());
        return UserDto.from(user);
    }

    private Authentication authenticate(String email, String password) {
        return authenticationManager.authenticate(UsernamePasswordAuthenticationToken.unauthenticated(email, password));
    }

    /**
     * Stores the authentication in the HTTP session. The session strategy rotates the session id
     * (session-fixation protection) and regenerates the CSRF token.
     */
    private void establishSession(Authentication authentication, HttpServletRequest request,
            HttpServletResponse response) {
        sessionStrategy.onAuthentication(authentication, request, response);
        SecurityContext context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(authentication);
        SecurityContextHolder.setContext(context);
        securityContextRepository.saveContext(context, request, response);
    }
}
