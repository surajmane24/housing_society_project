package com.hsp.flat;

import com.hsp.common.testsupport.OwnerJdbc;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.common.security.Role;
import com.hsp.common.testsupport.AbstractIntegrationTest;
import com.hsp.common.testsupport.TestLogin;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import com.jayway.jsonpath.JsonPath;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

/**
 * Security tester, F-003 slices 0 and A. Each test makes its own societies. Tests named {@code knownGap_} pass while a finding
 * of {@code 05-security-report.md} is open and turn red when it is fixed: then turn them round and drop the prefix.
 */
@ExtendWith(OutputCaptureExtension.class)
class SecurityStructureIT extends AbstractIntegrationTest {

    private static final String PAN = "QWERT6789Z";
    private static final String GSTIN = "27QWERT6789Z1Z5";

    @Autowired MockMvc mvc;
    @Autowired TestLogin login;
    JdbcTemplate jdbc = OwnerJdbc.template();

    private ResultActions doGet(LoggedIn who, String path) throws Exception {
        return mvc.perform(get(path).header("Authorization", who.bearer()));
    }

    private ResultActions doPost(LoggedIn who, String path, String body) throws Exception {
        return mvc.perform(post(path).header("Authorization", who.bearer()).contentType(MediaType.APPLICATION_JSON).content(body));
    }

    private ResultActions doPut(LoggedIn who, String path, String body) throws Exception {
        return mvc.perform(put(path).header("Authorization", who.bearer()).contentType(MediaType.APPLICATION_JSON).content(body));
    }

    private long societyVersion(UUID societyId) {
        return jdbc.queryForObject("select version from society where id = ?", Long.class, societyId);
    }

    /** A complete profile; {@code email} is put in as given (already JSON-escaped). */
    private String profile(long version, String emailJson) {
        return "{\"name\":\"Lotus Heights Society\",\"addressLine1\":\"12 Garden Road\",\"city\":\"Pune\",\"stateCode\":\"MH\","
                + "\"pinCode\":\"411038\",\"email\":" + emailJson + ",\"pan\":\"" + PAN + "\",\"gstin\":\"" + GSTIN + "\","
                + "\"areaBasis\":\"CARPET\",\"version\":" + version + "}";
    }

    private String wing(LoggedIn in, String code) throws Exception {
        return JsonPath.read(doPost(in, "/api/v1/wings", "{\"code\":\"" + code + "\"}").andExpect(status().isCreated()).andReturn().getResponse()
                .getContentAsString(), "$.id");
    }

    private String flatBody(String wingId, String number, String area) {
        return "{\"wingId\":\"" + wingId + "\",\"number\":\"" + number + "\",\"floor\":2,\"type\":\"TWO_BHK\",\"use\":\"RESIDENTIAL\",\"area\":\"" + area
                + "\",\"ownerLivesHere\":true}";
    }

    // ---------- PAN and GSTIN (AC-2.3, design 7.4) ----------

    @Test
    void panAndGstinReachOnlyAdminAndTreasurerAndNeverTheAuditLogOrTheServerLog(CapturedOutput output) throws Exception {
        LoggedIn admin = login.active(Set.of(Role.SOCIETY_ADMIN));
        var society = admin.society();
        doPut(admin, "/api/v1/society", profile(societyVersion(society.getId()), "\"office@lotus.example\"")).andExpect(status().isOk())
                .andExpect(jsonPath("$.pan").value(PAN));

        LoggedIn treasurer = login.active(society, Set.of(Role.TREASURER));
        doGet(treasurer, "/api/v1/society").andExpect(jsonPath("$.pan").value(PAN)).andExpect(jsonPath("$.gstin").value(GSTIN));
        for (Set<Role> roles : List.of(Set.of(Role.COMMITTEE_MEMBER), Set.of(Role.OWNER), Set.of(Role.TENANT), Set.of(Role.FAMILY_MEMBER),
                Set.of(Role.COMMITTEE_MEMBER, Role.OWNER))) {
            LoggedIn other = login.active(society, roles);
            String body = doGet(other, "/api/v1/society").andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
            assertThat(body).as("GET /society for %s", roles).doesNotContain(PAN).doesNotContain(GSTIN);
        }

        // a Treasurer who loses the role sees no PAN with the very next request of the same token
        jdbc.update("update society_member set roles = array['COMMITTEE_MEMBER']::varchar[] where id = ?", treasurer.member().getId());
        String after = doGet(treasurer, "/api/v1/society").andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertThat(after).doesNotContain(PAN).doesNotContain(GSTIN);

        // the audit row names the fields, never the values
        List<String> details = jdbc.queryForList("select detail::text from audit_log where society_id = ?", String.class, society.getId());
        assertThat(details).isNotEmpty().allSatisfy(d -> assertThat(d).doesNotContain(PAN).doesNotContain(GSTIN).doesNotContain("Garden"));
        // MockMvc prints the bodies of failed requests ("Body = ..."); every other line of the run is a log line
        assertThat(output.getAll().lines().filter(l -> !l.contains("Body ="))).noneMatch(l -> l.contains(PAN) || l.contains(GSTIN));
    }

    @Test
    void aTreasurerOrCommitteeMemberCannotWriteTheProfileAndAFieldErrorNeverEchoesTheValue() throws Exception {
        LoggedIn admin = login.active(Set.of(Role.SOCIETY_ADMIN));
        long v = societyVersion(admin.society().getId());
        for (Role role : List.of(Role.TREASURER, Role.COMMITTEE_MEMBER, Role.OWNER)) {
            LoggedIn other = login.active(admin.society(), Set.of(role));
            doPut(other, "/api/v1/society", profile(v, "\"x@y.example\"")).andExpect(status().isForbidden());
        }
        assertThat(societyVersion(admin.society().getId())).isEqualTo(v);
        // a bad PAN gives a field error that does not repeat what was sent
        String bad = profile(v, "\"x@y.example\"").replace(PAN, "SECRET1234");
        String answer = doPut(admin, "/api/v1/society", bad).andExpect(status().isBadRequest()).andReturn().getResponse().getContentAsString();
        assertThat(answer).contains("pan").doesNotContain("SECRET1234");
    }

    // ---------- O-S1 on the society e-mail (design 3.1: "email: empty or valid") ----------

    /**
     * F-003/SEC-1 (fixed in T-B0). The e-mail of the society and the own e-mail of PUT /me carry {@code @SafeText}: right-to-left
     * override, zero-width characters and the C1 control NEL are refused with a field error on {@code email}.
     */
    @Test
    void theEmailFieldsRefuseHiddenAndDirectionCharacters() throws Exception {
        LoggedIn admin = login.active(Set.of(Role.SOCIETY_ADMIN));
        UUID id = admin.society().getId();
        long before = societyVersion(id);
        for (String email : List.of("\"off\\u202Eice@lotus.example\"", "\"off\\u200Bice@lotus.example\"", "\"office@lo\\u200Btus.example\"",
                "\"off\\u2066ice@lotus.example\"", "\"off\\u00ADice@lotus.example\"", "\"\\u202Eoffice@lotus.example\"",
                "\"off\\u0085ice@lotus.example\"")) {
            doPut(admin, "/api/v1/society", profile(societyVersion(id), email)).andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.fieldErrors[?(@.field=='email')]").isNotEmpty());
        }
        assertThat(societyVersion(id)).isEqualTo(before);
        LoggedIn tenant = login.active(admin.society(), Set.of(Role.TENANT));
        // since F-025 the own address is not part of PUT /me but of its own change
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post("/api/v1/me/login-email/change/new-address").header("Authorization", tenant.bearer())
                .contentType(MediaType.APPLICATION_JSON).content("{\"email\":\"off\\u202Eice@lotus.example\"}"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.fieldErrors[?(@.field=='email')]").isNotEmpty());
    }

    /** F-003/BUG-2 (fixed in T-B0): the length of the society name counts the stripped text. */
    @Test
    void theSocietyNameLengthCountsTheStrippedText() throws Exception {
        LoggedIn admin = login.active(Set.of(Role.SOCIETY_ADMIN));
        long v = societyVersion(admin.society().getId());
        doPut(admin, "/api/v1/society", profile(v, "\"x@y.example\"").replace("\"name\":\"Lotus Heights Society\"", "\"name\":\"  A  \""))
                .andExpect(status().isBadRequest())
                // F-003/BUG-7: the limits are filled in, no braces are left in the text
                .andExpect(jsonPath("$.fieldErrors[?(@.field=='name')].message").value("Length must be between 2 and 150"));
    }

    @Test
    void aTooLongSearchTextNamesItsLimit() throws Exception {
        LoggedIn admin = login.active(Set.of(Role.SOCIETY_ADMIN));
        doGet(admin, "/api/v1/flats?search=" + "a".repeat(101)).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors[?(@.field=='search')].message").value("Length must be between 0 and 100"));
    }

    @Test
    void theSocietyEmailRefusesLineBreaksAndControlCharacters() throws Exception {
        LoggedIn admin = login.active(Set.of(Role.SOCIETY_ADMIN));
        UUID id = admin.society().getId();
        for (String email : List.of("\"office@lotus.example\\r\\nBcc: x@evil.example\"", "\"\\\"a\\r\\nb\\\"@lotus.example\"",
                "\"a\\u0000b@lotus.example\"", "\"office@lotus.example\\n\"")) {
            int code = doPut(admin, "/api/v1/society", profile(societyVersion(id), email)).andReturn().getResponse().getStatus();
            assertThat(code).as("email %s", email).isEqualTo(400);
        }
    }

    // ---------- society isolation through unique values and the body ----------

    @Test
    void aWingCodeOrFlatNumberOfAnotherSocietyIsNoOracleAndIdsInTheBodyAreIgnored() throws Exception {
        LoggedIn a = login.active(Set.of(Role.SOCIETY_ADMIN));
        LoggedIn b = login.active(Set.of(Role.SOCIETY_ADMIN));
        String wingA = wing(a, "A");
        doPost(a, "/api/v1/flats", flatBody(wingA, "101", "700")).andExpect(status().isCreated());

        // the same code and number in society B: created, no "already used" answer about A
        String wingB = JsonPath.read(doPost(b, "/api/v1/wings", "{\"code\":\"a\",\"societyId\":\"" + a.society().getId() + "\",\"id\":\"" + wingA + "\"}")
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString(), "$.id");
        assertThat(wingB).isNotEqualTo(wingA);
        String extra = flatBody(wingB, "101", "700").replace("}", ",\"societyId\":\"" + a.society().getId() + "\",\"id\":\"" + wingA
                + "\",\"label\":\"Z-9\",\"occupancy\":\"RENTED\",\"hasHistory\":true}");
        doPost(b, "/api/v1/flats", extra).andExpect(status().isCreated()).andExpect(jsonPath("$.label").value("a-101"))
                .andExpect(jsonPath("$.occupancy").value("VACANT")).andExpect(jsonPath("$.hasHistory").value(false));

        assertThat(jdbc.queryForObject("select count(*) from wing where society_id = ?", Long.class, a.society().getId())).isEqualTo(1);
        assertThat(jdbc.queryForObject("select count(*) from flat where society_id = ?", Long.class, a.society().getId())).isEqualTo(1);
        assertThat(jdbc.queryForObject("select count(*) from flat where society_id = ?", Long.class, b.society().getId())).isEqualTo(1);
    }

    @Test
    void theDatabaseRefusesAFlatThatPointsToAWingOfAnotherSociety() {
        LoggedIn a = login.active(Set.of(Role.SOCIETY_ADMIN));
        LoggedIn b = login.active(Set.of(Role.SOCIETY_ADMIN));
        UUID wingA = UUID.randomUUID();
        jdbc.update("insert into wing (id, society_id, created_at, created_by, updated_at, updated_by, code) values (?, ?, now(), 't', now(), 't', 'A')",
                wingA, a.society().getId());
        org.assertj.core.api.Assertions.assertThatThrownBy(() -> jdbc.update(
                "insert into flat (id, society_id, created_at, created_by, updated_at, updated_by, wing_id, number, floor, type, use, area) "
                        + "values (?, ?, now(), 't', now(), 't', ?, '1', 0, 'ONE_BHK', 'RESIDENTIAL', 1)",
                UUID.randomUUID(), b.society().getId(), wingA)).hasMessageContaining("fk_flat_wing");
    }

    // ---------- deleted rows, audit, odd numbers ----------

    @Test
    void aDeletedWingOrFlatIsGoneForEveryPathAndEveryWriteIsAuditedWithActorAndSociety() throws Exception {
        LoggedIn admin = login.active(Set.of(Role.SOCIETY_ADMIN));
        String wingId = wing(admin, "D");
        String flatId = JsonPath.read(doPost(admin, "/api/v1/flats", flatBody(wingId, "1", "500")).andReturn().getResponse().getContentAsString(), "$.id");
        mvc.perform(delete("/api/v1/flats/" + flatId).param("version", "0").header("Authorization", admin.bearer())).andExpect(status().isNoContent());
        mvc.perform(delete("/api/v1/wings/" + wingId).param("version", "0").header("Authorization", admin.bearer())).andExpect(status().isNoContent());

        doGet(admin, "/api/v1/flats/" + flatId).andExpect(status().isNotFound());
        doGet(admin, "/api/v1/wings/" + wingId).andExpect(status().isNotFound());
        doPut(admin, "/api/v1/flats/" + flatId, flatBody(wingId, "1", "500").replace("}", ",\"version\":0}")).andExpect(status().isNotFound());
        doPut(admin, "/api/v1/wings/" + wingId, "{\"code\":\"D\",\"version\":0}").andExpect(status().isNotFound());
        doPost(admin, "/api/v1/flats", flatBody(wingId, "2", "500")).andExpect(status().isNotFound());
        assertThat(JsonPath.<List<?>>read(doGet(admin, "/api/v1/flats").andReturn().getResponse().getContentAsString(), "$.items")).isEmpty();

        List<Map<String, Object>> rows = jdbc.queryForList(
                "select action, actor, request_id from audit_log where society_id = ? and target_type in ('wing', 'flat')",
                admin.society().getId());
        // F-024 B-023: the order of two rows of the same instant is not defined, so the order is not asserted
        assertThat(rows).extracting(r -> r.get("action")).containsExactlyInAnyOrder("WING_CREATED", "FLAT_CREATED", "FLAT_DELETED", "WING_DELETED");
        assertThat(rows).allSatisfy(r -> assertThat(r.get("actor")).isEqualTo(admin.person().getId().toString()));
    }

    /**
     * F-003/SEC-2 (fixed in T-B0). Hibernate 7 writes the database error under {@code org.hibernate.orm.jdbc.error}; that
     * category is switched off too, so neither the database text nor a value of a duplicate reaches the log.
     */
    @Test
    void theDatabaseErrorTextOfADuplicateDoesNotReachTheLog(CapturedOutput output) throws Exception {
        LoggedIn admin = login.active(Set.of(Role.SOCIETY_ADMIN));
        wing(admin, "Q7");
        doPost(admin, "/api/v1/wings", "{\"code\":\"q7\"}").andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("DUPLICATE_VALUE"));
        assertThat(output.getAll()).doesNotContain("org.hibernate.orm.jdbc.error").doesNotContain("duplicate key value");
        assertThat(output.getAll()).doesNotContain("Detail:").doesNotContain("Key (");
    }

    @Test
    void anAreaWithAHugeExponentIsRefusedAtOnce() throws Exception {
        LoggedIn admin = login.active(Set.of(Role.SOCIETY_ADMIN));
        String wingId = wing(admin, "E");
        long start = System.nanoTime();
        for (String area : List.of("1e999999999", "1e-999999999", "9".repeat(900), "0." + "0".repeat(900) + "1")) {
            doPost(admin, "/api/v1/flats", flatBody(wingId, "1", area)).andExpect(status().isBadRequest());
        }
        assertThat((System.nanoTime() - start) / 1_000_000).isLessThan(3_000);
    }
}
