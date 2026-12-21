package com.hsp.billing;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.common.security.Role;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import com.hsp.people.entity.Member;
import com.jayway.jsonpath.JsonPath;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import org.junit.jupiter.api.Test;

/** F-005 US-15 (AC-15.1, 15.2, 15.5, 15.6): what an owner and a tenant see of what the flat owes. */
class MyDuesIT extends ResidentWorldSupport {

    private String mine(LoggedIn me) throws Exception {
        return api.get(me, "/api/v1/my-dues").andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
    }

    private static BigDecimal money(String json, String path) {
        return new BigDecimal(JsonPath.read(json, path).toString());
    }

    @Test
    void owner() throws Exception {
        residentWorld("DA");
        String d = mine(as(newOwner));
        assertThat(JsonPath.<Integer>read(d, "$.flats.length()")).isEqualTo(1);
        assertThat(JsonPath.<String>read(d, "$.flats[0].flatLabel")).isEqualTo("DA-1");
        assertThat(JsonPath.<String>read(d, "$.flats[0].relation")).isEqualTo("OWNER");
        // only February is open (3,837.50 + late fee 12.02 for January = 3,849.52), nothing overdue on 2-Feb (due 16-Feb), no advance, no opening dues
        assertThat(money(d, "$.flats[0].totalDues")).isEqualByComparingTo("3849.52");
        assertThat(money(d, "$.flats[0].overdueAmount")).isEqualByComparingTo("0.00");
        assertThat(money(d, "$.flats[0].advance")).isEqualByComparingTo("0.00");
        assertThat(JsonPath.<Object>read(d, "$.flats[0].openingDues")).isNull();
        assertThat(JsonPath.<Integer>read(d, "$.flats[0].dues.length()")).isEqualTo(1);
        assertThat(JsonPath.<String>read(d, "$.flats[0].dues[0].kind")).isEqualTo("BILL");
        assertThat(JsonPath.<String>read(d, "$.flats[0].dues[0].dueDate")).isEqualTo("2027-02-16");
        // later: overdue, and an advance after an overpayment
        day(LocalDate.of(2027, 3, 1));
        assertThat(money(mine(as(newOwner)), "$.flats[0].overdueAmount")).isEqualByComparingTo("3849.52");
        pay(flat, "3900.00", "UPI000000E"); // 3,849.52 + 50.48 advance
        String paid = mine(as(newOwner));
        assertThat(money(paid, "$.flats[0].totalDues")).isEqualByComparingTo("0.00");
        assertThat(money(paid, "$.flats[0].advance")).isEqualByComparingTo("50.48");
        assertThat(JsonPath.<Integer>read(paid, "$.flats[0].dues.length()")).isZero(); // "No dues" (AC-15.6)
    }

    @Test
    void ownerSeesOpeningDues() throws Exception {
        society("DB", 1, "3837.50", LocalDate.of(2026, 11, 30), YearMonth.of(2026, 12), interest("12.00", 0));
        flat = flats.get(0);
        newOwner = BillsApiSupport.person(login, admin, "Nina Owner", Role.OWNER);
        addOwnerSince(newOwner, "2026-11-30");
        api.put(admin, "/api/v1/opening-balances", OpeningBalancesIT.body("2026-11-30", null, OpeningBalancesIT.row(flat, "800.00", null, null))).andExpect(status().isOk());
        day(LocalDate.of(2026, 12, 1));
        run(YearMonth.of(2026, 12));
        String d = mine(as(newOwner));
        assertThat(money(d, "$.flats[0].openingDues")).isEqualByComparingTo("800.00");
        assertThat(money(d, "$.flats[0].totalDues")).isEqualByComparingTo("4637.50");
        assertThat(money(d, "$.flats[0].overdueAmount")).isEqualByComparingTo("800.00");
        assertThat(JsonPath.<String>read(d, "$.flats[0].dues[0].kind")).isEqualTo("OPENING");
        assertThat(JsonPath.<String>read(d, "$.flats[0].dues[0].duesBefore")).isEqualTo("2026-12-01");
    }

    @Test
    void tenant() throws Exception {
        residentWorld("DC");
        String d = mine(as(tenant));
        assertThat(JsonPath.<String>read(d, "$.flats[0].relation")).isEqualTo("TENANT");
        assertThat(money(d, "$.flats[0].totalDues")).isEqualByComparingTo("3849.52"); // February (3,837.50 and 12.02 late fee for January), dated after his move-in
        assertThat(JsonPath.<Object>read(d, "$.flats[0].advance")).isNull(); // Q13: not the advance
        assertThat(JsonPath.<Object>read(d, "$.flats[0].openingDues")).isNull();
        assertThat(JsonPath.<Integer>read(d, "$.flats[0].dues.length()")).isEqualTo(1);
        // an open bill dated before his move-in is not his: reverse the January payments, January is open again but he does not see it
        reverse(payD);
        reverse(payC);
        reverse(payB);
        String again = mine(as(tenant));
        assertThat(money(again, "$.flats[0].totalDues")).isEqualByComparingTo("3849.52");
        // the owner sees the open January bill (live, something to pay) besides February
        assertThat(money(mine(as(newOwner)), "$.flats[0].totalDues")).isEqualByComparingTo("7687.02");
    }

    @Test
    void notForOthers() throws Exception {
        residentWorld("DD");
        Member family = BillsApiSupport.person(login, admin, "Fay Family", Role.FAMILY_MEMBER);
        api.get(as(family), "/api/v1/my-dues").andExpect(status().isForbidden());
        api.get(as(family), "/api/v1/my-payments").andExpect(status().isForbidden());
        api.get(admin, "/api/v1/my-dues").andExpect(status().isForbidden());
        Member stranger = BillsApiSupport.person(login, admin, "Stan Stranger", Role.OWNER);
        String d = mine(as(stranger));
        assertThat(JsonPath.<List<Object>>read(d, "$.flats")).isEmpty();
    }
}
