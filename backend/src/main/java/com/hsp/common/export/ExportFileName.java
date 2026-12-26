package com.hsp.common.export;

import java.time.LocalDate;
import java.util.Locale;

/** {@code HSP-<report>-<period>-<day made>.<ending>} (F-012 AC-8.6): letters, digits, dash and dot only; the name of the society is never in it. */
final class ExportFileName {

    private ExportFileName() {}

    /** @param period null for a file about today */
    static String of(String report, String period, LocalDate madeOn, ExportFormat format) {
        return "HSP-" + safe(report) + "-" + (period == null ? "" : safe(period) + "-") + madeOn + "." + format.ending();
    }

    private static String safe(String part) {
        return part.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", "-").replaceAll("^-|-$", "");
    }
}
