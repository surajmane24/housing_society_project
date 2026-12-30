package com.hsp.complaint;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.common.testsupport.PressAgain;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import com.hsp.common.time.DateText;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;
import java.util.concurrent.Callable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.ResultActions;

/** B-076 (D-4, D-23): ten steps of handlers that send a message, for a complaint and an hour. Written out from the design, not read from the code. */
class ComplaintUpdateLimitIT extends ComplaintMessageSupport {

    private static final int MOST = 10;

    LoggedIn handler;
    LoggedIn second;
    LoggedIn raiser;
    String id;

    @BeforeEach
    void people() throws Exception {
        handler = committee(handler(), "Handler Joshi");
        second = committee(handler, "Handler Pawar");
        raiser = residentWithPhone(handler, "Ramesh Kulkarni");
        id = raised(raiser);
    }

    private ResultActions answerOf(LoggedIn who, Object complaint) throws Exception {
        return step(who, ALL, complaint, "entries", UUID.randomUUID(), Map.of("text", "Yes", "kind", "REPLY"));
    }

    private int messages() {
        return db.queryForObject("select count(*) from notification_request where society_id = ? and type like 'COMPLAINT%'", Integer.class, handler.society().getId());
    }

    /** {@code n} steps with a message, of two handlers in turn, one second after the other. */
    private Instant fill(int n) throws Exception {
        Instant first = null;
        for (int i = 0; i < n; i++) {
            answerOf(i % 2 == 0 ? handler : second, id).andExpect(status().isCreated());
            if (first == null) {
                first = at(db.queryForObject("select max(happened_at) from complaint_entry where complaint_id = ?::uuid", java.sql.Timestamp.class, id));
            }
            clock.advance(Duration.ofSeconds(1));
        }
        return first;
    }

    /** AC-B076.1, .3: every kind of step with a message is refused, whoever does it, and nothing of it is left; another complaint has its own ten. */
    @Test
    void theEleventhIsRefused() throws Exception {
        done(handler, id, "assignee", "memberId", second.member().getId());
        clock.advance(Duration.ofSeconds(1));
        fill(MOST - 1);
        Map<String, Object> row = row(id);
        List<String> history = kinds(id);
        int messages = messages();
        long audit = db.queryForObject("select count(*) from audit_log where target_id = ?::uuid", Long.class, id);
        refused(answerOf(handler, id), 429, "COMPLAINT_UPDATE_RATE");
        refused(answerOf(second, id), 429, "COMPLAINT_UPDATE_RATE");
        refused(act(second, id, "start"), 429, "COMPLAINT_UPDATE_RATE");
        refused(act(second, id, "resolve", "note", "Repaired"), 429, "COMPLAINT_UPDATE_RATE");
        refused(act(second, id, "assignee", "memberId", handler.member().getId()), 429, "COMPLAINT_UPDATE_RATE");
        assertThat(row(id)).isEqualTo(row);
        assertThat(kinds(id)).isEqualTo(history);
        assertThat(messages()).isEqualTo(messages);
        assertThat(db.queryForObject("select count(*) from audit_log where target_id = ?::uuid", Long.class, id)).isEqualTo(audit);
        reply(handler, raised(raiser), "Another complaint");
    }

    /** The edge of the hour, the time in the answer, and its text. */
    @Test
    void oneHourAfterTheFirst() throws Exception {
        Instant next = fill(MOST).plus(Duration.ofHours(1));
        ResultActions refused = refused(answerOf(handler, id), 429, "COMPLAINT_UPDATE_RATE");
        assertThat(ComplaintUpdateLimitIT.<String>read(refused, "$.detail")).isEqualTo("Too many updates on this complaint in a short time. Please try again after " + DateText.dateTime(next) + ".");
        assertThat(ComplaintUpdateLimitIT.<Integer>read(refused, "$.retryAfterSeconds").longValue()).isEqualTo(Duration.between(now(), next).toSeconds() + 1);
        clock.advance(Duration.between(clock.instant(), next.minusMillis(500)));
        handler = again(handler);
        refused(answerOf(handler, id), 429, "COMPLAINT_UPDATE_RATE");
        clock.advance(Duration.ofMillis(501));
        answerOf(handler, id).andExpect(status().isCreated());
        refused(answerOf(handler, id), 429, "COMPLAINT_UPDATE_RATE");
    }

    /** AC-B076.2, .3: at the limit every step without a message works, and so do the raiser and a request that was done already. */
    @Test
    void whatSendsNothingOrIsNotOfAHandlerStillWorks() throws Exception {
        UUID key = UUID.randomUUID();
        Map<String, Object> first = Map.of("text", "Yes", "kind", "REPLY");
        step(handler, ALL, id, "entries", key, first).andExpect(status().isCreated());
        fill(MOST - 1);
        int messages = messages();
        step(handler, ALL, id, "entries", key, first).andExpect(status().isOk());
        note(handler, id, "He is not at home");
        done(handler, id, "assignee", "memberId", handler.member().getId()); // he takes it himself
        done(handler, id, "work-given-to", "text", "Vikas");
        done(handler, id, "category", "category", "PARKING");
        done(handler, id, "assignee");
        step(handler, ALL, id, "removals", UUID.randomUUID(), Map.of("target", "TITLE", "reason", "It names a neighbour")).andExpect(status().isOk());
        assertThat(messages()).as("none of them sends").isEqualTo(messages);
        refused(answerOf(handler, id), 429, "COMPLAINT_UPDATE_RATE");

        for (int i = 0; i < MOST + 1; i++) {
            comment(raiser, id, "Hello?");
        }
        answered(raiser, id, "withdraw");
    }

    /** AC-B076.3: what the raiser did takes no place of the handlers. */
    @Test
    void theStepsOfTheRaiserAreNotCounted() throws Exception {
        for (int i = 0; i < MOST + 2; i++) {
            comment(raiser, id, "Hello?");
        }
        note(handler, id, "He is angry");
        fill(MOST);
        refused(answerOf(handler, id), 429, "COMPLAINT_UPDATE_RATE");
    }

    /** One place is left and eight handlers want it at the same moment. */
    @Test
    void oneOfManyTakesTheLastPlace() throws Exception {
        fill(MOST - 1);
        List<Callable<MockHttpServletResponse>> presses = new ArrayList<>();
        for (int i = 0; i < 8; i++) {
            LoggedIn who = committee(handler, "Handler " + (char) ('A' + i));
            presses.add(() -> PressAgain.answer(() -> answerOf(who, id).andReturn().getResponse()));
        }
        List<MockHttpServletResponse> answers = together(presses);
        assertThat(answers).filteredOn(r -> r.getStatus() == 201).hasSize(1);
        assertThat(answers).filteredOn(r -> r.getStatus() == 429).hasSize(7).allSatisfy(r -> assertThat(r.getContentAsString()).contains("COMPLAINT_UPDATE_RATE"));
        assertThat(kinds(id)).filteredOn("COMMENT"::equals).hasSize(MOST);
    }

    /** Every step a handler can do, on a new complaint each: it asks for a message exactly when its kind is one of the five of the design. */
    @Test
    void everyKindSendsExactlyWhenItIsInTheList() throws Exception {
        Set<String> sent = new TreeSet<>();
        Set<String> silent = new TreeSet<>();
        Object[][] steps = {{"assignee", "memberId", second.member().getId()}, {"assignee"}, {"work-given-to", "text", "Vikas"}, {"start"}, {"category", "category", "PARKING"}, {"resolve", "note", "Repaired"},
                {"reopen", "reason", "Wrong lift"}, {"NOTE"}, {"REPLY"}, {"TITLE"}, {"PHOTO"}};
        for (Object[] s : steps) {
            UUID photo = null;
            LoggedIn owner = owner(handler, "Sunita Rao"); // one of her own each: five complaints a day
            String c = raised(owner);
            switch ((String) s[0]) {
                case "assignee" -> {
                    if (s.length == 1) {
                        done(handler, c, "assignee", "memberId", second.member().getId());
                    }
                }
                case "reopen" -> done(handler, c, "resolve", "note", "Repaired");
                case "PHOTO" -> photo = attachedPhoto(owner, UUID.fromString(c), null, "ALL");
                default -> { }
            }
            int before = messages();
            switch ((String) s[0]) {
                case "NOTE" -> note(handler, c, "He is not at home");
                case "REPLY" -> reply(handler, c, "Yes");
                case "TITLE", "PHOTO" -> step(handler, ALL, c, "removals", UUID.randomUUID(), with(Map.of("target", s[0], "reason", "It names a neighbour"), "targetId", photo)).andExpect(status().isOk());
                default -> done(handler, c, (String) s[0], java.util.Arrays.copyOfRange(s, 1, s.length));
            }
            (messages() == before ? silent : sent).add(kinds(c).getLast());
        }
        assertThat(sent).containsExactlyInAnyOrder("ASSIGNED", "STARTED", "RESOLVED", "REOPENED_BY_HANDLER", "COMMENT");
        assertThat(silent).containsExactlyInAnyOrder("UNASSIGNED", "WORK_GIVEN_CHANGED", "CATEGORY_CHANGED", "NOTE", "TEXT_REMOVED", "PHOTO_REMOVED");
    }
}
