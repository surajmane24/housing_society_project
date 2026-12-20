# F-004 Maintenance billing: developer notes

Status: **Dev done** (2026-12-19). Branch `feature/F-004-maintenance-billing`, every commit pushed. Backend, shared, web, mobile, performance test and browser tests are built; 78 ✅ and 4 ⚠️ (82 in total, section 8).

## 1. Task checklist
| Task | Status | Commit |
|---|---|---|
| T-1 to T-8, T-11 to T-14, T-17, T-20 | ✅ (earlier notes: backend, slice 0) | see `git log` |
| T-9 shared front-end | ✅ api, hooks, validation, `formatMonth`, `monthRange`, `billLineBasis`, `rateText`, menu entries, `billing.*` texts en/hi/mr | T-9 (partial), T-9 (rest) |
| T-10 web set-up screens + `FlatPicker` | ✅ | T-10 |
| T-15 web runs, preview, run details | ✅ | T-15 |
| T-16 `BillingTimingIT` | ✅ preview 4,892 ms, generate 12,986 ms (2,000 flats) | T-16 |
| T-18 web bills, bill, My bills, cancel dialogs, print CSS, flat "Bills" link | ✅ | T-18 |
| T-19 mobile bills, bill, My bills | ✅ | T-19 |
| T-21 browser tests | ✅ `billing.spec.ts` (3 tests), `loaded-texts.spec.ts` (+2), screenshots in `screenshots/` | T-21 |
| T-22 end | ✅ registry rows, B-004 line, notes; CI of the last commit in section 5 | this commit |

## 2. Files created / changed (this stage)
**Shared:** `format/billing.ts` (+test), `format/month.ts` (`monthRange`), `api/billing.ts` (`describeBillingError`, `BillListItem`), `api/hooks/billing.ts` (`enabled` on `useBill`, `useMyBill`), `validation/billing.ts` (`cancelMonthSchema`), `auth/menu.ts` (+test), `i18n/locales/{en,hi,mr}.json` (`billing.*`, `menu.billing`, `menu.myBills`, `flats.details.bills`).
**Web:** `components/billing/*` (13 components, 10 test files), `components/form/FlatPicker.tsx`, `TextAreaField.tsx`, pages under `app/(app)/billing/**`, `bills/**`, `my-bills/**`, `FlatScreen` (Bills link), `AppShell` (`data-print-hide`), `globals.css` (print).
**Mobile:** `src/components/billing/*` (4 components, 3 test files), routes `bills/**`, `my-bills/**`, `_layout.tsx`.
**Backend tests:** `BillingTimingIT`, `BillRunIT.aLaterChangeOf...`. **Browser:** `web/e2e/billing.spec.ts`, `seed-billing.sql`, `reset.sql`, `support.ts`, `loaded-texts.spec.ts`.
**Docs:** `FEATURE_REGISTRY.md` (F-004 rows), `PROJECT_PLAN.md` (B-004 line, status).

## 3. Reuse
Reused `ListPage`/`ListScreen`, `DetailsList`, `ConfirmDialog`, `FilterBar`, `FormField`, `TextField`, `NativeSelect`, `RequirePermission`, `useListState`, `fakeServer`. New reusable: `FlatPicker`, `TextAreaField`, `CancelBillsDialog`, `billLineBasis`, `rateText`, `monthRange`. **Registry updated: yes.**

## 4. How to run
```
pnpm test                                   # shared, web, mobile
cd backend && ./mvnw.cmd -B verify          # Git Bash on Windows
# browser tests: new database, setup as in web/README.md, backend as hsp_app (DB_USERNAME=hsp_app DB_PASSWORD=hsp_app_local_only, SPRING_PROFILES_ACTIVE=local)
E2E_DATABASE=<db> pnpm --filter @hsp/web e2e            # billing.spec.ts seeds its own people (+91 90000 00701 to 00704) and removes them
```

## 5. Build and test results
| Run | Result |
|---|---|
| Backend `mvn verify` (last) | **367 unit, 608 integration (1 skipped), 0 failed, BUILD SUCCESS, 11:46 min**. An earlier run had 1 failure: `SecuritySliceBIT` duplicate random mobile (a birthday collision of `randomMobile()`; my timing test used numbers in the same range, now moved to `+916...`) |
| `pnpm test` from the root | 3 green runs in a row (65 to 67 s); shared 398, web 201, mobile 140 tests |
| Typecheck, eslint (web, mobile, shared) | clean; web `next build` ok |
| Playwright, new databases `hsp_f004_a`, `hsp_f004_b`, backend as `hsp_app` | **77 of 77 twice** (6.5 min and 8.4 min); 72 old + 3 billing + 2 Hindi/Marathi |
| `BillingTimingIT` | 2,000 flats: preview 4,892 ms (<30 s), generate 12,986 ms (<60 s) |
| CI | run of the T-16 commit green (frontend 2:43, backend 3:56, e2e 6:51); run 50414415244 of the last code commit (lint fix): **all green**, frontend 2:07, backend 3:35, e2e 7:20 (77 browser tests). The run before it failed only on one lint error in `billing.spec.ts` (`import()` type), fixed |

## 6. Deviations from the design
1. Earlier deviations 1 to 5 of the backend stage stand (guard-rail lists in T-13, live total by second query, optional properties omitted, `validation.max` for bill day, planned IT classes folded into `BillRunIT`).
2. Generate button: only in the preview panel ("Generate N bills", disabled for next month, with problems or with 0 flats); no second button next to Preview.
3. e2e: my-bills flows are in `billing.spec.ts` (serial, shared data), not a separate file, because other specs delete flats and bills hold foreign keys. Test people use +91 90000 00701 to 00704 (0501 to 0503 belong to `residents.spec.ts`). Seeding runs in the spec, not in `global-setup.ts`.
4. `BillingTabs` is a second `nav` on billing pages; new specs use `getByRole('navigation', { name: 'Main menu' })`.
5. First billing month choices: current month -12 to +12 (the backend window). Bills list month filter: 24 back and next month (mobile: 11 back and next).
6. Mobile: no cancel and no print (as designed); the "Billing" menu entry opens the bills list only.

## 7. Known limitations / least sure about
- The ten-round concurrency test of two manual runs exists (`BillingTesterIT.twoManualRunsAtOnceTenRounds`). The manual-vs-automatic and cancel-vs-generate races, and the failure codes `BILL_NUMBER_LIMIT`, `CONCURRENT_CHANGE` and `INTERNAL_ERROR` were untested in F-004 (4 ⚠️ ACs); F-005 US-1 adds the failure-code tests (`BillRunFailureIT`).
- Mobile screens are tested with jest-expo only; no phone check (DC-8 is for the product owner's later device run). `expo export` was not run in this stage.
- Plural texts: "1 bills were made" (same style as "1 entries" elsewhere).
- The first full `pnpm test` after new test files can hit a slow first render; the new tests have longer timeouts.
- Bill line order for heads with the same display order is not defined (all new heads default to 10).

## 8. Self-verification of the 82 acceptance criteria
Legend: ✅ evidence exists; ⚠️ partly (named below the table).

| AC | Status | Evidence |
|---|---|---|
| 1.1 | ✅ | root `package.json` script (T-1); `pnpm test` from the root 3 runs in a row: run 1 failed once on a slow first render in the new `ChargeHeadScreen.test` (timeouts raised, product code unchanged), then 3 of 3 green (65 to 67 s each; shared 398, web 201, mobile 140 tests) |
| 1.2 | ✅ | CI run 50360361456 (T-16 commit): `frontend` job green in 2 min 43 s, `backend` 3 min 56 s, `e2e` 6 min 51 s; the run of the last commit is in section 5 |
| 1.3 | ✅ | `FEATURE_REGISTRY.md` rows exist (HmacHasher, seals, and the billing rows added in T-12 and later: ChargeService.issue, BillingLock, BillingPlanner) |
| 1.4 | ✅ | `README.md` "CI" and "Prerequisites" text (T-1) |
| 1.5 | ✅ | `web/README.md` (T-1) |
| 2.1 | ✅ | `SpreadsheetLimitsTest`, `SecurityImportExportIT.zipBombIsAnswered400AndTheApiStaysUp` |
| 2.2 | ✅ | `SpreadsheetLimitsTest` (largest valid file); `FlatImportTimingIT` (not re-run for heap notes) |
| 2.3 | ✅ | `SpreadsheetManySheetsSecTest`, `SpreadsheetManyRowsSecTest` now active |
| 2.4 | ✅ | checks only in `SpreadsheetReader.read` |
| 2.5 | ✅ | B-004 line added to `docs/PROJECT_PLAN.md` (design D-8) |
| 3.1 | ✅ | `RlsSecurityTesterIT.sec3_...`, `NarrowPathsEdgeCasesIT` |
| 3.2 | ✅ | `RlsSecurityTesterIT.sec4_...` |
| 3.3 | ✅ | `RlsSecurityTesterIT.sec6_...` (`DatabaseRoleCheck`) |
| 3.4 | ✅ | `SessionSealCoverageIT` (5 tests), README release note |
| 3.5 | ✅ | V14 and the full backend suite green (section 5); Playwright 77 of 77 twice on new databases `hsp_f004_a`, `hsp_f004_b` with the backend as `hsp_app` |
| 3.6 | ✅ | `RlsSecurityTesterIT.knownGap_sec5_...` unchanged and green |
| 4.1 | ✅ | `BillingSettingsIT.defaultsWhenNeverSaved`; `BillingSettingsScreen.test` "shows the defaults when nothing was ever saved"; `billing.spec.ts` S-19 |
| 4.2 | ✅ | `BillingSettingsIT.saveWritesAuditWithOldAndNew` |
| 4.3 | ✅ | `BillingSettingsIT.fieldErrorsLeaveTheRowUnchanged` (6 cases); `BillingSettingsScreen.test` "refuses a bill day of 29 next to the field"; shared `billingSettingsSchema` + test |
| 4.4 | ✅ | `BillingSettingsIT` (first month locked once bills exist) |
| 4.5 | ✅ | `BillingSettingsIT` (auto On needs month and active head) |
| 4.6 | ✅ | `BillingSettingsIT` (stale version) |
| 4.7 | ✅ | `BillingPermissionMatrixIT` (6 roles, unions, 401, invited admin); `menu.test.ts` "billing entries"; `BillingGuards.test.tsx` (committee sees "You do not have access" on settings and heads, no set-up call); mobile `MyBillsScreen.test` menu cases; `billing.spec.ts` (family member: no My bills, forbidden) |
| 5.1 | ✅ | `ChargeHeadIT.listInDisplayOrderWithRates`; `ChargeHeadsScreen.test` "lists name, method, current rate, applies to, next rate and status"; `billing.spec.ts` S-20 |
| 5.2 | ✅ | `ChargeHeadIT.createStartsAtFirstOpenMonth` |
| 5.3 | ✅ | `ChargeHeadIT.duplicateNameIgnoringCaseAlsoInactive` |
| 5.4 | ✅ | `ChargeRulesTest`, `ChargeHeadIT.atLeastOneRate` |
| 5.5 | ✅ | `ChargeRulesTest`, `ChargeHeadIT.perUnitNeedsSelectedFlats` |
| 5.6 | ✅ | `ChargeHeadIT.deactivateActivate`; inactive heads are not planned (`BillingPlanner` reads active heads only; covered by `BillRunIT`) |
| 5.7 | ✅ | `ChargeHeadIT.deleteUnusedAndRefuseUsed` |
| 5.8 | ✅ | `ChargeHeadIT.methodLockedNameFree`, `methodChangeOfAnUnusedHeadReplacesTheRate` |
| 5.9 | ✅ | line numbers and display order: `BillRunIT.previewSavesNothing` (line order), `BillsQueryIT` (lines sorted) |
| 5.10 | ✅ | `ChargeHeadIT.thirtyActiveHeadsAtMost` |
| 6.1 | ✅ | `ChargeRateIT.historyAndRateOfAMonth` |
| 6.2 | ✅ | `ChargeRateIT.rateForABilledMonthIsRefused` |
| 6.3 | ✅ | `ChargeRateIT.removeScheduledRateAndNotTheLastOne` |
| 6.4 | ⚠️ | planner picks the greatest start not after the month (`BillingPlanner.plan`); no test with a scheduled rate used in a later month (the backend cannot generate future months) |
| 7.1 | ✅ | `ChargeHeadFlatsIT.addWithUnitsRemoveAndChangeAreAudited`; `FlatPicker.test.tsx` (2 tests); `ChargeHeadScreen.test` "a Per unit head lists its selected flats with units and saves them"; `billing.spec.ts` (picks BL-101 with 2 units) |
| 7.2 | ✅ | `ChargeHeadFlatsIT.addWithUnitsRemoveAndChangeAreAudited` (audit rows) |
| 7.3 | ✅ | `FlatBillingFactsIT` (occupancy); `billing.spec.ts`: BL-102 (rented) has the non-occupancy line (₹3,275.00 = 2,475.00 + 500.00 + 300.00), BL-101 (owner-occupied) has not (₹3,837.50) |
| 7.4 | ✅ | `ChargeHeadFlatsIT.deletedFlatDisappearsAndStaysUntouchedOnSave` |
| 8.1 | ✅ | `BillRunIT.previewSavesNothing`; `BillRunsScreen.test` "previews the month"; `billing.spec.ts` S-22 (4 flats, BL-101 ₹3,837.50) |
| 8.2 | ✅ | `BillRunIT.generateNumbersGaplessAndSecondRunMakesNothingNew` (already-billed counted, not re-billed) |
| 8.3 | ✅ | `BillRunIT.aFlatWithNothingToChargeIsSkippedAndListed` |
| 8.4 | ✅ | `BillingTimingIT`: 2,000 flats, preview 4,892 ms (limit 30,000), run on this machine |
| 9.1 | ✅ | `BillRunIT.generateNumbers...`; `BillRunsScreen.test` "generates after the question"; `billing.spec.ts` (4 bills, numbers `<fy>/000001…000004`) |
| 9.2 | ✅ | `BillRunIT.aLaterChangeOfAreaHeadNameOrRateLeavesTheBillAsItWas` (area 850.00 and line name unchanged, whole bill JSON identical); copy in `BillsQueryIT` |
| 9.3 | ✅ | `BillRunIT.generateNumbersGaplessAndSecondRunMakesNothingNew` |
| 9.4 | ✅ | `BillRunIT.notReadyAndWrongMonth` |
| 9.5 | ⚠️ | `BillRunIT.twoAtOnceMakeOneBillPerFlat` (one round, not 2 x 10) |
| 9.6 | ⚠️ | `BillRunIT.aTooLargeTotalFailsTheWholeRunAndIsRecorded` (TOTAL_TOO_LARGE); other failure codes untested |
| 9.7 | ✅ | `ChargeCalculatorTest`, `BillRunIT` amounts |
| 9.8 | ✅ | `BillingTimingIT`: generate 12,986 ms for 2,000 flats (limit 60,000), 2,000 bills, numbers 1 to 2,000 without gap |
| 10.1 | ✅ | `BillingAutoRunJobIT.generatesOnTheBillDayAsSystem` |
| 10.2 | ⚠️ | `BillingAutoRunJobIT.catchUpLaterInTheMonth` only checks bill date = day of run (clock cannot be moved back to a fixed day of the month) |
| 10.3 | ✅ | `BillingAutoRunJobIT.monthWithARunIsLeftAlone` |
| 10.4 | ✅ | `BillingAutoRunJobIT.offMakesNothing` |
| 10.5 | ✅ | `BillingAutoRunJobIT.onlyTheCurrentMonth` |
| 10.6 | ✅ | `BillingAutoRunJobIT.oneSocietyFailsTheOtherIsBilled` |
| 11.1 | ✅ | `BillCancelIT.cancelOneKeepsTheNumberAndRegenerateGivesANewOne`; `BillScreen.test` "cancels with a reason of 5 characters or more and the version it saw"; `billing.spec.ts` |
| 11.2 | ✅ | same test (new number 3) |
| 11.3 | ✅ | `BillCancelIT.cancelMonthNeedsTheTypedMonth`; `BillsListScreen.test` "cancelling the month needs a reason and the month typed as shown"; `billing.spec.ts` (typed month, live total ₹0.00) |
| 11.4 | ✅ | `BillCancelIT.cancelledCannotBeCancelledAgainAndNothingChangesABill` |
| 11.5 | ✅ | `BillCancelIT.policyRefusal` |
| 12.1 | ✅ | `BillsQueryIT.listFiltersSummaryAndDetails`; `BillsListScreen.test` (web, 8 tests); mobile `BillsListScreen.test` (3 tests); `billing.spec.ts` S-24 |
| 12.2 | ✅ | `BillsQueryIT` details; `BillScreen.test` (web, 8 tests) and mobile `BillScreen.test` (5 tests); `billing.spec.ts` S-25 |
| 12.3 | ✅ | `billing.spec.ts`: `emulateMedia print`, no navigation and no buttons visible, `page.pdf({ format: 'A4' })` has exactly 1 page; print CSS in `globals.css`; `BillScreen.test` "prints through the browser, and the buttons are marked" |
| 12.4 | ✅ | `BillsQueryIT` runs list; `BillRunsScreen.test` "lists earlier runs"; `BillRunScreen.test` |
| 12.5 | ✅ | `FlatScreen.test` "links to the bills of this flat" and "no Bills link without BILLS_VIEW"; `billing.spec.ts` (flat page link, chip, filtered list) |
| 13.1 | ✅ | `MyBillsIT.ownerSeesAllBillsOfHisFlats...`; `MyBillsScreen.test` (web, 4) and mobile (3); `billing.spec.ts` (owner of two flats with flat filter) |
| 13.2 | ✅ | `MyBillsIT.tenantSeesBillsFromMoveInOnly`, `tenantFromMoveInOnSeesTheBill` |
| 13.3 | ✅ | details equal the committee's (`MyBillsIT.ownerSees...`); `BillScreen.test` "a resident reads the same bill from My bills" |
| 13.4 | ✅ | `MyBillsIT.anotherSocietysBillIsNotFound`, `ownerSees...` (other flat 404), `familyOnlyAndUnlinkedPeople` (403 / empty) |
| 13.5 | ✅ | `menu.test.ts`; mobile `MyBillsScreen.test` menu cases; `billing.spec.ts` (My bills in the menu for the owner, not for the family member) |
| 13.6 | ✅ | `MyBillsIT.tenantFromMoveInOnSeesTheBill` (cancelled shown); `MyBillsScreen.test` (Cancelled status); `billing.spec.ts` tenant sees only BL-102 |
| 14.1 | ✅ | `RlsInventoryIT` (9 tables), `BillingRlsIT.theAppRoleSeesOnlyTheBoundSocietysRowsInAllNineTables` |
| 14.2 | ✅ | `BillingRlsIT.anotherSocietysIdsAreNotFoundOverTheApi` |
| 14.3 | ✅ | `BillingAutoRunJobIT.noSocietyStaysBoundAfterTheJob`; `BillingSocietyStore` returns ids only (X-9) |
| 14.4 | ✅ | `BillsQueryIT.moneyIsAString` |
| 14.5 | ✅ | audit assertions in `BillingSettingsIT`, `ChargeHeadIT`, `ChargeRateIT`, `ChargeHeadFlatsIT`, `BillRunIT`/`BillingAutoRunJobIT` (actor `system`), `BillCancelIT` |
| 14.6 | ✅ | `billing.*` texts in en, hi, mr (same keys and placeholders, `translations.test.ts`, `keys.test.ts`); `loaded-texts.spec.ts` "F-004 AC-14.6: the billing pages in हिन्दी / मराठी" (no raw keys on 5 pages); screenshots `F004-hi-*`, `F004-mr-*` |
| 14.7 | ✅ | `BillingPermissionMatrixIT` (24 actions) |


Summary: **✅ 78, ⚠️ 4 (6.4, 9.5, 9.6, 10.2), ❌ 0** of 82 ACs (78 + 4 = 82 rows). The four ⚠️ have backend evidence and miss one sub-case each: 6.4 no test with a scheduled rate used in a later month (the backend cannot generate future months); 9.5 `BillRunIT.twoAtOnceMakeOneBillPerFlat` is one round of two threads, and the ten-round test is `BillingTesterIT.twoManualRunsAtOnceTenRounds` (manual against automatic is still untested); 9.6 only `TOTAL_TOO_LARGE` of the failure codes is exercised; 10.2 the clock cannot be set to a fixed day of the month. (The earlier row "6.7" was a stray row: AC-6.7 belongs to F-002.)

## 9. Next steps
Tester: run the commands in section 4, the AC table of design 10.2, concurrency probes (design 10.5, the ten-round test `BillingTesterIT.twoManualRunsAtOnceTenRounds` exists), the phone checks later. Open for later: 6.4, 9.5, 9.6, 10.2 sub-cases.
