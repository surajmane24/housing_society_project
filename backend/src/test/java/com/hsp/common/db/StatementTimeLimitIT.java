package com.hsp.common.db;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.hsp.common.export.ExportFormat;
import com.hsp.common.export.ExportGate;
import com.hsp.common.export.ExportKind;
import com.hsp.common.export.ReportDocument;
import com.hsp.common.security.CurrentUser;
import com.hsp.common.security.Role;
import com.hsp.common.tenancy.DatabaseRoleCheck;
import com.hsp.common.tenancy.SocietyContext;
import com.hsp.common.testsupport.AbstractIntegrationTest;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import com.hsp.common.testsupport.TestLogin;
import java.util.List;
import java.util.Map;
import java.util.Set;
import javax.sql.DataSource;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.env.YamlPropertySourceLoader;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.TestPropertySource;

/**
 * B-046 (AC-B046.4): the time limit of a statement, here 2 seconds instead of 60, so that the test does not wait a minute. That a bulk reminder to 500
 * flats fits with the real limits: {@code MoneyTypesTesterIT}.
 */
@TestPropertySource(properties = "HSP_DB_STATEMENT_TIMEOUT=2s")
class StatementTimeLimitIT extends AbstractIntegrationTest {

    @Autowired DataSource pool;
    @Autowired ExportGate exports;
    @Autowired TestLogin login;

    private String limit() {
        return new JdbcTemplate(pool).queryForObject("show statement_timeout", String.class);
    }

    @Test
    void theDefaultsAreTheOnesOfTheDesign() throws Exception {
        var yaml = new YamlPropertySourceLoader().load("application", new ClassPathResource("application.yml")).getFirst();
        assertThat(yaml.getProperty("spring.datasource.hikari.maximum-pool-size")).hasToString("${HSP_DB_POOL_SIZE:20}");
        assertThat(yaml.getProperty("spring.datasource.hikari.connection-init-sql")).hasToString("SET statement_timeout TO '${HSP_DB_STATEMENT_TIMEOUT:60s}'");
        assertThat(yaml.getProperty("hsp.export.time-limit")).hasToString("120s");
    }

    @Test
    void aStatementOverTheLimitIsCancelledAndTheConnectionWorksOn() throws Exception {
        assertThat(limit()).isEqualTo("2s");
        JdbcTemplate db = new JdbcTemplate(pool);
        assertThatThrownBy(() -> db.execute("select pg_sleep(20)")).rootCause().hasMessageContaining("statement timeout");
        assertThat(db.queryForObject("select 1", Integer.class)).isEqualTo(1);
        new DatabaseRoleCheck().afterMigration(pool); // the limit is on the connection, the role has no own settings
    }

    @Test
    void anExportHasItsOwnLimitAndLeavesNoneBehind() {
        LoggedIn who = login.active(Set.of(Role.TREASURER));
        CurrentUser user = new CurrentUser(who.person().getId(), who.member().getId(), who.society().getId(), who.sessionId(), Set.of());
        JdbcTemplate db = new JdbcTemplate(pool);
        SocietyContext.runAs(who.society().getId(), () -> exports.make(user, ExportKind.DUES, ExportFormat.XLSX, () -> {
            assertThat(db.queryForObject("show statement_timeout", String.class)).isEqualTo("2min");
            db.execute("select pg_sleep(3)");
            return new ExportGate.Content(new ReportDocument("Test", "Today", List.of(), List.of(), false), "test", null, 0, Map.of(), Map.of());
        }));
        assertThat(limit()).as("the next user of the connection").isEqualTo("2s");
    }
}
