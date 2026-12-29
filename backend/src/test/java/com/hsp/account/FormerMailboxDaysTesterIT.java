package com.hsp.account;

import static org.assertj.core.api.Assertions.assertThat;

import com.hsp.common.security.Role;
import com.hsp.common.testsupport.SocietyTurn;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import com.hsp.common.time.BusinessTime;
import com.hsp.notification.api.ChannelSender.SendResult;
import com.hsp.notification.api.DeliveryReason;
import java.time.Duration;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

/** Re-check after gate G-2, B-113 and B-114: changes at the same moment and at random times over several days, with two servers and a mail server that fails now and then. */
@Timeout(240)
class FormerMailboxDaysTesterIT extends AccountTestBase {

    private static final String TYPE = "LOGIN_EMAIL_CHANGED_OLD";
    private static final UUID ALL = new UUID(0, 0);
    private static final LocalDate DAY = LocalDate.of(2027, 6, 14);
    private static final int SHARE = 5;

    @BeforeEach
    void manySocieties() {
        at(DAY, 9, 0);
        for (int i = 0; i < 9; i++) {
            login.society(); // the share of one society is the smallest
        }
    }

    private void at(LocalDate day, int hour, int minute) {
        clock.setToday(day);
        clock.advance(Duration.ofMinutes((hour - 12) * 60L + minute));
    }

    private int places(LocalDate day, UUID scope) {
        return owner.queryForObject("select coalesce(sum(sent), 0) from mail_daily_count where mail_class = 'CHANGED' and day = ? and scope_id = ?", Integer.class, day, scope);
    }

    private int waiting(UUID society) {
        return owner.queryForObject("select count(*) from held_mail where society_id = ?", Integer.class, society);
    }

    private int changes(UUID society) {
        return owner.queryForObject("select count(*) from audit_log where society_id = ? and action = 'EMAIL_CHANGED'", Integer.class, society);
    }

    private LoggedIn resident(LoggedIn admin) {
        return login.active(admin.society(), Set.of(Role.OWNER));
    }

    /** AC-B113.2 to .4: 24 changes of one society at the same moment, half of them by a Society Admin and half by the person: 15 have a place, 5 on each day, the others left nothing. */
    @Test
    void ofManyChangesAtOnceOnlyThoseWithAPlaceAreMade() throws Exception {
        LoggedIn admin = login.active(Set.of(Role.SOCIETY_ADMIN));
        UUID society = admin.society().getId();
        List<LoggedIn> people = new ArrayList<>();
        List<Callable<Integer>> calls = new ArrayList<>();
        for (int i = 0; i < 24; i++) {
            LoggedIn person = resident(admin);
            LoggedIn by = login.active(admin.society(), Set.of(Role.SOCIETY_ADMIN));
            String next = fresh("n" + i);
            String code = i % 2 == 0 ? null : upToTheNewCode(person, next);
            owner.update("delete from mail_daily_count where mail_class = 'ACCOUNT'"); // the codes have places of their own
            people.add(person);
            calls.add(() -> SocietyTurn.untilItsTurn(() -> (code == null ? adminSets(by, person, next) : finish(person, next, code)).andReturn().getResponse()));
        }
        List<Integer> answers = new ArrayList<>();
        try (var pool = Executors.newFixedThreadPool(12)) {
            for (Future<Integer> f : pool.invokeAll(calls)) {
                answers.add(f.get());
            }
        }
        assertThat(answers).containsOnly(200, 429);
        assertThat(answers.stream().filter(a -> a == 200)).hasSize(3 * SHARE);
        assertThat(changes(society)).isEqualTo(3 * SHARE);
        for (int d = 0; d < 3; d++) {
            assertThat(places(DAY.plusDays(d), society)).isEqualTo(SHARE);
            assertThat(places(DAY.plusDays(d), ALL)).isEqualTo(SHARE);
        }
        assertThat(waiting(society)).as("today's are sent").isEqualTo(2 * SHARE);
        for (int d = 1; d < 4; d++) {
            at(DAY.plusDays(d), 0, 6);
            nts.sendOnly(society);
        }
        for (int i = 0; i < people.size(); i++) {
            LoggedIn person = people.get(i);
            boolean made = answers.get(i) == 200;
            assertThat(mailsTo(addressOf(person), TYPE)).as("person " + i).hasSize(made ? 1 : 0);
            assertThat(storedAddress(person).equals(addressOf(person))).isEqualTo(!made);
            assertThat(owner.queryForObject("select count(*) from notification n join notification_request r on r.id = n.request_id where n.society_id = ? and n.type like 'LOGIN_EMAIL_CHANGED%'"
                    + " and exists (select 1 from delivery d where d.notification_id = n.id and d.recipient_member_id = ?)", Integer.class, society, person.member().getId()) > 0).isEqualTo(made);
        }
        assertThat(waiting(society)).isZero();
    }

    /**
     * AC-B113.3, .4, AC-B114.1, .4: eight days of changes at random times, two servers that look for work at the same moment, and a mail server that cannot be
     * reached for every fourth try. As many places as accepted changes, each mailbox told exactly once, and none of the tries takes a place.
     */
    @Test
    void eightDaysWithAMailServerThatFailsNowAndThen() throws Exception {
        Random random = new Random(113);
        LoggedIn admin = login.active(Set.of(Role.SOCIETY_ADMIN));
        UUID society = admin.society().getId();
        List<LoggedIn> people = new ArrayList<>();
        for (int i = 0; i < 5; i++) {
            people.add(resident(admin));
        }
        List<String> told = new ArrayList<>();
        int refused = 0;
        try (var servers = Executors.newFixedThreadPool(2)) {
            for (int d = 0; d < 8; d++) {
                for (int minute = 1 + random.nextInt(20); minute < 24 * 60; minute += 60 + random.nextInt(150)) {
                    at(DAY.plusDays(d), minute / 60, minute % 60);
                    // the clock stands still while they send: a jump of an hour during a send would look like a server that is gone
                    for (Future<Integer> round : servers.invokeAll(java.util.Collections.<Callable<Integer>>nCopies(2, () -> nts.sendOnly(society)))) {
                        round.get();
                    }
                    if (d >= 5) {
                        continue;
                    }
                    LoggedIn person = people.get(random.nextInt(people.size()));
                    String old = storedAddress(person);
                    if (random.nextInt(4) == 0) {
                        email.answer(SendResult.temporary(DeliveryReason.NO_CONNECTION));
                    }
                    int status = adminSets(sameSession(admin), person, fresh("d" + d)).andReturn().getResponse().getStatus();
                    assertThat(status).isIn(200, 429);
                    assertThat(storedAddress(person).equals(old)).isEqualTo(status == 429);
                    if (status == 200) {
                        told.add(old);
                    } else {
                        refused++;
                    }
                    owner.update("delete from action_attempt where society_id = ?", society); // the limit of a Society Admin is not the subject here
                }
            }
        }
        clock.advance(Duration.ofHours(3));
        nts.sendOnly(society);
        assertThat(refused).as("the days are full now and then").isPositive();
        int booked = 0;
        for (int d = 0; d < 10; d++) {
            assertThat(places(DAY.plusDays(d), society)).as("day " + d).isLessThanOrEqualTo(SHARE).isEqualTo(places(DAY.plusDays(d), ALL));
            booked += places(DAY.plusDays(d), society);
        }
        assertThat(booked).as("one place for each accepted change").isEqualTo(told.size());
        List<Map<String, Object>> all = owner.queryForList("select d.status, (select count(*) from delivery_attempt a where a.delivery_id = d.id and a.result = 'ACCEPTED') as accepted"
                + " from delivery d join notification n on n.id = d.notification_id where n.type = ? and d.society_id = ?", TYPE, society);
        assertThat(all).hasSize(told.size()).allSatisfy(m -> assertThat(m).containsEntry("status", "SENT").containsEntry("accepted", 1L));
        assertThat(told).allSatisfy(mailbox -> assertThat(mailsTo(mailbox, TYPE)).as("told").isNotEmpty());
        assertThat(waiting(society)).isZero();
    }
}
