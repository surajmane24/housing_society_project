package com.hsp.statement.reading;

import com.hsp.common.spreadsheet.CellValue;
import com.hsp.common.spreadsheet.RowData;
import com.hsp.common.spreadsheet.SpreadsheetReader;
import com.hsp.statement.reading.StatementLayout.AmountForm;
import com.hsp.statement.reading.StatementWords.Field;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Finds the headings of a statement and which column is which (AC-2.2, AC-2.5). The first of the first 40 rows in which a word for the date, one for the text and one for
 * money stand in three cells is the heading row.
 */
public final class StatementLayouts {

    private StatementLayouts() {}

    /**
     * What a person confirmed for a bank account.
     *
     * @param headings the texts of the heading row at that time, as {@link #headings} gives them; no cell of a transaction
     */
    public record Remembered(StatementLayout layout, List<String> headings) {}

    public enum Source { REMEMBERED, PROPOSED, CHOOSE_ROW }

    /**
     * @param layout null when {@code CHOOSE_ROW}: no heading row was found
     * @param changed there is a remembered layout and it does not fit this file (AC-2.5)
     */
    public record Found(StatementLayout layout, Source source, boolean changed) {}

    /** Whether these rows hold a heading row; for choosing the sheet of a workbook. */
    public static boolean hasHeadings(List<RowData> top) {
        return propose(top).isPresent();
    }

    /** @param remembered null when nothing was confirmed for this bank account yet */
    public static Found find(List<RowData> rows, Remembered remembered) {
        List<RowData> top = top(rows);
        if (remembered != null) {
            for (RowData row : top) {
                if (normalised(headings(row)).equals(normalised(remembered.headings()))) { // perhaps some rows higher or lower than last time
                    return new Found(new StatementLayout(row.rowNumber(), remembered.layout().columns(), remembered.layout().amountForm()), Source.REMEMBERED, false);
                }
            }
        }
        return propose(top).map(l -> new Found(l, Source.PROPOSED, remembered != null)).orElse(new Found(null, Source.CHOOSE_ROW, remembered != null));
    }

    /** The texts of a row, for the screen and for {@link Remembered}; an empty cell is an empty text. */
    public static List<String> headings(RowData row) {
        return row.cells().stream().map(c -> c.text() == null ? "" : c.text().strip()).toList();
    }

    private static List<RowData> top(List<RowData> rows) {
        return rows.stream().takeWhile(r -> r.rowNumber() <= SpreadsheetReader.TOP_ROWS).toList();
    }

    private static Optional<StatementLayout> propose(List<RowData> rows) {
        for (RowData row : top(rows)) {
            Map<Field, Integer> columns = columns(row);
            boolean money = columns.containsKey(Field.moneyIn) || columns.containsKey(Field.moneyOut) || columns.containsKey(Field.amount);
            if (columns.containsKey(Field.date) && columns.containsKey(Field.text) && money) {
                return Optional.of(layout(row.rowNumber(), columns));
            }
        }
        return Optional.empty();
    }

    private static StatementLayout layout(int row, Map<Field, Integer> columns) {
        AmountForm form;
        if (columns.containsKey(Field.moneyIn) || !columns.containsKey(Field.amount)) {
            form = AmountForm.TWO_COLUMNS;
            columns.remove(Field.amount);
            columns.remove(Field.drCr);
        } else {
            form = columns.containsKey(Field.drCr) ? AmountForm.ONE_COLUMN_DRCR_COLUMN : AmountForm.ONE_COLUMN_CR_SUFFIX;
            columns.remove(Field.moneyOut);
        }
        return new StatementLayout(row, StatementLayout.Columns.of(columns), form);
    }

    /** Each field gets the column with its best word; no column gets two fields. */
    private static Map<Field, Integer> columns(RowData row) {
        List<String> cells = normalised(headings(row));
        Map<Field, Integer> found = new EnumMap<>(Field.class);
        Set<Integer> used = new HashSet<>();
        for (Field field : Field.values()) {
            for (String word : StatementWords.ALL.headings().get(field)) {
                int column = cells.indexOf(word);
                if (column >= 0 && used.add(column)) {
                    found.put(field, column);
                    break;
                }
            }
        }
        return found;
    }

    /** Small letters, no dots, no currency in brackets, one space between words and none around a slash. */
    static String normalise(String heading) {
        return heading.toLowerCase(Locale.ROOT).replace(".", " ").replaceAll("\\((?:inr|rs|\u20b9|in rs) ?\\)", " ").replaceAll("[\\s\u00a0]*/[\\s\u00a0]*", "/").replaceAll("[\\s\u00a0]+", " ").strip();
    }

    private static List<String> normalised(List<String> headings) {
        List<String> out = new ArrayList<>(headings.stream().map(StatementLayouts::normalise).toList());
        while (!out.isEmpty() && out.getLast().isEmpty()) {
            out.removeLast();
        }
        return out;
    }

    /** The heading row of this layout, if the file has it. */
    static Optional<RowData> headingRow(List<RowData> rows, StatementLayout layout) {
        return rows.stream().filter(r -> r.rowNumber() == layout.headingRow()).findFirst();
    }

    static CellValue cell(RowData row, Integer column) {
        return column == null ? CellValue.BLANK : row.cell(column);
    }
}
