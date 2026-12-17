# F-024 Row-level security: Requirements
**Author:** business-analyst · **Date:** 2026-12-17 · **Version:** 1
**Plan row:** Phase 0, F-024 (depends on F-003: Done, signed off 2026-12-17, pull request #16 merged as `28b6a51`). Entry condition of F-004 (money data).
**Sources read:** `CLAUDE.md`; `docs/PROJECT_PLAN.md` (F-024 row, B-023, phase-end checks, risks of 2026-12-11 and 2026-12-12); `docs/decisions/ADR-005`, `ADR-007` (section 5 and every amendment); F-002 `05-security-report.md` R3.0, R3.2, R3.5; `docs/architecture/ARCHITECTURE.md`; F-003 `HANDOFF.md` (manager, 2026-12-17), F-003 `03-dev-notes.md` 13.3; migrations `V1` to `V11` and test migration `V9000`; `SocietyContext`, `SocietyTenantResolver`, `TenancyHibernateConfig`, `SocietyContextFilter`, the six direct-SQL classes, `FirstSetupService`, `SetupCommand`, `AuthCleanupJob`, `PersonRepository`, `SocietyRepository`, `PeopleCommandService.refuseNumberInUse`, `ResidentAccessService.knownNumbers`; `NativeSqlTenancyIT`, `SecurityStructureIT`, `AbstractIntegrationTest`; `application*.yml`, `compose.yaml`, `.env.example`, `.github/workflows/ci.yml`, `scripts/setup-command.mjs`, `web/e2e/db.ts`, `web/e2e/global-setup.ts`.

This is a **technical item without screens**. Nothing a resident or an admin sees may change. Its value is a second, independent guard inside the database so that one society can never read or change another society's data, even when application code has a bug.

---

## 1. Goal & business value
Today society isolation rests on one guard: Hibernate adds `society_id = ?` to entity queries (ADR-005), and build rules (ADR-007) limit direct SQL to six listed classes. A wrong statement inside a listed class, a missed build-rule variant (ADR-007 "Limits": reflection, run-time text, `JpaSort.unsafe`) or a future report query can still read or change another society's rows. Before money data arrives (F-004 billing, F-005 payments), PostgreSQL itself must refuse that. F-024 adds that second guard: the application connects as a database user that does not own the tables and is bound by row-level security (RLS) policies that only show the rows of the society of the current transaction. **It also fixes the B-023 test flake first, so the Phase 0 phase-end full suite can run clean.**

## 2. Roles affected
| Role | How |
|---|---|
| All residents and admins (every role of F-002) | No visible change. Their data gets a second guard. Every existing screen, API answer and error text stays exactly the same |
| Operator (runs `pnpm setup:first-society`, `java -jar … setup`, `change-mobile`) | Commands work as today. Local and server setup get one more database user to configure |
| Developer / tester (internal) | Two database users in every environment (local Docker, Testcontainers, CI); test helpers that set up or inspect data use the owner connection on purpose |
| Future features (F-004 onward) | Every new society table ships its policy in the same migration; a test fails if it does not |

## 3. User stories & acceptance criteria
Evidence column rules (apply to every AC):
- "IT" means a JUnit integration test on Testcontainers PostgreSQL 16, run by `./mvnw -B verify` (Windows: `.\mvnw.cmd -B verify`) and by the CI job `backend`. Suggested new class names are given; the Architect may rename them in `02-design.md` but must then list the mapping AC → test.
- An AC is ✅ only with a test (or a recorded command output in `03-dev-notes.md`) of the AC itself (Manager rule of 2026-12-13). "Existing test green" counts only when the AC says so and the test runs with the application connected as the **app role** (AC-8.1).
- "Owner" = the database user that owns the tables and runs Flyway. "App role" = the new database user the running application uses. Their exact names are design (D-7); this document uses `owner` and `app role`.

### US-1 Stable audit-order tests (B-023), first developer task
As the Manager I want the integration tests that read audit rows to pass regardless of how PostgreSQL orders rows with the same timestamp, so that the Phase 0 phase-end full suite does not fail at random.

Background: `SecurityStructureIT.aDeletedWingOrFlatIsGoneForEveryPathAndEveryWriteIsAuditedWithActorAndSociety` (line 227 to 230) reads `audit_log … order by occurred_at` and asserts `containsExactly("WING_CREATED", "FLAT_CREATED", "FLAT_DELETED", "WING_DELETED")`. In the F-003 full IST run (dev notes 13.3) it got `FLAT_CREATED, WING_CREATED`: two rows had the same `occurred_at`. The same pattern exists in four more places (found by this BA with `grep "order by occurred_at" backend/src/test`): `FlatHistoryAndListIT.java:91`, `OwnerLinkIT.java:172` to `174` (also `rows.get(1)`), `FlatExportIT.java:181` to `183` (`details.get(0)`), `WingIT.java:114` (`limit 1`). They are the same defect class and are fixed in the same task.

- **AC-1.1** Given each of the five places above, When two audit rows of the test have the same `occurred_at`, Then the assertion still passes and still checks the same facts: where the order is not the point it compares without order (same set of actions, same actor and detail checks); where the order is the point the test makes the timestamps differ (advance the test clock `MutableClock` between the steps) or selects the row by its own key (action, target). A tie-breaker on the random `id` alone is **not** accepted (UUIDs do not follow insertion order). Evidence: the diff of the five places, listed in `03-dev-notes.md`; `grep "order by occurred_at" backend/src/test` shows no remaining place that relies on order of equal timestamps.
- **AC-1.2** Given the fix, When `SecurityStructureIT` runs 10 times in a row alone (`./mvnw -B verify -Dit.test=SecurityStructureIT -Dtest=none -Dsurefire.failIfNoSpecifiedTests=false` or the equivalent) and the full backend `verify` runs twice, Then 0 failures in all runs. Evidence: run counts and results in `03-dev-notes.md`.
- **AC-1.3** Given the commit of this task, When its diff is read, Then only files under `backend/src/test/` changed, and no assertion was removed or weakened beyond the order (the expected action lists are unchanged). Evidence: commit `F-024: dev — T-1 B-023 audit order in tests`, reviewed by the tester.
- **AC-1.4** Given the branch history, Then this commit comes before any F-024 product-code commit. Evidence: `git log --oneline`.

### US-2 A separate database user for the running application
As the product owner I want the application to connect with a database user that is not the owner of the tables and has no special powers, so that row-level security actually applies to every statement the application sends.

- **AC-2.1** Given a database migrated with F-024, When the attributes of the app role are read (`pg_roles`, `pg_auth_members`, `pg_class.relowner`, `pg_proc.proowner`, `pg_namespace.nspowner`), Then: `rolsuper = false`, `rolbypassrls = false`, `rolcreaterole = false`, `rolcreatedb = false`, `rolreplication = false`; it owns no table, view, sequence, function or schema of the HSP database; it is not a member, directly or through other roles, of the owner role or of any role that has one of those attributes. Evidence: IT `DatabaseRolesIT` (suggested name).
- **AC-2.2** Given the running application, When `select current_user` runs through each data-access path the application uses (JPA repository, `JdbcClient` in the six listed classes, `TransactionTemplate`), Then the answer is the app role. And the row of the F-024 migration in `flyway_schema_history` has `installed_by` = the owner. Evidence: IT `DatabaseRolesIT`.
- **AC-2.3** Given a connection as the app role, When it runs each of: `CREATE TABLE`; `ALTER TABLE flat DISABLE ROW LEVEL SECURITY`; `ALTER TABLE flat NO FORCE ROW LEVEL SECURITY`; `DROP POLICY` on any policy; `ALTER TABLE audit_log DISABLE TRIGGER ALL`; `TRUNCATE` on any HSP table; `SET ROLE <owner>`; `SET SESSION AUTHORIZATION <owner>`, Then PostgreSQL refuses each one with a permission error and nothing changes. And When it runs `SET row_security = off` and then selects another society's rows, Then it gets an error or no row of the other society. Evidence: IT `DatabaseRolesIT`, one test per statement (parameterised is fine).
- **AC-2.4** Given the privileges of the app role on every HSP table (`information_schema.role_table_grants` or `has_table_privilege`), When compared with the privilege matrix written in `02-design.md` (table × SELECT / INSERT / UPDATE / DELETE), Then they are exactly equal: no extra privilege, and `TRUNCATE`, `REFERENCES`, `TRIGGER` on no table. The matrix grants only what the code needs (D-4). Evidence: IT `RlsInventoryIT` (suggested name) asserts the matrix.
- **AC-2.5** Configuration: Given any profile, Then the app role's credentials come from `DB_USERNAME` / `DB_PASSWORD` (names unchanged; their meaning becomes "app role"), and the owner's credentials come from two new variables used only by Flyway (names are design D-7; suggestion `DB_OWNER_USERNAME`, `DB_OWNER_PASSWORD`). Given the `local` or `test` profile, Then both have local-only defaults, marked LOCAL ONLY in `.env.example` like today. Given any other profile (strict: `dev`, `staging`, `prod`, no profile), When an owner variable is missing or empty, Then the application does not start and prints which variable is missing (existing `StartupSettingsGuard` style, no value printed). Evidence: `StartupSettingsGuardTest` new cases; `.env.example` diff.
- **AC-2.6** Start-up role check, **every profile including `local` and `test`**: Given the application's own data source connects as a user that is a superuser, has BYPASSRLS, or owns any HSP table, When the application starts, Then it refuses to start with a message that names the reason and the fix (for example "DB_USERNAME is the table owner; set it to the app role, see README") and prints no password. Reason for all profiles: a developer with an old `.env` (`DB_USERNAME=hsp`) must not run without RLS without noticing. Evidence: IT or test that starts the context with the owner as `DB_USERNAME` and expects the refusal; dev notes show the message once.
- **AC-2.7** No secrets in code: Given the final branch, Then the CI step `secrets · gitleaks` is green, no committed file holds a password other than the marked LOCAL ONLY values of `.env.example`, `application-local.yml`, `application-test.yml` and test code, and no migration file contains a password. Evidence: CI run id of the last push.

### US-3 The society of each transaction is handed to the database safely
As the product owner I want the database to know the society of every transaction and to forget it when the transaction ends, so that a pooled connection never carries one request's society into the next.

- **AC-3.1** Given `SocietyContext` holds society A, When a Spring-managed transaction runs (JPA repository call, `JdbcClient` inside `@Transactional`, `TransactionTemplate`), Then inside that transaction `current_setting('hsp.society_id', true)` (or the replacement of D-5) equals A for every statement, the first one included. Evidence: IT `RowLevelSecurityIT` (suggested name).
- **AC-3.2** Transaction-local only: Given a data source with exactly one connection (a test pool with `maximumPoolSize = 1`, so the physical connection is reused; checked by `pg_backend_pid()`), When a transaction for society A commits, and then a transaction with no society runs on that connection, Then the second transaction sees 0 rows of A in every in-scope table (section 5) and the setting reads empty or null. Same after a rollback of the first transaction, and same after an exception inside it. Evidence: IT `RowLevelSecurityIT`.
- **AC-3.3** Fail closed, the same on a fresh and on a reused connection: Given no society in the context, When the app role reads any in-scope table, Then 0 rows and **no error**; When it runs `UPDATE` or `DELETE`, Then 0 rows affected; When it runs `INSERT`, Then PostgreSQL refuses it. This must hold on a never-used connection **and** on a connection that had a society set in an earlier transaction. Known PostgreSQL behaviour to guard against: after a transaction-local custom setting ends, `current_setting('hsp.society_id', true)` returns an empty string (not null) on that connection, and `''::uuid` raises "invalid input syntax for type uuid"; the policy expression of ADR-007 section 5 must therefore treat empty as "no society" (for example `nullif(…, '')::uuid`). Evidence: IT `RowLevelSecurityIT`, two cases (fresh connection, reused connection).
- **AC-3.4** Statements outside a Spring transaction: Given `SocietyContext` holds A, When a statement runs in auto-commit (a `JdbcClient` or `JdbcTemplate` call with no surrounding transaction), Then it sees only A's rows or no rows; never a row of another society. The design states which of the two it is. Evidence: IT `RowLevelSecurityIT`.
- **AC-3.5** Given `SocietyContext` holds `PLATFORM` (`runAsPlatform`) or `NO_SOCIETY`, When a transaction reads any in-scope society table, Then 0 rows (the database sees no society). Nothing in production uses `runAsPlatform` today; F-004 designs its jobs per society (AC-7.6). Evidence: IT `RowLevelSecurityIT`.
- **AC-3.6** Given a transaction with `REQUIRES_NEW` inside a transaction of society A, Then the inner transaction also has A. Given `SocietyContext.runAs(B, …)` called outside a transaction after a transaction of A, Then the new transaction has B. The existing rule "`runAs` to another society inside a transaction throws" stays. Evidence: IT `RowLevelSecurityIT`; existing `SocietyIsolationIT` green.
- **AC-3.7** Given two requests in a row on the same server thread and the same pooled connection, the first by an admin of society A and the second by an admin of B (MockMvc in one thread is enough), When the second lists flats and people, Then it gets only B's rows. Evidence: IT `RowLevelSecurityIT` or an extension of `SocietyIsolationIT`.

### US-4 One policy per society table, and the known gaps turned round
As the product owner I want every table that holds a society's data to refuse rows of other societies inside PostgreSQL, so that a native-SQL mistake cannot leak or change them.

- **AC-4.1** Given each table of class **S (society table)** in section 5 (`society_member`, `wing`, `flat`, `tenancy`, `flat_link`, and the test-only `test_record`), Then RLS is enabled on it (`pg_class.relrowsecurity = true`), and its policies cover `SELECT`, `INSERT`, `UPDATE` and `DELETE` for the app role with the rule "`society_id` = society of the transaction" in `USING` and in `WITH CHECK`. Evidence: IT `RlsInventoryIT` reads `pg_class` and `pg_policies`.
- **AC-4.2** Read isolation per table: Given rows of societies A and B in each S table, When the app role in context A runs a native `SELECT … FROM <table>` without any society condition, Then it gets only A's rows. Evidence: IT `RowLevelSecurityIT`, one case per S table (parameterised).
- **AC-4.3** Write isolation per table: Given the same data in context A, When the app role runs `UPDATE` or `DELETE` of B's row by its id, Then 0 rows affected and B's row is unchanged (checked through the owner); When it runs `INSERT` with `society_id` = B, Then refused; When it runs `UPDATE … SET society_id = B` on A's own row, Then refused. Evidence: IT `RowLevelSecurityIT`, per S table.
- **AC-4.4** `NativeSqlTenancyIT`: Given the two tests `knownGap_nativeSqlAndJdbcReadAcrossSocieties` and `knownGap_nativeSqlWritesAcrossSocieties`, Then they are renamed without the `knownGap_` prefix (for example `nativeSqlAndJdbcCannotReadAcrossSocieties`, `nativeSqlCannotWriteAcrossSocieties`) and assert the opposite: native read of B's row in context A returns 0 rows, native update affects 0 rows. The helper `nameInDatabase()` reads through the owner helper (AC-8.2), so it still proves B's row is unchanged. The class comment is updated (RLS now in place). The other three tests of the class are unchanged and green. Evidence: the class; `grep -c knownGap_ NativeSqlTenancyIT.java` = 0.
- **AC-4.5** Index use: Given at least 2 societies with 500 flats each (owner-inserted test data), When `EXPLAIN` runs as the app role in context A for (a) the flat list query of `FlatRepository` (search and paging), (b) a `society_member` lookup by `person_id`, (c) current `flat_link` rows by member, Then each plan uses an index scan on an existing index (`ix_flat_society_wing`, `ux_member_person`, `ix_flat_link_member` or better), not a sequential scan of the table. Evidence: the three plans pasted in `03-dev-notes.md`; the tester re-runs one.
- **AC-4.6** The first guard is unchanged: `SocietyIsolationIT`, `DetachedEntityCrossSocietyIT` and the three non-gap tests of `NativeSqlTenancyIT` pass without any change to their assertions. Evidence: CI `backend` job.

### US-5 Protection of `Society` and `Person` (plan design question 1)
As the product owner I want the society profile and the people's personal data (name, mobile, e-mail) to be protected inside the database too, so that a mistake cannot show one society's people or profile to another, while the business rules that must look across societies keep working exactly as today.

Facts the design must respect (from the code):
- `society` (V2, V9) and `person` (V2) have no `society_id`. A person belongs to a society through `society_member.person_id` (unique, one membership per person today, Q4).
- **Cross-society reads that exist today and must keep their exact business answer:**

| # | Where | What it needs across societies | Business answer that must not change |
|---|---|---|---|
| X-1 | `AccessDirectory.findByMobile` (login, no society yet) | member + person + society by mobile | Login works for people of every society |
| X-2 | `AccessDirectory.loadAccess` (every request, before `SocietyContextFilter`) and `recordLogin` | member row by id, update of login times | Deactivated person is refused on the next request (BR-9 of F-002) |
| X-3 | `SocietyStore.anyExists` (set-up) | "is there any society at all" | Second set-up says "Already set up", never a second society |
| X-4 | `SocietyStore.insert` (set-up) | insert the first society | Set-up works on an empty database |
| X-5 | `PeopleCommandService.refuseNumberInUse` (invite, number change, add owner or family with a new person, resident adds family) | "does this number belong to anyone in HSP" | Own society: `MOBILE_IN_USE` with the name; other society: `MOBILE_NOT_AVAILABLE`, neutral, no name (F-002 E-4); resident path always neutral (F-003 D-1) |
| X-6 | `ResidentAccessService.knownNumbers` (import) | which numbers of a file belong to someone of another society | Refused with the neutral text, no name, no id |
| X-7 | `PeopleCommandService.changeMobile` (operator command, no society) | person by old and by new number | The operator can change any person's number |
| X-8 | `AuthCleanupJob` (no society) | old login codes, failures, sessions of all societies | Nightly clean-up removes them |

- **AC-5.1** `society`: Given context A, When the app role selects from `society` without a condition, Then only A's row; When it updates B's row, Then 0 rows; When it deletes any society row, Then refused. Evidence: IT `PlatformTablesRlsIT` (suggested name). (Assumes recommendation D-1 option A.)
- **AC-5.2** Set-up stays safe: Given an empty database, When `java -jar backend/target/hsp-backend-*.jar setup` (and `pnpm setup:first-society` locally) runs with the app role, Then exactly one society and one invited Society Admin exist; When it runs again, Then it prints "Already set up. Nothing was created or changed.", exit code 0, still exactly one society; Given a database that already holds a society, When set-up runs, Then no second society is created (X-3 must see every society, not only "its own"). Evidence: `FirstSetupIT` green on the app role plus one new assertion "count of societies = 1 after the second run" read through the owner; CI `e2e` step "first society and admin".
- **AC-5.3** `person`: Given person PA, member of A only, and PB, member of B only, When the app role in context A selects from `person` without a condition, Then PA (and other people linked to A) and never PB; When it updates PB, Then 0 rows. Evidence: IT `PlatformTablesRlsIT`. (Assumes recommendation D-2 option A.)
- **AC-5.4** Cross-society answers unchanged (X-1 to X-8): Given the existing tests that cover them, Then they pass without any change to their assertions while the application runs as the app role: `LoginCodeIT`, `LoginSecurityIT`, `RefreshAndLogoutIT`, `SessionAuthenticationIT` (X-1, X-2), `FirstSetupIT` (X-3, X-4, X-7), `PeopleWriteIT`, `PeopleTesterIT`, `com.hsp.people.SecuritySliceBIT`, `com.hsp.flat.SecuritySliceBIT`, `FamilyLinkIT` (X-5), `FlatImportIT`, `ImportExportTesterIT` (X-6), `LoginCodeIT` / `WrongCodeLimitIT` clean-up cases (X-8). If one of these does not cover its row today, the developer adds the missing case and names it in `03-dev-notes.md`. Evidence: CI `backend` job; list in dev notes.
- **AC-5.5** The narrow cross-society paths give out only what the answer needs: Given the app role in context A, When the "number in HSP?" path (X-5, X-6) is asked for PB's number, Then it returns only "in use / not in use" (and, for own-society people, what the code already reads through the society-filtered member); never PB's name, id, e-mail or society. When the login path (X-1, X-2) is asked, Then it returns only person id, member id, society id, roles and status of the one number or member asked for. Evidence: IT `PlatformTablesRlsIT`, calling each path as the app role and checking the returned columns.
- **AC-5.6** Each narrow path is callable only from the classes that need it (ADR-007 list): a build rule refuses any other class that calls it, with a failing bad example. Evidence: `GuardRailBadExamplesTest` new case(s); `GuardRailRulesTest` green.

### US-6 The society of a transaction cannot be switched by a statement (plan design question 2)
As the product owner I want a statement that tries to change the society inside a transaction (`set_config('hsp.society_id', …)`, `SET LOCAL`, `SET`) to gain nothing, so that RLS cannot be talked round by one bad query (F-002 security report R3.5: K02, K05 to K09, K11, K12 are such forms).

- **AC-6.1** Given a transaction in context A and rows of B in `society_member`, `flat` and `person`, When a statement in that transaction calls `set_config('hsp.society_id', '<B>', true)`, then reads, updates and inserts B's rows, Then 0 rows of B are read, 0 updated, the insert is refused. Run the switch in each of these forms: native SQL `select set_config(…)`; `select pg_catalog.set_config(…)`; HQL `function('set_config', …)` through the entity manager; `set_config(…, false)` (session level); `SET LOCAL hsp.society_id = '<B>'`; `SET hsp.society_id = '<B>'`. Evidence: IT `SocietySwitchIT` (suggested name), one case per form.
- **AC-6.2** Given such an attempt in one transaction, When the next transaction on the same connection runs with context B, Then it sees B's rows normally; with no context, Then 0 rows. No stuck state. Evidence: IT `SocietySwitchIT` with a one-connection pool.
- **AC-6.3** Given the legitimate way of setting the society (D-5, D-6), Then only `com.hsp.common.tenancy` calls it; a build rule refuses any other caller, with a failing bad example. Evidence: `GuardRailBadExamplesTest`.
- **AC-6.4** These ACs describe **prevention** (recommended, D-5 option A). If the Architect chooses detection only (D-5 option B), `02-design.md` must say so in a dated decision with the reason, replace AC-6.1 with "the transaction is rolled back before commit and a WARN line names the event", state that reads made before the check are not undone, and get the Manager's approval **before** the developer starts. Evidence: `02-design.md` decision line; Manager note.

### US-7 Work that runs without a logged-in request keeps working
As the operator I want login, the nightly clean-up, the set-up commands and start-up to work exactly as before, so that RLS does not break anything that runs before a society is known.

- **AC-7.1** Login and sessions: Given people in two societies, Then request code, log in, renew (web cookie and mobile token), log out, log out everywhere, and the per-request access check (a deactivated person gets 401 on the next request) all work as the app role. Evidence: the tests of AC-5.4 rows X-1, X-2 green unchanged.
- **AC-7.2** Clean-up: Given old login codes, failures and ended sessions of two societies, When `AuthCleanupJob.run()` runs with no society in the context, Then all of them are deleted as today. Evidence: an IT that calls `run()` as the app role with rows of two societies (new or existing, named in dev notes).
- **AC-7.3** Operator commands: Given the app role, When `setup` and `change-mobile` run (jar and `pnpm setup:*` scripts), Then they behave as today (AC-5.2; change-mobile ends all sessions of the person and writes its audit row). Evidence: `FirstSetupIT`; one manual run of `pnpm setup:first-society` on a new local database, recorded in dev notes.
- **AC-7.4** Start-up: Given a new database, When the application starts, Then Flyway migrates as the owner, Hibernate `ddl-auto: validate` passes as the app role, `/actuator/health` answers UP. Evidence: `HealthAndFlywayIT` green; CI `e2e` step "start and wait for the health check".
- **AC-7.5** Audit rows written with no society in the context (login events, `SETUP`, operator `change-mobile`) and with a society (every admin change) are still written, and the app role still cannot change or delete them (append-only triggers of V4 and V7 untouched). Evidence: `AuditLogIT` green; `DatabaseRolesIT` case "update/delete on audit_log refused".
- **AC-7.6** Rule for future jobs is written down: a scheduled job or report that works on society data runs once per society with `SocietyContext.runAs(society, …)` outside a transaction; `runAsPlatform` sees no society rows (AC-3.5); a job that must list all societies uses a named narrow path like X-3 and gets a line in ADR-007's list. Evidence: text in ADR-007 (or the new ADR) and `ARCHITECTURE.md`.

### US-8 Local development, tests, CI and end-to-end helpers
As a developer and tester I want every environment to use the two users the same way, so that RLS is tested where the code runs and nobody needs hand-written SQL to get started.

- **AC-8.1** Testcontainers: Given any integration test (`AbstractIntegrationTest`), Then the application context connects as the app role and Flyway as the owner, in the same container (one container per run, as today). Evidence: `DatabaseRolesIT` asserts `current_user` of the application data source in the test context.
- **AC-8.2** Owner helper for tests: Given tests that set up data across societies or inspect rows (45 test files use `JdbcTemplate`, `JdbcClient` or `DataSource` today, for example `SecurityStructureIT` inserts wings and flats of two societies with `jdbc.update`), Then they use **one** clearly named test-only owner helper for that, listed in `docs/FEATURE_REGISTRY.md`; a test that proves isolation never uses the owner helper for the read it asserts. No assertion of any existing test changes except AC-1.x (B-023) and AC-4.4 (gaps turned round). Evidence: `git diff housing_society_1 -- backend/src/test` summarised in dev notes (files moved to the helper, no assertion changed), checked by the tester.
- **AC-8.3** Local Docker: Given a **new** Docker volume, When the README steps run (`pnpm infra:up`, backend start), Then the app role exists and the backend starts with no manual SQL. Given an **existing** volume from F-003 (tables owned by `hsp`), Then the README names one command that creates the app role and its grants, and without it the backend refuses to start with the message of AC-2.6. Evidence: both runs recorded in dev notes; the tester repeats the existing-volume case on a copy (never on a volume with data he did not make).
- **AC-8.4** CI: Given the last push of the branch, Then all three jobs (`backend`, `frontend`, `e2e`) are green and the run id is reported in `03-dev-notes.md` and `04-test-report.md` (rule of 2026-12-17: "not looked at" is not accepted). The `e2e` job creates the app role on its fresh PostgreSQL container and runs the backend jar as the app role. A Docker Hub 401/429 at "pull image" is re-run, not counted as red (B-025). Evidence: CI run id.
- **AC-8.5** End-to-end helpers: Given `web/e2e/db.ts` (`sql`, `clearLoginLimits`), `global-setup.ts` and the seed and reset files, Then they keep working unchanged in behaviour: they connect with `psql -U hsp` (the owner in local Docker), which is not bound by RLS. `db.ts` still refuses the database `hsp`. Evidence: Playwright 72/72 (AC-10.2).
- **AC-8.6** Documentation for setup: `README.md`, `.env.example` and `web/README.md` (if it names database steps) explain the two users, the new variables, the one step for an existing volume, and that the e2e helpers use the owner. The clean-machine path (AC-1.6 of F-001, Phase 0 phase-end, Q17) needs no manual SQL. Evidence: diff of the three files; the tester follows the README on a new volume.

### US-9 New tables cannot forget their policy
As the product owner I want the build to fail when a new society table has no policy, so that F-004 and every later feature cannot add money tables without the second guard.

- **AC-9.1** Inventory test: Given the database after all migrations (production and test migrations), When `RlsInventoryIT` lists every table of schema `public`, Then each one is in exactly one class of section 5 (S society table, P platform table, T technical table without policy, F Flyway) with its expected RLS state, policies and privileges. Given a table with a `society_id` column that has RLS off or no policy for each of the four commands, Then the test fails and names the table. Given a table that is in no class, Then the test fails and asks for a classification. Evidence: `RlsInventoryIT`, plus its own failing example: inside the test, a table with `society_id` and no policy is created in a transaction that is rolled back, and the check must report it.
- **AC-9.2** Rule written down: every migration that creates a society table also enables RLS, creates its policy and its grants for the app role in the same file, and adds the table to the inventory list. Written in `ARCHITECTURE.md`, in the header of the F-024 migration, and in ADR-007 (or the new ADR). `V1__baseline.sql` is not edited (applied migration). Evidence: the three texts.
- **AC-9.3** Decisions recorded: D-1 to D-11 (section 10) are recorded in ADR-007 (amendment) or a new ADR (`docs/decisions/ADR-012-…`); `ARCHITECTURE.md` replaces "PostgreSQL row-level security follows before F-004" with what now exists; `docs/FEATURE_REGISTRY.md` lists the new reusable pieces (owner test helper, inventory test, the narrow paths, the role check). Evidence: the files.

### US-10 Nothing else changes (regression and non-functional)
As the product owner I want proof that F-024 changes nothing for users and costs no noticeable speed.

- **AC-10.1** Backend: Given the final branch, When `./mvnw -B verify` runs twice locally and once in CI, Then 0 failures; the number of unit and integration tests is at least the number at the branch base (F-003 dev notes 13.3 reported 312 unit, 448 integration; the developer counts again at the base and writes both numbers) plus the new ones; the number of skipped tests does not grow. Evidence: counts in dev notes and test report; CI `backend`.
- **AC-10.2** Browser: Given the backend jar of the final commit running as the app role and the production web build, When the Playwright suite runs twice in a row on a **new** database (never `hsp`) with no manual reset between, Then 72 of 72 pass both times (or the new total, if a test is added). No committed screenshot is rewritten. Evidence: results in dev notes and test report; CI `e2e`.
- **AC-10.3** Front-end job: Given the final push, Then CI `frontend` is green (format, lint, typecheck, vitest, jest-expo, web build, expo export). F-024 changes no front-end code. Evidence: CI run id.
- **AC-10.4** API contract: Given the final push, Then the CI step "API contract must be committed" passes; no endpoint, field or error code changes. Evidence: CI `backend`.
- **AC-10.5** Speed: Given CI run 49966931792 (F-003 head, green) as the baseline, When the final F-024 run is compared, Then the step "mvn verify" of the `backend` job and the step "Playwright" of the `e2e` job each take at most 15 % longer. If a run is slower, it is re-run once before it counts. Evidence: the four durations in dev notes. Plus AC-4.5 (index use).
- **AC-10.6** Migration safety: Given (a) an empty database and (b) a database at V11 with F-003 data (for example a copy of a local e2e database after a full Playwright run), When the F-024 migration(s) run, Then they apply without error and change no data row: the row count of every table is the same before and after, and a checksum of each table's rows (for example `md5(string_agg(t::text, '' order by id))` read as the owner) is the same. `V1` to `V11` are unchanged (`git diff` empty; Flyway `validate-on-migrate` passes). Evidence: dev notes with both runs.
- **AC-10.7** A refusal by a policy that reaches the API (should not happen; a defence for a future bug) is answered as RFC 7807 `problem+json` with a generic error, no database text, no value; one log line names the table or policy and the request id, no data value. Evidence: a test of `GlobalExceptionHandler` with the PostgreSQL error class of an RLS refusal (SQLSTATE `42501`).

## 4. Business rules
| ID | Rule |
|---|---|
| BR-1 | **Fail closed.** No society in the transaction (none set, `NO_SOCIETY`, `PLATFORM`, setting empty after an earlier transaction) = no row of any society table is visible or changeable, and no error on reads. Same rule as `SocietyContext` today |
| BR-2 | **Two guards, both stay.** Hibernate `@TenantId` with `SocietyTenantResolver` and the ADR-007 build rules stay as they are; RLS is added beside them, never instead of them |
| BR-3 | The running application never connects as a superuser, a user with BYPASSRLS, the owner of any HSP table, or a member of the owner role. It refuses to start otherwise (every profile) |
| BR-4 | The society of a transaction lives only as long as that transaction. Nothing is set at session level |
| BR-5 | A statement cannot change the society of its own transaction (prevention; see AC-6.4 for the only allowed exception) |
| BR-6 | Reads across societies happen only through named narrow paths (X-1 to X-8, table in US-5), each on ADR-007's list, each returning only the columns its business answer needs |
| BR-7 | The owner's credentials are used only by Flyway (and locally by test and e2e tooling for setup and inspection). Never by request handling, jobs or commands |
| BR-8 | Every new society table ships its RLS, policy and grants in the same migration and is classified in the inventory test (AC-9.1) |
| BR-9 | No visible change: every API answer, error code, text, screen and command output stays the same |
| BR-10 | No secret in code; credentials only from environment variables, with LOCAL ONLY defaults only for `local` and `test` |

## 5. Data (business view): table inventory
Based on the migrations in `backend/src/main/resources/db/migration` (`V1__baseline.sql` to `V11__tenancy_flat_link.sql`) and the test migration `backend/src/test/resources/db/testmigration/V9000__test_record.sql`. `V1` has no table. Columns named are the ones that decide the rule.

**Classes:** **S** = society table, standard policy. **P** = platform table, special rule (design question 1). **T** = technical table, no policy, protected by privileges and by the single class that touches it (ADR-007 section 2). **F** = Flyway's own table.

| # | Table | Created / changed in | Scoping column | Class | Expected behaviour for the app role | Who touches it today |
|---|---|---|---|---|---|---|
| 1 | `society_member` | V2, V11 | `society_id uuid NOT NULL` | **S** | Standard policy (AC-4.1 to 4.3). Login and per-request access (X-1, X-2) through the narrow path of D-3 | JPA `Member` (`MemberRepository`); `AccessDirectory` (direct SQL, before a society is known) |
| 2 | `wing` | V10 | `society_id NOT NULL` | **S** | Standard policy | JPA `Wing` |
| 3 | `flat` | V10 | `society_id NOT NULL` | **S** | Standard policy | JPA `Flat` |
| 4 | `tenancy` | V11 | `society_id NOT NULL` | **S** | Standard policy | JPA `Tenancy` (writes only in `LinkCommandService`) |
| 5 | `flat_link` | V11 | `society_id NOT NULL` | **S** | Standard policy | JPA `FlatLink` (writes only in `LinkCommandService`) |
| 6 | `test_record` (test only) | V9000 (test migration) | `society_id NOT NULL` | **S** | Standard policy, created by a new **test** migration (never in the jar) | `NativeSqlTenancyIT`, entity tests |
| 7 | `society` | V2, V9 | `id` (= the society) | **P** | Recommended (D-1 A): select and update only the row whose `id` is the society of the transaction; insert only for the first set-up (X-4); delete never; "any society?" (X-3) and the join on login (X-1, X-2) through narrow paths | JPA `Society` (`SocietyRepository`, only `com.hsp.society.service`); `SocietyStore`; `AccessDirectory` |
| 8 | `person` | V2 | none; linked by `society_member.person_id` | **P** | Recommended (D-2 A): select and update only people who have a `society_member` row in the society of the transaction; insert allowed (a new person is inserted before his member row); delete never (soft delete is an update); cross-society "number in use" (X-5, X-6), login (X-1) and operator (X-7) through narrow paths | JPA `Person` (`PersonRepository`, only `com.hsp.people.service`); `AccessDirectory` |
| 9 | `login_session` | V3, V8 | `society_id NOT NULL` (but read before a society is known) | **T** (named exception) | No policy. Read by renewal token, ended for all sessions of a person, deleted by the clean-up across societies (X-8). Only `SessionStore` touches it. The inventory test lists it as an exception with this reason | `SessionStore` |
| 10 | `refresh_token` | V3, V6 | none (child of `login_session`) | **T** | No policy | `SessionStore` |
| 11 | `login_code` | V3 | none (keyed hashes) | **T** | No policy | `LoginCodeStore` |
| 12 | `login_failure` | V5 | none (keyed hash) | **T** | No policy | `LoginCodeStore` |
| 13 | `audit_log` | V4, V7 | `society_id` **nullable** (rows without a society: login, set-up, operator) | **T** (named exception) | No policy (rows are written while no society is set). Recommended (D-4): the app role may only `INSERT`, no `SELECT`, `UPDATE`, `DELETE` (the code only inserts; append-only triggers stay) | `AuditLog` (insert only) |
| 14 | `flyway_schema_history` | Flyway | none | **F** | No privilege for the app role | Flyway as owner |

Other database objects: function `audit_log_append_only()` and triggers `trg_audit_log_append_only`, `trg_audit_log_no_truncate` (V4, V7) stay owned by the owner. No sequences exist (ids are UUIDs from the application).

**Settings (business view of the configuration):**
| Setting | Required | Rule | Notes |
|---|---|---|---|
| `DB_URL` | yes | unchanged | Same database for both users |
| `DB_USERNAME` / `DB_PASSWORD` | yes | Now the **app role** | Local default: a new LOCAL ONLY app user (name D-7) |
| Owner user / password (names D-7, suggested `DB_OWNER_USERNAME` / `DB_OWNER_PASSWORD`) | yes outside `local` and `test` | Used only by Flyway | Local default `hsp` / `hsp_local_only` (today's compose user) |
| Role name used inside migrations for grants (if the design needs it, D-7) | design | Not a secret | For example a Flyway placeholder |

## 6. Screens & flows
- Web (admin): no change.
- Web (resident): no change.
- Mobile: no change.
- Operator / developer flow (text):
  1. New machine: `cp .env.example .env` → `pnpm infra:up` (creates both users on a new volume) → backend start (Flyway as owner, app as app role) → `pnpm setup:first-society` → log in. No manual SQL.
  2. Existing F-003 volume: `pnpm infra:up` → backend refuses to start with the AC-2.6 message → run the one README command → start again.
  3. Server (no server exists yet; B-004, Phase 1): the operator creates the owner and the app role once, sets both credential pairs as environment variables. Written as steps in the README or an ops note; not tested in F-024.

## 7. Notifications
None.

## 8. Edge cases & errors
| # | Case | Expected |
|---|---|---|
| E-1 | Request with no society (anonymous, public endpoint, login) touches a society table | 0 rows; no error (BR-1). Anonymous calls to society endpoints are refused with 401 before any database access, as today |
| E-2 | Logged-in user of A asks for an id of B (flat, wing, person, link) | Same answer as today (404 `NOT_FOUND`), never 500 |
| E-3 | Pooled connection reused after a transaction of A, by a request with no society | 0 rows; no "invalid input syntax for type uuid" error (AC-3.3) |
| E-4 | Exception or rollback in the middle of a transaction of A | Setting gone with the transaction (AC-3.2) |
| E-5 | `runAs(B)` inside a transaction of A | Still throws `IllegalStateException` as today |
| E-6 | A statement calls `set_config`, `SET LOCAL` or `SET` on `hsp.society_id` | Gains nothing (US-6) |
| E-7 | App role tries DDL, `TRUNCATE`, disabling RLS or triggers, `SET ROLE` | Refused (AC-2.3) |
| E-8 | Old `.env` with `DB_USERNAME=hsp` (owner, superuser in Docker) | Backend refuses to start with a clear message (AC-2.6) |
| E-9 | Existing local volume without the app role | Backend cannot connect or refuses to start; README step fixes it (AC-8.3) |
| E-10 | Set-up run twice, or on a database that holds a society | "Already set up", never a second society (AC-5.2) |
| E-11 | Owner credentials missing in a strict profile | No start; message names the variable (AC-2.5) |
| E-12 | A future migration adds a table with `society_id` and forgets the policy | `RlsInventoryIT` fails and names the table (AC-9.1) |
| E-13 | A future migration does a data change (backfill) on a society table | Runs as owner; owner is not bound by RLS (D-8 recommendation: no `FORCE`), so it sees all rows |
| E-14 | A policy refusal reaches the API | Generic problem+json, no database text (AC-10.7) |
| E-15 | Unique index across societies (`ux_person_mobile`, `ux_member_person`) | Still enforced for the app role (PostgreSQL checks uniqueness on all rows); existing answers `MOBILE_IN_USE` / `MOBILE_NOT_AVAILABLE` unchanged |
| E-16 | A test inserts rows of two societies with plain SQL to prove a foreign key (`SecurityStructureIT` line 202 to 207) | Uses the owner helper (AC-8.2); the assertion is unchanged |

## 9. Out of scope
- **Phase 1 backlog items:** B-017 (family-add probing limit), B-020 (spreadsheet heap), B-004 items (proxy, `log_error_verbosity`, body limit), B-015 and B-025 (CI artifacts, Docker Hub login). Not touched, even where F-024 edits `ci.yml`; if `ci.yml` is edited anyway, B-015's one-line change may be done only if the Manager says so (not required).
- **Q17, AC-1.6, AC-8.9:** Phase 0 sign-off items for the product owner, not F-024. F-024 only keeps the README clean-machine path free of manual SQL (AC-8.6).
- Platform-wide jobs and reports that read all societies (F-004 billing run, F-012 reports): F-024 only states the rule (AC-7.6); the jobs are designed in their features.
- A person in several societies (Q4): not changed; the `person` rule must not make it harder later, but is not built for it.
- Real servers (staging, prod): no server exists; only written steps (section 6, flow 3).
- `FORCE ROW LEVEL SECURITY` for the owner (recommended no, D-8).
- New build-rule hunting rounds for SEC-24 (closed by the product owner's option A, 2026-12-12). F-024 only adds the rules of AC-5.6 and AC-6.3.
- Any change to web or mobile code, API contract, texts or screenshots.
- Redis, caching, read replicas.

## 10. Open questions
### 10.1 For the product owner
None. Nothing in F-024 needs a business decision: it changes no behaviour a user sees. (Q17 stays open on the Phase 0 sign-off, not here.)

### 10.2 Already decided (do not reopen)
| What | Where |
|---|---|
| App connects with its own role that does not own the tables; Flyway keeps the owner role | ADR-007 section 5 |
| One policy per society table on `society_id` = the society of the transaction | ADR-007 section 5 (expression refined by AC-3.3: empty means no society) |
| Value set per transaction, transaction-local (`set_config(…, true)` or equivalent) | ADR-007 section 5; BR-4 |
| `knownGap_` tests of `NativeSqlTenancyIT` turned round | ADR-007 section 5; AC-4.4 |
| Hibernate `@TenantId` and the build rules stay | ADR-005, ADR-007; BR-2 |
| F-024 before F-004 | Plan, F-004 "Depends on" |
| B-023 is the first developer task, test code only | Plan backlog B-023 (Manager, 2026-12-17) |
| Login and token tables are technical tables (no JPA, one store class each) | ADR-007 section 2 |

### 10.3 Design questions for the Architect (decide in `02-design.md`, record in an ADR)
| ID | Question | Options | BA recommendation |
|---|---|---|---|
| D-1 | How is `society` protected (plan question 1)? | **A** RLS on `society`: select/update only `id` = society of the transaction; insert only through the set-up path; no delete; X-3 and the login join through narrow `SECURITY DEFINER` functions owned by the owner (fixed `search_path`). **B** No RLS on `society`; privileges only (no delete) plus the build rules. **C** As today (build rules only), named as a limit | **A**. The profile holds PAN, GSTIN, bank-like data later; X-3 must see every society (AC-5.2) |
| D-2 | How is `person` protected (plan question 1)? | **A** RLS on `person`: visible and changeable only when a `society_member` row of the transaction's society points to it; insert allowed; cross-society X-1, X-5, X-6, X-7 through narrow functions that return only "in use" or the access record. **B** No RLS on `person`; column privileges (app role cannot read `mobile`/`email` except through functions). **C** As today | **A**. Check the cost of the `EXISTS` on `society_member` (index `ux_member_person`) and the people list query (AC-4.5). X-7 option: resolve the person's society through a narrow lookup, then run the change as that society |
| D-3 | How do login (X-1) and the per-request access load and login-time update (X-2) read `society_member` before a society is known? | **A** Narrow `SECURITY DEFINER` functions (owner-owned, fixed `search_path`, return only the access fields) called only by `AccessDirectory`. **B** Set the society from the token before `loadAccess` (works for X-2 only; X-1 still needs A). **C** A policy exception keyed on a "login mode" setting (forgeable by `set_config`; reject) | **A** for X-1; A or B for X-2 |
| D-4 | Exact privileges per table for the app role, including the T tables and `audit_log` | Matrix in `02-design.md` (AC-2.4) | `audit_log` INSERT only; T tables only the commands their store uses; S tables only what JPA and the listed classes use (check whether any hard `DELETE` on S tables exists) |
| D-5 | How is a switch of `hsp.society_id` inside a transaction prevented (plan question 2)? | **A Prevention:** policies do not trust a value any statement can set; the value is set only through a `SECURITY DEFINER` function and checked by the policy against something only that function can write (for example a row in an owner-only table keyed by `pg_backend_pid()` and the current transaction id, or a value signed with a key only the owner can read). **B Detection:** a check before commit compares the database value with `SocietyContext` and rolls back (cannot undo a read). **C** Rely on the build rules | **A**, optionally B in addition as an alarm. AC-6.1 is written for A; B alone needs AC-6.4 |
| D-6 | Where and how is the society applied to each transaction (Spring transaction start, connection preparation, Hibernate session start), including auto-commit statements (AC-3.4) and `REQUIRES_NEW` (AC-3.6)? | Design | One central place in `com.hsp.common.tenancy`; no feature code involved |
| D-7 | Who creates the app role, with which name and password, in each environment (new local volume, existing local volume, Testcontainers, CI `e2e`, servers)? How do the grants get the role name? | **A** One idempotent SQL script, used by the compose init folder, Testcontainers, CI and the README step; grants in the Flyway migration with the role name as a placeholder. **B** A Flyway migration creates the role (needs `CREATEROLE` for the owner, password in a placeholder). **C** The application creates it at start as owner | **A** (no password in migrations, same script everywhere). Note: a compose init script runs only on a new volume, hence AC-8.3's README step |
| D-8 | `FORCE ROW LEVEL SECURITY` (owner bound too) or not? | Force / not | **Not**: Flyway backfills and test/e2e inspection need the owner to see all rows; the owner is never used by the running app (BR-7) |
| D-9 | Test infrastructure: how does `AbstractIntegrationTest` give the app role to the application and the owner to Flyway and to the owner helper (`@ServiceConnection` gives one user today)? Which of the 45 test files move to the owner helper? | Design | One helper, in `common.testsupport`, registry entry |
| D-10 | Which error code and HTTP status for a policy refusal that reaches the API (AC-10.7)? | 500 generic / 404 / 403 | Generic 500 problem (it means a bug), with the log line |
| D-11 | Flyway inside the application start (owner credentials in the app process) or a separate migration step? | In-app with a second data source for Flyway / separate step | In-app for now (ADR-007 section 5); note the residual risk for B-004 (first server) |

## 11. Reuse notes
Reuse check run (registry `docs/FEATURE_REGISTRY.md` and code):
| Need | Existing candidate | Decision | Reason |
|---|---|---|---|
| Current society of the thread | `SocietyContext`, `SocietyTenantResolver`, `SocietyContextFilter` (`com.hsp.common.tenancy`, `common.security`) | **Reuse / extend** | The database value must come from the same context; no second source of truth |
| Start-up checks of settings | `StartupSettingsGuard` + `StartupSettingsGuardTest` | **Extend** | Owner variables (AC-2.5) and the role check (AC-2.6) follow its style |
| Build rules for new narrow paths and the setter | `GuardRails`, `GuardRailBadExamplesTest`, `GuardRailRulesTest` | **Extend** | Same pattern as every earlier rule (bad example + test) |
| Error answer | `GlobalExceptionHandler`, `ProblemFactory`, `ErrorCode` | **Extend** | AC-10.7 |
| Test base | `AbstractIntegrationTest`, `TestImages`, `TestLogin`, `MutableClock` | **Extend** | AC-8.1, AC-8.2, AC-1.1 |
| Direct-SQL classes | `AccessDirectory`, `SessionStore`, `LoginCodeStore`, `AuditLog`, `AdvisoryLock`, `SocietyStore` | **Reuse** | Narrow paths are called from these, no new class unless the design says why |
| Isolation tests | `NativeSqlTenancyIT`, `SocietyIsolationIT`, `DetachedEntityCrossSocietyIT`, `HibernateQueryFactsIT` | **Reuse / turn round** | AC-4.4, AC-4.6 |
| e2e database helper | `web/e2e/db.ts` | **Reuse as-is** | Uses the owner; must not change behaviour (AC-8.5) |
| Local services | `compose.yaml`, `.env.example`, `scripts/setup-command.mjs` | **Extend** | App role creation and variables (D-7) |
| Inventory of tables | none | **Create new (generic)** | `RlsInventoryIT` serves every later feature (BR-8) |

## 12. Traceability
### 12.1 Request → stories
| Request point (plan row, BA task) | Covered by |
|---|---|
| Separate database user for the app (non-owner, non-superuser, no BYPASSRLS); Flyway as owner | US-2 (AC-2.1 to 2.7) |
| One RLS policy per society-scoped table | US-4 (AC-4.1 to 4.3, 4.5), section 5 inventory |
| `knownGap_` tests of `NativeSqlTenancyIT` turned round | AC-4.4 |
| Design question 1: protection of `Person` and `Society` | US-5, D-1, D-2, D-3 |
| Design question 2: prevent a change of `hsp.society_id` inside a transaction | US-6, D-5 |
| B-023 first developer task | US-1 |
| Exact inventory, in and out of scope with reasons | Section 5; AC-9.1 |
| Request with no society (fail closed) | AC-3.3, AC-3.5, BR-1, E-1, E-3 |
| Wrong society | AC-4.2, AC-4.3, AC-3.7, E-2 |
| Superuser / owner bypass | AC-2.1, AC-2.3, AC-2.6, D-8, E-8, E-13 |
| Background / scheduled jobs, start-up tasks | AC-7.2, AC-7.4, AC-7.6, AC-3.5 |
| Setup script `pnpm setup:first-society` | AC-5.2, AC-7.3 |
| e2e DB reset helpers (`db.ts`, `clearLoginLimits`) | AC-8.5 |
| Flyway and future migrations; test that fails when a table with `society_id` lacks RLS | AC-9.1, AC-9.2, AC-10.6, BR-8 |
| Connection pool reuse (`SET LOCAL` vs `set_config` `is_local`) | AC-3.2, AC-3.3, BR-4 |
| Testcontainers and CI credentials | AC-8.1, AC-8.4, AC-2.7 |
| Local docker compose | AC-8.3 |
| README setup steps | AC-8.6 |
| Performance budget, index use | AC-10.5, AC-4.5 |
| No secrets, config via env vars | AC-2.5, AC-2.7, BR-10 |
| Rollback / migration safety | AC-10.6 (and section 13 item 12) |
| Regression: backend suite, 72 Playwright, CI green | AC-10.1 to 10.4 |

### 12.2 Requirement → AC → evidence
| Story | ACs | Evidence (test class or file; command; CI job) |
|---|---|---|
| US-1 | 1.1 to 1.4 | 5 test files of AC-1.1; 10× `SecurityStructureIT` + 2× full verify; `git log`; CI `backend` |
| US-2 | 2.1 to 2.7 | `DatabaseRolesIT`, `RlsInventoryIT` (matrix), `StartupSettingsGuardTest`, role-check start test; `.env.example`; CI `backend` (gitleaks) |
| US-3 | 3.1 to 3.7 | `RowLevelSecurityIT` (one-connection pool cases), `SocietyIsolationIT` |
| US-4 | 4.1 to 4.6 | `RlsInventoryIT`, `RowLevelSecurityIT`, `NativeSqlTenancyIT` (turned round), EXPLAIN in dev notes |
| US-5 | 5.1 to 5.6 | `PlatformTablesRlsIT`, `FirstSetupIT`, the existing tests of AC-5.4, `GuardRailBadExamplesTest`; CI `e2e` set-up step |
| US-6 | 6.1 to 6.4 | `SocietySwitchIT`, `GuardRailBadExamplesTest`, `02-design.md` decision |
| US-7 | 7.1 to 7.6 | Login and session ITs, clean-up IT, `FirstSetupIT`, `HealthAndFlywayIT`, `AuditLogIT`, `DatabaseRolesIT`; ADR and `ARCHITECTURE.md` text |
| US-8 | 8.1 to 8.6 | `DatabaseRolesIT`, owner helper + registry, dev-notes runs (new and existing volume), CI run id, Playwright, README / `.env.example` / `web/README.md` |
| US-9 | 9.1 to 9.3 | `RlsInventoryIT` with its own failing example; `ARCHITECTURE.md`, migration header, ADR, registry |
| US-10 | 10.1 to 10.7 | `./mvnw -B verify` ×2 + CI; Playwright ×2 on a new database + CI `e2e`; CI `frontend`; contract step; durations vs run 49966931792; migration runs on empty and V11 databases; `GlobalExceptionHandler` test |

**Totals:** 10 stories, 56 acceptance criteria (US-1: 4, US-2: 7, US-3: 7, US-4: 6, US-5: 6, US-6: 4, US-7: 6, US-8: 6, US-9: 3, US-10: 7). 10 business rules, 16 edge cases, 11 design questions, 0 product-owner questions.

## 13. Definition of Done (Manager checklist)
1. [ ] B-023 fixed first, test code only, 10 single runs + 2 full runs green (US-1).
2. [ ] App role: not owner, not superuser, no BYPASSRLS, not in the owner role; privileges = design matrix (AC-2.1 to 2.4).
3. [ ] Owner variables and the role check refuse a bad start in every profile; no secret committed (AC-2.5 to 2.7).
4. [ ] Society per transaction, transaction-local, fail closed on fresh and reused connections, auto-commit and `PLATFORM` covered (US-3).
5. [ ] RLS and policies on all S tables, read and write isolation per table, index use shown (US-4).
6. [ ] `NativeSqlTenancyIT` has no `knownGap_` left; its gap tests assert blocking (AC-4.4).
7. [ ] `society` and `person` protected as decided in D-1 and D-2; X-1 to X-8 answers unchanged; narrow paths return only what is needed and are build-rule guarded (US-5).
8. [ ] A statement cannot switch the society (all six forms), or the Manager approved detection under AC-6.4 (US-6).
9. [ ] Login, clean-up, set-up, change-mobile, start-up and audit work as the app role (US-7).
10. [ ] Testcontainers, owner test helper, local Docker (new and existing volume), CI, e2e helpers and README all work (US-8).
11. [ ] `RlsInventoryIT` classifies every table and fails on a society table without policy, proven by its own failing example; rule written; ADR, `ARCHITECTURE.md`, registry updated (US-9).
12. [ ] Migration applies on an empty and on a V11 database with data, no data row changed, `V1` to `V11` untouched; going back is a revert of the pull request plus `docker compose down -v` locally (no server exists) (AC-10.6).
13. [ ] Backend verify twice locally + CI; Playwright 72/72 twice on a new database; CI `backend`, `frontend`, `e2e` green with run id; contract unchanged; speed within +15 % of run 49966931792 (AC-10.1 to 10.5).
14. [ ] 0 Critical or Major defects and 0 Critical or High security findings open (ADR-008).
15. [ ] `03-dev-notes.md` self-verification table marks every AC of this document ✅ / ❌ / ⚠️ with evidence; `04-test-report.md` and `05-security-report.md` cover every AC; the security tester tries at least the six switch forms of AC-6.1 and the ADR-007 "Limits" forms K05 to K12 against the running database.

## ▶ START NEXT AGENT
| | |
|---|---|
| **Next agent** | `architect` |
| **Feature** | F-024 Row-level security, folder `docs/features/F-024-row-level-security/` |
| **Branch** | `feature/F-024-row-level-security` (base `housing_society_1`) |
| **Ready to start?** | ✅ Yes, once the main session has committed and pushed `F-024: requirements — 01-requirements.md` on the feature branch: 01-requirements.md done, status Requirements done, no product-owner question open |
| **Command** | `/next-step F-024` |
| **Waiting on you** | none (Q17 stays open for the Phase 0 sign-off, not for F-024) |

**Copy-paste prompt:**
> Use the **architect** agent for **F-024 Row-level security** (`docs/features/F-024-row-level-security/`).
> 1. Read first: `CLAUDE.md` → `docs/features/F-024-row-level-security/01-requirements.md` (all of it; sections 5 and 10.3 first) → `docs/decisions/ADR-007-data-access-guards.md` (section 5 and every amendment) → `docs/decisions/ADR-005-tenancy-soft-delete-money-json.md` → `docs/features/F-002-authentication-roles/05-security-report.md` R3.2 and R3.5 → `docs/architecture/ARCHITECTURE.md` → the latest note in `docs/features/F-024-row-level-security/HANDOFF.md` (business-analyst → architect, 2026-12-17).
> 2. Work on branch `feature/F-024-row-level-security` (`git switch feature/F-024-row-level-security`). Never commit to `housing_society_1`.
> 3. Check before starting: `01-requirements.md` exists, F-024 status is Requirements done, F-003 is Done. If any is false, stop and report BLOCKED.
> 4. Your task: design F-024 → deliver `02-design.md` (decisions D-1 to D-11 with reasons, privilege matrix of AC-2.4, task list with T-1 = B-023 test fix first, estimates, AC → test mapping) and the ADR (amend ADR-007 or new ADR-012), committed and pushed on the feature branch.
> 5. Focus on: US-1 to US-10, 56 ACs. Reuse: `SocietyContext`, `StartupSettingsGuard`, `GuardRails`, `AbstractIntegrationTest`, the six direct-SQL classes. Watch out: (a) `SocietyStore.anyExists` must see every society or set-up can create a second one; (b) `current_setting(..., true)` returns an empty string on a reused connection, so `''::uuid` fails; (c) login (`AccessDirectory`) and the per-request access load run before a society is known; (d) 45 test files use plain JDBC for setup and inspection and need the owner helper; (e) the cross-society answers `MOBILE_IN_USE` / `MOBILE_NOT_AVAILABLE` and the import's neutral refusal must not change; (f) the plan says "about 2 days"; give an honest estimate.
> 6. Finish with `plan-check`, `handoff` and your own ▶ START NEXT AGENT block.
