package com.hsp.common.contact;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

/** SEC-26 and BUG-4: who finds a number by which text (F-002 design section 0, note of 2026-12-12). */
class MobileSearchTest {

    @Test
    void withoutTheRightOnlyTheLastFourDigitsOrFewerAreSearched() {
        assertThat(MobileSearch.pattern("5678", false)).isEqualTo("%5678");
        assertThat(MobileSearch.pattern("78", false)).isEqualTo("%78");
        assertThat(MobileSearch.pattern("7", false)).isEqualTo("%7");
        assertThat(MobileSearch.pattern("56 78", false)).isEqualTo("%5678");
        assertThat(MobileSearch.pattern("+91", false)).isEqualTo("%91");
    }

    @Test
    void withoutTheRightAFullNumberInAnyFormAndAnythingOverFourDigitsIsNotSearched() {
        assertThat(MobileSearch.pattern("45678", false)).isEmpty();
        assertThat(MobileSearch.pattern("981234567", false)).isEmpty();
        assertThat(MobileSearch.pattern("9812345678", false)).isEmpty();
        assertThat(MobileSearch.pattern("+91 98123-45678", false)).isEmpty();
        assertThat(MobileSearch.pattern("09812345678", false)).isEmpty();
        assertThat(MobileSearch.pattern("919812345678", false)).isEmpty();
    }

    @Test
    void textThatIsNotADigitStringIsNeverSearchedAsANumber() {
        assertThat(MobileSearch.pattern("meera", false)).isEmpty();
        assertThat(MobileSearch.pattern("meera", true)).isEmpty();
        assertThat(MobileSearch.pattern("12a4", true)).isEmpty();
        assertThat(MobileSearch.pattern("", true)).isEmpty();
        assertThat(MobileSearch.pattern(null, true)).isEmpty();
        assertThat(MobileSearch.pattern("+", true)).isEmpty();
        assertThat(MobileSearch.pattern("%", true)).isEmpty();
        assertThat(MobileSearch.pattern("_", false)).isEmpty();
    }
}
