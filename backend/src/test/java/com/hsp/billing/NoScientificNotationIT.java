package com.hsp.billing;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDate;
import java.time.YearMonth;
import org.junit.jupiter.api.Test;

/**
 * F-005 BUG-2 (BR-7, ADR-005): a number written with an exponent ("1e2", "1E2", 1e2) is refused with 400 on its field in EVERY money and rate
 * input, because one reader for every BigDecimal in a request body refuses it. Also covers F-004 (charge rates, which the F-004 security test
 * had seen accept "1e3") and F-005 (payments, opening balances, late-fee settings).
 */
class NoScientificNotationIT extends TimeTravelSupport {

    @Test
    void everyMoneyAndRateInputRefusesAnExponent() throws Exception {
        society("SN", 1, "100.00", LocalDate.of(2026, 11, 30), YearMonth.of(2026, 12), null);
        String flat = flats.get(0);
        // payment: string and bare JSON number, both letters
        for (String amount : new String[] {"\"1e2\"", "\"1E2\"", "1e2", "\" 1e2 \""}) {
            String body = PaymentsApi.form(flat, "1", "UPI", LocalDate.of(2026, 11, 30), "SNSCI000001", null, null, null, "Asha", null).replace("\"amount\":\"1\"", "\"amount\":" + amount);
            assertThat(api.pay(admin, body).andReturn().getResponse().getStatus()).as("payment amount " + amount).isEqualTo(400);
        }
        // opening balances: owes and advance
        for (String field : new String[] {"owes", "advance"}) {
            String row = "{\"flatId\":\"" + flat + "\",\"owes\":" + (field.equals("owes") ? "\"1e2\"" : "null") + ",\"advance\":" + (field.equals("advance") ? "\"1e2\"" : "null") + ",\"version\":null}";
            String body = "{\"asOn\":\"2026-11-30\",\"setupVersion\":null,\"rows\":[" + row + "]}";
            String res = api.put(admin, "/api/v1/opening-balances", body).andExpect(status().isBadRequest()).andReturn().getResponse().getContentAsString();
            assertThat(res).as("opening balances " + field).contains(field);
        }
        // late-fee settings: rate and amount
        for (String lateFee : new String[] {interest("1e1", 0), fixed("1e2", 0)}) {
            long v = ((Number) PaymentsApi.readAny(api.get(admin, "/api/v1/billing-settings"), "$.version")).longValue();
            api.put(admin, "/api/v1/billing-settings", "{\"autoBilling\":false,\"firstBillingMonth\":\"2026-12\",\"billDay\":1,\"dueDays\":15,\"billNote\":null,\"version\":" + v + ",\"lateFee\":" + lateFee + "}")
                    .andExpect(status().isBadRequest());
        }
        // F-004: charge head rate and a new rate of a head
        String head = api.head(admin, "Extra", "FIXED_PER_FLAT", "ALL_FLATS", 2, "5.00", null, null);
        long hv = api.headVersion(admin, head);
        api.post(admin, "/api/v1/charge-heads/" + head + "/rates", "{\"effectiveFrom\":\"2027-02\",\"residentialRate\":\"1e3\",\"version\":" + hv + "}").andExpect(status().isBadRequest());
        api.post(admin, "/api/v1/charge-heads/" + head + "/rates", "{\"effectiveFrom\":\"2027-02\",\"residentialRate\":1e3,\"version\":" + hv + "}").andExpect(status().isBadRequest());
        // F-006: the rate of a one-time charge, in the preview and in the issue
        ChargesApi charges = new ChargesApi(mvc);
        for (String rate : new String[] {"\"1e2\"", "\"1E2\"", "1e2", "\" 1e2 \""}) {
            String form = ChargesApi.form("Sci", "OTHER", null, "FIXED_PER_FLAT", rate, "ALL_FLATS", java.util.List.of(), LocalDate.of(2026, 12, 1));
            assertThat(charges.preview(admin, form).andReturn().getResponse().getStatus()).as("charge preview " + rate).isEqualTo(400);
            assertThat(charges.issue(admin, java.util.UUID.randomUUID().toString(), form, "0".repeat(64)).andReturn().getResponse().getStatus()).as("charge issue " + rate).isEqualTo(400);
        }
        // plain numbers still work: nothing was saved above, and a normal payment is accepted
        assertThat(api.pay(admin, PaymentsApi.form(flat, "100.00", "UPI", LocalDate.of(2026, 11, 30), "SNPLAIN0001", null, null, null, "Asha", null)).andReturn().getResponse().getStatus()).isEqualTo(201);
    }
}
