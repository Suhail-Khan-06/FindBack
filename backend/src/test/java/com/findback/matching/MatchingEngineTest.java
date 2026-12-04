package com.findback.matching;

import static com.findback.matching.Items.found;
import static com.findback.matching.Items.lost;
import static org.assertj.core.api.Assertions.assertThat;

import com.findback.report.Category;
import com.findback.report.ItemColor;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;
import org.junit.jupiter.api.Test;

class MatchingEngineTest {

    private final MatchingEngine engine = new MatchingEngine(MatchingSettings.defaults());

    @Test
    void ranksTheTrueMatchAboveSimilarDistractors() {
        MatchableItem subject = lost(1).category(Category.BAGS).color(ItemColor.BLUE).brand("Wildcraft")
                .title("Blue Wildcraft backpack").description("Laptop sleeve, physics notebook and a red keychain")
                .place("LIBRARY").build();
        List<MatchableItem> candidates = List.of(
                found(10).category(Category.BAGS).color(ItemColor.BLACK).brand("Skybags").title("Black backpack")
                        .description("Backpack with water bottle").place("CANTEEN").hoursAfterT0(20).build(),
                found(11).category(Category.BAGS).color(ItemColor.BLUE).brand("Wildcraft").title("Blue bag")
                        .description("Wildcraft backpack with notebook inside and keychain").place("CAFE")
                        .hoursAfterT0(3).build(),
                found(12).category(Category.BAGS).color(ItemColor.BLUE).title("Blue sling bag")
                        .description("Small sling bag with earphones").place("HOSTEL_1").hoursAfterT0(200).build());
        List<MatchingEngine.RankedMatch> ranked = engine.rankAll(subject, candidates);
        assertThat(ranked).extracting(m -> m.candidate().id()).first().isEqualTo(11L);
    }

    @Test
    void ignoresSameTypeIncompatibleCategoryAndOutOfWindowReports() {
        MatchableItem subject = lost(1).build();
        List<MatchableItem> candidates = List.of(
                lost(2).build(),
                found(3).category(Category.BOOKS).build(),
                found(4).hoursAfterT0(-48).build(),
                found(5).hoursAfterT0(24 * 40).build(),
                found(6).hoursAfterT0(4).build());
        assertThat(engine.rankAll(subject, candidates)).extracting(m -> m.candidate().id()).containsExactly(6L);
    }

    @Test
    void foundSubjectsAreMatchedAgainstLostReports() {
        MatchableItem subject = found(1).hoursAfterT0(5).build();
        assertThat(engine.rankAll(subject, List.of(lost(2).build(), found(3).build())))
                .extracting(m -> m.result().lostId(), m -> m.result().foundId())
                .containsExactly(org.assertj.core.groups.Tuple.tuple(2L, 1L));
    }

    @Test
    void tiesAreBrokenByTimeGapThenId() {
        MatchableItem subject = lost(1).build();
        // Identical content and timing except id and (for 30) a larger, still full-score gap.
        List<MatchableItem> candidates = new ArrayList<>(List.of(
                found(30).hoursAfterT0(5).build(),
                found(20).hoursAfterT0(2).build(),
                found(10).hoursAfterT0(2).build()));
        for (long seed = 0; seed < 5; seed++) {
            Collections.shuffle(candidates, new Random(seed));
            assertThat(engine.rankAll(subject, candidates)).extracting(m -> m.candidate().id())
                    .containsExactly(10L, 20L, 30L);
        }
    }

    @Test
    void suggestionsRespectThresholdAndLimit() {
        MatchingEngine strict = new MatchingEngine(new MatchingSettings(30, 24, 800, 72, 0.9, 1));
        MatchableItem subject = lost(1).color(ItemColor.BLACK).build();
        List<MatchableItem> candidates = List.of(
                found(2).color(ItemColor.BLACK).hoursAfterT0(1).build(),
                found(3).color(ItemColor.BLACK).hoursAfterT0(2).build(),
                found(4).color(ItemColor.WHITE).title("Pencil box").description("Plastic geometry box")
                        .category(Category.OTHER).place("HOSTEL_1").hoursAfterT0(300).build());
        assertThat(strict.suggest(subject, candidates)).extracting(m -> m.candidate().id()).containsExactly(2L);
    }
}
