package com.hsp.billing;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.common.security.Role;
import com.hsp.people.entity.Member;
import com.jayway.jsonpath.JsonPath;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.test.web.servlet.ResultActions;

/** F-006 US-2 (E3): what an issued charge writes, all or nothing, "what I confirmed is what is issued", audit and logs. */
@ExtendWith(OutputCaptureExtension.class)
class OneTimeChargeIssueIT extends OneTimeSupport {

    @BeforeEach
    void world() throws Exception {
        society("IS", 3, "500.00", TODAY, YearMonth.of(2026, 12), OFF);
        useCharges();
    }

    private ResultActions issueNow(String form, String token) throws Exception {
        return charges.issue(admin, UUID.randomUUID().toString(), form, token);
    }

    @Test
    void issue() throws Exception {
        BillsApiSupport.addOwner(api, admin, flats.get(0), BillsApiSupport.person(login, admin, "Asha Patil", Role.OWNER));
        run(YearMonth.of(2026, 12)); // numbers 1 to 3
        String form = ChargesApi.form(" Lift repair contribution ", "REPAIRS", "As decided in the SGM", "PER_SQFT", "\"20.00\"", "ALL_FLATS", null, DUE);
        String json = issueNow(form, charges.token(admin, form)).andExpect(status().isCreated()).andExpect(jsonPath("$.title").value("Lift repair contribution")).andExpect(jsonPath("$.category").value("REPAIRS"))
                .andExpect(jsonPath("$.chargeDate").value("2026-12-23")).andExpect(jsonPath("$.dueDate").value("2027-01-07")).andExpect(jsonPath("$.flatCount").value(3)).andExpect(jsonPath("$.total").value("51000.00"))
                .andExpect(jsonPath("$.status").value("ISSUED")).andExpect(jsonPath("$.issuedByName").value("Test Person")).andExpect(jsonPath("$.description").value("As decided in the SGM"))
                .andExpect(jsonPath("$.rate").value("20.00")).andExpect(jsonPath("$.liveBills").value(3)).andExpect(jsonPath("$.cancelledBills").value(0)).andExpect(jsonPath("$.liveTotal").value("51000.00"))
                .andExpect(jsonPath("$.outstanding").value("51000.00")).andExpect(jsonPath("$.cancellation").doesNotExist()).andReturn().getResponse().getContentAsString();
        String id = JsonPath.read(json, "$.id");
        List<Map<String, Object>> bills = owner.queryForList("select * from bill where one_time_charge_id = ?::uuid order by number_in_year", id);
        assertThat(bills).extracting(b -> b.get("bill_number")).as("the same series, no gap").containsExactly("2026-27/000004", "2026-27/000005", "2026-27/000006");
        assertThat(bills).extracting(b -> b.get("flat_label")).containsExactly("IS-1", "IS-2", "IS-3");
        assertThat(bills).allSatisfy(b -> {
            assertThat(b.get("bill_date")).hasToString("2026-12-23");
            assertThat(b.get("due_date")).hasToString("2027-01-07");
            assertThat(b.get("total")).isEqualTo(new BigDecimal("17000.00"));
            assertThat(b.get("bill_run_id")).isNull();
            assertThat(b.get("billing_month")).isNull();
        });
        assertThat(bills.getFirst().get("billed_to")).hasToString("{\"Asha Patil\"}");
        assertThat(owner.queryForList("select l.head_name || ' ' || l.source || ' ' || l.quantity || ' ' || l.rate || ' ' || l.amount from bill_line l join bill b on b.id = l.bill_id where b.one_time_charge_id = ?::uuid", String.class, id))
                .hasSize(3).containsOnly("Lift repair contribution ONE_TIME_CHARGE 850.00 20.00 17000.00");
        assertThat(count("bill_run")).as("only the monthly run").isEqualTo(1);
    }

    @Test
    void billKeepsItsCopy() throws Exception {
        BillsApiSupport.addOwner(api, admin, flats.get(0), BillsApiSupport.person(login, admin, "Asha Patil", Role.OWNER));
        owner.update("update billing_settings set bill_note = 'Pay by UPI' where society_id = ?", societyId());
        String form = ChargesApi.form("Painting", "REPAIRS", "Outer walls", "PER_SQFT", "\"2.00\"", "SELECTED_FLATS", List.of(flats.get(0)), DUE);
        String bill = oneTimeBill(charges.issueId(admin, form), flats.get(0));
        String before = api.get(admin, "/api/v1/bills/" + bill).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        // flat, owner and settings change afterwards
        Member second = BillsApiSupport.person(login, admin, "New Owner", Role.OWNER);
        BillsApiSupport.addOwner(api, admin, flats.get(0), second);
        owner.update("update flat set area = 999.00, number = '77', use = 'COMMERCIAL' where id = ?::uuid", flats.get(0));
        owner.update("update billing_settings set bill_note = 'Another note' where society_id = ?", societyId());
        String after = api.get(admin, "/api/v1/bills/" + bill).andExpect(status().isOk()).andExpect(jsonPath("$.flatLabel").value("IS-1")).andExpect(jsonPath("$.area").value("850.00"))
                .andExpect(jsonPath("$.flatUse").value("RESIDENTIAL")).andExpect(jsonPath("$.areaBasis").value("CARPET")).andExpect(jsonPath("$.billedTo").value(org.hamcrest.Matchers.contains("Asha Patil"))).andExpect(jsonPath("$.note").value("Pay by UPI"))
                .andExpect(jsonPath("$.lines[0].headName").value("Painting")).andExpect(jsonPath("$.lines[0].rate").value("2.00")).andExpect(jsonPath("$.total").value("1700.00")).andReturn().getResponse().getContentAsString();
        assertThat(after).isEqualTo(before);
        assertThat(owner.queryForMap("select title, description, charge_category from bill where id = ?::uuid", bill)).containsEntry("title", "Painting").containsEntry("description", "Outer walls").containsEntry("charge_category", "REPAIRS");
    }

    @Test
    void failureSavesNothing() throws Exception {
        String form = ChargesApi.fixed("Lift repair", "100.00", DUE);
        String token = charges.token(admin, form);
        String key = UUID.randomUUID().toString();
        // the numbers are used up
        owner.update("insert into bill_sequence (id, society_id, created_at, created_by, updated_at, updated_by, financial_year, last_number) values (gen_random_uuid(), ?, now(), 'test', now(), 'test', '2026-27', 999998)", societyId());
        charges.issue(admin, key, form, token).andExpect(status().isUnprocessableEntity()).andExpect(jsonPath("$.code").value("CHARGE_ISSUE_FAILED")).andExpect(jsonPath("$.failureCode").value("BILL_NUMBER_LIMIT"));
        nothingOfAChargeWasSaved();
        assertThat(lastNumber()).isEqualTo(999_998);
        assertThat(count("bill_run")).as("no failure row").isZero();
        owner.update("update bill_sequence set last_number = 0 where society_id = ?", societyId());
        // an error in the middle: the third bill is refused by the database
        String fn = "f006_boom_" + societyId().toString().replace('-', '_');
        owner.execute("create function " + fn + "() returns trigger language plpgsql as $$ begin raise exception 'boom for the test' using errcode = 'P0001'; end $$");
        owner.execute("create trigger " + fn + " before insert on bill for each row when (new.society_id = '" + societyId() + "' and new.number_in_year = 3) execute function " + fn + "()");
        try {
            charges.issue(admin, key, form, token).andExpect(status().is5xxServerError());
        } finally {
            owner.execute("drop trigger if exists " + fn + " on bill");
            owner.execute("drop function if exists " + fn + "()");
        }
        nothingOfAChargeWasSaved();
        assertThat(lastNumber()).isZero();
        // the same form with the same key works afterwards
        charges.issue(admin, key, form, token).andExpect(status().isCreated());
        assertThat(lastNumber()).isEqualTo(3);
    }

    private void stale(String form, String token) throws Exception {
        issueNow(form, token).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("CHARGE_PREVIEW_STALE")).andExpect(jsonPath("$.detail").value("The flats changed. Please preview again."));
        nothingOfAChargeWasSaved();
        assertThat(lastNumber()).isZero();
    }

    private void delete(String flat) throws Exception {
        api.delete(admin, "/api/v1/flats/" + flat + "?version=" + api.flatVersion(admin, flat)).andExpect(status().isNoContent());
    }

    @Test
    void staleAfterFlatDeleted() throws Exception {
        String all = ChargesApi.fixed("Lift repair", "100.00", DUE);
        String chosen = ChargesApi.fixed("Lift repair", "100.00", DUE, flats.get(0), flats.get(2));
        String tokenAll = charges.token(admin, all);
        String tokenChosen = charges.token(admin, chosen);
        delete(flats.get(2));
        stale(all, tokenAll);
        stale(chosen, tokenChosen); // E-7: a selected flat is gone
        issueNow(all, charges.token(admin, all)).andExpect(status().isCreated()).andExpect(jsonPath("$.flatCount").value(2));
    }

    @Test
    void staleAfterFlatAdded() throws Exception {
        String all = ChargesApi.fixed("Lift repair", "100.00", DUE);
        String chosen = ChargesApi.fixed("Lift repair", "100.00", DUE, flats.get(0));
        String tokenAll = charges.token(admin, all);
        String tokenChosen = charges.token(admin, chosen);
        api.flat(admin, api.wing(admin, "ISB"), "1");
        stale(all, tokenAll);
        issueNow(chosen, tokenChosen).andExpect(status().isCreated()); // the chosen flat did not change
    }

    @Test
    void staleAfterAreaChanged() throws Exception {
        String form = ChargesApi.form("Painting", "REPAIRS", null, "PER_SQFT", "\"2.00\"", "ALL_FLATS", null, DUE);
        String token = charges.token(admin, form);
        owner.update("update flat set area = 851.00 where id = ?::uuid", flats.get(1));
        stale(form, token);
    }

    @Test
    void aForgedTokenAnotherAmountOrTheNextDayIsStaleToo() throws Exception {
        String form = ChargesApi.fixed("Lift repair", "100.00", DUE);
        String token = charges.token(admin, form);
        stale(form, "f".repeat(64));
        stale(ChargesApi.fixed("Lift repair", "1000.00", DUE), token);
        issueNow(form, "not a token").andExpect(status().isBadRequest()).andExpect(jsonPath("$.fieldErrors[0].field").value("previewToken")).andExpect(jsonPath("$.fieldErrors[0].messageKey").value("validation.invalid"));
        issueNow(form, null).andExpect(status().isBadRequest()).andExpect(jsonPath("$.fieldErrors[0].messageKey").value("validation.required"));
        issueNow(form, "").andExpect(status().isBadRequest()).andExpect(jsonPath("$.fieldErrors.length()").value(1)).andExpect(jsonPath("$.fieldErrors[0].messageKey").value("validation.required"));
        day(TODAY.plusDays(1));
        stale(form, token);
    }

    @Test
    void aWrongFormNamesTheNestedField() throws Exception {
        String token = "a".repeat(64);
        issueNow(ChargesApi.fixed("ab", "100.00", DUE), token).andExpect(status().isBadRequest()).andExpect(jsonPath("$.fieldErrors[0].field").value("charge.title")).andExpect(jsonPath("$.fieldErrors[0].messageKey").value("validation.size"));
        issueNow(ChargesApi.form("Lift", null, null, "FIXED_PER_FLAT", "\"1.00\"", "ALL_FLATS", null, DUE), token).andExpect(status().isBadRequest()).andExpect(jsonPath("$.fieldErrors[0].field").value("charge.category"));
        nothingOfAChargeWasSaved();
    }

    @Test
    void secondChargeSameFlat() throws Exception {
        run(YearMonth.of(2026, 12));
        String form = ChargesApi.fixed("Diwali event", "250.00", DUE, flats.get(0));
        String first = charges.issueId(admin, form);
        String second = charges.issueId(admin, form); // E-4: two separate actions are two charges
        assertThat(second).isNotEqualTo(first);
        assertThat(count("bill", "status = 'ISSUED' and flat_id = '" + flats.get(0) + "'")).as("monthly and two one-time bills").isEqualTo(3);
    }

    /** E-8: the number and the financial year follow the charge date. */
    @Test
    void aChargeAfter31MarchStartsTheNextFinancialYear() throws Exception {
        day(LocalDate.of(2027, 3, 31));
        String march = charges.issueId(admin, ChargesApi.fixed("March", "10.00", LocalDate.of(2027, 4, 15), flats.get(0)));
        day(LocalDate.of(2027, 4, 1));
        String april = charges.issueId(admin, ChargesApi.fixed("April", "10.00", LocalDate.of(2027, 4, 15), flats.get(0)));
        assertThat(owner.queryForObject("select bill_number from bill where one_time_charge_id = ?::uuid", String.class, march)).isEqualTo("2026-27/000001");
        assertThat(owner.queryForObject("select bill_number from bill where one_time_charge_id = ?::uuid", String.class, april)).isEqualTo("2027-28/000001");
    }

    @Test
    void audit() throws Exception {
        BillsApiSupport.addOwner(api, admin, flats.get(0), BillsApiSupport.person(login, admin, "Zubin Zorander", Role.OWNER));
        String id = charges.issueId(admin, ChargesApi.form("Noise fine", "FINE", "secret words", "FIXED_PER_FLAT", "\"500.00\"", "SELECTED_FLATS", List.of(flats.get(0)), DUE));
        Map<String, Object> row = owner.queryForMap("select actor, target_type, target_id::text as target, detail::text as detail from audit_log where society_id = ? and action = 'ONE_TIME_CHARGE_ISSUED'", societyId());
        assertThat(row).containsEntry("target_type", "one_time_charge").containsEntry("target", id).containsEntry("actor", admin.person().getId().toString());
        String d = (String) row.get("detail");
        assertThat((String) JsonPath.read(d, "$.title")).isEqualTo("Noise fine");
        assertThat((String) JsonPath.read(d, "$.category")).isEqualTo("FINE");
        assertThat((String) JsonPath.read(d, "$.method")).isEqualTo("FIXED_PER_FLAT");
        assertThat((String) JsonPath.read(d, "$.rate")).isEqualTo("500.00");
        assertThat((String) JsonPath.read(d, "$.appliesTo")).isEqualTo("SELECTED_FLATS");
        assertThat((Integer) JsonPath.read(d, "$.flatCount")).isEqualTo(1);
        assertThat((String) JsonPath.read(d, "$.total")).isEqualTo("500.00");
        assertThat((String) JsonPath.read(d, "$.dueDate")).isEqualTo("2027-01-07");
        assertThat(d).doesNotContain("Zubin").doesNotContain("secret words").doesNotContain("+91");
    }

    @Test
    void logsHoldNoText(CapturedOutput output) throws Exception {
        String form = ChargesApi.form("Titlequokka", "FINE", "Descriptionquokka", "FIXED_PER_FLAT", "\"7654321.09\"", "SELECTED_FLATS", List.of(flats.get(0)), DUE);
        charges.issue(admin, form);
        issueNow(form, "f".repeat(64)).andExpect(status().isConflict());
        issueNow(ChargesApi.form("Titlequokka", "FINE", "Descriptionquokka", "FIXED_PER_FLAT", "\"87654321.09\"", "ALL_FLATS", null, DUE), "f".repeat(64)).andExpect(status().isBadRequest());
        owner.update("update bill_sequence set last_number = 999999 where society_id = ?", societyId());
        issueNow(form, charges.token(admin, form)).andExpect(status().isUnprocessableEntity());
        assertThat(output.getAll()).contains("request completed");
        for (String secret : new String[] {"Titlequokka", "Descriptionquokka", "7654321.09"}) {
            assertThat(output.getAll()).as("the log must not contain %s", secret).doesNotContain(secret);
        }
    }
}
