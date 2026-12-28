-- P1 fix round, batch 6 (design 5; ADR-016 and ADR-012 amendments 2026-12-28): what HSP writes when a login address or number changes.

-- 1. B-091: the message to the mailbox a person had has places of its own (class CHANGED), so nobody can use them up with other account mails.
ALTER TABLE mail_daily_count DROP CONSTRAINT ck_mail_daily_count_class;
ALTER TABLE mail_daily_count ADD CONSTRAINT ck_mail_daily_count_class CHECK (mail_class IN ('LOGIN', 'ACCOUNT', 'OTHER', 'OPERATOR', 'CHANGED'));

-- 2. B-091: such a message that found no place waits here for the next day. Its address exists nowhere else, because the person has another one now.
--    The only place where an address of a message is stored: one row per waiting Delivery, removed in the transaction that ends the Delivery, and by
--    the purge below after 3 days at most (D-27). Not a JPA entity; only com.hsp.notification.store.NotificationStore touches it. Never in a log.
CREATE TABLE held_mail (
    id            uuid          PRIMARY KEY,
    society_id    uuid          NOT NULL CHECK (society_id <> '00000000-0000-0000-0000-000000000000')
                                REFERENCES society (id),
    delivery_id   uuid          NOT NULL,
    to_address    varchar(254)  NOT NULL,
    send_after    timestamptz   NOT NULL,
    -- the clock of the application (Clock): when it first found no place, the start of the 3 days
    created_at    timestamptz   NOT NULL,
    CONSTRAINT uq_held_mail_delivery UNIQUE (delivery_id),
    CONSTRAINT fk_held_mail_delivery FOREIGN KEY (delivery_id, society_id) REFERENCES delivery (id, society_id) ON DELETE CASCADE
);
-- the purge
CREATE INDEX ix_held_mail_time ON held_mail (created_at);

ALTER TABLE held_mail ENABLE ROW LEVEL SECURITY;
CREATE POLICY society_isolation ON held_mail FOR ALL TO PUBLIC
    USING (society_id = (SELECT hsp_rls.current_society())) WITH CHECK (society_id = (SELECT hsp_rls.current_society()));
-- Only the time can be changed: neither the address nor the Delivery it belongs to.
GRANT SELECT, INSERT, DELETE ON held_mail TO ${approle};
GRANT UPDATE (send_after) ON held_mail TO ${approle};

-- 3. Retention: no parameters, the age is fixed here. A Delivery that a server holds at this moment is left to it.
--    Caller: NotificationStore.purgeHeldMail <- NotificationCleanupJob.
CREATE FUNCTION hsp_rls.purge_held_mail() RETURNS integer
    LANGUAGE plpgsql VOLATILE SECURITY DEFINER
    SET search_path = pg_catalog, pg_temp
AS $$
DECLARE
    ids uuid[];
    n integer;
BEGIN
    SELECT array_agg(x.id) INTO ids FROM (
        SELECT d.id FROM public.delivery d JOIN public.held_mail h ON h.delivery_id = d.id
         WHERE h.created_at < now() - interval '3 days' AND d.claimed_until IS NULL
           FOR UPDATE OF d SKIP LOCKED) x;
    IF ids IS NULL THEN
        RETURN 0;
    END IF;
    UPDATE public.delivery SET status = 'SKIPPED', reason = 'DAILY_EMAIL_LIMIT', next_attempt_at = NULL, finished_at = now(),
           updated_at = now(), updated_by = 'system', version = version + 1
     WHERE id = ANY (ids) AND status IN ('QUEUED', 'HELD');
    DELETE FROM public.held_mail WHERE delivery_id = ANY (ids);
    GET DIAGNOSTICS n = ROW_COUNT;
    RETURN n;
END
$$;
REVOKE ALL ON FUNCTION hsp_rls.purge_held_mail() FROM PUBLIC;
GRANT EXECUTE ON FUNCTION hsp_rls.purge_held_mail() TO ${approle};

-- 4. B-097: the code mail names the person only at an address he confirmed, so the function of V30 also says whether he did. Everything else is unchanged.
--    Caller: AccessDirectory.findForLogin <- LoginCodeResolver, LoginCodeService, OperatorPasses.
DROP FUNCTION hsp_rls.login_by_mobile(text, timestamptz);
CREATE FUNCTION hsp_rls.login_by_mobile(p_mobile text, p_now timestamptz)
    RETURNS TABLE (person_id uuid, member_id uuid, society_id uuid, roles varchar[], status varchar,
                   person_name varchar, language varchar, email varchar, email_confirmed boolean, society_name varchar)
    LANGUAGE sql STABLE SECURITY DEFINER
    SET search_path = pg_catalog, pg_temp
AS $$
    SELECT p.id, m.id, m.society_id, m.roles, m.status, p.name, p.language, p.email, p.email_confirmed_at IS NOT NULL, s.name
    FROM public.society_member m
    JOIN public.person p ON p.id = m.person_id
    JOIN public.society s ON s.id = m.society_id
    WHERE m.deleted_at IS NULL AND p.deleted_at IS NULL AND s.deleted_at IS NULL
      AND (m.status = 'ACTIVE' OR (m.status = 'INVITED' AND m.invite_expires_at > p_now))
      AND p.mobile = p_mobile
$$;
REVOKE ALL ON FUNCTION hsp_rls.login_by_mobile(text, timestamptz) FROM PUBLIC;
GRANT EXECUTE ON FUNCTION hsp_rls.login_by_mobile(text, timestamptz) TO ${approle};

-- 5. B-096: what the record of actions says about one member of the own society, for "who has to be told". The application cannot read audit_log (V12), so two
--    narrow questions: did he have one of these roles at any moment since a time; and which changes of his login address or number did others make since then.
--    No address, no number, no hash and no other detail of a row. Without a bound society both give nothing.
--    Caller: AuditTrail <- com.hsp.account.service.AddressChangeMessages.
CREATE FUNCTION hsp_rls.member_had_role_since(p_member uuid, p_roles text[], p_since timestamptz) RETURNS boolean
    LANGUAGE sql STABLE SECURITY DEFINER
    SET search_path = pg_catalog, pg_temp
AS $$
    SELECT EXISTS (
        SELECT 1 FROM public.audit_log a
         WHERE a.society_id = (SELECT hsp_rls.current_society()) AND a.target_type = 'member' AND a.target_id = p_member
           AND a.action = 'ROLES_CHANGED' AND a.occurred_at >= p_since
           AND (a.detail -> 'from' ?| p_roles OR a.detail -> 'to' ?| p_roles))
$$;
REVOKE ALL ON FUNCTION hsp_rls.member_had_role_since(uuid, text[], timestamptz) FROM PUBLIC;
GRANT EXECUTE ON FUNCTION hsp_rls.member_had_role_since(uuid, text[], timestamptz) TO ${approle};

-- by_member is null when the platform operator did it (then by_operator is true); his change of a number has no society in its row.
CREATE FUNCTION hsp_rls.login_changes_by_others(p_member uuid, p_since timestamptz)
    RETURNS TABLE (change_id uuid, of_number boolean, by_member uuid, by_operator boolean)
    LANGUAGE sql STABLE SECURITY DEFINER
    SET search_path = pg_catalog, pg_temp
AS $$
    SELECT a.id, a.action = 'MOBILE_CHANGED', actor.id, a.actor = 'operator'
      FROM public.society_member m
      JOIN public.audit_log a
        ON (a.action IN ('EMAIL_SET', 'EMAIL_CHANGED') AND a.target_type = 'member' AND a.target_id = m.id
            AND a.society_id = m.society_id AND a.detail ->> 'path' IN ('ADMIN', 'OPERATOR'))
        OR (a.action = 'MOBILE_CHANGED' AND a.target_type = 'person' AND a.target_id = m.person_id
            AND (a.society_id = m.society_id OR a.society_id IS NULL AND a.actor = 'operator'))
      LEFT JOIN public.society_member actor ON actor.person_id::text = a.actor AND actor.society_id = m.society_id AND actor.deleted_at IS NULL
     WHERE m.id = p_member AND m.society_id = (SELECT hsp_rls.current_society()) AND a.occurred_at >= p_since
       AND (actor.id IS NOT NULL OR a.actor = 'operator')
     ORDER BY a.occurred_at, a.id
$$;
REVOKE ALL ON FUNCTION hsp_rls.login_changes_by_others(uuid, timestamptz) FROM PUBLIC;
GRANT EXECUTE ON FUNCTION hsp_rls.login_changes_by_others(uuid, timestamptz) TO ${approle};
