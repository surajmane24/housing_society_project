# F-012 Admin dashboard & reports: Developer notes
**Author:** developer · **Date:** 2026-12-26 · **Round:** 1 · **Parts:** slice 0 (T-1 to T-4, sections 1 to 10) and slice 1 (T-5 to T-11, sections S1.1 to S1.9)

## 1. Task checklist (slice 0), commits in order (AC-1.10)
| Task | Commits | Result |
|---|---|---|
| [x] T-1 B-078 CI | `90e8a25`, `30a5411` | ✅ |
| [x] T-2 B-079 key test | `b6433be` | ✅ |
| [x] T-3 B-080 time zone | `2e7d40e`, `efb9c54` | ✅ |
| [x] T-4 Apache POI 6.0.1 | `711e04e` | ✅ |

`b6433be` (T-2) lies between the two commits of T-1: the second one repairs the first (section 6, point 1). No commit of slice 0 holds F-012 code.

## 2. Files changed
- **CI:** `.github/workflows/ci.yml`; new `.github/scripts/maven-download.sh`, `show-failed-backend-tests.sh`.
- **Backend, product:** only `NotificationStore` (how seven time columns are sent). `pom.xml`: property `skipUnitTests`, profile `zone-ist`, test library `junit-platform-suite`.
- **Backend, tests:** new `JvmTimeZone`, `TestPools`, `JvmTimeZoneIT`, `ZoneOrderCheck`, `NotificationStoreZoneIT`; changed ones in section 4.
- **Shared:** `packages/shared/i18n/keys.test.ts`. **Web, mobile, migrations:** nothing.
- **Documents:** README (CI, "Tests and the time zone"), registry, ADR-010 (results).

## 3. Reuse
- Reused: `OwnerJdbc`, `AbstractIntegrationTest`, `TestLogin`, `SpreadsheetTest`, the existing CI steps.
- New, in the registry (yes): `JvmTimeZone`, `TestPools`, `ZoneOrderCheck`; the two CI scripts.

## 4. Existing tests that were changed (AC-1.11)
None was removed, skipped or loosened. No assertion of an existing test was changed.

| Test | Change | Reason |
|---|---|---|
| `keys.test.ts` | the key list is built once | AC-1.4 |
| `ComplaintWeeklySummaryIT`, `ComplaintTargetTimesTest` | `JvmTimeZone` in place of their own `TimeZone.setDefault` | AC-1.6, AC-1.8 |
| `SpreadsheetTest` | two tests added; the 11 old ones untouched | AC-2.1, AC-2.2 |
| `OwnerJdbc` (helper) | reports its pool to `TestPools` | AC-1.6 |

## 5. Records

### 5.1 B-078: the backend job (AC-1.3)
The last 10 green runs before the change, in seconds. "Rest" is checkout, secret scan, dependency scan, contract check and so on.

| Run | Job | Compile | Unit tests | Integration tests | Rest |
|---|---|---|---|---|---|
| 51909967296 | 1,014 | 21 | 123 | 825 | 45 |
| 51908032512 | 825 | 16 | 109 | 652 | 48 |
| 51905030157 | 670 | 12 | 95 | 523 | 40 |
| 51902508026 | 901 | 18 | 124 | 691 | 68 |
| 51902500201 | 974 | 20 | 126 | 762 | 66 |
| 51901956157 | 1,020 | 22 | 124 | 807 | 67 |
| 51901951698 | 1,061 | 24 | 130 | 849 | 58 |
| 51901814658 | 875 | 17 | 118 | 683 | 57 |
| 51899880229 | 818 | 16 | 114 | 631 | 57 |
| 51899835703 | 1,037 | 21 | 125 | 824 | 67 |
| **Median** | **937.5 = 15.6 min** | | | | |

**Decision: split**, by the rule of T-1 (median above 15 minutes). It is close: four of the ten are runs of Dependabot branches (same tests); over the 25 last green runs before the design run the median is 829 s = 13.8 minutes.

| | Before | After (run 51912860629) |
|---|---|---|
| Tests | 1,376 unit + 1,864 integration in one job | 1,376 in `backend`, 1,864 in `backend-integration` (1 of them skipped, as before) |
| Time | median 15.6 min | `backend` 177 s, `backend-integration` 754 s; in the last run 178 s and 945 s |

**What the split brings is small:** the unit tests are only about 2 of the 15 minutes. The time is in the integration tests: that job alone took 15.8 minutes in the last run, on a slow runner. The new limit of 30 minutes is the real help.

**Finding, seen in CI the same day:** run 51914468282 (`2e7d40e`) was **red**: Maven Central answered **429 three times** to `backend-integration`, over about 4 minutes, and the step gave up as designed ("no test was run"). `backend` passed in the same run. The reason is the Maven cache: its key is the content of `pom.xml`, so every change of that file starts from an empty cache, and then three jobs (`backend`, `backend-integration`, `e2e`; before the split two) download everything at the same moment. So the split makes this case somewhat more likely, and three tries within minutes do not always outlast it. Not changed, because the design fixes the tries and the pauses. **Proposed backlog item for the Manager:** let a changed `pom.xml` start from the old cache (`actions/cache` with `restore-keys`), and the same download step for `e2e`, which has none.

### 5.2 B-079: the key test (AC-1.4, AC-1.5)
| | Before | After |
|---|---|---|
| Checks of one key / distinct keys / prefixes | 5,379 / 2,003 / 264 | 5,379 / 2,003 / 264 |
| Slowest test about keys, computer idle, 3 runs | 2,970 to 3,663 ms | 10 to 12 ms |
| Whole file, computer idle | 5.7 to 7.8 s | 2.0 to 2.3 s |
| 10 runs in a row beside a run of all web unit tests (622, green) | not measured | **10 of 10 green**; slowest key test 29 ms, slowest test of the file 748 ms, whole file 5.1 to 12.9 s |

The limit of 5 seconds is not changed.

**A key taken away** (`common.loading`), old and new version of the test give the same result:
- from `en.json`: **red**, two tests, and the message names the key;
- from `hi.json`: `keys.test.ts` stays **green**, before the change too. By its own rule a missing translation falls back to English. The gap is caught by the file beside it: `translations.test.ts`, "Hindi file ... has every key of the English file and no other key", **red** with the name of the key. So AC-1.4 holds for the run of `packages/shared`, but not for `keys.test.ts` alone. Nothing was lost by B-079, and I did not build the same check twice.

### 5.3 B-080: the time zone (AC-1.6 to AC-1.9)
Command: README, "Tests and the time zone". All runs with the JVM in Asia/Kolkata on the developer's computer, in a copy, `ComplaintWeeklySummaryIT` first.

| State | `ZoneOrderCheck` (36 tests) |
|---|---|
| Before the fix | **12 red**: `NoticeNotificationIT` 5, `NoticeTesterIT` 1, `SourceGateIT` 3, `SourceGatePerPersonIT` 3 (the Manager saw 11; one more in `NoticeNotificationIT`) |
| `JvmTimeZone` in use, `NotificationStore` as before | 36 green |
| `NotificationStore` changed, `ComplaintWeeklySummaryIT` as before (still leaves UTC behind) | 1 red: `JvmTimeZoneIT.everyConnectionHasTheZoneOfTheJvm`; the other 35 green |
| Both (the state of the branch) | **36 green**, 43 s, whole command 3 to 4 minutes |

The third line shows that the check still finds a zone that a test leaves behind, although the messages are now right without it.

**Tests that change the zone of the JVM (AC-1.8):** `ComplaintWeeklySummaryIT`, `ComplaintTargetTimesTest`; new: `JvmTimeZoneIT`, `NotificationStoreZoneIT`. All use `JvmTimeZone`. Searched for `TimeZone.setDefault` and `user.timezone` in the code, the build and CI. No product code changes the zone.

**Not a CI step:** the check would run 34 tests a second time in every push, and AC-1.3 wants each test once. `JvmTimeZoneIT` runs in every build and proves the give-back with a zone that differs from the one of the machine, also in UTC.

**`NotificationStore` (AC-1.9): changed**, all three conditions hold.
- Finding: only the inserts of many rows (`unnest` over arrays, seven time columns) were affected. The driver sends an array as text, and a `Timestamp` has no zone in it, so PostgreSQL read it in the zone of the connection. Single inserts and updates were always right.
- Change: the times go as text with their zone (`2026-12-26T18:30:00Z`).
- No migration. `NotificationStoreZoneIT` writes one row through each bulk insert and compares every time to the microsecond in UTC and in Asia/Kolkata: with the old code both were right as well (a running server writes the same as before), only the third test was red, on a connection opened in the other zone (expected 18:30, written 00:00 of the next day). With the new code all three are green. No notification test was changed.

### 5.4 Apache POI 6.0.1 (AC-2.1)
| Test class, unchanged unless said | Run | Red | What |
|---|---|---|---|
| `SpreadsheetTest` | 13 (2 new) | 0 | password, `.xls` renamed, zip bomb, outside entity, formula, hidden rows, merged cells, file size |
| `SpreadsheetLimitsTest` | 6 | 0 | 40 parts, 6 MiB a part, 8 MiB in all, sizes that lie, the largest valid file |
| `SpreadsheetHostileXmlSecTest` | 4 | 0 | outside entities, entity expansion, big parts |
| `SpreadsheetManyRowsSecTest`, `SpreadsheetManySheetsSecTest` | 1 + 1 | 0 | many rows, many sheets |
| `FlatImportIT`, `FlatImportAtomicIT`, `FlatImportTimingIT` | 14 + 1 + 1 | 0 | the import of F-003 |
| `FlatExportIT`, `ImportExportTesterIT`, `SecurityImportExportIT` | 6 + 20 + 8 | 0 | export, and an exported file imports again |

Results per check and the comparison with 5.5.1: ADR-010, remark of 2026-12-26. No guard had to be repaired, so AC-2.7 does not stop the export stories.

## 6. Build and test results
| Suite | Where | Run | Passed | Failed |
|---|---|---|---|---|
| Unit, chosen classes (spreadsheet, build rules, target times) | local copy, Asia/Kolkata, final code | 181 | 181 | 0 |
| Integration, chosen classes (zone order, store, flat import and export) | the same | 94 | 94 | 0 |
| `keys.test.ts` | local | 10 times 5 | all | 0 |
| `format:check` | local | – | ✅ | – |
| Everything | CI 51915860952, commit `711e04e` | unit 1,378 · integration 1,869 · browser 118 | all but 1 skipped (as before) | 0 |

The full local run of the backend was **not** made: CI is the full run. The rule asks for a local one after a change of `packages/shared` or `com.hsp.common`; only test files changed there.

**CI runs of slice 0:**
| Run | Commit | Result |
|---|---|---|
| 51912657455 | `b6433be` | cancelled by the next push |
| 51912860629 | `30a5411` | green, all four jobs |
| 51914468282 | `2e7d40e` | **red**: Maven Central 429 three times, no test ran in that job (section 5.1) |
| **51915860952** | `711e04e`, the last code commit | **green, all four jobs** (`backend` 178 s, `backend-integration` 945 s, `frontend` 193 s, `e2e` 691 s). 1,378 = 1,376 + 2 new unit tests; 1,869 = 1,864 + 5 new integration tests |

**Failures while building, with their cause:** the plugin that writes the dependency list refuses to run offline (point 1 below). The first version of `NotificationStoreZoneIT` was green with the old store code, so it proved nothing: the pool opened its connections again only after the zone was back. It now waits for them and checks the zone of the connection it writes through (`efb9c54`).

## 7. Deviations from the design
1. **The dependency list (SBOM) is made in the download step, not offline in the scan step.** `cyclonedx` stops with "Goal requires online mode". The scan step reads that file; it scanned 167 packages, no issue.
2. **The download step starts the test runner** with a tag that no test has, in place of a name that matches nothing: with such a name the runner itself might not be downloaded. The log shows "Tests run: 0" twice.
3. `JvmTimeZone` renews **every** pool of the test process, not only those of its own context: contexts that are not in use keep their pools and open connections whenever they like.
4. The test of AC-1.6 needs a database, so it is `JvmTimeZoneIT`, not `JvmTimeZoneTest`.
5. The new job `backend-integration` has the limit of 30 minutes too. It is a part of the old backend job.

## 8. Known limitations
- A download that is refused for more than a few minutes still ends the job (section 5.1). It cannot turn into a wrong green: no test runs.
- `housing_society_1` has no branch protection today, so GitHub does not enforce "a pull request needs every part to be green"; the README names the four jobs. Switching it on is an action of the repository owner.
- Not measured: `keys.test.ts` in its old version beside another run.

## 9. How to run and test
```
cd backend
./mvnw verify -Pzone-ist -DskipUnitTests=true -Dit.test=ZoneOrderCheck        # B-080
./mvnw verify -Dtest='Spreadsheet*,GuardRail*' -Dit.test='Flat*port*IT,NotificationStoreZoneIT,JvmTimeZoneIT'
cd ../packages/shared && pnpm exec vitest run i18n                            # B-079
```
On Windows use `mvnw.cmd`. No seed data and no test user is needed.

## 10. Self-verification
| ID | Status | Evidence |
|---|---|---|
| AC-1.1 | ✅ | `ci.yml`: `backend` 30 minutes; `frontend` 20 and `e2e` 30 as before |
| AC-1.2 | ✅ | `maven-download.sh` (3 tries, pauses of 30 and 60 s; tried with a command that always fails: 3 tries, exit 1; seen in CI 51914468282); the test steps run once with `-o` |
| AC-1.3 | ✅ | section 5.1. "A pull request needs every part" is a rule in the README, not enforced by GitHub (section 8) |
| AC-1.4 | ⚠️ | section 5.2: list built once, same number of keys, limit unchanged. A key missing in Hindi is caught by `translations.test.ts`, not by `keys.test.ts`, before and after |
| AC-1.5 | ✅ | section 5.2, 10 of 10 |
| AC-1.6 | ✅ | `JvmTimeZoneIT` |
| AC-1.7 | ✅ | section 5.3, red before, green after; README |
| AC-1.8 | ✅ | section 5.3 |
| AC-1.9 | ✅ | section 5.3, `NotificationStoreZoneIT` |
| AC-1.10 | ✅ | section 1; CI in section 6 |
| AC-1.11 | ✅ | section 4; CI in section 6 |
| AC-2.1 | ✅ | section 5.4 |
| AC-2.2 | ✅ | `SpreadsheetTest.theSixBeginningsAreTextCellsAndNoFormulaIsAnywhereInTheFile` |
| AC-2.3 | ✅ | `GuardRailRulesTest` (39), `dependency:tree` without `log4j-core`, scan in CI |
| AC-2.4 | ✅ | section 5.4; `import.spec.ts` in the e2e job of CI |
| AC-2.5 | ✅ | ADR-010, remark of 2026-12-26 |
| AC-2.6 | not mine | the security tester's part |
| AC-2.7 | ✅ | no guard failed |

**Self-check list**
1. Every viewer: not relevant, no answer and no text for a person changed.
2. Traps for slice 0: order T-1 to T-4 kept; test step never repeated; 5 seconds not raised; no guard failed.
3. Deviations against permissions: none touches them.
4. Inputs: the six dangerous beginnings, also alone in a cell and before a tab or a carriage return.
5. Screens: none changed.
6. Nothing weakened: section 4.
7. Clean push: `format:check` green locally; lint, typecheck and all tests green in CI 51915860952.

---

# Slice 1: figures on the server (T-5 to T-11), 2026-12-26

## S1.1 Task checklist
| Task | Commit | Result |
|---|---|---|
| (before) search field of every list | `0c991c4` | ✅ S1.6 |
| [x] T-8 `ReportPeriod` | `c03cba2` | ✅ |
| [x] T-7 Complaint figures of a period, V27 | `408e609`, `cf8542a` | ✅ |
| [x] T-5 Billing: filters, totals, `BillingFigures` | `3819288` | ✅ |
| [x] T-6 Expense figures and filter | `a325361` | ✅ |
| [x] T-9 Module `com.hsp.report`, E1 to E3, two build rules | `3a60307` | ✅ |
| [x] T-10 E4, E6, API contract | `b5c8417` | ✅ |
| [x] T-11 Tests of the slice | `7d5b0c7` | ✅ |

T-8 and T-7 come first because T-6 needs `ReportPeriod` and T-5 needs `DayRange`.

## S1.2 Files
- **Backend, new:** `common/time/ReportPeriod`, `DayRange`; `billing/dto/BillFilter`, `PaymentFilter`, `DuesFilter`, `BillTotals`, `PaymentTotals`, `DuesTotals`, `BilledFigures`, `DuesOverview`, `DuesExportRow`; `billing/service/BillingFigures`; `expense/dto/ExpenseListFilter`; `complaint/dto/ComplaintPeriodFigures`; module `com.hsp.report` (5 answers, 3 services, 2 controllers); `V27__complaint_closed_index.sql` (an index, no table).
- **Backend, changed:** `BillQueryService`, `PaymentQueryService`, `DuesListService`, `DuesReminderService`, their controllers and two repositories; `ExpenseFigures`, `ExpenseQueryService`, `ExpenseController`, `ExpenseSummary`; `ComplaintFigures`, `ComplaintRepository`, `ComplaintListFilter`, `ComplaintSpecifications`; `BusinessTime`, `FlatBillingFacts`; `messages*.properties`.
- **Shared:** `api/openapi.json`, `api/schema.d.ts` (additions only), two texts in `en`, `hi`, `mr`, `list/useSearchText`. **Web, mobile:** only the search field (S1.6). No screen, no export.

## S1.3 Reuse
- Reused: the four list services, `ExpenseFigures`, `ComplaintFigures`, `ComplaintQueryService.figures`, `FinancialYear`, `AbstractPermissionMatrixIT`, `TimeTravelSupport`, `ChargesApi`, `OwnerJdbc`, `JvmTimeZone`.
- New, in the registry (yes): `ReportPeriod`, `DayRange`, `BusinessTime.startOfDay`, `BillingFigures`, the filters and `totals`, the module `com.hsp.report`, two build rules, `ReportSupport`, `AnswerTypes`, `useSearchText`.

## S1.4 Existing tests that were changed (AC-13.9)
None was removed, skipped or loosened.

| Test | Change | Reason |
|---|---|---|
| `DuesListIT` | one test added, the old ones untouched | `summary`, `overview`, `all` |
| `ComplaintTypes` → `common/testsupport/AnswerTypes` | moved and made public; two tests got an import | the report tests need it |
| `TimeTravelSupport` | class and members can be used from another package | the report tests extend it |
| `ComplaintPermissionMatrixIT.everyEndpointIsInTheMatrix` | counts the addresses of the package `com.hsp.complaint`, before: paths with the word "complaint" | `/dashboard/complaints` and `/reports/complaint-statistics` belong to the reports; `ReportPermissionMatrixIT` holds the same check for them |
| `HealthAndFlywayIT` | "27" added to the list of applied migrations | V27; the list grows with every migration |
| `GuardRailRulesTest`, `GuardRailBadExamplesTest` | two rules with bad examples added | T-9 |

## S1.5 Measured (AC-3.13, AC-7.9; limit 3,000 ms)
`ReportSpeedIT`: 2,000 flats with 24 bills each, 50,000 payments in one year, 20,000 expenses, 50,000 complaints; first call each; this computer.

| Address | This month / year | Full month / year |
|---|---|---|
| dashboard, collections | 160 ms | 174 ms |
| dashboard, income and expenses | 25 ms | 45 ms |
| dashboard, complaints | 33 ms | 29 ms |
| report, collections and expenses | 650 ms | **1,013 ms** |
| report, complaint statistics | 26 ms | 69 ms |

**The first version was too slow and the test said so:** the report of a full year took 3,222 ms. The reason: `totals` read whole bills twice and was asked three times a month (all, monthly, one-time). Now it reads three columns once and also gives the monthly part; one-time is the rest. The payments list with 50,000 payments in its filter went from 1,825 to 377 ms by the same change. On CI 51924711595 the full year took 609 ms and every other address of the table 457 ms or less.

## S1.6 A fault in the search field, found by a red CI run
CI 51917663102 (documents only) failed in `MyComplaintsScreen.test.tsx`, "searches from 2 characters on": the search `%_` was never sent, although the test waited its full 5 seconds.
- **Cause: a real fault, not the test.** The field gives its text to the list after 300 ms and then copies the list's value back. A key pressed between the two was overwritten by the older text: the letter vanished and was never searched for. On a fast computer the gap is very short, on a busy one it is not. A person who types on while the list takes over can lose a letter.
- **Fix:** the text that comes back from the list never overwrites the field; a value the list sets itself ("Clear filters") still does. The same lines stood in the web and in the phone field, so both now use one hook, `useSearchText`. The failing test was not touched.
- **Proof:** `useSearchText.test.tsx` presses a key exactly in that gap: red with the old lines, green with the new ones.
- **Other search fields:** all lists use the same field and are repaired with it. `PersonPicker` and `LinkResidentsScreen` never copy a value back, so they do not have the fault.

## S1.7 Results
| Suite | Where | Passed | Failed |
|---|---|---|---|
| Unit, chosen classes (build rules, complaints, texts, reports) | local copy | 441 | 0 |
| Integration: reports, matrix, contract | local copy, last code | 24 | 0 |
| Integration: billing dues and payments, all complaints, expenses list, speed | local copy | all, except one fault in the set-up of my own test, corrected and green since | 0 open |
| Shared, all | local | 916 | 0 |
| Web (lists, complaints, forms) / mobile (lists, complaints) | local | 122 / 98 | 0 |
| Everything | CI 51924711595, `7d5b0c7` | unit 1,404 · integration 1,896 of 1,898, 1 skipped as before · browser 118 · shared, web and mobile green | **1**: `HealthAndFlywayIT`, the list of migrations did not know V27 (my omission; no fault of the product) |
| Everything | CI 51926768434, `cf8542a`, the last code commit | unit 1,404 · integration 1,897 of 1,898, 1 skipped as before · shared 916 · web 622 · mobile 397 · browser 118 | 0 |

**Wrong code on purpose** (in the copy only), to see that the tests notice it; all ten turned them red:

| Fault | Red test |
|---|---|
| `billed`, `received`, `spent` without the second permission (3) | `DashboardServiceTest`, one test each |
| a Treasurer may read the complaint statistics | `ReportPermissionMatrixIT` |
| Billed by billing month | `DashboardMoneyIT.billed` |
| days of complaints in UTC | `ReportComplaintsIT` |
| reversed payments counted (2 places) | `DashboardMoneyIT.received`, `OneSourceIT`, `ReportWorkedExampleIT` |
| band 1 to 31 days | `DashboardMoneyIT.overdueAndItsBands` |
| 61 months | `ReportPeriodTest`, `DashboardMoneyIT` |

**Not run:** a full local backend run (CI is the full run). **Order:** the hand-off asked for the permission tests and `OneSourceIT` before the code. They were written after it; the ten faults above are the replacement proof.

## S1.8 Deviations from the design, limitations
1. A wrong `billDateFrom` / `billDateTo` uses the message `validation.dateRange`, not `validation.dateOrder`, whose text speaks of the move-in date. Days are limited to 2000 to 2099, as in the complaints list.
2. `BillTotals` also holds the monthly part (S1.5); `BillingFigures.billed` asks for the totals once.
3. Figures of the feature modules (`DuesOverview`, `BilledFigures`, `ComplaintPeriodFigures`, `HandlerComplaintFigures`, the rows of `ExpenseSummary`) stand in the answers as they are, without a copy in `com.hsp.report`.
4. Test classes: `DashboardMoneyIT` holds what the design calls `DashboardCollectionsIT` and `DashboardIncomeExpensesIT`; `ReportComplaintsIT` holds `DashboardComplaintsIT`, `ComplaintStatisticsIT` and `ReportIsolationIT`; `WorkedExampleIT` is `ReportWorkedExampleIT`, because F-005 has that name.
5. `OneSourceIT` writes the filters of the links itself; `DASHBOARD_LINKS` comes in slice 2 and must use the same ones.
6. Limitation: the figures of one answer are read one after the other. A payment recorded in that moment can be in one figure and not yet in the next; the next load is right.
7. No new business question, no new default. Q1 to Q23 stay "Default applied, product owner to review".

**Run it:** `cd backend && ./mvnw verify -Dtest='DashboardServiceTest,ReportPeriodTest,ReportApiShapeTest' -Dit.test='Report*IT,OneSourceIT,DashboardMoneyIT,CollectionsReportIT' -Dsurefire.failIfNoSpecifiedTests=false`. No seed data; the tests make their own societies.

## S1.9 Self-verification
"Server" means: the screen part follows in slice 2.

| ID | Status | Evidence |
|---|---|---|
| T-5 to T-11 | ✅ | S1.1 |
| AC-3.1 | ✅ server | E1 to E3 |
| AC-3.2, 3.3, 3.4, 3.6, 6.7, 7.8 | ✅ server | `ReportPermissionMatrixIT` (six roles, unions, names of all fields in the answer) |
| AC-3.5 | ⚠️ | 403 proven; menus in slice 2 |
| AC-3.7, 3.8, 3.11 | ✅ server | `ReportPeriodTest`, `DashboardMoneyIT` |
| AC-3.9 | ✅ server | `OneSourceIT`; links in slice 2 |
| AC-3.10 | ✅ | `OneSourceIT`, second round after a reversal and two cancellations |
| AC-3.13, 7.9 | ✅ | S1.5 |
| AC-4.1 to 4.6 | ✅ server | `DashboardMoneyIT`, `BillDateFilterIT`, `OneSourceIT`; the filter on the bills page in slice 2 |
| AC-4.7 | ✅ server | `OneSourceIT` |
| AC-4.8, 5.3 | ⚠️ | the figures exist; the two lines of text are screen texts (slice 2) |
| AC-4.9, 4.10, 5.5, 5.6 | ✅ server | `CollectionsReportIT`, `OneSourceIT` |
| AC-4.11, 5.7 | ✅ | `ReportWorkedExampleIT` |
| AC-5.1, 5.2, 5.4, 5.9 | ✅ server | `DashboardMoneyIT.spent`, `OneSourceIT` |
| AC-5.8 | ✅ | `DashboardServiceTest`: left out and not worked out |
| AC-6.1, 6.3, 6.6 | ✅ server | `DashboardMoneyIT.overdueAndItsBands`, to the day |
| AC-6.5 | ✅ server | `DuesListIT` (no owner, sold flat) |
| AC-7.1 | ✅ server | `OneSourceIT` |
| AC-7.2 to 7.5, 7.7 | ✅ server | `ReportComplaintsIT` |
| AC-7.6 | ✅ server | `ReportApiShapeTest` |
| AC-13.1 | ✅ server | `ReportComplaintsIT.twoSocieties` |
| AC-13.3 | ✅ server | `ReportPermissionMatrixIT` |
| AC-13.4 | ✅ server | `DashboardMoneyIT.received`: ₹1,234.86; files in slice 3 |
| AC-13.5 | ✅ | `OneSourceIT`: F1 to F12 against the lists, F13 against the database; F14 has no list, `ReportComplaintsIT` |
| AC-13.6 | ✅ so far | two texts in three languages, `I18nTranslationsTest` |
| AC-13.9 | ✅ | S1.4 |
| AC-10.3 | ✅ server | `ExpenseFinancialYearFilterIT`; the export in slice 4 |

**Self-check list**
1. Every viewer: the six roles and four unions; residents get 403 everywhere, so owner, tenant and former resident see nothing.
2. Traps 2 to 5: `list` calls `totals`; one permission per address; `can(...)` before the figure; Billed without `month`. Traps 6 to 13 belong to later slices.
3. Deviations against permissions: none touches them.
4. Inputs: wrong months, years and days, empty text, both periods: 400 with the field.
5. Screens: none changed in looks; the search field behaves better (S1.6).
6. Nothing weakened: S1.4.
7. Clean push: `format:check` green for every file of the project (one untracked file in a folder `Claude outputs/`, not from this work and not committed, is not formatted). CI: S1.7.

## ▶ START NEXT AGENT
| | |
|---|---|
| **Next agent** | `developer` (slice 2) |
| **Feature** | F-012 Admin dashboard & reports, folder `docs/features/F-012-admin-dashboard-reports/` |
| **Branch** | `feature/F-012-admin-dashboard-reports` (base `housing_society_1`) |
| **Ready to start?** | ✅ Yes: slice 1 is built, the addresses E1 to E4 and E6 are in the API contract, CI run 51926768434 is green |
| **Command** | `/next-step F-012` |
| **Waiting on you** | Nothing blocks. Q1 to Q23 have the default applied, product owner to review, none approved |

**Copy-paste prompt:**
> Use the **developer** agent for **F-012 Admin dashboard & reports** (`docs/features/F-012-admin-dashboard-reports/`).
> 1. Read first: `CLAUDE.md` → `docs/PROJECT_PLAN.md` (row F-012) → `01-requirements.md` (sections 4.1 and 4a, US-3 to US-7, AC-13.6 to 13.8) → `02-design.md` (sections 0, 3, 6.1 with its traps, 6.2, section 9 "Slice 2", section 10) → `docs/FEATURE_REGISTRY.md` → `03-dev-notes.md` (part "Slice 1") → the latest note in `HANDOFF.md` (developer → developer, slice 2).
> 2. Work on branch `feature/F-012-admin-dashboard-reports` (`git switch feature/F-012-admin-dashboard-reports`). Never commit to `housing_society_1`.
> 3. Check before starting: `03-dev-notes.md` shows T-5 to T-11 done, CI run 51926768434 is green, the plan status of F-012 is "In development", no uncommitted change in tracked files. If any is false, stop and report BLOCKED.
> 4. Your task in this run: **slice 2 only**, T-12 to T-15 (web dashboard and report pages) → code and tests, one commit or more per task, pushed, CI green, a part "Slice 2" in `03-dev-notes.md`.
> 5. Focus on: the criteria of T-12 to T-15. Reuse: the generated types in `packages/shared/api`, `useListState`, `useSearchText`, `ListPage`, `DataTable`, `RequirePermission`, `formatInr`. Watch out: no sum in TypeScript; a part without its permission is not rendered and not asked for; an amount that is null or absent is left out, never ₹0.00; `DASHBOARD_LINKS` uses exactly the filters of `OneSourceIT`; no download button and no phone screen in this slice.
> 6. Business defaults Q1 to Q23 are applied, not approved. A new question gets the recommended default and the mark "Default applied, product owner to review".
> 7. Finish with `plan-check`, `handoff` and your own ▶ START NEXT AGENT block (next: `developer` for slice 3).
