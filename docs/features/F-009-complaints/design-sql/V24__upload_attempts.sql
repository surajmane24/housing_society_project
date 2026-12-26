-- F-009 slice 0, T-1 (B-063, F-008/SEC-1; design D-1, section 5.1). One row per TRY to upload a file, written and committed BEFORE the
-- file is looked at, so a picture that is refused, times out or meets a busy server counts towards "60 an hour" like one that is stored.
-- One count per person over all upload addresses (expenses, notices, complaints). The table is shared by all servers.
-- Technical table like login_failure (ADR-007 section 2): not a JPA entity, only UploadTries touches it, no personal data beyond
-- "this member tried to upload at this moment". Rows older than 24 hours are deleted by hsp_rls.purge_upload_attempts().

CREATE TABLE upload_attempt (
    id            uuid         PRIMARY KEY,
    society_id    uuid         NOT NULL CHECK (society_id <> '00000000-0000-0000-0000-000000000000')
                               REFERENCES society (id),
    member_id     uuid         NOT NULL,
    -- the clock of the application (Clock), the same clock that decides the hour
    attempted_at  timestamptz  NOT NULL,
    CONSTRAINT fk_upload_attempt_member FOREIGN KEY (member_id, society_id) REFERENCES society_member (id, society_id)
);
-- "the newest 60 tries of this person in the last hour": an index-only walk of at most 60 entries, whatever the size of the table
CREATE INDEX ix_upload_attempt_member ON upload_attempt (society_id, member_id, attempted_at DESC);
-- the purge
CREATE INDEX ix_upload_attempt_time ON upload_attempt (attempted_at);

ALTER TABLE upload_attempt ENABLE ROW LEVEL SECURITY;
CREATE POLICY society_isolation ON upload_attempt FOR ALL TO PUBLIC
    USING (society_id = (SELECT hsp_rls.current_society())) WITH CHECK (society_id = (SELECT hsp_rls.current_society()));
-- No UPDATE and no DELETE: a try can be neither changed nor taken back by the application.
GRANT SELECT, INSERT ON upload_attempt TO ${approle};

-- Retention: no parameters, the age is fixed here, so no caller can remove tries that still count (the limit looks back one hour;
-- 24 hours leave room for a server clock that is wrong and for the security tester to read what happened).
-- Caller: UploadTries.purge <- FilePurgeJob (once per run, before the societies).
CREATE FUNCTION hsp_rls.purge_upload_attempts() RETURNS integer
    LANGUAGE plpgsql VOLATILE SECURITY DEFINER
    SET search_path = pg_catalog, pg_temp
AS $$
DECLARE
    n integer;
BEGIN
    DELETE FROM public.upload_attempt WHERE attempted_at < now() - interval '24 hours';
    GET DIAGNOSTICS n = ROW_COUNT;
    RETURN n;
END
$$;
REVOKE ALL ON FUNCTION hsp_rls.purge_upload_attempts() FROM PUBLIC;
GRANT EXECUTE ON FUNCTION hsp_rls.purge_upload_attempts() TO ${approle};
