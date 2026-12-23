package com.hsp.billing;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.billing.service.BillingAutoRun.Outcome;
import com.hsp.billing.service.BillingAutoRunJob;
import com.jayway.jsonpath.JsonPath;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.stream.IntStream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockHttpServletResponse;

/** F-006 AC-2.4, 2.5 (ten rounds each): the same request twice, a charge and a manual or automatic bill run, a payment at the same moment. */
class OneTimeChargeConcurrencyIT extends OneTimeSupport {

    private static final int ROUNDS = 10;
    private static final YearMonth DEC = YearMonth.of(2026, 12);

    @Autowired BillingAutoRunJob job;
    private final ExecutorService pool = Executors.newFixedThreadPool(2);

    @AfterEach
    void stop() {
        pool.shutdownNow();
    }

    private <A, B> Object[] both(Callable<A> a, Callable<B> b) throws Exception {
        CountDownLatch go = new CountDownLatch(1);
        Future<A> fa = pool.submit(() -> {
            go.await();
            return a.call();
        });
        Future<B> fb = pool.submit(() -> {
            go.await();
            return b.call();
        });
        go.countDown();
        return new Object[] {fa.get(), fb.get()};
    }

    private void newSociety(int round) throws Exception {
        society("CC" + round, 3, "500.00", TODAY, DEC, OFF);
        useCharges();
    }

    /** Numbers 1..n with no gap and no repeat, and BR-5 for every flat. */
    private void numbersAndBalances(int bills, int round) throws Exception {
        assertThat(owner.queryForList("select number_in_year from bill where society_id = ? order by 1", Integer.class, societyId())).as("round %d", round)
                .containsExactlyElementsOf(IntStream.rangeClosed(1, bills).boxed().toList());
        assertThat(lastNumber()).as("round %d", round).isEqualTo(bills);
        for (String flat : flats) {
            Br5Check.check(owner, account(flat), flat, "round " + round);
        }
    }

    @Test
    void sameRequestTwice() throws Exception {
        for (int round = 1; round <= ROUNDS; round++) {
            newSociety(round);
            String form = ChargesApi.fixed("Lift repair", "100.00", DUE);
            String token = charges.token(admin, form);
            String key = UUID.randomUUID().toString();
            Callable<MockHttpServletResponse> send = () -> charges.issue(admin, key, form, token).andReturn().getResponse();
            Object[] out = both(send, send);
            MockHttpServletResponse a = (MockHttpServletResponse) out[0];
            MockHttpServletResponse b = (MockHttpServletResponse) out[1];
            assertThat(List.of(a.getStatus(), b.getStatus())).as("round %d", round).contains(201).allMatch(c -> c == 200 || c == 201 || c == 409).doesNotHaveDuplicates();
            assertThat(count("one_time_charge")).as("round %d", round).isEqualTo(1);
            String id = owner.queryForObject("select id::text from one_time_charge where society_id = ?", String.class, societyId());
            for (MockHttpServletResponse r : List.of(a, b)) {
                if (r.getStatus() == 409) { // R-1: waited more than 3 seconds; sent again it gets the charge
                    assertThat(r.getContentAsString()).contains("BILLING_BUSY");
                    charges.issue(admin, key, form, token).andExpect(status().isOk()).andExpect(jsonPath("$.id").value(id));
                } else {
                    assertThat((String) JsonPath.read(r.getContentAsString(), "$.id")).isEqualTo(id);
                }
            }
            numbersAndBalances(3, round);
        }
    }

    @Test
    void withBillRun() throws Exception {
        for (int round = 1; round <= ROUNDS; round++) {
            newSociety(round);
            String form = ChargesApi.fixed("Lift repair", "100.00", DUE);
            String token = charges.token(admin, form);
            String key = UUID.randomUUID().toString();
            String month = "{\"month\":\"" + DEC + "\"}";
            Object[] out = both(() -> charges.issue(admin, key, form, token).andReturn().getResponse().getStatus(), () -> api.post(admin, "/api/v1/bill-runs", month).andReturn().getResponse().getStatus());
            assertThat(out).as("round %d", round).allMatch(c -> c.equals(201) || c.equals(409)).contains(201);
            if (out[0].equals(409)) {
                charges.issue(admin, key, form, token).andExpect(status().isCreated());
            }
            if (out[1].equals(409)) {
                run(DEC);
            }
            assertThat(count("bill", "kind = 'MONTHLY'")).isEqualTo(3);
            numbersAndBalances(6, round);
        }
    }

    @Test
    void withAutoRun() throws Exception {
        for (int round = 1; round <= ROUNDS; round++) {
            newSociety(round);
            owner.update("update billing_settings set auto_billing = true where society_id = ?", societyId());
            String form = ChargesApi.fixed("Lift repair", "100.00", DUE);
            String token = charges.token(admin, form);
            String key = UUID.randomUUID().toString();
            Object[] out = both(() -> charges.issue(admin, key, form, token).andReturn().getResponse().getStatus(), () -> job.runOnce().get(societyId()).name());
            assertThat(out[0]).as("round %d", round).isIn(201, 409);
            if (out[0].equals(409)) {
                charges.issue(admin, key, form, token).andExpect(status().isCreated());
            }
            if (out[1].equals(Outcome.BUSY.name())) { // E-9: the job tries again at its next check
                assertThat(job.runOnce().get(societyId()).name()).isEqualTo("DONE");
            }
            assertThat(count("bill", "kind = 'MONTHLY'")).as("round %d", round).isEqualTo(3);
            numbersAndBalances(6, round);
        }
    }

    @Test
    void withAPayment() throws Exception {
        for (int round = 1; round <= ROUNDS; round++) {
            newSociety(round);
            String form = ChargesApi.fixed("Lift repair", "100.00", DUE);
            String token = charges.token(admin, form);
            String key = UUID.randomUUID().toString();
            String payment = PaymentsApi.form(flats.get(0), "40.00", "UPI", TODAY, "CHARGEPAY" + round, null, null, null, "Asha Patil", null);
            Object[] out = both(() -> charges.issue(admin, key, form, token).andReturn().getResponse().getStatus(), () -> api.pay(admin, payment).andReturn().getResponse().getStatus());
            assertThat(out).as("round %d", round).containsOnly(201);
            numbersAndBalances(3, round);
            assertThat(owner.queryForObject("select outstanding from flat_due where flat_id = ?::uuid", java.math.BigDecimal.class, flats.get(0))).isEqualByComparingTo("60.00");
        }
    }

    @Test
    void busyKeepsNothing() throws Exception {
        newSociety(99);
        String form = ChargesApi.fixed("Lift repair", "100.00", LocalDate.of(2027, 1, 7));
        String token = charges.token(admin, form);
        String key = UUID.randomUUID().toString();
        whileBillingIsBusy(() -> {
            charges.issue(admin, key, form, token).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("BILLING_BUSY"));
            charges.preview(admin, form).andExpect(status().isOk()); // a preview needs no lock
            return null;
        });
        nothingOfAChargeWasSaved();
        assertThat(lastNumber()).isZero();
        charges.issue(admin, key, form, token).andExpect(status().isCreated());
    }
}
