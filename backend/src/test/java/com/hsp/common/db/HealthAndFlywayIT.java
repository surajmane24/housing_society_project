package com.hsp.common.db;

import com.hsp.common.testsupport.OwnerJdbc;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.common.testsupport.AbstractIntegrationTest;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

/** AC-2.2 (health), AC-3.1 (Flyway history), AC-3.3 (real Postgres 16), AC-3.5 (V1 itself has no tables; F-002 adds V2 and later). */
class HealthAndFlywayIT extends AbstractIntegrationTest {

    @Autowired MockMvc mvc;
    JdbcTemplate jdbc = OwnerJdbc.template();

    @Test
    void healthIsUpAndPublicWithDatabaseComponent() throws Exception {
        mvc.perform(get("/actuator/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"))
                .andExpect(jsonPath("$.components.db.status").value("UP"));
    }

    @Test
    void livenessAndReadinessProbesAreUp() throws Exception {
        mvc.perform(get("/actuator/health/liveness")).andExpect(status().isOk()).andExpect(jsonPath("$.status").value("UP"));
        mvc.perform(get("/actuator/health/readiness")).andExpect(status().isOk()).andExpect(jsonPath("$.status").value("UP"));
    }

    @Test
    void databaseIsPostgres16() {
        String version = jdbc.queryForObject("show server_version", String.class);
        assertThat(version).startsWith("16.");
    }

    @Test
    void flywayRecordedBaselineAndTestMigrationSuccessfully() {
        List<Map<String, Object>> rows = jdbc.queryForList(
                "select version, description, success from flyway_schema_history order by installed_rank");
        assertThat(rows).extracting(r -> r.get("version")).containsExactly("1", "2", "3", "4", "5", "6", "7", "8", "9", "10", "11", "12", "13", "14", "15", "16", "17", "18", "19", "20", "21", "22", "23", "24", "25", "26", "27", "28", "29", "30", "31", "32", "33", "34", "35", "36", "37", "38", "39", "40", "41", "42", "43", "44", "45", "9000", "9001");
        assertThat(rows).extracting(r -> r.get("success")).containsOnly(true);
        assertThat(rows.get(0).get("description")).isEqualTo("baseline");
    }

    @Test
    void tablesAreTheFeatureTablesAndTheTestTable() {
        List<String> tables = jdbc.queryForList(
                "select table_name from information_schema.tables where table_schema = 'public'", String.class);
        assertThat(tables).containsExactlyInAnyOrder("flyway_schema_history", "test_record", "society", "person", "society_member",
                "login_code", "login_failure", "login_session", "known_device", "operator_pass", "refresh_token", "audit_log", "wing", "flat", "tenancy", "flat_link",
                "billing_settings", "charge_head", "charge_rate", "charge_head_flat", "bill_run", "bill_run_skip", "bill_sequence", "bill", "bill_line",
                "payment", "opening_balance_setup", "opening_balance", "flat_due", "flat_credit", "money_allocation", "bill_late_fee", "late_fee_waiver", "one_time_charge",
                "society_notification_settings", "notification_request", "notification", "inbox_item", "delivery", "delivery_attempt", "held_mail",
                "notification_preference", "device_registration", "email_confirmation", "email_daily_count", "mail_daily_count", "operator_warning", "mail_address_attempt", "stored_file", "upload_attempt", "export_attempt", "action_attempt", "expense", "expense_settings", "notice", "notice_read",
                "complaint", "complaint_entry", "complaint_photo", "complaint_reminder", "complaint_counter",
                "bank_account", "bank_statement", "statement_line", "statement_line_part", "remembered_payer", "statement_record_run");
    }
}
