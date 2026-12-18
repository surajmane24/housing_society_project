# Phase 0 (M0 Foundation): phase-end checks
**Owner:** Manager · **Rules:** ADR-008 (phase delivery, blocking rule), ADR-011 (full suite and full security checklist at phase end) · **Plan:** `docs/PROJECT_PLAN.md` section 3, "Phase-end checks"
**Planned:** 2026-12-18 (Manager, status mode) · **Code under test:** `housing_society_1` at merge commit `437c253` (pull request #17, F-024) or later; record the exact commit you ran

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
| PE-1 | CI on the merge commit | Manager | GitHub Actions run on `437c253` (push to `housing_society_1`): jobs backend, frontend, e2e | All three jobs green | **Pending** (run 50200249760: frontend job green; backend and e2e still running at 06:56 IST) | |
| PE-2 | **Full backend suite**, once on the merged code (ADR-011) | `tester` | New worktree or clean checkout of `origin/housing_society_1`; `cd backend`; `.\mvnw.cmd -B verify` (Testcontainers, PostgreSQL 16.16). Record unit and integration counts, time, IST clock | 0 failures, 0 errors. A failure is re-run alone once; if it passes alone, report it as a flake with its cause (it is still a defect). `knownGap_` tests pass as documented (they describe backlogged gaps) | **Pending** | |
| PE-3 | **Front-end tests and static checks** | `tester` | From the root: `pnpm install --frozen-lockfile`, `pnpm format:check`, `pnpm lint`, `pnpm typecheck`, `pnpm test` (shared Vitest, web Vitest, mobile jest-expo); `pnpm --filter @hsp/web build` | All green; record counts per package | **Pending** | |
| PE-4 | **Playwright browser tests on a new database, backend as `hsp_app`** (B-009) | `tester` | `web/README.md` "Browser tests": a new, empty database (for example `hsp_p0_phase_end`), backend jar with `DB_USERNAME=hsp_app` (confirm in the start log or `select current_user`), production web build, `pnpm --filter @hsp/web e2e`. Run twice in a row | Both runs all green (F-024 reference: 72/72). Record counts, times, the database name | **Pending** | |
| PE-5 | **Full security checklist over Phase 0** (ADR-011: per-feature security runs were light; the full checklist runs at phase end) | `security-tester` | `SECURITY_REPORT_TEMPLATE.md` checklist over the whole Phase 0 code on `housing_society_1` (auth, tenancy and RLS, people, structure, import/export, headers, secrets, dependencies `pnpm audit` and Maven), focused on interactions between features that no feature-level run covered | 0 Critical, 0 High. Medium and Low go to the backlog with a phase | **Pending** | |
| PE-6 | **AC-1.6 = AC-8.9 timed README setup on a clean Windows computer** (F-003 Q17, answered 2026-12-18) | **Product owner** | See section 2 | Backend health `UP`, web app and Expo development server running, in under 30 minutes from the start of the timer | **Pending** | |
| PE-7 | Manager phase sign-off | Manager | Read PE-1 to PE-6 results; apply the blocking rule | No Critical or High item open | **Pending** (after PE-1 to PE-6) | |

Order: PE-1 (automatic) → PE-2, PE-3, PE-4 (tester, one session) → PE-5 (security tester; may start when PE-2 is green) → PE-6 (product owner, any time, independent of the others) → PE-7.

**Not in Phase 0** (moved to the Phase 1 phase-end checks, product owner 2026-12-12, F-003 Q18): F-001 AC-7.3 and AC-7.5 phone part, DC-1 to DC-7 (B-007), the iPhone check (F-002 Q7). They stay "not passed" and are not checked here.

## 2. PE-6: how the product owner runs the timed setup (AC-1.6 = AC-8.9)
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
