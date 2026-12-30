package com.hsp.people;

import static org.assertj.core.api.Assertions.assertThat;

import com.hsp.common.testsupport.AbstractIntegrationTest;
import com.hsp.common.testsupport.TestDatabase;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.Statement;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

/**
 * F-025, written by the tester: V29 to V33 in one step on a database of the version before (V28) that is in use. Nobody loses his address, his session or his
 * role, also when his address breaks a rule that is new; an open login code from before has no request behind it that could send or check it.
 */
class UpgradeFromMainTesterIT extends AbstractIntegrationTest {

    private JdbcTemplate jdbc;
    private int number;

    private Flyway flyway(String url, String target) {
        return Flyway.configure().dataSource(url, POSTGRES.getUsername(), POSTGRES.getPassword()).locations("classpath:db/migration")
                .placeholders(Map.of("approle", TestDatabase.APP_USER)).target(target).load();
    }

    private void admin(String sql) throws Exception {
        try (Connection c = DriverManager.getConnection(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword()); Statement s = c.createStatement()) {
            s.execute(sql);
        }
    }

    private UUID member(UUID society, String role, String email) {
        UUID person = UUID.randomUUID();
        UUID member = UUID.randomUUID();
        jdbc.update("insert into person (id, created_at, created_by, updated_at, updated_by, name, mobile, email) values (?, now(), 't', now(), 't', 'Old Person', ?, ?)",
                person, "+91" + (7980000000L + ++number), email);
        jdbc.update("insert into society_member (id, society_id, created_at, created_by, updated_at, updated_by, person_id, roles, status, invited_at) values (?, ?, now(), 't', now(), 't', ?, array[?]::varchar[], 'ACTIVE', now())",
                member, society, person, role);
        jdbc.update("insert into login_session (id, person_id, society_id, member_id, client, created_at, last_used_at, expires_at) values (gen_random_uuid(), ?, ?, ?, 'WEB', now(), now(), now() + interval '30 days')",
                person, society, member);
        return person;
    }

    @Test
    void aDatabaseInUseGoesFromV28ToTheNewestVersion() throws Exception {
        String db = "v33_upgrade_" + UUID.randomUUID().toString().substring(0, 8);
        admin("create database " + db);
        try {
            String url = POSTGRES.getJdbcUrl().replaceFirst("/[^/?]+(\\?|$)", "/" + db + "$1");
            flyway(url, "28").migrate();
            jdbc = new JdbcTemplate(new DriverManagerDataSource(url, POSTGRES.getUsername(), POSTGRES.getPassword()));
            UUID society = UUID.randomUUID();
            jdbc.update("insert into society (id, created_at, created_by, updated_at, updated_by, name) values (?, now(), 't', now(), 't', 'Old Society')", society);
            // five of one mailbox, a Treasurer among them: against both sharing rules
            UUID treasurer = member(society, "TREASURER", "shared@example.in");
            for (int i = 0; i < 4; i++) {
                member(society, "OWNER", i % 2 == 0 ? "shared@example.in" : "Shared@Example.in");
            }
            UUID without = member(society, "OWNER", null);
            UUID unusable = member(society, "SOCIETY_ADMIN", "nobody at example");
            jdbc.update("insert into login_code (id, mobile_hash, address_hash, code_hash, deliverable, attempts, created_at, expires_at) values (gen_random_uuid(), ?, ?, ?, true, 0, now(), now() + interval '5 minutes')",
                    "a".repeat(64), "b".repeat(64), "c".repeat(64));
            List<Map<String, Object>> addresses = jdbc.queryForList("select id, email, mobile, name from person order by id");
            List<Map<String, Object>> members = jdbc.queryForList("select id, roles::text as roles, status from society_member order by id");

            var result = flyway(url, "33").migrate();

            assertThat(result.migrationsExecuted).as("V29 to V33").isEqualTo(5);
            assertThat(jdbc.queryForList("select id, email, mobile, name from person order by id")).as("nobody lost or got an address").isEqualTo(addresses);
            assertThat(jdbc.queryForList("select id, roles::text as roles, status from society_member order by id")).isEqualTo(members);
            assertThat(jdbc.queryForObject("select count(*) from login_session where ended_at is null", Integer.class)).as("nobody is logged out").isEqualTo(7);
            assertThat(jdbc.queryForList("select id from person where email_exempt", UUID.class)).as("only who had none").containsExactly(without);
            // a person whose old data breaks a new rule can still be changed otherwise: the rules count when an address is set
            for (UUID id : List.of(treasurer, unusable, without)) {
                assertThat(jdbc.update("update person set name = 'New Name' where id = ?", id)).isEqualTo(1);
            }
            assertThat(jdbc.queryForObject("select count(*) from login_code where mail_hash is not null", Integer.class)).as("a code of before belongs to no mailbox").isZero();
            assertThat(flyway(url, "33").validateWithResult().validationSuccessful).isTrue();
        } finally {
            admin("drop database if exists " + db + " with (force)");
        }
    }
}
