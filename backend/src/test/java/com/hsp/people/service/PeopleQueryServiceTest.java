package com.hsp.people.service;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

/** The search patterns of the people list (design section 0): who finds a number by which part, and LIKE characters as text. */
class PeopleQueryServiceTest {

    @Test
    void namePatternIsLowerCaseAndEscapesLikeCharacters() {
        assertThat(PeopleQueryService.namePattern("Meera")).isEqualTo("%meera%");
        assertThat(PeopleQueryService.namePattern("100%_x\\")).isEqualTo("%100\\%\\_x\\\\%");
        assertThat(PeopleQueryService.namePattern("")).isEqualTo("%");
    }

    @Test
    void withTheRightToSeeNumbersAnyPartOfTheNumberIsSearched() {
        assertThat(PeopleQueryService.mobilePattern("98765", true)).isEqualTo("%98765%");
        assertThat(PeopleQueryService.mobilePattern("+91 98765", true)).isEqualTo("%9198765%");
        assertThat(PeopleQueryService.mobilePattern("meera", true)).isEmpty();
    }

    @Test
    void withoutTheRightOnlyTheWholeNumberOrTheLastFourDigitsAreSearched() {
        assertThat(PeopleQueryService.mobilePattern("5678", false)).isEqualTo("%5678");
        assertThat(PeopleQueryService.mobilePattern("78", false)).isEqualTo("%78");
        assertThat(PeopleQueryService.mobilePattern("45678", false)).isEmpty();
        assertThat(PeopleQueryService.mobilePattern("981234567", false)).isEmpty();
        assertThat(PeopleQueryService.mobilePattern("9812345678", false)).isEqualTo("+919812345678");
        assertThat(PeopleQueryService.mobilePattern("+91 98123-45678", false)).isEqualTo("+919812345678");
        assertThat(PeopleQueryService.mobilePattern("meera", false)).isEmpty();
    }
}
