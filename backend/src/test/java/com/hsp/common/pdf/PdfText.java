package com.hsp.common.pdf;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;

/** Test helper: the text of a PDF (the build rule keeps PDFBox inside this package), whitespace folded to single spaces. */
public final class PdfText {

    private PdfText() {}

    public static String of(byte[] bytes) {
        try (PDDocument d = Loader.loadPDF(bytes)) {
            return new PDFTextStripper().getText(d).replace("\n", " ").replaceAll("\\s+", " ");
        } catch (java.io.IOException e) {
            throw new IllegalStateException(e);
        }
    }

    public static int pages(byte[] bytes) {
        try (PDDocument d = Loader.loadPDF(bytes)) {
            return d.getNumberOfPages();
        } catch (java.io.IOException e) {
            throw new IllegalStateException(e);
        }
    }

    /** The text of one page (1-based). */
    public static String page(byte[] bytes, int page) {
        try (PDDocument d = Loader.loadPDF(bytes)) {
            PDFTextStripper s = new PDFTextStripper();
            s.setStartPage(page);
            s.setEndPage(page);
            return s.getText(d).replace("\n", " ").replaceAll("\\s+", " ");
        } catch (java.io.IOException e) {
            throw new IllegalStateException(e);
        }
    }
}
