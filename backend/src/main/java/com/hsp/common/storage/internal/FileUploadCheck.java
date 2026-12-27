package com.hsp.common.storage.internal;

import com.hsp.common.storage.FileKind;
import com.hsp.common.storage.FilePolicy;
import com.hsp.common.storage.FileRefusal;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import org.springframework.stereotype.Component;

/** From the sent bytes to the bytes that may be stored: the kind by content, then the cleaning of a picture (design 5.1.1 steps 2 and 3). */
@Component
public class FileUploadCheck {

    /** What is stored; {@code width} and {@code height} are null for a PDF. */
    public record Checked(FileKind kind, byte[] bytes, String sha256, Integer width, Integer height) {}

    private final ImageCleaner images;

    public FileUploadCheck(ImageCleaner images) {
        this.images = images;
    }

    public Checked check(byte[] sent, FilePolicy policy) {
        FileKind kind = FileSniffer.kindOf(sent).filter(policy.kinds()::contains).orElseThrow(() -> new FileRefusal(FileRefusal.Reason.TYPE));
        if (!kind.isPicture()) {
            return new Checked(kind, sent, sha256(sent), null, null);
        }
        ImageCleaner.Cleaned c = images.clean(sent, kind, policy);
        return new Checked(c.kind(), c.bytes(), sha256(c.bytes()), c.width(), c.height());
    }

    /** Only looks at the first bytes. */
    public static boolean isPicture(byte[] sent) {
        return FileSniffer.kindOf(sent).filter(FileKind::isPicture).isPresent();
    }

    public static String sha256(byte[] bytes) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
