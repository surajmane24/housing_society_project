package com.hsp.billing;

import static org.assertj.core.api.Assertions.assertThat;

import com.hsp.billing.service.FinancialYear;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;

class FinancialYearTest {

    @Test
    void theFinancialYearRunsFromAprilToMarch() {
        assertThat(FinancialYear.of(LocalDate.of(2026, 12, 1))).isEqualTo("2026-27");
        assertThat(FinancialYear.of(LocalDate.of(2027, 3, 31))).isEqualTo("2026-27");
        assertThat(FinancialYear.of(LocalDate.of(2027, 4, 1))).isEqualTo("2027-28");
        assertThat(FinancialYear.of(LocalDate.of(2026, 4, 1))).isEqualTo("2026-27");
        assertThat(FinancialYear.of(LocalDate.of(2099, 4, 1))).isEqualTo("2099-00");
    }

    @Test
    void theNumberIsPaddedToSixDigits() {
        assertThat(FinancialYear.format("2026-27", 1)).isEqualTo("2026-27/000001");
        assertThat(FinancialYear.format("2026-27", 123)).isEqualTo("2026-27/000123");
        assertThat(FinancialYear.format("2026-27", 999999)).isEqualTo("2026-27/999999");
    }
}
