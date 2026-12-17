# F-024 Row-level security: Technical design
**Author:** architect · **Date:** 2026-12-17 · **Based on:** 01-requirements.md v1 · **ADR:** `docs/decisions/ADR-012-row-level-security.md` (new), ADR-007 amended (lists)

Technical item, no screens, **no API change**. Everything in this design was checked before it was written down (section 13): the SQL on a throwaway PostgreSQL 16.16 container, the Spring Boot 4.2 wiring in a throw-away copy of the backend with the full integration suite (449 tests). Nothing of the spike is committed.

## 0. Decisions at a glance (D-1 to D-12, details in ADR-012)
| # | Decision in one line |
|---|---|
| D-1 | `society` has RLS: own row only (select, insert, update), no `DELETE` privilege; "any society?" through `hsp_rls.any_society_exists()` |
| D-2 | `person` has RLS: visible and changeable only through a membership of the bound society; insert only in a bound transaction; cross-society questions through `mobile_in_use`, `mobiles_in_use`, `society_of_mobile`; new index `ix_member_person_society` |
| D-3 | Login and per-request access through `SECURITY DEFINER` functions `access_by_mobile`, `access_by_member`, `record_login`, called only by `AccessDirectory` |
| D-4 | Least privilege, exact matrix in 4.3; no `TRUNCATE`, `REFERENCES`, `TRIGGER`; `audit_log` insert only |
| D-5 | **Prevention:** the society is bound by `hsp_rls.bind_society(id, proof)` with a key only the owner can read; the stored value is a MAC bound to the backend and the transaction start; any `set_config`/`SET` gives NULL. No Manager approval needed (AC-6.4 does not apply) |
| D-6 | One hook: `SocietyBindingJpaDialect.beginTransaction` binds the society on the transaction's connection; auto-commit statements see **no rows**; every repository interface is `@Transactional(readOnly = true)` |
| D-7 | App role `hsp_app` made by one idempotent script `infra/postgres/initdb/10-hsp-app-role.sh` (compose init, `pnpm db:app-role`, Testcontainers, CI); grants via Flyway placeholder `${approle}`; `DB_OWNER_USERNAME` / `DB_OWNER_PASSWORD` for Flyway only |
| D-8 | No `FORCE ROW LEVEL SECURITY` |
| D-9 | Tests: `TestDatabase` (two users per container), `OwnerJdbc` (owner helper), `TestLogin` creates data inside the society's own transaction |
| D-10 | SQLSTATE `42501` reaching the API → generic 500 `INTERNAL_ERROR`, one log line with the table and request id |
| D-11 | Flyway stays in the application start with a separate owner DataSource; residual risk noted for B-004 |
| D-12 | Start refused in every profile when `DB_USERNAME` is the owner, a superuser, has `BYPASSRLS` or owns objects (`StartupSettingsGuard` + `DatabaseRoleCheck`, checked **before** Flyway) |

## 1. Reuse plan
| Need | Existing component | Decision | Reason |
|---|---|---|---|
| Society of the thread | `SocietyContext` (`com.hsp.common.tenancy`) | **Reuse as-is** | The binder reads `SocietyContext.current()`; one source of truth. `runAs` rules unchanged |
| Hibernate filter | `SocietyTenantResolver`, `TenancyHibernateConfig` | **Reuse as-is** | First guard stays (BR-2) |
| Transaction start hook | Spring `HibernateJpaDialect` | **Extend** (`SocietyBindingJpaDialect`) | The only place every JPA, `TransactionTemplate` and `JdbcClient`-in-transaction path passes; failure is cleaned up by Spring |
| Settings check | `StartupSettingsGuard` + `StartupSettingsGuardTest` | **Extend** | Owner variables, app-user name rules (AC-2.5, AC-2.6) |
| Start-up database check | none | **Create new (generic)** `DatabaseRoleCheck` | Needs a connection; the guard is a pure environment check |
| Flyway start | Boot `FlywayMigrationStrategy` | **Extend** (`RowLevelSecurityConfig.rowLevelSecurityMigration`) | Role check before migrate, key load after |
| Cross-society reads | `AccessDirectory`, `SocietyStore` (listed classes) | **Extend** | New methods call the narrow functions; no new direct-SQL class for them |
| "number in use" | `PeopleCommandService.refuseNumberInUse`, `ResidentAccessService.knownNumbers` | **Extend** | Same answers; the other-society part asks `AccessDirectory` |
| Operator change-mobile | `SetupCommand`, `PeopleCommandService.changeMobile` | **Extend** | Resolve the society first, then `runAs` |
| Error answer | `GlobalExceptionHandler`, `ErrorCode.INTERNAL_ERROR` | **Extend** | AC-10.7 |
| Build rules | `GuardRails`, `GuardRailBadExamplesTest`, `ResourceRules` pattern | **Extend** | 3 list changes, 3 new ArchUnit rules, 1 source-text rule |
| Test base | `AbstractIntegrationTest`, `TestImages`, `TestLogin`, `MutableClock`, `ProductionLikeConfig` | **Extend** | Two users per container |
| Owner access in tests | none | **Create new (generic)** `OwnerJdbc`, `TestDatabase` | One named helper (AC-8.2) |
| Table inventory | none | **Create new (generic)** `RlsInventoryIT` | Serves every later feature (BR-8) |
| Local services | `compose.yaml`, `.env.example`, root `package.json` | **Extend** | Init script mount, env, `db:app-role` |
| e2e helpers | `web/e2e/db.ts`, `global-setup.ts`, seed/reset SQL | **Reuse as-is** | They use `psql -U hsp` = owner, not bound (D-8) |
| CI | `.github/workflows/ci.yml` | **Extend** (e2e: explicit app-role env and one check step) | Compose init does the work |

## 2. Generic opportunities
- **`hsp_rls` schema** is the one home of every future cross-society question (F-004 billing run lists societies, F-012 reports): an owner-owned `SECURITY DEFINER` function with a fixed `search_path`, one Java caller, one build-rule line, one test.
- **`RlsInventoryIT.EXPECTED`** is the single list of every table, its class, policy and privileges; every later migration adds one line.
- **`OwnerJdbc` / `TestDatabase`** serve every later test that needs set-up across societies.
- **Repository rule** (`@Transactional(readOnly = true)` on every repository interface) prevents a whole class of "empty result outside a transaction" bugs for every later feature.

## 3. API contract
No change. No endpoint, field, error code or text changes (BR-9, AC-10.4). `packages/shared/api` stays byte-identical.

## 4. Data model
### 4.1 Migrations
| File | Where | Content |
|---|---|---|
| `V12__row_level_security.sql` | `backend/src/main/resources/db/migration/` | Schema `hsp_rls`, key table, MAC, bind and current-society functions, 7 narrow functions, policies on 7 tables, index `ix_member_person_society`, grants (full text in 4.4) |
| `V9001__test_record_rls.sql` | `backend/src/test/resources/db/testmigration/` | Policy and grants for the test-only `test_record` (4.5) |

`V1` to `V11` and `V9000` are not edited. The latest version in use is `V11` (production) and `V9000` (test); Flyway applies `12` after `11` and `9001` after `9000`. `V12` changes no row of any existing table; it inserts the one row of the new table `hsp_rls.binding_key` (AC-10.6).

### 4.2 Table classes (inventory of AC-9.1, = `RlsInventoryIT.EXPECTED`)
| Table | Class | RLS | Policies (name: command) |
|---|---|---|---|
| `society_member`, `wing`, `flat`, `tenancy`, `flat_link` | S | on | `society_isolation`: ALL |
| `test_record` (test only) | S | on | `society_isolation`: ALL |
| `society` | P | on | `society_own_row`: ALL (no DELETE privilege) |
| `person` | P | on | `person_select`: SELECT, `person_update`: UPDATE, `person_insert`: INSERT |
| `login_code`, `login_failure`, `login_session`, `refresh_token` | T | off | none (named exception: read before a society is known; only their store class) |
| `audit_log` | T | off | none (named exception: rows without society; app role INSERT only) |
| `flyway_schema_history` | F | off | none; no privilege for the app role |
| `hsp_rls.binding_key` (schema `hsp_rls`) | K | off | none; no privilege for anyone but the owner |

### 4.3 Privilege matrix of the app role (AC-2.4, D-4)
| Table | SELECT | INSERT | UPDATE | DELETE | Why |
|---|---|---|---|---|---|
| `society` | ✓ | ✓ | ✓ | – | JPA `Society`, set-up insert (`SocietyStore.insert`), row lock `findWithLockById` needs UPDATE |
| `person` | ✓ | ✓ | ✓ | – | JPA `Person`; soft delete is an UPDATE |
| `society_member` | ✓ | ✓ | ✓ | – | JPA `Member`; soft delete |
| `wing`, `flat`, `tenancy`, `flat_link` | ✓ | ✓ | ✓ | – | JPA; soft delete; no hard delete in `src/main` (checked: no `@Modifying`, no `delete from`) |
| `login_code` | ✓ | ✓ | ✓ | ✓ | `LoginCodeStore` (attempts, used, clean-up) |
| `login_failure` | ✓ | ✓ | – | ✓ | `LoginCodeStore` (insert, count, clean-up) |
| `login_session` | ✓ | ✓ | ✓ | ✓ | `SessionStore` (touch, end, cap, clean-up) |
| `refresh_token` | ✓ | ✓ | ✓ | – | `SessionStore`; rows are deleted by `ON DELETE CASCADE` of `login_session`, which runs with the owner's rights (verified) |
| `audit_log` | – | ✓ | – | – | `AuditLog.record` only inserts; append-only triggers V4, V7 stay |
| `flyway_schema_history` | – | – | – | – | Flyway as owner |
| `test_record` (test DB only) | ✓ | ✓ | ✓ | ✓ | `NativeSqlTenancyIT` runs a bulk JPQL `delete` (asserts 0 rows) |

`TRUNCATE`, `REFERENCES`, `TRIGGER`: on no table. Schema `public`: USAGE only (PostgreSQL 16 default, no CREATE). Schema `hsp_rls`: USAGE; EXECUTE only on `bind_society`, `current_society` and the 7 narrow functions; nothing on `mac` and `binding_key`.

### 4.4 `V12__row_level_security.sql` (verified, section 13)
```sql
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

```

### 4.5 `V9001__test_record_rls.sql` (verified)
```sql
-- TEST ONLY (F-024). test_record is a society table like every other: standard policy and the privileges its tests use.
-- DELETE is granted because NativeSqlTenancyIT runs a bulk JPQL delete against it (production society tables have no DELETE).
ALTER TABLE test_record ENABLE ROW LEVEL SECURITY;
CREATE POLICY society_isolation ON test_record FOR ALL TO PUBLIC
    USING (society_id = (SELECT hsp_rls.current_society())) WITH CHECK (society_id = (SELECT hsp_rls.current_society()));
GRANT SELECT, INSERT, UPDATE, DELETE ON test_record TO ${approle};

```

### 4.6 Rollback plan for the migration
- **No server exists** (B-004). Locally and in CI the rollback is: revert the pull request (or do not merge it), and recreate the database: `docker compose down -v` (local volume) or drop the e2e database. CI containers are new on every run.
- If a database at V12 must go back to V11 **without** losing data (not expected; for the record), the owner runs, in one transaction:
```sql
BEGIN;
DROP POLICY society_isolation ON society_member; DROP POLICY society_isolation ON wing; DROP POLICY society_isolation ON flat;
DROP POLICY society_isolation ON tenancy; DROP POLICY society_isolation ON flat_link; DROP POLICY society_own_row ON society;
DROP POLICY person_select ON person; DROP POLICY person_update ON person; DROP POLICY person_insert ON person;
ALTER TABLE society_member DISABLE ROW LEVEL SECURITY; ALTER TABLE wing DISABLE ROW LEVEL SECURITY;
ALTER TABLE flat DISABLE ROW LEVEL SECURITY; ALTER TABLE tenancy DISABLE ROW LEVEL SECURITY;
ALTER TABLE flat_link DISABLE ROW LEVEL SECURITY; ALTER TABLE society DISABLE ROW LEVEL SECURITY;
ALTER TABLE person DISABLE ROW LEVEL SECURITY;
DROP INDEX ix_member_person_society;
DROP SCHEMA hsp_rls CASCADE;
DELETE FROM flyway_schema_history WHERE version = '12';
COMMIT;
```
  and the old jar runs with `DB_USERNAME` = owner. The data rows are untouched by V12 in both directions.
- Proof that V12 changes no data (AC-10.6): section 10.4 procedure on an empty database and on a copy of a V11 database with F-003 data.

## 5. Backend components
### 5.1 New classes (`com.hsp.common.tenancy`)
```java
/** Binds the society of SocietyContext to the database transaction (D-5, D-6). Only com.hsp.common.tenancy calls it (rule G-F24-1). */
@Component
public class DatabaseSocietyBinder {
    static final String KEY_SQL  = "select key from hsp_rls.binding_key where id = 1";
    static final String BIND_SQL = "select hsp_rls.bind_society(?, ?)";
    private volatile byte[] key;                                    // never logged, never exposed

    /** Reads the key through the OWNER connection (Flyway's). Called once at start by RowLevelSecurityConfig. */
    public void loadKey(Connection ownerConnection) throws SQLException;
    public boolean isReady();
    /** No-op for null, NO_SOCIETY and PLATFORM. Otherwise BIND_SQL with (society, proof). IllegalStateException without a key. */
    public void bindCurrentSociety(Connection connection) throws SQLException;
    /** proof = mac(key, "society:" + id) */
    byte[] proof(UUID society);
    /** SHA-256(key || SHA-256(key || UTF-8(message))): the same bytes as hsp_rls.mac (verified with a Java run, section 13). */
    static byte[] mac(byte[] key, String message);
}

/** Spring's HibernateJpaDialect plus the binding right after the transaction began (D-6). */
public class SocietyBindingJpaDialect extends HibernateJpaDialect {
    public SocietyBindingJpaDialect(DatabaseSocietyBinder binder);
    @Override
    public Object beginTransaction(EntityManager em, TransactionDefinition definition)
            throws PersistenceException, SQLException, TransactionException {
        Object data = super.beginTransaction(em, definition);
        em.unwrap(Session.class).doWork(binder::bindCurrentSociety);
        return data;
    }
}

/** Wiring of F-024. */
@Configuration
public class RowLevelSecurityConfig {
    /** JpaTransactionManager.afterPropertiesSet takes the dialect from the EMF, so it is set on the EMF before its init. */
    @Bean
    static BeanPostProcessor societyBindingDialectInstaller(ObjectProvider<DatabaseSocietyBinder> binder);
        // postProcessBeforeInitialization: if (bean instanceof AbstractEntityManagerFactoryBean emf)
        //     emf.setJpaDialect(new SocietyBindingJpaDialect(binder.getObject()));
    /** Role check BEFORE Flyway (so no grant goes to a wrong role), migrate, load the key, check again. */
    @Bean
    FlywayMigrationStrategy rowLevelSecurityMigration(DataSource dataSource, DatabaseRoleCheck check, DatabaseSocietyBinder binder);
        // flyway -> { check.beforeMigration(dataSource, flyway.getConfiguration().getUser());
        //             flyway.migrate();
        //             try (Connection owner = flyway.getConfiguration().getDataSource().getConnection()) { binder.loadKey(owner); }
        //             check.afterMigration(dataSource); }
    /** Refuses the start when the key was not loaded (e.g. spring.flyway.enabled=false). */
    @Bean
    SmartInitializingSingleton societyBindingReady(DatabaseSocietyBinder binder);
}

/** AC-2.6, D-12: every profile. Messages name the reason and the fix, never a password. */
@Component
public class DatabaseRoleCheck {
    /** Connects as the app role; refuses superuser, BYPASSRLS, CREATEROLE/CREATEDB/REPLICATION, the owner or a member of it,
     *  a member of a powerful role, an owner of any object. A connection failure becomes the "run pnpm db:app-role" message. */
    public void beforeMigration(DataSource appDataSource, String ownerUser);
    /** Same object-ownership check after the migration. */
    public void afterMigration(DataSource appDataSource);
    static final String PROBLEMS_SQL = "...";   // section 13, T9 (verified)
}
```
Refusal text (one line per reason, joined; same style as `StartupSettingsGuard`):
`The server does not start: the database user of DB_USERNAME (hsp) is a superuser; is the table owner (DB_OWNER_USERNAME) or a member of it; owns tables, functions or schemas of this database. Set DB_USERNAME and DB_PASSWORD to the application role (hsp_app locally) and DB_OWNER_USERNAME / DB_OWNER_PASSWORD to the table owner. On an existing local Docker volume run "pnpm db:app-role" once. See README, "Database users".`
Connection failure (SQLSTATE `28P01`, `28000`): `The server does not start: it cannot log in to the database as DB_USERNAME (hsp_app). On an existing local Docker volume run "pnpm db:app-role" once (README, "Database users").`

### 5.2 Changed classes
| Class | Change |
|---|---|
| `com.hsp.people.store.AccessDirectory` | `findByMobile` → `select person_id, member_id, society_id, roles, status from hsp_rls.access_by_mobile(:mobile, :now)`; `loadAccess` → `... from hsp_rls.access_by_member(:id, :now)`; `recordLogin` → `select hsp_rls.record_login(:id, :now)` read as `Integer` (`.query(Integer.class).single()`; a `void` function returns a NULL row and `singleValue()` throws, found in the spike). New: `public boolean mobileInUse(MobileNumber)` (`select hsp_rls.mobile_in_use(:m)`); `public Set<String> mobilesInUse(Collection<String> e164)` (`select hsp_rls.mobiles_in_use(:m)` with a `String[]`, at most 1000); `public Optional<UUID> societyOfMobile(MobileNumber)` (`select s from hsp_rls.society_of_mobile(:m) s where s is not null`). Class comment: "the only cross-society reads, all through hsp_rls functions" |
| `com.hsp.society.store.SocietyStore` | `anyExists` → `select hsp_rls.any_society_exists()`. `insert` unchanged (works: the set-up is bound to the new id) |
| `com.hsp.people.service.PeopleCommandService` | Inject `AccessDirectory`. `refuseNumberInUse(mobile, except, neutral)`: `persons.findByMobile` (now: own society only) empty → `if (directory.mobileInUse(mobile)) throw MOBILE_NOT_AVAILABLE "Number belongs to a person of another society"`, else return; present → unchanged logic (except-id, neutral, `MOBILE_IN_USE` with name, else `MOBILE_NOT_AVAILABLE`). `changeMobile`: `persons.findByMobile(newMobile).isPresent()` → `directory.mobileInUse(newMobile)`. New `public Optional<UUID> societyOfMobile(MobileNumber)` (no `@Transactional`) → `directory.societyOfMobile` |
| `com.hsp.setup.SetupCommand.runChangeMobile` | `UUID society = people.societyOfMobile(oldMobile).orElseThrow(() -> new HspException(ErrorCode.NOT_FOUND, "No person with the old number"));` then `SocietyContext.runAs(society, () -> people.changeMobile(oldMobile, newMobile));` inside the existing operator-authentication `try`. Output and exit codes unchanged |
| `com.hsp.people.service.ResidentAccessService.knownNumbers` | After the existing loop of each 1000-chunk: the numbers of the chunk not yet in `out` → `directory.mobilesInUse(rest)` → `out.put(n, new KnownNumber(null, null, null))`. Inject `AccessDirectory` |
| 7 repository interfaces (`FlatLinkRepository`, `FlatRepository`, `TenancyRepository`, `WingRepository`, `MemberRepository`, `PersonRepository`, `SocietyRepository`) | `@Transactional(readOnly = true)` on the interface (Spring Data's documented way; CRUD methods keep `SimpleJpaRepository`'s own settings, verified). `SocietyRepository.findWithLockById` also `@Transactional(propagation = Propagation.MANDATORY)` |
| `com.hsp.common.error.GlobalExceptionHandler.handleAny` | Before the generic log: if a cause is a `SQLException` with SQLSTATE `42501`, log `log.error("Database refused a statement (privilege or row-level security) table={}", tableOf(ex))` (table parsed from `for table "x"` / `for table x` of the PostgreSQL text, else `unknown`; the request id comes from the MDC), **without** the exception text, and answer `INTERNAL_ERROR` as today (D-10) |
| `com.hsp.common.config.StartupSettingsGuard.problems` | Every profile: `spring.datasource.username` equal (ignoring case) to `spring.flyway.user` → `"DB_USERNAME is the table owner (the same user as DB_OWNER_USERNAME); set DB_USERNAME to the application role, see README \"Database users\""`; `spring.datasource.username` not matching `^[a-z_][a-z0-9_]{0,62}$` → `"DB_USERNAME must be a plain lower-case database user name"` (it is a Flyway placeholder in a GRANT). `strict \|\| dev`: blank `spring.flyway.user` → `"DB_OWNER_USERNAME is required"`; blank `spring.flyway.password` → `"DB_OWNER_PASSWORD is required"`. No value is printed |
| `application.yml` | under `spring.flyway`: `url: ${spring.datasource.url}`, `user: ${DB_OWNER_USERNAME:}`, `password: ${DB_OWNER_PASSWORD:}`, `placeholders: { approle: ${spring.datasource.username} }` (lower-case key on purpose: Boot keeps it as-is) |
| `application-local.yml` | `datasource.username: ${DB_USERNAME:hsp_app}`, `password: ${DB_PASSWORD:hsp_app_local_only}`; `flyway.user: ${DB_OWNER_USERNAME:hsp}`, `flyway.password: ${DB_OWNER_PASSWORD:hsp_local_only}` (LOCAL ONLY) |
| `application-test.yml` | `datasource.username: ${DB_USERNAME:unused}` (as today), `flyway.user: ${DB_OWNER_USERNAME:unused_owner}`, `flyway.password: ${DB_OWNER_PASSWORD:unused}`; the real values come from `TestDatabase` |

### 5.3 Cross-society paths X-1 to X-8
| # | Path | Mechanism (SQL function, signature → return) | Java caller (only one, rule G-F24-2) | Test that proves the answer is unchanged |
|---|---|---|---|---|
| X-1 | Login by number | `hsp_rls.access_by_mobile(p_mobile text, p_now timestamptz) → TABLE(person_id uuid, member_id uuid, society_id uuid, roles varchar[], status varchar)` | `AccessDirectory.findByMobile` ← `LoginCodeService` | `LoginCodeIT`, `LoginSecurityIT`, `MailCatcherIT`, `ProductionCookieIT` unchanged; `PlatformTablesRlsIT.loginPathReturnsOnlyTheAccessFields` |
| X-2 | Access per request, login times | `hsp_rls.access_by_member(p_member uuid, p_now timestamptz) → same TABLE`; `hsp_rls.record_login(p_member uuid, p_now timestamptz) → integer` | `AccessDirectory.loadAccess` ← `SessionService`, `SessionAuthenticator`; `recordLogin` ← `LoginCodeService` | `SessionAuthenticationIT`, `RefreshAndLogoutIT` (`aDeactivatedPersonCannotRenew`), `MemberPersistenceIT.loginTimesAreWrittenBySqlAndSurviveAnEdit` unchanged |
| X-3 | Any society at all | `hsp_rls.any_society_exists() → boolean` | `SocietyStore.anyExists` ← `FirstSetupService` | `FirstSetupIT.runningItAgainChangesNothing` (+ new count assertion), new `FirstSetupIT.aDatabaseWithAnotherSocietyGetsNoSecondSociety`, `twoOperatorsAtTheSameMomentCreateOneSociety` |
| X-4 | Insert the first society | no function: the set-up runs in `runAs(newId)`, the policy allows `id = bound society` | `SocietyStore.insert` ← `FirstSetupService` | `FirstSetupIT.anEmptySystemGetsOneSocietyAndOneInvitedSocietyAdmin`, CI `e2e` step "first society and admin" |
| X-5 | Number in use (invite, number change, owner or family with a new person, resident adds family) | own society: `persons.findByMobile` under RLS (as today); other: `hsp_rls.mobile_in_use(p_mobile text) → boolean` | `AccessDirectory.mobileInUse` ← `PeopleCommandService` | `PeopleWriteIT`, `PeopleTesterIT`, `com.hsp.people.SecuritySliceBIT`, `com.hsp.flat.SecuritySliceBIT`, `FamilyLinkIT`, `ConstraintErrorsIT` unchanged; `PlatformTablesRlsIT.numberInUseAnswersOnlyYesOrNo` |
| X-6 | Import: numbers of another society | `hsp_rls.mobiles_in_use(p_mobiles text[]) → SETOF text` | `AccessDirectory.mobilesInUse` ← `ResidentAccessService` | `FlatImportIT`, `ImportExportTesterIT`, `SecurityImportExportIT` unchanged; `PlatformTablesRlsIT.importLearnsOnlyWhichNumbersAreTaken` |
| X-7 | Operator change-mobile | `hsp_rls.society_of_mobile(p_mobile text) → uuid`, then `runAs(society)`; new number by `mobile_in_use` | `AccessDirectory.societyOfMobile` ← `PeopleCommandService.societyOfMobile` ← `SetupCommand` | `FirstSetupIT.theChangeMobileCommandMovesThePersonAndEndsTheirSessions`, `theChangeMobileCommandRefusesAnUnknownOldNumberAndANumberInUse` unchanged |
| X-8 | Nightly clean-up | none: T tables have no RLS | `AuthCleanupJob` → stores | new `AuthCleanupAcrossSocietiesIT.cleanUpRemovesOldRowsOfEverySociety` |

Accepted difference (not visible to anyone): a person row **without any membership** cannot be found by `change-mobile` any more (`NOT_FOUND`). The application never creates such a row (set-up and invites create person and membership in one transaction; cancel deletes both).

### 5.4 Transactions (D-6)
- Every Spring transaction (`@Transactional`, `TransactionTemplate`, Spring Data CRUD methods, now also every repository query method) begins through `SocietyBindingJpaDialect` → one extra statement `select hsp_rls.bind_society(?, ?)` when the context has a real society.
- `REQUIRES_NEW` begins a new transaction on a new connection with the same `SocietyContext` → same society (verified).
- `runAs(B)` outside a transaction after a transaction of A → B (the next `beginTransaction` reads the context). `runAs` to another society inside a transaction still throws (unchanged).
- Auto-commit statements (a `JdbcClient` call outside any transaction) have no binding → **no rows** of any S or P table (AC-3.4 answer). T tables are not affected (that is how `AuthCleanupJob` and the login stores work).
- `readOnly = true` transactions work: the binding writes no row (verified).
- `SocietyContextFilter`, `TestSocietyHeaderFilter`: unchanged; they set the context before any transaction of the request.

## 6. Front-end (web + mobile)
No change. `web/e2e/db.ts`, `global-setup.ts`, `seed-*.sql`, `reset.sql` stay as they are: they run `psql -U hsp`, the owner, not bound by RLS (D-8), and `db.ts` still refuses the database `hsp`.

## 7. Security design
| Data / path | Who can access | Scoping rule |
|---|---|---|
| S tables | app role, bound transaction | `society_id = hsp_rls.current_society()` in `USING` and `WITH CHECK`; no binding = no row, insert refused |
| `society` | app role, bound transaction | own row; no delete |
| `person` | app role, bound transaction | membership of the bound society; insert only when bound; no delete |
| T tables | app role, only their store class (ADR-007) | privileges per matrix 4.3 |
| `audit_log` | app role insert only; nobody updates or deletes (triggers) | – |
| `hsp_rls.binding_key`, `hsp_rls.mac` | owner only | – |
| Narrow functions | app role EXECUTE; one Java caller each (G-F24-2); text only in that class (G-F24-4) | return only the fields of the answer |
| Owner credentials | Flyway's own DataSource during start-up; tests and e2e tooling | never the application pool (BR-7) |

Switch prevention (US-6): verified for `select set_config(...)`, `select pg_catalog.set_config(...)`, `set_config(..., false)` (session level, also in the next transactions), `SET LOCAL`, `SET`, a copied value of an earlier transaction of another society on the same connection (replay), `bind_society` with a wrong proof (error `42501`). HQL `function('set_config', …)` is refused by the build rule `QUERY_TEXTS_ARE_PLAIN_ENTITY_QUERIES` and, if it reached the database, would be the first form.

Hardening checked: the app role cannot `CREATE TABLE` in `public`, `ALTER`/`DISABLE`/`NO FORCE` RLS, `DROP POLICY`, disable triggers, `TRUNCATE`, `SET ROLE`/`SET SESSION AUTHORIZATION` to the owner, create or replace functions in `hsp_rls`, read the key or call `mac`. `SET row_security = off` gives an error ("query would be affected by row-level security policy"). It can create `TEMP` tables (PostgreSQL default); harmless: the functions use `search_path = pg_catalog, pg_temp` with fully qualified names, and a temp table cannot shadow a function or operator.

Rate limits, sensitive data: unchanged. The binding key is never logged; the bind parameters are a society id and a proof (not secret beyond its society, bound per transaction).

## 8. Jobs / notifications / integrations
- `AuthCleanupJob`: unchanged (T tables). Test with two societies (AC-7.2).
- Rule for future jobs (AC-7.6): ADR-012 "Rules for later features", ADR-007 amendment, `ARCHITECTURE.md`.
- Local infrastructure and CI: section 9 tasks T-3 and T-12, files in 9.2.

## 9. Task breakdown for the developer
Order matters: T-1 is committed **before** any product code (AC-1.4). Commit per task: `F-024: dev — T-<n> <what>`. Windows: use `.\mvnw.cmd` where `./mvnw` is written.

| Task | What (files) | Done when | Closes | Verify with | Est. |
|---|---|---|---|---|---|
| **T-1** B-023 | Test code only. `SecurityStructureIT:227-230` → `containsExactlyInAnyOrder` (the order is not the point; actor check unchanged). `FlatHistoryAndListIT:91-92` → `containsExactlyInAnyOrder("LINK_CREATED", "LINK_REMOVED_BY_MISTAKE")`. `OwnerLinkIT:172-174` → keep `containsExactlyInAnyOrder("LINK_CREATED", "LINK_ENDED")` and pick the detail row **by action** `LINK_ENDED` instead of `rows.get(1)`. `FlatExportIT:181-183` → `allSatisfy` (both export rows contain the counts and no number: stronger, not weaker). `WingIT:114` → `queryForList(... where action = 'WING_CHANGED' and target_id = ?)` `hasSize(1)` then the same `contains` checks (drop `order by … limit 1`). No `id` tie-breaker | `grep -rn "order by occurred_at" backend/src/test` shows no place that relies on the order of equal timestamps; 10 runs of `SecurityStructureIT` and 2 full runs green | AC-1.1 to 1.4 | `.\mvnw.cmd -B verify -Dit.test=SecurityStructureIT -Dtest=none -Dsurefire.failIfNoSpecifiedTests=false` ×10; `.\mvnw.cmd -B verify` ×2; `git log --oneline` | 0.5 |
| **T-2** Base counts | Before any product change: run `.\mvnw.cmd -B verify` once at the branch base and write the numbers (unit, IT, skipped) in `03-dev-notes.md` | numbers recorded | AC-10.1 | – | (in T-1) |
| **T-3** Roles in every environment | New `infra/postgres/initdb/10-hsp-app-role.sh` (9.2, **executable bit**: `git add --chmod=+x`; LF is forced by `.gitattributes`). `compose.yaml` postgres: `volumes: - ./infra/postgres/initdb:/docker-entrypoint-initdb.d:ro`, `environment: HSP_APP_DB_USER: ${DB_USERNAME:-hsp_app}`, `HSP_APP_DB_PASSWORD: ${DB_PASSWORD:-hsp_app_local_only}`. Root `package.json`: `"db:app-role": "docker compose exec postgres sh /docker-entrypoint-initdb.d/10-hsp-app-role.sh"`. `.env.example` (9.2). `README.md` section "Database users" (9.2); `web/README.md` one sentence (the e2e helpers use the owner `hsp` on purpose; nothing else changes) | `pnpm infra:up` on a **new** volume creates `hsp_app` (`docker exec hsp-postgres-1 psql -U hsp -Atc "select rolname from pg_roles where rolname='hsp_app'"`); `pnpm db:app-role` is idempotent | AC-8.3 (part), AC-8.6, AC-2.7 | commands left | 0.5 |
| **T-4** Migrations and settings | `V12__row_level_security.sql` (4.4, copy exactly), `V9001__test_record_rls.sql` (4.5), `application*.yml` (5.2) | Flyway applies on an empty DB (T-6 runs it) | AC-4.1, 5.1, 5.3, 2.4 (data side), 9.2 (header) | in T-6 | 0.5 |
| **T-5** Tenancy classes | `DatabaseSocietyBinder`, `SocietyBindingJpaDialect`, `RowLevelSecurityConfig`, `DatabaseRoleCheck` (5.1); `StartupSettingsGuard` checks (5.2) + `StartupSettingsGuardTest` cases (10.2); unit test `DatabaseSocietyBinderTest` (MAC vector) | unit tests green | AC-2.5, 2.6, 3.1 (mechanism), 6.x (mechanism) | `.\mvnw.cmd -B test -Dtest=StartupSettingsGuardTest,DatabaseSocietyBinderTest` | 1.0 |
| **T-6** Test infrastructure | `TestDatabase` and `OwnerJdbc` (9.3); `AbstractIntegrationTest` (9.3); `TestLogin.society()` / `member()` (9.3); `ProductionLikeConfig` adds `DB_OWNER_USERNAME=unused_owner`, `DB_OWNER_PASSWORD=unused`; `FirstSetupIT` uses `TestDatabase` for its own container and app-role/owner arguments in `command(...)`; `StartWithoutSenderIT`, `FlywayChecksumIT` arguments (9.3); the 44 files of 9.4 | the whole IT suite compiles; `HealthAndFlywayIT` (with R-2) and `DatabaseRolesIT.everyDataPathRunsAsTheAppRoleAndFlywayAsTheOwner` green; full suite: only the T-7/T-8/T-11 categories of section 13 B still fail | AC-8.1, 8.2 | `.\mvnw.cmd -B verify -Dit.test=HealthAndFlywayIT -Dtest=none -Dsurefire.failIfNoSpecifiedTests=false` | 1.25 |
| **T-7** Repositories in transactions | `@Transactional(readOnly = true)` on the 7 repository interfaces (+ `TestRecordRepository` in `src/test`), `MANDATORY` on `findWithLockById` | `SocietyIsolationIT.everyKindOfQueryIsLimitedToTheSociety` green unchanged | AC-3.4 (robustness), AC-4.6 | `-Dit.test=SocietyIsolationIT` | 0.25 |
| **T-8** Narrow paths | `AccessDirectory`, `SocietyStore`, `PeopleCommandService`, `SetupCommand`, `ResidentAccessService` (5.2) | the X-tests of 5.3 green unchanged | AC-5.2, 5.4, 5.5, 7.1, 7.3 | `-Dit.test='LoginCodeIT,RefreshAndLogoutIT,SessionAuthenticationIT,FirstSetupIT,PeopleWriteIT,PeopleTesterIT,FamilyLinkIT,FlatImportIT,ImportExportTesterIT,ConstraintErrorsIT'` | 0.5 |
| **T-9** Build rules | `GuardRails` lists and rules G-F24-1 to G-F24-4 (9.5), bad examples, `SqlNameRules` + `SqlNameRulesTest` | `GuardRailRulesTest`, `GuardRailBadExamplesTest`, `SqlNameRulesTest`, `ResourceRulesTest` green | AC-5.6, AC-6.3 | `.\mvnw.cmd -B test -Dtest='GuardRail*Test,SqlNameRulesTest,ResourceRulesTest'` | 0.75 |
| **T-10** Error answer | `GlobalExceptionHandler` (5.2); `GlobalExceptionHandlerRlsTest` (unit); test probe `RlsRefusalProbeController` under `/api/v1/_probe/rls-refusal` in `src/test/.../testsupport/probe` + `RlsRefusalProbeIT` | both green | AC-10.7 | `-Dtest=GlobalExceptionHandlerRlsTest`, `-Dit.test=RlsRefusalProbeIT` | 0.25 |
| **T-11** New and turned tests | `DatabaseRolesIT`, `RlsInventoryIT`, `RowLevelSecurityIT`, `RowLevelSecurityNestingIT`, `PlatformTablesRlsIT`, `SocietySwitchIT`, `AuthCleanupAcrossSocietiesIT` (10.2); `NativeSqlTenancyIT` two tests turned (AC-4.4); `SocietyIsolationIT.platformWork…` turned (R-1); `HealthAndFlywayIT` version list + `"12"`, `"9001"` (R-2); `FirstSetupIT` new assertion and test | all green | AC-2.1 to 2.4, 3.1 to 3.7, 4.1 to 4.4, 5.1, 5.3, 5.5, 6.1, 6.2, 7.2, 7.5, 8.1, 9.1 | `-Dit.test='DatabaseRolesIT,RlsInventoryIT,RowLevelSecurity*IT,PlatformTablesRlsIT,SocietySwitchIT,AuthCleanupAcrossSocietiesIT,NativeSqlTenancyIT,SocietyIsolationIT'` | 1.5 |
| **T-12** CI | `ci.yml` job `e2e`: job env `DB_USERNAME: hsp_app`, `DB_PASSWORD: hsp_app_local_only` (LOCAL ONLY, same as `.env.example`); new step after "services · …": `services · the application role exists (F-024)`: `docker exec hsp-postgres-1 psql -U hsp -d postgres -Atc "select rolname from pg_roles where rolname = 'hsp_app' and not rolsuper and not rolbypassrls" \| grep -qx hsp_app`. Job `backend`: nothing (Testcontainers does it). No other CI change (B-015 not touched) | CI green, all three jobs | AC-8.4, AC-2.7, AC-10.3, AC-10.4 | `gh run list --branch feature/F-024-row-level-security -L 1`; `gh run view <id>` | 0.25 |
| **T-13** Verification and notes | Full suite ×2; Playwright ×2 on new databases (10.3); existing-volume run on a copy (10.5); migration safety (10.4); EXPLAIN (10.6); durations vs run 49966931792; dev-notes self-verification of all 56 ACs; `FEATURE_REGISTRY.md` entries for `DatabaseSocietyBinder`, `SocietyBindingJpaDialect`, `DatabaseRoleCheck`, `OwnerJdbc`, `TestDatabase`, `RlsInventoryIT`, schema `hsp_rls` and its functions, the init script | every AC ✅ with evidence | AC-1.2, 4.5, 7.3, 7.4, 8.3, 8.4, 10.1, 10.2, 10.5, 10.6 | 10.3 to 10.6 | 1.0 |
| | | | | **Total** | **8.0 developer days** |

**Honest estimate: 8.0 developer days** (plan said "about 2 days"; the difference is the platform tables, the switch prevention, the four environments and about 45 test files; already known risk of 2026-12-17). Tester: about 1.5 days; security tester: about 1 day.

### 9.1 Requirements notes for the developer (resolved conflicts, no product-owner question)
- **R-1** `SocietyIsolationIT.platformWorkSeesEverySocietyButCannotCreateSocietyRecords` asserts that `runAsPlatform` sees every society. AC-3.5 (and BR-1) says the database shows `PLATFORM` no row. AC-3.5 wins (more specific, matches the BA's note "nothing in production uses `runAsPlatform`"). The test is turned round like the `knownGap_` tests: renamed `platformWorkSeesNoSocietyRowInTheDatabaseAndCannotCreateSocietyRecords`, first assertion `isEmpty()`, the save refusal and the `PLATFORM` count unchanged. This is the only assertion change besides AC-1.x, AC-4.4 and R-2; listed for the tester and the Manager.
- **R-2** `HealthAndFlywayIT.flywayRecordedBaselineAndTestMigrationSuccessfully` lists the applied versions: `"12"` after `"11"` and `"9001"` after `"9000"` are added (a new migration always changes this list). Nothing removed.
- **R-3** AC-3.3 and AC-4.3 expect "0 rows affected" for `DELETE`; with D-4 the app role has no `DELETE` on S and P tables, so PostgreSQL answers `permission denied` (42501) and nothing changes. That is stronger. Tests assert "refused or 0 rows, row unchanged (read through the owner)". On `test_record` (DELETE granted) the answer is 0 rows.

### 9.2 Files outside Java (exact content)
**`infra/postgres/initdb/10-hsp-app-role.sh`** (verified on postgres:16.16-alpine, new volume and second run):
```sh
#!/bin/sh
# HSP F-024 (ADR-012 D-7): creates or updates the APPLICATION database role. Idempotent; safe to run again.
# Runs by itself on a NEW volume (docker-entrypoint-initdb.d) and by hand on an existing one: pnpm db:app-role
# (= docker compose exec postgres sh /docker-entrypoint-initdb.d/10-hsp-app-role.sh). Testcontainers and CI use it too.
# The role owns nothing and has no special power; its grants come from the Flyway migration V12.
# No 'set -u': the postgres entrypoint may source this file. LOCAL ONLY default password, see .env.example.
set -e
APP_USER="${HSP_APP_DB_USER:-hsp_app}"
APP_PASSWORD="${HSP_APP_DB_PASSWORD:-}"
if [ -z "$APP_PASSWORD" ]; then
  echo "HSP_APP_DB_PASSWORD is not set" >&2; exit 1
fi
if [ "$APP_USER" = "$POSTGRES_USER" ]; then
  echo "HSP_APP_DB_USER must not be the table owner ($POSTGRES_USER)" >&2; exit 1
fi
psql -v ON_ERROR_STOP=1 --username "$POSTGRES_USER" --dbname "${POSTGRES_DB:-$POSTGRES_USER}" \
  --set=app_user="$APP_USER" --set=app_password="$APP_PASSWORD" <<'SQL'
SELECT format('CREATE ROLE %I LOGIN', :'app_user')
 WHERE NOT EXISTS (SELECT 1 FROM pg_roles WHERE rolname = :'app_user') \gexec
SELECT format('ALTER ROLE %I LOGIN NOSUPERUSER NOCREATEDB NOCREATEROLE NOREPLICATION NOBYPASSRLS PASSWORD %L',
              :'app_user', :'app_password') \gexec
SQL
echo "HSP application role ${APP_USER} is ready"

```
**`.env.example`** (replace the three `DB_` lines):
```
# JDBC URL of the PostgreSQL database
DB_URL=jdbc:postgresql://localhost:5432/hsp
# F-024: the application connects as the APPLICATION ROLE: it owns no table and is bound by row-level security.
# compose.yaml creates it on a new volume from these two values; on an existing volume run once: pnpm db:app-role
DB_USERNAME=hsp_app
DB_PASSWORD=hsp_app_local_only
# F-024: the table OWNER (= POSTGRES_USER below). Used only by Flyway to migrate at start-up, never by the running app.
DB_OWNER_USERNAME=hsp
DB_OWNER_PASSWORD=hsp_local_only
```
**`README.md`**, new section "Database users" (after the infra step): two users (owner `hsp` = `POSTGRES_USER`, used by Flyway, the e2e helpers and `psql`; application role `hsp_app` = `DB_USERNAME`, bound by row-level security); a new volume needs nothing; **an existing volume from before F-024**: copy the four `DB_` lines from `.env.example` into `.env`, run `pnpm infra:up` and `pnpm db:app-role` once, then start the backend; the start refuses `DB_USERNAME=hsp` with a message that points here; servers (later, B-004): create both users, give the application role no other rights, set the four variables.

### 9.3 Test infrastructure (exact API)
```java
package com.hsp.common.testsupport;
/** TEST ONLY. A PostgreSQL container with the two users of F-024 (ADR-012 D-7, D-9). */
public final class TestDatabase {
    public static final String APP_USER = "hsp_app";
    public static final String APP_PASSWORD = "hsp_app_local_only";        // LOCAL ONLY, test containers
    /** The image of TestImages.POSTGRES with the init script of infra/ copied in (mode 0755) and HSP_APP_DB_USER/PASSWORD set. */
    public static PostgreSQLContainer newContainer();                      // MountableFile.forHostPath(Path.of("..", "infra", "postgres", "initdb", "10-hsp-app-role.sh"), 0755)
    /** spring.datasource.url/username/password = container URL + app role; spring.flyway.user/password = container user (owner). */
    public static void register(DynamicPropertyRegistry registry, PostgreSQLContainer container);
}

/** TEST ONLY. The table owner, NOT bound by row-level security: set-up across societies and inspection.
 *  Never use it for the read a test asserts about isolation (AC-8.2). */
public final class OwnerJdbc {
    public static JdbcTemplate template();                                 // on AbstractIntegrationTest.POSTGRES
    public static JdbcClient client();
    public static DataSource dataSource();                                 // one HikariDataSource, max 4, pool name "owner-test-helper"
    public static JdbcTemplate template(PostgreSQLContainer container);    // for FirstSetupIT's own container (cached per container)
}
```
`AbstractIntegrationTest`: remove `@ServiceConnection`; `protected static final PostgreSQLContainer POSTGRES = TestDatabase.newContainer();` started in the static block as today; add `@DynamicPropertySource static void databaseUsers(DynamicPropertyRegistry r) { TestDatabase.register(r, POSTGRES); }`. One container per run stays.

`TestLogin` (verified in the spike):
- `society()`: `UUID id = UUID.randomUUID(); return SocietyContext.runAs(id, () -> tx.execute(s -> { store.insert(id, name, clock.instant(), "system"); return societies.findById(id).orElseThrow(); }));` with `SocietyStore store`, `TransactionTemplate tx` injected.
- `member(...)`: person and membership in **one** transaction of the society: `SocietyContext.runAs(society.getId(), () -> tx.execute(s -> { Person person = persons.save(new Person(name, mobile)); return members.save(new Member(person, …)); }))`.

`FirstSetupIT`: `static final PostgreSQLContainer POSTGRES = TestDatabase.newContainer();`, no `@ServiceConnection`, `@DynamicPropertySource` with `TestDatabase.register`, `JdbcTemplate jdbc = OwnerJdbc.template(POSTGRES);`, and in `command(...)` the arguments `--spring.datasource.username=hsp_app --spring.datasource.password=hsp_app_local_only --spring.flyway.user=<container user> --spring.flyway.password=<container password>` (the URL argument stays). `StartWithoutSenderIT`: `--DB_USERNAME=hsp_app --DB_PASSWORD=hsp_app_local_only --DB_OWNER_USERNAME=<POSTGRES user> --DB_OWNER_PASSWORD=<POSTGRES password>`. `FlywayChecksumIT`: `--spring.datasource.username=hsp_app --spring.datasource.password=… --spring.flyway.user=<POSTGRES user> --spring.flyway.password=…` (the role check passes, then Flyway reports the checksum as today).

### 9.4 The test files that switch to the owner helper
Find them: `grep -rlE "JdbcTemplate|JdbcClient|DataSource" backend/src/test/java` (45 files; `BadDirectSql`, `GuardRailBadExamplesTest` are build-rule files and stay). Mechanical change in each of the other 43: `@Autowired JdbcTemplate jdbc;` → `JdbcTemplate jdbc = OwnerJdbc.template();` (+ import). Verified in the spike: after this, the T-8 changes and `TestLogin`, the suite ran 449 tests and every remaining failure belonged to a category listed here.

Files that need a decision per statement (they use the test's `jdbc` **inside** an application transaction or depend on the same connection). Rule: a statement that must be part of the application's transaction or connection keeps an `@Autowired JdbcTemplate appJdbc` (app role, bound); set-up and inspection outside use `jdbc` (owner):
| File | What to do |
|---|---|
| `HibernateQueryFactsIT` | `probe(...)` reads `current_setting('hsp.probe')` on the app connection → `appJdbc`. Society via `TestLogin` (already) |
| `NativeSqlTenancyIT` | `nameInDatabase()` → owner (AC-4.4); the native statements stay on `em` (app) |
| `SocietyIsolationIT` | line 104 count → owner; R-1 |
| `ConstraintErrorsIT` (race test) | the racing insert must hold the unique index in an **open** transaction: use `OwnerJdbc.dataSource().getConnection()` with `setAutoCommit(false)`, insert, wait, rollback (the owner connection is not bound by RLS, the lock wait is the same); the `pg_locks` read → owner |
| `MemberPersistenceIT` | `societies.save(new Society(..))` → `TestLogin.society()`; persons without membership cannot be read or updated by the app role any more: tests that only insert (`oneMobileNumberIsOnePerson`, `theMobileNumberIsStoredInOneFormat`) wrap the save in `runAs(s.getId(), …)`; tests that update, delete or read a person back create person + membership in one bound transaction (`TestLogin.member`) or read through the owner. Assertions unchanged |
| `AuditLogIT` | inspection → owner; the append-only checks stay on the owner (they test the trigger, which binds the owner too) |
| `LoginSecurityIT` | inspection and trigger checks → owner |
| `FlatImportAtomicIT` | inspection after the failed import → owner |
| `FlatImportIT.aSecondImportOfTheSameSocietyIsRefusedAtOnceWhileOneRuns` | `jdbc.getDataSource().getConnection()` → `OwnerJdbc.dataSource().getConnection()` (advisory locks are shared by all users) |

Any other test that creates `Society` or `Person` through a repository outside a bound transaction moves to `TestLogin` the same way. Never weaken an assertion; if a test cannot keep its assertion, stop and write it in `03-dev-notes.md` for the tester.

### 9.5 Build rules (ADR-007 amendment)
| Id | Rule | Allowed | Bad example (`src/test/java/com/hsp/badexamples/`) |
|---|---|---|---|
| list | `DIRECT_SQL_ALLOWED` += `com.hsp.common.tenancy.DatabaseSocietyBinder`, `SocietyBindingJpaDialect`, `RowLevelSecurityConfig`, `DatabaseRoleCheck`; `ENTITY_MANAGER_ALLOWED` += `SocietyBindingJpaDialect`; `SOCIETY_CONTEXT_ALLOWED` += `com.hsp.setup.SetupCommand` → `runAs` | – | existing |
| G-F24-1 `SOCIETY_BINDING_ONLY_IN_TENANCY` | calls or method references of `DatabaseSocietyBinder.bindCurrentSociety`, `loadKey` | package `com.hsp.common.tenancy` | `BadSocietyBinding` (calls `bindCurrentSociety`) |
| G-F24-2 `NARROW_PATHS_ONLY_FROM_THEIR_CALLERS` | `AccessDirectory.findByMobile`, `recordLogin` ← `LoginCodeService`; `loadAccess` ← `SessionService`, `SessionAuthenticator`; `mobileInUse`, `societyOfMobile` ← `PeopleCommandService`; `mobilesInUse` ← `ResidentAccessService`; `SocietyStore.anyExists`, `insert` ← `FirstSetupService`; `PeopleCommandService.societyOfMobile` ← `SetupCommand` | as listed | `BadNarrowPathCaller` (calls `mobileInUse` and `anyExists`) |
| G-F24-3 `REPOSITORIES_RUN_IN_READ_ONLY_TRANSACTIONS` | every interface assignable to `org.springframework.data.repository.Repository` (except `HspRepository`) carries `@Transactional(readOnly = true)` (`org.springframework.transaction.annotation`) | – | `BadRepositoryWithoutTransaction` (`@NoRepositoryBean`, so Spring Data does not create it) |
| G-F24-4 `SqlNameRules` (source text, like `ResourceRules`) | in `src/main/java/**/*.java`: `bind_society`, `set_config`, `hsp.society_id`, `binding_key` only in `DatabaseSocietyBinder.java`; `access_by_mobile`, `access_by_member`, `record_login`, `mobile_in_use`, `mobiles_in_use`, `society_of_mobile` only in `AccessDirectory.java`; `any_society_exists` only in `SocietyStore.java`; any other `hsp_rls.` nowhere | as listed | own failing example: the check runs on a temp folder with a file holding `select set_config(` and `hsp_rls.mobile_in_use(` and must report both |

Tests: `GuardRailBadExamplesTest.f024_societyBindingOutsideTenancyIsRefused`, `f024_narrowPathOutsideItsCallerIsRefused`, `f024_repositoryWithoutReadOnlyTransactionIsRefused`; `GuardRailRulesTest` runs the 3 new rules on production classes; `SqlNameRulesTest.productionSourcesUseTheSqlNamesOnlyInTheirClass`, `SqlNameRulesTest.theCheckFindsForbiddenNamesInAnotherFile`.

## 10. Test strategy hints
### 10.1 Rules
- Every new IT extends `AbstractIntegrationTest` (app role). Assert isolation through the **app** paths (`em`, `@Autowired JdbcTemplate appJdbc`, MockMvc); prove "B unchanged" through `OwnerJdbc` (AC-8.2).
- One-connection tests (`RowLevelSecurityIT`, `SocietySwitchIT`) use `@TestPropertySource(properties = "spring.datasource.hikari.maximum-pool-size=1")` (one shared extra context). Never `REQUIRES_NEW` there (needs a second connection): that case lives in `RowLevelSecurityNestingIT` with the normal pool.
- Check the physical connection with `select pg_backend_pid()` in both transactions.

### 10.2 AC → test mapping (all 56 ACs)
Type: U = unit (`./mvnw -B test`), IT = integration (`./mvnw -B verify`, CI `backend`), E2E = Playwright, CI = GitHub job, DOC = recorded command output or file diff.
| AC | Test class · method (or evidence) | Type | Task |
|---|---|---|---|
| 1.1 | diff of `SecurityStructureIT`, `FlatHistoryAndListIT`, `OwnerLinkIT`, `FlatExportIT`, `WingIT`; `grep -rn "order by occurred_at" backend/src/test` | DOC | T-1 |
| 1.2 | `SecurityStructureIT` ×10 alone + full `verify` ×2 | IT | T-1 |
| 1.3 | commit `F-024: dev — T-1 B-023 audit order in tests` touches only `backend/src/test/` | DOC | T-1 |
| 1.4 | `git log --oneline housing_society_1..HEAD` (T-1 before T-3) | DOC | T-1 |
| 2.1 | `DatabaseRolesIT.appRoleHasNoSpecialPowersOwnsNothingAndIsNotInTheOwnerRole` | IT | T-11 |
| 2.2 | `DatabaseRolesIT.everyDataPathRunsAsTheAppRoleAndFlywayAsTheOwner` (JPA native `select current_user`, `JdbcClient` in tx, `TransactionTemplate`; `flyway_schema_history.installed_by` of `12` = owner, read via `OwnerJdbc`) | IT | T-11 |
| 2.3 | `DatabaseRolesIT.appRoleCannotChangeSchemaSecurityOrIdentity` (`@ParameterizedTest`, the 8 statements + `create or replace function hsp_rls.current_society…`, `select key from hsp_rls.binding_key`), `DatabaseRolesIT.rowSecurityOffDoesNotShowAnotherSociety` | IT | T-11 |
| 2.4 | `RlsInventoryIT.appRolePrivilegesEqualTheDesignMatrix` (`has_table_privilege` for SELECT, INSERT, UPDATE, DELETE, TRUNCATE, REFERENCES, TRIGGER on every table of 4.3) | IT | T-11 |
| 2.5 | `StartupSettingsGuardTest.ownerVariablesAreRequiredOutsideLocalAndTest`, `.localAndTestHaveOwnerDefaults`, `.noValueIsPrinted`; `.env.example` diff | U, DOC | T-5 |
| 2.6 | `StartupSettingsGuardTest.theOwnerAsAppUserIsRefusedInEveryProfile`, `.anAppUserThatIsNotAPlainNameIsRefused`; `DatabaseRolesIT.aStartAsASuperuserIsRefusedWithReasonAndFix` (owner creates a throw-away superuser `hsp_f024_super` in the container, `SpringApplication` with it as `spring.datasource.username` → message contains "is a superuser" and "pnpm db:app-role", not the password); message once in dev notes | U, IT | T-5, T-11 |
| 2.7 | CI step `secrets · gitleaks` green; `grep -rn "PASSWORD" backend/src/main/resources/db` empty | CI | T-12 |
| 3.1 | `RowLevelSecurityIT.theSocietyIsSetForEveryStatementOfATransaction` (JPA, `JdbcClient` in `@Transactional` service of `testrecord`, `TransactionTemplate`; first statement included) | IT | T-11 |
| 3.2 | `RowLevelSecurityIT.afterCommitRollbackOrExceptionTheNextTransactionHasNoSociety` (same `pg_backend_pid`, all 7 S/P tables + `test_record` count 0, setting `''`) | IT | T-11 |
| 3.3 | `RowLevelSecurityIT.failClosedOnAFreshConnection`, `.failClosedOnAReusedConnection` (read 0 rows, no error; update 0; insert refused) | IT | T-11 |
| 3.4 | `RowLevelSecurityIT.anAutoCommitStatementSeesNoRows` (answer: no rows) | IT | T-11 |
| 3.5 | `RowLevelSecurityIT.platformAndNoSocietySeeNoRows`; `SocietyIsolationIT.platformWorkSeesNoSocietyRowInTheDatabaseAndCannotCreateSocietyRecords` (R-1) | IT | T-11 |
| 3.6 | `RowLevelSecurityNestingIT.requiresNewKeepsTheSociety`, `.runAsAfterATransactionSwitchesTheNextTransaction`; `SocietyIsolationIT.switchingSocietyInsideATransactionIsRefused` unchanged | IT | T-11 |
| 3.7 | `RowLevelSecurityIT.twoRequestsInARowOnOneConnectionSeeOnlyTheirSociety` (MockMvc, admin A then admin B, `GET /api/v1/flats` and `GET /api/v1/people`) | IT | T-11 |
| 4.1 | `RlsInventoryIT.everyTableIsClassifiedWithItsRowSecurityAndPolicies` | IT | T-11 |
| 4.2 | `RowLevelSecurityIT.aNativeSelectSeesOnlyTheOwnSociety` (`@ParameterizedTest` over `society_member, wing, flat, tenancy, flat_link, test_record`) | IT | T-11 |
| 4.3 | `RowLevelSecurityIT.nativeWritesCannotReachAnotherSociety` (same tables: update/delete of B by id → 0 rows or refused, B unchanged via owner; insert with B refused; `set society_id = B` refused) | IT | T-11 |
| 4.4 | `NativeSqlTenancyIT.nativeSqlAndJdbcCannotReadAcrossSocieties`, `.nativeSqlCannotWriteAcrossSocieties`; `grep -c knownGap_ NativeSqlTenancyIT.java` = 0 | IT | T-11 |
| 4.5 | EXPLAIN of 10.6 in dev notes (3 plans); tester re-runs (a) | DOC | T-13 |
| 4.6 | `SocietyIsolationIT` (other 6 tests), `DetachedEntityCrossSocietyIT`, 3 non-gap tests of `NativeSqlTenancyIT` unchanged | IT | T-6, T-11 |
| 5.1 | `PlatformTablesRlsIT.societyShowsOnlyTheOwnRowAndCannotBeDeleted` | IT | T-11 |
| 5.2 | `FirstSetupIT` unchanged + new assertion in `runningItAgainChangesNothing` ("count of society = 1" via owner) + new `aDatabaseWithAnotherSocietyGetsNoSecondSociety`; CI `e2e` step "first society and admin" | IT, CI | T-8, T-11 |
| 5.3 | `PlatformTablesRlsIT.personShowsOnlyPeopleOfTheOwnSociety` | IT | T-11 |
| 5.4 | the tests listed in 5.3 table, unchanged, green on the app role; list in dev notes | IT | T-8 |
| 5.5 | `PlatformTablesRlsIT.loginPathReturnsOnlyTheAccessFields`, `.numberInUseAnswersOnlyYesOrNo`, `.importLearnsOnlyWhichNumbersAreTaken`, `.narrowFunctionsAreOwnerOwnedSecurityDefinerWithAFixedSearchPath` (`pg_proc.prosecdef`, `proconfig` contains `search_path=pg_catalog, pg_temp`, `proowner` = owner) | IT | T-11 |
| 5.6 | `GuardRailBadExamplesTest.f024_narrowPathOutsideItsCallerIsRefused`; `SqlNameRulesTest` both; `GuardRailRulesTest` | U | T-9 |
| 6.1 | `SocietySwitchIT.aStatementCannotSwitchTheSociety` (`@ParameterizedTest`: `select set_config(…, true)`, `select pg_catalog.set_config(…)`, HQL `function('set_config', …)` through `em` (refused by the build rule; at run time it gives NULL society), `set_config(…, false)`, `SET LOCAL hsp.society_id = '<B>'`, `SET hsp.society_id = '<B>'`, replay of a B value, `bind_society(B, proofOfA)` → error) then read `society_member`, `flat`, `person` of B = 0, update 0, insert refused | IT | T-11 |
| 6.2 | `SocietySwitchIT.afterASwitchAttemptTheNextTransactionIsNormal` (pool 1: next with B sees B; with none sees 0) | IT | T-11 |
| 6.3 | `GuardRailBadExamplesTest.f024_societyBindingOutsideTenancyIsRefused`; `SqlNameRulesTest` | U | T-9 |
| 6.4 | D-5 = prevention; no detection decision; no Manager approval needed | DOC | – |
| 7.1 | `LoginCodeIT`, `LoginSecurityIT`, `RefreshAndLogoutIT`, `SessionAuthenticationIT` unchanged green | IT | T-8 |
| 7.2 | `AuthCleanupAcrossSocietiesIT.cleanUpRemovesOldRowsOfEverySociety` (codes, failures, ended sessions with tokens of two societies; `run()` with no context; rows gone via owner) | IT | T-11 |
| 7.3 | `FirstSetupIT` (jar-mode `command(...)` for `setup` and `change-mobile`); one manual `pnpm setup:first-society` on a new local database in dev notes | IT, DOC | T-8, T-13 |
| 7.4 | `HealthAndFlywayIT` green; CI `e2e` step "start and wait for the health check" | IT, CI | T-6, T-12 |
| 7.5 | `AuditLogIT` green; `DatabaseRolesIT.auditLogIsInsertOnlyForTheAppRole` | IT | T-11 |
| 7.6 | ADR-012 "Rules for later features", ADR-007 amendment, `ARCHITECTURE.md` (written by the architect) | DOC | done |
| 8.1 | `DatabaseRolesIT.everyDataPathRunsAsTheAppRoleAndFlywayAsTheOwner` | IT | T-6 |
| 8.2 | `git diff housing_society_1 -- backend/src/test` summary in dev notes; `OwnerJdbc` in registry | DOC | T-6 |
| 8.3 | new volume and existing-volume runs (10.5) in dev notes | DOC | T-13 |
| 8.4 | CI run id of the last push, three jobs green | CI | T-12 |
| 8.5 | Playwright 72/72 (AC-10.2) with unchanged `web/e2e` files | E2E | T-13 |
| 8.6 | diff of `README.md`, `.env.example`, `web/README.md`; tester follows README on a new volume | DOC | T-3 |
| 9.1 | `RlsInventoryIT.everyTableIsClassifiedWithItsRowSecurityAndPolicies`, `.aSocietyTableWithoutPolicyIsReported` (own failing example: owner creates `f024_probe(id uuid, society_id uuid)` in a transaction that is rolled back, the check function must name it), `.anUnclassifiedTableIsReported` | IT | T-11 |
| 9.2 | V12 header; ADR-012; `ARCHITECTURE.md` | DOC | T-4, done |
| 9.3 | ADR-012, ADR-007 amendment, `ARCHITECTURE.md`, `FEATURE_REGISTRY.md` | DOC | done + T-13 |
| 10.1 | counts at base (T-2) and final, ×2 local + CI | IT, CI | T-13 |
| 10.2 | Playwright ×2 on a new database (10.3) | E2E | T-13 |
| 10.3 | CI `frontend` green | CI | T-12 |
| 10.4 | CI step "API contract must be committed" | CI | T-12 |
| 10.5 | durations of "mvn verify" and "Playwright" vs run 49966931792 | DOC | T-13 |
| 10.6 | 10.4 procedure on an empty and on a V11 copy | DOC | T-13 |
| 10.7 | `GlobalExceptionHandlerRlsTest.aRefusalOfTheDatabaseIsAGeneric500WithTheTableInTheLog`; `RlsRefusalProbeIT.aPolicyRefusalReachingTheApiIsAGenericProblem` | U, IT | T-10 |

### 10.3 Commands for the tester
```powershell
# backend, whole suite (twice); Windows
cd backend; .\mvnw.cmd -B verify; .\mvnw.cmd -B verify
# one class alone, 10 times (AC-1.2)
for ($i=1; $i -le 10; $i++) { .\mvnw.cmd -B verify "-Dit.test=SecurityStructureIT" "-Dtest=none" "-Dsurefire.failIfNoSpecifiedTests=false" }
# the new F-024 classes
.\mvnw.cmd -B verify "-Dit.test=DatabaseRolesIT,RlsInventoryIT,RowLevelSecurity*IT,PlatformTablesRlsIT,SocietySwitchIT,AuthCleanupAcrossSocietiesIT,NativeSqlTenancyIT,SocietyIsolationIT,FirstSetupIT,RlsRefusalProbeIT" "-Dtest=GuardRail*Test,SqlNameRulesTest,StartupSettingsGuardTest,DatabaseSocietyBinderTest,GlobalExceptionHandlerRlsTest" "-Dsurefire.failIfNoSpecifiedTests=false"
```
Playwright, **twice, each on a NEW database** (never `hsp`; names are examples, take unused ones):
```bash
pnpm infra:up                                   # new volume: hsp_app is created; existing volume: run "pnpm db:app-role" once
docker exec hsp-postgres-1 psql -U hsp -d postgres -c "CREATE DATABASE hsp_f024_e2e1"
cd backend && ./mvnw -B -q -DskipTests package && cd ..
DB_URL=jdbc:postgresql://localhost:5432/hsp_f024_e2e1 HSP_SETUP_SOCIETY_NAME="Green Meadows Society" HSP_SETUP_ADMIN_NAME="Asha Patil" HSP_SETUP_ADMIN_MOBILE=9000000101 SPRING_PROFILES_ACTIVE=local java -jar backend/target/hsp-backend-*.jar setup
DB_URL=jdbc:postgresql://localhost:5432/hsp_f024_e2e1 SPRING_PROFILES_ACTIVE=local java -jar backend/target/hsp-backend-*.jar   # terminal 1
pnpm --filter @hsp/web build && (cd web && pnpm exec next start -p 3000)                                                          # terminal 2
E2E_DATABASE=hsp_f024_e2e1 pnpm --filter @hsp/web e2e                                                                             # run 1 and run 2, no reset between
# second database: repeat with hsp_f024_e2e2
```
CI: workflow `CI`, jobs `backend` (steps `secrets · gitleaks`, `backend · mvn verify`, `contract · API contract must be committed`), `frontend`, `e2e` (steps `services · …`, `services · the application role exists (F-024)`, `backend · first society and admin`, `backend · start and wait for the health check`, `e2e · Playwright…`): `gh run list --branch feature/F-024-row-level-security -L 3` then `gh run view <id> --log-failed`. A Docker Hub 401/429 at "pull image" is re-run, not counted (B-025).

### 10.4 Migration safety procedure (AC-10.6)
Checksum script (run as owner before and after; identical output required):
```sql
SELECT t.relname, (xpath('/row/c/text()', query_to_xml(format(
  'select count(*) as c from %I', t.relname), false, true, '')))[1]::text AS rows,
  (xpath('/row/m/text()', query_to_xml(format(
  'select md5(coalesce(string_agg(x::text, %L order by x.id::text), %L)) as m from %I x', '', '', t.relname), false, true, '')))[1]::text AS checksum
FROM pg_class t JOIN pg_namespace n ON n.oid = t.relnamespace
WHERE n.nspname = 'public' AND t.relkind = 'r' AND t.relname <> 'flyway_schema_history'
ORDER BY 1;
```
(a) Empty: new database, start the F-024 jar once (Flyway runs), script shows 0 rows everywhere except what set-up would add (run before set-up). (b) V11 with data: `CREATE DATABASE hsp_f024_v11copy TEMPLATE <an F-003 e2e database after a full Playwright run, e.g. hsp_f002_web>` (no session may be connected to the template), run the script, start the F-024 jar against the copy (`DB_URL=…/hsp_f024_v11copy`), run the script again, compare; `select version, checksum from flyway_schema_history order by installed_rank` shows `1`..`11` unchanged and `12` added. `git diff housing_society_1 -- backend/src/main/resources/db/migration/V1__baseline.sql … V11__tenancy_flat_link.sql` is empty.

### 10.5 Local volumes (AC-8.3)
- **New volume**: `docker compose down -v` (only on the developer's own throw-away data) → `pnpm infra:up` → backend start with the new `.env` → health UP; no manual SQL.
- **Existing volume, on a copy** (never on a volume with data you did not make): `docker volume create hsp_f024_copy`; `docker run --rm -v hsp_hsp-pg:/from -v hsp_f024_copy:/to alpine sh -c "cp -a /from/. /to/"` (with `pnpm infra:down` first); start a second container on it: `docker run -d --name hsp-f024-copy -p 127.0.0.1:55433:5432 -e POSTGRES_USER=hsp -e POSTGRES_PASSWORD=hsp_local_only -e HSP_APP_DB_USER=hsp_app -e HSP_APP_DB_PASSWORD=hsp_app_local_only -v hsp_f024_copy:/var/lib/postgresql/data -v "$PWD/infra/postgres/initdb:/docker-entrypoint-initdb.d:ro" postgres:16.16-alpine` (the init folder does **not** run: data exists); backend with the **old** `.env` values (`DB_USERNAME=hsp`, `DB_URL=…:55433/hsp`) → refused with the `StartupSettingsGuard` text; with the new values → refused "cannot log in … run pnpm db:app-role"; `docker exec hsp-f024-copy sh /docker-entrypoint-initdb.d/10-hsp-app-role.sh` (= what `pnpm db:app-role` does on the compose container) → start → Flyway applies V12 → health UP. Record the three outputs.

### 10.6 Index use (AC-4.5)
As owner, load 2 societies × 500 flats with people, memberships and links (the DO block of section 13, T5 set-up), `ANALYZE`; then as the app role in a bound transaction (`psql -U hsp_app`, `select hsp_rls.bind_society('<A>', decode('<proof hex>','hex'))`, the proof read as owner with `select encode(hsp_rls.mac('society:<A>'),'hex')`): `EXPLAIN (ANALYZE, COSTS OFF)` of (a) the flat page of one wing, (b) membership by person, (c) current links of a member. Expected (seen in the spike): (a) `Bitmap Index Scan on ix_flat_society_wing`, (b) `Index Scan using ix_member_person_society`, (c) `Index Scan using ix_flat_link_member`; the policy appears as a one-time filter on an InitPlan.

## 11. Risks & decisions (ADRs)
| # | Risk | Mitigation |
|---|---|---|
| K-1 | A production path reads S/P tables outside a transaction and now gets nothing | Repository rule G-F24-3 (all repository methods transactional); the full suite (449 IT) runs on the app role; spike found no such production path beyond the login reads moved to functions |
| K-2 | A test set-up hides a real failure by using the owner | AC-8.2 rule; tester reads the `backend/src/test` diff; isolation reads always through the app |
| K-3 | Speed: ~0.03 ms per `current_society()` call and one bind statement per transaction | Measured (section 13); AC-10.5 budget 15 %. If exceeded: find the test classes that grew and report to the Manager. Skipping the bind for some transactions is **not** an allowed fix (fail closed) |
| K-4 | Init script not executable on Linux CI or with CRLF | `git add --chmod=+x`; `.gitattributes` forces LF; CI step "application role exists" fails loudly |
| K-5 | Old local `.env` (`DB_USERNAME=hsp`) | Guard refuses with the README pointer (AC-2.6) |
| K-6 | A future Spring change of `JpaTransactionManager`/`HibernateJpaDialect` bypasses the hook | `RowLevelSecurityIT.theSocietyIsSetForEveryStatementOfATransaction` fails at once (every statement would see 0 rows; most ITs would fail too) |
| K-7 | Key rotation | Owner runs `UPDATE hsp_rls.binding_key SET key = sha256(…)` and restarts the application; documented in ADR-012 consequences |
| K-8 | Owner password in the app environment (D-11) | Only for the server (B-004); noted |
| K-9 | Flyway placeholder `${approle}` with a strange name | Guard: plain lower-case name only |
| K-10 | `pg_stats` leaking values | PostgreSQL hides statistics of tables with active RLS from non-bypass users (`row_security_active`) |

ADRs: **ADR-012** (new, D-1 to D-12). **ADR-007** amended (lists, rules G-F24-1 to 4; section 5 now points to ADR-012). Stack unchanged (no new dependency; no `pgcrypto`).

## 12. AC → design mapping
| AC | Task(s) | Where in the design |
|---|---|---|
| 1.1–1.4 | T-1 | 9 (T-1) |
| 2.1 | T-3, T-4, T-11 | D-7, 9.2 script, 4.3 |
| 2.2 | T-4, T-5, T-6 | 5.2 config, D-7 |
| 2.3 | T-4, T-11 | 7 hardening |
| 2.4 | T-4, T-11 | 4.3 |
| 2.5 | T-5, T-3 | 5.2 guard, 9.2 `.env.example` |
| 2.6 | T-5 | 5.1 `DatabaseRoleCheck`, 5.2 guard |
| 2.7 | T-3, T-12 | 9.2 |
| 3.1–3.7 | T-5, T-7, T-11 | 5.4, D-5, D-6 |
| 4.1–4.3 | T-4, T-11 | 4.2, 4.4 |
| 4.4, 4.6 | T-6, T-11 | 9.4 |
| 4.5 | T-4 (index), T-13 | 10.6 |
| 5.1–5.6 | T-4, T-8, T-9, T-11 | D-1, D-2, D-3, 5.3, 9.5 |
| 6.1–6.4 | T-4, T-5, T-9, T-11 | D-5, 7 |
| 7.1–7.6 | T-8, T-11, T-13 | 5.3, ADR-012 rules |
| 8.1–8.6 | T-3, T-6, T-12, T-13 | 9.2, 9.3, 9.4, 10.5 |
| 9.1–9.3 | T-4, T-11, T-13 | 4.2, ADR-012, `ARCHITECTURE.md` |
| 10.1–10.7 | T-10, T-12, T-13 | 10.3 to 10.6, 5.2 |

## 13. What was verified before writing (2026-12-17)
**A. SQL on a throwaway `postgres:16.16-alpine`** (container `f024-spike-pg`, own port, own database `spike`, removed afterwards; the `hsp` database and `hsp-postgres-1` were not touched). Migrations V1 to V11 and V9000 applied as the owner, then the exact V12 and V9001 of this design (placeholder replaced by `hsp_app`), app role created by the exact init script (new volume, then run again: idempotent).
| # | Check | Result |
|---|---|---|
| T1 | Fresh connection, no binding: count on all 8 S/P tables | 0, no error; `UPDATE` 0 rows; `INSERT` wing/person refused (`new row violates row-level security policy`) |
| T1 | Bound to A: society, person, member, wing, flat, test_record | only A's rows |
| T1 | Same connection after commit, no binding: setting is `''` | `current_society()` NULL, 0 rows, no error |
| T1 | After rollback and after an error inside a bound transaction | 0 rows next |
| T1 | `set_config` with `''`, `garbage`, a plain uuid, `uuid/000…` | 0 rows, no error |
| T1 | `bind_society` with a wrong or NULL proof | `ERROR: society binding refused` (42501) |
| T2 | Old ADR-007 expression on a reused connection | `ERROR: invalid input syntax for type uuid: ""` (why D-5 does not use it) |
| T2 | Switch forms inside a transaction of A: `set_config(…,true)`, `pg_catalog.set_config`, `set_config(…,false)`, `SET LOCAL`, `SET`, replay of B's value from an earlier transaction, `bind_society(B, proofA)` | 0 rows of B; insert of B refused; bind refused |
| T2 | After a session-level `set_config`: next transaction without bind / with bind B | 0 rows / B's rows |
| T2 | Writes in A against B: update flat/person/society/test_record of B; `set society_id = B`; insert B; delete flat/society/person; delete test_record | `UPDATE 0` ×4; refused; refused; `permission denied` ×3; `DELETE 0`; owner sees B unchanged |
| T3 | App role: `CREATE TABLE`, `DISABLE`/`NO FORCE` RLS, `DROP POLICY`, `DISABLE TRIGGER ALL`, `TRUNCATE` (flat, login_code), `SET ROLE owner`, `SET SESSION AUTHORIZATION owner`, `SET row_security = off` + select, read key, call `mac`, create/replace function in `hsp_rls` | all refused; `row_security = off` → "query would be affected by row-level security policy"; `CREATE TEMP TABLE` allowed (harmless, section 7) |
| T3 | `audit_log`: insert / select / update / delete | insert ok; others `permission denied` |
| T4 | Narrow functions with no binding: `access_by_mobile`, `access_by_member`, `record_login`, `any_society_exists`, `mobile_in_use`, `mobiles_in_use`, `society_of_mobile` | correct rows across societies, only the listed columns |
| T4 | `login_session` insert with FKs to person/member/society, no binding; `refresh_token` insert; `delete from login_session` | ok; token deleted by cascade without DELETE privilege on `refresh_token` |
| T4 | Set-up: bind a new id, insert society, person (not visible before its membership), membership; `select … for update` on society; insert of another society's id | ok, visible after membership; lock ok; refused |
| T5 | EXPLAIN with 2 × 500 flats/people/links | section 10.6; people list: seq scan of the society's members (half the table, expected) + `Index Only Scan using ix_member_person_society` per row |
| T6–T8 | Cost | `current_society()` ≈ 0.03 ms per call (plpgsql, SQL and no-`SET` variants alike); a one-row select 0.148 ms vs 0.081 ms as owner; `bind_society` ≈ 0.05 ms |
| T9 | `DatabaseRoleCheck.PROBLEMS_SQL` | app role: no row; owner: 5 reasons; a role that is a member of the owner: 2 reasons |
| – | Java MAC (`MessageDigest`, `d.update(k); d.digest(msg)` twice) = SQL `hsp_rls.mac` | identical hex for the same key and message |

`PROBLEMS_SQL` (T9, verified; `:owner` = Flyway user as a bind parameter):
```sql
SELECT problem FROM (
  SELECT 'is a superuser' AS problem FROM pg_catalog.pg_roles WHERE rolname = current_user AND rolsuper
  UNION ALL SELECT 'has BYPASSRLS' FROM pg_catalog.pg_roles WHERE rolname = current_user AND rolbypassrls
  UNION ALL SELECT 'has CREATEROLE, CREATEDB or REPLICATION' FROM pg_catalog.pg_roles
            WHERE rolname = current_user AND (rolcreaterole OR rolcreatedb OR rolreplication)
  UNION ALL SELECT 'is the table owner (DB_OWNER_USERNAME) or a member of it'
            WHERE current_user = :owner OR pg_catalog.pg_has_role(current_user, (SELECT oid FROM pg_catalog.pg_roles WHERE rolname = :owner), 'MEMBER')
  UNION ALL SELECT 'owns tables, functions or schemas of this database' WHERE
       EXISTS (SELECT 1 FROM pg_catalog.pg_class c JOIN pg_catalog.pg_namespace n ON n.oid = c.relnamespace
               WHERE c.relowner = (SELECT oid FROM pg_catalog.pg_roles WHERE rolname = current_user)
                 AND n.nspname NOT IN ('pg_catalog', 'information_schema') AND n.nspname NOT LIKE 'pg_toast%' AND n.nspname NOT LIKE 'pg_temp%')
    OR EXISTS (SELECT 1 FROM pg_catalog.pg_proc p WHERE p.proowner = (SELECT oid FROM pg_catalog.pg_roles WHERE rolname = current_user)
                 AND p.pronamespace NOT IN (SELECT oid FROM pg_catalog.pg_namespace WHERE nspname IN ('pg_catalog', 'information_schema')))
    OR EXISTS (SELECT 1 FROM pg_catalog.pg_namespace n WHERE n.nspowner = (SELECT oid FROM pg_catalog.pg_roles WHERE rolname = current_user)
                 AND n.nspname NOT LIKE 'pg_%' AND n.nspname <> 'information_schema')
  UNION ALL SELECT 'is a member of a role with special powers' WHERE EXISTS (SELECT 1 FROM pg_catalog.pg_roles r
            WHERE r.rolname <> current_user AND pg_catalog.pg_has_role(current_user, r.oid, 'MEMBER')
              AND (r.rolsuper OR r.rolbypassrls OR r.rolcreaterole OR r.rolcreatedb OR r.rolreplication))
) p
```

**B. Spring Boot 4.2.0 wiring in a scratch copy of the backend** (Maven offline, Testcontainers PostgreSQL 16.16; deleted afterwards). Classes of 5.1, `TestDatabase`-style registration, `OwnerJdbc`, `TestLogin` of 9.3, the narrow paths of 5.2, repository annotations:
- `current_user` of the application = `hsp_app`; `flyway_schema_history.installed_by` of V12 = the container user (owner); `spring.flyway.url/user` builds Flyway's own DataSource (checked in `FlywayAutoConfiguration` bytecode); `@ServiceConnection` would also give Flyway the container user (`FlywayContainerConnectionDetailsFactory` exists in Boot 4.2), hence D-9.
- `JpaTransactionManager.afterPropertiesSet` takes the dialect from the EMF (bytecode), hence the `BeanPostProcessor`; `doBegin` closes the EM after a failed begin.
- Bound in: `TransactionTemplate` + `JdbcTemplate`, read-only transaction, `REQUIRES_NEW` (same society, other connection); native read of B in A = 0; auto-commit with context A = 0; transaction without context = 0; `set_config` switch = 0.
- Full IT suite (449): with only the mechanism, `TestLogin` and the 43-file switch, the remaining failures were exactly these categories: `recordLogin` on a `void` function (fixed: function returns `integer`), `HealthAndFlywayIT` list (R-2), the two `knownGap_` tests (AC-4.4), the platform test (R-1), `FirstSetupIT` / `StartWithoutSenderIT` / `FlywayChecksumIT` arguments and container (9.3), `HibernateQueryFactsIT` probe on the app connection, `MemberPersistenceIT` and `ConstraintErrorsIT` set-up (9.4), and derived query methods without a transaction (`SocietyIsolationIT.everyKindOfQueryIsLimitedToTheSociety`, fixed by T-7). Second full run after the `record_login` fix: 449 tests, 27 failures, **all** in the categories still open in the spike on purpose: `FirstSetupIT` (own container, 12), `MemberPersistenceIT` set-up (9), `ConstraintErrorsIT` race set-up (1), `HealthAndFlywayIT` (R-2), `FlywayChecksumIT` and `StartWithoutSenderIT` arguments, the two `knownGap_` tests and the platform test (R-1). Every login, session, people, flat, import, export and isolation test passed on the app role. Only the `ConstraintErrorsIT` and `MemberPersistenceIT` set-up changes of 9.4 were not run in the spike (plain test set-up, no product question).
The final init script of 9.2 was run on a new volume (entrypoint ran it, `hsp_app` created with no special attribute), a second time (idempotent) and with `HSP_APP_DB_USER` = owner (refused, exit 1).

## ▶ START NEXT AGENT
_The block is at the end of the architect's note in `HANDOFF.md` and at the end of the architect's reply._
