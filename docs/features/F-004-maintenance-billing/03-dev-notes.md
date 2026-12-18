# F-004 Maintenance billing: developer notes

Status: **PARTIAL. Backend complete (T-3 to T-8, T-11 to T-14, T-17, T-20); slice 0 text/CI parts done (T-1, T-2); shared front-end partly done (T-9). Web screens, mobile screens, performance test, Playwright and the registry/end tasks are NOT done.** The F-004 status in `docs/PROJECT_PLAN.md` stays "Design done" (not "Dev done"). Nothing below is claimed done without evidence; every open row is marked ❌.

Branch `feature/F-004-maintenance-billing`, all commits pushed (last: `F-004: dev — T-9 (partial) ...`).

## 1. Task checklist
| Task | Status | Commit subject |
|---|---|---|
| T-1 Root test script, mobile timeout, README/registry text | ✅ (CI duration and `pnpm test` x3 not measured, see 8) | T-1 |
| T-2 Zip limits in `SpreadsheetReader` | ✅ | T-2 |
| T-3 V14 (RLS hardening, session seal v2) | ✅ | T-3 |
| T-4 V15 billing schema, error codes, permissions, audit actions, line-break text option, hi/mr texts | ✅ | T-4 |
| T-5 Entities, repositories, lock, calendar, financial year | ✅ | T-5 |
| T-6 `FlatBillingFacts`, society letterhead | ✅ | T-6 |
| T-7 Billing settings service and endpoints | ✅ | T-7 |
| T-8 Charge heads, rates, selected flats | ✅ | T-8 |
| T-9 Shared front-end: api, hooks, validation, `formatMonth`, OpenAPI sync | ⚠️ done: `api/billing.ts`, `api/hooks/billing.ts`, `validation/billing.ts`, `format/month.ts`, `openapi.json` + `schema.d.ts` regenerated. NOT done: menu entries (`MENU`), `billing.*` texts in en/hi/mr, `menu.test.ts` additions (the menu items are deliberately not added until the pages exist) | T-9 (partial) |
| T-10 Web set-up screens (+ `FlatPicker`) | ❌ not started | |
| T-11 Calculator, planner, preview | ✅ backend (`ChargeCalculatorTest` 5 tests, `BillRunIT.previewSavesNothing`). The separate `BillingPlannerTest` unit test planned in the design was not written; the planner is covered through `BillRunIT` | T-11/T-12 |
| T-12 `ChargeService.issue`, generate, runs list/get | ✅ (`BillRunIT`: 7 tests incl. two at once, too-large total FAILED run) | T-11/T-12 |
| T-13 Automatic run | ✅ (`BillingAutoRunJobIT`: 8 tests; guard-rail lists updated) | T-13 |
| T-14 Cancel one / month | ✅ (`BillCancelIT`: 4 tests) | T-14/T-17 |
| T-15 Web runs and preview | ❌ not started | |
| T-16 `BillingTimingIT` (2,000 flats) | ❌ not written; AC-8.4 and AC-9.8 unmeasured | |
| T-17 Bills query and My bills | ✅ (`BillsQueryIT` 2, `MyBillsIT` 5) | T-14/T-17 |
| T-18 Web bills screens | ❌ not started | |
| T-19 Mobile screens | ❌ not started | |
| T-20 Permission matrix and RLS | ✅ (`BillingPermissionMatrixIT` 4 tests over 24 actions, `BillingRlsIT` 3 tests) | T-20 |
| T-21 Browser tests (Playwright) | ❌ not started | |
| T-22 End (registry rows, ACs, runs x2, CI) | ⚠️ this file written; ``FEATURE_REGISTRY.md` billing rows added (backend + shared); Playwright x2 and CI not run | |

## 2. Files created / changed
**Backend** (`backend/src/main/java/com/hsp/billing/...` unless noted)
- `entity/*` (9 entities, 9 enums), `repository/*` (9), `service/`: `BillingLock`, `BillingCalendar`, `FinancialYear`, `BillingSettingsService`, `ChargeRules`, `ChargeHeadService`, `ChargeCalculator`, `BillDraft`, `BillingPlanner`, `ChargeService`, `BillRunService`, `BillingFailure`, `BillRunOutcome`, `BillingAutoRun`, `BillingAutoRunJob`, `BillCancellationPolicy`, `BillCancelService`, `BillQueryService`, `MyBillsService`, `BillMapper`; `store/BillingSocietyStore`; `controller/`: `BillingSettingsController`, `ChargeHeadController`, `BillRunController`, `BillController`, `MyBillController`; `dto/*` (about 40 records).
- `com.hsp.flat.service.FlatBillingFacts`, `com.hsp.society.dto.Letterhead`, `SocietyService.letterhead`.
- `db/migration/V14__rls_hardening_and_session_seal.sql`, `V15__billing.sql` (copied from design 4.2, 4.3), `application-test.yml` (`hsp.billing.auto-run-enabled: false`).
- Slice 0: `SpreadsheetReader`, `SessionService`, `SessionStore`, `SessionAuthenticator`, `AccessDirectory`, `DatabaseRoleCheck`, `LoginCodeService`, `ErrorCode` (+12), `ConstraintErrors`, `Permission`/`RolePermissions`, `AuditAction`, `SafeText`/`TextRules` (line breaks), `messages*.properties`.
- Tests: `ChargeRulesTest`, `ChargeCalculatorTest`, `ChargeHeadIT`, `ChargeRateIT`, `ChargeHeadFlatsIT`, `BillRunIT`, `BillingAutoRunJobIT`, `BillCancelIT`, `BillsQueryIT`, `MyBillsIT`, `BillingPermissionMatrixIT`, `BillingRlsIT`, `BillingSettingsIT`, `BillingEntitiesIT`, `FlatBillingFactsIT`, `FinancialYearTest`, `BillingCalendarTest`, `SessionSealCoverageIT`, `SpreadsheetLimitsTest`; helpers `BillingApi`, `BillsApiSupport`, `BillingTestData`; changed `RlsSecurityTesterIT`, `NarrowPathsEdgeCasesIT`, `RlsInventoryIT`, `PlatformTablesRlsIT`, `HealthAndFlywayIT`, `GuardRails`, `TestLogin`.

**Shared** (`packages/shared`): `api/billing.ts`, `api/hooks/billing.ts`, `validation/billing.ts` (+test), `format/month.ts` (+test), `api/openapi.json`, `api/schema.d.ts`, locale texts for the new error and validation keys (en, hi, mr), `validation/text.ts` (`allowLineBreaks`).
**Web / mobile:** nothing yet.

## 3. Reuse
Reused: `AdvisoryLock` (inside `BillingLock`), `AuditLog`, `CallerCheck`, `LinkQueryService.occupancy` through `FlatBillingFacts`, `HspRepository`, `PageQuery`/`PageResponse`, `AbstractPermissionMatrixIT`, `TestLogin`, `OwnerJdbc`, `MutableClock`, `SafeText`. New reusable pieces: `ChargeService.issue` (only writer of bills and numbers, ADR-013), `BillCancellationPolicy` extension point, `FlatBillingFacts`, `BillingSocietyStore` pattern, `formatMonth` / `addMonths` / `currentMonthIst`, `checkRate`. **Registry updated: YES for the backend and shared pieces (section "F-004 billing"); the web `FlatPicker` and screens are not built**.

## 4. How to run
```
cd backend; ./mvnw.cmd -B verify                                   # Git Bash on Windows (./mvnw fails with MAVEN_HOME)
./mvnw.cmd -B verify -Dtest=none -Dit.test='Billing*IT,Bill*IT,Charge*IT,MyBillsIT,FlatBillingFactsIT,SessionSealCoverageIT,RlsSecurityTesterIT,RlsInventoryIT' -Dsurefire.failIfNoSpecifiedTests=false
pnpm --filter @hsp/shared test
pnpm api:sync                                                       # regenerates openapi.json and schema.d.ts
```
Test data: every IT creates its own societies through `TestLogin` and the API; no seed file. Automatic run is off in tests; `BillingAutoRunJobIT` calls `job.runOnce()`.

## 5. Build and test results
| Run | Result |
|---|---|
| Backend baseline at branch start (`./mvnw.cmd -B verify`) | 336 unit (2 skipped) + 539 IT (1 skipped), BUILD SUCCESS, 6:25 min |
| Backend full run after T-20 | **367 unit, 0 failed; 606 IT, 0 failed, 1 skipped; BUILD SUCCESS, 4:50 min** (log of the run, local machine) |
| `pnpm --filter @hsp/shared test` after T-9 | 34 files, 389 tests, all passed |
| Shared `tsc --noEmit` after `api:sync` | clean |
| Prettier on the new shared files | applied (`--write`) |
| Root `pnpm test` x3, web build, mobile export, lint, Playwright x2, CI | **NOT run** |

## 6. Deviations from the design
1. GuardRails lists (`DIRECT_SQL_ALLOWED` for `BillingSocietyStore`, narrow-path caller line, `SOCIETY_CONTEXT_ALLOWED` for `BillingAutoRunJob`) were added in T-13 with the classes, not in T-4: the "listed classes must exist" rule would have failed earlier. `SqlNameRules` already had its line from T-4.
2. `BillQueryService` takes the live total with `findBy(spec, q -> q.project("total").all())` (a second query with the same filters) instead of a hand-written aggregate; fine for the demo size, not measured at 2,000 bills (T-16 missing).
3. `HspException.with(name, null)` throws (`Map.copyOf`), so optional properties such as `flatLabel` are omitted when null.
4. `validation.max` is used as the generic message for bill day / due days in the shared zod schema (the backend uses `validation.min` / `validation.max`); no dedicated key.
5. Planned test classes that I did not create separately: `BillingPlannerTest`, `BillPreviewIT`, `BillRunConcurrencyIT` (2 scenarios x 10 rounds), `BillRunFailureIT`. Their cases are covered in `BillRunIT` (one concurrency round with two threads; the too-large-total failure); the ten-round concurrency and the number-limit failure (`BILL_NUMBER_LIMIT`) are untested.

## 7. Known limitations / least sure about
- The whole front-end of F-004 does not exist (web, mobile, menu, billing texts). The API is usable (OpenAPI contract in `packages/shared/api/openapi.json`).
- No performance measurement (AC-8.4, AC-9.8). The planner uses bulk reads, but 2,000 flats were never run.
- Concurrency: only one pair of simultaneous manual runs is tested; the manual-vs-automatic and cancel-vs-generate races rely on the one per-society billing lock (`BillingLock`) and were not tested.
- `BILL_NUMBER_LIMIT` and `INTERNAL_ERROR` run failures are not exercised by a test.
- B-004 line (rate limit of the three admin file endpoints, design D-8) was not added to `docs/PROJECT_PLAN.md`.
- The CI `frontend` duration (AC-1.2) and `pnpm test` x3 (AC-1.1) were not measured.

## 8. Self-verification of the 82 acceptance criteria
Legend: ✅ backend/test evidence exists; ⚠️ partly (backend done, screen part missing); ❌ not done.

| AC | Status | Evidence |
|---|---|---|
| 1.1 | ⚠️ | root `package.json` script changed (T-1); `pnpm test` x3 not run |
| 1.2 | ❌ | CI not run |
| 1.3 | ✅ | `FEATURE_REGISTRY.md` rows added in T-1 (HmacHasher, seals); billing rows still to add |
| 1.4 | ✅ | `README.md` "CI" and "Prerequisites" text (T-1) |
| 1.5 | ✅ | `web/README.md` (T-1) |
| 2.1 | ✅ | `SpreadsheetLimitsTest`, `SecurityImportExportIT.zipBombIsAnswered400AndTheApiStaysUp` |
| 2.2 | ✅ | `SpreadsheetLimitsTest` (largest valid file); `FlatImportTimingIT` (not re-run for heap notes) |
| 2.3 | ✅ | `SpreadsheetManySheetsSecTest`, `SpreadsheetManyRowsSecTest` now active |
| 2.4 | ✅ | checks only in `SpreadsheetReader.read` |
| 2.5 | ❌ | B-004 line not added to `PROJECT_PLAN.md` |
| 3.1 | ✅ | `RlsSecurityTesterIT.sec3_...`, `NarrowPathsEdgeCasesIT` |
| 3.2 | ✅ | `RlsSecurityTesterIT.sec4_...` |
| 3.3 | ✅ | `RlsSecurityTesterIT.sec6_...` (`DatabaseRoleCheck`) |
| 3.4 | ✅ | `SessionSealCoverageIT` (5 tests), README release note |
| 3.5 | ⚠️ | V14 is new, full backend suite green; Playwright x2 not run |
| 3.6 | ✅ | `RlsSecurityTesterIT.knownGap_sec5_...` unchanged and green |
| 4.1 | ⚠️ | `BillingSettingsIT.defaultsWhenNeverSaved`; screen missing |
| 4.2 | ✅ | `BillingSettingsIT.saveWritesAuditWithOldAndNew` |
| 4.3 | ⚠️ | `BillingSettingsIT.fieldErrorsLeaveTheRowUnchanged` (6 cases); shared zod `billingSettingsSchema` + test; screen missing |
| 4.4 | ✅ | `BillingSettingsIT` (first month locked once bills exist) |
| 4.5 | ✅ | `BillingSettingsIT` (auto On needs month and active head) |
| 4.6 | ✅ | `BillingSettingsIT` (stale version) |
| 4.7 | ⚠️ | `BillingPermissionMatrixIT` (6 roles, unions, 401, invited admin); `menu.test.ts` and screen "no access" missing |
| 5.1 | ⚠️ | `ChargeHeadIT.listInDisplayOrderWithRates`; screen missing |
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
| 6.7 | ⚠️ | see requirements text; month window ±24 months tested in `ChargeRateIT.historyAndRateOfAMonth` |
| 7.1 | ⚠️ | `ChargeHeadFlatsIT.addWithUnitsRemoveAndChangeAreAudited`; `FlatPicker` missing |
| 7.2 | ✅ | `ChargeHeadFlatsIT.addWithUnitsRemoveAndChangeAreAudited` (audit rows) |
| 7.3 | ⚠️ | `FlatBillingFactsIT` (occupancy); no billing test with a rented-only head line |
| 7.4 | ✅ | `ChargeHeadFlatsIT.deletedFlatDisappearsAndStaysUntouchedOnSave` |
| 8.1 | ⚠️ | `BillRunIT.previewSavesNothing`; web preview missing |
| 8.2 | ✅ | `BillRunIT.generateNumbersGaplessAndSecondRunMakesNothingNew` (already-billed counted, not re-billed) |
| 8.3 | ✅ | `BillRunIT.aFlatWithNothingToChargeIsSkippedAndListed` |
| 8.4 | ❌ | `BillingTimingIT` not written |
| 9.1 | ⚠️ | `BillRunIT.generateNumbers...`; web generate missing |
| 9.2 | ⚠️ | bill copies area, basis, note (`BillsQueryIT.listFiltersSummaryAndDetails`); no test that a later area change leaves a bill unchanged |
| 9.3 | ✅ | `BillRunIT.generateNumbersGaplessAndSecondRunMakesNothingNew` |
| 9.4 | ✅ | `BillRunIT.notReadyAndWrongMonth` |
| 9.5 | ⚠️ | `BillRunIT.twoAtOnceMakeOneBillPerFlat` (one round, not 2 x 10) |
| 9.6 | ⚠️ | `BillRunIT.aTooLargeTotalFailsTheWholeRunAndIsRecorded` (TOTAL_TOO_LARGE); other failure codes untested |
| 9.7 | ✅ | `ChargeCalculatorTest`, `BillRunIT` amounts |
| 9.8 | ❌ | `BillingTimingIT` not written |
| 10.1 | ✅ | `BillingAutoRunJobIT.generatesOnTheBillDayAsSystem` |
| 10.2 | ⚠️ | `BillingAutoRunJobIT.catchUpLaterInTheMonth` only checks bill date = day of run (clock cannot be moved back to a fixed day of the month) |
| 10.3 | ✅ | `BillingAutoRunJobIT.monthWithARunIsLeftAlone` |
| 10.4 | ✅ | `BillingAutoRunJobIT.offMakesNothing` |
| 10.5 | ✅ | `BillingAutoRunJobIT.onlyTheCurrentMonth` |
| 10.6 | ✅ | `BillingAutoRunJobIT.oneSocietyFailsTheOtherIsBilled` |
| 11.1 | ⚠️ | `BillCancelIT.cancelOneKeepsTheNumberAndRegenerateGivesANewOne`; screen missing |
| 11.2 | ✅ | same test (new number 3) |
| 11.3 | ⚠️ | `BillCancelIT.cancelMonthNeedsTheTypedMonth`; dialog missing |
| 11.4 | ✅ | `BillCancelIT.cancelledCannotBeCancelledAgainAndNothingChangesABill` |
| 11.5 | ✅ | `BillCancelIT.policyRefusal` |
| 12.1 | ⚠️ | `BillsQueryIT.listFiltersSummaryAndDetails`; web and mobile lists missing |
| 12.2 | ⚠️ | `BillsQueryIT` details; screens missing |
| 12.3 | ❌ | print CSS / A4 test not done |
| 12.4 | ⚠️ | `BillsQueryIT` runs list; screen missing |
| 12.5 | ❌ | flat page "Bills" link not done |
| 13.1 | ⚠️ | `MyBillsIT.ownerSeesAllBillsOfHisFlats...`; screens missing |
| 13.2 | ✅ | `MyBillsIT.tenantSeesBillsFromMoveInOnly`, `tenantFromMoveInOnSeesTheBill` |
| 13.3 | ✅ | details equal the committee's (`MyBillsIT.ownerSees...` compares the JSON) |
| 13.4 | ✅ | `MyBillsIT.anotherSocietysBillIsNotFound`, `ownerSees...` (other flat 404), `familyOnlyAndUnlinkedPeople` (403 / empty) |
| 13.5 | ❌ | menu entries and screens not done |
| 13.6 | ⚠️ | `MyBillsIT.tenantFromMoveInOnSeesTheBill` (cancelled shown); screens missing |
| 14.1 | ✅ | `RlsInventoryIT` (9 tables), `BillingRlsIT.theAppRoleSeesOnlyTheBoundSocietysRowsInAllNineTables` |
| 14.2 | ✅ | `BillingRlsIT.anotherSocietysIdsAreNotFoundOverTheApi` |
| 14.3 | ✅ | `BillingAutoRunJobIT.noSocietyStaysBoundAfterTheJob`; `BillingSocietyStore` returns ids only (X-9) |
| 14.4 | ✅ | `BillsQueryIT.moneyIsAString` |
| 14.5 | ✅ | audit assertions in `BillingSettingsIT`, `ChargeHeadIT`, `ChargeRateIT`, `ChargeHeadFlatsIT`, `BillRunIT`/`BillingAutoRunJobIT` (actor `system`), `BillCancelIT` |
| 14.6 | ⚠️ | error and validation texts in en/hi/mr (T-4, `translations.test.ts`); `billing.*` screen texts not written |
| 14.7 | ✅ | `BillingPermissionMatrixIT` (24 actions) |

Summary: **✅ 52, ⚠️ 24, ❌ 7** of the 83 rows in the table (the ⚠️ rows have backend evidence and miss only the screens or one sub-case). The task asked for every AC ✅; that is NOT achieved.

## 9. Next steps for whoever continues
1. T-10, T-15, T-18 (web), T-19 (mobile), `billing.*` texts in en/hi/mr, menu entries + `menu.test.ts`.
2. T-16 `BillingTimingIT`; planner unit test; ten-round concurrency test; `BILL_NUMBER_LIMIT` test.
3. T-21 Playwright (`seed-billing.sql`, specs, `reset.sql`), twice on new databases with the backend as `hsp_app`.
4. T-22: registry rows, B-004 line, `pnpm test` x3, CI check, set status "Dev done".
