package com.hsp.expense.service;

import com.hsp.common.error.ErrorCode;
import com.hsp.expense.entity.ExpenseStatus;
import java.util.Optional;

/**
 * The one place that decides what may happen to an expense and which status a save gives (F-007 design 5.3, C-3; BR-4, BR-5). Pure; the caller
 * holds {@code ExpenseLock} and has read the expense and the setting after it. Every method answers with the error of the refusal, or empty.
 */
final class ExpenseStatusPolicy {

    /**
     * What a save does.
     *
     * @param sent the save sends the expense for approval: the caller becomes its Sender, the submission is counted, the others are told
     */
    record AfterSave(ExpenseStatus status, boolean sent) {}

    private ExpenseStatusPolicy() {}

    static Optional<ErrorCode> mayChange(ExpenseStatus current, boolean callerIsSender) {
        return switch (current) {
            case RECORDED -> Optional.empty();
            case WAITING_APPROVAL, REJECTED -> callerIsSender ? Optional.empty() : Optional.of(ErrorCode.EXPENSE_SENDER_ONLY);
            case APPROVED -> Optional.of(ErrorCode.EXPENSE_APPROVED_LOCKED);
            case CANCELLED -> Optional.of(ErrorCode.EXPENSE_CANCELLED);
        };
    }

    /** Any Admin or Treasurer, without a second person (BR-5). */
    static Optional<ErrorCode> mayCancel(ExpenseStatus current) {
        return current == ExpenseStatus.CANCELLED ? Optional.of(ErrorCode.EXPENSE_CANCELLED) : Optional.empty();
    }

    /** BR-4: never the Sender, whatever his roles. */
    static Optional<ErrorCode> mayDecide(ExpenseStatus current, boolean callerIsSender) {
        if (current != ExpenseStatus.WAITING_APPROVAL) {
            return Optional.of(ErrorCode.EXPENSE_NOT_WAITING);
        }
        return callerIsSender ? Optional.of(ErrorCode.EXPENSE_OWN_APPROVAL) : Optional.empty();
    }

    /**
     * The status follows the setting at this moment (BR-5): also a Recorded expense waits again when it is changed while the approval is On
     * (AC-4.2). A waiting expense that its Sender corrects keeps waiting and is not a new submission.
     *
     * @param current null for a new expense
     */
    static AfterSave afterSave(ExpenseStatus current, boolean approvalOn, boolean callerIsSender) {
        if (current != null && mayChange(current, callerIsSender).isPresent()) {
            throw new IllegalStateException("A save of an expense in status " + current + " must be refused before");
        }
        if (!approvalOn) {
            return new AfterSave(ExpenseStatus.RECORDED, false);
        }
        return new AfterSave(ExpenseStatus.WAITING_APPROVAL, current != ExpenseStatus.WAITING_APPROVAL);
    }
}
