package com.hsp.notification;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.common.security.Role;
import com.hsp.common.testsupport.AbstractIntegrationTest;
import com.hsp.common.testsupport.MutableClock;
import com.hsp.common.testsupport.OwnerJdbc;
import com.hsp.common.testsupport.TestLogin;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import com.hsp.notification.api.Channel;
import com.hsp.notification.api.ChannelSender.SendResult;
import com.hsp.notification.api.DeliveryReason;
import com.hsp.people.entity.Member;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

/**
 * US-12 (AC-12.1 to AC-12.3), N10: "Send me a test message", answered per Channel, at most 3 an hour. Since B-046 the answer is 202 and the
 * dispatcher sends; here the commit waits for it (application-test.yml), so the answer has the result already. That a person does not wait for a
 * slow mail server: {@code NotificationDispatcherQueueIT}.
 */
class TestNotificationIT extends AbstractIntegrationTest {

    private static final String URL = "/api/v1/me/test-notification";

    @Autowired TestLogin login;
    @Autowired MockMvc mvc;
    @Autowired NotificationTestSupport nts;
    @Autowired MutableClock clock;
    @Autowired @Qualifier("recordingPushSender") RecordingSender push;
    @Autowired @Qualifier("recordingEmailSender") RecordingSender email;
    final JdbcTemplate owner = OwnerJdbc.template();

    @BeforeEach
    @AfterEach
    void clean() {
        push.reset();
        email.reset();
        push.setUp(true);
        email.setUp(true);
        clock.reset();
    }

    private static String channel(String name) {
        return "$.results[?(@.channel=='" + name + "')]";
    }

    /** AC-12.1: inbox, push and e-mail at once; the person's switches and quiet hours do not apply (Category "Account"). */
    @Test
    void allChannelsAtOnceIgnoringSwitchesAndQuietHours() throws Exception {
        NotificationWorld w = new NotificationWorld(login, mvc);
        Member m = w.person("Tess Tester", Role.OWNER);
        w.confirmedEmail(m, "tess@example.com");
        // every switch Off in the database, and the clock at 23:00 IST (quiet hours): a test message still goes out
        for (String c : List.of("ACCOUNT", NotificationTestTypes.CATEGORY)) {
            w.preference(m, c, "PUSH", false);
            w.preference(m, c, "EMAIL", false);
        }
        clock.advance(Duration.ofHours(1)); // time does not matter for the mandatory Category
        LoggedIn me = w.as(m);
        w.api.post(me, URL, "").andExpect(status().isAccepted()).andExpect(jsonPath("$.results.length()").value(3))
                .andExpect(jsonPath(channel("IN_APP") + ".status").value("SENT"))
                .andExpect(jsonPath(channel("PUSH") + ".status").value("SENT")).andExpect(jsonPath(channel("EMAIL") + ".status").value("SENT"));
        assertThat(nts.inboxOf(m.getId())).hasSize(1);
        assertThat(nts.inboxOf(m.getId()).get(0)).containsEntry("title", "Test message")
                .containsEntry("body", "This is a test message from HSP. If you see it, messages reach you here.");
        assertThat(push.callsFor(m.getId())).hasSize(1);
        assertThat(email.callsFor(m.getId())).hasSize(1);
        // the answer is the same whatever the worker does later: nothing is sent a second time
        nts.process(w.society);
        assertThat(push.callsFor(m.getId())).hasSize(1);
        assertThat(email.callsFor(m.getId())).hasSize(1);
    }

    /** AC-12.2: per Channel "Sent" or "Not sent" with the reason. */
    @Test
    void resultPerChannelWithReason() throws Exception {
        NotificationWorld w = new NotificationWorld(login, mvc);
        // no confirmed e-mail, no phone
        Member bare = w.person("Bea Bare", Role.OWNER);
        push.cannotReach(bare.getId());
        w.api.post(w.as(bare), URL, "").andExpect(status().isAccepted()).andExpect(jsonPath(channel("IN_APP") + ".status").value("SENT"))
                .andExpect(jsonPath(channel("PUSH") + ".status").value("NOT_SENT")).andExpect(jsonPath(channel("PUSH") + ".reason").value("NO_DEVICE"))
                .andExpect(jsonPath(channel("EMAIL") + ".status").value("NOT_SENT"))
                .andExpect(jsonPath(channel("EMAIL") + ".reason").value("NO_CONFIRMED_EMAIL"));
        // Channels this server has not set up
        Member m = w.person("Nia NotSetUp", Role.TENANT);
        w.confirmedEmail(m, "nia@example.com");
        push.setUp(false);
        email.setUp(false);
        w.api.post(w.as(m), URL, "").andExpect(jsonPath(channel("PUSH") + ".reason").value("NOT_SET_UP"))
                .andExpect(jsonPath(channel("EMAIL") + ".reason").value("NOT_SET_UP")).andExpect(jsonPath(channel("IN_APP") + ".status").value("SENT"));
        push.setUp(true);
        email.setUp(true);
        // the provider refuses the address for good; the push is held up and will be tried again
        Member p = w.person("Pru Provider", Role.OWNER);
        w.confirmedEmail(p, "pru@example.com");
        email.answer(SendResult.permanent(DeliveryReason.ADDRESS_REFUSED));
        push.answer(SendResult.temporary(DeliveryReason.TIMEOUT));
        w.api.post(w.as(p), URL, "").andExpect(jsonPath(channel("EMAIL") + ".status").value("NOT_SENT"))
                .andExpect(jsonPath(channel("EMAIL") + ".reason").value("ADDRESS_REFUSED"))
                .andExpect(jsonPath(channel("PUSH") + ".status").value("NOT_SENT")).andExpect(jsonPath(channel("PUSH") + ".reason").value("TIMEOUT"));
        // a sender that breaks is a permanent provider error, never a 500
        Member q = w.person("Quinn Broken", Role.OWNER);
        w.confirmedEmail(q, "quinn@example.com");
        push.failWith(new IllegalStateException("boom"));
        w.api.post(w.as(q), URL, "").andExpect(status().isAccepted()).andExpect(jsonPath(channel("PUSH") + ".reason").value("PROVIDER_ERROR"));
    }

    /** AC-12.3: 3 an hour; the 4th is refused with "Please wait" and the time; after the hour it works again. */
    @Test
    void fourthInAnHourRefused() throws Exception {
        NotificationWorld w = new NotificationWorld(login, mvc);
        Member m = w.person("Rita Repeat", Role.OWNER);
        LoggedIn me = w.as(m);
        // the database keeps microseconds; the test clock may carry 100 ns digits (Windows), which retryAt cannot show
        Instant first = clock.instant().truncatedTo(java.time.temporal.ChronoUnit.MICROS);
        for (int i = 0; i < 3; i++) {
            w.api.post(me, URL, "").andExpect(status().isAccepted());
            clock.advance(Duration.ofMinutes(2));
        }
        // a second session of the same person gets no more
        LoggedIn again = w.as(m);
        String body = w.api.post(again, URL, "").andExpect(status().isTooManyRequests()).andExpect(jsonPath("$.code").value("RATE_LIMITED"))
                .andReturn().getResponse().getContentAsString();
        // retry when the oldest of the three is an hour old; 6 minutes have passed, so about 54 minutes remain
        Instant retryAt = Instant.parse(com.jayway.jsonpath.JsonPath.read(body, "$.retryAt"));
        assertThat(retryAt).isBetween(first.plus(Duration.ofHours(1)), first.plus(Duration.ofHours(1)).plusSeconds(5));
        assertThat(com.jayway.jsonpath.JsonPath.<Integer>read(body, "$.retryAfterSeconds")).isBetween(54 * 60 - 5, 54 * 60);
        assertThat(body).doesNotContain("Rita");
        assertThat(nts.inboxOf(m.getId())).hasSize(3);
        // somebody else is not affected
        Member other = w.person("Otto Other", Role.TENANT);
        w.api.post(w.as(other), URL, "").andExpect(status().isAccepted());
        // after the oldest one is an hour old, one more is allowed (a sliding window, not a reset)
        clock.advance(Duration.ofMinutes(54).plusSeconds(1));
        LoggedIn later = w.as(m); // the login of an hour ago has run out
        w.api.post(later, URL, "").andExpect(status().isAccepted());
        w.api.post(later, URL, "").andExpect(status().isTooManyRequests());
        assertThat(nts.inboxOf(m.getId())).hasSize(4);
    }

    /** Concurrency: six taps at once are three tests and three refusals; never four. */
    @Test
    void parallelTapsNeverBeatTheLimit() throws Exception {
        NotificationWorld w = new NotificationWorld(login, mvc);
        Member m = w.person("Pam Parallel", Role.OWNER);
        LoggedIn me = w.as(m);
        ExecutorService pool = Executors.newFixedThreadPool(6);
        try {
            List<Future<Integer>> results = new ArrayList<>();
            for (int i = 0; i < 6; i++) {
                results.add(pool.submit(() -> w.api.post(me, URL, "").andReturn().getResponse().getStatus()));
            }
            int ok = 0;
            int refused = 0;
            for (Future<Integer> f : results) {
                int code = f.get();
                if (code == 202) {
                    ok++;
                } else if (code == 429) {
                    refused++;
                }
            }
            assertThat(ok).isEqualTo(3);
            assertThat(refused).isEqualTo(3);
        } finally {
            pool.shutdownNow();
        }
        assertThat(nts.inboxOf(m.getId())).hasSize(3);
        assertThat(push.callsFor(m.getId())).hasSize(3);
    }

    /** The test goes to the caller only: nobody else, the committee included, gets anything; another society is untouched. */
    @Test
    void goesToTheCallerOnly() throws Exception {
        NotificationWorld w = new NotificationWorld(login, mvc);
        Member m = w.person("Gita Get", Role.OWNER);
        Member other = w.person("Omi Other", Role.OWNER);
        w.api.post(w.as(m), URL, "").andExpect(status().isAccepted());
        w.api.post(w.admin, URL, "").andExpect(status().isAccepted());
        assertThat(nts.inboxOf(m.getId())).hasSize(1);
        assertThat(nts.inboxOf(other.getId())).isEmpty();
        assertThat(nts.inboxOf(w.admin.member().getId())).hasSize(1);
        // the audit-like record of the request names the caller as the requester
        assertThat(owner.queryForObject("select count(*) from notification_request where type = 'TEST_NOTIFICATION' and requested_by_member_id = ?",
                Integer.class, m.getId())).isEqualTo(1);
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post(URL)).andExpect(status().isUnauthorized());
        assertThat(push.calls()).extracting(c -> c.channel()).containsOnly(Channel.PUSH);
    }

    /** B-046 (AC-B046.2): the result is read by its id, by the person who asked and for one hour; every other id is not found. */
    @Test
    void theResultIsReadByIdByNobodyElseAndForOneHour() throws Exception {
        NotificationWorld w = new NotificationWorld(login, mvc);
        Member m = w.person("Rhea Result", Role.OWNER);
        w.confirmedEmail(m, "rhea@example.com");
        email.answer(SendResult.permanent(DeliveryReason.ADDRESS_REFUSED));
        LoggedIn me = w.as(m);
        String id = com.jayway.jsonpath.JsonPath.read(w.api.post(me, URL, "").andExpect(status().isAccepted()).andReturn().getResponse().getContentAsString(), "$.id");
        w.api.get(me, URL + "/" + id).andExpect(status().isOk()).andExpect(jsonPath("$.id").value(id)).andExpect(jsonPath("$.results.length()").value(3))
                .andExpect(jsonPath(channel("IN_APP") + ".status").value("SENT")).andExpect(jsonPath(channel("PUSH") + ".status").value("SENT"))
                .andExpect(jsonPath(channel("EMAIL") + ".reason").value("ADDRESS_REFUSED"));
        // another person of the society, its admin, and another society
        NotificationWorld foreign = new NotificationWorld(login, mvc);
        for (LoggedIn other : List.of(w.as(w.person("Omar Other", Role.OWNER)), w.admin, foreign.admin)) {
            w.api.get(other, URL + "/" + id).andExpect(status().isNotFound());
        }
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get(URL + "/" + id)).andExpect(status().isUnauthorized());
        // an unknown id, and the id of a request of mine that is no test message
        w.api.get(me, URL + "/" + java.util.UUID.randomUUID()).andExpect(status().isNotFound());
        owner.update("update notification_request set type = 'EMAIL_CONFIRMATION_CODE' where id = ?::uuid", id);
        w.api.get(me, URL + "/" + id).andExpect(status().isNotFound());
        owner.update("update notification_request set type = 'TEST_NOTIFICATION' where id = ?::uuid", id);
        w.api.get(me, URL + "/" + id).andExpect(status().isOk());
        clock.advance(Duration.ofHours(1).plusSeconds(1));
        w.api.get(w.as(m), URL + "/" + id).andExpect(status().isNotFound());
    }
}
