package com.hsp.expense.entity;

/** How the vendor was paid; an optional note that changes nothing (BR-9). */
public enum ExpensePaymentMode {
    CASH,
    CHEQUE,
    UPI,
    BANK_TRANSFER
}
