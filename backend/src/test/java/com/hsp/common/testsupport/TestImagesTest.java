package com.hsp.common.testsupport;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;

/** B-008 (AC-13.4): the PostgreSQL and S3 images are exact versions, and the tests and {@code compose.yaml} use the same ones. */
class TestImagesTest {

    @Test
    void theImageIsAnExactVersionNotAMovingTag() {
        assertThat(TestImages.POSTGRES).matches("postgres:16\\.\\d+-alpine");
        assertThat(TestImages.S3).matches("chrislusf/seaweedfs:\\d+\\.\\d+");
    }

    @Test
    void composeAndTheCiJobUseTheSameImage() throws Exception {
        assertThat(Files.readString(Path.of("../compose.yaml"))).contains("image: " + TestImages.POSTGRES);
        assertThat(Files.readString(Path.of("../compose.yaml"))).contains("image: ${S3_IMAGE:-" + TestImages.S3 + "}");
        Path ci = Path.of("../.github/workflows/ci.yml");
        assertThat(Files.readString(ci)).doesNotContain("postgres:16-alpine");
        // B-025: CI fetches the same versions from the mirrors
        assertThat(Files.readString(Path.of("../.github/scripts/ci-images.sh"))).contains("|" + TestImages.POSTGRES + "|", "|" + TestImages.S3 + "|");
    }
}
