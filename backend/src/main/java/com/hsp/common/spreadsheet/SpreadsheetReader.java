package com.hsp.common.spreadsheet;

import com.hsp.common.spreadsheet.SpreadsheetException.Reason;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Predicate;
import org.apache.commons.compress.archivers.zip.ZipArchiveEntry;
import org.apache.commons.compress.archivers.zip.ZipArchiveInputStream;
import org.apache.poi.EncryptedDocumentException;
import org.apache.poi.openxml4j.exceptions.NotOfficeXmlFileException;
import org.apache.poi.poifs.filesystem.POIFSFileSystem;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.DateUtil;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.util.IOUtils;
import org.apache.poi.openxml4j.util.ZipSecureFile;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;

/**
 * Reads an uploaded {@code .xlsx} (ADR-010, design 5.5 step 1 and 2). Order of the checks: size, magic bytes, zip limits, the
 * version marker on the hidden sheet, the sheets, the headers, the row count, then the cells. Nothing is ever evaluated: a formula
 * cell is only flagged. External entities are off in POI's XML parsers; a zip bomb stops at the inflate-ratio and entry limits.
 *
 * <p>Zip limits (US-2, B-020, design D-8), checked by streaming the zip once and counting the REAL unpacked bytes, before POI opens
 * the file: at most {@value #MAX_PARTS} parts, {@value #MAX_PART_BYTES} bytes per part and {@value #MAX_TOTAL_BYTES} bytes in total.
 * Measured: the largest valid file (2,000 flats, 5,000 residents, every cell at its maximum length) has 5.12 MB in its biggest part
 * and 6.16 MB in total. A refusal is {@code UNPACKED_TOO_LARGE}. Every caller passes through {@link #read}, or {@link #readGrid} for a file HSP did not make.
 */
public final class SpreadsheetReader {

    private static final byte[] ZIP = {'P', 'K', 3, 4};
    private static final byte[] OLE2 = {(byte) 0xD0, (byte) 0xCF, 0x11, (byte) 0xE0, (byte) 0xA1, (byte) 0xB1, 0x1A, (byte) 0xE1};
    static final int MAX_PARTS = 40;
    static final int MAX_PART_BYTES = 6 * 1024 * 1024;
    static final int MAX_TOTAL_BYTES = 8 * 1024 * 1024;
    private static final int MAX_TEXT_BYTES = 10 * 1024 * 1024;

    static {
        ZipSecureFile.setMinInflateRatio(0.01);
        ZipSecureFile.setMaxEntrySize(MAX_PART_BYTES);
        ZipSecureFile.setMaxTextSize(MAX_TEXT_BYTES);
        IOUtils.setByteArrayMaxOverride(MAX_PART_BYTES);
    }

    /** The rows of every wanted sheet by sheet name, and the names of the other visible sheets (E-12). */
    public record Result(Map<String, List<RowData>> sheets, List<String> ignoredSheets) {}

    private SpreadsheetReader() {
    }

    /**
     * @param marker the text that must be in cell A1 of the hidden sheet {@code _hsp}; an old template has another or none
     * @param wanted the sheets that must exist, with their headers and row limits
     */
    public static Result read(byte[] data, long maxBytes, String marker, List<SheetSpec> wanted) {
        if (data == null || data.length == 0) {
            throw new SpreadsheetException(Reason.NOT_XLSX, "empty file");
        }
        if (data.length > maxBytes) {
            throw new SpreadsheetException(Reason.TOO_LARGE, "file too large");
        }
        if (!startsWith(data, ZIP)) {
            throw new SpreadsheetException(startsWith(data, OLE2) && isEncrypted(data) ? Reason.ENCRYPTED : Reason.NOT_XLSX, "not an xlsx");
        }
        checkZipLimits(data);
        try (Workbook wb = new XSSFWorkbook(new ByteArrayInputStream(data))) {
            return readWorkbook(wb, marker, wanted);
        } catch (EncryptedDocumentException e) {
            throw new SpreadsheetException(Reason.ENCRYPTED, "encrypted", e);
        } catch (NotOfficeXmlFileException e) {
            throw new SpreadsheetException(Reason.NOT_XLSX, "not an xlsx", e);
        } catch (IOException | RuntimeException e) {
            if (e instanceof SpreadsheetException se) {
                throw se;
            }
            throw new SpreadsheetException(Reason.UNREADABLE, "unreadable", e);
        }
    }

    /** A number with more digits was cut by the program that wrote the file: a spreadsheet keeps 15 digits. */
    private static final double TOO_MANY_DIGITS = 1e15;
    /** The first rows of a sheet, in which {@code readGrid} looks for the headings. */
    public static final int TOP_ROWS = 40;

    /**
     * The cells of a file that HSP did not make (F-012.1, ADR-010 remark of 2026-12-31): no template marker, no fixed headings, the same guards in the same order as
     * {@link #read} and with {@code limits} that are smaller than those of the process. Nothing is worked out: a formula or error cell is flagged. A number of 16 and more
     * digits is an empty cell, because its last digits are lost in every spreadsheet and a wrong reference is worse than none.
     *
     * @param headings whether these rows (the first {@value #TOP_ROWS} of a sheet) hold the headings that are looked for; the first visible sheet with them is read, else
     *     the first visible sheet that holds something
     */
    public static Grid readGrid(byte[] data, GridLimits limits, Predicate<List<RowData>> headings) {
        if (data == null || data.length == 0) {
            throw new SpreadsheetException(Reason.EMPTY, "empty file");
        }
        if (data.length > limits.maxFileBytes()) {
            throw new SpreadsheetException(Reason.TOO_LARGE, "file too large");
        }
        if (!startsWith(data, ZIP)) {
            throw new SpreadsheetException(startsWith(data, OLE2) && isEncrypted(data) ? Reason.ENCRYPTED : Reason.NOT_XLSX, "not an xlsx");
        }
        checkZipLimits(data, Math.min(limits.maxPartBytes(), MAX_PART_BYTES), Math.min(limits.maxTotalBytes(), MAX_TOTAL_BYTES));
        try (Workbook wb = new XSSFWorkbook(new ByteArrayInputStream(data))) {
            return grid(wb, limits, headings);
        } catch (EncryptedDocumentException e) {
            throw new SpreadsheetException(Reason.ENCRYPTED, "encrypted");
        } catch (NotOfficeXmlFileException e) {
            throw new SpreadsheetException(Reason.NOT_XLSX, "not an xlsx");
        } catch (IOException | RuntimeException e) {
            if (e instanceof SpreadsheetException se) {
                throw se;
            }
            throw new SpreadsheetException(Reason.UNREADABLE, "unreadable: " + e.getClass().getName()); // not the cause: its text can hold a cell
        }
    }

    private static Grid grid(Workbook wb, GridLimits limits, Predicate<List<RowData>> headings) {
        Sheet chosen = null;
        Sheet first = null;
        int filled = 0;
        for (int i = 0; i < wb.getNumberOfSheets(); i++) {
            if (wb.isSheetHidden(i) || wb.isSheetVeryHidden(i)) {
                continue;
            }
            Sheet sheet = wb.getSheetAt(i);
            List<RowData> top = rows(sheet, limits, TOP_ROWS);
            if (top.isEmpty() && rows(sheet, limits, Integer.MAX_VALUE).isEmpty()) {
                continue;
            }
            filled++;
            first = first == null ? sheet : first;
            if (chosen == null && headings.test(top)) {
                chosen = sheet;
            }
        }
        if (first == null) {
            throw new SpreadsheetException(Reason.EMPTY, "no visible sheet with anything on it");
        }
        return new Grid(rows(chosen == null ? first : chosen, limits, Integer.MAX_VALUE), filled > 1);
    }

    /** The rows that hold something, up to this row number. */
    private static List<RowData> rows(Sheet sheet, GridLimits limits, int lastRow) {
        List<RowData> rows = new ArrayList<>();
        for (Row row : sheet) {
            int number = row.getRowNum() + 1;
            if (number > lastRow) {
                break;
            }
            List<CellValue> cells = new ArrayList<>();
            for (Cell cell : row) {
                boolean cut = cell.getCellType() == CellType.NUMERIC && Math.abs(cell.getNumericCellValue()) >= TOO_MANY_DIGITS;
                CellValue value = cut ? CellValue.BLANK : text(cell);
                if (!value.isBlank()) {
                    Grid.put(cells, cell.getColumnIndex(), value, limits);
                }
            }
            if (!cells.isEmpty()) {
                Grid.checkRow(number, limits);
                rows.add(new RowData(number, cells));
            }
        }
        return rows;
    }

    static void checkZipLimits(byte[] data) {
        checkZipLimits(data, MAX_PART_BYTES, MAX_TOTAL_BYTES);
    }

    /** Streams the zip once and counts the real unpacked bytes (the sizes in the headers can lie). */
    private static void checkZipLimits(byte[] data, int maxPart, int maxTotal) {
        long total = 0;
        int parts = 0;
        byte[] buffer = new byte[8192];
        try (ZipArchiveInputStream zip = new ZipArchiveInputStream(new ByteArrayInputStream(data), "UTF-8", true, true)) {
            ZipArchiveEntry entry;
            while ((entry = zip.getNextEntry()) != null) {
                if (++parts > MAX_PARTS) {
                    throw new SpreadsheetException(Reason.UNPACKED_TOO_LARGE, "zip limits: parts");
                }
                long part = 0;
                int n;
                while ((n = zip.read(buffer)) != -1) {
                    part += n;
                    total += n;
                    if (part > maxPart || total > maxTotal) {
                        throw new SpreadsheetException(Reason.UNPACKED_TOO_LARGE, "zip limits: bytes");
                    }
                }
            }
        } catch (IOException | RuntimeException e) {
            if (e instanceof SpreadsheetException se) {
                throw se;
            }
            throw new SpreadsheetException(Reason.UNREADABLE, "unreadable zip", e);
        }
    }

    private static Result readWorkbook(Workbook wb, String marker, List<SheetSpec> wanted) {
        Sheet marked = wb.getSheet("_hsp");
        String found = marked == null || marked.getRow(0) == null || marked.getRow(0).getCell(0) == null ? null : text(marked.getRow(0).getCell(0)).text();
        if (!marker.equals(found)) {
            throw new SpreadsheetException(Reason.OLD_TEMPLATE, "version marker missing or different");
        }
        Map<String, List<RowData>> sheets = new LinkedHashMap<>();
        List<String> known = new ArrayList<>();
        for (SheetSpec spec : wanted) {
            known.add(spec.name().toLowerCase(Locale.ROOT));
            Sheet sheet = wb.getSheet(spec.name());
            if (sheet == null) {
                throw new SpreadsheetException(Reason.MISSING_SHEET, "sheet " + spec.name() + " missing");
            }
            sheets.put(spec.name(), readSheet(sheet, spec));
        }
        List<String> ignored = new ArrayList<>();
        for (int i = 0; i < wb.getNumberOfSheets(); i++) {
            String name = wb.getSheetName(i);
            if (!"_hsp".equals(name) && !"Instructions".equalsIgnoreCase(name) && !known.contains(name.toLowerCase(Locale.ROOT)) && !wb.isSheetHidden(i)) {
                ignored.add(name);
            }
        }
        return new Result(sheets, ignored);
    }

    private static List<RowData> readSheet(Sheet sheet, SheetSpec spec) {
        Row header = sheet.getRow(0);
        List<String> headers = spec.headers();
        for (int c = 0; c < headers.size(); c++) {
            String actual = header == null || header.getCell(c) == null ? "" : text(header.getCell(c)).text();
            if (actual == null || !actual.strip().equalsIgnoreCase(headers.get(c))) {
                throw new SpreadsheetException(Reason.WRONG_COLUMNS, "column " + (c + 1) + " of " + spec.name());
            }
        }
        if (sheet.getLastRowNum() > spec.maxRows()) { // row index 0 is the header, so the last index equals the number of data rows
            throw new SpreadsheetException(Reason.TOO_MANY_ROWS, "more than " + spec.maxRows() + " rows on " + spec.name());
        }
        List<RowData> rows = new ArrayList<>();
        for (int r = 1; r <= sheet.getLastRowNum(); r++) {
            Row row = sheet.getRow(r);
            if (row == null) {
                continue;
            }
            List<CellValue> cells = new ArrayList<>(headers.size());
            boolean blank = true;
            for (int c = 0; c < headers.size(); c++) {
                Cell cell = row.getCell(c);
                CellValue value = cell == null ? CellValue.BLANK : text(cell);
                blank &= value.isBlank();
                cells.add(value);
            }
            if (!blank) {
                rows.add(new RowData(r + 1, cells));
            }
        }
        return rows;
    }

    /** Reads one cell without evaluating it. */
    static CellValue text(Cell cell) {
        CellType type = cell.getCellType();
        switch (type) {
            case STRING:
                return new CellValue(cell.getStringCellValue(), null, false);
            case NUMERIC:
                if (DateUtil.isCellDateFormatted(cell)) {
                    LocalDate date = cell.getLocalDateTimeCellValue() == null ? null : cell.getLocalDateTimeCellValue().toLocalDate();
                    return new CellValue(date == null ? null : date.toString(), date, false);
                }
                return new CellValue(BigDecimal.valueOf(cell.getNumericCellValue()).stripTrailingZeros().toPlainString(), null, false);
            case BOOLEAN:
                return new CellValue(cell.getBooleanCellValue() ? "TRUE" : "FALSE", null, false);
            case FORMULA:
            case ERROR:
                return new CellValue(null, null, true);
            default:
                return CellValue.BLANK;
        }
    }

    private static boolean startsWith(byte[] data, byte[] prefix) {
        if (data.length < prefix.length) {
            return false;
        }
        for (int i = 0; i < prefix.length; i++) {
            if (data[i] != prefix[i]) {
                return false;
            }
        }
        return true;
    }

    /** A password-protected {@code .xlsx} is an OLE2 container with an {@code EncryptedPackage} stream. */
    private static boolean isEncrypted(byte[] data) {
        try (POIFSFileSystem fs = new POIFSFileSystem(new ByteArrayInputStream(data))) {
            return fs.getRoot().hasEntry("EncryptedPackage");
        } catch (IOException | RuntimeException e) {
            return false;
        }
    }
}
