package com.hsp.billing;

import static org.assertj.core.api.Assertions.assertThat;

import com.hsp.common.testsupport.AbstractIntegrationTest;
import com.hsp.common.testsupport.TestDatabase;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.Statement;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

/**
 * F-005 AC-7.8: migrate a new database to version 15, make bills the way F-004 did, then migrate to 16. Every live bill gets an unpaid
 * due with its total; a cancelled bill gets none; old bill numbers keep their series BILL.
 */
class V16BackfillIT extends AbstractIntegrationTest {

    @Test
    void everyLiveBillBecomesAnUnpaidDue() throws Exception {
        String db = "v16_backfill_" + UUID.randomUUID().toString().substring(0, 8);
        String adminUrl = POSTGRES.getJdbcUrl();
        try (Connection c = DriverManager.getConnection(adminUrl, POSTGRES.getUsername(), POSTGRES.getPassword()); Statement s = c.createStatement()) {
            s.execute("create database " + db);
        }
        String url = adminUrl.replaceFirst("/[^/?]+(\\?|$)", "/" + db + "$1");
        Flyway upTo15 = Flyway.configure().dataSource(url, POSTGRES.getUsername(), POSTGRES.getPassword()).locations("classpath:db/migration")
                .placeholders(Map.of("approle", TestDatabase.APP_USER)).target("15").load();
        upTo15.migrate();
        JdbcTemplate jdbc = new JdbcTemplate(new DriverManagerDataSource(url, POSTGRES.getUsername(), POSTGRES.getPassword()));
        UUID society = UUID.randomUUID();
        jdbc.update("insert into society (id, created_at, created_by, updated_at, updated_by, name) values (?, now(), 'test', now(), 'test', 'Backfill Society')", society);
        LocalDate month = LocalDate.of(2026, 11, 1);
        UUID live1 = BillingTestData.insertBill(jdbc, society, month, "2026-27", 1);
        UUID live2 = BillingTestData.insertBill(jdbc, society, month.plusMonths(1), "2026-27", 2);
        UUID cancelled = BillingTestData.insertBill(jdbc, society, month, "2026-27", 3);
        jdbc.update("update bill set status = 'CANCELLED', cancel_reason = 'Wrong', cancelled_at = now() where id = ?", cancelled);
        jdbc.update("insert into bill_sequence (id, society_id, created_at, created_by, updated_at, updated_by, financial_year, last_number) values (?, ?, now(), 't', now(), 't', '2026-27', 3)",
                UUID.randomUUID(), society);

        Flyway.configure().dataSource(url, POSTGRES.getUsername(), POSTGRES.getPassword()).locations("classpath:db/migration")
                .placeholders(Map.of("approle", TestDatabase.APP_USER)).load().migrate();

        List<Map<String, Object>> dues = jdbc.queryForList("select bill_id, kind, charges, late_fee, charges_paid, outstanding, due_date, bill_number, voided_at from flat_due where society_id = ? order by bill_number", society);
        assertThat(dues).hasSize(2);
        assertThat(dues).extracting(d -> d.get("bill_id")).containsExactlyInAnyOrder(live1, live2);
        for (Map<String, Object> d : dues) {
            assertThat(d.get("kind")).isEqualTo("BILL");
            assertThat((java.math.BigDecimal) d.get("charges")).isEqualByComparingTo("500.00");
            assertThat((java.math.BigDecimal) d.get("outstanding")).isEqualByComparingTo("500.00");
            assertThat((java.math.BigDecimal) d.get("charges_paid")).isEqualByComparingTo("0");
            assertThat((java.math.BigDecimal) d.get("late_fee")).isEqualByComparingTo("0");
            assertThat(d.get("voided_at")).isNull();
        }
        assertThat(jdbc.queryForList("select 1 from flat_due where bill_id = ?", cancelled)).isEmpty();
        assertThat(jdbc.queryForObject("select series from bill_sequence where society_id = ?", String.class, society)).isEqualTo("BILL");
        assertThat(jdbc.queryForObject("select count(*) from payment", Integer.class)).isZero();
        try (Connection c = DriverManager.getConnection(adminUrl, POSTGRES.getUsername(), POSTGRES.getPassword()); Statement s = c.createStatement()) {
            s.execute("drop database " + db + " with (force)");
        }
    }
}
