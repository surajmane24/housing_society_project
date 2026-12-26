package com.hsp.complaint;

import static org.assertj.core.api.Assertions.assertThat;

import com.hsp.common.security.Role;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import com.hsp.complaint.service.ComplaintClockJob;
import java.time.LocalTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/** F-009 AC-14.9, AC-13.12, D-3, B-064: a push that waited for the end of the quiet hours goes only to who may still see the complaint, and only while its reason holds. */
class ComplaintHeldPushIT extends ComplaintMessageSupport {

    @Autowired ComplaintClockJob job;

    LoggedIn admin;
    LoggedIn meera;
    LoggedIn sunil;
    LoggedIn raiser;
    UUID flat;

    @BeforeEach
    void people() throws Exception {
        admin = withPhone(handler());
        roles(admin, "SOCIETY_ADMIN");
        meera = committee(admin, "Meera Shah");
        sunil = committee(admin, "Sunil Patil");
        raiser = withPhone(person(admin, "Ramesh Kulkarni", Role.OWNER));
        flat = flat(admin);
        link(raiser, flat, "OWNER", null);
    }

    private void time(int days, String time) {
        timeInIndia(today().plusDays(days), time);
        admin = again(admin);
        meera = again(meera);
        raiser = again(raiser);
    }

    /** What was sent until now is forgotten. */
    private void evening() {
        process(admin);
        phones.reset();
        time(0, "22:30");
    }

    private void theNextMorning() {
        process(admin);
        assertThat(phones.sentTo(admin.member().getId())).as("held for the quiet hours").isEmpty();
        time(1, "07:01");
        process(admin);
    }

    private Map<String, Object> last(LoggedIn who) {
        return deliveries(who).stream().filter(d -> d.get("channel").equals("PUSH")).reduce((a, b) -> b).orElseThrow();
    }

    private void skipped(LoggedIn who) throws Exception {
        assertThat(last(who)).containsEntry("status", "SKIPPED").containsEntry("reason", "SOURCE_CLOSED");
        assertThat(pushes(who)).isEmpty();
    }

    /** Which society asks for which complaint: about his flat, so that he loses sight of it with the flat. */
    private String ofHisFlat() throws Exception {
        return read(raise(raiser, form(flat)).andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isCreated()), "$.id");
    }

    /** (a), and the second scene of AC-14.9. */
    @Test
    void theRaiserMovedOutInTheNight() throws Exception {
        String id = ofHisFlat();
        evening();
        done(admin, id, "resolve", "note", "Repaired");
        process(admin);
        assertThat(last(raiser)).containsEntry("status", "HELD");
        time(0, "23:00");
        moveOut(raiser, flat);
        theNextMorning();
        skipped(raiser);
        assertThat(inbox(raiser)).as("the Inbox item stays").containsExactly("Complaint " + number(id) + ": marked as solved");
        assertThat(canOpen(raiser)).isFalse();
    }

    /** (b), and the first scene of AC-14.9: one answer for each person, not one for the complaint. */
    @Test
    void oneHandlerLostTheRoleInTheNight() throws Exception {
        evening();
        String id = raised(raiser);
        process(admin);
        assertThat(List.of(last(meera).get("status"), last(sunil).get("status"))).containsOnly("HELD");
        time(0, "23:00");
        roles(meera, "TREASURER");
        theNextMorning();
        skipped(meera);
        assertThat(inbox(meera)).hasSize(1);
        assertThat(canOpen(meera)).isFalse();
        assertThat(pushes(sunil)).containsExactly("New complaint " + number(id) + " | Lift");
        assertThat(pushes(admin)).hasSize(1);
    }

    /** A handler who also lives there, and lost the role, is a neighbour: his own flat does not show him the complaint of somebody else. */
    @Test
    void aFlatIsNoReplacementForTheRole() throws Exception {
        roles(meera, "COMMITTEE_MEMBER,OWNER");
        link(meera, flat, "OWNER", null);
        evening();
        ofHisFlat();
        String own = raised(meera);
        done(admin, own, "start");
        process(admin);
        roles(meera, "OWNER");
        theNextMorning();
        assertThat(pushes(meera)).as("about his own complaint only").containsExactly("Complaint " + number(own) + ": the committee has started work | Open the complaint to read it.");
    }

    /** (c) AC-13.12, E-21. */
    @Test
    void theReasonOfAReminderIsGone() throws Exception {
        String solved = raised(raiser);
        String late = raised(raiser);
        done(admin, solved, "assignee", "memberId", meera.member().getId());
        done(admin, solved, "start");
        done(admin, late, "assignee", "memberId", meera.member().getId());
        done(admin, late, "start");
        time(2, "19:00");
        evening();
        job.run(admin.society().getId());
        process(admin);
        assertThat(inbox(meera)).filteredOn(t -> t.endsWith("past its target date")).hasSize(2);
        done(admin, solved, "resolve", "note", "Repaired");
        theNextMorning();
        assertThat(pushes(meera)).containsExactly("Complaint " + number(late) + ": past its target date | Lift");
        assertThat(pushes(admin)).containsExactly("Complaint " + number(late) + ": past its target date | Lift");
    }

    /** (c): "no answer yet", and an answer in the night; assigned to somebody else in the night. */
    @Test
    void answeredOrAssignedInTheNight() throws Exception {
        time(0, "17:00"); // "Answer by" of LIFT is 09:00 tomorrow
        String answered = raised(raiser);
        String assigned = raised(raiser);
        String nothing = raised(raiser);
        time(1, "21:00");
        process(admin);
        phones.reset();
        time(0, "22:30");
        job.run(admin.society().getId());
        process(admin);
        reply(admin, answered, "We come tomorrow");
        done(admin, assigned, "assignee", "memberId", meera.member().getId());
        theNextMorning();
        String end = ": no answer yet | Lift";
        assertThat(pushes(sunil)).containsExactly("Complaint " + number(nothing) + end);
        assertThat(pushes(meera)).containsExactlyInAnyOrder("Complaint " + number(nothing) + end, "Complaint " + number(assigned) + end,
                "Complaint " + number(assigned) + " was assigned to you | Open the complaint to read it.");
    }

    /** A new target since: the reminder is about the old one. */
    @Test
    void anotherTargetInTheNight() throws Exception {
        String id = raised(raiser);
        done(admin, id, "start");
        time(2, "19:00");
        evening();
        job.run(admin.society().getId());
        process(admin);
        done(admin, id, "category", "category", "BUILDING_REPAIRS");
        theNextMorning();
        skipped(admin);
    }

    /** (d) */
    @Test
    void anotherOneWasAssignedInTheNight() throws Exception {
        String id = raised(raiser);
        evening();
        done(admin, id, "assignee", "memberId", meera.member().getId());
        process(admin);
        done(admin, id, "assignee", "memberId", sunil.member().getId());
        theNextMorning();
        skipped(meera);
        assertThat(pushes(sunil)).containsExactly("Complaint " + number(id) + " was assigned to you | Open the complaint to read it.");
    }

    /** The weekly list, whose Source is the society. */
    @Test
    void theWeeklyListIsEmptyNow() throws Exception {
        String id = raised(raiser);
        done(admin, id, "assignee", "memberId", meera.member().getId());
        done(admin, id, "start");
        // a Monday at least 3 days ahead: "Solve by" of a lift is 20:00 two days after the raising, so on a Saturday the next Monday is too early
        time(3 + (8 - today().plusDays(3).getDayOfWeek().getValue()) % 7, "12:00");
        job.run(admin.society().getId());
        process(admin);
        phones.reset();
        time(7, "22:30"); // the server was down all day
        job.run(admin.society().getId());
        process(admin);
        assertThat(inbox(meera)).filteredOn(t -> t.equals("1 complaints are past their target date")).hasSize(2);
        roles(meera, "TREASURER");
        theNextMorning();
        skipped(meera);
        assertThat(pushes(admin)).containsExactly("1 complaints are past their target date | Open the list to see them.");
    }

    /** (e), in the same night as everything else: nothing changed, so everybody gets his. */
    @Test
    void nothingChanged() throws Exception {
        String id = raised(raiser);
        evening();
        done(admin, id, "assignee", "memberId", meera.member().getId());
        done(admin, id, "resolve", "note", "Repaired");
        comment(raiser, id, "Thank you");
        theNextMorning();
        assertThat(pushes(raiser)).hasSize(1);
        assertThat(pushes(meera)).containsExactlyInAnyOrder("Complaint " + number(id) + " was assigned to you | Open the complaint to read it.",
                "New comment on complaint " + number(id) + " | Open the complaint to read it.");
        assertThat(LocalTime.of(7, 1)).isEqualTo(java.time.LocalTime.ofInstant(clock.instant(), com.hsp.common.time.BusinessTime.ASIA_KOLKATA).withSecond(0).withNano(0));
    }
}
