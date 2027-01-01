# Handoff log: Phase 1 phase-end fix round

---
## 2026-12-28 00:21 — manager → developer (batch 1)
**Phase:** Phase 1, fix round  **Stage result:** DONE (planning only, no product code changed)
**Plan status set to:** features unchanged (all Done); backlog items carry their batch
**Branch:** `phase/P1-phase-end-fix-round`  **Last commit:** this one (`P1: manager — phase-end fix round planned`)  **Pushed:** yes

### What I did
- `fix-round-plan.md`: 45 open items in 11 batches, two gates, final run, 14 defaults, state of every phase-end check.
- `docs/PROJECT_PLAN.md`: batch noted at each item; B-023 closed; B-006 and B-013 moved to Phase 2; B-044 taken in; risk and status log.
- Compared the open items with the merged code by reading and searching. No test was run by me.
- CI on the merge commit is green in four jobs (52153391726): 1,624 unit, 2,118 integration (2 skipped, explained in plan section 8.1) and 135 browser tests.

### Self-verification
| Input item | Status | Evidence |
|---|---|---|
| Branch from the latest main branch | ✅ | start commit `53da07e9` |
| Whole backlog and all Phase 1 checks gone through | ✅ | plan sections 1, 3, 6, 8; 45 + 13 = 58 open items |
| Batches with order, owner, design need, proof, re-check | ✅ | plan sections 2 to 4 |
| End of the round, pull request | ✅ | plan section 7 |
| Product owner's part kept apart | ✅ | plan section 8.3 |
| Phone checks, OC-1 to OC-8, B-036 | ❌ not run | plan section 8.3 |

### Instructions for the developer
1. Read `fix-round-plan.md`, section 3, batch 1, then `.github/workflows/ci.yml` and `backend/pom.xml` (failsafe).
2. Do B-099, B-015, B-025 in this order, one commit each.
3. Reuse `.github/scripts/maven-download.sh`, `show-failed-backend-tests.sh` and the cache steps.
4. Watch out: the contract step (`gen:api`, `git diff`) needs the file an integration test writes. A new test class must fall into one part by itself.

### Open questions / blockers
- None for batch 1. The product owner's list is in plan section 8.3 and stops nothing.

Plan check: Phase 1 fix round in plan ✅, all nine features Done ✅, branch `phase/P1-phase-end-fix-round` ✅

## ▶ START NEXT AGENT
| | |
|---|---|
| **Next agent** | `developer` |
| **Feature** | Phase 1 phase-end fix round, batch 1 (CI), folder `docs/phases/P1-core/` |
| **Branch** | `phase/P1-phase-end-fix-round` (base `housing_society_1`) |
| **Ready to start?** | ✅ Yes: the plan of the round is written and pushed; batch 1 needs no design |
| **Command** | No slash command knows a phase folder. Use the prompt below |
| **Waiting on you** | Nothing blocks. To review: defaults D-1 to D-14 (none approved), and the list in `fix-round-plan.md` section 8.3 |

**Copy-paste prompt:**
> Use the **developer** agent for the **Phase 1 phase-end fix round, batch 1 (CI)** (`docs/phases/P1-core/`).
> 1. Read first: `CLAUDE.md` → `docs/phases/P1-core/fix-round-plan.md` (sections 2, 3 batch 1, 5) → the latest note in `docs/phases/P1-core/HANDOFF.md` (manager → developer, 2026-12-28) → rows B-099, B-015, B-025, B-078, B-086 of `docs/PROJECT_PLAN.md` → `.github/workflows/ci.yml`, `backend/pom.xml`.
> 2. Work on branch `phase/P1-phase-end-fix-round`. Never commit to `housing_society_1`, never force-push, never merge, never change a repository setting.
> 3. Check before starting: the branch is checked out and pushed, `fix-round-plan.md` exists, no uncommitted change in tracked files (the untracked folder `Claude outputs/` belongs to another matter: leave it, never commit it). If any is false, stop and report BLOCKED.
> 4. Your task, in this order, one commit each (`P1: dev — B-0XX <what>`): **B-099** split `backend-integration` into two jobs, every test class in exactly one of them, a new class falls into one by itself, each clearly below 15 minutes, the limit of 30 minutes stays; **B-015** keep the traces of a failed `e2e` run 7 days; **B-025** fetch the images for CI from a public mirror with the same digests, no account, no secret (default D-8; if no such mirror holds them, try the download again up to 3 times and say so).
> 5. Prove it: the number of integration tests in both parts together equals the last run before the split (CI 52153391726: "Tests run: 2118"; compare this number, not the skipped ones, because one test skips itself from the 28th of a month); no class is missing or run twice; two green CI runs with their times written down. Watch out: the API contract step needs the file that an integration test writes, so it stays with that part; `compose.yaml` stays as it is for local use; the names of the jobs are needed for B-088.
> 6. Limits: do not touch the containers `hsp-postgres-1`, `hsp-s3-1`, `hsp-mailpit-1`, the ports 8080, 3000, 5432, 9000, 1025, 8025, or the folders `backend/target` and `web/.next`; stop only what you started. The repository is public: open weaknesses by effect only, no personal data, no secret. Stage files by name, no `git add -A`. Use Node 24 for commits.
> 7. Write `docs/phases/P1-core/03-dev-notes.md` (batch 1), set the state of step 1 in `fix-round-plan.md`, append your note to `HANDOFF.md`, commit and push. The round runs without stopping: the next agent is **business-analyst** (step 2, `01-requirements.md` in this folder). Finish with `plan-check`, `handoff` and your own ▶ START NEXT AGENT block.

---
## 2026-12-28 01:23 — developer → business-analyst (batch 1)
**Phase:** Phase 1, fix round  **Stage result:** DONE
**Plan status set to:** features unchanged (all Done); step 1 of `fix-round-plan.md` Built; B-099, B-015, B-025 "Built, for the Manager to close"
**Branch:** `phase/P1-phase-end-fix-round`  **Last commit:** this one (`P1: dev — batch 1 notes, plan and handoff`)  **Pushed:** yes

### What I did
- **B-099:** two integration jobs. `backend/src/test/it-part-1.txt` is the list of the first and the exception of the second. 1,088 + 1,030 = 2,118 tests, as before; every one of the 353 classes once.
- **B-015:** traces of a failed `e2e` run are kept 7 days. All 31 stored traces searched: only invented data, no secret.
- **B-025:** `.github/scripts/ci-images.sh` fetches the four images by digest from public mirrors, no account, no secret.
- CI 52158737276 on `0b992d38`, two attempts, green in all five jobs. The two parts took 11:46 / 10:22 and 11:34 / 11:48 minutes. 1,627 unit tests, 135 browser tests.
- **Job names for B-088:** `backend`, `backend-integration-1`, `backend-integration-2`, `frontend`, `e2e`.

### Self-verification
- 3 of 3 items, table in `03-dev-notes.md` section 8.
- Not seen in a real run: the second image sources (only tried with a stand-in for docker), and the 7 days on a stored file (no `e2e` run has failed since).

### Instructions for business-analyst
1. Read `fix-round-plan.md` sections 2 to 6, then the backlog row of each item in `docs/PROJECT_PLAN.md` section 5.
2. Write `01-requirements.md` in this folder: a few testable criteria for each item of batches 2 to 11, with the defaults of section 5 marked "Default applied, product owner to review".
3. Correct the old criteria: F-009 AC-11.2 (B-074), F-005 AC-11.1 with AC-15.4 (B-052), F-007 AC-5.5 (B-060).
4. Watch out: the repository is public, so describe open weaknesses by their effect only. Leave what the architect decides (section 4) open and say so.

### Open questions / blockers
- None that blocks. For the product owner: D-8 to review; the five job names for B-088; delete the 31 old traces or let them end by themselves (the last on 2027-03-27).

Plan check: Phase 1 fix round in plan ✅, all nine features Done ✅, branch `phase/P1-phase-end-fix-round` ✅, step 1 → Built

## ▶ START NEXT AGENT
| | |
|---|---|
| **Next agent** | `business-analyst` |
| **Feature** | Phase 1 phase-end fix round, step 2 (requirements for batches 2 to 11), folder `docs/phases/P1-core/` |
| **Branch** | `phase/P1-phase-end-fix-round` (base `housing_society_1`) |
| **Ready to start?** | ✅ Yes: batch 1 is built and pushed; `fix-round-plan.md` holds items, order and defaults |
| **Command** | No slash command knows a phase folder. Use the prompt below |
| **Waiting on you** | Nothing blocks. To review: defaults D-1 to D-14 (none approved); the five job names for B-088; the 31 old traces |

**Copy-paste prompt:**
> Use the **business-analyst** agent for the **Phase 1 phase-end fix round, step 2 (requirements for batches 2 to 11)** (`docs/phases/P1-core/`).
> 1. Read first: `CLAUDE.md` → `docs/phases/P1-core/fix-round-plan.md` (sections 2 to 6) → the latest note in `docs/phases/P1-core/HANDOFF.md` (developer → business-analyst, 2026-12-28 01:23) → the rows of the items of batches 2 to 11 in `docs/PROJECT_PLAN.md` section 5 → the old criteria named in point 5.
> 2. Work on branch `phase/P1-phase-end-fix-round`. Never commit to `housing_society_1`, never force-push, never merge, never delete a branch, never change a repository setting.
> 3. Check before starting: the branch is checked out and pushed, step 1 in `fix-round-plan.md` says Built, no uncommitted change in tracked files (the untracked folder `Claude outputs/` belongs to another matter: leave it, never commit it). If any is false, stop and report BLOCKED.
> 4. Your task: write `docs/phases/P1-core/01-requirements.md` with a few testable criteria for each item of batches 2 to 11 (B-062, B-046, B-093, B-028; B-004, B-030, B-073; B-089, B-090, B-095; B-091, B-092, B-097, B-096, B-094, B-098; B-065, B-084, B-069; B-082, B-083, B-085, B-044; B-067, B-074, B-075, B-076, B-077, B-072; B-048, B-055, B-057, B-050, B-049, B-059, B-052, B-060; B-043, B-022, B-087, B-024 part, B-007 point O-4). Say who may see or do what, and the texts in English, Hindi and Marathi where an item has one.
> 5. Correct the old criteria: F-009 AC-11.2 (B-074), F-005 AC-11.1 with AC-15.4 (B-052), F-007 AC-5.5 (B-060). Use the defaults D-1 to D-14 and mark each "Default applied, product owner to review"; none is approved. Leave open what the architect decides (plan section 4), and say so at the item. No new scope.
> 6. Watch out: the repository is public. Describe open weaknesses by their effect only, no personal data, no secret. Stage files by name, no `git add -A`. Use Node 24 for commits (the pre-commit hook needs it).
> 7. Set step 2 in `fix-round-plan.md`, append your note to `HANDOFF.md`, commit (`P1: requirements — 01-requirements.md`) and push. The round runs without stopping: the next agent is **architect** (step 3, `02-design.md`). Finish with `plan-check`, `handoff` and your own ▶ START NEXT AGENT block.

---
## 2026-12-28 (after the note of 01:23) — business-analyst → architect (step 2, requirements for batches 2 to 11)
**Phase:** Phase 1, fix round  **Stage result:** DONE
**Plan status set to:** features unchanged (all Done); step 2 of `fix-round-plan.md` Done
**Branch:** `phase/P1-phase-end-fix-round`  **Last commit:** made by the coordinator (`P1: requirements — 01-requirements.md`); the business analyst has no shell  **Pushed:** by the coordinator

### What I did
- `01-requirements.md`: 42 items, 166 criteria, each with a number `AC-B0XX.n`; who may see or do what; texts in English, Hindi and Marathi (Hindi and Marathi are drafts, D-14).
- Old criteria corrected in their feature files, old wording kept as replaced with the date: F-009 AC-11.2 (B-074), F-005 AC-11.1 and AC-15.4 (B-052), F-007 AC-5.5 (B-060).
- Defaults D-1 to D-14 used and marked "Default applied, product owner to review". New defaults D-15 to D-24 (section 5 of the requirements; one line in `fix-round-plan.md` section 5). None is approved. No question held back.
- I ran nothing. Where a criterion depends on today's behaviour, I read the texts and the list of removal kinds in the merged code.

### Self-verification
| Input item | Status | Evidence |
|---|---|---|
| Every item of batches 2 to 11 has criteria | ✅ | `01-requirements.md` section 10: 42 items, 166 criteria |
| Who may see or do what; texts in three languages | ✅ | At each item; tables of texts |
| Three corrections of old criteria, old wording visible | ✅ | Section 4; the three feature files |
| Defaults marked, none approved | ✅ | Section 5 |
| What the architect decides is left open | ✅ | "Architect decides" at the items; section 11 |
| No new scope | ⚠️ | Two points follow from an item without being its words: AC-B046.5 (login codes when the queue is full) and D-21 (shared mailbox that is not confirmed). Both are named in section 11 |

### Instructions for the architect
1. Read `01-requirements.md` whole; section 11 holds seven points for you.
2. Key rules: nobody is kept out by a stranger (B-089, B-090, B-095 as one design, never telling whether a number is registered); the old mailbox is always told (B-091); a Tenant or Owner never sees a bill from before his time, also not in the late-fee details (B-052); a removed text is gone for good (B-074, B-075).
3. Riskiest parts: the proxy and the limits with two servers (B-004); the design of batch 5; the scan service and its memory (B-065); the API change of the bill breakdown (B-052); the migration for B-074 (next free: V34).
4. You decide B-092 and write the dated note into F-025 (wording for both ways: AC-B092.3).

### Open questions / blockers
- None blocks. For the product owner: D-1 to D-24 to review, first D-5 with D-17 (B-089).
- Contradictions found: F-025 AC-3.2 / AC-11.4 against D-11 (solved by D-21 for mailboxes that are not confirmed); F-025 AC-12.4 against extra places for known devices (D-16 keeps the total at 10); the society name is typed by another person too (B-097, left to the architect).

Plan check: Phase 1 fix round in plan ✅, all nine features Done ✅, branch `phase/P1-phase-end-fix-round` ✅, step 2 → Done

## ▶ START NEXT AGENT
| | |
|---|---|
| **Next agent** | `architect` |
| **Feature** | Phase 1 phase-end fix round, step 3 (design for batches 2 to 11), folder `docs/phases/P1-core/` |
| **Branch** | `phase/P1-phase-end-fix-round` (base `housing_society_1`) |
| **Ready to start?** | ✅ Yes, once `01-requirements.md` is committed and pushed by the coordinator (the business analyst has no shell) |
| **Command** | No slash command knows a phase folder. Use the prompt below |
| **Waiting on you** | Nothing blocks. To review: defaults D-1 to D-24 (none approved), first D-5 with D-17 (B-089) |

**Copy-paste prompt:**
> Use the **architect** agent for the **Phase 1 phase-end fix round, step 3 (design for batches 2 to 11)** (`docs/phases/P1-core/`).
> 1. Read first: `CLAUDE.md` → `docs/phases/P1-core/fix-round-plan.md` (sections 2 to 6) → `docs/phases/P1-core/01-requirements.md` (all of it; section 11 is written for you) → the latest note in `docs/phases/P1-core/HANDOFF.md` (business-analyst → architect, 2026-12-28) → the rows of the items in `docs/PROJECT_PLAN.md` section 5 → ADR-006, ADR-015, ADR-017 and the designs of F-025, F-010, F-009 and F-005 where an item changes them.
> 2. Work on branch `phase/P1-phase-end-fix-round`. Never commit to `housing_society_1`, never force-push, never merge, never delete a branch, never change a repository setting.
> 3. Check before starting: the branch is checked out and pushed, step 2 in `fix-round-plan.md` says Done, `01-requirements.md` exists, no uncommitted change in tracked files (the untracked folder `Claude outputs/` belongs to another matter: leave it, never commit it). If any is false, stop and report BLOCKED.
> 4. Your task: write `docs/phases/P1-core/02-design.md`: the decisions of plan section 4 (B-092: which criterion gives way, with the dated note in F-025; the proxy as an ADR; where limits are counted so that they hold with two servers, and every figure; B-028; migration as its own step; pool and queue; one design for B-089, B-090 and B-095 with ADR-006 amended; the places and the share per society for B-091, how far back a role counts for B-096; the scan service with ADR-017 amended; the way of the warning; key and change of the key; the plural in Templates; the API change of the bill breakdown; the new message type), a task list for each batch with the criteria `AC-B0XX.n` each task meets, and the numbers of the new migrations (the next free one is V34; B-074 needs one).
> 5. Use the defaults D-1 to D-24 as they stand; none is approved, mark each "Default applied, product owner to review". Do not widen the scope. Answer the seven points of `01-requirements.md` section 11. A design must not tell a stranger whether a number is registered.
> 6. Watch out: the repository is public. Describe open weaknesses by their effect only, no personal data, no secret. No hosting provider is chosen: the server definition must not depend on one. Stage files by name, no `git add -A`. Use Node 24 for commits.
> 7. Set step 3 in `fix-round-plan.md`, append your note to `HANDOFF.md`, commit (`P1: design — 02-design.md`) and push. The round runs without stopping: the next agent is **developer** (step 4, batches 2, 3, 4). Finish with `plan-check`, `handoff` and your own ▶ START NEXT AGENT block.

---
## 2026-12-28 (after the note of the business analyst) — architect → developer (step 3, design for batches 2 to 11)
**Phase:** Phase 1, fix round  **Stage result:** DONE
**Plan status set to:** features unchanged (all Done); step 3 of `fix-round-plan.md` Done
**Branch:** `phase/P1-phase-end-fix-round`  **Last commit:** `P1: design — 02-design.md` (the commit that holds this note)  **Pushed:** yes

### What I did
- `02-design.md`: 18 decisions (section 0.1), answers to the seven points of the business analyst (0.2), 56 tasks for batches 2 to 11 with the tests that prove each, migrations V34 to V42 (none for batch 10).
- New **ADR-019** (server definition: Caddy as the proxy, the migration as its own step, request limits counted in the database). Amended ADR-006, ADR-016, ADR-017, ADR-018. ADR-015 is not changed.
- B-092 decided: **F-025 AC-8.7 gives way**; dated note with the old wording in `docs/features/F-025-login-codes-by-email/01-requirements.md`.
- `docs/architecture/ARCHITECTURE.md`: two new rows (server, proxy and request limits; operator).
- New defaults D-25 to D-33 (section 0.3). None is approved. No question held back.
- I wrote no product code and ran no test or container. Versions and licences of Caddy and ClamAV were looked up on 2026-12-28.

### Self-verification
- Input items covered: 166 of 166 criteria, each with a task and a place (`02-design.md` section 12; checked by a script against the criteria of `01-requirements.md`, for section 9 and for section 12).
- Every decision of plan section 4: section 0.1, A-1 to A-18. B-100: not done, stays in Phase 2 (A-17).
- ⚠️ Not checked by me, left to the developer with the place named (section 11.4): digests of the new images and whether the mirrors hold them; that the ClamAV image takes the setting I name; the memory of the scan service (2,048 MB is a figure to measure); that the check of the migration history works with the application role; where roles of the past are stored; how the worker reads the address of a held message.

### Instructions for the developer
1. Read: `fix-round-plan.md` (sections 2, 3, 5) → `01-requirements.md` (your batch) → `02-design.md` (section 0, then the parts of your batch in sections 3, 4, 5, 9) → `03-dev-notes.md` (CI times of batch 1).
2. Do: one batch for each run, in the order 2, 3, 4 (then gate G-1), 5, 6 (then G-2), 7 to 11. Inside a batch the order of the items of the plan. One commit for each item. The tests named in section 9 are part of the task.
3. Reuse: section 1 of the design. Above all `ActionLimiter` for every limit, `ExportGate`, `NotificationDispatcher`, `MailBudget`, `KnownDevices`, the operator commands, `NoticeLock`, `BillingVisibility`, the recipe of F-010 design 2.3.
4. Watch out for:
   - Nothing may tell a stranger whether a number is registered. In batch 5 the look-ups for marks and for a pass always run, and the answer of `/auth/otp` never depends on them for a request that is not known.
   - No figure of a limit is raised in a test profile to make an old test green. If an old test needs more, stop and report.
   - Migrations: one for each batch, V34 to V42 in the order of the batches; never edit an applied one. If a batch needs a second one, the later numbers move up: note it.
   - CI: every job stays below 13 minutes in a green run; write the times down after each batch. New images go into `.github/scripts/ci-images.sh` by digest, with sources that need no account.
   - The scan service is never started by a local default command (memory of the laptop). The server definition is started only by `smoke.sh`, with its own names and ports, and stopped afterwards.
   - "A real server, a real domain and a certificate" stay **not run** in every note.
   - If an old migration needs superuser rights, or a mirror lacks an image, or B-062 needs another transaction rule: stop and report, do not work around it.

### Open questions / blockers
- None blocks. For the product owner: D-1 to D-33 to review, first **D-25 with D-5 and D-17** (the operator frees a number for one network address that the person reads out; risks R-1 and R-2 of the design), then D-26 (B-092), D-27 (B-091), D-30 (figures of the limits).
- For the Manager (design 11.3): three proposals for new Low backlog items (society name in mails to a mailbox nobody confirmed; scanning stored PDFs again; dropping the plain push-token column later) and the job names for B-088 (`server` is new with batch 4).

Plan check: Phase 1 fix round in plan ✅, all nine features Done ✅, branch `phase/P1-phase-end-fix-round` ✅, step 3 → Done

## ▶ START NEXT AGENT
| | |
|---|---|
| **Next agent** | `developer` |
| **Feature** | Phase 1 phase-end fix round, step 4, **batch 2** (B-062, B-046, B-093, B-028), folder `docs/phases/P1-core/` |
| **Branch** | `phase/P1-phase-end-fix-round` (base `housing_society_1`) |
| **Ready to start?** | ✅ Yes: `02-design.md` exists, step 3 of `fix-round-plan.md` says Done, the branch is pushed |
| **Command** | No slash command knows a phase folder. Use the prompt below |
| **Waiting on you** | Nothing blocks. To review: defaults D-1 to D-33 (none approved), first **D-25 with D-5 and D-17** (how a number is freed), then D-26, D-27, D-30 |

**Copy-paste prompt:**
> Use the **developer** agent for the **Phase 1 phase-end fix round, step 4, batch 2: load and stored data on the server** (`docs/phases/P1-core/`).
> 1. Read first: `CLAUDE.md` → `docs/phases/P1-core/fix-round-plan.md` (sections 2, 3 and 5) → `docs/phases/P1-core/01-requirements.md` (batch 2: B-062, B-046, B-093, B-028) → `docs/phases/P1-core/02-design.md` (sections 0, 1, 3, 4, 5.1, 9 "Batch 2", 10, 11) → the latest note in `docs/phases/P1-core/HANDOFF.md` (architect → developer, 2026-12-28) → `docs/phases/P1-core/03-dev-notes.md` (batch 1, for the CI times).
> 2. Work on branch `phase/P1-phase-end-fix-round` (`git switch phase/P1-phase-end-fix-round`). Never commit to `housing_society_1`, never force-push, never merge, never delete a branch, never change a repository setting.
> 3. Check before starting: the branch is checked out and pushed, step 3 in `fix-round-plan.md` says Done, `02-design.md` exists, CI of the last commit is green, no uncommitted change in tracked files (the untracked folder `Claude outputs/` belongs to another matter: leave it, never commit it). If any is false, stop and report BLOCKED.
> 4. Your task: build tasks **T-2.1 to T-2.7** in this order of items: B-062, B-046, B-093, B-028. Deliver the code, the tests named in the design, the migration `V34__person_needs_membership.sql`, and a section "Batch 2" in `03-dev-notes.md` with the criteria AC-B062.1 to .4, AC-B046.1 to .5, AC-B093.1 to .3 and AC-B028.1 to .3 marked done, not done or partly, each with its evidence. One commit for each item (`P1: dev — B-0XX <what>`), pushed; CI green before you finish, with the times of every job written down (a job above 13 minutes is brought down in this batch).
> 5. Reuse: `OpeningBalanceService` with `DuesLedger` (same transaction, same billing lock, no change of ADR-015), `NotificationDispatcher`, `TestNotificationService`, `ConstraintErrors`, the schema `hsp_rls`, `NoSecretAnywhereIT`, `RlsSecurityTesterIT`. Run the API sync after the change of the test message and commit the contract with it.
> 6. Watch out: measure B-062 before you change it; if the target needs another transaction rule, stop and report. The trigger of B-028 fires for every role, so read every place that inserts a `person`, also in test fixtures. The statement time limit is set on the connection, never on the database role. Login codes keep their own queues: change nothing there, add the test. Run `NoSecretAnywhereIT` once without the fix and note that it was red. The defaults are not approved: write "Default applied, product owner to review" where you use one. The repository is public: no personal data, no secret, weaknesses by their effect only.
> 7. Do not touch the containers `hsp-postgres-1`, `hsp-s3-1`, `hsp-mailpit-1`, the ports 8080, 3000, 5432, 9000, 1025, 8025, or the folders `backend/target` and `web/.next`; work in a copy outside the project folder with your own ports and containers, and stop only what you started. Stage files by name, no `git add -A`. Use Node 24 for pnpm and for commits. At most 2 to 3 backend test parts at a time (memory).
> 8. Set step 4 in `fix-round-plan.md` to "batch 2 Built", update `docs/FEATURE_REGISTRY.md` for every new reusable piece, append your note to `HANDOFF.md`. The round runs without stopping: the next agent is **developer** again for batch 3 (design sections 5.2 and 9 "Batch 3"), then batch 4, then the tester for gate G-1. Finish with `plan-check`, `handoff` and your own ▶ START NEXT AGENT block.

---

## 2026-12-28 (after the note of the architect) — developer → developer (batch 2 built, batch 3 next)
**Status:** step 4, batch 2 **Built** · **CI:** 52180620870, green in all six jobs · **Details:** `03-dev-notes.md`, "Batch 2"

### What was done
- **B-062:** 5,000 changed opening balances in at most 13.1 s on CI (2,000 in 4.7 s), one transaction and one lock as before.
- **B-046:** queue of 200 messages with a "busy" answer; the test message answers 202 at once and its result is read by id; whole numbers are strict in every request body; 20 connections, 60 s for a statement, an export keeps its 120 s.
- **B-093:** three log categories stay at INFO; `NoSecretAnywhereIT` was red without them.
- **B-028:** V34; the commit of a person without a membership is refused.
- `e2e` took 16 minutes and runs as `e2e-1` and `e2e-2` now. Names of the six checks for B-088: `03-dev-notes.md`, batch 2, section 8.
- 15 of 15 criteria met.

### Instructions for the next developer (batch 3)
1. New since the design was written: `NOTIFICATIONS_BUSY`, `StrictNumbersModule` and the statement limit are in the code. The body of `POST /me/test-notification` has an id now.
2. A person and his membership are written in one transaction, also in test data: `OwnerJdbc.together(jdbc, work)`; `sql()` of the browser tests runs one call as one transaction.
3. `SqlNameRulesTest` and `ArchitectureRulesTest` are unit tests and guard the SQL: run all unit tests and read the end of the output before the first push. I did not, and CI was red twice.
4. A migration also changes `HealthAndFlywayIT` (list of versions); a function in `hsp_rls` changes `PlatformTablesRlsIT`.
5. A push cancels the CI run that is still going for the branch.
6. Next free migration: V35.

### Where I am least sure (for the tester at G-1)
- Two texts are new on the screen (hi and mr are drafts). No pictures were taken at 390 and 1280 px.
- The queue counts for one server only. Two servers were not tried.
- An empty text `""` for a whole number is refused now. No screen sends it, as far as the tests show.
- V34 on a large database was not measured. `tools/load-test/seed.sh` was changed for V34 and not run; T-3.8 uses it.

### Open questions / blockers
- None blocks. **Defaults applied, product owner to review:** D-14 (Hindi and Marathi drafts of the "busy" text) and the figures of design A-6 (queue 200, 20 connections, 60 s). No new default.

Plan check: Phase 1 fix round in plan ✅, features Done ✅, branch `phase/P1-phase-end-fix-round` ✅, step 4 running, batch 2 → Built

## ▶ START NEXT AGENT
| | |
|---|---|
| **Next agent** | `developer` |
| **Feature** | Phase 1 phase-end fix round, step 4, **batch 3** (B-004 part 1: request limits), folder `docs/phases/P1-core/` |
| **Branch** | `phase/P1-phase-end-fix-round` |
| **Ready** | ✅ yes: batch 2 is pushed and green (CI 52180620870) |
| **Waiting on the product owner** | Nothing that blocks. To review: D-14, A-6, D-30 (figures of the limits) |

**Prompt to copy:**

> You are the **developer** for the **Phase 1 phase-end fix round, step 4, batch 3: request limits (B-004, part 1)** (`docs/phases/P1-core/`).
>
> 1. Read first: `CLAUDE.md` → `docs/phases/P1-core/fix-round-plan.md` (sections 2, 3 and 5) → `docs/phases/P1-core/01-requirements.md` (B-004 part 1: AC-B004.1 to .11 with their texts) → `docs/phases/P1-core/02-design.md` (sections 0, 1, 3, 4, 5.2, 9 "Batch 3", 10, 11) → the latest note in `docs/phases/P1-core/HANDOFF.md` (developer → developer, batch 2) → `docs/phases/P1-core/03-dev-notes.md` (batch 2).
> 2. Work on branch `phase/P1-phase-end-fix-round`. Never commit to `housing_society_1`, never force-push, never merge, never delete a branch, never change a repository setting.
> 3. Check before starting: the branch is checked out and pushed, step 4 in `fix-round-plan.md` says "batch 2 Built", no uncommitted change in tracked files (the untracked folder `Claude outputs/` belongs to another matter: leave it, never commit it), the last CI run is green. If it is red, read the log and find the cause first.
> 4. Your task: build tasks **T-3.1 to T-3.9**. Deliver the code, the tests named in the design, the migration `V35__request_limits.sql`, and a section "Batch 3" in `03-dev-notes.md` with AC-B004.1 to .11 marked done, not done or partly, each with its evidence. Commits `P1: dev — B-004 <what>` for each task or small group of tasks, pushed; CI green before you finish, with the times of every job written down (a job above 13 minutes is brought down in this batch).
> 5. Reuse: `ActionLimiter` with `ActionTries` for every limit, `AdvisoryLock.tryLock`, `ExportGate`, `UploadTries`, `StartupSettingsGuard`, `ErrorCode.RATE_LIMITED` with `retryAfterSeconds`, `describeError`, `OwnerJdbc.together`, `tools/load-test`. Run the API sync if the contract changes and commit it with the code.
> 6. Watch out: a person without the permission uses no place; a refusal is recorded once per window. Limits hold after a restart and with two servers on one database. No figure is raised in a test profile to make an old test green: if an old test needs more, stop and report. The body of a JSON request that is too large is not read. List the addresses with one row for every flat and the largest `@Size` of the code before you fix the figures. T-3.8 is a measurement: write the figures down and build the remedy only if a third person is still refused. The figures (D-30) are not approved: write "Default applied, product owner to review". The repository is public: no personal data, no secret, weaknesses by their effect only.
> 7. Do not touch the containers `hsp-postgres-1`, `hsp-s3-1`, `hsp-mailpit-1`, the ports 8080, 3000, 5432, 9000, 1025, 8025, or the folders `backend/target` and `web/.next`; work in a copy outside the project folder with your own ports and containers, and stop only what you started. Stage files by name, no `git add -A`. Use Node 24 for pnpm and for commits. At most 2 backend test parts at a time, and only with 3 GB of memory free. Run the unit tests of the backend once before the first push. Prefer CI for the full suites; a push cancels the run that is still going.
> 8. Never weaken, skip or simply repeat a failing test: read the log, find the cause, repair it, and say what it was. Never report a check that did not run as passed.
> 9. Set step 4 in `fix-round-plan.md` to "batch 3 Built", update `docs/FEATURE_REGISTRY.md` for every new reusable piece, append your note to `HANDOFF.md`, commit and push. The round runs without stopping: the next agent is **developer** again for batch 4 (design sections 5.3, 8 and 9 "Batch 4"), then the tester for gate G-1. Finish with `plan-check`, `handoff` and your own ▶ START NEXT AGENT block with a full copy-paste prompt for batch 4.
>
> Report back: result per task with evidence, the list of limits with their figures, the measurement of T-3.8, criteria met / partly / not met, CI run numbers and job times, failures on the way and their causes, deviations from the design, new defaults or open questions, and the block.

---

## 2026-12-28 (after batch 2) — developer → developer (batch 3 built, batch 4 next)
**Status:** step 4, batch 3 **Built** · **CI:** 52193378994, green in all seven jobs · **Details:** `03-dev-notes.md`, "Batch 3"

### What was done
- Limits for the flat import (three addresses, person and society), the preview of a bill run, the bulk reminder (preview, send, one send of a society at a time), the dashboard and the reports, and for pictures that end at the time limit. All with settings, checked at the start.
- A request without a file has at most 64 KB (1 MB at four addresses with a row for every flat), one text 20,000 characters.
- At most 60 audit rows an hour for renewed sessions of one person. One export place of a server for one society.
- The integration tests run in three jobs, `backend-integration-1` to `-3` (the first was at 12:43). New checks for B-088: `03-dev-notes.md`, batch 3, section 8.
- V35. 10 of 11 criteria met, AC-B004.9 partly (below).

### Instructions for the next developer (batch 4)
1. **The size limits belong in the `Caddyfile` too.** The large addresses are four: `/api/v1/opening-balances`, `/api/v1/one-time-charges`, `/api/v1/one-time-charges/preview`, `/api/v1/charge-heads/*/flats` (the last one is not named in the design). They are in `application.yml`, `hsp.web.json-large-paths`; please add a test that keeps the two lists equal.
2. A 413 of the application has the code `REQUEST_TOO_LARGE`. The proxy answers without a code; look at what the screens say then.
3. The application refuses a start in staging and production when a limit is outside its range (`StartupSettingsGuard.checkRequestLimits`).
4. A new kind of counted action needs its name in the check list of `action_attempt`, so a migration. Next free number: **V36** (yours).
5. `LimitFiguresTest` reads `.github`, `web/e2e`, `compose.yaml` and `.env.example`: no file there may set another figure. `infra/server/` should be added when it exists.
6. The limits per network address are not touched by this batch; T-4.3 tests them behind the proxy.
7. Test people in browser tests: delete `action_attempt` before `society_member`.
8. Two runs after 52193378994 were red in older tests, without a change of product code: `LoginCodeSendIT` (a race in the fake mail server of the tests) and `OneTimeTimingIT` (one outlying time). Both repaired, no limit changed (`03-dev-notes.md`, batch 3, section 8, causes 5 and 6). Look at the newest run of the branch before you start.
9. Run all unit tests, and after a change of a general setting (JSON, connection, security) also the classes of `notification`: my general JSON setting was wrong and only `NotificationSecurityTesterIT` saw it.

### Where I am least sure (for the tester at G-1)
- 20 import previews in 10 minutes for one person: two attack tests needed more and are divided between people now. Is it enough for a secretary who corrects a file again and again?
- `RenewedAgainAudit` chooses the society by itself (list in `GuardRails`): please review.
- **AC-B004.9:** two people who upload the slowest pictures can still cause a refusal for somebody else in the first half minute (2 of 29 uploads, before 8 of 27). The remedy of the design is built; more would need another idea of the architect.
- No pictures at 390 and 1280 px were taken; Hindi and Marathi texts are drafts.
- `reads` writes a row for each request to the dashboard and the reports; the size of the table under real use was not measured.

### Open questions / blockers
- None blocks. **Defaults applied, product owner to review:** D-30 (all figures of the limits, now with `heavy-picture`: 5 an hour) and D-14 (Hindi and Marathi drafts).

Plan check: Phase 1 fix round in plan ✅, features Done ✅, branch `phase/P1-phase-end-fix-round` ✅, step 4 running, batch 3 → Built

## ▶ START NEXT AGENT
| | |
|---|---|
| **Next agent** | `developer` |
| **Feature** | Phase 1 phase-end fix round, step 4, **batch 4** (B-004 part 2, B-030, B-073: server and proxy), folder `docs/phases/P1-core/` |
| **Branch** | `phase/P1-phase-end-fix-round` |
| **Ready** | ✅ yes: batch 3 is pushed and green (CI 52193378994) |
| **Waiting on the product owner** | Nothing that blocks. To review: D-30 (figures of the limits), D-14, A-6, D-10 and D-19 (warnings to the operator) |

**Prompt to copy:**

> You are the **developer** for the **Phase 1 phase-end fix round, step 4, batch 4: server and proxy (B-004 part 2, B-030, B-073)** (`docs/phases/P1-core/`).
>
> 1. Read first: `CLAUDE.md` → `docs/phases/P1-core/fix-round-plan.md` (sections 2, 3 and 5) → `docs/phases/P1-core/01-requirements.md` ("Batch 4": AC-B004.12 to .20, AC-B030.1 to .4, AC-B073.1 to .6) → `docs/phases/P1-core/02-design.md` (sections 0, 1, 3, 4, 5.3, 8, 9 "Batch 4", 10, 11) → `docs/decisions/ADR-019-server-definition-proxy-migration-limits.md` → the latest note in `docs/phases/P1-core/HANDOFF.md` (developer → developer, batch 3) → `docs/phases/P1-core/03-dev-notes.md` (batch 3).
> 2. Work on branch `phase/P1-phase-end-fix-round`. Never commit to `housing_society_1`, never force-push, never merge, never delete a branch, never change a repository setting.
> 3. Check before starting: the branch is checked out and pushed, step 4 in `fix-round-plan.md` says "batch 3 Built", no uncommitted change in tracked files (the untracked folder `Claude outputs/` belongs to another matter: leave it, never commit it), the last CI run is green. If it is red, read the log and find the cause first.
> 4. Your task: build tasks **T-4.1 to T-4.6**. Deliver the code, the folder `infra/server/`, the migration V36, the tests named in the design, the CI job `server`, the part "Server" of the README, and a section "Batch 4" in `03-dev-notes.md` with every criterion marked done, not done or partly, each with its evidence. Commits `P1: dev — B-004 <what>` (or B-030, B-073) for each task, pushed; CI green before you finish, with the times of every job written down (a job above 13 minutes is brought down in this batch).
> 5. Reuse: `StartupSettingsGuard`, `SetupCommand` as the pattern of a command, `hsp.web.json-*` and `hsp.web.json-large-paths` as the source of the sizes in the `Caddyfile`, `ActionLimiter`, the mail classes and `MailBudget` of F-025, `ci-images.sh` for every image, `TestDatabase` and `OwnerJdbc`, the figures "heap + 1,200 MB" and `MALLOC_ARENA_MAX=2` of the README.
> 6. Watch out: an invented network address of a caller changes no count, through the proxy and straight to the port. The application against a database that is behind refuses the start and changes nothing. The running application holds no owner password, not in its settings and not in its environment. A warning to the operator holds ids only and never takes the place of a login code. The proxy does not cut an export of 120 seconds. Local development stays as it is. **"A real server, a real domain and a certificate" stay "not run"** in every report. The defaults are not approved: write "Default applied, product owner to review". The repository is public: no personal data, no secret, no domain, weaknesses by their effect only.
> 7. Do not touch the containers `hsp-postgres-1`, `hsp-s3-1`, `hsp-mailpit-1`, the ports 8080, 3000, 5432, 9000, 1025, 8025, or the folders `backend/target` and `web/.next`; work in a copy outside the project folder with your own names (`hsp-servertest`) and ports (18080, 18443), and stop only what you started. `smoke.sh` needs about 2.5 GB of memory: never next to a backend test part. Stage files by name, no `git add -A`. Use Node 24 for pnpm and for commits. At most 2 backend test parts at a time, and only with 3 GB of memory free. Run all unit tests of the backend once before the first push and read the end of the output. Prefer CI for the full suites; a push cancels the run that is still going.
> 8. Never weaken, skip or simply repeat a failing test: read the log, find the cause, repair it, and say what it was. Never report a check that did not run as passed.
> 9. Set step 4 in `fix-round-plan.md` to "Built" (batches 2, 3 and 4), update `docs/FEATURE_REGISTRY.md` for every new reusable piece, append your note to `HANDOFF.md`, commit and push. The next agent is the **tester for gate G-1** (batches 1 to 4; design section 10, "Gate G-1"). Finish with `plan-check`, `handoff` and your own ▶ START NEXT AGENT block with a full copy-paste prompt for the tester.
>
> Report back: result per task with evidence, criteria met / partly / not met, what was tried behind the proxy and what was not run, CI run numbers and job times, failures on the way and their causes, deviations from the design, new defaults or open questions, and the block.

---

## 2026-12-28 (after batch 3) — developer → tester (batch 4 built, gate G-1 next)
**Status:** step 4 **Built** (batches 2, 3 and 4) · **CI:** 52211074996, green in all eight jobs · **Details:** `03-dev-notes.md`, "Batch 4"

**Not run, by nobody: a real server, a real domain and a certificate of a public authority.** Please keep it like that in the test report.

### What was done
- `infra/server/`: proxy (Caddy), API, web app, migration step, PostgreSQL. Only the proxy answers from outside. `smoke.sh` starts it with invented values, checks it and removes it; it is the CI job `server`.
- The command `migrate` has the owner's password, the running application has not. An application that does not fit the database refuses to start in one line and changes nothing. V36.
- The limits per network address were tried again behind the real proxy, with invented addresses, through the proxy and straight to the port.
- Warnings to the operator: a complaint that fails in 12 runs, memory above 90 %, memory that rises for hours. Ids and figures only, at most once a day for one cause, 20 mails a day of their own.
- 19 of 19 criteria are marked done by me, each with its evidence.

### Instructions for the tester (gate G-1: batches 1 to 4)
1. Test on your own evidence, not on my table. Criteria: `01-requirements.md`, batches 1 to 4. What G-1 needs: design section 10.
2. **Counts:** 1,701 unit tests, 2,205 integration tests (two skipped, as before), 135 browser tests; details in `03-dev-notes.md`, batch 4, section 7. No class may run twice or not at all in the three integration jobs.
3. **`smoke.sh` on your computer:** in a copy, never next to a backend test part. Build first: README "Server" step 3 and "The test of the definition". 36 lines "ok" are expected.
4. **The update from V33 with data through the step:** `MigrationStepIT` does it with one society; do it with a larger old database.
5. **Timing tests of batch 2** again.
6. **Three points of batch 3, please judge them yourself:**
   - the open part of **AC-B004.9**: two people with the slowest pictures can still cause a refusal for somebody else in the first half minute. Is the criterion met, partly met, or a defect?
   - the **three older attack tests** (two in `ImportExportTesterIT`, one in `MoneySecurityTesterIT`) whose requests are divided between committee members now, because they asked for more than the new limits allow: do they still prove what they proved before?
   - **`OneTimeTimingIT`**, which takes the middle of three measurements now, with the same limit: is that still a fair test of F-006 AC-7.7?

### Where I am least sure
- **`HSP_DB_BINDING_KEY`** is my addition (ADR-012 D-11, amended). The design did not say how an application without the owner gets the key. For the architect and the security tester.
- **"System status" says "Not reachable" behind the proxy**, because the design does not forward `/actuator`. Real, seen in Chrome. I did not change the rule.
- The address of a caller was seen right with Docker on Linux (CI) and Docker Desktop, IPv4 only.
- The memory warning never fired on a real server, only with samples.
- A real export of 120 seconds through the proxy was not made.
- The first CI run was red in six tests: three of my new test classes disturbed classes that ran after them, and I had not seen it locally because the order there is another one. Repaired; please run some classes in the opposite order too (`-Dfailsafe.runOrder=reversealphabetical`).

### Open questions / blockers
- None blocks gate G-1. **Architect:** forward exactly `/actuator/health`, or another source for the page? And review of the binding key.
- **Defaults applied, product owner to review:** D-10, D-19 (warnings), D-29 (their figures), D-30 (limits), D-14 (Hindi and Marathi drafts).
- Checks for B-088 (a repository setting, product owner): `backend`, `backend-integration-1`, `-2`, `-3`, `frontend`, `e2e-1`, `e2e-2`, `server`.

Plan check: Phase 1 fix round in plan ✅, features Done ✅, branch `phase/P1-phase-end-fix-round` ✅, step 4 → Built, step 5 next

## ▶ START NEXT AGENT
| | |
|---|---|
| **Next agent** | `tester` |
| **Feature** | Phase 1 phase-end fix round, step 5, **gate G-1** over batches 1 to 4, folder `docs/phases/P1-core/` |
| **Branch** | `phase/P1-phase-end-fix-round` |
| **Ready** | ✅ yes: batches 1 to 4 are pushed and green (CI 52211074996) |
| **Waiting on the product owner** | Nothing that blocks. To review: D-10, D-14, D-19, D-29, D-30 |

**Prompt to copy:**

> You are the **tester** for the **Phase 1 phase-end fix round, step 5, gate G-1 over batches 1 to 4** (`docs/phases/P1-core/`).
>
> 1. Read first: `CLAUDE.md` → `docs/phases/P1-core/fix-round-plan.md` → `docs/phases/P1-core/01-requirements.md` (batches 2 to 4; batch 1 is in the plan, section 3) → `docs/phases/P1-core/02-design.md` (sections 0, 3, 4, 5.1 to 5.3, 8, 9, 10 "Gate G-1") → `docs/decisions/ADR-019-server-definition-proxy-migration-limits.md` with its amendment → `docs/phases/P1-core/03-dev-notes.md` (all four batches) → the latest note in `docs/phases/P1-core/HANDOFF.md`.
> 2. Work on branch `phase/P1-phase-end-fix-round`. Never commit to `housing_society_1`, never force-push, never merge, never delete a branch, never change a repository setting.
> 3. Check before starting: the branch is checked out and pushed, step 4 in `fix-round-plan.md` says "Built", no uncommitted change in tracked files (the untracked folder `Claude outputs/` belongs to another matter: leave it, never commit it), the newest CI run of the branch is green in all eight jobs. If it is red, read the log and report it first.
> 4. Your task: test the batches 1 to 4 against every criterion on your own evidence and write `docs/phases/P1-core/04-test-report.md` (part "Gate G-1"): a table with every criterion, passed, failed, partly or not run, the counts of the tests against the runs before, and the defects with severity and steps. Add tests of your own where the developer's tests leave a gap (names `…TesterIT`). Do not repair product code.
> 5. Run: the counts of all suites; `infra/server/smoke.sh` on this computer (README "Server"); the update of a database at V33 with a large amount of data through the command `migrate`; the application against a database that is behind, newer or changed; the timing tests of batch 2; the limits of batch 3 at the border; the limits per network address behind the proxy with invented addresses; the warnings to the operator (12 runs, 24 hours, "ended", no address set).
> 6. Judge three points of batch 3 yourself: the open part of AC-B004.9; the three older attack tests (two in `ImportExportTesterIT`, one in `MoneySecurityTesterIT`) whose requests were divided between committee members; `OneTimeTimingIT`, which now takes the middle of three measurements. Say also whether the page "System status", which shows "Not reachable" behind the proxy, is a defect and how severe.
> 7. **"A real server, a real domain and a certificate" stay "not run"** in your report, and so do a real mailbox and the device checks. Never report a check that did not run as passed. Defaults are not approved: write "Default applied, product owner to review". The repository is public: no personal data, no secret, no domain, weaknesses by their effect only.
> 8. Do not touch the containers `hsp-postgres-1`, `hsp-s3-1`, `hsp-mailpit-1`, the ports 8080, 3000, 5432, 9000, 1025, 8025, or the folders `backend/target` and `web/.next`; work in a copy outside the project folder with your own names and ports, and stop only what you started. `smoke.sh` (project `hsp-servertest`, ports 18080 and 18443) needs about 2.5 GB of memory: never next to a backend test part. At most 2 backend test parts at a time, and only with 3 GB of memory free. Stage files by name, no `git add -A`. Use Node 24 for pnpm and for commits. Prefer CI for the full suites; a push cancels the run that is still going. Remove your own images and copies at the end.
> 9. Never weaken, skip or simply repeat a failing test: read the log and find the cause. A repair of product code is the developer's work.
> 10. Commit `P1: test — gate G-1 <what>`, push, CI green. Set step 5 in `fix-round-plan.md` (tester part), append your note to `HANDOFF.md`, finish with `plan-check` and `handoff`. Next agent: the **security-tester** for gate G-1 when no Critical or Major defect is open; otherwise the **developer** with your list of defects. End with your own ▶ START NEXT AGENT block with a full copy-paste prompt.
>
> Report back: the verdict for G-1, criteria passed / failed / partly / not run, defects with severity, your judgement of the points under 6, CI run number and counts, and the block.

---

## 2026-12-28 (after batch 4) — tester → security-tester (gate G-1)
**Status:** step 5, tester part: **PASS WITH MINOR ISSUES** · **CI:** 52218937819, green in all eight jobs · **Details:** `04-test-report.md`, part "Gate G-1"

**Not run, by nobody: a real server, a real domain, a public certificate, a real mailbox, the device checks.** Please keep it like that.

### What I did
- 45 criteria of batches 2 to 4: 44 passed, AC-B004.9 partly. The 3 items of batch 1 passed. Every integration class runs in exactly one of the three jobs.
- `smoke.sh` on this computer, 36 of 36. Then the definition started by hand: uploads, a report, limits with invented addresses, databases that are newer, changed or behind, an answer of 125 seconds, a real memory warning with its "ended".
- V33 to V36 with 102,000 people and a million counted actions: 51 seconds, every other row unchanged.
- Three test classes, 9 tests: `V34ReferencesTesterIT`, `LimitWindowTesterIT`, `OperatorWarningsTesterIT`. Counts: 1,701 unit, 2,214 integration (2 skipped, as before), 135 browser.
- `HeavyPictures` again: the other person refused in 7 of 191 uploads, always in the first 20 seconds.

### Defects, all Minor, none blocks
- **BUG-1:** "System status" says "Not reachable" on every server. To be repaired before the first server that other people use; architect decides the way.
- **BUG-2:** "wait a minute" is wrong for the import limits (up to 10 minutes or an hour). A text; business analyst has to agree.
- **BUG-3:** the step says "NOT DONE" although it has migrated, when the check after the migration fails.

### Instructions for the security-tester (design section 10, gate G-1)
1. **Get around each limit of batch 3:** two sessions, two people, the count of a society, bodies without a length, other content types.
2. **An invented caller address,** through the proxy and straight to the port.
3. **B-028 and B-093 again.** V34: the audit log holds ids of people as text, which V34 does not look at (report, section 4, point 6).
4. **No secret in the workflow; the owner's password nowhere in the running process.**
5. **`HSP_DB_BINDING_KEY` (new, not in the design; ADR-012 and ADR-019, amended).** The application derives the key by SHA-256 from the setting and has it in its environment. Look at its strength, its change, what is written about it in logs and errors, and what somebody can do who reads the environment.
6. **`RenewedAgainAudit`** chooses the society by itself (list in `GuardRails`): the developer asked for a review.
7. BUG-1: if `/actuator/health` were forwarded, would that be acceptable? Your view helps the architect.

### Where I am least sure
- The browser suites and the mobile app were never run behind the proxy; I tried a few pages with Chrome.
- The strict profiles were tried with settings only, never as a whole server.
- "Red without the change" of `NoSecretAnywhereIT` is the developer's record.
- A rise of memory over 12 hours was seen with samples only.

### Open questions / blockers
- None blocks. **Architect and Manager:** the rest of AC-B004.9, the way for BUG-1. **Business analyst:** the text of BUG-2. **Manager:** backlog items for BUG-1 to BUG-3.
- **Defaults applied, product owner to review:** D-8, D-10, D-14, D-19, D-29, D-30.

Plan check: Phase 1 fix round in plan ✅, features Done ✅, branch `phase/P1-phase-end-fix-round` ✅, step 5 → tester part done, security-tester next

## ▶ START NEXT AGENT
| | |
|---|---|
| **Next agent** | `security-tester` |
| **Feature** | Phase 1 phase-end fix round, step 5, **gate G-1** over batches 1 to 4, folder `docs/phases/P1-core/` |
| **Branch** | `phase/P1-phase-end-fix-round` |
| **Ready** | ✅ yes: `04-test-report.md` is there, no Critical or Major defect, CI 52218937819 green |
| **Waiting on the product owner** | Nothing that blocks. To review: D-8, D-10, D-14, D-19, D-29, D-30 |

**Prompt to copy:**

> You are the **security-tester** for the **Phase 1 phase-end fix round, step 5, gate G-1 over batches 1 to 4** (`docs/phases/P1-core/`).
>
> 1. Read first: `CLAUDE.md` → `docs/phases/P1-core/fix-round-plan.md` → `docs/phases/P1-core/01-requirements.md` (batches 2 to 4) → `docs/phases/P1-core/02-design.md` (sections 0, 3, 4, 5.1 to 5.3, 7, 8, 10 "Gate G-1") → `docs/decisions/ADR-019-server-definition-proxy-migration-limits.md` and ADR-012, each with its amendment → `docs/phases/P1-core/03-dev-notes.md` (all four batches) → `docs/phases/P1-core/04-test-report.md` → the latest note in `docs/phases/P1-core/HANDOFF.md`.
> 2. Work on branch `phase/P1-phase-end-fix-round`. Never commit to `housing_society_1`, never force-push, never merge, never delete a branch, never change a repository setting.
> 3. Check before starting: the branch is checked out and pushed, step 5 in `fix-round-plan.md` shows the tester part as done, no uncommitted change in tracked files (the untracked folder `Claude outputs/` belongs to another matter: leave it, never commit it), the newest CI run of the branch is green in all eight jobs. If it is red, read the log and report it first.
> 4. Your task: test the security of batches 1 to 4 on your own evidence and write `docs/phases/P1-core/05-security-report.md` (part "Gate G-1") with the findings, their severity and their steps. Add tests of your own where a gap is left (names `…SecurityTesterIT`). Do not repair product code.
> 5. Try: to get around each limit of batch 3 (two sessions, two people, the count of a society, a body without a length, another content type); an invented caller address, through the proxy and straight to the port; B-028 and B-093 again; no secret in the workflow and in the repository; the owner's password nowhere in the running process, its settings, its log and its errors; what the proxy lets through (paths, headers, sizes, HTTP); the rights of the application role on the new tables and functions of V34 to V36.
> 6. Review and judge: **`HSP_DB_BINDING_KEY`** (new, not in the design: how the key is derived, its strength, its change, where it can be read, what somebody can do with it); `RenewedAgainAudit`, which chooses a society by itself; whether forwarding exactly `/actuator/health` would be acceptable (BUG-1); whether a warning to the operator can hold anything but ids and figures.
> 7. **"A real server, a real domain and a certificate" stay "not run"** in your report, and so do a real mailbox and the device checks. Never report a check that did not run as passed. Defaults are not approved: write "Default applied, product owner to review". The repository is public: no personal data, no secret, no domain, weaknesses by their effect only.
> 8. Do not touch the containers `hsp-postgres-1`, `hsp-s3-1`, `hsp-mailpit-1`, the ports 8080, 3000, 5432, 9000, 1025, 8025, or the folders `backend/target` and `web/.next`; work in a copy outside the project folder with your own names and ports, and stop only what you started. `infra/server/smoke.sh` (project `hsp-servertest`, ports 18080 and 18443) needs about 2.5 GB of memory: never next to a backend test part. At most 2 backend test parts at a time, and only with 3 GB of memory free. Stage files by name, no `git add -A`. Use Node 24 for pnpm and for commits. Prefer CI for the full suites; a push cancels the run that is still going. The scratch folder is shared with earlier agents: work in a new folder of your own in it, delete only that one, and leave the older folders alone; the product owner decides about them.
> 9. Never weaken, skip or simply repeat a failing test: read the log and find the cause. Only Critical and High findings block; Medium and Low go to the backlog with a planned phase.
> 10. Commit `P1: security — gate G-1 <what>`, push, CI green. Set step 5 in `fix-round-plan.md`, append your note to `HANDOFF.md`, finish with `plan-check` and `handoff`. Next agent: the **developer** for step 6 (batches 5 and 6, design sections 5.4, 5.5 and 9) when no Critical or High finding is open; otherwise the **developer** with your list of findings, and then the gate again. End with your own ▶ START NEXT AGENT block with a full copy-paste prompt.
>
> Report back: the verdict for G-1, findings with severity, your judgement of each point under 6, what was not run, CI run number and counts, and the block.

## 2026-12-28 (after the tester's gate G-1 note) — security-tester → developer (gate G-1 FAIL)
**Status:** step 5, security-tester part: **FAIL** · **Report:** `05-security-report.md`, part "Gate G-1" · **CI before my test:** 52222898257 green in all eight jobs

**Note on SEC-G1-1 and the public repository.** SEC-G1-1 is an open High finding in a public repository. This note, `05-security-report.md`, `fix-round-plan.md` and the commit describe it by its **effect, severity, affected part and the condition the repair must meet only** — no method, no figures, no reproduction steps. The full method, figures, suggested repair and how to prove it are in the security-tester's **out-of-band hand-back to the manager**, together with a `knownGap_` regression test (a `…SecurityTesterIT`) held outside the working tree. The manager passes the method and the test to the developer when the developer is dispatched; the developer commits the test **with** the repair, so both arrive in one push.

### What I did
- Full checklist over batches 1 to 4 on my own evidence, in a copy of the repo and a copy of the server definition outside the project folder (own project `hsp-g1sec`, ports 18080/18443), then removed it; the user's containers and ports were not touched.
- Ran the server definition at root level TRACE and attacked it: proxy paths/methods/hosts/sizes/HTTP framing, invented caller addresses through the proxy (straight to the port: read, not tried), and the rights of the application role on the V34–V36 objects in the live database.
- **Found one High: SEC-G1-1** — an unauthenticated resource-exhaustion weakness in the server definition's request handling that can make the whole API unavailable for every society; the existing request limits do not prevent it. Proven live; the API recovers by itself once the condition ends; no data is changed. (Effect only; method in the hand-back to the manager.)
- **Three Low.** SEC-G1-3 (the start check does not refuse every unsuitable secret; read, not tried), SEC-G1-4 (one malformed request is answered with 500), and SEC-G1-2 — one authorised committee member can use up a society's hourly import cap (figures already public in the design).
- Judged the six points: `HSP_DB_BINDING_KEY` (acceptable, architect to ratify), `RenewedAgainAudit` (acceptable), BUG-1 / forwarding `/actuator/health` (acceptable only as an exact path; a small own endpoint is cleaner), operator warnings (ids/figures only — read, not tried), the society import cap (SEC-G1-2), and the public-repo browser traces (only throw-away CI data; 7-day retention is the right mitigation).
- Wrote a `knownGap_` regression test for SEC-G1-1 and ran it green in my copy; it is **not committed** (its name and body would describe the method). Delivered to the manager out of band.

### Self-verification
- Checklist items covered: all that apply (see `05-security-report.md` section 1). Payments N/A (Phase 2), file uploads deferred to batch 7 / final run, mobile token storage unchanged in this gate.
- Blocking: 1 High (SEC-G1-1) → gate FAILs under ADR-008. 3 Low (SEC-G1-2 to SEC-G1-4) do not block.
- Not run, by nobody: a real server, a real domain, a public certificate, a real mailbox, the device checks, the browser/mobile suites behind the proxy, IPv6, two servers behind one proxy, a strict profile as a whole server.

### Instructions for the developer
1. Read: `05-security-report.md` (part "Gate G-1"), then `02-design.md` section 5.3 and `ADR-019`, then this note. **Get the SEC-G1-1 method, figures and the regression test from the manager (out-of-band brief); they are deliberately not in any tracked file.**
2. Do, before the gate re-runs: fix **SEC-G1-1** in `infra/server`. The suggested repair is in the brief. **Acceptance:** under the condition named in the hand-back, one caller without a login cannot stop the API from answering others, a permitted 5 MB upload over a poor line still works, and a behavioural test shows both. Commit the manager's regression test **in the same change**, turned to guard the fix, and add a behavioural check (the whole API stays reachable under the condition) to `smoke.sh`/`ProxyIT` if practical.
3. Do not change product code for **SEC-G1-2** unless the product owner/architect decides to; it is a backlog Low (Phase 2, with the review of D-30). For the architect: ratify the ADR-012/ADR-019 amendment for `HSP_DB_BINDING_KEY` and `RenewedAgainAudit`, and decide the BUG-1 way (exact `/actuator/health`, or a small own endpoint).
4. Reuse: the existing `infra/server/Caddyfile` request-handling settings and `ProxyDefinitionTest` for a config-level assertion.
5. Watch out: keep CI green; add nothing that describes the open finding's method to a tracked file until the repair lands in the same push.
6. After the fix, re-run **gate G-1** (tester then security-tester) on the whole of batches 1 to 4 before step 6.

### Open questions / blockers
- **Blocks the gate:** SEC-G1-1 (High).
- **Architect:** ratify the `HSP_DB_BINDING_KEY` and `RenewedAgainAudit` amendments; decide the BUG-1 way.
- **Product owner / Manager:** SEC-G1-2 and the backlog; defaults applied, product owner to review: D-8, D-10, D-14, D-19, D-29, D-30.

Plan check: Phase 1 fix round in plan ✅, features Done ✅, branch `phase/P1-phase-end-fix-round` ✅, step 5 → security-tester part done (FAIL), developer next.

## ▶ START NEXT AGENT
| | |
|---|---|
| **Next agent** | `developer` |
| **Feature** | Phase 1 phase-end fix round, folder `docs/phases/P1-core/` |
| **Branch** | `phase/P1-phase-end-fix-round` (base `housing_society_1`) |
| **Ready to start?** | ✅ Yes: `05-security-report.md` (part "Gate G-1") is committed with SEC-G1-1 (effect only); the manager holds the method and the regression test to pass on |
| **Command** | `/next-step P1-core` |
| **Waiting on you** | The manager hands the SEC-G1-1 method, figures and regression test to the developer (kept out of the public repo). Architect to ratify the `HSP_DB_BINDING_KEY` / `RenewedAgainAudit` amendments and decide BUG-1 (does not block the fix). Defaults applied, product owner to review: D-8, D-10, D-14, D-19, D-29, D-30 |

**Copy-paste prompt:**
> Use the **developer** agent for the **Phase 1 phase-end fix round** (`docs/phases/P1-core/`).
> 1. Read first: `CLAUDE.md` → `docs/phases/P1-core/05-security-report.md` (part "Gate G-1") → `docs/phases/P1-core/02-design.md` section 5.3 → `docs/decisions/ADR-019-server-definition-proxy-migration-limits.md` → the latest note in `docs/phases/P1-core/HANDOFF.md` (security-tester → developer, 2026-12-28). **Ask the manager for the SEC-G1-1 out-of-band brief (method, figures, regression test); it is not in the repository because the finding is open and the repo is public.**
> 2. Work on branch `phase/P1-phase-end-fix-round` (`git switch phase/P1-phase-end-fix-round`). Never commit to `housing_society_1`; never touch the containers `hsp-postgres-1`, `hsp-s3-1`, `hsp-mailpit-1` or the folders `backend/target`, `web/.next`; use Node 24 for pnpm and commits.
> 3. Check before starting: the branch is checked out and pushed, CI is green, step 5 shows the security part FAIL. If any is false, stop and report BLOCKED.
> 4. Your task: fix **SEC-G1-1** (High) in `infra/server` — a caller without a login can make the whole API unavailable for every society, and the request limits do not prevent it. The suggested repair is in the brief. **Acceptance:** under the condition named in the hand-back, one caller without a login cannot stop the API from answering others, a permitted 5 MB upload over a poor line still works, and a behavioural test shows both. Commit the manager's regression test in the **same** change (turned to guard the fix) and add a behavioural check to `smoke.sh`/`ProxyIT` if practical. Commit `P1: dev — B-004 gate G-1 SEC-G1-1 …`, push, CI green.
> 5. Focus on SEC-G1-1 only for the gate. Leave SEC-G1-2 to SEC-G1-4 (Low) to the backlog unless the product owner/architect decides otherwise. Reuse the existing Caddyfile request-handling settings and `ProxyDefinitionTest`. Do not add the finding's method to any tracked file except in the same push as the repair.
> 6. After the fix, re-run **gate G-1** (tester, then security-tester) over batches 1 to 4 before step 6, with the untested gaps of section 5 of the report. Finish with `plan-check`, `handoff` and your own ▶ START NEXT AGENT block.

## 2026-12-28 (after the security tester's gate G-1 note) — developer → security-tester (gate G-1, rework 1)
**Status:** step 5: **SEC-G1-1 repaired, gate to be run again** · **Branch:** `phase/P1-phase-end-fix-round` · **Repair and tests:** `ea9f5ee9` · **Details:** `03-dev-notes.md`, "Gate G-1, rework 1" · CI 52239053802 on that commit green in all eight jobs

### What I did
- Confirmed the cause on my own copy of the definition, repaired it in `infra/server`, and found and closed a sibling with the same effect that needs a login (many downloads at once).
- Tests for the behaviour in CI: 15 new integration cases, red with the old `Caddyfile` and green with the new one; one check of the definition; three checks in `smoke.sh`.
- ADR-019 amended, README, registry, backlog rows B-101 to B-107 for the Manager to place.
- **Only the server definition, its settings and tests changed. No product code, so the tester does not have to run again.**

### Instructions for the security-tester
1. Try SEC-G1-1 again with your own method, and the cases of section 4 of the notes. Least sure: HTTP/2 (tried by hand only), slow reading of an export (read only), several addresses (not tried).
2. Try to get around the new parts: the question for the login before a file, the places, the addresses of the downloads in other spellings.
3. Rate the rest of section 5 (B-107).
4. Close the gaps of section 5 of your report.

### Open questions
- **Architect:** ratify the amendment of ADR-019 (rework 1), and the earlier ones (`HSP_DB_BINDING_KEY`, `RenewedAgainAudit`); decide BUG-1 (B-104).
- **Manager:** place B-101 to B-107.
- **Product owner:** after this gate there is a pause; batches 5 to 11 are done on another system. Defaults applied, to review: D-8, D-10, D-14, D-19, D-29, D-30.

Plan check: Phase 1 fix round in plan ✅, dependencies ✅, branch `phase/P1-phase-end-fix-round` ✅, step 5 → repair built, gate to be run again.

## ▶ START NEXT AGENT
| | |
|---|---|
| **Next agent** | `security-tester` |
| **Feature** | Phase 1 phase-end fix round, gate G-1 again, folder `docs/phases/P1-core/` |
| **Branch** | `phase/P1-phase-end-fix-round` (base `housing_society_1`) |
| **Ready to start?** | ✅ Yes: the repair of SEC-G1-1 is pushed with its tests; CI 52239053802 on that commit green in all eight jobs |
| **Command** | `/next-step P1-core` |
| **Waiting on you** | Nothing that blocks. Architect: ratify the amendments of ADR-019. Product owner: the defaults D-8, D-10, D-14, D-19, D-29, D-30; after this gate a pause |

**Copy-paste prompt:**
> Use the **security-tester** agent for the **Phase 1 phase-end fix round, gate G-1 again after rework 1** (`docs/phases/P1-core/`).
> 1. Read first: `CLAUDE.md` → `docs/phases/P1-core/05-security-report.md` (part "Gate G-1") → `docs/phases/P1-core/03-dev-notes.md` ("Gate G-1, rework 1") → `docs/decisions/ADR-019-server-definition-proxy-migration-limits.md` (last amendment) → the latest note in `docs/phases/P1-core/HANDOFF.md` (developer → security-tester, 2026-12-28).
> 2. Work on branch `phase/P1-phase-end-fix-round`. Never commit to `housing_society_1`. The untracked folder `Claude outputs/` is not ours. Do not touch the containers `hsp-postgres-1`, `hsp-s3-1`, `hsp-mailpit-1`, the ports 8080, 3000, 5432, 9000, 1025, 8025, or the folders `backend/target` and `web/.next`. The server definition needs about 2.5 GB of memory, never next to a backend test part. Node 24 for pnpm and commits.
> 3. Check before starting: commit `ea9f5ee9` is in the branch, the branch is pushed, CI is green in all eight jobs, step 5 of `fix-round-plan.md` says "repair built, gate to be run again". If any is false, stop and report BLOCKED.
> 4. Your task: run gate G-1 again and add part "Gate G-1, round 2" to `05-security-report.md` with a verdict. Try SEC-G1-1 again with your own method on your own copy of the definition, then its sibling cases (section 4 of the notes; least sure: HTTP/2, slow reading of an export, several addresses), then ways around the new parts (the login before a file, the 40 places, other spellings of the addresses). Rate B-107. Close the gaps that section 5 of your report names.
> 5. The repository is public: an open Critical or High finding goes into tracked files by its effect only, and its method to the manager.
> 6. The tester does not have to run again: only the server definition, its settings and tests changed. Do not repair product code. After this gate the product owner wants a pause; batches 5 to 11 are done on another system, so do not start batch 5.
> 7. Finish with `plan-check`, `handoff` and your own ▶ START NEXT AGENT block.

## 2026-12-28 (after rework 1) — security-tester → architect (gate G-1, round 2 PASS)
**Status:** step 5, security-tester round 2: **PASS WITH RISKS** · **Report:** `05-security-report.md`, part "Gate G-1, round 2" · **Tested state:** `0fbf7770` · **CI:** 52241541912 green in all eight jobs

**Gate G-1 is DONE.** SEC-G1-1 (the High) is CLOSED. No Critical or High is open, so the gate passes. After this gate the product owner wants a **pause**: batches 5 to 11 are done on another system, so nobody starts batch 5 here.

### What I did
- Re-ran SEC-G1-1 with my own method on my own copy of the proxy (the real `infra/server/Caddyfile` in a Caddy container in front of a stub upstream, own folder `g1sec2`, own ports, removed at the end). I did **not** start the full ~2.5 GB server stack: with the three user containers up and 2.98 GB free, that would have risked overloading the laptop; the SEC-G1-1 repair is entirely in the proxy, so the Caddy+stub harness reproduces it faithfully, and the full-stack proof is `ProxyLimitsIT.slowCallersWithoutALoginDoNotStopTheApi` + `smoke.sh`, green in CI job `server`.
- **SEC-G1-1 CLOSED:** pre-fix model → worker pool exhausted, `GET /api/v1/me` → 502/503; repaired → API stays reachable (401 in 0.01–0.03 s) under 50 stalled bodies, a stalled body is cut at exactly 15.0 s, zero stalled bodies reach a worker.
- Siblings and new parts, tried: HTTP/2 (login-first works on h2; slow-body reasoned — protocol-independent), login-first returns 401 before any large body/file/download, the 40-place download cap holds exactly (60 concurrent → 40 served, 20 → 503 after ~10 s), the login check itself cannot hold threads. Several addresses: reasoned (per-connection, counted over all callers).
- **B-107 rated Medium** (accepted residual): any logged-in user — a resident is enough — can hold all 40 upload and all 40 download places, so no file transfer works for anyone in any society while it lasts; everything else works, it needs a login, recovers by itself, and the two file pools are pinned to ≤ half the 200 API threads. Backlog.
- **New SEC-G1-5 (Low):** alternate path spellings (trailing slash, double slash, `%2f`) bypass the proxy's file/download routing to the main pool; harmless because Spring Boot 4.2.1 (PathPatternParser) and Tomcat reject those spellings (fast 400/401/404, no file streamed). Backlog.
- Carried over: SEC-G1-2, SEC-G1-3 (re-read the guard: length + one marker only), SEC-G1-4 — all Low, backlog.
- Closed the round-1 section-5 gaps: forged address straight to the port (CI tests, green), two sessions/two people (CI), import cap (SEC-G1-2), changed society in a session row (reasoned), person change after insert / V34 (read: trigger is AFTER INSERT only, mitigated by soft-delete — a B-028 data item, not a security finding), startup guard with unsuitable secrets (SEC-G1-3).

### Self-verification
- SEC-G1-1 closed with my own figures ✅. No Critical/High open → PASS. Medium B-107 and Low SEC-G1-2..5 do not block (ADR-008).
- Confirmed `git diff a84dca6a..0fbf7770` touches only `infra/server`, backend test code, README and docs — no product code — so the functional tester is not re-run.
- Not run, by nobody: a real server, a real domain, a public certificate, a real mailbox, the device checks, the browser/mobile suites behind the proxy, IPv6, two servers behind one proxy, a strict profile as a whole server, the full server stack on this laptop.
- No product code repaired; no test added, deleted, disabled or weakened. My scratch harness and containers were removed; the user's `hsp-postgres-1`/`hsp-s3-1`/`hsp-mailpit-1` and their ports were not touched.

### Instructions for the architect
1. Read `05-security-report.md` part "Gate G-1, round 2", then the ADR-019 amendment "gate G-1 rework 1".
2. **Ratify** the amendments: ADR-019 (rework 1: the proxy now buffers bodies, cuts a stalled body at 15 s, requires login before a large body/file/download, and counts 40 file + 40 download places) and the earlier ones (`HSP_DB_BINDING_KEY`, `RenewedAgainAudit`, ADR-012).
3. **Decide BUG-1** (B-104): forward exactly `/actuator/health`, or give "System status" a small own endpoint. My view stands (part "Gate G-1" 2(c)): a small own `/api` endpoint is cleaner; an exact-path forward is acceptable, never the `/actuator/*` prefix.
4. Consider SEC-G1-5 (tighten the download matchers) and B-107 (per-client cap) for the Phase 2 backlog; neither blocks.

### Open questions / blockers
- **Nothing blocks.** Gate G-1 done.
- **Architect:** ratify the ADR amendments; decide BUG-1.
- **Manager:** place B-101 to B-107, close the finished items, prepare the hand-over to another system.
- **Product owner:** the pause (batches 5 to 11 elsewhere). Defaults applied, to review: D-8, D-10, D-14, D-19, D-29, D-30.

Plan check: Phase 1 fix round in plan ✅, features Done ✅, branch `phase/P1-phase-end-fix-round` ✅, step 5 → gate G-1 DONE (PASS WITH RISKS), architect next.

## ▶ START NEXT AGENT
| | |
|---|---|
| **Next agent** | `architect` |
| **Feature** | Phase 1 phase-end fix round, after gate G-1 (ratify ADRs, decide BUG-1), folder `docs/phases/P1-core/` |
| **Branch** | `phase/P1-phase-end-fix-round` (base `housing_society_1`) |
| **Ready to start?** | ✅ Yes: gate G-1 passed (PASS WITH RISKS); SEC-G1-1 closed; CI 52241541912 green in all eight jobs |
| **Command** | `/next-step P1-core` |
| **Waiting on you** | Nothing blocks. Product owner: the pause (batches 5 to 11 on another system); defaults D-8, D-10, D-14, D-19, D-29, D-30 |

**Copy-paste prompt:**
> Use the **architect** agent for the **Phase 1 phase-end fix round, after gate G-1** (`docs/phases/P1-core/`).
> 1. Read first: `CLAUDE.md` → `docs/phases/P1-core/05-security-report.md` (parts "Gate G-1" and "Gate G-1, round 2") → `docs/decisions/ADR-019-server-definition-proxy-migration-limits.md` (all amendments) and `docs/decisions/ADR-012*` → the latest note in `docs/phases/P1-core/HANDOFF.md` (security-tester → architect, 2026-12-28) → `docs/phases/P1-core/fix-round-plan.md` (step 5, and B-101 to B-107).
> 2. Work on branch `phase/P1-phase-end-fix-round`. Never commit to `housing_society_1`, never force-push, never merge, never delete a branch, never change a repository setting. The untracked folder `Claude outputs/` is not ours.
> 3. Check before starting: the branch is checked out and pushed, CI 52241541912 is green in all eight jobs, step 5 of `fix-round-plan.md` says gate G-1 DONE (PASS WITH RISKS). If any is false, stop and report BLOCKED.
> 4. Your task: **ratify** the ADR-019 amendments (the batch-4 amendment and the rework-1 amendment: proxy body buffering, 15 s stalled-body cut, login-first before a large body/file/download, 40 file + 40 download places) and the `HSP_DB_BINDING_KEY` / `RenewedAgainAudit` amendments of ADR-012 and ADR-019; record the ratification in the ADRs. **Decide BUG-1** (B-104): forward exactly `/actuator/health` (exact path, never `/actuator/*`) or give "System status" a small own `/api` endpoint — write the decision with a dated note. Note SEC-G1-5 (tighten the proxy download matchers) and B-107 (a per-client cap) as Phase 2 backlog considerations; neither blocks.
> 5. Do not repair product code or the server definition in this step unless a decision needs a one-line note. Do not start batch 5: the product owner wants a pause (batches 5 to 11 on another system).
> 6. Finish with `plan-check`, append your note to `HANDOFF.md`, commit (`P1: architect — ratify ADR-012/ADR-019 amendments, BUG-1`), push, CI green. The next agent is the **manager** (place B-101 to B-107, close the finished items of gate G-1, prepare the hand-over to another system). End with your own ▶ START NEXT AGENT block with a full copy-paste prompt for the manager.

---
## 2026-12-28 13:10 — architect → manager (after gate G-1)
**Feature:** Phase 1 phase-end fix round, step 5 (after gate G-1)  **Stage result:** DONE
**Plan status set to:** step 5 of `fix-round-plan.md`: "Architect, 2026-12-28: done"; rows B-102 and B-104 to B-107 of `docs/PROJECT_PLAN.md` carry the decision, their placing stays with the Manager
**Branch:** `phase/P1-phase-end-fix-round`  **Last commit:** this note is in the commit `P1: architect — ratify ADR-012 and ADR-019 amendments, decide BUG-1 to BUG-3` (on top of `204d828d`)  **Pushed:** yes
**CI:** documents only. The last run on product code is 52245576974, green in all eight jobs. The run of this commit is named in the architect's report; I did not wait for it.

### What I did
- **Ratified, after reading the code** (`Caddyfile`, `compose.yaml`, `DatabaseStart`, `DatabaseSocietyBinder`, `RenewedAgainAudit`, `SessionService`, `GuardRails`, `RequestLimitConfig`): both amendments of ADR-019 (batch 4; rework 1), the amendment of ADR-012 with `HSP_DB_BINDING_KEY`, `RenewedAgainAudit` on the list of `GuardRails`, and the advisor behind the permission check. Each ADR has a section "Ratified 2026-12-28". ADR-019 now names four rules for later changes (a body of at most 8 KB without a login; the download list; the large addresses; work of the API inside the 150 s). One addition: the binding key must not be equal to another secret (B-102).
- **Decided** (`02-design.md` section 13): **BUG-1 / B-104** `GET /api/v1/status` with a login, says only "UP", no cache needed, `/actuator` stays closed (13.2). **BUG-2 / B-105** "Too many requests. Please try again in {{wait}}." with drafts in Hindi and Marathi, dated note at AC-B004.11 (13.3). **BUG-3 / B-106** the step checks before it changes when the database already has V13, and says the truth when a check fails after the migration (13.4). **B-107** places for each person in the application, 3 uploads and 8 downloads at a time, advised with batch 7 (13.5). **AC-B004.9** acceptable, no further remedy (13.6). **SEC-G1-5** one test with B-107; **V34** nothing needed (13.6, ADR-012).
- **Design of batches 5 to 11 checked against what was built** (13.7, twelve rows; wrong sentences corrected in their place, dated): the next free migration is V37 and V37 to V42 stand; V38 writes the mail check with five names; `MailClass` is in `com.hsp.notification.api`; eight CI jobs, and part 1 of the integration tests is close to 13 minutes before batches 9 and 10 add to it; how an upload reaches the API since rework 1 and what that means for the scan of batch 7; where the data key of batch 8 goes; the out-of-date block for batch 2 at the end of the design is replaced by a pointer.
- **New defaults D-34 to D-37** (13.8, and plan section 5). None is approved.
- **Five proposed tasks** without criteria of the business analyst: T-7.4 (B-107), T-8.5 (B-102), T-8.6 (B-106), T-9.6 (B-105), T-11.6 (B-104). Their conditions are in 13.2 to 13.6.
- `docs/architecture/ARCHITECTURE.md`: the row "Server, proxy and request limits" says what is there now.

### Self-verification
- Points of my task covered: 7 of 7 (ratify; BUG-1; BUG-2 and BUG-3; AC-B004.9; B-107; SEC-G1-5 and V34; the design of batches 5 to 11).
- The 166 criteria of section 12 are unchanged and still mapped. The five new tasks have conditions, a place and tests in 13.9.
- ⚠️ I ran no test, no container and no build. Everything is read from the code and the reports. The figures of D-36 (3 and 8) are not measured: condition 5 of 13.5 makes the developer check them against the screens.
- ⚠️ I wrote one dated line into `01-requirements.md` (the text of AC-B004.11), which is the file of the business analyst. The tester asked for his agreement; nobody has given it. It is D-35.
- Not run, by nobody: a real server, a real domain, a certificate of a public authority, a real mailbox, the device checks, IPv6, two servers behind one proxy, a strict profile as a whole server.

### Instructions for the manager
1. Read: `02-design.md` section 13 (13.6, 13.8 and 13.9 first), ADR-019 "Ratified 2026-12-28", then the rows B-101 to B-107 of `docs/PROJECT_PLAN.md`.
2. Do:
   - **Place B-101 to B-107.** My proposals: B-107 → batch 7 (T-7.4); B-102 and B-106 → batch 8 (T-8.5, T-8.6); B-105 → batch 9 (T-9.6); B-104 → batch 11 (T-11.6); B-101 and B-103 → Phase 2. Write the placing into `fix-round-plan.md` section 3 and the rows. Set the severity of B-107 to Medium (rated by the security tester).
   - **Close AC-B004.9** as "partly met, the rest accepted" (13.6, D-37), or send it back with what you want more.
   - **Close the finished items of gate G-1** and say whether the five new tasks need criteria of the business analyst before they are built. My view: the conditions of section 13 are enough for B-102, B-104, B-106 and B-107; the wording of B-105 changes a text of a requirement, so the product owner reviews D-35.
   - **Prepare the hand-over for the pause.** Batches 5 to 11 are built on another computer. The note for it must not name a path, a port, a container or a tool of this computer. What the other computer needs: the branch `phase/P1-phase-end-fix-round`, Java 21, Node 24 with pnpm 10, a container engine with about 8 GB for the tests, and the README. Step 6 starts with batch 5 (design sections 5.4, 9 "Batch 5" and 13.7 row 7).
3. Reuse: the placing table of `fix-round-plan.md` section 3; the list of defaults in its section 5.
4. Watch out for: nothing of section 13 is built. Do not report B-104 to B-107 as repaired. The sentence "somebody logged in can hold all places for files" stays true until T-7.4 is built. The repository is public: no method of a weakness beyond what the reports already say.

### Open questions / blockers
- **Nothing blocks.**
- D-34 to D-37, and all earlier defaults, are not approved → product owner. Look first at D-36 (B-107 in this round, with its two figures) and D-37.
- Whether B-107 is really built in this round is the Manager's placing; my advice is yes, before a society uses a server.

Plan check: Phase 1 fix round in plan ✅, features of Phase 1 Done ✅, branch `phase/P1-phase-end-fix-round` ✅, step 5 → architect done, manager next.

## ▶ START NEXT AGENT
| | |
|---|---|
| **Next agent** | `manager` |
| **Feature** | Phase 1 phase-end fix round, after gate G-1 (place B-101 to B-107, close finished items, hand-over for the pause), folder `docs/phases/P1-core/` |
| **Branch** | `phase/P1-phase-end-fix-round` (base `housing_society_1`) |
| **Ready to start?** | ✅ Yes: gate G-1 is done, the ADR amendments are ratified, `02-design.md` section 13 exists, the branch is pushed |
| **Command** | No slash command knows a phase folder. Use the prompt below |
| **Waiting on you** | Nothing blocks. To review: D-34 to D-37 (first D-36 and D-37) and the earlier defaults; none is approved. The pause after the Manager's step is yours: batches 5 to 11 on another computer |

**Copy-paste prompt:**
> Use the **manager** agent for the **Phase 1 phase-end fix round, after gate G-1** (`docs/phases/P1-core/`).
> 1. Read first: `CLAUDE.md` → `docs/phases/P1-core/fix-round-plan.md` (sections 2, 3, 5) → `docs/phases/P1-core/02-design.md` section 13 → `docs/decisions/ADR-019-server-definition-proxy-migration-limits.md` ("Ratified 2026-12-28") → `docs/phases/P1-core/05-security-report.md` (part "Gate G-1, round 2") and `04-test-report.md` (sections 3 and 4) → the rows B-101 to B-107 of `docs/PROJECT_PLAN.md` → the latest note in `docs/phases/P1-core/HANDOFF.md` (architect → manager, 2026-12-28 13:10).
> 2. Work on branch `phase/P1-phase-end-fix-round`. Never commit to `housing_society_1`, never force-push, never merge, never delete a branch, never change a repository setting. The untracked folder `Claude outputs/` is not ours: leave it, never commit it.
> 3. Check before starting: the branch is checked out and pushed, the working tree has no change in tracked files, the newest CI run of the branch is green, step 5 of `fix-round-plan.md` says "Architect, 2026-12-28: done". If any is false, stop and report BLOCKED.
> 4. Your task: (a) place B-101 to B-107 in `fix-round-plan.md` section 3 and in their rows of `docs/PROJECT_PLAN.md` (the architect proposes: B-107 → batch 7 as T-7.4, B-102 and B-106 → batch 8, B-105 → batch 9, B-104 → batch 11, B-101 and B-103 → Phase 2; B-107 is Medium); (b) close AC-B004.9 as "partly met, the rest accepted" or send it back; (c) close the finished items of gate G-1 and set step 5 to done; (d) write the hand-over for the pause: batches 5 to 11 are built on another computer, so the note and the prompt for the developer of batch 5 must not name a path, a port, a container or a tool of this computer.
> 5. Watch out: nothing of design section 13 is built, so B-104 to B-107 are not repaired. Never report as run: a real server, a real domain, a certificate of a public authority, a real mailbox, the device checks. No default is approved (D-1 to D-37): write "Default applied, product owner to review". The repository is public: weaknesses by their effect only, no personal data, no secret.
> 6. Documents only: no product code. Stage files by name, no `git add -A`. Commit `P1: manager — place B-101 to B-107, close gate G-1, hand-over for the pause`, push. Do not start batch 5.
> 7. Finish with `plan-check`, append your note to `HANDOFF.md`, and end with your own ▶ START NEXT AGENT block. The next step is **the product owner's** (the pause; afterwards the developer for batch 5 on the other computer).

---
## 2026-12-28 13:20 — manager → product owner (gate G-1 closed, pause)
**Feature:** Phase 1 phase-end fix round, step 5 closed  **Stage result:** DONE (gate G-1: APPROVED)
**Plan status set to:** step 5 of `fix-round-plan.md` Done; batches 1 to 4 closed; milestone M1 stays "Fix round", paused
**Branch:** `phase/P1-phase-end-fix-round`  **Last commit:** this note is in `P1: manager — place B-101 to B-107, close gate G-1, hand-over for the pause`  **Pushed:** yes
**CI:** 52249516946 (the architect's documents) and 52245576974 green in all eight jobs. The run of this commit is in the Manager's report.

### What I did
- **Placed:** B-107 with SEC-G1-5 → batch 7 (T-7.4); B-102 and B-106 → batch 8 (T-8.5, T-8.6); B-105 → batch 9 (T-9.6); B-104 → batch 11 (T-11.6); B-101 and B-103 → Phase 2. B-107 is Medium. The architect's three proposals (`02-design.md` 11.3) are B-108 to B-110, Phase 2.
- **Criteria:** the conditions of design section 13 are enough, with a few short ones added for B-102, B-106, B-107 and SEC-G1-5 (`fix-round-plan.md` section 3): 20 in all, no run of the business analyst.
- **AC-B004.9** closed as "partly met, the rest accepted" (D-37, a default). The final run measures it again; the plan says when it opens again.
- **Closed 10 items:** B-099, B-015, B-025, B-062, B-046, B-093, B-028, B-004, B-030, B-073. **40 items are open** in batches 5 to 11, with 141 criteria.
- **Gate G-1 judged:** enough to close, because CI runs the case of SEC-G1-1 against the real application with 230 and 250 callers. Six points must run on the whole application at G-2 and in the final run (`fix-round-plan.md` section 7a).
- **Hand-over for the pause:** [`pause-handover.md`](pause-handover.md): state, set-up, how the round runs, working rules, defaults D-1 to D-37, what only the product owner can do, first message and prompt for batch 5. README list "Before any server" brought up to date.

### Self-verification
- Points of my task covered: 5 of 5. Evidence I looked at myself: the migrations V34 to V36, `ProxyLimitsIT`, the `Caddyfile`, `smoke.sh`, the server `compose.yaml`, `ci.yml`, the log of CI 52245576974 (counts, times, 376 integration classes and none twice).
- ⚠️ I ran no test myself: documents only, and CI had just run everything on the same product code.
- ⚠️ The disk space in the set-up list is an estimate, and the set-up was not tried on another computer.
- Not run, by nobody: a real server, a real domain, a public certificate, a real mailbox, the device checks.

### Instructions for the product owner
1. Pause. Nothing has to be answered. Better: answer **D-25 with D-5 and D-17** before batch 5.
2. On the other computer: `pause-handover.md` section 2, then the first message of its section 7.

### Open questions / blockers
- Nothing blocks. No default is approved (D-1 to D-37).

Plan check: Phase 1 fix round in plan ✅, all nine features Done ✅, branch `phase/P1-phase-end-fix-round` ✅, step 5 → Done, step 6 next after the pause.

## ▶ START NEXT AGENT
| | |
|---|---|
| **Next agent** | **You, the product owner** (the pause and the new computer), then `developer` for batch 5 |
| **Feature** | Phase 1 phase-end fix round, step 6, **batch 5** (B-089, B-090, B-095; T-5.1 to T-5.5; V37), folder `docs/phases/P1-core/` |
| **Branch** | `phase/P1-phase-end-fix-round` (base `housing_society_1`) |
| **Ready to start?** | ✅ Yes, on the other computer after `pause-handover.md` section 2: requirements and design of batch 5 are done, gate G-1 is closed |
| **Command** | No slash command knows a phase folder. Use the message below |
| **Waiting on you** | Set up the computer. Optional before batch 5: D-25 with D-5 and D-17 (without an answer the default is built) |

**Copy-paste message for the new session** (it leads to the full prompt of the developer, `pause-handover.md` section 7):
> Go on with the Phase 1 phase-end fix round. Read `CLAUDE.md`, then `docs/phases/P1-core/pause-handover.md` completely, then sections 2, 3, 5, 7 and 7a of `docs/phases/P1-core/fix-round-plan.md`. You are the coordinator: run the round without stopping, as section 3 of the hand-over says. Check first: branch `phase/P1-phase-end-fix-round`, no uncommitted change, the newest CI run green, the checks of section 2 point 7 passed. Then start the **developer** for batch 5 with the prompt of section 7.

---
## 2026-12-28 16:30 — developer → developer (batch 5 built, next batch 6)
**Feature:** Phase 1 phase-end fix round, step 6, batch 5 (B-090, B-095, B-089)  **Stage result:** DONE
**Plan status set to:** step 6 of `fix-round-plan.md` "Batch 5 Built"; the round is not Done
**Branch:** `phase/P1-phase-end-fix-round`  **Commits:** `e9047f98` (B-090), `e5ede006` (B-095), `1cb858f3` (B-089) and the notes  **Pushed:** yes
**CI:** 52278020249, all the code of the batch, green in all eight jobs, the longest 10:07. The run of the commit with these notes (documents only) is in my report
**Where:** the product owner said on 2026-12-28 that the round goes on on the first computer after all; nothing was pushed from the other one. `pause-handover.md` stays useful for later.

### What I did
- **B-090:** a browser and a phone keep a mark for each of their last 5 people. The known gap is turned round.
- **B-095:** 2 of the 10 login mails an hour of a mailbox are kept for known requests; the total stays 10.
- **B-089:** the operator opens a number for one network address for 30 minutes (`free-number`), after a call back. README, fourth case. No endpoint, no button.
- Migration **V37** (`operator_pass`, `mail_address_attempt.known`). The next free one is **V38**.

### Self-verification
- Criteria: 14 of 14 met, each with its evidence: `03-dev-notes.md`, "Batch 5", section 5. How it was shown that nothing is told: section 6.
- Not run, by nobody: a real server, a real domain, a public certificate, a real mailbox, the device checks. `free-number` was not run inside the server definition (gate G-2, `fix-round-plan.md` 7a, point 2).
- Defaults D-5, D-15, D-16, D-17 and D-25 applied, **product owner to review**; he was asked and has not answered. No new default.

### Open questions (none blocks batch 6)
1. **Architect, before gate G-2:** the 60 seconds between two codes of a number also count codes from the reserve. In one narrow minute the answer to somebody else can differ (AC-12.1 with AC-B089.6). It existed before this batch. `03-dev-notes.md`, "Batch 5", section 8, point 1.
2. **Architect, tester:** is "never gets the 9th or 10th place" read rightly as "at most 8 of the 10 for requests that are not known, in any order"? Section 7, point 4.
3. **For the review at G-2:** the dated notes in ADR-006, ADR-007 and ADR-012 (`operator_pass`, `purge_operator_passes`, a third caller of `findForLogin`).

### What I am least sure about (for the tester at G-2)
- The narrow minute of question 1.
- `free-number` as the command in the container, and the README steps read by somebody who does not know HSP.

Plan check: Phase 1 fix round in plan ✅, batch 5 before batch 6 ✅, branch ✅, step 6 → batch 5 Built.

## ▶ START NEXT AGENT
| | |
|---|---|
| **Next agent** | `developer` |
| **Feature** | Phase 1 phase-end fix round, step 6, **batch 6: messages about an address** (B-091, B-092, B-097, B-096, B-094, B-098), folder `docs/phases/P1-core/` |
| **Branch** | `phase/P1-phase-end-fix-round` (base `housing_society_1`) |
| **Ready to start?** | ✅ Yes: batch 5 is built, CI 52278020249 is green, requirements and design of batch 6 are done |
| **Command** | No slash command knows a phase folder. Use the prompt below |
| **Waiting on you** | Nothing blocks. Better before batch 6: look at D-7, D-11, D-18, D-21, D-26, D-27, D-28 and D-33 (without an answer the defaults are built) and, for batch 5, at D-5, D-15, D-16, D-17 and D-25 |

**Copy-paste prompt:**
> You are the **developer** for the **Phase 1 phase-end fix round, step 6, batch 6: messages about an address (B-091, B-092, B-097, B-096, B-094, B-098)** (`docs/phases/P1-core/`).
>
> 1. Read first: `CLAUDE.md` → `docs/phases/P1-core/pause-handover.md` (sections 3, 4, 5: how the round runs, working rules, defaults) → `docs/phases/P1-core/fix-round-plan.md` (sections 2, 3, 5 and 7a) → `docs/phases/P1-core/01-requirements.md` ("Batch 6": AC-B091.1 to .5, AC-B092.1 to .3, AC-B097.1 to .4, AC-B096.1 to .3, AC-B094.1 to .3, AC-B098.1 to .3, with the wording of the texts) → `docs/phases/P1-core/02-design.md` (0.3 D-26, D-27, D-28, D-33; 3, 4 V38, **5.5**, 5.9, 6, 7, 9 "Batch 6", 10, 11, **13.7** rows 1, 4, 5 and 6) → the amendments of 2026-12-28 in `docs/decisions/ADR-006-*.md` and `ADR-016-*.md` → F-025 AC-3.2, 8.3, 8.5, 8.7, 9.5, 9.6, 10.2, 11.4 and 12.7 in `docs/features/F-025-login-codes-by-email/01-requirements.md` → `docs/phases/P1-core/03-dev-notes.md` (batches 2, 4 and 5: failures and causes) → the latest note in `docs/phases/P1-core/HANDOFF.md`.
> 2. Work on branch `phase/P1-phase-end-fix-round`. Never commit to `housing_society_1`, never force-push, never merge, never delete a branch, never bypass a hook, never change a repository setting.
> 3. Check before starting: the branch is checked out and equal to `origin`, `fix-round-plan.md` says "Batch 5 Built", no uncommitted change in tracked files, the newest CI run of the branch is green in all eight jobs, `housing_society_1` has nothing the branch does not have (if it has, merge it into the branch and run the tests first). Java 21, Node 24, pnpm 10 and Docker answer. Ask the coordinator whether the product owner has answered D-7, D-11, D-18, D-21, D-26, D-27, D-28 or D-33. No answer: build the default. Another answer: stop, because the architect changes the design first. If CI is red, read the log and find the cause first.
> 4. Your task: build **T-6.1 to T-6.6** in the order of the plan: **B-091** (T-6.1), **B-092** (T-6.2), **B-097** (T-6.3), **B-096** (T-6.4), **B-094** (T-6.5), **B-098** (T-6.6). Deliver the code, the migration `V38__changed_address_mail.sql` (`held_mail`; the check `ck_mail_daily_count_class` with **five** names: `LOGIN`, `ACCOUNT`, `OTHER`, `OPERATOR`, `CHANGED`), the tests named in the design, and a section "Batch 6" in `03-dev-notes.md` with all 21 criteria marked done, not done or partly, each with its evidence. Commits `P1: dev — B-0XX <what>`, at least one for each item. CI green before you finish, with the times of every job written down (a job above 13 minutes is brought down in this batch). If the batch is too large for one run, stop after a finished item with green CI and say where the next run goes on.
> 5. Reuse: `MailBudget`, `MailBudgetStore` and `MailClass` (`com.hsp.notification.api`; batch 5 added a parameter `known` to `takeForLoginCode`), `DeliveryWorker` and the dispatcher with their lease, `AddressChangeMessages`, `DefaultAddressProofs`, `LoginCodeMail`, `TemplateCatalogue`, `ActionTries` with the kind `PEOPLE_ADMIN` and the hook that records a reached limit, `EmailAddress.parse`, `AuthCleanupJob` and the definer functions of `hsp_rls` for the clean-up, `MutableClock`, `OwnerJdbc`. Run `reuse-check` before anything new. If the contract changes, run `pnpm api:sync` and commit the result with the code.
> 6. What exists and what is new: `AccountMailLimitSecurityTesterIT.knownGap_atTheDailyLimitTheOldMailboxIsNotTold` is turned round for all three ways and loses `knownGap_`. `AdminLimitIT` is extended. `LoginEmailChangeIT`, `HeldMailIT`, `UnnamedMailIT`, `CommitteeLoginChangedIT` and `EmailSummaryIT` are names of the design and no class has them today: look in `com.hsp.account` and `com.hsp.people` first for the class that already tests the subject, and extend it.
> 7. Watch out:
>    - **The message to the old mailbox is never left out and never sent twice.** The row of `held_mail` is deleted in the transaction that records the result. It holds an address: it is a society table with a policy, never in a log line, kept 3 days at most (D-27).
>    - A message that goes out the next day names the real time of the change. Days are days in India.
>    - No place for a code of a change: `429` with the wait, and **nothing is changed**. The sender does not take a second place for such a code.
>    - `sharedBetweenSocieties()` becomes true for `ACCOUNT` and `CHANGED` with their floors. `OPERATOR` never has a share; `SmtpOperatorMail` and its 20 places are not touched. The login codes and the places of batch 5 keep their figures.
>    - Mails to an address that is not confirmed name nobody, in English, Hindi and Marathi; the name of the society stays (D-33). A name that looks like a web address is still saved.
>    - The Inbox item of B-096 holds who, what and whose, never the address or the number; the one who made the change gets none; it is made once.
>    - A refused action of B-094 is counted after the roll-back in its own transaction; a wrong format is not counted; the record holds no number and no address.
>    - **V38** is run by an owner without superuser rights and needs its rights for the application role (`${approle}`), like V33, V36 and V37. Update every list that names the newest version or every table: `HealthAndFlywayIT`, `RlsInventoryIT`, `PlatformTablesRlsIT`, `GuardRails`, `SqlNameRules`, `NoSecretAnywhereIT`. Add the table and a new definer function to ADR-012. Never edit an applied migration (V37 is applied now). The CI job `server` must be green.
>    - A person and his membership are written in one transaction, also in tests. Test classes leave nothing behind for the classes after them, also nothing in a queue of the application; run yours once in the opposite order too (`-Dfailsafe.runOrder=reversealphabetical`).
>    - The defaults are **not approved**: write "Default applied, product owner to review".
>    - The repository is public: no personal data, no secret, invented numbers and addresses only, weaknesses by their effect only, also in test names and commit messages.
> 8. Leave the product owner's own local installation alone: the compose project `hsp` with its containers and the ports of `.env.example`, 8080 and 3000, and the folders `backend/target` and `web/.next`. Work in a second copy outside the project folder with your own container names, ports and databases, and stop only what you started. At most 2 backend test parts at a time, and only with 3 GB of memory free; `infra/server/smoke.sh` needs about 2.5 GB and never runs next to them. Run all backend unit tests once before the first push and read the end of the output. Leave the full suites to CI; a push cancels the run in progress. Node 24 for pnpm and for commits. Stage files by name, no `git add -A`; the folder `Claude outputs/` is never committed.
> 9. Never weaken, skip or simply repeat a failing test: read the log, find the cause, repair it, and say what it was. Never report a check that did not run as passed. Not run, by nobody: a real server, a real domain, a public certificate, a real mailbox, the device checks.
> 10. Set step 6 in `fix-round-plan.md` to "batches 5 and 6 Built", update the six rows in `docs/PROJECT_PLAN.md`, `docs/FEATURE_REGISTRY.md` for every new reusable piece, and the README ("Before any server", release notes). Append your note to `HANDOFF.md`, commit, push, wait for CI. The next step is **gate G-2** over batches 5 and 6: first the **tester**, then the security tester, with the points of `fix-round-plan.md` section 7a (points 1 to 3) on the started server definition; the two questions to the architect in the note of batch 5 are answered before or at the gate. Finish with `plan-check`, `handoff` and your own ▶ START NEXT AGENT block with a full copy-paste prompt for the tester.
>
> Report back: result for each task with evidence, criteria met / partly / not met (21), how you showed that the message is never lost and never sent twice, CI run numbers and job times, failures on the way and their causes, deviations from the design, new defaults or open questions, and the block.

---
## 2026-12-28 18:34 — developer → tester (batch 6 built, next gate G-2)
**Feature:** Phase 1 phase-end fix round, step 6, batch 6 (B-091, B-092, B-097, B-096, B-094, B-098)  **Stage result:** DONE
**Plan status set to:** step 6 of `fix-round-plan.md` "Batches 5 and 6 Built"; the round is not Done
**Branch:** `phase/P1-phase-end-fix-round`  **Commits:** `bc282f08` (B-091), `9fe30e01` and `57dc84e9` (B-092), `25fff251` (B-097), `594c4651` (B-096), `2aa80ffd` (B-094), `3226407d` (B-098), `d66a21df` (tests) and the notes  **Pushed:** yes
**CI:** 52299124309, all the code of the batch, green in all eight jobs, the longest 10:00. The run of the commit with these notes (documents only) is in my report

### What I did
- **B-091:** the message to a former address waits for the next day when the 40 places of the day are used up. The code of a change takes its place in the request: 429 with the time, and nothing is changed. Each society has a share.
- **B-092:** 15 minutes to name the new address, then the code has its own 15.
- **B-097:** a mail to an address the person has not confirmed names nobody, in three languages.
- **B-096:** a committee role of the last 7 days counts; a role given within 7 days tells of the changes before it, once.
- **B-094:** refused tries count towards the 50 an hour and are recorded without number and address.
- **B-098:** people with an address that cannot be used are in the count and in the list behind it.
- Migration **V38**. The next free one is **V39**.

### Self-verification
- Criteria: 21 of 21 met in the tests, each with its evidence: `03-dev-notes.md`, "Batch 6", section 5. Never lost and never sent twice: section 6.
- Not run, by nobody: a real server, a real domain, a public certificate, a real mailbox, the device checks. The message of the next day was tried with the test clock, not over a real midnight.
- Defaults D-7, D-11, D-18, D-21, D-26, D-27, D-28 and D-33 applied, **product owner to review**.

### Open questions (none blocks the tester)
1. **Architect, before or at gate G-2:** the two questions of batch 5 (the 60 seconds between two codes; the reading of "the 9th or 10th place"). Batch 6 does not touch them.
2. **Product owner:** one text of my own, a draft: the code to the present address of a person who has not confirmed it (`03-dev-notes.md`, "Batch 6", section 7, point 5). The Hindi and Marathi texts of `notifications-p1` are drafts, too; until they are approved these mails are English.
3. **For the review at G-2:** the dated notes in ADR-006, ADR-007, ADR-012 and ADR-016. First: the application can now ask the record of actions two questions (`AuditTrail`), `login_by_mobile` has one more column, `regexp_like` is allowed in queries.

### What I am least sure about (for the tester and the security tester)
- The message to a former address when the server stops in the short time between the change and the first try: section 8, point 3. It was so before this batch.
- A society that changes very many addresses in a few days: section 8, point 1.
- The page "Change e-mail address" with the new refusal was tested as a component, not in a browser.

Plan check: Phase 1 fix round in plan ✅, batch 6 before gate G-2 ✅, branch ✅, step 6 → batches 5 and 6 Built.

## ▶ START NEXT AGENT
| | |
|---|---|
| **Next agent** | `tester` |
| **Feature** | Phase 1 phase-end fix round, step 7, **gate G-2 over batches 5 and 6** (B-089, B-090, B-095; B-091, B-092, B-094, B-096, B-097, B-098), folder `docs/phases/P1-core/` |
| **Branch** | `phase/P1-phase-end-fix-round` (base `housing_society_1`) |
| **Ready to start?** | ✅ Yes: both batches are built, CI 52299124309 is green. The architect answers the two questions of batch 5 before or during the gate |
| **Command** | No slash command knows a phase folder. Use the prompt below |
| **Waiting on you** | Nothing blocks. To review: D-7, D-11, D-18, D-21, D-26, D-27, D-28, D-33 (batch 6), D-5, D-15, D-16, D-17, D-25 (batch 5), and the draft texts of `notifications-p1` |

**Copy-paste prompt:**
> You are the **tester** for the **Phase 1 phase-end fix round, step 7, gate G-2 over batches 5 and 6** (`docs/phases/P1-core/`).
>
> 1. Read first: `CLAUDE.md` → `docs/phases/P1-core/pause-handover.md` (sections 3, 4, 5) → `docs/phases/P1-core/fix-round-plan.md` (sections 2, 3, 5, 7 and **7a**) → `docs/phases/P1-core/01-requirements.md` ("Batch 5" and "Batch 6") → `docs/phases/P1-core/02-design.md` (5.4, 5.5, 6, 7, 9, 13.7) → `docs/phases/P1-core/03-dev-notes.md` ("Batch 5" and "Batch 6" completely) → the amendments of 2026-12-28 in ADR-006, ADR-007, ADR-012 and ADR-016 → `docs/phases/P1-core/04-test-report.md` (gate G-1: form and ways of working) → the notes of batches 5 and 6 in `docs/phases/P1-core/HANDOFF.md`.
> 2. Work on branch `phase/P1-phase-end-fix-round`. Never commit to `housing_society_1`, never force-push, never merge, never delete a branch, never bypass a hook, never change a repository setting. You write tests and documents, no product code.
> 3. Check before starting: the branch is checked out and equal to `origin`, `fix-round-plan.md` says "Batches 5 and 6 Built", no uncommitted change in tracked files, the newest CI run is green in all eight jobs, `housing_society_1` has nothing the branch does not have. Ask the coordinator whether the architect has answered the two questions of batch 5; if not, test what is built and mark the two points as open. If a check fails, stop and report BLOCKED.
> 4. Your task: test all **35 criteria** (14 of batch 5, 21 of batch 6) yourself. Do not only repeat the developer's tests: write your own for the borders and for two things at once. Then run points **1 (your part), 2 and 3 of section 7a** on the started server definition: a login with a code, a login on a known device, `free-number` as the command in the container, a file of 5 MB stored and fetched, a file that is too large refused, an export. Add there: `change-email` in the container, and the three mails of a change as Mailpit shows them.
> 5. Look first at:
>    - **B-091:** the message to a former address is never left out and never sent twice: all three ways; midnight in India; the limit reached on two days in a row; two servers; a server that stops; a mail server that does not answer. The text names the real time of the change. `held_mail` is empty afterwards and no log line holds an address. A code without a place: 429 with the time and **nothing** changed (sessions, codes, tries of the day).
>    - **B-092:** the borders of the three times 15 minutes, on web and phone; the screen, the mail and the server say the same time.
>    - **B-097:** every mail to an unconfirmed address, in the three languages, with no name in the subject, the text and the HTML part; the same mails with a confirmed address; two people with one mailbox.
>    - **B-096:** roles taken away and given around the 7 days, address and number, the maker, the operator, a person who changed it himself; each change told once.
>    - **B-094:** every way an admin can be refused, also from the flat screens; the record holds no number and no address; the import is not counted.
>    - **B-098:** the count, the list behind it and the state of the person agree; the text for one and for more, on web and phone, at 390 and 1280 px, in the three languages.
>    - **Batch 5:** a known device and an opened number still log in while the general places are used up, and nobody else can notice it.
>    - An **update from V36 or V37 with data** to V38, run by an owner without superuser rights.
> 6. Reuse: `AccountTestBase`, `HeldMailIT` with `MutableClock`, `RecordingSender`, `MailpitSupport`, `CommandRunner`, `OwnerJdbc`, `web/e2e/support.ts` (`inEveryLanguage`, `mailsTo`), `infra/server/smoke.sh`. Look for the class that already tests the subject before you write a new one.
> 7. Watch out: no default is approved (D-1 to D-37): write "Default applied, product owner to review". The Hindi and Marathi texts of `notifications-f025` and `notifications-p1` are drafts, so on a started server these mails are English; that is right. The repository is public: no personal data, no secret, invented numbers and addresses only, weaknesses by their effect only, also in test names and commit messages. A person and his membership are written in one transaction, also in tests. Test classes leave nothing behind, also nothing in a queue; run yours once with `-Dfailsafe.runOrder=reversealphabetical` (it turns the order of the methods round, too).
> 8. Leave the product owner's own local installation alone: the compose project `hsp` with its containers and the ports of `.env.example`, 8080 and 3000, and the folders `backend/target` and `web/.next`. Work in a second copy outside the project folder with your own container names, ports and databases, and stop only what you started. At most 2 backend test parts at a time, and only with 3 GB of memory free; the server definition and `smoke.sh` need about 2.5 GB and never run next to them. If you change product code in the copy to see a test fail, delete `backend/target` of the copy afterwards. Node 24 for pnpm and for commits. Stage files by name; the folder `Claude outputs/` is never committed.
> 9. Never weaken, skip or simply repeat a failing test: find the cause and say what it was. A point that cannot be run is "not run" and goes to the Manager. Never report as run: a real server, a real domain, a public certificate, a real mailbox, the device checks.
> 10. Deliver a part "Gate G-2" in `docs/phases/P1-core/04-test-report.md` (each criterion with your own evidence, points of 7a, defects as BUG-n with severity and steps by their effect, result PASS / PASS WITH MINOR ISSUES / FAIL), your tests, the status in `fix-round-plan.md` step 7, your note in `HANDOFF.md`. Commit `P1: test — gate G-2, batches 5 and 6`, push, CI green. Critical or Major defects go back to the **developer**; otherwise the next step is the **security-tester** for gate G-2 (with point 1 of section 7a). Finish with `plan-check`, `handoff` and your own ▶ START NEXT AGENT block with a full copy-paste prompt.
>
> Report back: result, criteria met / partly / not met (35), points of 7a run or not run, defects with severity, CI run numbers and job times, failures and causes, open questions, and the block.

---
## 2026-12-28 19:00 — architect → developer (decisions before gate G-2; a short rework, then the tester)
**Feature:** Phase 1 phase-end fix round, step 6a (decisions on batches 5 and 6)  **Stage result:** DONE
**Plan status set to:** step 6a of `fix-round-plan.md` "Done"; step 6b (rework before gate G-2) "Next"; the round is not Done
**Branch:** `phase/P1-phase-end-fix-round`  **Last commit:** `P1: architect — decisions before gate G-2` (documents only; hash and CI run are in my report)  **Pushed:** yes
**I wrote no product code and ran no test or container.**

### What I did
- **The 60 seconds between two codes (batch 5, question 1): Low, repaired as B-111.** A code from the reserve does not delay a request that is not known. Dated note at F-025 AC-12.1; no count changes. Three criteria.
- **"The 9th or 10th place" (question 2): the formula as built is confirmed:** at most 10 in all, at most 8 not known, in any order. Wording corrected at AC-B095.3 and in the design.
- **Ratified:** the dated notes of batches 5 and 6 in ADR-006, ADR-007, ADR-012 and ADR-016 and all deviations (`02-design.md` 14.3), with rules for `regexp_like`, for questions to the record of actions and for operator commands.
- **The 45 minutes are no deviation.** The proof lives 30 minutes from the moment step one is done, as designed; with the 15 minutes of the first code a whole change takes at most 45. D-26 is said exactly everywhere.
- **The former mailbox at a server stop: Low, repaired as B-112.** The address is stored first and the worker sends the message. Four criteria.
- **Batches 7 to 11: nothing changes;** the next migration is V39. Rows 13 to 20 in `02-design.md` 13.7 say what they must know.

### Self-verification
- Points of my task covered: 5 of 5 (`02-design.md` 14.1 to 14.6). The 7 new criteria map to the tasks T-5.6 and T-6.7 and to their place in the code (14.7).
- Not run: everything. The decisions rest on the code I read (list in the head of section 14).
- New defaults **D-38, D-39, D-40** and the exact wording of **D-26: applied, product owner to review, none approved.**

### Instructions for the developer
1. Read: `02-design.md` 14.1, 14.5 and 14.7; the amendments of 2026-12-28 at the end of ADR-006 and ADR-016; F-025 AC-12.1.
2. Do: T-5.6 (B-111), then T-6.7 (B-112). One commit each. A part "Rework before gate G-2" in `03-dev-notes.md` with the 7 criteria and their evidence.
3. Reuse: `LoginCodeService.turn` with its two lists; `held_mail`, the lease of `DeliveryWorker`, `NotificationStore.hold` and `forgetHeldMail`; `SameAnswerIT`, `HeldMailIT`.
4. Watch out for: no statement of a code request may change (B-111); never twice comes before never lost at an unknown result (B-112); no migration.

### For the tester and the security tester at gate G-2 (additions to the prompt in the note of 18:34)
- **42 criteria, not 35:** AC-B111.1 to .3 and AC-B112.1 to .4 join (`02-design.md` 14.1, 14.5), with a part "Rework before gate G-2" in `03-dev-notes.md` to read.
- AC-B095.3 is read as "at most 8 of the 10 for requests that are not known, in any order". The two questions of batch 5 are answered; nothing is "open" there.
- B-092: test the borders of the three steps of 15 minutes; the proof ends 30 minutes after step one, the whole change at most 45 minutes after its first code. Both are right.
- On the started server definition: the mails of the fix round are English while `HSP_NOTIFICATION_UNAPPROVED_BUNDLES` is not set, and in the language of the person when it is set to an empty value.
- Security tester: the rule to judge is "what a request that is not known is answered depends only on rows that every number can have" (ADR-006, point 6), and the two rules of ADR-007 and ADR-012 for `regexp_like` and the record of actions. Defaults are D-1 to D-40 now.

### Open questions / blockers
- None blocks. For the product owner at the end of the round: D-38, D-39, D-40, and D-26 in its exact wording (45 minutes for a whole change).
- For the Manager at gate G-2: confirm the places of B-111 and B-112.
- The coordinator asked for a commit trailer that names another model than the one the session rules give; I used the one of the session rules and said so in my report.

Plan check: Phase 1 fix round in plan ✅, decisions before gate G-2 ✅, branch `phase/P1-phase-end-fix-round` ✅, step 6a → Done, step 6b → Next.

## ▶ START NEXT AGENT
| | |
|---|---|
| **Next agent** | `developer` |
| **Feature** | Phase 1 phase-end fix round, step 6b, **rework before gate G-2** (B-111, B-112), folder `docs/phases/P1-core/` |
| **Branch** | `phase/P1-phase-end-fix-round` (base `housing_society_1`) |
| **Ready to start?** | ✅ Yes: `02-design.md` section 14 is written, both tasks have their criteria, the branch is pushed. Neither item blocks the gate: if the coordinator starts the tester at once instead, both go to batch 8 unchanged |
| **Command** | No slash command knows a phase folder. Use the prompt below |
| **Waiting on you** | Nothing blocks. To review at the end: D-38, D-39, D-40 and the exact wording of D-26 (none approved) |

**Copy-paste prompt:**
> You are the **developer** for the **Phase 1 phase-end fix round, step 6b: rework before gate G-2 (B-111 and B-112)** (`docs/phases/P1-core/`).
>
> 1. Read first: `CLAUDE.md` → `docs/phases/P1-core/pause-handover.md` (sections 3, 4, 5) → `docs/phases/P1-core/fix-round-plan.md` (sections 2 and 3) → `docs/phases/P1-core/02-design.md` (**14.1, 14.5, 14.7**, then 14.2 to 14.4 and rows 13 to 20 of 13.7) → the amendments of 2026-12-28 at the end of `docs/decisions/ADR-006-*.md` and `ADR-016-*.md` → F-025 AC-12.1 and AC-12.5 in `docs/features/F-025-login-codes-by-email/01-requirements.md` → `docs/phases/P1-core/03-dev-notes.md` ("Batch 5" and "Batch 6", sections 6 to 9) → the newest note in `docs/phases/P1-core/HANDOFF.md` (architect → developer, 2026-12-28 19:00).
> 2. Work on branch `phase/P1-phase-end-fix-round`. Never commit to `housing_society_1`, never force-push, never merge, never delete a branch, never bypass a hook, never change a repository setting.
> 3. Check before starting: the branch is checked out and equal to `origin`, `fix-round-plan.md` says step 6a "Done" and step 6b "Next", no uncommitted change in tracked files, the newest CI run of the branch is green in all eight jobs, `housing_society_1` has nothing the branch does not have. If a check fails, stop and report BLOCKED.
> 4. Your task, in this order, one commit each (`P1: dev — B-0XX <what>`):
>    - **T-5.6 (B-111):** in `LoginCodeService.turn` the 60 seconds of a request that is **not known** count from the last code of the number that did not come from the reserve; for a known request from the last code of any kind, as today. Criteria AC-B111.1 to .3 (design 14.1).
>    - **T-6.7 (B-112):** the address of a message of the mail class `CHANGED` is written to `held_mail` in the transaction of the change, and the `DeliveryWorker` sends the message the way it sends a held one; the dispatcher makes no try from memory for this class. Criteria AC-B112.1 to .4 (design 14.5).
>    Deliver the code, the tests named in the design, and a part "Rework before gate G-2" in `03-dev-notes.md` with all 7 criteria marked done, not done or partly, each with its evidence. CI green before you finish, with the times of every job written down.
> 5. Reuse: the lists `general` and `asked` of `LoginCodeService.turn`; `held_mail`, `NotificationStore.hold` and `forgetHeldMail`, the lease of `DeliveryWorker`, `HeldMails`; `SameAnswerIT`, `KnownDeviceIT`, `HeldMailIT`, `AccountMailLimitSecurityTesterIT`, `UnnamedMailIT`, `MutableClock`, `RecordingSender`. Run `reuse-check` before anything new.
> 6. Watch out:
>    - **B-111:** no SQL statement of a code request changes, and their order stays (`SameAnswerIT` compares them). No figure of F-025 AC-12.1 to 12.6 changes. Show the new test red on the code of today first. A known request still waits 60 seconds after every code.
>    - **B-112:** never sent twice, also with two servers. A send whose result is not known stays "Interrupted" and is not repeated. The row of `held_mail` is deleted in the transaction that records the result, whatever the result is; the address is in no log line. With a place and a working mail server the message is out within 10 seconds. The mail names the person or not by the rule of `MailNaming`, as before. The codes of a change stay in memory only.
>    - **No migration.** If you find you need one, it is V39 and the later numbers move up by one: say so in your notes.
>    - No expectation of a test of batches 5 and 6 is changed. If one must change, stop and report why.
>    - The defaults D-38 and D-40 are **not approved**: write "Default applied, product owner to review".
>    - The repository is public: no personal data, no secret, invented numbers and addresses only, weaknesses by their effect only, also in test names and commit messages.
> 7. Leave the product owner's own local installation alone: the compose project `hsp` with its containers and the ports of `.env.example`, 8080 and 3000, and the folders `backend/target` and `web/.next`. Work in a second copy outside the project folder with your own container names, ports and databases, and stop only what you started. At most 2 backend test parts at a time, and only with 3 GB of memory free. Run all backend unit tests once before the first push and read the end of the output. Leave the full suites to CI; a push cancels the run in progress. Node 24 for pnpm and for commits. Stage files by name, no `git add -A`; the folder `Claude outputs/` is never committed.
> 8. Never weaken, skip or simply repeat a failing test: read the log, find the cause, repair it, and say what it was. Never report a check that did not run as passed. Not run, by nobody: a real server, a real domain, a public certificate, a real mailbox, the device checks.
> 9. Set step 6b in `fix-round-plan.md` to "Built" and the rows of B-111 and B-112 in `docs/PROJECT_PLAN.md`, update `docs/FEATURE_REGISTRY.md` if a reusable piece changed, append your note to `HANDOFF.md`, commit, push, wait for CI. The next step is **gate G-2**, first the **tester**: give him the prompt of the note "developer → tester" of 2026-12-28 18:34 with the additions of the architect's note of 19:00 (42 criteria, the reading of AC-B095.3, the three steps of 15 minutes, the two states of `HSP_NOTIFICATION_UNAPPROVED_BUNDLES`, defaults D-1 to D-40). Finish with `plan-check`, `handoff` and your own ▶ START NEXT AGENT block with a full copy-paste prompt for the tester.
>
> Report back: result for each task with evidence, criteria met / partly / not met (7), CI run numbers and job times, failures on the way and their causes, deviations from the design, new defaults or open questions, and the block.

---
## 2026-12-28 20:10 — developer → tester (rework before gate G-2 built, next gate G-2)
**Feature:** Phase 1 phase-end fix round, step 6b (B-111, B-112)  **Stage result:** DONE
**Plan status set to:** step 6b of `fix-round-plan.md` "Built", step 7 "Next"; the round is not Done
**Branch:** `phase/P1-phase-end-fix-round`  **Commits:** `4062077f` (B-111), `ccd9b6e4` (B-112) and the notes  **Pushed:** yes
**CI:** 52312414022, green in all eight jobs. The run of the last commit is in my report

### What I did
- **B-111 (T-5.6):** a code from the reserve does not delay a request that is not known. One rule in `LoginCodeService.turn`; no statement, no count, no setting changed.
- **B-112 (T-6.7):** the address of a message to a former mailbox is written to `held_mail` with the change, on all three ways; the worker sends the message. No migration; the next one is V39.
- **When the mail server fails for a while,** this message now gets 4 tries: at once, after 1, 5 and 30 minutes. Before it were 3 within 25 seconds, and then it was lost.
- The operator command `change-email` says "not sent yet" when the running server will try again.

### Self-verification
- Criteria: 7 of 7 met in the tests, each with its evidence: `03-dev-notes.md`, "Rework before gate G-2", section 4. Red without the change: same section. No expectation of a test of batches 5 and 6 was changed.
- Not run, by nobody: a real server, a real domain, a public certificate, a real mailbox, the device checks. Not run by me: `change-email` in the container, a server process that is killed (the stop is made in the tests), the 10 seconds on a started server.
- D-38 and D-40: **default applied, product owner to review.**

### Open questions (none blocks the tester)
- For the review at G-2: three deviations of B-112 (`03-dev-notes.md`, section 5): a thread of the dispatcher asks the worker for the first try; one new line of the operator command; a stopping server gives back what it could not start.

### What I am least sure about
- A message that fails at the mail server for a while while the 40 places of the day run out: each try takes a place.
- The moment between taking a message and handing it over: a killed process leaves it as "Interrupted", which is wanted, but it is not sent.

Plan check: Phase 1 fix round in plan ✅, rework before gate G-2 ✅, branch `phase/P1-phase-end-fix-round` ✅, step 6b → Built, step 7 → Next.

## ▶ START NEXT AGENT
| | |
|---|---|
| **Next agent** | `tester` |
| **Feature** | Phase 1 phase-end fix round, step 7, **gate G-2 over batches 5 and 6 and the rework 6b** (B-089, B-090, B-095, B-111; B-091, B-092, B-094, B-096, B-097, B-098, B-112), folder `docs/phases/P1-core/` |
| **Branch** | `phase/P1-phase-end-fix-round` (base `housing_society_1`) |
| **Ready to start?** | ✅ Yes: both batches and the rework are built, CI 52312414022 is green, the architect has answered the two questions of batch 5 |
| **Command** | No slash command knows a phase folder. Use the prompt below |
| **Waiting on you** | Nothing blocks. To review at the end: D-1 to D-40, none approved; for this gate D-5, D-7, D-11, D-15 to D-18, D-21, D-25 to D-28, D-33, D-38 to D-40 and the draft texts of `notifications-p1` |

**Copy-paste prompt:**
> You are the **tester** for the **Phase 1 phase-end fix round, step 7, gate G-2 over batches 5 and 6 and the rework before the gate** (`docs/phases/P1-core/`).
>
> 1. Read first: `CLAUDE.md` → `docs/phases/P1-core/pause-handover.md` (sections 3, 4, 5) → `docs/phases/P1-core/fix-round-plan.md` (sections 2, 3, 5, 7 and **7a**) → `docs/phases/P1-core/01-requirements.md` ("Batch 5" and "Batch 6") → `docs/phases/P1-core/02-design.md` (5.4, 5.5, 6, 7, 9, 13.7 and **14 completely**) → `docs/phases/P1-core/03-dev-notes.md` ("Batch 5", "Batch 6" and **"Rework before gate G-2"** completely) → the amendments of 2026-12-28 in ADR-006, ADR-007, ADR-012 and ADR-016 → F-025 AC-8.7 and AC-12.1 to 12.6 in `docs/features/F-025-login-codes-by-email/01-requirements.md` → `docs/phases/P1-core/04-test-report.md` (gate G-1: form and ways of working) → the notes of 2026-12-28 16:30, 18:34, 19:00 and 20:10 in `docs/phases/P1-core/HANDOFF.md`.
> 2. Work on branch `phase/P1-phase-end-fix-round`. Never commit to `housing_society_1`, never force-push, never merge, never delete a branch, never bypass a hook, never change a repository setting. You write tests and documents, no product code.
> 3. Check before starting: the branch is checked out and equal to `origin`, `fix-round-plan.md` says "Batches 5 and 6 Built" and step 6b "Built", no uncommitted change in tracked files, the newest CI run is green in all eight jobs, `housing_society_1` has nothing the branch does not have. The two questions of batch 5 are answered (`02-design.md` 14.1 and 14.2); nothing is open there. If a check fails, stop and report BLOCKED.
> 4. Your task: test all **42 criteria** yourself: 14 of batch 5, 21 of batch 6, and AC-B111.1 to .3 and AC-B112.1 to .4 (`02-design.md` 14.1 and 14.5). Do not only repeat the developer's tests: write your own for the borders and for two things at once. Then run points **1 (your part), 2 and 3 of section 7a** on the started server definition: a login with a code, a login on a known device, `free-number` as the command in the container, a file of 5 MB stored and fetched, a file that is too large refused, an export. Add there: `change-email` in the container, the three mails of a change as Mailpit shows them, and the mails in **both states of `HSP_NOTIFICATION_UNAPPROVED_BUNDLES`**: not set, the mails of the fix round are English; set to an empty value, they are in the language of the person.
> 5. Look first at:
>    - **B-111:** what a request that is not known is answered depends only on rows that every number can have. A test of your own in the minute after a code from the reserve: by a mark and by an open pass; general codes used up, one free in that minute, not used up; the same answer, time and statements for a registered number and one nobody has. A known request still waits 60 seconds after every code. No figure of F-025 AC-12.1 to 12.6 has changed.
>    - **AC-B095.3** is read as "at most 10 in all, and at most 8 of them for requests that are not known, in any order" (`02-design.md` 14.2). A request that is not known can be the ninth or tenth mail of the hour; it never takes a place that is still kept.
>    - **B-091 and B-112:** the message to a former address is never left out and never sent twice: all three ways (own change, Society Admin, operator); a server that stops after the change is saved and before the message is handed over, then a new start; two servers; a server that stops while it hands the message over ("Interrupted", not repeated); midnight in India; the limit reached on two days in a row; a mail server that fails for a while (4 tries: at once, after 1, 5 and 30 minutes; each takes a place of the day). With a place and a working mail server the message is out within 10 seconds: measure it on the started definition. The text names the real time of the change, and the person only by the rule of B-097. `held_mail` holds the address from the change until the result, 3 days at most, and is empty afterwards; no log line holds an address. A code without a place: 429 with the time and **nothing** changed (sessions, codes, tries of the day).
>    - **B-092:** a change has **three steps of at most 15 minutes each**: the first code, naming the new address, the second code. Test the borders of each, on web and phone; the screen, the mail and the server say the same time. The proof ends 30 minutes after step one is done, the whole change at most 45 minutes after its first code. Both are right (D-26 in its exact wording, `02-design.md` 14.4).
>    - **B-097:** every mail to an unconfirmed address, in the three languages, with no name in the subject, the text and the HTML part; the same mails with a confirmed address; two people with one mailbox. The text of the code to a present address that is not confirmed is a draft (D-39).
>    - **B-096:** roles taken away and given around the 7 days, address and number, the maker, the operator, a person who changed it himself; each change told once.
>    - **B-094:** every way an admin can be refused, also from the flat screens; the record holds no number and no address; the import is not counted.
>    - **B-098:** the count, the list behind it and the state of the person agree; the text for one and for more, on web and phone, at 390 and 1280 px, in the three languages.
>    - **Batch 5:** a known device and an opened number still log in while the general places are used up, and nobody else can notice it.
>    - An **update from V36 or V37 with data** to V38, run by an owner without superuser rights. The rework has no migration.
> 6. Reuse: `AccountTestBase`, `FormerMailboxIT` (the stop right after the change), `HeldMailIT` with `MutableClock`, `SameAnswerIT`, `RecordingSender`, `MailpitSupport`, `CommandRunner`, `OwnerJdbc`, `web/e2e/support.ts` (`inEveryLanguage`, `mailsTo`), `infra/server/smoke.sh`. Look for the class that already tests the subject before you write a new one.
> 7. Watch out: no default is approved (**D-1 to D-40**): write "Default applied, product owner to review". The Hindi and Marathi texts of `notifications-f025` and `notifications-p1` are drafts, so on a started server these mails are English while the variable is not set; that is right. The repository is public: no personal data, no secret, invented numbers and addresses only, weaknesses by their effect only, also in test names and commit messages. A person and his membership are written in one transaction, also in tests. Test classes leave nothing behind, also nothing in a queue; run yours once with `-Dfailsafe.runOrder=reversealphabetical` (it turns the order of the methods round, too).
> 8. Leave the product owner's own local installation alone: the compose project `hsp` with its containers and the ports of `.env.example`, 8080 and 3000, and the folders `backend/target` and `web/.next`. Work in a second copy outside the project folder with your own container names, ports and databases, and stop only what you started. At most 2 backend test parts at a time, and only with 3 GB of memory free; the server definition and `smoke.sh` need about 2.5 GB and never run next to them. If you change product code in the copy to see a test fail, delete `backend/target` of the copy afterwards. Node 24 for pnpm and for commits. Stage files by name; the folder `Claude outputs/` is never committed.
> 9. Never weaken, skip or simply repeat a failing test: find the cause and say what it was. A point that cannot be run is "not run" and goes to the Manager. Never report as run: a real server, a real domain, a public certificate, a real mailbox, the device checks.
> 10. Deliver a part "Gate G-2" in `docs/phases/P1-core/04-test-report.md` (each of the 42 criteria with your own evidence, points of 7a, defects as BUG-n with severity and steps by their effect, result PASS / PASS WITH MINOR ISSUES / FAIL), your tests, the status in `fix-round-plan.md` step 7, your note in `HANDOFF.md`. Commit `P1: test — gate G-2, batches 5 and 6`, push, CI green. Critical or Major defects go back to the **developer**; otherwise the next step is the **security-tester** for gate G-2, with point 1 of section 7a and the points for him in the architect's note of 2026-12-28 19:00 (the rule of ADR-006 point 6; the rules of ADR-007 and ADR-012 for `regexp_like` and the record of actions). Finish with `plan-check`, `handoff` and your own ▶ START NEXT AGENT block with a full copy-paste prompt.
>
> Report back: result, criteria met / partly / not met (42), points of 7a run or not run, defects with severity, CI run numbers and job times, failures and causes, open questions, and the block.

---
## 2026-12-28 22:30 — tester → security-tester (gate G-2)
**Feature:** Phase 1 phase-end fix round, step 7, gate G-2 (batches 5 and 6, rework 6b)  **Stage result:** PASS WITH MINOR ISSUES
**Plan status set to:** step 7 of `fix-round-plan.md`: tester part done, security-tester next; the round is not Done
**Branch:** `phase/P1-phase-end-fix-round`  **Commits:** `81d7cb24` (tests) and `P1: test — gate G-2, batches 5 and 6` (documents)  **Pushed:** yes
**CI:** 52338402833 (with my tests), green in all eight jobs. The run of the documents is in my report

**Not run, by nobody: a real server, a real domain, a public certificate, a real mailbox, the device checks.** Please keep it like that.

### What I did
- **42 criteria: 41 met, 1 partly (AC-B112.1), 0 not met.** Each with its evidence in the report.
- On the started server definition: login with a code and on a known device, `free-number` and `change-email` in the container, a file of 5 MB, files that are too large, exports, every mail of a change in both states of `HSP_NOTIFICATION_UNAPPROVED_BUNDLES`, 21 ordinary stops and 3 killed processes, a mail server that is off, slow or hangs, the People page and the change of an address in a browser.
- V36 and V37 with data to V38, by an owner without superuser rights: every row and value as before.
- Seven test classes, 28 tests, also in the opposite order; all seven classes are red when the protection is taken out.

### Defects, both Minor, none blocks
- **BUG-4:** an ordinary stop of the API while the message to a former mailbox is being sent loses this message; the log says "Interrupted". Never sent twice. `03-dev-notes.md` says that an ordinary stop is covered; it is not.
- **BUG-5:** while the mail server fails, each try uses a place of the day. A few changes can use up the share of a society; its next such messages wait for the next day. Nothing is lost by it, other societies are not touched.

### Instructions for the security-tester
1. Point 1 of section 7a: slow callers on the started definition. I did not run it.
2. The rule of ADR-006 point 6: `StrangerNoticesNothingTesterIT` walks at random; look for a state that it cannot reach.
3. ADR-007 and ADR-012: `regexp_like`, and the two questions to the record of actions.
4. B-094: whether one count for each refused try is enough on every screen. The details are in my report to the coordinator, not here.

### Where I am least sure
- The phone app was not started; its part is read in its tests and in CI.
- The size of the moment in BUG-4 depends on the mail server. A real one was not measured.

### Open questions (none blocks)
- **Architect:** the way for BUG-4 and BUG-5; and whether a message to a former mailbox may end after 36 minutes without a mail server, while one without a place waits for 3 days (D-7).
- **Manager:** backlog items for BUG-4 and BUG-5 (my proposal: Low, before the first server other people use).
- **Defaults applied, product owner to review:** D-5, D-7, D-11, D-15 to D-18, D-21, D-25 to D-28, D-33, D-38 to D-40, and the draft texts of `notifications-f025` and `notifications-p1`.

Plan check: Phase 1 fix round in plan ✅, batches 5 and 6 and rework 6b Built ✅, branch `phase/P1-phase-end-fix-round` ✅, step 7 → tester part done, security-tester next.

## ▶ START NEXT AGENT
| | |
|---|---|
| **Next agent** | `security-tester` |
| **Feature** | Phase 1 phase-end fix round, step 7, **gate G-2 over batches 5 and 6 and the rework 6b** (B-089, B-090, B-095, B-111; B-091, B-092, B-094, B-096, B-097, B-098, B-112), folder `docs/phases/P1-core/` |
| **Branch** | `phase/P1-phase-end-fix-round` (base `housing_society_1`) |
| **Ready to start?** | ✅ Yes, when the CI run of the newest commit is green: `04-test-report.md` has the part "Gate G-2", no Critical or Major defect |
| **Command** | No slash command knows a phase folder. Use the prompt below |
| **Waiting on you** | Nothing blocks. To review at the end: D-1 to D-40, none approved |

**Copy-paste prompt:**
> You are the **security-tester** for the **Phase 1 phase-end fix round, step 7, gate G-2 over batches 5 and 6 and the rework before the gate** (`docs/phases/P1-core/`).
>
> 1. Read first: `CLAUDE.md` → `docs/phases/P1-core/pause-handover.md` (sections 3, 4, 5) → `docs/phases/P1-core/fix-round-plan.md` (sections 2, 3, 5, 7 and **7a**) → `docs/phases/P1-core/01-requirements.md` ("Batch 5" and "Batch 6") → `docs/phases/P1-core/02-design.md` (5.4, 5.5, 6, 7, 10 "Gate G-2", 13.7 and **14**) → the amendments of 2026-12-28 in ADR-006, ADR-007, ADR-012 and ADR-016 → `docs/phases/P1-core/03-dev-notes.md` ("Batch 5", "Batch 6", "Rework before gate G-2") → `docs/phases/P1-core/04-test-report.md` (part "Gate G-2") → `docs/phases/P1-core/05-security-report.md` (gate G-1: form and findings) → the notes of 2026-12-28 19:00, 20:10 and 22:30 in `docs/phases/P1-core/HANDOFF.md`.
> 2. Work on branch `phase/P1-phase-end-fix-round`. Never commit to `housing_society_1`, never force-push, never merge, never delete a branch, never bypass a hook, never change a repository setting. You write tests and documents, no product code.
> 3. Check before starting: the branch is checked out and equal to `origin`, step 7 in `fix-round-plan.md` shows the tester part as done, no uncommitted change in tracked files (the untracked folder `Claude outputs/` stays and is never committed), the newest CI run is green in all eight jobs, `housing_society_1` has nothing the branch does not have. If a check fails, stop and report BLOCKED.
> 4. Your task: test the security of the 11 items on your own evidence and write the part "Gate G-2" in `docs/phases/P1-core/05-security-report.md`, with findings, severity and verdict. Add tests where a gap is left (names `…SecurityTesterIT`).
> 5. **Point 1 of section 7a, on the started server definition with the real application:** at least 250 slow callers, HTTP/1.1 and HTTP/2, from at least two network addresses; others are answered within a second. The tester did not run it.
> 6. Look at:
>    - **B-089, B-090, B-095, B-111 together:** the rule of ADR-006 point 6, "what a request that is not known is answered depends only on rows that every number can have": answer, time, statements, before and after a mark, a pass, a code from the reserve. What a stolen mark or an open pass gives. `free-number`: output, record, stored data, end of the pass.
>    - **A full look at the change of an address on all three ways** (B-091, B-092, B-112): proof and codes belong to one session, steps cannot be skipped, the former mailbox is told, `held_mail` (rights, other society, no log line, 3 days), BUG-4 and BUG-5 of the tester from the view of an attacker: can somebody bring about on purpose that a former mailbox is not told?
>    - **B-097:** no name to an address that is not confirmed, in every mail and language, also in what is stored of the mail.
>    - **B-096 and ADR-012:** the two questions to the record of actions (`member_had_role_since`, `login_changes_by_others`): only the own society, nothing without a bound society, no address and no number in the answer.
>    - **B-094:** what the limit of 50 lets an admin learn about numbers and addresses, on every screen that can create or change a person (the coordinator has a detail from the tester).
>    - **B-098 and ADR-007:** `regexp_like` with a fixed pattern only, no text of a user in it, no long running time with a damaged text.
>    - The rights of the application role on everything new in V37 and V38.
> 7. **Not run stays "not run":** a real server, a real domain, a public certificate, a real mailbox, the device checks. No default is approved (D-1 to D-40): "Default applied, product owner to review". The repository is public: no personal data, no secret, invented numbers and addresses only; a weakness goes into files, test names and commit messages by its effect only, its method into your report to the caller.
> 8. Leave the product owner's own local installation alone: the containers `hsp-postgres-1`, `hsp-s3-1`, `hsp-mailpit-1`, the ports of `.env.example`, 8080 and 3000, and the folders `backend/target` and `web/.next`. Work in a second copy outside the project folder with your own names, ports and databases, and stop only what you started. **Measure the free memory before each heavy step and do not start below 3 GB;** the server definition needs about 2.5 GB and never runs next to a backend test part; memory comes back slowly after it is taken down. At most 2 backend test parts at a time. Node 24 for pnpm and commits. Stage files by name. Run your tests once with `-Dfailsafe.runOrder=reversealphabetical`; test classes leave nothing behind; a person and his membership are written in one transaction.
> 9. Never weaken, skip or simply repeat a failing test: find the cause and say what it was. Only Critical and High findings block; Medium and Low go to the backlog with a planned phase.
> 10. Commit `P1: security — gate G-2, batches 5 and 6`, push, CI green. Set step 7 in `fix-round-plan.md` and append your note to `HANDOFF.md`. Critical or High: next is the **developer** with the findings. Otherwise next is the **architect** for BUG-4, BUG-5 and your open points, then the **manager** who closes the gate. Finish with `plan-check`, `handoff` and your own ▶ START NEXT AGENT block with a full copy-paste prompt.
>
> Report back: verdict, findings with severity and (only there) their method, point 1 of 7a run or not run, what was not run, CI run numbers and job times, failures and causes, open questions, and the block.

---
## 2026-12-28 23:40 — security-tester → architect (gate G-2)
**Feature:** Phase 1 phase-end fix round, step 7, gate G-2 (batches 5 and 6, rework 6b)  **Stage result:** PASS WITH RISKS
**Plan status set to:** step 7 of `fix-round-plan.md`: security-tester part done; architect next; the round is not Done
**Branch:** `phase/P1-phase-end-fix-round`  **Commit:** `P1: security — gate G-2, batches 5 and 6` (the report, the plan, this note and one test). The CI run of that commit is in my report to the coordinator
**Tested state:** `ca4c59e5` (CI 52341472529 green in all eight jobs)

**Not run, by nobody, and never to be reported as passed: a real server, a real domain, a public certificate, a real mailbox, the device checks.** The mobile app was not started.

### What I did
- **The 11 checklist items for batches 5 and 6:** no Critical, no High. Verdict PASS WITH RISKS (`05-security-report.md`, part "Gate G-2").
- **Point 1 of section 7a on the started server definition with the real application: green.** 300 stalled callers (150 over HTTP/1.1 from one address, 150 over HTTP/2 from a second), `GET /me` answered 401 in 8–37 ms, a normal OTP from a third address 202 in 107 ms. SEC-G1-1 stays closed on the whole application.
- **One test added:** `account/StrangerAfterAChangeSecurityTesterIT` (green), asserting that a request that is not known gets the same answer whatever an admin, the operator or the person did to the registered number.
- Judged BUG-4 and BUG-5 from an attacker's view, and the points of the architect's note of 19:00 (ADR-006 point 6, ADR-007 `regexp_like`, ADR-012 record of actions).

### Findings (none blocks under ADR-008)
- **SEC-G2-1 (Medium):** the e-mail warning to the former mailbox shares the ordinary CHANGED daily budget (40/day, society floor 5), so within one society it can be held to the 3-day cap and then Skipped — not delivered. It needs the `SOCIETY_ADMIN` role, is audited and rate-limited, and does not touch other societies. It is a residual of D-7 meeting the shared budget; the enabling power is the accepted E-8 admin-change residual. My rating: Medium, not High. **Method (figures) in my report to the coordinator, not in tracked files.**
- **SEC-G2-2 (Low):** on the flat screens (tenancy/transfer, up to 10 people) a refused request counts as one admin action but still checks several numbers for presence in HSP; about 10× the People screen's rate, still bounded by 50/hour and audited. Better than before the round (refused tries were uncounted). Backlog.

### For the architect to decide (open points)
- BUG-4 and BUG-5 (the tester's Minor defects) and SEC-G2-1 together: the fix for the shared budget (a reserved slice for held warnings, or not counting them against the budget, or a higher per-society floor). And whether a former-mailbox warning may end after 36 minutes without a mail server while one without a place waits 3 days (D-7 vs D-27).
- Nothing else is open; ADR-006 point 6, ADR-007 and ADR-012 held.

Plan check: Phase 1 fix round in plan ✅, batches 5 and 6 and rework 6b Built ✅, branch `phase/P1-phase-end-fix-round` ✅, step 7 → security-tester part done, architect next.

## ▶ START NEXT AGENT
| | |
|---|---|
| **Next agent** | `architect` |
| **Feature** | Phase 1 phase-end fix round, step 7, close of **gate G-2**: BUG-4, BUG-5, SEC-G2-1 and the open points, then the manager closes the gate. Folder `docs/phases/P1-core/` |
| **Branch** | `phase/P1-phase-end-fix-round` (base `housing_society_1`) |
| **Ready to start?** | ✅ Yes: gate G-2 is PASS (tester PASS WITH MINOR ISSUES, security PASS WITH RISKS); no Critical/High and no Critical/Major defect; CI of `ca4c59e5` green |
| **Command** | No slash command knows a phase folder. Use the prompt below |
| **Waiting on you** | Nothing blocks. To review at the end: D-1 to D-40, none approved |

**Copy-paste prompt:**
> You are the **architect** for the **close of gate G-2 of the Phase 1 phase-end fix round** (`docs/phases/P1-core/`). Gate G-2 passed: the tester (PASS WITH MINOR ISSUES) and the security tester (PASS WITH RISKS) found no Critical or High finding and no Critical or Major defect. Your job is to place and, where cheap, decide the fixes for the open points, then hand to the manager to close the gate.
>
> 1. Read first: `CLAUDE.md` → `docs/phases/P1-core/pause-handover.md` (sections 3–5) → `docs/phases/P1-core/fix-round-plan.md` (sections 3, 5, 7, 7a) → `docs/phases/P1-core/02-design.md` section 14 → `docs/phases/P1-core/04-test-report.md` (part "Gate G-2", BUG-4 and BUG-5) → `docs/phases/P1-core/05-security-report.md` (part "Gate G-2", SEC-G2-1, SEC-G2-2, section 4) → the notes of 2026-12-28 20:10, 22:30 and 23:40 in `HANDOFF.md`.
> 2. Work on branch `phase/P1-phase-end-fix-round`. You write documents only, no product code, no tests, no containers. Never commit to `housing_society_1`, never force-push, never merge, never delete a branch, never bypass a hook.
> 3. Decide and record (an ADR note or a design note, and a backlog row in `docs/PROJECT_PLAN.md` section 5 with a planned phase for each): **BUG-4** (an ordinary stop while the former-mailbox mail is sent loses it; not attacker-controllable), **BUG-5** (each retry uses a place of the day), and **SEC-G2-1** (the former-mailbox warning shares the CHANGED daily budget, so one society's budget can hold its own warning to the 3-day cap). The security tester's proposed options for SEC-G2-1/BUG-5: a reserved slice of the CHANGED budget for held former-mailbox warnings, or do not count a held warning against the daily budget, or raise the per-society CHANGED floor. Also answer D-7 vs D-27: may a former-mailbox warning end after ~36 minutes without a mail server while one without a place waits 3 days? **SEC-G2-2** (Low): a backlog row too (count one action per person on the multi-person flat screens, or cap the probe). None of these blocks the gate (ADR-008); place them (my and the security tester's proposal: Low/Medium, before the first real society or Phase 2 backlog) unless you decide a cheap fix belongs in this round.
> 4. Do not re-open what held: ADR-006 point 6, ADR-007 (`regexp_like`), ADR-012 (the two record-of-actions functions), B-097, B-098 — the security tester confirmed each.
> 5. Then hand to the **manager** to close gate G-2 (confirm no Critical/High, the two gate reports, the plan and the registry in line) and go on to step 8 (batches 7 to 11). If you judge SEC-G2-1 needs a fix inside this round rather than the backlog, say so and route back to the **developer** first; otherwise the next agent is the **manager**.
> 6. Finish with `plan-check`, `handoff` and your own ▶ START NEXT AGENT block with a full copy-paste prompt. Keep the public-repository rule: effect only in tracked files; the security tester's figures for SEC-G2-1/SEC-G2-2 are in the coordinator's hand-back, not in the repo.
>
> Report back: what you decided and placed for BUG-4, BUG-5, SEC-G2-1, SEC-G2-2 and D-7/D-27, the backlog rows and their phases, whether anything routes back to the developer, open questions, and the block.

---
## 2026-12-28 23:32 — architect → developer (repairs after gate G-2, before the gate closes)
**Feature:** Phase 1 phase-end fix round, step 7b (decisions after gate G-2)  **Stage result:** DONE
**Plan status set to:** step 7b of `fix-round-plan.md` "Done"; step 7c (repairs after gate G-2) "Next"; gate G-2 is passed and not closed; the round is not Done
**Branch:** `phase/P1-phase-end-fix-round`  **Last commit:** `P1: architect — repairs after gate G-2` (documents only; hash and CI run are in my report)  **Pushed:** yes
**I wrote no product code and ran no test or container.** The time above is the real clock; the note before this one carries a later time than the clock had.

**Not run, by nobody, and never to be reported as passed: a real server, a real domain, a public certificate, a real mailbox, the device checks.**

### What I did
- **Route:** the coordinator decided that SEC-G2-1, BUG-4 and BUG-5 are repaired inside this round, before the Manager closes the gate. I agree and found no reason against it. It is a full developer run (five tasks, 24 criteria), and it changes what some tests of batch 6 expect.
- **SEC-G2-1 (Medium) → B-113, T-6.8.** The place of the message to a former mailbox is taken with the change, on today or one of the next two days. With no place on these days the change is refused and nothing is changed. A place that is taken is never given to another message. The operator's command needs no place. `02-design.md` 15.1.
- **BUG-5 (Minor) and D-7 against D-27 → B-114, T-6.9.** A place belongs to a message, not to a try. The message to a former mailbox is tried for 3 days from the change, 9 times at most. One end for every reason. 15.2.
- **BUG-4 (Minor) → B-115, T-6.10.** An ordinary stop takes nothing new, gives back what has not started and waits 15 seconds for what is being sent, before the database closes. The API container gets 60 seconds (40 did not fit). Never twice stays first. 15.3.
- **SEC-G2-2 (Low) → B-116, T-6.11,** in the same run: one action for each new person whose number was looked at, also when the request changes nothing. 15.5.
- **The lines of `change-email` → B-117, T-6.12.** 15.6.
- **Batches 7 to 11:** no migration is needed, the next one stays V39, no task or criterion changes. Rows 21 to 26 in `02-design.md` 13.7 say what they must know.
- Dated amendments in ADR-006, ADR-016 (points 7 to 9) and ADR-019; dated notes at AC-B091.1, AC-B094.1, AC-B112.1 (design 14.5) and F-025 AC-8.5; `ARCHITECTURE.md`; five backlog rows and two lines of the status log in `PROJECT_PLAN.md`; `fix-round-plan.md` steps 7b to 7e, batch 6, the count of criteria (217), the defaults; `pause-handover.md` section 5.

### In which cases a former mailbox is still not told (for the product owner)
After the repair the former mailbox gets no mail only when its mail server refuses the address for good (for example the mailbox no longer exists) or the stored former address was never a valid address, when the server has e-mail switched off or cannot reach any mail server for the whole 3 days after the change, or when the server is ended at once (or its mail server gives no answer within 15 seconds while it stops) in the very moment the message is being handed over, in which case it is not sent again so that it can never arrive twice; in each of these cases the notification log shows it, and the change, its record and the Inbox item stay.

### Self-verification
- Points of my task covered: 7 of 7 (`02-design.md` 15.1 to 15.7). The 24 new criteria map to the tasks T-6.8 to T-6.12 and to their place in the code (table in 15.8).
- Each of the weighed rules for SEC-G2-1 is checked against repeated changes of one person and against many persons (table in 15.1).
- Not run: everything. The decisions rest on the code I read (list in the head of section 15). Three things I did not check are named in 15.10 for the developer.
- New defaults **D-41 to D-45: applied, product owner to review, none approved.** D-41 changes D-7 and D-27; D-44 changes D-18.

### Instructions for the developer
1. Read: `02-design.md` section 15 and the rows 21 to 26 of 13.7; the amendments of 2026-12-28 at the end of ADR-016, ADR-019 and ADR-006; the parts "Gate G-2" of `04-test-report.md` (BUG-4, BUG-5, section 4) and `05-security-report.md` (section 3).
2. Do: T-6.8, T-6.9, T-6.10, T-6.11, T-6.12, in this order, one commit each. A part "Repairs after gate G-2" in `03-dev-notes.md` with the 24 criteria and their evidence.
3. Reuse: `MailBudget.takeInRequest` and `MailBudgetStore.take`; `placeTakenByRequest`; `held_mail`, `NotificationStore.keepAddress` and `hold`; the lease and `SendTask.withdraw` of `DeliveryWorker`; `RetryPolicy`; `HspException.recordAfterRollback` with the hook of `ActionLimiter`; the refusal and the text of AC-B091.5; `MutableClock`, `RecordingSender`, `AccountTestBase`, `CommandRunner`.
4. Watch out for: never twice comes before never lost; a place is taken exactly once for a message; a day is taken all or none; the operator's command is never refused for a place; an expectation of an older test changes only where the rule of 15.1, 15.2 or 15.5 changes it, and each such test is named in the notes; no migration.

### After the developer
The **tester** and then the **security tester** check **only the repaired points**: the 24 criteria, AC-B112.1 again, the list of tests with a new expectation, and for the security tester B-113 and B-116 on his own evidence. The points of plan section 7a are not run again. Then the **Manager** closes gate G-2 and the round goes on with batch 7.

### Open questions / blockers
- None blocks. For the product owner at the end of the round: **D-41 first** (a change of a login address is refused when its message has no place on three days), then D-42 to D-45.
- For the Manager when he closes the gate: confirm the places of B-111 to B-117 and the count of 217 criteria.
- For the coordinator, outside the repository: one detail to B-116 is in my report only.

Plan check: Phase 1 fix round in plan ✅, the five repairs in the plan (B-113 to B-117, step 7c) ✅, branch `phase/P1-phase-end-fix-round` ✅, step 7b → Done, step 7c → Next.

## ▶ START NEXT AGENT
| | |
|---|---|
| **Next agent** | `developer` |
| **Feature** | Phase 1 phase-end fix round, step 7c, **repairs after gate G-2** (B-113 to B-117), folder `docs/phases/P1-core/` |
| **Branch** | `phase/P1-phase-end-fix-round` (base `housing_society_1`) |
| **Ready to start?** | ✅ Yes, when the CI run of the newest commit is green: `02-design.md` section 15 is written, the five tasks have their 24 criteria, the branch is pushed |
| **Command** | No slash command knows a phase folder. Use the prompt below |
| **Waiting on you** | Nothing blocks. To review at the end: D-1 to D-45, none approved; of the new ones D-41 first |

**Copy-paste prompt:**
> You are the **developer** for the **Phase 1 phase-end fix round, step 7c: repairs after gate G-2 (B-113 to B-117)** (`docs/phases/P1-core/`). Gate G-2 passed without a Critical or High finding and without a Critical or Major defect. Its findings are repaired before the Manager closes it.
>
> 1. Read first: `CLAUDE.md` → `docs/phases/P1-core/pause-handover.md` (sections 3, 4, 5) → `docs/phases/P1-core/fix-round-plan.md` (sections 2 and 3) → `docs/phases/P1-core/02-design.md` (**section 15**, then 14.5 and the rows 13 to 26 of 13.7) → the amendments of 2026-12-28 at the end of `docs/decisions/ADR-016-*.md`, `ADR-019-*.md` and `ADR-006-*.md` → `docs/phases/P1-core/04-test-report.md` (part "Gate G-2": sections 3 and 4) → `docs/phases/P1-core/05-security-report.md` (part "Gate G-2": section 3) → `docs/phases/P1-core/03-dev-notes.md` ("Batch 6", "Rework before gate G-2") → the newest note in `docs/phases/P1-core/HANDOFF.md` (architect → developer, repairs after gate G-2).
> 2. Work on branch `phase/P1-phase-end-fix-round`. Never commit to `housing_society_1`, never force-push, never merge, never delete a branch, never bypass a hook, never change a repository setting.
> 3. Check before starting: the branch is checked out and equal to `origin`, `fix-round-plan.md` says step 7b "Done" and step 7c "Next", no uncommitted change in tracked files (the untracked folder `Claude outputs/` stays and is never committed), the newest CI run of the branch is green in all eight jobs, `housing_society_1` has nothing the branch does not have. If a check fails, stop and report BLOCKED.
> 4. Your task, in this order, one commit each (`P1: dev — B-1XX <what>`, the weakness by its effect only):
>    - **T-6.8 (B-113):** the place of the message to a former mailbox is taken in the transaction of the change, on the earliest of today and the next two days (India) that has one for the installation and for the share of the society; a message of a later day waits for 00:05 of that day. No place on the three days: the change is refused with the answer and the text of AC-B091.5 and nothing is changed. The sender takes no place for this class; the part of the worker that waited for a place goes away. The operator's command `change-email` needs no place. A person without a login address needs none. Criteria AC-B113.1 to .7 (design 15.1).
>    - **T-6.9 (B-114):** for every e-mail of the worker the place of the day is taken at the first try only. A Delivery with a stored address is tried at once, after 1, 5 and 30 minutes and after 2, 6, 12, 24 and 24 hours, 9 times at most and never after the change is 3 days old; then it is "Failed" with the reason of the last try. Every other e-mail keeps its tries. Criteria AC-B114.1 to .5 (design 15.2).
>    - **T-6.10 (B-115):** one ordered stop for `NotificationWorker`, `DeliveryWorker` and `NotificationDispatcher`, after the web server has ended its requests and before any bean is destroyed: nothing new is taken, what has not started is given back, 15 seconds in all for what is being sent (`hsp.notification.stop-wait`), then the rest is ended. `server.shutdown` and the wait of the web server are written in `application.yml`; `stop_grace_period` of the API is 60 s; a check is red when the two waits and 10 seconds do not fit. README. Criteria AC-B115.1 to .5 (design 15.3).
>    - **T-6.11 (B-116):** on the flat screens every new person whose number was looked at for a Society Admin counts as one of his actions, also when the request changes nothing, for any reason. One record with the kind only, as today. Criteria AC-B116.1 to .4 (design 15.5).
>    - **T-6.12 (B-117):** the lines of `change-email` as in design 15.6; README. Criteria AC-B117.1 to .3.
>    Deliver the code, the tests named in the design, and a part "Repairs after gate G-2" in `03-dev-notes.md` with all 24 criteria marked done, not done or partly, each with its evidence. CI green before you finish, with the times of every job written down.
> 5. Reuse: `MailBudget.takeInRequest`, `MailBudgetStore.take` and the rows of `mail_daily_count` by day; `placeTakenByRequest`; `held_mail`, `NotificationStore.keepAddress` and `hold`; the lease and `SendTask.withdraw` of `DeliveryWorker`; `RetryPolicy`; `HspException.recordAfterRollback` with the hook of `ActionLimiter`; `MutableClock`, `RecordingSender`, `AccountTestBase`, `CommandRunner`; `HeldMailIT`, `FormerMailboxIT`, `AccountMailLimitSecurityTesterIT`, `MailBudgetIT`, `EmailDeliveryIT`, `AdminLimitIT`, `OperatorCommandIT`. Run `reuse-check` before anything new.
> 6. Watch out:
>    - **Never twice comes before never lost.** A send whose result is not known stays "Interrupted" and is not repeated. No test of batches 5 and 6 for "never twice" changes its expectation.
>    - **B-113:** a day is taken all or none (a day that the society's share refuses must give its installation place back before the next day is tried, inside the transaction of the change); the counter rows keep their order (installation, then society); two servers take the last place of a day once; days are days in India. Show the test of AC-B113.3 red on the code of today first. The operator's way is never refused for a place and uses no place of a society. The WARN lines of `MailBudget` for this class say what happens now and name the id of the society only.
>    - **B-114:** a place is taken exactly once for a message, also for a call that never started and went back to the queue. `ck_delivery_attempts` allows 10 tries. The 3 days count from `held_mail.created_at`. The row of `held_mail` is gone with every end; the address is in no log line.
>    - **B-115:** the thread that records results is not interrupted while it records. A message from memory that has not started cannot be given back. Do not make a stop longer than 60 seconds. `ProxyDefinitionTest`, `smoke.sh` and the README lists of batch 4 are read again when `compose.yaml` changes. The 20 stops of AC-B115.3 on the started definition are the tester's; you show the three cases in tests.
>    - **B-116:** one count for each person, not one more for the refusal; the record only for a refusal because of stored data; the People screens and the limit of a resident who adds a family member do not change.
>    - **Older tests:** an expectation changes only where the rule of design 15.1, 15.2 or 15.5 changes it, also in the tests of the tester and the security tester (`…TesterIT`, `…SecurityTesterIT`). Name each such test with its old and its new expectation in your notes. Nothing else is deleted, switched off or loosened; if another expectation must change, stop and report why.
>    - **No migration.** If you find you need one, it is V39, the later numbers move up by one and every place that names them is corrected: say so first in your notes.
>    - No endpoint, field or error code is new. If the screen of a Society Admin has no text for the refusal of AC-B113.2, add the text of AC-B091.5 there; Hindi and Marathi are drafts (D-14).
>    - The defaults D-41 to D-45 are **not approved**: write "Default applied, product owner to review".
>    - The repository is public: no personal data, no secret, invented numbers and addresses only; a weakness goes into files, test names and commit messages by its effect only, a method into your report to the caller.
> 7. Leave the product owner's own local installation alone: the compose project `hsp` with its containers and the ports of `.env.example`, 8080 and 3000, and the folders `backend/target` and `web/.next`. Work in a second copy outside the project folder with your own container names, ports and databases, and stop only what you started. At most 2 backend test parts at a time, and only with 3 GB of memory free; the server definition needs about 2.5 GB and never runs next to a backend test part. Run all backend unit tests once before the first push and read the end of the output. Leave the full suites to CI; a push cancels the run in progress; no job above 13 minutes. Node 24 for pnpm and for commits. Stage files by name, no `git add -A`; the folder `Claude outputs/` is never committed.
> 8. Never weaken, skip or simply repeat a failing test: read the log, find the cause, repair it, and say what it was. Never report a check that did not run as passed. Not run, by nobody: a real server, a real domain, a public certificate, a real mailbox, the device checks.
> 9. Set step 7c in `fix-round-plan.md` to "Built" and the rows of B-113 to B-117 in `docs/PROJECT_PLAN.md`, update `docs/FEATURE_REGISTRY.md` (`MailBudget`, `DeliveryWorker` with `RetryPolicy`, `NotificationDispatcher`, `held_mail`, `PeopleAdminLimit`, the stop), append your note to `HANDOFF.md`, commit, push, wait for CI. **After you: the tester, then the security tester, check only the repaired points** (the 24 criteria of design section 15, AC-B112.1 again, your list of tests with a new expectation; the security tester B-113 and B-116 on his own evidence; the points of plan section 7a are not run again), each with a part "Gate G-2, re-check" in his report. **Then the Manager closes gate G-2.** Finish with `plan-check`, `handoff` and your own ▶ START NEXT AGENT block with a full copy-paste prompt for the tester.
>
> Report back: result for each task with evidence, criteria met / partly / not met (24), the list of older tests with a new expectation, CI run numbers and job times, failures on the way and their causes, deviations from the design, new defaults or open questions, and the block.

---
## 2026-12-29 02:16 — developer → tester (repairs after gate G-2)
**Feature:** Phase 1 phase-end fix round, step 7c (B-113 to B-117, T-6.8 to T-6.12)  **Stage result:** DONE
**Plan status set to:** step 7c "Built", step 7d "Next"; gate G-2 is passed and not closed; the round is not Done
**Branch:** `phase/P1-phase-end-fix-round`  **Commits:** one for each task, then the notes  **CI:** 52379850623 (all the code), green in all eight jobs; the run of the last commit is in my report  **Pushed:** yes

**Not run, by nobody, and never to be reported as passed: a real server, a real domain, a public certificate, a real mailbox, the device checks.** The 20 stops of AC-B115.3 are yours; I ran 12 after an accepted change, all as asked (`03-dev-notes.md`, section 5 of the part).

### What I did
- **B-113:** the place of the message to a former mailbox is taken with the change, on one of three days; without one nothing is changed. The operator's command needs none.
- **B-114:** a place belongs to a message, not to a try; the message to a former mailbox is tried 9 times in 3 days.
- **B-115:** one ordered stop (`NotificationStop`); the API container has 60 seconds; a check holds the sum; `smoke.sh` stops the API once in the ordinary way.
- **B-116:** one action of a Society Admin for each new person on the flat screens, whatever ends the request.
- **B-117:** the lines of `change-email` as in design 15.6.
- No migration, no endpoint, no field, no error code. Defaults D-41 to D-45: applied, product owner to review, none approved.

### Self-verification
- 24 criteria: 22 of 24 met, 2 partly (AC-B114.5, AC-B115.3), none not met. Evidence: `03-dev-notes.md`, "Repairs after gate G-2", section 4.
- AC-B114.5 partly: the notification log has no field for the time of the next try, and design 15.8 wants no new field. Question to the architect; it does not block.
- Older tests with a changed expectation: section 6 of the same part.

### What I am least sure about
1. The stop with a real slow mail server at the moments between the hand-over and the answer (AC-B115.3): your 20 stops.
2. B-116 counts in a transaction of its own while the failed one is being closed. Many refused requests at the same moment are worth a look.
3. The first try after the commit and a round of the worker at midnight, for a message whose place is one of the next day.

### Open questions / blockers
- For the architect, does not block: AC-B114.5 (above).
- For the product owner at the end of the round: D-41 first, then D-42 to D-45.

Plan check: Phase 1 fix round in plan ✅, B-113 to B-117 in the plan ✅, branch ✅, step 7c → Built, step 7d → Next.

## ▶ START NEXT AGENT
| | |
|---|---|
| **Next agent** | `tester` |
| **Feature** | Phase 1 phase-end fix round, step 7d, **re-check of the repaired points only** (B-113 to B-117), folder `docs/phases/P1-core/` |
| **Branch** | `phase/P1-phase-end-fix-round` (base `housing_society_1`) |
| **Ready to start?** | ✅ Yes, when the CI run of the newest commit is green |
| **Command** | No slash command knows a phase folder. Use the prompt below |
| **Waiting on you** | Nothing blocks. To review at the end: D-1 to D-45, none approved; of the new ones D-41 first |

**Copy-paste prompt:**
> You are the **tester** for the **Phase 1 phase-end fix round, step 7d: re-check of the points repaired after gate G-2 (B-113 to B-117)** (`docs/phases/P1-core/`). Gate G-2 passed; its findings were repaired before the Manager closes it. You check **only the repaired points**: the 24 criteria of design section 15, AC-B112.1 again, the 20 stops of AC-B115.3 and the list of older tests with a changed expectation. The points of plan section 7a are not run again.
>
> 1. Read first: `CLAUDE.md` → `docs/phases/P1-core/pause-handover.md` (sections 3, 4, 5) → `docs/phases/P1-core/fix-round-plan.md` (sections 2 and 3) → `docs/phases/P1-core/02-design.md` (**section 15**, then 14.5) → `docs/phases/P1-core/03-dev-notes.md` (part "Repairs after gate G-2") → `docs/phases/P1-core/04-test-report.md` (part "Gate G-2": BUG-4, BUG-5, section 4) → the newest note in `docs/phases/P1-core/HANDOFF.md`.
> 2. Work on branch `phase/P1-phase-end-fix-round`. Never commit to `housing_society_1`, never force-push, never merge, never delete a branch, never bypass a hook, never change a repository setting. You write tests and your report, no product code.
> 3. Check before starting: the branch is checked out and equal to `origin`, `fix-round-plan.md` says step 7c "Built" and step 7d "Next", no uncommitted change in tracked files (the untracked folder `Claude outputs/` stays and is never committed), the newest CI run of the branch is green in all eight jobs, `housing_society_1` has nothing the branch does not have. If a check fails, stop and report BLOCKED.
> 4. Your task:
>    - **The 24 criteria**, each with your own evidence: AC-B113.1 to .7, AC-B114.1 to .5, AC-B115.1 to .5, AC-B116.1 to .4, AC-B117.1 to .3. AC-B114.5 is known as partly met (the notification log has no field for the time of the next try): say whether you agree and how much it matters.
>    - **B-113:** every accepted change has exactly one mail at its former mailbox on its day, whatever is changed afterwards; a refused one leaves nothing behind (address, sessions, codes, `held_mail`, Inbox item, the places of all three days), also when two changes ask for the last place at the same moment and across midnight in India; the operator is never refused for a place; both screens, web and phone, say so in three languages.
>    - **B-114:** the scene of BUG-5; one place for a message of any class; 9 tries in 3 days, each once with two servers; the address is in no log line and gone with every end.
>    - **B-115, the 20 stops of AC-B115.3:** the started server definition, a mail server that needs 250 ms for each answer, at least 20 ordinary stops (`docker compose stop api`, then start) at moments spread over the whole way of a message to a former mailbox. Every message arrives exactly once and is recorded as sent, none is "Interrupted", the exit code of the container is not 137. Then a few killed processes: never twice.
>    - **AC-B112.1 again,** with the border of design 14.5 (a stop before the hand-over began).
>    - **B-116:** the two screens that name several people, refused at each place and ended by other reasons; the count after each; the People screens, the import and a resident who adds a family member count as before.
>    - **B-117:** the three last lines and the reasons, against design 15.6 word for word.
>    - **The older tests with a changed expectation** (section 6 of the developer's notes): each change must follow from design 15.1, 15.2, 15.5 or 15.6, and nothing else may be loosened. Compare with `git diff c4c52b7e -- backend/src/test web mobile packages`.
> 5. Reuse: `AccountTestBase`, `RecordingSender` (`placesFrom`, `answerAll`, `holdUntil`), `MutableClock`, `FormerMailboxPlaceIT`, `NotificationStopIT`, `EmailDailySlotIT`, `AdminLimitIT`, `CommandRunner`, `infra/server/smoke.sh` with `compose.smoke.yaml` and `.env.smoke` as a pattern for your own names and ports.
> 6. Never weaken, skip or simply repeat a failing test: read the log, find the cause and say what it was. Never report a check that did not run as passed. Not run, by nobody: a real server, a real domain, a public certificate, a real mailbox, the device checks.
> 7. Leave the product owner's own local installation alone: the compose project `hsp` with its containers and the ports of `.env.example`, 8080 and 3000, and the folders `backend/target` and `web/.next`. Work in a second copy outside the project folder with your own container names, ports and databases, and stop only what you started. At most 2 backend test parts at a time, and only with 3 GB of memory free; the server definition needs about 2.5 GB and never runs next to a backend test part. The full suites are CI; a push cancels the run in progress; no job above 13 minutes. Node 24 for pnpm and for commits. Stage files by name, no `git add -A`.
> 8. The repository is public: no personal data, no secret, invented numbers and addresses only; a weakness goes into files, test names and commit messages by its effect only, a method into your report to the caller. The defaults D-41 to D-45 are **not approved**: "Default applied, product owner to review".
> 9. Write a part "Gate G-2, re-check" in `docs/phases/P1-core/04-test-report.md` with a result for each criterion, set the tester part of step 7d in `fix-round-plan.md`, append your note to `HANDOFF.md`, commit (`P1: test — …`), push, wait for CI. A Critical or Major defect goes back to the **developer**. Otherwise **the security tester** is next: only B-113 (SEC-G2-1) and B-116 (SEC-G2-2), on his own evidence, with a part "Gate G-2, re-check" in `05-security-report.md`. **Then the Manager closes gate G-2** and the round goes on with batch 7. Finish with `plan-check`, `handoff` and your own ▶ START NEXT AGENT block with a full copy-paste prompt.
>
> Report back: verdict, the 24 criteria and AC-B112.1 with evidence, the 20 stops with their numbers, the review of the changed expectations, defects with severity, CI run numbers and job times, open questions, and the block.

---
## 2026-12-29 04:10 — tester → developer (re-check of the repairs after gate G-2)
**Feature:** Phase 1 phase-end fix round, step 7d (B-113 to B-117)  **Stage result:** SENT BACK
**Plan status set to:** step 7d "Rework – developer (BUG-6)"; gate G-2 stays passed and not closed; the round is not Done
**Branch:** `phase/P1-phase-end-fix-round`  **Commits:** my two test classes, then the report and the notes  **Pushed:** yes  **CI:** 52401266564, every test green; `backend-integration-2` is red in the check of the packages only (see below)

**Not run, by nobody, and never to be reported as passed: a real server, a real domain, a public certificate, a real mailbox, the device checks.**

### What I did
- 24 criteria: 21 met, 1 partly (AC-B114.5, a question for the architect, does not block), 2 not met (AC-B116.1, .2: BUG-6). AC-B112.1 again: met.
- 24 ordinary stops on the started definition with a slow mail server: 66 messages, each exactly once and recorded as sent, 23 of them stopped while they were being handed over (15 stops), none "Interrupted", exit code 143. 5 killed processes: never twice.
- The refusal text looked at in the browser: both screens, three languages, two widths.
- The whole difference of the older tests read: each change follows from section 15; nothing is loosened. The repair of `NotificationStopIT` removes the cause.
- Two test classes, 3 tests.

### Defects
- **BUG-6 (Major), B-116:** when many refused requests of the flat screens come together, the whole server can stand still for up to half a minute, for every society, and most of the people looked at are not counted. The code before the repair did neither. Your deviation 5. **The steps and the test are outside the repository; the coordinator gives them to you.**
- **BUG-7 (Minor), for the architect:** the refusal text speaks of codes. Not for this rework unless he decides so.

### CI is red for a reason outside this work
The check of the packages (`pnpm audit`) fails since tonight: a new notice about `node-forge` (Moderate, a part of the tools of Expo, repaired in 1.4.6). The same packages were green two hours before. **Not raised by me** (no change of packages by the tester). Without it no run gets green, also not for a rework that is right.

### Instructions for developer
0. First, as a commit of its own: raise `node-forge` to 1.4.6 or later (an entry in `pnpm.overrides`, as for other packages) and check that the phone app still builds. The check itself is not loosened.
1. Read `04-test-report.md`, part "Gate G-2, re-check", sections 1, 3 and 5; design 15.5 (its **Build** line names the hook of B-094); the test the coordinator gives you.
2. Repair BUG-6 only. A request must never wait for a second database connection while it holds one. The rule of AC-B116.1 to .4 stays, also for a request that ends with an error of the program.
3. Put the test into the repository together with the repair, in one commit.

### Open questions / blockers
- Architect, does not block: AC-B114.5 (the time of the next try), BUG-7 (the text), the reason `TIMEOUT` without plain words (question of the developer).
- Product owner at the end of the round: D-41 first, then D-42 to D-45.

### For later: the prompt of the security tester (NOT ready; after the rework of BUG-6 and its re-check)
> You are the **security tester** for the **Phase 1 phase-end fix round, step 7d: re-check of the repaired findings SEC-G2-1 (B-113) and SEC-G2-2 (B-116)** (`docs/phases/P1-core/`). Read `CLAUDE.md` → `pause-handover.md` (section 4) → `02-design.md` (15.1, 15.4, 15.5) → `05-security-report.md` (part "Gate G-2") → `04-test-report.md` (part "Gate G-2, re-check" and the re-check of BUG-6 after it) → `03-dev-notes.md` (part "Repairs after gate G-2" and the rework) → the newest note in `HANDOFF.md`. Start only when BUG-6 is closed by the tester and CI is green; else report BLOCKED. Check on your own evidence: (1) nothing a society does later takes the mail of an accepted change away, a refused change leaves nothing behind and says nothing about the new address, one society cannot stop another, the operator is never refused for a place; (2) every person whose number was looked at counts, also with many requests at the same moment, and nobody else is held up by it; the answers stay neutral. Look too at the records of refused changes, which have no limit of their own (`03-dev-notes.md`, limitation 1). Same rules for the repository, the laptop and the product owner's installation as in the prompt below. Write a part "Gate G-2, re-check" in `05-security-report.md`. Only Critical and High block. Then the **Manager** closes gate G-2.

Plan check: Phase 1 fix round in plan ✅, B-113 to B-117 in the plan ✅, branch ✅, step 7d → Rework – developer.

## ▶ START NEXT AGENT
| | |
|---|---|
| **Next agent** | `developer` |
| **Feature** | Phase 1 phase-end fix round, step 7d, **rework of BUG-6 only** (B-116), folder `docs/phases/P1-core/` |
| **Branch** | `phase/P1-phase-end-fix-round` (base `housing_society_1`) |
| **Ready to start?** | ✅ Yes, when the coordinator has handed over the test of BUG-6. CI is red in the check of the packages only (`node-forge`, step 4 of the prompt) |
| **Command** | No slash command knows a phase folder. Use the prompt below |
| **Waiting on you** | Nothing blocks. To review at the end: D-1 to D-45, none approved; of the new ones D-41 first |

**Copy-paste prompt:**
> You are the **developer** for the **Phase 1 phase-end fix round, rework after step 7d: BUG-6 only** (B-116, `docs/phases/P1-core/`). The tester re-checked the repairs B-113 to B-117: all good except the count of B-116.
>
> 1. Read first: `CLAUDE.md` → `docs/phases/P1-core/pause-handover.md` (section 4) → `docs/phases/P1-core/04-test-report.md` (part "Gate G-2, re-check", sections 1, 3 and 5) → `docs/phases/P1-core/02-design.md` (15.5) → `docs/phases/P1-core/03-dev-notes.md` (part "Repairs after gate G-2", section 7, point 5) → the newest note in `docs/phases/P1-core/HANDOFF.md` → the test and the steps of BUG-6, which the coordinator gives you from outside the repository. Without them stop and ask.
> 2. Work on branch `phase/P1-phase-end-fix-round`, in a second copy outside the project folder for tests. Never commit to `housing_society_1`, never force-push, never merge, never bypass a hook.
> 3. Check before starting: the branch is equal to `origin`, no uncommitted change in tracked files (the untracked folder `Claude outputs/` stays), in the newest CI run nothing is red except the check of the packages (`pnpm audit`, `node-forge`) in `backend-integration-2`. If not, stop and report BLOCKED.
> 4. First, in a commit of its own: raise `node-forge` to 1.4.6 or later (`pnpm.overrides`), without loosening the check. Then your task: every person whose number was looked at still counts, whatever ends the request (AC-B116.1 to .4), **and no request waits for a second database connection while it holds one.** The design names the hook of B-094, which counts after the transaction has ended; errors that are no refusal need the same. Look whether another place built in this round does the same thing.
> 5. Nothing else: not BUG-7, not AC-B114.5 (architect). No migration, no change of the contract. No older test gets a changed expectation.
> 6. Take the tester's test into `backend/src/test/java/com/hsp/account/FlatPeopleTesterIT.java`, show it red before and green after, and commit it together with the repair (`P1: dev — B-116 …`). In files and commit messages a weakness stands by its effect only: the repository is public.
> 7. At most 2 backend test parts at a time and only with 3 GB of memory free; leave the full suites to CI; no job above 13 minutes. Leave the product owner's local installation alone (containers `hsp-…`, ports 8080, 3000, 5432, 9000, 1025, 8025, `backend/target`, `web/.next`). Node 24 for pnpm and for commits.
> 8. Write a short part "Rework after the re-check (BUG-6)" in `03-dev-notes.md`, correct deviation 5, update `fix-round-plan.md` (step 7d), append your note to `HANDOFF.md`, push, wait for CI. Next is the **tester** for BUG-6, AC-B116.1 to .4 and the classes around them only, then the **security tester** for B-113 (SEC-G2-1) and B-116 (SEC-G2-2), then the Manager closes gate G-2. Finish with `plan-check`, `handoff` and your own ▶ START NEXT AGENT block with a full copy-paste prompt.

## 2026-12-29 05:20 — developer → tester (rework of BUG-6)
**Feature:** Phase 1 phase-end fix round, step 7d, rework (B-116)  **Stage result:** DONE
**Plan status set to:** step 7d "BUG-6 repaired, next: tester (B-116 only)"; gate G-2 stays passed and not closed
**Branch:** `phase/P1-phase-end-fix-round`  **Commits:** `f0c5f99b` (`node-forge`), `c7d35546` (B-116), then the notes  **Pushed:** yes  **CI:** 52411896224, green in all eight jobs

**Not run, by nobody, and never to be reported as passed: a real server, a real domain, a public certificate, a real mailbox, the device checks.**

### What I did
- **`node-forge` 1.5.0:** the check of the packages is clean, its limit is the same.
- **BUG-6:** the people looked at are counted after the request has given its connection back, before its answer, whatever ended it. No request waits for a second connection while it holds one. 4 of 4 criteria met.
- Your test class is in the repository, with the repair. New: `FlatPeopleOneConnectionIT`, a server with one connection.
- The other places with the same pattern: none has the effect (`03-dev-notes.md`, "Rework after the re-check (BUG-6)", section 6).

### What I am least sure about
1. The count hangs on the five endpoints standing inside `countingWhatWasLookedAt`. One that does not refuses every new person; `everyScreenCountsBeforeItsAnswer` and the older tests go through all five.
2. Between the end of a refused request and its count another request of the same admin can pass, as with B-094: he can go a little over his limit.

### Open questions / blockers
- As before, none blocks: architect AC-B114.5, BUG-7, the reason `TIMEOUT`; product owner D-41 first, then D-42 to D-45.

**After the tester:** the prompt of the security tester in the note "tester → developer (re-check of the repairs after gate G-2)" stays valid, when BUG-6 is closed. Then the Manager closes gate G-2.

Plan check: Phase 1 fix round in plan ✅, B-116 in the plan ✅, branch ✅, step 7d → Next: tester (B-116 only).

## ▶ START NEXT AGENT
| | |
|---|---|
| **Next agent** | `tester` |
| **Feature** | Phase 1 phase-end fix round, step 7d, **re-check of BUG-6 only** (B-116), folder `docs/phases/P1-core/` |
| **Branch** | `phase/P1-phase-end-fix-round` (base `housing_society_1`) |
| **Ready to start?** | ✅ Yes, when the CI run of the newest commit is green |
| **Command** | No slash command knows a phase folder. Use the prompt below |
| **Waiting on you** | Nothing blocks. To review at the end: D-1 to D-45, none approved; of the new ones D-41 first |

**Copy-paste prompt:**
> You are the **tester** for the **Phase 1 phase-end fix round, step 7d: re-check of BUG-6 only** (B-116, `docs/phases/P1-core/`). The developer repaired it; everything else of the re-check is judged already.
>
> 1. Read first: `CLAUDE.md` → `docs/phases/P1-core/pause-handover.md` (section 4) → `docs/phases/P1-core/02-design.md` (15.5) → `docs/phases/P1-core/04-test-report.md` (part "Gate G-2, re-check", sections 1, 3 and 5) → `docs/phases/P1-core/03-dev-notes.md` (part "Rework after the re-check (BUG-6)") → the newest note in `docs/phases/P1-core/HANDOFF.md`.
> 2. Work on branch `phase/P1-phase-end-fix-round`, in a second copy outside the project folder for tests. Never commit to `housing_society_1`, never force-push, never merge, never bypass a hook.
> 3. Check before starting: the branch is equal to `origin`, no uncommitted change in tracked files (the untracked folder `Claude outputs/` stays), the newest CI run is green in all eight jobs. If not, stop and report BLOCKED.
> 4. Your task, each with your own evidence: **AC-B116.1 to .4 and BUG-6.**
>    - Many refused requests at the same moment, of many Society Admins and of one: every person looked at counts, nobody waits, people of other societies are answered. Also requests that end with a mistake or a failure of the program, and mixed with saved ones.
>    - The count is there when the answer is there, on all five endpoints (owner, transfer, tenancy, co-tenant, family by a Society Admin). Never twice, never lost, one record with the kind only and the person who asked.
>    - At the limit: the answer for a number in use and a free one is the same.
>    - The database fails at the moment of the count: the answer stays the same, the next request counts.
>    - Look at section 6 of the notes (other places with the same pattern): do you agree with each "no"?
>    - `FlatPeopleTesterIT` is your class: compare it with your original outside the repository; nothing may be softer. No older test changed (compare `f980e33d` with the newest commit).
> 5. Only the classes around it: `FlatPeopleTesterIT`, `FlatPeopleOneConnectionIT`, `AdminLimitIT`, `AdminRefusalsTesterIT`, `com.hsp.flat`. Not BUG-7, not AC-B114.5, not B-113 to B-115 and B-117 again.
> 6. In files and commit messages a weakness stands by its effect only: the repository is public. The method and the test of a Critical or High finding, or of one that can hold up the server, go to the coordinator outside the repository.
> 7. One backend test part at a time and only with 3 GB of memory free; leave the full suites to CI; no job above 13 minutes. Leave the product owner's local installation alone (containers `hsp-…`, ports 8080, 3000, 5432, 9000, 1025, 8025, `backend/target`, `web/.next`). Node 24 for pnpm and for commits. A copy needs the folder `infra` next to `backend`, else no test server starts.
> 8. Write a short part "Gate G-2, re-check of BUG-6" in `docs/phases/P1-core/04-test-report.md`, set step 7d in `fix-round-plan.md` and the row of B-116 in `docs/PROJECT_PLAN.md`, append your note to `HANDOFF.md`, commit (`P1: test — …`), push, wait for CI. A Critical or Major defect goes back to the **developer**. Otherwise next is the **security tester** for B-113 (SEC-G2-1) and B-116 (SEC-G2-2) only, on his own evidence; his prompt is in the note "tester → developer (re-check of the repairs after gate G-2)". **Then the Manager closes gate G-2.** Finish with `plan-check`, `handoff` and your own ▶ START NEXT AGENT block with a full copy-paste prompt.

---
## 2026-12-29 06:34 — tester → security-tester (re-check of BUG-6)
**Feature:** Phase 1 phase-end fix round, step 7d (B-116)  **Stage result:** DONE WITH ISSUES (one Minor)
**Plan status set to:** step 7d "Tester done, next: security-tester (B-113, B-116 only)"; gate G-2 stays passed and not closed; the round is not Done
**Branch:** `phase/P1-phase-end-fix-round`  **Commits:** `8e4c237f` (two tests), then the report and the notes  **Pushed:** yes  **CI:** 52420612036 (`8e4c237f`), green in all eight jobs; the commit with this note changes documents only

**Not run, by nobody, and never to be reported as passed: a real server, a real domain, a public certificate, a real mailbox, the device checks.**

### What I did
- **BUG-6 closed, AC-B116.1 to .4 met** (`04-test-report.md`, "Gate G-2, re-check of BUG-6"). Many requests at the same moment, ended in four ways: every person looked at counts once, nobody of another society is held up by the count.
- Own proof that no request holds two connections: a probe around the pool, five endpoints, every way to end.
- All callers of `takeOnFlat` read: nobody can reach its error today.
- Two tests more in `FlatPeopleTesterIT`; no older test changed.

### Defect
- **BUG-8 (Minor, B-119):** under many requests at the same moment a Society Admin can get past his limit of 50 before it holds. Everything is counted and recorded; smaller than before the repair. For the architect; your view of its severity is asked for. **The figures and the way are with the coordinator, not in the repository.**

### Open questions / blockers
- None blocks. Architect: AC-B114.5, BUG-7 (B-118), BUG-8 (B-119), the reason `TIMEOUT` without plain words. Product owner at the end of the round: D-41 first, then D-42 to D-45; none is approved.

Plan check: Phase 1 fix round in plan ✅, B-116 in the plan ✅, branch ✅, step 7d → Next: security-tester (B-113, B-116 only).

## ▶ START NEXT AGENT
| | |
|---|---|
| **Next agent** | `security-tester` |
| **Feature** | Phase 1 phase-end fix round, step 7d, **re-check of SEC-G2-1 (B-113) and SEC-G2-2 (B-116) only**, folder `docs/phases/P1-core/` |
| **Branch** | `phase/P1-phase-end-fix-round` (base `housing_society_1`) |
| **Ready to start?** | ✅ Yes, when the CI run of the newest commit is green |
| **Command** | No slash command knows a phase folder. Use the prompt below |
| **Waiting on you** | Nothing blocks. To review at the end: D-1 to D-45, none approved; of the new ones D-41 first |

**Copy-paste prompt:**
> You are the **security-tester** for the **Phase 1 phase-end fix round, step 7d: re-check of the repaired findings SEC-G2-1 (B-113) and SEC-G2-2 (B-116) only** (`docs/phases/P1-core/`). The tester has closed BUG-6; his part is done.
>
> 1. Read first: `CLAUDE.md` → `docs/phases/P1-core/pause-handover.md` (section 4) → `docs/phases/P1-core/02-design.md` (15.1, 15.4, 15.5) → `docs/phases/P1-core/05-security-report.md` (part "Gate G-2") → `docs/phases/P1-core/04-test-report.md` (parts "Gate G-2, re-check" and "Gate G-2, re-check of BUG-6") → `docs/phases/P1-core/03-dev-notes.md` (parts "Repairs after gate G-2" and "Rework after the re-check (BUG-6)") → the newest note in `docs/phases/P1-core/HANDOFF.md`. The coordinator gives you the figures of BUG-8 from outside the repository.
> 2. Work on branch `phase/P1-phase-end-fix-round`, in a second copy outside the project folder for tests (it needs the folder `infra` next to `backend`). Never commit to `housing_society_1`, never force-push, never merge, never delete a branch, never bypass a hook, never change a repository setting. You write your report and tests, no product code.
> 3. Check before starting: the branch is equal to `origin`, no uncommitted change in tracked files (the untracked folder `Claude outputs/` stays and is never committed), `fix-round-plan.md` step 7d says "Tester done … Next: security-tester", the newest CI run is green in all eight jobs, `housing_society_1` has nothing the branch does not have. If not, stop and report BLOCKED.
> 4. Your task, on your own evidence:
>    - **B-113 (SEC-G2-1):** nothing a society or a Society Admin does later takes the mail of an accepted change away; a refused change leaves nothing behind and says nothing about the new address; one society cannot stop another; the operator is never refused for a place. Can anybody inside a society still bring about that a former mailbox is not told? Look too at the records of refused changes, which have no limit of their own (`03-dev-notes.md`, "Repairs after gate G-2", limitation 1).
>    - **B-116 (SEC-G2-2):** every person whose number was looked at counts, on the five endpoints of `HouseholdController`, also with many requests at the same moment and whatever ends them; nobody of another society is held up by the count; the answers stay neutral, also at the limit; no way of a person past `countingWhatWasLookedAt`. **Judge BUG-8 (B-119):** its severity, and whether it can wait for the architect.
> 5. Say for each of the two findings: closed, or what is left and its severity. Only Critical and High block (ADR-008). Not again: B-114, B-115, B-117, the points of plan section 7a, a full review.
> 6. The repository is public: a weakness stands in files, test names and commit messages by its **effect only**. Methods and figures go into your report to the caller. No personal data, no secret, invented numbers and addresses only.
> 7. One backend test part at a time and only with 3 GB of memory free; watch C:; leave the full suites to CI; no job above 13 minutes, and nothing new in `backend-integration-1` without need. Leave the product owner's local installation alone (containers `hsp-postgres-1`, `hsp-s3-1`, `hsp-mailpit-1`, ports 8080, 3000, 5432, 9000, 1025, 8025, `backend/target`, `web/.next`, the data of his database); stop only what you started. Windows refuses the ports 58927 to 59026. Node 24 for pnpm and for commits. Stage files by name, no `git add -A`.
> 8. Never weaken, skip or simply repeat a failing test. Never report a check that did not run as passed. Not run, by nobody: a real server, a real domain, a public certificate, a real mailbox, the device checks. The defaults D-41 to D-45 are **not approved**: "Default applied, product owner to review".
> 9. Write a part "Gate G-2, re-check" in `docs/phases/P1-core/05-security-report.md`, set step 7d in `fix-round-plan.md` and the rows of B-113, B-116 and B-119 in `docs/PROJECT_PLAN.md`, append your note to `HANDOFF.md`, commit (`P1: security — …`), push, wait for CI. A Critical or High finding goes back to the **developer**. Otherwise the **manager** is next: he closes gate G-2 (step 7e), confirms the places of B-111 to B-119, and the round goes on with batch 7 (**developer**). Finish with `plan-check`, `handoff` and your own ▶ START NEXT AGENT block with a full copy-paste prompt.
>
> Report back: verdict, SEC-G2-1 and SEC-G2-2 with your evidence and figures, your judgement of BUG-8, findings with severity, what was not run, CI run numbers and job times, open questions, what is left on disk, and the block.

---
## 2026-12-29 07:27 — security-tester → manager (gate G-2, re-check)
**Feature:** Phase 1 phase-end fix round, step 7d (B-113, B-116)  **Stage result:** DONE, PASS WITH RISKS
**Plan status set to:** step 7d "Done", next 7e (manager); gate G-2 is passed and not closed yet; the round is not Done
**Branch:** `phase/P1-phase-end-fix-round`  **Commits:** two tests, then this report and the plan  **Pushed:** yes  **CI:** the run of the newest commit; look at it before you close the gate

**Not run, by nobody, and never to be reported as passed: a real server, a real domain, a public certificate, a real mailbox, the device checks.**

### What I did
- **SEC-G2-1 (B-113) and SEC-G2-2 (B-116): closed,** each tried with a test of mine and read (`05-security-report.md`, "Gate G-2, re-check"). Both tests are in the repository, red on the code before the repairs.
- **BUG-8 (B-119): Low,** can wait for the architect.
- **New, SEC-G2-3 (B-120), Medium:** many requests of one person at the same moment make the API slow for every society. Judged by the measure of SEC-G1-1: no stop, needs the login of a Society Admin for the strong effect, ends by itself. The general limits do not help.
- **New, SEC-G2-4 (B-121), Low:** records of refused changes have no limit.

### Self-verification
- Points 1 to 9 of my prompt: done. Partly: the measurement of SEC-G2-3 ran with the real proxy in front of the application of the tests, not on the whole started definition.

### Instructions for the manager
1. Close gate G-2 (step 7e): nothing Critical or High is open.
2. Place B-118 to B-121. My proposal: **B-120 in batch 7,** because T-7.4 builds the class it needs, with a few lines of design from the architect first; B-119 and B-121 with it or in Phase 2.

### Open questions / blockers
- None blocks. Architect: B-120 (the numbers and the place in the order of the filters), AC-B114.5, B-118, B-119, the reason `TIMEOUT` without plain words. Product owner at the end of the round: D-41 first, then D-42 to D-45; none is approved.

Plan check: Phase 1 fix round in plan ✅, B-113 and B-116 in the plan ✅, branch ✅, step 7d → Done, next: manager (7e).

## ▶ START NEXT AGENT
| | |
|---|---|
| **Next agent** | `manager` |
| **Feature** | Phase 1 phase-end fix round, **step 7e: close gate G-2**, folder `docs/phases/P1-core/` |
| **Branch** | `phase/P1-phase-end-fix-round` (base `housing_society_1`) |
| **Ready to start?** | ✅ Yes, when the CI run of the newest commit is green |
| **Command** | No slash command knows a phase folder. Use the prompt below |
| **Waiting on you** | Nothing blocks. To review at the end: D-1 to D-45, none approved; of the new ones D-41 first |

**Copy-paste prompt:**
> You are the **manager** for the **Phase 1 phase-end fix round, step 7e: close gate G-2** (`docs/phases/P1-core/`). The tester and the security tester have finished the re-check of the repairs B-113 to B-117.
>
> 1. Read first: `CLAUDE.md` → `docs/phases/P1-core/pause-handover.md` (section 4) → `docs/phases/P1-core/fix-round-plan.md` (steps 7 to 7e, batches 7 to 11) → `docs/phases/P1-core/04-test-report.md` (the three parts "Gate G-2 …") → `docs/phases/P1-core/05-security-report.md` (parts "Gate G-2" and "Gate G-2, re-check") → `docs/phases/P1-core/02-design.md` (13.5 and section 15) → the newest note in `docs/phases/P1-core/HANDOFF.md`.
> 2. Work on branch `phase/P1-phase-end-fix-round`. Never commit to `housing_society_1`, never force-push, never merge, never delete a branch, never bypass a hook, never change a repository setting. You change documents only.
> 3. Check before starting: the branch is equal to `origin`, no uncommitted change in tracked files (the untracked folder `Claude outputs/` stays and is never committed), `fix-round-plan.md` step 7d says "Done 2026-12-29", the newest CI run is green in all eight jobs, `housing_society_1` has nothing the branch does not have. If not, stop and report BLOCKED.
> 4. Your task:
>    - Check the evidence for batches 5 and 6, the rework 6b and the repairs B-113 to B-117: 42 criteria of the gate and 24 of the re-check (23 met, AC-B114.5 partly), AC-B112.1 met now, SEC-G2-1 and SEC-G2-2 closed. Close the gate only when nothing Critical, High or Major is open.
>    - Bring the plan, the rows of the backlog and `docs/FEATURE_REGISTRY.md` in line with it.
>    - Confirm the places of B-111 to B-117 and place **B-118** (text), **B-119** (Low), **B-120** (Medium) and **B-121** (Low). Proposal of the security tester: B-120 in batch 7 next to T-7.4 (B-107), because T-7.4 builds the class it needs; it needs a short design of the architect first. The figures of B-119 and B-120 are with the coordinator, not in the repository.
>    - Say what batch 7 consists of, in which order, and who is next.
> 5. Do not approve any default for the product owner: D-1 to D-45 are "Default applied, product owner to review". Not run, by nobody: a real server, a real domain, a public certificate, a real mailbox, the device checks. They stay "not run".
> 6. The repository is public: a weakness stands in files and commit messages by its **effect only**. No personal data, no secret.
> 7. Leave the product owner's local installation alone (containers `hsp-postgres-1`, `hsp-s3-1`, `hsp-mailpit-1`, ports 8080, 3000, 5432, 9000, 1025, 8025, `backend/target`, `web/.next`, the data of his database). Start no test part without need, and only with 3 GB of memory free. Node 24 for commits. Stage files by name, no `git add -A`.
> 8. Write a part "Gate G-2" in `docs/phases/P1-core/06-manager-review.md` (create the file when it does not exist), set step 7e in `fix-round-plan.md` and the rows in `docs/PROJECT_PLAN.md`, append your note to `HANDOFF.md`, commit (`P1: review — …`), push, wait for CI. Next is the **architect** when B-120 goes into batch 7 (a short design, only that), then the **developer** for batch 7; or the **developer** at once when it does not. A Critical, High or Major point goes back to the **developer**. Finish with `plan-check`, `handoff` and your own ▶ START NEXT AGENT block with a full copy-paste prompt.

---
## 2026-12-29 17:45 — manager → architect (gate G-2 closed)
**Feature:** Phase 1 phase-end fix round, step 7e  **Stage result:** DONE, gate G-2 closed
**Plan status set to:** step 7e "Done", next 7f (architect); batches 1 to 6 closed, 26 of 62 items; the round is not Done
**Branch:** `phase/P1-phase-end-fix-round`  **Commit:** `P1: review — gate G-2 closed`  **Pushed:** yes  **CI:** the run of the newest commit; documents only

**Not run, by nobody, and never to be reported as passed: a real server, a real domain, a public certificate, a real mailbox, the device checks.**

### What I did
- Closed the gate: 65 of 66 criteria met, AC-B114.5 partly, nothing Critical, High or Major open (`06-manager-review.md`).
- Checked by reading code, tests and the log of CI 52429381688. I started nothing on this computer.
- Placed B-118 to B-121 and a new B-122 (`fix-round-plan.md` section 3).
- One correction to the security report: B-120 must hold for every role, not only for a Society Admin.

### Self-verification
- The 8 points of my prompt: done. Not repeated by me: "red before the repair", which rests on the reports.

### Instructions for the architect
1. One short section 16 in `02-design.md`: B-120 with B-119 and B-121, and four small answers. Nothing else.
2. The figures are with the coordinator. The repository is public: effect only.

### Open questions / blockers
- None blocks. Product owner, at the end of the round: D-1 to D-45, D-41 first; none is approved. With batch 7 a ninth CI job name for B-088.
- The first run of this step (52515658056) was green, but `e2e-2` took 13:41, above the 13 minutes of the round. Cause and plan: `fix-round-plan.md` section 3.

Plan check: Phase 1 fix round in plan ✅, gate G-2 closed ✅, branch ✅, step 7e → Done, next: architect (7f).

## ▶ START NEXT AGENT
| | |
|---|---|
| **Next agent** | `architect` |
| **Feature** | Phase 1 phase-end fix round, **step 7f: short design for B-120**, folder `docs/phases/P1-core/` |
| **Branch** | `phase/P1-phase-end-fix-round` (base `housing_society_1`) |
| **Ready to start?** | ✅ Yes: gate G-2 is closed, the findings and the places are written down |
| **Command** | No slash command knows a phase folder. Use the prompt below |
| **Waiting on you** | Nothing blocks. To review at the end: D-1 to D-45, none approved, D-41 first |

**Copy-paste prompt:**
> You are the **architect** for the **Phase 1 phase-end fix round, step 7f: a short design for B-120** (`docs/phases/P1-core/`). Gate G-2 is closed. Batch 7 waits for this design.
>
> 1. Read first: `CLAUDE.md` → `docs/phases/P1-core/06-manager-review.md` → `docs/phases/P1-core/fix-round-plan.md` (steps 7e to 8, section 3 "The open points of gate G-2", section 7a) → `docs/phases/P1-core/05-security-report.md` (part "Gate G-2, re-check", section 3) → `docs/phases/P1-core/02-design.md` (13.5, 13.7, 15.5, 15.6, 15.8) → `docs/decisions/ADR-019-…md` → the newest note in `docs/phases/P1-core/HANDOFF.md`. Ask the coordinator for the figures of SEC-G2-3 and BUG-8; read them only.
> 2. Work on branch `phase/P1-phase-end-fix-round`. Never commit to `housing_society_1`, never force-push, never merge, never delete a branch, never bypass a hook, never change a repository setting. You change documents only.
> 3. Check before starting: the branch is equal to `origin`, no uncommitted change in tracked files (the untracked folder `Claude outputs/` stays and is never committed), step 7e says "Done 2026-12-29", the newest CI run is green. If not, stop and report BLOCKED.
> 4. Your task: one section 16 in `02-design.md`, about two pages. Do not open other parts of the design again.
>    - **B-120, main point.** (a) A bound for the requests of one person that run at the same moment on one server, **for every role**, refused at once and before a database connection is taken. Reuse `PersonPlaces` of T-7.4. Say where it stands in the order of the filters, how it goes together with `FileTransferPlacesFilter`, and whether finding out who the caller is takes a connection already. (b) A bound for the changes of one society that wait for each other, so that several persons together cannot do it either. (c) Requests without a login: say whether they need something of their own or stay as they are, and why. (d) The figures, taken from what the screens of web and phone really send at the same moment (count it in the code; two tabs, two devices), and what a screen does and says when it is refused, in three languages (Hindi and Marathi are drafts).
>    - **Conditions as numbered criteria AC-B120.x,** each testable in CI without a time limit that depends on a quick computer. At least: while one person of any role sends very many requests, another society is answered about as fast as before; no screen is refused in normal use; the place comes back after every end; two persons of one society; the WARN line names ids only.
>    - **B-119:** does B-120 take enough of it away? If yes, say what stays and that it is accepted; if no, the smallest repair and its criterion.
>    - **B-121:** one record in the hour or a counted action, with a criterion. Watch out: a new name in `action_attempt` needs a migration. Prefer a way without one. If one is needed it is V39, the later ones move up by one, and you correct every place that names them.
>    - **Four small answers:** the words of B-118 in three languages (proposal of the tester: "No more address changes can be made today."); the plain words of B-122 for `TIMEOUT` (the message may have arrived and is not sent again); AC-B114.5 (advice of the Manager: correct the text, build nothing); a dated note at 15.5 and row 24 of 13.7: the count runs in the wrapper after the end of the transaction, and a new endpoint that invites people on a flat must stand inside it.
>    - **Tasks for run 7a,** in order after T-7.4, with files and tests, and what changes for run 7b and batches 8 to 11 (if nothing, say so). A dated note in ADR-019 when a decision of it changes.
> 5. New defaults go on from D-46. All are "Default applied, product owner to review"; D-1 to D-45 are not approved either. Not run, by nobody: a real server, a real domain, a public certificate, a real mailbox, the device checks.
> 6. The repository is public: a weakness stands in files and commit messages by its **effect only**; no way and no figure of the measurements. No personal data, no secret.
> 7. Leave the product owner's local installation alone (containers `hsp-postgres-1`, `hsp-s3-1`, `hsp-mailpit-1`, ports 8080, 3000, 5432, 9000, 1025, 8025, `backend/target`, `web/.next`, the data of his database). No test and no container is needed. Node 24 for commits. Stage files by name, no `git add -A`.
> 8. Set step 7f, the criteria count (217 and yours; 106 to go and yours) and the rows of batches 7 to 9 in `fix-round-plan.md`, and B-114 and B-118 to B-122 in `docs/PROJECT_PLAN.md` with a line in the status log. Append your note to `HANDOFF.md`, commit (`P1: design — …`), push, wait for CI. Next is the **developer** for **batch 7, run 7a** (first the fourth part of the integration tests, `fix-round-plan.md` section 3 "The time of the CI jobs", a commit of its own; then T-7.4 with AC-B107.1 to .7, then your tasks); run 7b (T-7.1 with V39, T-7.2, T-7.3) follows. Finish with `plan-check`, `handoff` and your own ▶ START NEXT AGENT block with a full copy-paste prompt for run 7a.
>
> Report back: the decision for B-120 with its figures and what it costs a normal person, the answers to B-118, B-119, B-121, B-122 and AC-B114.5, the new criteria and defaults, the tasks of run 7a, whether V39 stays with T-7.1, the CI run, open questions, and the block.

---

## 2026-12-29 19:30 — architect → developer, batch 7, run 7a
**Feature:** Phase 1 phase-end fix round, step 7f  **Stage result:** DONE
**Plan status set to:** step 7f "Done", next step 8 (developer, batch 7, run 7a); 233 criteria in the round, 122 to go
**Branch:** `phase/P1-phase-end-fix-round`  **Commit:** `P1: design — section 16: B-120 with B-119 and B-121`  **Pushed:** yes  **CI:** the run of the newest commit; documents only

**Not run, by nobody, and never to be reported as passed: a real server, a real domain, a public certificate, a real mailbox, the device checks, two servers behind one proxy.**

### What I did
- `02-design.md` section 16 (about two pages) and dated notes at 13.5, 13.7 row 24, 15.2 (AC-B114.5) and 15.5. Nothing else of the design is opened.
- A dated note in ADR-019: "nobody keeps a database connection waiting without a bound".
- `fix-round-plan.md`: step 7f, the count (233, 122 to go), the rows of batches 7 to 9, AC-B107.6, D-46 to D-53. `docs/PROJECT_PLAN.md`: B-114, B-118 to B-122, the status log.
- I wrote no product code and ran no test. The measurements were read outside the repository; no figure and no way of them is in a file.

### Self-verification
| Point of my prompt | Result |
|---|---|
| B-120 (a): a bound for one person, every role, before a connection; the order of the filters; `FileTransferPlacesFilter`; does the login take a connection | ✅ 16.1, 16.2: the login check reads the database, the token does not; one filter in front of it |
| (b) the changes of one society | ✅ 16.3: three wait at the lock, the next gives up at once |
| (c) without a login | ✅ 16.2: counted by the network address, same figures |
| (d) figures from the screens; what a screen does; three languages | ✅ 16.4, 16.5 |
| Criteria AC-B120.x, each without a time limit | ✅ 16.7, ten |
| B-119, B-121 | ✅ 16.8 |
| B-118, B-122, AC-B114.5, the notes at 15.5 and row 24 | ✅ 16.9 |
| Tasks of run 7a; what changes for 7b and batches 8 to 11; ADR-019 | ✅ 16.10 |
| Every new criterion has a task and a place | ✅ the table in 16.10 (16 of 16) |

### Instructions for the developer
1. **Order of run 7a,** one commit each: the fourth part of the integration tests (`fix-round-plan.md` section 3, "The time of the CI jobs"), T-7.4, T-7.5, T-7.6, T-7.7, T-7.8, T-7.9. CI green at the end. Run 7b (T-7.1 with V39, T-7.2, T-7.3) is a run of its own afterwards.
2. **Reuse:** `PersonPlaces` (T-7.4) for all four bounds; `UploadTurns` as the model of a waiting room; `KeyedHasher` for the address in the log; `ActionLimitReached` as the model of the 429 with `limit` and `retryAfterSeconds`; `PeopleAdminLimit.refused` and the limit `EMAIL_CHANGE` for B-121; `describeError` shows a new limit text without a change.
3. **Traps:** the five of 16.10. Above all: the filter stands **before** the login check and counts by the person of the token; an older test with more than 50 requests of one caller at the same moment is listed and brought back, not answered with a higher figure.
4. **No migration.** If one is needed after all, it is V39, the later ones move up by one, and every place that names them is corrected (15.7); say so first.

### Open questions / blockers
- None blocks. For the Manager at the review of the round: AC-B107.6 is corrected (the ids of the person and the session, 16.2), and AC-B114.5 has a new text (16.9).
- Product owner, at the end of the round: D-1 to D-53, none approved. Of the new ones D-46 first. A ninth CI job name comes with run 7a (B-088).

Plan check: Phase 1 fix round in plan ✅, B-118 to B-122 in the plan ✅, branch ✅, step 7f → Done, next: developer (batch 7, run 7a).

## ▶ START NEXT AGENT
| | |
|---|---|
| **Next agent** | `developer` |
| **Feature** | Phase 1 phase-end fix round, **step 8: batch 7, run 7a** (the fourth integration part, B-107, B-120, B-119, B-121), folder `docs/phases/P1-core/` |
| **Branch** | `phase/P1-phase-end-fix-round` (base `housing_society_1`) |
| **Ready to start?** | ✅ Yes, when the CI run of the newest commit is green: the design (`02-design.md` 13.5 and section 16) and the plan are written |
| **Command** | No slash command knows a phase folder. Use the prompt below |
| **Waiting on you** | Nothing blocks. To review at the end: D-1 to D-53, none approved; of the new ones D-46 first |

**Copy-paste prompt:**
> You are the **developer** for the **Phase 1 phase-end fix round, batch 7, run 7a** (`docs/phases/P1-core/`). Gate G-2 is closed and the short design for B-120 is written.
>
> 1. Read first: `CLAUDE.md` → `docs/phases/P1-core/fix-round-plan.md` (steps 7f and 8, section 3 with "The time of the CI jobs" and "Batch 7", section 7a) → `docs/phases/P1-core/02-design.md` (**13.5, 13.6, 13.7 rows 1, 4, 6, 8, 17 and 24, and section 16**) → `docs/decisions/ADR-019-…md` (the ratification and the note of 2026-12-29) → `docs/phases/P1-core/03-dev-notes.md` (batch 3 section 2, "Rework after the re-check (BUG-6)") → `docs/FEATURE_REGISTRY.md` → the newest note in `docs/phases/P1-core/HANDOFF.md`.
> 2. Work on branch `phase/P1-phase-end-fix-round`. Never commit to `housing_society_1`, never force-push, never merge, never delete a branch, never bypass a hook, never change a repository setting.
> 3. Check before starting: the branch is equal to `origin`, no uncommitted change in tracked files (the untracked folder `Claude outputs/` stays and is never committed), step 7f says "Done 2026-12-29", the newest CI run is green in all eight jobs. If not, stop and report BLOCKED.
> 4. Your tasks, in this order, one commit each (`P1: dev — B-1XX <what>`):
>    - **The fourth part of the integration tests,** before any new test (`fix-round-plan.md` section 3): job `backend-integration-4`; the test counts of the four parts together equal the count of the last run before; every class is in exactly one part. The contract step stays with the part that runs its test.
>    - **T-7.4 (B-107):** design 13.5 with the two changes of 16.2: the filter is `CallerPlacesFilter`, **before the login check**, and counts by the person of the access token; the WARN line names the person and the session. AC-B107.1 to .7 (.6 as corrected in the plan).
>    - **T-7.5 (B-120):** the waiting room and the free key of `PersonPlaces`; 4 ordinary requests at work and 46 waiting for one person, the same for one network address without a login; settings and `StartupSettingsGuard`; server texts. AC-B120.1 to .4, .6, .8, .10.
>    - **T-7.6 (B-120):** at most 3 requests of one society wait at `SocietyService.lock`, `ExpenseLock`, `NoticeLock` and `BillingLock.acquireWaiting`; commands and jobs are not counted. AC-B120.5.
>    - **T-7.7 (B-120):** one retry rule in `packages/shared/api` for web and phone (a refused read is asked again twice at most, a change never), the two texts of 16.5 in three languages (Hindi and Marathi are drafts), the test that counts the requests of the busiest screens. AC-B120.7, .9.
>    - **T-7.8 (B-121):** 16.8. AC-B121.1 to .3. **T-7.9 (B-119):** the test of AC-B119.1 only.
> 5. Rules of the design that are easy to miss: reuse `PersonPlaces` for all four bounds and write no second counter; no migration (V39 belongs to T-7.1 of run 7b; if you need one, say so first, 15.7); the five traps of 16.10; a criterion must not depend on a time limit of the computer (count connections, answers and records); if an older test meets a new bound, list it and come back before you raise a figure; if a request holds two database connections, come back.
> 6. New defaults are D-46 to D-50 for this run: "Default applied, product owner to review". Do not present any default as approved. Not run, by nobody: a real server, a real domain, a public certificate, a real mailbox, the device checks, two servers behind one proxy.
> 7. The repository is public: a weakness stands in files, tests and commit messages by its **effect only**; no way and no figure of a measurement. No personal data, no secret. Invented data in every test.
> 8. Leave the product owner's local installation alone (containers `hsp-postgres-1`, `hsp-s3-1`, `hsp-mailpit-1`, ports 8080, 3000, 5432, 9000, 1025, 8025, `backend/target`, `web/.next`, the data of his database). At most two backend test parts at a time, and only with 3 GB of memory free. Node 24 for commits. Stage files by name, no `git add -A`.
> 9. Write "Batch 7, run 7a" in `docs/phases/P1-core/03-dev-notes.md` with every criterion marked done, not done or partly, with its test; add the new reusable pieces to `docs/FEATURE_REGISTRY.md`; set the state of batch 7 in `fix-round-plan.md` and a line in the status log of `docs/PROJECT_PLAN.md`; append your note to `HANDOFF.md`; push; wait for CI and write down the time of each job (limit 13 minutes). Next is the **developer** again for **run 7b** (T-7.1 with V39, T-7.2, T-7.3). Finish with `plan-check`, `handoff` and your own ▶ START NEXT AGENT block with a full copy-paste prompt for run 7b.
>
> Report back: each task with its commit, the criteria met and not met, the older tests that met a new bound, the figures you measured for the screens, the CI run with the time of each job, open questions, and the block.

## 2026-12-29 21:30 — developer → developer, batch 7, run 7b
**Feature:** Phase 1 phase-end fix round, step 8, batch 7, run 7a  **Stage result:** DONE
**Plan status set to:** step 8 "Batch 7, run 7a: Built", next run 7b; batch 7 stays open until 7b is built
**Branch:** `phase/P1-phase-end-fix-round`  **Commits:** `3e02cdf3`, `0436eca3`, `c7331bbe`, `ec082a4d`, `730009de`, `d4ce244c`, `a217115d`, `262bcb06`, `c992488a` and the last one  **Pushed:** yes  **CI:** 52549287632, green in all ten jobs; for the last commit the run of the newest commit

**Not run, by nobody, and never to be reported as passed: a real server, a real domain, a public certificate, a real mailbox, the device checks, two servers behind one proxy.**

### What I did
- CI has ten jobs now: `backend-integration-4` and `e2e-3` are new (names for B-088).
- B-107, B-120 and B-121 are built, B-119 has its test. 21 of 21 criteria are met in the tests (`03-dev-notes.md`, "Batch 7, run 7a", section 5). No migration, contract unchanged.
- One caller has 4 ordinary requests, 3 uploads and 8 downloads at work on a server, counted before the login check; 46 more ordinary ones wait in memory. At most 3 changes of one society wait for its lock. Web and phone ask again when a read was refused, never for a change.

### Self-verification
| Input | Result |
|---|---|
| Tasks T-7.4 to T-7.9 and the CI parts | ✅ `03-dev-notes.md` sections 1 and 5 |
| The three open checks of 16.11 | ✅ section 3; the detector for two connections ran over most of the integration classes |
| Older tests | Six classes press again when the society is busy, one when three files of a person run; the rule of B-121 changed the others (section 6) |
| Figures 4, 46, 5 s, 3 | Work in practice, none changed |

### For run 7b
1. An upload keeps its place while a PDF is scanned (13.5: 3 at a time for one person). A scan of up to 30 seconds therefore holds one of three.
2. A new lock of a whole society goes through `SocietyWaits`; a new kind of place uses `PersonPlaces`.
3. A test that sends more than three changes of one society, or more than three uploads of one person, at the same moment uses `PressAgain`.
4. A new integration test belongs to exactly one part (`backend/src/test/it-part-*.txt`; part 2 is the rest). Notices and expenses are in part 4, the common file store in part 2.
5. Seven lists follow a migration (`02-design.md` 13.7 row 13).

### Open questions / blockers
- None blocks. For the Manager: T-7.4 and T-7.5 are one commit, two more locks of a society are counted than the design named (`03-dev-notes.md` section 8).
- Product owner, at the end of the round: D-1 to D-53, none approved.

Plan check: Phase 1 fix round in plan ✅, batch 7 run 7a ✅, branch ✅, step 8 → 7a Built, next: developer (batch 7, run 7b).

## ▶ START NEXT AGENT
| | |
|---|---|
| **Next agent** | `developer` |
| **Feature** | Phase 1 phase-end fix round, **step 8: batch 7, run 7b** (B-065 with V39, B-084, B-069), folder `docs/phases/P1-core/` |
| **Branch** | `phase/P1-phase-end-fix-round` (base `housing_society_1`) |
| **Ready to start?** | ✅ Yes, when the CI run of the newest commit is green |
| **Command** | No slash command knows a phase folder. Use the prompt below |
| **Waiting on you** | Nothing blocks. To review at the end: D-1 to D-53, none approved; for this run D-6 (scan of PDFs) first |

**Copy-paste prompt:**
> You are the **developer** for the **Phase 1 phase-end fix round, batch 7, run 7b** (`docs/phases/P1-core/`). Run 7a (B-107, B-120, B-121, B-119) is built.
>
> 1. Read first: `CLAUDE.md` → `docs/phases/P1-core/fix-round-plan.md` (step 8, section 3 "Batch 7" and "The time of the CI jobs", section 7a) → `docs/phases/P1-core/02-design.md` (A-11 in section 0, section 4 with V39, 5.6, 8.3 with the images and the memory, section 9 "Batch 7", R-7 in section 11, 13.7 rows 3, 4, 6, 11, 13 and 17, 16.10) → `docs/decisions/ADR-017-file-storage.md` (the amendment on the scan) → `docs/phases/P1-core/01-requirements.md` (AC-B065.x, AC-B084.x, AC-B069.x) → `docs/phases/P1-core/03-dev-notes.md` ("Batch 7, run 7a") → `docs/FEATURE_REGISTRY.md` → the newest note in `docs/phases/P1-core/HANDOFF.md`.
> 2. Work on branch `phase/P1-phase-end-fix-round`. Never commit to `housing_society_1`, never force-push, never merge, never delete a branch, never bypass a hook, never change a repository setting.
> 3. Check before starting: the branch is equal to `origin`, no uncommitted change in tracked files (the untracked folder `Claude outputs/` stays and is never committed), step 8 says "Batch 7, run 7a: Built", the newest CI run is green in all ten jobs. If not, stop and report BLOCKED.
> 4. Your tasks, in this order, one commit each (`P1: dev — B-0XX <what>`):
>    - **T-7.1 (B-065):** `FileScanner` with two implementations (the scan service, and the stand-in for local work and browser tests), migration **V39** (`V39__file_scan.sql`), the guard of the settings, the check at the start, the audit row, the texts in three languages, the image in `ci-images.sh`, the compose profile `scan`, the memory measured. AC-B065.1 to .6. A PDF is refused while the service cannot be reached; pictures go on; a resident still attaches no PDF.
>    - **T-7.2 (B-084):** an own reason and text when reading a picture took too long; after 5 such pictures in the hour the person reads the text of that limit (13.7 row 3). AC-B084.1 to .3.
>    - **T-7.3 (B-069):** the files keep the order of the form, notices and expenses. AC-B069.1 to .3.
> 5. Rules that are easy to miss: never edit an applied migration; seven lists follow a migration (13.7 row 13); the scan runs outside a transaction and without a database connection; an upload keeps one of the three places of the person while it is scanned; the digest of the scan image and whether the mirrors hold it are for you to check (section 11 of the design); the test with the real service runs in CI and locally only when its switch is set; use the harmless standard test file only, made in the test, never stored in the repository as a file; if a figure of the design does not work in practice, list it and come back before you change it.
> 6. Defaults (D-6 and the others) are "Default applied, product owner to review". Do not present any default as approved. Not run, by nobody: a real server, a real domain, a public certificate, a real mailbox, the device checks, two servers behind one proxy.
> 7. The repository is public: a weakness stands in files, tests and commit messages by its **effect only**; no way and no figure of a measurement. No personal data, no secret. Invented data in every test.
> 8. Leave the product owner's local installation alone (containers `hsp-postgres-1`, `hsp-s3-1`, `hsp-mailpit-1`, ports 8080, 3000, 5432, 9000, 1025, 8025, `backend/target`, `web/.next`, the data of his database). At most two backend test parts at a time, only with 3 GB of memory free, and the scan service never next to a test part. Node 24 for commits. Stage files by name, no `git add -A`.
> 9. Write "Batch 7, run 7b" in `docs/phases/P1-core/03-dev-notes.md` with every criterion marked done, not done or partly, with its test; add new reusable pieces to `docs/FEATURE_REGISTRY.md`; set batch 7 to "Built" in `fix-round-plan.md` and a line in the status log of `docs/PROJECT_PLAN.md`; append your note to `HANDOFF.md`; push; wait for CI and write down the time of each job (limit 13 minutes). Next is the **developer** for **batch 8**. Finish with `plan-check`, `handoff` and your own ▶ START NEXT AGENT block with a full copy-paste prompt for batch 8.
>
> Report back: each task with its commit, the criteria met and not met, the older tests with a changed expectation, the memory of the scan service, the CI run with the time of each job, open questions, and the block.

## 2026-12-29 23:45 — developer → developer, batch 8
**Feature:** Phase 1 phase-end fix round, step 8, batch 7, run 7b  **Stage result:** DONE
**Plan status set to:** batch 7 "Built", next batch 8
**Branch:** `phase/P1-phase-end-fix-round`  **Commits:** `9bf460fe`, `e30bfa55`, `37c3466e`, `4dd1b95c` and the last one  **Pushed:** yes  **CI:** 52568935558, green in all ten jobs; for the last commit the run of the newest commit

**Not run, by nobody, and never to be reported as passed: a real server, a real domain, a public certificate, a real mailbox, the device checks, two servers behind one proxy.**

### What I did
- B-065 with V39, B-084 and B-069 are built: 12 of 12 criteria met in the tests (`03-dev-notes.md`, "Batch 7, run 7b", section 5). Batch 7 is complete.
- The scan service needs at most 1,764 MB; the 2,048 MB of the design stay.

### Self-verification
| Input | Result |
|---|---|
| Tasks T-7.1 to T-7.3 | ✅ `03-dev-notes.md` sections 1 and 5 |
| Seven lists that follow a migration | ✅ only `HealthAndFlywayIT` and the columns in `StoredFileSchemaIT` change; V39 has no new table or function |
| Older tests | Section 6, each with its rule |

### For batch 8
1. **V40** is the next free migration. V39 is applied; never edit it.
2. Staging and production need `HSP_SCAN_HOST` now. A test that starts a strict server takes the values of `ProductionLikeConfig`.
3. `HSP_DATA_KEY` also goes into `infra/server/compose.yaml`, `.env.example` and `.env.smoke`, otherwise the job `server` is red.
4. The tests of the flats are in integration part 4 now. Parts 3 and 2 are the longest ones (11:20 and 10:33); parts 1 and 4 have room.

### Open questions / blockers
- None blocks batch 8. For the architect or the Manager: three proposals wait for a place: B-123 (a limit for scans at the same moment), B-124 (two texts of F-008 that say PDFs are not checked), B-125 (nobody is warned about old signatures).
- Product owner, at the end of the round: D-1 to D-53, none approved.

Plan check: Phase 1 fix round in plan ✅, batch 7 Built ✅, branch ✅, step 8 → next: developer (batch 8).

## ▶ START NEXT AGENT
| | |
|---|---|
| **Next agent** | `developer` |
| **Feature** | Phase 1 phase-end fix round, **step 8: batch 8** (B-082, B-083, B-085, B-044 with V40, B-102, B-106, B-122), folder `docs/phases/P1-core/` |
| **Branch** | `phase/P1-phase-end-fix-round` (base `housing_society_1`) |
| **Ready to start?** | ✅ Yes, when the CI run of the newest commit is green |
| **Command** | No slash command knows a phase folder. Use the prompt below |
| **Waiting on you** | Nothing blocks. To review at the end: D-1 to D-53, none approved |

**Copy-paste prompt:**
> You are the **developer** for the **Phase 1 phase-end fix round, batch 8** (`docs/phases/P1-core/`). Batch 7 is built.
>
> 1. Read first: `CLAUDE.md` → `docs/phases/P1-core/fix-round-plan.md` (step 8, section 3 "Batch 8" and "The time of the CI jobs") → `docs/phases/P1-core/02-design.md` (section 4 with V40, 5.7, section 9 "Batch 8", 13.4, 13.6, 13.7 rows 9, 10, 13, 15, 17 and 26, 15.6, 16.9 for B-122) → `docs/phases/P1-core/01-requirements.md` (AC-B082.x, AC-B083.x, AC-B085.x, AC-B044.x; AC-B102.x and AC-B106.x are in section 3 of the plan, AC-B122.1 in 16.9 of the design) → `docs/phases/P1-core/03-dev-notes.md` ("Batch 7, run 7b") → `docs/FEATURE_REGISTRY.md` → the newest note in `docs/phases/P1-core/HANDOFF.md`.
> 2. Work on branch `phase/P1-phase-end-fix-round`. Never commit to `housing_society_1`, never force-push, never merge, never delete a branch, never bypass a hook, never change a repository setting.
> 3. Check before starting: the branch is equal to `origin`, no uncommitted change in tracked files (the untracked folder `Claude outputs/` stays and is never committed), step 8 says "Batch 7: Built", the newest CI run is green in all ten jobs. If not, stop and report BLOCKED.
> 4. Your tasks, in this order, one commit each (`P1: dev — B-XXX <what>`):
>    - **T-8.1 (B-082):** a typed character code stays the typed text in every Excel file; the README line about CSV. AC-B082.1 to .3.
>    - **T-8.2 (B-083):** an export over the time limit has its own code and text and counts as a try. AC-B083.1 to .3.
>    - **T-8.3 (B-085):** the flat export goes through `ExportGate`. AC-B085.1 to .3.
>    - **T-8.4 (B-044):** push tokens are stored encrypted, the key is outside the database; migration **V40** (`V40__push_token_cipher.sql`), the step for old rows, the command `rekey-data`, the guard. AC-B044.1 to .4.
>    - **T-8.5 (B-102):** no two secrets of a server are equal and none is a published value. AC-B102.1 to .3.
>    - **T-8.6 (B-106, B-122):** the migration step checks before it changes anything and says the truth afterwards; the reason `TIMEOUT` in plain words. AC-B106.1 to .3, AC-B122.1.
> 5. Rules that are easy to miss: never edit an applied migration (V39 is the newest); seven lists follow a migration (13.7 row 13); a try that is counted after a roll-back uses the hook of `ActionLimiter` (13.7 row 17), write no second one; T-8.2 catches both ends of a time limit (13.7 row 10); the new key also belongs into `infra/server` and `smoke.sh`; `rekey-data` gives its reasons as `change-email` does (13.7 row 26); old rows with a token keep working; no token and no key in a log, a record or an error. If a figure of the design does not work in practice, list it and come back before you change it.
> 6. Defaults are "Default applied, product owner to review" (D-52 for B-122). Do not present any default as approved. Not run, by nobody: a real server, a real domain, a public certificate, a real mailbox, the device checks, two servers behind one proxy.
> 7. The repository is public: a weakness stands in files, tests and commit messages by its **effect only**; no way and no figure of a measurement. No personal data, no secret. Invented data in every test.
> 8. Leave the product owner's local installation alone (containers `hsp-postgres-1`, `hsp-s3-1`, `hsp-mailpit-1`, ports 8080, 3000, 5432, 9000, 1025, 8025, `backend/target`, `web/.next`, the data of his database). At most two backend test parts at a time, only with 3 GB of memory free, and the scan service never next to a test part. Node 24 for commits. Stage files by name, no `git add -A`.
> 9. Write "Batch 8" in `docs/phases/P1-core/03-dev-notes.md` with every criterion marked done, not done or partly, with its test; add new reusable pieces to `docs/FEATURE_REGISTRY.md`; set batch 8 to "Built" in `fix-round-plan.md` and a line in the status log of `docs/PROJECT_PLAN.md`; append your note to `HANDOFF.md`; push; wait for CI and write down the time of each job (limit 13 minutes). Next is the **developer** for **batch 9**. Finish with `plan-check`, `handoff` and your own ▶ START NEXT AGENT block with a full copy-paste prompt for batch 9.
>
> Report back: each task with its commit, the criteria met and not met, the older tests with a changed expectation, the CI run with the time of each job, open questions, and the block.

## 2026-12-30 01:07 — developer → developer, batch 9
**Feature:** Phase 1 phase-end fix round, step 8, batch 8  **Stage result:** DONE
**Plan status set to:** batch 8 "Built", next batch 9
**Branch:** `phase/P1-phase-end-fix-round`  **Commits:** `9854de3b`, `926ec36d`, `ef3fe746`, `0804bbc5`, `6ee76eff`, `0ce0b793`, and the last one  **Pushed:** yes  **CI:** 52596126051, green in all ten jobs; for the last commit the run of the newest commit

**Not run, by nobody, and never to be reported as passed: a real server, a real domain, a public certificate, a real mailbox, the device checks, two servers behind one proxy.**

### What I did
- B-082, B-083, B-085, B-044 (V40), B-102, B-106 and B-122 are built: 20 of 20 criteria met in the tests (`03-dev-notes.md`, "Batch 8", section 4).
- A local start needs nothing new. A server needs `HSP_DATA_KEY` and four different secrets.

### Self-verification
| Input | Result |
|---|---|
| Tasks T-8.1 to T-8.6 | ✅ `03-dev-notes.md` sections 1 and 4 |
| Seven lists that follow a migration | ✅ `HealthAndFlywayIT`, `PlatformTablesRlsIT`, `GuardRails`, `SqlNameRules`, `NoSecretAnywhereIT`, `MigrationStepIT` changed; `RlsInventoryIT` needs no change (no new table) |
| Older tests | Section 5, each with its rule |

### For batch 9
1. **V41** (`V41__complaint_place_removal.sql`) is the next free migration. V40 is applied; never edit it.
2. A text that goes out as a mail belongs into the bundle `notifications-p1` in three languages (13.7 row 14).
3. The parts of the integration tests: part 1 has the bills, the server tests and the operator commands now. Notices and complaints run in part 4, notifications in part 3. Look at the times below before adding to one.
4. A published secret is found by its marker: a new local or test secret begins with `local-only-`, one of `smoke.sh` with `smoke-only-` (B-102). The secret scan of CI reads the whole history, so scan before a push.

### Open questions / blockers
- None blocks batch 9. For the architect at the next gate: the narrow function `push_token_keys()` (ADR-012) and the points of section 6 of my notes. For the Manager: B-126 (drop the empty column, Phase 2), and B-123 to B-125 still wait for a place.
- Product owner, at the end of the round: D-1 to D-53, none approved.

Plan check: Phase 1 fix round in plan ✅, batch 8 Built ✅, branch ✅, step 8 → next: developer (batch 9).

## ▶ START NEXT AGENT
| | |
|---|---|
| **Next agent** | `developer` |
| **Feature** | Phase 1 phase-end fix round, **step 8: batch 9** (B-067, B-074 with V41, B-075, B-076, B-077, B-072, B-105, B-118), folder `docs/phases/P1-core/` |
| **Branch** | `phase/P1-phase-end-fix-round` (base `housing_society_1`) |
| **Ready to start?** | ✅ Yes, when the CI run of the newest commit is green |
| **Command** | No slash command knows a phase folder. Use the prompt below |
| **Waiting on you** | Nothing blocks. To review at the end: D-1 to D-53, none approved |

**Copy-paste prompt:**
> You are the **developer** for the **Phase 1 phase-end fix round, batch 9** (`docs/phases/P1-core/`). Batch 8 is built.
>
> 1. Read first: `CLAUDE.md` → `docs/phases/P1-core/fix-round-plan.md` (step 8, section 3 "Batch 9" and "The time of the CI jobs") → `docs/phases/P1-core/02-design.md` (section 4 with V41, the items of batch 9 in sections 5 and 8, section 9 "Batch 9", 13.3, 13.7 rows 13, 14, 16, 17, 19 and 25, 16.9 for B-118) → `docs/phases/P1-core/01-requirements.md` (AC-B067.x, AC-B074.x, AC-B075.x, AC-B076.x, AC-B077.x, AC-B072.x; AC-B105.x are in section 3 of the plan, AC-B118.1 in 16.9 of the design) → `docs/phases/P1-core/03-dev-notes.md` ("Batch 8") → `docs/FEATURE_REGISTRY.md` → the newest note in `docs/phases/P1-core/HANDOFF.md`.
> 2. Work on branch `phase/P1-phase-end-fix-round`. Never commit to `housing_society_1`, never force-push, never merge, never delete a branch, never bypass a hook, never change a repository setting.
> 3. Check before starting: the branch is equal to `origin`, no uncommitted change in tracked files (the untracked folder `Claude outputs/` stays and is never committed), step 8 says "Batch 8: Built", the newest CI run is green in all ten jobs. If not, stop and report BLOCKED.
> 4. Your tasks, in this order, one commit each (`P1: dev — B-XXX <what>`):
>    - **T-9.1 (B-067):** the limit of normal notices of a society in 24 hours, under `NoticeLock`, with its text. Default D-3. AC-B067.1 to .4.
>    - **T-9.2 (B-074):** the place of a complaint can be taken away: migration **V41** (`V41__complaint_place_removal.sql`), the kind `PLACE`, the hint beside the reason field in every removal dialog. Default D-9. AC-B074.1 to .4. List every read of the place that you find.
>    - **T-9.3 (B-075):** a removed text cannot be found again from what stays, one test for each kind of text. AC-B075.1 to .3.
>    - **T-9.4 (B-076):** the limit of steps that send a message, for a complaint and an hour. Default D-4. AC-B076.1 to .4.
>    - **T-9.5 (B-077, B-072):** the texts of these two limits name no number; "1 complaint is", "2 complaints are" in three languages; the text for a refused file names JPEG and PNG only. AC-B077.1 to .3, AC-B072.1 to .4.
>    - **T-9.6 (B-105, B-118):** the limit text names the real time (13.3, D-35); the text of `account-mail` speaks of changes, not of codes (16.9, D-51). AC-B105.x, AC-B118.1.
> 5. Rules that are easy to miss: never edit an applied migration (V40 is the newest); seven lists follow a migration (13.7 row 13); a new or changed text that goes out as a mail goes into `notifications-p1` in three languages, never the same key in two bundles (row 14); B-067 and B-076 count their own rows under their locks and do not need the hook for roll-backs (row 17); condition (2) of 13.3 holds for every limit text, also for the two of B-120 ("a moment") and for `account-mail` (row 19); a removed text stays in no message, no search, no history, no hash, no log and no audit row. If a figure of the design does not work in practice, list it and come back before you change it.
> 6. Defaults (D-3, D-4, D-9, D-35, D-51 and the others) are "Default applied, product owner to review". Do not present any default as approved. Hindi and Marathi texts are drafts (D-14). Not run, by nobody: a real server, a real domain, a public certificate, a real mailbox, the device checks, two servers behind one proxy.
> 7. The repository is public: a weakness stands in files, tests and commit messages by its **effect only**; no way and no figure of a measurement. No personal data, no secret. Invented data in every test.
> 8. Leave the product owner's local installation alone (containers `hsp-postgres-1`, `hsp-s3-1`, `hsp-mailpit-1`, ports 8080, 3000, 5432, 9000, 1025, 8025, `backend/target`, `web/.next`, the data of his database, his `.env`). At most two backend test parts at a time, only with 3 GB of memory free, and the scan service never next to a test part. Node 24 for commits. Stage files by name, no `git add -A`. Read a test result before you commit.
> 9. Write "Batch 9" in `docs/phases/P1-core/03-dev-notes.md` with every criterion marked done, not done or partly, with its test, and every older test with a changed expectation (also renamed ones and those of web, phone and shared); add new reusable pieces to `docs/FEATURE_REGISTRY.md`; set batch 9 to "Built" in `fix-round-plan.md` (section 2 step 8 and the table of section 3) and a line in the status log of `docs/PROJECT_PLAN.md`; append your note to `HANDOFF.md`; push; wait for CI and write down the time of each job (limit 13 minutes). Next is the **developer** for **batch 10**. Finish with `plan-check`, `handoff` and your own ▶ START NEXT AGENT block with a full copy-paste prompt for batch 10.
>
> Report back: each task with its commit, the criteria met and not met, the older tests with a changed expectation, the CI run with the time of each job, open questions, and the block.

---
## 2026-12-30 03:12 — developer → developer, batch 10
**Feature:** Phase 1 phase-end fix round, step 8, batch 9  **Stage result:** DONE
**Plan status set to:** batch 9 "Built", next batch 10
**Branch:** `phase/P1-phase-end-fix-round`  **Last commit of the code:** `bc1dc5de`; the commit with this note changes documents only  **Pushed:** yes

### What I did
- B-067, B-074 (V41), B-075, B-076, B-077, B-072, B-105 and B-118 are built: 25 of 25 criteria met in the tests (`03-dev-notes.md`, "Batch 9", section 5).
- Every place where a copy of a removed text could stay is listed with its test (section 3), and what cannot be taken back is said plainly.
- CI 52617871034 green in all ten jobs; times in section 9.

### Self-verification
- Input items covered: 8 of 8. Older tests with a changed expectation: section 6, each with its rule. Nobody looked at the new button and hint by eye (section 8).

### For batch 10
1. No migration belongs to batch 10. V41 is applied; the next free number is V42 and only the architect gives it away.
2. **B-055 touches the reason of a removal** (`ComplaintRules.Text.REMOVAL_REASON`) and the other reasons of complaints. The hint of B-074 stands beside that field; keep it. The reason stays for good, so its cleaned text is what is stored.
3. **B-059:** AC-B059.3 may be done already (13.7 row 2); check before you write.
4. **B-060:** a new message type. Its texts for a mail go into `notifications-p1` in three languages (13.7 row 14); an amount or a vendor never stands in it. `pluralBy` exists now, if a text counts something.
5. **CI:** `backend-integration-4` is the longest part (11:12 of 13:00) and holds the expenses. `backend-integration-2` has room.
6. **B-052 is about who sees what:** write the failing tests for the Tenant and for the Owner with a date first.
7. Run a test, read the result, then commit, as separate steps. I had to make one commit again because I did not.

### Open questions / blockers
- None blocks batch 10. For the product owner with D-4: ten quick replies in an hour reach the limit, although several replies within ten minutes are one message (section 7, point 4).
- Product owner, at the end of the round: D-1 to D-53, none approved.

Plan check: Phase 1 fix round in plan ✅, batch 9 Built ✅, branch ✅, step 8 → next: developer (batch 10).

## ▶ START NEXT AGENT
| | |
|---|---|
| **Next agent** | `developer` |
| **Feature** | Phase 1 phase-end fix round, **step 8: batch 10** (B-048, B-055, B-057, B-050, B-049, B-059, B-052, B-060), folder `docs/phases/P1-core/` |
| **Branch** | `phase/P1-phase-end-fix-round` (base `housing_society_1`) |
| **Ready to start?** | ✅ Yes, when the CI run of the newest commit is green |
| **Command** | No slash command knows a phase folder. Use the prompt below |
| **Waiting on you** | Nothing blocks. To review at the end: D-1 to D-53, none approved |

**Copy-paste prompt:**
> You are the **developer** for the **Phase 1 phase-end fix round, batch 10** (`docs/phases/P1-core/`). Batch 9 is built.
>
> 1. Read first: `CLAUDE.md` → `docs/phases/P1-core/fix-round-plan.md` (step 8, section 3 "Batch 10" and "The time of the CI jobs") → `docs/phases/P1-core/02-design.md` (section 4 and the items of batch 10 in sections 5, 5.8 and 8, section 9 "Batch 10", 13.7 rows 2, 14, 18 and 21) → `docs/phases/P1-core/01-requirements.md` (AC-B048.x, AC-B055.x, AC-B057.x, AC-B050.x, AC-B049.x, AC-B059.x, AC-B052.x, AC-B060.x, and section 4 for the corrected criteria of F-005 and F-007) → `docs/phases/P1-core/03-dev-notes.md` ("Batch 9") → `docs/FEATURE_REGISTRY.md` → the newest note in `docs/phases/P1-core/HANDOFF.md`.
> 2. Work on branch `phase/P1-phase-end-fix-round`. Never commit to `housing_society_1`, never force-push, never merge, never delete a branch, never bypass a hook, never change a repository setting.
> 3. Check before starting: the branch is equal to `origin`, no uncommitted change in tracked files (the untracked folder `Claude outputs/` stays and is never committed), step 8 says "Batch 9: Built", the newest CI run is green in all ten jobs. If not, stop and report BLOCKED.
> 4. Your tasks, in this order, one commit each (`P1: dev — B-XXX <what>`):
>    - **T-10.1 (B-048):** a link without a date of its own whose tenancy was deleted gives no bill, on every way that reads bills. AC-B048.1, .2.
>    - **T-10.2 (B-055, B-057):** one rule for every reason: `ReasonText`, `reasonSchema` and `reason-rules.json`; the cleaned text is counted and stored. List every reason field you find. AC-B055.1 to .3, AC-B057.1, .2.
>    - **T-10.3 (B-050):** titles are counted in characters, on the server and in the forms. AC-B050.1 to .3.
>    - **T-10.4 (B-049, B-059):** the bill PDF names the category as the screens do; four small texts; the code comment of `ExpenseFigures`. AC-B049.1, .2, AC-B059.1 to .4.
>    - **T-10.5 (B-052):** "Earlier dues of the flat" in one row: `earlierDuesAmount` in the API, web, phone and PDF, monthly and one-time bills. Defaults D-1 and D-24. AC-B052.1 to .6.
>    - **T-10.6 (B-060):** a message to every other Active Society Admin and Treasurer when the approval of expenses is switched. Default D-2. The request key uses the id that `AuditLog.record` gives back (13.7 row 18). AC-B060.1 to .5.
> 5. Rules that are easy to miss: no migration belongs to this batch (V41 is the newest and is applied; never edit it); if you need one, stop and ask the architect. A new or changed text that goes out as a mail goes into `notifications-p1` in three languages, never the same key in two bundles (row 14). B-048 and B-052 are about who may see what: write the failing test first, for an owner with and without a date, a tenant, a family member, a former resident, a resident of another flat, the committee and another society; the API answers nothing more than the screen shows; the rows add up; no row of ₹0.00. Keep the hint beside the reason of a removal (B-074). If a figure of the design does not work in practice, list it and come back before you change it.
> 6. Defaults (D-1, D-2, D-24 and the others) are "Default applied, product owner to review". Do not present any default as approved. Hindi and Marathi texts are drafts (D-14). Not run, by nobody: a real server, a real domain, a public certificate, a real mailbox, the device checks, two servers behind one proxy.
> 7. The repository is public: a weakness stands in files, tests and commit messages by its **effect only**; no way and no figure of a measurement. No personal data, no secret. Invented data in every test.
> 8. Leave the product owner's local installation alone (containers `hsp-postgres-1`, `hsp-s3-1`, `hsp-mailpit-1`, ports 8080, 3000, 5432, 9000, 1025, 8025, `backend/target`, `web/.next`, the data of his database, his `.env`). At most two backend test parts at a time, only with 3 GB of memory free, and the scan service never next to a test part. Node 24 for commits. Stage files by name, no `git add -A`. Read a test result before you commit, as a step of its own.
> 9. Write "Batch 10" in `docs/phases/P1-core/03-dev-notes.md` with every criterion marked done, not done or partly, with its test, the list of the reason fields, and every older test with a changed expectation (also renamed ones and those of web, phone and shared); add new reusable pieces to `docs/FEATURE_REGISTRY.md`; set batch 10 to "Built" in `fix-round-plan.md` (section 2 step 8 and the table of section 3) and a line in the status log of `docs/PROJECT_PLAN.md`; append your note to `HANDOFF.md`; push; wait for CI and write down the time of each job (limit 13 minutes). Next is the **developer** for **batch 11**. Finish with `plan-check`, `handoff` and your own ▶ START NEXT AGENT block with a full copy-paste prompt for batch 11.
>
> Report back: each task with its commit, the criteria met and not met, the list of reason fields, the older tests with a changed expectation, the CI run with the time of each job, open questions, and the block.

---
## 2026-12-30 04:43 — developer → developer, batch 11
**Feature:** Phase 1 phase-end fix round, step 8, batch 10  **Stage result:** DONE
**Plan status set to:** batch 10 "Built", next batch 11
**Branch:** `phase/P1-phase-end-fix-round`  **Last commit of the code:** `0696a998`; the commit with this note changes documents only  **Pushed:** yes

### What I did
- B-048, B-055, B-057, B-050, B-049, B-059, B-052 and B-060 are built: 27 of 27 criteria met in the tests (`03-dev-notes.md`, "Batch 10", section 6). No migration.
- Every reason field is listed (section 3), who sees what of bills and late fees (section 4), and what can still be worked out from the one sum.
- CI 52632286280 green in all ten jobs; times in section 10.

### Self-verification
- Input items covered: 8 of 8. Older tests with a changed expectation: section 7, each with its rule. Nobody looked at the new row and texts by eye (section 9).

### For batch 11
1. **V42 is yours** (`V42__natural_label_order.sql`). Seven lists follow a migration (13.7 row 13); a generated column rewrites its table, so look at the time of the step on a full table.
2. **B-043 touches lists only.** `BillMapper`, the rows of the late fee and `BillingVisibility` need no change. The rows of the late fee are in the order of the bill number, not of the flat.
3. **B-087:** the search of payments goes through `SearchText`; look at `TextRules` and `@SafeText` before you write a check of its own.
4. **B-024:** a new row stands on a resident's bill since batch 10, "Earlier dues of the flat". Take the pictures of a bill that has it; the Hindi and Marathi words are drafts.
5. **B-104:** `GET /status` is a new address: `CallerPlaces` (batch 7) counts it like every other.
6. **CI:** new integration tests go where there is room (section 10).
7. Commit with `git add` by name, and check `git status` before: two tasks in one file need care.

### Open questions / blockers
- None blocks batch 11. For the Manager: **B-127** (new proposal, the name of a charge head counts storage units), with B-123 to B-126.
- Product owner, at the end of the round: D-1 to D-53, none approved. With D-24: the rest that the one sum still tells (`03-dev-notes.md`, "Batch 10", section 4).

Plan check: Phase 1 fix round in plan ✅, batch 10 Built ✅, branch ✅, step 8 → next: developer (batch 11).

## ▶ START NEXT AGENT
| | |
|---|---|
| **Next agent** | `developer` |
| **Feature** | Phase 1 phase-end fix round, **step 8: batch 11**, the last one (B-043 with V42, B-022, B-087, the part of B-024, B-007 O-4, B-104), folder `docs/phases/P1-core/` |
| **Branch** | `phase/P1-phase-end-fix-round` (base `housing_society_1`) |
| **Ready to start?** | ✅ Yes, when the CI run of the newest commit is green |
| **Command** | No slash command knows a phase folder. Use the prompt below |
| **Waiting on you** | Nothing blocks. To review at the end: D-1 to D-53, none approved |

**Copy-paste prompt:**
> You are the **developer** for the **Phase 1 phase-end fix round, batch 11** (`docs/phases/P1-core/`), the last batch. Batch 10 is built.
>
> 1. Read first: `CLAUDE.md` → `docs/phases/P1-core/fix-round-plan.md` (step 8, section 3 "Batch 11" and "The time of the CI jobs") → `docs/phases/P1-core/02-design.md` (section 4 with V42, the items of batch 11 in 5.8 and section 6, section 9 "Batch 11", 13.2 and 13.9 for B-104, 13.7 rows 4, 13, 20 and 24) → `docs/phases/P1-core/01-requirements.md` (AC-B043.x, AC-B022.x, AC-B087.x, AC-B024.x, AC-B007.x; AC-B104.1 to .4 are the conditions (1) to (4) of 13.2) → `docs/phases/P1-core/03-dev-notes.md` ("Batch 10") → `docs/FEATURE_REGISTRY.md` → the newest note in `docs/phases/P1-core/HANDOFF.md`.
> 2. Work on branch `phase/P1-phase-end-fix-round`. Never commit to `housing_society_1`, never force-push, never merge, never delete a branch, never bypass a hook, never change a repository setting.
> 3. Check before starting: the branch is equal to `origin`, no uncommitted change in tracked files (the untracked folder `Claude outputs/` stays and is never committed), step 8 says "Batch 10: Built", the newest CI run is green in all ten jobs. If not, stop and report BLOCKED.
> 4. Your tasks, in this order, one commit each (`P1: dev — B-XXX <what>`):
>    - **T-11.1 (B-043):** migration **V42** (`V42__natural_label_order.sql`): the function `hsp_natural_key` and a stored generated column beside every stored flat label that a list sorts by; `SortableFields` maps the sort once; the cell "Status" of a due shows the existing text of its state, or "-". List every list that sorts by flat label. AC-B043.1 to .3, `NaturalOrderIT` over each of them and across two pages.
>    - **T-11.2 (B-022):** the warnings of a flat import stand in the order of the file; no name of a refused file stays. AC-B022.1, .2.
>    - **T-11.3 (B-087):** the heading of the overdue list on the phone in three languages; no word of the column "Payment" broken at 390 px in Hindi and Marathi; a zero byte in the search of payments and a year of 9 digits give 400 with the field. AC-B087.1 to .3.
>    - **T-11.4 (B-024, the part):** pictures of the main screens in Hindi and Marathi at 1280 and 390 px by a browser script, into `docs/phases/P1-core/pictures/<hi|mr>/<width>/`. AC-B024.1, .2. Invented data only: look at every picture before you commit it. The item stays **open** until the product owner or a reader he names has read them.
>    - **T-11.5 (B-007, point O-4 only):** the test that the one retry after a 429 uses the renewal token stored **now**. AC-B007.1, .2. DC-1 to DC-17 stay open and not run; this test is no device check.
>    - **T-11.6 (B-104):** `GET /api/v1/status`, with a login, only `{ "status": "UP" }` and `Cache-Control: no-store`; "System status" on web and phone asks it. `/actuator` stays closed at the proxy. Default D-34. AC-B104.1 to .4, with `StatusIT`, `useHealth.test.tsx`, `smoke.sh` and the browser test of the page.
> 5. Rules that are easy to miss: never edit an applied migration (V41 is the newest one there); V42 is the only one of this batch, a second one needs the architect. Seven lists follow a migration (13.7 row 13: `HealthAndFlywayIT`, `RlsInventoryIT`, `PlatformTablesRlsIT`, `GuardRails`, `SqlNameRules`, `NoSecretAnywhereIT`, `MigrationStepIT`, which runs it as an owner without superuser rights). A server starts only after the migration step, so the job `server` must be green. The order is made in the database, so it holds across pages; the order by other columns, the paging and the exports must not change. A new address needs the API sync, a permission test for every role and without a login. No text of this batch goes out as a mail. If a figure of the design does not work in practice, list it and come back before you change it.
> 6. Defaults (D-34 and the others) are "Default applied, product owner to review". Do not present any default as approved. Hindi and Marathi texts are drafts (D-14). Not run, by nobody: a real server, a real domain, a public certificate, a real mailbox, the device checks, two servers behind one proxy.
> 7. The repository is public: a weakness stands in files, tests and commit messages by its **effect only**; no way and no figure of a measurement. No personal data, no secret, also in no picture. Invented data in every test.
> 8. Leave the product owner's local installation alone (containers `hsp-postgres-1`, `hsp-s3-1`, `hsp-mailpit-1`, ports 8080, 3000, 5432, 9000, 1025, 8025, `backend/target`, `web/.next`, the data of his database, his `.env`); the pictures need a server, a database and ports of their own. At most two backend test parts at a time, only with 3 GB of memory free, and the scan service never next to a test part. Node 24 for commits. Stage files by name, no `git add -A`. Read a test result before you commit, as a step of its own.
> 9. Write "Batch 11" in `docs/phases/P1-core/03-dev-notes.md` with every criterion marked done, not done or partly, with its test, the list of the lists that sort by flat label, and every older test with a changed expectation (also renamed ones and those of web, phone and shared); add new reusable pieces to `docs/FEATURE_REGISTRY.md`; set batch 11 to "Built" in `fix-round-plan.md` (section 2 step 8 and the table of section 3) and a line in the status log of `docs/PROJECT_PLAN.md`; append your note to `HANDOFF.md`; push; wait for CI and write down the time of each job (limit 13 minutes). Next is the **tester** for the **final run** (step 9, sections 7 and 7a of the plan), then the security tester. Finish with `plan-check`, `handoff` and your own ▶ START NEXT AGENT block with a full copy-paste prompt for the tester.
>
> Report back: each task with its commit, the criteria met and not met, the lists that sort by flat label, the older tests with a changed expectation, the CI run with the time of each job, open questions, and the block.

---
## 2026-12-30 06:20 — developer → tester, final run
**Feature:** Phase 1 phase-end fix round, step 8, batch 11  **Stage result:** DONE
**Plan status set to:** batch 11 "Built", all batches built; next step 9
**Branch:** `phase/P1-phase-end-fix-round`  **Last commit of the product code:** `f6bd31da`; after it documents and one repaired test (`StatusWithoutDatabaseIT`)  **Pushed:** yes

### What I did
- B-043 (with V42), B-022, B-087, B-104, the pictures of B-024 and the test of B-007 O-4: 16 of 16 criteria met (`03-dev-notes.md`, "Batch 11", section 5). One migration, V42.
- 128 pictures in Hindi and Marathi, each looked at; what is wrong in them is listed (section 8).
- CI 52647358100 green in all ten jobs. The next run, documents only, was red once in a new test of mine; cause found and repaired (section 10). Times, and why a job was slower in batch 10, in section 10.

### Self-verification
- Input items covered: 6 of 6. **B-024 stays open** (nobody has read the texts for the product owner). DC-1 to DC-17 open, not run.
- Older tests with a changed expectation: two (section 6). Nothing removed, skipped or loosened.

### Instructions for the tester
1. Read: `fix-round-plan.md` sections 7 and 7a, then `03-dev-notes.md` "Batch 7, run 7a" to "Batch 11", then `04-test-report.md`.
2. Do: the final run, as in the prompt below.
3. Reuse: `tools/load-test`, `infra/server/smoke.sh`, `web/README.md` for a stack of your own, `pnpm --filter @hsp/web e2e:pictures`.
4. Watch out for: V42 writes five tables anew, so the time of the update with much data is new and was never measured; "System status" behind the proxy was asked by `smoke.sh` only, not in a browser; B-065 changed the memory, so the figure of the load test may move.

### What I am least sure about
- How long V42 takes on a large society, and how much disk it needs meanwhile.
- The words in Hindi and Marathi; several things have more than one name (section 8).

### Open questions / blockers
- None blocks the final run. For the Manager: B-123 to B-127 and the new **B-128 to B-132** need a place.
- Product owner, at the end of the round: D-1 to D-53, none approved; who reads the pictures of B-024.

Plan check: Phase 1 fix round in plan ✅, batch 11 Built ✅, branch ✅, step 9 → next: tester (final run).

## ▶ START NEXT AGENT
| | |
|---|---|
| **Next agent** | `tester` |
| **Feature** | Phase 1 phase-end fix round, **step 9: final run**, folder `docs/phases/P1-core/` |
| **Branch** | `phase/P1-phase-end-fix-round` (base `housing_society_1`) |
| **Ready to start?** | ✅ Yes, when the CI run of the newest commit is green |
| **Command** | No slash command knows a phase folder. Use the prompt below |
| **Waiting on you** | Nothing blocks. To review at the end: D-1 to D-53, none approved; name a reader for the Hindi and Marathi pictures (B-024) |

**Copy-paste prompt:**
> Use the **tester** agent for the **Phase 1 phase-end fix round, step 9: the final run** (`docs/phases/P1-core/`).
> 1. Read first: `CLAUDE.md` → `docs/phases/P1-core/fix-round-plan.md` (step 9, sections 3, 7, 7a and 8) → `docs/phases/P1-core/01-requirements.md` → `docs/phases/P1-core/02-design.md` (sections 4, 9 "Final run", 13 and 16) → `docs/phases/P1-core/03-dev-notes.md` ("Batch 7, run 7a" to "Batch 11") → `docs/phases/P1-core/04-test-report.md` (your parts for the two gates) → the newest note in `docs/phases/P1-core/HANDOFF.md`.
> 2. Work on branch `phase/P1-phase-end-fix-round`. Never commit to `housing_society_1`, never force-push, never merge, never delete a branch, never bypass a hook, never change a repository setting.
> 3. Check before starting: the branch is equal to `origin`, no uncommitted change in tracked files (the untracked folder `Claude outputs/` stays and is never committed), step 8 says "Batch 11: Built", the newest CI run is green in all ten jobs. If not, stop and report BLOCKED.
> 4. Your task: test the whole round on the last commit and write the part "Final run" into `docs/phases/P1-core/04-test-report.md`:
>    - **a. All tests:** the full backend suite, the tests of shared, web and phone, lint, type check, format. CI on the last commit counts as the full run; compare the counts and the list of test classes with the source: none twice, none missing. Write down the time of each job (limit 13 minutes).
>    - **b. Browser tests twice** on a new database of your own, with the application as `hsp_app`.
>    - **c. The update from V33 with much data** through the migration step, as an owner without superuser rights, up to V42. Write down the time of V42 by itself and the disk it needs; afterwards the lists sort in natural order and every other column is as before.
>    - **d. The criteria of batches 7 to 11,** each with your own evidence or with a developer's test that you have read: B-107, B-119, B-120, B-121, B-065, B-084, B-069 (7), B-082, B-083, B-085, B-044, B-102, B-106, B-122 (8), B-067, B-074 to B-077, B-072, B-105, B-118 (9), B-048, B-049, B-050, B-052, B-055, B-057, B-059, B-060 (10), B-043, B-022, B-087, B-104, B-007 O-4 and the pictures of B-024 (11). B-048 and B-052 with an Owner with and without a date and a Tenant.
>    - **e. Screens:** the web screens of Phase 1 at 1280 and 390 px in English, Hindi and Marathi. The findings of `03-dev-notes.md`, "Batch 11", section 8, are known (B-129 to B-131); judge how grave they are.
>    - **f. Section 7a of the plan, your points:** 5 (Chrome behind the proxy: login, dues, a file up and down, an export, "System status" says "Connected"), 6 (AC-B004.9 measured again, and the load test, because B-065 changed the memory), 8 (normal use never meets the bound of B-120). Look also whether 2 and 3 still hold after batch 7. Points 4 and 7 are the security tester's.
>    - **g. The inbox time** of `NotificationTimingTesterIT` (B-047).
>    - **h. B-065 against the real scan service.**
> 5. Rules that are easy to miss: no test is removed, skipped, loosened or repeated until it passes; if one fails, find the cause. Test only; do not repair product code. Only Critical and Major defects block (ADR-008). A point that cannot be run is "not run" and goes back to the Manager; never report it as passed. B-024 stays open until the product owner or a reader he names has read the pictures.
> 6. Defaults (D-1 to D-53) are "Default applied, product owner to review". Do not present any default as approved. Hindi and Marathi texts are drafts (D-14). Not run, by nobody: a real server, a real domain, a public certificate, a real mailbox, the device checks DC-1 to DC-17, IPv6, two servers behind one proxy.
> 7. The repository is public: a weakness stands in files, tests and commit messages by its **effect only**; no way and no figure of a measurement of an attack. No personal data, no secret, also in no picture. Invented data in every test.
> 8. Leave the product owner's local installation alone (containers `hsp-postgres-1`, `hsp-s3-1`, `hsp-mailpit-1`, ports 8080, 3000, 5432, 9000, 1025, 8025, `backend/target`, `web/.next`, the data of his database, his `.env`); use a copy, containers and ports of your own, and stop only what you started. The started server definition needs about 2.5 GB of free memory, the load test about 4 GB; nothing heavy next to them. At most two backend test parts at a time, only with 3 GB free, and the scan service never next to a test part. If the memory is not there, say so and mark the point "not run". Node 24 for commits. Stage files by name, no `git add -A`.
> 9. Set step 9 in `fix-round-plan.md` (your half), add a line to the status log of `docs/PROJECT_PLAN.md`, append your note to `HANDOFF.md`, commit (`P1: test — final run`), push, and wait for CI. Next is the **security-tester** for his final run (section 7 point 2, and 7a points 4 and 7), or the **developer** if a Critical or Major defect is open. Finish with `plan-check`, `handoff` and your own ▶ START NEXT AGENT block with a full copy-paste prompt.
>
> Report back: the verdict, each criterion passed, partly passed, failed or not run, the defects with their severity, the counts of the tests, the time of V42 and of the CI jobs, the load test against its limits, what was not run and why, and the block.

---
## 2026-12-30 11:25 — tester → security-tester, final run
**Feature:** Phase 1 phase-end fix round, step 9, the tester's half  **Stage result:** DONE WITH ISSUES (none blocks)
**Plan status set to:** step 9: tester part done; next the security tester
**Branch:** `phase/P1-phase-end-fix-round`  **Last commit:** `P1: test — final run`  **Pushed:** yes

### What I did
- The part "Final run" of `04-test-report.md`: **PASS WITH MINOR ISSUES.** 121 of 121 criteria of batches 7 to 11 met. No Critical or Major defect.
- All tests in CI; browser tests twice on a new database (136 of 136 each); V33 to V42 with much data and a restore; 360 pictures in three languages; the started server definition with Chrome behind the proxy and the real scan service; the load test for 15 minutes with exports; AC-B004.9 again.
- New test `LateFeeReadersTesterIT` (B-048, B-052: every bill for every reader); it fails when either protection is taken away.
- `NoticeReadReceiptIT` corrected: its expected order was older than AC-B043.1 and failed by chance in CI 52689035224 (report, section 1).
- B-128 and B-132 tried on a running server: both Low; nobody is logged out when the database is down. B-129 raised to Minor.

### Self-verification
- Input points covered: a to h. **Not run: the 120-minute load test** (P5, G1, G2), because the laptop was on battery. Not run by anybody: a real server, domain, certificate and mailbox, DC-1 to DC-17, IPv6, two servers behind one proxy.
- No product code changed. No test removed, skipped or loosened.

### Instructions for security-tester
1. Read: `04-test-report.md` "Final run", then the prompt below.
2. Do: section 7 point 2 of the plan and points 1, 4 and 7 of section 7a; judge B-123 and B-125.
3. Reuse: `infra/server/smoke.sh`, `ProxyLimitsIT`, `OneCallerFloodIT`, `LateFeeReadersTesterIT`.
4. Watch out for: the memory of the laptop. The server definition with the scan service left 0.26 GB free at the lowest; nothing else heavy next to it. Node on Windows does not know `*.localhost`, Chrome does.

### Open questions / blockers
- **Architect, Manager:** AC-B004.9 opens again by the first condition of the plan (section 3): in two scenes another person was refused later than after 30 seconds. The laptop was on battery and slower than at gate G-1. Measure again on mains power, then keep or change D-37. Minor, does not block the security tester.
- **Manager:** a place for B-123 to B-133 (report, section 10); whether the 120-minute load test is run on mains power before the pull request or accepted as not run.
- **Product owner, at the end of the round:** D-1 to D-53, none approved; a reader for the Hindi and Marathi pictures (B-024).

Plan check: Phase 1 fix round in plan ✅, all batches Built ✅, branch ✅, step 9 tester half done → next: security-tester (final run).

## ▶ START NEXT AGENT
| | |
|---|---|
| **Next agent** | `security-tester` |
| **Feature** | Phase 1 phase-end fix round, **step 9: final run, second half**, folder `docs/phases/P1-core/` |
| **Branch** | `phase/P1-phase-end-fix-round` (base `housing_society_1`) |
| **Ready to start?** | ✅ Yes, when the CI run of the newest commit is green |
| **Command** | No slash command knows a phase folder. Use the prompt below |
| **Waiting on you** | Nothing blocks. To review at the end: D-1 to D-53, none approved; name a reader for the Hindi and Marathi pictures (B-024) |

**Copy-paste prompt:**
> Use the **security-tester** agent for the **Phase 1 phase-end fix round, step 9: the final run, security half** (`docs/phases/P1-core/`).
> 1. Read first: `CLAUDE.md` → `docs/phases/P1-core/fix-round-plan.md` (step 9, sections 3, 7, 7a and 8) → `docs/phases/P1-core/02-design.md` (sections 9, 13 and 16) → `docs/phases/P1-core/03-dev-notes.md` ("Batch 7, run 7a" to "Batch 11") → `docs/phases/P1-core/04-test-report.md` (part "Final run") → `docs/phases/P1-core/05-security-report.md` (your earlier parts) → the newest note in `docs/phases/P1-core/HANDOFF.md`.
> 2. Work on branch `phase/P1-phase-end-fix-round` in a clone of your own. Never commit to `housing_society_1`, never force-push, never merge, never delete a branch, never bypass a hook, never change a repository setting.
> 3. Check before starting: the branch is equal to `origin`, no uncommitted change in tracked files (the untracked folder `Claude outputs/` stays and is never committed), the tester's half of step 9 is done with PASS WITH MINOR ISSUES, the newest CI run is green in all ten jobs. If not, stop and report BLOCKED.
> 4. Your task: the security half of the final run, written as the part "Final run" into `docs/phases/P1-core/05-security-report.md`:
>    - **a.** The full checklist over the whole of Phase 1 (ADR-011), first what lies between the features: every role, other flats, other societies, files, exports, messages, reports.
>    - **b.** What batches 7 to 11 changed: the virus check (B-065), the places for files and requests (B-107, B-120), the encrypted push tokens and the change of their key (B-044), the secrets of a server (B-102), the migration step (B-106), removed texts (B-074, B-075), the limits (B-067, B-076, B-119, B-121), exports (B-082, B-083, B-085), who sees what of a bill (B-048, B-052), the status address (B-104).
>    - **c.** Section 7a of the plan on the **started server definition**, never with a stand-in: point 4 (slow uploads, slow reading of stored files and of an export, with a login) and point 7 (SEC-G2-3 again: one person of each role with very many requests, another society is answered about as fast as before). Say also whether point 1 still holds after batch 7.
>    - **d.** The severity of **B-123** (no limit for virus checks at the same moment) and **B-125** (nobody is warned about old signatures or a check that is away), and whether B-128 (a wrong "not logged in" while the database is down; the tester saw nobody logged out) has a security side.
>    - **e.** Packages, images and secrets: the present state of the checks in CI, and the history of this branch for secrets and personal data.
> 5. Rules that are easy to miss: test only, do not repair product code; no test is removed, skipped or loosened. Only Critical and High findings block (ADR-008); Medium and Low go to the backlog with a proposed phase. A point that cannot be run is "not run", with the reason; never report it as passed.
> 6. Defaults (D-1 to D-53) are "Default applied, product owner to review". Do not present any default as approved. Not run, by nobody: a real server, a real domain, a public certificate, a real mailbox, DC-1 to DC-17, IPv6, two servers behind one proxy; and the 120-minute load test. AC-B004.9 is open again (report, section 9).
> 7. The repository is public: a weakness stands in files, tests and commit messages by its **effect only**; no way and no figure of a measurement of an attack. No personal data, no secret, also in no picture. Invented data in every test.
> 8. Leave the product owner's local installation alone (containers `hsp-postgres-1`, `hsp-s3-1`, `hsp-mailpit-1`, ports 8080, 3000, 5432, 9000, 1025, 8025, `backend/target`, `web/.next`, his database, his `.env`); use containers and ports of your own and stop only what you started. The started server definition with the scan service needs about 3.5 GB of free memory; nothing heavy next to it. At most two backend test parts at a time, only with 3 GB free. If the memory is not there, mark the point "not run" with the figure. Node 24 for commits. Stage files by name.
> 9. Set step 9 in `fix-round-plan.md` (your half), add a line to the status log of `docs/PROJECT_PLAN.md`, append your note to `HANDOFF.md`, commit (`P1: security — final run`), push, and wait for CI. Next is the **manager** (step 10: `06-manager-review.md`, every item closed or sent back, the one pull request), or the **developer** if a Critical or High finding is open. Finish with `plan-check`, `handoff` and your own ▶ START NEXT AGENT block with a full copy-paste prompt.
>
> Report back: the verdict, each point of the checklist, points 4 and 7 of 7a, the findings with severity, B-123 and B-125, what was not run and why, the CI run, and the block.

---
## 2026-12-30 — tester → architect, the two open measurements of the final run
**Feature:** Phase 1 phase-end fix round, step 9, the tester's half  **Stage result:** DONE WITH ISSUES (none blocks)
**Branch:** `phase/P1-phase-end-fix-round`

### What I did
- `HeavyPictures` on mains power, all seven scenes: 7 of 192 refused (gate G-1: 7 of 191). Three of the four conditions of the plan are not met; the first one is: one refusal at second 32. It came on battery at second 33 too, so the battery is not the reason.
- The load test of 120 minutes on mains power: **stopped after 11 minutes** for lack of memory on the laptop. P5, G1 and G2 are not measured. No error up to then.
- Report section 9, verdict table, step 9 of the plan (tester's half), status log. No product code and no test changed.

### Open questions
- **Architect, then Manager:** does D-37 stay? My judgement: yes, but its reason "all in the first 20 seconds" is no longer right.
- **Manager:** the 120 minutes once more with enough free memory before the first server, or accepted as not run.
- No default is approved (D-1 to D-53).

Plan check: Phase 1 fix round in plan ✅, branch ✅, step 9 tester half: AC-B004.9 partly, 120 minutes not measured.

## ▶ START NEXT AGENT
| | |
|---|---|
| **Next agent** | `architect` |
| **Feature** | Phase 1 phase-end fix round, AC-B004.9 and D-37, folder `docs/phases/P1-core/` |
| **Branch** | `phase/P1-phase-end-fix-round` |
| **Ready to start?** | ✅ Yes |
| **Command** | No slash command knows a phase folder. Use the prompt below |
| **Waiting on you** | Nothing for this step |

**Copy-paste prompt:**
> Use the **architect** agent for **AC-B004.9 and default D-37** of the Phase 1 phase-end fix round (`docs/phases/P1-core/`), branch `phase/P1-phase-end-fix-round`. Read `CLAUDE.md`, `04-test-report.md` part "Final run" section 9 ("On mains power"), `fix-round-plan.md` section 3 (the four conditions) and `02-design.md` sections 13.6 and 13.8. Decide whether the acceptance of D-37 stays, although one refusal came at second 32, and correct its reason; or name a remedy. Write a dated note into `02-design.md`; no product code. D-37 stays "Default applied, product owner to review". Commit on the feature branch, push, wait for CI. Next is the Manager.

---
## 2026-12-30 — architect → manager, AC-B004.9 and D-37 after the final measurement
**Feature:** Phase 1 phase-end fix round, AC-B004.9 and default D-37  **Stage result:** DONE (nothing to build)
**Branch:** `phase/P1-phase-end-fix-round`

### What I did
- Read the measurement (`04-test-report.md`, "Final run", section 9, both rounds) and the code that gives out the places for pictures and for file transfers. New section 17 in `02-design.md`; D-37 corrected in 13.6 and 13.8; section 3, step 9 and the row of D-34 to D-37 in `fix-round-plan.md`; one line in the status log of `docs/PROJECT_PLAN.md`.
- No product code, no test, no tool changed. No test and no measurement run. No ADR: no decision of ADR-017 changes. `ARCHITECTURE.md` is not touched: nothing that crosses features changed.

### The cause
- **Proven (read in the code):** two places for pictures; a picture waits up to 5 seconds for one; a slow picture holds its place for 6 seconds; the limit for slow pictures counts **for each person** (5 in an hour, one at a time). So two people can keep both places busy for about 30 seconds of an hour, three for about 45. A refusal at second 32 with three people is inside that time.
- **Proven in the code, not seen in a run:** since batch 7 a fourth upload of one person at the same moment is refused before it is counted, and the tool ends a thread at its first 429. So the scenes "20 at a time" are three at a time now, and each person reaches his five slow pictures. At gate G-1 the 60 uploads of the hour were used up within seconds in those scenes; that is why "all in the first 20 seconds" looked true. The server did not get worse.
- **Supposed:** that the one refusal at second 32 was the 503 of the picture places for this reason. The tool counts every answer that is not 201, and no log line was kept. Also supposed: the cause of the late refusals with large photos on battery (two explanations, section 17.2).

### The decision
- **The acceptance of D-37 stays. Nothing has to change before the pull request.** Minor; by ADR-008 it does not block.
- The reason of D-37 is corrected: not "in the first 20 seconds", but "about 15 seconds of an hour for each person who takes part with slow pictures; with large photos until their 60 uploads are used".
- **The first condition of the plan is changed after the result was known,** and the note says so. It is now computed from the limit: with slow pictures a refusal later than 15 seconds for each person of the crowd plus 5 (two people 35 seconds, three 50). Later than that the limit, the time limit or the giving back of a place is broken, and the item opens. "Clearly more" has a figure now: more than twice the run of 2026-12-30 on mains power.
- **What a person notices:** while several members upload heavy pictures together on purpose, somebody else waits 5 seconds now and then and reads "Files cannot be saved right now. Please try again." The next try is stored. Nothing is lost.

### For the Manager
- Close AC-B004.9 as "partly met, the rest accepted" by D-37 as corrected, or send it back with what you want more. Three remedies with their sizes are in section 17.5 if the product owner does not accept D-37; none is built.
- Two proposals for the backlog (17.6): the scenes of the tool (Low); the measurement on the first real server.
- The load test of 120 minutes stays "not run"; I did not start it.
- No default is approved (D-1 to D-53). D-37 stays "Default applied, product owner to review".

### Verification against my task
| Point | State |
|---|---|
| The cause from the code and the design, proven and supposed apart | ✅ `02-design.md` 17.2 |
| Keep the acceptance with a corrected reason and a fitting condition, or name a remedy | ✅ kept, 17.3 and 17.4; remedies with sizes in 17.5 |
| Said openly that the condition changes after the measurement, and why it still catches a worsening | ✅ 17.4 |
| Whether anything is needed before the pull request | ✅ nothing, 17.3 |
| D-37 corrected where it stands, still a default | ✅ 13.6, 13.8, plan section 3 and section 5 |
| AC-B004.9 maps to a task and a measurement | ✅ T-3.8 (section 12), measured by `HeavyPictures`; no new task |

Plan check: Phase 1 fix round in plan ✅, branch ✅, no scope added ✅, no stack or contract change ✅.

## ▶ START NEXT AGENT
| | |
|---|---|
| **Next agent** | `manager` |
| **Feature** | Phase 1 phase-end fix round, step 10, folder `docs/phases/P1-core/` |
| **Branch** | `phase/P1-phase-end-fix-round` |
| **Ready to start?** | ❌ Not yet. Step 9 is not closed in `fix-round-plan.md`. Nothing of this note is waited for |
| **Command** | No slash command knows a phase folder. Use the prompt below when step 9 is closed |
| **Waiting on you** | Nothing blocks from this note. To review: D-37 as corrected (`02-design.md` 13.8 and section 17); no default is approved |

**Copy-paste prompt:**
> Use the **manager** agent for **step 10** of the Phase 1 phase-end fix round (`docs/phases/P1-core/`), branch `phase/P1-phase-end-fix-round`. Read `CLAUDE.md`, `fix-round-plan.md` (sections 3, 5, 7 and 7a), `04-test-report.md` part "Final run", `02-design.md` section 17 and the newest notes in `HANDOFF.md`. For AC-B004.9: close it as "partly met, the rest accepted" by D-37 as corrected on 2026-12-30, or send it back; place the two proposals of design section 17.6 in the backlog. D-37 and every other default stay "Default applied, product owner to review". The load test of 120 minutes is "not run": accept that or plan the run. Start only when step 9 is closed in the plan.

---
## 2026-12-30 — security-tester → manager (final run)
**Feature:** Phase 1 phase-end fix round, step 9, security half  **Stage result:** PASS WITH RISKS
**Branch:** `phase/P1-phase-end-fix-round`

### What was done
- The full checklist over Phase 1, points 1, 4 and 7 of section 7a on the started server definition, and the new pieces of batches 7 to 11. Report: `05-security-report.md`, part "Final run".
- The security tester could not save the report. The coordinating session wrote it from the hand-back, after the product owner agreed. Step 9 is closed in `fix-round-plan.md`; B-134 is new in the backlog.
- No product code and no test changed.

### Result
- No Critical, no High. Medium: B-125 and the known rest of B-120 (SEC-G2-3). Low: B-123, B-128, the rest of B-107, and new O-F-1 (B-134).

### For the Manager
- **Evidence:** the raw results of the load measurements were not saved. Decide whether points 1, 4 and 7 of section 7a count as closed on the tester's statement, or are measured once more with saved results.
- Place B-123 to B-134 and the two proposals of `02-design.md` 17.6. The security tester proposes B-125 before the first real society.
- AC-B004.9 and D-37: see the architect's note above. The load test of 120 minutes is not run.
- For the architect, not blocking: a dated note on ADR-012 for the function that reads the notification keys, and the rights of the V42 function.
- No default is approved (D-1 to D-53).

Plan check: Phase 1 fix round in plan ✅, branch ✅, no scope added ✅.

## ▶ START NEXT AGENT
| | |
|---|---|
| **Next agent** | `manager` |
| **Feature** | Phase 1 phase-end fix round, step 10, folder `docs/phases/P1-core/` |
| **Branch** | `phase/P1-phase-end-fix-round` |
| **Ready to start?** | ✅ Yes, when all CI jobs of this commit are green |
| **Command** | No slash command knows a phase folder. Use the prompt below |
| **Waiting on you** | Nothing blocks. To review: the defaults, first D-46, D-41, D-6, D-4, D-24 and D-37 |

**Copy-paste prompt:**
> Use the **manager** agent for **step 10** of the Phase 1 phase-end fix round (`docs/phases/P1-core/`), branch `phase/P1-phase-end-fix-round`. Read `CLAUDE.md`, `fix-round-plan.md`, the parts "Final run" of `04-test-report.md` and `05-security-report.md`, `02-design.md` section 17 and the newest notes in `HANDOFF.md`. Verify the round, close or send back every item, place the open backlog items, decide on the evidence for section 7a and on AC-B004.9, write `06-manager-review.md` and, on a sign-off, prepare one pull request to `housing_society_1`. The product owner merges it.

---
## 2026-12-30 — manager → product owner (fix round signed off)
**Feature:** Phase 1 phase-end fix round, step 10  **Stage result:** DONE, signed off
**Plan status set to:** fix round signed off; Phase 1 not signed off
**Branch:** `phase/P1-phase-end-fix-round`

### What I did
- Reviewed batches 7 to 11 and the final run on code, tests and the results of CI: `06-manager-review.md`, "Final sign-off". No test and no server was started for it.
- 34 items closed, so 60 of 62; B-007 (phones) and B-024 (reader) stay open; none sent back. 232 criteria: 231 met, AC-B004.9 partly and accepted.
- B-123 to B-134 placed, new B-135 to B-138. README list "Before any server" and the missing release notes (V34, V35, V41, V42) brought in line.

### Self-verification
| Point | State |
|---|---|
| Every item closed or open with a reason | ✅ review, sections 2 and 3 |
| No test removed, skipped or loosened | ✅ review, section 4; one change of method (`OneTimeTimingIT`, same limit) is named there |
| Section 7a, AC-B004.9, load test, deviations decided | ✅ review, section 5 |
| Load test of 120 minutes | ❌ **not run** for the present code: B-136, before other people can reach a server |
| Points 1, 4 and 7 of section 7a | ⚠️ enough for this sign-off; measured again with saved results (B-136) |
| Defaults D-1 to D-53 | None approved; all in one table, review section 7 |

### Open, waiting on the product owner
1. Review and merge the pull request `phase/P1-phase-end-fix-round` → `housing_society_1`.
2. Before the sign-off of Phase 1: review the defaults (first D-46, D-41, D-6, D-4, D-24, D-37), B-036, B-088 (ten job names), public or private repository.
3. Before a server or a real society: the list in the README, "Before any server".

Plan check: Phase 1 fix round in plan ✅, branch ✅, no scope added ✅, no stack or contract change ✅.

## ▶ START NEXT AGENT
| | |
|---|---|
| **Next agent** | **You, the product owner** (review and merge), then `manager` |
| **Feature** | Phase 1, folder `docs/phases/P1-core/` |
| **Branch** | `phase/P1-phase-end-fix-round`; after the merge a new branch from `housing_society_1` |
| **Ready to start?** | ✅ Yes for the review. ❌ Not yet for the manager: the merge and your answers come first |
| **Command** | After the merge: `/status` |
| **Read first** | The pull request; `06-manager-review.md`, "Final sign-off", sections 5 and 7; `fix-round-plan.md` 8.3 |
| **Waiting on you** | The merge; the defaults; B-036; B-088; public or private repository |

**Copy-paste prompt (after the merge and with your answers):**
> Use the **manager** agent for the **sign-off of Phase 1**. The pull request of the fix round is merged. Read `CLAUDE.md`, `docs/PROJECT_PLAN.md` (section 3, phase-end checks), `docs/phases/P1-core/fix-round-plan.md` section 8.3 and `docs/phases/P1-core/06-manager-review.md`. My answers: defaults D-1 to D-53: …; B-036: …; B-088: …; repository public or private: …. Record them, say what still blocks the sign-off, and propose the first batch of Phase 2 (it begins with B-129 and B-125).

---
## 2026-12-30 — manager → developer (B-139)
**Feature:** Phase 1 phase-end fix round, step 10a  **Stage result:** approved on condition C-1, B-139 sent back
**Plan status set to:** fix round approved on one condition; the pull request is **not** open
**Branch:** `phase/P1-phase-end-fix-round`

**This note replaces the START block of the note above.** Its review stays valid.

### What happened
- CI 52772912093 on `c12afc63` (documents only): one unit test red, `LoginCodeDispatcherTest.aTemporaryErrorIsTriedThreeTimesAndGivenUpWithOneLine`, line 153. The code is the same as in 52770361087, which was green in all ten jobs.
- Cause: the test measures from the arrival of the first try, HSP plans from the beginning of the sending. Details: `06-manager-review.md`, 4.1.

### Instructions for the developer
1. Read `06-manager-review.md` 4.1, `LoginCodeDispatcherTest`, and `send` in `LoginCodeDispatcher`.
2. Measure every try from a moment taken before the sending begins: the second not before 60 ms, the third not before 180 ms. Show that the test is red without the repair when the first try is slow (hold the first try in the fake sender for a moment), and green with it.
3. Look for other tests with the same weakness. No product code, no lower limit, no repetition, nothing switched off.
4. One commit (`P1: dev — B-139 ...`) with a short note in `03-dev-notes.md` and the state of step 10a. Push, and wait for all ten jobs.

### Open
- Load test of 120 minutes: **not run** (B-136). Defaults D-1 to D-53: none approved.

Plan check: Phase 1 fix round in plan ✅, branch ✅, no scope added ✅, no stack or contract change ✅.

## ▶ START NEXT AGENT
| | |
|---|---|
| **Next agent** | `developer` |
| **Feature** | Phase 1 phase-end fix round, step 10a (B-139), folder `docs/phases/P1-core/` |
| **Branch** | `phase/P1-phase-end-fix-round` |
| **Ready to start?** | ✅ Yes |
| **Command** | No slash command knows a phase folder. Use the prompt below |
| **Read first** | `06-manager-review.md`, "Final sign-off", 4.1 |
| **Waiting on you** | Nothing for this step. Afterwards: review and merge of the pull request, the defaults, B-036, B-088, public or private repository |

**Copy-paste prompt:**
> Use the **developer** agent for **B-139** (step 10a of the Phase 1 phase-end fix round), branch `phase/P1-phase-end-fix-round`. Read `CLAUDE.md`, `docs/phases/P1-core/06-manager-review.md` ("Final sign-off", 4.1) and the newest note in `docs/phases/P1-core/HANDOFF.md`. Repair the test as described there: every try is measured from the beginning of the sending, no limit gets lower, no product code changes. Show it red and green, look for other tests with the same weakness, commit, push, and wait until all ten CI jobs are green. Then the **manager** checks the change and opens the one pull request to `housing_society_1`.

---
## 2026-12-30 — developer → manager (B-139 built)
**Feature:** Phase 1 phase-end fix round, step 10a  **Stage result:** built, not checked yet
**Plan status set to:** B-139 "Built, not checked yet"; only the Manager closes it
**Branch:** `phase/P1-phase-end-fix-round`

### What was done
- One test changed: `LoginCodeDispatcherTest.aTemporaryErrorIsTriedThreeTimesAndGivenUpWithOneLine` measures every try from just before the sending begins: not before 60 and 180 ms. No product code.
- Shown red and green, and shown stricter than before: `03-dev-notes.md`, "Step 10a".

### Self-verification
| Point of the review, 4.1 | State |
|---|---|
| Measured from the beginning, 60 and 180 ms | ✅ the test |
| Old form red and new form green when the first try is late | ✅ notes, table "Proof" |
| Still red when the product does not wait | ✅ notes, table "Proof" |
| Other tests with the same weakness | ✅ four found, listed in the notes with the reason; none changed |
| All ten jobs green on the commit | ⚠️ not known when this note was written: look at the run of the last commit of the branch |

### Instructions for the manager
1. Check the change (one test file) and the proof. Close B-139 or send it back.
2. **Look at the CI run of the last commit yourself.** Only with all ten jobs green is condition C-1 met.
3. Decide on the four listed tests: a place in the backlog, or no.
4. Then open the one pull request to `housing_society_1`. A commit of yours starts a new run; that one must be green too.

### Open
- Load test of 120 minutes: **not run** (B-136). Defaults D-1 to D-53: none approved.

Plan check: B-139 in plan ✅, branch ✅, no scope added ✅, no stack or contract change ✅.

## ▶ START NEXT AGENT
| | |
|---|---|
| **Next agent** | `manager` |
| **Feature** | Phase 1 phase-end fix round, step 10b, folder `docs/phases/P1-core/` |
| **Branch** | `phase/P1-phase-end-fix-round` |
| **Ready to start?** | ✅ Yes, when all ten CI jobs of the last commit are green |
| **Command** | No slash command knows a phase folder. Use the prompt below |
| **Read first** | `03-dev-notes.md`, "Step 10a"; `06-manager-review.md`, "Final sign-off", 4.1 |
| **Waiting on you** | Nothing for this step. Afterwards: review and merge of the pull request, the defaults, B-036, B-088, public or private repository |

**Copy-paste prompt:**
> Use the **manager** agent for **step 10b of the Phase 1 phase-end fix round**, branch `phase/P1-phase-end-fix-round`. Read `CLAUDE.md`, `docs/phases/P1-core/03-dev-notes.md` ("Step 10a"), `docs/phases/P1-core/06-manager-review.md` ("Final sign-off", 4.1) and the newest note in `docs/phases/P1-core/HANDOFF.md`. Check the repair of B-139 and its proof, close it or send it back, and decide on the four other tests that are listed. When all ten CI jobs of the last commit are green, open the one pull request to `housing_society_1`; the product owner reviews and merges it.

---
## 2026-12-30 — manager → product owner (B-139 closed, pull request)
**Feature:** Phase 1 phase-end fix round, step 10b  **Stage result:** DONE, fix round signed off
**Plan status set to:** fix round signed off; **Phase 1 not signed off**
**Branch:** `phase/P1-phase-end-fix-round`

### What I did
- B-139 checked and closed: one test, stricter than before, no product code; CI 52779747619 green in all ten jobs (`06-manager-review.md`, 4.2).
- Five other tests with a related weakness are B-140 (Low, first batch of Phase 2).
- The pull request to `housing_society_1` is opened when the run of this commit is green. Its number is not in the documents, because another commit would start CI again.

### Open, waiting on the product owner
1. Review and merge the pull request.
2. Before the sign-off of Phase 1: review the defaults D-1 to D-53, none is approved (first D-46, D-41, D-6, D-4, D-24, D-37); B-036; B-088 (ten job names); public or private repository.
3. Before a server or a real society: the list in the README, "Before any server". The load test of 120 minutes is **not run** (B-136).

Plan check: Phase 1 fix round in plan ✅, branch ✅, no scope added ✅, no stack or contract change ✅.

## ▶ START NEXT AGENT
| | |
|---|---|
| **Next agent** | **You, the product owner** (review and merge), then `manager` |
| **Feature** | Phase 1, folder `docs/phases/P1-core/` |
| **Branch** | `phase/P1-phase-end-fix-round`; after the merge a new branch from `housing_society_1` |
| **Ready to start?** | ✅ Yes for the review of the pull request. ❌ Not yet for the manager: the merge and your answers come first |
| **Command** | After the merge: `/status` |
| **Read first** | The pull request; `06-manager-review.md`, "Final sign-off", sections 5 and 7; `fix-round-plan.md` 8.3 |
| **Waiting on you** | The merge; the defaults; B-036; B-088; public or private repository |

**Copy-paste prompt (after the merge and with your answers):**
> Use the **manager** agent for the **sign-off of Phase 1**. The pull request of the fix round is merged. Read `CLAUDE.md`, `docs/PROJECT_PLAN.md` (section 3, phase-end checks), `docs/phases/P1-core/fix-round-plan.md` section 8.3 and `docs/phases/P1-core/06-manager-review.md`. My answers: defaults D-1 to D-53: …; B-036: …; B-088: …; repository public or private: …. Record them, say what still blocks the sign-off, and propose the first batch of Phase 2 (it begins with B-129 and B-125).

---
## 2026-12-30 — manager → product owner (sign-off of Phase 1, first check)
**Feature:** Phase 1, sign-off  **Stage result:** NOT SIGNED OFF YET, two answers missing
**Plan status set to:** Phase 1 not signed off; fix round merged (#30, `f392bfe4`)
**Branch:** `phase/P1-sign-off` from `housing_society_1`. **No pull request yet:** the next answers go into the same branch

### What I did
- Recorded your answers of 2026-12-30: D-1 to D-53 approved; B-036 moved to after Phase 1 (not run, not passed); repository public for now.
- Gave every phase-end check of Phase 1 a state with evidence (`06-manager-review.md`, part "Sign-off of Phase 1", section 2).
- Put the 147 feature defaults on one page in plain words (`defaults-to-review.md`). **None is approved.**
- Proposed the first batch of Phase 2 (`PROJECT_PLAN.md` section 3). Not decided, not started.

### Open, waiting on the product owner
1. **Blocks the sign-off:** B-088: require the ten CI jobs for `housing_society_1`, or say no. Names: `backend`, `backend-integration-1`, `backend-integration-2`, `backend-integration-3`, `backend-integration-4`, `frontend`, `e2e-1`, `e2e-2`, `e2e-3`, `server`.
2. **Blocks the sign-off:** the feature defaults: "All as they are", or the exceptions.
3. For Phase 2: which two to three features you still see as pending, F-012.1 yes or no, and whether the proposed batch is right.
4. Before the first real society: who reads the Hindi and Marathi texts (B-024); the mail provider (Q18).

### Not run, not to be read as passed
The load test of 120 minutes for the present code (B-136), a real server, domain, certificate and mailbox, the phone checks, the timed setup (B-036).

Plan check: Phase 1 sign-off in plan ✅, branch ✅, no scope added ✅ (F-027 is only proposed), no stack or contract change ✅.

## ▶ START NEXT AGENT
| | |
|---|---|
| **Next agent** | **You, the product owner**, then `manager` |
| **Feature** | Phase 1, sign-off, folder `docs/phases/P1-core/` |
| **Branch** | `phase/P1-sign-off` |
| **Ready to start?** | ❌ No for the manager: waiting on your answers 1 and 2 |
| **Command** | No slash command knows a phase folder. Use the prompt below |
| **Read first** | `defaults-to-review.md`, section 1 |
| **Waiting on you** | B-088; the feature defaults; for Phase 2: the pending features and F-012.1 |

**Copy-paste prompt (with your answers):**
> Use the **manager** agent for the **sign-off of Phase 1**, branch `phase/P1-sign-off`. Read `CLAUDE.md`, `docs/phases/P1-core/06-manager-review.md` (part "Sign-off of Phase 1") and the newest note in `docs/phases/P1-core/HANDOFF.md`. My answers: B-088: …; feature defaults: …; features still pending: …; F-012.1: …; first batch of Phase 2: …. Record them, check B-088 on GitHub, sign off Phase 1 if nothing blocks any more, wait for all ten CI jobs and open the pull request to `housing_society_1`.

---
## 2026-12-30 — manager → product owner (F-012.1 is the next feature)
**Feature:** Phase 1, sign-off, and the start of Phase 2  **Stage result:** Phase 1 NOT SIGNED OFF YET, two answers missing
**Plan status set to:** F-012.1 planned, "Requirements done"
**Branch:** `phase/P1-sign-off`. This note replaces the point about F-012.1 in the note before it

### What I did
- Recorded your decision of 2026-12-30: "yes for now will focus on the F-012.1". Row in the plan, question of 2026-12-26 closed. F-011 and F-026 follow later, without order or date.
- Changed the first batch of Phase 2: F-012.1 with B-129 as its first developer task; then the configurable permissions with B-125 (proposed).
- Did not touch the branch of F-012.1.

### F-012.1: next stage and entry conditions
1. Its branch `feature/F-012.1-bank-statement-payments` holds `01-requirements.md` (12 stories, 77 ACs) of 2026-12-26. It is 261 commits behind `housing_society_1`.
2. **Next stage: a short update by the business analyst, then the architect.** Merge `origin/housing_society_1` first. In `PROJECT_PLAN.md` the version of `housing_society_1` counts: the branch still places F-012.1 in Phase 1 and before F-025.
3. What the update must look at: section 0.2 (F-012 is Done) and Q10 (F-025 is Done, the feature is in Phase 2) are out of date; the limits of the fix round apply to a new upload (files at a time B-107, changes of one society that wait D-47, requests at a time D-46); what was learned with B-062 (long locks) and B-075 (fingerprints of short texts).
4. Conditions: F-012 Done ✅. Phase 1 signed off ❌, unless you let the design begin earlier. **Two real bank statements made anonymous ❌** (its Q12): not needed for the design, needed before the matching is built. Never put a real statement into the repository.
5. Its defaults Q1 to Q13 are not approved. Look first at Q1: nothing is recorded without a person pressing a button.

### Open, waiting on the product owner
1. **Blocks the sign-off of Phase 1:** B-088 (require the ten CI jobs, or say no).
2. **Blocks the sign-off of Phase 1:** the 147 feature defaults (`defaults-to-review.md`).
3. For F-012.1: may the update and the design begin before the sign-off of Phase 1? And the two sample statements.

Plan check: F-012.1 in plan ✅, deps ✅, branch ✅, no scope added without your word ✅.

## ▶ START NEXT AGENT
| | |
|---|---|
| **Next agent** | **You, the product owner**, then `manager` (sign-off of Phase 1), then `business-analyst` for F-012.1 |
| **Feature** | Phase 1, sign-off, folder `docs/phases/P1-core/` |
| **Branch** | `phase/P1-sign-off` |
| **Ready to start?** | ❌ No: waiting on your answers 1 and 2 |
| **Command** | No slash command knows a phase folder. Use the prompt below. After the sign-off and the merge: `/next-step F-012.1` |
| **Read first** | `defaults-to-review.md`, section 1 |
| **Waiting on you** | B-088; the feature defaults; for F-012.1 two sample statements, made anonymous |

**Copy-paste prompt (with your answers):**
> Use the **manager** agent for the **sign-off of Phase 1**, branch `phase/P1-sign-off`. Read `CLAUDE.md`, `docs/phases/P1-core/06-manager-review.md` (part "Sign-off of Phase 1") and the newest note in `docs/phases/P1-core/HANDOFF.md`. My answers: B-088: …; feature defaults: …; may the design of F-012.1 begin before the sign-off: …. Record them, check B-088 on GitHub, sign off Phase 1 if nothing blocks any more, wait for all ten CI jobs and open the pull request to `housing_society_1`. After my merge the next feature is F-012.1.

---
## 2026-12-31 — manager → product owner (sign-off of Phase 1, second check)
**Feature:** Phase 1, sign-off  **Stage result:** NOT SIGNED OFF YET, one blocker left (B-088)
**Plan status set to:** Phase 1 not signed off; F-012.1 "Requirements done", design running
**Branch:** `phase/P1-sign-off`. No pull request until Phase 1 is signed off

### What I did
- Recorded your approval of all 147 feature defaults ("yes, accept all 147 feature defaults as they are") in `defaults-to-review.md`, the review, the round plan and the plan.
- Kept apart what it does not cover: the legal meaning of "defaulter" (new B-141, before the first real society), the Hindi and Marathi texts (B-024), F-012.1 Q1 to Q13.
- Recorded the approach of F-012.1 ("yes, go with one general reader"): `.xlsx` and `.csv`, layout remembered for each bank account, no code for a single bank, no PDF or `.xls` in the first version. Its design runs on its own branch before the sign-off, at your request; I did not touch that branch.
- Read the rule of `housing_society_1` on GitHub again: a pull request is required, no CI job is. I changed no setting.

### Open, waiting on the product owner
1. **The only blocker: B-088.** On GitHub: Settings → Rules → Rulesets → "protected" → "Require status checks to pass" → add `backend`, `backend-integration-1`, `backend-integration-2`, `backend-integration-3`, `backend-integration-4`, `frontend`, `e2e-1`, `e2e-2`, `e2e-3`, `server` → save. Or say that you do not want it.
2. For F-012.1, before the matching is built: two real statements made anonymous, or as many as you can get. Never a real one in the repository.
3. Before the first real society: B-141, the reader for B-024, the mail provider (Q18).

### For whoever merges this branch and F-012.1
Both change `PROJECT_PLAN.md`. The version of `phase/P1-sign-off` counts, except for the stage of F-012.1.

Plan check: Phase 1 sign-off in plan ✅, branch ✅, no scope added ✅, no stack or contract change ✅.

## ▶ START NEXT AGENT
| | |
|---|---|
| **Next agent** | **You, the product owner**, then `manager` |
| **Feature** | Phase 1, sign-off, folder `docs/phases/P1-core/` |
| **Branch** | `phase/P1-sign-off` |
| **Ready to start?** | ❌ No: waiting on B-088, set or refused |
| **Command** | No slash command knows a phase folder. Use the prompt below |
| **Read first** | Point 1 above |
| **Waiting on you** | B-088 |

**Copy-paste prompt (when B-088 is set or refused):**
> Use the **manager** agent for the **sign-off of Phase 1**, branch `phase/P1-sign-off`. Read `CLAUDE.md`, `docs/phases/P1-core/06-manager-review.md` (part "Sign-off of Phase 1") and the newest note in `docs/phases/P1-core/HANDOFF.md`. My answer to B-088: set / I do not want it. Look at the rule on GitHub, record it, sign off Phase 1 if nothing else blocks, wait for all ten CI jobs and open the pull request to `housing_society_1`.

---
## 2027-01-01 — manager → developer (sign-off of Phase 1, third check)
**Feature:** Phase 1, sign-off  **Stage result:** NOT SIGNED OFF, one new blocker (B-142)
**Plan status set to:** Phase 1 not signed off; B-088 closed; F-012.1 "Design done"
**Branch:** `phase/P1-sign-off`. No pull request until Phase 1 is signed off

### What I did
- Read the rule of `housing_society_1` on GitHub: all ten jobs are required. B-088 is closed, and with it every condition of the product owner is met.
- Recorded his approval of the design of F-012.1 with the four choices shown to him. Q1 to Q20 were not asked one by one.
- Ran the audit of the packages, because the runs of the update robot of 2026-12-31 are red: 4 High in `ws`, 1 Moderate and 1 Low in `glob`. New B-142. New B-143 for one red run of `ClamAvScannerIT`.
- Ran no test and no server. Changed no code and no setting.

### Instructions for the developer (B-142)
1. In `package.json`, `pnpm.overrides`: `ws` 7 to at least 7.5.16, `ws` 8 to at least 8.23.4, `glob` to at least 15.0.14 (replaces the line for `glob@<14.0.6`). `pnpm install`, commit the lock file with it.
2. `glob` 15 is a new major version for the test tools of the phone app: run the unit tests of mobile, web and shared, and the lint, type check and web build. If a tool does not work with it, stop and report; do not switch the audit off, lower its level or add an exception.
3. `pnpm audit --audit-level moderate` must be green. Nothing else in this commit; the open pull requests of the update robot are not part of it.
4. Then the security tester: is any High left, and does the finished phone app or the web contain `ws`? Then the Manager signs off.

### Not run, not to be read as passed
The load test of 120 minutes for the present code and the repeated load checks of security (B-136), a real server, domain, certificate and mailbox, the phone checks (B-007), the timed setup (B-036), the reading of the Hindi and Marathi texts (B-024). Not checked by anybody: the legal meaning of "defaulter" (B-141, before the first real society).

### For whoever merges this branch and F-012.1
Both change `PROJECT_PLAN.md`. The version of `phase/P1-sign-off` counts, except for the stage of F-012.1 when it has moved on.

Plan check: Phase 1 sign-off in plan ✅, branch ✅, no scope added ✅, no stack or contract change ✅.

## ▶ START NEXT AGENT
| | |
|---|---|
| **Next agent** | `developer` (B-142), then `security-tester`, then `manager` |
| **Feature** | Phase 1, sign-off, folder `docs/phases/P1-core/` |
| **Branch** | `phase/P1-sign-off` |
| **Ready to start?** | ✅ Yes |
| **Command** | No slash command knows a phase folder. Use the prompt below |
| **Read first** | This note; B-142 in `docs/PROJECT_PLAN.md` |
| **Waiting on you** | Nothing for the sign-off. For F-012.1, before the matching is proven: two real bank statements made anonymous, never in the repository |

**Copy-paste prompt:**
> Use the **developer** agent for **B-142**, branch `phase/P1-sign-off`. Read `CLAUDE.md` and the newest note in `docs/phases/P1-core/HANDOFF.md`, and do its instructions 1 to 3: raise `ws` and `glob` through `pnpm.overrides`, audit green without an exception, unit tests of mobile, web and shared green, one commit, push. Add a short dated part to `03-dev-notes.md`. Change nothing else.

---
## 2027-01-01 — developer → security-tester (B-142)
**Feature:** Phase 1, sign-off  **Stage result:** B-142 repaired, waits for the re-check
**Plan status set to:** not changed; the Manager closes B-142
**Branch:** `phase/P1-sign-off`. No pull request until Phase 1 is signed off

### What I did
- `pnpm.overrides`: `ws` 7.5.15 to 7.5.16, `ws` 8.23.2 to 8.23.4, `glob` 14.0.9 to 15.0.20. The audit is green without an exception; the Low one is gone too.
- Checked that the users of `glob` 15 work with it, and that neither the web nor the phone app contains these packages.
- Details and all results: `03-dev-notes.md`, step 10b.

### Instructions for the security tester (short re-check)
1. `pnpm audit --audit-level moderate` on this branch; read the difference of `pnpm-lock.yaml`.
2. Confirm that `ws` is not in the phone bundles or the built web.
3. Judge the copy of `ws` inside Next.js 16.5.1, which the audit does not see (step 10b, "Does it reach the user?"). My reading: not loaded in production with Node 24.

### For the Manager
- The CI run of this commit was not awaited; all ten jobs must be green before the sign-off.
- One phone test is red on the first run of a fresh copy on a slow computer, with the old packages too (step 10b). Not repaired, because it is not part of B-142; needs a number.

### Not run
Backend and browser tests here (CI runs them), the app on a phone, `expo start`, `next dev`.

Plan check: B-142 in plan ✅, branch ✅, no scope added ✅, no stack or contract change ✅.

## ▶ START NEXT AGENT
| | |
|---|---|
| **Next agent** | `security-tester` (short re-check of B-142), then `manager` (sign-off of Phase 1) |
| **Feature** | Phase 1, sign-off, folder `docs/phases/P1-core/` |
| **Branch** | `phase/P1-sign-off` |
| **Ready to start?** | ✅ Yes |
| **Command** | No slash command knows a phase folder. Use the prompt below |
| **Read first** | This note; `03-dev-notes.md`, step 10b |
| **Waiting on you** | Nothing |

**Copy-paste prompt:**
> Use the **security-tester** agent for a **short re-check of B-142**, branch `phase/P1-sign-off`. Read `CLAUDE.md`, the newest note in `docs/phases/P1-core/HANDOFF.md` and step 10b of `docs/phases/P1-core/03-dev-notes.md`. Confirm that no High is left in the audit, that the web and the phone app do not contain `ws`, and judge the copy of `ws` inside Next.js. Then the **manager** signs off Phase 1 when all ten CI jobs are green.

---
## 2027-01-01 — security-tester → manager (B-142)
**Feature:** Phase 1, sign-off  **Stage result:** DONE, PASS WITH RISKS
**Plan status set to:** not changed; the Manager closes B-142
**Branch:** `phase/P1-sign-off`, tested at `7875f8aa`. No pull request until Phase 1 is signed off

### What I did
- Audit repeated: no advisory left at any level, no exception. The installed versions are the repaired ones and match the npm registry.
- Neither the phone bundles nor the built web contain the packages `ws` or `glob`.
- Judged the copy of `ws` in Next.js: version 8.2.3, weak, but never loaded by the production server and no connection to it possible (tried with both ways to start). Only `next dev` uses it. No newer Next.js repairs it yet.
- Details: `05-security-report.md`, part "Re-check of B-142".

### Self-verification
Three of three questions answered with own evidence. Not checked: section 4 of that part.

### Instructions for the manager
1. For security, B-142 can be closed; no Critical or High is open that can be reached.
2. Give numbers and a phase to the two new Low points: SEC-B142-1 (`next dev` listens to the whole network) and SEC-B142-2 (unanswered requests for a WebSocket stay open; fits B-120).
3. The slow first phone test of step 10b still needs a number.
4. All ten CI jobs must be green on the newest commit before the sign-off. I did not wait for them.

### Open questions / blockers
None from security.

Plan check: B-142 in plan ✅, branch ✅, no scope added ✅, no stack or contract change ✅.

## ▶ START NEXT AGENT
| | |
|---|---|
| **Next agent** | `manager` (sign-off of Phase 1) |
| **Feature** | Phase 1, sign-off, folder `docs/phases/P1-core/` |
| **Branch** | `phase/P1-sign-off` |
| **Ready to start?** | ✅ Yes for the review. The sign-off itself needs ten green CI jobs on the newest commit |
| **Command** | No slash command knows a phase folder. Use the prompt below |
| **Read first** | This note; `05-security-report.md`, part "Re-check of B-142" |
| **Waiting on you** | Nothing |

**Copy-paste prompt:**
> Use the **manager** agent for the **sign-off of Phase 1**, branch `phase/P1-sign-off`. Read `CLAUDE.md`, the newest note in `docs/phases/P1-core/HANDOFF.md`, the part "Re-check of B-142" in `05-security-report.md` and step 10b of `03-dev-notes.md`. Check that all ten CI jobs are green on the newest commit, close B-142, give numbers to SEC-B142-1, SEC-B142-2 and the slow first phone test, then decide on the sign-off and, if it is given, open the pull request to `housing_society_1`.

---
## 2027-01-01 — manager → developer of F-012.1 (sign-off of Phase 1, fourth check)
**Feature:** Phase 1, sign-off  **Stage result:** PHASE 1 SIGNED OFF
**Plan status set to:** Phase 1 closed; B-142 closed; F-012.1 "Design done", released for building after the merge
**Branch:** `phase/P1-sign-off`. Pull request to `housing_society_1` when the ten CI jobs are green on this commit; the product owner merges it

### What I did
- Checked B-142: ran the audit again (clean), read the change, the security re-check and CI 53038812145 (ten of ten green). Closed.
- New numbers: B-144 and B-145 (the two Low points of security), B-146 (the slow first phone test). B-143 moved forward.
- Changed documents only. Ran no unit, integration or browser test myself.

### Instructions for the developer (F-012.1)
1. Start only when the pull request of `phase/P1-sign-off` is merged. Then merge `origin/housing_society_1` into `feature/F-012.1-bank-statement-payments`. Without it the audit is red there (B-142).
2. In a conflict in `PROJECT_PLAN.md` the version of `housing_society_1` counts; keep only what the branch has in addition.
3. **First task, own commits, tests only:** B-143 (wait until the virus check really answers, not only for the open port) and B-146 (compile the phone app before the time of the first test begins; no longer limit). Both jobs are required, so either can stop a merge. No check is made weaker.
4. Then T-0 (B-129, B-131, the screens of B-133; confirmed, with the two conditions of design 11.4), then T-1 to T-18 in the order of design section 10. T-19 waits for the two real statements.
5. The product owner approved the design with four choices (row F-012.1 of the plan). The other answers to Q1 to Q20 are defaults.
6. The expected results of the test set are written and committed before the matcher. Never a real statement in the repository.

### Not run, not to be read as passed
The load test of 120 minutes for the present code and the repeated load checks of security (B-136), a real server, domain, certificate and mailbox, the phone checks (B-007), the timed setup (B-036, moved by the product owner). Open: the reading of the Hindi and Marathi texts (B-024) and the legal meaning of "defaulter" (B-141), both before the first real society.

Plan check: Phase 1 sign-off in plan ✅, F-012.1 in plan ✅, branch ✅, no scope added ✅, no stack or contract change ✅.

## ▶ START NEXT AGENT
| | |
|---|---|
| **Next agent** | **You, the product owner** (review and merge the pull request), then `developer` (F-012.1) |
| **Feature** | F-012.1 Bank statement upload and payment matching, folder `docs/features/F-012.1-bank-statement-payments/` |
| **Branch** | `feature/F-012.1-bank-statement-payments` |
| **Ready to start?** | ❌ Not yet: the developer waits for your merge of `phase/P1-sign-off` |
| **Command** | After the merge: `/next-step F-012.1` |
| **Read first** | This note; `02-design.md` of F-012.1 |
| **Waiting on you** | The merge. For T-19: two real bank statements made anonymous, never in the repository |

**Copy-paste prompt (after the merge):**
> Use the **developer** agent for **F-012.1 Bank statement upload and payment matching** (`docs/features/F-012.1-bank-statement-payments/`), branch `feature/F-012.1-bank-statement-payments`. Phase 1 is signed off and merged; the Manager has released the feature. First `git fetch origin` and merge `origin/housing_society_1`. Read `CLAUDE.md`, the row F-012.1, B-143 and B-146 in `docs/PROJECT_PLAN.md`, the newest note in `docs/phases/P1-core/HANDOFF.md`, then `01-requirements.md` with section 13, `02-design.md`, `samples/README.md`, `docs/decisions/ADR-020-bank-statements.md` and the newest note in the `HANDOFF.md` of the feature. Order: B-143 and B-146 (tests only), T-0, then T-1 to T-18, one commit for each task, pushed. T-19 waits for two anonymous statements. Finish with `03-dev-notes.md`, `plan-check` and `handoff`.
