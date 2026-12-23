package com.hsp.expense.service;

import static com.hsp.expense.entity.ExpenseStatus.APPROVED;
import static com.hsp.expense.entity.ExpenseStatus.CANCELLED;
import static com.hsp.expense.entity.ExpenseStatus.RECORDED;
import static com.hsp.expense.entity.ExpenseStatus.REJECTED;
import static com.hsp.expense.entity.ExpenseStatus.WAITING_APPROVAL;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.hsp.common.error.ErrorCode;
import com.hsp.expense.entity.ExpenseStatus;
import com.hsp.expense.service.ExpenseStatusPolicy.AfterSave;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;

/** Every cell of the table of design 5.3 (trap 1), and BR-4. */
class ExpenseStatusPolicyTest {

    /** An empty first column is a new expense; an empty result is a refusal. */
    @ParameterizedTest(name = "{0}, sender {1}, approval {2} gives {3}, sent {4}")
    @CsvSource({
        ",                 false, false, RECORDED,         false",
        ",                 false, true,  WAITING_APPROVAL, true",
        "RECORDED,         false, false, RECORDED,         false",
        "RECORDED,         true,  false, RECORDED,         false",
        "RECORDED,         false, true,  WAITING_APPROVAL, true",
        "RECORDED,         true,  true,  WAITING_APPROVAL, true",
        "WAITING_APPROVAL, true,  false, RECORDED,         false",
        "WAITING_APPROVAL, true,  true,  WAITING_APPROVAL, false",
        "WAITING_APPROVAL, false, false, ,                 false",
        "WAITING_APPROVAL, false, true,  ,                 false",
        "REJECTED,         true,  false, RECORDED,         false",
        "REJECTED,         true,  true,  WAITING_APPROVAL, true",
        "REJECTED,         false, false, ,                 false",
        "REJECTED,         false, true,  ,                 false",
        "APPROVED,         true,  false, ,                 false",
        "APPROVED,         true,  true,  ,                 false",
        "APPROVED,         false, false, ,                 false",
        "APPROVED,         false, true,  ,                 false",
        "CANCELLED,        true,  false, ,                 false",
        "CANCELLED,        true,  true,  ,                 false",
        "CANCELLED,        false, false, ,                 false",
        "CANCELLED,        false, true,  ,                 false"})
    void everyCellOfTheTable(ExpenseStatus current, boolean sender, boolean approvalOn, ExpenseStatus expected, boolean sent) {
        if (expected == null) {
            assertThat(ExpenseStatusPolicy.mayChange(current, sender)).isPresent();
            assertThatThrownBy(() -> ExpenseStatusPolicy.afterSave(current, approvalOn, sender)).isInstanceOf(IllegalStateException.class);
        } else {
            if (current != null) {
                assertThat(ExpenseStatusPolicy.mayChange(current, sender)).isEmpty();
            }
            assertThat(ExpenseStatusPolicy.afterSave(current, approvalOn, sender)).isEqualTo(new AfterSave(expected, sent));
        }
    }

    @Test
    void aRefusedChangeSaysWhy() {
        assertThat(ExpenseStatusPolicy.mayChange(WAITING_APPROVAL, false)).contains(ErrorCode.EXPENSE_SENDER_ONLY);
        assertThat(ExpenseStatusPolicy.mayChange(REJECTED, false)).contains(ErrorCode.EXPENSE_SENDER_ONLY);
        for (boolean sender : new boolean[] {true, false}) {
            assertThat(ExpenseStatusPolicy.mayChange(APPROVED, sender)).contains(ErrorCode.EXPENSE_APPROVED_LOCKED);
            assertThat(ExpenseStatusPolicy.mayChange(CANCELLED, sender)).contains(ErrorCode.EXPENSE_CANCELLED);
        }
    }

    @ParameterizedTest
    @EnumSource(ExpenseStatus.class)
    void everythingButACancelledExpenseCanBeCancelled(ExpenseStatus current) {
        if (current == CANCELLED) {
            assertThat(ExpenseStatusPolicy.mayCancel(current)).contains(ErrorCode.EXPENSE_CANCELLED);
        } else {
            assertThat(ExpenseStatusPolicy.mayCancel(current)).isEmpty();
        }
    }

    /** BR-4: only a waiting expense, and never by its Sender. */
    @ParameterizedTest
    @EnumSource(ExpenseStatus.class)
    void onlySomebodyElseDecidesOnAWaitingExpense(ExpenseStatus current) {
        if (current == WAITING_APPROVAL) {
            assertThat(ExpenseStatusPolicy.mayDecide(current, false)).isEmpty();
            assertThat(ExpenseStatusPolicy.mayDecide(current, true)).contains(ErrorCode.EXPENSE_OWN_APPROVAL);
        } else {
            assertThat(ExpenseStatusPolicy.mayDecide(current, false)).contains(ErrorCode.EXPENSE_NOT_WAITING);
            assertThat(ExpenseStatusPolicy.mayDecide(current, true)).contains(ErrorCode.EXPENSE_NOT_WAITING);
        }
    }

    /** BR-11. */
    @Test
    void onlyRecordedAndApprovedAreCounted() {
        assertThat(ExpenseStatus.values()).filteredOn(ExpenseStatus::isCounted).containsExactlyInAnyOrder(RECORDED, APPROVED);
    }
}
