package com.hsp.society;

import com.hsp.common.testsupport.OwnerJdbc;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.common.security.Role;
import com.hsp.common.testsupport.AbstractIntegrationTest;
import com.hsp.common.testsupport.TestLogin;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

/** F-003 US-2: the society profile (AC-2.1 to 2.5, AC-1.10). Every test makes its own society, so the order does not matter. */
class SocietyProfileIT extends AbstractIntegrationTest {

    @Autowired MockMvc mvc;
    @Autowired TestLogin login;
    JdbcTemplate jdbc = OwnerJdbc.template();

    private String body(long version, String... overrides) {
        Map<String, String> v = new java.util.LinkedHashMap<>(Map.ofEntries(
                Map.entry("name", "\"Lotus Heights Society\""), Map.entry("registrationNo", "\"PUN/HSG/123/2015\""),
                Map.entry("registrationDate", "\"2015-04-01\""), Map.entry("addressLine1", "\"12 Garden Road\""),
                Map.entry("addressLine2", "\"Near the park\""), Map.entry("locality", "\"Kothrud\""), Map.entry("city", "\"Pune\""),
                Map.entry("stateCode", "\"MH\""), Map.entry("pinCode", "\"411038\""), Map.entry("email", "\"office@lotus.example\""),
                Map.entry("phone", "\"020 2345 6789\""), Map.entry("pan", "\"abcde1234f\""), Map.entry("gstin", "\"27ABCDE1234F1Z5\""),
                Map.entry("areaBasis", "\"BUILT_UP\"")));
        for (int i = 0; i < overrides.length; i += 2) {
            v.put(overrides[i], overrides[i + 1]);
        }
        StringBuilder sb = new StringBuilder("{");
        v.forEach((k, value) -> sb.append("\"").append(k).append("\":").append(value).append(","));
        return sb.append("\"version\":").append(version).append("}").toString();
    }

    private ResultActions show(LoggedIn in) throws Exception {
        return mvc.perform(get("/api/v1/society").header("Authorization", in.bearer()));
    }

    private ResultActions save(LoggedIn in, String body) throws Exception {
        return mvc.perform(put("/api/v1/society").header("Authorization", in.bearer()).contentType(MediaType.APPLICATION_JSON).content(body));
    }

    private long version(UUID societyId) {
        return jdbc.queryForObject("select version from society where id = ?", Long.class, societyId);
    }

    @Test
    void aNewSocietyHasOnlyANameAndCarpetAreaAndIsNotComplete() throws Exception {
        LoggedIn admin = login.active(Set.of(Role.SOCIETY_ADMIN));
        show(admin).andExpect(status().isOk()).andExpect(jsonPath("$.id").value(admin.society().getId().toString()))
                .andExpect(jsonPath("$.name").value(admin.society().getName())).andExpect(jsonPath("$.areaBasis").value("CARPET"))
                .andExpect(jsonPath("$.profileComplete").value(false)).andExpect(jsonPath("$.addressLine1").doesNotExist());
    }

    @Test
    void theAdminSavesTheProfileAndGetsItBackNormalised() throws Exception {
        LoggedIn admin = login.active(Set.of(Role.SOCIETY_ADMIN));
        save(admin, body(version(admin.society().getId()))).andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Lotus Heights Society")).andExpect(jsonPath("$.registrationDate").value("2015-04-01"))
                .andExpect(jsonPath("$.stateCode").value("MH")).andExpect(jsonPath("$.phone").value("+912023456789"))
                .andExpect(jsonPath("$.pan").value("ABCDE1234F")).andExpect(jsonPath("$.gstin").value("27ABCDE1234F1Z5"))
                .andExpect(jsonPath("$.areaBasis").value("BUILT_UP")).andExpect(jsonPath("$.profileComplete").value(true))
                .andExpect(jsonPath("$.version").value(1));
        show(admin).andExpect(jsonPath("$.city").value("Pune")).andExpect(jsonPath("$.locality").value("Kothrud"));
    }

    @Test
    void emptyTextsAreStoredAsNothingAndOnlyTheFourRequiredFieldsAreNeededForComplete() throws Exception {
        LoggedIn admin = login.active(Set.of(Role.SOCIETY_ADMIN));
        save(admin, body(version(admin.society().getId()), "registrationNo", "\"\"", "registrationDate", "null", "addressLine2", "\"  \"", "locality",
                "null", "email", "\"\"", "phone", "\"\"", "pan", "\"\"", "gstin", "\"\"")).andExpect(status().isOk())
                .andExpect(jsonPath("$.registrationNo").doesNotExist()).andExpect(jsonPath("$.addressLine2").doesNotExist())
                .andExpect(jsonPath("$.pan").doesNotExist()).andExpect(jsonPath("$.profileComplete").value(true));
    }

    @Test
    void everyFieldRuleGivesAFieldError() throws Exception {
        LoggedIn admin = login.active(Set.of(Role.SOCIETY_ADMIN));
        long v = version(admin.society().getId());
        String[][] bad = {
                {"name", "\"A\"", "name"}, {"name", "\"=cmd\"", "name"}, {"name", "\"Lotus\\u200bHeights\"", "name"},
                {"addressLine1", "\"\"", "addressLine1"}, {"addressLine1", "null", "addressLine1"}, {"city", "\"\"", "city"},
                {"stateCode", "\"XX\"", "stateCode"}, {"stateCode", "\"mh\"", "stateCode"}, {"stateCode", "\"\"", "stateCode"},
                {"pinCode", "\"011001\"", "pinCode"}, {"pinCode", "\"41103\"", "pinCode"}, {"pinCode", "\"4110381\"", "pinCode"},
                {"email", "\"not an email\"", "email"}, {"phone", "\"12345\"", "phone"}, {"phone", "\"0123456789\"", "phone"},
                {"pan", "\"ABCDE12345\"", "pan"}, {"pan", "\"ABCD1234F\"", "pan"}, {"gstin", "\"27ABCDE1234F1X5\"", "gstin"},
                {"gstin", "\"12345\"", "gstin"}, {"registrationDate", "\"2999-01-01\"", "registrationDate"},
                {"registrationNo", "\"x\\ty\"", "registrationNo"}, {"name", "\"" + "x".repeat(151) + "\"", "name"}};
        for (String[] b : bad) {
            save(admin, body(v, b[0], b[1])).andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                    .andExpect(jsonPath("$.fieldErrors[?(@.field=='" + b[2] + "')]").exists());
        }
        save(admin, body(v, "areaBasis", "\"HUGE\"")).andExpect(status().isBadRequest());
        save(admin, body(v).replace("\"version\":" + v, "\"version\":null")).andExpect(status().isBadRequest());
        assertThat(version(admin.society().getId())).as("nothing was saved").isEqualTo(v);
    }

    @Test
    void aSecondSaveWithTheOldVersionIsRefusedWith409() throws Exception {
        LoggedIn admin = login.active(Set.of(Role.SOCIETY_ADMIN));
        long v = version(admin.society().getId());
        save(admin, body(v)).andExpect(status().isOk());
        save(admin, body(v, "city", "\"Mumbai\"")).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("CONCURRENT_MODIFICATION"));
        show(admin).andExpect(jsonPath("$.city").value("Pune"));
    }

    @Test
    void panAndGstinAreShownToTheTreasurerAndTheAdminButNotToTheCommitteeMemberOrAResident() throws Exception {
        LoggedIn admin = login.active(Set.of(Role.SOCIETY_ADMIN));
        save(admin, body(version(admin.society().getId()))).andExpect(status().isOk());
        LoggedIn treasurer = login.active(admin.society(), Set.of(Role.TREASURER));
        LoggedIn committee = login.active(admin.society(), Set.of(Role.COMMITTEE_MEMBER));
        LoggedIn owner = login.active(admin.society(), Set.of(Role.OWNER));
        show(treasurer).andExpect(status().isOk()).andExpect(jsonPath("$.pan").value("ABCDE1234F")).andExpect(jsonPath("$.gstin").value("27ABCDE1234F1Z5"));
        for (LoggedIn who : List.of(committee, owner)) {
            show(who).andExpect(status().isOk()).andExpect(jsonPath("$.name").value("Lotus Heights Society")).andExpect(jsonPath("$.city").value("Pune"))
                    .andExpect(jsonPath("$.pan").doesNotExist()).andExpect(jsonPath("$.gstin").doesNotExist());
        }
        // the answer to a write also hides them from somebody who may not see them (only an admin writes, so the admin sees them)
        save(treasurer, body(1)).andExpect(status().isForbidden());
        save(committee, body(1)).andExpect(status().isForbidden());
        save(owner, body(1)).andExpect(status().isForbidden());
    }

    @Test
    void everyMemberSeesOnlyTheSocietyOfHisSession() throws Exception {
        LoggedIn a = login.active(Set.of(Role.SOCIETY_ADMIN));
        LoggedIn b = login.active(Set.of(Role.SOCIETY_ADMIN));
        save(a, body(version(a.society().getId()))).andExpect(status().isOk());
        show(b).andExpect(jsonPath("$.id").value(b.society().getId().toString())).andExpect(jsonPath("$.city").doesNotExist());
        // an id in the request is ignored: there is none to give (the path has no id, the body's fields are the form's fields)
        save(b, body(version(b.society().getId()), "city", "\"Nashik\"").replace("{", "{\"id\":\"" + a.society().getId() + "\",")).andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(b.society().getId().toString()));
        show(a).andExpect(jsonPath("$.city").value("Pune"));
    }

    @Test
    void aChangeWritesOneAuditRowThatNamesTheFieldsAndNotTheValues() throws Exception {
        LoggedIn admin = login.active(Set.of(Role.SOCIETY_ADMIN));
        UUID id = admin.society().getId();
        save(admin, body(version(id))).andExpect(status().isOk());
        String detail = jdbc.queryForObject("select detail::text from audit_log where action = 'SOCIETY_PROFILE_CHANGED' and target_id = ?", String.class, id);
        assertThat(detail).contains("pan").contains("gstin").contains("city").contains("areaBasis").doesNotContain("ABCDE1234F").doesNotContain("Garden Road");
        // saving the same values again changes nothing and writes nothing
        save(admin, body(version(id))).andExpect(status().isOk());
        assertThat(jdbc.queryForObject("select count(*) from audit_log where action = 'SOCIETY_PROFILE_CHANGED' and target_id = ?", Integer.class, id)).isEqualTo(1);
    }

    @Test
    void anAdminWhoWasDeactivatedWhileTheSaveWaitedIsRefused() throws Exception {
        LoggedIn admin = login.active(Set.of(Role.SOCIETY_ADMIN));
        LoggedIn other = login.active(admin.society(), Set.of(Role.SOCIETY_ADMIN));
        jdbc.update("update society_member set status = 'DEACTIVATED' where id = ?", admin.member().getId());
        // the request is let in only if the session is valid; after deactivation the session is refused (401) or the check says 403
        int code = save(admin, body(version(admin.society().getId()))).andReturn().getResponse().getStatus();
        assertThat(code).isIn(401, 403);
        save(other, body(version(admin.society().getId()))).andExpect(status().isOk());
    }

    @Test
    void withoutALoginTheSocietyIsNotShown() throws Exception {
        mvc.perform(get("/api/v1/society")).andExpect(status().isUnauthorized());
        mvc.perform(put("/api/v1/society").contentType(MediaType.APPLICATION_JSON).content("{}")).andExpect(status().isUnauthorized());
    }
}
