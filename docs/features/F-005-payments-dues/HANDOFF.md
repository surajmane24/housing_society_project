# Handoff log — F-005 Payments & dues

---
## 2026-12-20 — business-analyst → product owner, then architect
**Feature:** F-005 Payments & dues  **Stage result:** DONE (open product-owner questions block the design)
**Plan status set to:** Requirements done
**Branch:** `feature/F-005-payments-dues` (from `origin/housing_society_1` at `d9aa737`, pull request #19 merged)  **Last commit:** to be made by the main session: `F-005: requirements — 01-requirements.md`  **Pushed:** no (the business analyst has no shell; the main session commits and pushes)

### What I did
- Wrote `01-requirements.md`: 18 stories, 109 ACs, 19 business rules, permission table 4a, data, screens S-27 to S-33 plus four extended F-004 screens, 18 edge cases, out of scope, traceability.
- Slice 0 is the carry-over: US-1 = B-039 (test code only), US-2 = B-040 (documents only).
- Money rules are exact: allocation order (BR-3), advance (BR-4), balance rule (BR-5), reversal (BR-9), one worked example over three months (4.1), late-fee calculation (4.2).
- 18 product-owner questions with recommended defaults (section 10), among them B-038 (Q12) and reminders without F-010 (Q14).
- Reuse check: no payment, receipt or PDF code exists; only `BILL_HAS_PAYMENT` is reserved (section 11).
- Updated the F-005 row in `docs/PROJECT_PLAN.md` and added one risk line (reminders need F-010; size of F-005).

### Self-verification
- Input items covered: 16 / 16 (section 12 traceability).
- ⚠️ Reminders: only a text to copy or share; sending needs F-010 (Q14).
- ⚠️ The 12 % interest limit for Maharashtra comes from secondary sources, not the gazette (Q9). HSP shows a hint and does not enforce it.
- ⚠️ Not checked by running anything: this stage has no shell. The traps in section 13 come from reading the F-004 code and the F-004 design.

### Instructions for architect
1. Read: `CLAUDE.md` → `01-requirements.md` (all; 4.1, 4.2, 10 with answers, 13) → `docs/PROJECT_PLAN.md` F-005 row, B-038 to B-040 → ADR-013, ADR-005, ADR-007, ADR-012 → F-004 `02-design.md` → `docs/FEATURE_REGISTRY.md`.
2. Do: design US-1 and US-2 as the first developer task, then slices A (US-3 to US-7), B (US-8 to US-12), C (US-13 to US-17), with US-18 throughout; answer D-1 to D-7; write an ADR for the PDF library; estimate per slice.
3. Reuse: `ChargeService.issue` and `BillingLock` for late fees, `BillCancellationPolicy` (`BILL_HAS_PAYMENT`), `FinancialYear` and the `bill_sequence` pattern for receipt numbers, `FlatBillingFacts` for visibility, the list and form kits.
4. Watch out for: key rules BR-3 to BR-5, BR-9, BR-10, BR-14. Riskiest: allocation and release under parallel changes, the cumulative late fee after reversals and backdated payments, escaping and Devanagari in the PDF, the owner visibility rule. The seven code traps of section 13, first of all: opening dues are not a `bill`.

### Open questions / blockers
- Q1 to Q18 (section 10) → for the product owner. Blocking the design: Q1 to Q8, Q10 to Q15. "defaults OK" accepts all.
- DC-9 into B-007; sent reminders into the F-010 scope if Q14 is accepted → for the Manager.

## ▶ START NEXT AGENT
| | |
|---|---|
| **Next agent** | **You, the product owner** (answer Q1 to Q18 in section 10 of `01-requirements.md`, or "defaults OK"); then `architect` |
| **Feature** | F-005 Payments & dues, folder `docs/features/F-005-payments-dues/` |
| **Branch** | `feature/F-005-payments-dues` (base `housing_society_1`) |
| **Ready to start?** | ✅ Yes for the product owner: `01-requirements.md` done, status Requirements done. Architect: ❌ until every blocking question is answered or the defaults are accepted |
| **Command** | After the answers: `/next-step F-005` (→ architect) |
| **Waiting on you** | Q1 to Q18 (blocking: Q1 to Q8, Q10 to Q15; not blocking: Q9, Q16, Q17, Q18). "defaults OK" accepts every recommended default. Look first at Q12 (new owner) and Q14 (reminders) |

After that, run: `/next-step F-005` (→ architect)

**Copy-paste prompt (after the answers):**
> Use the **architect** agent for **F-005 Payments & dues** (`docs/features/F-005-payments-dues/`).
> 1. Read first: `CLAUDE.md` → `docs/features/F-005-payments-dues/01-requirements.md` (all; sections 4.1, 4.2, 10 with the answers, 13) → `docs/PROJECT_PLAN.md` (F-005 row, B-038 to B-040) → `docs/decisions/ADR-013-billing-engine.md`, ADR-005, ADR-007, ADR-012 → F-004 `02-design.md` → `docs/FEATURE_REGISTRY.md` → the latest note in `HANDOFF.md` (business-analyst → product owner, then architect, 2026-12-20).
> 2. Work on branch `feature/F-005-payments-dues` (`git switch feature/F-005-payments-dues`). Never commit to `housing_society_1`.
> 3. Check before starting: `01-requirements.md` exists, status is Requirements done, and section 10 has answers (or "defaults OK") for Q1 to Q8 and Q10 to Q15. If any is false, stop and report BLOCKED.
> 4. Your task: design F-005 with B-039 and B-040 (US-1, US-2) as the first developer task, then slices A to C → deliver `02-design.md` and the ADRs it needs (at least the PDF library), committed and pushed on the feature branch.
> 5. Focus on: D-1 to D-7 and the seven traps of section 13; an AC → task → test table for all 109 ACs; the worked example 4.1 as one automated test. Reuse: `ChargeService.issue`, `BillingLock`, `BillCancellationPolicy`, `FlatBillingFacts`, `ListPage`/`ListScreen`. Watch out: opening dues are not a bill; the waiver must not rewrite a bill; the late fee is cumulative; the PDF escapes free text.
> 6. Finish with `plan-check`, `handoff` and your own ▶ START NEXT AGENT block.

---

## 2026-12-20 — product owner → architect

- Q1 to Q18 answered: every recommended default accepted (recorded in `01-requirements.md` section 10). Q12 = bills from "owner since" plus older bills still unpaid or that the owner paid; Q14 = reminder text to copy or share, automatic sending moves to F-010.
- The architect is **Ready: ✅**. Use the copy-paste prompt of the note above.
- Product owner's request: clear instructions for the developer, tester and security tester, so that the sign-off needs no extra round.
- Recorded and committed by the main session.
