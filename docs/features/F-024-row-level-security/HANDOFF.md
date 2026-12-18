# Handoff log — F-024 Row-level security

---
## 2026-12-17 — business-analyst → architect
**Feature:** F-024 Row-level security  **Stage result:** DONE
**Plan status set to:** Requirements done
**Branch:** `feature/F-024-row-level-security`  **Last commit:** not committed by the BA (no shell in this session); the main session commits `F-024: requirements — 01-requirements.md` and pushes  **Pushed:** no (main session does it)

### What I did
- Checked the precondition: F-003 is Done in `docs/PROJECT_PLAN.md` (signed off 2026-12-17; pull request #16 merged as `28b6a51`, confirmed by the main session).
- Wrote `01-requirements.md`: 10 stories, 56 ACs (Given/When/Then, each with its evidence: test class, command, CI job), 10 business rules, 16 edge cases, Definition of Done (15 items), traceability request → story and story → AC → evidence.
- Table inventory from the real migrations (`V1` to `V11`, test `V9000`): S tables with standard policy `society_member`, `wing`, `flat`, `tenancy`, `flat_link` (+ test-only `test_record`); P tables `society`, `person` (special rule, design question 1); T tables without policy `login_session` and `audit_log` (named exceptions: both have `society_id`), `refresh_token`, `login_code`, `login_failure`; F `flyway_schema_history`.
- Listed the eight cross-society reads in today's code (X-1 to X-8: login, per-request access, set-up "any society", set-up insert, "number in use", import known numbers, operator change-mobile, clean-up job) whose answers must not change.
- B-023 is US-1, first developer task, test code only. I found the same order-by-timestamp pattern in 4 more tests (`FlatHistoryAndListIT:91`, `OwnerLinkIT:172`, `FlatExportIT:181`, `WingIT:114`) and put them in the same task.
- Plan: F-024 status → Requirements done; new risk line (the "about 2 days" estimate is likely too low).

### Self-verification
- Input items covered: 22 / 22 request points (table 12.1 of `01-requirements.md`).
- No ⚠️ or ❌. AC-5.1, 5.3 and 6.1 are written for the recommended options (D-1 A, D-2 A, D-5 A); if the architect chooses otherwise, the design must give equally strong replacement ACs (AC-6.4 states the rule for D-5).

### Instructions for architect
1. Read: `01-requirements.md` (sections 5 and 10.3 first), ADR-007 (section 5 and all amendments), ADR-005, F-002 `05-security-report.md` R3.2 and R3.5, `ARCHITECTURE.md`.
2. Do: decide D-1 to D-11 with reasons; write the privilege matrix (AC-2.4); record the decisions in ADR-007 (amendment) or a new ADR-012; write `02-design.md` with a task list where T-1 is the B-023 test fix; map every AC to a test; give an honest estimate.
3. Reuse: `SocietyContext` / `SocietyTenantResolver` / `SocietyContextFilter`, `StartupSettingsGuard`, `GuardRails` with bad examples, `GlobalExceptionHandler`, `AbstractIntegrationTest`, the six direct-SQL classes, `compose.yaml` / `.env.example`.
4. Watch out for:
   - `SocietyStore.anyExists` must see every society. Under a plain policy on `society` it would see none, and set-up would create a second society (AC-5.2).
   - `current_setting('hsp.society_id', true)` reads back as an empty string on a connection that had the setting in an earlier transaction. `''::uuid` then fails, so the expression must treat empty as "no society" (AC-3.3).
   - `AccessDirectory` (login, and the access load before `SocietyContextFilter`) reads `society_member`, `person` and `society` before a society is known (X-1, X-2).
   - `refuseNumberInUse` and `knownNumbers` must still tell "own society" from "another society" without showing the other person (X-5, X-6, F-002 E-4).
   - 45 test files use plain JDBC for setup and inspection, for example `SecurityStructureIT` inserts rows of two societies. They need one owner helper (AC-8.2), and `@ServiceConnection` gives only one user today.
   - A compose init script runs only on a new volume, so existing local volumes need a README step (AC-8.3).
   - The e2e helpers (`web/e2e/db.ts`) use `psql -U hsp`, the owner. Keep that working.

### Open questions / blockers
- None for the product owner. Q17 stays a Phase 0 sign-off item, not F-024.
- Estimate vs "about 2 days" → for the Manager after the design (risk line of 2026-12-17).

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

---
## 2026-12-17 — architect → developer
**Feature:** F-024 Row-level security  **Stage result:** DONE
**Plan status set to:** Design done
**Branch:** `feature/F-024-row-level-security`  **Last commit:** `F-024: design — 02-design.md and ADR` (SHA in the architect's reply)  **Pushed:** yes

### What I did
- `02-design.md`: decisions D-1 to D-12, table classes, privilege matrix (4.3), full verified SQL of `V12__row_level_security.sql` and `V9001__test_record_rls.sql`, the role script, config and environment variables, classes with signatures, X-1 to X-8 with mechanism and proving test, 13 tasks with files, done criteria, verify commands and estimates (8.0 days), AC → test mapping of all 56 ACs, tester commands, rollback plan, risks.
- `ADR-012-row-level-security.md` (new); ADR-007 amended (section 5 replaced, list changes, job rule); `ARCHITECTURE.md` updated; plan status → Design done, risk line updated with the estimate.
- Checked before writing: the SQL on a throwaway PostgreSQL 16.16 container (fail closed, every switch form, write isolation, hardening, narrow paths, EXPLAIN, cost, role check), and the Spring wiring with the full integration suite in a throwaway copy of the backend (design section 13). Containers and the copy are deleted; the `hsp` database was not touched.

### Self-verification
- Every AC maps to a task and a test (02-design.md 10.2 and 12): 56 / 56.
- Requirement refinements for the Manager (not product-owner questions): R-1 `SocietyIsolationIT` platform test is turned round (AC-3.5 beats AC-4.6), R-2 `HealthAndFlywayIT` lists `12` and `9001`, R-3 `DELETE` on S/P tables is refused by privilege (stronger than "0 rows").

### Instructions for developer
1. Read: `02-design.md` sections 0, 4, 5, 9 (tasks), 9.3 and 9.4 (tests), then ADR-012.
2. Do: T-1 (B-023, test code only, own commit) first, then T-2 to T-13 in order; copy the SQL of 4.4, 4.5 and the script of 9.2 exactly.
3. Reuse: `SocietyContext`, `AccessDirectory`, `SocietyStore`, `StartupSettingsGuard`, `GuardRails`, `GlobalExceptionHandler`, `AbstractIntegrationTest`, `TestLogin`.
4. Watch out for:
   - `JpaTransactionManager` copies the dialect from the entity manager factory: set it on the factory (BeanPostProcessor), not on the transaction manager.
   - Do not keep `@ServiceConnection`: it gives the container superuser to the app and to Flyway.
   - Repository query methods run outside a transaction unless the interface is `@Transactional(readOnly = true)`: they then return nothing.
   - A `void` SQL function read with `singleValue()` throws ("Result value is null"); `record_login` returns `integer` for that reason.
   - The init script needs the executable bit in git (`git add --chmod=+x`) and LF.
   - Never assert an isolation result read through `OwnerJdbc`; never change an assertion except AC-1.x, AC-4.4, R-1, R-2.
   - The Flyway placeholder key is `approle` (lower case), the guard keeps `DB_USERNAME` a plain name.

### Open questions / blockers
- None for the product owner. For the Manager: estimate 8.0 developer days (plan said about 2) and R-1 to R-3.

## ▶ START NEXT AGENT
| | |
|---|---|
| **Next agent** | `developer` |
| **Feature** | F-024 Row-level security, folder `docs/features/F-024-row-level-security/` |
| **Branch** | `feature/F-024-row-level-security` (base `housing_society_1`) |
| **Ready to start?** | ✅ Yes: 02-design.md and ADR-012 committed and pushed, status Design done |
| **Command** | `/next-step F-024` |
| **Waiting on you** | none (the Manager may note the 8.0-day estimate and refinements R-1 to R-3; they do not block development) |

**Copy-paste prompt:**
> Use the **developer** agent for **F-024 Row-level security** (`docs/features/F-024-row-level-security/`).
> 1. Read first: `CLAUDE.md` → `docs/features/F-024-row-level-security/01-requirements.md` → `docs/features/F-024-row-level-security/02-design.md` (sections 0, 4, 5, 9, 9.1 to 9.5, 10, 13) → `docs/decisions/ADR-012-row-level-security.md` → ADR-007 amendment of 2026-12-17 → the latest note in `docs/features/F-024-row-level-security/HANDOFF.md` (architect → developer, 2026-12-17).
> 2. Work on branch `feature/F-024-row-level-security` (`git switch feature/F-024-row-level-security`). Never commit to `housing_society_1`.
> 3. Check before starting: `02-design.md` exists and F-024 status is Design done. If not, stop and report BLOCKED.
> 4. Your task: build F-024 by tasks T-1 to T-13 → deliver the code, tests and `03-dev-notes.md` (self-verification of all 56 ACs with evidence), one commit per task (`F-024: dev — T-<n> <what>`), pushed on the feature branch.
> 5. Focus on: T-1 (B-023, test code only) committed first; copy the SQL of 4.4 / 4.5 and the script of 9.2 exactly. Reuse: `SocietyContext`, `AccessDirectory`, `SocietyStore`, `StartupSettingsGuard`, `GuardRails`, `AbstractIntegrationTest`, `TestLogin`. Watch out: set the dialect on the entity manager factory; drop `@ServiceConnection`; `@Transactional(readOnly = true)` on every repository interface; `record_login` returns integer; init script executable with LF; no isolation assertion through `OwnerJdbc`; never touch the `hsp` database (use new databases for e2e).
> 6. Finish with `plan-check`, `handoff` and your own ▶ START NEXT AGENT block.

---
## 2026-12-17 — developer → tester
**Feature:** F-024 Row-level security  **Stage result:** DONE
**Plan status set to:** Dev done
**Branch:** `feature/F-024-row-level-security`  **Code commit judged by CI:** `bd5e3f5` (CI run **50090590161**: `backend`, `frontend`, `e2e` all success). Later commits change documents only.

### What I did
- T-1 to T-13 of the design, one commit per task (list with SHAs in `03-dev-notes.md` section 1). B-023 first (test code only).
- Backend: app role `hsp_app` + owner for Flyway; `V12` (policies, `hsp_rls` schema, 7 narrow functions); society bound per transaction by `SocietyBindingJpaDialect`; role check and start-up guard; error answer; 4 build rules; 8 new IT classes; 43 test files use `OwnerJdbc`.
- Results: backend 336 unit + 521 integration, 0 failures, green 5 times locally and in CI; Playwright 72/72 twice on new databases with the backend as `hsp_app`; V11 data copy identical after migration; EXPLAIN uses the indexes; CI timing +6 % (mvn verify) and +1 % (Playwright).
- Created nothing on the dev server `hsp-postgres-1` and did not touch the `hsp` database. All throwaway databases lived in two containers I removed.

### Self-verification
- 56 of 56 ACs and 13 of 13 tasks have evidence (`03-dev-notes.md` section 8). No ❌, no ⚠️.
- Deviations (section 7 of the notes): WingIT audit count (two rows, not one), new class `DatabaseRefusal`, owner detected from Flyway's connection, `hikari.initialization-fail-timeout=-1`, two extra test files edited (`MemberPersistenceIT`, `ConstraintErrorsIT`), clean-session fix for tests that share the one-connection context, `.gitleaksignore` for one test key in a pushed commit.

### Instructions for tester
1. Read: `03-dev-notes.md` (sections 4 to 8), then `02-design.md` 10.3 to 10.6.
2. Commands (Windows): `cd backend; .\mvnw.cmd -B verify` twice; the 10x run of `SecurityStructureIT` (design 10.3); the F-024 classes with `-Dit.test=DatabaseRolesIT,RlsInventoryIT,RowLevelSecurity*IT,PlatformTablesRlsIT,SocietySwitchIT,AuthCleanupAcrossSocietiesIT,NativeSqlTenancyIT,SocietyIsolationIT,FirstSetupIT,RlsRefusalProbeIT -Dtest=GuardRail*Test,SqlNameRulesTest,StartupSettingsGuardTest,DatabaseSocietyBinderTest,GlobalExceptionHandlerRlsTest -Dsurefire.failIfNoSpecifiedTests=false`. Also once with `-Dfailsafe.runOrder=reversealphabetical` and once with `random`.
3. Playwright twice on NEW databases (design 10.3): the backend must run as `hsp_app`, which needs the role. Do NOT run `pnpm db:app-role` against the product owner's `hsp` database; use a throwaway container with `infra/postgres/initdb` mounted (as in `03-dev-notes.md` section 6) and `E2E_DB_CONTAINER` / `E2E_DATABASE`. On Windows run `pnpm` without `MSYS_NO_PATHCONV` set.
4. Try to break it: other ways to set `hsp.society_id`, a repository method without a transaction, a second app on the app role, `set role`, the narrow functions with odd arguments, the init script (`HSP_APP_DB_USER` empty, same as owner), a start with the old `.env`.
5. Watch out: local wall-clock time of `verify` varies widely on the developer machine; judge speed by CI (AC-10.5).

### Open questions / blockers
- None for the product owner except the one step on the existing volume (`pnpm db:app-role`, `.env` values; `README.md` "Database users").

## ▶ START NEXT AGENT
| | |
|---|---|
| **Next agent** | `tester` |
| **Feature** | F-024 Row-level security, folder `docs/features/F-024-row-level-security/` |
| **Branch** | `feature/F-024-row-level-security` |
| **Ready to start?** | ✅ Yes: `03-dev-notes.md` exists, status Dev done, CI green on `bd5e3f5` (run 50090590161) |
| **Command** | `/next-step F-024` |
| **Waiting on you** | none (later, before you run the app on your own Docker volume: `pnpm db:app-role` once and the new `.env` values, see README) |

**Copy-paste prompt:**
> Use the **tester** agent for **F-024 Row-level security** (`docs/features/F-024-row-level-security/`).
> 1. Read first: `CLAUDE.md` → `01-requirements.md` → `02-design.md` (10.2 to 10.6) → `03-dev-notes.md` → the latest note in `HANDOFF.md`.
> 2. Work on branch `feature/F-024-row-level-security`. Never commit to `housing_society_1`.
> 3. Check before starting: `03-dev-notes.md` exists and F-024 status is Dev done.
> 4. Your task: verify all 56 ACs yourself (not by reading the dev notes), run the commands of `03-dev-notes.md` section 4 to 6 and design 10.3, write `04-test-report.md`, commit and push.
> 5. Focus on: backend `verify` twice plus the reversed and random class order; Playwright twice on new databases with the backend as `hsp_app` (throwaway container, never the `hsp` database); migration of a V11 copy; the existing-volume step; EXPLAIN (AC-4.5); CI run id of the last push.
> 6. Finish with `plan-check`, `handoff` and your own ▶ START NEXT AGENT block.

---
## 2026-12-17 — tester → security-tester
**Feature:** F-024 Row-level security  **Stage result:** DONE WITH ISSUES (1 Minor)
**Plan status set to:** Testing done
**Branch:** `feature/F-024-row-level-security`  **Last commit:** see `git log -1` (`F-024: test — 04-test-report.md`)  **Pushed:** yes

### What I did
- Checked all 56 ACs myself (not from the dev notes): 56 ✅, 0 ⚠️, 0 ❌ (AC-10.5 speed: last CI run 50109160208 within budget, earlier runs noisy). Report: `04-test-report.md`.
- Backend `verify`: 5 full runs green (default x2, reversed x2, random x1; 336 unit + 521/525 integration); `SecurityStructureIT` alone 10 of 10; Playwright 72/72 twice on new databases (backend as `hsp_app`); V11 copy migrated with identical checksums; new-volume and existing-volume README steps followed on throwaway containers; EXPLAIN uses the indexes; live probes as `hsp_app` found no way round the policies.
- Added tests: `RlsConcurrencyIT` (8 threads, alternating societies on the normal pool), `NarrowPathsEdgeCasesIT` (3 tests: odd arguments to the 7 narrow functions, `record_login`, a role with no grant). No developer test changed.
- Defect: BUG-1 Minor (init script committed as mode 100644, notes say 100755; works because the entrypoint sources it). CI speed noise recorded as OBS-5 (last run 50109160208: mvn verify +2 %, Playwright +10 %).
- Cleanup: my throwaway containers, volumes and processes removed; dev containers and the `hsp` database untouched.

### Self-verification
- Input items covered: 56 / 56 (table in `04-test-report.md` section 1). No ⚠️ or ❌.

### Instructions for security-tester
1. Read: `04-test-report.md` (section 2 observations OBS-2, OBS-4, section 5.4), `02-design.md`, `docs/decisions/ADR-012-*.md`, `V12__row_level_security.sql`, `DatabaseSocietyBinder`, `SocietyBindingJpaDialect`, `DatabaseRoleCheck`.
2. Do: attack the six switch forms (AC-6.1) and ADR-007 "Limits" K05 to K12 against a running database as `hsp_app`; the binding proof and key (held in app memory, D-11 owner credentials in the app process); `SECURITY DEFINER` functions (argument abuse, `person_insert` orphans, `record_login` for any id); privileges against the matrix; init script and `.env` handling.
3. Reuse: tester's `NarrowPathsEdgeCasesIT`, `RlsConcurrencyIT`, `RlsFixture`, `OwnerJdbc`.
4. Watch out: never touch the `hsp` database or the dev containers (hsp-postgres-1, hsp-s3-1, hsp-mailpit-1); use throwaway containers (compose with `-p <name>`, an own `--env-file` and own ports worked well); `pnpm db:app-role` needs `COMPOSE_PROJECT_NAME` and `COMPOSE_ENV_FILES` set to aim at a throwaway project.

### Open questions / blockers
- None. (BUG-1 is for the developer, any time before sign-off.)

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
## 2026-12-17 — security-tester → manager
**Feature:** F-024 Row-level security  **Stage result:** DONE, PASS WITH RISKS (0 Critical, 0 High, 2 Medium, 4 Low, 3 Info)
**Plan status set to:** Security done
**Branch:** `feature/F-024-row-level-security`  **Pushed:** yes (see `git log -1`)

### What I did
- Attacked the second guard live as `hsp_app` on a throwaway PostgreSQL 16.16 and with the backend jar: all switch forms, replay, definer functions (search_path with pg_temp objects), privileges against the matrix, init script, `.env`, gitleaks, actuator, error answer. Report: `05-security-report.md`.
- Findings: SEC-1 Medium (TEMP tables shadow real tables), SEC-2 Medium (forged `login_session`/`refresh_token` gives an access token of another society; refresh token is an unkeyed SHA-256), SEC-3 to SEC-6 Low, INFO-1 to 3.
- Added `RlsSecurityTesterIT` (8 tests; 6 are `knownGap_secN_` that turn red when fixed).
- Cleanup: container and databases removed, backend stopped by PID; dev containers, `hsp` database and `.env` untouched.

### Instructions for manager
1. Read `05-security-report.md`. Decide: SEC-1 and SEC-2 before F-004 (recommended, about 0.5 day: `REVOKE TEMPORARY` + role check; `HmacHasher` for the refresh token) or backlog. SEC-3 to SEC-6 to backlog (proposed Phase 1, with B-004 for INFO-1).
2. Write `06-manager-review.md`; on sign-off prepare the pull request.

## ▶ START NEXT AGENT
| | |
|---|---|
| **Next agent** | `manager` |
| **Feature** | F-024 Row-level security |
| **Ready to start?** | ✅ Yes: `05-security-report.md` exists, status Security done |
| **Command** | `/next-step F-024` |
| **Waiting on you** | Decide on SEC-1 and SEC-2 timing |

---
## 2026-12-17 23:59 — manager → developer
**Feature:** F-024 Row-level security  **Stage result:** SENT BACK
**Plan status set to:** Rework – developer
**Branch:** `feature/F-024-row-level-security`  **Last commit:** `F-024: manager — 06-manager-review.md round 1, sent back for SEC-1, SEC-2, BUG-1`  **Pushed:** yes

### What I did
- Reviewed all five stages against their input (`06-manager-review.md` section 1): every stage followed its handoff; 56 of 56 ACs met; 0 Critical or Major defects, 0 Critical or High findings.
- Ruled on the developer's deviations 1 to 9, the architect's R-1 to R-3 and AC-10.5: all accepted (section 1a). Estimate 8.0 days vs plan 2: accepted after the fact (1b).
- Ran 7 F-024 integration classes myself: 92 tests, 0 failures. CI 50115176087 green on `a22e0da`. Base `28b6a51` already merged in.
- Recorded the product owner's decision (2026-12-17): SEC-1 and SEC-2 fixed now, before F-004. Widened SEC-2 after reading `SessionService` and the V12 grants: a keyed hash alone does not stop re-pointing an own token or changing an own session row.
- Backlog: SEC-3 → B-026, SEC-4 → B-027, SEC-5 → B-028, SEC-6 → B-029, INFO-1 → B-030, INFO-2/3 → B-031.

### Self-verification
- Input items covered: 5 of 5 stage files, 9 of 9 deviations, R-1 to R-3, 2 + 4 + 3 findings, 1 defect, 5 observations placed.

### Instructions for developer
1. Read: `06-manager-review.md` section 5 (fix list) and section 3 (Manager finding), `05-security-report.md` SEC-1 and SEC-2, `04-test-report.md` BUG-1, ADR-012, ADR-006.
2. Do, in this order, one commit each: BUG-1 (mode 100755), SEC-2 (keyed renewal-token MAC bound to the session identity; acceptance (a), (b), (c); ADR-006 amendment, ADR-012 "Limits"), SEC-1 (no TEMP for the app role in every environment, `DatabaseRoleCheck` refusal; new `V13`, never edit V12).
3. Reuse: `HmacHasher`, `DatabaseRoleCheck`, `RlsFixture`, `OwnerJdbc`, `TestDatabase`, `RlsSecurityTesterIT`.
4. Watch out for: turn only `knownGap_sec1_` and `knownGap_sec2_` round (drop the prefix); `sec3_` to `sec6_` stay as they are. No assertion of the auth ITs changes. A REVOKE by a non-owner only warns, so the start check is the real guard. Throwaway containers only. Report the CI run id of your last push. Stop and report to the Manager if SEC-2 needs an API change or more than about 1 day.

### Open questions / blockers
- None for F-024. Q17 (who runs the 30-minute clean-machine README setup, on which PC) stays open for the Phase 0 sign-off → product owner.

## ▶ START NEXT AGENT
| | |
|---|---|
| **Next agent** | `developer` |
| **Feature** | F-024 Row-level security, folder `docs/features/F-024-row-level-security/` |
| **Branch** | `feature/F-024-row-level-security` (base `housing_society_1`) |
| **Ready to start?** | ✅ Yes: `06-manager-review.md` round 1 committed and pushed, status Rework – developer, fix list in section 5 |
| **Command** | `/next-step F-024` |
| **Waiting on you** | none (SEC-1 and SEC-2 "fix now" already decided by you on 2026-12-17). Q17 stays open for the Phase 0 sign-off |

**Copy-paste prompt:**
> Use the **developer** agent for **F-024 Row-level security** (`docs/features/F-024-row-level-security/`).
> 1. Read first: `CLAUDE.md` → `docs/features/F-024-row-level-security/06-manager-review.md` (section 5 fix list, section 3 Manager finding) → `05-security-report.md` (SEC-1, SEC-2) → `04-test-report.md` (BUG-1) → `02-design.md` sections 4.3, 4.4, 7 → `docs/decisions/ADR-012-row-level-security.md` and `ADR-006-login-sessions-and-tokens.md` → the latest note in `HANDOFF.md` (manager → developer, 2026-12-17).
> 2. Work on branch `feature/F-024-row-level-security` (`git switch feature/F-024-row-level-security`). Never commit to `housing_society_1`.
> 3. Check before starting: `06-manager-review.md` exists and F-024 status is Rework – developer. If not, stop and report BLOCKED.
> 4. Your task: fix BUG-1, SEC-2 and SEC-1 exactly as section 5 of `06-manager-review.md` says → code, a new `V13` migration (never edit V12), turned and new tests, ADR-006 / ADR-012 amendments, `03-dev-notes.md` section "Rework round 1", one commit per item, pushed.
> 5. Focus on: BUG-1 mode 100755; SEC-2 keyed renewal-token MAC bound to the session identity, refused on forged rows (a), re-pointed own token (b) and changed own session row (c), no auth assertion changed; SEC-1 no TEMP for the app role in every environment plus a `DatabaseRoleCheck` refusal. Turn `knownGap_sec1_` and `knownGap_sec2_` of `RlsSecurityTesterIT` round (drop the prefix); leave `knownGap_sec3_` to `sec6_` as they are (backlog B-026 to B-029). Reuse: `HmacHasher`, `DatabaseRoleCheck`, `RlsFixture`, `OwnerJdbc`, `TestDatabase`. Watch out: throwaway containers only, never the `hsp` database; report the CI run id of your last push; stop and report if SEC-2 needs an API change or more than about 1 day.
> 6. Finish with `plan-check`, `handoff` (to the tester for a short re-check) and your own ▶ START NEXT AGENT block.

## developer → tester, 2026-12-18 (rework round 1: BUG-1, SEC-2, SEC-1)
Done, one commit per item (`6403e10` BUG-1, `f4700ed` SEC-1, `ef48141` SEC-2 with `V13`). Last code push `ef48141`: **CI run 50130077718**, backend / e2e / frontend all success. Details and the AC table: `03-dev-notes.md` sections 11 and 12.
- Re-check: `git ls-files -s infra/postgres/initdb/10-hsp-app-role.sh` = 100755; `RlsSecurityTesterIT` (sec1_*, sec2a/b/c, sec2 control; sec3 to sec6 knownGap untouched); `DatabaseRolesIT` TEMP case; the five auth ITs (only two row look-ups in `RefreshAndLogoutIT` use `hasher.hash`); V12 -> V13 start of the jar on a throwaway copy (not done by me: only the SQL was tried on a throwaway container).
- Least sure: the V12 -> V13 existing-volume start; the choice to end a tampered session (`TAMPERED`).
- Throwaway containers only; `hsp` database and dev containers untouched.

## ▶ START NEXT AGENT
| | |
|---|---|
| **Next agent** | `tester` (short re-check), then `security-tester`, then `manager` round 2 |
| **Feature** | F-024, `docs/features/F-024-row-level-security/` |
| **Branch** | `feature/F-024-row-level-security` |
| **Ready?** | ✅ Yes |
| **Command** | `/next-step F-024` |
| **Waiting on you** | none |

> Use the **tester** agent for **F-024** short re-check after rework round 1. Read `03-dev-notes.md` sections 11 and 12 and the latest HANDOFF note. Check BUG-1 mode, the turned and new tests, the five auth ITs unchanged, V12 -> V13 on a throwaway existing-volume copy, and the CI run id. Append to `04-test-report.md`.

---
## 2026-12-18 — tester → security-tester (round 2 re-check)
**Result:** PASS. BUG-1 closed (mode 100755); `RlsSecurityTesterIT` 12/12, `DatabaseRolesIT` 29/29; five auth ITs green, no assertion changed; V12 to V13 jar start on a throwaway V12 database OK; CI 50130077718 green on `ef48141`. Details: `04-test-report.md` "Round 2".

## ▶ START NEXT AGENT
| | |
|---|---|
| **Next agent** | `security-tester` (short re-check), then `manager` round 2 |
| **Feature** | F-024, `docs/features/F-024-row-level-security/` |
| **Ready?** | Yes |
| **Command** | `/next-step F-024` |

> Use the **security-tester** agent for **F-024** short re-check of SEC-1 and SEC-2 after rework round 1. Read `03-dev-notes.md` sections 11 and 12, `04-test-report.md` round 2 and the latest HANDOFF note. Append to `05-security-report.md`.

---
## security-tester, F-024 round 2 (2026-12-18)
SEC-1 (TEMP revoked, V13 + init script + `DatabaseRoleCheck`) and SEC-2 (keyed refresh hash + session/token seals) re-checked: closed. `RlsSecurityTesterIT` 12/12, `DatabaseRolesIT` 29/29. Verdict PASS, 0 Critical/High. Open: SEC-3 to SEC-6 Low (backlog), INFO-4/INFO-5 (see `05-security-report.md` round 2). Status: Security done.

## ▶ START NEXT AGENT
| | |
|---|---|
| **Next agent** | `manager` (round 2 review) |
| **Ready to start?** | ✅ Yes |
| **Command** | `/next-step F-024` |

> Use the **manager** agent for **F-024 Row-level security**. Read `04-test-report.md` round 2, `05-security-report.md` round 2, `HANDOFF.md`; confirm SEC-1, SEC-2, BUG-1 closed, backlog SEC-3 to SEC-6, update `06-manager-review.md`, sign off and prepare the PR.

---
## 2026-12-18 — manager → product owner (final sign-off, round 2)
**Feature:** F-024 Row-level security  **Stage result:** DONE
**Plan status set to:** Done
**Branch:** `feature/F-024-row-level-security`  **Last commit:** `F-024: manager — final review round 2, sign-off`  **Pushed:** yes

### What I did
- Checked the rework against round 1 section 5: BUG-1 (`100755`), SEC-1 (`V13` REVOKE TEMPORARY, init script, `DatabaseRoleCheck` TEMP refusal) and SEC-2 (keyed token hash, session and token seals, variants a, b, c) all closed. Tester round 2 PASS, security round 2 PASS.
- Ran 11 integration classes myself (F-024 and the five auth ITs): **154 tests, 0 failures**. CI 50134285652 green on head `b395559`; 50130077718 green on the code commit `ef48141`. Base `28b6a51` already in HEAD.
- Read the code: seal check runs under the row lock before any state change, constant-time compare, same `Refused` answer; auth test diff has no assertion change.
- Backlog: B-026 to B-029 confirmed (Phase 1); added B-032 (INFO-4, seals cover expiry columns) and B-033 (registry rows for `seal` columns and `HmacHasher`); B-004 extended with INFO-5 and OBS-6.
- F-024 marked **Done**; status log line; `06-manager-review.md` round 2 with traceability; pull request prepared (below).

### Self-verification
- Input items covered: 3 of 3 fixes confirmed, 4 of 4 Low findings placed, 2 new Info and 1 observation placed, 1 own minor (M-1) placed. Nothing ⚠️ or ❌.

### Instructions for the product owner
1. Review and merge the pull request `F-024: Row-level security` (`feature/F-024-row-level-security` → `housing_society_1`). The Manager does not merge.
2. After the merge, on your own machine with an existing database volume: pull, then start as usual; Flyway applies V13 by itself. Everyone has to log in again (sessions from before V13 are refused on purpose).
3. When ready: the timed README setup on a clean Windows computer (AC-1.6 = AC-8.9), part of the Phase 0 phase-end checks.

### Open questions / blockers
- None for F-024. Phase 0 is not closed: phase-end checks still to run.

## ▶ START NEXT AGENT
| | |
|---|---|
| **Next agent** | **You, the product owner** (review and merge the F-024 pull request), then `manager` (`/status`, Phase 0 phase-end checks) |
| **Feature** | Phase 0 phase-end checks (F-024 Done, folder `docs/features/F-024-row-level-security/`) |
| **Branch** | after the merge: the latest `origin/housing_society_1` |
| **Ready to start?** | ❌ No for the manager status run: waiting on the product owner to merge the F-024 pull request |
| **Command** | product owner: review and merge on GitHub. After that, run: `/status` (→ manager) |
| **Waiting on you** | 1. Merge the F-024 pull request. 2. The timed README setup (AC-1.6 = AC-8.9) on a Windows computer that has never had HSP, Docker, Java 21, Node 24 or pnpm |

**Copy-paste prompt (after the merge):**
> Use the **manager** agent in status mode for **Phase 0** (`docs/PROJECT_PLAN.md` section 3, "Phase-end checks").
> 1. Read first: `CLAUDE.md` → `docs/PROJECT_PLAN.md` (Phase 0 table, Phase-end checks, backlog B-004, B-026 to B-033, status log) → `docs/features/F-024-row-level-security/06-manager-review.md` round 2 → the latest note in `docs/features/F-024-row-level-security/HANDOFF.md` (manager, 2026-12-18).
> 2. Work from the latest `origin/housing_society_1` (`git fetch origin`). Never commit to `housing_society_1`.
> 3. Check before starting: the F-024 pull request is merged into `housing_society_1` and F-001, F-002, F-003, F-024 are Done. If not, stop and report BLOCKED.
> 4. Your task: plan the Phase 0 phase-end checks → name the tester run (full backend suite, front-end tests, Playwright on a new database as `hsp_app`, on the merged main branch) and the product owner's timed clean-machine setup, then record the results and sign Phase 0 off when no Critical or High item is open.
> 5. Focus on: AC-1.6 / AC-8.9 (product owner, Windows), B-012 confirmed done, the full suite once on the merged code (ADR-011). Watch out: the full suite has not run on `housing_society_1` with F-024 merged yet.
> 6. Finish with `plan-check`, `handoff` and your own ▶ START NEXT AGENT block.
