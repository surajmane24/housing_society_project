package com.hsp.common.storage.internal;

import com.hsp.common.error.ErrorCode;
import com.hsp.common.error.HspException;
import com.hsp.common.storage.FileKind;
import com.hsp.common.storage.FilePolicy;
import com.hsp.common.storage.FileRefusal;
import com.hsp.common.storage.FileRefusal.Reason;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.AffineTransform;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.time.Duration;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;
import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageReadParam;
import javax.imageio.ImageReader;
import javax.imageio.ImageWriteParam;
import javax.imageio.ImageWriter;
import javax.imageio.event.IIOReadProgressListener;
import javax.imageio.event.IIOReadUpdateListener;
import javax.imageio.stream.MemoryCacheImageInputStream;
import javax.imageio.stream.MemoryCacheImageOutputStream;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

/**
 * Makes a new picture out of a stranger's picture (AC-2.4, F-007 design 5.1.3, ADR-017 rule 6): only the pixels survive, upright and at most
 * {@code maxSide} long, so no place, camera, time, comment or hidden small picture is stored. With the JDK only.
 *
 * <p>Order matters: the size comes from the header before a single pixel is decoded, and a large picture is decoded with gaps, so at most
 * {@code (2 x maxSide)²} pixels (16 million for 2,000) are ever in memory. The reader is chosen by the kind that {@link FileSniffer}
 * recognised: {@code ImageIO.read} would also accept GIF, BMP and TIFF (trap 3). Never called inside a database transaction.
 *
 * <p>Three limits protect the server and are the same for every feature (B-056, F-008 design 5.2, ADR-017 amendment A): {@link #MAX_SAMPLES}
 * and {@link #MAX_SCANS}, both read by {@link ImageHeader} before a decoder is called, and {@link #DECODE_LIMIT}. Every pass of a progressive
 * JPEG is decoded: the JDK reader cannot skip to the last one ({@code setSourceProgressivePasses(last, 1)} gives the blurred first pass).
 */
@Component
public class ImageCleaner {

    /** @param kind may differ from what was sent: a PNG that would be too large is stored as JPEG */
    record Cleaned(FileKind kind, byte[] bytes, int width, int height) {}

    /** No side longer than this, whatever the number of pixels (also the CHECK of {@code stored_file}). */
    static final int MAX_SOURCE_SIDE = 20_000;
    /** The decoder keeps 2 bytes outside the heap for each sample of a JPEG with several scans; a 50-megapixel 4:2:0 photo has 75 million. */
    static final long MAX_SAMPLES = 75_000_000;
    /** The whole picture is drawn once for each scan; a usual progressive JPEG has 10. */
    static final int MAX_SCANS = 50;
    static final Duration DECODE_LIMIT = Duration.ofSeconds(6);
    private static final float JPEG_QUALITY = 0.85f;
    private static final long WAIT_SECONDS = 5;

    static {
        ImageIO.setUseCache(false); // no temporary file of a private picture on the disk of the server
    }

    /**
     * Only a few pictures are worked on at the same time: the heaviest one that {@link #MAX_SAMPLES} allows takes about 145 MB outside the
     * heap, the default of two about 290 MB (measured, ADR-017 amendment A). With MALLOC_ARENA_MAX=2 the server then needs heap + 1,200 MB
     * (README "File storage").
     */
    private final Semaphore places;
    private final Duration decodeLimit;

    @Autowired
    public ImageCleaner(StorageProperties properties) {
        this(properties, DECODE_LIMIT);
    }

    /** For tests: another time limit. */
    ImageCleaner(StorageProperties properties, Duration decodeLimit) {
        this.decodeLimit = decodeLimit;
        this.places = new Semaphore(properties.image().maxConcurrent(), true);
    }

    /** @throws FileRefusal {@code UNREADABLE} or {@code TOO_MANY_PIXELS}; 503 when every place is taken for 5 seconds */
    Cleaned clean(byte[] sent, FileKind kind, FilePolicy policy) {
        if (!takePlace()) {
            throw new HspException(ErrorCode.FILE_STORAGE_UNAVAILABLE, "Too many pictures are being worked on");
        }
        try {
            return work(sent, kind, policy);
        } catch (HspException e) {
            throw e;
        } catch (Exception | OutOfMemoryError e) {
            throw new FileRefusal(Reason.UNREADABLE);
        } finally {
            places.release();
        }
    }

    private boolean takePlace() {
        try {
            return places.tryAcquire(WAIT_SECONDS, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return false;
        }
    }

    private Cleaned work(byte[] sent, FileKind kind, FilePolicy policy) throws IOException {
        BufferedImage decoded = decode(sent, kind, policy);
        int orientation = kind == FileKind.JPEG ? ExifOrientation.of(sent) : ExifOrientation.UPRIGHT;
        boolean transparent = kind == FileKind.PNG && decoded.getColorModel().hasAlpha();
        BufferedImage picture = draw(decoded, orientation, policy.maxSide(), transparent);
        FileKind stored = kind;
        byte[] bytes = write(picture, kind);
        if (kind == FileKind.PNG && bytes.length > policy.maxBytes() && policy.kinds().contains(FileKind.JPEG)) {
            stored = FileKind.JPEG;
            bytes = write(transparent ? draw(picture, ExifOrientation.UPRIGHT, policy.maxSide(), false) : picture, stored);
        }
        return new Cleaned(stored, bytes, picture.getWidth(), picture.getHeight());
    }

    private BufferedImage decode(byte[] sent, FileKind kind, FilePolicy policy) throws IOException {
        ImageHeader header = ImageHeader.of(sent, kind).orElseThrow(() -> new FileRefusal(Reason.UNREADABLE));
        long pixels = (long) header.width() * header.height();
        if (header.width() > MAX_SOURCE_SIDE || header.height() > MAX_SOURCE_SIDE || pixels > policy.maxPixels() || header.samples() > MAX_SAMPLES) {
            throw new FileRefusal(Reason.TOO_MANY_PIXELS);
        }
        if (header.scans() > MAX_SCANS || kind == FileKind.JPEG && !JpegSegments.isComplete(sent)) {
            throw new FileRefusal(Reason.UNREADABLE);
        }
        ImageReader reader = ImageIO.getImageReadersByFormatName(kind == FileKind.JPEG ? "jpeg" : "png").next();
        try (MemoryCacheImageInputStream in = new MemoryCacheImageInputStream(new ByteArrayInputStream(sent))) {
            reader.setInput(in, true, true); // forward only, and the metadata is not even parsed
            if (reader.getWidth(0) != header.width() || reader.getHeight(0) != header.height()) {
                throw new FileRefusal(Reason.UNREADABLE); // the decoder sees another picture than the one that was checked
            }
            ImageReadParam param = reader.getDefaultReadParam();
            int step = step(pixels, policy.maxSide());
            param.setSourceSubsampling(step, step, 0, 0);
            TimeLimit limit = new TimeLimit(System.nanoTime() + decodeLimit.toNanos());
            reader.addIIOReadProgressListener(limit);
            reader.addIIOReadUpdateListener(limit);
            BufferedImage picture = reader.read(0, param);
            if (limit.reached) {
                throw new FileRefusal(Reason.TOOK_TOO_LONG); // read() returned a half picture and said nothing
            }
            return picture;
        } finally {
            reader.dispose();
        }
    }

    /**
     * Ends a decode that takes too long. The JDK reader is locked to its thread, so only its own calls can stop it: the progress inside a
     * pass, and the start of every pass, because the JDK reports no progress any more after about 15 passes.
     */
    private static final class TimeLimit implements IIOReadProgressListener, IIOReadUpdateListener {

        private final long deadline;
        private boolean reached;

        TimeLimit(long deadline) {
            this.deadline = deadline;
        }

        @Override
        public void imageProgress(ImageReader source, float percentageDone) {
            check(source);
        }

        @Override
        public void passStarted(ImageReader source, BufferedImage image, int pass, int minPass, int maxPass, int minX, int minY, int periodX,
                int periodY, int[] bands) {
            check(source);
        }

        private void check(ImageReader source) {
            if (System.nanoTime() - deadline > 0) {
                reached = true;
                source.abort();
            }
        }

        @Override
        public void readAborted(ImageReader source) {
            reached = true;
        }

        @Override
        public void sequenceStarted(ImageReader source, int minIndex) {}

        @Override
        public void sequenceComplete(ImageReader source) {}

        @Override
        public void imageStarted(ImageReader source, int imageIndex) {}

        @Override
        public void imageComplete(ImageReader source) {}

        @Override
        public void thumbnailStarted(ImageReader source, int imageIndex, int thumbnailIndex) {}

        @Override
        public void thumbnailProgress(ImageReader source, float percentageDone) {}

        @Override
        public void thumbnailComplete(ImageReader source) {}

        @Override
        public void imageUpdate(ImageReader source, BufferedImage image, int minX, int minY, int width, int height, int periodX, int periodY, int[] bands) {}

        @Override
        public void passComplete(ImageReader source, BufferedImage image) {}

        @Override
        public void thumbnailPassStarted(ImageReader source, BufferedImage image, int pass, int minPass, int maxPass, int minX, int minY, int periodX,
                int periodY, int[] bands) {}

        @Override
        public void thumbnailUpdate(ImageReader source, BufferedImage image, int minX, int minY, int width, int height, int periodX, int periodY,
                int[] bands) {}

        @Override
        public void thumbnailPassComplete(ImageReader source, BufferedImage image) {}
    }

    /**
     * Every how many pixels one is decoded: the smallest step that keeps at most {@code (2 x maxSide)²} pixels. What is left is always at
     * least as long as {@code maxSide}, so nothing is lost for the stored picture; a usual 12-megapixel photo is decoded completely.
     */
    static int step(long pixels, int maxSide) {
        long most = 4L * maxSide * maxSide;
        int step = 1;
        while (pixels > most * step * step) {
            step++;
        }
        return step;
    }

    private static BufferedImage draw(BufferedImage source, int orientation, int maxSide, boolean transparent) {
        int w = source.getWidth();
        int h = source.getHeight();
        boolean turned = orientation >= 5;
        int uprightWidth = turned ? h : w;
        int uprightHeight = turned ? w : h;
        double scale = Math.min(1.0, (double) maxSide / Math.max(w, h));
        int width = Math.max(1, (int) Math.round(uprightWidth * scale));
        int height = Math.max(1, (int) Math.round(uprightHeight * scale));
        AffineTransform transform = AffineTransform.getScaleInstance((double) width / uprightWidth, (double) height / uprightHeight);
        transform.concatenate(upright(orientation, w, h));

        BufferedImage target = new BufferedImage(width, height, transparent ? BufferedImage.TYPE_INT_ARGB : BufferedImage.TYPE_INT_RGB);
        Graphics2D g = target.createGraphics();
        try {
            if (!transparent) {
                g.setColor(Color.WHITE);
                g.fillRect(0, 0, width, height);
            }
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
            g.drawImage(source, transform, null);
        } finally {
            g.dispose();
        }
        return target;
    }

    /** From the picture as it was stored by the camera to the picture as it was seen (Exif 2.3, tag 0x0112). */
    private static AffineTransform upright(int orientation, int w, int h) {
        return switch (orientation) {
            case 2 -> new AffineTransform(-1, 0, 0, 1, w, 0);   // mirrored left to right
            case 3 -> new AffineTransform(-1, 0, 0, -1, w, h);  // upside down
            case 4 -> new AffineTransform(1, 0, 0, -1, 0, h);   // mirrored top to bottom
            case 5 -> new AffineTransform(0, 1, 1, 0, 0, 0);    // rows and columns changed places
            case 6 -> new AffineTransform(0, 1, -1, 0, h, 0);   // needs a quarter turn clockwise
            case 7 -> new AffineTransform(0, -1, -1, 0, h, w);  // changed places along the other diagonal
            case 8 -> new AffineTransform(0, -1, 1, 0, 0, w);   // needs a quarter turn counter-clockwise
            default -> new AffineTransform();
        };
    }

    /** No metadata tree is given, so none is written. */
    private static byte[] write(BufferedImage picture, FileKind kind) throws IOException {
        ImageWriter writer = ImageIO.getImageWritersByFormatName(kind == FileKind.JPEG ? "jpeg" : "png").next();
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (MemoryCacheImageOutputStream out = new MemoryCacheImageOutputStream(bytes)) {
            writer.setOutput(out);
            ImageWriteParam param = writer.getDefaultWriteParam();
            if (kind == FileKind.JPEG) {
                param.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
                param.setCompressionQuality(JPEG_QUALITY);
            }
            writer.write(null, new IIOImage(picture, null, null), param);
        } finally {
            writer.dispose();
        }
        return bytes.toByteArray();
    }
}
