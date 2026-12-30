package com.hsp.common.spreadsheet;

import java.io.IOException;
import java.io.OutputStream;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.Font;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.SheetVisibility;
import org.apache.poi.xssf.streaming.SXSSFWorkbook;

/**
 * Writes an {@code .xlsx} (ADR-010, BR-15, AC-12.2). <b>Every text is a string cell, never a formula</b>; a text that starts with
 * {@code =}, {@code +}, {@code -}, {@code @}, a tab or a carriage return also gets the "quote prefix" style, so a spreadsheet shows
 * it as text and does not run it. In this format {@code _x003D_} stands for a character ({@code =}); typed text with such a code is written so that
 * the reader gets the typed characters (B-082). The value of a cell is unchanged, so an exported file imports again. Streaming (SXSSF), so a
 * large export does not keep every row in memory; the rows on their way are kept in compressed temporary files, deleted at the end.
 */
public final class SpreadsheetWriter {

    private static final int MAX_TEXT = 32_000; // Excel allows 32,767 characters in a cell
    private static final Pattern CHARACTER_CODE = Pattern.compile("_x[0-9A-Fa-f]{4}_");
    private static final String UNDERSCORE = "_x005F_";
    private static final String DATE_FORMAT = "dd-mm-yyyy";

    /**
     * A sheet to write. {@code rows} hold {@code String}, {@code LocalDate}, {@code Number}, a value of {@link Cells} or {@code null}. A plain
     * date or number keeps the simple look that an import reads back; a report uses {@link Cells}. {@code hidden} hides the
     * sheet (the version marker). {@code widths} are in characters, empty for the default.
     */
    public record Sheet(String name, List<String> headers, Iterable<? extends List<?>> rows, boolean hidden, List<Integer> widths) {
        public Sheet(String name, List<String> headers, Iterable<? extends List<?>> rows) {
            this(name, headers, rows, false, List.of());
        }
    }

    private SpreadsheetWriter() {
    }

    /** True when a spreadsheet could run the text as a formula (the first character decides). */
    public static boolean needsQuotePrefix(String text) {
        if (text == null || text.isEmpty()) {
            return false;
        }
        char first = text.charAt(0);
        return first == '=' || first == '+' || first == '-' || first == '@' || first == '\t' || first == '\r';
    }

    /** The text as it stands in the file: at most {@link #MAX_TEXT} characters, and an underscore that begins a character code is written as a code itself. */
    static String inFile(String text) {
        Matcher code = CHARACTER_CODE.matcher(text);
        StringBuilder out = null;
        int done = 0;
        int from = 0;
        while (code.find(from)) {
            out = out == null ? new StringBuilder(text.length() + 60) : out;
            out.append(text, done, code.start()).append(UNDERSCORE);
            done = code.start() + 1;
            from = done + 5; // the last underscore of a code can begin the next one
            if (out.length() > MAX_TEXT) {
                break;
            }
        }
        if (out == null) {
            return text.length() > MAX_TEXT ? text.substring(0, MAX_TEXT) : text;
        }
        out.append(text, done, text.length());
        if (out.length() <= MAX_TEXT) {
            return out.toString();
        }
        int end = MAX_TEXT;
        int last = out.lastIndexOf(UNDERSCORE, end);
        return out.substring(0, last >= 0 && last + UNDERSCORE.length() > end ? last : end); // no code is cut in two
    }

    public static void write(OutputStream out, List<Sheet> sheets) throws IOException {
        SXSSFWorkbook wb = new SXSSFWorkbook(100);
        wb.setCompressTempFiles(true);
        try {
            Styles styles = new Styles(wb);
            for (Sheet spec : sheets) {
                org.apache.poi.ss.usermodel.Sheet sheet = wb.createSheet(spec.name());
                for (int c = 0; c < spec.widths().size(); c++) {
                    sheet.setColumnWidth(c, Math.min(255, spec.widths().get(c)) * 256);
                }
                int rowIndex = 0;
                if (!spec.headers().isEmpty()) {
                    Row header = sheet.createRow(rowIndex++);
                    for (int c = 0; c < spec.headers().size(); c++) {
                        write(header.createCell(c), Cells.bold(spec.headers().get(c)), styles);
                    }
                }
                for (List<?> values : spec.rows()) {
                    Row row = sheet.createRow(rowIndex++);
                    for (int c = 0; c < values.size(); c++) {
                        write(row.createCell(c), values.get(c), styles);
                    }
                }
                if (spec.hidden()) {
                    wb.setSheetVisibility(wb.getSheetIndex(spec.name()), SheetVisibility.HIDDEN);
                }
            }
            wb.write(out);
        } finally {
            wb.dispose();
            wb.close();
        }
    }

    /** The looks of a cell. Each is made once for a file and only when a cell needs it, so a file without typed cells stays as small as before. */
    private static final class Styles {

        private record Look(String format, boolean bold, boolean quoted) {}

        private final SXSSFWorkbook wb;
        private final Font boldFont;
        private final Map<Look, CellStyle> made = new HashMap<>();

        Styles(SXSSFWorkbook wb) {
            this.wb = wb;
            this.boldFont = wb.createFont();
            this.boldFont.setBold(true);
        }

        /** {@code format} null: the general format. */
        void apply(Cell cell, String format, boolean bold, boolean quoted) {
            if (format != null || bold || quoted) {
                cell.setCellStyle(made.computeIfAbsent(new Look(format, bold, quoted), this::make));
            }
        }

        private CellStyle make(Look look) {
            CellStyle style = wb.createCellStyle();
            if (look.format() != null) {
                style.setDataFormat(wb.createDataFormat().getFormat(look.format()));
            }
            if (look.bold()) {
                style.setFont(boldFont);
            }
            style.setQuotePrefixed(look.quoted());
            return style;
        }
    }

    private static void write(Cell cell, Object given, Styles styles) {
        boolean bold = given instanceof Cells.Bold;
        Object value = given instanceof Cells.Bold b ? b.value() : given;
        switch (value) {
            case null -> { }
            case Cells.Money money -> {
                cell.setCellValue(money.amount().doubleValue());
                styles.apply(cell, Cells.MONEY_FORMAT, bold, false);
            }
            case Cells.Count count -> {
                cell.setCellValue(count.number());
                styles.apply(cell, Cells.COUNT_FORMAT, bold, false);
            }
            case Cells.Day day -> {
                cell.setCellValue(day.date());
                styles.apply(cell, Cells.DATE_FORMAT, bold, false);
            }
            case LocalDate date -> {
                cell.setCellValue(date);
                styles.apply(cell, DATE_FORMAT, bold, false);
            }
            case Number number -> {
                cell.setCellValue(number.doubleValue());
                styles.apply(cell, null, bold, false);
            }
            default -> {
                String text = value.toString();
                cell.setCellValue(inFile(text)); // a string cell, whatever the text looks like
                styles.apply(cell, null, bold, needsQuotePrefix(text)); // decided by the typed text alone, also when it is bold
            }
        }
    }
}
