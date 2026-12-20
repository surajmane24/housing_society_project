package com.hsp.billing;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.common.security.Role;
import com.hsp.common.testsupport.AbstractIntegrationTest;
import com.hsp.common.testsupport.OwnerJdbc;
import com.hsp.common.testsupport.TestLogin;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import com.hsp.flat.FlatApi;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

/** F-004 US-4 (AC-4.1 to 4.6): settings: defaults, save with audit, field errors, locked first month, readiness, stale version. */
class BillingSettingsIT extends AbstractIntegrationTest {

    static final String URL = "/api/v1/billing-settings";
    @Autowired MockMvc mvc;
    @Autowired TestLogin login;
    final JdbcTemplate jdbc = OwnerJdbc.template();

    FlatApi api() {
        return new FlatApi(mvc);
    }

    static YearMonth now() {
        return YearMonth.now(ZoneId.of("Asia/Kolkata"));
    }

    static String body(boolean auto, String month, int billDay, int dueDays, String note, Long version) {
        return "{\"autoBilling\":" + auto + ",\"firstBillingMonth\":" + (month == null ? "null" : "\"" + month + "\"") + ",\"billDay\":" + billDay
                + ",\"dueDays\":" + dueDays + ",\"billNote\":" + (note == null ? "null" : "\"" + note + "\"") + ",\"version\":" + version + "}";
    }

    @Test
    void defaultsWhenNeverSaved() throws Exception {
        LoggedIn admin = login.active(Set.of(Role.SOCIETY_ADMIN));
        api().get(admin, URL).andExpect(status().isOk()).andExpect(jsonPath("$.autoBilling").value(false)).andExpect(jsonPath("$.firstBillingMonth").value((Object) null))
                .andExpect(jsonPath("$.billDay").value(1)).andExpect(jsonPath("$.dueDays").value(15)).andExpect(jsonPath("$.billNote").value((Object) null))
                .andExpect(jsonPath("$.version").value((Object) null)).andExpect(jsonPath("$.billsExist").value(false))
                .andExpect(jsonPath("$.firstOpenMonth").value(now().toString())).andExpect(jsonPath("$.activeHeadCount").value(0));
    }

    @Test
    void saveWritesAuditWithOldAndNew() throws Exception {
        LoggedIn admin = login.active(Set.of(Role.SOCIETY_ADMIN));
        String m = now().toString();
        api().put(admin, URL, body(false, m, 5, 20, "Pay by UPI\\nThank you", null)).andExpect(status().isOk())
                .andExpect(jsonPath("$.firstBillingMonth").value(m)).andExpect(jsonPath("$.billDay").value(5)).andExpect(jsonPath("$.dueDays").value(20))
                .andExpect(jsonPath("$.billNote").value("Pay by UPI\nThank you")).andExpect(jsonPath("$.version").value(0));
        assertThat(jdbc.queryForObject("select count(*) from audit_log where action = 'BILLING_SETTINGS_CHANGED' and society_id = ?", Integer.class, admin.society().getId()))
                .isEqualTo(1);
        api().put(admin, URL, body(false, m, 7, 20, "Pay by UPI\\nThank you", 0L)).andExpect(status().isOk()).andExpect(jsonPath("$.version").value(1));
        String detail = jdbc.queryForObject("select detail::text from audit_log where action = 'BILLING_SETTINGS_CHANGED' and society_id = ? order by occurred_at desc limit 1",
                String.class, admin.society().getId());
        assertThat(detail).contains("\"billDay\"").contains("5").contains("7").doesNotContain("dueDays");
    }

    @Test
    void fieldErrorsLeaveTheRowUnchanged() throws Exception {
        LoggedIn admin = login.active(Set.of(Role.SOCIETY_ADMIN));
        String m = now().toString();
        api().put(admin, URL, body(false, m, 1, 15, null, null)).andExpect(status().isOk());
        String far = now().plusMonths(13).toString();
        String[][] cases = {
                {body(false, m, 0, 15, null, 0L), "billDay"}, {body(false, m, 29, 15, null, 0L), "billDay"},
                {body(false, m, 1, 61, null, 0L), "dueDays"}, {body(false, far, 1, 15, null, 0L), "firstBillingMonth"},
                {body(false, m, 1, 15, "x".repeat(501), 0L), "billNote"}, {body(false, m, 1, 15, "bad\\u202etext", 0L), "billNote"}};
        for (String[] c : cases) {
            api().put(admin, URL, c[0]).andExpect(status().isBadRequest()).andExpect(jsonPath("$.fieldErrors[?(@.field=='" + c[1] + "')]").exists());
        }
        api().get(admin, URL).andExpect(jsonPath("$.version").value(0)).andExpect(jsonPath("$.billDay").value(1));
    }

    @Test
    void firstMonthLockedOnceBillsExist() throws Exception {
        LoggedIn admin = login.active(Set.of(Role.SOCIETY_ADMIN));
        String m = now().toString();
        api().put(admin, URL, body(false, m, 1, 15, null, null)).andExpect(status().isOk());
        BillingTestData.insertBill(jdbc, admin.society().getId(), now().atDay(1), "2026-27", 1);
        api().put(admin, URL, body(false, now().minusMonths(1).toString(), 1, 15, null, 0L)).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("FIRST_MONTH_LOCKED"));
        api().put(admin, URL, body(false, m, 9, 15, null, 0L)).andExpect(status().isOk()).andExpect(jsonPath("$.billDay").value(9))
                .andExpect(jsonPath("$.billsExist").value(true));
    }

    @Test
    void autoOnNeedsMonthAndActiveHead() throws Exception {
        LoggedIn admin = login.active(Set.of(Role.SOCIETY_ADMIN));
        api().put(admin, URL, body(true, null, 1, 15, null, null)).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("BILLING_NOT_READY"))
                .andExpect(jsonPath("$.missing[0]").value("FIRST_BILLING_MONTH")).andExpect(jsonPath("$.missing[1]").value("ACTIVE_HEAD"));
        api().put(admin, URL, body(true, now().toString(), 1, 15, null, null)).andExpect(status().isConflict())
                .andExpect(jsonPath("$.missing[0]").value("ACTIVE_HEAD")).andExpect(jsonPath("$.missing[1]").doesNotExist());
        BillingTestData.insertHead(jdbc, admin.society().getId(), "Maintenance", 1);
        api().put(admin, URL, body(true, now().toString(), 1, 15, null, null)).andExpect(status().isOk()).andExpect(jsonPath("$.autoBilling").value(true));
    }

    @Test
    void staleVersionIsRefused() throws Exception {
        LoggedIn admin = login.active(Set.of(Role.SOCIETY_ADMIN));
        String m = now().toString();
        api().put(admin, URL, body(false, m, 1, 15, null, null)).andExpect(status().isOk());
        api().put(admin, URL, body(false, m, 2, 15, null, 0L)).andExpect(status().isOk());
        api().put(admin, URL, body(false, m, 3, 15, null, 0L)).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("CONCURRENT_MODIFICATION"));
        api().put(admin, URL, body(false, m, 3, 15, null, null)).andExpect(status().isConflict());
    }

    @Test
    void aCommitteeMemberAndAResidentAreRefused() throws Exception {
        LoggedIn committee = login.active(Set.of(Role.COMMITTEE_MEMBER));
        api().get(committee, URL).andExpect(status().isForbidden());
        api().put(committee, URL, body(false, null, 1, 15, null, null)).andExpect(status().isForbidden());
    }

    // ---- F-005 US-10: late-fee settings ----

    static String withLate(String late, Long version) {
        String b = body(false, now().toString(), 1, 15, null, version);
        return late == null ? b : b.substring(0, b.length() - 1) + ",\"lateFee\":" + late + "}";
    }

    static String late(String method, String rate, String amount, Integer grace) {
        return "{\"method\":\"" + method + "\",\"rate\":" + (rate == null ? "null" : "\"" + rate + "\"") + ",\"amount\":" + (amount == null ? "null" : "\"" + amount + "\"") + ",\"graceDays\":" + grace + "}";
    }

    @Test
    void lateFeeIsOffAtFirstAndAMissingLateFeeLeavesItAsItIs() throws Exception {
        LoggedIn admin = login.active(Set.of(Role.SOCIETY_ADMIN));
        api().get(admin, URL).andExpect(jsonPath("$.lateFee.method").value("OFF")).andExpect(jsonPath("$.lateFee.rate").doesNotExist()).andExpect(jsonPath("$.lateFee.graceDays").doesNotExist());
        api().put(admin, URL, withLate(null, null)).andExpect(status().isOk()).andExpect(jsonPath("$.lateFee.method").value("OFF"));
        api().put(admin, URL, withLate(late("SIMPLE_INTEREST", "12.00", null, 3), 0L)).andExpect(status().isOk()).andExpect(jsonPath("$.lateFee.method").value("SIMPLE_INTEREST"))
                .andExpect(jsonPath("$.lateFee.rate").value("12.00")).andExpect(jsonPath("$.lateFee.graceDays").value(3));
        // a PUT without lateFee (the old form) does not touch it
        api().put(admin, URL, withLate(null, 1L)).andExpect(status().isOk()).andExpect(jsonPath("$.lateFee.method").value("SIMPLE_INTEREST")).andExpect(jsonPath("$.lateFee.rate").value("12.00"));
        api().put(admin, URL, withLate(late("OFF", null, null, null), 1L)).andExpect(status().isOk()).andExpect(jsonPath("$.lateFee.method").value("OFF")).andExpect(jsonPath("$.lateFee.graceDays").doesNotExist());
    }

    @Test
    void interestLimits() throws Exception {
        LoggedIn admin = login.active(Set.of(Role.SOCIETY_ADMIN));
        for (String bad : new String[] {"0.00", "0.001", "21.01", "100", "-1.00"}) {
            api().put(admin, URL, withLate(late("SIMPLE_INTEREST", bad, null, 0), null)).andExpect(status().isBadRequest()).andExpect(jsonPath("$.fieldErrors[0].field").value("lateFee.rate"));
        }
        api().put(admin, URL, withLate(late("SIMPLE_INTEREST", null, null, 0), null)).andExpect(status().isBadRequest()).andExpect(jsonPath("$.fieldErrors[0].field").value("lateFee.rate"));
        api().put(admin, URL, withLate(late("SIMPLE_INTEREST", "12.00", null, 31), null)).andExpect(status().isBadRequest()).andExpect(jsonPath("$.fieldErrors[0].field").value("lateFee.graceDays"));
        api().put(admin, URL, withLate(late("SIMPLE_INTEREST", "12.00", null, -1), null)).andExpect(status().isBadRequest());
        api().put(admin, URL, withLate(late("SIMPLE_INTEREST", "12.00", null, null), null)).andExpect(status().isBadRequest());
        api().put(admin, URL, withLate(late("SIMPLE_INTEREST", "12.00", "100.00", 0), null)).andExpect(status().isBadRequest()).andExpect(jsonPath("$.fieldErrors[0].field").value("lateFee.amount"));
        assertThat(jdbc.queryForObject("select count(*) from billing_settings where society_id = ?", Integer.class, admin.society().getId())).isZero();
        // the edges are accepted
        api().put(admin, URL, withLate(late("SIMPLE_INTEREST", "0.01", null, 0), null)).andExpect(status().isOk());
        api().put(admin, URL, withLate(late("SIMPLE_INTEREST", "21.00", null, 30), 0L)).andExpect(status().isOk()).andExpect(jsonPath("$.lateFee.rate").value("21.00"));
    }

    @Test
    void fixedLimits() throws Exception {
        LoggedIn admin = login.active(Set.of(Role.SOCIETY_ADMIN));
        for (String bad : new String[] {"0.99", "5000.01", "0.001", "-5.00"}) {
            api().put(admin, URL, withLate(late("FIXED_AMOUNT", null, bad, 0), null)).andExpect(status().isBadRequest()).andExpect(jsonPath("$.fieldErrors[0].field").value("lateFee.amount"));
        }
        api().put(admin, URL, withLate(late("FIXED_AMOUNT", null, null, 0), null)).andExpect(status().isBadRequest());
        api().put(admin, URL, withLate(late("FIXED_AMOUNT", "12.00", "100.00", 0), null)).andExpect(status().isBadRequest()).andExpect(jsonPath("$.fieldErrors[0].field").value("lateFee.rate"));
        api().put(admin, URL, withLate(late("FIXED_AMOUNT", null, "100.00", 31), null)).andExpect(status().isBadRequest());
        api().put(admin, URL, withLate(late("OFF", "12.00", null, null), null)).andExpect(status().isBadRequest());
        api().put(admin, URL, withLate(late("FIXED_AMOUNT", null, "1.00", 0), null)).andExpect(status().isOk());
        api().put(admin, URL, withLate(late("FIXED_AMOUNT", null, "5000.00", 30), 0L)).andExpect(status().isOk()).andExpect(jsonPath("$.lateFee.amount").value("5000.00"));
    }

    @Test
    void lateFeeErrorsAuditAndVersion() throws Exception {
        LoggedIn admin = login.active(Set.of(Role.SOCIETY_ADMIN));
        api().put(admin, URL, withLate(late("SIMPLE_INTEREST", "12.00", null, 5), null)).andExpect(status().isOk());
        String detail = jdbc.queryForObject("select detail::text from audit_log where action = 'BILLING_SETTINGS_CHANGED' and society_id = ? order by occurred_at desc limit 1", String.class,
                admin.society().getId());
        assertThat(detail).contains("lateFeeMethod").contains("SIMPLE_INTEREST").contains("lateFeeRate").contains("12.00").contains("lateFeeGraceDays");
        api().put(admin, URL, withLate(late("FIXED_AMOUNT", null, "100.00", 5), 0L)).andExpect(status().isOk());
        detail = jdbc.queryForObject("select detail::text from audit_log where action = 'BILLING_SETTINGS_CHANGED' and society_id = ? order by occurred_at desc limit 1", String.class,
                admin.society().getId());
        assertThat(detail).contains("lateFeeAmount").contains("100.00").doesNotContain("lateFeeGraceDays");
        // a stale version is refused and a field error saves nothing
        api().put(admin, URL, withLate(late("OFF", null, null, null), 0L)).andExpect(status().isConflict());
        api().put(admin, URL, withLate(late("FIXED_AMOUNT", null, "9999.00", 5), 1L)).andExpect(status().isBadRequest());
        api().get(admin, URL).andExpect(jsonPath("$.lateFee.amount").value("100.00"));
        // a person without BILLING_MANAGE cannot change it
        LoggedIn owner = login.active(admin.society(), Set.of(Role.OWNER));
        api().put(owner, URL, withLate(late("OFF", null, null, null), 1L)).andExpect(status().isForbidden());
    }
}
