package com.hsp;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** F-024 G-F24-4 (AC-5.6, AC-6.3): the SQL names of the binding and of the narrow paths stay in their one class, and the check fails on a bad file. */
class SqlNameRulesTest {

    @Test
    void productionSourcesUseTheSqlNamesOnlyInTheirClass() {
        assertThat(SqlNameRules.violations(Path.of("src/main/java"))).isEmpty();
    }

    @Test
    void theCheckFindsForbiddenNamesInAnotherFile(@TempDir Path dir) throws Exception {
        Files.writeString(dir.resolve("Other.java"), "class Other { String a = \"select set_config('hsp.society_id', 'x', true)\";"
                + " String b = \"select hsp_rls.mobile_in_use(?)\"; String c = \"select hsp_rls.made_up()\"; }");
        assertThat(SqlNameRules.violations(dir)).anyMatch(v -> v.contains("contains set_config"))
                .anyMatch(v -> v.contains("contains mobile_in_use, allowed only in AccessDirectory.java"))
                .anyMatch(v -> v.contains("hsp_rls.made_up"));
    }

    @Test
    void theListedClassMayUseItsNames(@TempDir Path dir) throws Exception {
        Files.writeString(dir.resolve("AccessDirectory.java"), "class AccessDirectory { String a = \"select hsp_rls.mobile_in_use(?)\"; }");
        assertThat(SqlNameRules.violations(dir)).isEmpty();
    }
}
