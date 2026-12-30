package com.hsp.notification;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.hsp.account.service.AccountNotificationTypes;
import com.hsp.common.contact.EmailAddress;
import com.hsp.common.error.HspException;
import com.hsp.common.security.Role;
import com.hsp.common.tenancy.SocietyContext;
import com.hsp.common.testsupport.AbstractIntegrationTest;
import com.hsp.common.testsupport.MutableClock;
import com.hsp.common.testsupport.OwnerJdbc;
import com.hsp.common.testsupport.TestLogin;
import com.hsp.common.time.BusinessTime;
import com.hsp.notification.api.ChannelSender.SendResult;
import com.hsp.notification.api.DeliveryReason;
import com.hsp.notification.api.NotificationRequest;
import com.hsp.notification.api.NotificationService;
import com.hsp.notification.api.NotificationTypeDefinition;
import com.hsp.notification.api.RecipientRule;
import com.hsp.notification.api.Value;
import com.hsp.notification.delivery.DeliveryWorker;
import com.hsp.notification.service.NotificationCleanupJob;
import com.hsp.notification.store.NotificationStore;
import com.hsp.people.entity.Member;
import com.hsp.people.entity.MemberStatus;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicBoolean;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.config.AutowireCapableBeanFactory;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * B-091 (AC-B091.2, .3), B-113: the message to the mailbox a person had, when its place is one of a later day. It waits for that day and goes out once; without a
 * place on three days it is not even asked for. Its address is gone with the result. B-112: the same when the server stops before the first try. The sender is the recording one; with the real counters and a
 * real mail server: {@code AccountMailLimitSecurityTesterIT}.
 */
@ExtendWith(OutputCaptureExtension.class)
class HeldMailIT extends AbstractIntegrationTest {

    private static final LocalDate DAY = LocalDate.of(2027, 5, 10);

    @Autowired TestLogin login;
    @Autowired NotificationService notifications;
    @Autowired NotificationStore store;
    @Autowired NotificationCleanupJob cleanup;
    @Autowired NotificationTestSupport nts;
    @Autowired TransactionTemplate tx;
    @Autowired MutableClock clock;
    @Autowired JdbcTemplate app;
    @Autowired AutowireCapableBeanFactory beans;
    @Autowired DeliveryWorker worker;
    @Autowired @Qualifier("recordingEmailSender") RecordingSender email;
    final JdbcTemplate owner = OwnerJdbc.template();
    private Member member;
    private UUID society;
    private String to;

    @BeforeEach
    void aPersonAtNoon() {
        email.reset();
        clock.setToday(DAY);
        member = login.member(login.society(), Set.of(Role.OWNER), MemberStatus.ACTIVE);
        society = member.getSocietyId();
        to = "former." + UUID.randomUUID().toString().substring(0, 12) + "@example.in";
    }

    @AfterEach
    void clean() {
        email.reset();
        clock.reset();
        owner.update("delete from held_mail where society_id = ?", society);
        owner.update("delete from notification_request where society_id = ?", society);
    }

    private void tell(Member m, String address) {
        tell(m, address, null);
    }

    private void tell(Member m, String address, Instant sendAfter) {
        SocietyContext.runAs(m.getSocietyId(), () -> tx.execute(s -> notifications.requestNow(NotificationRequest.of(AccountNotificationTypes.LOGIN_EMAIL_CHANGED_OLD)
                .key("t:" + UUID.randomUUID()).recipients(RecipientRule.persons(m.getId())).toAddress(EmailAddress.of(address)).notBefore(sendAfter).value("name", Value.text("Asha Test"))
                .value("society", Value.text("Green Park")).value("when", Value.text("10-May-2027 12:00")).value("by", Value.label("loginemail.by.admin")).build())));
    }

    /** The change is saved and the server stops before the message is tried: whatever would run after the commit does not run. */
    private void tellAndStop(String address) {
        assertThatThrownBy(() -> SocietyContext.runAs(society, () -> tx.executeWithoutResult(s -> {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    throw new IllegalStateException("the server stopped");
                }
            });
            tell(member, address);
        }))).hasMessage("the server stopped");
    }

    /** Its place is one of tomorrow, as the change of an address gets it when today has none ({@code FormerMailboxPlaceIT}). */
    private void hold() {
        tell(member, to, tomorrow());
        assertThat(held()).hasSize(1);
        assertThat(email.calls()).isEmpty();
    }

    /** 00:05 of the next day in India. */
    private Instant tomorrow() {
        return BusinessTime.startOfDay(BusinessTime.today(clock).plusDays(1)).plus(Duration.ofMinutes(5));
    }

    private void at(LocalDate day, LocalTime time) {
        clock.setToday(day);
        clock.advance(Duration.between(LocalTime.NOON, time));
    }

    private List<Map<String, Object>> held() {
        return owner.queryForList("select * from held_mail where society_id = ?", society);
    }

    private Map<String, Object> delivery() {
        return nts.deliveriesOf(member.getId()).getFirst();
    }

    private Instant instant(Object column) {
        return ((java.sql.Timestamp) column).toInstant();
    }

    /** AC-B091.2, .3: 00:05 of the next day in India, not earlier, once; the attempt says why; the text keeps the time of the change. */
    @Test
    void theMessageGoesOutAfterMidnightInIndiaOnce(CapturedOutput output) {
        hold();
        assertThat(delivery()).containsEntry("status", "QUEUED").containsEntry("reason", null).containsEntry("attempt_count", 0);
        assertThat(instant(delivery().get("next_attempt_at"))).isEqualTo(BusinessTime.startOfDay(DAY.plusDays(1)).plus(Duration.ofMinutes(5)));
        assertThat(nts.attemptsOf((UUID) delivery().get("id"))).singleElement().satisfies(a -> assertThat(a).containsEntry("result", "NOT_SENT").containsEntry("reason", "HELD_FOR_NEXT_DAY"));
        for (LocalTime early : List.of(LocalTime.of(18, 0), LocalTime.of(23, 59))) {
            at(DAY, early);
            nts.sendOnly(society);
        }
        at(DAY.plusDays(1), LocalTime.of(0, 1));
        nts.sendOnly(society);
        assertThat(email.calls()).isEmpty();

        at(DAY.plusDays(1), LocalTime.of(0, 6));
        for (int i = 0; i < 3; i++) {
            nts.sendOnly(society);
        }
        assertThat(email.calls()).singleElement().satisfies(m -> {
            assertThat(m.addressOverride().value()).isEqualTo(to);
            assertThat(m.body()).contains("changed on 10-May-2027 12:00 by your Society Admin");
        });
        assertThat(delivery()).containsEntry("status", "SENT").containsEntry("attempt_count", 1);
        assertThat(held()).as("the address is gone").isEmpty();
        assertThat(output.getAll()).doesNotContain(to);
        for (String table : List.of("notification_request", "notification", "delivery", "delivery_attempt")) {
            assertThat(owner.queryForList("select t::text from " + table + " t where society_id = ?", String.class, society)).as(table).isNotEmpty().noneMatch(row -> row.contains(to));
        }
    }

    /** Two servers find the waiting messages at the same moment. */
    @Test
    void twoServersSendEachMessageOnce() throws Exception {
        int messages = 30;
        for (int i = 0; i < messages; i++) {
            tell(member, i + to, tomorrow());
        }
        assertThat(held()).hasSize(messages);
        at(DAY.plusDays(1), LocalTime.of(0, 6));
        email.delay(5);
        CountDownLatch go = new CountDownLatch(1);
        try (ExecutorService servers = Executors.newFixedThreadPool(2)) {
            List<Future<?>> rounds = new ArrayList<>();
            for (int i = 0; i < 2; i++) {
                rounds.add(servers.submit(() -> {
                    go.await();
                    return nts.sendOnly(society);
                }));
            }
            go.countDown();
            for (Future<?> round : rounds) {
                round.get();
            }
        }
        nts.sendOnly(society);
        assertThat(email.calls()).hasSize(messages);
        assertThat(email.calls().stream().map(m -> m.addressOverride().value()).distinct()).hasSize(messages);
        assertThat(nts.deliveriesOf(member.getId())).allSatisfy(d -> assertThat(d).containsEntry("status", "SENT"));
        assertThat(held()).isEmpty();
    }

    /** The mail server does not answer the next day: the usual tries, always to the former address, which stays until the end. */
    @Test
    void aPassingErrorOfTheMailServerLosesNothing() {
        hold();
        at(DAY.plusDays(1), LocalTime.of(0, 6));
        email.answer(SendResult.temporary(DeliveryReason.NO_CONNECTION));
        nts.sendOnly(society);
        assertThat(delivery()).containsEntry("status", "QUEUED").containsEntry("attempt_count", 1);
        assertThat(held()).hasSize(1);
        at(DAY.plusDays(1), LocalTime.of(0, 8));
        nts.sendOnly(society);
        assertThat(email.calls()).hasSize(2).allSatisfy(m -> assertThat(m.addressOverride().value()).isEqualTo(to));
        assertThat(delivery()).containsEntry("status", "SENT");
        assertThat(held()).isEmpty();
    }

    /** The server stopped while it was sending: the mail may have gone out, so it is never sent again, and the address is gone. */
    @Test
    void aServerThatStopsWhileSendingNeverSendsTwice() {
        hold();
        at(DAY.plusDays(1), LocalTime.of(0, 6));
        Instant now = clock.instant();
        var claimed = SocietyContext.runAs(society, () -> tx.execute(s -> store.claimDeliveries(now, now.plus(Duration.ofMinutes(2)).truncatedTo(ChronoUnit.MICROS), 10, "server-a")));
        assertThat(claimed).singleElement().satisfies(c -> {
            assertThat(c.held().toAddress()).isEqualTo(to);
            assertThat(c + " " + c.held()).doesNotContain(to);
        });
        nts.sendOnly(society);
        assertThat(email.calls()).as("the other server has it").isEmpty();
        clock.advance(Duration.ofMinutes(3));
        nts.sendOnly(society);
        assertThat(delivery()).containsEntry("status", "FAILED").containsEntry("reason", "INTERRUPTED");
        assertThat(held()).isEmpty();
        assertThat(email.calls()).isEmpty();
    }

    /** The server stopped before the send began (no free thread): back in the queue, still waiting. */
    @Test
    void aMessageThatWasNotStartedKeepsWaiting() {
        hold();
        at(DAY.plusDays(1), LocalTime.of(0, 6));
        Instant now = clock.instant();
        Instant lease = now.plus(Duration.ofMinutes(2)).truncatedTo(ChronoUnit.MICROS);
        SocietyContext.runAs(society, () -> tx.executeWithoutResult(s -> {
            var c = store.claimDeliveries(now, lease, 10, "server-a").getFirst();
            assertThat(store.requeueNotStarted(c.id(), c.attemptId(), lease, now, "server-a")).isTrue();
        }));
        assertThat(held()).hasSize(1);
        nts.sendOnly(society);
        assertThat(email.calls()).singleElement().satisfies(m -> assertThat(m.addressOverride().value()).isEqualTo(to));
        assertThat(held()).isEmpty();
    }

    /** B-113 (D-41): no place today and on the next two days: there is nothing that could wait and end as Skipped; the change is refused before anything is written. */
    @Test
    void withoutAPlaceOnThreeDaysNothingIsAskedFor() {
        for (int day = 0; day < 3; day++) {
            owner.update("insert into mail_daily_count (day, mail_class, scope_id, sent) values (?, 'CHANGED', ?, 1000)", DAY.plusDays(day), society);
        }
        try {
            assertThatThrownBy(() -> SocietyContext.runAs(society, () -> tx.execute(s -> notifications.bookFormerAddressMail()))).isInstanceOfSatisfying(HspException.class, e ->
                    assertThat(e.properties()).containsEntry("limit", "account-mail").containsEntry("retryAt", BusinessTime.startOfDay(DAY.plusDays(1)).toString()));
            assertThat(nts.deliveriesOf(member.getId())).isEmpty();
            assertThat(held()).isEmpty();
            assertThat(owner.queryForObject("select count(*) from mail_daily_count where day >= ? and mail_class = 'CHANGED' and scope_id = ?", Integer.class, DAY, new UUID(0, 0)))
                    .as("the places of the installation were given back").isZero();
        } finally {
            owner.update("delete from mail_daily_count where day >= ?", DAY);
        }
    }

    /** The server was off for days: a message that is too old does not go out any more, a younger one does. */
    @Test
    void aServerThatWasOffSendsOnlyWhatIsNotTooOld() {
        hold();
        at(DAY.plusDays(2), LocalTime.of(20, 0));
        String younger = "x" + to;
        tell(member, younger, tomorrow());
        at(DAY.plusDays(4), LocalTime.of(9, 0));
        nts.sendOnly(society);
        assertThat(email.calls()).singleElement().satisfies(m -> assertThat(m.addressOverride().value()).isEqualTo(younger));
        assertThat(nts.deliveriesOf(member.getId())).extracting(d -> d.get("status")).containsExactlyInAnyOrder("SKIPPED", "SENT");
        assertThat(held()).isEmpty();
    }

    /** The daily clean-up does the same without a worker, in all societies; what a server holds at this moment and what is younger stays. */
    @Test
    void theCleanUpEndsWhatWaitedTooLong() {
        clock.reset(); // the clean-up has the clock of the database
        for (String who : List.of("old", "claimed", "young")) {
            tell(member, who + to, tomorrow());
        }
        owner.update("update held_mail set created_at = now() - interval '73 hours' where to_address in (?, ?)", "old" + to, "claimed" + to);
        owner.update("update held_mail set created_at = now() - interval '71 hours' where to_address = ?", "young" + to);
        owner.update("update delivery set claimed_until = now() + interval '1 minute' where id = (select delivery_id from held_mail where to_address = ?)", "claimed" + to);
        UUID old = owner.queryForObject("select delivery_id from held_mail where to_address = ?", UUID.class, "old" + to);
        cleanup.run();
        assertThat(held()).extracting(h -> h.get("to_address")).containsExactlyInAnyOrder("claimed" + to, "young" + to);
        assertThat(owner.queryForMap("select status, reason, finished_at is not null as finished from delivery where id = ?", old)).containsEntry("status", "SKIPPED")
                .containsEntry("reason", "DAILY_EMAIL_LIMIT").containsEntry("finished", true);
        assertThat(owner.queryForObject("select count(*) from delivery where recipient_member_id = ? and status = 'QUEUED'", Integer.class, member.getId())).isEqualTo(2);
    }

    /** ADR-012: another society reads and removes nothing, and nobody can send a waiting message somewhere else. */
    @Test
    void theAddressBelongsToItsSocietyAndCannotBeChanged() {
        hold();
        UUID other = login.society().getId();
        SocietyContext.runAs(other, () -> tx.executeWithoutResult(s -> {
            assertThat(app.queryForObject("select count(*) from held_mail", Integer.class)).isZero();
            assertThat(app.update("delete from held_mail")).isZero();
        }));
        SocietyContext.runAs(society, () -> tx.executeWithoutResult(s -> assertThat(app.queryForObject("select count(*) from held_mail", Integer.class)).isEqualTo(1)));
        for (String sql : List.of("update held_mail set to_address = 'x@example.in'", "update held_mail set created_at = now()", "truncate held_mail")) {
            assertThatThrownBy(() -> SocietyContext.runAs(society, () -> tx.executeWithoutResult(s -> app.update(sql)))).as(sql).rootCause().hasMessageContaining("permission denied");
        }
        // an old request goes with everything that belongs to it, also the address
        owner.update("delete from notification_request where society_id = ?", society);
        assertThat(held()).isEmpty();
    }

    /** B-112 (AC-B112.2): two servers start again at the same moment and find messages that were never tried. */
    @Test
    void messagesThatWereNeverTriedGoOutOnceWithTwoServers() throws Exception {
        int messages = 30;
        for (int i = 0; i < messages; i++) {
            tellAndStop(i + to);
        }
        assertThat(held()).hasSize(messages);
        assertThat(email.calls()).isEmpty();
        email.delay(5);
        CountDownLatch go = new CountDownLatch(1);
        try (ExecutorService servers = Executors.newFixedThreadPool(2)) {
            List<Future<?>> rounds = new ArrayList<>();
            for (int i = 0; i < 2; i++) {
                rounds.add(servers.submit(() -> {
                    go.await();
                    return nts.sendOnly(society);
                }));
            }
            go.countDown();
            for (Future<?> round : rounds) {
                round.get();
            }
        }
        nts.sendOnly(society);
        assertThat(email.calls()).hasSize(messages);
        assertThat(email.calls().stream().map(m -> m.addressOverride().value()).distinct()).hasSize(messages);
        assertThat(held()).isEmpty();
    }

    /** B-112 (AC-B112.2): the server that made the change and a round of another one want to send the message at the same moment, many times. */
    @Test
    void theFirstTryAndARoundOfAnotherServerNeverSendTwice() throws Exception {
        int messages = 40;
        AtomicBoolean done = new AtomicBoolean();
        try (ExecutorService other = Executors.newSingleThreadExecutor()) {
            Future<?> rounds = other.submit(() -> {
                while (!done.get()) {
                    nts.sendOnly(society);
                }
            });
            try {
                for (int i = 0; i < messages; i++) {
                    tell(member, i + to);
                }
            } finally {
                done.set(true);
            }
            rounds.get();
        }
        nts.sendOnly(society);
        assertThat(email.calls().stream().map(m -> m.addressOverride().value()).distinct()).hasSize(messages);
        assertThat(email.calls()).hasSize(messages);
        assertThat(nts.deliveriesOf(member.getId())).allSatisfy(d -> assertThat(d).containsEntry("status", "SENT").containsEntry("attempt_count", 1));
        assertThat(held()).isEmpty();
    }

    /** B-112, B-113: the place of the message is one of the next day. A first try leaves it until then. */
    @Test
    void theFirstTryLeavesAMessageThatWaitsAlready() {
        hold();
        nts.sendOnly(society);
        UUID notification = (UUID) delivery().get("notification_id");
        assertThat(SocietyContext.runAs(society, () -> worker.sendIfDue(notification, "server-a"))).isZero();
        assertThat(email.calls()).isEmpty();
        assertThat(nts.attemptsOf((UUID) delivery().get("id"))).singleElement().satisfies(a -> assertThat(a).containsEntry("reason", "HELD_FOR_NEXT_DAY"));
        at(DAY.plusDays(1), LocalTime.of(0, 6));
        assertThat(SocietyContext.runAs(society, () -> worker.sendIfDue(notification, "server-a"))).isEqualTo(1);
        assertThat(email.calls()).hasSize(1);
        assertThat(held()).isEmpty();
    }

    /** B-112 (AC-B112.1): the server is stopping and takes no new send any more. Nothing reached the mail server, so the next start sends the message. */
    @Test
    void aServerThatIsStoppingGivesTheMessageBack() {
        tellAndStop(to);
        DeliveryWorker stopping = beans.createBean(DeliveryWorker.class);
        beans.destroyBean(stopping);
        SocietyContext.runAs(society, stopping::sendDue);
        assertThat(email.calls()).isEmpty();
        assertThat(delivery()).containsEntry("status", "QUEUED").containsEntry("attempt_count", 0).containsEntry("claimed_until", null);
        assertThat(held()).hasSize(1);
        nts.sendOnly(society);
        assertThat(email.calls()).singleElement().satisfies(m -> assertThat(m.addressOverride().value()).isEqualTo(to));
        assertThat(delivery()).containsEntry("status", "SENT");
        assertThat(held()).isEmpty();
    }

    /** B-112 (AC-B112.3): the address is gone with the result, whatever it is. Interrupted and Skipped are in the tests above. */
    @Test
    void theAddressIsGoneWithEveryResultOfTheFirstTry(CapturedOutput output) {
        tell(member, to);
        assertThat(held()).as("sent").isEmpty();
        email.answer(SendResult.permanent(DeliveryReason.ADDRESS_REFUSED));
        tell(member, "refused" + to);
        assertThat(held()).as("refused").isEmpty();
        email.failWith(new IllegalStateException("not expected, for " + to));
        tell(member, "broken" + to);
        assertThat(held()).as("an error of the sender").isEmpty();
        assertThat(nts.deliveriesOf(member.getId())).extracting(d -> d.get("status") + " " + d.get("reason"))
                .containsExactlyInAnyOrder("SENT null", "FAILED ADDRESS_REFUSED", "FAILED PROVIDER_ERROR");
        assertThat(email.calls()).as("none is tried again").hasSize(3);
        assertThat(output.getAll()).doesNotContain(to);
    }

    /** No e-mail is set up: the message is over with the change, so no address is kept for it. */
    @Test
    void withoutEmailNoAddressIsKept() {
        email.setUp(false);
        tell(member, to);
        assertThat(delivery()).containsEntry("status", "SKIPPED").containsEntry("reason", "NOT_SET_UP");
        assertThat(held()).isEmpty();
    }

    /** Only a message with an address of its own and without a secret can wait: the worker sends the stored text. */
    @Test
    void aCodeCanNeverWait() {
        for (NotificationTypeDefinition.Builder wrong : List.of(type().addressFromRequest().anyStatus().transientValues(), type().addressFromRequest(), type().anyStatus())) {
            assertThatThrownBy(() -> wrong.formerAddressMail().build()).isInstanceOf(IllegalArgumentException.class).hasMessageContaining("can wait only");
        }
        assertThat(type().addressFromRequest().anyStatus().formerAddressMail().build().mailClass()).isEqualTo(com.hsp.notification.api.MailClass.CHANGED);
    }

    private static NotificationTypeDefinition.Builder type() {
        return NotificationTypeDefinition.of("TEST_X", "ACCOUNT").channels(com.hsp.notification.api.Channel.EMAIL);
    }
}
