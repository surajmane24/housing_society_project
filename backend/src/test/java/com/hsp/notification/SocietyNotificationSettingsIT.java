package com.hsp.notification;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.common.security.Role;
import com.hsp.common.testsupport.AbstractIntegrationTest;
import com.hsp.common.testsupport.OwnerJdbc;
import com.hsp.common.testsupport.TestLogin;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import com.hsp.people.entity.Member;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

/** US-11 (AC-11.1 to AC-11.4), N13, N14: the notification settings of the society. */
class SocietyNotificationSettingsIT extends AbstractIntegrationTest {

    @Autowired TestLogin login;
    @Autowired MockMvc mvc;
    @Autowired @Qualifier("recordingPushSender") RecordingSender push;
    @Autowired @Qualifier("recordingEmailSender") RecordingSender email;
    final JdbcTemplate owner = OwnerJdbc.template();

    @AfterEach
    void resetSenders() {
        push.setUp(true);
        email.setUp(true);
    }

    private static String body(boolean auto, Object dueSoon, Object repeat, boolean tenants, boolean residents, Long version) {
        return "{\"autoDuesReminders\":" + auto + ",\"dueSoonDays\":" + dueSoon + ",\"overdueRepeatDays\":" + repeat + ",\"tenantsIncluded\":"
                + tenants + ",\"residentBillPayment\":" + residents + (version == null ? "" : ",\"version\":" + version) + "}";
    }

    /** AC-11.1: no row = the defaults (automatic Off, 3, 7, tenants On, residents On); the ranges 1..15 and 3..30. */
    @Test
    void defaultsAndRanges() throws Exception {
        NotificationWorld w = new NotificationWorld(login, mvc);
        w.api.get(w.admin, "/api/v1/notification-settings").andExpect(status().isOk()).andExpect(jsonPath("$.autoDuesReminders").value(false))
                .andExpect(jsonPath("$.dueSoonDays").value(3)).andExpect(jsonPath("$.overdueRepeatDays").value(7))
                .andExpect(jsonPath("$.tenantsIncluded").value(true)).andExpect(jsonPath("$.residentBillPayment").value(true))
                .andExpect(jsonPath("$.version").doesNotExist());
        // first save, the ranges at their edges
        w.api.put(w.admin, "/api/v1/notification-settings", body(true, 1, 3, false, false, null)).andExpect(status().isOk())
                .andExpect(jsonPath("$.autoDuesReminders").value(true)).andExpect(jsonPath("$.dueSoonDays").value(1))
                .andExpect(jsonPath("$.tenantsIncluded").value(false)).andExpect(jsonPath("$.version").value(0));
        w.api.put(w.admin, "/api/v1/notification-settings", body(true, 15, 30, true, true, 1L)).andExpect(status().isConflict());
        for (String bad : List.of(body(true, 0, 7, true, true, 0L), body(true, 16, 7, true, true, 0L), body(true, 3, 2, true, true, 0L),
                body(true, 3, 31, true, true, 0L),
                body(true, -1, 7, true, true, 0L), body(true, "null", 7, true, true, 0L),
                "{\"autoDuesReminders\":true}")) {
            assertThat(w.api.put(w.admin, "/api/v1/notification-settings", bad).andReturn().getResponse().getStatus()).as(bad).isEqualTo(400);
        }
        w.api.get(w.admin, "/api/v1/notification-settings").andExpect(jsonPath("$.dueSoonDays").value(1))
                .andExpect(jsonPath("$.overdueRepeatDays").value(3));
        // the Treasurer may do the same
        LoggedIn treasurer = w.as(w.person("Tara Treasurer", Role.TREASURER));
        w.api.put(treasurer, "/api/v1/notification-settings", body(false, 15, 30, true, true, 0L)).andExpect(status().isOk())
                .andExpect(jsonPath("$.overdueRepeatDays").value(30)).andExpect(jsonPath("$.version").value(1));
    }

    /** AC-11.2: a change by somebody else in between is refused; one audit row per changed field with from and to; nothing for no change. */
    @Test
    void concurrentChangeAndAudit() throws Exception {
        NotificationWorld w = new NotificationWorld(login, mvc);
        LoggedIn other = w.as(w.person("Omar Other", Role.TREASURER));
        w.api.put(w.admin, "/api/v1/notification-settings", body(false, 3, 7, true, true, null)).andExpect(status().isOk());
        // first save of the defaults changes nothing: no audit row
        assertThat(audit(w)).isEmpty();
        long v0 = ((Number) com.hsp.flat.FlatApi.<Object>readAny(w.api.get(w.admin, "/api/v1/notification-settings"), "$.version")).longValue();
        w.api.put(w.admin, "/api/v1/notification-settings", body(true, 5, 7, true, true, v0)).andExpect(status().isOk());
        // the other person still has the old version
        w.api.put(other, "/api/v1/notification-settings", body(false, 3, 7, true, true, v0)).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("CONCURRENT_MODIFICATION"));
        List<Map<String, Object>> rows = audit(w);
        assertThat(rows).hasSize(2);
        assertThat(rows).extracting(r -> r.get("detail").toString()).anySatisfy(d -> assertThat(d).contains("\"field\": \"autoDuesReminders\"")
                .contains("\"from\": false").contains("\"to\": true"))
                .anySatisfy(d -> assertThat(d).contains("\"field\": \"dueSoonDays\"").contains("\"from\": 3").contains("\"to\": 5"));
        assertThat(rows).allSatisfy(r -> assertThat(r.get("actor")).isEqualTo(w.admin.person().getId().toString()));
        // saving the same values again: still no new audit rows
        long v1 = ((Number) com.hsp.flat.FlatApi.<Object>readAny(w.api.get(w.admin, "/api/v1/notification-settings"), "$.version")).longValue();
        w.api.put(w.admin, "/api/v1/notification-settings", body(true, 5, 7, true, true, v1)).andExpect(status().isOk());
        assertThat(audit(w)).hasSize(2);
        // a version without a row (and a first save with a row) are both conflicts
        NotificationWorld w2 = new NotificationWorld(login, mvc);
        w2.api.put(w2.admin, "/api/v1/notification-settings", body(false, 3, 7, true, true, 0L)).andExpect(status().isConflict());
    }

    private List<Map<String, Object>> audit(NotificationWorld w) {
        return owner.queryForList("select actor, detail::text as detail from audit_log where action = 'NOTIFICATION_SETTINGS_CHANGED' and society_id = ? "
                + "order by occurred_at", w.society);
    }

    /** AC-11.4: which Channels this server has set up. */
    @Test
    void channelsSetUpOrNot() throws Exception {
        NotificationWorld w = new NotificationWorld(login, mvc);
        w.api.get(w.admin, "/api/v1/notification-settings").andExpect(jsonPath("$.channels.email").value("SET_UP"))
                .andExpect(jsonPath("$.channels.push").value("SET_UP"));
        email.setUp(false);
        w.api.get(w.admin, "/api/v1/notification-settings").andExpect(jsonPath("$.channels.email").value("NOT_SET_UP"))
                .andExpect(jsonPath("$.channels.push").value("SET_UP"));
        push.setUp(false);
        w.api.put(w.admin, "/api/v1/notification-settings", body(false, 3, 7, true, true, null)).andExpect(jsonPath("$.channels.push").value("NOT_SET_UP"));
    }

    /** AC-11.3: Committee member and residents get 403; another society never sees this one's settings. */
    @Test
    void onlyAdminAndTreasurerAndOnlyOwnSociety() throws Exception {
        NotificationWorld w = new NotificationWorld(login, mvc);
        w.api.put(w.admin, "/api/v1/notification-settings", body(true, 4, 9, false, true, null)).andExpect(status().isOk());
        for (Role role : List.of(Role.COMMITTEE_MEMBER, Role.OWNER, Role.TENANT, Role.FAMILY_MEMBER)) {
            Member m = w.person("Nobody " + role, role);
            w.api.get(w.as(m), "/api/v1/notification-settings").andExpect(status().isForbidden());
            w.api.put(w.as(m), "/api/v1/notification-settings", body(false, 3, 7, true, true, 0L)).andExpect(status().isForbidden());
        }
        NotificationWorld other = new NotificationWorld(login, mvc);
        other.api.get(other.admin, "/api/v1/notification-settings").andExpect(jsonPath("$.autoDuesReminders").value(false))
                .andExpect(jsonPath("$.dueSoonDays").value(3));
        w.api.get(w.admin, "/api/v1/notification-settings").andExpect(jsonPath("$.dueSoonDays").value(4));
    }
}
