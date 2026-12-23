package com.hsp.billing;

import java.time.LocalDate;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

/** Base of the one-time charge tests: {@link TimeTravelSupport} plus the charge calls and the counts read as the table owner. */
abstract class OneTimeSupport extends TimeTravelSupport {

    static final LocalDate TODAY = LocalDate.of(2026, 12, 23);
    static final LocalDate DUE = LocalDate.of(2027, 1, 7);

    ChargesApi charges;

    /** Call after {@code society(…)}. */
    void useCharges() {
        charges = new ChargesApi(mvc);
    }

    UUID societyId() {
        return admin.society().getId();
    }

    int count(String table) {
        return count(table, "true");
    }

    int count(String table, String where) {
        return owner.queryForObject("select count(*) from " + table + " where society_id = ? and " + where, Integer.class, societyId());
    }

    /** The last bill number used, 0 when none was. */
    int lastNumber() {
        return owner.queryForObject("select coalesce(max(last_number), 0) from bill_sequence where society_id = ? and series = 'BILL'", Integer.class, societyId());
    }

    String oneTimeBill(String chargeId, String flat) {
        return owner.queryForObject("select id::text from bill where one_time_charge_id = ?::uuid and flat_id = ?::uuid", String.class, chargeId, flat);
    }

    void nothingOfAChargeWasSaved() {
        org.assertj.core.api.Assertions.assertThat(count("one_time_charge")).as("charges").isZero();
        org.assertj.core.api.Assertions.assertThat(count("bill", "kind = 'ONE_TIME'")).as("one-time bills").isZero();
        org.assertj.core.api.Assertions.assertThat(count("flat_due")).as("dues").isEqualTo(count("bill"));
        org.assertj.core.api.Assertions.assertThat(count("audit_log", "action = 'ONE_TIME_CHARGE_ISSUED'")).as("audit rows").isZero();
        org.assertj.core.api.Assertions.assertThat(count("notification_request", "type = 'CHARGE_ISSUED'")).as("notifications").isZero();
    }

    static JdbcTemplate jdbc() {
        return com.hsp.common.testsupport.OwnerJdbc.template();
    }

    @Autowired com.hsp.billing.service.BillingLock billingLock;
    @Autowired org.springframework.transaction.support.TransactionTemplate tx;

    /** Runs {@code body} while another transaction holds the billing lock of the society. */
    void whileBillingIsBusy(java.util.concurrent.Callable<Void> body) throws Exception {
        var held = new java.util.concurrent.CountDownLatch(1);
        var release = new java.util.concurrent.CountDownLatch(1);
        UUID society = societyId();
        var pool = java.util.concurrent.Executors.newSingleThreadExecutor();
        var holder = pool.submit(() -> com.hsp.common.tenancy.SocietyContext.runAs(society, () -> tx.execute(s -> {
            billingLock.acquire();
            held.countDown();
            try {
                release.await();
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            return null;
        })));
        try {
            held.await();
            body.call();
        } finally {
            release.countDown();
            holder.get();
            pool.shutdown();
        }
    }
}
