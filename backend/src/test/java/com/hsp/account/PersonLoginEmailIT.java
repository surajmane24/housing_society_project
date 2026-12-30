package com.hsp.account;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.account.service.LoginEmailChangeService;
import com.hsp.common.error.HspException;
import com.hsp.common.security.Role;
import com.hsp.common.tenancy.SocietyContext;
import com.hsp.common.testsupport.TestLogin;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import com.hsp.common.testsupport.TestPeople;
import com.hsp.people.entity.Member;
import com.hsp.people.entity.MemberStatus;
import java.sql.Connection;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.http.MediaType;

/** F-025 US-9 and design 7.2 "a dishonest Society Admin": who may give somebody another address, and that it never happens unseen. */
@ExtendWith(OutputCaptureExtension.class)
class PersonLoginEmailIT extends AccountTestBase {

    @Autowired LoginEmailChangeService own;

    private LoggedIn admin() {
        return login.active(Set.of(Role.SOCIETY_ADMIN));
    }

    private List<Map<String, Object>> alerts(LoggedIn in) {
        return nts.inboxOf(in.member().getId()).stream().filter(i -> i.get("type").equals("COMMITTEE_LOGIN_CHANGED")).toList();
    }

    /** AC-9.3 to 9.5, 14.6: not confirmed, sessions and codes end, both mailboxes and the person are told, the record names the admin. */
    @Test
    void theNewAddressIsNotConfirmedAndEverythingOfThePersonEnds(CapturedOutput output) throws Exception {
        LoggedIn admin = admin();
        LoggedIn person = login.active(admin.society(), Set.of(Role.OWNER));
        LoggedIn phone = anotherSession(person, "MOBILE");
        owner.update("update person set email_confirmed_at = now() where id = ?", person.person().getId());
        String old = addressOf(person);
        String address = fresh("right");
        auth.requestCode(person.person().getMobile(), TestLogin.randomAddress()).andExpect(status().isAccepted());
        String loginCode = loginCodes.lastCodeTo(old).orElseThrow();
        upToTheNewCode(person, fresh("own")); // an open change of his own
        long version = version(person);

        adminSets(admin, person, address).andExpect(status().isOk()).andExpect(jsonPath("$.email").value(address)).andExpect(jsonPath("$.emailState").value("NOT_CONFIRMED"))
                .andExpect(jsonPath("$.version").value(version + 1));

        assertThat(storedAddress(person)).isEqualTo(address);
        assertThat(confirmed(person)).isFalse();
        me(person).andExpect(status().isUnauthorized());
        me(phone).andExpect(status().isUnauthorized());
        me(admin).andExpect(status().isOk());
        refused(auth.login(person.person().getMobile(), loginCode, "WEB"), 400, "OTP_NOT_VALID");
        assertThat(owner.queryForObject("select count(*) from email_confirmation where member_id = ? and used_at is null", Integer.class, person.member().getId())).isZero();
        assertThat(mailsTo(old, "LOGIN_EMAIL_CHANGED_OLD")).singleElement().satisfies(m -> assertThat(m.body()).contains(" by your Society Admin. If this was not you").doesNotContain(address));
        assertThat(mailsTo(address, "LOGIN_EMAIL_CHANGED_NEW")).singleElement().satisfies(m -> assertThat(m.body()).doesNotContain(old));
        nts.process(admin.society().getId());
        assertThat(nts.inboxOf(person.member().getId())).singleElement().satisfies(i -> assertThat(i.get("type")).isEqualTo("LOGIN_EMAIL_CHANGED"));
        assertThat(audits(person, "EMAIL_CHANGED")).singleElement().satisfies(a -> assertThat(a).containsEntry("actor", admin.person().getId().toString())
                .containsEntry("path", "ADMIN").containsEntry("confirmed", "false"));
        assertThat(audits(person, "EMAIL_CHANGED").getFirst().get("text").toString()).doesNotContain("@");
        assertThat(output.getAll()).doesNotContain(address).doesNotContain(old);
        // the next code goes to the new address; the login confirms it
        clock.advance(Duration.ofMinutes(2));
        auth.requestCode(person.person().getMobile(), TestLogin.randomAddress()).andExpect(status().isAccepted());
        auth.login(person.person().getMobile(), loginCodes.lastCodeTo(address).orElseThrow(), "WEB").andExpect(status().isOk());
        assertThat(confirmed(person)).isTrue();
    }

    /** AC-9.1: every other role 403, another society 404, nobody 401. */
    @Test
    void onlyASocietyAdminOfTheSameSociety() throws Exception {
        LoggedIn admin = admin();
        LoggedIn person = login.active(admin.society(), Set.of(Role.OWNER));
        String address = fresh("thief");
        for (Role role : Role.values()) {
            if (role != Role.SOCIETY_ADMIN) {
                LoggedIn other = login.active(admin.society(), Set.of(role));
                refused(adminSets(other, person, address), 403, "FORBIDDEN");
                refused(adminSets(other, other, address), 403, "FORBIDDEN");
            }
        }
        refused(adminSets(admin(), person, address), 404, "NOT_FOUND");
        refused(adminSets(admin, UUID.randomUUID(), address, 0), 404, "NOT_FOUND");
        mvc.perform(put("/api/v1/people/" + person.member().getId() + "/login-email").contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"" + address + "\",\"version\":0,\"confirmed\":true}")).andExpect(status().isUnauthorized());
        assertThat(storedAddress(person)).isEqualTo(addressOf(person));
        assertThat(email.calls()).isEmpty();
    }

    /** AC-9.7: not his own; there is no way round the code from his old mailbox. Also when he is the only Society Admin. */
    @Test
    void notHisOwn() throws Exception {
        LoggedIn admin = admin();
        adminSets(admin, admin, fresh("new")).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("OWN_ACCESS"))
                .andExpect(jsonPath("$.detail").value(org.hamcrest.Matchers.containsString("My profile")));
        assertThat(storedAddress(admin)).isEqualTo(addressOf(admin));
        assertThat(audits(admin, "EMAIL_CHANGE_REFUSED")).singleElement().satisfies(a -> assertThat(a).containsEntry("path", "ADMIN").containsEntry("reason", "OWN_ACCESS"));
        me(admin).andExpect(status().isOk());
        // the other ways an admin changes a person do not take an address
        mvc.perform(put("/api/v1/people/" + admin.member().getId()).header("Authorization", admin.bearer()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"Only Admin\",\"email\":\"" + fresh("new") + "\",\"roles\":[\"SOCIETY_ADMIN\"],\"version\":" + version(admin) + "}")).andExpect(status().isOk());
        assertThat(storedAddress(admin)).isEqualTo(addressOf(admin));
    }

    /** AC-9.3, 9.8, 9.9, 9.5: what the request must hold. */
    @Test
    void refusedRequestsChangeNothing() throws Exception {
        LoggedIn admin = admin();
        LoggedIn person = login.active(admin.society(), Set.of(Role.OWNER));
        long v = version(person);
        String url = "/api/v1/people/" + person.member().getId() + "/login-email";
        for (String confirmed : new String[] {"", ",\"confirmed\":null", ",\"confirmed\":false"}) {
            mvc.perform(put(url).header("Authorization", admin.bearer()).contentType(MediaType.APPLICATION_JSON)
                    .content("{\"email\":\"" + fresh("a") + "\",\"version\":" + v + confirmed + "}")).andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.fieldErrors[0].field").value("confirmed"));
        }
        for (String bad : new String[] {"", "   ", "no-address", "x@example.in, y@example.in", "a\\u202Eb@example.in", "<b>a@example.in</b>"}) {
            adminSets(admin, person.member().getId(), bad, v).andExpect(status().isBadRequest()).andExpect(jsonPath("$.fieldErrors[0].field").value("email"));
        }
        refused(adminSets(admin, person.member().getId(), fresh("b"), v - 1), 409, "CONCURRENT_MODIFICATION");
        refused(adminSets(admin, person, addressOf(person).toUpperCase()), 409, "EMAIL_UNCHANGED");
        LoggedIn treasurer = login.active(admin.society(), Set.of(Role.TREASURER));
        adminSets(admin, person, addressOf(treasurer)).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("EMAIL_COMMITTEE_SHARED"))
                .andExpect(jsonPath("$.fieldErrors[0].field").value("email"));
        assertThat(audits(person, "EMAIL_CHANGE_REFUSED")).singleElement().satisfies(a -> assertThat(a).containsEntry("reason", "EMAIL_COMMITTEE_SHARED"));
        assertThat(version(person)).isEqualTo(v);
        assertThat(email.calls()).isEmpty();
        me(person).andExpect(status().isOk());
    }

    /** AC-11.1: four people of the society at most, and an address of another society says nothing. */
    @Test
    void theSharingRulesHoldForTheAdminToo() throws Exception {
        LoggedIn admin = admin();
        String family = fresh("family");
        for (int i = 0; i < 4; i++) {
            adminSets(admin, login.active(admin.society(), Set.of(Role.TENANT)), family).andExpect(status().isOk());
        }
        LoggedIn fifth = login.active(admin.society(), Set.of(Role.TENANT));
        refused(adminSets(admin, fifth, family), 409, "EMAIL_SHARE_LIMIT");
        LoggedIn elsewhere = admin();
        adminSets(elsewhere, login.active(elsewhere.society(), Set.of(Role.TREASURER)), family).andExpect(status().isOk());
    }

    /** AC-9.4, 9.5: also for somebody who is invited or deactivated; both mailboxes are told, there is no inbox item. */
    @Test
    void anInvitedOrDeactivatedPersonIsToldByMail() throws Exception {
        LoggedIn admin = admin();
        for (MemberStatus status : List.of(MemberStatus.INVITED, MemberStatus.DEACTIVATED)) {
            Member m = login.member(admin.society(), Set.of(Role.OWNER), status);
            LoggedIn person = new LoggedIn(admin.society(), m.getPerson(), m, null, null);
            String address = fresh("new");
            adminSets(admin, person, address).andExpect(status().isOk());
            assertThat(mailsTo(addressOf(person), "LOGIN_EMAIL_CHANGED_OLD")).as(status.name()).hasSize(1);
            assertThat(mailsTo(address, "LOGIN_EMAIL_CHANGED_NEW")).hasSize(1);
        }
        LoggedIn without = login.active(admin.society(), Set.of(Role.OWNER));
        TestPeople.withoutAddress(owner, without.person().getId());
        int before = email.calls().size();
        adminSets(admin, without, fresh("first")).andExpect(status().isOk());
        assertThat(email.calls()).hasSize(before + 1);
        assertThat(audits(without, "EMAIL_SET")).hasSize(1);
    }

    /** AC-9.6: every other active Society Admin hears of a committee person, by name, without the address or the number; nobody hears of a resident. */
    @Test
    void theOtherSocietyAdminsAreToldAboutACommitteePerson() throws Exception {
        LoggedIn admin = admin();
        LoggedIn second = login.active(admin.society(), Set.of(Role.SOCIETY_ADMIN));
        LoggedIn third = login.active(admin.society(), Set.of(Role.SOCIETY_ADMIN, Role.OWNER));
        LoggedIn treasurer = login.active(admin.society(), Set.of(Role.TREASURER));
        LoggedIn resident = login.active(admin.society(), Set.of(Role.OWNER));
        owner.update("update person set name = 'Bina Admin' where id = ?", admin.person().getId());
        owner.update("update person set name = 'Tara Treasurer' where id = ?", treasurer.person().getId());
        adminSets(admin, resident, fresh("res")).andExpect(status().isOk());
        nts.process(admin.society().getId());
        for (LoggedIn a : List.of(admin, second, third, treasurer, resident)) {
            assertThat(alerts(a)).isEmpty();
        }
        adminSets(admin, treasurer, fresh("tara")).andExpect(status().isOk());
        nts.process(admin.society().getId());
        for (LoggedIn a : List.of(second, third)) {
            assertThat(alerts(a)).singleElement().satisfies(i -> assertThat(i.get("body")).isEqualTo("Bina Admin changed the login e-mail address of Tara Treasurer."));
        }
        assertThat(alerts(admin)).isEmpty();
        assertThat(alerts(treasurer)).isEmpty();
        // the mobile number: the same alert
        String number = TestLogin.randomMobile().e164();
        mvc.perform(put("/api/v1/people/" + treasurer.member().getId() + "/mobile").header("Authorization", second.bearer()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"mobile\":\"" + number + "\",\"version\":" + version(treasurer) + "}")).andExpect(status().isOk());
        nts.process(admin.society().getId());
        assertThat(alerts(admin)).singleElement().satisfies(i -> assertThat((String) i.get("body")).endsWith("changed the mobile number of Tara Treasurer.").doesNotContain(number.substring(3)));
        assertThat(alerts(third)).hasSize(2);
        assertThat(alerts(second)).hasSize(1);
        // an own change is not announced to the committee
        LoggedIn fourth = login.active(admin.society(), Set.of(Role.SOCIETY_ADMIN));
        String mine = fresh("mine");
        String code = upToTheNewCode(fourth, mine);
        finish(fourth, mine, code).andExpect(status().isOk());
        nts.process(admin.society().getId());
        assertThat(alerts(third)).hasSize(2);
    }

    /** AC-9.10, 12.7: the 51st action of an hour is refused, recorded once, and nothing of it is saved. */
    @Test
    void fiftyActionsInAnHour() throws Exception {
        LoggedIn admin = admin();
        LoggedIn person = login.active(admin.society(), Set.of(Role.OWNER));
        owner.update("insert into action_attempt (id, society_id, member_id, action, attempted_at) select gen_random_uuid(), ?, ?, 'PEOPLE_ADMIN', now() - interval '30 minutes' from generate_series(1, 49)",
                admin.society().getId(), admin.member().getId());
        String fiftieth = fresh("fifty");
        adminSets(admin, person, fiftieth).andExpect(status().isOk());
        for (int i = 0; i < 2; i++) {
            adminSets(admin, person, fresh("more")).andExpect(status().isTooManyRequests()).andExpect(jsonPath("$.limit").value("ADMIN_ACTIONS")).andExpect(jsonPath("$.retryAfterSeconds").isNumber())
                    .andExpect(header().exists("Retry-After"));
        }
        assertThat(storedAddress(person)).isEqualTo(fiftieth);
        assertThat(audits(admin, "ADMIN_LIMIT_REACHED")).hasSize(1);
        assertThat(mailsTo(fiftieth, "LOGIN_EMAIL_CHANGED_OLD")).isEmpty();
        LoggedIn other = login.active(admin.society(), Set.of(Role.SOCIETY_ADMIN));
        adminSets(other, person, fresh("other")).andExpect(status().isOk());
        clock.advance(Duration.ofMinutes(31));
        adminSets(sameSession(admin), person, fresh("later")).andExpect(status().isOk());
    }

    /** The right is asked again under the lock: a role that was taken away while the request waited counts. */
    @Test
    void anAdminWhoLosesHisRoleWhileHeWaitsIsRefused() throws Exception {
        LoggedIn admin = admin();
        LoggedIn person = login.active(admin.society(), Set.of(Role.OWNER));
        try (var pool = Executors.newSingleThreadExecutor(); Connection c = owner.getDataSource().getConnection()) {
            c.setAutoCommit(false);
            try (var s = c.prepareStatement("select id from society where id = ? for update")) {
                s.setObject(1, admin.society().getId());
                s.executeQuery();
            }
            Future<Integer> answer = pool.submit(() -> adminSets(admin, person, fresh("late")).andReturn().getResponse().getStatus());
            assertThatThrownBy(() -> answer.get(1500, TimeUnit.MILLISECONDS)).as("it waits for the society").isInstanceOf(java.util.concurrent.TimeoutException.class);
            try (var s = c.prepareStatement("update society_member set roles = array['TREASURER'] where id = ?")) {
                s.setObject(1, admin.member().getId());
                s.executeUpdate();
            }
            c.commit();
            assertThat(answer.get(20, TimeUnit.SECONDS)).isEqualTo(403);
        }
        assertThat(storedAddress(person)).isEqualTo(addressOf(person));
        assertThat(email.calls()).isEmpty();
    }

    /** AC-8.12 for every step: the address was changed by somebody else after the change began. */
    @Test
    void afterAChangeByAnotherTheOpenChangeIsRefusedAtEveryStep() throws Exception {
        LoggedIn admin = admin();
        LoggedIn me = login.active(admin.society(), Set.of(Role.OWNER));
        String address = fresh("mine");
        String code = upToTheNewCode(me, address);
        adminSets(admin, me, fresh("admin")).andExpect(status().isOk());
        Runnable[] steps = {() -> own.finish(user(me), address, code), () -> own.newAddress(user(me), address), () -> own.proveCurrent(user(me), code)};
        for (Runnable step : steps) {
            assertThatThrownBy(() -> SocietyContext.runAs(me.society().getId(), step)).isInstanceOfSatisfying(HspException.class,
                    e -> assertThat(e.code().name()).isEqualTo("CONCURRENT_MODIFICATION"));
        }
        assertThat(SocietyContext.runAs(me.society().getId(), () -> own.state(user(me)).step().name())).isEqualTo("NONE");
    }

    /** AC-9.2: who sees what is part of slice C ({@code EmailStateIT}); the answer of the change is the details an admin sees. */
    @Test
    void theAnswerShowsTheAddressToTheAdminOnly() throws Exception {
        LoggedIn admin = admin();
        LoggedIn person = login.active(admin.society(), Set.of(Role.OWNER));
        String address = fresh("seen");
        adminSets(admin, person, address).andExpect(status().isOk()).andExpect(jsonPath("$.email").value(address));
        LoggedIn treasurer = login.active(admin.society(), Set.of(Role.TREASURER));
        String body = mvc.perform(get("/api/v1/people/" + person.member().getId()).header("Authorization", treasurer.bearer())).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertThat(body).contains("NOT_CONFIRMED").doesNotContain(address);
    }
}
