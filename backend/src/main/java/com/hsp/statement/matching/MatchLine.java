package com.hsp.statement.matching;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * One line for {@link LineMatcher}.
 *
 * @param id to leave out the payments that were recorded from this line itself; may be null for a line that is not stored yet
 * @param statementId the upload it belongs to; two rows of one file are two entries of the bank
 * @param referenceTyped what a person typed; it goes before the one in {@code texts}
 * @param chosen the flats a person chose, each with its amount; empty without a choice
 * @param chosenAt null without a choice
 */
public record MatchLine(UUID id, UUID statementId, LocalDate date, BigDecimal amount, LineTexts texts, String referenceTyped, List<Part> chosen, Instant chosenAt) {

    public record Part(UUID flatId, BigDecimal amount) {}

    public String reference() {
        return referenceTyped != null ? referenceTyped : texts.reference();
    }

    @Override
    public String toString() {
        return "MatchLine[" + id + "]";
    }
}
