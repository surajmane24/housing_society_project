# F-005 Payments & dues: Manager review
**Author:** manager · **Date:** 2026-12-21 · **Mode:** C (final sign-off), round 1 · **Branch / head reviewed:** `feature/F-005-payments-dues` at `1afe64a` (CI run 50674757042 green)

## Verdict: SENT BACK → developer
The F-005 work is complete and well evidenced: every stage followed its input, 109 of 109 ACs have a row in both the developer's and the tester's table, and nothing Critical, High or Major is open. Under ADR-008 nothing here blocks a sign-off. The **product owner decided on 2026-12-21 to fix SEC-1 (Medium), BUG-7 and BUG-8 (Minor) before the sign-off**, so F-005 goes back to the developer for one short fix round (section 5). After that: tester short re-check, then security re-check of SEC-1 only, then Manager round 2 (sign-off and pull request). **F-005 is not Done.**

Root cause of SEC-1, found in this review: the design's refinement **R-5** (design 13.1) told the developer to show the allocation of a payment "as on the receipt, also for a due the resident may not open; then without a link". That contradicts the table in design 7.2 ("Opening dues, advance: Tenant no"), AC-15.2 and Q13. The developer built R-5 as written. The tester passed AC-15.4 on the owner case only. The security tester found the leak. R-5 is replaced by ruling 2 below.

## 1. Instruction compliance
| Stage | Followed previous handoff? | Input fully covered? | Golden rules (reuse, generic, self-verify, registry, handoff) | Notes |
|---|---|---|---|---|
| Business analyst (2026-12-20) | ✅ Plan row of F-005 incl. the Manager additions (opening balances, F-004 Q14), B-038 to B-040 as US-16, US-1, US-2 | ✅ 16 of 16 request points (`01-requirements.md` section 12), 18 stories, 109 ACs, 18 questions with defaults; the PO answered "defaults OK" (HANDOFF 2026-12-20) | ✅ Reuse notes section 11; handoff with START block; plan row and one risk updated | The F-010 dependency of reminders was raised (Q14) instead of being built: correct. AC-15.4 "allocation as on the receipt" did not say what a tenant sees, which left room for R-5 (clarified now, ruling 2) |
| Architect (2026-12-20) | ✅ Read list and focus points of the BA note; D-1 to D-7 and the seven traps answered (design 0, 9.3) | ✅ 109 of 109 ACs in table 14; instructions for developer (9), tester (10), security tester (11), Manager (12) | ✅ Reuse plan section 1, generic blocks section 2 (`DuesLedger` the only writer, `PdfDocument`, `NumberSeries`, `FileResponses`); ADR-014, ADR-015, amendments of ADR-007 and ADR-013 present; migrations tried on PostgreSQL 16 | ❌ **R-5 contradicts design 7.2 and AC-15.2** (source of SEC-1). E7 filter `paymentStatus=OVERDUE` did not fit AC-7.1 "plus Overdue" (deviation 11, ruling 1). Estimate given in agent hours only, not developer days |
| Developer, T-1 to T-20 (2026-12-20) | ✅ Built in task order, one commit per task; stopped cleanly at the slice boundary with status kept at Design done | ⚠️ 109 ✅ claimed; the tester then found 6 screen gaps (BUG-1, 3 to 6) and the developer's own audit 9 more: ✅ rested on API tests, not on the screen (the rule from F-003 risk 2026-12-13 was not applied) | ✅ Reuse (`ChargeService.issue`, `BillingLock`, `FlatBillingFacts`, `ListPage`/`ListScreen`); registry updated; V16/V17 byte-identical to `design-sql/` (checked by me), V1 to V15 unchanged; deviations 1 to 11 written down | B-039, B-040 done in slice 0 (AC-1.5: only `src/test` changed, tester row 1.5) |
| Developer rework, parts 1 and 2 (2026-12-21) | ✅ BUG-1 to BUG-6 fixed one commit each; screen audit word by word; the three unclear points built as settled from the approved text | ✅ 11 AC rows updated with tests; five `test.fail` marks and one `@Disabled` removed without weakening (tester 6.5 compared the diff) | ✅ One helper `billPaymentLabel`, one reader `PlainBigDecimalDeserializer` for every decimal (generic, also closes the F-004 `1e3` note); deviation 11 raised to the Manager instead of silently changed | CI 50656401027 and 50663644412 red (UTC vs IST test day), fixed in `ba3c259`, CI green since |
| Tester round 1 (2026-12-20) | ✅ Section 10 of the design; areas the developer was least sure about first | ✅ 109 rows; hand-worked late fee while Off (18.92 / 39.12 / 35.32); 20 tests added (BR-5 random with cancellations, eighth concurrency pair, A4 size) | ✅ Self-verification and handoff present | Missed 7 screen gaps later found by the developer (tester states this honestly in round 2) |
| Tester round 2 (2026-12-21) | ✅ Re-ran each bug with its original steps; read every screen AC again on web and phone | ✅ 108 ✅, 1 ⚠️ (AC-12.1, BUG-7), BUG-8 opened; backend verify once, Playwright 90/90 twice on new databases as `hsp_app`; no test weakened | ✅ | ⚠️ AC-15.2 and 15.4 passed without checking a tenant's view of a payment: the tests read (`MyPaymentsIT.details`) use an owner. SEC-1 was found one stage later. Lesson for every tester: each resident AC is checked for **each** resident kind that has a different rule (owner with and without date, tenant) |
| Security tester (2026-12-21) | ✅ Design 11 and the tester's handoff (overdue filter, new decimal reader, both-links case) | ✅ Access matrix 17 actions x 6 roles, RLS on 8 tables as `hsp_app`, key reuse, 8 parallel requests, exponents in 8 decimals, hostile text and PDF, logs and audit, OSV on PDFBox / expo-file-system / expo-sharing; each check marked Ran or Read | ✅ Repro tests left `@Disabled` with the finding id; findings with proof and fix | `osv-scanner` not installed; OSV API by name and version used instead (method checked with known-bad versions): accepted |

## 2. Traceability (state at round 1)
Full AC → task → test mapping: design table 14 (109 rows), developer table `03-dev-notes.md` section 9 (109 rows), tester table `04-test-report.md` section 1 (109 rows). Per story:
| Request point | US | AC | Task | Code / endpoint | Test case | Result |
|---|---|---|---|---|---|---|
| Carry-over B-039, B-040 | US-1, US-2 | 1.1 to 2.3 | T-1, T-2 | test code, docs | `UniqueMobileTest`, `BillRunFailureIT`, `BillingPlannerTest`; doc reads | PASS |
| Admin marks payment (cash/cheque/UPI/NEFT + reference) | US-3 | 3.1 to 3.10 | T-5, T-7, T-8 | E1 to E3, `PaymentService`, S-29 | `PaymentIT`, `PaymentValidationIT`, `PaymentIdempotencyIT`, `PaymentConcurrencyIT`, QA `QaEdgeIT`, e2e `tester-f005` AC-3.1 | PASS (BUG-8 layout at 390 px open) |
| Partial payments | US-4 | 4.1 to 4.5 | T-3, T-5 | `DuesLedger`, `AllocationPlanner` | `WorkedExampleIT`, `LedgerRandomIT`, QA `QaRandomIT` | PASS |
| Reverse a payment | US-5 | 5.1 to 5.6 | T-5, T-7 | E5 | `PaymentReversalIT`, `PaymentConcurrencyIT` | PASS |
| Payments list | US-6 | 6.1 to 6.4 | T-5, T-7, T-8 | E4, S-30, S-31 | `PaymentsQueryIT`, `PaymentsListScreen.test`, e2e AC-6.1 | PASS |
| Status on bills, cancel with money | US-7 | 7.1 to 7.9 | T-4, T-6 | E7 + `overdue` | `BillPaymentStatusIT`, `BillOverdueFilterIT`, `BillSettlementIT` | PASS (deviation 11 accepted, ruling 1) |
| Opening balances (Manager addition) | US-8 | 8.1 to 8.8 | T-9 | E8, S-32 | `OpeningBalancesIT`, QA `QaLedgerIT` | PASS |
| Pending dues list | US-9 | 9.1 to 9.6 | T-10 | E9, S-27, S-28 | `DuesListIT`, `DuesTimingIT`, e2e AC-9.1, AC-9.4 | PASS |
| Auto late fee / penalty | US-10 to US-12 | 10.1 to 12.5 | T-11, T-12 | E10 to E12, `LateFeeCalculator` | `LateFeeRunIT`, `LateFeeCalculatorTest`, `LateFeeWaiverIT`, QA `QaLateFeeIT` | PASS except AC-12.1 wording (BUG-7) |
| PDF receipt, bill PDF | US-13, US-14 | 13.1 to 14.2 | T-15, T-17 | E13 to E15, E18, `PdfDocument` | `ReceiptPdfIT`, `BillPdfIT`, `PdfDocumentTest`, rendered PNGs | PASS (tenant receipt: SEC-1) |
| Resident payment history | US-15 | 15.1 to 15.6 | T-16, T-18, T-19 | E16, E17, S-33 | `MyDuesIT`, `MyPaymentsIT`, e2e `my-dues.spec` | **FAIL for a tenant: SEC-1** (AC-15.2 in the payment view, AC-15.4) |
| Owner from date (B-038) | US-16 | 16.1 to 16.5 | T-16 | `BillingVisibility` | `OwnerVisibilityIT`, QA `QaLedgerIT`, `BillingVisibilityBothLinksTest` | PASS |
| Reminders | US-17 | 17.1 to 17.3 | T-13, T-14 | reminder text | `reminderText.test.ts`, e2e | PASS (text only, sending in F-010: Q14) |
| Data protected and traceable | US-18 | 18.1 to 18.6 | all | RLS, permissions, audit | `PaymentsRlsIT`, `RlsInventoryIT`, `BillingPermissionMatrixIT`, `PaymentsAuditIT`, `PaymentsLogIT` | PASS |

## 3. Evidence I checked myself
- **Tests run by me** (2026-12-21, `mvnw verify` with `-Dit.test=PaymentsSecurityTesterIT,BillOverdueFilterIT,MyPaymentsIT,LateFeeWaiverIT`, PostgreSQL 16 Testcontainers): 4 classes, 30 tests, **28 passed, 0 failed, 2 skipped** (the two `@Disabled` SEC-1 repro tests); exit 0. Full suite not run (ADR-011: phase end).
- **CI:** run 50674757042 on head `1afe64a` green; 50669529193 (`8c0b805`) and 50664940556 (`ba3c259`) green; 50656401027 and 50663644412 red on the UTC/IST test day, fixed by `ba3c259` (tester 6.4 checked no product code uses the UTC day).
- **Files opened:** `PaymentViews.resident` (lines 70 to 75: every `PAYMENT` allocation row returned, no viewer passed) and `DocumentService.receipt(Payment)` (line 96: `views.resident(p)` for the committee too). This confirms SEC-1 and its cause. `PaymentsSecurityTesterIT` lines 107 to 134 (the two disabled tests: JSON kinds must not contain `OPENING`/`ADVANCE`, the PDF text must not contain the hidden bill number, "opening" or "advance"). `BillPaymentStatus` has no `OVERDUE` value (deviation 11). `packages/shared/i18n/locales/{en,hi,mr}.json` line 1114 `"waived": "Late fee waived: {{amount}}"` (BUG-7 confirmed). Design 3.4 (E7), 7.2, 12, 13.1; dev notes 5a, 7; test report sections 1, 2, 6; security report sections 1b, 7.
- **Migrations:** `V16__payments.sql`, `V17__late_fee.sql` identical to `design-sql/` (`diff -q`); no change to V1 to V15 since `d9aa737`.
- **Main branch:** `origin/housing_society_1` is still `d9aa737`, an ancestor of the feature branch: no merge needed.

## 4. Open items
| ID | Type | Decision |
|---|---|---|
| SEC-1 | sec, Medium | **Fix now** (product owner, 2026-12-21). Fix list item 1 |
| BUG-7 | bug, Minor | **Fix now** (product owner). Fix list item 2 |
| BUG-8 | bug, Minor | **Fix now** (product owner). Fix list item 3 |
| SEC-2 | sec, Low | Backlog **B-041**, Phase 1, before the phone checks of B-007 (Phase 1 phase-end) |
| SEC-3 | sec, Low | Backlog **B-042**, Phase 2, with F-013 |
| OBS-1 | info | Already covered by B-004 (rate limits) |
| OBS-2 | info | Not a defect (BR-19) |
| OBS-3 | info | Note for the product owner: when an old owner link without "owner since" is edited, the committee sets the date |
| Tester observations: flat labels sort as text in the dues list (`DA-10` before `DA-2`); empty "Status" cell for dues that are not overdue | minor | Backlog **B-043**, Phase 1, with the Phase 1 web screenshot checks |
| Deviation 11 | design | **Accepted**, ruling 1 |
| R-1 to R-4, R-6, R-7 | design refinements | **Accepted** as written (design 13.1). R-3: characters outside Latin and Devanagari print as "?" in PDFs; a known limit, the product owner is told |
| R-5 | design refinement | **Rejected and replaced** by ruling 2 |
| DC-9 | device check | Not run; goes into B-007 at round 2 |

### Ruling 1: deviation no. 11 (Overdue filter, design E7)
**Accepted.** The bills list filters Overdue with its own Boolean parameter `overdue=true`, combinable with `paymentStatus=UNPAID|PARTLY_PAID|PAID`. Reason: AC-7.1 makes Overdue an addition to the payment status ("Partly paid · Overdue"), not a fourth status; the design's single value `paymentStatus=OVERDUE` could not express "partly paid and overdue". The security tester checked the parameter (same permission `BILLS_VIEW`, junk values 400, nothing echoed, other society empty). **No alias** for `paymentStatus=OVERDUE`: one way only, and `OVERDUE` is not a value of `BillPaymentStatus`, so it is refused with 400. The OpenAPI file and `schema.d.ts` already match. The developer adds a dated note "Manager ruling 2026-12-21, deviation 11" under design 3.4 (row E7) in this fix round (fix list item 4).

### Ruling 2: AC-15.4 for a tenant ("allocation as on the receipt"), replaces R-5
Product owner decision, 2026-12-21. Text added to AC-15.4 in `01-requirements.md`:
> **Clarification (product owner, 2026-12-21, SEC-1):** the allocation shows, as on the receipt, the dues the person may see (AC-15.2, US-16). Everything else the payment settled or kept as advance (opening dues, the advance, bills from before his link) is folded into **one row "Other dues of the flat"** with its amount and no bill number, month or due date. The rows still add up to the amount of the payment. A Tenant therefore never sees opening dues, the advance or a bill from before his move-in, in the app or in the receipt PDF. An Owner sees opening dues and the advance (AC-15.1) and the bills of US-16. The committee always sees every row.

Rules for the build (generic, by the viewer's links on the payment's flat, as `BillingVisibility` decides elsewhere):
- `OPENING` and `ADVANCE` rows are folded when the viewer has no current Owner link on that flat (an Owner link wins over a Tenant link, as for dues in design 7.2).
- A `BILL` row is folded when `BillingVisibility` says the viewer may not see that bill.
- One folded row at most, placed last, kind `OTHER`, amount = sum of the folded rows; `billId`, `billNumber`, `billingMonth`, `dueDate`, `duesBefore` all null. No folded row when nothing is hidden (an owner's view is unchanged).
- English text: **"Other dues of the flat"**. Hindi and Marathi: the developer drafts them in the style of the existing texts (native review stays with B-024).

## 5. Fix list (SENT BACK → developer)
Estimate: **about 0.85 developer day in total** (agent time about 1.5 to 2 hours plus test runs). One commit per item, message `F-005: dev — <ID> ...`, push after each.

1. **SEC-1 (Medium), about 0.5 day.** Apply ruling 2.
   1. `PaymentViews.resident(Payment, <viewer>)`: take the caller (or his billing links for the payment's flat from `BillingVisibility` / `FlatBillingFacts.billViewerLinks`) and fold the rows he may not see into one `OTHER` row, as in ruling 2. Keep the generic rule. Do not write special code only for tenants.
   2. `MyDuesService.payment` (JSON, `GET /api/v1/my-payments/{id}`) and `DocumentService.myReceipt` (PDF, `GET /api/v1/my-payments/{id}/receipt`) pass the caller. `DocumentService.receipt(UUID)` for the committee (`GET /api/v1/payments/{id}/receipt`) keeps **every** row: split `receipt(Payment)` so the committee path uses the full rows and the resident path the folded rows.
   3. Receipt PDF: the folded row prints "Other dues of the flat" and the amount only. A tenant's receipt must contain neither the hidden bill number nor the words "opening" or "advance" anywhere (also check fixed labels such as an "Advance" heading or a "Dues before" text).
   4. Contract: add `OTHER` to the allocation kind enum, `pnpm api:sync` (OpenAPI and `schema.d.ts` in sync), shared type; web and phone payment details (S-31, own payment of S-33) show the row with the new key in en, hi, mr (`translations.test.ts` and `keys.test.ts` green).
   5. Tests: remove the two `@Disabled` lines in `backend/src/test/java/com/hsp/billing/PaymentsSecurityTesterIT.java` (`aTenantSeesNoOpeningDuesNoAdvanceAndNoOlderBillInAPaymentOfTheFlat`, `aTenantsReceiptPdfShowsNoOpeningDuesNoAdvanceAndNoOlderBill`). Do not weaken them. Add: (a) the tenant's rows add up to the payment (in that test world one `OTHER` row of 6,000.00 = 1,500.00 + 3,837.50 + 662.50); (b) an owner of the same flat still gets `OPENING`, `BILL`, `ADVANCE` unchanged; (c) the committee JSON and the committee receipt PDF still show every row; (d) a new owner "since S" sees no `OTHER` row for a live payment received on or after S (regression of AC-16.1); (e) web and mobile payment-details tests with an `OTHER` row.
2. **BUG-7 (Minor), about 0.1 day.** `billing.bill.waived` in `packages/shared/i18n/locales/en.json`, `hi.json`, `mr.json` (line 1114) to the AC-12.1 form: en `"Late fee waived −{{amount}}"` (the minus sign U+2212, no colon), giving "Late fee waived −₹53.62"; hi `"विलंब शुल्क माफ −{{amount}}"`, mr `"विलंब शुल्क माफ −{{amount}}"`. Search for every other place that prints the waiver (web and mobile `LateFeeDetails.tsx`, bill PDF, tests asserting "Late fee waived:") and bring them in line. Test: web and mobile `BillLateFee`/`LateFeeDetails` tests assert the exact text.
3. **BUG-8 (Minor), about 0.15 day.** `web/src/components/payments/OpenDuesList.tsx` as used in the "Dues of this flat" card of `RecordPaymentScreen.tsx`: at 390 px every due shows its label, due date, "Still to pay" and status inside the card with no sideways scroll inside the card. Reuse the existing `stackOnSmall` pattern of the lists, no new near-copy. Test: a Playwright check at 390 px that the card has no inner horizontal overflow (`scrollWidth <= clientWidth`) and the "Still to pay" amount of each row is inside the card's box; retake `screenshots-qa/S-29-record-payment-390.png` (or your own `screenshots/` copy). The account page (S-28) must stay as it is.
4. **Documents, about 0.1 day.** `03-dev-notes.md`: a section 5b "Rework 2026-12-21 (Manager round 1)" with one row per item and its test; rows 12.1, 15.2, 15.4 updated; deviation 11 marked "accepted (Manager ruling 1)". `02-design.md`: dated notes "Manager ruling 2026-12-21" under 3.4 row E7 (ruling 1) and under 13.1 R-5 and 7.2 (ruling 2). `FEATURE_REGISTRY.md` if a reusable piece changes (for example the folding helper).
5. **Runs:** the changed backend classes and the feature ITs of payments and documents (`PaymentsSecurityTesterIT`, `MyPaymentsIT`, `ReceiptPdfIT`, `PaymentsQueryIT`, `OwnerVisibilityIT`, `MyDuesIT`), `pnpm test`, lint, typecheck, format, Playwright `payments`, `my-dues`, `tester-f005`, `loaded-texts` on a new database as `hsp_app`. Look at the CI run of your last push and report its id and result.

## 6. Plan update
Status set to: **Rework – developer** (F-005 row, `docs/PROJECT_PLAN.md`). Risks added: one line (design refinement against the design's own security table; tenant view not tested per resident kind). Backlog: B-041 (SEC-2), B-042 (SEC-3), B-043 (tester observations). Path: developer → tester short re-check (BUG-7, BUG-8, AC-15.2/15.4 for owner and tenant) → security re-check of SEC-1 only → Manager round 2 (sign-off, backlog items of design 12 item 11, pull request). Next feature after F-005: decided at round 2 (Phase 1 candidates with dependencies met: F-006, F-007, F-010).

For the product owner (design 12 item 12): check the late-fee limit with the society's auditor (Q9) **before** switching the late fee on; the native check of the Hindi and Marathi texts stays with B-024.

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
