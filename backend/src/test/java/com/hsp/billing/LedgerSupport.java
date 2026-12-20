package com.hsp.billing;

import com.hsp.billing.entity.Payment;
import com.hsp.billing.entity.PaymentMode;
import com.hsp.billing.entity.ReversalKind;
import com.hsp.billing.entity.SeriesKind;
import com.hsp.billing.repository.PaymentRepository;
import com.hsp.billing.service.BillingLock;
import com.hsp.billing.service.DuesLedger;
import com.hsp.billing.service.FinancialYear;
import com.hsp.billing.service.NumberSeries;
import com.hsp.common.tenancy.SocietyContext;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * TEST ONLY (F-005 T-4): records and reverses a payment the way {@code PaymentService} will, straight on the ledger, so that the
 * ledger and its rules can be tested before the API exists, and the balance rule BR-5 can be checked from the documents.
 */
public class LedgerSupport {

    private final TransactionTemplate tx;
    private final BillingLock lock;
    private final NumberSeries numbers;
    private final PaymentRepository payments;
    private final DuesLedger ledger;
    private final JdbcTemplate owner;

    public LedgerSupport(TransactionTemplate tx, BillingLock lock, NumberSeries numbers, PaymentRepository payments, DuesLedger ledger, JdbcTemplate owner) {
        this.tx = tx;
        this.lock = lock;
        this.numbers = numbers;
        this.payments = payments;
        this.ledger = ledger;
        this.owner = owner;
    }

    public UUID pay(UUID society, UUID memberId, String flat, String amount, LocalDate receivedOn) {
        UUID flatId = UUID.fromString(flat);
        Map<String, Object> f = owner.queryForMap("select f.wing_id as wing, w.code || '-' || f.number as label from flat f join wing w on w.id = f.wing_id where f.id = ?", flatId);
        LocalDate today = LocalDate.now(ZoneId.of("Asia/Kolkata"));
        String fy = FinancialYear.of(today);
        return SocietyContext.runAs(society, () -> tx.execute(s -> {
            lock.acquire();
            int n = numbers.take(SeriesKind.RECEIPT, fy, 1);
            Payment.Builder b = new Payment.Builder();
            b.flatId = flatId;
            b.wingId = (UUID) f.get("wing");
            b.flatLabel = (String) f.get("label");
            b.amount = new BigDecimal(amount);
            b.mode = PaymentMode.UPI;
            b.receivedOn = receivedOn;
            b.receiptDate = today;
            b.financialYear = fy;
            b.numberInYear = n;
            b.receiptNumber = "R/" + fy + "/" + String.format("%06d", n);
            b.reference = "REF" + String.format("%06d", n) + UUID.randomUUID().toString().replace("-", "").substring(0, 8).toUpperCase();
            b.receivedFrom = "Test Payer";
            b.recordedByMemberId = memberId;
            b.recordedByName = "Test Recorder";
            b.societyName = "Test Society";
            b.requestKey = UUID.randomUUID();
            b.requestHash = "0".repeat(64);
            Payment p = payments.saveAndFlush(b.build());
            ledger.addPayment(p);
            return p.getId();
        }));
    }

    public void reverse(UUID society, UUID memberId, UUID paymentId) {
        SocietyContext.runAs(society, () -> tx.executeWithoutResult(s -> {
            lock.acquire();
            Payment p = payments.findById(paymentId).orElseThrow();
            p.reverse(ReversalKind.PAYMENT_FAILED, "Cheque bounced", Instant.now(Clock.systemUTC()), memberId);
            payments.saveAndFlush(p);
            ledger.reversePayment(p);
        }));
    }

    /**
     * BR-5 for one flat, worked out from the DOCUMENTS and compared with the LEDGER:
     * dues - advance = opening dues - opening advance + live bills - waived late fees on live bills - live payments.
     */
    public void checkBalanceRule(UUID flat) {
        BigDecimal dues = owner.queryForObject("select coalesce(sum(outstanding), 0) from flat_due where flat_id = ? and voided_at is null", BigDecimal.class, flat);
        BigDecimal advance = owner.queryForObject("select coalesce(sum(remaining), 0) from flat_credit where flat_id = ? and voided_at is null", BigDecimal.class, flat);
        BigDecimal openingDues = owner.queryForObject("select coalesce(sum(amount), 0) from opening_balance where flat_id = ? and kind = 'DUES' and deleted_at is null", BigDecimal.class, flat);
        BigDecimal openingAdvance = owner.queryForObject("select coalesce(sum(amount), 0) from opening_balance where flat_id = ? and kind = 'ADVANCE' and deleted_at is null", BigDecimal.class, flat);
        BigDecimal bills = owner.queryForObject("select coalesce(sum(total), 0) from bill where flat_id = ? and status = 'ISSUED' and deleted_at is null", BigDecimal.class, flat);
        BigDecimal waived = owner.queryForObject("select coalesce(sum(d.late_fee_waived), 0) from flat_due d where d.flat_id = ? and d.voided_at is null and d.kind = 'BILL'", BigDecimal.class, flat);
        BigDecimal paid = owner.queryForObject("select coalesce(sum(amount), 0) from payment where flat_id = ? and status = 'RECORDED' and deleted_at is null", BigDecimal.class, flat);
        BigDecimal left = dues.subtract(advance);
        BigDecimal right = openingDues.subtract(openingAdvance).add(bills).subtract(waived).subtract(paid);
        if (left.compareTo(right) != 0) {
            throw new AssertionError("BR-5 broken for flat " + flat + ": dues " + dues + " - advance " + advance + " = " + left + " but the documents say " + right);
        }
        long both = owner.queryForObject("select count(*) from flat_due d where d.flat_id = ? and d.voided_at is null and d.outstanding > 0 and exists (select 1 from flat_credit c where c.flat_id = d.flat_id and c.voided_at is null and c.remaining > 0)", Long.class, flat);
        if (both != 0) {
            throw new AssertionError("BR-4 broken for flat " + flat + ": an advance and an open due at the same time");
        }
    }

    public List<Map<String, Object>> allocations(UUID flat) {
        return owner.queryForList("select a.part, a.origin, a.amount, a.released_at, a.release_reason, a.bill_id from money_allocation a where a.flat_id = ? order by a.created_at, a.id", flat);
    }
}
