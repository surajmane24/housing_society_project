package com.hsp.complaint;

import static org.assertj.core.api.Assertions.assertThat;

import com.hsp.common.testsupport.TestLogin.LoggedIn;
import com.hsp.complaint.service.ComplaintClockJob;
import com.hsp.notification.NotificationTestSupport;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.config.AutowireCapableBeanFactory;

/** F-009 AC-9.10, AC-13.12: two servers at the same moment, and a run repeated after a stop. */
class ComplaintClockTwoRunnersIT extends ComplaintApiSupport {

    private static final int EACH = 40;

    @Autowired ComplaintClockJob here;
    @Autowired AutowireCapableBeanFactory beans;
    @Autowired NotificationTestSupport nts;

    private UUID old(LoggedIn raiser, Object... changes) {
        Instant raised = now().minus(Duration.ofDays(20));
        return complaint(raiser, null, with(with(java.util.Map.of(), "raised_at", raised, "answer_by", raised.plus(Duration.ofHours(4)), "solve_from", raised, "solve_by", now().minus(Duration.ofDays(1)),
                "last_public_at", raised), changes).entrySet().stream().flatMap(e -> java.util.stream.Stream.of(e.getKey(), e.getValue())).toArray());
    }

    @Test
    void everythingOnce() throws Exception {
        ComplaintClockJob there = beans.createBean(ComplaintClockJob.class);
        for (int round = 1; round <= 4; round++) {
            LoggedIn handler = handler();
            LoggedIn raiser = owner(handler, "Ramesh Kulkarni");
            UUID society = handler.society().getId();
            List<UUID> resolved = new ArrayList<>();
            for (int i = 0; i < EACH; i++) {
                resolved.add(old(raiser, "status", "RESOLVED", "resolved_at", now().minus(Duration.ofDays(8)), "first_answer_at", now().minus(Duration.ofDays(8))));
                old(raiser);
                old(raiser, "status", "IN_PROGRESS", "first_answer_at", now().minus(Duration.ofDays(19)));
            }
            Callable<Void> one = () -> {
                here.run(society);
                return null;
            };
            Callable<Void> two = () -> {
                there.run(society);
                return null;
            };
            together(List.of(one, two, one, two));
            check(handler, resolved, round);
            // after a stop: everything is found again, and is there already
            here.run(society);
            there.run(society);
            check(handler, resolved, round);
            nts.process(society);
            assertThat(db.queryForObject("select count(*) from inbox_item where recipient_member_id = ? and type = 'COMPLAINT_STATUS_CHANGED'", Integer.class, raiser.member().getId())).isEqualTo(EACH);
        }
    }

    private void check(LoggedIn handler, List<UUID> resolved, int round) {
        for (UUID id : resolved) {
            assertThat(kinds(id)).as("round %s", round).containsExactly("AUTO_CLOSED");
            assertThat(row(id)).containsEntry("status", "CLOSED").containsEntry("state_version", 1L);
        }
        UUID society = handler.society().getId();
        assertThat(db.queryForList("select kind || ' ' || count(*) || ' ' || count(distinct complaint_id) from complaint_reminder where society_id = ? group by kind order by kind", String.class, society))
                .containsExactly("ANSWER_DUE 40 40", "PAST_TARGET 80 80");
        assertThat(db.queryForList("select type || ' ' || count(*) from notification_request where society_id = ? and type in ('COMPLAINT_SLA_DUE', 'COMPLAINT_STATUS_CHANGED') group by type order by type",
                String.class, society)).containsExactly("COMPLAINT_SLA_DUE 120", "COMPLAINT_STATUS_CHANGED 40");
        assertThat(db.queryForObject("select count(*) from audit_log where society_id = ? and action = 'COMPLAINT_AUTO_CLOSED'", Integer.class, society)).isEqualTo(EACH);
    }
}
