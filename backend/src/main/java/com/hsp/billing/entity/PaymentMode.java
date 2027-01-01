package com.hsp.billing.entity;

/** Stored as text (F-005 design 4). */
public enum PaymentMode {
    CASH, CHEQUE, UPI, BANK_TRANSFER;

    /** The modes with a reference of the bank. They share one space of references: a UPI payment stands in a bank statement as a transfer too (F-012.1 C-14). */
    public static final java.util.Set<PaymentMode> WITH_REFERENCE = java.util.Set.of(UPI, BANK_TRANSFER);
}
