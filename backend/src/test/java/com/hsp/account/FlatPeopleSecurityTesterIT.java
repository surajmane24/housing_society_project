package com.hsp.account;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.common.security.Role;
import com.hsp.common.testsupport.TestLogin;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import com.hsp.common.time.BusinessTime;
import com.hsp.flat.FlatApi;
import com.hsp.people.entity.MemberStatus;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

/** Security tester, B-116: one Society Admin on all five screens at the same moment, below his limit: every person looked at counts exactly once, one record for each refusal. */
class FlatPeopleSecurityTesterIT extends AccountTestBase {

    private record Call(String path, String body, int people) {}

    private int counted(LoggedIn admin) {
        return owner.queryForObject("select count(*) from action_attempt where member_id = ? and action = 'PEOPLE_ADMIN'", Integer.class, admin.member().getId());
    }

    private String someone() {
        return FlatApi.newPerson("Omkar Test", TestLogin.randomMobile().e164());
    }

    private String flatWithOwner(FlatApi api, LoggedIn admin, String wing, String number) throws Exception {
        String flat = api.flat(admin, wing, number);
        var member = login.member(admin.society(), Set.of(Role.OWNER), MemberStatus.ACTIVE);
        api.post(admin, "/api/v1/flats/" + flat + "/owners", "{\"person\":" + FlatApi.existing(member.getId()) + ",\"ownerSince\":\"2019-01-01\",\"flatVersion\":" + api.flatVersion(admin, flat) + "}")
                .andExpect(status().isCreated());
        return flat;
    }

    @Test
    @Timeout(120)
    void allFiveScreensAtTheSameMoment() throws Exception {
        LoggedIn admin = login.active(Set.of(Role.SOCIETY_ADMIN));
        LoggedIn other = login.active(Set.of(Role.SOCIETY_ADMIN));
        FlatApi api = new FlatApi(mvc);
        String wing = api.wing(admin, "A");
        String let = flatWithOwner(api, admin, wing, "1");
        String empty = flatWithOwner(api, admin, wing, "2");
        String today = BusinessTime.today(clock).toString();
        api.post(admin, "/api/v1/flats/" + let + "/tenancy", "{\"tenants\":[" + someone() + "],\"primaryIndex\":0,\"movedInOn\":\"" + today + "\",\"flatVersion\":" + api.flatVersion(admin, let) + "}")
                .andExpect(status().isCreated());
        String tenancy = owner.queryForObject("select id::text from tenancy where flat_id = ?::uuid", String.class, let);
        long tenancyVersion = owner.queryForObject("select version from tenancy where id = ?::uuid", Long.class, tenancy);
        String version = ",\"flatVersion\":" + api.flatVersion(admin, let) + "}";
        String emptyVersion = ",\"flatVersion\":" + api.flatVersion(admin, empty) + "}";
        String inUse = FlatApi.newPerson("Omkar Test", other.person().getMobile().e164());
        String url = "/api/v1/flats/" + let;

        List<Call> calls = new ArrayList<>();
        for (int i = 0; i < 5; i++) {
            calls.add(new Call(url + "/owners", "{\"person\":" + inUse + ",\"ownerSince\":\"2020-01-01\"" + version, 1));
            calls.add(new Call(url + "/transfer", "{\"date\":\"" + today + "\",\"newOwners\":[" + someone() + "," + someone() + "," + inUse + "],\"primaryIndex\":0" + version, 3));
            calls.add(new Call("/api/v1/flats/" + empty + "/tenancy", "{\"tenants\":[" + someone() + "," + inUse + "," + someone() + "],\"primaryIndex\":0,\"movedInOn\":\"" + today + "\"" + emptyVersion, 2));
            calls.add(new Call(url + "/tenancy/" + tenancy + "/tenants", "{\"person\":" + inUse + ",\"movedInOn\":\"" + today + "\",\"version\":" + tenancyVersion + "}", 1));
            calls.add(new Call(url + "/family", "{\"person\":" + inUse + ",\"household\":\"OWNER\",\"familyRelation\":\"SPOUSE\"}", 1));
        }
        int before = counted(admin);
        CyclicBarrier go = new CyclicBarrier(calls.size());
        List<Integer> answers = new ArrayList<>();
        try (var pool = Executors.newFixedThreadPool(calls.size())) {
            for (Future<Integer> f : pool.invokeAll(calls.stream().<Callable<Integer>>map(c -> () -> {
                go.await();
                return api.post(admin, c.path(), c.body()).andReturn().getResponse().getStatus();
            }).toList())) {
                answers.add(f.get());
            }
        }
        assertThat(answers).containsOnly(409);
        assertThat(counted(admin) - before).isEqualTo(calls.stream().mapToInt(Call::people).sum()).isEqualTo(40);
        assertThat(owner.queryForObject("select count(*) from audit_log where action = 'ADMIN_ACTION_REFUSED' and target_id = ?", Integer.class, admin.member().getId())).isEqualTo(25);
        assertThat(counted(other)).isZero();
    }
}
