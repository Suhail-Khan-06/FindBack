package com.findback.user;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Creates the first administrator from FINDBACK_ADMIN_EMAIL / FINDBACK_ADMIN_PASSWORD when both are
 * set and no such account exists. Administrators can never be created through the public API.
 */
@Component
public class AdminBootstrap implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(AdminBootstrap.class);

    private final UserRepository users;
    private final PasswordEncoder passwordEncoder;
    private final String email;
    private final String password;

    public AdminBootstrap(UserRepository users, PasswordEncoder passwordEncoder,
            @Value("${findback.admin.email:}") String email, @Value("${findback.admin.password:}") String password) {
        this.users = users;
        this.passwordEncoder = passwordEncoder;
        this.email = email;
        this.password = password;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (email.isBlank() || password.isBlank()) {
            return;
        }
        if (password.length() < 12) {
            log.warn("FINDBACK_ADMIN_PASSWORD must be at least 12 characters; administrator not created");
            return;
        }
        String normalized = User.normalizeEmail(email);
        if (!users.existsByEmail(normalized)) {
            users.save(new User(normalized, passwordEncoder.encode(password), "Campus Moderator", Role.ADMIN));
            log.info("Created bootstrap administrator account");
        }
    }
}
