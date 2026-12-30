package com.hsp.auth.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

/** B-090: the text a device holds. With the database: {@code KnownDeviceIT}. */
class KnownDevicesTest {

    private static final String A = "A".repeat(43);
    private static final String B = "-_".repeat(21) + "b";

    @Test
    void oneToFiveMarksTheNewestFirst() {
        assertThat(KnownDevices.marksIn(A)).as("the text from before B-090").containsExactly(A);
        assertThat(KnownDevices.marksIn(B + "." + A)).containsExactly(B, A);
        String five = String.join(".", "1" + A.substring(1), "2" + A.substring(1), "3" + A.substring(1), "4" + A.substring(1), "5" + A.substring(1));
        assertThat(five).hasSize(219);
        assertThat(KnownDevices.marksIn(five)).hasSize(5);
        assertThat(KnownDevices.marksIn(A + "." + A)).as("the same one twice").isEqualTo(List.of(A));
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"", ".", " ", "x", "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA.", ".AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA",
            "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA..AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA", "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA\n",
            "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA,AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA"})
    void anythingElseIsNoMark(String text) {
        assertThat(KnownDevices.marksIn(text)).isEmpty();
    }

    @Test
    void sixMarksAreNoMark() {
        assertThat(KnownDevices.marksIn(String.join(".", A, A, A, A, A, A))).isEmpty();
    }
}
