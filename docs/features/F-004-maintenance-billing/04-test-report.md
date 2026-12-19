# F-004 Maintenance billing: Test report
**Author:** tester · **Date:** 2026-12-19 · **Build/commit:** `b2656e1` (dev head) plus the new tester file `BillingTesterIT.java` · **Round:** 1

## Verdict: PASS WITH MINOR ISSUES
No Critical or Major defect. All 82 ACs are verified. Four ACs the developer marked partly covered are now covered by new tests (6.4, 9.5, 10.2 fully; 9.6 with one residual gap, BUG-3). Two Minor findings and two observations (section 2, 5). Web, shared, backend and browser suites are green; the mobile screens are tested with jest-expo only (no phone, DC-8 stays with the product owner).

## 0. The AC count, settled
- `01-requirements.md` contains **82 acceptance criteria** (US-1 to US-14; the header says 82). A grep for `AC-n.m` finds 83 distinct strings, but `AC-6.7` is only a mention of **F-002 AC-6.7** inside AC-4.6 and BR-18; it is not an F-004 criterion.
- I diffed the id list of the requirements (minus AC-6.7) against the 82 rows of `03-dev-notes.md` section 8: **identical, no id missing, none extra**. The earlier 83-row table had the stray "6.7" row, already removed. Design 10.2 also lists the same 82.
- Dev summary "81 ✅, 4 ⚠️, 0 ❌ of 82" does not add up (81 + 4 = 85). The table has 78 ✅ and 4 ⚠️ (6.4, 9.5, 9.6, 10.2). This is a counting slip in the notes, not a coverage gap (BUG-2, Minor, documentation).
- My result: 82 of 82 verified; 81 ✅ and one ⚠️ accepted (9.6, residual in BUG-3).

## 1. AC coverage
Test cases are named `TC-<AC>-<n>`; a test class name stands for the cases inside it. "Run" = executed by me in this round (full backend ×2, `pnpm test` ×3, Playwright ×2). New tester tests are `BillingTesterIT` (BT).

| AC | Test cases | Type | Result | Evidence |
|---|---|---|---|---|
| 1.1 | TC-1.1-1 `pnpm test` from the root ×3 | unit | ✅ | 3 runs green (74, 63, ~65 s): shared 398, web 201, mobile 140 |
| 1.2 | TC-1.2-1 CI of the last commit | CI | ✅ | `gh run`: 50415699031 success (7m46s) on `b2656e1` |
| 1.3 | TC-1.3-1 registry review | review | ✅ | 23 F-004 lines in `FEATURE_REGISTRY.md` (the dev table text "billing rows still to add" is stale, BUG-2) |
| 1.4 | TC-1.4-1 README review | review | ✅ | `README.md` "CI" (line 188) and prerequisites; F-004 release note line 124 |
| 1.5 | TC-1.5-1 web README | review | ✅ | `web/README.md` browser tests section; I followed it twice (two small corrections, section 5) |
| 2.1 | TC-2.1-1 zip bomb, limits | API/unit | ✅ | `SpreadsheetLimitsTest`, `SecurityImportExportIT.zipBombIsAnswered400AndTheApiStaysUp` (full run) |
| 2.2 | TC-2.2-1 largest valid file | unit | ✅ | `SpreadsheetLimitsTest`, `FlatImportTimingIT` (full run) |
| 2.3 | TC-2.3-1 many sheets, many rows | unit | ✅ | `SpreadsheetManySheetsSecTest`, `SpreadsheetManyRowsSecTest` run in the normal build |
| 2.4 | TC-2.4-1 single check point | review | ✅ | checks only in `SpreadsheetReader.read` |
| 2.5 | TC-2.5-1 B-004 line | review | ✅ | `PROJECT_PLAN.md` B-004 names `/flat-imports` and `/error-file` rate limit |
| 3.1 | TC-3.1-1 | API | ✅ | `RlsSecurityTesterIT.sec3_...`, `NarrowPathsEdgeCasesIT` (run) |
| 3.2 | TC-3.2-1, TC-3.2-2 (probe) | API + psql | ✅ | `sec4_...`; probe: `mobiles_in_use` with 1,001 numbers as `hsp_app` is refused ("at most 1000 numbers per call") |
| 3.3 | TC-3.3-1, TC-3.3-2 (probe) | API + manual | ✅ | `sec6_...`; probe: `alter role hsp_app set statement_timeout='1s'`, the jar refuses to start with the message "has persistent settings of its own"; `reset all`, starts again |
| 3.4 | TC-3.4-1 | API | ✅ | `SessionSealCoverageIT` (5 tests, run); README note (AC-3.4 / B-032) |
| 3.5 | TC-3.5-1 | E2E | ✅ | V14 applied on two new DBs; Playwright 77/77 twice, backend as `hsp_app` |
| 3.6 | TC-3.6-1 | API | ✅ | `knownGap_sec5_...` unchanged and green |
| 4.1 | TC-4.1-1 defaults; -2 screen | API/unit/E2E | ✅ | `BillingSettingsIT.defaultsWhenNeverSaved`, `BillingSettingsScreen.test`, `billing.spec.ts` S-19 |
| 4.2 | TC-4.2-1 | API | ✅ | `BillingSettingsIT.saveWritesAuditWithOldAndNew` |
| 4.3 | TC-4.3-1..6 field errors | API/unit | ✅ | `BillingSettingsIT.fieldErrorsLeaveTheRowUnchanged` (6 cases), screen test "bill day of 29", shared schema test |
| 4.4 | TC-4.4-1 | API | ✅ | `BillingSettingsIT` first month locked once bills exist |
| 4.5 | TC-4.5-1 | API | ✅ | `BillingSettingsIT` auto On needs month and active head |
| 4.6 | TC-4.6-1 | API | ✅ | `BillingSettingsIT` stale version |
| 4.7 | TC-4.7-1 (6 roles), -2 menu, -3 UI | API/unit/E2E | ✅ | `BillingPermissionMatrixIT`, `menu.test.ts`, `BillingGuards.test.tsx`, `billing.spec.ts` family member forbidden |
| 5.1 | TC-5.1-1 | API/unit/E2E | ✅ | `ChargeHeadIT.listInDisplayOrderWithRates`, `ChargeHeadsScreen.test`, S-20 |
| 5.2 | TC-5.2-1 | API | ✅ | `ChargeHeadIT.createStartsAtFirstOpenMonth` |
| 5.3 | TC-5.3-1 | API | ✅ | `ChargeHeadIT.duplicateNameIgnoringCaseAlsoInactive` |
| 5.4 | TC-5.4-1 | unit/API | ✅ | `ChargeRulesTest`, `ChargeHeadIT.atLeastOneRate` |
| 5.5 | TC-5.5-1 | unit/API | ✅ | `ChargeRulesTest`, `ChargeHeadIT.perUnitNeedsSelectedFlats` |
| 5.6 | TC-5.6-1 | API | ✅ | `ChargeHeadIT.deactivateActivate`; inactive head not billed: BT `afterAFailedRunTheSameMonthCanBeRunAgainFromNumberOne` (10 heads deactivated, run makes one line) |
| 5.7 | TC-5.7-1 | API | ✅ | `ChargeHeadIT.deleteUnusedAndRefuseUsed` |
| 5.8 | TC-5.8-1 | API | ✅ | `ChargeHeadIT.methodLockedNameFree`, `methodChangeOfAnUnusedHeadReplacesTheRate` |
| 5.9 | TC-5.9-1 | API | ✅ | `BillRunIT.previewSavesNothing` (order), `BillsQueryIT` |
| 5.10 | TC-5.10-1 | API | ✅ | `ChargeHeadIT.thirtyActiveHeadsAtMost` |
| 6.1 | TC-6.1-1 | API | ✅ | `ChargeRateIT.historyAndRateOfAMonth` |
| 6.2 | TC-6.2-1 | API | ✅ | `ChargeRateIT.rateForABilledMonthIsRefused` |
| 6.3 | TC-6.3-1 | API | ✅ | `ChargeRateIT.removeScheduledRateAndNotTheLastOne` |
| 6.4 | TC-6.4-1 scheduled rate in a later month | API + clock | ✅ (was ⚠️) | NEW BT `aScheduledRateIsUsedWhenItsMonthComes`: rate 4.00 scheduled for next month; preview of this month shows 2.75; clock moved to the 5th of next month, the automatic run bills that month at 4.00 (total = area × 4.00, billing month = next month). Green ×3 |
| 7.1 | TC-7.1-1 | API/unit/E2E | ✅ | `ChargeHeadFlatsIT`, `FlatPicker.test`, `ChargeHeadScreen.test`, `billing.spec.ts` |
| 7.2 | TC-7.2-1 | API | ✅ | `ChargeHeadFlatsIT` audit rows |
| 7.3 | TC-7.3-1 | API/E2E | ✅ | `FlatBillingFactsIT`; E2E rented BL-102 ₹3,275.00 with the non-occupancy line, owner-occupied BL-101 ₹3,837.50 without |
| 7.4 | TC-7.4-1 | API | ✅ | `ChargeHeadFlatsIT.deletedFlatDisappearsAndStaysUntouchedOnSave` |
| 8.1 | TC-8.1-1 | API/unit/E2E | ✅ | `BillRunIT.previewSavesNothing` (nothing saved, month +3 refused), `BillRunsScreen.test`, S-22 |
| 8.2 | TC-8.2-1 | API | ✅ | `BillRunIT.generateNumbersGaplessAndSecondRunMakesNothingNew` |
| 8.3 | TC-8.3-1 | API | ✅ | `BillRunIT.aFlatWithNothingToChargeIsSkippedAndListed` |
| 8.4 | TC-8.4-1 | perf | ✅ | `BillingTimingIT` (run by me): preview 4,281 ms for 2,000 flats (limit 30 s) |
| 9.1 | TC-9.1-1 | API/E2E | ✅ | `BillRunIT`, `billing.spec.ts` 4 bills numbered `<fy>/000001..4` |
| 9.2 | TC-9.2-1 | API | ✅ | `BillRunIT.aLaterChangeOfAreaHeadNameOrRateLeavesTheBillAsItWas` (whole JSON identical) |
| 9.3 | TC-9.3-1 | API | ✅ | `BillRunIT.generateNumbersGapless...` |
| 9.4 | TC-9.4-1..3 not ready, next month, last month | API | ✅ | `BillRunIT.notReadyAndWrongMonth` (409 `BILLING_NOT_READY`, 400 `BILL_MONTH_NOT_ALLOWED`, no run row) |
| 9.5 | TC-9.5-1 two manual runs ×10 rounds; -2 manual vs automatic ×10 rounds | API, concurrent | ✅ (was ⚠️) | NEW BT `twoManualRunsAtOnceTenRounds` (latch start; each round: one 201, other 201 or 409; exactly 3 live bills, 3 distinct flats, numbers 1,2,3 without gap) and `aManualRunAgainstTheAutomaticRunTenRounds` (2 bills, numbers 1,2). Both green in 3 separate Maven runs, plus `BillRunIT.twoAtOnceMakeOneBillPerFlat` ×3 and in 2 full runs: 0 failures in 70 rounds |
| 9.6 | TC-9.6-1 total too large; -2 number not used; -3 run again | API | ✅ partial (accepted) | `BillRunIT.aTooLargeTotalFailsTheWholeRunAndIsRecorded`; NEW BT `afterAFailedRunTheSameMonthCanBeRunAgainFromNumberOne`: a failed run saves no bill, `bill_sequence.last_number` stays 0, after fixing the heads the same month runs again and gets number 1 (FAILED + DONE run rows). Other codes (`BILL_NUMBER_LIMIT`, `CONCURRENT_CHANGE`, `INTERNAL_ERROR`, `NO_*`) are not reachable through the API without fault injection: BUG-3 (Minor) |
| 9.7 | TC-9.7-1 rounding | unit/API | ✅ | `ChargeCalculatorTest`, `BillRunIT` amounts (850 × 2.75 = 2,337.50) |
| 9.8 | TC-9.8-1 | perf | ✅ | `BillingTimingIT`: generate 11,850 ms for 2,000 flats (limit 60 s), 2,000 bills, numbers gapless |
| 10.1 | TC-10.1-1 | API | ✅ | `BillingAutoRunJobIT.generatesOnTheBillDayAsSystem` |
| 10.2 | TC-10.2-1 fixed day | API + clock | ✅ (was ⚠️) | NEW BT `catchUpOnAFixedDayOfTheMonth`: bill day 10; clock on the 9th of next month gives NOT_DUE with 0 bills; moved to the 15th gives DONE with bill date = the 15th (not the 10th); a second check gives ALREADY_RUN and still 1 bill |
| 10.3 | TC-10.3-1 | API | ✅ | `BillingAutoRunJobIT.monthWithARunIsLeftAlone` |
| 10.4 | TC-10.4-1 | API | ✅ | `BillingAutoRunJobIT.offMakesNothing` |
| 10.5 | TC-10.5-1 | API | ✅ | `BillingAutoRunJobIT.onlyTheCurrentMonth` |
| 10.6 | TC-10.6-1 | API | ✅ | `BillingAutoRunJobIT.oneSocietyFailsTheOtherIsBilled` |
| 11.1 | TC-11.1-1 | API/unit/E2E | ✅ | `BillCancelIT.cancelOneKeepsTheNumberAndRegenerateGivesANewOne`, `BillScreen.test`, `billing.spec.ts` |
| 11.2 | TC-11.2-1 | API/E2E | ✅ | same test (new number 3), E2E new number `/000005` |
| 11.3 | TC-11.3-1 | API/unit/E2E | ✅ | `BillCancelIT.cancelMonthNeedsTheTypedMonth`, `BillsListScreen.test`, E2E typed month, live total ₹0.00 |
| 11.4 | TC-11.4-1 | API | ✅ | `BillCancelIT.cancelledCannotBeCancelledAgainAndNothingChangesABill` |
| 11.5 | TC-11.5-1 | API | ✅ | `BillCancelIT.policyRefusal` |
| 12.1 | TC-12.1-1 | API/unit/E2E | ✅ | `BillsQueryIT.listFiltersSummaryAndDetails`, web and mobile `BillsListScreen.test`, S-24 |
| 12.2 | TC-12.2-1 | API/unit/E2E | ✅ | `BillsQueryIT`, web and mobile `BillScreen.test`, S-25 |
| 12.3 | TC-12.3-1 print one A4 page | E2E | ✅ | `billing.spec.ts` print test: no menu, no buttons, PDF has exactly 1 page (green ×2) |
| 12.4 | TC-12.4-1 | API/unit | ✅ | `BillsQueryIT` runs list, `BillRunsScreen.test`, `BillRunScreen.test` |
| 12.5 | TC-12.5-1 | unit/E2E | ✅ | `FlatScreen.test`, `billing.spec.ts` flat page link and filtered list |
| 13.1 | TC-13.1-1 | API/unit/E2E | ✅ | `MyBillsIT.ownerSeesAllBillsOfHisFlats...`, web and mobile `MyBillsScreen.test`, E2E owner of two flats |
| 13.2 | TC-13.2-1 | API | ✅ | `MyBillsIT.tenantSeesBillsFromMoveInOnly`, `tenantFromMoveInOnSeesTheBill` |
| 13.3 | TC-13.3-1 | API/unit | ✅ | `MyBillsIT`, `BillScreen.test` (resident view equals committee view) |
| 13.4 | TC-13.4-1 other flat; -2 other society; -3 family only | API | ✅ | `MyBillsIT.anotherSocietysBillIsNotFound`, other flat 404, `familyOnlyAndUnlinkedPeople` (403 / empty) |
| 13.5 | TC-13.5-1 | unit/E2E | ✅ | `menu.test.ts`, mobile menu cases, E2E owner sees "My bills", family member does not |
| 13.6 | TC-13.6-1 | API/E2E | ✅ | `MyBillsIT.tenantFromMoveInOnSeesTheBill` (cancelled shown), E2E tenant sees only BL-102 |
| 14.1 | TC-14.1-1 + psql probe | API + psql | ✅ | `RlsInventoryIT` (9 tables), `BillingRlsIT`; probe as `hsp_app`: unbound `count(*)` of `bill` and `charge_head` = 0; insert of another society's row refused by RLS; `hsp_app` is not superuser and has no bypassrls |
| 14.2 | TC-14.2-1 | API | ✅ | `BillingRlsIT.anotherSocietysIdsAreNotFoundOverTheApi` |
| 14.3 | TC-14.3-1 + probe | API + psql | ✅ | `BillingAutoRunJobIT.noSocietyStaysBoundAfterTheJob`; probe: `societies_with_auto_billing()` returns one `id` column only |
| 14.4 | TC-14.4-1 money as string | API | ✅ | `BillsQueryIT.moneyIsAString`; all my API assertions read `"2337.50"` style strings |
| 14.5 | TC-14.5-1 | API | ✅ | audit assertions in the settings, head, rate, flats, run (actor `system`) and cancel ITs |
| 14.6 | TC-14.6-1 | unit/E2E | ✅ | `translations.test.ts`, `keys.test.ts`, `loaded-texts.spec.ts` (hi and mr, 5 pages, no raw keys); screenshots `F004-hi-*`, `F004-mr-*` present (20 files) |
| 14.7 | TC-14.7-1 | API | ✅ | `BillingPermissionMatrixIT` (24 actions, 6 roles) |

## 2. Defects
| ID | Severity | Title | Steps | Expected | Actual | Location |
|---|---|---|---|---|---|---|
| BUG-1 | Minor | Random test mobile can collide (known flake) | `TestLogin.randomMobile()` draws 9 digits at random (1e9 values) inside one shared test database that holds thousands of numbers after `BillingTimingIT` etc. | A test never fails by chance (Phase 0 rule: a test that fails once is a defect) | Dev saw `SecuritySliceBIT` fail once with a duplicate mobile (birthday effect, about n²/2e9, around 1 % per run at 5,000 numbers). It did **not** recur in my 2 full runs and 5 targeted runs, so I could not reproduce it. Dev's change (timing test numbers moved to `+916…`) lowers but does not remove the risk | `backend/src/test/java/com/hsp/common/testsupport/TestLogin.java:58` (also `MemberPersistenceIT:45`). Suggested fix: draw from an `AtomicLong` counter seeded randomly, or retry on duplicate. Backlog |
| BUG-2 | Minor | Dev notes numbers are inconsistent | Read `03-dev-notes.md` | One AC count (82) and no stale text | Summary line "81 ✅, 4 ⚠️" adds to 85 (the table has 78 ✅ and 4 ⚠️); row 1.3 says "billing rows still to add" while 23 F-004 registry lines exist; section 7 and 9 still say ten-round concurrency is untested (now covered by BT) | `03-dev-notes.md` section 7, 8 summary, row 1.3. Documentation only, no code impact |
| BUG-3 | Minor | AC-9.6 failure codes mostly untested | A run can fail with `NO_FIRST_BILLING_MONTH`, `NO_ACTIVE_HEAD`, `CONCURRENT_CHANGE`, `BILL_NUMBER_LIMIT`, `INTERNAL_ERROR` | Each stops the whole run with nothing saved, as `TOTAL_TOO_LARGE` does | Only `TOTAL_TOO_LARGE` is exercised. The first two are caught earlier as 409 `BILLING_NOT_READY` (tested); the others need fault injection or 999,999 bills. The guarantee is one transaction per run (`BillRunService` / `BillingFailure` rolls back), which I read and which the tested case proves end to end (no bill, no number used, re-run works) | `BillRunService.java:143-182`, `ChargeService.java:59,103`. Backlog: one unit test that makes the repository throw and asserts rollback |

No Critical, no Major. By the blocking rule the verdict is not FAIL.

## 3. Automated tests added
- `backend/src/test/java/com/hsp/billing/BillingTesterIT.java` (5 tests, uses only the API, `BillingAutoRunJob.runOnce()` and `MutableClock`):
  `aScheduledRateIsUsedWhenItsMonthComes` (AC-6.4), `catchUpOnAFixedDayOfTheMonth` (AC-10.2), `twoManualRunsAtOnceTenRounds` and `aManualRunAgainstTheAutomaticRunTenRounds` (AC-9.5), `afterAFailedRunTheSameMonthCanBeRunAgainFromNumberOne` (AC-9.6).
- No dev test was changed or weakened. The browser tests (`web/e2e/billing.spec.ts`, `loaded-texts.spec.ts`) already cover the main web flows; I added no Playwright or Maestro file (Maestro runs at phase end, ADR-011).
- Name note: design 10.2 plans `BillRunConcurrencyIT`, `BillRunFailureIT`, `my-bills.spec.ts`. The developer folded them into `BillRunIT` and `billing.spec.ts` (dev deviations 1 and 3). Design 10.5 "run `BillRunConcurrencyIT` 3 times" was done as `BillingTesterIT` + `BillRunIT` ×3.

## 4. Regression
| Suite | Run | Passed | Failed |
|---|---|---|---|
| Backend `mvn verify`, full | 1 (4:57 min) | 367 unit + 608 IT (1 skipped, `PeopleTesterIT`) | 0 |
| Backend `mvn verify`, full, with `BillingTesterIT` | 2 (5:15 min) | 367 unit + 613 IT (1 skipped) | 0 |
| `BillingTesterIT` alone / with `BillRunIT` | 3 runs | 5/5 (3×); `BillRunIT` 8/8 (2×) | 0 |
| `BillingTimingIT` (inside the full runs) | 2 | preview 4,281 ms, generate 11,850 ms, 2,000 flats | 0 |
| `pnpm test` from the root | 3 | shared 398, web 201, mobile 140 (each run) | 0 |
| `pnpm --filter @hsp/web build`, `pnpm --filter @hsp/mobile export` | 1 each | build ok, export ok (Android and iOS bundles; the dev had not run it) | 0 |
| Playwright 77 tests, new database `hsp_f004_t1`, backend jar as `hsp_app`, local profile, web production build | 1 (6.2 min) | 77 | 0 |
| Playwright 77 tests, new database `hsp_f004_t2`, same set-up | 2 (6.2 min) | 77 | 0 |
| CI (GitHub) on `b2656e1` | run 50415699031 | 3 jobs green | 0 |
| Reused features (F-001 to F-003: login, flats, people, import, RLS) | inside the runs above (72 older browser tests, all old ITs) | all | 0 |
| Design 10.5 probes | RLS as `hsp_app` (count 0, narrow functions, 1,001 numbers refused, `statement_timeout` start refusal, bypassrls false), concurrency ×3 | all as designed | 0 |

## 5. Notes / observations
- **Concurrency in browser (two tabs):** not run. The same race is covered at API level (20 rounds, 201 / 409 only, no duplicate, no gap). A two-tab check needs a human or a bespoke Playwright script; I suggest the Manager accepts the API evidence. The UI text for 409 is covered by `BillRunsScreen.test`.
- **Mobile:** only jest-expo tests and a successful `expo export`; no device or Maestro run. Belongs to the phase-end Maestro run and DC-8 (product owner, later), per the web-first decision.
- **Web README steps:** `pnpm setup:first-society` fails on a brand-new empty database unless `SPRING_PROFILES_ACTIVE=local` is set (strict startup guard refuses default settings, message is clear) and the schema may not exist yet; the README step 2 does not say so. In my runs I started the backend once (Flyway) or used the local profile with `DB_USERNAME=hsp_app`. Doc fix for the developer, not a product defect.
- **Time and money checks:** IST dates in all new tests use `Asia/Kolkata`; bill date on catch-up is the real run date; amounts are two-decimal strings; 850 × 2.75 = 2,337.50 confirmed through API and UI.
- Cleanup: my two backends and the web server were stopped; the databases `hsp_f004_t1` and `hsp_f004_t2` are left in the local PostgreSQL (like the dev's `hsp_f004_a`, `hsp_f004_b`). `alter role hsp_app reset all` was done after the probe.
- Residual risk for the Security Tester: login-path oracle (ADR-012), file-endpoint rate limits (B-004), seal v2 force-logout (B-032).

## ▶ START NEXT AGENT
| | |
|---|---|
| **Next agent** | `security-tester` |
| **Feature** | F-004 Maintenance billing, `docs/features/F-004-maintenance-billing/` |
| **Branch** | `feature/F-004-maintenance-billing` |
| **Ready to start?** | ✅ Yes: `04-test-report.md` done (PASS WITH MINOR ISSUES, no Critical or Major), all code and tests pushed |
| **Command** | `/next-step F-004` |
| **Waiting on you** | none |

**Copy-paste prompt:**
> Use the **security-tester** agent for **F-004 Maintenance billing** (`docs/features/F-004-maintenance-billing/`). Read `CLAUDE.md`, `01-requirements.md`, `02-design.md` (sections 4, 5, 9, 9.1, 10.5), ADR-013 and the 2026-12-18 amendments of ADR-006, ADR-007, ADR-012, `03-dev-notes.md`, `04-test-report.md` and the latest `HANDOFF.md` note. Test on branch `feature/F-004-maintenance-billing`: RLS of the 9 new tables as `hsp_app`, the narrow function `societies_with_auto_billing`, billing permissions (6 roles) and cross-flat / cross-society access to bills, session seal v2 (B-032), the spreadsheet limits (US-2), money and input validation, no secrets or personal data in logs, then write `05-security-report.md`.
