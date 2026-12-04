package com.findback.matching;

import static com.findback.matching.MatchingSettings.BRAND_SHARE;
import static com.findback.matching.MatchingSettings.COLOR_SHARE;
import static com.findback.matching.MatchingSettings.NEUTRAL;
import static com.findback.matching.MatchingSettings.RELATED_CATEGORY_FACTOR;
import static com.findback.matching.MatchingSettings.TEXT_SATURATION;
import static com.findback.matching.MatchingSettings.TIME_GRACE_HOURS;
import static com.findback.matching.MatchingSettings.UNKNOWN_TIME_WIDENING_HOURS;
import static com.findback.matching.MatchingSettings.WEIGHT_ATTRIBUTES;
import static com.findback.matching.MatchingSettings.WEIGHT_LOCATION;
import static com.findback.matching.MatchingSettings.WEIGHT_TEXT;
import static com.findback.matching.MatchingSettings.WEIGHT_TIME;

import com.findback.report.Category;
import com.findback.report.ItemColor;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Scores one LOST/FOUND pair:
 *
 * <pre>
 *   score = categoryFactor × (0.35·text + 0.25·location + 0.20·time + 0.20·attributes)
 * </pre>
 *
 * Every component is in [0, 1]. Components that cannot be evaluated (missing brand, unknown place)
 * score {@link MatchingSettings#NEUTRAL} rather than 1, so sparse reports are never inflated above
 * reports with confirmed agreement. See docs/MATCHING_ALGORITHM.md for the full specification.
 */
public class MatchScorer {

    private final MatchingSettings settings;

    public MatchScorer(MatchingSettings settings) {
        this.settings = settings;
    }

    /** Effective hours of reporting uncertainty for this pair. */
    public double toleranceHours(MatchableItem lost, MatchableItem found) {
        int widening = (lost.timeKnown() ? 0 : UNKNOWN_TIME_WIDENING_HOURS)
                + (found.timeKnown() ? 0 : UNKNOWN_TIME_WIDENING_HOURS);
        return settings.reportingToleranceHours() + widening;
    }

    /** Hard constraints; pairs failing them are never scored. */
    public boolean isCandidate(MatchableItem lost, MatchableItem found) {
        if (!lost.category().isCompatibleWith(found.category())) {
            return false;
        }
        double hours = hoursBetween(lost, found);
        return hours >= -toleranceHours(lost, found) && hours <= settings.maxDaysAfterLoss() * 24.0;
    }

    public MatchResult score(MatchableItem lost, MatchableItem found) {
        Explanation explanation = new Explanation();
        double categoryFactor = categoryFactor(lost, found, explanation);
        double text = textScore(lost, found, explanation);
        double location = locationScore(lost, found, explanation);
        double time = timeScore(lost, found, explanation);
        double attributes = attributeScore(lost, found, explanation);

        double weighted = WEIGHT_TEXT * text + WEIGHT_LOCATION * location + WEIGHT_TIME * time
                + WEIGHT_ATTRIBUTES * attributes;
        double score = round(categoryFactor * weighted);
        MatchResult.Tier tier = MatchResult.Tier.of(score);
        MatchResult.Components components = new MatchResult.Components(round(text), round(location), round(time),
                round(attributes), categoryFactor);
        return new MatchResult(lost.id(), found.id(), score, tier, components, List.copyOf(explanation.matching),
                List.copyOf(explanation.conflicting), List.copyOf(explanation.unknown),
                summary(tier, categoryFactor, components), hoursBetween(lost, found));
    }

    // --- Components -------------------------------------------------------------------------------

    private static double categoryFactor(MatchableItem lost, MatchableItem found, Explanation out) {
        if (lost.category() == found.category()) {
            out.matching.add("Same category (" + label(lost.category()) + ")");
            return 1.0;
        }
        out.conflicting.add("Different but related categories (" + label(lost.category()) + " / "
                + label(found.category()) + ")");
        return RELATED_CATEGORY_FACTOR;
    }

    private static double textScore(MatchableItem lost, MatchableItem found, Explanation out) {
        Set<String> lostTokens = TextAnalyzer.tokens(lost.title() + " " + lost.description());
        Set<String> foundTokens = TextAnalyzer.tokens(found.title() + " " + found.description());
        if (lostTokens.isEmpty() || foundTokens.isEmpty()) {
            out.unknown.add("Description too short to compare");
            return NEUTRAL;
        }
        Similarity.Overlap overlap = Similarity.overlap(lostTokens, foundTokens);
        double score = Math.min(1.0, overlap.dice() / TEXT_SATURATION);
        String shared = Stream.concat(overlap.exact().stream(), overlap.fuzzy().stream().map(t -> t + "~"))
                .limit(6).collect(Collectors.joining(", "));
        if (score >= 0.6) {
            out.matching.add("Similar description (shared: " + shared + ")");
        } else if (score >= 0.25) {
            out.matching.add("Some shared description words (" + shared + ")");
        } else {
            out.conflicting.add("Descriptions have little in common");
        }
        return score;
    }

    private double locationScore(MatchableItem lost, MatchableItem found, Explanation out) {
        if (lost.location() == null || found.location() == null) {
            out.unknown.add("Location not specified");
            return NEUTRAL;
        }
        if (lost.location().getCode().equals(found.location().getCode()) && lost.location().hasCoordinates()) {
            out.matching.add("Same location (" + lost.location().getName() + ")");
            return 1.0;
        }
        Double distance = lost.location().distanceTo(found.location());
        if (distance == null) {
            out.unknown.add("Exact location not known on one report");
            return NEUTRAL;
        }
        double score = Math.max(0.0, 1.0 - distance / settings.maxLocationDistanceMeters());
        String places = lost.location().getName() + " / " + found.location().getName();
        long metres = Math.round(distance / 10.0) * 10;
        if (score >= 0.6) {
            out.matching.add("Nearby locations (" + places + ", ~" + metres + " m apart)");
        } else if (score > 0) {
            out.conflicting.add("Locations some distance apart (" + places + ", ~" + metres + " m)");
        } else {
            out.conflicting.add("Locations far apart (" + places + ", ~" + metres + " m)");
        }
        return score;
    }

    private double timeScore(MatchableItem lost, MatchableItem found, Explanation out) {
        double hours = hoursBetween(lost, found);
        double tolerance = toleranceHours(lost, found);
        if (hours < 0) {
            // Found "before" it was lost: only possible through reporting imprecision.
            double score = 1.0 - 0.5 * Math.min(1.0, -hours / tolerance);
            String text = "Found time is slightly before the reported loss time (within reporting uncertainty)";
            (score >= 0.75 ? out.matching : out.conflicting).add(text);
            return score;
        }
        double grace = TIME_GRACE_HOURS + (lost.timeKnown() && found.timeKnown() ? 0 : UNKNOWN_TIME_WIDENING_HOURS);
        double excess = Math.max(0.0, hours - grace);
        double score = Math.pow(0.5, excess / settings.timeHalfLifeHours());
        String when = hours < 1 ? "Found within an hour of the loss" : "Found " + describeDelay(hours) + " after it was lost";
        if (score >= 0.5) {
            out.matching.add(when);
        } else {
            out.conflicting.add(when);
        }
        return score;
    }

    private static double attributeScore(MatchableItem lost, MatchableItem found, Explanation out) {
        double color = colorScore(lost.color(), found.color(), out);
        double brand = brandScore(lost.brand(), found.brand(), out);
        return COLOR_SHARE * color + BRAND_SHARE * brand;
    }

    static double colorScore(ItemColor a, ItemColor b, Explanation out) {
        if (a == null || b == null) {
            out.unknown.add("Colour not given on " + (a == null && b == null ? "either report" : "one report"));
            return NEUTRAL;
        }
        if (a == b) {
            out.matching.add("Same colour (" + label(a) + ")");
            return 1.0;
        }
        if (a.isRelatedTo(b) || a == ItemColor.MULTICOLOR || b == ItemColor.MULTICOLOR) {
            out.matching.add("Similar colour (" + label(a) + " / " + label(b) + ")");
            return 0.5;
        }
        out.conflicting.add("Different colour (" + label(a) + " vs " + label(b) + ")");
        return 0.0;
    }

    static double brandScore(String a, String b, Explanation out) {
        String left = normalizeBrand(a);
        String right = normalizeBrand(b);
        if (left.isEmpty() || right.isEmpty()) {
            out.unknown.add("Brand not given on " + (left.isEmpty() && right.isEmpty() ? "either report" : "one report"));
            return NEUTRAL;
        }
        if (left.equals(right)) {
            out.matching.add("Same brand (" + a.strip() + ")");
            return 1.0;
        }
        boolean contains = (left.length() >= 3 && right.contains(left)) || (right.length() >= 3 && left.contains(right));
        boolean typo = Math.min(left.length(), right.length()) >= 4 && Similarity.levenshtein(left, right, 1) <= 1;
        if (contains || typo) {
            out.matching.add("Similar brand (" + a.strip() + " / " + b.strip() + ")");
            return 0.8;
        }
        out.conflicting.add("Different brand (" + a.strip() + " vs " + b.strip() + ")");
        return 0.0;
    }

    // --- Helpers ----------------------------------------------------------------------------------

    static double hoursBetween(MatchableItem lost, MatchableItem found) {
        return Duration.between(lost.occurredAt(), found.occurredAt()).toMinutes() / 60.0;
    }

    private static String summary(MatchResult.Tier tier, double categoryFactor, MatchResult.Components c) {
        List<String> reasons = new ArrayList<>();
        if (categoryFactor == 1.0) {
            reasons.add("same category");
        }
        if (c.text() >= 0.6) {
            reasons.add("similar description");
        }
        if (c.location() >= 0.99) {
            reasons.add("same location");
        } else if (c.location() >= 0.6) {
            reasons.add("nearby location");
        }
        if (c.time() >= 0.7) {
            reasons.add("found within the expected time window");
        }
        if (c.attributes() >= 0.75) {
            reasons.add("matching colour and brand details");
        }
        if (reasons.isEmpty()) {
            return tier.label() + ": few attributes agree.";
        }
        return tier.label() + ": " + joinWithAnd(reasons) + ".";
    }

    private static String joinWithAnd(List<String> parts) {
        if (parts.size() == 1) {
            return parts.getFirst();
        }
        return String.join(", ", parts.subList(0, parts.size() - 1)) + " and " + parts.getLast();
    }

    private static String describeDelay(double hours) {
        if (hours < 1) {
            return "within an hour";
        }
        if (hours < 24) {
            long h = Math.round(hours);
            return h + (h == 1 ? " hour" : " hours");
        }
        long days = Math.round(hours / 24);
        return days + (days == 1 ? " day" : " days");
    }

    private static String normalizeBrand(String brand) {
        return brand == null ? "" : TextAnalyzer.normalize(brand).replaceAll("[^a-z0-9]", "");
    }

    static String label(Enum<?> value) {
        String text = value.name().replace('_', ' ').toLowerCase(Locale.ROOT);
        if (value == Category.ID_CARDS) {
            return "ID cards";
        }
        return Character.toUpperCase(text.charAt(0)) + text.substring(1);
    }

    private static double round(double value) {
        return Math.round(value * 10_000.0) / 10_000.0;
    }

    /** Mutable collector for human-readable reasons, filled while scoring. */
    static final class Explanation {
        final List<String> matching = new ArrayList<>();
        final List<String> conflicting = new ArrayList<>();
        final List<String> unknown = new ArrayList<>();
    }
}
