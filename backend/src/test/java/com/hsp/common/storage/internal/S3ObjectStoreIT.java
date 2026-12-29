package com.hsp.common.storage.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.hsp.common.storage.FilePolicy;
import com.hsp.common.testsupport.AbstractIntegrationTest;
import com.hsp.common.testsupport.TestStorage;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.Instant;
import java.util.Random;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.model.HeadObjectResponse;

/** F-007 T-A2: the S3 client inside the running application, against a real S3 server (SeaweedFS in Testcontainers). AC-2.8, AC-2.10, AC-2.12. */
class S3ObjectStoreIT extends AbstractIntegrationTest {

    /** The bean of the application: made from hsp.storage.* by Spring. */
    @Autowired S3ObjectStore store;

    private static String key() {
        return "files/s3-it/" + UUID.randomUUID();
    }

    private static byte[] random(int size) {
        byte[] b = new byte[size];
        new Random(7).nextBytes(b);
        return b;
    }

    static StorageProperties properties(String endpoint, String bucket, String accessKey, String secretKey) {
        return new StorageProperties(endpoint, TestStorage.REGION, bucket, accessKey, secretKey, true, "files", false, null, null, null);
    }

    @Test
    void whatIsPutComesBackAndADeleteReallyDeletes() {
        String key = key();
        byte[] bytes = random(5 * 1024 * 1024);
        store.put(key, bytes, "image/jpeg");
        assertThat(store.exists(key)).isTrue();
        assertThat(store.get(key)).hasValueSatisfying(b -> assertThat(b).isEqualTo(bytes));
        HeadObjectResponse head = TestStorage.client().headObject(r -> r.bucket(TestStorage.BUCKET).key(key));
        assertThat(head.contentType()).isEqualTo("image/jpeg");

        store.delete(key);
        assertThat(store.exists(key)).isFalse();
        assertThat(store.get(key)).isEmpty();
        var versions = TestStorage.client().listObjectVersions(r -> r.bucket(TestStorage.BUCKET).prefix(key));
        assertThat(versions.versions()).isEmpty();
        assertThat(versions.deleteMarkers()).isEmpty();
        store.delete(key); // a second delete is no error
    }

    /** AC-2.8: the storage answers nobody who does not come through HSP. */
    @Test
    void unsignedRefused() throws Exception {
        String key = key();
        store.put(key, random(10), "application/pdf");
        try (HttpClient http = HttpClient.newHttpClient()) {
            for (String path : new String[] {"/" + TestStorage.BUCKET + "/" + key, "/" + TestStorage.BUCKET + "?list-type=2", "/"}) {
                var answer = http.send(HttpRequest.newBuilder(URI.create(TestStorage.endpoint() + path)).build(), HttpResponse.BodyHandlers.ofString());
                assertThat(answer.statusCode()).as(path).isEqualTo(403);
                // the refusal repeats the address that was asked, but never names an object the stranger did not already name
                assertThat(answer.body()).contains("AccessDenied").doesNotContain("<Contents>");
                assertThat(path.contains(key) || !answer.body().contains(key)).isTrue();
            }
        }
    }

    @Test
    void wrongKeysAndAMissingBucketAreStorageErrorsWithoutDetails() {
        S3ObjectStore wrongSecret = new S3ObjectStore(properties(TestStorage.endpoint(), TestStorage.BUCKET, TestStorage.ACCESS_KEY, "not-the-secret-key"));
        S3ObjectStore noBucket = new S3ObjectStore(properties(TestStorage.endpoint(), "hsp-not-there", TestStorage.ACCESS_KEY, TestStorage.SECRET_KEY));
        String key = key();
        assertThatThrownBy(() -> wrongSecret.put(key, random(10), "image/png")).isInstanceOf(ObjectStoreException.class).hasMessageContaining("403");
        assertThatThrownBy(() -> wrongSecret.exists(key)).isInstanceOf(ObjectStoreException.class).hasMessageContaining("403");
        // a missing bucket is never "the file is not there" (reads) or "the file is gone" (deletes)
        assertThatThrownBy(() -> noBucket.get(key)).isInstanceOf(ObjectStoreException.class).hasMessageContaining("404 NoSuchBucket");
        assertThatThrownBy(() -> noBucket.delete(key)).isInstanceOf(ObjectStoreException.class).hasMessageContaining("404")
                .hasNoCause().satisfies(e -> assertThat(e.getMessage()).doesNotContain(key).doesNotContain("127.0.0.1").doesNotContain("hsp-not-there"));
    }

    /** AC-2.12: a storage that is not there is a quick error, not a page that hangs. */
    @Test
    void aClosedPortIsAnErrorWithin12Seconds() {
        S3ObjectStore closed = new S3ObjectStore(properties("http://127.0.0.1:1", TestStorage.BUCKET, "a", "b"));
        Instant start = Instant.now();
        assertThatThrownBy(() -> closed.get(key())).isInstanceOf(ObjectStoreException.class).hasMessageContaining("does not answer");
        assertThat(Duration.between(start, Instant.now())).isLessThan(Duration.ofSeconds(12));
    }

    /** A server that takes the connection and then says nothing is cut off too. */
    @Test
    void aSilentServerIsAnErrorWithin12Seconds() throws Exception {
        try (java.net.ServerSocket silent = new java.net.ServerSocket(0, 50, java.net.InetAddress.getLoopbackAddress())) {
            S3ObjectStore hanging = new S3ObjectStore(properties("http://127.0.0.1:" + silent.getLocalPort(), TestStorage.BUCKET, "a", "b"));
            Instant start = Instant.now();
            assertThatThrownBy(() -> hanging.put(key(), random(1000), "image/png")).isInstanceOf(ObjectStoreException.class).hasMessageContaining("does not answer");
            assertThat(Duration.between(start, Instant.now())).isLessThan(Duration.ofSeconds(12));
        }
    }

    @Test
    void missingSettingsAreAStorageErrorNotACrash() {
        S3ObjectStore none = new S3ObjectStore(properties("", "", "", ""));
        assertThatThrownBy(() -> none.put(key(), random(1), "image/png")).isInstanceOf(ObjectStoreException.class).hasMessageContaining("not set up");
    }

    /** Somebody put a huge object under one of our keys: it is refused by its size and never read into memory. */
    @Test
    void anObjectOverTheHardLimitIsNotRead() {
        String key = key();
        TestStorage.client().putObject(r -> r.bucket(TestStorage.BUCKET).key(key), RequestBody.fromBytes(new byte[FilePolicy.HARD_MAX_BYTES + 1]));
        assertThatThrownBy(() -> store.get(key)).isInstanceOf(ObjectStoreException.class).hasMessageContaining("larger than any file");
        store.delete(key);
    }
}
