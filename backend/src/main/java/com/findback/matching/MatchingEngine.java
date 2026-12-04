package com.findback.matching;

import com.findback.report.ReportType;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;

/**
 * Ranks candidate reports for a subject report. Pure and deterministic: identical inputs always yield
 * identical output order.
 *
 * <p>Ordering: score (desc) → absolute time gap (asc) → candidate id (asc).
 */
public class MatchingEngine {

    public record RankedMatch(MatchableItem candidate, MatchResult result) {}

    static final Comparator<RankedMatch> RANKING = Comparator
            .comparingDouble((RankedMatch m) -> m.result().score()).reversed()
            .thenComparingDouble(m -> Math.abs(m.result().hoursBetween()))
            .thenComparing(m -> m.candidate().id(), Comparator.nullsLast(Comparator.naturalOrder()));

    private final MatchScorer scorer;
    private final MatchingSettings settings;

    public MatchingEngine(MatchingSettings settings) {
        this.settings = settings;
        this.scorer = new MatchScorer(settings);
    }

    public MatchingSettings settings() {
        return settings;
    }

    /** All plausible candidates, scored and ranked, without a threshold (used by evaluation). */
    public List<RankedMatch> rankAll(MatchableItem subject, Collection<MatchableItem> candidates) {
        return candidates.stream()
                .filter(c -> c.type() == subject.type().opposite())
                .filter(c -> !Objects.equals(c.id(), subject.id()))
                .map(c -> {
                    MatchableItem lost = subject.type() == ReportType.LOST ? subject : c;
                    MatchableItem found = subject.type() == ReportType.LOST ? c : subject;
                    return scorer.isCandidate(lost, found) ? new RankedMatch(c, scorer.score(lost, found)) : null;
                })
                .filter(Objects::nonNull)
                .sorted(RANKING)
                .toList();
    }

    /** Suggestions shown to users: ranked, at or above the minimum score, capped in number. */
    public List<RankedMatch> suggest(MatchableItem subject, Collection<MatchableItem> candidates) {
        return rankAll(subject, candidates).stream()
                .filter(m -> m.result().score() >= settings.minSuggestionScore())
                .limit(settings.maxSuggestions())
                .toList();
    }
}
