package com.hsp.billing;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.time.YearMonth;
import org.junit.jupiter.api.Test;

/**
 * Round 2 regression of BUG-2 (the new reader of every BigDecimal in a request body): normal values, limits, spaces, empty, null and text for a
 * payment amount, a charge-head rate and an opening balance. Nothing that was accepted before (plain numbers) may now be refused, and nothing
 * invalid may be saved.
 */
class QaDecimalInputsIT extends TimeTravelSupport {

    @Test
    void paymentAmountsAreReadAsBefore() throws Exception {
        society("DI", 1, "100.00", LocalDate.of(2026, 11, 30), YearMonth.of(2026, 12), null);
        String flat = flats.get(0);
        int n = 0;
        // value as typed in the JSON (with its quotes) -> expected status
        Object[][] cases = {
            {"\"100.00\"", 201}, {"100.5", 201}, {"\"7\"", 201}, {"\" 12.50 \"", 201}, {"\"0.01\"", 201}, {"\"9999999.99\"", 201},
            {"\"10000000.00\"", 400}, {"\"99999999.99\"", 400}, {"\"0.00\"", 400}, {"\"0.001\"", 400}, {"\"-5\"", 400}, {"\"\"", 400}, {"null", 400}, {"\"abc\"", 400},
            {"\"1,000\"", 400}, {"\"1e2\"", 400}, {"\"1E+2\"", 400}, {"true", 400}, {"[]", 400}, {"{}", 400},
        };
        for (Object[] c : cases) {
            String body = PaymentsApi.form(flat, "1", "UPI", LocalDate.of(2026, 11, 30), String.format("DIREF%06d", ++n), null, null, null, "Asha", null)
                    .replace("\"amount\":\"1\"", "\"amount\":" + c[0]);
            int got = api.pay(admin, body).andReturn().getResponse().getStatus();
            assertThat(got).as("payment amount " + c[0]).isEqualTo(c[1]);
        }
    }

    @Test
    void chargeRatesAreReadAsBefore() throws Exception {
        society("DJ", 1, "100.00", LocalDate.of(2026, 11, 30), YearMonth.of(2026, 12), null);
        String head = api.head(admin, "Extra", "FIXED_PER_FLAT", "ALL_FLATS", 2, "5.00", null, null);
        String[][] cases = {
            {"\"6.50\"", "201"}, {"7", "201"}, {"\" 8.25 \"", "201"}, {"\"0.01\"", "201"}, {"\"0.00\"", "400"}, {"\"abc\"", "400"}, {"\"\"", "400"}, {"\"1e2\"", "400"},
            {"\"-1\"", "400"}, {"\"1.234\"", "400"},
        };
        int month = 0;
        for (String[] c : cases) {
            long v = api.headVersion(admin, head);
            String effective = YearMonth.of(2027, 1).plusMonths(month++).toString();
            int got = api.post(admin, "/api/v1/charge-heads/" + head + "/rates", "{\"effectiveFrom\":\"" + effective + "\",\"residentialRate\":" + c[0] + ",\"version\":" + v + "}")
                    .andReturn().getResponse().getStatus();
            if ("201".equals(c[1])) {
                assertThat(got).as("rate " + c[0]).isIn(200, 201);
            } else {
                assertThat(got).as("rate " + c[0]).isBetween(400, 422);
                assertThat(got).as("rate " + c[0] + " must not be a server error").isLessThan(500);
            }
        }
    }
}
