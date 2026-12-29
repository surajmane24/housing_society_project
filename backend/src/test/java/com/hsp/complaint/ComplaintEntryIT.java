package com.hsp.complaint;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.common.security.Role;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import com.hsp.common.time.DateText;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.ResultActions;

/** US-10, without photos. That a note shows nowhere for the raiser: {@code ComplaintHiddenStepsIT}. */
class ComplaintEntryIT extends ComplaintApiSupport {

    LoggedIn handler;
    LoggedIn raiser;
    UUID id;

    @BeforeEach
    void people() {
        handler = person(handler(), "Handler Joshi", Role.COMMITTEE_MEMBER);
        raiser = owner(handler, "Ramesh Kulkarni");
        id = complaint(raiser, null);
    }

    private ResultActions comment(LoggedIn who, Object complaint, String text) throws Exception {
        return step(who, MINE, complaint, "comments", UUID.randomUUID(), with(Map.of(), "text", text));
    }

    private ResultActions entry(LoggedIn who, Object complaint, String kind, String text) throws Exception {
        return step(who, ALL, complaint, "entries", UUID.randomUUID(), with(Map.of(), "kind", kind, "text", text));
    }

    /** AC-10.1, AC-10.7, AC-4.4: both ways, oldest first, with the names for handlers only; the status stays. */
    @Test
    void commentsBothWays() throws Exception {
        for (String status : List.of("OPEN", "IN_PROGRESS", "RESOLVED")) {
            UUID c = complaint(raiser, null, state(status));
            comment(raiser, c, " When does he come?\r\n<b>Today</b> http://example.test ").andExpect(status().isCreated());
            ResultActions his = entry(handler, c, "REPLY", "At **five**.").andExpect(status().isCreated());
            assertThat(ComplaintEntryIT.<List<String>>read(his, "$.timeline[*].actor.name")).containsExactly("Ramesh Kulkarni", "Handler Joshi");
            assertThat(ComplaintEntryIT.<Integer>read(his, "$.commentCount")).isEqualTo(2);
            assertThat(ComplaintEntryIT.<Integer>read(his, "$.noteCount")).isZero();
            ResultActions mine = fetch(raiser, MINE + "/" + c);
            assertThat(ComplaintEntryIT.<List<String>>read(mine, "$.timeline[*].text")).containsExactly("When does he come?\n<b>Today</b> http://example.test", "At **five**.");
            assertThat(ComplaintEntryIT.<List<String>>read(mine, "$.timeline[*].by")).containsExactly("YOU", "COMMITTEE");
            assertThat(content(mine)).doesNotContain("Joshi");
            assertThat(ComplaintEntryIT.<String>read(mine, "$.lastUpdateAt")).isEqualTo(ComplaintEntryIT.<String>read(mine, "$.timeline[1].at"));
            assertThat(row(c)).containsEntry("status", status).containsEntry("state_version", 0L);
        }
    }

    /** AC-13.4: the reply is an answer, a note and a comment of the raiser are none. */
    @Test
    void whatIsTheFirstAnswer() throws Exception {
        comment(raiser, id, "Hello?").andExpect(status().isCreated());
        entry(handler, id, "NOTE", "He is right").andExpect(status().isCreated());
        assertThat(row(id)).containsEntry("first_answer_at", null);
        entry(handler, id, "REPLY", "Tomorrow").andExpect(status().isCreated());
        Object first = row(id).get("first_answer_at");
        assertThat(first).isNotNull();
        entry(handler, id, "REPLY", "At five").andExpect(status().isCreated());
        done(handler, id, "start");
        assertThat(row(id)).containsEntry("first_answer_at", first);
    }

    /** AC-10.3, AC-10.4, AC-10.6: a note in every status, and without a choice it is a note. */
    @Test
    void notes() throws Exception {
        for (String status : STATUSES) {
            UUID c = complaint(raiser, null, state(status));
            Map<String, Object> before = row(c);
            entry(handler, c, "NOTE", "Ask the plumber").andExpect(status().isCreated());
            ResultActions answer = entry(handler, c, null, "Sent without a choice").andExpect(status().isCreated());
            assertThat(ComplaintEntryIT.<List<String>>read(answer, "$.timeline[*].kind")).containsExactly("NOTE", "NOTE");
            assertThat(ComplaintEntryIT.<List<String>>read(answer, "$.timeline[*].audience")).containsOnly("HANDLERS");
            assertThat(with(row(c), "note_count", null, "version", null, "updated_at", null, "updated_by", null)).as("trap 8: the note moves its own count and nothing else")
                    .isEqualTo(with(before, "note_count", null, "version", null, "updated_at", null, "updated_by", null));
            assertThat(row(c)).containsEntry("note_count", 2);
        }
        UUID closed = complaint(raiser, null, state("CLOSED"));
        for (ResultActions refused : List.of(comment(raiser, closed, "One more thing"), entry(handler, closed, "REPLY", "Too late"))) {
            assertThat(ComplaintEntryIT.<String>read(refused(refused, 409, "COMPLAINT_CLOSED"), "$.detail")).isEqualTo("This complaint is closed.");
        }
        assertThat(kinds(closed)).isEmpty();
    }

    @Test
    void wrongTextsAndKinds() throws Exception {
        for (String bad : new String[] {null, "", " \u00a0\n ", "x".repeat(1001), "bell\u0007 rings", "hidden\u202e text"}) {
            invalid(comment(raiser, id, bad), "text");
            invalid(entry(handler, id, "REPLY", bad), "text");
            invalid(entry(handler, id, null, bad), "text");
        }
        for (String kind : List.of("NOTE", "REPLY", "comment", "RESOLVED", "")) {
            invalid(step(raiser, MINE, id, "comments", UUID.randomUUID(), Map.of("kind", kind, "text", "For the committee only")), "kind");
        }
        for (String kind : List.of("COMMENT", "note", "RESOLVED", "")) {
            invalid(entry(handler, id, kind, null), "kind", "text");
        }
        assertThat(kinds(id)).isEmpty();
        step(raiser, MINE, id, "comments", UUID.randomUUID(), Map.of("kind", "COMMENT", "text", "\uD83D\uDE00".repeat(1000))).andExpect(status().isCreated());
    }

    /** AC-10.10, AC-6.8. */
    @Test
    void whoMayNotWrite() throws Exception {
        UUID flat = flat(handler);
        LoggedIn coOwner = person(handler, "Sunita", Role.OWNER);
        link(coOwner, flat, "OWNER", null);
        LoggedIn handlerWithAFlat = person(handler, "Anil Gokhale", Role.COMMITTEE_MEMBER, Role.OWNER);
        link(handlerWithAFlat, flat, "OWNER", null);
        refused(entry(raiser, id, "NOTE", "From the raiser"), 403, "FORBIDDEN");
        refused(entry(raiser, id, "REPLY", "From the raiser"), 403, "FORBIDDEN");
        refused(comment(coOwner, id, "Me too"), 404, "NOT_FOUND");
        refused(comment(handlerWithAFlat, id, "As if I had raised it"), 403, "FORBIDDEN");
        refused(comment(handler, id, "No flat"), 403, "FORBIDDEN");
        refused(comment(person(handler, "Not linked", Role.OWNER), id, null), 403, "COMPLAINTS_NOT_LINKED");
        refused(entry(handler(), id, "NOTE", "Another society"), 404, "NOT_FOUND");
        refused(entry(handler, UUID.randomUUID(), "NOTE", "Nothing there"), 404, "NOT_FOUND");
        assertThat(kinds(id)).isEmpty();
    }

    /** R-7: at the address of the raiser he is the raiser, at the other one a handler. */
    @Test
    void aHandlerWhoIsTheRaiser() throws Exception {
        LoggedIn both = person(handler, "Anil Gokhale", Role.COMMITTEE_MEMBER, Role.OWNER);
        link(both, flat(handler), "OWNER", null);
        UUID mine = complaint(both, null);
        comment(both, mine, "As raiser").andExpect(status().isCreated());
        entry(both, mine, "REPLY", "As handler").andExpect(status().isCreated());
        assertThat(ComplaintEntryIT.<List<String>>read(fetch(both, MINE + "/" + mine), "$.timeline[*].by")).containsExactly("YOU", "COMMITTEE");
    }

    /** AC-10.8: 20 in any 60 minutes, notes and comments, over all complaints. */
    @Test
    void twentyInAnHour() throws Exception {
        UUID other = complaint(raiser, null);
        Instant first = now();
        for (int i = 0; i < 20; i++) {
            entry(handler, i % 2 == 0 ? id : other, i % 3 == 0 ? "REPLY" : "NOTE", "Number " + i).andExpect(status().isCreated());
        }
        ResultActions refused = refused(entry(handler, other, "NOTE", "Number 20"), 429, "COMPLAINT_COMMENT_RATE");
        int wait = read(refused, "$.retryAfterSeconds");
        assertThat(wait).isBetween(3500, 3600);
        refused.andExpect(header().string("Retry-After", String.valueOf(wait)));
        Instant oldest = at(db.queryForObject("select min(happened_at) from complaint_entry where actor_member_id = ?", java.sql.Timestamp.class, handler.member().getId()));
        assertThat(oldest).isAfterOrEqualTo(first);
        assertThat(ComplaintEntryIT.<String>read(refused, "$.detail")).isEqualTo("Too many comments. Try again after " + DateText.dateTime(oldest.plus(Duration.ofHours(1))) + ".");
        // steps are no comments, and another person has his own twenty
        done(handler, id, "start");
        comment(raiser, id, "Hello?").andExpect(status().isCreated());
        clock.advance(Duration.between(clock.instant(), oldest.plus(Duration.ofHours(1))).plusSeconds(1));
        entry(again(handler), other, "NOTE", "Number 20").andExpect(status().isCreated());
        assertThat(kinds(id).size() + kinds(other).size()).isEqualTo(23);
    }

    /** AC-10.8: at the 100th there is room, at the 101st there is none; never a mistake of the database. */
    @Test
    void aHundredOnOneComplaint() throws Exception {
        db.update("update complaint set comment_count = 60, note_count = 39 where id = ?", id);
        comment(raiser, id, "The hundredth").andExpect(status().isCreated());
        for (ResultActions answer : List.of(comment(raiser, id, "One more"), entry(handler, id, "NOTE", "One more"), entry(handler, id, "REPLY", "One more"))) {
            assertThat(ComplaintEntryIT.<String>read(refused(answer, 409, "COMPLAINT_COMMENT_LIMIT"), "$.detail")).isEqualTo("This complaint cannot take more comments. Raise a new complaint if needed.");
        }
        assertThat(row(id)).containsEntry("comment_count", 61).containsEntry("note_count", 39);
    }

    @Test
    void thirtyAtTheSameMoment() throws Exception {
        List<Callable<Integer>> calls = new ArrayList<>();
        List<UUID> two = List.of(id, complaint(raiser, null));
        for (int i = 0; i < 30; i++) {
            UUID c = two.get(i % 2);
            calls.add(() -> comment(raiser, c, "Hello?").andReturn().getResponse().getStatus());
        }
        List<Integer> found = together(calls);
        assertThat(found).filteredOn(s -> s == 201).hasSize(20);
        assertThat(found).filteredOn(s -> s == 429).hasSize(10);
        assertThat(kinds(two.get(0)).size() + kinds(two.get(1)).size()).isEqualTo(20);
        assertThat((Integer) row(two.get(0)).get("comment_count") + (Integer) row(two.get(1)).get("comment_count")).isEqualTo(20);
    }

    /** AC-10.8 on ten complaints: only the lock of the person can stop the 21st, no two of these requests wait for the same complaint. */
    @Test
    void theTwentiethOnTenComplaintsAtTheSameMoment() throws Exception {
        for (int i = 0; i < 19; i++) {
            comment(raiser, id, "Hello?").andExpect(status().isCreated());
        }
        List<Callable<Integer>> calls = new ArrayList<>();
        for (int i = 0; i < 10; i++) {
            UUID c = complaint(raiser, null);
            calls.add(() -> comment(raiser, c, "Hello?").andReturn().getResponse().getStatus());
        }
        List<Integer> found = together(calls);
        assertThat(found).filteredOn(s -> s == 201).hasSize(1);
        assertThat(found).filteredOn(s -> s == 429).hasSize(9);
    }

    /** AC-10.9, A-3. */
    @Test
    void theSameRequestTwice() throws Exception {
        UUID key = UUID.randomUUID();
        Map<String, Object> body = Map.of("text", "Hello?");
        String first = content(step(raiser, MINE, id, "comments", key, body).andExpect(status().isCreated()));
        assertThat(content(step(raiser, MINE, id, "comments", key, body).andExpect(status().isOk()))).isEqualTo(first);
        assertThat(together(java.util.Collections.nCopies(5, (Callable<Integer>) () -> step(raiser, MINE, id, "comments", key, body).andReturn().getResponse().getStatus()))).containsOnly(200);
        assertThat(kinds(id)).containsExactly("COMMENT");
        assertThat(row(id)).containsEntry("comment_count", 1);

        // the key of a note of the committee, sent by the raiser: one answer that says nothing about the note
        UUID ofTheNote = UUID.randomUUID();
        step(handler, ALL, id, "entries", ofTheNote, Map.of("text", "Hello?")).andExpect(status().isCreated());
        String note = db.queryForObject("select id::text from complaint_entry where complaint_id = ? and kind = 'NOTE'", String.class, id);
        ResultActions refused = refused(step(raiser, MINE, id, "comments", ofTheNote, body), 409, "COMPLAINT_ALREADY_SAVED");
        assertThat(content(refused)).doesNotContain(note, "NOTE", "Hello?", "note");
        refused(step(handler, ALL, id, "entries", ofTheNote, Map.of("kind", "REPLY", "text", "Hello?")), 409, "COMPLAINT_ALREADY_SAVED");
        assertThat(kinds(id)).containsExactly("COMMENT", "NOTE");
    }

    /** A comment is no step: it does not refuse a handler who has the page open (D-8). */
    @Test
    void aCommentInBetweenRefusesNoStep() throws Exception {
        long read = stateVersion(id);
        comment(raiser, id, "Hello?").andExpect(status().isCreated());
        entry(handler, id, "NOTE", "He asks").andExpect(status().isCreated());
        done(handler, id, "start", "stateVersion", read);
        answered(raiser, id, "withdraw", "statusVersion", 1);
    }
}
