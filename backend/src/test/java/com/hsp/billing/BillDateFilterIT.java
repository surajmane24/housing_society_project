package com.hsp.billing;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.ResultActions;

/** F-012 AC-4.2, AC-4.3, E11: the bills list by bill date. The billing month stays another filter. */
class BillDateFilterIT extends OneTimeSupport {

    private static final YearMonth NOV = YearMonth.of(2026, 11);

    private ResultActions list(String query) throws Exception {
        return api.get(admin, "/api/v1/bills?" + query);
    }

    private void finds(String query, int bills, String liveTotal, String outstanding) throws Exception {
        list(query).andExpect(status().isOk()).andExpect(jsonPath("$.totalItems").value(bills)).andExpect(jsonPath("$.liveTotal").value(liveTotal))
                .andExpect(jsonPath("$.outstandingTotal").value(outstanding));
    }

    @Test
    void theNovemberBillsMadeInDecemberCountInDecember() throws Exception {
        society("BD", 2, "1000.10", LocalDate.of(2026, 11, 30), NOV, OFF);
        useCharges();
        charges.issue(admin, ChargesApi.fixed("Water tank", "250.05", LocalDate.of(2026, 12, 15), flats.get(0))); // one-time, dated 30-Nov
        day(LocalDate.of(2026, 12, 2));
        run(NOV);
        assertThat(owner.queryForList("select distinct bill_date::text from bill where society_id = ? and kind = 'MONTHLY'", String.class, societyId())).containsExactly("2026-12-02");

        finds("billDateFrom=2026-12-01&billDateTo=2026-12-31", 2, "2000.20", "2000.20");
        finds("billDateFrom=2026-11-01&billDateTo=2026-11-30", 1, "250.05", "250.05");
        finds("billDateFrom=2026-12-02&billDateTo=2026-12-02", 2, "2000.20", "2000.20"); // both ends are included
        finds("billDateFrom=2026-12-03", 0, "0.00", "0.00");
        finds("billDateTo=2026-12-01", 1, "250.05", "250.05");
        finds("billDateFrom=2026-11-01&billDateTo=2026-12-31&kind=MONTHLY", 2, "2000.20", "2000.20");
        finds("month=2026-11", 3, "2250.25", "2250.25"); // the billing month finds all three, as before
        finds("month=2026-11&billDateFrom=2026-12-01", 2, "2000.20", "2000.20");

        // paid: only the outstanding sum goes down; cancelled: gone from both sums, still in the list
        pay(flats.get(0), "250.05", "UPI0000077");
        finds("billDateFrom=2026-11-01&billDateTo=2026-12-31", 3, "2250.25", "2000.20");
        String cancelled = billId(flats.get(1), NOV);
        api.post(admin, "/api/v1/bills/" + cancelled + "/cancel", "{\"reason\":\"Wrong amount\",\"version\":0}").andExpect(status().isOk());
        finds("billDateFrom=2026-12-01&billDateTo=2026-12-31", 2, "1000.10", "1000.10");
        finds("billDateFrom=2026-12-01&billDateTo=2026-12-31&status=ISSUED", 1, "1000.10", "1000.10");
    }

    @Test
    void daysThatAreNoRangeAreRefused() throws Exception {
        society("BE", 1, "100.00", LocalDate.of(2026, 12, 23), YearMonth.of(2026, 12), OFF);
        for (List<String> bad : List.of(List.of("billDateFrom=2026-12-02&billDateTo=2026-12-01", "billDateTo"), List.of("billDateFrom=1999-12-31", "billDateFrom"), List.of("billDateTo=2100-01-01", "billDateTo"),
                List.of("billDateFrom=%2B999999999-01-01", "billDateFrom"))) {
            list(bad.get(0)).andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("VALIDATION_FAILED")).andExpect(jsonPath("$.fieldErrors.length()").value(1))
                    .andExpect(jsonPath("$.fieldErrors[0].field").value(bad.get(1))).andExpect(jsonPath("$.fieldErrors[0].message").isNotEmpty());
        }
        list("billDateFrom=2026-13-01").andExpect(status().isBadRequest());
        list("billDateFrom=yesterday").andExpect(status().isBadRequest());
    }
}
