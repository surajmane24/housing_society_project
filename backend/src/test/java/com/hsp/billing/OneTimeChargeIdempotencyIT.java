package com.hsp.billing;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.common.security.Role;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import com.jayway.jsonpath.JsonPath;
import java.time.YearMonth;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

/** F-006 AC-2.4 (design 5.3): the same request twice gives one charge; the key with other content or from another person is refused. */
class OneTimeChargeIdempotencyIT extends OneTimeSupport {

    private String form;
    private String token;
    private final String key = UUID.randomUUID().toString();

    @BeforeEach
    void world() throws Exception {
        society("ID", 2, "500.00", TODAY, YearMonth.of(2026, 12), OFF);
        useCharges();
        form = ChargesApi.fixed("Lift repair", "100.00", DUE, flats.get(0), flats.get(1));
        token = charges.token(admin, form);
    }

    private String first() throws Exception {
        return JsonPath.read(charges.issue(admin, key, form, token).andExpect(status().isCreated()).andReturn().getResponse().getContentAsString(), "$.id");
    }

    private void onlyOne() {
        assertThat(count("one_time_charge")).isEqualTo(1);
        assertThat(count("bill")).isEqualTo(2);
        assertThat(count("audit_log", "action = 'ONE_TIME_CHARGE_ISSUED'")).isEqualTo(1);
        assertThat(lastNumber()).isEqualTo(2);
    }

    @Test
    void theSameRequestAgainGivesTheSameCharge() throws Exception {
        String id = first();
        charges.issue(admin, key, form, token).andExpect(status().isOk()).andExpect(jsonPath("$.id").value(id)).andExpect(jsonPath("$.liveBills").value(2));
        // the cleaned form counts, and the order of the flats does not
        charges.issue(admin, key, ChargesApi.fixed("  Lift repair ", "100", DUE, flats.get(1), flats.get(0)), token).andExpect(status().isOk()).andExpect(jsonPath("$.id").value(id));
        onlyOne();
    }

    /** Trap 7: the repeat check stands before the token check. */
    @Test
    void aRepeatAfterTheFlatsChangedStillReturnsTheCharge() throws Exception {
        String id = first();
        owner.update("update flat set area = 900.00 where society_id = ?", societyId());
        day(TODAY.plusDays(1));
        charges.issue(admin, key, form, token).andExpect(status().isOk()).andExpect(jsonPath("$.id").value(id));
        onlyOne();
    }

    @Test
    void theSameKeyWithOtherContentIsRefusedWithTheSavedCharge() throws Exception {
        String id = first();
        String other = ChargesApi.fixed("Lift repair", "101.00", DUE, flats.get(0), flats.get(1));
        charges.issue(admin, key, other, charges.token(admin, other)).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("CHARGE_ALREADY_ISSUED")).andExpect(jsonPath("$.chargeId").value(id));
        onlyOne();
    }

    @Test
    void theSameKeyFromAnotherMemberIsRefusedAndAnotherSocietyHasItsOwnKeys() throws Exception {
        first();
        LoggedIn treasurer = login.login(login.member(admin.society(), Set.of(Role.TREASURER), com.hsp.people.entity.MemberStatus.ACTIVE), "WEB");
        charges.issue(treasurer, key, form, token).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("CHARGE_ALREADY_ISSUED"));
        onlyOne();
        LoggedIn other = login.active(Set.of(Role.SOCIETY_ADMIN));
        api.flat(other, api.wing(other, "ID"), "1");
        String all = ChargesApi.fixed("Lift repair", "100.00", DUE);
        charges.issue(other, key, all, charges.token(other, all)).andExpect(status().isCreated());
        onlyOne();
    }

    @Test
    void theKeyIsRequiredAndMustBeAUuid() throws Exception {
        charges.issue(admin, "not-a-uuid", form, token).andExpect(status().isBadRequest()).andExpect(jsonPath("$.fieldErrors[0].field").value("idempotencyKey")).andExpect(jsonPath("$.fieldErrors[0].messageKey").value("validation.invalid"));
        mvc.perform(MockMvcRequestBuilders.post(ChargesApi.URL).header("Authorization", admin.bearer()).contentType(MediaType.APPLICATION_JSON).content(ChargesApi.issueBody(form, token)))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.fieldErrors[0].field").value("idempotencyKey")).andExpect(jsonPath("$.fieldErrors[0].messageKey").value("validation.required"));
        nothingOfAChargeWasSaved();
    }
}
