-- B-071 (F-009, Manager 2026-12-26; corrects F-008 AC-11.3): "before the last update" compares the content version a person was shown with the
-- version of now, no longer two times. A change takes its time before it is committed; who opened the notice in between got the old text with a
-- later time and was counted as a reader of the new one. A number that travels with the text cannot be wrong that way, and needs no lock at reading.
-- Grants and row-level security of both tables (V23) cover the new columns.

-- how often title, text or files changed after publishing; goes up together with content_changed_at
ALTER TABLE notice ADD COLUMN content_version bigint NOT NULL DEFAULT 0
    CONSTRAINT ck_notice_content_version CHECK (content_version = 0 OR (content_version > 0 AND content_changed_at IS NOT NULL));
-- the content_version of the text the person was shown at the newest opening that counts
ALTER TABLE notice_read ADD COLUMN content_version bigint NOT NULL DEFAULT 0
    CONSTRAINT ck_notice_read_content_version CHECK (content_version >= 0);

-- What is known of the past are times only. A changed notice is at version 1; a receipt that is not before the last change has seen it,
-- an older one stays one version behind.
UPDATE notice SET content_version = 1 WHERE content_changed_at IS NOT NULL;
UPDATE notice_read r SET content_version = n.content_version
    FROM notice n
    WHERE n.id = r.notice_id AND n.society_id = r.society_id AND n.content_changed_at IS NOT NULL AND r.last_read_at >= n.content_changed_at;
