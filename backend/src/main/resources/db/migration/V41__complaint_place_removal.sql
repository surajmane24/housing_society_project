-- P1 fix round, batch 9 (B-074, B-075; design 4 and 5.8): the place of a complaint in a common area can be taken away like every other text, and nothing that
-- stays helps to find a text that was taken away. Old removals stay as they are: who, when, what kind of thing and why.

ALTER TABLE complaint ADD COLUMN place_removed_at timestamptz NULL;
-- a place is there, or it was taken away and is NULL; without this time it was never given
ALTER TABLE complaint ADD CONSTRAINT ck_complaint_place_removed CHECK (place_removed_at IS NULL OR (place IS NULL AND about = 'COMMON_AREA'));

-- the list of V25 with one kind more
ALTER TABLE complaint_entry DROP CONSTRAINT ck_complaint_entry_removal;
ALTER TABLE complaint_entry ADD CONSTRAINT ck_complaint_entry_removal CHECK (
    (kind IN ('TEXT_REMOVED', 'PHOTO_REMOVED')) = (removed_kind IS NOT NULL)
    AND (removed_kind IS NULL OR removed_kind IN ('TITLE', 'DESCRIPTION', 'PLACE', 'COMMENT', 'NOTE', 'RESOLUTION_NOTE', 'REASON', 'RATING_TEXT', 'PHOTO'))
    AND (kind <> 'TEXT_REMOVED' OR (reason IS NOT NULL AND char_length(reason) BETWEEN 5 AND 200 AND removed_kind <> 'PHOTO'))
    AND (kind <> 'PHOTO_REMOVED' OR (removed_kind = 'PHOTO' AND (reason IS NULL OR char_length(reason) BETWEEN 5 AND 200)))
    AND (kind IN ('TEXT_REMOVED', 'PHOTO_REMOVED') OR reason IS NULL)
    AND (kind = 'PHOTOS_EXPIRED') = (removed_count IS NOT NULL));

-- B-075 for what was taken away before this version: a random value instead of the one that was made from the text. The key of the request stays, so the
-- same request sent again is still refused. New removals do the same in the application.
UPDATE complaint SET request_hash = replace(gen_random_uuid()::text || gen_random_uuid()::text, '-', '')
    WHERE title_removed_at IS NOT NULL OR description_removed_at IS NOT NULL;
UPDATE complaint_entry SET request_hash = replace(gen_random_uuid()::text || gen_random_uuid()::text, '-', '')
    WHERE request_hash IS NOT NULL AND text_removed_at IS NOT NULL;
UPDATE complaint_entry e SET request_hash = replace(gen_random_uuid()::text || gen_random_uuid()::text, '-', '')
    FROM complaint c
    WHERE c.id = e.complaint_id AND c.rating_text_removed_at IS NOT NULL AND e.kind IN ('CONFIRMED', 'RATED') AND e.request_hash IS NOT NULL;
-- "Work given to": every text but the present one is gone
UPDATE complaint_entry e SET request_hash = replace(gen_random_uuid()::text || gen_random_uuid()::text, '-', '')
    WHERE e.kind = 'WORK_GIVEN_CHANGED' AND e.request_hash IS NOT NULL
        AND EXISTS (SELECT 1 FROM complaint_entry later WHERE later.complaint_id = e.complaint_id AND later.kind = e.kind AND later.happened_at > e.happened_at);

-- The planner of the database keeps samples of the values of a column, also of values that are gone. It keeps none for these columns from now on; no question
-- of HSP needs them. Changing the type, here to the same one, drops the samples that are there. search_text is made from two of the columns, so it is made again.
ALTER TABLE complaint DROP COLUMN search_text;
ALTER TABLE complaint
    ALTER COLUMN title TYPE varchar(120), ALTER COLUMN description TYPE text, ALTER COLUMN place TYPE varchar(80), ALTER COLUMN work_given_to TYPE varchar(80),
    ALTER COLUMN rating_text TYPE varchar(500), ALTER COLUMN request_hash TYPE varchar(64);
ALTER TABLE complaint ADD COLUMN search_text text GENERATED ALWAYS AS (lower(coalesce(title, '') || ' ' || coalesce(description, ''))) STORED;
ALTER TABLE complaint
    ALTER COLUMN title SET STATISTICS 0, ALTER COLUMN description SET STATISTICS 0, ALTER COLUMN place SET STATISTICS 0, ALTER COLUMN work_given_to SET STATISTICS 0,
    ALTER COLUMN rating_text SET STATISTICS 0, ALTER COLUMN request_hash SET STATISTICS 0, ALTER COLUMN search_text SET STATISTICS 0;
ALTER TABLE complaint_entry ALTER COLUMN text TYPE varchar(1000), ALTER COLUMN request_hash TYPE varchar(64);
ALTER TABLE complaint_entry ALTER COLUMN text SET STATISTICS 0, ALTER COLUMN request_hash SET STATISTICS 0;
