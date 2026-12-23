package com.hsp.common.storage.internal;

import java.util.ArrayList;
import java.util.List;

/** The parts of a JPEG before its picture data. Reads lengths only, never past the end, and gives up quietly on anything odd. */
final class JpegSegments {

    static final int APP1 = 0xE1;
    static final int START_OF_SCAN = 0xDA;
    private static final int END_OF_IMAGE = 0xD9;
    private static final int MAX_SEGMENTS = 2000;

    /** @param marker the second marker byte, e.g. {@code 0xE1}; {@code from} (included) and {@code to} (excluded) enclose the content */
    record Segment(int marker, int from, int to) {}

    private JpegSegments() {}

    /** Every segment up to and with the first start of scan. */
    static List<Segment> of(byte[] b) {
        List<Segment> out = new ArrayList<>();
        int i = 2;
        while (i + 3 < b.length && out.size() < MAX_SEGMENTS && (b[i] & 0xFF) == 0xFF) {
            int marker = b[i + 1] & 0xFF;
            if (marker == 0xFF) { // a fill byte
                i++;
                continue;
            }
            int length = (b[i + 2] & 0xFF) << 8 | b[i + 3] & 0xFF;
            int end = i + 2 + length;
            if (length < 2 || end > b.length) {
                break;
            }
            out.add(new Segment(marker, i + 4, end));
            if (marker == START_OF_SCAN) {
                break;
            }
            i = end;
        }
        return out;
    }

    /**
     * Does the picture itself come to its end? The decoder of the JDK fills a cut-off picture with grey and says nothing. An embedded small
     * picture has an end mark too, but it is inside a segment before the first scan, so it does not count.
     */
    static boolean isComplete(byte[] b) {
        List<Segment> segments = of(b);
        if (segments.isEmpty() || segments.getLast().marker() != START_OF_SCAN) {
            return false;
        }
        for (int i = segments.getLast().to(); i + 1 < b.length; i++) {
            if ((b[i] & 0xFF) == 0xFF && (b[i + 1] & 0xFF) == END_OF_IMAGE) {
                return true;
            }
        }
        return false;
    }
}
