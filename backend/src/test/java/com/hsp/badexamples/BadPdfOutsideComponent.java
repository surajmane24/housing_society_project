package com.hsp.badexamples;

import org.apache.pdfbox.pdmodel.PDDocument;

/** ADR-014: a feature that opens a PDF itself, past the text cleaning of the PDF component. */
public class BadPdfOutsideComponent {

    public int pages() throws Exception {
        try (PDDocument d = new PDDocument()) {
            return d.getNumberOfPages();
        }
    }
}
