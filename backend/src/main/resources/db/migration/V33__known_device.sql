-- F-025 slice E, T-E1 and T-E2a (design 4 and 5.9, US-12; ADR-006 and ADR-012 amendments 2026-12-27).

-- 1. A request that used the reserve of a known device. It does not count for the limits of the number, so that a number gets at most
--    10 + 3 codes in 24 hours (AC-12.4).
ALTER TABLE login_code ADD COLUMN reserve boolean NOT NULL DEFAULT false;
-- the limit per number and network address (AC-12.2)
CREATE INDEX ix_login_code_mobile_address ON login_code (mobile_hash, address_hash, created_at);

-- 2. The devices on which a number logged in with success (AC-12.3). Technical data like login_session (class T, no society, no row-level
--    security): it is asked before anybody is logged in. The mark itself is on the device only; here are keyed hashes of the mark and of the
--    number. A row gives 3 more code requests a day for this one number and nothing else.
CREATE TABLE known_device (
    id             uuid         PRIMARY KEY,
    mark_hash      char(64)     NOT NULL CONSTRAINT uq_known_device_mark UNIQUE
                                CONSTRAINT ck_known_device_mark CHECK (mark_hash ~ '^[0-9a-f]{64}$'),
    mobile_hash    char(64)     NOT NULL CONSTRAINT ck_known_device_mobile CHECK (mobile_hash ~ '^[0-9a-f]{64}$'),
    -- whose devices are forgotten when somebody else changes his number or address, or his access ends
    person_id      uuid         NOT NULL CONSTRAINT fk_known_device_person REFERENCES person (id),
    client         varchar(10)  NOT NULL CONSTRAINT ck_known_device_client CHECK (client IN ('WEB', 'MOBILE')),
    -- the clock of the application (Clock), the same clock that decides whether the device is still known
    created_at     timestamptz  NOT NULL,
    last_login_at  timestamptz  NOT NULL
);
CREATE INDEX ix_known_device_person ON known_device (person_id, last_login_at DESC);
-- the purge
CREATE INDEX ix_known_device_last_login ON known_device (last_login_at);
GRANT SELECT, INSERT, UPDATE, DELETE ON known_device TO ${approle};

-- 3. Retention: no parameters, the age is fixed here; the setting hsp.auth.device-ttl may be shorter, never longer.
--    Caller: KnownDeviceStore.purge <- AuthCleanupJob.
CREATE FUNCTION hsp_rls.purge_known_devices() RETURNS integer
    LANGUAGE plpgsql VOLATILE SECURITY DEFINER
    SET search_path = pg_catalog, pg_temp
AS $$
DECLARE
    n integer;
BEGIN
    DELETE FROM public.known_device WHERE last_login_at < now() - interval '90 days';
    GET DIAGNOSTICS n = ROW_COUNT;
    RETURN n;
END
$$;
REVOKE ALL ON FUNCTION hsp_rls.purge_known_devices() FROM PUBLIC;
GRANT EXECUTE ON FUNCTION hsp_rls.purge_known_devices() TO ${approle};
