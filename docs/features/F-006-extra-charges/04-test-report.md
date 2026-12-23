# F-006 Extra / one-time charges: Test report
**Author:** tester · **Date:** 2026-12-23 · **Build/commit:** `60a1c4e` (product code) + tester tests `5b8e18e` · **Round:** 1, full round

## Verdict: PASS WITH MINOR ISSUES
56 of 58 ACs pass, 2 are partial with a Minor defect each (AC-1.3, AC-6.4), 0 fail. No Critical or Major defect.
Mobile was tested with unit tests only. The device check DC-11 is deferred and **not passed**.

## 1. AC coverage
"dev" = a test of the developer that I read against the AC and ran again. "QA" = my test (section 3). E2E = browser test on my own stack.

| AC | Test cases | Type | Result | Evidence |
|---|---|---|---|---|
| 1.1 | TC-1.1 dates from the server, no settings, 20 due days | API, unit, E2E | ✅ | dev `OneTimeChargePreviewIT.defaults`, `OneTimeChargeFormScreen.test`; screenshot S43-form |
| 1.2 | TC-1.2 preview saves nothing, no number used | API, unit, E2E | ✅ | dev `.previewSavesNothing`; E2E |
| 1.3 | TC-1.3 25 wrong forms; titles of 2, 3, 60, 61 characters; emoji | API, unit | ⚠️ | dev `.fieldErrors`, `charges.test.ts`; QA `aTitleWithEmoji_shortOneRecorded`: **BUG-2** |
| 1.4 | TC-1.4 both examples; 0.50 × 100.01 = 50.005 → 50.01 | unit, API | ✅ | dev `OneTimeChargePlannerTest.amounts`; QA `halfAPaisaIsRoundedUp` |
| 1.5 | TC-1.5 all, selected, deleted, foreign flat, no owner | API, unit, E2E | ✅ | dev `.allFlatsAndSelected`; E2E BL-G01 |
| 1.6 | TC-1.6 above the limit names the flat; 0.00 too | unit, API | ✅ | dev `.outOfRange`, `.tooLargeNamesFlat` |
| 1.7 | TC-1.7 2,000 flats | timing, alone | ✅ | dev `OneTimeTimingIT`: 2.5 s, second run 4.4 s (limit 30 s) |
| 2.1 | TC-2.1 numbers 4 to 6 after a run of 3, dates, names, line, total, audit | API, E2E | ✅ | dev `OneTimeChargeIssueIT.issue`, `.audit` |
| 2.2 | TC-2.2 flat, owner and note changed afterwards | API | ✅ | dev `.billKeepsItsCopy` |
| 2.3 | TC-2.3 number limit; database error on the third bill; a real 500 in the browser, then the same form again | API, E2E | ✅ | dev `.failureSavesNothing`; QA E2E step 4 |
| 2.4 | TC-2.4 same request twice (10 rounds); answer lost after saving; lost, then amount changed | API, E2E | ✅ | dev `OneTimeChargeIdempotencyIT`, `OneTimeChargeConcurrencyIT`; QA E2E steps 2, 3 |
| 2.5 | TC-2.5 busy; with manual run, automatic run, payment (10 rounds each) | API, unit, E2E | ✅ | dev `OneTimeChargeConcurrencyIT`; QA E2E step 1 (the browser gets a simulated busy answer) |
| 2.6 | TC-2.6 flat deleted, added, area changed, next day, forged token | API, unit | ✅ | dev `.staleAfter…` |
| 2.7 | TC-2.7 one-time and monthly bill in both orders | API | ✅ | dev `MonthlyUntouchedIT.monthlyBillStillMade`, `.secondChargeSameFlat` |
| 2.8 | TC-2.8 2,000 flats | timing, alone | ✅ | dev `OneTimeTimingIT`: 5.9 s, second run 8.6 s; QA with 6,000 Recipients: 14.1 s (limit 60 s) |
| 3.1 | TC-3.1 dues, account, record payment, status, overdue the day after; title in every row | API, E2E | ✅ | dev `OneTimeDuesIT`; QA `everyDueRowNamesTheCharge` |
| 3.2 | TC-3.2 numbers of the AC | API | ✅ | dev `.advancePaysBill` |
| 3.3 | TC-3.3 numbers of the AC | API | ✅ | dev `.allocationOrder` |
| 3.4 | TC-3.4 random sequences with issue and cancel | API | ✅ | dev `LedgerRandomIT` + `Br5Check` (works from documents, not from the ledger) |
| 3.5 | TC-3.5 ₹78.90 for 24 days; fixed fee; Off, then On; 5 grace days equal to a monthly bill | API | ✅ | dev `OneTimeLateFeeIT`; QA `lateFeeWithGraceDaysIsTheSameAsForAMonthlyBill` |
| 3.6 | TC-3.6 one line only; waiver on the monthly bill | API | ✅ | dev `OneTimeEngineIT`, `.waiverOnHolder` |
| 3.7 | TC-3.7 reminder by hand, due soon, overdue | API | ✅ | dev `DuesReminderIT.countsOneTimeBill` |
| 3.8 | TC-3.8 title in payment and receipt, web and mobile | API, unit, E2E | ✅ | dev `.paymentRowHasTitle`, `ReceiptPdfIT.oneTimeRow`; screenshot S31 |
| 4.1 | TC-4.1 columns, order, filters, search with `%` and `_`, pages | API, unit, E2E | ✅ | dev `OneTimeChargeQueryIT.list` |
| 4.2 | TC-4.2 counts, unpaid, "Show bills" | API, unit, E2E | ✅ | dev `.details`; E2E |
| 4.3 | TC-4.3 kind filter, sums, month filter | API, unit, E2E | ✅ | dev `.kindFilterAndSummary`; web and mobile tests |
| 4.4 | TC-4.4 content, no month, cancelled bill | API, unit, E2E | ✅ | dev `.details`; `BillScreen.test` web and mobile |
| 5.1 | TC-5.1 cancel, number kept, due closed, audit row | API, E2E | ✅ | dev `.cancelOneBill` has no audit check; QA `cancelOfOneBillIsAudited` |
| 5.2 | TC-5.2 paid directly, from an advance, both on one bill | API | ✅ | dev; QA `advanceAndPaymentOnOneCharge` |
| 5.3 | TC-5.3 wrong number, reason, audit; bills paid from advances | API, unit, E2E | ✅ | dev `.cancelWholeCharge`, `.audit`; QA as 5.2 |
| 5.4 | TC-5.4 nothing cancelled, bill named | API, E2E | ✅ | dev `.wholeChargeRefusedNamesBill`; screenshot |
| 5.5 | TC-5.5 again, PUT, PATCH, DELETE, old form | API | ✅ | dev `.cancelledStaysCancelled` |
| 5.6 | TC-5.6 month cancel and charge cancel stay apart | API | ✅ | dev, two tests |
| 5.7 | TC-5.7 dialog names bill and amount | API, unit | ✅ | dev `.lateFeeElsewhereShown`, `BillScreen.test` |
| 5.8 | TC-5.8 busy; whole cancel against a payment, 10 rounds | API | ✅ | dev `.busyRefused`; QA `cancelWholeChargeAgainstAPayment` |
| 6.1 | TC-6.1 owner with and without a date | API, unit, E2E | ✅ | dev `OneTimeResidentIT.ownerList` |
| 6.2 | TC-6.2 tenant; day of moving in yes, day before no; folded row | API, E2E | ✅ | dev; QA `theDayOfMovingInIsTheBoundary`; see O-1 |
| 6.3 | TC-6.3 open bills and totals per person | API, unit, E2E | ✅ | dev `.myDues` |
| 6.4 | TC-6.4 PDF content, cancelled, HTML text, Devanagari, category | API, unit | ⚠️ | dev `OneTimeBillPdfIT`; QA `categoryOnThePdf_recorded`: **BUG-1** |
| 6.5 | TC-6.5 other flat, former owner, before tenancy, other society, family | API, E2E | ✅ | dev `.notFoundCases`, `.familyMemberRefused` |
| 6.6 | TC-6.6 the three resident kinds | API | ✅ | dev `OneTimeResidentIT` |
| 7.1 | TC-7.1 text, three channels, three languages, once | API | ✅ | dev `ChargeIssuedNotificationIT.oncePerBill` |
| 7.2 | TC-7.2 open, open after cancel, cancel sends nothing | API, unit, E2E | ✅ | dev |
| 7.3 | TC-7.3 owners, tenant, family, former owner, switches; tenant who moves in before the message is sent | API | ✅ | dev `.recipients`; QA `theDayOfMovingInIsTheBoundary` |
| 7.4 | TC-7.4 exactly one type per bill | API | ✅ | dev `.exactlyOneType` |
| 7.5 | TC-7.5 rollback; repeat; one inbox item per bill after lost answers | API, E2E | ✅ | dev `.rollbackAndRepeat`; QA E2E |
| 7.6 | TC-7.6 HTML and `{total}` in the title | unit, API, E2E | ✅ | dev |
| 7.7 | TC-7.7 2,000 flats with **6,000** Recipients | timing, alone | ✅ | the dev test has only 2,400; QA: `oneTimeChargeWithSixThousandRecipients`: requests 3.0 % of the rest of the issue (limit 20 %), 6,000 inbox items in 7.7 s (limit 60 s) |
| 7.8 | TC-7.8 log in en, hi, mr; settings by category | E2E | ✅ | dev E2E; see O-2 |
| 8.1 | TC-8.1 row-level security inventory | API | ✅ | dev `RlsInventoryIT` |
| 8.2 | TC-8.2 other society, also as `hsp_app` | API | ✅ | dev `OneTimeRlsIT`, `.otherSocietyNotFound` |
| 8.3 | TC-8.3 E1 to E6 for six roles; menu | API, unit, E2E | ✅ | dev `BillingPermissionMatrixIT`, `BillingGuards.test` |
| 8.4 | TC-8.4 audit of issue, bill cancel, charge cancel | API | ✅ | dev; QA `cancelOfOneBillIsAudited` |
| 8.5 | TC-8.5 decimal strings, logs | API | ✅ | dev `NoScientificNotationIT`, `.logsHoldNoText` |
| 8.6 | TC-8.6 texts in three languages | unit, E2E, read | ✅ | dev key tests; texts and screenshots read, section 5 |
| 8.7 | TC-8.7 first month, opening balances, automatic run, bill runs; rate from the month of the charge | API | ✅ | dev `MonthlyUntouchedIT` (its rate test uses the month after the charge); QA `aRateFromTheMonthOfTheChargeIsAllowed` |
| 8.8 | TC-8.8 flat with a live and with a cancelled bill | API | ✅ | dev `.flatWithOneTimeBillNotDeleted` |
| 8.9 | TC-8.9 full suites; list of changed old tests | all | ✅ | section 4; the changes in dev notes 6.2 weaken nothing |

## 2. Defects
Neither blocks. Both are for the backlog (B-049, B-050; the Manager plans the phase).

| ID | Severity | Title | Steps | Expected | Actual | Location |
|---|---|---|---|---|---|---|
| BUG-1 | Minor | The bill PDF names the category with other words than the screen | Issue a charge of the category "Fine / penalty" (or Repairs and works, Event or festival); open the bill; "Download PDF" | AC-6.4 "the same content", BR-7: "Fine / penalty", "Repairs and works", "Event or festival" | "Fine", "Repairs", "Event" ("Other" is right). `OneTimeBillPdfIT` looks for "Category Repairs", which is also true for the right words, so it cannot show this | `DocumentService.categoryText` |
| BUG-2 | Minor | A title of two characters with an emoji passes the preview and then fails with a general message | `POST /one-time-charges/preview` with title `🎉a`, then issue it | AC-1.3: error on the title, no preview | Preview 200; issue 409 `CONFLICT` "The request conflicts with the current state". Nothing is saved. Java and the web form count UTF-16 units (3), the database counts characters (2) | `OneTimeChargeRules.validate`, `packages/shared/validation/charges.ts` |

After a fix, turn round the two tests that record today's behaviour (`categoryOnThePdf_recorded`, `aTitleWithEmoji_shortOneRecorded`).

## 3. Automated tests added
- `backend/src/test/java/com/hsp/billing/OneTimeTesterIT.java`: 10 tests.
- `backend/src/test/java/com/hsp/billing/NotificationTimingTesterIT.java`: new test `oneTimeChargeWithSixThousandRecipients`. The set-up of the old test moved to a helper; its checks are the same.
- `web/e2e/one-time-charges-tester.spec.ts`: 1 browser test: busy, lost answer, lost answer then changed form, real server error. It uses `API` from `support.ts`, no fixed address.

No test of the developer was changed.

## 4. Regression
| Suite | Run | Passed | Failed | Skipped |
|---|---|---|---|---|
| Backend unit | 674 | 674 | 0 | 0 |
| Backend integration without the timing classes and my new class | 1,126 | 1,125 | 0 | 1 (`PeopleTesterIT`, skipped before F-006) |
| `OneTimeTesterIT` | 10 | 10 | 0 | 0 |
| Timing classes, alone (6 classes) | 9 | 9 | 0 | 0 |
| Shared (vitest) | 530 | 530 | 0 | 0 |
| Web (vitest) | 345 | 345 | 0 | 0 |
| Mobile (jest-expo), second run | 226 | 226 | 0 | 0 |
| Browser (Playwright, own stack), my spec included | 104 | 104 | 0 | 0 |

The first run of `OneTimeTesterIT` with the rate test had 1 failure. The mistake was in my test (it added a second rate for the same month); it was corrected.

**Failures on the way:**
- **Mobile, first run: 225 of 226.** `PeopleScreen.test.tsx` "long names on the phone (BUG-6)" did not find the name while the list was still loading. F-006 does not touch this screen; the second full run was green (86 s instead of 140 s). It looks like a test that depends on the speed of the computer; I did not prove it.
- **My 6,000-Recipients test failed at first,** on this computer and in CI. I had pushed it (`c3bb65f`) before running it. Its phone numbers were already used by other test classes in the shared test database. It has its own numbers now; no limit was changed.

CI counts 680 unit tests, this report 674: `TestNotificationIT` and `TesterSec4IT` (6 tests) run in both groups there.

**CI:** run `51279123196` on `5b8e18e`, all three jobs green: backend 680 unit and 1,145 integration tests (1 skipped), shared 530, web 345, mobile 226, browser 104. The run before it, `51274741132` on `c3bb65f`, was red only because of my test (1 error of 1,145).

**Environment:** own copy of the code, own PostgreSQL and mail containers, backend on 8180, web on 3100. All specs and the configuration take their addresses from the environment; the built web app could only call 8180 (content security policy). Nothing was sent to ports 8080 or 3000 or to the owner's database.

## 5. Notes / observations
- **O-1 (for the security tester):** the late-fee breakdown of a monthly bill shows a tenant the **number** of a one-time bill from before his move-in, as for monthly bills today. The developer reports it too. Not a defect by the F-005 rules.
- **O-2:** the settings screen lists categories, not types, so `CHARGE_ISSUED` shows there only through "Bills & payments". Its own label is in the log. I accept this for AC-7.8, which asks for no change to the F-010 screens.
- **Hindi and Marathi:** I read all new texts and looked at the screenshots of the main screens: complete, no raw key, nothing cut off except the last table column at 390 px (sideways swipe, as before F-006). They are drafts; a native speaker still has to check them (B-024).
- **After a lost answer and a changed form** the user gets "This form was already used for another charge" with a link to the saved charge. That form can then issue nothing more; a new form is needed. This is as designed.

**Not tested:** phone or emulator (DC-11), real push (DC-10), the look of the printed PDF (its text was checked), a real "Billing is busy" in the browser (simulated there, real in the API tests).
