package com.hsp.billing.service;

import com.hsp.billing.dto.BillDetails;
import com.hsp.billing.dto.CancelMonthResult;
import com.hsp.billing.entity.Bill;
import com.hsp.billing.entity.BillKind;
import com.hsp.billing.entity.BillStatus;
import com.hsp.billing.entity.OneTimeCharge;
import com.hsp.billing.repository.BillRepository;
import com.hsp.billing.repository.OneTimeChargeRepository;
import com.hsp.common.audit.AuditAction;
import com.hsp.common.audit.AuditLog;
import com.hsp.common.error.ErrorCode;
import com.hsp.common.error.FieldViolation;
import com.hsp.common.error.HspException;
import com.hsp.common.error.NotFoundException;
import com.hsp.common.security.CurrentUser;
import com.hsp.common.security.Permission;
import com.hsp.common.tenancy.SocietyContext;
import com.hsp.people.service.CallerCheck;
import com.hsp.society.service.SocietyService;
import java.time.Clock;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Cancel one bill, all live bills of a month (F-004 US-11, design 5.7) or all live bills of a one-time charge (F-006 US-5). A cancelled bill keeps its number; nothing else changes a bill (BR-12). */
@Service
public class BillCancelService {

    private final BillRepository bills;
    private final OneTimeChargeRepository charges;
    private final BillingLock lock;
    private final CallerCheck callers;
    private final AuditLog audit;
    private final Clock clock;
    private final List<BillCancellationPolicy> policies;
    private final BillMapper mapper;
    private final SocietyService societies;
    private final DuesLedger ledger;

    public BillCancelService(BillRepository bills, BillingLock lock, CallerCheck callers, AuditLog audit, Clock clock, List<BillCancellationPolicy> policies,
            BillMapper mapper, SocietyService societies, DuesLedger ledger, OneTimeChargeRepository charges) {
        this.charges = charges;
        this.bills = bills;
        this.lock = lock;
        this.callers = callers;
        this.audit = audit;
        this.clock = clock;
        this.policies = policies;
        this.mapper = mapper;
        this.societies = societies;
        this.ledger = ledger;
    }

    @Transactional
    public BillDetails cancel(CurrentUser caller, UUID id, String reason, Long version) {
        lock.acquire();
        callers.requireStillAllowed(caller, Permission.BILLING_MANAGE);
        Bill b = bills.findWithLinesById(id).orElseThrow(() -> new NotFoundException("Bill not found"));
        b.requireVersion(version);
        if (b.getStatus() != BillStatus.ISSUED) {
            throw new HspException(ErrorCode.BILL_ALREADY_CANCELLED, "Bill is already cancelled");
        }
        policies.forEach(p -> p.check(List.of(b)));
        doCancel(b, reason.strip(), caller, false);
        ledger.cancelBills(List.of(b));
        return mapper.details(b, societies.letterhead(SocietyContext.require()), null, true);
    }

    @Transactional
    public CancelMonthResult cancelMonth(CurrentUser caller, YearMonth month, YearMonth confirm, String reason) {
        if (!month.equals(confirm)) {
            throw new HspException(ErrorCode.VALIDATION_FAILED, "1 field(s) are invalid", List.of(new FieldViolation("confirmMonth", "validation.confirmMonth")), 1);
        }
        lock.acquire();
        callers.requireStillAllowed(caller, Permission.BILLING_MANAGE);
        LocalDate first = BillingCalendar.toDate(month);
        List<Bill> live = bills.findByBillingMonthAndStatusAndKind(first, BillStatus.ISSUED, BillKind.MONTHLY);
        cancelAll(live, reason.strip(), caller);
        return new CancelMonthResult(month, live.size());
    }

    /**
     * Every live bill of a one-time charge in one action, or none (F-006 AC-5.3, 5.4). {@code confirmLiveBills} is the number the user typed:
     * when it is no longer the number of live bills, somebody cancelled one in the meantime and nothing happens.
     */
    @Transactional
    public void cancelCharge(CurrentUser caller, UUID chargeId, String reason, int confirmLiveBills) {
        lock.acquire();
        callers.requireStillAllowed(caller, Permission.BILLING_MANAGE);
        OneTimeCharge charge = charges.findById(chargeId).orElseThrow(() -> new NotFoundException("Charge not found"));
        List<Bill> live = bills.findByOneTimeChargeIdAndStatus(chargeId, BillStatus.ISSUED);
        if (live.isEmpty()) {
            throw new HspException(ErrorCode.CHARGE_ALREADY_CANCELLED, "The charge has no live bill");
        }
        if (confirmLiveBills != live.size()) {
            throw new HspException(ErrorCode.VALIDATION_FAILED, "1 field(s) are invalid", List.of(new FieldViolation("confirmLiveBills", "validation.confirmBills")), 1);
        }
        cancelAll(live, reason.strip(), caller);
        charge.cancel(reason.strip(), clock.instant(), caller.memberId());
        charges.saveAndFlush(charge);
        Map<String, Object> d = new LinkedHashMap<>();
        d.put("reason", reason.strip());
        d.put("bills", live.size());
        audit.record(AuditAction.ONE_TIME_CHARGE_CANCELLED, charge.getSocietyId(), new AuditLog.Target("one_time_charge", chargeId), d);
    }

    /** All or none: every policy sees all bills in one call before the first one is cancelled. */
    private void cancelAll(List<Bill> live, String reason, CurrentUser caller) {
        policies.forEach(p -> p.check(live));
        live.forEach(b -> doCancel(b, reason, caller, true));
        ledger.cancelBills(live);
    }

    private void doCancel(Bill b, String reason, CurrentUser caller, boolean bulk) {
        b.cancel(reason, clock.instant(), caller.memberId());
        bills.saveAndFlush(b);
        Map<String, Object> d = new LinkedHashMap<>();
        d.put("billNumber", b.getBillNumber());
        if (b.getKind() == BillKind.MONTHLY) {
            d.put("month", BillingCalendar.toMonth(b.getBillingMonth()).toString());
        } else { // a one-time bill has no month (F-006 design 5.4); its title is free text and stays out of the audit row
            d.put("kind", b.getKind().name());
            d.put("chargeId", b.getOneTimeChargeId().toString());
        }
        d.put("flatLabel", b.getFlatLabel());
        d.put("reason", reason);
        d.put("bulk", bulk);
        audit.record(AuditAction.BILL_CANCELLED, b.getSocietyId(), new AuditLog.Target("bill", b.getId()), d);
    }
}
