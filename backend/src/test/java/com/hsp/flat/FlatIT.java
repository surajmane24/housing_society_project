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
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

/** F-003 US-4: flats (AC-4.1 to 4.3, 4.5, 4.6, 4.8, E-2, E-19, society isolation). Each test makes its own society and wings. */
class FlatIT extends AbstractIntegrationTest {

    @Autowired MockMvc mvc;
    @Autowired TestLogin login;
    JdbcTemplate jdbc = OwnerJdbc.template();

    private LoggedIn admin() {
        return login.active(Set.of(Role.SOCIETY_ADMIN));
    }

    private String wing(LoggedIn in, String code) throws Exception {
        String body = mvc.perform(post("/api/v1/wings").header("Authorization", in.bearer()).contentType(MediaType.APPLICATION_JSON).content("{\"code\":\"" + code + "\"}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return JsonPath.read(body, "$.id");
    }

    private String flatJson(String wingId, String number, String area, String... overrides) {
        java.util.Map<String, String> v = new java.util.LinkedHashMap<>();
        v.put("wingId", "\"" + wingId + "\"");
        v.put("number", "\"" + number + "\"");
        v.put("floor", "3");
        v.put("type", "\"TWO_BHK\"");
        v.put("use", "\"RESIDENTIAL\"");
        v.put("area", area);
        v.put("shareCertificateNo", "\"SC-77\"");
        v.put("ownerLivesHere", "true");
        for (int i = 0; i < overrides.length; i += 2) {
            v.put(overrides[i], overrides[i + 1]);
        }
        StringBuilder sb = new StringBuilder("{");
        v.forEach((k, value) -> sb.append("\"").append(k).append("\":").append(value).append(","));
        sb.setLength(sb.length() - 1);
        return sb.append("}").toString();
    }

    private ResultActions create(LoggedIn in, String body) throws Exception {
        return mvc.perform(post("/api/v1/flats").header("Authorization", in.bearer()).contentType(MediaType.APPLICATION_JSON).content(body));
    }

    private String flat(LoggedIn in, String wingId, String number) throws Exception {
        String body = create(in, flatJson(wingId, number, "\"850.00\"")).andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return JsonPath.read(body, "$.id");
    }

    private long version(String flatId) {
        return jdbc.queryForObject("select version from flat where id = ?", Long.class, UUID.fromString(flatId));
    }

    @Test
    void anAdminCreatesAFlatAndReadsItBackWithTheLabelAndTheAreaAsText() throws Exception {
        LoggedIn admin = admin();
        String a = wing(admin, "A");
        create(admin, flatJson(a, "302", "850.5")).andExpect(status().isCreated()).andExpect(jsonPath("$.label").value("A-302"))
                .andExpect(jsonPath("$.area").value("850.50")).andExpect(jsonPath("$.areaBasis").value("CARPET"))
                .andExpect(jsonPath("$.wing.code").value("A")).andExpect(jsonPath("$.floor").value(3)).andExpect(jsonPath("$.type").value("TWO_BHK"))
                .andExpect(jsonPath("$.shareCertificateNo").value("SC-77")).andExpect(jsonPath("$.ownerLivesHere").value(true))
                .andExpect(jsonPath("$.occupancy").value("VACANT")).andExpect(jsonPath("$.hasHistory").value(false))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.header().exists("Location"));
        mvc.perform(get("/api/v1/flats").header("Authorization", admin.bearer())).andExpect(jsonPath("$.items[0].label").value("A-302"))
                .andExpect(jsonPath("$.items[0].area").value("850.50")).andExpect(jsonPath("$.items[0].occupancy").value("VACANT"));
    }

    @Test
    void theAreaFollowsTheRulesOfAC43() throws Exception {
        LoggedIn admin = admin();
        String a = wing(admin, "A");
        int n = 0;
        for (String good : new String[] {"0.01", "1", "99999.99", "850.5", "\"850.25\""}) {
            create(admin, flatJson(a, "G" + n++, good)).andExpect(status().isCreated());
        }
        for (String bad : new String[] {"0", "0.00", "-5", "100000", "100000.00", "850.255", "\"abc\"", "null"}) {
            ResultActions r = create(admin, flatJson(a, "B" + n++, bad));
            r.andExpect(status().isBadRequest());
        }
        create(admin, flatJson(a, "B99", "850").replace("\"area\":850,", "")).andExpect(status().isBadRequest()).andExpect(jsonPath("$.fieldErrors[?(@.field=='area')]").exists());
    }

    @Test
    void theOtherFieldRulesGiveFieldErrors() throws Exception {
        LoggedIn admin = admin();
        String a = wing(admin, "A");
        String[][] bad = {
                {"number", "\"\"", "number"}, {"number", "\"A 302\"", "number"}, {"number", "\"-302\"", "number"}, {"number", "\"12345678901\"", "number"},
                {"number", "\"3\\u200b02\"", "number"}, {"floor", "-4", "floor"}, {"floor", "201", "floor"}, {"floor", "null", "floor"},
                {"type", "\"CASTLE\"", "type"}, {"use", "\"MIXED\"", "use"}, {"wingId", "null", "wingId"},
                {"shareCertificateNo", "\"" + "x".repeat(31) + "\"", "shareCertificateNo"}, {"shareCertificateNo", "\"a\\tb\"", "shareCertificateNo"},
                {"ownerLivesHere", "null", "ownerLivesHere"}};
        for (String[] b : bad) {
            ResultActions r = create(admin, flatJson(a, "101", "\"850.00\"", b[0], b[1]));
            r.andExpect(status().isBadRequest());
            if (!b[0].equals("type") && !b[0].equals("use")) {
                r.andExpect(jsonPath("$.fieldErrors[?(@.field=='" + b[2] + "')]").exists());
            }
        }
        // the limits themselves are fine
        create(admin, flatJson(a, "A/1-B2", "\"1\"", "floor", "-3")).andExpect(status().isCreated());
        create(admin, flatJson(a, "0123456789", "\"1\"", "floor", "200")).andExpect(status().isCreated());
    }

    @Test
    void aNumberIsUniqueInItsWingIgnoringCaseButNotAcrossWings() throws Exception {
        LoggedIn admin = admin();
        String a = wing(admin, "A");
        String b = wing(admin, "B");
        flat(admin, a, "10a");
        create(admin, flatJson(a, "10A", "\"1\"")).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("DUPLICATE_VALUE"))
                .andExpect(jsonPath("$.fieldErrors[0].field").value("number"));
        create(admin, flatJson(b, "10A", "\"1\"")).andExpect(status().isCreated());
    }

    @Test
    void aFlatCannotBeCreatedInAWingOfAnotherSociety() throws Exception {
        LoggedIn blue = admin();
        String blueWing = wing(blue, "A");
        LoggedIn green = admin();
        create(green, flatJson(blueWing, "1", "\"1\"")).andExpect(status().isNotFound());
        create(green, flatJson(UUID.randomUUID().toString(), "1", "\"1\"")).andExpect(status().isNotFound());
    }

    @Test
    void aChangeChecksTheVersionAndWritesAnAuditRowWithTheOldAndNewArea() throws Exception {
        LoggedIn admin = admin();
        String a = wing(admin, "A");
        String id = flat(admin, a, "101");
        long v = version(id);
        mvc.perform(put("/api/v1/flats/" + id).header("Authorization", admin.bearer()).contentType(MediaType.APPLICATION_JSON)
                .content(flatJson(a, "101", "\"900.00\"", "version", String.valueOf(v)))).andExpect(status().isOk())
                .andExpect(jsonPath("$.area").value("900.00")).andExpect(jsonPath("$.version").value(v + 1));
        mvc.perform(put("/api/v1/flats/" + id).header("Authorization", admin.bearer()).contentType(MediaType.APPLICATION_JSON)
                .content(flatJson(a, "101", "\"950.00\"", "version", String.valueOf(v)))).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("CONCURRENT_MODIFICATION"));
        mvc.perform(put("/api/v1/flats/" + id).header("Authorization", admin.bearer()).contentType(MediaType.APPLICATION_JSON)
                .content(flatJson(a, "101", "\"950.00\""))).andExpect(status().isBadRequest());
        String detail = jdbc.queryForObject("select detail::text from audit_log where action = 'FLAT_CHANGED' and target_id = ?", String.class, UUID.fromString(id));
        assertThat(detail).contains("area").contains("850.00").contains("900.00").contains("A-101");
        // the same values again change nothing, not even the version, and write no row
        mvc.perform(put("/api/v1/flats/" + id).header("Authorization", admin.bearer()).contentType(MediaType.APPLICATION_JSON)
                .content(flatJson(a, "101", "\"900.00\"", "version", String.valueOf(v + 1)))).andExpect(status().isOk()).andExpect(jsonPath("$.version").value(v + 1));
        assertThat(jdbc.queryForObject("select count(*) from audit_log where action = 'FLAT_CHANGED' and target_id = ?", Integer.class, UUID.fromString(id))).isEqualTo(1);
    }

    @Test
    void aFlatMovesToAnotherWingAndTheLabelFollows() throws Exception {
        LoggedIn admin = admin();
        String a = wing(admin, "A");
        String b = wing(admin, "B");
        String id = flat(admin, a, "101");
        mvc.perform(put("/api/v1/flats/" + id).header("Authorization", admin.bearer()).contentType(MediaType.APPLICATION_JSON)
                .content(flatJson(b, "101", "\"850.00\"", "version", String.valueOf(version(id))))).andExpect(status().isOk()).andExpect(jsonPath("$.label").value("B-101"));
    }

    @Test
    void renamingAWingChangesTheLabelOfItsFlatsWithoutTouchingThem() throws Exception {
        LoggedIn admin = admin();
        String a = wing(admin, "A");
        String id = flat(admin, a, "101");
        long flatVersion = version(id);
        long wingVersion = jdbc.queryForObject("select version from wing where id = ?", Long.class, UUID.fromString(a));
        mvc.perform(put("/api/v1/wings/" + a).header("Authorization", admin.bearer()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"code\":\"North\",\"version\":" + wingVersion + "}")).andExpect(status().isOk());
        mvc.perform(get("/api/v1/flats/" + id).header("Authorization", admin.bearer())).andExpect(jsonPath("$.label").value("North-101"));
        assertThat(version(id)).isEqualTo(flatVersion);
    }

    @Test
    void aFlatCanBeDeletedAndItsNumberIsFreeAgain() throws Exception {
        LoggedIn admin = admin();
        String a = wing(admin, "A");
        String id = flat(admin, a, "101");
        mvc.perform(delete("/api/v1/flats/" + id + "?version=" + (version(id) + 3)).header("Authorization", admin.bearer())).andExpect(status().isConflict());
        mvc.perform(delete("/api/v1/flats/" + id + "?version=" + version(id)).header("Authorization", admin.bearer())).andExpect(status().isNoContent());
        mvc.perform(get("/api/v1/flats/" + id).header("Authorization", admin.bearer())).andExpect(status().isNotFound());
        flat(admin, a, "101");
        String detail = jdbc.queryForObject("select detail::text from audit_log where action = 'FLAT_DELETED' and target_id = ?", String.class, UUID.fromString(id));
        assertThat(detail).contains("A-101");
    }

    @Test
    void theListFiltersSearchesPagesAndSorts() throws Exception {
        LoggedIn admin = admin();
        String a = wing(admin, "A");
        String b = wing(admin, "B");
        flat(admin, b, "201");
        flat(admin, a, "302");
        flat(admin, a, "101");
        create(admin, flatJson(b, "S1", "\"120\"", "type", "\"SHOP\"", "use", "\"COMMERCIAL\"", "floor", "0")).andExpect(status().isCreated());
        // default sort: wing code, then number
        mvc.perform(get("/api/v1/flats").header("Authorization", admin.bearer())).andExpect(jsonPath("$.totalItems").value(4))
                .andExpect(jsonPath("$.items[0].label").value("A-101")).andExpect(jsonPath("$.items[1].label").value("A-302"))
                .andExpect(jsonPath("$.items[2].label").value("B-201")).andExpect(jsonPath("$.items[3].label").value("B-S1"));
        mvc.perform(get("/api/v1/flats?sort=label,desc").header("Authorization", admin.bearer())).andExpect(jsonPath("$.items[0].label").value("B-S1"));
        mvc.perform(get("/api/v1/flats?sort=floor,asc&sort=label,asc").header("Authorization", admin.bearer())).andExpect(jsonPath("$.items[0].label").value("B-S1"));
        mvc.perform(get("/api/v1/flats?wingId=" + b).header("Authorization", admin.bearer())).andExpect(jsonPath("$.totalItems").value(2));
        mvc.perform(get("/api/v1/flats?type=SHOP").header("Authorization", admin.bearer())).andExpect(jsonPath("$.items[0].label").value("B-S1")).andExpect(jsonPath("$.totalItems").value(1));
        mvc.perform(get("/api/v1/flats?use=COMMERCIAL").header("Authorization", admin.bearer())).andExpect(jsonPath("$.totalItems").value(1));
        mvc.perform(get("/api/v1/flats?search=a-30").header("Authorization", admin.bearer())).andExpect(jsonPath("$.items[0].label").value("A-302")).andExpect(jsonPath("$.totalItems").value(1));
        mvc.perform(get("/api/v1/flats?search=A302").header("Authorization", admin.bearer())).andExpect(jsonPath("$.totalItems").value(1));
        mvc.perform(get("/api/v1/flats?search=%25").header("Authorization", admin.bearer())).andExpect(jsonPath("$.totalItems").value(0));
        mvc.perform(get("/api/v1/flats?size=2&page=1&sort=area,asc").header("Authorization", admin.bearer())).andExpect(jsonPath("$.items.length()").value(2)).andExpect(jsonPath("$.page").value(1));
        mvc.perform(get("/api/v1/flats?type=CASTLE").header("Authorization", admin.bearer())).andExpect(status().isBadRequest());
        mvc.perform(get("/api/v1/flats?search=" + "x".repeat(101)).header("Authorization", admin.bearer())).andExpect(status().isBadRequest());
        mvc.perform(get("/api/v1/flats?sort=wing").header("Authorization", admin.bearer())).andExpect(status().isBadRequest());
        mvc.perform(get("/api/v1/flats?wingId=" + UUID.randomUUID()).header("Authorization", admin.bearer())).andExpect(jsonPath("$.totalItems").value(0));
    }

    @Test
    void aFlatOfAnotherSocietyDoesNotExistAndIsNotListed() throws Exception {
        LoggedIn blue = admin();
        String blueFlat = flat(blue, wing(blue, "A"), "101");
        LoggedIn green = admin();
        flat(green, wing(green, "A"), "101");
        mvc.perform(get("/api/v1/flats/" + blueFlat).header("Authorization", green.bearer())).andExpect(status().isNotFound());
        mvc.perform(put("/api/v1/flats/" + blueFlat).header("Authorization", green.bearer()).contentType(MediaType.APPLICATION_JSON)
                .content(flatJson(wing(green, "B"), "1", "\"1\"", "version", "0"))).andExpect(status().isNotFound());
        mvc.perform(delete("/api/v1/flats/" + blueFlat + "?version=0").header("Authorization", green.bearer())).andExpect(status().isNotFound());
        mvc.perform(get("/api/v1/flats").header("Authorization", green.bearer())).andExpect(jsonPath("$.totalItems").value(1))
                .andExpect(jsonPath("$.items[0].id").value(org.hamcrest.Matchers.not(blueFlat)));
        assertThat(version(blueFlat)).isZero();
    }

    @Test
    void theSocietyAreaBasisIsShownWithEveryFlat() throws Exception {
        LoggedIn admin = admin();
        jdbc.update("update society set area_basis = 'SUPER_BUILT_UP' where id = ?", admin.society().getId());
        String id = flat(admin, wing(admin, "A"), "101");
        mvc.perform(get("/api/v1/flats/" + id).header("Authorization", admin.bearer())).andExpect(jsonPath("$.areaBasis").value("SUPER_BUILT_UP"));
    }

    @Test
    void treasurersAndCommitteeMembersSeeFlatsButOnlyAnAdminChangesThem() throws Exception {
        LoggedIn admin = admin();
        String a = wing(admin, "A");
        String id = flat(admin, a, "101");
        LoggedIn treasurer = login.active(admin.society(), Set.of(Role.TREASURER));
        LoggedIn owner = login.active(admin.society(), Set.of(Role.OWNER));
        mvc.perform(get("/api/v1/flats/" + id).header("Authorization", treasurer.bearer())).andExpect(status().isOk());
        create(treasurer, flatJson(a, "102", "\"1\"")).andExpect(status().isForbidden());
        mvc.perform(get("/api/v1/flats").header("Authorization", owner.bearer())).andExpect(status().isForbidden());
    }
}
