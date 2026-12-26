package com.hsp.notice;

import static org.assertj.core.api.Assertions.assertThat;

import com.hsp.common.testsupport.AbstractIntegrationTest;
import com.hsp.common.testsupport.TestDatabase;
import com.hsp.common.testsupport.TestPeople;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.Statement;
import java.util.Map;
import java.util.UUID;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

/** B-071: notices and receipts of before V26 say the same after it: "before the last update" only for a receipt that is older than the last change. */
class V26BackfillIT extends AbstractIntegrationTest {

    private static final String AUDIT = "created_at, created_by, updated_at, updated_by";
    private static final String NOW = "now(), 'test', now(), 'test'";

    private JdbcTemplate jdbc;
    private UUID society;

    private Flyway flyway(String url, String target) {
        return Flyway.configure().dataSource(url, POSTGRES.getUsername(), POSTGRES.getPassword()).locations("classpath:db/migration")
                .placeholders(Map.of("approle", TestDatabase.APP_USER)).target(target).load();
    }

    private void admin(String sql) throws Exception {
        try (Connection c = DriverManager.getConnection(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword()); Statement s = c.createStatement()) {
            s.execute(sql);
        }
    }

    private UUID member(String mobile) {
        UUID person = UUID.randomUUID();
        UUID member = UUID.randomUUID();
        jdbc.update("insert into person (id, " + AUDIT + ", name, mobile, email) values (?, " + NOW + ", 'Asha Rao', ?, ?)", person, mobile, TestPeople.emailOf(mobile));
        jdbc.update("insert into society_member (id, society_id, " + AUDIT + ", person_id, roles, status, invited_at) values (?, ?, " + NOW + ", ?, '{COMMITTEE_MEMBER}', 'ACTIVE', now())",
                member, society, person);
        return member;
    }

    /** Published at 10:00; {@code changedAt} null = never changed. */
    private UUID notice(UUID by, String changedAt) {
        UUID id = UUID.randomUUID();
        jdbc.update("insert into notice (id, society_id, " + AUDIT + ", title, category, body, status, created_by_member_id, published_by_member_id, published_at, content_changed_at,"
                + " request_key, request_hash) values (?, ?, " + NOW + ", 'Water', 'GENERAL', 'No water', 'PUBLISHED', ?, ?, '2026-12-01 10:00+00', ?::timestamptz, gen_random_uuid(),"
                + " repeat('0', 64))", id, society, by, by, changedAt);
        return id;
    }

    private void receipt(UUID notice, UUID member, String lastReadAt) {
        jdbc.update("insert into notice_read (id, society_id, " + AUDIT + ", notice_id, member_id, first_read_at, last_read_at) values (gen_random_uuid(), ?, " + NOW
                + ", ?, ?, '2026-12-01 10:30+00', ?::timestamptz)", society, notice, member, lastReadAt);
    }

    private long behind(UUID notice, UUID member) {
        return jdbc.queryForObject("select n.content_version - r.content_version from notice n join notice_read r on r.notice_id = n.id where n.id = ? and r.member_id = ?", Long.class, notice, member);
    }

    @Test
    void oldReceiptsKeepTheirMeaning() throws Exception {
        String db = "v26_backfill_" + UUID.randomUUID().toString().substring(0, 8);
        admin("create database " + db);
        try {
            String url = POSTGRES.getJdbcUrl().replaceFirst("/[^/?]+(\\?|$)", "/" + db + "$1");
            flyway(url, "25").migrate();
            jdbc = new JdbcTemplate(new DriverManagerDataSource(url, POSTGRES.getUsername(), POSTGRES.getPassword()));
            society = UUID.randomUUID();
            jdbc.update("insert into society (id, " + AUDIT + ", name) values (?, " + NOW + ", 'Backfill Society')", society);
            UUID early = member("+917990000001");
            UUID same = member("+917990000002");
            UUID late = member("+917990000003");
            UUID never = notice(early, null);
            UUID changed = notice(early, "2026-12-01 11:00+00");
            receipt(never, early, "2026-12-01 10:30+00");
            receipt(changed, early, "2026-12-01 10:59:59.999999+00");
            receipt(changed, same, "2026-12-01 11:00+00");
            receipt(changed, late, "2026-12-01 11:30+00");

            flyway(url, "26").migrate();

            assertThat(jdbc.queryForObject("select content_version from notice where id = ?", Long.class, never)).isZero();
            assertThat(jdbc.queryForObject("select content_version from notice where id = ?", Long.class, changed)).isEqualTo(1);
            assertThat(behind(never, early)).isZero();
            assertThat(behind(changed, early)).isEqualTo(1);
            assertThat(behind(changed, same)).as("not before the last change").isZero();
            assertThat(behind(changed, late)).isZero();
        } finally {
            admin("drop database " + db + " with (force)");
        }
    }
}
