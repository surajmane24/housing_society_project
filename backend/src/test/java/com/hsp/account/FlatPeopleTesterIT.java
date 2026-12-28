package com.hsp.account;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.common.security.Role;
import com.hsp.common.testsupport.TestLogin;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import com.hsp.common.time.BusinessTime;
import com.hsp.flat.FlatApi;
import com.hsp.people.entity.Member;
import com.hsp.people.entity.MemberStatus;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

/** Re-check after gate G-2, B-116 (AC-B116.1 to .4): the count of a Society Admin after requests that name several people, in random mixtures and many at the same moment. */
@Timeout(240)
class FlatPeopleTesterIT extends AccountTestBase {

    /** As many as the database connections of one server, so that none is left over for a moment. */
    private static final int AT_ONCE = 20;

    /** One flat with an owner, and what its Society Admin has done so far. */
    private final class Office {
        final LoggedIn admin = login.active(Set.of(Role.SOCIETY_ADMIN));
        final FlatApi api = new FlatApi(mvc);
        final String flat;
        final String used = login.member(admin.society(), Set.of(Role.OWNER), MemberStatus.ACTIVE).getPerson().getMobile().e164();
        final long version;

        Office() throws Exception {
            flat = api.flat(admin, api.wing(admin, "A"), "1");
            Member first = login.member(admin.society(), Set.of(Role.OWNER), MemberStatus.ACTIVE);
            api.post(admin, "/api/v1/flats/" + flat + "/owners", "{\"person\":" + FlatApi.existing(first.getId()) + ",\"ownerSince\":\"2019-01-01\",\"flatVersion\":" + api.flatVersion(admin, flat)
                    + "}").andExpect(status().isCreated());
            version = api.flatVersion(admin, flat);
        }

        int tenancy(List<String> people) throws Exception {
            return api.post(admin, "/api/v1/flats/" + flat + "/tenancy", "{\"tenants\":[" + String.join(",", people) + "],\"primaryIndex\":0,\"movedInOn\":\"" + BusinessTime.today(clock)
                    + "\",\"flatVersion\":" + version + "}").andReturn().getResponse().getStatus();
        }

        int counted() {
            return owner.queryForObject("select count(*) from action_attempt where member_id = ? and action = 'PEOPLE_ADMIN'", Integer.class, admin.member().getId());
        }

        int records() {
            return owner.queryForObject("select count(*) from audit_log where action = 'ADMIN_ACTION_REFUSED' and target_id = ?", Integer.class, admin.member().getId());
        }
    }

    private static String someone() {
        return FlatApi.newPerson("Omkar Test", TestLogin.randomMobile().e164());
    }

    /** New people, people of the society and one refused number in a random order: exactly the new ones up to and with the refused one count. */
    @Test
    void onlyThePeopleWhoWereLookedAtCount() throws Exception {
        Random random = new Random(116);
        for (int round = 0; round < 12; round++) {
            Office office = new Office();
            int count = 0;
            for (int request = 0; request < 4; request++) {
                List<String> people = new ArrayList<>();
                int looked = 0;
                int size = 1 + random.nextInt(5);
                int refused = random.nextInt(size);
                for (int i = 0; i < size; i++) {
                    if (i == refused) {
                        people.add(FlatApi.newPerson("Omkar Test", office.used));
                        looked++;
                    } else if (random.nextInt(3) == 0) {
                        people.add(FlatApi.existing(login.member(office.admin.society(), Set.of(Role.OWNER), MemberStatus.ACTIVE).getId()));
                    } else {
                        people.add(someone());
                        looked += i < refused ? 1 : 0;
                    }
                }
                assertThat(office.tenancy(people)).isEqualTo(409);
                count += looked;
                assertThat(office.counted()).as("round " + round + ", request " + request + ": " + people).isEqualTo(count);
                assertThat(office.records()).isEqualTo(request + 1);
            }
        }
    }

    private List<Integer> together(List<Callable<Integer>> calls) throws Exception {
        CyclicBarrier go = new CyclicBarrier(calls.size());
        List<Integer> answers = new ArrayList<>();
        try (var pool = Executors.newFixedThreadPool(calls.size())) {
            for (Future<Integer> f : pool.invokeAll(calls.stream().<Callable<Integer>>map(c -> () -> {
                go.await();
                return c.call();
            }).toList())) {
                answers.add(f.get());
            }
        }
        return answers;
    }

    /** As many refused requests at the same moment as there are connections, one for each of many Society Admins: every person counts, and nobody waits long. */
    @Test
    void refusedRequestsOfManyAdminsAtTheSameMomentAreAllCounted() throws Exception {
        List<Office> offices = new ArrayList<>();
        for (int i = 0; i < AT_ONCE; i++) {
            offices.add(new Office());
        }
        for (int round = 1; round <= 3; round++) {
            long start = System.nanoTime();
            List<Integer> answers = together(offices.stream().<Callable<Integer>>map(o -> () -> o.tenancy(List.of(someone(), someone(), FlatApi.newPerson("Omkar Test", o.used)))).toList());
            long seconds = (System.nanoTime() - start) / 1_000_000_000;
            System.out.println("TESTER many admins: round " + round + ", " + seconds + " s, counted " + offices.stream().map(Office::counted).toList());
            assertThat(answers).containsOnly(409);
            int expected = 3 * round;
            assertThat(offices).extracting(Office::counted).as("round " + round + ", " + seconds + " s").containsOnly(expected);
            assertThat(seconds).as("seconds").isLessThan(20);
        }
    }

    /** One Society Admin alone, twice as many refused requests as there are connections: he comes to his limit, and somebody of another society is answered at once meanwhile. */
    @Test
    void refusedRequestsOfOneAdminHoldUpNobodyElse() throws Exception {
        Office office = new Office();
        LoggedIn other = login.active(Set.of(Role.OWNER));
        List<Callable<Integer>> calls = new ArrayList<>(java.util.stream.Stream.<Callable<Integer>>generate(() -> () -> office.tenancy(List.of(someone(), FlatApi.newPerson("Omkar Test", office.used))))
                .limit(2 * AT_ONCE).toList());
        java.util.concurrent.atomic.AtomicLong waited = new java.util.concurrent.atomic.AtomicLong();
        calls.add(() -> {
            for (int i = 0; i < 40; i++) {
                long start = System.nanoTime();
                assertThat(me(other).andReturn().getResponse().getStatus()).isEqualTo(200);
                waited.accumulateAndGet((System.nanoTime() - start) / 1_000_000, Math::max);
                Thread.sleep(50);
            }
            return 409;
        });
        long start = System.nanoTime();
        List<Integer> answers = together(calls);
        long seconds = (System.nanoTime() - start) / 1_000_000_000;
        System.out.println("TESTER one admin: " + seconds + " s, counted " + office.counted() + ", other waited ms " + waited + ", answers "
                + answers.stream().collect(java.util.stream.Collectors.groupingBy(a -> a, java.util.stream.Collectors.counting())));
        assertThat(answers).containsAnyOf(409).doesNotContain(500, 503);
        assertThat(office.counted()).as("he is at his limit after " + seconds + " s").isGreaterThanOrEqualTo(50);
        assertThat(waited.get()).as("ms, the longest wait of a person of another society").isLessThan(10_000);
    }
}
