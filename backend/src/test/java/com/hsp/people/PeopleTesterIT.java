package com.hsp.people;

import com.hsp.common.testsupport.OwnerJdbc;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.common.contact.MobileNumber;
import com.hsp.common.security.Role;
import com.hsp.common.testsupport.AbstractIntegrationTest;
import com.hsp.common.testsupport.TestLogin;
import com.hsp.common.testsupport.TestPeople;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import com.hsp.people.entity.Member;
import com.hsp.people.entity.MemberStatus;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

/**
 * Tester, slice B: the points the developer was least sure of, tried from outside (AC-6.1 search with and without the right
 * to see numbers, AC-6.5 two admins at once and the last admin, AC-5.8 / 6.6 numbers that become free, AC-3.4 ids of the
 * wrong kind). Added by the tester; no developer test was changed.
 */
class PeopleTesterIT extends AbstractIntegrationTest {

    @Autowired MockMvc mvc;
    @Autowired TestLogin login;
    JdbcTemplate jdbc = OwnerJdbc.template();

    private ResultActions list(LoggedIn in, String query) throws Exception {
        return mvc.perform(get(java.net.URI.create("/api/v1/people" + query)).header("Authorization", in.bearer()));
    }

    private ResultActions postJson(LoggedIn in, String path, String body) throws Exception {
        return mvc.perform(post("/api/v1/people" + path).header("Authorization", in.bearer()).contentType(MediaType.APPLICATION_JSON).content(body));
    }

    private ResultActions putJson(LoggedIn in, String path, String body) throws Exception {
        return mvc.perform(put("/api/v1/people" + path).header("Authorization", in.bearer()).contentType(MediaType.APPLICATION_JSON).content(body));
    }

    private long version(UUID memberId) {
        return jdbc.queryForObject("select version from society_member where id = ?", Long.class, memberId);
    }

    private int activeAdmins(UUID societyId) {
        return jdbc.queryForObject("select count(*) from society_member where society_id = ? and status = 'ACTIVE' and 'SOCIETY_ADMIN' = any(roles) and deleted_at is null",
                Integer.class, societyId);
    }

    // ---- search with and without the right to see numbers (AC-6.1, design section 0) ----

    @Test
    void withoutTheRightToSeeNumbersOnlyTheWholeNumberOrItsLastFourDigitsFindAPerson() throws Exception {
        LoggedIn committee = login.active(Set.of(Role.COMMITTEE_MEMBER));
        // BUG-8: a piece of 4 digits or fewer that happens to be the end of the number finds it, rightly. Draw again until
        // none of the pieces of this test is the end of the number (a random number made the test fail now and then).
        MobileNumber number;
        String n;
        do {
            number = TestLogin.randomMobile();
            n = number.e164().substring(3); // ten digits
        } while (PeopleSearchTestData.anyPieceIsTheEndOf(n, n.substring(1, 5), n.substring(1, 6), n.substring(0, 6), n.substring(0, 4), "91", n.substring(0, 1), "+91",
                n.substring(0, 8)));
        String last4 = n.substring(6);
        login.member(committee.society(), number, "Hidden Number", Set.of(Role.OWNER), MemberStatus.ACTIVE);
        for (String piece : new String[] {n.substring(1, 5), n.substring(1, 6), n.substring(0, 6), n.substring(0, 4), "91", n.substring(0, 1), "+91", n.substring(0, 8)}) {
            // not "no result at all": a piece of one or two digits may end somebody else's random number
            String body = list(committee, "?search=" + java.net.URLEncoder.encode(piece, java.nio.charset.StandardCharsets.UTF_8).replace("+", "%20"))
                    .andReturn().getResponse().getContentAsString();
            assertThat(body).as("search for '%s' (the number is %s)", piece, n).doesNotContain("Hidden Number");
        }
        for (String found : new String[] {last4, last4.substring(1), last4.substring(3)}) {
            String body = list(committee, "?search=" + java.net.URLEncoder.encode(found, java.nio.charset.StandardCharsets.UTF_8).replace("+", "%20"))
                    .andReturn().getResponse().getContentAsString();
            assertThat(body).as("search for '%s' (the number is %s)", found, n).contains("Hidden Number");
        }
        // SEC-26: a complete number in any form finds nobody by number (it would confirm a guess of the hidden digits)
        for (String full : new String[] {n, "+91 " + n.substring(0, 5) + " " + n.substring(5), "91" + n, "0" + n}) {
            String body = list(committee, "?search=" + java.net.URLEncoder.encode(full, java.nio.charset.StandardCharsets.UTF_8).replace("+", "%20"))
                    .andReturn().getResponse().getContentAsString();
            assertThat(body).as("search for '%s' (the number is %s)", full, n).doesNotContain("Hidden Number");
        }
        // the answer never contains the number, for a viewer without the right
        list(committee, "?search=" + last4).andExpect(jsonPath("$.items[?(@.name=='Hidden Number')].mobile").doesNotExist())
                .andExpect(jsonPath("$.items[?(@.name=='Hidden Number')].maskedMobile").value(number.masked()));
    }

    @Test
    void withTheRightToSeeNumbersAnyPartOfTheNumberFindsAPerson() throws Exception {
        LoggedIn treasurer = login.active(Set.of(Role.TREASURER));
        String n = TestLogin.randomMobile().e164().substring(3);
        login.member(treasurer.society(), MobileNumber.of(n), "Visible Number", Set.of(Role.OWNER), MemberStatus.ACTIVE);
        for (String piece : new String[] {n.substring(2, 7), n, "+91 " + n.substring(0, 5) + " " + n.substring(5), "91" + n, n.substring(1, 5)}) {
            list(treasurer, "?search=" + java.net.URLEncoder.encode(piece, java.nio.charset.StandardCharsets.UTF_8).replace("+", "%20"))
                    .andExpect(jsonPath("$.items[?(@.name=='Visible Number')]").exists());
        }
        list(treasurer, "?search=%25").andExpect(jsonPath("$.totalItems").value(0)); // % is text, not "everything"
    }

    /**
     * BUG-4 (Minor): an admin who types the number the way the login accepts it (leading 0) finds nobody, although the
     * committee member (without the right) does; and "91" (the country code) finds every person. Written for the fixed
     * behaviour; fixed in F-003 T-3 (the @Disabled was removed).
     */
    @Test
    void anAdminFindsAPersonByTheNumberInEveryFormOfAC13AndTheCountryCodeIsNotSearched() throws Exception {
        LoggedIn admin = login.active(Set.of(Role.SOCIETY_ADMIN));
        // numbers without "91" inside the ten digits: only the country code could match "91" (the admin's own number is random)
        String n = numberWithout("91");
        String other = numberWithout("91");
        login.member(admin.society(), MobileNumber.of(n), "Findable Person", Set.of(Role.OWNER), MemberStatus.ACTIVE);
        login.member(admin.society(), MobileNumber.of(other), "Other Person", Set.of(Role.OWNER), MemberStatus.ACTIVE);
        for (String form : new String[] {n, "0" + n, "91" + n, "+91 " + n, "+91 " + n.substring(0, 5) + " " + n.substring(5), n.substring(2, 7)}) {
            String body = list(admin, "?search=" + java.net.URLEncoder.encode(form, java.nio.charset.StandardCharsets.UTF_8).replace("+", "%20"))
                    .andReturn().getResponse().getContentAsString();
            assertThat(body).as("search for '%s'", form).contains("Findable Person");
        }
        String body = list(admin, "?search=91").andReturn().getResponse().getContentAsString();
        assertThat(body).as("'91' is the country code and is not searched").doesNotContain("Findable Person").doesNotContain("Other Person");
    }

    private static String numberWithout(String piece) {
        String n;
        do {
            n = TestLogin.randomMobile().e164().substring(3);
        } while (n.contains(piece));
        return n;
    }

    // ---- two admins and the last admin (AC-6.5) ----

    @Test
    void twoAdminsWhoDeactivateEachOtherAtTheSameMomentAlwaysLeaveExactlyOneActiveAdminInFiveRounds() throws Exception {
        for (int round = 0; round < 5; round++) {
            LoggedIn a1 = login.active(Set.of(Role.SOCIETY_ADMIN));
            LoggedIn a2 = login.active(a1.society(), Set.of(Role.SOCIETY_ADMIN));
            CountDownLatch go = new CountDownLatch(1);
            ExecutorService pool = Executors.newFixedThreadPool(2);
            try {
                Future<Integer> f1 = pool.submit(() -> {
                    go.await();
                    return postJson(a1, "/" + a2.member().getId() + "/deactivate", "{\"version\":" + version(a2.member().getId()) + "}").andReturn().getResponse().getStatus();
                });
                Future<Integer> f2 = pool.submit(() -> {
                    go.await();
                    return postJson(a2, "/" + a1.member().getId() + "/deactivate", "{\"version\":" + version(a1.member().getId()) + "}").andReturn().getResponse().getStatus();
                });
                go.countDown();
                List<Integer> codes = List.of(f1.get(), f2.get());
                assertThat(codes.stream().filter(c -> c == 200).count()).as("round %s: %s", round, codes).isEqualTo(1);
            } finally {
                pool.shutdownNow();
            }
            assertThat(activeAdmins(a1.society().getId())).isEqualTo(1);
        }
    }

    @Test
    void twoAdminsWhoTakeTheAdminRoleFromEachOtherAtTheSameMomentLeaveExactlyOneAdmin() throws Exception {
        LoggedIn a1 = login.active(Set.of(Role.SOCIETY_ADMIN));
        LoggedIn a2 = login.active(a1.society(), Set.of(Role.SOCIETY_ADMIN));
        CountDownLatch go = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            Future<Integer> f1 = pool.submit(() -> {
                go.await();
                return putJson(a1, "/" + a2.member().getId(), "{\"name\":\"Admin Two\",\"roles\":[\"TREASURER\"],\"version\":" + version(a2.member().getId()) + "}")
                        .andReturn().getResponse().getStatus();
            });
            Future<Integer> f2 = pool.submit(() -> {
                go.await();
                return putJson(a2, "/" + a1.member().getId(), "{\"name\":\"Admin One\",\"roles\":[\"TREASURER\"],\"version\":" + version(a1.member().getId()) + "}")
                        .andReturn().getResponse().getStatus();
            });
            go.countDown();
            List<Integer> codes = List.of(f1.get(), f2.get());
            assertThat(codes.stream().filter(c -> c == 200).count()).as("%s", codes).isEqualTo(1);
        } finally {
            pool.shutdownNow();
        }
        assertThat(activeAdmins(a1.society().getId())).isEqualTo(1);
    }

    @Test
    void theOnlyActiveAdminCannotLoseHisAccessThroughAnyEntryPointEvenWithAnotherAdminStillInvited() throws Exception {
        LoggedIn admin = login.active(Set.of(Role.SOCIETY_ADMIN));
        Member invitedAdmin = login.member(admin.society(), TestLogin.randomMobile(), "Invited Admin", Set.of(Role.SOCIETY_ADMIN), MemberStatus.INVITED);
        UUID me = admin.member().getId();
        postJson(admin, "/" + me + "/deactivate", "{\"version\":" + version(me) + "}").andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("OWN_ACCESS"));
        putJson(admin, "/" + me, "{\"name\":\"Test Person\",\"roles\":[\"TREASURER\"],\"version\":" + version(me) + "}").andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("OWN_ACCESS"));
        putJson(admin, "/" + me + "/mobile", "{\"mobile\":\"9123456781\",\"version\":" + version(me) + "}").andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("OWN_ACCESS"));
        postJson(admin, "/" + me + "/invite/cancel", "{\"version\":" + version(me) + "}").andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("INVALID_STATE"));
        // an invited admin does not count as an active admin, and cannot be deactivated
        postJson(admin, "/" + invitedAdmin.getId() + "/deactivate", "{\"version\":" + version(invitedAdmin.getId()) + "}").andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("INVALID_STATE"));
        assertThat(activeAdmins(admin.society().getId())).isEqualTo(1);
    }

    // ---- numbers that become free, ids of the wrong kind ----

    @Test
    void theNumberOfACancelledInviteCanBeGivenToAnotherPersonAndInvitedAgain() throws Exception {
        LoggedIn admin = login.active(Set.of(Role.SOCIETY_ADMIN));
        MobileNumber freed = TestLogin.randomMobile();
        Member invited = login.member(admin.society(), freed, "Cancelled Soon", Set.of(Role.TENANT), MemberStatus.INVITED);
        Member other = login.member(admin.society(), TestLogin.randomMobile(), "Needs A Number", Set.of(Role.OWNER), MemberStatus.ACTIVE);
        postJson(admin, "/" + invited.getId() + "/invite/cancel", "{\"version\":" + version(invited.getId()) + "}").andExpect(status().isNoContent());
        putJson(admin, "/" + other.getId() + "/mobile", "{\"mobile\":\"" + freed.e164().substring(3) + "\",\"version\":" + version(other.getId()) + "}").andExpect(status().isOk())
                .andExpect(jsonPath("$.mobile").value(freed.e164()));
        // and the old number of that person is free again too
        postJson(admin, "", "{\"name\":\"Takes The Old One\"," + TestPeople.emailField() + "\"mobile\":\"" + other.getPerson().getMobile().e164().substring(3) + "\",\"roles\":[\"TREASURER\"]}")
                .andExpect(status().isCreated());
    }

    @Test
    void thePersonIdIsNotAMemberIdAndAnUnknownOrMalformedIdIsNeverAnAnswerWithData() throws Exception {
        LoggedIn admin = login.active(Set.of(Role.SOCIETY_ADMIN));
        Member m = login.member(admin.society(), TestLogin.randomMobile(), "Some Owner", Set.of(Role.OWNER), MemberStatus.ACTIVE);
        mvc.perform(get("/api/v1/people/" + m.getPersonId()).header("Authorization", admin.bearer())).andExpect(status().isNotFound());
        mvc.perform(get("/api/v1/people/" + UUID.randomUUID()).header("Authorization", admin.bearer())).andExpect(status().isNotFound());
        mvc.perform(get("/api/v1/people/not-an-id").header("Authorization", admin.bearer())).andExpect(status().isBadRequest());
    }

    @Test
    void aResidentGets403OnEveryPeopleEndpointForAWellFormedRequestAndNothingIsLookedUp() throws Exception {
        LoggedIn owner = login.active(Set.of(Role.OWNER));
        UUID unknown = UUID.randomUUID();
        mvc.perform(get("/api/v1/people/" + unknown).header("Authorization", owner.bearer())).andExpect(status().isForbidden());
        postJson(owner, "", "{\"name\":\"Valid Name\",\"email\":\"t9123456700@example.in\",\"mobile\":\"9123456700\",\"roles\":[\"TREASURER\"]}").andExpect(status().isForbidden());
        postJson(owner, "/" + unknown + "/deactivate", "{\"version\":1}").andExpect(status().isForbidden());
        putJson(owner, "/" + unknown, "{\"name\":\"Valid Name\",\"roles\":[\"TREASURER\"],\"version\":1}").andExpect(status().isForbidden());
        list(owner, "?role=BOGUS").andExpect(status().isForbidden());
    }

    /**
     * BUG-5 (Minor): a logged-in person without the right gets 400 with the field rules for a bad body, a bad page size or
     * a bad id, because the request is checked before the permission. AC-3.1 says every other answer is 403. Written for the
     * fixed behaviour, switched off until the developer fixes it; remove @Disabled then.
     */
    @Test
    @Disabled("BUG-5: validation (400) is answered before the permission check (403)")
    void aResidentGets403EvenForABadBodyABadPageSizeOrABadId() throws Exception {
        LoggedIn owner = login.active(Set.of(Role.OWNER));
        UUID unknown = UUID.randomUUID();
        postJson(owner, "", "{}").andExpect(status().isForbidden());
        putJson(owner, "/" + unknown, "{}").andExpect(status().isForbidden());
        postJson(owner, "/" + unknown + "/deactivate", "{}").andExpect(status().isForbidden());
        list(owner, "?size=999").andExpect(status().isForbidden());
        mvc.perform(get("/api/v1/people/not-an-id").header("Authorization", owner.bearer())).andExpect(status().isForbidden());
    }
}
