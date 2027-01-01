package com.hsp.billing;

import static org.assertj.core.api.Assertions.assertThat;

import com.hsp.common.security.Role;
import com.hsp.common.testsupport.AbstractIntegrationTest;
import com.hsp.common.testsupport.OwnerJdbc;
import com.hsp.common.testsupport.TestLogin;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

/**
 * B-062 (AC-B062.1 to .3): every opening balance of a large society is changed in one save. Half of the flats owe money, half have an
 * advance, and every flat has an unpaid bill, so each advance is already in use and has to be released and given out again.
 */
class OpeningBalanceTimingIT extends AbstractIntegrationTest {

    private static final String AUDIT = "created_at, created_by, updated_at, updated_by";
    private static final String NOW = "now(), 'test', now(), 'test'";
    private static final String AS_ON = LocalDate.now(ZoneId.of("Asia/Kolkata")).withDayOfMonth(1).minusDays(1).toString();

    @Autowired MockMvc mvc;
    @Autowired TestLogin login;
    private final JdbcTemplate owner = OwnerJdbc.template();

    private record Saved(int status, long ms, String body) {}

    @Test
    void twoThousandChangedRowsAreSavedWithinTenSeconds() throws Exception {
        LoggedIn admin = societyWithBills(2000);
        first(admin, 2000);
        Saved second = save(admin, rows(admin, 1));
        report("2000 changed", second);
        checkSecond(admin, 2000, second);
        assertThat(second.ms()).as("2,000 changed opening balances within 10 s (AC-B062.1)").isLessThan(10_000);
    }

    @Test
    void fiveThousandWithinThirtySecondsAndOnlyThisSocietyIsBusyMeanwhile() throws Exception {
        LoggedIn admin = societyWithBills(5000);
        LoggedIn other = societyWithBills(1);
        PaymentsApi api = new PaymentsApi(mvc);
        first(admin, 5000);
        String change = rows(admin, 1);
        String otherChange = rows(other, 0);
        ExecutorService one = Executors.newSingleThreadExecutor();
        try {
            Future<Saved> running = one.submit(() -> save(admin, change));
            int busy = 0;
            while (busy != 409 && !running.isDone()) {
                // not before some lock is held; a manual bill run is the one billing write that does not wait for it (ADR-013, remark of 2027-01-01)
                while (count("select count(*) from pg_locks where locktype = 'advisory' and granted") == 0 && !running.isDone()) {
                    Thread.sleep(5);
                }
                MockHttpServletResponse r = api.post(admin, "/api/v1/bill-runs", "{\"month\":\"2025-01\"}").andReturn().getResponse();
                assertThat(r.getContentAsString()).as("before the save has the lock the run only misses its settings").containsAnyOf("BILLING_BUSY", "BILLING_NOT_READY");
                busy = r.getContentAsString().contains("BILLING_BUSY") ? r.getStatus() : 0;
            }
            assertThat(busy).as("another billing write of the same society during the save").isEqualTo(409);
            Saved elsewhere = save(other, otherChange);
            assertThat(running.isDone()).as("the long save still runs").isFalse();
            assertThat(elsewhere.status()).as("another society saves meanwhile").isEqualTo(200);
            assertThat(elsewhere.ms()).isLessThan(3000);
            Saved second = running.get();
            report("5000 changed", second);
            checkSecond(admin, 5000, second);
            assertThat(head(api, admin, "After", 90).getStatus()).as("free again after the save").isEqualTo(201);
            assertThat(second.ms()).as("5,000 changed opening balances within 30 s (AC-B062.2)").isLessThan(30_000);
        } finally {
            one.shutdownNow();
        }
    }

    /** The first save makes every row; it has the same limits as a change. */
    private void first(LoggedIn admin, int flats) throws Exception {
        Saved first = save(admin, rows(admin, 0));
        report(flats + " new", first);
        assertThat(first.status()).isEqualTo(200);
        assertLedgerMatchesTheDocuments(admin);
        assertThat(first.ms()).isLessThan(flats <= 2000 ? 10_000 : 30_000);
    }

    private void checkSecond(LoggedIn admin, int flats, Saved saved) {
        UUID society = admin.society().getId();
        assertThat(saved.status()).isEqualTo(200);
        assertThat(count("select count(*) from opening_balance where society_id = ? and deleted_at is null", society)).isEqualTo(flats);
        assertThat(count("select count(*) from opening_balance where society_id = ? and deleted_at is not null", society)).isEqualTo(flats);
        assertThat(count("select count(*) from audit_log where society_id = ? and action = 'OPENING_BALANCE_CHANGED'", society)).as("one audit row for each changed flat and save").isEqualTo(2 * flats);
        assertThat(count("select count(distinct target_id) from audit_log where society_id = ? and action = 'OPENING_BALANCE_CHANGED'", society)).isEqualTo(2 * flats);
        assertThat(count("select count(*) from money_allocation where society_id = ? and release_reason = 'OPENING_CHANGED'", society)).as("the advances of the first save were in use").isEqualTo(flats / 2);
        assertLedgerMatchesTheDocuments(admin);
    }

    /** BR-4 and BR-5 for every flat of the society in one query each (one flat at a time: {@link LedgerSupport#checkBalanceRule}). */
    private void assertLedgerMatchesTheDocuments(LoggedIn admin) {
        UUID society = admin.society().getId();
        List<Map<String, Object>> wrong = owner.queryForList("""
                select f.id from flat f
                left join (select flat_id, sum(outstanding) s from flat_due where voided_at is null group by flat_id) d on d.flat_id = f.id
                left join (select flat_id, sum(remaining) s from flat_credit where voided_at is null group by flat_id) c on c.flat_id = f.id
                left join (select flat_id, sum(case when kind = 'DUES' then amount else -amount end) s from opening_balance where deleted_at is null group by flat_id) o on o.flat_id = f.id
                left join (select flat_id, sum(total) s from bill where status = 'ISSUED' group by flat_id) b on b.flat_id = f.id
                where f.society_id = ? and (coalesce(d.s, 0) - coalesce(c.s, 0) <> coalesce(o.s, 0) + coalesce(b.s, 0) or (coalesce(d.s, 0) > 0 and coalesce(c.s, 0) > 0))
                """, society);
        assertThat(wrong).as("flats whose dues and advance do not match the documents").isEmpty();
    }

    private int count(String sql, UUID... society) {
        return owner.queryForObject(sql, Integer.class, (Object[]) society);
    }

    private static void report(String what, Saved saved) {
        System.out.printf("OpeningBalanceTimingIT: %s, status %d, %d ms%n", what, saved.status(), saved.ms());
    }

    private Saved save(LoggedIn admin, String body) throws Exception {
        long t = System.nanoTime();
        MockHttpServletResponse r = mvc.perform(MockMvcRequestBuilders.put("/api/v1/opening-balances").header("Authorization", admin.bearer()).contentType(MediaType.APPLICATION_JSON).content(body))
                .andReturn().getResponse();
        return new Saved(r.getStatus(), (System.nanoTime() - t) / 1_000_000, r.getContentAsString());
    }

    /** Another billing write. */
    private static MockHttpServletResponse head(PaymentsApi api, LoggedIn admin, String name, int order) throws Exception {
        return api.createHead(admin, name, "PER_SQFT", "ALL_FLATS", order, "2.75", null, null).andReturn().getResponse();
    }

    /** Round 0: amounts from 100, round 1: others, and every flat changes from dues to an advance or back. */
    private String rows(LoggedIn admin, int round) {
        StringBuilder sb = new StringBuilder("{\"asOn\":\"" + AS_ON + "\",\"setupVersion\":" + (round == 0 ? "null" : "0") + ",\"rows\":[");
        int[] i = {0};
        owner.query("select f.id, b.id as opening from flat f left join opening_balance b on b.flat_id = f.id and b.deleted_at is null where f.society_id = ? order by f.number", rs -> {
            UUID opening = rs.getObject("opening", UUID.class);
            boolean owes = (i[0] + round) % 2 == 0;
            String amount = "\"" + new BigDecimal(100 + round * 7 + i[0] % 50).setScale(2) + "\"";
            sb.append(i[0]++ == 0 ? "" : ",").append("{\"flatId\":\"").append(rs.getString("id")).append("\",\"owes\":").append(owes ? amount : "null").append(",\"advance\":")
                    .append(owes ? "null" : amount).append(",\"version\":").append(opening == null ? "null" : String.valueOf(opening.getLeastSignificantBits() & ((1L << 52) - 1))).append('}');
        }, admin.society().getId());
        return sb.append("]}").toString();
    }

    private LoggedIn societyWithBills(int flats) {
        LoggedIn admin = login.active(Set.of(Role.SOCIETY_ADMIN));
        UUID society = admin.society().getId();
        UUID wing = UUID.randomUUID();
        UUID run = UUID.randomUUID();
        owner.update("insert into wing (id, society_id, " + AUDIT + ", code) values (?, ?, " + NOW + ", 'OT')", wing, society);
        owner.update("insert into flat (id, society_id, " + AUDIT + ", wing_id, number, floor, type, use, area, owner_lives_here)"
                + " select gen_random_uuid(), ?, " + NOW + ", ?, g::text, g % 40, 'TWO_BHK', 'RESIDENTIAL', 850.00, true from generate_series(1, ?) g", society, wing, flats);
        owner.update("insert into bill_run (id, society_id, " + AUDIT + ", billing_month, trigger_kind, started_at, finished_at, status, bills_made, total)"
                + " values (?, ?, " + NOW + ", date '2025-01-01', 'SYSTEM', now(), now(), 'DONE', ?, 1000000)", run, society, flats);
        owner.update("insert into bill (id, society_id, " + AUDIT + ", bill_run_id, flat_id, wing_id, flat_label, flat_use, area, area_basis, billing_month, financial_year,"
                + " number_in_year, bill_number, bill_date, due_date, billed_to, total)"
                + " select gen_random_uuid(), ?, " + NOW + ", ?, f.id, ?, 'OT-' || f.number, 'RESIDENTIAL', 850.00, 'CARPET', date '2025-01-01', '2024-25', f.number::int,"
                + " '2024-25/' || lpad(f.number, 6, '0'), date '2025-01-01', date '2025-01-16', ARRAY[]::varchar[], 500.00 from flat f where f.society_id = ?", society, run, wing, society);
        owner.update("insert into flat_due (id, society_id, " + AUDIT + ", flat_id, kind, bill_id, bill_number, due_date, charges, outstanding)"
                + " select gen_random_uuid(), ?, " + NOW + ", b.flat_id, 'BILL', b.id, b.bill_number, b.due_date, 500.00, 500.00 from bill b where b.society_id = ?", society, society);
        return admin;
    }
}
