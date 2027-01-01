package com.hsp.common.spreadsheet;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.hsp.common.spreadsheet.SpreadsheetException.Reason;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.function.Consumer;
import java.util.function.Predicate;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.apache.poi.poifs.crypt.EncryptionInfo;
import org.apache.poi.poifs.crypt.EncryptionMode;
import org.apache.poi.poifs.filesystem.POIFSFileSystem;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;

/** F-012.1 T-3 (design 5.2; ADR-010 remark of 2026-12-31, checks 1 to 4 for {@code readGrid}): an {@code .xlsx} that HSP did not make. Every file is made here. */
class ReadGridTest {

    private static final GridLimits LIMITS = DelimitedTextReaderTest.LIMITS;
    private static final Path SAMPLES = Path.of("../packages/shared/test-fixtures/bank-statement");
    private static final int MIB = 1024 * 1024;
    private static final Predicate<List<RowData>> HAS_DATE = top -> top.stream().anyMatch(r -> r.cells().stream().anyMatch(c -> "Date".equals(c.text())));

    private static byte[] book(Consumer<XSSFWorkbook> fill) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (XSSFWorkbook wb = new XSSFWorkbook()) {
            fill.accept(wb);
            wb.write(out);
        }
        return out.toByteArray();
    }

    private static void row(Sheet sheet, int number, String... cells) {
        Row row = sheet.createRow(number - 1);
        for (int i = 0; i < cells.length; i++) {
            row.createCell(i).setCellValue(cells[i]);
        }
    }

    private static Grid read(byte[] file) {
        return SpreadsheetReader.readGrid(file, LIMITS, HAS_DATE);
    }

    private static void refused(byte[] file, GridLimits limits, Reason reason) {
        assertThatThrownBy(() -> SpreadsheetReader.readGrid(file, limits, HAS_DATE)).isInstanceOfSatisfying(SpreadsheetException.class, e -> {
            assertThat(e.reason()).isEqualTo(reason);
            if (e.getCause() != null) { // the text of a cause could hold a cell; that of a broken zip cannot
                assertThat(e.getMessage()).isEqualTo("unreadable zip");
            }
        });
    }

    /** The parts of a workbook, so that one of them can be replaced or added by hand. */
    private static byte[] with(byte[] file, String name, byte[] content) throws IOException {
        Map<String, byte[]> parts = new LinkedHashMap<>();
        try (var zip = new org.apache.commons.compress.archivers.zip.ZipArchiveInputStream(new java.io.ByteArrayInputStream(file))) {
            for (var e = zip.getNextEntry(); e != null; e = zip.getNextEntry()) {
                parts.put(e.getName(), zip.readAllBytes());
            }
        }
        parts.put(name, content);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (ZipOutputStream z = new ZipOutputStream(out)) {
            for (var p : parts.entrySet()) {
                z.putNextEntry(new ZipEntry(p.getKey()));
                z.write(p.getValue());
                z.closeEntry();
            }
        }
        return out.toByteArray();
    }

    private static byte[] small() throws IOException {
        return book(wb -> {
            Sheet s = wb.createSheet("Any name");
            row(s, 1, "Date", "Text", "In");
            row(s, 2, "01/12/2026", "a", "5");
        });
    }

    /** D-2: the two files of the sample are one table; what stands above it does not know which file type it was. */
    @Test
    void bothFilesOfTheSampleGiveTheSameTable() throws IOException {
        Grid xlsx = read(Files.readAllBytes(SAMPLES.resolve("made-up-statement.xlsx")));
        Grid csv = DelimitedTextReader.read(Files.readAllBytes(SAMPLES.resolve("made-up-statement.csv")), LIMITS);
        assertThat(xlsx).isEqualTo(csv);
        assertThat(xlsx.rows()).hasSize(22).last().satisfies(r -> assertThat(r.rowNumber()).isEqualTo(23));
    }

    @Test
    void cellsAreReadAsTheyStand() throws IOException {
        Grid grid = read(book(wb -> {
            CellStyle date = wb.createCellStyle();
            date.setDataFormat((short) 14);
            Sheet s = wb.createSheet("x");
            row(s, 3, "Date", "Text", "In");
            Row r = s.createRow(5);
            r.createCell(0).setCellValue(LocalDate.of(2026, 4, 3));
            r.getCell(0).setCellStyle(date);
            r.createCell(1).setCellValue("=1+1");
            r.createCell(2).setCellValue(3500.1);
            r.createCell(3).setCellValue(633700000001d);
            r.createCell(4).setCellValue(1234567890123456789d);
            r.createCell(6).setCellFormula("1+1");
            r.createCell(7).setCellValue(true);
            r.createCell(8).setCellValue(" ");
        }));
        assertThat(grid.rows()).extracting(RowData::rowNumber).containsExactly(3, 6);
        List<CellValue> cells = grid.rows().get(1).cells();
        assertThat(cells.get(0).date()).isEqualTo(LocalDate.of(2026, 4, 3));
        assertThat(cells.get(1)).isEqualTo(new CellValue("=1+1", null, false));
        assertThat(cells.get(2).text()).isEqualTo("3500.1");
        assertThat(cells.get(3).text()).isEqualTo("633700000001");
        assertThat(cells.get(4)).as("19 digits: a spreadsheet lost the last ones").isEqualTo(CellValue.BLANK);
        assertThat(cells.get(5)).isEqualTo(CellValue.BLANK);
        assertThat(cells.get(6).formula()).isTrue();
        assertThat(cells.get(6).text()).as("never worked out").isNull();
        assertThat(cells).hasSize(8);
    }

    @Test
    void theFirstVisibleSheetWithTheHeadings() throws IOException {
        byte[] file = book(wb -> {
            row(wb.createSheet("hidden"), 1, "Date", "hidden");
            row(wb.createSheet("very hidden"), 1, "Date", "very hidden");
            wb.createSheet("empty");
            row(wb.createSheet("notes"), 1, "Read me");
            row(wb.createSheet("statement"), 4, "Date", "the one");
            row(wb.createSheet("second"), 1, "Date", "second");
            wb.setSheetHidden(0, true);
            wb.setSheetVisibility(1, org.apache.poi.ss.usermodel.SheetVisibility.VERY_HIDDEN);
        });
        Grid grid = read(file);
        assertThat(grid.rows()).singleElement().satisfies(r -> assertThat(r.cell(1).text()).isEqualTo("the one"));
        assertThat(grid.otherSheets()).isTrue();
        assertThat(SpreadsheetReader.readGrid(file, LIMITS, top -> false).rows().getFirst().cell(0).text()).as("none has headings").isEqualTo("Read me");
        assertThat(read(small()).otherSheets()).isFalse();
        refused(book(wb -> wb.createSheet("empty")), LIMITS, Reason.EMPTY);
    }

    @Test
    void everyLimitAtItsBorder() throws IOException {
        byte[] file = small();
        assertThat(SpreadsheetReader.readGrid(file, new GridLimits(file.length, 2, 3, 10, MIB, MIB), HAS_DATE).rows()).hasSize(2);
        refused(file, new GridLimits(file.length - 1, 2, 3, 10, MIB, MIB), Reason.TOO_LARGE);
        refused(file, new GridLimits(file.length, 1, 3, 10, MIB, MIB), Reason.TOO_MANY_ROWS);
        refused(file, new GridLimits(file.length, 2, 2, 10, MIB, MIB), Reason.TOO_MANY_COLUMNS);
        refused(file, new GridLimits(file.length, 2, 3, 9, MIB, MIB), Reason.UNREADABLE);
        byte[] styled = book(wb -> {
            Sheet s = wb.createSheet("x");
            row(s, 1, "Date");
            s.createRow(900_000).createCell(200).setCellStyle(wb.createCellStyle()); // a program that coloured empty cells
        });
        assertThat(read(styled).rows()).hasSize(1);
    }

    /** D-13: HSP's own count, to the byte, smaller than the limits of the process. */
    @Test
    void threeMebibytesAPartAndFourInAll() throws IOException {
        byte[] file = small();
        assertThat(read(with(file, "extra/a.xml", noise(3 * MIB))).rows()).hasSize(2);
        refused(with(file, "extra/a.xml", noise(3 * MIB + 1)), LIMITS, Reason.UNPACKED_TOO_LARGE);
        refused(with(with(file, "extra/a.xml", noise(2 * MIB)), "extra/b.xml", noise(2 * MIB)), LIMITS, Reason.UNPACKED_TOO_LARGE);
        refused(with(file, "extra/bomb.xml", new byte[60 * MIB]), LIMITS, Reason.UNPACKED_TOO_LARGE);
    }

    private static byte[] noise(int size) {
        byte[] b = new byte[size];
        new Random(size).nextBytes(b);
        return b;
    }

    @Test
    void whatIsNoSpreadsheet() throws Exception {
        refused(new byte[0], LIMITS, Reason.EMPTY);
        refused("Date,Text,In".getBytes(StandardCharsets.UTF_8), LIMITS, Reason.NOT_XLSX);
        byte[] file = small();
        refused(Arrays.copyOf(file, file.length / 2), LIMITS, Reason.UNREADABLE);
        ByteArrayOutputStream zip = new ByteArrayOutputStream();
        try (ZipOutputStream z = new ZipOutputStream(zip)) {
            z.putNextEntry(new ZipEntry("a.txt"));
            z.write(1);
        }
        assertThatThrownBy(() -> read(zip.toByteArray())).isInstanceOfSatisfying(SpreadsheetException.class, e -> assertThat(e.reason()).isIn(Reason.NOT_XLSX, Reason.UNREADABLE));
        ByteArrayOutputStream locked = new ByteArrayOutputStream();
        try (POIFSFileSystem fs = new POIFSFileSystem()) {
            var encryptor = new EncryptionInfo(EncryptionMode.agile).getEncryptor();
            encryptor.confirmPassword("made-up-for-this-test");
            try (var stream = encryptor.getDataStream(fs)) {
                stream.write(file);
            }
            fs.writeFilesystem(locked);
        }
        refused(locked.toByteArray(), LIMITS, Reason.ENCRYPTED);
        ByteArrayOutputStream old = new ByteArrayOutputStream();
        try (POIFSFileSystem fs = new POIFSFileSystem()) {
            fs.createDocument(new java.io.ByteArrayInputStream(new byte[] {1}), "Workbook");
            fs.writeFilesystem(old);
        }
        refused(old.toByteArray(), LIMITS, Reason.NOT_XLSX);
    }

    /** An outside entity is not read, and a name that is made up from others is not blown up. */
    @Test
    void outsideEntitiesAreNotRead() throws IOException {
        Path secret = Files.createTempFile("hsp-entity", ".txt");
        try {
            Files.writeString(secret, "TOP-SECRET");
            String sheet = "<?xml version=\"1.0\"?><!DOCTYPE x [<!ENTITY e SYSTEM \"" + secret.toUri() + "\">]><worksheet xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\"><sheetData>"
                    + "<row r=\"1\"><c r=\"A1\" t=\"inlineStr\"><is><t>&e;</t></is></c></row></sheetData></worksheet>";
            byte[] file = with(small(), "xl/worksheets/sheet1.xml", sheet.getBytes(StandardCharsets.UTF_8));
            try {
                assertThat(read(file).rows().toString()).doesNotContain("TOP-SECRET");
            } catch (SpreadsheetException e) {
                assertThat(e.getMessage()).doesNotContain("TOP-SECRET");
                assertThat(e.reason()).isIn(Reason.UNREADABLE, Reason.EMPTY);
            }
        } finally {
            Files.delete(secret);
        }
    }
}
