package com.hsp.statement;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.hsp.billing.entity.PaymentMode;
import com.hsp.common.security.Role;
import com.hsp.common.tenancy.SocietyContext;
import com.hsp.common.testsupport.AbstractIntegrationTest;
import com.hsp.common.testsupport.OwnerJdbc;
import com.hsp.common.testsupport.TestLogin;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import com.hsp.statement.entity.BankAccount;
import com.hsp.statement.entity.BankStatement;
import com.hsp.statement.entity.LineKind;
import com.hsp.statement.entity.LineState;
import com.hsp.statement.entity.PartStatus;
import com.hsp.statement.entity.PayerKind;
import com.hsp.statement.entity.RememberedPayer;
import com.hsp.statement.entity.StatementLine;
import com.hsp.statement.entity.StatementLinePart;
import com.hsp.statement.entity.StatementRecordRun;
import com.hsp.statement.repository.BankAccountRepository;
import com.hsp.statement.repository.BankStatementRepository;
import com.hsp.statement.repository.RememberedPayerRepository;
import com.hsp.statement.repository.StatementLinePartRepository;
import com.hsp.statement.repository.StatementLineRepository;
import com.hsp.statement.repository.StatementRecordRunRepository;
import com.hsp.statement.store.StatementStore;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/** F-012.1 T-1 (design 6): what V43 itself refuses, whatever the code does; that rows stay in their society; and what the clean-up takes away and leaves. */
class StatementSchemaIT extends AbstractIntegrationTest {

    private static final LocalDate TODAY = LocalDate.now(ZoneId.of("Asia/Kolkata"));
    private static final List<String> TABLES = List.of("bank_account", "bank_statement", "statement_line", "statement_line_part", "remembered_payer", "statement_record_run");

    @Autowired TestLogin login;
    @Autowired JdbcClient jdbc;
    @Autowired PlatformTransactionManager transactions;
    @Autowired StatementStore store;
    @Autowired BankAccountRepository accounts;
    @Autowired BankStatementRepository statements;
    @Autowired StatementLineRepository lines;
    @Autowired StatementLinePartRepository parts;
    @Autowired RememberedPayerRepository payers;
    @Autowired StatementRecordRunRepository runs;
    final JdbcTemplate owner = OwnerJdbc.template();

    private LoggedIn treasurer() {
        return login.active(Set.of(Role.TREASURER));
    }

    private <T> T as(LoggedIn who, Supplier<T> work) {
        return SocietyContext.runAs(who.society().getId(), () -> new TransactionTemplate(transactions).execute(s -> work.get()));
    }

    private void refused(String constraint, String table, String set, UUID id) {
        assertThatThrownBy(() -> owner.update("update " + table + " set " + set + " where id = ?", id)).as(set).isInstanceOf(DataAccessException.class)
                .hasMessageContaining("\"" + constraint + "\"");
    }

    @Test
    void theDatabaseRefusesWrongValues() {
        LoggedIn who = treasurer();
        StatementTestData.Seeded s = StatementTestData.seed(owner, who);
        String me = "'" + who.member().getId() + "'";
        refused("ck_bank_account_last4", "bank_account", "last4 = '12 4'", s.account());
        refused("ck_bank_account_name", "bank_account", "name = 'x'", s.account());
        refused("ck_bank_statement_file_name", "bank_statement", "file_name = 'acct_12345.csv'", s.statement());
        refused("ck_bank_statement_period", "bank_statement", "period_from = current_date", s.statement());
        refused("ck_bank_statement_counts", "bank_statement", "known_lines = 2", s.statement());
        refused("ck_statement_line_amount", "statement_line", "amount = 0", s.line());
        refused("ck_statement_line_recorded", "statement_line", "recorded_amount = 200.01", s.line());
        refused("ck_statement_line_recorded", "statement_line", "recorded_amount = -0.01", s.line());
        refused("ck_statement_line_reference", "statement_line", "reference = 'abc 123'", s.line());
        refused("ck_statement_line_texts_removed", "statement_line", "texts_removed_at = now()", s.line());
        refused("ck_statement_line_state", "statement_line", "state = 'DONE'", s.line());
        refused("ck_statement_line_mode", "statement_line", "mode = 'CHEQUE'", s.line());
        refused("ck_statement_line_chosen", "statement_line", "chosen_at = now()", s.line());
        refused("ck_statement_line_received_from", "statement_line", "received_from = 'Payer'", s.line());
        refused("ck_statement_line_set_aside", "statement_line", "state = 'SET_ASIDE'", s.line());
        refused("ck_statement_line_set_aside", "statement_line", "set_aside_reason = 'INTEREST', set_aside_by_member_id = " + me + ", set_aside_at = now()", s.line());
        refused("ck_statement_line_set_aside_reason", "statement_line", "state = 'SET_ASIDE', set_aside_reason = 'OTHER', set_aside_by_member_id = " + me + ", set_aside_at = now()", s.line());
        refused("ck_statement_line_run", "statement_line", "run_outcome = 'RECORDED'", s.line());
        refused("ck_statement_line_part_payment", "statement_line_part", "payment_id = null", s.part());
        refused("ck_statement_line_part_payment", "statement_line_part", "status = 'PLANNED'", s.part());
        refused("ck_statement_line_part_kept", "statement_line_part", "deleted_at = now(), deleted_by = 'test'", s.part());
        refused("ck_statement_line_part_amount", "statement_line_part", "amount = 0", s.part());
        refused("ck_remembered_payer_text", "remembered_payer", "payer_text = null", s.payer());
        refused("ck_remembered_payer_text", "remembered_payer", "deleted_at = now(), deleted_by = 'test'", s.payer());
        refused("ck_statement_record_run_counts", "statement_record_run", "payments = 0", s.run());
    }

    /** BR-9, BR-10, D-6: the guards against counting money twice. */
    @Test
    void oneLineOnePartAndOnePaymentAreUnique() {
        LoggedIn who = treasurer();
        StatementTestData.Seeded s = StatementTestData.seed(owner, who);
        UUID society = who.society().getId();
        UUID later = StatementTestData.statement(owner, who, s.account(), Instant.now());
        UUID second = StatementTestData.line(owner, society, later, TODAY, new BigDecimal("200.00"));
        String sameKey = "line_key = (select line_key from statement_line where id = '" + s.line() + "')";
        refused("ux_statement_line_key", "statement_line", sameKey, second);
        assertThat(owner.update("update statement_line set " + sameKey + ", occurrence = 2 where id = ?", second)).isEqualTo(1);
        assertThat(owner.update("insert into statement_line_part (id, society_id, created_at, created_by, updated_at, updated_by, line_id, part_no, flat_id, amount, request_key, status)"
                + " values (gen_random_uuid(), ?, now(), 'test', now(), 'test', ?, 2, ?, 1.00, gen_random_uuid(), 'PLANNED')", society, s.line(), s.money().flat())).isEqualTo(1);
        UUID part = owner.queryForObject("select id from statement_line_part where line_id = ? and part_no = 2", UUID.class, s.line());
        refused("ux_statement_line_part_payment", "statement_line_part", "status = 'RECORDED', payment_id = '" + s.money().payment() + "'", part);
        refused("ux_statement_line_part_request", "statement_line_part", "request_key = (select request_key from statement_line_part where id = '" + s.part() + "')", part);
        refused("ux_statement_line_part_no", "statement_line_part", "part_no = 1", part);
        UUID other = StatementTestData.account(owner, society, "Savings");
        refused("ux_bank_account_name", "bank_account", "name = 'CURRENT account'", other);
        refused("fk_statement_line_statement", "statement_line", "bank_account_id = '" + other + "'", second);
        refused("ux_bank_statement_request", "bank_statement", "request_key = (select request_key from bank_statement where id = '" + s.statement() + "')", later);
    }

    /** BR-1, AC-11.1: with the connection of the application, bound to society A, the rows of society B do not exist, cannot be changed and cannot be named. */
    @Test
    void rowsStayInTheirSociety() {
        LoggedIn a = treasurer();
        LoggedIn b = treasurer();
        StatementTestData.Seeded own = StatementTestData.seed(owner, a);
        StatementTestData.Seeded foreign = StatementTestData.seed(owner, b);
        Map<String, UUID> foreignRows = Map.of("bank_account", foreign.account(), "bank_statement", foreign.statement(), "statement_line", foreign.line(), "statement_line_part", foreign.part(),
                "remembered_payer", foreign.payer(), "statement_record_run", foreign.run());
        for (String table : TABLES) {
            UUID id = foreignRows.get(table);
            assertThat(this.<Integer>as(a, () -> jdbc.sql("select count(*) from " + table).query(Integer.class).single())).as(table).isEqualTo(1);
            assertThat(this.<Integer>as(a, () -> jdbc.sql("update " + table + " set updated_by = 'a' where id = :id").param("id", id).update())).as(table).isZero();
            assertThatThrownBy(() -> as(a, () -> jdbc.sql("delete from " + table).update())).as(table).isInstanceOf(DataAccessException.class);
        }
        refused("fk_bank_statement_account", "bank_statement", "bank_account_id = '" + foreign.account() + "'", StatementTestData.statement(owner, a, own.account(), Instant.now()));
        refused("fk_statement_line_flat", "statement_line", "flat_id = '" + foreign.money().flat() + "'", own.line());
        owner.update("update statement_line_part set status = 'PLANNED', payment_id = null where id = ?", foreign.part()); // or its unique index answers first
        refused("fk_statement_line_part_payment", "statement_line_part", "payment_id = '" + foreign.money().payment() + "'", own.part());
        refused("fk_remembered_payer_flat", "remembered_payer", "flat_id = '" + foreign.money().flat() + "'", own.payer());
    }

    /** Every column of the six entities is written and read back through the repositories. */
    @Test
    void theEntitiesFitTheTables() {
        LoggedIn who = treasurer();
        UUID flat = StatementTestData.seed(owner, who).money().flat();
        UUID[] ids = as(who, () -> {
            BankAccount account = new BankAccount("Savings account", "0042");
            account.rememberLayout("{\"headingRow\": 3}");
            accounts.saveAndFlush(account);
            BankStatement statement = statements.saveAndFlush(new BankStatement(account.getId(), "made-up.csv", new BankStatement.Period(TODAY.minusDays(3), TODAY),
                    new BankStatement.Counts(5, 1, 0), who.member().getId(), Instant.now(), UUID.randomUUID()));
            StatementLine line = lines.saveAndFlush(new StatementLine(statement, 4, TODAY, new BigDecimal("3500.00"), "ab".repeat(32), 1,
                    new StatementLine.Texts("UPI/MADE UP", "REF1234567", "MADE UP", "madeup@bank", LineKind.TRANSFER, PaymentMode.UPI)));
            StatementLinePart part = parts.saveAndFlush(new StatementLinePart(line.getId(), 1, flat, new BigDecimal("3500.00")));
            StatementRecordRun run = runs.saveAndFlush(new StatementRecordRun(statement.getId(), who.member().getId(), new StatementRecordRun.Confirmed(1, 1, new BigDecimal("3500.00")),
                    UUID.randomUUID(), "cd".repeat(32)));
            RememberedPayer payer = payers.saveAndFlush(new RememberedPayer(PayerKind.UPI_ID, "ef".repeat(32), "madeup@bank", flat, TODAY));
            return new UUID[] {account.getId(), line.getId(), part.getId(), run.getId(), payer.getId()};
        });
        as(who, () -> {
            assertThat(accounts.findById(ids[0]).orElseThrow()).satisfies(a -> {
                assertThat(a.getLast4()).isEqualTo("0042");
                assertThat(a.isActive()).isTrue();
                assertThat(a.getLayout()).contains("headingRow");
            });
            assertThat(lines.findById(ids[1]).orElseThrow()).satisfies(l -> {
                assertThat(l.getState()).isEqualTo(LineState.NO_MATCH);
                assertThat(l.getRecordedAmount()).isEqualByComparingTo("0");
                assertThat(l.getAmount()).isEqualByComparingTo("3500.00");
                assertThat(l.getLineKey()).hasSize(64);
                assertThat(l.getMode()).isEqualTo(PaymentMode.UPI);
            });
            assertThat(parts.findById(ids[2]).orElseThrow().getStatus()).isEqualTo(PartStatus.PLANNED);
            assertThat(runs.findById(ids[3]).orElseThrow().getFinishedAt()).isNull();
            RememberedPayer payer = payers.findById(ids[4]).orElseThrow();
            payer.forget();
            payers.delete(payer);
            return null;
        });
        assertThat(owner.queryForObject("select payer_text is null and payer_key <> repeat('ef', 32) and deleted_at is not null from remembered_payer where id = ?", Boolean.class, ids[4])).isTrue();
    }

    /** D-14: a value of a line cannot slip into a log through a {@code toString}. */
    @Test
    void theTextsOfALineHaveNoToString() {
        var texts = new StatementLine.Texts("UPI/MADE UP", "REF1234567", "MADE UP", "madeup@bank", LineKind.TRANSFER, PaymentMode.UPI);
        assertThat(texts.toString()).isEqualTo("Texts[TRANSFER, UPI]");
    }

    /** AC-11.3, AC-8.7: on both sides of 12 and 24 months, a deleted statement, a deleted flat; what stays, stays. */
    @Test
    void theCleanUpTakesTheTextsAndKeepsTheMoney() {
        LoggedIn who = treasurer();
        StatementTestData.Seeded s = StatementTestData.seed(owner, who);
        UUID society = who.society().getId();
        Instant year = TODAY.minusMonths(12).atStartOfDay(ZoneId.of("Asia/Kolkata")).toInstant();
        BigDecimal amount = new BigDecimal("750.00");
        UUID old = StatementTestData.line(owner, society, StatementTestData.statement(owner, who, s.account(), year.minusSeconds(2 * 86_400)), TODAY.minusMonths(13), amount);
        UUID young = StatementTestData.line(owner, society, StatementTestData.statement(owner, who, s.account(), year.plusSeconds(2 * 86_400)), TODAY.minusMonths(12), amount);
        owner.update("update statement_line set received_from = 'Made Up Payer', received_from_source = 'BANK_TEXT' where id in (?, ?)", old, young);
        UUID gone = StatementTestData.statement(owner, who, s.account(), Instant.now());
        UUID ofGone = StatementTestData.line(owner, society, gone, TODAY, amount);
        owner.update("update statement_line set received_from = 'The Owner', received_from_source = 'OWNER' where id = ?", ofGone);
        owner.update("update bank_statement set deleted_at = now(), deleted_by = 'test' where id = ?", gone);
        UUID unused = StatementTestData.payer(owner, society, s.money().flat(), "old@bank", TODAY.minusMonths(24).minusDays(1));
        UUID used = StatementTestData.payer(owner, society, s.money().flat(), "young@bank", TODAY.minusMonths(24).plusDays(1));
        UUID deletedFlat = UUID.randomUUID();
        owner.update("insert into flat (id, society_id, created_at, created_by, updated_at, updated_by, deleted_at, deleted_by, wing_id, number, floor, type, use, area, owner_lives_here)"
                + " select ?, society_id, now(), 'test', now(), 'test', now(), 'test', wing_id, 'X9', floor, type, use, area, owner_lives_here from flat where id = ?", deletedFlat, s.money().flat());
        UUID ofDeletedFlat = StatementTestData.payer(owner, society, deletedFlat, "flatgone@bank", TODAY);
        String key = owner.queryForObject("select line_key from statement_line where id = ?", String.class, old);

        assertThat(store.purge()).isGreaterThanOrEqualTo(4);

        Map<String, Object> row = owner.queryForMap("select * from statement_line where id = ?", old);
        assertThat(row).containsEntry("line_key", key).containsEntry("reference", "REF123456").containsEntry("amount", amount).containsEntry("state", "NO_MATCH").containsEntry("version", 1L);
        assertThat(row.get("texts_removed_at")).isNotNull();
        for (String column : List.of("bank_text", "payer_name", "upi_id", "received_from", "received_from_source")) {
            assertThat(row.get(column)).as(column).isNull();
        }
        assertThat(owner.queryForMap("select * from statement_line where id = ?", ofGone)).containsEntry("received_from", "The Owner").containsEntry("bank_text", null);
        assertThat(owner.queryForMap("select * from statement_line where id = ?", young)).containsEntry("bank_text", "UPI/MADE UP PAYER").containsEntry("received_from", "Made Up Payer");
        for (UUID forgotten : List.of(unused, ofDeletedFlat)) {
            assertThat(owner.queryForMap("select * from remembered_payer where id = ?", forgotten)).containsEntry("payer_text", null).doesNotContainEntry("deleted_at", null);
        }
        assertThat(owner.queryForObject("select payer_text from remembered_payer where id = ?", String.class, used)).isEqualTo("young@bank");
        store.purge();
        assertThat(owner.queryForObject("select version from statement_line where id = ?", Long.class, old)).as("a second run changes nothing").isEqualTo(1L);
        assertThat(owner.queryForObject("select count(*) from information_schema.routine_privileges where routine_name = 'purge_statement_texts' and grantee = 'PUBLIC'", Integer.class)).isZero();
    }
}
