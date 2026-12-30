package com.hsp.common.testsupport;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.Random;
import java.util.zip.CRC32;
import java.util.zip.Deflater;
import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageWriteParam;
import javax.imageio.ImageWriter;
import javax.imageio.stream.MemoryCacheImageOutputStream;

/** TEST ONLY. Pictures and PDFs for file tests, made in memory: nothing personal and no binary files in the repository. */
public final class TestPhotos {

    /** What a phone hides in a photo; none of it may be in a stored picture (AC-2.4). */
    public static final String CAMERA = "SecretCameraModel";
    public static final String COMMENT = "secret comment of the owner";
    public static final String GPS = "18.5204N,73.8567E";

    private TestPhotos() {}

    /** A plain blue picture. */
    public static BufferedImage picture(int width, int height, int type) {
        BufferedImage image = new BufferedImage(width, height, type);
        Graphics2D g = image.createGraphics();
        g.setColor(new Color(40, 90, 160));
        g.fillRect(0, 0, width, height);
        g.dispose();
        return image;
    }

    public static byte[] jpeg(int width, int height) {
        return jpeg(picture(width, height, BufferedImage.TYPE_INT_RGB), false);
    }

    public static byte[] png(int width, int height) {
        return write(picture(width, height, BufferedImage.TYPE_INT_RGB), "png", false);
    }

    public static byte[] png(BufferedImage image) {
        return write(image, "png", false);
    }

    public static byte[] interlacedPng(BufferedImage image) {
        return write(image, "png", true);
    }

    public static byte[] gif(int width, int height) {
        return write(picture(width, height, BufferedImage.TYPE_INT_RGB), "gif", false);
    }

    public static byte[] jpeg(BufferedImage image, boolean progressive) {
        return write(image, "jpeg", progressive);
    }

    /** Random colours: a picture that hardly gets smaller as PNG. */
    public static BufferedImage noise(int width, int height, int type) {
        BufferedImage image = new BufferedImage(width, height, type);
        Random random = new Random(11);
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                image.setRGB(x, y, 0xFF000000 | random.nextInt(0x1000000));
            }
        }
        return image;
    }

    private static byte[] write(BufferedImage image, String format, boolean progressive) {
        ImageWriter writer = ImageIO.getImageWritersByFormatName(format).next();
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (MemoryCacheImageOutputStream out = new MemoryCacheImageOutputStream(bytes)) {
            writer.setOutput(out);
            ImageWriteParam param = writer.getDefaultWriteParam();
            if (progressive) {
                param.setProgressiveMode(ImageWriteParam.MODE_DEFAULT);
            }
            writer.write(null, new IIOImage(image, null, null), param);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        } finally {
            writer.dispose();
        }
        return bytes.toByteArray();
    }

    /** A JPEG as a phone makes it: the orientation, the camera, the place and a comment, all as real segments after the start mark. */
    public static byte[] phoneJpeg(BufferedImage image, int orientation) {
        return withSegments(jpeg(image, false), segment(0xE1, exif(orientation, false)), segment(0xE1, ("http://ns.adobe.com/xap/1.0/\0" + GPS)
                .getBytes(StandardCharsets.US_ASCII)), segment(0xFE, COMMENT.getBytes(StandardCharsets.US_ASCII)));
    }

    public static byte[] withSegments(byte[] jpeg, byte[]... segments) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        out.write(jpeg, 0, 2);
        for (byte[] s : segments) {
            out.writeBytes(s);
        }
        out.write(jpeg, 2, jpeg.length - 2);
        return out.toByteArray();
    }

    public static byte[] segment(int marker, byte[] content) {
        return ByteBuffer.allocate(content.length + 4).put((byte) 0xFF).put((byte) marker).putShort((short) (content.length + 2)).put(content).array();
    }

    /** {@code Exif\0\0} and a small TIFF: camera model (0x0110), orientation (0x0112). */
    public static byte[] exif(int orientation, boolean littleEndian) {
        byte[] camera = (CAMERA + "\0").getBytes(StandardCharsets.US_ASCII);
        ByteBuffer b = ByteBuffer.allocate(6 + 8 + 2 + 24 + 4 + camera.length);
        b.put("Exif\0\0".getBytes(StandardCharsets.US_ASCII));
        b.order(littleEndian ? java.nio.ByteOrder.LITTLE_ENDIAN : java.nio.ByteOrder.BIG_ENDIAN);
        b.put((littleEndian ? "II" : "MM").getBytes(StandardCharsets.US_ASCII)).putShort((short) 42).putInt(8);
        b.putShort((short) 2);
        b.putShort((short) 0x0110).putShort((short) 2).putInt(camera.length).putInt(8 + 2 + 24 + 4);
        b.putShort((short) 0x0112).putShort((short) 3).putInt(1).putShort((short) orientation).putShort((short) 0);
        b.putInt(0).put(camera);
        return b.array();
    }

    /** A PNG with a comment and an Exif chunk before its end. */
    public static byte[] pngWithText(byte[] png) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        int end = png.length - 12; // IEND is always the last 12 bytes
        out.write(png, 0, end);
        out.writeBytes(chunk("tEXt", ("Comment\0" + COMMENT).getBytes(StandardCharsets.US_ASCII)));
        out.writeBytes(chunk("eXIf", (CAMERA + GPS).getBytes(StandardCharsets.US_ASCII)));
        out.write(png, end, 12);
        return out.toByteArray();
    }

    /** A valid grey PNG of any size that is only a few KB long: what a "decompression bomb" looks like. */
    public static byte[] hugePng(int width, int height) {
        Deflater deflater = new Deflater(9);
        ByteArrayOutputStream data = new ByteArrayOutputStream();
        byte[] row = new byte[(width + 7) / 8 + 1];
        byte[] buffer = new byte[64 * 1024];
        for (int y = 0; y < height; y++) {
            deflater.setInput(row);
            while (!deflater.needsInput()) {
                data.write(buffer, 0, deflater.deflate(buffer));
            }
        }
        deflater.finish();
        while (!deflater.finished()) {
            data.write(buffer, 0, deflater.deflate(buffer));
        }
        deflater.end();
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        out.writeBytes(new byte[] {(byte) 0x89, 'P', 'N', 'G', '\r', '\n', 0x1A, '\n'});
        out.writeBytes(chunk("IHDR", ByteBuffer.allocate(13).putInt(width).putInt(height).put((byte) 1).put((byte) 0).put((byte) 0).put((byte) 0).put((byte) 0).array()));
        out.writeBytes(chunk("IDAT", data.toByteArray()));
        out.writeBytes(chunk("IEND", new byte[0]));
        return out.toByteArray();
    }

    /**
     * A real JPEG of any size in a few bytes: the header promises {@code width x height}, the picture data are (almost) missing and the
     * decoder fills in grey. What it costs the server depends on the header alone.
     *
     * @param frame    0xC0 baseline or 0xC2 progressive
     * @param sampling the sampling factors of each colour component, e.g. {@code 0x22, 0x11, 0x11} for 4:2:0
     * @param scans    how often the picture is drawn
     */
    public static byte[] tinyJpeg(int frame, int width, int height, int[] sampling, int scans) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        out.writeBytes(new byte[] {(byte) 0xFF, (byte) 0xD8});
        byte[] quantisation = new byte[65];
        java.util.Arrays.fill(quantisation, (byte) 1);
        quantisation[0] = 0;
        out.writeBytes(segment(0xDB, quantisation));
        out.writeBytes(segment(frame, frameHeader(width, height, sampling)));
        byte[] codes = new byte[18]; // one code of one bit, for the value 0
        codes[1] = 1;
        out.writeBytes(segment(0xC4, codes));
        if (frame != 0xC2) {
            codes[0] = 0x10;
            out.writeBytes(segment(0xC4, codes));
        }
        for (int i = 0; i < scans; i++) {
            ByteBuffer scan = ByteBuffer.allocate(4 + 2 * sampling.length).put((byte) sampling.length);
            for (int c = 1; c <= sampling.length; c++) {
                scan.put((byte) c).put((byte) 0);
            }
            out.writeBytes(segment(0xDA, scan.put((byte) 0).put((byte) (frame == 0xC2 ? 0 : 63)).put((byte) 0).array()));
        }
        out.writeBytes(new byte[] {(byte) 0xFF, (byte) 0xD9});
        return out.toByteArray();
    }

    /** The content of a frame segment with 8 bits a sample. */
    public static byte[] frameHeader(int width, int height, int... sampling) {
        ByteBuffer b = ByteBuffer.allocate(6 + 3 * sampling.length).put((byte) 8).putShort((short) height).putShort((short) width).put((byte) sampling.length);
        for (int c = 1; c <= sampling.length; c++) {
            b.put((byte) c).put((byte) sampling[c - 1]).put((byte) 0);
        }
        return b.array();
    }

    /** F-007/SEC-1, first picture: full colour detail (4:4:4), progressive, about 50 megapixels = 150 million samples, under 200 bytes. */
    public static byte[] fullDetailHuge() {
        return tinyJpeg(0xC2, 7071, 7071, new int[] {0x11, 0x11, 0x11}, 1);
    }

    /** F-007/SEC-1, second picture: grey, about 50 megapixels, 10 bytes for each further pass over the whole picture. */
    public static byte[] manyScans(int scans) {
        return tinyJpeg(0xC2, 7071, 7071, new int[] {0x11}, scans);
    }

    /** A PNG that ends right after its header: enough for every check that must not decode. */
    public static byte[] pngHeader(int width, int height, int bits, int colourType) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        out.writeBytes(new byte[] {(byte) 0x89, 'P', 'N', 'G', '\r', '\n', 0x1A, '\n'});
        out.writeBytes(chunk("IHDR", ByteBuffer.allocate(13).putInt(width).putInt(height).put((byte) bits).put((byte) colourType).put(new byte[3]).array()));
        return out.toByteArray();
    }

    /** A JPEG with full colour detail (4:4:4); the JDK writer alone would halve the two colour components. */
    public static byte[] fullDetail(BufferedImage image, boolean progressive) {
        ImageWriter writer = ImageIO.getImageWritersByFormatName("jpeg").next();
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (MemoryCacheImageOutputStream out = new MemoryCacheImageOutputStream(bytes)) {
            ImageWriteParam param = writer.getDefaultWriteParam();
            if (progressive) {
                param.setProgressiveMode(ImageWriteParam.MODE_DEFAULT);
            }
            var metadata = writer.getDefaultImageMetadata(new javax.imageio.ImageTypeSpecifier(image), param);
            var root = (javax.imageio.metadata.IIOMetadataNode) metadata.getAsTree("javax_imageio_jpeg_image_1.0");
            var components = root.getElementsByTagName("componentSpec");
            for (int i = 0; i < components.getLength(); i++) {
                ((org.w3c.dom.Element) components.item(i)).setAttribute("HsamplingFactor", "1");
                ((org.w3c.dom.Element) components.item(i)).setAttribute("VsamplingFactor", "1");
            }
            metadata.setFromTree("javax_imageio_jpeg_image_1.0", root);
            writer.setOutput(out);
            writer.write(null, new IIOImage(image, null, metadata), param);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        } finally {
            writer.dispose();
        }
        return bytes.toByteArray();
    }

    private static byte[] chunk(String type, byte[] content) {
        byte[] typed = ByteBuffer.allocate(4 + content.length).put(type.getBytes(StandardCharsets.US_ASCII)).put(content).array();
        CRC32 crc = new CRC32();
        crc.update(typed);
        return ByteBuffer.allocate(typed.length + 8).putInt(content.length).put(typed).putInt((int) crc.getValue()).array();
    }

    /**
     * A PDF with the harmless standard test file of virus scanners as an attachment inside. The text is put together here at run time: no file of the repository
     * and no class holds it whole, so nobody's scanner reports them.
     */
    public static byte[] infectedPdf(String text) {
        String test = new StringBuilder("X5O!P%@AP[4\\PZX54(P^)7CC)7}$").append("EICAR-STANDARD-ANTIVIRUS-TEST-FILE!$H+H*").toString();
        return ("%PDF-1.4\n% " + text + "\n1 0 obj\n<< /Type /Catalog /Pages 2 0 R >>\nendobj\n2 0 obj\n<< /Type /Pages /Kids [] /Count 0 >>\nendobj\n3 0 obj\n<< /Type /EmbeddedFile /Length "
                + test.length() + " >>\nstream\n" + test + "\nendstream\nendobj\ntrailer\n<< /Root 1 0 R >>\n%%EOF\n").getBytes(StandardCharsets.US_ASCII);
    }

    /** A PDF as far as HSP looks at one, with the text inside so that two of them differ. */
    public static byte[] pdf(String text) {
        return ("%PDF-1.7\n% " + text + "\n1 0 obj<<>>endobj\ntrailer<<>>\n%%EOF\n").getBytes(StandardCharsets.US_ASCII);
    }
}
