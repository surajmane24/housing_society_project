package com.hsp.common.export;

import com.hsp.common.export.ReportDocument.Facts;
import com.hsp.common.export.ReportDocument.Head;
import com.hsp.common.export.ReportDocument.Kind;
import com.hsp.common.export.ReportDocument.Section;
import com.hsp.common.export.ReportDocument.Table;
import com.hsp.common.money.InrFormat;
import com.hsp.common.pdf.PdfDocument;
import com.hsp.common.time.DateText;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/** A {@link ReportDocument} as an A4 PDF: the four first lines on every page, the same content as the Excel file, amounts with the rupee sign and Indian grouping (AC-9.1, 9.2). */
final class PdfReportRenderer {

    /** AC-9.6: every file names the society and a person, and the font has two scripts (ADR-014). */
    static final String FONT_NOTE = "Names in scripts other than Latin and Devanagari appear as ? in this PDF. The Excel file shows them.";

    private PdfReportRenderer() {}

    static byte[] render(Head head, ReportDocument doc) {
        PdfDocument pdf = PdfDocument.create(new PdfDocument.PageSetup(doc.reportName(), doc.landscape(), List.of(head.societyName(), doc.reportName(), doc.period(), head.madeLine())));
        doc.lines().forEach(l -> {
            if (l.label() == null) {
                pdf.note(l.value());
            } else {
                pdf.rows(l.label(), l.value());
            }
        });
        for (Section section : doc.sections()) {
            pdf.gap(6);
            switch (section) {
                case Facts facts -> {
                    title(pdf, facts.title());
                    facts.facts().forEach(f -> pdf.rows(f.label(), text(f.kind(), f.value())));
                }
                case Table<?> table -> table(pdf, table);
            }
        }
        return pdf.gap(6).note(FONT_NOTE).toBytes();
    }

    private static <R> void table(PdfDocument pdf, Table<R> table) {
        title(pdf, table.title());
        List<List<String>> rows = new ArrayList<>();
        for (R r : table.rows()) {
            rows.add(table.columns().stream().map(c -> text(c.kind(), c.value().apply(r))).toList());
        }
        boolean empty = rows.isEmpty();
        boolean total = !empty && table.totals() != null;
        if (total) {
            List<Object> totals = table.totals().get();
            List<String> cells = new ArrayList<>();
            for (int i = 0; i < totals.size(); i++) {
                cells.add(text(i == 0 ? Kind.TEXT : table.columns().get(i).kind(), totals.get(i)));
            }
            rows.add(cells);
        }
        pdf.table(table.columns().stream().map(c -> new PdfDocument.Column(c.heading(), c.share(), c.kind() == Kind.MONEY || c.kind() == Kind.COUNT)).toList(), rows, total ? 1 : 0);
        if (empty) {
            pdf.note(table.emptyText());
        }
    }

    private static void title(PdfDocument pdf, String title) {
        if (title != null) {
            pdf.subheading(title);
        }
    }

    private static String text(Kind kind, Object value) {
        if (value == null) {
            return "";
        }
        return switch (kind) {
            case TEXT -> (String) value;
            case MONEY -> InrFormat.format((BigDecimal) value).replace("-", PdfDocument.MINUS);
            case COUNT -> String.valueOf((long) (Long) value);
            case DATE -> DateText.date((LocalDate) value);
        };
    }
}
