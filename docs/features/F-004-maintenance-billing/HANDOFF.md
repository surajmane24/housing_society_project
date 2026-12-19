# Handoff log — F-004 Maintenance billing

---
## 2026-12-18 — business-analyst → product owner, then architect
**Feature:** F-004 Maintenance billing  **Stage result:** DONE (open product-owner questions block the design)
**Plan status set to:** Requirements done
**Branch:** `feature/F-004-maintenance-billing` (from `origin/housing_society_1` at `ed14234`, pull request #18 merged)  **Last commit:** to be made by the main session: `F-004: requirements — 01-requirements.md`  **Pushed:** no (the business analyst has no shell; the main session commits and pushes)

### What I did
- Wrote `01-requirements.md`: 14 stories, 82 ACs, 21 business rules, permission table 4a, data, 8 screens (S-19 to S-26), 18 edge cases, out of scope, traceability.
- Section 0 lists the Phase 1 first-batch carry-over as slice 0 (first developer tasks): US-1 = B-035, B-033, B-034; US-2 = B-020; US-3 = B-026, B-027, B-029, B-032 (one migration). B-028 stays with B-004.
- Billing scope: settings (first month, bill day, due period, automatic On/Off, note), charge heads with methods Fixed per flat / Per sq.ft / Per unit, separate Residential and Commercial rates, rates from a chosen month, "All / Rented only / Selected flats", preview, manual and automatic monthly runs, cancel one or all bills of a month, committee bills list and runs, My bills for Owners and Tenants (web and mobile).
- 18 product-owner questions with recommended defaults (section 10); 8 design questions for the architect (section 13).
- Reuse check: no billing code exists; `ChargeService` planned in the registry; reuse F-003 flat and link services, RLS inventory, `AuditLog`, `AdvisoryLock`, list kits (section 11).
- Updated the F-004 row in `docs/PROJECT_PLAN.md` and added one risk line (F-004 size with the carry-over; B-032 forced re-login; first batch has no second feature named yet).

### Self-verification
- Input items covered: 13 / 13 (section 12 traceability: plan scope items, F-024 dependency, the 8 carry-over backlog items).
- ⚠️ No notifications in F-004 (F-010 not built; Q17): recorded for the F-010 analyst in section 7.
- ⚠️ DC-8 (new device check) must be added to B-007 by the Manager.

### Instructions for architect
1. Read: `CLAUDE.md` → `01-requirements.md` (sections 0, 3, 4, 4a, 10 with answers, 13) → `docs/PROJECT_PLAN.md` F-004 row and backlog B-020, B-026, B-027, B-029, B-032 to B-035 → ADR-005, ADR-007, ADR-012 → `docs/FEATURE_REGISTRY.md`.
2. Do: design slice 0 (US-1 to US-3) as the first developer tasks, then slices A (US-4 to US-7), B (US-8 to US-11), C (US-12, US-13), with US-14 throughout; answer D-1 to D-8; estimate per slice.
3. Reuse: `ChargeService` as one generic engine for F-004, F-005 penalties, F-006 one-time charges; F-003 `FlatQueryService`, `FlatUsage`, `LinkQueryService`, `MyFlatService` (occupancy and owners, do not copy BR-9); `SocietyContext.runAs` + a named narrow function for the job; `AdvisoryLock`; `AuditLog`; `ListPage` / `ListScreen`; a generic flat chooser that F-006 can reuse.
4. Watch out for: key business rules BR-3 (one live bill per flat and month), BR-9 (bills never change; copy of the basis on each line; rate changes only for months without bills), BR-12 (gapless bill numbers per financial year), BR-16 (who sees bills, tenants from move-in), BR-19 (one run per society and month). Riskiest: first money data under RLS (US-14), parallel runs and numbering (AC-9.5), the automatic job under RLS with catch-up (D-1), B-032 forced re-login (tell the product owner).

### Open questions / blockers
- Q1 to Q18 (section 10) → for the product owner. Blocking the design: Q1, Q2, Q3, Q4, Q6, Q7, Q8, Q12. "defaults OK" accepts all.
- First batch of Phase 1: which features join F-004 (candidates without unfinished dependencies: F-007, F-010, F-025) → for the Manager.
- Opening balances (Q14) to the F-005 scope; DC-8 into B-007 → for the Manager.

## ▶ START NEXT AGENT
| | |
|---|---|
| **Next agent** | **You, the product owner** (answer Q1 to Q18 in section 10 of `01-requirements.md`, or "defaults OK"); then `architect` |
| **Feature** | F-004 Maintenance billing, folder `docs/features/F-004-maintenance-billing/` |
| **Branch** | `feature/F-004-maintenance-billing` (base `housing_society_1`) |
| **Ready to start?** | ✅ Yes for the product owner: `01-requirements.md` done, status Requirements done. Architect: ❌ until Q1 to Q4, Q6 to Q8 and Q12 are answered or the defaults accepted |
| **Command** | After the answers: `/next-step F-004` (→ architect) |
| **Waiting on you** | Q1 to Q18 (blocking: Q1, Q2, Q3, Q4, Q6, Q7, Q8, Q12). "defaults OK" accepts every recommended default |

After that, run: `/next-step F-004` (→ architect)

**Copy-paste prompt (after the answers):**
> Use the **architect** agent for **F-004 Maintenance billing** (`docs/features/F-004-maintenance-billing/`).
> 1. Read first: `CLAUDE.md` → `docs/features/F-004-maintenance-billing/01-requirements.md` (sections 0, 3, 4, 4a, 10 with the product owner's answers, 13) → `docs/PROJECT_PLAN.md` (F-004 row, backlog B-020, B-026, B-027, B-029, B-032 to B-035) → ADR-005, ADR-007, ADR-012 → `docs/FEATURE_REGISTRY.md` → the latest note in `HANDOFF.md` (business-analyst → product owner, then architect, 2026-12-18).
> 2. Work on branch `feature/F-004-maintenance-billing` (`git switch feature/F-004-maintenance-billing`). Never commit to `housing_society_1`.
> 3. Check before starting: `01-requirements.md` exists, status is Requirements done, and section 10 has answers (or "defaults OK") for Q1 to Q4, Q6 to Q8, Q12. If any is false, stop and report BLOCKED.
> 4. Your task: design F-004 with slice 0 (first-batch carry-over US-1 to US-3) as the first developer tasks, then billing slices A to C → deliver `02-design.md` (and ADRs if needed), committed and pushed on the feature branch.
> 5. Focus on: D-1 to D-8 of section 13; US-14 (RLS on every new table). Reuse: `ChargeService` as the generic engine (planned in the registry), F-003 flat and link services, `ListPage`/`ListScreen`, `AdvisoryLock`, `AuditLog`. Watch out: gapless bill numbers and one live bill per flat and month under parallel runs; the automatic job under RLS; B-032 forces a re-login.
> 6. Finish with `plan-check`, `handoff` and your own ▶ START NEXT AGENT block.

---

## 2026-12-18 — architect → developer

### What I did
- Wrote `02-design.md`: decisions D-1 to D-21 (section 0), reuse plan, generic pieces, the exact API contract (12 new error codes, every endpoint with role, DTO fields, validation and RFC 7807 types), the exact migrations V14 (B-026 `mobiles_in_use` limit, B-027 `record_login(uuid)` with `now()`, B-032 seals cleared) and V15 (9 billing tables, RLS policy and grants per table, `hsp_rls.societies_with_auto_billing()`), backend packages and algorithms (money and rounding, planner, gapless numbering in `ChargeService.issue`, run, automatic job, cancel), web and mobile screens S-19 to S-26, security, jobs.
- Task list T-1 to T-22 with files, ACs, tests, done-check and estimate: slice 0 (T-1 to T-3) 2.5 days, A 7.5, B 6.0, C 5.75, End 1.0; total 22.75 developer days. 12 traps in section 9.1.
- Test plan (section 10): AC → task → test for all 82 ACs, commands, Playwright specs with `seed-billing.sql`, concurrency and RLS probes, Manager sign-off checklist.
- New `docs/decisions/ADR-013-billing-engine.md`; amendments dated 2026-12-18 in ADR-006 (seal v2), ADR-007 (guard-rail list changes), ADR-012 (B-026, B-027, B-029, X-9). Updated `docs/architecture/ARCHITECTURE.md` (billing module, billing lock, jobs, money).
- Verified with two spikes (design section 13): the largest valid import file (sets limits R-3; commons-compress needed, `java.util.zip` fails), and V1 to V15 on a scratch PostgreSQL 16.16 database as `hsp_app` (constraints, RLS, narrow functions). Both spikes deleted.

### Self-verification
- 82 / 82 ACs map to a task and a named test (section 10.1); every AC group maps to endpoints or screens (section 12).
- D-1 to D-8 of the requirements answered (D-1 to D-8 in section 0), plus D-9 to D-21 made by me with reasons.
- ⚠️ R-1 to R-4 (section 11.2) refine four ACs: for the Manager to accept.

### Instructions for developer
1. Read: `CLAUDE.md` → `01-requirements.md` → `02-design.md` (all; sections 0, 3, 4, 5, 9 and 9.1 before coding) → ADR-013 and the 2026-12-18 amendments of ADR-006, ADR-007, ADR-012 → `docs/FEATURE_REGISTRY.md`.
2. Do: T-1 to T-22 in order, one commit per task, pushed; then `03-dev-notes.md`.
3. Reuse: `AdvisoryLock`, `AuditLog`, `CallerCheck`, `LinkQueryService.occupancy` through `FlatBillingFacts`, `ListPage` / `ListScreen`, `DetailsList`, `ConfirmDialog`.
4. Watch out for: copy V14 and V15 exactly; billing lock first in every billing write; numbers only through `ChargeService.issue`; seals truncated to microseconds; RLS inventory lines for the 9 tables; traps 1 to 12.

### Open questions / blockers
- None for the developer. For the Manager: R-1 to R-4. For the product owner (information only): B-032 forces one re-login for every user when V14 is deployed.

## ▶ START NEXT AGENT
| | |
|---|---|
| **Next agent** | `developer` |
| **Feature** | F-004 Maintenance billing, folder `docs/features/F-004-maintenance-billing/` |
| **Branch** | `feature/F-004-maintenance-billing` (base `housing_society_1`) |
| **Ready to start?** | ✅ Yes: `02-design.md` done (22 tasks, migrations verified), ADR-013 written, status Design done |
| **Command** | `/next-step F-004` |
| **Waiting on you** | none (information only: B-032 forces one re-login for every user when V14 is deployed) |

**Copy-paste prompt:**
> Use the **developer** agent for **F-004 Maintenance billing** (`docs/features/F-004-maintenance-billing/`).
> 1. Read first: `CLAUDE.md` → `docs/features/F-004-maintenance-billing/01-requirements.md` → `02-design.md` (all; sections 0, 3, 4, 5, 9 and 9.1 traps before coding) → `docs/decisions/ADR-013-billing-engine.md` and the 2026-12-18 amendments of ADR-006, ADR-007, ADR-012 → `docs/FEATURE_REGISTRY.md` → the latest note in `HANDOFF.md` (architect → developer, 2026-12-18).
> 2. Work on branch `feature/F-004-maintenance-billing` (`git switch feature/F-004-maintenance-billing`). Never commit to `housing_society_1`.
> 3. Check before starting: `02-design.md` exists and the F-004 status in `docs/PROJECT_PLAN.md` is Design done. If any is false, stop and report BLOCKED.
> 4. Your task: build T-1 to T-22 in order (slice 0 T-1 to T-3 first, then A, B, C, End), one commit per task (`F-004: dev — T-<n> <what>`), pushed → deliver `03-dev-notes.md` with every one of the 82 ACs ✅ with evidence, committed and pushed on the feature branch.
> 5. Focus on: copy V14 and V15 exactly (design 4.2, 4.3); the billing lock first in every billing write; numbers only through `ChargeService.issue`; seals truncated to microseconds; RLS lines for the 9 tables. Reuse: `AdvisoryLock`, `AuditLog`, `CallerCheck`, `LinkQueryService.occupancy` through the new `FlatBillingFacts`, `ListPage`/`ListScreen`, `DetailsList`, `ConfirmDialog`. Watch out: traps 1 to 12 of section 9.1; Hindi and Marathi texts in the same commit; Playwright twice on a new database with the backend as `hsp_app`.
> 6. Finish with `plan-check`, `handoff` and your own ▶ START NEXT AGENT block.

---
## 2026-12-18 · developer → developer (continue) / manager (status)
**Stage:** Dev PARTIAL (not "Dev done"). Branch `feature/F-004-maintenance-billing`, last commit `F-004: dev — T-9 (partial) ...`, all pushed.

**Done (with evidence in `03-dev-notes.md` section 8):** T-1 to T-8, T-11 to T-14, T-17, T-20 (backend complete: 367 unit + 606 integration tests green, `mvn verify` 4:50 min), T-9 shared api/hooks/validation/month helpers with regenerated OpenAPI.
**Not done:** T-10, T-15, T-18 (web screens), T-19 (mobile screens), T-9 menu entries and `billing.*` texts in en/hi/mr, T-16 `BillingTimingIT`, T-21 Playwright (x2 on new databases as `hsp_app`), T-22 end (`pnpm test` x3, CI, B-004 line in `PROJECT_PLAN.md`). AC table: 52 done, 24 partly (backend yes, screen missing), 7 not done.
**Do next:** read `03-dev-notes.md` section 9, then T-10 first (FlatPicker + settings/heads screens), reusing `ListPage`/`ListScreen`, `DetailsList`, `ConfirmDialog`, and the hooks in `packages/shared/api/hooks/billing.ts`. Add the menu entries only together with their pages.
**CI:** run 50414415244 green (frontend, backend, e2e). One earlier run failed on a lint rule in billing.spec.ts, fixed.
**Least sure about:** performance with 2,000 flats (never measured), the ten-round concurrency of two manual runs, and `catchUpLaterInTheMonth` (clock cannot be set to a fixed day).

## ▶ START NEXT AGENT
| | |
|---|---|
| **Next agent** | `developer` (continue F-004: web, mobile, performance, browser tests) |
| **Feature** | F-004 Maintenance billing, folder `docs/features/F-004-maintenance-billing/` |
| **Branch** | `feature/F-004-maintenance-billing` |
| **Ready to start?** | Yes for the front-end tasks (T-10 onwards): API contract and shared hooks exist. NOT ready for the tester: the screens, T-16 and T-21 are missing |
| **Command** | `/next-step F-004` |
| **Waiting on you** | none |

**Copy-paste prompt:**
> Use the **developer** agent to continue **F-004 Maintenance billing**. Read `docs/features/F-004-maintenance-billing/03-dev-notes.md` (sections 1, 8, 9) and `02-design.md` sections 6 and 10.4. Build T-10, T-15, T-18, T-19 (web and mobile screens, `billing.*` texts in en/hi/mr, menu entries), then T-16, T-21, T-22. Same branch, one commit per task, then update `03-dev-notes.md` so every AC is evidenced, run plan-check and hand off to the tester.

---
## 2026-12-19 · developer → tester
**Stage:** Dev done. Branch `feature/F-004-maintenance-billing`, all pushed. `03-dev-notes.md`: 81 of 82 ACs ✅ with evidence, 4 ⚠️ (6.4, 9.5, 9.6, 10.2: one sub-case each, section 8). plan-check: scope = design T-1 to T-22, no extra scope; deviations in notes section 6; registry and B-004 line updated; PROJECT_PLAN status "Dev done".

**Built this round:** web set-up, runs/preview, bills, bill, My bills screens; mobile bills, bill, My bills; `billing.*` en/hi/mr; menu entries; print CSS; `BillingTimingIT` (preview 4.9 s, generate 13.0 s for 2,000 flats); `billing.spec.ts`; screenshots in `screenshots/`.
**Results:** backend 367 unit + 608 IT green (11:46); `pnpm test` 3x green; Playwright 77/77 twice on new databases as `hsp_app`.
**How to run:** `03-dev-notes.md` section 4. Test people +91 90000 00701 to 00704 are seeded by `billing.spec.ts`.
**Least sure about:** concurrency beyond one pair of runs; mobile only unit-tested (no phone, `expo export` not run); the flaky random-mobile collision in `SecuritySliceBIT` (pre-existing risk, seen once).

## ▶ START NEXT AGENT
| | |
|---|---|
| **Next agent** | `tester` |
| **Feature** | F-004 Maintenance billing, `docs/features/F-004-maintenance-billing/` |
| **Branch** | `feature/F-004-maintenance-billing` |
| **Ready to start?** | ✅ Yes: `03-dev-notes.md` complete, all code pushed |
| **Command** | `/next-step F-004` |
| **Waiting on you** | none |

**Copy-paste prompt:**
> Use the **tester** agent for **F-004 Maintenance billing**. Read `CLAUDE.md`, `01-requirements.md`, `02-design.md` section 10, `03-dev-notes.md` (sections 4, 7, 8) and the latest `HANDOFF.md` note. Run the backend suite, `pnpm test`, Playwright twice on new databases as `hsp_app`, the concurrency probes of design 10.5, write `04-test-report.md` with every AC.

---
## 2026-12-19 · tester → security-tester
**Stage:** Testing done. Verdict **PASS WITH MINOR ISSUES** (`04-test-report.md`), branch `feature/F-004-maintenance-billing`. 82 of 82 ACs verified (the 83rd string `AC-6.7` is a mention of F-002 AC-6.7; the dev summary "81 + 4" is a counting slip, BUG-2).
**Results:** backend full run twice (367 unit + 608 IT, then + 613 IT with my new file), `pnpm test` 3x (398 / 201 / 140), `web build` and `mobile export` ok, Playwright 77/77 twice on new databases `hsp_f004_t1`, `hsp_f004_t2` as `hsp_app`, CI green on the dev head. Design 10.5 probes done (RLS counts 0, narrow function ids only, 1,001 numbers refused, `statement_timeout` start refusal, ten-round races).
**Added:** `backend/src/test/java/com/hsp/billing/BillingTesterIT.java` (AC-6.4, 9.5 ×10 rounds twice, 9.6 re-run, 10.2 fixed day via `MutableClock`). Partial ACs now closed except the other failure codes of 9.6 (BUG-3).
**Defects:** BUG-1 Minor random mobile collision (`TestLogin.randomMobile`, not reproduced), BUG-2 Minor dev-notes numbers, BUG-3 Minor 9.6 other failure codes. No Critical or Major.
**Not done:** two browser tabs pressing Generate (API races cover it); mobile device and Maestro (phase end, DC-8).
**For you:** RLS and seal v2 are the risky parts; see the prompt below.

## ▶ START NEXT AGENT
| | |
|---|---|
| **Next agent** | `security-tester` |
| **Feature** | F-004 Maintenance billing, `docs/features/F-004-maintenance-billing/` |
| **Branch** | `feature/F-004-maintenance-billing` |
| **Ready to start?** | ✅ Yes: `04-test-report.md` done (PASS WITH MINOR ISSUES), all pushed |
| **Command** | `/next-step F-004` |
| **Waiting on you** | none |

**Copy-paste prompt:**
> Use the **security-tester** agent for **F-004 Maintenance billing** (`docs/features/F-004-maintenance-billing/`). Read `CLAUDE.md`, `01-requirements.md`, `02-design.md` (sections 4, 5, 9, 9.1, 10.5), ADR-013 and the 2026-12-18 amendments of ADR-006, ADR-007, ADR-012, `03-dev-notes.md`, `04-test-report.md` and the latest `HANDOFF.md` note. Test on branch `feature/F-004-maintenance-billing`: RLS of the 9 new tables as `hsp_app`, the narrow function `societies_with_auto_billing`, billing permissions (6 roles) and cross-flat / cross-society access to bills, session seal v2 (B-032), the spreadsheet limits (US-2), money and input validation, no secrets or personal data in logs, then write `05-security-report.md`.

---
## 2026-12-19 · security-tester → manager
**Stage:** Security done. Verdict **PASS** (`05-security-report.md`), branch `feature/F-004-maintenance-billing`. 0 Critical, 0 High, 0 Medium, 2 Low (SEC-1 an owner sees bills dated before his ownership, accepted by the product owner in Q4; SEC-2 preview GET has no rate limit, fits B-004), 3 Info.
**Checked:** RLS of the 9 tables as `hsp_app` (unbound counts 0, no DELETE/TRUNCATE, forged binding refused, `mac` not callable); `societies_with_auto_billing` (SECURITY DEFINER, fixed search_path, ids only, no PUBLIC execute); 23 of 23 endpoints have `@PreAuthorize`, 401 without a token, 404 for other societies and other flats; session seal v2; spreadsheet limits; money and input validation; no phone, token or secret in log lines or audit rows; dependencies unchanged.
**Added:** `backend/src/test/java/com/hsp/billing/BillingSecurityTesterIT.java` (8 tests, green). Existing security ITs re-run green.
**For you:** SEC-1 and SEC-2 to the backlog (Low). Open from the tester: BUG-1 to BUG-3 (Minor). B-032 forces one re-login for every user at deployment (information for the product owner).

## ▶ START NEXT AGENT
| | |
|---|---|
| **Next agent** | `manager` |
| **Feature** | F-004 Maintenance billing, `docs/features/F-004-maintenance-billing/` |
| **Branch** | `feature/F-004-maintenance-billing` |
| **Ready to start?** | ✅ Yes: `05-security-report.md` done (PASS), all pushed |
| **Command** | `/next-step F-004` |
| **Waiting on you** | none |

**Copy-paste prompt:**
> Use the **manager** agent for **F-004 Maintenance billing** (`docs/features/F-004-maintenance-billing/`). Read `CLAUDE.md`, `01-requirements.md`, `03-dev-notes.md`, `04-test-report.md` (PASS WITH MINOR ISSUES: BUG-1 to BUG-3 Minor), `05-security-report.md` (PASS; SEC-1 and SEC-2 Low to the backlog) and the latest `HANDOFF.md` note. Review against the sign-off checklist of `02-design.md` section 10.6, write `06-manager-review.md`, update the plan, and prepare the pull request `feature/F-004-maintenance-billing` to `housing_society_1`.

---
## 2026-12-19 · manager → product owner (merge) → business-analyst (F-005)
**Stage:** Manager final sign-off. **F-004 DONE** (`06-manager-review.md`). Branch `feature/F-004-maintenance-billing`; `housing_society_1` had not moved (merge base `ed14234`), no merge needed.

**Checked:** design 10.6 checklist 8 of 8; 82/82 ACs traced (review section 2); R-1 to R-4 accepted; 10 developer deviations accepted (B5 with backlog B-039). My run: backend 24 unit + 109 IT green (billing, RLS, seal, spreadsheet), `BillingTimingIT` 4.6 s / 12.0 s; front-end billing tests 32 + 68 + 14 green; CI 50428039047 on `de6f230` green (3 jobs).
**Plan:** F-004 Done; B-020, B-026, B-027, B-029, B-032 to B-035 closed; SEC-2 → B-004; DC-8 → B-007; new B-037 (GST, Phase 2), B-038 (SEC-1, F-005 design), B-039 (BUG-1, BUG-3, planner unit test, OBS-2), B-040 (BUG-2, stale registry row M-1, README step); F-005 scope + opening balances (Q14) and OBS-1; risk row closed; status log line.
**Pull request:** `feature/F-004-maintenance-billing` → `housing_society_1`, prepared by the Manager. **Never merged by an agent.**
**Open:** nothing blocking. Product owner information: one forced re-login for every user when V14 is deployed (B-032).

## ▶ START NEXT AGENT
| | |
|---|---|
| **Next agent** | **You, the product owner** (review and merge the pull request), then `business-analyst` for F-005 Payments & dues |
| **Feature** | F-005 Payments & dues (folder `docs/features/F-005-payments-dues/`, created by the business analyst) |
| **Branch** | `feature/F-005-payments-dues`, created from the latest `origin/housing_society_1` **after** the F-004 merge |
| **Ready to start?** | ❌ Not yet: the business analyst waits until the F-004 pull request (`feature/F-004-maintenance-billing` → `housing_society_1`) is merged. Then ✅ |
| **Command** | 1. You: review and merge the pull request on GitHub (do not let an agent merge it). 2. Then: `/feature F-005` |
| **Waiting on you** | (a) Merge the F-004 pull request. Deploying it logs every user out once (B-032, README "Release notes"); nothing else is needed. (b) Optional: name other features for the second batch of Phase 1 (Manager default: F-005 alone, then F-006) |

**Copy-paste prompt (after the merge):**
> Use the **business-analyst** agent for **F-005 Payments & dues**.
> 1. Read first: `CLAUDE.md` → `docs/PROJECT_PLAN.md` (F-005 row incl. the 2026-12-19 additions, backlog B-038, B-039, B-040) → `docs/features/F-004-maintenance-billing/01-requirements.md` (Q4, Q13, Q14, BR-16) and `06-manager-review.md` section 4 → `docs/decisions/ADR-013-billing-engine.md` → `docs/FEATURE_REGISTRY.md` (billing rows).
> 2. Branch: `git fetch origin` then `git switch -c feature/F-005-payments-dues origin/housing_society_1`. Never commit to `housing_society_1`.
> 3. Check before starting: F-004 is **Done** in `docs/PROJECT_PLAN.md` and `origin/housing_society_1` contains the F-004 merge (`git log origin/housing_society_1 --oneline | grep F-004`). If not, stop and report BLOCKED.
> 4. Your task: write `docs/features/F-005-payments-dues/01-requirements.md` for the F-005 row (payments, partial payments, pending dues, late fee, PDF receipt, resident history, reminders, **opening balances** from F-004 Q14), with B-039 and B-040 as the first developer task, and the B-038 question (owner view from `ownerSince`) for the product owner.
> 5. Focus on: reuse of `ChargeService.issue` and the billing lock for late fees (ADR-013); the `BillCancellationPolicy` hook (`BILL_HAS_PAYMENT`); the receipt PDF must escape free text (F-004/OBS-1); reminders need F-010 (not built): state the dependency.
> 6. Finish with `plan-check`, `handoff` and your own ▶ START NEXT AGENT block.
