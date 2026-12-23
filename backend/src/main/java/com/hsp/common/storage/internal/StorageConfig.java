package com.hsp.common.storage.internal;

import java.net.URI;
import java.time.Duration;
import software.amazon.awssdk.auth.credentials.AnonymousCredentialsProvider;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.AwsCredentialsProvider;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.awscore.retry.AwsRetryStrategy;
import software.amazon.awssdk.core.checksums.RequestChecksumCalculation;
import software.amazon.awssdk.core.checksums.ResponseChecksumValidation;
import software.amazon.awssdk.http.urlconnection.UrlConnectionHttpClient;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;

/**
 * Builds the S3 clients (F-007 design 5.1.7): the HTTP client of the JDK, short time limits, two tries, and only the keys of the settings
 * (the default chain of the SDK would pick up keys it finds on the machine).
 */
final class StorageConfig {

    static final Duration CONNECT = Duration.ofSeconds(2);
    static final Duration SOCKET = Duration.ofSeconds(5);
    static final Duration ATTEMPT = Duration.ofSeconds(5);
    /** The longest one call can take, with its second try. */
    static final Duration CALL = Duration.ofSeconds(10);

    private StorageConfig() {}

    static S3Client signed(StorageProperties p) {
        return client(p, StaticCredentialsProvider.create(AwsBasicCredentials.create(p.accessKey(), p.secretKey())));
    }

    /** A client without keys, for the question "can a stranger read the bucket?". */
    static S3Client unsigned(StorageProperties p) {
        return client(p, AnonymousCredentialsProvider.create());
    }

    private static S3Client client(StorageProperties p, AwsCredentialsProvider credentials) {
        return S3Client.builder()
                .endpointOverride(URI.create(p.endpoint()))
                .region(Region.of(p.region()))
                .forcePathStyle(p.pathStyle())
                .credentialsProvider(credentials)
                .httpClientBuilder(UrlConnectionHttpClient.builder().connectionTimeout(CONNECT).socketTimeout(SOCKET))
                // our own SHA-256 on the row is the check of the bytes; not every S3-compatible server knows the newer checksums (trap 10)
                .requestChecksumCalculation(RequestChecksumCalculation.WHEN_REQUIRED)
                .responseChecksumValidation(ResponseChecksumValidation.WHEN_REQUIRED)
                .overrideConfiguration(o -> o.apiCallTimeout(CALL).apiCallAttemptTimeout(ATTEMPT)
                        .retryStrategy(AwsRetryStrategy.standardRetryStrategy().toBuilder().maxAttempts(2).build()))
                .build();
    }
}
