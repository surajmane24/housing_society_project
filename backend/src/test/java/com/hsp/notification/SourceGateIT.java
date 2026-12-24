package com.hsp.notification;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;

import com.hsp.common.tenancy.SocietyContext;
import com.hsp.notification.api.Channel;
import com.hsp.notification.api.ChannelSender.SendResult;
import com.hsp.notification.api.DeliveryReason;
import com.hsp.notification.api.NotificationRequest;
import com.hsp.notification.api.NotificationSourceGate;
import com.hsp.notification.api.RecipientRule;
import com.hsp.notification.api.Source;
import com.hsp.notification.api.SourceKinds;
import com.hsp.notification.api.Value;
import com.hsp.notification.config.F010NotificationTypes;
import com.hsp.notification.delivery.SourceChecks;
import com.hsp.people.entity.Member;
import java.time.Duration;
import java.time.LocalTime;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.support.StaticListableBeanFactory;
import org.springframework.transaction.PlatformTransactionManager;

/** F-008 T-10 (AC-12.8, ADR-016 amendment): a Delivery of a closed Source is not sent; a Source kind without a gate behaves as before. */
class SourceGateIT extends SourceTestSupport {

    private void skippedAsClosed(Member m) {
        assertThat(push(m)).containsEntry("status", "SKIPPED").containsEntry("reason", "SOURCE_CLOSED").containsEntry("next_attempt_at", null);
        assertThat(phones.sentTo(m.getId())).isEmpty();
        assertThat(nts.inboxOf(m.getId())).as("the Inbox item stays").hasSize(1);
    }

    /** Held in quiet hours; closed before 07:00. The open Source, a kind without a gate and a message without a Source of the same batch go. */
    @Test
    void aHeldPushOfAClosedSourceIsNotSent() throws Exception {
        NotificationWorld w = at(LocalTime.of(23, 30));
        Member closed = personWithPhone(w, "Closed One");
        Member open = personWithPhone(w, "Open One");
        Member bill = personWithPhone(w, "Bill One");
        Member none = personWithPhone(w, "No Source");
        UUID id = UUID.randomUUID();
        UUID other = UUID.randomUUID();
        message(w, closed, Source.of(TestSourceGate.KIND, id));
        message(w, open, Source.of(TestSourceGate.KIND, other));
        message(w, bill, Source.of(SourceKinds.BILL, id)); // the same id under another kind
        message(w, none, null);
        nts.process(w.society);
        assertThat(push(closed)).containsEntry("status", "HELD");
        assertThat(gate.questions()).as("nothing was due yet").isEmpty();

        gate.close(id);
        clock.advance(Duration.ofHours(8));
        nts.process(w.society);
        skippedAsClosed(closed);
        assertThat(nts.attemptsOf((UUID) push(closed).get("id"))).singleElement().satisfies(a -> assertThat(a).containsEntry("result", "NOT_SENT").containsEntry("reason", "SOURCE_CLOSED"));
        for (Member m : new Member[] {open, bill, none}) {
            assertThat(push(m)).as(m.getPerson().getName()).containsEntry("status", "SENT");
            assertThat(phones.sentTo(m.getId())).hasSize(1);
        }
        assertThat(gate.questions()).as("one question for the batch, about its own kind, in a read transaction of the society")
                .containsExactly(new TestSourceGate.Question(TestSourceGate.KIND, Set.of(id, other), w.society, true));
        nts.process(w.society);
        skippedAsClosed(closed);
    }

    @Test
    void aQueuedPushAndOneThatWaitsForARetryAreNotSentEither() throws Exception {
        NotificationWorld w = at(LocalTime.NOON);
        Member queued = personWithPhone(w, "Queued One");
        UUID first = UUID.randomUUID();
        message(w, queued, Source.of(TestSourceGate.KIND, first));
        nts.expandOnly(w.society);
        assertThat(push(queued)).containsEntry("status", "QUEUED");
        gate.close(first);
        nts.process(w.society);
        skippedAsClosed(queued);

        Member retry = personWithPhone(w, "Retry One");
        UUID second = UUID.randomUUID();
        phones.answer(SendResult.temporary(DeliveryReason.NO_CONNECTION));
        message(w, retry, Source.of(TestSourceGate.KIND, second));
        nts.process(w.society);
        assertThat(push(retry)).containsEntry("status", "QUEUED").containsEntry("attempt_count", 1);
        gate.close(second);
        clock.advance(Duration.ofMinutes(2));
        nts.process(w.society);
        skippedAsClosed(retry);
    }

    /** A gate that fails holds back its own kind only: tried again later, sent when it answers, Failed after the last try. Never sent unchecked. */
    @Test
    void aGateThatFails() throws Exception {
        NotificationWorld w = at(LocalTime.NOON);
        Member gated = personWithPhone(w, "Gated One");
        Member bill = personWithPhone(w, "Bill One");
        gate.broken(true);
        message(w, gated, Source.of(TestSourceGate.KIND, UUID.randomUUID()));
        message(w, bill, Source.of(SourceKinds.BILL, UUID.randomUUID()));
        nts.process(w.society);
        assertThat(push(bill)).containsEntry("status", "SENT");
        assertThat(push(gated)).containsEntry("status", "QUEUED").containsEntry("attempt_count", 1).containsEntry("claimed_until", null);
        assertThat(phones.sentTo(gated.getId())).isEmpty();
        gate.broken(false);
        clock.advance(Duration.ofMinutes(2));
        nts.process(w.society);
        assertThat(push(gated)).containsEntry("status", "SENT").containsEntry("attempt_count", 2);
        assertThat(phones.sentTo(gated.getId())).hasSize(1);

        Member never = personWithPhone(w, "Never One");
        gate.broken(true);
        message(w, never, Source.of(TestSourceGate.KIND, UUID.randomUUID()));
        for (int i = 0; i < 6; i++) {
            nts.process(w.society);
            clock.advance(Duration.ofMinutes(31));
        }
        assertThat(push(never)).containsEntry("status", "FAILED").containsEntry("reason", "PROVIDER_ERROR").containsEntry("attempt_count", 4);
        assertThat(phones.sentTo(never.getId())).isEmpty();
    }

    /** The dispatcher (messages with a secret) asks too. After a failed gate nothing is Queued: the worker would send the masked text. */
    @Test
    void theDispatcherAsksToo() throws Exception {
        NotificationWorld w = at(LocalTime.NOON);
        UUID id = UUID.randomUUID();
        gate.close(id);
        assertThat(code(w, id)).containsEntry("status", "SKIPPED").containsEntry("reason", "SOURCE_CLOSED");
        assertThat(email.calls()).isEmpty();
        gate.broken(true);
        assertThat(code(w, UUID.randomUUID())).containsEntry("status", "FAILED").containsEntry("reason", "PROVIDER_ERROR");
        assertThat(email.calls()).isEmpty();
        gate.broken(false);
        assertThat(code(w, UUID.randomUUID())).containsEntry("status", "SENT");
        assertThat(email.calls()).hasSize(1);
    }

    private Map<String, Object> code(NotificationWorld w, UUID source) throws Exception {
        Member m = w.person("Code Person", com.hsp.common.security.Role.OWNER);
        w.confirmedEmail(m, "p." + UUID.randomUUID() + "@example.com");
        SocietyContext.runAs(w.society, () -> tx.execute(s -> notifications.requestNow(NotificationRequest.of(F010NotificationTypes.EMAIL_CONFIRMATION_CODE)
                .key("confirmation:" + UUID.randomUUID()).source(Source.of(TestSourceGate.KIND, source)).recipients(RecipientRule.persons(m.getId()))
                .value("code", Value.secret("123456")).build())));
        return nts.delivery(m.getId(), Channel.EMAIL);
    }

    @Test
    void twoGatesOfOneKindAreRefusedAtTheStart() {
        StaticListableBeanFactory beans = new StaticListableBeanFactory(Map.of("one", new TestSourceGate(), "two", new TestSourceGate()));
        assertThatThrownBy(() -> new SourceChecks(beans.getBeanProvider(NotificationSourceGate.class), mock(PlatformTransactionManager.class)))
                .isInstanceOf(IllegalStateException.class).hasMessageContaining(TestSourceGate.KIND);
    }
}
