package com.hsp.notification;

import static org.assertj.core.api.Assertions.assertThat;

import com.hsp.common.security.Role;
import com.hsp.common.tenancy.SocietyContext;
import com.hsp.common.testsupport.AbstractIntegrationTest;
import com.hsp.common.testsupport.MutableClock;
import com.hsp.common.testsupport.OwnerJdbc;
import com.hsp.common.testsupport.TestLogin;
import com.hsp.notification.FakeSmtpServer.AfterData;
import com.hsp.notification.api.Channel;
import com.hsp.notification.api.NotificationRequest;
import com.hsp.notification.api.NotificationService;
import com.hsp.notification.api.RecipientRule;
import com.hsp.notification.config.F010NotificationTypes;
import com.hsp.people.entity.Member;
import java.io.IOException;
import java.time.Duration;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * R-1 and AC-8.2 / AC-8.3 for the real e-mail sender, against a mail server that misbehaves (the finding of the slice A test report: a
 * real sender must never say "try again" for a message that was delivered). Answers of the server: silent after the data (the client's
 * read times out), 451 (not taken), no listener (connection refused), 250.
 */
class EmailNoDoubleSendIT extends AbstractIntegrationTest {

    static final FakeSmtpServer SMTP = new FakeSmtpServer();

    static {
        try {
            SMTP.start();
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    @DynamicPropertySource
    static void mail(DynamicPropertyRegistry registry) {
        registry.add("spring.mail.host", () -> "localhost");
        registry.add("spring.mail.port", SMTP::port);
        registry.add("spring.mail.properties.mail.smtp.timeout", () -> "1500");
        registry.add("spring.mail.properties.mail.smtp.connectiontimeout", () -> "1500");
        registry.add("hsp.notification.email.sender", () -> "smtp");
    }

    @Autowired TestLogin login;
    @Autowired MockMvc mvc;
    @Autowired NotificationService notifications;
    @Autowired NotificationTestSupport nts;
    @Autowired TransactionTemplate tx;
    @Autowired MutableClock clock;
    final JdbcTemplate owner = OwnerJdbc.template();

    @BeforeEach
    @AfterEach
    void reset() throws IOException {
        clock.reset();
        SMTP.mode(AfterData.ACCEPT);
        if (SMTP.port() > 0 && !isListening()) {
            SMTP.start();
        }
    }

    @AfterAll
    static void stopServer() throws IOException {
        SMTP.stop();
    }

    private static boolean isListening() {
        try (var s = new java.net.Socket("localhost", SMTP.port())) {
            return true;
        } catch (IOException e) {
            return false;
        }
    }

    private Member confirmedPerson(NotificationWorld w, String name) {
        Member m = w.person(name, Role.OWNER);
        w.confirmedEmail(m, name.toLowerCase().replace(' ', '.') + "@example.com");
        return m;
    }

    private void testMessage(NotificationWorld w, Member m) {
        SocietyContext.runAs(w.society, () -> tx.execute(s -> notifications.request(NotificationRequest.of(F010NotificationTypes.TEST_NOTIFICATION)
                .key("mail:" + UUID.randomUUID()).recipients(RecipientRule.persons(m.getId())).build())));
    }

    /** The server read the whole message and then said nothing: it may be delivered, so it is Failed (Timeout) and never sent again. */
    @Test
    void silentAfterTheDataIsFailedAndNeverSentAgain() throws Exception {
        NotificationWorld w = new NotificationWorld(login, mvc);
        Member m = confirmedPerson(w, "Sam Silent");
        int before = SMTP.dataReceived();
        SMTP.mode(AfterData.SILENT);
        testMessage(w, m);
        nts.process(w.society);
        Map<String, Object> d = nts.delivery(m.getId(), Channel.EMAIL);
        assertThat(d).containsEntry("status", "FAILED").containsEntry("reason", "TIMEOUT").containsEntry("attempt_count", 1);
        assertThat(SMTP.dataReceived() - before).isEqualTo(1);
        clock.advance(Duration.ofHours(2));
        nts.process(w.society);
        nts.process(w.society);
        assertThat(SMTP.dataReceived() - before).as("no second e-mail").isEqualTo(1);
        assertThat(nts.attemptsOf((UUID) d.get("id"))).hasSize(1);
    }

    /** 451: the server did not take it, so it is tried again after about a minute, and one e-mail arrives in the end. */
    @Test
    void fourFiftyOneIsRetriedAndArrivesOnce() throws Exception {
        NotificationWorld w = new NotificationWorld(login, mvc);
        Member m = confirmedPerson(w, "Bea Busy");
        int accepted = SMTP.accepted();
        SMTP.mode(AfterData.BUSY);
        testMessage(w, m);
        nts.process(w.society);
        assertThat(nts.delivery(m.getId(), Channel.EMAIL)).containsEntry("status", "QUEUED").containsEntry("attempt_count", 1);
        assertThat(SMTP.accepted() - accepted).isZero();
        SMTP.mode(AfterData.ACCEPT);
        clock.advance(Duration.ofMinutes(2));
        nts.process(w.society);
        assertThat(nts.delivery(m.getId(), Channel.EMAIL)).containsEntry("status", "SENT").containsEntry("attempt_count", 2);
        assertThat(SMTP.accepted() - accepted).isEqualTo(1);
        nts.process(w.society);
        assertThat(SMTP.accepted() - accepted).isEqualTo(1);
    }

    /** No connection at all: nothing was sent, so it is tried again later; when the server is back the e-mail goes out once. */
    @Test
    void connectionRefusedIsRetriedLater() throws Exception {
        NotificationWorld w = new NotificationWorld(login, mvc);
        Member m = confirmedPerson(w, "Cora Cutoff");
        int accepted = SMTP.accepted();
        SMTP.stop();
        testMessage(w, m);
        nts.process(w.society);
        Map<String, Object> d = nts.delivery(m.getId(), Channel.EMAIL);
        assertThat(d).containsEntry("status", "QUEUED").containsEntry("attempt_count", 1);
        assertThat(nts.attemptsOf((UUID) d.get("id"))).extracting(a -> a.get("result") + "/" + a.get("reason")).containsExactly("TEMPORARY_FAILURE/NO_CONNECTION");
        SMTP.start();
        clock.advance(Duration.ofMinutes(2));
        nts.process(w.society);
        assertThat(nts.delivery(m.getId(), Channel.EMAIL)).containsEntry("status", "SENT");
        assertThat(SMTP.accepted() - accepted).isEqualTo(1);
    }
}
