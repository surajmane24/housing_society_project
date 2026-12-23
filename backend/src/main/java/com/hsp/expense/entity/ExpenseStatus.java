package com.hsp.expense.entity;

import java.util.Set;

/** The state of an expense (F-007 requirements 2). Which state follows a save is decided only by {@code ExpenseStatusPolicy}. */
public enum ExpenseStatus {
    /** Saved while the approval was Off. */
    RECORDED,
    WAITING_APPROVAL,
    APPROVED,
    REJECTED,
    /** Final. */
    CANCELLED;

    /** BR-11: only these are in totals. The one place of this rule (C-2). */
    public static final Set<ExpenseStatus> COUNTED = Set.of(RECORDED, APPROVED);

    public boolean isCounted() {
        return COUNTED.contains(this);
    }
}
