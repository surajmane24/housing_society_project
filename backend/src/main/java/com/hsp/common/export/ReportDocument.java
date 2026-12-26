package com.hsp.common.export;

import java.util.List;
import java.util.function.Function;
import java.util.function.Supplier;

/**
 * What a file holds, whatever its format (F-012 design 5.5). The Excel file and the PDF are written from the same description, so they cannot differ. All fixed
 * texts are English (AC-8.9); typed texts go in as they are and are made harmless by the renderers.
 *
 * @param period    for example {@code Financial year 2026-27}
 * @param lines     under the first rows: the filters and the explaining lines
 * @param landscape for a PDF with a wide table
 */
public record ReportDocument(String reportName, String period, List<Line> lines, List<Section> sections, boolean landscape) {

    /** How a column looks: an amount and a count are numbers in Excel and right aligned in the PDF. */
    public enum Kind {
        TEXT,
        MONEY,
        COUNT,
        DATE
    }

    /** {@code label} null: a sentence. The value has a cell of its own, so a typed text that starts with {@code =} is quoted there. */
    public record Line(String label, String value) {

        public static Line note(String sentence) {
            return new Line(null, sentence);
        }

        /** The value may be what somebody typed into a search box. */
        @Override
        public String toString() {
            return "Line";
        }
    }

    public sealed interface Section permits Table, Facts {}

    /**
     * @param title     null: none
     * @param rows      read once, from first to last; may be read from the database while the file is written
     * @param totals    asked after the last row: one value for each column, the first is the label; null: no total row
     * @param emptyText in place of the rows when there is none
     */
    public record Table<R>(String title, List<Column<R>> columns, Iterable<R> rows, Supplier<List<Object>> totals, String emptyText) implements Section {

        @Override
        public String toString() {
            return "Table[" + title + "]";
        }
    }

    /**
     * @param share of the width of a PDF page
     * @param value a text, {@code BigDecimal}, {@code Long} or {@code LocalDate} by the kind; null: an empty cell
     */
    public record Column<R>(String heading, Kind kind, float share, Function<R, Object> value) {}

    /** Labels with one value each. */
    public record Facts(String title, List<Fact> facts) implements Section {}

    public record Fact(String label, Kind kind, Object value) {

        @Override
        public String toString() {
            return "Fact[" + label + "]";
        }
    }

    /** The first rows that every file has: who, and when in India (AC-8.1, 9.1). */
    public record Head(String societyName, String madeLine) {

        @Override
        public String toString() {
            return "Head";
        }
    }

    /** No name, no amount, no search text in a log (AC-11.11). */
    @Override
    public String toString() {
        return "ReportDocument[" + reportName + "]";
    }
}
