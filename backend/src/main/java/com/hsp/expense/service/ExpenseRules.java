package com.hsp.expense.service;

import com.hsp.common.error.FieldViolation;
import com.hsp.common.error.ValidationFailedException;
import com.hsp.common.text.TextRules;
import com.hsp.expense.dto.ExpenseForm;
import com.hsp.expense.entity.ExpenseCategory;
import com.hsp.expense.entity.ExpensePaymentMode;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Pure checks of an expense form and of a reason (F-007 AC-1.4 to AC-1.6, AC-4.5). {@link #clean} first, then {@link #validate}, which lists
 * every field error at once. Lengths are characters (code points, as the database counts them) after the spaces at both ends are removed.
 */
public final class ExpenseRules {

    public static final BigDecimal MIN_AMOUNT = new BigDecimal("0.01");
    public static final BigDecimal MAX_AMOUNT = new BigDecimal("99999999.99");
    public static final int MAX_AGE_DAYS = 365;
    public static final int VENDOR_MIN = 2;
    public static final int VENDOR_MAX = 100;
    public static final int DESCRIPTION_MAX = 200;
    public static final int BILL_NUMBER_MAX = 30;
    public static final int PAYMENT_REFERENCE_MAX = 35;
    public static final int REASON_MIN = 5;
    public static final int REASON_MAX = 200;

    private ExpenseRules() {}

    static ExpenseCommand clean(ExpenseForm f) {
        List<String> unknown = new ArrayList<>();
        ExpenseCategory category = choice(ExpenseCategory.class, "category", f.category(), unknown);
        ExpensePaymentMode mode = choice(ExpensePaymentMode.class, "paymentMode", f.paymentMode(), unknown);
        BigDecimal amount = f.amount() != null && f.amount().scale() < 2 ? f.amount().setScale(2, RoundingMode.UNNECESSARY) : f.amount();
        List<java.util.UUID> files = f.fileIds() == null ? List.of() : Collections.unmodifiableList(new ArrayList<>(f.fileIds())); // may hold null: validate says so
        return new ExpenseCommand(f.expenseDate(), category, text(f.vendor()), amount, text(f.description()), text(f.billNumber()), mode, text(f.paymentReference()), files, unknown);
    }

    /** Trimmed, empty = null. A text with a refused character stays as it came, or a tab at its end would be trimmed away unseen. */
    static String text(String raw) {
        if (raw == null || !TextRules.isSafe(raw)) {
            return raw;
        }
        String s = raw.strip();
        return s.isEmpty() ? null : s;
    }

    private static <E extends Enum<E>> E choice(Class<E> type, String field, String raw, List<String> unknown) {
        if (raw == null || raw.isEmpty()) {
            return null;
        }
        for (E e : type.getEnumConstants()) {
            if (e.name().equals(raw)) {
                return e;
            }
        }
        unknown.add(field);
        return null;
    }

    /** @param today the day in Asia/Kolkata (AC-1.6) */
    static List<FieldViolation> validate(ExpenseCommand c, LocalDate today) {
        List<FieldViolation> v = new ArrayList<>();
        if (c.expenseDate() == null) {
            v.add(required("expenseDate"));
        } else if (c.expenseDate().isAfter(today) || isTooOld(c.expenseDate(), today)) {
            v.add(new FieldViolation("expenseDate", "validation.dateRange", Map.of("min", oldest(today).toString(), "max", today.toString())));
        }
        c.unknownChoices().forEach(field -> v.add(new FieldViolation(field, "validation.invalid")));
        if (c.category() == null && !c.unknownChoices().contains("category")) {
            v.add(required("category"));
        }
        if (c.vendor() == null) {
            v.add(required("vendor"));
        } else if (TextRules.isSafe(c.vendor()) && !TextRules.startsWithLetterOrDigit(c.vendor())) {
            v.add(new FieldViolation("vendor", "validation.text"));
        } else {
            checkText(v, "vendor", c.vendor(), VENDOR_MIN, VENDOR_MAX);
        }
        amount(v, c.amount());
        checkText(v, "description", c.description(), 0, DESCRIPTION_MAX);
        checkText(v, "billNumber", c.billNumber(), 0, BILL_NUMBER_MAX);
        checkText(v, "paymentReference", c.paymentReference(), 0, PAYMENT_REFERENCE_MAX);
        if (c.fileIds().stream().anyMatch(Objects::isNull)) {
            v.add(new FieldViolation("fileIds", "validation.invalid"));
        } else if (new HashSet<>(c.fileIds()).size() != c.fileIds().size()) {
            v.add(new FieldViolation("fileIds", "validation.duplicate"));
        }
        return v;
    }

    private static void amount(List<FieldViolation> v, BigDecimal amount) {
        if (amount == null) {
            v.add(required("amount"));
        } else if (amount.scale() > 2 || amount.compareTo(MIN_AMOUNT) < 0 || amount.compareTo(MAX_AMOUNT) > 0) {
            v.add(new FieldViolation("amount", "validation.amountRange", Map.of("min", MIN_AMOUNT.toPlainString(), "max", MAX_AMOUNT.toPlainString())));
        }
    }

    private static void checkText(List<FieldViolation> v, String field, String text, int min, int max) {
        if (text == null) {
            return;
        }
        if (!TextRules.isSafe(text)) {
            v.add(new FieldViolation(field, "validation.text"));
        } else if (length(text) < min || length(text) > max) {
            v.add(FieldViolation.size(field, min, max));
        }
    }

    private static int length(String text) {
        return text.codePointCount(0, text.length());
    }

    /**
     * The reason of a cancel or a rejection, trimmed.
     *
     * @throws ValidationFailedException on {@code reason}: missing, a refused character, or not 5 to 200 characters after trimming
     */
    static String requireReason(String raw) {
        String reason = text(raw);
        List<FieldViolation> v = new ArrayList<>();
        if (reason == null) {
            v.add(required("reason"));
        }
        checkText(v, "reason", reason, REASON_MIN, REASON_MAX);
        require(v);
        return reason;
    }

    /** AC-1.6, AC-4.9: more than 365 days before today. */
    static boolean isTooOld(LocalDate expenseDate, LocalDate today) {
        return expenseDate.isBefore(oldest(today));
    }

    private static LocalDate oldest(LocalDate today) {
        return today.minusDays(MAX_AGE_DAYS);
    }

    static void require(List<FieldViolation> violations) {
        if (!violations.isEmpty()) {
            throw new ValidationFailedException(violations.size() + " field(s) are invalid", violations);
        }
    }

    private static FieldViolation required(String field) {
        return new FieldViolation(field, "validation.required");
    }
}
