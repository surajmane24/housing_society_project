# F-005 Payments & dues: developer notes

**Status: Dev done.** T-1 to T-20 are built, tested, committed and pushed on `feature/F-005-payments-dues`. Web and mobile screens exist for every row of requirements 6.2 (S-19, S-24 to S-33). Next agent: tester.

## 1. Task checklist
| Task | Status | What |
|---|---|---|
| T-1 test hygiene (B-039, B-040) | ✅ | unique mobiles, run-failure tests, planner test, auto job off in tests |
| T-2 document corrections | ✅ | F-004 notes, registry, web/README |
| T-3 schema V16, ledger, NumberSeries, planner, guard rules | ✅ | |
| T-4 dues from bills, BillPaymentPolicy, cancel, flat deletion port | ✅ | |
| T-5 payments API E1 to E6, permissions, errors, texts | ✅ | |
| T-6 bills with settlement, filter, totals, contract sync | ✅ | |
| T-7 web A, T-8 mobile A | ✅ | |
| T-9 opening balances (E8) | ✅ | `OpeningBalanceService`, `OpeningBalancesIT` (8) |
| T-10 dues list (E9) | ✅ | `DuesService`, `DuesListIT` (6), `DuesTimingIT` |
| T-11 late-fee settings and engine (V17, E10, E12) | ✅ | `LateFeeCalculator`, `LateFeeRunIT` (11), `WorkedExampleIT`, `BillingTimingIT` with late fees |
| T-12 waiver (E11) and hints | ✅ | `LateFeeWaiverIT` (7), `LedgerRandomIT` |
| T-13 web B, T-14 mobile B | ✅ | dues, opening balances, late fee, waive, reminder text |
| T-15 PDF component | ✅ | PDFBox 3.0.8, Mukta fonts, `PdfDocument`, `InrFormat`, `RupeeWords`, `FileResponses`, 2 ArchUnit rules |
| T-16 visibility, my dues, my payments (E16, E17) | ✅ | `BillingVisibility`, `MyDuesService`, `OwnerVisibilityIT` (7), `MyDuesIT` (4), `MyPaymentsIT` (3) |
| T-17 PDFs (E13 to E15, E18) | ✅ | `DocumentService`, `ReceiptPdfIT` (7), `BillPdfIT` (3), permission matrix E1 to E18 |
| T-18 web C, T-19 mobile C | ✅ | My dues and payments, own payment, PDF buttons (browser save / share sheet) |
| T-20 end | ✅ | main merged (nothing new on `housing_society_1`), `payments.spec.ts`, `my-dues.spec.ts`, `seed-payments.sql`, screenshots, registry, README, this file |

## 2. Files created or changed (by area)
**Backend, `com.hsp.billing`**: entities `Payment`, `FlatDue`, `FlatCredit`, `MoneyAllocation`, `OpeningBalance`, `OpeningBalanceSetup`, `LateFeeWaiver`, `BillLateFee` and enums; `DuesLedger` (the only writer), `AllocationPlanner`, `PaymentService`, `PaymentQueryService`, `PaymentViews`, `BillSettlements`, `NumberSeries`, `OpeningBalanceService`, `DuesService`, `FlatAccountService`, `LateFeeCalculator`, `LateFeeReader`, `LateFeeRules`, `LateFeeHints`, `LateFeeWaiverService`, `BillingVisibility`, `MyDuesService`, `DocumentService`; controllers `PaymentController`, `FlatAccountController`, `DuesController`, `OpeningBalanceController`, `MyDuesController`, additions to `BillController`, `MyBillController`, `BillingSettingsController`; DTOs and mappers; migrations `V16__payments.sql`, `V17__late_fee.sql` (byte-identical to `design-sql/`, V1 to V15 unchanged).
**Backend, other**: `com.hsp.common.pdf.PdfDocument`, `com.hsp.common.money.InrFormat` and `RupeeWords`, `com.hsp.common.web.FileResponses`, fonts in `resources/fonts`, `com.hsp.flat.service.FlatBillingFacts` (owner "since" date, `allRefs`), `Permission` / `RolePermissions` (`PAYMENTS_MANAGE`, `DUES_VIEW`, `MY_DUES`), error codes, `messages*.properties` (en, hi, mr), `pom.xml` (PDFBox).
**Shared (`packages/shared`)**: `api/payments.ts`, `api/dues.ts`, `api/files.ts` (receipt and bill PDF), hooks, `validation/payments.ts` and `billing.ts` (late fee, opening rows), `format/dues.ts`, `format/reminderText.ts`, `auth/menu.ts` (My dues), texts en/hi/mr, `openapi.json` and `schema.d.ts`.
**Web**: `components/payments/*` (S-27 to S-33), `components/documents/DownloadPdfButton`, billing screens (late fee, waive, preview), `FlatScreen` (link to the account), routes `/dues`, `/dues/[flatId]`, `/dues/[flatId]/pay`, `/payments`, `/payments/[id]`, `/billing/opening-balances`, `/my-dues`, `/my-payments/[id]`; `e2e/payments.spec.ts`, `my-dues.spec.ts`, `billing-world.ts`, `seed-payments.sql`, `reset.sql`, `loaded-texts.spec.ts`.
**Mobile**: `components/payments/*` (dues, account, record, payments, my dues, my payments, reminder panel), `components/documents/DownloadPdfButton`, `lib/saveOrShareFile.ts`, routes `dues`, `payments`, `my-dues`, `my-payments`, `expo-file-system` and `expo-sharing` (plugin in `app.config.ts`), `FlatScreen` (account button).

## 3. Reused and new reusable components (registry updated: yes)
Reused (no copy): `ChargeService.issue` (the only bill writer; late fee line and dues are written in the same transaction), `BillingLock` (+ `acquireWaiting`), `BillCancellationPolicy`, `FlatBillingFacts`, `ListPage` / `ListScreen`, `DataTable`, `CancelBillsDialog` (reverse and waive), `describeBillingError`, `saveDownload`, `DetailsList`, `FormField`, `SafeText`. New reusable pieces are listed in `docs/FEATURE_REGISTRY.md` (rows added in T-15 to T-20): `PdfDocument`, `InrFormat`/`RupeeWords`, `FileResponses`, `DuesLedger`, `LateFee*`, `BillingVisibility`, `DocumentService`, the web and mobile `DownloadPdfButton`, `saveOrShareFile`, `MyDuesScreen`, test bases `TimeTravelSupport`, `ResidentWorldSupport`, `PdfText`.

## 4. How to run and test
- Backend: `cd backend; ./mvnw.cmd -B verify` (Docker for Testcontainers; about 8.5 minutes). One test: `./mvnw.cmd -B -q verify -Dtest=NoSuch -Dit.test=OwnerVisibilityIT -Dsurefire.failIfNoSpecifiedTests=false -Dfailsafe.failIfNoSpecifiedTests=false`. Reports in `backend/target/failsafe-reports`. `LedgerRandomIT` prints its seed; repeat with `-Dledger.seed=<n>`.
- Front end, from the root: `pnpm format:check`, `pnpm lint`, `pnpm typecheck`, `pnpm test` (sequential; do not use `pnpm -r test`, it runs web, mobile and shared in parallel and the first render of a file can time out), `pnpm --filter @hsp/web build`, `pnpm --filter @hsp/mobile export`.
- Browser tests: `web/README.md` ("Browser tests") on a NEW database, the backend as `hsp_app`. The new specs: `web/e2e/payments.spec.ts` (committee) and `web/e2e/my-dues.spec.ts` (owner, tenant, new owner, family member). They set billing up through the screens and need only `seed-billing.sql` and `seed-payments.sql`, which they run themselves.
- Test people: the backend tests use `TestLogin` (random numbers). Browser tests: Asha Patil `9000000101` (admin), Bela Joshi `9000000702` (owner of BL-102 and BL-103), Vikram Shah `9000000703` (tenant of BL-102), Meera Joshi `9000000704` (family), Nina Owner `9000000705` (owner of BL-101 "since" today). The login code is read from Mailpit.
- By hand: record a payment from the account of a flat, download the receipt, reverse it, switch the late fee on in the billing settings (12.00 % is proposed; check the limit with your auditor first, Q9), open My dues as the owner, tenant and new owner.

## 5. Build and test results
**Update 2026-12-20 (late fee while Off, Q8 option A):** after the change the full backend `verify` is BUILD SUCCESS with surefire 422 and failsafe **749** (745 + 4 new `whileOff...` tests), 0 failed, 1 old skip. Root `pnpm test`: shared 433, mobile 168, web 249, 0 failed; format, lint, typecheck clean; web build succeeds. Playwright `payments.spec`, `my-dues.spec`, `loaded-texts.spec` on the new database `hsp_f005_d` as `hsp_app`: **9 of 9** passed. Hindi and Marathi settings screenshots were regenerated with the new hint. The table below is from the earlier runs (before this change; the full Playwright suite of 82 was not repeated, the change touches no other page).

| Check | Result |
|---|---|
| Backend `./mvnw.cmd -B verify`, run 1 (before the last small changes) | BUILD SUCCESS, 8.5 min. Surefire **422** run, 0 failed. Failsafe **745** run, 0 failed, 1 skipped (the old `PeopleTesterIT` skip) |
| Backend `verify`, run 2 (same code) | BUILD SUCCESS. Surefire 422, failsafe 745, 0 failed, 1 skipped |
| Backend `verify`, run 3 (final code of this stage) | BUILD SUCCESS. Surefire 422, failsafe 745, 0 failed, 1 skipped. No `CannotCreateTransactionException` in any of the three logs (AC-1.4) |
| Timing tests in the final run | `BillingTimingIT` (2,000 flats, late fees on half, advances on a quarter): class 27.8 s, preview about 5 s and generate about 19 s against limits 30 s and 60 s. `DuesTimingIT`: every filter 158 to 339 ms against 3,000 ms. `FlatImportTimingIT`: 31.9 s (limit 60 s) |
| `FlatImportTimingIT` against `housing_society_1` (item: was it slowed by F-005?) | Run alone, twice, on a clean worktree of `origin/housing_society_1`: class times 70.45 s and 56.26 s. On this branch, alone, twice: 60.44 s and 68.66 s. Same range, the spread is machine load (the class time includes starting the database container). Inside a full `verify` it takes about 32 s. F-005 does not touch the import code. The limit was NOT raised. The earlier single failure (60,565 ms) was a run under load |
| `pnpm format:check`, `pnpm lint`, `pnpm typecheck` | clean |
| Root `pnpm test` (sequential), final run | shared **433** passed (40 files), mobile **168** passed (25 suites), web **249** passed (44 files); 0 failed. Run twice during the stage with 0 failed both times after the timeout setting was added. The three web tests that failed once under a parallel `pnpm -r test` (`BillsListScreen`, `ChargeHeadsScreen`, `LinkForms`) pass in every sequential run; cause and fix are in section 6 (`asyncUtilTimeout`); no assertion was weakened |
| `pnpm --filter @hsp/web build` | succeeds (production build used for the browser tests) |
| `pnpm --filter @hsp/mobile export` (Android and iOS bundles) | succeeds |
| Playwright, new database `hsp_f005_b`, backend as `hsp_app` | **82 of 82** passed (7.1 min): 77 older + `payments.spec` (2) + `my-dues.spec` (1) + F-005 Hindi and Marathi pages (2) |
| Playwright, new database `hsp_f005_c`, backend as `hsp_app` | **82 of 82** passed (10.3 min) |
| 2,000-flat run with late fees (AC-11.13) | passing (`BillingTimingIT`, see above) |
| CI on GitHub, last code commit `T-20 lint fix in my-dues.spec ...` (run 50629889357) | success: backend, frontend and e2e jobs all green. Two earlier runs failed on a lint error in `my-dues.spec.ts` (`import()` types), fixed in that commit |
| Screenshots | `docs/features/F-005-payments-dues/screenshots/` (S-19 late fee, S-27 to S-33 at 1280 and 390 px; Hindi and Marathi pages by `loaded-texts.spec.ts`). I looked at S-33 owner, S-31 own payment at 390 px |
| Not run | DC-9 (a real phone): not run and never reported as passed. `osv-scanner` on the new dependencies is the security tester's job |

## 5a. Rework 2026-12-21: the six Minor defects of the tester and a screen audit
The product owner decided to fix BUG-1 to BUG-6 before the security test. The reference was the AC text, not the old tests. One commit for each bug (`F-005: dev — BUG-<n> ...`), pushed; `04-test-report.md` was not touched (the tester owns it).

| Bug | AC | What changed | Test that proves it |
|---|---|---|---|
| BUG-1 | 3.1 | Web and mobile "Record payment" show a card "Dues of this flat" (total, advance, open dues with due dates, opening dues) before any amount is typed; "Received from" starts with the primary owner's name, empty when the flat has no owner. It is put in only while the field was never touched, so a late account answer cannot overwrite what was typed; "Record another" starts with the owner again | RecordPaymentScreen.test (web and mobile, 3 new each); e2e `tester-f005.spec` AC-3.1 |
| BUG-2 | 3.4, BR-7 | One Jackson reader for **every** `BigDecimal` in a request body (`MoneyJacksonConfig.PlainBigDecimalDeserializer`) refuses an exponent (`"1e2"`, `"1E2"`, `1e2`) and `GlobalExceptionHandler` answers 400 on that field (`validation.money`), like every other bad value | NoScientificNotationIT (payments, opening balances owes and advance, late-fee rate and amount, F-004 charge rates, string and bare number, plain numbers still accepted), QaEdgeIT.scientificNotationIsRefused (enabled), PaymentValidationIT.amountLimits (`1e8` still gets a field error), shared payments.test.ts and billing.test.ts |
| BUG-3 | 7.1 | My bills (web and phone) show Unpaid, Partly paid, Paid or Overdue and what is outstanding; a cancelled bill shows only "Cancelled". The two columns are one helper (`billPaymentColumns`, web) and one component (`BillPaymentText`, phone) used by the committee list too | MyBillsScreen.test (web and mobile); e2e `tester-f005.spec` AC-7.1 |
| BUG-4 | 9.4 | The flat account lists the payments of the flat, newest receipt first, reversed ones with their status, each opening its receipt (`FlatPayments`, web and phone). It is the existing payments query (`usePayments` with `flatId`) and the existing receipt page. **More than one page:** ten payments to a page with Previous / Next and "Page n of m" (web `Pagination`; phone the same buttons), so a flat with many payments never loads them all | FlatAccountScreen.test (web), PaymentsScreens.test (mobile, with 25 payments over 3 pages); e2e `tester-f005.spec` AC-9.4 |
| BUG-5 | 9.1 | Dues list: columns "Opening dues" and "Bills outstanding" (web), a line with both in each phone row; the web columns are now in the order of the AC (flat, owner, opening dues, bills outstanding, total dues, overdue, oldest due, days overdue) | DuesListScreen.test (web), DuesAndReminder.test (mobile); e2e `tester-f005.spec` AC-9.1 |
| BUG-6 | 6.1 | Payments list: a "Reference" column (the cheque number for a cheque; the API already sent it); the phone row also shows "Received from" and the reference | PaymentsListScreen.test (web), PaymentsScreens.test (mobile); e2e `tester-f005.spec` AC-6.1 |

The five `test.fail` marks in `web/e2e/tester-f005.spec.ts` were removed one by one as each fix made its test pass (the tests themselves are unchanged); `QaEdgeIT.scientificNotationIsRefused` lost its `@Disabled`.

**BUG-2 and F-004:** the new reader applies to every request body, so the F-004 charge-rate and late-fee inputs refuse an exponent too (the F-004 security test had seen `1e3` accepted). No F-004 input or test depended on it: the F-004 front-end rules (`MONEY` regex) already refused it, and the whole F-004 backend suite passed. Other effect: a decimal that Jackson cannot read at all (text such as `"abc"`) now also gives 400 `VALIDATION_FAILED` on its field instead of the generic 400 `BAD_REQUEST`; the status is the same.

### Screen audit: every other screen-related AC compared word by word with web and phone
Gaps that were plainly AC text not built, all fixed in one commit (`F-005: dev — further AC gaps from the screen audit`):
| AC | Gap | Fix |
|---|---|---|
| 7.2 | The bills list could not be filtered by **Overdue** (only Unpaid, Partly paid, Paid). It needed a backend filter | New query parameter `overdue=true` on `GET /api/v1/bills` (BR-6: outstanding and due date before today; combines with the status filter; the summary sum follows it); "Overdue only" filter on web and phone; contract synced. Test: BillOverdueFilterIT, BillsListScreen.test (web, mobile) |
| 3.3 | The saved result had no "Download receipt" (it was only on the receipt page) | Button on the result, web and phone. Tests: RecordPaymentScreen.test (both) |
| 9.3 | The dues summary lacked the number of flats | "Flats n · Dues ..., overdue ..., advance ..." in en, hi, mr (web, phone). Tests: DuesListScreen.test, DuesAndReminder.test |
| 8.1 | The opening-balances table had no wing filter | Wing filter next to the search; typed values survive it. Test: OpeningBalancesScreen.test |
| 6.1 | The phone payments list had no date received (from, to) filter | Two day fields, the list is asked only with a complete day. Test: PaymentsScreens.test |
| 6.4 | The phone bill had no link to the flat account | Button "Open the account of this flat" with DUES_VIEW, committee mode only. Tests: BillScreen.test (mobile) |

**The three "unclear" points were settled by the Manager from the approved text (01-requirements.md) and built as gaps** (commits `F-005: dev — AC-7.1 ...`, `AC-3.2 ...`, `AC-9.1 ...`):
| AC | What changed | Test |
|---|---|---|
| 7.1 | Payment status and Overdue are shown **together** ("Partly paid · Overdue"), never Overdue instead of the status, through one shared helper `billPaymentLabel` (`packages/shared/format/billing.ts`) used by the committee list, bill details and My bills on web and phone; text, not colour alone; a cancelled bill still shows only "Cancelled" | shared `billing.test.ts` (billPaymentLabel); web `BillsListScreen.test`, `MyBillsScreen.test`, `BillScreen.test`; mobile `BillsListScreen.test`, `MyBillsScreen.test`, `BillScreen.test` (settlement) |
| 3.2 | Each due of the payment preview says "(in full)" or "(₹3,337.50 left)" as in the wireframe of S-29, web (`AllocationList`, replaces the column "Still to pay") and phone (`AllocationRows`); helper `isSettledInFull`. The saved result and the receipt show the same list **without** that wording: the API fills `outstandingAfter` only in the preview (`DueAllocation` javadoc), so there is nothing to say there | shared `dues.test.ts`; web and mobile `RecordPaymentScreen.test` "says for each due in the preview whether it is paid in full or what is left" |
| 9.1 | The phone dues list has the sort buttons of `ListScreen` (already generic, nothing new in it) with the four keys flat, total dues, overdue amount and days overdue, both directions (press again to flip), default total dues highest first | mobile `DuesAndReminder.test` "sorts by flat, total dues, overdue amount and days overdue" |

Still open for nobody: DC-9 (real phones) stays not run.

New message keys (en, hi, mr in the same commits): `payments.form.duesTitle`, `dues.columns.billsOutstanding`, `payments.account.paymentsTitle`, `payments.account.noPayments`; changed: `dues.summary`. The Hindi and Marathi texts are machine-quality drafts (B-024).

## 5b. Rework 2026-12-21 (Manager round 1): SEC-1, BUG-7, BUG-8
The product owner decided to fix SEC-1 (Medium), BUG-7 and BUG-8 (Minor) before the sign-off (`06-manager-review.md` section 5). One commit per item; `04-test-report.md` and `05-security-report.md` were not touched.

| Item | AC | What changed | Test that proves it |
|---|---|---|---|
| SEC-1 (backend, commit `97cf3fc`) | 15.2, 15.4, 16.1 | `PaymentViews.resident(payment, viewerLinks)` takes the caller's links (`BillingVisibility.links`, from `FlatBillingFacts.billViewerLinks`) and folds every row the viewer may not see into ONE last row `OTHER` (amount = their sum, no bill number, month, due date, duesBefore): `OPENING` and `ADVANCE` unless the viewer has a current Owner link on the payment's flat, a `BILL` row that `BillingVisibility.canSeeBill` refuses. No folded row when nothing is hidden. `MyDuesService.payment` passes the caller. `DocumentService.receipt` is split: the committee path (`receipt(UUID)`) uses `PaymentViews.committee(...).receiptAllocations()` (every row), the resident path (`myReceipt`) the folded rows; the PDF prints "Other dues of the flat" and the amount only. `AllocationKind.OTHER` added. One generic rule, nothing only for tenants | the two `@Disabled` lines removed from `PaymentsSecurityTesterIT` (`aTenantSeesNoOpeningDuesNoAdvanceAndNoOlderBillInAPaymentOfTheFlat`, `aTenantsReceiptPdfShowsNoOpeningDuesNoAdvanceAndNoOlderBill`); new (a) `aTenantsRowsFoldIntoOneOtherRowThatAddsUpToThePayment` (one `OTHER` row of 6000.00 = 1500.00 + 3837.50 + 662.50, no bill number, no dates, PDF has "Other dues of the flat"); (b) and (c) `anOwnerAndTheCommitteeStillSeeEveryRow` (owner JSON equals the committee JSON: `OPENING`, `BILL`, `ADVANCE`; owner PDF and committee PDF have the bill number, "Dues before", "Advance", no "Other dues"); (d) `aNewOwnerSinceTheDayOfThePaymentSeesNoOtherRow` |
| SEC-1 (contract and screens, commit `770837e`) | 15.4 | `OTHER` in the OpenAPI enum, `pnpm api:sync` (`openapi.json`, `schema.d.ts`); `dueLabel(..., other)` in `packages/shared/format/dues.ts`; web `AllocationList` and phone `AllocationRows` show the label (`payments.account.otherLabel`: en "Other dues of the flat", hi "फ्लैट की अन्य बकाया राशि", mr "फ्लॅटची इतर थकबाकी", native review stays with B-024) and no "(in full) / left" line for it | (e) web `PaymentScreen.test` and phone `PaymentsScreens.test` (a payment with one `OTHER` row), shared `dues.test`; `translations.test`, `keys.test` green |
| BUG-7 (commit `1e2f073`) | 12.1 | `billing.bill.waived` = "Late fee waived −{{amount}}" (U+2212, no colon) in en, hi ("विलंब शुल्क माफ −{{amount}}"), mr (same text). The two screens (`LateFeeDetails.tsx`, web and phone) use the key; the bill PDF row "Late fee waived" is a label with the amount in its own cell and is unchanged | web `BillLateFee.test` and phone `BillScreen.test` assert "Late fee waived −₹53.62" |
| BUG-8 (commit `da67a47`) | 3.1 | `OpenDuesList` is now built on `DataTable` (new column option `align: 'right'`), with the prop `stackOnSmall`, set only by the Record payment form: below 640 px the due date, "Still to pay" and the status are a second line under the due. The account page (S-28) and My dues keep the table | Playwright `tester-f005.spec` "BUG-8" (390 px: card and list have no inner overflow, every row's "Still to pay" line is inside the card box, 1280 px still has four columns); screenshots `screenshots-qa/S-29-record-payment-390.png`, `S-29-record-payment-hi-390.png`, `S-28-flat-account-390.png` retaken |

**A test detail (not a weakening):** the two SEC-1 tests searched the text for the bill number `2026-27/000001`, which is also the end of the receipt number `R/2026-27/000001` on every receipt, so they failed even for a correct fix. They now search for the bill number as its own text (`billNumberOnly`: not after a letter, digit or "/"). A bill number in the text still fails them; they keep "opening" and "advance" (any case) checks unchanged.

Rows 12.1, 15.2, 15.4 of section 9 updated; deviation 11 marked accepted; design notes added under 3.4 (E7), 7.2 and 13.1 (R-5); registry updated.

### Results (rework 2026-12-21)
| Check | Result |
|---|---|
| Backend feature ITs (`PaymentsSecurityTesterIT`, `MyPaymentsIT`, `ReceiptPdfIT`, `OwnerVisibilityIT`, `MyDuesIT`, `PaymentsQueryIT`) | 45 tests, 0 failed (the two repro tests now run) |
| Backend full `mvn verify` once | BUILD SUCCESS: surefire 424, failsafe 795, 0 failed, 1 old skip |
| `pnpm test` | shared 438, mobile 183, web 260, 0 failed |
| format:check, lint, typecheck | clean |
| Playwright `tester-f005`, `payments`, `my-dues`, `loaded-texts` on the new database `hsp_f005_r3`, backend jar as `hsp_app`, production web build | 18 of 18 passed (the BUG-8 test is new) |
| CI of the last push | see the handoff note |

## 6. F-004 and older tests and documents changed (design 9.4 and everything beyond it)
On the 9.4 list: `BillCancelIT` (the policy gets the list of bills; the month is checked in ONE call), `BillingEntitiesIT` (sequence by series), `RlsInventoryIT` (+8 tables), `HealthAndFlywayIT` (version 17, tables), `BillingPermissionMatrixIT` (+ E1 to E18), `MyBillsIT` (the resident bill equals the committee bill except the `settlement` block).
**Beyond 9.4, each with its reason:**
| File | Change | Reason |
|---|---|---|
| `RolePermissionsTest` | new permissions in the expected sets of Admin, Treasurer, Owner, Tenant | the permissions `PAYMENTS_MANAGE`, `DUES_VIEW`, `MY_DUES` are new; the test lists every set exactly |
| `mobile BillsListScreen.test.tsx` | summary text "· unpaid ₹0.00", new payment-status test | the bills list now shows the unpaid total (AC-7.2) |
| `web BillsListScreen.test.tsx`, `web/mobile BillScreen.test.tsx`, `BillingSettingsScreen.test.tsx`, shared `billing.test.ts`, `menu.test.ts` | additions only | new behaviour of F-005 (status, settlement, late fee, My dues menu entry) |
| `FlatApi` | public accessor `mvc()` | the billing test helpers (`PaymentsApi`) extend it from another package |
| `MutableClock` and `MutableClockTest` | `setToday(LocalDate)` | the late-fee and ledger tests move the clock to a business day |
| `TestLogin`, `MemberPersistenceIT` | `UniqueMobiles` instead of a random number | AC-1.1 (B-039) |
| `TestDatabase` | `hsp.billing.auto-run-enabled=false` | AC-1.4 (B-040) |
| `BillingPlannerTest` (T-11) | 7-argument constructor, `LateFeeReader` mock | the planner reads the late fee |
| `BillingTimingIT` (T-11) | late fees on half the flats, advances on a quarter; history bills of FY 2020-21 are left out of the number checks | AC-11.13 |
| `BillingSettingsIT` | + 4 late-fee tests | US-10 |
| `LateFeeRunIT.eachBillKeepsTheRuleInForceWhenItWasMade` | expectations changed (January has a late-fee line of 18.92; February charges 39.12) and 4 `whileOff...` tests added | product owner decision Q8 option A, 2026-12-20 (the Off setting stops the rule only for new bills); the first version had assumed nothing is charged while Off |
| web `BillingSettingsScreen.test.tsx` | the expected Off hint text | the same decision; the text in en, hi, mr changed |
| `OpeningBalancesIT` | helper `ver()` | the opening-balance version is a token of the live row (deviation below) |
| `FlatBillingFactsIT` | the owner link has `visibleFrom` = owner since (was null) | AC-16.1 |
| `GuardRails`, `GuardRail*Test` | new rules (ledger writer, no native SQL outside the list, PDFBox only in the PDF component, no PDF links) with bad and good examples | design 9.3 |
| `mobile noOtherStorage.test.ts` | the rule "no file system" is now "only `saveOrShareFile.ts` uses `expo-file-system`, only the cache folder" | the receipt and bill PDFs must be handed to the share sheet; the guard still forbids storage for anything else and is stricter on the one allowed file |
| `web/vitest.setup.ts`, `mobile/jest.after-env.js` | `asyncUtilTimeout: 5000` | when the three workspaces ran in parallel the first render of a file timed out at the 1,000 ms default (`ChargeHeadsScreen`, `LinkForms`); no assertion changed, nothing weakened |
| `web/e2e/billing.spec.ts`, `reset.sql` | delete the F-005 tables first | the new tables point at bills and flats |
| `web/e2e/loaded-texts.spec.ts` | + F-005 pages in Hindi and Marathi | AC-18.6 |
| web `BillScreen.test`, `BillsListScreen.test`, `MyBillsScreen.test`; mobile `BillsListScreen.test`, `MyBillsScreen.test` | the expectation "Overdue" (instead of the status) became "Partly paid · Overdue" / "Unpaid · Overdue" | AC-7.1 says Overdue comes **in addition to** the payment status (Manager's ruling, rework 2026-12-21); the tests asserted the replacement |
| `PaymentIT`, `PaymentsTestData`, `BillPaymentStatusIT` | `current_date` of the database (UTC) became `(now() at time zone 'Asia/Kolkata')::date` | between 18:30 and 24:00 UTC the database day is one behind the IST day that the application uses, so `PaymentIT.accountOfAFlatShowsDuesOverdueAndAdvance` failed in CI (daysOverdue 2 instead of 1). A test timing fault, not a product fault; passes now at 00:13 IST |
| web `RecordPaymentScreen.test.tsx` helper `fill` | clears "Received from" before typing | the field now starts with the primary owner (BUG-1, AC-3.1); the person may change it |
| `web/e2e/tester-f005.spec.ts`, `QaEdgeIT` (tester's files) | the five `test.fail` marks and the `@Disabled` of `scientificNotationIsRefused` taken out | the bugs are fixed; no test was otherwise changed |
Documents: F-004 `03-dev-notes.md`, `FEATURE_REGISTRY.md`, `web/README.md` (T-2), ADR-007 and ADR-013 amendments (by the architect).

## 7. Deviations from the design and assumptions
1. **Opening-balance version** is a token made of 52 bits of the id of the live row (`OpeningBalanceService.token`), because a change replaces the row (soft delete and insert). The design allowed the entity version or a revision count; a native count query was refused by the guard rule `DIRECT_SQL_ONLY_IN_THE_APPROVED_LIST`. Null means "no entry".
2. `setupVersion` of the opening balances is checked only when the date changes.
3. Extra message key `validation.lateFeeNotForMethod` (rate with the fixed method and the other way round).
4. `FlatBillingFacts.allRefs()` added (the dues list and the opening balances need every flat); `LateFeeHints` computes the hint for each holder bill (sum of qualifying items; interest: received on or before the day counted to; fixed: on or before the due date of the late bill plus grace).
5. Both PDF fonts (regular and bold) are Mukta (one font family with Devanagari and ₹); a bold look comes from the bold file.
6. `DocumentService` prints an unlimited number of allocation rows over several pages (design said up to 40); `ReceiptPdfIT.fortyAllocations` uses 46 rows and checks two pages.
7. The reminder dialog uses `i18n.getFixedT(language)` so the text language can differ from the screen language.
8. Owner "since" is stored in the existing `flat_link.moved_in_on` of the OWNER link (F-003 `ownerSince`), no new column. A future date means "not yet an owner" (F-003 rule: such a link is not current).
9. "Dues and payments" link on the flat details (web and mobile) was missing for AC-6.4 and was added in T-20.
10. The jar built for the browser tests is built once (`package -DskipTests`) from the same commit as the `verify` runs.
11. **Overdue filter of the bills list (AC-7.2): a separate parameter. Accepted (Manager ruling 1, 2026-12-21), no alias.** Design 3.4 (E7) specifies it as the value `paymentStatus=OVERDUE`. I built `overdue=true` next to `paymentStatus`. Reason: "overdue" is not a payment status of its own any more (AC-7.1: the status stays Unpaid or Partly paid and Overdue is added), and the two combine ("partly paid and overdue"); one value of one parameter could not say that. The OpenAPI file and `schema.d.ts` are in sync (`pnpm api:sync` leaves no change). If the Manager wants the design's form, `paymentStatus=OVERDUE` can be accepted as an alias of `overdue=true` in `BillController` in a few lines.

## 8. Known limitations
- Reminders are only a text to copy or share; sending needs F-010 (not built). Backlog: sent reminders go into the F-010 scope.
- DC-9 (check on a real phone) is **not run**; mobile has automated tests only (B-007).
- Hindi and Marathi texts are machine-quality drafts; the native check stays with B-024.
- The late-fee limits (0.01 to 21.00 percent, grace 0 to 30 days, fixed 1.00 to 5,000.00) must be checked with the auditor before the late fee is switched on (Q9).
- The reverse payment and opening balances screens are web only (design 6.2).
- The PDF stamp "CANCELLED" is a drawing, so it is not in the extracted text; the receipt also says "Reversed on <date>" in text.
- `FlatImportTimingIT` (F-003) is machine-speed dependent: class times 56 to 70 s on `housing_society_1` itself and 60 to 69 s on this branch when run alone; 32 s inside a full `verify`. It passed in every full run of this stage (twice) and is not caused by F-005 (see section 5). The limit was not raised.

## 9. Self-verification: 109 ACs
✅ only with evidence I have seen pass in this stage (the full `verify` twice, the front-end suites, Playwright twice). Counts: **109 ✅, 0 ⚠️, 0 ❌ = 109**. The sub-case tests are the ones of design section 14; where the real test has another name, the real name is written.

| ID | Status | Evidence (test or file) |
|---|---|---|
| 1.1 | ✅ | UniqueMobileTest (3 tests, 100,000 numbers); TestLogin and MemberPersistenceIT use UniqueMobiles |
| 1.2 | ✅ | BillRunFailureIT (3 tests: number limit, number taken behind our back, internal error; nothing saved, no number used) |
| 1.3 | ✅ | BillingPlannerTest (10 tests, rules 1 to 9 and "already billed") |
| 1.4 | ✅ | TestDatabase sets hsp.billing.auto-run-enabled=false; `grep -c CannotCreateTransactionException verify1.log verify2.log` = 0 (checked, section 5) |
| 1.5 | ✅ | git show --stat b0513be: test files and test settings only |
| 2.1 | ✅ | F-004 03-dev-notes.md (commit c41a68a): 78 ✅, 4 ⚠️ |
| 2.2 | ✅ | FEATURE_REGISTRY.md (commit c41a68a): "(planned) ChargeService" row removed |
| 2.3 | ✅ | web/README.md step 2 (commit c41a68a) |
| 3.1 | ✅ | PaymentIT.accountOfAFlatShowsDuesOverdueAndAdvance (API); **rework BUG-1:** web RecordPaymentScreen.test "shows the dues of the flat and the primary owner before any amount is typed", "leaves Received from empty when the flat has no owner", "a late answer of the account does not overwrite what was typed"; the same three in mobile RecordPaymentScreen.test; e2e tester-f005.spec "AC-3.1" (test.fail mark removed); payments.spec |
| 3.2 | ✅ | PaymentIT.previewEqualsTheLaterResultAndSavesNothing; web + mobile RecordPaymentScreen.test "asks for the preview after the amount is typed"; **rework:** the preview says "(in full)" or "(₹x left)" for each due (web and mobile RecordPaymentScreen.test, shared dues.test) |
| 3.3 | ✅ | PaymentIT.recordUpiGivesAReceiptNumberAndSettlesTheBill; PaymentsAuditIT; ReceiptPdfIT.contentAndName; payments.spec; **rework:** the saved result offers "Download receipt" (web and mobile RecordPaymentScreen.test) |
| 3.4 | ✅ | PaymentValidationIT (amountLimits, receivedOnLimits, referenceRules, chequeRules, aFieldOfAnotherModeIsRefused, payerRemarkAndFlat, everyErrorIsListedAtOnce, extraFieldsHaveNoEffect); shared payments.test.ts; **rework BUG-2:** NoScientificNotationIT, QaEdgeIT.scientificNotationIsRefused (enabled), shared payments.test.ts / billing.test.ts (1e2, 1E2) |
| 3.5 | ✅ | PaymentValidationIT.cashLimit (199,999.99 accepted, 200,000.00 refused) |
| 3.6 | ✅ | PaymentIT.aSecondPaymentWithTheSameReferenceAsksForConfirmation, aReversedPaymentDoesNotBlockItsReferenceAndChequesCompareNumberAndBank; web + mobile RecordPaymentScreen.test "a used reference asks first" |
| 3.7 | ✅ | PaymentIdempotencyIT (4 tests), PaymentConcurrencyIT.theSameFormTwiceAtOnceIsSavedOnce; shared requestKey.test.ts; web + mobile "a failed save keeps every value and the same key" |
| 3.8 | ✅ | PaymentConcurrencyIT.aPaymentAndABillRunAtOnce; web + mobile RecordPaymentScreen.test (values stay after a failed save) |
| 3.9 | ✅ | PaymentIT.duesChangedAfterThePreviewAreUsedAsTheyAreAtSaving |
| 3.10 | ✅ | PaymentIT.noDuesGivesAnAdvanceNeverANegativeDue |
| 4.1 | ✅ | AllocationPlannerTest.workedExampleTenDecember_openingFirstThenTheBill; WorkedExampleIT.theEightRowsOfTheWorkedExample (whole requirements 4.1) |
| 4.2 | ✅ | AllocationPlannerTest.workedExampleTwelveDecember_theRestIsAdvance; WorkedExampleIT |
| 4.3 | ✅ | BillSettlementIT.advanceUsedByTheRunThatMakesTheBill; WorkedExampleIT (01-Jan); LateFeeRunIT |
| 4.4 | ✅ | LedgerRandomIT.twoHundredRandomSequencesKeepTheBalanceRule (200 flats x 3 bill runs, pay, reverse, waive, opening changes; seed printed; two seeds run) |
| 4.5 | ✅ | PaymentConcurrencyIT.twoPaymentsForTheSameFlatAtOnce |
| 5.1 | ✅ | PaymentReversalIT.reversalReopensTheDuesAndTheReceiptStaysAsItWas; PaymentsAuditIT; web PaymentScreen.test (reverse dialog); payments.spec (reverse) |
| 5.2 | ✅ | PaymentReversalIT.reversalReopensTheDuesAndTheReceiptStaysAsItWas; WorkedExampleIT (05-Jan reversal) |
| 5.3 | ✅ | PaymentReversalIT.otherAdvanceIsUsedForTheReopenedDues |
| 5.4 | ✅ | PaymentReversalIT.reversingTwiceAndWithAnOldVersion; PaymentConcurrencyIT.twoReversalsOfOnePayment |
| 5.5 | ✅ | PaymentReversalIT.thereIsNoWayToChangeOrDeleteAPayment, theColumnsOfAPaymentAreSetOnceExceptTheReversal |
| 5.6 | ✅ | LateFeeRunIT.aReversedPaymentCountsAsNeverReceivedAndTheNextRunChargesTheMissingDays |
| 6.1 | ✅ | PaymentsQueryIT.listFiltersOrderAndTotals; **rework BUG-6:** web PaymentsListScreen.test "shows every column of AC-6.1, with the reference (the cheque number for a cheque)"; mobile PaymentsScreens.test "shows received from and the reference ... in each row" and "filters by the date received, from and to"; e2e tester-f005.spec "AC-6.1"; payments.spec (S-30) |
| 6.2 | ✅ | PaymentsQueryIT.listFiltersOrderAndTotals (live total without reversed) |
| 6.3 | ✅ | PaymentsQueryIT.receiptAllocationAndCurrentUseAreTwoThings; web PaymentScreen.test; mobile PaymentsScreens.test |
| 6.4 | ✅ | bill: web BillScreen.test "Open the account of this flat"; mobile BillScreen.test "a Treasurer or Society Admin (DUES_VIEW) can go to the account of the flat" and "a resident has no link" (rework); flat details: web FlatScreen.test + mobile Structure.test "dues account only with DUES_VIEW" |
| 7.1 | ✅ | BillSettlementIT.everyBillOpensADue; BillPaymentStatusIT (2 tests); web + mobile BillScreen.test; **rework BUG-3:** web MyBillsScreen.test and mobile MyBillsScreen.test "shows the payment status and the outstanding amount of each live bill, and only Cancelled for a cancelled one"; e2e tester-f005.spec "AC-7.1"; **rework:** status and Overdue together through `billPaymentLabel` (shared billing.test; web and mobile BillsListScreen, MyBillsScreen, BillScreen tests) |
| 7.2 | ✅ | BillPaymentStatusIT.statusFilterTotalAndDetails; **rework:** BillOverdueFilterIT (the Overdue filter: due date itself is not overdue, partly paid is, paid is not, with the status filter and the outstanding sum); web + mobile BillsListScreen.test (payment status, unpaid total, Overdue only) |
| 7.3 | ✅ | BillPaymentStatusIT.statusFilterTotalAndDetails; web + mobile BillScreen.test (settlement block) |
| 7.4 | ✅ | BillSettlementIT.refusedWithADirectPaymentAndAllowedAfterTheReversal, releasedMoneyOfAPaymentStillBlocksTheCancel; BillCancelIT.policyRefusal |
| 7.5 | ✅ | BillSettlementIT.aBillPaidOnlyFromAnAdvanceCanBeCancelledAndTheMoneyComesBack |
| 7.6 | ✅ | BillSettlementIT.cancellingAMonthIsAllOrNothing, aMonthIsCancelledInOneStepSoFreedMoneyDoesNotGoToAnotherCancelledBill; BillCancelIT (month checked in ONE call) |
| 7.7 | ✅ | LateFeeWaiverIT.lateFeesElsewhere; web BillLateFee.test (cancel dialog names the bill that holds the late fee) |
| 7.8 | ✅ | V16BackfillIT.everyLiveBillBecomesAnUnpaidDue |
| 7.9 | ✅ | BillSettlementIT.aFlatWithBillingHistoryCannotBeDeleted, aClearedOpeningBalanceAndACancelledBillStillBlockTheDelete; PaymentConcurrencyIT.aPaymentAndTheDeletionOfTheFlat; web FlatScreen.test "explains why a flat with history cannot be deleted" |
| 8.1 | ✅ | OpeningBalancesIT.listShowsEveryFlatWithEmptyEntries; web OpeningBalancesScreen.test (7; **rework:** the wing filter keeps what was typed); payments.spec S-32 |
| 8.2 | ✅ | OpeningBalancesIT.oneWrongRowSavesNothingAndEveryWrongFieldIsNamed, changingTheDateMovesOpeningDuesAndIsAudited; web OpeningBalancesScreen.test |
| 8.3 | ✅ | OpeningBalancesIT.oneWrongRowSavesNothingAndEveryWrongFieldIsNamed (amounts, both values); shared billing.test.ts (checkOpeningRow); web OpeningBalancesScreen.test "both" |
| 8.4 | ✅ | OpeningBalancesIT.theAsOnDateIsCheckedInThreeCases |
| 8.5 | ✅ | OpeningBalancesIT.anOpeningAdvanceIsUsedByTheNextBillAndChangesDuesAndAdvanceAtOnce |
| 8.6 | ✅ | OpeningBalancesIT.refusedAfterADirectPaymentAndAcceptedOtherwise |
| 8.7 | ✅ | OpeningBalancesIT.isNotABillFirstMonthStaysOpenAndDuesAppear |
| 8.8 | ✅ | OpeningBalancesIT.aRowSomeoneElseChangedIsRefusedAsStale; web OpeningBalancesScreen.test (conflict message) |
| 9.1 | ✅ | DuesListIT.listShowsOneRowPerFlatWithDuesHighestFirstAndTotals; **rework BUG-5:** web DuesListScreen.test "has every column of AC-9.1 in its order" (Flat, Owner, Opening dues, Bills outstanding, Total dues, Overdue, Oldest due, Days overdue); mobile DuesAndReminder.test "shows the opening dues and the bills outstanding"; e2e tester-f005.spec "AC-9.1"; payments.spec S-27; **rework:** the phone list sorts by the four keys (mobile DuesAndReminder.test "sorts by flat, total dues, overdue amount and days overdue") |
| 9.2 | ✅ | DuesListIT.filtersAndTheBandEdges (30, 31, 60, 61, 90, 91), advanceViewListsFlatsThatPaidAhead; web DuesListScreen.test (band, overdue filter, advance view) |
| 9.3 | ✅ | DuesListIT.totalsFollowTheFilterNotThePage; web + mobile dues tests (summary "Flats 1 · Dues ..., overdue ...": the number of flats was added in the rework) |
| 9.4 | ✅ | PaymentIT.accountOfAFlatShowsDuesOverdueAndAdvance; web FlatAccountScreen.test; mobile DuesAndReminder.test; **rework BUG-4:** web FlatAccountScreen.test "lists them newest first with the reversed ones and their status, each opening its receipt" and "... more than ten payments on pages"; mobile PaymentsScreens.test "the payments of the flat on its account"; e2e tester-f005.spec "AC-9.4" |
| 9.5 | ✅ | DuesListIT.aFlatIsOverdueFromTheDayAfterTheDueDateAndOpeningDuesFromTheDayAfterAsOn |
| 9.6 | ✅ | DuesTimingIT.firstPageOfTheDuesListWithEveryFilterIsFast (2,000 flats x 24 bills; every filter 158 to 339 ms against 3,000 ms) |
| 10.1 | ✅ | BillingSettingsIT.lateFeeIsOffAtFirstAndAMissingLateFeeLeavesItAsItIs |
| 10.2 | ✅ | BillingSettingsIT.interestLimits; web BillingSettingsScreen.test (12.00 proposed, hint); shared billing.test.ts |
| 10.3 | ✅ | BillingSettingsIT.fixedLimits; shared billing.test.ts (checkLateFee) |
| 10.4 | ✅ | BillingSettingsIT.lateFeeErrorsAuditAndVersion |
| 10.5 | ✅ | LateFeeRunIT.eachBillKeepsTheRuleInForceWhenItWasMade (Off: January has a late-fee line 18.92 and no rule; February 58.04 - 18.92 = 39.12 by December's own 12 %, nothing for January, new 10 % rule), whileOffThePreviewEqualsTheRunAndTheFeeOfEarlierBillsGoesOn, whileOffTheAutomaticRunChargesTheEarlierBillsToo, whileOffAFixedAmountBillThatIsLateIsChargedOnce, whileOffAWaivedLateFeeIsNotOwedAndNotChargedAgain; BillPdfIT.ruleInWords; web BillingSettingsScreen.test (new Off hint) |
| 11.1 | ✅ | LateFeeRunIT.lineAndItemsByHandAndBySystemAndCumulative; web BillLateFee.test, mobile BillScreen.test (late-fee line and details) |
| 11.2 | ✅ | LateFeeCalculatorTest.firstRunUnpaidCounts15DaysAnd18_92; WorkedExampleIT (late fee 18.92 on 01-Jan); LateFeeRunIT.lineAndItemsByHandAndBySystemAndCumulative |
| 11.3 | ✅ | LateFeeCalculatorTest.nextRunChargesOnlyTheDifference; LateFeeRunIT.lineAndItemsByHandAndBySystemAndCumulative; WorkedExampleIT |
| 11.4 | ✅ | LateFeeCalculatorTest.partPaymentDuringTheDelaySplitsTheDaysAndRoundsOnce |
| 11.5 | ✅ | LateFeeCalculatorTest.paidInFullLateCountsUpToTheDayBeforeReceipt, paidOnTheDueDateOrBeforeIsOnTime, theDueDateItselfAndTheNextDayAreNotLate |
| 11.6 | ✅ | LateFeeCalculatorTest.graceDays |
| 11.7 | ✅ | LateFeeCalculatorTest.fixedAmountIsChargedOnceHoweverLongItStaysUnpaid; LateFeeRunIT.fixedAmountIsChargedOncePerLateBill, fixedAmountOnTheDayAfterTheDueDateHasNoDays |
| 11.8 | ✅ | LateFeeRunIT.notOnTheLateFeeLineNorOnOpeningDuesNorOnBillsMadeWhileOff |
| 11.9 | ✅ | LateFeeRunIT.previewEqualsTheRunAndSavesNothing; web BillPreviewLateFee.test (2) |
| 11.10 | ✅ | LateFeeRunIT.aFlatWithOnlyALateFeeGetsABillWithOnlyThatLine |
| 11.11 | ✅ | LateFeeRunIT.twoMonthsOnTheSameDayChargeTheLateFeeOnTheFirstOnly |
| 11.12 | ✅ | LateFeeWaiverIT.cancelAndGenerateAgain |
| 11.13 | ✅ | BillingTimingIT.twoThousandFlatsPreviewIn30SecondsAndGenerateIn60 (late fees on half, advances on a quarter; preview about 4.7 to 5.0 s, generate about 18.7 to 19.1 s) |
| 12.1 | ✅ | LateFeeWaiverIT.waiveLeavesTheBillRowAsItWas (audit row checked); web BillLateFee.test (waive dialog, exact text "Late fee waived −₹53.62"); mobile BillScreen.test (same text); rework 2026-12-21 BUG-7 |
| 12.2 | ✅ | LateFeeWaiverIT.paidPartIsUsedAgain |
| 12.3 | ✅ | LateFeeWaiverIT.refused (3 cases) |
| 12.4 | ✅ | LateFeeWaiverIT.daysNotChargedAgain |
| 12.5 | ✅ | LateFeeWaiverIT.hintForABackdatedPayment; web RecordPaymentScreen.test (hint on the result), mobile RecordPaymentScreen.test "names the bill that now carries a late fee" (added in this stage) |
| 13.1 | ✅ | ReceiptPdfIT.contentAndName; web PaymentScreen/MyDuesScreen.test + mobile MyDuesAndPdf.test (download); payments.spec and my-dues.spec (PDF saved, starts with %PDF-) |
| 13.2 | ✅ | ReceiptPdfIT.staysTheSame (society name and flat number changed afterwards, PDF text identical) |
| 13.3 | ✅ | ReceiptPdfIT.cancelled ("Reversed on", kind, no reason text, CANCELLED stamp) |
| 13.4 | ✅ | PdfDocumentTest.textIsTakenLiterally, noLinksActionsOrForms; GuardRailRulesTest (PDFBOX_ONLY_IN_THE_PDF_COMPONENT, NO_PDF_LINKS_ACTIONS_OR_FORMS); ReceiptPdfIT.freeText |
| 13.5 | ✅ | PdfDocumentTest.devanagariAndRupeeHaveGlyphs; rendered page devanagari.png looked at; ReceiptPdfIT.devanagariAndRupee (no "?") |
| 13.6 | ✅ | InrFormatTest (2), RupeeWordsTest (2); ReceiptPdfIT.devanagariAndRupee (₹1,05,000.50 and the words) |
| 13.7 | ✅ | PdfDocumentTest.everyPageHasTheMarkTheHeaderAndPageXOfY; ReceiptPdfIT.fortyAllocations (46 rows, at least 2 pages, receipt number on every page) |
| 13.8 | ✅ | ReceiptPdfIT.access (404, 401, 403, my-payments not found, family 403, other society 404); BillingPermissionMatrixIT |
| 14.1 | ✅ | BillPdfIT.content (committee and "my" address); web BillScreen.test "Download PDF from his own address"; mobile BillScreen.test "bill PDF on the phone" (added in this stage); payments.spec (bill PDF saved) |
| 14.2 | ✅ | BillPdfIT.cancelledAndAccess |
| 15.1 | ✅ | MyDuesIT.owner, ownerSeesOpeningDues; web MyDuesScreen.test; mobile MyDuesAndPdf.test; my-dues.spec |
| 15.2 | ✅ | MyDuesIT.tenant; web + mobile tests (tenant has no advance, no opening); my-dues.spec; payment view and receipt: PaymentsSecurityTesterIT.aTenantSeesNoOpeningDuesNoAdvanceAndNoOlderBillInAPaymentOfTheFlat, aTenantsReceiptPdfShowsNoOpeningDuesNoAdvanceAndNoOlderBill (enabled, SEC-1) |
| 15.3 | ✅ | MyPaymentsIT.list; web MyDuesScreen.test (list, flat filter); mobile MyDuesAndPdf.test; my-dues.spec |
| 15.4 | ✅ | MyPaymentsIT.details; web MyDuesScreen.test (own payment); mobile MyDuesAndPdf.test; my-dues.spec; tenant: PaymentsSecurityTesterIT.aTenantsRowsFoldIntoOneOtherRowThatAddsUpToThePayment; owner and committee unchanged: anOwnerAndTheCommitteeStillSeeEveryRow; owner since S: aNewOwnerSinceTheDayOfThePaymentSeesNoOtherRow; web PaymentScreen.test and mobile PaymentsScreens.test (OTHER row) |
| 15.5 | ✅ | MyPaymentsIT.notFoundAndFamily; MyDuesIT.notForOthers; menu.test.ts (MY_DUES); my-dues.spec (family: no menu item, forbidden page) |
| 15.6 | ✅ | web MyDuesScreen.test ("No dues"), mobile MyDuesAndPdf.test ("No dues"), my-dues.spec (new owner) |
| 16.1 | ✅ | OwnerVisibilityIT.bills (reasons 1 and 3 alone: dated from his date; paid by a live payment from his date), anOldBillThatIsStillOpenIsSeenWhateverItsDate (reason 2 alone); my-dues.spec (the new owner sees the open bill) |
| 16.2 | ✅ | OwnerVisibilityIT.payments, tenantSeesFromMoveInOnly; my-dues.spec |
| 16.3 | ✅ | OwnerVisibilityIT.bills (the January bill of the old owner stays visible after the new owner's payments) |
| 16.4 | ✅ | OwnerVisibilityIT.withoutDate |
| 16.5 | ✅ | OwnerVisibilityIT.notFoundInListDetailsAndByAnotherResident; BillPdfIT.cancelledAndAccess; ReceiptPdfIT.access |
| 17.1 | ✅ | shared reminderText.test.ts (3 languages); web FlatAccountScreen.test (reminder dialog); mobile DuesAndReminder.test (share sheet); payments.spec (dialog text) |
| 17.2 | ✅ | reminderText.test.ts (no number, no name, no link); web + mobile tests ("HSP does not send this message"); payments.spec |
| 17.3 | ✅ | web FlatAccountScreen.test and mobile DuesAndReminder.test (no action without dues) |
| 18.1 | ✅ | RlsInventoryIT (8 tables); PaymentsRlsIT (4 tests); V16/V17 policies and grants |
| 18.2 | ✅ | PaymentsRlsIT, PaymentsSocietyIT.anotherSocietysIdsAreNotFound; ReceiptPdfIT.access (other society 404) |
| 18.3 | ✅ | BillingPermissionMatrixIT (6 roles x every action E1 to E18, 4 tests, passed); menu.test.ts (MY_DUES needs a flat) |
| 18.4 | ✅ | PaymentsAuditIT.recordAndReverseWriteOneRowEachWithoutPersonalData; LateFeeWaiverIT (audit), OpeningBalancesIT (audit), BillingSettingsIT.lateFeeErrorsAuditAndVersion |
| 18.5 | ✅ | PaymentsLogIT.theLogHasNoPayerReferenceChequeBankOrAmount; PaymentIT (money as strings); contract sync (openapi.json: decimal strings) |
| 18.6 | ✅ | shared i18n keys.test.ts and translations.test.ts (en = hi = mr keys); web loaded-texts.spec (F-005 pages in Hindi and Marathi) |

### Tasks of the design (T-1 to T-20)
All 20 are ✅ (section 1; commits on the branch, one for each task, message `F-005: dev — T-<n> ...`).

## 10. Self-check against the design checklists
**Section 10 (tester):** the worked example 4.1 (all rows, clock at each date) is `WorkedExampleIT`; the late-fee table is `LateFeeCalculatorTest` and `LateFeeRunIT` (every row of the table: 18.92, 58.04 - 18.92 = 39.12, 13.66, 13.88, grace, fixed once, fixed on the day after the due date, backdated payment hint, reversed cheque, rule changes over three months); BR-5 after random mixes is `LedgerRandomIT` (200 flats, three runs, seeds printed); amount, date, cheque and reference edges are `PaymentValidationIT`; concurrency (eight pairs) is `PaymentConcurrencyIT` (7 tests; the rounds are inside them); PDFs were opened and rendered (`backend/target/pdf-check/devanagari.png`, `stamp.png` looked at); screenshots of S-19, S-24 to S-33 at 1280 and 390 px are in `screenshots/` (English) and `F005-hi/mr-*` (Hindi, Marathi, written by `loaded-texts.spec.ts`).
**Late fee while Off (Q8, option A, product owner 2026-12-20):** `BillingPlanner` always works out the late fee of earlier bills (`LateFeeReader.forRun`, still three queries); `ruleOf` decides only the rule copied onto the NEW bill. A bill that carries no rule is never charged, but it can carry the late-fee line of earlier bills. The bill details, PDF (note says the fee belongs to earlier bills), payment hints and both apps show that line, because they read the line and its items, not the rule. A waiver stops that fee: the waived amount counts as charged, so a later run charges only the days after it.
**Section 11 (security tester):** access matrix of all endpoints and six roles is `BillingPermissionMatrixIT`; the new-owner, tenant and former-owner cases are `OwnerVisibilityIT`, `MyDuesIT`, `MyPaymentsIT`, `ReceiptPdfIT.access`, `BillPdfIT.cancelledAndAccess`; database as `hsp_app` is `PaymentsRlsIT` and `RlsInventoryIT`; money tampering is `PaymentValidationIT`, `PaymentIdempotencyIT`, `PaymentReversalIT`; free text and PDF are `PdfDocumentTest`, `ReceiptPdfIT.freeText`; logs and audit are `PaymentsLogIT`, `PaymentsAuditIT`; the 5,001-row opening-balance request is refused in `OpeningBalancesIT`; the three new ArchUnit rules each have a failing example. Not done by me (security tester's job): `osv-scanner` on PDFBox, `expo-file-system`, `expo-sharing`.
**Section 12 (Manager):** (1) 109 of 109 here; (2) slice 0 changed only tests and documents, B-039 and B-040 closed; (3) web and mobile screens exist for every row of 6.2; (4) results in section 5; (5) `WorkedExampleIT`, `LedgerRandomIT`, `PaymentConcurrencyIT` green; (6) `DuesTimingIT` 8 s class time, each filter below 340 ms (limit 3,000 ms); `BillingTimingIT` preview about 5 s, generate about 19 s (limits 30 and 60 s); (8) V16 and V17 byte-identical to `design-sql/` (checked with `cmp`), V1 to V15 unchanged (`git diff`); (9) Hindi and Marathi complete (key test), screenshots in the feature folder, registry updated; (10) ADR-014 and ADR-015 followed; (11) DC-9 stays "not run".
