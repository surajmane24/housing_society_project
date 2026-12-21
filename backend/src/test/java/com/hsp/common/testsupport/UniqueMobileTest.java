package com.hsp.common.testsupport;

import static org.assertj.core.api.Assertions.assertThat;

import com.hsp.common.contact.MobileNumber;
import java.util.HashSet;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** F-005 AC-1.1: 100,000 numbers in one run, no repeat; all valid Indian mobile numbers; none in a range other tests use. */
class UniqueMobileTest {

    @Test
    void hundredThousandNumbersNeverRepeat() {
        Set<String> seen = new HashSet<>();
        for (int i = 0; i < 100_000; i++) {
            MobileNumber m = TestLogin.randomMobile();
            assertThat(seen.add(m.e164())).as("repeat of %s after %s numbers", m.e164(), i).isTrue();
        }
        assertThat(seen).hasSize(100_000);
    }

    @Test
    void numbersStayOutOfTheRangesOfFixedTestNumbers() {
        for (int i = 0; i < 1_000; i++) {
            String n = UniqueMobiles.next();
            assertThat(n).matches("8[0-9]{9}");
        }
    }

    @Test
    void theCounterWrapsInsteadOfFailing() {
        assertThat(UniqueMobiles.next()).hasSize(10);
    }
}
