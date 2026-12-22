# F-006 Extra / one-time charges: handoff notes

Newest note at the bottom.

---
## 2026-12-23 (time not recorded: the agent has no clock) — business-analyst → architect
**Feature:** F-006 Extra / one-time charges  **Stage result:** DONE
**Plan status set to:** Requirements done
**Branch:** `feature/F-006-extra-charges`  **Last commit:** committed by the main session (`F-006: requirements — 01-requirements.md`; this agent has no shell)  **Pushed:** by the main session

### What I did
- Wrote `01-requirements.md`: 8 stories, 58 ACs, 16 business rules, 17 edge cases, screens S-42 to S-44 and the extended bill screens, traceability table (section 12).
- Kept the scope to the plan row: charge all or selected flats once (repairs, events, fines) through the billing engine. Nothing recurring, no drafts, no approval, no per-flat amounts.
- Reuse check on the registry and the code: `ChargeService.issue`, `NumberSeries`, `DuesLedger`, `BillingLock`, `BillCancelService`, `ChargeCalculator`, `FlatPicker`, `BillingVisibility`, `DocumentService`, F-010 type recipe (section 11). Nine traps in the code and schema listed for the design (section 13).
- 13 product-owner questions, each with its default **applied** as the product owner instructed on 2026-12-23 ("use the recommended defaults, record them, list them at the end"). None blocks.
- Decided B-048 (F-010/SEC-10): not part of F-006, with the reason and the condition under which the architect pulls it in (section 13).
- Plan: F-006 row set to Requirements done. Plan check: F-006 in scope ✅, deps ✅ (F-004 Done; F-005 and F-010, which it also uses, Done), branch `feature/F-006-extra-charges` ✅, status → Requirements done.

### Self-verification
- Input items covered: 15 / 15 (table in `01-requirements.md` section 12: the five parts of the plan row, the reuse focus points of the task, F-015 reuse, B-048 decision).
- Partial or not done: none. Not verified by me: nothing was run (no shell); the facts about the code come from reading `com.hsp.billing` and `V15`, `V17`.

### Instructions for architect
1. Read: `CLAUDE.md` → `01-requirements.md` (sections 4, 10, 13 closely) → plan rows F-006, F-015, B-048 → ADR-013, ADR-015, ADR-016 → F-004, F-005, F-010 `02-design.md` (F-010: 2.3 and 5.8) → `docs/FEATURE_REGISTRY.md`.
2. Do: design US-1 to US-8 on the applied defaults; answer D-1 to D-7; keep C-1 to C-5; give an AC → task → test table for the 58 ACs and an estimate per slice (A issue, B view and cancel, C notification).
3. Reuse: the components of section 11. A one-time bill is a `bill` of a new kind with one line of a new source; no second bill table, no second writer, no second visibility rule.
4. Watch out for:
   - **Key business rules:** each flat gets its own bill at once in the same number series (BR-4); one amount rule per charge, same amount or per sq.ft (BR-2); due date 0 to 60 days after the charge date (BR-6); never edited, only cancelled, one bill or the whole charge, paid-directly bills protected (BR-10); late fee as for monthly bills, on the next monthly bill (BR-9, Q5); visibility exactly as for bills (BR-11, Q6); one-time charges must not touch the monthly set-up (BR-14).
   - **Riskiest parts:** AC-8.7 (today `latestMonth()` and `existsBy()` count every bill, and a `bill_run` row for a charge could stop the automatic run); the repeated request and parallel runs (AC-2.4, AC-2.5; no unique index protects one-time bills); every place that prints a month for a bill, above all tenant views and stored receipts (AC-3.8, AC-6.2); line source `PENALTY` is the late fee, not a fine; exactly one of `BILL_ISSUED` / `CHARGE_ISSUED` per bill (AC-7.4).
   - **B-048:** only if your design changes `FlatBillingFacts` or `FlatRecipients` (D-7); then a small own task and a line to the Manager.

### Open questions / blockers
- Q1 to Q13 (section 10): defaults applied, for the product owner's review; none blocks. Q5 (late fee on unpaid one-time bills) has a money effect on residents and Q6 (tenants see one-time bills from move-in) a privacy effect: the product owner should look at these two first → for user.
- DC-11 (new device check) to be added to B-007 → for manager.
- B-048 stays where the Manager planned it unless D-7 says the flat module changes → for architect, manager.

## ▶ START NEXT AGENT
| | |
|---|---|
| **Next agent** | `architect` |
| **Feature** | F-006 Extra / one-time charges, folder `docs/features/F-006-extra-charges/` |
| **Branch** | `feature/F-006-extra-charges` (base `housing_society_1`) |
| **Ready to start?** | ✅ Yes: `01-requirements.md` done (8 stories, 58 ACs), status Requirements done, no blocking question |
| **Command** | `/next-step F-006` |
| **Waiting on you** | Nothing blocks. Q1 to Q13 have their defaults applied for your review (section 10); look first at Q5 (late fee on unpaid one-time bills) and Q6 (tenants see one-time bills from move-in) |

**Copy-paste prompt:**
> Use the **architect** agent for **F-006 Extra / one-time charges** (`docs/features/F-006-extra-charges/`).
> 1. Read first: `CLAUDE.md` → `docs/features/F-006-extra-charges/01-requirements.md` (all; sections 4, 10 and 13 closely) → `docs/PROJECT_PLAN.md` (F-006 and F-015 rows, B-048, Phase 1 phase-end checks) → `docs/decisions/ADR-013-billing-engine.md`, `ADR-015-dues-ledger.md`, `ADR-016-notification-service.md` → F-004 `02-design.md`, F-005 `02-design.md`, F-010 `02-design.md` (sections 2.3 and 5.8) → `docs/FEATURE_REGISTRY.md` → the latest note in `HANDOFF.md` (business-analyst → architect, 2026-12-23).
> 2. Work on branch `feature/F-006-extra-charges` (`git switch feature/F-006-extra-charges`). Never commit to `housing_society_1`.
> 3. Check before starting: `01-requirements.md` exists and the plan status of F-006 is Requirements done. If any is false, stop and report BLOCKED.
> 4. Your task: design F-006 on the applied defaults Q1 to Q13 → deliver `02-design.md` (and an ADR-013 amendment if the bill model changes), committed and pushed on the feature branch.
> 5. Focus on: US-1 to US-8 (58 ACs) with an AC → task → test table; design questions D-1 to D-7, constraints C-1 to C-5 and the nine traps of section 13. Reuse: `ChargeService.issue`, `NumberSeries`, `DuesLedger`, `BillingLock`, `BillCancelService` and `BillCancellationPolicy`, `ChargeCalculator`, `FlatPicker`, `FlatBillingFacts`, `BillingVisibility`, `DocumentService`, `BillingNotificationTypes` (new type `CHARGE_ISSUED`). Watch out: one-time bills must not lock the first billing month, shift rate months or stop the automatic run (AC-8.7); line source `PENALTY` is the late fee, not a fine; exactly one of `BILL_ISSUED` / `CHARGE_ISSUED` per bill; B-048 only if you change the flat module (D-7).
> 6. Finish with `plan-check`, `handoff` and your own ▶ START NEXT AGENT block.
