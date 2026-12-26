package com.hsp.common.pdf;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.List;
import org.apache.fontbox.ttf.CmapLookup;
import org.apache.fontbox.ttf.TTFParser;
import org.apache.fontbox.ttf.TrueTypeFont;
import org.apache.pdfbox.io.RandomAccessReadBuffer;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.PDType0Font;
import org.apache.pdfbox.pdmodel.graphics.state.PDExtendedGraphicsState;
import org.apache.pdfbox.util.Matrix;

/**
 * A small, safe PDF writer for the receipt, the bill (ADR-014, F-005 design 5.7) and the reports (F-012). The caller describes the document (heading, label and
 * value rows, a table, a note, a stamp) and gets the bytes; nothing else of PDFBox leaves this package.
 *
 * <p>Text is taken literally. Every text is cleaned once before it is measured: NFC, control characters removed, zero-width joiners left
 * out, every character without a glyph in the font replaced by {@code ?}. Nothing here writes a link, an action, a form or a picture.
 * A4, margin 40 pt, "Page x of y" at the bottom of every page and at its top either the page mark (receipt or bill number) or the header
 * lines of a report ({@link PageSetup}). A table row is never split over two pages; the table header repeats.
 */
public final class PdfDocument {

    /** A column of a table: its heading, its share of the width and whether the text is right aligned (amounts). */
    public record Column(String heading, float share, boolean right) {}

    /**
     * The pages of a report (F-012 D-6).
     *
     * @param title       the document title
     * @param landscape   for a wide table
     * @param headerLines at the top of every page, left aligned; the first two in bold
     */
    public record PageSetup(String title, boolean landscape, List<String> headerLines) {
        public PageSetup {
            headerLines = List.copyOf(headerLines);
        }
    }

    /** The minus sign (U+2212), which the font has: a negative amount is easier to see with it than with a hyphen. */
    public static final String MINUS = "\u2212";

    private static final float MARGIN = 40f;
    private static final float BOTTOM = MARGIN + 14f;
    private static final byte[] REGULAR = read("/fonts/Mukta-Regular.ttf");
    private static final byte[] BOLD = read("/fonts/Mukta-Bold.ttf");

    private final PDDocument doc = new PDDocument();
    private final PDType0Font regular;
    private final PDType0Font bold;
    /** The same two fonts for text without Devanagari in a report; null in the receipt and the bill. See {@link #fontFor}. */
    private final PDType0Font plainRegular;
    private final PDType0Font plainBold;
    private final PDRectangle paper;
    /** Between the margins. */
    private final float width;
    private final String pageMark;
    private final List<String> headerLines;
    private final List<PDPage> pages = new ArrayList<>();
    private PDPageContentStream out;
    private float y;
    private String stamp;
    private boolean finished;

    private PdfDocument(String title, String pageMark, boolean landscape, List<String> headerLines, boolean report) {
        this.paper = landscape ? new PDRectangle(PDRectangle.A4.getHeight(), PDRectangle.A4.getWidth()) : PDRectangle.A4;
        this.width = paper.getWidth() - 2 * MARGIN;
        try {
            this.regular = PDType0Font.load(doc, new ByteArrayInputStream(REGULAR), true);
            this.bold = PDType0Font.load(doc, new ByteArrayInputStream(BOLD), true);
            this.plainRegular = report ? plain(REGULAR) : null;
            this.plainBold = report ? plain(BOLD) : null;
            doc.getDocumentInformation().setTitle(clean(title));
            doc.getDocumentInformation().setProducer("HSP");
            this.pageMark = clean(pageMark);
            this.headerLines = headerLines.stream().map(PdfDocument::clean).toList();
            newPage();
        } catch (IOException e) {
            throw new PdfException("Could not start the document", e);
        }
    }

    /** A new document; {@code title} is the document title (the number), {@code pageMark} is printed on every page. */
    public static PdfDocument create(String title, String pageMark) {
        return new PdfDocument(title, pageMark, false, List.of(), false);
    }

    /** A new document with these lines at the top of every page. */
    public static PdfDocument create(PageSetup setup) {
        return new PdfDocument(setup.title(), "", setup.landscape(), setup.headerLines(), true);
    }

    /** The font without the joining of letters. */
    private PDType0Font plain(byte[] font) throws IOException {
        TrueTypeFont ttf = new TTFParser().parse(new RandomAccessReadBuffer(font));
        ttf.setEnableGsub(false);
        return PDType0Font.load(doc, ttf, true);
    }

    /**
     * Devanagari letters join, and PDFBox works that out for every text of a font that can do it, whatever the text: 2,000 rows of nine cells took 20 s and more,
     * nearly all of it for amounts and dates. Latin letters, digits, signs and the rupee sign have nothing to join and are drawn by the plain font.
     */
    private PDType0Font fontFor(String s, PDType0Font font) {
        if (plainRegular == null || !s.codePoints().allMatch(cp -> cp < 0x0300 || cp >= 0x2000 && cp < 0x2C00)) {
            return font;
        }
        return font == bold ? plainBold : plainRegular;
    }

    private static byte[] read(String path) {
        try (InputStream in = PdfDocument.class.getResourceAsStream(path)) {
            if (in == null) {
                throw new IllegalStateException("Font missing: " + path);
            }
            return in.readAllBytes();
        } catch (IOException e) {
            throw new IllegalStateException("Font unreadable: " + path, e);
        }
    }

    // ---- the description of the document ----

    public PdfDocument heading(String text) {
        draw(wrap(clean(text), bold, 16, width), bold, 16, 20, 6);
        return this;
    }

    public PdfDocument subheading(String text) {
        draw(wrap(clean(text), bold, 11, width), bold, 11, 15, 4);
        return this;
    }

    /** A line of centred text (the letterhead). */
    public PdfDocument centered(String text, boolean strong) {
        PDType0Font f = strong ? bold : regular;
        float size = strong ? 14 : 10;
        for (String line : wrap(clean(text), f, size, width)) {
            ensure(size + 4);
            text(line, f, size, MARGIN + (width - width(line, f, size)) / 2, y - size);
            y -= size + 4;
        }
        return this;
    }

    /** A label and its value on one line; a long value wraps inside its own column. */
    public PdfDocument rows(String label, String value) {
        float labelWidth = 150f;
        List<String> labelLines = wrap(clean(label), regular, 10, labelWidth - 6);
        List<String> valueLines = wrap(clean(value), regular, 10, width - labelWidth);
        int n = Math.max(labelLines.size(), valueLines.size());
        ensure(n * 14f + 2);
        for (int i = 0; i < n; i++) {
            if (i < labelLines.size()) {
                text(labelLines.get(i), regular, 10, MARGIN, y - 10);
            }
            if (i < valueLines.size()) {
                text(valueLines.get(i), bold, 10, MARGIN + labelWidth, y - 10);
            }
            y -= 14;
        }
        y -= 2;
        return this;
    }

    /** A table whose header repeats on every page and whose rows are never split. */
    public PdfDocument table(List<Column> columns, List<List<String>> rows) {
        return table(columns, rows, 0);
    }

    /** The same with the last {@code boldLastRows} rows in bold: the total rows. */
    public PdfDocument table(List<Column> columns, List<List<String>> rows, int boldLastRows) {
        float[] x = new float[columns.size() + 1];
        float total = 0;
        for (Column c : columns) {
            total += c.share();
        }
        x[0] = MARGIN;
        for (int i = 0; i < columns.size(); i++) {
            x[i + 1] = x[i] + width * columns.get(i).share() / total;
        }
        header(columns, x);
        int number = 0;
        for (List<String> row : rows) {
            PDType0Font font = ++number > rows.size() - boldLastRows ? bold : regular;
            List<List<String>> cells = new ArrayList<>();
            int lines = 1;
            for (int i = 0; i < columns.size(); i++) {
                List<String> l = wrap(clean(i < row.size() ? row.get(i) : ""), font, 9.5f, x[i + 1] - x[i] - 8);
                cells.add(l);
                lines = Math.max(lines, l.size());
            }
            float height = lines * 13f + 6;
            if (y - height < BOTTOM) {
                newPage();
                header(columns, x);
            }
            for (int i = 0; i < columns.size(); i++) {
                int k = 0;
                for (String line : cells.get(i)) {
                    float tx = columns.get(i).right() ? x[i + 1] - 4 - width(line, font, 9.5f) : x[i] + 4;
                    text(line, font, 9.5f, tx, y - 11 - k * 13f);
                    k++;
                }
            }
            line(MARGIN, y - height, MARGIN + width, y - height, 0.3f);
            y -= height;
        }
        y -= 6;
        return this;
    }

    /** Free text under the document, line breaks kept. */
    public PdfDocument note(String text) {
        for (String paragraph : text.split("\n", -1)) {
            draw(wrap(clean(paragraph), regular, 9.5f, width), regular, 9.5f, 13, 0);
        }
        y -= 6;
        return this;
    }

    public PdfDocument gap(float points) {
        y -= points;
        return this;
    }

    /** A large diagonal word over every page, for example {@code CANCELLED}. */
    public PdfDocument stamp(String word) {
        this.stamp = clean(word);
        return this;
    }

    /** Finishes the document and returns its bytes. Only once. */
    public byte[] toBytes() {
        if (finished) {
            throw new IllegalStateException("The document is finished");
        }
        finished = true;
        try {
            out.close();
            int count = pages.size();
            for (int i = 0; i < count; i++) {
                try (PDPageContentStream c = new PDPageContentStream(doc, pages.get(i), PDPageContentStream.AppendMode.APPEND, true, true)) {
                    String footer = "Page " + (i + 1) + " of " + count;
                    c.beginText();
                    c.setFont(fontFor(footer, regular), 8);
                    c.newLineAtOffset(MARGIN + (width - width(footer, regular, 8)) / 2, MARGIN - 4);
                    c.showText(footer);
                    c.endText();
                    if (stamp != null && !stamp.isEmpty()) {
                        PDExtendedGraphicsState state = new PDExtendedGraphicsState();
                        state.setNonStrokingAlphaConstant(0.22f);
                        c.setGraphicsStateParameters(state);
                        c.setNonStrokingColor(0.8f, 0f, 0f);
                        c.beginText();
                        c.setFont(bold, 80);
                        float w = width(stamp, bold, 80);
                        c.setTextMatrix(Matrix.getRotateInstance(Math.toRadians(35), paper.getWidth() / 2 - w / 2 * 0.82f, paper.getHeight() / 2 - w / 2 * 0.57f));
                        c.showText(stamp);
                        c.endText();
                    }
                }
            }
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            doc.save(bytes);
            doc.close();
            return bytes.toByteArray();
        } catch (IOException e) {
            throw new PdfException("Could not finish the document", e);
        }
    }

    // ---- text cleaning ----

    /**
     * The text as it will be drawn: NFC, a line break or tab as a space, other control characters removed, zero-width joiner and non-joiner
     * left out, and every character the font has no glyph for replaced by a question mark. Public so a test can see exactly what is drawn.
     */
    public static String clean(String raw) {
        if (raw == null) {
            return "";
        }
        String nfc = Normalizer.normalize(raw, Normalizer.Form.NFC);
        StringBuilder sb = new StringBuilder(nfc.length());
        nfc.codePoints().forEach(cp -> {
            if (cp == '\n' || cp == '\r' || cp == '\t') {
                sb.append(' ');
            } else if (Character.isISOControl(cp) || cp == 0x200B || cp == 0x200C || cp == 0x200D || cp == 0xFEFF || cp == 0x2028 || cp == 0x2029) {
                // left out
            } else if (hasGlyph(cp)) {
                sb.appendCodePoint(cp);
            } else {
                sb.append('?');
            }
        });
        return sb.toString();
    }

    private static final CmapLookup CMAP = cmap();

    private static CmapLookup cmap() {
        try (TrueTypeFont ttf = new TTFParser().parse(new RandomAccessReadBuffer(REGULAR))) {
            return ttf.getUnicodeCmapLookup();
        } catch (IOException e) {
            throw new IllegalStateException("Font unreadable", e);
        }
    }

    private static boolean hasGlyph(int cp) {
        return CMAP.getGlyphId(cp) != 0;
    }

    // ---- layout ----

    private float width(String s, PDType0Font font, float size) {
        try {
            return font.getStringWidth(s) / 1000f * size;
        } catch (IOException | IllegalArgumentException e) {
            throw new PdfException("Could not measure the text", e);
        }
    }

    /** Wraps at spaces, and inside a word that is longer than the line. */
    private List<String> wrap(String text, PDType0Font font, float size, float max) {
        List<String> lines = new ArrayList<>();
        if (text.isEmpty()) {
            lines.add("");
            return lines;
        }
        StringBuilder line = new StringBuilder();
        for (String word : text.split(" ", -1)) {
            String candidate = line.length() == 0 ? word : line + " " + word;
            if (width(candidate, font, size) <= max) {
                line = new StringBuilder(candidate);
                continue;
            }
            if (line.length() > 0) {
                lines.add(line.toString());
                line = new StringBuilder();
            }
            // the word alone: break it by code points when it is wider than the line
            StringBuilder piece = new StringBuilder();
            for (int cp : word.codePoints().toArray()) {
                String next = piece + new String(Character.toChars(cp));
                if (piece.length() > 0 && width(next, font, size) > max) {
                    lines.add(piece.toString());
                    piece = new StringBuilder();
                }
                piece.appendCodePoint(cp);
            }
            line = piece;
        }
        lines.add(line.toString());
        return lines;
    }

    private void draw(List<String> lines, PDType0Font font, float size, float leading, float after) {
        for (String l : lines) {
            ensure(leading);
            text(l, font, size, MARGIN, y - size);
            y -= leading;
        }
        y -= after;
    }

    private void header(List<Column> columns, float[] x) {
        List<List<String>> headings = new ArrayList<>();
        int lines = 1;
        for (int i = 0; i < columns.size(); i++) {
            List<String> h = wrap(clean(columns.get(i).heading()), bold, 9.5f, x[i + 1] - x[i] - 8);
            headings.add(h);
            lines = Math.max(lines, h.size());
        }
        float height = 20f + (lines - 1) * 12f;
        if (y - height - 20 < BOTTOM) {
            newPage();
        }
        for (int i = 0; i < columns.size(); i++) {
            int k = 0;
            for (String h : headings.get(i)) {
                float tx = columns.get(i).right() ? x[i + 1] - 4 - width(h, bold, 9.5f) : x[i] + 4;
                text(h, bold, 9.5f, tx, y - 13 - k * 12f);
                k++;
            }
        }
        line(MARGIN, y - height + 2, MARGIN + width, y - height + 2, 0.8f);
        y -= height;
    }

    /** Not through {@link #ensure}: they are drawn on a page that has just begun. A name that is too long for the line goes on in the next one. */
    private void headerLines() {
        if (headerLines.isEmpty()) {
            return;
        }
        y += 14f;
        for (int i = 0; i < headerLines.size(); i++) {
            PDType0Font font = i < 2 ? bold : regular;
            float size = i < 2 ? 11 : 9;
            for (String l : wrap(headerLines.get(i), font, size, width)) {
                text(l, font, size, MARGIN, y - size);
                y -= size + 4;
            }
        }
        line(MARGIN, y - 2, MARGIN + width, y - 2, 0.8f);
        y -= 12;
    }

    private void ensure(float height) {
        if (y - height < BOTTOM) {
            newPage();
        }
    }

    private void newPage() {
        try {
            if (out != null) {
                out.close();
            }
            PDPage page = new PDPage(paper);
            doc.addPage(page);
            pages.add(page);
            out = new PDPageContentStream(doc, page);
            y = paper.getHeight() - MARGIN - 14f;
            if (!pageMark.isEmpty()) {
                text(pageMark, regular, 9, MARGIN + width - width(pageMark, regular, 9), paper.getHeight() - MARGIN);
            }
            headerLines();
        } catch (IOException e) {
            throw new PdfException("Could not add a page", e);
        }
    }

    private void text(String s, PDType0Font font, float size, float x, float baseline) {
        if (s.isEmpty()) {
            return;
        }
        try {
            out.beginText();
            out.setFont(fontFor(s, font), size);
            out.newLineAtOffset(x, baseline);
            out.showText(s);
            out.endText();
        } catch (IOException e) {
            throw new PdfException("Could not draw the text", e);
        }
    }

    private void line(float x1, float y1, float x2, float y2, float thickness) {
        try {
            out.setLineWidth(thickness);
            out.moveTo(x1, y1);
            out.lineTo(x2, y2);
            out.stroke();
        } catch (IOException e) {
            throw new PdfException("Could not draw a line", e);
        }
    }
}
