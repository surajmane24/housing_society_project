package com.hsp.complaint;

import static org.assertj.core.api.Assertions.assertThat;

import com.hsp.common.testsupport.TestLogin.LoggedIn;
import java.time.LocalTime;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** F-009 D-7, AC-14.5: at most one message about comments per complaint and direction in ten minutes of the clock. */
class ComplaintCommentThrottleIT extends ComplaintMessageSupport {

    LoggedIn handler;
    LoggedIn raiser;
    String id;

    @BeforeEach
    void aComplaint() throws Exception {
        at(LocalTime.of(11, 50));
        handler = withPhone(handler());
        raiser = residentWithPhone(handler, "Ramesh Kulkarni");
        id = raised(raiser);
        process(handler);
        time("12:00");
    }

    private void time(String time) {
        timeInIndia(today(), time);
        handler = again(handler);
        raiser = again(raiser);
    }

    private long comments(LoggedIn who) {
        return inbox(who).stream().filter(t -> t.startsWith("New comment")).count();
    }

    @Test
    void fiveCommentsInOneWindow() throws Exception {
        for (int i = 0; i < 5; i++) {
            comment(raiser, id, "Hello " + i);
            reply(handler, id, "Yes " + i);
            process(handler);
        }
        assertThat(comments(handler)).isEqualTo(1);
        assertThat(comments(raiser)).isEqualTo(1);
        time("12:08");
        comment(raiser, id, "Hello?");
        reply(handler, id, "Yes?");
        process(handler);
        assertThat(comments(handler)).isEqualTo(1);
        assertThat(comments(raiser)).isEqualTo(1);
        time("12:10:01");
        comment(raiser, id, "Hello?");
        reply(handler, id, "Yes?");
        process(handler);
        assertThat(comments(handler)).isEqualTo(2);
        assertThat(comments(raiser)).isEqualTo(2);
        assertThat(pushes(raiser)).hasSize(2);
    }

    /** Each complaint has its own window. */
    @Test
    void anotherComplaintIsAnotherMessage() throws Exception {
        String second = raised(raiser);
        reply(handler, id, "Yes");
        reply(handler, second, "Yes");
        process(handler);
        assertThat(inbox(raiser)).containsExactlyInAnyOrder("New comment on complaint " + number(id), "New comment on complaint " + number(second));
    }

    /** What reaches nobody does not use up the window: the comment of the resident right after it still reaches the committee. And a note is no comment. */
    @Test
    void aMessageForNobodyDoesNotSilenceTheNextOne() throws Exception {
        note(handler, id, "He is late with his maintenance");
        reply(handler, id, "We come tomorrow");
        process(handler);
        assertThat(comments(handler)).isZero();
        comment(raiser, id, "Thank you");
        process(handler);
        assertThat(comments(handler)).isEqualTo(1);
        assertThat(comments(raiser)).isEqualTo(1);
        assertThat(requests(handler, "COMPLAINT_COMMENT_ADDED")).isEqualTo(2);
    }

    /** The same when the raiser works for the committee and answers on his own complaint: what a colleague writes right after it still reaches him. */
    @Test
    void whatTheRaiserWritesAsAHandlerDoesNotSilenceAColleague() throws Exception {
        roles(raiser, "OWNER,COMMITTEE_MEMBER");
        raiser = again(raiser);
        reply(raiser, id, "I look at it myself");
        process(handler);
        assertThat(comments(raiser)).isZero();
        reply(handler, id, "I come with you");
        process(handler);
        assertThat(comments(raiser)).isEqualTo(1);
    }

    /** And when the assignee works for the committee no more: the comment of the resident right after the answer of a colleague reaches everybody. */
    @Test
    void anAssigneeWithoutTheRoleDoesNotSilenceTheResident() throws Exception {
        LoggedIn former = committee(handler, "Meera Shah");
        done(handler, id, "assignee", "memberId", former.member().getId());
        roles(former, "TREASURER");
        reply(handler, id, "We come tomorrow");
        process(handler);
        assertThat(comments(former)).isZero();
        comment(raiser, id, "Thank you");
        process(handler);
        assertThat(comments(handler)).isEqualTo(1);
        assertThat(comments(former)).isZero();
    }
}
