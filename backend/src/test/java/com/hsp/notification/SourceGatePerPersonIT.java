package com.hsp.notification;

import static org.assertj.core.api.Assertions.assertThat;

import com.hsp.common.tenancy.SocietyContext;
import com.hsp.notification.api.Channel;
import com.hsp.notification.api.NotificationRequest;
import com.hsp.notification.api.NotificationSourceGate.Waiting;
import com.hsp.notification.api.RecipientRule;
import com.hsp.notification.api.Source;
import com.hsp.notification.api.Value;
import com.hsp.people.entity.Member;
import java.time.Duration;
import java.time.LocalTime;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/** F-009 T-19 (AC-14.9, ADR-016 amendment 2026-12-25): a gate may answer for each person and request, just before the send. */
class SourceGatePerPersonIT extends SourceTestSupport {

    @Autowired TestPersonGate people;

    @BeforeEach
    @AfterEach
    void cleanGate() {
        people.reset();
    }

    private String request(NotificationWorld w, UUID source, Member... to) {
        String key = "private:" + UUID.randomUUID();
        UUID[] ids = java.util.Arrays.stream(to).map(Member::getId).toArray(UUID[]::new);
        SocietyContext.runAs(w.society, () -> tx.execute(s -> notifications.request(NotificationRequest.of(NotificationTestTypes.NOTICE).key(key).source(Source.of(TestPersonGate.KIND, source))
                .recipients(RecipientRule.persons(ids)).value("flat", Value.text("Q-1")).value("amount", Value.omit()).value("when", Value.omit()).value("month", Value.omit())
                .value("note", Value.omit()).value("kind", Value.omit()).build())));
        return key;
    }

    private void skipped(Member m) {
        assertThat(push(m)).containsEntry("status", "SKIPPED").containsEntry("reason", "SOURCE_CLOSED").containsEntry("next_attempt_at", null);
        assertThat(phones.sentTo(m.getId())).isEmpty();
        assertThat(nts.inboxOf(m.getId())).as("the Inbox item stays").hasSize(1);
    }

    private void sent(Member m) {
        assertThat(push(m)).containsEntry("status", "SENT");
        assertThat(phones.sentTo(m.getId())).hasSize(1);
    }

    /** One request about one Source, two people: closed for one of them while both pushes are held. */
    @Test
    void closedForOneOfTwoPeople() throws Exception {
        NotificationWorld w = at(LocalTime.of(23, 30));
        Member gone = personWithPhone(w, "Gone One");
        Member stays = personWithPhone(w, "Stays One");
        UUID source = UUID.randomUUID();
        String key = request(w, source, gone, stays);
        nts.process(w.society);
        assertThat(push(gone)).containsEntry("status", "HELD");
        assertThat(push(stays)).containsEntry("status", "HELD");
        assertThat(people.questions()).as("nothing was due yet").isEmpty();

        people.closePerson(gone.getId());
        clock.advance(Duration.ofHours(8));
        nts.process(w.society);
        skipped(gone);
        sent(stays);
        assertThat(people.questions()).as("one question for the batch, with the person, the type and the key of the request").singleElement().satisfies(q -> assertThat(q)
                .containsExactlyInAnyOrder(new Waiting(source, gone.getId(), NotificationTestTypes.NOTICE, key), new Waiting(source, stays.getId(), NotificationTestTypes.NOTICE, key)));
        nts.process(w.society);
        skipped(gone);
    }

    /** Two requests about one Source to one person: the key tells them apart. */
    @Test
    void closedForOneOfTwoRequests() throws Exception {
        NotificationWorld w = at(LocalTime.of(23, 30));
        Member m = personWithPhone(w, "Both Of Them");
        UUID source = UUID.randomUUID();
        String old = request(w, source, m);
        request(w, source, m);
        nts.process(w.society);
        people.closeKey(old);
        clock.advance(Duration.ofHours(8));
        nts.process(w.society);
        assertThat(nts.deliveriesOf(m.getId())).filteredOn(d -> d.get("channel").equals(Channel.PUSH.name())).extracting(d -> d.get("status")).containsExactlyInAnyOrder("SKIPPED", "SENT");
        assertThat(phones.sentTo(m.getId())).hasSize(1);
    }

    /** Never sent unchecked: it waits and the gate is asked again, also about who is gone by then. The gate of another kind is not touched. */
    @Test
    void aGateThatThrowsIsAskedAgain() throws Exception {
        NotificationWorld w = at(LocalTime.NOON);
        Member gone = personWithPhone(w, "Gone One");
        Member stays = personWithPhone(w, "Stays One");
        Member other = personWithPhone(w, "Other Kind");
        people.broken(true);
        request(w, UUID.randomUUID(), gone, stays);
        message(w, other, Source.of(TestSourceGate.KIND, UUID.randomUUID()));
        nts.process(w.society);
        sent(other);
        for (Member m : new Member[] {gone, stays}) {
            assertThat(push(m)).containsEntry("status", "QUEUED").containsEntry("attempt_count", 1).containsEntry("claimed_until", null);
            assertThat(phones.sentTo(m.getId())).isEmpty();
        }
        people.broken(false);
        people.closePerson(gone.getId());
        clock.advance(Duration.ofMinutes(2));
        nts.process(w.society);
        skipped(gone);
        sent(stays);
    }
}
