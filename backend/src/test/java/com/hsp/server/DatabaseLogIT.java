package com.hsp.server;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.hsp.common.testsupport.OwnerJdbc;
import com.hsp.common.testsupport.TestDatabase;
import java.util.Map;
import java.util.UUID;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.testcontainers.postgresql.PostgreSQLContainer;

/** AC-B004.17: when two people get the same number at the same moment, the log of the database says so without the number. */
class DatabaseLogIT {

    private static void add(JdbcTemplate jdbc, UUID society, String mobile, String email) {
        OwnerJdbc.together(jdbc, () -> {
            UUID person = UUID.randomUUID();
            jdbc.update("insert into person (id, created_at, created_by, updated_at, updated_by, name, mobile, email) values (?, now(), 't', now(), 't', 'Asha Rao', ?, ?)", person, mobile, email);
            jdbc.update("insert into society_member (id, society_id, created_at, created_by, updated_at, updated_by, person_id, roles, status, invited_at)"
                    + " values (gen_random_uuid(), ?, now(), 't', now(), 't', ?, '{OWNER}', 'ACTIVE', now())", society, person);
        });
    }

    private static String logAfterADuplicate(PostgreSQLContainer database) {
        try (database) {
            database.start();
            Flyway.configure().dataSource(database.getJdbcUrl(), database.getUsername(), database.getPassword()).locations("classpath:db/migration")
                    .placeholders(Map.of("approle", TestDatabase.APP_USER)).load().migrate();
            // no pool of OwnerJdbc: it would outlive this container, and TestPools waits for every pool
            JdbcTemplate jdbc = new JdbcTemplate(new DriverManagerDataSource(database.getJdbcUrl(), database.getUsername(), database.getPassword()));
            UUID society = UUID.randomUUID();
            jdbc.update("insert into society (id, created_at, created_by, updated_at, updated_by, name) values (?, now(), 't', now(), 't', 'Log Society')", society);
            add(jdbc, society, "+917950000042", "first@example.in");
            assertThatThrownBy(() -> add(jdbc, society, "+917950000042", "second@example.in")).isInstanceOf(DuplicateKeyException.class);
            return database.getLogs();
        }
    }

    @Test
    void aDuplicateNumberIsNotInTheLogOfAServersDatabase() {
        assertThat(logAfterADuplicate(TestDatabase.newServerContainer())).contains("duplicate key value violates unique constraint").doesNotContain("7950000042")
                .doesNotContain("second@example.in").doesNotContain("DETAIL");
        // the control: with the default setting of PostgreSQL the number is there, so this test would see it
        assertThat(logAfterADuplicate(TestDatabase.newContainer())).contains("DETAIL").contains("7950000042");
    }
}
