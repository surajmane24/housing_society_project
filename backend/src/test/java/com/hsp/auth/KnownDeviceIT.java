package com.hsp.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.auth.service.HmacHasher;
import com.hsp.auth.store.KnownDeviceStore;
import com.hsp.common.contact.MobileNumber;
import com.hsp.common.security.Role;
import com.hsp.common.testsupport.AbstractIntegrationTest;
import com.hsp.common.testsupport.AuthApi;
import com.hsp.common.testsupport.AuthApi.Device;
import com.hsp.common.testsupport.MutableClock;
import com.hsp.common.testsupport.OwnerJdbc;
import com.hsp.common.testsupport.RecordingLoginCodeSender;
import com.hsp.common.testsupport.TestLogin;
import com.hsp.people.entity.Member;
import com.hsp.people.entity.MemberStatus;
import com.jayway.jsonpath.JsonPath;
import java.sql.Timestamp;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

/**
 * F-025 AC-12.3, 12.4, design 5.9: the reserve of a device on which the number logged in, and that its mark is good for nothing else. When a device is
 * forgotten because somebody else changed the person: {@code KnownDeviceForgottenIT}.
 */
class KnownDeviceIT extends AbstractIntegrationTest {

    @Autowired AuthApi api;
    @Autowired TestLogin login;
    @Autowired RecordingLoginCodeSender sender;
    @Autowired MutableClock clock;
    @Autowired HmacHasher hasher;
    @MockitoSpyBean KnownDeviceStore devices;
    final JdbcTemplate owner = OwnerJdbc.template();

    private MobileNumber mobile;
    private Member member;

    @BeforeEach
    void setUp() {
        mobile = TestLogin.randomMobile();
        member = login.member(login.society(), mobile, "Asha Test", Set.of(Role.OWNER), MemberStatus.ACTIVE);
    }

    @AfterEach
    void reset() {
        clock.reset();
    }

    private MockHttpServletResponse logIn(String client, Device device) throws Exception {
        api.requestCode(mobile.e164(), TestLogin.randomAddress(), device).andExpect(status().isAccepted());
        return api.login(mobile, sender.lastCode(mobile).orElseThrow(), client, device).andExpect(status().isOk()).andReturn().getResponse();
    }

    private static String cookieOf(MockHttpServletResponse r) {
        return r.getHeaders("Set-Cookie").stream().filter(c -> c.startsWith("hsp_device=")).findFirst().orElseThrow();
    }

    private static String markOf(MockHttpServletResponse web) {
        return cookieOf(web).replaceAll("^hsp_device=([^;]*);.*$", "$1");
    }

    /** Requests of strangers, each from its own network address. */
    private void strangers(int requests, Duration ago) {
        for (int i = 0; i < requests; i++) {
            asked(mobile, TestLogin.randomAddress(), ago);
        }
    }

    private void asked(MobileNumber m, String address, Duration ago) {
        Timestamp at = Timestamp.from(clock.instant().minus(ago));
        owner.update("insert into login_code (id, mobile_hash, address_hash, code_hash, deliverable, attempts, created_at, expires_at) values (?, ?, ?, ?, false, 0, ?, ?)",
                UUID.randomUUID(), hasher.mobileHash(m), hasher.hash("address:" + HmacHasher.addressKey(address)), hasher.hash("x" + UUID.randomUUID()), at, at);
    }

    private int ask(Device device) throws Exception {
        return ask(TestLogin.randomAddress(), device);
    }

    private int ask(String address, Device device) throws Exception {
        return api.requestCode(mobile.e164(), address, device).andReturn().getResponse().getStatus();
    }

    /** A login two hours ago, so that neither the pause nor the hour is in the way; returns the mark in the browser. */
    private String knownBrowser() throws Exception {
        String mark = markOf(logIn("WEB", Device.web(null)));
        clock.advance(Duration.ofHours(2));
        return mark;
    }

    /** AC-12.3, 12.4: strangers used up the day. The browser he logged in with gets three codes more, any other device none; together 13 mails. */
    @Test
    void whenStrangersUsedUpTheDayAKnownBrowserStillGetsThreeCodes() throws Exception {
        String mark = knownBrowser();
        strangers(9, Duration.ofMinutes(70)); // with the login: ten
        assertThat(ask(Device.UNKNOWN)).isEqualTo(429);
        for (int i = 0; i < 3; i++) {
            assertThat(ask(Device.web(mark))).as("code " + (i + 1) + " of the reserve").isEqualTo(202);
            if (i == 0) {
                api.login(mobile, sender.lastCode(mobile).orElseThrow(), "WEB", Device.web(mark)).andExpect(status().isOk());
            }
            clock.advance(Duration.ofSeconds(61));
        }
        // the reserve is used up: he waits for the first of the ten or of the three, whichever ends first
        api.requestCode(mobile.e164(), TestLogin.randomAddress(), Device.web(mark)).andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.code").value("RATE_LIMITED")).andExpect(jsonPath("$.retryAfterSeconds").value(org.hamcrest.Matchers.lessThanOrEqualTo(22 * 3600)));
        assertThat(owner.queryForObject("select count(*) from login_code where mobile_hash = ? and created_at > ?", Integer.class, hasher.mobileHash(mobile),
                Timestamp.from(clock.instant().minus(Duration.ofHours(24))))).as("the most a stranger can cause in a day").isEqualTo(13);
        // the reserve does not use up the codes of the number: 24 hours after the ten, all ten are there again
        clock.advance(Duration.ofHours(23));
        assertThat(ask(Device.UNKNOWN)).isEqualTo(202);
        assertThat(owner.queryForObject("select count(*) from login_code where mobile_hash = ? and reserve", Integer.class, hasher.mobileHash(mobile))).isEqualTo(3);
    }

    /** The phone gets the mark in the body and sends it in the body. The three codes are for the number, not for each device (N-3). */
    @Test
    void aPhoneAndABrowserShareTheThree() throws Exception {
        MockHttpServletResponse phone = logIn("MOBILE", Device.UNKNOWN);
        assertThat(phone.getHeaders("Set-Cookie")).isEmpty();
        String phoneMark = JsonPath.read(phone.getContentAsString(), "$.deviceMark");
        clock.advance(Duration.ofSeconds(61));
        MockHttpServletResponse web = logIn("WEB", Device.web(null));
        assertThat(web.getContentAsString()).as("never in a body on web").doesNotContain("deviceMark").doesNotContain(markOf(web));
        clock.advance(Duration.ofHours(2));
        strangers(8, Duration.ofMinutes(70));
        for (Device d : List.of(Device.phone(phoneMark), Device.web(markOf(web)), Device.phone(phoneMark))) {
            assertThat(ask(d)).isEqualTo(202);
            clock.advance(Duration.ofSeconds(61));
        }
        assertThat(ask(Device.web(markOf(web)))).isEqualTo(429);
        assertThat(ask(Device.phone(phoneMark))).isEqualTo(429);
    }

    /** A stranger on the same connection used up its share of the number: the known device is not stopped by him. */
    @Test
    void theReserveAlsoHelpsBehindTheSameConnection() throws Exception {
        String mark = knownBrowser();
        String shared = TestLogin.randomAddress();
        for (int i = 0; i < 3; i++) {
            asked(mobile, shared, Duration.ofMinutes(20));
        }
        assertThat(ask(shared, Device.UNKNOWN)).isEqualTo(429);
        assertThat(ask(shared, Device.web(mark))).isEqualTo(202);
    }

    /** The pause, the limit of the network address over all numbers and the limit for wrong codes hold for a known device too. */
    @Test
    void theOtherLimitsHoldForAKnownDevice() throws Exception {
        String mark = knownBrowser();
        strangers(9, Duration.ofMinutes(70));
        String crowded = TestLogin.randomAddress();
        for (int i = 0; i < 30; i++) {
            asked(TestLogin.randomMobile(), crowded, Duration.ofMinutes(20));
        }
        assertThat(ask(crowded, Device.web(mark))).as("30 of one address").isEqualTo(429);
        String guesser = TestLogin.randomAddress();
        for (int i = 0; i < 20; i++) {
            owner.update("insert into login_failure (id, address_hash, created_at) values (?, ?, ?)", UUID.randomUUID(),
                    hasher.hash("address:" + HmacHasher.addressKey(guesser)), Timestamp.from(clock.instant().minusSeconds(60)));
        }
        api.requestCode(mobile.e164(), guesser, Device.web(mark)).andExpect(status().isTooManyRequests()).andExpect(jsonPath("$.code").value("TOO_MANY_WRONG_CODES"));
        assertThat(ask(Device.web(mark))).isEqualTo(202);
        assertThat(ask(Device.web(mark))).as("60 seconds apart").isEqualTo(429);
    }

    /** AC-B111.2: a known request waits 60 seconds after every code of the number, whether it came from the reserve or not. */
    @Test
    void aKnownRequestWaitsAfterACodeOfAnyKind() throws Exception {
        String mark = knownBrowser();
        strangers(8, Duration.ofMinutes(70));
        strangers(1, Duration.ofSeconds(20)); // with the login: ten, the last one general
        waits(mark, 40);
        clock.advance(Duration.ofSeconds(30));
        waits(mark, 10);
        clock.advance(Duration.ofSeconds(11));
        assertThat(ask(Device.web(mark))).as("the first of the reserve").isEqualTo(202);
        waits(mark, 60);
        clock.advance(Duration.ofSeconds(50));
        waits(mark, 10);
        clock.advance(Duration.ofSeconds(11));
        assertThat(ask(Device.web(mark))).as("the second of the reserve").isEqualTo(202);
        assertThat(owner.queryForObject("select count(*) from login_code where mobile_hash = ? and reserve", Integer.class, hasher.mobileHash(mobile))).isEqualTo(2);
    }

    /** Refused for about this many seconds: the clock of the test runs on while it asks. */
    private void waits(String mark, int seconds) throws Exception {
        api.requestCode(mobile.e164(), TestLogin.randomAddress(), Device.web(mark)).andExpect(status().isTooManyRequests()).andExpect(jsonPath("$.code").value("RATE_LIMITED"))
                .andExpect(jsonPath("$.retryAfterSeconds").value(org.hamcrest.Matchers.allOf(org.hamcrest.Matchers.greaterThanOrEqualTo(Math.max(1, seconds - 10)),
                        org.hamcrest.Matchers.lessThanOrEqualTo(seconds))));
    }

    /** A mark of another number, a made-up or damaged one, and a cookie sent by another website are like no mark: the very same refusal. */
    @Test
    void anyOtherMarkIsLikeNoMark() throws Exception {
        String mark = knownBrowser();
        strangers(9, Duration.ofMinutes(70));
        MobileNumber mine = mobile;
        mobile = TestLogin.randomMobile();
        login.member(login.society(), mobile, "Other Test", Set.of(Role.OWNER), MemberStatus.ACTIVE);
        String ofAnother = markOf(logIn("WEB", Device.web(null)));
        mobile = mine;
        List<String> answers = new ArrayList<>();
        for (Device d : List.of(Device.UNKNOWN, Device.web(ofAnother), Device.phone(ofAnother), Device.web("A".repeat(43)), Device.phone("x"), Device.phone(""),
                Device.phone("' or 1=1 --"), Device.phone("\\u0000\\u202e<b>"), Device.phone("a".repeat(20_000)), new Device(mark, null, null),
                // B-090: a text with a damaged part, with six marks, with an empty part, and a longer one count as no mark, also when a right mark is in it
                Device.web(mark + ".x"), Device.phone(mark + "." + mark + "x"), Device.web(mark + (".B" + "A".repeat(42)).repeat(5)), Device.phone(mark + "."),
                Device.phone("." + mark), Device.phone(mark + " "), Device.web(ofAnother + "." + "A".repeat(43)))) {
            MockHttpServletResponse r = api.requestCode(mobile.e164(), TestLogin.randomAddress(), d).andExpect(status().isTooManyRequests()).andReturn().getResponse();
            answers.add(r.getContentAsString().replaceAll("\"requestId\":\"[^\"]*\"", "ID").replaceAll("\"retryAfterSeconds\":\\d+", "N"));
        }
        assertThat(answers).containsOnly(answers.getFirst());
        for (String page : List.of("https://evil.example", "null")) { // a foreign page is refused before anything is looked up
            api.requestCode(mobile.e164(), TestLogin.randomAddress(), new Device(mark, page, null)).andExpect(status().isForbidden());
        }
        assertThat(ask(Device.web(mark))).isEqualTo(202);
    }

    /** AC-4.1, 4.3 with a device: the look-up is the same one statement for every number and also without a mark, and an accepted request looks the same. */
    @Test
    void theLookUpAndTheAnswerDoNotDependOnTheNumber() throws Exception {
        String mark = knownBrowser();
        List<String> answers = new ArrayList<>();
        for (MobileNumber m : List.of(mobile, TestLogin.randomMobile(), TestLogin.randomMobile())) {
            for (Device d : List.of(Device.web(mark), Device.UNKNOWN)) {
                clearInvocations(devices);
                MockHttpServletResponse r = api.requestCode(m.e164(), TestLogin.randomAddress(), d).andExpect(status().isAccepted()).andReturn().getResponse();
                verify(devices, times(1)).isKnown(argThat(five -> five.size() == 5), eq(hasher.mobileHash(m)), any());
                assertThat(r.getHeaders("Set-Cookie")).isEmpty();
                String id = JsonPath.read(r.getContentAsString(), "$.codeRequestId");
                answers.add(r.getContentAsString().replace(id, "ID").replace(m.masked(), "NUMBER"));
                clock.advance(Duration.ofSeconds(61));
            }
        }
        assertThat(answers).containsOnly(answers.getFirst());
    }

    /** AC-12.3: no page script can read it, it goes to the login calls only; the server keeps hashes only. */
    @Test
    void theCookieIsProtectedAndOnlyHashesAreStored() throws Exception {
        MockHttpServletResponse web = logIn("WEB", Device.web(null));
        String mark = markOf(web);
        assertThat(mark).matches("[A-Za-z0-9_-]{43}");
        assertThat(cookieOf(web)).contains("; HttpOnly").contains("; SameSite=Strict").contains("; Path=/api/v1/auth;").contains("Max-Age=" + 90 * 24 * 3600).doesNotContain("Domain");
        var row = owner.queryForMap("select mark_hash, mobile_hash, client from known_device where person_id = ?", member.getPersonId());
        assertThat(row).containsEntry("mark_hash", hasher.hash("device:" + mark)).containsEntry("mobile_hash", hasher.mobileHash(mobile)).containsEntry("client", "WEB");
    }

    /** The mark is accepted nowhere else: it renews no session and is no login code. */
    @Test
    void theMarkIsNoLogin() throws Exception {
        String mark = markOf(logIn("WEB", Device.web(null)));
        api.refreshWithCookie(mark, "http://localhost:3000").andExpect(status().isUnauthorized());
        api.refreshWithBody(mark).andExpect(status().isUnauthorized());
        clock.advance(Duration.ofSeconds(61));
        api.requestCode(mobile.e164(), TestLogin.randomAddress(), Device.web(mark)).andExpect(status().isAccepted());
        String wrong = sender.lastCode(mobile).orElseThrow().equals("000000") ? "000001" : "000000";
        api.login(mobile, wrong, "WEB", Device.web(mark)).andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("OTP_INCORRECT"));
    }

    /** One device keeps one mark: a login renews it, a log-out keeps it (N-9), and 90 days after the last login it is over. */
    @Test
    void aDeviceIsKnownFor90DaysAfterItsLastLogin() throws Exception {
        String mark = markOf(logIn("WEB", Device.web(null)));
        clock.advance(Duration.ofDays(60));
        MockHttpServletResponse again = logIn("WEB", Device.web(mark));
        assertThat(markOf(again)).as("the same mark").isEqualTo(mark);
        String bearer = "Bearer " + JsonPath.read(again.getContentAsString(), "$.accessToken");
        assertThat(api.logoutAll(bearer).andExpect(status().isNoContent()).andReturn().getResponse().getHeaders("Set-Cookie")).noneMatch(c -> c.startsWith("hsp_device"));
        clock.advance(Duration.ofDays(89));
        strangers(10, Duration.ofHours(5));
        assertThat(ask(Device.web(mark))).isEqualTo(202);
        clock.advance(Duration.ofDays(1));
        strangers(10, Duration.ofHours(5));
        assertThat(ask(Device.web(mark))).as("the 90th day is over").isEqualTo(429);
        clock.advance(Duration.ofDays(2));
        assertThat(markOf(logIn("WEB", Device.web(mark)))).as("a forgotten device gets a new mark").isNotEqualTo(mark);
    }

    // ---- B-090: one device, several people

    private void anotherPerson() {
        mobile = TestLogin.randomMobile();
        member = login.member(login.society(), mobile, "Other Test", Set.of(Role.OWNER), MemberStatus.ACTIVE);
    }

    /** Logs in on this kind of device with the text it holds, and returns the text it has to hold from now on. */
    private String next(String client, String text) throws Exception {
        MockHttpServletResponse r = logIn(client, client.equals("WEB") ? Device.web(text) : Device.phone(text));
        clock.advance(Duration.ofSeconds(61));
        return client.equals("WEB") ? markOf(r) : JsonPath.read(r.getContentAsString(), "$.deviceMark");
    }

    private static Device holding(String client, String text) {
        return client.equals("WEB") ? Device.web(text) : Device.phone(text);
    }

    /**
     * AC-B090.1, .2, .3: five people log in one after the other, on a browser and on a phone. Everybody has a mark of his own, the last one in front, and
     * the device keeps the reserve for each. The sixth pushes out the one who logged in longest ago, and a new login moves a person to the front.
     */
    @ParameterizedTest
    @ValueSource(strings = {"WEB", "MOBILE"})
    void aDeviceKeepsAMarkForEachOfItsLastFivePeople(String client) throws Exception {
        List<MobileNumber> people = new ArrayList<>(List.of(mobile));
        String text = next(client, null);
        String first = text;
        for (int i = 2; i <= 5; i++) {
            anotherPerson();
            people.add(mobile);
            String before = text;
            text = next(client, before);
            assertThat(text).as("his own mark in front, the others behind it").endsWith("." + before).doesNotStartWith(before).matches("[A-Za-z0-9_-]{43}(\\.[A-Za-z0-9_-]{43}){" + (i - 1) + "}");
        }
        assertThat(text).as("the longest text").hasSize(219);
        assertThat(owner.queryForList("select client from known_device where mobile_hash in (?, ?, ?, ?, ?)", String.class, people.stream().map(hasher::mobileHash).toArray()))
                .as("one row for each person").hasSize(5).containsOnly(client);

        // the first one logs in again: the same mark, now in front
        mobile = people.getFirst();
        String again = next(client, text);
        assertThat(again).isEqualTo(first + "." + text.substring(0, text.length() - 44));

        // the sixth: now the second person is the one who logged in longest ago
        anotherPerson();
        String six = next(client, again);
        assertThat(six).hasSize(219).endsWith("." + again.substring(0, again.length() - 44));
        clock.advance(Duration.ofHours(2));
        for (int i = 0; i < 5; i++) {
            mobile = people.get(i);
            strangers(10, Duration.ofMinutes(70));
            assertThat(ask(holding(client, six))).as("person " + (i + 1)).isEqualTo(i == 1 ? 429 : 202);
        }
    }

    /** AC-B090.4: each mark ends for its own person; the device stays known for the others, and the dead mark takes no place at the next login. */
    @Test
    void aMarkEndsForOnePersonAndTheOthersStay() throws Exception {
        MobileNumber one = mobile;
        String text = next("WEB", null);
        anotherPerson();
        MobileNumber two = mobile;
        Member second = member;
        text = next("WEB", text);
        anotherPerson();
        MobileNumber three = mobile;
        text = next("WEB", text);

        forget(second); // his access ended, or somebody else changed his number or his address (each way: KnownDeviceForgottenIT)
        clock.advance(Duration.ofHours(2));
        for (MobileNumber m : List.of(one, two, three)) {
            mobile = m;
            strangers(10, Duration.ofMinutes(70));
            assertThat(ask(Device.web(text))).isEqualTo(m == two ? 429 : 202);
        }
        // 90 days after his own last login it is over for the first one, not for the third, who was here again in between
        clock.advance(Duration.ofDays(88));
        mobile = three;
        String later = next("WEB", text);
        assertThat(later.split("\\.")).as("the mark that was forgotten is gone").hasSize(2);
        assertThat(text).startsWith(later.substring(0, 43)).endsWith(later.substring(44));
        clock.advance(Duration.ofDays(3));
        for (MobileNumber m : List.of(one, three)) {
            mobile = m;
            strangers(10, Duration.ofMinutes(70));
            assertThat(ask(Device.web(later))).isEqualTo(m == one ? 429 : 202);
        }
    }

    private void forget(Member m) {
        devices.forget(m.getPersonId());
    }

    /** A damaged text never stops a login: the device gets a new text with one mark. A right one of the phone counts for a phone only, a cookie for our own page only. */
    @Test
    void aDamagedTextNeverStopsALogin() throws Exception {
        String mine = next("MOBILE", null);
        for (String damaged : List.of("x", mine + ".", mine + ".x", mine + (".B" + "A".repeat(42)).repeat(5), "a".repeat(20_000), "' or 1=1 --", "\\u0000<b>")) {
            clock.advance(Duration.ofHours(3)); // not more than three codes in an hour, and ten in a day
            assertThat(next("MOBILE", damaged)).as(damaged.substring(0, Math.min(50, damaged.length()))).matches("[A-Za-z0-9_-]{43}").isNotEqualTo(mine);
        }
        clock.advance(Duration.ofDays(1));
        assertThat(next("MOBILE", mine)).isEqualTo(mine);
        assertThat(markOf(logIn("WEB", new Device(null, "http://localhost:3000", mine)))).as("a browser has its cookie only").isNotEqualTo(mine);
    }

    /** At most ten devices of a person; the one that was not used for the longest time goes. */
    @Test
    void tenDevicesOfAPersonAreKept() throws Exception {
        String first = knownBrowser();
        String second = markOf(logIn("WEB", Device.web(null)));
        for (int i = 0; i < 9; i++) {
            clock.advance(Duration.ofHours(3));
            logIn("MOBILE", Device.UNKNOWN);
        }
        assertThat(owner.queryForList("select mark_hash from known_device where person_id = ?", String.class, member.getPersonId())).hasSize(10)
                .contains(hasher.hash("device:" + second)).doesNotContain(hasher.hash("device:" + first));
    }

    /** Retention: a row is deleted 90 days after the last login, not before. */
    @Test
    void theCleanUpDeletesOldDevicesOnly() throws Exception {
        String old = markOf(logIn("WEB", Device.web(null)));
        clock.advance(Duration.ofSeconds(61));
        String kept = markOf(logIn("WEB", Device.web(null)));
        owner.update("update known_device set last_login_at = now() - interval '91 days' where mark_hash = ?", hasher.hash("device:" + old));
        owner.update("update known_device set last_login_at = now() - interval '89 days' where mark_hash = ?", hasher.hash("device:" + kept));
        devices.purge();
        assertThat(owner.queryForList("select mark_hash from known_device where person_id = ?", String.class, member.getPersonId())).containsExactly(hasher.hash("device:" + kept));
    }
}
