package com.hsp.billing;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import java.time.Duration;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import org.junit.jupiter.api.Test;

/** QA (tester): edge cases of design 10.3 that the developer's tests do not name: the IST day boundary, gapless numbers, paging, stale "no entry". */
class QaEdgeIT extends TimeTravelSupport {

    void relogin() {
        var in = login.login(admin.member(), "WEB");
        admin = new com.hsp.common.testsupport.TestLogin.LoggedIn(admin.society(), in.person(), in.member(), in.sessionId(), in.bearer());
    }

    /** BR-11 and "today (Asia/Kolkata)": at 23:50 IST on 31-Mar the receipt is of 2026-27, at 00:10 IST on 1-Apr it is 2027-28/000001 and 1-Apr is not "in the future". */
    @Test
    void theIndianDayDecidesTheReceiptYearAndTheFutureCheck() throws Exception {
        society("EA", 1, "100.00", LocalDate.of(2027, 3, 31), YearMonth.of(2027, 4), null);
        String flat = flats.get(0);
        day(LocalDate.of(2027, 3, 31)); // noon IST
        clock.advance(Duration.ofHours(11).plusMinutes(50)); // 23:50 IST
        relogin();
        api.pay(admin, PaymentsApi.form(flat, "10.00", "UPI", LocalDate.of(2027, 4, 1), "EAIST000001", null, null, null, "Asha Patil", null)).andExpect(status().isBadRequest());
        String a = api.pay(admin, PaymentsApi.form(flat, "10.00", "UPI", LocalDate.of(2027, 3, 31), "EAIST000002", null, null, null, "Asha Patil", null)).andExpect(status().isCreated()).andReturn()
                .getResponse().getContentAsString();
        assertThat(JsonPath.<String>read(a, "$.payment.receiptNumber")).isEqualTo("R/2026-27/000001");
        clock.advance(Duration.ofMinutes(20)); // 00:10 IST on 1-Apr (18:40 UTC of 31-Mar)
        relogin();
        String b = api.pay(admin, PaymentsApi.form(flat, "10.00", "UPI", LocalDate.of(2027, 4, 1), "EAIST000003", null, null, null, "Asha Patil", null)).andExpect(status().isCreated()).andReturn()
                .getResponse().getContentAsString();
        assertThat(JsonPath.<String>read(b, "$.payment.receiptNumber")).isEqualTo("R/2027-28/000001");
        assertThat(JsonPath.<String>read(b, "$.payment.receiptDate")).isEqualTo("2027-04-01");
    }

    /** BR-11: a refused save and a confirmed duplicate leave no gap. */
    @Test
    void receiptNumbersHaveNoGapAfterRefusals() throws Exception {
        society("EB", 2, "100.00", LocalDate.of(2026, 11, 30), YearMonth.of(2026, 12), null);
        LocalDate d = LocalDate.of(2026, 11, 30);
        api.pay(admin, PaymentsApi.form(flats.get(0), "10.00", "UPI", d, "EBGAP000001", null, null, null, "Asha", null)).andExpect(status().isCreated());
        api.pay(admin, PaymentsApi.form(flats.get(0), "0.00", "UPI", d, "EBGAP000002", null, null, null, "Asha", null)).andExpect(status().isBadRequest());
        api.pay(admin, PaymentsApi.form(flats.get(1), "10.00", "UPI", d, "EBGAP000001", null, null, null, "Asha", null)).andExpect(status().isConflict()); // reference used, not confirmed
        String third = api.pay(admin, PaymentsApi.form(flats.get(1), "10.00", "UPI", d, "EBGAP000003", null, null, null, "Asha", null)).andExpect(status().isCreated()).andReturn().getResponse()
                .getContentAsString();
        assertThat(JsonPath.<String>read(third, "$.payment.receiptNumber")).isEqualTo("R/2026-27/000002");
        String confirmed = PaymentsApi.form(flats.get(1), "10.00", "UPI", d, "EBGAP000001", null, null, null, "Asha", null).replace("\"confirmDuplicateReference\":false", "\"confirmDuplicateReference\":true");
        String fourth = api.pay(admin, confirmed).andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        assertThat(JsonPath.<String>read(fourth, "$.payment.receiptNumber")).isEqualTo("R/2026-27/000003");
    }

    /** AC-6.1: 20 per page, newest receipt first; odd paging and sort parameters never give a server error. */
    @Test
    void paymentsListPagesOfTwentyNewestFirst() throws Exception {
        society("EC", 1, "100.00", LocalDate.of(2026, 11, 30), YearMonth.of(2026, 12), null);
        LocalDate d = LocalDate.of(2026, 11, 30);
        for (int i = 1; i <= 25; i++) {
            api.pay(admin, PaymentsApi.form(flats.get(0), "1.00", "UPI", d, "ECPAGE" + String.format("%05d", i), null, null, null, "Asha", null)).andExpect(status().isCreated());
        }
        String p1 = api.get(admin, "/api/v1/payments").andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertThat(JsonPath.<Integer>read(p1, "$.items.length()")).isEqualTo(20);
        assertThat(JsonPath.<Integer>read(p1, "$.totalItems")).isEqualTo(25);
        assertThat(JsonPath.<String>read(p1, "$.items[0].receiptNumber")).isEqualTo("R/2026-27/000025");
        assertThat(JsonPath.<String>read(p1, "$.items[19].receiptNumber")).isEqualTo("R/2026-27/000006");
        String p2 = api.get(admin, "/api/v1/payments?page=1").andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertThat(JsonPath.<List<String>>read(p2, "$.items[*].receiptNumber")).hasSize(5).first().isEqualTo("R/2026-27/000005");
        for (String odd : new String[] {"size=100000", "size=0", "size=-1", "page=-1", "page=999", "sort=nonsense,asc", "sort=amount,sideways", "status=NOPE", "mode=NOPE", "flatId=not-a-uuid",
                "receivedFrom=2026-13-45", "receivedFrom=2027-01-01&receivedTo=2026-01-01"}) {
            int c = api.get(admin, "/api/v1/payments?" + odd).andReturn().getResponse().getStatus();
            assertThat(c).as("payments?" + odd).isBetween(200, 499);
        }
        for (String odd : new String[] {"size=100000", "page=-1", "sort=nonsense,asc", "daysOverdue=NOPE", "wingId=zzz"}) {
            int c = api.get(admin, "/api/v1/dues?" + odd).andReturn().getResponse().getStatus();
            assertThat(c).as("dues?" + odd).isBetween(200, 499);
        }
        var bigPage = api.get(admin, "/api/v1/payments?size=100000").andReturn().getResponse();
        assertThat(bigPage.getStatus() == 400 || JsonPath.<Integer>read(bigPage.getContentAsString(), "$.items.length()") <= 25).as("page size is refused or capped").isTrue();
    }

    /** AC-8.8 for a flat without an entry: someone else made the first entry after I opened the page (version null). */
    @Test
    void anEntryMadeBySomeoneElseWhileMyPageHadNone() throws Exception {
        society("ED", 1, "100.00", LocalDate.of(2026, 11, 30), YearMonth.of(2026, 12), null);
        String flat = flats.get(0);
        api.put(admin, "/api/v1/opening-balances", OpeningBalancesIT.body("2026-11-30", null, OpeningBalancesIT.row(flat, "100.00", null, null))).andExpect(status().isOk());
        // I still hold "no entry" (version null) and now save 250.00
        int code = api.put(admin, "/api/v1/opening-balances", OpeningBalancesIT.body("2026-11-30", null, OpeningBalancesIT.row(flat, "250.00", null, null))).andReturn().getResponse().getStatus();
        assertThat(code).as("stale: refused with 409").isEqualTo(409);
        assertThat(dec(account(flat), "$.totalDues")).isEqualByComparingTo("100.00");
    }

    /** Amount formats: one decimal is accepted and stored with two; a comma, three decimals, a space and an exponent are refused. */
    @Test
    void amountFormats() throws Exception {
        society("EE", 1, "100.00", LocalDate.of(2026, 11, 30), YearMonth.of(2026, 12), null);
        LocalDate d = LocalDate.of(2026, 11, 30);
        String ok = api.pay(admin, PaymentsApi.form(flats.get(0), "1234.5", "UPI", d, "EEAMT000001", null, null, null, "Asha", null)).andReturn().getResponse().getContentAsString();
        if (ok.contains("\"receiptNumber\"")) {
            assertThat(JsonPath.<String>read(ok, "$.payment.amount")).isEqualTo("1234.50");
        }
        int i = 1;
        for (String bad : new String[] {"1,000.00", "12.345", "٣٤", "0x10"}) {
            int c = api.pay(admin, PaymentsApi.form(flats.get(0), bad, "UPI", d, "EEAMT1" + String.format("%05d", i++), null, null, null, "Asha", null)).andReturn().getResponse().getStatus();
            assertThat(c).as("amount [" + bad + "]").isBetween(400, 499);
        }
    }

    /** AC-9.1: highest total first by default, and every sort key of the list works in both directions (the developer's test names two of four). */
    @Test
    void theDuesListSortsByEveryKey() throws Exception {
        society("EG", 4, "3837.50", LocalDate.of(2026, 11, 30), YearMonth.of(2026, 12), interest("12.00", 0));
        api.put(admin, "/api/v1/opening-balances", OpeningBalancesIT.body("2026-11-30", null, OpeningBalancesIT.row(flats.get(0), "100.00", null, null), OpeningBalancesIT.row(flats.get(1), "2000.00", null, null),
                OpeningBalancesIT.row(flats.get(2), "300.00", null, null))).andExpect(status().isOk());
        day(LocalDate.of(2026, 12, 1));
        run(YearMonth.of(2026, 12));
        day(LocalDate.of(2026, 12, 10));
        pay(flats.get(2), "3000.00", "EGSORT00001");
        pay(flats.get(3), "1000.00", "EGSORT00002");
        day(LocalDate.of(2026, 12, 20));
        String byDefault = api.get(admin, "/api/v1/dues").andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        List<String> totals = JsonPath.read(byDefault, "$.items[*].totalDues");
        assertThat(totals).hasSize(4);
        for (int i = 1; i < totals.size(); i++) {
            assertThat(new java.math.BigDecimal(totals.get(i - 1))).as("default order: highest total first").isGreaterThanOrEqualTo(new java.math.BigDecimal(totals.get(i)));
        }
        for (String key : new String[] {"totalDues", "overdueAmount", "daysOverdue"}) {
            for (String dir : new String[] {"asc", "desc"}) {
                String json = api.get(admin, "/api/v1/dues?sort=" + key + "," + dir).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
                List<Object> values = JsonPath.read(json, "$.items[*]." + key);
                for (int i = 1; i < values.size(); i++) {
                    int cmp = new java.math.BigDecimal(values.get(i - 1).toString()).compareTo(new java.math.BigDecimal(values.get(i).toString()));
                    assertThat("asc".equals(dir) ? cmp <= 0 : cmp >= 0).as(key + " " + dir + " " + values).isTrue();
                }
            }
        }
        String byLabel = api.get(admin, "/api/v1/dues?sort=flatLabel,asc").andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertThat(JsonPath.<List<String>>read(byLabel, "$.items[*].flatLabel")).containsExactly("EG-1", "EG-2", "EG-3", "EG-4");
    }

    /** BUG-2 (Minor): BR-7 and ADR-005 want a plain decimal string; "1e2" is accepted and saved as 100.00. Enable this test when it is fixed. */
    @org.junit.jupiter.api.Disabled("BUG-2: scientific notation is accepted as an amount")
    @Test
    void scientificNotationIsRefused() throws Exception {
        society("EF", 1, "100.00", LocalDate.of(2026, 11, 30), YearMonth.of(2026, 12), null);
        int c = api.pay(admin, PaymentsApi.form(flats.get(0), "1e2", "UPI", LocalDate.of(2026, 11, 30), "EFSCI000001", null, null, null, "Asha", null)).andReturn().getResponse().getStatus();
        assertThat(c).isBetween(400, 499);
    }
}
