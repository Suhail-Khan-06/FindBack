package com.findback.auth;

import com.findback.config.FindBackProperties;
import java.time.Clock;
import java.time.Duration;
import org.springframework.stereotype.Component;

/** The authentication rate-limit buckets, held in one bean so they can be inspected and reset. */
@Component
public class AuthRateLimits {

    private final FindBackProperties.Security config;
    private final Clock clock;
    private AttemptRateLimiter failuresByEmail;
    private AttemptRateLimiter failuresByIp;
    private AttemptRateLimiter registrationsByIp;

    public AuthRateLimits(FindBackProperties properties, Clock clock) {
        this.config = properties.security();
        this.clock = clock;
        reset();
    }

    /** Clears all counters (used by tests and on restart). */
    public final synchronized void reset() {
        failuresByEmail = new AttemptRateLimiter(config.loginMaxFailures(), config.loginWindow(), clock);
        // An IP may legitimately host many users (campus NAT), so its budget is larger.
        failuresByIp = new AttemptRateLimiter(config.loginMaxFailures() * 6, config.loginWindow(), clock);
        registrationsByIp = new AttemptRateLimiter(config.registrationsPerIpPerHour(), Duration.ofHours(1), clock);
    }

    public AttemptRateLimiter failuresByEmail() {
        return failuresByEmail;
    }

    public AttemptRateLimiter failuresByIp() {
        return failuresByIp;
    }

    public AttemptRateLimiter registrationsByIp() {
        return registrationsByIp;
    }
}
