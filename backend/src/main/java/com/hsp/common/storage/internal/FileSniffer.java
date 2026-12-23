package com.hsp.common.storage.internal;

import com.hsp.common.storage.FileKind;
import java.util.Optional;

/**
 * The kind of a file by its content (AC-2.2, F-007 design 5.1.2). What has no signature here does not exist for HSP: HTML, SVG, GIF, HEIC,
 * ZIP and programs are all "not accepted", whatever name or type the browser sends.
 */
final class FileSniffer {

    private static final byte[] JPEG = {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF};
    private static final byte[] PNG = {(byte) 0x89, 'P', 'N', 'G', '\r', '\n', 0x1A, '\n'};

    private FileSniffer() {}

    static Optional<FileKind> kindOf(byte[] b) {
        if (startsWith(b, JPEG)) {
            return Optional.of(FileKind.JPEG);
        }
        if (startsWith(b, PNG)) {
            return Optional.of(FileKind.PNG);
        }
        return PdfCheck.isPdf(b) ? Optional.of(FileKind.PDF) : Optional.empty();
    }

    static boolean startsWith(byte[] b, byte[] signature) {
        return b.length >= signature.length && java.util.Arrays.equals(b, 0, signature.length, signature, 0, signature.length);
    }
}
