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
