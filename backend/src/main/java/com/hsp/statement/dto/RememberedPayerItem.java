package com.hsp.statement.dto;

import com.hsp.statement.entity.PayerKind;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.LocalDate;
import java.util.UUID;

/**
 * "This payer pays for this flat" (AC-8.5).
 *
 * @param payer text of the bank, shown as plain text
 * @param lastUsedOn the bank date of the latest recorded line
 * @param sure it makes a line "Matched"; false when it is only a hint (D-10)
 */
public record RememberedPayerItem(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) UUID id,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) PayerKind kind,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String payer,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) StatementFlat flat,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) LocalDate lastUsedOn,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) boolean sure,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) long version) {

    @Override
    public String toString() {
        return "RememberedPayerItem[" + id + "]";
    }
}
