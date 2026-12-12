package com.hsp.flat;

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
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

/**
 * Tester, F-003 slices 0 and A. Independent checks written from the requirements (not from the developer's notes):
 * society B against society A for every path, a name field with every kind of refused character on every endpoint that
 * takes a name (O-S1), field limits, a bad filter, and two admins at once. Each test makes its own societies.
 */
class StructureTesterIT extends AbstractIntegrationTest {

    @Autowired MockMvc mvc;
    @Autowired TestLogin login;
    @Autowired JdbcTemplate jdbc;

    private String json(String method, String path, LoggedIn who, String body) throws Exception {
        return switch (method) {
            case "POST" -> mvc.perform(post(path).header("Authorization", who.bearer()).contentType(MediaType.APPLICATION_JSON).content(body))
                    .andReturn().getResponse().getContentAsString();
            default -> mvc.perform(put(path).header("Authorization", who.bearer()).contentType(MediaType.APPLICATION_JSON).content(body))
                    .andReturn().getResponse().getContentAsString();
        };
    }

    private ResultActions doPost(LoggedIn who, String path, String body) throws Exception {
        return mvc.perform(post(path).header("Authorization", who.bearer()).contentType(MediaType.APPLICATION_JSON).content(body));
    }

    private ResultActions doPut(LoggedIn who, String path, String body) throws Exception {
        return mvc.perform(put(path).header("Authorization", who.bearer()).contentType(MediaType.APPLICATION_JSON).content(body));
    }

    private String wing(LoggedIn in, String code) throws Exception {
        return JsonPath.read(doPost(in, "/api/v1/wings", "{\"code\":\"" + code + "\",\"name\":\"Tower " + code + "\"}").andExpect(status().isCreated()).andReturn()
                .getResponse().getContentAsString(), "$.id");
    }

    private String flatBody(String wingId, String number, String area, long version) {
        return "{\"wingId\":\"" + wingId + "\",\"number\":\"" + number + "\",\"floor\":2,\"type\":\"TWO_BHK\",\"use\":\"RESIDENTIAL\",\"area\":\"" + area
                + "\",\"ownerLivesHere\":true,\"version\":" + version + "}";
    }

    private String flat(LoggedIn in, String wingId, String number) throws Exception {
        return JsonPath.read(doPost(in, "/api/v1/flats", flatBody(wingId, number, "700.00", 0)).andExpect(status().isCreated()).andReturn().getResponse()
                .getContentAsString(), "$.id");
    }

    private long flatVersion(String id) {
        return jdbc.queryForObject("select version from flat where id = ?", Long.class, UUID.fromString(id));
    }

    private long wingVersion(String id) {
        return jdbc.queryForObject("select version from wing where id = ?", Long.class, UUID.fromString(id));
    }

    // ---------- every endpoint needs a login ----------

    @Test
    void everyNewEndpointRefusesARequestWithoutALogin() throws Exception {
        String id = UUID.randomUUID().toString();
        mvc.perform(get("/api/v1/society")).andExpect(status().isUnauthorized());
        mvc.perform(put("/api/v1/society").contentType(MediaType.APPLICATION_JSON).content("{}")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/v1/wings")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/v1/wings/" + id)).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/v1/wings").contentType(MediaType.APPLICATION_JSON).content("{\"code\":\"A\"}")).andExpect(status().isUnauthorized());
        mvc.perform(put("/api/v1/wings/" + id).contentType(MediaType.APPLICATION_JSON).content("{\"code\":\"A\",\"version\":0}")).andExpect(status().isUnauthorized());
        mvc.perform(delete("/api/v1/wings/" + id).param("version", "0")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/v1/flats")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/v1/flats/" + id)).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/v1/flats").contentType(MediaType.APPLICATION_JSON).content("{}")).andExpect(status().isUnauthorized());
        mvc.perform(put("/api/v1/flats/" + id).contentType(MediaType.APPLICATION_JSON).content("{}")).andExpect(status().isUnauthorized());
        mvc.perform(delete("/api/v1/flats/" + id).param("version", "0")).andExpect(status().isUnauthorized());
    }

    // ---------- society B can neither see nor change what society A owns (BR-1, AC-13.8) ----------

    @Test
    void anAdminOfSocietyBCannotSeeOrChangeTheProfileWingsAndFlatsOfSocietyA() throws Exception {
        LoggedIn a = login.active(Set.of(Role.SOCIETY_ADMIN));
        LoggedIn b = login.active(Set.of(Role.SOCIETY_ADMIN));
        String wingA = wing(a, "A");
        String flatA = flat(a, wingA, "101");
        String wingB = wing(b, "B");
        long wv = wingVersion(wingA);
        long fv = flatVersion(flatA);

        // reads by id: 404 (the same as an id that does not exist)
        mvc.perform(get("/api/v1/wings/" + wingA).header("Authorization", b.bearer())).andExpect(status().isNotFound());
        mvc.perform(get("/api/v1/flats/" + flatA).header("Authorization", b.bearer())).andExpect(status().isNotFound());
        String missing = mvc.perform(get("/api/v1/flats/" + UUID.randomUUID()).header("Authorization", b.bearer())).andReturn().getResponse().getContentAsString();
        String foreign = mvc.perform(get("/api/v1/flats/" + flatA).header("Authorization", b.bearer())).andReturn().getResponse().getContentAsString();
        assertThat(JsonPath.<String>read(foreign, "$.code")).isEqualTo(JsonPath.<String>read(missing, "$.code"));
        assertThat(JsonPath.<String>read(foreign, "$.detail")).isEqualTo(JsonPath.<String>read(missing, "$.detail"));
        // writes by id: 404 and nothing changes
        doPut(b, "/api/v1/wings/" + wingA, "{\"code\":\"HACK\",\"version\":" + wv + "}").andExpect(status().isNotFound());
        doPut(b, "/api/v1/flats/" + flatA, flatBody(wingB, "999", "1.00", fv)).andExpect(status().isNotFound());
        mvc.perform(delete("/api/v1/wings/" + wingA).param("version", "" + wv).header("Authorization", b.bearer())).andExpect(status().isNotFound());
        mvc.perform(delete("/api/v1/flats/" + flatA).param("version", "" + fv).header("Authorization", b.bearer())).andExpect(status().isNotFound());
        // creating a flat in a wing of A from B, and moving a flat of B into a wing of A
        doPost(b, "/api/v1/flats", flatBody(wingA, "777", "1.00", 0)).andExpect(status().isNotFound());
        String flatB = flat(b, wingB, "201");
        doPut(b, "/api/v1/flats/" + flatB, flatBody(wingA, "201", "1.00", flatVersion(flatB))).andExpect(status().isNotFound());
        // lists: only own data, search and filter by a foreign id find nothing
        mvc.perform(get("/api/v1/wings").header("Authorization", b.bearer())).andExpect(jsonPath("$.items.length()").value(1)).andExpect(jsonPath("$.items[0].code").value("B"));
        mvc.perform(get("/api/v1/flats").header("Authorization", b.bearer())).andExpect(jsonPath("$.items.length()").value(1)).andExpect(jsonPath("$.items[0].label").value("B-201"));
        mvc.perform(get("/api/v1/flats").param("search", "A-101").header("Authorization", b.bearer())).andExpect(jsonPath("$.items.length()").value(0));
        mvc.perform(get("/api/v1/flats").param("wingId", wingA).header("Authorization", b.bearer())).andExpect(jsonPath("$.items.length()").value(0));
        // A still has everything as it was
        assertThat(jdbc.queryForObject("select code from wing where id = ?", String.class, UUID.fromString(wingA))).isEqualTo("A");
        assertThat(jdbc.queryForObject("select number from flat where id = ?", String.class, UUID.fromString(flatA))).isEqualTo("101");
        assertThat(flatVersion(flatA)).isEqualTo(fv);
        // the profile of B is changed by B only
        doPut(b, "/api/v1/society", "{\"name\":\"Society B\",\"addressLine1\":\"1 Road\",\"city\":\"Pune\",\"stateCode\":\"MH\",\"pinCode\":\"411001\",\"areaBasis\":\"CARPET\",\"version\":"
                + jdbc.queryForObject("select version from society where id = ?", Long.class, b.society().getId()) + "}").andExpect(status().isOk());
        assertThat(jdbc.queryForObject("select name from society where id = ?", String.class, a.society().getId())).isNotEqualTo("Society B");
        mvc.perform(get("/api/v1/society").header("Authorization", a.bearer())).andExpect(jsonPath("$.id").value(a.society().getId().toString()))
                .andExpect(jsonPath("$.city").doesNotExist());
    }

    // ---------- O-S1: names with control, format and separator characters, on every endpoint that takes a name ----------

    private static final String[][] REFUSED = {
            {"\\u0000", "NUL"}, {"\\t", "tab"}, {"\\n", "line feed"}, {"\\u200b", "zero width space"}, {"\\u200e", "left-to-right mark"}, {"\\u200f", "right-to-left mark"},
            {"\\u202e", "right-to-left override"}, {"\\ufeff", "byte order mark"}, {"\\u2028", "line separator"}, {"\\u2029", "paragraph separator"},
            {"\\u2060", "word joiner"}, {"\\u00ad", "soft hyphen"}, {"\\u200d", "ZWJ not between Devanagari"}, {"\\u200c", "ZWNJ not between Devanagari"},
            {"\\ud800", "lone surrogate"}, {"\\u0085", "next line (Cc)"}, {"\\u007f", "DEL"}};

    private void assertRefusedWithFieldError(ResultActions r, String what, String field) throws Exception {
        r.andExpect(status().isBadRequest());
        String body = r.andReturn().getResponse().getContentAsString();
        assertThat(body).as("%s must give a field error on %s: %s", what, field, body).contains("\"" + field + "\"");
    }

    @Test
    void everyNameFieldRefusesControlFormatAndSeparatorCharactersWithA400AndAFieldError() throws Exception {
        LoggedIn admin = login.active(Set.of(Role.SOCIETY_ADMIN));
        String wingId = wing(admin, "N");
        long sv = jdbc.queryForObject("select version from society where id = ?", Long.class, admin.society().getId());
        UUID memberId = admin.member().getId();
        for (String[] bad : REFUSED) {
            String x = "Asha" + bad[0] + "Patil";
            String what = bad[1];
            // F-002 endpoints
            assertRefusedWithFieldError(doPost(admin, "/api/v1/people", "{\"name\":\"" + x + "\",\"mobile\":\"" + TestLogin.randomMobile().e164() + "\",\"roles\":[\"COMMITTEE_MEMBER\"]}"),
                    "invite " + what, "name");
            assertRefusedWithFieldError(doPut(admin, "/api/v1/people/" + UUID.randomUUID(), "{\"name\":\"" + x + "\",\"roles\":[\"COMMITTEE_MEMBER\"],\"version\":0}"), "edit " + what, "name");
            assertRefusedWithFieldError(mvc.perform(put("/api/v1/me").header("Authorization", admin.bearer()).contentType(MediaType.APPLICATION_JSON)
                    .content("{\"name\":\"" + x + "\",\"language\":\"en\",\"version\":0}")), "profile " + what, "name");
            assertRefusedWithFieldError(doPost(admin, "/api/v1/me/activation", "{\"name\":\"" + x + "\",\"language\":\"en\",\"version\":0}"), "welcome " + what, "name");
            assertRefusedWithFieldError(doPost(admin, "/api/v1/people", "{\"name\":\"Asha Patil\",\"mobile\":\"" + TestLogin.randomMobile().e164()
                    + "\",\"roles\":[\"COMMITTEE_MEMBER\"],\"flatLabel\":\"A" + bad[0] + "1\"}"), "invite flat label " + what, "flatLabel");
            // F-003 endpoints
            assertRefusedWithFieldError(doPost(admin, "/api/v1/wings", "{\"code\":\"W9\",\"name\":\"Tower" + bad[0] + "X\"}"), "wing name " + what, "name");
            assertRefusedWithFieldError(doPut(admin, "/api/v1/wings/" + wingId, "{\"code\":\"N\",\"name\":\"Tower" + bad[0] + "X\",\"version\":" + wingVersion(wingId) + "}"),
                    "wing rename " + what, "name");
            assertRefusedWithFieldError(doPost(admin, "/api/v1/wings", "{\"code\":\"W" + bad[0] + "1\"}"), "wing code " + what, "code");
            assertRefusedWithFieldError(doPost(admin, "/api/v1/flats", flatBody(wingId, "1" + bad[0] + "2", "10.00", 0)), "flat number " + what, "number");
            assertRefusedWithFieldError(doPost(admin, "/api/v1/flats", flatBody(wingId, "5", "10.00", 0).replace("\"ownerLivesHere\"", "\"shareCertificateNo\":\"S" + bad[0] + "1\",\"ownerLivesHere\"")),
                    "share certificate " + what, "shareCertificateNo");
            String base = "\"addressLine1\":\"1 Road\",\"city\":\"Pune\",\"stateCode\":\"MH\",\"pinCode\":\"411001\",\"areaBasis\":\"CARPET\",\"version\":" + sv + "}";
            assertRefusedWithFieldError(doPut(admin, "/api/v1/society", "{\"name\":\"Lotus" + bad[0] + "X\"," + base), "society name " + what, "name");
            assertRefusedWithFieldError(doPut(admin, "/api/v1/society", "{\"name\":\"Lotus\",\"registrationNo\":\"R" + bad[0] + "1\"," + base), "registration " + what, "registrationNo");
            assertRefusedWithFieldError(doPut(admin, "/api/v1/society", "{\"name\":\"Lotus\",\"locality\":\"L" + bad[0] + "1\"," + base), "locality " + what, "locality");
            assertRefusedWithFieldError(doPut(admin, "/api/v1/society", "{\"name\":\"Lotus\",\"addressLine2\":\"L" + bad[0] + "1\"," + base), "address 2 " + what, "addressLine2");
            assertRefusedWithFieldError(doPut(admin, "/api/v1/society", "{\"name\":\"Lotus\",\"city\":\"Pu" + bad[0] + "ne\"," + base.replace("\"city\":\"Pune\",", "")), "city " + what, "city");
        }
        assertThat(memberId).isNotNull();
    }

    @Test
    void devanagariTextWithJoinersBetweenLettersIsAcceptedEverywhereANameIsTaken() throws Exception {
        LoggedIn admin = login.active(Set.of(Role.SOCIETY_ADMIN));
        String ksha = "क्‍ष"; // क्‍ष (ZWJ between two Devanagari characters)
        String nameWithZwnj = "क्‌षमा"; // ZWNJ between Devanagari characters
        String r1 = doPost(admin, "/api/v1/people", "{\"name\":\"" + ksha + "मा Patil\",\"mobile\":\"" + TestLogin.randomMobile().e164() + "\",\"roles\":[\"COMMITTEE_MEMBER\"]}").andReturn().getResponse().getContentAsString();
        assertThat(r1).as("joiner between Devanagari letters").contains("\"id\"");
        doPost(admin, "/api/v1/wings", "{\"code\":\"D1\",\"name\":\"" + nameWithZwnj + "\"}").andExpect(status().isCreated());
        // ... but a joiner at the start, at the end, or between a Latin and a Devanagari letter is refused
        for (String bad : new String[] {"‍कष", "कष‍", "a‍ष", "क‍ b"}) {
            doPost(admin, "/api/v1/people", "{\"name\":\"" + bad + "\",\"mobile\":\"" + TestLogin.randomMobile().e164() + "\",\"roles\":[\"COMMITTEE_MEMBER\"]}")
                    .andExpect(status().isBadRequest());
        }
        // ordinary non-Latin names are fine
        for (String ok : new String[] {"अशोक पाटील", "中文名", "Zoë O'Brien-Smith", "احمد"}) {
            doPost(admin, "/api/v1/people", "{\"name\":\"" + ok + "\",\"mobile\":\"" + TestLogin.randomMobile().e164() + "\",\"roles\":[\"COMMITTEE_MEMBER\"]}")
                    .andExpect(status().isCreated());
        }
    }

    @Test
    void aNameThatStartsWithASymbolOrASpaceIsRefused() throws Exception {
        LoggedIn admin = login.active(Set.of(Role.SOCIETY_ADMIN));
        for (String bad : new String[] {"=SUM(A1)", "+91", "-x", "@home", "'Asha", "\\\"Asha"}) {
            doPost(admin, "/api/v1/people", "{\"name\":\"" + bad + " Patil\",\"mobile\":\"" + TestLogin.randomMobile().e164() + "\",\"roles\":[\"COMMITTEE_MEMBER\"]}")
                    .andExpect(status().isBadRequest());
        }
    }

    // ---------- wings: limits ----------

    @Test
    void aWingCodeHasOneToTenLettersOrDigitsAndTheNameUpToFifty() throws Exception {
        LoggedIn admin = login.active(Set.of(Role.SOCIETY_ADMIN));
        doPost(admin, "/api/v1/wings", "{\"code\":\"ABCDEFGHI1\"}").andExpect(status().isCreated());
        doPost(admin, "/api/v1/wings", "{\"code\":\"ABCDEFGHI12\"}").andExpect(status().isBadRequest());
        doPost(admin, "/api/v1/wings", "{\"code\":\"\"}").andExpect(status().isBadRequest());
        doPost(admin, "/api/v1/wings", "{\"code\":\"   \"}").andExpect(status().isBadRequest());
        doPost(admin, "/api/v1/wings", "{}").andExpect(status().isBadRequest());
        doPost(admin, "/api/v1/wings", "{\"code\":\"A-1\"}").andExpect(status().isBadRequest());
        doPost(admin, "/api/v1/wings", "{\"code\":\"A 1\"}").andExpect(status().isBadRequest());
        doPost(admin, "/api/v1/wings", "{\"code\":\"अ\"}").andExpect(status().isBadRequest());
        doPost(admin, "/api/v1/wings", "{\"code\":\" b2 \"}").andExpect(status().isCreated()).andExpect(jsonPath("$.code").value("b2"));
        doPost(admin, "/api/v1/wings", "{\"code\":\"C\",\"name\":\"" + "n".repeat(50) + "\"}").andExpect(status().isCreated());
        doPost(admin, "/api/v1/wings", "{\"code\":\"D\",\"name\":\"" + "n".repeat(51) + "\"}").andExpect(status().isBadRequest());
        doPost(admin, "/api/v1/wings", "{\"code\":\"E\",\"name\":\"\"}").andExpect(status().isCreated());
        doPost(admin, "/api/v1/wings", "{\"code\":\"b2\"}").andExpect(status().isConflict());
        doPost(admin, "/api/v1/wings", "{\"code\":\"B2\"}").andExpect(status().isConflict()).andExpect(jsonPath("$.fieldErrors[0].field").value("code"));
    }

    @Test
    void aMalformedBodyOrAnUnknownIdGivesAProblemAnswerNeverA500() throws Exception {
        LoggedIn admin = login.active(Set.of(Role.SOCIETY_ADMIN));
        doPost(admin, "/api/v1/wings", "{not json").andExpect(status().isBadRequest());
        doPost(admin, "/api/v1/wings", "[]").andExpect(status().isBadRequest());
        doPost(admin, "/api/v1/flats", "{\"wingId\":\"not-a-uuid\"}").andExpect(status().isBadRequest());
        mvc.perform(get("/api/v1/flats/not-a-uuid").header("Authorization", admin.bearer())).andExpect(status().isBadRequest());
        mvc.perform(delete("/api/v1/flats/" + UUID.randomUUID()).header("Authorization", admin.bearer())).andExpect(status().isBadRequest()); // version is required
        mvc.perform(delete("/api/v1/flats/" + UUID.randomUUID()).param("version", "x").header("Authorization", admin.bearer())).andExpect(status().isBadRequest());
        mvc.perform(delete("/api/v1/flats/" + UUID.randomUUID()).param("version", "0").header("Authorization", admin.bearer())).andExpect(status().isNotFound());
        doPost(admin, "/api/v1/wings", "{\"code\":\"A\"}").andExpect(status().isCreated()); // the body of a wing without a name
        doPut(admin, "/api/v1/society", "{}").andExpect(status().isBadRequest());
        doPut(admin, "/api/v1/wings/" + UUID.randomUUID(), "{\"code\":\"Z\",\"version\":0}").andExpect(status().isNotFound());
    }

    // ---------- flats: list parameters ----------

    @Test
    void theFlatListRefusesBadParametersWithA400AndTreatsSearchSymbolsAsText() throws Exception {
        LoggedIn admin = login.active(Set.of(Role.SOCIETY_ADMIN));
        String a = wing(admin, "A");
        flat(admin, a, "101");
        String auth = admin.bearer();
        mvc.perform(get("/api/v1/flats").param("sort", "password,asc").header("Authorization", auth)).andExpect(status().isBadRequest());
        mvc.perform(get("/api/v1/flats").param("size", "0").header("Authorization", auth)).andExpect(status().isBadRequest());
        mvc.perform(get("/api/v1/flats").param("size", "101").header("Authorization", auth)).andExpect(status().isBadRequest());
        mvc.perform(get("/api/v1/flats").param("page", "-1").header("Authorization", auth)).andExpect(status().isBadRequest());
        mvc.perform(get("/api/v1/flats").param("wingId", "zzz").header("Authorization", auth)).andExpect(status().isBadRequest());
        mvc.perform(get("/api/v1/flats").param("search", "x".repeat(101)).header("Authorization", auth)).andExpect(status().isBadRequest());
        mvc.perform(get("/api/v1/flats").param("type", "CASTLE").header("Authorization", auth)).andExpect(status().is4xxClientError());
        mvc.perform(get("/api/v1/flats").param("use", "MIXED").header("Authorization", auth)).andExpect(status().is4xxClientError());
        // % and _ are not wildcards
        mvc.perform(get("/api/v1/flats").param("search", "%").header("Authorization", auth)).andExpect(jsonPath("$.items.length()").value(0));
        mvc.perform(get("/api/v1/flats").param("search", "_").header("Authorization", auth)).andExpect(jsonPath("$.items.length()").value(0));
        mvc.perform(get("/api/v1/flats").param("search", "1_1").header("Authorization", auth)).andExpect(jsonPath("$.items.length()").value(0));
        // the label with and without the dash, any case, with spaces around
        for (String s : new String[] {"a-101", "A101", "a101", " A-101 ", "101"}) {
            mvc.perform(get("/api/v1/flats").param("search", s).header("Authorization", auth)).andExpect(jsonPath("$.items[?(@.label=='A-101')]").exists());
        }
        // the 10 digit guess of a mobile number finds no flat (SEC-26 on the new list)
        LoggedIn committee = login.active(admin.society(), Set.of(Role.COMMITTEE_MEMBER));
        String digits = committee.person().getMobile().e164().substring(3);
        mvc.perform(get("/api/v1/flats").param("search", digits).header("Authorization", committee.bearer())).andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(0));
    }

    @Test
    void anUnknownTypeOrUseOnTheListIsNotA500() throws Exception {
        LoggedIn admin = login.active(Set.of(Role.SOCIETY_ADMIN));
        mvc.perform(get("/api/v1/flats").param("type", "").header("Authorization", admin.bearer())).andExpect(status().isOk());
        mvc.perform(get("/api/v1/flats").param("occupancy", "VACANT").header("Authorization", admin.bearer())).andExpect(status().isOk());
    }

    // ---------- flat details ----------

    @Test
    void theAreaIsStoredWithTwoDecimalsAndNumbersAreTrimmedAndKeepTheirCase() throws Exception {
        LoggedIn admin = login.active(Set.of(Role.SOCIETY_ADMIN));
        String a = wing(admin, "A");
        doPost(admin, "/api/v1/flats", flatBody(a, " g-1 ", "1000", 0)).andExpect(status().isCreated()).andExpect(jsonPath("$.number").value("g-1"))
                .andExpect(jsonPath("$.label").value("A-g-1")).andExpect(jsonPath("$.area").value("1000.00"));
        doPost(admin, "/api/v1/flats", flatBody(a, "G-1", "10", 0)).andExpect(status().isConflict());
        doPost(admin, "/api/v1/flats", flatBody(a, "s/4", "99999.99", 0)).andExpect(status().isCreated()).andExpect(jsonPath("$.area").value("99999.99"));
        doPost(admin, "/api/v1/flats", flatBody(a, "Z2", "0.001", 0)).andExpect(status().isBadRequest());
        doPost(admin, "/api/v1/flats", flatBody(a, "Z3", "-0", 0)).andExpect(status().isBadRequest());
        doPost(admin, "/api/v1/flats", flatBody(a, "Z5", "1,000.50", 0)).andExpect(status().isBadRequest());
    }

    // ---------- two admins at once ----------

    @Test
    void twoAdminsSavingTheSameFlatWithTheSameVersionGetOneOkAndOneConflict() throws Exception {
        LoggedIn first = login.active(Set.of(Role.SOCIETY_ADMIN));
        LoggedIn second = login.active(first.society(), Set.of(Role.SOCIETY_ADMIN));
        String a = wing(first, "A");
        String flat = flat(first, a, "301");
        long v = flatVersion(flat);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            List<Callable<Integer>> jobs = new ArrayList<>();
            for (LoggedIn who : List.of(first, second)) {
                jobs.add(() -> doPut(who, "/api/v1/flats/" + flat, flatBody(a, "301", who == first ? "500.00" : "600.00", v)).andReturn().getResponse().getStatus());
            }
            List<Integer> codes = new ArrayList<>();
            for (Future<Integer> f : pool.invokeAll(jobs)) {
                codes.add(f.get());
            }
            assertThat(codes).containsExactlyInAnyOrder(200, 409);
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    void twoAdminsDeletingAndEditingTheSameWingNeverGiveA500() throws Exception {
        LoggedIn first = login.active(Set.of(Role.SOCIETY_ADMIN));
        LoggedIn second = login.active(first.society(), Set.of(Role.SOCIETY_ADMIN));
        String a = wing(first, "A");
        long v = wingVersion(a);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            List<Callable<Integer>> jobs = List.of(
                    () -> mvc.perform(delete("/api/v1/wings/" + a).param("version", "" + v).header("Authorization", first.bearer())).andReturn().getResponse().getStatus(),
                    () -> doPut(second, "/api/v1/wings/" + a, "{\"code\":\"A2\",\"version\":" + v + "}").andReturn().getResponse().getStatus());
            List<Integer> codes = new ArrayList<>();
            for (Future<Integer> f : pool.invokeAll(jobs)) {
                codes.add(f.get());
            }
            assertThat(codes).allMatch(c -> c == 200 || c == 204 || c == 404 || c == 409).as("codes %s", codes);
            assertThat(codes).as("exactly one of the two wins").filteredOn(c -> c == 200 || c == 204).hasSize(1);
        } finally {
            pool.shutdownNow();
        }
    }

    // ---------- a person whose admin right is taken away in the meantime ----------

    @Test
    void aDeactivatedAdminCannotWriteStructureWithAnOldToken() throws Exception {
        LoggedIn admin = login.active(Set.of(Role.SOCIETY_ADMIN));
        LoggedIn other = login.active(admin.society(), Set.of(Role.SOCIETY_ADMIN));
        doPost(admin, "/api/v1/wings", "{\"code\":\"A\"}").andExpect(status().isCreated());
        jdbc.update("update society_member set status = 'DEACTIVATED' where id = ?", admin.member().getId());
        int s = doPost(admin, "/api/v1/wings", "{\"code\":\"B\"}").andReturn().getResponse().getStatus();
        assertThat(s).isIn(401, 403);
        assertThat(jdbc.queryForObject("select count(*) from wing where society_id = ? and code = 'B'", Integer.class, admin.society().getId())).isZero();
        doPost(other, "/api/v1/wings", "{\"code\":\"C\"}").andExpect(status().isCreated());
    }
}
