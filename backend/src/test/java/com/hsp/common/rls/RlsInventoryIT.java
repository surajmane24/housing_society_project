package com.hsp.common.rls;

import static org.assertj.core.api.Assertions.assertThat;

import com.hsp.common.testsupport.AbstractIntegrationTest;
import com.hsp.common.testsupport.OwnerJdbc;
import com.hsp.common.testsupport.TestDatabase;
import java.sql.Connection;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.SingleConnectionDataSource;

/**
 * F-024 US-9 (AC-2.4, AC-4.1, AC-9.1): the one list of every table, its class, its row-level security, its policies and the
 * privileges of the application role. A migration that adds a table adds one line to {@link #EXPECTED} in the same commit
 * (ADR-012 "Rules for later features"); this test fails otherwise. Read as the table owner (catalog reads only).
 *
 * <p>Classes: S = society table (standard policy), P = platform table (society, person: own rule), T = technical exception
 * (read before a society is known, or rows without a society), F = Flyway history, K = the binding key table.
 */
class RlsInventoryIT extends AbstractIntegrationTest {

    /** One line per table: class, row security on, policy names, and the privileges of the application role as letters S I U D. */
    record Line(String kind, boolean rls, Set<String> policies, String privileges) {}

    static final Map<String, Line> EXPECTED = new TreeMap<>(Map.ofEntries(
            Map.entry("society_member", new Line("S", true, Set.of("society_isolation"), "SIU")),
            // F-004 (V15): the nine billing tables
            Map.entry("billing_settings", new Line("S", true, Set.of("society_isolation"), "SIU")),
            Map.entry("charge_head", new Line("S", true, Set.of("society_isolation"), "SIU")),
            Map.entry("charge_rate", new Line("S", true, Set.of("society_isolation"), "SIU")),
            Map.entry("charge_head_flat", new Line("S", true, Set.of("society_isolation"), "SIU")),
            Map.entry("bill_run", new Line("S", true, Set.of("society_isolation"), "SIU")),
            Map.entry("bill_run_skip", new Line("S", true, Set.of("society_isolation"), "SIU")),
            Map.entry("bill_sequence", new Line("S", true, Set.of("society_isolation"), "SIU")),
            Map.entry("bill", new Line("S", true, Set.of("society_isolation"), "SIU")),
            Map.entry("bill_line", new Line("S", true, Set.of("society_isolation"), "SIU")),
            // F-005 V16: payments, opening balances and the dues ledger
            Map.entry("payment", new Line("S", true, Set.of("society_isolation"), "SIU")),
            Map.entry("opening_balance_setup", new Line("S", true, Set.of("society_isolation"), "SIU")),
            Map.entry("opening_balance", new Line("S", true, Set.of("society_isolation"), "SIU")),
            Map.entry("flat_due", new Line("S", true, Set.of("society_isolation"), "SIU")),
            Map.entry("flat_credit", new Line("S", true, Set.of("society_isolation"), "SIU")),
            Map.entry("money_allocation", new Line("S", true, Set.of("society_isolation"), "SIU")),
            // F-005 V17: the late-fee breakdown and the waiver
            Map.entry("bill_late_fee", new Line("S", true, Set.of("society_isolation"), "SIU")),
            Map.entry("late_fee_waiver", new Line("S", true, Set.of("society_isolation"), "SIU")),
            // F-006 V20: one-time charges
            Map.entry("one_time_charge", new Line("S", true, Set.of("society_isolation"), "SIU")),
            // F-010 V18: the notification service (8 society tables, device_registration with DELETE, one technical table);
            // F-010 V19 adds only the column audience_relations to notification and inbox_item (no new table: lines unchanged)
            Map.entry("society_notification_settings", new Line("S", true, Set.of("society_isolation"), "SIU")),
            Map.entry("notification_request", new Line("S", true, Set.of("society_isolation"), "SIU")),
            Map.entry("notification", new Line("S", true, Set.of("society_isolation"), "SIU")),
            Map.entry("inbox_item", new Line("S", true, Set.of("society_isolation"), "SIU")),
            Map.entry("delivery", new Line("S", true, Set.of("society_isolation"), "SIU")),
            Map.entry("delivery_attempt", new Line("S", true, Set.of("society_isolation"), "SIU")),
            // B-091 (V38): messages that wait for the next day, with their address; only the time of the next try can be changed (a column grant)
            Map.entry("held_mail", new Line("S", true, Set.of("society_isolation"), "SID")),
            Map.entry("notification_preference", new Line("S", true, Set.of("society_isolation"), "SIU")),
            Map.entry("email_confirmation", new Line("S", true, Set.of("society_isolation"), "SIU")),
            Map.entry("device_registration", new Line("S", true, Set.of("society_isolation"), "SIUD")),
            Map.entry("email_daily_count", new Line("T", false, Set.of(), "SIU")),
            // F-025 V29: mails per day and class, codes per target address (keyed hashes); no row can be deleted by the application
            Map.entry("mail_daily_count", new Line("T", false, Set.of(), "SIU")),
            Map.entry("mail_address_attempt", new Line("T", false, Set.of(), "SI")),
            // F-007 V21: the file store (a row is never deleted, so no D)
            Map.entry("stored_file", new Line("S", true, Set.of("society_isolation"), "SIU")),
            // F-007 V22: expenses and the approval setting (an expense is cancelled, never deleted)
            Map.entry("expense", new Line("S", true, Set.of("society_isolation"), "SIU")),
            Map.entry("expense_settings", new Line("S", true, Set.of("society_isolation"), "SIU")),
            // F-008 V23: notices and their read receipts (only a draft is deleted, by an UPDATE; a receipt stays)
            Map.entry("notice", new Line("S", true, Set.of("society_isolation"), "SIU")),
            Map.entry("notice_read", new Line("S", true, Set.of("society_isolation"), "SIU")),
            // F-009 V24: tries to upload a file; the application can neither change nor delete one
            Map.entry("upload_attempt", new Line("S", true, Set.of("society_isolation"), "SI")),
            // F-012 V28: files made by an export; the same
            Map.entry("export_attempt", new Line("S", true, Set.of("society_isolation"), "SI")),
            // F-025 V32: actions with a limit per person; the same
            Map.entry("action_attempt", new Line("S", true, Set.of("society_isolation"), "SI")),
            // F-009 V25: complaints; nothing is ever deleted, and a reminder that was made is never changed
            Map.entry("complaint", new Line("S", true, Set.of("society_isolation"), "SIU")),
            Map.entry("complaint_entry", new Line("S", true, Set.of("society_isolation"), "SIU")),
            Map.entry("complaint_photo", new Line("S", true, Set.of("society_isolation"), "SIU")),
            Map.entry("complaint_reminder", new Line("S", true, Set.of("society_isolation"), "SI")),
            Map.entry("complaint_counter", new Line("S", true, Set.of("society_isolation"), "SIU")),
            // F-012.1 V43: bank statements; a delete is soft
            Map.entry("bank_account", new Line("S", true, Set.of("society_isolation"), "SIU")),
            Map.entry("bank_statement", new Line("S", true, Set.of("society_isolation"), "SIU")),
            Map.entry("statement_line", new Line("S", true, Set.of("society_isolation"), "SIU")),
            Map.entry("statement_line_part", new Line("S", true, Set.of("society_isolation"), "SIU")),
            Map.entry("remembered_payer", new Line("S", true, Set.of("society_isolation"), "SIU")),
            Map.entry("statement_record_run", new Line("S", true, Set.of("society_isolation"), "SIU")),
            Map.entry("wing", new Line("S", true, Set.of("society_isolation"), "SIU")),
            Map.entry("flat", new Line("S", true, Set.of("society_isolation"), "SIU")),
            Map.entry("tenancy", new Line("S", true, Set.of("society_isolation"), "SIU")),
            Map.entry("flat_link", new Line("S", true, Set.of("society_isolation"), "SIU")),
            Map.entry("test_record", new Line("S", true, Set.of("society_isolation"), "SIUD")),
            Map.entry("society", new Line("P", true, Set.of("society_own_row"), "SIU")),
            Map.entry("person", new Line("P", true, Set.of("person_select", "person_update", "person_insert"), "SIU")),
            Map.entry("login_code", new Line("T", false, Set.of(), "SIUD")),
            Map.entry("login_failure", new Line("T", false, Set.of(), "SID")),
            Map.entry("login_session", new Line("T", false, Set.of(), "SIUD")),
            // F-025 V33: the devices a number logged in on (keyed hashes), asked before the login
            Map.entry("known_device", new Line("T", false, Set.of(), "SIUD")),
            // B-089 (V37): a number the operator opened for one network address (keyed hashes), asked before the login; no UPDATE
            Map.entry("operator_pass", new Line("T", false, Set.of(), "SID")),
            Map.entry("refresh_token", new Line("T", false, Set.of(), "SIU")),
            Map.entry("audit_log", new Line("T", false, Set.of(), "I")),
            // B-073 (V36): warnings to the operator, ids only
            Map.entry("operator_warning", new Line("T", false, Set.of(), "SIU")),
            // B-030 (V36): a server compares it with its own version
            Map.entry("flyway_schema_history", new Line("F", false, Set.of(), "S")),
            Map.entry("hsp_rls.binding_key", new Line("K", false, Set.of(), ""))));

    private static final String TABLES = """
            select case when n.nspname = 'public' then c.relname else n.nspname || '.' || c.relname end as name, c.relrowsecurity as rls,
                   exists (select 1 from information_schema.columns k where k.table_schema = n.nspname and k.table_name = c.relname
                           and k.column_name = 'society_id') as has_society_id
            from pg_class c join pg_namespace n on n.oid = c.relnamespace
            where c.relkind in ('r', 'p') and n.nspname in ('public', 'hsp_rls')
            """;

    /** Every difference between the database and the list, as a text. Empty = the inventory is complete and right. */
    static List<String> problems(JdbcTemplate owner) {
        List<String> out = new ArrayList<>();
        for (Map<String, Object> t : owner.queryForList(TABLES)) {
            String name = (String) t.get("name");
            boolean rls = (Boolean) t.get("rls");
            boolean hasSocietyId = (Boolean) t.get("has_society_id");
            Line expected = EXPECTED.get(name);
            if (expected == null) {
                out.add(hasSocietyId && !rls ? "society table " + name + " has no row-level security policy"
                        : "table " + name + " is not in the inventory (RlsInventoryIT.EXPECTED)");
                continue;
            }
            if (rls != expected.rls()) {
                out.add(name + ": row-level security is " + rls + ", expected " + expected.rls());
            }
            String schemaFilter = name.contains(".") ? name.substring(0, name.indexOf('.')) : "public";
            String table = name.contains(".") ? name.substring(name.indexOf('.') + 1) : name;
            Set<String> policies = Set.copyOf(owner.queryForList(
                    "select policyname from pg_policies where schemaname = ? and tablename = ?", String.class, schemaFilter, table));
            if (!policies.equals(expected.policies())) {
                out.add(name + ": policies " + policies + ", expected " + expected.policies());
            }
            if (hasSocietyId && "S".equals(expected.kind()) && !policies.contains("society_isolation")) {
                out.add("society table " + name + " has no society_isolation policy");
            }
        }
        for (String name : EXPECTED.keySet()) {
            boolean found = owner.queryForList(TABLES, new Object[0]).stream().anyMatch(t -> name.equals(t.get("name")));
            if (!found) {
                out.add("table " + name + " of the inventory does not exist");
            }
        }
        return out;
    }

    @Test
    void everyTableIsClassifiedWithItsRowSecurityAndPolicies() {
        assertThat(problems(OwnerJdbc.template())).isEmpty();
        // the policy text of the standard policy uses the signed society, not a plain setting
        List<String> standard = OwnerJdbc.template().queryForList(
                "select qual from pg_policies where policyname = 'society_isolation'", String.class);
        assertThat(standard).isNotEmpty().allSatisfy(q -> assertThat(q).contains("current_society()").doesNotContain("current_setting"));
    }

    /** AC-9.1 own failing example: a new society table without a policy is named. Rolled back, nothing stays. */
    @Test
    void aSocietyTableWithoutPolicyIsReported() throws Exception {
        try (Connection c = OwnerJdbc.dataSource().getConnection()) {
            c.setAutoCommit(false);
            try {
                c.createStatement().execute("create table f024_probe (id uuid primary key, society_id uuid not null)");
                JdbcTemplate owner = new JdbcTemplate(new SingleConnectionDataSource(c, true));
                assertThat(problems(owner)).contains("society table f024_probe has no row-level security policy");
            } finally {
                c.rollback();
            }
        }
        assertThat(problems(OwnerJdbc.template())).isEmpty();
    }

    /** AC-9.1: a table that is not in the list is reported even without a society column. */
    @Test
    void anUnclassifiedTableIsReported() throws Exception {
        try (Connection c = OwnerJdbc.dataSource().getConnection()) {
            c.setAutoCommit(false);
            try {
                c.createStatement().execute("create table f024_other (id uuid primary key)");
                JdbcTemplate owner = new JdbcTemplate(new SingleConnectionDataSource(c, true));
                assertThat(problems(owner)).contains("table f024_other is not in the inventory (RlsInventoryIT.EXPECTED)");
            } finally {
                c.rollback();
            }
        }
    }

    /** AC-2.4: the privileges of the application role are exactly the matrix of the design (and never TRUNCATE, REFERENCES, TRIGGER). */
    @Test
    void appRolePrivilegesEqualTheDesignMatrix() {
        JdbcTemplate owner = OwnerJdbc.template();
        for (Map.Entry<String, Line> e : EXPECTED.entrySet()) {
            String qualified = e.getKey().contains(".") ? e.getKey() : "public." + e.getKey();
            StringBuilder actual = new StringBuilder();
            for (String[] p : new String[][] {{"SELECT", "S"}, {"INSERT", "I"}, {"UPDATE", "U"}, {"DELETE", "D"}}) {
                if (hasPrivilege(owner, qualified, p[0])) {
                    actual.append(p[1]);
                }
            }
            assertThat(actual.toString()).as("privileges on " + e.getKey()).isEqualTo(e.getValue().privileges());
            for (String never : List.of("TRUNCATE", "REFERENCES", "TRIGGER")) {
                assertThat(hasPrivilege(owner, qualified, never)).as(never + " on " + e.getKey()).isFalse();
            }
        }
    }

    private static boolean hasPrivilege(JdbcTemplate owner, String table, String privilege) {
        return Boolean.TRUE.equals(owner.queryForObject("select has_table_privilege(?, ?, ?)", Boolean.class,
                TestDatabase.APP_USER, table, privilege));
    }
}
