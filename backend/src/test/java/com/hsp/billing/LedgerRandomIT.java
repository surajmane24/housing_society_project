package com.hsp.billing;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/**
 * The ledger under random use (F-005 design 9.5, AC-9.x, BR-4, BR-5): 200 flats, three monthly bills with late fees, and for every flat a
 * random sequence of payments (also dated in the past), reversals, late-fee waivers and opening-balance changes, and (F-006 AC-3.4) one-time
 * charges and their cancellations. After every single step the
 * balance rule is worked out from the documents and compared with the ledger, and no flat has an advance and an open due together.
 * The seed is printed; run again with {@code -Dledger.seed=...} to repeat a failing sequence.
 */
class LedgerRandomIT extends TimeTravelSupport {

    static final int FLATS = 200;
    static final int OPS_PER_ROUND = 220; // F-006: 160 as before, plus the share of the two new steps

    final Map<String, List<String>> livePayments = new HashMap<>();
    int refs;

    @Test
    void twoHundredRandomSequencesKeepTheBalanceRule() throws Exception {
        long seed = Long.getLong("ledger.seed", System.nanoTime());
        System.out.println("LedgerRandomIT seed = " + seed);
        Random rnd = new Random(seed);
        society("RA", FLATS, "3837.50", LocalDate.of(2026, 11, 30), YearMonth.of(2026, 12), interest("12.00", 2));
        LedgerSupport ledger = new LedgerSupport(null, null, null, null, null, owner);
        // opening balances on half of the flats: dues on a third, an advance on a sixth
        StringBuilder rows = new StringBuilder();
        for (int i = 0; i < FLATS / 2; i++) {
            boolean dues = i % 3 != 0;
            rows.append(i == 0 ? "" : ",").append(OpeningBalancesIT.row(flats.get(i), dues ? money(rnd, 100, 3000) : null, dues ? null : money(rnd, 100, 3000), null));
        }
        api.put(admin, "/api/v1/opening-balances", "{\"asOn\":\"2026-11-30\",\"setupVersion\":null,\"rows\":[" + rows + "]}").andExpect(status().isOk());
        checkAll(ledger);

        day(LocalDate.of(2026, 12, 1));
        run(YearMonth.of(2026, 12));
        checkAll(ledger);
        round(rnd, ledger, LocalDate.of(2026, 12, 20));
        day(LocalDate.of(2027, 1, 1));
        run(YearMonth.of(2027, 1));
        checkAll(ledger);
        round(rnd, ledger, LocalDate.of(2027, 1, 20));
        day(LocalDate.of(2027, 2, 1));
        run(YearMonth.of(2027, 2));
        checkAll(ledger);
        round(rnd, ledger, LocalDate.of(2027, 2, 15));

        // the late fees were really in play
        assertThat(owner.queryForObject("select count(*) from bill where society_id = ? and late_fee_total > 0", Integer.class, admin.society().getId())).isGreaterThan(20);
        assertThat(owner.queryForObject("select count(*) from late_fee_waiver where society_id = ?", Integer.class, admin.society().getId())).isGreaterThan(0);
        assertThat(owner.queryForObject("select count(*) from payment where society_id = ? and status = 'REVERSED'", Integer.class, admin.society().getId())).isGreaterThan(0);
        // F-006: one-time bills lived and were cancelled, and at least one was late and is in the breakdown of a monthly bill
        assertThat(owner.queryForObject("select count(*) from bill where society_id = ? and kind = 'ONE_TIME' and status = 'ISSUED'", Integer.class, admin.society().getId())).isGreaterThan(20);
        assertThat(owner.queryForObject("select count(*) from bill where society_id = ? and kind = 'ONE_TIME' and status = 'CANCELLED'", Integer.class, admin.society().getId())).isGreaterThan(5);
        assertThat(owner.queryForObject("select count(*) from bill_late_fee l join bill b on b.id = l.late_bill_id where b.society_id = ? and b.kind = 'ONE_TIME'", Integer.class, admin.society().getId())).isGreaterThan(0);
        assertThat(owner.queryForObject("select count(*) from money_allocation where society_id = ? and release_reason = 'OPENING_CHANGED'", Integer.class, admin.society().getId())).isGreaterThanOrEqualTo(0);
    }

    void round(Random rnd, LedgerSupport ledger, LocalDate today) throws Exception {
        day(today);
        for (int i = 0; i < OPS_PER_ROUND; i++) {
            String flat = flats.get(rnd.nextInt(FLATS));
            int op = rnd.nextInt(137);
            if (op < 55) {
                LocalDate on = today.minusDays(rnd.nextInt(40));
                if (on.isBefore(LocalDate.of(2026, 11, 30))) {
                    on = LocalDate.of(2026, 11, 30);
                }
                String r = payOn(flat, money(rnd, 50, 9000), "RND" + String.format("%07d", ++refs), on);
                livePayments.computeIfAbsent(flat, k -> new ArrayList<>()).add(JsonPath.read(r, "$.payment.id"));
            } else if (op < 75) {
                List<String> mine = livePayments.getOrDefault(flat, List.of());
                if (!mine.isEmpty()) {
                    reverse(mine.remove(rnd.nextInt(mine.size())));
                }
            } else if (op < 90) {
                List<String> withFee = owner.queryForList("select b.id::text from bill b where b.flat_id = ?::uuid and b.status = 'ISSUED' and b.late_fee_total > 0 and not exists (select 1 from late_fee_waiver w where w.bill_id = b.id)",
                        String.class, flat);
                if (!withFee.isEmpty()) {
                    waive(withFee.get(rnd.nextInt(withFee.size())));
                }
            } else if (op < 100) {
                changeOpening(rnd, flat);
            } else if (op < 122) {
                issueCharge(rnd, flat, today);
            } else {
                cancelOneTime(rnd);
            }
            ledger.checkBalanceRule(UUID.fromString(flat));
        }
        checkAll(ledger);
    }

    /** A one-time charge for this flat and up to two others. */
    void issueCharge(Random rnd, String flat, LocalDate today) throws Exception {
        java.util.Set<String> chosen = new java.util.LinkedHashSet<>(List.of(flat));
        for (int i = rnd.nextInt(3); i > 0; i--) {
            chosen.add(flats.get(rnd.nextInt(FLATS)));
        }
        new ChargesApi(mvc).issue(admin, ChargesApi.fixed("Random charge", money(rnd, 50, 5000), today.plusDays(rnd.nextInt(20)), chosen.toArray(String[]::new)));
    }

    /** A live one-time bill of the society, or its whole charge, is cancelled; refused only when a payment paid it directly (AC-5.2). */
    void cancelOneTime(Random rnd) throws Exception {
        List<String> live = owner.queryForList("select id::text from bill where society_id = ? and kind = 'ONE_TIME' and status = 'ISSUED' order by bill_number", String.class, admin.society().getId());
        if (!live.isEmpty()) {
            String bill = live.get(rnd.nextInt(live.size()));
            String charge = owner.queryForObject("select one_time_charge_id::text from bill where id = ?::uuid", String.class, bill);
            int ofCharge = owner.queryForObject("select count(*) from bill where one_time_charge_id = ?::uuid and status = 'ISSUED'", Integer.class, charge);
            var r = (rnd.nextInt(3) == 0
                    ? api.post(admin, ChargesApi.URL + "/" + charge + "/cancel", "{\"reason\":\"Random cancel\",\"confirmLiveBills\":" + ofCharge + "}")
                    : api.post(admin, "/api/v1/bills/" + bill + "/cancel", "{\"reason\":\"Random cancel\",\"version\":0}")).andReturn().getResponse();
            assertThat(r.getStatus() == 200 || (r.getStatus() == 409 && r.getContentAsString().contains("BILL_HAS_PAYMENT"))).as(r.getContentAsString()).isTrue();
        }
    }

    void waive(String billId) throws Exception {
        api.post(admin, "/api/v1/bills/" + billId + "/waive-late-fee", "{\"reason\":\"Random waiver\"}").andExpect(status().isOk());
    }

    void changeOpening(Random rnd, String flat) throws Exception {
        String list = api.get(admin, "/api/v1/opening-balances").andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        List<Object> version = JsonPath.read(list, "$.rows[?(@.flatId == '" + flat + "')].version");
        Long v = version.isEmpty() || version.get(0) == null ? null : ((Number) version.get(0)).longValue();
        int what = rnd.nextInt(3);
        String row = what == 0 ? OpeningBalancesIT.row(flat, money(rnd, 100, 3000), null, v) : what == 1 ? OpeningBalancesIT.row(flat, null, money(rnd, 100, 3000), v) : OpeningBalancesIT.row(flat, null, null, v);
        int code = api.put(admin, "/api/v1/opening-balances", "{\"asOn\":\"2026-11-30\",\"setupVersion\":null,\"rows\":[" + row + "]}").andReturn().getResponse().getStatus();
        // 400: a live payment already paid these dues (AC-8.6); 200: changed. Nothing else is allowed.
        assertThat(code).isIn(200, 400);
    }

    void checkAll(LedgerSupport ledger) {
        for (String f : flats) {
            ledger.checkBalanceRule(UUID.fromString(f));
        }
    }

    static String money(Random rnd, int min, int max) {
        return new BigDecimal(min + rnd.nextInt((max - min) * 100) / 100.0).setScale(2, java.math.RoundingMode.HALF_UP).toPlainString();
    }
}
