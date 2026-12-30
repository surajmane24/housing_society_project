package com.hsp.account;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.common.security.Role;
import com.hsp.common.testsupport.PressAgain;
import com.hsp.common.testsupport.TestLogin;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import com.hsp.common.time.BusinessTime;
import com.hsp.flat.FlatApi;
import com.hsp.people.entity.Member;
import com.hsp.people.entity.MemberStatus;
import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;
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
            return PressAgain.status(() -> api.post(admin, "/api/v1/flats/" + flat + "/tenancy", "{\"tenants\":[" + String.join(",", people) + "],\"primaryIndex\":0,\"movedInOn\":\"" + BusinessTime.today(clock)
                    + "\",\"flatVersion\":" + version + "}").andReturn().getResponse());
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

    /** Refused, ended by a mistake, ended by the program itself and saved, all at the same moment and each by a Society Admin of his own: everybody's people count once. */
    @Test
    void everyWayToEndAtTheSameMomentCountsOnce() throws Exception {
        List<Office> offices = new ArrayList<>();
        for (int i = 0; i < AT_ONCE; i++) {
            offices.add(new Office());
        }
        List<Office> failing = java.util.stream.IntStream.range(0, AT_ONCE).filter(i -> i % 4 == 2).mapToObj(offices::get).toList();
        String societies = failing.stream().map(o -> "'" + o.admin.society().getId() + "'").collect(java.util.stream.Collectors.joining(","));
        List<Callable<Integer>> calls = new ArrayList<>();
        for (int i = 0; i < AT_ONCE; i++) {
            Office o = offices.get(i);
            String last = switch (i % 4) {
                case 0 -> FlatApi.newPerson("Omkar Test", o.used);
                case 1 -> FlatApi.existing(UUID.randomUUID());
                default -> someone();
            };
            calls.add(() -> o.tenancy(List.of(someone(), someone(), last)));
        }
        owner.execute("create or replace function test_mixed_ends() returns trigger language plpgsql as $$ begin raise exception 'not now'; end $$");
        owner.execute("create trigger test_mixed_ends before insert on tenancy for each row when (new.society_id in (" + societies + ")) execute function test_mixed_ends()");
        List<Integer> answers;
        try {
            answers = together(calls);
        } finally {
            owner.execute("drop trigger test_mixed_ends on tenancy");
            owner.execute("drop function test_mixed_ends()");
        }
        int[] status = {409, 404, 500, 201};
        int[] looked = {3, 2, 3, 3};
        for (int i = 0; i < AT_ONCE; i++) {
            assertThat(answers.get(i)).as("answer " + i).isEqualTo(status[i % 4]);
            assertThat(offices.get(i).counted()).as("counted " + i + ", answer " + status[i % 4]).isEqualTo(looked[i % 4]);
            assertThat(offices.get(i).records()).as("records " + i).isEqualTo(i % 4 == 0 ? 1 : 0);
        }
    }

    /** At the limit all five screens give one answer: for a number of the society, one of another society and a free one. */
    @Test
    void atTheLimitEveryScreenSaysTheSameAboutEveryNumber() throws Exception {
        Office office = new Office();
        String today = BusinessTime.today(clock).toString();
        String url = "/api/v1/flats/" + office.flat;
        assertThat(office.tenancy(List.of(someone()))).isEqualTo(201);
        String tenancy = owner.queryForObject("select id::text from tenancy where flat_id = ?::uuid", String.class, office.flat);
        long tenancyVersion = owner.queryForObject("select version from tenancy where id = ?::uuid", Long.class, tenancy);
        String empty = office.api.flat(office.admin, owner.queryForObject("select wing_id::text from flat where id = ?::uuid", String.class, office.flat), "2");
        Member second = login.member(office.admin.society(), Set.of(Role.OWNER), MemberStatus.ACTIVE);
        office.api.post(office.admin, "/api/v1/flats/" + empty + "/owners", "{\"person\":" + FlatApi.existing(second.getId()) + ",\"ownerSince\":\"2019-01-01\",\"flatVersion\":"
                + office.api.flatVersion(office.admin, empty) + "}").andExpect(status().isCreated());
        String version = ",\"flatVersion\":" + office.api.flatVersion(office.admin, office.flat) + "}";
        String emptyVersion = ",\"flatVersion\":" + office.api.flatVersion(office.admin, empty) + "}";
        owner.update("insert into action_attempt (id, society_id, member_id, action, attempted_at) select gen_random_uuid(), ?, ?, 'PEOPLE_ADMIN', ? from generate_series(1, ?)",
                office.admin.society().getId(), office.admin.member().getId(), Timestamp.from(clock.instant()), 50 - office.counted());
        String foreign = login.active(Set.of(Role.OWNER)).person().getMobile().e164();
        Map<String, Set<String>> answers = new TreeMap<>();
        for (String person : List.of(FlatApi.newPerson("Omkar Test", office.used), FlatApi.newPerson("Omkar Test", foreign), someone())) {
            Map<String, String[]> screens = Map.of(
                    "owner", new String[] {url + "/owners", "{\"person\":" + person + ",\"ownerSince\":\"2020-01-01\"" + version},
                    "transfer", new String[] {url + "/transfer", "{\"date\":\"" + today + "\",\"newOwners\":[" + person + "],\"primaryIndex\":0" + version},
                    "tenancy", new String[] {"/api/v1/flats/" + empty + "/tenancy", "{\"tenants\":[" + person + "],\"primaryIndex\":0,\"movedInOn\":\"" + today + "\"" + emptyVersion},
                    "co-tenant", new String[] {url + "/tenancy/" + tenancy + "/tenants", "{\"person\":" + person + ",\"movedInOn\":\"" + today + "\",\"version\":" + tenancyVersion + "}"},
                    "family", new String[] {url + "/family", "{\"person\":" + person + ",\"household\":\"OWNER\",\"familyRelation\":\"SPOUSE\"}"});
            for (var screen : screens.entrySet()) {
                var answer = office.api.post(office.admin, screen.getValue()[0], screen.getValue()[1]).andExpect(status().isTooManyRequests()).andReturn().getResponse();
                answers.computeIfAbsent(screen.getKey(), s -> new HashSet<>())
                        .add(answer.getContentAsString().replaceAll("[0-9a-f]{8}-[0-9a-f-]{27}", "id").replaceAll("\"retryAfterSeconds\":\\d+", "wait"));
            }
        }
        assertThat(answers).hasSize(5).allSatisfy((screen, said) -> assertThat(said).as(screen).hasSize(1));
        assertThat(office.counted()).isEqualTo(50);
        assertThat(office.records()).isZero();
    }
}
