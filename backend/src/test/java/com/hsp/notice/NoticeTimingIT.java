package com.hsp.notice;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.common.security.Role;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import com.hsp.notification.NotificationTestSupport;
import java.util.UUID;
import java.util.concurrent.Callable;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.ResultActions;

/**
 * F-008 N-1 (AC-4.9, 7.6, 8.9, 11.9, 12.10): 2,000 flats with an owner, a tenant and a family member each, 2,000 live notices of 5,000 characters, and
 * the 20 newest of them read by everybody. The figures are in the log and in the dev notes.
 */
class NoticeTimingIT extends NoticeApiSupport {

    private static final int FLATS = 2_000;
    private static final int NOTICES = 2_000;
    private static final int LIMIT = 3_000;

    @Autowired NotificationTestSupport nts;

    private static void say(String what, long ms) {
        System.out.println("NoticeTimingIT: 6000 readers, 2000 notices, " + what + " " + ms + " ms");
    }

    private static long since(long start) {
        return (System.nanoTime() - start) / 1_000_000;
    }

    private void within3s(String what, Callable<ResultActions> call) throws Exception {
        long t = System.nanoTime();
        call.call().andExpect(status().isOk());
        long ms = since(t);
        say(what, ms);
        assertThat(ms).as(what).isLessThanOrEqualTo(LIMIT);
    }

    /** One statement per table; the numbers of the flats, people and links come from the same row number. */
    private void residents(UUID society) {
        String audit = "created_at, created_by, updated_at, updated_by";
        String now = "now(), 'test', now(), 'test'";
        UUID wing = UUID.randomUUID();
        db.update("insert into wing (id, society_id, " + audit + ", code) values (?, ?, " + now + ", 'TM')", wing, society);
        db.update("insert into flat (id, society_id, " + audit + ", wing_id, number, floor, type, use, area, owner_lives_here) select gen_random_uuid(), ?, " + now
                + ", ?, i::text, i % 40, 'TWO_BHK', 'RESIDENTIAL', 850.00, true from generate_series(1, ?) i", society, wing, FLATS);
        db.update("insert into tenancy (id, society_id, " + audit + ", flat_id, moved_in_on) select gen_random_uuid(), ?, " + now + ", id, date '2020-01-01' from flat where society_id = ?",
                society, society);
        int k = 0;
        for (String relation : new String[] {"OWNER", "TENANT", "FAMILY"}) {
            boolean tenant = "TENANT".equals(relation);
            // 7_4xx to 7_6xx: the other tests load 6_1xx to 6_8xx, 7_1xx, 7_2xx and 9_1xx, and UniqueMobiles gives 8_xxx
            long mobile = 7_400_000_000L + 100_000_000L * k++;
            db.update("with p as (insert into person (id, " + audit + ", name, mobile, email) select gen_random_uuid(), " + now + ", ? || ' Person ' || i, '+91' || (? + i), 't' || (? + i) || '@example.in' from generate_series(1, ?) i"
                    + " returning id) insert into society_member (id, society_id, " + audit + ", person_id, roles, status, invited_at, roles_follow_links) select gen_random_uuid(), ?, " + now
                    + ", id, array[?]::varchar[], 'ACTIVE', now(), true from p", relation, mobile, mobile, FLATS, society, "FAMILY".equals(relation) ? "FAMILY_MEMBER" : relation);
            db.update("insert into flat_link (id, society_id, " + audit + ", flat_id, member_id, tenancy_id, relation, household, family_relation, moved_in_on) select gen_random_uuid(), ?, " + now
                    + ", f.id, m.id, " + (tenant ? "t.id" : "null") + ", ?, ?, ?, date '2020-01-01' from flat f join tenancy t on t.flat_id = f.id join person p on p.mobile = '+91' || (? + f.number::int)"
                    + " join society_member m on m.person_id = p.id and m.society_id = f.society_id where f.society_id = ?", society, relation, tenant ? "TENANT" : "OWNER",
                    "FAMILY".equals(relation) ? "SPOUSE" : null, mobile, society);
        }
        assertThat(db.queryForObject("select count(distinct member_id) from flat_link where society_id = ? and moved_out_on is null", Integer.class, society)).isEqualTo(3 * FLATS);
    }

    /** One every two hours: with one an hour the society would be at its limit of 20 in 24 hours (B-067) and the test could not publish. */
    private void notices(LoggedIn a) {
        UUID society = a.society().getId();
        assertThat(db.update("insert into notice (id, society_id, created_at, created_by, updated_at, updated_by, title, category, body, status, created_by_member_id, published_by_member_id,"
                + " published_at, content_changed_at, content_version, request_key, request_hash) select gen_random_uuid(), ?, now(), 'test', now(), 'test', 'Notice number ' || i,"
                + " (array['GENERAL','MEETINGS','WATER_ELECTRICITY'])[1 + i % 3], rpad('Number ' || i || ' ', 4999, md5(i::text) || ' water ') || '.', 'PUBLISHED', ?, ?,"
                + " now() - make_interval(hours => 2 * i), case when i <= 20 then now() - make_interval(hours => 2 * i) + interval '30 minutes' end, case when i <= 20 then 1 else 0 end, gen_random_uuid(), repeat('0', 64)"
                + " from generate_series(1, ?) i", society, a.member().getId(), a.member().getId(), NOTICES)).isEqualTo(NOTICES);
        assertThat(db.queryForObject("select min(char_length(body)) from notice where society_id = ?", Integer.class, society)).isEqualTo(5_000);
        int receipts = db.update("insert into notice_read (id, society_id, created_at, created_by, updated_at, updated_by, notice_id, member_id, first_read_at, last_read_at)"
                + " select gen_random_uuid(), n.society_id, now(), 'test', now(), 'test', n.id, l.member_id, n.published_at, n.published_at"
                + " from (select * from notice where society_id = ? order by published_at desc limit 20) n join flat_link l on l.society_id = n.society_id", society);
        assertThat(receipts).isEqualTo(20 * 3 * FLATS);
        // a running system does this by itself within minutes; when it happens in the middle of this load, the plan is made for 0 rows and the feed takes 4 s
        db.execute("analyze notice");
        db.execute("analyze notice_read");
    }

    @Test
    void sixThousandReaders() throws Exception {
        LoggedIn a = manager();
        UUID society = a.society().getId();
        residents(society);
        notices(a);
        LoggedIn reader = person(a, "Asha Rao", Role.OWNER);
        link(reader, db.queryForObject("select id from flat where society_id = ? and number = '1'", UUID.class, society), "OWNER", null);
        int readers = 3 * FLATS + 2;

        fetch(reader, API).andExpect(jsonPath("$.totalItems").value(NOTICES));
        within3s("feed, first page", () -> fetch(reader, API));
        within3s("feed, last page of 100", () -> fetch(reader, API, "size", "100", "page", "19"));
        within3s("feed, unread only", () -> fetch(reader, API, "unreadOnly", "true"));
        within3s("feed, search in the text", () -> fetch(reader, API, "q", "number 1999"));
        within3s("all notices, first page", () -> fetch(a, ALL));
        within3s("all notices, search in the text", () -> fetch(a, ALL, "q", "number 1999", "sort", "publishedAt,asc"));
        fetch(a, ALL).andExpect(jsonPath("$.items[0].read.read").value(3 * FLATS)).andExpect(jsonPath("$.items[0].read.readers").value(readers));

        String newest = read(fetch(reader, API), "$.items[0].id");
        within3s("one notice, first opening", () -> open(reader, newest));
        String reads = API + "/" + newest + "/reads";
        within3s("read receipts, line", () -> fetch(a, reads + "/summary"));
        within3s("read receipts, first page", () -> fetch(a, reads));
        within3s("read receipts, search and filter", () -> fetch(a, reads, "show", "READ_BEFORE_UPDATE", "q", "TM-1999"));
        fetch(a, reads + "/summary").andExpect(jsonPath("$.readers").value(readers)).andExpect(jsonPath("$.read").value(3 * FLATS + 1)).andExpect(jsonPath("$.readBeforeUpdate").value(3 * FLATS))
                .andExpect(jsonPath("$.flats").value(FLATS)).andExpect(jsonPath("$.flatsRead").value(FLATS));
        within3s("numbers before publishing", () -> fetch(a, API + "/audience"));

        String draft = draft(a, "title", "To everybody");
        within3s("publish", () -> publish(a, draft, 0, false));
        long t = System.nanoTime();
        nts.expandOnly(society);
        long inboxMs = since(t);
        say("Inbox items after the publish", inboxMs);
        assertThat(count("inbox_item", a)).as("every reader but the publisher").isEqualTo(readers - 1);
        assertThat(inboxMs).as("Inbox items within 1 minute (AC-12.10)").isLessThanOrEqualTo(60_000);

        // not a target of F-008 (F-010 AC-1.6: 15 minutes): the pushes, each batch with the question whether the notice is still live
        long s = System.nanoTime();
        while (since(s) < 15 * 60_000 && nts.sendOnly(society) > 0) {
            // the next round
        }
        say("all pushes gone", since(s));
        assertThat(db.queryForObject("select count(*) from delivery where society_id = ? and status = 'SENT'", Integer.class, society)).isEqualTo(readers - 1);
    }
}
