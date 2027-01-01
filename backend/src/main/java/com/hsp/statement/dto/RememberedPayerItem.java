package com.hsp.statement.dto;

import com.hsp.statement.entity.PayerKind;
import java.time.LocalDate;
import java.util.UUID;

/**
 * "This payer pays for this flat" (AC-8.5).
 *
 * @param payer text of the bank, shown as plain text
 * @param lastUsedOn the bank date of the latest recorded line
 * @param sure it makes a line "Matched"; false when it is only a hint (D-10)
 */
public record RememberedPayerItem(UUID id, PayerKind kind, String payer, StatementFlat flat, LocalDate lastUsedOn, boolean sure, long version) {

    @Override
    public String toString() {
        return "RememberedPayerItem[" + id + "]";
    }
}
