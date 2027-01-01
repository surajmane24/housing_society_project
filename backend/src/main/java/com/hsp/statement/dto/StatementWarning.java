package com.hsp.statement.dto;

import io.swagger.v3.oas.annotations.media.Schema;

/** @param rowNumber only for {@code BALANCE_BREAK}; {@code count} only for {@code REFERENCE_REPEATS}: lines of the file that share their reference with another one */
public record StatementWarning(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) Code code,
        Integer rowNumber,
        Integer count) {

    public enum Code { BALANCE_BREAK, ACCOUNT_DIGITS_DIFFER, OTHER_SHEETS_IGNORED, NO_MONEY_IN, LAYOUT_CHANGED, REFERENCE_REPEATS }

    public static StatementWarning of(Code code) {
        return new StatementWarning(code, null, null);
    }
}
