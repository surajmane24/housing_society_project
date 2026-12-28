package com.hsp.account;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.common.security.Role;
import com.hsp.common.testsupport.TestLogin;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import com.hsp.common.time.BusinessTime;
import com.hsp.flat.FlatApi;
import com.hsp.people.entity.Member;
import com.hsp.people.entity.MemberStatus;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

/** Re-check after gate G-2, B-116 (AC-B116.1 to .4): the count of a Society Admin after requests that name several people, in random mixtures. */
@Timeout(240)
class FlatPeopleTesterIT extends AccountTestBase {

    /** One flat with an owner, and what its Society Admin has done so far. */
    private final class Office {
        final LoggedIn admin = login.active(Set.of(Role.SOCIETY_ADMIN));
        final FlatApi api = new FlatApi(mvc);
        final String flat;
        final String used = login.member(admin.society(), Set.of(Role.OWNER), MemberStatus.ACTIVE).getPerson().getMobile().e164();
        final long version;

        Office() throws Exception {
            flat = api.flat(admin, api.wing(admin, "A"), "1");
            Member first = login.member(admin.society(), Set.of(Role.OWNER), MemberStatus.ACTIVE);
            api.post(admin, "/api/v1/flats/" + flat + "/owners", "{\"person\":" + FlatApi.existing(first.getId()) + ",\"ownerSince\":\"2019-01-01\",\"flatVersion\":" + api.flatVersion(admin, flat)
                    + "}").andExpect(status().isCreated());
            version = api.flatVersion(admin, flat);
        }

        int tenancy(List<String> people) throws Exception {
            return api.post(admin, "/api/v1/flats/" + flat + "/tenancy", "{\"tenants\":[" + String.join(",", people) + "],\"primaryIndex\":0,\"movedInOn\":\"" + BusinessTime.today(clock)
                    + "\",\"flatVersion\":" + version + "}").andReturn().getResponse().getStatus();
        }

        int counted() {
            return owner.queryForObject("select count(*) from action_attempt where member_id = ? and action = 'PEOPLE_ADMIN'", Integer.class, admin.member().getId());
        }

        int records() {
            return owner.queryForObject("select count(*) from audit_log where action = 'ADMIN_ACTION_REFUSED' and target_id = ?", Integer.class, admin.member().getId());
        }
    }

    private static String someone() {
        return FlatApi.newPerson("Omkar Test", TestLogin.randomMobile().e164());
    }

    /** New people, people of the society and one refused number in a random order: exactly the new ones up to and with the refused one count. */
    @Test
    void onlyThePeopleWhoWereLookedAtCount() throws Exception {
        Random random = new Random(116);
        for (int round = 0; round < 12; round++) {
            Office office = new Office();
            int count = 0;
            for (int request = 0; request < 4; request++) {
                List<String> people = new ArrayList<>();
                int looked = 0;
                int size = 1 + random.nextInt(5);
                int refused = random.nextInt(size);
                for (int i = 0; i < size; i++) {
                    if (i == refused) {
                        people.add(FlatApi.newPerson("Omkar Test", office.used));
                        looked++;
                    } else if (random.nextInt(3) == 0) {
                        people.add(FlatApi.existing(login.member(office.admin.society(), Set.of(Role.OWNER), MemberStatus.ACTIVE).getId()));
                    } else {
                        people.add(someone());
                        looked += i < refused ? 1 : 0;
                    }
                }
                assertThat(office.tenancy(people)).isEqualTo(409);
                count += looked;
                assertThat(office.counted()).as("round " + round + ", request " + request + ": " + people).isEqualTo(count);
                assertThat(office.records()).isEqualTo(request + 1);
            }
        }
    }
}
