package com.findback.auth;

import com.findback.user.Role;
import com.findback.user.User;
import java.io.Serial;
import java.util.Collection;
import java.util.List;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;

/** Authenticated user stored in the HTTP session. Holds no mutable domain state. */
public record UserPrincipal(Long id, String email, String displayName, Role role, String passwordHash,
        boolean active) implements UserDetails {

    @Serial
    private static final long serialVersionUID = 1L;

    public static UserPrincipal from(User user) {
        return new UserPrincipal(user.getId(), user.getEmail(), user.getDisplayName(), user.getRole(),
                user.getPasswordHash(), user.isActive());
    }

    public boolean isAdmin() {
        return role == Role.ADMIN;
    }

    @Override
    public Collection<? extends GrantedAuthority> getAuthorities() {
        return List.of(new SimpleGrantedAuthority("ROLE_" + role.name()));
    }

    @Override
    public String getPassword() {
        return passwordHash;
    }

    @Override
    public String getUsername() {
        return email;
    }

    @Override
    public boolean isAccountNonLocked() {
        return active;
    }

    /** Never print the password hash in logs. */
    @Override
    public String toString() {
        return "UserPrincipal[id=" + id + ", role=" + role + "]";
    }
}
