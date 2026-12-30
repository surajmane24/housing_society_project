-- F-025 slice A, T-A1 (design 4 and 5.3, US-2, B-045). Two technical tables (class T, ADR-012 amendment 2026-12-27) and two narrow functions.
-- Only com.hsp.notification.email.MailBudgetStore touches them. email_daily_count (V18) is no longer written; it stays because
-- hsp_rls.purge_old_notifications() names it.

-- 1. Mails handed to the mail server per day (Asia/Kolkata) and mail class. scope_id = the society, or the zero UUID for the whole installation.
--    A place is taken by one upsert before the mail is handed over, so two servers cannot both take the last one (AC-2.7).
CREATE TABLE mail_daily_count (
    day           date         NOT NULL,
    mail_class    varchar(8)   NOT NULL CONSTRAINT ck_mail_daily_count_class CHECK (mail_class IN ('LOGIN', 'ACCOUNT', 'OTHER')),
    scope_id      uuid         NOT NULL,
    sent          integer      NOT NULL CONSTRAINT ck_mail_daily_count_sent CHECK (sent >= 0),
    CONSTRAINT pk_mail_daily_count PRIMARY KEY (day, mail_class, scope_id)
);
-- No DELETE: the application cannot make a used place free by removing the row.
GRANT SELECT, INSERT, UPDATE ON mail_daily_count TO ${approle};

-- 2. One row for each code mailed to an address: "3 an hour" and "10 an hour", whoever asks (AC-2.5). Only a keyed hash, never the address.
CREATE TABLE mail_address_attempt (
    id            uuid         PRIMARY KEY,
    address_hash  char(64)     NOT NULL CONSTRAINT ck_mail_address_attempt_hash CHECK (address_hash ~ '^[0-9a-f]{64}$'),
    purpose       varchar(8)   NOT NULL CONSTRAINT ck_mail_address_attempt_purpose CHECK (purpose IN ('LOGIN', 'PROOF')),
    -- the clock of the application (Clock), the same clock that decides the hour
    created_at    timestamptz  NOT NULL
);
CREATE INDEX ix_mail_address_attempt_address ON mail_address_attempt (address_hash, purpose, created_at DESC);
-- the purge
CREATE INDEX ix_mail_address_attempt_time ON mail_address_attempt (created_at);
-- No UPDATE and no DELETE: a count can be neither changed nor taken back by the application.
GRANT SELECT, INSERT ON mail_address_attempt TO ${approle};

-- 3. How many societies share a daily limit (AC-2.6): a number only, no id. Caller: MailBudgetStore.activeSocieties <- MailBudget.
CREATE FUNCTION hsp_rls.active_society_count() RETURNS integer
    LANGUAGE sql STABLE SECURITY DEFINER
    SET search_path = pg_catalog, pg_temp
AS $$
    SELECT count(*)::integer FROM public.society WHERE deleted_at IS NULL
$$;
REVOKE ALL ON FUNCTION hsp_rls.active_society_count() FROM PUBLIC;
GRANT EXECUTE ON FUNCTION hsp_rls.active_society_count() TO ${approle};

-- 4. Retention: no parameters, the ages are fixed here, so no caller can remove rows that still count (one day, one hour).
--    Caller: MailBudgetStore.purge <- NotificationCleanupJob.
CREATE FUNCTION hsp_rls.purge_mail_counters() RETURNS integer
    LANGUAGE plpgsql VOLATILE SECURITY DEFINER
    SET search_path = pg_catalog, pg_temp
AS $$
DECLARE
    n integer;
    total integer := 0;
BEGIN
    DELETE FROM public.mail_daily_count WHERE day < current_date - 7;
    GET DIAGNOSTICS n = ROW_COUNT; total := total + n;
    DELETE FROM public.mail_address_attempt WHERE created_at < now() - interval '48 hours';
    GET DIAGNOSTICS n = ROW_COUNT; total := total + n;
    RETURN total;
END
$$;
REVOKE ALL ON FUNCTION hsp_rls.purge_mail_counters() FROM PUBLIC;
GRANT EXECUTE ON FUNCTION hsp_rls.purge_mail_counters() TO ${approle};
