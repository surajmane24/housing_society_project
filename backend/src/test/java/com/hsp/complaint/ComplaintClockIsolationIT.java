package com.hsp.complaint;

import static org.assertj.core.api.Assertions.assertThat;

import com.hsp.common.testsupport.TestLogin.LoggedIn;
import com.hsp.complaint.service.ComplaintClockJob;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;

/** F-009 AC-9.10, AC-13.13: a complaint, a part or a society with a problem does not stop the others, and is done as soon as the problem is gone. */
@ExtendWith(OutputCaptureExtension.class)
class ComplaintClockIsolationIT extends ComplaintApiSupport {

    @Autowired ComplaintClockJob job;

    @AfterEach
    void noProblemAnyMore() {
        db.execute("drop trigger if exists clock_test on complaint_entry");
        db.execute("drop function if exists clock_test()");
    }

    /** Whoever writes a line of the history that fits the condition gets an error. Ids are our own, so nothing foreign is put together here. */
    private void problemWhen(String condition) {
        noProblemAnyMore();
        db.execute("create function clock_test() returns trigger language plpgsql as 'begin raise exception ''a problem made by the test''; end'");
        db.execute("create trigger clock_test before insert on complaint_entry for each row when (" + condition + ") execute function clock_test()");
    }

    private List<UUID> resolved(LoggedIn handler, int count) {
        LoggedIn raiser = owner(handler, "Ramesh Kulkarni");
        List<UUID> out = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            out.add(complaint(raiser, null, "status", "RESOLVED", "title", "Titleqq", "resolved_at", now(), "first_answer_at", now()));
        }
        return out;
    }

    private long open(List<UUID> ids) {
        return ids.stream().filter(id -> !row(id).get("status").equals("CLOSED")).count();
    }

    @Test
    void anotherSocietyGoesOn(CapturedOutput output) {
        LoggedIn first = handler();
        LoggedIn second = handler();
        List<UUID> broken = resolved(first, 7);
        List<UUID> fine = resolved(second, 3);
        UUID unanswered = complaint(owner(first, "Asha Rao"), null);
        clock.advance(Duration.ofDays(7).plusMinutes(1));
        problemWhen("new.society_id = '" + first.society().getId() + "'");
        job.runOnce();
        assertThat(open(broken)).isEqualTo(7);
        assertThat(open(fine)).isZero();
        assertThat(db.queryForObject("select count(*) from complaint_reminder where complaint_id = ?", Integer.class, unanswered)).as("the other parts of the same society").isEqualTo(2);
        assertThat(output.getAll()).contains("society " + first.society().getId() + ", closed failed").doesNotContain("Titleqq");
        noProblemAnyMore();
        job.runOnce();
        assertThat(open(broken)).isZero();
    }

    @Test
    void oneComplaintDoesNotStopTheOthers(CapturedOutput output) {
        LoggedIn handler = handler();
        List<UUID> all = resolved(handler, 12);
        clock.advance(Duration.ofDays(7).plusMinutes(1));
        problemWhen("new.complaint_id in ('" + all.get(4) + "', '" + all.get(9) + "')");
        job.run(handler.society().getId());
        assertThat(open(all)).isEqualTo(2);
        assertThat(row(all.get(4))).containsEntry("status", "RESOLVED").containsEntry("state_version", 0L);
        assertThat(kinds(all.get(4))).isEmpty();
        assertThat(output.getAll()).contains("complaint " + all.get(4) + " was left out", "complaint " + all.get(9) + " was left out").doesNotContain("Titleqq");
        noProblemAnyMore();
        job.run(handler.society().getId());
        assertThat(open(all)).isZero();
    }
}
