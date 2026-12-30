package com.hsp.people;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.hsp.common.testsupport.AbstractIntegrationTest;
import com.hsp.common.testsupport.OwnerJdbc;
import com.hsp.common.testsupport.TestDatabase;
import com.hsp.common.testsupport.TestPeople;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.Statement;
import java.util.Map;
import java.util.UUID;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

/** B-028, V34 on a database of the version before: who it deletes, when it stops, and what the database refuses afterwards. */
class V34PersonNeedsMembershipIT extends AbstractIntegrationTest {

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

    private UUID person() {
        UUID id = UUID.randomUUID();
        String mobile = "+91" + (7970000000L + ++number);
        jdbc.update("insert into person (id, created_at, created_by, updated_at, updated_by, name, mobile, email) values (?, now(), 't', now(), 't', 'Asha Rao', ?, ?)", id, mobile,
                TestPeople.emailOf(mobile));
        return id;
    }

    private UUID member(UUID society, UUID person, UUID invitedBy, boolean deleted) {
        UUID id = UUID.randomUUID();
        jdbc.update("insert into society_member (id, society_id, created_at, created_by, updated_at, updated_by, person_id, roles, status, invited_at, invited_by, deleted_at)"
                + " values (?, ?, now(), 't', now(), 't', ?, '{OWNER}', 'ACTIVE', now(), ?, case when ? then now() end)", id, society, person, invitedBy, deleted);
        return id;
    }

    @Test
    void peopleWithoutAMembershipGoAndNoNewOneCanBeStored() throws Exception {
        String db = "v34_person_" + UUID.randomUUID().toString().substring(0, 8);
        admin("create database " + db);
        try {
            String url = POSTGRES.getJdbcUrl().replaceFirst("/[^/?]+(\\?|$)", "/" + db + "$1");
            flyway(url, "33").migrate();
            jdbc = new JdbcTemplate(new DriverManagerDataSource(url, POSTGRES.getUsername(), POSTGRES.getPassword()));
            UUID society = UUID.randomUUID();
            jdbc.update("insert into society (id, created_at, created_by, updated_at, updated_by, name) values (?, now(), 't', now(), 't', 'Old Society')", society);
            UUID current = person();
            member(society, current, null, false);
            UUID former = person();
            member(society, former, null, true);
            UUID alone = person();
            UUID referred = person();
            UUID link = member(society, person(), referred, false);
            long people = jdbc.queryForObject("select count(*) from person", Long.class);

            // somebody refers to one of them: it stops, says how many and nothing else, and changes nothing
            assertThatThrownBy(() -> flyway(url, "34").migrate()).hasMessageContaining("V34: 1 people have no membership").satisfies(e -> assertThat(e.getMessage())
                    .doesNotContain("Asha").doesNotContain("79700000").doesNotContain(referred.toString()));
            assertThat(jdbc.queryForObject("select count(*) from person", Long.class)).isEqualTo(people);

            jdbc.update("update society_member set invited_by = null where id = ?", link);
            flyway(url, "34").migrate();
            assertThat(jdbc.queryForList("select id from person", UUID.class)).contains(current, former).doesNotContain(alone, referred).hasSize((int) people - 2);

            assertThatThrownBy(this::person).isInstanceOf(DataIntegrityViolationException.class).hasMessageContaining("a person needs a membership");
            // both rows in one transaction, in this order; and a person who is gone again before the commit
            UUID[] fresh = new UUID[1];
            OwnerJdbc.together(jdbc, () -> member(society, fresh[0] = person(), null, false));
            assertThat(jdbc.queryForObject("select count(*) from person where id = ?", Integer.class, fresh[0])).isEqualTo(1);
            OwnerJdbc.together(jdbc, () -> jdbc.update("delete from person where id = ?", person()));
            assertThat(flyway(url, "34").validateWithResult().validationSuccessful).isTrue();
        } finally {
            admin("drop database if exists " + db + " with (force)");
        }
    }
}
