package com.hsp.billing;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.common.security.Role;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** F-006 US-1 (E1, E2): defaults, preview without side effects, field errors, all and selected flats, the amount limit. */
class OneTimeChargePreviewIT extends OneTimeSupport {

    @BeforeEach
    void world() throws Exception {
        society("PV", 3, "500.00", TODAY, YearMonth.of(2026, 12), OFF);
        useCharges();
    }

    @Test
    void defaults() throws Exception {
        api.get(admin, ChargesApi.URL + "/defaults").andExpect(status().isOk()).andExpect(jsonPath("$.chargeDate").value("2026-12-23")).andExpect(jsonPath("$.dueDate").value("2027-01-07"))
                .andExpect(jsonPath("$.maxDueDate").value("2027-02-21")).andExpect(jsonPath("$.areaBasis").value("CARPET"));
        owner.update("update billing_settings set due_days = 20 where society_id = ?", societyId());
        api.get(admin, ChargesApi.URL + "/defaults").andExpect(jsonPath("$.dueDate").value("2027-01-12"));
        owner.update("delete from billing_settings where society_id = ?", societyId());
        api.get(admin, ChargesApi.URL + "/defaults").andExpect(jsonPath("$.dueDate").value("2027-01-07"));
    }

    @Test
    void previewSavesNothing() throws Exception {
        BillsApiSupport.addOwner(api, admin, flats.get(0), BillsApiSupport.person(login, admin, "Asha Patil", Role.OWNER));
        charges.preview(admin, ChargesApi.form("Lift repair", "REPAIRS", "As decided", "PER_SQFT", "\"20.00\"", "ALL_FLATS", List.of(), DUE)).andExpect(status().isOk())
                .andExpect(jsonPath("$.chargeDate").value("2026-12-23")).andExpect(jsonPath("$.dueDate").value("2027-01-07")).andExpect(jsonPath("$.flatCount").value(3))
                .andExpect(jsonPath("$.total").value("51000.00")).andExpect(jsonPath("$.previewToken").isNotEmpty())
                .andExpect(jsonPath("$.flats[0].label").value("PV-1")).andExpect(jsonPath("$.flats[0].billedTo[0]").value("Asha Patil")).andExpect(jsonPath("$.flats[0].method").value("PER_SQFT"))
                .andExpect(jsonPath("$.flats[0].rate").value("20.00")).andExpect(jsonPath("$.flats[0].quantity").value("850.00")).andExpect(jsonPath("$.flats[0].amount").value("17000.00"))
                .andExpect(jsonPath("$.flats[1].billedTo").isEmpty());
        nothingOfAChargeWasSaved();
        assertThat(lastNumber()).as("no number used").isZero();
    }

    @Test
    void fieldErrors() throws Exception {
        String ok = "Lift repair";
        List<String> none = List.of();
        String one = "\"100.00\"";
        Object[][] cases = {
                {ChargesApi.form("ab", "FINE", null, "FIXED_PER_FLAT", one, "ALL_FLATS", none, DUE), "title", "validation.size"},
                {ChargesApi.form("x".repeat(61), "FINE", null, "FIXED_PER_FLAT", one, "ALL_FLATS", none, DUE), "title", "validation.size"},
                {ChargesApi.form("Lift\\u202erepair", "FINE", null, "FIXED_PER_FLAT", one, "ALL_FLATS", none, DUE), "title", "validation.text"},
                {ChargesApi.form("Lift\\u0007repair", "FINE", null, "FIXED_PER_FLAT", one, "ALL_FLATS", none, DUE), "title", "validation.text"},
                {ChargesApi.form("  ", "FINE", null, "FIXED_PER_FLAT", one, "ALL_FLATS", none, DUE), "title", "validation.required"},
                {ChargesApi.form(ok, null, null, "FIXED_PER_FLAT", one, "ALL_FLATS", none, DUE), "category", "validation.required"},
                {ChargesApi.form(ok, "FINE", "x".repeat(201), "FIXED_PER_FLAT", one, "ALL_FLATS", none, DUE), "description", "validation.size"},
                {ChargesApi.form(ok, "FINE", "a\\u200bb", "FIXED_PER_FLAT", one, "ALL_FLATS", none, DUE), "description", "validation.text"},
                {ChargesApi.form(ok, "FINE", null, "PER_UNIT", one, "ALL_FLATS", none, DUE), "method", "validation.methodNotAllowed"},
                {ChargesApi.form(ok, "FINE", null, "FIXED_PER_FLAT", "null", "ALL_FLATS", none, DUE), "rate", "validation.required"},
                {ChargesApi.form(ok, "FINE", null, "FIXED_PER_FLAT", "\"0.00\"", "ALL_FLATS", none, DUE), "rate", "validation.rateRange"},
                {ChargesApi.form(ok, "FINE", null, "FIXED_PER_FLAT", "\"-5.00\"", "ALL_FLATS", none, DUE), "rate", "validation.rateRange"},
                {ChargesApi.form(ok, "FINE", null, "FIXED_PER_FLAT", "\"10000000.00\"", "ALL_FLATS", none, DUE), "rate", "validation.rateRange"},
                {ChargesApi.form(ok, "FINE", null, "PER_SQFT", "\"1000.01\"", "ALL_FLATS", none, DUE), "rate", "validation.rateRange"},
                {ChargesApi.form(ok, "FINE", null, "FIXED_PER_FLAT", "\"10.555\"", "ALL_FLATS", none, DUE), "rate", "validation.money"},
                {ChargesApi.form(ok, "FINE", null, "FIXED_PER_FLAT", one, "RENTED_FLATS", none, DUE), "appliesTo", "validation.appliesToNotAllowed"},
                {ChargesApi.form(ok, "FINE", null, "FIXED_PER_FLAT", one, "SELECTED_FLATS", none, DUE), "flatIds", "validation.flatsRequired"},
                {ChargesApi.form(ok, "FINE", null, "FIXED_PER_FLAT", one, "SELECTED_FLATS", List.of(flats.get(0), flats.get(0)), DUE), "flatIds", "validation.duplicate"},
                {ChargesApi.form(ok, "FINE", null, "FIXED_PER_FLAT", one, "ALL_FLATS", List.of(flats.get(0)), DUE), "flatIds", "validation.flatsNotForAll"},
                {ChargesApi.form(ok, "FINE", null, "FIXED_PER_FLAT", one, "SELECTED_FLATS", List.of(UUID.randomUUID().toString()), DUE), "flatIds", "validation.flatNotFound"},
                {ChargesApi.form(ok, "FINE", null, "FIXED_PER_FLAT", one, "ALL_FLATS", none, TODAY.minusDays(1)), "dueDate", "validation.dateRange"},
                {ChargesApi.form(ok, "FINE", null, "FIXED_PER_FLAT", one, "ALL_FLATS", none, TODAY.plusDays(61)), "dueDate", "validation.dateRange"},
                {ChargesApi.form(ok, "FINE", null, "FIXED_PER_FLAT", one, "ALL_FLATS", none, null), "dueDate", "validation.required"}};
        for (Object[] c : cases) {
            charges.preview(admin, (String) c[0]).andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                    .andExpect(jsonPath("$.fieldErrors[?(@.field=='" + c[1] + "')].messageKey").value((String) c[2]));
        }
        charges.preview(admin, ChargesApi.form(ok, "FINE", null, "FIXED_PER_FLAT", "\"1e2\"", "ALL_FLATS", none, DUE)).andExpect(status().isBadRequest());
        charges.preview(admin, ChargesApi.form(ok, "BOOKING", null, "FIXED_PER_FLAT", one, "ALL_FLATS", none, DUE)).andExpect(status().isBadRequest());
        // the message carries the limits
        charges.preview(admin, ChargesApi.form(ok, "FINE", null, "FIXED_PER_FLAT", one, "ALL_FLATS", none, TODAY.plusDays(61))).andExpect(jsonPath("$.fieldErrors[0].message").value("Choose a date from 2026-12-23 to 2027-02-21"));
        // text that looks like HTML is allowed and kept as text
        charges.preview(admin, ChargesApi.form("<b>Lift</b> & pump", "FINE", null, "FIXED_PER_FLAT", one, "ALL_FLATS", none, DUE)).andExpect(status().isOk());
        nothingOfAChargeWasSaved();
    }

    @Test
    void allFlatsAndSelected() throws Exception {
        api.delete(admin, "/api/v1/flats/" + flats.get(2) + "?version=" + api.flatVersion(admin, flats.get(2))).andExpect(status().isNoContent());
        charges.preview(admin, ChargesApi.fixed("Lift repair", "10000.00", DUE)).andExpect(status().isOk()).andExpect(jsonPath("$.flatCount").value(2)).andExpect(jsonPath("$.flats[*].label").value(org.hamcrest.Matchers.contains("PV-1", "PV-2")))
                .andExpect(jsonPath("$.flats[0].quantity").value("1.00")).andExpect(jsonPath("$.total").value("20000.00"));
        charges.preview(admin, ChargesApi.fixed("Lift repair", "10000.00", DUE, flats.get(1))).andExpect(status().isOk()).andExpect(jsonPath("$.flats[*].label").value(org.hamcrest.Matchers.contains("PV-2")));
        // a deleted flat and a flat of another society are the same "not found"
        charges.preview(admin, ChargesApi.fixed("Lift repair", "10000.00", DUE, flats.get(1), flats.get(2))).andExpect(status().isBadRequest()).andExpect(jsonPath("$.fieldErrors[0].messageKey").value("validation.flatNotFound"));
        LoggedIn other = login.active(Set.of(Role.SOCIETY_ADMIN));
        charges.preview(other, ChargesApi.fixed("Lift repair", "10000.00", DUE, flats.get(1))).andExpect(status().isBadRequest()).andExpect(jsonPath("$.fieldErrors[0].messageKey").value("validation.flatNotFound"));
        charges.preview(other, ChargesApi.fixed("Lift repair", "10000.00", DUE)).andExpect(status().isBadRequest()).andExpect(jsonPath("$.fieldErrors[0].messageKey").value("validation.noFlats"));
    }

    @Test
    void tooLargeNamesFlat() throws Exception {
        owner.update("update flat set area = 10000.00 where id = ?::uuid", flats.get(1));
        String form = ChargesApi.form("Lift repair", "REPAIRS", null, "PER_SQFT", "\"1000.00\"", "ALL_FLATS", List.of(), DUE);
        charges.preview(admin, form).andExpect(status().isUnprocessableEntity()).andExpect(jsonPath("$.code").value("CHARGE_AMOUNT_OUT_OF_RANGE")).andExpect(jsonPath("$.flatLabel").value("PV-2"))
                .andExpect(jsonPath("$.amount").value("10000000.00")).andExpect(jsonPath("$.detail").value(org.hamcrest.Matchers.containsString("PV-2")));
        charges.issue(admin, UUID.randomUUID().toString(), form, "0".repeat(64)).andExpect(status().isUnprocessableEntity()).andExpect(jsonPath("$.code").value("CHARGE_AMOUNT_OUT_OF_RANGE"));
        nothingOfAChargeWasSaved();
    }

    @Test
    void aResidentAndACommitteeMemberAreRefused() throws Exception {
        for (Role role : new Role[] {Role.OWNER, Role.TENANT, Role.FAMILY_MEMBER, Role.COMMITTEE_MEMBER}) {
            LoggedIn who = login.login(login.member(admin.society(), Set.of(role), com.hsp.people.entity.MemberStatus.ACTIVE), "WEB");
            charges.preview(who, ChargesApi.fixed("Lift repair", "10.00", LocalDate.of(2027, 1, 7))).andExpect(status().isForbidden());
        }
    }
}
