package com.hsp.common.spreadsheet;

import java.io.IOException;
import java.io.OutputStream;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.CreationHelper;
import org.apache.poi.ss.usermodel.Font;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.SheetVisibility;
import org.apache.poi.xssf.streaming.SXSSFWorkbook;

/**
 * Writes an {@code .xlsx} (ADR-010, BR-15, AC-12.2). <b>Every text is a string cell, never a formula</b>; a text that starts with
 * {@code =}, {@code +}, {@code -}, {@code @}, a tab or a carriage return also gets the "quote prefix" style, so a spreadsheet shows
 * it as text and does not run it. The value in the file is unchanged, so an exported file imports again. Streaming (SXSSF), so a
 * large export does not keep every row in memory.
 */
public final class SpreadsheetWriter {

    private static final int MAX_TEXT = 32_000; // Excel allows 32,767 characters in a cell
    private static final String DATE_FORMAT = "dd-mm-yyyy";

    /**
     * A sheet to write. {@code rows} hold {@code String}, {@code LocalDate}, {@code Number} or {@code null}; {@code hidden} hides the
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

    public static void write(OutputStream out, List<Sheet> sheets) throws IOException {
        SXSSFWorkbook wb = new SXSSFWorkbook(100);
        try {
            CreationHelper helper = wb.getCreationHelper();
            Font bold = wb.createFont();
            bold.setBold(true);
            CellStyle headerStyle = wb.createCellStyle();
            headerStyle.setFont(bold);
            CellStyle quoted = wb.createCellStyle();
            quoted.setQuotePrefixed(true);
            CellStyle dateStyle = wb.createCellStyle();
            dateStyle.setDataFormat(helper.createDataFormat().getFormat(DATE_FORMAT));
            for (Sheet spec : sheets) {
                org.apache.poi.ss.usermodel.Sheet sheet = wb.createSheet(spec.name());
                for (int c = 0; c < spec.widths().size(); c++) {
                    sheet.setColumnWidth(c, Math.min(255, spec.widths().get(c)) * 256);
                }
                int rowIndex = 0;
                if (!spec.headers().isEmpty()) {
                    Row header = sheet.createRow(rowIndex++);
                    for (int c = 0; c < spec.headers().size(); c++) {
                        Cell cell = header.createCell(c);
                        cell.setCellValue(spec.headers().get(c));
                        cell.setCellStyle(headerStyle);
                    }
                }
                for (List<?> values : spec.rows()) {
                    Row row = sheet.createRow(rowIndex++);
                    for (int c = 0; c < values.size(); c++) {
                        write(row.createCell(c), values.get(c), quoted, dateStyle);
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

    private static void write(Cell cell, Object value, CellStyle quoted, CellStyle dateStyle) {
        if (value == null) {
            return;
        }
        if (value instanceof LocalDate date) {
            cell.setCellValue(date);
            cell.setCellStyle(dateStyle);
        } else if (value instanceof BigDecimal number) {
            cell.setCellValue(number.doubleValue());
        } else if (value instanceof Number number) {
            cell.setCellValue(number.doubleValue());
        } else {
            String text = value.toString();
            if (text.length() > MAX_TEXT) {
                text = text.substring(0, MAX_TEXT);
            }
            cell.setCellValue(text); // a string cell, whatever the text looks like
            if (needsQuotePrefix(text)) {
                cell.setCellStyle(quoted);
            }
        }
    }
}
