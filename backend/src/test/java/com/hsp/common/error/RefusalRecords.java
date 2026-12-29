package com.hsp.common.error;

/** TEST ONLY. The record that an error leaves after the roll-back, written as {@link GlobalExceptionHandler} does it. */
public final class RefusalRecords {

    private RefusalRecords() {}

    public static void write(HspException refusal) {
        refusal.afterRollback();
    }
}
