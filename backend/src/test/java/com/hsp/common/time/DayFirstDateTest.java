package com.hsp.common.time;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.util.Locale;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** F-012.1 AC-3.3. */
class DayFirstDateTest {

    @ParameterizedTest
    @ValueSource(strings = {"03/04/2026", "3/4/2026", "03-04-2026", "03.04.2026", "03-04-26", "03/04/26", "03-Apr-2026", "3 Apr 2026", "03-APR-26", "3 April 2026", "03/Apr/2026", "\u00a003/04/2026 ",
            "03/04/2026 14:05", "03/04/2026 14:05:59", "03-Apr-2026 2:05 PM", "03-04-2026T14:05:00"})
    void theDayIsAlwaysFirst(String text) {
        assertThat(DayFirstDate.parse(text)).contains(LocalDate.of(2026, 4, 3));
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "  ", "04/13/2026", "31/04/2026", "29/02/2026", "00/01/2026", "03/04/1999", "03/04/2100", "03/04/202", "03/04-2026", "2026-04-03", "20260403", "46115", "3 Foo 2026", "3Apr2026",
            "03/04/2026 x", "=TODAY()", "03/04", "TOTAL", "\u0966\u0969/04/2026", "03/04/2026\n03/04/2026"})
    void everythingElseIsNoDate(String text) {
        assertThat(DayFirstDate.parse(text)).isEmpty();
    }

    @Test
    void theBordersOfTheYearsAndALeapDay() {
        assertThat(DayFirstDate.parse("01/01/2000")).contains(LocalDate.of(2000, 1, 1));
        assertThat(DayFirstDate.parse("31/12/2099")).contains(LocalDate.of(2099, 12, 31));
        assertThat(DayFirstDate.parse("29/02/2028")).contains(LocalDate.of(2028, 2, 29));
        assertThat(DayFirstDate.parse(null)).isEmpty();
        assertThat(DayFirstDate.isPossible(LocalDate.of(1999, 12, 31))).isFalse();
    }

    /** "MAY" in small letters is "may" for a Turkish server too. */
    @Test
    void theLanguageOfTheServerDoesNotMatter() {
        Locale before = Locale.getDefault();
        try {
            Locale.setDefault(Locale.forLanguageTag("tr"));
            assertThat(DayFirstDate.parse("03-APRIL-2026")).contains(LocalDate.of(2026, 4, 3));
        } finally {
            Locale.setDefault(before);
        }
    }
}
