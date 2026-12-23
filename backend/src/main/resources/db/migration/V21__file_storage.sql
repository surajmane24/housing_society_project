-- F-007 slice A (design 4.1, ADR-017): the generic file store. One society table (stored_file) with row-level security, policy and
-- grants here and a line in RlsInventoryIT.EXPECTED. A row is the only way to an object in the storage: the object key is made from
-- society_id, purpose and id of the row, never from a value a caller sends. The name the user gave to the file is stored NOWHERE
-- (AC-2.5): there is no such column on purpose. A row is never deleted and never soft-deleted: status PURGED is the lasting mark that
-- the bytes are really gone from the storage (AC-2.10, design D-5).

CREATE TABLE stored_file (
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
    -- which feature rule set the file was accepted under, e.g. EXPENSE_BILL (FilePolicy.purpose)
    purpose                 varchar(30)     NOT NULL,
    kind                    varchar(10)     NOT NULL,
    -- the STORED bytes (after cleaning), never the bytes that were sent
    size_bytes              integer         NOT NULL,
    sha256                  varchar(64)     NOT NULL,
    width                   integer         NULL,
    height                  integer         NULL,
    status                  varchar(10)     NOT NULL,
    uploaded_by_member_id   uuid            NOT NULL,
    -- set when the storage confirmed the object; a row without it can never be attached or read
    stored_at               timestamptz     NULL,
    owner_type              varchar(30)     NULL,
    owner_id                uuid            NULL,
    position                smallint        NULL,
    attached_at             timestamptz     NULL,
    removed_at              timestamptz     NULL,
    remove_reason           varchar(20)     NULL,
    purged_at               timestamptz     NULL,
    purge_attempts          integer         NOT NULL DEFAULT 0,
    CONSTRAINT fk_stored_file_uploaded_by FOREIGN KEY (uploaded_by_member_id, society_id) REFERENCES society_member (id, society_id),
    CONSTRAINT ck_stored_file_not_soft_deleted CHECK (deleted_at IS NULL AND deleted_by IS NULL),
    CONSTRAINT ck_stored_file_purpose CHECK (purpose ~ '^[A-Z][A-Z_]{2,29}$'),
    CONSTRAINT ck_stored_file_kind CHECK (kind IN ('JPEG', 'PNG', 'PDF')),
    CONSTRAINT ck_stored_file_size CHECK (size_bytes BETWEEN 1 AND 10485760),
    CONSTRAINT ck_stored_file_hash CHECK (sha256 ~ '^[0-9a-f]{64}$'),
    -- IS NOT NULL is needed: a CHECK whose answer is NULL (NULL BETWEEN ...) lets the row in
    CONSTRAINT ck_stored_file_picture CHECK (
        (kind = 'PDF' AND width IS NULL AND height IS NULL)
        OR (kind <> 'PDF' AND width IS NOT NULL AND height IS NOT NULL AND width BETWEEN 1 AND 20000 AND height BETWEEN 1 AND 20000)),
    CONSTRAINT ck_stored_file_status CHECK (status IN ('PENDING', 'ATTACHED', 'REMOVED', 'PURGED')),
    CONSTRAINT ck_stored_file_owner_type CHECK (owner_type IS NULL OR owner_type ~ '^[A-Z][A-Z_]{2,29}$'),
    CONSTRAINT ck_stored_file_remove_reason CHECK (remove_reason IS NULL OR remove_reason IN ('DETACHED', 'EXPIRED', 'DISCARDED', 'UPLOAD_FAILED')),
    -- PENDING: no owner. ATTACHED: stored, owner and position. REMOVED / PURGED: nobody can read; the owner columns stay as history.
    CONSTRAINT ck_stored_file_shape CHECK (
        (status = 'PENDING' AND owner_type IS NULL AND owner_id IS NULL AND position IS NULL AND attached_at IS NULL
            AND removed_at IS NULL AND remove_reason IS NULL AND purged_at IS NULL)
        OR (status = 'ATTACHED' AND stored_at IS NOT NULL AND owner_type IS NOT NULL AND owner_id IS NOT NULL
            AND position IS NOT NULL AND position BETWEEN 1 AND 20 AND attached_at IS NOT NULL AND removed_at IS NULL AND remove_reason IS NULL AND purged_at IS NULL)
        OR (status = 'REMOVED' AND removed_at IS NOT NULL AND remove_reason IS NOT NULL AND purged_at IS NULL)
        OR (status = 'PURGED' AND removed_at IS NOT NULL AND remove_reason IS NOT NULL AND purged_at IS NOT NULL)),
    CONSTRAINT ck_stored_file_owner_pair CHECK ((owner_type IS NULL) = (owner_id IS NULL)),
    CONSTRAINT uq_stored_file_id_society UNIQUE (id, society_id)
);
-- one file per place of an owner; also the second guard against attaching twice at the same moment (AC-9.3)
CREATE UNIQUE INDEX ux_stored_file_owner_position ON stored_file (society_id, owner_type, owner_id, position) WHERE status = 'ATTACHED';
-- the files of an owner (details page, counts of a list page)
CREATE INDEX ix_stored_file_owner ON stored_file (society_id, owner_type, owner_id) WHERE status = 'ATTACHED';
-- the unattached files of one uploader (limit of AC-2.13) and his uploads of the last hour
CREATE INDEX ix_stored_file_uploader ON stored_file (society_id, uploaded_by_member_id, created_at);
-- the work of the purge job, over all societies (read only by the narrow function below)
CREATE INDEX ix_stored_file_work ON stored_file (status, created_at) WHERE status IN ('PENDING', 'REMOVED');

ALTER TABLE stored_file ENABLE ROW LEVEL SECURITY;
CREATE POLICY society_isolation ON stored_file FOR ALL TO PUBLIC
    USING (society_id = (SELECT hsp_rls.current_society())) WITH CHECK (society_id = (SELECT hsp_rls.current_society()));
-- No DELETE grant: a row is the proof of what happened to the bytes.
GRANT SELECT, INSERT, UPDATE ON stored_file TO ${approle};

-- ADR-012 rules 2 and 3 (X-10): the societies that have files to delete from the storage. Ids only, nothing about a file.
-- p_pending_before: unattached files uploaded before this moment count as abandoned. The function refuses a moment that is less
-- than one hour ago, so no caller can make a file that a form is still using look abandoned.
-- Caller: StoredFileStore.societiesWithWork <- FilePurgeJob.
CREATE FUNCTION hsp_rls.societies_with_file_work(p_pending_before timestamptz) RETURNS SETOF uuid
    LANGUAGE plpgsql STABLE SECURITY DEFINER
    SET search_path = pg_catalog, pg_temp
AS $$
BEGIN
    IF p_pending_before IS NULL OR p_pending_before > now() - interval '1 hour' THEN
        RAISE EXCEPTION 'p_pending_before must be at least one hour ago' USING ERRCODE = '22023';
    END IF;
    RETURN QUERY
        SELECT DISTINCT f.society_id FROM public.stored_file f
         WHERE f.status = 'REMOVED'
            OR (f.status = 'PENDING' AND f.created_at < p_pending_before)
         ORDER BY 1;
END
$$;
REVOKE ALL ON FUNCTION hsp_rls.societies_with_file_work(timestamptz) FROM PUBLIC;
GRANT EXECUTE ON FUNCTION hsp_rls.societies_with_file_work(timestamptz) TO ${approle};
