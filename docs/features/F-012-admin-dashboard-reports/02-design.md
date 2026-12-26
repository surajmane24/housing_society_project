# F-012 Admin dashboard & reports: Technical design
**Author:** architect · **Date:** 2026-12-26 · **Based on:** 01-requirements.md v1 (13 stories, 114 ACs, defaults Q1 to Q21 applied, none approved; Q22 and Q23 added by this design, see 0.4)

**Branch:** `feature/F-012-admin-dashboard-reports` · **Migrations:** `V27__complaint_closed_index.sql` (slice 1), `V28__export_attempts.sql` (slice 3); V26 is the latest on `housing_society_1` (checked 2026-12-26) · **ADRs:** new **ADR-018** (reports and exports); amended ADR-007, ADR-010, ADR-012, ADR-014; `ARCHITECTURE.md` updated

**How to read this:** section 0 holds the decisions (answers D-1 to D-11), what the code showed, and the new defaults. Sections 1 to 8 follow the template. Section 9 is the task list in seven slices; **slice 0 (US-1, US-2) is the first developer run, before any F-012 code.** Section 12 maps all 114 ACs to a task, an address or screen, and a named test.

**Nothing in this stage was run.** Documents only: no code, no spike, no test (the computer was on battery with little free memory). Every figure of time and memory below is an **estimate to be measured** by the task named beside it. Where the design rests on something not tried, it says so (section 11, R-1 to R-10).

---

## 0. Decisions

### 0.1 The design in ten lines
1. A new module **`com.hsp.report`** sits above `billing`, `expense` and `complaint`. It has **no table, no entity, no repository, no query**. It asks three figure services and puts answers together: `BillingFigures` (new, thin), `ExpenseFigures`, `ComplaintFigures`.
2. **One figure, one source (C-1):** the three lists get a `totals(filter)` method each, and `list(...)` itself calls it. The dashboard calls the same method with the same filter object the list would build. No second sum exists anywhere.
3. **One address per part, one permission per address** (D-1). A second permission can only take figures *out* of an answer, never add an address or a figure.
4. **No new permission** (D-4): the permissions of the lists are used (`DUES_VIEW`, `BILLS_VIEW`, `EXPENSES_VIEW`, `COMPLAINTS_MANAGE`).
5. A new generic component **`com.hsp.common.export`**: one description of a document (`ReportDocument`) is written as Excel or as PDF, so both files have the same content; `ExportGate` holds every limit, the audit row and the log line.
6. Every file is made inside **one transaction with one snapshot** (REPEATABLE READ), under a lock of the person, and returned as a whole (`byte[]`). Nothing is stored.
7. **At most 2 files are made at the same moment on one server**; a third request waits up to 10 seconds and is then refused with a text [Q22].
8. The list exports live with their lists (`/dues/export`, `/payments/export`, `/expenses/export`); the report files with the reports.
9. `SpreadsheetWriter` gets typed cells (amount, count, date, bold); `PdfDocument` gets a page set-up (landscape, header lines on every page). Both keep their existing behaviour for the flat export, the receipt and the bill.
10. Two small migrations: one index for "closed in a period", one technical table for "30 exports an hour".

### 0.2 Answers to the design questions
| ID | Answer |
|---|---|
| **D-1** | **One address per part:** `/dashboard/collections` (`DUES_VIEW`), `/dashboard/income-expenses` (`EXPENSES_VIEW`), `/dashboard/complaints` (`COMPLAINTS_MANAGE`). The build rule allows only `hasAuthority('X')` with one permission (`PRE_AUTHORIZE_IS_EXACTLY_A_PERMISSION`), so "any of these" cannot even be written. A part the person may not see is never asked for by the app and never worked out by the server (C-2). Two figures need a second permission and are **left out** (JSON `null`) without it: Billed and "Still outstanding" need `BILLS_VIEW` too; "Received from flats" and "Received minus spent" inside the expenses part need `DUES_VIEW` too (AC-5.8). Section 7.2 has the rule. "One part fails" (AC-3.12) is one failed request of three |
| **D-2** | `BillQueryService.totals(BillFilter)`, `PaymentQueryService.totals(PaymentFilter)`, `DuesListService.summary(DuesFilter)` and `DuesListService.overview()`. Each `list(...)` is changed to call its own `totals`/`summary`, so list and dashboard run **the same method**, not two that look alike. The filters become records (`BillFilter`, `PaymentFilter`, `DuesFilter`) built by the controller. `BillingFigures` is the public door for `com.hsp.report` (5.2) |
| **D-3** | New optional parameters `billDateFrom`, `billDateTo` on `GET /api/v1/bills` (both ends included; "from" after "to" → 400). **No new index:** `ix_bill_society_date (society_id, bill_date DESC)` exists since V20. A month of 2,000 bills is read through it; `ReportSpeedIT` proves the 3 seconds (AC-3.13) |
| **D-4** | **The existing permissions, no new one.** Dashboard part 1 and S-60: `DUES_VIEW`; part 2: `EXPENSES_VIEW`; part 3 and S-61: `COMPLAINTS_MANAGE`; dues and payments export: `DUES_VIEW`; expenses export: `EXPENSES_VIEW` (AC-10.6, AC-11.5: "the same permission as the screen"). A separate export right (like `FLATS_EXPORT`) was not taken: section 4a gives the export to exactly the people who see the list, so a second right would be a copy to keep equal; B-006 can split it later with one line per address. Recorded in ADR-018 |
| **D-5** | Section 5.5 and 7.4. Per person: one export at a time (in memory on the server, and a database lock `export:<society>:<member>` for several servers); 30 files an hour counted in the table `export_attempt`, shared by all servers. Per server: 2 at once (`hsp.export.max-concurrent`, default 2), wait 10 s, then 429. Largest files: table in 5.5. Rows are read in chunks of 1,000 and written with a window of 100 rows, so memory does not grow with the number of rows |
| **D-6** | `PdfDocument` gets `PageSetup` with **landscape A4** and header lines repeated on every page. The nine columns of the dues list fit on landscape (762 pt): shares 8, 9, 20, 11, 11, 11, 11, 10, 6. The reports S-60 (5 columns) and S-61 (3 columns) stay portrait. The existing table code already repeats the heading and never splits a row. 2,000 rows are about 60 pages; the time is measured in T-20 (target 20 s on CI, expected well below) |
| **D-7** | New cell values in `com.hsp.common.spreadsheet.Cells`: `money` (number cell, format `#,##0.00`), `count` (format `0`), `date` (date cell, format `dd-mmm-yyyy`), `bold(...)` of a text or one of these. A money cell refuses a scale above 2 or an absolute value of 10^13 or more, so no paisa can be lost in the 15 digits a spreadsheet number holds. A plain `BigDecimal`, `LocalDate` or text is written **exactly as today**, so the flat export and its re-import do not change (AC-2.4). No formula, ever (the build rule stays) |
| **D-8** | Three new methods in `ComplaintFigures` (5.4). The closing moment and the way are already stored: `complaint.closed_at`, `closed_how` (`CONFIRMED`, `AUTO`, `WITHDRAWN`), `rated_at`, `rating_stars`. Raised uses `ix_complaint_list`, ratings `ix_complaint_rated`. **New:** `ix_complaint_closed (society_id, closed_at) WHERE status = 'CLOSED'` in V27. Three grouped queries over one year of at most 50,000 rows; `ReportSpeedIT` proves the 3 seconds (AC-7.9) |
| **D-9** | One transaction per file with isolation REPEATABLE READ: every read of the file sees the same moment, so rows and total rows agree (E-18). It is not read-only, because the audit row and the export count are written in it and commit with the file. If the society binding and this isolation do not work together (R-2, not tried), the fallback is in 5.5 |
| **D-10** | Section 9, T-1 and T-3. CI: the downloads get a step of their own that runs no test and is tried 3 times; the test step then runs **offline** (`-o`), which proves that nothing is downloaded while tests run. Default: **the job is not split**; the developer measures and may decide otherwise by the rule in T-1. B-080: a JUnit extension gives the zone back and makes every connection pool drop its connections, on entry and on exit; a Maven profile `zone-ist` and a suite class make the check repeatable |
| **D-11** | Section 9, T-26. The load tool gets `LOAD_EXPORTS` (default 0, the check uses 2) and `LOAD_ACCOUNTS_EXPORTS` (40 Treasurer accounts: 30 files an hour each); `seed.sql` gets 2,000 flats with dues, 50,000 payments and 20,000 expenses. The export threads ask in turn for the largest file of each kind. Marks P1, P2 and P3 apply to the 15 minutes; P5, G1 and G2 need 120 minutes and are not judged |

### 0.3 What the code showed
1. **The indexes for the periods exist** (`ix_bill_society_date`, `ix_payment_received`, `ix_expense_society_date`, `ix_complaint_list`, `ix_complaint_rated`). Only "closed in a period" has none.
2. `SpreadsheetWriter` already writes `BigDecimal` as a number cell and `LocalDate` as a date cell, but **without a number format** and with the date format `dd-mm-yyyy`. The registry line "every text a string cell" is about texts only. AC-8.2 and AC-8.9 need formats, hence `Cells`.
3. `PdfDocument` is portrait only, and its page geometry is in `static final` fields. Landscape needs them as fields of the document.
4. The application role may only **INSERT** into `audit_log`. "30 exports an hour" can therefore not be counted from the audit rows; it needs a table of its own (AC-13.2 applies).
5. `MenuItem.permission` is one text. "Dashboard" needs "one of several". `RequirePermission` on the web takes a list already.
6. No list page except Expenses reads its first filters from the address. Every link of AC-3.9 needs that, on five pages.
7. The expenses list filters by **month** only. AC-10.3 asks for the export of a financial year, and a file must match a state of its list, so the list gets a "Financial year" filter [Q23].
8. `formatInr` writes a negative amount as `-₹12,000.00` with a hyphen. The requirements print a minus sign (U+2212). See 6.1, trap 4.
9. `ComplaintQueryService.figures()` is public and is what `/complaints/figures` calls. The dashboard calls the same method, so F11 has one source without a new line of code.
10. The band of a flat in the dues list comes from the oldest due. A flat is in a band exactly when its overdue amount is above zero (both mean "an open due with a due date before today"), so the four bands add up to "Overdue" (AC-6.1). `OneSourceIT` asserts it.
11. `FileResponses.attachment` takes the whole file as bytes. The design keeps that: a file is complete before the first byte is sent, so a failure never leaves half a file (E-20).

### 0.4 New questions, with the default applied
Both are recorded in `01-requirements.md` section 10 as well. **Neither is approved.**

| # | Question | Default applied | Reason | If the product owner chooses otherwise | Status |
|---|---|---|---|---|---|
| **Q22** | How many files may one server make at the same moment, and what happens to the next person? | 2 at once on a server. The next request waits up to 10 seconds, then reads "The server is making other files. Please try again in a minute." (429). The same person still gets one at a time (AC-11.7) | AC-11.9 asks the design for the number. Two keeps the memory an export can add small beside the upload load, which was proven with 178 MB of room (1,363 MB of 1,540.8). A society has two or three people who export | 1 is safer and slower; 3 or more needs a new run of AC-11.10. One setting (`hsp.export.max-concurrent`) | Default applied, product owner to review |
| **Q23** | The expenses list has only a month filter. May it get a "Financial year" filter, so that the year can be exported (AC-10.3)? | Yes: a filter "Financial year" beside "Month" on S-45 (web); one of the two at a time | A file must be a state of its list (AC-10.3, BR-3). Without the filter the year file would have no list behind it | "Export a year from a dialog, without a list filter" = the file and the list can disagree; not recommended | Default applied, product owner to review |

### 0.5 Refinements of the requirements (no change of meaning)
| # | Requirement | Refinement |
|---|---|---|
| RF-1 | AC-11.8 "I made 30 exports" | Counted are **files made**. A request that is refused or fails is not counted (it writes no row at all, AC-11.3). One count over all five kinds of F-012 files. The flat export of F-003 is not counted and not limited (unchanged) |
| RF-2 | AC-11.3 "made and sent" | The audit row commits when the file is complete, just before the first byte leaves. If the connection breaks while sending, the row stays. Recording one export too many is the safe side |
| RF-3 | AC-8.3 dues file | A guard of 10,000 rows for the Excel file (no society of N-1 reaches it; one row per flat). PDF: 2,000 (AC-9.5) |
| RF-4 | AC-5.4 minus sign | Screens show U+2212 before the rupee sign. The PDF shows it too **if the font Mukta has the glyph**; if not, a hyphen-minus. The developer checks before T-19 and writes the result into the dev notes. Never a "?" |
| RF-5 | AC-3.7 financial years | A financial year can be chosen when at least one of its months lies in the 60 months. Its table then shows all its months up to the current month, also those just outside the 60 |
| RF-6 | AC-8.6 file names | 6.3 lists the exact names. A today file (dues) has no period part: `HSP-overdue-dues-2026-12-26.xlsx`, as the example of the AC |
| RF-7 | Section 2 "System: no job" | The table `export_attempt` is emptied of rows older than 24 hours by one more call in the existing hourly `FilePurgeJob` (as `upload_attempt`). No new job, no figure, no message |

---

## 1. Reuse plan
Reuse check run on the registry and on the code (`backend/`, `web/`, `mobile/`, `packages/shared/`, `tools/`).

| Need | Existing component | Decision | Reason |
|---|---|---|---|
| Billed, outstanding of these bills | `BillQueryService.list` (`liveTotal`, `outstandingTotal`), `BillRepository`, `BillSettlements` | **Extend:** `BillFilter`, `totals(BillFilter)`, filter by bill date; `list` calls `totals` | D-2, D-3 |
| Received | `PaymentQueryService.list` (`liveCount`, `liveTotal`) | **Extend:** `PaymentFilter`, `totals(PaymentFilter)` | D-2 |
| Total dues, overdue, bands, advances | `DuesListService` (`rows`, `OverdueBand`, `DuesView`) | **Extend:** `DuesFilter`, `summary`, `overview`, `all` (every row with owner and wing) | D-2, AC-8.3 |
| Spent, by category, waiting | `ExpenseFigures` | **Extend:** `countedByCategory(from, to)`; the month method calls it | F8 of a year |
| Complaint numbers of now | `ComplaintQueryService.figures()` → `ComplaintFigures.now` | Reuse as-is | F11 |
| Raised, closed, ratings of a period | `ComplaintFigures`, `ComplaintRepository` | **Extend** inside | F12 to F14, AC-7.8 |
| Day bounds in India for complaints | `ComplaintSpecifications.startOf` | **Move** to `BusinessTime.startOfDay` and use it in both | The list filter and the figure must cut the day at the same instant (AC-7.3, AC-7.7) |
| Month, financial year | `BusinessTime`, `FinancialYear`, `DateText`; shared `formatMonth`, `currentMonthIst`, `addMonths`, `monthRange` | Reuse; **new** `ReportPeriod` (5.1) and shared `period.ts` | The 60-month rule is new |
| Excel | `SpreadsheetWriter` (streaming, quote prefix) | **Extend:** `Cells` (D-7), compressed temporary files | AC-8.2, AC-8.9 |
| PDF | `PdfDocument` | **Extend:** `PageSetup`, bold last rows of a table | D-6, AC-9.1 |
| Amounts in files | `InrFormat` | Reuse as-is | AC-9.2 |
| Send a file | `FileResponses.attachment`, `.pdf` | Reuse as-is | AC-11.5 |
| Pattern of an export | `FlatExportService` | Reuse the pattern; it is **not** moved behind `ExportGate` | F-003 behaviour stays (RF-1) |
| Audit | `AuditLog.record`, `AuditAction.EXPORT` | Reuse as-is | AC-11.3 |
| One at a time, count per hour | `UploadTurns`, `UploadTries`, `AdvisoryLock` | **New** `ExportGate`, `ExportTries` on the same pattern | The upload classes are private to `common.storage.internal`, count *tries before work* and wait 5 s for a turn; exports count *files made* and refuse at once. Changing the upload classes would change the upload path that the 120-minute run proved (AC-11.10). The shared part is two SQL statements; nothing above 10 lines is copied |
| Lock across servers | `AdvisoryLock.tryLock` | Reuse as-is | AC-11.7 |
| Read many rows without filling memory | `HspRepository` / `HspRepositoryImpl` (holds the entity manager) | **Extend:** `inChunks(spec, sort, size)` | 50,000 payments; the entity manager stays in the approved place |
| Names for "Made by" and the society | `ResidentAccessService.summaries`, `SocietyService.letterhead` | Reuse as-is | AC-8.1 |
| Permissions | `Permission`, `RolePermissions` | Reuse, **no change** | D-4 |
| Matrix test | `AbstractPermissionMatrixIT` | Reuse; new `ReportPermissionMatrixIT` | AC-3.6, AC-13.3 |
| Lists and filters (web) | `ListPage`, `DataTable`, `FilterBar`, `DateFilter`, `SelectFilter`, `useListState` | Reuse; the five list pages read link filters through one new helper | AC-3.9 |
| Download (web) | `saveDownload`, `download`, `fileNameFrom`, `useExportFlats` (model), `DownloadPdfButton` | **Extend:** a generic `DownloadButton`; `DownloadPdfButton` uses it | US-8 to US-10 |
| Figures on a page | `DetailsList`, shadcn `card` (web); `DetailsList` (mobile) | **New** `Figure` (web) and `Figure` (mobile): label, value, sub line, optional link | No piece shows "a number that is a link" |
| Menu | `MENU`, `visibleMenu`, `webOnly` | **Extend:** `permission` may be a list (any of) | 0.3 point 5 |
| Phone list links | `ListScreen`, `Filters`, `useLocalSearchParams` (complaints) | Reuse; dues and complaints read link filters | AC-12.2 |
| Phone download | `saveOrShareFile` | **Not used** | AC-12.3 |
| Memory check | `tools/load-test` | **Extend** (D-11) | AC-11.10 |
| Test data | `BillingTestData`, `PaymentsTestData`, `TimeTravelSupport`, `ExpenseApiSupport`, `ComplaintApiSupport`, `PdfText`, `PdfSafety`, `OwnerJdbc`, `MutableClock`, `checkScreen`, `logIn` | Reuse | Section 10 |

**New, and why nothing existing fits:** `com.hsp.report` (no module may read three feature modules today); `com.hsp.common.export` (the flat export writes one fixed file and has no limits); `Cells`, `PageSetup`, `ReportPeriod`, `Figure`, `DownloadButton`, `pickFilters` (each named above).

## 2. Generic opportunities
| Piece | Where | Who else will use it |
|---|---|---|
| `ReportDocument` + `XlsxReportRenderer` + `PdfReportRenderer`: one description, two formats | `com.hsp.common.export` | F-022 (ledger, statements), the audit viewer (B-021), F-021 |
| `ExportGate`, `ExportTries`, `ExportFormat`, `ExportFileName` | `com.hsp.common.export` | every later export; B-004 (request limits) |
| `Cells` (typed spreadsheet cells) | `com.hsp.common.spreadsheet` | every later sheet with amounts |
| `PdfDocument.PageSetup` | `com.hsp.common.pdf` | wide tables of F-022 |
| `HspRepository.inChunks` | `com.hsp.common.entity` | any read of many rows (F-022, jobs) |
| `ReportPeriod`, `BusinessTime.startOfDay` | `com.hsp.common.time` | F-021, F-022 |
| `BillingFigures` | `com.hsp.billing.service` | F-021, F-022 (as `ExpenseFigures`) |
| `HarmlessCellsCheck` (test helper: every text cell of a workbook is text, quote-prefixed where risky; no formula) | `backend/src/test/.../common/spreadsheet` | every test of a later Excel file; the security tester |
| `pickFilters(params, spec)` | `packages/shared/list` | every list that is opened from a link, web and phone |
| `Figure`, `DownloadButton` | `web/src/components/list`, `web/src/components/documents`; `mobile/src/components/list` | F-021, F-022 |
| `MenuItem.permission` as a list | `packages/shared/auth/menu.ts` | any menu item for several roles |
| `period.ts` (financial years, 60 months, period → days) | `packages/shared/format` | F-021, F-022 |
| `JvmTimeZone` (test extension, T-3) | `backend/src/test/.../common/testsupport` | every test that changes the zone |

Configuration over code: the limits are settings with the defaults of BR-12 (`hsp.export.max-concurrent`, `.per-person-per-hour`, `.max-rows.payments`, `.max-rows.expenses`, `.max-rows.pdf`, `.max-days.payments`, `.slot-wait`). The links from a figure to its list are one table in `packages/shared/constants` (`DASHBOARD_LINKS`), used by web and phone.

## 3. API contract
All under `/api/v1`. Every address needs a login. Amounts are decimal strings, instants ISO-8601 UTC, days `YYYY-MM-DD`, months `YYYY-MM`, financial years `2026-27`. Errors are problem+json. "403" below is the standard refusal of `@PreAuthorize`.

### 3.1 Addresses
| # | Method | Path | Permission | Request | Response | Errors |
|---|---|---|---|---|---|---|
| E1 | GET | `/dashboard/collections` | `DUES_VIEW` | `month` (optional, default the current month in India) | `DashboardCollections` | 400 `VALIDATION_FAILED` (`month`: `validation.monthRange` with `min`, `max`); 403 |
| E2 | GET | `/dashboard/income-expenses` | `EXPENSES_VIEW` | `month` | `DashboardIncomeExpenses` | as E1 |
| E3 | GET | `/dashboard/complaints` | `COMPLAINTS_MANAGE` | `month` | `DashboardComplaints` | as E1 |
| E4 | GET | `/reports/collections-expenses` | `DUES_VIEW` | `financialYear` (optional, default the current one) | `CollectionsReport` | 400 (`financialYear`: `validation.financialYearRange`); 403 |
| E5 | GET | `/reports/collections-expenses/export` | `DUES_VIEW` | `financialYear`, `format` = `xlsx` or `pdf` (required) | the file | 400 (`format`: `validation.exportFormat`); 403; the export errors of 3.3 |
| E6 | GET | `/reports/complaint-statistics` | `COMPLAINTS_MANAGE` | exactly one of `month`, `financialYear`; none = the current month | `ComplaintStatistics` | 400 (both given: `validation.onePeriod`; range as above); 403 |
| E7 | GET | `/reports/complaint-statistics/export` | `COMPLAINTS_MANAGE` | as E6, `format` | the file | as E5 |
| E8 | GET | `/dues/export` | `DUES_VIEW` | the filters and the `sort` of `GET /dues` (`view`, `wingId`, `overdueOnly`, `band`, `search`); `format` = `xlsx` or `pdf`; no `page`, no `size` | the file | 400; 403; 3.3 (`EXPORT_TOO_LARGE` above 2,000 rows as PDF) |
| E9 | GET | `/payments/export` | `DUES_VIEW` | the filters and the `sort` of `GET /payments`; `receivedFrom` and `receivedTo` **required**, at most 366 days apart; `format` = `xlsx` | the file | 400 `EXPORT_PERIOD_REQUIRED`; 400 (`format`: `pdf` is not offered here); 403; 3.3 |
| E10 | GET | `/expenses/export` | `EXPENSES_VIEW` | the filters and the `sort` of `GET /expenses`; exactly one of `month`, `financialYear` **required**; `format` = `xlsx` | the file | 400 `EXPORT_PERIOD_REQUIRED`; 403; 3.3 |
| E11 | GET | `/bills` **(changed)** | `BILLS_VIEW` | + `billDateFrom`, `billDateTo` (optional days) | `BillPage` (unchanged) | + 400 (`billDateTo`: `validation.dateOrder`) |
| E12 | GET | `/expenses` **(changed)** | `EXPENSES_VIEW` | + `financialYear` (optional; not together with `month`) | `ExpensePage` (unchanged) | + 400 (`validation.onePeriod`, `validation.financialYearRange`) |

No address takes a society, a person or a flat of the caller's choice: the society is the one of the session.

`format`: only the values named for the address. `csv`, `xls`, anything else or a missing value → 400 (AC-11.2). The format is a query parameter, not a file ending, so the generated client stays simple.

### 3.2 Answers
```jsonc
// E1 DashboardCollections
{ "month": "2026-12", "asOf": "2026-12-26T06:10:00Z",
  "billed": { "total": "771337.50", "monthly": "721337.50", "oneTime": "50000.00", "outstanding": "210500.00" },  // null without BILLS_VIEW
  "received": { "count": 412, "amount": "602300.00" },
  "dues": { "total":   { "flats": 61, "amount": "485120.00" },
            "overdue": { "flats": 37, "amount": "274620.00" },
            "bands": [ { "band": "D1_30", "flats": 21, "amount": "96400.00" }, { "band": "D31_60", "flats": 9, "amount": "71000.00" },
                       { "band": "D61_90", "flats": 4, "amount": "38220.00" }, { "band": "OVER_90", "flats": 3, "amount": "69000.00" } ],
            "advance": { "flats": 6, "amount": "18400.00" } } }

// E2 DashboardIncomeExpenses
{ "month": "2026-12",
  "spent": { "count": 14, "amount": "184300.75" }, "waiting": { "count": 2, "amount": "27500.00" },
  "byCategory": [ { "category": "SECURITY", "count": 1, "amount": "45000.00" } ],      // only categories with counted expenses
  "received": "602300.00", "receivedMinusSpent": "417999.25" }                           // both null without DUES_VIEW

// E3 DashboardComplaints
{ "month": "2026-12", "asOf": "2026-12-26T06:10:00Z",
  "now": { "open": 7, "inProgress": 12, "resolved": 4, "pastTarget": 3, "unassigned": 2, "ratingAverage": 4.2, "ratingCount": 38 },  // = HandlerComplaintFigures
  "raised": 31, "closed": { "total": 26, "confirmed": 15, "auto": 9, "withdrawn": 2 } }

// E4 CollectionsReport
{ "financialYear": "2026-27", "madeAt": "2026-12-26T06:10:00Z",
  "months": [ { "month": "2026-04", "billed": "720000.00", "received": "690500.00", "spent": "152000.00", "receivedMinusSpent": "538500.00" } ],
  "total":    { "billed": "6510337.50", "received": "6148900.00", "spent": "1390210.25", "receivedMinusSpent": "4758689.75" },
  "spentByCategory": [ { "category": "SECURITY", "count": 9, "amount": "405000.00" } ], "spentTotal": "1390210.25",
  "dues": { /* as in E1 */ } }
// billed is null without BILLS_VIEW; spent, receivedMinusSpent, spentByCategory, spentTotal are null without EXPENSES_VIEW

// E6 ComplaintStatistics
{ "period": { "kind": "MONTH", "value": "2026-12", "from": "2026-12-01", "to": "2026-12-31" }, "madeAt": "…",
  "now": { /* HandlerComplaintFigures */ },
  "categories": [ { "category": "PLUMBING", "raised": 9, "notClosed": 2 } ],   // always all 11, in the order of the enum
  "total": { "raised": 31, "notClosed": 6 },
  "closed": { "total": 26, "confirmed": 15, "auto": 9, "withdrawn": 2 },
  "ratings": { "average": 4.2, "count": 19 } }                                  // average null without a rating
```
Rules for every answer:
- A total row is added up by the server from the rows it sends (AC-4.9, AC-5.5), with `BigDecimal`. The apps never add.
- `month` of the past up to 59 months, never the future (AC-3.7). Today figures (`dues`, `now`) do not depend on `month`.
- No answer of E3, E6, E7 holds a name, a flat, a title, a text or a handler (AC-7.6): the DTOs have no such field, and `ReportApiShapeTest` fails the build if one is added.
- Every DTO overrides `toString()` to show no amount (as `ExpenseListItem`), so a log line cannot hold one (AC-11.11).

### 3.3 Errors of an export (E5, E7 to E10)
| Code | Status | When | Text (English) |
|---|---|---|---|
| `EXPORT_IN_PROGRESS` | 409 | The same person has an export in work (this or another server) | "Your last export is still being made. Please wait." (AC-11.7) |
| `RATE_LIMITED` (detail `error.RATE_LIMITED.exports`, `retryAfterSeconds`) | 429 | 30 files made in the last hour | the existing text for too many requests with the waiting time (AC-11.8) |
| `EXPORT_SERVER_BUSY` (`retryAfterSeconds`: 60) | 429 | Both places of the server stayed taken for 10 s | "The server is making other files. Please try again in a minute." [Q22] |
| `EXPORT_TOO_LARGE` (`limit`, `reason`: `PDF_ROWS`, `PAYMENT_ROWS`, `EXPENSE_ROWS`, `ROWS`) | 400 | More rows match than the format allows | PDF: "This list is too long for a PDF. Use Excel." (AC-9.5); else: "Too many rows. Please choose a shorter period." (AC-10.5) |
| `EXPORT_PERIOD_REQUIRED` (`reason`: `MISSING`, `TOO_LONG`; `maxDays`) | 400 | Payments without both days or more than 366 days; expenses without month or year | "Please set the period first." / "At most 366 days." (AC-10.1) |
A refused or failed export writes no audit row and no count (AC-11.3, E-20). 429 is used instead of 503 so that "never a server error" (AC-11.9) is true also for a monitor that counts 5xx.

### 3.4 Paging, sorting
The JSON answers have no pages: a dashboard part, a year and 11 categories are small and bounded. The exports take `sort` exactly as their list (`@SortableFields` of the list) and no `page` or `size`; a `page` parameter is ignored by design and named so in the API description.

## 4. Data model
F-012 stores no business data (BR-1, C-5). Two migrations, neither changes an existing table's columns.

**`V27__complaint_closed_index.sql` (slice 1, T-7)**
```sql
-- F12/F13 of F-012: "closed in a period", by the closing moment
CREATE INDEX ix_complaint_closed ON complaint (society_id, closed_at) WHERE status = 'CLOSED';
```

**`V28__export_attempts.sql` (slice 3, T-18)**: a technical table like `upload_attempt` (V24): not a JPA entity, only `ExportTries` touches it.

| Table | Column | Type | Constraints | Notes |
|---|---|---|---|---|
| `export_attempt` | `id` | `uuid` | PK | |
| | `society_id` | `uuid` | NOT NULL, not the zero id, FK → `society (id)` | |
| | `member_id` | `uuid` | NOT NULL; FK `(member_id, society_id)` → `society_member (id, society_id)` | who made the file |
| | `made_at` | `timestamptz` | NOT NULL | the clock of the application |
| | | | index `ix_export_attempt_member (society_id, member_id, made_at DESC)` | "the newest 30 of this person in the last hour" |
| | | | index `ix_export_attempt_time (made_at)` | the purge |

In the same migration (AC-13.2): `ENABLE ROW LEVEL SECURITY`; policy `society_isolation` (USING and WITH CHECK on `hsp_rls.current_society()`); `GRANT SELECT, INSERT` to `${approle}` (no UPDATE, no DELETE); the owner function `hsp_rls.purge_export_attempts()` (no parameter, deletes rows older than 24 hours, `SECURITY DEFINER`, `search_path` fixed, EXECUTE to `${approle}` only); a line in `RlsInventoryIT`. The table holds no kind of file, no filter and no amount: who and when only.

Why two migrations: T-7 is merged into the branch days before T-18, and an applied migration is never edited.

`audit_log`: no change. New rows of action `EXPORT` (7.5).

## 5. Backend components

### 5.1 `com.hsp.common.time`
- **`ReportPeriod`** (record: `kind` MONTH or FINANCIAL_YEAR, `value`, `from`, `to` as days; `months()`): `ReportPeriod.month(YearMonth, Clock)` and `.financialYear(String, Clock)` validate against "the 60 months ending with the current month in Asia/Kolkata" (RF-5) and throw `VALIDATION_FAILED` with `min` and `max`. `current(Clock)` gives the default. The one place that knows the 60.
- **`BusinessTime.startOfDay(LocalDate)`**: the instant a day starts in Asia/Kolkata. `ComplaintSpecifications.startOf` is removed and calls this.

### 5.2 `com.hsp.billing` (extended, no new table)
- `dto.BillFilter(month, billDateFrom, billDateTo, wingId, flatId, status, paymentStatus, overdue, search, kind, chargeId)`; `dto.BillTotals(liveCount, liveTotal, outstandingTotal)`.
  `BillQueryService.totals(BillFilter)` holds today's code of `list` for the two sums; `list(BillFilter, PageQuery)` calls it. `filters(...)` gets the bill date predicate (`billDate >= from`, `<= to`).
- `dto.PaymentFilter(receivedFrom, receivedTo, wingId, flatId, mode, status, search)`; `dto.PaymentTotals(liveCount, liveTotal)`; `PaymentQueryService.totals(PaymentFilter)`; `list` calls it.
- `dto.DuesFilter(view, wingId, overdueOnly, band, search)`; `dto.DuesTotals(flats, totalDues, totalOverdue, totalAdvance)`.
  `DuesListService`: the private `rows(...)` becomes `allRows()` (the two sums and the flats, once) plus the predicate `matches(Row, DuesFilter)`. `list`, `flatIds`, `summary(DuesFilter)`, `all(DuesFilter, Sort)` and `overview()` all filter with **that one predicate**. `overview()` reads `allRows()` once and returns the seven summaries of the dashboard (no filter, overdue only, four bands, advance view). `all(...)` returns every matching row as `DuesExportRow` (the list item plus the wing name), owner names looked up in chunks of 500 (`FlatBillingFacts.primaryOwners`), wing names through a new `FlatBillingFacts.wingNames()`.
- **`BillingFigures`** (`@Service`, public, `@Transactional(readOnly = true)`): the door for `com.hsp.report` and later F-021/F-022. `billed(from, to)` → `Billed(total, monthly, oneTime, outstanding)` = three calls of `BillQueryService.totals` with the filters of the three links (status Issued; all, `MONTHLY`, `ONE_TIME`); `received(from, to)` → `PaymentTotals` (status Recorded); `dues()` → `DuesListService.overview()`. Its class comment says, as the two others: "The caller decides who may see them."
- `service.DuesExportService` (E8) and `service.PaymentExportService` (E9): build a `ReportDocument` and hand it to `ExportGate` (5.5). Payments are read with `PaymentRepository.inChunks(spec, sort, 1000)` using **the specification of the list** (`PaymentQueryService.filters`), so the file cannot match other rows than the list. The total row is added up while the rows are written.
- Controllers: `DuesController.export`, `PaymentController.export`, new parameters on `BillController.list`.

### 5.3 `com.hsp.expense` (extended)
- `ExpenseFigures.countedByCategory(LocalDate from, LocalDate to)`; `countedByCategory(YearMonth)` calls it. Nothing else changes; `ExpenseRepository.sumByCategory` already takes two days.
- `ExpenseQueryService.list`: `financialYear` beside `month` (one of the two; the day range comes from `ReportPeriod`). `dto.ExpenseListFilter` carries the filters for list and export.
- `service.ExpenseExportService` (E10): `ExpenseRepository.inChunks` with the specification of the list; the total row is the sum of the counted rows of the file. The build rule `EXPENSE_DOES_NOT_USE_BILLING` is untouched: the export uses `common.export` only.

### 5.4 `com.hsp.complaint` (extended)
`ComplaintFigures`, three new public methods, each taking days (both included) and converting with `BusinessTime.startOfDay`:
- `raised(from, to)` → `Raised(total, notClosed, List<CategoryCount(category, raised, notClosed)>)`: one grouped query on `raised_at`; every one of the 11 categories is in the list, 0 where none. "Not closed" = status is not Closed **today**.
- `closed(from, to)` → `Closed(total, confirmed, auto, withdrawn)`: one grouped query on `closed_at` and `closed_how`.
- `ratings(from, to)` → `Ratings(average, count)`: the existing `average(stars, count)` (one decimal, half up) on `rated_at`.
New `@Query` methods in `ComplaintRepository` (plain entity queries, as the rule asks). `COMPLAINTS_STAY_ALONE` is untouched: the complaint module learns nothing about reports.

### 5.5 `com.hsp.common.export` (new, generic)
| Class | Responsibility |
|---|---|
| `ExportFormat` | `XLSX`, `PDF`; `parse(text, allowed...)` → 400 for anything else; media type and file ending |
| `ExportKind` | `COLLECTIONS_EXPENSES`, `COMPLAINT_STATISTICS`, `DUES`, `PAYMENTS`, `EXPENSES`: the code in the audit row and the log |
| `ReportDocument` | What a file holds, independent of the format: `reportName`, `societyName`, `period` text, `madeLine` ("Made on 26-Dec-2026 11:40 IST by <name>"), `leadLines` (filters, the notes of AC-4.8 and AC-5.3), `sections`, `closingNotes`, `landscape` |
| `ReportDocument.Table<R>` | `title`, `columns`, `rows` (an `Iterable`, read once), `totals` (a supplier asked **after** the rows: label and values), `emptyText` ("No rows match") |
| `ReportDocument.Column<R>` | `heading`, `kind` (`TEXT`, `MONEY`, `COUNT`, `DATE`), `share` (PDF width), `value` (function of the row) |
| `ReportDocument.Facts` | `title` and label/value lines (the today figures, "Closed in the period", "Ratings given") |
| `XlsxReportRenderer` | One sheet: the first rows, then the sections. `MONEY` → `Cells.money`, `COUNT` → `Cells.count`, `DATE` → `Cells.date`, `TEXT` → a plain text (quote prefix by the writer). Headings and total rows bold. Uses only `SpreadsheetWriter` |
| `PdfReportRenderer` | `PageSetup` with the four header lines on every page; lead lines on page 1; tables with `InrFormat`, right-aligned amounts, bold total rows; closing notes. Uses only `PdfDocument` |
| `ExportFileName` | `HSP-<report>-<period>-<day in India>.<ending>`, lower case, letters, digits, dash and dot only (6.3) |
| `ExportTries` | The table `export_attempt`: `count(member)` of the last hour (at most 30 index entries), `record(member)`, `purge()`. Direct SQL → on the approved list (ADR-007) |
| `ExportGate` | Everything every export must do, in one place (below) |
| `ExportProperties` | `hsp.export.*` (section 2) |

**`ExportGate.make(kind, format, facts, work)`**, in this order:
1. Refuses to run inside a transaction (as `FileStorageService.upload`).
2. **This person, this server:** the member id goes into a concurrent set; already there → 409 `EXPORT_IN_PROGRESS`, at once.
3. **A place on this server:** a fair semaphore of `max-concurrent` (2); no place after `slot-wait` (10 s) → 429 `EXPORT_SERVER_BUSY`.
4. Opens **one transaction, REPEATABLE READ**, time limit 120 s.
   a. `AdvisoryLock.tryLock("export:<society>:<member>")`; not free → 409 `EXPORT_IN_PROGRESS` (the same person on another server).
   b. `ExportTries.count(member)` ≥ 30 → 429 `RATE_LIMITED` with the seconds until the oldest of the 30 is an hour old.
   c. `work` runs: the feature counts the matching rows first (`EXPORT_TOO_LARGE` before any row is read), builds the `ReportDocument`, and the renderer writes it into a byte array. It returns the bytes, the file name and the number of rows.
   d. `ExportTries.record(member)` and `AuditLog.record(EXPORT, …)` (7.5).
   e. Commit. Any exception before it rolls everything back: no row, no count, no file.
5. One log line: kind, format, rows, milliseconds, bytes (AC-11.11). Never a name, a filter value or an amount.
6. The place and the set entry are given back in `finally`.

Steps 2 and 4a together make AC-11.7 true for one and for several servers. The rare race "the snapshot of 4 started just before another server committed the same person's file" can let a 31st file through; accepted (RF-1), named in the test.

**Fallback for D-9 (only if REPEATABLE READ cannot be used with the society binding, R-2):** the transaction stays READ COMMITTED; every total row is added up in Java from the rows of the same file (already so for payments and expenses; the dues file has one read; the report file gets its totals from its own month rows). The developer then reports to the Manager, because E-18 would hold for total rows but not for the "today" block of S-60.

**The largest files (AC-11.9). Estimates; T-20, T-22 and T-23 measure them and write the real figures into the dev notes and the README.**
| Export | Most rows | File size (est.) | Heap at the peak (est.) | Time target (CI) |
|---|---|---|---|---|
| Dues, Excel | 10,000 (RF-3); 2,000 in N-1 | 0.2 MB at 2,000 | under 10 MB | 10 s |
| Dues, PDF | 2,000 (about 60 landscape pages) | 0.5 MB | 40 MB | 20 s |
| Payments, Excel | 50,000 and 366 days | 4 MB | 30 MB | 60 s |
| Expenses, Excel | 20,000 and one financial year | 2 MB | 20 MB | 30 s |
| Collections and expenses, Excel or PDF | 12 months, the categories, 7 today lines | under 0.1 MB | under 10 MB | 3 s |
| Complaint statistics, Excel or PDF | 11 categories | under 0.1 MB | under 10 MB | 3 s |

**Budget:** one export may use **at most 64 MB of heap**; two at once 128 MB of the 512 MB heap. Outside the heap an export uses the zip buffers of the writer (well under 1 MB) and temporary files on disk (compressed, about the size of the file). Why memory does not grow with the rows: chunks of 1,000 entities, the persistence context cleared after each chunk (`inChunks`); a writer window of 100 rows (`SXSSFWorkbook(100)`, temporary files compressed); inline strings, no shared-string table. If a measurement is above the budget, the developer lowers the chunk or the window first, then sets `max-concurrent` to 1, and otherwise stops and reports; **no mark of the load tool and not the memory figure is changed to pass** (AC-11.10).

A database connection is held for the time of a file (at most 2 of the pool per server).

### 5.6 `com.hsp.common.spreadsheet`, `com.hsp.common.pdf`, `com.hsp.common.entity` (extended)
- **`Cells`**: `money(BigDecimal)`, `count(long)`, `date(LocalDate)`, `bold(Object)`; small records the writer recognises. `SpreadsheetWriter.write` gets the styles (`#,##0.00`, `0`, `dd-mmm-yyyy`, bold variants) and `setCompressTempFiles(true)`. A bold **text** still gets the quote prefix when its first character is risky: the check runs on every text, whatever its style. `needsQuotePrefix` is unchanged.
- **`PdfDocument.PageSetup(title, landscape, headerLines)`** and `create(PageSetup)`. `create(title, pageMark)` stays and gives exactly today's pages (receipt and bill tests pass unchanged). The geometry moves from `static final` to fields. `table(columns, rows, boldLastRows)` draws the last n rows bold; `table(columns, rows)` stays. Header lines go through `clean(...)` like every text.
- **`HspRepository.inChunks(Specification<T>, Sort, int size)`** → `Iterable<T>`: reads slices of `size` in the given order with the id as the last order (stable), and clears the persistence context when it moves to the next slice. Javadoc: "only in a transaction that changes no entity". Implemented in `HspRepositoryImpl`, which already holds the entity manager.

### 5.7 `com.hsp.report` (new module)
```
com.hsp.report
├─ controller  DashboardController (E1–E3), ReportController (E4–E7)
├─ dto         DashboardCollections, DashboardIncomeExpenses, DashboardComplaints, CollectionsReport, ComplaintStatistics, DuesOverviewView, …
└─ service     DashboardService, CollectionsReportService, ComplaintStatisticsService, ReportFiles
```
- **`DashboardService`**: `collections(caller, month)`, `incomeExpenses(caller, month)`, `complaints(month)`. Each `@Transactional(readOnly = true)`. The two with a second permission take the `CurrentUser` and ask `caller.can(...)` before they call the figure service of that permission: the figure is **not worked out** without it (C-2).
- **`CollectionsReportService.report(caller, financialYear)`**: for each month of the year up to the current one `BillingFigures.billed` and `.received` (the same calls as the dashboard, so AC-4.9 "each cell equals the dashboard figure" is true by construction); `ExpenseFigures.countedByMonth` and `countedByCategory(from, to)`; `BillingFigures.dues()`; totals added from the rows.
- **`ComplaintStatisticsService.statistics(period)`**: `ComplaintQueryService.figures()`, `ComplaintFigures.raised`, `.closed`, `.ratings`.
- **`ReportFiles`**: `collections(caller, financialYear, format)` and `complaints(period, format)`: inside `ExportGate.make` they call **the same service method as the screen** and turn its DTO into a `ReportDocument`. So a file equals the screen (AC-8.2) because both come from one object.
- No class of this package has `@Query`, a `JdbcClient`, an entity manager or a repository. Build rules (GuardRails): `REPORT_ASKS_ONLY_FIGURE_SERVICES` (`com.hsp.report..` depends on no `..repository..` and no `..entity..` class except enums) and `NOBODY_USES_REPORT` (no other `com.hsp` module depends on `com.hsp.report..`), each with a bad example, as the existing rules.

### 5.8 Transactions
| What | Transaction |
|---|---|
| E1 to E4, E6 | one read-only transaction per request (default isolation). A dashboard part can show figures of two moments a few milliseconds apart; a file cannot |
| E5, E7 to E10 | `ExportGate`: one REPEATABLE READ transaction with the lock, the reads, the count row and the audit row |
| Purge of `export_attempt` | the owner function, called once per run of `FilePurgeJob` |

## 6. Front-end (web + mobile)

### 6.1 Shared (`packages/shared`)
| Piece | Content |
|---|---|
| `api/reports.ts`, `api/hooks/reports.ts` | `useDashboardCollections(client, month, enabled)`, `useDashboardIncomeExpenses`, `useDashboardComplaints`, `useCollectionsReport(client, financialYear)`, `useComplaintStatistics(client, period)`; `downloadReportFile`, `downloadDuesExport`, `downloadPaymentsExport`, `downloadExpensesExport` (all through `download(...)` of `files.ts`); one hook `useExport(downloadFn)` (a mutation, modelled on `useExportFlats`). `enabled` is the permission of the part: a hook of a part the person may not see is never started |
| `auth/menu.ts` | `permission?: string \| readonly string[]` (any of); `hasPermission` accepts both. New items: `{ labelKey: 'menu.dashboard', path: '/dashboard', permission: ['DUES_VIEW', 'EXPENSES_VIEW', 'COMPLAINTS_MANAGE'] }` after Home; `{ labelKey: 'menu.reports', path: '/reports', permission: ['DUES_VIEW', 'COMPLAINTS_MANAGE'], webOnly: true }` |
| `format/period.ts` | `financialYearOf(month)`, `selectableMonths(now)` (60), `selectableFinancialYears(now)`, `periodDays(period)` → `{ from, to }`, `formatInrSigned(amount)` (U+2212 before the sign for a negative amount; built on `formatInr`) |
| `list/pickFilters.ts` | `pickFilters(params, spec)`: takes only the named filters whose value passes its check; everything else in an address is ignored. Generalises the `one(...)` function of `web/src/app/(app)/expenses/page.tsx`, which is changed to use it |
| `constants` | `DASHBOARD_LINKS`: for each figure the path and the filters of its list (table in 6.2), with `mobile: true` on the ones the phone can open |
| `i18n/locales/en.json`, `hi.json`, `mr.json` | groups `dashboard.*`, `reports.*`, `export.*`, `menu.dashboard`, `menu.reports`, `errors.EXPORT_*`, `validation.monthRange`, `.financialYearRange`, `.onePeriod`, `.exportFormat`, `.dateOrder`; English, Hindi and Marathi in the same commit (AC-13.6). Backend `messages*.properties` the same |

**Traps for the shared and screen code**
1. Never add or subtract amounts in TypeScript. Every sum and "Received minus spent" comes from the server.
2. A part is hidden by **not rendering it**, not by showing zero (AC-3.2): the component of a part returns nothing without its permission, and its query is not enabled.
3. `null` for `billed`, `received`, `spent` means "you may not see this": the line is left out. It is never shown as ₹0.00.
4. `formatInr` gives `-₹…`; use `formatInrSigned` for "Received minus spent" and put the words "minus" into the accessible name, so the sign is not the only carrier (AC-5.4, AC-13.8).
5. Labels in the files are English and come from the server. The screens translate; the file does not (AC-8.9).

### 6.2 Web
| Route | Component | Guard | Notes |
|---|---|---|---|
| `/dashboard` (S-59) | `components/reports/DashboardScreen` with `CollectionsPart`, `IncomeExpensesPart`, `ComplaintsPart` | `RequirePermission permission={['DUES_VIEW', 'EXPENSES_VIEW', 'COMPLAINTS_MANAGE']}` | Month chooser (`NativeSelect` over `selectableMonths`). Each part: its own query, its own "could not load" with "Try again" (the texts and the pattern of `ListPage`), "As on <date, time>" from `asOf` for the today figures |
| `/reports` | `ReportsScreen` | the same list without `EXPENSES_VIEW` | Two links, each shown by its permission |
| `/reports/collections-expenses` (S-60) | `CollectionsReportScreen` | `DUES_VIEW` | Financial-year chooser; `DataTable` for the months with a total row; category table; today block; `DownloadButton` twice |
| `/reports/complaint-statistics` (S-61) | `ComplaintStatisticsScreen` | `COMPLAINTS_MANAGE` | Period chooser (month or financial year); 11 rows and total; closed; ratings (`ratingAverageText`); `DownloadButton` twice |
| `/bills` (S-24) | `BillsListScreen` | unchanged | + two `DateFilter`s "Bill date from / to"; the page reads link filters |
| `/dues` (S-27) | `DuesListScreen` | unchanged | With "Overdue only" or a band: heading "Overdue dues (defaulters list)" and the line of AC-6.4. Buttons "Export" (Excel) and "Download PDF"; the page reads link filters |
| `/payments` (S-30) | `PaymentsListScreen` | unchanged | "Export": without both days, or more than 366 apart, the screen asks for the period and sends nothing (the server refuses too) |
| `/expenses` (S-45) | `ExpensesListScreen` | unchanged | Filter "Financial year" [Q23]; "Export" |
| `/complaints` (S-58) | `AllComplaintsScreen` | unchanged | The page reads `figure`, `category`, `from`, `to` from the address (`COMPLAINT_FIGURE_FILTERS`) |

New generic pieces: `components/list/Figure.tsx` (label, value, sub line, `href`; the link's accessible name says where it leads: "Billed, ₹7,71,337.50, open the bills list"); `components/documents/DownloadButton.tsx` (label, pending label, a mutation; **disabled while pending**, so two presses give one request, AC-11.7; error text through `describeError`). `DownloadPdfButton` is rebuilt on it without a change for its callers.

**The links (AC-3.9), one table for web and phone**
| Figure | List and filters | Number that must be equal | Phone |
|---|---|---|---|
| Billed | `/bills?month=all&status=ISSUED&billDateFrom=<first>&billDateTo=<last>` | `liveTotal` | no |
| Monthly bills / One-time charges | the same + `kind=MONTHLY` / `kind=ONE_TIME` | `liveTotal` | no |
| Still outstanding of these bills | as Billed | `outstandingTotal` | no |
| Received from flats (part 1) | `/payments?status=RECORDED&receivedFrom=<first>&receivedTo=<last>` | `liveTotal`, `liveCount` | no |
| Total dues | `/dues` | `totalItems`, `totalDues` | yes |
| Overdue | `/dues?overdueOnly=true` | `totalItems`, `totalOverdue` | yes |
| A band | `/dues?overdueOnly=true&band=D1_30` (…) | `totalItems`, `totalOverdue` | yes |
| Advances held | `/dues?view=ADVANCE` | `totalItems`, `totalAdvance` | no (AC-12.2 names dues and overdue only) |
| Spent | `/expenses?month=<m>&status=COUNTED` | `countedTotal` | no |
| A category | the same + `category=<c>` | `countedTotal` | no |
| Waiting for approval | `/expenses?month=<m>&status=WAITING_APPROVAL` | the number of rows; the amount is on S-48 | no |
| Open, In progress, Resolved, Past target, Unassigned | `/complaints` with the filter of `COMPLAINT_FIGURE_FILTERS` | the number above the list | yes |
| Raised, per category (S-61) | `/complaints?category=<c>&from=<first>&to=<last>` | `totalItems` | no (web only) |
"Received from flats" in part 2, "Received minus spent", Raised and Closed on the dashboard, and the ratings are shown without a link (section 4.1 of the requirements).

### 6.3 File names (AC-8.6)
| File | Name |
|---|---|
| Collections and expenses | `HSP-collections-and-expenses-2026-27-2026-12-26.xlsx` / `.pdf` |
| Complaint statistics | `HSP-complaint-statistics-2026-12-2026-12-26` or `…-2026-27-2026-12-26` |
| Dues list | `HSP-dues-2026-12-26`; with "Overdue only" or a band `HSP-overdue-dues-2026-12-26`; view Advance `HSP-advances-2026-12-26` |
| Payments | `HSP-payments-2026-04-01-to-2027-03-31-2026-12-26.xlsx` |
| Expenses | `HSP-expenses-2026-12-2026-12-26.xlsx` or `HSP-expenses-2026-27-2026-12-26.xlsx` |

### 6.4 Mobile
- `mobile/app/(app)/dashboard.tsx` → `mobile/src/components/reports/DashboardScreen.tsx`: the same three hooks, the same rules for hiding a part, the month chooser (`ChoiceField` over `selectableMonths`), a `Figure` piece in `mobile/src/components/list/` whose amount never shrinks or cuts (it wraps under its label at 390 px).
- Links only where `DASHBOARD_LINKS` says `mobile: true`: `mobile/app/(app)/dues/index.tsx` and `complaints/index.tsx` read their first filters with `useLocalSearchParams` and `pickFilters`.
- The menu shows "Dashboard" by the same rule; "Reports" is `webOnly`. No export function is imported by the phone app; a test (`noExportOnThePhone.test.ts`, like `noOtherStorage.test.ts`) fails if a file under `mobile/` names one of the export functions (AC-12.3).
- Nothing was or can be tried on a real phone: DC-16 is open and not passed.

## 7. Security design

### 7.1 Who can reach what
| Endpoint / data | Who can access | Scoping rule |
|---|---|---|
| E1 `/dashboard/collections` | `DUES_VIEW` (Society Admin, Treasurer) | society of the session (`@TenantId` and row-level security); `billed` only with `BILLS_VIEW` too |
| E2 `/dashboard/income-expenses` | `EXPENSES_VIEW` (Society Admin, Treasurer) | the same; `received`, `receivedMinusSpent` only with `DUES_VIEW` too |
| E3 `/dashboard/complaints` | `COMPLAINTS_MANAGE` (Society Admin, Committee member) | the same; counts only |
| E4, E5 collections and expenses | `DUES_VIEW` | the same; `billed` with `BILLS_VIEW`, the spent columns with `EXPENSES_VIEW` |
| E6, E7 complaint statistics | `COMPLAINTS_MANAGE` | the same; counts only |
| E8 dues export | `DUES_VIEW` | the same; the names are the primary owners the list shows |
| E9 payments export | `DUES_VIEW` | the same |
| E10 expenses export | `EXPENSES_VIEW` | the same |
| E11, E12 | unchanged | unchanged |
| Residents (Owner, Tenant, Family member) | none of the above: 403 everywhere | |
| Treasurer → E3, E6, E7 | 403 | |
| Committee member → E1, E2, E4, E5, E8, E9, E10 | 403 | |
| Table `export_attempt` | the application role: SELECT, INSERT of the bound society only | row-level security |

### 7.2 The rule for a second permission ("narrowing")
1. The annotation of an address names **one** permission, and that permission alone decides who gets an answer.
2. A service may ask for a second permission **only to leave a figure out**. The code shape is fixed: `caller.can(X) ? figures.something() : null`. The figure service is not called without the permission.
3. A person never gets a figure through E1, E2 or E4 that an address of the list behind it would refuse: Billed needs `BILLS_VIEW` (as `GET /bills`), Received and dues `DUES_VIEW` (as `GET /payments`, `GET /dues`), Spent `EXPENSES_VIEW` (as `GET /expenses`).
4. Tests: `DashboardServiceTest` calls each method with a `CurrentUser` whose permission set lacks the second permission (a set no role has today, AC-5.8) and expects `null` **and no call** of the figure service (a mock that fails when called). `ReportPermissionMatrixIT` covers the six roles and the unions Treasurer + Committee member and Committee member + Owner.
This is recorded in ADR-007 (amendment 2026-12-26). It is the opposite direction of the two upload addresses listed there (those widen through the service and carry `PROFILE_OWN`); narrowing needs no entry in that list, because the annotation already tells who gets an answer.

### 7.3 Files
- **Harmless cells (AC-11.1):** every text reaches a cell through `SpreadsheetWriter`, which decides by the first character; no renderer builds a cell itself (the POI rule forbids it). `HarmlessCellsCheck` reads a written file with POI and asserts for **every** cell: not a formula; a text cell whose text starts with `=`, `+`, `-`, `@`, tab or carriage return has the quote prefix; the value is unchanged. Each of the five Excel files has a test that fills every text source with each of the six beginnings. It finds the text columns from the `ReportDocument` (`kind == TEXT`) and from the lead lines, and fails if the number of dangerous cells it found is smaller than the number it planted, so a column added later is covered without a change of the test.
- **No CSV, no other format** (AC-11.2): `ExportFormat.parse`.
- **PDF (AC-9.3):** every text goes through `PdfDocument.clean`; the rules `PDFBOX_ONLY_IN_THE_PDF_COMPONENT` and `NO_PDF_LINKS_ACTIONS_OR_FORMS` stay; `PdfSafety` checks each new PDF (no link, no action, no outside address).
- **What a file holds:** only the fields of its `ReportDocument`. The dues file has no mobile number, e-mail or second name because `DuesExportRow` has no such field (AC-8.4); the complaint file has no name at all (AC-7.6). `ReportApiShapeTest` and the file tests assert the exact column headings.
- **Not kept (AC-11.6):** bytes in memory, sent, gone. The temporary files of the spreadsheet writer are deleted in `finally` (`dispose`), also after an error; a test checks that the temporary folder holds no file of the writer afterwards.
- **Download answer (AC-11.5):** `FileResponses.attachment` (no-store, nosniff, sandbox policy, safe file name).
- **Search text:** used to filter, shown in the first rows of the file (AC-8.7) as a quoted text cell, and recorded as `searchUsed: true` only (C-6).

### 7.4 Limits
| Limit | Value | Where | Holds with two servers |
|---|---|---|---|
| One export of a person at a time | 1 | `ExportGate` set (same server), advisory lock (others) | yes |
| Files of a person in an hour | 30 | `export_attempt` | yes |
| Exports at once | 2 per server, wait 10 s | semaphore | per server by intent: it protects that server's memory |
| Rows | BR-12, RF-3 | counted before reading | — |
| Period | payments 366 days, expenses a month or a financial year, reports 60 months | `ReportPeriod`, export services | — |
| Time | 120 s per file | transaction time limit | — |
The dashboard and report addresses (E1 to E4, E6) have no limit of their own: each is a handful of indexed sums, measured by `ReportSpeedIT`. A general request limit per person is B-004; **note for the Manager:** add E1 to E4 and E6 to the list of B-004.

### 7.5 Audit row and log
`AuditLog.record(AuditAction.EXPORT, societyId, new Target("export", null), detail)`, actor = the person. `detail`:
```json
{ "report": "DUES", "format": "XLSX", "rows": 37,
  "period": { "month": "2026-12" },                       // or { "financialYear": "2026-27" } or { "from": "…", "to": "…" } or absent (dues: today)
  "filters": { "view": "DUES", "wingId": "<uuid>", "overdueOnly": true, "band": "OVER_90", "searchUsed": true, "sort": "totalDues,desc" } }
```
Only enum values, ids, days, booleans and numbers. No name, no amount, no flat label, no search text (AC-11.3). `ExportAuditIT` reads the row back as the table owner and asserts that no value of the detail is a free text: every value matches a code pattern, and the planted search text and names are not in the row. B-021 is not triggered (AC-11.4). The log line of 5.5 step 5 has the same rule (AC-11.11); the test captures the log.

### 7.6 Other points
- **Isolation (AC-13.1):** no new query bypasses `@TenantId`; `ExportTries` is direct SQL with `society_id` in every statement and row-level security behind it. `ReportIsolationIT` uses two societies with different figures for every address and file.
- **Time:** every period boundary comes from `ReportPeriod` and `BusinessTime` (Asia/Kolkata); tests run with the JVM in UTC and with a `MutableClock` at 31-Dec 23:50 IST and 01-Jan 00:10 IST (AC-3.8, AC-7.7).
- **No list in a request body** (C-9): every new address is a GET with scalar parameters; `status` of the expenses export is the list parameter of the list, already bounded by its enum.
- **No secret, no new setting that must be set:** the `hsp.export.*` settings have defaults in every profile.

## 8. Jobs / notifications / integrations
- **No notification** (BR-14). No new notification type.
- **No new job.** `FilePurgeJob` (hourly, existing) gets one more call: `ExportTries.purge()` (RF-7).
- **No integration.** No outside address is called.

## 9. Task breakdown for developer
Estimates are working days of one developer. **Total about 21 days.** Commit per task: `F-012: dev — T-n <what>`. Slice 0 comes first and its CI run is green before T-5 starts (AC-1.10). T-4 is done before T-16 (AC-2.7). Slice 4 can be cut if the product owner answers Q11 with "no" (US-10).

### Slice 0: carry-over and the library check (about 2 days) — **first run; no F-012 code**
| Task | Description | Satisfies | Est. |
|---|---|---|---|
| T-1 | **B-078, CI.** `timeout-minutes: 30` for `backend` only. New step "backend · download the build dependencies" before the dependency scan: a Maven run that resolves every dependency, plugin and test provider and **runs no test** (for example `verify` with `-Dtest` and `-Dit.test` set to a name that matches nothing, the two `failIfNoSpecifiedTests` switches off and JaCoCo skipped), in a shell loop of at most 3 tries with a pause of 30 s, then 60 s. The dependency-scan step and the test step then run with `-o` (offline): if anything is missing, the build fails at once and says what, and no download can happen while tests run. The test step is not in any loop. Dev notes: the times of the parts of the backend job in the last 10 green runs, and the decision about splitting. **Default: no split.** Split (two jobs, unit and integration tests) only if the median of the 10 runs is above 15 minutes; then show the same number of tests before and after and name both jobs in the README as needed for a merge | AC-1.1, 1.2, 1.3 | 0.5 |
| T-2 | **B-079, key test.** Build `leafKeys(en)` once per file run into a `Set` (and the sorted list for the prefix check). The 5-second limit stays. Dev notes: number of checked keys before and after (must be equal), time before and after, the result of taking one key away from `hi.json` (must fail), 10 runs in a row beside another test run | AC-1.4, 1.5 | 0.25 |
| T-3 | **B-080, time zone.** New `JvmTimeZone` extension in `common/testsupport`: before all, it remembers the zone, sets the wanted one and makes every connection pool of the test context and of `OwnerJdbc` drop its idle connections (`softEvictConnections`); after all, it restores the zone and drops the connections again. Use it in `ComplaintWeeklySummaryIT` and `ComplaintTargetTimesTest`; list every other test that changes the zone (search for `TimeZone.setDefault` and `user.timezone`). Repeatable check: Maven profile `zone-ist` (adds `-Duser.timezone=Asia/Kolkata` to the test JVM) and a suite class `ZoneOrderCheck` that runs `ComplaintWeeklySummaryIT` first, then the 11 notice and message-gate tests; one command in the README. Dev notes: the order red before the fix, green after. Add it as a CI step only if it takes under 2 minutes. `NotificationStore` (AC-1.9): write down the finding; change the way times are sent only under the three conditions of the AC, else propose a backlog item | AC-1.6, 1.7, 1.8, 1.9 | 0.75 |
| T-4 | **US-2, Apache POI 6.0.1.** Run the existing reader tests unchanged and list them with results. Add to `SpreadsheetTest`: the six beginnings written and read back (text cell, same value, quote prefix) and "no formula cell in the whole file". Check the limits by name against 6.x (`ZipSecureFile` ratio, entry size, text size, number of parts), `log4j-core` absent from `dependency:tree`, the POI rule and the dependency scan green, the flat export imports again. Fill in the results under the remark in ADR-010. If a guard fails: repair it in the spreadsheet package, or stop and report (AC-2.7) | AC-2.1 to 2.5, 2.7 | 0.5 |
| — | After T-1 to T-4: push, CI green, list the commits in the dev notes | AC-1.10, 1.11 | |

### Slice 1: the figures on the server (about 4.5 days)
| Task | Description | Satisfies | Est. |
|---|---|---|---|
| T-5 | Billing: `BillFilter`, `PaymentFilter`, `DuesFilter`, the three `totals`/`summary` methods called by their `list`; `billDateFrom`/`billDateTo` (E11); `DuesListService.allRows`, `matches`, `overview`, `all`; `FlatBillingFacts.wingNames`; `BillingFigures`. The existing list tests pass unchanged | AC-4.1 to 4.7, 6.1, 6.3, 6.5, 6.6; C-1 | 1.0 |
| T-6 | Expense: `ExpenseFigures.countedByCategory(from, to)`; `ExpenseListFilter`, `financialYear` on E12 | AC-5.1, 5.2, 5.6, 5.9, 10.3 | 0.5 |
| T-7 | Complaint: `BusinessTime.startOfDay` (moved from the specifications), `ComplaintFigures.raised`, `.closed`, `.ratings`, repository queries, `V27__complaint_closed_index.sql` | AC-7.2 to 7.5, 7.7, 7.8 | 0.75 |
| T-8 | `ReportPeriod` with unit tests on a UTC JVM (60 months, year boundary, 31-Mar/01-Apr) | AC-3.7, 3.8, 4.10 | 0.25 |
| T-9 | Module `com.hsp.report`: DTOs, `DashboardService`, `DashboardController` (E1 to E3), the narrowing rule, the two build rules with bad examples, `messages*.properties` in three languages, OpenAPI export and `pnpm api:sync` | AC-3.1 to 3.6, 3.10, 3.11, 4.8, 5.3, 5.4, 5.8, 6.7, 7.1, 7.6 | 1.0 |
| T-10 | `CollectionsReportService`, `ComplaintStatisticsService`, `ReportController` (E4, E6) | AC-4.9, 5.5, 5.6, 7.3, 7.4 | 0.5 |
| T-11 | Tests of the slice: `ReportPermissionMatrixIT`, `ReportIsolationIT`, `OneSourceIT`, `WorkedExampleIT`, `ReportSpeedIT`, `DashboardServiceTest`, `ReportApiShapeTest` (section 10) | AC-3.6, 3.13, 4.11, 5.7, 7.9, 13.1, 13.3, 13.4, 13.5 | 0.5 (the rest is inside T-5 to T-10) |

### Slice 2: web dashboard and report pages (about 3.5 days)
| Task | Description | Satisfies | Est. |
|---|---|---|---|
| T-12 | Shared: `api/reports.ts`, hooks, `menu.ts` (list of permissions, two items), `period.ts`, `pickFilters`, `DASHBOARD_LINKS`, the texts in three languages | AC-3.5, 13.6 | 0.75 |
| T-13 | Web: `Figure`; the list pages of bills (with the two date filters), dues, payments and complaints read link filters through `pickFilters`; the expenses page moves to it | AC-3.9, 4.3, 6.2 | 0.75 |
| T-14 | Web S-59 `DashboardScreen` with its three parts, month chooser, per-part error and retry, the two explaining lines | AC-3.1 to 3.4, 3.7, 3.10 to 3.12, 4.7, 4.8, 5.3, 5.4, 6.1, 6.4, 7.1, 7.2, 13.8 | 1.0 |
| T-15 | Web `/reports`, S-60 `CollectionsReportScreen`, S-61 `ComplaintStatisticsScreen` (without the download buttons) | AC-4.9, 5.5, 5.6, 7.3, 7.4 | 1.0 |

### Slice 3: Excel and PDF, safe exports (about 5 days) — needs T-4
| Task | Description | Satisfies | Est. |
|---|---|---|---|
| T-16 | `Cells` and the styles in `SpreadsheetWriter`, compressed temporary files; tests: exact amounts (0.10 + 0.20 + 1,234.56; 9,999,999,999.99; refusal of 3 decimals), a bold risky text is quoted, the flat export file is byte-for-byte as before in its cells | AC-8.2, 8.9, 13.4 | 0.5 |
| T-17 | `PdfDocument.PageSetup`, bold last rows; tests: landscape page size, header lines on every page, "Page x of y", the receipt and bill tests unchanged; check the glyph U+2212 (RF-4) | AC-9.1, 9.2, 9.4 | 0.75 |
| T-18 | `com.hsp.common.export`: `ExportFormat`, `ExportKind`, `ReportDocument`, the two renderers, `ExportFileName`, `ExportProperties`, `ExportTries`, `ExportGate`; `V28__export_attempts.sql` with `RlsInventoryIT`; `GuardRails` list of direct SQL; the purge call in `FilePurgeJob`; `HspRepository.inChunks`; error codes and texts in three languages; `HarmlessCellsCheck` | AC-11.2, 11.3, 11.5 to 11.9, 11.11, 13.2 | 1.5 |
| T-19 | `ReportFiles`, E5 and E7 (Excel and PDF of S-60 and S-61); tests: the file equals the JSON of the same moment, first rows, names, no name in the complaint file | AC-8.1, 8.2, 8.5, 8.6, 9.1, 9.3, 7.6 | 0.75 |
| T-20 | `DuesExportService`, E8 (Excel and PDF, landscape); tests: all rows not only a page, the summary rows equal the list, the filters in the first rows, "No rows match", 2,000 rows timed, 2,001 rows as PDF refused, names in Devanagari and in Tamil, `<b>` and `<img>` as text, the closing line of AC-9.6 | AC-8.3, 8.4, 8.6 to 8.8, 9.1 to 9.6, 6.4, 6.5 | 1.0 |
| T-21 | Web: `DownloadButton` (and `DownloadPdfButton` on it), the buttons on S-60, S-61 and S-27, the heading and line of AC-6.4, the error texts of 3.3 | AC-6.4, 8.1, 8.3, 8.5, 9.1, 9.5, 11.7 | 0.5 |

### Slice 4: the list exports (about 2 days) — can be cut [Q11]
| Task | Description | Satisfies | Est. |
|---|---|---|---|
| T-22 | `PaymentExportService`, E9: required period, 366 days, 50,000 rows, chunks, total row without reversed payments; tests incl. 50,000 rows timed and the heap measured | AC-10.1, 10.2, 10.5, 10.6, 10.7 | 0.75 |
| T-23 | `ExpenseExportService`, E10: month or financial year, 20,000 rows, total of the counted rows; tests | AC-10.3 to 10.7 | 0.75 |
| T-24 | Web: "Export" on S-30 (asks for the period) and S-45, the "Financial year" filter on S-45 [Q23] | AC-10.1, 10.3, 10.6 | 0.5 |

### Slice 5: the phone (about 1.5 days)
| Task | Description | Satisfies | Est. |
|---|---|---|---|
| T-25 | `mobile/app/(app)/dashboard.tsx`, `DashboardScreen`, `Figure`, the menu, link filters for dues and complaints, `noExportOnThePhone.test.ts`; jest tests for the three roles, a union, a resident, 390 px with ₹99,99,999.99, Hindi and Marathi labels | AC-12.1 to 12.4, 3.5 | 1.5 |

### Slice 6: the proofs (about 2.5 days)
| Task | Description | Satisfies | Est. |
|---|---|---|---|
| T-26 | Load tool: `LOAD_EXPORTS`, `LOAD_ACCOUNTS_EXPORTS`, the larger `seed.sql`, the export answers in `win.py` (200, 409, 429 counted apart; any 500 fails P2). Run 15 minutes with the upload load and 2 export threads; record P1, P2, P3, the highest memory, the number and size of the files in the dev notes. Update the README section on memory with the export limits. **Needs mains power and about 4 GB of free memory** | AC-11.9, 11.10 | 1.0 |
| T-27 | Playwright `reports.spec.ts` (AC-13.10 and every link of 6.2 once) and `reports.screens.spec.ts` (S-59 to S-61 and the changed lists at 1280 px and 390 px in English, Hindi and Marathi) | AC-3.9, 13.7, 13.8, 13.10 | 1.0 |
| T-28 | `FEATURE_REGISTRY.md`, the dev notes with the AC table, the CI times again after all new tests (AC-1.3: if the backend job is now above 20 minutes, apply the split rule of T-1), the list of changed existing tests | AC-1.3, 1.11, 13.9 | 0.5 |

### Order and traps
1. **T-1 → T-2 → T-3 → T-4, push, CI green.** Then T-5 … T-11, T-12 … T-15, T-16 … T-21, T-22 … T-24, T-25, T-26 … T-28.
2. `list(...)` must **call** `totals(...)`. Do not leave the old sum in `list` beside a new one in `totals`: that is the second sum C-1 forbids. `OneSourceIT` cannot see it; the reviewer will.
3. Do not put `hasAnyAuthority` or two permissions into an annotation; the build fails. Do not make one "dashboard" address.
4. Do not call `ExpenseFigures` or `ComplaintFigures` before the permission is known (C-2). In `DashboardService` the `can(...)` comes first.
5. `BillingFigures.billed` builds the filter with status Issued and the bill dates only, **no** `month`: `month` is the billing month and would drop one-time bills dated in another month.
6. An export is never made inside a caller's transaction; `ExportGate` refuses. The controller calls the export service, the service calls the gate.
7. Inside an export, read rows only through `inChunks`. A plain `findAll(spec)` of 50,000 payments keeps them all in memory.
8. A total row of a file is a value HSP adds up. No `SUM(...)` is ever written into a cell (the build rule fails).
9. Amount cells use `Cells.money`; a plain `BigDecimal` keeps today's unformatted cell (the area of a flat in the flat export).
10. `DuesExportRow` has no mobile number and no e-mail. Do not reuse a people DTO for it.
11. No `@NotNull` on list elements (C-9). No new request body exists; keep it so.
12. The texts of the files are English constants on the server (one class `ReportTexts`), not message keys of the request language.
13. T-26 cannot run on battery or with 3.5 GB free. If the run cannot be made, the stage result is DONE WITH ISSUES and AC-11.10 is reported as not met; it is never reported as passed without the record.

## 10. Test strategy hints
**Unit (no database)**
- `ReportPeriodTest` (UTC JVM): current month at 31-Dec 23:50 IST and 01-Jan 00:10 IST; 59 months back accepted, 60 refused, next month refused; 31-Mar and 01-Apr in two financial years.
- `DashboardServiceTest`: narrowing (7.2 point 4); received minus spent negative; all zero.
- `SpreadsheetCellsTest`, `PdfPageSetupTest`, `ExportFileNameTest`, `ExportFormatTest` (csv, xls, empty, upper case).
- `ExportGateTest`: the second request of a person is refused at once; the third request on a server waits and is refused; the place is given back after an exception.
- Shared: `period.test.ts`, `pickFilters.test.ts`, `menu.test.ts` (a list of permissions; the six roles and the unions; `webOnly` on the phone), `reports.test.ts` (addresses and parameters).
- Web: `DashboardScreen.test.tsx` (each role: which parts and which requests are made; a part fails and the others stay; no "Complaints" heading for a Treasurer), `CollectionsReportScreen.test.tsx`, `ComplaintStatisticsScreen.test.tsx`, `DownloadButton.test.tsx` (two presses, one request), the list screens with link filters and export buttons.
- Mobile: `DashboardScreen.test.tsx`, `noExportOnThePhone.test.ts`.

**Integration (Testcontainers), one per address at least**
- `ReportPermissionMatrixIT`: E1 to E10 for the six roles and the unions (AC-3.6, AC-13.3); a Treasurer on E3, E6, E7 → 403; a Committee member on E1, E2, E4, E5, E8 to E10 → 403; residents everywhere → 403; and the **body** of each allowed answer holds no key of a part the role may not see.
- `OneSourceIT` (AC-13.5): the society of the AC; for each figure F1 to F12 it calls the dashboard or report address **and** the list address with the filters of `DASHBOARD_LINKS` and compares to the paisa and to the row; then reverses a payment, cancels a bill, cancels an expense, and compares again. It also asserts that the four bands add up to Overdue.
- `WorkedExampleIT`: AC-4.11 (flat A-302 on 01-Feb-2027 and on 02-Jan-2027) and AC-5.7, with `TimeTravelSupport`.
- `DashboardCollectionsIT`, `DashboardIncomeExpensesIT`, `DashboardComplaintsIT`, `CollectionsReportIT`, `ComplaintStatisticsIT`: the rules of US-4 to US-7 one by one (cancelled bill, late fee, waived late fee, opening dues, late generation, payment entered late, reversal in the next month, waiting expense, category changed, withdrawn complaint, complaint at 23:50 and 00:10 IST).
- `ReportIsolationIT`: two societies, every address and every file.
- `ReportSpeedIT` (tagged, runs in CI): 2,000 flats with 24 bills each, 20,000 expenses, 50,000 complaints loaded with `generate_series` through `OwnerJdbc`; E1 to E4 and E6 each under 3 s (AC-3.13, AC-7.9); the dues file under 10 s as Excel and 20 s as PDF, the payments file under 60 s (N-2).
- `ExportGateIT`, `ExportTriesIT`: 30 files then 429 with the waiting time; a failed export counts nothing and writes no audit row; two servers simulated by two gates on one database (the advisory lock); the 24-hour purge; row-level security of the table (`RlsInventoryIT`).
- `ExportAuditIT` (AC-11.3), `ExportLogTest` (AC-11.11).
- `ReportFilesIT`, `DuesExportIT`, `PaymentExportIT`, `ExpenseExportIT`: content equals the list or the JSON; columns exactly as the AC; `HarmlessCellsCheck` with every text source poisoned; too many rows; missing period; "No rows match"; file name; headers of the answer.
- `GuardRailRulesTest`: the two new rules and their bad examples.

**E2E (Playwright)**: `reports.spec.ts`: a Treasurer opens the dashboard, follows each link of 6.2 and finds the same number, exports the dues list as Excel, and the test opens the file (a small xlsx reader in the test, or `unzip` and the sheet XML) and finds the same total; a Committee member sees the complaint part only; an Owner has no "Dashboard". `reports.screens.spec.ts`: the screenshots.

**For the tester and the security tester**
- Repeat AC-2.1 and AC-2.2 with own files (AC-2.6): a zip bomb, 41 parts, a password, a renamed `.xls`, an outside entity, a formula; and open one exported file of each kind in a real spreadsheet program with `=1+1`, `=HYPERLINK(...)`, `+1`, `-2+3`, `@SUM(A1)` in every text source.
- Ask every address as each role with a made-up parameter (another society's wing id, a month of the future, `format=csv`, `format=../x`, `page=5`).
- Try to get the complaint figures as a Treasurer through E1, E2, E4 and the files, and the money figures as a Committee member through E3, E6, E7.
- 31 exports in an hour; two tabs at once; a second server.
- The audit row and the server log after an export with a name and a search text planted.

## 11. Risks & decisions (ADRs)
**ADRs:** new `ADR-018-reports-and-exports.md`. Amended on 2026-12-26: ADR-007 (narrowing rule; `ExportTries` on the list of direct SQL), ADR-010 (Apache POI 6.0.1 remark with the check list; typed cells), ADR-012 (table `export_attempt`, one owner function), ADR-014 (page set-up). `ARCHITECTURE.md`: modules, cross-cutting rows, versions.

| # | Risk | Likelihood | Effect | What the design does |
|---|---|---|---|---|
| R-1 | A second sum drifts from its list (C-1) | Medium | Wrong figures before the committee | `list` calls `totals`; one predicate for the dues; `OneSourceIT`; trap 2 |
| R-2 | REPEATABLE READ does not work with the society binding (`SocietyBindingJpaDialect`); **not tried** | Low | E-18 only partly true | First thing of T-18: a test that binds a society in such a transaction and sees no row committed after its start. Fallback in 5.5 and a report to the Manager |
| R-3 | Exports beside the upload load pass 90 % of the memory limit; the estimates of 5.5 are **not measured** | Medium | AC-11.10 fails | Budget of 64 MB per export, 2 at once; the ladder of 5.5; never a changed mark |
| R-4 | The offline test step of T-1 misses an artefact that Maven fetches late (a test provider) | Medium | CI red at once, with a clear message | That is the intended behaviour; the developer adds the artefact to the download step |
| R-5 | The CI backend job passes 20 minutes with the new tests (`ReportSpeedIT` loads 148,000 rows) | Medium | Slow feedback | 30-minute limit (T-1); the split rule; T-28 measures again |
| R-6 | Offset reads of 50 chunks get slow at the end | Low | Payments file above 60 s | Measured in T-22; the fallback is a keyset read on (sort field, id) inside `inChunks`, without a change for its callers |
| R-7 | The Mukta font has no glyph for U+2212 | Unknown | "?" in a PDF amount | RF-4: check first, hyphen-minus otherwise |
| R-8 | Apache POI 6.0.1 changed a limit or a default (not checked by anybody yet) | Unknown | A guard of the import silently off | T-4 before any export; AC-2.7 stops the export stories |
| R-9 | Narrowing is forgotten in a later change | Low | A person with a future role sees a figure early | The fixed code shape, `DashboardServiceTest`, ADR-007 |
| R-10 | T-26 cannot run on this computer (battery, 3.5 GB free; the tool needs about 4 GB and mains power) | High today | AC-11.10 open | Trap 13: reported as not met, never as passed |
| R-11 | The month chooser offers 60 months, and each change runs up to three requests | Low | Load | Each is a few indexed sums; B-004 covers general request limits |

**Decisions that are not defaults of the product owner** (recorded in ADR-018): the module `com.hsp.report` above the three features; per-part addresses; no new permission; `ReportDocument` as the one description for both formats; the export gate with its limits; files as whole byte arrays; GET for exports (as the flat export).

**For the Manager:** (1) DC-16 into B-007. (2) F-012 changes three screens of earlier features: a filter on S-24 (F-004), a filter on S-45 (F-007, Q23), export buttons on S-27, S-30 and S-45. (3) E1 to E4 and E6 into the list of B-004. (4) Q22 and Q23 are new defaults, not approved.

## 12. AC → design mapping
All 114 ACs. "Test" names the test that proves it; "dev notes" means the proof is a record the AC asks for.

| AC | Task(s) | Endpoint / screen | Test |
|---|---|---|---|
| AC-1.1 | T-1 | `ci.yml` | the workflow file; a green run |
| AC-1.2 | T-1 | `ci.yml` (download step, offline test step) | a green run; dev notes |
| AC-1.3 | T-1, T-28 | — | dev notes (10 runs, decision) |
| AC-1.4 | T-2 | `keys.test.ts` | the test itself; dev notes (key taken away) |
| AC-1.5 | T-2 | — | dev notes (10 runs, times) |
| AC-1.6 | T-3 | `JvmTimeZone` | `JvmTimeZoneTest` |
| AC-1.7 | T-3 | profile `zone-ist`, `ZoneOrderCheck` | the suite, red before and green after (dev notes) |
| AC-1.8 | T-3 | — | dev notes (list of tests) |
| AC-1.9 | T-3 | `NotificationStore` (maybe) | dev notes; the notification tests in both zones if changed |
| AC-1.10 | slice 0 | — | dev notes (commits, CI run) |
| AC-1.11 | slice 0, T-28 | — | dev notes (changed tests) |
| AC-2.1 | T-4 | `SpreadsheetReader` | `SpreadsheetTest` (existing, unchanged), the flat import tests |
| AC-2.2 | T-4 | `SpreadsheetWriter` | `SpreadsheetTest` (six beginnings, no formula) |
| AC-2.3 | T-4 | build | `GuardRailRulesTest`, `dependency:tree`, CI scan |
| AC-2.4 | T-4, T-16 | flat import and export | the F-003 tests and `import.spec.ts`, unchanged |
| AC-2.5 | T-4 | ADR-010 | the remark with results |
| AC-2.6 | — (security stage) | — | `05-security-report.md` |
| AC-2.7 | T-4 | — | dev notes; the order of the tasks |
| AC-3.1 | T-9, T-14 | E1 to E3; S-59 | `DashboardScreen.test.tsx`, `ReportPermissionMatrixIT` |
| AC-3.2 | T-9, T-14 | E3 → 403; S-59 | `ReportPermissionMatrixIT` (body), `DashboardScreen.test.tsx` |
| AC-3.3 | T-9, T-14 | E1, E2 → 403; S-59 | the same |
| AC-3.4 | T-9, T-14 | E1 to E3 | `ReportPermissionMatrixIT` (unions) |
| AC-3.5 | T-9, T-12, T-25 | all → 403; menus | `ReportPermissionMatrixIT`, `menu.test.ts`, `reports.spec.ts` |
| AC-3.6 | T-9, T-11 | E1 to E10 | `ReportPermissionMatrixIT`, `DashboardServiceTest` |
| AC-3.7 | T-8, T-14 | `month` of E1 to E3 | `ReportPeriodTest`, `DashboardCollectionsIT` (400) |
| AC-3.8 | T-8 | — | `ReportPeriodTest` (UTC JVM) |
| AC-3.9 | T-13, T-27 | the links of 6.2 | `OneSourceIT`, `reports.spec.ts` |
| AC-3.10 | T-9 | E1 to E3 (nothing stored) | `OneSourceIT` (second pass) |
| AC-3.11 | T-9, T-14 | E1 to E3 | `DashboardCollectionsIT` etc. (empty society) |
| AC-3.12 | T-14 | S-59 | `DashboardScreen.test.tsx` |
| AC-3.13 | T-11 | E1 to E3 | `ReportSpeedIT` |
| AC-4.1 | T-5, T-9 | E1 `billed` | `DashboardCollectionsIT` |
| AC-4.2 | T-5 | E1 `billed` | `DashboardCollectionsIT` |
| AC-4.3 | T-5, T-13 | E11; S-24 | the bills list test of F-004 with new cases for the bill date filter, `OneSourceIT` |
| AC-4.4 | T-5, T-9 | E1 `received` | `DashboardCollectionsIT` |
| AC-4.5 | T-5 | E1 `received` | `DashboardCollectionsIT` |
| AC-4.6 | T-5, T-9 | E1 `billed.outstanding` | `OneSourceIT` |
| AC-4.7 | T-5, T-9, T-14 | E1 `dues` | `OneSourceIT` |
| AC-4.8 | T-14, T-19 | S-59; the files | `DashboardScreen.test.tsx`, `ReportFilesIT` |
| AC-4.9 | T-10, T-15 | E4; S-60 | `CollectionsReportIT` (cells equal E1, total = sum) |
| AC-4.10 | T-8 | E4 | `ReportPeriodTest`, `CollectionsReportIT` |
| AC-4.11 | T-11 | E1, E4 | `WorkedExampleIT` |
| AC-5.1 | T-6, T-9 | E2 `spent` | `OneSourceIT` |
| AC-5.2 | T-9 | E2 `waiting` | `DashboardIncomeExpensesIT` |
| AC-5.3 | T-9, T-14 | E2 `received`; S-59 | `DashboardIncomeExpensesIT`, `DashboardScreen.test.tsx` |
| AC-5.4 | T-9, T-14 | E2 `receivedMinusSpent` | `DashboardServiceTest`, `period.test.ts`, `DashboardScreen.test.tsx` |
| AC-5.5 | T-10, T-15 | E4; S-60 | `CollectionsReportIT` |
| AC-5.6 | T-6, T-10, T-13 | E2 `byCategory`, E4 `spentByCategory` | `OneSourceIT`, `CollectionsReportIT` |
| AC-5.7 | T-11 | E2 | `WorkedExampleIT` |
| AC-5.8 | T-9 | E1, E2, E4 | `DashboardServiceTest` |
| AC-5.9 | T-6 | E2 | `DashboardIncomeExpensesIT` |
| AC-6.1 | T-5, T-14 | E1 `dues.bands` | `OneSourceIT` (bands add up) |
| AC-6.2 | T-13 | S-27 with link filters | `reports.spec.ts`, `DuesListScreen.test.tsx` |
| AC-6.3 | T-5 | E1 `dues.overdue` | `DashboardCollectionsIT` (due today, opening dues, advance) |
| AC-6.4 | T-14, T-20, T-21 | S-59, S-27, the dues files | `DuesListScreen.test.tsx`, `DuesExportIT` |
| AC-6.5 | T-5, T-20 | E8 | `DuesExportIT` (no owner; sold flat) |
| AC-6.6 | T-5 | E1, E8 | `DashboardCollectionsIT` |
| AC-6.7 | T-9 | E1, E8 → 403 | `ReportPermissionMatrixIT` |
| AC-7.1 | T-9, T-14 | E3 `now` | `OneSourceIT` (equals `/complaints/figures`) |
| AC-7.2 | T-7, T-9 | E3 `raised`, `closed` | `DashboardComplaintsIT` |
| AC-7.3 | T-7, T-10, T-15 | E6; S-61 | `ComplaintStatisticsIT`, `OneSourceIT` (F12 against the list) |
| AC-7.4 | T-7, T-10, T-15 | E6 `closed`, `ratings` | `ComplaintStatisticsIT` |
| AC-7.5 | T-7 | E3, E6 | `ComplaintStatisticsIT` (withdrawn, text removed, raiser left, category changed) |
| AC-7.6 | T-9, T-19 | E3, E6, E7 | `ReportApiShapeTest`, `ReportFilesIT` |
| AC-7.7 | T-7 | E3, E6 | `DashboardComplaintsIT` (UTC JVM) |
| AC-7.8 | T-7, T-9 | E3, E6, E7 → 403 | `ReportPermissionMatrixIT`; `GuardRailRulesTest` (report has no query) |
| AC-7.9 | T-11 | E6 | `ReportSpeedIT` |
| AC-8.1 | T-19, T-21 | E5; S-60 | `ReportFilesIT` |
| AC-8.2 | T-16, T-19 | every Excel file | `SpreadsheetCellsTest`, `ReportFilesIT`, `HarmlessCellsCheck` (no formula) |
| AC-8.3 | T-20, T-21 | E8; S-27 | `DuesExportIT` |
| AC-8.4 | T-20 | E8 | `DuesExportIT` (headings; no number or e-mail anywhere in the file) |
| AC-8.5 | T-19, T-21 | E7; S-61 | `ReportFilesIT` |
| AC-8.6 | T-18 | every file | `ExportFileNameTest`, the file tests |
| AC-8.7 | T-20, T-22, T-23 | E8 to E10 | the three export tests |
| AC-8.8 | T-18, T-20 | E8 to E10 | the three export tests |
| AC-8.9 | T-16, T-18 | every file | `ReportFilesIT` (request in Hindi, labels in English), `SpreadsheetCellsTest` (date format) |
| AC-9.1 | T-17, T-19, T-20, T-21 | E5, E7, E8 with `format=pdf` | `PdfPageSetupTest`, `ReportFilesIT`, `DuesExportIT` (`PdfText`) |
| AC-9.2 | T-17, T-20 | the PDFs | `DuesExportIT` (`PdfText`, glyph check as in `PdfDocumentTest`) |
| AC-9.3 | T-19, T-20 | the PDFs | `DuesExportIT` (`PdfSafety`) |
| AC-9.4 | T-17, T-20 | E8 pdf | `DuesExportIT`, `ReportSpeedIT` |
| AC-9.5 | T-20, T-21 | E8 pdf → `EXPORT_TOO_LARGE` | `DuesExportIT`, `DuesListScreen.test.tsx` |
| AC-9.6 | T-20 | E8 pdf | `DuesExportIT` |
| AC-10.1 | T-22, T-24 | E9; S-30 | `PaymentExportIT`, `PaymentsListScreen.test.tsx` |
| AC-10.2 | T-22 | E9 | `PaymentExportIT` |
| AC-10.3 | T-6, T-23, T-24 | E10, E12; S-45 | `ExpenseExportIT`, `ExpensesListScreen.test.tsx` |
| AC-10.4 | T-23 | E10 | `ExpenseExportIT` |
| AC-10.5 | T-22, T-23 | E9, E10 → `EXPORT_TOO_LARGE` | the two export tests (limits lowered by a setting) |
| AC-10.6 | T-22, T-23, T-24 | E9, E10 | `ReportPermissionMatrixIT`, the screen tests |
| AC-10.7 | T-22, T-23 | E9, E10 | the two export tests with `HarmlessCellsCheck`, `ExportAuditIT` |
| AC-11.1 | T-16, T-18 to T-20, T-22, T-23 | every Excel file | `HarmlessCellsCheck` in the five file tests |
| AC-11.2 | T-18 | `format` of E5, E7 to E10 | `ExportFormatTest`, `ReportPermissionMatrixIT` (csv → 400) |
| AC-11.3 | T-18 | every export | `ExportAuditIT` |
| AC-11.4 | T-18 | — | `ExportAuditIT`; no address reads the audit log |
| AC-11.5 | T-18 to T-20, T-22, T-23 | E5, E7 to E10 | `ReportPermissionMatrixIT`, `ReportIsolationIT`, the header asserts |
| AC-11.6 | T-18 | every export | `ExportGateIT` (no stored file row, no temporary file left) |
| AC-11.7 | T-18, T-21 | `EXPORT_IN_PROGRESS` | `ExportGateTest`, `ExportGateIT`, `DownloadButton.test.tsx` |
| AC-11.8 | T-18 | `RATE_LIMITED` | `ExportTriesIT` |
| AC-11.9 | T-18, T-26 | 5.5 (table, budget) | `ExportGateTest`; dev notes and README (measured figures) |
| AC-11.10 | T-26 | load tool | the recorded run (dev notes) |
| AC-11.11 | T-18 | the log line | `ExportLogTest` |
| AC-12.1 | T-25 | phone S-59 | mobile `DashboardScreen.test.tsx` |
| AC-12.2 | T-25 | phone links | the same; `pickFilters.test.ts` |
| AC-12.3 | T-12, T-25 | menu, no export | `menu.test.ts`, `noExportOnThePhone.test.ts` |
| AC-12.4 | T-25 | phone S-59 | mobile `DashboardScreen.test.tsx` (390 px, hi, mr); DC-16 not passed |
| AC-13.1 | T-11 | every address | `ReportIsolationIT` |
| AC-13.2 | T-18 | `export_attempt` | `RlsInventoryIT`, `ExportTriesIT` |
| AC-13.3 | T-11 | every address | `ReportPermissionMatrixIT`, `menu.test.ts` |
| AC-13.4 | T-9, T-16 | every amount | `DashboardCollectionsIT` (0.10 + 0.20 + 1,234.56), `ReportFilesIT`, `ReportApiShapeTest` (amounts are strings) |
| AC-13.5 | T-11 | — | `OneSourceIT` |
| AC-13.6 | T-9, T-12, T-18 | texts | `keys.test.ts`, `I18nTranslationsTest` |
| AC-13.7 | T-27 | S-59 to S-61, S-24, S-27, S-30, S-45 | `reports.screens.spec.ts` |
| AC-13.8 | T-14, T-15, T-27 | the screens | the screen tests (accessible names), `reports.screens.spec.ts` |
| AC-13.9 | all, T-28 | — | CI; dev notes |
| AC-13.10 | T-27 | — | `reports.spec.ts` |

**Count:** 114 of 114 ACs have a task and a test or a named record. AC-2.6 belongs to the security stage. AC-11.10 and AC-12.4 (device part, DC-16) depend on things outside the code (a run on mains power; a real phone).

## ▶ START NEXT AGENT
| | |
|---|---|
| **Next agent** | `developer` |
| **Feature** | F-012 Admin dashboard & reports, folder `docs/features/F-012-admin-dashboard-reports/` |
| **Branch** | `feature/F-012-admin-dashboard-reports` (base `housing_society_1`) |
| **Ready to start?** | ✅ Yes: `02-design.md` exists (28 tasks in 7 slices, 114 of 114 ACs mapped), plan status "Design done", ADR-018 written. The first run is slice 0 only (T-1 to T-4) |
| **Command** | `/next-step F-012` |
| **Waiting on you** | Nothing blocks. Q1 to Q23 have the default applied, product owner to review, none approved. New in this stage: Q22 (2 files at once per server) and Q23 ("Financial year" filter on the expenses list). Q11 decides whether slice 4 is built |

**Copy-paste prompt:**
> Use the **developer** agent for **F-012 Admin dashboard & reports** (`docs/features/F-012-admin-dashboard-reports/`).
> 1. Read first: `CLAUDE.md` → `docs/PROJECT_PLAN.md` (row F-012; B-078, B-079, B-080) → `01-requirements.md` (US-1, US-2, section 4.1) → `02-design.md` (section 0, then section 9 "Slice 0" and "Order and traps") → `docs/decisions/ADR-018-reports-and-exports.md`, the remark of 2026-12-26 in `ADR-010` → `docs/FEATURE_REGISTRY.md` → the latest note in `HANDOFF.md` (architect → developer, 2026-12-26).
> 2. Work on branch `feature/F-012-admin-dashboard-reports` (`git switch feature/F-012-admin-dashboard-reports`). Never commit to `housing_society_1`.
> 3. Check before starting: `02-design.md` exists, the plan status of F-012 is "Design done", the working tree is clean. If any is false, stop and report BLOCKED.
> 4. Your task in this run: **slice 0 only**, tasks T-1 (B-078, CI), T-2 (B-079, key test), T-3 (B-080, time zone), T-4 (US-2, Apache POI 6.0.1) → one commit or more per task, pushed, CI green, `03-dev-notes.md` started with the records AC-1.3, 1.4, 1.5, 1.7, 1.8, 1.9, 1.10, 1.11 and AC-2.1 ask for, and the results under the remark in ADR-010. **No F-012 code in this run.**
> 5. Focus on: AC-1.1 to AC-1.11, AC-2.1 to AC-2.5, AC-2.7. Reuse: the existing `SpreadsheetTest`, `OwnerJdbc`, the CI workflow. Watch out: the test step of CI is never repeated, only the download step; the 5-second limit of the key test is not raised; no test is removed, skipped or weakened; if a spreadsheet guard fails with 6.0.1 and cannot be repaired in `com.hsp.common.spreadsheet`, stop and report (AC-2.7).
> 6. Business defaults Q1 to Q23 are applied, not approved. A new question gets a default and the mark "Default applied, product owner to review".
> 7. Finish with `plan-check`, `handoff` and your own ▶ START NEXT AGENT block (next: `developer` again for slice 1, unless something is blocked).
