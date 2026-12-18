# F-024 Row-level security: Manager review
**Current verdict (round 2, 2026-12-18): SIGNED OFF, DONE.** See "Round 2" at the end. Round 1 below is kept as history.

# Round 1
**Author:** manager · **Date:** 2026-12-17 · **Mode:** B (stage verification of all five stages) and C round 1 (final review, not signed off) · **Head reviewed:** `a22e0da` (CI run 50115176087 green, all three jobs)

## Verdict: SENT BACK → developer (round 1)

Every stage did what its input asked, and the 56 ACs are met with evidence (tester: 56 ✅, 0 ⚠️, 0 ❌). There are 0 Critical or Major defects and 0 Critical or High findings, so ADR-008 would allow a sign-off. **The product owner decided on 2026-12-17 (main session, answer "Fix now (Recommended)") that SEC-1 and SEC-2 are fixed now, before F-004.** F-024 therefore goes back to the developer for SEC-1, SEC-2 and BUG-1 (section 5). It is **not Done**.

Path after the rework: **developer → tester (short re-check) → security tester (re-check of SEC-1 and SEC-2) → manager round 2 (final sign-off and pull request).**

## 1. Instruction compliance
| Stage | Followed previous handoff? | Input fully covered? | Golden rules (reuse, generic, self-verify, registry, handoff) | Notes |
|---|---|---|---|---|
| Business analyst (`01-requirements.md`) | ✅ Precondition checked (F-003 Done, PR #16 merged as `28b6a51`); both plan design questions (Person/Society, `set_config` switch) carried into US-5 and US-6 | ✅ 22 of 22 request points → 10 stories, 56 ACs (table 12.1, 12.2); B-023 made US-1 and extended to 4 more tests with the same pattern | ✅ Reuse notes (section 11), Definition of Done (section 13), handoff with ▶ block. Flagged the "about 2 days" estimate as a risk before design (plan section 6) | Good: the traps in the architect handoff (empty `current_setting`, `anyExists`, login before a society is known, 45 JDBC test files) were all real and all handled in the design |
| Architect (`02-design.md`, ADR-012, ADR-007 amendment, `ARCHITECTURE.md`) | ✅ Read the listed inputs, decided D-1 to D-11 (+ D-12), ADR-012 written, T-1 = B-023 | ✅ 56 of 56 ACs mapped to a task and a test (10.2, 12); privilege matrix 4.3; rollback 4.6; SQL verified on PostgreSQL 16.16 and the wiring with the full suite in a spike (section 13) | ✅ Reuse plan (section 1), generic pieces (`hsp_rls`, `RlsInventoryIT`, `OwnerJdbc`), honest estimate | **One design miss:** section 7 called `TEMP` tables "harmless", considering only functions and operators; a temp *table* shadows a real table for unqualified names (= SEC-1). Also the class-T tables `login_session`/`refresh_token` were left writable for any society without a note in ADR-012 "Limits" (= SEC-2). Both are fixed now |
| Developer (`03-dev-notes.md`, code) | ✅ T-1 committed first (`8d77171`, `3a13731`, test code only; AC-1.4 checked by the tester); SQL copied from the design; dialect on the factory; `@ServiceConnection` dropped; throwaway containers only | ✅ 13 of 13 tasks, 56 of 56 ACs with evidence (section 8); 9 deviations disclosed (section 7, ruled in 1a) | ✅ Registry rows added (`FEATURE_REGISTRY.md` lines 55 to 63, incl. `DatabaseRefusal`, `OwnerJdbc`, `TestDatabase`, init script); CI run id reported (50090590161), as required since the F-003 risk of 2026-12-17 | **BUG-1:** dev notes T-3 say "mode 100755", the index says `100644` (checked: `git ls-files -s infra/postgres/initdb/10-hsp-app-role.sh` → `100644`). A claim without evidence; small, but fixed now |
| Tester (`04-test-report.md`) | ✅ Every instruction of the handoff done: verify x5 (default, reversed, random), `SecurityStructureIT` 10x, Playwright 72/72 twice on new databases as `hsp_app`, V11 copy, existing and new volume, EXPLAIN, CI run id | ✅ 56 of 56 ACs re-checked independently (not from the dev notes); 2 new test classes (`RlsConcurrencyIT`, `NarrowPathsEdgeCasesIT`) | ✅ Did not change developer tests; own test flaw found and fixed openly; cleanup recorded | Answered the developer's open point (class order, deviation 8). OBS-5 on CI timing noise is useful (ruling 1a item 10) |
| Security tester (`05-security-report.md`) | ✅ All focus points of the handoff attacked live as `hsp_app` (switch forms, replay, definer functions with `pg_temp`, privileges vs matrix, init script, `.env`, D-11) | ✅ OWASP checklist complete; 2 Medium, 4 Low, 3 Info, each with proof and fix | ✅ 8 tests in `RlsSecurityTesterIT` (2 hold, 6 `knownGap_secN_`), reused `RlsFixture`, `OwnerJdbc` | SEC-2 fix as recommended (keyed hash only) is **not enough**: see section 5 item 2, variants (b) and (c) |

### 1a. Rulings on the developer's deviations (`03-dev-notes.md` section 7) and the architect's refinements
| # | Deviation / refinement | Ruling | Reason |
|---|---|---|---|
| 1 | `WingIT`: `isNotEmpty()` + `anySatisfy` instead of the design's `hasSize(1)` | **Accepted** | The design's count was wrong (one `WING_CHANGED` row per changed field); the same facts are asserted; the baseline run failed on exactly that line |
| 2 | New class `DatabaseRefusal` | **Accepted** | Needed by the build rule on `java.sql` types; behaviour as designed (AC-10.7 green: `GlobalExceptionHandlerRlsTest`, `RlsRefusalProbeIT`); registered |
| 3 | Owner taken from `current_user` of Flyway's connection | **Accepted** | Design bug (Flyway user is null with a ready data source) found by `DatabaseRolesIT` MEMBER case; the fix is the safer source |
| 4 | `hikari.initialization-fail-timeout: -1` | **Accepted** | Lets `DatabaseRoleCheck` print reason and fix; the tester saw both refusal messages live (AC-2.6, test report 5.2) |
| 5 | `AccessDirectory` in two constructors | **Accepted** | Mechanical consequence of T-8 |
| 6 | `MemberPersistenceIT`, `ConstraintErrorsIT` edited beyond the list | **Accepted** | The tester read the assertion diff: 17 removed lines, all explained, same facts |
| 7 | R-1 (`SocietyIsolationIT` platform test turned round: `PLATFORM` sees no society row) | **Accepted** | AC-3.5 and BR-1 are more specific than AC-4.6; nothing in production uses `runAsPlatform` |
| 7 | R-2 (`HealthAndFlywayIT` lists `12`, `9001`) | **Accepted** | Every new migration changes that list |
| 7 | R-3 (`DELETE` refused by privilege instead of "0 rows") | **Accepted** | Stronger than the AC; tests assert "refused or 0 rows, row unchanged" |
| 8 | `reset hsp.society_id` in tests that share the one-connection context | **Accepted** | Test isolation only; the database behaved correctly; green in default, reversed and random order (tester runs 1 to 5) |
| 9 | `.gitleaksignore` with one fingerprint of a made-up test key | **Accepted** | CLAUDE.md 3a rule 4 forbids rewriting pushed history; the key is a fixed test vector, not a secret; local and CI gitleaks clean |
| 10 | AC-10.5 (speed) read on the last CI run | **Accepted** | Same code gave 132 to 194 s; last run 50109160208 is +2 % / +10 %, within +15 %. For later features the budget is read on the median of 3 CI runs (risk line of 2026-12-17 kept) |

### 1b. Estimate
The plan said "about 2 days"; the architect estimated **8.0 developer days** (+ about 1.5 tester, 1 security tester). The business analyst raised this risk before the design, and the design names the cause (platform tables, switch prevention, four environments, about 45 test files). Under ADR-011 the pipeline did not stop for a Manager decision before development, so the full scope went ahead without one. **Ruling:** the full scope is accepted after the fact. It was the right call for the entry condition of money data, and nothing was built outside the requirements. Lesson for the plan: security and infrastructure items get their estimate from the architect before the plan shows a number. The rework adds about **1.0 developer day** (section 5), plus about 0.25 tester and 0.25 security tester day.

## 2. Traceability (story level; per-AC evidence in `04-test-report.md` section 1, re-checked in round 2)
| Request point | US | AC | Task | Code / endpoint | Test case | Result |
|---|---|---|---|---|---|---|
| B-023 audit-order flake, first | US-1 | 1.1 to 1.4 | T-1, T-2 | 5 test files (test code only) | `SecurityStructureIT` 10x, full verify x5, `git log` | PASS |
| Separate app user, Flyway as owner, no bypass | US-2 | 2.1 to 2.7 | T-3, T-4, T-5 | init script, `V12` grants, `DatabaseRoleCheck`, `StartupSettingsGuard` | `DatabaseRolesIT` (27), `RlsInventoryIT`, `StartupSettingsGuardTest`; live start refusals | PASS |
| Society per transaction, fail closed, pool reuse | US-3 | 3.1 to 3.7 | T-5, T-7 | `SocietyBindingJpaDialect`, `DatabaseSocietyBinder`, repositories read-only tx | `RowLevelSecurityIT` (19), `RowLevelSecurityNestingIT`, `RlsConcurrencyIT` | PASS |
| One policy per society table, `knownGap_` turned | US-4 | 4.1 to 4.6 | T-4, T-11 | `V12` policies, `ix_member_person_society` | `RlsInventoryIT`, `RowLevelSecurityIT`, `NativeSqlTenancyIT`, EXPLAIN | PASS |
| Design question 1: `Person`, `Society` | US-5 | 5.1 to 5.6 | T-4, T-8, T-9 | 7 `hsp_rls` functions, `AccessDirectory`, `SocietyStore` | `PlatformTablesRlsIT`, `FirstSetupIT`, `NarrowPathsEdgeCasesIT`, guard-rail tests | PASS |
| Design question 2: no `set_config` switch | US-6 | 6.1 to 6.4 | T-4, T-5, T-9 | `hsp_rls.bind_society` + MAC (D-5 prevention) | `SocietySwitchIT` (12), live switch forms | PASS |
| Jobs, set-up, start-up, audit as app role | US-7 | 7.1 to 7.6 | T-8, T-11 | `AccessDirectory`, `SetupCommand`, `AuthCleanupJob` | login/session ITs, `AuthCleanupAcrossSocietiesIT`, `FirstSetupIT`, `AuditLogIT` | PASS |
| Testcontainers, CI, compose, README, e2e helpers | US-8 | 8.1 to 8.6 | T-3, T-6, T-12 | `TestDatabase`, `OwnerJdbc`, `ci.yml`, `README.md` | CI 50090590161 / 50115176087, new and existing volume runs | PASS |
| New tables cannot forget their policy | US-9 | 9.1 to 9.3 | T-11, T-13 | `RlsInventoryIT.EXPECTED`, ADR-012 rules | `RlsInventoryIT` with its failing examples | PASS |
| Regression, speed, migration safety, error answer | US-10 | 10.1 to 10.7 | T-10, T-13 | `GlobalExceptionHandler`, `DatabaseRefusal` | verify x5, Playwright 72/72 x2, CI, V11 copy checksums | PASS |
| Security test (not an AC) | – | – | – | – | `RlsSecurityTesterIT`: SEC-1, SEC-2 open (Medium) | **Rework** (section 5) |

## 3. Evidence I checked myself
- **Tests run (Manager, 2026-12-17 23:55, Windows, Testcontainers):** `.\mvnw.cmd -B verify -Dit.test=RlsSecurityTesterIT,DatabaseRolesIT,SocietySwitchIT,RowLevelSecurityIT,RlsInventoryIT,PlatformTablesRlsIT,RefreshAndLogoutIT -Dtest=none`: **92 tests, 0 failures, 0 errors** (8 + 27 + 12 + 19 + 4 + 6 + 16). The 6 `knownGap_secN_` tests are green, which means the weaknesses are still there as reported.
- **CI:** `gh run list`: run 50115176087 on head `a22e0da` success; 50109160208 and 50110986438 success.
- **Base:** `origin/housing_society_1` = `28b6a51` is an ancestor of HEAD; no merge needed.
- **Files opened:** `infra/postgres/initdb/10-hsp-app-role.sh` index mode `100644` (BUG-1 confirmed); `SessionService.java` lines 94, 100, 179 (`HmacHasher.sha256` for the renewal token; `renewInTransaction` trusts `person_id`, `member_id`, `society_id` read from the `login_session` row); `SessionAuthenticator.authenticate` (per request: session person must equal the signed JWT person); `V12__row_level_security.sql` grants (`SELECT, INSERT, UPDATE, DELETE ON login_session`, `SELECT, INSERT, UPDATE ON refresh_token`); `RlsSecurityTesterIT` lines 107 to 163; `FEATURE_REGISTRY.md` rows 55 to 63; `02-design.md` section 7 ("TEMP ... harmless").
- **Manager finding from the code reading (adds to SEC-2):** because the app role can UPDATE both tables for any society, an attacker with SQL execution does not need to forge a token. He can (b) point the row of his **own** valid renewal token at another society's existing session (`refresh_token.session_id`), or (c) change his **own** session row's `person_id`/`member_id`/`society_id` to another society's admin and then renew with his own valid token. A keyed hash of the token alone closes neither. The fix list therefore asks that the session's identity is bound to the token by the key as well.

## 4. Open items
| ID | Type (bug/sec/minor) | Decision (fix now / backlog B-xxx) |
|---|---|---|
| SEC-1 | sec, Medium | **Fix now** (product owner, 2026-12-17): section 5 item 1 |
| SEC-2 | sec, Medium | **Fix now** (product owner, 2026-12-17), widened by the Manager to variants (b) and (c): section 5 item 2 |
| BUG-1 | bug, Minor | **Fix now** with the rework: section 5 item 3 |
| SEC-3 | sec, Low (`record_login` any member, any time, no audit) | Backlog **B-026**, Phase 1, first batch |
| SEC-4 | sec, Low (`mobiles_in_use` no cap; enumeration) | Backlog **B-027**, Phase 1, first batch (cap); rate limits with B-004 |
| SEC-5 | sec, Low (orphan `person` rows) | Backlog **B-028**, Phase 1, with B-004 (before the first deployment to any server) |
| SEC-6 | sec, Low (app role changes its own `ALTER ROLE ... SET`) | Backlog **B-029**, Phase 1, first batch |
| INFO-1 | info (superuser owner password in the app environment) | Backlog **B-030**, Phase 1, with B-004 |
| INFO-2, INFO-3 | info (no count of refused binds; FK to `person` not RLS-checked) | Backlog **B-031**, Phase 3, reviewed with F-023 (multi-society). No fix planned before |
| OBS-1 to OBS-5 (tester) | observations | No action; OBS-4 = SEC-5 (B-028), OBS-2 = SEC-3 (B-026), OBS-5 = ruling 1a item 10 |

## 5. Fix list (SENT BACK to the developer)
Order: BUG-1, SEC-1, SEC-2. One commit per item (`F-024: dev — rework SEC-1 ...`). **Never edit `V12` (applied migration)**: a schema change is a new `V13__...sql`. Stay inside this list. If the SEC-2 work grows beyond about 1 day or changes the API contract, stop and report to the Manager.

1. **BUG-1 (Minor): init script executable bit.**
   - Do: `git update-index --chmod=+x infra/postgres/initdb/10-hsp-app-role.sh`, commit.
   - Accept: `git ls-files -s infra/postgres/initdb/10-hsp-app-role.sh` shows `100755`; CI step "services · the application role exists (F-024)" green.

2. **SEC-2 (Medium): session tables writable for any society; renewal token stored as an unkeyed SHA-256.**
   - Do: store and look up the renewal token with the key `HSP_AUTH_HASH_KEY` (`HmacHasher.hash`, not `HmacHasher.sha256`; `SessionService` lines 94, 100, 179) **and** bind it to its session's identity, so a row changed in the database no longer matches. Example (the developer may choose another with the same effect): the stored hash is the keyed MAC of the token together with `session_id`, and `login_session` carries a keyed MAC of `id, person_id, member_id, society_id, client` (new column in `V13`), checked in `renewInTransaction` before any token is issued. A mismatch answers the existing `Refused` (same answer as an unknown token, no new error code, no API change), ends that session, and writes no audit row with token data. Sessions created before the change are refused, so local users log in again; no server exists, so nothing else is needed. If `plain SHA-256` stays referenced anywhere for renewal tokens, remove it (keep `sha256` only if another caller needs it, and say which).
   - Accept (new or turned tests in `RlsSecurityTesterIT` or `RefreshAndLogoutIT`):
     - (a) `knownGap_sec2_...` turned round and renamed without the prefix: a `login_session` + `refresh_token` written by the app role for society B with an attacker-known token gets the existing refusal on `POST /api/v1/auth/refresh` (the same status and body as an unknown token), and `GET /api/v1/me` with anything obtained is never B's admin.
     - (b) new test: the attacker's **own valid** renewal token row is pointed (`update refresh_token set session_id = ...`) at an existing session of society B → refused, no token for B.
     - (c) new test: the attacker's **own** `login_session` row is changed to B's `person_id`, `member_id`, `society_id` → renewal with his own valid token refused; and a request with his still-valid access token does not act as B (already true through `SessionAuthenticator`; assert it).
     - `RefreshAndLogoutIT`, `LoginCodeIT`, `LoginSecurityIT`, `SessionAuthenticationIT`, `WrongCodeLimitIT` green with **no assertion changed**; Playwright login and renewal flows green in CI `e2e`.
     - Docs: dated amendment in `docs/decisions/ADR-006-login-sessions-and-tokens.md` (renewal token is now a keyed MAC bound to the session; reason SEC-2), and ADR-012 "Limits" names the T tables (`login_session`, `refresh_token`, `login_code`, `login_failure`) as writable by the app role for any society, and how each is protected (keys, not RLS). `RlsInventoryIT.EXPECTED` / privilege matrix updated if `V13` adds a column or grant.

3. **SEC-1 (Medium): `hsp_app` can create TEMP tables that shadow real tables on a pooled connection.**
   - Do: remove the TEMPORARY privilege on the application database from `PUBLIC` and from the app role, in every environment: a `V13` statement run by Flyway as the owner (for example a `DO` block with `format('REVOKE TEMPORARY ON DATABASE %I FROM PUBLIC', current_database())` and the same for `${approle}`), and/or the init script for new volumes. A `REVOKE` by a non-owner only warns, so the real guard is the next point: `DatabaseRoleCheck` refuses the start (reason and fix printed, like the other reasons) when `has_database_privilege(<app user>, current_database(), 'TEMP')` is true. Confirm that nothing in the application needs temporary tables (no `@Inheritance` in `backend/src/main/java`, checked by the Manager; Hibernate bulk mutations then need none); the full backend suite in CI is the proof.
   - Accept:
     - `knownGap_sec1_...` turned round and renamed without the prefix: `create temp table person (...)` as the app role fails with SQLSTATE `42501` ("permission denied to create temporary tables"), and the real `public.person` gets the row of society B.
     - `DatabaseRolesIT`: one more parameterised case "app role has TEMP" → start refused with reason and fix.
     - `RlsInventoryIT` (or `DatabaseRolesIT`) asserts the app role has no TEMP on the database, so the matrix covers it.
     - Works on: Testcontainers (CI `backend`), a new local volume, the CI `e2e` compose stack, and an **existing** volume at V12 (throwaway copy: start the jar, Flyway applies V13, health UP; README "Database users" updated if an extra step is needed). Never on the product owner's `hsp` database.

4. **For all items:** full backend suite green in CI on the last push (report the run id; all three jobs); `03-dev-notes.md` new section "Rework round 1 (SEC-1, SEC-2, BUG-1)" with the acceptance points above marked ✅/❌ with evidence; registry row changes if a reusable piece changes (for example `HmacHasher`, `DatabaseRoleCheck`); plan status → `Dev done` (rework); handoff to the tester.

**After the developer:** tester short re-check (BUG-1 mode, the turned and new tests green, the five auth ITs unchanged and green, V12 → V13 on a throwaway existing-volume copy, CI run id), then security tester re-check of SEC-1 and SEC-2 including variants (b) and (c) live as `hsp_app`, then **manager round 2**: final sign-off, traceability re-check, pull request `feature/F-024-row-level-security` → `housing_society_1`.

## 6. Plan update
Status set to: **Rework – developer** (not Done). Backlog added: B-026 to B-031. Risk added: none new; the F-024 estimate risk line is closed with ruling 1b. Status log: one line for this review. Next feature recommended after F-024 is Done: Phase 0 sign-off items (phase-end full suite, AC-1.6 and AC-8.9 with Q17), then F-004 (Phase 1).

Round 1 next step (done): developer rework, then the tester and security-tester re-checks. The current ▶ START NEXT AGENT block is at the end of round 2.

---
# Round 2: final sign-off (2026-12-18)
**Author:** manager · **Mode:** C (final sign-off) after rework round 1 · **Head reviewed:** `b395559` (code `ef48141`; later commits docs only)

## Verdict: SIGNED OFF, F-024 is DONE
SEC-1, SEC-2 and BUG-1 are fixed and confirmed by the tester (round 2 PASS), the security tester (round 2 PASS) and my own checks below. 56 of 56 ACs met; 0 Critical or Major defects open; 0 Critical, High or Medium security findings open. The Low and Info items are on the backlog with a planned phase (R2.4). This meets ADR-008.

## R2.1 Instruction compliance (rework round)
| Stage | Followed previous handoff? | Input fully covered? | Golden rules | Notes |
|---|---|---|---|---|
| Developer rework (`03-dev-notes.md` sections 11, 12) | ✅ Order and commits as asked: `6403e10` BUG-1, `f4700ed` SEC-1, `ef48141` SEC-2 with `V13` (V12 not edited); stayed inside the fix list; no API change | ✅ Every acceptance point of round 1 section 5 marked ✅ with a test name or command; the one item it could not do (V12 to V13 jar start on a copy) was said openly and handed to the tester | ✅ Reused `HmacHasher`, `DatabaseRoleCheck`, `RlsFixture`, `OwnerJdbc`; `HmacHasher.sha256` removed (no other caller; `FlatImportService` has its own); ADR-006 and ADR-012 amended 2026-12-18; registry row `DatabaseRoleCheck` updated; CI run id reported (50130077718) | Minor gap M-1 (R2.4): no registry row for the new `seal` columns (V13) and no row for `HmacHasher` at all (gap since F-002) |
| Tester round 2 (`04-test-report.md` "Round 2") | ✅ Every item of the developer's handoff: BUG-1 mode, turned and new tests, five auth ITs unchanged (assertion diff read), V12 to V13 jar start on a throwaway V12 database, CI id | ✅ | ✅ No developer test changed or weakened; cleanup recorded | Did the existing-volume upgrade the developer could not: start refused with TEMP, then V13 applied, health UP, TEMP false. OBS-6 (old sessions refused) noted for release notes |
| Security tester round 2 (`05-security-report.md` "Round 2") | ✅ Re-attacked SEC-1 and SEC-2 incl. the Manager's variants (b) and (c) | ✅ SEC-1, SEC-2 closed with proof; SEC-3 to SEC-6 and INFO-1 to 3 unchanged | ✅ Read `renewInTransaction` (seal check before any state change, same `Refused` answer, no oracle); checked no `pom.xml` change | Two new Info notes (INFO-4, INFO-5), none above Low |

## R2.2 Evidence I checked myself
- **Tests run (Manager, 2026-12-18, Windows, Testcontainers):** `.\mvnw.cmd -B verify -Dit.test=RlsSecurityTesterIT,DatabaseRolesIT,RlsInventoryIT,SocietySwitchIT,RowLevelSecurityIT,RefreshAndLogoutIT,LoginCodeIT,LoginSecurityIT,SessionAuthenticationIT,WrongCodeLimitIT,HealthAndFlywayIT -Dtest=none`: **154 tests, 0 failures, 0 errors, BUILD SUCCESS** (12 + 29 + 4 + 12 + 19 + 16 + 29 + 7 + 11 + 10 + 5). `RlsSecurityTesterIT` 12/12 means the `sec1_` and `sec2a/b/c` tests hold and the four `knownGap_sec3_` to `sec6_` still describe today's (backlogged) behaviour.
- **CI:** run 50130077718 on `ef48141` (last code commit) success, all three jobs; run **50134285652 on head `b395559` success**. Runs 50131655788, 50132623514, 50133725956 were cancelled by newer pushes (docs only), not failed.
- **Base:** `origin/housing_society_1` = `28b6a51` (PR #16) is an ancestor of HEAD; nothing to merge.
- **BUG-1:** `git ls-files -s infra/postgres/initdb/10-hsp-app-role.sh` → `100755`.
- **SEC-1 code:** `V13__rework_session_seals_and_no_temp.sql` `DO` block revokes TEMPORARY from `PUBLIC` and from `${approle}` (run by Flyway as owner); init script has the same two `\gexec` lines for new volumes; `DatabaseRoleCheck.afterMigration` adds the TEMP check (`has_database_privilege(current_user, current_database(), 'TEMP')`) with reason and fix.
- **SEC-2 code:** `SessionService`: token stored and looked up with `hasher.hash` (keyed); `sessionSeal` over id, person, member, society, client; `tokenSeal` over token hash and session id; `sealsHold` uses `constantTimeEquals` and runs in `renewInTransaction` after the lock and before the expiry, idle and reuse logic; mismatch ends the session `TAMPERED` and returns the existing `Refused`. Covers (a), (b) and (c) of round 1 section 5.
- **Auth tests unchanged:** `git diff 5221530 HEAD -- backend/src/test/java/com/hsp/auth`: only `RefreshAndLogoutIT`, one injected field and two look-ups `HmacHasher.sha256(..)` → `hasher.hash(..)`; no assertion changed.
- **Docs:** ADR-006 "Amended 2026-12-18 (F-024 rework, SEC-2)" and ADR-012 "Amended 2026-12-18 (F-024 rework, SEC-1, SEC-2)" present.

## R2.3 Traceability (final)
Rows US-1 to US-10 of round 1 section 2 stand unchanged (56 of 56 ACs PASS; no AC changed in the rework, `HealthAndFlywayIT` version list extended by `13` as every migration does, ruling 1a R-2). The rework rows:

| Request point | ID | Fix list item | Code | Test case | Result |
|---|---|---|---|---|---|
| Init script executable | BUG-1 (Minor) | 5.1 | index mode `100755` | `git ls-files -s`; CI step "the application role exists" (run 50130077718) | PASS, closed |
| Renewal token keyed, bound to its session | SEC-2 (Medium) | 5.2 | `V13` `seal` columns, `SessionService` seals, `SessionStore` | `RlsSecurityTesterIT#sec2a_`, `#sec2b_`, `#sec2c_`, `#sec2_anUntouchedSessionStillRenews`; five auth ITs (73 tests) green | PASS, closed |
| No TEMP for the app role | SEC-1 (Medium) | 5.3 | `V13` `REVOKE`, init script, `DatabaseRoleCheck` | `RlsSecurityTesterIT#sec1_` (2), `DatabaseRolesIT` TEMP case and `#appRoleHasNoTemporaryTablePrivilege`; tester V12 to V13 upgrade | PASS, closed |
| Existing volume upgrade | SEC-1 | 5.3 | Flyway V13 at start | tester round 2: refused with TEMP, then V13 applied, health UP | PASS |

## R2.4 Open items (none blocks, ADR-008)
| ID | Type | Decision |
|---|---|---|
| SEC-1, SEC-2 | sec, Medium | **Closed** (round 2) |
| BUG-1 | bug, Minor | **Closed** (round 2) |
| SEC-3 | sec, Low | Backlog **B-026**, Phase 1 first batch (confirmed) |
| SEC-4 | sec, Low | Backlog **B-027**, Phase 1 first batch (confirmed) |
| SEC-5 | sec, Low | Backlog **B-028**, Phase 1 with B-004 (confirmed) |
| SEC-6 | sec, Low | Backlog **B-029**, Phase 1 first batch (confirmed) |
| INFO-1 / INFO-2, INFO-3 | info | B-030 (Phase 1, with B-004) / B-031 (Phase 3, with F-023), unchanged |
| INFO-4 | info: seals do not cover `expires_at`, `last_used_at`, `ended_at` | Backlog **B-032**, Phase 1 first batch, with B-026 (same developer task; no cost) |
| INFO-5 | info: `HSP_AUTH_HASH_KEY` is now the key that protects the session tables | Added to **B-004** (server deployment: key from a secret store, never in the database, git or logs; rotation = forced re-login) |
| OBS-6 | observation: sessions from before V13 are refused | Release note only; local demo data, users log in again. Noted in B-004 (first server release notes) |
| M-1 | minor doc gap: registry has no rows for `login_session.seal` / `refresh_token.seal` (V13) and `HmacHasher` | Backlog **B-033**, Phase 1, first developer task of the first batch (5 minutes) |

## R2.5 Estimate
Rework estimated at about 1.0 developer day plus 0.5 test and security day; done the same day, within the budget. F-024 total stays at the accepted 8.0 + rework (ruling 1b).

## R2.6 Plan update
F-024 → **Done** (2026-12-18). Backlog: B-026 to B-029 confirmed, B-032 and B-033 added, B-004 extended (INFO-5, OBS-6). Status log: one line. With F-024 Done, **every Phase 0 feature (F-001, F-002, F-003, F-024) is Done**; Phase 0 is not closed until the phase-end checks in plan section 3 have run (full suite and browser tests on the merged `housing_society_1`, AC-1.6 = AC-8.9 timed README setup by the product owner on a clean Windows computer, Q17 answered 2026-12-18) and the Manager signs Phase 0 off.

## R2.7 Pull request
**Pull request #17**: https://github.com/surajmane24/housing_society_project/pull/17 (`feature/F-024-row-level-security` → `housing_society_1`, title `F-024: Row-level security`). **The product owner reviews and merges it; the Manager does not merge.**

## ▶ START NEXT AGENT
| | |
|---|---|
| **Next agent** | **You, the product owner** (review and merge pull request #17), then `tester` (Phase 0 phase-end test run), then `manager` (Phase 0 sign-off) |
| **Feature** | Phase 0 phase-end checks (F-024 is Done; folder `docs/features/F-024-row-level-security/`) |
| **Branch** | after the merge: the latest `origin/housing_society_1` |
| **Ready to start?** | ❌ No for the tester: waiting on the product owner to merge the F-024 pull request into `housing_society_1` |
| **Command** | product owner: review and merge on GitHub; after that, run: `/status` (→ manager, starts the Phase 0 phase-end checks) |
| **Waiting on you** | 1. Merge pull request #17. 2. When ready, the timed README setup (AC-1.6 = AC-8.9) on a Windows computer that has never had HSP, Docker, Java 21, Node 24 or pnpm; note the start and end time |

**Copy-paste prompt (after the merge):**
> Use the **manager** agent in status mode for **Phase 0** (`docs/PROJECT_PLAN.md` section 3, "Phase-end checks").
> 1. Read first: `CLAUDE.md` → `docs/PROJECT_PLAN.md` (Phase 0 table, Phase-end checks, backlog B-004, B-026 to B-033, status log) → `docs/features/F-024-row-level-security/06-manager-review.md` round 2 → the latest note in `docs/features/F-024-row-level-security/HANDOFF.md` (manager, 2026-12-18).
> 2. Work from the latest `origin/housing_society_1` (`git fetch origin`). Never commit to `housing_society_1`.
> 3. Check before starting: the F-024 pull request is merged into `housing_society_1` and F-001, F-002, F-003, F-024 are Done. If not, stop and report BLOCKED.
> 4. Your task: plan the Phase 0 phase-end checks → name the tester run (full backend suite, front-end tests, Playwright on a new database as `hsp_app`, on the merged main branch) and the product owner's timed clean-machine setup, then record the results and sign Phase 0 off when no Critical or High item is open.
> 5. Focus on: AC-1.6 / AC-8.9 (product owner, Windows), B-012 confirmed done, the full suite once on the merged code (ADR-011). Watch out: the full suite has not run on `housing_society_1` with F-024 merged yet.
> 6. Finish with `plan-check`, `handoff` and your own ▶ START NEXT AGENT block.
