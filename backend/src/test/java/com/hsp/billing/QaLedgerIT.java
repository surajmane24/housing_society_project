package com.hsp.billing;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.common.pdf.PdfPng;
import com.hsp.common.pdf.PdfText;
import com.hsp.common.security.Role;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import com.hsp.people.entity.Member;
import com.jayway.jsonpath.JsonPath;
import java.math.BigDecimal;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.Test;

/**
 * QA (tester) checks that the developer's tests do not have: BR-5 for five flats after a mix of actions worked out from the DOCUMENTS only
 * (the waiver from the waiver table, never from the ledger), the pair "payment and changed opening balance" of design 10.4, the owner "since"
 * rules in odd combinations (E-17, E-18), and a rendered receipt and bill with Devanagari text.
 */
class QaLedgerIT extends TimeTravelSupport {

    static final YearMonth DEC = YearMonth.of(2026, 12);
    static final YearMonth JAN = YearMonth.of(2027, 1);
    static final YearMonth FEB = YearMonth.of(2027, 2);

    BigDecimal sql(String q, Object... args) {
        return owner.queryForObject(q, BigDecimal.class, args);
    }

    /** BR-5 from the documents only (see {@link Br5Check}) against the account the API shows. */
    void br5(String step, String flat) throws Exception {
        Br5Check.check(owner, account(flat), flat, step);
    }

    void all(String step) throws Exception {
        for (String f : flats) {
            br5(step, f);
        }
    }

    void tolerate(org.springframework.test.web.servlet.ResultActions r) throws Exception {
        int c = r.andReturn().getResponse().getStatus();
        assertThat(c).as("refused or done, never a server error").isLessThan(500);
    }

    @Test
    void fiveFlatsAfterATwentyActionMix() throws Exception {
        society("TL", 5, "3837.50", LocalDate.of(2026, 11, 30), DEC, interest("12.00", 0));
        // 1 opening balances: dues, advance, dues
        api.put(admin, "/api/v1/opening-balances", OpeningBalancesIT.body("2026-11-30", null, OpeningBalancesIT.row(flats.get(0), "1500.00", null, null),
                OpeningBalancesIT.row(flats.get(1), null, "800.00", null), OpeningBalancesIT.row(flats.get(2), "300.25", null, null))).andExpect(status().isOk());
        all("opening");
        day(LocalDate.of(2026, 12, 1));
        run(DEC); // 2
        all("dec run");
        day(LocalDate.of(2026, 12, 10));
        pay(flats.get(0), "2000.00", "TLMIX000001"); // 3
        all("pay 0");
        day(LocalDate.of(2026, 12, 12));
        api.pay(admin, PaymentsApi.form(flats.get(1), "5000.00", "CASH", LocalDate.of(2026, 12, 12), null, null, null, null, "A B", null)).andExpect(status().isCreated()); // 4
        all("cash 1");
        String cheque2 = PaymentsApi.read(api.pay(admin, PaymentsApi.form(flats.get(2), "4000.00", "CHEQUE", LocalDate.of(2026, 12, 12), null, "000555", LocalDate.of(2026, 12, 11), "State Bank", "C D", null))
                .andExpect(status().isCreated()), "$.payment.id"); // 5
        all("cheque 2");
        pay(flats.get(3), "1000.50", "TLMIX000002"); // 6 partial
        all("partial 3");
        day(LocalDate.of(2026, 12, 14));
        reverse(cheque2); // 7
        all("reverse 2");
        pay(flats.get(2), "300.25", "TLMIX000003"); // 8 exactly the opening dues
        all("pay 2");
        day(LocalDate.of(2027, 1, 1));
        run(JAN); // 9 with late fees for flats 0 (no: paid Dec? 2000 only), 2, 3, 4
        all("jan run");
        day(LocalDate.of(2027, 1, 3));
        waive(billId(flats.get(3), JAN), "Committee decision"); // 10
        all("waive 3");
        pay(flats.get(4), "10000.00", "TLMIX000004"); // 11 over-pay: two bills and the rest advance
        all("overpay 4");
        pay(flats.get(0), "99.99", "TLMIX000005"); // 12
        all("pay 0 again");
        // 13 cancel the January bill of flat 4 (paid directly: refused), flat 1 (settled from the advance? it paid cash in Dec) - either is fine, BR-5 must hold
        tolerate(api.post(admin, "/api/v1/bills/" + billId(flats.get(4), JAN) + "/cancel", "{\"reason\":\"Wrong rate\",\"version\":0}"));
        all("cancel 4");
        tolerate(api.post(admin, "/api/v1/bills/" + billId(flats.get(1), JAN) + "/cancel", "{\"reason\":\"Wrong rate\",\"version\":0}"));
        all("cancel 1");
        // 14 change the opening balance of flat 0 (a payment was allocated to it: refused) and of flat 1 (clear: its advance was used)
        tolerate(api.put(admin, "/api/v1/opening-balances", OpeningBalancesIT.body("2026-11-30", currentSetup(), OpeningBalancesIT.row(flats.get(0), "900.00", null, openingVersion(flats.get(0))))));
        all("opening 0");
        tolerate(api.put(admin, "/api/v1/opening-balances", OpeningBalancesIT.body("2026-11-30", currentSetup(), OpeningBalancesIT.row(flats.get(1), null, null, openingVersion(flats.get(1))))));
        all("opening 1 cleared");
        // 15 reverse the first payment of flat 0 and flat 4's, record again
        String p0 = owner.queryForObject("select id::text from payment where flat_id = ?::uuid and status = 'RECORDED' order by receipt_date, number_in_year limit 1", String.class, flats.get(0));
        reverse(p0);
        all("reverse 0");
        day(LocalDate.of(2027, 1, 20));
        pay(flats.get(0), "5000.00", "TLMIX000006"); // 16
        all("pay 0 third");
        day(LocalDate.of(2027, 2, 1));
        run(FEB); // 17
        all("feb run");
        // 18 cancel the whole month of February (nothing paid directly on it): all or nothing, then generate again
        tolerate(api.post(admin, "/api/v1/bills/cancel-month", "{\"month\":\"" + FEB + "\",\"confirmMonth\":\"" + FEB + "\",\"reason\":\"Rates were wrong\"}"));
        all("cancel month");
        tolerate(api.post(admin, "/api/v1/bill-runs", "{\"month\":\"" + FEB + "\"}"));
        all("run again");
        pay(flats.get(3), "3000.00", "TLMIX000007"); // 19
        all("pay 3");
        waive(billId(flats.get(2), JAN), "Committee decision"); // 20 (flat 2 has a late fee on its January bill? tolerate if not)
        all("waive 2");
    }

    String waive(String billId, String reason) throws Exception {
        tolerate(api.post(admin, "/api/v1/bills/" + billId + "/waive-late-fee", "{\"reason\":\"" + reason + "\"}"));
        return null;
    }

    Long currentSetup() throws Exception {
        Object v = JsonPath.read(api.get(admin, "/api/v1/opening-balances").andReturn().getResponse().getContentAsString(), "$.setupVersion");
        return v == null ? null : ((Number) v).longValue();
    }

    Long openingVersion(String flat) throws Exception {
        List<Object> v = JsonPath.read(api.get(admin, "/api/v1/opening-balances").andReturn().getResponse().getContentAsString(), "$.rows[?(@.flatId == '" + flat + "')].version");
        return v.isEmpty() || v.get(0) == null ? null : ((Number) v.get(0)).longValue();
    }

    /** Design 10.4, the pair that has no test of the developer: a payment and a changed opening balance of the same flat at the same moment, ten rounds. */
    @Test
    void aPaymentAndAChangedOpeningBalanceAtOnce() throws Exception {
        society("TM", 10, "100.00", LocalDate.of(2026, 11, 30), DEC, null);
        api.put(admin, "/api/v1/opening-balances", OpeningBalancesIT.body("2026-11-30", null,
                flats.stream().map(f -> OpeningBalancesIT.row(f, "1000.00", null, null)).toArray(String[]::new))).andExpect(status().isOk());
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            for (int i = 0; i < 10; i++) {
                String flat = flats.get(i);
                Long ver = openingVersion(flat);
                Long setup = currentSetup();
                CountDownLatch go = new CountDownLatch(1);
                final int round = i;
                Future<Integer> a = pool.submit(() -> {
                    go.await();
                    return api.pay(admin, PaymentsApi.form(flat, "400.00", "UPI", LocalDate.of(2026, 11, 30), "TMCONC" + String.format("%05d", round), null, null, null, "Asha Patil", null)).andReturn().getResponse().getStatus();
                });
                Future<Integer> b = pool.submit(() -> {
                    go.await();
                    return api.put(admin, "/api/v1/opening-balances", OpeningBalancesIT.body("2026-11-30", setup, OpeningBalancesIT.row(flat, "700.00", null, ver))).andReturn().getResponse().getStatus();
                });
                go.countDown();
                int pay = a.get();
                int open = b.get();
                assertThat(pay).as("round %d payment", round).isIn(201, 409, 423);
                assertThat(open).as("round %d opening balance", round).isLessThan(500);
                br5("round " + round, flat);
                assertThat(sql("select coalesce(min(outstanding),0) from flat_due where flat_id = ?::uuid", flat).signum()).as("no negative outstanding").isGreaterThanOrEqualTo(0);
                assertThat(sql("select coalesce(min(remaining),0) from flat_credit where flat_id = ?::uuid", flat).signum()).as("no negative credit").isGreaterThanOrEqualTo(0);
            }
        } finally {
            pool.shutdownNow();
        }
    }

    // ---- owner "since" in odd combinations ----

    void ownerSince(String flat, Member m, String since) throws Exception {
        api.post(admin, "/api/v1/flats/" + flat + "/owners", "{\"person\":" + BillingApi.existing(m.getId()) + ",\"ownerSince\":\"" + since + "\",\"flatVersion\":" + api.flatVersion(admin, flat) + "}")
                .andExpect(status().isCreated());
    }

    List<String> myBillIds(LoggedIn me) throws Exception {
        return JsonPath.read(api.get(me, "/api/v1/my-bills").andExpect(status().isOk()).andReturn().getResponse().getContentAsString(), "$.items[*].id");
    }

    List<String> myPaymentIds(LoggedIn me) throws Exception {
        return JsonPath.read(api.get(me, "/api/v1/my-payments").andExpect(status().isOk()).andReturn().getResponse().getContentAsString(), "$.items[*].id");
    }

    /** E-18: one person owns flat 1 since 10-Jan and rents flat 2 since 15-Jan; E-17: a co-owner since 20-Jan next to an old owner. */
    @Test
    void ownerOfOneFlatTenantOfAnotherAndACoOwnerAddedLater() throws Exception {
        society("TV", 2, "3837.50", LocalDate.of(2026, 11, 30), DEC, null);
        String f1 = flats.get(0);
        String f2 = flats.get(1);
        Member oldOwner = BillsApiSupport.person(login, admin, "Olga Oldowner", Role.OWNER);
        Member p = BillsApiSupport.person(login, admin, "Paul Mixed", Role.OWNER);
        Member co = BillsApiSupport.person(login, admin, "Cora Coowner", Role.OWNER);
        BillsApiSupport.addOwner(api, admin, f1, oldOwner); // since 2018-01-01
        day(LocalDate.of(2026, 12, 1));
        run(DEC);
        day(LocalDate.of(2026, 12, 10));
        String dec1 = pay(f1, "3837.50", "TVODD000001");
        day(LocalDate.of(2027, 1, 1));
        run(JAN);
        day(LocalDate.of(2027, 1, 5));
        String jan1 = pay(f1, "3837.50", "TVODD000002");
        day(LocalDate.of(2027, 1, 25));
        String late1 = pay(f1, "100.00", "TVODD000003");
        day(LocalDate.of(2027, 2, 1));
        run(FEB);
        day(LocalDate.of(2027, 2, 2));
        ownerSince(f1, p, "2027-01-10");
        ownerSince(f1, co, "2027-01-20");
        BillsApiSupport.addTenant(api, admin, f2, p, "2027-01-15");

        String decBill1 = billId(f1, DEC);
        String janBill1 = billId(f1, JAN);
        String febBill1 = billId(f1, FEB);
        // the old owner sees all three bills of flat 1 and all three payments
        LoggedIn o = login.login(oldOwner, "WEB");
        assertThat(myBillIds(o)).containsExactlyInAnyOrder(decBill1, janBill1, febBill1);
        assertThat(myPaymentIds(o)).hasSize(3);
        // the co-owner since 20-Jan: December and January were paid by payments before his date -> not seen; February is dated after; January stays hidden
        // although "100.00" received 25-Jan (after his date) went to the February bill (not to January)
        LoggedIn c = login.login(co, "WEB");
        List<String> coBills = myBillIds(c);
        assertThat(coBills).contains(febBill1).doesNotContain(decBill1);
        api.get(c, "/api/v1/my-bills/" + decBill1).andExpect(status().isNotFound());
        assertThat(myPaymentIds(c)).containsExactly(late1);
        api.get(c, "/api/v1/my-payments/" + dec1).andExpect(status().isNotFound());
        api.get(c, "/api/v1/my-payments/" + jan1).andExpect(status().isNotFound());
        // Paul: owner of flat 1 since 10-Jan and tenant of flat 2 since 15-Jan
        LoggedIn pl = login.login(p, "WEB");
        List<String> pBills = myBillIds(pl);
        String decBill2 = billId(f2, DEC);
        String janBill2 = billId(f2, JAN);
        String febBill2 = billId(f2, FEB);
        // flat 2 is unpaid: as a tenant he sees only the bills dated on or after 15-Jan (February), although December and January are still open
        assertThat(pBills).contains(febBill2).doesNotContain(decBill2, janBill2);
        api.get(pl, "/api/v1/my-bills/" + decBill2).andExpect(status().isNotFound());
        api.get(pl, "/api/v1/my-bills/" + janBill2).andExpect(status().isNotFound());
        // flat 1 as an owner since 10-Jan: February seen (dated after); January was paid 5-Jan (before) but 100.00 of 25-Jan is on the February bill
        assertThat(pBills).contains(febBill1).doesNotContain(decBill1);
        // the tenant rule does not leak the owner flat's payments and the other way round
        assertThat(myPaymentIds(pl)).containsExactly(late1);
        // dues: owner flat shows opening/advance, tenant flat does not
        String dues = api.get(pl, "/api/v1/my-dues").andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertThat(dues).isNotBlank();
    }

    // ---- PDFs: render and look ----

    @Test
    void renderReceiptAndBillWithDevanagariForTheEyes() throws Exception {
        society("TP", 1, "3837.50", LocalDate.of(2026, 11, 30), DEC, interest("12.00", 0));
        String flat = flats.get(0);
        day(LocalDate.of(2026, 12, 1));
        run(DEC);
        day(LocalDate.of(2027, 1, 1));
        run(JAN);
        day(LocalDate.of(2027, 1, 10));
        String r = api.pay(admin, PaymentsApi.form(flat, "105000.50", "CHEQUE", LocalDate.of(2027, 1, 10), null, "000123", LocalDate.of(2027, 1, 9), "बँक ऑफ महाराष्ट्र", "आशा पाटील / Asha <b>A & B</b>",
                "मासिक देखभाल &lt; ₹ <img src=\\\"http://example.com/x\\\">")).andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        String id = JsonPath.read(r, "$.payment.id");
        byte[] receipt = api.get(admin, "/api/v1/payments/" + id + "/receipt").andExpect(status().isOk()).andReturn().getResponse().getContentAsByteArray();
        Path out = Path.of("target", "tester-pdf");
        float[] size = PdfPng.pageSize(receipt);
        assertThat(size[0]).as("A4 width in points").isBetween(594f, 596f);
        assertThat(size[1]).as("A4 height in points").isBetween(841f, 843f);
        PdfPng.write(receipt, 0, 110f, out.resolve("receipt-devanagari.png"));
        String t = PdfText.of(receipt);
        assertThat(t).contains("<b>A & B</b>").contains("&lt;").contains("Subject to clearance of the cheque").contains("₹1,05,000.50");
        byte[] bill = api.get(admin, "/api/v1/bills/" + billId(flat, JAN) + "/pdf").andExpect(status().isOk()).andReturn().getResponse().getContentAsByteArray();
        PdfPng.write(bill, 0, 110f, out.resolve("bill-january.png"));
        // reverse and render again: CANCELLED stamp
        api.post(admin, "/api/v1/payments/" + id + "/reverse", "{\"kind\":\"ENTERED_BY_MISTAKE\",\"reason\":\"चूक झाली, Entered twice\",\"version\":0}").andExpect(status().isOk());
        byte[] cancelled = api.get(admin, "/api/v1/payments/" + id + "/receipt").andExpect(status().isOk()).andReturn().getResponse().getContentAsByteArray();
        PdfPng.write(cancelled, 0, 110f, out.resolve("receipt-cancelled.png"));
    }
}
