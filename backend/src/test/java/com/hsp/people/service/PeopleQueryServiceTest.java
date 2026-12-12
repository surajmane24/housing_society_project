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
}
