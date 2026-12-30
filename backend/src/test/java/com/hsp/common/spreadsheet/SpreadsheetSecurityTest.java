package com.hsp.common.spreadsheet;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.hsp.common.spreadsheet.SpreadsheetException.Reason;
import com.sun.net.httpserver.HttpServer;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.apache.poi.hssf.usermodel.HSSFWorkbook;
import org.apache.poi.poifs.crypt.EncryptionInfo;
import org.apache.poi.poifs.crypt.EncryptionMode;
import org.apache.poi.poifs.filesystem.POIFSFileSystem;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * F-012 AC-2.6, written by the security tester: AC-2.1 and AC-2.2 again with files of his own. The hostile files are put together by hand, part by part, and not by
 * POI, so that a fault of the library cannot hide in both the file and the reader.
 */
class SpreadsheetSecurityTest {

    private static final String MARKER = "SEC-1";
    private static final SheetSpec SPEC = new SheetSpec("Data", List.of("Name", "Note"), 50);
    private static final long MAX = 20_000_000;
    private static final String NS = "http://schemas.openxmlformats.org/spreadsheetml/2006/main";
    private static final String REL = "http://schemas.openxmlformats.org/officeDocument/2006/relationships";
    private static final String CT = "application/vnd.openxmlformats-officedocument.spreadsheetml.";
    private static final int MIB = 1024 * 1024;

    private static String sheet(String rows) {
        return "<worksheet xmlns=\"" + NS + "\"><sheetData>" + rows + "</sheetData></worksheet>";
    }

    private static String text(String address, String text) {
        return "<c r=\"" + address + "\" t=\"inlineStr\"><is><t xml:space=\"preserve\">" + text + "</t></is></c>";
    }

    private static final String HEADER = "<row r=\"1\">" + text("A1", "Name") + text("B1", "Note") + "</row>";

    /** The parts of a small valid file; {@code rows} stand below the header of the sheet "Data". */
    private static Map<String, byte[]> parts(String rows) {
        Map<String, String> p = new LinkedHashMap<>();
        p.put("[Content_Types].xml", "<Types xmlns=\"http://schemas.openxmlformats.org/package/2006/content-types\"><Default Extension=\"rels\" ContentType=\"application/vnd.openxmlformats-package.relationships+xml\"/>"
                + "<Default Extension=\"xml\" ContentType=\"application/xml\"/><Override PartName=\"/xl/workbook.xml\" ContentType=\"" + CT + "sheet.main+xml\"/>"
                + "<Override PartName=\"/xl/worksheets/sheet1.xml\" ContentType=\"" + CT + "worksheet+xml\"/><Override PartName=\"/xl/worksheets/sheet2.xml\" ContentType=\"" + CT + "worksheet+xml\"/>"
                + "<Override PartName=\"/xl/sharedStrings.xml\" ContentType=\"" + CT + "sharedStrings+xml\"/><Override PartName=\"/xl/styles.xml\" ContentType=\"" + CT + "styles+xml\"/></Types>");
        p.put("_rels/.rels", "<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\"><Relationship Id=\"r1\" Type=\"" + REL + "/officeDocument\" Target=\"xl/workbook.xml\"/></Relationships>");
        p.put("xl/workbook.xml", "<workbook xmlns=\"" + NS + "\" xmlns:r=\"" + REL + "\"><sheets><sheet name=\"Data\" sheetId=\"1\" r:id=\"r1\"/><sheet name=\"_hsp\" sheetId=\"2\" state=\"hidden\" r:id=\"r2\"/></sheets></workbook>");
        p.put("xl/_rels/workbook.xml.rels", "<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\"><Relationship Id=\"r1\" Type=\"" + REL
                + "/worksheet\" Target=\"worksheets/sheet1.xml\"/><Relationship Id=\"r2\" Type=\"" + REL + "/worksheet\" Target=\"worksheets/sheet2.xml\"/><Relationship Id=\"r3\" Type=\"" + REL
                + "/sharedStrings\" Target=\"sharedStrings.xml\"/><Relationship Id=\"r4\" Type=\"" + REL + "/styles\" Target=\"styles.xml\"/></Relationships>");
        p.put("xl/sharedStrings.xml", "<sst xmlns=\"" + NS + "\" count=\"1\" uniqueCount=\"1\"><si><t>ENTITY</t></si></sst>");
        p.put("xl/styles.xml", "<styleSheet xmlns=\"" + NS + "\"><fonts count=\"1\"><font><name val=\"ENTITY\"/></font></fonts></styleSheet>");
        p.put("xl/worksheets/sheet1.xml", sheet(HEADER + rows));
        p.put("xl/worksheets/sheet2.xml", sheet("<row r=\"1\">" + text("A1", MARKER) + "</row>"));
        Map<String, byte[]> out = new LinkedHashMap<>();
        p.forEach((name, xml) -> out.put(name, xml.getBytes(StandardCharsets.UTF_8)));
        return out;
    }

    private static byte[] zip(Map<String, byte[]> parts) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (ZipOutputStream z = new ZipOutputStream(out)) {
            for (Map.Entry<String, byte[]> p : parts.entrySet()) {
                z.putNextEntry(new ZipEntry(p.getKey()));
                z.write(p.getValue());
                z.closeEntry();
            }
        }
        return out.toByteArray();
    }

    private static byte[] with(String name, byte[] content) throws IOException {
        Map<String, byte[]> p = parts("");
        p.put(name, content);
        return zip(p);
    }

    private static List<RowData> read(byte[] file) {
        return SpreadsheetReader.read(file, MAX, MARKER, List.of(SPEC)).sheets().get("Data");
    }

    private static void refused(byte[] file, Reason reason) {
        assertThatThrownBy(() -> read(file)).isInstanceOfSatisfying(SpreadsheetException.class, e -> assertThat(e.reason()).isEqualTo(reason));
    }

    /** Bytes that do not pack, so that only the limit of unpacked bytes can stop them, not the ratio. */
    private static byte[] noise(int size) {
        byte[] b = new byte[size];
        new Random(size).nextBytes(b);
        return b;
    }

    // ---- AC-2.1: the limits

    /** The control: without it every refusal below could have another cause. */
    @Test
    void theHandMadeFileIsAGoodOne() throws Exception {
        List<RowData> rows = read(zip(parts("<row r=\"2\">" + text("A2", "Asha") + text("B2", "=1+1") + "</row>")));
        assertThat(rows).singleElement().satisfies(r -> {
            assertThat(r.cell(0).text()).isEqualTo("Asha");
            assertThat(r.cell(1).text()).isEqualTo("=1+1");
            assertThat(r.cell(1).formula()).isFalse();
        });
    }

    @Test
    void theSizeOfTheFileToTheByte() throws Exception {
        byte[] file = zip(parts(""));
        assertThat(SpreadsheetReader.read(file, file.length, MARKER, List.of(SPEC)).sheets()).containsKey("Data");
        assertThatThrownBy(() -> SpreadsheetReader.read(file, file.length - 1, MARKER, List.of(SPEC))).isInstanceOfSatisfying(SpreadsheetException.class,
                e -> assertThat(e.reason()).isEqualTo(Reason.TOO_LARGE));
    }

    @Test
    void fortyPartsAndOneMore() throws Exception {
        Map<String, byte[]> p = parts("");
        for (int i = p.size(); i < 40; i++) {
            p.put("extra/" + i + ".xml", "<x/>".getBytes(StandardCharsets.UTF_8));
        }
        assertThat(read(zip(p))).isEmpty();
        p.put("extra/last.xml", "<x/>".getBytes(StandardCharsets.UTF_8));
        refused(zip(p), Reason.UNPACKED_TOO_LARGE);
    }

    @Test
    void sixMebibytesAPartAndEightInAll() throws Exception {
        SpreadsheetReader.checkZipLimits(with("extra/a.bin", noise(6 * MIB)));
        refused(with("extra/a.bin", noise(6 * MIB + 1)), Reason.UNPACKED_TOO_LARGE);
        Map<String, byte[]> two = parts("");
        two.put("extra/a.bin", noise(4 * MIB));
        two.put("extra/b.bin", noise(4 * MIB));
        refused(zip(two), Reason.UNPACKED_TOO_LARGE);
    }

    /** A part that says it is empty, in the local header and in the directory, and unpacks to 30 MB. */
    @Test
    void aBombThatLiesAboutItsSize() throws Exception {
        byte[] file = with("extra/a.bin", new byte[30 * MIB]);
        int directory = lastIndexOf(file, "extra/a.bin".getBytes(StandardCharsets.US_ASCII)) - 46;
        assertThat(Arrays.copyOfRange(file, directory, directory + 4)).containsExactly('P', 'K', 1, 2);
        Arrays.fill(file, directory + 24, directory + 28, (byte) 0);
        refused(file, Reason.UNPACKED_TOO_LARGE);
    }

    private static int lastIndexOf(byte[] in, byte[] what) {
        for (int i = in.length - what.length; i >= 0; i--) {
            if (Arrays.equals(in, i, i + what.length, what, 0, what.length)) {
                return i;
            }
        }
        throw new AssertionError("not found");
    }

    @Test
    void aFileWithAPasswordInBothWaysOfEncryption() throws Exception {
        for (EncryptionMode mode : List.of(EncryptionMode.standard, EncryptionMode.agile)) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            try (POIFSFileSystem fs = new POIFSFileSystem()) {
                var encryptor = new EncryptionInfo(mode).getEncryptor();
                encryptor.confirmPassword("made-up-for-this-test");
                try (var stream = encryptor.getDataStream(fs)) {
                    stream.write(zip(parts("")));
                }
                fs.writeFilesystem(out);
            }
            refused(out.toByteArray(), Reason.ENCRYPTED);
        }
    }

    /** An .xls with a real sheet and a formula; and a zip file that is no spreadsheet. */
    @Test
    void otherKindsOfFilesUnderTheNameXlsx() throws Exception {
        ByteArrayOutputStream xls = new ByteArrayOutputStream();
        try (HSSFWorkbook wb = new HSSFWorkbook()) {
            wb.createSheet("Data").createRow(0).createCell(0).setCellFormula("1+1");
            wb.write(xls);
        }
        refused(xls.toByteArray(), Reason.NOT_XLSX);
        assertThatThrownBy(() -> read(zip(Map.of("readme.txt", "hello".getBytes(StandardCharsets.UTF_8))))).isInstanceOf(SpreadsheetException.class);
    }

    /** Outside entities in every part the reader opens, as a file and over the network, also hidden in an outside DTD; and entities that grow. */
    @Test
    void nothingFromOutsideIsReadInAnyPart(@TempDir Path dir) throws Exception {
        Path secret = Files.writeString(dir.resolve("secret.txt"), "OUTSIDE-4711");
        AtomicInteger asked = new AtomicInteger();
        HttpServer server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        server.createContext("/", exchange -> {
            asked.incrementAndGet();
            exchange.sendResponseHeaders(200, -1);
            exchange.close();
        });
        server.start();
        try {
            String web = "http://127.0.0.1:" + server.getAddress().getPort() + "/x";
            List<String> doctypes = List.of("<!DOCTYPE x [<!ENTITY e SYSTEM \"" + secret.toUri() + "\">]>", "<!DOCTYPE x [<!ENTITY e SYSTEM \"" + web + "\">]>",
                    "<!DOCTYPE x SYSTEM \"" + web + ".dtd\" [<!ENTITY e \"inside\">]>", "<!DOCTYPE x [<!ENTITY % p SYSTEM \"" + web + ".dtd\"> %p; <!ENTITY e \"inside\">]>");
            for (String part : List.of("[Content_Types].xml", "_rels/.rels", "xl/workbook.xml", "xl/_rels/workbook.xml.rels", "xl/worksheets/sheet1.xml", "xl/worksheets/sheet2.xml", "xl/sharedStrings.xml", "xl/styles.xml")) {
                for (String doctype : doctypes) {
                    Map<String, byte[]> p = parts("<row r=\"2\">" + text("A2", "ENTITY") + "<c r=\"B2\" t=\"s\"><v>0</v></c></row>");
                    String xml = new String(p.get(part), StandardCharsets.UTF_8).replace("ENTITY", "&e;");
                    p.put(part, (doctype + xml).getBytes(StandardCharsets.UTF_8));
                    String seen;
                    try {
                        seen = read(zip(p)).toString();
                    } catch (SpreadsheetException e) {
                        seen = "refused";
                    }
                    assertThat(seen).as(part + " " + doctype).doesNotContain("OUTSIDE-4711");
                }
            }
            assertThat(asked).as("requests to the web address in the file").hasValue(0);
        } finally {
            server.stop(0);
        }
        StringBuilder growing = new StringBuilder("<!DOCTYPE x [<!ENTITY a0 \"aaaaaaaaaa\">");
        for (int i = 1; i < 10; i++) {
            growing.append("<!ENTITY a").append(i).append(" \"").append(("&a" + (i - 1) + ";").repeat(10)).append("\">");
        }
        byte[] laughs = (growing + "]>" + sheet(HEADER + "<row r=\"2\">" + text("A2", "&a9;") + "</row>")).getBytes(StandardCharsets.UTF_8);
        assertThatThrownBy(() -> read(with("xl/worksheets/sheet1.xml", laughs))).isInstanceOf(SpreadsheetException.class);
    }

    /** Formulas in every form of the format, each with a stored result that looks harmless; also one that would start a program or call a web address. */
    @Test
    void aFormulaIsFlaggedInEveryForm() throws Exception {
        List<String> forms = List.of("<c r=\"A2\"><f>1+1</f><v>2</v></c>", "<c r=\"A2\" t=\"str\"><f>\"As\"&amp;\"ha\"</f><v>Asha</v></c>",
                "<c r=\"A2\"><f t=\"shared\" ref=\"A2:A3\" si=\"0\">1+1</f><v>2</v></c>", "<c r=\"A2\"><f t=\"array\" ref=\"A2\">SUM(1,2)</f><v>3</v></c>",
                "<c r=\"A2\" t=\"str\"><f>cmd|'/C calc'!A0</f><v>Asha</v></c>", "<c r=\"A2\" t=\"str\"><f>WEBSERVICE(\"http://127.0.0.1:1/\")</f><v>Asha</v></c>", "<c r=\"A2\" t=\"e\"><v>#REF!</v></c>");
        for (String form : forms) {
            assertThat(read(zip(parts("<row r=\"2\">" + form + "</row>")))).as(form).singleElement().satisfies(r -> {
                assertThat(r.cell(0).formula()).isTrue();
                assertThat(r.cell(0).text()).isNull();
            });
        }
    }

    /** What a person does not see in the spreadsheet is read like the rest: a hidden row, a hidden column, and a text under a merged cell. */
    @Test
    void hiddenRowsAndMergedCells() throws Exception {
        String xml = "<worksheet xmlns=\"" + NS + "\"><cols><col min=\"2\" max=\"2\" width=\"9\" hidden=\"1\" customWidth=\"1\"/></cols><sheetData>" + HEADER + "<row r=\"2\" hidden=\"1\">" + text("A2", "Hidden row")
                + "</row><row r=\"3\">" + text("A3", "Left") + text("B3", "Under the merged cell") + "</row></sheetData><mergeCells count=\"1\"><mergeCell ref=\"A3:B3\"/></mergeCells></worksheet>";
        List<RowData> rows = read(with("xl/worksheets/sheet1.xml", xml.getBytes(StandardCharsets.UTF_8)));
        assertThat(rows).extracting(RowData::rowNumber).containsExactly(2, 3);
        assertThat(rows.get(0).cell(0).text()).isEqualTo("Hidden row");
        assertThat(rows.get(1).cell(1).text()).isEqualTo("Under the merged cell");
    }

    // ---- AC-2.2: the writer

    private static byte[] written(List<? extends List<?>> rows) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        SpreadsheetWriter.write(out, List.of(new SpreadsheetWriter.Sheet("Data", List.of("Name", "Note"), rows)));
        return out.toByteArray();
    }

    /** Own texts, plain and bold, also as a heading; a text at the length limit keeps its prefix. */
    @Test
    void theSixBeginningsStayText() throws Exception {
        List<String> texts = List.of("=2*3", "=cmd|'/C calc'!A0", "=IMPORTXML(\"http://example.test\",\"//a\")", "+cmd|'/C calc'!A0", "-10+cmd|'/C calc'!A0", "@SUM(1+1)*cmd|'/C calc'!A0", "\t=2*3", "\r=2*3",
                "=\"</t></is></c><c><f>1+1</f></c>\"", "=" + "9".repeat(31_999));
        byte[] file = written(texts.stream().map(t -> Arrays.asList(t, Cells.bold(t))).toList());
        assertThat(HarmlessCellsCheck.dangerousTexts(file)).hasSize(2 * texts.size());
        List<List<Object>> rows = HarmlessCellsCheck.rows(file);
        for (int i = 0; i < texts.size(); i++) {
            assertThat(rows.get(i + 1)).as("row %s", i).containsExactly(texts.get(i), texts.get(i));
        }
        ByteArrayOutputStream headings = new ByteArrayOutputStream();
        SpreadsheetWriter.write(headings, List.of(new SpreadsheetWriter.Sheet("Data", List.of("=2*3"), List.of())));
        assertThat(HarmlessCellsCheck.dangerousTexts(headings.toByteArray())).containsExactly("=2*3");
    }

    /** SEC-1 (= BUG-1), B-082 (turned round from knownGap_): in this format {@code _x003D_} stands for {@code =}; the cell shows the typed characters and stays a text. */
    @Test
    void sec1_aTypedCharacterCodeStaysTheTypedText() throws Exception {
        List<String> typed = List.of("_x000D_", "_x003D_1+1", "_x002B_1", "_x002D_1", "_x0040_SUM(A1)", "_x0009_=1+1", "Flat _x0041_ paid", "_x0041_x0042_", "_x005F_", "_x005F_x003D_1", "__x003d___x003D_",
                "=1 _x003D_ 1", "_x00_ _xZZZZ_ _X003D_ x003D_ a_b_", "_x003D", "_x0041_".repeat(2_000));
        byte[] file = written(typed.stream().map(t -> Arrays.asList(t, Cells.bold(t))).toList());
        try (XSSFWorkbook wb = new XSSFWorkbook(new ByteArrayInputStream(file))) {
            for (int i = 0; i < typed.size(); i++) {
                for (int c = 0; c < 2; c++) {
                    Cell cell = wb.getSheetAt(0).getRow(i + 1).getCell(c);
                    assertThat(cell.getCellType()).isEqualTo(CellType.STRING);
                    assertThat(cell.getStringCellValue()).isEqualTo(typed.get(i));
                    assertThat(cell.getCellStyle().getQuotePrefixed()).as(typed.get(i)).isEqualTo(typed.get(i).startsWith("="));
                }
            }
        }
        assertThat(SpreadsheetWriter.inFile("_x003D_1")).as("as it stands in the file").isEqualTo("_x005F_x003D_1");
        assertThat(SpreadsheetWriter.inFile("a _x003D 1")).isEqualTo("a _x003D 1");
    }

    /** The codes make a text longer in the file; it never goes over what a cell can hold, and no code is cut in two. */
    @Test
    void aLongTextFullOfCodesStillFitsIntoACell() throws Exception {
        for (int lead = 0; lead < 15; lead++) {
            String typed = "a".repeat(lead) + "_x0041_ ".repeat(4_000);
            byte[] file = written(List.of(List.of(typed)));
            String shown = (String) HarmlessCellsCheck.rows(file).get(1).getFirst();
            assertThat(shown).hasSizeGreaterThan(17_000);
            assertThat(typed).startsWith(shown);
        }
    }
}
