-- P1 fix round, batch 4 (design 4, 5.3, 8.2; ADR-019): what a server needs that does not migrate itself, and the warnings to the operator.

-- 1. B-030: the running application compares the history with its own migrations and refuses to start when they differ. It can read the history, not change it.
GRANT SELECT ON flyway_schema_history TO ${approle};

-- 2. B-073: warning mails have a class of their own, so they never use a place of the login codes.
ALTER TABLE mail_daily_count DROP CONSTRAINT ck_mail_daily_count_class;
ALTER TABLE mail_daily_count ADD CONSTRAINT ck_mail_daily_count_class CHECK (mail_class IN ('LOGIN', 'ACCOUNT', 'OTHER', 'OPERATOR'));

-- 3. B-073: one row for each cause of a warning, so that two servers and a restart do not warn twice. A platform table like mail_daily_count: ids only, never a name,
--    a number, an address or a text, and no row-level security. Only com.hsp.common.ops.OperatorWarningStore touches it.
CREATE TABLE operator_warning (
    -- COMPLAINT_CLOCK:<complaint id>, MEMORY_HIGH:<server name>, MEMORY_RISING:<server name>
    cause          varchar(80)  PRIMARY KEY,
    kind           varchar(20)  NOT NULL CONSTRAINT ck_operator_warning_kind CHECK (kind IN ('COMPLAINT_CLOCK', 'MEMORY_HIGH', 'MEMORY_RISING')),
    society_id     uuid         NULL,
    subject_id     uuid         NULL,
    -- runs in a row that failed (COMPLAINT_CLOCK)
    fail_count     integer      NOT NULL DEFAULT 0 CONSTRAINT ck_operator_warning_fails CHECK (fail_count >= 0),
    first_seen_at  timestamptz  NOT NULL,
    last_seen_at   timestamptz  NOT NULL,
    last_sent_at   timestamptz  NULL,
    ended_at       timestamptz  NULL
);
GRANT SELECT, INSERT, UPDATE ON operator_warning TO ${approle};

-- 4. Retention: no parameters, the ages are fixed here. A row that nobody touched for 90 days belongs to a server that is gone.
--    Caller: OperatorWarningStore.purge <- AuthCleanupJob.
CREATE FUNCTION hsp_rls.purge_operator_warnings() RETURNS integer
    LANGUAGE plpgsql VOLATILE SECURITY DEFINER
    SET search_path = pg_catalog, pg_temp
AS $$
DECLARE
    n integer;
BEGIN
    DELETE FROM public.operator_warning WHERE ended_at < now() - interval '30 days' OR last_seen_at < now() - interval '90 days';
    GET DIAGNOSTICS n = ROW_COUNT;
    RETURN n;
END
$$;
REVOKE ALL ON FUNCTION hsp_rls.purge_operator_warnings() FROM PUBLIC;
GRANT EXECUTE ON FUNCTION hsp_rls.purge_operator_warnings() TO ${approle};
