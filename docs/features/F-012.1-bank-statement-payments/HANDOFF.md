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

---
## 2027-01-01 — developer (part 1) → developer (part 2), with two questions for the architect first
**Feature:** F-012.1 Bank statement upload and payment matching  **Stage result:** PARTLY DONE (part 1 of 2: B-143, B-146, T-0 to T-6)
**Plan status set to:** In development (unchanged)
**Branch:** `feature/F-012.1-bank-statement-payments`  **Last commit of code:** `40b09ce9`  **Pushed:** yes

### What I did
- B-143 and B-146 (tests only), T-0 (B-129, B-131, screens of B-133), T-1 to T-6, one commit each; the list is in `03-dev-notes.md` section 3.
- The registry has a section "F-012.1".

### Self-verification
- Tasks of part 1: 9 of 9 built, with tests. ACs: table in `03-dev-notes.md` section 9; most are met as a rule only, because upload and screens are part 2.
- ⚠️ B-143: the cause is likely, not proven. A new failure explains itself now.
- ⚠️ AC-12.1, 12.2 are proven with made-up lines only, and the answers were written by an agent, not by a person.
- ⚠️ `NoticeTimingIT` was red once on GitHub (53075379212) without a cause in the change; finding F-4.

### Instructions for part 2
1. Read: `02-design.md` sections 4, 5.5, 7, 8, 12; `03-dev-notes.md` sections 4, 5, 6.
2. Do: T-7 to T-18 in the order of section 10. T-19 waits for Q12.
3. Reuse, do not write again:
   - File to lines: `StatementFiles.read(bytes, properties.gridLimits())` → `StatementLayouts.find(rows, remembered)` → `StatementRows.read(rows, layout, maxRows, last4)` → `LineTexts.of(row.text(), row.reference())`.
   - Headings to remember with the account: `StatementLayouts.Remembered` (stored as JSON in `bank_account.layout`). A layout that a person sends: bean validation **and** `layout.problems(maxColumns)`.
   - Facts: `MatchFacts` from `FlatBillingFacts.allRefs` (the wing is what stands before the first `-` of the label), `payerNames`, `lastOccupancyChange`, `DuesListService.outstandingByFlat`, `BillQueryService.flatsOfLiveBills`, `PaymentQueryService.live…`. At most 1,000 values a call.
   - Remembered payers are found by a keyed hash; give them to `MatchFacts` by the plain UPI ID of the line and by `MatchFacts.nameKey`.
   - `MatchResult` holds ids and codes only and can be stored as it is.
4. Watch out for:
   - Saving a statement takes the advisory lock `BankAccountService.lockKey(accountId)`.
   - A line that a person decided has the state `MATCHED` with no reasons. `LineReadiness.isTicked` says whether it can be recorded.
   - Match a stored line again with `LineTexts.of(line.getBankText(), line.getReference())`; the typed reference goes into `MatchLine.referenceTyped`.
   - `KnownPayment.lineId` must be set from `statement_line_part`, else a line finds its own payment.
   - `PaymentReversed` comes inside the transaction of the reversal with the billing lock held: a listener that throws undoes the reversal.
   - Everything of the list in the note of 2026-12-31 about recording still holds.
   - Each new address needs a line in `StatementPermissionMatrixIT`; `StatementStore.purge` may be called only from `com.hsp.statement.service.StatementCleanupJob`.

### Open questions / blockers
- **F-1 (money, before T-7)** and **F-2 (before T-10)** in `03-dev-notes.md` section 6 → for the architect.
- F-4 `NoticeTimingIT` → for the manager: place it in the plan.
- Q12, two real statements made anonymous → for the product owner. Q1 to Q20: defaults used, none approved one by one.

## ▶ START NEXT AGENT
| | |
|---|---|
| **Next agent** | `architect` for F-1 and F-2 (a short answer in `02-design.md`), then `developer` for part 2 |
| **Feature** | F-012.1 Bank statement upload and payment matching, folder `docs/features/F-012.1-bank-statement-payments/` |
| **Branch** | `feature/F-012.1-bank-statement-payments` (base `housing_society_1`) |
| **Ready to start?** | Architect: ✅ Yes. Developer, part 2: ❌ not before F-1 is answered; F-2 is needed before T-10 |
| **Command** | `/next-step F-012.1` (→ architect), then `/next-step F-012.1` (→ developer) |
| **Waiting on you** | Q12: two real statements, made anonymous; it blocks only T-19 |

**Copy-paste prompt for the architect:**
> Use the **architect** agent for **F-012.1 Bank statement upload and payment matching** (`docs/features/F-012.1-bank-statement-payments/`).
> 1. Read first: `CLAUDE.md` → `02-design.md` sections 5.3 to 5.5 → `03-dev-notes.md` sections 4 and 6 → the latest note in `HANDOFF.md`.
> 2. Work on branch `feature/F-012.1-bank-statement-payments`.
> 3. Your task: decide F-1 (a "reference" found only in the text can be an account number; the next payment would be "Already recorded" and missed) and F-2 (the second of two real equal payments goes to Check as soon as the first is recorded), look at the deviations 6 to 12, and write the answers into `02-design.md`. If an expected answer of `match-cases.json` changes, say which. No code.
> 4. Finish with `plan-check`, `handoff` and the START NEXT AGENT block for the developer, part 2.

**Copy-paste prompt for the developer, after that:**
> Use the **developer** agent for **F-012.1 Bank statement upload and payment matching**, part 2 (`docs/features/F-012.1-bank-statement-payments/`).
> 1. Read first: `CLAUDE.md` → `docs/PROJECT_PLAN.md` (row F-012.1) → `01-requirements.md` with section 13 → `02-design.md` with the answers to F-1 and F-2 → `03-dev-notes.md` → `docs/FEATURE_REGISTRY.md` (section F-012.1) → the notes of 2026-12-31 and 2027-01-01 in `HANDOFF.md`.
> 2. Work on branch `feature/F-012.1-bank-statement-payments`. `git fetch origin` and merge `origin/housing_society_1` first if it moved. Never commit to `housing_society_1`.
> 3. Check before starting: F-1 is answered in `02-design.md`, the last GitHub run of the branch is green, the working tree is clean. If not, stop and report.
> 4. Your task: T-7 to T-18 in that order, one commit per task, each pushed; T-19 waits for Q12.
> 5. Watch out: money only through `PaymentService.record`; one line per transaction with the billing lock as its first statement and the pause outside; validate the payment form yourself before `record`; no bank text in a log, an exception, an audit row or an address; no real statement in the repository.
> 6. Finish with `plan-check`, `handoff` (→ tester) and your own START NEXT AGENT block.

---
## 2027-01-01 — architect → developer (part 2): the answers to F-1, F-2 and F-5
**Feature:** F-012.1 Bank statement upload and payment matching  **Stage result:** DONE (answers only; documents, no code)
**Plan status set to:** In development (unchanged)
**Branch:** `feature/F-012.1-bank-statement-payments`  **Pushed:** yes

### What I did
- `02-design.md`: new **section 13** (dated 2027-01-01) with the decisions A-1 to A-6, the verdict on the twelve deviations, the reading of all 263 cases of `match-cases.json`, the changes of contract and data, the tasks and the questions Q21 to Q25. The older sections carry the mark **[13.n]** where section 13 goes before them. New task **T-6a**.
- `01-requirements.md`: notes N-17 to N-23 (section 13.1 there) and their marks on AC-4.2 to AC-4.7, AC-6.6, AC-8.4, BR-4 and E-8. No story or criterion added or removed.
- ADR-020 is not changed: its eight points hold. `match-cases.json` is not changed by this stage.
- Run for it: one throwaway test with 23 made-up texts through the matcher as it is, then deleted. Nothing else was run.

### The decisions in short
| | Decision | Built in |
|---|---|---|
| F-1 | One payment stands for one line. The same reference hides a line only against a payment typed by hand, within 3 days, when no other line has that reference. A second line with the reference, or a payment that HSP recorded from another line, makes "Check" (`REFERENCE_ON_OTHER_LINE`); a payment by hand with another date makes "Check" (`REFERENCE_OTHER_DATE`). This holds for a reference from a column as well as from the text | T-6a, T-7, T-8, T-10 |
| F-2 | Step 4 ignores a payment from another line of the **same statement**, not of the same bank account (the wider form would count money twice after a changed reference column with an overlapping period) | T-6a, T-10 |
| F-5 | A safe default exists: "Already recorded" by a cheque number only for a cheque line and a payment received from 100 days before to 3 days after it; else "Check" with the receipt. No decision of the product owner is needed | T-6a |
| New | A choice by hand makes every "Check" line ready, the hint stays. "Already recorded" is worked out again and opens at once when its payment by hand is reversed (`known_payment_id`, V44). A sixth reason to set aside: "Already recorded" | T-6a, T-7, T-8, T-9, T-11 |
| Deviations | All twelve accepted. 9 is the only one that keeps a match and does not ask more; 12 gets two additions (the same day counts; "last used" is the bank date) | T-6a, T-11 |
| Test set | 8 answers change (24, 207, 212, 213, 214, 217, 236, 256), at least 34 cases are new, six kinds of text are wrongly matched today (X-1 to X-6 in section 13.7) | T-6a |

### Self-verification
- F-1, F-2, F-5: each judged against its alternatives, with the cases that were asked for (a real reference typed by hand with another date; two equal payments within 3 days; the same file again, overlapping periods, reversals, a statement deleted and uploaded again). Section 13.2, 13.3, 13.5.
- The 12 deviations: one row each in section 13.6.
- The test set: every group read, table in section 13.7. What I say the code does today was run for 23 texts; the answers of the 34 new cases were **not** run, they do not exist yet (risk R-11).
- Every change has its task and its tests (section 13.9). The mapping of the 77 criteria is unchanged; section 12.2 says which rows are tested additionally.
- ⚠️ Not checked: anything with a real statement (Q12); the Hindi and Marathi drafts of the six new texts; `ARCHITECTURE.md` was not touched (nothing that crosses modules changed).

### Instructions for the developer, part 2
1. Read: `02-design.md` section 13 first, then sections 4, 5.4, 5.5 and 10 with their marks; `01-requirements.md` section 13.1.
2. Do: **T-6a**, then T-7 to T-18 with the additions of section 13.9. T-19 waits for Q12.
3. Order inside T-6a: commit 1 holds only `match-cases.json` (8 changed answers, the new cases) and the new fields of `MatchSet`; commit 2 holds the rule. Push the two together, so that GitHub never runs on a red commit.
4. Watch out for:
   - A case of section 13.7 that the rule of section 13.2 to 13.5 cannot meet is a question to the architect. Do not bend the answer and do not bend the rule.
   - "Same statement" is the upload (`statement_id`), not the bank account and not the file name.
   - 1a and 1b ("Already recorded") go before the date check, the questions 1d to 1g after it.
   - A twin that is set aside is no twin. After set aside and bring back, match the twins again in the same transaction.
   - `PaymentReversedListener` runs inside the reversal with the billing lock held: one update, no matching, and no throw when no line points to the payment.
   - V43 is not edited. `known_payment_id` and the two indexes are a new migration.
   - `LineRecorder` gets its answer from `LineMatcher.match`; the reasons of a failed line are those of section 13.4.
   - Two unit tests say the old rule and change with it: `LineMatcherTest.theReferenceGoesBeforeAChoice` (second half) and `aPaymentNearAChoice`. Name them in the notes as "changed because the rule changed".
   - Everything of the notes of 2026-12-31 and of part 1 still holds.

### Open questions / blockers
- None blocks. Q21 to Q25 (section 13.10) are defaults for the product owner to review; each only asks the Treasurer more often.
- Q12 (two real statements, made anonymous) → product owner. It blocks only T-19, and it now also answers whether the reference of the society's bank repeats (risk R-9).
- For the Manager: the API and the schema of this unbuilt feature changed inside the design (two `why` values, one reason, one warning, one column); ADR-020 holds, no new ADR. About 3 developer days more. F-4 (`NoticeTimingIT`) is still his.
- For the security tester, later: what a resident sees of a reference that was read from a bank text (risk R-8).

## ▶ START NEXT AGENT

|                     |                                                                                                                                                                                                                                       |
| ------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| **Next agent**      | `developer` (part 2)                                                                                                                                                                                                                  |
| **Feature**         | F-012.1 Bank statement upload and payment matching, folder `docs/features/F-012.1-bank-statement-payments/`                                                                                                                           |
| **Branch**          | `feature/F-012.1-bank-statement-payments` (base `housing_society_1`)                                                                                                                                                                  |
| **Ready to start?** | ✅ Yes: F-1, F-2 and F-5 are answered in section 13, the deviations are judged, the tasks are adjusted. The developer checks first that the GitHub run of the last commit of the branch is green (this stage did not wait for it)     |
| **Command**         | `/next-step F-012.1` (→ developer)                                                                                                                                                                                                    |
| **Waiting on you**  | Nothing blocks. Q12: two real statements, made anonymous (section 11.3), blocks only T-19; it matters more now, because only a real file shows whether the bank's reference repeats. To review when you like: Q21 to Q25 (section 13.10) |

**Copy-paste prompt:**

> Use the **developer** agent for **F-012.1 Bank statement upload and payment matching**, part 2 (`docs/features/F-012.1-bank-statement-payments/`).
>
> 1. Read first: `CLAUDE.md` → `docs/PROJECT_PLAN.md` (row F-012.1) → `01-requirements.md` with section 13 (notes N-1 to N-22) → `02-design.md`, above all **section 13** and sections 4, 5.4, 5.5, 10 → `03-dev-notes.md` → `docs/FEATURE_REGISTRY.md` (section F-012.1) → the notes of 2027-01-01 in `HANDOFF.md` (developer part 1, then architect).
> 2. Work on branch `feature/F-012.1-bank-statement-payments`. `git fetch origin` and merge `origin/housing_society_1` first if it moved. Never commit to `housing_society_1`.
> 3. Check before starting: section 13 exists in `02-design.md`, the last GitHub run of the branch is green, the working tree is clean. If not, stop and report.
> 4. Your task: **T-6a first** (two commits: the changed and new answers of `match-cases.json`, then the rule; push them together), then T-7 to T-18 in that order with the additions of section 13.9, one commit per task, each pushed. T-19 waits for Q12.
> 5. Watch out: an answer of the test set is written before the code and is never bent to the code; a case that the rule of section 13 cannot meet goes back to the architect. One payment stands for one line: a second line with its reference asks. Step 4 ignores only payments from another line of the **same statement**, not of the same bank account. "Already recorded" is worked out again and opens when its payment is reversed. `LineRecorder` calls `LineMatcher.match`, it has no rule of its own. V43 is not edited. Everything of the earlier notes about recording, logs and the lock still holds.
> 6. Finish with `plan-check`, `handoff` (→ tester) and your own ▶ START NEXT AGENT block.

---

## 2027-01-01 — developer (part 2a) → developer (part 2b)

**Status:** T-6a to T-12 are finished: everything of this feature works through the API. The status of the feature stays **In development**; part 2b is T-13 to T-18. T-19 waits for two real statements (Q12).

### What was done
- T-6a to T-12, one commit each (T-6a two), see `03-dev-notes.md` section 11. All 25 addresses E1 to E25 exist, each with `PAYMENTS_MANAGE`.
- Money is counted once: section 12 of the notes says which concurrency test proves which case.
- 307 made-up lines: 108 with a sure sign for one flat, 108 Matched, none to a wrong flat. No real statement was seen.

### What the screens need to know (T-13 to T-17)
1. **The order of calls.** Opening a statement: E11 (`POST …/match`), which answers with the statement and its counts, then E12 for the tab. Before the confirmation: E11 again, then E20; send `payments`, `total` and `stamp` of E20 back unchanged with E21. A 409 `STATEMENT_SELECTION_CHANGED` carries the new figures in `summary`: show them and ask again. Then E22 one after the other until `finished`; never two at once.
2. `stopped: BILLING_BUSY` is no error: show "Continue", which is E22 again. Asking again is always safe, also after a lost connection or a 500.
3. One `Idempotency-Key` for one press. A new confirmation is a new key.
4. `RecordRun.otherLines`: lines that another person recorded or took over. No failure; say it in words.
5. Every change of a line (E14 to E18) answers with the new line; its `version` is needed for the next change. Changing one line can change **other lines with the same reference**, so read the tab and the counts again after each change.
6. `rows` of E6 is `[{cells: [...]}]`; the sample rows of E5 can be sent back, without `rowNumber`.
7. `lastFailure` of a line and `reason` of a result are the ten codes of `LineFailure`; `PAYMENT_RULE` has the code of F-005 in `code`. Texts are T-13.
8. `RECEIPT_REVERSED`: the line asks until a person chooses; the old flat is only a suggestion. `known` has the receipt, or for `REFERENCE_ON_OTHER_LINE` the other line with its statement (a link).
9. `ACCOUNT_DIGITS_DIFFER` does not give the digits that were found: the draft of the text with {{found}} needs other words.
10. `receivedFrom` of a split is the owner of the first flat, but each receipt gets the owner of its own flat. Say so beside the field.
11. Bank text, payer and UPI ID are plain text, never HTML and never a link, also in `title` and `aria-label`; not into the address of a page, and not into the log of the browser. The search text goes into the query of E12 as the design has it.
12. E19 answers 404 for a payment that a person typed: that is the normal case, show nothing.
13. The clean-up after 12 months gives `textsRemoved: true` with empty texts.

### For T-18 (browser test, speed)
- `StatementWorld` and the sample give the made-up society. `made-up-statement.csv` needs a real bill number in the place of `2026-27/000123`.
- Seen once on a laptop, not a measurement: 500 lines in 23 s on GitHub and 47 s on a laptop; beside it 50 payments and a charge, none refused, the longest 129 ms (GitHub) and 221 ms (laptop). AC-12.5 (500 in 120 s on GitHub, 5,000 rows with 2,000 flats in 30 s) and the memory of the largest file are open.

### Open questions / blockers
- **None blocks part 2b.** For the architect: F-6 (bill changes do not wait for the lock, AC-7.6 against F-004), F-7, F-8, the deviations 13 to 25, above all 17, 19, 20, 22 and 23, and the four points of T-6a (notes, sections 13 and 14).
- For the manager: F-4 (`NoticeTimingIT`), notes section 14.
- Waiting for the product owner, none approved one by one: Q1 to Q25. Q12 (two real statements, made anonymous) blocks only T-19.

### Verification
- ✅ T-6a to T-12 with their tests; the table of all criteria is in section 16 of the notes.
- ⚠️ AC-7.6 in part (F-6). ⚠️ Everything that needs a screen. ❌ Not run: real statements, a mail server, the speed and memory of T-18, the full suites locally.
- GitHub: 53155635404 (T-10) and 53153906498 (T-9) are green in all ten jobs; the run of the last commit of the branch must be green too before you start.

## ▶ START NEXT AGENT

| | |
|---|---|
| **Next agent** | `developer` (part 2b) |
| **Feature** | F-012.1 Bank statement upload and payment matching, folder `docs/features/F-012.1-bank-statement-payments/` |
| **Branch** | `feature/F-012.1-bank-statement-payments` (base `housing_society_1`) |
| **Ready to start?** | ✅ Yes, when the GitHub run of the last commit of the branch is green |
| **Command** | `/next-step F-012.1` (→ developer) |
| **Waiting on you** | Nothing blocks. Q12: two real statements, made anonymous, for T-19. To review when you like: Q21 to Q25 |

**Copy-paste prompt:**

> Use the **developer** agent for **F-012.1 Bank statement upload and payment matching**, part 2b (`docs/features/F-012.1-bank-statement-payments/`).
>
> 1. Read first: `CLAUDE.md` → `01-requirements.md` with section 13 → `02-design.md` sections 4, 7, 10, 12, 13 → `03-dev-notes.md` sections 11 to 16 → the last note in `HANDOFF.md` ("What the screens need to know") → `docs/FEATURE_REGISTRY.md` (section F-012.1, `ListPage`, `DataTable`, `describeFailedRead`).
> 2. Work on branch `feature/F-012.1-bank-statement-payments`. `git fetch origin` and merge `origin/housing_society_1` first if it moved. Never commit to `housing_society_1`.
> 3. Check before starting: the last GitHub run of the branch is green, the working tree is clean. If not, stop and report.
> 4. Your task: T-13 to T-18 in that order, one commit per task, each pushed. T-19 waits for Q12.
> 5. Watch out: texts in en, hi and mr in the same commit; every screen at 390 and 1280 px in three languages; the order of the calls of a record run; bank text is plain text everywhere; no rule of the matching or of the ticks in the browser, the server says it; no real bank statement in the repository.
> 6. Finish with `plan-check`, `handoff` (→ tester) and your own ▶ START NEXT AGENT block.

## 2027-01-01 — architect → developer (part 2b): the answers to the deviations 13 to 25, the points of T-6a, F-6, F-7 and F-8
**Feature:** F-012.1 Bank statement upload and payment matching  **Stage result:** DONE (answers only; documents, no code)
**Plan status set to:** In development (unchanged)
**Branch:** `feature/F-012.1-bank-statement-payments`  **Pushed:** yes

### What I did
- `02-design.md`: new **section 14** (dated 2027-01-01) with the verdict on the deviations 13 to 25, the rules Y-1 to Y-4, the decisions A-7 to A-10, the changes of the contract, six texts, the tasks T-12a to T-12e and the questions Q26 to Q29. Sections 4.4, 5.3 to 5.5 and 10 carry the mark **[14.n]**.
- `01-requirements.md`: notes N-24 to N-27 (section 13.2 there). No story or criterion added or removed.
- ADR-013: remark of 2027-01-01 (cancellations and set-up changes wait for the billing lock; runs do not). `ARCHITECTURE.md`, row "Concurrency", says the same. ADR-020 is not changed.
- Nothing was run. The code was read at `15a5d8c4`; what this stage says the code does today is marked "(read)" in the design.

### The decisions in short
| | Decision | Built in |
|---|---|---|
| Deviations 13 to 25 | All accepted. 17 with two texts for a divided line; 18 and 20 with a new figure `changedLines`; 21 with a measurement in T-18; 23 is stricter than AC-9.1 on purpose | T-12e, T-13, T-16, T-18 |
| 19, 20 | Checked against two people at once, a run left behind and a changed line: one payment a line, and only what was confirmed is recorded | – |
| T-6a (a), (b) | Accepted as built | – |
| T-6a (c) | **The same risk of a wrong flat exists.** `A/C101` and `S/B302` are accounts (Y-1), `M. B 302` and `A.C 101` are initials or an account (Y-2), `101 & A-102` is money for two flats (Y-3): all ask from now on. A flat with a sure sign is the first suggestion (Y-4). `A-101 102` stays Matched A-101, a known limit with a case that pins it | T-12a |
| F-6 | Cancelling a bill, a month or a charge, the billing settings and the charge heads wait up to 3 seconds for the billing lock, as payments do. A manual bill run still refuses at once. This changes F-004 D-2 and ADR-013 point 3; the ADR carries the remark | T-12b |
| F-8 | Built now: one faulty line is marked `SERVER_FAULT` and skipped, and the step stops there with `LINE_FAULT`; "Continue" goes on | T-12c |
| F-7 | Built now: when the texts of the line are gone, every remembered payer of that flat is forgotten | T-12d |

### Self-verification
- Each of the 13 deviations has its row in section 14.1; 17, 19, 20, 22 and 23 were followed through the code for the cases that were asked (14.2, 14.3).
- (c): the four forms were followed through `LineTexts` and `FlatWords` by reading; the answers of today are not from a run (risk R-14).
- F-6: judged against three other ways; the risks for F-004 and F-006 are listed in 14.5; golden rule 7 is met by the remark in ADR-013.
- Every code change has its task and its tests (14.8). The mapping of the 77 criteria is unchanged.
- ⚠️ Not checked: anything with a real statement (Q12); the Hindi and Marathi drafts of the six new texts; how long a matching of the largest statement holds the lock of the lines (R-12, T-18).

### Instructions for the developer, part 2b
1. Read: `02-design.md` section 14 first, then 4, 7, 10, 12, 13; ADR-013, remark of 2027-01-01; the note of part 2a above ("What the screens need to know") still holds, with the changes below.
2. Do: **T-12a, T-12b, T-12c, T-12d, T-12e**, then T-13 to T-18. T-19 waits for Q12.
3. Order inside T-12a: commit 1 holds only the new cases of `match-cases.json`; commit 2 holds the rule. Push the two together.
4. Watch out for:
   - A case of 14.4 that the rule cannot meet, or an old answer of the 307 that changes, is a question to the architect. Do not bend the answer and do not bend the rule.
   - Y-1: only a **digit** directly behind a short form counts as glued. `A/C 55 C-101` and `C/O A-101` stay Matched.
   - Y-2: only the dot. `FLAT NO. B 302` stays Matched because of the word in front of the dot.
   - Y-3: the number in front must stand alone; `B-102, B-102` is two labels.
   - T-12b: exactly five places wait (`cancel`, `cancelMonth`, `cancelCharge`, the settings, `ChargeHeadService.enter`). `BillRunService.generate` and the automatic run are not touched. Tests of F-004 and F-006 that say "at once" change with the rule; name each one in the notes and weaken none.
   - T-12c: the mark is written only when the line still waits in this run, in its own transaction, without the billing lock. A line whose commit went through is never marked. Other refusals (`BILLING_BUSY`, the caller is no longer allowed) stay as they are.
   - T-12d: only when the texts of the line are gone. With the texts there, only the payer of the line is forgotten, as today.
   - No migration is needed by this section. If `changedLines` cannot be told from the lines without one, say so before you add it.
5. What changes for the screens, beside the 13 points of part 2a:
   - Point 4: beside `otherLines` there is `changedLines`, with its own text; `failedLines` then always has a reason in `lastFailure` of the line.
   - Point 2: `stopped` may also be `LINE_FAULT`: show the text and "Continue"; do not ask again by yourself.
   - Point 7: eleven failure codes; `SERVER_FAULT` is new.
   - Point 10: a divided line with the source `OWNER` shows "Each receipt carries the main owner of its own flat." and no single name; with a typed name it shows "This name is printed on the receipt of every flat of this line."
   - Point 9: the new words of `warning.ACCOUNT_DIGITS` are in 14.7.

### Open questions / blockers
- None blocks. Q26 to Q29 (section 14.9) are defaults for the product owner to review, with Q21 to Q25. Q28 is the only one where the other answer costs work (a payer name for each flat of a divided line, about 2 days).
- Q12 (two real statements, made anonymous) → product owner. It blocks only T-19.
- **For the Manager:** T-12b changes the behaviour of F-004 and F-006, which are Done: five bill changes wait up to 3 seconds for the billing lock where they were refused at once. Same answer code, no contract change, ADR-013 amended. Their tests run in the same CI and the phase-end run should look at billing again (risk R-13). About 3 developer days more. F-4 (`NoticeTimingIT`) is still his.
- For the tester, later: the risks of 14.5; R-12; the known limits of 14.4.
- For the security tester, later: what a resident of one flat reads on his receipt when a name was typed for a divided line (14.2); R-8 as before.

## ▶ START NEXT AGENT

|                     |                                                                                                                                                                                                                        |
| ------------------- | ---------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| **Next agent**      | `developer` (part 2b)                                                                                                                                                                                                  |
| **Feature**         | F-012.1 Bank statement upload and payment matching, folder `docs/features/F-012.1-bank-statement-payments/`                                                                                                            |
| **Branch**          | `feature/F-012.1-bank-statement-payments` (base `housing_society_1`)                                                                                                                                                   |
| **Ready to start?** | ✅ Yes: the deviations 13 to 25, the points of T-6a and F-6 to F-8 are answered in section 14 of `02-design.md`. The developer checks first that the GitHub run of the last commit of the branch is green (this stage did not wait for it) |
| **Command**         | `/next-step F-012.1` (→ developer)                                                                                                                                                                                     |
| **Waiting on you**  | Nothing blocks. Q12: two real statements, made anonymous, for T-19. To review when you like: Q21 to Q29 (sections 13.10 and 14.9); Q28 is the one with a choice (a typed payer name on the receipts of a divided line)   |

**Copy-paste prompt:**

> Use the **developer** agent for **F-012.1 Bank statement upload and payment matching**, part 2b (`docs/features/F-012.1-bank-statement-payments/`).
>
> 1. Read first: `CLAUDE.md` → `01-requirements.md` with section 13 (notes N-1 to N-27) → `02-design.md`, **section 14 first**, then sections 4, 7, 10, 12 and 13 → `03-dev-notes.md` sections 11 to 16 → the two last notes in `HANDOFF.md` (developer part 2a: "What the screens need to know"; architect, second round) → ADR-013 (remark of 2027-01-01) → `docs/FEATURE_REGISTRY.md` (section F-012.1, `BillingLock`, `ListPage`, `DataTable`, `describeFailedRead`).
> 2. Work on branch `feature/F-012.1-bank-statement-payments`. `git fetch origin` and merge `origin/housing_society_1` first if it moved. Never commit to `housing_society_1`.
> 3. Check before starting: section 14 exists in `02-design.md`, the last GitHub run of the branch is green, the working tree is clean. If not, stop and report.
> 4. Your task: **T-12a to T-12e first** (section 14.8; T-12a in two commits pushed together: the new answers of `match-cases.json`, then the rule), then T-13 to T-18 in that order with the additions of sections 13.9 and 14.8, one commit per task, each pushed. T-19 waits for Q12.
> 5. Watch out: an answer of the test set is written before the code and never bent to it; a case that the rule of section 14.4 cannot meet goes back to the architect. T-12b changes F-004 and F-006, which are Done: only the five places of section 14.5 wait, a manual bill run still refuses at once, and every test of those features that changes is named in the notes. After `LINE_FAULT` the screen does not ask again by itself. A divided line never shows one owner's name as if it stood on every receipt. Texts in en, hi and mr in the same commit; every screen at 390 and 1280 px in three languages; bank text is plain text everywhere; no rule of the matching in the browser; no real bank statement in the repository.
> 6. Finish with `plan-check`, `handoff` (→ tester) and your own ▶ START NEXT AGENT block.

---

## 2027-01-01 — developer (part 2b, first half) → developer (part 2b, second half)

**Feature:** F-012.1 Bank statement upload and payment matching  **Stage result:** DONE (T-12a to T-15 of part 2b)
**Plan status set to:** In development (unchanged)
**Branch:** `feature/F-012.1-bank-statement-payments`  **Pushed:** yes

### What I did

- T-12a to T-12e on the server, T-13 texts and client, T-14 menu with the count and S-63, S-66, S-67, T-15 `StepsCard` and S-64. One commit each, T-12a and T-12c in two.
- `03-dev-notes.md`, new sections 17 to 22: what was built, changed tests of F-004 and F-006, deviations 26 to 33, screens looked at, results.
- F-6, F-7 and F-8 are closed.

### Self-verification

- Table in `03-dev-notes.md` section 22. Partial: everything that needs S-65 (T-16), the time and memory of T-18, real statements (T-19).

### What the second half must know

1. **The client is complete.** All hooks for S-65 are in `packages/shared/api/hooks/statements.ts` (`useMatchStatement`, `useStatementLines`, `useLineAction`, `useRecordSummary`, `useStartRecordRun`, `useNextRecordStep`, `useAfterRecordRun`, `usePaymentOrigin` with 404 = nothing), the rules in `validation/statements.ts` (`restToPlace`, `checkParts`, `lineReferenceSchema`, `lineReceivedFromSchema`), and all texts of S-65 in three languages under `statements.*`, with the texts of 13.8 and 14.7. Look there before writing a new one. They were not seen on a screen yet.
2. **Two places to finish:** S-64 ends with a message and a link to the list; send the person to `/bank-statements/[id]` instead. A row of S-63 has no link to its statement yet.
3. `CountTabs` is not built; only S-65 needs it.
4. `LINE_FAULT`: the run does not go on by itself, "Continue" is the next step. After a fault **behind** the commit the line is recorded although the step ended with `LINE_FAULT`, and no result is failed: do not say that the line could not be recorded, read the run again (deviation 26).
5. `failedLines` are lines with a reason, `changedLines` were changed by somebody meanwhile, `otherLines` were recorded or taken over by somebody else. Three different sentences.
6. A divided line with the source `OWNER` shows no single name beside "received from" (14.2).
7. The list "What the screens need to know" of the developer, part 2a (two notes above), still holds.
8. The direct use of SQL classes is allowed only in an approved list (`GuardRailRulesTest`); new lists of a request need a limit (`RequestListRulesTest`). Run both before a push. After a change of an answer record run `OpenApiSpecExportIT` and `gen:api` and put both files into the same commit.
9. For T-17: `tablesCutOff`, `checkScreen`, `setLanguage` and `inEveryLanguage` are in `web/e2e/support.ts`; flats and bills in `web/e2e/seed-billing.sql`. A walk with the Tab key through S-64 and S-65 belongs there.

### Open questions / blockers

- None blocks. To look at: deviations 29 (the same press keeps its key) and 30 (place in the menu) → architect. 33: nobody who speaks Hindi or Marathi as a first language has read the texts → product owner.
- Q12: two real statements, made anonymous → product owner.

## ▶ START NEXT AGENT

| | |
|---|---|
| **Next agent** | `developer` (part 2b, second half) |
| **Feature** | F-012.1 Bank statement upload and payment matching, folder `docs/features/F-012.1-bank-statement-payments/` |
| **Branch** | `feature/F-012.1-bank-statement-payments` (base `housing_society_1`) |
| **Ready to start?** | ✅ Yes: T-12a to T-15 are built and pushed. Check first that the GitHub run of the last commit is green |
| **Command** | `/next-step F-012.1` (→ developer) |
| **Waiting on you** | Nothing blocks. Q12: two real statements, made anonymous, for T-19. Q1 to Q29 are used as defaults |

**Copy-paste prompt:**

> Use the **developer** agent for **F-012.1 Bank statement upload and payment matching**, part 2b, second half (`docs/features/F-012.1-bank-statement-payments/`).
>
> 1. Read first: `CLAUDE.md` → `02-design.md`, sections 14, 13, 7 and 10 → `01-requirements.md`, US-5 to US-9 and section 13 → `03-dev-notes.md` sections 17 to 22 → the last three notes in `HANDOFF.md` → `docs/FEATURE_REGISTRY.md` (section F-012.1).
> 2. Work on branch `feature/F-012.1-bank-statement-payments`. `git fetch origin` and merge `origin/housing_society_1` first if it moved. Never commit to `housing_society_1`.
> 3. Check before starting: the last GitHub run of the branch is green and the working tree is clean. If not, stop and report.
> 4. Your task: T-16 (S-65 with all actions and the run, `CountTabs`, one flat in `FlatPicker`, the origin on the payment page, the filled cheque form, the links from S-63 and S-64), T-17 (browser test of the worked example), T-18 (measurements, README). One commit per task, each pushed. T-19 waits for Q12.
> 5. Watch out: after `LINE_FAULT` the screen does not ask again by itself and does not claim that a recorded line failed. A divided line never shows one owner's name for every receipt. Texts in en, hi and mr; every screen at 390 and 1280 px; bank text is plain text everywhere; no rule of the matching in the browser; no real bank statement in the repository.
> 6. Finish with `plan-check`, `handoff` (→ tester) and your own ▶ START NEXT AGENT block.

---

## 2027-01-02 — Developer → Tester (part 2b, second half: T-16 to T-18, the feature is complete except T-19)

**Status: Dev done.** Plan check: F-012.1 in scope ✅, dependencies Done ✅, branch `feature/F-012.1-bank-statement-payments` ✅.

### What was done

- T-16 `cac982c8`: the screen of a statement (S-65) with every action and the recording, the origin on the payment page, the filled payment form of a cheque, the links from S-63 and S-64.
- T-17 `34c7b5ea`: browser test of the worked example with an `.xlsx`, at both widths, and the whole way with the keyboard alone.
- T-18 `fc234d8a`: the largest statement measured, three slow places repaired without a change of a rule, README section "Bank statements".
- GitHub run 53180332657 (T-16, T-17) is green in all ten jobs. Check the run of the last commit before you start.

### How to run it

- Backend tests: `./mvnw -o verify -DskipUnitTests=true -Dit.test='com.hsp.statement.**'` in `backend`. `StatementSpeedIT` takes a few minutes.
- Browser: `pnpm --filter @hsp/web e2e bank-statements` with the `E2E_*` settings of `web/README.md`. `web/e2e/statement-world.ts` makes the society, flats and dues and cleans up after itself.
- The sample: `packages/shared/test-fixtures/bank-statement/` (`.xlsx`, `.csv`, `expected.json`). All of it is made up.

### What the tester must look at

1. **F-004 and F-006 changed behaviour and need a regression check.** Cancelling a bill, a month or a charge, the billing settings and the charge heads now wait up to 3 seconds for the billing lock instead of refusing at once. A manual bill run still refuses at once.
2. **The screens of T-0 (B-129, B-131, B-133) have not been looked at by anybody since their repair:** my dues, the account of a flat, bills, my bills and bill runs at 390 and 1280 px, and a list that a limit refuses.
3. **Read `match-cases.json` independently:** the developer wrote both the lines and their answers. Ask for each line which flat a person would choose, before you look at the answer.
4. **Names and numbers of people on bills, payments, expenses and flats:** their query changed in T-18 (`summaries`). The mobile number must be masked for the same people as before.
5. The same reference typed by hand on one line and read on another: its query changed in T-18 too.
6. The deviations 34 to 44 in section 26 of the notes, above all 36 to 38, 40 and 42.
7. AC-12.1 and AC-12.2 are proven with **made-up lines only**. The test report must say so until T-19.

**Least sure about:** how S-65 feels on a real phone; the Hindi and Marathi texts; two people who work on one statement at the same time, which was tested on the server but not with two browsers.

### Open questions / blockers

- **F-9 → architect** (section 25 of the notes): with the largest statement, a payment can be refused once with "Billing is busy". It does not stop the tester. It should be decided before the sign-off.
- Deviation 34 → architect: the link to the payment form of a cheque holds its amount, day and cheque number.
- Q12 → product owner: two real statements, made anonymous (T-19). Somebody who speaks Hindi and Marathi should read the texts (33, 44).
- F-4: `NoticeTimingIT` was red once; its cause is not known → manager.

## ▶ START NEXT AGENT

| | |
|---|---|
| **Next agent** | `tester` |
| **Feature** | F-012.1 Bank statement upload and payment matching, folder `docs/features/F-012.1-bank-statement-payments/` |
| **Branch** | `feature/F-012.1-bank-statement-payments` (base `housing_society_1`) |
| **Ready to start?** | ✅ Yes, as soon as the GitHub run of the last commit is green. F-9 can go to the architect at the same time |
| **Command** | `/next-step F-012.1` (→ tester) |
| **Waiting on you** | Nothing blocks. Q12: two real statements, made anonymous, for T-19. Q1 to Q29 are used as defaults |

**Copy-paste prompt:**

> Use the **tester** agent for **F-012.1 Bank statement upload and payment matching** (`docs/features/F-012.1-bank-statement-payments/`).
>
> 1. Read first: `CLAUDE.md` → `01-requirements.md` → `02-design.md`, sections 7, 10, 13 and 14 → `03-dev-notes.md`, sections 23 to 29 → the last note in `HANDOFF.md`.
> 2. Work on branch `feature/F-012.1-bank-statement-payments`. Merge `origin/housing_society_1` first if it moved. Never commit to `housing_society_1`.
> 3. Check before starting: the last GitHub run of the branch is green and the working tree is clean. If not, stop and report.
> 4. Your task: test every acceptance criterion, and the seven points under "What the tester must look at": the regression of F-004 and F-006, the screens of T-0, and your own reading of `match-cases.json` come first.
> 5. Do not put real bank data into the repository, and say in the report that the matching is proven with made-up lines only.
> 6. Write `04-test-report.md`, then finish with `plan-check`, `handoff` (→ security tester, or developer when there are defects) and your own ▶ START NEXT AGENT block.

---

## 2027-01-02 — Architect → Developer (third round: F-9, deviation 34, the deviations 26 to 44, `summaries`; then the tester)

**Feature:** F-012.1 Bank statement upload and payment matching  **Stage result:** DONE
**Plan status set to:** Rework – developer (two small tasks, then the tester). Plan check: F-012.1 in scope ✅, dependencies Done ✅, branch `feature/F-012.1-bank-statement-payments` ✅.
**Documents only:** no code and no test was changed in this stage. Nothing was run; the code was read at `663aef5c`.

### What I did

- `02-design.md` **section 15** (new): the cause of F-9 as read in the code, five alternatives, decision **A-11**, every case of the new lock order, deviation 34 with decision **A-12**, a verdict for each deviation 26 to 44, the check of `summaries`, two tasks with their tests, Q30 to Q33, R-16 to R-19.
- **F-9 is repaired, not by steps.** The cause is that a reversal waits for the lock of the statement lines while it holds the billing lock. From T-20 on it takes the lock of the lines first. The matching, the saving of a file and the recording of a line are not touched.
- **Deviation 34 is corrected:** the design said two things; the rule counts. The cheque form is filled inside the tab, and no address fills it (T-21).
- The deviations 29, 30, 31, 35 to 43 are confirmed. 39 gets one clearer sentence (T-21). 41 tells the Treasurer twice, which is enough.
- `ResidentAccessService.summaries`: society, deleted people and masking behave as before (read). One direct test is asked from the tester.
- ADR-013: remark of 2027-01-02. `ARCHITECTURE.md`: the row "Bank statements". `01-requirements.md`: notes N-28 to N-31. `PROJECT_PLAN.md`: the risk row of F-9, the status, one log line.

### Self-verification

- Asked: 4 points. Answered: 4 of 4 (15.1 to 15.4; 15.5; 15.6; 15.7).
- The mapping of the 77 criteria (12.2) is unchanged. AC-7.6 → T-20; AC-6.5 and the rule of section 7 → T-21.
- ⚠️ Everything is checked by reading, not by a run (R-17). I-1 of T-20 must be red before the change.

### Instructions for the developer

1. Read: `02-design.md` section 15 (15.1 to 15.3, 15.5, 15.8, 15.9) → ADR-013, remark of 2027-01-02 → `03-dev-notes.md` sections 25 and 26.
2. Do, one commit each, **tests first and red**:
   - **T-20:** `PaymentService.reverse` publishes "a reversal starts" before it takes the billing lock; `com.hsp.statement` takes the lock of the lines there with `LineChanges.lock`; the listener of `PaymentReversed` keeps its call; comments and registry rows; `StatementSpeedIT` allows only 200 and 201. Tests I-1 to I-5 of 15.9.
   - **T-21:** "Record cheque" hands the values over in `sessionStorage`; S-29 reads nothing from the address; `linkFilters.recordPayment` goes; the new text of `statements.run.keepOpen` in en, hi and mr.
3. Reuse: `LineChanges.lock`, `SocietyWaits`, the way `BillingWaitIT` holds a lock in another transaction, `StatementWorld.booksAreRight()`, `pickFilters` for the checks of the hand-over.
4. Watch out for:
   - Nobody asks for the lock of the lines while he holds the billing lock. If you find a second place that needs both, stop and ask.
   - Do not cut the matching or the saving into steps, and do not move the listener's work to a later transaction.
   - T-20 touches F-005 (Done). Name every test of F-005 that changes, with its reason; none may be loosened.
   - The reversal can now be refused by the limit of waiting requests before it has changed anything. The screen must show that like any other refusal by a limit.
   - The hand-over is read once and removed; a hand-over for another flat is removed and not used.
   - No measured time in the repository.
5. Then hand over to the **tester** with the seven points of your note of 2027-01-02 and the five points "for the tester" of 15.9.

### Open questions / blockers

- Nothing blocks.
- Q30 to Q33 → product owner, to review when he likes (section 15.10). None is about money without a safe default.
- Backlog proposal "match and save a very large statement in steps" (15.4) → Manager, to number and plan.
- R-16: T-20 changes the first step of a reversal of F-005 → Manager, to know.
- Still open from before: Q12 (two real statements, T-19), the Hindi and Marathi texts (33, 44), F-4 (`NoticeTimingIT`, Manager).

## ▶ START NEXT AGENT

| | |
|---|---|
| **Next agent** | `developer` (T-20 and T-21), then `tester` |
| **Feature** | F-012.1 Bank statement upload and payment matching, folder `docs/features/F-012.1-bank-statement-payments/` |
| **Branch** | `feature/F-012.1-bank-statement-payments` (base `housing_society_1`) |
| **Ready to start?** | ✅ Yes: section 15 of `02-design.md` exists and is pushed. The developer checks first that the GitHub run of the last commit of the branch is green |
| **Command** | `/next-step F-012.1` (→ developer) |
| **Waiting on you** | Nothing blocks. Q12: two real statements, made anonymous, for T-19. To review when you like: Q30 to Q33 (section 15.10) |

**Copy-paste prompt:**

> Use the **developer** agent for **F-012.1 Bank statement upload and payment matching**, tasks T-20 and T-21 (`docs/features/F-012.1-bank-statement-payments/`).
>
> 1. Read first: `CLAUDE.md` → `02-design.md`, **section 15** (15.1 to 15.3, 15.5, 15.8, 15.9) → `docs/decisions/ADR-013-billing-engine.md` (remark of 2027-01-02) → `03-dev-notes.md` sections 25 and 26 → the last note in `HANDOFF.md` (architect → developer, 2027-01-02).
> 2. Work on branch `feature/F-012.1-bank-statement-payments`. `git fetch origin` and merge `origin/housing_society_1` first if it moved. Never commit to `housing_society_1`.
> 3. Check before starting: section 15 exists in `02-design.md`, the last GitHub run of the branch is green, the working tree is clean. If not, stop and report.
> 4. Your task: **T-20** (a reversal takes the lock of the statement lines before the billing lock) and **T-21** (the cheque form is filled inside the tab, not through the address; the sentence "keep this page open"), one commit each, **the tests of section 15.9 first and red, then the change**.
> 5. Watch out: nobody asks for the lock of the lines while he holds the billing lock; the matching, the saving and the recording of a line are not touched; the listener of `PaymentReversed` keeps its call for the lock; `StatementSpeedIT` allows only 200 and 201 afterwards; a case that the order of section 15.3 cannot meet goes back to the architect. No address may fill the payment form. No measured time, no local path and no real bank data in the repository.
> 6. Add sections to `03-dev-notes.md`, update `docs/FEATURE_REGISTRY.md` (`LineChanges`, `BillingLock`), finish with `plan-check`, `handoff` (→ tester, with the five points "for the tester" of section 15.9) and your own ▶ START NEXT AGENT block.

---

## 2027-01-02 — Developer → Tester (third round: T-20 and T-21; the feature is complete except T-19)

**Status: Dev done.** Plan check: F-012.1 in scope ✅, dependencies Done ✅, branch `feature/F-012.1-bank-statement-payments` ✅.

### What was done

- **T-20** (`5024bf65`): a reversal takes the lock of the statement lines before the billing lock (A-11). **F-9 is closed, AC-7.6 is met** also while the largest statement is matched. `StatementSpeedIT` allows only 200 and 201.
- **T-21** (`02abf365`): the payment form of a cheque is filled inside the tab; no address holds or fills its values (A-12). "Keep this page open" says now that leaving stops the recording and loses nothing.
- Notes: `03-dev-notes.md` sections 30 to 37.

### How to run it

- The locks: `./mvnw -o verify -DskipUnitTests=true -Dit.test='ReversalLockIT,SocietyWaitsIT'` in `backend`; `StatementSpeedIT` takes some minutes, let it run alone.
- Browser: `pnpm --filter @hsp/web e2e bank-statements` with the `E2E_*` settings of `web/README.md`.
- The sample: `packages/shared/test-fixtures/bank-statement/`. All of it is made up.

### What the tester must look at

**New, from section 15.9 of the design**

1. One direct test of `ResidentAccessService.summaries` (15.7): a membership of another society and a deleted one are absent, the number is masked without the right and whole with it, 1,001 ids give 1,001 answers.
2. Record a cheque from a line, go back: the line asks "maybe recorded" and offers "It is this receipt" (number 35).
3. Leave S-65 during a recording and come back: nothing is recorded twice, the rest is ready, the figures are true (39).
4. Save a file whose lines are all known and read both texts (41).
5. After T-21, look into the history of the browser: no address of HSP holds an amount, a day or a cheque number of a line.

**From the notes before, still open**

6. Regression of **F-004, F-005 and F-006:** changes of bills, months, charges, settings and charge heads wait up to 3 seconds for the billing lock; a manual bill run refuses at once. **F-005 is new here:** a reversal has a new first step. It can be refused with "Other changes of your society are being saved right now" when three requests of the society wait already; then nothing was changed. One security test of F-005 was adapted to it (notes, section 33).
7. The screens of T-0 (B-129, B-131, B-133) at 390 and 1280 px: my dues, the account of a flat, bills, my bills, bill runs, and a list that a limit refuses.
8. Read `match-cases.json` independently: ask for each line which flat a person would choose, before you look at the answer.
9. Names and masked mobile numbers of people on bills, payments, expenses and flats, because the query behind `summaries` changed.
10. The same reference typed by hand on one line and read on another.
11. The deviations 35 to 42 and 45 to 50 in the notes.
12. AC-12.1 and AC-12.2 are proven with **made-up lines only**. The report must say so until T-19.

**Least sure about:** two people who work on one statement at the same time in two browsers; S-65 on a real phone; the Hindi and Marathi texts; the time of the largest upload on a small computer (number 49).

### Open questions / blockers

- Nothing blocks.
- Product owner: Q12 (two real statements, made anonymous, for T-19); somebody who speaks Hindi and Marathi reads the texts (33, 44 and the new sentence); Q21 to Q33 are defaults to review.
- Manager: the backlog item "match and save a very large statement in steps" (15.4), R-16 (T-20 changes a reversal of F-005), number 49, F-10 (a test of the shared package that can go over its time on a busy computer), F-4 (`NoticeTimingIT` was red once).

## ▶ START NEXT AGENT

| | |
|---|---|
| **Next agent** | `tester` |
| **Feature** | F-012.1 Bank statement upload and payment matching, folder `docs/features/F-012.1-bank-statement-payments/` |
| **Branch** | `feature/F-012.1-bank-statement-payments` (base `housing_society_1`) |
| **Ready to start?** | ✅ Yes, as soon as the GitHub run of the last commit is green in all ten jobs |
| **Command** | `/next-step F-012.1` (→ tester) |
| **Waiting on you** | Nothing blocks. Q12: two real statements, made anonymous, for T-19. To review when you like: Q21 to Q33 |

**Copy-paste prompt:**

> Use the **tester** agent for **F-012.1 Bank statement upload and payment matching** (`docs/features/F-012.1-bank-statement-payments/`).
>
> 1. Read first: `CLAUDE.md` → `01-requirements.md` → `02-design.md`, sections 7, 10 and 13 to 15 → `03-dev-notes.md`, sections 23 to 37 → the last note in `HANDOFF.md`.
> 2. Work on branch `feature/F-012.1-bank-statement-payments`. Merge `origin/housing_society_1` first if it moved. Never commit to `housing_society_1`.
> 3. Check before starting: the last GitHub run of the branch is green and the working tree is clean. If not, stop and report.
> 4. Your task: test every acceptance criterion and the twelve points under "What the tester must look at". Begin with the regression of F-004, F-005 and F-006, the screens of T-0, your own reading of `match-cases.json`, and the names and masked numbers after the change of `summaries`.
> 5. Do not put real bank data, measured times or local paths into the repository (it is public), and say in the report that the matching is proven with made-up lines only.
> 6. Write `04-test-report.md`, then finish with `plan-check`, `handoff` (→ security tester, or developer when there are defects) and your own ▶ START NEXT AGENT block.

---

## 2027-01-02 06:14 — tester → developer

**Feature:** F-012.1 Bank statement upload and payment matching **Stage result:** SENT BACK
**Plan status set to:** Rework – developer
**Branch:** `feature/F-012.1-bank-statement-payments` **Last commit:** the commit with this note (`F-012.1: test — report …`) **Pushed:** yes

### What I did

- Read all 327 lines of `match-cases.json` blind: 322 agree; the other five are explained in the report (3.1). None goes to a flat its text does not name, apart from the known limits.
- Wrote 74 lines of my own: 18 differ from the answer a person would give. They are BUG-1 to BUG-5 and O-1.
- Money, files, roles, two people, closed page, broken connection, cheque: held, with own tests on the server and in the browser.
- Regression of F-004, F-005, F-006, the import, expenses and the T-0 screens: held. The change of `PaymentsSecurityTesterIT` is right.
- Added the direct test of `summaries`, `StatementMoneyTesterIT`, `TesterLinesTest` and `bank-statements-tester.spec.ts`.

### Self-verification

- Input items covered: 77 / 77 criteria (`04-test-report.md`, section 1): 70 ✅, 5 ⚠️, 2 ❌.
- ❌ AC-5.6 (BUG-1), AC-12.1 (BUG-1, BUG-2). ⚠️ AC-4.3 (BUG-3), AC-5.3 (BUG-2), AC-6.5 (BUG-4), AC-11.9 (no native reader), AC-12.2 (made-up lines only).

### Instructions for developer

1. Read: `04-test-report.md` sections 2, 3 and 6, then `tester-match-cases.json`.
2. Repair **BUG-1, BUG-2 and BUG-3** (Major). Repair **BUG-4 and BUG-5** (Minor) in the same round, because they are in the same classes.
3. `TesterLinesTest` turns red for every repaired case. Then remove the field `defect` of that case and nothing else; the field `answer` stays.
4. Reuse: `LineTexts`, `FlatWords`, `LineMatcher`; the new lines may be copied into `match-cases.json`.
5. Watch out for: a stricter rule must not lose sure lines. AC-12.2 asks for 95 %; the set stands at 115 of 115. For BUG-3, two references that differ only by zeros in front are the same one, on both sides of the comparison (the line and the books) and also for twins in one file. A cheque number such as `004512` keeps its zeros.
6. Leave O-1 (wings with digits) and O-2 (returned money) alone until the architect or the product owner has answered.

### Open questions / blockers

- O-1: may a date such as "1-12" be a sure sign in a society whose wings are digits? → for the architect and the product owner.
- O-2: is returned money of the society ("REV", "REFUND") to be asked about? → for the product owner.
- Q12: two real statements, made anonymous → for the product owner. Until then AC-12.1 and AC-12.2 rest on made-up lines.
- O-6: the speed test of the largest statement can be red once on a busy computer → for the manager.

## ▶ START NEXT AGENT

| | |
|---|---|
| **Next agent** | `developer` |
| **Feature** | F-012.1 Bank statement upload and payment matching, folder `docs/features/F-012.1-bank-statement-payments/` |
| **Branch** | `feature/F-012.1-bank-statement-payments` (base `housing_society_1`) |
| **Ready to start?** | ✅ Yes: `04-test-report.md` is there, status "Rework – developer" |
| **Command** | `/next-step F-012.1` |
| **Waiting on you** | Nothing blocks the repair. To answer when you like: O-1, O-2, Q12 |

**Copy-paste prompt:**

> Use the **developer** agent for **F-012.1 Bank statement upload and payment matching** (`docs/features/F-012.1-bank-statement-payments/`).
>
> 1. Read first: `CLAUDE.md` → `04-test-report.md` (sections 2, 3, 6) → `02-design.md` sections 7, 13, 14 → the latest note in `HANDOFF.md` (tester → developer, 2027-01-02 06:14).
> 2. Work on branch `feature/F-012.1-bank-statement-payments`. Never commit to `housing_society_1`.
> 3. Check before starting: the working tree is clean and the status is "Rework – developer". If not, stop and report BLOCKED.
> 4. Your task: repair BUG-1, BUG-2 and BUG-3 (Major), and BUG-4 and BUG-5 (Minor) with them → code, tests, `03-dev-notes.md`, committed and pushed.
> 5. Watch out: in `tester-match-cases.json` remove only the field `defect` of a repaired case, never change an `answer`; no sure line of `match-cases.json` may be lost; cheque numbers keep their zeros; leave O-1 and O-2 alone.
> 6. Afterwards the **tester** checks these defects again (re-check round). Finish with `plan-check`, `handoff` and your own ▶ START NEXT AGENT block.

---

## 2027-01-02 06:56 — architect → developer

**Feature:** F-012.1 Bank statement upload and payment matching **Stage result:** DONE (answers to the test report; documents only)
**Plan status set to:** Rework – developer (unchanged)
**Branch:** `feature/F-012.1-bank-statement-payments` **Last commit:** the commit with this note (`F-012.1: design — section 16 …`) **Pushed:** yes

### What I did

- Read the test report, the code of `com.hsp.statement.matching`, every place where a reference is compared, and both sets of made-up lines.
- **Turned the rule for a sure sign round** (`02-design.md` section 16, A-13). Before: a label was sure unless a listed form stood beside it. Now: a label or a bill number is sure only when it stands whole (16.4) and HSP can say of every other piece of the text what it is (16.5). Everything else is "Check" with the flat of the label first.
- **Counted with a throw-away script outside the repository, deleted again** (a copy of the rule in another language, not the product): 107 of 115 sure lines of `match-cases.json` and 19 of the tester's 20 stay sure; the 17 lines of the tester that are wrongly sure today all ask; none of the lines that ask today becomes sure. 124 new lines written to break the rule are in 16.8 with their answers.
- **References** (A-14, 16.9): compared through a key worked out at reading. Zeros in front make no difference; letters in front ask and never hide. Nothing stored is changed. The form of F-005 asks by the same key.
- **The kind of a line** (A-15, 16.10): the first kind word decides.
- **O-1 and O-2** decided as "Check" (the careful defaults the product owner asked for), O-3 decided as "Check", O-5 confirmed as built.
- Requirements notes N-32 to N-37, ADR-020 remark, plan: row, one risk, backlog proposals B-147 and B-148, log.

### Self-verification

- BUG-1: W-2 and W-8, U-1 (16.4, 16.5), T-23. BUG-2: O-2, U-2, U-3 (16.5), T-23. BUG-3: 16.9, T-25. BUG-4: 16.10, T-24. BUG-5: W-4, T-23. O-1: W-7. O-2: B of 16.5. O-3: O-1 to O-3 of 16.5. O-5: 16.11.
- AC-4.3, AC-4.4, AC-4.6, AC-5.2, AC-5.3, AC-5.6, AC-6.5, AC-12.1: each has a task and tests in 16.14. The mapping of the 77 criteria (12.2) is unchanged.
- ⚠️ **AC-12.2 (95 %):** 126 of 135 made-up sure lines stay sure, 93 %. Named as a finding in 16.7, not hidden by the new answers.
- ⚠️ **Not proven:** the counts come from a copy of the rule, not from the product (L-5). T-22 confirms them or reports. No real statement was seen (Q12).
- ⚠️ Three known limits stay (16.13, L-1 to L-3); two are pinned as cases.

### Instructions for developer

1. Read section 16 whole; it goes before 5.3, 5.4, 13 and 14. Then the table of tasks in 16.14.
2. **T-22 first, tests only and red:** the eight changed answers of 16.7, the 124 lines of 16.8 with full expected answers written by hand from 16.4 to 16.6, `ReferenceKeyTest`, the kinds, the two property tests. Push it together with T-23.
3. **T-23:** the rule. Replace `addedTo`, `inFrontOf` and `isInitial`; do not keep the old lists beside the new rule. **T-24:** the kind. **T-25:** references, V45, the form of F-005. **T-26:** two signs, one hint, three texts in three languages. **T-27:** notes, registry, README.
4. Reuse: `FlatWords.find` and `numbers.in` as they are (candidates and numbers of live flats); `LineTexts` for what is removed; `PaymentRules` for the plain form of a reference; `StatementSchemaIT` for the migration.
5. Traps:
   - `tester-match-cases.json`: never change an `answer`. Remove only `defect` of a repaired case (20, 34 to 37, 39, 40, 41, 45, 46, 53, 60, 66, 67, 70 to 73). Line 49 gets `"defect": "design 16.7, line 49"`: the rule asks there and the tester decides.
   - `match-cases.json`: a state or flat changes only as the table of 16.7 says. Anything else that changes, and any case the rule cannot meet, goes back to the architect. A changed list of signs on a line that stays "Check" is named in the commit and in the notes.
   - Every row of 16.4 and 16.5 only takes sureness away. If a line that asks today becomes "Matched", something was built wrong.
   - A candidate that is not whole gives no sign by itself; its number still counts as a flat number.
   - `TEXT_NOT_CLEAR` and `MONEY_BACK` never make a suggestion alone and never count as a sure sign.
   - References: nothing stored is rewritten, `LineKeys` is not touched, "alike" never says "Already recorded", cheque numbers never go through the key, `billing` does not depend on `statement`. The SQL function and `ReferenceKey` are compared by one test.
   - `TRANSFER` and `TRF` are not on the list `electronic`.
   - No measured time, no local path, no real bank data; every new line passes `NoRealDataTest`.

### For the Manager

- A-14 changes the duplicate question of the payment form of **F-005 (Done)**: it asks for more references (zeros or letters in front). It refuses nothing, and the confirmation is unchanged (R-23).
- AC-12.2 stands at 93 % on made-up lines with the new rule; whether that is accepted is for the sign-off.
- New backlog proposals to place: B-147, B-148.

### Open questions / blockers

- Nothing blocks the developer.
- Q34 to Q40 (16.15): defaults applied, product owner to review. First Q37 (a label beside something HSP cannot place asks: nine of 135 made-up sure lines) and Q39 (references).
- Q12: two real statements, made anonymous. T-19 now also looks at L-1 to L-3.
- Line 49 of the tester: he decides at the re-check.

## ▶ START NEXT AGENT

|                     |                                                                                                                                                                                                 |
| ------------------- | ----------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| **Next agent**      | `developer` (T-22 to T-27), then `tester` (re-check)                                                                                                                                            |
| **Feature**         | F-012.1 Bank statement upload and payment matching, folder `docs/features/F-012.1-bank-statement-payments/`                                                                                     |
| **Branch**          | `feature/F-012.1-bank-statement-payments` (base `housing_society_1`)                                                                                                                            |
| **Ready to start?** | ✅ Yes: BUG-1 to BUG-5 and O-1 to O-5 are answered in section 16 of `02-design.md`. The developer checks first that the GitHub run of the last commit of the branch is green                    |
| **Command**         | `/next-step F-012.1` (→ developer)                                                                                                                                                              |
| **Waiting on you**  | Nothing blocks. Q12: two real statements, made anonymous, for T-19. To review when you like: Q34 to Q40 (section 16.15), first Q37 (nine of 135 made-up sure lines ask now) and Q39 (references) |

**Copy-paste prompt:**

> Use the **developer** agent for **F-012.1 Bank statement upload and payment matching**, tasks T-22 to T-27 (`docs/features/F-012.1-bank-statement-payments/`).
>
> 1. Read first: `CLAUDE.md` → `04-test-report.md` (sections 2, 3, 6) → `02-design.md`, **section 16** (all of it; it goes before sections 5.3, 5.4, 13 and 14) → `docs/decisions/ADR-020-bank-statements.md` (remark of 2027-01-02) → the last note in `HANDOFF.md` (architect → developer, 2027-01-02).
> 2. Work on branch `feature/F-012.1-bank-statement-payments`. `git fetch origin` and merge `origin/housing_society_1` first if it moved. Never commit to `housing_society_1`.
> 3. Check before starting: section 16 exists in `02-design.md`, the last GitHub run of the branch is green, the working tree is clean, the status is "Rework – developer". If not, stop and report.
> 4. Your task: **T-22** (tests only: the eight changed answers, the 124 new lines, the tests of `ReferenceKey` and of the kind, the two property tests), **T-23** (the rule of 16.2 to 16.6), **T-24** (the kind of a line), **T-25** (references, V45, the form of F-005), **T-26** (three enum values and three texts), **T-27** (notes, registry, README). **Tests first and red, then the change;** T-22 and T-23 are pushed together.
> 5. Watch out: in `tester-match-cases.json` never change an `answer`; remove only the field `defect` of a repaired case, and give line 49 the field of section 16.7. An expected answer of `match-cases.json` changes only as the table of 16.7 says; a line whose state would change and that is not in that table, or a case the rule cannot meet, goes back to the architect. Nothing that is stored is rewritten: references keep their zeros, `LineKeys` is not touched, cheque numbers are never compared through the key. "Alike" never says "Already recorded". `billing` must not depend on `statement`. No measured time, no local path and no real bank data in the repository; every line is made up and passes `NoRealDataTest`.
> 6. Add sections to `03-dev-notes.md`, update `docs/FEATURE_REGISTRY.md`, finish with `plan-check`, `handoff` (→ tester, with the points "for the tester at the re-check" of section 16.14) and your own ▶ START NEXT AGENT block.

---

## 2027-01-02 10:11 — developer → tester

**Feature:** F-012.1 Bank statement upload and payment matching **Stage result:** DONE WITH ISSUES (two points for the architect, none stops the re-check)
**Plan status set to:** Dev done
**Branch:** `feature/F-012.1-bank-statement-payments` **Last commit:** the commit with this note (`F-012.1: dev — T-27 …`) **Pushed:** yes

### What I did

- T-22 to T-27 as section 16 of the design says: BUG-1 to BUG-5 and O-1 to O-3 (`03-dev-notes.md` sections 38 to 46).
- Counted with the product: 107 of 115 and 19 of your 20 sure lines stay sure, 0 lines to a wrong flat, 0 lines that asked are sure now. The old code matched 76 of the 90 new lines that must ask.
- V45 tested on a filled database; the defects repeated on an own running server; the three new texts looked at in three languages at 1280 and 390 px.
- Your answers in `tester-match-cases.json` are untouched. The field `defect` is gone from 18 lines, line 49 has the one of 16.7.
- One phone test of F-009 that was red by chance waits correctly now (F-12).

### Self-verification

- T-22 to T-27: 6 of 6, table in section 46.
- ⚠️ T-25: V45 has a stored column that the database makes; the design says "no column" (deviation 51, with the reason). The architect has to confirm it.
- ⚠️ AC-12.1: `B-WING A-101` (a hyphen between the letter and the word) is still Matched (deviation 55). Not built, because no row of 16.5 says it.
- ⚠️ AC-12.2: 93 %, the finding of 16.7.

### Instructions for tester

1. Read: `02-design.md` section 16 → `03-dev-notes.md` sections 38 to 46 → this note.
2. Do, as 16.14 says: your 74 lines without `defect`; **line 49, you decide:** change your answer or report it; the 124 lines 328 to 451 read blind, as the first set; the steps of BUG-3, also through the payment form of F-005; a bank that pads every reference, recorded after ten payments were typed by hand.
3. Then the lines 452 to 470 (references), the reasons on the tab "Check", and the regression of the payment form.
4. Reuse: `StatementWorld`, `StatementSureSignIT`, `StatementReferenceIT`, `OnlySaferTest` (add a piece to its list and it stands beside every sure line).
5. Least sure about: words next to a wing or a number that no list knows (deviation 55 is one), and real bank texts, which nobody has seen (Q12).

### Open questions / blockers

- Deviations 51 and 55 → architect. They can be answered while the re-check runs; if 51 is refused, V45 changes before it is released, and the re-check of BUG-3 has to be repeated.
- F-13 (Minor, → manager): `OperatorWarningsIT` of the complaints is red when every integration test runs on one database, because its clock goes on with the real time. GitHub and the class alone are green. Nothing of this stage touches it.
- Q34 to Q40: defaults applied → product owner, to review. Q12: two anonymous statements → product owner (T-19).

## ▶ START NEXT AGENT

|                     |     |
| ------------------- | --- |
| **Next agent**      | `tester` (re-check of BUG-1 to BUG-5); `architect` beside it, only for deviations 51 and 55 |
| **Feature**         | F-012.1 Bank statement upload and payment matching, folder `docs/features/F-012.1-bank-statement-payments/` |
| **Branch**          | `feature/F-012.1-bank-statement-payments` (base `housing_society_1`) |
| **Ready to start?** | ✅ Yes, as soon as the GitHub run of the last commit is green: the code, its tests and the notes are there, status "Dev done" |
| **Command**         | `/next-step F-012.1` (→ tester) |
| **Waiting on you**  | Nothing blocks. Q12: two real statements, made anonymous, for T-19. To review when you like: Q34 to Q40 |

**Copy-paste prompt:**

> Use the **tester** agent for **F-012.1 Bank statement upload and payment matching**, re-check after the rework T-22 to T-27 (`docs/features/F-012.1-bank-statement-payments/`).
>
> 1. Read first: `CLAUDE.md` → `04-test-report.md` → `02-design.md` section 16 → `03-dev-notes.md` sections 38 to 46 → the last note in `HANDOFF.md` (developer → tester, 2027-01-02).
> 2. Work on branch `feature/F-012.1-bank-statement-payments`. Never commit to `housing_society_1`.
> 3. Check before starting: the last GitHub run of the branch is green in all ten jobs, the working tree is clean, the status is "Dev done". If not, stop and report.
> 4. Your task: re-check BUG-1 to BUG-5 and O-1 to O-3, and the regression of the payment form of F-005 → a new section in `04-test-report.md` with PASS or FAIL, committed and pushed on the feature branch.
> 5. Focus on: your 74 lines and your decision on line 49; the 124 lines of 16.8 read blind; the steps of BUG-3; a bank that pads every reference after ten payments typed by hand. Watch out: deviation 55 is known and with the architect; no real bank data, no local path and no measured time in the repository; every made-up line passes `NoRealDataTest`.
> 6. Finish with `plan-check`, `handoff` and your own ▶ START NEXT AGENT block.

---

## 2027-01-02 10:42 — architect → developer

**Feature:** F-012.1 Bank statement upload and payment matching **Stage result:** DONE (deviations 51 to 56 answered; one of them needs a repair)
**Plan status set to:** Rework – developer
**Branch:** `feature/F-012.1-bank-statement-payments` **Last commit:** the commit with this note (`F-012.1: design — section 17 …`) **Pushed:** yes

### What I did

- `02-design.md` section 17, documents only. No code and no test changed.
- **Deviation 55: it must ask (A-19).** Your line was one of a family. I ran the matcher of the product over 150 made-up lines in a throw-away test, deleted again: 68 are matched today and must ask. Among them is a second gap that deviation 55 does not name: a remembered payer who writes `302 B` where B-302 is a flat is matched to his own flat.
- **Deviation 51: confirmed (A-20).** V45 stays. ADR-020 has a second remark; 16.9 and 16.12 are marked.
- Deviations 52, 53, 54, 56 and the signs of 189 and 190: confirmed or accepted (17.3).
- Section 16 corrected in place: 90, 32 and 2 (17.4).

### Self-verification

- Every point of the order has its part: 17.1 (55 and its relatives, with the table of forms), 17.2 (51, five checks), 17.3, 17.4, 17.5 (tasks), 17.6 (questions and risks).
- ⚠️ The answers "after" of 17.1 are read from the rule, not run (R-28). One "today" (`A-101 ए विंग`) is read in the code.
- AC-12.1 and AC-5.2 map to T-28 to T-30; no other criterion changes.

### Instructions for developer

1. Read: `02-design.md` section 17 → ADR-020, second remark → this note.
2. Order: **T-28** (tests only, 68 lines red) → **T-29** (the rule) → **T-30** (through the server) → **T-31** (notes, README, registry). T-28 and T-29 are pushed together.
3. Reuse: everything is in `SureSigns`. One new method gives the wing names of a wing word; O-3 (`namesAnotherWing`) and U-3 g (`isKnownNumber`) both use it, and `hasWingBehind` gets the exception of W-3 e. `LineTexts`, `LineMatcher`, `FlatWords`, the contract, the database and the texts stay as they are.
4. Traps:
   - **One place gives sureness:** the own wing beside a wing word (13 lines). Keep it as narrow as the row says; T-28 (3) tests each of the 13 with another wing.
   - The number of a live flat is no wing name unless a live flat has it as its wing; else `<p>A WING 302` keeps asking.
   - A letter glued behind a wing word (`WINGB`) is a pinned limit (L-6), not a case to repair.
   - The ten new words go into `wingWords` only, not into `labelWords`.
   - An older line whose state changes, or a line the rule cannot meet, goes back to me.
   - V45 is not touched.

### Open questions / blockers

- Q41 to Q44: defaults applied → product owner, to review. None blocks.
- Q12: two anonymous statements → product owner (T-19), as before.
- F-13 (Minor, `OperatorWarningsIT`) → manager, as the developer reported; not part of this round.

## ▶ START NEXT AGENT

|                     |     |
| ------------------- | --- |
| **Next agent**      | `developer` (T-28 to T-31), then `tester` (re-check) |
| **Feature**         | F-012.1 Bank statement upload and payment matching, folder `docs/features/F-012.1-bank-statement-payments/` |
| **Branch**          | `feature/F-012.1-bank-statement-payments` (base `housing_society_1`) |
| **Ready to start?** | ✅ Yes: deviations 51 to 56 are answered in section 17 of `02-design.md`. The developer checks first that the GitHub run of the last commit of the branch is green |
| **Command**         | `/next-step F-012.1` (→ developer) |
| **Waiting on you**  | Nothing blocks. Q12: two real statements, made anonymous, for T-19. To review when you like: Q34 to Q44, the new ones are Q41 to Q44 (section 17.6) |

**Copy-paste prompt:**

> Use the **developer** agent for **F-012.1 Bank statement upload and payment matching**, tasks T-28 to T-31 (`docs/features/F-012.1-bank-statement-payments/`).
>
> 1. Read first: `CLAUDE.md` → `02-design.md`, **section 17** (it goes before 16.4, 16.5, 16.9 and 16.12 where they differ) → `docs/decisions/ADR-020-bank-statements.md` (second remark of 2027-01-02) → the last note in `HANDOFF.md` (architect → developer, 2027-01-02).
> 2. Work on branch `feature/F-012.1-bank-statement-payments`. `git fetch origin` and merge `origin/housing_society_1` first if it moved. Never commit to `housing_society_1`.
> 3. Check before starting: section 17 exists in `02-design.md`, the last GitHub run of the branch is green, the working tree is clean, the status is "Rework – developer". If not, stop and report.
> 4. Your task: **T-28** (tests only: the 151 lines of 17.1 from case 471 on, the new pieces of `OnlySaferTest`, the test of the 13 lines that become sure), **T-29** (the four rows of 17.1 in `SureSigns`, one method for the wing names, ten words in `statement-words.json`), **T-30** (three lines through the server), **T-31** (notes, release note of F-012.1 in the README, registry). **Tests first and red, then the change;** T-28 and T-29 are pushed together.
> 5. Watch out: V45 stays as it is (deviation 51 is confirmed). The answers "after" of 17.1 were read from the rule and not run: a line the rule cannot meet, or an older line whose state changes, goes back to the architect and is not bent. The only place that gives sureness is the own wing beside a wing word; `B-302 B` and `A-101 A` keep asking. A letter glued behind a wing word (`WINGB`) is a pinned limit, not a case to repair. Never change an `answer` of `tester-match-cases.json`. No measured time, no local path and no real bank data in the repository; every line is made up and passes `NoRealDataTest`.
> 6. Add sections to `03-dev-notes.md`, update `docs/FEATURE_REGISTRY.md`, finish with `plan-check`, `handoff` (→ tester, with the points "for the tester at the re-check" of 16.14 and 17.5) and your own ▶ START NEXT AGENT block.

---

## 2027-01-02 11:27 — developer → tester

**Feature:** F-012.1 Bank statement upload and payment matching **Stage result:** DONE WITH ISSUES (points 57 and 59 are for the architect; they do not block the re-check)
**Plan status set to:** Dev done
**Branch:** `feature/F-012.1-bank-statement-payments` **Last commit:** the commit with this note (`F-012.1: dev — T-31 …`) **Pushed:** yes

### What I did

- T-28 to T-31 of `02-design.md` section 17: a text that names another wing beside a wing word, or glued to it, asks in every form of the design; the own wing of the label stays sure.
- 151 made-up lines written first and red, then the change in `SureSigns` and ten words in `statement-words.json`. Nothing else of the product changed: V45, addresses, fields, texts and screens are as they were.
- Counted with the product: 0 of 695 lines go to a wrong flat; 68 lines that were matched ask; 13 lines that asked are sure, exactly those of the design; no older line changed its state; AC-12.2 stays at 126 of 135 (93 %).
- README: release note "F-012.1 (V43 to V45)". Registry: what to do when the key of a reference changes.

### Self-verification

- T-28 to T-31: 4 of 4, `03-dev-notes.md` sections 47 to 53.
- ⚠️ AC-12.1: made-up lines only, and the forms of point 59 are still matched. ⚠️ AC-12.2: 93 %, the finding of 16.7.

### Instructions for tester

1. Read: `02-design.md` sections 16 and 17 → `03-dev-notes.md` sections 38 to 53 → this note.
2. Do the re-check of 16.14: your 74 lines without the field `defect`; line 49 (16.7: change your answer or report it); the 124 lines of 16.8 (cases 328 to 451) read blind; the steps of BUG-3 and the payment form of F-005; a statement of a bank that pads every reference, recorded after ten payments were typed by hand; BUG-1, BUG-2, BUG-4 and BUG-5 through the server.
3. Do the re-check of 17.5: the cases from 471 on read blind, **first the 13 that become sure (600 to 612)**; own forms of a wing that section 17 does not list.
4. Judge point 59: `WING, B A-101`, `WING "B" A-101`, and a remembered payer with `302,B` or `302 (B)` are matched today. Is this a defect, and how severe?
5. Reuse: `MatchSet`, `LineMatcherSetTest.society`, `TesterLinesTest`, `OnlySaferTest` (pieces beside every sure line), `StatementWorld` for the server.
6. Watch out for:
   - Point 57: the own number of the flat beside a wing word (`C-5 TOWER 5`) asks, although one half-sentence of 17.1 reads otherwise.
   - `WINGB`, `B A-101`, `EAST WING WEST-7` are pinned limits (L-6, L-7), `BWING` counts only where a wing B exists.
   - Line 63 of your set stays "Check" and now also suggests B-302.
   - The release step of V45: server stopped, backup before.
   - What I am least sure about: forms nobody has listed. The rule was found incomplete five times, and I found more by trying.

### Open questions / blockers

- Points 57 and 59 → architect (59 after the tester's judgement).
- Q21 to Q44: defaults applied → product owner, to review. None blocks.
- Q12: two anonymous statements → product owner (T-19).
- F-13 (Minor, `OperatorWarningsIT`) → manager, as before.

## ▶ START NEXT AGENT

|                     |     |
| ------------------- | --- |
| **Next agent**      | `tester` (re-check) |
| **Feature**         | F-012.1 Bank statement upload and payment matching, folder `docs/features/F-012.1-bank-statement-payments/` |
| **Branch**          | `feature/F-012.1-bank-statement-payments` (base `housing_society_1`) |
| **Ready to start?** | ✅ Yes: T-28 to T-31 are built, status "Dev done". The tester checks first that the GitHub run of the last commit of the branch is green |
| **Command**         | `/next-step F-012.1` (→ tester) |
| **Waiting on you**  | Nothing blocks. Q12: two real statements, made anonymous, for T-19. To review when you like: Q21 to Q44 |

**Copy-paste prompt:**

> Use the **tester** agent for **F-012.1 Bank statement upload and payment matching**, re-check after the rework (`docs/features/F-012.1-bank-statement-payments/`).
>
> 1. Read first: `CLAUDE.md` → `01-requirements.md` → `02-design.md` sections 16 and 17 → `03-dev-notes.md` sections 38 to 53 → `04-test-report.md` → the last note in `HANDOFF.md` (developer → tester, 2027-01-02).
> 2. Work on branch `feature/F-012.1-bank-statement-payments`. Never commit to `housing_society_1`.
> 3. Check before starting: status "Dev done", working tree clean, the last GitHub run of the branch green in ten jobs. If not, stop and report BLOCKED.
> 4. Your task: check BUG-1 to BUG-5 and O-1 to O-3 again and the new rule for wings → a new part in `04-test-report.md`, committed and pushed on the feature branch.
> 5. Focus on: the points of 16.14 and 17.5; the 13 lines that become sure (cases 600 to 612) first and blind; own forms of a wing; point 59 of the developer notes (`WING, B A-101`, `302,B`) with a severity. Watch out: every line made up and passing `NoRealDataTest`; no local path, no measured time.
> 6. Finish with `plan-check`, `handoff` and your own ▶ START NEXT AGENT block.

## 2027-01-02 11:56 — architect → developer

**Feature:** F-012.1 Bank statement upload and payment matching **Stage result:** DONE (answers to the deviations 57 to 60; documents only)
**Plan status set to:** Rework – developer
**Branch:** `feature/F-012.1-bank-statement-payments` **Last commit:** the commit with this note (`F-012.1: design — section 18 …`) **Pushed:** yes

### What I did

- `02-design.md` section 18: the wing rule is turned round (A-21). A wing word in the text must be explained by the own wing beside it, or the line asks (row O-4). The own number of a remembered payer names nobody only when no other letter stands beside it (row O-2, written anew). "Beside" is any characters that are neither letters nor digits; the list of signs goes.
- Run with the product at `e359b586`, the rule put in for the run and taken out again: 2 of 695 made-up lines change from matched to "Check" (586 `A-101 TOWER VIEW`, 593 `<p>302 K`), 2 get one more suggestion (527, 528), no line of the older 470 and none of the tester changes, none becomes sure. Of 100 own lines 46 that are matched today ask, 44 stay matched, 8 keep asking, 2 that name the own wing become sure.
- Deviation 57 confirmed, the row "Wing name" of 17.1 corrected. 58 confirmed. 60 accepted.
- Limits named in 18.4 (L-6 to L-10). Defaults Q45 to Q47. Backlog proposal B-149. Risk row and status in `docs/PROJECT_PLAN.md`. `ARCHITECTURE.md` and ADR-020 are unchanged: nothing cross-cutting moved.

### Self-verification

- Every point asked is answered: the rule (18.1), its cost in both sets and the own lines (18.2), the name of the society (18.3), misspelt wing words and a wing without a wing word (18.4, L-7 and L-9), the deviations (18.5), tasks (18.6), defaults and risks (18.7).
- The mapping of the 77 criteria (12.2) is unchanged; AC-5.2, AC-5.3, AC-12.1 to AC-12.3 are served by T-32 to T-34.
- ⚠️ Read from the rule and not run: `GREEN TOWER A-101` (L-7 b); that the cases 545 to 551 keep their signs (the run added `TEXT_NOT_CLEAR` there, the design says not to); `C-5 C WING`. T-32 shows all three.

### Instructions for developer

1. Read: `02-design.md` section 18, then 17.1 with its marks **[18.n]**.
2. Order: T-32 (tests only, red) → T-33 (`SureSigns`) → T-34 (through the server) → T-35 (notes, registry). T-32 and T-33 are pushed together.
3. Reuse: `wingNames` and `hasWingBehind` of `SureSigns`, `OnlySaferTest` (pieces beside every sure line), `MatchSetCoverageTest`, `StatementSureSignIT`.
4. Watch out for:
   - A label of F explains a wing word only on its right (`WING A-101` sure, `A-101 WING` asks); on the right also behind one `NO` or `NUMBER`.
   - The neighbour of the own number passes over words of `labelWords`, however many; a removed piece ends the way.
   - The wing of another flat beside the own number adds `FLAT_NUMBER` for that flat and nothing else; another letter adds `TEXT_NOT_CLEAR`.
   - The signs in `OnlySaferTest` come from a loop, with signs outside ASCII and runs of signs; no written list of cases stands in for it.
   - The limits of 18.4 are pinned, not repaired. No list of misspellings, no new word in `statement-words.json`, B-149 is not built.
   - A line the rule cannot meet, or an older line whose state changes beside 586 and 593, goes back to the architect.
   - The time of the search grows with the length of the text, also over long runs of signs and label words.

### Open questions / blockers

- Q45 to Q47: defaults applied → product owner, to review. None blocks.
- Q12: two anonymous statements → product owner (T-19); T-19 also measures the limit of Q47.
- B-149 → manager, to place.

## ▶ START NEXT AGENT

|                     |     |
| ------------------- | --- |
| **Next agent**      | `developer` (T-32 to T-35), then `tester` (re-check) |
| **Feature**         | F-012.1 Bank statement upload and payment matching, folder `docs/features/F-012.1-bank-statement-payments/` |
| **Branch**          | `feature/F-012.1-bank-statement-payments` (base `housing_society_1`) |
| **Ready to start?** | ✅ Yes: deviations 57 to 60 are answered in section 18 of `02-design.md`. The developer checks first that the GitHub run of the last commit of the branch is green |
| **Command**         | `/next-step F-012.1` (→ developer) |
| **Waiting on you**  | Nothing blocks. Q12: two real statements, made anonymous, for T-19. To review when you like: Q21 to Q47, the new ones are Q45 to Q47 (section 18.7) |

**Copy-paste prompt:**

> Use the **developer** agent for **F-012.1 Bank statement upload and payment matching**, tasks T-32 to T-35 (`docs/features/F-012.1-bank-statement-payments/`).
>
> 1. Read first: `CLAUDE.md` → `02-design.md`, **section 18** (it goes before 17.1 where they differ) and 17.1 → the last note in `HANDOFF.md` (architect → developer, 2027-01-02).
> 2. Work on branch `feature/F-012.1-bank-statement-payments`. `git fetch origin` and merge `origin/housing_society_1` first if it moved. Never commit to `housing_society_1`.
> 3. Check before starting: section 18 exists in `02-design.md`, the last GitHub run of the branch is green, the working tree is clean, the status is "Rework – developer". If not, stop and report.
> 4. Your task: **T-32** (tests only: the lines of 18.2 from case 622 on, the four older answers of 18.2, the loop over signs in `OnlySaferTest`, the two lines that become sure, the time), **T-33** (O-4 and the new O-2 in `SureSigns`, one method for "may stand between"), **T-34** (three lines through the server), **T-35** (notes, registry). **Tests first and red, then the change;** T-32 and T-33 are pushed together.
> 5. Watch out: a label of F explains a wing word only on its right (`WING A-101` sure, `A-101 WING` asks). The cases 545 to 551 keep their answers: the wing of another flat beside the own number adds `FLAT_NUMBER` for that flat and nothing else. The limits of 18.4 (`BLCK B`, `BLOCKNO B`, `WINGB`, `B A-101`, `EAST WING WEST-7`, `2ND TOWER A-101`) are pinned, not repaired; no list of misspellings and no new word in `statement-words.json`. B-149 is not built. A line the rule cannot meet, or an older line whose state changes beside 586 and 593, goes back to the architect. Never change an `answer` of `tester-match-cases.json`. No measured time, no local path and no real bank data in the repository; every line is made up and passes `NoRealDataTest`.
> 6. Add sections to `03-dev-notes.md`, update `docs/FEATURE_REGISTRY.md`, finish with `plan-check`, `handoff` (→ tester, with the points "for the tester at the re-check" of 16.14, 17.5 and 18.6) and your own ▶ START NEXT AGENT block.

## 2027-01-02 12:21 — developer → tester

**Feature:** F-012.1 Bank statement upload and payment matching **Stage result:** DONE WITH ISSUES (point 61 for the architect to confirm, point 62 for the tester to judge; neither blocks the re-check)
**Plan status set to:** Dev done
**Branch:** `feature/F-012.1-bank-statement-payments` **Last commit:** the commit with this note (`F-012.1: dev — T-35 …`) **Pushed:** yes

### What I did

- T-32 to T-35 of `02-design.md` section 18: a wing word asks unless the own wing stands beside it or the own label on its right; another letter beside the own number of a remembered payer asks; no list of signs any more.
- 86 made-up lines (cases 622 to 707) and a loop over signs written first and red, then the change in `SureSigns` only.
- Counted with the product: 0 of 781 lines go to a wrong flat; 46 lines that were matched ask; 2 that asked are sure, exactly those of the design; of the older lines only 586 and 593 changed their state; your 74 lines are unchanged in every detail; AC-12.2 stays at 126 of 135 (93 %).
- Through the server: 7 lines were ticked before the change, 4 after, and one press records only these 4.

### Self-verification

- T-32 to T-35: 4 of 4, `03-dev-notes.md` sections 54 to 60.
- ⚠️ AC-12.1: made-up lines only, and the forms of point 62 are still matched. ⚠️ AC-12.2: 93 %, the finding of 16.7.

### Instructions for tester

1. Read: `02-design.md` sections 16, 17 and 18 (18 goes before 17.1) → `03-dev-notes.md` sections 38 to 60 → this note.
2. The re-check, all points of 16.14, 17.5 and 18.6 in one list:
   1. Your 74 lines without the field `defect`; line 49 (16.7: change your answer or report it).
   2. The 124 lines of 16.8 (cases 328 to 451), read blind.
   3. BUG-3: its steps, the payment form of F-005, and a statement of a bank that pads every reference, recorded after ten payments were typed by hand.
   4. BUG-1, BUG-2, BUG-4 and BUG-5 through the server.
   5. The cases 471 to 621 read blind, first the 13 that become sure (600 to 612).
   6. The cases from 622 on read blind, first the two that become sure (kind `SAME_WING_ANY_SIGN_SURE`: `B-302 B, WING`, `TOWER, 1 FLAT 1-101`).
   7. Own forms of a wing, with signs and words that sections 17 and 18 do not use.
   8. The prices of 18.2 (`TOWER VIEW`, `BUILDING FUND`, `302 K`) and point 63, judged as the person who does the ticking.
3. Judge point 62 of the notes with a severity, first `302 DEC 2026 B`, `302 SHARMA B`, `302 A/B` and `302 | B` of a remembered payer of A-302.
4. Reuse: `MatchSet`, `LineMatcherSetTest.society`, `TesterLinesTest`, `OnlySaferTest` (pieces and signs), `StatementWorld` for the server.
5. Watch out for:
   - A label explains a wing word only on its right: `WING A-101` is sure, `A-101 WING` asks.
   - Section 18 is meant as the last change of this rule: a further rare form goes to the backlog unless it is Critical or Major.
   - The limits of 18.4 (L-6 to L-10) are pinned on purpose.
   - The release step of V45: server stopped, backup before.
   - What I am least sure about: how often real texts ask now (T-19), and point 62 (a) and (b).

### Open questions / blockers

- Point 61 → architect, to confirm.
- Q21 to Q47: defaults applied → product owner, to review. None blocks.
- Q12: two anonymous statements → product owner (T-19, also for the limit of Q47).
- B-149, and F-13 (Minor, `OperatorWarningsIT`) → manager, as before.

## ▶ START NEXT AGENT

|                     |     |
| ------------------- | --- |
| **Next agent**      | `tester` (re-check) |
| **Feature**         | F-012.1 Bank statement upload and payment matching, folder `docs/features/F-012.1-bank-statement-payments/` |
| **Branch**          | `feature/F-012.1-bank-statement-payments` (base `housing_society_1`) |
| **Ready to start?** | ✅ Yes: T-32 to T-35 are built, status "Dev done". The tester checks first that the GitHub run of the last commit of the branch is green |
| **Command**         | `/next-step F-012.1` (→ tester) |
| **Waiting on you**  | Nothing blocks. Q12: two real statements, made anonymous, for T-19. To review when you like: Q21 to Q47 |

**Copy-paste prompt:**

> Use the **tester** agent for **F-012.1 Bank statement upload and payment matching**, re-check after the rework (`docs/features/F-012.1-bank-statement-payments/`).
>
> 1. Read first: `CLAUDE.md` → `01-requirements.md` → `02-design.md` sections 16, 17 and 18 → `03-dev-notes.md` sections 38 to 60 → `04-test-report.md` → the last note in `HANDOFF.md` (developer → tester, 2027-01-02 12:21).
> 2. Work on branch `feature/F-012.1-bank-statement-payments`. Never commit to `housing_society_1`.
> 3. Check before starting: status "Dev done", working tree clean, the last GitHub run of the branch green in ten jobs. If not, stop and report BLOCKED.
> 4. Your task: check BUG-1 to BUG-5, O-1 to O-3 and the rule for wings again → a new part in `04-test-report.md`, committed and pushed on the feature branch.
> 5. Focus on: the eight points of the list in the handoff note (16.14, 17.5, 18.6); the lines that become sure first and blind (cases 600 to 612, and the two of the kind `SAME_WING_ANY_SIGN_SURE`); point 62 of the developer notes with a severity. Watch out: a further rare form goes to the backlog unless it is Critical or Major; every line made up and passing `NoRealDataTest`; no local path, no measured time.
> 6. Finish with `plan-check`, `handoff` and your own ▶ START NEXT AGENT block.

---

## 2027-01-02 13:45 — tester → security-tester

**Feature:** F-012.1 Bank statement upload and payment matching **Stage result:** DONE WITH ISSUES (three Minor defects, backlog B-150)
**Plan status set to:** Testing done
**Branch:** `feature/F-012.1-bank-statement-payments` **Last commit:** the commit with this note (`F-012.1: test — report of round 2 …`) **Pushed:** yes

### What I did

- Verdict of round 2: PASS WITH MINOR ISSUES. BUG-1 to BUG-5 closed, O-1 to O-3 checked, all through the real server with own texts.
- 294 older lines read blind (260 agree, no other flat in any), 149 own new lines, answers first.
- Point 62 judged: every form Minor. Point 61 has a test. Line 49 stays "sure", an accepted price.
- Ten typed payments and a bank that pads every reference: each transfer counted once; the form of F-005 asks.
- The three new texts looked at in three languages at two widths; 29 browser tests and the server tests of statement, billing and people run again.

### Self-verification

- Criteria covered: 77 of 77. 74 met, 3 partly: AC-11.9 (no native reader), AC-12.1 (made-up lines only), AC-12.2 (93 %, expected 95 %: a finding).
- Not run: real statements (T-19), a real phone, a screen reader, Maestro.

### Instructions for security-tester

1. Read: `01-requirements.md` (US-11, section 4a) → `02-design.md` → `03-dev-notes.md` → `04-test-report.md`, round 2.
2. Do: the security test of the whole feature, `05-security-report.md`.
   1. All 25 addresses with every role and with a second society.
   2. The upload: hostile `.xlsx` and `.csv`, size, rows, many at once.
   3. V43 to V45 under row level security; the rights of the SQL functions.
   4. Bank texts, names and UPI IDs of outsiders in logs, audit, messages, receipts and lists; the clean-up after 12 and 24 months.
   5. What the question of the payment form tells, now that more references are found.
   6. Time of the matching with hostile texts of the full length.
3. Reuse: `StatementWorld`, `StatementPermissionMatrixIT`, `StatementLogIT`, `StatementFileGateTest`, `OnlySaferTest` (hostile texts).
4. Watch out for: the repository is public (made-up lines only, `NoRealDataTest`); a bank may put a text of a stranger on the screen; V45 needs a stopped server and a backup.

### Open questions / blockers

- Q12: two anonymous statements → product owner, for T-19 before the sign-off.
- B-150 (BUG-6 to BUG-8, O-11) and the finding of AC-12.2 → manager.
- O-13 and point 61 → architect, to see; none blocks.

## ▶ START NEXT AGENT

| | |
|---|---|
| **Next agent** | `security-tester` |
| **Feature** | F-012.1 Bank statement upload and payment matching, folder `docs/features/F-012.1-bank-statement-payments/` |
| **Branch** | `feature/F-012.1-bank-statement-payments` (base `housing_society_1`) |
| **Ready to start?** | ✅ Yes: round 2 is PASS WITH MINOR ISSUES, status "Testing done" |
| **Command** | `/next-step F-012.1` |
| **Waiting on you** | Nothing blocks the security test. Q12: two real statements, made anonymous, for T-19, before the sign-off. To review when you like: Q21 to Q47 |

**Copy-paste prompt:**

> Use the **security-tester** agent for **F-012.1 Bank statement upload and payment matching** (`docs/features/F-012.1-bank-statement-payments/`).
>
> 1. Read first: `CLAUDE.md` → `01-requirements.md` → `02-design.md` (sections 0 to 12, then 15 to 18) → `03-dev-notes.md` → `04-test-report.md` (part "Round 2") → the latest note in `HANDOFF.md` (tester → security-tester, 2027-01-02).
> 2. Work on branch `feature/F-012.1-bank-statement-payments`. Never commit to `housing_society_1`.
> 3. Check before starting: status "Testing done", working tree clean, the last GitHub run of the branch green in ten jobs. If not, stop and report BLOCKED.
> 4. Your task: the security test of the whole feature → `05-security-report.md`, committed and pushed on the feature branch.
> 5. Focus on: the 25 addresses with every role and a second society; the upload (hostile `.xlsx` and `.csv`, limits, many at once); the six tables of V43, V44 and V45 under row level security, and the rights of the functions; bank texts, names and UPI IDs in logs, audit, messages and exports; the clean-up after 12 and 24 months; what a resident can read of a payment from a statement; the question of the payment form, which names receipt and flat. Watch out: the repository is public, every line made up, weaknesses described by effect only. Only Critical and High findings block (ADR-008).
> 6. Finish with `plan-check`, `handoff` and your own ▶ START NEXT AGENT block.

---
## 2027-01-02 15:00 — security-tester → developer
**Feature:** F-012.1 Bank statement upload and payment matching  **Stage result:** SENT BACK
**Plan status set to:** Rework – developer
**Branch:** `feature/F-012.1-bank-statement-payments`  **Last commit:** the commit `F-012.1: security — ...` that holds this note  **Pushed:** yes

### What I did
- `05-security-report.md`: **FAIL**. 0 Critical, 1 High (SEC-1), 2 Medium (SEC-2, SEC-3), 2 Low (SEC-4, SEC-5). Only SEC-1 blocks (ADR-008).
- `StatementSecurityTesterIT`: five new tests, green. Together with 17 other classes 161 tests run by me, all green. No product code changed.
- Plan: status, B-151 to B-154 as proposals, one risk, one line in the status log.

### Self-verification
- Input items covered: the eight points of the task, `05-security-report.md` sections 1 to 7.
- Not run: section 10 of the report (real statements, a whole running server for SEC-2, a load test with many uploads, the repeated checks of B-136, a real server, mailbox and phone, attacks in a browser).

### Instructions for developer
1. Read: `05-security-report.md` section 2, `02-design.md` 5.4, 14 (remembered payers) and 16 to 18. **The steps, the texts and the repair proposal of SEC-1 to SEC-3 are with the coordinator, not in this repository. Ask for them before you start.**
2. Do: SEC-1, with tests from the upload to the books. The repair changes the rule of design 5.4 and Q16: write it as a deviation for the architect to confirm.
3. SEC-2 and SEC-3 are small and lie in the reader. Do them in the same round if the coordinator agrees; otherwise they stay B-151 and B-152.
4. Reuse: `LineMatcher.isSure`, `RememberedPayers`, `MatchFacts`, the keyed hash of the payer key, `StatementWorld` in the tests.
5. Watch out for: the change may only take sureness away, never add it (`OnlySaferTest`). Each commit here is public: no steps in messages, notes or test names before the repair is in the same push.

### Open questions / blockers
- Does the coordinator want SEC-2 and SEC-3 in this round? → for the coordinator. It does not stop SEC-1.
- Which texts a real bank passes on (T-19, Q12) → for the product owner. If such a text never arrives, SEC-1 would be Medium.

## ▶ START NEXT AGENT
| | |
|---|---|
| **Next agent** | `developer` |
| **Feature** | F-012.1 Bank statement upload and payment matching, folder `docs/features/F-012.1-bank-statement-payments/` |
| **Branch** | `feature/F-012.1-bank-statement-payments` (base `housing_society_1`) |
| **Ready to start?** | ✅ Yes: `05-security-report.md` is done, status "Rework – developer". The coordinator gives the details of SEC-1 with the start |
| **Command** | `/next-step F-012.1` |
| **Waiting on the product owner** | Nothing for this step. Still open: two anonymous statements (T-19) |

**Copy-paste prompt:**
> Use the **developer** agent for **F-012.1 Bank statement upload and payment matching** (`docs/features/F-012.1-bank-statement-payments/`).
> 1. Read first: `CLAUDE.md` → `05-security-report.md` → `02-design.md` 5.4, 14, 16 to 18 → the latest note in `HANDOFF.md` (security-tester → developer, 2027-01-02 15:00).
> 2. Work on branch `feature/F-012.1-bank-statement-payments`. Never commit to `housing_society_1`.
> 3. Check before starting: the plan status is "Rework – developer" and you have the details of SEC-1 from the coordinator. If not, stop and report BLOCKED.
> 4. Your task: repair SEC-1 → code, tests, a new section in `03-dev-notes.md`, committed and pushed on the feature branch.
> 5. Focus on: SEC-1; SEC-2 and SEC-3 only if the coordinator says so. Reuse: `LineMatcher.isSure`, `RememberedPayers`, `StatementWorld`. Watch out: only take sureness away; no steps of an open weakness in the public repository.
> 6. Finish with `plan-check`, `handoff` and your own ▶ START NEXT AGENT block (architect to confirm the rule, then tester, then security-tester for SEC-1 again).

## 2027-01-02 16:00 — architect → developer
**Feature:** F-012.1 Bank statement upload and payment matching  **Stage result:** DONE (the repair of the security findings is decided; nothing is built)
**Plan status set to:** Rework – developer (unchanged)
**Branch:** `feature/F-012.1-bank-statement-payments`  **Last commit:** the commit `F-012.1: design — ...` that holds this note  **Pushed:** yes

### What I did
- `02-design.md` **section 19**: SEC-1 decided (A-22), SEC-2 (A-23), SEC-3 and SEC-5 (A-24); tasks T-36 to T-43; questions Q48 to Q50; limits L-11 to L-14; risks R-34 to R-36.
- `01-requirements.md` section 13.5: notes N-38 to N-41. **AC-8.2 is taken back:** a remembered payer is a hint, not a sure sign.
- `docs/decisions/ADR-020-bank-statements.md`: third remark. `docs/architecture/ARCHITECTURE.md`: one sentence in the row "Bank statements". `docs/PROJECT_PLAN.md`: B-151, B-152 and the SEC-5 half of B-153 placed in this round, B-155 proposed, one line in the status log.
- No code, no test, no fixture and no migration changed. The GitHub run of this commit checks the same product as `05edd220`.

### The decision in short
- **SEC-1:** a remembered payer never makes a line "Matched". HSP works out its answer as before; an answer "Matched" with `REMEMBERED_UPI` among its reasons stays only when the same line is "Matched" without any remembered payer. Otherwise "Check", with the flat of the payer suggested (19.2, P-1 to P-5). Learning, forgetting and the list do not change. No migration.
- **Cost, counted with the matcher of the product:** 48 of the 310 lines that HSP matches today in the three sets ask afterwards (30 in `match-cases.json`, 1 and 17 in the lines of the tester). No line changes its flat, none becomes surer, no other answer changes.
- **SEC-2, SEC-3, SEC-5:** one `ReadBudget` (characters of all cells, and the time) in the three readers; headings in passes that cannot go back and cleaned as other cells; at most 20 sheets, each a part of its own; the lines of one reference put in order once. SEC-4 stays in the backlog (B-153).

### Self-verification
- The five points of the task: the rule at both ends (19.1, 19.2), migration (none, 19.2 and 19.4), SEC-2, SEC-3 and SEC-5 (19.5, 19.6), the tests with answers fixed before the code (19.3, 19.8), defaults Q48 to Q50 and notes N-38 to N-41 (19.9, requirements 13.5).
- Every finding maps to a task: SEC-1 → T-36 to T-39; SEC-2 → T-40; SEC-3 → T-41, T-42; SEC-5 → T-41; SEC-4 → backlog B-153, on purpose.
- AC mapping (12.2 of the design): one row changes, AC-8.2 (read as N-38; T-36 to T-38). AC-2.6 is also served by T-40 and T-41. The other 75 rows are unchanged.
- Run: the matcher at `05edd220`, unchanged, over the 930 lines and seven own lines, with and without remembered UPI IDs (a throw-away program outside the repository). **Not run:** the rule itself (it is not built; the new answers are read from the two runs), anything of SEC-2 and SEC-3 (laptop on battery), a real statement.

### Instructions for developer
1. Read: `05-security-report.md`, `02-design.md` section 19, this note. **Get the steps, texts and files of SEC-1 to SEC-3 from the coordinator before you start;** they are not in this repository.
2. Do T-36 to T-43 in this order. Tests first and red, then the change. **The tests and the change of one weakness go out in one push.**
3. Reuse: `LineMatcher.proposed` and `surePayer` (the rule is a condition around the existing answer), `weakSigns` and `best` for P-2, `LineMatcherSetTest.society` and `OnlySaferTest` for the property, `StatementWorld` for T-38, `Grid.put` and `GridLimits` as the place where cells are already checked, `TextRules` for the headings, `StartupSettingsGuard` for the two new figures.
4. Traps:
   - `SureSigns` does not change. No new rule about wings, labels or forms of a text.
   - Never surer than today: a remembered payer whose flat differs from the label still makes the line ask (cases 711 and 713).
   - `Sign.REMEMBERED_UPI` keeps its place in the order of suggestions; only P-2 puts a flat with `NAME` in front.
   - The list "Remembered payers" keeps its field `sure`; only its meaning and its texts change. No address, field or list value changes, so `pnpm api:sync` should show a changed description only.
   - Never change an `answer` of the tester's files; mark with `defect` as 19.8 says, and take `defect` away from 198 to 206.
   - `MatchSetCoverageTest` counts kinds (`SAME_WING_SURE` 13, `SAME_WING_ANY_SIGN_SURE` 2): the kinds of the 30 cases stay as they are.
   - The figures of 19.5 and 19.6 are not raised to make a file fit. If the largest allowed made-up file does not fit into the heap of the server definition, stop and come back.
   - No measured time, no local path and no real bank data in the repository.
5. A case of the 930 whose state changes and that 19.3 does not name, or one that P-2 cannot give the answer of 19.3, goes back to the architect.

### Open questions / blockers
- Q48 to Q50: defaults applied, for the product owner to review; none blocks. Q48 is the one that changes what the feature gives.
- How many lines of a real society ask only because a remembered payer is a hint: not known before T-19 (two anonymous statements, still open).
- B-155 (a remembered payer that may tick again) is a proposal for the Manager.

## ▶ START NEXT AGENT
| | |
|---|---|
| **Next agent** | `developer` (T-36 to T-43), then `tester`, then `security-tester` |
| **Feature** | F-012.1 Bank statement upload and payment matching, folder `docs/features/F-012.1-bank-statement-payments/` |
| **Branch** | `feature/F-012.1-bank-statement-payments` (base `housing_society_1`) |
| **Ready to start?** | ✅ Yes: section 19 of `02-design.md` is done, status "Rework – developer". The coordinator gives the details of SEC-1 to SEC-3 with the start |
| **Command** | `/next-step F-012.1` |
| **Waiting on the product owner** | Nothing for this step. To review: Q48 to Q50. Still open: two anonymous statements (T-19) |

**Copy-paste prompt:**
> Use the **developer** agent for **F-012.1 Bank statement upload and payment matching**, tasks T-36 to T-43 (`docs/features/F-012.1-bank-statement-payments/`).
> 1. Read first: `CLAUDE.md` → `05-security-report.md` → `02-design.md`, **section 19** → the latest note in `HANDOFF.md` (architect → developer, 2027-01-02 16:00). The steps, texts and files of SEC-1 to SEC-3 come from the coordinator with this start.
> 2. Work on branch `feature/F-012.1-bank-statement-payments`. Never commit to `housing_society_1`.
> 3. Check before starting: section 19 exists, the last GitHub run of the branch is green, the working tree is clean, the status is "Rework – developer", and you have the details from the coordinator. If not, stop and report BLOCKED.
> 4. Your task: T-36 (tests only: the 30 answers and the cases 708 to 713 of 19.3, the marks in the tester's lines, the property in `OnlySaferTest`), T-37 (P-1 and P-2 in `LineMatcher`), T-38 (from the upload to the books), T-39 (texts), T-40 (`ReadBudget`, the measurement, the README), T-41 (headings, sheets, time, SEC-5), T-42 (lines with one reference), T-43 (notes, registry). Tests first and red, then the change.
> 5. Watch out: one push for the tests and the change of a weakness, and no step of an open weakness in a message, a test name or a note before it. Only take sureness away. `SureSigns` does not change. No migration. Never change an `answer` of the tester. Do not raise a figure to make a file fit.
> 6. Finish with `plan-check`, `handoff` (→ tester, then security-tester) and your own ▶ START NEXT AGENT block.
