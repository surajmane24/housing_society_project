package com.hsp.billing;

import static org.assertj.core.api.Assertions.assertThat;

import com.jayway.jsonpath.JsonPath;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import org.junit.jupiter.api.Test;

/**
 * QA (tester): AC-4.4 names bill CANCELLATIONS in the sequences, and the developer's {@code LedgerRandomIT} has none. This test mixes payments
 * (all four modes), reversals, waivers, opening-balance changes, bill cancellations (one bill and a whole month, then generate again) and runs;
 * 400 random steps over 12 flats; after every step BR-5 and BR-4 are checked for the flat touched, with {@link Br5Check} (documents only).
 * The seed is printed; repeat with {@code -Dtester.seed=<n>}.
 */
class QaRandomIT extends TimeTravelSupport {

    static final int FLATS = 12;
    int refs;
    final List<String> live = new ArrayList<>();

    int code(org.springframework.test.web.servlet.ResultActions r) throws Exception {
        int c = r.andReturn().getResponse().getStatus();
        assertThat(c).as("no server error").isLessThan(500);
        return c;
    }

    void check(String step, String flat) throws Exception {
        Br5Check.check(owner, account(flat), flat, step);
    }

    @Test
    void fourHundredRandomStepsWithCancellations() throws Exception {
        long seed = Long.getLong("tester.seed", System.nanoTime());
        System.out.println("QaRandomIT seed = " + seed);
        Random rnd = new Random(seed);
        society("TR", FLATS, "3837.50", LocalDate.of(2026, 11, 30), YearMonth.of(2026, 12), interest("12.00", 1));
        YearMonth month = YearMonth.of(2026, 12);
        LocalDate today = LocalDate.of(2026, 12, 1);
        day(today);
        run(month);
        int cancelledBills = 0;
        int monthCancels = 0;
        int refused = 0;
        for (int step = 1; step <= 400; step++) {
            String flat = flats.get(rnd.nextInt(FLATS));
            int op = rnd.nextInt(100);
            String what;
            if (op < 40) {
                int amount = 50 + rnd.nextInt(8000);
                int mode = rnd.nextInt(4);
                String body = switch (mode) {
                    case 0 -> PaymentsApi.form(flat, amount + ".25", "CASH", today.minusDays(rnd.nextInt(20)), null, null, null, null, "Payer " + step, null);
                    case 1 -> PaymentsApi.form(flat, amount + ".50", "CHEQUE", today, null, String.format("%06d", ++refs), today, "Bank" + (refs % 3), "Payer " + step, null);
                    case 2 -> PaymentsApi.form(flat, amount + ".75", "BANK_TRANSFER", today.minusDays(rnd.nextInt(20)), "NEFT" + String.format("%07d", ++refs), null, null, null, "Payer " + step, null);
                    default -> PaymentsApi.form(flat, amount + ".00", "UPI", today.minusDays(rnd.nextInt(20)), "UPI" + String.format("%07d", ++refs), null, null, null, "Payer " + step, null);
                };
                var r = api.pay(admin, body).andReturn().getResponse();
                assertThat(r.getStatus()).isIn(201, 409);
                if (r.getStatus() == 201) {
                    live.add(JsonPath.read(r.getContentAsString(), "$.payment.id"));
                }
                what = "pay";
            } else if (op < 55 && !live.isEmpty()) {
                what = "reverse";
                String id = live.remove(rnd.nextInt(live.size()));
                code(api.post(admin, "/api/v1/payments/" + id + "/reverse", "{\"kind\":\"PAYMENT_FAILED\",\"reason\":\"Cheque bounced\",\"version\":0}"));
                flat = owner.queryForObject("select flat_id::text from payment where id = ?::uuid", String.class, id);
            } else if (op < 65) {
                what = "waive";
                List<String> withFee = owner.queryForList("select b.id::text from bill b where b.flat_id = ?::uuid and b.status = 'ISSUED' and b.late_fee_total > 0", String.class, flat);
                if (!withFee.isEmpty()) {
                    code(api.post(admin, "/api/v1/bills/" + withFee.get(0) + "/waive-late-fee", "{\"reason\":\"Random waiver\"}"));
                }
            } else if (op < 75) {
                what = "opening";
                String list = api.get(admin, "/api/v1/opening-balances").andReturn().getResponse().getContentAsString();
                List<Object> ver = JsonPath.read(list, "$.rows[?(@.flatId == '" + flat + "')].version");
                Object setup = JsonPath.read(list, "$.setupVersion");
                Long v = ver.isEmpty() || ver.get(0) == null ? null : ((Number) ver.get(0)).longValue();
                int what2 = rnd.nextInt(3);
                String amt = (100 + rnd.nextInt(2000)) + ".10";
                String row = what2 == 0 ? OpeningBalancesIT.row(flat, amt, null, v) : what2 == 1 ? OpeningBalancesIT.row(flat, null, amt, v) : OpeningBalancesIT.row(flat, null, null, v);
                code(api.put(admin, "/api/v1/opening-balances", OpeningBalancesIT.body("2026-11-30", setup == null ? null : ((Number) setup).longValue(), row)));
            } else if (op < 85) {
                what = "cancel one";
                List<String> ids = owner.queryForList("select id::text from bill where flat_id = ?::uuid and status = 'ISSUED' order by bill_date desc", String.class, flat);
                if (!ids.isEmpty()) {
                    int c = code(api.post(admin, "/api/v1/bills/" + ids.get(rnd.nextInt(ids.size())) + "/cancel", "{\"reason\":\"Wrong rate\",\"version\":0}"));
                    if (c == 200) {
                        cancelledBills++;
                    } else {
                        refused++;
                    }
                }
            } else if (op < 90) {
                what = "cancel month";
                int c = code(api.post(admin, "/api/v1/bills/cancel-month", "{\"month\":\"" + month + "\",\"confirmMonth\":\"" + month + "\",\"reason\":\"Rates were wrong\"}"));
                if (c == 200) {
                    monthCancels++;
                    code(api.post(admin, "/api/v1/bill-runs", "{\"month\":\"" + month + "\"}"));
                } else {
                    refused++;
                }
            } else if (op < 94) {
                what = "next month";
                month = month.plusMonths(1);
                today = month.atDay(1);
                day(today);
                code(api.post(admin, "/api/v1/bill-runs", "{\"month\":\"" + month + "\"}"));
                for (String f : flats) {
                    check("run " + month, f);
                }
            } else {
                what = "preview";
                code(api.get(admin, "/api/v1/bill-runs/preview?month=" + month));
            }
            check("step " + step + " " + what, flat);
        }
        for (String f : flats) {
            check("end", f);
        }
        System.out.println("QaRandomIT: cancelled bills " + cancelledBills + ", months " + monthCancels + ", refused cancels " + refused + ", month " + month);
        assertThat(cancelledBills + monthCancels).as("the sequence really cancelled bills").isGreaterThan(0);
    }
}
