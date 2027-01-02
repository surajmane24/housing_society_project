package com.hsp.statement.service;

import com.hsp.billing.dto.LivePayment;
import com.hsp.billing.entity.ReversalKind;
import com.hsp.billing.event.PaymentReversalStarts;
import com.hsp.billing.event.PaymentReversed;
import com.hsp.billing.service.PaymentQueryService;
import com.hsp.billing.service.ReferenceKey;
import com.hsp.common.tenancy.SocietyContext;
import com.hsp.statement.entity.StatementLine;
import com.hsp.statement.entity.StatementLinePart;
import com.hsp.statement.matching.MatchResult.Known;
import com.hsp.statement.matching.MatchResult.Why;
import com.hsp.statement.repository.StatementLinePartRepository;
import com.hsp.statement.repository.StatementLineRepository;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

/**
 * A receipt was reversed (US-9, A-4), in the transaction of the reversal: money that is in the bank and no longer in the books must be asked for again at once. Most payments have
 * nothing to do with a statement; then nothing happens.
 */
@Component
class PaymentReversedListener {

    private final StatementLinePartRepository parts;
    private final StatementLineRepository lines;
    private final PaymentQueryService payments;
    private final RememberedPayers payers;
    private final LineChanges changes;
    private final JsonMapper json;

    PaymentReversedListener(StatementLinePartRepository parts, StatementLineRepository lines, PaymentQueryService payments, RememberedPayers payers, LineChanges changes, JsonMapper json) {
        this.parts = parts;
        this.lines = lines;
        this.payments = payments;
        this.payers = payers;
        this.changes = changes;
        this.json = json;
    }

    /** Before the reversal has the billing lock: a matching that still sees the payment ends first, and everything the reversal reads comes after that (A-11). */
    @EventListener
    void on(PaymentReversalStarts event) {
        changes.lock(SocietyContext.require());
    }

    @EventListener
    void on(PaymentReversed event) {
        // the lock is there since the reversal began; this stays as a second guard for the lines found below
        changes.lockUnderTheBillingLock(SocietyContext.require());
        String asJson = json.writeValueAsString(new StoredMatch(List.of(), List.of(), new Known(event.paymentId(), Why.RECEIPT_REVERSED, null)));
        Optional<StatementLinePart> own = parts.findByPaymentId(event.paymentId());
        if (own.isPresent()) {
            ofALine(own.get(), event, asJson);
        }
        hidden(event.paymentId()).forEach(l -> l.openAgain(asJson, event.paymentId()));
    }

    private void ofALine(StatementLinePart part, PaymentReversed event, String asJson) {
        if (event.kind() == ReversalKind.PAYMENT_FAILED) {
            part.reversed(false);
            return;
        }
        part.reversed(true);
        lines.findById(part.getLineId()).ifPresent(line -> {
            line.partReversed(part.getAmount(), asJson, event.paymentId());
            payers.forget(line, part.getFlatId());
        });
    }

    /** "Already recorded" because of this payment: it is the one the line shows, or one of several with its reference that together were the amount. */
    private List<StatementLine> hidden(UUID paymentId) {
        String reference = payments.byIds(List.of(paymentId)).stream().findFirst().map(LivePayment::reference).orElse(null);
        return reference == null ? lines.findHiddenBy(paymentId) : lines.findHiddenBy(paymentId, ReferenceKey.key(reference));
    }
}
