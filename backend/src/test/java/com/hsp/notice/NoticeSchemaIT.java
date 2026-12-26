package com.hsp.notice;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.hsp.common.security.Role;
import com.hsp.common.testsupport.AbstractIntegrationTest;
import com.hsp.common.testsupport.OwnerJdbc;
import com.hsp.common.testsupport.TestLogin;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * F-008 T-5: what the database itself refuses in V23, whatever the code does. Every shape is also tried with each of its values missing, because
 * a CHECK whose answer is NULL lets the row in.
 */
class NoticeSchemaIT extends AbstractIntegrationTest {

    private static final String EMOJI = "\uD83D\uDE00";

    @Autowired TestLogin login;
    final JdbcTemplate owner = OwnerJdbc.template();
    LoggedIn a;
    String me;

    @BeforeEach
    void person() {
        a = login.active(Set.of(Role.COMMITTEE_MEMBER));
        me = "'" + a.member().getId() + "'";
    }

    private UUID draft() {
        UUID id = UUID.randomUUID();
        owner.update("insert into notice (id, society_id, created_at, created_by, updated_at, updated_by, title, category, body, status, created_by_member_id, request_key, request_hash)"
                + " values (?, ?, now(), 'test', now(), 'test', 'Lift', 'GENERAL', 'Out of order', 'DRAFT', ?, ?, repeat('0', 64))", id, a.society().getId(), a.member().getId(), UUID.randomUUID());
        return id;
    }

    private String published() {
        return "status = 'PUBLISHED', published_at = now(), published_by_member_id = " + me;
    }

    private String withdrawn(String reason) {
        return "withdrawn_at = now(), withdrawn_by_member_id = " + me + ", withdraw_reason = " + reason;
    }

    private UUID publishedNotice() {
        UUID id = draft();
        accepted(published(), id);
        return id;
    }

    private void refused(String constraint, String set, UUID id) {
        assertThatThrownBy(() -> owner.update("update notice set " + set + " where id = ?", id)).as(set).isInstanceOf(DataAccessException.class).hasMessageContaining("\"" + constraint + "\"");
    }

    private void accepted(String set, UUID id) {
        assertThat(owner.update("update notice set " + set + " where id = ?", id)).as(set).isEqualTo(1);
    }

    @Test
    void valuesOutsideTheRules() {
        UUID id = draft();
        refused("ck_notice_title", "title = 'ab'", id);
        refused("ck_notice_title", "title = repeat('" + EMOJI + "', 2)", id);
        refused("ck_notice_title", "title = E'two\\nlines'", id);
        refused("ck_notice_title", "title = E'two\\rlines'", id);
        refused("ck_notice_body", "body = 'ab'", id);
        refused("ck_notice_body", "body = repeat('x', 5001)", id);
        refused("ck_notice_body", "body = E'two\\r\\nlines'", id);
        refused("ck_notice_category", "category = 'FOOD'", id);
        // "Expired" is never stored; an unknown status breaks more than one CHECK, and the database names the first by name
        refused("ck_notice_published", "status = 'EXPIRED', published_at = now(), published_by_member_id = " + me, id);
        refused("ck_notice_hash", "request_hash = 'x'", id);
        accepted("title = repeat('" + EMOJI + "', 120), body = repeat('" + EMOJI + "', 5000)", id);
        accepted("title = repeat('" + EMOJI + "', 3), body = E'a\\nb'", id);
        assertThatThrownBy(() -> owner.update("update notice set title = repeat('" + EMOJI + "', 121) where id = ?", id)).isInstanceOf(DataAccessException.class);
    }

    @Test
    void requiredColumns() {
        UUID id = draft();
        for (String column : List.of("title", "category", "body", "status", "urgent", "created_by_member_id", "request_key", "request_hash", "society_id")) {
            assertThatThrownBy(() -> owner.update("update notice set " + column + " = null where id = ?", id)).as(column).hasMessageContaining("null value in column \"" + column + "\"");
        }
    }

    @Test
    void aDraftHasNothingOfAPublishedNotice() {
        UUID id = draft();
        refused("ck_notice_urgent", "urgent = true", id);
        refused("ck_notice_pinned", "pinned_at = now()", id);
        refused("ck_notice_content_changed", "content_changed_at = now()", id);
        refused("ck_notice_published", "published_at = now()", id);
        refused("ck_notice_published", "published_by_member_id = " + me, id);
        refused("ck_notice_withdrawn", withdrawn("'Wrong date'"), id);
        refused("ck_notice_withdrawn", "withdraw_reason = 'Wrong date'", id);
        refused("ck_notice_changed_pair", "changed_at = now()", id);
        refused("ck_notice_changed_pair", "changed_by_member_id = " + me, id);
    }

    @Test
    void aPublishedNoticeHasAPublisherAndATimeAndIsNeverADraftAgain() {
        UUID id = draft();
        refused("ck_notice_published", "status = 'PUBLISHED'", id);
        refused("ck_notice_published", "status = 'PUBLISHED', published_at = now()", id);
        refused("ck_notice_published", "status = 'PUBLISHED', published_by_member_id = " + me, id);
        accepted(published() + ", urgent = true, pinned_at = now()", id);
        refused("ck_notice_published", "status = 'DRAFT', urgent = false, pinned_at = null", id);
        refused("ck_notice_content_changed", "content_changed_at = published_at - interval '1 second'", id);
        accepted("content_changed_at = published_at", id);
    }

    @Test
    void aWithdrawnNoticeHasAPersonATimeAndAReason() {
        UUID id = publishedNotice();
        refused("ck_notice_withdrawn", "status = 'WITHDRAWN'", id);
        refused("ck_notice_withdrawn", "status = 'WITHDRAWN', " + withdrawn("null"), id);
        refused("ck_notice_withdrawn", "status = 'WITHDRAWN', " + withdrawn("'four'"), id);
        refused("ck_notice_withdrawn", "status = 'WITHDRAWN', withdraw_reason = 'Wrong date', withdrawn_by_member_id = " + me, id);
        refused("ck_notice_withdrawn", "status = 'WITHDRAWN', withdrawn_at = now(), withdraw_reason = 'Wrong date'", id);
        refused("ck_notice_withdrawn", "withdraw_reason = 'Wrong date'", id);
        refused("ck_notice_pinned", "status = 'WITHDRAWN', pinned_at = now(), " + withdrawn("'Wrong date'"), id);
        accepted("status = 'WITHDRAWN', " + withdrawn("repeat('" + EMOJI + "', 5)"), id);
        refused("ck_notice_published", "published_at = null", id);
    }

    /** BR-6: only a draft is ever deleted. */
    @Test
    void onlyADraftIsDeleted() {
        refused("ck_notice_only_draft_deleted", "deleted_at = now(), deleted_by = 'x'", publishedNotice());
        UUID id = draft();
        refused("ck_notice_deleted_pair", "deleted_at = now()", id);
        refused("ck_notice_deleted_pair", "deleted_by = 'x'", id);
        accepted("deleted_at = now(), deleted_by = 'x'", id);
        assertThatThrownBy(() -> owner.update("update notice set " + published() + " where id = ?", id)).hasMessageContaining("ck_notice_only_draft_deleted");
    }

    @Test
    void oneNoticePerFormKeyAlsoAfterADraftWasDeleted() {
        UUID first = draft();
        accepted("deleted_at = now(), deleted_by = 'x'", first);
        refused("ux_notice_request", "request_key = (select request_key from notice where id = '" + first + "')", draft());
    }

    @Test
    void nobodyOfAnotherSocietyIsNamed() {
        String stranger = "'" + login.active(Set.of(Role.COMMITTEE_MEMBER)).member().getId() + "'";
        UUID id = publishedNotice();
        refused("fk_notice_created_by", "created_by_member_id = " + stranger, id);
        refused("fk_notice_changed_by", "changed_at = now(), changed_by_member_id = " + stranger, id);
        refused("fk_notice_published_by", "published_by_member_id = " + stranger, id);
        refused("fk_notice_withdrawn_by", "status = 'WITHDRAWN', withdrawn_at = now(), withdraw_reason = 'Wrong date', withdrawn_by_member_id = " + stranger, id);
    }

    /** V26, B-071. */
    @Test
    void theContentVersions() {
        UUID id = publishedNotice();
        refused("ck_notice_content_version", "content_version = 1", id);
        accepted("content_changed_at = published_at, content_version = 1", id);
        refused("ck_notice_content_version", "content_version = -1", id);
        refused("ck_notice_content_version", "content_changed_at = null", id);
        assertThatThrownBy(() -> owner.update("update notice set content_version = null where id = ?", id)).hasMessageContaining("null value in column \"content_version\"");
        owner.update("insert into notice_read (id, society_id, created_at, created_by, updated_at, updated_by, notice_id, member_id, first_read_at, last_read_at)"
                + " values (gen_random_uuid(), ?, now(), 'test', now(), 'test', ?, ?, now(), now())", a.society().getId(), id, a.member().getId());
        assertThatThrownBy(() -> owner.update("update notice_read set content_version = -1 where notice_id = ?", id)).hasMessageContaining("ck_notice_read_content_version");
        assertThatThrownBy(() -> owner.update("update notice_read set content_version = null where notice_id = ?", id)).hasMessageContaining("null value in column \"content_version\"");
    }

    @Test
    void aReadReceipt() {
        UUID notice = publishedNotice();
        String insert = "insert into notice_read (id, society_id, created_at, created_by, updated_at, updated_by, notice_id, member_id, first_read_at, last_read_at)"
                + " values (?, ?, now(), 'test', now(), 'test', ?, ?, now(), now())";
        UUID id = UUID.randomUUID();
        owner.update(insert, id, a.society().getId(), notice, a.member().getId());
        assertThatThrownBy(() -> owner.update(insert, UUID.randomUUID(), a.society().getId(), notice, a.member().getId())).hasMessageContaining("ux_notice_read_notice_member");
        LoggedIn b = login.active(Set.of(Role.COMMITTEE_MEMBER));
        assertThatThrownBy(() -> owner.update(insert, UUID.randomUUID(), a.society().getId(), notice, b.member().getId())).hasMessageContaining("fk_notice_read_member");
        assertThatThrownBy(() -> owner.update(insert, UUID.randomUUID(), b.society().getId(), notice, b.member().getId())).hasMessageContaining("fk_notice_read_notice");
        for (var wrong : List.of(List.of("ck_notice_read_times", "last_read_at = first_read_at - interval '1 second'"), List.of("ck_notice_read_not_soft_deleted", "deleted_at = now()"),
                List.of("ck_notice_read_not_soft_deleted", "deleted_by = 'x'"))) {
            assertThatThrownBy(() -> owner.update("update notice_read set " + wrong.get(1) + " where id = ?", id)).as(wrong.get(1)).hasMessageContaining(wrong.get(0));
        }
        for (String column : List.of("notice_id", "member_id", "first_read_at", "last_read_at")) {
            assertThatThrownBy(() -> owner.update("update notice_read set " + column + " = null where id = ?", id)).as(column).hasMessageContaining("null value in column \"" + column + "\"");
        }
    }
}
