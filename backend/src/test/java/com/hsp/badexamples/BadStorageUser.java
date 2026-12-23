package com.hsp.badexamples;

import com.hsp.common.storage.internal.ObjectStore;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import javax.imageio.ImageIO;
import software.amazon.awssdk.services.s3.S3Client;

/** F-007 (ADR-017): a feature that goes past FileStorageService: S3 itself, the inside of the file store, and a stranger's picture decoded by hand. */
public class BadStorageUser {

    public void s3(S3Client client) {
        client.listBuckets();
    }

    public byte[] internals(ObjectStore store, String key) {
        return store.get(key).orElseThrow();
    }

    public BufferedImage decode(byte[] sent) throws IOException {
        return ImageIO.read(new ByteArrayInputStream(sent));
    }
}
