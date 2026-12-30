package com.hsp.common.storage;

/**
 * The virus check of a file that is stored as it came (B-065, ADR-017 amendment of 2026-12-28): PDFs. Pictures are made anew and need none. The implementation
 * is chosen by {@code hsp.storage.scan.mode}. Only {@code FileStorageService.upload} asks it, never inside a transaction: an answer may take 30 seconds.
 */
public interface FileScanner {

    enum Result {
        /** The scan service has read the whole file and found nothing. */
        CLEAN,
        INFECTED,
        /** Every other end: no service, no answer in time, half an answer, an answer that is not understood. The file is not stored. */
        NOT_AVAILABLE
    }

    /** Never throws because of the scan service. */
    Result scan(byte[] content);

    /** Does the scan service answer at this moment? Asked at the start of the server, for one line in the log. */
    boolean answers();
}
