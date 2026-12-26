package com.hsp.report;

import static org.assertj.core.api.Assertions.assertThat;

import com.hsp.billing.ChargesApi;
import com.hsp.common.security.Role;
import com.hsp.common.testsupport.JvmTimeZone;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

/** F-012 US-4 to US-6 on the dashboard: which month a bill, a payment and an expense belong to, what is not counted, and who is on the defaulters list. In UTC. */
class DashboardMoneyIT extends ReportSupport {

    @RegisterExtension
    static final JvmTimeZone ZONE = new JvmTimeZone("UTC");

    private static final YearMonth NOV = YearMonth.of(2026, 11);
    private static final YearMonth DEC = YearMonth.of(2026, 12);
    private static final YearMonth JAN = YearMonth.of(2027, 1);

    private String billed(YearMonth month) throws Exception {
        return text(json(COLLECTIONS, "month", month), "$.billed.total");
    }

    private String received(YearMonth month) throws Exception {
        return text(json(COLLECTIONS, "month", month), "$.received.amount");
    }

    /** AC-3.11, AC-3.7: a society that has just started; the current month when none is given. */
    @Test
    void nothingYetIsZeroEverywhere() throws Exception {
        emptySociety();
        moment(LocalDate.of(2026, 12, 23), "12:00");
        String c = json(COLLECTIONS);
        assertThat(text(c, "$.month")).isEqualTo("2026-12");
        assertThat(text(c, "$.asOf")).startsWith("2026-12-23T06:30:0");
        for (String amount : List.of("billed.total", "billed.monthly", "billed.oneTime", "billed.outstanding", "received.amount", "dues.total.amount", "dues.overdue.amount", "dues.advance.amount")) {
            assertThat(amount(c, amount)).as(amount).isEqualTo("0.00");
        }
        assertThat((List<String>) at(c, "$.dues.bands[*].amount")).containsExactly("0.00", "0.00", "0.00", "0.00");
        assertThat(List.of(text(c, "$.received.count"), text(c, "$.dues.total.flats"), text(c, "$.dues.overdue.flats"), text(c, "$.dues.advance.flats"))).containsOnly("0");
        String e = json(INCOME);
        for (String amount : List.of("spent.amount", "waiting.amount", "received", "receivedMinusSpent")) {
            assertThat(amount(e, amount)).as(amount).isEqualTo("0.00");
        }
        assertThat((List<?>) at(e, "$.byCategory")).isEmpty();
        String y = json(YEAR);
        assertThat((List<?>) at(y, "$.months")).hasSize(9);
        for (String amount : List.of("total.billed", "total.received", "total.spent", "total.receivedMinusSpent", "spentTotal")) {
            assertThat(amount(y, amount)).as(amount).isEqualTo("0.00");
        }
    }

    /** AC-3.7: 60 months to choose from; the first and the last are taken, the ones beside them refused, for each part. */
    @Test
    void theMonthsThatCanBeChosen() throws Exception {
        emptySociety();
        moment(LocalDate.of(2026, 12, 23), "12:00");
        for (String path : List.of(COLLECTIONS, INCOME, COMPLAINTS, STATISTICS)) {
            assertThat(json(path, "month", "2022-01")).isNotBlank();
            assertThat(json(path, "month", "2026-12")).isNotBlank();
            for (String bad : List.of("2021-12", "2027-01", "1999-01", "2026-13", "december", "2026-12-01", "-1")) {
                refused(path, "month", "month", bad);
            }
        }
    }

    /** AC-3.8. */
    @Test
    void theNewMonthStartsAtMidnightInIndia() throws Exception {
        emptySociety();
        moment(LocalDate.of(2026, 12, 31), "23:50");
        assertThat(text(json(COLLECTIONS), "$.month")).isEqualTo("2026-12");
        refused(COLLECTIONS, "month", "month", JAN);
        moment(LocalDate.of(2027, 1, 1), "00:10");
        for (String path : List.of(COLLECTIONS, INCOME, COMPLAINTS)) {
            assertThat(text(json(path), "$.month")).as(path).isEqualTo("2027-01");
        }
        assertThat(text(json(STATISTICS), "$.period.value")).isEqualTo("2027-01");
    }

    /** AC-4.1 to AC-4.3, AC-4.6: bill date and not billing month, cancelled bills, opening dues, late fees and waived ones. */
    @Test
    void billed() throws Exception {
        society("BI", 2, "1000.00", LocalDate.of(2026, 11, 30), NOV, interest("12.00", 0));
        openings(LocalDate.of(2026, 10, 31), opening(flats.get(0), "7777.00", null));
        day(LocalDate.of(2026, 12, 2));
        run(NOV); // late, on 02-Dec
        assertThat(List.of(billed(NOV), billed(DEC))).containsExactly("0.00", "2000.00");

        ChargesApi charges = charges();
        String charge = charges.issueId(admin, ChargesApi.fixed("Water tank", "250.05", LocalDate.of(2026, 12, 20), flats.get(0), flats.get(1)));
        String c = json(COLLECTIONS, "month", DEC);
        assertThat(List.of(text(c, "$.billed.monthly"), text(c, "$.billed.oneTime"), text(c, "$.billed.total"))).containsExactly("2000.00", "500.10", "2500.10");
        cancelBill(oneTimeBill(charge, flats.get(1)));
        assertThat(billed(DEC)).isEqualTo("2250.05");

        day(LocalDate.of(2027, 1, 20));
        run(DEC); // billed in January, with the late fee of the November bills
        String january = json(COLLECTIONS, "month", JAN);
        String total = text(january, "$.billed.total");
        assertThat(new BigDecimal(total)).as("a late fee counts with its bill").isGreaterThan(new BigDecimal("2000.00"));
        assertThat(billed(DEC)).isEqualTo("2250.05");
        waiveLateFee(monthlyBill(flats.get(1), DEC));
        String after = json(COLLECTIONS, "month", JAN);
        assertThat(text(after, "$.billed.total")).as("a waived late fee does not lower Billed").isEqualTo(total);
        assertThat(new BigDecimal(text(after, "$.billed.outstanding"))).as("but what is outstanding").isLessThan(new BigDecimal(text(january, "$.billed.outstanding")));
    }

    /** AC-4.4, AC-4.5, AC-13.4. */
    @Test
    void received() throws Exception {
        society("RE", 2, "1000.00", LocalDate.of(2027, 1, 2), DEC, OFF);
        openings(LocalDate.of(2026, 11, 30), opening(flats.get(0), null, "5000.00"));
        assertThat(received(DEC)).as("an opening advance is no payment").isEqualTo("0.00");
        paid(flats.get(0), "0.10", "UPI0000001", LocalDate.of(2026, 12, 31));
        paid(flats.get(1), "0.20", "UPI0000002", LocalDate.of(2026, 12, 1));
        String big = paid(flats.get(1), "1234.56", "UPI0000003", LocalDate.of(2026, 12, 15));
        paid(flats.get(1), "50.00", "UPI0000004", LocalDate.of(2027, 1, 1));
        assertThat(List.of(received(DEC), received(JAN), received(NOV))).containsExactly("1234.86", "50.00", "0.00");
        assertThat(text(json(COLLECTIONS, "month", DEC), "$.received.count")).isEqualTo("3");
        assertThat(text(json(YEAR), "$.total.received")).isEqualTo("1284.86");
        day(LocalDate.of(2027, 1, 5));
        reverse(big);
        assertThat(List.of(received(DEC), received(JAN))).containsExactly("0.30", "50.00");
    }

    /** AC-5.1, AC-5.2, AC-5.4, AC-5.9: only the counted states, by expense date. The day it was typed in plays no part. */
    @Test
    void spent() throws Exception {
        emptySociety();
        moment(LocalDate.of(2027, 1, 2), "12:00");
        var second = colleague(Role.SOCIETY_ADMIN);
        expense(LocalDate.of(2026, 12, 31), "WATER", "0.10", "RECORDED", null);
        expense(LocalDate.of(2026, 12, 1), "WATER", "0.20", "APPROVED", second);
        expense(LocalDate.of(2026, 12, 2), "WATER", "12.00", "WAITING_APPROVAL", second);
        expense(LocalDate.of(2026, 12, 2), "WATER", "100.00", "REJECTED", second);
        expense(LocalDate.of(2026, 12, 2), "WATER", "200.00", "CANCELLED", null);
        expense(LocalDate.of(2027, 1, 1), "WATER", "9.00", "RECORDED", null);
        expense(LocalDate.of(2026, 11, 30), "WATER", "8.00", "RECORDED", null);
        String e = json(INCOME, "month", DEC);
        assertThat(List.of(text(e, "$.spent.count"), text(e, "$.spent.amount"), text(e, "$.waiting.count"), text(e, "$.waiting.amount"))).containsExactly("2", "0.30", "1", "12.00");
        assertThat(text(e, "$.receivedMinusSpent")).isEqualTo("-0.30");
    }

    /** AC-6.1, AC-6.3, AC-6.6: from the day after the due date; one row for a flat with several overdue bills; never a flat with an advance. The limits of the bands to the day. */
    @Test
    void overdueAndItsBands() throws Exception {
        society("DE", 3, "1000.00", LocalDate.of(2026, 12, 1), DEC, OFF); // due on 16-Dec
        run(DEC);
        paid(flats.get(2), "1500.00", "UPI0000001", LocalDate.of(2026, 12, 1));
        dues("2026-12-16", "2 2000.00", "0 0.00", 0, 0, 0, 0);
        dues("2026-12-17", "2 2000.00", "2 2000.00", 2, 0, 0, 0);
        dues("2027-01-15", "2 2000.00", "2 2000.00", 2, 0, 0, 0); // 30 days
        dues("2027-01-16", "2 2000.00", "2 2000.00", 0, 2, 0, 0);
        run(JAN); // a second bill, due 15 days later
        dues("2027-02-14", "3 4500.00", "3 4500.00", 1, 2, 0, 0); // 60 days for the first bill; flat 3 has used up its advance
        dues("2027-02-15", "3 4500.00", "3 4500.00", 1, 0, 2, 0);
        dues("2027-03-16", "3 4500.00", "3 4500.00", 0, 1, 2, 0); // 90 days
        dues("2027-03-17", "3 4500.00", "3 4500.00", 0, 1, 0, 2);
    }

    private void dues(String day, String total, String overdue, Integer... bands) throws Exception {
        day(LocalDate.parse(day));
        String c = json(COLLECTIONS);
        assertThat(text(c, "$.dues.total.flats") + " " + text(c, "$.dues.total.amount")).as("total on %s", day).isEqualTo(total);
        assertThat(text(c, "$.dues.overdue.flats") + " " + text(c, "$.dues.overdue.amount")).as("overdue on %s", day).isEqualTo(overdue);
        assertThat((List<Integer>) at(c, "$.dues.bands[*].flats")).as("bands on %s", day).containsExactly(bands);
    }

    /** An amount is a text in the JSON, never a number (AC-13.4). */
    private static String amount(String json, String path) {
        Object value = at(json, "$." + path);
        assertThat(value).as(path).isInstanceOf(String.class);
        return (String) value;
    }
}
