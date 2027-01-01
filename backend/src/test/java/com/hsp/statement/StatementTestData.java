package com.hsp.statement;

import com.hsp.billing.PaymentsTestData;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;

/** Rows of bank statements for tests, written as the table owner. Every text is made up. */
public final class StatementTestData {

    private StatementTestData() {}

    private static final String AUDIT = "id, society_id, created_at, created_by, updated_at, updated_by, ";
    private static final String NOW = "?, ?, now(), 'test', now(), 'test', ";

    /** One bank account with one statement, one line, its part with a payment, a remembered payer and a finished run. */
    public record Seeded(UUID account, UUID statement, UUID line, UUID part, UUID payer, UUID run, PaymentsTestData.Seeded money) {}

    public static UUID account(JdbcTemplate owner, UUID society, String name) {
        UUID id = UUID.randomUUID();
        owner.update("insert into bank_account (" + AUDIT + "name, last4) values (" + NOW + "?, '4321')", id, society, name);
        return id;
    }

    public static UUID statement(JdbcTemplate owner, LoggedIn who, UUID account, Instant uploadedAt) {
        UUID id = UUID.randomUUID();
        owner.update("insert into bank_statement (" + AUDIT + "bank_account_id, file_name, rows_read, rows_skipped, known_lines, uploaded_by_member_id, uploaded_at, request_key)"
                + " values (" + NOW + "?, 'statement.csv', 1, 0, 0, ?, ?, gen_random_uuid())", id, who.society().getId(), account, who.member().getId(), OffsetDateTime.ofInstant(uploadedAt, ZoneOffset.UTC));
        return id;
    }

    /** An open line with made-up texts. */
    public static UUID line(JdbcTemplate owner, UUID society, UUID statement, LocalDate date, BigDecimal amount) {
        UUID id = UUID.randomUUID();
        owner.update("insert into statement_line (" + AUDIT + "statement_id, bank_account_id, row_no, txn_date, amount, line_key, occurrence, reference, bank_text, payer_name, upi_id, kind, mode, state)"
                + " select " + NOW + "s.id, s.bank_account_id, 1, ?, ?, md5(random()::text) || md5(random()::text), 1, 'REF123456', 'UPI/MADE UP PAYER', 'MADE UP PAYER', 'madeup@bank', 'TRANSFER', 'UPI', 'NO_MATCH'"
                + " from bank_statement s where s.id = ?", id, society, date, amount, statement);
        return id;
    }

    public static UUID payer(JdbcTemplate owner, UUID society, UUID flat, String text, LocalDate lastUsed) {
        UUID id = UUID.randomUUID();
        owner.update("insert into remembered_payer (" + AUDIT + "kind, payer_key, payer_text, flat_id, last_used_on, uses) values (" + NOW + "'UPI_ID', md5(?) || md5(?), ?, ?, ?, 1)",
                id, society, text, text, text, flat, lastUsed);
        return id;
    }

    public static Seeded seed(JdbcTemplate owner, LoggedIn who) {
        UUID society = who.society().getId();
        PaymentsTestData.Seeded money = PaymentsTestData.seed(owner, society, who.member().getId(), 1);
        UUID account = account(owner, society, "Current account");
        UUID statement = statement(owner, who, account, Instant.now());
        UUID line = line(owner, society, statement, LocalDate.now(), new BigDecimal("200.00"));
        UUID part = UUID.randomUUID();
        owner.update("insert into statement_line_part (" + AUDIT + "line_id, part_no, flat_id, amount, request_key, payment_id, status) values (" + NOW + "?, 1, ?, 200.00, gen_random_uuid(), ?, 'RECORDED')",
                part, society, line, money.flat(), money.payment());
        UUID run = UUID.randomUUID();
        owner.update("insert into statement_record_run (" + AUDIT + "statement_id, started_by_member_id, lines, payments, total, request_key, request_hash) values (" + NOW
                + "?, ?, 1, 1, 200.00, gen_random_uuid(), repeat('0', 64))", run, society, statement, who.member().getId());
        return new Seeded(account, statement, line, part, payer(owner, society, money.flat(), "madeup@bank", LocalDate.now()), run, money);
    }
}
