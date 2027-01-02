package com.hsp.statement.matching;

import com.hsp.statement.entity.LineState;
import com.hsp.statement.matching.MatchFacts.KnownPayment;
import java.util.List;
import java.util.UUID;

/**
 * What HSP proposes for a line: ids and codes only, no text of the bank, so it can be stored and logged.
 *
 * @param flatId the one flat of a {@code MATCHED} line; null for a choice of several flats
 * @param reasons why it is that flat; empty for a choice of a person
 * @param suggestions at most 3, the best first
 * @param known a payment that is, or may be, this line. On a {@code MATCHED} line a hint beside the choice of a person
 */
public record MatchResult(LineState state, UUID flatId, List<Sign> reasons, List<Suggestion> suggestions, Known known) {

    public record Suggestion(UUID flatId, List<Sign> reasons) {}

    public enum Why { SAME_REFERENCE, REFERENCE_ON_OTHER_LINE, REFERENCE_OTHER_DATE, REFERENCE_OTHER_AMOUNT,
        /** The digits at the end are the same, the letters before them are not: maybe the same payment, maybe one of another bank (16.9). */
        REFERENCE_ALIKE, CHEQUE_NUMBER, SAME_FLAT_AMOUNT_NEAR,
        /** A payment of this money was reversed as a mistake; a person says what it is now (AC-9.1). */
        RECEIPT_REVERSED }

    /**
     * @param paymentId null when nothing was recorded from the other line yet
     * @param lineId the other line with the same reference, only for {@code REFERENCE_ON_OTHER_LINE} and a line of the same bank account
     */
    public record Known(UUID paymentId, Why why, UUID lineId) {

        Known(KnownPayment payment, Why why) {
            this(payment.id(), why, null);
        }
    }
}
