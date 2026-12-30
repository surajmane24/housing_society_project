package com.hsp.billing;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.common.security.Role;
import com.hsp.common.testsupport.AbstractIntegrationTest;
import com.hsp.common.testsupport.OwnerJdbc;
import com.hsp.common.testsupport.TestLogin;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import com.hsp.common.testsupport.TestPeople;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

/**
 * F-004 AC-8.4 and AC-9.8: a society of 2,000 flats is previewed within 30 seconds and billed within 60 seconds. Test data is written as the
 * table owner (one wing, 2,000 flats, 2,000 owners with person, member and link, 400 tenancies with a tenant each); the five heads go
 * through the API. The times are written to the log and to the dev notes.
 */
class BillingTimingIT extends AbstractIntegrationTest {

    private static final Logger log = LoggerFactory.getLogger(BillingTimingIT.class);
    private static final int FLATS = 2000;
    private static final int TENANCIES = 400;
    private static final int COMMERCIAL = 100;
    private static final int SELECTED = 300;

    @Autowired MockMvc mvc;
    @Autowired TestLogin login;
    final JdbcTemplate jdbc = OwnerJdbc.template();

    private static final String AUDIT = "created_at, created_by, updated_at, updated_by";
    private static final String NOW = "now(), 'test', now(), 'test'";

    @Test
    void twoThousandFlatsPreviewIn30SecondsAndGenerateIn60() throws Exception {
        LoggedIn admin = login.active(Set.of(Role.SOCIETY_ADMIN));
        UUID society = admin.society().getId();
        List<UUID> flatIds = insertSociety(jdbc, society, 6_100_000_000L);

        BillingApi api = new BillingApi(mvc);
        api.head(admin, "Maintenance", "PER_SQFT", "ALL_FLATS", 1, "2.75", "5.00", null);
        api.head(admin, "Sinking fund", "FIXED_PER_FLAT", "ALL_FLATS", 2, "500.00", null, null);
        api.head(admin, "Non-occupancy", "FIXED_PER_FLAT", "RENTED_FLATS", 3, "300.00", null, null);
        api.head(admin, "Shop levy", "FIXED_PER_FLAT", "ALL_FLATS", 4, null, "250.00", null);
        String parking = api.head(admin, "Parking", "PER_UNIT", "SELECTED_FLATS", 5, null, null, "500.00");
        StringBuilder flats = new StringBuilder();
        for (int i = 0; i < SELECTED; i++) {
            flats.append(i == 0 ? "" : ",").append("{\"flatId\":\"").append(flatIds.get(i)).append("\",\"units\":").append(1 + i % 3).append('}');
        }
        api.put(admin, "/api/v1/charge-heads/" + parking + "/flats", "{\"version\":" + api.headVersion(admin, parking) + ",\"flats\":[" + flats + "]}").andExpect(status().isOk());
        api.put(admin, "/api/v1/billing-settings", "{\"autoBilling\":false,\"firstBillingMonth\":\"" + BillRunIT.now() + "\",\"billDay\":1,\"dueDays\":15,\"billNote\":null,\"version\":null,\"lateFee\":{\"method\":\"SIMPLE_INTEREST\",\"rate\":\"12.00\",\"amount\":null,\"graceDays\":0}}")
                .andExpect(status().isOk());

        // F-005 AC-11.13: late fees on half the flats (an unpaid bill of last month, 12 %) and an opening advance on a quarter of them
        insertHistory(society, flatIds);
        long t0 = System.nanoTime();
        String preview = api.get(admin, "/api/v1/bill-runs/preview?month=" + BillRunIT.now()).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        long previewMs = (System.nanoTime() - t0) / 1_000_000;
        int toBill = com.jayway.jsonpath.JsonPath.read(preview, "$.flatsToBill");
        int skipped = com.jayway.jsonpath.JsonPath.read(preview, "$.flatsSkipped");
        assertThat(toBill + skipped).isEqualTo(FLATS);
        assertThat((int) com.jayway.jsonpath.JsonPath.read(preview, "$.lateFeeFlats")).isEqualTo(FLATS / 2);
        assertThat(new java.math.BigDecimal(com.jayway.jsonpath.JsonPath.read(preview, "$.lateFeeTotal").toString())).isPositive();

        long t1 = System.nanoTime();
        String run = api.post(admin, "/api/v1/bill-runs", "{\"month\":\"" + BillRunIT.now() + "\"}").andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        long generateMs = (System.nanoTime() - t1) / 1_000_000;
        int made = com.jayway.jsonpath.JsonPath.read(run, "$.billsMade");

        log.info("BillingTimingIT: {} flats, preview {} ms, generate {} ms, bills {}, skipped {}", FLATS, previewMs, generateMs, made, skipped);
        System.out.printf("BillingTimingIT: %d flats, preview %d ms, generate %d ms, bills %d, skipped %d%n", FLATS, previewMs, generateMs, made, skipped);
        assertThat(made).isEqualTo(FLATS - skipped).isEqualTo(toBill);
        assertThat(jdbc.queryForObject("select count(*) from bill where society_id = ? and late_fee_total > 0", Integer.class, society)).isEqualTo(FLATS / 2 + 0);
        assertThat(jdbc.queryForObject("select count(*) from flat_credit where society_id = ? and used > 0", Integer.class, society)).isEqualTo(FLATS / 4);
        assertThat(jdbc.queryForList("select number_in_year from bill where society_id = ? and financial_year <> '2020-21' order by number_in_year", Integer.class, society))
                .hasSize(made).first().isEqualTo(1);
        assertThat(jdbc.queryForObject("select max(number_in_year) from bill where society_id = ? and financial_year <> '2020-21'", Integer.class, society)).isEqualTo(made);
        assertThat(previewMs).as("preview within 30 s (AC-8.4)").isLessThan(30_000);
        assertThat(generateMs).as("generate within 60 s (AC-9.8)").isLessThan(60_000);
    }

    /** One wing, 2,000 flats (the first 100 commercial), an owner each and a tenant in 400 of them; returns the flat ids in order. (also used by NotificationTimingIT, F-010 T-E2) */
    static List<UUID> insertSociety(JdbcTemplate jdbc, UUID society, long firstMobile) {
        UUID wing = UUID.randomUUID();
        jdbc.update("insert into wing (id, society_id, " + AUDIT + ", code) values (?, ?, " + NOW + ", 'TM')", wing, society);
        List<UUID> flats = new ArrayList<>();
        List<Object[]> flatRows = new ArrayList<>();
        List<Object[]> personRows = new ArrayList<>();
        List<Object[]> memberRows = new ArrayList<>();
        List<Object[]> tenancyRows = new ArrayList<>();
        List<Object[]> linkRows = new ArrayList<>();
        long mobile = firstMobile; // 6_1xx or 6_2xx: outside the 9xxxxxxxxx range of TestLogin.randomMobile(), so no collision with random numbers
        LocalDate movedIn = LocalDate.of(2020, 1, 1);
        for (int i = 0; i < FLATS; i++) {
            UUID flat = UUID.randomUUID();
            flats.add(flat);
            flatRows.add(new Object[] {flat, society, wing, String.valueOf(i + 1), i % 40, i < COMMERCIAL ? "SHOP" : "TWO_BHK", i < COMMERCIAL ? "COMMERCIAL" : "RESIDENTIAL",
                    java.math.BigDecimal.valueOf(500 + i % 700, 0).setScale(2)});
            UUID ownerPerson = UUID.randomUUID();
            UUID ownerMember = UUID.randomUUID();
            personRows.add(new Object[] {ownerPerson, "Owner " + i, "+91" + mobile, TestPeople.emailOf("+91" + mobile++)});
            memberRows.add(new Object[] {ownerMember, society, ownerPerson, "OWNER"});
            linkRows.add(new Object[] {UUID.randomUUID(), society, flat, ownerMember, null, "OWNER", "OWNER", true, movedIn});
            if (i >= COMMERCIAL && i < COMMERCIAL + TENANCIES) {
                UUID tenancy = UUID.randomUUID();
                UUID tenantPerson = UUID.randomUUID();
                UUID tenantMember = UUID.randomUUID();
                tenancyRows.add(new Object[] {tenancy, society, flat, movedIn});
                personRows.add(new Object[] {tenantPerson, "Tenant " + i, "+91" + mobile, TestPeople.emailOf("+91" + mobile++)});
                memberRows.add(new Object[] {tenantMember, society, tenantPerson, "TENANT"});
                linkRows.add(new Object[] {UUID.randomUUID(), society, flat, tenantMember, tenancy, "TENANT", "TENANT", true, movedIn});
            }
        }
        jdbc.batchUpdate("insert into flat (id, society_id, " + AUDIT + ", wing_id, number, floor, type, use, area, owner_lives_here) values (?, ?, " + NOW + ", ?, ?, ?, ?, ?, ?, true)", flatRows);
        OwnerJdbc.together(jdbc, () -> {
            jdbc.batchUpdate("insert into person (id, " + AUDIT + ", name, mobile, email) values (?, " + NOW + ", ?, ?, ?)", personRows);
            jdbc.batchUpdate("insert into society_member (id, society_id, " + AUDIT + ", person_id, roles, status, invited_at, roles_follow_links)"
                    + " values (?, ?, " + NOW + ", ?, ARRAY[?]::varchar[], 'ACTIVE', now(), true)", memberRows);
        });
        jdbc.batchUpdate("insert into tenancy (id, society_id, " + AUDIT + ", flat_id, moved_in_on) values (?, ?, " + NOW + ", ?, ?)", tenancyRows);
        jdbc.batchUpdate("insert into flat_link (id, society_id, " + AUDIT + ", flat_id, member_id, tenancy_id, relation, household, is_primary, moved_in_on)"
                + " values (?, ?, " + NOW + ", ?, ?, ?, ?, ?, ?, ?)", linkRows);
        assertThat(jdbc.queryForObject("select count(*) from flat where society_id = ?", Integer.class, society)).isEqualTo(FLATS);
        return flats;
    }

    /**
     * The state before the run (AC-11.13): the first {@code FLATS / 2} flats have an unpaid bill of an earlier month with a 12 % rule (they get a
     * late fee), and the next {@code FLATS / 4} flats have an opening advance of 100.00 (used by the new bill). Written as the table owner.
     */
    private void insertHistory(UUID society, List<UUID> flatIds) {
        UUID run = UUID.randomUUID();
        LocalDate month = LocalDate.now(java.time.ZoneId.of("Asia/Kolkata")).withDayOfMonth(1).minusMonths(1);
        jdbc.update("insert into bill_run (id, society_id, " + AUDIT + ", billing_month, trigger_kind, started_at, finished_at, status, bills_made, total)"
                + " values (?, ?, " + NOW + ", ?, 'SYSTEM', now(), now(), 'DONE', 1, 500.00)", run, society, month);
        List<Object[]> bills = new ArrayList<>();
        List<Object[]> dues = new ArrayList<>();
        for (int i = 0; i < FLATS / 2; i++) {
            UUID bill = UUID.randomUUID();
            int n = i + 1;
            String number = "2020-21/" + String.format("%06d", n);
            bills.add(new Object[] {bill, society, run, flatIds.get(i), jdbc.queryForObject("select wing_id from flat where id = ?", UUID.class, flatIds.get(0)), "TM-" + n, month, n, number,
                    month, month.plusDays(15)});
            dues.add(new Object[] {UUID.randomUUID(), society, flatIds.get(i), bill, number, month.plusDays(15)});
        }
        jdbc.batchUpdate("insert into bill (id, society_id, " + AUDIT + ", bill_run_id, flat_id, wing_id, flat_label, flat_use, area, area_basis, billing_month, financial_year,"
                + " number_in_year, bill_number, bill_date, due_date, billed_to, total, late_fee_method, late_fee_rate, late_fee_grace_days, late_fee_total)"
                + " values (?, ?, " + NOW + ", ?, ?, ?, ?, 'RESIDENTIAL', 850.00, 'CARPET', ?, '2020-21', ?, ?, ?, ?, ARRAY[]::varchar[], 500.00, 'SIMPLE_INTEREST', 12.00, 0, 0)", bills);
        jdbc.batchUpdate("insert into flat_due (id, society_id, " + AUDIT + ", flat_id, kind, bill_id, bill_number, due_date, charges, outstanding) values (?, ?, " + NOW
                + ", ?, 'BILL', ?, ?, ?, 500.00, 500.00)", dues);
        List<Object[]> openings = new ArrayList<>();
        List<Object[]> credits = new ArrayList<>();
        LocalDate asOn = month.minusDays(1);
        for (int i = FLATS / 2; i < FLATS / 2 + FLATS / 4; i++) {
            UUID opening = UUID.randomUUID();
            openings.add(new Object[] {opening, society, flatIds.get(i)});
            credits.add(new Object[] {UUID.randomUUID(), society, flatIds.get(i), opening, asOn});
        }
        jdbc.batchUpdate("insert into opening_balance (id, society_id, " + AUDIT + ", flat_id, kind, amount) values (?, ?, " + NOW + ", ?, 'ADVANCE', 100.00)", openings);
        jdbc.batchUpdate("insert into flat_credit (id, society_id, " + AUDIT + ", flat_id, kind, opening_balance_id, received_on, amount, remaining)"
                + " values (?, ?, " + NOW + ", ?, 'OPENING', ?, ?, 100.00, 100.00)", credits);
    }
}
