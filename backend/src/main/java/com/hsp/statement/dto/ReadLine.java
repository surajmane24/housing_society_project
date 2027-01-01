package com.hsp.statement.dto;

import com.hsp.statement.reading.ReadRow;
import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.time.LocalDate;

/** One row of a file as HSP reads it, for the screen with the columns (AC-2.3). With a {@code problem} it is skipped. */
public record ReadLine(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) int rowNumber,
        LocalDate date,
        String text,
        BigDecimal moneyIn,
        BigDecimal moneyOut,
        String reference,
        BigDecimal balance,
        ReadRow.Problem problem) {

    public static ReadLine of(ReadRow r) {
        return new ReadLine(r.rowNumber(), r.date(), r.text(), r.moneyIn(), r.moneyOut(), r.reference(), r.balance(), r.problem());
    }

    /** Without the values, so that none of them reaches a log (AC-11.5). */
    @Override
    public String toString() {
        return "ReadLine[" + rowNumber + "]";
    }
}
