package com.hsp.common.storage.internal;

/**
 * How the camera was held (AC-2.4): the value 1 to 8 of the tag {@code 0x0112} in the first Exif segment. Nothing else of the metadata is
 * read. Anything missing or odd is 1, "as it is": a wrong tag must never refuse a picture.
 */
final class ExifOrientation {

    static final int UPRIGHT = 1;
    private static final byte[] EXIF = {'E', 'x', 'i', 'f', 0, 0};
    private static final int TAG = 0x0112;
    private static final int TYPE_SHORT = 3;

    private ExifOrientation() {}

    static int of(byte[] jpeg) {
        for (JpegSegments.Segment s : JpegSegments.of(jpeg)) {
            if (s.marker() == JpegSegments.APP1 && s.to() - s.from() > EXIF.length
                    && java.util.Arrays.equals(jpeg, s.from(), s.from() + EXIF.length, EXIF, 0, EXIF.length)) {
                return read(jpeg, s.from() + EXIF.length, s.to());
            }
        }
        return UPRIGHT;
    }

    /** A small TIFF file: byte order, 42, offset of the first directory; the directory is a count and entries of 12 bytes. */
    private static int read(byte[] b, int start, int end) {
        if (end - start < 8) {
            return UPRIGHT;
        }
        boolean little = b[start] == 'I' && b[start + 1] == 'I';
        if (!little && !(b[start] == 'M' && b[start + 1] == 'M') || number(b, start + 2, 2, little) != 42) {
            return UPRIGHT;
        }
        long directory = start + number(b, start + 4, 4, little);
        if (directory < start || directory + 2 > end) {
            return UPRIGHT;
        }
        int at = (int) directory;
        int entries = (int) number(b, at, 2, little);
        at += 2;
        for (int i = 0; i < entries && at + 12 <= end; i++, at += 12) {
            if (number(b, at, 2, little) == TAG) {
                long value = number(b, at + 8, 2, little);
                boolean good = number(b, at + 2, 2, little) == TYPE_SHORT && number(b, at + 4, 4, little) == 1 && value >= 1 && value <= 8;
                return good ? (int) value : UPRIGHT;
            }
        }
        return UPRIGHT;
    }

    private static long number(byte[] b, int at, int bytes, boolean little) {
        long n = 0;
        for (int i = 0; i < bytes; i++) {
            n = n << 8 | b[little ? at + bytes - 1 - i : at + i] & 0xFF;
        }
        return n;
    }
}
