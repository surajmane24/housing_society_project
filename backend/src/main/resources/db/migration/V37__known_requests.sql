-- P1 fix round, batch 5 (design 4 and 5.4, ADR-006 amendment 2026-12-28): what a request from a known device may use when other people used up the rest.

-- 1. B-095: whether a login code to a mailbox was asked for by a known request. Of the ten an hour, two are kept for those (hsp.notification.email.limits).
ALTER TABLE mail_address_attempt ADD COLUMN known boolean NOT NULL DEFAULT false;

-- 2. B-089: the operator opened a number for one network address, after a call back to the registered number. For 30 minutes a code request for this number
--    from this address counts as known; the pass ends with the first login. Technical data like known_device (class T, no society, no row-level security): it is
--    asked before anybody is logged in. Keyed hashes only, no number and no address. A row gives code requests, not a session; codes go to the registered mailbox.
CREATE TABLE operator_pass (
    id            uuid         PRIMARY KEY,
    mobile_hash   char(64)     NOT NULL CONSTRAINT ck_operator_pass_mobile CHECK (mobile_hash ~ '^[0-9a-f]{64}$'),
    address_hash  char(64)     NOT NULL CONSTRAINT ck_operator_pass_address CHECK (address_hash ~ '^[0-9a-f]{64}$'),
    -- forgotten together with the known devices of the person
    person_id     uuid         NOT NULL CONSTRAINT fk_operator_pass_person REFERENCES person (id),
    -- the clock of the application (Clock), the same clock that decides whether the pass is still open
    created_at    timestamptz  NOT NULL,
    expires_at    timestamptz  NOT NULL,
    CONSTRAINT ck_operator_pass_time CHECK (expires_at > created_at)
);
CREATE INDEX ix_operator_pass_number ON operator_pass (mobile_hash, address_hash, expires_at);
CREATE INDEX ix_operator_pass_person ON operator_pass (person_id);
-- the purge
CREATE INDEX ix_operator_pass_expires ON operator_pass (expires_at);
-- No UPDATE: a pass cannot be made longer, only ended.
GRANT SELECT, INSERT, DELETE ON operator_pass TO ${approle};

-- 3. Retention: no parameters, the age is fixed here. Caller: OperatorPassStore.purge <- AuthCleanupJob.
CREATE FUNCTION hsp_rls.purge_operator_passes() RETURNS integer
    LANGUAGE plpgsql VOLATILE SECURITY DEFINER
    SET search_path = pg_catalog, pg_temp
AS $$
DECLARE
    n integer;
BEGIN
    DELETE FROM public.operator_pass WHERE expires_at < now() - interval '24 hours';
    GET DIAGNOSTICS n = ROW_COUNT;
    RETURN n;
END
$$;
REVOKE ALL ON FUNCTION hsp_rls.purge_operator_passes() FROM PUBLIC;
GRANT EXECUTE ON FUNCTION hsp_rls.purge_operator_passes() TO ${approle};
