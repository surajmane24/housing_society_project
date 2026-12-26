# Handoff log — F-012.1 Bank statement upload and payment matching

---
## 2026-12-26 — business-analyst → architect
**Feature:** F-012.1 Bank statement upload and payment matching  **Stage result:** DONE
**Plan status set to:** Requirements done
**Branch:** `feature/F-012.1-bank-statement-payments`  **Last commit:** this note is in the only commit of the stage  **Pushed:** no (written from a session that cannot push; the product owner or the next agent pushes with `git push -u origin feature/F-012.1-bank-statement-payments`)

### What I did
- Wrote `01-requirements.md`: 12 stories, 77 ACs, 12 business rules, a worked example, 15 edge cases, 13 questions with defaults.
- Checked the dependencies: F-003, F-004, F-005, F-006 and F-010 are Done and in the code; F-012 is in development and comes first by order of the product owner. No gateway and no agreement with a bank is needed.
- Drew the line to F-013 (Razorpay) and F-022 (bank reconciliation).
- Added F-012.1 to `docs/PROJECT_PLAN.md`: row, order, milestone M1, one risk, status log.
- Made the branch beside the open F-012 work, without touching its working tree.

### Self-verification
- Request points covered: 7 / 7 (`01-requirements.md` section 12).
- ⚠️ Not checked: no real bank statement was seen. What banks print comes from public descriptions (Q12).
- ⚠️ The Manager has not reviewed the place of F-012.1 in the plan; it was added on the word of the product owner.

### Instructions for the architect
1. Read: `01-requirements.md`, then the files in the prompt below.
2. Do: design US-1 to US-12; first the way a line is recorded at most once (US-4, US-7) and how a line is recognised after its text is deleted (AC-11.3, BR-9), then the signs of BR-4 and BR-5 as one pure, testable rule.
3. Reuse: section 11.
4. Watch out for: the seven notes at the end of section 11.

### Open questions / blockers
- Q1 to Q13: defaults applied → for the product owner. Q12 (sample statements) is needed before the matching is built, not for the design.
- Start only when F-012 is Done.

## ▶ START NEXT AGENT
| | |
|---|---|
| **Next agent** | `architect` |
| **Feature** | F-012.1 Bank statement upload and payment matching, folder `docs/features/F-012.1-bank-statement-payments/` |
| **Branch** | `feature/F-012.1-bank-statement-payments` (stacked on `feature/F-012-admin-dashboard-reports`, ADR-011; base `housing_society_1` once F-012 is merged) |
| **Ready to start?** | ❌ No: waiting on F-012 being Done (order of the product owner). `01-requirements.md` is complete |
| **Command** | After F-012 is Done: `/next-step F-012.1` (→ architect) |
| **Waiting on you** | Q12: two real bank statements, made anonymous, before the matching is built. Please also look at Q1 (one press, no recording by itself) and Q10 (before F-025). The defaults are OK to use for the design; none is approved |

**Copy-paste prompt (when F-012 is Done):**
> Use the **architect** agent for **F-012.1 Bank statement upload and payment matching** (`docs/features/F-012.1-bank-statement-payments/`).
> 1. Read first: `CLAUDE.md` → `docs/PROJECT_PLAN.md` (row F-012.1) → `01-requirements.md` → `docs/FEATURE_REGISTRY.md` → `docs/decisions/ADR-010-spreadsheet-import-export.md`, `ADR-013`, `ADR-015`, `ADR-017`, `ADR-018` → the latest note in `HANDOFF.md` (business-analyst → architect, 2026-12-26).
> 2. Work on branch `feature/F-012.1-bank-statement-payments` (`git switch feature/F-012.1-bank-statement-payments`, only with a clean working tree). Then bring in the finished F-012: `git fetch origin` and `git merge origin/housing_society_1` (or the F-012 branch, if its pull request is not merged yet). Never commit to `housing_society_1`.
> 3. Check before starting: F-012 is Done in the plan after that merge, F-012.1 is "Requirements done", the working tree is clean. If any is false, stop and report BLOCKED.
> 4. Your task: design F-012.1 → deliver `docs/features/F-012.1-bank-statement-payments/02-design.md`, committed and pushed on the feature branch.
> 5. Focus on: US-1 to US-12, all 77 ACs, and the seven notes for the architect in section 11. Reuse: `PaymentService`, `PaymentRules`, `RequestKeys`, `SpreadsheetReader`, `UploadBytes.read`, `FlatBillingFacts`, the flat import page, `ListPage`. Watch out: no second way to write money; the billing lock is never held for the whole batch (AC-7.6); there is no `.csv` reader yet; the lines are kept although ADR-010 keeps nothing at a preview; bank texts are personal data and must not reach a log or a resident.
> 6. Finish with `plan-check`, `handoff` and your own ▶ START NEXT AGENT block.
