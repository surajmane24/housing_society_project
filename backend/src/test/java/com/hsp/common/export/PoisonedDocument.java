package com.hsp.common.export;

import com.hsp.common.export.ReportDocument.Column;
import com.hsp.common.export.ReportDocument.Kind;
import com.hsp.common.export.ReportDocument.Line;
import com.hsp.common.export.ReportDocument.Section;
import com.hsp.common.export.ReportDocument.Table;

/**
 * Test helper (F-012 AC-11.1): the document of a feature with a dangerous text in EVERY text column and in the value of every line. It finds the text columns itself
 * ({@code kind == TEXT}), so a column that is added later is covered without a change of a test.
 */
public final class PoisonedDocument {

    private PoisonedDocument() {}

    public static ReportDocument of(ReportDocument doc, String bad) {
        return new ReportDocument(doc.reportName(), doc.period(), doc.lines().stream().map(l -> l.label() == null ? l : new Line(l.label(), bad)).toList(),
                doc.sections().stream().map(s -> s instanceof Table<?> t ? poisoned(t, bad) : s).toList(), doc.landscape());
    }

    /** How many dangerous cells the file of {@link #of} must have, besides its first rows. */
    public static int expected(ReportDocument doc) {
        int n = (int) doc.lines().stream().filter(l -> l.label() != null).count();
        for (Section s : doc.sections()) {
            if (s instanceof Table<?> t) {
                int rows = 0;
                for (Object ignored : t.rows()) {
                    rows++;
                }
                n += rows * (int) t.columns().stream().filter(c -> c.kind() == Kind.TEXT).count();
            }
        }
        return n;
    }

    /** The Excel file of a document, as the gate makes it. */
    public static byte[] xlsx(ReportDocument doc, String society) {
        return XlsxReportRenderer.render(new ReportDocument.Head(society, "Made on 26-Dec-2026 11:40 IST by " + society), doc);
    }

    private static <R> Table<R> poisoned(Table<R> t, String bad) {
        return new Table<>(t.title(), t.columns().stream().map(c -> c.kind() == Kind.TEXT ? new Column<R>(c.heading(), c.kind(), c.share(), r -> bad) : c).toList(), t.rows(), t.totals(), t.emptyText());
    }
}
