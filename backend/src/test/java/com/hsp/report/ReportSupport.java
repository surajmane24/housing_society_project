package com.hsp.report;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.billing.ChargesApi;
import com.hsp.billing.TimeTravelSupport;
import com.hsp.common.security.Role;
import com.hsp.common.testsupport.TestLogin;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import com.hsp.common.time.BusinessTime;
import com.hsp.people.entity.MemberStatus;
import com.jayway.jsonpath.JsonPath;
import java.nio.charset.StandardCharsets;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;

/**
 * What the report tests share. Bills and payments are made through the API ({@link TimeTravelSupport}), so that the ledger is real; expenses and complaints are
 * rows written straight into the database, so that they can be in any state and at any moment.
 */
abstract class ReportSupport extends TimeTravelSupport {

    static final String COLLECTIONS = "/api/v1/dashboard/collections";
    static final String INCOME = "/api/v1/dashboard/income-expenses";
    static final String COMPLAINTS = "/api/v1/dashboard/complaints";
    static final String YEAR = "/api/v1/reports/collections-expenses";
    static final String STATISTICS = "/api/v1/reports/complaint-statistics";
    static final String YEAR_FILE = YEAR + "/export";
    static final String STATISTICS_FILE = STATISTICS + "/export";
    static final String DUES_FILE = "/api/v1/dues/export";
    static final String PAYMENTS_FILE = "/api/v1/payments/export";
    static final String EXPENSES_FILE = "/api/v1/expenses/export";

    private static final String AUDIT = "created_at, created_by, updated_at, updated_by";
    private static final String NOW = "now(), 'test', now(), 'test'";

    private long lastComplaint;

    /** The admin of a new society without anything in it; the clock stays as it is. */
    void emptySociety() {
        admin = login.active(Set.of(Role.SOCIETY_ADMIN));
        api = new ChargesApi(mvc);
    }

    UUID societyId() {
        return admin.society().getId();
    }

    LoggedIn colleague(Role... roles) {
        LoggedIn in = login.login(login.member(admin.society(), TestLogin.randomMobile(), "Asha Patil", Set.of(roles), MemberStatus.ACTIVE), "WEB");
        return new LoggedIn(admin.society(), in.person(), in.member(), in.sessionId(), in.bearer());
    }

    /** The clock on this moment in India, and the admin logged in again. */
    void moment(LocalDate day, String time) {
        clock.advance(Duration.between(clock.instant(), day.atTime(LocalTime.parse(time)).atZone(BusinessTime.ASIA_KOLKATA).toInstant()));
        LoggedIn in = login.login(admin.member(), "WEB");
        admin = new LoggedIn(admin.society(), in.person(), in.member(), in.sessionId(), in.bearer());
    }

    static Instant india(String localDateTime) {
        return LocalDateTime.parse(localDateTime).atZone(BusinessTime.ASIA_KOLKATA).toInstant();
    }

    /** {@code query}: name, value, name, value. */
    ResultActions call(LoggedIn who, String path, Object... query) throws Exception {
        var request = get(path).header("Authorization", who.bearer());
        for (int i = 0; i < query.length; i += 2) {
            request.param((String) query[i], String.valueOf(query[i + 1]));
        }
        return mvc.perform(request);
    }

    /** The body of an answer that is 200. */
    String json(LoggedIn who, String path, Object... query) throws Exception {
        return call(who, path, query).andExpect(status().isOk()).andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
    }

    String json(String path, Object... query) throws Exception {
        return json(admin, path, query);
    }

    /** The file of an answer that is 200, with the headers every file has (F-012 AC-11.5) and this name. */
    byte[] file(LoggedIn who, String fileName, String path, String format, Object... query) throws Exception {
        List<Object> all = new ArrayList<>(List.of("format", format));
        all.addAll(List.of(query));
        var answer = call(who, path, all.toArray()).andExpect(status().isOk()).andReturn().getResponse();
        assertThat(answer.getHeader("Content-Disposition")).startsWith("attachment").contains(fileName);
        assertThat(answer.getHeader("Cache-Control")).contains("no-store");
        assertThat(answer.getHeader("X-Content-Type-Options")).isEqualTo("nosniff");
        assertThat(answer.getContentType()).isEqualTo("pdf".equals(format) ? "application/pdf" : "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");
        return answer.getContentAsByteArray();
    }

    /** The audit rows of the exports of the society, newest last. */
    List<String> exports() {
        return owner.queryForList("select detail::text from audit_log where action = 'EXPORT' and society_id = ? order by occurred_at", String.class, societyId());
    }

    static <T> T at(String json, String path) {
        return JsonPath.read(json, path);
    }

    /** A count or an amount as text. */
    static String text(String json, String path) {
        return String.valueOf(JsonPath.<Object>read(json, path));
    }

    /** 400 for exactly this field. */
    void refused(String path, String field, Object... query) throws Exception {
        call(admin, path, query).andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("VALIDATION_FAILED")).andExpect(jsonPath("$.fieldErrors.length()").value(1))
                .andExpect(jsonPath("$.fieldErrors[0].field").value(field)).andExpect(jsonPath("$.fieldErrors[0].message").isNotEmpty());
    }

    // ---- money

    ChargesApi charges() {
        return new ChargesApi(mvc);
    }

    /** Opening dues (or an opening advance) of one flat. */
    static String opening(String flat, String owes, String advance) {
        return "{\"flatId\":\"" + flat + "\",\"owes\":" + (owes == null ? "null" : "\"" + owes + "\"") + ",\"advance\":" + (advance == null ? "null" : "\"" + advance + "\"") + ",\"version\":null}";
    }

    void openings(LocalDate asOn, String... rows) throws Exception {
        api.put(admin, "/api/v1/opening-balances", "{\"asOn\":\"" + asOn + "\",\"setupVersion\":null,\"rows\":[" + String.join(",", rows) + "]}").andExpect(status().isOk());
    }

    String paid(String flat, String amount, String reference, LocalDate receivedOn) throws Exception {
        return at(payOn(flat, amount, reference, receivedOn), "$.payment.id");
    }

    void cancelBill(String id) throws Exception {
        api.post(admin, "/api/v1/bills/" + id + "/cancel", "{\"reason\":\"Made by mistake\",\"version\":0}").andExpect(status().isOk());
    }

    void waiveLateFee(String billId) throws Exception {
        api.post(admin, "/api/v1/bills/" + billId + "/waive-late-fee", "{\"reason\":\"Committee decision\"}").andExpect(status().isOk());
    }

    /** {@link #billId} finds a one-time bill of the month too. */
    String monthlyBill(String flat, YearMonth month) {
        return owner.queryForObject("select id::text from bill where kind = 'MONTHLY' and flat_id = ?::uuid and billing_month = ?", String.class, flat, month.atDay(1));
    }

    String oneTimeBill(String chargeId, String flat) {
        return owner.queryForObject("select id::text from bill where one_time_charge_id = ?::uuid and flat_id = ?::uuid", String.class, chargeId, flat);
    }

    // ---- expenses

    /** An expense in this state; approved or rejected by {@code second}. */
    UUID expense(LocalDate day, String category, String amount, String state, LoggedIn second) {
        UUID id = UUID.randomUUID();
        boolean sent = !Set.of("RECORDED", "CANCELLED").contains(state);
        owner.update("insert into expense (id, society_id, " + AUDIT + ", expense_date, category, vendor, amount, status, entered_by_member_id, entered_at, sender_member_id, sent_at, submission_no,"
                + " approved_by_member_id, approved_at, rejected_by_member_id, rejected_at, reject_reason, cancelled_by_member_id, cancelled_at, cancel_reason, request_key, request_hash)"
                + " select ?, ?, " + NOW + ", ?, ?, 'Sharma Electricals', ?::numeric, s.state, s.me, now(), case when s.sent then s.me end, case when s.sent then now() end, case when s.sent then 1 else 0 end,"
                + " case when s.state = 'APPROVED' then s.other end, case when s.state = 'APPROVED' then now() end, case when s.state = 'REJECTED' then s.other end,"
                + " case when s.state = 'REJECTED' then now() end, case when s.state = 'REJECTED' then 'The bill is missing' end, case when s.state = 'CANCELLED' then s.me end,"
                + " case when s.state = 'CANCELLED' then now() end, case when s.state = 'CANCELLED' then 'Typed in twice' end, gen_random_uuid(), repeat('0', 64)"
                + " from (select ?::text as state, ?::uuid as me, ?::uuid as other, ?::boolean as sent) s", id, societyId(), day, category, amount, state, admin.member().getId(),
                second == null ? null : second.member().getId(), sent);
        return id;
    }

    void cancelExpense(UUID id) throws Exception {
        long version = owner.queryForObject("select version from expense where id = ?", Long.class, id);
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post("/api/v1/expenses/" + id + "/cancel").header("Authorization", admin.bearer())
                .contentType(MediaType.APPLICATION_JSON).content("{\"version\":" + version + ",\"reason\":\"Typed in twice\"}")).andExpect(status().isOk());
    }

    // ---- complaints

    /** An open, running or resolved complaint about a common area. */
    UUID complaint(String category, String state, Instant raised) {
        return complaint(admin, category, state, raised, null, null, null, null);
    }

    /** One that was closed; {@code stars} null: without a rating, else given an hour after the closing. */
    UUID closed(String category, String how, Instant raised, Instant closed, Integer stars) {
        return complaint(admin, category, "CLOSED", raised, how, closed, stars, stars == null ? null : closed.plus(Duration.ofHours(1)));
    }

    UUID complaint(LoggedIn raiser, String category, String state, Instant raised, String how, Instant closed, Integer stars, Instant rated) {
        UUID id = UUID.randomUUID();
        boolean resolved = "RESOLVED".equals(state) || "CLOSED".equals(state) && !"WITHDRAWN".equals(how);
        int n = owner.update("insert into complaint (id, society_id, " + AUDIT + ", number, category, about, title, description, status, closed_how, closed_at, raised_by_member_id, raised_at,"
                + " answer_by, solve_from, solve_by, resolved_at, last_public_at, rating_stars, rated_at, request_key, request_hash)"
                + " values (?, ?, " + NOW + ", ?, ?, 'COMMON_AREA', 'Lift stops', 'It stops between two floors.', ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, gen_random_uuid(), repeat('0', 64))",
                id, societyId(), ++lastComplaint, category, state, how, time(closed), raiser.member().getId(), time(raised), time(raised.plus(Duration.ofHours(4))), time(raised),
                time(raised.plus(Duration.ofDays(2))), resolved ? time(raised.plus(Duration.ofMinutes(5))) : null, time(raised), stars, time(rated));
        assertThat(n).isEqualTo(1);
        return id;
    }

    private static Timestamp time(Instant at) {
        return at == null ? null : Timestamp.from(at);
    }
}
