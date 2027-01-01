package com.hsp.common.limit;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.boot.env.YamlPropertySourceLoader;
import org.springframework.core.env.StandardEnvironment;
import org.springframework.core.io.FileSystemResource;

/** AC-B004.11, T-3.9: the figures of design 5.2, and that no profile, no browser test and no CI job runs with others. */
class LimitFiguresTest {

    private static final Path RESOURCES = Path.of("src/main/resources");

    /** The files as Spring reads them: the profile wins. */
    private static LimitProperties figures(String... files) throws IOException {
        StandardEnvironment env = new StandardEnvironment();
        env.getPropertySources().remove(StandardEnvironment.SYSTEM_ENVIRONMENT_PROPERTY_SOURCE_NAME);
        for (String file : files) {
            new YamlPropertySourceLoader().load(file, new FileSystemResource(RESOURCES.resolve(file))).forEach(s -> env.getPropertySources().addFirst(s));
        }
        return Binder.get(env).bind("hsp", LimitProperties.class).get();
    }

    @Test
    void theFiguresOfTheDesign() throws IOException {
        LimitProperties all = figures("application.yml");
        Duration minute = Duration.ofMinutes(1);
        Duration ten = Duration.ofMinutes(10);
        Duration hour = Duration.ofHours(1);
        assertThat(all.of("flat-import-preview")).isEqualTo(new LimitProperties.Figures(20, ten, 60, hour));
        assertThat(all.of("flat-import")).isEqualTo(new LimitProperties.Figures(10, ten, 30, hour));
        assertThat(all.of("flat-import-error-file")).isEqualTo(new LimitProperties.Figures(20, ten, 60, hour));
        assertThat(all.of("bill-run-preview")).isEqualTo(new LimitProperties.Figures(6, minute, null, null));
        assertThat(all.of("reminder-preview")).isEqualTo(new LimitProperties.Figures(6, minute, null, null));
        assertThat(all.of("reminder-send")).isEqualTo(new LimitProperties.Figures(6, minute, null, null));
        assertThat(all.of("reads")).isEqualTo(new LimitProperties.Figures(120, minute, null, null));
        assertThat(all.of("session-renewed-again")).isEqualTo(new LimitProperties.Figures(60, hour, null, null));
        assertThat(all.of("heavy-picture")).isEqualTo(new LimitProperties.Figures(5, hour, null, null));
        assertThat(all.of("statement-file")).isEqualTo(new LimitProperties.Figures(60, hour, 240, hour));
        assertThat(all.of("statement-rows")).isEqualTo(new LimitProperties.Figures(120, ten, null, null));
        assertThat(all.of("statement-match")).isEqualTo(new LimitProperties.Figures(20, minute, null, null));
        assertThat(all.of("statement-record")).isEqualTo(new LimitProperties.Figures(10, minute, null, null));
        assertThat(all.limits()).hasSize(LimitedRequest.values().length + 2);
    }

    @ParameterizedTest
    @ValueSource(strings = {"local", "test", "dev", "staging", "prod"})
    void noProfileHasFiguresOfItsOwn(String profile) throws IOException {
        String file = "application-" + profile + ".yml";
        assertThat(figures("application.yml", file)).isEqualTo(figures("application.yml"));
        assertThat(Files.readString(RESOURCES.resolve(file))).doesNotContain("json-max").doesNotContain("json-large").doesNotContain("max-string-length");
    }

    /** The browser tests, the workflows and the example settings set none of the variables (the example may name them in a comment). */
    @Test
    void nothingElseSetsThem() throws IOException {
        Path root = Path.of("..");
        int read = 0;
        for (String folder : List.of(".github", "infra/server", "web/e2e", ".env.example", "compose.yaml")) {
            try (Stream<Path> files = Files.walk(root.resolve(folder))) {
                for (Path f : files.filter(Files::isRegularFile).filter(f -> f.toString().matches(".*(\\.(ts|sh|ya?ml|sql|json)|example)$")).toList()) {
                    read++;
                    assertThat(Files.readAllLines(f).stream().filter(l -> l.matches(".*HSP_(LIMIT|WEB_JSON)_.*") && !l.stripLeading().startsWith("#"))).as(f.toString()).isEmpty();
                }
            }
        }
        assertThat(read).isGreaterThan(20);
    }
}
