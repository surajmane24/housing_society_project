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
