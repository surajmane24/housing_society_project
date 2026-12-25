package com.hsp.notice;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.common.security.Role;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import com.hsp.common.time.DateText;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** F-008 US-4 on the server, without the message (T-11). */
class NoticePublishIT extends NoticeApiSupport {

    /** AC-4.1, 4.10, 13.3. */
    @Test
    void aDraftIsPublished() throws Exception {
        LoggedIn a = manager();
        LoggedIn b = person(a, "Ravi Kale", Role.SOCIETY_ADMIN);
        String id = draft(a);
        publish(b, id, 0, false).andExpect(status().isOk()).andExpect(jsonPath("$.publishedAt").exists()).andExpect(jsonPath("$.updatedAt").doesNotExist())
                .andExpect(jsonPath("$.urgent").value(false)).andExpect(jsonPath("$.pinned").value(false)).andExpect(jsonPath("$.manage.state").value("PUBLISHED"))
                .andExpect(jsonPath("$.manage.publishedBy.name").value("Ravi Kale")).andExpect(jsonPath("$.manage.createdBy.name").value("Test Person"))
                .andExpect(jsonPath("$.manage.actions.publish").value(false)).andExpect(jsonPath("$.manage.actions.delete").value(false)).andExpect(jsonPath("$.manage.actions.pin").value(true))
                .andExpect(jsonPath("$.manage.actions.withdraw").value(true)).andExpect(jsonPath("$.manage.actions.change").value(true));
        assertThat(row(id)).containsEntry("status", "PUBLISHED").containsEntry("published_by_member_id", b.member().getId());
        assertThat(audit(a)).last().satisfies(r -> {
            assertThat(r).containsEntry("action", "NOTICE_PUBLISHED").containsEntry("actor", b.person().getId().toString());
            assertThat(((String) r.get("detail")).replace(" ", "")).contains("\"readers\":2", "\"urgent\":false").doesNotContain("Water", "Sunday");
        });
        refused(remove(a, id, 1), 409, "NOTICE_NOT_DRAFT");
        assertThat(row(id)).containsEntry("deleted_at", null);
    }

    /** AC-4.4: the status is looked at before the version, so the slower manager reads the right sentence. */
    @Test
    void itIsPublishedOnce() throws Exception {
        LoggedIn a = manager();
        String id = published(a);
        Object at = row(id).get("published_at");
        refused(publish(a, id, 0, true), 409, "NOTICE_ALREADY_PUBLISHED");
        refused(publish(a, id, 1, true), 409, "NOTICE_ALREADY_PUBLISHED");
        assertThat(row(id)).containsEntry("published_at", at).containsEntry("urgent", false);
        assertThat(actions(a)).containsExactly("NOTICE_CREATED", "NOTICE_PUBLISHED");
    }

    @Test
    void aDraftThatSomebodyChangedIsNotPublishedUnseen() throws Exception {
        LoggedIn a = manager();
        String id = draft(a);
        change(a, id, 0, "title", "Another title").andExpect(status().isOk());
        refused(publish(a, id, 0, false), 409, "CONCURRENT_MODIFICATION");
        invalid(postTo(a, API + "/" + id + "/publish", Map.of()), "version");
        assertThat(row(id)).containsEntry("status", "DRAFT");
    }

    /** AC-4.2: saved, published and pinned in one step, and only once. */
    @Test
    void theFormPublishesAtOnce() throws Exception {
        LoggedIn a = manager();
        String key = UUID.randomUUID().toString();
        Map<String, Object> form = form("publish", true, "urgent", true, "pinned", true);
        String id = read(create(a, key, form).andExpect(status().isCreated()).andExpect(jsonPath("$.manage.state").value("PUBLISHED")).andExpect(jsonPath("$.urgent").value(true))
                .andExpect(jsonPath("$.pinned").value(true)), "$.id");
        create(a, key, form).andExpect(status().isOk()).andExpect(jsonPath("$.id").value(id));
        refused(create(a, key, form("publish", true, "urgent", true)), 409, "NOTICE_ALREADY_SAVED");
        assertThat(count("notice", a)).isEqualTo(1);
        assertThat(actions(a)).containsExactlyInAnyOrder("NOTICE_CREATED", "NOTICE_PUBLISHED", "NOTICE_PINNED");
    }

    /** AC-4.3. */
    @Test
    void aDraftWhoseLastDayIsOverIsNotPublished() throws Exception {
        LoggedIn a = manager();
        String id = draft(a, "showUntil", today().toString());
        clock.setToday(today().plusDays(1));
        LoggedIn later = again(a);
        invalid(publish(later, id, 0, false), "showUntil");
        assertThat(row(id)).containsEntry("status", "DRAFT").containsEntry("version", 0L);
        invalid(create(later, form("publish", true, "showUntil", today().minusDays(1).toString())), "showUntil");
        assertThat(count("notice", a)).isEqualTo(1);
    }

    /** AC-4.6, Q25: the fourth within 24 hours is refused with the time of the next one; a withdrawn one counts. */
    @Test
    void threeUrgentNoticesInTwentyFourHours() throws Exception {
        LoggedIn a = manager();
        String first = published(a, "urgent", true);
        clock.advance(Duration.ofMinutes(1));
        published(a, "urgent", true);
        String third = published(a, "urgent", true);
        withdraw(a, third, 0, "Wrong date").andExpect(status().isOk());
        String id = draft(a);
        Instant next = ((java.sql.Timestamp) row(first).get("published_at")).toInstant().plus(Duration.ofHours(24));
        var answer = refused(publish(a, id, 0, true), 409, "NOTICE_URGENT_LIMIT").andExpect(jsonPath("$.retryAt").value(next.toString()));
        assertThat((String) read(answer, "$.detail")).contains(DateText.dateTime(next));
        refused(create(a, form("publish", true, "urgent", true)), 409, "NOTICE_URGENT_LIMIT");
        assertThat(count("notice", a)).as("the refused form left nothing").isEqualTo(4);
        assertThat(row(id)).containsEntry("status", "DRAFT").containsEntry("version", 0L);
        publish(a, id, 0, false).andExpect(status().isOk());
        published(manager(), "urgent", true); // another society has its own three
        clock.advance(Duration.between(clock.instant(), next).minusSeconds(30));
        String more = draft(again(a));
        refused(publish(again(a), more, 0, true), 409, "NOTICE_URGENT_LIMIT");
        clock.advance(Duration.ofSeconds(31));
        publish(again(a), more, 0, true).andExpect(status().isOk());
        refused(create(again(a), form("publish", true, "urgent", true)), 409, "NOTICE_URGENT_LIMIT");
    }

    /** AC-4.7: a change has no such field. */
    @Test
    void theMarkUrgentIsFixed() throws Exception {
        LoggedIn a = manager();
        String id = published(a);
        Map<String, Object> f = form("urgent", true, "pinned", true);
        f.put("version", 0);
        send(a, org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put(API + "/" + id).contentType("application/json").content(body(f)));
        assertThat(row(id)).containsEntry("urgent", false).containsEntry("pinned_at", null);
    }

    /** AC-4.8, 10.10: the role is read at each request. */
    @Test
    void whoLostTheRoleOrWasDeactivatedPublishesNothing() throws Exception {
        LoggedIn a = manager();
        String id = draft(a);
        LoggedIn b = person(a, "Ravi Kale", Role.COMMITTEE_MEMBER);
        db.update("update society_member set roles = '{TREASURER}' where id = ?", b.member().getId());
        refused(publish(b, id, 0, false), 403, "FORBIDDEN");
        LoggedIn c = person(a, "Asha Rao", Role.COMMITTEE_MEMBER);
        db.update("update society_member set status = 'DEACTIVATED' where id = ?", c.member().getId());
        assertThat(publish(c, id, 0, false).andReturn().getResponse().getStatus()).isIn(401, 403);
        assertThat(row(id)).containsEntry("status", "DRAFT");
    }

    /** AC-2.8, 10.2, 10.7: the four actions for every other role, without a login and from another society. */
    @Test
    void onlyManagersOfTheSocietyUseTheActions() throws Exception {
        LoggedIn a = manager();
        String id = draft(a);
        Map<String, Object> body = Map.of("version", 0, "reason", "Wrong date");
        for (String action : List.of("publish", "pin", "unpin", "withdraw")) {
            String path = API + "/" + id + "/" + action;
            for (Role role : List.of(Role.TREASURER, Role.OWNER, Role.TENANT, Role.FAMILY_MEMBER)) {
                refused(postTo(person(a, "Asha Rao", role), path, body), 403, "FORBIDDEN");
            }
            postTo(null, path, body).andExpect(status().isUnauthorized());
            refused(postTo(manager(), path, body), 404, "NOT_FOUND");
        }
        assertThat(row(id)).containsEntry("version", 0L).containsEntry("status", "DRAFT");
    }
}
