-- F-012 slice 3, T-18 (design 4, AC-11.8, AC-13.2). One row per FILE that was made by an export of a list or a report, written in the transaction of
-- the file: "30 an hour" over all kinds and all servers. A refused or failed export writes no row. The application may only INSERT into audit_log, so
-- the number cannot be counted there. Technical table like upload_attempt (V24): not a JPA entity, only ExportTries touches it, no kind of file, no
-- filter, no amount: who and when. Rows older than 24 hours are deleted by hsp_rls.purge_export_attempts().

CREATE TABLE export_attempt (
    id            uuid         PRIMARY KEY,
    society_id    uuid         NOT NULL CHECK (society_id <> '00000000-0000-0000-0000-000000000000')
                               REFERENCES society (id),
    member_id     uuid         NOT NULL,
    -- the clock of the application (Clock), the same clock that decides the hour
    made_at       timestamptz  NOT NULL,
    CONSTRAINT fk_export_attempt_member FOREIGN KEY (member_id, society_id) REFERENCES society_member (id, society_id)
);
-- "the newest 30 files of this person in the last hour"
CREATE INDEX ix_export_attempt_member ON export_attempt (society_id, member_id, made_at DESC);
-- the purge
CREATE INDEX ix_export_attempt_time ON export_attempt (made_at);

ALTER TABLE export_attempt ENABLE ROW LEVEL SECURITY;
CREATE POLICY society_isolation ON export_attempt FOR ALL TO PUBLIC
    USING (society_id = (SELECT hsp_rls.current_society())) WITH CHECK (society_id = (SELECT hsp_rls.current_society()));
-- No UPDATE and no DELETE: a count can be neither changed nor taken back by the application.
GRANT SELECT, INSERT ON export_attempt TO ${approle};

-- Retention: no parameters, the age is fixed here, so no caller can remove rows that still count (the limit looks back one hour).
-- Caller: ExportTries.purge <- FilePurgeJob (once per run, before the societies).
CREATE FUNCTION hsp_rls.purge_export_attempts() RETURNS integer
    LANGUAGE plpgsql VOLATILE SECURITY DEFINER
    SET search_path = pg_catalog, pg_temp
AS $$
DECLARE
    n integer;
BEGIN
    DELETE FROM public.export_attempt WHERE made_at < now() - interval '24 hours';
    GET DIAGNOSTICS n = ROW_COUNT;
    RETURN n;
END
$$;
REVOKE ALL ON FUNCTION hsp_rls.purge_export_attempts() FROM PUBLIC;
GRANT EXECUTE ON FUNCTION hsp_rls.purge_export_attempts() TO ${approle};
