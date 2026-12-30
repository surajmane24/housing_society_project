package com.hsp.complaint;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.common.security.Role;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import java.util.UUID;
import java.util.concurrent.Callable;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.ResultActions;

/**
 * F-009 N-1, N-2 (AC-2.10, 4.9, 6.9), design 10.4: 50,000 complaints, 5,000 of them not closed, 6,000 residents, 50 handlers, one person with 200 complaints, one
 * complaint with 100 comments. Titles of 20 to 120 characters, descriptions of 50 to 400 characters of ordinary words, 1,000 of them of 2,000 characters. The
 * figures are in the log and in the dev notes.
 */
class ComplaintTimingIT extends ComplaintApiSupport {

    private static final int COMPLAINTS = 50_000;
    private static final int RESIDENTS = 6_000;
    private static final int LIMIT = 3_000;
    /** 60 words of 3 to 11 letters; the rare word "chimneys" is put into 1,000 descriptions by itself. */
    private static final String WORDS = "(string_to_array('water lift gate light parking garden pump tank wall door window stairs roof leak noise smell broken since morning evening yesterday again please repair the and near "
            + "block floor corridor bulb switch cable meter pipe drain tap basement terrace club house guard camera key lock paint crack tile garbage bin sweeper timing monday sunday neighbours children play area "
            + "visitors delivery scooter', ' '))";

    private static final String AUDIT = "created_at, created_by, updated_at, updated_by";
    private static final String NOW = "now(), 'test', now(), 'test'";

    private static void say(String what, long ms) {
        System.out.println("ComplaintTimingIT: 50000 complaints, " + what + " " + ms + " ms");
    }

    /** The first call, as a person meets it; it must be right and within the limit. */
    private ResultActions within3s(String what, Callable<ResultActions> call) throws Exception {
        long t = System.nanoTime();
        ResultActions answer = call.call().andExpect(status().is2xxSuccessful());
        long ms = (System.nanoTime() - t) / 1_000_000;
        say(what, ms);
        assertThat(ms).as(what).isLessThanOrEqualTo(LIMIT);
        return answer;
    }

    /** Members with the names "Resident n" or "Handler n"; mobile numbers 7_7xx and 7_8xx, which no other test loads. */
    private void people(UUID society, String name, String role, long mobile, int count) {
        db.update("with p as (insert into person (id, " + AUDIT + ", name, mobile, email) select gen_random_uuid(), " + NOW + ", ? || ' ' || i, '+91' || (? + i), 't' || (? + i) || '@example.in' from generate_series(1, ?) i returning id)"
                + " insert into society_member (id, society_id, " + AUDIT + ", person_id, roles, status, invited_at) select gen_random_uuid(), ?, " + NOW + ", id, array[?]::varchar[], 'ACTIVE', now() from p",
                name, mobile, mobile, count, society, role);
    }

    /** Words {@code first} to {@code first + count} of a walk through the list that is another one for every complaint; repeatable. */
    private static String words(String seed, String count) {
        return "(select string_agg(" + WORDS + "[1 + abs(hashtext(" + seed + " || ':' || w)) % 60], ' ') from generate_series(1, " + count + ") w)";
    }

    private void complaints(UUID society, UUID wing) {
        db.update("insert into flat (id, society_id, " + AUDIT + ", wing_id, number, floor, type, use, area, owner_lives_here) select gen_random_uuid(), ?, " + NOW
                + ", ?, i::text, i % 40, 'TWO_BHK', 'RESIDENTIAL', 850.00, true from generate_series(1, 2000) i", society, wing);
        db.update("insert into complaint (id, society_id, " + AUDIT + ", number, category, about, flat_id, title, description, status, closed_how, closed_at, resolved_at, raised_by_member_id, raised_at,"
                + " assignee_member_id, assigned_by_member_id, assigned_at, answer_by, solve_from, solve_by, last_public_at, rating_stars, rated_at, request_key, request_hash)"
                + " with m as (select member.id, row_number() over (order by p.mobile) - 1 as n from society_member member join person p on p.id = member.person_id where member.society_id = ? and p.name like 'Resident %'),"
                + " h as (select member.id, row_number() over (order by p.mobile) - 1 as n from society_member member join person p on p.id = member.person_id where member.society_id = ? and p.name like 'Handler %'),"
                + " f as (select id, number::int as n from flat where society_id = ? and wing_id = ?),"
                + " c as (select i, i > ? - 5000 as live, i % 50 = 0 as long, now() - make_interval(mins => (? - i) * 20) as raised from generate_series(1, ?) i)"
                + " select gen_random_uuid(), ?, " + NOW + ", c.i, (array['LIFT','WATER_PLUMBING','ELECTRICITY','PARKING','OTHER'])[1 + c.i % 5], case when c.i % 3 = 0 then 'COMMON_AREA' else 'FLAT' end,"
                + " case when c.i % 3 <> 0 then f.id end, rpad(left(" + words("'t' || c.i", "18") + ", 20 + c.i % 101), 20, '.'),"
                + " case when c.long then rpad('chimneys ' || " + words("'d' || c.i", "400") + ", 2000, '.') else rpad(left(" + words("'d' || c.i", "70") + ", 50 + c.i % 351), 50, '.') end,"
                + " case when not c.live then 'CLOSED' else (array['OPEN','IN_PROGRESS','RESOLVED'])[1 + c.i % 3] end, case when not c.live then 'CONFIRMED' end, case when not c.live then c.raised + interval '3 days' end,"
                + " case when not c.live or c.i % 3 = 2 then c.raised + interval '2 days' end, m.id, c.raised, case when c.i % 4 <> 0 then h.id end, case when c.i % 4 <> 0 then h.id end, case when c.i % 4 <> 0 then c.raised end,"
                + " c.raised + interval '4 hours', c.raised, c.raised + interval '30 days', c.raised, case when not c.live and c.i % 2 = 0 then 1 + c.i % 5 end, case when not c.live and c.i % 2 = 0 then c.raised + interval '3 days' end,"
                + " gen_random_uuid(), repeat('0', 64) from c join m on m.n = c.i % ? join h on h.n = c.i % 50 join f on f.n = 1 + c.i % 2000",
                society, society, society, wing, COMPLAINTS, COMPLAINTS, COMPLAINTS, society, RESIDENTS);
        assertThat(db.queryForMap("select count(*) as all, count(*) filter (where status <> 'CLOSED') as live, count(*) filter (where search_text like '%chimneys%') as rare,"
                + " min(char_length(title)) >= 20 and max(char_length(title)) <= 120 and min(char_length(description)) >= 50 as profile, count(*) filter (where char_length(description) = 2000) as long"
                + " from complaint where society_id = ?", society)).containsEntry("all", 50_000L).containsEntry("live", 5_000L).containsEntry("rare", 1_000L).containsEntry("profile", true).containsEntry("long", 1_000L);
        db.update("insert into complaint_counter (society_id, last_number) values (?, ?)", society, COMPLAINTS);
    }

    @Test
    void fiftyThousandComplaints() throws Exception {
        LoggedIn a = handler();
        UUID society = a.society().getId();
        UUID wing = UUID.randomUUID();
        db.update("insert into wing (id, society_id, " + AUDIT + ", code) values (?, ?, " + NOW + ", 'TM')", wing, society);
        people(society, "Resident", "OWNER", 7_700_000_000L, RESIDENTS);
        people(society, "Handler", "COMMITTEE_MEMBER", 7_800_000_000L, 49);
        long t = System.nanoTime();
        // the caller is the 50th handler
        db.update("update person set name = 'Handler 50' where id = ?", a.person().getId());
        complaints(society, wing);
        say("(making the data)", (System.nanoTime() - t) / 1_000_000);

        LoggedIn many = person(a, "Asha Rao", Role.OWNER);
        UUID flat = db.queryForObject("select id from flat where society_id = ? and number = '1'", UUID.class, society);
        link(many, flat, "OWNER", null);
        db.update("update complaint set raised_by_member_id = ?, about = 'COMMON_AREA', flat_id = null where society_id = ? and number % 250 = 7", many.member().getId(), society);
        UUID talk = db.queryForObject("select id from complaint where society_id = ? and number = 257", UUID.class, society);
        db.update("insert into complaint_entry (id, society_id, " + AUDIT + ", complaint_id, kind, audience, happened_at, actor_member_id, actor_side, text, round) select gen_random_uuid(), ?, " + NOW
                + ", ?, 'COMMENT', 'ALL', now() - make_interval(mins => 200 - i), case when i % 2 = 0 then ?::uuid else ?::uuid end, case when i % 2 = 0 then 'RAISER' else 'HANDLER' end, 'Comment number ' || i, 1"
                + " from generate_series(1, 100) i", society, talk, many.member().getId(), a.member().getId());
        db.update("update complaint set comment_count = 100 where id = ?", talk);
        // as a running database has them; a fresh load has none
        db.execute("analyze complaint");
        db.execute("analyze complaint_entry");
        db.execute("analyze person");
        db.execute("analyze society_member");

        LoggedIn another = person(a, "Ravi Kale", Role.OWNER); // she has more than 10 that are not closed, so she cannot raise one
        link(another, flat, "OWNER", null);
        within3s("raise a complaint", () -> raise(another, form(flat)));
        within3s("my complaints, all of 200", () -> fetch(many, MINE, "show", "ALL", "size", 100)).andExpect(jsonPath("$.totalItems").value(200));
        within3s("my complaints, not closed", () -> fetch(many, MINE));
        within3s("my complaints, search", () -> fetch(many, MINE, "show", "ALL", "q", "water"));
        within3s("my complaint with 100 comments", () -> fetch(many, MINE + "/" + talk)).andExpect(jsonPath("$.timeline.length()").value(100));
        within3s("the same for a handler", () -> fetch(a, ALL + "/" + talk));

        within3s("list, first page", () -> fetch(a, ALL)).andExpect(jsonPath("$.totalItems").value(COMPLAINTS + 1));
        within3s("list, page of 100 at the end", () -> fetch(a, ALL, "size", 100, "page", 500));
        Object[][] filters = {{"status", "OPEN"}, {"status", "CLOSED"}, {"status", "OPEN", "status", "IN_PROGRESS"}, {"category", "LIFT"}, {"about", "FLAT"}, {"assigned", "ME"}, {"assigned", "NONE"},
                {"assigned", aHandler(society)}, {"pastTarget", "true"}, {"from", today().minusDays(30), "to", today().minusDays(10)}, {"rating", "LOW"}, {"rating", "MID"}, {"rating", "HIGH"}, {"rating", "NONE"},
                {"pastTarget", "true", "sort", "solveBy"}, {"sort", "solveBy"}, {"sort", "solveBy,desc"}, {"sort", "raisedAt,asc"}};
        for (Object[] f : filters) {
            within3s("list, " + java.util.Arrays.toString(f).replaceAll("[0-9a-f-]{36}", "one handler"), () -> fetch(a, ALL, f));
        }
        within3s("search, word in 1000 rows", () -> fetch(a, ALL, "q", "chimneys")).andExpect(jsonPath("$.totalItems").value(1_000));
        within3s("search, word in none", () -> fetch(a, ALL, "q", "xylophone")).andExpect(jsonPath("$.totalItems").value(0));
        within3s("search, two letters", () -> fetch(a, ALL, "q", "wa"));
        within3s("search, a name that all 6000 have", () -> fetch(a, ALL, "q", "resident")).andExpect(jsonPath("$.totalItems").value(COMPLAINTS - 200));
        within3s("search, a flat label", () -> fetch(a, ALL, "q", "TM-1999"));
        within3s("search, a number", () -> fetch(a, ALL, "q", "C-49999")).andExpect(jsonPath("$.totalItems").value(1));
        within3s("search with filters, by Solve by", () -> fetch(a, ALL, "q", "water", "status", "OPEN", "category", "LIFT", "sort", "solveBy"));
        within3s("figures", () -> fetch(a, ALL + "/figures"));
        within3s("who can be assigned", () -> fetch(a, ALL + "/handlers")).andExpect(jsonPath("$.length()").value(50));
    }

    private UUID aHandler(UUID society) {
        return db.queryForObject("select m.id from society_member m join person p on p.id = m.person_id where m.society_id = ? and p.name = 'Handler 7'", UUID.class, society);
    }
}
