-- F-024 rework round 1 (SEC-1, SEC-2). V12 is applied and never edited.

-- SEC-2: a keyed MAC (HSP_AUTH_HASH_KEY, computed by the application) over the identity of a session, and one that ties a
-- renewal token to its session. The database role of the application cannot produce either, so a session or token row written
-- or changed in the database is refused at renewal. Rows from before this migration have no seal and are refused (log in again).
ALTER TABLE login_session ADD COLUMN seal varchar(64) NULL;
ALTER TABLE refresh_token ADD COLUMN seal varchar(64) NULL;

-- SEC-1: no temporary tables for the application role: a TEMP table named like a real table would shadow it on a pooled
-- connection (pg_temp comes first in the search path). Run by Flyway as the owner, so the REVOKE is real, not a warning.
DO $$
BEGIN
    EXECUTE format('REVOKE TEMPORARY ON DATABASE %I FROM PUBLIC', current_database());
    EXECUTE format('REVOKE TEMPORARY ON DATABASE %I FROM %I', current_database(), '${approle}');
END
$$;
