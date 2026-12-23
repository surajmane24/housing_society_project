package com.hsp.expense;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.common.security.Role;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.ResultActions;

/** F-007 US-3: list, search and details (E1, E2). */
class ExpenseListIT extends ExpenseApiSupport {

    private String expenseAt(LoggedIn who, LocalDate date, String vendor, String amount, Object... more) throws Exception {
        String id = expense(who, java.util.stream.Stream.concat(java.util.stream.Stream.of("vendor", vendor, "amount", amount), java.util.Arrays.stream(more)).toArray());
        db.update("update expense set expense_date = ? where id = ?::uuid", date, id);
        return id;
    }

    private static void vendors(ResultActions answer, String... expected) throws Exception {
        answer.andExpect(status().isOk());
        List<String> found = read(answer, "$.items[*].vendor");
        assertThat(found).containsExactly(expected);
    }

    /** AC-3.1, AC-3.2; the sum is that of the filter, not of the page, and only of the counted ones. */
    @Test
    void filtersAndCountedTotal() throws Exception {
        LoggedIn a = treasurer();
        LoggedIn b = colleague(a, "Ravi Kale", Role.SOCIETY_ADMIN);
        fetch(a, API).andExpect(status().isOk()).andExpect(jsonPath("$.items.length()").value(0)).andExpect(jsonPath("$.totalItems").value(0)).andExpect(jsonPath("$.countedTotal").value("0.00"));
        expenseAt(a, LocalDate.of(2026, 11, 30), "Nov Water", "10.10", "category", "WATER");
        expenseAt(a, LocalDate.of(2026, 12, 1), "Dec First", "100.00", "category", "WATER", "fileIds", List.of(pdf(a), pdf(a)));
        expenseAt(a, LocalDate.of(2026, 12, 31), "Dec Last", "20.20", "category", "LIFT", "description", null);
        cancel(a, expenseAt(a, LocalDate.of(2026, 12, 15), "Dec Cancelled", "999.00", "category", "LIFT"), 0, "typed twice").andExpect(status().isOk());
        approval(a, true);
        expenseAt(a, LocalDate.of(2026, 12, 16), "Dec Waiting", "5.00", "category", "WATER");
        decided(expenseAt(a, LocalDate.of(2026, 12, 17), "Dec Approved", "7.00", "category", "WATER"), "APPROVED", b);
        decided(expenseAt(a, LocalDate.of(2026, 12, 18), "Dec Rejected", "8.00", "category", "WATER"), "REJECTED", b);

        ResultActions december = fetch(a, API + "?month=2026-12");
        vendors(december, "Dec Last", "Dec Rejected", "Dec Approved", "Dec Waiting", "Dec Cancelled", "Dec First");
        december.andExpect(jsonPath("$.totalItems").value(6)).andExpect(jsonPath("$.countedTotal").value("127.20")).andExpect(jsonPath("$.items[5].fileCount").value(2))
                .andExpect(jsonPath("$.items[0].fileCount").value(0)).andExpect(jsonPath("$.items[0].amount").value("20.20")).andExpect(jsonPath("$.items[0].category").value("LIFT"))
                .andExpect(jsonPath("$.items[0].status").value("RECORDED")).andExpect(jsonPath("$.items[0].description").doesNotExist())
                .andExpect(jsonPath("$.items[5].description").value("Pump motor rewinding, B wing")).andExpect(jsonPath("$.items[0].expenseDate").value("2026-12-31"));
        fetch(a, API).andExpect(jsonPath("$.totalItems").value(7)).andExpect(jsonPath("$.countedTotal").value("137.30"));
        vendors(fetch(a, API + "?month=2026-12&category=WATER&status=RECORDED&status=APPROVED"), "Dec Approved", "Dec First");
        vendors(fetch(a, API + "?status=WAITING_APPROVAL&status=REJECTED"), "Dec Rejected", "Dec Waiting");
        fetch(a, API + "?status=WAITING_APPROVAL&status=REJECTED").andExpect(jsonPath("$.countedTotal").value("0.00"));
        vendors(fetch(a, API + "?month=2026-10"));
        vendors(fetch(a, API + "?sort=amount,asc&size=2"), "Dec Waiting", "Dec Approved");
        vendors(fetch(a, API + "?sort=amount,asc&size=2&page=3"), "Dec Cancelled");
        fetch(a, API + "?size=1").andExpect(jsonPath("$.countedTotal").value("137.30")).andExpect(jsonPath("$.items.length()").value(1)).andExpect(jsonPath("$.totalItems").value(7));
        vendors(fetch(a, API + "?month=2026-12&sort=expenseDate,asc&size=1"), "Dec First");
    }

    /** AC-3.3. */
    @Test
    void search() throws Exception {
        LoggedIn a = treasurer();
        expense(a, "vendor", "Sharma Electricals", "description", "Pump motor", "billNumber", "SE/118");
        expense(a, "vendor", "Bansal 100% Paints", "description", "First_coat A\\B", "billNumber", null);
        expense(a, "vendor", "शर्मा वॉटर", "description", null, "billNumber", "Z9");
        for (String[] c : new String[][] {{"sharma", "Sharma Electricals"}, {"  PUMP ", "Sharma Electricals"}, {"se/1", "Sharma Electricals"}, {"0%", "Bansal 100% Paints"}, {"t_c", "Bansal 100% Paints"},
                {"a\\b", "Bansal 100% Paints"}, {"शर्मा", "शर्मा वॉटर"}, {"z9", "शर्मा वॉटर"}}) {
            vendors(send(a, get(API).param("search", c[0])), c[1]);
        }
        for (String nothing : new String[] {"%%", "__", "\\\\", "p_m", "004512"}) {
            vendors(send(a, get(API).param("search", nothing)));
        }
        send(a, get(API).param("search", "   ")).andExpect(jsonPath("$.totalItems").value(3));
        send(a, get(API).param("search", "sharma").param("category", "LIFT")).andExpect(jsonPath("$.totalItems").value(0)).andExpect(jsonPath("$.countedTotal").value("0.00"));
    }

    /** Every parameter out of range is a 400, never a 500 and never "everything". */
    @Test
    void wrongParameters() throws Exception {
        LoggedIn a = treasurer();
        for (String[] p : new String[][] {{"search", "x"}, {"search", " x "}, {"search", "x".repeat(101)}, {"search", "a\u0000b"}, {"search", "a\u202Eb"}, {"month", "1999-12"}, {"month", "2100-01"},
                {"month", "2026-13"}, {"month", "december"}, {"category", "FOOD"}, {"status", "PAID"}, {"sort", "vendor"}, {"sort", "amount;drop"}, {"size", "101"}, {"page", "-1"}}) {
            send(a, get(API).param(p[0], p[1])).andExpect(status().isBadRequest());
        }
        invalid(send(a, get(API).param("search", "x").param("month", "1999-12")), "search", "month");
        send(a, get(API).param("search", "x".repeat(100)).param("month", "2099-12")).andExpect(status().isOk());
    }

    /** AC-3.4: everything on one page, with the names of the persons and no id of a person. */
    @Test
    void details() throws Exception {
        LoggedIn a = colleague(treasurer(), "Asha Patil", Role.TREASURER);
        LoggedIn b = colleague(a, "Ravi Kale", Role.SOCIETY_ADMIN);
        String id = expense(a, "fileIds", List.of(pdf(a)));
        approval(a, true);
        change(b, id, 0, "amount", "100", "fileIds", List.of()).andExpect(status().isOk());
        decided(id, "REJECTED", a);
        ResultActions seenByA = fetch(a, API + "/" + id).andExpect(status().isOk()).andExpect(jsonPath("$.status").value("REJECTED")).andExpect(jsonPath("$.counted").value(false))
                .andExpect(jsonPath("$.enteredBy").value("Asha Patil")).andExpect(jsonPath("$.changedBy").value("Ravi Kale")).andExpect(jsonPath("$.sentBy").value("Ravi Kale"))
                .andExpect(jsonPath("$.rejectedBy").value("Asha Patil")).andExpect(jsonPath("$.rejectReason").value("The bill is missing")).andExpect(jsonPath("$.approvedBy").doesNotExist())
                .andExpect(jsonPath("$.files.length()").value(0)).andExpect(jsonPath("$.senderName").value("Ravi Kale")).andExpect(jsonPath("$.allowed.change").value(false))
                .andExpect(jsonPath("$.allowed.cancel").value(true));
        fetch(b, API + "/" + id).andExpect(jsonPath("$.allowed.change").value(true));
        String json = seenByA.andReturn().getResponse().getContentAsString();
        assertThat(json).doesNotContain(a.member().getId().toString(), b.member().getId().toString(), a.person().getId().toString(), "requestKey", "societyId");
        refused(fetch(a, API + "/" + java.util.UUID.randomUUID()), 404, "NOT_FOUND");
        fetch(a, API + "/not-an-id").andExpect(status().isBadRequest());
    }
}
