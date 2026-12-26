package com.hsp.common.pdf;

import static org.assertj.core.api.Assertions.assertThat;

import com.hsp.common.pdf.PdfDocument.Column;
import com.hsp.common.pdf.PdfDocument.PageSetup;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.text.PDFTextStripper;
import org.apache.pdfbox.text.TextPosition;
import org.junit.jupiter.api.Test;

/** F-012 T-17 (AC-9.1, 9.2, 9.4). */
class PdfPageSetupTest {

    /** Everything drawn on every page of a document that uses each part of the component, as one hash. */
    private static String drawn(byte[] pdf) throws Exception {
        MessageDigest sha = MessageDigest.getInstance("SHA-256");
        try (PDDocument d = Loader.loadPDF(pdf)) {
            for (PDPage page : d.getPages()) {
                sha.update(page.getMediaBox().toString().getBytes());
                sha.update(page.getContents().readAllBytes());
            }
        }
        return HexFormat.of().formatHex(sha.digest());
    }

    @Test
    void theReceiptAndTheBillAreDrawnExactlyAsBefore() throws Exception {
        List<List<String>> rows = new ArrayList<>();
        for (int i = 1; i <= 90; i++) {
            rows.add(List.of("Line " + i, "Some words about line " + i + " that are long enough to wrap around inside its own column when needed", "₹" + i + ".00"));
        }
        byte[] pdf = PdfDocument.create("2026-27/000042", "2026-27/000042").centered("Shanti Niketan", true).centered("Pune", false).heading("Maintenance bill").subheading("Charges")
                .rows("Billed to", "आशा पाटील").gap(8).table(List.of(new Column("Charge", 2f, false), new Column("How it was worked out", 5f, false), new Column("Amount", 2f, true)), rows)
                .note("Thank you.\nPlease pay in time.").stamp("CANCELLED").toBytes();
        assertThat(drawn(pdf)).isEqualTo("b1cbf2bf6f14e39df684a3cf6c221af7d9167e4bccb6dea37fe7632eee363c66"); // taken before PageSetup existed
    }

    private static final List<String> HEADER = List.of("Shanti Niketan", "Overdue dues (defaulters list)", "As on 26-Dec-2026", "Made on 26-Dec-2026 11:40 IST by Asha Patil");

    /** The nine columns of the dues list with the largest amounts, a long name and a name without a space. */
    private static byte[] nineColumns(int rows) {
        List<Column> columns = List.of(new Column("Flat", 8, false), new Column("Wing", 9, false), new Column("Primary owner", 20, false), new Column("Opening dues", 11, true),
                new Column("Bills outstanding", 11, true), new Column("Total dues", 11, true), new Column("Overdue amount", 11, true), new Column("Oldest due date", 10, false),
                new Column("Days overdue", 6, true));
        List<List<String>> table = new ArrayList<>();
        for (int i = 1; i <= rows; i++) {
            table.add(List.of("A-" + i, "Wing A", "Owner" + i + " Venkatasubramanian Lakshminarayanan of the third floor", "₹99,99,999.99", "₹99,99,999.99", "₹1,99,99,999.98", "₹99,99,999.99",
                    "01-Apr-2026", String.valueOf(i)));
        }
        table.add(List.of("Total", "", "", "", "", "₹12,34,56,789.00", "₹99,99,99,999.99", "", ""));
        return PdfDocument.create(new PageSetup("Dues", true, HEADER)).table(columns, table, 1).note("The end.").toBytes();
    }

    @Test
    void everyPageOfAWideReportIsLandscapeWithTheHeaderLinesTheHeadingsAndItsNumber() throws Exception {
        byte[] pdf = nineColumns(120);
        int pages = PdfText.pages(pdf);
        assertThat(pages).isGreaterThan(3);
        try (PDDocument d = Loader.loadPDF(pdf)) {
            for (PDPage page : d.getPages()) {
                assertThat(page.getMediaBox().getWidth()).isEqualTo(PDRectangle.A4.getHeight());
                assertThat(page.getMediaBox().getHeight()).isEqualTo(PDRectangle.A4.getWidth());
            }
            assertThat(d.getDocumentInformation().getTitle()).isEqualTo("Dues");
        }
        for (int p = 1; p <= pages; p++) {
            assertThat(PdfText.page(pdf, p)).as("page " + p).contains(HEADER.toArray(String[]::new)).contains("Primary owner").contains("Page " + p + " of " + pages);
        }
        // no row is split: the owner and the day count of a row are on the page of its flat
        for (int i = 1; i <= 120; i++) {
            String owner = "Owner" + i + " ";
            String last = "third floor";
            for (int p = 1; p <= pages; p++) {
                String page = PdfText.page(pdf, p);
                assertThat(page.split(owner, -1)).as("row %s", i).hasSizeLessThanOrEqualTo(2);
                assertThat(page.split(last, -1).length).isEqualTo(page.split("Owner\\d", -1).length);
            }
        }
        assertThat(PdfSafety.problems(pdf)).isEmpty();
    }

    /** Amounts stay on one line: a grouping that breaks in the middle would be read as another number. */
    @Test
    void amountsFitTheirColumns() {
        assertThat(PdfText.of(nineColumns(1))).contains("₹99,99,999.99 ₹99,99,999.99 ₹1,99,99,999.98 ₹99,99,999.99").contains("₹12,34,56,789.00").contains("₹99,99,99,999.99");
    }

    @Test
    void theLastRowsAreBold() throws Exception {
        List<Column> columns = List.of(new Column("Month", 1, false), new Column("Received", 1, true));
        byte[] pdf = PdfDocument.create(new PageSetup("R", false, List.of())).table(columns, List.of(List.of("Apr 2026", "one"), List.of("Total", "two")), 1).toBytes();
        List<String> bold = new ArrayList<>();
        try (PDDocument d = Loader.loadPDF(pdf)) {
            new PDFTextStripper() {
                @Override
                protected void writeString(String text, List<TextPosition> positions) {
                    if (positions.getFirst().getFont().getName().contains("Bold")) {
                        bold.add(text.strip());
                    }
                }
            }.getText(d);
        }
        assertThat(bold).containsExactly("Month", "Received", "Total", "two");
    }

    /** A society name and a person's name are typed texts: long ones go on in the next line, hostile ones are characters. */
    @Test
    void aLongOrHostileHeaderLineIsTextAndFits() {
        String html = "<b>A & B</b> <img src=\"x\">";
        byte[] pdf = PdfDocument.create(new PageSetup("R", false, List.of("Very long name ".repeat(12).strip(), html, "a", "b"))).heading("First").note("Body").toBytes();
        assertThat(PdfText.of(pdf)).contains("Very long name ".repeat(12).strip()).contains(html).contains("First");
        assertThat(PdfText.pages(pdf)).isEqualTo(1);
    }

    /** What stands on the pages: each character with the number of its glyph and its place, whatever the font object is called. */
    private static List<String> glyphs(byte[] pdf) throws Exception {
        List<String> found = new ArrayList<>();
        try (PDDocument d = Loader.loadPDF(pdf)) {
            new PDFTextStripper() {
                @Override
                protected void processTextPosition(TextPosition p) {
                    if (p.getY() < 700) { // not the page number, which has another place with a page mark
                        found.add(p.getUnicode() + " " + p.getCharacterCodes()[0] + " " + Math.round(p.getX() * 10) + " " + p.getFont().getName().replaceAll(".*\\+", ""));
                    }
                }
            }.getText(d);
        }
        return found;
    }

    /** Text without Devanagari takes a quicker way in a report; the glyphs must be those of the receipt. Names in Devanagari still join their letters. */
    @Test
    void theQuickWayDrawsTheSameGlyphs() throws Exception {
        List<Column> columns = List.of(new Column("Name", 3, false), new Column("Amount", 1, true));
        List<List<String>> rows = List.of(List.of("Office fi ffl AV To 1/2 é–“x” Ünal", "₹12,34,567.89"), List.of("क्षत्रिय श्री प्रज्ञा र्कि Asha", PdfDocument.MINUS + "₹0.10"), List.of("Total", "₹1.00"));
        byte[] receipt = PdfDocument.create("", "").table(columns, rows, 1).toBytes();
        byte[] report = PdfDocument.create(new PageSetup("", false, List.of())).table(columns, rows, 1).toBytes();
        assertThat(glyphs(report)).hasSizeGreaterThan(60).isEqualTo(glyphs(receipt));
    }

    /** RF-4, R-7. */
    @Test
    void theFontHasTheMinusSign() {
        assertThat(PdfDocument.clean(PdfDocument.MINUS + "₹12,000.00")).isEqualTo("\u2212₹12,000.00");
    }
}
