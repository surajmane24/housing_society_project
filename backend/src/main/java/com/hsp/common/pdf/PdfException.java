package com.hsp.common.pdf;

/** A document could not be made (a missing font, a full disk is not possible: it is made in memory). The caller answers DOCUMENT_FAILED. */
public class PdfException extends RuntimeException {

    public PdfException(String message, Throwable cause) {
        super(message, cause);
    }
}
