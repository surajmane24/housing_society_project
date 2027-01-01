package com.hsp.billing;

import static org.assertj.core.api.Assertions.assertThat;

import com.jayway.jsonpath.JsonPath;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.ResultActions;

/**
 * F-012.1 T-12b (ADR-013, remark of 2027-01-01): a cancellation and a change of the billing set-up wait up to 3 seconds for the billing lock, like a payment. A manual bill run
 * does not wait. The test holds the lock, so nothing depends on the speed of the computer.
 */
class BillingWaitIT extends OneTimeSupport {

    private interface Change {
        ResultActions send() throws Exception;
    }

    private record Answer(int status, String body, long ms) {}

    private static Answer timed(Change change) throws Exception {
        long from = System.nanoTime();
        MockHttpServletResponse r = change.send().andReturn().getResponse();
        return new Answer(r.getStatus(), r.getContentAsString(), (System.nanoTime() - from) / 1_000_000);
    }

    /** The five places of the design, in an order in which each one works after the one before. */
    private Map<String, Change> changes() throws Exception {
        society("W", 2, "500.00", TODAY, java.time.YearMonth.of(2026, 12), null);
        useCharges();
        run(java.time.YearMonth.of(2026, 12));
        String charge = charges.issueId(admin, ChargesApi.fixed("Lift repair", "1000.00", DUE));
        String bill = owner.queryForObject("select id::text from bill where society_id = ? and kind = 'MONTHLY' and flat_id = ?::uuid", String.class, societyId(), flats.get(0));
        String head = owner.queryForObject("select id::text from charge_head where society_id = ?", String.class, societyId());
        Map<String, Change> changes = new LinkedHashMap<>();
        changes.put("cancel a bill", () -> api.post(admin, "/api/v1/bills/" + bill + "/cancel", "{\"reason\":\"Wrong flat chosen\",\"version\":0}"));
        changes.put("cancel a month", () -> api.post(admin, "/api/v1/bills/cancel-month", "{\"month\":\"2026-12\",\"confirmMonth\":\"2026-12\",\"reason\":\"Rates were wrong\"}"));
        changes.put("cancel a charge", () -> api.post(admin, ChargesApi.URL + "/" + charge + "/cancel", "{\"reason\":\"Issued by mistake\",\"confirmLiveBills\":2}"));
        changes.put("save the settings", () -> api.put(admin, "/api/v1/billing-settings",
                "{\"autoBilling\":false,\"firstBillingMonth\":\"2026-12\",\"billDay\":7,\"dueDays\":15,\"billNote\":null,\"version\":0}"));
        changes.put("switch a charge head off", () -> api.post(admin, "/api/v1/charge-heads/" + head + "/deactivate", "{\"version\":0}"));
        return changes;
    }

    private String everything() {
        return owner.queryForList("select id, status, version from bill where society_id = ? order by id", societyId()).toString()
                + owner.queryForList("select bill_day, version from billing_settings where society_id = ?", societyId())
                + owner.queryForList("select active, version from charge_head where society_id = ?", societyId()) + count("audit_log") + count("bill_run") + count("one_time_charge", "cancelled_at is not null");
    }

    @Test
    void whoWaitsTooLongIsToldAndNothingIsChanged() throws Exception {
        Map<String, Change> changes = changes();
        String before = everything();
        whileBillingIsBusy(() -> {
            for (Map.Entry<String, Change> c : changes.entrySet()) {
                Answer a = timed(c.getValue());
                assertThat(a.status()).as(c.getKey()).isEqualTo(409);
                assertThat((String) JsonPath.read(a.body(), "$.code")).as(c.getKey()).isEqualTo("BILLING_BUSY");
                assertThat(a.ms()).as(c.getKey() + " waits").isBetween(2_900L, 10_000L);
            }
            Answer run = timed(() -> api.post(admin, "/api/v1/bill-runs", "{\"month\":\"2026-12\"}"));
            assertThat((String) JsonPath.read(run.body(), "$.code")).isEqualTo("BILLING_BUSY");
            assertThat(run.ms()).as("a manual run answers at once").isLessThan(2_000);
            return null;
        });
        assertThat(everything()).isEqualTo(before);
        for (Map.Entry<String, Change> c : changes.entrySet()) {
            assertThat(timed(c.getValue()).status()).as(c.getKey() + " later").isEqualTo(200);
        }
    }

    @Test
    void whoWaitsGetsTheLockWhenItIsFree() throws Exception {
        for (Map.Entry<String, Change> c : changes().entrySet()) {
            try (ExecutorService pool = Executors.newSingleThreadExecutor()) {
                CountDownLatch sent = new CountDownLatch(1);
                Future<?>[] answer = new Future<?>[1];
                whileBillingIsBusy(() -> {
                    answer[0] = pool.submit(() -> {
                        sent.countDown();
                        return timed(c.getValue());
                    });
                    sent.await();
                    Thread.sleep(600); // it waits now
                    assertThat(answer[0].isDone()).as(c.getKey() + " waits").isFalse();
                    return null;
                });
                assertThat(((Answer) answer[0].get(1, TimeUnit.MINUTES)).status()).as(c.getKey()).isEqualTo(200);
            }
        }
    }
}
