package com.hsp.expense;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.common.testsupport.TestLogin.LoggedIn;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.ResultActions;

/** F-007 AC-3.7: with 10,000 expenses the list and the summary each answer within 3 seconds, whatever is filtered. */
class ExpenseTimingIT extends ExpenseApiSupport {

    private long millis(String what, java.util.concurrent.Callable<ResultActions> call) throws Exception {
        long t = System.nanoTime();
        call.call().andExpect(status().isOk());
        long ms = (System.nanoTime() - t) / 1_000_000;
        System.out.println("ExpenseTimingIT: 10000 expenses, " + what + " " + ms + " ms");
        assertThat(ms).as(what).isLessThan(3_000);
        return ms;
    }

    @Test
    void tenThousandExpenses() throws Exception {
        LoggedIn a = treasurer();
        UUID society = a.society().getId();
        int n = db.update("insert into expense (id, society_id, created_at, created_by, updated_at, updated_by, expense_date, category, vendor, amount, description, bill_number, status,"
                + " entered_by_member_id, entered_at, request_key, request_hash) select gen_random_uuid(), ?, now(), 'test', now(), 'test', current_date - (i % 365),"
                + " (array['ELECTRICITY','WATER','SECURITY','LIFT','OTHER'])[1 + i % 5], 'Vendor ' || i, 100.01, 'Work number ' || i, 'B/' || i, 'RECORDED', ?, now(), gen_random_uuid(),"
                + " repeat('0', 64) from generate_series(1, 10000) i", society, a.member().getId());
        assertThat(n).isEqualTo(10_000);
        fetch(a, API).andExpect(jsonPath("$.totalItems").value(10_000)).andExpect(jsonPath("$.countedTotal").value("1000100.00"));
        millis("list, all months", () -> fetch(a, API + "?size=100"));
        millis("list, last page by amount", () -> fetch(a, API + "?size=100&page=99&sort=amount,asc"));
        millis("list, search", () -> fetch(a, API + "?search=number%209&status=RECORDED&category=OTHER"));
        millis("summary", () -> fetch(a, "/api/v1/expense-summary"));
    }
}
