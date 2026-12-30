package com.hsp.common.storage.internal;

import com.hsp.common.config.StartupSettingsGuard;
import com.hsp.common.storage.FileScanner;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;
import software.amazon.awssdk.awscore.exception.AwsServiceException;
import software.amazon.awssdk.core.exception.SdkException;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.BucketVersioningStatus;

/**
 * Asks the storage at every start whether the settings are right (F-007 design 5.1.7, AC-9.8). Staging and production: the bucket must be
 * there and usable with our keys, refuse a request without keys, and keep no old versions (they would outlive a delete); anything else
 * stops the start. A storage that does not answer at all is an ERROR line and the server starts: bills and payments must not go down with
 * the storage. Local, test, dev: the bucket is made when {@code create-bucket} is on, and every problem is only a WARN line. Not for the
 * operator commands ({@code hsp.command}): they store no file and end by themselves.
 *
 * <p>It also asks the virus check of PDFs once (B-065). A scan service that is away is one WARN line and the server starts (design E-3).
 */
@Component
public class StorageStartupCheck {

    private static final Logger log = LoggerFactory.getLogger(StorageStartupCheck.class);

    private final StorageProperties properties;
    private final boolean strict;
    private final boolean command;
    private final FileScanner scanner;

    public StorageStartupCheck(StorageProperties properties, Environment environment, FileScanner scanner) {
        this.scanner = scanner;
        this.properties = properties;
        this.strict = StartupSettingsGuard.isStrict(environment);
        this.command = environment.getProperty("hsp.command") != null;
    }

    @EventListener(ApplicationReadyEvent.class)
    public void onReady() {
        if (!command) {
            check();
            checkScanner();
        }
    }

    void checkScanner() {
        if (properties.scan().mode() == StorageProperties.ScanMode.STUB) {
            log.info("Virus check: a stand-in that knows only the standard test file (hsp.storage.scan.mode: stub)");
        } else if (scanner.answers()) {
            log.info("Virus check: the scan service answers");
        } else {
            log.warn("Virus check: the scan service does not answer (HSP_SCAN_HOST); the server runs, but no PDF is accepted until it is back");
        }
    }

    /** @throws IllegalStateException in strict profiles when the storage answers and is not set up right */
    void check() {
        if (!properties.isComplete()) {
            log.warn("File storage: not set up (S3_ENDPOINT, S3_REGION, S3_BUCKET, S3_ACCESS_KEY, S3_SECRET_KEY); files cannot be saved or shown");
            return;
        }
        Optional<String> problem;
        try {
            problem = strict ? strictProblem() : prepare();
        } catch (AwsServiceException e) {
            // 5xx: the server is there but has a problem of its own; anything else is our setting
            if (e.statusCode() >= 500) {
                notReachable("answered " + e.statusCode());
                return;
            }
            problem = Optional.of("answered " + e.statusCode() + " " + S3ObjectStore.codeOf(e));
        } catch (SdkException e) {
            notReachable(e.getClass().getSimpleName());
            return;
        }
        if (problem.isEmpty()) {
            log.info("File storage: bucket {} is ready", properties.bucket());
        } else if (strict) {
            throw new IllegalStateException("The server does not start because of its file storage (S3_BUCKET): " + problem.get()
                    + ". See README, \"File storage\".");
        } else {
            log.warn("File storage: {}", problem.get());
        }
    }

    private void notReachable(String why) {
        if (strict) {
            log.error("File storage: it cannot be reached ({}); the server runs, but files cannot be saved or shown until it is back", why);
        } else {
            log.warn("File storage: it cannot be reached ({}); files cannot be saved or shown. Start it with \"pnpm infra:up\"", why);
        }
    }

    private Optional<String> prepare() {
        try (S3Client s3 = StorageConfig.signed(properties)) {
            if (statusOfHead(s3) == 404 && properties.createBucket()) {
                s3.createBucket(r -> r.bucket(properties.bucket()));
            }
            int status = statusOfHead(s3);
            return status == 200 ? Optional.empty() : Optional.of("the bucket " + properties.bucket() + " cannot be used (" + status + ")");
        }
    }

    private Optional<String> strictProblem() {
        try (S3Client s3 = StorageConfig.signed(properties)) {
            int status = statusOfHead(s3);
            if (status == 404) {
                return Optional.of("the bucket does not exist (the server never makes it here)");
            }
            if (status != 200) {
                return Optional.of("the bucket cannot be used with S3_ACCESS_KEY and S3_SECRET_KEY (" + status + ")");
            }
            if (aStrangerCanList()) {
                return Optional.of("the bucket is public; a request without keys must be refused");
            }
            return versioningProblem(s3);
        }
    }

    /** 200, or the refusal of the server; 5xx is thrown on. */
    private int statusOfHead(S3Client s3) {
        try {
            s3.headBucket(r -> r.bucket(properties.bucket()));
            return 200;
        } catch (AwsServiceException e) {
            if (e.statusCode() >= 500) {
                throw e;
            }
            return e.statusCode();
        }
    }

    private boolean aStrangerCanList() {
        try (S3Client nobody = StorageConfig.unsigned(properties)) {
            nobody.listObjectsV2(r -> r.bucket(properties.bucket()).maxKeys(1));
            return true;
        } catch (AwsServiceException e) {
            if (e.statusCode() >= 500) {
                throw e;
            }
            return false;
        }
    }

    private Optional<String> versioningProblem(S3Client s3) {
        BucketVersioningStatus versioning;
        try {
            versioning = s3.getBucketVersioning(r -> r.bucket(properties.bucket())).status();
        } catch (AwsServiceException e) {
            if (e.statusCode() == 501) {
                return Optional.empty(); // a server that does not know versioning keeps no versions
            }
            if (e.statusCode() >= 500) {
                throw e;
            }
            return Optional.of("its versioning cannot be read (" + e.statusCode() + "; the keys need the right s3:GetBucketVersioning)");
        }
        return versioning == null ? Optional.empty()
                : Optional.of("the bucket keeps old versions (versioning " + versioning + "), so a deleted file would not be gone; use a bucket without versioning");
    }
}
