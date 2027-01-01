package com.hsp.statement.service;

import com.hsp.billing.dto.PaymentCreate;
import com.hsp.billing.dto.PaymentDetails;
import com.hsp.billing.service.BillingLock;
import com.hsp.billing.service.PaymentService;
import com.hsp.common.error.ErrorCode;
import com.hsp.common.error.HspException;
import com.hsp.common.security.CurrentUser;
import com.hsp.common.security.Permission;
import com.hsp.flat.service.FlatBillingFacts;
import com.hsp.people.service.CallerCheck;
import com.hsp.statement.dto.LineFailure;
import com.hsp.statement.dto.RecordRun.LineResult;
import com.hsp.statement.entity.LineState;
import com.hsp.statement.entity.PartStatus;
import com.hsp.statement.entity.ReceivedFromSource;
import com.hsp.statement.entity.RunOutcome;
import com.hsp.statement.entity.StatementLine;
import com.hsp.statement.entity.StatementLinePart;
import com.hsp.statement.matching.LineMatcher;
import com.hsp.statement.matching.MatchFacts;
import com.hsp.statement.matching.MatchLine;
import com.hsp.statement.matching.MatchResult;
import com.hsp.statement.repository.StatementLinePartRepository;
import com.hsp.statement.repository.StatementLineRepository;
import jakarta.validation.Validator;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * One line becomes its payments, or nothing happens (design 5.5). One transaction for one line: the billing lock, the row, the rule of {@link LineMatcher} with the payments of this
 * moment, then {@link PaymentService#record} for each part. Payment, part and line are saved together, so no payment is without its line and no line says "recorded" without one.
 */
@Component
class LineRecorder {

    private final TransactionTemplate tx;
    private final LineChanges changes;
    private final BillingLock lock;
    private final CallerCheck callers;
    private final StatementLineRepository lines;
    private final StatementLinePartRepository parts;
    private final MatchFactsLoader loader;
    private final StatementMatchService matching;
    private final FlatBillingFacts flats;
    private final PaymentService payments;
    private final RememberedPayers payers;
    private final Validator validator;

    LineRecorder(TransactionTemplate tx, LineChanges changes, BillingLock lock, CallerCheck callers, StatementLineRepository lines, StatementLinePartRepository parts, MatchFactsLoader loader, StatementMatchService matching,
            FlatBillingFacts flats, PaymentService payments, RememberedPayers payers, Validator validator) {
        this.payers = payers;
        this.tx = tx;
        this.changes = changes;
        this.lock = lock;
        this.callers = callers;
        this.lines = lines;
        this.parts = parts;
        this.loader = loader;
        this.matching = matching;
        this.flats = flats;
        this.payments = payments;
        this.validator = validator;
    }

    /** F-005 refused one of the payments: everything of the line goes back. */
    private static final class Refused extends RuntimeException {
        private final transient LineFailure reason;
        private final transient ErrorCode code;

        Refused(ErrorCode code) {
            super(code.name(), null, false, false);
            this.code = code;
            this.reason = code == ErrorCode.RECEIPT_NUMBER_LIMIT ? LineFailure.RECEIPT_NUMBER_LIMIT : LineFailure.PAYMENT_RULE;
        }
    }

    /**
     * @param society the facts of the society at the start of the step; the payments are read again here, under the lock
     * @throws HspException {@code BILLING_BUSY} after 3 seconds: nothing was changed
     */
    LineResult record(CurrentUser caller, UUID runId, UUID lineId, MatchFacts society) {
        try {
            // a remembered payer that a person deletes at this moment changes the row under our hands: then the whole line is done again
            return changes.run(() -> underTheLock(caller, runId, lineId, society));
        } catch (Refused e) {
            tx.executeWithoutResult(status -> lines.lockById(lineId).filter(l -> isWaiting(l, runId)).ifPresent(l -> l.failed(e.reason.name())));
            return new LineResult(lineId, RunOutcome.FAILED, List.of(), e.reason, e.reason == LineFailure.PAYMENT_RULE ? e.code : null);
        }
    }

    private LineResult underTheLock(CurrentUser caller, UUID runId, UUID lineId, MatchFacts society) {
        lock.acquireWaiting();
        callers.requireStillAllowed(caller, Permission.PAYMENTS_MANAGE);
        StatementLine line = lines.lockById(lineId).orElse(null);
        if (line == null) {
            return failure(lineId, LineFailure.CHANGED_MEANWHILE);
        }
        if (!isWaiting(line, runId)) {
            return line.getState() == LineState.RECORDED || !runId.equals(line.getRunId()) ? new LineResult(lineId, RunOutcome.ALREADY_DONE, List.of(), null, null) : failure(lineId, LineFailure.CHANGED_MEANWHILE);
        }
        if (line.getState() == LineState.RECORDED) {
            line.alreadyDone();
            return new LineResult(lineId, RunOutcome.ALREADY_DONE, List.of(), null, null);
        }
        LineFailure notReady = notReady(line);
        if (notReady != null) {
            return failed(line, notReady);
        }
        List<StatementLinePart> own = parts.findOfLines(List.of(lineId));
        MatchLine in = StatementMatchService.matchLine(line, own);
        UUID confirmed = line.getFlatId();
        List<UUID> named = in.chosen().isEmpty() ? List.of(confirmed) : in.chosen().stream().map(MatchLine.Part::flatId).toList();
        Map<UUID, FlatBillingFacts.FlatRef> live = flats.refs(named);
        if (!live.keySet().containsAll(named)) {
            parts.deleteAll(own.stream().filter(p -> p.getStatus() == PartStatus.PLANNED).toList());
            line.flatGone();
            return failed(line, LineFailure.FLAT_GONE);
        }
        MatchResult now = LineMatcher.match(in, loader.withPayments(society, line.getBankAccountId(), List.of(in), named));
        Map<UUID, String> owners = flats.primaryOwners(named);
        if (now.state() != LineState.MATCHED || in.chosen().isEmpty() && !confirmed.equals(now.flatId())) {
            matching.apply(line, now, now.flatId() == null ? List.of() : List.of(now.flatId()), now.flatId() == null ? Map.of() : flats.primaryOwners(List.of(now.flatId())));
            return failed(line, reason(now));
        }
        if (line.getReceivedFromSource() == ReceivedFromSource.OWNER && !owners.keySet().containsAll(named)) {
            matching.apply(line, now, named, owners);
            return failed(line, LineFailure.NEEDS_RECEIVED_FROM);
        }
        return pay(caller, line, open(line, own), owners);
    }

    private LineResult pay(CurrentUser caller, StatementLine line, List<StatementLinePart> open, Map<UUID, String> owners) {
        List<String> receipts = new ArrayList<>();
        for (StatementLinePart part : open) {
            String from = line.getReceivedFromSource() == ReceivedFromSource.OWNER ? owners.get(part.getFlatId()) : line.getReceivedFrom();
            PaymentCreate form = new PaymentCreate(part.getFlatId(), part.getAmount(), line.getMode(), line.getTxnDate(), line.usedReference(), null, null, null, from, null, true);
            if (!validator.validate(form).isEmpty()) { // the annotations are checked at the address of F-005, and this is not that address
                throw new Refused(ErrorCode.VALIDATION_FAILED);
            }
            PaymentDetails payment;
            try {
                payment = payments.record(caller, part.getRequestKey().toString(), form).result().payment();
            } catch (HspException e) {
                throw new Refused(e.code());
            }
            part.recorded(payment.id());
            receipts.add(payment.receiptNumber());
        }
        line.recorded(open.stream().map(StatementLinePart::getAmount).reduce(BigDecimal.ZERO, BigDecimal::add));
        payers.learn(line, open.stream().map(StatementLinePart::getFlatId).toList());
        return new LineResult(line.getId(), RunOutcome.RECORDED, receipts, null, null);
    }

    /** A line that HSP matched gets its one part now. */
    private List<StatementLinePart> open(StatementLine line, List<StatementLinePart> own) {
        List<StatementLinePart> planned = own.stream().filter(p -> p.getStatus() == PartStatus.PLANNED).sorted(Comparator.comparing(StatementLinePart::getPartNo)).toList();
        if (!planned.isEmpty()) {
            return planned;
        }
        int no = own.stream().mapToInt(StatementLinePart::getPartNo).max().orElse(0);
        return List.of(parts.save(new StatementLinePart(line.getId(), no + 1, line.getFlatId(), line.openAmount())));
    }

    private static boolean isWaiting(StatementLine line, UUID runId) {
        return Objects.equals(runId, line.getRunId()) && line.getRunOutcome() == null;
    }

    private static LineFailure notReady(StatementLine l) {
        if (ReadyPayments.isTicked(l)) {
            return null;
        }
        if (l.getState() == LineState.MATCHED && l.usedReference() == null) {
            return LineFailure.NEEDS_REFERENCE;
        }
        return l.getState() == LineState.MATCHED && l.getReceivedFrom() == null ? LineFailure.NEEDS_RECEIVED_FROM : LineFailure.CHANGED_MEANWHILE;
    }

    private static LineFailure reason(MatchResult now) {
        if (now.state() == LineState.ALREADY_RECORDED) {
            return LineFailure.ALREADY_RECORDED;
        }
        if (now.state() == LineState.DATE_NOT_ALLOWED) {
            return LineFailure.DATE_NOT_ALLOWED;
        }
        if (now.state() != LineState.CHECK || now.known() == null) {
            return LineFailure.CHANGED_MEANWHILE;
        }
        return switch (now.known().why()) {
            case REFERENCE_ON_OTHER_LINE, REFERENCE_OTHER_DATE, REFERENCE_OTHER_AMOUNT -> LineFailure.REFERENCE_USED;
            case CHEQUE_NUMBER, SAME_FLAT_AMOUNT_NEAR -> LineFailure.MAYBE_RECORDED;
            case SAME_REFERENCE -> LineFailure.ALREADY_RECORDED;
            case RECEIPT_REVERSED -> LineFailure.CHANGED_MEANWHILE;
        };
    }

    private static LineResult failed(StatementLine line, LineFailure reason) {
        line.failed(reason.name());
        return failure(line.getId(), reason);
    }

    private static LineResult failure(UUID lineId, LineFailure reason) {
        return new LineResult(lineId, RunOutcome.FAILED, List.of(), reason, null);
    }
}
