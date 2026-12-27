-- F-025 slice B, T-B2 (design 4 and 5.4, US-3, US-5; ADR-006 and ADR-012 amendments 2026-12-27).

-- 1. The address a code was mailed to, only as a keyed hash (domain "email:"). NULL until the code is armed, that is until the background
--    stage found the person and his address and took the mail places. A row without it logs nobody in.
ALTER TABLE login_code ADD COLUMN mail_hash char(64) NULL
    CONSTRAINT ck_login_code_mail_hash CHECK (mail_hash ~ '^[0-9a-f]{64}$');

-- 2. Who may log in with a number, and where his code goes. Replaces access_by_mobile (V12). It also returns the name, the language, the
--    address of the one person behind the number, and the name of his society: the mail needs them.
--    Caller: AccessDirectory.findForLogin <- LoginCodeResolver (after the answer to the request) and LoginCodeService (after a right code).
DROP FUNCTION hsp_rls.access_by_mobile(text, timestamptz);
CREATE FUNCTION hsp_rls.login_by_mobile(p_mobile text, p_now timestamptz)
    RETURNS TABLE (person_id uuid, member_id uuid, society_id uuid, roles varchar[], status varchar,
                   person_name varchar, language varchar, email varchar, society_name varchar)
    LANGUAGE sql STABLE SECURITY DEFINER
    SET search_path = pg_catalog, pg_temp
AS $$
    SELECT p.id, m.id, m.society_id, m.roles, m.status, p.name, p.language, p.email, s.name
    FROM public.society_member m
    JOIN public.person p ON p.id = m.person_id
    JOIN public.society s ON s.id = m.society_id
    WHERE m.deleted_at IS NULL AND p.deleted_at IS NULL AND s.deleted_at IS NULL
      AND (m.status = 'ACTIVE' OR (m.status = 'INVITED' AND m.invite_expires_at > p_now))
      AND p.mobile = p_mobile
$$;
REVOKE ALL ON FUNCTION hsp_rls.login_by_mobile(text, timestamptz) FROM PUBLIC;
GRANT EXECUTE ON FUNCTION hsp_rls.login_by_mobile(text, timestamptz) TO ${approle};

-- 3. A login with a mailed code confirms the address (AC-5.2): only when it is still this address and is not confirmed yet. Returns 1 when
--    it was confirmed now, else 0. Like record_login: the time is the database's own, no version change, so no open form breaks.
--    Caller: AccessDirectory.confirmLoginEmail <- LoginCodeService.
CREATE FUNCTION hsp_rls.confirm_login_email(p_person uuid, p_email text) RETURNS integer
    LANGUAGE sql VOLATILE SECURITY DEFINER
    SET search_path = pg_catalog, pg_temp
AS $$
    WITH changed AS (
        UPDATE public.person SET email_confirmed_at = now()
        WHERE id = p_person AND deleted_at IS NULL AND email_confirmed_at IS NULL
          AND lower(btrim(email)) = lower(btrim(p_email))
        RETURNING 1
    )
    SELECT count(*)::integer FROM changed
$$;
REVOKE ALL ON FUNCTION hsp_rls.confirm_login_email(uuid, text) FROM PUBLIC;
GRANT EXECUTE ON FUNCTION hsp_rls.confirm_login_email(uuid, text) TO ${approle};
