package com.hsp.common.testsupport;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/** B-099: CI runs the integration tests in four jobs; {@code src/test/it-part-1.txt}, {@code -3.txt} and {@code -4.txt} are the lists of three and the exception of the second. */
class IntegrationPartsTest {

    private static final Path TESTS = Path.of("src/test/java");

    private static List<String> patterns() throws IOException {
        List<String> all = new ArrayList<>();
        for (int part : new int[] {1, 3, 4}) {
            Files.readAllLines(Path.of("src/test/it-part-" + part + ".txt")).stream().filter(l -> !l.isBlank() && !l.startsWith("#")).forEach(all::add);
        }
        return all;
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
    void ciGivesTheSameFilesToAllParts() throws IOException {
        assertThat(Files.readString(Path.of("../.github/workflows/ci.yml")))
                .containsOnlyOnce("-Dfailsafe.includesFile=src/test/it-part-1.txt")
                .containsOnlyOnce("-Dfailsafe.includesFile=src/test/it-part-3.txt")
                .containsOnlyOnce("-Dfailsafe.includesFile=src/test/it-part-4.txt")
                .containsOnlyOnce("cat src/test/it-part-*.txt > target/it-other-parts.txt")
                .containsOnlyOnce("-Dfailsafe.excludesFile=target/it-other-parts.txt");
        try (Stream<Path> files = Files.list(Path.of("src/test"))) {
            assertThat(files.map(f -> f.getFileName().toString()).filter(f -> f.startsWith("it-part-"))).containsExactlyInAnyOrder("it-part-1.txt", "it-part-3.txt", "it-part-4.txt");
        }
    }
}
