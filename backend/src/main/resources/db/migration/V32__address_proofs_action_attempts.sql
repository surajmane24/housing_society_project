-- F-025 slice D, T-D1 (design 4, 5.6 and 5.9; US-8, US-9; ADR-012 amendment 2026-12-27).

-- 1. The table of the confirmation codes (V18) becomes the table of all proofs of an address: the confirmation of before, and the two codes of a
--    change. A change belongs to the session that asked and names the hash of the address the person had then, so that a change by somebody else in
--    between is seen. Existing rows are confirmations. No foreign key to login_session: finished sessions are deleted.
ALTER TABLE email_confirmation
    ADD COLUMN purpose    varchar(16) NOT NULL DEFAULT 'CONFIRM'
                          CONSTRAINT ck_email_confirmation_purpose CHECK (purpose IN ('CONFIRM', 'CHANGE_CURRENT', 'CHANGE_NEW')),
    ADD COLUMN session_id uuid        NULL,
    ADD COLUMN proved_at  timestamptz NULL,
    ADD COLUMN base_hash  char(64)    NULL CONSTRAINT ck_email_confirmation_base CHECK (base_hash ~ '^[0-9a-f]{64}$'),
    ADD CONSTRAINT ck_email_confirmation_change CHECK (purpose = 'CONFIRM' OR (session_id IS NOT NULL AND base_hash IS NOT NULL)),
    ADD CONSTRAINT ck_email_confirmation_proved CHECK (proved_at IS NULL OR purpose = 'CHANGE_CURRENT');

-- 2. One row for each action that has a limit per person: who, what, when. No person it was done to, no address, no number. Like export_attempt
--    (V28): not a JPA entity, only com.hsp.common.limit.ActionTries touches it.
CREATE TABLE action_attempt (
    id            uuid         PRIMARY KEY,
    society_id    uuid         NOT NULL CHECK (society_id <> '00000000-0000-0000-0000-000000000000')
                               REFERENCES society (id),
    member_id     uuid         NOT NULL,
    action        varchar(24)  NOT NULL CONSTRAINT ck_action_attempt_action CHECK (action IN ('PEOPLE_ADMIN', 'PEOPLE_ADMIN_NOTED', 'FAMILY_ADDED',
                               'FAMILY_REFUSED', 'FAMILY_NOTED', 'EMAIL_CHANGE', 'EMAIL_CHANGE_NOTED')),
    -- the clock of the application (Clock), the same clock that decides the window
    attempted_at  timestamptz  NOT NULL,
    CONSTRAINT fk_action_attempt_member FOREIGN KEY (member_id, society_id) REFERENCES society_member (id, society_id)
);
CREATE INDEX ix_action_attempt_member ON action_attempt (society_id, member_id, action, attempted_at DESC);
-- the purge
CREATE INDEX ix_action_attempt_time ON action_attempt (attempted_at);

ALTER TABLE action_attempt ENABLE ROW LEVEL SECURITY;
CREATE POLICY society_isolation ON action_attempt FOR ALL TO PUBLIC
    USING (society_id = (SELECT hsp_rls.current_society())) WITH CHECK (society_id = (SELECT hsp_rls.current_society()));
-- No UPDATE and no DELETE: a count can be neither changed nor taken back by the application.
GRANT SELECT, INSERT ON action_attempt TO ${approle};

-- 3. Retention: no parameters, the age is fixed here, so no caller can remove rows that still count (the longest limit looks back 24 hours).
--    Caller: ActionTries.purge <- AuthCleanupJob.
CREATE FUNCTION hsp_rls.purge_action_attempts() RETURNS integer
    LANGUAGE plpgsql VOLATILE SECURITY DEFINER
    SET search_path = pg_catalog, pg_temp
AS $$
DECLARE
    n integer;
BEGIN
    DELETE FROM public.action_attempt WHERE attempted_at < now() - interval '48 hours';
    GET DIAGNOSTICS n = ROW_COUNT;
    RETURN n;
END
$$;
REVOKE ALL ON FUNCTION hsp_rls.purge_action_attempts() FROM PUBLIC;
GRANT EXECUTE ON FUNCTION hsp_rls.purge_action_attempts() TO ${approle};
