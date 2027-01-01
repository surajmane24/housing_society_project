package com.hsp;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * F-024 G-F24-4 (ADR-007 amendment): the SQL names of the society binding and of the narrow cross-society paths may appear in
 * the Java sources of {@code src/main} only in their one class, so a SQL text that switches the society or reaches across
 * societies cannot be added next to ordinary code (ArchUnit cannot read strings). Source text, like {@link ResourceRules}.
 * {@link SqlNameRulesTest} runs it on {@code src/main/java} (must be empty) and on a folder with forbidden names (must find them).
 */
final class SqlNameRules {

    private SqlNameRules() {}

    /** Name of the SQL object, then the only file allowed to contain it. */
    static final Map<String, String> ONLY_IN = Map.ofEntries(
            Map.entry("bind_society", "DatabaseSocietyBinder.java"),
            Map.entry("set_config", "DatabaseSocietyBinder.java"),
            Map.entry("hsp.society_id", "DatabaseSocietyBinder.java"),
            Map.entry("binding_key", "DatabaseSocietyBinder.java"),
            // F-025 (V30): replaces access_by_mobile; and the confirmation of an address by a login
            Map.entry("login_by_mobile", "AccessDirectory.java"),
            Map.entry("confirm_login_email", "AccessDirectory.java"),
            // F-025 (V31): two numbers for the log at the start
            Map.entry("login_email_report", "AccessDirectory.java"),
            Map.entry("access_by_member", "AccessDirectory.java"),
            Map.entry("record_login", "AccessDirectory.java"),
            Map.entry("mobile_in_use", "AccessDirectory.java"),
            Map.entry("mobiles_in_use", "AccessDirectory.java"),
            Map.entry("society_of_mobile", "AccessDirectory.java"),
            Map.entry("any_society_exists", "SocietyStore.java"),
            // F-004 (V15, X-9): the societies whose automatic billing is On, only the ids
            Map.entry("societies_with_auto_billing", "BillingSocietyStore.java"),
            // F-010 (V18, design 4.2): the four narrow functions, each in its one store
            Map.entry("societies_with_notification_work", "NotificationStore.java"),
            Map.entry("purge_old_notifications", "NotificationStore.java"),
            // B-091 (V38): messages that found no place for 3 days
            Map.entry("purge_held_mail", "NotificationStore.java"),
            // B-096 (V38): two questions about one member of the own society
            Map.entry("member_had_role_since", "AuditTrail.java"),
            Map.entry("login_changes_by_others", "AuditTrail.java"),
            Map.entry("release_push_token", "DeviceStore.java"),
            // B-044 (V40): which society has rows with which data key, and how many
            Map.entry("push_token_keys", "DeviceStore.java"),
            // F-025 (V29): how many societies share a mail limit, and the old mail counters
            Map.entry("active_society_count", "MailBudgetStore.java"),
            Map.entry("purge_mail_counters", "MailBudgetStore.java"),
            Map.entry("societies_with_auto_dues_reminders", "BillingSocietyStore.java"),
            // F-007 (V21, X-10): the societies with files to delete from the storage
            Map.entry("societies_with_file_work", "StoredFileStore.java"),
            // F-009 (V24, X-11): upload tries older than 24 hours
            Map.entry("purge_upload_attempts", "UploadTries.java"),
            // F-012 (V28): export counts older than 24 hours
            Map.entry("purge_export_attempts", "ExportTries.java"),
            // F-012.1 (V43): texts of old bank statements, payers nobody used for 24 months
            Map.entry("purge_statement_texts", "StatementStore.java"),
            // F-025 (V32): counted actions older than 48 hours
            Map.entry("purge_action_attempts", "ActionTries.java"),
            // B-073 (V36): warnings to the operator that ended 30 days ago
            Map.entry("purge_operator_warnings", "OperatorWarningStore.java"),
            // F-025 (V33): known devices without a login for 90 days
            Map.entry("purge_known_devices", "KnownDeviceStore.java"),
            // B-089 (V37): passes of the operator that ended 24 hours ago
            Map.entry("purge_operator_passes", "OperatorPassStore.java"),
            // F-009 (V25, X-12): the societies with work for the complaint clock (the class comes with its job, slice 4)
            Map.entry("societies_with_complaint_work", "ComplaintStore.java"));

    private static final Pattern HSP_RLS_NAME = Pattern.compile("hsp_rls\\.([A-Za-z_][A-Za-z0-9_]*)");

    /** F-012.1 (AC-11.4): these tables are named in the sources of {@code com.hsp.statement} only. */
    private static final Pattern STATEMENT_TABLE = Pattern.compile("\\b(bank_account|bank_statement|statement_line|statement_line_part|remembered_payer|statement_record_run)\\b");

    /** The same for the classes of the module, by name, also inside a query text. */
    static List<String> statementTablesOutside(Path root) {
        List<String> out = new ArrayList<>();
        try (Stream<Path> files = Files.walk(root)) {
            for (Path file : (Iterable<Path>) files.filter(p -> p.toString().endsWith(".java") && !root.relativize(p).startsWith(Path.of("com", "hsp", "statement")))::iterator) {
                Matcher m = STATEMENT_TABLE.matcher(Files.readString(file));
                if (m.find()) {
                    out.add(root.relativize(file) + " names the table " + m.group(1) + ", which only com.hsp.statement reads");
                }
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return out;
    }

    /** One text for each problem found in the {@code .java} files under {@code root}. */
    static List<String> violations(Path root) {
        List<String> out = new ArrayList<>();
        if (!Files.isDirectory(root)) {
            out.add(root + " does not exist");
            return out;
        }
        try (Stream<Path> files = Files.walk(root)) {
            for (Path file : (Iterable<Path>) files.filter(p -> Files.isRegularFile(p) && p.toString().endsWith(".java"))::iterator) {
                String name = file.getFileName().toString();
                String text = Files.readString(file);
                for (Map.Entry<String, String> e : ONLY_IN.entrySet()) {
                    if (text.contains(e.getKey()) && !name.equals(e.getValue())) {
                        out.add(root.relativize(file) + " contains " + e.getKey() + ", allowed only in " + e.getValue());
                    }
                }
                Matcher m = HSP_RLS_NAME.matcher(text);
                while (m.find()) {
                    String object = m.group(1);
                    if (!ONLY_IN.containsKey(object)) {
                        out.add(root.relativize(file) + " contains hsp_rls." + object + ", which is not a name of the list");
                    }
                }
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return out;
    }
}
