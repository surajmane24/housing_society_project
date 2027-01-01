package com.hsp.common.spreadsheet;

import com.hsp.common.spreadsheet.SpreadsheetException.Reason;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.Charset;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Reads a {@code .csv} of somebody else into a {@link Grid} (F-012.1 D-12, design 5.2; ADR-010 remark of 2026-12-31). Every cell is text and nothing is ever worked out: a
 * cell that begins with {@code =}, {@code +}, {@code -} or {@code @} stays that text; only {@code ="0042"}, which some programs write to keep zeros, is read as
 * {@code 0042}. Quotes as in RFC 4180. Encoding: a byte order mark decides, else strict UTF-8, else windows-1252. The delimiter is found in the first rows. Every limit
 * stops the reading at once, and no exception text holds anything of the file.
 */
public final class DelimitedTextReader {

    private static final char[] DELIMITERS = {',', ';', '\t', '|'};
    private static final int LOOK_AT = 40;
    private static final int LEAST_CELLS = 3;

    private DelimitedTextReader() {}

    public static Grid read(byte[] data, GridLimits limits) {
        if (data == null || data.length == 0) {
            throw new SpreadsheetException(Reason.EMPTY, "empty file");
        }
        if (data.length > limits.maxFileBytes()) {
            throw new SpreadsheetException(Reason.TOO_LARGE, "file too large");
        }
        String text = decode(data);
        if (text.isBlank()) {
            throw new SpreadsheetException(Reason.EMPTY, "empty text");
        }
        List<RowData> rows = new ArrayList<>();
        Records records = new Records(text, delimiter(text, limits), limits);
        List<CellValue> cells;
        while ((cells = records.next()) != null) {
            if (!cells.isEmpty()) {
                Grid.checkRow(records.number, limits);
                rows.add(new RowData(records.number, cells));
            }
        }
        return new Grid(rows, false);
    }

    private static String decode(byte[] data) {
        String text;
        if (startsWith(data, 0xEF, 0xBB, 0xBF)) {
            text = strict(data, 3, StandardCharsets.UTF_8);
        } else if (startsWith(data, 0xFF, 0xFE)) {
            text = strict(data, 2, StandardCharsets.UTF_16LE);
        } else if (startsWith(data, 0xFE, 0xFF)) {
            text = strict(data, 2, StandardCharsets.UTF_16BE);
        } else {
            text = strict(data, 0, StandardCharsets.UTF_8);
            text = text == null ? strict(data, 0, Charset.forName("windows-1252")) : text;
        }
        if (text == null || text.chars().anyMatch(c -> Character.isISOControl(c) && c != '\t' && c != '\n' && c != '\r')) {
            throw new SpreadsheetException(Reason.NOT_TEXT, "not a text file");
        }
        return text;
    }

    /** Null when the bytes are not in this encoding. */
    private static String strict(byte[] data, int from, Charset charset) {
        try {
            return charset.newDecoder().onMalformedInput(CodingErrorAction.REPORT).onUnmappableCharacter(CodingErrorAction.REPORT)
                    .decode(ByteBuffer.wrap(data, from, data.length - from)).toString();
        } catch (CharacterCodingException e) {
            return null;
        }
    }

    private static boolean startsWith(byte[] data, int... prefix) {
        for (int i = 0; i < prefix.length; i++) {
            if (i >= data.length || (data[i] & 0xFF) != prefix[i]) {
                return false;
            }
        }
        return true;
    }

    /** The delimiter that gives the same number of cells, at least 3, in most of the first rows that hold something. */
    private static char delimiter(String text, GridLimits limits) {
        char best = 0;
        int most = 0;
        for (char candidate : DELIMITERS) {
            int same = sameWidth(text, candidate, limits);
            if (same > most) {
                most = same;
                best = candidate;
            }
        }
        if (most == 0) {
            throw new SpreadsheetException(Reason.UNREADABLE, "no delimiter found");
        }
        return best;
    }

    private static int sameWidth(String text, char delimiter, GridLimits limits) {
        Map<Integer, Integer> rowsOfWidth = new HashMap<>();
        Records records = new Records(text, delimiter, limits);
        try {
            int looked = 0;
            List<CellValue> cells;
            while (looked < LOOK_AT && (cells = records.next()) != null) {
                if (!cells.isEmpty()) {
                    looked++;
                    if (records.width >= LEAST_CELLS) {
                        rowsOfWidth.merge(records.width, 1, Integer::sum);
                    }
                }
            }
        } catch (SpreadsheetException e) {
            // with a wrong delimiter a row can be one long cell; what was counted before it counts, and the real reading checks the limits again
            if (e.reason() == Reason.TOO_MANY_COLUMNS) {
                rowsOfWidth.merge(Integer.MAX_VALUE, 1, Integer::sum);
            }
        }
        return rowsOfWidth.values().stream().mapToInt(Integer::intValue).max().orElse(0);
    }

    /** Goes through the text once, one record at a time. */
    private static final class Records {
        private final String s;
        private final char delimiter;
        private final GridLimits limits;
        private int at;
        /** The record that {@link #next} gave last, from 1; empty lines count, as a spreadsheet program shows them. */
        private int number;
        /** Its cells, with the empty ones. */
        private int width;

        Records(String s, char delimiter, GridLimits limits) {
            this.s = s;
            this.delimiter = delimiter;
            this.limits = limits;
        }

        /** The cells without the empty ones at the end; null after the last record. */
        List<CellValue> next() {
            if (at >= s.length()) {
                return null;
            }
            number++;
            width = 0;
            List<CellValue> cells = new ArrayList<>();
            while (true) {
                String cell = cell();
                if (!cell.isBlank()) {
                    Grid.put(cells, width, new CellValue(cell, null, false), limits);
                }
                width++;
                if (at >= s.length()) {
                    return cells;
                }
                char c = s.charAt(at++);
                if (c == delimiter) {
                    continue;
                }
                if (c == '\r' && at < s.length() && s.charAt(at) == '\n') {
                    at++;
                }
                return cells;
            }
        }

        private boolean atEnd() {
            return at >= s.length() || s.charAt(at) == delimiter || s.charAt(at) == '\n' || s.charAt(at) == '\r';
        }

        private String cell() {
            int start = at;
            boolean keepsZeros = s.startsWith("=\"", at);
            if (keepsZeros) {
                at++;
            }
            if (at >= s.length() || s.charAt(at) != '"') {
                return rest(start);
            }
            at++;
            String quoted = quoted();
            int tail = at;
            String behind = rest(tail);
            if (!behind.isBlank()) {
                return keepsZeros ? s.substring(start, at) : quoted + behind;
            }
            return keepsZeros ? quoted : withoutFormulaQuotes(quoted);
        }

        private String rest(int from) {
            while (!atEnd()) {
                at++;
            }
            return s.substring(from, at);
        }

        /** After the opening quote, up to and with the closing one. Line breaks inside become a line feed. */
        private String quoted() {
            StringBuilder b = new StringBuilder();
            while (at < s.length()) {
                char c = s.charAt(at++);
                if (c == '"') {
                    if (at >= s.length() || s.charAt(at) != '"') {
                        return b.toString();
                    }
                    at++;
                } else if (c == '\r') {
                    if (at < s.length() && s.charAt(at) == '\n') {
                        at++;
                    }
                    c = '\n';
                }
                b.append(c);
                if (b.length() > limits.maxCellChars() + 3) { // the three characters of ="..." may still go
                    break;
                }
            }
            throw new SpreadsheetException(Reason.UNREADABLE, "a quote that does not close in record " + number);
        }

        /** {@code ="0042"} inside the quotes of the cell. */
        private static String withoutFormulaQuotes(String t) {
            boolean whole = t.length() >= 3 && t.startsWith("=\"") && t.endsWith("\"") && t.indexOf('"', 2) == t.length() - 1;
            return whole ? t.substring(2, t.length() - 1) : t;
        }
    }
}
