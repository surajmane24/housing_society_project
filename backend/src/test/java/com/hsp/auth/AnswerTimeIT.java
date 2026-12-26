package com.hsp.auth;

import static org.assertj.core.api.Assertions.assertThat;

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
import java.util.List;
import java.util.Map;
import java.util.Set;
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
}
