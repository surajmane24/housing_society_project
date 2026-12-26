package com.hsp.report;

import static org.assertj.core.api.Assertions.assertThat;

import com.hsp.billing.ChargesApi;
import com.hsp.common.security.Role;
import com.hsp.common.testsupport.JvmTimeZone;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

/**
 * F-012 AC-13.5, AC-3.9, AC-3.10, AC-6.1: every figure of requirements 4.1 is the number of the list behind it, to the paisa and to the row; for one society with
 * everything in it, and again after a payment was reversed, a bill and an expense cancelled. The filters are those of the links (design 6.2). On a computer in UTC.
 */
class OneSourceIT extends ReportSupport {

    @RegisterExtension
    static final JvmTimeZone ZONE = new JvmTimeZone("UTC");

    private static final YearMonth DEC = YearMonth.of(2026, 12);
    private static final YearMonth JAN = YearMonth.of(2027, 1);
    private static final List<String> COUNTED = List.of("RECORDED", "APPROVED");

    private record Changes(String payment, String bill, UUID expense) {}

    /** Opening dues, an opening advance, monthly and one-time bills, a cancelled bill, late fees and a waived one, a reversed payment, an advance; every state of an expense and a complaint. */
    private Changes everything() throws Exception {
        society("OS", 5, "1000.10", LocalDate.of(2026, 11, 30), DEC, interest("12.00", 0));
        ChargesApi charges = charges();
        openings(LocalDate.of(2026, 11, 30), opening(flats.get(0), "1500.00", null), opening(flats.get(1), null, "300.20"));
        day(LocalDate.of(2026, 12, 1));
        run(DEC);
        day(LocalDate.of(2026, 12, 10));
        String water = charges.issueId(admin, ChargesApi.fixed("Water tank", "250.05", LocalDate.of(2026, 12, 20), flats.get(0), flats.get(2), flats.get(3)));
        paid(flats.get(1), "5000.00", "UPI0000001", LocalDate.of(2026, 12, 9)); // more than he owes: an advance
        String part = paid(flats.get(2), "400.00", "UPI0000002", LocalDate.of(2026, 12, 10));
        reverse(paid(flats.get(3), "77.70", "UPI0000003", LocalDate.of(2026, 12, 10)));
        cancelBill(oneTimeBill(water, flats.get(3)));

        day(LocalDate.of(2027, 1, 2));
        run(JAN); // late fees of December
        waiveLateFee(monthlyBill(flats.get(3), JAN));
        paid(flats.get(4), "1000.10", "UPI0000004", LocalDate.of(2026, 12, 31)); // typed in later, received in December
        paid(flats.get(4), "10.00", "UPI0000005", LocalDate.of(2027, 1, 2));
        LoggedIn second = colleague(Role.SOCIETY_ADMIN);
        int i = 0;
        for (LocalDate d : List.of(LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 31), LocalDate.of(2027, 1, 1), LocalDate.of(2026, 4, 1))) {
            i++;
            expense(d, "SECURITY", i + "000.10", "RECORDED", null);
            expense(d, "ELECTRICITY", i + "00.20", "APPROVED", second);
            expense(d, "WATER", i + "0.40", "WAITING_APPROVAL", second);
            expense(d, "LIFT", i + "0.80", "REJECTED", second);
            expense(d, "LIFT", i + "1.60", "CANCELLED", null);
        }
        UUID typedTwice = expense(LocalDate.of(2027, 1, 2), "SECURITY", "9.99", "RECORDED", null);
        for (String raised : List.of("2026-12-01T00:00", "2026-12-31T23:50", "2027-01-01T00:10")) {
            complaint("LIFT", "OPEN", india(raised));
            complaint("PARKING", "IN_PROGRESS", india(raised));
            complaint("LIFT", "RESOLVED", india(raised));
            closed("LIFT", "CONFIRMED", india(raised), india("2027-01-01T09:00"), 5);
            closed("OTHER", "AUTO", india(raised), india("2027-01-01T09:00"), null);
            closed("OTHER", "WITHDRAWN", india(raised), india("2027-01-01T09:00"), null);
        }
        day(LocalDate.of(2027, 1, 20));
        return new Changes(part, monthlyBill(flats.get(0), DEC), typedTwice);
    }

    @Test
    void everyFigureIsTheNumberOfItsList() throws Exception {
        Changes c = everything();
        compareAll();
        String billedBefore = text(json(COLLECTIONS, "month", DEC), "$.billed.total");
        String spentBefore = text(json(INCOME, "month", JAN), "$.spent.amount");
        String receivedBefore = text(json(COLLECTIONS, "month", DEC), "$.received.amount");

        // AC-3.10: nothing is stored, so the same comparison holds at once after a change
        reverse(c.payment());
        cancelBill(c.bill());
        cancelExpense(c.expense());
        assertThat(minus(receivedBefore, text(json(COLLECTIONS, "month", DEC), "$.received.amount"))).isEqualTo("400.00");
        assertThat(minus(billedBefore, text(json(COLLECTIONS, "month", DEC), "$.billed.total"))).isEqualTo("1000.10");
        assertThat(minus(spentBefore, text(json(INCOME, "month", JAN), "$.spent.amount"))).isEqualTo("9.99");
        compareAll();
    }

    private void compareAll() throws Exception {
        for (YearMonth m : List.of(DEC, JAN)) {
            money(m);
            spending(m);
            complaints(m);
        }
        String c = json(COLLECTIONS, "month", DEC);
        for (String amount : List.of("$.billed.monthly", "$.billed.oneTime", "$.billed.outstanding", "$.received.amount", "$.dues.total.amount", "$.dues.overdue.amount", "$.dues.advance.amount")) {
            assertThat(new BigDecimal(text(c, amount))).as("%s is no empty comparison", amount).isPositive();
        }
        year();
    }

    /** F1 to F6. */
    private void money(YearMonth m) throws Exception {
        String c = json(COLLECTIONS, "month", m);
        String bills = "/api/v1/bills";
        Object[] period = {"status", "ISSUED", "billDateFrom", m.atDay(1), "billDateTo", m.atEndOfMonth()};
        String all = json(bills, period);
        same("F1 " + m, c, "$.billed.total", all, "$.liveTotal");
        same("F2 " + m, c, "$.billed.outstanding", all, "$.outstandingTotal");
        same("F1 monthly " + m, c, "$.billed.monthly", json(bills, and(period, "kind", "MONTHLY")), "$.liveTotal");
        same("F1 one-time " + m, c, "$.billed.oneTime", json(bills, and(period, "kind", "ONE_TIME")), "$.liveTotal");
        String payments = json("/api/v1/payments", "status", "RECORDED", "receivedFrom", m.atDay(1), "receivedTo", m.atEndOfMonth());
        same("F3 " + m, c, "$.received.amount", payments, "$.liveTotal");
        same("F3 rows " + m, c, "$.received.count", payments, "$.totalItems");
        dues(c, "$.dues");
    }

    private void dues(String answer, String at) throws Exception {
        String dues = "/api/v1/dues";
        String all = json(dues);
        same("F4", answer, at + ".total.amount", all, "$.totalDues");
        same("F4 flats", answer, at + ".total.flats", all, "$.totalItems");
        String overdue = json(dues, "overdueOnly", true);
        same("F5", answer, at + ".overdue.amount", overdue, "$.totalOverdue");
        same("F5 flats", answer, at + ".overdue.flats", overdue, "$.totalItems");
        String advance = json(dues, "view", "ADVANCE");
        same("F6", answer, at + ".advance.amount", advance, "$.totalAdvance");
        same("F6 flats", answer, at + ".advance.flats", advance, "$.totalItems");
        List<Map<String, Object>> bands = at(answer, at + ".bands");
        assertThat(bands).extracting(b -> b.get("band")).containsExactly("D1_30", "D31_60", "D61_90", "OVER_90");
        BigDecimal amount = BigDecimal.ZERO;
        int flats = 0;
        for (Map<String, Object> b : bands) {
            String list = json(dues, "overdueOnly", true, "band", b.get("band"));
            assertThat(b.get("amount")).as("F5 %s", b).isEqualTo(text(list, "$.totalOverdue"));
            assertThat(String.valueOf(b.get("flats"))).as("F5 %s", b).isEqualTo(text(list, "$.totalItems"));
            amount = amount.add(new BigDecimal((String) b.get("amount")));
            flats += (int) b.get("flats");
        }
        assertThat(amount.toPlainString()).as("the four rows add up to Overdue (AC-6.1)").isEqualTo(text(answer, at + ".overdue.amount"));
        assertThat(String.valueOf(flats)).isEqualTo(text(answer, at + ".overdue.flats"));
    }

    /** F7 to F10. */
    private void spending(YearMonth m) throws Exception {
        String e = json(INCOME, "month", m);
        String list = "/api/v1/expenses";
        String counted = json(list, "month", m, "status", COUNTED.get(0), "status", COUNTED.get(1));
        String summary = json("/api/v1/expense-summary", "month", m);
        same("F7 " + m, e, "$.spent.amount", counted, "$.countedTotal");
        same("F7 rows " + m, e, "$.spent.count", counted, "$.totalItems");
        same("F7 summary " + m, e, "$.spent.amount", summary, "$.total.amount");
        same("F8 " + m, e, "$.byCategory", summary, "$.rows");
        categories(at(e, "$.byCategory"), "month", m);
        same("F9 " + m, e, "$.waiting", summary, "$.waiting");
        same("F9 rows " + m, e, "$.waiting.count", json(list, "month", m, "status", "WAITING_APPROVAL"), "$.totalItems");
        same("F3 in the other part " + m, e, "$.received", json(COLLECTIONS, "month", m), "$.received.amount");
        assertThat(text(e, "$.receivedMinusSpent")).as("F10 %s", m).isEqualTo(minus(text(e, "$.received"), text(e, "$.spent.amount")));
    }

    private void categories(List<Map<String, Object>> rows, String periodName, Object period) throws Exception {
        assertThat(rows).isNotEmpty();
        for (Map<String, Object> row : rows) {
            String list = json("/api/v1/expenses", periodName, period, "category", row.get("category"), "status", COUNTED.get(0), "status", COUNTED.get(1));
            assertThat(row.get("amount")).as("F8 %s", row).isEqualTo(text(list, "$.countedTotal"));
            assertThat(String.valueOf(row.get("count"))).as("F8 %s", row).isEqualTo(text(list, "$.totalItems"));
        }
    }

    /** F11 and F12; F13 and F14 have no list, so they are compared with the rows of the database. */
    private void complaints(YearMonth m) throws Exception {
        String c = json(COMPLAINTS, "month", m);
        String all = "/api/v1/complaints";
        same("F11 " + m, c, "$.now", json(all + "/figures"), "$");
        same("F11 open", c, "$.now.open", json(all, "status", "OPEN"), "$.totalItems");
        same("F11 in progress", c, "$.now.inProgress", json(all, "status", "IN_PROGRESS"), "$.totalItems");
        same("F11 resolved", c, "$.now.resolved", json(all, "status", "RESOLVED"), "$.totalItems");
        same("F11 past target", c, "$.now.pastTarget", json(all, "pastTarget", true), "$.totalItems");
        same("F11 unassigned", c, "$.now.unassigned", json(all, "assigned", "NONE"), "$.totalItems");
        same("F12 " + m, c, "$.raised", json(all, "from", m.atDay(1), "to", m.atEndOfMonth()), "$.totalItems");
        assertThat(text(c, "$.closed.total")).as("F13 %s", m).isEqualTo(owner.queryForObject("select count(*)::text from complaint where society_id = ? and status = 'CLOSED'"
                + " and to_char(closed_at at time zone 'Asia/Kolkata', 'YYYY-MM') = ?", String.class, societyId(), m.toString()));

        String s = json(STATISTICS, "month", m);
        same("F11 " + m, s, "$.now", c, "$.now");
        same("F12 " + m, s, "$.total.raised", c, "$.raised");
        same("F13 " + m, s, "$.closed", c, "$.closed");
        for (Map<String, Object> row : rows(s, "$.categories")) {
            Object[] filter = {"from", m.atDay(1), "to", m.atEndOfMonth(), "category", row.get("category")};
            assertThat(String.valueOf(row.get("raised"))).as("F12 %s", row).isEqualTo(text(json(all, filter), "$.totalItems"));
            assertThat(String.valueOf(row.get("notClosed"))).as("F12 not closed %s", row)
                    .isEqualTo(text(json(all, and(filter, "status", "OPEN", "status", "IN_PROGRESS", "status", "RESOLVED")), "$.totalItems"));
        }
    }

    /** The report of the year: each cell is the figure of the dashboard, the total is the lists of the whole year. */
    private void year() throws Exception {
        String r = json(YEAR, "financialYear", "2026-27");
        for (Map<String, Object> row : rows(r, "$.months")) {
            String c = json(COLLECTIONS, "month", row.get("month"));
            String e = json(INCOME, "month", row.get("month"));
            assertThat(row).as("%s", row.get("month")).containsEntry("billed", at(c, "$.billed.total")).containsEntry("received", at(c, "$.received.amount"))
                    .containsEntry("spent", at(e, "$.spent.amount")).containsEntry("receivedMinusSpent", at(e, "$.receivedMinusSpent"));
        }
        same("F1 year", r, "$.total.billed", json("/api/v1/bills", "status", "ISSUED", "billDateFrom", "2026-04-01", "billDateTo", "2027-03-31"), "$.liveTotal");
        same("F3 year", r, "$.total.received", json("/api/v1/payments", "status", "RECORDED", "receivedFrom", "2026-04-01", "receivedTo", "2027-03-31"), "$.liveTotal");
        String counted = json("/api/v1/expenses", "financialYear", "2026-27", "status", COUNTED.get(0), "status", COUNTED.get(1));
        same("F7 year", r, "$.total.spent", counted, "$.countedTotal");
        same("F7 year, summary", r, "$.spentTotal", json("/api/v1/expense-summary", "month", JAN), "$.financialYear.total");
        categories(at(r, "$.spentByCategory"), "financialYear", "2026-27");
        dues(r, "$.dues");
    }

    private static void same(String what, String answer, String path, String list, String listPath) {
        assertThat(OneSourceIT.<Object>at(answer, path)).as(what).isEqualTo(at(list, listPath));
    }

    private static String minus(String a, String b) {
        return new BigDecimal(a).subtract(new BigDecimal(b)).toPlainString();
    }

    private static Object[] and(Object[] query, Object... more) {
        return java.util.stream.Stream.concat(java.util.Arrays.stream(query), java.util.Arrays.stream(more)).toArray();
    }

    private static List<Map<String, Object>> rows(String json, String path) {
        List<Map<String, Object>> rows = at(json, path);
        assertThat(rows).isNotEmpty();
        return rows;
    }
}
