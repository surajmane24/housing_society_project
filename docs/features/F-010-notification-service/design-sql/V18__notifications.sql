-- F-010 notification service (design section 4, ADR-016). Copy to backend/src/main/resources/db/migration/V18__notifications.sql.
-- Eight society tables with the standard column block (ADR-005), UNIQUE (id, society_id), composite foreign keys, row-level
-- security and grants in this file (ADR-012 rule 1), one technical table (email_daily_count, no society), one new person column,
-- and four narrow functions (ADR-012 rule 2 and 3). Every table gets a line in RlsInventoryIT.EXPECTED in the same commit.
-- Checked on a scratch PostgreSQL 16.16 (postgres:16.16-alpine) after V1 to V17, 2026-12-21 (design section 4.4).

-- 0. Person: confirmed e-mail address (US-6, D-17). Platform table: the person policies of V12 already cover the new column.
--    Person.setEmail clears it when the address changes (AC-6.5); a confirmed address always exists.
ALTER TABLE person ADD COLUMN email_confirmed_at timestamptz NULL;
ALTER TABLE person ADD CONSTRAINT ck_person_email_confirmed CHECK (email_confirmed_at IS NULL OR email IS NOT NULL);

-- 1. Society notification settings: at most one live row per society; no row = the defaults (AC-11.1)
CREATE TABLE society_notification_settings (
    id                        uuid            PRIMARY KEY,
    society_id                uuid            NOT NULL CHECK (society_id <> '00000000-0000-0000-0000-000000000000')
                                              REFERENCES society (id),
    created_at                timestamptz     NOT NULL,
    created_by                varchar(64)     NOT NULL,
    updated_at                timestamptz     NOT NULL,
    updated_by                varchar(64)     NOT NULL,
    deleted_at                timestamptz     NULL,
    deleted_by                varchar(64)     NULL,
    version                   bigint          NOT NULL DEFAULT 0,
    auto_dues_reminders       boolean         NOT NULL DEFAULT false,
    due_soon_days             smallint        NOT NULL DEFAULT 3,
    overdue_repeat_days       smallint        NOT NULL DEFAULT 7,
    tenants_included          boolean         NOT NULL DEFAULT true,
    resident_bill_payment     boolean         NOT NULL DEFAULT true,
    CONSTRAINT ck_society_notification_settings_due_soon CHECK (due_soon_days BETWEEN 1 AND 15),
    CONSTRAINT ck_society_notification_settings_overdue CHECK (overdue_repeat_days BETWEEN 3 AND 30),
    CONSTRAINT uq_society_notification_settings_id_society UNIQUE (id, society_id)
);
CREATE UNIQUE INDEX ux_society_notification_settings ON society_notification_settings (society_id) WHERE deleted_at IS NULL;

-- 2. Notification request: the outbox row a feature writes in ITS OWN transaction (D-1). Same type and request key = same request
--    (BR-2): the insert uses ON CONFLICT DO NOTHING on ux_notification_request_key, so a repeat never breaks the caller's transaction.
CREATE TABLE notification_request (
    id                        uuid            PRIMARY KEY,
    society_id                uuid            NOT NULL CHECK (society_id <> '00000000-0000-0000-0000-000000000000')
                                              REFERENCES society (id),
    created_at                timestamptz     NOT NULL,
    created_by                varchar(64)     NOT NULL,
    updated_at                timestamptz     NOT NULL,
    updated_by                varchar(64)     NOT NULL,
    deleted_at                timestamptz     NULL,
    deleted_by                varchar(64)     NULL,
    version                   bigint          NOT NULL DEFAULT 0,
    type                      varchar(40)     NOT NULL,
    request_key               varchar(120)    NOT NULL,
    priority                  varchar(10)     NOT NULL,
    source_kind               varchar(30)     NULL,
    source_id                 uuid            NULL,
    flat_id                   uuid            NULL,
    recipient_rule            jsonb           NOT NULL,
    placeholder_values        jsonb           NOT NULL DEFAULT '{}'::jsonb,
    transient_values          boolean         NOT NULL DEFAULT false,
    not_before                timestamptz     NOT NULL,
    requested_by_member_id    uuid            NULL,
    status                    varchar(10)     NOT NULL DEFAULT 'PENDING',
    recipient_count           integer         NULL,
    failure_code              varchar(40)     NULL,
    processed_at              timestamptz     NULL,
    CONSTRAINT fk_notification_request_flat FOREIGN KEY (flat_id, society_id) REFERENCES flat (id, society_id),
    CONSTRAINT fk_notification_request_member FOREIGN KEY (requested_by_member_id, society_id) REFERENCES society_member (id, society_id),
    CONSTRAINT ck_notification_request_type CHECK (type ~ '^[A-Z][A-Z0-9_]{1,39}$'),
    CONSTRAINT ck_notification_request_key CHECK (request_key ~ '^[A-Za-z0-9:._-]{1,120}$'),
    CONSTRAINT ck_notification_request_priority CHECK (priority IN ('NORMAL', 'URGENT')),
    CONSTRAINT ck_notification_request_source CHECK ((source_kind IS NULL) = (source_id IS NULL)
                                                     AND (source_kind IS NULL OR source_kind ~ '^[A-Z][A-Z0-9_]{1,29}$')),
    CONSTRAINT ck_notification_request_rule CHECK (jsonb_typeof(recipient_rule) = 'object' AND recipient_rule ? 'kind'),
    CONSTRAINT ck_notification_request_values CHECK (jsonb_typeof(placeholder_values) = 'object'),
    CONSTRAINT ck_notification_request_status CHECK (
        (status = 'PENDING' AND processed_at IS NULL AND recipient_count IS NULL AND failure_code IS NULL)
        OR (status = 'DONE' AND processed_at IS NOT NULL AND recipient_count >= 0 AND failure_code IS NULL)
        OR (status = 'FAILED' AND processed_at IS NOT NULL AND failure_code IS NOT NULL)),
    CONSTRAINT uq_notification_request_id_society UNIQUE (id, society_id)
);
CREATE UNIQUE INDEX ux_notification_request_key ON notification_request (society_id, type, request_key);
CREATE INDEX ix_notification_request_pending ON notification_request (society_id, not_before, created_at) WHERE status = 'PENDING';
CREATE INDEX ix_notification_request_flat ON notification_request (flat_id, created_at DESC) WHERE flat_id IS NOT NULL;
CREATE INDEX ix_notification_request_requester ON notification_request (requested_by_member_id, type, created_at DESC)
    WHERE requested_by_member_id IS NOT NULL;

-- 3. Notification: one per Recipient and request (AC-1.3: ux_notification_recipient is the second guard). Title and body as
--    made for the Inbox item, in the Recipient's language at creation (E-13). Kept 90 days (the log, BR-16).
CREATE TABLE notification (
    id                        uuid            PRIMARY KEY,
    society_id                uuid            NOT NULL CHECK (society_id <> '00000000-0000-0000-0000-000000000000')
                                              REFERENCES society (id),
    created_at                timestamptz     NOT NULL,
    created_by                varchar(64)     NOT NULL,
    updated_at                timestamptz     NOT NULL,
    updated_by                varchar(64)     NOT NULL,
    deleted_at                timestamptz     NULL,
    deleted_by                varchar(64)     NULL,
    version                   bigint          NOT NULL DEFAULT 0,
    request_id                uuid            NOT NULL,
    type                      varchar(40)     NOT NULL,
    category                  varchar(40)     NOT NULL,
    priority                  varchar(10)     NOT NULL,
    recipient_member_id       uuid            NOT NULL,
    flat_id                   uuid            NULL,
    source_kind               varchar(30)     NULL,
    source_id                 uuid            NULL,
    language                  varchar(5)      NOT NULL,
    title                     varchar(300)    NOT NULL,
    body                      varchar(4000)   NOT NULL,
    CONSTRAINT fk_notification_request FOREIGN KEY (request_id, society_id) REFERENCES notification_request (id, society_id) ON DELETE CASCADE,
    CONSTRAINT fk_notification_member FOREIGN KEY (recipient_member_id, society_id) REFERENCES society_member (id, society_id),
    CONSTRAINT fk_notification_flat FOREIGN KEY (flat_id, society_id) REFERENCES flat (id, society_id),
    CONSTRAINT ck_notification_category CHECK (category ~ '^[A-Z][A-Z0-9_]{1,39}$'),
    CONSTRAINT ck_notification_priority CHECK (priority IN ('NORMAL', 'URGENT')),
    CONSTRAINT ck_notification_language CHECK (language IN ('en', 'hi', 'mr')),
    CONSTRAINT ck_notification_source CHECK ((source_kind IS NULL) = (source_id IS NULL)),
    CONSTRAINT uq_notification_id_society UNIQUE (id, society_id)
);
CREATE UNIQUE INDEX ux_notification_recipient ON notification (request_id, recipient_member_id);
CREATE INDEX ix_notification_log ON notification (society_id, created_at DESC, id DESC);
CREATE INDEX ix_notification_flat ON notification (flat_id, created_at DESC) WHERE flat_id IS NOT NULL;
CREATE INDEX ix_notification_recipient ON notification (recipient_member_id, type, created_at DESC);

-- 4. Inbox item: the in-app copy (BR-3). Own text, kept 12 months (BR-16); its Notification goes after 90 days (SET NULL).
CREATE TABLE inbox_item (
    id                        uuid            PRIMARY KEY,
    society_id                uuid            NOT NULL CHECK (society_id <> '00000000-0000-0000-0000-000000000000')
                                              REFERENCES society (id),
    created_at                timestamptz     NOT NULL,
    created_by                varchar(64)     NOT NULL,
    updated_at                timestamptz     NOT NULL,
    updated_by                varchar(64)     NOT NULL,
    deleted_at                timestamptz     NULL,
    deleted_by                varchar(64)     NULL,
    version                   bigint          NOT NULL DEFAULT 0,
    notification_id           uuid            NULL,
    recipient_member_id       uuid            NOT NULL,
    type                      varchar(40)     NOT NULL,
    category                  varchar(40)     NOT NULL,
    flat_id                   uuid            NULL,
    source_kind               varchar(30)     NULL,
    source_id                 uuid            NULL,
    title                     varchar(300)    NOT NULL,
    body                      varchar(4000)   NOT NULL,
    read_at                   timestamptz     NULL,
    CONSTRAINT fk_inbox_item_notification FOREIGN KEY (notification_id, society_id) REFERENCES notification (id, society_id)
        ON DELETE SET NULL (notification_id),
    CONSTRAINT fk_inbox_item_member FOREIGN KEY (recipient_member_id, society_id) REFERENCES society_member (id, society_id),
    CONSTRAINT fk_inbox_item_flat FOREIGN KEY (flat_id, society_id) REFERENCES flat (id, society_id),
    CONSTRAINT ck_inbox_item_source CHECK ((source_kind IS NULL) = (source_id IS NULL)),
    CONSTRAINT uq_inbox_item_id_society UNIQUE (id, society_id)
);
CREATE UNIQUE INDEX ux_inbox_item_notification ON inbox_item (notification_id) WHERE notification_id IS NOT NULL;
CREATE INDEX ix_inbox_item_list ON inbox_item (recipient_member_id, created_at DESC, id DESC) WHERE deleted_at IS NULL;
CREATE INDEX ix_inbox_item_unread ON inbox_item (recipient_member_id) WHERE read_at IS NULL AND deleted_at IS NULL;

-- 5. Delivery: one Notification on one external Channel (at most one per Channel). claimed_until = a worker holds it (D-2).
CREATE TABLE delivery (
    id                        uuid            PRIMARY KEY,
    society_id                uuid            NOT NULL CHECK (society_id <> '00000000-0000-0000-0000-000000000000')
                                              REFERENCES society (id),
    created_at                timestamptz     NOT NULL,
    created_by                varchar(64)     NOT NULL,
    updated_at                timestamptz     NOT NULL,
    updated_by                varchar(64)     NOT NULL,
    deleted_at                timestamptz     NULL,
    deleted_by                varchar(64)     NULL,
    version                   bigint          NOT NULL DEFAULT 0,
    notification_id           uuid            NOT NULL,
    recipient_member_id       uuid            NOT NULL,
    channel                   varchar(10)     NOT NULL,
    priority                  varchar(10)     NOT NULL,
    status                    varchar(10)     NOT NULL,
    reason                    varchar(30)     NULL,
    title                     varchar(300)    NULL,
    body                      varchar(8000)   NULL,
    address_masked            varchar(260)    NULL,
    next_attempt_at           timestamptz     NULL,
    claimed_until             timestamptz     NULL,
    attempt_count             smallint        NOT NULL DEFAULT 0,
    sent_at                   timestamptz     NULL,
    finished_at               timestamptz     NULL,
    CONSTRAINT fk_delivery_notification FOREIGN KEY (notification_id, society_id) REFERENCES notification (id, society_id) ON DELETE CASCADE,
    CONSTRAINT fk_delivery_member FOREIGN KEY (recipient_member_id, society_id) REFERENCES society_member (id, society_id),
    CONSTRAINT ck_delivery_channel CHECK (channel IN ('PUSH', 'EMAIL', 'SMS', 'WHATSAPP')),
    CONSTRAINT ck_delivery_priority CHECK (priority IN ('NORMAL', 'URGENT')),
    CONSTRAINT ck_delivery_status CHECK (status IN ('QUEUED', 'HELD', 'SENT', 'FAILED', 'SKIPPED')),
    CONSTRAINT ck_delivery_reason CHECK ((status IN ('FAILED', 'SKIPPED')) = (reason IS NOT NULL)
                                         AND (reason IS NULL OR reason ~ '^[A-Z][A-Z0-9_]{1,29}$')),
    CONSTRAINT ck_delivery_waiting CHECK ((status IN ('QUEUED', 'HELD')) = (next_attempt_at IS NOT NULL)),
    CONSTRAINT ck_delivery_claim CHECK (claimed_until IS NULL OR status IN ('QUEUED', 'HELD')),
    CONSTRAINT ck_delivery_sent CHECK ((status = 'SENT') = (sent_at IS NOT NULL)),
    CONSTRAINT ck_delivery_finished CHECK ((status IN ('SENT', 'FAILED', 'SKIPPED')) = (finished_at IS NOT NULL)),
    CONSTRAINT ck_delivery_attempts CHECK (attempt_count BETWEEN 0 AND 10),
    CONSTRAINT uq_delivery_id_society UNIQUE (id, society_id)
);
CREATE UNIQUE INDEX ux_delivery_channel ON delivery (notification_id, channel);
CREATE INDEX ix_delivery_due ON delivery (society_id, next_attempt_at) WHERE status IN ('QUEUED', 'HELD');
CREATE INDEX ix_delivery_push_hour ON delivery (recipient_member_id, sent_at)
    WHERE channel = 'PUSH' AND status = 'SENT' AND priority = 'NORMAL';

-- 6. Delivery attempt: time, result, reason code; never a text, an address or a token (AC-8.7)
CREATE TABLE delivery_attempt (
    id                        uuid            PRIMARY KEY,
    society_id                uuid            NOT NULL CHECK (society_id <> '00000000-0000-0000-0000-000000000000')
                                              REFERENCES society (id),
    created_at                timestamptz     NOT NULL,
    created_by                varchar(64)     NOT NULL,
    updated_at                timestamptz     NOT NULL,
    updated_by                varchar(64)     NOT NULL,
    deleted_at                timestamptz     NULL,
    deleted_by                varchar(64)     NULL,
    version                   bigint          NOT NULL DEFAULT 0,
    delivery_id               uuid            NOT NULL,
    device_registration_id    uuid            NULL,
    started_at                timestamptz     NOT NULL,
    finished_at               timestamptz     NULL,
    result                    varchar(20)     NULL,
    reason                    varchar(30)     NULL,
    CONSTRAINT fk_delivery_attempt_delivery FOREIGN KEY (delivery_id, society_id) REFERENCES delivery (id, society_id) ON DELETE CASCADE,
    CONSTRAINT ck_delivery_attempt_result CHECK (result IS NULL
        OR result IN ('ACCEPTED', 'TEMPORARY_FAILURE', 'PERMANENT_FAILURE', 'NOT_SENT', 'INTERRUPTED')),
    CONSTRAINT ck_delivery_attempt_finished CHECK ((result IS NULL) = (finished_at IS NULL)),
    CONSTRAINT ck_delivery_attempt_reason CHECK (reason IS NULL OR reason ~ '^[A-Z][A-Z0-9_]{1,29}$'),
    CONSTRAINT uq_delivery_attempt_id_society UNIQUE (id, society_id)
);
CREATE INDEX ix_delivery_attempt_delivery ON delivery_attempt (delivery_id, started_at);

-- 7. Preference: a person's switch per Category and external Channel in this society. No row = On (AC-9.4).
CREATE TABLE notification_preference (
    id                        uuid            PRIMARY KEY,
    society_id                uuid            NOT NULL CHECK (society_id <> '00000000-0000-0000-0000-000000000000')
                                              REFERENCES society (id),
    created_at                timestamptz     NOT NULL,
    created_by                varchar(64)     NOT NULL,
    updated_at                timestamptz     NOT NULL,
    updated_by                varchar(64)     NOT NULL,
    deleted_at                timestamptz     NULL,
    deleted_by                varchar(64)     NULL,
    version                   bigint          NOT NULL DEFAULT 0,
    member_id                 uuid            NOT NULL,
    category                  varchar(40)     NOT NULL,
    channel                   varchar(10)     NOT NULL,
    enabled                   boolean         NOT NULL,
    CONSTRAINT fk_notification_preference_member FOREIGN KEY (member_id, society_id) REFERENCES society_member (id, society_id),
    CONSTRAINT ck_notification_preference_category CHECK (category ~ '^[A-Z][A-Z0-9_]{1,39}$'),
    CONSTRAINT ck_notification_preference_channel CHECK (channel IN ('PUSH', 'EMAIL', 'SMS', 'WHATSAPP')),
    CONSTRAINT uq_notification_preference_id_society UNIQUE (id, society_id)
);
CREATE UNIQUE INDEX ux_notification_preference ON notification_preference (member_id, category, channel) WHERE deleted_at IS NULL;

-- 8. Device registration: one installed phone app logged in as one person in one society (US-7). Not a JPA entity: only
--    DeviceStore touches it, rows are really deleted (logout, AC-7.4); the push token is secret-like and never leaves the server.
CREATE TABLE device_registration (
    id                        uuid            PRIMARY KEY,
    society_id                uuid            NOT NULL CHECK (society_id <> '00000000-0000-0000-0000-000000000000')
                                              REFERENCES society (id),
    member_id                 uuid            NOT NULL,
    session_id                uuid            NOT NULL REFERENCES login_session (id) ON DELETE CASCADE,
    installation_id           uuid            NOT NULL,
    platform                  varchar(10)     NOT NULL,
    provider                  varchar(10)     NOT NULL,
    push_token                varchar(512)    NOT NULL,
    push_token_hash           char(64)        NOT NULL,
    app_language              varchar(5)      NOT NULL,
    created_at                timestamptz     NOT NULL,
    last_seen_at              timestamptz     NOT NULL,
    CONSTRAINT fk_device_registration_member FOREIGN KEY (member_id, society_id) REFERENCES society_member (id, society_id),
    CONSTRAINT ck_device_registration_platform CHECK (platform IN ('ANDROID', 'IOS')),
    CONSTRAINT ck_device_registration_provider CHECK (provider IN ('FCM', 'APNS')),
    CONSTRAINT ck_device_registration_pair CHECK ((platform = 'ANDROID' AND provider = 'FCM') OR (platform = 'IOS' AND provider = 'APNS')),
    CONSTRAINT ck_device_registration_hash CHECK (push_token_hash ~ '^[0-9a-f]{64}$'),
    CONSTRAINT ck_device_registration_language CHECK (app_language IN ('en', 'hi', 'mr')),
    CONSTRAINT uq_device_registration_id_society UNIQUE (id, society_id)
);
CREATE UNIQUE INDEX ux_device_registration_installation ON device_registration (society_id, installation_id);
CREATE UNIQUE INDEX ux_device_registration_token ON device_registration (society_id, push_token_hash);
CREATE INDEX ix_device_registration_member ON device_registration (member_id, created_at);
CREATE INDEX ix_device_registration_session ON device_registration (session_id);

-- 9. E-mail confirmation code (US-6): the code only as a keyed MAC over the row id and the code (HmacHasher), as login_code
CREATE TABLE email_confirmation (
    id                        uuid            PRIMARY KEY,
    society_id                uuid            NOT NULL CHECK (society_id <> '00000000-0000-0000-0000-000000000000')
                                              REFERENCES society (id),
    created_at                timestamptz     NOT NULL,
    created_by                varchar(64)     NOT NULL,
    updated_at                timestamptz     NOT NULL,
    updated_by                varchar(64)     NOT NULL,
    deleted_at                timestamptz     NULL,
    deleted_by                varchar(64)     NULL,
    version                   bigint          NOT NULL DEFAULT 0,
    member_id                 uuid            NOT NULL,
    person_id                 uuid            NOT NULL REFERENCES person (id),
    address_hash              char(64)        NOT NULL,
    code_hash                 char(64)        NOT NULL,
    valid_until               timestamptz     NOT NULL,
    wrong_tries               smallint        NOT NULL DEFAULT 0,
    used_at                   timestamptz     NULL,
    CONSTRAINT fk_email_confirmation_member FOREIGN KEY (member_id, society_id) REFERENCES society_member (id, society_id),
    CONSTRAINT ck_email_confirmation_tries CHECK (wrong_tries BETWEEN 0 AND 5),
    CONSTRAINT ck_email_confirmation_hashes CHECK (address_hash ~ '^[0-9a-f]{64}$' AND code_hash ~ '^[0-9a-f]{64}$'),
    CONSTRAINT uq_email_confirmation_id_society UNIQUE (id, society_id)
);
CREATE INDEX ix_email_confirmation_member ON email_confirmation (member_id, created_at DESC);

-- 10. Technical table (class T): e-mails handed to the mail server per day, for the whole installation (AC-18.6). No society,
--     no policy; only NotificationStore touches it (one upsert per e-mail).
CREATE TABLE email_daily_count (
    day                       date            PRIMARY KEY,
    sent                      integer         NOT NULL DEFAULT 0 CHECK (sent >= 0)
);

-- 11. Row-level security and privileges (ADR-012 rule 1)
ALTER TABLE society_notification_settings ENABLE ROW LEVEL SECURITY;
CREATE POLICY society_isolation ON society_notification_settings FOR ALL TO PUBLIC
    USING (society_id = (SELECT hsp_rls.current_society())) WITH CHECK (society_id = (SELECT hsp_rls.current_society()));
ALTER TABLE notification_request ENABLE ROW LEVEL SECURITY;
CREATE POLICY society_isolation ON notification_request FOR ALL TO PUBLIC
    USING (society_id = (SELECT hsp_rls.current_society())) WITH CHECK (society_id = (SELECT hsp_rls.current_society()));
ALTER TABLE notification ENABLE ROW LEVEL SECURITY;
CREATE POLICY society_isolation ON notification FOR ALL TO PUBLIC
    USING (society_id = (SELECT hsp_rls.current_society())) WITH CHECK (society_id = (SELECT hsp_rls.current_society()));
ALTER TABLE inbox_item ENABLE ROW LEVEL SECURITY;
CREATE POLICY society_isolation ON inbox_item FOR ALL TO PUBLIC
    USING (society_id = (SELECT hsp_rls.current_society())) WITH CHECK (society_id = (SELECT hsp_rls.current_society()));
ALTER TABLE delivery ENABLE ROW LEVEL SECURITY;
CREATE POLICY society_isolation ON delivery FOR ALL TO PUBLIC
    USING (society_id = (SELECT hsp_rls.current_society())) WITH CHECK (society_id = (SELECT hsp_rls.current_society()));
ALTER TABLE delivery_attempt ENABLE ROW LEVEL SECURITY;
CREATE POLICY society_isolation ON delivery_attempt FOR ALL TO PUBLIC
    USING (society_id = (SELECT hsp_rls.current_society())) WITH CHECK (society_id = (SELECT hsp_rls.current_society()));
ALTER TABLE notification_preference ENABLE ROW LEVEL SECURITY;
CREATE POLICY society_isolation ON notification_preference FOR ALL TO PUBLIC
    USING (society_id = (SELECT hsp_rls.current_society())) WITH CHECK (society_id = (SELECT hsp_rls.current_society()));
ALTER TABLE device_registration ENABLE ROW LEVEL SECURITY;
CREATE POLICY society_isolation ON device_registration FOR ALL TO PUBLIC
    USING (society_id = (SELECT hsp_rls.current_society())) WITH CHECK (society_id = (SELECT hsp_rls.current_society()));
ALTER TABLE email_confirmation ENABLE ROW LEVEL SECURITY;
CREATE POLICY society_isolation ON email_confirmation FOR ALL TO PUBLIC
    USING (society_id = (SELECT hsp_rls.current_society())) WITH CHECK (society_id = (SELECT hsp_rls.current_society()));

GRANT SELECT, INSERT, UPDATE ON society_notification_settings, notification_request, notification, inbox_item, delivery,
    delivery_attempt, notification_preference, email_confirmation TO ${approle};
GRANT SELECT, INSERT, UPDATE, DELETE ON device_registration TO ${approle};
GRANT SELECT, INSERT, UPDATE ON email_daily_count TO ${approle};

-- 12. Narrow functions (ADR-012 rules 2 and 3): ids or counts only, fixed search_path, one Java caller each (GuardRails)

-- Societies with a request to process or a Delivery to send now. Caller: NotificationStore.societiesWithWork ← NotificationWorker.
CREATE FUNCTION hsp_rls.societies_with_notification_work() RETURNS SETOF uuid
    LANGUAGE sql STABLE SECURITY DEFINER
    SET search_path = pg_catalog, pg_temp
AS $$
    SELECT r.society_id FROM public.notification_request r
     WHERE r.status = 'PENDING' AND r.not_before <= now()
    UNION
    SELECT d.society_id FROM public.delivery d
     WHERE d.status IN ('QUEUED', 'HELD') AND d.next_attempt_at <= now()
       AND (d.claimed_until IS NULL OR d.claimed_until < now())
$$;
REVOKE ALL ON FUNCTION hsp_rls.societies_with_notification_work() FROM PUBLIC;
GRANT EXECUTE ON FUNCTION hsp_rls.societies_with_notification_work() TO ${approle};

-- Societies with automatic dues reminders On. Caller: BillingSocietyStore.societiesWithAutoDuesReminders ← DuesReminderJob.
CREATE FUNCTION hsp_rls.societies_with_auto_dues_reminders() RETURNS SETOF uuid
    LANGUAGE sql STABLE SECURITY DEFINER
    SET search_path = pg_catalog, pg_temp
AS $$
    SELECT n.society_id
      FROM public.society_notification_settings n
      JOIN public.society s ON s.id = n.society_id
     WHERE n.auto_dues_reminders AND n.deleted_at IS NULL AND s.deleted_at IS NULL
     ORDER BY n.society_id
$$;
REVOKE ALL ON FUNCTION hsp_rls.societies_with_auto_dues_reminders() FROM PUBLIC;
GRANT EXECUTE ON FUNCTION hsp_rls.societies_with_auto_dues_reminders() TO ${approle};

-- Retention (BR-16, AC-4.10, AC-13.5, AC-18.4): no parameters, the ages are fixed here, so a caller cannot remove newer rows.
-- Requests older than 90 days take their Notifications, Deliveries and attempts with them (ON DELETE CASCADE); Inbox items
-- stay 12 months. Caller: NotificationStore.purgeOld ← NotificationCleanupJob. Returns the number of rows removed directly.
CREATE FUNCTION hsp_rls.purge_old_notifications() RETURNS integer
    LANGUAGE plpgsql VOLATILE SECURITY DEFINER
    SET search_path = pg_catalog, pg_temp
AS $$
DECLARE
    total integer := 0;
    n integer;
BEGIN
    DELETE FROM public.inbox_item WHERE created_at < now() - interval '12 months';
    GET DIAGNOSTICS n = ROW_COUNT; total := total + n;
    DELETE FROM public.notification_request WHERE created_at < now() - interval '90 days' AND status <> 'PENDING';
    GET DIAGNOSTICS n = ROW_COUNT; total := total + n;
    DELETE FROM public.email_confirmation WHERE created_at < now() - interval '2 days';
    GET DIAGNOSTICS n = ROW_COUNT; total := total + n;
    DELETE FROM public.device_registration WHERE last_seen_at < now() - interval '60 days';
    GET DIAGNOSTICS n = ROW_COUNT; total := total + n;
    DELETE FROM public.email_daily_count WHERE day < current_date - 7;
    GET DIAGNOSTICS n = ROW_COUNT; total := total + n;
    RETURN total;
END
$$;
REVOKE ALL ON FUNCTION hsp_rls.purge_old_notifications() FROM PUBLIC;
GRANT EXECUTE ON FUNCTION hsp_rls.purge_old_notifications() TO ${approle};

-- A phone that logs in to another society releases its push token there (AC-7.4, E-8): the same token may not stay registered
-- for a person of another society. Needs a bound society; removes only rows of OTHER societies with this token hash.
-- Caller: DeviceStore.releaseTokenElsewhere ← DeviceRegistrationService.register.
CREATE FUNCTION hsp_rls.release_push_token(p_token_hash text) RETURNS integer
    LANGUAGE plpgsql VOLATILE SECURITY DEFINER
    SET search_path = pg_catalog, pg_temp
AS $$
DECLARE
    bound uuid := hsp_rls.current_society();
    n integer;
BEGIN
    IF bound IS NULL THEN
        RAISE EXCEPTION 'no society is bound' USING ERRCODE = '42501';
    END IF;
    IF p_token_hash IS NULL OR p_token_hash !~ '^[0-9a-f]{64}$' THEN
        RAISE EXCEPTION 'not a token hash' USING ERRCODE = '22023';
    END IF;
    DELETE FROM public.device_registration WHERE push_token_hash = p_token_hash AND society_id <> bound;
    GET DIAGNOSTICS n = ROW_COUNT;
    RETURN n;
END
$$;
REVOKE ALL ON FUNCTION hsp_rls.release_push_token(text) FROM PUBLIC;
GRANT EXECUTE ON FUNCTION hsp_rls.release_push_token(text) TO ${approle};
