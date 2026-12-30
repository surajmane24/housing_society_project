package com.hsp.complaint;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.common.security.Role;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import com.hsp.common.testsupport.TestPhotos;
import com.hsp.complaint.service.ComplaintClockJob;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.ResultActions;

/** F-009, tests of the tester: scenes across several stories that the tests of the developer do not have, asked from outside and written from the requirements. */
class ComplaintTesterIT extends ComplaintMessageSupport {

    private static final String SECRET = "Zanzibar: he shouted at the plumber";

    @Autowired ComplaintClockJob job;

    LoggedIn admin;
    LoggedIn raiser;
    UUID flat;

    @BeforeEach
    void people() throws Exception {
        admin = admin(handler(), "Vijay Rao");
        raiser = withPhone(person(admin, "Ramesh Kulkarni", Role.OWNER));
        flat = flat(admin);
        link(raiser, flat, "OWNER", null);
    }

    private String raisedAbout(LoggedIn who, UUID about, Object... changes) throws Exception {
        return read(raise(who, form(about, changes)).andExpect(status().isCreated()), "$.id");
    }

    // ---- AC-10.3, AC-10.10, AC-4.4, AC-5.9: a handler with a complaint of his own

    /** What the raiser of {@code id} gets from every address of his own family that shows anything of it, in one text. */
    private String everythingOf(LoggedIn who, String id) throws Exception {
        StringBuilder all = new StringBuilder(content(fetch(who, MINE + "/" + id).andExpect(status().isOk())));
        for (String show : List.of("NOT_CLOSED", "CLOSED", "ALL")) {
            all.append(content(fetch(who, MINE, "show", show).andExpect(status().isOk())));
        }
        return all.append(content(fetch(who, INBOX).andExpect(status().isOk()))).toString();
    }

    @Test
    void hisOwnInternalNoteIsNotInHisViewAsRaiser() throws Exception {
        LoggedIn both = withPhone(person(admin, "Anil Gokhale", Role.COMMITTEE_MEMBER, Role.OWNER));
        link(both, flat, "OWNER", null);
        String id = raisedAbout(both, flat);
        Map<String, Object> before = read(fetch(both, MINE + "/" + id), "$");

        String photo = photo(both);
        // once without a choice, once with the kind and a photo
        note(both, id, SECRET + " 1");
        step(both, ALL, id, "entries", UUID.randomUUID(), Map.of("kind", "NOTE", "text", SECRET + " 2", "photoIds", List.of(photo))).andExpect(status().isCreated());
        process(admin);

        assertThat(content(fetch(both, ALL + "/" + id))).as("as a handler he reads both").contains(SECRET + " 1", SECRET + " 2", photo);
        assertThat(everythingOf(both, id)).as("as the raiser he reads none").doesNotContain("Zanzibar", photo, "NOTE", "noteCount", "stateVersion");
        assertThat(ComplaintTesterIT.<Map<String, Object>>read(fetch(both, MINE + "/" + id), "$")).as("not one value of his view has moved").isEqualTo(before);
        assertThat(ComplaintTesterIT.<List<Object>>read(fetch(both, MINE, "q", "Zanzibar"), "$.items")).isEmpty();
        refused(download(both, MINE, id, photo), 404, "FILE_NOT_FOUND");
        download(both, ALL, id, photo).andExpect(status().isOk());
        assertThat(inbox(both)).isEmpty();

        // a note on the closed complaint: the same
        done(admin, id, "resolve", "note", "Pipe replaced");
        answered(both, id, "confirm");
        note(both, id, SECRET + " 3");
        assertThat(everythingOf(both, id)).contains("Pipe replaced").doesNotContain("Zanzibar");

        // and when he is no handler any more, only the view of the raiser is left
        roles(both, "OWNER");
        LoggedIn resident = again(both);
        assertThat(everythingOf(resident, id)).contains("Pipe replaced").doesNotContain("Zanzibar", photo);
        refused(fetch(resident, ALL + "/" + id), 403, "FORBIDDEN");
        refused(download(resident, MINE, id, photo), 404, "FILE_NOT_FOUND");
    }

    // ---- AC-5.3, AC-5.5, AC-9.8, AC-10.10, AC-11.5, AC-12.4: no step for anybody who is not the raiser of now

    private Map<String, ResultActions> everyStepOfARaiser(LoggedIn who, Object id, Object photo) throws Exception {
        Map<String, ResultActions> out = new LinkedHashMap<>();
        out.put("comment", step(who, MINE, id, "comments", UUID.randomUUID(), Map.of("text", "Hello")));
        out.put("confirm", answer(who, id, "confirm", "rating", Map.of("stars", 5)));
        out.put("not solved", answer(who, id, "not-solved", "reason", "It still leaks"));
        out.put("withdraw", answer(who, id, "withdraw"));
        out.put("rate", step(who, MINE, id, "rating", UUID.randomUUID(), Map.of("stars", 1)));
        out.put("open the photo", download(who, MINE, id, photo));
        out.put("remove the photo", send(who, delete(MINE + "/" + id + "/photos/" + photo).header("Idempotency-Key", UUID.randomUUID())));
        return out;
    }

    @Test
    void whoIsNotTheRaiserOfNowDoesNothingInAnyStatus() throws Exception {
        UUID other = flat(admin);
        link(raiser, other, "OWNER", null);
        LoggedIn spouse = person(admin, "Sunita Kulkarni", Role.FAMILY_MEMBER);
        link(spouse, flat, "FAMILY", null);
        LoggedIn tenant = person(admin, "Farid Khan", Role.TENANT);
        link(tenant, flat, "TENANT", null);
        LoggedIn treasurer = person(admin, "Tara Treasurer", Role.TREASURER);
        for (String status : STATUSES) {
            UUID id = complaint(raiser, flat, state(status));
            UUID photo = attachedPhoto(raiser, id, null, "ALL");
            moveOut(raiser, flat);
            Map<String, Object> before = row(id);
            for (LoggedIn who : List.of(spouse, tenant, raiser)) { // the raiser still lives in the other flat
                everyStepOfARaiser(who, id, photo).forEach((what, answer) -> assertThat(answer.andReturn().getResponse().getStatus()).as("%s of %s, %s", what, who.person().getName(), status).isEqualTo(404));
            }
            everyStepOfARaiser(treasurer, id, photo).forEach((what, answer) -> assertThat(answer.andReturn().getResponse().getStatus()).as("%s of the Treasurer, %s", what, status).isEqualTo(403));
            assertThat(row(id)).as("nothing was stored").isEqualTo(before);
            assertThat(kinds(id)).isEmpty();
            assertThat(fileStatus(photo)).isEqualTo("ATTACHED");
            // the handlers go on, and he has it back when he comes back to this flat (AC-5.6, AC-5.7)
            assertThat(ComplaintTesterIT.<String>read(fetch(admin, ALL + "/" + id), "$.raiser.mark")).isEqualTo("LEFT_FLAT");
            db.update("update flat_link set moved_out_on = null, end_reason = null where member_id = ? and flat_id = ?", raiser.member().getId(), flat);
            fetch(raiser, MINE + "/" + id).andExpect(status().isOk());
        }
    }

    /** E-6: the relation may change, the flat counts. */
    @Test
    void aTenantWhoBuysTheFlatKeepsHisComplaint() throws Exception {
        LoggedIn tenant = person(admin, "Chitra Nair", Role.TENANT, Role.OWNER);
        UUID rented = flat(admin);
        link(tenant, rented, "TENANT", null);
        String id = raisedAbout(tenant, rented);
        moveOut(tenant, rented);
        refused(fetch(tenant, MINE + "/" + id), 403, "COMPLAINTS_NOT_LINKED");
        link(tenant, rented, "OWNER", null);
        fetch(tenant, MINE + "/" + id).andExpect(status().isOk());
        comment(tenant, id, "Still here");
        assertThat(ComplaintTesterIT.<List<String>>read(fetch(admin, ALL + "/" + id), "$.raiser.flats[*].relation")).containsExactly("OWNER");
    }

    /** AC-3.13 with AC-5.5: a photo that waits does not help somebody who has no flat any more, and he sends no new one. */
    @Test
    void aPhotoThatWaitsAfterMovingOut() throws Exception {
        String photo = photo(raiser);
        moveOut(raiser, flat);
        int tries = count("upload_attempt", raiser);
        refused(upload(raiser, TestPhotos.jpeg(40, 30)), 403, "COMPLAINTS_NOT_LINKED");
        refused(raise(raiser, form(null, "photoIds", List.of(photo))), 403, "COMPLAINTS_NOT_LINKED");
        assertThat(count("complaint", raiser)).isZero();
        assertThat(count("upload_attempt", raiser)).isEqualTo(tries);
        assertThat(fileStatus(photo)).isNotEqualTo("ATTACHED");
    }

    // ---- AC-11.2, AC-11.4, AC-2.6: a text that was taken away stays away

    @Test
    void theSameFormAgainDoesNotBringARemovedTextBack() throws Exception {
        UUID key = UUID.randomUUID();
        Map<String, Object> form = form(flat, "title", "Zanzibar title", "description", "Zanzibar and the neighbour");
        String id = read(raise(raiser, key, form).andExpect(status().isCreated()), "$.id");
        UUID commentKey = UUID.randomUUID();
        Map<String, Object> comment = Map.of("text", "Zanzibar again");
        step(raiser, MINE, id, "comments", commentKey, comment).andExpect(status().isCreated());
        String entry = db.queryForObject("select id::text from complaint_entry where complaint_id = ?::uuid and kind = 'COMMENT'", String.class, id);
        step(admin, ALL, id, "removals", UUID.randomUUID(), Map.of("target", "TITLE", "reason", "Names a neighbour")).andExpect(status().isOk());
        step(admin, ALL, id, "removals", UUID.randomUUID(), Map.of("target", "DESCRIPTION", "reason", "Names a neighbour")).andExpect(status().isOk());
        step(admin, ALL, id, "removals", UUID.randomUUID(), Map.of("target", "ENTRY_TEXT", "targetId", entry, "reason", "Names a neighbour")).andExpect(status().isOk());

        // B-075 (AC-B075.2): nothing is left to compare with, so the same request is refused; before, it was answered with the complaint
        assertThat(content(refused(raise(raiser, key, form), 409, "COMPLAINT_ALREADY_SAVED"))).doesNotContain("Zanzibar", "Names a neighbour");
        assertThat(content(refused(step(raiser, MINE, id, "comments", commentKey, comment), 409, "COMPLAINT_ALREADY_SAVED"))).doesNotContain("Zanzibar", "Names a neighbour");
        assertThat(count("complaint", raiser)).isEqualTo(1);
        for (String table : List.of("complaint", "complaint_entry", "audit_log", "notification", "inbox_item", "notification_request")) {
            assertThat(db.queryForObject("select count(*) from " + table + " t where t::text ilike '%zanzibar%'", Integer.class)).as(table).isZero();
        }
        assertThat(ComplaintTesterIT.<List<Object>>read(fetch(admin, ALL, "q", "zanzibar"), "$.items")).isEmpty();
        assertThat(ComplaintTesterIT.<List<Object>>read(fetch(raiser, MINE, "q", "zanzibar"), "$.items")).isEmpty();
    }

    // ---- US-13 through the API, at the edges of the day, the month and the year in India

    private Map<String, Object> raisedAt(LocalDate day, String time, String category) throws Exception {
        timeInIndia(day, time);
        raiser = again(raiser);
        return row(raisedAbout(raiser, flat, "category", category));
    }

    private static Instant india(String localDateTime) {
        return java.time.LocalDateTime.parse(localDateTime).atZone(java.time.ZoneId.of("Asia/Kolkata")).toInstant();
    }

    /** AC-13.2, AC-13.3 around the New Year; and AC-6.2: the days of the filter are days in India. The year does not matter, it only has to be fixed. */
    @Test
    void theTargetsAroundMidnightAndNewYear() throws Exception {
        Map<String, Object> late = raisedAt(LocalDate.of(2031, 12, 31), "23:30", "LIFT");
        Map<String, Object> early = raisedAt(LocalDate.of(2032, 1, 1), "00:10", "LIFT");
        Map<String, Object> cleaning = raisedAt(LocalDate.of(2032, 1, 1), "19:00", "CLEANING_GARBAGE");
        assertThat(at(late.get("answer_by"))).isEqualTo(india("2032-01-01T12:00:00"));
        assertThat(at(late.get("solve_by"))).isEqualTo(india("2032-01-02T20:00:00"));
        assertThat(at(early.get("answer_by"))).isEqualTo(india("2032-01-01T12:00:00"));
        assertThat(at(early.get("solve_by"))).isEqualTo(india("2032-01-03T20:00:00"));
        assertThat(at(cleaning.get("answer_by"))).isBetween(india("2032-01-02T19:00:00"), india("2032-01-02T19:01:00"));
        assertThat(at(cleaning.get("solve_by"))).isEqualTo(india("2032-01-04T20:00:00"));
        admin = again(admin);
        assertThat(ComplaintTesterIT.<List<String>>read(fetch(admin, ALL, "from", "2031-12-31", "to", "2031-12-31"), "$.items[*].id")).containsExactly(late.get("id").toString());
        assertThat(ComplaintTesterIT.<List<String>>read(fetch(admin, ALL, "from", "2032-01-01", "to", "2032-01-01"), "$.items[*].id"))
                .containsExactly(cleaning.get("id").toString(), early.get("id").toString());
    }

    /** AC-13.6 and AC-13.8: one minute before "Answer by" the category changes, so the reminder comes at the new moment and not at the old one. */
    @Test
    void aCategoryOneMinuteBeforeTheAnswerIsDue() throws Exception {
        String id = raisedAbout(raiser, flat); // at noon, LIFT: 16:00
        at(LocalTime.of(15, 59));
        admin = again(admin);
        done(admin, id, "category", "category", "OTHER"); // 12 hours: 8 today, 4 tomorrow, 12:00
        LocalDate day = today();
        timeInIndia(day, "16:05");
        job.run(admin.society().getId());
        assertThat(requests(admin, "COMPLAINT_SLA_DUE")).isZero();
        timeInIndia(day.plusDays(1), "11:58");
        job.run(admin.society().getId());
        assertThat(requests(admin, "COMPLAINT_SLA_DUE")).isZero();
        timeInIndia(day.plusDays(1), "12:02");
        job.run(admin.society().getId());
        job.run(admin.society().getId());
        assertThat(requests(admin, "COMPLAINT_SLA_DUE")).isEqualTo(1);
    }

    /** AC-13.8, E-7: nobody handles complaints any more when the reminder is due; nothing fails, and the next handler is not told about the past twice. */
    @Test
    void theLastHandlerIsGoneWhenAReminderIsDue() throws Exception {
        String id = raisedAbout(raiser, flat);
        db.update("update society_member set status = 'DEACTIVATED' where society_id = ? and id <> ?", admin.society().getId(), raiser.member().getId());
        at(LocalTime.of(16, 5));
        job.run(admin.society().getId());
        process(admin);
        assertThat(inbox(raiser)).isEmpty();
        assertThat(inbox(admin)).noneMatch(t -> t.contains("no answer yet"));
        assertThat(ComplaintTesterIT.<String>read(fetch(again(raiser), MINE + "/" + id), "$.status")).isEqualTo("OPEN");
    }

    // ---- AC-14.4, AC-14.7, AC-9.5: the last day in the message is a day in India

    @Test
    void theLastDayToAnswerIsADayInIndia() throws Exception {
        String id = raisedAbout(raiser, flat, "title", "Zanzibar lift");
        LocalDate day = today();
        timeInIndia(day.plusDays(1), "00:20"); // in UTC it is still the day before
        admin = again(admin);
        done(admin, id, "resolve", "note", "Zanzibar motor changed");
        process(admin);
        String last = day.plusDays(8).format(java.time.format.DateTimeFormatter.ofPattern("dd-MMM-yyyy", java.util.Locale.ENGLISH));
        Map<String, Object> item = db.queryForMap("select title, body from inbox_item where recipient_member_id = ? order by created_at desc limit 1", raiser.member().getId());
        assertThat(item.get("title") + " " + item.get("body")).contains(number(id), last).doesNotContain("Zanzibar", "Vijay", "Ramesh");
        assertThat(ComplaintTesterIT.<String>read(fetch(again(raiser), MINE + "/" + id), "$.confirmUntil")).isEqualTo(at(row(id).get("resolved_at")).plus(java.time.Duration.ofDays(7)).toString());
    }

    // ---- AC-15.1: the text names the next moment in India

    @Test
    void theSixthNamesTheNextMomentInIndia() throws Exception {
        for (int i = 0; i < 5; i++) {
            raisedAbout(raiser, flat);
        }
        Instant first = at(db.queryForObject("select min(raised_at) from complaint where raised_by_member_id = ?", java.sql.Timestamp.class, raiser.member().getId()));
        String next = first.plus(java.time.Duration.ofDays(1)).atZone(java.time.ZoneId.of("Asia/Kolkata")).format(java.time.format.DateTimeFormatter.ofPattern("dd-MMM-yyyy", java.util.Locale.ENGLISH));
        ResultActions refused = refused(raise(raiser, form(flat)), 429, "COMPLAINT_DAILY_LIMIT");
        assertThat(ComplaintTesterIT.<String>read(refused, "$.detail")).startsWith("You can raise at most 5 complaints in 24 hours. The next one is possible after " + next).contains("12:0");
    }
}
