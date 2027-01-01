package com.hsp.statement.dto;

import com.hsp.billing.entity.PaymentMode;
import com.hsp.statement.entity.LineKind;
import com.hsp.statement.entity.LineState;
import com.hsp.statement.entity.ReceivedFromSource;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * A line of a statement (design 4.3). {@code bankText}, {@code payerName} and {@code upiId} are texts of the bank: shown as plain text, never as HTML or a link (AC-11.7).
 *
 * @param openAmount what no payment stands for yet; less than {@code amount} after one payment of a split was reversed (AC-9.3)
 * @param textsRemoved the texts were deleted after 12 months (AC-11.3)
 * @param ticked "Record" takes this line (AC-7.1)
 * @param chequeNumber only of a cheque line, to fill the payment form (AC-6.5)
 * @param lastFailure why the last run could not record it
 */
public record StatementLineItem(UUID id, long version, int rowNumber, LocalDate date, BigDecimal amount, BigDecimal openAmount, String reference, String referenceTyped, String bankText, String payerName,
        String upiId, boolean textsRemoved, LineKind kind, PaymentMode mode, LineState state, StatementFlat flat, List<LineReason> reasons, List<LineSuggestion> suggestions, List<LinePart> parts,
        String chosenByName, LineEffect effect, LineKnown known, String receivedFrom, ReceivedFromSource receivedFromSource, List<LineNeed> needs, boolean ticked, boolean hold, String chequeNumber,
        LineSetAside setAside, String lastFailure) {

    /** Without the values, so that none of them reaches a log (AC-11.5). */
    @Override
    public String toString() {
        return "StatementLineItem[" + id + "]";
    }
}
