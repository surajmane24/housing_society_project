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
