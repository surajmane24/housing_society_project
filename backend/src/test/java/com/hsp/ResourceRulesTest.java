package com.hsp;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** SEC-24 (R1, R2, K10): no query file and no setting that rewrites SQL in the production resources, and the check fails on each. */
class ResourceRulesTest {

    @Test
    void productionResourcesHaveNoQueryFilesAndNoRewriteSettings() {
        assertThat(ResourceRules.violations(Path.of("src/main/resources"))).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(strings = {"META-INF/orm.xml", "META-INF/my.orm.xml", "queries.hbm.xml", "META-INF/jpa-named-queries.properties",
            "META-INF/persistence.xml"})
    void aForbiddenFileIsFound(String file, @TempDir Path dir) throws Exception {
        Path path = dir.resolve(file);
        Files.createDirectories(path.getParent());
        Files.writeString(path, "x");
        assertThat(ResourceRules.violations(dir)).anyMatch(v -> v.contains("is a file with queries or mappings"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"spring.jpa.mapping-resources: x", "spring:\n  jpa:\n    properties:\n      hibernate.session_factory.statement_inspector: a.B",
            "spring.data.jpa.repositories.namedQueriesLocation=x", "hibernate.hbm2ddl.import_files=x.sql"})
    void aForbiddenSettingIsFound(String setting, @TempDir Path dir) throws Exception {
        Files.writeString(dir.resolve("application-x.yml"), setting);
        assertThat(ResourceRules.violations(dir)).anyMatch(v -> v.contains("application-x.yml sets "));
    }

    /** F-025 AC-13.2. */
    @Test
    void mainCodeAndSettingsHaveNoSecondWayToALoginCode() {
        assertThat(ResourceRules.loginCodeBackDoors(Path.of("src/main/resources"))).isEmpty();
        assertThat(ResourceRules.loginCodeBackDoors(Path.of("src/main/java"))).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(strings = {"a@otp.hsp.local", "code-delivery: mail-catcher", "FIXED_CODE=1", "boolean showCode;", "hsp.auth.fixed-code: 123456"})
    void aSecondWayToALoginCodeIsFound(String text, @TempDir Path dir) throws Exception {
        Files.writeString(dir.resolve("application-x.yml"), text);
        assertThat(ResourceRules.loginCodeBackDoors(dir)).hasSize(1);
    }

    @Test
    void anOrdinaryFolderIsClean(@TempDir Path dir) throws Exception {
        Files.writeString(dir.resolve("application.yml"), "spring:\n  jpa:\n    open-in-view: false\n");
        Files.writeString(dir.resolve("messages.properties"), "a=b");
        assertThat(ResourceRules.violations(dir)).isEqualTo(List.of());
    }
}
