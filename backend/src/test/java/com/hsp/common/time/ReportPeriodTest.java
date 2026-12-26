package com.hsp.common.time;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

import com.hsp.common.error.FieldViolation;
import com.hsp.common.error.ValidationFailedException;
import com.hsp.common.testsupport.JvmTimeZone;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneOffset;
import java.util.Map;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** F-012 AC-3.7, AC-3.8, AC-4.10, RF-5, on a computer in UTC. */
class ReportPeriodTest {

    @RegisterExtension
    static final JvmTimeZone ZONE = new JvmTimeZone("UTC");

    /** 26-Dec-2026, noon in India. */
    private static final Clock NOW = at("2026-12-26T06:30:00Z");

    private static Clock at(String instant) {
        return Clock.fixed(Instant.parse(instant), ZoneOffset.UTC);
    }

    private static void refused(ThrowingCallable call, String field, String key, Map<String, Object> params) {
        ValidationFailedException e = catchThrowableOfType(ValidationFailedException.class, call);
        assertThat(e.violations()).containsExactly(new FieldViolation(field, key, params));
    }

    @Test
    void theCurrentMonthChangesAtMidnightInIndia() {
        assertThat(ReportPeriod.month(null, at("2026-12-31T18:20:00Z")).value()).as("31-Dec 23:50 IST").isEqualTo("2026-12");
        assertThat(ReportPeriod.month(null, at("2026-12-31T18:40:00Z")).value()).as("01-Jan 00:10 IST").isEqualTo("2027-01");
        assertThat(ReportPeriod.financialYear(null, at("2027-03-31T18:20:00Z")).value()).as("31-Mar 23:50 IST").isEqualTo("2026-27");
        assertThat(ReportPeriod.financialYear(null, at("2027-03-31T18:40:00Z")).value()).as("01-Apr 00:10 IST").isEqualTo("2027-28");
        assertThat(BusinessTime.startOfDay(LocalDate.of(2027, 1, 1))).isEqualTo("2026-12-31T18:30:00Z");
    }

    @Test
    void sixtyMonthsCanBeChosen() {
        Map<String, Object> range = Map.of("min", "2022-01", "max", "2026-12");
        assertThat(ReportPeriod.month(YearMonth.of(2022, 1), NOW)).isEqualTo(new ReportPeriod(ReportPeriod.Kind.MONTH, "2022-01", LocalDate.of(2022, 1, 1), LocalDate.of(2022, 1, 31)));
        assertThat(ReportPeriod.month(YearMonth.of(2024, 2), NOW).to()).isEqualTo("2024-02-29");
        refused(() -> ReportPeriod.month(YearMonth.of(2021, 12), NOW), "month", "validation.monthRange", range);
        refused(() -> ReportPeriod.month(YearMonth.of(2027, 1), NOW), "month", "validation.monthRange", range);
    }

    /** RF-5: April 2021 lies outside the 60 months, but January to March 2022 do not, so the whole year 2021-22 can be chosen. */
    @Test
    void aFinancialYearWithAMonthAmongTheSixtyCanBeChosenAsAWhole() {
        ReportPeriod first = ReportPeriod.financialYear("2021-22", NOW);
        assertThat(first).isEqualTo(new ReportPeriod(ReportPeriod.Kind.FINANCIAL_YEAR, "2021-22", LocalDate.of(2021, 4, 1), LocalDate.of(2022, 3, 31)));
        assertThat(first.months(NOW)).hasSize(12).startsWith(YearMonth.of(2021, 4)).endsWith(YearMonth.of(2022, 3));
        assertThat(ReportPeriod.financialYear("2026-27", NOW).months(NOW)).as("a year that is not over").hasSize(9).endsWith(YearMonth.of(2026, 12));
        assertThat(ReportPeriod.financialYear("2026-27", NOW).to()).isEqualTo("2027-03-31");
    }

    @ParameterizedTest
    @ValueSource(strings = {"2020-21", "2027-28", "2026", "2026-28", "2026-2027", "26-27", "", " 2026-27", "abcd-ef", "9999-00", "0000-01", "२०२६-२७"})
    void anotherFinancialYearIsRefused(String year) {
        refused(() -> ReportPeriod.financialYear(year, NOW), "financialYear", "validation.financialYearRange", Map.of("min", "2021-22", "max", "2026-27"));
    }

    @Test
    void monthOrYearButNotBoth() {
        assertThat(ReportPeriod.of(null, null, NOW).value()).isEqualTo("2026-12");
        assertThat(ReportPeriod.of(YearMonth.of(2026, 11), null, NOW).value()).isEqualTo("2026-11");
        assertThat(ReportPeriod.of(null, "2025-26", NOW).value()).isEqualTo("2025-26");
        refused(() -> ReportPeriod.of(YearMonth.of(2026, 11), "2026-27", NOW), "financialYear", "validation.onePeriod", Map.of());
    }
}
