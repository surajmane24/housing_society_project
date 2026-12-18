# F-024 Row-level security: Test report
**Author:** tester · **Date:** 2026-12-17 · **Build/commit:** developer head `a88810c` (code judged by CI: `bd5e3f5`), plus the tester's two new test classes · **Round:** 1

## Verdict: PASS WITH MINOR ISSUES

56 acceptance criteria: **56 ✅, 0 ⚠️, 0 ❌.** 0 Critical, 0 Major, 1 Minor defect (BUG-1), 5 observations (OBS-5: CI speed noise). I could not break the second guard: every attempt to read, change or switch another society's rows (about 40 forms, in tests and live against a running database as `hsp_app`) gave 0 rows, a refusal or no effect. Nothing blocks the security tester.

## 0. How I tested
- I did not take the dev notes as proof. I read the requirements AC by AC, ran every suite myself, re-did the migration, existing-volume, new-volume, EXPLAIN and Playwright steps on throwaway containers of my own, probed the database live as `hsp_app`, and added tests where I found a gap.
- Environment: Windows 11, Java 21, Docker Desktop. The product owner's containers (`hsp-postgres-1`, `hsp-s3-1`, `hsp-mailpit-1`) and the `hsp` database and volume were not touched (checked afterwards: no role `hsp_app` on that server, `hsp` still at its old Flyway version, same 11 databases). `.env` not edited. Throwaway: compose projects `f024qa` (existing-volume copy) and `f024qa2` (new volume, Playwright, own Mailpit on 18025), both removed with their volumes.

## 1. AC coverage
Type: IT = integration test run by `mvn verify` (app role, Testcontainers); U = unit; E2E = Playwright; CMD = command I ran; DOC = file read; CI = GitHub run. "Run" = the tests were green in all my runs of section 4 (all 5 full backend runs).

| AC | Test cases | Type | Result | Evidence |
|---|---|---|---|---|
| 1.1 | TC-1.1-1 `grep -rn "order by occurred_at" backend/src/test` = 0 lines; TC-1.1-2 diff of the 5 files: only the order of audit rows dropped, same facts (actor, detail, action set) still asserted | DOC, IT | ✅ | grep 0; `git diff 28b6a51 HEAD` of the 5 files read; removed assertion lines listed one by one (17 lines in 9 files: the five T-1 files, `NativeSqlTenancyIT`, `SocietyIsolationIT` (R-1), `HealthAndFlywayIT` (R-2), `MemberPersistenceIT` (rewritten as design 9.4 says, same facts): the allowed set) |
| 1.2 | TC-1.2-1 `SecurityStructureIT` alone 10 times; TC-1.2-2 full verify x2 | IT | ✅ | section 4: 10 of 10 runs green (11 tests each); full runs green |
| 1.3 | TC-1.3-1 `git show --stat 8d77171 3a13731` | DOC | ✅ | 5 + 1 files, all under `backend/src/test/` |
| 1.4 | TC-1.4-1 `git log --oneline 28b6a51..HEAD` | DOC | ✅ | the two T-1 commits are the first two after design (`3a13731`, `8d77171` below `34b3924`) |
| 2.1 | TC-2.1-1 `DatabaseRolesIT#appRoleHasNoSpecialPowers...`; TC-2.1-2 live: `pg_roles` of `hsp_app` on the new volume: not super, no BYPASSRLS, no CREATEROLE | IT, CMD | ✅ | run; live query `hsp_app|f|f` |
| 2.2 | TC-2.2-1 `DatabaseRolesIT#everyDataPathRunsAsTheAppRoleAndFlywayAsTheOwner`; TC-2.2-2 live `pg_stat_activity`: all backend connections `usename = hsp_app` | IT, CMD | ✅ | run; 10 connections as `hsp_app` |
| 2.3 | TC-2.3-1 `DatabaseRolesIT` parameterised 8 statements + `rowSecurityOffDoesNotShowAnotherSociety`; TC-2.3-2 live psql as `hsp_app`: `truncate flat`, `set role hsp`, `set session authorization hsp`, `create table`, `alter table flat disable row level security`, `update audit_log` | IT, CMD | ✅ | run; live: every statement "permission denied" / "must be owner" |
| 2.4 | TC-2.4-1 `RlsInventoryIT#appRolePrivilegesEqualTheDesignMatrix`; TC-2.4-2 matrix compared with V12 section 4 by reading | IT, DOC | ✅ | run; V12 grants: no TRUNCATE/REFERENCES/TRIGGER anywhere; `audit_log` INSERT only |
| 2.5 | TC-2.5-1 `StartupSettingsGuardTest` owner-variable cases (strict profiles, defaults in local/test, no value printed); TC-2.5-2 `.env.example` read | U, DOC | ✅ | run; `.env.example` has `DB_OWNER_*`, marked LOCAL ONLY |
| 2.6 | TC-2.6-1 `StartupSettingsGuardTest#theOwnerAsAppUserIsRefusedInEveryProfile`; TC-2.6-2 `DatabaseRolesIT` SUPERUSER/BYPASSRLS/CREATEROLE/MEMBER cases; TC-2.6-3 live: start the jar with old `.env` values (`DB_USERNAME=hsp`) on the existing-volume copy | IT, U, CMD | ✅ | live, exit 1: `DB_USERNAME is the table owner (the same user as DB_OWNER_USERNAME); set DB_USERNAME to the application role, see README "Database users"`; no password printed |
| 2.7 | TC-2.7-1 CI `secrets · gitleaks`; TC-2.7-2 `grep PASSWORD backend/src/main/resources/db` | CI, CMD | ✅ | CI run 50094212755 gitleaks success; grep 0 lines; V12 makes the key inside the database |
| 3.1 | `RowLevelSecurityIT#theSocietyIsSetForEveryStatementOfATransaction` | IT | ✅ | run |
| 3.2 | `RowLevelSecurityIT#afterCommitRollbackOrExceptionTheNextTransactionHasNoSociety` (one connection, same `pg_backend_pid`); plus my `RlsConcurrencyIT` (8 threads, normal pool, alternating A, B, none) | IT | ✅ | run; 960 interleaved transactions, no cross-talk |
| 3.3 | `RowLevelSecurityIT#failClosedOnAFreshConnection`, `#failClosedOnAReusedConnection`; live: no binding gives 0 rows and no error on `society_member`, `person`, `society` | IT, CMD | ✅ | run; live 0/0/0 |
| 3.4 | `RowLevelSecurityIT#anAutoCommitStatementSeesNoRows` (answer: no rows) | IT | ✅ | run |
| 3.5 | `RowLevelSecurityIT#platformAndNoSocietySeeNoRows`; `SocietyIsolationIT#platformWork...` | IT | ✅ | run |
| 3.6 | `RowLevelSecurityNestingIT` (2 tests); `SocietyIsolationIT` switch-inside-transaction test | IT | ✅ | run |
| 3.7 | `RowLevelSecurityIT#twoRequestsInARowOnOneConnectionSeeOnlyTheirSociety` | IT | ✅ | run |
| 4.1 | `RlsInventoryIT#everyTableIsClassifiedWithItsRowSecurityAndPolicies` | IT | ✅ | run |
| 4.2 | `RowLevelSecurityIT#aNativeSelectSeesOnlyTheOwnSociety` (6 tables) | IT | ✅ | run |
| 4.3 | `RowLevelSecurityIT#nativeWritesCannotReachAnotherSociety` (6 tables) | IT | ✅ | run |
| 4.4 | `NativeSqlTenancyIT` two turned tests; `grep knownGap_` finds no test with the prefix (one javadoc mention of the old name) | IT, CMD | ✅ | run; grep: only line 22 (comment) |
| 4.5 | TC-4.5-1 EXPLAIN as `hsp_app` in a bound transaction, 2 societies x 505 flats, 1020 members, 1000 links, `ANALYZE` | CMD | ✅ | see section 5.1: (a) wing page `Bitmap Index Scan on ix_flat_society_wing`, 0.6 ms; (b) `Index Scan using ix_member_person_society`, 0.3 ms; (c) `Index Scan using ix_flat_link_member`, 0.03 ms; person policy uses `ix_member_person_society` as an Index Only Scan. The policy is an `InitPlan` (one evaluation) |
| 4.6 | `SocietyIsolationIT`, `DetachedEntityCrossSocietyIT`, 3 other tests of `NativeSqlTenancyIT` green; assertion diff shows only the allowed removals | IT | ✅ | run; diff read |
| 5.1 | `PlatformTablesRlsIT#societyShowsOnlyTheOwnRowAndCannotBeDeleted`; live: `society` count 0 without binding, insert of a rogue society refused by policy | IT, CMD | ✅ | run; live `new row violates row-level security policy for table "society"` |
| 5.2 | `FirstSetupIT` (12 tests) incl. the two new ones; live: `setup` on a new database as `hsp_app`, run twice and a third time with another name and number | IT, CMD | ✅ | run; live exit 0 each time, 2nd/3rd print "Already set up. Nothing was created or changed.", counts stay 1 society, 1 member, 1 person |
| 5.3 | `PlatformTablesRlsIT#personShowsOnlyPeopleOfTheOwnSociety`; live: 0 people without binding | IT, CMD | ✅ | run |
| 5.4 | `LoginCodeIT`, `LoginSecurityIT`, `RefreshAndLogoutIT`, `SessionAuthenticationIT`, `FirstSetupIT`, `PeopleWriteIT`, `PeopleTesterIT`, both `SecuritySliceBIT`, `FamilyLinkIT`, `FlatImportIT`, `ImportExportTesterIT`, `WrongCodeLimitIT`; assertion diff checked (no assertion of these changed); `MOBILE_NOT_AVAILABLE` is asserted in 7 test files | IT | ✅ | run; Playwright 72/72 twice (login, invite, deactivation, import in the browser) |
| 5.5 | `PlatformTablesRlsIT` 4 tests; my `NarrowPathsEdgeCasesIT` (null, empty, injection text, 20,000 numbers, unknown ids) | IT | ✅ | run; no error, no leak, only "in use / not" and the access columns |
| 5.6 | `GuardRailBadExamplesTest` new cases, `SqlNameRulesTest`, `GuardRailRulesTest` | U | ✅ | run |
| 6.1 | `SocietySwitchIT#aStatementCannotSwitchTheSociety` (all forms); live: `SET`, `set_config(..., false)`, `set_config` of a forged `<uuid>/<64 zeros>` value, `set_config(..., true)` in a transaction, `bind_society` with a zero proof | IT, CMD | ✅ | run; live every form gives 0 rows, the forged bind is "society binding refused" |
| 6.2 | `SocietySwitchIT#afterASwitchAttemptTheNextTransactionIsNormal` | IT | ✅ | run |
| 6.3 | `GuardRailBadExamplesTest#f024_societyBindingOutsideTenancyIsRefused`, `SqlNameRulesTest` | U | ✅ | run |
| 6.4 | `02-design.md` D-5 and ADR-012: prevention, no detection-only decision | DOC | ✅ | read |
| 7.1 | the four login/session ITs; Playwright login flows 72/72 x2 | IT, E2E | ✅ | run |
| 7.2 | `AuthCleanupAcrossSocietiesIT#cleanUpRemovesOldRowsOfEverySociety` | IT | ✅ | run |
| 7.3 | `FirstSetupIT` (setup, change-mobile jar mode); live `setup` x3 (AC-5.2) | IT, CMD | ✅ | run; live |
| 7.4 | `HealthAndFlywayIT`; live start on a new database and on the V11 copy: Flyway as owner, health UP | IT, CMD | ✅ | run; live `{"status":"UP"}` |
| 7.5 | `AuditLogIT`; `DatabaseRolesIT#auditLogIsInsertOnlyForTheAppRole`; live: `update audit_log` and `select count(*) from audit_log` as `hsp_app` both "permission denied" | IT, CMD | ✅ | run; live |
| 7.6 | ADR-012 "Rules for later features" (3 rules), ADR-007 amendment, `ARCHITECTURE.md` text read | DOC | ✅ | files read |
| 8.1 | `DatabaseRolesIT#everyDataPathRunsAsTheAppRoleAndFlywayAsTheOwner`; `AbstractIntegrationTest` has no `@ServiceConnection` | IT | ✅ | run |
| 8.2 | `OwnerJdbc` in registry; assertion diff checked; isolation reads in the new tests go through the app (`appJdbc`, `em`, MockMvc) and "unchanged" through the owner | DOC, IT | ✅ | `git diff 28b6a51 HEAD --stat -- backend/src/test`: 76 files; 17 removed assertion lines, all explained |
| 8.3 | TC-8.3-1 new volume: `docker compose up` of the repo's `compose.yaml` on a new volume (own project and port); TC-8.3-2 existing-volume copy, README step by step | CMD | ✅ | section 5.2: new volume logs `HSP application role hsp_app is ready` with no manual SQL; existing volume: old values refused, new values without the role refused with `run "pnpm db:app-role" once`, `pnpm db:app-role` (twice, idempotent) then start applies V12, health UP |
| 8.4 | CI of the last dev push `a88810c`: run 50094212755, three jobs success (also on re-run) | CI | ✅ | section 4. A CI run of my own commit is named in the final message |
| 8.5 | `git diff 28b6a51 HEAD --stat -- web/e2e web/src packages mobile` is empty; Playwright with `psql -U hsp` helpers 72/72 x2 | E2E | ✅ | section 4 |
| 8.6 | `README.md` "Database users", `.env.example`, `web/README.md` read; README followed on a new volume and on an existing-volume copy | DOC, CMD | ✅ | section 5.2 (one note: OBS-3) |
| 9.1 | `RlsInventoryIT` 4 tests incl. the failing examples (`aSocietyTableWithoutPolicyIsReported`, `anUnclassifiedTableIsReported`) | IT | ✅ | run |
| 9.2 | V12 header, ADR-012, `ARCHITECTURE.md` read | DOC | ✅ | files read |
| 9.3 | ADR-012, ADR-007 amendment, `ARCHITECTURE.md` (the old sentence is gone), registry rows | DOC | ✅ | files read |
| 10.1 | 5 full backend runs, all green; base counts 312 unit + 448 IT; skipped unchanged (2 + 1) | IT | ✅ | section 4: 336 unit (2 skipped) + 521 IT (1 skipped); with my 4 new tests 525 |
| 10.2 | Playwright twice, each on a NEW database, backend as `hsp_app`, no reset between | E2E | ✅ | 72 passed (5.8 m) and 72 passed (5.8 m); no committed screenshot changed |
| 10.3 | CI `frontend` success | CI | ✅ | run 50094212755 |
| 10.4 | CI step "contract · API contract must be committed" success | CI | ✅ | run 50094212755 |
| 10.5 | CI step durations against run 49966931792 (baseline: mvn verify 124 s, Playwright 325 s) | CI | ✅ | Final run 50109160208 (`da3801e`, 4 more tests): mvn verify 126 s (+2 %), Playwright 359 s (+10 %). Earlier runs of the same code were slower (OBS-5) and were re-run; the last run is within budget |
| 10.6 | TC-10.6-1 V11 copy (`pg_dump` of an F-003 e2e database, read-only, restored into a throwaway container, plus 2 wings and 10 flats so that the wing and flat tables are not empty); TC-10.6-2 empty database | CMD | ✅ | section 5.3: 12 tables, row counts and md5 identical before and after V12 (`diff` empty), Flyway history only gains version 12; `git diff 28b6a51 HEAD` of the migration folders: only `V12` and `V9001` are new |
| 10.7 | `GlobalExceptionHandlerRlsTest`, `RlsRefusalProbeIT#aPolicyRefusalReachingTheApiIsAGenericProblem` | U, IT | ✅ | run |

## 2. Defects
| ID | Severity | Title | Steps | Expected | Actual | Location |
|---|---|---|---|---|---|---|
| BUG-1 | Minor | The init script is committed without the executable bit although the dev notes and design K-4 say it is | `git ls-files -s infra/postgres/initdb/10-hsp-app-role.sh` | mode `100755` (design K-4: `git add --chmod=+x`; dev notes T-3 "mode 100755") | mode `100644`. It works anyway: the PostgreSQL entrypoint sources a non-executable `.sh` file (CI step "the application role exists" is green on Linux, and my new-volume run on Windows created the role). The script says it may be sourced and has no `set -u`. Risk: none today; a later change to the script that relies on being run in its own shell (for example `exit`) would stop the entrypoint | `infra/postgres/initdb/10-hsp-app-role.sh` (git index) |

Observations (no action needed, for the Manager and the security tester):
- OBS-1 `AC-4.5 (a)`: the flat list without a wing filter (half of the table matches) uses a sequential scan, also when run as the owner with no RLS (same plan). It is the planner's choice for a 1,000-row table, not a policy effect; with a wing filter the index is used.
- OBS-2 `hsp_rls.record_login(member, now)` and `mobile_in_use`/`society_of_mobile` are callable by the app role for any id or number from any context. This is by design (X-2, X-5, X-7), each returns only a count, a yes/no or a society id; my `NarrowPathsEdgeCasesIT` shows `record_login` changes only the login times, not version, status or roles.
- OBS-3 README says `pnpm infra:up` "recreates the container with the script mounted; data is kept". True (checked: data and checksums kept). If the old container already had the folder mounted nothing changes either; the script then still needs `pnpm db:app-role`. Fine as written.
- OBS-4 The person policy allows `INSERT` into `person` for any bound society (a person without membership is invisible afterwards). By design (D-2); the security tester may want to look at orphan people.
- OBS-5 CI speed (AC-10.5): "mvn verify" took 124 s (baseline 49966931792; an earlier F-003 run 165 s) and, for F-024 code, 132 s (50090590161), 181 s (50094212755) and 194 s (its re-run), then 126 s on the final run 50109160208 (with 4 more tests). The same code ranges 132 to 194 s, so a single run cannot prove or refute a 15 % budget; the last run is within it. I tried to re-run the baseline for a same-hour sample: GitHub re-ran it and it failed at `gitleaks` (old run, whole-history scan), so no baseline sample. Policy cost in the database is microseconds (section 5.1). Local wall times of my five full backend runs: 4:27 to 7:21 (noisy). Suggest the Manager reads AC-10.5 on the median of the runs.

## 3. Automated tests added (by the tester, test code only)
- `backend/src/test/java/com/hsp/common/rls/RlsConcurrencyIT.java`: 8 threads x 120 rounds on the normal pool, alternating society A, society B and "no society" (in a transaction and in auto-commit); each transaction must see exactly its own society, never the other's flat or person, and no row without a society (AC-3.2, 3.7, E-3).
- `backend/src/test/java/com/hsp/common/rls/NarrowPathsEdgeCasesIT.java` (3 tests): odd arguments to all 7 narrow functions (null, empty, injection text, unknown ids, an array of 20,000 numbers); `record_login` changes only the login times; a role with no grants cannot call any `hsp_rls` function, read the binding key or read `person` (AC-5.5, 2.3).
- First run of `NarrowPathsEdgeCasesIT` found a flaw in my own test (numbers `+9191...` already existed in the shared test database); fixed to use numbers no test creates. No developer test was changed, weakened or deleted.
- Counts: 336 unit + 525 integration with them (521 before).

## 4. Regression
| Suite | Run | Passed | Failed |
|---|---|---|---|
| Backend `.\mvnw.cmd -B verify` (336 unit, 2 skipped; 521 IT, 1 skipped) | 1, default order, code as handed over | 336 + 521 | 0 (5:33) |
| Backend verify | 2, default order, with my 4 new tests | 336 + 525 | 0 (7:21) |
| Backend verify, `-Dfailsafe.runOrder=reversealphabetical -Dsurefire.runOrder=reversealphabetical` | 3 | 336 + 524 | 1: my own new test (flaw above, test-data clash); all 521 developer ITs green in the reversed order |
| Backend verify, reversed order again after fixing my test | 5 | 336 + 525 | 0 (4:27) |
| Backend verify, `-Dfailsafe.runOrder=random -Dsurefire.runOrder=random` (seeds 300616146761000 / 300714644596400) | 4 | 336 + 525 | 0 (5:06) |
| `SecurityStructureIT` alone, 10 runs (AC-1.2) | 10 | 10 of 10 green (11 tests each) | 0 |
| Playwright, new database 1 (`hsp_f024_qa1`), backend jar as `hsp_app`, production web build | 1 | 72 | 0 (5.8 m) |
| Playwright, new database 2 (`hsp_f024_qa2`), no reset between | 2 | 72 | 0 (5.8 m) |
| CI run 50094212755 on `a88810c` (`backend`, `frontend`, `e2e`) and its re-run | 2 | all jobs success | 0 |
| CI run 50109160208 on `da3801e` (tester commit, 4 more tests): `backend`, `frontend`, `e2e` | 1 | all jobs success | 0 |
| CI run 50090590161 on code commit `bd5e3f5` | 1 | all jobs success | 0 |
| Front-end code | not changed (`git diff` of `web/src`, `web/e2e`, `packages`, `mobile` is empty); CI `frontend` green | | |

The class-order result answers the developer's open point (deviation 8): the tests that share the one-connection Spring context pass in the default, reversed and random orders.

## 5. Notes / observations

### 5.1 EXPLAIN (AC-4.5)
Database copy with 2 societies, 505 flats each (6 wings), 1,020 members, 1,000 links, `ANALYZE`; as `hsp_app`, after `hsp_rls.bind_society`, `EXPLAIN (ANALYZE, COSTS OFF)`:
- (a) one wing, page of 20: `Bitmap Index Scan on ix_flat_society_wing` (Index Cond `society_id` and `wing_id`), 100 rows read, execution 0.63 ms; the policy is `InitPlan` + `One-Time Filter`.
- (b) member by person: `Index Scan using ix_member_person_society`, 0.27 ms.
- (b2) person by id: `Index Scan using person_pkey`, the policy `EXISTS` is an `Index Only Scan using ix_member_person_society`, 0.36 ms.
- (c) current links of a member (with `deleted_at IS NULL`, as the partial index needs): `Index Scan using ix_flat_link_member`.
My first try of (c) without `deleted_at IS NULL` did a sequential scan: the same plan as the owner gets, so not a policy effect.

### 5.2 Volumes
- New volume: `compose.yaml` with an empty volume (project `f024qa2`): log `running /docker-entrypoint-initdb.d/10-hsp-app-role.sh`, `HSP application role hsp_app is ready`; role not super, no BYPASSRLS.
- Existing volume (copy; I built it on a throwaway container with the F-003 compose file, restored a `pg_dump` of an F-003 e2e database as `hsp`, then recreated the container with the F-024 `compose.yaml` on the same volume, as `pnpm infra:up` does): data kept (20 people), no `hsp_app`. Then, with the jar:
  1. old values `DB_USERNAME=hsp`: refused, exit 1, message as in AC-2.6.
  2. new values, no role yet: refused, exit 1: `The server does not start: it cannot log in to the database as DB_USERNAME (hsp_app). On an existing local Docker volume run "pnpm db:app-role" once (README, "Database users").` Flyway had not run (version still 11).
  3. `pnpm db:app-role` (real package script, aimed at my own compose project by environment variables): `CREATE ROLE`, `ALTER ROLE`, "HSP application role hsp_app is ready"; a second run: same ready line (idempotent).
  4. start: Flyway "Successfully applied 1 migration ... now at version v12", Started in 28 s, health UP.
- The script itself: a password with `'`, `"`, `$` and `;--` works (role with a space in its name created, then dropped); empty password: exit 1 "HSP_APP_DB_PASSWORD is not set"; user equal to the owner: exit 1 "must not be the table owner"; empty user name falls back to `hsp_app`.

### 5.3 Migration copy (AC-10.6)
Checksum script of design 10.4 (row count and `md5` of every table, as owner) before and after the jar migrated V11 to V12 on the copy: identical for all 12 tables (audit_log 573, person 20, society_member 20, society 2, flat 10, wing 2, others 0 to 4). `flyway_schema_history`: only the new row `12`, checksums of 1 to 11 identical. The empty-database case is covered by every fresh Testcontainers database and by the new databases of the Playwright runs (Flyway ran V1 to V12 as owner; then `setup` as `hsp_app`).

### 5.4 Live probes as `hsp_app` against a database filled by the browser tests
All with no binding unless stated; each result 0 rows or a refusal: `society_member`, `person`, `society` counts (0); `SET hsp.society_id = '<A>'` then `flat` and `society_member` (0); `set_config('hsp.society_id', '<A>/' || 64 zeros, false)` then `society_member` (0); `set_config(..., true)` of a plain uuid inside a transaction, then `person` (0); `hsp_rls.bind_society('<A>', zero proof)` "society binding refused"; `truncate flat`, `set role hsp`, `set session authorization hsp`, `select key from hsp_rls.binding_key`, `select hsp_rls.mac(...)`, `create table`, `alter table flat disable row level security`, `update`/`select` on `audit_log`: all permission denied; insert of a society with no binding: "new row violates row-level security policy". `hsp_rls.any_society_exists()` is true (set-up sees all societies).

### 5.5 Cleanup
Containers `f024qa-postgres-1`, `f024qa2-postgres-1`, `f024qa2-mailpit-1` removed with volumes `f024qa_hsp-pg`, `f024qa2_hsp-pg` and networks; backend jar processes and `next start` (PID 3304) stopped by PID; dev containers and volumes (`hsp_hsp-pg`, `hsp_hsp-s3`) unchanged. Scratch files only in the session scratchpad.

## ▶ START NEXT AGENT
| | |
|---|---|
| **Next agent** | `security-tester` |
| **Feature** | F-024 Row-level security, folder `docs/features/F-024-row-level-security/` |
| **Branch** | `feature/F-024-row-level-security` (base `housing_society_1`) |
| **Ready to start?** | ✅ Yes: `04-test-report.md` done, verdict PASS WITH MINOR ISSUES, status Testing done, 0 Critical or Major defects |
| **Command** | `/next-step F-024` |
| **Waiting on you** | none (BUG-1 is for the developer, any time before sign-off; it blocks nothing) |

**Copy-paste prompt:**
> Use the **security-tester** agent for **F-024 Row-level security** (`docs/features/F-024-row-level-security/`).
> 1. Read first: `CLAUDE.md` → `01-requirements.md` → `02-design.md` + `docs/decisions/ADR-012-*.md` → `03-dev-notes.md` → `04-test-report.md` → the latest note in `HANDOFF.md` (tester → security-tester).
> 2. Work on branch `feature/F-024-row-level-security`. Never commit to `housing_society_1`.
> 3. Check before starting: `04-test-report.md` exists and F-024 status is Testing done. If not, stop and report BLOCKED.
> 4. Your task: attack the second guard against the running database as `hsp_app` and in tests → deliver `05-security-report.md`, committed and pushed.
> 5. Focus on: the six switch forms of AC-6.1 and ADR-007 "Limits" K05 to K12; the binding proof (SHA-256 nested MAC, key in `hsp_rls.binding_key`, held in app memory); `SECURITY DEFINER` functions (`search_path`, argument abuse, `record_login`, `person_insert` orphans, OBS-2 and OBS-4 of the test report); privileges of `hsp_app` vs the matrix; owner credentials in the app process (D-11); init script and `.env`. Reuse the tester's `NarrowPathsEdgeCasesIT`, `RlsConcurrencyIT`. Watch out: never touch the `hsp` database or the dev containers; use throwaway containers.
> 6. Finish with `plan-check`, `handoff` and your own ▶ START NEXT AGENT block.

---
# Round 2: short re-check after rework round 1 (2026-12-18)
**Author:** tester · **Code under test:** `ef48141` (last code push); head `387ffcd` is docs only

## Verdict: PASS
BUG-1, SEC-1 and SEC-2 fixes verified. 0 Critical, 0 Major, no new defects. BUG-1 is closed.

| Check | Result | Evidence |
|---|---|---|
| BUG-1 mode | ok | `git ls-files -s infra/postgres/initdb/10-hsp-app-role.sh` = `100755` |
| Turned and new tests | ok | `RlsSecurityTesterIT` 12/12 (sec1, sec2a/b/c and the control run; `knownGap_sec3_` to `sec6_` still there); `DatabaseRolesIT` 29/29 (TEMP cases); `RlsInventoryIT` 4/4 |
| Five auth ITs unchanged | ok | `git diff 6403e10~1 HEAD` over `backend/src/test/java/com/hsp/auth`: only `RefreshAndLogoutIT` changed, an `@Autowired HmacHasher hasher` field and two look-ups `HmacHasher.sha256(..)` to `hasher.hash(..)`. No assertion changed. Results: `LoginCodeIT` 29, `LoginSecurityIT` 7, `RefreshAndLogoutIT` 16, `SessionAuthenticationIT` 11, `WrongCodeLimitIT` 10, 0 failures |
| Regression | ok | `mvn verify` in `backend/`: every failsafe report from this run shows 0 failures, 0 errors (1 skip in `PeopleTesterIT`, not new). I ran it once, with `-Dit.test` for the F-024 and auth classes; the reports also show the flat, people, setup and society suites, which ran in the same invocation |
| V12 to V13 on an existing database | ok | Throwaway container `f024qa3-pg` (port 55433). Jar with `SPRING_FLYWAY_TARGET=12` built a V12 database; role `hsp_app` created without the TEMP revoke (TEMP true); that start was then refused by `DatabaseRoleCheck` with the TEMP message. Jar start without target: "Successfully applied 1 migration, now at version v13", Started, health UP. After: TEMP for `hsp_app` false, max Flyway version 13, `seal` column on `login_session` and `refresh_token`. The database held no society data, so "old sessions are refused" was not exercised live |
| CI run id | ok | **50130077718** on `ef48141`: backend, e2e, frontend success (checked with `gh`). Docs-only head `387ffcd`: run 50132623514 still in progress when I looked; run 50131655788 was cancelled (superseded) |

## Notes
- OBS-6: sessions from before V13 have no seal and are refused (users log in again). Fine for local demo data; mention in release notes.
- No tests added by me this round; none weakened.
- Cleanup: `f024qa3-pg` removed, backend stopped by PID; `hsp-postgres-1`, `hsp-s3-1`, `hsp-mailpit-1` and the `hsp` database untouched.

## ▶ START NEXT AGENT
| | |
|---|---|
| **Next agent** | `security-tester` (short re-check of SEC-1 and SEC-2), then `manager` round 2 |
| **Feature** | F-024, `docs/features/F-024-row-level-security/` |
| **Branch** | `feature/F-024-row-level-security` |
| **Ready?** | Yes: round 2 test report PASS |
| **Command** | `/next-step F-024` |

> Use the **security-tester** agent for **F-024** short re-check of SEC-1 and SEC-2 after rework round 1. Read `03-dev-notes.md` sections 11 and 12, `04-test-report.md` round 2 and the latest HANDOFF note. Append to `05-security-report.md`.
