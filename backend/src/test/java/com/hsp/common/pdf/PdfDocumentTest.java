package com.hsp.common.pdf;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.hsp.common.pdf.PdfDocument.Column;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.ArrayList;
import java.util.List;
import javax.imageio.ImageIO;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.rendering.PDFRenderer;
import org.apache.pdfbox.text.PDFTextStripper;
import org.junit.jupiter.api.Test;

/** F-005 AC-13.4, 13.5, design 5.7: the text is taken literally, nothing is a link, every page has its mark, and Devanagari and the rupee sign have glyphs. */
class PdfDocumentTest {

    private static PDDocument open(byte[] bytes) throws Exception {
        return Loader.loadPDF(bytes);
    }

    private static String text(byte[] bytes, int page) throws Exception {
        try (PDDocument d = open(bytes)) {
            PDFTextStripper s = new PDFTextStripper();
            s.setStartPage(page);
            s.setEndPage(page);
            return s.getText(d);
        }
    }

    @Test
    void textIsTakenLiterally() throws Exception {
        String hostile = "<b>A & B</b> <img src=\"http://example.com/x\"> &lt; <script>alert(1)</script> ${7*7} {{x}} =HYPERLINK(\"http://e.com\")";
        assertThat(PdfDocument.clean(hostile)).isEqualTo(hostile);
        byte[] bytes = PdfDocument.create("R/2026-27/000001", "R/2026-27/000001").heading("Receipt").rows("Received from", hostile).toBytes();
        String t = text(bytes, 1).replace("\n", " ").replaceAll("\\s+", " ");
        assertThat(t).contains("<b>A & B</b>").contains("<img src=\"http://example.com/x\">").contains("&lt;").contains("<script>alert(1)</script>").contains("${7*7}");
    }

    @Test
    void noLinksActionsOrForms() throws Exception {
        byte[] bytes = PdfDocument.create("B-1", "B-1").heading("Bill").rows("Society", "http://example.com/x and mailto:a@b.com and javascript:alert(1)")
                .note("https://example.org/pay").toBytes();
        try (PDDocument d = open(bytes)) {
            assertThat(d.getDocumentCatalog().getOpenAction()).isNull();
            assertThat(d.getDocumentCatalog().getAcroForm()).isNull();
            assertThat(d.getDocumentCatalog().getNames()).isNull();
            assertThat(d.getDocumentCatalog().getActions().getCOSObject().size()).isZero();
            d.getPages().forEach(p -> assertThatCode(p));
        }
    }

    private static void assertThatCode(org.apache.pdfbox.pdmodel.PDPage p) {
        try {
            assertThat(p.getAnnotations()).isEmpty();
            assertThat(p.getActions().getCOSObject().size()).isZero();
        } catch (java.io.IOException e) {
            throw new AssertionError(e);
        }
    }

    @Test
    void aCharacterWithoutAGlyphBecomesAQuestionMarkAndNeverThrows() throws Exception {
        assertThat(PdfDocument.clean("Hi 😀 வணக்கம் 你好")).isEqualTo("Hi ? ??????? ??");
        assertThat(PdfDocument.clean("a\u200Db\u200Cc\u0000d\te\nf")).isEqualTo("abcd e f");
        byte[] bytes = PdfDocument.create("T", "T").rows("Remark", "😀 வணக்கம் 你好").toBytes();
        assertThat(text(bytes, 1)).contains("?");
    }

    @Test
    void normalisesToNfc() {
        assertThat(PdfDocument.clean("e\u0301")).isEqualTo("\u00e9");
    }

    @Test
    void devanagariAndRupeeHaveGlyphs() throws Exception {
        String names = "आशा पाटील, मर्यादित, ₹1,05,000.50, श्री गणेश सोसायटी";
        assertThat(PdfDocument.clean(names)).isEqualTo(names);
        byte[] bytes = PdfDocument.create("R/1", "R/1").heading("पावती / Receipt").rows("From", names).toBytes();
        try (PDDocument d = open(bytes)) {
            BufferedImage image = new PDFRenderer(d).renderImageWithDPI(0, 110);
            int dark = 0;
            for (int x = 0; x < image.getWidth(); x++) {
                for (int y = 0; y < image.getHeight(); y++) {
                    if ((image.getRGB(x, y) & 0xFF) < 128) {
                        dark++;
                    }
                }
            }
            assertThat(dark).isGreaterThan(500);
            new File("target/pdf-check").mkdirs();
            ImageIO.write(image, "png", new File("target/pdf-check/devanagari.png"));
        }
    }

    @Test
    void aVeryLongWordWrapsInsideTheColumn() throws Exception {
        String word = "A".repeat(400);
        byte[] bytes = PdfDocument.create("T", "T").rows("Remark", word).note(word).toBytes();
        String t = text(bytes, 1).replace("\n", "");
        assertThat(t.chars().filter(c -> c == 'A').count()).isEqualTo(800);
    }

    @Test
    void everyPageHasTheMarkTheHeaderAndPageXOfY() throws Exception {
        List<List<String>> rows = new ArrayList<>();
        for (int i = 1; i <= 140; i++) {
            rows.add(List.of("Line " + i, "Some words about line " + i + " that are long enough to wrap around inside its own column when needed", "₹" + i + ".00"));
        }
        byte[] bytes = PdfDocument.create("2026-27/000042", "2026-27/000042").heading("Maintenance bill")
                .table(List.of(new Column("Head", 2f, false), new Column("How", 5f, false), new Column("Amount", 2f, true)), rows).toBytes();
        try (PDDocument d = open(bytes)) {
            int pages = d.getNumberOfPages();
            assertThat(pages).isGreaterThan(2);
            assertThat(d.getDocumentInformation().getTitle()).isEqualTo("2026-27/000042");
            for (int p = 1; p <= pages; p++) {
                String t = text(bytes, p);
                assertThat(t).as("page " + p).contains("2026-27/000042").contains("Amount").contains("Page " + p + " of " + pages);
            }
            // a row is never split: every "Line n" is whole on one page together with its amount
            for (int i = 1; i <= 140; i++) {
                int count = 0;
                for (int p = 1; p <= pages; p++) {
                    String t = text(bytes, p).replace("\n", " ");
                    if (t.contains("Line " + i + " ") && t.contains("₹" + i + ".00")) {
                        count++;
                    }
                }
                assertThat(count).as("row " + i).isGreaterThanOrEqualTo(1);
            }
        }
    }

    @Test
    void aStampIsDrawnAndTheDocumentCanBeFinishedOnce() throws Exception {
        PdfDocument doc = PdfDocument.create("R/1", "R/1").heading("Receipt").stamp("CANCELLED");
        byte[] bytes = doc.toBytes();
        try (PDDocument d = open(bytes)) {
            BufferedImage image = new PDFRenderer(d).renderImageWithDPI(0, 60);
            int red = 0;
            for (int x = 0; x < image.getWidth(); x++) {
                for (int y = 0; y < image.getHeight(); y++) {
                    int rgb = image.getRGB(x, y);
                    if (((rgb >> 16) & 0xFF) > ((rgb >> 8) & 0xFF) + 20) {
                        red++;
                    }
                }
            }
            assertThat(red).as("pink pixels of the stamp").isGreaterThan(300);
            new File("target/pdf-check").mkdirs();
            ImageIO.write(new PDFRenderer(d).renderImageWithDPI(0, 80), "png", new File("target/pdf-check/stamp.png"));
        }
        assertThatThrownBy(doc::toBytes).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void theFileIsSmall() {
        assertThat(PdfDocument.create("R/1", "R/1").heading("Receipt").rows("a", "b").toBytes().length).isLessThan(60_000);
    }
}
