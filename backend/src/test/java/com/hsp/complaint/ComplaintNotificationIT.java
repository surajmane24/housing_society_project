package com.hsp.complaint;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.common.security.Role;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;

/** F-009 US-14, design 8.2: one test per row of the table: who gets which message, who does not, the person who did it never, and each person once. */
class ComplaintNotificationIT extends ComplaintMessageSupport {

    LoggedIn admin;
    LoggedIn meera;
    LoggedIn sunil;
    LoggedIn raiser;

    @BeforeEach
    void people() throws Exception {
        admin = withPhone(handler());
        roles(admin, "SOCIETY_ADMIN");
        meera = committee(admin, "Meera Shah");
        sunil = committee(admin, "Sunil Patil");
        raiser = residentWithPhone(admin, "Ramesh Kulkarni");
    }

    /** Forgets what was sent until now. */
    private void fresh() {
        process(admin);
        phones.reset();
        db.update("delete from inbox_item where society_id = ?", admin.society().getId());
    }

    private void nobody(LoggedIn... people) {
        for (LoggedIn p : people) {
            assertThat(inbox(p)).isEmpty();
            assertThat(pushes(p)).isEmpty();
        }
    }

    private void got(LoggedIn who, String title) {
        assertThat(inbox(who)).containsExactly(title);
        assertThat(pushes(who)).hasSize(1);
    }

    /** AC-14.2, AC-14.6: every handler once, whatever roles and flats he has; nobody else; no e-mail. */
    @Test
    void raisedGoesToEveryHandler() throws Exception {
        LoggedIn both = withPhone(person(admin, "Two roles", Role.SOCIETY_ADMIN, Role.COMMITTEE_MEMBER, Role.OWNER));
        link(both, flat(admin), "OWNER", null);
        link(both, flat(admin), "OWNER", null);
        LoggedIn treasurer = withPhone(person(admin, "Treasurer", Role.TREASURER));
        LoggedIn neighbour = residentWithPhone(admin, "Neighbour");
        LoggedIn gone = committee(admin, "Gone");
        deactivate(gone);
        LoggedIn stranger = withPhone(handler());
        String id = raised(raiser);
        process(admin);
        process(admin);
        process(stranger);
        for (LoggedIn who : List.of(admin, meera, sunil, both)) {
            got(who, "New complaint " + number(id) + ": Lift");
            assertThat(pushes(who)).containsExactly("New complaint " + number(id) + " | Lift");
            assertThat(deliveries(who)).as("no e-mail").extracting(d -> d.get("channel")).containsExactly("PUSH");
        }
        nobody(raiser, treasurer, neighbour, gone, stranger);
        assertThat(db.queryForMap("select request_key, priority, source_kind, source_id::text as source, flat_id from notification_request where society_id = ?", admin.society().getId()))
                .containsEntry("request_key", "c:" + id + ":raised").containsEntry("priority", "NORMAL").containsEntry("source_kind", "COMPLAINT").containsEntry("source", id)
                .containsEntry("flat_id", null);
    }

    /** AC-14.6: the raiser is a handler himself. And D-6: also about a flat, for handlers who do not live there. */
    @Test
    void notToAHandlerWhoRaisedIt() throws Exception {
        roles(meera, "COMMITTEE_MEMBER,OWNER");
        UUID flat = flat(admin);
        link(meera, flat, "OWNER", null);
        String id = read(raise(meera, form(flat)).andExpect(status().isCreated()), "$.id");
        process(admin);
        nobody(meera, raiser);
        got(admin, "New complaint " + number(id) + ": Lift");
        fetch(admin, INBOX).andExpect(jsonPath("$.items.length()").value(1));
    }

    /** AC-14.3, AC-7.5. */
    @Test
    void assignedGoesToTheNewAssignee() throws Exception {
        String id = raised(raiser);
        fresh();
        done(admin, id, "assignee", "memberId", meera.member().getId());
        process(admin);
        got(meera, "Complaint " + number(id) + " was assigned to you");
        nobody(admin, sunil, raiser);
        fresh();
        done(sunil, id, "assignee", "memberId", sunil.member().getId());
        done(admin, id, "assignee", "memberId", null);
        process(admin);
        nobody(admin, meera, sunil, raiser);
        done(admin, id, "assignee", "memberId", meera.member().getId());
        done(admin, id, "assignee", "memberId", sunil.member().getId());
        process(admin);
        nobody(meera);
        got(sunil, "Complaint " + number(id) + " was assigned to you");
        fresh();
        done(admin, id, "assignee", "memberId", meera.member().getId());
        roles(meera, "TREASURER");
        process(admin);
        nobody(meera, admin, sunil);
    }

    /** AC-14.4, the rows that go to the raiser. The automatic closing: {@link ComplaintAutoCloseIT}. */
    @Test
    void whatTheCommitteeDoesGoesToTheRaiser() throws Exception {
        String id = raised(raiser);
        String title = "Complaint " + number(id) + ": ";
        fresh();
        done(admin, id, "start");
        process(admin);
        got(raiser, title + "the committee has started work");
        fresh();
        done(meera, id, "resolve", "note", "The motor was replaced.");
        process(admin);
        got(raiser, title + "marked as solved");
        String lastDay = today().plusDays(7).format(DateTimeFormatter.ofPattern("dd-MMM-yyyy", Locale.ENGLISH));
        assertThat(pushes(raiser)).containsExactly(title + "marked as solved | Please confirm by " + lastDay + ". Open the complaint to read it.");
        fresh();
        done(meera, id, "reopen", "reason", "The wrong lift");
        process(admin);
        got(raiser, title + "reopened by the committee");
        assertThat(pushes(raiser)).containsExactly(title + "reopened by the committee | Open the complaint to read it.");
        nobody(admin, meera, sunil);
    }

    /** AC-14.6: a handler works on his own complaint; when another one does, he is told. */
    @Test
    void theRaiserIsNotToldWhatHeDidHimself() throws Exception {
        roles(meera, "COMMITTEE_MEMBER,OWNER");
        link(meera, flat(admin), "OWNER", null);
        String id = raised(meera);
        fresh();
        done(meera, id, "start");
        reply(meera, id, "I look at it myself");
        process(admin);
        nobody(admin, meera, sunil);
        done(admin, id, "resolve", "note", "Repaired");
        process(admin);
        got(meera, "Complaint " + number(id) + ": marked as solved");
    }

    /** AC-14.4, the rows that go to the handlers; AC-7.5: an assignee who lost the role counts as none. */
    @Test
    void whatTheRaiserDoesGoesToTheAssigneeOrToEverybody() throws Exception {
        String id = raised(raiser);
        String reopened = "Complaint " + number(id) + ": reopened by the resident";
        done(admin, id, "assignee", "memberId", meera.member().getId());
        done(meera, id, "resolve", "note", "Repaired");
        fresh();
        answered(raiser, id, "not-solved", "reason", "Still stops");
        process(admin);
        got(meera, reopened);
        nobody(admin, sunil, raiser);
        done(meera, id, "resolve", "note", "Repaired");
        fresh();
        answered(raiser, id, "not-solved", "reason", "Still stops");
        roles(meera, "TREASURER");
        process(admin);
        got(admin, reopened);
        got(sunil, reopened);
        nobody(meera, raiser);
        fresh();
        answered(raiser, id, "withdraw");
        process(admin);
        got(admin, "Complaint " + number(id) + ": withdrawn");
        got(sunil, "Complaint " + number(id) + ": withdrawn");
        nobody(meera, raiser);
    }

    /** AC-14.4 last row, AC-14.5, AC-11.6, AC-12.5: these make no message at all, for anybody. */
    @Test
    void whatNobodyIsToldAbout() throws Exception {
        String id = raised(raiser);
        done(admin, id, "assignee", "memberId", meera.member().getId());
        done(admin, id, "resolve", "note", "Repaired");
        fresh();
        int before = count("notification_request", admin);
        note(admin, id, "He is late with his maintenance");
        done(admin, id, "work-given-to", "text", "Vikas, plumber");
        done(admin, id, "work-given-to", "text", "");
        answered(raiser, id, "confirm");
        step(raiser, MINE, id, "rating", UUID.randomUUID(), Map.of("stars", 1, "text", "Slow")).andExpect(status().isOk());
        note(sunil, id, "He is never content");
        for (String target : List.of("TITLE", "RATING_TEXT")) {
            step(admin, ALL, id, "removals", UUID.randomUUID(), Map.of("target", target, "reason", "A name of a neighbour")).andExpect(status().isOk());
        }
        String other = raised(raiser);
        done(admin, other, "assignee", "memberId", meera.member().getId());
        int raisedAndAssigned = count("notification_request", admin);
        done(admin, other, "category", "category", "OTHER");
        done(admin, other, "assignee", "memberId", null);
        assertThat(raisedAndAssigned).isEqualTo(before + 2);
        assertThat(count("notification_request", admin)).isEqualTo(raisedAndAssigned);
    }

    /** AC-14.5: to the raiser when a handler wrote; to the assignee, or to everybody, when the raiser wrote; to the assignee when another handler wrote. */
    @Test
    void comments() throws Exception {
        String id = raised(raiser);
        String title = "New comment on complaint " + number(id);
        fresh();
        reply(admin, id, "We come tomorrow");
        process(admin);
        got(raiser, title);
        nobody(admin, meera, sunil);
        fresh();
        comment(raiser, id, "Thank you");
        process(admin);
        for (LoggedIn who : List.of(admin, meera, sunil)) {
            got(who, title);
        }
        nobody(raiser);

        String assigned = raised(raiser);
        title = "New comment on complaint " + number(assigned);
        done(admin, assigned, "assignee", "memberId", meera.member().getId());
        fresh();
        reply(sunil, assigned, "We come tomorrow");
        process(admin);
        got(raiser, title);
        got(meera, title);
        nobody(admin, sunil);

        String own = raised(raiser);
        title = "New comment on complaint " + number(own);
        done(admin, own, "assignee", "memberId", meera.member().getId());
        fresh();
        reply(meera, own, "We come tomorrow");
        comment(raiser, own, "Thank you");
        process(admin);
        got(raiser, title);
        got(meera, title);
        nobody(admin, sunil);
    }

    /** AC-14.6: he is the raiser and the assignee, and gets one message. */
    @Test
    void oneCommentIsOneMessageForWhoIsBoth() throws Exception {
        roles(meera, "COMMITTEE_MEMBER,OWNER");
        link(meera, flat(admin), "OWNER", null);
        String id = raised(meera);
        done(admin, id, "assignee", "memberId", meera.member().getId());
        fresh();
        reply(admin, id, "We come tomorrow");
        process(admin);
        got(meera, "New comment on complaint " + number(id));
        nobody(admin, sunil);
    }

    /** AC-14.8: worked out when the message is made. A raiser who left gets nothing; who lost the role gets nothing. */
    @Test
    void whoMayNotSeeItAnyMoreGetsNothing() throws Exception {
        UUID flat = flat(admin);
        LoggedIn tenant = withPhone(person(admin, "Tenant", Role.TENANT));
        link(tenant, flat, "TENANT", null);
        link(tenant, flat(admin), "TENANT", null);
        String ofFlat = read(raise(tenant, form(flat)).andExpect(status().isCreated()), "$.id");
        String common = raised(tenant);
        fresh();
        done(admin, ofFlat, "start");
        done(admin, common, "start");
        moveOut(tenant, flat);
        process(admin);
        got(tenant, "Complaint " + number(common) + ": the committee has started work");

        fresh();
        raised(raiser);
        roles(sunil, "TREASURER");
        process(admin);
        nobody(sunil);
        assertThat(inbox(meera)).hasSize(1);
    }

    /** AC-14.1, AC-14.12. */
    @Test
    void theCategoryIsInTheSettingsAndTheTypesAreInTheLog() throws Exception {
        for (LoggedIn who : List.of(raiser, admin, person(admin, "Treasurer", Role.TREASURER))) {
            fetch(who, "/api/v1/me/notification-settings").andExpect(jsonPath("$.categories[?(@.category=='COMPLAINTS')].push.enabled").value(true))
                    .andExpect(jsonPath("$.categories[?(@.category=='COMPLAINTS')].push.locked").value(false));
        }
        send(meera, put("/api/v1/me/notification-settings").contentType(MediaType.APPLICATION_JSON)
                .content("{\"preferences\":[{\"category\":\"COMPLAINTS\",\"channel\":\"PUSH\",\"enabled\":false}]}")).andExpect(status().isOk());
        String id = raised(raiser);
        process(admin);
        assertThat(inbox(meera)).hasSize(1);
        assertThat(pushes(meera)).isEmpty();
        assertThat(pushes(sunil)).hasSize(1);
        done(admin, id, "assignee", "memberId", sunil.member().getId());
        done(admin, id, "start");
        reply(admin, id, "We come");
        process(admin);
        List<String> types = read(fetch(admin, "/api/v1/notifications", "category", "COMPLAINTS", "size", "100").andExpect(status().isOk()), "$.items[*].type");
        assertThat(types).contains("COMPLAINT_RAISED", "COMPLAINT_ASSIGNED", "COMPLAINT_STATUS_CHANGED", "COMPLAINT_COMMENT_ADDED");
    }
}
