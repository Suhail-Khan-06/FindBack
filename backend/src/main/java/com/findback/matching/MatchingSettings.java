package com.findback.matching;

import com.findback.config.FindBackProperties;

/**
 * Tunable parameters of the matching engine. Weights are fixed by design (documented in
 * docs/MATCHING_ALGORITHM.md); windows and thresholds come from configuration.
 */
public record MatchingSettings(int maxDaysAfterLoss, int reportingToleranceHours, int maxLocationDistanceMeters,
        int timeHalfLifeHours, double minSuggestionScore, int maxSuggestions) {

    public static final double WEIGHT_TEXT = 0.35;
    public static final double WEIGHT_LOCATION = 0.25;
    public static final double WEIGHT_TIME = 0.20;
    public static final double WEIGHT_ATTRIBUTES = 0.20;

    /** Score for a component that cannot be evaluated: halfway between agreement (1) and contradiction (0). */
    public static final double NEUTRAL = 0.5;
    /** Dice similarity at which two independently written descriptions count as fully similar. */
    public static final double TEXT_SATURATION = 0.6;
    /** Finding an item within this many hours of the loss earns the full time score. */
    public static final int TIME_GRACE_HOURS = 6;
    /** Extra uncertainty (hours) added for each report whose time of day is unknown. */
    public static final int UNKNOWN_TIME_WIDENING_HOURS = 12;
    /** Multiplier applied when categories are related (e.g. Wallets / ID cards) rather than identical. */
    public static final double RELATED_CATEGORY_FACTOR = 0.9;
    public static final double COLOR_SHARE = 0.6;
    public static final double BRAND_SHARE = 0.4;

    public static MatchingSettings from(FindBackProperties.Matching m) {
        return new MatchingSettings(m.maxDaysAfterLoss(), m.reportingToleranceHours(), m.maxLocationDistanceMeters(),
                m.timeHalfLifeHours(), m.minSuggestionScore(), m.maxSuggestions());
    }

    public static MatchingSettings defaults() {
        return new MatchingSettings(30, 24, 800, 72, 0.55, 10);
    }
}
