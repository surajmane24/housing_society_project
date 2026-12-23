package com.hsp.expense;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.hsp.common.security.Role;
import com.hsp.common.testsupport.AbstractIntegrationTest;
import com.hsp.common.testsupport.OwnerJdbc;
import com.hsp.common.testsupport.TestLogin;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * F-007 T-B1: what the database itself refuses in V22, whatever the code does. Every shape is also tried with a value missing, because a CHECK
 * whose answer is NULL lets the row in.
 */
class ExpenseSchemaIT extends AbstractIntegrationTest {

    @Autowired TestLogin login;
    final JdbcTemplate owner = OwnerJdbc.template();

    private UUID recorded(LoggedIn who) {
        UUID id = UUID.randomUUID();
        owner.update("insert into expense (id, society_id, created_at, created_by, updated_at, updated_by, expense_date, category, vendor, amount, status, entered_by_member_id,"
                + " entered_at, request_key, request_hash) values (?, ?, now(), 'test', now(), 'test', current_date, 'WATER', 'Tanker', 0.01, 'RECORDED', ?, now(), ?, repeat('0', 64))",
                id, who.society().getId(), who.member().getId(), UUID.randomUUID());
        return id;
    }

    private void refused(String constraint, String set, UUID id) {
        assertThatThrownBy(() -> owner.update("update expense set " + set + " where id = ?", id)).as(set).isInstanceOf(DataAccessException.class)
                .hasMessageContaining("\"" + constraint + "\"");
    }

    private static String sent(LoggedIn by) {
        return ", sender_member_id = '" + by.member().getId() + "', sent_at = now(), submission_no = 1";
    }

    private static String decided(String verb, LoggedIn by) {
        return ", " + verb + "_by_member_id = '" + by.member().getId() + "', " + verb + "_at = now()";
    }

    @Test
    void theDatabaseRefusesWrongValues() {
        UUID id = recorded(login.active(Set.of(Role.TREASURER)));
        refused("ck_expense_not_soft_deleted", "deleted_at = now()", id);
        refused("ck_expense_category", "category = 'FOOD'", id);
        refused("ck_expense_vendor", "vendor = 'x'", id);
        refused("ck_expense_amount", "amount = 0", id);
        refused("ck_expense_amount", "amount = 100000000.00", id);
        refused("ck_expense_description", "description = ''", id);
        refused("ck_expense_bill_number", "bill_number = ''", id);
        refused("ck_expense_payment_mode", "payment_mode = 'CARD'", id);
        refused("ck_expense_payment_reference", "payment_reference = ''", id);
        refused("ck_expense_status", "status = 'PAID'", id);
        refused("ck_expense_hash", "request_hash = 'x'", id);
        assertThat(owner.update("update expense set amount = 99999999.99 where id = ?", id)).isEqualTo(1);
    }

    @Test
    void theDatabaseRefusesWrongShapesAndMissingParts() {
        LoggedIn a = login.active(Set.of(Role.TREASURER));
        LoggedIn b = login.active(a.society(), Set.of(Role.SOCIETY_ADMIN));
        UUID id = recorded(a);
        refused("ck_expense_changed", "changed_at = now()", id);
        refused("ck_expense_sender", "sent_at = now()", id);
        refused("ck_expense_sender", "submission_no = 1", id);
        refused("ck_expense_needs_sender", "status = 'WAITING_APPROVAL'", id);
        refused("ck_expense_approved", "status = 'APPROVED'" + sent(a), id);
        refused("ck_expense_approved", "status = 'RECORDED'" + decided("approved", b), id);
        refused("ck_expense_approved_pair", "status = 'APPROVED'" + sent(a) + ", approved_by_member_id = '" + b.member().getId() + "'", id);
        refused("ck_expense_rejected", "status = 'REJECTED'" + sent(a), id);
        refused("ck_expense_rejected_shape", "status = 'REJECTED'" + sent(a) + decided("rejected", b), id);
        refused("ck_expense_rejected_shape", "status = 'REJECTED'" + sent(a) + decided("rejected", b) + ", reject_reason = 'four'", id);
        refused("ck_expense_rejected_shape", "reject_reason = 'a reason alone'", id);
        refused("ck_expense_cancelled", "status = 'CANCELLED'", id);
        refused("ck_expense_cancelled", "status = 'CANCELLED'" + decided("cancelled", b), id);
        refused("ck_expense_cancelled", "status = 'CANCELLED'" + decided("cancelled", b) + ", cancel_reason = 'four'", id);
        refused("ck_expense_cancelled", "cancel_reason = 'a reason alone'", id);
        assertThat(owner.update("update expense set status = 'CANCELLED'" + decided("cancelled", b) + ", cancel_reason = 'typed twice' where id = ?", id)).isEqualTo(1);
    }

    /** BR-4, the guard behind the service. */
    @Test
    void nobodyDecidesOnWhatHeSentEvenInTheDatabase() {
        LoggedIn a = login.active(Set.of(Role.TREASURER, Role.SOCIETY_ADMIN));
        LoggedIn b = login.active(a.society(), Set.of(Role.SOCIETY_ADMIN));
        UUID id = recorded(a);
        refused("ck_expense_not_self_approved", "status = 'APPROVED'" + sent(a) + decided("approved", a), id);
        refused("ck_expense_not_self_rejected", "status = 'REJECTED'" + sent(a) + decided("rejected", a) + ", reject_reason = 'not needed'", id);
        assertThat(owner.update("update expense set status = 'APPROVED'" + sent(a) + decided("approved", b) + " where id = ?", id)).isEqualTo(1);
    }

    /** BR-1: a member of another society can be named nowhere; one settings row per society; one expense per form key. */
    @Test
    void rowsStayInTheirSocietyAndAreUnique() {
        LoggedIn a = login.active(Set.of(Role.TREASURER));
        LoggedIn stranger = login.active(Set.of(Role.TREASURER));
        UUID id = recorded(a);
        refused("fk_expense_changed_by", "changed_by_member_id = '" + stranger.member().getId() + "', changed_at = now()", id);
        refused("ux_expense_request", "request_key = (select request_key from expense where id = '" + recorded(a) + "')", id);
        String settings = "insert into expense_settings (id, society_id, created_at, created_by, updated_at, updated_by) values (?, ?, now(), 'test', now(), 'test')";
        owner.update(settings, UUID.randomUUID(), a.society().getId());
        assertThatThrownBy(() -> owner.update(settings, UUID.randomUUID(), a.society().getId())).hasMessageContaining("ux_expense_settings_society");
    }
}
