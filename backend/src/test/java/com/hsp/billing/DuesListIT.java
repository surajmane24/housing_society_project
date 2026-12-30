package com.hsp.billing;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.billing.dto.DuesExportRow;
import com.hsp.billing.dto.DuesFilter;
import com.hsp.billing.dto.DuesOverview;
import com.hsp.billing.dto.DuesOverview.BandRow;
import com.hsp.billing.dto.DuesOverview.FlatsAndAmount;
import com.hsp.billing.dto.DuesTotals;
import com.hsp.billing.dto.OverdueBand;
import com.hsp.billing.service.DuesListService;
import com.hsp.common.security.Role;
import com.hsp.common.tenancy.SocietyContext;
import com.hsp.common.testsupport.AbstractIntegrationTest;
import com.hsp.common.testsupport.OwnerJdbc;
import com.hsp.common.testsupport.TestLogin;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import com.hsp.people.entity.Member;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Sort;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

/** F-005 US-9 (AC-9.1 to 9.5): the dues list with its filters, totals and the overdue boundary. */
class DuesListIT extends AbstractIntegrationTest {

    static final LocalDate TODAY = LocalDate.now(ZoneId.of("Asia/Kolkata"));
    @Autowired MockMvc mvc;
    @Autowired TestLogin login;
    @Autowired DuesListService dues;
    final JdbcTemplate owner = OwnerJdbc.template();

    record S(LoggedIn admin, PaymentsApi api, String wing, String f1, String f2, String f3) {}

    /** Three flats of one wing; every flat has a bill of 2,337.50 (this month). */
    S society(String code) throws Exception {
        LoggedIn admin = login.active(Set.of(Role.SOCIETY_ADMIN));
        PaymentsApi api = new PaymentsApi(mvc);
        String wing = api.wing(admin, code);
        String f1 = api.flat(admin, wing, "1");
        String f2 = api.flat(admin, wing, "2");
        String f3 = api.flat(admin, wing, "3");
        api.head(admin, "Maintenance", "PER_SQFT", "ALL_FLATS", 1, "2.75", null, null);
        BillsApiSupport.settings(api, admin);
        BillsApiSupport.generate(api, admin);
        return new S(admin, api, wing, f1, f2, f3);
    }

    void dueDays(String flat, int daysOverdue) {
        owner.update("update flat_due set due_date = ? where flat_id = ?::uuid", TODAY.minusDays(daysOverdue), flat);
    }

    @Test
    void listShowsOneRowPerFlatWithDuesHighestFirstAndTotals() throws Exception {
        S s = society("DA");
        s.api().pay(s.admin(), PaymentsApi.upi(s.f2(), "1000.00", "DUES0000002")).andExpect(status().isCreated());
        dueDays(s.f1(), 10);
        s.api().get(s.admin(), "/api/v1/dues").andExpect(status().isOk()).andExpect(jsonPath("$.items.length()").value(3)).andExpect(jsonPath("$.totalItems").value(3))
                .andExpect(jsonPath("$.items[0].flatLabel").value("DA-1")).andExpect(jsonPath("$.items[0].totalDues").value("2337.50")).andExpect(jsonPath("$.items[0].overdueAmount").value("2337.50"))
                .andExpect(jsonPath("$.items[0].daysOverdue").value(10)).andExpect(jsonPath("$.items[0].oldestDueDate").value(TODAY.minusDays(10).toString()))
                .andExpect(jsonPath("$.items[0].openingDues").value("0.00")).andExpect(jsonPath("$.items[0].billsOutstanding").value("2337.50"))
                .andExpect(jsonPath("$.items[2].flatLabel").value("DA-2")).andExpect(jsonPath("$.items[2].totalDues").value("1337.50"))
                .andExpect(jsonPath("$.totalDues").value("6012.50")).andExpect(jsonPath("$.totalOverdue").value("2337.50")).andExpect(jsonPath("$.totalAdvance").value("0.00"));
        s.api().get(s.admin(), "/api/v1/dues?sort=flatLabel,asc").andExpect(jsonPath("$.items[0].flatLabel").value("DA-1")).andExpect(jsonPath("$.items[1].flatLabel").value("DA-2"));
        s.api().get(s.admin(), "/api/v1/dues?sort=flatLabel,desc&size=1&page=1").andExpect(jsonPath("$.items[0].flatLabel").value("DA-2")).andExpect(jsonPath("$.totalItems").value(3));
        s.api().get(s.admin(), "/api/v1/dues?sort=daysOverdue,desc").andExpect(jsonPath("$.items[0].flatLabel").value("DA-1"));
        // B-043 (AC-B043.3): the account of a flat says for each due whether something of it is paid
        s.api().get(s.admin(), "/api/v1/flat-accounts/" + s.f2()).andExpect(jsonPath("$.dues[0].paymentStatus").value("PARTLY_PAID")).andExpect(jsonPath("$.dues[0].overdue").value(false));
        s.api().get(s.admin(), "/api/v1/flat-accounts/" + s.f3()).andExpect(jsonPath("$.dues[0].paymentStatus").value("UNPAID"));
        s.api().get(s.admin(), "/api/v1/dues?sort=nonsense,desc").andExpect(status().isBadRequest());
    }

    @Test
    void filtersAndTheBandEdges() throws Exception {
        S s = society("DB");
        dueDays(s.f1(), 30);
        dueDays(s.f2(), 31);
        dueDays(s.f3(), 0);
        s.api().get(s.admin(), "/api/v1/dues?band=D1_30").andExpect(jsonPath("$.items.length()").value(1)).andExpect(jsonPath("$.items[0].flatLabel").value("DB-1"));
        s.api().get(s.admin(), "/api/v1/dues?band=D31_60").andExpect(jsonPath("$.items.length()").value(1)).andExpect(jsonPath("$.items[0].flatLabel").value("DB-2"));
        s.api().get(s.admin(), "/api/v1/dues?overdueOnly=true").andExpect(jsonPath("$.totalItems").value(2));
        for (int[] e : new int[][] {{60, 1}, {61, 2}, {90, 2}, {91, 3}}) {
            dueDays(s.f1(), e[0]);
            String band = switch (e[1]) {
                case 1 -> "D31_60";
                case 2 -> "D61_90";
                default -> "OVER_90";
            };
            s.api().get(s.admin(), "/api/v1/dues?band=" + band + "&search=db-1").andExpect(jsonPath("$.totalItems").value(1)).andExpect(jsonPath("$.items[0].daysOverdue").value(e[0]));
        }
        s.api().get(s.admin(), "/api/v1/dues?band=D1_30&search=DB-1").andExpect(jsonPath("$.totalItems").value(0));
        s.api().get(s.admin(), "/api/v1/dues?wingId=" + s.wing()).andExpect(jsonPath("$.totalItems").value(3));
        s.api().get(s.admin(), "/api/v1/dues?wingId=" + java.util.UUID.randomUUID()).andExpect(jsonPath("$.totalItems").value(0));
        s.api().get(s.admin(), "/api/v1/dues?search=DB2").andExpect(jsonPath("$.items[0].flatLabel").value("DB-2"));
        s.api().get(s.admin(), "/api/v1/dues?band=SOMETHING").andExpect(status().isBadRequest());
    }

    @Test
    void totalsFollowTheFilterNotThePage() throws Exception {
        S s = society("DC");
        dueDays(s.f1(), 5);
        dueDays(s.f2(), 5);
        dueDays(s.f3(), 0);
        s.api().get(s.admin(), "/api/v1/dues?overdueOnly=true&size=1").andExpect(jsonPath("$.items.length()").value(1)).andExpect(jsonPath("$.totalItems").value(2))
                .andExpect(jsonPath("$.totalDues").value("4675.00")).andExpect(jsonPath("$.totalOverdue").value("4675.00"));
        s.api().get(s.admin(), "/api/v1/dues?size=1").andExpect(jsonPath("$.totalDues").value("7012.50")).andExpect(jsonPath("$.totalOverdue").value("4675.00"));
    }

    @Test
    void aFlatIsOverdueFromTheDayAfterTheDueDateAndOpeningDuesFromTheDayAfterAsOn() throws Exception {
        S s = society("DD");
        dueDays(s.f1(), 0);
        s.api().get(s.admin(), "/api/v1/dues?search=DD-1").andExpect(jsonPath("$.items[0].overdueAmount").value("0.00")).andExpect(jsonPath("$.items[0].daysOverdue").value(0));
        dueDays(s.f1(), 1);
        s.api().get(s.admin(), "/api/v1/dues?search=DD-1").andExpect(jsonPath("$.items[0].overdueAmount").value("2337.50")).andExpect(jsonPath("$.items[0].daysOverdue").value(1));
        // opening dues: as on yesterday is overdue today; as on today is not (the date must be before the first billing month, so use a society without a first month)
        LoggedIn admin = login.active(Set.of(Role.SOCIETY_ADMIN));
        PaymentsApi api = new PaymentsApi(mvc);
        String f = api.flat(admin, api.wing(admin, "DE"), "1");
        String asOn = TODAY.minusDays(1).toString();
        api.put(admin, "/api/v1/opening-balances", OpeningBalancesIT.body(asOn, null, OpeningBalancesIT.row(f, "100.00", null, null))).andExpect(status().isOk());
        api.get(admin, "/api/v1/dues").andExpect(jsonPath("$.items[0].openingDues").value("100.00")).andExpect(jsonPath("$.items[0].overdueAmount").value("100.00"))
                .andExpect(jsonPath("$.items[0].daysOverdue").value(1));
        api.put(admin, "/api/v1/opening-balances", OpeningBalancesIT.body(TODAY.toString(), 0L)).andExpect(status().isOk());
        api.get(admin, "/api/v1/dues").andExpect(jsonPath("$.items[0].overdueAmount").value("0.00")).andExpect(jsonPath("$.items[0].daysOverdue").value(0));
    }

    @Test
    void advanceViewListsFlatsThatPaidAhead() throws Exception {
        S s = society("DF");
        s.api().pay(s.admin(), PaymentsApi.upi(s.f3(), "3000.00", "ADVANCE0003")).andExpect(status().isCreated());
        s.api().get(s.admin(), "/api/v1/dues?view=ADVANCE").andExpect(jsonPath("$.totalItems").value(1)).andExpect(jsonPath("$.items[0].flatLabel").value("DF-3"))
                .andExpect(jsonPath("$.items[0].advance").value("662.50")).andExpect(jsonPath("$.totalAdvance").value("662.50"));
        s.api().get(s.admin(), "/api/v1/dues").andExpect(jsonPath("$.totalItems").value(2)).andExpect(jsonPath("$.totalAdvance").value("0.00"));
    }

    /** F-012: the figures and the file use the rows of the list, also without a page. AC-6.5: no owner is an empty name, and a sold flat is there once, with the owner of now. */
    @Test
    void theSummaryTheOverviewAndTheRowsForAFileAreTheListWithoutAPage() throws Exception {
        S s = society("DH");
        dueDays(s.f1(), 30);
        dueDays(s.f2(), 95);
        dueDays(s.f3(), 0);
        Member before = BillsApiSupport.person(login, s.admin(), "Asha Rao", Role.OWNER);
        Member now = BillsApiSupport.person(login, s.admin(), "Ravi Kale", Role.OWNER);
        BillsApiSupport.addOwner(s.api(), s.admin(), s.f1(), before);
        owner.update("update flat_link set moved_in_on = null, moved_out_on = current_date, end_reason = 'TRANSFER' where flat_id = ?::uuid", s.f1());
        BillsApiSupport.addOwner(s.api(), s.admin(), s.f1(), now);
        SocietyContext.runAs(s.admin().society().getId(), () -> {
            assertThat(dues.summary(DuesFilter.ALL_DUES)).isEqualTo(new DuesTotals(3, new BigDecimal("7012.50"), new BigDecimal("4675.00"), new BigDecimal("0.00")));
            assertThat(dues.summary(DuesFilter.OVERDUE)).isEqualTo(new DuesTotals(2, new BigDecimal("4675.00"), new BigDecimal("4675.00"), new BigDecimal("0.00")));
            DuesOverview o = dues.overview();
            assertThat(o.total()).isEqualTo(new FlatsAndAmount(3, new BigDecimal("7012.50")));
            assertThat(o.overdue()).isEqualTo(new FlatsAndAmount(2, new BigDecimal("4675.00")));
            assertThat(o.advance()).isEqualTo(new FlatsAndAmount(0, new BigDecimal("0.00")));
            assertThat(o.bands()).containsExactly(new BandRow(OverdueBand.D1_30, 1, new BigDecimal("2337.50")), new BandRow(OverdueBand.D31_60, 0, new BigDecimal("0.00")),
                    new BandRow(OverdueBand.D61_90, 0, new BigDecimal("0.00")), new BandRow(OverdueBand.OVER_90, 1, new BigDecimal("2337.50")));
            List<DuesExportRow> rows = dues.all(DuesFilter.ALL_DUES, Sort.by(Sort.Order.desc("daysOverdue")));
            assertThat(rows).extracting(DuesExportRow::flatLabel, DuesExportRow::wing, DuesExportRow::primaryOwnerName, DuesExportRow::daysOverdue)
                    .containsExactly(tuple("DH-2", "DH", null, 95), tuple("DH-1", "DH", "Ravi Kale", 30), tuple("DH-3", "DH", null, 0));
            assertThat(rows.get(0).totalDues()).isEqualTo(new BigDecimal("2337.50"));
            return null;
        });
        owner.update("update wing set name = 'Rose wing' where id = ?::uuid", s.wing());
        SocietyContext.runAs(s.admin().society().getId(), () -> {
            assertThat(dues.all(DuesFilter.OVERDUE, Sort.unsorted())).extracting(DuesExportRow::wing).containsExactly("Rose wing", "Rose wing");
            return null;
        });
    }

    @Test
    void anotherSocietyAndOtherRolesSeeNothing() throws Exception {
        S s = society("DG");
        LoggedIn other = login.active(Set.of(Role.SOCIETY_ADMIN));
        s.api().get(other, "/api/v1/dues").andExpect(jsonPath("$.totalItems").value(0));
        LoggedIn owner1 = login.active(Set.of(Role.OWNER));
        s.api().get(owner1, "/api/v1/dues").andExpect(status().isForbidden());
        assertThat(s.f1()).isNotBlank();
    }
}
