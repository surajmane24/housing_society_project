package com.hsp.billing;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.common.security.Role;
import com.hsp.common.testsupport.AbstractIntegrationTest;
import com.hsp.common.testsupport.OwnerJdbc;
import com.hsp.common.testsupport.TestLogin;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

/** F-004 US-5 (AC-5.1 to 5.8, 5.10): charge heads. */
class ChargeHeadIT extends AbstractIntegrationTest {

    static final String HEADS = "/api/v1/charge-heads";
    @Autowired MockMvc mvc;
    @Autowired TestLogin login;
    final JdbcTemplate jdbc = OwnerJdbc.template();

    BillingApi api() {
        return new BillingApi(mvc);
    }

    LoggedIn admin() {
        return login.active(Set.of(Role.SOCIETY_ADMIN));
    }

    static YearMonth now() {
        return YearMonth.now(ZoneId.of("Asia/Kolkata"));
    }

    int audit(LoggedIn admin, String action) {
        return jdbc.queryForObject("select count(*) from audit_log where society_id = ? and action = ?", Integer.class, admin.society().getId(), action);
    }

    @Test
    void listInDisplayOrderWithRates() throws Exception {
        LoggedIn admin = admin();
        BillingApi api = api();
        api.head(admin, "Sinking fund", "FIXED_PER_FLAT", "ALL_FLATS", 2, "500.00", null, null);
        String maint = api.head(admin, "Maintenance", "PER_SQFT", "ALL_FLATS", 1, "2.75", "5.00", null);
        long v = api.headVersion(admin, maint);
        api.post(admin, HEADS + "/" + maint + "/rates", "{\"effectiveFrom\":\"" + now().plusMonths(2) + "\",\"residentialRate\":\"3.00\",\"commercialRate\":\"6.00\",\"version\":" + v + "}")
                .andExpect(status().isCreated());
        api.get(admin, HEADS).andExpect(status().isOk()).andExpect(jsonPath("$.items[0].name").value("Maintenance")).andExpect(jsonPath("$.items[1].name").value("Sinking fund"))
                .andExpect(jsonPath("$.items[0].currentRate.residentialRate").value("2.75")).andExpect(jsonPath("$.items[0].nextRate.residentialRate").value("3.00"))
                .andExpect(jsonPath("$.items[0].nextRate.effectiveFrom").value(now().plusMonths(2).toString())).andExpect(jsonPath("$.items[1].nextRate").value((Object) null))
                .andExpect(jsonPath("$.totalItems").value(2));
        api.get(admin, HEADS + "?active=false").andExpect(jsonPath("$.totalItems").value(0));
    }

    @Test
    void createStartsAtFirstOpenMonth() throws Exception {
        LoggedIn admin = admin();
        BillingApi api = api();
        api.createHead(admin, "Water", "FIXED_PER_FLAT", "ALL_FLATS", 3, "100.00", null, null).andExpect(status().isCreated())
                .andExpect(jsonPath("$.rates[0].effectiveFrom").value(now().toString())).andExpect(jsonPath("$.active").value(true)).andExpect(jsonPath("$.onBills").value(false))
                .andExpect(jsonPath("$.firstOpenMonth").value(now().toString())).andExpect(jsonPath("$.activeHeadCount").value(1));
        assertThat(audit(admin, "CHARGE_HEAD_CREATED")).isEqualTo(1);
    }

    @Test
    void duplicateNameIgnoringCaseAlsoInactive() throws Exception {
        LoggedIn admin = admin();
        BillingApi api = api();
        String id = api.head(admin, "Parking", "FIXED_PER_FLAT", "ALL_FLATS", 1, "100.00", null, null);
        api.createHead(admin, "PARKING", "FIXED_PER_FLAT", "ALL_FLATS", 2, "100.00", null, null).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("DUPLICATE_VALUE")).andExpect(jsonPath("$.fieldErrors[0].field").value("name"));
        api.post(admin, HEADS + "/" + id + "/deactivate", "{\"version\":" + api.headVersion(admin, id) + "}").andExpect(status().isOk());
        api.createHead(admin, "parking", "FIXED_PER_FLAT", "ALL_FLATS", 2, "100.00", null, null).andExpect(status().isConflict());
    }

    @Test
    void atLeastOneRate() throws Exception {
        LoggedIn admin = admin();
        BillingApi api = api();
        api.createHead(admin, "Nothing", "FIXED_PER_FLAT", "ALL_FLATS", 1, null, null, null).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors[0].field").value("rate.residentialRate")).andExpect(jsonPath("$.fieldErrors[0].messageKey").value("validation.rateRequired"));
        api.createHead(admin, "Commercial only", "FIXED_PER_FLAT", "ALL_FLATS", 1, null, "250.00", null).andExpect(status().isCreated());
        api.createHead(admin, "Too many decimals", "FIXED_PER_FLAT", "ALL_FLATS", 1, "1.234", null, null).andExpect(status().isBadRequest());
    }

    @Test
    void perUnitNeedsSelectedFlats() throws Exception {
        LoggedIn admin = admin();
        BillingApi api = api();
        api.createHead(admin, "Parking", "PER_UNIT", "ALL_FLATS", 1, null, null, "500.00").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors[?(@.field=='appliesTo')]").exists());
        api.createHead(admin, "Parking", "PER_UNIT", "SELECTED_FLATS", 1, null, null, null).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors[?(@.field=='rate.unitRate')]").exists());
        api.createHead(admin, "Parking", "PER_UNIT", "SELECTED_FLATS", 1, null, null, "500.00").andExpect(status().isCreated());
    }

    @Test
    void deactivateActivate() throws Exception {
        LoggedIn admin = admin();
        BillingApi api = api();
        String id = api.head(admin, "Lift", "FIXED_PER_FLAT", "ALL_FLATS", 1, "50.00", null, null);
        api.post(admin, HEADS + "/" + id + "/deactivate", "{\"version\":" + api.headVersion(admin, id) + "}").andExpect(status().isOk()).andExpect(jsonPath("$.active").value(false));
        api.post(admin, HEADS + "/" + id + "/activate", "{\"version\":" + api.headVersion(admin, id) + "}").andExpect(status().isOk()).andExpect(jsonPath("$.active").value(true));
        assertThat(audit(admin, "CHARGE_HEAD_DEACTIVATED")).isEqualTo(1);
        assertThat(audit(admin, "CHARGE_HEAD_ACTIVATED")).isEqualTo(1);
    }

    @Test
    void deleteUnusedAndRefuseUsed() throws Exception {
        LoggedIn admin = admin();
        BillingApi api = api();
        String unused = api.head(admin, "Unused", "FIXED_PER_FLAT", "ALL_FLATS", 1, "50.00", null, null);
        api.delete(admin, HEADS + "/" + unused + "?version=" + api.headVersion(admin, unused)).andExpect(status().isNoContent());
        api.get(admin, HEADS + "/" + unused).andExpect(status().isNotFound());
        assertThat(audit(admin, "CHARGE_HEAD_DELETED")).isEqualTo(1);
        String used = api.head(admin, "Used", "FIXED_PER_FLAT", "ALL_FLATS", 2, "50.00", null, null);
        BillingTestData.insertBill(jdbc, admin.society().getId(), LocalDate.of(2026, 11, 1), "2026-27", 1, UUID.fromString(used));
        api.delete(admin, HEADS + "/" + used + "?version=" + api.headVersion(admin, used)).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("CHARGE_HEAD_IN_USE"));
    }

    @Test
    void methodLockedNameFree() throws Exception {
        LoggedIn admin = admin();
        BillingApi api = api();
        String id = api.head(admin, "Used", "FIXED_PER_FLAT", "ALL_FLATS", 1, "50.00", null, null);
        BillingTestData.insertBill(jdbc, admin.society().getId(), LocalDate.of(2026, 11, 1), "2026-27", 1, UUID.fromString(id));
        api.put(admin, HEADS + "/" + id, BillingApi.updateBody("Used", "PER_SQFT", "ALL_FLATS", 1, BillingApi.rate("2.00", null, null), api.headVersion(admin, id)))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("CHARGE_METHOD_LOCKED"));
        api.put(admin, HEADS + "/" + id, BillingApi.updateBody("Renamed", "FIXED_PER_FLAT", "ALL_FLATS", 5, null, api.headVersion(admin, id)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.name").value("Renamed")).andExpect(jsonPath("$.displayOrder").value(5));
        assertThat(jdbc.queryForObject("select head_name from bill_line where charge_head_id = ?", String.class, UUID.fromString(id))).isEqualTo("Maintenance");
        assertThat(audit(admin, "CHARGE_HEAD_CHANGED")).isEqualTo(1);
    }

    @Test
    void methodChangeOfAnUnusedHeadReplacesTheRate() throws Exception {
        LoggedIn admin = admin();
        BillingApi api = api();
        String id = api.head(admin, "Water", "FIXED_PER_FLAT", "ALL_FLATS", 1, "50.00", null, null);
        api.put(admin, HEADS + "/" + id, BillingApi.updateBody("Water", "PER_SQFT", "ALL_FLATS", 1, null, api.headVersion(admin, id))).andExpect(status().isBadRequest());
        api.put(admin, HEADS + "/" + id, BillingApi.updateBody("Water", "PER_SQFT", "ALL_FLATS", 1, BillingApi.rate("1.50", null, null), api.headVersion(admin, id)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.method").value("PER_SQFT")).andExpect(jsonPath("$.rates.length()").value(1))
                .andExpect(jsonPath("$.rates[0].residentialRate").value("1.50"));
    }

    @Test
    void thirtyActiveHeadsAtMost() throws Exception {
        LoggedIn admin = admin();
        BillingApi api = api();
        for (int i = 1; i <= 30; i++) {
            api.head(admin, "Head " + i, "FIXED_PER_FLAT", "ALL_FLATS", 1, "10.00", null, null);
        }
        api.createHead(admin, "Head 31", "FIXED_PER_FLAT", "ALL_FLATS", 1, "10.00", null, null).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("ACTIVE_HEAD_LIMIT")).andExpect(jsonPath("$.limit").value(30));
        String first = FlatApiIds.firstHead(api, admin);
        api.post(admin, HEADS + "/" + first + "/deactivate", "{\"version\":" + api.headVersion(admin, first) + "}").andExpect(status().isOk());
        String extra = api.head(admin, "Head 31", "FIXED_PER_FLAT", "ALL_FLATS", 1, "10.00", null, null);
        api.post(admin, HEADS + "/" + first + "/activate", "{\"version\":" + api.headVersion(admin, first) + "}").andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("ACTIVE_HEAD_LIMIT"));
        assertThat(extra).isNotBlank();
    }

    @Test
    void aStaleVersionAndAnotherSocietysHeadAreRefused() throws Exception {
        LoggedIn admin = admin();
        LoggedIn other = admin();
        BillingApi api = api();
        String id = api.head(admin, "Mine", "FIXED_PER_FLAT", "ALL_FLATS", 1, "10.00", null, null);
        api.post(admin, HEADS + "/" + id + "/deactivate", "{\"version\":99}").andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("CONCURRENT_MODIFICATION"));
        api.get(other, HEADS + "/" + id).andExpect(status().isNotFound());
        api.put(other, HEADS + "/" + id, BillingApi.updateBody("X1", "FIXED_PER_FLAT", "ALL_FLATS", 1, null, 0)).andExpect(status().isNotFound());
    }

    /** Small helper: the id of the head with the lowest display order and name "Head 1". */
    static final class FlatApiIds {
        static String firstHead(BillingApi api, LoggedIn admin) throws Exception {
            java.util.List<String> ids = BillingApi.readAny(api.get(admin, HEADS + "?size=100"), "$.items[?(@.name=='Head 1')].id");
            return ids.get(0);
        }
    }
}
