package com.hsp.common.storage.internal;

import static org.assertj.core.api.Assertions.assertThat;

import com.hsp.common.storage.FileKind;
import com.hsp.common.testsupport.TestPhotos;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Optional;
import java.util.Random;
import java.util.concurrent.atomic.AtomicInteger;
import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.event.IIOReadUpdateListener;
import javax.imageio.stream.MemoryCacheImageInputStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

/** B-056 (F-008 design 5.2): the cost of a picture from its bytes, and never less than the decoder will really use. */
class ImageHeaderTest {

    private static final byte[] TEM = {(byte) 0xFF, 0x01};

    private static Optional<ImageHeader> jpeg(byte[] b) {
        return ImageHeader.of(b, FileKind.JPEG);
    }

    // ---- samples

    @ParameterizedTest
    @CsvSource({"17,17,17,768", "34,17,17,384", "33,17,17,512", "18,17,17,512", "17,34,34,576", "65,17,17,384"})
    void samplesFollowTheSamplingFactors(int first, int second, int third, long samples) {
        // 16 x 16; the factors are given as decimal numbers: 17 = 1x1, 34 = 2x2, 33 = 2x1, 18 = 1x2, 65 = 4x1
        assertThat(jpeg(TestPhotos.tinyJpeg(0xC0, 16, 16, new int[] {first, second, third}, 1))).contains(new ImageHeader(16, 16, samples, 1));
    }

    @Test
    void oneComponentIsItsPixelsWhateverItsFactors() {
        assertThat(jpeg(TestPhotos.tinyJpeg(0xC2, 100, 50, new int[] {0x22}, 1)).orElseThrow().samples()).isEqualTo(5000);
        assertThat(jpeg(TestPhotos.fullDetailHuge()).orElseThrow().samples()).isEqualTo(3L * 7071 * 7071);
    }

    @ParameterizedTest
    @CsvSource({"8,0,1", "16,0,2", "1,3,1", "8,2,3", "16,2,6", "16,4,4", "8,6,4", "16,6,8"})
    void samplesOfAPng(int bits, int colourType, int perPixel) {
        assertThat(ImageHeader.of(TestPhotos.pngHeader(300, 200, bits, colourType), FileKind.PNG)).contains(new ImageHeader(300, 200, 60_000L * perPixel, 1));
    }

    @Test
    void hugeAndOddPngHeaders() {
        ImageHeader most = ImageHeader.of(TestPhotos.pngHeader(Integer.MAX_VALUE, Integer.MAX_VALUE, 16, 6), FileKind.PNG).orElseThrow();
        assertThat(most.samples()).isGreaterThan(ImageCleaner.MAX_SAMPLES);
        for (byte[] odd : new byte[][] {TestPhotos.pngHeader(0, 5, 8, 2), TestPhotos.pngHeader(-5, 5, 8, 2), TestPhotos.pngHeader(5, 5, 8, 1), TestPhotos.pngHeader(5, 5, 8, 7)}) {
            assertThat(ImageHeader.of(odd, FileKind.PNG)).isEmpty();
        }
    }

    // ---- scans

    @ParameterizedTest
    @ValueSource(ints = {1, 2, 50, 51, 1000})
    void everyScanCounts(int scans) {
        assertThat(jpeg(TestPhotos.manyScans(scans)).orElseThrow().scans()).isEqualTo(scans);
    }

    @Test
    void theSmallPictureInTheHeaderAndWhatFollowsThePictureDoNotCount() {
        byte[] photo = TestPhotos.jpeg(TestPhotos.noise(120, 80, BufferedImage.TYPE_INT_RGB), true);
        int scans = jpeg(photo).orElseThrow().scans();
        assertThat(scans).isEqualTo(passes(photo)).isEqualTo(10);
        byte[] small = TestPhotos.jpeg(TestPhotos.noise(40, 30, BufferedImage.TYPE_INT_RGB), true);
        byte[] with = TestPhotos.withSegments(photo, TestPhotos.segment(0xE1, small));
        assertThat(jpeg(join(with, small))).contains(new ImageHeader(120, 80, 120 * 80 * 3 / 2, scans));
    }

    /** An end mark inside a segment between two scans is not the end: the decoder jumps over the segment and goes on. */
    @Test
    void scansCannotHideBehindAnEndMark() {
        byte[] b = TestPhotos.tinyJpeg(0xC2, 64, 64, new int[] {0x11}, 1);
        byte[] scan = TestPhotos.segment(0xDA, new byte[] {1, 1, 0, 0, 0, 0});
        byte[] end = {(byte) 0xFF, (byte) 0xD9};
        byte[] start = Arrays.copyOf(b, b.length - 2);
        byte[] hidden = join(start, TestPhotos.segment(0xE5, end), scan, new byte[] {(byte) 0xFF, (byte) 0xD3, 5, (byte) 0xFF, 0, (byte) 0xFF}, scan, end);
        assertThat(jpeg(hidden).orElseThrow().scans()).isEqualTo(3).isEqualTo(passes(hidden));
    }

    /** The JDK goes on behind a reserved mark; read as a segment, its "length" would hide the scans that follow. */
    @ParameterizedTest
    @ValueSource(ints = {0x01, 0x02, 0xBF, 0xC0, 0xC3, 0xC8, 0xD8, 0xDE, 0xF0, 0xFD})
    void marksThatNoPictureHasAreRefused(int mark) {
        byte[] b = TestPhotos.manyScans(2);
        byte[] odd = join(Arrays.copyOf(b, b.length - 2), new byte[] {(byte) 0xFF, (byte) mark, 0x7F, 0x7F}, TestPhotos.segment(0xDA, new byte[] {1, 1, 0, 0, 0, 0}),
                new byte[] {(byte) 0xFF, (byte) 0xD9});
        assertThat(jpeg(odd)).isEmpty();
    }

    // ---- a header that the decoder would read differently

    /**
     * A mark without content (here TEM) before "FF C2": the segment reader takes FF C2 for a length and jumps over the real frame, to a
     * harmless one that the attacker put behind it. The decoder reads the first frame. Such a header is refused.
     */
    @Test
    void aFrameHiddenBehindAMarkWithoutContentIsRefused() {
        byte[] big = TestPhotos.tinyJpeg(0xC2, 7071, 7071, new int[] {0x11, 0x11, 0x11}, 1);
        byte[] harmless = TestPhotos.tinyJpeg(0xC2, 10, 10, new int[] {0x11}, 1);
        byte[] filler = new byte[0xFFC2 - 2 - (big.length - 2)];
        for (byte[] mark : new byte[][] {TEM, {(byte) 0xFF, (byte) 0xD0}, {(byte) 0xFF, (byte) 0xD8}, {(byte) 0xFF, (byte) 0xD9}}) {
            // SOI, the mark, the real picture without its SOI (its first bytes are read as a length), filler, a harmless picture
            byte[] frameFirst = join(Arrays.copyOf(big, 2), mark, TestPhotos.segment(0xC2, TestPhotos.frameHeader(7071, 7071, 0x11, 0x11, 0x11)),
                    Arrays.copyOfRange(big, 2, big.length), filler, Arrays.copyOfRange(harmless, 2, harmless.length));
            assertThat(jpeg(frameFirst)).isEmpty();
        }
    }

    @Test
    void oddFrameHeadersAreRefused() {
        byte[] good = TestPhotos.tinyJpeg(0xC0, 10, 10, new int[] {0x11, 0x11, 0x11}, 1);
        assertThat(jpeg(good)).isPresent();
        int frame = JpegSegments.of(good).stream().filter(s -> s.marker() == 0xC0).findFirst().orElseThrow().from();
        // height 0, width 0, two and four components, sampling factors 0 and 5
        int[][] changes = {{2, 0}, {4, 0}, {5, 2}, {5, 4}, {7, 0x01}, {7, 0x10}, {10, 0x51}, {13, 0x15}};
        for (int[] c : changes) {
            byte[] odd = good.clone();
            odd[frame + c[0]] = (byte) c[1];
            assertThat(jpeg(odd)).as("byte %d = %d", c[0], c[1]).isEmpty();
        }
        // two frames; no frame; a frame that the JDK does not know (lossless)
        assertThat(jpeg(TestPhotos.withSegments(good, TestPhotos.segment(0xC0, TestPhotos.frameHeader(5, 5, 0x11))))).isEmpty();
        assertThat(jpeg(TestPhotos.tinyJpeg(0xEF, 10, 10, new int[] {0x11}, 1))).isEmpty();
        assertThat(jpeg(TestPhotos.tinyJpeg(0xC3, 10, 10, new int[] {0x11}, 1))).isEmpty();
        assertThat(ImageHeader.of(good, FileKind.PDF)).isEmpty();
    }

    @Test
    void cutOffFilesNeverFail() {
        for (byte[] whole : new byte[][] {TestPhotos.phoneJpeg(TestPhotos.picture(30, 20, BufferedImage.TYPE_INT_RGB), 6), TestPhotos.manyScans(3), TestPhotos.png(30, 20)}) {
            for (int length = 0; length <= whole.length; length++) {
                byte[] part = Arrays.copyOf(whole, length);
                ImageHeader.of(part, FileKind.JPEG);
                ImageHeader.of(part, FileKind.PNG);
            }
        }
    }

    /**
     * The check against the decoder itself: small pictures with random damage, extra marks and pieces of one another. Whenever the JDK
     * reads one, its size is the size that was checked and it makes no more passes than were counted.
     */
    @Test
    void theDecoderNeverSeesMoreThanTheHeaderSaid() {
        Random random = new Random(56);
        byte[][] sources = {TestPhotos.tinyJpeg(0xC2, 40, 30, new int[] {0x22, 0x11, 0x11}, 4), TestPhotos.tinyJpeg(0xC0, 24, 50, new int[] {0x11}, 1),
                TestPhotos.jpeg(TestPhotos.noise(16, 16, BufferedImage.TYPE_INT_RGB), true)};
        int[] marks = {0x00, 0x01, 0xC0, 0xC2, 0xC4, 0xD0, 0xD7, 0xD8, 0xD9, 0xDA, 0xDC, 0xDD, 0xE0, 0xE2, 0xFD, 0xFE, 0xFF};
        int read = 0;
        for (int round = 0; round < 6000; round++) {
            byte[] b = sources[random.nextInt(sources.length)].clone();
            for (int changes = random.nextInt(3); changes >= 0; changes--) {
                int at = 2 + random.nextInt(b.length - 2);
                byte[] piece = switch (random.nextInt(4)) {
                    case 0 -> new byte[] {(byte) 0xFF, (byte) marks[random.nextInt(marks.length)]};
                    case 1 -> TestPhotos.segment(marks[random.nextInt(marks.length)], new byte[] {(byte) 0xFF, (byte) marks[random.nextInt(marks.length)], 1, 0});
                    case 2 -> TestPhotos.segment(0xDA, new byte[] {1, 1, 0, 0, 0, 0});
                    default -> new byte[] {(byte) random.nextInt(256)};
                };
                b = join(Arrays.copyOf(b, at), piece, Arrays.copyOfRange(b, at, b.length));
            }
            Optional<ImageHeader> header = jpeg(b);
            if (header.isPresent() && header.get().samples() <= 1_000_000 && header.get().scans() < 100) {
                int passes = passes(b, header.get());
                read += passes > 0 ? 1 : 0;
                assertThat(passes).as("passes of round " + round).isLessThanOrEqualTo(header.get().scans());
            }
        }
        assertThat(read).as("pictures that the decoder did read").isGreaterThan(500);
    }

    private static int passes(byte[] jpeg) {
        return passes(jpeg, jpeg(jpeg).orElseThrow());
    }

    /** How many passes the JDK made before it finished or gave up. */
    private static int passes(byte[] jpeg, ImageHeader header) {
        AtomicInteger passes = new AtomicInteger();
        ImageReader reader = ImageIO.getImageReadersByFormatName("jpeg").next();
        reader.addIIOReadUpdateListener(new IIOReadUpdateListener() {
            @Override
            public void passStarted(ImageReader s, BufferedImage i, int pass, int min, int max, int x, int y, int px, int py, int[] bands) {
                passes.incrementAndGet();
            }

            @Override
            public void imageUpdate(ImageReader s, BufferedImage i, int x, int y, int w, int h, int px, int py, int[] bands) {}

            @Override
            public void passComplete(ImageReader s, BufferedImage i) {}

            @Override
            public void thumbnailPassStarted(ImageReader s, BufferedImage i, int pass, int min, int max, int x, int y, int px, int py, int[] bands) {}

            @Override
            public void thumbnailUpdate(ImageReader s, BufferedImage i, int x, int y, int w, int h, int px, int py, int[] bands) {}

            @Override
            public void thumbnailPassComplete(ImageReader s, BufferedImage i) {}
        });
        try {
            reader.setInput(new MemoryCacheImageInputStream(new ByteArrayInputStream(jpeg)), true, true);
            int width = reader.getWidth(0);
            int height = reader.getHeight(0);
            assertThat(new int[] {width, height}).containsExactly(header.width(), header.height());
            reader.read(0);
        } catch (java.io.IOException | RuntimeException unreadable) {
            // the decoder refused it: also fine
        } finally {
            reader.dispose();
        }
        return passes.get();
    }

    private static byte[] join(byte[]... parts) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        for (byte[] p : parts) {
            out.writeBytes(p);
        }
        return out.toByteArray();
    }

    @Test
    void anotherFormatHasNoHeader() {
        assertThat(jpeg("no picture".getBytes(StandardCharsets.US_ASCII))).isEmpty();
        assertThat(jpeg(TestPhotos.png(5, 5))).isEmpty();
        assertThat(ImageHeader.of(TestPhotos.jpeg(5, 5), FileKind.PNG)).isEmpty();
    }
}
