package com.hsp.common.storage.internal;

import com.hsp.common.storage.FileKind;
import com.hsp.common.storage.internal.JpegSegments.Segment;
import java.nio.ByteBuffer;
import java.util.List;
import java.util.Optional;

/**
 * What a picture will cost, read from its bytes before any decoder is called (B-056, F-008 design 5.2, ADR-017 amendment A). Strict on purpose:
 * the JDK decoder is more tolerant than {@link JpegSegments} (it skips marks without content and starts again after an end mark), so a header
 * that the two could read differently is not accepted at all. Otherwise a harmless size in front could hide the one that is decoded.
 *
 * @param samples the numbers the decoder has to keep: for each colour component its width x height after its sampling factors (JPEG), or
 *                width x height x channels, twice for 16 bits (PNG)
 * @param scans   passes over the picture data of a JPEG, never fewer than the decoder will read; 1 for a PNG
 */
record ImageHeader(int width, int height, long samples, int scans) {

    private static final int FIRST_FRAME = 0xC0; // baseline; C1 extended, C2 progressive: the three that the JDK decodes
    private static final int LAST_FRAME = 0xC2;
    private static final int ODD = -1;
    private static final byte[] PNG_START = {(byte) 0x89, 'P', 'N', 'G', '\r', '\n', 0x1A, '\n', 0, 0, 0, 13, 'I', 'H', 'D', 'R'};

    /** Empty when the header is cut off, odd or ambiguous. */
    static Optional<ImageHeader> of(byte[] b, FileKind kind) {
        return switch (kind) {
            case JPEG -> jpeg(b);
            case PNG -> png(b);
            default -> Optional.empty();
        };
    }

    // ---- JPEG

    private static Optional<ImageHeader> jpeg(byte[] b) {
        List<Segment> segments = JpegSegments.of(b);
        if (segments.isEmpty() || segments.getLast().marker() != JpegSegments.START_OF_SCAN) {
            return Optional.empty();
        }
        Segment frame = null;
        for (Segment s : segments) {
            if (isFrame(s.marker())) {
                if (frame != null) {
                    return Optional.empty();
                }
                frame = s;
            } else if (!hasLength(s.marker())) {
                return Optional.empty();
            }
        }
        int scans = scans(b, segments.getLast().to());
        return frame == null || scans == ODD ? Optional.empty() : frame(b, frame, scans);
    }

    private static boolean isFrame(int marker) {
        return marker >= FIRST_FRAME && marker <= LAST_FRAME;
    }

    /**
     * Tables (DHT, DQT, DRI, DAC, DNL), application data, comments and the scan itself. Marks without content (TEM, RST, SOI, EOI) are the
     * dangerous ones: {@link JpegSegments} would take the next two bytes for a length and jump over a real frame header.
     */
    private static boolean hasLength(int marker) {
        return marker == 0xC4 || marker == 0xCC || marker >= 0xDA && marker <= 0xDD || marker >= 0xE0 && marker <= 0xEF || marker == 0xFE;
    }

    /** Precision (1 byte), height (2), width (2), number of components (1), then for each its id, its two sampling factors and its table. */
    private static Optional<ImageHeader> frame(byte[] b, Segment s, int scans) {
        int length = s.to() - s.from();
        if (length < 6) {
            return Optional.empty();
        }
        int height = number(b, s.from() + 1);
        int width = number(b, s.from() + 3);
        int components = b[s.from() + 5] & 0xFF;
        if (width < 1 || height < 1 || components != 1 && components != 3 || length != 6 + 3 * components) {
            return Optional.empty();
        }
        int hMax = 0;
        int vMax = 0;
        for (int i = 0; i < components; i++) {
            int factors = b[s.from() + 7 + 3 * i] & 0xFF;
            int h = factors >> 4;
            int v = factors & 0x0F;
            if (h < 1 || h > 4 || v < 1 || v > 4) {
                return Optional.empty();
            }
            hMax = Math.max(hMax, h);
            vMax = Math.max(vMax, v);
        }
        long samples = 0;
        for (int i = 0; i < components; i++) {
            int factors = b[s.from() + 7 + 3 * i] & 0xFF;
            // not rounded up: a 50-megapixel 4:2:0 photo with odd sides is still 75 million samples
            samples += (long) width * height * (factors >> 4) * (factors & 0x0F) / (hMax * vMax);
        }
        return Optional.of(new ImageHeader(width, height, samples, scans));
    }

    /**
     * Every start of scan from the first one to the end of the picture. Walks the way the decoder does: inside picture data {@code FF} is
     * followed by {@code 00} or a restart mark, and any other segment is jumped over by its length (its content may contain an end mark).
     * What a phone appends after the end of the picture (a second picture, a short film) does not count. Marks that no picture has (the
     * reserved ones, a second frame) are {@link #ODD}: the JDK decoder goes on behind some of them, at a place that is not certain.
     */
    private static int scans(byte[] b, int from) {
        int scans = 1;
        int i = from;
        while (i + 1 < b.length) {
            int marker = b[i + 1] & 0xFF;
            if ((b[i] & 0xFF) != 0xFF || marker == 0 || marker == 0xFF || marker >= 0xD0 && marker <= 0xD7) {
                i++; // picture data, a fill byte or a restart mark
            } else if (marker == JpegSegments.END_OF_IMAGE) {
                break;
            } else if (!hasLength(marker)) {
                return ODD;
            } else if (i + 3 >= b.length) {
                break;
            } else {
                scans += marker == JpegSegments.START_OF_SCAN ? 1 : 0;
                i += 2 + Math.max(2, number(b, i + 2));
            }
        }
        return scans;
    }

    private static int number(byte[] b, int at) {
        return (b[at] & 0xFF) << 8 | b[at + 1] & 0xFF;
    }

    // ---- PNG

    /** The first chunk is always IHDR with 13 bytes: width (4), height (4), bits, colour type and three more. */
    private static Optional<ImageHeader> png(byte[] b) {
        if (!FileSniffer.startsWith(b, PNG_START) || b.length < PNG_START.length + 13) {
            return Optional.empty();
        }
        ByteBuffer header = ByteBuffer.wrap(b, PNG_START.length, 13);
        int width = header.getInt();
        int height = header.getInt();
        int bits = header.get();
        int channels = switch (header.get()) {
            case 0, 3 -> 1; // grey, palette
            case 2 -> 3;
            case 4 -> 2;    // grey with transparency
            case 6 -> 4;
            default -> 0;
        };
        if (width < 1 || height < 1 || channels == 0) {
            return Optional.empty();
        }
        // two sides of up to 31 bits and a factor of up to 8 do not fit into a long
        long pixels = (long) width * height;
        int factor = channels * (bits == 16 ? 2 : 1);
        long samples = pixels > Long.MAX_VALUE / factor ? Long.MAX_VALUE : pixels * factor;
        return Optional.of(new ImageHeader(width, height, samples, 1));
    }
}
