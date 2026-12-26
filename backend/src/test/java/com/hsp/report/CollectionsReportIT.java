package com.hsp.report;

import static org.assertj.core.api.Assertions.assertThat;

import com.hsp.common.testsupport.JvmTimeZone;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

/** F-012 AC-4.9, AC-4.10, AC-5.5, AC-5.6: the rows of a year, its limits and its totals, on a computer in UTC. */
class CollectionsReportIT extends ReportSupport {

    @RegisterExtension
    static final JvmTimeZone ZONE = new JvmTimeZone("UTC");

    @Test
    void theYearEndsOnThe31stOfMarch() throws Exception {
        YearMonth march = YearMonth.of(2027, 3);
        YearMonth april = YearMonth.of(2027, 4);
        society("Y", 1, "1000.00", LocalDate.of(2027, 3, 31), march, OFF);
        run(march);
        paid(flats.get(0), "10.10", "UPI0000001", LocalDate.of(2027, 3, 31));
        expense(LocalDate.of(2027, 3, 31), "WATER", "1.10", "RECORDED", null);
        expense(LocalDate.of(2026, 4, 1), "LIFT", "2.20", "RECORDED", null);
        expense(LocalDate.of(2026, 3, 31), "LIFT", "500.00", "RECORDED", null);
        day(LocalDate.of(2027, 4, 1));
        run(april);
        paid(flats.get(0), "20.20", "UPI0000002", LocalDate.of(2027, 4, 1));
        expense(LocalDate.of(2027, 4, 1), "WATER", "50.00", "RECORDED", null);

        String old = json(YEAR, "financialYear", "2026-27");
        assertThat((List<String>) at(old, "$.months[*].month")).containsExactly("2026-04", "2026-05", "2026-06", "2026-07", "2026-08", "2026-09", "2026-10", "2026-11", "2026-12", "2027-01", "2027-02",
                "2027-03");
        total(old, "1000.00", "10.10", "3.30", "6.80");
        assertThat(List.of(text(old, "$.months[11].billed"), text(old, "$.months[11].received"), text(old, "$.months[11].spent"), text(old, "$.months[11].receivedMinusSpent")))
                .containsExactly("1000.00", "10.10", "1.10", "9.00");
        assertThat(text(old, "$.months[0].receivedMinusSpent")).isEqualTo("-2.20");
        assertThat((List<String>) at(old, "$.spentByCategory[*].amount")).containsExactlyInAnyOrder("1.10", "2.20");
        assertThat(text(old, "$.spentTotal")).isEqualTo("3.30");

        String current = json(YEAR);
        assertThat(text(current, "$.financialYear")).isEqualTo("2027-28");
        assertThat((List<String>) at(current, "$.months[*].month")).as("only up to the current month").containsExactly("2027-04");
        total(current, "1000.00", "20.20", "50.00", "-29.80");
        assertThat(text(current, "$.dues.total.amount")).as("the dues of now, under every year").isEqualTo(text(old, "$.dues.total.amount")).isEqualTo("1969.70");
    }

    private static void total(String report, String... amounts) {
        assertThat(List.of(text(report, "$.total.billed"), text(report, "$.total.received"), text(report, "$.total.spent"), text(report, "$.total.receivedMinusSpent"))).containsExactly(amounts);
    }
}
