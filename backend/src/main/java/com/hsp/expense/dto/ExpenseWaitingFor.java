package com.hsp.expense.dto;

/** Who has to act on a waiting expense, seen from the caller. */
public enum ExpenseWaitingFor {
    /** The caller is its Sender: another Admin or Treasurer decides (AC-6.2). */
    OTHERS
}
