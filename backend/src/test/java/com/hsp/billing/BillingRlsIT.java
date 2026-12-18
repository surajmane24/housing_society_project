package com.hsp.billing;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.common.security.Role;
import com.hsp.common.tenancy.SocietyContext;
import com.hsp.common.testsupport.AbstractIntegrationTest;
import com.hsp.common.testsupport.OwnerJdbc;
import com.hsp.common.testsupport.TestLogin;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.support.TransactionTemplate;

/** F-004 AC-14.1, 14.2: a society sees none of the billing rows of another, over the API and in the database as the app role. */
class BillingRlsIT extends AbstractIntegrationTest {

    static final List<String> TABLES = List.of("billing_settings", "charge_head", "charge_rate", "charge_head_flat", "bill_run", "bill_run_skip", "bill_sequence", "bill", "bill_line");

    @Autowired MockMvc mvc;
    @Autowired TestLogin login;
    @Autowired JdbcTemplate appJdbc;
    @Autowired TransactionTemplate tx;
    final JdbcTemplate owner = OwnerJdbc.template();

    @Test
    void anotherSocietysIdsAreNotFoundOverTheApi() throws Exception {
        LoggedIn a = login.active(Set.of(Role.SOCIETY_ADMIN));
        LoggedIn b = login.active(Set.of(Role.SOCIETY_ADMIN));
        BillingApi api = new BillingApi(mvc);
        api.flat(b, api.wing(b, "RB"), "1");
        String head = api.head(b, "Maintenance", "PER_SQFT", "ALL_FLATS", 1, "2.75", null, null);
        BillsApiSupport.settings(api, b);
        String run = BillsApiSupport.generate(api, b);
        List<String> bill = BillingApi.readAny(api.get(b, "/api/v1/bills"), "$.items[*].id");
        List<String> rate = BillingApi.readAny(api.get(b, "/api/v1/charge-heads/" + head), "$.rates[*].id");
        api.get(a, "/api/v1/charge-heads/" + head).andExpect(status().isNotFound());
        api.get(a, "/api/v1/charge-heads/" + head + "/flats").andExpect(status().isNotFound());
        api.delete(a, "/api/v1/charge-heads/" + head + "/rates/" + rate.get(0) + "?version=0").andExpect(status().isNotFound());
        api.get(a, "/api/v1/bill-runs/" + run).andExpect(status().isNotFound());
        api.get(a, "/api/v1/bills/" + bill.get(0)).andExpect(status().isNotFound());
        api.post(a, "/api/v1/bills/" + bill.get(0) + "/cancel", "{\"reason\":\"Not my bill\",\"version\":0}").andExpect(status().isNotFound());
        LoggedIn ownerOfA = login.login(BillsApiSupport.person(login, a, "Resident A", Role.OWNER), "WEB");
        api.get(ownerOfA, "/api/v1/my-bills/" + bill.get(0)).andExpect(status().isNotFound());
    }

    @Test
    void theAppRoleSeesOnlyTheBoundSocietysRowsInAllNineTables() throws Exception {
        LoggedIn a = login.active(Set.of(Role.SOCIETY_ADMIN));
        LoggedIn b = login.active(Set.of(Role.SOCIETY_ADMIN));
        BillingApi api = new BillingApi(mvc);
        for (LoggedIn x : List.of(a, b)) {
            String wing = api.wing(x, "R" + (x == a ? "X" : "Y"));
            api.flat(x, wing, "1");
            api.flat(x, wing, "2");
            String head = api.head(x, "Parking", "PER_UNIT", "SELECTED_FLATS", 1, null, null, "500.00");
            List<String> flatIds = BillingApi.readAny(api.get(x, "/api/v1/flats"), "$.items[?(@.label=='R" + (x == a ? "X" : "Y") + "-1')].id");
            String flat = flatIds.get(0);
            api.put(x, "/api/v1/charge-heads/" + head + "/flats", "{\"version\":" + api.headVersion(x, head) + ",\"flats\":[{\"flatId\":\"" + flat + "\",\"units\":1}]}").andExpect(status().isOk());
            BillsApiSupport.settings(api, x);
            BillsApiSupport.generate(api, x);
        }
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
        assertThatThrownBy(() -> SocietyContext.runAs(idA, () -> tx.executeWithoutResult(s -> appJdbc.update(
                "insert into bill_sequence (id, society_id, created_at, created_by, updated_at, updated_by, financial_year, last_number) values (?, ?, now(), 'x', now(), 'x', '2099-00', 0)",
                UUID.randomUUID(), idB)))).isInstanceOf(DataAccessException.class).satisfies(e -> assertThat(((SQLException) rootOf(e)).getSQLState()).isEqualTo("42501"));
    }

    private static Throwable rootOf(Throwable t) {
        while (t.getCause() != null) {
            t = t.getCause();
        }
        return t;
    }

    @Test
    void aSecondLiveBillForTheSameFlatAndMonthIsRefusedByTheDatabase() {
        UUID society = login.society().getId();
        UUID bill = BillingTestData.insertBill(owner, society, LocalDate.of(2026, 11, 1), "2026-27", 1);
        UUID flat = owner.queryForObject("select flat_id from bill where id = ?", UUID.class, bill);
        assertThatThrownBy(() -> owner.update("insert into bill (id, society_id, created_at, created_by, updated_at, updated_by, bill_run_id, flat_id, wing_id, flat_label, flat_use, area, area_basis,"
                + " billing_month, financial_year, number_in_year, bill_number, bill_date, due_date, billed_to, total) select ?, society_id, created_at, created_by, updated_at, updated_by,"
                + " bill_run_id, flat_id, wing_id, flat_label, flat_use, area, area_basis, billing_month, financial_year, 2, '2026-27/000002', bill_date, due_date, billed_to, total"
                + " from bill where id = ?", UUID.randomUUID(), bill)).hasMessageContaining("ux_bill_live_month");
        assertThat(flat).isNotNull();
    }
}
