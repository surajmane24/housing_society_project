package com.hsp.people;

import com.hsp.common.testsupport.OwnerJdbc;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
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
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;

/** T-14: AC-5.1 to 5.5, 5.7, 5.8, 6.2 to 6.7, 3.5, BR-10 to BR-13 for the admin functions of /people. */
class PeopleWriteIT extends AbstractIntegrationTest {

    @Autowired MockMvc mvc;
    @Autowired TestLogin login;
    JdbcTemplate jdbc = OwnerJdbc.template();

    private ResultActions send(org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder b, LoggedIn in, String body) throws Exception {
        return mvc.perform(b.header("Authorization", in.bearer()).contentType(MediaType.APPLICATION_JSON).content(body));
    }

    private ResultActions invite(LoggedIn in, String name, String mobile, String roles) throws Exception {
        return send(post("/api/v1/people"), in, "{\"name\":\"" + name + "\"," + TestPeople.emailField(mobile) + "\"mobile\":\"" + mobile + "\",\"roles\":" + roles + "}");
    }

    private ResultActions action(LoggedIn in, UUID id, String path, long version) throws Exception {
        return send(post("/api/v1/people/" + id + path), in, "{\"version\":" + version + "}");
    }

    private LoggedIn admin() {
        return login.active(Set.of(Role.SOCIETY_ADMIN));
    }

    private long version(UUID memberId) {
        return jdbc.queryForObject("select version from society_member where id = ?", Long.class, memberId);
    }

    private int audit(String action, UUID target) {
        return jdbc.queryForObject("select count(*) from audit_log where action = ? and target_id = ?", Integer.class, action, target);
    }

    // ---- invite ----

    @Test
    void anAdminInvitesAPersonWhoShowsInTheListAsInvitedWithTheInviterAndTheDate() throws Exception {
        LoggedIn admin = admin();
        String mobile = TestLogin.randomMobile().e164();
        MvcResult created = invite(admin, "  Kavita Rao  ", mobile.substring(3), "[\"TREASURER\",\"COMMITTEE_MEMBER\"]")
                .andExpect(status().isCreated()).andExpect(header().string("Location", org.hamcrest.Matchers.startsWith("/api/v1/people/")))
                .andExpect(jsonPath("$.name").value("Kavita Rao")).andExpect(jsonPath("$.status").value("INVITED"))
                .andExpect(jsonPath("$.flatLabels.length()").value(0)).andExpect(jsonPath("$.mobile").value(mobile))
                .andExpect(jsonPath("$.invitedByName").value("Test Person")).andExpect(jsonPath("$.inviteValidUntil").isNotEmpty())
                .andReturn();
        String id = com.jayway.jsonpath.JsonPath.read(created.getResponse().getContentAsString(), "$.id");
        mvc.perform(get("/api/v1/people").param("status", "INVITED").header("Authorization", admin.bearer()))
                .andExpect(jsonPath("$.items[0].id").value(id)).andExpect(jsonPath("$.items[0].invitedByName").value("Test Person"))
                .andExpect(jsonPath("$.items[0].invitedAt").isNotEmpty());
        assertThat(jdbc.queryForObject("select invited_by = ? from society_member where id = ?::uuid", Boolean.class, admin.person().getId(), id)).isTrue();
        assertThat(jdbc.queryForObject("select count(*) from audit_log where action = 'INVITE' and target_id = ?::uuid and actor = ?", Integer.class,
                id, admin.person().getId().toString())).isEqualTo(1);
        assertThat(jdbc.queryForObject("select count(*) from audit_log where target_id = ?::uuid and (detail - 'emailHash')::text like '%9%'", Integer.class, id))
                .as("no number in the audit row; F-025 AC-14.6 adds the keyed hash of the address, which has digits").isEqualTo(0);
    }

    /** F-003 AC-10.6: residents get their roles from flat links; the people invite takes committee roles only. */
    @Test
    void aResidentRoleCannotBeInvitedHereAndCommitteeRolesNeedNoFlat() throws Exception {
        LoggedIn admin = admin();
        for (String role : List.of("TENANT", "OWNER", "FAMILY_MEMBER")) {
            invite(admin, "Resident Role", TestLogin.randomMobile().e164(), "[\"" + role + "\"]").andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.fieldErrors[0].field").value("roles")).andExpect(jsonPath("$.fieldErrors[0].messageKey").value("validation.residentRoleViaFlat"));
        }
        invite(admin, "Mixed Roles", TestLogin.randomMobile().e164(), "[\"TREASURER\",\"OWNER\"]").andExpect(status().isBadRequest());
        invite(admin, "Committee Only", TestLogin.randomMobile().e164(), "[\"COMMITTEE_MEMBER\"]").andExpect(status().isCreated())
                .andExpect(jsonPath("$.flatLabels.length()").value(0)).andExpect(jsonPath("$.legacyFlatLabel").doesNotExist());
        assertThat(jdbc.queryForObject("select count(*) from society_member where society_id = ? and 'OWNER' = any(roles)", Integer.class, admin.society().getId())).isZero();
    }

    @Test
    void onlyTheSixRolesExistAndAtLeastOneIsNeeded() throws Exception {
        LoggedIn admin = admin();
        invite(admin, "Super", TestLogin.randomMobile().e164(), "[\"SUPER_ADMIN\"]").andExpect(status().isBadRequest());
        invite(admin, "Guard", TestLogin.randomMobile().e164(), "[\"SECURITY_GUARD\"]").andExpect(status().isBadRequest());
        invite(admin, "Nothing", TestLogin.randomMobile().e164(), "[]").andExpect(status().isBadRequest());
        invite(admin, "Short", TestLogin.randomMobile().e164(), "[\"TREASURER\"]").andExpect(status().isCreated());
        invite(admin, "A", TestLogin.randomMobile().e164(), "[\"TREASURER\"]").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors[0].field").value("name"));
        invite(admin, "Bad Number", "12345", "[\"TREASURER\"]").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors[0].field").value("mobile"));
    }

    @Test
    void aNumberOfMySocietyIsRefusedWithTheNameAndTheIdOfTheExistingEntry() throws Exception {
        LoggedIn admin = admin();
        Member existing = login.member(admin.society(), MobileNumber.of("9123456789"), "Existing Eva", Set.of(Role.OWNER), MemberStatus.DEACTIVATED);
        invite(admin, "Someone", "+91 91234 56789", "[\"TREASURER\"]").andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("MOBILE_IN_USE")).andExpect(jsonPath("$.detail").value(org.hamcrest.Matchers.containsString("Existing Eva")))
                .andExpect(jsonPath("$.existingPersonId").value(existing.getId().toString())).andExpect(jsonPath("$.existingName").value("Existing Eva"));
    }

    @Test
    void aNumberOfAnotherSocietyIsRefusedNeutrally() throws Exception {
        LoggedIn admin = admin();
        LoggedIn other = admin();
        invite(admin, "Someone", other.person().getMobile().e164(), "[\"TREASURER\"]").andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("MOBILE_NOT_AVAILABLE"))
                .andExpect(jsonPath("$.detail").value(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("Test Person"))))
                .andExpect(jsonPath("$.existingPersonId").doesNotExist());
    }

    // ---- edit ----

    @Test
    void rolesChangeAndTakeEffectWithTheNextRequestOfThePerson() throws Exception {
        LoggedIn admin = admin();
        LoggedIn eva = login.active(admin.society(), Set.of(Role.OWNER));
        mvc.perform(get("/api/v1/people").header("Authorization", eva.bearer())).andExpect(status().isForbidden());
        send(put("/api/v1/people/" + eva.member().getId()), admin, "{\"name\":\"Eva Menon\",\"roles\":[\"COMMITTEE_MEMBER\"],\"version\":"
                + version(eva.member().getId()) + "}").andExpect(status().isOk())
                .andExpect(jsonPath("$.roles[0]").value("COMMITTEE_MEMBER")).andExpect(jsonPath("$.roles[1]").value("OWNER"))
                .andExpect(jsonPath("$.name").value("Eva Menon"));
        // same token, no new login (AC-3.5)
        mvc.perform(get("/api/v1/people").header("Authorization", eva.bearer())).andExpect(status().isOk());
        assertThat(audit("ROLES_CHANGED", eva.member().getId())).isEqualTo(1);
        assertThat(audit("PERSON_CHANGED", eva.member().getId())).as("one row for the name").isEqualTo(1);
    }

    @Test
    void aChangeOfTheNameAloneRaisesTheVersionAndTheSecondSaveWithTheOldVersionIsRefused() throws Exception {
        LoggedIn admin = admin();
        LoggedIn eva = login.active(admin.society(), Set.of(Role.OWNER));
        long v = version(eva.member().getId());
        String body = "{\"name\":\"Only Name Changed\",\"roles\":[],\"version\":" + v + "}";
        MvcResult first = send(put("/api/v1/people/" + eva.member().getId()), admin, body).andExpect(status().isOk()).andReturn();
        long returned = ((Number) com.jayway.jsonpath.JsonPath.read(first.getResponse().getContentAsString(), "$.version")).longValue();
        assertThat(returned).isGreaterThan(v).isEqualTo(version(eva.member().getId()));
        send(put("/api/v1/people/" + eva.member().getId()), admin, body).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("CONCURRENT_MODIFICATION"));
        send(put("/api/v1/people/" + eva.member().getId()), admin, body.replace("\"version\":" + v, "\"version\":" + returned)).andExpect(status().isOk());
        send(put("/api/v1/people/" + eva.member().getId()), admin, body.replace(",\"version\":" + v, "")).andExpect(status().isBadRequest());
    }

    @Test
    void anAdminCannotChangeHisOwnRolesButMayChangeHisName() throws Exception {
        LoggedIn a1 = admin();
        LoggedIn a2 = login.active(a1.society(), Set.of(Role.SOCIETY_ADMIN));
        long v = version(a1.member().getId());
        send(put("/api/v1/people/" + a1.member().getId()), a1, "{\"name\":\"Test Person\",\"roles\":[\"TREASURER\"],\"version\":" + v + "}")
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("OWN_ACCESS"));
        send(put("/api/v1/people/" + a1.member().getId()), a1, "{\"name\":\"Test Person\",\"roles\":[\"SOCIETY_ADMIN\"],\"version\":" + v + "}")
                .andExpect(status().isOk()).andExpect(jsonPath("$.self").value(true));
        // another admin may take the admin role away, because one admin remains
        send(put("/api/v1/people/" + a2.member().getId()), a1, "{\"name\":\"Test Person\",\"roles\":[\"TREASURER\"],\"version\":" + version(a2.member().getId()) + "}")
                .andExpect(status().isOk());
    }

    @Test
    void aPersonOfAnotherSocietyCannotBeChangedNotEvenWithAKnownId() throws Exception {
        LoggedIn a = admin();
        LoggedIn b = admin();
        long v = version(b.member().getId());
        String id = b.member().getId().toString();
        send(put("/api/v1/people/" + id), a, "{\"name\":\"Hacked\",\"roles\":[\"TREASURER\"],\"version\":" + v + "}").andExpect(status().isNotFound());
        send(put("/api/v1/people/" + id + "/mobile"), a, "{\"mobile\":\"" + TestLogin.randomMobile().e164() + "\",\"version\":" + v + "}").andExpect(status().isNotFound());
        action(a, b.member().getId(), "/deactivate", v).andExpect(status().isNotFound());
        action(a, b.member().getId(), "/reactivate", v).andExpect(status().isNotFound());
        action(a, b.member().getId(), "/invite/renew", v).andExpect(status().isNotFound());
        action(a, b.member().getId(), "/invite/cancel", v).andExpect(status().isNotFound());
        assertThat(jdbc.queryForObject("select status from society_member where id = ?::uuid", String.class, id)).isEqualTo("ACTIVE");
    }

    // ---- deactivate and reactivate ----

    @Test
    void aDeactivatedPersonIsRefusedAtOnceOnEveryDeviceAndCanComeBack() throws Exception {
        LoggedIn admin = admin();
        LoggedIn eva = login.active(admin.society(), Set.of(Role.COMMITTEE_MEMBER));
        LoggedIn evaPhone = login.login(eva.member(), "MOBILE");
        mvc.perform(get("/api/v1/people").header("Authorization", eva.bearer())).andExpect(status().isOk());
        action(admin, eva.member().getId(), "/deactivate", version(eva.member().getId())).andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("DEACTIVATED"));
        mvc.perform(get("/api/v1/people").header("Authorization", eva.bearer())).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/v1/people").header("Authorization", evaPhone.bearer())).andExpect(status().isUnauthorized());
        assertThat(jdbc.queryForObject("select count(*) from login_session where person_id = ? and ended_at is null", Integer.class, eva.person().getId())).isZero();
        assertThat(audit("DEACTIVATED", eva.member().getId())).isEqualTo(1);
        action(admin, eva.member().getId(), "/deactivate", version(eva.member().getId())).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("INVALID_STATE"));
        jdbc.update("update society_member set activated_at = now() where id = ?", eva.member().getId());
        action(admin, eva.member().getId(), "/reactivate", version(eva.member().getId())).andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ACTIVE")).andExpect(jsonPath("$.roles[0]").value("COMMITTEE_MEMBER"));
        assertThat(audit("REACTIVATED", eva.member().getId())).isEqualTo(1);
        action(admin, eva.member().getId(), "/reactivate", version(eva.member().getId())).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("INVALID_STATE"));
    }

    /** F-003 BR-11, AC-10.4: a person whose last link ended has no role; he cannot be reactivated without a flat; one who never logged in is invited again. */
    @Test
    void aPersonWithoutAnyRoleCannotBeReactivatedAndOneWhoNeverLoggedInIsInvitedAgain() throws Exception {
        LoggedIn admin = admin();
        Member gone = login.member(admin.society(), Set.of(Role.OWNER), MemberStatus.DEACTIVATED);
        jdbc.update("update society_member set roles = '{}', roles_follow_links = true where id = ?", gone.getId());
        action(admin, gone.getId(), "/reactivate", version(gone.getId())).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("INVALID_STATE"));
        Member never = login.member(admin.society(), Set.of(Role.TREASURER), MemberStatus.DEACTIVATED);
        action(admin, never.getId(), "/reactivate", version(never.getId())).andExpect(status().isOk()).andExpect(jsonPath("$.status").value("INVITED"))
                .andExpect(jsonPath("$.inviteValidUntil").isNotEmpty());
    }

    @Test
    void anAdminCannotDeactivateHimselfAndStateChangesNeedTheCurrentVersion() throws Exception {
        LoggedIn admin = admin();
        action(admin, admin.member().getId(), "/deactivate", version(admin.member().getId())).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("OWN_ACCESS"));
        LoggedIn eva = login.active(admin.society(), Set.of(Role.OWNER));
        action(admin, eva.member().getId(), "/deactivate", version(eva.member().getId()) + 3).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("CONCURRENT_MODIFICATION"));
        send(post("/api/v1/people/" + eva.member().getId() + "/deactivate"), admin, "{}").andExpect(status().isBadRequest());
        assertThat(jdbc.queryForObject("select status from society_member where id = ?", String.class, eva.member().getId())).isEqualTo("ACTIVE");
    }

    @Test
    void twoAdminsWhoDeactivateEachOtherAtTheSameMomentLeaveOneActiveAdmin() throws Exception {
        LoggedIn a1 = admin();
        LoggedIn a2 = login.active(a1.society(), Set.of(Role.SOCIETY_ADMIN));
        CountDownLatch go = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            Future<Integer> f1 = pool.submit(() -> {
                go.await();
                return action(a1, a2.member().getId(), "/deactivate", version(a2.member().getId())).andReturn().getResponse().getStatus();
            });
            Future<Integer> f2 = pool.submit(() -> {
                go.await();
                return action(a2, a1.member().getId(), "/deactivate", version(a1.member().getId())).andReturn().getResponse().getStatus();
            });
            go.countDown();
            List<Integer> codes = List.of(f1.get(), f2.get());
            assertThat(codes).as("one succeeds, the other is refused: %s", codes).containsAnyOf(200);
            assertThat(codes.stream().filter(c -> c == 200).count()).isEqualTo(1);
            assertThat(codes.stream().filter(c -> c == 401 || c == 403).count()).isEqualTo(1);
        } finally {
            pool.shutdownNow();
        }
        assertThat(jdbc.queryForObject("select count(*) from society_member where society_id = ? and status = 'ACTIVE' and 'SOCIETY_ADMIN' = any(roles)",
                Integer.class, a1.society().getId())).isEqualTo(1);
    }

    // ---- invites ----

    @Test
    void anExpiredInviteIsRenewedForAnotherPeriodAndShowsAsInvitedAgain() throws Exception {
        LoggedIn admin = admin();
        Member invited = login.member(admin.society(), TestLogin.randomMobile(), "Late Larry", Set.of(Role.OWNER), MemberStatus.INVITED);
        jdbc.update("update society_member set invite_expires_at = now() - interval '2 days' where id = ?", invited.getId());
        mvc.perform(get("/api/v1/people/" + invited.getId()).header("Authorization", admin.bearer())).andExpect(jsonPath("$.status").value("INVITE_EXPIRED"));
        action(admin, invited.getId(), "/invite/renew", version(invited.getId())).andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("INVITED")).andExpect(jsonPath("$.inviteValidUntil").isNotEmpty());
        assertThat(jdbc.queryForObject("select invite_expires_at > now() + interval '29 days' from society_member where id = ?", Boolean.class, invited.getId())).isTrue();
        assertThat(audit("INVITE_RENEWED", invited.getId())).isEqualTo(1);
        LoggedIn active = login.active(admin.society(), Set.of(Role.OWNER));
        action(admin, active.member().getId(), "/invite/renew", version(active.member().getId())).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("INVALID_STATE"));
    }

    @Test
    void aCancelledInviteIsGoneAndTheNumberCanBeInvitedAgain() throws Exception {
        LoggedIn admin = admin();
        String mobile = TestLogin.randomMobile().e164();
        MvcResult created = invite(admin, "Cancel Me", mobile, "[\"TREASURER\"]").andExpect(status().isCreated()).andReturn();
        String id = com.jayway.jsonpath.JsonPath.read(created.getResponse().getContentAsString(), "$.id");
        long v = ((Number) com.jayway.jsonpath.JsonPath.read(created.getResponse().getContentAsString(), "$.version")).longValue();
        action(admin, UUID.fromString(id), "/invite/cancel", v).andExpect(status().isNoContent());
        mvc.perform(get("/api/v1/people/" + id).header("Authorization", admin.bearer())).andExpect(status().isNotFound());
        mvc.perform(get("/api/v1/people").param("search", "Cancel Me").header("Authorization", admin.bearer())).andExpect(jsonPath("$.totalItems").value(0));
        assertThat(audit("INVITE_CANCELLED", UUID.fromString(id))).isEqualTo(1);
        invite(admin, "Cancel Me Again", mobile, "[\"TREASURER\"]").andExpect(status().isCreated());
        LoggedIn active = login.active(admin.society(), Set.of(Role.OWNER));
        action(admin, active.member().getId(), "/invite/cancel", version(active.member().getId())).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("INVALID_STATE"));
    }

    // ---- change number ----

    @Test
    void aNewNumberEndsTheSessionsAndTheOldNumberIsNoLongerThePersons() throws Exception {
        LoggedIn admin = admin();
        LoggedIn eva = login.active(admin.society(), Set.of(Role.OWNER));
        String newNumber = TestLogin.randomMobile().e164();
        send(put("/api/v1/people/" + eva.member().getId() + "/mobile"), admin, "{\"mobile\":\"" + newNumber + "\",\"version\":" + version(eva.member().getId()) + "}")
                .andExpect(status().isOk()).andExpect(jsonPath("$.mobile").value(newNumber));
        mvc.perform(get("/api/v1/me").header("Authorization", eva.bearer())).andExpect(status().isUnauthorized());
        assertThat(jdbc.queryForObject("select mobile from person where id = ?", String.class, eva.person().getId())).isEqualTo(newNumber);
        assertThat(jdbc.queryForObject("select count(*) from audit_log where action = 'MOBILE_CHANGED' and target_id = ? and society_id = ?", Integer.class,
                eva.person().getId(), admin.society().getId())).isEqualTo(1);
    }

    @Test
    void aNumberChangeIsRefusedForYourselfForTheSameNumberAndForANumberInUse() throws Exception {
        LoggedIn admin = admin();
        LoggedIn eva = login.active(admin.society(), Set.of(Role.OWNER));
        LoggedIn stranger = admin();
        send(put("/api/v1/people/" + admin.member().getId() + "/mobile"), admin, "{\"mobile\":\"" + TestLogin.randomMobile().e164() + "\",\"version\":"
                + version(admin.member().getId()) + "}").andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("OWN_ACCESS"));
        long v = version(eva.member().getId());
        send(put("/api/v1/people/" + eva.member().getId() + "/mobile"), admin, "{\"mobile\":\"" + eva.person().getMobile().e164() + "\",\"version\":" + v + "}")
                .andExpect(status().isBadRequest());
        send(put("/api/v1/people/" + eva.member().getId() + "/mobile"), admin, "{\"mobile\":\"" + admin.person().getMobile().e164() + "\",\"version\":" + v + "}")
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("MOBILE_IN_USE"));
        send(put("/api/v1/people/" + eva.member().getId() + "/mobile"), admin, "{\"mobile\":\"" + stranger.person().getMobile().e164() + "\",\"version\":" + v + "}")
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("MOBILE_NOT_AVAILABLE"));
        assertThat(jdbc.queryForObject("select mobile from person where id = ?", String.class, eva.person().getId())).isEqualTo(eva.person().getMobile().e164());
    }
}
