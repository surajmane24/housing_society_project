package com.hsp.billing.entity;

/** Stored as text (design 4.5). PENALTY is the "Late fee" line of F-005: no head, method, rate or quantity (V17).
 * ONE_TIME_CHARGE (F-006, V20) is the only line of a one-time bill: no head, but method, rate and quantity. A fine is such a line, never a PENALTY. */
public enum BillLineSource { CHARGE_HEAD, PENALTY, ONE_TIME_CHARGE }
