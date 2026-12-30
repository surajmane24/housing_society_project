package com.hsp.auth;

import static org.assertj.core.api.Assertions.assertThat;

import com.hsp.auth.service.HmacHasher;
import com.hsp.common.contact.MobileNumber;
import com.hsp.common.security.Role;
import com.hsp.common.testsupport.AbstractIntegrationTest;
import com.hsp.common.testsupport.AuthApi;
import com.hsp.common.testsupport.OwnerJdbc;
import com.hsp.common.testsupport.RecordingLoginCodeSender;
import com.hsp.common.testsupport.TestLogin;
import com.hsp.common.testsupport.TestPeople;
import com.hsp.people.entity.MemberStatus;
import com.hsp.society.entity.Society;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.TestPropertySource;

/**
 * F-025 AC-4.3, method of design 7.2: 50 requests to warm up, then 200 of each kind in turn (unknown, registered without an address, registered),
 * each with its own number and network address, while every mail takes 3 seconds. The figures are in the log and in the dev notes. The proof without a
 * clock is {@code SameAnswerIT}.
 */
@TestPropertySource(properties = {"hsp.auth.async-send=true", "hsp.notification.email.limits.login-per-day=100000"})
class AnswerTimeIT extends AbstractIntegrationTest {

    private static final int WARM_UP = 50;
    private static final int EACH = 200;

    @Autowired AuthApi api;
    @Autowired TestLogin login;
    @Autowired RecordingLoginCodeSender sender;
    @Autowired HmacHasher hasher;
    final JdbcTemplate owner = OwnerJdbc.template();

    @AfterEach
    void clean() {
        sender.reset();
        owner.update("delete from mail_daily_count");
    }

    private MobileNumber number(int kind, Society society) {
        MobileNumber m = TestLogin.randomMobile();
        if (kind > 0) {
            var member = login.member(society, m, "Asha Test", Set.of(Role.OWNER), MemberStatus.ACTIVE);
            if (kind == 1) {
                TestPeople.withoutAddress(owner, member.getPersonId());
            }
        }
        return m;
    }

    private long nanos(MobileNumber m) throws Exception {
        String address = TestLogin.randomAddress();
        long start = System.nanoTime();
        var result = api.requestCode(m, address);
        long taken = System.nanoTime() - start;
        assertThat(result.andReturn().getResponse().getStatus()).isEqualTo(202);
        return taken;
    }

    @Test
    void theThreeKindsTakeTheSameTimeWhileTheMailServerIsSlow() throws Exception {
        Society society = login.society();
        List<List<MobileNumber>> numbers = List.of(new ArrayList<>(), new ArrayList<>(), new ArrayList<>());
        for (int i = 0; i < EACH; i++) {
            for (int kind = 0; kind < 3; kind++) {
                numbers.get(kind).add(number(kind, society));
            }
        }
        sender.delay(3000);
        for (int i = 0; i < WARM_UP; i++) {
            nanos(number(i % 3, society));
        }
        List<List<Long>> times = List.of(new ArrayList<>(), new ArrayList<>(), new ArrayList<>());
        for (int i = 0; i < EACH; i++) {
            for (int kind = 0; kind < 3; kind++) {
                times.get(kind).add(nanos(numbers.get(kind).get(i)));
            }
        }
        Map<Integer, String> names = Map.of(0, "unknown", 1, "no address", 2, "registered");
        double[] medians = new double[3];
        for (int kind = 0; kind < 3; kind++) {
            Collections.sort(times.get(kind));
            medians[kind] = times.get(kind).get(EACH / 2) / 1e6;
            System.out.printf("AnswerTimeIT: %s, %d requests, median %.1f ms, 95 %% under %.1f ms, longest %.1f ms%n", names.get(kind), EACH, medians[kind],
                    times.get(kind).get(EACH * 95 / 100) / 1e6, times.get(kind).get(EACH - 1) / 1e6);
            assertThat(times.get(kind).get(EACH - 1) / 1e6).as(names.get(kind) + ": every answer under 1 second").isLessThan(1000);
        }
        double smallest = Math.min(medians[0], Math.min(medians[1], medians[2]));
        double largest = Math.max(medians[0], Math.max(medians[1], medians[2]));
        assertThat(largest - smallest).as("the medians differ by less than 20 ms or 10 %%").isLessThan(Math.max(20, largest * 0.1));
    }

    // ---- B-089, B-090, B-095 (AC-B089.6)

    private static final int EACH_WAY = 100;

    /** One way to ask: registered or not, with a text of marks or a pass, before the limits of the number or when they are used up. */
    private enum Way {
        UNKNOWN(202), UNKNOWN_FIVE_MARKS(202), REGISTERED(202), REGISTERED_FIVE_MARKS(202), REGISTERED_OWN_MARK(202), REGISTERED_PASS(202),
        LIMIT_UNKNOWN(429), LIMIT_UNKNOWN_FIVE_MARKS(429), LIMIT_REGISTERED(429), LIMIT_REGISTERED_FIVE_MARKS(429), LIMIT_REGISTERED_PASS_ELSEWHERE(429);

        final int status;

        Way(int status) {
            this.status = status;
        }
    }

    private record Ask(MobileNumber mobile, String address, AuthApi.Device device) {}

    private Ask prepare(Way way, Society society, String fourForeign) {
        MobileNumber m = TestLogin.randomMobile();
        String address = TestLogin.randomAddress();
        UUID person = way.name().contains("UNKNOWN") ? null : login.member(society, m, "Asha Test", Set.of(Role.OWNER), MemberStatus.ACTIVE).getPersonId();
        String fifth = "Z".repeat(43);
        if (way == Way.REGISTERED_OWN_MARK) {
            fifth = UUID.randomUUID().toString().replace("-", "") + "Mark_of_him";
            owner.update("insert into known_device (id, mark_hash, mobile_hash, person_id, client, created_at, last_login_at) values (?, ?, ?, ?, 'WEB', now(), now())", UUID.randomUUID(),
                    hasher.hash("device:" + fifth), hasher.mobileHash(m), person);
        }
        if (way.name().contains("PASS")) {
            owner.update("insert into operator_pass (id, mobile_hash, address_hash, person_id, created_at, expires_at) values (?, ?, ?, ?, now(), now() + interval '30 minutes')", UUID.randomUUID(),
                    hasher.mobileHash(m), hasher.networkHash(way == Way.REGISTERED_PASS ? address : TestLogin.randomAddress()), person);
        }
        if (way.status == 429) {
            owner.update("insert into login_code (id, mobile_hash, address_hash, code_hash, deliverable, attempts, created_at, expires_at) select gen_random_uuid(), ?, ?, ?, false, 0,"
                    + " now() - interval '70 minutes', now() - interval '60 minutes' from generate_series(1, 10)", hasher.mobileHash(m), hasher.networkHash(TestLogin.randomAddress()), hasher.hash("x"));
        }
        return new Ask(m, address, way.name().contains("MARK") ? AuthApi.Device.phone(fourForeign + "." + fifth) : AuthApi.Device.UNKNOWN);
    }

    /** The accepted ones among themselves and the refused ones among themselves; what they do before the answer is compared in {@code SameAnswerIT}. */
    @Test
    void marksAndAnOpenPassDoNotChangeTheTime() throws Exception {
        Society society = login.society();
        String fourForeign = String.join(".", "W".repeat(43), "X".repeat(43), "Y".repeat(43), "V".repeat(43));
        Map<Way, List<Ask>> asks = new EnumMap<>(Way.class);
        Map<Way, List<Long>> times = new EnumMap<>(Way.class);
        for (Way way : Way.values()) {
            asks.put(way, new ArrayList<>());
            times.put(way, new ArrayList<>());
            for (int i = 0; i < EACH_WAY + 5; i++) {
                asks.get(way).add(prepare(way, society, fourForeign));
            }
        }
        sender.delay(3000);
        for (int i = 0; i < EACH_WAY + 5; i++) {
            for (Way way : Way.values()) {
                Ask ask = asks.get(way).get(i);
                long start = System.nanoTime();
                var result = api.requestCode(ask.mobile().e164(), ask.address(), ask.device());
                long taken = System.nanoTime() - start;
                assertThat(result.andReturn().getResponse().getStatus()).as(way.name()).isEqualTo(way.status);
                if (i >= 5) { // the first five of each kind warm up
                    times.get(way).add(taken);
                }
            }
        }
        for (int status : List.of(202, 429)) {
            List<Double> medians = new ArrayList<>();
            for (Way way : Way.values()) {
                if (way.status == status) {
                    Collections.sort(times.get(way));
                    medians.add(times.get(way).get(EACH_WAY / 2) / 1e6);
                    System.out.printf("AnswerTimeIT: %s, %d requests, median %.1f ms, 95 %% under %.1f ms%n", way, EACH_WAY, medians.getLast(), times.get(way).get(EACH_WAY * 95 / 100) / 1e6);
                }
            }
            double largest = Collections.max(medians);
            assertThat(largest - Collections.min(medians)).as("the medians of the answers " + status + " differ by less than 20 ms or 10 %%").isLessThan(Math.max(20, largest * 0.1));
        }
    }
}
