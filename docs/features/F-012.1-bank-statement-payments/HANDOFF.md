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

---

## 2026-12-31 — architect → developer

**Feature:** F-012.1 Bank statement upload and payment matching **Stage result:** DONE
**Plan status set to:** Design done
**Branch:** `feature/F-012.1-bank-statement-payments` **Last commit:** `F-012.1: design — 02-design.md` (this note is in it) **Pushed:** yes

### What I did

- Brought the branch up to date: merged `housing_society_1` (F-012, F-025, Phase 1 fix round). One conflict, `docs/PROJECT_PLAN.md`, solved so that every line of the main branch stays.
- Checked the made-up sample statement in `samples/` against BR-4, BR-5 and US-4 to US-6 and committed it: sums, balances and the equality of the two files are right; the cheque and the cash line now name their state.
- Wrote `02-design.md`: 17 decisions, 25 addresses, 6 tables in `V43__bank_statements.sql`, the matching rule as one pure function with the sample as the worked example, 19 tasks (about 39 days without T-0 and T-19), a test for each of the 77 ACs, texts in three languages (Hindi and Marathi are drafts).
- Compared the requirements of 2026-12-26 with the present code in 18 points (design section 0) and wrote dated notes into `01-requirements.md` (section 13, marks **[N-n]**).
- New `docs/decisions/ADR-020-bank-statements.md`; remark of 2026-12-31 in ADR-010; module and cross-cutting line in `docs/architecture/ARCHITECTURE.md`.

### Self-verification

- ACs covered: 77 / 77 (`02-design.md` section 12.2: task, address or screen, and test for each).
- ⚠️ Nothing of the product was run. Every figure of time and memory is an estimate (D-5, D-13); T-18 measures them.
- ⚠️ No real statement was seen (Q12). What cannot be proven without one is listed in section 11.3.
- ⚠️ Seven new questions Q14 to Q20 with defaults, none approved. Q16 and Q17 change what AC-8.1, AC-8.2 and BR-7 say, to the safe side.

### Instructions for the developer

1. Read: `01-requirements.md` with section 13, `02-design.md`, `samples/README.md`, ADR-020, the remark of 2026-12-31 in ADR-010.
2. Do: T-1 to T-18 in the order of section 10, one commit per task. T-0 (B-129, B-131, screens of B-133) first if the Manager confirms it. T-19 waits for Q12.
3. Reuse: section 2 of the design. Money only through `PaymentService.record`.
4. Watch out for:
   - `PaymentService.record` called from code does not run the annotations of `PaymentCreate`; validate the form with the `Validator` first.
   - The billing lock is the first statement of the transaction of one line; never a transaction around the loop; the pause is outside any transaction.
   - An exception of F-005 inside the line marks the whole transaction for rollback: store the reason in a second, short transaction.
   - The limits of Apache POI hold for the whole process; the smaller sizes of a statement are HSP's own count before the library opens the file.
   - The expected results of the test set are written and committed before `LineMatcher`.
   - The sample is moved to `packages/shared/test-fixtures/bank-statement/`, not copied.
   - No value of a line in a log, an exception text, an audit row or an address of a page.
   - `PROJECT_PLAN.md`: the Manager moves the row of F-012.1 to Phase 2 on his branch; change only the status cells and add one log line, and expect a small conflict.

### Open questions / blockers

- **The developer starts only when the Manager says so:** Phase 1 is not signed off yet → for the Manager.
- Q12: two real statements, made anonymous (design 11.3) → for the product owner. Blocks only T-19.
- Q1 to Q13 and Q14 to Q20: defaults applied, none approved → for the product owner. First Q1, Q16, Q17.
- T-0 as the first task is a proposal of the Manager; the design agrees with two conditions (11.4) → for the Manager.

## ▶ START NEXT AGENT

|                     |                                                                                                                                                                                                                                                             |
| ------------------- | ----------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| **Next agent**      | `developer`                                                                                                                                                                                                                                                 |
| **Feature**         | F-012.1 Bank statement upload and payment matching, folder `docs/features/F-012.1-bank-statement-payments/`                                                                                                                                                 |
| **Branch**          | `feature/F-012.1-bank-statement-payments` (base `housing_society_1`)                                                                                                                                                                                        |
| **Ready to start?** | ❌ No: the design is complete, but Phase 1 is not signed off. The developer starts only when the Manager says so                                                                                                                                             |
| **Command**         | After the Manager's word: `/next-step F-012.1` (→ developer)                                                                                                                                                                                                |
| **Waiting on you**  | Q12: two real statements, made anonymous (section 11.3); it blocks only T-19. Please look at Q1, and at the new Q14 to Q20 (section 11.6), first Q16 and Q17. The defaults are OK to build with; none is approved                                            |

**Copy-paste prompt (when the Manager has released the feature):**

> Use the **developer** agent for **F-012.1 Bank statement upload and payment matching** (`docs/features/F-012.1-bank-statement-payments/`).
>
> 1. Read first: `CLAUDE.md` → `docs/PROJECT_PLAN.md` (row F-012.1) → `01-requirements.md` with its notes of 2026-12-31 → `02-design.md` → `samples/README.md` → `docs/decisions/ADR-020-bank-statements.md`, `ADR-010` (remark of 2026-12-31), `ADR-012`, `ADR-015` → `docs/FEATURE_REGISTRY.md` → the latest note in `HANDOFF.md` (architect → developer, 2026-12-31).
> 2. Work on branch `feature/F-012.1-bank-statement-payments` (`git switch feature/F-012.1-bank-statement-payments`). `git fetch origin` and merge `origin/housing_society_1` first if it moved. Never commit to `housing_society_1`.
> 3. Check before starting: `02-design.md` exists, the status is "Design done", the Manager has released the feature, the working tree is clean. If any is false, stop and report BLOCKED.
> 4. Your task: build T-1 to T-18 of `02-design.md` section 10 in that order (T-0 first if the Manager confirms it; T-19 waits for Q12) → deliver the code with its tests and `03-dev-notes.md`, committed per task and pushed on the feature branch.
> 5. Focus on: all 77 ACs through the table of section 12. Reuse: `PaymentService.record`, `BillingLock`, `RequestKeys`, `SpreadsheetReader`, `UploadBytes`, `@RequestLimit`, `KeyedHasher`, `FlatBillingFacts`, `ListPage`, `FileUpload`, `FlatPicker`. Watch out: no second way to write money; one line per transaction with the billing lock as its first statement, and the pause between lines; validate the payment form yourself before `record`; the expected results of the test set are written before the matcher; no bank text in a log, an audit row or a resident's answer; no real statement in the repository; the sample moves, it is not copied.
> 6. Finish with `plan-check`, `handoff` and your own ▶ START NEXT AGENT block.
