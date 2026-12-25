-- F-009 (design 4). Five society tables with row-level security, policy and grants here and five lines in RlsInventoryIT.EXPECTED:
--   complaint           one complaint with its state NOW (status, assignee, targets, counts, rating)
--   complaint_entry     everything that happened, one row per step: the history, the comments and the internal notes (BR-19, 5.2, 5.4)
--   complaint_photo     which stored file belongs to which complaint, comment or note, and what became of it (5.3)
--   complaint_reminder  which reminder was made for which target moment ("once", AC-13.8 to AC-13.10)
--   complaint_counter   the last complaint number of the society (AC-2.2; not NumberSeries, not the billing lock)
-- The photos themselves are rows of stored_file (V21) with owner_type 'COMPLAINT' (owner_id = complaint.id) or 'COMPLAINT_ENTRY'
-- (owner_id = complaint_entry.id); complaint_photo.id is the id of that stored_file row.
--
-- A complaint is never deleted and never soft-deleted. A text that the committee takes away is set to NULL for real (AC-11.2):
-- the column is NULL and the *_removed_at column says when; who and why is a TEXT_REMOVED entry that only handlers get.
-- Every CHECK that looks at a column that may be NULL says IS [NOT] NULL in words (lesson of the F-007 migrations).

CREATE TABLE complaint (
    id                      uuid            PRIMARY KEY,
    society_id              uuid            NOT NULL CHECK (society_id <> '00000000-0000-0000-0000-000000000000')
                                            REFERENCES society (id),
    created_at              timestamptz     NOT NULL,
    created_by              varchar(64)     NOT NULL,
    updated_at              timestamptz     NOT NULL,
    updated_by              varchar(64)     NOT NULL,
    deleted_at              timestamptz     NULL,
    deleted_by              varchar(64)     NULL,
    version                 bigint          NOT NULL DEFAULT 0,
    -- what a client sends back with an action: raised by status, assignment, category and "Work given to" only, never by a comment,
    -- a note, a photo or a rating, so a comment of the resident never makes a handler's action "changed by someone else" (AC-8.7)
    state_version           bigint          NOT NULL DEFAULT 0,
    -- shown as C-1042 (AC-2.2, Q23); from complaint_counter
    number                  bigint          NOT NULL,
    category                varchar(30)     NOT NULL,
    about                   varchar(12)     NOT NULL,
    flat_id                 uuid            NULL,
    place                   varchar(80)     NULL,
    title                   varchar(120)    NULL,
    title_removed_at        timestamptz     NULL,
    description             text            NULL,
    description_removed_at  timestamptz     NULL,
    status                  varchar(12)     NOT NULL,
    closed_how              varchar(10)     NULL,
    closed_at               timestamptz     NULL,
    raised_by_member_id     uuid            NOT NULL,
    raised_at               timestamptz     NOT NULL,
    assignee_member_id      uuid            NULL,
    assigned_by_member_id   uuid            NULL,
    assigned_at             timestamptz     NULL,
    -- handlers only; a name of a worker, never a person of HSP (AC-7.3)
    work_given_to           varchar(80)     NULL,
    -- targets (US-13), handlers only
    answer_by               timestamptz     NOT NULL,
    first_answer_at         timestamptz     NULL,
    -- the start of the round that runs now: the raising or the last reopening (AC-13.5, AC-13.6)
    solve_from              timestamptz     NOT NULL,
    solve_by                timestamptz     NOT NULL,
    -- when the complaint became Resolved the last time; the 7 x 24 hours of AC-9.5 count from here
    resolved_at             timestamptz     NULL,
    round                   smallint        NOT NULL DEFAULT 1,
    raiser_reopen_count     smallint        NOT NULL DEFAULT 0,
    -- the last thing that happened which the raiser can see (AC-4.1, AC-4.4)
    last_public_at          timestamptz     NOT NULL,
    comment_count           smallint        NOT NULL DEFAULT 0,
    note_count              smallint        NOT NULL DEFAULT 0,
    -- photos that are there now (its own and those of comments and notes); at most 15 (AC-10.2)
    photo_count             smallint        NOT NULL DEFAULT 0,
    rating_stars            smallint        NULL,
    rating_text             varchar(500)    NULL,
    rating_text_removed_at  timestamptz     NULL,
    rated_at                timestamptz     NULL,
    -- "the same form sent twice is one complaint" (AC-2.6)
    request_key             uuid            NOT NULL,
    request_hash            varchar(64)     NOT NULL,
    -- the search of AC-6.3 and AC-4.2 reads this and nothing else of the texts: lower case once, at the write. A text that was taken
    -- away is NULL above, so it is not in here any more and cannot be found (AC-11.4). Never sent to anybody.
    search_text             text            GENERATED ALWAYS AS (lower(coalesce(title, '') || ' ' || coalesce(description, ''))) STORED,
    CONSTRAINT fk_complaint_flat FOREIGN KEY (flat_id, society_id) REFERENCES flat (id, society_id),
    CONSTRAINT fk_complaint_raised_by FOREIGN KEY (raised_by_member_id, society_id) REFERENCES society_member (id, society_id),
    CONSTRAINT fk_complaint_assignee FOREIGN KEY (assignee_member_id, society_id) REFERENCES society_member (id, society_id),
    CONSTRAINT fk_complaint_assigned_by FOREIGN KEY (assigned_by_member_id, society_id) REFERENCES society_member (id, society_id),
    CONSTRAINT ck_complaint_not_deleted CHECK (deleted_at IS NULL AND deleted_by IS NULL),
    CONSTRAINT ck_complaint_number CHECK (number >= 1),
    -- BR-11: the fixed list of 11; the target times of each are data of ComplaintTargets, not of this table (AC-13.14)
    CONSTRAINT ck_complaint_category CHECK (category IN ('WATER_PLUMBING', 'ELECTRICITY', 'LIFT', 'SECURITY_SAFETY', 'CLEANING_GARBAGE',
        'PARKING', 'COMMON_AMENITIES', 'NOISE_NUISANCE', 'PEST_CONTROL', 'BUILDING_REPAIRS', 'OTHER')),
    CONSTRAINT ck_complaint_about CHECK (
        (about = 'FLAT' AND flat_id IS NOT NULL AND place IS NULL)
        OR (about = 'COMMON_AREA' AND flat_id IS NULL)),
    CONSTRAINT ck_complaint_place CHECK (place IS NULL OR (char_length(place) BETWEEN 1 AND 80 AND place !~ '[\n\r]')),
    -- a text is there and valid, or it was taken away and is NULL (AC-11.2)
    CONSTRAINT ck_complaint_title CHECK (
        (title IS NOT NULL AND title_removed_at IS NULL AND char_length(title) BETWEEN 3 AND 120 AND title !~ '[\n\r]')
        OR (title IS NULL AND title_removed_at IS NOT NULL)),
    CONSTRAINT ck_complaint_description CHECK (
        (description IS NOT NULL AND description_removed_at IS NULL AND char_length(description) BETWEEN 10 AND 2000 AND description !~ '\r')
        OR (description IS NULL AND description_removed_at IS NOT NULL)),
    CONSTRAINT ck_complaint_status CHECK (status IN ('OPEN', 'IN_PROGRESS', 'RESOLVED', 'CLOSED')),
    CONSTRAINT ck_complaint_closed CHECK (
        (status <> 'CLOSED' AND closed_how IS NULL AND closed_at IS NULL)
        OR (status = 'CLOSED' AND closed_how IS NOT NULL AND closed_how IN ('CONFIRMED', 'AUTO', 'WITHDRAWN') AND closed_at IS NOT NULL)),
    -- Resolved, or closed out of Resolved: the moment is kept. Open, In progress, or withdrawn: there is none (BR-6)
    CONSTRAINT ck_complaint_resolved CHECK (
        (status IN ('OPEN', 'IN_PROGRESS') AND resolved_at IS NULL)
        OR (status = 'RESOLVED' AND resolved_at IS NOT NULL)
        OR (status = 'CLOSED' AND closed_how IS NOT NULL AND (closed_how = 'WITHDRAWN') = (resolved_at IS NULL))),
    CONSTRAINT ck_complaint_assigned CHECK (
        (assignee_member_id IS NULL AND assigned_by_member_id IS NULL AND assigned_at IS NULL)
        OR (assignee_member_id IS NOT NULL AND assigned_by_member_id IS NOT NULL AND assigned_at IS NOT NULL)),
    CONSTRAINT ck_complaint_work_given CHECK (work_given_to IS NULL OR (char_length(work_given_to) BETWEEN 1 AND 80 AND work_given_to !~ '[\n\r]')),
    CONSTRAINT ck_complaint_targets CHECK (answer_by >= raised_at AND solve_from >= raised_at AND solve_by > solve_from
        AND (first_answer_at IS NULL OR first_answer_at >= raised_at)),
    -- AC-9.3: the raiser reopens at most 2 times; a handler's reopening adds a round too
    CONSTRAINT ck_complaint_rounds CHECK (raiser_reopen_count BETWEEN 0 AND 2 AND round >= 1 + raiser_reopen_count),
    -- BR-17
    CONSTRAINT ck_complaint_counts CHECK (comment_count >= 0 AND note_count >= 0 AND comment_count + note_count <= 100
        AND photo_count BETWEEN 0 AND 15),
    -- BR-14: stars only after a confirmed or an automatic closing; the text may be taken away, the stars stay (AC-12.7)
    CONSTRAINT ck_complaint_rating CHECK (
        (rating_stars IS NULL AND rated_at IS NULL AND rating_text IS NULL AND rating_text_removed_at IS NULL)
        OR (rating_stars IS NOT NULL AND rating_stars BETWEEN 1 AND 5 AND rated_at IS NOT NULL
            AND status = 'CLOSED' AND closed_how IS NOT NULL AND closed_how IN ('CONFIRMED', 'AUTO')
            AND (rating_text IS NULL OR char_length(rating_text) BETWEEN 1 AND 500)
            AND (rating_text_removed_at IS NULL OR rating_text IS NULL))),
    CONSTRAINT ck_complaint_hash CHECK (request_hash ~ '^[0-9a-f]{64}$'),
    CONSTRAINT uq_complaint_id_society UNIQUE (id, society_id)
);
CREATE UNIQUE INDEX ux_complaint_number ON complaint (society_id, number);
CREATE UNIQUE INDEX ux_complaint_request ON complaint (society_id, request_key);
-- "My complaints", and the limits of AC-15.1 (5 in 24 hours) and AC-15.2 (10 not closed)
CREATE INDEX ix_complaint_raiser ON complaint (society_id, raised_by_member_id, raised_at DESC, id);
-- "All complaints", newest first
CREATE INDEX ix_complaint_list ON complaint (society_id, raised_at DESC, id);
-- everything that is not closed: the numbers of AC-6.4, the filters, "Past target", the reminder work (at most a few thousand rows)
CREATE INDEX ix_complaint_open ON complaint (society_id, status, solve_by) WHERE status <> 'CLOSED';
CREATE INDEX ix_complaint_assignee ON complaint (society_id, assignee_member_id) WHERE status <> 'CLOSED' AND assignee_member_id IS NOT NULL;
-- the average rating of the last 90 days (AC-12.6)
CREATE INDEX ix_complaint_rated ON complaint (society_id, rated_at) WHERE rating_stars IS NOT NULL;
-- photos to delete 12 months after closing (AC-15.5): closed complaints that still have photos
CREATE INDEX ix_complaint_photos_kept ON complaint (society_id, closed_at) WHERE status = 'CLOSED' AND photo_count > 0;
-- which societies have work for the clock (hsp_rls.societies_with_complaint_work)
CREATE INDEX ix_complaint_clock ON complaint (society_id) WHERE status <> 'CLOSED' OR photo_count > 0;

CREATE TABLE complaint_entry (
    id                  uuid            PRIMARY KEY,
    society_id          uuid            NOT NULL CHECK (society_id <> '00000000-0000-0000-0000-000000000000')
                                        REFERENCES society (id),
    created_at          timestamptz     NOT NULL,
    created_by          varchar(64)     NOT NULL,
    updated_at          timestamptz     NOT NULL,
    updated_by          varchar(64)     NOT NULL,
    deleted_at          timestamptz     NULL,
    deleted_by          varchar(64)     NULL,
    version             bigint          NOT NULL DEFAULT 0,
    complaint_id        uuid            NOT NULL,
    kind                varchar(24)     NOT NULL,
    -- ALL: the raiser gets it too. HANDLERS: it is in no answer the raiser gets (AC-4.4, AC-10.3)
    audience            varchar(8)      NOT NULL,
    happened_at         timestamptz     NOT NULL,
    -- NULL when HSP did it (automatic closing, photos deleted after 12 months)
    actor_member_id     uuid            NULL,
    actor_side          varchar(8)      NOT NULL,
    -- comment, internal note, resolution note, or a reason (not solved, reopened, withdrawn); NULL when the step has no text or
    -- the text was taken away (text_removed_at)
    text                varchar(1000)   NULL,
    text_removed_at     timestamptz     NULL,
    round               smallint        NOT NULL,
    old_category        varchar(30)     NULL,
    new_category        varchar(30)     NULL,
    -- ASSIGNED: the new assignee
    assignee_member_id  uuid            NULL,
    -- RESOLVED: the target of this round and whether it was met (AC-13.5); REOPENED_*: the new target
    solve_by            timestamptz     NULL,
    target_met          boolean         NULL,
    -- TEXT_REMOVED / PHOTO_REMOVED: what kind of thing, the entry it was in (if any), and the reason (handlers only; the only free
    -- text of a removal that is kept, AC-11.4). PHOTOS_EXPIRED: removed_count
    removed_kind        varchar(20)     NULL,
    ref_entry_id        uuid            NULL,
    reason              varchar(200)    NULL,
    removed_count       smallint        NULL,
    -- "the same request twice is one step" (AC-8.9, AC-10.9); NULL for steps of HSP itself
    request_key         uuid            NULL,
    request_hash        varchar(64)     NULL,
    CONSTRAINT fk_complaint_entry_complaint FOREIGN KEY (complaint_id, society_id) REFERENCES complaint (id, society_id),
    CONSTRAINT fk_complaint_entry_actor FOREIGN KEY (actor_member_id, society_id) REFERENCES society_member (id, society_id),
    CONSTRAINT fk_complaint_entry_assignee FOREIGN KEY (assignee_member_id, society_id) REFERENCES society_member (id, society_id),
    CONSTRAINT ck_complaint_entry_not_deleted CHECK (deleted_at IS NULL AND deleted_by IS NULL),
    CONSTRAINT ck_complaint_entry_kind CHECK (kind IN ('RAISED', 'ASSIGNED', 'UNASSIGNED', 'WORK_GIVEN_CHANGED', 'STARTED', 'RESOLVED',
        'REOPENED_BY_RAISER', 'REOPENED_BY_HANDLER', 'CATEGORY_CHANGED', 'CONFIRMED', 'WITHDRAWN', 'AUTO_CLOSED', 'RATED',
        'COMMENT', 'NOTE', 'TEXT_REMOVED', 'PHOTO_REMOVED', 'PHOTOS_EXPIRED')),
    -- THE guard of the resident view in the database: these kinds can only ever be stored for handlers, the others for all.
    -- The resident queries read audience = 'ALL' only.
    CONSTRAINT ck_complaint_entry_audience CHECK (
        audience IN ('ALL', 'HANDLERS')
        AND (kind IN ('ASSIGNED', 'UNASSIGNED', 'WORK_GIVEN_CHANGED', 'CATEGORY_CHANGED', 'NOTE', 'TEXT_REMOVED', 'PHOTO_REMOVED',
                      'PHOTOS_EXPIRED')) = (audience = 'HANDLERS')),
    CONSTRAINT ck_complaint_entry_side CHECK (
        actor_side IN ('RAISER', 'HANDLER', 'SYSTEM') AND (actor_side = 'SYSTEM') = (actor_member_id IS NULL)),
    -- who can do what (BR-6): a second guard behind ComplaintStatusPolicy
    CONSTRAINT ck_complaint_entry_who CHECK (
        (kind IN ('RAISED', 'REOPENED_BY_RAISER', 'CONFIRMED', 'WITHDRAWN', 'RATED') AND actor_side = 'RAISER')
        OR (kind IN ('ASSIGNED', 'UNASSIGNED', 'WORK_GIVEN_CHANGED', 'STARTED', 'RESOLVED', 'REOPENED_BY_HANDLER', 'CATEGORY_CHANGED', 'NOTE',
                     'TEXT_REMOVED') AND actor_side = 'HANDLER')
        OR (kind IN ('AUTO_CLOSED', 'PHOTOS_EXPIRED') AND actor_side = 'SYSTEM')
        OR (kind IN ('COMMENT', 'PHOTO_REMOVED') AND actor_side IN ('RAISER', 'HANDLER'))),
    -- which steps carry a text, and how long (BR-7, BR-9); a text that was taken away is NULL
    CONSTRAINT ck_complaint_entry_text CHECK (
        text_removed_at IS NULL OR text IS NULL),
    CONSTRAINT ck_complaint_entry_text_kind CHECK (
        text IS NULL
        OR (text !~ '\r' AND (
               (kind IN ('COMMENT', 'NOTE') AND char_length(text) BETWEEN 1 AND 1000)
            OR (kind = 'RESOLVED' AND char_length(text) BETWEEN 5 AND 1000)
            OR (kind = 'REOPENED_BY_RAISER' AND char_length(text) BETWEEN 5 AND 500)
            OR (kind = 'REOPENED_BY_HANDLER' AND char_length(text) BETWEEN 5 AND 200)
            OR (kind = 'WITHDRAWN' AND char_length(text) BETWEEN 1 AND 200)))),
    -- a text is required where the rule asks for one, unless it was taken away later
    CONSTRAINT ck_complaint_entry_text_required CHECK (
        kind NOT IN ('COMMENT', 'NOTE', 'RESOLVED', 'REOPENED_BY_RAISER', 'REOPENED_BY_HANDLER')
        OR text IS NOT NULL OR text_removed_at IS NOT NULL),
    CONSTRAINT ck_complaint_entry_category CHECK ((kind = 'CATEGORY_CHANGED') = (old_category IS NOT NULL AND new_category IS NOT NULL)
        AND (old_category IS NULL) = (new_category IS NULL)),
    CONSTRAINT ck_complaint_entry_assignee CHECK ((kind = 'ASSIGNED') = (assignee_member_id IS NOT NULL)),
    CONSTRAINT ck_complaint_entry_resolved CHECK (kind <> 'RESOLVED' OR (solve_by IS NOT NULL AND target_met IS NOT NULL)),
    CONSTRAINT ck_complaint_entry_removal CHECK (
        (kind IN ('TEXT_REMOVED', 'PHOTO_REMOVED')) = (removed_kind IS NOT NULL)
        AND (removed_kind IS NULL OR removed_kind IN ('TITLE', 'DESCRIPTION', 'COMMENT', 'NOTE', 'RESOLUTION_NOTE', 'REASON', 'RATING_TEXT', 'PHOTO'))
        AND (kind <> 'TEXT_REMOVED' OR (reason IS NOT NULL AND char_length(reason) BETWEEN 5 AND 200 AND removed_kind <> 'PHOTO'))
        AND (kind <> 'PHOTO_REMOVED' OR (removed_kind = 'PHOTO' AND (reason IS NULL OR char_length(reason) BETWEEN 5 AND 200)))
        AND (kind IN ('TEXT_REMOVED', 'PHOTO_REMOVED') OR reason IS NULL)
        AND (kind = 'PHOTOS_EXPIRED') = (removed_count IS NOT NULL)),
    CONSTRAINT ck_complaint_entry_request CHECK ((request_key IS NULL) = (request_hash IS NULL)
        AND (request_hash IS NULL OR request_hash ~ '^[0-9a-f]{64}$')),
    CONSTRAINT uq_complaint_entry_id_society UNIQUE (id, society_id)
);
-- the timeline of one complaint, oldest first
CREATE INDEX ix_complaint_entry_timeline ON complaint_entry (society_id, complaint_id, happened_at, id);
-- one step per request (AC-8.9, AC-10.9)
CREATE UNIQUE INDEX ux_complaint_entry_request ON complaint_entry (society_id, request_key) WHERE request_key IS NOT NULL;
-- "20 comments and notes of one person in an hour" (AC-10.8)
CREATE INDEX ix_complaint_entry_writer ON complaint_entry (society_id, actor_member_id, happened_at DESC) WHERE kind IN ('COMMENT', 'NOTE');
ALTER TABLE complaint_entry ADD CONSTRAINT fk_complaint_entry_ref FOREIGN KEY (ref_entry_id, society_id) REFERENCES complaint_entry (id, society_id);

CREATE TABLE complaint_photo (
    -- the id of the stored_file row (V21); the bytes are read through FileStorageService only
    id                      uuid            PRIMARY KEY,
    society_id              uuid            NOT NULL CHECK (society_id <> '00000000-0000-0000-0000-000000000000')
                                            REFERENCES society (id),
    created_at              timestamptz     NOT NULL,
    created_by              varchar(64)     NOT NULL,
    updated_at              timestamptz     NOT NULL,
    updated_by              varchar(64)     NOT NULL,
    deleted_at              timestamptz     NULL,
    deleted_by              varchar(64)     NULL,
    version                 bigint          NOT NULL DEFAULT 0,
    complaint_id            uuid            NOT NULL,
    -- NULL: a photo of the complaint itself; else the comment or note it belongs to
    entry_id                uuid            NULL,
    -- copied from the entry: a photo of an internal note is HANDLERS (AC-5.11)
    audience                varchar(8)      NOT NULL,
    -- its place in the complaint (1 to 3) or in the comment or note (1 to 2); also in the made download name
    position                smallint        NOT NULL,
    kind                    varchar(10)     NOT NULL,
    uploaded_by_member_id   uuid            NOT NULL,
    -- taken away: nobody can open it from this moment; FilePurgeJob deletes the bytes within 24 hours
    removed_at              timestamptz     NULL,
    removed_how             varchar(10)     NULL,
    CONSTRAINT fk_complaint_photo_file FOREIGN KEY (id, society_id) REFERENCES stored_file (id, society_id),
    CONSTRAINT fk_complaint_photo_complaint FOREIGN KEY (complaint_id, society_id) REFERENCES complaint (id, society_id),
    CONSTRAINT fk_complaint_photo_entry FOREIGN KEY (entry_id, society_id) REFERENCES complaint_entry (id, society_id),
    CONSTRAINT fk_complaint_photo_uploader FOREIGN KEY (uploaded_by_member_id, society_id) REFERENCES society_member (id, society_id),
    CONSTRAINT ck_complaint_photo_not_deleted CHECK (deleted_at IS NULL AND deleted_by IS NULL),
    CONSTRAINT ck_complaint_photo_audience CHECK (audience IN ('ALL', 'HANDLERS') AND (entry_id IS NOT NULL OR audience = 'ALL')),
    CONSTRAINT ck_complaint_photo_position CHECK ((entry_id IS NULL AND position BETWEEN 1 AND 3) OR (entry_id IS NOT NULL AND position BETWEEN 1 AND 2)),
    -- BR-10: never a PDF
    CONSTRAINT ck_complaint_photo_kind CHECK (kind IN ('JPEG', 'PNG')),
    CONSTRAINT ck_complaint_photo_removed CHECK (
        (removed_at IS NULL AND removed_how IS NULL)
        OR (removed_at IS NOT NULL AND removed_how IS NOT NULL AND removed_how IN ('AUTHOR', 'COMMITTEE', 'RETENTION'))),
    CONSTRAINT uq_complaint_photo_id_society UNIQUE (id, society_id)
);
CREATE INDEX ix_complaint_photo_complaint ON complaint_photo (society_id, complaint_id);
-- one photo per place; a removed photo keeps its place, so "Photo removed" stands where the photo was
CREATE UNIQUE INDEX ux_complaint_photo_place ON complaint_photo (society_id, complaint_id, COALESCE(entry_id, complaint_id), position);

CREATE TABLE complaint_reminder (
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
    complaint_id    uuid            NOT NULL,
    kind            varchar(14)     NOT NULL,
    -- the target the reminder is about: "Answer by", or the "Solve by" of that moment. A new "Solve by" (reopening, category change)
    -- is a new target and may be reminded again; the same one never (AC-13.9, AC-13.10)
    target_at       timestamptz     NOT NULL,
    CONSTRAINT fk_complaint_reminder_complaint FOREIGN KEY (complaint_id, society_id) REFERENCES complaint (id, society_id),
    CONSTRAINT ck_complaint_reminder_not_deleted CHECK (deleted_at IS NULL AND deleted_by IS NULL),
    CONSTRAINT ck_complaint_reminder_kind CHECK (kind IN ('ANSWER_DUE', 'DUE_TOMORROW', 'PAST_TARGET')),
    CONSTRAINT uq_complaint_reminder_id_society UNIQUE (id, society_id)
);
-- "once", also with two servers and after a restart: the insert is ON CONFLICT DO NOTHING on this index
CREATE UNIQUE INDEX ux_complaint_reminder_once ON complaint_reminder (society_id, complaint_id, kind, target_at);

-- One row per society. The raise does INSERT ... ON CONFLICT (society_id) DO UPDATE SET last_number = last_number + 1 RETURNING: the row
-- lock lasts until the end of that short transaction, so two raisings at the same moment get two numbers; a raise that rolls back gives
-- its number back (no gap from it). Gaps are allowed anyway (Q23): this is not a money document.
CREATE TABLE complaint_counter (
    society_id      uuid            PRIMARY KEY CHECK (society_id <> '00000000-0000-0000-0000-000000000000')
                                    REFERENCES society (id),
    last_number     bigint          NOT NULL CHECK (last_number >= 1)
);

ALTER TABLE complaint ENABLE ROW LEVEL SECURITY;
CREATE POLICY society_isolation ON complaint FOR ALL TO PUBLIC
    USING (society_id = (SELECT hsp_rls.current_society())) WITH CHECK (society_id = (SELECT hsp_rls.current_society()));
ALTER TABLE complaint_entry ENABLE ROW LEVEL SECURITY;
CREATE POLICY society_isolation ON complaint_entry FOR ALL TO PUBLIC
    USING (society_id = (SELECT hsp_rls.current_society())) WITH CHECK (society_id = (SELECT hsp_rls.current_society()));
ALTER TABLE complaint_photo ENABLE ROW LEVEL SECURITY;
CREATE POLICY society_isolation ON complaint_photo FOR ALL TO PUBLIC
    USING (society_id = (SELECT hsp_rls.current_society())) WITH CHECK (society_id = (SELECT hsp_rls.current_society()));
ALTER TABLE complaint_reminder ENABLE ROW LEVEL SECURITY;
CREATE POLICY society_isolation ON complaint_reminder FOR ALL TO PUBLIC
    USING (society_id = (SELECT hsp_rls.current_society())) WITH CHECK (society_id = (SELECT hsp_rls.current_society()));
ALTER TABLE complaint_counter ENABLE ROW LEVEL SECURITY;
CREATE POLICY society_isolation ON complaint_counter FOR ALL TO PUBLIC
    USING (society_id = (SELECT hsp_rls.current_society())) WITH CHECK (society_id = (SELECT hsp_rls.current_society()));
-- No DELETE anywhere: a complaint, an entry and a photo row stay for ever; a text is taken away by an UPDATE to NULL.
-- complaint_reminder: rows are only added.
GRANT SELECT, INSERT, UPDATE ON complaint TO ${approle};
GRANT SELECT, INSERT, UPDATE ON complaint_entry TO ${approle};
GRANT SELECT, INSERT, UPDATE ON complaint_photo TO ${approle};
GRANT SELECT, INSERT ON complaint_reminder TO ${approle};
GRANT SELECT, INSERT, UPDATE ON complaint_counter TO ${approle};

-- Narrow function (ADR-012 rules 2 and 3): the societies in which the complaint clock has something to look at: a complaint that is
-- not closed (automatic closing, reminders, the weekly summary) or a closed one that still has photos (deletion after 12 months).
-- No parameter and nothing about a complaint: ids of societies only. Caller: ComplaintStore.societiesWithWork <- ComplaintClockJob.
CREATE FUNCTION hsp_rls.societies_with_complaint_work() RETURNS SETOF uuid
    LANGUAGE sql STABLE SECURITY DEFINER
    SET search_path = pg_catalog, pg_temp
AS $$
    SELECT DISTINCT c.society_id FROM public.complaint c WHERE c.status <> 'CLOSED' OR c.photo_count > 0 ORDER BY 1;
$$;
REVOKE ALL ON FUNCTION hsp_rls.societies_with_complaint_work() FROM PUBLIC;
GRANT EXECUTE ON FUNCTION hsp_rls.societies_with_complaint_work() TO ${approle};
