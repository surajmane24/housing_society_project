package com.hsp.complaint;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.common.security.Role;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** F-009 T-9: what the two lists and the two views say (US-4, US-6). The rows are written into the database, so every state can be read before slice 2 can make it. */
class ComplaintReadIT extends ComplaintApiSupport {

    private static final List<String> SECRETS = List.of("Internal words", "Vikas, plumber", "Reason of the removal", "Handler Joshi", "WORK_GIVEN_CHANGED", "ASSIGNED", "NOTE", "TEXT_REMOVED");

    LoggedIn handler;
    LoggedIn raiser;
    UUID flat;
    String label;

    @BeforeEach
    void people() {
        handler = person(login.active(Set.of(Role.SOCIETY_ADMIN)), "Handler Joshi", Role.COMMITTEE_MEMBER);
        raiser = owner(handler, "Ramesh Kulkarni");
        flat = db.queryForObject("select flat_id from flat_link where member_id = ?", UUID.class, raiser.member().getId());
        label = db.queryForObject("select w.code || '-' || f.number from flat f join wing w on w.id = f.wing_id where f.id = ?", String.class, flat);
    }

    private String text(LoggedIn who, String path) throws Exception {
        return fetch(who, path).andExpect(status().isOk()).andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
    }

    /** A complaint with every kind of thing a raiser must not see. */
    private UUID busyComplaint(Instant at) {
        UUID id = complaint(raiser, flat, "status", "IN_PROGRESS", "assignee_member_id", handler.member().getId(), "assigned_by_member_id", handler.member().getId(), "assigned_at", at,
                "work_given_to", "Vikas, plumber", "first_answer_at", at, "comment_count", 2, "note_count", 1, "title", null, "title_removed_at", at, "last_public_at", at.minusSeconds(100));
        entry(raiser, id, "RAISED", "RAISER", "happened_at", at.minusSeconds(3600));
        entry(handler, id, "ASSIGNED", "HANDLER", "assignee_member_id", handler.member().getId(), "happened_at", at.minusSeconds(3000));
        entry(handler, id, "WORK_GIVEN_CHANGED", "HANDLER", "happened_at", at.minusSeconds(2900));
        entry(handler, id, "STARTED", "HANDLER", "happened_at", at.minusSeconds(2800));
        entry(raiser, id, "COMMENT", "RAISER", "text", "When does he come?\nToday?", "happened_at", at.minusSeconds(200));
        entry(handler, id, "COMMENT", "HANDLER", "text", "At five.", "happened_at", at.minusSeconds(100));
        entry(handler, id, "NOTE", "HANDLER", "text", "Internal words", "happened_at", at.minusSeconds(50));
        entry(handler, id, "TEXT_REMOVED", "HANDLER", "removed_kind", "TITLE", "reason", "Reason of the removal", "happened_at", at.minusSeconds(40));
        return id;
    }

    /** AC-4.4: the bytes of the answer, not the screen. */
    @Test
    void theRaiserGetsNothingInternal() throws Exception {
        Instant at = now();
        UUID id = busyComplaint(at);
        String view = text(raiser, MINE + "/" + id);
        String all = view + text(raiser, MINE);
        assertThat(all).doesNotContain(SECRETS).doesNotContain(handler.member().getId().toString()).doesNotContain("answerBy", "solveBy", "pastTarget", "noteCount", "assignee", "workGivenTo", "reason");
        assertThat(ComplaintReadIT.<List<String>>read(fetch(raiser, MINE + "/" + id), "$.timeline[*].kind")).containsExactly("RAISED", "STARTED", "COMMENT", "COMMENT");
        assertThat(ComplaintReadIT.<List<String>>read(fetch(raiser, MINE + "/" + id), "$.timeline[*].by")).containsExactly("YOU", "COMMITTEE", "YOU", "COMMITTEE");
        assertThat(ComplaintReadIT.<String>read(fetch(raiser, MINE + "/" + id), "$.timeline[2].text")).isEqualTo("When does he come?\nToday?");
        assertThat(ComplaintReadIT.<Map<String, Boolean>>read(fetch(raiser, MINE + "/" + id), "$.actions"))
                .isEqualTo(Map.of("comment", true, "confirm", false, "notSolved", false, "withdraw", true, "rate", false));
        assertThat(ComplaintReadIT.<String>read(fetch(raiser, MINE + "/" + id), "$.titleRemovedAt")).isNotNull();
        assertThat(ComplaintReadIT.<String>read(fetch(raiser, MINE + "/" + id), "$.flatLabel")).isEqualTo(label);
        assertThat(Instant.parse(ComplaintReadIT.<String>read(fetch(raiser, MINE), "$.items[0].lastUpdateAt"))).as("the last thing he can see").isEqualTo(at.minusSeconds(100));
    }

    /** Design 0.7, A-1: the number of the handler steps never leaves for the raiser; a handler gets both. */
    @Test
    void whichVersionWhoGets() throws Exception {
        String id = read(raise(raiser, form(flat)).andExpect(status().isCreated()), "$.id");
        db.update("update complaint set state_version = 7 where id = ?::uuid", id);
        Map<String, Object> mine = read(fetch(raiser, MINE + "/" + id), "$");
        assertThat(mine).containsEntry("statusVersion", 0).doesNotContainKey("stateVersion");
        assertThat(ComplaintReadIT.<Map<String, Object>>read(fetch(handler, ALL + "/" + id), "$")).containsEntry("statusVersion", 0).containsEntry("stateVersion", 7);
        UUID later = complaint(raiser, flat, "status", "IN_PROGRESS", "round", 3, "state_version", 9);
        for (var who : List.of(fetch(raiser, MINE + "/" + later), fetch(handler, ALL + "/" + later))) {
            assertThat(ComplaintReadIT.<Integer>read(who, "$.statusVersion")).as("2 x (round - 1) + 1").isEqualTo(5);
        }
        assertThat(text(raiser, MINE + "/" + later) + text(raiser, MINE)).doesNotContain("stateVersion");
    }

    /** AC-6.5, AC-6.6. */
    @Test
    void theHandlerGetsEverythingWithNames() throws Exception {
        UUID second = flat(handler);
        link(raiser, second, "FAMILY", null);
        UUID id = busyComplaint(now());
        String path = ALL + "/" + id;
        String body = text(handler, path);
        assertThat(body).contains("Internal words", "Vikas, plumber", "Reason of the removal", "Handler Joshi", "Ramesh Kulkarni");
        String mobile = db.queryForObject("select p.mobile from person p join society_member m on m.person_id = p.id where m.id = ?", String.class, raiser.member().getId());
        assertThat(body).doesNotContain(mobile.substring(mobile.length() - 10)).doesNotContain("@");
        assertThat(ComplaintReadIT.<List<String>>read(fetch(handler, path), "$.timeline[*].kind")).containsExactly("RAISED", "ASSIGNED", "WORK_GIVEN_CHANGED", "STARTED", "COMMENT", "COMMENT", "NOTE", "TEXT_REMOVED");
        assertThat(ComplaintReadIT.<List<String>>read(fetch(handler, path), "$.timeline[*].actor.name")).startsWith("Ramesh Kulkarni", "Handler Joshi");
        assertThat(ComplaintReadIT.<List<String>>read(fetch(handler, path), "$.raiser.flats[*].label")).hasSize(2).contains(label);
        assertThat(ComplaintReadIT.<List<String>>read(fetch(handler, path), "$.raiser.flats[*].relation")).containsExactlyInAnyOrder("OWNER", "FAMILY");
        assertThat(ComplaintReadIT.<String>read(fetch(handler, path), "$.raiser.mark")).isEqualTo("NONE");
        assertThat(ComplaintReadIT.<String>read(fetch(handler, path), "$.assignee.name")).isEqualTo("Handler Joshi");
        assertThat(ComplaintReadIT.<Boolean>read(fetch(handler, path), "$.answerMet")).isTrue();
        assertThat(ComplaintReadIT.<Boolean>read(fetch(handler, path), "$.pastTarget")).isFalse();
        assertThat(ComplaintReadIT.<Boolean>read(fetch(handler, path), "$.isRaiser")).isFalse();
        assertThat(ComplaintReadIT.<Map<String, Boolean>>read(fetch(handler, path), "$.actions")).isEqualTo(
                Map.of("assign", true, "workGivenTo", true, "start", false, "resolve", true, "reopen", false, "changeCategory", true, "reply", true, "note", true, "remove", true));
        assertThat(ComplaintReadIT.<Integer>read(fetch(handler, path), "$.noteCount")).isEqualTo(1);
    }

    /** AC-7.5: an assignee who is no handler any more counts as unassigned, in the list and in the details. */
    @Test
    void anAssigneeWhoIsNoHandlerAnyMore() throws Exception {
        LoggedIn gone = person(handler, "Meera Shah", Role.COMMITTEE_MEMBER);
        UUID id = complaint(raiser, flat, "assignee_member_id", gone.member().getId(), "assigned_by_member_id", handler.member().getId(), "assigned_at", now());
        assertThat(ComplaintReadIT.<String>read(fetch(handler, ALL), "$.items[0].assignee.name")).isEqualTo("Meera Shah");
        assertThat(ComplaintReadIT.<List<String>>read(fetch(handler, ALL + "/handlers"), "$[*].name")).contains("Handler Joshi", "Meera Shah").doesNotContain("Ramesh Kulkarni");
        db.update("update society_member set status = 'DEACTIVATED' where id = ?", gone.member().getId());
        Map<String, Object> item = read(fetch(handler, ALL), "$.items[0]");
        assertThat(item.get("assignee")).isNull();
        assertThat(item).containsEntry("wasAssignedTo", "Meera Shah");
        Map<String, Object> view = read(fetch(handler, ALL + "/" + id), "$");
        assertThat(view.get("assignee")).isNull();
        assertThat(view.get("assignedBy")).isNull();
        assertThat(view).containsEntry("wasAssignedTo", "Meera Shah");
        assertThat(ComplaintReadIT.<List<String>>read(fetch(handler, ALL + "/handlers"), "$[*].name")).doesNotContain("Meera Shah");
    }

    /** AC-4.1, AC-4.6, AC-6.1: newest first, 20 a page, each once, with label or place. */
    @Test
    void theTwoLists() throws Exception {
        UUID second = flat(handler);
        link(raiser, second, "TENANT", null);
        LoggedIn other = owner(handler, "Sunita Rao");
        complaint(other, null);
        for (int i = 0; i < 22; i++) {
            Instant at = now().minus(Duration.ofDays(3)).plusSeconds(i);
            complaint(raiser, i % 3 == 0 ? null : i % 3 == 1 ? flat : second, "title", "Number " + i, "place", i % 3 == 0 ? "Gate 2" : null, "raised_at", at, "answer_by", at.plusSeconds(30), "solve_from", at, "solve_by", at.plusSeconds(60));
        }
        assertThat(ComplaintReadIT.<Integer>read(fetch(raiser, MINE), "$.totalItems")).isEqualTo(22);
        List<String> titles = read(fetch(raiser, MINE), "$.items[*].title");
        assertThat(titles).hasSize(20).startsWith("Number 21", "Number 20").endsWith("Number 2");
        assertThat(ComplaintReadIT.<List<String>>read(fetch(raiser, MINE, "page", "1"), "$.items[*].title")).containsExactly("Number 1", "Number 0");
        assertThat(ComplaintReadIT.<String>read(fetch(raiser, MINE, "page", "1"), "$.items[1].place")).isEqualTo("Gate 2");
        assertThat(ComplaintReadIT.<Integer>read(fetch(handler, ALL), "$.totalItems")).isEqualTo(23);
        assertThat(ComplaintReadIT.<List<String>>read(fetch(handler, ALL), "$.items[*].raisedBy.name")).startsWith("Sunita Rao", "Ramesh Kulkarni");
        assertThat(ComplaintReadIT.<List<Boolean>>read(fetch(handler, ALL), "$.items[*].pastTarget")).startsWith(false, true);
        refused(fetch(raiser, MINE, "sort", "title"), 400, "VALIDATION_FAILED");
        refused(fetch(raiser, MINE, "size", "101"), 400, "VALIDATION_FAILED");
    }

    /** AC-9.5, AC-12.1, R-15: what a finished complaint shows. */
    @Test
    void resolvedClosedAndRated() throws Exception {
        Instant at = now();
        UUID resolved = complaint(raiser, null, "status", "RESOLVED", "resolved_at", at, "round", 3, "raiser_reopen_count", 1);
        assertThat(Instant.parse(ComplaintReadIT.<String>read(fetch(raiser, MINE + "/" + resolved), "$.confirmUntil"))).isEqualTo(at.plus(Duration.ofDays(7)));
        assertThat(ComplaintReadIT.<Integer>read(fetch(raiser, MINE + "/" + resolved), "$.reopenedTimes")).isEqualTo(2);
        assertThat(ComplaintReadIT.<Boolean>read(fetch(raiser, MINE + "/" + resolved), "$.actions.notSolved")).isTrue();
        UUID closed = complaint(raiser, null, state("CLOSED"));
        assertThat(ComplaintReadIT.<Boolean>read(fetch(raiser, MINE + "/" + closed), "$.actions.rate")).isTrue();
        db.update("update complaint set rating_stars = 4, rating_text = 'Quick work', rated_at = closed_at where id = ?", closed);
        assertThat(ComplaintReadIT.<Integer>read(fetch(raiser, MINE + "/" + closed), "$.rating.stars")).isEqualTo(4);
        assertThat(ComplaintReadIT.<Boolean>read(fetch(raiser, MINE + "/" + closed), "$.actions.rate")).isFalse();
        assertThat(ComplaintReadIT.<Integer>read(fetch(handler, ALL + "/" + closed), "$.rating.stars")).isEqualTo(4);
        assertThat(ComplaintReadIT.<List<Integer>>read(fetch(handler, ALL), "$.items[*].ratingStars")).contains(4);
    }

    /** AC-5.9, AC-9.8: a handler who raised it himself. */
    @Test
    void aHandlerWithAComplaintOfHisOwn() throws Exception {
        LoggedIn both = person(handler, "Anil Gokhale", Role.COMMITTEE_MEMBER, Role.OWNER);
        link(both, flat(handler), "OWNER", null);
        UUID id = complaint(both, null);
        assertThat(ComplaintReadIT.<Boolean>read(fetch(both, ALL + "/" + id), "$.isRaiser")).isTrue();
        assertThat(ComplaintReadIT.<Boolean>read(fetch(both, ALL + "/" + id), "$.raiserActions.withdraw")).isTrue();
        Map<String, Object> forOther = read(fetch(handler, ALL + "/" + id), "$");
        assertThat(forOther.get("raiserActions")).isNull();
        assertThat(text(both, MINE + "/" + id)).doesNotContain("answerBy");
    }

    /** AC-6.8. */
    @Test
    void theHandlerAddressesAreForHandlers() throws Exception {
        UUID id = complaint(raiser, flat);
        for (LoggedIn who : List.of(raiser, person(handler, "Treasurer", Role.TREASURER))) {
            for (String path : List.of(ALL, ALL + "/" + id, ALL + "/handlers")) {
                refused(fetch(who, path), 403, "FORBIDDEN");
            }
        }
        refused(fetch(handler, MINE), 403, "FORBIDDEN");
    }
}
