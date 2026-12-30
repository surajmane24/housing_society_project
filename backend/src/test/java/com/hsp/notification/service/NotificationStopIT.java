package com.hsp.notification.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.hsp.account.service.AccountNotificationTypes;
import com.hsp.common.contact.EmailAddress;
import com.hsp.common.security.Role;
import com.hsp.common.tenancy.SocietyContext;
import com.hsp.common.testsupport.AbstractIntegrationTest;
import com.hsp.common.testsupport.MutableClock;
import com.hsp.common.testsupport.OwnerJdbc;
import com.hsp.common.testsupport.TestLogin;
import com.hsp.notification.NotificationTestSupport;
import com.hsp.notification.RecordingSender;
import com.hsp.notification.api.Channel;
import com.hsp.notification.api.ChannelSender.SendResult;
import com.hsp.notification.api.DeliveryReason;
import com.hsp.notification.api.NotificationRequest;
import com.hsp.notification.api.RecipientRule;
import com.hsp.notification.api.Value;
import com.hsp.notification.config.F010NotificationTypes;
import com.hsp.notification.config.NotificationProperties;
import com.hsp.notification.delivery.ChannelSenders;
import com.hsp.notification.delivery.DeliveryWorker;
import com.hsp.notification.delivery.NotificationDispatcher;
import com.hsp.notification.email.MailBudget;
import com.hsp.notification.repository.DeliveryAttemptRepository;
import com.hsp.notification.repository.DeliveryRepository;
import com.hsp.notification.repository.NotificationRepository;
import com.hsp.notification.repository.NotificationRequestRepository;
import com.hsp.notification.store.NotificationStore;
import com.hsp.notification.template.TemplateRenderer;
import com.hsp.people.entity.Member;
import com.hsp.people.entity.MemberStatus;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.function.BooleanSupplier;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.config.AutowireCapableBeanFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.SmartLifecycle;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;

/** B-115: the ordinary stop of a server that is sending. Each test has a server of its own ({@link Server}) that stops; the one of the context is the next start. */
@Timeout(60)
class NotificationStopIT extends AbstractIntegrationTest {

    private static final int SEND_THREADS = 4;

    @Autowired TestLogin login;
    @Autowired NotificationTestSupport nts;
    @Autowired TransactionTemplate tx;
    @Autowired MutableClock clock;
    @Autowired AutowireCapableBeanFactory beans;
    @Autowired @Qualifier("recordingEmailSender") RecordingSender email;
    @Autowired NotificationStop ofTheContext;
    @Autowired NotificationStore store;
    @Autowired NotificationRepository notifications;
    @Autowired ChannelSenders senders;
    @Autowired TemplateRenderer renderer;
    @Autowired NotificationCatalogue catalogue;
    @Autowired RequestCodec codec;
    @Autowired ApplicationEventPublisher events;
    @Autowired NotificationProcessor processor;
    @Autowired NotificationRequestRepository requests;
    @Autowired DeliveryRepository deliveryRows;
    @Autowired DeliveryAttemptRepository attempts;
    @Autowired SocietyNotificationSettingsService settings;
    @Autowired MailBudget budget;
    final JdbcTemplate owner = OwnerJdbc.template();
    private final List<Server> started = new ArrayList<>();
    private UUID society;
    private Member member;

    /** The parts of one server that send, with the stop of that server. */
    private final class Server {
        final NotificationProperties properties;
        final DeliveryWorker deliveries = beans.createBean(DeliveryWorker.class);
        final NotificationWorker worker;
        final NotificationDispatcher dispatcher;
        final DefaultNotificationService service;
        final NotificationStop stop;

        Server(Duration stopWait) {
            properties = new NotificationProperties(true, null, null, null, null, null, stopWait, Duration.ofMillis(50));
            // its loop sees the society of the test only: the database is shared, and the loop would send what other classes left there
            NotificationStore onlyThisSociety = mock(NotificationStore.class);
            when(onlyThisSociety.societiesWithWork()).thenAnswer(i -> store.societiesWithWork().stream().filter(society::equals).toList());
            worker = new NotificationWorker(onlyThisSociety, processor, deliveries, properties);
            dispatcher = new NotificationDispatcher(store, notifications, senders, renderer, deliveries, properties, clock, true, new long[] {0, 60_000}, 200);
            service = new DefaultNotificationService(catalogue, store, codec, events, processor, requests, notifications, deliveryRows, attempts, clock, dispatcher, settings, budget);
            stop = new NotificationStop(worker, deliveries, dispatcher, properties);
            stop.start();
            started.add(this);
        }

        /** The time the stop took. */
        Duration stop() {
            long start = System.nanoTime();
            stop.stop();
            return Duration.ofNanos(System.nanoTime() - start);
        }
    }

    @BeforeEach
    void aPerson() {
        email.reset();
        clock.reset();
        member = login.member(login.society(), Set.of(Role.OWNER), MemberStatus.ACTIVE);
        society = member.getSocietyId();
    }

    @AfterEach
    void clean() {
        started.forEach(Server::stop); // also after a failure: a loop that goes on would send the messages of the next classes
        email.reset();
        clock.reset();
        owner.update("delete from notification_request where society_id = ?", society);
    }

    /** Messages to former mailboxes that this server has saved and not tried: their places are one of a moment later. */
    private void waiting(Server server, int messages) {
        for (int i = 0; i < messages; i++) {
            String to = "former." + i + "." + UUID.randomUUID() + "@example.in";
            SocietyContext.runAs(society, () -> tx.execute(s -> server.service.requestNow(NotificationRequest.of(AccountNotificationTypes.LOGIN_EMAIL_CHANGED_OLD).key("t:" + UUID.randomUUID())
                    .recipients(RecipientRule.persons(member.getId())).toAddress(EmailAddress.of(to)).notBefore(clock.instant().plusSeconds(30)).value("name", Value.text("Asha Test"))
                    .value("society", Value.text("Green Park")).value("when", Value.text("10-May-2027 12:00")).value("by", Value.label("loginemail.by.admin")).build())));
        }
        clock.advance(Duration.ofMinutes(1));
        owner.update("update delivery set next_attempt_at = now() where society_id = ? and status = 'QUEUED'", society); // the loop asks the database, which has its own clock
    }

    private List<Map<String, Object>> rows() {
        return nts.deliveriesOf(member.getId()).stream().filter(d -> d.get("channel").equals("EMAIL")).toList();
    }

    private long withStatus(String status) {
        return rows().stream().filter(d -> d.get("status").equals(status)).count();
    }

    private int kept() {
        return owner.queryForObject("select count(*) from held_mail where society_id = ?", Integer.class, society);
    }

    private static void until(BooleanSupplier done) throws InterruptedException {
        for (int i = 0; i < 1000 && !done.getAsBoolean(); i++) {
            Thread.sleep(10);
        }
        assertThat(done.getAsBoolean()).isTrue();
    }

    private Thread round(Server server) {
        Thread t = new Thread(() -> SocietyContext.runAs(society, server.deliveries::sendDue), "round");
        t.start();
        return t;
    }

    /** AC-B115.1: what is being sent is recorded with its real result before the stop ends; what has not started is given back; nothing new is taken. */
    @Test
    void whatIsBeingSentIsRecordedAndTheRestIsGivenBack() throws Exception {
        Server server = new Server(Duration.ofSeconds(15));
        int messages = SEND_THREADS + 3;
        waiting(server, messages);
        email.answer(SendResult.accepted(), SendResult.accepted(), SendResult.temporary(DeliveryReason.PROVIDER_BUSY), SendResult.permanent(DeliveryReason.ADDRESS_REFUSED));
        email.delay(1000);
        Thread round = round(server);
        until(() -> email.calls().size() == SEND_THREADS);
        Duration took = server.stop();

        assertThat(took).isBetween(Duration.ofMillis(300), Duration.ofSeconds(10));
        assertThat(rows()).extracting(d -> d.get("status") + " " + d.get("reason") + " " + d.get("attempt_count")).containsExactlyInAnyOrder("SENT null 1", "SENT null 1",
                "QUEUED null 1", "FAILED ADDRESS_REFUSED 1", "QUEUED null 0", "QUEUED null 0", "QUEUED null 0");
        assertThat(rows()).as("nobody holds any of them").allSatisfy(d -> assertThat(d).containsEntry("claimed_until", null));
        assertThat(rows()).filteredOn(d -> d.get("status").equals("QUEUED") && d.get("attempt_count").equals(1)).singleElement()
                .satisfies(d -> assertThat(nts.attemptsOf((UUID) d.get("id")).getLast()).containsEntry("result", "TEMPORARY_FAILURE").containsEntry("reason", "PROVIDER_BUSY"));
        assertThat(kept()).isEqualTo(4);
        round.join(5000);
        SocietyContext.runAs(society, server.deliveries::sendDue);
        assertThat(email.calls()).as("the stopped server takes nothing").hasSize(SEND_THREADS);

        email.delay(0);
        clock.advance(Duration.ofMinutes(2));
        nts.sendOnly(society);
        nts.sendOnly(society);
        assertThat(withStatus("SENT")).isEqualTo(messages - 1);
        assertThat(email.calls()).as("each once, and the one to be tried again twice").hasSize(messages + 1);
        assertThat(kept()).isZero();
    }

    /** AC-B115.2: a mail server that does not answer in time. Nobody knows whether the message went out: Interrupted, and never sent again. */
    @Test
    void whatStillRunsAfterTheWaitIsInterruptedAndNeverSentAgain() throws Exception {
        Server server = new Server(Duration.ofMillis(400));
        waiting(server, 1);
        email.holdUntil(new CountDownLatch(1));
        Thread round = round(server);
        until(() -> email.calls().size() == 1);
        assertThat(server.stop()).isBetween(Duration.ofMillis(350), Duration.ofSeconds(5));
        round.join(5000);
        assertThat(round.isAlive()).isFalse();
        assertThat(rows()).singleElement().satisfies(d -> assertThat(d.get("claimed_until")).as("the answer of a call that was ended is not written as a result").isNotNull());

        email.holdUntil(null);
        clock.advance(Duration.ofMinutes(3));
        nts.sendOnly(society);
        nts.sendOnly(society);
        assertThat(rows()).singleElement().satisfies(d -> assertThat(d).containsEntry("status", "FAILED").containsEntry("reason", "INTERRUPTED"));
        assertThat(email.calls()).hasSize(1);
        assertThat(kept()).isZero();
    }

    /** AC-B115.1: the loop of the worker ends by itself after the result is written, and takes nothing more, however much waits. */
    @Test
    void theLoopOfTheWorkerEndsAfterItsResults() throws Exception {
        Server server = new Server(Duration.ofSeconds(15));
        waiting(server, SEND_THREADS + 2);
        email.delay(700);
        server.worker.start();
        until(() -> email.calls().size() == SEND_THREADS);
        server.stop();
        assertThat(server.worker.awaitEnd(System.nanoTime() + Duration.ofSeconds(1).toNanos())).isTrue();
        assertThat(withStatus("SENT")).isEqualTo(SEND_THREADS);
        assertThat(withStatus("QUEUED")).isEqualTo(2);
        server.worker.wake();
        email.delay(0);
        nts.sendOnly(society);
        assertThat(email.calls()).hasSize(SEND_THREADS + 2);
        assertThat(withStatus("SENT")).isEqualTo(SEND_THREADS + 2);
    }

    /** AC-B115.1, .5: the first try after a commit is on a thread of the dispatcher. It is waited for; one that has no thread yet is left to the next start. */
    @Test
    void theFirstTryAfterACommitIsWaitedFor() throws Exception {
        Server server = new Server(Duration.ofSeconds(15));
        int messages = SEND_THREADS + 2; // the dispatcher has 4 threads, too
        waiting(server, messages);
        email.delay(700);
        List<UUID> ids = rows().stream().map(d -> (UUID) d.get("notification_id")).toList();
        SocietyContext.runAs(society, () -> tx.executeWithoutResult(s -> ids.forEach(id -> server.dispatcher.runAfterCommit("TEST", () -> server.deliveries.sendIfDue(id, "server-a")))));
        until(() -> email.calls().size() == SEND_THREADS);
        server.stop();
        assertThat(withStatus("SENT")).isEqualTo(SEND_THREADS);
        assertThat(rows()).filteredOn(d -> d.get("status").equals("QUEUED")).hasSize(2).allSatisfy(d -> assertThat(d).containsEntry("attempt_count", 0));
        email.delay(0);
        nts.sendOnly(society);
        assertThat(email.calls()).hasSize(messages);
        assertThat(kept()).isZero();
    }

    /** AC-B115.1: a code from memory whose try failed waits for the next one. There is none on a server that stops: the known result is written, and the stop does not wait. */
    @Test
    void aMessageFromMemoryThatWaitsForItsNextTryEndsWithItsResult() throws Exception {
        Server server = new Server(Duration.ofSeconds(15));
        email.answerAll(SendResult.temporary(DeliveryReason.NO_CONNECTION));
        SocietyContext.runAs(society, () -> tx.execute(s -> server.service.requestNow(NotificationRequest.of(F010NotificationTypes.EMAIL_CONFIRMATION_CODE)
                .key("confirmation:" + UUID.randomUUID()).recipients(RecipientRule.persons(member.getId())).value("code", Value.secret("123456")).build())));
        until(() -> email.calls().size() == 1);
        assertThat(server.stop()).isLessThan(Duration.ofSeconds(5));
        assertThat(nts.delivery(member.getId(), Channel.EMAIL)).containsEntry("status", "FAILED").containsEntry("reason", "NO_CONNECTION").containsEntry("claimed_until", null);
        assertThat(email.calls()).hasSize(1);
    }

    /** With nothing to send a stop takes no time, a second one does nothing, and the order in the application is after the web server and before the beans. */
    @Test
    void theStopIsAStepOfTheApplication() {
        Server idle = new Server(Duration.ofSeconds(15));
        idle.worker.start();
        assertThat(idle.stop()).isLessThan(Duration.ofSeconds(3));
        assertThat(idle.stop()).isLessThan(Duration.ofMillis(100));
        assertThat(ofTheContext.isRunning()).as("started with the application").isTrue();
        assertThat(ofTheContext.isPauseable()).isFalse();
        assertThat(ofTheContext.getPhase()).as("the web server ends its requests at DEFAULT_PHASE - 1024 and closes at - 2048").isLessThan(SmartLifecycle.DEFAULT_PHASE - 2048);
    }
}
