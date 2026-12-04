package com.findback.auth;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public final class AuthRequests {

    private AuthRequests() {}

    public record Register(
            @NotBlank(message = "Email is required") @Email(message = "Enter a valid email address")
            @Size(max = 254) String email,
            @NotBlank(message = "Name is required") @Size(min = 2, max = 60, message = "Name must be 2–60 characters")
            @Pattern(regexp = "^[\\p{L}][\\p{L} .'-]*$", message = "Name may contain letters, spaces, . ' and -")
            String displayName,
            // BCrypt only uses the first 72 bytes, so longer passwords are rejected rather than silently truncated.
            @NotBlank(message = "Password is required") @Size(min = 8, max = 72, message = "Password must be 8–72 characters")
            String password) {}

    public record Login(
            @NotBlank(message = "Email is required") @Size(max = 254) String email,
            @NotBlank(message = "Password is required") @Size(max = 72) String password) {}
}
