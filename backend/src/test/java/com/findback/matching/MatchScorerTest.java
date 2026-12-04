package com.findback.matching;

import static com.findback.matching.Items.found;
import static com.findback.matching.Items.lost;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import com.findback.report.Category;
import com.findback.report.ItemColor;
import org.junit.jupiter.api.Test;

class MatchScorerTest {

    private final MatchScorer scorer = new MatchScorer(MatchingSettings.defaults());

    @Test
    void identicalReportsScoreNearlyOne() {
        MatchableItem l = lost(1).brand("Woodland").color(ItemColor.BLACK).build();
        MatchableItem f = found(2).brand("Woodland").color(ItemColor.BLACK).hoursAfterT0(2).build();
        MatchResult result = scorer.score(l, f);
        assertThat(result.score()).isEqualTo(1.0);
        assertThat(result.tier()).isEqualTo(MatchResult.Tier.STRONG);
        assertThat(result.conflicting()).isEmpty();
        assertThat(result.summary()).startsWith("Strong potential match: same category, similar description");
    }

    @Test
    void weightsFollowTheDocumentedFormula() {
        // Text identical (1.0), same place (1.0), 2h apart (1.0), colour conflict + brand missing (0.6*0 + 0.4*0.5).
        MatchableItem l = lost(1).color(ItemColor.BLACK).build();
        MatchableItem f = found(2).color(ItemColor.BROWN).hoursAfterT0(2).build();
        MatchResult result = scorer.score(l, f);
        assertThat(result.components().attributes()).isCloseTo(0.2, within(1e-9));
        assertThat(result.score()).isCloseTo(0.35 + 0.25 + 0.20 + 0.20 * 0.2, within(1e-4));
        assertThat(result.conflicting()).contains("Different colour (Black vs Brown)");
    }

    @Test
    void missingAttributesAreNeutralNotFavourable() {
        MatchableItem sparse = found(2).hoursAfterT0(2).build();
        MatchableItem confirmed = found(3).color(ItemColor.BLACK).brand("Woodland").hoursAfterT0(2).build();
        MatchableItem l = lost(1).color(ItemColor.BLACK).brand("Woodland").build();
        MatchResult sparseResult = scorer.score(l, sparse);
        assertThat(sparseResult.components().attributes()).isEqualTo(MatchingSettings.NEUTRAL);
        assertThat(sparseResult.unknown()).contains("Colour not given on one report", "Brand not given on one report");
        assertThat(sparseResult.score()).isLessThan(scorer.score(l, confirmed).score());
        // ...but a missing attribute is still better than a contradicting one.
        MatchableItem contradicting = found(4).color(ItemColor.WHITE).brand("Puma").hoursAfterT0(2).build();
        assertThat(sparseResult.score()).isGreaterThan(scorer.score(l, contradicting).score());
    }

    @Test
    void relatedColoursAndBrandVariantsEarnPartialCredit() {
        MatchScorer.Explanation out = new MatchScorer.Explanation();
        assertThat(MatchScorer.colorScore(ItemColor.GREY, ItemColor.SILVER, out)).isEqualTo(0.5);
        assertThat(MatchScorer.colorScore(ItemColor.MULTICOLOR, ItemColor.RED, out)).isEqualTo(0.5);
        assertThat(MatchScorer.brandScore("Apple", "apple airpods", out)).isEqualTo(0.8);
        assertThat(MatchScorer.brandScore("Samsng", "Samsung", out)).isEqualTo(0.8);
        assertThat(MatchScorer.brandScore("boAt", "BOAT", out)).isEqualTo(1.0);
        assertThat(MatchScorer.brandScore("Sony", "JBL", out)).isEqualTo(0.0);
    }

    @Test
    void locationScoreDecaysLinearlyWithDistance() {
        MatchableItem l = lost(1).place("LIBRARY").build();
        assertThat(scorer.score(l, found(2).place("LIBRARY").build()).components().location()).isEqualTo(1.0);
        // Library (320,220) to Café (250,300): ~106 m → 1 - 106/800.
        assertThat(scorer.score(l, found(3).place("CAFE").build()).components().location())
                .isCloseTo(1 - Math.hypot(70, 80) / 800, within(1e-4));
        // Library to Hostel Block 1: ~634 m → small but positive.
        assertThat(scorer.score(l, found(4).place("HOSTEL_1").build()).components().location())
                .isBetween(0.15, 0.25);
        MatchResult unknownPlace = scorer.score(l, found(5).place("OTHER").build());
        assertThat(unknownPlace.components().location()).isEqualTo(MatchingSettings.NEUTRAL);
    }

    @Test
    void timeScoreIsFullWithinGraceThenHalvesEveryHalfLife() {
        MatchableItem l = lost(1).build();
        assertThat(scorer.score(l, found(2).hoursAfterT0(5).build()).components().time()).isEqualTo(1.0);
        assertThat(scorer.score(l, found(3).hoursAfterT0(6 + 72).build()).components().time())
                .isCloseTo(0.5, within(1e-4));
        assertThat(scorer.score(l, found(4).hoursAfterT0(6 + 144).build()).components().time())
                .isCloseTo(0.25, within(1e-4));
    }

    @Test
    void foundSlightlyBeforeTheLossIsToleratedButPenalised() {
        MatchableItem l = lost(1).build();
        MatchResult result = scorer.score(l, found(2).hoursAfterT0(-12).build());
        assertThat(result.components().time()).isCloseTo(0.75, within(1e-4));
    }

    @Test
    void candidateFilterEnforcesChronologyCategoryAndWindow() {
        MatchableItem l = lost(1).build();
        assertThat(scorer.isCandidate(l, found(2).hoursAfterT0(-23).build())).isTrue();
        assertThat(scorer.isCandidate(l, found(3).hoursAfterT0(-25).build())).isFalse();
        assertThat(scorer.isCandidate(lost(4).timeUnknown().build(), found(5).hoursAfterT0(-30).build())).isTrue();
        assertThat(scorer.isCandidate(l, found(6).hoursAfterT0(30 * 24 + 1).build())).isFalse();
        assertThat(scorer.isCandidate(l, found(7).category(Category.KEYS).build())).isFalse();
        assertThat(scorer.isCandidate(l, found(8).category(Category.ID_CARDS).build())).isTrue();
        assertThat(scorer.isCandidate(l, found(9).category(Category.OTHER).build())).isTrue();
    }

    @Test
    void relatedCategoriesArePenalised() {
        MatchableItem l = lost(1).build();
        MatchResult same = scorer.score(l, found(2).build());
        MatchResult related = scorer.score(l, found(3).category(Category.ID_CARDS).build());
        assertThat(related.components().categoryFactor()).isEqualTo(MatchingSettings.RELATED_CATEGORY_FACTOR);
        assertThat(related.score()).isCloseTo(same.score() * 0.9, within(1e-4));
    }

    @Test
    void synonymsAndTyposStillProduceTextSimilarity() {
        MatchableItem l = lost(1).category(Category.ELECTRONICS).title("White AirPods")
                .description("Apple airpods in a white charging case with a small scratch").build();
        MatchableItem f = found(2).category(Category.ELECTRONICS).title("Earbuds in case")
                .description("White wireless earbuds, charging case is scratched").build();
        MatchResult result = scorer.score(l, f);
        assertThat(result.components().text()).isGreaterThan(0.6);
        assertThat(result.matching()).anyMatch(s -> s.contains("earphone"));
    }

    @Test
    void scoringIsDeterministic() {
        MatchableItem l = lost(1).color(ItemColor.BLUE).brand("Wildcraft").category(Category.BAGS)
                .title("Blue backpack").description("Wildcraft bag with laptop sleeve and a keychain").build();
        MatchableItem f = found(2).color(ItemColor.PURPLE).category(Category.BAGS).place("CAFE").hoursAfterT0(30)
                .title("Bag found").description("Navy rucksack with laptop compartment").build();
        MatchResult first = scorer.score(l, f);
        for (int i = 0; i < 20; i++) {
            assertThat(scorer.score(l, f)).isEqualTo(first);
        }
    }
}
