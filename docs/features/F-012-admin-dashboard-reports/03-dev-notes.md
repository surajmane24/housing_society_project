# F-012 Admin dashboard & reports: Developer notes
**Author:** developer · **Date:** 2026-12-26 · **Round:** 1 · **Parts:** slice 0 (T-1 to T-4, sections 1 to 10), slice 1 (T-5 to T-11, S1.1 to S1.9), slice 2 (T-12 to T-15, S2.1 to S2.7), slice 3 (T-16 to T-21, S3.1 to S3.7), slice 4 (T-22 to T-24, S4.1 to S4.7), slice 5 (T-25, S5.1 to S5.7), **slice 6 (T-26 to T-28, S6.1 to S6.9; the table of all 114 ACs is S6.8)**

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

# Slice 2: web dashboard and report pages (T-12 to T-15), 2026-12-26

## S2.1 Task checklist
| Task | Commit | Result |
|---|---|---|
| [x] T-12 Shared: calls, hooks, menu, periods, link filters, `DASHBOARD_LINKS`, texts | `f5b7ef2`, `bd4d33c` | ✅ without the export calls and texts (S2.6 no. 1) |
| [x] T-13 `Figure`; bill date filter; five lists read their first filters from a link | `a483b69` | ✅ |
| [x] T-14 S-59 Dashboard | `d281f3a`, `806c049` | ✅ |
| [x] T-15 S-60, S-61, list of reports | `76070d0`, `adb05a9` | ✅ |

## S2.2 Files
- **Shared, new:** `api/reports.ts`, `api/hooks/reports.ts`, `format/period.ts`, `constants/dashboardLinks.ts`, `list/pickFilters.ts`, `list/linkFilters.ts`, `list/links.ts` (entry `@hsp/shared/links`). **Changed:** `auth/menu.ts`, `format/money.ts` (`formatInrSigned`), `api/billing.ts` (two filters), `constants/index.ts` (`DUES_BANDS`), `en`, `hi`, `mr` (64 texts each).
- **Web, new:** `components/reports/*`, `components/list/Figure`, `components/list/Loaded`, `components/expenses/CategoryTable`, the pages `/dashboard`, `/reports`, `/reports/collections-expenses`, `/reports/complaint-statistics`.
- **Web, changed:** the pages and screens of bills, dues, payments, complaints; the page of expenses; `ExpenseSummaryScreen` (uses `CategoryTable`, `LoadFailed`); `DataTable` (`total`, `wrapHeader`); `ListPage` (`LoadFailed`); `RequirePermission`.
- **Backend, mobile, database:** nothing.

## S2.3 Reuse
Reused: generated types, `useListState` with `base`, `ListPage`, `DataTable`, `DateFilter`, `FormField`, `NativeSelect`, `RequirePermission`, `ratingAverageText`, `COMPLAINT_FIGURE_FILTERS`, the texts of categories, bands and complaint figures. The new pieces are in the registry (yes).

## S2.4 Existing tests that were changed (AC-13.9)
None was changed, removed, skipped or loosened. Cases were added to `menu.test.ts`, `DuesListScreen.test.tsx` and `BillsListScreen.test.tsx` (there one import grew).

## S2.5 Results
| Suite | Where | Passed | Failed |
|---|---|---|---|
| Shared, all | local, `f5b7ef2` | 995 | 0 |
| Web: billing, payments, complaints, expenses, lists, layout, links | local, T-13 | 356 | 0 |
| Web: reports, lists | local, T-15 | 46 | 0 |
| Everything | CI 51931545096 on `806c049`, the last code commit | 1,404 unit, 1,897 of 1,898 integration with 1 skipped as before, 995 shared, 681 web, 397 mobile, 118 browser tests | 0 |

**A fault the tests did not see, found by opening the pages in a browser:** `linkFilters` stood in `@hsp/shared/list` beside hooks. The pages read their address on the server, where Next.js refuses hooks, so bills, dues, payments, expenses and complaints did not open at all. It has an entry of its own now (`bd4d33c`). Two CI runs before it (51930288680 on `d281f3a`, 51930943129 on `adb05a9`) and one after it (51931474593) were cancelled by the next push and have no result.

**Looked at in a browser** (Chrome, development server of an own copy, **answers made up in the script, no real server**): S-59, `/reports`, S-60, S-61, the dues list with "Overdue only" and the bills list from a link, at 1280 and 390 px in English, Hindi and Marathi, 36 pictures. No page scrolls sideways, no raw text key, no console error; amounts up to ₹9,99,99,999.99 are not cut. The table of the bills list scrolls inside its frame at 390 px, as before. Not looked at: payments, complaints and expenses opened from a link (their looks did not change). The pictures are not kept; T-27 makes the real ones.

**Wrong code on purpose**, to see that the tests notice it; all five turned them red: complaint figures asked for without the permission; the income part shown to everyone; Billed linked by billing month; a band without "Overdue only"; answers kept for a minute (AC-3.10).

**Not run:** Playwright tests of F-012 (T-27); a full local run (CI is the full run).

## S2.6 Deviations from the design, limitations
1. T-12 has no export calls (`downloadReportFile` and the others, `useExport`) and no texts `export.*`, `errors.EXPORT_*`, `validation.exportFormat`: their addresses do not exist yet. They come with slices 3 and 4.
2. **"Dashboard" is `webOnly` for now.** The phone has no such page before T-25, so the entry would lead nowhere. **T-25 must take `webOnly: true` away** (`auth/menu.ts`, marked there).
3. `pickFilters` is reached through `@hsp/shared/links`, not `@hsp/shared/list` (reason: S2.5). The filters of each list stand in one shared table, `linkFilters`, so that the phone uses the same ones.
4. The complaints links are `/complaints?figure=open`; the page turns the name into the filter of `COMPLAINT_FIGURE_FILTERS`.
5. The total row of "Spent by category" of a **year** shows the amount and no number: the server sends no total number and the screen adds up nothing.
6. The categories of a year have no link: the "Financial year" filter of the expenses list comes with T-24.
7. "Clear filters" on the bills list now goes back to the list as from the menu. Before, a list opened with `?flatId=` or `?month=` went back to that filter.
8. The rows of the expense summary (S-48) are underlined now, because S-48 and the dashboard use the same table.
9. A wrong pair of days (from after to) is refused by the server and the list says it could not be loaded, as in the payments and complaints lists.
10. No new business question, no new default. Q1 to Q23 stay "Default applied, product owner to review". The Hindi and Marathi texts are drafts (B-024).

**Run it:** `pnpm --filter @hsp/shared test`, `pnpm --filter @hsp/web exec vitest run src/components/reports src/app`. By hand: backend and web as in `web/README.md`, log in as the first admin, menu "Dashboard" and "Reports".

## S2.7 Self-verification
| ID | Status | Evidence |
|---|---|---|
| T-12 to T-15 | ✅ | S2.1 |
| AC-3.1 to 3.4 | ✅ | `DashboardScreen.test.tsx`: parts and requests per role and union; server: S1.9 |
| AC-3.5 | ⚠️ web ✅, phone T-25 | `menu.test.ts`, `DashboardScreen.test.tsx`, `reports.test.tsx` (no access, no request) |
| AC-3.7, 3.8 | ✅ | `period.test.ts`, `DashboardScreen.test.tsx` (60 months, each part asked again) |
| AC-3.9 | ⚠️ browser test T-27 | `linkFilters.test.ts`, `dashboardLinks.test.tsx` (address → request of the list), `OneSourceIT` with the same filters |
| AC-3.10, 3.11, 3.12 | ✅ | `DashboardScreen.test.tsx`, last two groups |
| AC-4.1, 4.4, 4.6, 4.7 | ✅ | `DashboardScreen.test.tsx`, "bills and collections" |
| AC-4.3 | ✅ | `BillsListScreen.test.tsx` "filter by bill date", `dashboardLinks.test.tsx`, `BillDateFilterIT` |
| AC-4.8, 5.3 | ✅ on the web | the lines word by word in `DashboardScreen.test.tsx`; files in slice 3 |
| AC-4.9, 4.10, 5.5 | ✅ | `reports.test.tsx` S-60, `CollectionsReportIT` |
| AC-5.1, 5.2, 5.4 | ✅ | `DashboardScreen.test.tsx`, `period.test.ts` (U+2212, the word "minus") |
| AC-5.6 | ✅ | month: links and total in `DashboardScreen.test.tsx`; year: `reports.test.tsx` |
| AC-5.8 | ✅ | null or absent: no line, no column, no ₹0.00 (both test files) |
| AC-6.1, 6.2 | ✅ | `DashboardScreen.test.tsx`, `dashboardLinks.test.tsx` |
| AC-6.4 | ✅ screens | `DuesListScreen.test.tsx`, `DashboardScreen.test.tsx`; files in slice 3 |
| AC-7.1, 7.2 | ✅ | `DashboardScreen.test.tsx`, "complaints" |
| AC-7.3, 7.4, 7.6 | ✅ | `reports.test.tsx` S-61; the types have no field for a name |
| AC-13.6 | ✅ so far | 64 texts in three languages, `translations.test.ts`, `keys.test.ts` |
| AC-13.7 | ⚠️ T-27 | looked at with made-up answers (S2.5); no pictures kept |
| AC-13.8 | ✅ | accessible names in the screen tests; headings on every table |
| AC-13.9 | ✅ | S2.4 |

**Self-check list**
1. Every viewer: Society Admin, Treasurer, Committee member, unions, Owner, Tenant, Family member, Owner + Family member. Residents see and ask nothing, whatever their flat or dates.
2. Traps of 6.1: 1 no sum in TypeScript (the test data have totals that are not the sum of their rows); 2 and 3 tests above; 4 `formatInrSigned`, `SpokenAs`; 5 belongs to slice 3.
3. Deviations against the permission table: none touches it.
4. Inputs: made-up addresses (HTML, wrong days, unknown bands, a filter twice) are ignored: `linkFilters.test.ts`, `dashboardLinks.test.tsx`; `1e2` is refused by `formatInrSigned`.
5. Screens: S2.5.
6. Nothing weakened: S2.4.
7. Clean push: lint, types and format green; CI: S2.5.

## ▶ START NEXT AGENT
| | |
|---|---|
| **Next agent** | `developer` (slice 3) |
| **Feature** | F-012 Admin dashboard & reports, folder `docs/features/F-012-admin-dashboard-reports/` |
| **Branch** | `feature/F-012-admin-dashboard-reports` (base `housing_society_1`) |
| **Ready to start?** | ✅ Yes: slice 2 is built, T-4 (Apache POI 6.0.1) is done, CI run 51931545096 is green |
| **Command** | `/next-step F-012` |
| **Waiting on you** | Nothing blocks. Q1 to Q23 have the default applied, product owner to review, none approved |

**Copy-paste prompt:**
> Use the **developer** agent for **F-012 Admin dashboard & reports** (`docs/features/F-012-admin-dashboard-reports/`).
> 1. Read first: `CLAUDE.md` → `docs/PROJECT_PLAN.md` (row F-012) → `01-requirements.md` (US-8, US-9, US-11, AC-6.4, AC-13.2 to 13.4, section 8) → `02-design.md` (sections 0, 3.1, 3.3, 4, 5.5, 5.6, 5.8, 6.3, 7, section 9 "Slice 3" and "Order and traps", sections 10 and 11) → `docs/decisions/ADR-018-reports-and-exports.md`, ADR-010, ADR-014 → `docs/FEATURE_REGISTRY.md` → `03-dev-notes.md` (parts "Slice 1" and "Slice 2") → the latest note in `HANDOFF.md` (developer → developer, slice 3).
> 2. Work on branch `feature/F-012-admin-dashboard-reports` (`git switch feature/F-012-admin-dashboard-reports`). Never commit to `housing_society_1`.
> 3. Check before starting: `03-dev-notes.md` shows T-12 to T-15 done, CI run 51931545096 is green, the plan status of F-012 is "In development", no uncommitted change in tracked files (the untracked folder `Claude outputs/` belongs to another feature: leave it, never commit it). If any is false, stop and report BLOCKED.
> 4. Your task in this run: **slice 3 only**, T-16 to T-21 (Excel and PDF of the two reports and of the dues list, safe exports) → code and tests, one commit or more per task, pushed, CI green, a part "Slice 3" in `03-dev-notes.md`.
> 5. Focus on: the criteria of T-16 to T-21. Reuse: `SpreadsheetWriter`, `PdfDocument`, `InrFormat`, `FileResponses`, `AuditLog`, `AdvisoryLock`, `DuesListService.all`, the services of `com.hsp.report`, on the web `download`, `saveDownload`, `Loaded`, `ReportFrame`. Watch out: first thing of T-18 is the test for REPEATABLE READ with the society binding (R-2); every text cell harmless and no formula; an export only through `ExportGate`, never inside another transaction; a refused or failed export leaves no audit row; V28 also into `HealthAndFlywayIT` and `RlsInventoryIT`; the receipt, the bill and the flat export do not change.
> 6. Business defaults Q1 to Q23 are applied, not approved. A new question gets the recommended default and the mark "Default applied, product owner to review".
> 7. Finish with `plan-check`, `handoff` and your own ▶ START NEXT AGENT block (next: `developer` for slice 4).

---

# Slice 3: Excel and PDF of the reports and the dues list (T-16 to T-21)

## S3.1 Task checklist
| Task | Commit | Result |
|---|---|---|
| [x] T-16 `Cells`, styles, compressed temporary files, `HarmlessCellsCheck` | `17ce0c0` | ✅ |
| [x] T-17 `PageSetup`, bold last rows, U+2212 | `68debaf`, `8fa3500` | ✅ Mukta has the minus sign (RF-4) |
| [x] T-18 `common.export`, V28, `inChunks`, guard rails, texts | `da4756d` | ✅ R-2 proven first: REPEATABLE READ works with the society binding |
| [x] T-19 files of S-60 and S-61 (E5, E7) | `b77a021` | ✅ |
| [x] T-20 files of the dues list (E8) | `b77a021`, `933dade` (two more tests) | ✅ |
| [x] T-21 buttons on S-60, S-61, S-27 | `7c720db` | ✅ |

## S3.2 Files
- **Backend, new:** package `common/export` (14 files); `common/spreadsheet/Cells`; `common/paging/SortParameter`; `people/service/ExportNamesOfPeople`; `report/service/ReportFiles`; `billing/service/DuesExportService`; `V28__export_attempts.sql`.
- **Backend, changed:** `SpreadsheetWriter`, `PdfDocument`, `HspRepository(Impl).inChunks`, `FlatBillingFacts.wingName`, `PageQueryArgumentResolver`, `ReportController`, `DuesController`, `FilePurgeJob`, `ErrorCode`, `application.yml` (`hsp.export.*`), `messages*.properties`.
- **Addresses:** `GET /api/v1/reports/collections-expenses/export`, `/reports/complaint-statistics/export`, `/dues/export`, each with `format=xlsx|pdf`.
- **Shared:** `api/reports.ts`, `api/dues.ts`, their hooks, `format/files.ts` (`exportProblemText`), texts in `en`, `hi`, `mr`, the contract and types.
- **Web:** `components/documents/DownloadButton`, `ExportButtons`; `DownloadPdfButton` built on them; the three screens. **Mobile:** nothing.

## S3.3 Reuse
Reused: `SpreadsheetWriter`, `PdfDocument`, `InrFormat`, `FileResponses`, `AuditLog`, `AdvisoryLock`, `FilePurgeJob`, `DuesListService`, the services of `com.hsp.report`, `saveDownload`, `ReportFrame`. New pieces are in the registry (yes).

## S3.4 Existing tests that were changed (AC-13.9)
None was removed, skipped or loosened.

| Test | Change | Reason |
|---|---|---|
| `HealthAndFlywayIT`, `RlsInventoryIT`, `PlatformTablesRlsIT` | V28, the table `export_attempt`, the function `purge_export_attempts` | lists of what exists |
| `GuardRails`, `SqlNameRules` | `ExportTries` may use SQL directly; its purge has one caller | ADR-007 point 2 |
| `UploadTriesIT`, `UploadTriesSupport` | one more constructor argument of `FilePurgeJob` | the job purges both tables |
| `ReportApiShapeTest`, `ReportPermissionMatrixIT`, `BillingPermissionMatrixIT` | the three new addresses in the hand-written tables | new addresses |
| `PageLimitWalkIT` | a method with `@SortParameter` is not in the walk over lists | it answers with a file and has no page; **please look at this one** |
| `ReportSpeedIT`, `ReportSupport` | times of the dues files; helpers for files | new cases |

## S3.5 Results
| Suite | Where | Result |
|---|---|---|
| Affected backend classes, in four runs (the last: 13 classes) | local, own copy | last run 167 of 167 |
| Shared: files, reports, dues, texts | local | 52 of 52 |
| Web: documents, reports, payments, bill | local | 120 of 121, one wrong expectation in a new test; corrected, that file then 10 of 10 |
| Types and lint (shared, web), format | local | clean |
| Everything | CI 51940700010 on `7c720db`, the last commit of product code | ✅ 1,441 unit, 1,920 of 1,921 integration with 1 skipped as before, 999 shared, 691 web, 397 mobile, 118 browser tests, 0 failed |
| Everything, with two more tests | CI 51943819818 on `933dade`, the last code commit | ✅ all four jobs green; 1,922 of 1,923 integration with 1 skipped as before, the other numbers as above, 0 failed |

**Faults the tests found in the new code, repaired:** `inChunks` failed when it was called outside a repository call; a PDF of 2,000 rows took 20,849 ms, above the limit of 20,000 ms. PDFBox worked out the joining of Devanagari letters for every text, also for amounts. The limit was not raised: text without Devanagari is now drawn without that step.

**Measured** (laptop on battery):

| File | Rows | Size | Time |
|---|---|---|---|
| Dues, Excel / PDF, with server and database | 2,000 | 68 KB / 184 KB | 0.54 s / 0.54 s |
| The same on CI (`ReportSpeedIT`) | 2,000 | 68 KB / 184 KB | 2.1 s / 0.8 s |
| Dues, Excel, renderer alone | 10,000 | 371 KB | 0.74 s |
| Dues, PDF, renderer alone, long names in Devanagari | 2,000 | 288 KB | 9.2 to 10.1 s |
| S-60, S-61, Excel / PDF | one page | 4 to 5 KB / 17 to 26 KB | 0.1 to 0.4 s; the very first file of a new server 3.0 s |

Heap, smallest `-Xmx` tried that was enough for a program that only makes the file: Excel 10,000 rows 20 MB; PDF 2,000 rows in Devanagari 24 MB; two at once (Excel, or PDF in Latin letters) 32 MB. The budget is 64 MB each. Memory outside the heap: **not measured** (T-26).

**Looked at in a real browser with a real server** (Chrome, own server, database and mail box; 130 flats): logged in as Society Admin, pressed both buttons on S-60, S-61, the dues list and the dues list with "Overdue only, 31 to 60 days"; 8 files saved under the right names. 24 pictures at 1280 and 390 px in English, Hindi and Marathi: nothing scrolls sideways, no raw text key. Two console messages, both harmless: the 401 of the login page asking for a session, and a 404 for `/favicon.ico`, which the web app has never had.

**The 8 files were opened:** Excel cell by cell with openpyxl, PDF pages drawn as pictures (first and last page). No formula; every text that starts with `=`, `-` or `@` is a text cell with quote prefix; amounts are number cells; the filters stand in the first rows; the summary equals the screen (117 flats, ₹59,10,073.65, overdue ₹58,66,554.37); Devanagari and "−₹24,740.34" are readable; `<img ...>` stands there as text; a Tamil name is "???????" in the PDF, with the closing line, and whole in the Excel file. **Not opened in Microsoft Excel or LibreOffice:** neither was found on this computer.

**Wrong code on purpose** (own copy; control without a change green): a place not given back; a person who stays "in work"; READ COMMITTED instead of one snapshot; no quote prefix; Billed shown without the permission; the line of AC-6.4 left out. Each of the six turned the expected test red. (Two rounds before it were worthless, because Maven had not started; the control showed it.)

**Not run:** the 15 minutes beside uploads (AC-11.10, T-26: mains power and about 4 GB free memory); Playwright tests of F-012 (T-27); a full local run (CI is the full run).

## S3.6 Deviations from the design, limitations
1. T-19 and T-20 are one commit: they share the contract, the permission table and the test base.
2. `ReportDocument` has no `closingNotes`. The PDF renderer puts the line of AC-9.6 under every PDF: each one holds at least the name of the person who made it.
3. The dues file ends with a "Summary" block (number of flats, total dues, total overdue), not with a total row.
4. `ExportAuditIT`, `ExportTriesIT` and `ExportLogTest` of the design are cases of `ExportGateIT`; `ExportFileNameTest` is in `ExportFormatTest`; `DownloadButton.test.tsx` is `ExportButtons.test.tsx`.
5. `EXPORT_PERIOD_REQUIRED`, the kinds and the limits for payments and expenses come with slice 4.
6. In the view "Flats with an advance" the filters "Overdue only" and days have no effect, as in the list, and the file does not name them. An unknown wing id gives "Unknown wing" and no rows.
7. The export takes what the list shows. A search text typed less than a moment before the press is not in the file yet.
8. A PDF of 2,000 flats that all have long names in Devanagari takes about 10 s here (limit 20 s).
9. In a narrow PDF column a long text without spaces breaks inside the word.
10. No new business question, no new default. Q1 to Q23 stay "Default applied, product owner to review". The Hindi and Marathi texts are drafts (B-024).

**Run it:** `mvn -q -Dtest='ExportGateTest,ReportRenderersTest,ReportDocumentsTest,DuesExportDocumentTest' -Dit.test='ExportGateIT,ReportFilesIT,DuesExportIT' -Dsurefire.failIfNoSpecifiedTests=false verify` in `backend`; `pnpm --filter @hsp/web exec vitest run src/components/documents`. By hand: log in as the first admin, "Reports" or "Billing", "Dues".

## S3.7 Self-verification
| ID | Status | Evidence |
|---|---|---|
| T-16 to T-21 | ✅ | S3.1 |
| AC-2.4 | ✅ | `FlatExportIT`, `FlatImportIT` unchanged; `valuesWithoutATypeAreWrittenAsBefore` |
| AC-4.8, 5.3, 6.4 in the files | ✅ | `ReportDocumentsTest`, `DuesExportDocumentTest.theNameTheLineAndTheFilters`, `ReportTextsTest` (same words as the screens) |
| AC-6.5, 6.7 | ✅ | `DuesListIT` (no owner; a sold flat once, with the owner of now: the file uses these rows), `DuesExportIT` (rows without an owner in the PDF); `BillingPermissionMatrixIT` |
| AC-7.6 | ✅ | `theStatisticsHoldCountsAndCategoriesOnly`, `theStatisticsHoldTheNumbersOfTheScreenAndNoName` |
| AC-8.1, 8.2, 8.5 | ✅ | `ReportFilesIT` (file against the JSON), `HarmlessCellsCheck` |
| AC-8.3, 8.4, 8.7, 8.8 | ✅ | `DuesExportIT`: every row in order, filters named, no number or address of a person, only the primary owner named (`onlyThePrimaryOwnerIsNamed`), empty file |
| AC-8.6 | ✅ | `ExportFormatTest.theFileNamesOfTheRequirements` |
| AC-8.9 | ✅ | `DuesExportIT.theLabelsAreEnglishWhateverTheLanguageIs` (Hindi and Marathi), `SpreadsheetCellsTest` (dates) |
| AC-9.1 to 9.3, 9.6 | ✅ | `PdfPageSetupTest`, `ReportFilesIT`, `DuesExportIT.whatPeopleTypedIsShownAsTextAndDoesNothing`; pictures of the pages |
| AC-9.4 | ✅ | `ReportSpeedIT` (limit 20 s), `PdfPageSetupTest` |
| AC-9.5 | ✅ | `DuesExportIT.aPdfHasAtMost2000Rows`, `ExportButtons.test.tsx` |
| AC-11.1, 11.2 | ✅ for these files | `whatPeopleTypedIsHarmless`, `everyTextOf...IsHarmless`, `ExportFormatTest` (csv: 400); payments and expenses: slice 4 |
| AC-11.3, 11.6, 11.8, 11.11 | ✅ | `ExportGateIT`: one audit row, nothing after a refusal or failure, nothing kept, 30 an hour, log line |
| AC-11.4 | ✅ | no address reads the audit log |
| AC-11.5 | ✅ | `ReportPermissionMatrixIT`, `BillingPermissionMatrixIT`, `aFileHoldsNothingOfAnotherSociety` |
| AC-11.7 | ✅ | `ExportGateTest`, `ExportGateIT` (two servers), `ExportButtons.test.tsx` |
| AC-11.9 | ⚠️ | limits, sizes, times and heap measured (S3.5, README "Exports"); memory of the server T-26 |
| AC-11.10 | ❌ not run | T-26 |
| AC-13.2 | ✅ | V28 with row-level security, `RlsInventoryIT`, `theCountOfAnotherSocietyIsNotVisible` |
| AC-13.3, 13.4 | ✅ | the permission tables; `amountsAreNumbersWithTwoDecimalsAndLoseNoPaisa` |
| AC-13.6 | ✅ so far | `translations.test.ts`, `keys.test.ts`, `I18nTranslationsTest` |
| AC-13.9 | ✅ | S3.4 |

**Self-check list**
1. Every viewer: the permission tables hold all roles and unions; residents get 403 for every file. The dues file names the primary owner only.
2. Traps: no second sum (the figures come from the services of the screens); an export never runs inside another transaction (`anExportIsNeverMadeInsideATransactionOfItsCaller`); a refused export leaves no audit row.
3. Deviations against the permission table: none touches it. Billed and Spent are left out of the file without `BILLS_VIEW` and `EXPENSES_VIEW` (`whatThePersonMayNotSeeIsNotInTheFile`).
4. Inputs: formulas, HTML, Tamil, an amount with three decimals; wrong format, period, order, days and a search text that is too long are refused; an unknown wing gives an empty file.
5. Screens: S3.5.
6. Nothing weakened: S3.4.
7. Clean push: S3.5.

## ▶ START NEXT AGENT
| | |
|---|---|
| **Next agent** | `developer` (slice 4) |
| **Feature** | F-012 Admin dashboard & reports, folder `docs/features/F-012-admin-dashboard-reports/` |
| **Branch** | `feature/F-012-admin-dashboard-reports` (base `housing_society_1`) |
| **Ready to start?** | ✅ Yes: slice 3 is built, CI run 51943819818 is green |
| **Command** | `/next-step F-012` |
| **Waiting on you** | Nothing blocks. Q1 to Q23 have the default applied, product owner to review, none approved. Q11 (are payments and expenses exported at all?) decides whether slice 4 is needed: a "no" before it starts saves about 2 days |

**Copy-paste prompt:**
> Use the **developer** agent for **F-012 Admin dashboard & reports** (`docs/features/F-012-admin-dashboard-reports/`).
> 1. Read first: `CLAUDE.md` → `docs/PROJECT_PLAN.md` (row F-012) → `01-requirements.md` (US-10, US-11, AC-8.2, AC-8.6 to 8.9, section 8) → `02-design.md` (sections 3.1, 3.3, 5.5, 5.6, 5.8, section 9 "Slice 4" and "Order and traps", sections 10 and 11, R-6) → `docs/decisions/ADR-018-reports-and-exports.md` → `docs/FEATURE_REGISTRY.md` (`com.hsp.common.export`, `inChunks`, `ExportButtons`) → `03-dev-notes.md` (part "Slice 3") → the latest note in `HANDOFF.md` (developer → developer, slice 4).
> 2. Work on branch `feature/F-012-admin-dashboard-reports` (`git switch feature/F-012-admin-dashboard-reports`). Never commit to `housing_society_1`.
> 3. Check before starting: `03-dev-notes.md` shows T-16 to T-21 done, CI run 51943819818 is green, the plan status of F-012 is "In development", no uncommitted change in tracked files (the untracked folder `Claude outputs/` belongs to another feature: leave it, never commit it). If any is false, stop and report BLOCKED.
> 4. Your task in this run: **slice 4 only**, T-22 to T-24 (payments and expenses as Excel, the "Financial year" filter of the expenses list) → code and tests, one commit or more per task, pushed, CI green, a part "Slice 4" in `03-dev-notes.md`.
> 5. Focus on: AC-10.1 to 10.7 and US-11 for these two files. Reuse: `ExportGate`, `ReportDocument`, `HspRepository.inChunks`, `@FileAnswer`, `@SortParameter`, `HarmlessCellsCheck`, `PoisonedDocument`, `DuesExportService` as the pattern; on the web `ExportButtons`, `useExport`, `exportProblemText`. Watch out: Excel only, no PDF (the two addresses refuse `format=pdf`, design 3.1); no payment file without a period of at most 366 days; reversed payments are listed and not in the total; count before reading, then read in chunks and never hold 50,000 rows; measure time and heap of the largest file; the texts in three languages.
> 6. Business defaults Q1 to Q23 are applied, not approved. A new question gets the recommended default and the mark "Default applied, product owner to review".
> 7. Finish with `plan-check`, `handoff` and your own ▶ START NEXT AGENT block (next: `developer` for slice 5, T-25).

---

# Slice 4: payments and expenses as Excel (T-22 to T-24)

Built on the default of Q11 ("yes, export them"): **default applied, product owner to review, not approved**.

## S4.1 Task checklist
| Task | Commit | Result |
|---|---|---|
| [x] T-22 `PaymentExportService`, E9 | `03b14fc`, `c535d30` | ✅ |
| [x] T-23 `ExpenseExportService`, E10, contract | `87fc4ad` | ✅ |
| [x] T-24 "Export" on S-30 and S-45, "Financial year" on S-45 | `f059781` | ✅ |

## S4.2 Files
- **Backend, new:** `billing/service/PaymentExportService`, `expense/service/ExpenseExportService`, `common/export/RunningTotal`, `FilterCodes`, `ExcelAnswer`.
- **Backend, changed:** `PaymentController`, `ExpenseController` (`GET /api/v1/payments/export`, `/expenses/export`, `format=xlsx` only); `PaymentQueryService`, `ExpenseQueryService`, `ExpenseRepository`, `ExpenseListFilter` (list and file use the same filter and order); `HspRepository(Impl).inSteps`; `ExportGate`, `ExportKind`, `ExportProperties`, `ReportTexts`, `ErrorCode.EXPORT_PERIOD_REQUIRED`; `DuesExportService` (uses `FilterCodes`, same behaviour); `application.yml`, `messages*.properties`. **No migration, no new permission.**
- **Shared:** `api/payments.ts`, `api/expenses.ts`, `api/files.ts`, `format/expenses.ts` (`expenseYears`), `format/files.ts`, texts in `en`, `hi`, `mr`, contract and types.
- **Web:** `PaymentsListScreen`, `ExpensesListScreen`, `ExportButtons` (`excelOnly`). **Mobile:** nothing.

## S4.3 Reuse
`ExportGate`, `ReportDocument`, `inChunks`, `@SortParameter`, `FinancialYear`, `HarmlessCellsCheck`, `PoisonedDocument`, `ExportButtons`, `exportProblemText`. New pieces are in the registry (yes).

## S4.4 Existing tests that were changed (AC-13.9)
None was removed, skipped or loosened.

| Test | Change | Reason |
|---|---|---|
| `ExportGateTest` | one more constructor argument | `ExportProperties` has `max-days` |
| `ReportTextsTest` | also modes, statuses, kinds of reversal, titles | new texts, same words as the screens |
| `ReportPermissionMatrixIT`, `BillingPermissionMatrixIT`, `ExpensePermissionMatrixIT` | the two new addresses | hand-written tables |
| `ReportSpeedIT` | the two largest files and one row more | N-2, AC-10.5 |
| `ExpensesListScreen`, `ExportButtons`, `files`, `expenses`, `reports` tests | new cases | T-24 |

## S4.5 Results
| Suite | Where | Result |
|---|---|---|
| Unit tests of the export classes | local, own copy | 30 of 30 |
| 12 integration classes of the two files, permissions, lists | local, own copy | 60 of 60 |
| Speed, guard rails, texts, isolation (21 classes) | local, own copy | 387 of 387 |
| Shared: calls, formats, texts | local | 220 of 220 |
| Web: export buttons, expenses, payments | local | 28 of 29; one new case expected "Clear filters" on a filled list, where the screen has never had it; test data corrected, that file then 12 of 12 |
| Types, lint | local | clean. `format:check` complains only about the untracked folder `Claude outputs/`, which is not ours |
| Everything | CI 51948846102 on `f059781`, last commit of product code | ✅ four jobs green: 1,451 unit, 1,933 of 1,934 integration with 1 skipped as before, 1,001 shared, 696 web, 397 mobile, 118 browser tests, 0 failed |
| Everything, with one more assertion in a test | CI 51951485441 on `c535d30`, last code commit | ✅ four jobs green on the first try, the same numbers, 0 failed |

**A red run that was not ours to cause:** CI 51945493780 (`b132690`, only documents of slice 3) failed in `NoticeTimingIT.sixThousandReaders`: 6,000 of 6,001 pushes sent, one had "no answer from the provider in time" on the busy runner and was waiting for its next try. Second try of the same run: green. The test was not changed. For the Manager: it can happen again.

**Measured**

| File | Rows | Size | Time |
|---|---|---|---|
| Payments, long texts, own server with `-Xmx512m`, from the press to the saved file | 50,000 | 4.2 MB | 16.4 s (server 15.5 s) |
| Expenses, the same | 20,000 | 1.4 MB | 3.2 s (server 2.7 s) |
| Payments / expenses, short texts, `ReportSpeedIT` local | 50,000 / 20,000 | 2.6 MB / 0.86 MB | 11.9 s / 2.2 s (limits 60 s / 30 s) |
| The same on CI | | the same | 7.8 s / 1.6 s |

Heap, smallest `-Xmx` tried that was enough for a program that only makes the file: 50,000 payments 20 MB (16 MB: not enough); two at once 32 MB; 20,000 expenses 16 MB (less was not tried). Rows without a database, so the memory of JPA is not in it. On the real server the heap in use after a garbage collection was at most 259 MB during the payments file and 130 to 150 MB before and after it. Budget 64 MB for each file. Offset reads did not get slow (R-6): no keyset read.

**Looked at in a real browser with a real server** (Chrome; own server, database and mail box; 50,000 payments, 20,000 expenses): "Export" without days and with 395 days asks for the period and sends nothing; with days the file is saved; Mode "Cheque" and search "B-" give the 25,000 rows of the filtered list; S-45 as month and as year, "Financial year" empties "Month"; with neither it asks for the period. 12 pictures (en, hi, mr; 1280 and 390 px): nothing scrolls sideways, no raw text key. Console: the known 401 of the login page and one 404 whose address was not caught, most likely the missing `/favicon.ico` of slice 3.

**The 5 files were opened with openpyxl:** columns in the order of AC-10.1 and AC-10.3; 49,000 live payments, ₹7,28,68,459.00, 1,000 reversed ones listed and not counted; 19,500 counted expenses, ₹1,13,59,987.00; both equal the screen, the database and my own sum of the rows; amounts and days are typed cells; `=HYPERLINK(...)`, `@SUM(A1)`, `-2+3`, `+1 ...` are plain text; no formula, no link; filters in the first rows; an empty result gives "No rows match". Five audit rows, codes only, "searchUsed" instead of the text. **Not opened in Microsoft Excel or LibreOffice** (not on this computer).

**Wrong code on purpose** (own copy, unchanged control green first): reversed payments counted; every expense counted; "Reversed on" in UTC; the search not named in the file; the number in the total row not set back to zero for a second reading. Four turned a test red at once; the last one stayed green, so `RunningTotalTest` got the missing assertion (`c535d30`) and now turns red.

**Not run:** two full files at once on the real server and the 15 minutes beside uploads (AC-11.10, T-26); Playwright tests of F-012 (T-27); a full local run (CI is the full run).

## S4.6 Deviations from the design, limitations
1. Design 5.3 reads expenses with "the specification of the list", but that list has a JPQL query. The file uses the same filter text through `findStep` / `countOf` and `inSteps`. Same intent: file and list cannot match different rows.
2. The number of live payments stands in the text of the total row ("Total of 49000 payments (reversed payments are not counted)").
3. "At most 366 days apart" is taken literally: 1 January 2026 to 2 January 2027 is allowed, 3 January is not.
4. "From" after "to" gives an empty file, as the list gives no rows.
5. The cases of `PaymentsListScreen.test.tsx` in the design are in `ExportButtons.test.tsx`; `ExportAuditIT` is in the two file tests.
6. AC-10.5 is tested with the real limits (50,001 and 20,001 rows), not with lowered ones.
7. The export takes what the list shows; a search text typed less than a moment before the press is not in the file yet (as slice 3).
8. "Financial year" offers the years of the months in the month filter.
9. No new business question, no new default. The Hindi and Marathi texts are drafts (B-024).

**Run it:** `mvn -q -Dtest='RunningTotalTest,PaymentExportDocumentTest,ExpenseExportDocumentTest' -Dit.test='PaymentExportIT,ExpenseExportIT' -Dsurefire.failIfNoSpecifiedTests=false verify` in `backend`; `pnpm --filter @hsp/web exec vitest run src/components/documents src/components/expenses`. By hand: log in as the first admin, "Billing" then "Payments", or "Expenses".

## S4.7 Self-verification
| ID | Status | Evidence |
|---|---|---|
| T-22, T-23, T-24 | ✅ | S4.1 |
| AC-10.1 | ✅ | `PaymentExportIT.everyPaymentOfThePeriodInTheOrderOfTheList`, `theFiltersOfTheList`, `withoutAPeriodNoFile`; `PaymentExportDocumentTest.theColumns`; `ExportButtons.test.tsx` (S-30); browser |
| AC-10.2 | ✅ | `aReversedPaymentIsMarkedAndNotInTheTotal`; `PaymentExportIT` (total against the list); opened file |
| AC-10.3 | ✅ | `ExpenseExportIT.theMonthAndTheYearAsTheListShowsThem`, `theFiltersOfTheListAndTheNumberOfFiles`; `ExpensesListScreen.test.tsx` "a month or a financial year, never both" |
| AC-10.4 | ✅ | `ExpenseExportDocumentTest.theColumns`; opened file: no link, no picture |
| AC-10.5 | ✅ | `ReportSpeedIT.listFile`: 50,001 and 20,001 rows refused; the text on S-30 in `ExportButtons.test.tsx` |
| AC-10.6 | ✅ | the three permission tables: 403 for everybody else. The button is on S-30 and S-45 only, which need the same permissions |
| AC-10.7 | ✅ | the rows below |
| AC-8.2, 8.6 to 8.9 | ✅ for these files | `PaymentExportIT`, `ExpenseExportIT` (names, first rows, "No rows match"), both `...DocumentTest`; labels are English constants |
| AC-11.1, 11.2 | ✅ | `everyTextOfTheExcelFileIsHarmless`, `typedTextsStayAsTheyAreAndDoNothing`; pdf, csv, xls and empty format answer 400 |
| AC-11.3, 11.4, 11.6, 11.7, 11.8, 11.11 | ✅ | the gate of slice 3 (`ExportGateIT`, `ExportGateTest`); the audit rows of these files in the two file tests |
| AC-11.5 | ✅ | permission tables; `nothingOfAnotherSociety` in both |
| AC-11.9 | ⚠️ | rows, size, time and heap measured; memory of the server T-26 |
| AC-11.10 | ❌ not run | T-26 |

**Self-check list**
1. Every viewer: all roles and unions in the permission tables; residents (owner, tenant, family member) get 403 for both files. No column with a mobile number, an e-mail address or an allocation.
2. Traps: Excel only; count before reading; steps of 1,000 rows; the total is read after the rows (`addsUpWhatWasRead`); the export never runs inside a transaction (slice 3).
3. Deviations against the permission table: none touches it.
4. Inputs: missing, empty, impossible and too long periods, month and year together, unknown mode, order and format, a search text that is too short or too long, formulas and HTML.
5. Screens: S4.5.
6. Nothing weakened: S4.4.
7. Clean push: S4.5.

## ▶ START NEXT AGENT
| | |
|---|---|
| **Next agent** | `developer` (slice 5) |
| **Feature** | F-012 Admin dashboard & reports, folder `docs/features/F-012-admin-dashboard-reports/` |
| **Branch** | `feature/F-012-admin-dashboard-reports` (base `housing_society_1`) |
| **Ready to start?** | ✅ Yes: slice 4 is built, CI run 51951485441 is green |
| **Command** | `/next-step F-012` |
| **Waiting on you** | Nothing blocks. Q1 to Q23 have the default applied, product owner to review, none approved. Q11 is now built on its default: a "no" means taking the two files out again |

**Copy-paste prompt:**
> Use the **developer** agent for **F-012 Admin dashboard & reports** (`docs/features/F-012-admin-dashboard-reports/`).
> 1. Read first: `CLAUDE.md` → `docs/PROJECT_PLAN.md` (row F-012) → `01-requirements.md` (US-12, AC-3.5, AC-3.9, sections 4a and 8) → `02-design.md` (section 6.2 with the table of links, the part about the phone in section 6, section 9 "Slice 5" and "Order and traps", sections 10 and 11) → `docs/FEATURE_REGISTRY.md` (`DASHBOARD_LINKS`, `pickFilters`, the menu, the mobile components) → `03-dev-notes.md` (parts "Slice 2" and "Slice 4") → the latest note in `HANDOFF.md` (developer → developer, slice 5).
> 2. Work on branch `feature/F-012-admin-dashboard-reports` (`git switch feature/F-012-admin-dashboard-reports`). Never commit to `housing_society_1`.
> 3. Check before starting: `03-dev-notes.md` shows T-22 to T-24 done, CI run 51951485441 is green, the plan status of F-012 is "In development", no uncommitted change in tracked files (the untracked folder `Claude outputs/` belongs to another feature: leave it, never commit it). If any is false, stop and report BLOCKED.
> 4. Your task in this run: **slice 5 only**, T-25 (the dashboard on the phone) → code and tests, one commit or more, pushed, CI green, a part "Slice 5" in `03-dev-notes.md`.
> 5. Focus on: AC-12.1 to 12.4 and AC-3.5. Reuse: the shared calls and hooks of the dashboard, `DASHBOARD_LINKS`, `pickFilters`, the menu with `webOnly`, the list screens of the phone. Watch out: each part is asked only when the person has its permission (the Treasurer no complaints, a Committee member no money, residents nothing); "Dashboard" is hidden on the phone until now, "Reports" stays web only; no export function in the phone app (`noExportOnThePhone.test.ts`; `packages/shared/api` now has them for the reports, dues, payments, expenses and flats); 390 px with ₹99,99,999.99, Hindi and Marathi.
> 6. Business defaults Q1 to Q23 are applied, not approved. A new question gets the recommended default and the mark "Default applied, product owner to review". Nothing can be tried on a real phone: DC-16 stays open and is never reported as passed.
> 7. Finish with `plan-check`, `handoff` and your own ▶ START NEXT AGENT block (next: `developer` for slice 6, T-26 to T-28).

# Slice 5: the dashboard on the phone (T-25)

## S5.1 Task checklist
| Task | Commit | Result |
|---|---|---|
| [x] T-25 S-59 on the phone, menu, link filters of dues and complaints, no export | `d509a9c`, `eff985d` | ✅ (real phone: DC-16, not passed) |

## S5.2 Files
- **Mobile, new:** `app/(app)/dashboard.tsx`; `components/reports/DashboardScreen`, `components/list/Figure`, `components/list/Loaded`, `lib/useAskAgainOnReturn`; tests `DashboardScreen.test.tsx`, `noExportOnThePhone.test.ts`; `test/appSources.ts`.
- **Mobile, changed:** `app/(app)/_layout.tsx`, `dues/index.tsx`, `complaints/index.tsx` (filters from the address); `DuesListScreen`, `AllComplaintsScreen` (`initial`); `ListScreen` (uses `LoadFailed`, looks the same).
- **Shared:** `auth/menu.ts` ("Dashboard" is no longer `webOnly`); `format/figures.ts` (moved from the web, where it was `reportTexts.ts`); `test-data/dashboard.ts` (moved from the web test data).
- **Web:** only the imports of the two moved files. **Backend, database, contract, translations:** nothing.

## S5.3 Reuse
The hooks and types of the web dashboard, `DASHBOARD_LINKS`, `linkFilters`, `selectableMonths`, `ChoiceField`, `DetailsList`, `RequirePermission`, `useListState` with `base`. New pieces are in the registry (yes).

## S5.4 Existing tests that were changed (AC-13.9)
None was removed, skipped or loosened.

| Test | Change | Reason |
|---|---|---|
| `AllComplaintsScreen.test.tsx` | the property is `initial: { pastTarget: 'true' }` instead of `pastTarget: true` | the screen takes every filter of a link; same assertions |
| `noOtherStorage.test.ts` | takes the list of files from `appSources` | used by two tests now; same files, same assertions |
| `menu.test.ts` | new cases for the phone | T-25 |
| `reportTestData.ts` (web) | the dashboard answers come from `packages/shared/test-data` | both apps use them; same values |

## S5.5 Results
| Suite | Where | Result |
|---|---|---|
| Mobile, all | local, `d509a9c` | 434 of 434 (52 files) |
| Mobile: dashboard | local, `eff985d` | 34 of 34 |
| Shared: formats, menu, lists, calls, texts | local | 367 of 367 |
| Web: reports, links, export buttons | local | 57 of 57, then 54 of 54 after the test data moved |
| Types, lint | local | clean |
| Everything | CI 51956174838 on `eff985d`, last code commit | ✅ four jobs green on the first try: 1,451 unit, 1,933 of 1,934 integration with 1 skipped as before, 1,013 shared, 696 web, 434 mobile, 118 browser tests, 0 failed |

CI 51955380871 on `d509a9c` was stopped by the next push and has no result. CI 51953356988 on `886aa44` (documents of slice 4) is green.

**Wrong code on purpose**, all nine turned a test red: complaint figures asked for without the permission; the income part shown to everyone; no new request after "back"; the amount cut to one line; Advances as a link; the dues list ignores the link; "Clear filters" goes back to the link; a hidden category filter set from an address; an export function imported.

**Not run:** the app on a real phone, a simulator or an emulator (DC-16 open, not passed); no picture of the phone screen exists; Maestro; Playwright tests of F-012 (T-27).

## S5.6 Deviations from the design, limitations
1. **Added:** the dashboard asks again when the person comes back from a list (`useAskAgainOnReturn`). On the phone the screen stays alive under the list, and AC-3.10 wants the present state. When the app itself comes back from the background nothing is asked; the today figures carry "As on".
2. `/complaints` on the phone takes status, "Unassigned" and "Past target" from an address, not category and days: the phone has no such filters, and a filter nobody can see would hide complaints.
3. The dues list on the phone keeps its title "Pending dues" also with "Overdue only": requirements section 6 puts the heading of AC-6.4 on the web list. The dashboard of the phone has the heading and the line. **For the tester and the Manager:** if the phone list should have them too, it is a few lines.
4. The categories are lines without a link: "₹18,450.75 (Expenses: 2)".
5. **What the 390 px test proves:** no text is limited to a number of lines, shrunk, given a fixed size or put beside another one without wrapping, and ₹99,99,999.99 fits even when every character is as wide as the letters are high. It does not draw the screen.
6. "Clear filters" on the phone appears only when the list is empty, as before; single filters are switched off with "All".
7. No new business question, no new default. Q1 to Q23 stay "Default applied, product owner to review". The Hindi and Marathi texts are the ones of slice 2, drafts (B-024).

**For the Manager, proposed backlog item (not in the plan yet):** `NoticeTimingIT.sixThousandReaders` failed once in CI 51945493780 (one of 6,001 pushes had "no answer from the provider in time" on a busy runner and was waiting for its next try) and passed when the run was repeated. Not caused by F-012, not changed. It can turn CI red again by chance. Severity Low.

**Run it:** `pnpm --filter @hsp/mobile exec jest src/components/reports src/lib/noExport`. By hand: `mobile/README.md`, log in as the first admin, menu "Dashboard".

## S5.7 Self-verification
Tests without a file name are in mobile `DashboardScreen.test.tsx`; it opens the real app folder with the real menu, guards and lists on a made-up server.

| ID | Status | Evidence |
|---|---|---|
| T-25 | ✅ | S5.1 |
| AC-12.1 | ✅ by tests | parts and requests of five roles and unions, order, figures and lines word by word, month chooser; same hooks and addresses as the web |
| AC-12.2 | ✅ by tests | "only the figures the table marks for the phone are links"; nine links pressed, the list asks with exactly the filters `OneSourceIT` compares |
| AC-12.3 | ✅ | `menu.test.ts`, "it has no Reports", `noExportOnThePhone.test.ts` (finds new export functions by their name) |
| AC-12.4 | ⚠️ tests ✅, real phone not run | 390 px test in English, Hindi, Marathi (S5.6 no. 5); **DC-16 is not passed** |
| AC-3.5 | ✅ web and phone | phone: owner, tenant, family member, owner + family member: no menu entry, "You do not have access", no figure asked; `menu.test.ts`; server: `ReportPermissionMatrixIT` |
| AC-3.1 to 3.4, 3.7, 3.10 to 3.12 on the phone | ✅ | the groups "who sees which part", "links" (back from a list), "month and failures", "an empty society" |
| AC-4.8, 5.3, 5.4, 5.8, 6.4 (dashboard), 7.1, 7.2 on the phone | ✅ | group "the figures" |
| AC-13.6, 13.8 on the phone | ✅ | no raw key in three languages; spoken names with "minus" and the target |
| AC-13.9 | ✅ | S5.4 |

**Self-check list**
1. Every viewer: Society Admin, Treasurer, Committee member, unions, Owner, Tenant, Family member. Residents ask for no figure, whatever their flat or dates.
2. Traps of design 6.1: no sum in TypeScript (the totals in the test data are not the sum of their rows); hidden parts are not asked for; a missing figure has no line and is never ₹0.00; the word "minus".
3. Deviations against the permission table: none touches it.
4. Inputs: HTML, `1e2`, unknown bands and foreign parameters in an address are ignored.
5. Screens: tests only; no picture of the phone, see "Not run".
6. Nothing weakened: S5.4.
7. Clean push: S5.5.

## ▶ START NEXT AGENT
| | |
|---|---|
| **Next agent** | `developer` (slice 6, the last one) |
| **Feature** | F-012 Admin dashboard & reports, folder `docs/features/F-012-admin-dashboard-reports/` |
| **Branch** | `feature/F-012-admin-dashboard-reports` (base `housing_society_1`) |
| **Ready to start?** | ✅ Yes: slice 5 is built, CI run 51956174838 is green. The run of AC-11.10 also needs mains power and about 4 GB of free memory; without them it is reported as not run |
| **Command** | `/next-step F-012` |
| **Waiting on you** | Nothing blocks. Q1 to Q23 have the default applied, product owner to review, none approved. Helpful for slice 6: mains power, and other programs closed so that about 4 GB are free |

**Copy-paste prompt:**
> Use the **developer** agent for **F-012 Admin dashboard & reports** (`docs/features/F-012-admin-dashboard-reports/`).
> 1. Read first: `CLAUDE.md` → `docs/PROJECT_PLAN.md` (row F-012 and the risk about exports beside uploads) → `01-requirements.md` (AC-1.3, 1.11, 3.9, 11.9, 11.10, 13.7 to 13.10) → `02-design.md` (D-11, sections 5.5 and 6.2, section 9 "Slice 6" and "Order and traps" no. 13, sections 10 and 11) → `03-dev-notes.md` (all "Limitations" and "Self-verification" parts, "Slice 5") → the latest note in `HANDOFF.md` (developer → developer, slice 6).
> 2. Work on branch `feature/F-012-admin-dashboard-reports` (`git switch feature/F-012-admin-dashboard-reports`). Never commit to `housing_society_1`.
> 3. Check before starting: `03-dev-notes.md` shows T-25 done, CI run 51956174838 is green, the plan status of F-012 is "In development", no uncommitted change in tracked files (the untracked folder `Claude outputs/` belongs to another feature: leave it, never commit it). If any is false, stop and report BLOCKED.
> 4. Your task in this run: **slice 6 only**, T-26 (load tool with exports and the 15-minute run), T-27 (Playwright flow and screenshots), T-28 (registry, notes with the AC table, CI times) → commits per task, pushed, CI green, a part "Slice 6" in `03-dev-notes.md`, status "Dev done".
> 5. Focus on: AC-3.9, 11.9, 11.10, 13.7, 13.8, 13.10, 1.3, 1.11, 13.9. Reuse: `tools/load-test`, `win.py`, the existing Playwright helpers, `DASHBOARD_LINKS`. Watch out: change no mark and no memory figure to make the run pass; a run that cannot be made is reported as not run (AC-11.10 not met, stage DONE WITH ISSUES), never as passed; do not touch the user's containers and ports.
> 6. Business defaults Q1 to Q23 are applied, not approved. A new question gets the recommended default and the mark "Default applied, product owner to review". Nothing can be tried on a real phone: DC-16 stays open and is never reported as passed.
> 7. Finish with `plan-check`, `handoff` and your own ▶ START NEXT AGENT block (next: `tester`).

---

# Slice 6: the proofs (T-26 to T-28)

## S6.1 Task checklist
| Task | Commit | Result |
|---|---|---|
| [x] T-27 browser flow, screenshots | `b41b644` | ✅ |
| [x] T-26 load tool with exports, the 15-minute run | `61e557b` | ✅ the run was made; P1, P2 and P3 pass |
| [x] T-28 registry, this AC table, CI times, changed tests | documents commit after `61e557b` | ✅ |

T-27 came first because free memory was short.

## S6.2 Files and reuse
- **Browser tests, new:** `web/e2e/report-world.ts` (data and hand-worked figures), `xlsx.ts` (reads a file HSP made), `reports.spec.ts` (5 tests), `reports.screens.spec.ts` (1 test).
- **Web, changed:** `DuesListScreen`: at 390 px the three amounts under a flat had no name (AC-13.8); now "Opening dues: ₹300.30" and so on. The amount headings stand right, above their amounts.
- **Load tool:** `Load.java`, `env.sh`, `seed.sh`, `seed.sql`, `win.py` (prints the export lines), `README.md`. **No mark changed.**
- **Backend, mobile, shared, contract, database:** nothing.
- **Reused:** `logIn`, `logInAsAdmin`, `checkScreen`, `setLanguage`, `sql`; the threads, accounts, sampler and marks of the load tool. New pieces are in the registry (yes).

## S6.3 The run of AC-11.10, 26 December 2026
A fresh server in a container of 1,712 MB, `-Xmx512m`, `MALLOC_ARENA_MAX=2`, 6 of 12 processors. The jar was built from the branch; its backend code is that of `c535d30`. The usual load (6 upload threads, 200 readers) and 2 export threads without a pause, about 901 s. Mains power in all 17 readings, no gap in the samples above 6 s. Free memory of the computer: 3.7 GB before the containers started, 1.1 to 1.8 GB during the run. That is less than the 4 GB asked for; the container had its full memory and cannot use swap.

| Mark | Result | Figure |
|---|---|---|
| **P1** not stopped | ✅ | `oom_kill` 0, 0 restarts |
| **P2** no 500 | ✅ | 0 answers 500 (uploads, exports, readers), no `OutOfMemoryError` |
| **P3** at most 90 % (1,540.8 MB) | ✅ | highest **1,391.1 MB = 81.3 %**, 149.7 MB below the mark; F-009 without exports: 1,363 MB |
| P5, G1, G2 | not judged | need 120 minutes (design D-11). `win.py` prints P5 as "MISSED" for this reason |

| File, the largest allowed | Made | Size | Slowest |
|---|---|---|---|
| Payments, Excel, 50,000 rows | 19 | 4.6 MB | 55.4 s |
| Dues, PDF, 2,000 rows, long names in Devanagari | 20 | 355 KB | 38.2 s |
| Dues, Excel, 10,000 rows | 18 | 489 KB | 35.3 s |
| Expenses, Excel, 20,000 rows | 19 | 1.9 MB | 7.4 s |
| Collections and expenses, Excel / PDF | 18 / 18 | 5 KB / 21 KB | 3.2 s / 1.8 s |
| Complaint statistics, Excel / PDF | 18 / 18 | 4 KB / 18 KB | 2.9 s / 0.5 s |

148 export requests, 148 whole files, no 409 and no 429. Both threads waited for a file at the same moment for 884 s.
Uploads: 791, of them 325 accepted, 324 answered 503 (both picture places taken; the same number of ERROR lines in the log, no other ERROR), 142 answered 422.

**What the run also shows, for the Manager: exports slow the uploads down.** The server had too little processor time for both.
- 325 pictures were accepted in 15 minutes; the F-009 run accepted 5,260 in 120, about twice as many a minute.
- Of the 50-megapixel pictures that got a place, 97 of 98 were refused with 422; in the F-009 run 155 of 1,115. Of those of 25 megapixels 22 of 102; in the F-009 run 43 of 1,142. The cause is most likely the limit of 6 seconds for reading a picture: the same files are accepted on a quieter server. It was worked out from these numbers, the log does not name it. The other 23 answers 422 are the hostile test picture, which must be refused. The person reads that the picture cannot be read, although it is fine. Ordinary phone photos (`phone1` to `phone3`) were never refused with 422.
- This is the worst case: two of the largest files all the time, with the load generator, database and storage on the same laptop. No mark covers it. Proposed as a backlog item (S6.7).

A try of 2 minutes before it (21 files, highest 1,333.9 MB, no 500) only showed that the tool works. There was one real run; no run was thrown away.

## S6.4 Results
| Suite | Where | Result |
|---|---|---|
| `reports.spec.ts`, `reports.screens.spec.ts` | local, production build, own server | 6 of 6 |
| The same with `payments`, `complaints`, `residents`, `expenses` | local, final code | 11 of 11 |
| Web: payments, reports | local | 99 of 99 |
| Types, lint, format of the changed files | local | clean |
| Everything | **CI 51961428767 on `61e557b`, the last code commit** | ✅ four jobs green on the first try: 1,451 unit, 1,933 of 1,934 integration with 1 skipped as before, 434 mobile, 124 browser tests (118 + 6), shared and web green, 0 failed |

**On the way:** the clean-up of my test data failed once, because the server had reminded the committee of the late complaints meanwhile; it now removes these messages. The first try of the web unit tests did not start (no worker answered on the busy computer, no test ran); with two workers they are green.

**Wrong code on purpose:** the link of a row "31 to 60 days" without its days turned `reports.spec.ts` red ("Flats 24", expected 6).

**Pictures:** 54 (9 screens, 3 languages, 1280 and 390 px). I looked at the dashboard and S-60 in English at 1280 px, seven screens in Hindi at 390 px, six in Marathi at 1280 px, the dashboard in Marathi at 390 px; the others were checked by the test only. No page scrolls sideways, no raw text key, amounts up to ₹99,13,423.56 are whole. The bills table scrolls inside its frame at 390 px. The pictures are not in the repository; `E2E_SCREENSHOT_DIR=<folder> pnpm --filter @hsp/web e2e reports.screens` makes them again.

## S6.5 Times of the CI jobs, measured again (AC-1.3)
The last 13 green runs of the branch with F-012 code, in seconds:

| Job | Lowest | Highest | Last code commit | Limit |
|---|---|---|---|---|
| `backend` | 154 | 197 | 166 | 1,800 |
| `backend-integration` | 615 | **994 = 16.6 min** | 739 | 1,800 |
| `frontend` | 169 | 288 | 286 | 1,200 |
| `e2e` | 674 | 876 | 876 | 1,800 |

No job is above 20 minutes, so nothing more is split.

## S6.6 Existing tests that were changed, the whole feature (AC-1.11, AC-13.9)
None was removed, skipped or loosened. The lists with reasons: section 4, S1.4, S2.4, S3.4, S4.4, S5.4. Slice 6 adds one case to `DuesListScreen.test.tsx`; its old cases are untouched. The one skipped integration test was skipped before F-012.

## S6.7 Deviations from the design, limitations, proposals
1. **The run is harder than D-11 asks:** the dues file has 10,000 flats (the most the server allows), not 2,000, and the people who export are Treasurer and Committee member, because a Treasurer alone may not have the complaint statistics.
2. The test data of the browser tests are written into the database, not typed in through the screens: dues that are 120 days old cannot be typed in today.
3. The links of the today figures on S-60 are the same component as on the dashboard and were not pressed a second time.
4. No new business question, no new default. Q1 to Q23 stay "Default applied, product owner to review". The Hindi and Marathi texts are drafts (B-024).

**Proposed backlog items for the Manager (not in the plan yet):**
- *Heavy pictures beside large exports* (S6.3): a good picture of 25 or 50 megapixels can be refused with "cannot be read" when the server is busy. Ideas: another text and "try again" for the time limit, or one export at a time (`HSP_EXPORT_MAX_CONCURRENT=1`). Severity Low.
- *Bills list at 390 px in Hindi and Marathi:* the words of the column "Payment" break inside a word. Older than F-012 (F-005). Severity Low.
- *`NoticeTimingIT`* failed once by chance (S5.6). Severity Low.
- *Maven cache* starts empty after a change of `pom.xml` (section 5.1). Severity Low.

**Not run:** a real phone (DC-16 open), Microsoft Excel, a full local run (CI is the full run), a 120-minute run with exports.

**Run it:** browser tests as in `web/README.md`, then `pnpm --filter @hsp/web e2e reports`; the load as in `tools/load-test/README.md`, "With exports". Test people of the browser tests: Tanvi Desai (Treasurer) 9000001201, Chetan Rao (Committee member) 9000001202, Omkar Sawant (Owner) 9000001203; they exist only while the tests run.

## S6.8 All 114 acceptance criteria
**Met: 111 · partly met: 2 · not met: 1.** Partly: AC-1.4, AC-12.4. Not met: AC-2.6, the security tester's part.
"Sn" is the section of these notes with the test names. All tests named there ran in the CI run of S6.4.

| AC | Status | Evidence |
|---|---|---|
| 1.1, 1.2 | ✅ | section 10 |
| 1.3 | ✅ | section 5.1 (10 runs, split); measured again after the last test: S6.5 |
| 1.4 | ⚠️ | section 5.2: list built once, limit unchanged. A key missing in Hindi or Marathi turns `translations.test.ts` red, not `keys.test.ts`, before and after |
| 1.5 to 1.10 | ✅ | sections 1, 5.2, 5.3, 6 |
| 1.11 | ✅ | section 4; the complete list: S6.6 |
| 2.1 to 2.5, 2.7 | ✅ | sections 5.4, 10; ADR-010 |
| 2.6 | ❌ open | the security tester repeats AC-2.1 and AC-2.2; this is his stage |
| 3.1 to 3.4 | ✅ | S1.9, S2.7, S5.7; in the browser `reports.spec.ts` (Treasurer, Committee member) |
| 3.5 | ✅ | S1.9, S2.7, S5.7; `reports.spec.ts` (Owner: no menu entry, four pages refused) |
| 3.6 | ✅ | `ReportPermissionMatrixIT` |
| 3.7, 3.8, 3.10 to 3.13 | ✅ | S1.5, S1.9, S2.7 |
| 3.9 | ✅ | `reports.spec.ts`: 21 links of the dashboard and 11 of the complaint statistics pressed, each list has the same number; the test compares the links it pressed with all links of the page. `OneSourceIT` on the server |
| 4.1 to 4.7, 4.9 to 4.11 | ✅ | S1.9, S2.7; `reports.spec.ts` |
| 4.8 | ✅ | S2.7 (screen), S3.7 (files) |
| 5.1 to 5.9 | ✅ | S1.9, S2.7, S3.7 |
| 6.1 to 6.7 | ✅ | S1.9, S2.7, S3.7; `reports.spec.ts` (four rows, 24 flats) |
| 7.1 to 7.9 | ✅ | S1.5, S1.9, S2.7, S3.7; `reports.spec.ts` |
| 8.1 to 8.9 | ✅ | S3.7, S4.7; `reports.spec.ts` opens the saved Excel file. Not opened in Microsoft Excel (not on this computer) |
| 9.1 to 9.6 | ✅ | S3.7 |
| 10.1 to 10.7 | ✅ | S4.7. Built on the default of Q11 |
| 11.1 to 11.8, 11.11 | ✅ | S3.7, S4.7 |
| 11.9 | ✅ | limits and sizes in design 5.5, S3.5, S4.5 and the README; a third export waits or is refused (`ExportGateTest`); the memory of the whole server: S6.3 |
| 11.10 | ✅ | S6.3: 901 s, 0 answers 500, not stopped, highest 81.3 % |
| 12.1 to 12.3 | ✅ | S5.7 |
| 12.4 | ⚠️ | tests at 390 px in three languages pass; no real phone was used, **DC-16 is not passed** |
| 13.1 to 13.6 | ✅ | S1.9, S3.7, S4.7. Hindi and Marathi are drafts (B-024) |
| 13.7 | ✅ | `reports.screens.spec.ts`: 54 pictures, looked at (S6.4) |
| 13.8 | ✅ | `reports.screens.spec.ts` (every link, button and column has a name), S2.7, `DuesListScreen.test.tsx` "names each amount" |
| 13.9 | ✅ | S6.6 |
| 13.10 | ✅ | `reports.spec.ts`, five tests |

**Tasks:** T-1 to T-28 ✅ (checklists in section 1 and S1.1 to S6.1).

## S6.9 Self-check list
1. Every viewer: Treasurer, Committee member and Owner in the browser; all roles and unions in the permission tables; tenant, family member and former resident get 403 (no report depends on their dates).
2. Traps of the design: no. 13 kept (one real run, no mark changed, mains power recorded); the others in the slices.
3. Deviations against the permission table: none touches it.
4. Inputs: S1.9, S2.7, S3.7, S4.7, S5.7.
5. Screens: S6.4.
6. Nothing weakened: S6.6.
7. Clean push: S6.4.

---
# Rework 1: BUG-4 (Manager's review, round 1), 2026-12-26
**Only test code changed** (commit `1097669`): no product code, no limit in `SpreadsheetReader`, no order of the classes in the build, no smaller, skipped or repeated test.

## R1.1 What was changed
| File | Change |
|---|---|
| `HarmlessCellsCheck` (test helper) | Both places that open a file use one method, `open`. It lifts the two size limits of Apache POI (each part, each array) only while POI opens the file, and gives them back, also after an error. POI reads every sheet while it opens the file, so nothing else runs without the limits. It loads `SpreadsheetReader` first: otherwise the reader could set its limits in between, and the helper would then remove them for good |
| `HarmlessCellsCheckTest` (new, 3 tests, normal build) | Uses `SpreadsheetReader` first, then reads a sheet of 20,000 rows with the helper: all rows, every dangerous text; the limits are the same afterwards, also after a file that cannot be read. As a control, the import still refuses the same file as too large |

## R1.2 Red before, green after (local copy, one test process at a time)
| Run | Before | After |
|---|---|---|
| `HarmlessCellsCheckTest` | **red**, 2 of 3: "XML document structures must start and end within the same entity" | green, 3 of 3 |
| `FlatImportIT`, then `ReportSpeedIT`, one process | **red**, 1 of 15, same error in `listFile` | green, 15 of 15 |
| `ReportSpeedIT` alone | green (Manager, 2 of 2) | green, 1 of 1 |
| Unit classes for spreadsheets, documents and build rules | not run | green, 195 of 195 |
| 3 import and export classes first, then 6 file classes of F-012, one process | not run | green, 78 of 78 |

To get the import first, the order was set on the command line only (`-Dfailsafe.runOrder=alphabetical`); `pom.xml` has none.

**CI:** 51985817628 on `1097669`: green in all four jobs, first attempt (1,466 unit; 1,953 of 1,954 integration, 1 skipped as before). **In this run `ReportSpeedIT` was number 21 of 322 and the import and export classes came later (111 to 132), so this run does not show the case of BUG-4 with `ReportSpeedIT`.** That case is shown by `HarmlessCellsCheckTest`, green in the same CI run, and by the local run with `FlatImportIT` first.

## R1.3 Do other tests depend on this limit?
**No other test needed a repair.** Only `SpreadsheetReader` changes settings of POI.
| Tests that open a written file | Result |
|---|---|
| Through `HarmlessCellsCheck`: 7 unit classes, 7 integration classes | Repaired with the helper. Only `ReportSpeedIT` makes a file above the limit |
| With POI directly: `SpreadsheetTest`, `SpreadsheetSecurityTest`, `FlatExportIT`, `FlatImportIT`, `ImportExportTesterIT`, `SecurityImportExportIT` | Not affected: files of a few rows, far below 6 MiB. Left as they are, so they run under the limits of the import |
| `SpreadsheetLimitsTest`, `SpreadsheetHostileXmlSecTest`, `SpreadsheetManyRowsSecTest`, `SpreadsheetManySheetsSecTest` | Not affected: large files, but read by `SpreadsheetReader`, which sets its limits itself |
| `SpreadsheetTest.theZipLimitsOfTheLibraryAreOurs` | Needs the limits; loads the reader first, and the helper gives them back |

## R1.4 Self-verification
| Point of the fix list | Status | Evidence |
|---|---|---|
| Independent of what ran before | ✅ | R1.2 |
| Test code only; limits of the import stay | ✅ | `git diff dc86a3f 1097669`: two test files; `HarmlessCellsCheckTest` checks the four values |
| No fixed order, no smaller, skipped or repeated test | ✅ | `ReportSpeedIT` and `pom.xml` unchanged |
| A test in the normal build, red before and green after | ✅ | `HarmlessCellsCheckTest`, R1.2 |
| `ReportSpeedIT` behind an import test | ✅ | R1.2 |
| Records | ✅ | this part, registry row, ADR-010 |

Not run, because nothing there changed: tests of web, phone and `packages/shared` on this computer, the load run, a real phone (DC-16, not passed). Self-check list: points 1 to 5 do not apply (no screen, permission or input changed); 6: nothing weakened; 7: CI above.

## ▶ START NEXT AGENT
| | |
|---|---|
| **Next agent** | `manager` (final review, round 2) |
| **Feature** | F-012 Admin dashboard & reports, folder `docs/features/F-012-admin-dashboard-reports/` |
| **Branch** | `feature/F-012-admin-dashboard-reports` (base `housing_society_1`) |
| **Ready to start?** | ✅ Yes: BUG-4 repaired in test code only, "Rework 1" in `03-dev-notes.md`, CI 51985817628 green, status "Dev done" |
| **Command** | `/next-step F-012` |
| **Waiting on you** | Nothing blocks. When it suits you: section 6 of the review (public repository, F-012.1, required CI jobs, defaults Q1 to Q23, none approved) |

**Copy-paste prompt:**
> Use the **manager** agent for **F-012 Admin dashboard & reports** (`docs/features/F-012-admin-dashboard-reports/`), final review round 2.
> 1. Read first: `CLAUDE.md` → `06-manager-review.md` (sections 3 and 7) → `03-dev-notes.md`, part "Rework 1" → the latest note in `HANDOFF.md` (developer → manager).
> 2. Work on branch `feature/F-012-admin-dashboard-reports` (`git switch feature/F-012-admin-dashboard-reports`). Never commit to `housing_society_1`.
> 3. Check before starting: the plan status of F-012 is "Dev done" (rework 1), CI of the last commit has a result, no uncommitted change in tracked files (the untracked folder `Claude outputs/` belongs to another matter: leave it, never commit it). If any is false, stop and report BLOCKED.
> 4. Your task: check BUG-4 and the CI run, then decide on the sign-off → round 2 in `06-manager-review.md`, committed and pushed; on sign-off prepare the pull request to `housing_society_1`.
> 5. Focus on: BUG-4 only (`git diff dc86a3f 1097669`: two test files). No new tester or security round, because no product code changed. Watch out: a red `NoticeTimingIT` is B-081; DC-16 is open and never reported as passed; Q1 to Q23 are applied, not approved.
> 6. Finish with `plan-check`, `handoff` and your own ▶ START NEXT AGENT block.
