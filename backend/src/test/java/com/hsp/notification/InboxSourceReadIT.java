package com.hsp.notification;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

import com.hsp.common.tenancy.SocietyContext;
import com.hsp.notification.api.NotificationReadState;
import com.hsp.notification.api.NotificationReadState.ReadCounts;
import com.hsp.notification.api.Source;
import com.hsp.notification.repository.InboxItemRepository;
import com.hsp.people.entity.Member;
import java.time.Duration;
import java.time.LocalTime;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/** F-008 T-10 (AC-9.4): a person who opened the Source itself has read the Inbox item about it. */
class InboxSourceReadIT extends SourceTestSupport {

    @Autowired NotificationReadState readState;
    @Autowired InboxItemRepository items;

    private int markRead(UUID society, Member m, Source source) {
        return SocietyContext.runAs(society, () -> readState.markRead(m.getId(), source));
    }

    private Object readAt(Member m, int newest) {
        return nts.inboxOf(m.getId()).get(newest).get("read_at");
    }

    @Test
    void onlyThePersonsOwnItemsOfThatSource() throws Exception {
        NotificationWorld w = at(LocalTime.NOON);
        Source source = Source.of("TEST_KIND", UUID.randomUUID());
        Member a = w.person("Asha Rao", com.hsp.common.security.Role.OWNER);
        Member b = w.person("Binu Rao", com.hsp.common.security.Role.OWNER);
        message(w, a, source);
        message(w, b, source);
        nts.process(w.society);
        clock.advance(Duration.ofSeconds(1));
        message(w, a, Source.of("TEST_KIND", UUID.randomUUID()));
        nts.process(w.society);
        clock.advance(Duration.ofSeconds(1));
        message(w, a, Source.of("OTHER_KIND", source.id()));
        nts.process(w.society);

        assertThat(markRead(new NotificationWorld(login, mvc).society, a, source)).as("bound to another society").isZero();
        assertThat(markRead(w.society, a, source)).isEqualTo(1);
        assertThat(readAt(a, 2)).isNotNull();
        assertThat(readAt(a, 1)).as("another Source").isNull();
        assertThat(readAt(a, 0)).as("the same id under another kind").isNull();
        assertThat(readAt(b, 0)).as("another person").isNull();
        assertThat(SocietyContext.<ReadCounts>runAs(w.society, () -> readState.counts(source))).isEqualTo(new ReadCounts(1, 1));
        mvc.perform(get("/api/v1/me/inbox-items/unread-count").header("Authorization", w.as(a).bearer())).andExpect(jsonPath("$.count").value(2));

        Object first = readAt(a, 2);
        clock.advance(Duration.ofMinutes(1));
        assertThat(markRead(w.society, a, source)).as("again").isZero();
        assertThat(readAt(a, 2)).as("the first time stays").isEqualTo(first);
        assertThat(markRead(w.society, a, Source.of("TEST_KIND", UUID.randomUUID()))).as("no message about it").isZero();
    }

    /** AC-10.3 of F-010 follows by itself: the held push of an item that was read this way is not sent. */
    @Test
    void theHeldPushIsNotSentAnyMore() throws Exception {
        NotificationWorld w = at(LocalTime.of(23, 0));
        Member m = personWithPhone(w, "Early Reader");
        Source source = Source.of("TEST_KIND", UUID.randomUUID());
        message(w, m, source);
        nts.process(w.society);
        assertThat(push(m)).containsEntry("status", "HELD");
        markRead(w.society, m, source);
        clock.advance(Duration.ofHours(9));
        nts.process(w.society);
        assertThat(push(m)).containsEntry("status", "SKIPPED").containsEntry("reason", "ALREADY_READ");
        assertThat(phones.sentTo(m.getId())).isEmpty();
    }

    /** A tap on a push marks the item Read and opens the Source at the same moment: neither save may fail because of the other. */
    @Test
    void theInboxAndTheSourceAtTheSameMoment() throws Exception {
        NotificationWorld w = at(LocalTime.NOON);
        Member m = w.person("Asha Rao", com.hsp.common.security.Role.OWNER);
        Source source = Source.of("TEST_KIND", UUID.randomUUID());
        message(w, m, source);
        nts.process(w.society);
        UUID item = (UUID) nts.inboxOf(m.getId()).getFirst().get("id");
        SocietyContext.runAs(w.society, () -> tx.executeWithoutResult(s -> {
            var loaded = items.findById(item).orElseThrow();
            assertThat(CompletableFuture.supplyAsync(() -> markRead(w.society, m, source)).join()).isEqualTo(1);
            loaded.markRead(clock.instant());
        }));
        assertThat(readAt(m, 0)).isNotNull();
    }
}
