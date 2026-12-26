package com.hsp.expense;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.common.testsupport.TestLogin.LoggedIn;
import com.hsp.common.time.FinancialYear;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;

/** F-012 E12: the expenses list of a financial year, the list behind the figures of the year report. */
class ExpenseFinancialYearFilterIT extends ExpenseApiSupport {

    private void on(LoggedIn who, LocalDate day, String amount) throws Exception {
        db.update("update expense set expense_date = ? where id = ?::uuid", day, expense(who, "amount", amount, "category", "WATER"));
    }

    @Test
    void aYearFromAprilToMarch() throws Exception {
        LoggedIn a = treasurer();
        LocalDate first = FinancialYear.firstDay(today()).minusYears(1);
        String year = FinancialYear.of(first);
        on(a, first.minusDays(1), "1.00");
        on(a, first, "20.10");
        on(a, first.plusYears(1).minusDays(1), "300.20");
        on(a, first.plusYears(1), "4000.00");
        fetch(a, API + "?size=1&financialYear=" + year).andExpect(status().isOk()).andExpect(jsonPath("$.totalItems").value(2)).andExpect(jsonPath("$.countedTotal").value("320.30"));
        fetch(a, API + "?category=LIFT&financialYear=" + year).andExpect(jsonPath("$.totalItems").value(0)).andExpect(jsonPath("$.countedTotal").value("0.00"));
        fetch(a, API).andExpect(jsonPath("$.totalItems").value(4));
    }

    @Test
    void oneValidPeriod() throws Exception {
        LoggedIn a = treasurer();
        String year = FinancialYear.of(today());
        invalid(send(a, get(API).param("financialYear", year).param("month", "2026-12")), "financialYear");
        for (String bad : new String[] {"1999-00", "2098-99", "2026-28", "2026", "x"}) {
            invalid(send(a, get(API).param("financialYear", bad)), "financialYear");
        }
        invalid(send(a, get(API).param("financialYear", "x").param("search", "y")), "search", "financialYear");
    }
}
