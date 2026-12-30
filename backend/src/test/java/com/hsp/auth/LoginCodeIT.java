package com.hsp.auth;

import com.hsp.common.testsupport.OwnerJdbc;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.auth.service.AuthCleanupJob;
import com.hsp.common.contact.MobileNumber;
import com.hsp.common.security.Role;
import com.hsp.common.testsupport.AbstractIntegrationTest;
import com.hsp.common.testsupport.AuthApi;
import com.hsp.common.testsupport.MutableClock;
import com.hsp.common.testsupport.RecordingLoginCodeSender;
import com.hsp.common.testsupport.TestLogin;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import com.hsp.common.testsupport.TestPeople;
import com.hsp.people.entity.MemberStatus;
import com.hsp.society.entity.Society;
import java.time.Duration;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

/**
 * US-1 (AC-1.1 to 1.9), BR-5, BR-6, BR-7, AC-8.4: asking for and entering a login code, with the real database and the
 * stand-in sender. Every test uses its own random address and numbers, because the limits are per address (trap 8).
 */
@ExtendWith(OutputCaptureExtension.class)
class LoginCodeIT extends AbstractIntegrationTest {

    @Autowired AuthApi api;
    @Autowired MockMvc mvc;
    @Autowired TestLogin login;
    @Autowired RecordingLoginCodeSender sender;
    @Autowired MutableClock clock;
    JdbcTemplate jdbc = OwnerJdbc.template();
    @Autowired com.hsp.auth.store.LoginCodeStore codeStore;
    @Autowired com.hsp.auth.store.SessionStore sessionStore;
    @Autowired com.hsp.common.limit.ActionTries actionTries;
    @Autowired com.hsp.auth.store.KnownDeviceStore knownDevices;
    @Autowired com.hsp.auth.store.OperatorPassStore operatorPasses;

    @Autowired
    com.hsp.common.ops.OperatorWarningStore operatorWarnings;
    @Autowired com.hsp.auth.service.HmacHasher hasher;

    private String address;
    private Society society;

    @BeforeEach
    void setUp() {
        address = TestLogin.randomAddress();
        society = login.society();
    }

    @AfterEach
    void reset() {
        clock.reset();
        sender.reset();
    }

    private MobileNumber activeNumber() {
        MobileNumber m = TestLogin.randomMobile();
        login.member(society, m, "Asha Test", Set.of(Role.OWNER), MemberStatus.ACTIVE);
        return m;
    }

    private String code(MobileNumber m) {
        return sender.lastCode(m).orElseThrow(() -> new AssertionError("no code was sent"));
    }

    @Test
    void aRegisteredNumberGetsOneCodeAndSeesItsMaskedNumber() throws Exception {
        MobileNumber m = activeNumber();
        api.requestCode(m, address).andExpect(status().isAccepted())
                .andExpect(jsonPath("$.maskedMobile").value(m.masked()))
                .andExpect(jsonPath("$.expiresInSeconds").value(600))
                .andExpect(jsonPath("$.resendAfterSeconds").value(60));
        assertThat(sender.count(m)).isEqualTo(1);
        assertThat(code(m)).matches("[0-9]{6}");
    }

    @Test
    void differentNotationsAreTheSameNumber() throws Exception {
        MobileNumber m = activeNumber();
        String national = m.e164().substring(3);
        api.requestCode("+91 " + national.substring(0, 5) + " " + national.substring(5), address).andExpect(status().isAccepted());
        assertThat(sender.count(m)).isEqualTo(1);
        // asking again within 60 seconds with another notation is the same number, so it is refused
        api.requestCode("0" + national, address).andExpect(status().isTooManyRequests());
    }

    @Test
    void anInvalidNumberIsRefusedOnTheFieldAndNothingIsSent() throws Exception {
        api.requestCode("12345", address).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.fieldErrors[0].field").value("mobile"));
        api.requestCode("", address).andExpect(status().isBadRequest());
        Integer rows = jdbc.queryForObject("select count(*) from login_code where address_hash = ?", Integer.class,
                hasher.hash("address:" + address));
        assertThat(rows).isZero();
    }

    /** AC-1.4, BR-7: unknown, deactivated, expired-invite and cancelled numbers get the very same answer and no code. */
    @Test
    void unknownDeactivatedExpiredAndCancelledNumbersAnswerLikeARegisteredOne() throws Exception {
        MobileNumber registered = activeNumber();
        MobileNumber unknown = TestLogin.randomMobile();
        MobileNumber deactivated = TestLogin.randomMobile();
        login.member(society, deactivated, "Gone", Set.of(Role.OWNER), MemberStatus.DEACTIVATED);
        MobileNumber expired = TestLogin.randomMobile();
        var expiredMember = login.member(society, expired, "Late", Set.of(Role.OWNER), MemberStatus.INVITED);
        jdbc.update("update society_member set invite_expires_at = now() - interval '1 day' where id = ?", expiredMember.getId());
        MobileNumber cancelled = TestLogin.randomMobile();
        var cancelledMember = login.member(society, cancelled, "Cancelled", Set.of(Role.OWNER), MemberStatus.INVITED);
        jdbc.update("update society_member set deleted_at = now(), deleted_by = 't' where id = ?", cancelledMember.getId());
        jdbc.update("update person set deleted_at = now(), deleted_by = 't' where id = ?", cancelledMember.getPersonId());

        String referenceBody = null;
        for (MobileNumber m : List.of(registered, unknown, deactivated, expired, cancelled)) {
            String addr = TestLogin.randomAddress();
            MvcResult r = api.requestCode(m, addr).andExpect(status().isAccepted()).andReturn();
            String body = r.getResponse().getContentAsString().replace(m.masked(), "MASKED");
            // the id is random for every request, so it is replaced; that all are random UUIDs is tested below (design 14.8 trap 3)
            assertThat(body).containsPattern("\"codeRequestId\":\"[0-9a-f]{8}-[0-9a-f]{4}-4[0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}\"");
            body = body.replaceAll("\"codeRequestId\":\"[^\"]*\"", "\"codeRequestId\":\"ID\"");
            if (referenceBody == null) {
                referenceBody = body;
            }
            assertThat(body).isEqualTo(referenceBody);
            assertThat(r.getResponse().getHeaderNames()).doesNotContain("Set-Cookie");
        }
        assertThat(sender.count(registered)).isEqualTo(1);
        for (MobileNumber m : List.of(unknown, deactivated, expired, cancelled)) {
            assertThat(sender.count(m)).as("no code for %s", m).isZero();
        }
    }

    @Test
    void wrongCodesAnswerTheSameForKnownAndUnknownNumbers() throws Exception {
        MobileNumber known = activeNumber();
        MobileNumber unknown = TestLogin.randomMobile();
        api.requestCode(known, address).andExpect(status().isAccepted());
        api.requestCode(unknown, TestLogin.randomAddress()).andExpect(status().isAccepted());
        String right = code(known);
        String wrong = right.equals("000000") ? "000001" : "000000";
        for (int tries = 4; tries >= 0; tries--) {
            String a = api.login(known, wrong, "WEB").andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("OTP_INCORRECT")).andExpect(jsonPath("$.triesLeft").value(tries))
                    .andReturn().getResponse().getContentAsString();
            String b = api.login(unknown, wrong, "WEB").andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.triesLeft").value(tries)).andReturn().getResponse().getContentAsString();
            assertThat(strip(a)).isEqualTo(strip(b));
        }
        // 5 wrong tries: the right code no longer works either (AC-1.5)
        api.login(known, right, "WEB").andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("OTP_NOT_VALID"));
    }

    private static String strip(String body) {
        return body.replaceAll("\"requestId\":\"[^\"]*\",?", "").replaceAll(",}", "}");
    }

    @Test
    void theRightCodeLogsInOnWebWithACookieAndNoTokenInTheBody() throws Exception {
        MobileNumber m = activeNumber();
        api.requestCode(m, address).andExpect(status().isAccepted());
        MvcResult r = api.login(m, code(m), "WEB").andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").isNotEmpty()).andExpect(jsonPath("$.expiresInSeconds").value(600))
                .andExpect(jsonPath("$.personId").isNotEmpty()).andExpect(jsonPath("$.refreshToken").doesNotExist())
                .andExpect(header().string("Cache-Control", org.hamcrest.Matchers.containsString("no-store"))).andReturn();
        String cookie = r.getResponse().getHeader("Set-Cookie");
        assertThat(cookie).startsWith("hsp_refresh=").contains("HttpOnly").contains("SameSite=Strict").contains("Path=/api/v1/auth")
                .doesNotContain("Domain");
        assertThat(cookie).contains("Max-Age=604800");
        String token = com.jayway.jsonpath.JsonPath.read(r.getResponse().getContentAsString(), "$.accessToken");
        mvc.perform(get("/api/v1/_probe/whoami").header("Authorization", "Bearer " + token)).andExpect(status().isOk());
        assertThat(jdbc.queryForObject("select client from login_session where person_id = (select id from person where mobile = ?) order by created_at desc limit 1", String.class, m.e164())).isEqualTo("WEB");
        assertThat(jdbc.queryForObject("select first_login_at is not null and last_login_at is not null from society_member where person_id = (select id from person where mobile = ?)",
                Boolean.class, m.e164())).isTrue();
    }

    @Test
    void onMobileTheRenewalTokenIsInTheBodyAndThereIsNoCookie() throws Exception {
        MobileNumber m = activeNumber();
        api.requestCode(m, address).andExpect(status().isAccepted());
        api.login(m, code(m), "MOBILE").andExpect(status().isOk()).andExpect(jsonPath("$.refreshToken").isNotEmpty())
                .andExpect(header().doesNotExist("Set-Cookie"));
    }

    @Test
    void anInvitedPersonCanLogInToTheWelcomeStep() throws Exception {
        MobileNumber m = TestLogin.randomMobile();
        login.member(society, m, "New Admin", Set.of(Role.SOCIETY_ADMIN), MemberStatus.INVITED);
        api.requestCode(m, address).andExpect(status().isAccepted());
        api.login(m, code(m), "WEB").andExpect(status().isOk());
    }

    @Test
    void aCodeWorksOnceOnly() throws Exception {
        MobileNumber m = activeNumber();
        api.requestCode(m, address).andExpect(status().isAccepted());
        api.login(m, code(m), "WEB").andExpect(status().isOk());
        api.login(m, code(m), "WEB").andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("OTP_NOT_VALID"));
    }

    private int attempts(String codeRequestId) {
        return jdbc.queryForObject("select attempts from login_code where id = ?::uuid", Integer.class, codeRequestId);
    }

    /** AC-1.6 (accepted): two devices ask one after the other, and each code works on its own device (SEC-12). */
    @Test
    void twoDevicesEachLogInWithTheirOwnCode() throws Exception {
        MobileNumber m = activeNumber();
        api.requestCode(m, address).andExpect(status().isAccepted());
        String idA = api.lastRequestId(m);
        String codeA = code(m);
        clock.advance(Duration.ofSeconds(61));
        api.requestCode(m, TestLogin.randomAddress()).andExpect(status().isAccepted());
        String idB = api.lastRequestId(m);
        String codeB = code(m);
        assertThat(idB).isNotEqualTo(idA);
        // code B typed on device A: one wrong try of A, and nothing else changes
        if (!codeA.equals(codeB)) {
            api.loginWithId(idA, m, codeB, "WEB", TestLogin.randomAddress()).andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("OTP_INCORRECT")).andExpect(jsonPath("$.triesLeft").value(4));
            assertThat(attempts(idA)).isEqualTo(1);
            assertThat(attempts(idB)).isZero();
        }
        api.loginWithId(idA, m, codeA, "WEB", TestLogin.randomAddress()).andExpect(status().isOk());
        api.loginWithId(idB, m, codeB, "MOBILE", TestLogin.randomAddress()).andExpect(status().isOk());
    }

    /** "Send again": the screen keeps the new id; the old code on the new id is a wrong code (design 14.2). */
    @Test
    void afterSendAgainTheNewIdNeedsTheNewCode() throws Exception {
        MobileNumber m = activeNumber();
        api.requestCode(m, address).andExpect(status().isAccepted());
        String first = code(m);
        clock.advance(Duration.ofSeconds(61));
        api.requestCode(m, address).andExpect(status().isAccepted());
        String second = code(m);
        if (!first.equals(second)) {
            api.login(m, first, "WEB").andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("OTP_INCORRECT"));
        }
        api.login(m, second, "WEB").andExpect(status().isOk());
    }

    /** AC-1.6 (accepted) and E-10: a stranger who asks for a code, and sends wrong codes, cannot spoil the code of the person. */
    @Test
    void aStrangersRequestAndWrongCodesDoNotBreakThePersonsCode() throws Exception {
        MobileNumber m = activeNumber();
        api.requestCode(m, address).andExpect(status().isAccepted());
        String personId = api.lastRequestId(m);
        String personCode = code(m);
        clock.advance(Duration.ofSeconds(61));
        api.requestCode(m, TestLogin.randomAddress()).andExpect(status().isAccepted());
        String strangerId = api.lastRequestId(m);
        String strangerCode = code(m);
        String wrong = strangerCode.equals("000000") || personCode.equals("000000") ? "123450" : "000000";
        for (int i = 0; i < 6; i++) {
            api.loginWithId(strangerId, m, wrong, "WEB", TestLogin.randomAddress()).andExpect(status().isBadRequest());
            api.loginWithId(UUID.randomUUID().toString(), m, wrong, "WEB", TestLogin.randomAddress()).andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("OTP_NOT_VALID"));
        }
        assertThat(attempts(personId)).isZero();
        api.loginWithId(personId, m, personCode, "WEB", TestLogin.randomAddress()).andExpect(status().isOk());
    }

    /** D-1 conditions 1 and 2: an unknown id, an id of another number: the same answer for known and unknown numbers, no try used. */
    @Test
    void anUnknownOrForeignIdIsNotValidAndUsesNoTryForKnownAndUnknownNumbers() throws Exception {
        MobileNumber known = activeNumber();
        MobileNumber other = activeNumber();
        MobileNumber unknown = TestLogin.randomMobile();
        api.requestCode(known, address).andExpect(status().isAccepted());
        api.requestCode(other, TestLogin.randomAddress()).andExpect(status().isAccepted());
        api.requestCode(unknown, TestLogin.randomAddress()).andExpect(status().isAccepted());
        String knownId = api.lastRequestId(known);
        String otherId = api.lastRequestId(other);
        String right = code(known);
        List<String> answers = new java.util.ArrayList<>();
        for (MobileNumber who : List.of(known, unknown)) {
            for (String id : List.of(UUID.randomUUID().toString(), otherId, "00000000-0000-0000-0000-000000000000")) {
                answers.add(strip(api.loginWithId(id, who, right, "WEB", TestLogin.randomAddress()).andExpect(status().isBadRequest())
                        .andExpect(jsonPath("$.code").value("OTP_NOT_VALID")).andReturn().getResponse().getContentAsString()));
            }
        }
        assertThat(answers).hasSize(6).containsOnly(answers.get(0));
        assertThat(attempts(knownId)).isZero();
        assertThat(attempts(otherId)).isZero();
        api.login(known, right, "WEB").andExpect(status().isOk());
    }

    @Test
    void aMissingOrUnreadableIdIsRefusedBeforeTheNumberIsLookedAt() throws Exception {
        MobileNumber known = activeNumber();
        api.requestCode(known, address).andExpect(status().isAccepted());
        String right = code(known);
        for (MobileNumber who : List.of(known, TestLogin.randomMobile())) {
            api.loginWithId(null, who, right, "WEB", TestLogin.randomAddress()).andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
            api.loginWithId("not-an-id", who, right, "WEB", TestLogin.randomAddress()).andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("BAD_REQUEST"));
        }
        assertThat(attempts(api.lastRequestId(known))).isZero();
    }

    /** SEC-12 and BR-7: the id is a random UUID for known and unknown numbers, and shows up in no log line. */
    @Test
    void theIdIsARandomUuidForEveryNumberAndIsNotLogged(CapturedOutput output) throws Exception {
        MobileNumber known = activeNumber();
        MobileNumber unknown = TestLogin.randomMobile();
        java.util.Set<String> ids = new java.util.HashSet<>();
        for (MobileNumber who : List.of(known, unknown)) {
            String body = api.requestCode(who, TestLogin.randomAddress()).andExpect(status().isAccepted()).andReturn().getResponse().getContentAsString();
            String id = com.jayway.jsonpath.JsonPath.read(body, "$.codeRequestId");
            assertThat(UUID.fromString(id).version()).isEqualTo(4);
            ids.add(id);
        }
        assertThat(ids).hasSize(2);
        api.login(known, "000000".equals(code(known)) ? "111111" : "000000", "WEB");
        api.login(known, code(known), "WEB").andExpect(status().isOk());
        for (String id : ids) {
            assertThat(output.getAll()).doesNotContain(id);
        }
        assertThat(new com.hsp.auth.dto.OtpResponse(UUID.randomUUID(), "x", 1, 1).toString()).doesNotContain("-");
    }

    @Test
    void aCodeOlderThanTenMinutesIsNotValid() throws Exception {
        MobileNumber m = activeNumber();
        api.requestCode(m, address).andExpect(status().isAccepted());
        String code = code(m);
        clock.advance(Duration.ofMinutes(10).plusSeconds(1));
        api.login(m, code, "WEB").andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("OTP_NOT_VALID"));
    }

    /** F-025 AC-3.3: a mail may take a while, so a code works for ten minutes. */
    @Test
    void aCodeStillWorksAfterNineMinutes() throws Exception {
        MobileNumber m = activeNumber();
        api.requestCode(m, address).andExpect(status().isAccepted());
        clock.advance(Duration.ofMinutes(9).plusSeconds(50));
        api.login(m, code(m), "WEB").andExpect(status().isOk());
    }

    @Test
    void aNumberThatNeverAskedForACodeGetsNotValid() throws Exception {
        api.login(activeNumber(), "123456", "WEB").andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("OTP_NOT_VALID"));
    }

    @Test
    void aPersonDeactivatedAfterTheCodeWasSentCannotUseIt() throws Exception {
        MobileNumber m = activeNumber();
        api.requestCode(m, address).andExpect(status().isAccepted());
        jdbc.update("update society_member set status = 'DEACTIVATED' where person_id = (select id from person where mobile = ?)", m.e164());
        api.login(m, code(m), "WEB").andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("OTP_INCORRECT"));
    }

    private String requestId(MobileNumber m) {
        return api.lastRequestId(m);
    }

    private void setEmail(MobileNumber m, String email) {
        jdbc.update("update person set email = ?, email_confirmed_at = null where mobile = ?", email, m.e164());
    }

    private Boolean emailConfirmed(MobileNumber m) {
        return jdbc.queryForObject("select email_confirmed_at is not null from person where mobile = ?", Boolean.class, m.e164());
    }

    private List<String> confirmations(MobileNumber m) {
        return jdbc.queryForList("select detail::text from audit_log where action = 'EMAIL_CONFIRMED' and actor = (select id::text from person where mobile = ?)",
                String.class, m.e164());
    }

    /** F-025 AC-3.4: the code belongs to the address it was mailed to. After a change it is refused like any code that is not valid, once and for all. */
    @Test
    void aCodeMailedToAnotherAddressIsNotValid() throws Exception {
        MobileNumber m = activeNumber();
        api.requestCode(m, address).andExpect(status().isAccepted());
        String old = TestPeople.emailOf(m);
        setEmail(m, "new" + old);
        api.login(m, code(m), "WEB").andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("OTP_NOT_VALID"));
        assertThat(emailConfirmed(m)).isFalse();
        assertThat(jdbc.queryForObject("select count(*) from login_session where person_id = (select id from person where mobile = ?)", Integer.class, m.e164()))
                .isZero();
        // also not after the address is changed back
        setEmail(m, old);
        api.login(m, code(m), "WEB").andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("OTP_NOT_VALID"));
    }

    /** Upper and lower case are the same mailbox (AC-6.2 of US-6), so such a change does not refuse the code. */
    @Test
    void aChangeOfUpperAndLowerCaseKeepsTheCode() throws Exception {
        MobileNumber m = activeNumber();
        api.requestCode(m, address).andExpect(status().isAccepted());
        setEmail(m, TestPeople.emailOf(m).toUpperCase());
        api.login(m, code(m), "WEB").andExpect(status().isOk());
        assertThat(emailConfirmed(m)).isTrue();
    }

    /** F-025 AC-5.1, 5.2: the code goes to an address that is not confirmed; the login confirms it and says so once; a wrong code confirms nothing. */
    @Test
    void aLoginConfirmsTheAddressOnceAndAWrongCodeDoesNot() throws Exception {
        MobileNumber m = activeNumber();
        assertThat(emailConfirmed(m)).isFalse();
        api.requestCode(m, address).andExpect(status().isAccepted());
        String code = code(m);
        api.login(m, code.equals("111111") ? "222222" : "111111", "WEB").andExpect(status().isBadRequest());
        assertThat(emailConfirmed(m)).isFalse();
        assertThat(confirmations(m)).isEmpty();
        api.login(m, code, "WEB").andExpect(status().isOk());
        assertThat(emailConfirmed(m)).isTrue();
        assertThat(confirmations(m)).singleElement().asString().contains("\"path\": \"login\"").doesNotContain("@");
        clock.advance(Duration.ofSeconds(61));
        api.requestCode(m, address).andExpect(status().isAccepted());
        api.login(m, code(m), "WEB").andExpect(status().isOk());
        assertThat(confirmations(m)).as("already confirmed: no second record").hasSize(1);
    }

    /** F-025 AC-7.1, 4.1: a person without an address gets the same answer as an unknown number, and no code can log him in. */
    @Test
    void aPersonWithoutAnAddressIsLikeAnUnknownNumber(CapturedOutput output) throws Exception {
        MobileNumber m = activeNumber();
        TestPeople.withoutAddress(jdbc, jdbc.queryForObject("select id from person where mobile = ?", UUID.class, m.e164()));
        MobileNumber unknown = TestLogin.randomMobile();
        String a = strip(api.requestCode(m, address).andExpect(status().isAccepted()).andReturn().getResponse().getContentAsString()).replace(m.masked(), "N");
        String b = strip(api.requestCode(unknown, address).andExpect(status().isAccepted()).andReturn().getResponse().getContentAsString()).replace(unknown.masked(), "N");
        assertThat(a.replace(requestId(m), "ID")).isEqualTo(b.replace(requestId(unknown), "ID"));
        assertThat(sender.count(m)).isZero();
        for (MobileNumber number : List.of(m, unknown)) {
            assertThat(jdbc.queryForObject("select deliverable or mail_hash is not null from login_code where id = ?::uuid", Boolean.class, requestId(number))).isFalse();
            api.login(number, "123456", "WEB").andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("OTP_INCORRECT"));
        }
        assertThat(output.getAll()).doesNotContain("A login code could not");
    }

    /** F-025 AC-3.9, 14.3: a code request leaves nothing in the notification service: no request, no Delivery, no Inbox item, and no switch is read. */
    @Test
    void aCodeIsNoNotification() throws Exception {
        // every row of these tables has a society (NOT NULL): the society of this class has none, and other tests or the jobs cannot change that
        String count = "select (select count(*) from notification_request where society_id = ?) + (select count(*) from delivery where society_id = ?)"
                + " + (select count(*) from inbox_item where society_id = ?)";
        UUID own = society.getId();
        MobileNumber m = activeNumber();
        api.requestCode(m, address).andExpect(status().isAccepted());
        assertThat(sender.count(m)).isEqualTo(1);
        assertThat(jdbc.queryForObject(count, Long.class, own, own, own)).isZero();
    }

    @Test
    void theLoginBodyIsChecked() throws Exception {
        MobileNumber m = activeNumber();
        api.login(m, "12345", "WEB").andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
        api.login(m, "123456", "TABLET").andExpect(status().isBadRequest());
    }

    @Test
    void aSecondRequestWithin60SecondsIsRefusedWithTheWaitingTime() throws Exception {
        MobileNumber m = activeNumber();
        api.requestCode(m, address).andExpect(status().isAccepted());
        clock.advance(Duration.ofSeconds(20));
        api.requestCode(m, address).andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.code").value("RATE_LIMITED"))
                .andExpect(jsonPath("$.retryAfterSeconds").value(40))
                .andExpect(header().string("Retry-After", "40"));
        assertThat(sender.count(m)).isEqualTo(1);
        clock.advance(Duration.ofSeconds(41));
        api.requestCode(m, address).andExpect(status().isAccepted());
        assertThat(sender.count(m)).isEqualTo(2);
    }

    @Test
    void atMostFiveCodesPerNumberInAnHourAndTenInADay() throws Exception {
        MobileNumber m = activeNumber();
        for (int i = 0; i < 5; i++) {
            api.requestCode(m, TestLogin.randomAddress()).andExpect(status().isAccepted());
            clock.advance(Duration.ofSeconds(61));
        }
        // the first request was 305 seconds ago: the sixth in the hour is refused until it is 60 minutes old
        api.requestCode(m, TestLogin.randomAddress()).andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.retryAfterSeconds").value(60 * 60 - 305));
        clock.advance(Duration.ofMinutes(56));
        for (int i = 0; i < 5; i++) {
            api.requestCode(m, TestLogin.randomAddress()).andExpect(status().isAccepted());
            clock.advance(Duration.ofSeconds(61));
            if (i == 4) {
                break;
            }
        }
        // 10 in 24 hours reached
        clock.advance(Duration.ofMinutes(61));
        api.requestCode(m, TestLogin.randomAddress()).andExpect(status().isTooManyRequests());
        assertThat(sender.count(m)).isEqualTo(10);
        clock.advance(Duration.ofHours(24));
        api.requestCode(m, TestLogin.randomAddress()).andExpect(status().isAccepted());
    }

    @Test
    void atMostThirtyCodesPerAddressInAnHourAlsoForUnknownNumbers() throws Exception {
        for (int i = 0; i < 30; i++) {
            api.requestCode(i % 2 == 0 ? activeNumber() : TestLogin.randomMobile(), address).andExpect(status().isAccepted());
        }
        api.requestCode(activeNumber(), address).andExpect(status().isTooManyRequests()).andExpect(jsonPath("$.retryAfterSeconds").isNumber());
        // another address is not affected
        api.requestCode(activeNumber(), TestLogin.randomAddress()).andExpect(status().isAccepted());
    }

    @Test
    void ipv6AddressesCountPerNetworkOf64Bits() throws Exception {
        String a = "2001:db8:" + Integer.toHexString((int) (Math.random() * 0xffff)) + ":" + Integer.toHexString((int) (Math.random() * 0xffff));
        for (int i = 0; i < 30; i++) {
            api.requestCode(TestLogin.randomMobile(), a + "::" + (i + 1)).andExpect(status().isAccepted());
        }
        api.requestCode(TestLogin.randomMobile(), a + ":0:0:0:ffff").andExpect(status().isTooManyRequests());
    }

    @Test
    void aRefusedRequestIsNotStored() throws Exception {
        MobileNumber m = activeNumber();
        api.requestCode(m, address).andExpect(status().isAccepted());
        api.requestCode(m, address).andExpect(status().isTooManyRequests());
        api.requestCode(m, address).andExpect(status().isTooManyRequests());
        assertThat(jdbc.queryForObject("select count(*) from login_code where mobile_hash = ?", Integer.class,
                hasher.hash("mobile:" + m.e164()))).isEqualTo(1);
        assertThat(sender.count(m)).isEqualTo(1);
    }

    /** AC-1.9: the same code entered twice at the same moment logs in once. */
    @Test
    void theSameCodeAtTheSameMomentLogsInOnlyOnce() throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            for (int round = 0; round < 5; round++) {
                MobileNumber m = activeNumber();
                api.requestCode(m, TestLogin.randomAddress()).andExpect(status().isAccepted());
                String code = code(m);
                CountDownLatch start = new CountDownLatch(1);
                List<Future<Integer>> results = List.of(
                        pool.submit(() -> { start.await(); return api.login(m, code, "WEB").andReturn().getResponse().getStatus(); }),
                        pool.submit(() -> { start.await(); return api.login(m, code, "MOBILE").andReturn().getResponse().getStatus(); }));
                start.countDown();
                List<Integer> codes = List.of(results.get(0).get(), results.get(1).get());
                assertThat(codes).containsExactlyInAnyOrder(200, 400);
            }
        } finally {
            pool.shutdownNow();
        }
    }

    /** BR-7 and E-1: a failing sender shows nothing different; the log has neither the code nor the number. */
    @Test
    void aFailingSenderIsLoggedWithoutTheCodeOrTheNumber(CapturedOutput output) throws Exception {
        MobileNumber m = activeNumber();
        sender.failWith(new IllegalStateException("smtp down for " + m.e164() + " code 123456"));
        api.requestCode(m, address).andExpect(status().isAccepted());
        assertThat(sender.count(m)).isZero();
        assertThat(output.getAll()).contains("A login code could not be sent (IllegalStateException)")
                .doesNotContain(m.e164()).doesNotContain(m.e164().substring(3)).doesNotContain("123456");
    }

    /** AC-8.4: a whole login leaves no code, no token and no full number in the log, and the answers hold no code. */
    @Test
    void aFullLoginLeavesNoSecretInTheLogOrTheAnswers(CapturedOutput output) throws Exception {
        MobileNumber m = activeNumber();
        String body1 = api.requestCode(m, address).andReturn().getResponse().getContentAsString();
        String code = code(m);
        String wrong = code.equals("111111") ? "222222" : "111111";
        String body2 = api.login(m, wrong, "WEB").andReturn().getResponse().getContentAsString();
        MvcResult ok = api.login(m, code, "MOBILE").andReturn();
        String body3 = ok.getResponse().getContentAsString();
        String access = com.jayway.jsonpath.JsonPath.read(body3, "$.accessToken");
        String refresh = com.jayway.jsonpath.JsonPath.read(body3, "$.refreshToken");
        for (String answer : List.of(body1, body2)) {
            assertThat(answer).doesNotContain(code).doesNotContain(m.e164());
        }
        assertThat(body3).doesNotContain(code);
        String log = output.getAll();
        assertThat(log).doesNotContain(code).doesNotContain(access).doesNotContain(refresh)
                .doesNotContain(m.e164()).doesNotContain(m.e164().substring(3));
        // the audit log holds the masked number only
        assertThat(jdbc.queryForList("select detail::text from audit_log where action = 'LOGIN_FAILED' and detail is not null", String.class))
                .allSatisfy(d -> assertThat(d).doesNotContain(m.e164().substring(3)));
        assertThat(jdbc.queryForObject("select count(*) from audit_log where action = 'LOGIN' and actor = ?", Integer.class,
                jdbc.queryForObject("select id::text from person where mobile = ?", String.class, m.e164()))).isEqualTo(1);
    }

    /** Trap 5: a damaged Authorization header does not break the public calls. */
    @Test
    void aBadAuthorizationHeaderDoesNotBreakThePublicCalls() throws Exception {
        MobileNumber m = activeNumber();
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post("/api/v1/auth/otp")
                        .header("Authorization", "Bearer garbage").contentType("application/json")
                        .content("{\"mobile\":\"" + m.e164() + "\"}").with(r -> {
                            r.setRemoteAddr(address);
                            return r;
                        }))
                .andExpect(status().isAccepted());
    }

    @Test
    void theCleanUpJobRemovesOldCodesAndSessionsOnly() throws Exception {
        MobileNumber m = activeNumber();
        api.requestCode(m, address).andExpect(status().isAccepted());
        LoggedIn old = login.active(society, Set.of(Role.OWNER));
        jdbc.update("update login_session set ended_at = now() - interval '31 days', end_reason = 'LOGOUT' where id = ?", old.sessionId());
        LoggedIn recent = login.active(society, Set.of(Role.OWNER));
        jdbc.update("update login_session set ended_at = now() - interval '2 days', end_reason = 'LOGOUT' where id = ?", recent.sessionId());
        jdbc.update("update login_code set created_at = now() - interval '49 hours' where mobile_hash = (select mobile_hash from login_code order by created_at desc limit 1)");
        // the job is switched off in tests (hsp.auth.cleanup-enabled=false): run it by hand
        new AuthCleanupJob(codeStore, sessionStore, actionTries, knownDevices, operatorPasses, operatorWarnings, clock).run();
        assertThat(jdbc.queryForObject("select count(*) from login_session where id = ?", Integer.class, old.sessionId())).isZero();
        assertThat(jdbc.queryForObject("select count(*) from login_session where id = ?", Integer.class, recent.sessionId())).isEqualTo(1);
    }
}
