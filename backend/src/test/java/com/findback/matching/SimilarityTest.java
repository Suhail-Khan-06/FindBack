package com.findback.matching;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import java.util.Set;
import org.junit.jupiter.api.Test;

class SimilarityTest {

    @Test
    void jaccardOfIdenticalDisjointAndPartialSets() {
        assertThat(Similarity.jaccard(Set.of("a", "b"), Set.of("a", "b"))).isEqualTo(1.0);
        assertThat(Similarity.jaccard(Set.of("a"), Set.of("b"))).isEqualTo(0.0);
        assertThat(Similarity.jaccard(Set.of("a", "b", "c"), Set.of("b", "c", "d"))).isCloseTo(0.5, within(1e-9));
        assertThat(Similarity.jaccard(Set.of(), Set.of())).isEqualTo(0.0);
    }

    @Test
    void diceCountsSharedTokens() {
        Similarity.Overlap overlap = Similarity.overlap(Set.of("black", "leather", "wallet"),
                Set.of("wallet", "black", "torn", "corner"));
        assertThat(overlap.exact()).containsExactly("black", "wallet");
        assertThat(overlap.dice()).isCloseTo(4.0 / 7.0, within(1e-9));
        assertThat(overlap.jaccard()).isCloseTo(2.0 / 5.0, within(1e-9));
    }

    @Test
    void toleratesSingleTyposInLongerWordsOnly() {
        Similarity.Overlap overlap = Similarity.overlap(Set.of("walet", "red"), Set.of("wallet", "rad"));
        assertThat(overlap.fuzzy()).containsExactly("walet");
        assertThat(overlap.matches()).isEqualTo(1);
    }

    @Test
    void levenshteinWithEarlyExit() {
        assertThat(Similarity.levenshtein("kitten", "sitting", 5)).isEqualTo(3);
        assertThat(Similarity.levenshtein("kitten", "sitting", 1)).isEqualTo(2);
        assertThat(Similarity.levenshtein("same", "same", 1)).isZero();
    }
}
