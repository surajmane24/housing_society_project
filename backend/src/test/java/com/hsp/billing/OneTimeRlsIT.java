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

/** F-006 AC-8.1, 8.2: {@code one_time_charge} in the database as the app role: only the bound society's rows, no foreign write, no delete. */
class OneTimeRlsIT extends AbstractIntegrationTest {

    private static final String INSERT = "insert into one_time_charge (id, society_id, created_at, created_by, updated_at, updated_by, title, category, method, rate, applies_to, charge_date, due_date,"
            + " flat_count, total, issued_at, issued_by_member_id, request_key, request_hash) values (?, ?, now(), 'test', now(), 'test', 'Lift repair', 'REPAIRS', 'FIXED_PER_FLAT', 100.00, 'ALL_FLATS',"
            + " date '2026-12-23', date '2027-01-07', 1, 100.00, now(), ?, ?, repeat('0', 64))";

    @Autowired TestLogin login;
    @Autowired JdbcTemplate appJdbc;
    @Autowired TransactionTemplate tx;
    final JdbcTemplate owner = OwnerJdbc.template();

    private UUID insert(JdbcTemplate jdbc, LoggedIn who) {
        UUID id = UUID.randomUUID();
        jdbc.update(INSERT, id, who.society().getId(), who.member().getId(), UUID.randomUUID());
        return id;
    }

    @Test
    void theAppRoleSeesOnlyTheBoundSocietysCharges() {
        LoggedIn a = login.active(Set.of(Role.SOCIETY_ADMIN));
        LoggedIn b = login.active(Set.of(Role.SOCIETY_ADMIN));
        UUID ofA = insert(owner, a);
        UUID ofB = insert(owner, b);
        UUID idA = a.society().getId();
        List<UUID> seen = SocietyContext.runAs(idA, () -> tx.execute(s -> appJdbc.queryForList("select id from one_time_charge", UUID.class)));
        assertThat(seen).containsExactly(ofA);
        assertThat(tx.<Long>execute(s -> appJdbc.queryForObject("select count(*) from one_time_charge", Long.class))).as("no society bound").isZero();
        int changed = SocietyContext.runAs(idA, () -> tx.execute(s -> appJdbc.update("update one_time_charge set updated_by = 'x' where id = ?", ofB)));
        assertThat(changed).as("a foreign row cannot be changed").isZero();
    }

    @Test
    void theAppRoleCannotWriteAnotherSocietysChargeAndCannotDelete() {
        LoggedIn a = login.active(Set.of(Role.SOCIETY_ADMIN));
        LoggedIn b = login.active(Set.of(Role.SOCIETY_ADMIN));
        UUID mine = insert(owner, a);
        UUID idA = a.society().getId();
        refused(() -> SocietyContext.runAs(idA, () -> tx.execute(s -> insert(appJdbc, b))));
        refused(() -> SocietyContext.runAs(idA, () -> tx.execute(s -> appJdbc.update("delete from one_time_charge where id = ?", mine))));
    }

    private static void refused(org.assertj.core.api.ThrowableAssert.ThrowingCallable body) {
        assertThatThrownBy(body).isInstanceOf(DataAccessException.class).satisfies(e -> {
            Throwable t = e;
            while (t.getCause() != null) {
                t = t.getCause();
            }
            assertThat(((SQLException) t).getSQLState()).isEqualTo("42501");
        });
    }
}
