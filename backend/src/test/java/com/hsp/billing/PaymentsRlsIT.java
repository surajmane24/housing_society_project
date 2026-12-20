package com.hsp.billing;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.hsp.common.security.Role;
import com.hsp.common.tenancy.SocietyContext;
import com.hsp.common.testsupport.AbstractIntegrationTest;
import com.hsp.common.testsupport.OwnerJdbc;
import com.hsp.common.testsupport.TestLogin;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import java.sql.SQLException;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * F-005 AC-18.1, 18.2 (design 11.2): in the six tables of V16 the application role sees no row without a society and none of another
 * society; an insert or update for another society is refused; DELETE and TRUNCATE are refused; a composite foreign key to a row of
 * another society is refused.
 */
class PaymentsRlsIT extends AbstractIntegrationTest {

    static final List<String> TABLES = List.of("payment", "opening_balance_setup", "opening_balance", "flat_due", "flat_credit", "money_allocation");

    @Autowired TestLogin login;
    @Autowired JdbcTemplate appJdbc;
    @Autowired TransactionTemplate tx;
    final JdbcTemplate owner = OwnerJdbc.template();

    private static Throwable rootOf(Throwable t) {
        while (t.getCause() != null) {
            t = t.getCause();
        }
        return t;
    }

    private static String stateOf(Throwable e) {
        return ((SQLException) rootOf(e)).getSQLState();
    }

    @Test
    void theAppRoleSeesOnlyTheBoundSocietysRowsInAllSixTables() {
        LoggedIn a = login.active(Set.of(Role.SOCIETY_ADMIN));
        LoggedIn b = login.active(Set.of(Role.SOCIETY_ADMIN));
        PaymentsTestData.seed(owner, a.society().getId(), a.member().getId(), 1);
        PaymentsTestData.seed(owner, b.society().getId(), b.member().getId(), 1);
        UUID idA = a.society().getId();
        UUID idB = b.society().getId();
        for (String table : TABLES) {
            assertThat(owner.queryForObject("select count(*) from " + table + " where society_id = ?", Long.class, idB)).as("owner sees B in " + table).isPositive();
            long other = SocietyContext.runAs(idA, () -> tx.execute(s -> appJdbc.queryForObject("select count(*) from " + table + " where society_id = ?", Long.class, idB)));
            long mine = SocietyContext.runAs(idA, () -> tx.execute(s -> appJdbc.queryForObject("select count(*) from " + table + " where society_id = ?", Long.class, idA)));
            assertThat(other).as("A sees B in " + table).isZero();
            assertThat(mine).as("A sees A in " + table).isPositive();
            assertThat(tx.<Long>execute(s -> appJdbc.queryForObject("select count(*) from " + table, Long.class))).as("unbound sees " + table).isZero();
        }
    }

    @Test
    void anInsertOrUpdateForAnotherSocietyIsRefused() {
        LoggedIn a = login.active(Set.of(Role.SOCIETY_ADMIN));
        LoggedIn b = login.active(Set.of(Role.SOCIETY_ADMIN));
        PaymentsTestData.seed(owner, a.society().getId(), a.member().getId(), 1);
        PaymentsTestData.Seeded sb = PaymentsTestData.seed(owner, b.society().getId(), b.member().getId(), 1);
        UUID idA = a.society().getId();
        UUID idB = b.society().getId();
        assertThatThrownBy(() -> SocietyContext.runAs(idA, () -> tx.executeWithoutResult(s -> appJdbc.update(
                "insert into opening_balance_setup (id, society_id, created_at, created_by, updated_at, updated_by, as_on) values (?, ?, now(), 'x', now(), 'x', date '2026-01-01')",
                UUID.randomUUID(), idB)))).isInstanceOf(DataAccessException.class).satisfies(e -> assertThat(stateOf(e)).isEqualTo("42501"));
        // another society's row is not visible, so an update changes nothing
        int changed = SocietyContext.runAs(idA, () -> tx.execute(s -> appJdbc.update("update flat_due set due_date = due_date + 1 where id = ?", sb.due())));
        assertThat(changed).isZero();
    }

    @Test
    void deleteAndTruncateAreRefusedOnAllSixTables() {
        LoggedIn a = login.active(Set.of(Role.SOCIETY_ADMIN));
        PaymentsTestData.seed(owner, a.society().getId(), a.member().getId(), 1);
        UUID idA = a.society().getId();
        for (String table : TABLES) {
            assertThatThrownBy(() -> SocietyContext.runAs(idA, () -> tx.executeWithoutResult(s -> appJdbc.update("delete from " + table))))
                    .as("delete on " + table).isInstanceOf(DataAccessException.class).satisfies(e -> assertThat(stateOf(e)).isEqualTo("42501"));
            assertThatThrownBy(() -> tx.executeWithoutResult(s -> appJdbc.execute("truncate " + table)))
                    .as("truncate on " + table).isInstanceOf(DataAccessException.class).satisfies(e -> assertThat(stateOf(e)).isEqualTo("42501"));
        }
    }

    @Test
    void aForeignKeyToARowOfAnotherSocietyIsRefused() {
        LoggedIn a = login.active(Set.of(Role.SOCIETY_ADMIN));
        LoggedIn b = login.active(Set.of(Role.SOCIETY_ADMIN));
        PaymentsTestData.Seeded sa = PaymentsTestData.seed(owner, a.society().getId(), a.member().getId(), 1);
        PaymentsTestData.Seeded sb = PaymentsTestData.seed(owner, b.society().getId(), b.member().getId(), 1);
        // a due of society A that names a bill of society B that has no due yet (checked as the owner: the key is the guard, not only the policy)
        UUID otherBill = BillingTestData.insertBill(owner, b.society().getId(), java.time.LocalDate.now().withDayOfMonth(1), "2026-27", 2);
        assertThatThrownBy(() -> owner.update("insert into flat_due (id, society_id, created_at, created_by, updated_at, updated_by, flat_id, kind, bill_id, bill_number, due_date, charges, outstanding)"
                + " values (?, ?, now(), 't', now(), 't', ?, 'BILL', ?, 'X', current_date, 1.00, 1.00)", UUID.randomUUID(), a.society().getId(), sa.flat(), otherBill))
                .hasMessageContaining("fk_flat_due_bill");
        assertThatThrownBy(() -> owner.update("insert into money_allocation (id, society_id, created_at, created_by, updated_at, updated_by, flat_id, credit_id, due_id, part, origin, amount)"
                + " values (?, ?, now(), 't', now(), 't', ?, ?, ?, 'CHARGES', 'ADVANCE', 1.00)", UUID.randomUUID(), a.society().getId(), sa.flat(), sb.credit(), sa.due()))
                .hasMessageContaining("fk_money_allocation_credit");
    }
}
