package com.hsp.billing;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.billing.repository.PaymentRepository;
import com.hsp.billing.service.BillingLock;
import com.hsp.billing.service.DuesLedger;
import com.hsp.billing.service.NumberSeries;
import com.hsp.common.security.Role;
import com.hsp.common.testsupport.AbstractIntegrationTest;
import com.hsp.common.testsupport.OwnerJdbc;
import com.hsp.common.testsupport.TestLogin;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * F-005 T-4 (AC-4.3, 7.4, 7.5, 7.6, 7.9): a bill opens a due and uses an advance at once; a bill that got money from a payment cannot be
 * cancelled until the payment is reversed; a bill settled from an advance can, and the money comes back; cancelling a month is all or
 * nothing; a flat with billing history cannot be deleted.
 */
class BillSettlementIT extends AbstractIntegrationTest {

    @Autowired MockMvc mvc;
    @Autowired TestLogin login;
    @Autowired TransactionTemplate tx;
    @Autowired BillingLock lock;
    @Autowired NumberSeries numbers;
    @Autowired PaymentRepository payments;
    @Autowired DuesLedger ledger;
    final JdbcTemplate owner = OwnerJdbc.template();

    static final LocalDate TODAY = LocalDate.now(ZoneId.of("Asia/Kolkata"));

    record S(LoggedIn admin, BillingApi api, String f1, String f2, LedgerSupport ledger) {
        UUID society() {
            return admin.society().getId();
        }

        UUID member() {
            return admin.member().getId();
        }
    }

    /** Two flats, one head (₹2,337.50 for 850 sq.ft. at 2.75), settings; nothing generated yet. */
    S society(String wingCode) throws Exception {
        LoggedIn admin = login.active(Set.of(Role.SOCIETY_ADMIN));
        BillingApi api = new BillingApi(mvc);
        String wing = api.wing(admin, wingCode);
        String f1 = api.flat(admin, wing, "1");
        String f2 = api.flat(admin, wing, "2");
        api.head(admin, "Maintenance", "PER_SQFT", "ALL_FLATS", 1, "2.75", null, null);
        BillsApiSupport.settings(api, admin);
        return new S(admin, api, f1, f2, new LedgerSupport(tx, lock, numbers, payments, ledger, owner));
    }

    BigDecimal dec(String sql, Object... args) {
        return owner.queryForObject(sql, BigDecimal.class, args);
    }

    String billOf(S s, String flat) {
        return owner.queryForObject("select id::text from bill where flat_id = ?::uuid and status = 'ISSUED'", String.class, flat);
    }

    @Test
    void everyBillOpensADue() throws Exception {
        S s = society("SA");
        BillsApiSupport.generate(s.api(), s.admin());
        assertThat(owner.queryForObject("select count(*) from flat_due where society_id = ? and kind = 'BILL'", Integer.class, s.society())).isEqualTo(2);
        assertThat(dec("select outstanding from flat_due where flat_id = ?::uuid", s.f1())).isEqualByComparingTo("2337.50");
        assertThat(dec("select charges_paid from flat_due where flat_id = ?::uuid", s.f1())).isEqualByComparingTo("0");
        s.ledger().checkBalanceRule(UUID.fromString(s.f1()));
    }

    @Test
    void advanceUsedByTheRunThatMakesTheBill() throws Exception {
        S s = society("SB");
        s.ledger().pay(s.society(), s.member(), s.f1(), "1000.00", TODAY);
        assertThat(dec("select remaining from flat_credit where flat_id = ?::uuid", s.f1())).isEqualByComparingTo("1000.00");
        BillsApiSupport.generate(s.api(), s.admin());
        assertThat(dec("select outstanding from flat_due where flat_id = ?::uuid", s.f1())).isEqualByComparingTo("1337.50");
        assertThat(dec("select remaining from flat_credit where flat_id = ?::uuid", s.f1())).isEqualByComparingTo("0");
        assertThat(s.ledger().allocations(UUID.fromString(s.f1()))).hasSize(1);
        assertThat(s.ledger().allocations(UUID.fromString(s.f1())).get(0)).containsEntry("origin", "ADVANCE");
        assertThat(dec("select outstanding from flat_due where flat_id = ?::uuid", s.f2())).isEqualByComparingTo("2337.50");
        s.ledger().checkBalanceRule(UUID.fromString(s.f1()));
        s.ledger().checkBalanceRule(UUID.fromString(s.f2()));
    }

    @Test
    void refusedWithADirectPaymentAndAllowedAfterTheReversal() throws Exception {
        S s = society("SC");
        BillsApiSupport.generate(s.api(), s.admin());
        UUID payment = s.ledger().pay(s.society(), s.member(), s.f1(), "500.00", TODAY);
        assertThat(s.ledger().allocations(UUID.fromString(s.f1())).get(0)).containsEntry("origin", "PAYMENT");
        String bill = billOf(s, s.f1());
        String number = owner.queryForObject("select bill_number from bill where id = ?::uuid", String.class, bill);
        s.api().post(s.admin(), "/api/v1/bills/" + bill + "/cancel", "{\"reason\":\"Wrong owner name\",\"version\":0}").andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("BILL_HAS_PAYMENT")).andExpect(jsonPath("$.billNumber").value(number));
        assertThat(owner.queryForObject("select status from bill where id = ?::uuid", String.class, bill)).isEqualTo("ISSUED");
        s.ledger().reverse(s.society(), s.member(), payment);
        // the reversal released the money, but the bill had a payment: it can be cancelled now because that payment is no longer live
        s.api().post(s.admin(), "/api/v1/bills/" + bill + "/cancel", "{\"reason\":\"Wrong owner name\",\"version\":0}").andExpect(status().isOk());
        assertThat(owner.queryForObject("select voided_at is not null from flat_due where bill_id = ?::uuid", Boolean.class, bill)).isTrue();
        s.ledger().checkBalanceRule(UUID.fromString(s.f1()));
    }

    @Test
    void releasedMoneyOfAPaymentStillBlocksTheCancel() throws Exception {
        S s = society("SD");
        BillsApiSupport.generate(s.api(), s.admin());
        s.ledger().pay(s.society(), s.member(), s.f1(), "100.00", TODAY);
        // as a waiver would: the allocation is released, the payment is still live (trap 9)
        owner.update("update money_allocation set released_at = now(), release_reason = 'LATE_FEE_WAIVED' where flat_id = ?::uuid", s.f1());
        owner.update("update flat_due set charges_paid = 0, outstanding = charges where flat_id = ?::uuid", s.f1());
        owner.update("update flat_credit set used = 0, remaining = amount where flat_id = ?::uuid", s.f1());
        s.api().post(s.admin(), "/api/v1/bills/" + billOf(s, s.f1()) + "/cancel", "{\"reason\":\"Wrong owner name\",\"version\":0}").andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("BILL_HAS_PAYMENT"));
    }

    @Test
    void aBillPaidOnlyFromAnAdvanceCanBeCancelledAndTheMoneyComesBack() throws Exception {
        S s = society("SE");
        s.ledger().pay(s.society(), s.member(), s.f1(), "5000.00", TODAY);
        BillsApiSupport.generate(s.api(), s.admin());
        assertThat(dec("select remaining from flat_credit where flat_id = ?::uuid", s.f1())).isEqualByComparingTo("2662.50");
        assertThat(dec("select outstanding from flat_due where flat_id = ?::uuid", s.f1())).isEqualByComparingTo("0");
        s.api().post(s.admin(), "/api/v1/bills/" + billOf(s, s.f1()) + "/cancel", "{\"reason\":\"Wrong owner name\",\"version\":0}").andExpect(status().isOk());
        assertThat(dec("select remaining from flat_credit where flat_id = ?::uuid", s.f1())).isEqualByComparingTo("5000.00");
        assertThat(s.ledger().allocations(UUID.fromString(s.f1()))).allSatisfy(a -> assertThat(a.get("release_reason")).isEqualTo("BILL_CANCELLED"));
        s.ledger().checkBalanceRule(UUID.fromString(s.f1()));
        // generating the month again uses the advance again
        BillsApiSupport.generate(s.api(), s.admin());
        assertThat(dec("select remaining from flat_credit where flat_id = ?::uuid", s.f1())).isEqualByComparingTo("2662.50");
        s.ledger().checkBalanceRule(UUID.fromString(s.f1()));
    }

    @Test
    void cancellingAMonthIsAllOrNothing() throws Exception {
        S s = society("SF");
        BillsApiSupport.generate(s.api(), s.admin());
        s.ledger().pay(s.society(), s.member(), s.f2(), "300.00", TODAY);
        String m = BillsApiSupport.now().toString();
        s.api().post(s.admin(), "/api/v1/bills/cancel-month", "{\"month\":\"" + m + "\",\"confirmMonth\":\"" + m + "\",\"reason\":\"Rates were wrong\"}")
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("BILL_HAS_PAYMENT"));
        assertThat(owner.queryForObject("select count(*) from bill where society_id = ? and status = 'ISSUED'", Integer.class, s.society())).isEqualTo(2);
        assertThat(owner.queryForObject("select count(*) from flat_due where society_id = ? and voided_at is null", Integer.class, s.society())).isEqualTo(2);
    }

    @Test
    void aMonthIsCancelledInOneStepSoFreedMoneyDoesNotGoToAnotherCancelledBill() throws Exception {
        S s = society("SG");
        // the flat has an advance; the month's bill is settled from it; both bills of the month are cancelled together
        s.ledger().pay(s.society(), s.member(), s.f1(), "9000.00", TODAY);
        BillsApiSupport.generate(s.api(), s.admin());
        String m = BillsApiSupport.now().toString();
        s.api().post(s.admin(), "/api/v1/bills/cancel-month", "{\"month\":\"" + m + "\",\"confirmMonth\":\"" + m + "\",\"reason\":\"Rates were wrong\"}").andExpect(status().isOk());
        assertThat(dec("select remaining from flat_credit where flat_id = ?::uuid", s.f1())).isEqualByComparingTo("9000.00");
        assertThat(owner.queryForObject("select count(*) from money_allocation where flat_id = ?::uuid and released_at is null", Integer.class, s.f1())).isZero();
        s.ledger().checkBalanceRule(UUID.fromString(s.f1()));
        s.ledger().checkBalanceRule(UUID.fromString(s.f2()));
    }

    @Test
    void aFlatWithBillingHistoryCannotBeDeleted() throws Exception {
        S s = society("SH");
        // a third and fourth flat: one with a payment only, one with nothing
        String wing = owner.queryForObject("select wing_id::text from flat where id = ?::uuid", String.class, s.f1());
        BillsApiSupport.generate(s.api(), s.admin());
        String f3 = s.api().flat(s.admin(), wing, "3"); // made after the run: no bill, only a payment
        String f4 = s.api().flat(s.admin(), wing, "4"); // made after the run: nothing at all
        s.ledger().pay(s.society(), s.member(), f3, "10.00", TODAY);
        s.api().delete(s.admin(), "/api/v1/flats/" + f3 + "?version=" + s.api().flatVersion(s.admin(), f3)).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("FLAT_HAS_BILLING_HISTORY")).andExpect(jsonPath("$.flatLabel").value("SH-3"));
        s.api().delete(s.admin(), "/api/v1/flats/" + s.f1() + "?version=" + s.api().flatVersion(s.admin(), s.f1())).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("FLAT_HAS_BILLING_HISTORY"));
        s.api().delete(s.admin(), "/api/v1/flats/" + f4 + "?version=" + s.api().flatVersion(s.admin(), f4)).andExpect(status().isNoContent());
    }

    @Test
    void aClearedOpeningBalanceAndACancelledBillStillBlockTheDelete() throws Exception {
        S s = society("SJ");
        String wing = owner.queryForObject("select wing_id::text from flat where id = ?::uuid", String.class, s.f1());
        String f3 = s.api().flat(s.admin(), wing, "3");
        // a cleared opening balance: its row is soft-deleted and its due voided
        UUID ob = UUID.randomUUID();
        owner.update("insert into opening_balance (id, society_id, created_at, created_by, updated_at, updated_by, deleted_at, deleted_by, flat_id, kind, amount)"
                + " values (?, ?, now(), 't', now(), 't', now(), 't', ?::uuid, 'DUES', 100.00)", ob, s.society(), f3);
        owner.update("insert into flat_due (id, society_id, created_at, created_by, updated_at, updated_by, flat_id, kind, opening_balance_id, due_date, charges, outstanding, voided_at)"
                + " values (?, ?, now(), 't', now(), 't', ?::uuid, 'OPENING', ?, current_date, 100.00, 100.00, now())", UUID.randomUUID(), s.society(), f3, ob);
        s.api().delete(s.admin(), "/api/v1/flats/" + f3 + "?version=" + s.api().flatVersion(s.admin(), f3)).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("FLAT_HAS_BILLING_HISTORY"));
        BillsApiSupport.generate(s.api(), s.admin());
        s.api().post(s.admin(), "/api/v1/bills/" + billOf(s, s.f2()) + "/cancel", "{\"reason\":\"Wrong owner name\",\"version\":0}").andExpect(status().isOk());
        s.api().delete(s.admin(), "/api/v1/flats/" + s.f2() + "?version=" + s.api().flatVersion(s.admin(), s.f2())).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("FLAT_HAS_BILLING_HISTORY"));
        assertThat(List.of(s.f1(), s.f2())).hasSize(2);
    }
}
