package com.hsp.complaint;

import static org.assertj.core.api.Assertions.assertThat;

import com.hsp.common.ops.OperatorMail;
import com.hsp.common.ops.OperatorWarningStore;
import com.hsp.common.ops.OperatorWarnings;
import com.hsp.common.ops.OpsProperties;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import com.hsp.complaint.service.ComplaintClockJob;
import com.hsp.complaint.store.ComplaintStore;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * B-073, AC-B073.1, .4, .5, .6 on the real clock of the complaints and the real table: when the operator is warned and how often. The mail itself is
 * {@code OperatorMailIT}, the memory {@code MemoryWatchTest}.
 */
@ExtendWith(OutputCaptureExtension.class)
class OperatorWarningsIT extends ComplaintApiSupport {

    /** One server: its own job and its own warnings over the shared database. */
    private record Server(ComplaintClockJob job, OperatorWarnings warnings) {}

    /** Everything it was asked to send. */
    private static final class Recorder implements OperatorMail {

        final List<String> sent = new CopyOnWriteArrayList<>();
        volatile Result answer = Result.ACCEPTED;
        volatile int tries;

        @Override
        public boolean takePlace() {
            return true;
        }

        @Override
        public Result send(String to, String subject, String text) {
            tries++;
            if (answer == Result.ACCEPTED) {
                sent.add(to + "|" + subject + "|" + text);
            }
            return answer;
        }
    }

    @Autowired ComplaintStore complaints;
    @Autowired ComplaintClockJob job;
    @Autowired TransactionTemplate tx;
    @Autowired OperatorWarningStore warningStore;
    private final Recorder mail = new Recorder();
    private Server server;

    @BeforeEach
    void setUp() {
        db.update("delete from operator_warning");
        server = server("operator@hsp.test");
    }

    @AfterEach
    void clean() {
        problemGone();
        db.update("delete from operator_warning");
        clock.reset();
    }

    private Server server(String address) {
        OperatorWarnings w = new OperatorWarnings(warningStore, mail, new OpsProperties(address, "server-1", 12, false, 0, List.of(Duration.ZERO, Duration.ofMillis(10))), clock);
        try {
            // the class with the work is not public, so it comes from the job of the application
            Object work = ReflectionTestUtils.getField(job, "work");
            return new Server((ComplaintClockJob) ComplaintClockJob.class.getConstructors()[0].newInstance(complaints, work, tx, w, false), w);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    private void problemGone() {
        db.execute("drop trigger if exists warning_test on complaint_entry");
        db.execute("drop function if exists warning_test()");
    }

    private void problemWith(UUID complaint) {
        problemGone();
        db.execute("create function warning_test() returns trigger language plpgsql as 'begin raise exception ''a problem made by the test''; end'");
        db.execute("create trigger warning_test before insert on complaint_entry for each row when (new.complaint_id = '" + complaint + "') execute function warning_test()");
    }

    /** A complaint that is due to be closed. */
    private UUID due(LoggedIn handler) {
        LoggedIn raiser = owner(handler, "Ramesh Kulkarni");
        UUID id = complaint(raiser, null, "status", "RESOLVED", "title", "Titleqq", "resolved_at", now(), "first_answer_at", now());
        clock.advance(Duration.ofDays(7).plusMinutes(1));
        return id;
    }

    private void runs(int n, Server... servers) {
        for (int i = 0; i < n; i++) {
            for (Server s : servers) {
                s.job().runOnce();
            }
            clock.advance(Duration.ofMinutes(5));
        }
    }

    /** The mails so far; waits a moment for the thread of the warnings. */
    private List<String> mails(int expected) throws InterruptedException {
        for (int i = 0; i < 100 && mail.sent.size() < expected; i++) {
            Thread.sleep(20);
        }
        Thread.sleep(100);
        return mail.sent;
    }

    private static List<String> lines(CapturedOutput log) {
        return log.getAll().lines().filter(l -> l.contains("Operator warning:")).toList();
    }

    /** AC-B073.1, .4, .5: 12 runs, one mail and one line with ids only; again after 24 hours; "ended" once. */
    @Test
    void aComplaintThatFailsInEveryRunIsToldOnceADayAndWhenItEnds(CapturedOutput log) throws Exception {
        LoggedIn handler = handler();
        UUID broken = due(handler);
        problemWith(broken);
        runs(11, server);
        assertThat(mails(0)).isEmpty();
        assertThat(lines(log)).isEmpty();

        runs(1, server);
        assertThat(mails(1)).singleElement().asString().startsWith("operator@hsp.test|HSP warning: a complaint fails in every run|").contains("in 12 runs in a row")
                .contains(broken.toString(), handler.society().getId().toString());
        assertThat(lines(log)).singleElement().asString().contains(broken.toString());
        for (String personal : List.of("Titleqq", "Ramesh", "Kulkarni", handler.society().getName(), "+91", "a problem made by the test")) {
            assertThat(String.join("\n", mail.sent) + String.join("\n", lines(log))).doesNotContain(personal);
        }

        runs(24 * 12 - 1, server); // the rest of the day
        assertThat(mails(1)).hasSize(1);
        runs(2, server);
        assertThat(mails(2)).hasSize(2);
        assertThat(mail.sent.getLast()).contains("fails in every run");

        problemGone();
        runs(3, server);
        assertThat(mails(3)).hasSize(3);
        assertThat(mail.sent.getLast()).contains("HSP warning: ended: a complaint fails in every run").contains(broken.toString());
        runs(5, server);
        assertThat(mails(3)).as("told once").hasSize(3);
        assertThat(lines(log)).hasSize(3);
    }

    /** Two servers see the same complaint in the same run: it is one run, and one of them tells it. */
    @Test
    void twoServersCountARunOnceAndWarnOnce(CapturedOutput log) throws Exception {
        problemWith(due(handler()));
        Server second = server("operator@hsp.test");
        runs(11, server, second);
        assertThat(mails(0)).isEmpty();
        runs(3, server, second);
        assertThat(mails(1)).hasSize(1);
        assertThat(lines(log)).hasSize(1);
    }

    /** AC-B073.5: a problem that ends before the operator heard of it is never told; one that comes back within the day is not told again before 24 hours. */
    @Test
    void aShortProblemIsNotTold() throws Exception {
        UUID broken = due(handler());
        problemWith(broken);
        runs(5, server);
        db.execute("alter table complaint_entry disable trigger warning_test");
        db.update("update complaint set resolved_at = ? where id = ?", java.sql.Timestamp.from(clock.instant()), broken); // not due any more
        runs(3, server);
        assertThat(mails(0)).isEmpty();
        Map<String, Object> row = db.queryForMap("select fail_count, ended_at, last_sent_at from operator_warning");
        assertThat(row).containsEntry("fail_count", 5).containsEntry("last_sent_at", null);
        assertThat(row.get("ended_at")).isNotNull();
    }

    /** AC-B073.6: without an address the line is there and no mail is tried. */
    @Test
    void withoutAnAddressOnlyTheLineIsWritten(CapturedOutput log) throws Exception {
        problemWith(due(handler()));
        runs(13, server(""));
        assertThat(mails(0)).isEmpty();
        assertThat(mail.tries).isZero();
        assertThat(lines(log)).hasSize(1);
    }

    /** A mail server that does not take it: tried again, then said in the log; the clock goes on. */
    @Test
    void aMailThatCannotBeSentIsInTheLog(CapturedOutput log) throws Exception {
        mail.answer = OperatorMail.Result.TRY_AGAIN;
        problemWith(due(handler()));
        runs(12, server);
        for (int i = 0; i < 100 && lines(log).size() < 2; i++) {
            Thread.sleep(20);
        }
        assertThat(mail.tries).isEqualTo(2);
        assertThat(lines(log).getLast()).contains("the mail was not sent").doesNotContain("operator@hsp.test");
    }

    /** V36: a warning that ended 30 days ago goes, and one of a server that is gone. */
    @Test
    void oldWarningsAreRemoved() {
        String add = "insert into operator_warning (cause, kind, first_seen_at, last_seen_at, ended_at) values (?, 'MEMORY_HIGH', now(), now() - make_interval(days => ?), now() - make_interval(days => ?))";
        db.update(add, "ended-31", 31, 31);
        db.update(add, "ended-29", 29, 29);
        db.update(add, "open-91", 91, null);
        db.update(add, "open-89", 89, null);
        assertThat(warningStore.purge()).isEqualTo(2);
        assertThat(db.queryForList("select cause from operator_warning order by cause", String.class)).containsExactly("ended-29", "open-89");
    }
}
