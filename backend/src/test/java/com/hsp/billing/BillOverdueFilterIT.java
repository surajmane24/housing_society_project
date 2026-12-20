package com.hsp.billing;

import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDate;
import java.time.YearMonth;
import org.junit.jupiter.api.Test;

/** F-005 AC-7.2: the committee bills list can be filtered to the Overdue bills (BR-6: outstanding and the due date is before today). */
class BillOverdueFilterIT extends TimeTravelSupport {

    @Test
    void overdueFilterKeepsOnlyTheBillsThatAreOutstandingAfterTheirDueDate() throws Exception {
        society("OD", 2, "3837.50", LocalDate.of(2026, 11, 30), YearMonth.of(2026, 12), null);
        day(LocalDate.of(2026, 12, 1));
        run(YearMonth.of(2026, 12)); // due 16-Dec
        day(LocalDate.of(2026, 12, 16)); // the due date itself is not overdue
        api.get(admin, "/api/v1/bills?overdue=true").andExpect(status().isOk()).andExpect(jsonPath("$.totalItems").value(0));
        day(LocalDate.of(2026, 12, 17));
        api.get(admin, "/api/v1/bills?overdue=true").andExpect(jsonPath("$.totalItems").value(2)).andExpect(jsonPath("$.outstandingTotal").value("7675.00"));
        pay(flats.get(0), "1000.00", "ODPART00001"); // partly paid is still overdue
        api.get(admin, "/api/v1/bills?overdue=true").andExpect(jsonPath("$.totalItems").value(2)).andExpect(jsonPath("$.outstandingTotal").value("6675.00"));
        api.get(admin, "/api/v1/bills?overdue=true&paymentStatus=PARTLY_PAID").andExpect(jsonPath("$.totalItems").value(1));
        api.get(admin, "/api/v1/bills?overdue=true&paymentStatus=UNPAID").andExpect(jsonPath("$.totalItems").value(1));
        pay(flats.get(0), "2837.50", "ODFULL00001"); // paid in full: no longer overdue
        api.get(admin, "/api/v1/bills?overdue=true").andExpect(jsonPath("$.totalItems").value(1)).andExpect(jsonPath("$.items[0].overdue").value(true));
        // without the filter both bills are listed; false or absent means no filter
        api.get(admin, "/api/v1/bills").andExpect(jsonPath("$.totalItems").value(2));
        api.get(admin, "/api/v1/bills?overdue=false").andExpect(jsonPath("$.totalItems").value(2));
    }
}
