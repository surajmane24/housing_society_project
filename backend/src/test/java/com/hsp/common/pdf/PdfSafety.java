package com.hsp.common.pdf;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.cos.COSName;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDResources;

/**
 * Test helper of the security tester (F-005 11.4): what a PDF could do besides showing text. Lists every active or outside-reaching feature
 * it finds: links and other annotations, actions that run on open, JavaScript, embedded files, forms, pictures, outside addresses. The build
 * rule keeps PDFBox inside this package, so the walk lives here.
 */
public final class PdfSafety {

    private PdfSafety() {}

    /** Names that make a PDF do something or reach out; none may appear in our documents. */
    private static final List<String> ACTIVE = List.of("/URI", "/JavaScript", "/JS", "/Launch", "/OpenAction", "/AA", "/EmbeddedFile", "/EmbeddedFiles", "/AcroForm", "/XFA",
            "/SubmitForm", "/GoToR", "/GoToE", "/ImportData", "/RichMedia", "/Annots", "/Names", "/Encrypt", "/Outlines");

    /** Everything found; empty = a document that only shows its pages. */
    public static List<String> problems(byte[] pdf) {
        List<String> found = new ArrayList<>();
        String raw = new String(pdf, StandardCharsets.ISO_8859_1);
        for (String name : ACTIVE) {
            // a PDF name ends at a delimiter or white space: "/AA" must not match "/AAbc"
            if (raw.matches("(?s).*" + java.util.regex.Pattern.quote(name) + "[\\s/<>\\[\\]()%].*")) {
                found.add("raw name " + name);
            }
        }
        if (raw.contains("http://") || raw.contains("https://") || raw.contains("ftp://") || raw.contains("file://")) {
            found.add("raw address in the file bytes");
        }
        try (PDDocument d = Loader.loadPDF(pdf)) {
            var catalog = d.getDocumentCatalog().getCOSObject();
            for (COSName key : List.of(COSName.OPEN_ACTION, COSName.AA, COSName.NAMES, COSName.ACRO_FORM, COSName.getPDFName("Metadata"), COSName.getPDFName("URI"))) {
                if (catalog.containsKey(key)) {
                    found.add("catalog has " + key.getName());
                }
            }
            if (d.isEncrypted()) {
                found.add("encrypted");
            }
            for (PDPage page : d.getPages()) {
                if (!page.getAnnotations().isEmpty()) {
                    found.add("annotations on a page: " + page.getAnnotations().size());
                }
                PDResources res = page.getResources();
                if (res != null) {
                    for (COSName x : res.getXObjectNames()) {
                        found.add("picture or form object " + x.getName());
                    }
                }
            }
        } catch (IOException e) {
            found.add("not readable: " + e.getMessage());
        }
        return found;
    }

    /** Title, author, producer, subject, keywords, creator of the document information. */
    public static List<String> info(byte[] pdf) {
        try (PDDocument d = Loader.loadPDF(pdf)) {
            var i = d.getDocumentInformation();
            List<String> out = new ArrayList<>();
            for (String s : new String[] {i.getTitle(), i.getAuthor(), i.getProducer(), i.getSubject(), i.getKeywords(), i.getCreator()}) {
                out.add(s == null ? "" : s);
            }
            return out;
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }
}
