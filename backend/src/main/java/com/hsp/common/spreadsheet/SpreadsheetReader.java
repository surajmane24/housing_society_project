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
 * and 6.16 MB in total. A refusal is {@code UNPACKED_TOO_LARGE}. Every caller passes through {@link #read}.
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

    /** Streams the zip once and counts the real unpacked bytes (the sizes in the headers can lie). */
    static void checkZipLimits(byte[] data) {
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
                    if (part > MAX_PART_BYTES || total > MAX_TOTAL_BYTES) {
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
