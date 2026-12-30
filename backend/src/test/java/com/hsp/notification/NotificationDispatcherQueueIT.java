package com.hsp.notification;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.awaitility.Awaitility.await;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.common.tenancy.SocietyContext;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import com.hsp.notification.api.DeliveryReason;
import com.hsp.notification.api.ChannelSender.SendResult;
import com.hsp.notification.delivery.NotificationDispatcher;
import com.hsp.society.entity.Society;
import com.jayway.jsonpath.JsonPath;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.support.TransactionTemplate;

/** B-046 (AC-B046.1, AC-B046.2): a full queue of the message sender, and a test message while the mail server takes its time. */
class NotificationDispatcherQueueIT extends BusyDispatcherSupport {

    private static final String TEST_MESSAGE = "/api/v1/me/test-notification";

    @Autowired NotificationDispatcher dispatcher;
    @Autowired TransactionTemplate tx;

    private int rows(LoggedIn in) {
        return owner.queryForObject("select (select count(*) from notification where recipient_member_id = ?) + (select count(*) from email_confirmation where member_id = ?)"
                + " + (select count(*) from notification_request where requested_by_member_id = ?)", Integer.class, in.member().getId(), in.member().getId(), in.member().getId());
    }

    @Test
    void aFullQueueIsAnsweredAtOnceNothingIsStoredAndNothingIsLost() throws Exception {
        Society society = login.society();
        List<LoggedIn> first = fillTheQueue(society);
        LoggedIn late = person(society);
        long start = System.nanoTime();
        askForCode(late).andExpect(status().isServiceUnavailable()).andExpect(jsonPath("$.code").value("NOTIFICATIONS_BUSY")).andExpect(jsonPath("$.retryAfterSeconds").value(60))
                .andExpect(header().string("Retry-After", "60")).andExpect(jsonPath("$.detail").value("The server is busy sending messages. Please try again in a minute."));
        assertThat(Duration.ofNanos(System.nanoTime() - start)).as("no waiting for a place").isLessThan(Duration.ofSeconds(2));
        assertThat(rows(late)).as("nothing was stored").isZero();
        for (Map.Entry<String, String> text : Map.of("hi", "सर्वर संदेश भेजने में व्यस्त है। कृपया एक मिनट बाद फिर कोशिश करें।", "mr",
                "सर्व्हर संदेश पाठवण्यात व्यस्त आहे. कृपया एका मिनिटानंतर पुन्हा प्रयत्न करा.").entrySet()) {
            mvc.perform(post(TEST_MESSAGE).header("Authorization", late.bearer()).header("Accept-Language", text.getKey())).andExpect(status().isServiceUnavailable())
                    .andExpect(jsonPath("$.detail").value(text.getValue()));
        }
        assertThat(rows(late)).as("nothing was stored and the hourly limit of the test message is not touched").isZero();

        gate.countDown();
        await().atMost(Duration.ofSeconds(20)).untilAsserted(() -> assertThat(first).extracting(this::delivery).containsOnly("SENT"));
        await().atMost(Duration.ofSeconds(10)).untilAsserted(() -> askForCode(late).andExpect(status().isAccepted()));
        await().atMost(Duration.ofSeconds(10)).untilAsserted(() -> assertThat(delivery(late)).isEqualTo("SENT"));
    }

    @Test
    void aRollbackAndAFailedSendGiveThePlaceBack() throws Exception {
        UUID society = login.society().getId();
        for (int i = 0; i < 2 * PLACES; i++) {
            assertThatThrownBy(() -> SocietyContext.runAs(society, () -> tx.execute(s -> {
                dispatcher.runAfterCommit("TEST", () -> {
                    throw new AssertionError("sent after a rollback");
                });
                throw new IllegalStateException("the change of the caller failed");
            }))).isInstanceOf(IllegalStateException.class).hasMessage("the change of the caller failed");
        }
        for (int i = 0; i < PLACES; i++) {
            SocietyContext.runAs(society, () -> tx.executeWithoutResult(s -> dispatcher.runAfterCommit("TEST", () -> {
                throw new IllegalStateException("the send failed");
            })));
        }
        // all places are free: with one lost, the queue could not be filled
        await().atMost(Duration.ofSeconds(10)).untilAsserted(() -> askForCode(person(login.society())).andExpect(status().isAccepted()));
        assertThatThrownBy(() -> dispatcher.runAfterCommit("TEST", () -> {})).as("outside a transaction").isInstanceOf(IllegalStateException.class);
    }

    @Test
    void theTestMessageAnswersBeforeTheMailServerDoesAndTheResultIsReadLater() throws Exception {
        LoggedIn me = person(login.society());
        owner.update("update person set email_confirmed_at = now() where id = ?", me.person().getId());
        email.answer(SendResult.permanent(DeliveryReason.ADDRESS_REFUSED));
        long start = System.nanoTime();
        String body = mvc.perform(post(TEST_MESSAGE).header("Authorization", me.bearer())).andExpect(status().isAccepted())
                .andExpect(jsonPath("$.results[?(@.channel=='IN_APP')].status").value("SENT")).andExpect(jsonPath("$.results[?(@.channel=='EMAIL')].status").value("SENDING"))
                .andReturn().getResponse().getContentAsString();
        assertThat(Duration.ofNanos(System.nanoTime() - start)).as("the request does not wait for the mail server").isLessThan(Duration.ofSeconds(3));
        String address = TEST_MESSAGE + "/" + JsonPath.<String>read(body, "$.id");
        await().atMost(Duration.ofSeconds(10)).until(() -> !email.callsFor(me.member().getId()).isEmpty());
        mvc.perform(get(address).header("Authorization", me.bearer())).andExpect(status().isOk()).andExpect(jsonPath("$.results[?(@.channel=='EMAIL')].status").value("SENDING"));
        gate.countDown();
        await().atMost(Duration.ofSeconds(10)).untilAsserted(() -> mvc.perform(get(address).header("Authorization", me.bearer())).andExpect(status().isOk())
                .andExpect(jsonPath("$.results[?(@.channel=='EMAIL')].status").value("NOT_SENT"))
                .andExpect(jsonPath("$.results[?(@.channel=='EMAIL')].reason").value("ADDRESS_REFUSED")));
    }
}
