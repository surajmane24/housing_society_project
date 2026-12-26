package com.hsp.report;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

import com.hsp.common.security.Permission;
import com.hsp.common.security.Role;
import com.hsp.common.testsupport.AbstractPermissionMatrixIT;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

/** F-012 AC-3.2 to AC-3.6, AC-6.7, AC-7.8, AC-13.3, design 7.1: who gets which part, for the six roles and the unions; and that an answer holds nothing of another part. */
class ReportPermissionMatrixIT extends AbstractPermissionMatrixIT {

    @Autowired @Qualifier("requestMappingHandlerMapping") RequestMappingHandlerMapping mappings;

    @Override
    protected List<Action> actions() {
        return List.of(
                new Action("dashboard: collections", Permission.DUES_VIEW, id -> get(ReportSupport.COLLECTIONS)),
                new Action("dashboard: income and expenses", Permission.EXPENSES_VIEW, id -> get(ReportSupport.INCOME)),
                new Action("dashboard: complaints", Permission.COMPLAINTS_MANAGE, id -> get(ReportSupport.COMPLAINTS)),
                new Action("report: collections and expenses", Permission.DUES_VIEW, id -> get(ReportSupport.YEAR)),
                new Action("report: complaint statistics", Permission.COMPLAINTS_MANAGE, id -> get(ReportSupport.STATISTICS)),
                new Action("file: collections and expenses", Permission.DUES_VIEW, id -> get(ReportSupport.YEAR_FILE + "?format=xlsx")),
                new Action("file: complaint statistics", Permission.COMPLAINTS_MANAGE, id -> get(ReportSupport.STATISTICS_FILE + "?format=pdf")));
    }

    /** No address of the reports without a line above. */
    @Test
    void everyEndpointIsInTheMatrix() {
        assertThat(mappings.getHandlerMethods().values().stream().filter(h -> h.getBeanType().getPackageName().startsWith("com.hsp.report"))).hasSize(actions().size());
    }

    /** AC-3.4. */
    @Test
    void theUnionsOfTheRequirements() throws Exception {
        checkRoles(Set.of(Role.TREASURER, Role.COMMITTEE_MEMBER));
        checkRoles(Set.of(Role.COMMITTEE_MEMBER, Role.TENANT));
        checkRoles(Set.of(Role.OWNER, Role.TREASURER));
        checkRoles(Set.of(Role.SOCIETY_ADMIN, Role.OWNER));
    }

    /** Written out by hand from section 4a of the requirements, not read from the permission table: a change of that table is noticed here. */
    @Test
    void theTableOfTheRequirements() throws Exception {
        List<String> money = List.of(ReportSupport.COLLECTIONS, ReportSupport.INCOME, ReportSupport.YEAR);
        List<String> complaints = List.of(ReportSupport.COMPLAINTS, ReportSupport.STATISTICS);
        Map<Role, List<String>> allowed = new LinkedHashMap<>();
        allowed.put(Role.SOCIETY_ADMIN, java.util.stream.Stream.concat(money.stream(), complaints.stream()).toList());
        allowed.put(Role.TREASURER, money);
        allowed.put(Role.COMMITTEE_MEMBER, complaints);
        allowed.put(Role.OWNER, List.of());
        allowed.put(Role.TENANT, List.of());
        allowed.put(Role.FAMILY_MEMBER, List.of());
        assertThat(allowed.keySet()).containsExactlyInAnyOrder(Role.values());
        for (var e : allowed.entrySet()) {
            LoggedIn in = login.active(Set.of(e.getKey()));
            for (String path : allowed.get(Role.SOCIETY_ADMIN)) {
                assertThat(status(in, path)).as("%s, %s", e.getKey(), path).isEqualTo(e.getValue().contains(path) ? 200 : 403);
                assertThat(status(in, path + "?month=2099-01")).as("%s, %s, refused before anything is worked out", e.getKey(), path).isIn(e.getValue().contains(path) ? List.of(200, 400) : List.of(403));
            }
            // the files: with the list or the report they belong to, in both formats
            for (String format : List.of("xlsx", "pdf")) {
                assertThat(status(in, ReportSupport.YEAR_FILE + "?format=" + format)).as("%s, year %s", e.getKey(), format).isEqualTo(e.getValue().contains(ReportSupport.YEAR) ? 200 : 403);
                assertThat(status(in, ReportSupport.DUES_FILE + "?format=" + format)).as("%s, dues %s", e.getKey(), format).isEqualTo(e.getValue().contains(ReportSupport.YEAR) ? 200 : 403);
                // Excel only: a person who may not see the list is told that first
                int listFile = !e.getValue().contains(ReportSupport.YEAR) ? 403 : "xlsx".equals(format) ? 200 : 400;
                assertThat(status(in, ReportSupport.PAYMENTS_FILE + "?receivedFrom=2026-12-01&receivedTo=2026-12-31&format=" + format)).as("%s, payments %s", e.getKey(), format).isEqualTo(listFile);
                assertThat(status(in, ReportSupport.EXPENSES_FILE + "?month=2026-12&format=" + format)).as("%s, expenses %s", e.getKey(), format).isEqualTo(listFile);
                assertThat(status(in, ReportSupport.STATISTICS_FILE + "?format=" + format)).as("%s, statistics %s", e.getKey(), format)
                        .isEqualTo(e.getValue().contains(ReportSupport.STATISTICS) ? 200 : 403);
            }
        }
    }

    /** AC-3.2, AC-3.3: what is not there, not only what is shown. Every key of every answer, for the person with the least that gets it. */
    @Test
    void anAnswerHoldsNoFigureOfAnotherPart() throws Exception {
        LoggedIn treasurer = login.active(Set.of(Role.TREASURER));
        for (String path : List.of(ReportSupport.COLLECTIONS, ReportSupport.INCOME, ReportSupport.YEAR)) {
            assertThat(keys(treasurer, path)).as(path).noneMatch(k -> k.matches("(?i).*(complaint|open|inProgress|resolved|pastTarget|unassigned|raised|closed|rating).*"));
        }
        LoggedIn handler = login.active(Set.of(Role.COMMITTEE_MEMBER));
        for (String path : List.of(ReportSupport.COMPLAINTS, ReportSupport.STATISTICS)) {
            assertThat(keys(handler, path)).as(path).noneMatch(k -> k.matches("(?i).*(amount|bill|received|dues|spent|payment|expense|advance|overdue|flat|money).*"));
        }
        assertThat(keys(treasurer, ReportSupport.COLLECTIONS)).contains("billed", "received", "dues", "bands");
        assertThat(keys(handler, ReportSupport.COMPLAINTS)).contains("raised", "closed", "pastTarget");
    }

    private int status(LoggedIn in, String path) throws Exception {
        return mvc.perform(get(path).header("Authorization", in.bearer())).andReturn().getResponse().getStatus();
    }

    /** The names of all fields, however deep. */
    private Set<String> keys(LoggedIn in, String path) throws Exception {
        String body = mvc.perform(get(path).header("Authorization", in.bearer())).andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        Set<String> keys = java.util.regex.Pattern.compile("\"([A-Za-z]+)\":").matcher(body).results().map(m -> m.group(1)).collect(Collectors.toSet());
        assertThat(keys).as(path).isNotEmpty();
        return keys;
    }
}
