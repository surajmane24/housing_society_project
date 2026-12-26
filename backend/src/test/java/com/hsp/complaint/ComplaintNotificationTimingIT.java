package com.hsp.complaint;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.common.security.Role;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import com.hsp.notification.NotificationTestSupport;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/** F-009 AC-2.10, AC-14.13: with 50 handlers the raise stays within 3 seconds and their Inbox items exist within a minute. The figures are in the log and the dev notes. */
class ComplaintNotificationTimingIT extends ComplaintApiSupport {

    private static final int HANDLERS = 50;

    @Autowired NotificationTestSupport nts;

    @Test
    void fiftyHandlers() throws Exception {
        LoggedIn handler = handler();
        for (int i = 1; i < HANDLERS; i++) {
            person(handler, "Handler " + i, Role.COMMITTEE_MEMBER);
        }
        LoggedIn raiser = owner(handler, "Ramesh Kulkarni");
        long start = System.nanoTime();
        raise(raiser, form(null)).andExpect(status().isCreated());
        long raised = (System.nanoTime() - start) / 1_000_000;
        nts.process(handler.society().getId());
        long all = (System.nanoTime() - start) / 1_000_000;
        System.out.println("ComplaintNotificationTimingIT: 50 handlers, raise " + raised + " ms, all items after " + all + " ms");
        assertThat(db.queryForObject("select count(distinct recipient_member_id) from inbox_item where society_id = ? and type = 'COMPLAINT_RAISED'", Integer.class, handler.society().getId()))
                .isEqualTo(HANDLERS);
        assertThat(raised).isLessThanOrEqualTo(3_000);
        assertThat(all).isLessThanOrEqualTo(60_000);
    }
}
