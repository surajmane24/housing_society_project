package com.hsp.people;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class PeopleSearchTestDataTest {

    @Test
    void aShortPieceThatIsTheEndOfTheNumberIsDetected() {
        assertThat(PeopleSearchTestData.anyPieceIsTheEndOf("9876543291", "91")).isTrue();
        assertThat(PeopleSearchTestData.anyPieceIsTheEndOf("9876543291", "+91")).isTrue();
        assertThat(PeopleSearchTestData.anyPieceIsTheEndOf("9876543291", "9")).isFalse();
        assertThat(PeopleSearchTestData.anyPieceIsTheEndOf("9876543211", "1")).isTrue();
        assertThat(PeopleSearchTestData.anyPieceIsTheEndOf("9876543210", "3210")).isTrue();
    }

    @Test
    void aLongPieceIsNeverSearchedAsTheEnd() {
        assertThat(PeopleSearchTestData.anyPieceIsTheEndOf("9876543210", "43210")).isFalse();
        assertThat(PeopleSearchTestData.anyPieceIsTheEndOf("9876543210", "9876543210")).isFalse();
    }

    @Test
    void anyOfSeveralPiecesCounts() {
        assertThat(PeopleSearchTestData.anyPieceIsTheEndOf("9876543210", "55", "10", "77")).isTrue();
        assertThat(PeopleSearchTestData.anyPieceIsTheEndOf("9876543210", "55", "11", "77")).isFalse();
    }
}
