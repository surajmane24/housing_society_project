package com.hsp.billing;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** F-006 AC-4.1, 4.2, 8.2: the list and the details of one-time charges for the committee. */
class OneTimeChargeQueryIT extends OneTimeSupport {

    private static final YearMonth JAN = YearMonth.of(2027, 1);

    private String charge(String title, String category, String amount, int dueDays, String... on) throws Exception {
        LocalDate due = clock.instant().atZone(java.time.ZoneId.of("Asia/Kolkata")).toLocalDate().plusDays(dueDays);
        return charges.issueId(admin, ChargesApi.form(title, category, null, "FIXED_PER_FLAT", "\"" + amount + "\"", on.length == 0 ? "ALL_FLATS" : "SELECTED_FLATS", List.of(on), due));
    }

    private List<String> titles(String query) throws Exception {
        return JsonPath.read(api.get(admin, ChargesApi.URL + query).andExpect(status().isOk()).andReturn().getResponse().getContentAsString(), "$.items[*].title");
    }

    @Test
    void list() throws Exception {
        society("QA", 2, "500.00", TODAY, JAN, OFF);
        useCharges();
        String lift = charge("Lift repair", "REPAIRS", "1000.00", 15);
        charge("Diwali 100% fun_d", "EVENT", "300.00", 5);
        day(TODAY.plusDays(2));
        String fine = charge("Parking fine", "FINE", "250.00", 10, flats.get(0));
        String page = api.get(admin, ChargesApi.URL).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertThat((List<String>) JsonPath.read(page, "$.items[*].title")).as("charge date, then time of issue, newest first").containsExactly("Parking fine", "Diwali 100% fun_d", "Lift repair");
        assertThat((Integer) JsonPath.read(page, "$.size")).isEqualTo(20);
        api.get(admin, ChargesApi.URL).andExpect(jsonPath("$.items[2].id").value(lift)).andExpect(jsonPath("$.items[2].category").value("REPAIRS")).andExpect(jsonPath("$.items[2].chargeDate").value("2026-12-23"))
                .andExpect(jsonPath("$.items[2].dueDate").value("2027-01-07")).andExpect(jsonPath("$.items[2].flatCount").value(2)).andExpect(jsonPath("$.items[2].total").value("2000.00"))
                .andExpect(jsonPath("$.items[2].status").value("ISSUED")).andExpect(jsonPath("$.items[2].issuedByName").isNotEmpty()).andExpect(jsonPath("$.items[2].issuedAt").isNotEmpty());
        // filters
        assertThat(titles("?category=EVENT")).containsExactly("Diwali 100% fun_d");
        assertThat(titles("?chargeDateFrom=2026-12-24")).containsExactly("Parking fine");
        assertThat(titles("?chargeDateTo=2026-12-23")).containsExactly("Diwali 100% fun_d", "Lift repair");
        assertThat(titles("?chargeDateFrom=2026-12-23&chargeDateTo=2026-12-23&category=REPAIRS")).containsExactly("Lift repair");
        // search: contains, any case, wildcards are taken as typed
        assertThat(titles("?search=LIFT")).containsExactly("Lift repair");
        assertThat(titles("?search=%")).containsExactly("Diwali 100% fun_d");
        assertThat(titles("?search=_")).containsExactly("Diwali 100% fun_d");
        assertThat(titles("?search=nothing")).isEmpty();
        // order and pages
        assertThat(titles("?sort=title,asc")).containsExactly("Diwali 100% fun_d", "Lift repair", "Parking fine");
        assertThat(titles("?sort=total,desc")).containsExactly("Lift repair", "Diwali 100% fun_d", "Parking fine");
        assertThat(titles("?sort=dueDate,asc")).containsExactly("Diwali 100% fun_d", "Parking fine", "Lift repair");
        assertThat(titles("?size=2&page=1")).containsExactly("Lift repair");
        api.get(admin, ChargesApi.URL + "?sort=issuedByMemberId,asc").andExpect(status().isBadRequest());
        api.get(admin, ChargesApi.URL + "?category=PARTY").andExpect(status().isBadRequest());
        api.get(admin, ChargesApi.URL + "?chargeDateFrom=tomorrow").andExpect(status().isBadRequest());
        // the status is read from the bills
        cancel(oneTimeBill(lift, flats.get(0)));
        cancel(oneTimeBill(fine, flats.get(0)));
        api.get(admin, ChargesApi.URL).andExpect(jsonPath("$.items[0].status").value("CANCELLED")).andExpect(jsonPath("$.items[1].status").value("ISSUED")).andExpect(jsonPath("$.items[2].status").value("PARTLY_CANCELLED"))
                .andExpect(jsonPath("$.items[2].total").value("2000.00"));
    }

    private void cancel(String bill) throws Exception {
        api.post(admin, "/api/v1/bills/" + bill + "/cancel", "{\"reason\":\"Wrong flat chosen\",\"version\":0}").andExpect(status().isOk());
    }

    @Test
    void details() throws Exception {
        society("QB", 3, "500.00", TODAY, JAN, OFF);
        useCharges();
        String id = charges.issueId(admin, ChargesApi.form("Lift repair", "REPAIRS", "As decided", "FIXED_PER_FLAT", "\"1000.00\"", "ALL_FLATS", List.of(), DUE));
        pay(flats.get(0), "400.00", "UPI0000QB01");
        cancel(oneTimeBill(id, flats.get(1)));
        api.get(admin, ChargesApi.URL + "/" + id).andExpect(status().isOk()).andExpect(jsonPath("$.title").value("Lift repair")).andExpect(jsonPath("$.description").value("As decided"))
                .andExpect(jsonPath("$.category").value("REPAIRS")).andExpect(jsonPath("$.method").value("FIXED_PER_FLAT")).andExpect(jsonPath("$.rate").value("1000.00")).andExpect(jsonPath("$.appliesTo").value("ALL_FLATS"))
                .andExpect(jsonPath("$.chargeDate").value("2026-12-23")).andExpect(jsonPath("$.dueDate").value("2027-01-07")).andExpect(jsonPath("$.flatCount").value(3)).andExpect(jsonPath("$.total").value("3000.00"))
                .andExpect(jsonPath("$.status").value("PARTLY_CANCELLED")).andExpect(jsonPath("$.liveBills").value(2)).andExpect(jsonPath("$.cancelledBills").value(1)).andExpect(jsonPath("$.liveTotal").value("2000.00"))
                .andExpect(jsonPath("$.outstanding").value("1600.00")).andExpect(jsonPath("$.issuedByName").isNotEmpty()).andExpect(jsonPath("$.cancellation").value((Object) null));
        api.get(admin, ChargesApi.URL + "/" + UUID.randomUUID()).andExpect(status().isNotFound());
        api.get(admin, ChargesApi.URL + "/not-an-id").andExpect(status().isBadRequest());
    }

    @Test
    void otherSocietyNotFound() throws Exception {
        society("QC", 1, "500.00", TODAY, JAN, OFF);
        useCharges();
        String theirs = charge("Theirs", "OTHER", "100.00", 5);
        String theirBill = oneTimeBill(theirs, flats.get(0));
        society("QD", 1, "500.00", TODAY, JAN, OFF);
        useCharges();
        api.get(admin, ChargesApi.URL + "/" + theirs).andExpect(status().isNotFound());
        api.get(admin, "/api/v1/bills/" + theirBill).andExpect(status().isNotFound());
        api.get(admin, "/api/v1/bills/" + theirBill + "/pdf").andExpect(status().isNotFound());
        api.get(admin, ChargesApi.URL).andExpect(jsonPath("$.totalItems").value(0));
        api.get(admin, "/api/v1/bills?chargeId=" + theirs).andExpect(status().isOk()).andExpect(jsonPath("$.totalItems").value(0));
    }
}
