package com.findback.auth;

import com.findback.common.ApiException;
import com.findback.user.UserDto;
import com.findback.user.UserRepository;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/auth")
@Tag(name = "Authentication")
public class AuthController {

    private final AuthService authService;
    private final UserRepository users;

    public AuthController(AuthService authService, UserRepository users) {
        this.authService = authService;
        this.users = users;
    }

    @GetMapping("/csrf")
    @Operation(summary = "Issue a CSRF token (also set as the XSRF-TOKEN cookie)")
    public Map<String, String> csrf(CsrfToken token) {
        return Map.of("headerName", token.getHeaderName(), "token", token.getToken());
    }

    @PostMapping("/register")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Create an account and sign in")
    public UserDto register(@Valid @RequestBody AuthRequests.Register request, HttpServletRequest http,
            HttpServletResponse response) {
        return authService.register(request, http, response);
    }

    @PostMapping("/login")
    @Operation(summary = "Sign in with email and password (starts a session)")
    public UserDto login(@Valid @RequestBody AuthRequests.Login request, HttpServletRequest http,
            HttpServletResponse response) {
        return authService.login(request, http, response);
    }

    public record SessionState(boolean authenticated, UserDto user) {}

    @GetMapping("/session")
    @Operation(summary = "Current session state; always 200, so the web app can check sign-in without a 401")
    public SessionState session(@AuthenticationPrincipal UserPrincipal principal) {
        if (principal == null) {
            return new SessionState(false, null);
        }
        return users.findById(principal.id()).map(u -> new SessionState(true, UserDto.from(u)))
                .orElse(new SessionState(false, null));
    }

    @GetMapping("/me")
    @Operation(summary = "The currently signed-in user (401 when anonymous)")
    public UserDto me(@AuthenticationPrincipal UserPrincipal principal) {
        if (principal == null) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "UNAUTHENTICATED", "Not signed in");
        }
        return users.findById(principal.id()).map(UserDto::from)
                .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "UNAUTHENTICATED", "Not signed in"));
    }
}
