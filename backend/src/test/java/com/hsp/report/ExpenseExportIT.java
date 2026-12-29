package com.hsp.report;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.common.security.Role;
import com.hsp.common.spreadsheet.HarmlessCellsCheck;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** F-012 T-23 (US-10): the expenses of a month or a financial year as a file, against the list the screen gets at the same moment. */
class ExpenseExportIT extends ReportSupport {

    private static final LocalDate DAY = LocalDate.of(2026, 12, 26);
    private static final String LIST = "/api/v1/expenses";

    private LoggedIn second;

    private void start() {
        emptySociety();
        day(DAY);
        second = colleague(Role.TREASURER);
    }

    private static List<List<Object>> expenses(byte[] xlsx) {
        return HarmlessCellsCheck.rows(xlsx).stream().filter(r -> !r.isEmpty() && r.getFirst() instanceof LocalDate).toList();
    }

    private static BigDecimal total(byte[] xlsx, int count) {
        return (BigDecimal) HarmlessCellsCheck.row(xlsx, "Total of " + count + (count == 1 ? " expense" : " expenses") + " (only Recorded and Approved are counted)").get(2);
    }

    /** AC-10.3, AC-8.2: every match and not a page, in the order of the list, and its counted total. */
    @Test
    void theMonthAndTheYearAsTheListShowsThem() throws Exception {
        start();
        for (int i = 1; i <= 21; i++) {
            expense(DAY.minusDays(i), i % 2 == 0 ? "WATER" : "LIFT", i + ".10", "RECORDED", null);
        }
        expense(DAY, "LIFT", "100.20", "APPROVED", second);
        expense(DAY, "LIFT", "1000.00", "WAITING_APPROVAL", null);
        expense(DAY, "LIFT", "2000.00", "REJECTED", second);
        expense(DAY, "LIFT", "3000.00", "CANCELLED", null);
        expense(LocalDate.of(2026, 4, 1), "WATER", "0.10", "RECORDED", null);
        expense(LocalDate.of(2026, 3, 31), "WATER", "9000.00", "RECORDED", null); // the year before
        for (String sort : List.of("expenseDate,desc", "amount,asc")) {
            String month = json(LIST, "month", "2026-12", "sort", sort, "size", 100);
            byte[] xlsx = file(admin, "HSP-expenses-2026-12-2026-12-26.xlsx", EXPENSES_FILE, "xlsx", "month", "2026-12", "sort", sort, "page", 2, "size", 1000);
            assertThat(expenses(xlsx)).as(sort).hasSize(25).extracting(r -> new BigDecimal(String.valueOf(r.get(3))).setScale(2).toPlainString()).isEqualTo(at(month, "$.items[*].amount"));
            assertThat(total(xlsx, 22)).isEqualByComparingTo(text(month, "$.countedTotal")).isEqualByComparingTo("333.30");
        }
        String year = json(LIST, "financialYear", "2026-27");
        byte[] xlsx = file(admin, "HSP-expenses-2026-27-2026-12-26.xlsx", EXPENSES_FILE, "xlsx", "financialYear", "2026-27");
        assertThat(expenses(xlsx)).hasSize((int) at(year, "$.totalItems")).hasSize(26);
        assertThat(total(xlsx, 23)).isEqualByComparingTo(text(year, "$.countedTotal")).isEqualByComparingTo("333.40");
        assertThat(expenses(xlsx)).extracting(r -> r.get(8)).contains("Recorded", "Approved", "Waiting for approval", "Rejected", "Cancelled");
        assertThat(HarmlessCellsCheck.rows(xlsx).subList(1, 3)).containsExactly(List.of("Expenses"), List.of("Financial year 2026-27"));
        assertThat(HarmlessCellsCheck.text(xlsx)).as("no reason of a decision").doesNotContain("The bill is missing").doesNotContain("Typed in twice");
    }

    /** AC-8.7, AC-10.4, AC-11.3. */
    @Test
    void theFiltersOfTheListAndTheNumberOfFiles() throws Exception {
        start();
        UUID one = expense(DAY, "LIFT", "10.00", "RECORDED", null);
        expense(DAY, "WATER", "20.00", "RECORDED", null);
        expense(DAY, "LIFT", "30.00", "CANCELLED", null);
        for (int i = 1; i <= 2; i++) {
            attach(one, i);
        }
        Object[] filters = {"month", "2026-12", "category", "LIFT", "status", "RECORDED", "search", "sharma", "sort", "amount,desc"};
        byte[] xlsx = file(admin, "HSP-expenses-2026-12-", EXPENSES_FILE, "xlsx", filters);
        assertThat(expenses(xlsx)).singleElement().satisfies(r -> assertThat(r.subList(1, 3)).containsExactly("Lift", "Sharma Electricals")).satisfies(r -> assertThat((BigDecimal) r.get(9))
                .isEqualByComparingTo("2"));
        assertThat(total(xlsx, 1)).isEqualByComparingTo(text(json(LIST, filters), "$.countedTotal"));
        assertThat(HarmlessCellsCheck.row(xlsx, "Category")).containsExactly("Lift");
        assertThat(HarmlessCellsCheck.row(xlsx, "Status")).containsExactly("Recorded");
        assertThat(HarmlessCellsCheck.row(xlsx, "Search")).containsExactly("sharma");
        assertThat(HarmlessCellsCheck.text(xlsx)).doesNotContain("http").doesNotContain(one.toString());
        assertThat(exports()).singleElement().satisfies(row -> assertThat(row).contains("\"EXPENSES\"", "\"rows\": 1", "\"month\": \"2026-12\"", "\"LIFT\"", "[\"RECORDED\"]", "\"searchUsed\": true", "amount,desc")
                .doesNotContainIgnoringCase("sharma").doesNotContain("10.00"));
    }

    /** A stored bill of an expense, as a row only. */
    private void attach(UUID expense, int position) {
        owner.update("insert into stored_file (id, society_id, created_at, created_by, updated_at, updated_by, purpose, status, kind, size_bytes, uploaded_by_member_id, stored_at, attached_at, sha256, owner_type, owner_id, position, scan_result, scanned_at)"
                + " values (gen_random_uuid(), ?, now(), 'test', now(), 'test', 'EXPENSE_BILL', 'ATTACHED', 'PDF', 10, ?, now(), now(), repeat('0', 64), 'EXPENSE', ?, ?, 'CLEAN', now())", societyId(), admin.member().getId(), expense, position);
    }

    /** AC-10.3: a month or a year, one of the two. */
    @Test
    void withoutAPeriodNoFile() throws Exception {
        start();
        call(admin, EXPENSES_FILE, "format", "xlsx", "category", "LIFT").andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("EXPORT_PERIOD_REQUIRED"))
                .andExpect(jsonPath("$.reason").value("MISSING")).andExpect(jsonPath("$.detail").value("Please set the period first."));
        refused(EXPENSES_FILE, "financialYear", "format", "xlsx", "month", "2026-12", "financialYear", "2026-27");
        refused(EXPENSES_FILE, "financialYear", "format", "xlsx", "financialYear", "2026-28");
        refused(EXPENSES_FILE, "search", "format", "xlsx", "month", "2026-12", "search", "x");
        refused(EXPENSES_FILE, "sort", "format", "xlsx", "month", "2026-12", "sort", "vendor,asc");
        for (String format : List.of("pdf", "csv", "")) {
            refused(EXPENSES_FILE, "format", "format", format, "month", "2026-12");
        }
        assertThat(exports()).isEmpty();
    }

    /** AC-8.8, AC-13.1. */
    @Test
    void nothingOfAnotherSociety() throws Exception {
        start();
        expense(DAY, "LIFT", "10.00", "RECORDED", null);
        start();
        assertThat(HarmlessCellsCheck.text(file(admin, "HSP-expenses-", EXPENSES_FILE, "xlsx", "month", "2026-12"))).contains("Expense date").contains("No rows match").doesNotContain("Sharma");
    }

    /** AC-10.7: AC-8.9, AC-11.1, E-14. */
    @Test
    void typedTextsStayAsTheyAreAndDoNothing() throws Exception {
        start();
        expense(DAY, "LIFT", "10.00", "RECORDED", null);
        owner.update("update expense set vendor = '@SUM(A1)', description = '=1+1', bill_number = '-2+3', payment_reference = '+1' where society_id = ?", societyId());
        owner.update("update person set language = 'mr' where id = ?", admin.person().getId());
        byte[] xlsx = file(admin, "HSP-expenses-", EXPENSES_FILE, "xlsx", "month", "2026-12");
        assertThat(HarmlessCellsCheck.dangerousTexts(xlsx)).containsExactlyInAnyOrder("@SUM(A1)", "=1+1", "-2+3", "+1");
        assertThat(HarmlessCellsCheck.text(xlsx)).contains("Expense date").contains("Number of files").contains("Lift");
    }
}
