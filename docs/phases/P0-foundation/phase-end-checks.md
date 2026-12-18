# Phase 0 (M0 Foundation): phase-end checks
**Owner:** Manager · **Rules:** ADR-008 (phase delivery, blocking rule), ADR-011 (full suite and full security checklist at phase end) · **Plan:** `docs/PROJECT_PLAN.md` section 3, "Phase-end checks"
**Planned:** 2026-12-18 (Manager, status mode) · **Code under test:** `housing_society_1` at merge commit `437c253` (pull request #17, F-024) or later; record the exact commit you ran
**Result:** **Phase 0 (M0) SIGNED OFF by the Manager, 2026-12-18 (PE-7, section 8)**, with two accepted gaps removed by the product owner: PE-5 (full security checklist) and PE-6 (timed README setup, AC-1.6 = AC-8.9, **not passed**, moved to the Phase 1 phase-end checks as B-036)

Status values in this file: `Pending` · `Running` · `PASS` · `FAIL` · `Not passed (backlog)`. A result is only written here with evidence (command, counts, run id, times). **Nothing below is passed until its row says PASS with evidence.**

## 0. Entry conditions (Manager, checked 2026-12-18)
| # | Condition | Result | Evidence |
|---|---|---|---|
| E-1 | Every Phase 0 feature is Done | ✅ | Plan section 3: F-001 (PR #1), F-002 (PR #9), F-003, F-024 (PR #17) all `Done` |
| E-2 | Pull request #17 merged into `housing_society_1` | ✅ | `gh pr view 17`: MERGED 2026-12-18T01:20:13Z, merge commit `437c253` |
| E-3 | B-012 (F-002 carry-over, SEC-26 High) done | ✅ | Closed in F-003 round 1 (2026-12-13); residual F-003/SEC-2 fixed in T-B0: `application.yml:55` `org.hibernate.orm.jdbc.error: "OFF"`, `SecurityStructureIT.java:237-245` turned round. No `knownGap_` test left in `SecuritySliceBIT`, `SecurityStructureIT`; the BUG-4 `@Disabled` is gone (only BUG-5 = B-013, Phase 1, stays disabled) |
| E-4 | B-002 Hindi and Marathi texts approved and loaded | ✅ | Closed 2026-12-17 (`e23713d`, F-003 round 2) |
| E-5 | B-023 (audit-order flake) fixed before the phase-end full suite | ✅ | F-024 T-1, `8d77171`, `3a13731` (F-024 `03-dev-notes.md` line 10) |
| E-6 | No Critical or Major defect, no Critical or High finding open in any Phase 0 feature | ✅ | F-001 to F-024 final reviews; open items are Medium or lower and dated in the backlog (B-004, B-007, B-013, B-014, B-017, B-020 to B-033) |

## 1. Checks to run
| # | Check | Who | How (on the merged code) | Pass rule | Status | Result / evidence |
|---|---|---|---|---|---|---|
| PE-1 | CI on the merge commit | Manager | GitHub Actions run on `437c253` (push to `housing_society_1`): jobs backend, frontend, e2e | All three jobs green | **PASS** | GitHub Actions run 50200249760 on `437c253` (push to `housing_society_1`, 2026-12-18 01:20 UTC): completed, conclusion success; jobs `backend`, `frontend`, `e2e` all success (checked 07:18 IST with `gh run view`). |
| PE-2 | **Full backend suite**, once on the merged code (ADR-011) | `tester` | New worktree or clean checkout of `origin/housing_society_1`; `cd backend`; `.\mvnw.cmd -B verify` (Testcontainers, PostgreSQL 16.16). Record unit and integration counts, time, IST clock | 0 failures, 0 errors. A failure is re-run alone once; if it passes alone, report it as a flake with its cause (it is still a defect). `knownGap_` tests pass as documented (they describe backlogged gaps) | **PASS** | `437c253` clean worktree, `cd backend; .\mvnw.cmd -B verify`, started 06:58 IST, BUILD SUCCESS 07:08 IST, 10:23 min. Unit (surefire) 336 run, 0 failures, 0 errors, 2 skipped (`SpreadsheetManyRowsSecTest`, `SpreadsheetManySheetsSecTest`: `@EnabledIfSystemProperty hsp.secLoad`, load probes by design). Integration (failsafe) 539 run, 0 failures, 0 errors, 1 skipped (`PeopleTesterIT` BUG-5 = B-013, Phase 1). Total 875 run. No `knownGap_` failure. Nothing failed, so no re-run. |
| PE-3 | **Front-end tests and static checks** | `tester` | From the root: `pnpm install --frozen-lockfile`, `pnpm format:check`, `pnpm lint`, `pnpm typecheck`, `pnpm test` (shared Vitest, web Vitest, mobile jest-expo); `pnpm --filter @hsp/web build` | All green; record counts per package | **Not passed (backlog)**: FAIL on P0/BUG-1 (Medium), ruled non-blocking by the Manager 2026-12-18, fix planned as B-035 (Phase 1, first batch, first developer task); see section 7 | Passed: `pnpm install --frozen-lockfile` (28 s), `pnpm format:check` (all files Prettier style), `pnpm lint` (0 findings), `pnpm typecheck` (exit 0), `pnpm --filter @hsp/web build` (31 s). **`pnpm test` failed in 3 of 3 runs** (07:09, 07:12, 07:17 IST): shared 364/364 every time, but web had 8, 10 and 3 failures and mobile 9 / 1 / 4 suite failures, each a 15 s (web) or 5 s (mobile) timeout or a "not found" caused by it, different tests each run. Alone, every package passes: web `vitest run --coverage` 145/145 (24 files, 37 s); mobile `jest --coverage` 126/126 (17 suites, 20 s on the second run; the first run alone failed 9 suites on a cold cache); shared 364/364 (32 files, 8 s). Counts when green: 364 + 145 + 126 = 635 tests. See P0/BUG-1. |
| PE-4 | **Playwright browser tests on a new database, backend as `hsp_app`** (B-009) | `tester` | `web/README.md` "Browser tests": a new, empty database (for example `hsp_p0_phase_end`), backend jar with `DB_USERNAME=hsp_app` (confirm in the start log or `select current_user`), production web build, `pnpm --filter @hsp/web e2e`. Run twice in a row | Both runs all green (F-024 reference: 72/72). Record counts, times, the database name | **PASS** | New database `hsp_p0_phase_end` (empty, first society "Green Meadows Society" by `pnpm setup:first-society`), backend jar of `437c253` with `DB_USERNAME=hsp_app` (`pg_stat_activity`: 10 pool connections as `hsp_app`; Flyway as owner `hsp`), production web build with `next start -p 3000`, `E2E_DATABASE=hsp_p0_phase_end`. Run 1 07:22 IST: **72 passed (8.0 min)**. Run 2 07:30 IST: **72 passed (6.0 min)**. No retry, no flaky, no failure. The `hsp` database was not used. Database dropped afterwards; backend and web stopped. |
| PE-5 | **Full security checklist over Phase 0** (ADR-011: per-feature security runs were light; the full checklist runs at phase end) | `security-tester` | `SECURITY_REPORT_TEMPLATE.md` checklist over the whole Phase 0 code on `housing_society_1` (auth, tenancy and RLS, people, structure, import/export, headers, secrets, dependencies `pnpm audit` and Maven), focused on interactions between features that no feature-level run covered | 0 Critical, 0 High. Medium and Low go to the backlog with a phase | **Not run: removed by the product owner (2026-12-18)** | Product owner 2026-12-18: "We don't have to do the security testing again, we can directly hand it over to the manager for signoff". Every Phase 0 feature already had its own security stage (F-001, F-002, F-003 slices A to C, F-024 rounds 1 and 2), each with 0 Critical and 0 High open at sign-off. The full cross-feature checklist was not run; accepted as a known gap of the Phase 0 sign-off. |
| PE-6 | **AC-1.6 = AC-8.9 timed README setup on a clean Windows computer** (F-003 Q17, answered 2026-12-18) | **Product owner** | See section 2 | Backend health `UP`, web app and Expo development server running, in under 30 minutes from the start of the timer | **Not run: removed by the product owner (2026-12-18)** | Product owner 2026-12-18, verbatim: "We. Can drop PE-6". The timed setup was **not run**; nothing was measured. F-001 AC-1.6 and F-002 AC-8.9 stay **not passed**. Moved by the Manager to the **Phase 1 phase-end checks** (backlog **B-036**), after the README fixes of B-034. Accepted gap of the Phase 0 sign-off (section 8) |
| PE-7 | Manager phase sign-off | Manager | Read PE-1 to PE-6 results; apply the blocking rule | No Critical or High item open | **SIGNED OFF** (Manager, 2026-12-18) | PE-1, PE-2, PE-4 PASS; PE-3 not passed, Medium, backlog B-035; PE-5 and PE-6 removed by the product owner (accepted gaps, PE-6 to B-036, Phase 1 phase-end checks). No Critical or High security finding and no Critical or Major defect open. See section 8 (earlier ruling "pending PE-6 only": section 7) |

Order: PE-1 (automatic) → PE-2, PE-3, PE-4 (tester, one session) → ~~PE-5~~ (removed by the product owner, 2026-12-18) → ~~PE-6~~ (removed by the product owner, 2026-12-18; moved to the Phase 1 phase-end checks, B-036) → PE-7.

**Not in Phase 0** (moved to the Phase 1 phase-end checks, product owner 2026-12-12, F-003 Q18): F-001 AC-7.3 and AC-7.5 phone part, DC-1 to DC-7 (B-007), the iPhone check (F-002 Q7). They stay "not passed" and are not checked here.

## 2. PE-6: how the product owner runs the timed setup (AC-1.6 = AC-8.9)
> **2026-12-18: PE-6 removed from Phase 0 by the product owner and not run.** This procedure and its grading are kept unchanged for the Phase 1 phase-end checks (backlog B-036).

1. **The computer:** Windows, has never had HSP, Docker, Java 21, Node 24 or pnpm installed (or they were removed first). Write down the Windows version.
2. **Before the timer (not timed, AC-1.6 says "with the prerequisites installed"):** install the tools in the README table "Prerequisites": Docker Desktop (running), Java 21, Node 24 LTS, pnpm 10, plus Git (needed to clone; see O-P0-2). Write down how long this took, as information only.
3. **Start the timer** and write down the start time. Then follow `README.md` from the top, using only what it says:
   clone the repository → `Copy-Item .env.example .env` → `pnpm install` → `pnpm infra:up` → backend (`cd backend`, `.\mvnw.cmd spring-boot:run`) → `pnpm setup:first-society` → web app → mobile development server.
4. **Stop the timer** when all three run: <http://localhost:8080/actuator/health> shows `"status":"UP"`, the web app opens in the browser, and the Expo development server shows its QR code / "Metro waiting". A phone is not needed (phone checks are Phase 1).
5. **Report to the Manager:** start time, end time, total minutes; any step where the README was wrong, unclear or missing something, and what you did instead; a screenshot of the health page and of the web home page if possible.

**How the Manager will grade PE-6 (set in advance; the product owner may change it):**
| Outcome | Severity | Effect |
|---|---|---|
| All three run in under 30 minutes following only the README | — | PASS |
| All three run, 30 minutes or more, or a README step had to be guessed | Medium | Phase 0 can close; README fix goes to the backlog with Phase 1, first batch |
| Backend, web or the Expo server cannot be started by following the README | High | Blocks the Phase 0 sign-off until the README or setup is fixed and the run repeated |

## 3. Observations made while planning (Manager, 2026-12-18)
| ID | Observation | Severity | Decision |
|---|---|---|---|
| O-P0-1 | `README.md` line 185 still says "The browser tests (Playwright) do not run in CI yet" and lists two CI jobs; since F-003 T-11 (B-009) there is a third job `e2e` | Minor (doc) | Backlog B-034 (Phase 1, first batch, with B-033); the product owner can ignore that sentence during PE-6 |
| O-P0-2 | The README "Prerequisites" table does not list Git, which is needed to clone the repository | Minor (doc) | Backlog B-034; PE-6 installs Git before the timer |

## 4. Results log
| Date | Check | Result | By |
|---|---|---|---|
| 2026-12-18 | E-1 to E-6 | All met | Manager |
| 2026-12-18 07:18 | PE-1 CI run 50200249760 on `437c253` | PASS (3 of 3 jobs green) | Tester |
| 2026-12-18 07:08 | PE-2 full backend suite, 10:23 min | PASS (336 unit + 539 integration, 0 fail, 3 skipped by design) | Tester |
| 2026-12-18 07:17 | PE-3 front-end checks | FAIL: `pnpm test` (all packages together) times out, 3 of 3 runs; each package alone green; P0/BUG-1 | Tester |
| 2026-12-18 07:30 | PE-4 Playwright twice as `hsp_app` | PASS (72/72 and 72/72) | Tester |
| 2026-12-18 | PE-5 | Not run: removed by the product owner (accepted gap) | Product owner |
| 2026-12-18 | PE-3 ruling | P0/BUG-1 Medium, non-blocking; PE-3 "Not passed (backlog)", fix B-035 (Phase 1, first batch) | Manager |
| 2026-12-18 | PE-7 | Ready, pending PE-6 only; Phase 0 not signed off | Manager |
| 2026-12-18 | PE-6 | Not run: removed by the product owner ("We. Can drop PE-6"); AC-1.6 = AC-8.9 not passed, moved to Phase 1 phase-end checks (B-036) | Product owner |
| 2026-12-18 | PE-7 | **Phase 0 SIGNED OFF** (section 8); accepted gaps PE-5 and PE-6; pull request `phase/P0-phase-end-checks` → `housing_society_1` opened | Manager |

## 5. Defects found by the phase-end run (Tester, 2026-12-18)
| ID | Severity | Summary |
|---|---|---|
| P0/BUG-1 | Medium (test reliability; makes PE-3 fail as written, not the product; the Manager decides) | `pnpm test` from the root fails on this computer in 3 of 3 runs |

### P0/BUG-1: `pnpm test` (root) times out under parallel load
- **Steps:** clean checkout of `437c253`, `pnpm install --frozen-lockfile`, then `pnpm test` (`pnpm -r --if-present test` runs shared, web and mobile in parallel). Computer: Windows 11, i5-1240P, 7.9 GB RAM (about 2.6 GB free), Docker Desktop with PostgreSQL, Mailpit and S3 containers running.
- **Expected:** all three packages green (CI job `frontend` of run 50200249760 is green with the same command on a CI runner).
- **Actual:** 07:09: web 8 failed / 137 passed, mobile failed. 07:12: web 10 failed (`LinkForms`, `ProfileScreen`, `PersonScreen`, `FlatFormScreen`, `FlatsListScreen`: "Test timed out in 15000ms" or "Unable to find ..."), mobile `StarterStatus` "Exceeded timeout of 5000 ms". 07:17: web 3 failed, mobile 4 suites failed (`PersonScreen.roles`, `InviteScreen`, `PeopleScreen`, `LoginScreen`). Different tests each run: a load-dependent flake, not one broken test.
- **Isolation:** web alone 145/145 green. Mobile alone: first run 9 suites failed (cold transform cache, 84 s), second run 126/126 green (20 s). Shared always green.
- **Cause (likely, not profiled):** the Vitest 15 s and Jest 5 s timeouts are too tight when two test runners with coverage share a small computer; product code is not involved.
- **Suggested fix (developer, test-only):** run the packages one after the other (`pnpm -r --workspace-concurrency=1 test`) or give the mobile tests a larger `testTimeout`. It matters because the README tells new developers to run `pnpm test`, and PE-6 may meet it.
- **Blocking:** not Critical or Major, so it does not block the sign-off by the rule. It is a defect because a test that fails once is one.

## 6. Observations (not defects)
- Playwright takes 6 to 8 minutes on this computer; `web/README.md` says "about 1.5 minutes". Documentation only.
- This computer's `.env` (git-ignored) still has `DB_USERNAME=hsp` from before F-024; the backend refuses to start with it (correct, clear message). For PE-4 I recreated the PostgreSQL container once with `DB_USERNAME=hsp_app DB_PASSWORD=hsp_app_local_only pnpm infra:up` (data kept) and ran `pnpm db:app-role`; the main checkout's `.env` is unchanged. The clean worktree had its own `.env` copy with the `.env.example` values. The shared container now has the role `hsp_app`.
- Code under test: `origin/housing_society_1` at `437c253`, worktree `D:\PROJECTS\HSP_pe` (outside the repository folder; remove with `git worktree remove`).

## 7. Manager ruling, PE-7 (2026-12-18)
**Code checked:** `origin/housing_society_1` = `437c253` (unchanged since the tester run; re-checked with `git fetch`). **CI spot-check by the Manager:** `gh run view 50200249760`: head `437c253`, conclusion success, jobs `backend`, `frontend`, `e2e` success.

| Check | Result | What is open, severity | Blocks? (ADR-008) | Decision |
|---|---|---|---|---|
| PE-1 CI on the merge commit | PASS | — | No | Accepted |
| PE-2 full backend suite (ADR-011) | PASS: 875 run, 0 failures, 0 errors, 3 skipped by design | — | No | Accepted. The first full run with F-024 merged is green |
| PE-3 front-end checks | Not passed (backlog) | P0/BUG-1, Medium (test reliability, no product code) | No: not Critical or Major | Backlog **B-035**: Phase 1, first batch, first developer task (with B-033 and B-034). Not fixed now because PE-6 does not run `pnpm test` (it is in the README "Checks" table, not in the setup path), CI job `frontend` is green with the same command, and each package is green alone (364 + 145 + 126 = 635 tests). A fix now needs a developer stage and a re-run for a non-blocking item |
| PE-4 Playwright twice as `hsp_app` | PASS: 72/72 twice | — | No | Accepted. Doc note (`web/README.md` says about 1.5 minutes; measured 6 to 8) added to B-034 |
| PE-5 full security checklist | Not run: removed by the product owner 2026-12-18 | Not checked | No (product owner decision) | **Accepted gap** of the Phase 0 sign-off. Basis: F-001, F-002 (3 rounds), F-003 (slices A to C) and F-024 (2 rounds) each had a security stage with 0 Critical and 0 High open at sign-off. Not covered: interactions between features that no feature-level run looked at. Open Medium and Low items stay in the backlog with their phases (B-004, B-011, B-013, B-014, B-026 to B-032) |
| PE-6 AC-1.6 = AC-8.9 timed setup | **Pending, not run** | Unknown until run; can be High (section 2 grading) | Yes, until it has run | Waits on the product owner |

**Why no sign-off now, and no conditional sign-off.** `docs/PROJECT_PLAN.md` section 3: "Phase 0 is Done when these have run and no Critical or High item is open", and it names AC-1.6 and AC-8.9. ADR-008 (consequences): "Phase 0 sign-off waits for the phase-end checks listed in PROJECT_PLAN.md §3". The grading set in advance (section 2) makes "cannot start by following the README" a High item that blocks. Signing off before PE-6 has run would break the plan's own rule, so PE-7 is **ready, pending PE-6 only**. When the product owner's result is graded PASS or Medium, the Manager signs off with no further test run.

**What the product owner must send back for PE-6** (section 2, step 5):
1. Windows version, and confirmation that the computer never had HSP, Docker, Java 21, Node 24 or pnpm (or that they were removed first).
2. Time spent installing the prerequisites before the timer (information only).
3. **Start time** (timer started, before `git clone`), **end time** (all three running) and the total in minutes.
4. Every README step that was wrong, unclear or missing, or that you had to **guess**, and what you did instead. If none: "no step guessed".
5. For each of the three: did it run? `http://localhost:8080/actuator/health` shows `"status":"UP"`; the web app opens in the browser; the Expo server shows its QR code or "Metro waiting". Screenshots of the health page and the web home page if possible.
6. Any error message you saw, copied as text.

**After PE-6.** PASS or Medium: the Manager sets PE-6 and PE-7, marks Phase 0 (M0) Done in `docs/PROJECT_PLAN.md`, adds any README finding to B-034, and opens the pull request `phase/P0-phase-end-checks` → `housing_society_1` (the product owner merges). High: a developer fixes the README or setup, and the product owner repeats PE-6.

**Local housekeeping for the product owner (not part of the sign-off).**
- The tester recreated the local container `hsp-postgres-1` once (data kept) and added the role `hsp_app` (`pnpm db:app-role`). The main checkout's `.env` (`D:\PROJECTS\HSP\.env`, git-ignored) still has `DB_USERNAME=hsp`, so the backend refuses to start. Copy the F-024 values from `.env.example`: `DB_USERNAME=hsp_app`, `DB_PASSWORD=hsp_app_local_only`, `DB_OWNER_USERNAME=hsp`, `DB_OWNER_PASSWORD=hsp_local_only`.
- The tester's worktree `D:\PROJECTS\HSP_pe` (detached at `437c253`) is no longer needed: `git worktree remove --force D:/PROJECTS/HSP_pe`.

## 8. Manager sign-off, PE-7 (2026-12-18)
**Code checked:** `origin/housing_society_1` = `437c253` (re-checked with `git fetch` at sign-off; unchanged since the tester run of PE-2 to PE-4 and CI run 50200249760).

**Product owner decision, PE-6 (2026-12-18, verbatim):** "We. Can drop PE-6". The timed README setup on a clean Windows computer (F-001 AC-1.6 = F-002 AC-8.9) was **not run**. It is removed from the Phase 0 phase-end checks, the same way PE-5 was. AC-1.6 and AC-8.9 stay **not passed**; nothing in this file or in the plan marks them passed.

**Where PE-6 goes (Manager decision):** the **Phase 1 phase-end checks** (`docs/PROJECT_PLAN.md` section 3), as backlog **B-036**, with the section 2 procedure and grading unchanged. It runs after B-034 (README fixes: Git in the prerequisites, CI text) and B-035 (`pnpm test` timeouts), both Phase 1 first batch, so the README that is timed is the corrected one. Reason for Phase 1 and not "Later": Phase 1 already has a product-owner device session at its end (phone checks), and the setup README grows with every phase; leaving it longer makes a 30-minute pass less likely to be measured at all.

| Check | Result | Open item, severity | Blocks? (ADR-008) |
|---|---|---|---|
| PE-1 CI on `437c253` | PASS (run 50200249760, 3 of 3 jobs) | — | No |
| PE-2 full backend suite | PASS (875 run, 0 failures, 0 errors, 3 skipped by design) | — | No |
| PE-3 front-end checks | Not passed (backlog) | P0/BUG-1 = B-035, Medium (test reliability) | No |
| PE-4 Playwright twice as `hsp_app` | PASS (72/72 twice, new database) | — | No |
| PE-5 full security checklist | Not run, removed by the product owner | Cross-feature security interactions not checked | No (product owner decision) |
| PE-6 timed README setup | Not run, removed by the product owner | AC-1.6 = AC-8.9 not passed; B-036, Phase 1 phase-end checks | No (product owner decision) |

**Blocking rule applied:** no Critical or High security finding and no Critical or Major defect is open in Phase 0 (entry condition E-6 re-confirmed: the open findings and defects are Medium or lower and dated in the backlog: B-004, B-011, B-013, B-014, B-017, B-020 to B-035; B-007 has priority High but is a set of planned device checks moved to Phase 1 by the product owner (F-003 Q18), not an open finding or defect; B-036 is the moved PE-6 check). **Phase 0 (M0 Foundation) is SIGNED OFF.**

**Accepted gaps of this sign-off (named, not passed):**
1. **PE-5:** the full cross-feature security checklist over Phase 0 has not run (product owner, 2026-12-18). Basis: each feature's own security stage closed with 0 Critical and 0 High.
2. **PE-6:** F-001 AC-1.6 = F-002 AC-8.9, the 30-minute README setup on a clean computer, has not run (product owner, 2026-12-18). Moved to the Phase 1 phase-end checks, B-036.
3. Unchanged from before: F-001 AC-7.3 and AC-7.5 phone part, DC-1 to DC-7, the iPhone check (Phase 1 phase-end checks, F-003 Q18).

**Pull request:** #18, `phase/P0-phase-end-checks` → `housing_society_1` (documentation only: this file, its HANDOFF, `docs/PROJECT_PLAN.md`). The product owner reviews and merges it; the Manager does not merge.
