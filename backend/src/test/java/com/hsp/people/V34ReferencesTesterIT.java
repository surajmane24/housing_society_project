package com.hsp.people;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.hsp.common.testsupport.AbstractIntegrationTest;
import com.hsp.common.testsupport.TestDatabase;
import com.hsp.common.testsupport.TestPeople;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.Statement;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

/**
 * Gate G-1, B-028: V34 deletes people. Every table that refers to a person is taken from the database itself and not from the migration: each of them stops it, and
 * a person who has only a deleted membership stays.
 */
class V34ReferencesTesterIT extends AbstractIntegrationTest {

    private static final String HASH = "a".repeat(64);
    private int number;

    private static Flyway flyway(String url, String target) {
        return Flyway.configure().dataSource(url, POSTGRES.getUsername(), POSTGRES.getPassword()).locations("classpath:db/migration")
                .placeholders(Map.of("approle", TestDatabase.APP_USER)).target(target).load();
    }

    private static void admin(String sql) throws Exception {
        try (Connection c = DriverManager.getConnection(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword()); Statement s = c.createStatement()) {
            s.execute(sql);
        }
    }

    private UUID person(JdbcTemplate jdbc) {
        UUID id = UUID.randomUUID();
        String mobile = "+91" + (7971000000L + ++number);
        jdbc.update("insert into person (id, created_at, created_by, updated_at, updated_by, name, mobile, email) values (?, now(), 't', now(), 't', 'Asha Rao', ?, ?)", id, mobile,
                TestPeople.emailOf(mobile));
        return id;
    }

    private static UUID member(JdbcTemplate jdbc, UUID society, UUID person, boolean deleted) {
        UUID id = UUID.randomUUID();
        jdbc.update("insert into society_member (id, society_id, created_at, created_by, updated_at, updated_by, person_id, roles, status, invited_at, deleted_at)"
                + " values (?, ?, now(), 't', now(), 't', ?, '{OWNER}', 'ACTIVE', now(), case when ? then now() end)", id, society, person, deleted);
        return id;
    }

    @Test
    void everyTableThatRefersToAPersonStopsIt() throws Exception {
        String db = "v34_refs_" + UUID.randomUUID().toString().substring(0, 8);
        admin("create database " + db);
        try {
            String url = POSTGRES.getJdbcUrl().replaceFirst("/[^/?]+(\\?|$)", "/" + db + "$1");
            flyway(url, "33").migrate();
            JdbcTemplate jdbc = new JdbcTemplate(new DriverManagerDataSource(url, POSTGRES.getUsername(), POSTGRES.getPassword()));
            UUID society = UUID.randomUUID();
            jdbc.update("insert into society (id, created_at, created_by, updated_at, updated_by, name) values (?, now(), 't', now(), 't', 'Old Society')", society);
            UUID somebody = member(jdbc, society, person(jdbc), false);
            UUID former = person(jdbc);
            member(jdbc, society, former, true);
            UUID alone = person(jdbc);

            // the references: how one is made, and how it is taken away again
            Map<String, String[]> references = new LinkedHashMap<>();
            references.put("society_member.invited_by", new String[] {"update society_member set invited_by = '" + alone + "', deleted_at = now() where id = '" + somebody + "'",
                    "update society_member set invited_by = null, deleted_at = null where id = '" + somebody + "'"});
            references.put("login_session.person_id", new String[] {"insert into login_session (id, person_id, member_id, society_id, client, created_at, last_used_at, expires_at, ended_at)"
                    + " values (gen_random_uuid(), '" + alone + "', '" + somebody + "', '" + society + "', 'WEB', now(), now(), now(), now())", "delete from login_session"});
            references.put("known_device.person_id", new String[] {"insert into known_device (id, mark_hash, mobile_hash, person_id, client, created_at, last_login_at)"
                    + " values (gen_random_uuid(), '" + HASH + "', '" + HASH + "', '" + alone + "', 'WEB', now(), now())", "delete from known_device"});
            references.put("email_confirmation.person_id", new String[] {"insert into email_confirmation (id, society_id, created_at, created_by, updated_at, updated_by, member_id, person_id,"
                    + " address_hash, code_hash, valid_until, deleted_at) values (gen_random_uuid(), '" + society + "', now(), 't', now(), 't', '" + somebody + "', '" + alone + "', '" + HASH + "', '" + HASH
                    + "', now(), now())", "delete from email_confirmation"});

            List<String> inTheDatabase = jdbc.queryForList("select c.conrelid::regclass::text || '.' || a.attname from pg_constraint c join pg_attribute a on a.attrelid = c.conrelid and a.attnum = any (c.conkey)"
                    + " where c.contype = 'f' and c.confrelid = 'person'::regclass", String.class);
            assertThat(inTheDatabase).as("society_member.person_id is the membership itself").contains("society_member.person_id");
            assertThat(references.keySet()).containsExactlyInAnyOrderElementsOf(inTheDatabase.stream().filter(r -> !r.equals("society_member.person_id")).toList());

            for (var reference : references.entrySet()) {
                jdbc.execute(reference.getValue()[0]);
                assertThatThrownBy(() -> flyway(url, "34").migrate()).as(reference.getKey()).hasMessageContaining("V34: 1 people have no membership");
                assertThat(jdbc.queryForObject("select count(*) from person", Integer.class)).as(reference.getKey()).isEqualTo(3);
                assertThat(jdbc.queryForObject("select max(version::int) from flyway_schema_history where success", Integer.class)).isEqualTo(33);
                jdbc.execute(reference.getValue()[1]);
            }
            flyway(url, "34").migrate();
            assertThat(jdbc.queryForList("select id from person", UUID.class)).hasSize(2).contains(former).doesNotContain(alone);
        } finally {
            admin("drop database if exists " + db + " with (force)");
        }
    }
}
