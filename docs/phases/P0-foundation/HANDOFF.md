# Handoff log — Phase 0 (M0 Foundation) phase-end checks

---
## 2026-12-18 06:55 — manager → tester (and security-tester, product owner)
**Phase:** 0 Foundation (F-001, F-002, F-003, F-024)  **Stage result:** DONE (checks planned; Phase 0 NOT signed off)
**Plan status set to:** Phase 0 phase-end checks in progress (`docs/PROJECT_PLAN.md` section 3); all four features stay Done
**Branch:** `phase/P0-phase-end-checks` (from `origin/housing_society_1` at `437c253`)  **Last commit:** `P0: manager — plan the phase-end checks`  **Pushed:** yes

### What I did
- Checked the entry conditions: pull request #17 MERGED 2026-12-18T01:20:13Z (`437c253`); F-001, F-002, F-003, F-024 Done; B-012 done incl. the F-003/SEC-2 residual (`application.yml:55`, `SecurityStructureIT.java:237-245`); B-002 and B-023 done; 0 Critical, High or Major open.
- Wrote `docs/phases/P0-foundation/phase-end-checks.md`: entry conditions E-1 to E-6 (all met), checks PE-1 to PE-7 with owner, commands and pass rule, the product owner's step list for AC-1.6 = AC-8.9 and the grading set in advance.
- Added PE-5, the full security checklist over Phase 0: ADR-011 moves it to phase end; it was not named in the earlier handoff.
- Plan: Phase 0 phase-end text in section 3, M0 status, backlog B-034 (README CI text and missing Git prerequisite), one risk, a status log line.
- CI on the merge commit (run 50200249760) was still running at 06:51 IST: recorded as Pending.

### Self-verification
- Input items covered: 6 of 6 (PR #17 merged ✅, features Done ✅, B-012 ✅, tester run named ✅, product owner timed setup named ✅, full suite on merged code planned ✅). Results recorded: 0 of 6 checks, because none has run yet. Phase 0 sign-off: ❌ not done, waits for PE-1 to PE-6.

### Instructions for tester
1. Read: `CLAUDE.md` → `docs/phases/P0-foundation/phase-end-checks.md` → `docs/PROJECT_PLAN.md` section 3 "Phase-end checks" → `README.md` and `web/README.md` "Browser tests".
2. Do: PE-2, PE-3, PE-4 exactly as in the file, on a clean checkout of the latest `origin/housing_society_1` (record the commit; `437c253` or later). Run the full backend suite once; Playwright twice on a new database (never `hsp`) with the backend as `hsp_app`. Also report the CI result of the merge commit (PE-1) with its run id.
3. Write results with counts, times and run ids into section 1 and section 4 of `phase-end-checks.md` (status PASS or FAIL). Any defect: `P0/BUG-<n>` with severity and steps, in a new section 5 of that file. Commit on `phase/P0-phase-end-checks` (`git switch phase/P0-phase-end-checks`), message `P0: test — phase-end run`, push.
4. Watch out: do not commit to `housing_society_1`; the shared Docker database `hsp` must not be used by Playwright; `knownGap_` tests are expected to pass; if a test fails once and passes alone, it is still a defect (flake) with its cause; restore any signed-off screenshots a run rewrites.

### Open questions / blockers
- PE-6 waits on the product owner (timed setup on a clean Windows computer). Independent of the tester run.
- The product owner may change the PE-6 grading in section 2 of the checks file before running it.

## ▶ START NEXT AGENT
| | |
|---|---|
| **Next agent** | `tester` (Phase 0 phase-end run PE-1 to PE-4), then `security-tester` (PE-5), then `manager` (PE-7 sign-off). In parallel, **You, the product owner**: PE-6 |
| **Feature** | Phase 0 phase-end checks, folder `docs/phases/P0-foundation/` |
| **Branch** | `phase/P0-phase-end-checks` (base `housing_society_1` at `437c253`) |
| **Ready to start?** | ✅ Yes: PR #17 merged, all Phase 0 features Done, checklist `phase-end-checks.md` committed and pushed |
| **Command** | `/next-step P0` is not defined; start the tester with the prompt below |
| **Waiting on you** | PE-6: the timed README setup (AC-1.6 = AC-8.9) on a Windows computer that has never had HSP, Docker, Java 21, Node 24 or pnpm; steps and grading in `docs/phases/P0-foundation/phase-end-checks.md` section 2. Send the start and end time to the Manager |

**Copy-paste prompt:**
> Use the **tester** agent for the **Phase 0 phase-end checks** (`docs/phases/P0-foundation/`).
> 1. Read first: `CLAUDE.md` → `docs/phases/P0-foundation/phase-end-checks.md` → `docs/PROJECT_PLAN.md` section 3 "Phase-end checks" → `README.md` and `web/README.md` "Browser tests" → the latest note in `docs/phases/P0-foundation/HANDOFF.md` (manager → tester, 2026-12-18).
> 2. Work on branch `phase/P0-phase-end-checks` (`git fetch origin`, `git switch phase/P0-phase-end-checks`). Run the tests on a clean checkout of the latest `origin/housing_society_1` (for example a `git worktree`). Never commit to `housing_society_1`.
> 3. Check before starting: `phase-end-checks.md` exists and PR #17 is merged (`437c253` in `origin/housing_society_1`). If not, stop and report BLOCKED.
> 4. Your task: run PE-2 (full backend suite `.\mvnw.cmd -B verify`, once), PE-3 (`pnpm format:check`, `lint`, `typecheck`, `test`, web build) and PE-4 (Playwright twice on a new database, backend as `hsp_app`), and report PE-1 (CI run on the merge commit) → record counts, times, run ids and PASS or FAIL in `phase-end-checks.md` sections 1 and 4, defects as `P0/BUG-<n>` in a new section 5; commit `P0: test — phase-end run` and push.
> 5. Focus on: the first full-suite run on `housing_society_1` with F-024 merged (ADR-011); the backend must run as `hsp_app` for Playwright. Watch out: never use the `hsp` database for Playwright; a test that fails once is a defect even if it passes alone; `knownGap_` tests are expected to pass.
> 6. Finish with `plan-check`, `handoff` (append to `docs/phases/P0-foundation/HANDOFF.md`, next agent `security-tester` for PE-5) and your own ▶ START NEXT AGENT block.
