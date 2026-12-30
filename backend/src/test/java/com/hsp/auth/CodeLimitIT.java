package com.hsp.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.auth.service.HmacHasher;
import com.hsp.common.contact.MobileNumber;
import com.hsp.common.security.Role;
import com.hsp.common.testsupport.AbstractIntegrationTest;
import com.hsp.common.testsupport.AuthApi;
import com.hsp.common.testsupport.MutableClock;
import com.hsp.common.testsupport.OwnerJdbc;
import com.hsp.common.testsupport.RecordingLoginCodeSender;
import com.hsp.common.testsupport.TestLogin;
import com.hsp.people.entity.MemberStatus;
import java.sql.Timestamp;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * F-025 US-12, code requests (AC-12.1, 12.2, 12.5; design 5.9): one network address gets only a part of the codes of a number. The older limits are in
 * {@code LoginCodeIT}, the wrong codes in {@code WrongCodeLimitIT}. Every test has its own numbers and addresses.
 */
class CodeLimitIT extends AbstractIntegrationTest {

    @Autowired AuthApi api;
    @Autowired TestLogin login;
    @Autowired RecordingLoginCodeSender sender;
    @Autowired MutableClock clock;
    @Autowired HmacHasher hasher;
    final JdbcTemplate owner = OwnerJdbc.template();

    private String stranger;
    private MobileNumber person;

    @BeforeEach
    void setUp() {
        stranger = TestLogin.randomAddress();
        person = TestLogin.randomMobile();
        login.member(login.society(), person, "Asha Test", Set.of(Role.OWNER), MemberStatus.ACTIVE);
    }

    @AfterEach
    void reset() {
        clock.reset();
    }

    /** An older accepted request, as this or another server stored it. */
    private void asked(MobileNumber m, String address, Duration ago) {
        Timestamp at = Timestamp.from(clock.instant().minus(ago));
        owner.update("insert into login_code (id, mobile_hash, address_hash, code_hash, deliverable, attempts, created_at, expires_at) values (?, ?, ?, ?, false, 0, ?, ?)",
                UUID.randomUUID(), hasher.mobileHash(m), addressHash(address), hasher.hash("x" + UUID.randomUUID()), at, at);
    }

    private String addressHash(String address) {
        return hasher.hash("address:" + HmacHasher.addressKey(address));
    }

    private int stored(MobileNumber m) {
        return owner.queryForObject("select count(*) from login_code where mobile_hash = ?", Integer.class, hasher.mobileHash(m));
    }

    /** AC-12.2: the fourth request of an hour from one address is refused; the person at another address still gets his codes. */
    @Test
    void oneAddressGetsThreeCodesOfANumberInAnHour() throws Exception {
        for (int i = 0; i < 3; i++) {
            api.requestCode(person, stranger).andExpect(status().isAccepted());
            clock.advance(Duration.ofSeconds(61));
        }
        api.requestCode(person, stranger).andExpect(status().isTooManyRequests()).andExpect(jsonPath("$.code").value("RATE_LIMITED"))
                .andExpect(jsonPath("$.retryAfterSeconds").value(3600 - 3 * 61));
        assertThat(stored(person)).as("a refused request is not stored").isEqualTo(3);
        api.requestCode(person, TestLogin.randomAddress()).andExpect(status().isAccepted());
        // the address is not blocked: it can ask for another number
        api.requestCode(TestLogin.randomMobile(), stranger).andExpect(status().isAccepted());
        clock.advance(Duration.ofSeconds(3600 - 3 * 61 + 1));
        api.requestCode(person, stranger).andExpect(status().isAccepted());
    }

    /** AC-12.2: however long one address goes on, it uses 5 of the 10 requests of a day; the other 5 are left for the person. */
    @Test
    void oneAddressCannotUseUpTheDayOfANumber() throws Exception {
        int accepted = 0;
        for (int hour = 0; hour < 5; hour++) {
            for (int i = 0; i < 4; i++) {
                if (api.requestCode(person, stranger).andReturn().getResponse().getStatus() == 202) {
                    accepted++;
                }
                clock.advance(Duration.ofSeconds(61));
            }
            clock.advance(Duration.ofMinutes(60));
        }
        assertThat(accepted).isEqualTo(5);
        assertThat(stored(person)).isEqualTo(5);
        String home = TestLogin.randomAddress();
        String office = TestLogin.randomAddress();
        for (String own : List.of(home, home, home, office, office)) {
            api.requestCode(person, own).andExpect(status().isAccepted());
            clock.advance(Duration.ofSeconds(61));
        }
        assertThat(sender.count(person)).as("ten code mails").isEqualTo(10);
        clock.advance(Duration.ofMinutes(60));
        api.requestCode(person, TestLogin.randomAddress()).andExpect(status().isTooManyRequests()); // AC-12.1: ten in a day
    }

    /** One home has a whole IPv6 network of 64 bits and could change its address with every request. */
    @Test
    void theAddressesOfOneIpv6NetworkCountTogether() throws Exception {
        String net = "2001:db8:" + Integer.toHexString((int) (Math.random() * 0xffff)) + ":" + Integer.toHexString((int) (Math.random() * 0xffff));
        for (int i = 1; i <= 3; i++) {
            api.requestCode(person, net + "::" + i).andExpect(status().isAccepted());
            clock.advance(Duration.ofSeconds(61));
        }
        api.requestCode(person, net + "::99").andExpect(status().isTooManyRequests());
    }

    /** AC-12.5: the refusal is the same for a registered and an unknown number, for each of the limits, apart from the seconds. */
    @Test
    void everyRefusalIsTheSameForKnownAndUnknownNumbers() throws Exception {
        List<List<String>> all = new ArrayList<>();
        for (boolean known : new boolean[] {true, false}) {
            List<String> answers = new ArrayList<>();
            for (int limit = 0; limit < 5; limit++) {
                MobileNumber m = TestLogin.randomMobile();
                if (known) {
                    login.member(login.society(), m, "Asha Test", Set.of(Role.OWNER), MemberStatus.ACTIVE);
                }
                String from = TestLogin.randomAddress();
                switch (limit) {
                    case 0 -> asked(m, TestLogin.randomAddress(), Duration.ofSeconds(20)); // 60 seconds apart
                    case 1 -> times(5, () -> asked(m, TestLogin.randomAddress(), Duration.ofMinutes(30)));
                    case 2 -> times(10, () -> asked(m, TestLogin.randomAddress(), Duration.ofHours(5)));
                    case 3 -> times(3, () -> asked(m, from, Duration.ofMinutes(30)));
                    default -> times(5, () -> asked(m, from, Duration.ofHours(5)));
                }
                var response = api.requestCode(m, from).andExpect(status().isTooManyRequests()).andReturn().getResponse();
                String seconds = response.getHeader("Retry-After");
                long expected = List.of(40L, 1800L, 19L * 3600, 1800L, 19L * 3600).get(limit);
                assertThat(Long.parseLong(seconds)).as("limit " + limit).isBetween(expected - 5, expected);
                answers.add(response.getContentAsString().replaceAll("\"requestId\":\"[^\"]*\"", "ID").replace(seconds, "N"));
            }
            all.add(answers);
        }
        assertThat(all.get(0)).isEqualTo(all.get(1));
        assertThat(all.get(0)).as("nor does it say which limit it was").containsOnly(all.get(0).getFirst());
    }

    private static void times(int n, Runnable r) {
        for (int i = 0; i < n; i++) {
            r.run();
        }
    }
}
