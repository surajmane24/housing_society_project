package com.hsp.common.spreadsheet;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.hsp.common.spreadsheet.SpreadsheetException.Reason;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;
import org.apache.poi.hssf.usermodel.HSSFWorkbook;
import org.apache.poi.poifs.crypt.EncryptionInfo;
import org.apache.poi.poifs.crypt.EncryptionMode;
import org.apache.poi.poifs.crypt.Encryptor;
import org.apache.poi.poifs.filesystem.POIFSFileSystem;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.util.CellRangeAddress;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** F-003 T-29 (ADR-010): the spreadsheet component reads without evaluating and writes text that can never run. */
class SpreadsheetTest {

    private static final String MARKER = "TEST-1";
    private static final List<String> HEADERS = List.of("Name", "Mobile", "Date");
    private static final SheetSpec SPEC = new SheetSpec("Data", HEADERS, 100);

    private static byte[] write(List<List<Object>> rows) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        SpreadsheetWriter.write(out, List.of(new SpreadsheetWriter.Sheet("Data", HEADERS, rows),
                new SpreadsheetWriter.Sheet("_hsp", List.of(), List.of(List.of(MARKER)), true, List.of())));
        return out.toByteArray();
    }

    private static byte[] workbook(Workbook wb) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        wb.write(out);
        wb.close();
        return out.toByteArray();
    }

    /** A workbook made with POI directly: the hidden marker sheet and a Data sheet with the headers in row 1. */
    private static XSSFWorkbook template() {
        XSSFWorkbook wb = new XSSFWorkbook();
        Sheet data = wb.createSheet("Data");
        Row header = data.createRow(0);
        for (int c = 0; c < HEADERS.size(); c++) {
            header.createCell(c).setCellValue(HEADERS.get(c));
        }
        Sheet marked = wb.createSheet("_hsp");
        marked.createRow(0).createCell(0).setCellValue(MARKER);
        wb.setSheetHidden(1, true);
        return wb;
    }

    private static SpreadsheetReader.Result read(byte[] data) {
        return SpreadsheetReader.read(data, 5_000_000, MARKER, List.of(SPEC));
    }

    @Test
    void textThatLooksLikeAFormulaIsWrittenAsTextWithTheQuotePrefixAndComesBackUnchanged() throws Exception {
        List<String> dangerous = Arrays.asList("=cmd|' /C calc'!A0", "+91 98765 43210", "-1+1", "@SUM(A1)", "\tTabbed", "\rReturn");
        List<List<Object>> rows = new ArrayList<>();
        for (String text : dangerous) {
            rows.add(Arrays.asList(text, "+919876543210", null));
        }
        rows.add(Arrays.asList("Plain Name", "x", null));
        byte[] file = write(rows);
        try (XSSFWorkbook wb = new XSSFWorkbook(new ByteArrayInputStream(file))) {
            Sheet sheet = wb.getSheet("Data");
            for (int i = 0; i < dangerous.size(); i++) {
                Cell cell = sheet.getRow(i + 1).getCell(0);
                assertThat(cell.getCellType().name()).as("cell of " + dangerous.get(i)).isEqualTo("STRING");
                assertThat(cell.getCellStyle().getQuotePrefixed()).isTrue();
                assertThat(cell.getStringCellValue()).isEqualTo(dangerous.get(i));
                Cell mobile = sheet.getRow(i + 1).getCell(1);
                assertThat(mobile.getCellType().name()).isEqualTo("STRING");
                assertThat(mobile.getCellStyle().getQuotePrefixed()).as("a number written +91... is quoted too (O-F3-1)").isTrue();
            }
            CellStyle plain = sheet.getRow(dangerous.size() + 1).getCell(0).getCellStyle();
            assertThat(plain.getQuotePrefixed()).isFalse();
        }
        List<RowData> back = read(file).sheets().get("Data");
        assertThat(back).hasSize(rows.size());
        for (int i = 0; i < dangerous.size(); i++) {
            assertThat(back.get(i).cell(0).text()).isEqualTo(dangerous.get(i));
            assertThat(back.get(i).cell(0).formula()).isFalse();
        }
    }

    /**
     * F-012 AC-2.2 (Apache POI 6.0.1): the six beginnings that a spreadsheet could run, in every column of a file with headers, dates and
     * numbers beside them. Read back by POI: text cell, same value, quote prefix. And no formula anywhere: no cell of any sheet is one, and
     * no part of the file has a formula element.
     */
    @Test
    void theSixBeginningsAreTextCellsAndNoFormulaIsAnywhereInTheFile() throws Exception {
        List<String> beginnings = List.of("=1+1", "+1", "-2+3", "@SUM(A1)", "\t=1+1", "\r=1+1", "=HYPERLINK(\"http://x\",\"y\")", "=", "+", "-", "@", "\t", "\r");
        List<List<Object>> rows = new ArrayList<>();
        for (String text : beginnings) {
            rows.add(Arrays.asList(text, text, LocalDate.of(2026, 12, 26)));
            rows.add(Arrays.asList("Plain", new java.math.BigDecimal("-12.50"), text));
        }
        byte[] file = write(rows);
        try (XSSFWorkbook wb = new XSSFWorkbook(new ByteArrayInputStream(file))) {
            Sheet sheet = wb.getSheet("Data");
            for (int i = 0; i < beginnings.size(); i++) {
                for (Cell cell : List.of(sheet.getRow(2 * i + 1).getCell(0), sheet.getRow(2 * i + 1).getCell(1), sheet.getRow(2 * i + 2).getCell(2))) {
                    String as = "cell " + cell.getAddress() + " with " + beginnings.get(i).replace("\t", "TAB").replace("\r", "CR");
                    assertThat(cell.getCellType().name()).as(as).isEqualTo("STRING");
                    assertThat(cell.getStringCellValue()).as(as).isEqualTo(beginnings.get(i));
                    assertThat(cell.getCellStyle().getQuotePrefixed()).as(as).isTrue();
                }
                assertThat(sheet.getRow(2 * i + 2).getCell(1).getCellType().name()).as("a negative number stays a number").isEqualTo("NUMERIC");
            }
            int cells = 0;
            for (Sheet any : wb) {
                for (Row row : any) {
                    for (Cell cell : row) {
                        cells++;
                        assertThat(cell.getCellType().name()).as(any.getSheetName() + " " + cell.getAddress()).isNotEqualTo("FORMULA");
                    }
                }
            }
            assertThat(cells).as("headers, rows and the marker").isEqualTo(3 + 3 * rows.size() + 1);
        }
        int sheets = 0;
        // the zip reader of the component: the streaming writer makes zip64 entries, which java.util.zip cannot read as a stream
        try (var in = new org.apache.commons.compress.archivers.zip.ZipArchiveInputStream(new ByteArrayInputStream(file), "UTF-8", true, true)) {
            org.apache.commons.compress.archivers.zip.ZipArchiveEntry entry;
            while ((entry = in.getNextEntry()) != null) {
                String xml = new String(in.readAllBytes(), StandardCharsets.UTF_8);
                sheets += entry.getName().startsWith("xl/worksheets/") ? 1 : 0;
                assertThat(xml).as(entry.getName()).doesNotContainPattern("<([a-z]+:)?f[ >/]");
                assertThat(entry.getName()).as("the calculation chain exists only for formulas").doesNotContain("calcChain");
            }
        }
        assertThat(sheets).isEqualTo(2);
    }

    /** F-012 AC-2.1 (Apache POI 6.0.1): the limits of the zip library are the ones this component sets, not the wider ones of the library. */
    @Test
    void theZipLimitsOfTheLibraryAreOurs() {
        assertThatThrownBy(() -> read(new byte[0])).isInstanceOf(SpreadsheetException.class); // the reader is loaded and has set them
        assertThat(org.apache.poi.openxml4j.util.ZipSecureFile.getMinInflateRatio()).isEqualTo(0.01);
        assertThat(org.apache.poi.openxml4j.util.ZipSecureFile.getMaxEntrySize()).isEqualTo(6L * 1024 * 1024);
        assertThat(org.apache.poi.openxml4j.util.ZipSecureFile.getMaxTextSize()).isEqualTo(10L * 1024 * 1024);
    }

    @Test
    void aFormulaCellIsFlaggedAndNeverEvaluated() throws Exception {
        XSSFWorkbook wb = template();
        Row row = wb.getSheet("Data").createRow(1);
        row.createCell(0).setCellFormula("1+1");
        row.createCell(1).setCellValue("9876543210");
        row.createCell(2).setCellFormula("TODAY()");
        List<RowData> rows = read(workbook(wb)).sheets().get("Data");
        assertThat(rows).hasSize(1);
        assertThat(rows.get(0).cell(0).formula()).isTrue();
        assertThat(rows.get(0).cell(0).text()).as("the formula text and its result are not read").isNull();
        assertThat(rows.get(0).cell(1).formula()).isFalse();
        assertThat(rows.get(0).cell(2).formula()).isTrue();
    }

    @Test
    void textThatStartsWithAnEqualsSignIsJustText() throws Exception {
        XSSFWorkbook wb = template();
        wb.getSheet("Data").createRow(1).createCell(0).setCellValue("=HYPERLINK(\"http://x\")");
        RowData row = read(workbook(wb)).sheets().get("Data").get(0);
        assertThat(row.cell(0).formula()).isFalse();
        assertThat(row.cell(0).text()).isEqualTo("=HYPERLINK(\"http://x\")");
    }

    @Test
    void aPasswordProtectedFileIsRefusedAsEncrypted() throws Exception {
        byte[] plain = write(List.<List<Object>>of(List.of("A", "B")));
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (POIFSFileSystem fs = new POIFSFileSystem()) {
            EncryptionInfo info = new EncryptionInfo(EncryptionMode.agile);
            Encryptor encryptor = info.getEncryptor();
            encryptor.confirmPassword("secret");
            try (var stream = encryptor.getDataStream(fs)) {
                stream.write(plain);
            }
            fs.writeFilesystem(out);
        }
        assertThatThrownBy(() -> read(out.toByteArray())).isInstanceOfSatisfying(SpreadsheetException.class, e -> assertThat(e.reason()).isEqualTo(Reason.ENCRYPTED));
    }

    @Test
    void anOldXlsFileWithTheXlsxNameIsRefused() throws Exception {
        byte[] xls = workbook(new HSSFWorkbook());
        assertThatThrownBy(() -> read(xls)).isInstanceOfSatisfying(SpreadsheetException.class, e -> assertThat(e.reason()).isEqualTo(Reason.NOT_XLSX));
        assertThatThrownBy(() -> read("hello".getBytes(StandardCharsets.UTF_8))).isInstanceOfSatisfying(SpreadsheetException.class,
                e -> assertThat(e.reason()).isEqualTo(Reason.NOT_XLSX));
        assertThatThrownBy(() -> read(new byte[0])).isInstanceOfSatisfying(SpreadsheetException.class, e -> assertThat(e.reason()).isEqualTo(Reason.NOT_XLSX));
    }

    @Test
    void aZipBombStopsAtTheZipLimits() throws Exception {
        byte[] file = replaceEntry(workbook(template()), "xl/worksheets/sheet1.xml", hugeSheet());
        assertThat(file.length).as("the bomb is small on the wire").isLessThan(500_000);
        assertThatThrownBy(() -> read(file)).isInstanceOfSatisfying(SpreadsheetException.class, e -> assertThat(e.reason()).isEqualTo(Reason.UNPACKED_TOO_LARGE));
    }

    @Test
    void anExternalEntityInASheetIsNotReadAndTheFileIsRefused(@TempDir Path dir) throws Exception {
        Path secret = dir.resolve("secret.txt");
        Files.writeString(secret, "TOP-SECRET-VALUE-4711");
        String xml = "<?xml version=\"1.0\" encoding=\"UTF-8\"?><!DOCTYPE x [<!ENTITY xxe SYSTEM \"" + secret.toUri() + "\">]>"
                + "<worksheet xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\"><sheetData>"
                + "<row r=\"2\"><c r=\"A2\" t=\"inlineStr\"><is><t>&xxe;</t></is></c></row></sheetData></worksheet>";
        byte[] file = replaceEntry(workbook(template()), "xl/worksheets/sheet1.xml", xml.getBytes(StandardCharsets.UTF_8));
        String seen;
        try {
            seen = String.valueOf(read(file).sheets());
        } catch (SpreadsheetException e) {
            seen = "refused " + e.reason();
        }
        assertThat(seen).doesNotContain("TOP-SECRET-VALUE-4711");
    }

    @Test
    void mergedCellsHiddenRowsAndNumbersAreReadAsDescribedInE12() throws Exception {
        XSSFWorkbook wb = template();
        Sheet data = wb.getSheet("Data");
        Row merged = data.createRow(1);
        merged.createCell(0).setCellValue("Top left");
        data.addMergedRegion(new CellRangeAddress(1, 1, 0, 1));
        merged.createCell(2).setCellValue("end");
        Row hidden = data.createRow(2);
        hidden.setZeroHeight(true);
        hidden.createCell(0).setCellValue("In a hidden row");
        Row numbers = data.createRow(3);
        numbers.createCell(0).setCellValue(9876543210d);
        numbers.createCell(1).setCellValue(12.5d);
        numbers.createCell(2).setCellValue(100d);
        data.createRow(4); // blank rows are skipped
        wb.createSheet("Notes");
        SpreadsheetReader.Result result = read(workbook(wb));
        List<RowData> rows = result.sheets().get("Data");
        assertThat(rows).extracting(RowData::rowNumber).containsExactly(2, 3, 4);
        assertThat(rows.get(0).cell(0).text()).isEqualTo("Top left");
        assertThat(rows.get(0).cell(1).isBlank()).isTrue();
        assertThat(rows.get(1).cell(0).text()).isEqualTo("In a hidden row");
        assertThat(rows.get(2).cell(0).text()).as("a number typed as a number has no exponent and no .0").isEqualTo("9876543210");
        assertThat(rows.get(2).cell(1).text()).isEqualTo("12.5");
        assertThat(rows.get(2).cell(2).text()).isEqualTo("100");
        assertThat(result.ignoredSheets()).containsExactly("Notes");
    }

    @Test
    void datesAreReadBothWaysAsRealDatesAndAsText() throws Exception {
        byte[] file = write(List.<List<Object>>of(Arrays.asList("A", "x", LocalDate.of(2024, 3, 15)), Arrays.asList("B", "x", "15-03-2024")));
        List<RowData> rows = read(file).sheets().get("Data");
        assertThat(rows.get(0).cell(2).date()).isEqualTo(LocalDate.of(2024, 3, 15));
        assertThat(rows.get(1).cell(2).date()).isNull();
        assertThat(rows.get(1).cell(2).text()).isEqualTo("15-03-2024");
    }

    @Test
    void anOldTemplateWrongColumnsMissingSheetAndTooManyRowsAreRefusedWithAReason() throws Exception {
        XSSFWorkbook noMarker = new XSSFWorkbook();
        Row header = noMarker.createSheet("Data").createRow(0);
        for (int c = 0; c < HEADERS.size(); c++) {
            header.createCell(c).setCellValue(HEADERS.get(c));
        }
        assertReason(workbook(noMarker), Reason.OLD_TEMPLATE);
        XSSFWorkbook wrong = template();
        wrong.getSheet("Data").getRow(0).getCell(1).setCellValue("Phone");
        assertReason(workbook(wrong), Reason.WRONG_COLUMNS);
        XSSFWorkbook missing = new XSSFWorkbook();
        missing.createSheet("_hsp").createRow(0).createCell(0).setCellValue(MARKER);
        assertReason(workbook(missing), Reason.MISSING_SHEET);
        XSSFWorkbook many = template();
        for (int r = 1; r <= 4; r++) {
            many.getSheet("Data").createRow(r).createCell(0).setCellValue("row " + r);
        }
        byte[] manyFile = workbook(many);
        assertThatThrownBy(() -> SpreadsheetReader.read(manyFile, 5_000_000, MARKER, List.of(new SheetSpec("Data", HEADERS, 3))))
                .isInstanceOfSatisfying(SpreadsheetException.class, e -> assertThat(e.reason()).isEqualTo(Reason.TOO_MANY_ROWS));
        assertThat(SpreadsheetReader.read(manyFile, 5_000_000, MARKER, List.of(new SheetSpec("Data", HEADERS, 4))).sheets().get("Data")).hasSize(4);
        assertThatThrownBy(() -> SpreadsheetReader.read(manyFile, 100, MARKER, List.of(SPEC))).isInstanceOfSatisfying(SpreadsheetException.class,
                e -> assertThat(e.reason()).isEqualTo(Reason.TOO_LARGE));
    }

    @Test
    void headersAreComparedTrimmedAndIgnoringCaseAndExtraColumnsAreIgnored() throws Exception {
        XSSFWorkbook wb = template();
        wb.getSheet("Data").getRow(0).getCell(0).setCellValue("  NAME ");
        wb.getSheet("Data").getRow(0).createCell(3).setCellValue("Errors");
        Row row = wb.getSheet("Data").createRow(1);
        row.createCell(0).setCellValue("A");
        row.createCell(3).setCellValue("old error text");
        assertThat(read(workbook(wb)).sheets().get("Data")).hasSize(1);
    }

    private static void assertReason(byte[] file, Reason reason) {
        assertThatThrownBy(() -> read(file)).isInstanceOfSatisfying(SpreadsheetException.class, e -> assertThat(e.reason()).isEqualTo(reason));
    }

    /** About 30 MB of spaces inside a worksheet: it packs to a few kilobytes. */
    private static byte[] hugeSheet() {
        byte[] head = "<worksheet xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\"><sheetData><row r=\"2\"><c r=\"A2\" t=\"inlineStr\"><is><t>".getBytes(StandardCharsets.UTF_8);
        byte[] tail = "</t></is></c></row></sheetData></worksheet>".getBytes(StandardCharsets.UTF_8);
        byte[] body = new byte[30 * 1024 * 1024];
        Arrays.fill(body, (byte) ' ');
        byte[] all = new byte[head.length + body.length + tail.length];
        System.arraycopy(head, 0, all, 0, head.length);
        System.arraycopy(body, 0, all, head.length, body.length);
        System.arraycopy(tail, 0, all, head.length + body.length, tail.length);
        return all;
    }

    private static byte[] replaceEntry(byte[] zip, String name, byte[] content) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (ZipInputStream in = new ZipInputStream(new ByteArrayInputStream(zip)); ZipOutputStream z = new ZipOutputStream(out)) {
            ZipEntry entry;
            while ((entry = in.getNextEntry()) != null) {
                z.putNextEntry(new ZipEntry(entry.getName()));
                z.write(entry.getName().equals(name) ? content : in.readAllBytes());
                z.closeEntry();
            }
        }
        return out.toByteArray();
    }
}
