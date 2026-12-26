package com.hsp.complaint;

import static org.assertj.core.api.Assertions.assertThat;

import com.hsp.common.security.Role;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import com.hsp.complaint.service.ComplaintClockJob;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/** F-009 AC-13.6 to AC-13.10, AC-13.12, AC-13.13: each reminder at its moment, to the right people, once, and only while its reason holds. */
class ComplaintReminderIT extends ComplaintMessageSupport {

    private static final String NO_ANSWER = "no answer yet";
    private static final String NEAR = "its target date is near";
    private static final String PAST = "past its target date";

    @Autowired ComplaintClockJob job;

    LoggedIn admin;
    LoggedIn meera;
    LoggedIn sunil;
    LoggedIn raiser;
    LocalDate day;

    @BeforeEach
    void people() throws Exception {
        admin = admin(handler(), "Admin");
        db.update("update society_member set status = 'DEACTIVATED' where society_id = ? and id <> ?", admin.society().getId(), admin.member().getId());
        meera = committee(admin, "Meera Shah");
        sunil = committee(admin, "Sunil Patil");
        raiser = residentWithPhone(admin, "Ramesh Kulkarni");
        day = today();
    }

    private void time(int days, String time) {
        timeInIndia(day.plusDays(days), time);
        admin = again(admin);
        meera = again(meera);
        raiser = again(raiser);
    }

    private void run() {
        job.run(admin.society().getId());
        process(admin);
    }

    /** How often this person was reminded so. */
    private long told(LoggedIn who, String what) {
        return inbox(who).stream().filter(t -> t.endsWith("): " + what)).count();
    }

    private void told(String what, int admins, int meeras, int sunils) {
        assertThat(List.of(told(admin, what), told(meera, what), told(sunil, what))).as(what).containsExactly((long) admins, (long) meeras, (long) sunils);
        assertThat(inbox(raiser)).as("nothing for the raiser").noneMatch(t -> t.endsWith(what));
    }

    private void neverTold() {
        run();
        assertThat(requests(admin, "COMPLAINT_SLA_DUE")).isZero();
    }

    /** AC-13.8. Raised at noon, LIFT: "Answer by" is 16:00. */
    @Test
    void noAnswerYet() throws Exception {
        String unassigned = raised(raiser);
        String assigned = raised(raiser);
        done(admin, assigned, "assignee", "memberId", meera.member().getId());
        time(0, "15:59");
        neverTold();
        time(0, "16:01");
        run();
        run();
        told(NO_ANSWER, 1, 2, 1);
        assertThat(inbox(sunil)).last().isEqualTo("Complaint " + number(unassigned) + " (Lift): " + NO_ANSWER);
        assertThat(pushes(sunil)).last().isEqualTo("Complaint " + number(unassigned) + ": " + NO_ANSWER + " | Lift");
        // once per complaint, also when another category gives another "Answer by"
        done(admin, unassigned, "category", "category", "OTHER");
        time(1, "19:59");
        run();
        told(NO_ANSWER, 1, 2, 1);
    }

    /** AC-13.8, AC-13.12: answered, started, resolved or withdrawn in time, or while the server was down. */
    @Test
    void noReminderWithoutAReason() throws Exception {
        String answered = raised(raiser);
        String started = raised(raiser);
        String solved = raised(raiser);
        String withdrawn = raised(raiser);
        time(0, "18:00");
        reply(admin, answered, "We come tomorrow");
        done(admin, started, "start");
        done(admin, solved, "resolve", "note", "Repaired");
        answered(raiser, withdrawn, "withdraw");
        neverTold();
        // Resolved and Closed: nothing about "Solve by" either
        done(admin, answered, "resolve", "note", "Repaired");
        done(admin, started, "resolve", "note", "Repaired");
        time(3, "10:05");
        neverTold();
    }

    /** AC-13.9. PARKING has 7 days: "Solve by" is 20:00 on the 7th day after. */
    @Test
    void theDayBefore() throws Exception {
        String unassigned = raised(raiser, "category", "PARKING");
        String assigned = raised(raiser, "category", "PARKING");
        String quick = raised(raiser);
        done(admin, assigned, "assignee", "memberId", meera.member().getId());
        for (String id : List.of(unassigned, assigned, quick)) {
            reply(admin, id, "We come tomorrow");
        }
        time(1, "10:01");
        neverTold();
        done(admin, quick, "resolve", "note", "Repaired");
        time(6, "09:58");
        neverTold();
        time(6, "10:00");
        run();
        run();
        told(NEAR, 1, 2, 1);
        time(7, "19:59");
        run();
        told(NEAR, 1, 2, 1);
        assertThat(requests(admin, "COMPLAINT_SLA_DUE")).as("a quick category has none").isEqualTo(2);
    }

    /** AC-13.13: the server was down over the moment; what is past its target needs no "tomorrow" any more. */
    @Test
    void theServerWasDown() throws Exception {
        String first = raised(raiser, "category", "PARKING");
        reply(admin, first, "We come tomorrow");
        time(7, "19:00");
        run();
        told(NEAR, 1, 1, 1);
        time(8, "12:00");
        String second = raised(raiser, "category", "PARKING");
        reply(admin, second, "We come tomorrow");
        run();
        told(PAST, 1, 0, 0);
        time(16, "12:00");
        run();
        told(NEAR, 1, 1, 1);
        told(PAST, 2, 0, 0);
    }

    /** AC-13.10. The assignee and every Society Admin, each once; not the others. */
    @Test
    void pastTheTarget() throws Exception {
        String unassigned = raised(raiser);
        String ofMeera = raised(raiser);
        String ofTheAdmin = raised(raiser);
        done(admin, ofMeera, "assignee", "memberId", meera.member().getId());
        done(admin, ofTheAdmin, "assignee", "memberId", admin.member().getId());
        for (String id : List.of(unassigned, ofMeera, ofTheAdmin)) {
            done(admin, id, "start");
        }
        time(2, "19:59");
        neverTold();
        time(2, "20:01");
        run();
        run();
        told(PAST, 3, 1, 0);
        time(4, "12:00");
        run();
        told(PAST, 3, 1, 0);
    }

    /** AC-13.6, AC-13.10: once per "Solve by"; a new one, after a reopening or with another category, is reminded about again. */
    @Test
    void aNewTargetIsANewReminder() throws Exception {
        String reopened = raised(raiser);
        String changed = raised(raiser);
        done(admin, reopened, "start");
        done(admin, changed, "start");
        time(3, "12:00");
        run();
        told(PAST, 2, 0, 0);
        done(admin, changed, "category", "category", "PARKING");
        done(admin, reopened, "resolve", "note", "Repaired");
        answered(raiser, reopened, "not-solved", "reason", "Still stops");
        run();
        told(PAST, 2, 0, 0);
        time(5, "20:01");
        run();
        told(PAST, 3, 0, 0);
        time(6, "10:00");
        run();
        told(NEAR, 1, 1, 1);
        time(7, "20:01");
        run();
        run();
        told(PAST, 4, 0, 0);
    }

    /** AC-13.7: a raiser who works for the committee is reminded as a handler; without the role he never is. */
    @Test
    void aRaiserIsNotRemindedAsARaiser() throws Exception {
        LoggedIn both = withPhone(person(admin, "Both", Role.OWNER, Role.COMMITTEE_MEMBER));
        link(both, flat(admin), "OWNER", null);
        raised(both);
        time(0, "17:00");
        run();
        assertThat(told(both, NO_ANSWER)).isEqualTo(1);
        told(NO_ANSWER, 1, 1, 1);
    }

    /** AC-13.12: the reason went away between the run of the clock and the making of the messages. */
    @Test
    void answeredBeforeTheMessageWasMade() throws Exception {
        String id = raised(raiser);
        String other = raised(raiser);
        process(admin);
        time(0, "17:00");
        job.run(admin.society().getId());
        assertThat(requests(admin, "COMPLAINT_SLA_DUE")).isEqualTo(2);
        reply(admin, id, "We come tomorrow");
        process(admin);
        told(NO_ANSWER, 1, 1, 1);
        assertThat(inbox(admin)).filteredOn(t -> t.endsWith(NO_ANSWER)).containsExactly("Complaint " + number(other) + " (Lift): " + NO_ANSWER);
    }

    /** The rows of the reminders name the moment they are about, in the society of the complaint. */
    @Test
    void whatIsRemembered() throws Exception {
        String id = raised(raiser);
        time(0, "17:00");
        run();
        assertThat(db.queryForList("select r.kind || '|' || (r.target_at = c.answer_by) || '|' || (r.society_id = c.society_id) || '|' || (q.request_key = 'c:' || c.id || ':r:ANSWER_DUE:' || extract(epoch from c.answer_by)::bigint)"
                + " from complaint_reminder r join complaint c on c.id = r.complaint_id join notification_request q on q.source_id = c.id and q.type = 'COMPLAINT_SLA_DUE' where c.id = ?", String.class, UUID.fromString(id)))
                .containsExactly("ANSWER_DUE|true|true|true");
    }
}
