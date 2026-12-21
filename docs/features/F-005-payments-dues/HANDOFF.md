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

---

## 2026-12-20 — architect → developer
**Feature:** F-005 Payments & dues  **Stage result:** DONE
**Plan status set to:** Design done
**Branch:** `feature/F-005-payments-dues`  **Pushed:** yes

### What I did
- `02-design.md` with separate instructions: section 9 developer, 10 tester, 11 security tester, 12 Manager checklist. Section 14 maps all 109 ACs to task, place and test.
- `design-sql/V16__payments.sql` and `V17__late_fee.sql`, ready to copy.
- ADR-014 (PDF: Apache PDFBox and the font Mukta), ADR-015 (dues ledger); ADR-007 and ADR-013 amended; `ARCHITECTURE.md` updated.

### Self-verification
- 109 of 109 ACs in the table; the list was compared with `01-requirements.md` by a script.
- D-1 to D-7 and the seven traps of section 13 are answered (sections 0 and 9.3).
- Tried: both migrations on PostgreSQL 16 with an old bill, wrong rows, and `hsp_app`; the allocation and late-fee rules in a small program (every row of 4.1 and AC-11.2 to 11.5 to the paisa); the PDF library with Devanagari, ₹ and markup text. The test database and the programs are removed.
- ⚠️ Not tried: the speed of a run with late fees (AC-11.13), the phone's share sheet (DC-9). No test suite was run in this stage.

### Instructions for developer
1. Read `02-design.md` section 9 first.
2. Build T-1 to T-20 in order, one commit per task, push after each slice. **Not Dev done until the web and mobile screens exist.** If you stop early: status stays Design done, name the next task here.
3. Reuse: section 1 of the design.
4. Watch out: the 18 traps of 9.3, first of all: opening dues are not a bill; a waiver never changes the bill; the late fee is cumulative; flush order without mapped relations.

### Open questions / blockers
- None for the product owner. R-1 to R-7 (section 13.1) are for the Manager at the review and do not block the work.

## ▶ START NEXT AGENT
| | |
|---|---|
| **Next agent** | `developer` |
| **Feature** | F-005 Payments & dues, folder `docs/features/F-005-payments-dues/` |
| **Branch** | `feature/F-005-payments-dues` |
| **Ready to start?** | ✅ Yes: `02-design.md`, `design-sql/V16__payments.sql`, `design-sql/V17__late_fee.sql`, ADR-014, ADR-015 exist; status Design done |
| **Command** | `/next-step F-005` |
| **Waiting on you** | Nothing |

After that, run: `/next-step F-005` (→ tester), only when the status is Dev done.

**Copy-paste prompt:**
> Use the **developer** agent for **F-005 Payments & dues** (`docs/features/F-005-payments-dues/`).
> 1. Read first: `CLAUDE.md` → `02-design.md` section 9, then sections 0 to 8 and 14 → `01-requirements.md` (sections 3, 4.1, 4.2, 5) → ADR-014, ADR-015 and the 2026-12-20 amendments of ADR-007 and ADR-013 → `docs/FEATURE_REGISTRY.md` → the latest note in `HANDOFF.md`.
> 2. Work on branch `feature/F-005-payments-dues`. Never commit to `housing_society_1`.
> 3. Check before starting: `02-design.md` and both files in `design-sql/` exist, status is Design done, the working tree is clean. If not, stop and report BLOCKED.
> 4. Your task: build T-1 to T-20 in this order, one commit per task, push after each slice → deliver code, tests, web and mobile screens and `03-dev-notes.md` with one row for each of the 109 ACs.
> 5. Focus on: the traps of 9.3 and the sub-case tests of 9.5. Reuse: `ChargeService.issue`, `BillingLock`, `BillCancellationPolicy`, `FlatBillingFacts`, `ListPage`/`ListScreen`. Watch out: the stage is not Dev done until the web and mobile screens exist; opening dues are not a bill; a waiver never changes the bill; the late fee is cumulative.
> 6. Finish with `plan-check`, `handoff` and your own ▶ START NEXT AGENT block.

---
## developer, 2026-12-20: slice 0 and slice A built (T-1 to T-8); STOPPED at a slice boundary
**Status stays `Design done`.** Branch `feature/F-005-payments-dues`, all work committed and pushed (last commit c3e82d4 plus the notes commit).

### Done
T-1 to T-8: test hygiene, document corrections, V16 and the ledger, dues from bills and cancel policy, payments API (E1 to E6), bills with payment status (E7), web A (S-28 to S-31, reverse, bill list and bill status, tabs), mobile A (same without reverse, `BillingNav`). Details, files, results and the 109-row AC table (7 ✅, 38 ⚠️, 64 ❌) are in `03-dev-notes.md`.

### Not built (must be done before Dev done)
T-9 opening balances (E8), T-10 dues list (E9), T-11 late-fee settings and engine (copy `design-sql/V17__late_fee.sql`, E10, E12), T-12 waiver (E11) and hints, T-13 web B, T-14 mobile B, T-15 PDF component (PDFBox, Mukta font, 2 ArchUnit rules), T-16 `BillingVisibility`, my-dues, my-payments, T-17 PDFs (E13 to E15, E18), T-18 web C, T-19 mobile C, T-20 end (merge `origin/housing_society_1`, Playwright specs, seed/reset SQL, screenshots, registry, README, final notes).

### Open items and risks for whoever continues
- Full backend verify (one run): 391 unit tests ok; failsafe 682 tests, 1 failure `FlatImportTimingIT` (60,565 ms vs 60,000 ms limit), passes alone (timing test near its limit). Web full vitest had 3 timing failures in the first run and 0 in the second. Neither is proven related to F-005; rerun both.
- A resident's bill `settlement` shows one sum of all live money until T-16 applies the owner-from-date rule: do not give slice A to residents before T-16.
- Not run yet: web production build, `expo export`, Playwright, CI.
- Changes to F-004 tests are listed in `03-dev-notes.md` section 6.

## ▶ START NEXT AGENT
| | |
|---|---|
| **Next agent** | `developer` (continue at T-9) |
| **Feature** | F-005 Payments & dues, folder `docs/features/F-005-payments-dues/` |
| **Branch** | `feature/F-005-payments-dues` |
| **Ready to start?** | ✅ Yes: slice A is committed and pushed; the design and `design-sql/V17__late_fee.sql` exist; status stays Design done |
| **Command** | `/next-step F-005` (developer, resume) |
| **Waiting on you** | Nothing. Decide whether to run the tester on slice A now (not recommended: the stage is not Dev done) |

**Copy-paste prompt:**
> Use the **developer** agent for **F-005 Payments & dues** (`docs/features/F-005-payments-dues/`). Resume at **T-9**: T-1 to T-8 are done (see `03-dev-notes.md` and the last note in `HANDOFF.md`). Build T-9 to T-20 in order, one commit per task, push after slices B and C. Read `02-design.md` sections 9, 3 to 8, 14 and ADR-014/015 first. Work on `feature/F-005-payments-dues`; never commit to `housing_society_1`. Keep status Design done until web and mobile screens of all slices exist; update the 109-row table in `03-dev-notes.md`; finish with plan-check, handoff and a START NEXT AGENT block (next: tester).

---
## developer, 2026-12-20: Dev done (T-1 to T-20)
**Status: `Dev done`.** Branch `feature/F-005-payments-dues`, all committed and pushed. Full evidence in `03-dev-notes.md` (109 of 109 ACs with a test or file as evidence, 109 rows in section 9).

### Results
- Backend `verify` three times: BUILD SUCCESS, surefire 422, failsafe 745 (1 old skip), 0 failed. Timing tests inside limits (`BillingTimingIT` with late fees, `DuesTimingIT`, `FlatImportTimingIT` 32 s in the full run).
- Root: format, lint, typecheck clean; `pnpm test` shared 433, mobile 168, web 249, 0 failed. Web build and `expo export` work.
- Playwright 82 of 82 twice, each on a new database, backend as `hsp_app`. CI green on the last code commit.
- `FlatImportTimingIT` single failure earlier (60.5 s): the same test takes 56 to 70 s alone on `housing_society_1` itself, so it is machine load, not F-005. Limit not raised.

### How to run (details in `03-dev-notes.md` section 4)
`cd backend; ./mvnw.cmd -B verify`; from the root `pnpm test` (sequential); browser tests per `web/README.md` on a NEW database as `hsp_app`. Test people: Asha `9000000101` admin, Bela `9000000702` owner, Vikram `9000000703` tenant, Meera `9000000704` family, Nina `9000000705` new owner (seed `web/e2e/seed-payments.sql`).

### Least sure about (look here first)
1. Owner "since" rules (`BillingVisibility`): the three reasons for an old bill, the tenant rule, owner wins over tenant. Try odd combinations (co-owner added later, former owner, a person who owns one flat and rents another).
2. Late-fee rounding and cumulative runs after a reversal; the rule changing between runs.
3. PDF with Hindi or Marathi names: extracted text is unreliable, so look at the rendered page; the "CANCELLED" stamp is a drawing.
4. The share sheet on a phone (DC-9) is not run; the mobile tests mock `saveOrShareFile`.
5. Opening-balance `version` is a token (deviation 1 in the notes); stale-version tests are in `OpeningBalancesIT`.

### Deviations and changes to older tests
Listed with reasons in `03-dev-notes.md` sections 6 and 7 (including the narrowed mobile guard `noOtherStorage.test.ts` and the 5,000 ms async test timeout).

## ▶ START NEXT AGENT
| | |
|---|---|
| **Next agent** | `tester` |
| **Feature** | F-005 Payments & dues, folder `docs/features/F-005-payments-dues/` |
| **Branch** | `feature/F-005-payments-dues` |
| **Ready to start?** | ✅ Yes: `03-dev-notes.md` exists with 109 rows, status Dev done, CI green |
| **Command** | `/next-step F-005` (tester) |
| **Waiting on you** | Nothing |

**Copy-paste prompt:**
> Use the **tester** agent for **F-005 Payments & dues** (`docs/features/F-005-payments-dues/`). Read `CLAUDE.md`, `02-design.md` section 10 (your instructions) and table 14, `03-dev-notes.md` and the last note in `HANDOFF.md`. Work on `feature/F-005-payments-dues`. Run everything in 10.1 (backend verify twice, root checks, Playwright twice on new databases as `hsp_app`), do the manual checks of 10.2 to 10.5 with your own numbers, and write `04-test-report.md` with one row for each of the 109 ACs. Start with the areas the developer is least sure about (owner-since rules, late-fee rounding, Hindi/Marathi PDF look). DC-9 stays "not run". Finish with plan-check, handoff and your own START NEXT AGENT block.

---
## developer, 2026-12-20: fix after the product owner's decision on the late fee while Off (Q8, option A)
**Status stays `Dev done`.** Rule: the Off setting stops the rule only for bills made afterwards; every live bill that already carries a rule keeps being charged by its own rule in every run, also while Off. This replaces my earlier deviation 2 ("not charged while Off"), which is removed from `03-dev-notes.md`.

### Changed
- `BillingPlanner`: always works out the late fee of earlier bills (still three queries); `ruleOf` only decides the rule copied onto the new bill. Bill PDF: a bill without a rule but with a late-fee line says the fee is for earlier bills.
- `LateFeeRunIT.eachBillKeepsTheRuleInForceWhenItWasMade` corrected (January line 18.92 and no rule; February 58.04 - 18.92 = 39.12 by December's 12 %, nothing for January, new 10 % rule) and 4 tests added: preview equals run while Off, automatic run while Off, fixed amount charged once while Off, waiver while Off.
- Off hint in en, hi, mr (`billing.settings.lateFee.offHint`) and the web test; `01-requirements.md` Q8 and AC-10.5 carry the clarification.

### Results
Backend verify BUILD SUCCESS (422 + 749, 0 failed); root tests 433 + 168 + 249; lint, typecheck, format clean; Playwright payments, my-dues, loaded-texts 9 of 9 on a new database as `hsp_app`.

### For the tester
Check by hand: Off on 20-Dec, run 01-Jan gives 18.92 on a bill without a rule; 01-Feb gives 39.12; then waive the January fee and see the next run charge only the later days (a waived amount counts as charged, so a waiver does not stop days after it: if the product owner wants the waiver to stop December's fee for good, that is a separate decision). The select label "Off: no late fee" was left as it is (it names the setting for new bills).

## ▶ START NEXT AGENT
| | |
|---|---|
| **Next agent** | `tester` |
| **Feature** | F-005 Payments & dues, folder `docs/features/F-005-payments-dues/` |
| **Branch** | `feature/F-005-payments-dues` |
| **Ready to start?** | ✅ Yes, once CI of the last commit is green |
| **Command** | `/next-step F-005` (tester) |
| **Waiting on you** | Nothing |

**Copy-paste prompt:**
> Use the **tester** agent for **F-005 Payments & dues** (`docs/features/F-005-payments-dues/`). Read `CLAUDE.md`, `02-design.md` section 10 and table 14, `03-dev-notes.md` and the two last notes in `HANDOFF.md`. Work on `feature/F-005-payments-dues`. Run everything in 10.1 and 10.2 to 10.5, including the late fee while the setting is Off (Q8 option A, AC-10.5), and write `04-test-report.md` with one row for each of the 109 ACs. DC-9 stays "not run". Finish with plan-check, handoff and your own START NEXT AGENT block.

---
## 2026-12-20 22:50 — tester → security-tester
**Feature:** F-005 Payments & dues  **Stage result:** DONE WITH ISSUES (PASS WITH MINOR ISSUES: 0 Critical, 0 Major, 6 Minor)
**Plan status set to:** Testing done
**Branch:** `feature/F-005-payments-dues`  **Last commit:** see `git log -1` (commit `F-005: test — ...`)  **Pushed:** yes

### What I did
- Read `01-requirements.md` as the reference; compared what the named tests assert with each AC text; wrote `04-test-report.md` with one row for each of the 109 ACs: **104 ✅, 5 ⚠️ (AC-3.1, 6.1, 7.1, 9.1, 9.4), 0 ❌**. DC-9 not run.
- Backend `verify` twice (422 + 749, then 435 + 762 with my tests): BUILD SUCCESS, 0 failed; `FlatImportTimingIT` 48.5 s and 49.4 s inside verify (limit 60 s, not raised). Root format, lint, typecheck, `pnpm test` (433 + 168 + 249), web build, mobile export all green. Playwright on new databases as `hsp_app`: 82 of 82 developer specs three times (last run 87 of 87 with my spec).
- Late fee while Off (Q8 option A, AC-10.5): with my own numbers, Off on 20-Dec, run 01-Jan gives 18.92 on a bill with no rule, 01-Feb gives 39.12, 01-Mar gives 35.32; waiver while Off, grace days, fixed fee, backdated payment, reversal after the run, rule 12 % -> Off -> 10 %: all as approved (`QaLateFeeIT`).
- Added 20 tests (`QaLateFeeIT`, `QaLedgerIT`, `QaRandomIT`, `QaEdgeIT`, helpers `Br5Check`, `PdfPng`, `web/e2e/tester-f005.spec.ts`): BR-5 from the documents for 5 flats and over 400 random steps with bill cancellations (the developer's random test has none), the missing concurrency pair (payment + changed opening balance), owner-since odd combinations, IST day boundary, gapless numbers, paging, dues sort keys, A4 size.
- Rendered the receipt, the cancelled receipt and a bill with a late fee to PNG and looked at them: Devanagari names, banks, remarks and every ₹ are correct; free text is shown as typed; CANCELLED stamp present. Screenshots of S-24, S-25, S-26, S-28, S-29 (also Hindi) in `screenshots-qa/`.

### Self-verification
- 109 of 109 ACs have a row; 5 ⚠️ are BUG-1, 3, 4, 5, 6 (screens that omit parts of an AC). No code of mine in `src/main`.
- BUG-2: an amount `1e2` is accepted (Minor).

### Instructions for security-tester
1. Read: `CLAUDE.md`, `02-design.md` section 11, `04-test-report.md` (sections 2, 3, 5), this note.
2. Do: access matrix of all endpoints and six roles, database as `hsp_app`, money tampering (also BUG-2: `1e2`, and what other number formats the amount takes), free text and PDF, logs and audit, `osv-scanner` on PDFBox, `expo-file-system`, `expo-sharing`; write `05-security-report.md`.
3. Reuse: `QaLedgerIT` (owner-since combinations), `Br5Check`, `PdfPng` (render a PDF page), `BillingPermissionMatrixIT`.
4. Watch out for: `BillingVisibility` when one person is Owner and Tenant of the same flat (union of both links for bills and payments, design 7.2); the 52-bit opening-balance version token; the PDF stamp is a drawing.

### Open questions / blockers
- BUG-1, 3, 4, 5, 6 (Minor): fix before the Manager's sign-off or backlog? → for the Manager / product owner. Repro tests: `web/e2e/tester-f005.spec.ts` (`test.fail` marks, remove with each fix) and `QaEdgeIT.scientificNotationIsRefused` (`@Disabled`, enable with the BUG-2 fix).
- DC-9 (real phones) stays not run (B-007).

## ▶ START NEXT AGENT
| | |
|---|---|
| **Next agent** | `security-tester` |
| **Feature** | F-005 Payments & dues, folder `docs/features/F-005-payments-dues/` |
| **Branch** | `feature/F-005-payments-dues` (base `housing_society_1`) |
| **Ready to start?** | ✅ Yes: `04-test-report.md` exists, verdict PASS WITH MINOR ISSUES, status Testing done |
| **Command** | `/next-step F-005` (security-tester) |
| **Waiting on you** | Nothing blocking. Decide later whether BUG-1, 3, 4, 5, 6 are fixed before the Manager's sign-off |

**Copy-paste prompt:**
> Use the **security-tester** agent for **F-005 Payments & dues** (`docs/features/F-005-payments-dues/`). Read `CLAUDE.md`, `02-design.md` section 11, `04-test-report.md` and the last note in `HANDOFF.md` (tester → security-tester, 2026-12-20). Work on `feature/F-005-payments-dues`. Run the access matrix, the database checks as `hsp_app`, money tampering, free text and PDF, logs and audit; run `osv-scanner` on PDFBox, `expo-file-system` and `expo-sharing`; write `05-security-report.md`. Finish with plan-check, handoff and your own START NEXT AGENT block.

---
## developer -> tester (rework, 2026-12-21)
Status: Dev done (rework). The six Minor defects BUG-1 to BUG-6 of 04-test-report.md are fixed, one commit each, plus six further AC gaps found in a word-by-word screen audit (AC-7.2 Overdue filter incl. API, AC-3.3 Download receipt on the result, AC-9.3 flats count, AC-8.1 wing filter, AC-6.1 phone date filters, AC-6.4 phone bill account link). Details and one test per bug: 03-dev-notes.md section 5a; rows 3.1, 3.3, 3.4, 6.1, 6.4, 7.1, 7.2, 8.1, 9.1, 9.3, 9.4 updated.
Results: backend verify 422 + 771 (1 old skip), shared 436, mobile 179, web 258, Playwright full suite 90 of 90 on a new database, lint/typecheck/format/web build/expo export clean.
For the re-check: the five test.fail marks and the @Disabled of QaEdgeIT.scientificNotationIsRefused are gone; BUG-2 now applies to every BigDecimal in any request body (F-004 inputs too). Least sure about: the 390 px dues card on Record payment scrolls sideways inside its table (page does not), and the unclear items in 5a (Overdue instead of vs plus status; no sort controls on phone lists; "in full / in part" wording).

▶ START NEXT AGENT
Next agent: tester (short re-check of BUG-1 to BUG-6 and the six gaps; then security tester)
Ready: ✅
Command: git switch feature/F-005-payments-dues, then run the tester agent
Prompt: Re-check F-005 after the rework (03-dev-notes.md 5a): BUG-1 to BUG-6 and the audit gaps, update 04-test-report.md.
Read first: 03-dev-notes.md section 5a, 04-test-report.md.
Waiting on product owner: the three unclear items in 03-dev-notes.md 5a.

---
## developer -> tester (rework part 2, 2026-12-21)
Status: Dev done (rework). The three "unclear" points of the first rework were settled by the Manager from the approved text and are built: AC-7.1 status and Overdue together (helper billPaymentLabel), AC-3.2 "(in full)" / "(₹x left)" in the payment preview, AC-9.1 sort buttons on the phone dues list. Deviation for the Manager (section 7, no. 11 of 03-dev-notes.md): the Overdue filter is `overdue=true`, not `paymentStatus=OVERDUE` as in design E7; OpenAPI in sync. Rows 3.2, 7.1, 9.1 and section 5a and 6 updated.
Results: pnpm test shared 438, mobile 182, web 259; lint, typecheck, format:check, web build, expo export clean; Playwright billing, payments, my-dues, loaded-texts, tester-f005 on a new database as hsp_app: 20 of 20. No backend change in this part (backend verify of the first rework: 422 + 771).
Note: the saved result and the receipt show the allocations without "(in full)": the API sends outstandingAfter only in the preview.

▶ START NEXT AGENT
Next agent: tester (short re-check, then security tester)
Ready: ✅
Command: git switch feature/F-005-payments-dues, then run the tester agent
Prompt: Re-check F-005 after the rework (03-dev-notes.md 5a), update 04-test-report.md.
Read first: 03-dev-notes.md sections 5a, 6, 7 (no. 11); HANDOFF.md last two notes.
Waiting on product owner: nothing; the Manager rules on deviation no. 11.

---
## tester -> security-tester (round 2, 2026-12-21)
Status: Testing done (round 2). Verdict PASS WITH MINOR ISSUES: 0 Critical, 0 Major. BUG-1 to BUG-6 re-tested with their original steps and **closed**. Two new Minor defects open: BUG-7 (waiver text "Late fee waived: ₹x" lacks the "−" of AC-12.1, `billing.bill.waived` in en/hi/mr) and BUG-8 (at 390 px the dues table on the Record payment form is cut off, "Still to pay" only by scrolling inside the card). 109 AC rows: 108 ✅, 1 ⚠️ (AC-12.1), 0 ❌. DC-9 not run.
What I did: read the changed screens (web and phone) word by word against the AC text; checked the nine further changes (Overdue filter, Download receipt on the result, flats count, wing filter, phone date filters, phone account link, status with Overdue, "(in full)"/"(₹x left)", phone dues sort); BUG-2 regression over payments, charge-head rates, opening balances, late-fee settings (new `QaDecimalInputsIT`, 2 tests); UTC to IST test changes (same rules asserted, no product code uses the UTC day); no test weakened (diff since 7cdf8f9 compared with dev notes section 6).
Results: backend verify 422 + 771 (1 old skip), BUILD SUCCESS, 0 CannotCreateTransactionException; FlatImportTimingIT 29.7 s (limit 60 s), BillingTimingIT 27.1 s, DuesTimingIT 6.6 s; format, lint, typecheck clean; pnpm test shared 438, mobile 182, web 259; web build and mobile export OK; Playwright 90 of 90 twice on new databases (hsp_f005_qa5, qa6) as hsp_app.
For the Manager: deviation no. 11 of the dev notes: the Overdue filter of the bills list is the parameter `overdue=true` (design E7 said `paymentStatus=OVERDUE`); I agree (Overdue is an addition to the status, AC-7.1), design text and contract should say so.
For the security tester: new query parameter `overdue` on `GET /api/v1/bills` (Boolean, same permissions as the list); one new JSON reader for every BigDecimal in a request body (`MoneyJacksonConfig`) and a new branch in `GlobalExceptionHandler.handleHttpMessageNotReadable` (answers 400 on the field; check that no input or internal text is echoed). Files of mine: `backend/src/test/java/com/hsp/billing/QaDecimalInputsIT.java`, `04-test-report.md` section 6, `screenshots-qa/` (S-28 retaken).

▶ START NEXT AGENT
Next agent: security-tester
Feature: F-005 Payments & dues (docs/features/F-005-payments-dues/)
Branch: feature/F-005-payments-dues
Ready: ✅ (04-test-report.md round 2 exists; status Testing done)
Command: git switch feature/F-005-payments-dues, then run the security-tester agent
Waiting on you: nothing blocking; decide whether BUG-7 and BUG-8 (Minor) are fixed before sign-off or go to the backlog
Prompt: Use the security-tester agent for F-005 Payments & dues (docs/features/F-005-payments-dues/). Read CLAUDE.md, 02-design.md section 11, 04-test-report.md (round 2, section 6) and the last note in HANDOFF.md. Work on feature/F-005-payments-dues. Run the access matrix (incl. the new overdue filter), database checks as hsp_app, money tampering (exponents refused in every decimal), free text and PDF, logs and audit; run osv-scanner on PDFBox, expo-file-system, expo-sharing; write 05-security-report.md. Finish with plan-check, handoff and your own START NEXT AGENT block.

---
## security-tester -> manager (round 1, 2026-12-21)
Status: Security done. Verdict **PASS WITH RISKS**: 0 Critical, 0 High, 1 Medium, 2 Low, 3 observations (`05-security-report.md`). Nothing blocks the sign-off (ADR-008).
What I did: probed the running code through the real API on PostgreSQL 16 as `hsp_app` (new `PaymentsSecurityTesterIT`, 19 tests, 17 run + 2 disabled repro of SEC-1; `BillingVisibilityBothLinksTest`, 2 tests; helper `PdfSafety`) and re-ran 21 affected classes: 192 tests, 0 failed, 2 skipped. The report says per check whether I ran it or only read it.
Findings: **SEC-1 (Medium)** a tenant sees opening dues, advance and an older bill (number, month, due date, amount) in the use of a payment received after his move-in, in `GET /my-payments/{id}` and in the receipt PDF (violates AC-15.2, design 7.2, Q13; the same tenant gets 404 on that bill and `null` advance in `/my-dues`). Fix: filter the rows by viewer in `PaymentViews.resident` and `DocumentService.receipt` (fold into one "other dues" row); then remove the `@Disabled` of the two tests. SEC-2 (Low): shared PDFs stay in the phone cache after sharing and logout. SEC-3 (Low): no DB trigger stops an UPDATE of a recorded payment by the app role (backlog).
Clean: access matrix of 17 F-005 actions x 6 roles, 401, invited, deactivated, other society; the new `overdue` filter; new owner, former owner and tenant through lists, ids and PDFs (except SEC-1); Idempotency-Key across person and society; 8 parallel reversals, waivers and same-key payments; exponents refused in 8 decimals with nothing echoed; hostile text and PDF (no link, action, picture, address); logs and audit rows; RLS on all 8 tables; PDFBox 3.0.8 (3 artifacts), expo-file-system 58.0.18, expo-sharing 58.0.24: no advisory (OSV by name and version, `pnpm audit --prod`; `osv-scanner` not installed, not installed by me).
For the Manager: decide whether SEC-1 is fixed with BUG-7 and BUG-8 (about half a day) or planned; AC-15.4 ("allocation as on the receipt") needs a wording for the tenant. Plan SEC-2 (Phase 1) and SEC-3 (with F-013).

▶ START NEXT AGENT
Next agent: manager
Feature: F-005 Payments & dues (docs/features/F-005-payments-dues/)
Branch: feature/F-005-payments-dues
Ready: ✅ (05-security-report.md exists; status Security done)
Command: git switch feature/F-005-payments-dues, then run the manager agent
Waiting on you: fix list decision (SEC-1, BUG-7, BUG-8) and the tenant payment-view wording
Prompt: Use the manager agent for F-005 Payments & dues (docs/features/F-005-payments-dues/). Read 05-security-report.md (SEC-1 Medium, SEC-2 and SEC-3 Low), 04-test-report.md round 2 and the last note in HANDOFF.md. Decide the fix list (SEC-1, BUG-7, BUG-8) and whether the developer runs again before sign-off; plan SEC-2 and SEC-3 in the backlog; write 06-manager-review.md.

---
## 2026-12-21 — manager → developer (final review round 1)
**Feature:** F-005 Payments & dues  **Stage result:** SENT BACK
**Plan status set to:** Rework – developer
**Branch:** `feature/F-005-payments-dues`  **Last commit:** `F-005: manager — round 1 review, sent back for SEC-1, BUG-7, BUG-8, backlog SEC-2 and SEC-3`  **Pushed:** yes

### What I did
- Wrote `06-manager-review.md` round 1: every stage (BA, architect, developer incl. rework parts 1 and 2, tester rounds 1 and 2, security) checked against its input. All followed their input; 109/109 ACs have a row in dev notes and test report; 0 Critical/Major defects, 0 Critical/High findings.
- Ran 4 feature IT classes myself (`PaymentsSecurityTesterIT`, `BillOverdueFilterIT`, `MyPaymentsIT`, `LateFeeWaiverIT`): 30 tests, 28 passed, 0 failed, 2 skipped (SEC-1 repro). CI 50674757042 green on `1afe64a`. V16/V17 equal `design-sql/`. `housing_society_1` unchanged (`d9aa737`).
- Found the root cause of SEC-1: design refinement R-5 (13.1) contradicts design 7.2 and AC-15.2. R-5 rejected and replaced by ruling 2.
- Ruling 1: deviation 11 (`overdue=true` instead of `paymentStatus=OVERDUE`, design E7) **accepted**, no alias.
- Ruling 2 (product owner decision 2026-12-21): AC-15.4 clarified in `01-requirements.md`: rows the viewer may not see (for a tenant: opening dues, advance, bills from before his link) fold into one row "Other dues of the flat" with no bill number, month or due date; rows add up to the payment; committee sees all.
- Plan: status Rework – developer; backlog B-041 (SEC-2, Phase 1, before the B-007 phone checks), B-042 (SEC-3, Phase 2 with F-013), B-043 (tester observations, Phase 1 screenshot checks); one risk; status log line.

### Self-verification
- Input items covered: 7 / 7 of the task (review, ruling on deviation 11, tenant wording for AC-15.4, fix list with estimates, SEC-2 and SEC-3 in the backlog, path, plan-check and handoff). Design checklist 12: items 1 to 10 checked (section 1 and 3 of the review); item 11 (DC-9 into B-007, reminders into the F-010 scope, B-038/B-039/B-040 closed) and item 12 (product-owner notes) are done at round 2, when F-005 is signed off.
- ⚠️ The full backend suite was not run by me (ADR-011: phase end).

### Instructions for developer
1. Read: `06-manager-review.md` (rulings 1 and 2, fix list section 5) → `01-requirements.md` AC-12.1, AC-15.2 to AC-15.4 → `02-design.md` 3.4, 7.2, 13.1 → `05-security-report.md` SEC-1 → `04-test-report.md` BUG-7, BUG-8.
2. Do: fix list items 1 to 5 in this order (SEC-1 about 0.5 day, BUG-7 0.1, BUG-8 0.15, documents 0.1; total about 0.85 day), one commit each, pushed.
3. Reuse: `BillingVisibility`, `FlatBillingFacts.billViewerLinks`, the existing `PaymentViews.rows`, `stackOnSmall` of the web lists.
4. Watch out for: the owner's and the committee's views must not change; a tenant's receipt PDF must not contain "opening", "advance" or the hidden bill number anywhere; add `OTHER` to the contract and run `pnpm api:sync`; never weaken or skip a test; report the CI run id of your last push.

### Open questions / blockers
- None. After the developer: tester short re-check (BUG-7, BUG-8, AC-15.2/15.4 for owner, owner since S and tenant), then security re-check of SEC-1 only, then Manager round 2.

## ▶ START NEXT AGENT
| | |
|---|---|
| **Next agent** | `developer` |
| **Feature** | F-005 Payments & dues, folder `docs/features/F-005-payments-dues/` |
| **Branch** | `feature/F-005-payments-dues` (base `housing_society_1`) |
| **Ready to start?** | ✅ Yes: `06-manager-review.md` round 1 with the fix list exists; status Rework – developer; the product owner's decisions are recorded (ruling 2, AC-15.4 clarification) |
| **Command** | `/next-step F-005` (developer) |
| **Waiting on you** | Nothing |

**Copy-paste prompt:**
> Use the **developer** agent for **F-005 Payments & dues** (`docs/features/F-005-payments-dues/`).
> 1. Read first: `CLAUDE.md` → `06-manager-review.md` (round 1: rulings 1 and 2, fix list section 5) → `01-requirements.md` AC-12.1 and AC-15.2 to AC-15.4 (with the 2026-12-21 clarification) → `02-design.md` sections 3.4 and 7.2 → `05-security-report.md` SEC-1 → `04-test-report.md` BUG-7 and BUG-8 → the latest note in `HANDOFF.md` (manager → developer, 2026-12-21).
> 2. Work on branch `feature/F-005-payments-dues` (`git switch feature/F-005-payments-dues`). Never commit to `housing_society_1`.
> 3. Check before starting: `06-manager-review.md` exists with verdict SENT BACK → developer, the F-005 status is Rework – developer, the working tree is clean. If any is false, stop and report BLOCKED.
> 4. Your task: fix SEC-1, BUG-7 and BUG-8 exactly as in the fix list (items 1 to 5), one commit each, pushed → deliver code, tests and `03-dev-notes.md` section 5b.
> 5. Focus on: SEC-1 first. In `PaymentViews.resident` and `DocumentService` fold the rows the viewer may not see into one `OTHER` row "Other dues of the flat" (ruling 2), keep the committee's receipt complete, add `OTHER` to the contract, then remove the two `@Disabled` lines in `PaymentsSecurityTesterIT` and add tests (a) to (e). BUG-7: `billing.bill.waived` = "Late fee waived −{{amount}}" in en, hi, mr. BUG-8: stack the dues card at 390 px with `stackOnSmall`. Reuse `BillingVisibility`, `FlatBillingFacts.billViewerLinks`, `stackOnSmall`. Watch out: an owner's view must not change; no "opening" or "advance" text anywhere in a tenant's receipt; do not weaken any test; report the CI run id of your last push.
> 6. Finish with `plan-check`, `handoff` (next: tester short re-check) and your own ▶ START NEXT AGENT block.

---
## 2026-12-21 — developer → tester (rework after Manager round 1: SEC-1, BUG-7, BUG-8)
**Feature:** F-005 Payments & dues  **Stage result:** Dev done (fix round)
**Plan status set to:** Rework – tester (short re-check)
**Branch:** `feature/F-005-payments-dues`  **Last commit:** `F-005: dev — section 5b of the dev notes, design notes of the Manager rulings, registry, rows 12.1, 15.2, 15.4`  **Pushed:** yes  **CI:** run 50715004949 green (backend, frontend, e2e). Run 50713007549 (commit of BUG-7) was red only on prettier of an intermediate commit, fixed in the next commit.

### What I did
- SEC-1 (`97cf3fc`, `770837e`): `PaymentViews.resident(payment, viewerLinks)` folds what the viewer may not see (OPENING and ADVANCE without a current Owner link on the flat; a BILL row that `BillingVisibility.canSeeBill` refuses) into one last row `OTHER` "Other dues of the flat". `DocumentService`: committee receipt keeps all rows, resident receipt folded. `OTHER` in OpenAPI, `schema.d.ts`, `dueLabel`, web and phone, en/hi/mr. The two `@Disabled` lines are gone; tests (a) to (e) added.
- BUG-7 (`1e2f073`): "Late fee waived −₹x" in en, hi, mr; web and phone tests assert the text.
- BUG-8 (`da67a47`): `OpenDuesList` on `DataTable` with `stackOnSmall` (only the Record payment form); Playwright check; S-29 and S-28 390 px screenshots retaken.
- Docs: `03-dev-notes.md` section 5b, rows 12.1, 15.2, 15.4, deviation 11 accepted; design notes under 3.4, 7.2, 13.1; registry.

### Self-verification
| ID | Status | Evidence |
|---|---|---|
| Fix 1 SEC-1 | ✅ | `PaymentsSecurityTesterIT` (2 enabled + 3 new); web/phone OTHER tests |
| Fix 2 BUG-7 | ✅ | web `BillLateFee.test`, phone `BillScreen.test` |
| Fix 3 BUG-8 | ✅ | Playwright "BUG-8" in `tester-f005.spec.ts`, S-29 390 png |
| Fix 4 documents | ✅ | `03-dev-notes.md` 5b, `02-design.md` notes, registry |
| Fix 5 runs | ✅ | full `verify` 424 + 795 green, `pnpm test` 438/183/260, Playwright 18/18, CI green |
Results: see `03-dev-notes.md` 5b. Checked with `plan-check`: only the fix list items were done; no scope added.

### Instructions for tester (short re-check)
1. Read `03-dev-notes.md` 5b, then AC-12.1, AC-15.2 to AC-15.4, AC-16.1, AC-3.1.
2. Re-test: BUG-7 (waiver text on web, phone code, hi, mr); BUG-8 at 390 px (Record payment form, S-29; account page S-28 unchanged); AC-15.2/15.4 for owner (unchanged rows), owner since S (no OTHER row for a live payment on or after S), tenant (one OTHER row, receipt PDF with no "opening", "advance" or older bill number), committee (every row, also in its PDF).
3. Test data: `PaymentsSecurityTesterIT.worldWithOpeningAndAdvance`; Playwright DB: new database, backend as `hsp_app` (`web/README.md`).
4. Least sure about: an owner of the flat who also has a tenant link on another flat; a payment whose bill was cancelled later (hidden as OTHER if the bill is not visible); the Hindi and Marathi wording of "Other dues of the flat" (B-024).

### Open questions / blockers
- None. After the tester: security re-check of SEC-1 only, then Manager round 2.

## ▶ START NEXT AGENT
| | |
|---|---|
| **Next agent** | `tester` (short re-check) |
| **Feature** | F-005 Payments & dues, folder `docs/features/F-005-payments-dues/` |
| **Branch** | `feature/F-005-payments-dues` |
| **Ready to start?** | ✅ Yes: code, tests and `03-dev-notes.md` 5b exist; CI run 50715004949 green |
| **Command** | `/next-step F-005` (tester) |
| **Waiting on you** | Nothing |

**Copy-paste prompt:**
> Use the **tester** agent for **F-005 Payments & dues** (`docs/features/F-005-payments-dues/`), short re-check after the fix round.
> 1. Read first: `CLAUDE.md` → `03-dev-notes.md` section 5b → `06-manager-review.md` (ruling 2, fix list) → `01-requirements.md` AC-12.1, AC-15.2 to AC-15.4 (with the 2026-12-21 clarification), AC-16.1, AC-3.1 → `04-test-report.md` BUG-7, BUG-8 → latest `HANDOFF.md` note (developer → tester).
> 2. Branch `feature/F-005-payments-dues`, working tree clean. One full run per round (project memory), plus the CI result.
> 3. Re-test BUG-7 (en, hi, mr), BUG-8 (Record payment form at 390 px; S-28 unchanged), AC-15.2 and AC-15.4 for an owner, an owner since S, a tenant (JSON and receipt PDF: one "Other dues of the flat" row, no opening, advance or older bill number) and the committee (every row, JSON and PDF). Add your own cases (owner of one flat and tenant of another, cancelled bill). Append a round 3 to `04-test-report.md` and close or reopen BUG-7 and BUG-8.
> 4. Finish with `plan-check`, `handoff` (next: security-tester, SEC-1 re-check only) and your own ▶ START NEXT AGENT block.

---
## 2026-12-21 — tester → security-tester (round 3, short re-check)
**Feature:** F-005 Payments & dues  **Stage result:** Testing done, verdict **PASS** (0 Critical, 0 Major, 0 Minor open, no new bug)
**Plan status set to:** Testing done
**Branch:** `feature/F-005-payments-dues`

### What I did
- BUG-7 and BUG-8 re-tested and **closed** (text in en, hi, mr; Record payment form at 390 px, S-29 and S-28 photographs, CI Playwright). AC-12.1 is now ✅ (109 of 109).
- SEC-1 seen from the tester's side: owner (all rows, unchanged), owner since S, tenant (one `OTHER` row = 6,000.00, no bill number, no opening, no advance in JSON or PDF), committee (all rows). Own cases pass: owner of one flat and tenant of another (both directions), a payment whose bill was cancelled after a reversal.
- `billNumberOnly` in `PaymentsSecurityTesterIT`: not a weakening (reasons in `04-test-report.md` 7.1).
- Added `PaymentsRound3TesterIT` (5 tests). Runs: `mvn verify` 424 + 800 green, `pnpm test` 438 / 183 / 260; CI runs 50715004949 and 50715989455 green. Playwright not re-run locally (CI covers it).

### Instructions for security-tester (SEC-1 re-check only)
1. Read `05-security-report.md` SEC-1, `06-manager-review.md` ruling 2, `03-dev-notes.md` 5b, `04-test-report.md` section 7.
2. Try to get opening dues, advance or an older bill number as a tenant, a former owner, a family member, a resident of another flat, with direct ids, JSON and PDF; check whether the folded `OTHER` amount lets a tenant derive the hidden figures (say so as residual risk).
3. SEC-2 (B-041) and SEC-3 (B-042) stay in the backlog. Update `05-security-report.md`, then hand to the manager (round 2).

### Open questions / blockers
None. DC-9 (real phones) still not run.

## ▶ START NEXT AGENT
| | |
|---|---|
| **Next agent** | `security-tester` (SEC-1 re-check only) |
| **Feature** | F-005 Payments & dues, folder `docs/features/F-005-payments-dues/` |
| **Branch** | `feature/F-005-payments-dues` |
| **Ready to start?** | ✅ Yes: `04-test-report.md` round 3 exists, verdict PASS, status Testing done |
| **Command** | `/next-step F-005` (security-tester) |
| **Waiting on you** | Nothing |

**Copy-paste prompt:**
> Use the **security-tester** agent for **F-005 Payments & dues** (`docs/features/F-005-payments-dues/`), SEC-1 re-check only.
> 1. Read first: `CLAUDE.md` → `05-security-report.md` (SEC-1) → `06-manager-review.md` (ruling 2) → `03-dev-notes.md` section 5b → `04-test-report.md` section 7 (round 3) → the latest `HANDOFF.md` note (tester → security-tester).
> 2. Branch `feature/F-005-payments-dues`, tree clean. Never commit to `housing_society_1`.
> 3. Re-test SEC-1 with your own attacks: a tenant, a former owner, a new owner "since S", a person who is owner of one flat and tenant of another (`PaymentsRound3TesterIT`), a family member, a resident of another flat, direct ids, JSON and receipt PDF; the `OTHER` row (amount, no bill number, month or date, sums to the payment); whether the folded amount lets a tenant work out the opening dues or advance (residual risk if so). Check the committee's receipt is still complete. SEC-2 and SEC-3 stay in the backlog.
> 4. Update `05-security-report.md` (round 2 section), commit, push, plan-check, handoff (next: manager round 2) and your own ▶ START NEXT AGENT block.

---
## 2026-12-21 — security-tester → manager (round 2, SEC-1 re-check only)
**Feature:** F-005 Payments & dues  **Stage result:** Security done, verdict **PASS** (SEC-1 closed; 0 Critical, 0 High, 0 Medium open)
**Plan status set to:** Security done
**Branch:** `feature/F-005-payments-dues`

### What I did
- Attacked the payment JSON, the receipt PDF and direct ids as a tenant (with parameters that try to widen the view), a former owner, a new owner (since after the payment, and since the payment day), a family member and residents of another flat: no opening dues, advance or hidden bill number leaks; the `OTHER` row has the amount only and the rows add up. The committee's JSON and PDF stay complete; an owner's view is unchanged.
- New class `PaymentsRound2SecurityIT`, 6 tests, 6 passed (PostgreSQL 16, `hsp_app`). One run, as the memory rule says; the tester's full run and CI cover the rest.
- New residual **SEC-4 (Low)**: the `OTHER` amount equals the hidden figure when a payment settles only one hidden kind (a 1,000.00 payment after all dues are paid shows the tenant `OTHER 1,000.00`). Accepted by ruling 2; optional stricter variant described in the report.
- SEC-2 (B-041) and SEC-3 (B-042) unchanged in the backlog.

### Instructions for manager (round 2)
1. Read `05-security-report.md` "Round 2" section, `04-test-report.md` section 7, `03-dev-notes.md` 5b.
2. Decide whether SEC-4 is accepted as is (my recommendation) or the stricter variant is wanted; then sign off, prepare the pull request `feature/F-005-payments-dues` → `housing_society_1`, and choose the next feature.
3. Open items for you: DC-9 (real phones) via B-007; B-041, B-042, B-043 in the backlog.

### Open questions / blockers
None.

## ▶ START NEXT AGENT
| | |
|---|---|
| **Next agent** | `manager` (round 2, final review and sign-off) |
| **Feature** | F-005 Payments & dues, folder `docs/features/F-005-payments-dues/` |
| **Branch** | `feature/F-005-payments-dues` |
| **Ready to start?** | ✅ Yes: `05-security-report.md` round 2 exists, SEC-1 closed, status Security done |
| **Command** | `/next-step F-005` (manager) |
| **Waiting on you** | Optional: tell the manager whether the tenant's "Other dues" amount may stay visible (SEC-4, recommended) |

**Copy-paste prompt:**
> Use the **manager** agent for **F-005 Payments & dues** (`docs/features/F-005-payments-dues/`), round 2.
> 1. Read first: `CLAUDE.md` → `06-manager-review.md` round 1 → `03-dev-notes.md` 5b → `04-test-report.md` section 7 → `05-security-report.md` "Round 2" → latest `HANDOFF.md` note (security-tester → manager).
> 2. Branch `feature/F-005-payments-dues`, tree clean. Never commit to `housing_society_1`.
> 3. Check every stage against its input; confirm SEC-1, BUG-7, BUG-8 closed; rule on SEC-4 (Low, accepted by ruling 2, recommend accept); confirm B-041, B-042, B-043 in the backlog; sign off, mark F-005 Done, prepare the pull request, write `06-manager-review.md` round 2.
> 4. Finish with `plan-check`, `handoff` and your own ▶ START NEXT AGENT block.

---
## 2026-12-21 — manager → product owner, then business-analyst (F-010) (round 2, final sign-off)
**Feature:** F-005 Payments & dues  **Stage result:** **APPROVED, F-005 DONE** (`06-manager-review.md` round 2)
**Plan status set to:** Done
**Branch:** `feature/F-005-payments-dues`, head `d6a34d4` plus this note · **Pull request:** https://github.com/surajmane24/housing_society_project/pull/20 (open, not merged)

### What I did
- Checked the rework round stage by stage against its input (developer fix list items 1 to 5, tester round 3, security round 2): all followed. One process slip: commit `1e2f073` was pushed with unformatted files (CI 50713007549 red), fixed by the next commits.
- SEC-1, BUG-7 and BUG-8 confirmed **closed**. My run of 6 feature IT classes: 50 tests, 0 failed, 0 skipped. CI 50719506367 (`8f6390c`) green on all three jobs; CI 50718484888 (`ca99972`) had frontend and backend green, e2e cancelled by the newer push.
- SEC-4 (Low) accepted by the product owner on 2026-12-21, with no backlog item. B-041, B-042 and B-043 confirmed in the backlog.
- DC-9 added to B-007. Sending reminders added to the F-010 scope. B-038, B-039, B-040 closed. Reminders risk resolved; late-fee risk still open.
- Pull request #20 opened. The product owner merges it.

### For the product owner
1. Review and merge PR #20 (read "Important for the product owner" in the PR first).
2. **Late fee:** have the society's auditor confirm the late-fee limit (F-005 Q9) **before** you switch the late fee on. It is Off until then.
3. Confirm the order of the Phase 1 second batch: the Manager recommends **F-010 Notification service first**, then F-006 Extra charges and F-007 Expenses. "Defaults OK" is enough.

### Instructions for business-analyst (F-010)
1. Read the F-010 row in `docs/PROJECT_PLAN.md` §3 (including the 2026-12-21 addition: sending the F-005 reminders), the table "Carried into F-003 and F-010" (O-S2: control and format characters in SMS, e-mail and WhatsApp texts), B-001 (WhatsApp is Phase 2), F-025 (SMS provider and DLT) and the F-005 reminder text (`01-requirements.md` US-17, `reminderText`).
2. Branch `feature/F-010-notification-service` from the latest `origin/housing_society_1`. F-010 depends only on F-002, so it does not need to stack on F-005.

### Open questions / blockers
None for F-005.

## ▶ START NEXT AGENT
| | |
|---|---|
| **Next agent** | **You, the product owner** (merge PR #20), then `business-analyst` for F-010 Notification service |
| **Feature** | F-010 Notification service, folder `docs/features/F-010-notification-service/` (the BA creates it) |
| **Branch** | `feature/F-010-notification-service`, from the latest `origin/housing_society_1` |
| **Ready to start?** | ✅ Yes: F-010 is in the Phase 1 plan with its scope and its dependency (F-002) Done. It does not depend on F-005, so it can start before or after PR #20 is merged |
| **Command** | `/feature F-010` |
| **Waiting on you** | (1) Review and merge PR #20. (2) Ask the society's auditor about the late-fee limit (Q9) before switching the late fee on. (3) Confirm the batch order F-010 → F-006 → F-007, or name another |

**Copy-paste prompt:**
> Use the **business-analyst** agent for **F-010 Notification service** (Phase 1, second batch).
> 1. Read first: `CLAUDE.md` → `docs/PROJECT_PLAN.md` (§3 F-010 row, including the 2026-12-21 addition "sending the F-005 payment reminders"; the table "Carried into F-003 and F-010", item O-S2; backlog B-001 and B-014; the F-025 row) → `docs/FEATURE_REGISTRY.md` → `docs/features/F-005-payments-dues/01-requirements.md` US-17 and Q14 (reminder text) → `docs/features/F-005-payments-dues/HANDOFF.md`, the last note (manager, 2026-12-21).
> 2. Run `git fetch origin`, then `git switch -c feature/F-010-notification-service origin/housing_society_1`. Never commit to `housing_society_1`.
> 3. Check before starting: F-010 is "Not started" in the plan, F-002 is Done, and the working tree is clean. If any of these is false, stop and report BLOCKED.
> 4. Your task: write `docs/features/F-010-notification-service/01-requirements.md`. Cover one generic service for push (FCM), e-mail and an in-app inbox, with templates and user preferences. Include sending the F-005 dues reminders and the O-S2 rule (no control or format characters in message texts). WhatsApp and SMS stay in B-001 and F-025 (Phase 2), unless the product owner says otherwise. Give the open questions defaults.
> 5. Finish with `plan-check`, `handoff` (next: architect) and your own ▶ START NEXT AGENT block.
