package com.hsp.common.rls;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.hsp.HspApplication;
import com.hsp.common.testsupport.AbstractIntegrationTest;
import com.hsp.common.testsupport.OwnerJdbc;
import com.hsp.common.testsupport.TestDatabase;
import com.hsp.common.testsupport.TestLogin;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.support.TransactionTemplate;

/** F-024 US-2 (AC-2.1 to AC-2.3, AC-2.6, AC-7.5, AC-8.1): the database users of the application and what the application role cannot do. */
class DatabaseRolesIT extends AbstractIntegrationTest {

    @Autowired JdbcTemplate appJdbc;
    @Autowired JdbcClient appClient;
    @Autowired TransactionTemplate tx;
    @Autowired TestLogin login;
    @PersistenceContext EntityManager em;
    final JdbcTemplate owner = OwnerJdbc.template();

    /** AC-2.1 */
    @Test
    void appRoleHasNoSpecialPowersOwnsNothingAndIsNotInTheOwnerRole() {
        Map<String, Object> role = owner.queryForMap("select rolsuper, rolbypassrls, rolcreaterole, rolcreatedb, rolreplication, rolcanlogin from pg_roles where rolname = ?",
                TestDatabase.APP_USER);
        assertThat(role).containsEntry("rolsuper", false).containsEntry("rolbypassrls", false).containsEntry("rolcreaterole", false)
                .containsEntry("rolcreatedb", false).containsEntry("rolreplication", false).containsEntry("rolcanlogin", true);
        assertThat(owner.queryForObject("""
                select (select count(*) from pg_class c join pg_namespace n on n.oid = c.relnamespace
                         where c.relowner = r.oid and n.nspname not in ('pg_catalog', 'information_schema') and n.nspname not like 'pg_toast%')
                     + (select count(*) from pg_proc p where p.proowner = r.oid and p.pronamespace not in (select oid from pg_namespace where nspname in ('pg_catalog', 'information_schema')))
                     + (select count(*) from pg_namespace s where s.nspowner = r.oid)
                from pg_roles r where r.rolname = ?""", Integer.class, TestDatabase.APP_USER)).isZero();
        assertThat(owner.queryForObject("select pg_has_role(?, ?, 'MEMBER')", Boolean.class, TestDatabase.APP_USER, POSTGRES.getUsername())).isFalse();
        assertThat(POSTGRES.getUsername()).isNotEqualTo(TestDatabase.APP_USER);
    }

    /** AC-2.2, AC-8.1: every data path of the application is the app role, Flyway is the owner, the helper is the owner. */
    @Test
    void everyDataPathRunsAsTheAppRoleAndFlywayAsTheOwner() {
        UUID society = login.society().getId();
        com.hsp.common.tenancy.SocietyContext.runAs(society, () -> {
            String viaJpa = tx.execute(s -> (String) em.createNativeQuery("select current_user").getSingleResult());
            String viaClient = tx.execute(s -> appClient.sql("select current_user").query(String.class).single());
            String viaTemplate = tx.execute(s -> appJdbc.queryForObject("select current_user", String.class));
            assertThat(List.of(viaJpa, viaClient, viaTemplate)).containsOnly(TestDatabase.APP_USER);
        });
        assertThat(appJdbc.queryForObject("select current_user", String.class)).isEqualTo(TestDatabase.APP_USER);
        assertThat(owner.queryForObject("select current_user", String.class)).isEqualTo(POSTGRES.getUsername());
        assertThat(owner.queryForObject("select installed_by from flyway_schema_history where version = '12'", String.class)).isEqualTo(POSTGRES.getUsername());
        assertThat(owner.queryForObject("select installed_by from flyway_schema_history where version = '2'", String.class)).isEqualTo(POSTGRES.getUsername());
    }

    /** AC-2.3 */
    @ParameterizedTest
    @ValueSource(strings = {
        "create table public.f024_x (id int)",
        "alter table flat disable row level security",
        "alter table flat no force row level security",
        "alter table flat force row level security",
        "drop policy society_isolation on flat",
        "alter table flat disable trigger all",
        "truncate flat",
        "truncate login_code",
        "delete from flat",
        "delete from person",
        "delete from society",
        "set role \"test\"",
        "set session authorization \"test\"",
        "create or replace function hsp_rls.current_society() returns uuid language sql as 'select null::uuid'",
        "select key from hsp_rls.binding_key",
        "select hsp_rls.mac('x')",
        "drop schema hsp_rls cascade",
        "alter role hsp_app bypassrls"
    })
    void appRoleCannotChangeSchemaSecurityOrIdentity(String statement) {
        assertThatThrownBy(() -> appJdbc.execute(statement)).isInstanceOf(org.springframework.dao.DataAccessException.class);
        // and nothing changed: the policy of flat is still there, and flat has row security
        assertThat(owner.queryForObject("select relrowsecurity from pg_class where relname = 'flat'", Boolean.class)).isTrue();
        assertThat(owner.queryForObject("select count(*) from pg_policies where tablename = 'flat'", Integer.class)).isEqualTo(1);
    }

    /** AC-2.3: switching row security off for the session gives an error, never another society's rows. */
    @Test
    void rowSecurityOffDoesNotShowAnotherSociety() {
        UUID a = login.society().getId();
        com.hsp.common.tenancy.SocietyContext.runAs(a, () -> assertThatThrownBy(() -> tx.executeWithoutResult(s -> {
            appJdbc.execute("set local row_security = off");
            appJdbc.queryForList("select id from society_member");
        })).hasStackTraceContaining("row-level security"));
    }

    /** AC-7.5: the app role may add audit rows and nothing else (the append-only triggers stay as they are). */
    @Test
    void auditLogIsInsertOnlyForTheAppRole() {
        UUID id = UUID.randomUUID();
        appJdbc.update("insert into audit_log (id, occurred_at, action, actor) values (?, now(), 'SETUP', 'system')", id);
        assertThatThrownBy(() -> appJdbc.queryForList("select * from audit_log")).hasStackTraceContaining("permission denied");
        assertThatThrownBy(() -> appJdbc.update("update audit_log set actor = 'x' where id = ?", id)).hasStackTraceContaining("permission denied");
        assertThatThrownBy(() -> appJdbc.update("delete from audit_log where id = ?", id)).hasStackTraceContaining("permission denied");
        assertThat(owner.queryForObject("select actor from audit_log where id = ?", String.class, id)).isEqualTo("system");
        // even the owner cannot change it (trigger V4)
        assertThatThrownBy(() -> owner.update("update audit_log set actor = 'x' where id = ?", id)).hasStackTraceContaining("append-only");
    }

    /**
     * AC-2.6, D-12: a start with a database user that has too much power is refused with the reason and the fix, and never with
     * the password. The role is made and dropped by the owner; nothing is started that reaches the shared database.
     */
    @ParameterizedTest
    @ValueSource(strings = {
        "SUPERUSER|is a superuser",
        "BYPASSRLS|has BYPASSRLS",
        "CREATEROLE|has CREATEROLE, CREATEDB or REPLICATION",
        "MEMBER|is the table owner (DB_OWNER_USERNAME) or a member of it",
        "TEMP|can create temporary tables"})
    void aStartWithTooMuchPowerIsRefusedWithReasonAndFix(String spec) {
        // the owner of the container is a superuser too, so a member of it is refused for both reasons
        String attribute = spec.substring(0, spec.indexOf('|'));
        String expected = spec.substring(spec.indexOf('|') + 1);
        String role = "hsp_f024_" + attribute.toLowerCase();
        String password = "f024-secret-" + attribute.toLowerCase();
        owner.execute("drop role if exists " + role);
        owner.execute("create role " + role + " login password '" + password + "'" + ("MEMBER".equals(attribute) || "TEMP".equals(attribute) ? "" : " " + attribute));
        if ("TEMP".equals(attribute)) {
            owner.execute("grant temporary on database \"" + owner.queryForObject("select current_database()", String.class) + "\" to " + role);
        }
        if ("MEMBER".equals(attribute)) {
            owner.execute("grant \"" + POSTGRES.getUsername() + "\" to " + role);
        }
        try {
            assertThatThrownBy(() -> new SpringApplicationBuilder(HspApplication.class)
                    .web(WebApplicationType.NONE).profiles("test")
                    .run("--spring.datasource.url=" + POSTGRES.getJdbcUrl(), "--spring.datasource.username=" + role,
                            "--spring.datasource.password=" + password, "--spring.flyway.user=" + POSTGRES.getUsername(),
                            "--spring.flyway.password=" + POSTGRES.getPassword(), "--spring.main.banner-mode=off"))
                    .satisfies(e -> {
                        String all = stackText(e);
                        assertThat(all).contains("The server does not start").contains(expected).contains("pnpm db:app-role").contains("README");
                        assertThat(all).doesNotContain(password).doesNotContain(POSTGRES.getPassword());
                    });
        } finally {
            owner.execute("drop owned by " + role);
            owner.execute("drop role " + role);
        }
    }

    /** SEC-1: the application role (and PUBLIC) have no TEMP privilege on the database, so the matrix covers it. */
    @Test
    void appRoleHasNoTemporaryTablePrivilege() {
        assertThat(owner.queryForObject("select has_database_privilege(?, current_database(), 'TEMP')", Boolean.class, TestDatabase.APP_USER)).isFalse();
        assertThatThrownBy(() -> appJdbc.execute("create temp table f024_t (id int)")).hasStackTraceContaining("permission denied to create temporary tables");
    }

    /** AC-2.6: a wrong password gets the message that names the fix. */
    @Test
    void aStartThatCannotLogInNamesTheFix() {
        assertThatThrownBy(() -> new SpringApplicationBuilder(HspApplication.class)
                .web(WebApplicationType.NONE).profiles("test")
                .run("--spring.datasource.url=" + POSTGRES.getJdbcUrl(), "--spring.datasource.username=hsp_not_there",
                        "--spring.datasource.password=wrong-password-xyz", "--spring.flyway.user=" + POSTGRES.getUsername(),
                        "--spring.flyway.password=" + POSTGRES.getPassword(), "--spring.datasource.hikari.connection-timeout=1000",
                        "--spring.main.banner-mode=off"))
                .satisfies(e -> {
                    String all = stackText(e);
                    assertThat(all).contains("cannot log in to the database as DB_USERNAME").contains("pnpm db:app-role");
                    assertThat(all).doesNotContain("wrong-password-xyz");
                });
    }

    private static String stackText(Throwable e) {
        StringBuilder text = new StringBuilder();
        for (Throwable t = e; t != null; t = t.getCause()) {
            text.append(t.getMessage()).append('\n');
        }
        return text.toString();
    }
}
