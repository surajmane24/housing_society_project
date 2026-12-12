package com.hsp.common.testsupport;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;

/** B-008 (AC-13.4): the PostgreSQL image is one exact version, and the tests and {@code compose.yaml} use the same one. */
class TestImagesTest {

    @Test
    void theImageIsAnExactVersionNotAMovingTag() {
        assertThat(TestImages.POSTGRES).matches("postgres:16\\.\\d+-alpine");
    }

    @Test
    void composeAndTheCiJobUseTheSameImage() throws Exception {
        assertThat(Files.readString(Path.of("../compose.yaml"))).contains("image: " + TestImages.POSTGRES);
        Path ci = Path.of("../.github/workflows/ci.yml");
        assertThat(Files.readString(ci)).doesNotContain("postgres:16-alpine");
    }
}
