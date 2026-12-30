package com.hsp.notification;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.common.security.Role;
import com.hsp.common.testsupport.AbstractIntegrationTest;
import com.hsp.common.testsupport.OwnerJdbc;
import com.hsp.common.testsupport.TestLogin;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import com.hsp.people.entity.MemberStatus;
import com.hsp.society.entity.Society;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

/**
 * B-046: the queue of the message sender as on a server (nobody waits for a send), with 6 places instead of 200, and a mail server that answers
 * only when the test opens the gate. One context for the classes that use it.
 */
@TestPropertySource(properties = {"hsp.notification.async=true", "hsp.notification.dispatch-queue=6", "hsp.auth.async-send=true"})
abstract class BusyDispatcherSupport extends AbstractIntegrationTest {

    static final int PLACES = 6;
    static final int THREADS = 4;

    @Autowired MockMvc mvc;
    @Autowired TestLogin login;
    @Autowired @Qualifier("recordingEmailSender") RecordingSender email;
    final JdbcTemplate owner = OwnerJdbc.template();
    CountDownLatch gate;
    private final Set<UUID> societies = new HashSet<>();

    @BeforeEach
    void closeTheGate() {
        email.reset();
        gate = new CountDownLatch(1);
        email.holdUntil(gate);
    }

    @AfterEach
    void openTheGate() {
        gate.countDown();
        for (UUID society : societies) {
            await().atMost(Duration.ofSeconds(20)).until(() -> owner.queryForObject("select count(*) from delivery where society_id = ? and claimed_until is not null", Integer.class, society) == 0);
        }
        email.reset();
    }

    LoggedIn person(Society society) {
        societies.add(society.getId());
        LoggedIn in = login.login(login.member(society, Set.of(Role.OWNER), MemberStatus.ACTIVE), "WEB");
        owner.update("update person set email_confirmed_at = null where id = ?", in.person().getId());
        return in;
    }

    ResultActions askForCode(LoggedIn in) throws Exception {
        return mvc.perform(post("/api/v1/me/email-confirmation").header("Authorization", in.bearer()));
    }

    /** People of one society take every place: 4 mails are being sent, 2 wait. */
    List<LoggedIn> fillTheQueue(Society society) throws Exception {
        List<LoggedIn> people = new ArrayList<>();
        for (int i = 0; i < PLACES; i++) {
            LoggedIn in = person(society);
            people.add(in);
            askForCode(in).andExpect(status().isAccepted());
        }
        await().atMost(Duration.ofSeconds(10)).untilAsserted(() -> assertThat(email.calls()).hasSize(THREADS));
        return people;
    }

    String delivery(LoggedIn in) {
        return owner.queryForObject("select status from delivery where recipient_member_id = ? and channel = 'EMAIL'", String.class, in.member().getId());
    }
}
