package com.hsp.account;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.common.security.Role;
import com.hsp.common.testsupport.PressAgain;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import com.hsp.common.testsupport.TestLogin;
import com.hsp.common.testsupport.TestPeople;
import com.hsp.common.time.BusinessTime;
import com.hsp.flat.FlatApi;
import com.hsp.flat.ImportFiles;
import com.hsp.people.entity.Member;
import com.hsp.people.entity.MemberStatus;
import java.sql.Timestamp;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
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

    /** Every try that is refused because of what is there already, by name (B-094). */
    private Map<String, Callable<ResultActions>> refusedTries(LoggedIn admin, FlatApi flats, String flat) {
        LoggedIn known = login.active(admin.society(), Set.of(Role.OWNER));
        LoggedIn treasurer = login.active(admin.society(), Set.of(Role.TREASURER));
        LoggedIn moved = login.active(admin.society(), Set.of(Role.OWNER));
        LoggedIn stranger = admin(); // of another society
        String usedNumber = known.person().getMobile().e164();
        String foreignNumber = stranger.person().getMobile().e164();
        Map<String, Callable<ResultActions>> out = new LinkedHashMap<>();
        out.put("INVITE number of the society", () -> invite(admin, usedNumber));
        out.put("INVITE number of another society", () -> invite(admin, foreignNumber));
        out.put("INVITE address of a committee person", () -> send(admin, post("/api/v1/people"), "{\"name\":\"Nina Test\",\"email\":\"" + addressOf(treasurer) + "\",\"mobile\":\"" + number()
                + "\",\"roles\":[\"TREASURER\"]}"));
        out.put("INVITE from the flat", () -> flats.post(admin, "/api/v1/flats/" + flat + "/owners", "{\"person\":" + FlatApi.newPerson("Omkar Test", usedNumber)
                + ",\"ownerSince\":\"2020-01-01\",\"flatVersion\":" + flats.flatVersion(admin, flat) + "}"));
        out.put("NUMBER", () -> send(admin, put("/api/v1/people/" + moved.member().getId() + "/mobile"), "{\"mobile\":\"" + usedNumber + "\",\"version\":" + versionOf(moved.member()) + "}"));
        out.put("ADDRESS", () -> adminSets(admin, moved, addressOf(treasurer)));
        return out;
    }

    /** B-094 (D-18): a refused try counts like one that worked, and leaves a record that holds neither the number nor the address nor whose it is. */
    @Test
    void refusedTriesCountAndAreRecorded() throws Exception {
        LoggedIn admin = admin();
        FlatApi flats = new FlatApi(mvc);
        String flat = flats.flat(admin, flats.wing(admin, "A"), "1");
        int people = people(admin) + 3;
        int count = 0;
        for (var tried : refusedTries(admin, flats, flat).entrySet()) {
            tried.getValue().call().andExpect(status().isConflict());
            assertThat(counted(admin)).as(tried.getKey()).isEqualTo(++count);
            assertThat(owner.queryForList("select detail::text from audit_log where action = 'ADMIN_ACTION_REFUSED' and target_id = ? and actor = ? and society_id = ? order by occurred_at",
                    String.class, admin.member().getId(), admin.person().getId().toString(), admin.society().getId())).as(tried.getKey()).hasSize(count)
                    .last().isEqualTo("{\"kind\": \"" + tried.getKey().split(" ")[0] + "\"}");
        }
        assertThat(people(admin)).as("nothing of a refused try is saved").isEqualTo(people);
    }

    /** B-094: fifty tries an hour, also when each of them is refused; the 51st gives no answer about the number any more. */
    @Test
    void fiftyRefusedTriesReachTheLimit() throws Exception {
        LoggedIn admin = admin();
        String used = login.active(admin.society(), Set.of(Role.OWNER)).person().getMobile().e164();
        for (int i = 0; i < 50; i++) {
            invite(admin, used).andExpect(status().isConflict());
        }
        for (String mobile : List.of(used, number())) {
            invite(admin, mobile).andExpect(status().isTooManyRequests()).andExpect(jsonPath("$.limit").value("ADMIN_ACTIONS"));
        }
        assertThat(counted(admin)).as("a try at the limit is not counted, so it cannot lengthen the wait").isEqualTo(50);
        assertThat(audits(admin, "ADMIN_ACTION_REFUSED")).hasSize(50);
        assertThat(audits(admin, "ADMIN_LIMIT_REACHED")).hasSize(1);
        clock.advance(Duration.ofMinutes(61));
        invite(sameSession(admin), number()).andExpect(status().isCreated());
    }

    /** A mistake is not a try: the format, an old version, the address he has already, his own access. */
    @Test
    void aMistakeIsNotCounted() throws Exception {
        LoggedIn admin = admin();
        LoggedIn person = login.active(admin.society(), Set.of(Role.OWNER));
        String numberOf = "/api/v1/people/" + person.member().getId() + "/mobile";
        invite(admin, "12345").andExpect(status().isBadRequest());
        send(admin, post("/api/v1/people"), "{\"name\":\"Nina Test\",\"email\":\"nobody\",\"mobile\":\"" + number() + "\",\"roles\":[\"TREASURER\"]}").andExpect(status().isBadRequest());
        send(admin, put(numberOf), "{\"mobile\":\"98\",\"version\":" + versionOf(person.member()) + "}").andExpect(status().isBadRequest());
        send(admin, put(numberOf), "{\"mobile\":\"" + number() + "\",\"version\":99}").andExpect(status().isConflict());
        adminSets(admin, person.member().getId(), fresh("old"), 99).andExpect(status().isConflict());
        refused(adminSets(admin, person, addressOf(person)), 409, "EMAIL_UNCHANGED");
        refused(adminSets(admin, admin, fresh("own")), 409, "OWN_ACCESS");
        assertThat(counted(admin)).isZero();
        assertThat(audits(admin, "ADMIN_ACTION_REFUSED")).isEmpty();
    }

    /** The import has its own limits. */
    @Test
    void theImportIsNotCounted() throws Exception {
        LoggedIn admin = admin();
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

    private int records(LoggedIn admin) {
        return owner.queryForObject("select count(*) from audit_log where action = 'ADMIN_ACTION_REFUSED' and target_id = ?", Integer.class, admin.member().getId());
    }

    /** The two screens that name several people, with a flat that is ready for them. */
    private Several several(String screen, LoggedIn admin) throws Exception {
        FlatApi flats = new FlatApi(mvc);
        String flat = flats.flat(admin, flats.wing(admin, "A"), "1");
        Member first = login.member(admin.society(), Set.of(Role.OWNER), MemberStatus.ACTIVE);
        flats.post(admin, "/api/v1/flats/" + flat + "/owners", "{\"person\":" + FlatApi.existing(first.getId()) + ",\"ownerSince\":\"2019-01-01\",\"flatVersion\":" + flats.flatVersion(admin, flat)
                + "}").andExpect(status().isCreated());
        return (date, people) -> screen.equals("tenancy")
                ? flats.post(admin, "/api/v1/flats/" + flat + "/tenancy", "{\"tenants\":[" + String.join(",", people) + "],\"primaryIndex\":0,\"movedInOn\":\"" + date + "\",\"flatVersion\":"
                        + flats.flatVersion(admin, flat) + "}")
                : flats.post(admin, "/api/v1/flats/" + flat + "/transfer", "{\"date\":\"" + date + "\",\"newOwners\":[" + String.join(",", people) + "],\"primaryIndex\":0,\"flatVersion\":"
                        + flats.flatVersion(admin, flat) + "}");
    }

    private interface Several {
        ResultActions send(String date, List<String> people) throws Exception;
    }

    private static String someone() {
        return FlatApi.newPerson("Omkar Test", number());
    }

    /** B-116 (AC-B116.1, .3, .4): refused at the first, a middle or the last person: every one up to and with him counts, with one record. Saved: one for each. */
    @ParameterizedTest
    @CsvSource({"tenancy,0", "tenancy,1", "tenancy,3", "transfer,0", "transfer,1", "transfer,3"})
    void everyPersonLookedAtCountsWhenOneIsRefused(String screen, int refused) throws Exception {
        LoggedIn admin = admin();
        Several several = several(screen, admin);
        String today = BusinessTime.today(clock).toString();
        String used = login.active(admin.society(), Set.of(Role.OWNER)).person().getMobile().e164();
        String foreign = admin().person().getMobile().e164();
        int people = people(admin);
        int count = 0;
        for (String taken : List.of(used, foreign)) {
            List<String> named = new ArrayList<>(List.of(someone(), someone(), someone(), someone()));
            named.set(refused, FlatApi.newPerson("Omkar Test", taken));
            several.send(today, named).andExpect(status().isConflict());
            count += refused + 1;
            assertThat(counted(admin)).isEqualTo(count);
        }
        assertThat(records(admin)).isEqualTo(2);
        assertThat(people(admin)).as("nothing is saved").isEqualTo(people);
        several.send(today, List.of(someone(), someone(), someone())).andExpect(status().is2xxSuccessful());
        assertThat(counted(admin)).as("one for each new person").isEqualTo(count + 3);
        assertThat(records(admin)).isEqualTo(2);
    }

    /** B-116 (AC-B116.2, .4): the request ends later for a reason that is not about a number: the people looked at count, without a record; none looked at, none counted. */
    @ParameterizedTest
    @ValueSource(strings = {"tenancy", "transfer"})
    void everyPersonLookedAtCountsWhateverEndsTheRequest(String screen) throws Exception {
        LoggedIn admin = admin();
        Several several = several(screen, admin);
        String today = BusinessTime.today(clock).toString();
        String existing = FlatApi.existing(login.member(admin.society(), Set.of(Role.OWNER), MemberStatus.ACTIVE).getId());
        String unknown = FlatApi.existing(UUID.randomUUID());
        String withoutAddress = "{\"name\":\"Omkar Test\",\"mobile\":\"" + number() + "\"}";
        int people = people(admin);
        // no number was looked at: the date, and a person who does not exist before anybody else
        several.send(BusinessTime.today(clock).plusDays(9).toString(), List.of(someone(), someone())).andExpect(status().isBadRequest());
        several.send(today, List.of(unknown, someone())).andExpect(status().isNotFound());
        assertThat(counted(admin)).isZero();

        several.send(today, List.of(someone(), unknown)).andExpect(status().isNotFound());
        assertThat(counted(admin)).as("a person who does not exist").isEqualTo(1);
        several.send(today, List.of(someone(), someone(), withoutAddress)).andExpect(status().isBadRequest());
        assertThat(counted(admin)).as("a person without an address").isEqualTo(3);
        several.send(today, List.of(existing, someone(), existing)).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("ALREADY_LINKED"));
        assertThat(counted(admin)).as("the same person twice").isEqualTo(4);
        assertThat(records(admin)).isZero();
        assertThat(people(admin)).as("nothing is saved").isEqualTo(people);
    }

    /** B-116 (AC-B116.2): the program itself fails at the end, when all people were looked at. */
    @Test
    void everyPersonLookedAtCountsWhenTheProgramFails() throws Exception {
        LoggedIn admin = admin();
        Several several = several("tenancy", admin);
        owner.execute("create or replace function test_no_tenancy() returns trigger language plpgsql as $$ begin raise exception 'not now'; end $$");
        owner.execute("create trigger test_no_tenancy before insert on tenancy for each row when (new.society_id = '" + admin.society().getId() + "') execute function test_no_tenancy()");
        try {
            several.send(BusinessTime.today(clock).toString(), List.of(someone(), someone(), someone())).andExpect(status().is5xxServerError());
        } finally {
            owner.execute("drop trigger test_no_tenancy on tenancy");
            owner.execute("drop function test_no_tenancy()");
        }
        assertThat(counted(admin)).isEqualTo(3);
        assertThat(records(admin)).isZero();
    }

    /** B-116 (AC-B116.3): fewer actions left than people: the limit answers before the next number is looked at, the same for one in use and a free one. */
    @ParameterizedTest
    @ValueSource(strings = {"tenancy", "transfer"})
    void fewerActionsLeftThanPeople(String screen) throws Exception {
        LoggedIn admin = admin();
        Several several = several(screen, admin);
        String today = BusinessTime.today(clock).toString();
        String used = login.active(admin.society(), Set.of(Role.OWNER)).person().getMobile().e164();
        did(admin, 48);
        several.send(today, List.of(someone(), someone(), FlatApi.newPerson("Omkar Test", used))).andExpect(status().isTooManyRequests()).andExpect(jsonPath("$.limit").value("ADMIN_ACTIONS"));
        assertThat(counted(admin)).as("the two who were looked at").isEqualTo(50);
        for (String third : List.of(used, number())) {
            several.send(today, List.of(FlatApi.newPerson("Omkar Test", third))).andExpect(status().isTooManyRequests()).andExpect(jsonPath("$.limit").value("ADMIN_ACTIONS"));
        }
        assertThat(counted(admin)).isEqualTo(50);
        assertThat(records(admin)).isZero();
        assertThat(audits(admin, "ADMIN_LIMIT_REACHED")).as("one record an hour").hasSize(1);
    }

    /**
     * AC-B119.1 (B-119, D-49): flat requests of one admin, each with ten new people of whom the last is refused, all at the same moment. Four are at work at a time, so he
     * passes the 50 by at most 40 people, and everybody who was looked at is counted and every refusal recorded.
     */
    @Test
    void manyRequestsAtOnceGoLittleOverTheLimit() throws Exception {
        LoggedIn admin = admin();
        Several several = several("tenancy", admin);
        String today = BusinessTime.today(clock).toString();
        String used = login.active(admin.society(), Set.of(Role.OWNER)).person().getMobile().e164();
        List<String> ten = new ArrayList<>(java.util.stream.Stream.generate(AdminLimitIT::someone).limit(9).toList());
        ten.add(FlatApi.newPerson("Omkar Test", used));
        int people = people(admin);
        List<Integer> answers = new ArrayList<>();
        try (var pool = Executors.newFixedThreadPool(40)) {
            for (Future<Integer> f : pool.invokeAll(java.util.stream.Stream.<Callable<Integer>>generate(() -> () -> PressAgain.status(() -> several.send(today, ten).andReturn().getResponse()))
                    .limit(40).toList())) {
                answers.add(f.get());
            }
        }
        assertThat(answers).containsOnly(409, 429);
        // a request that meets the limit half way has looked at the people before: they count, and the record of the limit is theirs (B-116)
        assertThat(counted(admin)).isBetween(Math.max(50, 10 * records(admin)), 90);
        assertThat(java.util.Collections.frequency(answers, 409)).isEqualTo(records(admin));
        assertThat(audits(admin, "ADMIN_LIMIT_REACHED")).as("one record an hour").hasSize(1);
        assertThat(people(admin)).isEqualTo(people);
        invite(admin, number()).andExpect(status().isTooManyRequests()).andExpect(jsonPath("$.limit").value("ADMIN_ACTIONS"));
    }
}
