package com.hsp.statement.entity;

/** Why a line of a statement is no payment of a flat. {@code OTHER} needs a note. */
public enum SetAsideReason { INTEREST, CASH_OR_CHEQUE_RECORDED, PAYMENT_GATEWAY, OTHER_INCOME,
    /** Design 13.4 (A-5): the answer "It is this receipt" to a hint. */
    ALREADY_RECORDED, OTHER }
