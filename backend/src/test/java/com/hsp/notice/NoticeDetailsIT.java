package com.hsp.notice;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.common.security.Role;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import com.hsp.common.time.BusinessTime;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** F-008 US-9, US-10 and the receipt of US-11 on the server: one notice (N2), and the numbers before publishing (N10). */
class NoticeDetailsIT extends NoticeApiSupport {

    private void timeInIndia(LocalDate day, String time) {
        clock.advance(Duration.between(clock.instant(), day.atTime(LocalTime.parse(time)).atZone(BusinessTime.ASIA_KOLKATA).toInstant()));
    }

    /** AC-9.1, 9.3, 10.5, 11.6: a reader gets no status, last day, name or count; also not the Treasurer. */
    @Test
    void whatAReaderGets() throws Exception {
        LoggedIn a = manager();
        String id = published(a, "text", "<b>one</b>\n**two**", "showUntil", today().toString());
        for (LoggedIn who : List.of(owner(a, "Asha Rao"), person(a, "Ravi Kale", Role.TREASURER))) {
            Map<String, Object> notice = read(open(who, id).andExpect(status().isOk()), "$");
            notice.values().removeIf(java.util.Objects::isNull);
            assertThat(notice).containsOnlyKeys("id", "title", "category", "text", "publishedAt", "urgent", "pinned", "files").containsEntry("text", "<b>one</b>\n**two**");
        }
        change(a, id, 0, "text", "Other text").andExpect(status().isOk());
        String answer = open(owner(a, "Meera Joshi"), id).andExpect(jsonPath("$.updatedAt").exists()).andReturn().getResponse().getContentAsString();
        assertThat(answer).doesNotContain("Test Person", a.member().getId().toString(), "PUBLISHED", "showUntil", "version");
    }

    /** AC-7.3, 10.6. */
    @Test
    void aManagerOpensEveryStatus() throws Exception {
        LoggedIn a = manager();
        String draft = draft(a);
        open(a, draft).andExpect(status().isOk()).andExpect(jsonPath("$.manage.state").value("DRAFT"));
        String withdrawn = published(a);
        withdraw(a, withdrawn, 0, "Wrong date").andExpect(status().isOk());
        open(a, withdrawn).andExpect(jsonPath("$.manage.state").value("WITHDRAWN")).andExpect(jsonPath("$.manage.withdrawReason").value("Wrong date"))
                .andExpect(jsonPath("$.manage.publishedBy.name").value("Test Person"));
        String expired = published(a, "showUntil", today().toString());
        clock.setToday(today().plusDays(1));
        open(again(a), expired).andExpect(jsonPath("$.manage.state").value("EXPIRED"));
        // AC-11.7: only a live notice gets a receipt
        assertThat(count("notice_read", a)).isZero();
        String live = published(again(a));
        open(again(a), live).andExpect(jsonPath("$.manage.state").value("PUBLISHED"));
        assertThat(receipts(live)).as("R-10").singleElement().satisfies(r -> assertThat(r).containsEntry("member_id", a.member().getId()));
    }

    /** AC-10.5. */
    @Test
    void nobodyElseFindsWhatIsNotLive() throws Exception {
        LoggedIn a = manager();
        String draft = draft(a);
        String withdrawn = published(a);
        String expired = published(a, "showUntil", today().toString());
        LoggedIn tenant = person(a, "Asha Rao", Role.TENANT);
        link(tenant, flat(a), "TENANT", null);
        LoggedIn family = person(a, "Meera Joshi", Role.FAMILY_MEMBER);
        link(family, flat(a), "FAMILY", null);
        List<LoggedIn> people = List.of(owner(a, "Asha Rao"), tenant, family, person(a, "Ravi Kale", Role.TREASURER));
        for (LoggedIn who : people) {
            open(who, withdrawn).andExpect(status().isOk());
        }
        withdraw(a, withdrawn, 0, "Wrong date").andExpect(status().isOk());
        clock.setToday(today().plusDays(1));
        for (LoggedIn who : people) {
            LoggedIn now = again(who);
            for (String id : List.of(draft, withdrawn, expired, UUID.randomUUID().toString())) {
                refused(open(now, id), 404, "NOT_FOUND");
            }
        }
        assertThat(receipts(withdrawn)).as("AC-11.7: they stay").hasSize(4);
        assertThat(receipts(expired)).isEmpty();
    }

    /** AC-5.5: the same person, one request before and one after midnight in India. */
    @Test
    void theLastDayEndsAtMidnightInIndia() throws Exception {
        LoggedIn a = manager();
        LoggedIn o = owner(a, "Asha Rao");
        LocalDate last = today().plusDays(1);
        String id = published(a, "showUntil", last.toString());
        timeInIndia(last, "23:58:00");
        LoggedIn late = again(o);
        open(late, id).andExpect(status().isOk());
        assertThat(titles(late, API)).hasSize(1);
        timeInIndia(last, "23:59:50");
        open(late, id).andExpect(status().isOk());
        timeInIndia(last.plusDays(1), "00:00:00");
        refused(open(late, id), 404, "NOT_FOUND");
        assertThat(titles(late, API)).isEmpty();
    }

    /** AC-9.4, 11.3: the first time is kept; the last one moves once after a content change; a repeat writes nothing. */
    @Test
    void openingIsTheReadReceipt() throws Exception {
        LoggedIn a = manager();
        LoggedIn o = owner(a, "Asha Rao");
        String id = published(a);
        open(o, id).andExpect(status().isOk());
        Map<String, Object> first = receipts(id).getFirst();
        assertThat(first).containsEntry("member_id", o.member().getId()).containsEntry("last_read_at", first.get("first_read_at")).containsEntry("version", 0L);
        clock.advance(Duration.ofMinutes(1));
        open(o, id).andExpect(status().isOk());
        assertThat(receipts(id)).containsExactly(first);
        change(a, id, 0, "category", "NEWS").andExpect(status().isOk());
        open(o, id).andExpect(status().isOk());
        assertThat(receipts(id)).as("no content change").containsExactly(first);
        clock.advance(Duration.ofMinutes(1));
        change(a, id, 1, "text", "Other text", "category", "NEWS").andExpect(status().isOk());
        clock.advance(Duration.ofMinutes(1));
        open(o, id).andExpect(status().isOk());
        Map<String, Object> again = receipts(id).getFirst();
        assertThat(again).containsEntry("first_read_at", first.get("first_read_at")).containsEntry("version", 1L);
        assertThat((Timestamp) again.get("last_read_at")).isAfter((Timestamp) row(id).get("content_changed_at"));
        open(o, id).andExpect(status().isOk());
        assertThat(receipts(id)).containsExactly(again);
        assertThat(actions(a)).as("AC-13.3: no audit row for an opening").containsExactly("NOTICE_CREATED", "NOTICE_PUBLISHED", "NOTICE_CHANGED", "NOTICE_CHANGED");
    }

    /** AC-11.8, ten rounds; also the first opening after a change. */
    @Test
    void twoDevicesMakeOneReceipt() throws Exception {
        LoggedIn a = manager();
        LoggedIn o = owner(a, "Asha Rao");
        for (int round = 1; round <= 10; round++) {
            String id = published(a);
            Instant before = clock.instant();
            assertThat(both(() -> open(o, id).andReturn().getResponse().getStatus(), () -> open(o, id).andReturn().getResponse().getStatus())).containsOnly(200);
            assertThat(receipts(id)).as("round %d", round).singleElement()
                    .satisfies(r -> assertThat(((Timestamp) r.get("first_read_at")).toInstant()).isBetween(before.minusMillis(1), clock.instant()));
            change(a, id, 0, "text", "Other text").andExpect(status().isOk());
            assertThat(both(() -> open(o, id).andReturn().getResponse().getStatus(), () -> open(o, id).andReturn().getResponse().getStatus())).containsOnly(200);
            assertThat(receipts(id)).as("round %d", round).singleElement().satisfies(r -> assertThat(r).containsEntry("version", 1L));
        }
    }

    /** AC-10.10. */
    @Test
    void aManagerWhoLosesTheRoleIsAResidentOrNothing() throws Exception {
        LoggedIn a = manager();
        String draft = draft(a);
        String live = published(a);
        LoggedIn b = person(a, "Ravi Kale", Role.COMMITTEE_MEMBER, Role.OWNER);
        open(b, draft).andExpect(status().isOk());
        db.update("update society_member set roles = '{OWNER}' where id = ?", b.member().getId());
        refused(open(b, live), 403, "NOTICES_NOT_LINKED");
        link(b, flat(a), "OWNER", null);
        open(b, live).andExpect(status().isOk()).andExpect(jsonPath("$.manage").doesNotExist());
        refused(open(b, draft), 404, "NOT_FOUND");
        refused(fetch(b, ALL), 403, "FORBIDDEN");
    }

    /** N10: AC-4.1, 4.6, R-7. */
    @Test
    void theNumbersBeforePublishing() throws Exception {
        LoggedIn a = manager();
        String path = API + "/audience";
        fetch(a, path).andExpect(status().isOk()).andExpect(jsonPath("$.recipients").value(0)).andExpect(jsonPath("$.urgentLeft").value(3)).andExpect(jsonPath("$.urgentNextAt").doesNotExist());
        LoggedIn o = owner(a, "Asha Rao");
        link(o, flat(a), "OWNER", null);
        person(a, "Not Linked", Role.OWNER);
        LoggedIn treasurer = person(a, "Ravi Kale", Role.TREASURER);
        String first = published(a, "urgent", true);
        published(a, "urgent", true);
        fetch(a, path).andExpect(jsonPath("$.recipients").value(2)).andExpect(jsonPath("$.urgentLeft").value(1));
        published(a, "urgent", true);
        Instant next = ((Timestamp) row(first).get("published_at")).toInstant().plus(Duration.ofHours(24));
        fetch(a, path).andExpect(jsonPath("$.urgentLeft").value(0)).andExpect(jsonPath("$.urgentNextAt").value(next.toString()));
        for (LoggedIn who : List.of(o, treasurer)) {
            refused(fetch(who, path), 403, "FORBIDDEN");
        }
        fetch(null, path).andExpect(status().isUnauthorized());
    }
}
