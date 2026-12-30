package com.hsp.report;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.head;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.billing.PaymentsApi;
import com.hsp.common.security.Role;
import com.hsp.common.spreadsheet.HarmlessCellsCheck;
import com.hsp.common.testsupport.ResidentApiSupport;
import com.hsp.common.testsupport.TestLogin;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import com.hsp.people.entity.MemberStatus;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.mock.web.MockHttpServletResponse;

/** F-012, written by the security tester: who gets a figure or a file with names and debts, and what a file leaves behind. */
@ExtendWith(OutputCaptureExtension.class)
class ReportSecurityIT extends ReportSupport {

    private static final LocalDate TODAY = LocalDate.of(2026, 12, 26);
    private static final Set<Role> MONEY = Set.of(Role.SOCIETY_ADMIN, Role.TREASURER);
    private static final Set<Role> COMPLAINT = Set.of(Role.SOCIETY_ADMIN, Role.COMMITTEE_MEMBER);
    private static final String DAYS = "&receivedFrom=2026-12-01&receivedTo=2026-12-31";

    /** Typed from section 4a of the requirements, NOT taken from {@code RolePermissions}: a role that gets a permission too many turns this red. */
    private static Map<String, Set<Role>> addresses() {
        Map<String, Set<Role>> a = new LinkedHashMap<>();
        List.of(COLLECTIONS, INCOME, YEAR, YEAR_FILE + "?format=xlsx", YEAR_FILE + "?format=pdf", DUES_FILE + "?format=xlsx", DUES_FILE + "?format=pdf", DUES_FILE + "?format=xlsx&view=ADVANCE",
                PAYMENTS_FILE + "?format=xlsx" + DAYS, EXPENSES_FILE + "?format=xlsx&month=2026-12").forEach(p -> a.put(p, MONEY));
        List.of(COMPLAINTS, STATISTICS, STATISTICS_FILE + "?format=xlsx", STATISTICS_FILE + "?format=pdf").forEach(p -> a.put(p, COMPLAINT));
        return a;
    }

    private int answer(LoggedIn who, String path) throws Exception {
        return mvc.perform(get(path).header("Authorization", who.bearer())).andReturn().getResponse().getStatus();
    }

    /** A flat with dues whose owner has a name that must not be seen elsewhere; returns the ten digits of his number. */
    private String aSocietyWithADebtor(String name) throws Exception {
        society("A", 2, "500.00", TODAY, YearMonth.of(2026, 12), null);
        openings(LocalDate.of(2026, 11, 30), opening(flats.get(0), "1234.00", null));
        var member = login.member(admin.society(), TestLogin.randomMobile(), name, Set.of(Role.OWNER), MemberStatus.ACTIVE);
        ResidentApiSupport.newLink(new LoggedIn(admin.society(), null, member, null, null), UUID.fromString(flats.get(0)), "OWNER", null);
        String mobile = owner.queryForObject("select mobile from person where id = ?", String.class, member.getPersonId());
        return mobile.substring(mobile.length() - 10);
    }

    @Test
    void sixRolesAndEveryAddress() throws Exception {
        emptySociety();
        day(TODAY);
        for (Role role : List.of(Role.SOCIETY_ADMIN, Role.TREASURER, Role.COMMITTEE_MEMBER, Role.OWNER, Role.TENANT, Role.FAMILY_MEMBER)) {
            LoggedIn who = colleague(role);
            for (Map.Entry<String, Set<Role>> a : addresses().entrySet()) {
                boolean may = a.getValue().contains(role);
                assertThat(answer(who, a.getKey())).as(role + " " + a.getKey()).isEqualTo(may ? 200 : 403);
                if (!may) {
                    // the other ways to ask for the same address give nothing either
                    assertThat(mvc.perform(head(a.getKey()).header("Authorization", who.bearer())).andReturn().getResponse().getStatus()).as("HEAD " + role + " " + a.getKey()).isEqualTo(403);
                    assertThat(mvc.perform(post(a.getKey()).header("Authorization", who.bearer())).andReturn().getResponse().getStatus()).as("POST " + role + " " + a.getKey()).isGreaterThanOrEqualTo(400);
                    String[] parts = a.getKey().split("\\?", 2);
                    assertThat(answer(who, parts[0] + "/" + (parts.length > 1 ? "?" + parts[1] : ""))).as("slash " + role + " " + a.getKey()).isGreaterThanOrEqualTo(400);
                }
            }
            int files = owner.queryForObject("select count(*) from export_attempt where member_id = ?", Integer.class, who.member().getId());
            assertThat(files).as("files of " + role).isEqualTo((int) addresses().entrySet().stream().filter(e -> e.getKey().contains("export") && e.getValue().contains(role)).count());
        }
    }

    /** The token still has time to run: the end of the session must count at once, also for a file. */
    @Test
    void afterLogoutNoFigureAndNoFile() throws Exception {
        emptySociety();
        day(TODAY);
        LoggedIn who = colleague(Role.TREASURER);
        assertThat(answer(who, DUES_FILE + "?format=xlsx")).isEqualTo(200);
        owner.update("update login_session set ended_at = now(), end_reason = 'LOGOUT' where id = ?", who.sessionId());
        for (String path : addresses().keySet()) {
            assertThat(answer(who, path)).as(path).isEqualTo(401);
        }
    }

    /** The dues file: one name for a flat and no number; the answer may not be kept; audit row, log and file name hold nothing personal. */
    @Test
    void theFileOfTheDebtorsLeavesNoTraceOfAName(CapturedOutput out) throws Exception {
        String mobile = aSocietyWithADebtor("Qwertina Debtor");
        for (String format : List.of("xlsx", "pdf")) {
            MockHttpServletResponse r = call(admin, DUES_FILE, "format", format, "overdueOnly", "true", "search", "a-1").andExpect(status().isOk()).andReturn().getResponse();
            assertThat(r.getHeader("Cache-Control")).isEqualTo("no-store");
            assertThat(r.getHeader("X-Content-Type-Options")).isEqualTo("nosniff");
            assertThat(r.getHeader("Content-Disposition")).isEqualTo("attachment; filename=\"HSP-overdue-dues-2026-12-26." + format + "\"; filename*=UTF-8''HSP-overdue-dues-2026-12-26." + format);
            if ("xlsx".equals(format)) {
                assertThat(HarmlessCellsCheck.text(r.getContentAsByteArray())).contains("Qwertina Debtor").doesNotContain(mobile);
            }
        }
        assertThat(exports()).hasSize(2).allSatisfy(row -> assertThat(row).contains("\"searchUsed\": true").doesNotContain("Qwertina").doesNotContain("a-1").doesNotContain("A-1").doesNotContain("1234"));
        assertThat(out.getOut()).contains("Export DUES XLSX").contains("Export DUES PDF").doesNotContain("Qwertina").doesNotContain(mobile).doesNotContain("1234.00");
    }

    /** Days far outside a calendar, a zero byte, a format given twice, an order nobody offers: a clean refusal or an empty file, never a server error. */
    @Test
    void oddValuesNeverEndInAServerError() throws Exception {
        emptySociety();
        day(TODAY);
        for (String[] q : new String[][] {{PAYMENTS_FILE, "receivedFrom", "2026-12-31", "receivedTo", "2026-12-01"}, {PAYMENTS_FILE, "receivedFrom", "0001-01-01", "receivedTo", "0001-01-02"},
                {PAYMENTS_FILE, "receivedFrom", "2026-12-01", "receivedTo", "2026-12-31", "sort", "createdBy,asc"}, {DUES_FILE, "search", "%_\\'\";--"}, {DUES_FILE, "sort", "(select 1),asc"},
                {DUES_FILE, "wingId", "' or 1=1"}, {EXPENSES_FILE, "month", "2026-12", "search", "' or '1'='1"}, {YEAR_FILE, "financialYear", "2026-27\r\nX-Evil: 1"}, {YEAR_FILE, "format", "pdf"}}) {
            String[] rest = java.util.Arrays.copyOfRange(q, 1, q.length);
            List<Object> all = new java.util.ArrayList<>(List.of("format", "xlsx"));
            all.addAll(List.of(rest));
            MockHttpServletResponse r = call(admin, q[0], all.toArray()).andReturn().getResponse();
            assertThat(r.getStatus()).as(String.join(" ", q)).isIn(200, 400);
            assertThat(r.getHeader("X-Evil")).isNull();
        }
    }

    /** SEC-1 (= BUG-1), B-082 (turned round from knownGap_): the payments, the expenses and the dues show the typed characters. A name of a person cannot hold such a code. */
    @Test
    void sec1_typedCharacterCodesStayTheTypedTextInTheFiles() throws Exception {
        society("A", 1, "500.00", TODAY, YearMonth.of(2026, 12), null);
        api.pay(admin, PaymentsApi.form(flats.get(0), "10.00", "UPI", TODAY, "REF100001", null, null, null, "_x003D_2*3", "_x003D_1+1")).andExpect(status().isCreated());
        byte[] payments = file(admin, "HSP-payments-", PAYMENTS_FILE, "xlsx", "receivedFrom", TODAY, "receivedTo", TODAY);
        assertThat(HarmlessCellsCheck.text(payments)).contains("_x003D_1+1").contains("_x003D_2*3").doesNotContain("=1+1").doesNotContain("=2*3");
        owner.update("update expense set description = '_x000D_ and _x003D_4+4', vendor = 'Lift _x0041_' where id = ?", expense(TODAY, "LIFT", "10.00", "RECORDED", null));
        byte[] expenses = file(admin, "HSP-expenses-", EXPENSES_FILE, "xlsx", "month", "2026-12");
        assertThat(HarmlessCellsCheck.text(expenses)).contains("_x000D_ and _x003D_4+4").contains("Lift _x0041_").doesNotContain("=4+4");
        // the one typed text of the dues file is what was searched for
        assertThat(HarmlessCellsCheck.text(file(admin, "HSP-dues-", DUES_FILE, "xlsx", "search", "_x003D_5+5"))).contains("_x003D_5+5").doesNotContain("=5+5");
        for (byte[] file : List.of(payments, expenses)) {
            assertThat(HarmlessCellsCheck.dangerousTexts(file)).isEmpty();
        }
        api.post(admin, "/api/v1/flats/" + flats.get(0) + "/owners", "{\"person\":{\"name\":\"_x003D_1+1\",\"email\":\"t9811122234@example.in\",\"mobile\":\"9811122234\"},\"ownerSince\":\"2020-01-01\",\"flatVersion\":0}")
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.fieldErrors.length()").value(1)).andExpect(jsonPath("$.fieldErrors[0].field").value("person.name"));
    }
}
