package com.hsp.common.storage.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;

import com.hsp.common.error.ErrorCode;
import com.hsp.common.error.HspException;
import com.hsp.common.storage.FileKind;
import com.hsp.common.storage.FilePolicy;
import com.hsp.common.storage.FileRefusal;
import com.hsp.common.storage.internal.ImageCleaner.Cleaned;
import com.hsp.common.testsupport.TestPhotos;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

/** AC-2.4, AC-2.2 (F-007 design 5.1.3 and 10.1): what is stored is a new, clean, upright picture. */
class ImageCleanerTest {

    private static final FilePolicy BILLS = policy(5 * 1024 * 1024, 2000);
    private final ImageCleaner cleaner = cleaner(2);

    private static ImageCleaner cleaner(int places) {
        return new ImageCleaner(properties(places));
    }

    private static StorageProperties properties(int places) {
        return new StorageProperties(null, null, null, null, null, null, null, false, null, new StorageProperties.Image(places), null);
    }

    private static FilePolicy policy(int maxBytes, int maxSide) {
        return FilePolicy.of("TEST_FILE").kinds(FileKind.JPEG, FileKind.PNG, FileKind.PDF).maxBytes(maxBytes).maxSide(maxSide).build();
    }

    private static BufferedImage read(byte[] bytes) {
        try {
            return ImageIO.read(new ByteArrayInputStream(bytes));
        } catch (IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
    }

    private static void refused(FileRefusal.Reason reason, org.assertj.core.api.ThrowableAssert.ThrowingCallable call) {
        assertThatThrownBy(call).isInstanceOfSatisfying(FileRefusal.class, e -> {
            assertThat(e.reason()).isEqualTo(reason);
            assertThat(e.code()).isEqualTo(ErrorCode.FILE_REFUSED);
            assertThat(e.properties()).containsEntry("reason", reason.name());
        });
    }

    // ---- nothing of the sent file but its pixels

    @Test
    void aStoredJpegHasOnlyPictureSegments() {
        byte[] sent = TestPhotos.phoneJpeg(TestPhotos.picture(300, 200, BufferedImage.TYPE_INT_RGB), 1);
        assertThat(new String(sent, StandardCharsets.ISO_8859_1)).contains(TestPhotos.CAMERA, TestPhotos.GPS, TestPhotos.COMMENT);

        Cleaned c = cleaner.clean(sent, FileKind.JPEG, BILLS);
        assertThat(c.kind()).isEqualTo(FileKind.JPEG);
        assertThat(c.width()).isEqualTo(300);
        assertThat(c.height()).isEqualTo(200);
        // APP0 (JFIF), quantisation, frame, Huffman tables, scan
        assertThat(JpegSegments.of(c.bytes()).stream().map(JpegSegments.Segment::marker).distinct()).containsExactlyInAnyOrder(0xE0, 0xDB, 0xC0, 0xC4, 0xDA);
        assertThat(new String(c.bytes(), StandardCharsets.ISO_8859_1)).doesNotContain(TestPhotos.CAMERA, TestPhotos.GPS, TestPhotos.COMMENT, "Exif");
    }

    @Test
    void aStoredPngHasOnlyPictureChunks() {
        byte[] sent = TestPhotos.pngWithText(TestPhotos.png(300, 200));
        assertThat(new String(sent, StandardCharsets.ISO_8859_1)).contains(TestPhotos.COMMENT, TestPhotos.GPS);
        Cleaned c = cleaner.clean(sent, FileKind.PNG, BILLS);
        assertThat(c.kind()).isEqualTo(FileKind.PNG);
        assertThat(chunks(c.bytes()).stream().distinct()).containsExactly("IHDR", "IDAT", "IEND");
    }

    private static List<String> chunks(byte[] png) {
        List<String> names = new ArrayList<>();
        ByteBuffer b = ByteBuffer.wrap(png);
        for (int at = 8; at < png.length; at += b.getInt(at) + 12) {
            names.add(new String(png, at + 4, 4, StandardCharsets.US_ASCII));
        }
        return names;
    }

    @Test
    void bytesAfterThePictureAreNotStored() {
        byte[] page = "<script>alert(1)</script>".getBytes(StandardCharsets.US_ASCII);
        byte[] jpeg = TestPhotos.jpeg(50, 50);
        byte[] both = Arrays.copyOf(jpeg, jpeg.length + page.length);
        System.arraycopy(page, 0, both, jpeg.length, page.length);
        assertThat(new String(cleaner.clean(both, FileKind.JPEG, BILLS).bytes(), StandardCharsets.ISO_8859_1)).doesNotContain("script");
    }

    // ---- upright

    /** The upright picture: 60 wide, 40 high, red top left, green top right, blue bottom left, yellow bottom right. */
    private static int colour(int x, int y) {
        return y < 20 ? x < 30 ? 0xFF0000 : 0x00FF00 : x < 30 ? 0x0000FF : 0xFFFF00;
    }

    /**
     * The picture as a camera stores it, by the words of the Exif 2.3 standard (tag 274): "the 0th row is the visual ... and the 0th column is
     * the visual ...". Explicit pixel maps, written without the transforms of the code under test.
     */
    private static BufferedImage asStored(int orientation) {
        boolean turned = orientation >= 5;
        BufferedImage stored = new BufferedImage(turned ? 40 : 60, turned ? 60 : 40, BufferedImage.TYPE_INT_RGB);
        for (int row = 0; row < stored.getHeight(); row++) {
            for (int col = 0; col < stored.getWidth(); col++) {
                int rgb = switch (orientation) {
                    case 1 -> colour(col, row);             // row 0 = top,    column 0 = left
                    case 2 -> colour(59 - col, row);        // row 0 = top,    column 0 = right
                    case 3 -> colour(59 - col, 39 - row);   // row 0 = bottom, column 0 = right
                    case 4 -> colour(col, 39 - row);        // row 0 = bottom, column 0 = left
                    case 5 -> colour(row, col);             // row 0 = left,   column 0 = top
                    case 6 -> colour(59 - row, col);        // row 0 = right,  column 0 = top
                    case 7 -> colour(59 - row, 39 - col);   // row 0 = right,  column 0 = bottom
                    case 8 -> colour(row, 39 - col);        // row 0 = left,   column 0 = bottom
                    default -> throw new IllegalArgumentException();
                };
                stored.setRGB(col, row, rgb);
            }
        }
        return stored;
    }

    @ParameterizedTest
    @ValueSource(ints = {1, 2, 3, 4, 5, 6, 7, 8})
    void everyOrientationBecomesUpright(int orientation) {
        Cleaned c = cleaner.clean(TestPhotos.phoneJpeg(asStored(orientation), orientation), FileKind.JPEG, BILLS);
        BufferedImage upright = read(c.bytes());
        assertThat(upright.getWidth()).isEqualTo(60).isEqualTo(c.width());
        assertThat(upright.getHeight()).isEqualTo(40).isEqualTo(c.height());
        for (int[] at : new int[][] {{8, 8}, {52, 8}, {8, 32}, {52, 32}}) {
            assertNear(upright.getRGB(at[0], at[1]), colour(at[0], at[1]), "orientation " + orientation + " at " + at[0] + "," + at[1]);
        }
    }

    /** Turned and made smaller at the same time. */
    @Test
    void aLargeTurnedPhotoIsUprightAndSmaller() {
        BufferedImage stored = new BufferedImage(1500, 3000, BufferedImage.TYPE_INT_RGB);
        for (int row = 0; row < 3000; row++) {
            for (int col = 0; col < 1500; col++) {
                stored.setRGB(col, row, colour((2999 - row) / 50, col * 40 / 1500)); // orientation 6
            }
        }
        Cleaned c = cleaner.clean(TestPhotos.phoneJpeg(stored, 6), FileKind.JPEG, BILLS);
        assertThat(List.of(c.width(), c.height())).containsExactly(2000, 1000);
        BufferedImage upright = read(c.bytes());
        assertNear(upright.getRGB(100, 100), 0xFF0000, "top left");
        assertNear(upright.getRGB(1900, 100), 0x00FF00, "top right");
        assertNear(upright.getRGB(100, 900), 0x0000FF, "bottom left");
        assertNear(upright.getRGB(1900, 900), 0xFFFF00, "bottom right");
    }

    private static void assertNear(int actual, int expected, String what) {
        for (int shift : new int[] {16, 8, 0}) {
            assertThat(Math.abs((actual >> shift & 0xFF) - (expected >> shift & 0xFF))).as(what + " is %06X", actual & 0xFFFFFF).isLessThan(40);
        }
    }

    // ---- sizes

    @ParameterizedTest
    @CsvSource({"3000,1500,2000,1000", "2000,10,2000,10", "2001,2001,2000,2000", "100,50,100,50", "1,1,1,1", "5000,1,2000,1"})
    void theLongerSideIsAtMostTheLimitAndSmallPicturesStay(int w, int h, int storedW, int storedH) {
        Cleaned c = cleaner.clean(TestPhotos.jpeg(w, h), FileKind.JPEG, BILLS);
        assertThat(List.of(c.width(), c.height())).containsExactly(storedW, storedH);
        assertThat(read(c.bytes()).getWidth()).isEqualTo(storedW);
    }

    /** Never more than (2 x maxSide)² pixels in memory, never fewer than the stored picture needs; a 12-megapixel photo is read completely. */
    @ParameterizedTest
    @CsvSource({"12000000,1", "16000000,1", "16000001,2", "50000000,2", "63984001,2"})
    void howManyPixelsAreDecoded(long pixels, int step) {
        assertThat(ImageCleaner.step(pixels, 2000)).isEqualTo(step);
        assertThat(ImageCleaner.step(1, 1)).isEqualTo(1);
    }

    @Test
    void fiftyMegapixelsAreAcceptedAndOnePixelMoreIsRefusedByTheHeader() {
        Cleaned c = cleaner.clean(TestPhotos.hugePng(10_000, 5_000), FileKind.PNG, BILLS);
        assertThat(List.of(c.width(), c.height())).containsExactly(2000, 1000);
        // 3,561 x 14,041 = 50,000,001
        refused(FileRefusal.Reason.TOO_MANY_PIXELS, () -> cleaner.clean(TestPhotos.hugePng(3_561, 14_041), FileKind.PNG, BILLS));
        refused(FileRefusal.Reason.TOO_MANY_PIXELS, () -> cleaner.clean(TestPhotos.hugePng(20_001, 1), FileKind.PNG, BILLS));
        refused(FileRefusal.Reason.TOO_MANY_PIXELS, () -> cleaner.clean(TestPhotos.hugePng(1, 20_001), FileKind.PNG, BILLS));
    }

    /** The header alone decides: this file has no picture data at all, and would be "cannot be read" if anything were decoded. */
    @Test
    void theHeaderIsEnoughToRefuse() {
        byte[] bomb = Arrays.copyOf(TestPhotos.hugePng(60_000, 60_000 / 60), 60);
        refused(FileRefusal.Reason.TOO_MANY_PIXELS, () -> cleaner.clean(bomb, FileKind.PNG, BILLS));
    }

    // ---- what a picture may cost the server (B-056, F-008 AC-1.1 to AC-1.6)

    /** F-007/SEC-1: 178 bytes that needed 330 MB outside the heap. On Linux (CI) the memory of this process is measured too. */
    @Test
    void fullDetailHuge_refusedBeforeDecoding() throws IOException {
        byte[] sent = TestPhotos.fullDetailHuge();
        assertThat(sent.length).isLessThan(1024);
        long before = freshPeakMegabytes();
        long start = System.nanoTime();
        refused(FileRefusal.Reason.TOO_MANY_PIXELS, () -> cleaner.clean(sent, FileKind.JPEG, BILLS));
        assertThat(Duration.ofNanos(System.nanoTime() - start)).isLessThan(Duration.ofSeconds(1));
        assertThat(peakMegabytes() - before).as("growth of the process in MB").isLessThan(50);
    }

    /** F-007/SEC-1: 10 KB that kept a picture place for 43 seconds. */
    @Test
    void manyScans_refused() {
        byte[] sent = TestPhotos.manyScans(1000);
        assertThat(sent.length).isLessThan(15_000);
        assertTimeoutPreemptively(Duration.ofSeconds(1), () -> refused(FileRefusal.Reason.UNREADABLE, () -> cleaner.clean(sent, FileKind.JPEG, BILLS)));
    }

    /** The largest resident memory since the start of the process or since the last reset; 0 on a system without /proc. */
    private static long peakMegabytes() throws IOException {
        Path status = Path.of("/proc/self/status");
        if (!Files.isReadable(status)) {
            return 0;
        }
        return Files.readAllLines(status).stream().filter(l -> l.startsWith("VmHWM:")).mapToLong(l -> Long.parseLong(l.replaceAll("\\D", "")) / 1024).findFirst().orElseThrow();
    }

    /** Sets the peak back to what is in use now, or a heavier test before this one would hide the growth. */
    private static long freshPeakMegabytes() throws IOException {
        Path reset = Path.of("/proc/self/clear_refs");
        if (Files.isWritable(reset)) {
            Files.writeString(reset, "5");
        }
        return peakMegabytes();
    }

    /** The limits themselves: exactly 75 million samples and 50 scans pass, one more does not. */
    @Test
    void theLimitsAreInclusive() {
        int[] full = {0x11, 0x11, 0x11};
        assertThat(cleaner.clean(TestPhotos.tinyJpeg(0xC0, 5000, 5000, full, 1), FileKind.JPEG, BILLS).width()).isEqualTo(2000);
        refused(FileRefusal.Reason.TOO_MANY_PIXELS, () -> cleaner.clean(TestPhotos.tinyJpeg(0xC0, 5000, 5001, full, 1), FileKind.JPEG, BILLS));
        int[] grey = {0x11};
        assertThat(cleaner.clean(TestPhotos.tinyJpeg(0xC2, 90, 60, grey, 50), FileKind.JPEG, BILLS).width()).isEqualTo(90);
        refused(FileRefusal.Reason.UNREADABLE, () -> cleaner.clean(TestPhotos.tinyJpeg(0xC2, 90, 60, grey, 51), FileKind.JPEG, BILLS));
        // 20 megapixels with transparency = 80 million samples; the decoder is never called
        refused(FileRefusal.Reason.TOO_MANY_PIXELS, () -> cleaner.clean(TestPhotos.pngHeader(5000, 4000, 8, 6), FileKind.PNG, BILLS));
    }

    /** AC-1.5: 50 megapixels as the cameras of phones store them (4:2:0) stay welcome, baseline and progressive, however little is in them. */
    @ParameterizedTest
    @ValueSource(ints = {0xC0, 0xC2})
    void fiftyMegapixelsOfAPhoneAreAccepted(int frame) {
        Cleaned c = cleaner.clean(TestPhotos.tinyJpeg(frame, 8165, 6123, new int[] {0x22, 0x11, 0x11}, 1), FileKind.JPEG, BILLS);
        assertThat(List.of(c.width(), c.height())).containsExactly(2000, 1500);
    }

    /** AC-1.5: 12 megapixels, held upright, with everything a phone hides in it; every detail of every pass arrives. */
    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void aTwelveMegapixelPhonePhotoIsStoredUprightAndSharp(boolean progressive) {
        byte[] sent = TestPhotos.withSegments(TestPhotos.jpeg(stripes(4000, 3000), progressive), TestPhotos.segment(0xE1, TestPhotos.exif(6, false)));
        Cleaned c = cleaner.clean(sent, FileKind.JPEG, BILLS);
        assertThat(List.of(c.width(), c.height())).containsExactly(1500, 2000);
        assertStripes(read(c.bytes()), true);
        assertThat(new String(c.bytes(), StandardCharsets.ISO_8859_1)).doesNotContain(TestPhotos.CAMERA, "Exif");
    }

    /** AC-1.5: a full-colour (4:4:4) photo of ordinary size. */
    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void anOrdinaryFullDetailPhotoIsAccepted(boolean progressive) {
        byte[] sent = TestPhotos.fullDetail(stripes(2000, 1500), progressive);
        assertThat(ImageHeader.of(sent, FileKind.JPEG).orElseThrow().samples()).isEqualTo(9_000_000);
        Cleaned c = cleaner.clean(sent, FileKind.JPEG, BILLS);
        assertThat(List.of(c.width(), c.height())).containsExactly(2000, 1500);
        assertStripes(read(c.bytes()), false);
    }

    /** Black and white stripes of 8 pixels: only the average is in the first pass of a progressive JPEG, the edges are in the later ones. */
    private static BufferedImage stripes(int width, int height) {
        BufferedImage image = TestPhotos.picture(width, height, BufferedImage.TYPE_INT_RGB);
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                image.setRGB(x, y, (x + 4) / 8 % 2 == 0 ? 0xFFFFFF : 0x000000);
            }
        }
        return image;
    }

    private static void assertStripes(BufferedImage stored, boolean turned) {
        int light = 0;
        int dark = 0;
        for (int i = 400; i < 1200; i++) {
            int grey = stored.getRGB(turned ? 700 : i, turned ? i : 700) & 0xFF;
            light += grey > 200 ? 1 : 0;
            dark += grey < 55 ? 1 : 0;
        }
        assertThat(light).as("clearly white").isGreaterThan(200);
        assertThat(dark).as("clearly black").isGreaterThan(200);
    }

    /** What a phone appends after the picture (a short film, a second picture) may look like many scans; it is not part of the picture. */
    @Test
    void aFilmAfterThePictureDoesNotCount() {
        byte[] jpeg = TestPhotos.jpeg(100, 80);
        ByteBuffer both = ByteBuffer.allocate(jpeg.length + 400).put(jpeg);
        for (int i = 0; i < 200; i++) {
            both.put((byte) 0xFF).put((byte) 0xDA);
        }
        assertThat(cleaner.clean(both.array(), FileKind.JPEG, BILLS).width()).isEqualTo(100);
    }

    /** AC-1.3: a decode over the time limit ends, and the half picture that the JDK then returns is refused, never stored. */
    @Test
    void aPictureThatTakesTooLongIsRefused() {
        ImageCleaner hurried = new ImageCleaner(properties(1), Duration.ZERO);
        BufferedImage picture = TestPhotos.picture(800, 600, BufferedImage.TYPE_INT_RGB);
        refused(FileRefusal.Reason.TOOK_TOO_LONG, () -> hurried.clean(TestPhotos.jpeg(picture, false), FileKind.JPEG, BILLS));
        refused(FileRefusal.Reason.TOOK_TOO_LONG, () -> hurried.clean(TestPhotos.jpeg(picture, true), FileKind.JPEG, BILLS));
        refused(FileRefusal.Reason.TOOK_TOO_LONG, () -> hurried.clean(TestPhotos.png(picture), FileKind.PNG, BILLS));
    }

    /** AC-1.3: the heaviest pictures that the header checks let through end within 10 seconds, whatever becomes of them. */
    @ParameterizedTest
    @ValueSource(strings = {"4:2:0, 50 scans", "4:4:4, 50 scans", "16-bit PNG", "interlaced PNG with transparency"})
    void theHeaviestAllowedPicturesEndInTime(String which) {
        byte[] sent = switch (which) {
            case "4:2:0, 50 scans" -> TestPhotos.tinyJpeg(0xC2, 7071, 7071, new int[] {0x22, 0x11, 0x11}, 50);
            case "4:4:4, 50 scans" -> TestPhotos.tinyJpeg(0xC2, 5000, 5000, new int[] {0x11, 0x11, 0x11}, 50);
            case "interlaced PNG with transparency" -> TestPhotos.interlacedPng(TestPhotos.picture(4300, 4300, BufferedImage.TYPE_INT_ARGB));
            default -> TestPhotos.png(TestPhotos.picture(7000, 5300, BufferedImage.TYPE_USHORT_GRAY));
        };
        long start = System.nanoTime();
        try {
            cleaner.clean(sent, FileKind.PNG == FileSniffer.kindOf(sent).orElseThrow() ? FileKind.PNG : FileKind.JPEG, BILLS);
        } catch (FileRefusal e) {
            assertThat(e.reason()).isEqualTo(FileRefusal.Reason.TOOK_TOO_LONG);
        }
        assertThat(Duration.ofNanos(System.nanoTime() - start)).isLessThan(Duration.ofSeconds(10));
    }

    // ---- damaged and foreign content

    @Test
    void aCutOffPictureIsRefused() {
        byte[] jpeg = TestPhotos.jpeg(TestPhotos.noise(200, 200, BufferedImage.TYPE_INT_RGB), false);
        byte[] progressive = TestPhotos.jpeg(TestPhotos.noise(200, 200, BufferedImage.TYPE_INT_RGB), true);
        byte[] png = TestPhotos.png(TestPhotos.noise(200, 200, BufferedImage.TYPE_INT_RGB));
        for (double part : new double[] {0.01, 0.3, 0.7, 0.99}) {
            refused(FileRefusal.Reason.UNREADABLE, () -> cleaner.clean(Arrays.copyOf(jpeg, (int) (jpeg.length * part)), FileKind.JPEG, BILLS));
            refused(FileRefusal.Reason.UNREADABLE, () -> cleaner.clean(Arrays.copyOf(progressive, (int) (progressive.length * part)), FileKind.JPEG, BILLS));
            refused(FileRefusal.Reason.UNREADABLE, () -> cleaner.clean(Arrays.copyOf(png, (int) (png.length * part)), FileKind.PNG, BILLS));
        }
    }

    /** Trap 3: the reader is the one of the recognised kind, so a GIF can not slip in, whatever it was taken for. */
    @Test
    void anotherFormatIsNeverDecoded() {
        refused(FileRefusal.Reason.UNREADABLE, () -> cleaner.clean(TestPhotos.gif(20, 20), FileKind.JPEG, BILLS));
        refused(FileRefusal.Reason.UNREADABLE, () -> cleaner.clean(TestPhotos.gif(20, 20), FileKind.PNG, BILLS));
        refused(FileRefusal.Reason.UNREADABLE, () -> cleaner.clean(TestPhotos.png(20, 20), FileKind.JPEG, BILLS));
    }

    @Test
    void progressiveGreyIndexedAndSixteenBitPicturesWork() {
        assertThat(cleaner.clean(TestPhotos.jpeg(TestPhotos.picture(80, 40, BufferedImage.TYPE_INT_RGB), true), FileKind.JPEG, BILLS).width()).isEqualTo(80);
        assertThat(cleaner.clean(TestPhotos.jpeg(TestPhotos.picture(80, 40, BufferedImage.TYPE_BYTE_GRAY), false), FileKind.JPEG, BILLS).width()).isEqualTo(80);
        for (int type : new int[] {BufferedImage.TYPE_BYTE_INDEXED, BufferedImage.TYPE_BYTE_BINARY, BufferedImage.TYPE_USHORT_GRAY}) {
            assertThat(cleaner.clean(TestPhotos.png(TestPhotos.picture(80, 40, type)), FileKind.PNG, BILLS).width()).isEqualTo(80);
        }
    }

    // ---- PNG

    @Test
    void transparencyStaysInAPng() {
        BufferedImage clear = new BufferedImage(10, 10, BufferedImage.TYPE_INT_ARGB);
        BufferedImage stored = read(cleaner.clean(TestPhotos.png(clear), FileKind.PNG, BILLS).bytes());
        assertThat(stored.getRGB(5, 5) >>> 24).isZero();
    }

    /** A PNG that would be over the limit becomes a JPEG on white; a policy without JPEG gets the PNG, and the caller refuses its size. */
    @Test
    void aPngThatGrowsBecomesAJpegOnWhite() {
        BufferedImage noisy = TestPhotos.noise(300, 300, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < 100; y++) {
            for (int x = 0; x < 300; x++) {
                noisy.setRGB(x, y, 0);
            }
        }
        FilePolicy small = policy(150_000, 2000);
        Cleaned c = cleaner.clean(TestPhotos.png(noisy), FileKind.PNG, small);
        assertThat(c.kind()).isEqualTo(FileKind.JPEG);
        assertThat(c.bytes().length).isLessThanOrEqualTo(small.maxBytes());
        assertThat(FileSniffer.kindOf(c.bytes())).contains(FileKind.JPEG);
        assertNear(read(c.bytes()).getRGB(150, 40), 0xFFFFFF, "where it was transparent");

        FilePolicy pngOnly = FilePolicy.of("TEST_FILE").kinds(FileKind.PNG).maxBytes(150_000).build();
        assertThat(cleaner.clean(TestPhotos.png(noisy), FileKind.PNG, pngOnly).kind()).isEqualTo(FileKind.PNG);
    }

    // ---- places

    /** The one place is taken: the next picture is told "not now" after about 5 seconds, and the place is given back. */
    @Test
    void noPlaceIs503AndAPlaceIsAlwaysGivenBack() throws Exception {
        ImageCleaner one = cleaner(1);
        for (int i = 0; i < 3; i++) {
            refused(FileRefusal.Reason.UNREADABLE, () -> one.clean(new byte[] {1, 2, 3}, FileKind.JPEG, BILLS));
        }
        assertThat(one.clean(TestPhotos.jpeg(5, 5), FileKind.JPEG, BILLS).width()).isEqualTo(5);

        java.lang.reflect.Field field = ImageCleaner.class.getDeclaredField("places");
        field.setAccessible(true);
        java.util.concurrent.Semaphore places = (java.util.concurrent.Semaphore) field.get(one);
        places.acquire();
        assertThatThrownBy(() -> one.clean(TestPhotos.jpeg(5, 5), FileKind.JPEG, BILLS))
                .isInstanceOfSatisfying(HspException.class, e -> assertThat(e.code()).isEqualTo(ErrorCode.FILE_STORAGE_UNAVAILABLE));
        places.release();
        assertThat(one.clean(TestPhotos.jpeg(5, 5), FileKind.JPEG, BILLS).width()).isEqualTo(5);
    }

    @Test
    void manyAtOnceAllFinish() throws Exception {
        byte[] photo = TestPhotos.jpeg(1200, 900);
        CountDownLatch start = new CountDownLatch(1);
        try (ExecutorService pool = Executors.newFixedThreadPool(8)) {
            var results = java.util.stream.IntStream.range(0, 16).mapToObj(i -> pool.submit(() -> {
                start.await();
                return cleaner.clean(photo, FileKind.JPEG, BILLS).width();
            })).toList();
            start.countDown();
            for (var r : results) {
                assertThat(r.get()).isEqualTo(1200);
            }
        }
    }
}
