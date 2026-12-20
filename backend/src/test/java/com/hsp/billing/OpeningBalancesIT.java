package com.hsp.billing;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.common.security.Role;
import com.hsp.common.testsupport.AbstractIntegrationTest;
import com.hsp.common.testsupport.OwnerJdbc;
import com.hsp.common.testsupport.TestLogin;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

/** F-005 US-8 (AC-8.1 to 8.8): opening balances are not bills, change dues and advance at once, and are saved all or nothing. */
class OpeningBalancesIT extends AbstractIntegrationTest {

    @Autowired MockMvc mvc;
    @Autowired TestLogin login;
    final JdbcTemplate owner = OwnerJdbc.template();

    record S(LoggedIn admin, PaymentsApi api, String f1, String f2) {}

    static final String ASON = LocalDate.now(java.time.ZoneId.of("Asia/Kolkata")).withDayOfMonth(1).minusDays(1).toString();

    S society(String wing, boolean settings, boolean billed) throws Exception {
        LoggedIn admin = login.active(Set.of(Role.SOCIETY_ADMIN));
        PaymentsApi api = new PaymentsApi(mvc);
        String w = api.wing(admin, wing);
        String f1 = api.flat(admin, w, "1");
        String f2 = api.flat(admin, w, "2");
        api.head(admin, "Maintenance", "PER_SQFT", "ALL_FLATS", 1, "2.75", null, null);
        if (settings) {
            BillsApiSupport.settings(api, admin);
        }
        if (billed) {
            BillsApiSupport.generate(api, admin);
        }
        return new S(admin, api, f1, f2);
    }


    /** The revision of the entry of this flat, as the screen would read and send it back (AC-8.8). */
    long ver(S s, String flat) throws Exception {
        String json = s.api().get(s.admin(), "/api/v1/opening-balances").andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return ((Number) ((java.util.List<?>) com.jayway.jsonpath.JsonPath.read(json, "$.rows[?(@.flatId == '" + flat + "')].version")).get(0)).longValue();
    }
    static String row(String flat, String owes, String advance, Long version) {
        return "{\"flatId\":\"" + flat + "\",\"owes\":" + (owes == null ? "null" : "\"" + owes + "\"") + ",\"advance\":" + (advance == null ? "null" : "\"" + advance + "\"") + ",\"version\":" + version + "}";
    }

    static String body(String asOn, Long setupVersion, String... rows) {
        return "{\"asOn\":" + (asOn == null ? "null" : "\"" + asOn + "\"") + ",\"setupVersion\":" + setupVersion + ",\"rows\":[" + String.join(",", rows) + "]}";
    }

    @Test
    void listShowsEveryFlatWithEmptyEntries() throws Exception {
        S s = society("OA", false, false);
        s.api().get(s.admin(), "/api/v1/opening-balances").andExpect(status().isOk()).andExpect(jsonPath("$.asOn").doesNotExist()).andExpect(jsonPath("$.setupVersion").doesNotExist())
                .andExpect(jsonPath("$.rows.length()").value(2)).andExpect(jsonPath("$.rows[0].flatLabel").value("OA-1")).andExpect(jsonPath("$.rows[0].owes").doesNotExist())
                .andExpect(jsonPath("$.rows[0].version").doesNotExist()).andExpect(jsonPath("$.rows[1].flatLabel").value("OA-2"));
        s.api().put(s.admin(), "/api/v1/opening-balances", body(ASON, null, row(s.f1(), "1500.00", null, null))).andExpect(status().isOk()).andExpect(jsonPath("$.asOn").value(ASON))
                .andExpect(jsonPath("$.rows[0].owes").value("1500.00")).andExpect(jsonPath("$.rows[0].version").isNumber()).andExpect(jsonPath("$.rows[1].owes").doesNotExist());
    }

    @Test
    void isNotABillFirstMonthStaysOpenAndDuesAppear() throws Exception {
        S s = society("OB", false, false);
        s.api().put(s.admin(), "/api/v1/opening-balances", body(ASON, null, row(s.f1(), "1500.00", null, null), row(s.f2(), null, "200.00", null))).andExpect(status().isOk());
        assertThat(owner.queryForObject("select count(*) from bill where society_id = ?", Integer.class, s.admin().society().getId())).isZero();
        s.api().get(s.admin(), "/api/v1/flat-accounts/" + s.f1()).andExpect(jsonPath("$.totalDues").value("1500.00")).andExpect(jsonPath("$.dues[0].kind").value("OPENING"))
                .andExpect(jsonPath("$.dues[0].duesBefore").value(LocalDate.parse(ASON).plusDays(1).toString()));
        s.api().get(s.admin(), "/api/v1/flat-accounts/" + s.f2()).andExpect(jsonPath("$.advance").value("200.00")).andExpect(jsonPath("$.totalDues").value("0.00"));
        // the first billing month can still be set and moved (AC-8.7), but only after the "As on" date (R-1)
        BillsApiSupport.settings(s.api(), s.admin());
        String settings = "{\"autoBilling\":false,\"firstBillingMonth\":\"%s\",\"billDay\":1,\"dueDays\":15,\"billNote\":null,\"version\":%d}";
        long version = ((Number) PaymentsApi.readAny(s.api().get(s.admin(), "/api/v1/billing-settings"), "$.version")).longValue();
        s.api().put(s.admin(), "/api/v1/billing-settings", settings.formatted(BillsApiSupport.now().plusMonths(1), version)).andExpect(status().isOk());
        s.api().put(s.admin(), "/api/v1/billing-settings", settings.formatted(LocalDate.parse(ASON).getYear() + "-" + String.format("%02d", LocalDate.parse(ASON).getMonthValue()), version + 1))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.fieldErrors[0].field").value("firstBillingMonth"));
    }

    @Test
    void oneWrongRowSavesNothingAndEveryWrongFieldIsNamed() throws Exception {
        S s = society("OC", true, false);
        s.api().put(s.admin(), "/api/v1/opening-balances", body(ASON, null, row(s.f1(), "100.00", null, null), row(s.f2(), "0.001", null, null))).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors[0].field").value("rows[1].owes"));
        s.api().put(s.admin(), "/api/v1/opening-balances", body(ASON, null, row(s.f1(), "100.00", null, null), row(s.f2(), "1.00", "2.00", null))).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors[0].field").value("rows[1].owes")).andExpect(jsonPath("$.fieldErrors.length()").value(1));
        s.api().put(s.admin(), "/api/v1/opening-balances", body(ASON, null, row(s.f1(), "100.00", null, null), row(UUID.randomUUID().toString(), "1.00", null, null))).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors[0].field").value("rows[1].flatId"));
        s.api().put(s.admin(), "/api/v1/opening-balances", body(ASON, null, row(s.f1(), "10000000.00", null, null))).andExpect(status().isBadRequest());
        assertThat(owner.queryForObject("select count(*) from opening_balance where society_id = ?", Integer.class, s.admin().society().getId())).isZero();
        assertThat(owner.queryForObject("select count(*) from opening_balance_setup where society_id = ?", Integer.class, s.admin().society().getId())).isZero();
        // the largest amount is accepted
        s.api().put(s.admin(), "/api/v1/opening-balances", body(ASON, null, row(s.f1(), "9999999.99", null, null))).andExpect(status().isOk());
    }

    @Test
    void theAsOnDateIsCheckedInThreeCases() throws Exception {
        S s = society("OD", true, false);
        String one = row("%s", "100.00", null, null).formatted(s.f1());
        s.api().put(s.admin(), "/api/v1/opening-balances", body(null, null, one)).andExpect(status().isBadRequest()).andExpect(jsonPath("$.fieldErrors[0].field").value("asOn"));
        s.api().put(s.admin(), "/api/v1/opening-balances", body(LocalDate.now().plusDays(2).toString(), null, one)).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors[0].field").value("asOn"));
        // on the first day of the first billing month (this month): refused; the day before: accepted
        s.api().put(s.admin(), "/api/v1/opening-balances", body(LocalDate.now(java.time.ZoneId.of("Asia/Kolkata")).withDayOfMonth(1).toString(), null, one)).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors[0].field").value("asOn"));
        s.api().put(s.admin(), "/api/v1/opening-balances", body(ASON, null, one)).andExpect(status().isOk());
        // no amounts and no date is fine
        s.api().put(s.admin(), "/api/v1/opening-balances", body(ASON, 0L)).andExpect(status().isOk());
    }

    @Test
    void changingTheDateMovesOpeningDuesAndIsAudited() throws Exception {
        S s = society("OE", false, false);
        s.api().put(s.admin(), "/api/v1/opening-balances", body(ASON, null, row(s.f1(), "100.00", null, null))).andExpect(status().isOk());
        String earlier = LocalDate.parse(ASON).minusDays(10).toString();
        s.api().put(s.admin(), "/api/v1/opening-balances", body(earlier, 0L)).andExpect(status().isOk()).andExpect(jsonPath("$.asOn").value(earlier)).andExpect(jsonPath("$.setupVersion").value(1));
        assertThat(owner.queryForObject("select due_date from flat_due where flat_id = ?::uuid", LocalDate.class, s.f1())).isEqualTo(LocalDate.parse(earlier));
        assertThat(owner.queryForObject("select count(*) from audit_log where society_id = ? and action = 'OPENING_DATE_CHANGED'", Integer.class, s.admin().society().getId())).isEqualTo(2);
        // a stale setup version is refused
        s.api().put(s.admin(), "/api/v1/opening-balances", body(ASON, 0L)).andExpect(status().isConflict());
    }

    @Test
    void anOpeningAdvanceIsUsedByTheNextBillAndChangesDuesAndAdvanceAtOnce() throws Exception {
        S s = society("OF", true, false);
        s.api().put(s.admin(), "/api/v1/opening-balances", body(ASON, null, row(s.f1(), null, "1000.00", null))).andExpect(status().isOk());
        s.api().get(s.admin(), "/api/v1/flat-accounts/" + s.f1()).andExpect(jsonPath("$.advance").value("1000.00"));
        BillsApiSupport.generate(s.api(), s.admin());
        s.api().get(s.admin(), "/api/v1/flat-accounts/" + s.f1()).andExpect(jsonPath("$.advance").value("0.00")).andExpect(jsonPath("$.totalDues").value("1337.50"));
        // the advance becomes dues: the money is released and the flat owes bill + opening dues
        s.api().put(s.admin(), "/api/v1/opening-balances", body(ASON, null, row(s.f1(), "400.00", null, ver(s, s.f1())))).andExpect(status().isOk()).andExpect(jsonPath("$.rows[0].owes").value("400.00"))
                .andExpect(jsonPath("$.rows[0].advance").doesNotExist());
        s.api().get(s.admin(), "/api/v1/flat-accounts/" + s.f1()).andExpect(jsonPath("$.advance").value("0.00")).andExpect(jsonPath("$.totalDues").value("2737.50"))
                .andExpect(jsonPath("$.dues[0].kind").value("OPENING"));
        // cleared
        s.api().put(s.admin(), "/api/v1/opening-balances", body(ASON, null, row(s.f1(), null, null, ver(s, s.f1())))).andExpect(status().isOk()).andExpect(jsonPath("$.rows[0].version").doesNotExist());
        s.api().get(s.admin(), "/api/v1/flat-accounts/" + s.f1()).andExpect(jsonPath("$.totalDues").value("2337.50"));
        assertThat(owner.queryForObject("select count(*) from audit_log where society_id = ? and action = 'OPENING_BALANCE_CHANGED'", Integer.class, s.admin().society().getId())).isEqualTo(3);
    }

    @Test
    void refusedAfterADirectPaymentAndAcceptedOtherwise() throws Exception {
        S s = society("OG", true, false);
        s.api().put(s.admin(), "/api/v1/opening-balances", body(ASON, null, row(s.f1(), "1500.00", null, null), row(s.f2(), null, null, null))).andExpect(status().isOk());
        String id = s.api().paymentId(s.admin(), s.f1(), "1000.00", "DIRECT00001");
        // a live payment paid these dues when it was recorded: change and clear are refused
        s.api().put(s.admin(), "/api/v1/opening-balances", body(ASON, null, row(s.f1(), "1200.00", null, ver(s, s.f1())))).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors[0].field").value("rows[0].owes")).andExpect(jsonPath("$.fieldErrors[0].message").value(org.hamcrest.Matchers.containsString("R/")));
        s.api().put(s.admin(), "/api/v1/opening-balances", body(ASON, null, row(s.f1(), null, null, ver(s, s.f1())))).andExpect(status().isBadRequest());
        // after the payment is reversed the change is accepted
        s.api().post(s.admin(), "/api/v1/payments/" + id + "/reverse", "{\"kind\":\"PAYMENT_FAILED\",\"reason\":\"Payment failed\",\"version\":0}").andExpect(status().isOk());
        s.api().put(s.admin(), "/api/v1/opening-balances", body(ASON, null, row(s.f1(), "1200.00", null, ver(s, s.f1())))).andExpect(status().isOk());
        // money that came from an advance (allocated later) does not block: advance 300, then opening dues 200 on the other flat
        s.api().paymentId(s.admin(), s.f2(), "300.00", "ADVANCE0001");
        s.api().put(s.admin(), "/api/v1/opening-balances", body(ASON, null, row(s.f2(), "200.00", null, null))).andExpect(status().isOk());
        s.api().get(s.admin(), "/api/v1/flat-accounts/" + s.f2()).andExpect(jsonPath("$.totalDues").value("0.00")).andExpect(jsonPath("$.advance").value("100.00"));
        s.api().put(s.admin(), "/api/v1/opening-balances", body(ASON, null, row(s.f2(), "50.00", null, ver(s, s.f2())))).andExpect(status().isOk());
        s.api().get(s.admin(), "/api/v1/flat-accounts/" + s.f2()).andExpect(jsonPath("$.advance").value("250.00"));
    }

    @Test
    void aRowSomeoneElseChangedIsRefusedAsStale() throws Exception {
        S s = society("OH", true, false);
        s.api().put(s.admin(), "/api/v1/opening-balances", body(ASON, null, row(s.f1(), "100.00", null, null))).andExpect(status().isOk());
        long seen = ver(s, s.f1());
        s.api().put(s.admin(), "/api/v1/opening-balances", body(ASON, null, row(s.f1(), "150.00", null, seen))).andExpect(status().isOk());
        s.api().put(s.admin(), "/api/v1/opening-balances", body(ASON, null, row(s.f1(), "170.00", null, seen))).andExpect(status().isConflict());
        // "no entry yet" is stale too once an entry exists
        s.api().put(s.admin(), "/api/v1/opening-balances", body(ASON, null, row(s.f1(), "170.00", null, null))).andExpect(status().isConflict());
        assertThat(owner.queryForObject("select amount from opening_balance where flat_id = ?::uuid and deleted_at is null", BigDecimal.class, s.f1())).isEqualByComparingTo("150.00");
        // more than 5,000 rows are refused
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < 5001; i++) {
            sb.append(i == 0 ? "" : ",").append(row(UUID.randomUUID().toString(), "1.00", null, null));
        }
        s.api().put(s.admin(), "/api/v1/opening-balances", "{\"asOn\":\"" + ASON + "\",\"setupVersion\":null,\"rows\":[" + sb + "]}").andExpect(status().isBadRequest());
    }
}
