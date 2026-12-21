package com.hsp.billing;

import static org.assertj.core.api.Assertions.assertThat;

import com.hsp.billing.repository.PaymentRepository;
import com.hsp.billing.service.BillingLock;
import com.hsp.billing.service.DuesLedger;
import com.hsp.billing.service.NumberSeries;
import com.hsp.common.security.Role;
import com.hsp.common.testsupport.AbstractIntegrationTest;
import com.hsp.common.testsupport.OwnerJdbc;
import com.hsp.common.testsupport.TestLogin;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.support.TransactionTemplate;

/** F-005 AC-3.7, 3.8, 4.5, 5.4 (design 10.4, ten rounds each, in the normal build): two requests at the same moment. */
class PaymentConcurrencyIT extends AbstractIntegrationTest {

    static final int ROUNDS = 10;
    @Autowired MockMvc mvc;
    @Autowired TestLogin login;
    @Autowired TransactionTemplate tx;
    @Autowired BillingLock lock;
    @Autowired NumberSeries numbers;
    @Autowired PaymentRepository payments;
    @Autowired DuesLedger ledger;
    final JdbcTemplate owner = OwnerJdbc.template();

    record R(LoggedIn admin, PaymentsApi api, String flat) {}

    R society(String code, boolean billed) throws Exception {
        LoggedIn admin = login.active(Set.of(Role.SOCIETY_ADMIN));
        PaymentsApi api = new PaymentsApi(mvc);
        String flat = api.flat(admin, api.wing(admin, code), "1");
        api.head(admin, "Maintenance", "PER_SQFT", "ALL_FLATS", 1, "2.75", null, null);
        BillsApiSupport.settings(api, admin);
        if (billed) {
            BillsApiSupport.generate(api, admin);
        }
        return new R(admin, api, flat);
    }

    LedgerSupport support() {
        return new LedgerSupport(tx, lock, numbers, payments, ledger, owner);
    }

    <T> List<T> both(ExecutorService pool, Callable<T> a, Callable<T> b) throws Exception {
        CountDownLatch go = new CountDownLatch(1);
        Future<T> fa = pool.submit(() -> {
            go.await();
            return a.call();
        });
        Future<T> fb = pool.submit(() -> {
            go.await();
            return b.call();
        });
        go.countDown();
        return List.of(fa.get(), fb.get());
    }

    @Test
    void theSameFormTwiceAtOnceIsSavedOnce() throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            for (int r0 = 1; r0 <= ROUNDS; r0++) {
                final int round = r0;
                R r = society("CA" + round, true);
                String key = UUID.randomUUID().toString();
                String body = PaymentsApi.upi(r.flat(), "100.00", "SAMEFORM" + String.format("%04d", round));
                List<String[]> out = both(pool, () -> answer(r.api().pay(r.admin(), key, body).andReturn().getResponse()), () -> answer(r.api().pay(r.admin(), key, body).andReturn().getResponse()));
                // one 201 and one 200, or (if the wait for the lock ran out) a 409 busy; never two payments
                assertThat(out).as("round %d", round).allSatisfy(o -> assertThat(o[0]).isIn("200", "201", "409"));
                assertThat(out.stream().map(o -> o[0])).as("round %d", round).contains("201");
                assertThat(owner.queryForObject("select count(*) from payment where society_id = ?", Integer.class, r.admin().society().getId())).as("round %d", round).isEqualTo(1);
                out.stream().filter(o -> !o[0].equals("409")).forEach(o -> assertThat(o[1]).contains(owner.queryForObject("select id::text from payment where society_id = ?", String.class, r.admin().society().getId())));
                support().checkBalanceRule(UUID.fromString(r.flat()));
            }
        } finally {
            pool.shutdownNow();
        }
    }

    static String[] answer(org.springframework.mock.web.MockHttpServletResponse r) throws Exception {
        return new String[] {String.valueOf(r.getStatus()), r.getContentAsString()};
    }

    @Test
    void twoPaymentsForTheSameFlatAtOnce() throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            for (int r0 = 1; r0 <= ROUNDS; r0++) {
                final int round = r0;
                R r = society("CB" + round, true);
                List<Integer> codes = both(pool, () -> r.api().pay(r.admin(), PaymentsApi.upi(r.flat(), "1500.00", "TWOPAY" + round + "AAA")).andReturn().getResponse().getStatus(),
                        () -> r.api().pay(r.admin(), PaymentsApi.upi(r.flat(), "1500.00", "TWOPAY" + round + "BBB")).andReturn().getResponse().getStatus());
                assertThat(codes).as("round %d", round).allMatch(c -> c == 201 || c == 409);
                long saved = codes.stream().filter(c -> c == 201).count();
                assertThat(saved).as("round %d", round).isPositive();
                UUID soc = r.admin().society().getId();
                assertThat(owner.queryForList("select number_in_year from payment where society_id = ? order by 1", Integer.class, soc)).as("round %d receipt numbers", round)
                        .containsExactlyElementsOf(java.util.stream.IntStream.rangeClosed(1, (int) saved).boxed().toList());
                support().checkBalanceRule(UUID.fromString(r.flat()));
                assertThat(owner.queryForObject("select outstanding from flat_due where flat_id = ?::uuid", java.math.BigDecimal.class, r.flat())).as("round %d", round)
                        .isEqualByComparingTo(saved == 2 ? "0" : "837.50");
            }
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    void aPaymentAndABillRunAtOnce() throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            for (int r0 = 1; r0 <= ROUNDS; r0++) {
                final int round = r0;
                R r = society("CC" + round, false);
                List<Integer> codes = both(pool, () -> r.api().pay(r.admin(), PaymentsApi.upi(r.flat(), "1000.00", "RUNPAY" + round + "AAA")).andReturn().getResponse().getStatus(),
                        () -> r.api().post(r.admin(), "/api/v1/bill-runs", "{\"month\":\"" + BillsApiSupport.now() + "\"}").andReturn().getResponse().getStatus());
                assertThat(codes).as("round %d", round).allMatch(c -> c == 201 || c == 409);
                if (codes.get(1) == 409) {
                    BillsApiSupport.generate(r.api(), r.admin());
                }
                if (codes.get(0) == 409) {
                    r.api().pay(r.admin(), PaymentsApi.upi(r.flat(), "1000.00", "RUNPAY" + round + "AAA")).andReturn();
                }
                // whichever came first: the advance is used by the bill, or the payment settled the bill; never both an advance and a due
                support().checkBalanceRule(UUID.fromString(r.flat()));
                assertThat(owner.queryForObject("select outstanding from flat_due where flat_id = ?::uuid", java.math.BigDecimal.class, r.flat())).as("round %d", round).isEqualByComparingTo("1337.50");
            }
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    void twoReversalsOfOnePayment() throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            for (int r0 = 1; r0 <= ROUNDS; r0++) {
                final int round = r0;
                R r = society("CD" + round, true);
                String id = r.api().paymentId(r.admin(), r.flat(), "500.00", "TWOREV" + round + "AAA");
                String body = "{\"kind\":\"PAYMENT_FAILED\",\"reason\":\"Cheque bounced\",\"version\":0}";
                List<String[]> out = both(pool, () -> answer(r.api().post(r.admin(), "/api/v1/payments/" + id + "/reverse", body).andReturn().getResponse()),
                        () -> answer(r.api().post(r.admin(), "/api/v1/payments/" + id + "/reverse", body).andReturn().getResponse()));
                assertThat(out.stream().map(o -> o[0])).as("round %d", round).containsExactlyInAnyOrder("200", "409");
                assertThat(out.stream().filter(o -> o[0].equals("409")).findFirst().orElseThrow()[1]).contains("PAYMENT_ALREADY_REVERSED");
                assertThat(owner.queryForObject("select count(*) from audit_log where society_id = ? and action = 'PAYMENT_REVERSED'", Integer.class, r.admin().society().getId())).as("round %d", round).isEqualTo(1);
                support().checkBalanceRule(UUID.fromString(r.flat()));
            }
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    void aReversalAndANewPayment() throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            for (int r0 = 1; r0 <= ROUNDS; r0++) {
                final int round = r0;
                R r = society("CE" + round, true);
                String id = r.api().paymentId(r.admin(), r.flat(), "2000.00", "REVPAY" + round + "AAA");
                List<Integer> codes = both(pool, () -> r.api().post(r.admin(), "/api/v1/payments/" + id + "/reverse", "{\"kind\":\"PAYMENT_FAILED\",\"reason\":\"Cheque bounced\",\"version\":0}").andReturn().getResponse().getStatus(),
                        () -> r.api().pay(r.admin(), PaymentsApi.upi(r.flat(), "500.00", "REVPAY" + round + "BBB")).andReturn().getResponse().getStatus());
                assertThat(codes.get(0)).as("round %d", round).isIn(200, 409);
                assertThat(codes.get(1)).as("round %d", round).isIn(201, 409);
                support().checkBalanceRule(UUID.fromString(r.flat()));
            }
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    void aPaymentAndTheCancelOfTheBillItWouldSettle() throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            for (int r0 = 1; r0 <= ROUNDS; r0++) {
                final int round = r0;
                R r = society("CF" + round, true);
                String bill = owner.queryForObject("select id::text from bill where flat_id = ?::uuid", String.class, r.flat());
                List<Integer> codes = both(pool, () -> r.api().pay(r.admin(), PaymentsApi.upi(r.flat(), "500.00", "CANPAY" + round + "AAA")).andReturn().getResponse().getStatus(),
                        () -> r.api().post(r.admin(), "/api/v1/bills/" + bill + "/cancel", "{\"reason\":\"Wrong owner name\",\"version\":0}").andReturn().getResponse().getStatus());
                assertThat(codes.get(0)).as("round %d", round).isIn(201, 409);
                assertThat(codes.get(1)).as("round %d", round).isIn(200, 409);
                // never money on a cancelled bill
                assertThat(owner.queryForObject("select count(*) from money_allocation a join flat_due d on d.id = a.due_id where a.flat_id = ?::uuid and a.released_at is null and d.voided_at is not null",
                        Integer.class, r.flat())).as("round %d", round).isZero();
                support().checkBalanceRule(UUID.fromString(r.flat()));
            }
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    void aPaymentAndTheDeletionOfTheFlat() throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            for (int r0 = 1; r0 <= ROUNDS; r0++) {
                final int round = r0;
                R r = society("CG" + round, false);
                long version = r.api().flatVersion(r.admin(), r.flat());
                List<Integer> codes = both(pool, () -> r.api().pay(r.admin(), PaymentsApi.upi(r.flat(), "500.00", "DELPAY" + round + "AAA")).andReturn().getResponse().getStatus(),
                        () -> r.api().delete(r.admin(), "/api/v1/flats/" + r.flat() + "?version=" + version).andReturn().getResponse().getStatus());
                assertThat(codes.get(0)).as("round %d", round).isIn(201, 400, 409);
                assertThat(codes.get(1)).as("round %d", round).isIn(204, 409);
                // never a payment on a deleted flat
                boolean deleted = owner.queryForObject("select deleted_at is not null from flat where id = ?::uuid", Boolean.class, r.flat());
                int payments = owner.queryForObject("select count(*) from payment where flat_id = ?::uuid", Integer.class, r.flat());
                assertThat(deleted && payments > 0).as("round %d: a payment on a deleted flat", round).isFalse();
            }
        } finally {
            pool.shutdownNow();
        }
    }

}
