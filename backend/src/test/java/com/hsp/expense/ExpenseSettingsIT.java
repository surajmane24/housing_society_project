package com.hsp.expense;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.common.security.Role;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import com.jayway.jsonpath.JsonPath;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.Callable;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;

/** F-007 US-5: "Expenses need approval by a second person", E9 and E10. */
class ExpenseSettingsIT extends ExpenseApiSupport {

    private LoggedIn admin() {
        return login.active(Set.of(Role.SOCIETY_ADMIN));
    }

    /** AC-5.1. */
    @Test
    void offByDefault() throws Exception {
        LoggedIn admin = admin();
        fetch(admin, SETTINGS).andExpect(status().isOk()).andExpect(jsonPath("$.approvalRequired").value(false)).andExpect(jsonPath("$.version").doesNotExist())
                .andExpect(jsonPath("$.approvers").value(1));
        assertThat(count("expense_settings", admin)).as("reading makes no row").isZero();
        create(admin, form()).andExpect(status().isCreated()).andExpect(jsonPath("$.status").value("RECORDED"));
    }

    /** AC-5.2: saved, with an audit row of the old and the new value; saving the same value again changes nothing. */
    @Test
    void aSocietyAdminSwitchesIt() throws Exception {
        LoggedIn admin = admin();
        LoggedIn treasurer = colleague(admin, "Ravi Kale", Role.TREASURER);
        saveSetting(admin, true, null).andExpect(status().isOk()).andExpect(jsonPath("$.approvalRequired").value(true)).andExpect(jsonPath("$.version").value(0))
                .andExpect(jsonPath("$.approvers").value(2));
        fetch(treasurer, SETTINGS).andExpect(status().isOk()).andExpect(jsonPath("$.approvalRequired").value(true));
        saveSetting(admin, true, 0L).andExpect(status().isOk()).andExpect(jsonPath("$.version").value(0));
        saveSetting(admin, false, 0L).andExpect(status().isOk()).andExpect(jsonPath("$.approvalRequired").value(false)).andExpect(jsonPath("$.version").value(1));
        List<Map<String, Object>> rows = audit(admin);
        assertThat(rows).extracting(r -> r.get("action")).containsExactly("EXPENSE_SETTINGS_CHANGED", "EXPENSE_SETTINGS_CHANGED");
        assertThat(rows).extracting(r -> r.get("target_type")).containsOnly("EXPENSE_SETTINGS");
        assertThat(rows).extracting(r -> r.get("actor")).doesNotContainNull();
        assertThat(JsonPath.<Map<String, Object>>read((String) rows.get(0).get("detail"), "$")).isEqualTo(Map.of("from", Map.of("approvalRequired", false), "to", Map.of("approvalRequired", true)));
        assertThat(JsonPath.<Map<String, Object>>read((String) rows.get(1).get("detail"), "$")).isEqualTo(Map.of("from", Map.of("approvalRequired", true), "to", Map.of("approvalRequired", false)));
    }

    /** AC-5.2: the Treasurer sees it and cannot change it, whatever he sends. */
    @Test
    void aTreasurerOnlySeesIt() throws Exception {
        LoggedIn admin = admin();
        LoggedIn treasurer = colleague(admin, "Ravi Kale", Role.TREASURER);
        saveSetting(admin, true, null).andExpect(status().isOk());
        refused(saveSetting(treasurer, false, 0L), 403, "FORBIDDEN");
        refused(saveSetting(treasurer, true, null), 403, "FORBIDDEN");
        fetch(admin, SETTINGS).andExpect(jsonPath("$.approvalRequired").value(true)).andExpect(jsonPath("$.version").value(0));
        assertThat(audit(admin)).hasSize(1);
    }

    /** AC-5.3, E-1: two different Active people; one person with both roles, a Committee member or a deactivated one do not make two. */
    @Test
    void needsTwo() throws Exception {
        LoggedIn admin = login.active(Set.of(Role.SOCIETY_ADMIN, Role.TREASURER));
        colleague(admin, "Mina Member", Role.COMMITTEE_MEMBER, Role.OWNER);
        LoggedIn gone = colleague(admin, "Gone Person", Role.TREASURER);
        db.update("update society_member set status = 'DEACTIVATED' where id = ?", gone.member().getId());
        colleague(admin(), "Other Society", Role.TREASURER);
        fetch(admin, SETTINGS).andExpect(jsonPath("$.approvers").value(1));
        refused(saveSetting(admin, true, null), 409, "APPROVAL_NEEDS_TWO").andExpect(jsonPath("$.detail").value("Approval needs at least two Admins or Treasurers."));
        assertThat(count("expense_settings", admin)).isZero();
        assertThat(audit(admin)).isEmpty();
        saveSetting(admin, false, null).andExpect(status().isOk());
        colleague(admin, "Ravi Kale", Role.TREASURER);
        saveSetting(admin, true, null).andExpect(status().isOk());
    }

    /** E-2: with one person left it can still be switched Off, and a save of the same value is no error. */
    @Test
    void offNeedsNobodyElse() throws Exception {
        LoggedIn admin = admin();
        LoggedIn second = colleague(admin, "Ravi Kale", Role.TREASURER);
        saveSetting(admin, true, null).andExpect(status().isOk());
        db.update("update society_member set roles = '{OWNER}' where id = ?", second.member().getId());
        saveSetting(admin, true, 0L).andExpect(status().isOk()).andExpect(jsonPath("$.approvers").value(1));
        saveSetting(admin, false, 0L).andExpect(status().isOk());
        refused(saveSetting(admin, true, 1L), 409, "APPROVAL_NEEDS_TWO");
    }

    /** AC-5.4: what is Recorded stays Recorded and counted; what is entered or changed from now on waits. */
    @Test
    void onKeepsRecorded() throws Exception {
        LoggedIn admin = admin();
        LoggedIn treasurer = colleague(admin, "Ravi Kale", Role.TREASURER);
        String old = expense(treasurer, "amount", "100.10");
        saveSetting(admin, true, null).andExpect(status().isOk());
        fetch(admin, API + "/" + old).andExpect(jsonPath("$.status").value("RECORDED")).andExpect(jsonPath("$.version").value(0));
        fetch(admin, API).andExpect(jsonPath("$.countedTotal").value("100.10"));
        create(treasurer, form("amount", "5.00")).andExpect(status().isCreated()).andExpect(jsonPath("$.status").value("WAITING_APPROVAL"));
        fetch(admin, API).andExpect(jsonPath("$.countedTotal").value("100.10"));
        change(treasurer, old, 0, "amount", "100.10").andExpect(status().isOk()).andExpect(jsonPath("$.status").value("WAITING_APPROVAL")).andExpect(jsonPath("$.sentBy").value("Ravi Kale"));
        fetch(admin, API).andExpect(jsonPath("$.countedTotal").value("0.00"));
    }

    @Test
    void refusedInputs() throws Exception {
        LoggedIn admin = admin();
        colleague(admin, "Ravi Kale", Role.TREASURER);
        invalid(saveSetting(admin, null, null), "approvalRequired");
        saveSetting(admin, "maybe", null).andExpect(status().isBadRequest());
        send(admin, put(SETTINGS).contentType(MediaType.APPLICATION_JSON).content("{\"approvalRequired\":true,\"x\":\"" + "a".repeat(17 * 1024) + "\"}")).andExpect(status().is(413));
        refused(saveSetting(admin, true, 0L), 409, "CONCURRENT_MODIFICATION");
        saveSetting(admin, true, null).andExpect(status().isOk());
        refused(saveSetting(admin, false, null), 409, "CONCURRENT_MODIFICATION");
        refused(saveSetting(admin, false, 7L), 409, "CONCURRENT_MODIFICATION");
        send(null, put(SETTINGS).contentType(MediaType.APPLICATION_JSON).content("{\"approvalRequired\":false}")).andExpect(status().isUnauthorized());
        fetch(admin, SETTINGS).andExpect(jsonPath("$.approvalRequired").value(true));
    }

    /** AC-9.2: each society has its own. */
    @Test
    void anotherSocietyIsUntouched() throws Exception {
        LoggedIn a = admin();
        colleague(a, "Ravi Kale", Role.TREASURER);
        LoggedIn b = admin();
        colleague(b, "Uma Rao", Role.TREASURER);
        saveSetting(a, true, null).andExpect(status().isOk());
        fetch(b, SETTINGS).andExpect(jsonPath("$.approvalRequired").value(false)).andExpect(jsonPath("$.version").doesNotExist());
        saveSetting(b, true, null).andExpect(status().isOk());
        saveSetting(b, false, 0L).andExpect(status().isOk());
        fetch(a, SETTINGS).andExpect(jsonPath("$.approvalRequired").value(true));
    }

    /** Two Admins at the same moment, also for the very first row; and an expense entered while the setting is switched follows one of the two. */
    @Test
    void twoAdminsAtOnce() throws Exception {
        for (int round = 1; round <= 10; round++) {
            LoggedIn a = admin();
            LoggedIn b = colleague(a, "Uma Rao", Role.SOCIETY_ADMIN);
            Callable<Integer> one = () -> saveSetting(a, true, null).andReturn().getResponse().getStatus();
            Callable<Integer> two = () -> saveSetting(b, true, null).andReturn().getResponse().getStatus();
            assertThat(both(one, two)).as("round %d", round).containsExactlyInAnyOrder(200, 409);
            assertThat(count("expense_settings", a)).isEqualTo(1);
            assertThat(audit(a)).hasSize(1);
            String key = UUID.randomUUID().toString();
            both(() -> saveSetting(a, false, 0L).andReturn().getResponse().getStatus(), () -> create(b, key, form()).andReturn().getResponse().getStatus());
            Map<String, Object> e = db.queryForMap("select status, submission_no from expense where society_id = ?", a.society().getId());
            assertThat(e.get("submission_no")).as("round %d", round).isEqualTo("WAITING_APPROVAL".equals(e.get("status")) ? 1 : 0);
        }
    }
}
