package com.hsp.billing.dto;

/** How much of a live bill is paid. A cancelled bill has none (null). */
public enum BillPaymentStatus { UNPAID, PARTLY_PAID, PAID }
