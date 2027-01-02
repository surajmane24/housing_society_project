package com.hsp.billing.service;

import com.hsp.billing.dto.PaymentCreate;
import com.hsp.billing.dto.PaymentDetails;
import com.hsp.billing.dto.PaymentResult;
import com.hsp.billing.entity.Payment;
import com.hsp.billing.entity.PaymentMode;
import com.hsp.billing.entity.PaymentStatus;
import com.hsp.billing.entity.ReversalKind;
import com.hsp.billing.entity.SeriesKind;
import com.hsp.billing.event.PaymentReversalStarts;
import com.hsp.billing.event.PaymentReversed;
import com.hsp.billing.repository.OpeningBalanceSetupRepository;
import com.hsp.billing.repository.PaymentRepository;
import com.hsp.common.audit.AuditAction;
import com.hsp.common.audit.AuditLog;
import com.hsp.common.error.ErrorCode;
import com.hsp.common.error.FieldViolation;
import com.hsp.common.error.HspException;
import com.hsp.common.error.NotFoundException;
import com.hsp.common.security.CurrentUser;
import com.hsp.common.security.Permission;
import com.hsp.common.tenancy.SocietyContext;
import com.hsp.common.time.BusinessTime;
import com.hsp.common.time.FinancialYear;
import com.hsp.common.web.RequestKeys;
import com.hsp.flat.service.FlatBillingFacts;
import com.hsp.flat.service.FlatBillingFacts.FlatRef;
import com.hsp.people.service.CallerCheck;
import com.hsp.people.service.ResidentAccessService;
import com.hsp.people.service.ResidentAccessService.MemberSummary;
import com.hsp.society.dto.Letterhead;
import com.hsp.society.service.SocietyService;
import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Records and reverses payments (F-005 US-3, US-5, design 5.5). Both are one transaction that reads nothing before it has the billing lock
 * (waiting up to 3 seconds; trap 13). It is the first statement, except that a reversal lets the bank statements take their lock before it
 * ({@link PaymentReversalStarts}; F-012.1 A-11). A payment is never edited: it is reversed once, with a reason.
 * All money changes go through {@link DuesLedger}; this class never touches a due or a credit itself.
 */
@Service
public class PaymentService {

    /** The saved payment, and whether this call created it (201) or the same form had been saved before (200). */
    public record Recorded(PaymentResult result, boolean created) {}

    private final BillingLock lock;
    private final CallerCheck callers;
    private final PaymentRepository payments;
    private final OpeningBalanceSetupRepository setups;
    private final FlatBillingFacts facts;
    private final SocietyService societies;
    private final ResidentAccessService access;
    private final NumberSeries numbers;
    private final DuesLedger ledger;
    private final PaymentViews views;
    private final AuditLog audit;
    private final Clock clock;
    private final LateFeeHints hints;
    private final BillingNotifications notifications;
    private final ApplicationEventPublisher events;

    public PaymentService(BillingLock lock, CallerCheck callers, PaymentRepository payments, OpeningBalanceSetupRepository setups, FlatBillingFacts facts, SocietyService societies,
            ResidentAccessService access, NumberSeries numbers, DuesLedger ledger, PaymentViews views, AuditLog audit, Clock clock, LateFeeHints hints,
            BillingNotifications notifications, ApplicationEventPublisher events) {
        this.events = events;
        this.hints = hints;
        this.notifications = notifications;
        this.lock = lock;
        this.callers = callers;
        this.payments = payments;
        this.setups = setups;
        this.facts = facts;
        this.societies = societies;
        this.access = access;
        this.numbers = numbers;
        this.ledger = ledger;
        this.views = views;
        this.audit = audit;
        this.clock = clock;
    }

    @Transactional
    public Recorded record(CurrentUser caller, String idempotencyKey, PaymentCreate form) {
        UUID key = RequestKeys.parse(idempotencyKey);
        lock.acquireWaiting();
        callers.requireStillAllowed(caller, Permission.PAYMENTS_MANAGE);
        PaymentCreate c = PaymentRules.clean(form);
        String hash = hash(c, caller.memberId());
        Payment known = payments.findByRequestKey(key).orElse(null);
        if (known != null) {
            if (known.getRequestHash().equals(hash)) {
                return new Recorded(new PaymentResult(views.committee(known), List.of()), false);
            }
            throw new HspException(ErrorCode.PAYMENT_ALREADY_SAVED, "The form key was used for another payment", List.of(), known.getReceiptNumber())
                    .with("receiptNumber", known.getReceiptNumber()).with("paymentId", known.getId());
        }
        LocalDate today = BusinessTime.today(clock);
        List<FieldViolation> problems = new ArrayList<>(PaymentRules.validate(c, today));
        FlatRef flat = facts.refs(List.of(c.flatId())).get(c.flatId());
        if (flat == null) {
            problems.add(new FieldViolation("flatId", "validation.flatNotFound"));
        }
        PaymentRules.require(problems);
        if (!c.confirmed()) {
            Payment same = sameReference(c);
            if (same != null) {
                throw new HspException(ErrorCode.PAYMENT_REFERENCE_USED, "The reference is already on receipt " + same.getReceiptNumber(), List.of(), same.getReceiptNumber(), same.getFlatLabel())
                        .with("receiptNumber", same.getReceiptNumber()).with("flatLabel", same.getFlatLabel()).with("paymentId", same.getId());
            }
        }
        String fy = FinancialYear.of(today);
        int number;
        try {
            number = numbers.take(SeriesKind.RECEIPT, fy, 1);
        } catch (NumberSeries.LimitReached e) {
            throw new HspException(ErrorCode.RECEIPT_NUMBER_LIMIT, "Receipt numbers are used up");
        }
        Letterhead head = societies.letterhead(SocietyContext.require());
        MemberSummary me = access.summaries(Set.of(caller.memberId()), false).get(caller.memberId());
        Payment.Builder b = new Payment.Builder();
        b.flatId = flat.flatId();
        b.wingId = flat.wingId();
        b.flatLabel = flat.label();
        b.amount = c.amount();
        b.mode = c.mode();
        b.receivedOn = c.receivedOn();
        b.receiptDate = today;
        b.financialYear = fy;
        b.numberInYear = number;
        b.receiptNumber = "R/" + fy + "/" + String.format("%06d", number);
        b.reference = c.reference();
        b.chequeNumber = c.chequeNumber();
        b.chequeDate = c.chequeDate();
        b.bankName = c.bankName();
        b.receivedFrom = c.receivedFrom();
        b.remark = c.remark();
        b.recordedByMemberId = caller.memberId();
        b.recordedByName = me == null ? "Unknown" : me.name();
        b.societyName = head.name();
        b.societyRegistrationNo = head.registrationNo();
        b.societyAddress = address(head);
        b.openingAsOn = setups.findFirstBy().map(s -> s.getAsOn()).orElse(null);
        b.requestKey = key;
        b.requestHash = hash;
        Payment p = payments.saveAndFlush(b.build());
        ledger.addPayment(p);
        Map<String, Object> d = new LinkedHashMap<>();
        d.put("receiptNumber", p.getReceiptNumber());
        d.put("flatLabel", p.getFlatLabel());
        d.put("amount", p.getAmount().toPlainString());
        d.put("mode", p.getMode().name());
        d.put("receivedOn", p.getReceivedOn().toString());
        audit.record(AuditAction.PAYMENT_RECORDED, p.getSocietyId(), new AuditLog.Target("payment", p.getId()), d);
        notifications.paymentRecorded(p); // F-010 8.1: only a newly saved payment (a replay returns above)
        return new Recorded(new PaymentResult(views.committee(p), hints.after(p)), true);
    }

    @Transactional
    public PaymentDetails reverse(CurrentUser caller, UUID id, ReversalKind kind, String reason, Long version) {
        events.publishEvent(new PaymentReversalStarts()); // the lock of the statement lines comes before the billing lock, never after it
        lock.acquireWaiting();
        callers.requireStillAllowed(caller, Permission.PAYMENTS_MANAGE);
        Payment p = payments.findById(id).orElseThrow(() -> new NotFoundException("Payment not found"));
        if (p.getStatus() == PaymentStatus.REVERSED) {
            throw new HspException(ErrorCode.PAYMENT_ALREADY_REVERSED, "Payment is already reversed", List.of(), p.getReceiptNumber()).with("receiptNumber", p.getReceiptNumber());
        }
        p.requireVersion(version);
        p.reverse(kind, reason, clock.instant(), caller.memberId());
        payments.saveAndFlush(p);
        ledger.reversePayment(p);
        events.publishEvent(new PaymentReversed(p.getId(), kind, p.getReceiptNumber()));
        Map<String, Object> d = new LinkedHashMap<>();
        d.put("receiptNumber", p.getReceiptNumber());
        d.put("flatLabel", p.getFlatLabel());
        d.put("amount", p.getAmount().toPlainString());
        d.put("kind", kind.name());
        d.put("reason", reason);
        audit.record(AuditAction.PAYMENT_REVERSED, p.getSocietyId(), new AuditLog.Target("payment", p.getId()), d);
        notifications.paymentReversed(p, kind); // F-010 8.1: the kind only, never the typed reason
        return views.committee(p);
    }

    /** A live payment with the same reference or one that is alike, UPI or bank transfer (F-012.1 C-14, A-14): the same first, then the lowest receipt number; for a cheque the same number and bank, ignoring case; or null (AC-3.6). */
    private Payment sameReference(PaymentCreate c) {
        if (c.mode() == PaymentMode.CHEQUE) {
            return payments.findByModeAndChequeNumberAndStatus(PaymentMode.CHEQUE, c.chequeNumber(), PaymentStatus.RECORDED).stream()
                    .filter(x -> x.getBankName().equalsIgnoreCase(c.bankName())).min(java.util.Comparator.comparing(Payment::getReceiptNumber)).orElse(null);
        }
        if (c.mode() == PaymentMode.CASH) {
            return null;
        }
        return payments.findByReferenceKeyInAndStatus(List.of(ReferenceKey.key(c.reference())), PaymentStatus.RECORDED).stream()
                .min(java.util.Comparator.comparing((Payment p) -> !ReferenceKey.same(p.getReference(), c.reference())).thenComparing(Payment::getReceiptNumber)).orElse(null);
    }

    /** SHA-256 of the cleaned fields and the person who sends them; not of {@code confirmDuplicateReference}. */
    static String hash(PaymentCreate c, UUID memberId) {
        return RequestKeys.sha256(c.flatId(), c.amount().toPlainString(), c.mode(), c.receivedOn(), c.reference(), c.chequeNumber(), c.chequeDate(), c.bankName(), c.receivedFrom(),
                c.remark(), memberId);
    }

    static String address(Letterhead h) {
        return Stream.of(h.addressLine1(), h.addressLine2(), h.locality(), h.city(), h.stateCode(), h.pinCode()).filter(Objects::nonNull).map(String::strip)
                .filter(s -> !s.isEmpty()).collect(Collectors.joining(", "));
    }
}
