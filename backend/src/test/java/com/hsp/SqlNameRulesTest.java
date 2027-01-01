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

    /** F-012.1 (AC-11.4, T-1): no SQL of another module reads a bank text. The Java side is {@code STATEMENT_STAYS_ALONE}. */
    @Test
    void theTablesOfBankStatementsAreNamedOnlyInTheirModule(@TempDir Path dir) throws Exception {
        assertThat(SqlNameRules.statementTablesOutside(Path.of("src/main/java"))).isEmpty();
        Files.createDirectories(dir.resolve("com/hsp/statement"));
        Files.writeString(dir.resolve("com/hsp/statement/Own.java"), "class Own { String a = \"select bank_text from statement_line\"; }");
        Files.writeString(dir.resolve("Other.java"), "class Other { String a = \"select bank_text from statement_line\"; }");
        assertThat(SqlNameRules.statementTablesOutside(dir)).containsExactly("Other.java names the table statement_line, which only com.hsp.statement reads");
    }

    @Test
    void theListedClassMayUseItsNames(@TempDir Path dir) throws Exception {
        Files.writeString(dir.resolve("AccessDirectory.java"), "class AccessDirectory { String a = \"select hsp_rls.mobile_in_use(?)\"; }");
        assertThat(SqlNameRules.violations(dir)).isEmpty();
    }
}
