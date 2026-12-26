package com.hsp.report;

import static org.assertj.core.api.Assertions.assertThat;

import com.hsp.common.security.Role;
import com.hsp.common.testsupport.JvmTimeZone;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import com.hsp.complaint.entity.ComplaintCategory;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

/** F-012 US-7 and AC-13.1: raised, closed and rated in a period, on the dashboard and in the statistics, on a computer in UTC; and that no figure crosses into another society. */
class ReportComplaintsIT extends ReportSupport {

    @RegisterExtension
    static final JvmTimeZone ZONE = new JvmTimeZone("UTC");

    private void raisedAndClosed(String month, String raised, String... closed) throws Exception {
        String c = json(COMPLAINTS, "month", month);
        assertThat(text(c, "$.raised")).as("raised in %s", month).isEqualTo(raised);
        assertThat(List.of(text(c, "$.closed.total"), text(c, "$.closed.confirmed"), text(c, "$.closed.auto"), text(c, "$.closed.withdrawn"))).as("closed in %s", month).containsExactly(closed);
    }

    /** AC-7.2, AC-7.7. */
    @Test
    void theMonthOfAComplaintIsThatOfIndia() throws Exception {
        emptySociety();
        moment(LocalDate.of(2027, 1, 10), "12:00");
        complaint("LIFT", "OPEN", india("2026-11-30T23:59"));
        complaint("LIFT", "OPEN", india("2026-12-01T00:00"));
        complaint("LIFT", "OPEN", india("2026-12-31T23:50"));
        complaint("LIFT", "RESOLVED", india("2027-01-01T00:10"));
        closed("LIFT", "CONFIRMED", india("2026-12-20T10:00"), india("2026-12-31T23:50"), null);
        closed("LIFT", "AUTO", india("2026-12-20T10:00"), india("2027-01-01T00:10"), null);
        closed("LIFT", "WITHDRAWN", india("2026-12-20T10:00"), india("2027-01-01T00:00"), null);
        raisedAndClosed("2026-11", "1", "0", "0", "0", "0");
        raisedAndClosed("2026-12", "5", "1", "1", "0", "0");
        raisedAndClosed("2027-01", "1", "2", "0", "1", "1");
        String c = json(COMPLAINTS);
        assertThat(List.of(text(c, "$.now.open"), text(c, "$.now.resolved"))).as("the numbers of now follow no month").containsExactly("3", "1");
        assertThat(json(COMPLAINTS, "month", "2026-11")).contains("\"open\":3");
    }

    /** AC-7.3 to AC-7.5. */
    @Test
    void statisticsOfAYear() throws Exception {
        emptySociety();
        moment(LocalDate.of(2027, 1, 10), "12:00");
        complaint("LIFT", "OPEN", india("2026-04-01T00:00"));
        complaint("LIFT", "OPEN", india("2026-03-31T23:59")); // the year before
        closed("LIFT", "WITHDRAWN", india("2026-05-01T10:00"), india("2026-05-02T10:00"), null);
        closed("PARKING", "CONFIRMED", india("2026-05-01T10:00"), india("2026-06-01T10:00"), 5);
        closed("PARKING", "AUTO", india("2026-03-01T10:00"), india("2026-04-01T00:30"), 4); // raised before the year, closed and rated in it
        closed("PARKING", "CONFIRMED", india("2026-02-01T10:00"), india("2026-03-31T22:00"), 1); // rated before the year
        closed("OTHER", "CONFIRMED", india("2026-07-01T10:00"), india("2026-07-02T10:00"), 4);
        LoggedIn gone = colleague(Role.TENANT);
        complaint(gone, "OTHER", "CLOSED", india("2026-07-01T10:00"), "CONFIRMED", india("2026-07-03T10:00"), 4, india("2026-07-03T11:00"));
        owner.update("update society_member set status = 'DEACTIVATED' where id = ?", gone.member().getId()); // somebody who has left
        owner.update("update complaint set title = null, title_removed_at = now(), description = null, description_removed_at = now() where society_id = ? and number = 1", societyId());

        String s = json(STATISTICS, "financialYear", "2026-27");
        assertThat(List.of(text(s, "$.period.kind"), text(s, "$.period.value"), text(s, "$.period.from"), text(s, "$.period.to"))).containsExactly("FINANCIAL_YEAR", "2026-27", "2026-04-01", "2027-03-31");
        List<Map<String, Object>> rows = at(s, "$.categories");
        assertThat(rows).extracting(r -> r.get("category")).as("all 11, those with 0 too").containsExactlyElementsOf(Arrays.stream(ComplaintCategory.values()).map(Enum::name).toList()).hasSize(11);
        assertThat(rows).filteredOn(r -> !r.get("raised").equals(0)).extracting(r -> r.get("category") + " " + r.get("raised") + " " + r.get("notClosed"))
                .containsExactlyInAnyOrder("LIFT 2 1", "PARKING 1 0", "OTHER 2 0");
        assertThat(List.of(text(s, "$.total.raised"), text(s, "$.total.notClosed"))).containsExactly("5", "1");
        assertThat(List.of(text(s, "$.closed.total"), text(s, "$.closed.confirmed"), text(s, "$.closed.auto"), text(s, "$.closed.withdrawn"))).containsExactly("5", "3", "1", "1");
        assertThat(List.of(text(s, "$.ratings.average"), text(s, "$.ratings.count"))).as("17 stars, 4 ratings: 4.25").containsExactly("4.3", "4");

        String empty = json(STATISTICS, "month", "2026-10");
        assertThat(text(empty, "$.period.kind")).isEqualTo("MONTH");
        assertThat((List<?>) at(empty, "$.categories")).hasSize(11);
        assertThat(((Map<String, Object>) at(empty, "$.ratings")).get("average")).as("no rating in the period").isNull();
        assertThat(text(empty, "$.ratings.count")).isEqualTo("0");

        // the category it has now
        owner.update("update complaint set category = 'WATER_PLUMBING' where society_id = ? and number = 1", societyId());
        assertThat((List<Integer>) at(json(STATISTICS, "financialYear", "2026-27"), "$.categories[?(@.category == 'WATER_PLUMBING')].raised")).containsExactly(1);
    }

    /** E4, E6: one period, and a year that can be chosen. */
    @Test
    void theYearsThatCanBeChosen() throws Exception {
        emptySociety();
        moment(LocalDate.of(2026, 12, 23), "12:00"); // the first month is January 2022, of 2021-22
        for (String path : List.of(YEAR, STATISTICS)) {
            assertThat(json(path, "financialYear", "2021-22")).isNotBlank();
            assertThat(json(path, "financialYear", "2026-27")).isNotBlank();
            for (String bad : List.of("2020-21", "2027-28", "2026-28", "2026", "2026-2027", "abcd-ef", "")) {
                refused(path, "financialYear", "financialYear", bad);
            }
        }
        refused(STATISTICS, "financialYear", "month", "2026-12", "financialYear", "2026-27");
    }

    /** AC-13.1: B has more of everything; nothing of it is in a figure of A, and the other way round. */
    @Test
    void twoSocieties() throws Exception {
        LoggedIn a = filled("A", 1, "100.00");
        String before = figures();
        LoggedIn b = filled("B", 3, "7000.00");
        String ofB = figures();
        assertThat(ofB).contains("21000.00").doesNotContain("\"100.00\"");
        admin = new LoggedIn(a.society(), a.person(), a.member(), a.sessionId(), login.login(a.member(), "WEB").bearer());
        assertThat(figures()).isEqualTo(before).contains("\"100.00\"").doesNotContain("7000.00", "21000.00");
        assertThat(b.society().getId()).isNotEqualTo(a.society().getId());
    }

    private LoggedIn filled(String wing, int count, String amount) throws Exception {
        society(wing, count, amount, LocalDate.of(2026, 12, 1), YearMonth.of(2026, 12), OFF);
        run(YearMonth.of(2026, 12));
        for (int i = 0; i < count; i++) {
            expense(LocalDate.of(2026, 12, 1), "WATER", amount, "RECORDED", null);
            complaint(count == 1 ? "LIFT" : "PARKING", "OPEN", india("2026-12-01T10:0" + i));
        }
        paid(flats.get(0), amount, "UPI0000001", LocalDate.of(2026, 12, 1));
        day(LocalDate.of(2026, 12, 20));
        return admin;
    }

    private String figures() throws Exception {
        moment(LocalDate.of(2026, 12, 20), "12:00");
        return (json(COLLECTIONS) + json(INCOME) + json(COMPLAINTS) + json(YEAR) + json(STATISTICS)).replaceAll("\"(asOf|madeAt)\":\"[^\"]+\"", "");
    }
}
