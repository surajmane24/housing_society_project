-- F-025 slice C, T-C1 (design 4 and 5.5, US-6, US-7, US-11; ADR-012 amendment 2026-12-27).

-- 1. A blank text is no address.
UPDATE person SET email = NULL, email_confirmed_at = NULL WHERE email !~ '\S';

-- 2. Every new person has an address (AC-6.8). People from before F-025 without one are marked; the mark ends with their first address and nothing
--    in the application sets it. Deleted people are marked too, so the rule holds for every row.
ALTER TABLE person ADD COLUMN email_exempt boolean NOT NULL DEFAULT false;
UPDATE person SET email_exempt = true WHERE email IS NULL;
ALTER TABLE person ADD CONSTRAINT ck_person_email_required CHECK (email_exempt OR (email IS NOT NULL AND btrim(email) <> ''));
ALTER TABLE person ADD CONSTRAINT ck_person_email_exempt CHECK (NOT email_exempt OR email IS NULL);

-- 3. The application role cannot insert a marked person, also not by SQL (the policy of V12 plus one condition).
ALTER POLICY person_insert ON person WITH CHECK ((SELECT hsp_rls.current_society()) IS NOT NULL AND NOT email_exempt);

-- 4. The sharing rules (AC-11.2, 11.3) and the filter of the people list compare addresses without upper and lower case and without spaces around.
CREATE INDEX ix_person_email_norm ON person (lower(btrim(email))) WHERE deleted_at IS NULL AND email IS NOT NULL;

-- 5. Two numbers for the log at the start (AC-7.7): invited or active people who cannot get a login code because they have no address of the usual
--    format (the rule of EmailAddress.java), and societies where that is so for every invited or active Society Admin. No name, number or id.
--    Caller: AccessDirectory.loginEmailReport <- LoginReadinessReport.
CREATE FUNCTION hsp_rls.login_email_report() RETURNS TABLE (people_without bigint, societies_without_admin bigint)
    LANGUAGE sql STABLE SECURITY DEFINER
    SET search_path = pg_catalog, pg_temp
AS $$
    WITH live AS (
        SELECT m.society_id, m.roles,
               coalesce(length(btrim(p.email)) <= 254 AND strpos(btrim(p.email), '@') <= 65 AND btrim(p.email) ~
                   '^[A-Za-z0-9!#$%&''*+/=?^_`{|}~-]+(\.[A-Za-z0-9!#$%&''*+/=?^_`{|}~-]+)*@([A-Za-z0-9]([A-Za-z0-9-]{0,61}[A-Za-z0-9])?\.)+[A-Za-z][A-Za-z0-9-]{0,61}[A-Za-z0-9]$',
                   false) AS usable
        FROM public.society_member m
        JOIN public.person p ON p.id = m.person_id
        WHERE m.deleted_at IS NULL AND p.deleted_at IS NULL AND m.status IN ('INVITED', 'ACTIVE')
    )
    SELECT (SELECT count(*) FROM live l JOIN public.society s ON s.id = l.society_id WHERE s.deleted_at IS NULL AND NOT l.usable),
           (SELECT count(*) FROM public.society s
            WHERE s.deleted_at IS NULL
              AND NOT EXISTS (SELECT 1 FROM live l WHERE l.society_id = s.id AND l.usable AND 'SOCIETY_ADMIN' = ANY (l.roles)))
$$;
REVOKE ALL ON FUNCTION hsp_rls.login_email_report() FROM PUBLIC;
GRANT EXECUTE ON FUNCTION hsp_rls.login_email_report() TO ${approle};
