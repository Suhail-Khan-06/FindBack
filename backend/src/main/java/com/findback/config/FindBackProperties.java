package com.findback.config;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

/** Typed application settings bound from the {@code findback.*} namespace. */
@ConfigurationProperties(prefix = "findback")
public record FindBackProperties(String campusTimeZone, Storage storage, Demo demo, Security security,
        Matching matching, Admin admin) {

    public record Admin(String email, String password) {}

    public java.time.ZoneId zoneId() {
        return java.time.ZoneId.of(campusTimeZone == null ? "UTC" : campusTimeZone);
    }

    public record Storage(String type, String localDir) {}

    public record Demo(boolean seed, boolean readOnly) {}

    public record Security(int loginMaxFailures, Duration loginWindow, int registrationsPerIpPerHour) {}

    /**
     * Matching engine tuning. See docs/MATCHING_ALGORITHM.md for the meaning of each parameter.
     */
    public record Matching(int maxDaysAfterLoss, int reportingToleranceHours, int maxLocationDistanceMeters,
            int timeHalfLifeHours, double minSuggestionScore, int maxSuggestions) {}
}
