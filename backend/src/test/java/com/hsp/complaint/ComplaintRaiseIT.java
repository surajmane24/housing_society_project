package com.hsp.complaint;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.common.security.Role;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import com.hsp.common.time.BusinessTime;
import com.jayway.jsonpath.JsonPath;
import java.nio.charset.StandardCharsets;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;

/** F-009 T-10, US-2: raising a complaint, without photos. */
class ComplaintRaiseIT extends ComplaintApiSupport {

    LoggedIn handler;
    LoggedIn me;
    UUID flat;

    @BeforeEach
    void people() {
        handler = handler();
        me = person(handler, "Ramesh Kulkarni", Role.TENANT);
        flat = flat(handler);
        link(me, flat, "TENANT", null);
    }

    private Instant india(LocalDate day, String time) {
        return day.atTime(LocalTime.parse(time)).atZone(BusinessTime.ASIA_KOLKATA).toInstant();
    }

    private Map<String, Object> row(String id) {
        return db.queryForMap("select * from complaint where id = ?::uuid", id);
    }

    private static Instant at(Object column) {
        return ((Timestamp) column).toInstant();
    }

    /** AC-2.2, AC-13.1: everything one form leaves behind. */
    @Test
    void aValidComplaint() throws Exception {
        LocalDate day = today().plusDays(1);
        timeInIndia(day, "19:00");
        me = again(me);
        handler = again(handler);
        String id = read(raise(me, form(flat, "title", " Lift stops ")).andExpect(status().isCreated()), "$.id");

        Map<String, Object> saved = row(id);
        assertThat(saved).containsEntry("number", 1L).containsEntry("status", "OPEN").containsEntry("category", "LIFT").containsEntry("title", "Lift stops").containsEntry("flat_id", flat)
                .containsEntry("raised_by_member_id", me.member().getId()).containsEntry("state_version", 0L);
        assertThat(at(saved.get("answer_by"))).as("4 hours of the helpdesk").isEqualTo(india(day.plusDays(1), "11:00"));
        assertThat(at(saved.get("solve_by"))).isEqualTo(india(day.plusDays(2), "20:00"));
        assertThat(db.queryForList("select kind || ' ' || actor_side || ' ' || audience from complaint_entry where complaint_id = ?::uuid", String.class, id)).containsExactly("RAISED RAISER ALL");

        assertThat(ComplaintRaiseIT.<List<String>>read(fetch(me, MINE), "$.items[*].id")).containsExactly(id);
        assertThat(ComplaintRaiseIT.<List<String>>read(fetch(handler, ALL), "$.items[*].id")).containsExactly(id);
        assertThat(ComplaintRaiseIT.<List<String>>read(fetch(me, MINE + "/" + id), "$.timeline[*].kind")).containsExactly("RAISED");

        Map<String, Object> audit = db.queryForMap("select actor, detail::text as detail from audit_log where action = 'COMPLAINT_RAISED' and target_id = ?::uuid", id);
        assertThat(audit).containsEntry("actor", me.person().getId().toString());
        assertThat(JsonPath.<Map<String, Object>>read((String) audit.get("detail"), "$")).isEqualTo(Map.of("category", "LIFT", "about", "FLAT", "photos", 0));
    }

    @Test
    void numbersRiseInEachSociety() throws Exception {
        for (int number = 1; number <= 3; number++) {
            raise(me, form(null, "title", "ab")).andExpect(status().isBadRequest()); // a refused form uses no number
            assertThat(ComplaintRaiseIT.<Integer>read(raise(me, form(null, "place", "Gate 2")).andExpect(status().isCreated()), "$.number")).isEqualTo(number);
        }
        LoggedIn other = owner(handler(), "Somebody else");
        assertThat(ComplaintRaiseIT.<Integer>read(raise(other, form(null)), "$.number")).isEqualTo(1);
    }

    /** AC-2.4. */
    @Test
    void everyFieldErrorAtOnceAndNothingSaved() throws Exception {
        invalid(raise(me, Map.of()), "category", "about", "title", "description");
        invalid(raise(me, form(null, "category", "BILLS", "about", "GARDEN", "title", "ab", "description", "x".repeat(2001), "place", "x".repeat(81))), "category", "about", "title", "description",
                "place");
        invalid(raise(me, form(null, "title", "Lift\nstops", "description", "It stops\u0007 between", "place", "Gate\u202e2")), "title", "description", "place");
        invalid(raise(me, form(flat, "flatId", null, "place", "Kitchen")), "flatId", "place");
        invalid(raise(me, form(null, "flatId", flat)), "flatId");
        invalid(raise(me, "no-uuid", form(null)), "idempotencyKey");
        invalid(send(me, post(MINE).contentType(MediaType.APPLICATION_JSON).content(body(form(null)))), "idempotencyKey");
        nothingSaved();
    }

    private void nothingSaved() {
        for (String table : List.of("complaint", "complaint_entry", "complaint_counter")) {
            assertThat(count(table, me)).as(table).isZero();
        }
    }

    /** AC-2.5: the same characters in the database and in both views. */
    @Test
    void textsAreStoredAsTyped() throws Exception {
        for (String typed : List.of("<script>alert(1)</script>", "<img src=x onerror=alert(1)>", "**bold** letters", "[pay here](http://example.test)", "=1+1 is a sum")) {
            String id = read(raise(me, form(null, "title", typed, "description", typed, "place", typed)).andExpect(status().isCreated()), "$.id");
            assertThat(row(id)).containsEntry("title", typed).containsEntry("description", typed).containsEntry("place", typed);
            for (ResultActions view : List.of(fetch(me, MINE + "/" + id), fetch(handler, ALL + "/" + id))) {
                Map<String, Object> shown = read(view, "$");
                assertThat(shown).containsEntry("title", typed).containsEntry("description", typed).containsEntry("place", typed);
            }
        }
        String id = read(raise(again(me), form(null, "description", "First line\r\nsecond line")), "$.code");
        assertThat(id).as("the sixth of the day").isEqualTo("COMPLAINT_DAILY_LIMIT");
    }

    /** AC-2.7: one answer for every flat that is not mine now, whatever the reason. */
    @Test
    void aFlatThatIsNotMine() throws Exception {
        UUID left = flat(handler);
        link(me, left, "OWNER", null);
        moveOut(me, left);
        LoggedIn stranger = handler();
        Map<String, UUID> flats = new LinkedHashMap<>();
        flats.put("a neighbour's", flat(handler));
        flats.put("of another society", flat(stranger));
        flats.put("moved out of", left);
        flats.put("not there", UUID.randomUUID());
        List<String> answers = new ArrayList<>();
        for (var f : flats.entrySet()) {
            ResultActions answer = raise(me, form(f.getValue()));
            invalid(answer, "flatId");
            answers.add(ComplaintRaiseIT.<List<Object>>read(answer, "$.fieldErrors").toString());
        }
        assertThat(answers).hasSize(4);
        assertThat(Set.copyOf(answers)).as("nobody learns why").hasSize(1);
        nothingSaved();
    }

    /** AC-2.8. */
    @Test
    void withoutAFlatNothing() throws Exception {
        refused(raise(person(handler, "Not linked", Role.OWNER), form(null)), 403, "COMPLAINTS_NOT_LINKED");
        refused(raise(person(handler, "Not linked", Role.OWNER), Map.of()), 403, "COMPLAINTS_NOT_LINKED");
        refused(raise(handler, form(null)), 403, "FORBIDDEN");
        refused(raise(person(handler, "Treasurer", Role.TREASURER), form(null)), 403, "FORBIDDEN");
        moveOut(me, flat);
        refused(raise(me, form(flat)), 403, "COMPLAINTS_NOT_LINKED");
        nothingSaved();
    }

    /** AC-2.6. */
    @Test
    void theSameFormTwice() throws Exception {
        UUID key = UUID.randomUUID();
        String first = raise(me, key, form(flat)).andExpect(status().isCreated()).andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        String second = raise(me, key, form(flat, "title", "Lift stops ")).andExpect(status().isOk()).andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        assertThat(second).isEqualTo(first);
        assertThat(count("complaint", me)).isEqualTo(1);
        assertThat(count("complaint_entry", me)).isEqualTo(1);
        refused(raise(me, key, form(flat, "title", "Something else")), 409, "COMPLAINT_ALREADY_SAVED");
        // the key of somebody else: refused, and nothing about his complaint
        LoggedIn other = person(handler, "Asha Patil", Role.OWNER);
        link(other, flat, "OWNER", null);
        ResultActions answer = refused(raise(other, key, form(flat)), 409, "COMPLAINT_ALREADY_SAVED");
        assertThat(answer.andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8)).doesNotContain(ComplaintRaiseIT.<String>readText(first, "$.id"));
        assertThat(count("complaint", me)).isEqualTo(1);
        // the flat is gone: the saved complaint is not shown again
        link(me, flat(handler), "OWNER", null);
        moveOut(me, flat);
        refused(raise(me, key, form(flat)), 404, "NOT_FOUND");
    }

    private static <T> T readText(String json, String path) {
        return JsonPath.read(json, path);
    }
}
