package com.hsp.statement.dto;

import com.hsp.common.text.SafeText;
import com.hsp.common.text.TextRules;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.Locale;

/**
 * What a person typed for a line (AC-6.4, D-11). A field that is missing stays as it is; an empty text takes back what was typed.
 *
 * @param reference as F-005 takes it: 6 to 35 letters or digits
 * @param hold "not now": the line stays ready and is not recorded
 */
public record LineChangeRequest(@NotNull(message = "{validation.required}") Long version, @Pattern(regexp = "|[0-9A-Z]{6,35}", message = "{validation.reference}") String reference,
        @Size(max = 100, message = "{validation.size}") @SafeText String receivedFrom, Boolean hold) {

    public LineChangeRequest {
        reference = reference == null ? null : TextRules.strip(reference).toUpperCase(Locale.ROOT);
        receivedFrom = TextRules.strip(receivedFrom);
    }

    /** Without the values (AC-11.5). */
    @Override
    public String toString() {
        return "LineChangeRequest[" + version + "]";
    }
}
