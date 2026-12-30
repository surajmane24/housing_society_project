package com.hsp.people;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.hsp.common.contact.EmailAddress;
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
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

/** F-025 T-C1 (design 4, AC-6.8, AC-7.7): what V31 does with the people of before, what the database refuses afterwards, and the two numbers of the report. */
class V31PersonEmailIT extends AbstractIntegrationTest {

    private static final String PERSON = "insert into person (id, created_at, created_by, updated_at, updated_by, name, mobile, email%s) values (?, now(), 't', now(), 't', 'Asha Rao', ?, ?%s)";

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

    private UUID person(String email) {
        UUID id = UUID.randomUUID();
        jdbc.update(PERSON.formatted("", ""), id, "+91" + (7990000000L + ++number), email);
        return id;
    }

    private UUID society(String name) {
        UUID id = UUID.randomUUID();
        jdbc.update("insert into society (id, created_at, created_by, updated_at, updated_by, name) values (?, now(), 't', now(), 't', ?)", id, name);
        return id;
    }

    private UUID member(UUID society, String role, String status, String email) {
        UUID person = person(email);
        jdbc.update("insert into society_member (id, society_id, created_at, created_by, updated_at, updated_by, person_id, roles, status, invited_at) values (gen_random_uuid(), ?, now(), 't', now(), 't', ?, string_to_array(?, ','), ?, now())",
                society, person, role, status);
        return person;
    }

    private Map<String, Object> row(UUID id) {
        return jdbc.queryForMap("select email, email_confirmed_at is not null as confirmed, email_exempt from person where id = ?", id);
    }

    @Test
    void peopleOfBeforeKeepTheirAddressOrAreExemptAndNewOnesNeedOne() throws Exception {
        String db = "v31_email_" + UUID.randomUUID().toString().substring(0, 8);
        admin("create database " + db);
        try {
            String url = POSTGRES.getJdbcUrl().replaceFirst("/[^/?]+(\\?|$)", "/" + db + "$1");
            flyway(url, "30").migrate();
            jdbc = new JdbcTemplate(new DriverManagerDataSource(url, POSTGRES.getUsername(), POSTGRES.getPassword()));
            UUID withAddress = person("Asha@Example.in");
            jdbc.update("update person set email_confirmed_at = now() where id = ?", withAddress);
            UUID without = person(null);
            UUID blank = person("  ");
            jdbc.update("update person set email_confirmed_at = now() where id = ?", blank);
            UUID deleted = person(null);
            jdbc.update("update person set deleted_at = now() where id = ?", deleted);
            UUID broken = person("no address");

            flyway(url, "31").migrate();

            assertThat(row(withAddress)).containsEntry("email", "Asha@Example.in").containsEntry("confirmed", true).containsEntry("email_exempt", false);
            for (UUID exempt : List.of(without, blank, deleted)) {
                assertThat(row(exempt)).containsEntry("email", null).containsEntry("confirmed", false).containsEntry("email_exempt", true);
            }
            assertThat(row(broken)).as("N-6: it stays until it is next changed").containsEntry("email", "no address").containsEntry("email_exempt", false);

            // AC-6.8: from now on nobody without an address, also not by SQL of the owner
            for (String none : new String[] {null, "", "   "}) {
                assertThatThrownBy(() -> person(none)).isInstanceOf(DataIntegrityViolationException.class).hasMessageContaining("ck_person_email_required");
            }
            assertThatThrownBy(() -> jdbc.update("update person set email = null, email_confirmed_at = null where id = ?", withAddress))
                    .hasMessageContaining("ck_person_email_required");
            // the mark ends with the first address
            assertThatThrownBy(() -> jdbc.update("update person set email = 'a@example.in' where id = ?", without)).hasMessageContaining("ck_person_email_exempt");
            assertThat(jdbc.update("update person set email = 'a@example.in', email_exempt = false where id = ?", without)).isEqualTo(1);
        } finally {
            admin("drop database if exists " + db + " with (force)");
        }
    }

    /** AC-7.7: only invited and active people of societies that exist count; the address must have the format of {@link EmailAddress}. */
    @Test
    void theReportCountsPeopleWithoutAUsableAddressAndSocietiesWithoutAnAdminWhoHasOne() throws Exception {
        String db = "v31_report_" + UUID.randomUUID().toString().substring(0, 8);
        admin("create database " + db);
        try {
            String url = POSTGRES.getJdbcUrl().replaceFirst("/[^/?]+(\\?|$)", "/" + db + "$1");
            flyway(url, "31").migrate();
            jdbc = new JdbcTemplate(new DriverManagerDataSource(url, POSTGRES.getUsername(), POSTGRES.getPassword()));
            assertThat(report()).containsExactly(0L, 0L);
            UUID good = society("Good");
            member(good, "SOCIETY_ADMIN", "INVITED", "admin@example.in");
            assertThat(report()).containsExactly(0L, 0L);
            for (String status : List.of("ACTIVE", "INVITED", "DEACTIVATED")) {
                member(good, "OWNER", status, "no address");
            }
            assertThat(report()).as("a deactivated person does not count").containsExactly(2L, 0L);
            UUID bad = society("Bad");
            member(bad, "SOCIETY_ADMIN,OWNER", "ACTIVE", "admin at example.in");
            member(bad, "SOCIETY_ADMIN", "DEACTIVATED", "old@example.in");
            member(bad, "OWNER", "ACTIVE", "owner@example.in");
            assertThat(report()).containsExactly(3L, 1L);
            UUID gone = society("Gone");
            member(gone, "SOCIETY_ADMIN", "ACTIVE", "nothing");
            jdbc.update("update society set deleted_at = now() where id = ?", gone);
            assertThat(report()).containsExactly(3L, 1L);

            // the format rule of the function is the one of Java: every example of the shared file
            jdbc.update("update society set deleted_at = now()");
            UUID probe = society("Probe");
            UUID person = member(probe, "SOCIETY_ADMIN", "ACTIVE", "x@example.in");
            var examples = tools.jackson.databind.json.JsonMapper.builder().build().readTree(java.nio.file.Files.readString(java.nio.file.Path.of("../packages/shared/test-fixtures/email-addresses.json")));
            int checked = 0;
            for (var example : java.util.stream.Stream.concat(java.util.stream.StreamSupport.stream(examples.get("valid").spliterator(), false),
                    java.util.stream.StreamSupport.stream(examples.get("invalid").spliterator(), false)).toList()) {
                String input = example.isString() ? example.asString() : example.get("input").asString();
                if (input.isBlank() || input.length() > 254 || input.indexOf('\0') >= 0) {
                    continue; // the column holds none of these
                }
                jdbc.update("update person set email = ? where id = ?", input, person);
                assertThat(report()).as(input).containsExactly(EmailAddress.parse(input).isPresent() ? new Long[] {0L, 0L} : new Long[] {1L, 1L});
                checked++;
            }
            assertThat(checked).isGreaterThan(20);
        } finally {
            admin("drop database if exists " + db + " with (force)");
        }
    }

    private List<Long> report() {
        return jdbc.queryForObject("select * from hsp_rls.login_email_report()", (rs, n) -> List.of(rs.getLong(1), rs.getLong(2)));
    }
}
