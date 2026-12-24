package com.hsp.notice;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.common.security.Role;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;

/** F-008 US-2 on the server: save, change and delete a draft; who may; what the audit says. */
class NoticeDraftIT extends NoticeApiSupport {

    private static final String EMOJI = "\uD83D\uDE00";

    /** AC-2.2, 13.3. */
    @Test
    void aDraftIsSavedWithItsAuthorAndAnAuditRow() throws Exception {
        LoggedIn a = manager();
        String id = read(create(a, form("showUntil", today().plusDays(3).toString())).andExpect(status().isCreated())
                .andExpect(jsonPath("$.title").value("Water supply off")).andExpect(jsonPath("$.category").value("WATER_ELECTRICITY"))
                .andExpect(jsonPath("$.text").value("No water on Sunday\nfrom 10 to 12.")).andExpect(jsonPath("$.publishedAt").doesNotExist()).andExpect(jsonPath("$.updatedAt").doesNotExist())
                .andExpect(jsonPath("$.urgent").value(false)).andExpect(jsonPath("$.pinned").value(false)).andExpect(jsonPath("$.files").isEmpty())
                .andExpect(jsonPath("$.manage.state").value("DRAFT")).andExpect(jsonPath("$.manage.version").value(0)).andExpect(jsonPath("$.manage.showUntil").value(today().plusDays(3).toString()))
                .andExpect(jsonPath("$.manage.createdBy.memberId").value(a.member().getId().toString())).andExpect(jsonPath("$.manage.createdBy.name").value("Test Person"))
                .andExpect(jsonPath("$.manage.createdAt").exists()).andExpect(jsonPath("$.manage.publishedBy").doesNotExist())
                .andExpect(jsonPath("$.manage.actions.change").value(true)).andExpect(jsonPath("$.manage.actions.publish").value(true)).andExpect(jsonPath("$.manage.actions.delete").value(true))
                .andExpect(jsonPath("$.manage.actions.pin").value(false)).andExpect(jsonPath("$.manage.actions.unpin").value(false)).andExpect(jsonPath("$.manage.actions.withdraw").value(false))
                .andExpect(jsonPath("$.manage.actions.addFiles").value(true)).andExpect(jsonPath("$.manage.actions.removeFiles").value(false)), "$.id");
        assertThat(row(id)).containsEntry("status", "DRAFT").containsEntry("created_by_member_id", a.member().getId());
        assertThat(audit(a)).singleElement().satisfies(r -> {
            assertThat(r).containsEntry("action", "NOTICE_CREATED").containsEntry("target_type", "NOTICE").containsEntry("target_id", id).containsEntry("actor", a.person().getId().toString());
            assertThat((String) r.get("detail")).contains("WATER_ELECTRICITY", "\"files\"").doesNotContain("Water supply", "Sunday");
        });
    }

    /** AC-2.3: every wrong field in one answer, and nothing is saved. */
    @Test
    void allFieldErrorsAtOnce() throws Exception {
        LoggedIn a = manager();
        invalid(create(a, form("title", "ab", "category", "FOOD", "text", "a\tb", "showUntil", today().minusDays(1).toString())), "title", "category", "text", "showUntil");
        invalid(create(a, form("title", null, "category", null, "text", null)), "title", "category", "text");
        invalid(create(a, form("title", "x".repeat(121), "text", "x".repeat(5001), "showUntil", today().plusDays(366).toString())), "title", "text", "showUntil");
        invalid(create(a, form("title", "\u00a0\u3000ab\u202f", "text", "\u2007\n\u0085")), "title", "text"); // B-057: every kind of space
        invalid(create(a, form("title", "two\nlines", "text", "hidden\u202etext")), "title", "text");
        invalid(create(a, "", form()), "idempotencyKey");
        invalid(create(a, "x", form()), "idempotencyKey");
        assertThat(count("notice", a)).isZero();
        String id = draft(a);
        invalid(change(a, id, 0, "title", "ab", "category", "FOOD", "text", "", "showUntil", today().minusDays(1).toString()), "title", "category", "text", "showUntil");
        assertThat(row(id)).containsEntry("version", 0L).containsEntry("title", "Water supply off");
    }

    /** AC-2.3 at the limits, also in the database: 120 and 5,000 characters that are 2 UTF-16 units each. */
    @Test
    void theLongestTextIsSaved() throws Exception {
        LoggedIn a = manager();
        String id = draft(a, "title", EMOJI.repeat(120), "text", EMOJI.repeat(5000), "showUntil", today().plusDays(365).toString());
        assertThat(row(id)).containsEntry("title", EMOJI.repeat(120)).containsEntry("body", EMOJI.repeat(5000));
    }

    /** AC-2.4: plain text, stored and returned as typed. */
    @Test
    void nothingInTheTextIsInterpreted() throws Exception {
        LoggedIn a = manager();
        String text = "<script>alert(1)</script>\n<img src=x onerror=alert(1)> **bold** [pay here](http://example.test)\n\n=1+1 {title} ${x} %s \\n";
        for (String title : List.of("<script>alert(1)</script>", "=1+1", "**bold**", "@everybody", "'; drop table notice; --")) {
            String id = read(create(a, form("title", title, "text", text)).andExpect(status().isCreated()).andExpect(jsonPath("$.title").value(title)).andExpect(jsonPath("$.text").value(text)), "$.id");
            assertThat(row(id)).containsEntry("title", title).containsEntry("body", text);
        }
    }

    /** R-11, AC-2.3: only the ends and the kind of line break. */
    @Test
    void theEndsAreCleanedAndLineBreaksAreOneCharacter() throws Exception {
        LoggedIn a = manager();
        String id = draft(a, "title", "\u00a0 Lift  repair\u3000", "text", "\r\n one\r\ntwo\rthree \u00a0\n");
        assertThat(row(id)).containsEntry("title", "Lift  repair").containsEntry("body", "one\ntwo\nthree");
    }

    /** AC-2.7. */
    @Test
    void theSameFormTwiceIsOneDraft() throws Exception {
        LoggedIn a = manager();
        String key = UUID.randomUUID().toString();
        String id = read(create(a, key, form()).andExpect(status().isCreated()), "$.id");
        create(a, key, form()).andExpect(status().isOk()).andExpect(jsonPath("$.id").value(id));
        create(a, key, form("title", " Water supply off ")).andExpect(status().isOk()).andExpect(jsonPath("$.id").value(id));
        assertThat(count("notice", a)).isEqualTo(1);
        assertThat(audit(a)).hasSize(1);
        refused(create(a, key, form("title", "Another title")), 409, "NOTICE_ALREADY_SAVED").andExpect(jsonPath("$.noticeId").value(id));
        refused(create(person(a, "Ravi Kale", Role.SOCIETY_ADMIN), key, form()), 409, "NOTICE_ALREADY_SAVED");
        // another society with the same key is another form
        create(manager(), key, form()).andExpect(status().isCreated());
        assertThat(count("notice", a)).isEqualTo(1);
    }

    /** AC-2.5, 6.7. */
    @Test
    void everyManagerChangesItAndTheFirstSaveWins() throws Exception {
        LoggedIn a = manager();
        LoggedIn b = person(a, "Ravi Kale", Role.SOCIETY_ADMIN);
        String id = draft(a);
        change(b, id, 0, "title", "Water supply off on Monday", "category", "NEWS", "showUntil", today().toString()).andExpect(status().isOk()).andExpect(jsonPath("$.manage.version").value(1))
                .andExpect(jsonPath("$.manage.changedBy.name").value("Ravi Kale")).andExpect(jsonPath("$.manage.changedAt").exists()).andExpect(jsonPath("$.manage.createdBy.name").value("Test Person"))
                .andExpect(jsonPath("$.updatedAt").doesNotExist()); // "Updated" is only for a published notice
        refused(change(a, id, 0, "text", "Lost text"), 409, "CONCURRENT_MODIFICATION");
        assertThat(row(id)).containsEntry("title", "Water supply off on Monday").containsEntry("body", "No water on Sunday\nfrom 10 to 12.").containsEntry("version", 1L);
        assertThat(audit(a)).hasSize(2).last().satisfies(r -> {
            assertThat(r).containsEntry("action", "NOTICE_CHANGED").containsEntry("actor", b.person().getId().toString());
            assertThat((String) r.get("detail")).contains("title", "category", "showUntil", "filesAdded", "filesRemoved").doesNotContain("\"text\"", "Monday");
        });
        invalid(send(a, org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put(API + "/" + id).contentType(MediaType.APPLICATION_JSON).content("{\"title\":\"abc\"}")), "version");
    }

    /** R-9: a draft whose last day is over can still be corrected without touching the day. */
    @Test
    void anOldLastDayThatNobodyTouchesIsNoError() throws Exception {
        LoggedIn a = manager();
        String day = today().toString();
        String id = draft(a, "showUntil", day);
        clock.setToday(today().plusDays(2));
        LoggedIn later = again(a);
        change(later, id, 0, "title", "Corrected title", "showUntil", day).andExpect(status().isOk());
        invalid(change(later, id, 1, "showUntil", today().minusDays(1).toString()), "showUntil");
        change(later, id, 1).andExpect(status().isOk()).andExpect(jsonPath("$.manage.showUntil").doesNotExist());
    }

    /** AC-2.6 without files. */
    @Test
    void aDraftIsDeleted() throws Exception {
        LoggedIn a = manager();
        String id = draft(a);
        refused(remove(a, id, 7), 409, "CONCURRENT_MODIFICATION");
        remove(a, id, 0).andExpect(status().isNoContent());
        assertThat(row(id).get("deleted_at")).isNotNull();
        assertThat(titles(a, ALL)).isEmpty();
        refused(remove(a, id, 0), 404, "NOT_FOUND");
        refused(change(a, id, 0), 404, "NOT_FOUND");
        assertThat(actions(a)).containsExactly("NOTICE_CREATED", "NOTICE_DRAFT_DELETED");
    }

    /** AC-13.5, 13.6: the list is counted before anything else, whatever is in it. */
    @Test
    void aListOfFilesIsRefusedByItsSizeAlone() throws Exception {
        LoggedIn a = manager();
        invalid(create(a, form("title", "ab", "fileIds", Collections.nCopies(6, UUID.randomUUID().toString()))), "fileIds");
        create(a, form("fileIds", null)).andExpect(status().isCreated());
        invalid(change(a, draft(a), 0, "title", "ab", "fileIds", Collections.nCopies(6, UUID.randomUUID().toString())), "fileIds");
        invalid(create(a, form("fileIds", Collections.nCopies(2, UUID.randomUUID().toString()))), "fileIds"); // twice the same
        invalid(create(a, form("fileIds", Collections.singletonList(null))), "fileIds");
    }

    /** AC-13.5: 64 KB. A body of 5,000 emoji as escapes is let in, a larger one is not read. */
    @Test
    void aBodyThatIsTooLargeIsNotRead() throws Exception {
        LoggedIn a = manager();
        String escapes = "{\"title\":\"Lift\",\"category\":\"NEWS\",\"text\":\"" + "\\ud83d\\ude00".repeat(5000) + "\"}";
        assertThat(escapes.length()).isLessThan(64 * 1024);
        send(a, post(API).header("Idempotency-Key", UUID.randomUUID().toString()).contentType(MediaType.APPLICATION_JSON).content(escapes)).andExpect(status().isCreated());
        send(a, post(API).header("Idempotency-Key", UUID.randomUUID().toString()).contentType(MediaType.APPLICATION_JSON).content(body(form("text", "x".repeat(66_000))))).andExpect(status().is(413));
    }

    /** AC-2.8, 7.5, 10.2: every endpoint of the committee, for each other role and without a login. */
    @Test
    void onlyManagersWrite() throws Exception {
        LoggedIn a = manager();
        String id = draft(a);
        for (Role role : List.of(Role.TREASURER, Role.OWNER, Role.TENANT, Role.FAMILY_MEMBER)) {
            LoggedIn other = person(a, "Asha Rao", role);
            refused(create(other, form()), 403, "FORBIDDEN");
            refused(change(other, id, 0), 403, "FORBIDDEN");
            refused(remove(other, id, 0), 403, "FORBIDDEN");
            refused(fetch(other, ALL), 403, "FORBIDDEN");
        }
        create(null, form()).andExpect(status().isUnauthorized());
        change(null, id, 0).andExpect(status().isUnauthorized());
        remove(null, id, 0).andExpect(status().isUnauthorized());
        fetch(null, ALL).andExpect(status().isUnauthorized());
        for (Role role : List.of(Role.SOCIETY_ADMIN, Role.COMMITTEE_MEMBER)) {
            create(person(a, "Asha Rao", role), form()).andExpect(status().isCreated());
        }
        assertThat(row(id)).containsEntry("version", 0L);
        assertThat(count("notice", a)).isEqualTo(3);
    }

    /** AC-10.7. */
    @Test
    void anotherSocietyHasNoSuchNotice() throws Exception {
        String id = draft(manager());
        LoggedIn b = manager();
        refused(change(b, id, 0), 404, "NOT_FOUND");
        refused(remove(b, id, 0), 404, "NOT_FOUND");
        assertThat(row(id)).containsEntry("version", 0L).containsEntry("deleted_at", null);
    }

    /** What the server decides is not taken from the request. */
    @Test
    void theRequestCannotSetWhatTheServerDecides() throws Exception {
        LoggedIn a = manager();
        LoggedIn b = manager();
        Map<String, Object> f = form("status", "PUBLISHED", "createdByMemberId", b.member().getId().toString(), "societyId", b.society().getId().toString(), "pinnedAt", "2026-01-01T00:00:00Z",
                "publishedAt", "2026-01-01T00:00:00Z", "urgent", true, "pinned", true);
        var answer = create(a, f).andReturn().getResponse();
        if (answer.getStatus() == 201) { // unknown names are ignored; urgent and pinned count only with publish
            assertThat(db.queryForMap("select status, urgent, pinned_at, published_at, created_by_member_id from notice where society_id = ?", a.society().getId()))
                    .containsEntry("status", "DRAFT").containsEntry("urgent", false).containsEntry("pinned_at", null).containsEntry("published_at", null)
                    .containsEntry("created_by_member_id", a.member().getId());
        } else {
            assertThat(answer.getStatus()).isEqualTo(400);
        }
        assertThat(count("notice", b)).isZero();
    }
}
