package com.hsp.account;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.auth.service.HmacHasher;
import com.hsp.common.contact.MobileNumber;
import com.hsp.common.security.Role;
import com.hsp.common.testsupport.AuthApi.Device;
import com.hsp.common.testsupport.TestLogin;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import com.hsp.common.testsupport.TestPeople;
import com.hsp.people.entity.Member;
import com.hsp.people.entity.MemberStatus;
import com.jayway.jsonpath.JsonPath;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletResponse;

/**
 * F-025, written by the tester: what happens exactly at a limit, one step before it and one after it, at midnight in India, and to a change of an address
 * while something else about the person changes. A method {@code knownGap_...} records an open defect; there is none now.
 */
class LoginEmailTesterIT extends AccountTestBase {

    private static final ZoneId INDIA = ZoneId.of("Asia/Kolkata");

    @Autowired HmacHasher hasher;

    private LoggedIn person(Role... roles) {
        return login.active(Set.of(roles));
    }

    private int ask(MobileNumber mobile, String address, Device device) throws Exception {
        return auth.requestCode(mobile.e164(), address, device).andReturn().getResponse().getStatus();
    }

    private int ask(MobileNumber mobile) throws Exception {
        return ask(mobile, TestLogin.randomAddress(), Device.UNKNOWN);
    }

    /** A code request of somebody else, so long ago. */
    private void asked(MobileNumber m, String address, Duration ago) {
        Timestamp at = Timestamp.from(clock.instant().minus(ago));
        owner.update("insert into login_code (id, mobile_hash, address_hash, code_hash, deliverable, attempts, created_at, expires_at) values (?, ?, ?, ?, false, 0, ?, ?)",
                UUID.randomUUID(), hasher.mobileHash(m), hasher.hash("address:" + HmacHasher.addressKey(address)), hasher.hash("x" + UUID.randomUUID()), at, at);
    }

    /** Moves the last code request of the number into the past, so that the clock of the test does not decide on a second. */
    private void lastAsked(MobileNumber m, Duration ago) {
        owner.update("update login_code set created_at = ? where mobile_hash = ? and created_at = (select max(created_at) from login_code where mobile_hash = ?)",
                Timestamp.from(clock.instant().minus(ago)), hasher.mobileHash(m), hasher.mobileHash(m));
    }

    private void nowIs(LocalDate day, int hour, int minute, int second) {
        clock.reset();
        clock.advance(Duration.between(Instant.now(), day.atTime(hour, minute, second).atZone(INDIA).toInstant()));
    }

    // ---- limits: at, below and above

    /** AC-3.3: ten minutes, to the second. */
    @Test
    void aLoginCodeEndsAfterTenMinutesNotBeforeAndNotLater() throws Exception {
        LoggedIn me = person(Role.OWNER);
        MobileNumber mobile = me.person().getMobile();
        for (int second : new int[] {9 * 60 + 55, 10 * 60}) {
            assertThat(ask(mobile)).isEqualTo(202);
            String code = loginCodes.lastCodeTo(addressOf(me)).orElseThrow();
            clock.advance(Duration.ofSeconds(second));
            int status = auth.login(mobile, code, "WEB").andReturn().getResponse().getStatus();
            assertThat(status).as("after " + second + " seconds").isEqualTo(second < 600 ? 200 : 400);
        }
    }

    /** AC-12.1, 12.2: the pause of 60 seconds, 3 of one address and 5 of a number in an hour, and each window when it is over. */
    @Test
    void thePauseAndTheHourOfANumber() throws Exception {
        MobileNumber mobile = person(Role.OWNER).person().getMobile();
        String here = TestLogin.randomAddress();
        assertThat(ask(mobile, here, Device.UNKNOWN)).isEqualTo(202);
        lastAsked(mobile, Duration.ofSeconds(57));
        assertThat(ask(mobile, here, Device.UNKNOWN)).as("before the minute is over").isEqualTo(429);
        lastAsked(mobile, Duration.ofSeconds(60));
        assertThat(ask(mobile, here, Device.UNKNOWN)).as("after a minute").isEqualTo(202);
        lastAsked(mobile, Duration.ofSeconds(61));
        assertThat(ask(mobile, here, Device.UNKNOWN)).as("the third of this address").isEqualTo(202);
        lastAsked(mobile, Duration.ofSeconds(62));
        assertThat(ask(mobile, here, Device.UNKNOWN)).as("the fourth").isEqualTo(429);
        assertThat(ask(mobile)).as("the fourth of the number, another address").isEqualTo(202);
        lastAsked(mobile, Duration.ofSeconds(63));
        assertThat(ask(mobile)).as("the fifth of the number").isEqualTo(202);
        lastAsked(mobile, Duration.ofSeconds(64));
        assertThat(ask(mobile)).as("the sixth").isEqualTo(429);
        clock.advance(Duration.ofMinutes(59));
        assertThat(ask(mobile, here, Device.UNKNOWN)).as("an hour after the first ones").isEqualTo(202);
    }

    /** AC-12.1: the tenth of the day goes, the eleventh does not, and the day is 24 hours and not a date: midnight changes nothing. */
    @Test
    void theDayOfANumberIsNotADate() throws Exception {
        MobileNumber mobile = person(Role.OWNER).person().getMobile();
        nowIs(LocalDate.now(INDIA).plusDays(2), 23, 59, 50);
        for (int i = 0; i < 9; i++) {
            asked(mobile, TestLogin.randomAddress(), Duration.ofHours(20));
        }
        assertThat(ask(mobile)).as("the tenth").isEqualTo(202);
        clock.advance(Duration.ofSeconds(90)); // a new day in India
        auth.requestCode(mobile, TestLogin.randomAddress()).andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.retryAfterSeconds").value(org.hamcrest.Matchers.allOf(org.hamcrest.Matchers.greaterThan(14_000), org.hamcrest.Matchers.lessThanOrEqualTo(14_400))));
        clock.advance(Duration.ofHours(4));
        assertThat(ask(mobile)).as("24 hours after the first nine").isEqualTo(202);
    }

    /** AC-2.4, 2.8: at the daily limit of the login codes nobody gets one; the first second of the next day in India they go again (18:30 UTC the day before). */
    @Test
    void theMailsOfTheDayStartAgainAtMidnightInIndia() throws Exception {
        LoggedIn me = person(Role.OWNER);
        LoggedIn other = person(Role.OWNER);
        LocalDate day = LocalDate.now(INDIA).plusDays(40); // no other test counts on this day
        try {
            nowIs(day, 23, 59, 30);
            owner.update("insert into mail_daily_count (day, mail_class, scope_id, sent) values (?, 'LOGIN', ?, 999)", java.sql.Date.valueOf(day), new UUID(0, 0));
            assertThat(ask(me.person().getMobile())).isEqualTo(202);
            assertThat(loginCodes.mailsTo(addressOf(me))).as("the thousandth mail").hasSize(1);
            assertThat(ask(other.person().getMobile())).as("the same answer").isEqualTo(202);
            assertThat(loginCodes.mailsTo(addressOf(other))).as("the one too many").isEmpty();
            nowIs(day.plusDays(1), 0, 0, 40);
            assertThat(ask(other.person().getMobile())).isEqualTo(202);
            assertThat(loginCodes.mailsTo(addressOf(other))).as("a new day").hasSize(1);
        } finally {
            owner.update("delete from mail_daily_count where day >= ?", java.sql.Date.valueOf(day));
        }
    }

    /** AC-12.7: the 50 of an hour are a moving hour; the 50th goes, the 51st waits until the oldest one is an hour old. */
    @Test
    void anAdminMayGoOnWhenTheOldestActionIsAnHourOld() throws Exception {
        LoggedIn admin = person(Role.SOCIETY_ADMIN);
        Member target = login.member(admin.society(), Set.of(Role.OWNER), MemberStatus.ACTIVE);
        owner.update("insert into action_attempt (id, society_id, member_id, action, attempted_at) select gen_random_uuid(), ?, ?, 'PEOPLE_ADMIN', ?::timestamptz + n * interval '1 minute' "
                + "from generate_series(0, 48) n", admin.society().getId(), admin.member().getId(), Timestamp.from(clock.instant().minus(Duration.ofMinutes(58))));
        adminSets(admin, target.getId(), fresh("n50"), 0).andExpect(status().isOk());
        long version = owner.queryForObject("select version from society_member where id = ?", Long.class, target.getId());
        adminSets(admin, target.getId(), fresh("n51"), version).andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.limit").value("ADMIN_ACTIONS")).andExpect(jsonPath("$.retryAfterSeconds").value(org.hamcrest.Matchers.lessThanOrEqualTo(121)));
        clock.advance(Duration.ofSeconds(122));
        LoggedIn later = sameSession(admin);
        adminSets(later, target.getId(), fresh("n51"), version).andExpect(status().isOk());
        adminSets(later, target.getId(), fresh("n52"), version + 1).andExpect(status().isTooManyRequests());
    }

    // ---- a change of the own address and something else at the same time

    /** AC-8.2, 8.7 (as changed by B-092): 15 minutes for the code, 15 for naming the new address, and 15 for its code, also when the proof ends before it. */
    @Test
    void theFifteenMinutesOfEachStep() throws Exception {
        LoggedIn me = person(Role.OWNER);
        start(me).andExpect(status().isOk());
        String first = codeTo(addressOf(me), CURRENT);
        clock.advance(Duration.ofSeconds(14 * 60 + 55));
        me = sameSession(me);
        prove(me, first).andExpect(status().isOk());
        clock.advance(Duration.ofSeconds(14 * 60 + 30));
        me = sameSession(me);
        String address = fresh("late");
        enter(me, address).andExpect(status().isOk());
        String second = codeTo(address, NEW);
        clock.advance(Duration.ofSeconds(31));
        refused(enter(me, fresh("other")), 409, "EMAIL_CHANGE_NOT_PROVED"); // the proof ended: no other address with it
        assertThat(storedAddress(me)).isEqualTo(addressOf(me));
        finish(me, address, second).andExpect(status().isOk()); // the mail says fifteen minutes, and one half has gone
        assertThat(storedAddress(me)).isEqualTo(address);
    }

    /** AC-11.3, 8.10: the person becomes Treasurer while he changes to the mailbox he shares with his wife. The rule of his roles at the end counts. */
    @Test
    void aRoleGivenWhileAChangeIsOpenCounts() throws Exception {
        LoggedIn admin = person(Role.SOCIETY_ADMIN);
        LoggedIn me = login.active(admin.society(), Set.of(Role.OWNER));
        LoggedIn wife = login.active(admin.society(), Set.of(Role.OWNER));
        String shared = addressOf(wife);
        String code = upToTheNewCode(me, shared);
        mvc.perform(put("/api/v1/people/" + me.member().getId()).header("Authorization", admin.bearer()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"Now Treasurer\",\"roles\":[\"TREASURER\"],\"version\":" + version(me) + "}")).andExpect(status().isOk());
        me = login.login(me.member(), "WEB"); // whether or not his session went on
        LoggedIn again = new LoggedIn(admin.society(), me.person(), me.member(), me.sessionId(), me.bearer());
        refused(finish(again, shared, code), 409, "EMAIL_CHANGE_NOT_PROVED"); // another session
        String second = upToTheNewCode(again, shared);
        refused(finish(again, shared, second), 409, "EMAIL_COMMITTEE_SHARED");
        assertThat(storedAddress(again)).isEqualTo(addressOf(again));
        assertThat(audits(again, "EMAIL_CHANGE_REFUSED")).hasSize(1);
    }

    /** AC-6.6 of F-002 and US-8: a changed number or an end of the access ends the change with the session, and no code of it works later. */
    @Test
    void aChangedNumberAndADeactivationEndTheChange() throws Exception {
        LoggedIn admin = person(Role.SOCIETY_ADMIN);
        LoggedIn me = login.active(admin.society(), Set.of(Role.OWNER));
        String address = fresh("number");
        String code = upToTheNewCode(me, address);
        String number = TestLogin.randomMobile().e164();
        mvc.perform(put("/api/v1/people/" + me.member().getId() + "/mobile").header("Authorization", admin.bearer()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"mobile\":\"" + number + "\",\"version\":" + version(me) + "}")).andExpect(status().isOk());
        finish(me, address, code).andExpect(status().isUnauthorized());

        LoggedIn gone = login.active(admin.society(), Set.of(Role.OWNER));
        String theirs = fresh("gone");
        String second = upToTheNewCode(gone, theirs);
        mvc.perform(post("/api/v1/people/" + gone.member().getId() + "/deactivate").header("Authorization", admin.bearer()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"version\":" + version(gone) + "}")).andExpect(status().isOk());
        finish(gone, theirs, second).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/v1/people/" + gone.member().getId() + "/reactivate").header("Authorization", admin.bearer()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"version\":" + version(gone) + "}")).andExpect(status().isOk());
        refused(finish(anotherSession(gone, "WEB"), theirs, second), 409, "EMAIL_CHANGE_NOT_PROVED");
        assertThat(storedAddress(gone)).isEqualTo(addressOf(gone));
    }

    /** AC-8.7: the session is the login, not one access token: a renewed one goes on with the change, and other people of the mailbox keep their sessions. */
    @Test
    void aRenewedSessionGoesOnAndTheOtherPersonOfTheMailboxIsNotTouched() throws Exception {
        LoggedIn wife = person(Role.OWNER);
        MobileNumber mobile = TestLogin.randomMobile();
        login.member(wife.society(), mobile, "Second Person", Set.of(Role.OWNER), MemberStatus.ACTIVE);
        String shared = addressOf(wife);
        owner.update("update person set email = ? where mobile = ?", shared, mobile.e164());
        auth.requestCode(mobile, TestLogin.randomAddress()).andExpect(status().isAccepted());
        MockHttpServletResponse in = auth.login(mobile, loginCodes.lastCodeTo(shared).orElseThrow(), "MOBILE").andExpect(status().isOk()).andReturn().getResponse();
        String bearer = "Bearer " + JsonPath.read(in.getContentAsString(), "$.accessToken");
        assertThat(mvc.perform(post(CHANGE).header("Authorization", bearer)).andReturn().getResponse().getStatus()).isEqualTo(200);
        String renewed = "Bearer " + JsonPath.read(auth.refreshWithBody(JsonPath.read(in.getContentAsString(), "$.refreshToken")).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(), "$.accessToken");
        String address = fresh("own");
        for (String[] step : new String[][] {{"/current-code", shared, CURRENT}, {"/new-address", null, null}, {"/new-code", address, NEW}}) {
            String code = step[1] == null ? "" : codeTo(step[1], step[2]);
            mvc.perform(post(CHANGE + step[0]).header("Authorization", renewed).contentType(MediaType.APPLICATION_JSON)
                    .content("{\"email\":\"" + address + "\",\"code\":\"" + code + "\"}")).andExpect(status().isOk());
        }
        mvc.perform(get("/api/v1/me").header("Authorization", renewed)).andExpect(jsonPath("$.email").value(address));
        me(wife).andExpect(status().isOk()).andExpect(jsonPath("$.email").value(shared));
        auth.requestCode(wife.person().getMobile(), TestLogin.randomAddress()).andExpect(status().isAccepted());
        auth.login(wife.person().getMobile(), loginCodes.lastCodeTo(shared).orElseThrow(), "WEB").andExpect(status().isOk());
    }

    /** AC-11.4: two people of one mailbox. The code of one is no code of the other, also with the request of the other. */
    @Test
    void theCodesOfOneMailboxAreNotMixedUp() throws Exception {
        LoggedIn one = person(Role.OWNER);
        MobileNumber two = TestLogin.randomMobile();
        login.member(one.society(), two, "Second Person", Set.of(Role.OWNER), MemberStatus.ACTIVE);
        owner.update("update person set email = ? where mobile = ?", addressOf(one).toUpperCase(java.util.Locale.ROOT), two.e164());
        // both confirmed it, so the mails name them; for an address nobody confirmed see UnnamedMailIT (B-097)
        owner.update("update person set email_confirmed_at = now() where mobile in (?, ?)", one.person().getMobile().e164(), two.e164());
        auth.requestCode(one.person().getMobile(), TestLogin.randomAddress());
        String oneCode = loginCodes.lastCodeTo(addressOf(one)).orElseThrow();
        auth.requestCode(two, TestLogin.randomAddress());
        assertThat(loginCodes.mailsTo(addressOf(one))).extracting(m -> m.personName()).containsExactly(one.person().getName(), "Second Person");
        String twoCode = loginCodes.lastCodeTo(addressOf(one)).orElseThrow();
        if (!oneCode.equals(twoCode)) {
            auth.login(two, oneCode, "WEB").andExpect(status().isBadRequest());
        }
        auth.loginWithId(auth.lastRequestId(two), one.person().getMobile(), twoCode, "WEB", TestLogin.randomAddress()).andExpect(status().isBadRequest());
        auth.login(two, twoCode, "WEB").andExpect(status().isOk());
        auth.login(one.person().getMobile(), oneCode, "WEB").andExpect(status().isOk());
    }

    // ---- the only Society Admin

    /**
     * BUG-1 (B-090, AC-12.3, AC-B090.1): two people log in on one browser, one after the other. When strangers used up the codes of both numbers, the
     * browser still gets the reserve for each of them. Turned round in the Phase 1 fix round (it recorded that the first person got a 429).
     */
    @Test
    void bug1_onASharedBrowserEveryPersonKeepsTheReserve() throws Exception {
        LoggedIn admin = person(Role.SOCIETY_ADMIN);
        LoggedIn resident = login.active(admin.society(), Set.of(Role.OWNER));
        String cookie = null;
        for (LoggedIn who : List.of(admin, resident)) {
            Device browser = Device.web(cookie);
            assertThat(ask(who.person().getMobile(), TestLogin.randomAddress(), browser)).isEqualTo(202);
            cookie = auth.login(who.person().getMobile(), loginCodes.lastCodeTo(addressOf(who)).orElseThrow(), "WEB", browser).andExpect(status().isOk())
                    .andReturn().getResponse().getHeaders("Set-Cookie").stream().filter(c -> c.startsWith("hsp_device=")).findFirst().orElseThrow()
                    .replaceAll("^hsp_device=([^;]*);.*$", "$1");
        }
        clock.advance(Duration.ofHours(2));
        for (LoggedIn who : List.of(admin, resident)) {
            for (int i = 0; i < 10; i++) {
                asked(who.person().getMobile(), TestLogin.randomAddress(), Duration.ofMinutes(70));
            }
        }
        assertThat(ask(resident.person().getMobile(), TestLogin.randomAddress(), Device.web(cookie))).as("the last person").isEqualTo(202);
        assertThat(ask(admin.person().getMobile(), TestLogin.randomAddress(), Device.web(cookie))).as("the one before him").isEqualTo(202);
    }

    /** E-10, AC-10.2: when strangers used up the codes of the only Society Admin, his open session still does everything, an address change included. */
    @Test
    void strangersDoNotReachTheOpenSessionOfTheOnlySocietyAdmin() throws Exception {
        LoggedIn admin = person(Role.SOCIETY_ADMIN);
        for (int i = 0; i < 10; i++) {
            asked(admin.person().getMobile(), TestLogin.randomAddress(), Duration.ofMinutes(5));
        }
        assertThat(ask(admin.person().getMobile())).isEqualTo(429);
        String address = fresh("admin");
        finish(admin, address, upToTheNewCode(admin, address)).andExpect(status().isOk());
        Member target = login.member(admin.society(), Set.of(Role.TREASURER), MemberStatus.ACTIVE);
        adminSets(admin, target.getId(), fresh("t"), 0).andExpect(status().isOk());
        assertThat(TestPeople.emailOf(admin.person().getMobile())).isNotEqualTo(storedAddress(admin));
    }
}
