package com.hsp.complaint;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.common.security.Role;
import com.hsp.common.testsupport.OwnerJdbc;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import com.hsp.common.time.BusinessTime;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.ResultActions;

/** AC-4.2, AC-6.2, AC-6.3: the filters, the search and the order of both lists. A text that was taken away: {@code ComplaintTextRemovalIT}. */
class ComplaintListIT extends ComplaintApiSupport {

    LoggedIn handler;
    LoggedIn raiser;
    UUID flat;
    Instant base;

    @BeforeEach
    void people() {
        handler = person(handler(), "Handler Joshi", Role.COMMITTEE_MEMBER);
        raiser = person(handler, "Ramesh Kulkarni", Role.OWNER);
        flat = flat(handler);
        link(raiser, flat, "OWNER", null);
        base = now().minus(Duration.ofDays(1));
    }

    /** A complaint with this title, one minute younger than the one before. */
    private UUID titled(LoggedIn who, UUID about, String title, Object... changes) {
        base = base.plusSeconds(60);
        return complaint(who, about, with(with(Map.of(), "title", title, "raised_at", base, "solve_from", base, "last_public_at", base, "answer_by", base.plus(Duration.ofHours(4)), "solve_by",
                base.plus(Duration.ofDays(2))), changes).entrySet().stream().flatMap(e -> java.util.stream.Stream.of(e.getKey(), e.getValue())).toArray());
    }

    /** The titles found, in the order of the answer. */
    private List<String> find(LoggedIn who, String path, Object... params) throws Exception {
        ResultActions answer = fetch(who, path, params).andExpect(status().isOk());
        List<String> titles = read(answer, "$.items[*].title");
        assertThat(ComplaintListIT.<Integer>read(answer, "$.totalItems")).isEqualTo(titles.size());
        return titles;
    }

    private List<String> all(Object... params) throws Exception {
        return find(handler, ALL, params);
    }

    private List<String> mine(Object... params) throws Exception {
        return find(raiser, MINE, params);
    }

    private void stateOf(UUID id, String status) {
        boolean closed = status.equals("CLOSED");
        db.update("update complaint set status = ?, resolved_at = ?, closed_at = ?, closed_how = ? where id = ?", status, closed || status.equals("RESOLVED") ? java.sql.Timestamp.from(now()) : null,
                closed ? java.sql.Timestamp.from(now()) : null, closed ? "CONFIRMED" : null, id);
    }

    /** AC-4.2. */
    @Test
    void myComplaintsShowNotClosedFirst() throws Exception {
        for (String s : STATUSES) {
            stateOf(titled(raiser, flat, s), s);
        }
        assertThat(mine()).containsExactly("RESOLVED", "IN_PROGRESS", "OPEN");
        assertThat(mine("show", "NOT_CLOSED")).containsExactly("RESOLVED", "IN_PROGRESS", "OPEN");
        assertThat(mine("show", "CLOSED")).containsExactly("CLOSED");
        assertThat(mine("show", "ALL")).containsExactly("CLOSED", "RESOLVED", "IN_PROGRESS", "OPEN");
        fetch(raiser, MINE, "show", "MINE").andExpect(status().isBadRequest());
    }

    /** AC-4.2: number or title, in what he may see; the description is not searched for him. */
    @Test
    void searchInMyComplaints() throws Exception {
        UUID lift = titled(raiser, flat, "The LIFT stops");
        titled(raiser, flat, "Water 100%_\\ gone");
        titled(raiser, null, "Garden", "description", "Next to the lift there is a hole.");
        titled(owner(handler, "Somebody else"), null, "His lift");
        stateOf(titled(raiser, flat, "Old lift"), "CLOSED");
        assertThat(mine("q", "lift")).containsExactly("The LIFT stops");
        assertThat(mine("q", " LiFt ", "show", "ALL")).containsExactly("Old lift", "The LIFT stops");
        Object number = row(lift).get("number");
        assertThat(mine("q", "c-" + number)).contains("The LIFT stops");
        for (String sign : List.of("0%", "%_", "_\\", "\\ g")) {
            assertThat(mine("q", sign)).as(sign).containsExactly("Water 100%_\\ gone");
        }
        for (String nothing : List.of("%%", "__", "a_e", "\\\\", "hole", "Ramesh")) {
            assertThat(mine("q", nothing)).as(nothing).isEmpty();
        }
        assertThat(mine("q", "")).hasSize(3);
        for (String bad : List.of("x", " x ", "x".repeat(101), "a\u0000b", "li\u202eft")) {
            invalid(fetch(raiser, MINE, "q", bad), "q");
            invalid(fetch(handler, ALL, "q", bad), "q");
        }
    }

    /** Design 0.7: newest raised first and nothing else, so that no step he must not see moves a line. */
    @Test
    void myComplaintsKeepTheirOrder() throws Exception {
        UUID oldest = titled(raiser, flat, "Lift one");
        titled(raiser, flat, "Lift two");
        titled(raiser, null, "Lift three");
        done(handler, oldest, "assignee", "memberId", handler.member().getId());
        done(handler, oldest, "work-given-to", "text", "Vikas");
        step(handler, ALL, oldest, "entries", UUID.randomUUID(), Map.of("kind", "NOTE", "text", "Ask him")).andExpect(status().isCreated());
        step(handler, ALL, oldest, "entries", UUID.randomUUID(), Map.of("kind", "REPLY", "text", "At five")).andExpect(status().isCreated());
        done(handler, oldest, "start");
        for (Object[] params : new Object[][] {{}, {"q", "lift"}, {"show", "ALL"}, {"show", "ALL", "q", "lift"}, {"sort", "raisedAt,asc"}, {"sort", "lastUpdateAt"}}) {
            var answer = fetch(raiser, MINE, params);
            if (params.length > 0 && params[0].equals("sort")) {
                answer.andExpect(status().isBadRequest());
            } else {
                assertThat(ComplaintListIT.<List<String>>read(answer, "$.items[*].title")).containsExactly("Lift three", "Lift two", "Lift one");
            }
        }
    }

    /** AC-6.2, each filter alone. */
    @Test
    void eachFilterOfTheCommittee() throws Exception {
        for (String s : STATUSES) {
            stateOf(titled(raiser, flat, s, "category", s.equals("OPEN") ? "PARKING" : "LIFT"), s);
        }
        titled(raiser, null, "Common");
        assertThat(all()).containsExactly("Common", "CLOSED", "RESOLVED", "IN_PROGRESS", "OPEN");
        assertThat(all("status", "OPEN")).containsExactly("Common", "OPEN");
        assertThat(all("status", "RESOLVED", "status", "CLOSED")).containsExactly("CLOSED", "RESOLVED");
        assertThat(all("status", "OPEN,CLOSED")).containsExactly("Common", "CLOSED", "OPEN");
        assertThat(all("category", "PARKING")).containsExactly("OPEN");
        assertThat(all("about", "COMMON_AREA")).containsExactly("Common");
        assertThat(all("about", "FLAT", "status", "OPEN")).as("two together").containsExactly("OPEN");
        assertThat(all("about", "FLAT", "category", "LIFT", "q", "resolv")).containsExactly("RESOLVED"); // no word of a to f: the code of a wing is random
        for (String[] bad : new String[][] {{"status", "DONE"}, {"category", "BILLS"}, {"about", "BLOCK"}, {"pastTarget", "maybe"}, {"rating", "5"}, {"from", "yesterday"}, {"sort", "title"}, {"sort", "lastPublicAt"}}) {
            fetch(handler, ALL, (Object[]) bad).andExpect(status().isBadRequest());
        }
    }

    /** AC-6.2, AC-7.5, trap 9. */
    @Test
    void assignedTo() throws Exception {
        LoggedIn second = person(handler, "Meera Shah", Role.SOCIETY_ADMIN);
        LoggedIn gone = person(handler, "Asha Patil", Role.COMMITTEE_MEMBER);
        String[] who = {"mine", "hers", "gone", "nobody"};
        LoggedIn[] to = {handler, second, gone, null};
        for (int i = 0; i < 4; i++) {
            UUID id = titled(raiser, flat, who[i]);
            if (to[i] != null) {
                done(handler, id, "assignee", "memberId", to[i].member().getId());
            }
        }
        stateOf(titled(raiser, flat, "closed"), "CLOSED");
        assertThat(all("assigned", "NONE")).containsExactly("nobody");
        assertThat(all("assigned", gone.member().getId())).containsExactly("gone");
        db.update("update society_member set roles = '{TREASURER}' where id = ?", gone.member().getId());
        assertThat(all("assigned", "NONE")).as("from the next request on").containsExactly("nobody", "gone");
        assertThat(all("assigned", gone.member().getId())).isEmpty();
        assertThat(all("assigned", "ME")).containsExactly("mine");
        assertThat(find(second, ALL, "assigned", "ME")).containsExactly("hers");
        assertThat(all("assigned", second.member().getId())).containsExactly("hers");
        assertThat(all("assigned", UUID.randomUUID())).isEmpty();
        assertThat(all("assigned", raiser.member().getId())).isEmpty();
        assertThat(all("assigned", "")).hasSize(5);
        for (String bad : List.of("me", "somebody", "1-1-1-1-1")) {
            invalid(fetch(handler, ALL, "assigned", bad), "assigned");
        }
    }

    /** AC-6.2, BR-16: after "Solve by", and only while somebody has to work on it. */
    @Test
    void pastTarget() throws Exception {
        Object[] late = {"solve_by", now().minusSeconds(1)};
        for (String s : STATUSES) {
            stateOf(titled(raiser, flat, s, late), s);
        }
        titled(raiser, flat, "in time", "solve_by", now().plus(Duration.ofMinutes(5)));
        assertThat(all("pastTarget", "true")).containsExactly("IN_PROGRESS", "OPEN");
        assertThat(all("pastTarget", "true", "status", "OPEN")).containsExactly("OPEN");
        assertThat(all("pastTarget", "false")).hasSize(5);
    }

    /** Days are days in India, both included. */
    @Test
    void raisedFromAndTo() throws Exception {
        LocalDate day = LocalDate.of(2026, 3, 10);
        String[] times = {"2026-03-09T23:59:59.999999", "2026-03-10T00:00:00", "2026-03-10T23:59:59.999999", "2026-03-11T00:00:00"};
        for (String t : times) {
            titled(raiser, flat, t, "raised_at", java.time.LocalDateTime.parse(t).atZone(BusinessTime.ASIA_KOLKATA).toInstant());
        }
        assertThat(all("from", day, "to", day)).containsExactly(times[2], times[1]);
        assertThat(all("from", day)).containsExactly(times[3], times[2], times[1]);
        assertThat(all("to", day)).containsExactly(times[2], times[1], times[0]);
        invalid(fetch(handler, ALL, "from", day, "to", day.minusDays(1)), "to");
        invalid(fetch(handler, ALL, "from", "1999-12-31", "to", "2100-01-01"), "from", "to");
        fetch(handler, ALL, "from", "+999999999-12-31").andExpect(status().isBadRequest());
        fetch(handler, ALL, "to", "-999999999-01-01").andExpect(status().isBadRequest());
    }

    @Test
    void rating() throws Exception {
        for (int stars = 1; stars <= 5; stars++) {
            stateOf(titled(raiser, flat, "stars " + stars), "CLOSED");
            db.update("update complaint set rating_stars = ?, rated_at = closed_at where title = ? and society_id = ?", stars, "stars " + stars, handler.society().getId());
        }
        titled(raiser, flat, "none");
        assertThat(all("rating", "LOW")).containsExactly("stars 2", "stars 1");
        assertThat(all("rating", "MID")).containsExactly("stars 3");
        assertThat(all("rating", "HIGH")).containsExactly("stars 5", "stars 4");
        assertThat(all("rating", "NONE")).containsExactly("none");
    }

    /** AC-6.3: number, title, description, flat label and the name of the raiser. */
    @Test
    void searchOfTheCommittee() throws Exception {
        UUID one = titled(raiser, flat, "Pump", "description", "The WATER pump is loud 50%.");
        LoggedIn asha = owner(handler, "Asha O'Brien_Patil");
        titled(asha, null, "Gate");
        for (int i = 0; i < 9; i++) {
            titled(asha, null, "Filler " + i);
        }
        assertThat(all("q", "wAtEr")).containsExactly("Pump");
        assertThat(all("q", "pump the")).as("title and description are two texts, but close").containsExactly("Pump");
        assertThat(all("q", "0%")).containsExactly("Pump");
        assertThat(all("q", "%.")).containsExactly("Pump");
        assertThat(all("q", "w_t")).isEmpty();
        assertThat(all("q", "kulk")).containsExactly("Pump");
        assertThat(all("q", "O'BRIEN_")).hasSize(10);
        Object number = row(one).get("number");
        assertThat(all("q", "C-" + number)).contains("Pump");
        String label = read(fetch(handler, ALL + "/" + one), "$.flatLabel");
        assertThat(all("q", label.toLowerCase(java.util.Locale.ROOT))).containsExactly("Pump");
        assertThat(all("q", label.replace("-", ""))).containsExactly("Pump");
        // nothing else is searched
        done(handler, one, "work-given-to", "text", "Vikas Plumber");
        done(handler, one, "resolve", "note", "Zebra crossing");
        assertThat(all("q", "vikas")).isEmpty();
        assertThat(all("q", "zebra")).isEmpty();
        assertThat(find(handler(), ALL, "q", "pump")).as("another society").isEmpty();
    }

    /** More names than the search of the message log gives (500): no complaint is lost. The mobiles 79_0000_xxxx are of this test only (the timing tests load 6_1xx to 7_8xx). */
    @Test
    void aNameThatManyHave() throws Exception {
        OwnerJdbc.together(db, () -> {
            db.update("insert into person (id, name, mobile, email, created_at, created_by, updated_at, updated_by) select gen_random_uuid(), 'Kulkarni Copy', '+9179' || lpad(n::text, 8, '0'), 't79' || lpad(n::text, 8, '0') || '@example.in', now(), 'test', now(), 'test'"
                    + " from generate_series(1, 600) n");
            db.update("insert into society_member (id, society_id, person_id, roles, status, invited_at, created_at, created_by, updated_at, updated_by) select gen_random_uuid(), ?, id, '{OWNER}', 'ACTIVE', now(), now(), 'test', now(), 'test'"
                    + " from person where name = 'Kulkarni Copy'", handler.society().getId());
        });
        try {
            titled(raiser, flat, "Pump");
            db.update("insert into complaint (id, society_id, number, category, about, title, description, status, raised_by_member_id, raised_at, answer_by, solve_from, solve_by, last_public_at, request_key,"
                    + " request_hash, created_at, created_by, updated_at, updated_by) select gen_random_uuid(), m.society_id, 1000 + row_number() over (), 'LIFT', 'COMMON_AREA', 'By a copy', 'Nothing special here', 'OPEN',"
                    + " m.id, now(), now(), now(), now() + interval '1 day', now(), gen_random_uuid(), repeat('0', 64), now(), 'test', now(), 'test' from society_member m where m.society_id = ? and m.created_by = 'test'"
                    + " and m.person_id in (select id from person where name = 'Kulkarni Copy')", handler.society().getId());
            assertThat(ComplaintListIT.<Integer>read(fetch(handler, ALL, "q", "kulkarni"), "$.totalItems")).isEqualTo(601);
        } finally {
            db.update("delete from complaint where title = 'By a copy'");
            db.update("delete from society_member where person_id in (select id from person where name = 'Kulkarni Copy')");
            db.update("delete from person where name = 'Kulkarni Copy'");
        }
    }

    /** AC-6.2; equal times stay in one order over the pages. */
    @Test
    void sorting() throws Exception {
        Instant late = now().plus(Duration.ofDays(5));
        titled(raiser, flat, "Lift A", "solve_by", late);
        titled(raiser, flat, "Lift B", "solve_by", late.minusSeconds(60));
        titled(raiser, flat, "Lift C", "solve_by", late.plusSeconds(60));
        assertThat(all("sort", "solveBy")).containsExactly("Lift B", "Lift A", "Lift C");
        assertThat(all("sort", "solveBy,desc")).containsExactly("Lift C", "Lift A", "Lift B");
        assertThat(all("sort", "raisedAt,asc")).containsExactly("Lift A", "Lift B", "Lift C");
        assertThat(all("sort", "raisedAt,desc", "q", "lift")).containsExactly("Lift C", "Lift B", "Lift A");
        db.update("update complaint set solve_by = ? where society_id = ?", java.sql.Timestamp.from(late), handler.society().getId());
        List<String> pages = new ArrayList<>();
        for (int page = 0; page < 3; page++) {
            pages.addAll(read(fetch(handler, ALL, "sort", "solveBy", "size", 1, "page", page), "$.items[*].title"));
        }
        assertThat(pages).containsExactlyInAnyOrder("Lift A", "Lift B", "Lift C");
    }
}
