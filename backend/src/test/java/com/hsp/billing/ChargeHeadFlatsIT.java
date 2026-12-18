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
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

/** F-004 US-7 (AC-7.1, 7.2, 7.4): selected flats with units. */
class ChargeHeadFlatsIT extends AbstractIntegrationTest {

    static final String HEADS = "/api/v1/charge-heads";
    @Autowired MockMvc mvc;
    @Autowired TestLogin login;
    final JdbcTemplate jdbc = OwnerJdbc.template();

    static String flats(String... pairs) {
        StringBuilder sb = new StringBuilder("[");
        for (int i = 0; i < pairs.length; i += 2) {
            sb.append(i == 0 ? "" : ",").append("{\"flatId\":\"").append(pairs[i]).append("\",\"units\":").append(pairs[i + 1] == null ? "null" : pairs[i + 1]).append("}");
        }
        return sb.append("]").toString();
    }

    String put(BillingApi api, LoggedIn admin, String head, String flatsJson) throws Exception {
        return "{\"version\":" + api.headVersion(admin, head) + ",\"flats\":" + flatsJson + "}";
    }

    int audit(LoggedIn admin, String action) {
        return jdbc.queryForObject("select count(*) from audit_log where society_id = ? and action = ?", Integer.class, admin.society().getId(), action);
    }

    @Test
    void addWithUnitsRemoveAndChangeAreAudited() throws Exception {
        LoggedIn admin = login.active(Set.of(Role.SOCIETY_ADMIN));
        BillingApi api = new BillingApi(mvc);
        String wing = api.wing(admin, "HF");
        String f1 = api.flat(admin, wing, "1");
        String f2 = api.flat(admin, wing, "2");
        String head = api.head(admin, "Parking", "PER_UNIT", "SELECTED_FLATS", 1, null, null, "500.00");
        api.put(admin, HEADS + "/" + head + "/flats", put(api, admin, head, flats(f1, "2", f2, "1"))).andExpect(status().isOk())
                .andExpect(jsonPath("$.flats.length()").value(2)).andExpect(jsonPath("$.flats[0].label").value("HF-1")).andExpect(jsonPath("$.flats[0].units").value(2));
        api.get(admin, HEADS).andExpect(jsonPath("$.items[0].selectedFlatCount").value(2));
        assertThat(audit(admin, "CHARGE_HEAD_FLAT_ADDED")).isEqualTo(2);
        api.put(admin, HEADS + "/" + head + "/flats", put(api, admin, head, flats(f1, "3"))).andExpect(status().isOk()).andExpect(jsonPath("$.flats.length()").value(1));
        assertThat(audit(admin, "CHARGE_HEAD_FLAT_UNITS_CHANGED")).isEqualTo(1);
        assertThat(audit(admin, "CHARGE_HEAD_FLAT_REMOVED")).isEqualTo(1);
        String detail = jdbc.queryForObject("select detail::text from audit_log where society_id = ? and action = 'CHARGE_HEAD_FLAT_UNITS_CHANGED'", String.class, admin.society().getId());
        assertThat(detail).contains("HF-1").contains("2").contains("3");
    }

    @Test
    void ruleViolationsAndAHeadThatIsNotSelectedFlats() throws Exception {
        LoggedIn admin = login.active(Set.of(Role.SOCIETY_ADMIN));
        BillingApi api = new BillingApi(mvc);
        String wing = api.wing(admin, "HG");
        String f1 = api.flat(admin, wing, "1");
        String perUnit = api.head(admin, "Parking", "PER_UNIT", "SELECTED_FLATS", 1, null, null, "500.00");
        api.put(admin, HEADS + "/" + perUnit + "/flats", put(api, admin, perUnit, flats(f1, "1", f1, "1"))).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors[0].field").value("flats[1].flatId")).andExpect(jsonPath("$.fieldErrors[0].messageKey").value("validation.duplicate"));
        api.put(admin, HEADS + "/" + perUnit + "/flats", put(api, admin, perUnit, flats(f1, null))).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors[0].messageKey").value("validation.unitsRequired"));
        api.put(admin, HEADS + "/" + perUnit + "/flats", put(api, admin, perUnit, flats("00000000-0000-4000-8000-000000000001", "1"))).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors[0].messageKey").value("validation.flatNotFound"));
        String fixed = api.head(admin, "Fixed", "FIXED_PER_FLAT", "SELECTED_FLATS", 2, "10.00", null, null);
        api.put(admin, HEADS + "/" + fixed + "/flats", put(api, admin, fixed, flats(f1, "2"))).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors[0].messageKey").value("validation.unitsNotAllowed"));
        api.put(admin, HEADS + "/" + fixed + "/flats", put(api, admin, fixed, flats(f1, null))).andExpect(status().isOk());
        String all = api.head(admin, "All", "FIXED_PER_FLAT", "ALL_FLATS", 3, "10.00", null, null);
        api.put(admin, HEADS + "/" + all + "/flats", put(api, admin, all, flats(f1, null))).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("INVALID_STATE")).andExpect(jsonPath("$.reason").value("NOT_SELECTED_FLATS"));
    }

    @Test
    void deletedFlatDisappearsAndStaysUntouchedOnSave() throws Exception {
        LoggedIn admin = login.active(Set.of(Role.SOCIETY_ADMIN));
        BillingApi api = new BillingApi(mvc);
        String wing = api.wing(admin, "HH");
        String f1 = api.flat(admin, wing, "1");
        String f2 = api.flat(admin, wing, "2");
        String head = api.head(admin, "Fixed", "FIXED_PER_FLAT", "SELECTED_FLATS", 1, "10.00", null, null);
        api.put(admin, HEADS + "/" + head + "/flats", put(api, admin, head, flats(f1, null, f2, null))).andExpect(status().isOk());
        api.delete(admin, "/api/v1/flats/" + f2 + "?version=" + api.flatVersion(admin, f2)).andExpect(status().isNoContent());
        api.get(admin, HEADS + "/" + head + "/flats").andExpect(jsonPath("$.flats.length()").value(1));
        api.get(admin, HEADS + "/" + head).andExpect(jsonPath("$.selectedFlatCount").value(1));
        api.put(admin, HEADS + "/" + head + "/flats", put(api, admin, head, flats(f1, null))).andExpect(status().isOk());
        assertThat(audit(admin, "CHARGE_HEAD_FLAT_REMOVED")).isZero();
        assertThat(jdbc.queryForObject("select count(*) from charge_head_flat where flat_id = ?::uuid and deleted_at is null", Integer.class, f2)).isEqualTo(1);
    }

    @Test
    void changingAppliesToRemovesTheSelectedFlats() throws Exception {
        LoggedIn admin = login.active(Set.of(Role.SOCIETY_ADMIN));
        BillingApi api = new BillingApi(mvc);
        String wing = api.wing(admin, "HI");
        String f1 = api.flat(admin, wing, "1");
        String head = api.head(admin, "Fixed", "FIXED_PER_FLAT", "SELECTED_FLATS", 1, "10.00", null, null);
        api.put(admin, HEADS + "/" + head + "/flats", put(api, admin, head, flats(f1, null))).andExpect(status().isOk());
        api.put(admin, HEADS + "/" + head, BillingApi.updateBody("Fixed", "FIXED_PER_FLAT", "ALL_FLATS", 1, null, api.headVersion(admin, head))).andExpect(status().isOk());
        assertThat(audit(admin, "CHARGE_HEAD_FLAT_REMOVED")).isEqualTo(1);
        assertThat(FlatApi.<Integer>readAny(api.get(admin, HEADS + "/" + head), "$.selectedFlatCount")).isZero();
    }
}
