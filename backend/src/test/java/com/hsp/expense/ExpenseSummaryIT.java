package com.hsp.expense;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.common.security.Role;
import com.hsp.common.testsupport.MutableClock;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/** F-007 US-7: where the money went (E8). */
class ExpenseSummaryIT extends ExpenseApiSupport {

    @Autowired MutableClock time;

    @AfterEach
    void backToToday() {
        time.reset();
    }

    /** The clock first, then the login: tokens are made by this clock. */
    private LoggedIn treasurerOn(LocalDate day) {
        time.setToday(day);
        return treasurer();
    }

    private String spent(LoggedIn who, String date, String category, String amount) throws Exception {
        return expense(who, "expenseDate", date, "category", category, "amount", amount);
    }

    private String summary(LoggedIn who, String month) throws Exception {
        return fetch(who, "/api/v1/expense-summary?month=" + month).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
    }

    private static <T> T at(String json, String path) {
        return com.jayway.jsonpath.JsonPath.read(json, path);
    }

    /** AC-7.1: the example of the requirements. */
    @Test
    void december() throws Exception {
        LoggedIn a = treasurerOn(LocalDate.of(2026, 12, 31));
        spent(a, "2026-12-20", "SECURITY", "45000.00");
        spent(a, "2026-12-01", "ELECTRICITY", "10000.25");
        spent(a, "2026-12-31", "ELECTRICITY", "8450.50");
        cancel(a, spent(a, "2026-12-05", "LIFT", "77.00"), 0, "typed twice").andExpect(status().isOk());
        fetch(a, "/api/v1/expense-summary").andExpect(status().isOk()).andExpect(jsonPath("$.month").value("2026-12")).andExpect(jsonPath("$.rows.length()").value(2))
                .andExpect(jsonPath("$.rows[0].category").value("ELECTRICITY")).andExpect(jsonPath("$.rows[0].count").value(2)).andExpect(jsonPath("$.rows[0].amount").value("18450.75"))
                .andExpect(jsonPath("$.rows[1].category").value("SECURITY")).andExpect(jsonPath("$.rows[1].count").value(1)).andExpect(jsonPath("$.rows[1].amount").value("45000.00"))
                .andExpect(jsonPath("$.total.count").value(3)).andExpect(jsonPath("$.total.amount").value("63450.75")).andExpect(jsonPath("$.waiting.count").value(0))
                .andExpect(jsonPath("$.waiting.amount").value("0.00"));
        // AC-7.4: the list behind a row has the same sum
        fetch(a, API + "?month=2026-12&category=ELECTRICITY&status=RECORDED&status=APPROVED").andExpect(jsonPath("$.countedTotal").value("18450.75")).andExpect(jsonPath("$.totalItems").value(2));
    }

    /** AC-7.2. */
    @Test
    void waitingApart() throws Exception {
        LoggedIn a = treasurerOn(LocalDate.of(2026, 12, 31));
        LoggedIn b = colleague(a, "Ravi Kale", Role.SOCIETY_ADMIN);
        approval(a, true);
        spent(a, "2026-12-10", "WATER", "12500.00");
        spent(a, "2026-11-10", "WATER", "1.00");
        decided(spent(a, "2026-12-11", "WATER", "300.00"), "APPROVED", b);
        decided(spent(a, "2026-12-12", "WATER", "44.00"), "REJECTED", b);
        String s = summary(a, "2026-12");
        assertThat(ExpenseSummaryIT.<Map<String, Object>>at(s, "$.waiting")).containsEntry("count", 1).containsEntry("amount", "12500.00");
        assertThat(ExpenseSummaryIT.<Map<String, Object>>at(s, "$.total")).containsEntry("count", 1).containsEntry("amount", "300.00");
        assertThat((String) at(s, "$.financialYear.total")).isEqualTo("300.00");
    }

    /** AC-7.3: twelve months, April to March. */
    @Test
    void financialYear() throws Exception {
        LoggedIn a = treasurerOn(LocalDate.of(2026, 12, 31));
        spent(a, "2026-04-01", "WATER", "1.10");
        spent(a, "2026-08-31", "LIFT", "2.20");
        spent(a, "2026-12-31", "LIFT", "3.30");
        spent(a, "2026-03-31", "LIFT", "50.00");
        String s = summary(a, "2026-12");
        assertThat((String) at(s, "$.financialYear.label")).isEqualTo("2026-27");
        assertThat((List<String>) at(s, "$.financialYear.months[*].month")).containsExactly("2026-04", "2026-05", "2026-06", "2026-07", "2026-08", "2026-09", "2026-10", "2026-11", "2026-12",
                "2027-01", "2027-02", "2027-03");
        assertThat((List<String>) at(s, "$.financialYear.months[*].amount")).containsExactly("1.10", "0.00", "0.00", "0.00", "2.20", "0.00", "0.00", "0.00", "3.30", "0.00", "0.00", "0.00");
        assertThat((String) at(s, "$.financialYear.total")).isEqualTo("6.60");
        String march = summary(a, "2026-03");
        assertThat((String) at(march, "$.financialYear.label")).isEqualTo("2025-26");
        assertThat((String) at(march, "$.financialYear.total")).isEqualTo("50.00");
    }

    /** AC-7.5; and a total may be larger than one amount can be. */
    @Test
    void exactSum() throws Exception {
        LoggedIn a = treasurerOn(LocalDate.of(2026, 12, 31));
        for (String amount : new String[] {"0.10", "0.20", "1234.56"}) {
            spent(a, "2026-12-01", "OTHER", amount);
        }
        assertThat((String) at(summary(a, "2026-12"), "$.rows[0].amount")).isEqualTo("1234.86");
        spent(a, "2026-12-01", "OTHER", "99999999.99");
        spent(a, "2026-12-01", "LIFT", "99999999.99");
        String s = summary(a, "2026-12");
        assertThat((String) at(s, "$.total.amount")).isEqualTo("200001234.84");
        assertThat((String) at(s, "$.financialYear.total")).isEqualTo("200001234.84");
    }

    /** AC-7.6: only the expense date counts, not the day of typing. */
    @Test
    void monthAndYearEdges() throws Exception {
        LoggedIn a = treasurerOn(LocalDate.of(2027, 1, 2));
        spent(a, "2026-12-31", "WATER", "10.00");
        assertThat((String) at(summary(a, "2026-12"), "$.total.amount")).isEqualTo("10.00");
        assertThat((List<?>) at(summary(a, "2027-01"), "$.rows")).isEmpty();
        LoggedIn b = treasurerOn(LocalDate.of(2027, 4, 1));
        spent(b, "2027-03-31", "WATER", "20.00");
        spent(b, "2027-04-01", "WATER", "30.00");
        String march = summary(b, "2027-03");
        assertThat((String) at(march, "$.financialYear.label")).isEqualTo("2026-27");
        assertThat((String) at(march, "$.financialYear.total")).isEqualTo("20.00");
        fetch(b, "/api/v1/expense-summary").andExpect(jsonPath("$.month").value("2027-04")).andExpect(jsonPath("$.financialYear.label").value("2027-28"))
                .andExpect(jsonPath("$.financialYear.total").value("30.00"));
    }

    /** AC-4.8. */
    @Test
    void dateMoves() throws Exception {
        LoggedIn a = treasurerOn(LocalDate.of(2027, 1, 5));
        String id = spent(a, "2026-12-31", "WATER", "10.00");
        change(a, id, 0, "expenseDate", "2027-01-02", "amount", "10.00").andExpect(status().isOk());
        assertThat((String) at(summary(a, "2026-12"), "$.total.amount")).isEqualTo("0.00");
        assertThat((String) at(summary(a, "2027-01"), "$.total.amount")).isEqualTo("10.00");
    }

    /** AC-7.8. */
    @Test
    void alwaysCurrent() throws Exception {
        LoggedIn a = treasurerOn(LocalDate.of(2026, 12, 31));
        LoggedIn b = colleague(a, "Ravi Kale", Role.SOCIETY_ADMIN);
        String id = spent(a, "2026-12-01", "WATER", "10.00");
        assertThat((String) at(summary(a, "2026-12"), "$.total.amount")).isEqualTo("10.00");
        approval(a, true);
        change(a, id, 0, "expenseDate", "2026-12-01", "amount", "11.00").andExpect(status().isOk());
        assertThat((String) at(summary(a, "2026-12"), "$.total.amount")).isEqualTo("0.00");
        assertThat((String) at(summary(a, "2026-12"), "$.waiting.amount")).isEqualTo("11.00");
        decided(id, "APPROVED", b);
        assertThat((String) at(summary(a, "2026-12"), "$.total.amount")).isEqualTo("11.00");
        cancel(b, id, 2, "typed twice").andExpect(status().isOk());
        assertThat((String) at(summary(a, "2026-12"), "$.total.amount")).isEqualTo("0.00");
        assertThat((String) at(summary(a, "2026-12"), "$.waiting.amount")).isEqualTo("0.00");
    }

    @Test
    void wrongMonths() throws Exception {
        LoggedIn a = treasurer();
        invalid(fetch(a, "/api/v1/expense-summary?month=1999-12"), "month");
        invalid(fetch(a, "/api/v1/expense-summary?month=2100-01"), "month");
        fetch(a, "/api/v1/expense-summary?month=2026-13").andExpect(status().isBadRequest());
        fetch(a, "/api/v1/expense-summary?month=2099-12").andExpect(status().isOk());
    }
}
