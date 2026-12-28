package com.hsp.account;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.account.service.PersonLoginEmailService;
import com.hsp.common.contact.EmailAddress;
import com.hsp.common.security.Role;
import com.hsp.common.tenancy.SocietyContext;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import com.hsp.common.time.DateText;
import com.hsp.notification.api.ChannelSender.SendResult;
import com.hsp.notification.api.DeliveryReason;
import com.hsp.notification.service.NotificationsRequested;
import com.hsp.notification.store.NotificationStore;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.context.ApplicationListener;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.context.PayloadApplicationEvent;
import org.springframework.core.Ordered;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * B-112: the message to the mailbox a person had is stored with the change, on each of the three ways that change a login address, so a server that stops
 * loses nothing and nothing is sent twice. The days without a place are in {@code HeldMailIT}.
 */
@ExtendWith(OutputCaptureExtension.class)
class FormerMailboxIT extends AccountTestBase {

    private static final String TYPE = "LOGIN_EMAIL_CHANGED_OLD";
    /** The pauses between the tries of a message to a former mailbox (B-114, D-42). */
    private static final List<Duration> WAITS = List.of(Duration.ofMinutes(1), Duration.ofMinutes(5), Duration.ofMinutes(30), Duration.ofHours(2), Duration.ofHours(6),
            Duration.ofHours(12), Duration.ofHours(24), Duration.ofHours(24));

    @Autowired PersonLoginEmailService byOperator;
    @Autowired NotificationStore store;
    @Autowired ConfigurableApplicationContext context;
    @Autowired TransactionTemplate tx;

    private interface Change {
        void make() throws Exception;
    }

    /** One of the three ways, ready up to its last step. */
    private Change change(String way, LoggedIn admin, LoggedIn person, String address) throws Exception {
        if (way.equals("self")) {
            String code = upToTheNewCode(person, address);
            return () -> finish(person, address, code).andExpect(status().isOk());
        }
        return way.equals("admin") ? () -> adminSets(admin, person, address).andExpect(status().isOk())
                : () -> SocietyContext.runAs(person.society().getId(), () -> byOperator.changeByOperator(person.person().getMobile(), EmailAddress.of(address)));
    }

    /** The server ends right after the change is saved: nothing that runs after a commit runs any more, and nobody gets an answer. */
    private void theServerStopsAfterTheCommit(Change change) {
        ApplicationListener<PayloadApplicationEvent<NotificationsRequested>> stop = new ApplicationListener<>() {
            @Override
            public void onApplicationEvent(PayloadApplicationEvent<NotificationsRequested> event) {
                TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                    @Override
                    public int getOrder() {
                        return Ordered.HIGHEST_PRECEDENCE;
                    }

                    @Override
                    public void afterCommit() {
                        throw new IllegalStateException("the server stopped");
                    }
                });
            }
        };
        context.addApplicationListener(stop);
        try {
            assertThat(catchThrowable(change::make)).as("nobody gets the usual answer").isNotNull();
        } finally {
            context.removeApplicationListener(stop);
        }
    }

    private List<Map<String, Object>> kept(LoggedIn person) {
        return owner.queryForList("select to_address, delivery_id from held_mail where society_id = ?", person.society().getId());
    }

    private Map<String, Object> delivery(LoggedIn person) {
        return owner.queryForMap("select d.id, d.status, d.reason, d.attempt_count, d.claimed_until from delivery d join notification n on n.id = d.notification_id"
                + " where d.recipient_member_id = ? and n.type = ?", person.member().getId(), TYPE);
    }

    /** AC-B112.1, .3: after the next start the message goes out, once, with the time of the change, and names the person by the rule of the change. */
    @ParameterizedTest
    @CsvSource({"self,true", "self,false", "admin,true", "admin,false", "operator,true", "operator,false"})
    void aServerThatStopsRightAfterTheChangeLosesNothing(String way, boolean confirmed, CapturedOutput output) throws Exception {
        LoggedIn admin = login.active(Set.of(Role.SOCIETY_ADMIN));
        LoggedIn person = login.active(admin.society(), Set.of(Role.OWNER));
        owner.update("update person set name = 'Zubeda Longname', email_confirmed_at = case when ? then now() end where id = ?", confirmed, person.person().getId());
        String old = addressOf(person);
        String address = fresh("stop");
        UUID society = admin.society().getId();
        Change change = change(way, admin, person, address);
        int logged = output.getAll().length();
        String when = DateText.dateTime(clock.instant());
        theServerStopsAfterTheCommit(change);
        String minuteLater = DateText.dateTime(clock.instant());

        assertThat(storedAddress(person)).as("the change is saved").isEqualTo(address);
        assertThat(mailsTo(old, TYPE)).isEmpty();
        assertThat(kept(person)).singleElement().satisfies(k -> assertThat(k).containsEntry("to_address", old).containsEntry("delivery_id", delivery(person).get("id")));
        assertThat(delivery(person)).containsEntry("status", "QUEUED").containsEntry("attempt_count", 0).containsEntry("claimed_until", null);
        assertThat(SocietyContext.runAs(society, store::societiesWithWork)).as("the next start finds it").contains(society);

        clock.advance(Duration.ofMinutes(7));
        for (int round = 0; round < 3; round++) {
            nts.process(society);
        }
        assertThat(mailsTo(old, TYPE)).singleElement().satisfies(m -> {
            assertThat(m.body()).as("the time of the change").containsAnyOf(when, minuteLater).doesNotContain(address);
            assertThat((m.title() + m.body()).contains("Zubeda Longname")).isEqualTo(confirmed);
        });
        assertThat(delivery(person)).containsEntry("status", "SENT").containsEntry("attempt_count", 1);
        assertThat(kept(person)).isEmpty();
        assertThat(output.getAll().substring(logged)).doesNotContain(old);
    }

    /**
     * AC-B112.2, .3: a mail server that takes nothing for a while. The message waits 1, 5 and 30 minutes like every e-mail, always to the former
     * mailbox; the fourth try is taken, and then there is no other.
     */
    @ParameterizedTest
    @ValueSource(strings = {"self", "admin", "operator"})
    void aMailServerThatFailsForAWhileGetsFourTries(String way) throws Exception {
        LoggedIn admin = login.active(Set.of(Role.SOCIETY_ADMIN));
        LoggedIn person = login.active(admin.society(), Set.of(Role.OWNER));
        String old = addressOf(person);
        Change change = change(way, admin, person, fresh("retry"));
        email.answer(SendResult.temporary(DeliveryReason.NO_CONNECTION)); // for the first mail of the change, which is this one
        change.make();
        assertThat(mailsTo(old, TYPE)).as("tried at once").hasSize(1);
        int tries = 1;
        for (Duration wait : List.of(Duration.ofMinutes(1), Duration.ofMinutes(5), Duration.ofMinutes(30))) {
            assertThat(delivery(person)).containsEntry("status", "QUEUED").containsEntry("attempt_count", tries);
            assertThat(kept(person)).hasSize(1);
            clock.advance(wait.minusSeconds(20));
            nts.sendOnly(admin.society().getId());
            assertThat(mailsTo(old, TYPE)).as("not before its time").hasSize(tries);
            clock.advance(Duration.ofSeconds(21));
            if (tries < 3) {
                email.answer(SendResult.temporary(DeliveryReason.PROVIDER_BUSY));
            }
            nts.sendOnly(admin.society().getId());
            tries++;
            assertThat(mailsTo(old, TYPE)).hasSize(tries);
        }
        assertThat(delivery(person)).containsEntry("status", "SENT").containsEntry("attempt_count", 4);
        assertThat(kept(person)).isEmpty();
        clock.advance(Duration.ofHours(2));
        nts.sendOnly(admin.society().getId());
        assertThat(mailsTo(old, TYPE)).hasSize(4);
    }

    /** AC-B114.2: the mail server never comes back: after the ninth try the message is Failed with the reason of the last one, and the address is gone. */
    @Test
    void afterNineTriesTheMessageIsFailedAndTheAddressIsGone(CapturedOutput output) throws Exception {
        LoggedIn admin = login.active(Set.of(Role.SOCIETY_ADMIN));
        LoggedIn person = login.active(admin.society(), Set.of(Role.OWNER));
        String old = addressOf(person);
        Change change = change("admin", admin, person, fresh("never"));
        email.answer(SendResult.temporary(DeliveryReason.NO_CONNECTION));
        change.make();
        for (int i = 0; i < WAITS.size(); i++) {
            assertThat(delivery(person)).containsEntry("status", "QUEUED").containsEntry("attempt_count", i + 1);
            assertThat(kept(person)).hasSize(1);
            clock.advance(WAITS.get(i).minusSeconds(30));
            nts.sendOnly(admin.society().getId());
            assertThat(mailsTo(old, TYPE)).as("not before its time").hasSize(i + 1);
            clock.advance(Duration.ofSeconds(32));
            email.answer(SendResult.temporary(i == WAITS.size() - 1 ? DeliveryReason.PROVIDER_BUSY : DeliveryReason.NO_CONNECTION));
            nts.sendOnly(admin.society().getId());
            assertThat(mailsTo(old, TYPE)).hasSize(i + 2);
        }
        assertThat(delivery(person)).containsEntry("status", "FAILED").containsEntry("reason", "PROVIDER_BUSY").containsEntry("attempt_count", 9);
        assertThat(nts.attemptsOf((UUID) delivery(person).get("id"))).as("the log shows each try").hasSize(9).allSatisfy(a -> assertThat(a).containsEntry("result", "TEMPORARY_FAILURE"));
        assertThat(kept(person)).isEmpty();
        clock.advance(Duration.ofDays(1));
        nts.sendOnly(admin.society().getId());
        assertThat(mailsTo(old, TYPE)).hasSize(9);
        assertThat(output.getAll()).doesNotContain(old);
    }

    /** AC-B114.2: the mail server is away for a while. The message goes out at the first try after its return, once, whatever way the change was made. */
    @ParameterizedTest
    @CsvSource({"self,40", "admin,600", "operator,2880", "admin,40", "self,2880"})
    void theMessageGoesOutWhenTheMailServerIsBack(String way, long minutesAway) throws Exception {
        LoggedIn admin = login.active(Set.of(Role.SOCIETY_ADMIN));
        LoggedIn person = login.active(admin.society(), Set.of(Role.OWNER));
        String old = addressOf(person);
        Change change = change(way, admin, person, fresh("back"));
        Instant back = clock.instant().plus(Duration.ofMinutes(minutesAway));
        email.answer(SendResult.temporary(DeliveryReason.NO_CONNECTION));
        change.make();
        int tries = 1;
        for (Duration wait : WAITS) {
            clock.advance(wait.plusSeconds(2));
            boolean away = clock.instant().isBefore(back);
            if (away) {
                email.answer(SendResult.temporary(DeliveryReason.NO_CONNECTION));
            }
            nts.sendOnly(admin.society().getId());
            assertThat(mailsTo(old, TYPE)).hasSize(++tries);
            if (!away) {
                break;
            }
        }
        assertThat(delivery(person)).containsEntry("status", "SENT").containsEntry("attempt_count", tries);
        assertThat(kept(person)).isEmpty();
        clock.advance(Duration.ofHours(25));
        nts.sendOnly(admin.society().getId());
        assertThat(mailsTo(old, TYPE)).as("no other after the one that was taken").hasSize(tries);
    }

    /** AC-B114.2: the 3 days count from the change. A server that comes back later than that tries nothing more; the reason of the last try stays. */
    @Test
    void nothingIsTriedWhenTheChangeIsThreeDaysOld() throws Exception {
        LoggedIn admin = login.active(Set.of(Role.SOCIETY_ADMIN));
        LoggedIn person = login.active(admin.society(), Set.of(Role.OWNER));
        String old = addressOf(person);
        Change change = change("admin", admin, person, fresh("late"));
        email.answer(SendResult.temporary(DeliveryReason.NO_CONNECTION));
        change.make();
        clock.advance(Duration.ofHours(73));
        nts.sendOnly(admin.society().getId());
        assertThat(mailsTo(old, TYPE)).hasSize(1);
        assertThat(delivery(person)).containsEntry("status", "FAILED").containsEntry("reason", "NO_CONNECTION");
        assertThat(kept(person)).isEmpty();
    }

    /** AC-B114.2: the next try would come after the border, so the message ends with this one. */
    @Test
    void theLastTryIsTheOneBeforeTheBorder() throws Exception {
        LoggedIn admin = login.active(Set.of(Role.SOCIETY_ADMIN));
        LoggedIn person = login.active(admin.society(), Set.of(Role.OWNER));
        Change change = change("admin", admin, person, fresh("border"));
        email.answer(SendResult.temporary(DeliveryReason.NO_CONNECTION));
        change.make();
        for (Duration wait : List.of(Duration.ofMinutes(2), Duration.ofMinutes(6), Duration.ofMinutes(31), Duration.ofHours(70))) { // the server was off for most of the time
            assertThat(delivery(person)).containsEntry("status", "QUEUED");
            clock.advance(wait);
            email.answer(SendResult.temporary(DeliveryReason.NO_CONNECTION));
            nts.sendOnly(admin.society().getId());
        }
        assertThat(delivery(person)).containsEntry("status", "FAILED").containsEntry("reason", "NO_CONNECTION").containsEntry("attempt_count", 5);
        assertThat(kept(person)).isEmpty();
    }

    /** AC-B114.4: a refusal for good and a send whose result is not known end the message at once. */
    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void aRefusalForGoodAndAnUnknownResultEndIt(boolean refused) throws Exception {
        LoggedIn admin = login.active(Set.of(Role.SOCIETY_ADMIN));
        LoggedIn person = login.active(admin.society(), Set.of(Role.OWNER));
        UUID society = admin.society().getId();
        Change change = change("admin", admin, person, fresh("end"));
        email.answer(SendResult.temporary(DeliveryReason.NO_CONNECTION));
        change.make();
        clock.advance(Duration.ofSeconds(62));
        if (refused) {
            email.answer(SendResult.permanent(DeliveryReason.ADDRESS_REFUSED));
            nts.sendOnly(society);
        } else {
            Instant now = clock.instant();
            SocietyContext.runAs(society, () -> tx.execute(s -> store.claimDeliveries(now, now.plus(Duration.ofMinutes(2)).truncatedTo(ChronoUnit.MICROS), 10, "server-a")));
            clock.advance(Duration.ofMinutes(3)); // that server never came back
        }
        int before = mailsTo(addressOf(person), TYPE).size();
        for (Duration wait : WAITS) {
            clock.advance(wait.plusSeconds(1));
            nts.sendOnly(society);
        }
        assertThat(mailsTo(addressOf(person), TYPE)).hasSize(before);
        assertThat(delivery(person)).containsEntry("status", "FAILED").containsEntry("reason", refused ? "ADDRESS_REFUSED" : "INTERRUPTED");
        assertThat(kept(person)).isEmpty();
    }

    /** AC-B114.4: two servers look for due messages at the same moment, at every try: each try is made once. */
    @Test
    void withTwoServersEachTryIsMadeOnce() throws Exception {
        LoggedIn admin = login.active(Set.of(Role.SOCIETY_ADMIN));
        LoggedIn person = login.active(admin.society(), Set.of(Role.OWNER));
        String old = addressOf(person);
        Change change = change("admin", admin, person, fresh("two"));
        email.answer(SendResult.temporary(DeliveryReason.NO_CONNECTION));
        change.make();
        try (ExecutorService servers = Executors.newFixedThreadPool(2)) {
            for (int i = 0; i < WAITS.size(); i++) {
                clock.advance(WAITS.get(i).plusSeconds(1));
                if (i < WAITS.size() - 1) {
                    email.answer(SendResult.temporary(DeliveryReason.NO_CONNECTION));
                }
                CyclicBarrier together = new CyclicBarrier(2);
                List<Future<Integer>> rounds = new ArrayList<>();
                for (int n = 0; n < 2; n++) {
                    rounds.add(servers.submit(() -> {
                        together.await();
                        return nts.sendOnly(admin.society().getId());
                    }));
                }
                for (Future<Integer> round : rounds) {
                    round.get();
                }
                assertThat(mailsTo(old, TYPE)).as("try " + (i + 2)).hasSize(i + 2);
            }
        }
        assertThat(delivery(person)).containsEntry("status", "SENT").containsEntry("attempt_count", 9);
        assertThat(kept(person)).isEmpty();
    }

    /** AC-B112.4: with a place and a mail server that answers, the message is out when the change is answered; no time has to pass. */
    @ParameterizedTest
    @ValueSource(strings = {"self", "admin", "operator"})
    void theMessageIsOutAtOnceAndOnce(String way) throws Exception {
        LoggedIn admin = login.active(Set.of(Role.SOCIETY_ADMIN));
        LoggedIn person = login.active(admin.society(), Set.of(Role.OWNER));
        String old = addressOf(person);
        change(way, admin, person, fresh("now")).make();
        assertThat(mailsTo(old, TYPE)).hasSize(1);
        assertThat(kept(person)).isEmpty();
        nts.process(admin.society().getId());
        assertThat(mailsTo(old, TYPE)).hasSize(1);
        assertThat(delivery(person)).containsEntry("status", "SENT");
    }
}
