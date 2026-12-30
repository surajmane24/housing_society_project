package com.hsp.auth;

import com.hsp.common.testsupport.OwnerJdbc;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.auth.config.HspAuthProperties;
import com.hsp.auth.service.AuthCleanupJob;
import com.hsp.auth.service.HmacHasher;
import com.hsp.auth.service.WrongCodeWatch;
import com.hsp.auth.store.LoginCodeStore;
import com.hsp.auth.store.SessionStore;
import com.hsp.common.contact.MobileNumber;
import com.hsp.common.security.Role;
import com.hsp.common.testsupport.AbstractIntegrationTest;
import com.hsp.common.testsupport.AuthApi;
import com.hsp.common.testsupport.MutableClock;
import com.hsp.common.testsupport.RecordingLoginCodeSender;
import com.hsp.common.testsupport.TestLogin;
import com.hsp.people.entity.MemberStatus;
import com.hsp.society.entity.Society;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.Callable;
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

/**
 * FR-2 (SEC-13, BR-6 accepted in Q14, design 14.3): the limit for wrong codes per network address. Every test uses its
 * own random addresses and numbers, because all integration tests share one database.
 */
@ExtendWith(OutputCaptureExtension.class)
class WrongCodeLimitIT extends AbstractIntegrationTest {

    @Autowired AuthApi api;
    @Autowired TestLogin login;
    @Autowired RecordingLoginCodeSender sender;
    @Autowired MutableClock clock;
    JdbcTemplate jdbc = OwnerJdbc.template();
    @Autowired HmacHasher hasher;
    @Autowired LoginCodeStore store;
    @Autowired SessionStore sessionStore;
    @Autowired com.hsp.common.limit.ActionTries actionTries;
    @Autowired com.hsp.auth.store.KnownDeviceStore knownDevices;
    @Autowired com.hsp.auth.store.OperatorPassStore operatorPasses;

    @Autowired
    com.hsp.common.ops.OperatorWarningStore operatorWarnings;
    @Autowired HspAuthProperties props;

    private Society society;
    private String attacker;

    @BeforeEach
    void setUp() {
        society = login.society();
        attacker = TestLogin.randomAddress();
    }

    @AfterEach
    void reset() {
        clock.reset();
    }

    private MobileNumber activeNumber() {
        MobileNumber m = TestLogin.randomMobile();
        login.member(society, m, "Asha Test", Set.of(Role.OWNER), MemberStatus.ACTIVE);
        return m;
    }

    /** A number with an open code, asked for from its own address. */
    private MobileNumber withCode(boolean registered) throws Exception {
        MobileNumber m = registered ? activeNumber() : TestLogin.randomMobile();
        api.requestCode(m, TestLogin.randomAddress()).andExpect(status().isAccepted());
        return m;
    }

    private String wrong(MobileNumber m) {
        String right = sender.lastCode(m).orElse("999999");
        return right.equals("000000") ? "111111" : "000000";
    }

    private String addressHash(String address) {
        return hasher.hash("address:" + HmacHasher.addressKey(address));
    }

    private int failuresOf(String address) {
        return jdbc.queryForObject("select count(*) from login_failure where address_hash = ?", Integer.class, addressHash(address));
    }

    /** Sends wrong codes from the address until it has this many wrong codes in the table. */
    private void useUp(String address, int wrongCodes) throws Exception {
        int sent = 0;
        while (sent < wrongCodes) {
            MobileNumber m = withCode(sent % 2 == 0);
            for (int i = 0; i < 5 && sent < wrongCodes; i++, sent++) {
                api.login(m, wrong(m), "WEB", address).andExpect(jsonPath("$.code").value("OTP_INCORRECT"));
            }
        }
    }

    private static String strip(String body) {
        return body.replaceAll("\"requestId\":\"[^\"]*\",?", "").replaceAll(",}", "}");
    }

    /** The acceptance check of FR-2: the first wrong code over the limit gives 429, and a correct one too. */
    @Test
    void overTheLimitEveryCodeIsRefusedAlsoTheRightOne() throws Exception {
        useUp(attacker, 20);
        assertThat(failuresOf(attacker)).isEqualTo(20);
        MobileNumber victim = withCode(true);
        String victimId = api.lastRequestId(victim);
        String right = sender.lastCode(victim).orElseThrow();
        api.login(victim, wrong(victim), "WEB", attacker).andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.code").value("TOO_MANY_WRONG_CODES")).andExpect(jsonPath("$.retryAfterSeconds").isNumber())
                .andExpect(header().exists("Retry-After"));
        api.login(victim, right, "WEB", attacker).andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.code").value("TOO_MANY_WRONG_CODES"));
        // nothing was used up, stored or created
        assertThat(jdbc.queryForObject("select attempts from login_code where id = ?::uuid", Integer.class, victimId)).isZero();
        assertThat(failuresOf(attacker)).isEqualTo(20);
        assertThat(jdbc.queryForObject("select count(*) from login_session where person_id = (select id from person where mobile = ?)",
                Integer.class, victim.e164())).isZero();
        // the person can enter the same code on the same screen from another connection
        api.login(victim, right, "WEB", TestLogin.randomAddress()).andExpect(status().isOk());
    }

    /** BR-7: over the limit, answers are the same for known and unknown numbers, for right and wrong codes. */
    @Test
    void overTheLimitKnownAndUnknownNumbersGetTheSameAnswers() throws Exception {
        useUp(attacker, 20);
        List<String> answers = new ArrayList<>();
        for (boolean registered : new boolean[] {true, false}) {
            MobileNumber m = withCode(registered);
            for (String code : List.of(wrong(m), sender.lastCode(m).orElse("123456"))) {
                String body = api.login(m, code, "WEB", attacker).andExpect(status().isTooManyRequests()).andReturn().getResponse().getContentAsString();
                answers.add(strip(body).replaceAll("\"retryAfterSeconds\":\\d+", "\"retryAfterSeconds\":N"));
            }
            // a code request from this address is refused the same way
            answers.add(strip(api.requestCode(m, attacker).andExpect(status().isTooManyRequests()).andReturn().getResponse().getContentAsString())
                    .replaceAll("\"retryAfterSeconds\":\\d+", "\"retryAfterSeconds\":N"));
        }
        assertThat(answers).hasSize(6);
        assertThat(answers.subList(0, 2)).containsOnly(answers.get(0));
        assertThat(answers.get(2)).isEqualTo(answers.get(5));
        assertThat(answers.get(0)).contains("TOO_MANY_WRONG_CODES");
    }

    /** The code request is refused too, and nothing is stored, so nobody gets a code he cannot use (design 14.3 rule 3). */
    @Test
    void aCodeRequestOverTheLimitIsRefusedAndStoresNothing() throws Exception {
        useUp(attacker, 20);
        MobileNumber m = activeNumber();
        int before = sender.count(m);
        api.requestCode(m, attacker).andExpect(status().isTooManyRequests()).andExpect(jsonPath("$.code").value("TOO_MANY_WRONG_CODES"))
                .andExpect(jsonPath("$.retryAfterSeconds").isNumber());
        assertThat(sender.count(m)).isEqualTo(before);
        assertThat(jdbc.queryForObject("select count(*) from login_code where mobile_hash = ?", Integer.class, hasher.hash("mobile:" + m.e164()))).isZero();
        // another address is not affected
        api.requestCode(m, TestLogin.randomAddress()).andExpect(status().isAccepted());
    }

    /** Design 14.3 rule 1: a dead code or a wrong id guesses nothing, so it does not use up the limit of honest people. */
    @Test
    void notValidAnswersAreNotCounted() throws Exception {
        MobileNumber m = withCode(true);
        for (int i = 0; i < 30; i++) {
            api.loginWithId(UUID.randomUUID().toString(), m, "123456", "WEB", attacker).andExpect(jsonPath("$.code").value("OTP_NOT_VALID"));
        }
        assertThat(failuresOf(attacker)).isZero();
        useUp(attacker, 19);
        MobileNumber last = withCode(true);
        api.login(last, wrong(last), "WEB", attacker).andExpect(jsonPath("$.code").value("OTP_INCORRECT"));
        api.login(last, wrong(last), "WEB", attacker).andExpect(status().isTooManyRequests());
    }

    /** The waiting time ends when the oldest wrong code leaves the hour; after that the address works again. */
    @Test
    void theHourLimitEndsAfterTheHour() throws Exception {
        useUp(attacker, 20);
        MobileNumber m = withCode(true);
        long wait = ((Number) com.jayway.jsonpath.JsonPath.read(
                api.login(m, wrong(m), "WEB", attacker).andExpect(status().isTooManyRequests()).andReturn().getResponse().getContentAsString(),
                "$.retryAfterSeconds")).longValue();
        assertThat(wait).isBetween(3500L, 3600L);
        clock.advance(Duration.ofSeconds(wait + 1));
        api.requestCode(m, TestLogin.randomAddress()).andExpect(status().isAccepted());
        api.login(m, wrong(m), "WEB", attacker).andExpect(jsonPath("$.code").value("OTP_INCORRECT"));
    }

    /** BR-6 (accepted): at most 60 wrong codes a day, also when no single hour is full. */
    @Test
    void theDayLimitRefusesAfterSixty() throws Exception {
        for (int phase = 0; phase < 3; phase++) {
            useUp(attacker, 20);
            clock.advance(Duration.ofMinutes(61));
        }
        assertThat(failuresOf(attacker)).isEqualTo(60);
        // the hour is empty now, the day is full
        MobileNumber m = withCode(true);
        long wait = ((Number) com.jayway.jsonpath.JsonPath.read(
                api.login(m, wrong(m), "WEB", attacker).andExpect(status().isTooManyRequests())
                        .andExpect(jsonPath("$.code").value("TOO_MANY_WRONG_CODES")).andReturn().getResponse().getContentAsString(),
                "$.retryAfterSeconds")).longValue();
        assertThat(wait).isBetween(Duration.ofHours(20).toSeconds(), Duration.ofHours(22).toSeconds());
        api.requestCode(m, attacker).andExpect(status().isTooManyRequests());
        clock.advance(Duration.ofSeconds(wait + 1));
        MobileNumber again = withCode(true);
        api.login(again, wrong(again), "WEB", attacker).andExpect(jsonPath("$.code").value("OTP_INCORRECT"));
    }

    /** The limit holds for parallel wrong codes: of 40 at the same moment, exactly 20 are counted and 20 are refused. */
    @Test
    void parallelWrongCodesCannotGoOverTheLimit() throws Exception {
        List<MobileNumber> numbers = new ArrayList<>();
        for (int i = 0; i < 8; i++) {
            numbers.add(withCode(i % 2 == 0));
        }
        ExecutorService pool = Executors.newFixedThreadPool(8);
        try {
            java.util.concurrent.CountDownLatch start = new java.util.concurrent.CountDownLatch(1);
            List<Future<Integer>> results = new ArrayList<>();
            for (int i = 0; i < 40; i++) {
                MobileNumber m = numbers.get(i % 8);
                String code = wrong(m);
                Callable<Integer> task = () -> {
                    start.await();
                    return api.login(m, code, "WEB", attacker).andReturn().getResponse().getStatus();
                };
                results.add(pool.submit(task));
            }
            start.countDown();
            int counted = 0;
            int refused = 0;
            for (Future<Integer> r : results) {
                int s = r.get();
                if (s == 400) {
                    counted++;
                } else if (s == 429) {
                    refused++;
                }
            }
            assertThat(counted).isEqualTo(20);
            assertThat(refused).isEqualTo(20);
            assertThat(failuresOf(attacker)).isEqualTo(20);
        } finally {
            pool.shutdownNow();
        }
    }

    /** Design 14.3 rule 5: LOGIN_FAILED holds the keyed hash of the address and never the address. */
    @Test
    void theAuditRowHoldsTheAddressHashAndNotTheAddress() throws Exception {
        MobileNumber m = withCode(true);
        api.login(m, wrong(m), "WEB", attacker).andExpect(jsonPath("$.code").value("OTP_INCORRECT"));
        List<String> details = jdbc.queryForList("select detail::text from audit_log where action = 'LOGIN_FAILED' and detail::text like ?",
                String.class, "%" + addressHash(attacker) + "%");
        assertThat(details).hasSize(1);
        assertThat(details.get(0)).doesNotContain(attacker).doesNotContain(m.e164().substring(3));
        assertThat(jdbc.queryForList("select detail::text from audit_log where action = 'LOGIN_FAILED' and detail is not null", String.class))
                .allSatisfy(d -> assertThat(d).doesNotContain(attacker));
        assertThat(jdbc.queryForObject("select count(*) from login_failure where address_hash = ?", Integer.class, attacker)).isZero();
    }

    /** The clean-up job removes wrong-code records after 48 hours and keeps newer ones. */
    @Test
    void theCleanUpJobDeletesOldWrongCodeRecords() {
        String oldHash = hasher.hash("address:old-" + UUID.randomUUID());
        String newHash = hasher.hash("address:new-" + UUID.randomUUID());
        store.insertFailure(oldHash, clock.instant().minus(Duration.ofHours(49)));
        store.insertFailure(newHash, clock.instant().minus(Duration.ofHours(47)));
        new AuthCleanupJob(store, sessionStore, actionTries, knownDevices, operatorPasses, operatorWarnings, clock).run();
        assertThat(jdbc.queryForObject("select count(*) from login_failure where address_hash = ?", Integer.class, oldHash)).isZero();
        assertThat(jdbc.queryForObject("select count(*) from login_failure where address_hash = ?", Integer.class, newHash)).isEqualTo(1);
    }

    /** Design 14.3 rule 6: one WARN line an hour from 100 wrong codes; numbers only. */
    @Test
    void manyWrongCodesInTheSystemWriteOneWarningAnHourWithNoPersonalData(CapturedOutput output) {
        List<String> hashes = new ArrayList<>();
        for (int i = 0; i < props.wrongCodesWarnDay(); i++) {
            String h = hasher.hash("address:warn-" + UUID.randomUUID());
            hashes.add(h);
            store.insertFailure(h, clock.instant());
        }
        WrongCodeWatch watch = new WrongCodeWatch(store, props, clock);
        String line = "Many wrong login codes: ";
        int before = count(output.getAll(), line);
        watch.afterWrongCode();
        watch.afterWrongCode();
        assertThat(count(output.getAll(), line)).isEqualTo(before + 1);
        clock.advance(Duration.ofMinutes(59));
        watch.afterWrongCode();
        assertThat(count(output.getAll(), line)).isEqualTo(before + 1);
        clock.advance(Duration.ofMinutes(2));
        watch.afterWrongCode();
        assertThat(count(output.getAll(), line)).isEqualTo(before + 2);
        // the clock jumps back: a last time in the future counts as "never"
        clock.reset();
        watch.afterWrongCode();
        assertThat(count(output.getAll(), line)).isEqualTo(before + 3);
        assertThat(output.getAll()).containsPattern("Many wrong login codes: \\d+ in 24 hours from \\d+ addresses");
        for (String h : hashes) {
            assertThat(output.getAll()).doesNotContain(h);
        }
    }

    private static int count(String text, String part) {
        return text.split(java.util.regex.Pattern.quote(part), -1).length - 1;
    }
}
