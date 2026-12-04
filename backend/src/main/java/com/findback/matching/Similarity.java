package com.findback.matching;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;

/** Lightweight, explainable set and string similarity measures. */
public final class Similarity {

    /** Tokens shared exactly, plus pairs that differ by a single typo (e.g. "walet" ~ "wallet"). */
    public record Overlap(List<String> exact, List<String> fuzzy, int sizeA, int sizeB) {

        public int matches() {
            return exact.size() + fuzzy.size();
        }

        /** Sørensen–Dice coefficient, 2|A∩B| / (|A|+|B|), counting typo pairs as shared. */
        public double dice() {
            int total = sizeA + sizeB;
            return total == 0 ? 0.0 : 2.0 * matches() / total;
        }

        /** Jaccard index, |A∩B| / |A∪B|, counting typo pairs as shared. */
        public double jaccard() {
            int union = sizeA + sizeB - matches();
            return union == 0 ? 0.0 : (double) matches() / union;
        }
    }

    private static final int FUZZY_MIN_LENGTH = 5;

    private Similarity() {}

    public static double jaccard(Set<String> a, Set<String> b) {
        if (a.isEmpty() && b.isEmpty()) {
            return 0.0;
        }
        Set<String> intersection = new HashSet<>(a);
        intersection.retainAll(b);
        return (double) intersection.size() / (a.size() + b.size() - intersection.size());
    }

    /**
     * Deterministic overlap: iterates in sorted order so the same inputs always produce the same pairs.
     * Each token of B can be paired at most once.
     */
    public static Overlap overlap(Set<String> a, Set<String> b) {
        TreeSet<String> sortedA = new TreeSet<>(a);
        TreeSet<String> unmatchedB = new TreeSet<>(b);
        List<String> exact = new ArrayList<>();
        List<String> leftovers = new ArrayList<>();
        for (String token : sortedA) {
            if (unmatchedB.remove(token)) {
                exact.add(token);
            } else {
                leftovers.add(token);
            }
        }
        List<String> fuzzy = new ArrayList<>();
        for (String token : leftovers) {
            if (token.length() < FUZZY_MIN_LENGTH) {
                continue;
            }
            for (String candidate : unmatchedB) {
                if (candidate.length() >= FUZZY_MIN_LENGTH && levenshtein(token, candidate, 1) <= 1) {
                    fuzzy.add(token);
                    unmatchedB.remove(candidate);
                    break;
                }
            }
        }
        return new Overlap(List.copyOf(exact), List.copyOf(fuzzy), a.size(), b.size());
    }

    /** Levenshtein distance with early exit once it exceeds {@code limit} (returns limit + 1). */
    public static int levenshtein(String s, String t, int limit) {
        if (Math.abs(s.length() - t.length()) > limit) {
            return limit + 1;
        }
        int[] previous = new int[t.length() + 1];
        int[] current = new int[t.length() + 1];
        for (int j = 0; j <= t.length(); j++) {
            previous[j] = j;
        }
        for (int i = 1; i <= s.length(); i++) {
            current[0] = i;
            int rowMin = current[0];
            for (int j = 1; j <= t.length(); j++) {
                int cost = s.charAt(i - 1) == t.charAt(j - 1) ? 0 : 1;
                current[j] = Math.min(Math.min(current[j - 1] + 1, previous[j] + 1), previous[j - 1] + cost);
                rowMin = Math.min(rowMin, current[j]);
            }
            if (rowMin > limit) {
                return limit + 1;
            }
            int[] swap = previous;
            previous = current;
            current = swap;
        }
        return previous[t.length()];
    }
}
