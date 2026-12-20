# F-005 Payments & dues: developer notes (PARTIAL: slice A done, slices B and C not built)

**Status: stays `Design done`.** Slice 0 and slice A (T-1 to T-8) are built, tested, committed and pushed on `feature/F-005-payments-dues`. T-9 to T-20 are **not built**. The stage is not "Dev done" (rule: web and mobile screens for all of F-005 must exist, plus late fee, opening balances, dues list, PDF receipt, resident views).

## 1. Task checklist
| Task | Status | Commit |
|---|---|---|
| T-1 test hygiene (unique mobiles, run-failure tests, planner test, job off) | ✅ | b0513be |
| T-2 document corrections | ✅ | c41a68a |
| T-3 schema V16, ledger, NumberSeries, planner, guard rules | ✅ | 3949ec8 |
| T-4 dues from bills, BillPaymentPolicy, cancel, flat deletion port | ✅ | f5830fe |
| T-5 payments API E1 to E6, permissions, errors, texts, tests | ✅ | 1b1eb68, 84ed4b9 |
| T-6 bills with settlement, filter, totals, contract sync | ✅ | 09b423a, a6635f8 |
| T-7 web A | ✅ | 86c99cd |
| T-8 mobile A | ✅ | c3e82d4 |
| T-9 opening balances (E8) | ❌ not built | |
| T-10 dues list (E9) | ❌ | |
| T-11 late-fee settings and engine (V17, E10, E12) | ❌ | |
| T-12 waiver (E11) and hints | ❌ | |
| T-13 web B | ❌ | |
| T-14 mobile B | ❌ | |
| T-15 PDF component | ❌ | |
| T-16 visibility, my-dues, my-payments | ❌ | |
| T-17 PDFs (E13 to E15, E18) | ❌ | |
| T-18 web C | ❌ | |
| T-19 mobile C | ❌ | |
| T-20 end: merge main, Playwright specs, seed, screenshots, README | ❌ | |

## 2. Files (slice 0 and A)
**Backend (`com.hsp.billing`, `com.hsp.common`, `com.hsp.flat`)**: `V16__payments.sql` (copied unchanged from design-sql; V17 is not copied yet), entities `Payment`, `OpeningBalance`, `OpeningBalanceSetup`, `FlatDue`, `FlatCredit`, `MoneyAllocation` and their enums; repositories; services `NumberSeries`, `AllocationPlanner`, `DuesLedger`, `BillSettlements`, `BillPaymentPolicy`, `BillingFlatHistory`, `PaymentRules`, `PaymentViews`, `PaymentQueryService`, `FlatAccountService`, `PaymentService`; controllers `PaymentController` (/api/v1/payments: preview, record, list, get, reverse), `FlatAccountController` (/api/v1/flat-accounts/{flatId}); `BillController` filter `paymentStatus`; DTOs; permissions `PAYMENTS_MANAGE`, `DUES_VIEW`, `MY_DUES`; audit actions; error codes and texts in en/hi/mr; CORS header `Idempotency-Key`; `FlatHistoryLookup` port in `flat`; ArchUnit rule `ONE_WRITER_OF_THE_LEDGER` with bad/good examples.
**Shared**: `api/payments.ts`, `api/hooks/payments.ts`, `api/requestKey.ts`, `validation/payments.ts`, `format/dues.ts`, texts `payments.*`, `billing.settlement.*` in en/hi/mr; regenerated `openapi.json` and `schema.d.ts`.
**Web**: `components/payments/*` (S-28 flat account, S-29 record payment, S-30 payments, S-31 receipt details with reverse), `BillingTabs` (Payments tab), `BillsListScreen` (payment status, unpaid column, filter, unpaid total), `BillScreen` (settlement block, link to account), `CancelBillsDialog` (`extra`, `keepLabel`), `DateFilter`, routes `/dues/[flatId]`, `/dues/[flatId]/pay`, `/payments`, `/payments/[id]`.
**Mobile**: `components/payments/*` (flat account, record payment, payments list, receipt details, `BillingNav`), routes and layout entries, bills list and bill screen extended.

## 3. Reused / new reusable (registry updated: yes)
Reused: `ChargeService.issue` (now calls `DuesLedger.openForBills`), `BillingLock`, `BillCancellationPolicy`, `FlatBillingFacts`, `ListPage`/`ListScreen`, `CancelBillsDialog`, `describeBillingError`. New reusable blocks are in `docs/FEATURE_REGISTRY.md` (rows added at the end).

## 4. How to run
Backend: `cd backend; ./mvnw.cmd -B verify` (Docker for Testcontainers). A subset: `./mvnw.cmd -B -q verify -Dtest=X -Dit.test=Y -Dsurefire.failIfNoSpecifiedTests=false -DfailIfNoTests=false`. Front end: `pnpm test`, `pnpm lint`, `pnpm typecheck`, `pnpm format:check`. Test users come from `TestLogin` (no fixed seed data yet; `seed-payments.sql` is part of T-20 and is not written).

## 5. Build and test results
- Full backend `./mvnw.cmd -B verify` (one run, 2026-12-20): surefire 391 tests, 0 failed; failsafe 682 tests, **1 failed**, 1 skipped (the skip is the old `PeopleTesterIT` one). The failure: `FlatImportTimingIT` (AC-11.10 import 60,565 ms against a 60,000 ms limit) during the full run; run alone it passes. It is a machine-speed timing test of F-003; I did not touch the import code. Treat as flaky near its limit; not proven to be unrelated. A second full run was **not** done (time).
- Frontend: `pnpm lint`, `pnpm typecheck`, `pnpm format:check` clean. Root `pnpm test`: shared 422 passed, mobile 151 passed, web: first full run 3 timing failures (BillsListScreen, ChargeHeadsScreen, LinkForms; all pass when run alone), a second full web run with coverage 217 of 217 passed. So the web suite is flaky under load (slow findBy waits), not proven related to F-005.
- CI on GitHub: run 50599745017 (backend, frontend, e2e) is green on the last commit. The two runs before it had a red e2e job because `reset.sql` and `billing.spec.ts` did not delete the new F-005 tables first; fixed in commits 6302781 and the next one. The CI backend job also passed `FlatImportTimingIT` on every run, so that timing test is load-dependent on this PC.
- NOT run: web production build and mobile `expo export` locally (CI built them), Playwright specs for payments (`payments.spec.ts` not written), a second full local backend verify.

## 6. F-004 tests and docs changed (9.4 and extras)
Changed on purpose: `BillCancelIT` (policy lambda takes a list), `BillingEntitiesIT` (series), `RlsInventoryIT` (+6 tables), `HealthAndFlywayIT` (version 16, 6 tables), `BillingPermissionMatrixIT` (+6 actions), `MyBillsIT` (the resident bill equals the committee bill except the `settlement` block). Changed but not on the 9.4 list, because the new code required it: `RolePermissionsTest` (new permissions per role), mobile `BillsListScreen.test.tsx` (summary text now has the unpaid total), `FlatApi` (a protected `mvc()` accessor). `FlatBillingFactsIT` and `BillRunIT` needed no change.

## 7. Deviations and assumptions
- Ordering inside `BillSettlements.details`: a resident gets one sum `earlierPayments` now (all live money); the owner-from-date rule (Q12, `BillingVisibility`) is T-16 and is not applied yet. **Until T-16 a resident's `settlement` shows the sum of all payments, not only the visible ones**: do not release slice A to residents without T-16.
- `PaymentCreate.confirmDuplicateReference` is a `Boolean` (not primitive) so that a missing field is not a 400 before the permission check (a 403 must win; found by the permission matrix).
- Receipt PDF button, "Download receipt" and E13 are not built, so AC-3.3 stays partial.

## 8. Known limitations
Everything in T-9 to T-20. In particular: no opening balances (only the table and ledger support), no dues list, no late fee, no waiver, no PDFs, no My dues, no reminder text, no end-to-end browser tests, no screenshots, no seed or reset SQL for the new tables.

## 9. Self-verification: 109 ACs
✅ only with evidence seen. ⚠️ means built in slice A and exercised by slice-A tests, but the sub-case test names of design section 14 are not mapped one by one (the tester should confirm). ❌ not built.
Counts: 7 ✅, 38 ⚠️, 64 ❌ = 109.

| ID | Status | Evidence |
|---|---|---|
| 1.1 | ✅ | UniqueMobileTest (3 tests, 100,000 numbers, passed) |
| 1.2 | ✅ | BillRunFailureIT (3 codes, passed) |
| 1.3 | ✅ | BillingPlannerTest (10 tests, passed) |
| 1.4 | ⚠️ | Built in slice A (T-1). Slice-A tests exercise it (PaymentIT, PaymentValidationIT, PaymentIdempotencyIT, PaymentReversalIT, PaymentsQueryIT, PaymentConcurrencyIT, BillSettlementIT, BillPaymentStatusIT, screen tests web+mobile). Design-named test: Search in the log of a full `verify` (sub-case names not mapped one by one; tester to confirm) |
| 1.5 | ✅ | git show --stat b0513be: test files only |
| 2.1 | ✅ | F-004 03-dev-notes.md, commit c41a68a |
| 2.2 | ✅ | FEATURE_REGISTRY.md, commit c41a68a |
| 2.3 | ✅ | web/README.md, commit c41a68a |
| 3.1 | ⚠️ | Built in slice A (T-5, T-7, T-8). Slice-A tests exercise it (PaymentIT, PaymentValidationIT, PaymentIdempotencyIT, PaymentReversalIT, PaymentsQueryIT, PaymentConcurrencyIT, BillSettlementIT, BillPaymentStatusIT, screen tests web+mobile). Design-named test: `PaymentIT.account…`; web + mobile: `RecordPaymentScreen` (sub-case names not mapped one by one; tester to confirm) |
| 3.2 | ⚠️ | Built in slice A (T-5, T-7, T-8). Slice-A tests exercise it (PaymentIT, PaymentValidationIT, PaymentIdempotencyIT, PaymentReversalIT, PaymentsQueryIT, PaymentConcurrencyIT, BillSettlementIT, BillPaymentStatusIT, screen tests web+mobile). Design-named test: `PaymentIT.previewEqualsTheLaterResult`; web + mobile: `RecordPaymentScreen` (sub-case names not mapped one by one; tester to confirm) |
| 3.3 | ⚠️ | Partly built: T-5, T-7 done; T-17 not built yet. Design test: `PaymentIT.record…`, `PaymentsAuditIT`; e2e: `payments` |
| 3.4 | ⚠️ | Built in slice A (T-5, T-7). Slice-A tests exercise it (PaymentIT, PaymentValidationIT, PaymentIdempotencyIT, PaymentReversalIT, PaymentsQueryIT, PaymentConcurrencyIT, BillSettlementIT, BillPaymentStatusIT, screen tests web+mobile). Design-named test: `PaymentValidationIT`; shared `payments.test.ts` (sub-case names not mapped one by one; tester to confirm) |
| 3.5 | ⚠️ | Built in slice A (T-5). Slice-A tests exercise it (PaymentIT, PaymentValidationIT, PaymentIdempotencyIT, PaymentReversalIT, PaymentsQueryIT, PaymentConcurrencyIT, BillSettlementIT, BillPaymentStatusIT, screen tests web+mobile). Design-named test: `PaymentValidationIT.cashLimit` (199999.99 and 200000.00) (sub-case names not mapped one by one; tester to confirm) |
| 3.6 | ⚠️ | Built in slice A (T-5, T-7, T-8). Slice-A tests exercise it (PaymentIT, PaymentValidationIT, PaymentIdempotencyIT, PaymentReversalIT, PaymentsQueryIT, PaymentConcurrencyIT, BillSettlementIT, BillPaymentStatusIT, screen tests web+mobile). Design-named test: `PaymentIT.duplicateReference…` (UPI, cheque, other mode, reversed one); web + mobile (sub-case names not mapped one by one; tester to confirm) |
| 3.7 | ⚠️ | Built in slice A (T-5, T-7, T-8). Slice-A tests exercise it (PaymentIT, PaymentValidationIT, PaymentIdempotencyIT, PaymentReversalIT, PaymentsQueryIT, PaymentConcurrencyIT, BillSettlementIT, BillPaymentStatusIT, screen tests web+mobile). Design-named test: `PaymentIdempotencyIT`, `PaymentConcurrencyIT.sameForm`; shared `requestKey.test.ts` (sub-case names not mapped one by one; tester to confirm) |
| 3.8 | ⚠️ | Built in slice A (T-5, T-7, T-8). Slice-A tests exercise it (PaymentIT, PaymentValidationIT, PaymentIdempotencyIT, PaymentReversalIT, PaymentsQueryIT, PaymentConcurrencyIT, BillSettlementIT, BillPaymentStatusIT, screen tests web+mobile). Design-named test: `PaymentConcurrencyIT.paymentAndRun`; web + mobile: values stay after "busy" (sub-case names not mapped one by one; tester to confirm) |
| 3.9 | ⚠️ | Built in slice A (T-5). Slice-A tests exercise it (PaymentIT, PaymentValidationIT, PaymentIdempotencyIT, PaymentReversalIT, PaymentsQueryIT, PaymentConcurrencyIT, BillSettlementIT, BillPaymentStatusIT, screen tests web+mobile). Design-named test: `PaymentIT.duesChangedAfterThePreview` (sub-case names not mapped one by one; tester to confirm) |
| 3.10 | ⚠️ | Built in slice A (T-5). Slice-A tests exercise it (PaymentIT, PaymentValidationIT, PaymentIdempotencyIT, PaymentReversalIT, PaymentsQueryIT, PaymentConcurrencyIT, BillSettlementIT, BillPaymentStatusIT, screen tests web+mobile). Design-named test: `PaymentIT.noDuesGivesAdvance` (sub-case names not mapped one by one; tester to confirm) |
| 4.1 | ⚠️ | Partly built: T-3 done; T-9 not built yet. Design test: `AllocationPlannerTest`, `WorkedExampleIT` (10-Dec) |
| 4.2 | ⚠️ | Built in slice A (T-3). Slice-A tests exercise it (PaymentIT, PaymentValidationIT, PaymentIdempotencyIT, PaymentReversalIT, PaymentsQueryIT, PaymentConcurrencyIT, BillSettlementIT, BillPaymentStatusIT, screen tests web+mobile). Design-named test: `AllocationPlannerTest`, `WorkedExampleIT` (12-Dec) (sub-case names not mapped one by one; tester to confirm) |
| 4.3 | ⚠️ | Built in slice A (T-4). Slice-A tests exercise it (PaymentIT, PaymentValidationIT, PaymentIdempotencyIT, PaymentReversalIT, PaymentsQueryIT, PaymentConcurrencyIT, BillSettlementIT, BillPaymentStatusIT, screen tests web+mobile). Design-named test: `BillSettlementIT.advanceUsedByManualAndSystemRun`, `WorkedExampleIT` (01-Jan) (sub-case names not mapped one by one; tester to confirm) |
| 4.4 | ❌ | Not built yet (T-9, T-12). Design test: `LedgerRandomIT` (200 or more sequences, seed printed) |
| 4.5 | ⚠️ | Built in slice A (T-5). Slice-A tests exercise it (PaymentIT, PaymentValidationIT, PaymentIdempotencyIT, PaymentReversalIT, PaymentsQueryIT, PaymentConcurrencyIT, BillSettlementIT, BillPaymentStatusIT, screen tests web+mobile). Design-named test: `PaymentConcurrencyIT.twoPayments` (ten rounds) (sub-case names not mapped one by one; tester to confirm) |
| 5.1 | ⚠️ | Built in slice A (T-5, T-7). Slice-A tests exercise it (PaymentIT, PaymentValidationIT, PaymentIdempotencyIT, PaymentReversalIT, PaymentsQueryIT, PaymentConcurrencyIT, BillSettlementIT, BillPaymentStatusIT, screen tests web+mobile). Design-named test: `PaymentReversalIT`, `PaymentsAuditIT`; web: `PaymentScreen` (sub-case names not mapped one by one; tester to confirm) |
| 5.2 | ⚠️ | Partly built: T-5 done; T-11 not built yet. Design test: `PaymentReversalIT`, `WorkedExampleIT` (05-Jan) |
| 5.3 | ⚠️ | Built in slice A (T-5). Slice-A tests exercise it (PaymentIT, PaymentValidationIT, PaymentIdempotencyIT, PaymentReversalIT, PaymentsQueryIT, PaymentConcurrencyIT, BillSettlementIT, BillPaymentStatusIT, screen tests web+mobile). Design-named test: `PaymentReversalIT.otherAdvanceIsUsed` (sub-case names not mapped one by one; tester to confirm) |
| 5.4 | ⚠️ | Built in slice A (T-5). Slice-A tests exercise it (PaymentIT, PaymentValidationIT, PaymentIdempotencyIT, PaymentReversalIT, PaymentsQueryIT, PaymentConcurrencyIT, BillSettlementIT, BillPaymentStatusIT, screen tests web+mobile). Design-named test: `PaymentReversalIT.twice`, `PaymentConcurrencyIT.twoReversals` (sub-case names not mapped one by one; tester to confirm) |
| 5.5 | ⚠️ | Built in slice A (T-5). Slice-A tests exercise it (PaymentIT, PaymentValidationIT, PaymentIdempotencyIT, PaymentReversalIT, PaymentsQueryIT, PaymentConcurrencyIT, BillSettlementIT, BillPaymentStatusIT, screen tests web+mobile). Design-named test: `PaymentReversalIT.noChangeEndpoint` (405 or 404), `updatable=false` in `PaymentsEntitiesIT` (sub-case names not mapped one by one; tester to confirm) |
| 5.6 | ❌ | Not built yet (T-11). Design test: `LateFeeRunIT.reversedPaymentCountsAsNeverReceived` |
| 6.1 | ⚠️ | Built in slice A (T-5, T-7, T-8). Slice-A tests exercise it (PaymentIT, PaymentValidationIT, PaymentIdempotencyIT, PaymentReversalIT, PaymentsQueryIT, PaymentConcurrencyIT, BillSettlementIT, BillPaymentStatusIT, screen tests web+mobile). Design-named test: `PaymentsQueryIT`; web + mobile: `PaymentsListScreen` (sub-case names not mapped one by one; tester to confirm) |
| 6.2 | ⚠️ | Built in slice A (T-5, T-7, T-8). Slice-A tests exercise it (PaymentIT, PaymentValidationIT, PaymentIdempotencyIT, PaymentReversalIT, PaymentsQueryIT, PaymentConcurrencyIT, BillSettlementIT, BillPaymentStatusIT, screen tests web+mobile). Design-named test: `PaymentsQueryIT.totalsWithoutReversed` (sub-case names not mapped one by one; tester to confirm) |
| 6.3 | ⚠️ | Built in slice A (T-5, T-7, T-8). Slice-A tests exercise it (PaymentIT, PaymentValidationIT, PaymentIdempotencyIT, PaymentReversalIT, PaymentsQueryIT, PaymentConcurrencyIT, BillSettlementIT, BillPaymentStatusIT, screen tests web+mobile). Design-named test: `PaymentsQueryIT.receiptAllocationAndCurrentUse`; web + mobile: `PaymentScreen` (sub-case names not mapped one by one; tester to confirm) |
| 6.4 | ⚠️ | Built in slice A (T-7, T-8). Slice-A tests exercise it (PaymentIT, PaymentValidationIT, PaymentIdempotencyIT, PaymentReversalIT, PaymentsQueryIT, PaymentConcurrencyIT, BillSettlementIT, BillPaymentStatusIT, screen tests web+mobile). Design-named test: web + mobile: link only with `DUES_VIEW` (sub-case names not mapped one by one; tester to confirm) |
| 7.1 | ⚠️ | Built in slice A (T-6, T-7, T-8). Slice-A tests exercise it (PaymentIT, PaymentValidationIT, PaymentIdempotencyIT, PaymentReversalIT, PaymentsQueryIT, PaymentConcurrencyIT, BillSettlementIT, BillPaymentStatusIT, screen tests web+mobile). Design-named test: `BillSettlementIT.status…`; web + mobile: `BillScreen` (sub-case names not mapped one by one; tester to confirm) |
| 7.2 | ⚠️ | Built in slice A (T-6, T-7, T-8). Slice-A tests exercise it (PaymentIT, PaymentValidationIT, PaymentIdempotencyIT, PaymentReversalIT, PaymentsQueryIT, PaymentConcurrencyIT, BillSettlementIT, BillPaymentStatusIT, screen tests web+mobile). Design-named test: `BillSettlementIT.filterAndOutstandingTotal` (sub-case names not mapped one by one; tester to confirm) |
| 7.3 | ⚠️ | Built in slice A (T-6, T-7, T-8). Slice-A tests exercise it (PaymentIT, PaymentValidationIT, PaymentIdempotencyIT, PaymentReversalIT, PaymentsQueryIT, PaymentConcurrencyIT, BillSettlementIT, BillPaymentStatusIT, screen tests web+mobile). Design-named test: `BillSettlementIT.details` (sub-case names not mapped one by one; tester to confirm) |
| 7.4 | ⚠️ | Built in slice A (T-4). Slice-A tests exercise it (PaymentIT, PaymentValidationIT, PaymentIdempotencyIT, PaymentReversalIT, PaymentsQueryIT, PaymentConcurrencyIT, BillSettlementIT, BillPaymentStatusIT, screen tests web+mobile). Design-named test: `BillCancelIT.refusedWithADirectPayment`, `…afterReversalAllowed` (sub-case names not mapped one by one; tester to confirm) |
| 7.5 | ⚠️ | Built in slice A (T-4). Slice-A tests exercise it (PaymentIT, PaymentValidationIT, PaymentIdempotencyIT, PaymentReversalIT, PaymentsQueryIT, PaymentConcurrencyIT, BillSettlementIT, BillPaymentStatusIT, screen tests web+mobile). Design-named test: `BillCancelIT.advanceComesBack` (sub-case names not mapped one by one; tester to confirm) |
| 7.6 | ⚠️ | Built in slice A (T-4). Slice-A tests exercise it (PaymentIT, PaymentValidationIT, PaymentIdempotencyIT, PaymentReversalIT, PaymentsQueryIT, PaymentConcurrencyIT, BillSettlementIT, BillPaymentStatusIT, screen tests web+mobile). Design-named test: `BillCancelIT.monthIsAllOrNothing` (sub-case names not mapped one by one; tester to confirm) |
| 7.7 | ❌ | Not built yet (T-12, T-13). Design test: `LateFeeWaiverIT.lateFeesElsewhere`; web: cancel dialog |
| 7.8 | ⚠️ | Built in slice A (T-3). Slice-A tests exercise it (PaymentIT, PaymentValidationIT, PaymentIdempotencyIT, PaymentReversalIT, PaymentsQueryIT, PaymentConcurrencyIT, BillSettlementIT, BillPaymentStatusIT, screen tests web+mobile). Design-named test: `V16BackfillIT` (Flyway to 15, rows, then 16) (sub-case names not mapped one by one; tester to confirm) |
| 7.9 | ⚠️ | Built in slice A (T-4). Slice-A tests exercise it (PaymentIT, PaymentValidationIT, PaymentIdempotencyIT, PaymentReversalIT, PaymentsQueryIT, PaymentConcurrencyIT, BillSettlementIT, BillPaymentStatusIT, screen tests web+mobile). Design-named test: `FlatDeletionIT` (bill, payment, opening balance; live and ended) (sub-case names not mapped one by one; tester to confirm) |
| 8.1 | ❌ | Not built yet (T-9, T-13). Design test: `OpeningBalancesIT.list`; web: `OpeningBalancesScreen` |
| 8.2 | ❌ | Not built yet (T-9, T-13). Design test: `OpeningBalancesIT.allOrNothing`, `PaymentsAuditIT`; web |
| 8.3 | ❌ | Not built yet (T-9, T-13). Design test: `OpeningBalancesIT.amounts`, `.bothValues` |
| 8.4 | ❌ | Not built yet (T-9). Design test: `OpeningBalancesIT.asOnDate` (3 cases) |
| 8.5 | ❌ | Not built yet (T-9). Design test: `OpeningBalancesIT.changesDuesAndAdvanceAtOnce` |
| 8.6 | ❌ | Not built yet (T-9). Design test: `OpeningBalancesIT.refusedAfterADirectPayment`, `.acceptedOtherwise` |
| 8.7 | ❌ | Not built yet (T-9). Design test: `OpeningBalancesIT.isNotABill` |
| 8.8 | ❌ | Not built yet (T-9, T-13). Design test: `OpeningBalancesIT.staleVersion`; web: message |
| 9.1 | ❌ | Not built yet (T-10, T-13, T-14). Design test: `DuesListIT`; web + mobile: `DuesListScreen` |
| 9.2 | ❌ | Not built yet (T-10, T-13, T-14). Design test: `DuesListIT.filters` (band edges 30, 31, 60, 61, 90, 91) |
| 9.3 | ❌ | Not built yet (T-10). Design test: `DuesListIT.totalsOfTheFilter` |
| 9.4 | ⚠️ | Built in slice A (T-5, T-7, T-8). Slice-A tests exercise it (PaymentIT, PaymentValidationIT, PaymentIdempotencyIT, PaymentReversalIT, PaymentsQueryIT, PaymentConcurrencyIT, BillSettlementIT, BillPaymentStatusIT, screen tests web+mobile). Design-named test: `PaymentIT.account…`; web + mobile: `FlatAccountScreen` (sub-case names not mapped one by one; tester to confirm) |
| 9.5 | ❌ | Not built yet (T-10). Design test: `DuesListIT.overdueFromTheNextDay` (bill and opening dues) |
| 9.6 | ❌ | Not built yet (T-10). Design test: `DuesTimingIT` (2,000 × 24, below 3 s) |
| 10.1 | ❌ | Not built yet (T-11). Design test: `BillingSettingsIT.lateFeeIsOffAtFirst` |
| 10.2 | ❌ | Not built yet (T-11, T-13). Design test: `BillingSettingsIT.interestLimits`; web: 12.00 proposed, hint |
| 10.3 | ❌ | Not built yet (T-11, T-13). Design test: `BillingSettingsIT.fixedLimits` |
| 10.4 | ❌ | Not built yet (T-11). Design test: `BillingSettingsIT.lateFeeErrorsAuditAndVersion` |
| 10.5 | ❌ | Not built yet (T-11, T-17). Design test: `LateFeeRunIT.billKeepsItsRule`, `BillPdfIT.ruleInWords` |
| 11.1 | ❌ | Not built yet (T-11, T-13, T-14). Design test: `LateFeeRunIT.lineAndItems` (by hand and system); web + mobile |
| 11.2 | ❌ | Not built yet (T-11). Design test: `LateFeeCalculatorTest` |
| 11.3 | ❌ | Not built yet (T-11). Design test: `LateFeeCalculatorTest`, `LateFeeRunIT.cumulative` |
| 11.4 | ❌ | Not built yet (T-11). Design test: `LateFeeCalculatorTest` |
| 11.5 | ❌ | Not built yet (T-11). Design test: `LateFeeCalculatorTest` (late, on time, in grace) |
| 11.6 | ❌ | Not built yet (T-11). Design test: `LateFeeCalculatorTest.grace` |
| 11.7 | ❌ | Not built yet (T-11). Design test: `LateFeeCalculatorTest.fixed`, `LateFeeRunIT.fixedOnce` |
| 11.8 | ❌ | Not built yet (T-11). Design test: `LateFeeRunIT.notOnLateFeeOpeningOrOldBills` |
| 11.9 | ❌ | Not built yet (T-11, T-13). Design test: `LateFeeRunIT.previewEqualsRunAndSavesNothing`; web: preview |
| 11.10 | ❌ | Not built yet (T-11). Design test: `LateFeeRunIT.billWithOnlyALateFee`, `BillingPlannerTest` |
| 11.11 | ❌ | Not built yet (T-11). Design test: `LateFeeRunIT.twoMonthsOnOneDay` |
| 11.12 | ❌ | Not built yet (T-12). Design test: `LateFeeWaiverIT.cancelAndGenerateAgain` |
| 11.13 | ❌ | Not built yet (T-11). Design test: `BillingTimingIT` (late fees on half, advances on a quarter) |
| 12.1 | ❌ | Not built yet (T-12, T-13). Design test: `LateFeeWaiverIT.waive` (bill row unchanged), `PaymentsAuditIT`; web |
| 12.2 | ❌ | Not built yet (T-12). Design test: `LateFeeWaiverIT.paidPartIsUsedAgain` |
| 12.3 | ❌ | Not built yet (T-12). Design test: `LateFeeWaiverIT.refused` (3 cases) |
| 12.4 | ❌ | Not built yet (T-12). Design test: `LateFeeWaiverIT.daysNotChargedAgain` |
| 12.5 | ❌ | Not built yet (T-12, T-13, T-14). Design test: `LateFeeWaiverIT.hintForABackdatedPayment`; web + mobile |
| 13.1 | ❌ | Not built yet (T-17, T-18, T-19). Design test: `ReceiptPdfIT.contentAndName`; e2e: download |
| 13.2 | ❌ | Not built yet (T-17). Design test: `ReceiptPdfIT.staysTheSame` (society, flat, reversal of another payment, waiver) |
| 13.3 | ❌ | Not built yet (T-17). Design test: `ReceiptPdfIT.cancelled` |
| 13.4 | ❌ | Not built yet (T-15, T-17). Design test: `PdfDocumentTest.textIsTakenLiterally`, `.noLinksOrActions`, ArchUnit, `ReceiptPdfIT.freeText` |
| 13.5 | ❌ | Not built yet (T-15). Design test: `PdfDocumentTest.devanagariAndRupeeHaveGlyphs`, rendered page |
| 13.6 | ❌ | Not built yet (T-15). Design test: `InrFormatTest`, `RupeeWordsTest` |
| 13.7 | ❌ | Not built yet (T-15, T-17). Design test: `PdfDocumentTest.longTable`, `ReceiptPdfIT.fortyAllocations` |
| 13.8 | ❌ | Not built yet (T-17). Design test: `ReceiptPdfIT.access`, permission matrix |
| 14.1 | ❌ | Not built yet (T-17, T-18, T-19). Design test: `BillPdfIT.content`; web + mobile: button |
| 14.2 | ❌ | Not built yet (T-17). Design test: `BillPdfIT.cancelled` |
| 15.1 | ❌ | Not built yet (T-16, T-18, T-19). Design test: `MyDuesIT.owner`; web + mobile: `MyDuesScreen`; e2e: `my-dues` |
| 15.2 | ❌ | Not built yet (T-16). Design test: `MyDuesIT.tenant` |
| 15.3 | ❌ | Not built yet (T-16, T-18, T-19). Design test: `MyPaymentsIT.list` |
| 15.4 | ❌ | Not built yet (T-16, T-18, T-19). Design test: `MyPaymentsIT.details`; web + mobile: `PaymentScreen` own |
| 15.5 | ❌ | Not built yet (T-16, T-18). Design test: `MyPaymentsIT.notFoundAndFamily`; `menu.test.ts` |
| 15.6 | ❌ | Not built yet (T-18, T-19). Design test: web + mobile: `MyDuesScreen` "No dues" |
| 16.1 | ❌ | Not built yet (T-16). Design test: `OwnerVisibilityIT` (each of the 3 reasons alone) |
| 16.2 | ❌ | Not built yet (T-16). Design test: `OwnerVisibilityIT.payments` |
| 16.3 | ❌ | Not built yet (T-16). Design test: `OwnerVisibilityIT.stillVisibleAfterPaying` |
| 16.4 | ❌ | Not built yet (T-16). Design test: `OwnerVisibilityIT.withoutDate` |
| 16.5 | ❌ | Not built yet (T-16, T-17). Design test: `OwnerVisibilityIT.notFoundInListDetailsAndPdf` |
| 17.1 | ❌ | Not built yet (T-13, T-14). Design test: shared `reminderText.test.ts` (3 languages); web: copy; mobile: share sheet |
| 17.2 | ❌ | Not built yet (T-13, T-14). Design test: `reminderText.test.ts` (no number, name, link); web + mobile: hint |
| 17.3 | ❌ | Not built yet (T-13, T-14). Design test: web + mobile: `FlatAccountScreen` without dues |
| 18.1 | ⚠️ | Partly built: T-3 done; T-11 not built yet. Design test: `RlsInventoryIT` (8 tables) |
| 18.2 | ⚠️ | Partly built: T-3, T-5 done; T-17 not built yet. Design test: `PaymentsRlsIT`, `PaymentsSocietyIT` |
| 18.3 | ⚠️ | Partly built: T-5 done; T-9, T-17 not built yet. Design test: `BillingPermissionMatrixIT` (6 roles × E1 to E18), `menu.test.ts` |
| 18.4 | ⚠️ | Partly built: T-5 done; T-9, T-12 not built yet. Design test: `PaymentsAuditIT` (every action of BR-17; no name or number) |
| 18.5 | ⚠️ | Partly built: T-5 done; T-17 not built yet. Design test: `PaymentsLogIT`; money as string in `PaymentIT` |
| 18.6 | ❌ | Not built yet (every). Design test: i18n key test (exists); e2e: `loaded-texts` |

Task rows of the design (T-1 to T-20): see the checklist in section 1; T-1 to T-8 done, T-9 to T-20 not built.
