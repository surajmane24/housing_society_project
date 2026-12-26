package com.hsp.common.spreadsheet;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.lang.invoke.MethodHandles;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import org.apache.poi.openxml4j.util.ZipSecureFile;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.DateUtil;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.util.IOUtils;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;

/**
 * Test helper for every Excel file HSP makes (F-012 AC-11.1, design 7.3): reads the file back with POI and looks at EVERY cell, so that a column added later is
 * covered. Also gives the cells as plain values. The build rule keeps POI inside this package, so the walk lives here.
 */
public final class HarmlessCellsCheck {

    /** The six beginnings a spreadsheet could run, as whole texts. */
    public static final List<String> DANGEROUS = List.of("=1+1", "=HYPERLINK(\"http://example.test\",\"x\")", "+1", "-2+3", "@SUM(A1)", "\t=1+1", "\r=1+1");

    /** What POI has before anybody sets a limit: 4 GiB for each part, no limit for an array. */
    private static final long NO_LIMIT = 0xFFFFFFFFL;

    private static final int NO_OVERRIDE = -1;

    private HarmlessCellsCheck() {}

    /**
     * No cell is a formula, no part of the file has a formula element, and a text that starts with one of the six characters has the quote prefix.
     *
     * @return the texts of all cells that start dangerously, to be compared with what the test planted: a smaller number means that a text never reached the check
     */
    public static List<String> dangerousTexts(byte[] xlsx) {
        List<String> found = new ArrayList<>();
        try (XSSFWorkbook wb = open(xlsx)) {
            int cells = 0;
            for (Sheet sheet : wb) {
                for (Row row : sheet) {
                    for (Cell cell : row) {
                        cells++;
                        assertThat(cell.getCellType()).as("cell %s", cell.getAddress()).isNotEqualTo(CellType.FORMULA);
                        if (cell.getCellType() == CellType.STRING && SpreadsheetWriter.needsQuotePrefix(cell.getStringCellValue())) {
                            assertThat(cell.getCellStyle().getQuotePrefixed()).as("cell %s is quoted", cell.getAddress()).isTrue();
                            found.add(cell.getStringCellValue());
                        }
                    }
                }
            }
            assertThat(cells).as("cells looked at").isPositive();
            assertThat(wb.getExternalLinksTable()).isEmpty();
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
        parts(xlsx).forEach(xml -> assertThat(xml).doesNotContain("<f>").doesNotContain("<f ").doesNotContain("<hyperlink"));
        return found;
    }

    /** The first sheet: a text as {@code String}, a day as {@code LocalDate}, a number as {@code BigDecimal}, an empty cell as null. Row 0 is the first row. */
    public static List<List<Object>> rows(byte[] xlsx) {
        return each(xlsx, cell -> switch (cell.getCellType()) {
            case STRING -> cell.getStringCellValue();
            case NUMERIC -> DateUtil.isCellDateFormatted(cell) ? cell.getLocalDateTimeCellValue().toLocalDate() : new BigDecimal(Double.toString(cell.getNumericCellValue()));
            default -> null;
        });
    }

    /** The number format of every cell, for example {@code #,##0.00}. */
    public static List<List<Object>> formats(byte[] xlsx) {
        return each(xlsx, cell -> cell.getCellStyle().getDataFormatString());
    }

    public static List<List<Object>> bold(byte[] xlsx) {
        return each(xlsx, cell -> ((org.apache.poi.xssf.usermodel.XSSFCellStyle) cell.getCellStyle()).getFont().getBold());
    }

    /** Every text of the file, one after the other. */
    public static String text(byte[] xlsx) {
        StringBuilder all = new StringBuilder();
        rows(xlsx).forEach(r -> r.stream().filter(java.util.Objects::nonNull).forEach(v -> all.append(v).append('\n')));
        return all.toString();
    }

    /** The row whose first cell is this text, without its first cell. */
    public static List<Object> row(byte[] xlsx, String first) {
        List<List<Object>> hits = rows(xlsx).stream().filter(r -> !r.isEmpty() && first.equals(r.getFirst())).toList();
        assertThat(hits).as("rows that start with %s", first).hasSize(1);
        return hits.getFirst().subList(1, hits.getFirst().size());
    }

    private static List<List<Object>> each(byte[] xlsx, java.util.function.Function<Cell, Object> value) {
        try (XSSFWorkbook wb = open(xlsx)) {
            Sheet sheet = wb.getSheetAt(0);
            List<List<Object>> out = new ArrayList<>();
            for (int r = 0; r <= sheet.getLastRowNum(); r++) {
                Row row = sheet.getRow(r);
                List<Object> cells = new ArrayList<>();
                for (int c = 0; row != null && c < row.getLastCellNum(); c++) {
                    Cell cell = row.getCell(c);
                    cells.add(cell == null ? null : value.apply(cell));
                }
                out.add(cells);
            }
            return out;
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    /**
     * Opens a file HSP wrote, of any size. {@link SpreadsheetReader} sets the limits of POI for the whole Java process when it is loaded (6 MiB for each part), and an
     * export may be larger; so what this helper reads would depend on the tests before it (F-012 BUG-4). POI reads every sheet while it opens the file: the two limits
     * on the size are lifted for that moment only and given back, also after an error. The reader is loaded first, otherwise it could set its limits in between and this
     * method would take them away again for good.
     */
    private static synchronized XSSFWorkbook open(byte[] xlsx) throws IOException {
        try {
            MethodHandles.lookup().ensureInitialized(SpreadsheetReader.class);
        } catch (IllegalAccessException e) {
            throw new IllegalStateException(e);
        }
        long part = ZipSecureFile.getMaxEntrySize();
        int array = IOUtils.getByteArrayMaxOverride();
        try {
            ZipSecureFile.setMaxEntrySize(NO_LIMIT);
            IOUtils.setByteArrayMaxOverride(NO_OVERRIDE);
            return new XSSFWorkbook(new ByteArrayInputStream(xlsx));
        } finally {
            ZipSecureFile.setMaxEntrySize(part);
            IOUtils.setByteArrayMaxOverride(array);
        }
    }

    /** Through the directory of the zip file, as a spreadsheet program reads it. */
    private static List<String> parts(byte[] xlsx) {
        List<String> out = new ArrayList<>();
        try {
            Path file = Files.createTempFile("harmless", ".xlsx");
            Files.write(file, xlsx);
            try (ZipFile zip = new ZipFile(file.toFile())) {
                for (ZipEntry e : java.util.Collections.list(zip.entries())) {
                    out.add(new String(zip.getInputStream(e).readAllBytes(), StandardCharsets.UTF_8));
                }
            }
            Files.delete(file);
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
        assertThat(out).isNotEmpty();
        return out;
    }
}
