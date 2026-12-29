package com.hsp.common.storage.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.hsp.common.storage.FileScanner;
import com.hsp.common.testsupport.TestStorage;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.mock.env.MockEnvironment;
import software.amazon.awssdk.services.s3.model.BucketVersioningStatus;

/**
 * AC-9.8, AC-2.8, AC-2.10: what the server asks the storage at start, against a real S3 server. The good strict start with the whole
 * application is proved by every test with {@code @ProductionLikeConfig} (prod profile, the bucket of {@link TestStorage}).
 */
@ExtendWith(OutputCaptureExtension.class)
class StorageStartupCheckIT {

    private static final FileScanner NOT_THERE = new ClamAvScanner("", 3310);
    private static final String SECRET = TestStorage.SECRET_KEY;

    private static StorageStartupCheck check(String profile, String endpoint, String bucket, String secret, boolean create) {
        MockEnvironment env = new MockEnvironment();
        env.setActiveProfiles(profile);
        return new StorageStartupCheck(new StorageProperties(endpoint, TestStorage.REGION, bucket, TestStorage.ACCESS_KEY, secret, true, "files", create, null, null, null), env, NOT_THERE);
    }

    private static String newBucket() {
        String name = "hsp-check-" + UUID.randomUUID();
        TestStorage.client().createBucket(r -> r.bucket(name));
        return name;
    }

    private static boolean exists(String bucket) {
        return TestStorage.client().listBuckets().buckets().stream().anyMatch(b -> b.name().equals(bucket));
    }

    @Test
    void aGoodBucketStarts(CapturedOutput out) {
        String bucket = newBucket();
        check("prod", TestStorage.endpoint(), bucket, SECRET, false).check();
        assertThat(out).contains("File storage: bucket " + bucket + " is ready").doesNotContain(SECRET);
    }

    /** In production a missing bucket is a mistake of the settings; it is never made by the server. */
    @Test
    void aMissingBucketStopsAStrictStartAndIsNotMade() {
        String bucket = "hsp-missing-" + UUID.randomUUID();
        assertThatThrownBy(() -> check("prod", TestStorage.endpoint(), bucket, SECRET, true).check()).isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("does not exist").hasMessageContaining("S3_BUCKET");
        assertThat(exists(bucket)).isFalse();
    }

    @Test
    void wrongKeysStopAStrictStartWithoutShowingThem() {
        assertThatThrownBy(() -> check("staging", TestStorage.endpoint(), newBucket(), "a-wrong-secret-key", false).check())
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("S3_SECRET_KEY").hasMessageContaining("403")
                .satisfies(e -> assertThat(e.getMessage()).doesNotContain("a-wrong-secret-key"));
    }

    @Test
    void aPublicBucketStopsAStrictStart() throws Exception {
        String bucket = newBucket();
        TestStorage.client().putBucketPolicy(r -> r.bucket(bucket).policy("""
                {"Version":"2012-10-17","Statement":[{"Effect":"Allow","Principal":"*","Action":["s3:ListBucket","s3:GetObject"],
                "Resource":["arn:aws:s3:::%s","arn:aws:s3:::%s/*"]}]}""".formatted(bucket, bucket)));
        // the server applies a new policy after a moment
        for (int i = 0; i < 50 && passes(bucket); i++) {
            Thread.sleep(200);
        }
        assertThatThrownBy(() -> check("prod", TestStorage.endpoint(), bucket, SECRET, false).check())
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("is public");
    }

    private static boolean passes(String bucket) {
        try {
            check("prod", TestStorage.endpoint(), bucket, SECRET, false).check();
            return true;
        } catch (IllegalStateException e) {
            return false;
        }
    }

    /** Old versions would outlive a delete (AC-2.10), also after versioning was only paused. */
    @ParameterizedTest
    @EnumSource(value = BucketVersioningStatus.class, names = {"ENABLED", "SUSPENDED"})
    void aBucketWithVersionsStopsAStrictStart(BucketVersioningStatus status) {
        String bucket = newBucket();
        TestStorage.client().putBucketVersioning(r -> r.bucket(bucket).versioningConfiguration(v -> v.status(status)));
        assertThatThrownBy(() -> check("prod", TestStorage.endpoint(), bucket, SECRET, false).check())
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("old versions");
    }

    /** Bills and payments do not go down with the storage (design 11.1, deviation 8). */
    @Test
    void aStorageThatDoesNotAnswerIsAnErrorLineAndTheServerStarts(CapturedOutput out) {
        assertThatCode(() -> check("prod", "http://127.0.0.1:1", "hsp-any", SECRET, false).check()).doesNotThrowAnyException();
        assertThat(out).contains("ERROR").contains("File storage: it cannot be reached").doesNotContain(SECRET);
    }

    @ParameterizedTest
    @ValueSource(strings = {"local", "test"})
    void localMakesItsBucketOnce(String profile) {
        String bucket = "hsp-made-" + UUID.randomUUID();
        check(profile, TestStorage.endpoint(), bucket, SECRET, true).check();
        assertThat(exists(bucket)).isTrue();
        assertThatCode(() -> check(profile, TestStorage.endpoint(), bucket, SECRET, true).check()).doesNotThrowAnyException();
    }

    @Test
    void localProblemsAreOnlyWarnings(CapturedOutput out) {
        check("local", "http://127.0.0.1:1", "hsp-any", SECRET, true).check();
        check("dev", TestStorage.endpoint(), "hsp-missing-" + UUID.randomUUID(), SECRET, false).check();
        check("dev", "", "", "", false).check();
        assertThat(out).contains("pnpm infra:up").contains("cannot be used (404)").contains("not set up (S3_ENDPOINT").doesNotContain("ERROR");
    }

    /** {@code setup} and {@code change-mobile} end by themselves and store no file: the storage does not stop them. */
    @Test
    void operatorCommandsDoNotAskTheStorage(CapturedOutput out) {
        MockEnvironment env = new MockEnvironment();
        env.setActiveProfiles("prod");
        env.setProperty("hsp.command", "setup");
        new StorageStartupCheck(S3ObjectStoreIT.properties(TestStorage.endpoint(), "hsp-missing", TestStorage.ACCESS_KEY, SECRET), env, NOT_THERE).onReady();
        assertThat(out).doesNotContain("File storage").doesNotContain("Virus check");
    }

    /** B-065 (design E-3): the server starts without the scan service, in every profile, and says so in one line. */
    @ParameterizedTest
    @ValueSource(strings = {"prod", "local"})
    void aScanServiceThatIsAwayIsAWarningAndTheServerStarts(String profile, CapturedOutput out) {
        check(profile, TestStorage.endpoint(), newBucket(), SECRET, false).onReady();
        assertThat(out).contains("Virus check: the scan service does not answer (HSP_SCAN_HOST)").contains("no PDF is accepted").doesNotContain("ERROR");
    }
}
