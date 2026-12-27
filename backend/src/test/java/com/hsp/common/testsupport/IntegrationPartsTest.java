package com.hsp.common.testsupport;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/** B-099: CI runs the integration tests in two jobs; {@code src/test/it-part-1.txt} is the list of the first and the exception of the second. */
class IntegrationPartsTest {

    private static final Path TESTS = Path.of("src/test/java");

    private static List<String> patterns() throws IOException {
        return Files.readAllLines(Path.of("src/test/it-part-1.txt")).stream().filter(l -> !l.isBlank() && !l.startsWith("#")).toList();
    }

    @Test
    void everyLineIsAPackageThatHasIntegrationTests() throws IOException {
        assertThat(patterns()).isNotEmpty().doesNotHaveDuplicates();
        for (String pattern : patterns()) {
            assertThat(pattern).matches("com/hsp/[a-z]+/\\*\\*/\\*IT\\.java");
            Path folder = TESTS.resolve(pattern.substring(0, pattern.indexOf("/**")));
            assertThat(folder).isDirectory();
            try (Stream<Path> files = Files.walk(folder)) {
                assertThat(files.filter(f -> f.toString().endsWith("IT.java"))).as(pattern).isNotEmpty();
            }
        }
    }

    @Test
    void theContractFileIsWrittenInPartTwo() throws IOException {
        assertThat(TESTS.resolve("com/hsp/common/json/OpenApiSpecExportIT.java")).exists();
        assertThat(patterns()).noneMatch(p -> p.startsWith("com/hsp/common/"));
    }

    @Test
    void ciGivesTheSameFileToBothParts() throws IOException {
        assertThat(Files.readString(Path.of("../.github/workflows/ci.yml")))
                .containsOnlyOnce("-Dfailsafe.includesFile=src/test/it-part-1.txt")
                .containsOnlyOnce("-Dfailsafe.excludesFile=src/test/it-part-1.txt");
    }
}
