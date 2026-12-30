package com.hsp.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.auth.service.HmacHasher;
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
import java.time.Instant;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpServletResponse;

/**
 * Gate G-2, B-089, B-111 (AC-B089.6, AC-B111.1, .2): two days of a registered number and of one that nobody has, side by side. Strangers ask for both at the same
 * moments; the owner of the registered one asks and logs in between, with a mark or with a pass. The general codes of the two are kept the same, so every
 * answer to a stranger must be the same, whatever the owner did. {@code SameAnswerIT} compares single states; this one the way from each state to the next.
 */
class StrangerNoticesNothingTesterIT extends AbstractIntegrationTest {

    private static final Pattern WAIT = Pattern.compile("\"retryAfterSeconds\":(\\d+)");

    @Autowired AuthApi api;
    @Autowired TestLogin login;
    @Autowired RecordingLoginCodeSender sender;
    @Autowired MutableClock clock;
    @Autowired HmacHasher hasher;
    final JdbcTemplate owner = OwnerJdbc.template();

    private MobileNumber number;
    private MobileNumber nobody;
    private Member member;

    @AfterEach
    void reset() {
        clock.reset();
        sender.reset();
        owner.update("delete from mail_daily_count");
    }

    private record Answer(int status, long seconds) {}

    private Answer ask(MobileNumber m, String address, Device device) throws Exception {
        MockHttpServletResponse r = api.requestCode(m.e164(), address, device).andReturn().getResponse();
        Matcher w = WAIT.matcher(r.getContentAsString());
        return new Answer(r.getStatus(), w.find() ? Long.parseLong(w.group(1)) : 0);
    }

    private int codes(MobileNumber m, boolean reserve) {
        return owner.queryForObject("select count(*) from login_code where mobile_hash = ? and reserve = ?", Integer.class, hasher.mobileHash(m), reserve);
    }

    private Instant lastCode() {
        List<Timestamp> last = owner.queryForList("select max(created_at) from login_code where mobile_hash = ?", Timestamp.class, hasher.mobileHash(number));
        return last.getFirst() == null ? Instant.EPOCH : last.getFirst().toInstant();
    }

    private void pass(String address) {
        Timestamp now = Timestamp.from(clock.instant());
        owner.update("delete from operator_pass where mobile_hash = ?", hasher.mobileHash(number));
        owner.update("insert into operator_pass (id, mobile_hash, address_hash, person_id, created_at, expires_at) values (?, ?, ?, ?, ?, ?::timestamptz + interval '30 minutes')",
                UUID.randomUUID(), hasher.mobileHash(number), hasher.networkHash(address), member.getPersonId(), now, now);
    }

    /** A general code of the owner is one that anybody could have asked for: the other number gets the same one, from the same address. */
    private void mirror(int generalBefore) {
        if (codes(number, false) > generalBefore) {
            owner.update("insert into login_code (id, mobile_hash, address_hash, code_hash, deliverable, attempts, created_at, expires_at, reserve)"
                    + " select gen_random_uuid(), ?, address_hash, code_hash, false, 0, created_at, expires_at, false from login_code where mobile_hash = ? order by created_at desc limit 1",
                    hasher.mobileHash(nobody), hasher.mobileHash(number));
        }
    }

    @ParameterizedTest
    @CsvSource({"1,mark", "2,mark", "3,pass", "4,pass"})
    void twoDaysSideBySide(long seed, String knownBy) throws Exception {
        Random random = new Random(seed);
        number = TestLogin.randomMobile();
        nobody = TestLogin.randomMobile();
        member = login.member(login.society(), number, "Asha Test", Set.of(Role.OWNER), MemberStatus.ACTIVE);
        String home = TestLogin.randomAddress();
        // his first login: the only general code that both numbers do not share is copied like every other
        api.requestCode(number.e164(), home, Device.UNKNOWN).andExpect(status().isAccepted());
        String mark = JsonPath.read(api.login(number, sender.lastCode(number).orElseThrow(), "MOBILE").andExpect(status().isOk()).andReturn().getResponse().getContentAsString(),
                "$.deviceMark");
        mirror(0);
        int soonAfterTheReserve = 0;
        int accepted = 0;
        int refused = 0;
        Instant lastReserve = Instant.EPOCH;
        for (int step = 0; step < 260; step++) {
            clock.advance(Duration.ofSeconds(random.nextInt(10) < 6 ? 5 + random.nextInt(50) : 120 + random.nextInt(2400)));
            if (random.nextInt(4) == 0) {
                Device device = Device.UNKNOWN;
                if (knownBy.equals("mark")) {
                    device = Device.phone(mark);
                } else {
                    pass(home);
                }
                Instant last = lastCode();
                int general = codes(number, false);
                int reserve = codes(number, true);
                Answer own = ask(number, home, device);
                if (Duration.between(last, clock.instant()).toSeconds() < 59) {
                    assertThat(own.status()).as("a known request waits after a code of any kind").isEqualTo(429);
                }
                if (own.status() == 202) {
                    mirror(general);
                    lastReserve = codes(number, true) > reserve ? clock.instant() : lastReserve;
                    if (random.nextBoolean()) {
                        api.login(number, sender.lastCode(number).orElseThrow(), "MOBILE", device).andExpect(status().isOk());
                    }
                }
                clock.advance(Duration.ofSeconds(3 + random.nextInt(50)));
            }
            String address = TestLogin.randomAddress();
            boolean first = random.nextBoolean();
            Answer a = ask(first ? number : nobody, address, Device.UNKNOWN);
            Answer b = ask(first ? nobody : number, address, Device.UNKNOWN);
            assertThat(a.status()).as("step " + step).isEqualTo(b.status());
            assertThat(a.seconds()).as("step " + step).isBetween(b.seconds() - 3, b.seconds() + 3);
            assertThat(codes(number, false)).as("general codes, step " + step).isEqualTo(codes(nobody, false));
            soonAfterTheReserve += Duration.between(lastReserve, clock.instant()).toSeconds() < 58 ? 1 : 0;
            accepted += a.status() == 202 ? 1 : 0;
            refused += a.status() == 429 ? 1 : 0;
        }
        assertThat(soonAfterTheReserve).as("strangers who asked within the minute after a code from the reserve").isPositive();
        assertThat(accepted).isGreaterThan(8);
        assertThat(refused).isGreaterThan(50);
        assertThat(codes(number, true)).isPositive();
        assertThat(codes(nobody, true)).isZero();
    }
}
