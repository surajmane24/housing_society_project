package com.hsp.common.storage.internal;

import java.nio.charset.StandardCharsets;

/**
 * Is this a PDF? Only the first and the last bytes are looked at (F-007 D-4): no parser of ours reads a stranger's PDF. It is stored as it
 * came and only ever sent as a download.
 */
final class PdfCheck {

    private static final byte[] VERSION_1 = "%PDF-1.".getBytes(StandardCharsets.US_ASCII);
    private static final byte[] VERSION_2 = "%PDF-2.".getBytes(StandardCharsets.US_ASCII);
    private static final byte[] END = "%%EOF".getBytes(StandardCharsets.US_ASCII);
    private static final int TAIL = 1024;

    private PdfCheck() {}

    static boolean isPdf(byte[] b) {
        return (FileSniffer.startsWith(b, VERSION_1) || FileSniffer.startsWith(b, VERSION_2)) && endsWithMarker(b);
    }

    private static boolean endsWithMarker(byte[] b) {
        for (int i = b.length - END.length; i >= Math.max(0, b.length - TAIL); i--) {
            if (java.util.Arrays.equals(b, i, i + END.length, END, 0, END.length)) {
                return true;
            }
        }
        return false;
    }
}
