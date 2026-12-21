package com.hsp.goodexamples;

import com.hsp.common.pdf.PdfDocument;

/** ADR-014: how a feature makes a PDF: it describes the document and gets the bytes; PDFBox is never touched. Never created. */
public class GoodPdfUse {

    public byte[] receipt(String number, String payer) {
        return PdfDocument.create(number, number).heading("Receipt").rows("Received from", payer).toBytes();
    }
}
