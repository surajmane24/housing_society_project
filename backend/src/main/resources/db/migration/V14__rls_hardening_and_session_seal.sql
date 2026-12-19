-- F-004 slice 0, US-3 (B-026, B-027, B-032). V12 and V13 are applied and never edited. B-029 is a start-up check (no SQL here).

-- B-026 (F-024/SEC-3): no time parameter, the database's own time (transaction start); only ACTIVE or INVITED members.
DROP FUNCTION hsp_rls.record_login(uuid, timestamptz);
CREATE FUNCTION hsp_rls.record_login(p_member uuid) RETURNS integer
    LANGUAGE sql VOLATILE SECURITY DEFINER
    SET search_path = pg_catalog, pg_temp
AS $$
    WITH changed AS (
        UPDATE public.society_member SET first_login_at = coalesce(first_login_at, now()), last_login_at = now()
        WHERE id = p_member AND deleted_at IS NULL AND status IN ('ACTIVE', 'INVITED')
        RETURNING 1
    )
    SELECT count(*)::integer FROM changed
$$;
REVOKE ALL ON FUNCTION hsp_rls.record_login(uuid) FROM PUBLIC;
GRANT EXECUTE ON FUNCTION hsp_rls.record_login(uuid) TO ${approle};

-- B-027 (F-024/SEC-4): at most 1000 numbers per call, enforced by the database. Same signature and result type, so the
-- privileges of V12 stay (CREATE OR REPLACE keeps them).
CREATE OR REPLACE FUNCTION hsp_rls.mobiles_in_use(p_mobiles text[]) RETURNS SETOF text
    LANGUAGE plpgsql STABLE SECURITY DEFINER
    SET search_path = pg_catalog, pg_temp
AS $$
BEGIN
    IF coalesce(cardinality(p_mobiles), 0) > 1000 THEN
        RAISE EXCEPTION 'mobiles_in_use: at most 1000 numbers per call' USING ERRCODE = '22023';
    END IF;
    RETURN QUERY SELECT p.mobile::text FROM public.person p WHERE p.mobile = ANY (p_mobiles) AND p.deleted_at IS NULL;
END
$$;

-- B-032 (F-024/INFO-4): the session seal now also covers expires_at and last_used_at, and an ended session has no seal.
-- Seals of the old form are refused anyway; clearing them makes the one forced re-login explicit (README "Release notes").
UPDATE login_session SET seal = NULL;
