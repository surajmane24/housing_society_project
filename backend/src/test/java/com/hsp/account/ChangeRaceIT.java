package com.hsp.account;

import static org.assertj.core.api.Assertions.assertThat;

import com.hsp.auth.service.HmacHasher;
import com.hsp.common.contact.EmailAddress;
import com.hsp.common.contact.MobileNumber;
import com.hsp.common.db.AdvisoryLock;
import com.hsp.common.security.Role;
import com.hsp.common.testsupport.TestLogin;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import com.hsp.people.entity.Member;
import com.hsp.people.entity.MemberStatus;
import com.jayway.jsonpath.JsonPath;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.LockSupport;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * F-025 design 7.2 "race" (AC-3.4, 8.6, 9.4): a change of the login address against an open code and against a login. Whatever comes first, a code that went
 * to the old mailbox opens nothing after the change, and nobody waits for the other for ever.
 */
@ExtendWith(OutputCaptureExtension.class)
class ChangeRaceIT extends AccountTestBase {

    private static final int ROUNDS = 200;

    @Autowired AdvisoryLock locks;
    @Autowired HmacHasher hasher;
    @Autowired TransactionTemplate tx;

    /** A Society Admin and a person of the same society; new ones for every round, because codes and changes are limited per person. */
    private record Pair(LoggedIn admin, Member person) {
        MobileNumber number() {
            return person.getPerson().getMobile();
        }
    }

    private Pair pair() {
        // B-113: a change is refused without a place for its message. These rounds are more changes than one installation has places in three days
        owner.update("delete from mail_daily_count where mail_class = 'CHANGED'");
        LoggedIn admin = login.active(Set.of(Role.SOCIETY_ADMIN));
        return new Pair(admin, login.member(admin.society(), Set.of(Role.OWNER), MemberStatus.ACTIVE));
    }

    private String addressOf(Pair p) {
        return owner.queryForObject("select email from person where id = ?", String.class, p.person().getPersonId());
    }

    private int openSessions(Pair p) {
        return owner.queryForObject("select count(*) from login_session where person_id = ? and ended_at is null", Integer.class, p.person().getPersonId());
    }

    /** The Society Admin saves until his page was up to date: a login that was quicker raises the version of the person. */
    private void change(Pair p, String address) throws Exception {
        UUID id = p.person().getId();
        for (int i = 0; i < 5; i++) {
            long version = owner.queryForObject("select version from society_member where id = ?", Long.class, id);
            MockHttpServletResponse answer = adminSets(p.admin(), id, address, version).andReturn().getResponse();
            if (answer.getStatus() == 200) {
                return;
            }
            assertThat(answer.getContentAsString()).contains("CONCURRENT_MODIFICATION");
        }
        throw new AssertionError("The address could not be changed in five tries");
    }

    private MockHttpServletResponse logIn(Pair p, String requestId, String code) throws Exception {
        return auth.loginWithId(requestId, p.number(), code, "WEB", TestLogin.randomAddress()).andReturn().getResponse();
    }

    /** The change takes longer to reach the lock than a login, so {@code one} starts up to 25 ms later: every order happens. */
    private void together(ExecutorService pool, Callable<?> one, Callable<?> other) throws Exception {
        CyclicBarrier barrier = new CyclicBarrier(2);
        List<Future<?>> running = new ArrayList<>();
        for (Callable<?> c : List.of(one, other)) {
            long wait = c == one ? ThreadLocalRandom.current().nextLong(25_000_000) : 0;
            running.add(pool.submit(() -> {
                barrier.await();
                LockSupport.parkNanos(wait);
                return c.call();
            }));
        }
        for (Future<?> f : running) {
            f.get();
        }
    }

    @Test
    void aCodeFromBeforeTheChangeOpensNothingAlsoWhenTheOldAddressComesBack() throws Exception {
        for (int round = 0; round < ROUNDS; round++) {
            Pair p = pair();
            String old = addressOf(p);
            auth.requestCode(p.number(), TestLogin.randomAddress());
            String code = loginCodes.lastCodeTo(old).orElseThrow();
            change(p, fresh("new"));
            if (round % 2 == 1) {
                change(p, old);
            }
            MockHttpServletResponse answer = logIn(p, auth.lastRequestId(p.number()), code);
            assertThat(answer.getStatus()).as("round " + round).isEqualTo(400);
            assertThat(answer.getContentAsString()).contains("OTP_NOT_VALID");
            assertThat(openSessions(p)).isZero();
        }
    }

    @Test
    void aChangeWhileACodeIsBeingMadeLeavesNoGoodCodeInTheOldMailbox() throws Exception {
        int toOld = 0;
        int toNew = 0;
        int cancelled = 0;
        try (ExecutorService pool = Executors.newFixedThreadPool(2)) {
            for (int round = 0; round < ROUNDS; round++) {
                Pair p = pair();
                String old = addressOf(p);
                String fresh = fresh("new");
                if (round % 2 == 0) {
                    changeBeforeTheCodeIsArmed(pool, p, old, fresh, round % 4 == 0);
                    assertThat(loginCodes.mailsTo(old)).as("round " + round + ": a cancelled code is not mailed").isEmpty();
                    assertThat(loginCodes.mailsTo(fresh)).isEmpty();
                    assertThat(openSessions(p)).isZero();
                    cancelled++;
                    continue;
                }
                together(pool, () -> auth.requestCode(p.number(), TestLogin.randomAddress()), () -> {
                    change(p, fresh);
                    return null;
                });
                String requestId = auth.lastRequestId(p.number());
                Optional<String> inTheOld = loginCodes.lastCodeTo(old);
                Optional<String> inTheNew = loginCodes.lastCodeTo(fresh);
                assertThat(inTheOld.isPresent() && inTheNew.isPresent()).as("one code goes to one mailbox").isFalse();
                if (inTheOld.isPresent()) {
                    toOld++;
                    assertThat(logIn(p, requestId, inTheOld.get()).getStatus()).as("round " + round).isEqualTo(400);
                    assertThat(openSessions(p)).isZero();
                }
                if (inTheNew.isPresent()) {
                    toNew++;
                    assertThat(logIn(p, requestId, inTheNew.get()).getStatus()).as("round " + round).isEqualTo(200);
                }
            }
        }
        System.out.println("ChangeRaceIT request: old mailbox " + toOld + ", new mailbox " + toNew + ", cancelled before the mail " + cancelled);
    }

    /**
     * The look-up of the person is over and the code is not armed yet: the resolve stage waits for the lock of the mailbox, which this test holds until
     * the change is saved. {@code andBack}: the old address is there again before the stage goes on.
     */
    private void changeBeforeTheCodeIsArmed(ExecutorService pool, Pair p, String old, String fresh, boolean andBack) throws Exception {
        CountDownLatch held = new CountDownLatch(1);
        CountDownLatch changed = new CountDownLatch(1);
        try (ExecutorService holder = Executors.newSingleThreadExecutor()) {
            Future<?> lock = holder.submit(() -> tx.executeWithoutResult(status -> {
                locks.lock("mail-address:" + hasher.hash(EmailAddress.hashKey(old)));
                held.countDown();
                try {
                    changed.await(30, TimeUnit.SECONDS);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
            }));
            try {
                held.await();
                Future<?> request = pool.submit(() -> auth.requestCode(p.number(), TestLogin.randomAddress()));
                long until = System.nanoTime() + Duration.ofSeconds(10).toNanos();
                while (owner.queryForObject("select count(*) from pg_locks where locktype = 'advisory' and not granted", Integer.class) == 0) {
                    assertThat(System.nanoTime()).as("the resolve stage waits").isLessThan(until);
                    Thread.sleep(2);
                }
                change(p, fresh);
                if (andBack) {
                    change(p, old);
                }
                changed.countDown();
                request.get(30, TimeUnit.SECONDS);
            } finally {
                changed.countDown();
            }
            lock.get();
        }
    }

    @Test
    void aLoginAndAChangeByTheSocietyAdminLeaveNoSessionFromTheOldMailbox(CapturedOutput output) throws Exception {
        int start = output.getAll().length();
        int loggedIn = 0;
        try (ExecutorService pool = Executors.newFixedThreadPool(2)) {
            for (int round = 0; round < ROUNDS; round++) {
                Pair p = pair();
                auth.requestCode(p.number(), TestLogin.randomAddress());
                String code = loginCodes.lastCodeTo(addressOf(p)).orElseThrow();
                String requestId = auth.lastRequestId(p.number());
                String fresh = fresh("new");
                int[] status = new int[1];
                together(pool, () -> status[0] = logIn(p, requestId, code).getStatus(), () -> {
                    change(p, fresh);
                    return null;
                });
                loggedIn += status[0] == 200 ? 1 : 0;
                assertThat(status[0]).as("round " + round).isIn(200, 400);
                assertThat(openSessions(p)).as("round " + round + ", login " + status[0]).isZero();
                assertThat(addressOf(p)).isEqualTo(fresh);
            }
        }
        assertNoDeadlock(output, start);
        System.out.println("ChangeRaceIT login against change by the admin: the login was first in " + loggedIn + " of " + ROUNDS);
    }

    @Test
    void aLoginAndTheOwnChangeLeaveOnlyTheSessionOfTheChange(CapturedOutput output) throws Exception {
        int start = output.getAll().length();
        try (ExecutorService pool = Executors.newFixedThreadPool(2)) {
            for (int round = 0; round < 50; round++) {
                LoggedIn me = login.active(Set.of(Role.OWNER));
                Pair p = new Pair(null, me.member());
                String fresh = fresh("new");
                String newCode = upToTheNewCode(me, fresh);
                auth.requestCode(p.number(), TestLogin.randomAddress());
                String code = loginCodes.lastCodeTo(addressOf(p)).orElseThrow();
                String requestId = auth.lastRequestId(p.number());
                together(pool, () -> logIn(p, requestId, code), () -> {
                    MockHttpServletResponse answer = finish(me, fresh, newCode).andReturn().getResponse();
                    assertThat(answer.getStatus()).as(answer.getContentAsString()).isEqualTo(200);
                    assertThat((String) JsonPath.read(answer.getContentAsString(), "$.email")).isEqualTo(fresh);
                    return null;
                });
                assertThat(owner.queryForList("select id from login_session where person_id = ? and ended_at is null", UUID.class, me.person().getId()))
                        .as("round " + round).containsExactly(me.sessionId());
            }
        }
        assertNoDeadlock(output, start);
    }

    private static void assertNoDeadlock(CapturedOutput output, int start) {
        assertThat(output.getAll().substring(start)).doesNotContain("40P01").doesNotContainIgnoringCase("deadlock detected");
    }
}
