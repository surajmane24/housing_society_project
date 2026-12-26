package com.hsp.report;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.common.pdf.PdfSafety;
import com.hsp.common.pdf.PdfText;
import com.hsp.common.security.Role;
import com.hsp.common.spreadsheet.HarmlessCellsCheck;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import org.junit.jupiter.api.Test;

/** F-012 T-19 (US-8, US-9): the files of the two reports through their addresses, against the answer that the screen gets at the same moment. */
class ReportFilesIT extends ReportSupport {

    private static final YearMonth DECEMBER = YearMonth.of(2026, 12);
    private static final LocalDate DAY = LocalDate.of(2026, 12, 26);
    private static final String BAD = "=HYPERLINK(\"http://example.com\",\"x\")";

    private static BigDecimal number(String json, String path) {
        return new BigDecimal(text(json, path));
    }

    private static List<BigDecimal> numbers(byte[] xlsx, String label) {
        return HarmlessCellsCheck.row(xlsx, label).stream().map(v -> (BigDecimal) v).toList();
    }

    private void someMoney() throws Exception {
        society("F", 2, "1000.10", LocalDate.of(2026, 12, 1), DECEMBER, OFF);
        run(DECEMBER);
        day(DAY);
        paid(flats.get(0), "1000.10", "UPI0000001", DAY);
        paid(flats.get(1), "0.20", "UPI0000002", DAY);
        expense(DAY, "LIFT", "3000.05", "RECORDED", null);
        expense(LocalDate.of(2026, 4, 1), "WATER", "0.10", "RECORDED", null);
    }

    /** AC-8.1, AC-8.2, AC-9.1: to the paisa, as numbers. */
    @Test
    void theYearHoldsWhatTheScreenShows() throws Exception {
        someMoney();
        String screen = json(YEAR);
        byte[] xlsx = file(admin, "HSP-collections-and-expenses-2026-27-2026-12-26.xlsx", YEAR_FILE, "xlsx");
        assertThat(numbers(xlsx, "Dec 2026")).usingElementComparator(BigDecimal::compareTo).containsExactly(number(screen, "$.months[8].billed"), number(screen, "$.months[8].received"),
                number(screen, "$.months[8].spent"), number(screen, "$.months[8].receivedMinusSpent"));
        List<List<Object>> totals = HarmlessCellsCheck.rows(xlsx).stream().filter(r -> !r.isEmpty() && "Total".equals(r.getFirst())).toList();
        assertThat(totals).as("of the months and of the categories").hasSize(2);
        assertThat(totals.getFirst().subList(1, 5).stream().map(v -> (BigDecimal) v)).usingElementComparator(BigDecimal::compareTo).containsExactly(number(screen, "$.total.billed"),
                number(screen, "$.total.received"), number(screen, "$.total.spent"), number(screen, "$.total.receivedMinusSpent")).containsExactly(new BigDecimal("2000.20"), new BigDecimal("1000.30"),
                new BigDecimal("3000.15"), new BigDecimal("-1999.85"));
        assertThat((BigDecimal) totals.getLast().get(2)).isEqualByComparingTo(text(screen, "$.spentTotal"));
        assertThat(numbers(xlsx, "Lift")).usingElementComparator(BigDecimal::compareTo).containsExactly(BigDecimal.ONE, new BigDecimal("3000.05"));
        assertThat(numbers(xlsx, "Total dues")).usingElementComparator(BigDecimal::compareTo).containsExactly(number(screen, "$.dues.total.flats"), number(screen, "$.dues.total.amount"))
                .containsExactly(BigDecimal.ONE, new BigDecimal("999.90"));
        List<List<Object>> rows = HarmlessCellsCheck.rows(xlsx);
        assertThat(rows.get(1)).containsExactly("Collections and expenses");
        assertThat(rows.get(2)).containsExactly("Financial year 2026-27");
        assertThat((String) rows.get(3).getFirst()).matches("Made on 26-Dec-2026 \\d\\d:\\d\\d IST by .+");

        byte[] pdf = file(admin, "HSP-collections-and-expenses-2026-27-2026-12-26.pdf", YEAR_FILE, "pdf");
        assertThat(PdfText.of(pdf)).contains("Dec 2026 ₹2,000.20 ₹1,000.30 ₹3,000.05 \u2212₹1,999.75").contains("Total ₹2,000.20 ₹1,000.30 ₹3,000.15 \u2212₹1,999.85").contains("Lift 1 ₹3,000.05")
                .contains("Total dues 1 ₹999.90").contains("Page 1 of");
        assertThat(PdfSafety.problems(pdf)).isEmpty();
        assertThat(exports()).hasSize(2).allMatch(d -> d.contains("COLLECTIONS_EXPENSES") && d.contains("\"financialYear\": \"2026-27\""));
    }

    /** AC-8.5, AC-7.6: with complaints that have a title, a flat and a raiser, none of them is in the file. */
    @Test
    void theStatisticsHoldTheNumbersOfTheScreenAndNoName() throws Exception {
        emptySociety();
        day(DAY);
        LoggedIn handler = colleague(Role.COMMITTEE_MEMBER);
        complaint("LIFT", "OPEN", india("2026-12-20T10:00"));
        closed("LIFT", "CONFIRMED", india("2026-12-10T10:00"), india("2026-12-12T10:00"), 4);
        closed("PARKING", "WITHDRAWN", india("2026-11-10T10:00"), india("2026-12-12T10:00"), null);
        String screen = json(handler, STATISTICS, "month", DECEMBER);
        byte[] xlsx = file(handler, "HSP-complaint-statistics-2026-12-2026-12-26.xlsx", STATISTICS_FILE, "xlsx", "month", DECEMBER);
        assertThat(numbers(xlsx, "Total")).usingElementComparator(BigDecimal::compareTo).containsExactly(number(screen, "$.total.raised"), number(screen, "$.total.notClosed"))
                .containsExactly(new BigDecimal(2), BigDecimal.ONE);
        assertThat(numbers(xlsx, "Closed in the period")).usingElementComparator(BigDecimal::compareTo).containsExactly(number(screen, "$.closed.total"));
        assertThat(HarmlessCellsCheck.row(xlsx, "Ratings given in the period")).containsExactly("4.0 (1 rating)");
        byte[] pdf = file(handler, "HSP-complaint-statistics-2026-27-2026-12-26.pdf", STATISTICS_FILE, "pdf", "financialYear", "2026-27");
        assertThat(PdfText.of(pdf)).contains("Financial year 2026-27").contains("Lift 2 1").contains("Total 3 1").contains("Withdrawn by the resident 1");
        assertThat(PdfSafety.problems(pdf)).isEmpty();
        for (String all : List.of(HarmlessCellsCheck.text(xlsx), PdfText.of(pdf))) {
            assertThat(all).doesNotContain("Lift stops").doesNotContain("between two floors").doesNotContain("Flat");
        }
        assertThat(exports()).hasSize(2);
        assertThat(exports().getFirst()).contains("COMPLAINT_STATISTICS").contains("\"month\": \"2026-12\"").contains("\"rows\": 11");
    }

    /** AC-11.2 and a wrong period: 400 at the field, and nothing is counted or recorded. */
    @Test
    void aWrongFormatOrPeriodIsRefused() throws Exception {
        emptySociety();
        day(DAY);
        for (String path : List.of(YEAR_FILE, STATISTICS_FILE)) {
            refused(path, "format");
            for (String bad : List.of("csv", "xls", "XLSX", "", "../x")) {
                refused(path, "format", "format", bad);
            }
        }
        refused(YEAR_FILE, "financialYear", "format", "xlsx", "financialYear", "2030-31");
        refused(STATISTICS_FILE, "month", "format", "pdf", "month", "2027-01");
        assertThat(exports()).isEmpty();
        assertThat(owner.queryForObject("select count(*) from export_attempt where society_id = ?", Integer.class, societyId())).isZero();
    }

    /** AC-11.1 through the address: the name of the society and of the person are typed by people. */
    @Test
    void whatPeopleTypedIsHarmless() throws Exception {
        emptySociety();
        day(DAY);
        owner.update("update society set name = ? where id = ?", BAD, societyId());
        for (String path : List.of(YEAR_FILE, STATISTICS_FILE)) {
            byte[] xlsx = file(admin, "HSP-", path, "xlsx");
            assertThat(HarmlessCellsCheck.dangerousTexts(xlsx)).contains(BAD);
            assertThat(HarmlessCellsCheck.rows(xlsx).getFirst()).containsExactly(BAD);
        }
    }

    /** AC-13.2. */
    @Test
    void aFileHoldsNothingOfAnotherSociety() throws Exception {
        someMoney();
        complaint("LIFT", "OPEN", india("2026-12-20T10:00"));
        emptySociety();
        day(DAY);
        assertThat(numbers(file(admin, "HSP-", YEAR_FILE, "xlsx"), "Total")).allMatch(v -> v.signum() == 0);
        assertThat(numbers(file(admin, "HSP-", STATISTICS_FILE, "xlsx", "month", DECEMBER), "Total")).allMatch(v -> v.signum() == 0);
        assertThat(HarmlessCellsCheck.text(file(admin, "HSP-dues-", DUES_FILE, "xlsx"))).contains("No rows match").doesNotContain("F-1");
    }

    /** AC-11.8: the text speaks of files, not of login codes, and names the waiting time. */
    @Test
    void afterThirtyFilesTheAnswerSaysWhenToTryAgain() throws Exception {
        emptySociety();
        owner.update("insert into export_attempt (id, society_id, member_id, made_at) select gen_random_uuid(), ?, ?, now() - interval '30 minutes' from generate_series(1, 30)", societyId(),
                admin.member().getId());
        String detail = text(call(admin, YEAR_FILE, "format", "xlsx").andExpect(status().isTooManyRequests()).andExpect(jsonPath("$.code").value("RATE_LIMITED"))
                .andExpect(jsonPath("$.retryAfterSeconds").isNumber()).andReturn().getResponse().getContentAsString(), "$.detail");
        assertThat(detail).doesNotContain("code");
        call(colleague(Role.TREASURER), YEAR_FILE, "format", "xlsx").andExpect(status().isOk());
    }
}
