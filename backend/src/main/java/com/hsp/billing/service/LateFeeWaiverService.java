package com.hsp.billing.service;

import com.hsp.billing.dto.BillDetails;
import com.hsp.billing.entity.Bill;
import com.hsp.billing.entity.BillStatus;
import com.hsp.billing.entity.LateFeeWaiver;
import com.hsp.billing.repository.BillRepository;
import com.hsp.billing.repository.LateFeeWaiverRepository;
import com.hsp.common.audit.AuditAction;
import com.hsp.common.audit.AuditLog;
import com.hsp.common.error.ErrorCode;
import com.hsp.common.error.HspException;
import com.hsp.common.error.NotFoundException;
import com.hsp.people.service.CallerCheck;
import com.hsp.common.security.CurrentUser;
import com.hsp.common.security.Permission;
import com.hsp.common.tenancy.SocietyContext;
import com.hsp.society.service.SocietyService;
import java.math.BigDecimal;
import java.time.Clock;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Waives the whole late fee of one bill (F-005 US-12, BR-13). Under the billing lock; the waiver is its own row and the bill is never
 * changed (trap 2). Money already paid to the late fee is released and used again by the ledger.
 */
@Service
public class LateFeeWaiverService {

    private final BillRepository bills;
    private final LateFeeWaiverRepository waivers;
    private final BillingLock lock;
    private final CallerCheck callers;
    private final DuesLedger ledger;
    private final AuditLog audit;
    private final Clock clock;
    private final BillMapper mapper;
    private final BillSettlements settlements;
    private final SocietyService societies;

    public LateFeeWaiverService(BillRepository bills, LateFeeWaiverRepository waivers, BillingLock lock, CallerCheck callers, DuesLedger ledger, AuditLog audit, Clock clock,
            BillMapper mapper, BillSettlements settlements, SocietyService societies) {
        this.bills = bills;
        this.waivers = waivers;
        this.lock = lock;
        this.callers = callers;
        this.ledger = ledger;
        this.audit = audit;
        this.clock = clock;
        this.mapper = mapper;
        this.settlements = settlements;
        this.societies = societies;
    }

    @Transactional
    public BillDetails waive(CurrentUser caller, UUID billId, String reason) {
        lock.acquireWaiting();
        callers.requireStillAllowed(caller, Permission.BILLING_MANAGE);
        Bill b = bills.findWithLinesById(billId).orElseThrow(() -> new NotFoundException("Bill not found"));
        if (b.getStatus() != BillStatus.ISSUED) {
            throw new HspException(ErrorCode.BILL_ALREADY_CANCELLED, "Bill is cancelled");
        }
        if (b.getLateFeeTotal().signum() == 0) {
            throw new HspException(ErrorCode.NO_LATE_FEE, "This bill has no late fee");
        }
        if (waivers.findByBillId(billId).isPresent()) {
            throw new HspException(ErrorCode.LATE_FEE_ALREADY_WAIVED, "The late fee of this bill is already waived");
        }
        BigDecimal amount = ledger.waiveLateFee(billId);
        waivers.saveAndFlush(new LateFeeWaiver(billId, amount, reason.strip(), clock.instant(), caller.memberId()));
        Map<String, Object> d = new LinkedHashMap<>();
        d.put("billNumber", b.getBillNumber());
        d.put("flatLabel", b.getFlatLabel());
        d.put("amount", amount.toPlainString());
        d.put("reason", reason.strip());
        audit.record(AuditAction.LATE_FEE_WAIVED, b.getSocietyId(), new AuditLog.Target("bill", b.getId()), d);
        return mapper.details(b, societies.letterhead(SocietyContext.require()), settlements.details(b, true), true);
    }
}
