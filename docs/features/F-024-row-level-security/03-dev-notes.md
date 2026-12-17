# Dev notes — F-024 Row-level security

Status: **Dev done** (2026-12-17). Branch `feature/F-024-row-level-security`, developer of the HSP team.
Code commit that CI judged: `bd5e3f5`, CI run **50090590161** (jobs `backend`, `frontend`, `e2e` all success). Later commits are documents only (see "CI" below).

## 1. Task checklist (design section 9)

| Task | Status | Commit | What |
|---|---|---|---|
| T-1 B-023 | done | `8d77171`, `3a13731` | Five tests no longer depend on the order of audit rows with the same `occurred_at` (test code only; comes before any product code) |
| T-2 baseline | done | (no commit) | Full `verify` at T-1: 312 unit (2 skipped) + 448 integration (1 skipped), 3 min 33 s |
| T-3 role script, compose, env, README | done | `000a493` | `infra/postgres/initdb/10-hsp-app-role.sh` (mode 100755, LF, copied from design 9.2), `compose.yaml`, `pnpm db:app-role`, `.env.example`, `README.md`, `web/README.md` |
| T-4 migrations and settings | done | `029049a` | `V12__row_level_security.sql` (design 4.4 copied), test `V9001__test_record_rls.sql`, `application*.yml` (Flyway as owner, placeholder `approle`) |
| T-5 tenancy classes, role check, start-up guard | done | `7771e41` | `DatabaseSocietyBinder`, `SocietyBindingJpaDialect`, `RowLevelSecurityConfig`, `DatabaseRoleCheck`, `StartupSettingsGuard` database-user checks |
| T-6 test infrastructure | done | `0b1b7e3` | `TestDatabase`, `OwnerJdbc`, `AbstractIntegrationTest`, `TestLogin`, 43 test files use the owner helper |
| T-7 repositories | done | `f1be4a8` | `@Transactional(readOnly = true)` on all 7 repository interfaces |
| T-8 narrow cross-society paths | done | `acd4c1a` | `AccessDirectory`, `SocietyStore`, `PeopleCommandService`, `ResidentAccessService`, `SetupCommand` use the `hsp_rls` functions |
| T-9 build rules | done | `ec20db5` | G-F24-1 to G-F24-4 with bad examples, `SqlNameRules` |
| T-10 error answer | done | `05d7d67` | A refusal by the database is a generic 500 problem+json, the table is in the log |
| T-11 new and turned tests | done | `4799a6a`, `bd5e3f5` | `com.hsp.common.rls.*` (8 classes), turned `NativeSqlTenancyIT`, `SocietyIsolationIT` (R-1), `HealthAndFlywayIT` (R-2), `FirstSetupIT`, `MemberPersistenceIT`, `ConstraintErrorsIT` |
| T-12 CI | done | `f282db7`, `2656694` | `e2e` job runs the backend as `hsp_app` and checks that the role exists; prettier fix of `README.md`; `.gitleaksignore` for a test key |
| T-13 verification | done | `bd5e3f5` and this document | Sections 5 to 8 |

Registry updated: **yes** (`docs/FEATURE_REGISTRY.md`, 9 new rows under Backend).

## 2. Files (grouped)

**Backend main (23 files):** new `com.hsp.common.tenancy.{DatabaseSocietyBinder, SocietyBindingJpaDialect, RowLevelSecurityConfig, DatabaseRoleCheck, DatabaseRefusal}`; changed `StartupSettingsGuard`, `GlobalExceptionHandler`, `AccessDirectory`, `SocietyStore`, `PeopleCommandService`, `ResidentAccessService`, `SetupCommand`, 7 repository interfaces (`FlatLinkRepository`, `FlatRepository`, `TenancyRepository`, `WingRepository`, `MemberRepository`, `PersonRepository`, `SocietyRepository`); `application.yml`, `application-local.yml`, `application-test.yml`; new `db/migration/V12__row_level_security.sql`.
**Backend test (76 files):** the 8 new classes of `com.hsp.common.rls`; `TestDatabase`, `OwnerJdbc`, `SocietyProbeService`, `RlsRefusalProbeController`, `RlsRefusalProbeIT`, `GlobalExceptionHandlerRlsTest`, `DatabaseSocietyBinderTest`, `SqlNameRules(Test)`, three bad examples, `GuardRails` and its tests, `V9001__test_record_rls.sql`, and the mechanical switch of 43 files from `@Autowired JdbcTemplate jdbc` to `OwnerJdbc.template()`.
**Outside Java:** `infra/postgres/initdb/10-hsp-app-role.sh`, `compose.yaml`, `package.json` (`db:app-role`), `.env.example`, `README.md`, `web/README.md`, `.github/workflows/ci.yml`, `.gitleaksignore`, `docs/FEATURE_REGISTRY.md`.
**Web, mobile, shared:** none (no API or screen change; the OpenAPI contract check in CI passed).

## 3. Reused and new reusable pieces

Reused: `SocietyContext`, `AccessDirectory`, `SocietyStore`, `StartupSettingsGuard`, `GuardRails`, `GlobalExceptionHandler`, `AbstractIntegrationTest`, `TestLogin`, `FlatApi`, `AuthApi`. New and registered: row-level security with the `hsp_rls` schema, `SocietyBindingJpaDialect` / `DatabaseSocietyBinder` / `RowLevelSecurityConfig`, `DatabaseRoleCheck`, `DatabaseRefusal`, the 7 narrow functions, the init script, `OwnerJdbc`, `TestDatabase`, `RlsInventoryIT` / `RlsFixture`, `SqlNameRules` and G-F24-1 to G-F24-4.

## 4. How to run it locally

```bash
# new volume or new checkout: .env from .env.example (DB_USERNAME=hsp_app, DB_PASSWORD=hsp_app_local_only, DB_OWNER_* = hsp / hsp_local_only)
pnpm infra:up                      # the role hsp_app is created at the first start of the volume
cd backend && ./mvnw -B verify     # Docker needed (Testcontainers)
```
**One-time step for the product owner's EXISTING Docker volume (nothing was run against it by me):**
1. Stop nothing; keep the data. In `.env` set `DB_USERNAME=hsp_app`, `DB_PASSWORD=hsp_app_local_only` and add `DB_OWNER_USERNAME=hsp`, `DB_OWNER_PASSWORD=hsp_local_only` (copy from `.env.example`).
2. Run `pnpm db:app-role` once (it runs `10-hsp-app-role.sh` inside `hsp-postgres-1`, idempotent, creates only the role and its grants on the database).
3. Start the backend: Flyway applies `V12` as the owner, the application runs as `hsp_app`.
If step 2 is forgotten, the start stops with a message that names the fix. If `.env` still says `DB_USERNAME=hsp` (the owner), the start stops with "DB_USERNAME is the table owner ... README Database users". Both were tried (section 6).

Test users and data: unchanged (`web/README.md` seed, `TestLogin`). Browser tests: section 6.

## 5. Build and test results

**Backend `./mvnw -B verify` (Windows, local):** unit phase 336 tests, 0 failures, 2 skipped; integration phase 521 tests, 0 failures, 1 skipped (base at T-2: 312 + 448; +24 unit, +73 integration, so "not fewer than the base" holds).

| Run | Result | Wall time |
|---|---|---|
| T-2 baseline (before any product code) | green after the WingIT fix | 3:33 |
| local run 1 (T-12 code, before the clean-session test fix) | 336 + 521, BUILD SUCCESS | 4:01 |
| local run 2 (same code) | 336 + 521, BUILD SUCCESS | 4:40 |
| local run 3 (same code) | 336 + 521, BUILD SUCCESS | 5:10 |
| final run A (commit `bd5e3f5`) | 336 + 521, 0 failures, BUILD SUCCESS | 7:53 (slow machine) |
| final run B (commit `bd5e3f5`) | 336 + 521, 0 failures, BUILD SUCCESS | 6:51 (slow machine) |

The local wall times grew from run to run on this laptop while an UNCHANGED class grew with them (`TesterSec4IT`: 18.8 s, 31.4 s, 45.4 s), so the local time is not a reliable speed measure today. The reliable measure is CI (AC-10.5, same runner type, baseline run 49966931792 of F-003):

| Step | Baseline 49966931792 | F-024 run 50090590161 | Change | Budget 15 % |
|---|---|---|---|---|
| `backend · mvn verify` | 2 min 04 s | 2 min 12 s | +6 % | met |
| `e2e · Playwright` | 5 min 25 s | 5 min 29 s | +1 % | met |

**Front-end (unchanged code, run for the record):** `@hsp/shared` 364 tests passed, `@hsp/web` 145 passed, `pnpm lint` clean, `pnpm typecheck` (web, mobile) clean, `pnpm format:check` clean. CI `frontend` job green (format, lint, typecheck, vitest, jest-expo, next build, expo export).

## 6. Browser tests, migration safety, volumes, plans

All of it on **throwaway** resources. I did not touch the `hsp` database, its volume or the dev containers' data. The role `hsp_app` was NOT created on the dev server `hsp-postgres-1`. Instead:
- container `hsp-f024-e2e-pg` (`postgres:16.16-alpine`, port 55432, fresh volume, the init script mounted as in `compose.yaml`): the log shows `HSP application role hsp_app is ready`; role is `rolsuper=f, rolbypassrls=f`; the script run twice more by hand gave the same output (idempotent); with `HSP_APP_DB_USER=hsp` it stops with "HSP_APP_DB_USER must not be the table owner (hsp)", exit 1.
- container `hsp-f024-old-pg` (port 55433): the existing-volume simulation (see below).
Both containers were stopped and removed at the end (section 9).

**Playwright 72 of 72, twice, each on a NEW database** (`hsp_f024_e2e1`, then `hsp_f024_e2e2`, both created in `hsp-f024-e2e-pg`; `E2E_DB_CONTAINER=hsp-f024-e2e-pg`, `E2E_DATABASE=<new db>`; no `web/e2e` file changed). Backend jar of the final code (built from a clean checkout of the T-12 commit in a scratch worktree), `SPRING_PROFILES_ACTIVE=local`, `DB_USERNAME=hsp_app`, started after the CLI `setup` (Green Meadows Society, Asha Patil, 9000000101); web = production build + `next start`. Results: run 1 `72 passed (8.3m)`, run 2 `72 passed (6.6m)`. CI `e2e` job: 72 passed, as the application role, also green (run 50090590161).

**Operator command (AC-5.2, 7.3):** `java -jar ... setup` as `hsp_app` on the new databases: exit 0, one society, one invited admin; `FirstSetupIT` covers `setup`, `change-mobile` and a second run.

**Migration safety (AC-10.6, design 10.4):**
- (a) empty database `hsp_f024_empty`: jar started once (Flyway ran V1 to V12), checksum script: 0 rows in all 12 tables.
- (b) V11 database with data: `pg_dump` of the F-003 e2e database `hsp_f003_bug12c` (20 people, 20 members, 2 societies, 573 audit rows; read-only dump from the dev server) restored into `hsp_f024_v11copy` of `hsp-f024-old-pg`, which has no `hsp_app` role. Checksum before: 12 tables with row counts and md5. Then: (1) jar with the OLD `.env` values (`DB_USERNAME=hsp`) stops with `DB_USERNAME is the table owner ... README "Database users"`; (2) with `hsp_app` but no role yet it stops with `it cannot log in to the database as DB_USERNAME (hsp_app). On an existing local Docker volume run "pnpm db:app-role" once`; (3) after the init script (copied into the container and run by hand, the same as `pnpm db:app-role`) the jar migrated V11 to V12 ("Successfully applied 1 migration ... now at version v12") and health is UP. Checksum after: **identical for all 12 tables** (`diff` empty); `flyway_schema_history`: only the new row `12`, checksums of 1 to 11 unchanged.
- `git diff 34b3924 HEAD` shows no applied migration or test migration changed: only `V12` and `V9001` are new.

**Index use (AC-4.5, design 10.6):** `hsp_f024_explain`, 2 societies x 500 flats (5 wings x 100), 1000 people, 1000 memberships, 1000 links, `ANALYZE`; as `hsp_app` in a bound transaction (`bind_society` with the proof read as owner), `EXPLAIN (ANALYZE, COSTS OFF)`:
- (a) flat page of one wing: `Bitmap Index Scan on ix_flat_society_wing`, Index Cond `society_id = $0 AND wing_id = ...`, 100 rows, execution 2.8 ms; the policy is an `InitPlan 1` (one evaluation).
- (b) membership by person: `Index Scan using ix_member_person_society`, 0.5 ms.
- (c) links of a member: `Index Scan using ix_flat_link_member`, 0.3 ms.
No plan reads the whole table. Matches the design's expectation.

## 7. Deviations from the design (the Manager should note them)

1. **`WingIT` (T-1):** the design says `hasSize(1)` for the wing audit rows. The real behaviour writes one `WING_CHANGED` row per changed field (code and name), so two rows exist. The test uses `isNotEmpty()` plus `anySatisfy(...)` on the same facts. The checked facts are the same; only the wrong count is removed. Evidence: the baseline run failed on exactly this line before the change.
2. **New class `DatabaseRefusal`** (`com.hsp.common.tenancy`): the design had `GlobalExceptionHandler` read SQLSTATE 42501 itself, but the build rule "no direct SQL types outside the allowed classes" refuses `java.sql.SQLException` there. The small class reads SQLSTATE and the table, and is on the allow-list of that rule. Behaviour as in the design (generic 500, one log line with the table, no value).
3. **Owner detection in `RowLevelSecurityConfig` / `DatabaseRoleCheck`:** the design took the owner from `flyway.getConfiguration().getUser()`. Spring Boot gives Flyway a ready data source, so that is null, and the "member of the owner role" reason was silently skipped (found by `DatabaseRolesIT`, MEMBER case). Now the owner is the `current_user` of Flyway's own connection (`DatabaseRoleCheck.currentUserOf`).
4. **`spring.datasource.hikari.initialization-fail-timeout: -1`:** so that a wrong or missing app role does not fail inside the pool with a stack trace, but reaches `DatabaseRoleCheck`, which prints the reason and the fix.
5. **Constructors:** `PeopleCommandService` and `ResidentAccessService` take `AccessDirectory` (new parameter) for "number in use"; their two unit tests got the mock.
6. **Test-file edits go beyond the design's list of 45 files in two places:** `MemberPersistenceIT` (rewritten as design 9.4 says, assertions unchanged: person and membership are made in one bound transaction) and `ConstraintErrorsIT` (the race test holds its insert on an owner connection with an open transaction and commits it after the invite waits; the `pg_locks` read is through the owner).
7. **R-1, R-2, R-3 as the design says:** R-1 `SocietyIsolationIT.platformWorkSeesNoSocietyRowInTheDatabaseAndCannotCreateSocietyRecords` (renamed, turned round: AC-3.5 beats AC-4.6), R-2 `HealthAndFlywayIT` lists `12` and `9001`, R-3 `DELETE` on society and person is refused by privilege (`DatabaseRolesIT`, `PlatformTablesRlsIT`). No other assertion was changed except AC-1.x and AC-4.4.
8. **Tests that share the one-connection context start from a clean session:** `RowLevelSecurityIT` and `SocietySwitchIT` use the same pool size 1 and so the SAME Spring context and the same single connection. `SocietySwitchIT` deliberately sets the value for the whole session (`set_config(..., false)`, `SET`); on the CI runner that class ran first and `RowLevelSecurityIT.afterCommitRollbackOrExceptionTheNextTransactionHasNoSociety` then read the leftover plain value (CI run 50087848121, the only failure of 521). The database behaved correctly (`current_society()` rejects a plain value, so no rows). Fix: `reset hsp.society_id` before each test of `RowLevelSecurityIT` and after each test of `SocietySwitchIT`. Verified in the order that failed (`-Dfailsafe.runOrder=reversealphabetical`: 31 tests green) and in CI run 50090590161.
9. **`.gitleaksignore`:** gitleaks flagged the made-up key `0123456789abcdef...` of `DatabaseSocietyBinderTest` in an already pushed commit (history is not rewritten). The finding (one fingerprint) is listed in `.gitleaksignore` with the reason. Local `gitleaks git --log-opts=--all` (v8.30.1, the CI version): "no leaks found".

## 8. AC verification (56 acceptance criteria, `01-requirements.md`)

Result: **56 of 56 done (✅), 0 ❌, 0 ⚠️.** Evidence is a test (class#method), a command or a CI run. "IT" = integration, run by `./mvnw -B verify` (local, 5 full runs, all 336 + 521 green and CI 50090590161).

| AC | Status | Evidence |
|---|---|---|
| 1.1 | ✅ | commits `8d77171`, `3a13731`; `grep -rn "order by occurred_at" backend/src/test` gives 0 lines; classes `SecurityStructureIT`, `FlatHistoryAndListIT`, `OwnerLinkIT`, `FlatExportIT`, `WingIT` compare as sets (see deviation 1) |
| 1.2 | ✅ | `SecurityStructureIT` alone 10 of 10 green at the T-1 commit; full `verify` green in every run of section 5 |
| 1.3 | ✅ | `git show --stat 8d77171 3a13731`: only `backend/src/test/...` files |
| 1.4 | ✅ | `git log --oneline 34b3924..HEAD`: the two T-1 commits come first |
| 2.1 | ✅ | `DatabaseRolesIT#appRoleHasNoSpecialPowersOwnsNothingAndIsNotInTheOwnerRole` |
| 2.2 | ✅ | `DatabaseRolesIT#everyDataPathRunsAsTheAppRoleAndFlywayAsTheOwner` |
| 2.3 | ✅ | `DatabaseRolesIT` parameterised `appRoleCannotChangeSchemaSecurityOrIdentity` (8 statements and the key read), `#rowSecurityOffDoesNotShowAnotherSociety` |
| 2.4 | ✅ | `RlsInventoryIT#appRolePrivilegesEqualTheDesignMatrix` |
| 2.5 | ✅ | `StartupSettingsGuardTest#ownerVariablesAreRequiredOutsideLocalAndTest`, `#localAndTestHaveOwnerDefaults`, `#noValueIsPrinted`; `.env.example` diff |
| 2.6 | ✅ | `StartupSettingsGuardTest#theOwnerAsAppUserIsRefusedInEveryProfile`, `#anAppUserThatIsNotAPlainNameIsRefused`; `DatabaseRolesIT` parameterised `aStartWithTooMuchPowerIsRefusedWithReasonAndFix` (SUPERUSER, BYPASSRLS, CREATEROLE, MEMBER ...) and `#aStartThatCannotLogInNamesTheFix`; message seen live: section 6 (b) |
| 2.7 | ✅ | CI `secrets · gitleaks` success in run 50090590161; `grep -rn PASSWORD backend/src/main/resources/db` = 0 lines |
| 3.1 | ✅ | `RowLevelSecurityIT#theSocietyIsSetForEveryStatementOfATransaction` |
| 3.2 | ✅ | `RowLevelSecurityIT#afterCommitRollbackOrExceptionTheNextTransactionHasNoSociety` (same `pg_backend_pid`) |
| 3.3 | ✅ | `RowLevelSecurityIT#failClosedOnAFreshConnection`, `#failClosedOnAReusedConnection` |
| 3.4 | ✅ | `RowLevelSecurityIT#anAutoCommitStatementSeesNoRows` |
| 3.5 | ✅ | `RowLevelSecurityIT#platformAndNoSocietySeeNoRows`; `SocietyIsolationIT#platformWorkSeesNoSocietyRowInTheDatabaseAndCannotCreateSocietyRecords` (R-1) |
| 3.6 | ✅ | `RowLevelSecurityNestingIT#requiresNewKeepsTheSociety`, `#runAsAfterATransactionSwitchesTheNextTransaction`; `SocietyIsolationIT` switch test unchanged |
| 3.7 | ✅ | `RowLevelSecurityIT#twoRequestsInARowOnOneConnectionSeeOnlyTheirSociety` |
| 4.1 | ✅ | `RlsInventoryIT#everyTableIsClassifiedWithItsRowSecurityAndPolicies` |
| 4.2 | ✅ | `RowLevelSecurityIT` parameterised `aNativeSelectSeesOnlyTheOwnSociety` (6 tables) |
| 4.3 | ✅ | `RowLevelSecurityIT` parameterised `nativeWritesCannotReachAnotherSociety` |
| 4.4 | ✅ | `NativeSqlTenancyIT#nativeSqlAndJdbcCannotReadAcrossSocieties`, `#nativeSqlCannotWriteAcrossSocieties`; `grep -c "knownGap_ " ` finds only the javadoc mention of the old name, no test with the prefix |
| 4.5 | ✅ | Section 6, three plans (bitmap/index scans, 2.8 / 0.5 / 0.3 ms) |
| 4.6 | ✅ | `SocietyIsolationIT` (6 other tests), `DetachedEntityCrossSocietyIT`, the 3 other tests of `NativeSqlTenancyIT`: assertions unchanged, green |
| 5.1 | ✅ | `PlatformTablesRlsIT#societyShowsOnlyTheOwnRowAndCannotBeDeleted` |
| 5.2 | ✅ | `FirstSetupIT#runningItAgainChangesNothing`, `#aDatabaseWithAnotherSocietyGetsNoSecondSociety`, `#theSetupCommandCreatesTheSocietyPrintsAMaskedNumberAndOpensNoPort`; CI `e2e` step "first society and admin"; manual `setup` section 6 |
| 5.3 | ✅ | `PlatformTablesRlsIT#personShowsOnlyPeopleOfTheOwnSociety` |
| 5.4 | ✅ | `LoginCodeIT`, `LoginSecurityIT`, `RefreshAndLogoutIT`, `SessionAuthenticationIT`, `PeopleCommandServiceTest`, `ResidentAccessServiceTest`, the import and "number in use" tests: assertions unchanged, green as the app role |
| 5.5 | ✅ | `PlatformTablesRlsIT#loginPathReturnsOnlyTheAccessFields`, `#numberInUseAnswersOnlyYesOrNo`, `#importLearnsOnlyWhichNumbersAreTaken`, `#narrowFunctionsAreOwnerOwnedSecurityDefinerWithAFixedSearchPath` |
| 5.6 | ✅ | `GuardRailBadExamplesTest#f024_narrowPathOutsideItsCallerIsRefused`, `SqlNameRulesTest`, `GuardRailRulesTest` |
| 6.1 | ✅ | `SocietySwitchIT` parameterised `aStatementCannotSwitchTheSociety`, `#aValueCopiedFromAnEarlierTransactionOfAnotherSocietyIsWorthless`, `#bindingWithTheProofOfAnotherSocietyIsRefused` |
| 6.2 | ✅ | `SocietySwitchIT#afterASwitchAttemptTheNextTransactionIsNormal` |
| 6.3 | ✅ | `GuardRailBadExamplesTest#f024_societyBindingOutsideTenancyIsRefused`, `SqlNameRulesTest` |
| 6.4 | ✅ | D-5 = prevention (ADR-012); no detection-only decision was taken |
| 7.1 | ✅ | `LoginCodeIT`, `LoginSecurityIT`, `RefreshAndLogoutIT`, `SessionAuthenticationIT` green; Playwright 72/72 twice |
| 7.2 | ✅ | `AuthCleanupAcrossSocietiesIT#cleanUpRemovesOldRowsOfEverySociety` |
| 7.3 | ✅ | `FirstSetupIT` (`setup`, `change-mobile` in jar mode: `#theChangeMobileCommandMovesThePersonAndEndsTheirSessions`, `#theChangeMobileCommandRefusesAnUnknownOldNumberAndANumberInUse`); manual `setup` on new databases (section 6) |
| 7.4 | ✅ | `HealthAndFlywayIT`; backend start as `hsp_app` in the e2e runs and CI step "start and wait for the health check" |
| 7.5 | ✅ | `AuditLogIT`; `DatabaseRolesIT#auditLogIsInsertOnlyForTheAppRole` |
| 7.6 | ✅ | ADR-012 "Rules for later features", ADR-007 amendment, `ARCHITECTURE.md` (written by the architect; unchanged by me) |
| 8.1 | ✅ | `DatabaseRolesIT#everyDataPathRunsAsTheAppRoleAndFlywayAsTheOwner`; `TestDatabase`, `AbstractIntegrationTest` (no `@ServiceConnection`) |
| 8.2 | ✅ | `OwnerJdbc`, 43 files switched (`git diff --stat 34b3924 HEAD -- backend/src/test`: 76 files); registry row |
| 8.3 | ✅ | New volume: container with the script mounted as in `compose.yaml` (section 6). Existing volume: simulated on a restored copy (section 6 (b)); the step is in `README.md` |
| 8.4 | ✅ | CI run 50090590161 on `bd5e3f5`: `backend`, `frontend`, `e2e` success; run id for the tester in section 9 |
| 8.5 | ✅ | `web/e2e` untouched (`git diff --stat 34b3924 HEAD -- web/e2e web/src` empty; only `web/README.md` changed); 72/72 twice with `psql -U hsp` helpers |
| 8.6 | ✅ | `README.md` section "Database users (F-024, row-level security)", `.env.example`, `web/README.md` |
| 9.1 | ✅ | `RlsInventoryIT#everyTableIsClassifiedWithItsRowSecurityAndPolicies`, `#aSocietyTableWithoutPolicyIsReported`, `#anUnclassifiedTableIsReported` |
| 9.2 | ✅ | header of `V12__row_level_security.sql`; ADR-012 |
| 9.3 | ✅ | ADR-012, ADR-007 amendment, `ARCHITECTURE.md`, `docs/FEATURE_REGISTRY.md` |
| 10.1 | ✅ | Section 5: 336 + 521 (base 312 + 448), local runs green, CI green |
| 10.2 | ✅ | Section 6: 72/72 twice on new databases, backend as `hsp_app`, no manual step between runs |
| 10.3 | ✅ | CI `frontend` success (run 50090590161) |
| 10.4 | ✅ | CI step "contract · API contract must be committed" success |
| 10.5 | ✅ | Section 5 table: +6 % and +1 % against run 49966931792 |
| 10.6 | ✅ | Section 6: empty database and V11 copy, data checksums identical |
| 10.7 | ✅ | `GlobalExceptionHandlerRlsTest#aRefusalOfTheDatabaseIsFoundAmongTheCausesAndTheTableIsNamed`, `RlsRefusalProbeIT#aPolicyRefusalReachingTheApiIsAGenericProblem` |

Design tasks T-1 to T-13: all done (section 1, same commits).

## 9. CI, cleanup, limitations

**CI.** Run 50080761913 (T-12) failed in `backend` (gitleaks) and `frontend` (prettier on `README.md`): fixed in `2656694`. Run 50087848121 failed in `backend` on the one test of deviation 8: fixed in `bd5e3f5`. Run **50090590161** on `bd5e3f5`: all three jobs success. Run 50087848121 had no Docker Hub 429. The document commit after `bd5e3f5` changes only `docs/` and starts one more run: its id and result are in HANDOFF.md.

**Cleanup done.** Containers `hsp-f024-e2e-pg` and `hsp-f024-old-pg` removed (they held all throwaway databases: `hsp_f024_e2e1`, `hsp_f024_e2e2`, `hsp_f024_empty`, `hsp_f024_explain`, `hsp_f024_v11copy`); the scratch worktree and the processes I started (backend jars, `next start`) stopped by process id; temporary files in the repo root (`.scratch-*`) deleted. Nothing was created in or dropped from the dev server `hsp-postgres-1`; its databases are as I found them. Testcontainers containers are removed by Ryuk.

**Known limitations.**
- `hsp_app` is not created on a dev server of someone else's volume until `pnpm db:app-role` runs (the start tells the fix).
- Local wall-clock time of `verify` is noisy on this machine (section 5); use CI for timing.
- RLS is not FORCEd: the table owner (Flyway, test helpers) is not bound by design (D-1); the application never connects as the owner (`DatabaseRoleCheck`, guard, tests).
- A scheduled job that works on society data must run once per society with `SocietyContext.runAs(society, ...)` outside a transaction (ADR-012 "Rules for later features"); `runAsPlatform` sees no society row.

## 10. What I am least sure about (for the tester)
- Order dependence of tests that share a Spring context with pool size 1 (deviation 8): try `-Dfailsafe.runOrder=reversealphabetical` and `random` once.
- The existing-volume step on the product owner's real volume was only simulated on a restored copy.

## 11. Rework round 1 (SEC-1, SEC-2, BUG-1)
Manager review `06-manager-review.md` section 5. Commits: BUG-1, SEC-2, SEC-1 (one each, `F-024: dev — rework <item>`). Migration `V13__rework_session_seals_and_no_temp.sql` (V12 untouched; V13 holds the seal columns of SEC-2 and the REVOKE of SEC-1, so it is in the SEC-2 commit).

| Item | Status | Evidence |
|---|---|---|
| BUG-1 mode 100755 | ✅ | `git ls-files -s infra/postgres/initdb/10-hsp-app-role.sh` -> `100755`; CI step "the application role exists" (see CI run id in HANDOFF.md) |
| SEC-2 keyed token hash | ✅ | `SessionService` uses `hasher.hash(token)`; `HmacHasher.sha256` removed (no other caller; `FlatImportService` has its own private `sha256`) |
| SEC-2 seals | ✅ | V13 columns `login_session.seal`, `refresh_token.seal`; `SessionService.sessionSeal/tokenSeal/sealsHold`, checked in `renewInTransaction` before any token; mismatch -> existing `Refused`, session ended `TAMPERED`, no audit row. No API change |
| SEC-2 (a) | ✅ | `RlsSecurityTesterIT#sec2a_aSessionAndRefreshTokenForgedInTheDatabaseAreRefused` (old SHA-256 hash, wrong keyed hash, copied seal; answer equal to unknown token, requestId ignored) |
| SEC-2 (b) | ✅ | `#sec2b_anOwnValidTokenPointedAtAnotherSocietysSessionIsRefused` |
| SEC-2 (c) | ✅ | `#sec2c_anOwnSessionRowChangedToAnotherSocietyIsRefusedAndDoesNotActAsIt` (renewal refused, `/me` with his access token 401); control `#sec2_anUntouchedSessionStillRenews` |
| SEC-2 auth ITs unchanged | ✅ | `RefreshAndLogoutIT`, `LoginCodeIT`, `LoginSecurityIT`, `SessionAuthenticationIT`, `WrongCodeLimitIT`: no assertion changed. Only two row look-ups in `RefreshAndLogoutIT` use `hasher.hash(...)` instead of `HmacHasher.sha256(...)` (the stored form changed) |
| SEC-2 docs | ✅ | ADR-006 and ADR-012 amendments dated 2026-12-18 (ADR-012 "Limits" names the four T tables) |
| SEC-1 no TEMP | ✅ | V13 `REVOKE TEMPORARY ... FROM PUBLIC` and from `${approle}` (as the owner); init script does the same for new volumes |
| SEC-1 `DatabaseRoleCheck` | ✅ | refuses start after Flyway when the role has TEMP (checked only after, because V13 removes it on an existing volume); `DatabaseRolesIT#aStartWithTooMuchPowerIsRefusedWithReasonAndFix` new case `TEMP|can create temporary tables` |
| SEC-1 turned test | ✅ | `RlsSecurityTesterIT#sec1_aTemporaryTableCannotBeCreatedAndTheRealTableGetsTheRow` (42501, "permission denied to create temporary tables", real `public.person` gets the row); `#sec1_theAppRoleHasNoTempPrivilegeOnTheDatabase`; `DatabaseRolesIT#appRoleHasNoTemporaryTablePrivilege` |
| Test that needed TEMP | note | `aTemporaryOperatorCannotHijackASecurityDefinerFunction` created temp objects as the app role; it now asserts `create temp table` and `create function pg_temp...` are refused (42501) |
| Existing volume V12 -> V13 | see section 12 | |

Test support changed: `TestLogin.login` seals its session (`SessionService.sessionSeal`, now public); `AuthCleanupAcrossSocietiesIT` passes `null` seals (rows only deleted). `knownGap_sec3_` to `sec6_` untouched.

## 12. Rework round 1: verification
- Local: full `mvn verify` once: 539 failsafe+unit-run lines, 1 failure (`HealthAndFlywayIT` version list lacked `13`; fixed, rerun green); `RlsSecurityTesterIT` 12/12, `DatabaseRolesIT`, `RefreshAndLogoutIT`, `LoginCodeIT`, `LoginSecurityIT`, `SessionAuthenticationIT`, `WrongCodeLimitIT`, `AuthCleanupAcrossSocietiesIT`, `RlsInventoryIT` green (run together).
- **CI run 50130077718** on `ef48141` (the last code push): backend, e2e, frontend all success. A docs-only commit after it starts one more run (id in HANDOFF.md).
- Existing volume V12 -> V13: on a throwaway container (`hsp-f024-rework-pg`, removed) the V13 `DO` block turned TEMP for a role from true to false. The full start of the jar against a V12 copy was not done here; the e2e job (new volume, Flyway V1 to V13, backend as `hsp_app`, Playwright login/renewal) covers the path, and `DatabaseRoleCheck` refuses a start if TEMP were still granted. The tester should do the V12 -> V13 jar start on a copy.
- Not done / limits: sessions before V13 have no seal and are refused (log in again). A tampered session is ended with reason `TAMPERED`, so someone with write access to the table can end another's session; he could already (the app role may update `login_session`).
- Least sure: any test of other classes that inserts `login_session` directly and then renews (only `TestLogin` does; it is sealed).
