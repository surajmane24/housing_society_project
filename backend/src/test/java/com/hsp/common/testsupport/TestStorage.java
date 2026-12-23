package com.hsp.common.testsupport;

import java.net.URI;
import java.time.Duration;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.wait.strategy.Wait;
import org.testcontainers.images.builder.Transferable;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.http.urlconnection.UrlConnectionHttpClient;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;

/**
 * TEST ONLY. The S3 server of the tests (ADR-017 rule 11): one SeaweedFS container per test run, on a free port, with its own keys and its
 * own bucket, started like the {@code s3} service of {@code compose.yaml}. Never the server on port 9000 (design 9.4, trap 11).
 */
public final class TestStorage {

    public static final String BUCKET = "hsp-test";
    public static final String REGION = "us-east-1";
    /** LOCAL ONLY, test containers. */
    public static final String ACCESS_KEY = "test_access";
    public static final String SECRET_KEY = "test_secret_of_this_run";

    private static final String KEYS = """
            {"identities":[{"name":"test","credentials":[{"accessKey":"%s","secretKey":"%s"}],"actions":["Admin","Read","Write","List","Tagging"]}]}
            """.formatted(ACCESS_KEY, SECRET_KEY);

    /** Started when the first test asks for it; removed by Ryuk at JVM exit. */
    private static final class Holder {

        static final GenericContainer<?> CONTAINER = new GenericContainer<>(TestImages.S3)
                .withCommand("server", "-dir=/data", "-ip.bind=0.0.0.0", "-s3", "-s3.config=/etc/seaweedfs/s3.json")
                .withCopyToContainer(Transferable.of(KEYS), "/etc/seaweedfs/s3.json")
                .withExposedPorts(8333)
                // an unsigned request is refused as soon as the S3 port works
                .waitingFor(Wait.forHttp("/").forPort(8333).forStatusCode(403).withStartupTimeout(Duration.ofSeconds(90)));
        static final S3Client CLIENT;

        static {
            CONTAINER.start();
            CLIENT = S3Client.builder().endpointOverride(URI.create(endpoint(CONTAINER))).region(Region.of(REGION)).forcePathStyle(true)
                    .credentialsProvider(StaticCredentialsProvider.create(AwsBasicCredentials.create(ACCESS_KEY, SECRET_KEY)))
                    .httpClientBuilder(UrlConnectionHttpClient.builder()).build();
            // the strict profiles never make their bucket, so it exists before any application starts
            CLIENT.createBucket(r -> r.bucket(BUCKET));
        }
    }

    private TestStorage() {}

    private static String endpoint(GenericContainer<?> c) {
        return "http://127.0.0.1:" + c.getMappedPort(8333);
    }

    public static String endpoint() {
        return endpoint(Holder.CONTAINER);
    }

    /** Looks into the storage past the application: what is really there. */
    public static S3Client client() {
        return Holder.CLIENT;
    }

    /** Every object key of the bucket under this prefix. */
    public static java.util.List<String> keys(String prefix) {
        return client().listObjectsV2Paginator(r -> r.bucket(BUCKET).prefix(prefix)).contents().stream().map(software.amazon.awssdk.services.s3.model.S3Object::key).toList();
    }

    static void register(DynamicPropertyRegistry registry) {
        registry.add("hsp.storage.endpoint", TestStorage::endpoint);
        registry.add("hsp.storage.region", () -> REGION);
        registry.add("hsp.storage.bucket", () -> BUCKET);
        registry.add("hsp.storage.access-key", () -> ACCESS_KEY);
        registry.add("hsp.storage.secret-key", () -> SECRET_KEY);
        // also with the prod profile: tests call FilePurgeJob.runOnce() themselves
        registry.add("hsp.storage.purge-enabled", () -> "false");
    }
}
