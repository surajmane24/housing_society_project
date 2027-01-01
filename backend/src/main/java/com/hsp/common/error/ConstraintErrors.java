package com.hsp.common.error;

import java.util.Map;
import java.util.Optional;

/**
 * Database constraint name to answer (SEC-28). A unique index that a race can hit gives a clear, neutral answer instead of a
 * plain 409 {@code CONFLICT}, and the handler logs only the constraint name, never the text of the database (which names the
 * value, for example a mobile number). Every new unique index that a user can hit adds one line here (F-003 adds its own).
 *
 * @param code  the error code of the answer
 * @param field the request field the problem belongs to, or null
 * @param messageKey the text on the field
 */
public record ConstraintErrors(ErrorCode code, String field, String messageKey) {

    public ConstraintErrors(ErrorCode code, String field) {
        this(code, field, "validation.duplicate");
    }

    private static final Map<String, ConstraintErrors> KNOWN = Map.ofEntries(
            Map.entry("ux_person_mobile", new ConstraintErrors(ErrorCode.MOBILE_NOT_AVAILABLE, null)),
            // F-025: the last guard behind the forms, the import and the operator commands (AC-6.8)
            Map.entry("ck_person_email_required", new ConstraintErrors(ErrorCode.VALIDATION_FAILED, "email", "validation.required")),
            // B-028 (V34): a person without a membership is refused at the commit; no screen can cause it
            Map.entry("ck_person_has_member", new ConstraintErrors(ErrorCode.CONFLICT, null)),
            Map.entry("ux_wing_code", new ConstraintErrors(ErrorCode.DUPLICATE_VALUE, "code")),
            Map.entry("ux_flat_number", new ConstraintErrors(ErrorCode.DUPLICATE_VALUE, "number")),
            // F-012.1 (AC-1.2)
            Map.entry("ux_bank_account_name", new ConstraintErrors(ErrorCode.BANK_ACCOUNT_NAME_USED, "name")),
            // F-003 slice B: a race between two admins on the same household or flat
            Map.entry("ux_flat_link_current", new ConstraintErrors(ErrorCode.ALREADY_LINKED, null)),
            Map.entry("ux_flat_link_primary", new ConstraintErrors(ErrorCode.CONCURRENT_MODIFICATION, null)),
            Map.entry("ux_tenancy_current", new ConstraintErrors(ErrorCode.TENANCY_EXISTS, null)),
            // F-004: set-up races and the second guard behind the billing lock (BR-3, BR-12, D-2)
            Map.entry("ux_charge_head_name", new ConstraintErrors(ErrorCode.DUPLICATE_VALUE, "name")),
            Map.entry("ux_charge_rate_month", new ConstraintErrors(ErrorCode.DUPLICATE_VALUE, "effectiveFrom")),
            Map.entry("ux_charge_head_flat", new ConstraintErrors(ErrorCode.CONCURRENT_MODIFICATION, null)),
            Map.entry("ux_billing_settings_society", new ConstraintErrors(ErrorCode.CONCURRENT_MODIFICATION, null)),
            Map.entry("ux_bill_live_month", new ConstraintErrors(ErrorCode.BILLING_BUSY, null)),
            Map.entry("ux_bill_number", new ConstraintErrors(ErrorCode.BILLING_BUSY, null)),
            Map.entry("ux_bill_sequence_year", new ConstraintErrors(ErrorCode.BILLING_BUSY, null)),
            // F-005: under the billing lock none of these can fire; if one does, somebody got past the lock, so it is "busy" (second guard)
            Map.entry("ux_payment_request", new ConstraintErrors(ErrorCode.BILLING_BUSY, null)),
            Map.entry("ux_payment_number", new ConstraintErrors(ErrorCode.BILLING_BUSY, null)),
            Map.entry("ux_flat_due_bill", new ConstraintErrors(ErrorCode.BILLING_BUSY, null)),
            Map.entry("ux_flat_due_opening", new ConstraintErrors(ErrorCode.BILLING_BUSY, null)),
            Map.entry("ux_flat_credit_payment", new ConstraintErrors(ErrorCode.BILLING_BUSY, null)),
            Map.entry("ux_flat_credit_opening", new ConstraintErrors(ErrorCode.BILLING_BUSY, null)),
            Map.entry("ux_opening_balance_flat", new ConstraintErrors(ErrorCode.BILLING_BUSY, null)),
            Map.entry("ux_opening_balance_setup_society", new ConstraintErrors(ErrorCode.BILLING_BUSY, null)),
            Map.entry("ux_bill_late_fee", new ConstraintErrors(ErrorCode.BILLING_BUSY, null)),
            Map.entry("ux_bill_line_penalty", new ConstraintErrors(ErrorCode.BILLING_BUSY, null)),
            // F-007: two saves of the same record that both got past the lock of the feature (AC-9.3)
            Map.entry("ux_stored_file_owner_position", new ConstraintErrors(ErrorCode.CONCURRENT_MODIFICATION, null)),
            // F-007: the second guards behind the expense lock (AC-1.7, BR-4, one settings row)
            Map.entry("ux_expense_request", new ConstraintErrors(ErrorCode.CONCURRENT_MODIFICATION, null)),
            Map.entry("ux_expense_settings_society", new ConstraintErrors(ErrorCode.CONCURRENT_MODIFICATION, null)),
            Map.entry("ck_expense_not_self_approved", new ConstraintErrors(ErrorCode.EXPENSE_OWN_APPROVAL, null)),
            Map.entry("ck_expense_not_self_rejected", new ConstraintErrors(ErrorCode.EXPENSE_OWN_APPROVAL, null)),
            // F-008: the second guards behind the notice lock and the lock of a receipt (AC-2.7, AC-11.8)
            Map.entry("ux_notice_request", new ConstraintErrors(ErrorCode.CONCURRENT_MODIFICATION, null)),
            Map.entry("ux_notice_read_notice_member", new ConstraintErrors(ErrorCode.CONCURRENT_MODIFICATION, null)),
            // F-009: the second guards behind the lock of the person and the row of the complaint (AC-2.6, AC-8.9, AC-10.9)
            Map.entry("ux_complaint_request", new ConstraintErrors(ErrorCode.CONCURRENT_MODIFICATION, null)),
            Map.entry("ux_complaint_number", new ConstraintErrors(ErrorCode.CONCURRENT_MODIFICATION, null)),
            // one key for steps on two complaints at the same moment: the two rows do not wait for each other (design 0.7, A-3)
            Map.entry("ux_complaint_entry_request", new ConstraintErrors(ErrorCode.COMPLAINT_ALREADY_SAVED, null)),
            // F-006: the second guard behind the billing lock (a form key used twice, a charge that bills a flat twice)
            Map.entry("ux_one_time_charge_request", new ConstraintErrors(ErrorCode.BILLING_BUSY, null)),
            Map.entry("ux_bill_charge_flat", new ConstraintErrors(ErrorCode.BILLING_BUSY, null)),
            Map.entry("ux_late_fee_waiver_bill", new ConstraintErrors(ErrorCode.LATE_FEE_ALREADY_WAIVED, null)));

    /** The answer for a constraint name, if it is known (names are compared in lower case). */
    public static Optional<ConstraintErrors> lookup(String constraintName) {
        if (constraintName == null) {
            return Optional.empty();
        }
        return Optional.ofNullable(KNOWN.get(constraintName.toLowerCase(java.util.Locale.ROOT)));
    }
}
