-- F-024 (ADR-012): row-level security, the second guard of society isolation inside PostgreSQL.
--
-- RULE FOR EVERY LATER MIGRATION (BR-8, AC-9.2): a migration that creates a society table (a table with society_id) also
--   1. ALTER TABLE <t> ENABLE ROW LEVEL SECURITY;
--   2. CREATE POLICY society_isolation ON <t> FOR ALL TO PUBLIC
--        USING (society_id = (SELECT hsp_rls.current_society())) WITH CHECK (society_id = (SELECT hsp_rls.current_society()));
--   3. GRANT only the commands the code uses to ${approle} (never TRUNCATE, REFERENCES, TRIGGER);
--   4. adds the table to RlsInventoryIT.EXPECTED in the same commit.
-- No FORCE ROW LEVEL SECURITY: the owner (Flyway, test and e2e helpers) sees every row (D-8). The application never connects as
-- the owner (StartupSettingsGuard, DatabaseRoleCheck). ${approle} is the Flyway placeholder for the application role (D-7).
-- This migration changes no data row of an existing table (AC-10.6).

-- ---------------------------------------------------------------------------------------------------------------------
-- 1. The private schema: the binding key, the MAC, the society of the transaction and the narrow cross-society paths
-- ---------------------------------------------------------------------------------------------------------------------
CREATE SCHEMA hsp_rls;
REVOKE ALL ON SCHEMA hsp_rls FROM PUBLIC;
GRANT USAGE ON SCHEMA hsp_rls TO ${approle};

-- One random 32-byte key, made inside the database (no secret in this file, AC-2.7). Only the owner can read it.
CREATE TABLE hsp_rls.binding_key (
    id  smallint PRIMARY KEY CHECK (id = 1),
    key bytea    NOT NULL CHECK (length(key) = 32)
);
REVOKE ALL ON hsp_rls.binding_key FROM PUBLIC;
INSERT INTO hsp_rls.binding_key (id, key)
VALUES (1, sha256(convert_to(gen_random_uuid()::text || gen_random_uuid()::text || gen_random_uuid()::text, 'UTF8')));

-- MAC = SHA-256(key || SHA-256(key || message)). The Java side (DatabaseSocietyBinder.mac) computes the same bytes.
CREATE FUNCTION hsp_rls.mac(p_message text) RETURNS bytea
    LANGUAGE sql STABLE
    SET search_path = pg_catalog, pg_temp
AS $$
    SELECT sha256(k.key || sha256(k.key || convert_to(p_message, 'UTF8'))) FROM hsp_rls.binding_key k WHERE k.id = 1
$$;
REVOKE ALL ON FUNCTION hsp_rls.mac(text) FROM PUBLIC;

-- The only way to give a transaction its society (D-5). The caller proves it holds the key: proof = mac('society:' || id).
-- The stored value is bound to this backend and this transaction, so a copy is worthless anywhere else, and set_config,
-- SET or SET LOCAL by any statement can only produce a value that current_society() rejects (prevention, AC-6.1).
CREATE FUNCTION hsp_rls.bind_society(p_society uuid, p_proof bytea) RETURNS void
    LANGUAGE plpgsql VOLATILE SECURITY DEFINER
    SET search_path = pg_catalog, pg_temp
AS $$
BEGIN
    IF p_society IS NULL OR p_proof IS NULL OR p_proof <> hsp_rls.mac('society:' || p_society::text) THEN
        RAISE EXCEPTION 'society binding refused' USING ERRCODE = '42501';
    END IF;
    PERFORM set_config('hsp.society_id',
        p_society::text || '/' || encode(hsp_rls.mac('tx:' || p_society::text || ':' || pg_backend_pid()::text || ':'
            || extract(epoch FROM transaction_timestamp())::text), 'hex'),
        true);
END
$$;
REVOKE ALL ON FUNCTION hsp_rls.bind_society(uuid, bytea) FROM PUBLIC;
GRANT EXECUTE ON FUNCTION hsp_rls.bind_society(uuid, bytea) TO ${approle};

-- The society of the current transaction, or NULL (fail closed). Never raises: empty, missing, garbage, a plain uuid, a value
-- of another transaction or another backend all give NULL (AC-3.3, AC-6.1).
CREATE FUNCTION hsp_rls.current_society() RETURNS uuid
    LANGUAGE plpgsql STABLE SECURITY DEFINER
    SET search_path = pg_catalog, pg_temp
AS $$
DECLARE
    v text := current_setting('hsp.society_id', true);
    s uuid;
BEGIN
    IF v IS NULL OR v !~ '^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}/[0-9a-f]{64}$' THEN
        RETURN NULL;
    END IF;
    s := substr(v, 1, 36)::uuid;
    IF substr(v, 38) = encode(hsp_rls.mac('tx:' || s::text || ':' || pg_backend_pid()::text || ':'
            || extract(epoch FROM transaction_timestamp())::text), 'hex') THEN
        RETURN s;
    END IF;
    RETURN NULL;
END
$$;
REVOKE ALL ON FUNCTION hsp_rls.current_society() FROM PUBLIC;
GRANT EXECUTE ON FUNCTION hsp_rls.current_society() TO ${approle};

-- ---------------------------------------------------------------------------------------------------------------------
-- 2. Narrow cross-society paths (X-1 to X-7). Owner-owned, SECURITY DEFINER, fixed search_path, fully qualified names,
--    only the columns the business answer needs (AC-5.5). Each is called by exactly one Java class (AC-5.6).
-- ---------------------------------------------------------------------------------------------------------------------
-- X-1: login by mobile number (AccessDirectory.findByMobile)
CREATE FUNCTION hsp_rls.access_by_mobile(p_mobile text, p_now timestamptz)
    RETURNS TABLE (person_id uuid, member_id uuid, society_id uuid, roles varchar[], status varchar)
    LANGUAGE sql STABLE SECURITY DEFINER
    SET search_path = pg_catalog, pg_temp
AS $$
    SELECT p.id, m.id, m.society_id, m.roles, m.status
    FROM public.society_member m
    JOIN public.person p ON p.id = m.person_id
    JOIN public.society s ON s.id = m.society_id
    WHERE m.deleted_at IS NULL AND p.deleted_at IS NULL AND s.deleted_at IS NULL
      AND (m.status = 'ACTIVE' OR (m.status = 'INVITED' AND m.invite_expires_at > p_now))
      AND p.mobile = p_mobile
$$;

-- X-2: the access of one membership, checked on every request (AccessDirectory.loadAccess)
CREATE FUNCTION hsp_rls.access_by_member(p_member uuid, p_now timestamptz)
    RETURNS TABLE (person_id uuid, member_id uuid, society_id uuid, roles varchar[], status varchar)
    LANGUAGE sql STABLE SECURITY DEFINER
    SET search_path = pg_catalog, pg_temp
AS $$
    SELECT p.id, m.id, m.society_id, m.roles, m.status
    FROM public.society_member m
    JOIN public.person p ON p.id = m.person_id
    JOIN public.society s ON s.id = m.society_id
    WHERE m.deleted_at IS NULL AND p.deleted_at IS NULL AND s.deleted_at IS NULL
      AND (m.status = 'ACTIVE' OR (m.status = 'INVITED' AND m.invite_expires_at > p_now))
      AND m.id = p_member
$$;

-- X-2: login times without a version change (AccessDirectory.recordLogin)
CREATE FUNCTION hsp_rls.record_login(p_member uuid, p_now timestamptz) RETURNS integer
    LANGUAGE sql VOLATILE SECURITY DEFINER
    SET search_path = pg_catalog, pg_temp
AS $$
    WITH changed AS (
        UPDATE public.society_member SET first_login_at = coalesce(first_login_at, p_now), last_login_at = p_now
        WHERE id = p_member AND deleted_at IS NULL
        RETURNING 1
    )
    SELECT count(*)::integer FROM changed
$$;

-- X-3: "is there any society at all", deleted ones included (SocietyStore.anyExists)
CREATE FUNCTION hsp_rls.any_society_exists() RETURNS boolean
    LANGUAGE sql STABLE SECURITY DEFINER
    SET search_path = pg_catalog, pg_temp
AS $$
    SELECT EXISTS (SELECT 1 FROM public.society)
$$;

-- X-5, X-7: does this number belong to anyone in HSP (AccessDirectory.mobileInUse)
CREATE FUNCTION hsp_rls.mobile_in_use(p_mobile text) RETURNS boolean
    LANGUAGE sql STABLE SECURITY DEFINER
    SET search_path = pg_catalog, pg_temp
AS $$
    SELECT EXISTS (SELECT 1 FROM public.person WHERE mobile = p_mobile AND deleted_at IS NULL)
$$;

-- X-6: which of these numbers belong to anyone in HSP, only the numbers (AccessDirectory.mobilesInUse); at most 1000 per call
CREATE FUNCTION hsp_rls.mobiles_in_use(p_mobiles text[]) RETURNS SETOF text
    LANGUAGE sql STABLE SECURITY DEFINER
    SET search_path = pg_catalog, pg_temp
AS $$
    SELECT p.mobile::text FROM public.person p WHERE p.mobile = ANY (p_mobiles) AND p.deleted_at IS NULL
$$;

-- X-7: the society of the person with this number, for the operator command change-mobile (AccessDirectory.societyOfMobile)
CREATE FUNCTION hsp_rls.society_of_mobile(p_mobile text) RETURNS uuid
    LANGUAGE sql STABLE SECURITY DEFINER
    SET search_path = pg_catalog, pg_temp
AS $$
    SELECT m.society_id
    FROM public.person p JOIN public.society_member m ON m.person_id = p.id
    WHERE p.mobile = p_mobile AND p.deleted_at IS NULL
    ORDER BY (m.deleted_at IS NULL) DESC, m.created_at DESC
    LIMIT 1
$$;

REVOKE ALL ON FUNCTION hsp_rls.access_by_mobile(text, timestamptz), hsp_rls.access_by_member(uuid, timestamptz),
    hsp_rls.record_login(uuid, timestamptz), hsp_rls.any_society_exists(), hsp_rls.mobile_in_use(text),
    hsp_rls.mobiles_in_use(text[]), hsp_rls.society_of_mobile(text) FROM PUBLIC;
GRANT EXECUTE ON FUNCTION hsp_rls.access_by_mobile(text, timestamptz), hsp_rls.access_by_member(uuid, timestamptz),
    hsp_rls.record_login(uuid, timestamptz), hsp_rls.any_society_exists(), hsp_rls.mobile_in_use(text),
    hsp_rls.mobiles_in_use(text[]), hsp_rls.society_of_mobile(text) TO ${approle};

-- ---------------------------------------------------------------------------------------------------------------------
-- 3. Policies. S = society tables (standard policy), P = society and person (platform rule). T tables have none.
-- ---------------------------------------------------------------------------------------------------------------------
ALTER TABLE society_member ENABLE ROW LEVEL SECURITY;
CREATE POLICY society_isolation ON society_member FOR ALL TO PUBLIC
    USING (society_id = (SELECT hsp_rls.current_society())) WITH CHECK (society_id = (SELECT hsp_rls.current_society()));
ALTER TABLE wing ENABLE ROW LEVEL SECURITY;
CREATE POLICY society_isolation ON wing FOR ALL TO PUBLIC
    USING (society_id = (SELECT hsp_rls.current_society())) WITH CHECK (society_id = (SELECT hsp_rls.current_society()));
ALTER TABLE flat ENABLE ROW LEVEL SECURITY;
CREATE POLICY society_isolation ON flat FOR ALL TO PUBLIC
    USING (society_id = (SELECT hsp_rls.current_society())) WITH CHECK (society_id = (SELECT hsp_rls.current_society()));
ALTER TABLE tenancy ENABLE ROW LEVEL SECURITY;
CREATE POLICY society_isolation ON tenancy FOR ALL TO PUBLIC
    USING (society_id = (SELECT hsp_rls.current_society())) WITH CHECK (society_id = (SELECT hsp_rls.current_society()));
ALTER TABLE flat_link ENABLE ROW LEVEL SECURITY;
CREATE POLICY society_isolation ON flat_link FOR ALL TO PUBLIC
    USING (society_id = (SELECT hsp_rls.current_society())) WITH CHECK (society_id = (SELECT hsp_rls.current_society()));

-- society (D-1): its own row only; the set-up inserts the row of the society it is bound to; no DELETE privilege
ALTER TABLE society ENABLE ROW LEVEL SECURITY;
CREATE POLICY society_own_row ON society FOR ALL TO PUBLIC
    USING (id = (SELECT hsp_rls.current_society())) WITH CHECK (id = (SELECT hsp_rls.current_society()));

-- person (D-2): visible and changeable when a membership of the bound society points to it; a new person may be inserted
-- only inside a bound transaction (its membership follows in the same transaction); no DELETE privilege
ALTER TABLE person ENABLE ROW LEVEL SECURITY;
CREATE POLICY person_select ON person FOR SELECT TO PUBLIC
    USING (EXISTS (SELECT 1 FROM public.society_member m
                   WHERE m.person_id = person.id AND m.society_id = (SELECT hsp_rls.current_society())));
CREATE POLICY person_update ON person FOR UPDATE TO PUBLIC
    USING (EXISTS (SELECT 1 FROM public.society_member m
                   WHERE m.person_id = person.id AND m.society_id = (SELECT hsp_rls.current_society())))
    WITH CHECK (EXISTS (SELECT 1 FROM public.society_member m
                   WHERE m.person_id = person.id AND m.society_id = (SELECT hsp_rls.current_society())));
CREATE POLICY person_insert ON person FOR INSERT TO PUBLIC
    WITH CHECK ((SELECT hsp_rls.current_society()) IS NOT NULL);

-- The person policy looks up memberships by person and society; the unique index ux_member_person is partial (deleted_at
-- IS NULL) and cannot serve it (AC-4.5).
CREATE INDEX ix_member_person_society ON society_member (person_id, society_id);

-- ---------------------------------------------------------------------------------------------------------------------
-- 4. Privileges of the application role: exactly the matrix of 02-design.md section 4.3 (AC-2.4, RlsInventoryIT)
-- ---------------------------------------------------------------------------------------------------------------------
GRANT SELECT, INSERT, UPDATE ON society, person, society_member, wing, flat, tenancy, flat_link TO ${approle};
GRANT SELECT, INSERT, UPDATE, DELETE ON login_code, login_session TO ${approle};
GRANT SELECT, INSERT, DELETE ON login_failure TO ${approle};
GRANT SELECT, INSERT, UPDATE ON refresh_token TO ${approle};
GRANT INSERT ON audit_log TO ${approle};

