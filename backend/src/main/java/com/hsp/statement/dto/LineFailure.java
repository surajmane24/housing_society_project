package com.hsp.statement.dto;

/**
 * Why a run did not record a line (AC-7.4); kept in {@code statement_line.last_failure}. Nothing of the line was recorded.
 */
public enum LineFailure {
    FLAT_GONE,
    /** 1d to 1f of the rule: the reference belongs to another payment or line. */
    REFERENCE_USED,
    ALREADY_RECORDED,
    /** The cheque number, or a payment of the same flat and amount near the date. */
    MAYBE_RECORDED,
    DATE_NOT_ALLOWED,
    NEEDS_REFERENCE,
    NEEDS_RECEIVED_FROM,
    /** HSP now thinks something else of the line, or a person changed it. */
    CHANGED_MEANWHILE,
    /** A rule of F-005 refused the payment. */
    PAYMENT_RULE,
    RECEIPT_NUMBER_LIMIT,
    /** A fault of the server, not a rule (A-8). The next run tries the line again. */
    SERVER_FAULT
}
