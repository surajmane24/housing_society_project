package com.hsp.complaint;

import static org.assertj.core.api.Assertions.assertThat;

import com.hsp.common.testsupport.TestLogin.LoggedIn;
import com.hsp.complaint.service.ComplaintClockJob;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/** F-009 AC-13.13: a society with 5,000 complaints that are not closed, all due for everything at once: one run within 60 seconds. The figure is in the log and the dev notes. */
class ComplaintClockTimingIT extends ComplaintApiSupport {

    @Autowired ComplaintClockJob job;

    @Test
    void fiveThousand() {
        LoggedIn handler = handler();
        LoggedIn raiser = owner(handler, "Ramesh Kulkarni");
        assertThat(db.update("insert into complaint (id, society_id, created_at, created_by, updated_at, updated_by, number, category, about, title, description, status, resolved_at, raised_by_member_id, raised_at,"
                + " answer_by, solve_from, solve_by, last_public_at, request_key, request_hash) select gen_random_uuid(), ?, now(), 'test', now(), 'test', i, 'LIFT', 'COMMON_AREA', 'Lift stops',"
                + " 'It stops between two floors.', (array['OPEN','IN_PROGRESS','OPEN','RESOLVED'])[1 + i % 4], case when i % 4 = 3 then now() - interval '8 days' end, ?, now() - interval '20 days',"
                + " now() - interval '19 days', now() - interval '20 days', now() - interval '10 days', now() - interval '20 days', gen_random_uuid(), repeat('0', 64) from generate_series(1, 5000) i",
                handler.society().getId(), raiser.member().getId())).isEqualTo(5_000);
        for (String run : new String[] {"everything due", "nothing due"}) {
            long start = System.nanoTime();
            job.run(handler.society().getId());
            long ms = (System.nanoTime() - start) / 1_000_000;
            System.out.println("ComplaintClockTimingIT: 5000 complaints, " + run + " " + ms + " ms");
            assertThat(ms).as(run).isLessThanOrEqualTo(60_000);
            assertThat(db.queryForObject("select count(*) from complaint where society_id = ? and closed_how = 'AUTO'", Integer.class, handler.society().getId())).isEqualTo(1_250);
            assertThat(db.queryForObject("select count(*) from complaint_reminder where society_id = ?", Integer.class, handler.society().getId())).as("2,500 without an answer, 3,750 past the target").isEqualTo(6_250);
            assertThat(db.queryForObject("select count(*) from notification_request where society_id = ? and type = 'COMPLAINT_SLA_DUE'", Integer.class, handler.society().getId())).isEqualTo(6_250);
        }
    }
}
