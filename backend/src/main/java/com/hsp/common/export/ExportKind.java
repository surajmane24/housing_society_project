package com.hsp.common.export;

/** What was exported: the code in the audit row and in the log (F-012 AC-11.3). */
public enum ExportKind {
    /** Always a whole financial year: there is no shorter one to choose. */
    COLLECTIONS_EXPENSES(false),
    COMPLAINT_STATISTICS(true),
    DUES(false),
    PAYMENTS(true),
    EXPENSES(true),
    FLATS(false);

    private final boolean shorterPeriod;

    ExportKind(boolean shorterPeriod) {
        this.shorterPeriod = shorterPeriod;
    }

    /** Whether a person whose file takes too long can choose a shorter period (B-083). */
    boolean hasShorterPeriod() {
        return shorterPeriod;
    }
}
