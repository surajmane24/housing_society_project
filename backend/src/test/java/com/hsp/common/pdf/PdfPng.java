package com.hsp.common.pdf;

import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import javax.imageio.ImageIO;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.rendering.PDFRenderer;

/** Test helper (QA): renders one page of a PDF to a PNG so that a person can LOOK at it (extracted Devanagari text is no proof, ADR-014). */
public final class PdfPng {

    private PdfPng() {}

    /** Width and height of page 1 in points (A4 = 595 x 842). */
    public static float[] pageSize(byte[] pdf) {
        try (PDDocument d = Loader.loadPDF(pdf)) {
            org.apache.pdfbox.pdmodel.common.PDRectangle r = d.getPage(0).getMediaBox();
            return new float[] {r.getWidth(), r.getHeight()};
        } catch (java.io.IOException e) {
            throw new IllegalStateException(e);
        }
    }

    public static void write(byte[] pdf, int pageIndex, float dpi, Path target) {
        try (PDDocument d = Loader.loadPDF(pdf)) {
            BufferedImage img = new PDFRenderer(d).renderImageWithDPI(pageIndex, dpi);
            Files.createDirectories(target.getParent());
            ImageIO.write(img, "png", target.toFile());
        } catch (java.io.IOException e) {
            throw new IllegalStateException(e);
        }
    }
}
