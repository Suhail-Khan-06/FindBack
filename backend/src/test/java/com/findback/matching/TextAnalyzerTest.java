package com.findback.matching;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class TextAnalyzerTest {

    @Test
    void normalizesCaseAndAccents() {
        assertThat(TextAnalyzer.normalize("Café NOIR Wallét")).isEqualTo("cafe noir wallet");
    }

    @Test
    void removesStopWordsAndLostAndFoundBoilerplate() {
        assertThat(TextAnalyzer.tokens("I lost my black wallet near the library"))
                .containsExactly("black", "wallet", "library");
    }

    @Test
    void stemsPluralsConservatively() {
        assertThat(TextAnalyzer.stem("keys")).isEqualTo("key");
        assertThat(TextAnalyzer.stem("batteries")).isEqualTo("battery");
        assertThat(TextAnalyzer.stem("watches")).isEqualTo("watch");
        assertThat(TextAnalyzer.stem("glass")).isEqualTo("glass");
        assertThat(TextAnalyzer.stem("red")).isEqualTo("red");
        assertThat(TextAnalyzer.stem("campus")).isEqualTo("campus");
    }

    @Test
    void canonicalisesSynonyms() {
        assertThat(TextAnalyzer.tokens("AirPods")).containsExactly("earphone");
        assertThat(TextAnalyzer.tokens("wireless earbuds")).containsExactly("wireless", "earphone");
        assertThat(TextAnalyzer.tokens("Grey backpack")).containsExactly("grey", "bag");
        assertThat(TextAnalyzer.tokens("gray purse")).containsExactly("grey", "wallet");
    }

    @Test
    void splitsOnPunctuationAndKeepsDigits() {
        assertThat(TextAnalyzer.tokens("HP-15 laptop, 2nd floor")).containsExactly("hp", "15", "laptop", "2nd", "floor");
    }

    @Test
    void emptyAndNullInputsYieldNoTokens() {
        assertThat(TextAnalyzer.tokens(null)).isEmpty();
        assertThat(TextAnalyzer.tokens("  the of a  ")).isEmpty();
    }
}
