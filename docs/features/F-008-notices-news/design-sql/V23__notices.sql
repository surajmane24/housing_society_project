-- F-008 (design 4). Two society tables (notice, notice_read) with row-level security, policy and grants here and two lines in
-- RlsInventoryIT.EXPECTED. A notice belongs to the society, never to a flat (BR-1, BR-4). Its files are rows of stored_file (V21) with
-- owner_type 'NOTICE' and owner_id = notice.id; the notice holds no file column. "Expired" is not stored: a notice is live while
-- status = 'PUBLISHED' and (show_until IS NULL or show_until >= today in Asia/Kolkata), worked out at every request (BR-10).
--
-- Every CHECK that looks at a column that may be NULL says IS NOT NULL in words: a CHECK whose answer is NULL lets the row in
-- (found in both F-007 migrations).

CREATE TABLE notice (
    id                      uuid            PRIMARY KEY,
    society_id              uuid            NOT NULL CHECK (society_id <> '00000000-0000-0000-0000-000000000000')
                                            REFERENCES society (id),
    created_at              timestamptz     NOT NULL,
    created_by              varchar(64)     NOT NULL,
    updated_at              timestamptz     NOT NULL,
    updated_by              varchar(64)     NOT NULL,
    -- only a draft can be deleted (BR-6); a deleted draft stays as a row, its files are removed and purged (AC-2.6)
    deleted_at              timestamptz     NULL,
    deleted_by              varchar(64)     NULL,
    version                 bigint          NOT NULL DEFAULT 0,
    -- 3 to 120 characters, one line (BR-8); char_length counts characters, so an emoji is one
    title                   varchar(120)    NOT NULL,
    category                varchar(30)     NOT NULL,
    -- 3 to 5,000 characters, line breaks as U+000A only (BR-8); plain text, never read as HTML or Markdown
    body                    text            NOT NULL,
    status                  varchar(20)     NOT NULL,
    -- fixed at publishing (AC-4.7)
    urgent                  boolean         NOT NULL DEFAULT false,
    -- "Show until": the last day the notice is live, in Asia/Kolkata (BR-10)
    show_until              date            NULL,
    -- pinned while not NULL; the newest pin comes first (AC-5.1)
    pinned_at               timestamptz     NULL,
    created_by_member_id    uuid            NOT NULL,
    -- the last save of title, category, text, files or "Show until" by a manager (not a pin)
    changed_by_member_id    uuid            NULL,
    changed_at              timestamptz     NULL,
    -- the last change of title, text or files after publishing: "Updated <date time>" (AC-6.2)
    content_changed_at      timestamptz     NULL,
    published_by_member_id  uuid            NULL,
    published_at            timestamptz     NULL,
    withdrawn_by_member_id  uuid            NULL,
    withdrawn_at            timestamptz     NULL,
    withdraw_reason         varchar(200)    NULL,
    -- "the same form sent twice is saved once" (AC-2.7)
    request_key             uuid            NOT NULL,
    request_hash            varchar(64)     NOT NULL,
    CONSTRAINT fk_notice_created_by FOREIGN KEY (created_by_member_id, society_id) REFERENCES society_member (id, society_id),
    CONSTRAINT fk_notice_changed_by FOREIGN KEY (changed_by_member_id, society_id) REFERENCES society_member (id, society_id),
    CONSTRAINT fk_notice_published_by FOREIGN KEY (published_by_member_id, society_id) REFERENCES society_member (id, society_id),
    CONSTRAINT fk_notice_withdrawn_by FOREIGN KEY (withdrawn_by_member_id, society_id) REFERENCES society_member (id, society_id),
    CONSTRAINT ck_notice_deleted_pair CHECK ((deleted_at IS NULL) = (deleted_by IS NULL)),
    CONSTRAINT ck_notice_only_draft_deleted CHECK (deleted_at IS NULL OR status = 'DRAFT'),
    CONSTRAINT ck_notice_title CHECK (char_length(title) BETWEEN 3 AND 120 AND title !~ '[\n\r]'),
    -- BR-7: the fixed list of 9
    CONSTRAINT ck_notice_category CHECK (category IN ('GENERAL', 'MAINTENANCE_REPAIRS', 'WATER_ELECTRICITY', 'SECURITY_SAFETY', 'MEETINGS',
        'EVENTS_FESTIVALS', 'RULES_REMINDERS', 'NEWS', 'OTHER')),
    CONSTRAINT ck_notice_body CHECK (char_length(body) BETWEEN 3 AND 5000 AND body !~ '\r'),
    CONSTRAINT ck_notice_status CHECK (status IN ('DRAFT', 'PUBLISHED', 'WITHDRAWN')),
    CONSTRAINT ck_notice_changed_pair CHECK ((changed_by_member_id IS NULL) = (changed_at IS NULL)),
    -- published by somebody, at a time, exactly when the notice is not a draft (BR-6: never a draft again)
    CONSTRAINT ck_notice_published CHECK (
        (status = 'DRAFT' AND published_by_member_id IS NULL AND published_at IS NULL)
        OR (status IN ('PUBLISHED', 'WITHDRAWN') AND published_by_member_id IS NOT NULL AND published_at IS NOT NULL)),
    CONSTRAINT ck_notice_withdrawn CHECK (
        (status <> 'WITHDRAWN' AND withdrawn_by_member_id IS NULL AND withdrawn_at IS NULL AND withdraw_reason IS NULL)
        OR (status = 'WITHDRAWN' AND withdrawn_by_member_id IS NOT NULL AND withdrawn_at IS NOT NULL
            AND withdraw_reason IS NOT NULL AND char_length(withdraw_reason) BETWEEN 5 AND 200)),
    -- a draft is never Urgent, never pinned and has no "Updated" time; a withdrawn notice is never pinned (AC-5.8)
    CONSTRAINT ck_notice_urgent CHECK (NOT urgent OR status <> 'DRAFT'),
    CONSTRAINT ck_notice_pinned CHECK (pinned_at IS NULL OR status = 'PUBLISHED'),
    CONSTRAINT ck_notice_content_changed CHECK (content_changed_at IS NULL OR (published_at IS NOT NULL AND content_changed_at >= published_at)),
    CONSTRAINT ck_notice_hash CHECK (request_hash ~ '^[0-9a-f]{64}$'),
    CONSTRAINT uq_notice_id_society UNIQUE (id, society_id)
);
-- AC-2.7: second guard behind the notice lock. Not partial: the key of a deleted draft is not free again.
CREATE UNIQUE INDEX ux_notice_request ON notice (society_id, request_key);
-- the feed (newest published first) and the count of pinned notices
CREATE INDEX ix_notice_feed ON notice (society_id, published_at DESC, id) WHERE status = 'PUBLISHED' AND deleted_at IS NULL;
-- "at most 3 Urgent notices in 24 hours" (AC-4.6); a withdrawn Urgent notice counts, its push went out
CREATE INDEX ix_notice_urgent ON notice (society_id, published_at) WHERE urgent;

-- One row per notice and person: the read receipt (BR-14). Made when a reader opens the details of a live notice; never deleted by HSP
-- (BR-19). No device, no place, no address (requirements 5.3).
CREATE TABLE notice_read (
    id              uuid            PRIMARY KEY,
    society_id      uuid            NOT NULL CHECK (society_id <> '00000000-0000-0000-0000-000000000000')
                                    REFERENCES society (id),
    created_at      timestamptz     NOT NULL,
    created_by      varchar(64)     NOT NULL,
    updated_at      timestamptz     NOT NULL,
    updated_by      varchar(64)     NOT NULL,
    deleted_at      timestamptz     NULL,
    deleted_by      varchar(64)     NULL,
    version         bigint          NOT NULL DEFAULT 0,
    notice_id       uuid            NOT NULL,
    member_id       uuid            NOT NULL,
    -- the first opening; never changed (AC-11.3, AC-11.8)
    first_read_at   timestamptz     NOT NULL,
    -- the newest opening that counts: moved forward only when the notice had a content change after it (AC-11.3)
    last_read_at    timestamptz     NOT NULL,
    CONSTRAINT fk_notice_read_notice FOREIGN KEY (notice_id, society_id) REFERENCES notice (id, society_id),
    CONSTRAINT fk_notice_read_member FOREIGN KEY (member_id, society_id) REFERENCES society_member (id, society_id),
    CONSTRAINT ck_notice_read_not_soft_deleted CHECK (deleted_at IS NULL AND deleted_by IS NULL),
    CONSTRAINT ck_notice_read_times CHECK (last_read_at >= first_read_at),
    CONSTRAINT uq_notice_read_id_society UNIQUE (id, society_id)
);
-- one receipt per person and notice (AC-11.8); also serves "who read this notice" and "did I read these notices"
CREATE UNIQUE INDEX ux_notice_read_notice_member ON notice_read (society_id, notice_id, member_id);

ALTER TABLE notice ENABLE ROW LEVEL SECURITY;
CREATE POLICY society_isolation ON notice FOR ALL TO PUBLIC
    USING (society_id = (SELECT hsp_rls.current_society())) WITH CHECK (society_id = (SELECT hsp_rls.current_society()));
ALTER TABLE notice_read ENABLE ROW LEVEL SECURITY;
CREATE POLICY society_isolation ON notice_read FOR ALL TO PUBLIC
    USING (society_id = (SELECT hsp_rls.current_society())) WITH CHECK (society_id = (SELECT hsp_rls.current_society()));
-- No DELETE grant: a draft is deleted by an UPDATE (deleted_at), a published notice is never deleted, a read receipt stays (BR-6, BR-19).
GRANT SELECT, INSERT, UPDATE ON notice TO ${approle};
GRANT SELECT, INSERT, UPDATE ON notice_read TO ${approle};
