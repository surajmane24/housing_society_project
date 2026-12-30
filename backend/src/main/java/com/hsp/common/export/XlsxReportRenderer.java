package com.hsp.common.export;

import com.hsp.common.export.ReportDocument.Column;
import com.hsp.common.export.ReportDocument.Facts;
import com.hsp.common.export.ReportDocument.Head;
import com.hsp.common.export.ReportDocument.Kind;
import com.hsp.common.export.ReportDocument.Section;
import com.hsp.common.export.ReportDocument.Table;
import com.hsp.common.spreadsheet.Cells;
import com.hsp.common.spreadsheet.SpreadsheetWriter;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Iterator;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.function.Function;
import java.util.function.Supplier;

/**
 * A {@link ReportDocument} as one Excel sheet: the first rows, then the sections. Every cell goes through {@link SpreadsheetWriter}, which makes texts harmless and
 * writes no formula: a total row holds a value HSP added up. The rows are written as they are read, so a long table does not lie in memory.
 */
final class XlsxReportRenderer {

    private static final int MONEY_WIDTH = 18;
    private static final int MAX_TEXT_WIDTH = 40;

    private XlsxReportRenderer() {}

    static byte[] render(Head head, ReportDocument doc) {
        List<Supplier<Iterator<List<?>>>> parts = new ArrayList<>();
        parts.add(() -> first(head, doc).iterator());
        for (Section section : doc.sections()) {
            switch (section) {
                case Facts facts -> parts.add(() -> facts(facts).iterator());
                case Table<?> table -> table(table, parts);
            }
        }
        try {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            SpreadsheetWriter.write(out, List.of(new SpreadsheetWriter.Sheet("Report", List.of(), () -> new Chain(parts.iterator()), false, widths(doc))));
            return out.toByteArray();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static List<List<?>> first(Head head, ReportDocument doc) {
        List<List<?>> rows = new ArrayList<>();
        rows.add(List.of(Cells.bold(head.societyName())));
        rows.add(List.of(Cells.bold(doc.reportName())));
        rows.add(List.of(doc.period()));
        rows.add(List.of(head.madeLine()));
        doc.lines().forEach(l -> rows.add(l.label() == null ? List.of(l.value()) : List.of(l.label(), l.value())));
        return rows;
    }

    private static List<List<?>> facts(Facts facts) {
        List<List<?>> rows = titled(facts.title());
        facts.facts().forEach(f -> rows.add(java.util.Arrays.asList(f.label(), cell(f.kind(), f.value()))));
        return rows;
    }

    private static <R> void table(Table<R> table, List<Supplier<Iterator<List<?>>>> parts) {
        parts.add(() -> {
            List<List<?>> rows = titled(table.title());
            rows.add(table.columns().stream().map(c -> Cells.bold(c.heading())).toList());
            return rows.iterator();
        });
        boolean[] any = {false};
        parts.add(() -> new Mapped<>(table.rows().iterator(), r -> {
            any[0] = true;
            List<Object> cells = new ArrayList<>(table.columns().size());
            table.columns().forEach(c -> cells.add(cell(c.kind(), c.value().apply(r))));
            return cells;
        }));
        // asked for only when the part before it has come to its end
        parts.add(() -> {
            if (!any[0]) {
                return List.<List<?>>of(List.of(table.emptyText())).iterator();
            }
            if (table.totals() == null) {
                return Collections.emptyIterator();
            }
            List<Object> cells = new ArrayList<>();
            List<Object> totals = table.totals().get();
            for (int i = 0; i < totals.size(); i++) {
                cells.add(Cells.bold(cell(i == 0 ? Kind.TEXT : table.columns().get(i).kind(), totals.get(i))));
            }
            return List.<List<?>>of(cells).iterator();
        });
    }

    /** An empty row and the title. */
    private static List<List<?>> titled(String title) {
        List<List<?>> rows = new ArrayList<>();
        rows.add(List.of());
        if (title != null) {
            rows.add(List.of(Cells.bold(title)));
        }
        return rows;
    }

    private static Object cell(Kind kind, Object value) {
        if (value == null) {
            return null;
        }
        return switch (kind) {
            case TEXT -> (String) value;
            case MONEY -> Cells.money((BigDecimal) value);
            case COUNT -> Cells.count((Long) value);
            case DATE -> Cells.date((LocalDate) value);
        };
    }

    /** Wide enough for the widest table; the lines above it run on over the empty cells beside them. */
    private static List<Integer> widths(ReportDocument doc) {
        List<Integer> widths = new ArrayList<>();
        for (Section section : doc.sections()) {
            if (section instanceof Table<?> table) {
                for (int i = 0; i < table.columns().size(); i++) {
                    Column<?> c = table.columns().get(i);
                    int wide = c.kind() == Kind.MONEY ? MONEY_WIDTH : Math.min(MAX_TEXT_WIDTH, Math.max(c.heading().length() + 2, Math.round(c.share() * 1.5f)));
                    if (i < widths.size()) {
                        widths.set(i, Math.max(widths.get(i), wide));
                    } else {
                        widths.add(wide);
                    }
                }
            }
        }
        return widths;
    }

    private record Mapped<R>(Iterator<R> from, Function<R, List<?>> row) implements Iterator<List<?>> {

        @Override
        public boolean hasNext() {
            return from.hasNext();
        }

        @Override
        public List<?> next() {
            return row.apply(from.next());
        }
    }

    /** One part after the other; a part is asked for its rows only when the one before it is written. */
    private static final class Chain implements Iterator<List<?>> {

        private final Iterator<Supplier<Iterator<List<?>>>> parts;
        private Iterator<List<?>> now = Collections.emptyIterator();

        Chain(Iterator<Supplier<Iterator<List<?>>>> parts) {
            this.parts = parts;
        }

        @Override
        public boolean hasNext() {
            while (!now.hasNext() && parts.hasNext()) {
                now = parts.next().get();
            }
            return now.hasNext();
        }

        @Override
        public List<?> next() {
            if (!hasNext()) {
                throw new NoSuchElementException();
            }
            return now.next();
        }
    }
}
