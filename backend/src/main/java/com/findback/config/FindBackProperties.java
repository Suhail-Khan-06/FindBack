package com.findback.config;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

/** Typed application settings bound from the {@code findback.*} namespace. */
@ConfigurationProperties(prefix = "findback")
public record FindBackProperties(Storage storage, Demo demo, Security security, Matching matching) {

    public record Storage(String type, String localDir) {}

    public record Demo(boolean seed, boolean readOnly) {}

    public record Security(int loginMaxFailures, Duration loginWindow, int registrationsPerIpPerHour) {}

    /**
     * Matching engine tuning. See docs/MATCHING_ALGORITHM.md for the meaning of each parameter.
     */
    public record Matching(int maxDaysAfterLoss, int reportingToleranceHours, int maxLocationDistanceMeters,
            int timeHalfLifeHours, double minSuggestionScore, int maxSuggestions) {}
}
