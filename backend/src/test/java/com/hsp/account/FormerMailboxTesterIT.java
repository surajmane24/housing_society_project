package com.hsp.account;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.common.security.Role;
import com.hsp.common.testsupport.SocietyTurn;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import com.hsp.common.time.DateText;
import com.hsp.common.time.BusinessTime;
import com.hsp.notification.api.ChannelSender.OutgoingMessage;
import com.hsp.notification.api.DeliveryReason;
import java.time.Duration;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.Test;

/** Gate G-2, B-091 and B-112: several changes of one person, midnight in India, and many changes at once while other servers look for work. */
class FormerMailboxTesterIT extends AccountTestBase {

    private static final String TYPE = "LOGIN_EMAIL_CHANGED_OLD";
    private static final LocalDate DAY = LocalDate.of(2027, 6, 14);

    private List<String> kept(LoggedIn person) {
        return owner.queryForList("select to_address from held_mail where society_id = ? order by created_at", String.class, person.society().getId());
    }

    private void noPlaceToday(LoggedIn admin) {
        owner.update("insert into mail_daily_count (day, mail_class, scope_id, sent) values (?, 'CHANGED', ?, 1000)", BusinessTime.today(clock), admin.society().getId());
    }

    /** From noon of the day to this time of the day. */
    private void at(LocalDate day, int hour, int minute) {
        clock.setToday(day);
        clock.advance(Duration.ofMinutes((hour - 12) * 60L + minute));
    }

    /** Three mailboxes in one evening without a place: each former one is told the next day, once, about its own change, whatever the address is now. */
    @Test
    void eachFormerMailboxIsToldAboutItsOwnChange() throws Exception {
        at(DAY, 21, 0);
        LoggedIn admin = login.active(Set.of(Role.SOCIETY_ADMIN));
        LoggedIn person = login.active(admin.society(), Set.of(Role.OWNER));
        String first = addressOf(person);
        String second = fresh("second");
        String third = fresh("third");
        noPlaceToday(admin); // B-113: the place is asked for by the change; it was the sender who found none
        email.noPlace(DeliveryReason.SOCIETY_EMAIL_LIMIT, 3); // the message to each new mailbox
        List<String> times = new java.util.ArrayList<>();
        for (String next : List.of(second, third, first)) {
            times.add(DateText.dateTime(clock.instant()));
            adminSets(sameSession(admin), person, next).andExpect(status().isOk());
            clock.advance(Duration.ofMinutes(17));
        }
        assertThat(kept(person)).containsExactly(first, second, third);
        assertThat(email.calls()).isEmpty();
        at(DAY, 23, 59);
        nts.sendOnly(admin.society().getId());
        assertThat(email.calls()).as("not before midnight").isEmpty();

        at(DAY.plusDays(1), 0, 6);
        nts.sendOnly(admin.society().getId());
        nts.sendOnly(admin.society().getId());
        for (int i = 0; i < 3; i++) {
            List<OutgoingMessage> mails = mailsTo(List.of(first, second, third).get(i), TYPE);
            assertThat(mails).hasSize(1);
            assertThat(mails.getFirst().body()).contains(times.get(i)).doesNotContain("@");
        }
        assertThat(kept(person)).isEmpty();
    }

    /** A change just after midnight in India, while it is still the day before in UTC: the limit of the day before does not count any more, and the next day is the next day in India. */
    @Test
    void theDayIsTheDayInIndia() throws Exception {
        at(DAY, 0, 2);
        assertThat(BusinessTime.today(clock)).isEqualTo(DAY);
        LoggedIn admin = login.active(Set.of(Role.SOCIETY_ADMIN));
        LoggedIn person = login.active(admin.society(), Set.of(Role.OWNER));
        noPlaceToday(admin);
        email.noPlace(DeliveryReason.DAILY_EMAIL_LIMIT, 1); // the message to the new mailbox
        adminSets(admin, person, fresh("night")).andExpect(status().isOk());
        assertThat(kept(person)).hasSize(1);
        assertThat(owner.queryForObject("select d.next_attempt_at from delivery d join held_mail h on h.delivery_id = d.id where h.society_id = ?", java.sql.Timestamp.class,
                admin.society().getId()).toInstant()).isEqualTo(BusinessTime.startOfDay(DAY.plusDays(1)).plus(Duration.ofMinutes(5)));
        at(DAY, 6, 0); // the day has begun in UTC as well
        nts.sendOnly(admin.society().getId());
        assertThat(email.calls()).isEmpty();
        at(DAY.plusDays(1), 0, 6);
        nts.sendOnly(admin.society().getId());
        assertThat(mailsTo(addressOf(person), TYPE)).hasSize(1);
    }

    /** Eight admins change eight people at the same moment while two other servers look for work without a pause: each former mailbox gets one message. */
    @Test
    void manyChangesAtOnce() throws Exception {
        LoggedIn admin = login.active(Set.of(Role.SOCIETY_ADMIN));
        UUID society = admin.society().getId();
        List<LoggedIn> admins = java.util.stream.IntStream.range(0, 8).mapToObj(i -> login.active(admin.society(), Set.of(Role.SOCIETY_ADMIN))).toList();
        List<LoggedIn> people = java.util.stream.IntStream.range(0, 8).mapToObj(i -> login.active(admin.society(), Set.of(Role.OWNER))).toList();
        email.delay(15);
        var stop = new java.util.concurrent.atomic.AtomicBoolean();
        try (var servers = Executors.newFixedThreadPool(2); var callers = Executors.newFixedThreadPool(8)) {
            List<Future<?>> rounds = java.util.stream.IntStream.range(0, 2).<Future<?>>mapToObj(i -> servers.submit(() -> {
                while (!stop.get()) {
                    nts.sendOnly(society);
                }
            })).toList();
            try {
                List<Callable<Integer>> calls = java.util.stream.IntStream.range(0, 8).<Callable<Integer>>mapToObj(i -> () ->
                        SocietyTurn.untilItsTurn(() -> adminSets(admins.get(i), people.get(i), fresh("many")).andReturn().getResponse())).toList();
                for (Future<Integer> f : callers.invokeAll(calls)) {
                    assertThat(f.get()).isEqualTo(200);
                }
            } finally {
                stop.set(true);
            }
            for (Future<?> round : rounds) {
                round.get();
            }
        }
        nts.sendOnly(society);
        // B-113: more changes on one day than the share of a society: the others have their place on the next day
        at(BusinessTime.today(clock).plusDays(1), 0, 6);
        nts.sendOnly(society);
        for (LoggedIn person : people) {
            assertThat(mailsTo(addressOf(person), TYPE)).hasSize(1);
        }
        assertThat(kept(admin)).isEmpty();
        assertThat(owner.queryForList("select distinct d.status || d.attempt_count from delivery d join notification n on n.id = d.notification_id where n.type = ? and d.society_id = ?",
                String.class, TYPE, society)).containsExactly("SENT1");
    }
}
