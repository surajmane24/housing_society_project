package com.hsp.common.spreadsheet;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.hsp.common.spreadsheet.SpreadsheetException.Reason;
import java.io.ByteArrayOutputStream;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;
import java.util.Random;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** F-012.1 T-3 (design 5.2): a {@code .csv} of somebody else, good and hostile. Every file is made here. */
class DelimitedTextReaderTest {

    static final GridLimits LIMITS = new GridLimits(5 * 1024 * 1024, 5040, 40, 2000, 3 * 1024 * 1024, 4 * 1024 * 1024);

    private static byte[] utf8(String s) {
        return s.getBytes(StandardCharsets.UTF_8);
    }

    private static List<List<String>> cells(byte[] file) {
        return DelimitedTextReader.read(file, LIMITS).rows().stream().map(r -> r.cells().stream().map(CellValue::text).toList()).toList();
    }

    private static List<String> second(String file) {
        return cells(utf8(file)).get(1);
    }

    private static void refused(byte[] file, GridLimits limits, Reason reason) {
        assertThatThrownBy(() -> DelimitedTextReader.read(file, limits)).isInstanceOfSatisfying(SpreadsheetException.class, e -> assertThat(e.reason()).isEqualTo(reason));
    }

    @ParameterizedTest
    @ValueSource(strings = {",", ";", "\t", "|"})
    void theDelimiterIsFound(String d) {
        String file = "My bank\nAccount" + d + "1234\n\nDate" + d + "Text" + d + "In\n1" + d + "\"a" + d + "b\"" + d + "\"3,500.00\"\n";
        assertThat(cells(utf8(file))).containsExactly(List.of("My bank"), List.of("Account", "1234"), List.of("Date", "Text", "In"), List.of("1", "a" + d + "b", "3,500.00"));
    }

    /** Amounts with commas and no quotes in a file with semicolons. */
    @Test
    void commasInsideAmountsAreNotTheDelimiter() {
        assertThat(second("Date;Text;In;Balance\n1;a;3,500.00;1,53,500.00\n2;b;1,000.00;1,54,500.00\n")).containsExactly("1", "a", "3,500.00", "1,53,500.00");
    }

    @Test
    void quotesAsInTheRule() {
        assertThat(second("a,b,c\n\"x \"\"y\"\"\",\"two\r\nlines\",\"\"\n")).isEqualTo(Arrays.asList("x \"y\"", "two\nlines"));
        assertThat(second("a,b,c\n5\" pipe,\"in\" out,z\n")).containsExactly("5\" pipe", "in out", "z");
        assertThat(second("a,b,c\n,\"\",z\n")).isEqualTo(Arrays.asList(null, null, "z"));
    }

    /** ADR-010, AC-11.7: a text is a text. Only the form that keeps zeros is unpacked. */
    @Test
    void nothingIsEverWorkedOut() {
        assertThat(second("a,b,c,d,e\n=1+1,+1,-1,@SUM(A1),\"=HYPERLINK(\"\"x\"\")\"\n")).containsExactly("=1+1", "+1", "-1", "@SUM(A1)", "=HYPERLINK(\"x\")");
        assertThat(second("a,b,c\n=\"004512\",\"=\"\"0042\"\"\",=\"a\"&\"b\"\n")).containsExactly("004512", "0042", "=\"a\"&\"b\"");
        assertThat(DelimitedTextReader.read(utf8("a,b,c\n=1+1,2,3"), LIMITS).rows().get(1).cell(0).formula()).isFalse();
    }

    @Test
    void everyLineEndAndNoLastOne() {
        for (String end : List.of("\n", "\r\n", "\r")) {
            Grid grid = DelimitedTextReader.read(utf8("a,b,c" + end + end + "1,2,3"), LIMITS);
            assertThat(grid.rows()).extracting(RowData::rowNumber).as("the empty line counts").containsExactly(1, 3);
        }
    }

    @Test
    void encodings() {
        String file = "Date,Text,In\n1,\u20b9 caf\u00e9,3\n";
        ByteArrayOutputStream little = new ByteArrayOutputStream();
        little.writeBytes(new byte[] {(byte) 0xFF, (byte) 0xFE});
        little.writeBytes(file.getBytes(StandardCharsets.UTF_16LE));
        ByteArrayOutputStream big = new ByteArrayOutputStream();
        big.writeBytes(new byte[] {(byte) 0xFE, (byte) 0xFF});
        big.writeBytes(file.getBytes(StandardCharsets.UTF_16BE));
        for (byte[] bytes : List.of(utf8(file), utf8("\ufeff" + file), little.toByteArray(), big.toByteArray())) {
            assertThat(cells(bytes)).containsExactly(List.of("Date", "Text", "In"), List.of("1", "\u20b9 caf\u00e9", "3"));
        }
        assertThat(cells("Date,Text,In\n1,caf\u00e9 \u20ac,3".getBytes(Charset.forName("windows-1252"))).get(1)).containsExactly("1", "caf\u00e9 \u20ac", "3");
    }

    @Test
    void whatIsNoText() {
        refused(utf8("a,b,c\n1,\0,3"), LIMITS, Reason.NOT_TEXT);
        refused(utf8("a,b,c\n1,\u0007,3"), LIMITS, Reason.NOT_TEXT);
        refused(utf8("a,b,c\n1,\u0085,3"), LIMITS, Reason.NOT_TEXT);
        refused("a,b,c\n1,2,3".getBytes(StandardCharsets.UTF_16LE), LIMITS, Reason.NOT_TEXT); // no byte order mark
        refused(new byte[] {(byte) 0xFF, (byte) 0xFE, 'a'}, LIMITS, Reason.NOT_TEXT); // half a character
        refused(new byte[] {'a', ',', (byte) 0x81, ',', 'b'}, LIMITS, Reason.NOT_TEXT); // no character in either encoding
        byte[] noise = new byte[5000];
        new Random(1).nextBytes(noise);
        refused(noise, LIMITS, Reason.NOT_TEXT);
        refused(new byte[0], LIMITS, Reason.EMPTY);
        refused(null, LIMITS, Reason.EMPTY);
        refused(utf8(" \n\t\r\n"), LIMITS, Reason.EMPTY);
        refused(utf8("one,two\nno table here"), LIMITS, Reason.UNREADABLE);
    }

    @Test
    void everyLimitAtItsBorder() {
        String top = "a,b,c\n";
        assertThat(cells(utf8(top + "1,2," + "x".repeat(2000)))).hasSize(2);
        refused(utf8(top + "1,2," + "x".repeat(2001)), LIMITS, Reason.UNREADABLE);
        refused(utf8(top + "1,2,\"" + "x".repeat(2001) + "\""), LIMITS, Reason.UNREADABLE);
        assertThat(cells(utf8("1,".repeat(39) + "1"))).singleElement().asInstanceOf(org.assertj.core.api.InstanceOfAssertFactories.LIST).hasSize(40);
        refused(utf8("1,".repeat(40) + "1"), LIMITS, Reason.TOO_MANY_COLUMNS);
        assertThat(cells(utf8("1,2,3" + ",".repeat(500)))).singleElement().asInstanceOf(org.assertj.core.api.InstanceOfAssertFactories.LIST).as("empty cells at the end").hasSize(3);
        assertThat(cells(utf8("1,2,3\n".repeat(5040)))).hasSize(5040);
        refused(utf8("1,2,3\n".repeat(5041)), LIMITS, Reason.TOO_MANY_ROWS);
        assertThat(cells(utf8("1,2,3\n".repeat(5040) + "\n,,\n\n"))).as("empty rows at the end").hasSize(5040);
        byte[] file = utf8("a,b,c\n1,2,3");
        assertThat(DelimitedTextReader.read(file, new GridLimits(file.length, 10, 10, 10, 1, 1)).rows()).hasSize(2);
        refused(file, new GridLimits(file.length - 1, 10, 10, 10, 1, 1), Reason.TOO_LARGE);
    }

    /** A quote that never closes swallows the rest of the file; it ends at the limit of a cell, also in a file of 5 MB, and no message holds the text. */
    @Test
    void aQuoteThatNeverCloses() {
        refused(utf8("a,b,c\n1,\"never closed,3\n"), LIMITS, Reason.UNREADABLE);
        byte[] large = utf8("a,b,c\n1,\"SECRET" + "x,\n".repeat(1_700_000));
        long start = System.nanoTime();
        assertThatThrownBy(() -> DelimitedTextReader.read(large, LIMITS)).isInstanceOfSatisfying(SpreadsheetException.class, e -> {
            assertThat(e.reason()).isEqualTo(Reason.UNREADABLE);
            assertThat(e.getMessage()).doesNotContain("SECRET");
        });
        assertThat((System.nanoTime() - start) / 1_000_000).as("ms").isLessThan(5_000);
    }

    @Test
    void theTableDoesNotPrintItsCells() {
        assertThat(DelimitedTextReader.read(utf8("a,b,c\n1,2,3"), LIMITS).toString()).isEqualTo("Grid[2 rows]");
    }
}
