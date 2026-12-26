package com.hsp.report;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.billing.ChargesApi;
import com.hsp.common.paging.SortParameter;
import com.hsp.common.pdf.PdfText;
import com.hsp.common.security.Role;
import com.hsp.common.spreadsheet.HarmlessCellsCheck;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import com.hsp.people.entity.MemberStatus;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.ResponseEntity;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

/**
 * F-012, written by the tester from the requirements. {@code OneSourceIT} compares a figure with its list; both use the same method on purpose, so a fault inside that
 * method is equal on both sides. Here the figures are compared with sums this test makes itself from the tables. Then: the limits over HTTP, a role that is taken away,
 * the turn of a financial year, and the addresses of files that {@code PageLimitWalkIT} no longer walks over.
 */
class ReportTesterIT extends ReportSupport {

    private static final List<String> FILES = List.of(YEAR_FILE + "?format=xlsx", STATISTICS_FILE + "?format=pdf", DUES_FILE + "?format=pdf",
            PAYMENTS_FILE + "?format=xlsx&receivedFrom=2026-12-01&receivedTo=2026-12-31", EXPENSES_FILE + "?format=xlsx&month=2026-12");
    private static final List<String> FIGURES = List.of(COLLECTIONS, INCOME, COMPLAINTS, YEAR, STATISTICS);

    @Autowired @Qualifier("requestMappingHandlerMapping") RequestMappingHandlerMapping mappings;

    // ---- the figures against sums of my own (AC-4.1 to 4.7, 5.1, 5.2, 6.1, 7.2, 13.5)

    private String sql(String query, Object... args) {
        return String.valueOf(owner.queryForObject(query, Object.class, args));
    }

    private String money(String query, Object... args) {
        return owner.queryForObject("select coalesce((" + query + "), 0)::numeric(14,2)::text", String.class, args);
    }

    @Test
    void theFiguresAreTheSumsOfTheTables() throws Exception {
        Random dice = new Random(20261226);
        YearMonth nov = YearMonth.of(2026, 11);
        society("TS", 9, "1234.56", LocalDate.of(2026, 11, 3), nov, fixed("35.70", 0));
        openings(LocalDate.of(2026, 9, 30), opening(flats.get(0), "812.35", null), opening(flats.get(1), "0.01", null), opening(flats.get(2), null, "3000.33"));
        run(nov);
        ChargesApi charges = charges();
        List<String> payments = new ArrayList<>();
        int reference = 0;
        for (LocalDate day : List.of(LocalDate.of(2026, 11, 20), LocalDate.of(2026, 12, 8), LocalDate.of(2026, 12, 31), LocalDate.of(2027, 1, 14))) {
            day(day);
            if (day.getDayOfMonth() == 8) {
                run(YearMonth.of(2026, 12));
                String charge = charges.issueId(admin, ChargesApi.fixed("Festival", "99.99", LocalDate.of(2026, 12, 25), flats.get(3), flats.get(4), flats.get(5)));
                cancelBill(oneTimeBill(charge, flats.get(4)));
            }
            for (int i = 0; i < 8; i++) {
                String amount = dice.nextInt(1, 2500) + "." + String.format("%02d", dice.nextInt(100));
                payments.add(paid(flats.get(dice.nextInt(7)), amount, "UPI77000" + (100 + reference++), day.minusDays(dice.nextInt(12))));
            }
            for (int i = 0; i < 2; i++) {
                reverse(payments.remove(dice.nextInt(payments.size() - 7, payments.size())));
            }
        }
        LoggedIn second = colleague(Role.SOCIETY_ADMIN);
        String[] states = {"RECORDED", "APPROVED", "WAITING_APPROVAL", "REJECTED", "CANCELLED"};
        String[] categories = {"WATER", "LIFT", "SECURITY", "OTHER"};
        for (int i = 0; i < 40; i++) {
            expense(LocalDate.of(2026, 11, 28).plusDays(dice.nextInt(40)), categories[dice.nextInt(4)], dice.nextInt(1, 9000) + "." + String.format("%02d", dice.nextInt(100)), states[i % 5], second);
        }
        for (int i = 0; i < 40; i++) {
            var raised = india("2026-11-29T00:15").plusSeconds(3600L * dice.nextInt(24 * 40));
            if (i % 4 == 0) {
                complaint("LIFT", "OPEN", raised);
            } else {
                closed("PARKING", List.of("CONFIRMED", "AUTO", "WITHDRAWN").get(i % 3), raised, raised.plusSeconds(3600L * dice.nextInt(1, 200)), null);
            }
        }
        LocalDate today = LocalDate.of(2027, 1, 20);
        day(today);
        for (YearMonth m : List.of(nov, YearMonth.of(2026, 12), YearMonth.of(2027, 1))) {
            theMonth(m);
        }
        String c = json(COLLECTIONS);
        String open = " from flat_due d where d.society_id = '" + societyId() + "' and d.voided_at is null and d.deleted_at is null and d.outstanding > 0";
        String late = open + " and d.due_date < date '" + today + "'";
        assertThat(text(c, "$.dues.total.amount")).isEqualTo(money("select sum(d.outstanding)" + open)).isNotEqualTo("0.00");
        assertThat(text(c, "$.dues.total.flats")).isEqualTo(sql("select count(distinct d.flat_id)" + open));
        assertThat(text(c, "$.dues.overdue.amount")).isEqualTo(money("select sum(d.outstanding)" + late)).isNotEqualTo("0.00");
        assertThat(text(c, "$.dues.overdue.flats")).isEqualTo(sql("select count(distinct d.flat_id)" + late));
        String[][] bands = {{"1", "30"}, {"31", "60"}, {"61", "90"}, {"91", "9999"}};
        for (int i = 0; i < 4; i++) {
            String band = " from (select sum(d.outstanding) as amount, max(date '" + today + "' - d.due_date) as days" + late + " group by d.flat_id) f where f.days between " + bands[i][0] + " and " + bands[i][1];
            assertThat(text(c, "$.dues.bands[" + i + "].amount")).as("band %s", i).isEqualTo(money("select sum(f.amount)" + band));
            assertThat(text(c, "$.dues.bands[" + i + "].flats")).as("band %s", i).isEqualTo(sql("select count(*)" + band));
        }
        assertThat(text(c, "$.dues.advance.amount")).isEqualTo(money("select sum(remaining) from flat_credit where society_id = ? and voided_at is null and deleted_at is null", societyId()));

        // AC-8.2: the file of the year at the same moment, cell by cell, and its total row is the sum of the rows
        String year = json(YEAR);
        byte[] xlsx = file(admin, "HSP-collections-and-expenses-2026-27-2027-01-20.xlsx", YEAR_FILE, "xlsx");
        BigDecimal[] sums = {BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO};
        List<Map<String, Object>> months = at(year, "$.months");
        assertThat(months).hasSize(10);
        String[] names = {"Apr 2026", "May 2026", "Jun 2026", "Jul 2026", "Aug 2026", "Sep 2026", "Oct 2026", "Nov 2026", "Dec 2026", "Jan 2027"};
        for (int i = 0; i < 10; i++) {
            List<Object> row = HarmlessCellsCheck.row(xlsx, names[i]);
            int column = 0;
            for (String field : List.of("billed", "received", "spent", "receivedMinusSpent")) {
                assertThat((BigDecimal) row.get(column)).as("%s %s", names[i], field).isEqualByComparingTo((String) months.get(i).get(field));
                sums[column] = sums[column].add((BigDecimal) row.get(column++));
            }
        }
        List<Object> total = HarmlessCellsCheck.rows(xlsx).stream().filter(r -> !r.isEmpty() && "Total".equals(r.getFirst()) && r.size() == 5).findFirst().orElseThrow();
        for (int i = 0; i < 4; i++) {
            assertThat((BigDecimal) total.get(i + 1)).isEqualByComparingTo(sums[i]);
        }
    }

    private void theMonth(YearMonth m) throws Exception {
        Object[] days = {societyId(), m.atDay(1), m.atEndOfMonth()};
        String c = json(COLLECTIONS, "month", m);
        String bills = " from bill where society_id = ? and status = 'ISSUED' and deleted_at is null and bill_date between ? and ?";
        assertThat(text(c, "$.billed.total")).as("billed %s", m).isEqualTo(money("select sum(total)" + bills, days));
        assertThat(text(c, "$.billed.monthly")).as("monthly %s", m).isEqualTo(money("select sum(total)" + bills + " and kind = 'MONTHLY'", days));
        assertThat(text(c, "$.billed.oneTime")).as("one-time %s", m).isEqualTo(money("select sum(total)" + bills + " and kind = 'ONE_TIME'", days));
        assertThat(text(c, "$.billed.outstanding")).as("outstanding %s", m).isEqualTo(money("select sum(outstanding) from flat_due where voided_at is null and bill_id in (select id" + bills + ")", days));
        String received = " from payment where society_id = ? and status = 'RECORDED' and deleted_at is null and received_on between ? and ?";
        assertThat(text(c, "$.received.amount")).as("received %s", m).isEqualTo(money("select sum(amount)" + received, days)).isNotEqualTo("0.00");
        assertThat(text(c, "$.received.count")).as("payments %s", m).isEqualTo(sql("select count(*)" + received, days));
        String e = json(INCOME, "month", m);
        String spent = " from expense where society_id = ? and deleted_at is null and expense_date between ? and ? and status in ";
        assertThat(text(e, "$.spent.amount")).as("spent %s", m).isEqualTo(money("select sum(amount)" + spent + "('RECORDED', 'APPROVED')", days));
        assertThat(text(e, "$.waiting.amount")).as("waiting %s", m).isEqualTo(money("select sum(amount)" + spent + "('WAITING_APPROVAL')", days));
        assertThat(new BigDecimal(text(e, "$.receivedMinusSpent"))).as("difference %s", m).isEqualByComparingTo(new BigDecimal(text(c, "$.received.amount")).subtract(new BigDecimal(text(e, "$.spent.amount"))));
        String k = json(COMPLAINTS, "month", m);
        assertThat(text(k, "$.raised")).as("raised %s", m)
                .isEqualTo(sql("select count(*) from complaint where society_id = ? and (raised_at at time zone 'Asia/Kolkata')::date between ? and ?", days));
        for (var how : Map.of("confirmed", "CONFIRMED", "auto", "AUTO", "withdrawn", "WITHDRAWN").entrySet()) {
            assertThat(text(k, "$.closed." + how.getKey())).as("%s %s", how.getKey(), m)
                    .isEqualTo(sql("select count(*) from complaint where society_id = ? and (closed_at at time zone 'Asia/Kolkata')::date between ? and ? and closed_how = '" + how.getValue() + "'", days));
        }
    }

    /** AC-8.2, 9.2, 13.4: sums far above one row's limit, to the paisa in the answer, in Excel and in the PDF. */
    @Test
    void largeSumsLoseNoPaisa() throws Exception {
        emptySociety();
        day(LocalDate.of(2026, 12, 26));
        for (int i = 0; i < 101; i++) {
            expense(LocalDate.of(2026, 12, 5), "REPAIRS_MAINTENANCE", "9999999.99", "RECORDED", null);
        }
        assertThat(text(json(YEAR), "$.total.receivedMinusSpent")).isEqualTo("-1009999998.99");
        byte[] xlsx = file(admin, "HSP-", YEAR_FILE, "xlsx");
        assertThat((BigDecimal) HarmlessCellsCheck.row(xlsx, "Dec 2026").get(3)).isEqualByComparingTo("-1009999998.99");
        assertThat(PdfText.of(file(admin, "HSP-", YEAR_FILE, "pdf"))).contains("₹1,00,99,99,998.99").contains("\u2212₹1,00,99,99,998.99");
    }

    // ---- who (AC-3.5, 3.6, 11.5, E-11)

    /** E-11: a role is taken away while the dashboard is open; the same login gets nothing more, and a person who was deactivated is out. */
    @Test
    void aRoleThatWasTakenAwayWorksNoMore() throws Exception {
        emptySociety();
        LoggedIn person = colleague(Role.TREASURER, Role.COMMITTEE_MEMBER);
        for (String path : FIGURES) {
            call(person, path).andExpect(status().isOk());
        }
        owner.update("update society_member set roles = array['COMMITTEE_MEMBER']::varchar[] where id = ?", person.member().getId());
        for (String path : List.of(COLLECTIONS, INCOME, YEAR, FILES.get(0), FILES.get(2), FILES.get(3), FILES.get(4))) {
            call(person, path).andExpect(status().isForbidden());
        }
        call(person, STATISTICS).andExpect(status().isOk());
        owner.update("update society_member set status = ? where id = ?", MemberStatus.DEACTIVATED.name(), person.member().getId());
        for (String path : List.of(COMPLAINTS, STATISTICS, FILES.get(1))) {
            assertThat(call(person, path).andReturn().getResponse().getStatus()).as(path).isIn(401, 403);
        }
        assertThat(exports()).isEmpty();
    }

    /** AC-11.6: without a login there is no figure and no file; a file is only read, never posted. */
    @Test
    void withoutALoginNothing() throws Exception {
        for (String path : java.util.stream.Stream.concat(FIGURES.stream(), FILES.stream()).toList()) {
            var answer = mvc.perform(get(path)).andExpect(status().isUnauthorized()).andReturn().getResponse();
            assertThat(answer.getContentType()).as(path).startsWith("application/problem+json");
        }
        emptySociety();
        for (String path : FILES) {
            mvc.perform(post(path).header("Authorization", admin.bearer())).andExpect(status().isMethodNotAllowed());
        }
    }

    /** AC-13.1, E-22: a society, a wing or a flat of somebody else in the address changes nothing or finds nothing. */
    @Test
    void namesOfAnotherSocietyInTheAddress() throws Exception {
        society("ZZ", 1, "4321.00", LocalDate.of(2026, 12, 1), YearMonth.of(2026, 12), OFF);
        run(YearMonth.of(2026, 12));
        String foreign = societyId().toString();
        String wing = owner.queryForObject("select id::text from wing where society_id = ?", String.class, societyId());
        emptySociety();
        day(LocalDate.of(2026, 12, 26));
        for (String path : FIGURES) {
            assertThat(json(path, "societyId", foreign, "society", foreign)).as(path).doesNotContain("4321");
        }
        assertThat(HarmlessCellsCheck.text(file(admin, "HSP-", DUES_FILE, "xlsx", "societyId", foreign, "wingId", wing))).contains("Unknown wing").contains("No rows match").doesNotContain("ZZ");
    }

    // ---- the files over HTTP

    /** The gap that {@code PageLimitWalkIT} leaves: an address marked as the file of a list gives a file and no page of a list, whatever page is asked for. */
    @Test
    void theAddressesLeftOutOfThePageWalkAreFiles() throws Exception {
        List<String> marked = new ArrayList<>();
        mappings.getHandlerMethods().forEach((info, method) -> {
            if (method.hasMethodAnnotation(SortParameter.class)) {
                assertThat(method.getMethod().getReturnType()).as("%s", info).isEqualTo(ResponseEntity.class);
                assertThat(method.getMethod().getGenericReturnType().getTypeName()).as("%s", info).endsWith("<byte[]>");
                marked.addAll(info.getPatternValues());
            }
        });
        assertThat(marked).containsExactlyInAnyOrder(DUES_FILE, PAYMENTS_FILE, EXPENSES_FILE);
        emptySociety();
        day(LocalDate.of(2026, 12, 26));
        for (String page : List.of("&page=2147483647&size=100", "&page=21474837&size=100", "&page=-1&size=0", "&page=x")) {
            for (String path : FILES.subList(2, 5)) {
                assertThat(call(admin, path + page).andReturn().getResponse().getStatus()).as(path + page).isEqualTo(200);
            }
        }
    }

    /** AC-11.2, design 10: formats and values that no screen sends. */
    @Test
    void madeUpValuesAreRefusedAndLeaveNoTrace() throws Exception {
        emptySociety();
        for (String path : FILES) {
            String address = path.replaceAll("format=\\w+&?", "");
            String join = address.contains("?") ? (address.endsWith("?") ? "" : "&") : "?";
            for (String format : List.of("csv", "../x", "XLSX", "xlsx%20", "xlsx,pdf", "%00", "docx")) {
                assertThat(call(admin, address + join + "format=" + format).andReturn().getResponse().getStatus()).as(path + " " + format).isEqualTo(400);
            }
        }
        for (String month : List.of("2026-00", "٢٠٢٦-١٢", "2026-12-01T00:00", "' or 1=1--", "+2026-12", "9999-12")) {
            call(admin, COLLECTIONS, "month", month).andExpect(status().isBadRequest());
        }
        for (String year : List.of("٢٠٢٦-٢٧", "0000-01", "9999-00", "2026-27 ", "-026-27")) {
            call(admin, YEAR, "financialYear", year).andExpect(status().isBadRequest());
        }
        assertThat(exports()).isEmpty();
    }

    /** AC-11.3, 11.7: twenty presses at the same moment of one person; every file has one audit row, every other answer is the text to wait. */
    @Test
    void manyPressesAtOnce() throws Exception {
        emptySociety();
        day(LocalDate.of(2026, 12, 26));
        for (int i = 0; i < 300; i++) {
            expense(LocalDate.of(2026, 12, 5), "LIFT", "10.01", "RECORDED", null);
        }
        CountDownLatch go = new CountDownLatch(1);
        List<MockHttpServletResponse> answers;
        try (ExecutorService pool = Executors.newFixedThreadPool(8)) {
            List<CompletableFuture<MockHttpServletResponse>> presses = new ArrayList<>();
            for (int i = 0; i < 20; i++) {
                presses.add(CompletableFuture.supplyAsync(() -> {
                    try {
                        go.await();
                        return call(admin, FILES.get(4)).andReturn().getResponse();
                    } catch (Exception e) {
                        throw new IllegalStateException(e);
                    }
                }, pool));
            }
            go.countDown();
            answers = presses.stream().map(CompletableFuture::join).toList();
        }
        long made = answers.stream().filter(a -> a.getStatus() == 200).count();
        assertThat(made).isPositive();
        assertThat(exports()).hasSize((int) made);
        for (MockHttpServletResponse a : answers) {
            if (a.getStatus() != 200) {
                assertThat(a.getStatus()).isEqualTo(409);
                assertThat(a.getContentAsString(StandardCharsets.UTF_8)).contains("EXPORT_IN_PROGRESS").contains("Your last export is still being made. Please wait.");
            }
        }
    }

    /** AC-11.8 over HTTP, over all kinds together: 30 files, then the text with the waiting time, no audit row for it, and the screens still work. */
    @Test
    void theThirtyFirstFile() throws Exception {
        emptySociety();
        day(LocalDate.of(2026, 12, 26));
        for (int i = 0; i < 30; i++) {
            call(admin, FILES.get(i % 5)).andExpect(status().isOk());
            call(admin, FILES.get(i % 5).replaceAll("format=\\w+", "format=csv")).andExpect(status().isBadRequest()); // is not counted
        }
        call(admin, FILES.get(1)).andExpect(status().isTooManyRequests()).andExpect(jsonPath("$.code").value("RATE_LIMITED")).andExpect(jsonPath("$.retryAfterSeconds").isNumber())
                .andExpect(jsonPath("$.detail").isNotEmpty());
        assertThat(exports()).hasSize(30);
        call(admin, STATISTICS).andExpect(status().isOk());
        call(colleague(Role.TREASURER), FILES.get(3)).andExpect(status().isOk());
    }

    // ---- days (AC-3.8, 4.10, 8.6, E-19)

    /** The last ten minutes of a financial year in India and the first ten of the next. */
    @Test
    void theTurnOfTheFinancialYear() throws Exception {
        emptySociety();
        moment(LocalDate.of(2027, 3, 31), "23:50");
        expense(LocalDate.of(2027, 3, 31), "WATER", "10.00", "RECORDED", null);
        assertThat(text(json(YEAR), "$.financialYear")).isEqualTo("2026-27");
        assertThat((List<?>) at(json(YEAR), "$.months")).hasSize(12);
        byte[] before = file(admin, "HSP-collections-and-expenses-2026-27-2027-03-31.xlsx", YEAR_FILE, "xlsx");
        assertThat(HarmlessCellsCheck.text(before)).contains("Made on 31-Mar-2027");
        moment(LocalDate.of(2027, 4, 1), "00:10");
        String now = json(YEAR);
        assertThat(text(now, "$.financialYear")).isEqualTo("2027-28");
        assertThat((List<?>) at(now, "$.months")).hasSize(1);
        assertThat(text(now, "$.total.spent")).isEqualTo("0.00");
        String last = json(YEAR, "financialYear", "2026-27");
        assertThat((List<?>) at(last, "$.months")).hasSize(12);
        assertThat(text(last, "$.total.spent")).isEqualTo("10.00");
        file(admin, "HSP-collections-and-expenses-2027-28-2027-04-01.pdf", YEAR_FILE, "pdf");
        file(admin, "HSP-dues-2027-04-01.xlsx", DUES_FILE, "xlsx");
        assertThat(HarmlessCellsCheck.text(file(admin, "HSP-expenses-2027-04-2027-04-01.xlsx", EXPENSES_FILE, "xlsx", "month", "2027-04"))).contains("No rows match").contains("Made on 01-Apr-2027");
    }

    /** 29 February belongs to its month. */
    @Test
    void theLeapDay() throws Exception {
        emptySociety();
        moment(LocalDate.of(2028, 3, 1), "00:05");
        expense(LocalDate.of(2028, 2, 29), "WATER", "29.02", "RECORDED", null);
        complaint("LIFT", "OPEN", india("2028-02-29T23:59"));
        assertThat(text(json(INCOME, "month", "2028-02"), "$.spent.amount")).isEqualTo("29.02");
        assertThat(text(json(INCOME), "$.spent.amount")).isEqualTo("0.00");
        String s = json(STATISTICS, "month", "2028-02");
        assertThat(text(s, "$.period.to")).isEqualTo("2028-02-29");
        assertThat(text(s, "$.total.raised")).isEqualTo("1");
    }

    /** AC-3.3, 7.6: the statistics as a file of a Committee member name nobody but the person who made it. */
    @Test
    void theStatisticsNameNoResidentAndNoAmount() throws Exception {
        emptySociety();
        day(LocalDate.of(2026, 12, 26));
        LoggedIn member = colleague(Role.COMMITTEE_MEMBER);
        LoggedIn resident = colleague(Role.OWNER);
        owner.update("update person set name = 'Resident Kulkarni' where id = ?", resident.person().getId());
        complaint(resident, "LIFT", "OPEN", india("2026-12-20T10:00"), null, null, null, null);
        for (String all : List.of(HarmlessCellsCheck.text(file(member, "HSP-complaint-statistics-2026-12-2026-12-26.xlsx", STATISTICS_FILE, "xlsx")),
                PdfText.of(file(member, "HSP-complaint-statistics-2026-27-2026-12-26.pdf", STATISTICS_FILE, "pdf", "financialYear", "2026-27")))) {
            assertThat(all).contains("Asha Patil").contains("Lift").doesNotContain("Kulkarni").doesNotContain("Lift stops").doesNotContain("between two floors").doesNotContain("₹");
        }
    }
}
