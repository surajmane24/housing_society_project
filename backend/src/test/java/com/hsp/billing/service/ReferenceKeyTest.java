package com.hsp.billing.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** F-012.1 design 16.9 (A-14). The made-up references of {@link #KEYS} are also put through the SQL function of V45 by {@code ReferenceKeyIT}: both must say the same. */
public class ReferenceKeyTest {

    /** Reference to key, written by hand. */
    public static final Map<String, String> KEYS = Map.ofEntries(Map.entry("633700000501", "633700000501"), Map.entry("0000633700000501", "633700000501"), Map.entry("0633700000501", "633700000501"),
            Map.entry("UTR633700000302", "633700000302"), Map.entry("UTR000633700000302", "633700000302"), Map.entry("00UTR633700000302", "633700000302"), Map.entry("ABCDN52026120000512", "52026120000512"),
            Map.entry("52026120000512", "52026120000512"), Map.entry("ABCDR52026120000512", "52026120000512"), Map.entry("000000", "000000"), Map.entry("00000000000000000000000000000000000", "00000000000000000000000000000000000"),
            Map.entry("ABCDEF", "ABCDEF"), Map.entry("00ABCDEF", "ABCDEF"), Map.entry("633700000501X", "633700000501X"), Map.entry("000633700000501X", "633700000501X"), Map.entry("N1234567", "N1234567"),
            Map.entry("N12345678", "12345678"), Map.entry("N01234567", "N01234567"), Map.entry("N012345678", "12345678"), Map.entry("001234567", "1234567"), Map.entry("0012345678", "12345678"),
            Map.entry("000001", "1"), Map.entry("004512", "4512"), Map.entry("A00000000", "A00000000"), Map.entry("0A00000000", "A00000000"), Map.entry("12AB345678", "12AB345678"), Map.entry("12AB3456789", "12AB3456789"),
            Map.entry("12AB34567890", "34567890"), Map.entry("1A2B3C4D5E6F", "1A2B3C4D5E6F"), Map.entry("ZZZZZZZZZZZZZZZZZZZZZZZZZZZ00000001", "ZZZZZZZZZZZZZZZZZZZZZZZZZZZ00000001"),
            Map.entry("ABCDEFGHIJKLMNOPQRSTUVW633700000501", "633700000501"), Map.entry("10000000", "10000000"), Map.entry("X10000000", "10000000"), Map.entry("10000000000000000000000000000000000", "10000000000000000000000000000000000"));

    @Test
    void theKey() {
        assertThat(KEYS).hasSizeGreaterThanOrEqualTo(30);
        KEYS.forEach((reference, key) -> assertThat(ReferenceKey.key(reference)).as(reference).isEqualTo(key));
        assertThat(ReferenceKey.key(null)).isNull();
    }

    /** The same: only zeros in front differ. Alike: the same key and not the same. */
    @ParameterizedTest
    @CsvSource({"0000633700000501, 633700000501, SAME", "633700000501, 633700000501, SAME", "000633700000501X, 633700000501X, SAME", "004512, 4512, SAME", "000000, 0000000, NEITHER",
            "UTR633700000302, 633700000302, ALIKE", "UTR633700000302, UTR000633700000302, ALIKE", "ABCDN52026120000512, 52026120000512, ALIKE", "ABCDN52026120000512, ABCDR52026120000512, ALIKE",
            "633700000501, 633700000502, NEITHER", "633700000501, 6337000005010, NEITHER", "N1234567, 1234567, NEITHER", "633700000501X, 633700000501, NEITHER", "ABCDEF, BCDEF1, NEITHER"})
    void theSameOrAlikeOrNeither(String a, String b, String expected) {
        assertThat(ReferenceKey.same(a, b)).isEqualTo(expected.equals("SAME"));
        assertThat(ReferenceKey.same(b, a)).isEqualTo(expected.equals("SAME"));
        assertThat(ReferenceKey.key(a).equals(ReferenceKey.key(b))).isEqualTo(!expected.equals("NEITHER"));
    }
}
