package com.hsp.statement.matching;

/** Why a flat is meant (BR-4, BR-5), in the order the screen shows them. Only a sure sign can make a line "Matched"; weak ones never add up to a sure one. */
public enum Sign {
    BILL_NUMBER(true), FLAT_LABEL(true), REMEMBERED_UPI(true), FLAT_NUMBER(false), NAME(false), AMOUNT(false), REMEMBERED_NAME(false), REMEMBERED_SEVERAL(false), REMEMBERED_OLD(false),
    /** Beside a sure sign: the text holds something that HSP cannot place (design 16.5). Never the only sign of a flat. */
    TEXT_NOT_CLEAR(false),
    /** Beside a sure sign: the text says return, refund or reversal. Never the only sign of a flat. */
    MONEY_BACK(false);

    private final boolean sure;

    Sign(boolean sure) {
        this.sure = sure;
    }

    public boolean isSure() {
        return sure;
    }
}
