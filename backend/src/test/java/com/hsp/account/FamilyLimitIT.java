package com.hsp.account;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.common.security.Role;
import com.hsp.common.testsupport.TestLogin;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import com.hsp.common.testsupport.TestPeople;
import com.hsp.flat.FlatApi;
import com.hsp.people.entity.Member;
import com.hsp.people.entity.MemberStatus;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.ResultActions;

/** F-025 AC-12.8, 12.9 (B-017): 5 refused tries and 10 added people in 24 hours for one resident; turns round what F-003 SEC-3 left open. */
class FamilyLimitIT extends AccountTestBase {

    private FlatApi flats;
    private LoggedIn admin;
    private LoggedIn resident;
    private String flat;

    @BeforeEach
    void household() throws Exception {
        flats = new FlatApi(mvc);
        admin = login.active(Set.of(Role.SOCIETY_ADMIN));
        flat = flats.flat(admin, flats.wing(admin, "A"), "1");
        resident = owner(flat);
    }

    private LoggedIn owner(String flatId) throws Exception {
        Member m = login.member(admin.society(), Set.of(Role.OWNER), MemberStatus.ACTIVE);
        flats.post(admin, "/api/v1/flats/" + flatId + "/owners", "{\"person\":" + FlatApi.existing(m.getId()) + ",\"ownerSince\":\"2019-01-01\",\"flatVersion\":"
                + flats.flatVersion(admin, flatId) + "}").andExpect(status().isCreated());
        return login.login(m, "WEB");
    }

    private static String number() {
        return TestLogin.randomMobile().e164();
    }

    private ResultActions add(LoggedIn who, String mobile, String address) throws Exception {
        return flats.post(who, "/api/v1/my-flats/" + flat + "/family", "{\"name\":\"Sita Test\",\"email\":\"" + address + "\",\"mobile\":\"" + mobile + "\",\"familyRelation\":\"SON\"}");
    }

    private ResultActions add(String mobile) throws Exception {
        return add(resident, mobile, TestPeople.emailOf(mobile));
    }

    private int counted(String action) {
        return owner.queryForObject("select count(*) from action_attempt where member_id = ? and action = ?", Integer.class, resident.member().getId(), action);
    }

    private static String neutral(MockHttpServletResponse r) throws Exception {
        return r.getStatus() + r.getContentAsString().replaceAll("\"(requestId|traceId)\":\"[^\"]*\"", "ID").replaceAll("\"retryAfterSeconds\":\\d+", "N");
    }

    /** Every kind of refusal counts; after the fifth every number gets the same answer, also one that is free. */
    @Test
    void fiveRefusedTriesInADay() throws Exception {
        LoggedIn neighbour = login.active(admin.society(), Set.of(Role.OWNER));
        LoggedIn elsewhere = login.active(Set.of(Role.OWNER));
        String known = neighbour.person().getMobile().e164();
        add(known).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("MOBILE_NOT_AVAILABLE"));
        add(elsewhere.person().getMobile().e164()).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("MOBILE_NOT_AVAILABLE"));
        add(resident.person().getMobile().e164()).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("ALREADY_LINKED"));
        add(resident, number(), addressOf(admin)).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("EMAIL_COMMITTEE_SHARED"))
                .andExpect(jsonPath("$.fieldErrors[0].field").value("email"));
        add(number()).andExpect(status().isCreated());
        // a mistake in the form is no try
        add(resident, "12345", "x@example.in").andExpect(status().isBadRequest());
        assertThat(counted("FAMILY_REFUSED")).isEqualTo(4);
        add(known).andExpect(status().isConflict());

        List<String> answers = new ArrayList<>();
        for (String m : List.of(known, elsewhere.person().getMobile().e164(), resident.person().getMobile().e164(), number(), number())) {
            answers.add(neutral(add(m).andExpect(status().isTooManyRequests()).andExpect(jsonPath("$.code").value("RATE_LIMITED")).andExpect(jsonPath("$.limit").value("FAMILY_ADD"))
                    .andExpect(jsonPath("$.retryAfterSeconds").isNumber()).andReturn().getResponse()));
        }
        assertThat(answers).containsOnly(answers.getFirst());
        assertThat(counted("FAMILY_REFUSED")).isEqualTo(5);
        assertThat(counted("FAMILY_ADDED")).isEqualTo(1);

        List<Map<String, Object>> refused = audits(resident, "FAMILY_ADD_REFUSED");
        assertThat(refused).extracting(r -> r.get("reason")).containsExactlyInAnyOrder("MOBILE_NOT_AVAILABLE", "MOBILE_NOT_AVAILABLE", "ALREADY_LINKED", "EMAIL_COMMITTEE_SHARED",
                "MOBILE_NOT_AVAILABLE");
        assertThat(refused).allSatisfy(r -> assertThat((String) r.get("text")).doesNotContain("@").doesNotContainPattern("[0-9]{5}"));
        assertThat(audits(resident, "FAMILY_ADD_LIMIT_REACHED")).as("one record a day").hasSize(1);

        // it is his own limit: another resident is free, and the committee can still add the person
        String second = flats.flat(admin, flats.wing(admin, "B"), "1");
        LoggedIn other = owner(second);
        String free = number();
        flats.post(other, "/api/v1/my-flats/" + second + "/family", "{\"name\":\"Sita Test\"," + TestPeople.emailField(free) + "\"mobile\":\"" + free + "\",\"familyRelation\":\"SON\"}")
                .andExpect(status().isCreated());
        assertThat(audits(other, "FAMILY_ADD_LIMIT_REACHED")).isEmpty();
        flats.post(admin, "/api/v1/flats/" + flat + "/family", "{\"household\":\"OWNER\",\"person\":" + FlatApi.existing(neighbour.member().getId()) + ",\"familyRelation\":\"BROTHER\"}")
                .andExpect(status().isCreated());

        clock.advance(Duration.ofHours(24).plusMinutes(1));
        resident = sameSession(resident);
        add(number()).andExpect(status().isCreated());
    }

    @Test
    void tenAddedPeopleInADay() throws Exception {
        for (int i = 0; i < 10; i++) {
            add(number()).andExpect(status().isCreated());
        }
        add(number()).andExpect(status().isTooManyRequests()).andExpect(jsonPath("$.limit").value("FAMILY_ADD"));
        assertThat(counted("FAMILY_ADDED")).isEqualTo(10);
        assertThat(owner.queryForObject("select count(*) from flat_link where flat_id = ?::uuid", Integer.class, flat)).isEqualTo(11);
        assertThat(audits(resident, "FAMILY_ADD_LIMIT_REACHED")).hasSize(1);
        assertThat(audits(resident, "FAMILY_ADD_REFUSED")).isEmpty();
    }

    /** AC-12.10: tries at the same moment take the last place once; the count is in the database, whichever server they reach. */
    @Test
    void theLastPlaceIsTakenOnce() throws Exception {
        String taken = login.active(admin.society(), Set.of(Role.OWNER)).person().getMobile().e164();
        for (int i = 0; i < 4; i++) {
            add(taken).andExpect(status().isConflict());
        }
        List<Integer> all = new ArrayList<>();
        try (var pool = Executors.newFixedThreadPool(4)) {
            for (Future<Integer> f : pool.invokeAll(Stream.generate(() -> (Callable<Integer>) () -> add(taken).andReturn().getResponse().getStatus()).limit(4).toList())) {
                all.add(f.get());
            }
        }
        assertThat(all).containsExactlyInAnyOrder(409, 429, 429, 429);
        assertThat(counted("FAMILY_REFUSED")).isEqualTo(5);
    }
}
