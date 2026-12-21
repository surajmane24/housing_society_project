package com.hsp.billing.service;

import com.hsp.billing.dto.PaymentCreate;
import com.hsp.billing.entity.PaymentMode;
import com.hsp.common.error.ErrorCode;
import com.hsp.common.error.FieldViolation;
import com.hsp.common.error.HspException;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Pure checks of a payment form (F-005 design 3.2). {@link #clean} trims and normalizes (reference to upper case, empty to null);
 * {@link #validate} lists every field error at once. The same cleaned values go into the request hash and the saved row.
 */
public final class PaymentRules {

    public static final BigDecimal CASH_LIMIT = new BigDecimal("200000.00");
    private static final Pattern REFERENCE = Pattern.compile("^[0-9A-Z]{6,35}$");
    private static final Pattern CHEQUE = Pattern.compile("^[0-9]{6}$");

    private PaymentRules() {}

    /** The form with trimmed texts, the reference in upper case, and empty texts as null. */
    public static PaymentCreate clean(PaymentCreate in) {
        return new PaymentCreate(in.flatId(), in.amount() == null ? null : in.amount().setScale(2, java.math.RoundingMode.UNNECESSARY), in.mode(), in.receivedOn(),
                text(in.reference(), true), text(in.chequeNumber(), false), in.chequeDate(), text(in.bankName(), false), text(in.receivedFrom(), false),
                text(in.remark(), false), in.confirmDuplicateReference());
    }

    private static String text(String v, boolean upper) {
        if (v == null) {
            return null;
        }
        String s = v.strip();
        if (s.isEmpty()) {
            return null;
        }
        return upper ? s.toUpperCase(Locale.ROOT) : s;
    }

    /** @param c a cleaned form */
    public static List<FieldViolation> validate(PaymentCreate c, LocalDate today) {
        List<FieldViolation> v = new ArrayList<>();
        PaymentMode mode = c.mode();
        if (mode == PaymentMode.CASH && c.amount().compareTo(CASH_LIMIT) >= 0) {
            v.add(new FieldViolation("amount", "validation.cashLimit"));
        }
        if (c.receivedOn().isAfter(today)) {
            v.add(new FieldViolation("receivedOn", "validation.dateFuture"));
        } else if (c.receivedOn().isBefore(today.minusDays(365))) {
            v.add(new FieldViolation("receivedOn", "validation.receivedTooOld"));
        }
        boolean referenceMode = mode == PaymentMode.UPI || mode == PaymentMode.BANK_TRANSFER;
        if (referenceMode) {
            if (c.reference() == null) {
                v.add(new FieldViolation("reference", "validation.required"));
            } else if (!REFERENCE.matcher(c.reference()).matches()) {
                v.add(new FieldViolation("reference", "validation.reference"));
            }
        } else if (c.reference() != null) {
            v.add(new FieldViolation("reference", "validation.fieldNotForMode"));
        }
        if (mode == PaymentMode.CHEQUE) {
            if (c.chequeNumber() == null) {
                v.add(new FieldViolation("chequeNumber", "validation.required"));
            } else if (!CHEQUE.matcher(c.chequeNumber()).matches()) {
                v.add(new FieldViolation("chequeNumber", "validation.chequeNumber"));
            }
            if (c.chequeDate() == null) {
                v.add(new FieldViolation("chequeDate", "validation.required"));
            } else if (c.chequeDate().isAfter(c.receivedOn()) || c.chequeDate().isBefore(c.receivedOn().minusMonths(3))) {
                v.add(new FieldViolation("chequeDate", "validation.chequeDate"));
            }
            if (c.bankName() == null) {
                v.add(new FieldViolation("bankName", "validation.required"));
            } else if (c.bankName().length() < 2 || c.bankName().length() > 60) {
                v.add(FieldViolation.size("bankName", 2, 60));
            }
        } else {
            if (c.chequeNumber() != null) {
                v.add(new FieldViolation("chequeNumber", "validation.fieldNotForMode"));
            }
            if (c.chequeDate() != null) {
                v.add(new FieldViolation("chequeDate", "validation.fieldNotForMode"));
            }
            if (c.bankName() != null) {
                v.add(new FieldViolation("bankName", "validation.fieldNotForMode"));
            }
        }
        if (c.receivedFrom() == null || c.receivedFrom().length() < 2 || c.receivedFrom().length() > 100) {
            v.add(c.receivedFrom() == null ? new FieldViolation("receivedFrom", "validation.required") : FieldViolation.size("receivedFrom", 2, 100));
        }
        return v;
    }

    /** @throws HspException {@code VALIDATION_FAILED} with every field error */
    public static void require(List<FieldViolation> violations) {
        if (!violations.isEmpty()) {
            throw new HspException(ErrorCode.VALIDATION_FAILED, violations.size() + " field(s) are invalid", violations, violations.size());
        }
    }
}
