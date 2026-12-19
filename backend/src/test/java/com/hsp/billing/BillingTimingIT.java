package com.hsp.billing;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.common.security.Role;
import com.hsp.common.testsupport.AbstractIntegrationTest;
import com.hsp.common.testsupport.OwnerJdbc;
import com.hsp.common.testsupport.TestLogin;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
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
        List<UUID> flatIds = insertSociety(society);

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
        api.put(admin, "/api/v1/billing-settings", "{\"autoBilling\":false,\"firstBillingMonth\":\"" + BillRunIT.now() + "\",\"billDay\":1,\"dueDays\":15,\"billNote\":null,\"version\":null}")
                .andExpect(status().isOk());

        long t0 = System.nanoTime();
        String preview = api.get(admin, "/api/v1/bill-runs/preview?month=" + BillRunIT.now()).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        long previewMs = (System.nanoTime() - t0) / 1_000_000;
        int toBill = com.jayway.jsonpath.JsonPath.read(preview, "$.flatsToBill");
        int skipped = com.jayway.jsonpath.JsonPath.read(preview, "$.flatsSkipped");
        assertThat(toBill + skipped).isEqualTo(FLATS);

        long t1 = System.nanoTime();
        String run = api.post(admin, "/api/v1/bill-runs", "{\"month\":\"" + BillRunIT.now() + "\"}").andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        long generateMs = (System.nanoTime() - t1) / 1_000_000;
        int made = com.jayway.jsonpath.JsonPath.read(run, "$.billsMade");

        log.info("BillingTimingIT: {} flats, preview {} ms, generate {} ms, bills {}, skipped {}", FLATS, previewMs, generateMs, made, skipped);
        System.out.printf("BillingTimingIT: %d flats, preview %d ms, generate %d ms, bills %d, skipped %d%n", FLATS, previewMs, generateMs, made, skipped);
        assertThat(made).isEqualTo(FLATS - skipped).isEqualTo(toBill);
        assertThat(jdbc.queryForList("select number_in_year from bill where society_id = ? order by number_in_year", Integer.class, society))
                .hasSize(made).first().isEqualTo(1);
        assertThat(jdbc.queryForObject("select max(number_in_year) from bill where society_id = ?", Integer.class, society)).isEqualTo(made);
        assertThat(previewMs).as("preview within 30 s (AC-8.4)").isLessThan(30_000);
        assertThat(generateMs).as("generate within 60 s (AC-9.8)").isLessThan(60_000);
    }

    /** One wing, 2,000 flats (the first 100 commercial), an owner each and a tenant in 400 of them; returns the flat ids in order. */
    private List<UUID> insertSociety(UUID society) {
        UUID wing = UUID.randomUUID();
        jdbc.update("insert into wing (id, society_id, " + AUDIT + ", code) values (?, ?, " + NOW + ", 'TM')", wing, society);
        List<UUID> flats = new ArrayList<>();
        List<Object[]> flatRows = new ArrayList<>();
        List<Object[]> personRows = new ArrayList<>();
        List<Object[]> memberRows = new ArrayList<>();
        List<Object[]> tenancyRows = new ArrayList<>();
        List<Object[]> linkRows = new ArrayList<>();
        long mobile = 6_100_000_000L; // outside the 9xxxxxxxxx range of TestLogin.randomMobile(), so no collision with random numbers
        LocalDate movedIn = LocalDate.of(2020, 1, 1);
        for (int i = 0; i < FLATS; i++) {
            UUID flat = UUID.randomUUID();
            flats.add(flat);
            flatRows.add(new Object[] {flat, society, wing, String.valueOf(i + 1), i % 40, i < COMMERCIAL ? "SHOP" : "TWO_BHK", i < COMMERCIAL ? "COMMERCIAL" : "RESIDENTIAL",
                    java.math.BigDecimal.valueOf(500 + i % 700, 0).setScale(2)});
            UUID ownerPerson = UUID.randomUUID();
            UUID ownerMember = UUID.randomUUID();
            personRows.add(new Object[] {ownerPerson, "Owner " + i, "+91" + mobile++});
            memberRows.add(new Object[] {ownerMember, society, ownerPerson, "OWNER"});
            linkRows.add(new Object[] {UUID.randomUUID(), society, flat, ownerMember, null, "OWNER", "OWNER", true, movedIn});
            if (i >= COMMERCIAL && i < COMMERCIAL + TENANCIES) {
                UUID tenancy = UUID.randomUUID();
                UUID tenantPerson = UUID.randomUUID();
                UUID tenantMember = UUID.randomUUID();
                tenancyRows.add(new Object[] {tenancy, society, flat, movedIn});
                personRows.add(new Object[] {tenantPerson, "Tenant " + i, "+91" + mobile++});
                memberRows.add(new Object[] {tenantMember, society, tenantPerson, "TENANT"});
                linkRows.add(new Object[] {UUID.randomUUID(), society, flat, tenantMember, tenancy, "TENANT", "TENANT", true, movedIn});
            }
        }
        jdbc.batchUpdate("insert into flat (id, society_id, " + AUDIT + ", wing_id, number, floor, type, use, area, owner_lives_here) values (?, ?, " + NOW + ", ?, ?, ?, ?, ?, ?, true)", flatRows);
        jdbc.batchUpdate("insert into person (id, " + AUDIT + ", name, mobile) values (?, " + NOW + ", ?, ?)", personRows);
        jdbc.batchUpdate("insert into society_member (id, society_id, " + AUDIT + ", person_id, roles, status, invited_at, roles_follow_links)"
                + " values (?, ?, " + NOW + ", ?, ARRAY[?]::varchar[], 'ACTIVE', now(), true)", memberRows);
        jdbc.batchUpdate("insert into tenancy (id, society_id, " + AUDIT + ", flat_id, moved_in_on) values (?, ?, " + NOW + ", ?, ?)", tenancyRows);
        jdbc.batchUpdate("insert into flat_link (id, society_id, " + AUDIT + ", flat_id, member_id, tenancy_id, relation, household, is_primary, moved_in_on)"
                + " values (?, ?, " + NOW + ", ?, ?, ?, ?, ?, ?, ?)", linkRows);
        assertThat(jdbc.queryForObject("select count(*) from flat where society_id = ?", Integer.class, society)).isEqualTo(FLATS);
        return flats;
    }
}
