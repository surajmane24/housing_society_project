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
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

/** F-003 US-3: wings (AC-3.1, 3.2, 3.4, 3.5, E-1, E-16, society isolation). Each test makes its own society. */
class WingIT extends AbstractIntegrationTest {

    @Autowired MockMvc mvc;
    @Autowired TestLogin login;
    JdbcTemplate jdbc = OwnerJdbc.template();

    private LoggedIn admin() {
        return login.active(Set.of(Role.SOCIETY_ADMIN));
    }

    private ResultActions createWing(LoggedIn in, String body) throws Exception {
        return mvc.perform(post("/api/v1/wings").header("Authorization", in.bearer()).contentType(MediaType.APPLICATION_JSON).content(body));
    }

    private String wingId(LoggedIn in, String code) throws Exception {
        String body = createWing(in, "{\"code\":\"" + code + "\"}").andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return com.jayway.jsonpath.JsonPath.read(body, "$.id");
    }

    private long version(String id) {
        return jdbc.queryForObject("select version from wing where id = ?", Long.class, UUID.fromString(id));
    }

    @Test
    void anAdminCreatesAWingAndSeesItInTheList() throws Exception {
        LoggedIn admin = admin();
        createWing(admin, "{\"code\":\" B2 \",\"name\":\"  Block Two \"}").andExpect(status().isCreated())
                .andExpect(jsonPath("$.code").value("B2")).andExpect(jsonPath("$.name").value("Block Two"))
                .andExpect(jsonPath("$.flatCount").value(0)).andExpect(jsonPath("$.occupiedFlatCount").value(0))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.header().exists("Location"));
        mvc.perform(get("/api/v1/wings").header("Authorization", admin.bearer())).andExpect(status().isOk())
                .andExpect(jsonPath("$.totalItems").value(1)).andExpect(jsonPath("$.items[0].code").value("B2"));
    }

    @Test
    void theCodeFollowsTheRulesOfAC31() throws Exception {
        LoggedIn admin = admin();
        for (String bad : new String[] {"", "  ", "A B", "AB-1", "ABCDEFGHIJK", "A/1", "अ", "A\\u200b"}) {
            createWing(admin, "{\"code\":\"" + bad + "\"}").andExpect(status().isBadRequest()).andExpect(jsonPath("$.fieldErrors[?(@.field=='code')]").exists());
        }
        createWing(admin, "{\"code\":\"A\",\"name\":\"=cmd\"}").andExpect(status().isBadRequest()).andExpect(jsonPath("$.fieldErrors[?(@.field=='name')]").exists());
        createWing(admin, "{\"code\":\"A\",\"name\":\"" + "n".repeat(51) + "\"}").andExpect(status().isBadRequest());
        createWing(admin, "{}").andExpect(status().isBadRequest());
        // 10 letters and digits is the limit
        createWing(admin, "{\"code\":\"ABCDEFGH12\"}").andExpect(status().isCreated());
    }

    @Test
    void aCodeIsUniqueIgnoringCaseInTheSocietyButAnotherSocietyMayUseIt() throws Exception {
        LoggedIn admin = admin();
        wingId(admin, "A");
        createWing(admin, "{\"code\":\"a\"}").andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("DUPLICATE_VALUE"))
                .andExpect(jsonPath("$.fieldErrors[0].field").value("code"));
        LoggedIn other = admin();
        createWing(other, "{\"code\":\"A\"}").andExpect(status().isCreated());
    }

    @Test
    void twoAdminsCreatingTheSameCodeAtTheSameMomentGetOneCreatedAndOneDuplicate() throws Exception {
        LoggedIn a1 = admin();
        LoggedIn a2 = login.active(a1.society(), Set.of(Role.SOCIETY_ADMIN));
        var go = new java.util.concurrent.CountDownLatch(1);
        var pool = java.util.concurrent.Executors.newFixedThreadPool(2);
        try {
            var f1 = pool.submit(() -> { go.await(); return createWing(a1, "{\"code\":\"RACE\"}").andReturn().getResponse().getStatus(); });
            var f2 = pool.submit(() -> { go.await(); return createWing(a2, "{\"code\":\"race\"}").andReturn().getResponse().getStatus(); });
            go.countDown();
            assertThat(java.util.List.of(f1.get(), f2.get())).containsExactlyInAnyOrder(201, 409);
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    void renamingAWingChecksTheVersionAndTheNewCode() throws Exception {
        LoggedIn admin = admin();
        String a = wingId(admin, "A");
        String b = wingId(admin, "B");
        mvc.perform(put("/api/v1/wings/" + a).header("Authorization", admin.bearer()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"code\":\"A1\",\"name\":\"North\",\"version\":" + version(a) + "}")).andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("A1")).andExpect(jsonPath("$.name").value("North"));
        // the old version again: someone changed it
        mvc.perform(put("/api/v1/wings/" + a).header("Authorization", admin.bearer()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"code\":\"A2\",\"version\":0}")).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("CONCURRENT_MODIFICATION"));
        // a code that another wing has (ignoring case)
        mvc.perform(put("/api/v1/wings/" + a).header("Authorization", admin.bearer()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"code\":\"b\",\"version\":" + version(a) + "}")).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("DUPLICATE_VALUE"));
        assertThat(b).isNotNull();
        // changes are in the audit trail, with from and to
        java.util.List<String> changes = jdbc.queryForList("select detail::text from audit_log where action = 'WING_CHANGED' and target_id = ?",
                String.class, UUID.fromString(a));
        // one row per changed field (code, name), all in the same instant: the order is not asserted (B-023)
        assertThat(changes).isNotEmpty();
        assertThat(changes).anySatisfy(d -> assertThat(d).contains("\"field\"").contains("A1"));
    }

    @Test
    void anEmptyWingCanBeDeletedAndTheCodeIsFreeAgain() throws Exception {
        LoggedIn admin = admin();
        String a = wingId(admin, "A");
        mvc.perform(delete("/api/v1/wings/" + a + "?version=" + (version(a) + 5)).header("Authorization", admin.bearer())).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("CONCURRENT_MODIFICATION"));
        mvc.perform(delete("/api/v1/wings/" + a + "?version=" + version(a)).header("Authorization", admin.bearer())).andExpect(status().isNoContent());
        mvc.perform(get("/api/v1/wings/" + a).header("Authorization", admin.bearer())).andExpect(status().isNotFound());
        wingId(admin, "A");
        assertThat(jdbc.queryForObject("select count(*) from audit_log where action = 'WING_DELETED' and target_id = ?", Integer.class, UUID.fromString(a))).isEqualTo(1);
    }

    @Test
    void aWingThatHasFlatsCannotBeDeleted() throws Exception {
        LoggedIn admin = admin();
        String a = wingId(admin, "A");
        jdbc.update("insert into flat (id, society_id, created_at, created_by, updated_at, updated_by, wing_id, number, floor, type, use, area) "
                + "values (?, ?, now(), 't', now(), 't', ?, '101', 1, 'TWO_BHK', 'RESIDENTIAL', 650.00)", UUID.randomUUID(), admin.society().getId(), UUID.fromString(a));
        mvc.perform(delete("/api/v1/wings/" + a + "?version=" + version(a)).header("Authorization", admin.bearer())).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("WING_HAS_FLATS"));
        mvc.perform(get("/api/v1/wings/" + a).header("Authorization", admin.bearer())).andExpect(jsonPath("$.flatCount").value(1));
    }

    @Test
    void theListIsPagedAndSortedAndAnUnknownSortIsRefused() throws Exception {
        LoggedIn admin = admin();
        for (String code : new String[] {"C", "a", "B"}) {
            wingId(admin, code);
        }
        mvc.perform(get("/api/v1/wings").header("Authorization", admin.bearer())).andExpect(jsonPath("$.items[0].code").value("a"))
                .andExpect(jsonPath("$.items[1].code").value("B")).andExpect(jsonPath("$.items[2].code").value("C"));
        mvc.perform(get("/api/v1/wings?sort=code,desc&size=2").header("Authorization", admin.bearer())).andExpect(jsonPath("$.items.length()").value(2))
                .andExpect(jsonPath("$.totalItems").value(3));
        mvc.perform(get("/api/v1/wings?sort=version").header("Authorization", admin.bearer())).andExpect(status().isBadRequest());
    }

    @Test
    void aWingOfAnotherSocietyDoesNotExistForTheCaller() throws Exception {
        LoggedIn blue = admin();
        String blueWing = wingId(blue, "A");
        LoggedIn green = admin();
        wingId(green, "A");
        mvc.perform(get("/api/v1/wings/" + blueWing).header("Authorization", green.bearer())).andExpect(status().isNotFound());
        mvc.perform(put("/api/v1/wings/" + blueWing).header("Authorization", green.bearer()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"code\":\"Z\",\"version\":0}")).andExpect(status().isNotFound());
        mvc.perform(delete("/api/v1/wings/" + blueWing + "?version=0").header("Authorization", green.bearer())).andExpect(status().isNotFound());
        mvc.perform(get("/api/v1/wings").header("Authorization", green.bearer())).andExpect(jsonPath("$.totalItems").value(1))
                .andExpect(jsonPath("$.items[0].id").value(org.hamcrest.Matchers.not(blueWing)));
        assertThat(version(blueWing)).isZero();
    }

    @Test
    void committeeMembersSeeWingsButOnlyAnAdminChangesThem() throws Exception {
        LoggedIn admin = admin();
        String a = wingId(admin, "A");
        LoggedIn committee = login.active(admin.society(), Set.of(Role.COMMITTEE_MEMBER));
        mvc.perform(get("/api/v1/wings/" + a).header("Authorization", committee.bearer())).andExpect(status().isOk());
        createWing(committee, "{\"code\":\"X\"}").andExpect(status().isForbidden());
    }
}
