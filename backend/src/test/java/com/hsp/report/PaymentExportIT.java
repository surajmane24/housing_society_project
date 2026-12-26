package com.hsp.report;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.billing.PaymentsApi;
import com.hsp.common.security.Role;
import com.hsp.common.spreadsheet.HarmlessCellsCheck;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** F-012 T-22 (US-10): the payments of a period as a file, against the list the screen gets at the same moment. */
class PaymentExportIT extends ReportSupport {

    private static final LocalDate DAY = LocalDate.of(2026, 12, 26);
    private static final String LIST = "/api/v1/payments";
    private static final Object[] PERIOD = {"receivedFrom", "2026-12-01", "receivedTo", "2026-12-31"};

    private String flat;
    private String wing;

    private void start() throws Exception {
        emptySociety();
        day(DAY);
        wing = api.wing(admin, "P");
        flat = api.flat(admin, wing, "1");
    }

    private static Object[] with(Object[] some, Object... more) {
        List<Object> all = new ArrayList<>(List.of(some));
        all.addAll(List.of(more));
        return all.toArray();
    }

    private static List<List<Object>> payments(byte[] xlsx) {
        return HarmlessCellsCheck.rows(xlsx).stream().filter(r -> !r.isEmpty() && String.valueOf(r.getFirst()).startsWith("R/")).toList();
    }

    private static BigDecimal total(byte[] xlsx, int count) {
        return (BigDecimal) HarmlessCellsCheck.row(xlsx, "Total of " + count + (count == 1 ? " payment" : " payments") + " (reversed payments are not counted)").get(8);
    }

    /** AC-10.1, AC-10.2, AC-8.2: every match and not a page, in the order of the list, and its total. */
    @Test
    void everyPaymentOfThePeriodInTheOrderOfTheList() throws Exception {
        start();
        for (int i = 1; i <= 22; i++) {
            paid(flat, i + ".10", "UPI00000" + (10 + i), DAY.minusDays(i % 3));
        }
        paid(flat, "5000.00", "UPI0000099", LocalDate.of(2026, 11, 30)); // the day before the period
        String failed = paid(flat, "7000.00", "UPI0000098", DAY);
        reverse(failed);
        for (String sort : List.of("amount,desc", "receivedOn,asc", "receiptNumber,desc")) {
            String list = json(LIST, with(PERIOD, "sort", sort, "size", 100));
            byte[] xlsx = file(admin, "HSP-payments-2026-12-01-to-2026-12-31-2026-12-26.xlsx", PAYMENTS_FILE, "xlsx", with(PERIOD, "sort", sort, "page", 3, "size", 1000));
            List<List<Object>> rows = payments(xlsx);
            assertThat(rows).as(sort).hasSize(23).extracting(List::getFirst).isEqualTo(at(list, "$.items[*].receiptNumber"));
            assertThat(total(xlsx, 22)).isEqualByComparingTo(text(list, "$.liveTotal")).isEqualByComparingTo("255.20");
            assertThat((int) at(list, "$.liveCount")).isEqualTo(22);
        }
        byte[] xlsx = file(admin, "HSP-payments-", PAYMENTS_FILE, "xlsx", PERIOD);
        assertThat(payments(xlsx)).filteredOn(r -> "Reversed".equals(r.get(10))).singleElement()
                .satisfies(r -> assertThat(r.subList(11, 13)).containsExactly("Payment failed", DAY));
        assertThat(HarmlessCellsCheck.rows(xlsx).subList(1, 3)).containsExactly(List.of("Payments"), List.of("Received from 01-Dec-2026 to 31-Dec-2026"));
        assertThat(HarmlessCellsCheck.text(xlsx)).doesNotContain("5000").doesNotContain("Cheque bounced");
    }

    /** AC-8.7, AC-11.3: the same filters as the list; the audit row holds codes only. */
    @Test
    void theFiltersOfTheList() throws Exception {
        start();
        String other = api.flat(admin, api.wing(admin, "Q"), "2");
        paid(flat, "10.00", "UPI0000001", DAY);
        paid(other, "20.00", "UPI0000002", DAY);
        api.pay(admin, PaymentsApi.form(flat, "30.00", "CHEQUE", DAY, null, "654321", DAY, "State Bank", "Asha Patil", "Paid late")).andExpect(status().isCreated());
        Object[] filters = with(PERIOD, "wingId", wing, "flatId", flat, "mode", "CHEQUE", "status", "RECORDED", "search", "6543", "sort", "amount,asc");
        byte[] xlsx = file(admin, "HSP-payments-", PAYMENTS_FILE, "xlsx", filters);
        assertThat(payments(xlsx)).singleElement().satisfies(r -> assertThat(r.subList(3, 9)).containsExactly("P-1", "Asha Patil", "Cheque", "654321", DAY, "State Bank"))
                .satisfies(r -> assertThat(r.get(13)).isEqualTo("Paid late"));
        assertThat(total(xlsx, 1)).isEqualByComparingTo(text(json(LIST, filters), "$.liveTotal")).isEqualByComparingTo("30");
        assertThat(HarmlessCellsCheck.row(xlsx, "Wing")).containsExactly("P");
        assertThat(HarmlessCellsCheck.row(xlsx, "Flat")).containsExactly("P-1");
        assertThat(HarmlessCellsCheck.row(xlsx, "Mode")).containsExactly("Cheque");
        assertThat(HarmlessCellsCheck.row(xlsx, "Status")).containsExactly("Recorded");
        assertThat(HarmlessCellsCheck.row(xlsx, "Search")).containsExactly("6543");
        assertThat(exports()).singleElement().satisfies(row -> assertThat(row).contains("\"PAYMENTS\"", "\"XLSX\"", "\"rows\": 1", "2026-12-01", "2026-12-31", wing, flat, "\"CHEQUE\"", "\"RECORDED\"",
                "\"searchUsed\": true", "amount,asc").doesNotContain("6543", "Asha", "P-1", "30.00", "State Bank"));
    }

    /** AC-10.1: both days, at most 366 apart; a leap year fits. Nothing is made and nothing is recorded. */
    @Test
    void withoutAPeriodNoFile() throws Exception {
        start();
        for (Object[] missing : List.of(new Object[] {}, new Object[] {"receivedFrom", "2026-12-01"}, new Object[] {"receivedTo", "2026-12-31"}, new Object[] {"receivedFrom", "", "receivedTo", ""})) {
            call(admin, PAYMENTS_FILE, with(missing, "format", "xlsx")).andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("EXPORT_PERIOD_REQUIRED"))
                    .andExpect(jsonPath("$.reason").value("MISSING")).andExpect(jsonPath("$.detail").value("Please set the period first."));
        }
        call(admin, PAYMENTS_FILE, "format", "xlsx", "receivedFrom", "2026-01-01", "receivedTo", "2027-01-03").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("EXPORT_PERIOD_REQUIRED")).andExpect(jsonPath("$.reason").value("TOO_LONG")).andExpect(jsonPath("$.maxDays").value(366))
                .andExpect(jsonPath("$.detail").value("Please choose a shorter period. At most 366 days."));
        assertThat(exports()).isEmpty();
        file(admin, "HSP-payments-2026-01-01-to-2027-01-02-", PAYMENTS_FILE, "xlsx", "receivedFrom", "2026-01-01", "receivedTo", "2027-01-02");
        file(admin, "HSP-payments-2027-04-01-to-2028-03-31-", PAYMENTS_FILE, "xlsx", "receivedFrom", "2027-04-01", "receivedTo", "2028-03-31");
    }

    @Test
    void wrongQuestionsAreRefused() throws Exception {
        start();
        for (String format : List.of("pdf", "csv", "xls", "")) {
            refused(PAYMENTS_FILE, "format", with(PERIOD, "format", format));
        }
        refused(PAYMENTS_FILE, "format", PERIOD);
        refused(PAYMENTS_FILE, "sort", with(PERIOD, "format", "xlsx", "sort", "receivedFrom,asc"));
        refused(PAYMENTS_FILE, "search", with(PERIOD, "format", "xlsx", "search", "x".repeat(41)));
        call(admin, PAYMENTS_FILE, with(PERIOD, "format", "xlsx", "mode", "GOLD")).andExpect(status().isBadRequest());
        call(admin, PAYMENTS_FILE, "format", "xlsx", "receivedFrom", "2026-02-30", "receivedTo", "2026-03-01").andExpect(status().isBadRequest());
        assertThat(exports()).isEmpty();
    }

    /** AC-8.8, AC-13.1, E-22: another society, its wing and its flat. */
    @Test
    void nothingOfAnotherSociety() throws Exception {
        start();
        paid(flat, "10.00", "UPI0000001", DAY);
        String foreignWing = wing;
        String foreignFlat = flat;
        emptySociety();
        day(DAY);
        assertThat(HarmlessCellsCheck.text(file(admin, "HSP-payments-", PAYMENTS_FILE, "xlsx", PERIOD))).contains("Receipt number").contains("No rows match").doesNotContain("P-1");
        String asked = HarmlessCellsCheck.text(file(admin, "HSP-payments-", PAYMENTS_FILE, "xlsx", with(PERIOD, "wingId", foreignWing, "flatId", foreignFlat)));
        assertThat(asked).contains("Unknown wing").contains("Unknown flat").contains("No rows match").doesNotContain("P-1");
        file(admin, "HSP-payments-", PAYMENTS_FILE, "xlsx", with(PERIOD, "flatId", UUID.randomUUID()));
    }

    /** AC-10.7: AC-8.9, AC-11.1, with what people can really type. */
    @Test
    void typedTextsStayAsTheyAreAndDoNothing() throws Exception {
        start();
        api.pay(admin, PaymentsApi.form(flat, "30.00", "CHEQUE", DAY, null, "654321", DAY, "Bank", "आशा முருகன்", "Remark")).andExpect(status().isCreated());
        owner.update("update payment set remark = '=1+1', bank_name = '@SUM(A1)', flat_label = '-2+3' where society_id = ?", societyId());
        owner.update("update person set language = 'hi' where id = ?", admin.person().getId());
        byte[] xlsx = file(admin, "HSP-payments-", PAYMENTS_FILE, "xlsx", PERIOD);
        assertThat(HarmlessCellsCheck.dangerousTexts(xlsx)).containsExactlyInAnyOrder("=1+1", "@SUM(A1)", "-2+3");
        assertThat(HarmlessCellsCheck.text(xlsx)).contains("आशा முருகன்").contains("Receipt number").contains("Date received");
        assertThat(colleague(Role.TREASURER)).satisfies(t -> file(t, "HSP-payments-", PAYMENTS_FILE, "xlsx", PERIOD));
    }
}
