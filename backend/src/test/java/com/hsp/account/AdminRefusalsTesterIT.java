package com.hsp.account;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.common.security.Role;
import com.hsp.common.testsupport.PressAgain;
import com.hsp.common.testsupport.TestLogin;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import com.hsp.flat.FlatApi;
import com.hsp.people.entity.Member;
import com.hsp.people.entity.MemberStatus;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.ResultActions;

/** Gate G-2, B-094 (AC-B094.1, .2): a new person who is refused on each screen of the flats, because of his number or of his address. {@code AdminLimitIT} has the People screens. */
class AdminRefusalsTesterIT extends AccountTestBase {

    private LoggedIn admin;
    private FlatApi api;
    private String flat;
    private String let;
    private String empty;
    private String tenancy;

    private interface Way {
        ResultActions send(String person) throws Exception;
    }

    @BeforeEach
    void flats() throws Exception {
        admin = login.active(Set.of(Role.SOCIETY_ADMIN));
        api = new FlatApi(mvc);
        String wing = api.wing(admin, "A");
        flat = api.flat(admin, wing, "1");
        let = api.flat(admin, wing, "2");
        empty = api.flat(admin, wing, "3");
        Member owners = login.member(admin.society(), Set.of(Role.OWNER), MemberStatus.ACTIVE);
        for (String f : List.of(flat, let, empty)) {
            api.post(admin, "/api/v1/flats/" + f + "/owners", "{\"person\":" + FlatApi.existing(owners.getId()) + ",\"ownerSince\":\"2019-01-01\",\"flatVersion\":"
                    + api.flatVersion(admin, f) + "}").andExpect(status().isCreated());
        }
        Member tenant = login.member(admin.society(), Set.of(Role.TENANT), MemberStatus.ACTIVE);
        tenancy = FlatApi.read(api.post(admin, "/api/v1/flats/" + let + "/tenancy", "{\"tenants\":[" + FlatApi.existing(tenant.getId())
                + "],\"primaryIndex\":0,\"movedInOn\":\"2023-01-01\",\"flatVersion\":" + api.flatVersion(admin, let) + "}").andExpect(status().isCreated()), "$.tenantHousehold.tenancyId");
    }

    private Map<String, Way> ways() {
        Map<String, Way> ways = new LinkedHashMap<>();
        ways.put("family", p -> api.post(admin, "/api/v1/flats/" + flat + "/family", "{\"household\":\"OWNER\",\"person\":" + p + ",\"familyRelation\":\"SPOUSE\"}"));
        ways.put("owner", p -> api.post(admin, "/api/v1/flats/" + flat + "/owners", "{\"person\":" + p + ",\"ownerSince\":\"2020-01-01\",\"flatVersion\":" + api.flatVersion(admin, flat) + "}"));
        ways.put("co-tenant", p -> api.post(admin, "/api/v1/flats/" + let + "/tenancy/" + tenancy + "/tenants", "{\"person\":" + p + ",\"movedInOn\":\"2023-02-01\",\"version\":"
                + owner.queryForObject("select version from tenancy where id = ?::uuid", Long.class, tenancy) + "}"));
        ways.put("tenancy", p -> api.post(admin, "/api/v1/flats/" + empty + "/tenancy", "{\"tenants\":[" + p + "],\"primaryIndex\":0,\"movedInOn\":\"2023-01-01\",\"flatVersion\":"
                + api.flatVersion(admin, empty) + "}"));
        ways.put("transfer", p -> api.post(admin, "/api/v1/flats/" + flat + "/transfer", "{\"date\":\"" + LocalDate.now(ZoneId.of("Asia/Kolkata")) + "\",\"newOwners\":[" + p
                + "],\"primaryIndex\":0,\"flatVersion\":" + api.flatVersion(admin, flat) + "}"));
        return ways;
    }

    private static String person(String mobile, String address) {
        return "{\"name\":\"Nina Test\",\"mobile\":\"" + mobile + "\",\"email\":\"" + address + "\"}";
    }

    private int counted() {
        return owner.queryForObject("select count(*) from action_attempt where member_id = ? and action = 'PEOPLE_ADMIN'", Integer.class, admin.member().getId());
    }

    private List<String> records() {
        return owner.queryForList("select detail::text from audit_log where action = 'ADMIN_ACTION_REFUSED' and target_id = ?", String.class, admin.member().getId());
    }

    @Test
    void everyFlatScreenCountsAndRecordsARefusal() throws Exception {
        LoggedIn resident = login.active(admin.society(), Set.of(Role.OWNER));
        LoggedIn treasurer = login.active(admin.society(), Set.of(Role.TREASURER));
        LoggedIn stranger = login.active(Set.of(Role.OWNER));
        long people = owner.queryForObject("select count(*) from society_member where society_id = ?", Long.class, admin.society().getId());
        int count = 0;
        for (Map.Entry<String, Way> way : ways().entrySet()) {
            for (Map.Entry<String, String> refused : Map.of("number in this society", person(resident.person().getMobile().e164(), fresh("nina")),
                    "number in another society", person(stranger.person().getMobile().e164(), fresh("nina")),
                    "address of a committee person", person(TestLogin.randomMobile().e164(), addressOf(treasurer))).entrySet()) {
                String as = way.getKey() + ", " + refused.getKey();
                assertThat(way.getValue().send(refused.getValue()).andReturn().getResponse().getStatus()).as(as).isEqualTo(409);
                assertThat(counted()).as(as).isEqualTo(++count);
                assertThat(records()).as(as).hasSize(count).containsOnly("{\"kind\": \"INVITE\"}");
            }
        }
        assertThat(owner.queryForObject("select count(*) from society_member where society_id = ?", Long.class, admin.society().getId())).as("nobody was made").isEqualTo(people);
    }

    /** At the limit each of these screens refuses before it looks at the number: the answer is the same for one that is used and one that is not. */
    @Test
    void atTheLimitNoFlatScreenTellsAboutANumber() throws Exception {
        String used = login.active(admin.society(), Set.of(Role.OWNER)).person().getMobile().e164();
        owner.update("insert into action_attempt (id, society_id, member_id, action, attempted_at) select gen_random_uuid(), ?, ?, 'PEOPLE_ADMIN', ? from generate_series(1, 50)",
                admin.society().getId(), admin.member().getId(), Timestamp.from(clock.instant().minusSeconds(600)));
        for (Map.Entry<String, Way> way : ways().entrySet()) {
            for (String mobile : List.of(used, TestLogin.randomMobile().e164())) {
                way.getValue().send(person(mobile, fresh("nina"))).andExpect(status().isTooManyRequests()).andExpect(jsonPath("$.limit").value("ADMIN_ACTIONS"));
            }
        }
        assertThat(counted()).isEqualTo(50);
        assertThat(records()).isEmpty();
        assertThat(audits(admin, "ADMIN_LIMIT_REACHED")).hasSize(1);
    }

    /** Refused tries at the same moment: none is forgotten. Just below the limit a few more than 50 can come through (known, 03-dev-notes.md batch 6, section 8, point 2). */
    @Test
    void refusedTriesAtTheSameMomentAreAllCounted() throws Exception {
        String used = login.active(admin.society(), Set.of(Role.OWNER)).person().getMobile().e164();
        Way owners = ways().get("family");
        try (var pool = Executors.newFixedThreadPool(8)) {
            var all = pool.invokeAll(java.util.stream.Stream.generate(() -> (Callable<Integer>) () -> PressAgain.status(() -> owners.send(person(used, fresh("nina"))).andReturn().getResponse()))
                    .limit(24).toList());
            for (var one : all) {
                assertThat(one.get()).isEqualTo(409);
            }
        }
        assertThat(counted()).isEqualTo(24);
        assertThat(records()).hasSize(24);
    }
}
