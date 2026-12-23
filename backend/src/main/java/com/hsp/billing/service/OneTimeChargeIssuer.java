package com.hsp.billing.service;

import com.hsp.billing.entity.BillKind;
import com.hsp.billing.entity.BillingSettings;
import com.hsp.billing.entity.OneTimeCharge;
import com.hsp.billing.repository.BillingSettingsRepository;
import com.hsp.billing.repository.OneTimeChargeRepository;
import com.hsp.billing.service.ChargeService.ChargeText;
import com.hsp.billing.service.ChargeService.IssueOrigin;
import com.hsp.billing.service.ChargeService.IssueRequest;
import com.hsp.billing.service.OneTimeChargePlanner.ChargePlan;
import com.hsp.common.audit.AuditAction;
import com.hsp.common.audit.AuditLog;
import com.hsp.common.tenancy.SocietyContext;
import com.hsp.society.service.SocietyService;
import java.time.Clock;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Issues a planned one-time charge (F-006 C-1): the charge row, its bills with numbers and dues, one notification request per bill, and the audit row, in the caller's transaction
 * while the billing lock is held. It knows nothing of HTTP or previews, so a later feature (a facility booking) can charge one flat with it.
 */
@Service
public class OneTimeChargeIssuer {

    private final OneTimeChargeRepository charges;
    private final ChargeService engine;
    private final BillingLock lock;
    private final BillingSettingsRepository settings;
    private final SocietyService societies;
    private final AuditLog audit;
    private final Clock clock;
    private final BillingNotifications notifications;

    public OneTimeChargeIssuer(OneTimeChargeRepository charges, ChargeService engine, BillingLock lock, BillingSettingsRepository settings, SocietyService societies,
            AuditLog audit, Clock clock, BillingNotifications notifications) {
        this.notifications = notifications;
        this.charges = charges;
        this.engine = engine;
        this.lock = lock;
        this.settings = settings;
        this.societies = societies;
        this.audit = audit;
        this.clock = clock;
    }

    /**
     * @param requestKey saves the charge once (AC-2.4); the caller has checked under the lock that it is new
     * @throws BillingFailure when the engine stops; the caller's transaction must roll back
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public OneTimeCharge issue(ChargeCommand command, ChargePlan plan, UUID memberId, UUID requestKey, String requestHash) {
        lock.requireHeld();
        OneTimeCharge c = new OneTimeCharge();
        c.setTitle(command.title());
        c.setCategory(command.category());
        c.setDescription(command.description());
        c.setMethod(command.method());
        c.setRate(command.rate());
        c.setAppliesTo(command.appliesTo());
        c.setChargeDate(plan.chargeDate());
        c.setDueDate(plan.dueDate());
        c.setFlatCount(plan.drafts().size());
        c.setTotal(plan.total());
        c.setIssuedAt(clock.instant());
        c.setIssuedByMemberId(memberId);
        c.setRequestKey(requestKey);
        c.setRequestHash(requestHash);
        charges.saveAndFlush(c); // trap 9: the bills point at this row
        // Settings may not exist (E-10): then no society note and no late-fee rule. The rule must be passed here, or a late bill never gets a fee (trap 4).
        BillingSettings s = settings.findFirstBy().orElse(null);
        engine.issue(IssueOrigin.charge(c.getId()), new IssueRequest(BillKind.ONE_TIME, null, plan.chargeDate(), plan.dueDate(), s == null ? null : s.getBillNote(),
                societies.areaBasisOf(SocietyContext.require()), plan.drafts(), BillingPlanner.ruleOf(s), new ChargeText(command.title(), command.category(), command.description())));
        notifications.chargeIssued(c.getId(), c.getTitle(), c.getDueDate());
        Map<String, Object> d = new LinkedHashMap<>();
        d.put("title", c.getTitle());
        d.put("category", c.getCategory().name());
        d.put("method", c.getMethod().name());
        d.put("rate", c.getRate().toPlainString());
        d.put("appliesTo", c.getAppliesTo().name());
        d.put("flatCount", c.getFlatCount());
        d.put("total", c.getTotal().toPlainString());
        d.put("dueDate", c.getDueDate().toString());
        audit.record(AuditAction.ONE_TIME_CHARGE_ISSUED, c.getSocietyId(), new AuditLog.Target("one_time_charge", c.getId()), d);
        return c;
    }
}
