package com.hsp.account;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.common.security.Role;
import com.hsp.common.testsupport.TestLogin;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import com.hsp.common.testsupport.TestPeople;
import com.hsp.flat.FlatApi;
import com.hsp.flat.ImportFiles;
import com.hsp.people.entity.Member;
import com.hsp.people.entity.MemberStatus;
import java.sql.Timestamp;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/** F-025 AC-12.7 (B-014): 50 administrative actions on people an hour by one Society Admin, all kinds counted together. Each test has its own society. */
class AdminLimitIT extends AccountTestBase {

    private LoggedIn admin() {
        return login.active(Set.of(Role.SOCIETY_ADMIN));
    }

    /** Actions this or another server counted half an hour ago. */
    private void did(LoggedIn admin, int actions) {
        owner.update("insert into action_attempt (id, society_id, member_id, action, attempted_at) select gen_random_uuid(), ?, ?, 'PEOPLE_ADMIN', ? from generate_series(1, ?)",
                admin.society().getId(), admin.member().getId(), Timestamp.from(clock.instant().minus(Duration.ofMinutes(30))), actions);
    }

    private int counted(LoggedIn admin) {
        return owner.queryForObject("select count(*) from action_attempt where member_id = ? and action = 'PEOPLE_ADMIN'", Integer.class, admin.member().getId());
    }

    private int people(LoggedIn admin) {
        return owner.queryForObject("select count(*) from society_member where society_id = ?", Integer.class, admin.society().getId());
    }

    private ResultActions send(LoggedIn in, MockHttpServletRequestBuilder request, String body) throws Exception {
        return mvc.perform(request.header("Authorization", in.bearer()).contentType(MediaType.APPLICATION_JSON).content(body));
    }

    private static String number() {
        return TestLogin.randomMobile().e164();
    }

    private ResultActions invite(LoggedIn admin, String mobile) throws Exception {
        return send(admin, post("/api/v1/people"), "{\"name\":\"Nina Test\"," + TestPeople.emailField(mobile) + "\"mobile\":\"" + mobile + "\",\"roles\":[\"TREASURER\"]}");
    }

    private long versionOf(Member m) {
        return owner.queryForObject("select version from society_member where id = ?", Long.class, m.getId());
    }

    /** Every counted action by name, each on people of its own. */
    private Map<String, Callable<ResultActions>> actions(LoggedIn admin, FlatApi flats, String flat) {
        Member invited = login.member(admin.society(), Set.of(Role.TREASURER), MemberStatus.INVITED);
        Member moved = login.member(admin.society(), Set.of(Role.OWNER), MemberStatus.ACTIVE);
        LoggedIn mailed = login.active(admin.society(), Set.of(Role.OWNER));
        Map<String, Callable<ResultActions>> out = new LinkedHashMap<>();
        out.put("invite", () -> invite(admin, number()));
        out.put("renew", () -> send(admin, post("/api/v1/people/" + invited.getId() + "/invite/renew"), "{\"version\":" + versionOf(invited) + "}"));
        out.put("number", () -> send(admin, put("/api/v1/people/" + moved.getId() + "/mobile"), "{\"mobile\":\"" + number() + "\",\"version\":" + versionOf(moved) + "}"));
        out.put("address", () -> adminSets(admin, mailed, fresh("set")));
        out.put("flat", () -> flats.post(admin, "/api/v1/flats/" + flat + "/owners", "{\"person\":" + FlatApi.newPerson("Omkar Test", number()) + ",\"ownerSince\":\"2020-01-01\",\"flatVersion\":"
                + flats.flatVersion(admin, flat) + "}"));
        return out;
    }

    @Test
    void invitesNumbersAddressesAndRenewalsCountTogether() throws Exception {
        LoggedIn admin = admin();
        FlatApi flats = new FlatApi(mvc);
        String flat = flats.flat(admin, flats.wing(admin, "A"), "1");
        did(admin, 45);
        Map<String, Callable<ResultActions>> actions = actions(admin, flats, flat);
        int before = 45;
        for (var action : actions.entrySet()) {
            assertThat(action.getValue().call().andReturn().getResponse().getStatus()).as(action.getKey()).isIn(200, 201);
            assertThat(counted(admin)).as(action.getKey()).isEqualTo(++before);
        }
        int people = people(admin);
        for (var action : actions.entrySet()) {
            action.getValue().call().andExpect(status().isTooManyRequests()).andExpect(jsonPath("$.code").value("RATE_LIMITED")).andExpect(jsonPath("$.limit").value("ADMIN_ACTIONS"))
                    .andExpect(jsonPath("$.retryAfterSeconds").isNumber());
        }
        assertThat(people(admin)).as("nothing of a refused action is saved").isEqualTo(people);
        assertThat(counted(admin)).isEqualTo(50);
        assertThat(audits(admin, "ADMIN_LIMIT_REACHED")).as("one record an hour").hasSize(1);
        // the refusal says nothing about the number, and another Society Admin is not touched
        LoggedIn known = login.active(admin.society(), Set.of(Role.OWNER));
        invite(admin, known.person().getMobile().e164()).andExpect(status().isTooManyRequests());
        invite(login.active(admin.society(), Set.of(Role.SOCIETY_ADMIN)), number()).andExpect(status().isCreated());

        clock.advance(Duration.ofMinutes(31)); // the first 45 are older than an hour
        LoggedIn later = sameSession(admin);
        invite(later, number()).andExpect(status().isCreated());
        clock.advance(Duration.ofMinutes(35));
        did(admin, 49);
        invite(sameSession(admin), number()).andExpect(status().isTooManyRequests());
        assertThat(audits(admin, "ADMIN_LIMIT_REACHED")).as("a new hour, a new record").hasSize(2);
    }

    /** An action that is refused for another reason is not counted, and the import has its own limits. */
    @Test
    void refusedActionsAndTheImportAreNotCounted() throws Exception {
        LoggedIn admin = admin();
        invite(admin, admin.person().getMobile().e164()).andExpect(status().isConflict());
        assertThat(counted(admin)).isZero();
        did(admin, 50);
        String mobile = number();
        byte[] file = ImportFiles.file(ImportFiles.rows(ImportFiles.flat("A", "1")),
                ImportFiles.rows(ImportFiles.resident("A", "1", "Owner", null, "Owner Name", mobile, "Y", "01-01-2020")));
        ImportFiles.run(mvc, admin, file, ImportFiles.hashOf(mvc, admin, file)).andExpect(status().isOk());
        assertThat(owner.queryForObject("select count(*) from person where mobile = ?", Integer.class, mobile)).isEqualTo(1);
        assertThat(counted(admin)).isEqualTo(50);
    }

    /** The limit never locks the only Society Admin out: he logs in, reads, changes roles and closes an access. */
    @Test
    void theOnlySocietyAdminAtTheLimitStillRunsHisSociety() throws Exception {
        LoggedIn admin = admin();
        Member treasurer = login.member(admin.society(), Set.of(Role.TREASURER), MemberStatus.ACTIVE);
        did(admin, 50);
        invite(admin, number()).andExpect(status().isTooManyRequests());

        auth.requestCode(admin.person().getMobile(), TestLogin.randomAddress()).andExpect(status().isAccepted());
        String bearer = "Bearer " + FlatApi.read(auth.login(admin.person().getMobile(), loginCodes.lastCode(admin.person().getMobile()).orElseThrow(), "WEB")
                .andExpect(status().isOk()), "$.accessToken");
        LoggedIn in = new LoggedIn(admin.society(), admin.person(), admin.member(), null, bearer);
        mvc.perform(get("/api/v1/people").header("Authorization", bearer)).andExpect(status().isOk());
        send(in, put("/api/v1/people/" + treasurer.getId()), "{\"name\":\"Test Person\",\"roles\":[\"COMMITTEE_MEMBER\"],\"version\":" + versionOf(treasurer) + "}").andExpect(status().isOk());
        send(in, post("/api/v1/people/" + treasurer.getId() + "/deactivate"), "{\"version\":" + versionOf(treasurer) + "}").andExpect(status().isOk());
        // his own address is another limit (AC-8.9)
        start(anotherSession(admin, "WEB")).andExpect(status().isOk());
    }

    /** AC-12.10: requests at the same moment take the last place once; the count is in the database, so it does not matter which server they reach. */
    @Test
    void theLastPlaceIsTakenOnce() throws Exception {
        LoggedIn admin = admin();
        did(admin, 49);
        try (var pool = Executors.newFixedThreadPool(4)) {
            List<Future<Integer>> answers = pool.invokeAll(java.util.stream.Stream.generate(() -> (Callable<Integer>) () -> invite(admin, number()).andReturn().getResponse().getStatus())
                    .limit(4).toList());
            List<Integer> all = new java.util.ArrayList<>();
            for (Future<Integer> a : answers) {
                all.add(a.get());
            }
            assertThat(all).containsExactlyInAnyOrder(201, 429, 429, 429);
        }
        assertThat(counted(admin)).isEqualTo(50);
        assertThat(audits(admin, "ADMIN_LIMIT_REACHED")).hasSize(1);
    }
}
