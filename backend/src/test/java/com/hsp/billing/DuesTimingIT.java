package com.hsp.billing;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.common.security.Role;
import com.hsp.common.testsupport.AbstractIntegrationTest;
import com.hsp.common.testsupport.OwnerJdbc;
import com.hsp.common.testsupport.TestLogin;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

/** F-005 AC-9.6: 2,000 flats with 24 unpaid bills each (48,000 dues); the first page of the dues list, with each filter, within 3 seconds. */
class DuesTimingIT extends AbstractIntegrationTest {

    private static final Logger log = LoggerFactory.getLogger(DuesTimingIT.class);
    @Autowired MockMvc mvc;
    @Autowired TestLogin login;
    final JdbcTemplate jdbc = OwnerJdbc.template();
    private static final String AUDIT = "created_at, created_by, updated_at, updated_by";
    private static final String NOW = "now(), 'test', now(), 'test'";

    @Test
    void firstPageOfTheDuesListWithEveryFilterIsFast() throws Exception {
        LoggedIn admin = login.active(Set.of(Role.SOCIETY_ADMIN));
        UUID society = admin.society().getId();
        UUID wing = UUID.randomUUID();
        jdbc.update("insert into wing (id, society_id, " + AUDIT + ", code) values (?, ?, " + NOW + ", 'DT')", wing, society);
        jdbc.update("insert into flat (id, society_id, " + AUDIT + ", wing_id, number, floor, type, use, area, owner_lives_here)"
                + " select gen_random_uuid(), ?, " + NOW + ", ?, g::text, g % 40, 'TWO_BHK', 'RESIDENTIAL', 850.00, true from generate_series(1, 2000) g", society, wing);
        jdbc.update("insert into bill_run (id, society_id, " + AUDIT + ", billing_month, trigger_kind, started_at, finished_at, status, bills_made, total)"
                + " select gen_random_uuid(), ?, " + NOW + ", (date '2025-01-01' + (g || ' month')::interval)::date, 'SYSTEM', now(), now(), 'DONE', 2000, 1000000 from generate_series(0, 23) g", society);
        jdbc.update("insert into bill (id, society_id, " + AUDIT + ", bill_run_id, flat_id, wing_id, flat_label, flat_use, area, area_basis, billing_month, financial_year,"
                + " number_in_year, bill_number, bill_date, due_date, billed_to, total)"
                + " select gen_random_uuid(), ?, " + NOW + ", x.run_id, x.flat_id, ?, 'DT-' || x.number, 'RESIDENTIAL', 850.00, 'CARPET', x.billing_month, '2020-21', x.n,"
                + " '2020-21/' || lpad(x.n::text, 6, '0'), x.billing_month, x.billing_month + 15, ARRAY[]::varchar[], 500.00"
                + " from (select r.id as run_id, f.id as flat_id, f.number, r.billing_month, row_number() over (order by r.billing_month, f.number)::int as n"
                + " from flat f join bill_run r on r.society_id = f.society_id where f.society_id = ?) x", society, wing, society);
        jdbc.update("insert into flat_due (id, society_id, " + AUDIT + ", flat_id, kind, bill_id, bill_number, due_date, charges, outstanding)"
                + " select gen_random_uuid(), ?, " + NOW + ", b.flat_id, 'BILL', b.id, b.bill_number, b.due_date, 500.00, 500.00 from bill b where b.society_id = ?", society, society);
        assertThat(jdbc.queryForObject("select count(*) from flat_due where society_id = ?", Integer.class, society)).isEqualTo(48000);
        PaymentsApi api = new PaymentsApi(mvc);
        for (String filter : new String[] {"", "?overdueOnly=true", "?band=OVER_90", "?search=DT-19", "?view=ADVANCE", "?sort=daysOverdue,desc", "?wingId=" + wing}) {
            long t = System.nanoTime();
            api.get(admin, "/api/v1/dues" + filter).andExpect(status().isOk());
            long ms = (System.nanoTime() - t) / 1_000_000;
            log.info("DuesTimingIT: 2000 flats x 24 bills, filter '{}' took {} ms", filter, ms);
            System.out.printf("DuesTimingIT: filter '%s' %d ms%n", filter, ms);
            assertThat(ms).as("dues list " + filter + " within 3 s (AC-9.6)").isLessThan(3000);
        }
    }
}
