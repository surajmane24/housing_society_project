package com.hsp.common.storage.internal;

import java.time.Duration;
import java.util.stream.Stream;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * {@code hsp.storage.*} (F-007 design 5.1.7). {@code StartupSettingsGuard} checks the values for staging and production before the server
 * starts; {@link StorageStartupCheck} asks the storage itself.
 *
 * @param endpoint     address of the S3-compatible server ({@code S3_ENDPOINT})
 * @param region       {@code S3_REGION}
 * @param bucket       the one private bucket of all societies ({@code S3_BUCKET})
 * @param accessKey    {@code S3_ACCESS_KEY}
 * @param secretKey    {@code S3_SECRET_KEY}
 * @param pathStyle    bucket in the path, not in the host name (true)
 * @param keyPrefix    first part of every object key ("files")
 * @param createBucket make the bucket at start when it is missing (local and test only)
 * @param pendingTtl   an unattached upload is abandoned after this time (12 h)
 * @param image        settings of the picture cleaning
 * @param scan         the virus check of PDFs (B-065)
 */
@ConfigurationProperties("hsp.storage")
public record StorageProperties(String endpoint, String region, String bucket, String accessKey, String secretKey, Boolean pathStyle,
        String keyPrefix, boolean createBucket, Duration pendingTtl, Image image, Scan scan) {

    /** @param maxConcurrent pictures decoded at the same time (2) */
    public record Image(Integer maxConcurrent) {
        public Image {
            maxConcurrent = maxConcurrent == null ? 2 : maxConcurrent;
        }
    }

    public enum ScanMode { CLAMAV, STUB }

    /**
     * @param mode {@code clamav} asks the scan service; {@code stub} stands in for it in local, test and dev
     * @param host name of the scan service ({@code HSP_SCAN_HOST}); without it no PDF is accepted
     * @param port 3310
     */
    public record Scan(ScanMode mode, String host, Integer port) {
        public Scan {
            mode = mode == null ? ScanMode.CLAMAV : mode;
            host = host == null ? "" : host.trim();
            port = port == null ? 3310 : port;
        }
    }

    public StorageProperties {
        pathStyle = pathStyle == null || pathStyle;
        keyPrefix = keyPrefix == null || keyPrefix.isBlank() ? "files" : keyPrefix;
        pendingTtl = pendingTtl == null ? Duration.ofHours(12) : pendingTtl;
        image = image == null ? new Image(null) : image;
        scan = scan == null ? new Scan(null, null, null) : scan;
    }

    /** False when a value is missing (possible only outside staging and production): every file call then answers "not available". */
    public boolean isComplete() {
        return Stream.of(endpoint, region, bucket, accessKey, secretKey).noneMatch(v -> v == null || v.isBlank());
    }

    /** Never prints a key. */
    @Override
    public String toString() {
        return "StorageProperties[bucket=" + bucket + ", complete=" + isComplete() + "]";
    }
}
