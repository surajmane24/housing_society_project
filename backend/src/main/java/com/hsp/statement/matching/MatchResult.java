package com.hsp.statement.matching;

import com.hsp.statement.entity.LineState;
import java.util.List;
import java.util.UUID;

/**
 * What HSP proposes for a line: ids and codes only, no text of the bank, so it can be stored and logged.
 *
 * @param flatId the one flat of a {@code MATCHED} line; null for a choice of several flats
 * @param reasons why it is that flat; empty for a choice of a person
 * @param suggestions at most 3, the best first
 * @param known a payment that is, or may be, this line
 */
public record MatchResult(LineState state, UUID flatId, List<Sign> reasons, List<Suggestion> suggestions, Known known) {

    public record Suggestion(UUID flatId, List<Sign> reasons) {}

    public enum Why { SAME_REFERENCE, REFERENCE_OTHER_AMOUNT, SAME_FLAT_AMOUNT_NEAR, CHEQUE_NUMBER }

    public record Known(UUID paymentId, Why why) {}
}
