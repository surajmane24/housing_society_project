package com.hsp.complaint;

import static org.assertj.core.api.Assertions.assertThat;

import com.hsp.common.security.Role;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import com.hsp.complaint.service.ComplaintClockJob;
import java.time.DayOfWeek;
import java.time.Duration;
import java.time.LocalDate;
import java.time.temporal.TemporalAdjusters;
import java.util.List;
import java.util.TimeZone;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/** F-009 AC-13.11: Monday at 10:00 in India, whatever the zone of the server; each person his own number. */
class ComplaintWeeklySummaryIT extends ComplaintMessageSupport {

    @Autowired ComplaintClockJob job;

    private final TimeZone zone = TimeZone.getDefault();
    LoggedIn admin;
    LoggedIn meera;
    LoggedIn sunil;
    LoggedIn raiser;
    LocalDate monday;

    @BeforeEach
    void people() throws Exception {
        TimeZone.setDefault(TimeZone.getTimeZone("UTC"));
        monday = today().with(TemporalAdjusters.next(DayOfWeek.MONDAY));
        admin = withPhone(handler());
        roles(admin, "SOCIETY_ADMIN");
        meera = committee(admin, "Meera Shah");
        sunil = committee(admin, "Sunil Patil");
        raiser = residentWithPhone(admin, "Ramesh Kulkarni");
    }

    @AfterEach
    void theZoneAgain() {
        TimeZone.setDefault(zone);
    }

    /** Past its target since a day before the Monday; the reminder of the day itself is not looked at here. */
    private void late(LoggedIn assignee, Object... changes) {
        UUID id = complaint(raiser, null, with(with(java.util.Map.of(), "solve_by", monday.minusDays(1).atTime(12, 0).atZone(java.time.ZoneOffset.UTC).toInstant(), "answer_by",
                now().plus(Duration.ofDays(30)), "first_answer_at", now()), changes).entrySet().stream().flatMap(e -> java.util.stream.Stream.of(e.getKey(), e.getValue())).toArray());
        if (assignee != null) {
            db.update("update complaint set assignee_member_id = ?, assigned_by_member_id = ?, assigned_at = now() where id = ?", assignee.member().getId(), admin.member().getId(), id);
        }
    }

    private void run(LocalDate day, String time) {
        timeInIndia(day, time);
        job.run(admin.society().getId());
        process(admin);
    }

    private List<String> summaries(LoggedIn who) {
        return inbox(who).stream().filter(t -> t.endsWith("past their target date")).toList();
    }

    @Test
    void eachHisOwnNumber() {
        late(meera);
        late(meera, "status", "IN_PROGRESS");
        late(sunil, "status", "RESOLVED", "resolved_at", now());
        late(null);
        late(admin);
        late(raiser); // no handler: counts for the society only
        run(monday, "09:58");
        assertThat(requests(admin, "COMPLAINT_OVERDUE_SUMMARY")).isZero();
        run(monday, "10:00");
        run(monday, "10:05");
        run(monday, "23:59");
        assertThat(summaries(admin)).containsExactly("5 complaints are past their target date");
        assertThat(summaries(meera)).containsExactly("2 complaints are past their target date");
        assertThat(summaries(sunil)).as("his is resolved").isEmpty();
        assertThat(summaries(raiser)).isEmpty();
        assertThat(db.queryForMap("select request_key, source_kind, source_id from notification_request where society_id = ? and type = 'COMPLAINT_OVERDUE_SUMMARY'", admin.society().getId()))
                .containsEntry("request_key", "summary:" + monday).containsEntry("source_kind", "COMPLAINT_LIST").containsEntry("source_id", admin.society().getId());
        run(monday.plusDays(1), "10:00");
        assertThat(summaries(admin)).hasSize(1);
        run(monday.plusDays(7), "12:00");
        assertThat(summaries(admin)).as("a week later, also when the server was down at 10:00").hasSize(2);
    }

    /** "Solve by" is 20:00: what passes its target on the Monday evening waits for the next summary. */
    @Test
    void noneForNothing() {
        late(meera, "solve_by", monday.atTime(20, 0).atZone(com.hsp.common.time.BusinessTime.ASIA_KOLKATA).toInstant());
        run(monday, "10:00");
        run(monday, "21:00");
        assertThat(requests(admin, "COMPLAINT_OVERDUE_SUMMARY")).isZero();
        run(monday.plusDays(1), "10:00");
        assertThat(requests(admin, "COMPLAINT_OVERDUE_SUMMARY")).isZero();
    }

    /** In Kolkata it is already Monday 04:30 when it is Sunday 23:00 in London; and 10:00 in London is no 10:00 here. */
    @Test
    void theDayIsThatOfIndia() {
        late(meera);
        run(monday, "04:30");
        assertThat(requests(admin, "COMPLAINT_OVERDUE_SUMMARY")).isZero();
        run(monday.plusDays(1), "04:30"); // still Monday in UTC
        assertThat(requests(admin, "COMPLAINT_OVERDUE_SUMMARY")).isZero();
    }

    /** Everything solved between the run and the making of the messages. */
    @Test
    void solvedMeanwhile() {
        late(meera);
        timeInIndia(monday, "10:00");
        job.run(admin.society().getId());
        db.update("update complaint set status = 'RESOLVED', resolved_at = now() where society_id = ?", admin.society().getId());
        process(admin);
        assertThat(summaries(admin)).isEmpty();
        assertThat(summaries(meera)).isEmpty();
    }

    /** "Open" leads to the list, for handlers. */
    @Test
    void open() throws Exception {
        late(meera);
        run(monday, "10:00");
        db.update("delete from inbox_item where recipient_member_id = ? and type <> 'COMPLAINT_OVERDUE_SUMMARY'", meera.member().getId());
        assertThat(canOpen(meera)).isTrue();
        db.update("update society_member set roles = ?::varchar[] where id = ?", "{" + Role.TREASURER + "}", meera.member().getId());
        assertThat(canOpen(meera)).isFalse();
    }
}
