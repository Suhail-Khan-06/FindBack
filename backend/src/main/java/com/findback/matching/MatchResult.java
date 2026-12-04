package com.findback.matching;

import java.util.List;

/**
 * An explained score for one (LOST, FOUND) pair. The score is a ranking signal in [0, 1], not a
 * calibrated probability that the claimant owns the item.
 */
public record MatchResult(Long lostId, Long foundId, double score, Tier tier, Components components,
        List<String> matching, List<String> conflicting, List<String> unknown, String summary,
        double hoursBetween) {

    public enum Tier {
        STRONG("Strong potential match"),
        POSSIBLE("Possible match"),
        WEAK("Weak match");

        private final String label;

        Tier(String label) {
            this.label = label;
        }

        public String label() {
            return label;
        }

        static Tier of(double score) {
            if (score >= 0.75) {
                return STRONG;
            }
            return score >= 0.55 ? POSSIBLE : WEAK;
        }
    }

    /** Per-signal scores in [0, 1] before weighting, plus the category factor. */
    public record Components(double text, double location, double time, double attributes, double categoryFactor) {}
}
