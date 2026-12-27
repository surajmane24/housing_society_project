package com.hsp.people;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.common.security.Role;
import com.hsp.common.testsupport.AbstractIntegrationTest;
import com.hsp.common.testsupport.OwnerJdbc;
import com.hsp.common.testsupport.TestLogin;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import com.hsp.common.testsupport.TestPeople;
import com.hsp.flat.FlatApi;
import com.hsp.people.entity.Member;
import com.hsp.people.entity.MemberStatus;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/** F-025 US-11, AC-4.7: who may have the same address in a society, on every way an address or a role is given; nothing is said about another society. */
@AutoConfigureMockMvc
class SharingRulesIT extends AbstractIntegrationTest {

    @Autowired MockMvc mvc;
    @Autowired TestLogin login;
    JdbcTemplate jdbc = OwnerJdbc.template();

    private ResultActions send(LoggedIn in, MockHttpServletRequestBuilder request, String body) throws Exception {
        return mvc.perform(request.header("Authorization", in.bearer()).contentType(MediaType.APPLICATION_JSON).content(body));
    }

    private ResultActions invite(LoggedIn admin, String email) throws Exception {
        return send(admin, post("/api/v1/people"), "{\"name\":\"New Person\",\"mobile\":\"" + TestLogin.randomMobile().e164() + "\",\"email\":\"" + email
                + "\",\"roles\":[\"COMMITTEE_MEMBER\"]}");
    }

    private Member person(LoggedIn admin, Role role, MemberStatus status, String email) {
        Member m = login.member(admin.society(), Set.of(role), status);
        jdbc.update("update person set email = ? where id = ?", email, m.getPersonId());
        return m;
    }

    private long version(Member m) {
        return jdbc.queryForObject("select version from society_member where id = ?", Long.class, m.getId());
    }

    private static String address() {
        return "fam" + UUID.randomUUID().toString().substring(0, 12) + "@example.in";
    }

    private String flat(LoggedIn admin) throws Exception {
        return flat(admin, "A");
    }

    private String flat(LoggedIn admin, String wing) throws Exception {
        FlatApi api = new FlatApi(mvc);
        return api.flat(admin, api.wing(admin, wing), "101");
    }

    private long flatVersion(String flat) {
        return jdbc.queryForObject("select version from flat where id = ?::uuid", Long.class, flat);
    }

    private ResultActions addOwner(LoggedIn admin, String flat, String email) throws Exception {
        return send(admin, post("/api/v1/flats/" + flat + "/owners"), "{\"person\":{\"name\":\"New Owner\",\"mobile\":\"" + TestLogin.randomMobile().e164()
                + "\",\"email\":\"" + email + "\"},\"ownerSince\":\"2020-01-01\",\"flatVersion\":" + flatVersion(flat) + "}");
    }

    /** AC-11.1, 11.2, 11.5: four residents share, in any letters; the fifth is refused; a deactivated one does not count, an expired invite does. */
    @Test
    void fourResidentsMayShareAndTheFifthMayNot() throws Exception {
        LoggedIn admin = login.active(Set.of(Role.SOCIETY_ADMIN));
        String email = address();
        String flat = flat(admin);
        person(admin, Role.OWNER, MemberStatus.ACTIVE, email.toUpperCase());
        Member expired = person(admin, Role.FAMILY_MEMBER, MemberStatus.INVITED, email);
        jdbc.update("update society_member set invite_expires_at = now() - interval '1 day' where id = ?", expired.getId());
        person(admin, Role.FAMILY_MEMBER, MemberStatus.DEACTIVATED, email);
        addOwner(admin, flat, "Fam" + email.substring(3)).andExpect(status().isCreated());
        addOwner(admin, flat, email).andExpect(status().isCreated());
        ResultActions fifth = addOwner(admin, flat, email).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("EMAIL_SHARE_LIMIT"))
                .andExpect(jsonPath("$.fieldErrors[0].field").value("person.email"));
        assertThat(fifth.andReturn().getResponse().getContentAsString()).doesNotContain("@").doesNotContain("Test Person").doesNotContain("New Owner");
        // AC-11.5: nothing but letters and spaces around is treated as equal
        addOwner(admin, flat, email.replace("fam", "fam.")).andExpect(status().isCreated());
    }

    /** AC-11.3: nobody shares with a committee person, in both directions. */
    @Test
    void aCommitteePersonSharesWithNobody() throws Exception {
        LoggedIn admin = login.active(Set.of(Role.SOCIETY_ADMIN));
        String flat = flat(admin);
        String resident = address();
        person(admin, Role.OWNER, MemberStatus.ACTIVE, resident);
        invite(admin, resident).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("EMAIL_COMMITTEE_SHARED"))
                .andExpect(jsonPath("$.fieldErrors[0].field").value("email"));
        for (Role role : List.of(Role.SOCIETY_ADMIN, Role.TREASURER, Role.COMMITTEE_MEMBER)) {
            String committee = address();
            person(admin, role, MemberStatus.ACTIVE, committee);
            addOwner(admin, flat, committee).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("EMAIL_COMMITTEE_SHARED"));
            invite(admin, committee.toUpperCase()).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("EMAIL_COMMITTEE_SHARED"));
        }
        invite(admin, address()).andExpect(status().isCreated());
    }

    /** AC-11.3: a committee role for somebody whose address is shared; a second committee role and a new name stay possible for one who has one already. */
    @Test
    void aCommitteeRoleNeedsAnOwnAddress() throws Exception {
        LoggedIn admin = login.active(Set.of(Role.SOCIETY_ADMIN));
        String shared = address();
        Member one = person(admin, Role.OWNER, MemberStatus.ACTIVE, shared);
        Member two = person(admin, Role.OWNER, MemberStatus.ACTIVE, shared);
        String treasurer = "{\"name\":\"Test Person\",\"roles\":[\"TREASURER\"],\"version\":%d}";
        send(admin, put("/api/v1/people/" + one.getId()), treasurer.formatted(version(one))).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("EMAIL_COMMITTEE_SHARED"));
        assertThat(jdbc.queryForObject("select array_to_string(roles, ',') from society_member where id = ?", String.class, one.getId())).isEqualTo("OWNER");
        jdbc.update("update person set email = ? where id = ?", address(), two.getPersonId());
        send(admin, put("/api/v1/people/" + one.getId()), treasurer.formatted(version(one))).andExpect(status().isOk());
        // data from before F-025: he has the role and a shared address; his name can still be changed
        jdbc.update("update person set email = ? where id = ?", shared, two.getPersonId());
        send(admin, put("/api/v1/people/" + one.getId()), "{\"name\":\"New Name\",\"roles\":[\"TREASURER\"],\"version\":" + version(one) + "}").andExpect(status().isOk());
        // a person from before F-025 without an address gets the role; there is nothing to share
        Member none = login.member(admin.society(), Set.of(Role.OWNER), MemberStatus.ACTIVE);
        TestPeople.withoutAddress(jdbc, none.getPersonId());
        send(admin, put("/api/v1/people/" + none.getId()), treasurer.formatted(version(none))).andExpect(status().isOk());
    }

    /** N-8: he is checked when he comes back, by the button and by a new flat link. */
    @Test
    void aDeactivatedPersonIsCheckedWhenHeComesBack() throws Exception {
        LoggedIn admin = login.active(Set.of(Role.SOCIETY_ADMIN));
        String flat = flat(admin);
        String email = address();
        Member back = person(admin, Role.OWNER, MemberStatus.DEACTIVATED, email);
        for (int i = 0; i < 4; i++) {
            person(admin, Role.OWNER, MemberStatus.ACTIVE, email);
        }
        send(admin, post("/api/v1/people/" + back.getId() + "/reactivate"), "{\"version\":" + version(back) + "}").andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("EMAIL_SHARE_LIMIT"));
        send(admin, post("/api/v1/flats/" + flat + "/owners"), "{\"person\":{\"memberId\":\"" + back.getId() + "\",\"reactivate\":true},\"ownerSince\":\"2020-01-01\",\"flatVersion\":" + flatVersion(flat) + "}")
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("EMAIL_SHARE_LIMIT"));
        assertThat(jdbc.queryForObject("select status from society_member where id = ?", String.class, back.getId())).isEqualTo("DEACTIVATED");
        jdbc.update("update person set email = ? where id = ?", address(), back.getPersonId());
        send(admin, post("/api/v1/people/" + back.getId() + "/reactivate"), "{\"version\":" + version(back) + "}").andExpect(status().isOk());
    }

    /** AC-4.7, 11.7: an address of another society is neither refused nor mentioned, also one of a committee person and one that is full there. */
    @Test
    void anotherSocietyIsNeverCompared() throws Exception {
        LoggedIn other = login.active(Set.of(Role.SOCIETY_ADMIN));
        String committee = address();
        person(other, Role.TREASURER, MemberStatus.ACTIVE, committee);
        String full = address();
        for (int i = 0; i < 4; i++) {
            person(other, Role.OWNER, MemberStatus.ACTIVE, full);
        }
        LoggedIn admin = login.active(Set.of(Role.SOCIETY_ADMIN));
        invite(admin, committee).andExpect(status().isCreated());
        addOwner(admin, flat(admin), full).andExpect(status().isCreated());
    }

    /** Two admins give the last place at the same moment: the society lock lets one through. */
    @Test
    void theLastPlaceIsGivenOnce() throws Exception {
        LoggedIn admin = login.active(Set.of(Role.SOCIETY_ADMIN));
        LoggedIn second = login.login(login.member(admin.society(), Set.of(Role.SOCIETY_ADMIN), MemberStatus.ACTIVE), "WEB");
        String email = address();
        List<String> flats = List.of(flat(admin, "A"), flat(admin, "B")); // two flats, so only the address is in dispute
        for (int i = 0; i < 3; i++) {
            person(admin, Role.OWNER, MemberStatus.ACTIVE, email);
        }
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            CountDownLatch go = new CountDownLatch(1);
            List<Future<Integer>> both = java.util.stream.IntStream.range(0, 2).mapToObj(i -> pool.submit(() -> {
                go.await();
                return addOwner(i == 0 ? admin : second, flats.get(i), email).andReturn().getResponse().getStatus();
            })).toList();
            go.countDown();
            assertThat(List.of(both.get(0).get(), both.get(1).get())).containsExactlyInAnyOrder(201, 409);
        } finally {
            pool.shutdownNow();
        }
        assertThat(jdbc.queryForObject("select count(*) from person where lower(email) = ?", Integer.class, email)).isEqualTo(4);
    }
}
