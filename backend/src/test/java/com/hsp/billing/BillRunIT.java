package com.hsp.billing;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.common.security.Role;
import com.hsp.common.testsupport.AbstractIntegrationTest;
import com.hsp.common.testsupport.OwnerJdbc;
import com.hsp.common.testsupport.TestLogin;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

/** F-004 US-8, US-9, US-12: preview, generate, numbering, runs list. */
class BillRunIT extends AbstractIntegrationTest {

    static final String RUNS = "/api/v1/bill-runs";
    @Autowired MockMvc mvc;
    @Autowired TestLogin login;
    final JdbcTemplate jdbc = OwnerJdbc.template();

    static YearMonth now() {
        return YearMonth.now(ZoneId.of("Asia/Kolkata"));
    }

    BillingApi api() {
        return new BillingApi(mvc);
    }

    /** A society with two flats of 850 sq.ft. residential, a maintenance head at 2.75 and a fixed head at 100, first month = now. */
    record Setup(LoggedIn admin, String f1, String f2) {}

    Setup setup() throws Exception {
        LoggedIn admin = login.active(Set.of(Role.SOCIETY_ADMIN));
        BillingApi api = api();
        String wing = api.wing(admin, "BR");
        String f1 = api.flat(admin, wing, "1");
        String f2 = api.flat(admin, wing, "2");
        api.head(admin, "Maintenance", "PER_SQFT", "ALL_FLATS", 1, "2.75", null, null);
        api.head(admin, "Sinking fund", "FIXED_PER_FLAT", "ALL_FLATS", 2, "100.00", null, null);
        api.put(admin, "/api/v1/billing-settings", "{\"autoBilling\":false,\"firstBillingMonth\":\"" + now() + "\",\"billDay\":1,\"dueDays\":15,\"billNote\":null,\"version\":null}")
                .andExpect(status().isOk());
        return new Setup(admin, f1, f2);
    }

    @Test
    void previewSavesNothing() throws Exception {
        Setup s = setup();
        api().get(s.admin(), RUNS + "/preview?month=" + now()).andExpect(status().isOk()).andExpect(jsonPath("$.flatsToBill").value(2))
                .andExpect(jsonPath("$.grandTotal").value("4875.00")).andExpect(jsonPath("$.heads.length()").value(2)).andExpect(jsonPath("$.flats[0].total").value("2437.50"))
                .andExpect(jsonPath("$.flats[0].lines[0].amount").value("2337.50")).andExpect(jsonPath("$.flats[0].lines[0].quantity").value("850.00"));
        assertThat(jdbc.queryForObject("select count(*) from bill where society_id = ?", Integer.class, s.admin().society().getId())).isZero();
        assertThat(jdbc.queryForObject("select count(*) from bill_run where society_id = ?", Integer.class, s.admin().society().getId())).isZero();
        api().get(s.admin(), RUNS + "/preview?month=" + now().plusMonths(3)).andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("BILL_MONTH_NOT_ALLOWED"));
    }

    @Test
    void generateNumbersGaplessAndSecondRunMakesNothingNew() throws Exception {
        Setup s = setup();
        api().post(s.admin(), RUNS, "{\"month\":\"" + now() + "\"}").andExpect(status().isCreated()).andExpect(jsonPath("$.billsMade").value(2)).andExpect(jsonPath("$.status").value("DONE"))
                .andExpect(jsonPath("$.total").value("4875.00")).andExpect(jsonPath("$.trigger").value("MANUAL"));
        List<Integer> numbers = jdbc.queryForList("select number_in_year from bill where society_id = ? order by number_in_year", Integer.class, s.admin().society().getId());
        assertThat(numbers).containsExactly(1, 2);
        String number = jdbc.queryForObject("select bill_number from bill where society_id = ? and number_in_year = 1", String.class, s.admin().society().getId());
        assertThat(number).matches("\\d{4}-\\d{2}/000001");
        api().post(s.admin(), RUNS, "{\"month\":\"" + now() + "\"}").andExpect(status().isCreated()).andExpect(jsonPath("$.billsMade").value(0))
                .andExpect(jsonPath("$.flatsAlreadyBilled").value(2));
        assertThat(jdbc.queryForObject("select count(*) from bill where society_id = ?", Integer.class, s.admin().society().getId())).isEqualTo(2);
        api().get(s.admin(), RUNS + "?size=10").andExpect(jsonPath("$.totalItems").value(2)).andExpect(jsonPath("$.items[0].billsMade").value(0));
        api().get(s.admin(), RUNS + "?status=FAILED").andExpect(jsonPath("$.totalItems").value(0));
    }

    @Test
    void notReadyAndWrongMonth() throws Exception {
        LoggedIn admin = login.active(Set.of(Role.SOCIETY_ADMIN));
        api().post(admin, RUNS, "{\"month\":\"" + now() + "\"}").andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("BILLING_NOT_READY"));
        Setup s = setup();
        api().post(s.admin(), RUNS, "{\"month\":\"" + now().plusMonths(1) + "\"}").andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("BILL_MONTH_NOT_ALLOWED"));
        api().post(s.admin(), RUNS, "{\"month\":\"" + now().minusMonths(1) + "\"}").andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("BILL_MONTH_NOT_ALLOWED"));
        assertThat(jdbc.queryForObject("select count(*) from bill_run where society_id = ?", Integer.class, s.admin().society().getId())).isZero();
    }

    @Test
    void aFlatWithNothingToChargeIsSkippedAndListed() throws Exception {
        LoggedIn admin = login.active(Set.of(Role.SOCIETY_ADMIN));
        BillingApi api = api();
        String wing = api.wing(admin, "BS");
        String f1 = api.flat(admin, wing, "1");
        api.flat(admin, wing, "2");
        String head = api.head(admin, "Parking", "PER_UNIT", "SELECTED_FLATS", 1, null, null, "500.00");
        api.put(admin, "/api/v1/charge-heads/" + head + "/flats", "{\"version\":" + api.headVersion(admin, head) + ",\"flats\":[{\"flatId\":\"" + f1 + "\",\"units\":2}]}").andExpect(status().isOk());
        api.put(admin, "/api/v1/billing-settings", "{\"autoBilling\":false,\"firstBillingMonth\":\"" + now() + "\",\"billDay\":1,\"dueDays\":15,\"billNote\":null,\"version\":null}")
                .andExpect(status().isOk());
        String run = BillingApi.read(api.post(admin, RUNS, "{\"month\":\"" + now() + "\"}").andExpect(status().isCreated()).andExpect(jsonPath("$.billsMade").value(1))
                .andExpect(jsonPath("$.flatsSkipped").value(1)), "$.id");
        api.get(admin, RUNS + "/" + run).andExpect(jsonPath("$.skipped[0].label").value("BS-2")).andExpect(jsonPath("$.skipped[0].reason").value("NOTHING_TO_CHARGE"));
        api.get(admin, RUNS + "/" + UUID.randomUUID()).andExpect(status().isNotFound());
    }

    @Test
    void aLaterChangeOfAreaHeadNameOrRateLeavesTheBillAsItWas() throws Exception {
        Setup s = setup();
        api().post(s.admin(), RUNS, "{\"month\":\"" + now() + "\"}").andExpect(status().isCreated());
        String bill = jdbc.queryForObject("select id::text from bill where society_id = ? and flat_label like '%-1'", String.class, s.admin().society().getId());
        String before = api().get(s.admin(), "/api/v1/bills/" + bill).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        // the flat grows, the head is renamed and gets a new rate: the bill of the month stays as issued (AC-9.2)
        String flatBody = "{\"wingId\":\"" + BillingApi.read(api().get(s.admin(), "/api/v1/flats/" + s.f1()), "$.wing.id") + "\",\"number\":\"1\",\"floor\":2,\"type\":\"TWO_BHK\",\"use\":\"RESIDENTIAL\","
                + "\"area\":\"999.00\",\"ownerLivesHere\":true,\"version\":" + api().flatVersion(s.admin(), s.f1()) + "}";
        api().put(s.admin(), "/api/v1/flats/" + s.f1(), flatBody).andExpect(status().isOk());
        String head = jdbc.queryForObject("select id::text from charge_head where society_id = ? and name = 'Maintenance'", String.class, s.admin().society().getId());
        api().put(s.admin(), "/api/v1/charge-heads/" + head, BillingApi.updateBody("Maintenance renamed", "PER_SQFT", "ALL_FLATS", 1, null, api().headVersion(s.admin(), head))).andExpect(status().isOk());
        String after = api().get(s.admin(), "/api/v1/bills/" + bill).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        com.fasterxml.jackson.databind.ObjectMapper om = new com.fasterxml.jackson.databind.ObjectMapper();
        com.fasterxml.jackson.databind.JsonNode b = om.readTree(before);
        com.fasterxml.jackson.databind.JsonNode a = om.readTree(after);
        // everything but the version of the bill is identical: area 850.00, line name "Maintenance", amounts, total
        assertThat(a.get("area").asText()).isEqualTo("850.00");
        assertThat(a.get("lines").get(0).get("headName").asText()).isEqualTo("Maintenance");
        assertThat(a).isEqualTo(b);
    }

    @Test
    void aTooLargeTotalFailsTheWholeRunAndIsRecorded() throws Exception {
        LoggedIn admin = login.active(Set.of(Role.SOCIETY_ADMIN));
        BillingApi api = api();
        String wing = api.wing(admin, "BT");
        api.flat(admin, wing, "1");
        api.head(admin, "Huge", "FIXED_PER_FLAT", "ALL_FLATS", 1, "1000000.00", null, null);
        for (int i = 2; i <= 11; i++) {
            api.head(admin, "Huge " + i, "FIXED_PER_FLAT", "ALL_FLATS", i, "1000000.00", null, null);
        }
        api.put(admin, "/api/v1/billing-settings", "{\"autoBilling\":false,\"firstBillingMonth\":\"" + now() + "\",\"billDay\":1,\"dueDays\":15,\"billNote\":null,\"version\":null}")
                .andExpect(status().isOk());
        api.post(admin, RUNS, "{\"month\":\"" + now() + "\"}").andExpect(status().isUnprocessableEntity()).andExpect(jsonPath("$.code").value("BILL_RUN_FAILED"))
                .andExpect(jsonPath("$.failureCode").value("TOTAL_TOO_LARGE")).andExpect(jsonPath("$.flatLabel").value("BT-1"));
        assertThat(jdbc.queryForObject("select count(*) from bill where society_id = ?", Integer.class, admin.society().getId())).isZero();
        api.get(admin, RUNS + "?status=FAILED").andExpect(jsonPath("$.totalItems").value(1)).andExpect(jsonPath("$.items[0].failureCode").value("TOTAL_TOO_LARGE"));
        api.get(admin, RUNS + "/preview?month=" + now()).andExpect(jsonPath("$.problems[0].code").value("TOTAL_TOO_LARGE"));
    }

    @Test
    void twoAtOnceMakeOneBillPerFlat() throws Exception {
        Setup s = setup();
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            Callable<Integer> call = () -> api().post(s.admin(), RUNS, "{\"month\":\"" + now() + "\"}").andReturn().getResponse().getStatus();
            Future<Integer> a = pool.submit(call);
            Future<Integer> b = pool.submit(call);
            List<Integer> codes = List.of(a.get(), b.get());
            assertThat(codes).allMatch(c -> c == 201 || c == 409);
            assertThat(codes).contains(201);
        } finally {
            pool.shutdownNow();
        }
        assertThat(jdbc.queryForObject("select count(*) from bill where society_id = ?", Integer.class, s.admin().society().getId())).isEqualTo(2);
        assertThat(jdbc.queryForList("select number_in_year from bill where society_id = ? order by 1", Integer.class, s.admin().society().getId())).containsExactly(1, 2);
    }

    @Test
    void aResidentCannotGenerateOrPreview() throws Exception {
        LoggedIn resident = login.active(Set.of(Role.OWNER));
        api().post(resident, RUNS, "{\"month\":\"" + now() + "\"}").andExpect(status().isForbidden());
        api().get(resident, RUNS + "/preview?month=" + now()).andExpect(status().isForbidden());
        api().get(resident, RUNS).andExpect(status().isForbidden());
    }
}
