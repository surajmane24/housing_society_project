# Handoff log — F-012 Admin dashboard & reports

---
## 2026-12-26 11:17 — manager → business-analyst
**Feature:** F-012 Admin dashboard & reports  **Stage result:** DONE (plan change recorded, F-012 prepared; no requirements written)
**Plan status set to:** Not started, "Next feature"
**Branch:** `feature/F-012-admin-dashboard-reports` (from `origin/housing_society_1`, `0d01235`)  **Last commit:** this one (`F-012: manager — plan change and handoff`)  **Pushed:** yes

### What I did
- Recorded the plan change of the product owner of 2026-12-26. **Approved are these four points and nothing else:** (1) the login code goes to the registered e-mail address, SMS later; (2) an e-mail address is required for new people; (3) F-011 Advertisements moves to Phase 2; (4) order: F-012, then F-025.
- F-012 is the next feature. Its first developer task is B-078 to B-080 (moved from F-011). Eight entry conditions are in its plan row.
- F-025 is now "Login codes by e-mail"; SMS with DLT is the new F-026 (Phase 2, no date). Neither is part of F-012.
- Checked: F-009 merged (#27), Apache POI 6.0.1 merged after it (#25), CI 51901814658 on `0d01235` green in all three jobs.

### Self-verification
| Input item | Status | Evidence |
|---|---|---|
| F-011 to Phase 2, conditions kept | ✅ | plan section 3, Phase 2; milestones; Phase 1 phase-end checks |
| F-012 next, entry conditions | ✅ | plan row F-012 |
| F-025 rescoped, SMS an own item | ✅ | plan rows F-025 and F-026; B-001, B-004, B-007, B-010, B-014, B-017, B-045, B-065 |
| Dependencies of F-012 | ✅ | F-005, F-007 and F-009 are Done and merged |
| Tests | not run | documents only |

### Instructions for business-analyst
1. **Read:** `CLAUDE.md` → `docs/PROJECT_PLAN.md` (row F-012 with its eight entry conditions; B-078 to B-080, B-021) → `docs/FEATURE_REGISTRY.md` → `docs/decisions/ADR-010-spreadsheet-import-export.md` and `ADR-014-pdf-documents.md` → the requirements of F-005, F-007 and F-009 (what each figure means and who may see it) → `docs/features/F-009-complaints/01-requirements.md` also as the model for form.
2. **Do:** write `01-requirements.md` from `docs/templates/REQUIREMENT_TEMPLATE.md`. US-1 is the carry-over B-078 to B-080. Then: collection against pending, expense against income, the defaulters list, complaint figures, export to Excel and PDF.
3. **Say exactly for every figure:** what is counted and what is not (cancelled bills, reversed payments, advances, opening dues, late fees, one-time charges, expenses that wait for approval), which month or year it belongs to (Asia/Kolkata), and which existing list shows the same number.
4. **Questions that need a default:** what "income" is (money received or bills issued); who is a defaulter (from which amount or how many days); who sees which part; which periods; what the files contain and in which language; whether the phone shows the dashboard and the exports; whether a monthly summary by e-mail is wanted (F-010 left that to F-012).
5. **Reuse:** `ExpenseFigures`, `ComplaintFigures`, the dues list and its rules, `SpreadsheetWriter`, `PdfDocument`, `InrFormat`, `ListPage`, `ListScreen`, `DownloadPdfButton`, `saveDownload`, `saveOrShareFile`, `MenuItem.webOnly`.
6. **Watch out for:**
   - `ComplaintFigures` and `ExpenseFigures` check no permission. The Treasurer sees no complaint figure, a Committee member sees no money today, residents see nothing. A person with two roles sees both parts.
   - The defaulters list holds names and debts. Say who may export it and that each export leaves an audit row.
   - Text such as `=1+1` must be harmless in every exported cell, also in a CSV if there is one.
   - The Excel library is a new major version (6.0.1): entry condition 5 becomes a criterion.
   - Not in scope: ledger, bank reconciliation, Tally (F-022), a statement for residents, login and e-mail codes (F-025), SMS (F-026), advertisements (F-011).
   - Nothing can be tried on a real phone now; phone checks go to B-007 and never count as passed.
7. **Business questions:** give each the recommended default and record it as **"Default applied, product owner to review"**. That is not an approval; never write "approved". Only a question without a safe default stops the work.

### Open questions / blockers
- None blocks F-012.
- For the product owner, not for F-012: the 89 defaults of F-006 to F-009 are not reviewed; B-052, B-060 and the numbers of B-067 (default 20) and B-076 (default 10) are open; a mail provider and a sender domain are needed before the first real user (F-025).

Plan check: F-012 in scope ✅, deps F-005, F-007, F-009 Done ✅, branch `feature/F-012-admin-dashboard-reports` ✅, status → Not started (next feature)

## ▶ START NEXT AGENT
| | |
|---|---|
| **Next agent** | `business-analyst` |
| **Feature** | F-012 Admin dashboard & reports, folder `docs/features/F-012-admin-dashboard-reports/` |
| **Branch** | `feature/F-012-admin-dashboard-reports` (base `housing_society_1`) |
| **Ready to start?** | ✅ Yes: F-005, F-007 and F-009 are Done and merged, the entry conditions are in the plan, this note exists |
| **Command** | `/next-step F-012` |
| **Waiting on you** | Nothing for F-012. Open beside it: the 89 defaults of F-006 to F-009, B-052, B-060, the numbers of B-067 and B-076, a mail provider and sender domain for F-025 |

**Copy-paste prompt:**
> Use the **business-analyst** agent for **F-012 Admin dashboard & reports** (`docs/features/F-012-admin-dashboard-reports/`).
> 1. Read first: `CLAUDE.md` → `docs/PROJECT_PLAN.md` (row F-012 with its eight entry conditions; B-078 to B-080, B-021) → `docs/FEATURE_REGISTRY.md` → `docs/decisions/ADR-010-spreadsheet-import-export.md`, `ADR-014-pdf-documents.md` → `01-requirements.md` of F-005, F-007 and F-009 → the latest note in `HANDOFF.md` (manager → business-analyst, 2026-12-26).
> 2. Work on branch `feature/F-012-admin-dashboard-reports` (`git switch feature/F-012-admin-dashboard-reports`). Never commit to `housing_society_1`.
> 3. Check before starting: F-005, F-007 and F-009 are Done, F-012 is "Not started" and named the next feature, `01-requirements.md` does not exist, the working tree is clean. If any is false, stop and report BLOCKED.
> 4. Your task: write the requirements → deliver `docs/features/F-012-admin-dashboard-reports/01-requirements.md`, plan status "Requirements done", committed and pushed on the feature branch. Documents only.
> 5. Focus on: US-1 = B-078 to B-080; then collection against pending, expense against income, defaulters list, complaint figures, export to Excel and PDF. Define every figure exactly: what is counted, which period in Asia/Kolkata, which existing list shows the same number. Reuse: `ExpenseFigures`, `ComplaintFigures`, the dues list, `SpreadsheetWriter`, `PdfDocument`, `ListPage`, `ListScreen`. Watch out: the Treasurer sees no complaint figures, a Committee member no money, residents nothing (permissions of today); names and debts in exports need an audit row; `=1+1` harmless in every exported cell; Apache POI is now 6.0.1 and its limits are checked again; no ledger (F-022), no login or SMS (F-025, F-026), no advertisements (F-011); nothing can be tried on a real phone.
> 6. Business questions: give each the recommended default and record it as "Default applied, product owner to review". No default is approved. Only a question without a safe default stops the work.
> 7. Finish with `plan-check`, `handoff` and your own ▶ START NEXT AGENT block (next: `architect`).

---
## 2026-12-26 12:00 (time approximate) — business-analyst → architect
**Feature:** F-012 Admin dashboard & reports  **Stage result:** DONE
**Plan status set to:** Requirements done
**Branch:** `feature/F-012-admin-dashboard-reports`  **Last commit:** none by this stage (`c8c4c68` is still the head)  **Pushed:** no (the business analyst had no shell; the coordinator commits and pushes `01-requirements.md`, `HANDOFF.md` and `docs/PROJECT_PLAN.md` with the message `F-012: requirements — 01-requirements.md`)

### What I did
- Wrote `01-requirements.md`: **13 stories, 114 ACs**, 15 business rules, the table of 14 figures (section 4.1), permission table (4a), screens S-59 to S-61 and four extended lists, 22 edge cases, 21 questions, reuse table, traceability.
- US-1 is the carry-over B-078, B-079, B-080 (first developer task). US-2 checks the spreadsheet limits again with Apache POI 6.0.1 before the first export (entry condition 5).
- Read the code to define each figure against what exists: `ExpenseFigures`, `ComplaintFigures`, `DuesListService`, the bills and payments list addresses, `RolePermissions`, the menu, the CI workflow.
- Plan row F-012 set to "Requirements done"; one line added to the status log. Documents only: no code, no test was run.

### Self-verification
- Input items covered: all (traceability table, `01-requirements.md` section 12): the five points of the plan row, the product owner's "start with B-078, B-079, B-080", the eight entry conditions, the points 3, 4 and 6 of the Manager's note.
- Partial or not done: nothing in the document. **Not done by me:** commit and push (no shell). **Not checked:** the legal meaning of "defaulter" in any state (Q4 says so); what `SpreadsheetWriter` and `PdfDocument` can do beyond their registry lines (design questions D-6, D-7).
- Every business question has its default applied and is marked "Default applied, product owner to review". **None is approved. None is without a safe default, so nothing stopped the work.**

### Instructions for architect
1. **Read:** `CLAUDE.md` → plan row F-012 (eight entry conditions) and B-078 to B-080, B-021, B-004 → `01-requirements.md` (section 4.1 first, then 4a, 11, 13) → `docs/FEATURE_REGISTRY.md` → ADR-010, ADR-014, ADR-017 (memory figure) → `02-design.md` of F-005, F-007, F-009.
2. **Do:** write `02-design.md`: slices with estimates, every one of the 114 ACs mapped to a task and a test. Slice 0 = US-1 (three parts, own commits) and US-2, before any F-012 code. Answer D-1 to D-11.
3. **Key business rules:**
   - F-012 reads only; it writes audit rows and nothing else. No stored figure, no job, no message, no file kept.
   - One figure, one source (BR-3, C-1): Billed = live bills by **bill date**; Received = live payments by **date received** (this is "income"); Spent = counted expenses by expense date; dues, overdue and advances **as on today** from the dues list; complaints from `ComplaintFigures` only. Each number equals the summary of the list it links to (AC-3.9, AC-13.5).
   - The defaulters list is the dues list S-27 with "Overdue only". No second list.
   - Who sees what = the permissions of today, checked on the server for each part and each file: Treasurer no complaint figure, Committee member no money figure, residents nothing, two roles = both parts.
   - Exports: `.xlsx` and `.pdf` only, web only, English labels; every text cell harmless; one audit row per file without names, amounts or search text; limits of BR-12.
4. **Reuse:** `ExpenseFigures` and `ComplaintFigures` (extend inside), the sums behind `BillPage`, `PaymentPage` and `DuesPage`, `DuesListService`, `FinancialYear`, `SpreadsheetWriter`, `PdfDocument`, `InrFormat`, `FileResponses`, `FlatExportService` and `AuditAction.EXPORT` as the pattern, `ListPage`, `ListScreen`, `useListState`, `COMPLAINT_FIGURE_FILTERS`, `saveDownload`, `DownloadPdfButton`, `MenuItem.webOnly`, the load tool.
5. **Riskiest parts:** (1) the permission check per part: an "any of these permissions" guard on one dashboard address would hand the Treasurer the complaints and the Committee member the money; (2) a second sum that drifts from its list; (3) the dues file with names and debts; (4) memory under exports next to the upload load, which was proven with little room (AC-11.9, AC-11.10); (5) Apache POI 6.0.1, not checked by anybody yet; (6) periods in Asia/Kolkata on a server in UTC.
6. **Watch out for:**
   - The bills list filters by billing month only; one-time bills have none. F1 and F2 need the new filter "bill date from / to" (AC-4.3).
   - `ComplaintFigures` has only `now(...)`; `ExpenseFigures` has no sum by category for a year. Extend these classes; do not count elsewhere.
   - `DuesListService` looks owner names up for the shown page only; the export needs all rows.
   - The build rule "expenses never use billing" stays; the report code sits above both.
   - Amounts in Excel must be number cells that lose no paisa; no formula is ever written.
   - B-021 is not triggered: F-012 neither shows nor exports the audit log. Keep free text out of the new audit rows all the same.
   - Not in scope: ledger, bank reconciliation, Tally (F-022), a statement for residents, charts, CSV, a monthly e-mail, login codes (F-025), SMS (F-026), advertisements (F-011).
   - Nothing can be tried on a real phone; DC-16 is new and not passed.

### Open questions / blockers
- **No blocker.** Q1 to Q21 for the product owner, all with the default applied, product owner to review, none approved. First: Q1 (income = money received), Q2 and Q3 (who sees which part; Committee members see no money totals), Q4 and Q5 (who is on the defaulters list; who exports it; no mobile numbers in the file), Q11 (dues, payments and expenses lists are exported; cutting the last two removes US-10), Q13 (no monthly e-mail).
- For the Manager: add **DC-16** to B-007; note that F-012 adds a filter to the bills list of F-004 (AC-4.3) and "Export" buttons to the lists S-27, S-30 and S-45.
- For the coordinator: commit and push the three files before the architect starts.

Plan check: F-012 in scope ✅, deps F-005, F-007, F-009 Done ✅, branch `feature/F-012-admin-dashboard-reports` ✅ (as reported by the coordinator; not checked by me, no shell), status → Requirements done

## ▶ START NEXT AGENT
| | |
|---|---|
| **Next agent** | `architect` |
| **Feature** | F-012 Admin dashboard & reports, folder `docs/features/F-012-admin-dashboard-reports/` |
| **Branch** | `feature/F-012-admin-dashboard-reports` (base `housing_society_1`) |
| **Ready to start?** | ✅ Yes: `01-requirements.md` exists (13 stories, 114 ACs), plan status "Requirements done", no question blocks the design. The two changed files and the new one must be committed and pushed first (the business analyst had no shell) |
| **Command** | `/next-step F-012` |
| **Waiting on you** | Nothing blocks. Q1 to Q21 have the default applied, product owner to review, none approved; look first at Q1, Q2, Q3, Q4, Q5, Q11, Q13 |

**Copy-paste prompt:**
> Use the **architect** agent for **F-012 Admin dashboard & reports** (`docs/features/F-012-admin-dashboard-reports/`).
> 1. Read first: `CLAUDE.md` → `docs/PROJECT_PLAN.md` (row F-012 with its eight entry conditions; B-078 to B-080, B-021, B-004) → `docs/features/F-012-admin-dashboard-reports/01-requirements.md` (section 4.1 first, then sections 4a, 11 and 13) → `docs/FEATURE_REGISTRY.md` → `docs/decisions/ADR-010-spreadsheet-import-export.md`, `ADR-014-pdf-documents.md`, `ADR-017` (memory figure) → `02-design.md` of F-005, F-007 and F-009 (the list sums, `ExpenseFigures`, `ComplaintFigures`) → the latest note in `HANDOFF.md` (business-analyst → architect, 2026-12-26).
> 2. Work on branch `feature/F-012-admin-dashboard-reports` (`git switch feature/F-012-admin-dashboard-reports`). Never commit to `housing_society_1`.
> 3. Check before starting: `01-requirements.md` exists and is committed, the plan status of F-012 is "Requirements done", the working tree is clean. If any is false, stop and report BLOCKED.
> 4. Your task: design F-012 → deliver `docs/features/F-012-admin-dashboard-reports/02-design.md` (tasks in slices with estimates, every one of the 114 ACs mapped to a task and a test), an ADR-010 remark plan for Apache POI 6.0.1, plan status "Design done", committed and pushed on the feature branch.
> 5. Focus on: US-1 (B-078, B-079, B-080) and US-2 as slice 0 before any F-012 code; then US-3 to US-13. Answer D-1 to D-11. Reuse: `ExpenseFigures` and `ComplaintFigures` (extend inside, never a second count), the sums of the bills, payments and dues lists, `DuesListService`, `SpreadsheetWriter`, `PdfDocument`, `InrFormat`, `FileResponses`, `FlatExportService` as the pattern, `ListPage`, `ListScreen`, `saveDownload`, `MenuItem.webOnly`. Watch out: every part and every file is checked on the server for the person who asks (the Treasurer no complaints, a Committee member no money); one figure has one source (AC-13.5); the bills list has no filter by bill date yet; names and debts in the dues file need harmless cells and an audit row without free text; state the largest file and the number of exports at once and keep heap + 1,200 MB (AC-11.9, AC-11.10); no CSV, no stored figure, no message, nothing for residents; nothing can be tried on a real phone (DC-16).
> 6. Business defaults Q1 to Q21 are applied, not approved: do not treat any as decided by the product owner; a new question gets a default and the mark "Default applied, product owner to review".
> 7. Finish with `plan-check`, `handoff` and your own ▶ START NEXT AGENT block (next: `developer`).

---
## 2026-12-26 12:04 (clock of the computer; the note before this one gave an approximate time) — architect → developer
**Feature:** F-012 Admin dashboard & reports  **Stage result:** DONE
**Plan status set to:** Design done
**Branch:** `feature/F-012-admin-dashboard-reports`  **Last commit:** this one (`F-012: design — 02-design.md, ADR-018`)  **Pushed:** yes

### What I did
- Wrote `02-design.md`: **28 tasks in 7 slices, about 21 days; 114 of 114 ACs mapped** to a task, an address or screen, and a named test (section 12). D-1 to D-11 answered (section 0.2).
- **12 addresses:** 3 dashboard parts, 2 reports, 5 exports, 2 changed lists (bills: filter by bill date; expenses: filter by financial year). **No new permission.**
- **2 migrations planned:** `V27__complaint_closed_index.sql` (one index), `V28__export_attempts.sql` (technical table with row-level security for "30 files an hour").
- **New ADR-018** (reports and exports). Amended: ADR-007 (a second permission may only leave a figure out; lists to extend), ADR-010 (Apache POI 6.0.1 remark with the check list, results left for T-4; typed cells), ADR-012 (table and function X-13), ADR-014 (landscape, header lines). `ARCHITECTURE.md` updated.
- Plan row F-012 → "Design done", one risk, one status-log line. Two new questions Q22 and Q23 added to `01-requirements.md` section 10.
- **Documents only. No code, no spike, no test, no measurement.** Read for the design: the list and figure services, the spreadsheet and PDF components, the guard rails, the migrations, the menu, the list pages, the load tool.

### Self-verification
- Input items covered: 114 / 114 ACs (`02-design.md` section 12); D-1 to D-11 (0.2); C-1 to C-10 (0.1, 5, 7, section 9 "Order and traps"); the eight entry conditions of the plan row (slice 0; 7.1, 7.2; 5.2; T-4; 7.3, 7.5; out of scope kept; 5.5).
- Partial or not done:
  - **Not tried:** REPEATABLE READ together with the society binding (R-2); every figure of memory, size and time of a file (5.5, estimates); the glyph of the minus sign in the PDF font (RF-4); the offline test step of CI (R-4).
  - **Not possible now:** the 15-minute run of AC-11.10 (needs mains power and about 4 GB of free memory); anything on a real phone (DC-16).
  - AC-2.6 is the security tester's.
  - `FEATURE_REGISTRY.md` is not changed: nothing exists yet; the developer adds each piece when it is built.

### Instructions for developer
1. **Read:** `CLAUDE.md` → plan row F-012 and B-078 to B-080 → `01-requirements.md` (US-1, US-2, section 4.1) → `02-design.md` section 0, then the slice you build in section 9, then "Order and traps" → ADR-018 → the remark of 2026-12-26 in ADR-010.
2. **Do, in this order (one run per slice is the safe size):**
   - **Slice 0 first, and nothing else in that run:** T-1 (B-078: CI limit 30 minutes, a download step tried 3 times, the test step offline), T-2 (B-079: the key list built once, the 5 seconds stay), T-3 (B-080: `JvmTimeZone` extension, profile `zone-ist`, suite `ZoneOrderCheck`), T-4 (Apache POI 6.0.1: existing tests unchanged, the read-back test, results into ADR-010). Own commits, push, CI green, the records in `03-dev-notes.md`. **No F-012 code before that** (AC-1.10).
   - Slice 1 (T-5 to T-11): the figures on the server. Slice 2 (T-12 to T-15): web. Slice 3 (T-16 to T-21): Excel, PDF, the gate; **T-18 starts with the test for R-2**. Slice 4 (T-22 to T-24): list exports, can be cut by Q11. Slice 5 (T-25): phone. Slice 6 (T-26 to T-28): the load run, the browser flow, the screenshots, the registry.
3. **Reuse:** `BillQueryService`, `PaymentQueryService`, `DuesListService` (extend with `totals`/`summary`, and make `list` call them); `ExpenseFigures`, `ComplaintFigures`, `ComplaintQueryService.figures()`; `SpreadsheetWriter`, `PdfDocument`, `InrFormat`, `FileResponses`, `AuditLog`, `AdvisoryLock`, `HspRepositoryImpl`; `AbstractPermissionMatrixIT`, `OwnerJdbc`, `TimeTravelSupport`, `PdfText`, `PdfSafety`; `ListPage`, `DataTable`, `DateFilter`, `useListState`, `RequirePermission`, `saveDownload`, `useExportFlats` as the model, `COMPLAINT_FIGURE_FILTERS`; mobile `ListScreen`, `ChoiceField`; `tools/load-test`.
4. **Watch out for:**
   - `list(...)` must call `totals(...)`. An old sum left in `list` beside a new one is the second sum that entry condition 4 forbids; no test can see it.
   - One permission per annotation. A second permission is asked in the service **before** the figure service is called, and only to leave a figure out (`null`).
   - `BillingFigures.billed` filters by bill date and status Issued, never by `month` (the billing month drops one-time bills).
   - An export never runs inside a caller's transaction, reads rows only through `inChunks`, writes amounts with `Cells.money`, never writes a formula, and writes no free text into the audit row or the log.
   - `DuesExportRow` has no mobile number and no e-mail; the complaint DTOs have no name, flat or text.
   - The texts of the files are English constants on the server; new screen texts need Hindi and Marathi in the same commit.
   - The estimates of 5.5 are not measurements. Measure each file, write the figures down, and if one is above 64 MB of heap follow the ladder of 5.5. **No mark of the load tool and not the memory figure is changed to pass.**
   - T-26 needs mains power and about 4 GB of free memory. If it cannot run: DONE WITH ISSUES and AC-11.10 not met; never "passed" without the record.
   - This computer: Node 24 for the commit hook; the containers `hsp-postgres-1`, `hsp-s3-1`, `hsp-mailpit-1` and the ports 8080, 3000, 5432, 9000, 1025, 8025 belong to the product owner.

### Open questions / blockers
- **No blocker.**
- For the product owner: **Q22** (2 files at once on a server, then "try again in a minute") and **Q23** ("Financial year" filter on the expenses list) are new, default applied, product owner to review, **not approved**. Q1 to Q21 as before; Q11 decides whether slice 4 is built.
- For the Manager: add DC-16 to B-007; add the dashboard and report addresses (E1 to E4, E6) to B-004; F-012 changes screens of earlier features (S-24 of F-004, S-27 and S-30 of F-005, S-45 of F-007); RF-7: the existing `FilePurgeJob` gets one more call, although the requirements say "no job".
- For the developer to decide and record: whether the CI job is split (rule in T-1); whether `NotificationStore` is changed (AC-1.9).

Plan check: F-012 in scope ✅, deps F-005, F-007, F-009 Done ✅, branch `feature/F-012-admin-dashboard-reports` ✅, status → Design done

## ▶ START NEXT AGENT
| | |
|---|---|
| **Next agent** | `developer` |
| **Feature** | F-012 Admin dashboard & reports, folder `docs/features/F-012-admin-dashboard-reports/` |
| **Branch** | `feature/F-012-admin-dashboard-reports` (base `housing_society_1`) |
| **Ready to start?** | ✅ Yes: `02-design.md` exists (28 tasks in 7 slices, 114 of 114 ACs mapped), plan status "Design done", ADR-018 written, committed and pushed. The first run is slice 0 only (T-1 to T-4) |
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

---
## 2026-12-26 13:18 — developer → developer (slice 1)
**Feature:** F-012 Admin dashboard & reports  **Stage result:** DONE for slice 0 (T-1 to T-4); the developer stage goes on with slice 1
**Plan status set to:** In development
**Branch:** `feature/F-012-admin-dashboard-reports`  **Last commit:** code `711e04e`; this note is in the documents commit after it  **Pushed:** yes

### What I did
- **T-1 (B-078):** CI limit 30 minutes; downloads in a step of their own (3 tries); the test steps run offline and once; the backend job is split into `backend` and `backend-integration`, because the median of the last 10 green runs was 15.6 minutes (rule of T-1). Same 1,376 + 1,864 tests before and after the split.
- **T-2 (B-079):** the key list is built once: 3 s became 12 ms, same 2,003 keys, limit of 5 s unchanged.
- **T-3 (B-080):** `JvmTimeZone` gives the zone and every connection back; `ZoneOrderCheck` was red (12) and is green (36). `NotificationStore` sends the times of its bulk inserts with their zone (AC-1.9); the only product code of this slice.
- **T-4:** Apache POI 6.0.1: every guard holds, nothing differs from 5.5.1, results in ADR-010.
- **CI of the last code commit:** 51915860952 on `711e04e`, green in all four jobs (1,378 unit, 1,869 integration, 118 browser tests, 1 skipped as before). `backend` 178 s, `backend-integration` 945 s.
- No F-012 code, no migration, no new business question.

### Self-verification
- 16 of 18 criteria of US-1 and US-2 met (`03-dev-notes.md` section 10). ⚠️ AC-1.4: a key missing in Hindi or Marathi is found by `translations.test.ts`, not by `keys.test.ts`; it was so before. AC-2.6 is the security tester's.
- Not run: a full local backend run (CI is the full run). One red CI run on the way, 51914468282: Maven Central answered 429 three times, no test ran in that job.

### Instructions for developer (slice 1)
1. **Read:** `CLAUDE.md` → `01-requirements.md` section 4.1, 4a and US-3 to US-7 → `02-design.md` sections 0, 3, 5.1 to 5.4, 5.7, 7.1, 7.2, section 9 "Slice 1" and "Order and traps" → ADR-018 → `03-dev-notes.md`.
2. **Do:** T-5 to T-11, one commit or more per task. The permission tests and `OneSourceIT` come before the code they test.
3. **Reuse:** as in the architect's note above. For a test in another time zone: `JvmTimeZone` (T-8 asks for a JVM in UTC), never `TimeZone.setDefault`.
4. **Watch out for:**
   - `list(...)` calls `totals(...)`; no second sum stays behind.
   - The first permission decides, a second one only leaves a figure out; ask it before the figure service is called.
   - A new dependency or plugin that is only needed while tests run must be fetched by `.github/scripts/maven-download.sh`, or the offline test step stops. A changed `pom.xml` starts CI from an empty Maven cache; if Maven Central answers 429 to all three tries, run the job again later: no test ran.
   - New screens and texts come in slice 2; the server texts of T-9 need en, hi and mr in the same commit.

### Open questions / blockers
- None blocks slice 1.
- **For the Manager:** B-078 to B-080 can be closed. Proposed backlog item: CI starts from the old Maven cache when `pom.xml` changes (`restore-keys`), and `e2e` gets the same download step.
- **For the repository owner:** `housing_society_1` has no branch protection; the README names the four jobs a merge needs (`backend`, `backend-integration`, `frontend`, `e2e`).
- **For the product owner:** Q1 to Q23 have the default applied, product owner to review, none approved.

Plan check: F-012 in scope ✅, deps F-005, F-007, F-009 Done ✅, branch `feature/F-012-admin-dashboard-reports` ✅, status → In development

## ▶ START NEXT AGENT
| | |
|---|---|
| **Next agent** | `developer` (slice 1) |
| **Feature** | F-012 Admin dashboard & reports, folder `docs/features/F-012-admin-dashboard-reports/` |
| **Branch** | `feature/F-012-admin-dashboard-reports` (base `housing_society_1`) |
| **Ready to start?** | ✅ Yes: slice 0 is built and its CI run 51915860952 is green, so F-012 code may start (AC-1.10); no spreadsheet guard failed (AC-2.7) |
| **Command** | `/next-step F-012` |
| **Waiting on you** | Nothing blocks. Q1 to Q23 have the default applied, product owner to review, none approved |

**Copy-paste prompt:**
> Use the **developer** agent for **F-012 Admin dashboard & reports** (`docs/features/F-012-admin-dashboard-reports/`).
> 1. Read first: `CLAUDE.md` → `docs/PROJECT_PLAN.md` (row F-012) → `01-requirements.md` (sections 4.1 and 4a, US-3 to US-7) → `02-design.md` (sections 0, 3, 5.1 to 5.4, 5.7, 7.1, 7.2, section 9 "Slice 1" and "Order and traps", section 10) → `docs/decisions/ADR-018-reports-and-exports.md` → `docs/FEATURE_REGISTRY.md` → `03-dev-notes.md` → the latest note in `HANDOFF.md` (developer → developer, slice 1).
> 2. Work on branch `feature/F-012-admin-dashboard-reports` (`git switch feature/F-012-admin-dashboard-reports`). Never commit to `housing_society_1`.
> 3. Check before starting: `03-dev-notes.md` shows T-1 to T-4 done, CI run 51915860952 is green, the plan status of F-012 is "In development", the working tree is clean. If any is false, stop and report BLOCKED.
> 4. Your task in this run: **slice 1 only**, T-5 to T-11 (the figures on the server) → code and tests, one commit or more per task, pushed, CI green, a part "Slice 1" in `03-dev-notes.md`.
> 5. Focus on: the criteria of T-5 to T-11 in the design. Reuse: `BillQueryService`, `PaymentQueryService`, `DuesListService`, `ExpenseFigures`, `ComplaintFigures`, `AbstractPermissionMatrixIT`, `OwnerJdbc`, `TimeTravelSupport`, `JvmTimeZone`. Watch out: `list` calls `totals`, never a second sum; one permission per address, the second one only leaves a figure out and is asked before the figure service; the Treasurer sees no complaints, a Committee member no money, residents nothing; Billed goes by bill date, never by `month`; periods in Asia/Kolkata on a server in UTC; no export and no screen in this slice.
> 6. Business defaults Q1 to Q23 are applied, not approved. A new question gets a default and the mark "Default applied, product owner to review".
> 7. Finish with `plan-check`, `handoff` and your own ▶ START NEXT AGENT block (next: `developer` for slice 2).

---
## 2026-12-26 14:58 — developer → developer (slice 2)
**Feature:** F-012 Admin dashboard & reports  **Stage result:** DONE for slice 1 (T-5 to T-11); the developer stage goes on with slice 2
**Plan status set to:** In development
**Branch:** `feature/F-012-admin-dashboard-reports`  **Last commit:** code `cf8542a`; this note is in the documents commit after it  **Pushed:** yes

### What I did
- **T-5 to T-8:** one filter object and one sum per list; the list and the dashboard call the same method. New filters: bills by bill date, expenses by financial year. Complaints raised, closed and rated in a period. V27 is one index.
- **T-9, T-10:** module `com.hsp.report` with E1 to E4 and E6. Two build rules: it uses no repository and no entity, and no feature uses it.
- **T-11:** permission matrix, `OneSourceIT` (every figure against its list, again after a reversal and two cancellations), worked examples, two societies, speed. Ten errors built in on purpose were all noticed.
- **Speed:** the year report took 3.2 s in its first version (limit 3 s); it takes 1.0 s here and 0.6 s on CI.
- **Outside the task list:** CI 51917663102 was red in a web test. Real fault: the search field lost a key typed while the list took over the text. Repaired for web and phone with `useSearchText`; the test is unchanged.
- **CI:** 51924711595 on `7d5b0c7` red with one test (the list of migrations did not know V27); 51926768434 on `cf8542a` green in all four jobs (1,404 unit, 1,898 integration with 1 skipped as before, 118 browser tests).

### Self-verification
- All ACs of T-5 to T-11 have their server part with evidence (`03-dev-notes.md` S1.9). ⚠️ AC-3.5 (menus), AC-4.8 and AC-5.3 (lines of text on the screen) need slice 2.
- Not run: a full local backend run (CI is the full run). The report tests were written after the code, not before it.

### Instructions for developer (slice 2)
1. **Read:** `02-design.md` 6.1 with its five traps, 6.2, "Slice 2"; `03-dev-notes.md` part "Slice 1".
2. **Do:** T-12 to T-15, one commit or more per task.
3. **Reuse:** the types `DashboardCollections`, `DashboardIncomeExpenses`, `DashboardComplaints`, `CollectionsReport`, `ComplaintStatistics`, `ReportPeriod` from the contract.
4. **Watch out for:**
   - `billed`, `spent`, `received`, `spentByCategory` can be null or absent: "you may not see this". Leave the line out.
   - `DASHBOARD_LINKS` must use the filters of `OneSourceIT`; for Billed `status=ISSUED`, `billDateFrom`, `billDateTo`, never `month`.
   - The texts `validation.financialYearRange` and `validation.onePeriod` exist already in three languages.
   - The next migration of the design (V28) also goes into `HealthAndFlywayIT`, and its table into the list below it and into `RlsInventoryIT`.

### Open questions / blockers
- None blocks slice 2. No new business question.
- **For the coordinator or the product owner:** the project folder holds an untracked folder `Claude outputs/` with `F-012.1-requirements.md`, made on 2026-12-26 at 14:04, not by this work. It is left as it is and not committed. It makes a local `pnpm format:check` red; CI does not see it.
- **For the product owner:** Q1 to Q23 have the default applied, product owner to review, none approved.

Plan check: F-012 in scope ✅, deps F-005, F-007, F-009 Done ✅, branch `feature/F-012-admin-dashboard-reports` ✅, status → In development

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

---
## 2026-12-26 15:48 — developer → developer (slice 3)
**Feature:** F-012 Admin dashboard & reports  **Stage result:** DONE for slice 2 (T-12 to T-15); the developer stage goes on with slice 3
**Plan status set to:** In development
**Branch:** `feature/F-012-admin-dashboard-reports`  **Last commit:** code `806c049`; this note is in the documents commit after it  **Pushed:** yes

### What I did
- **T-12:** calls and hooks, menu entries for "one of several permissions", periods, one table of links (`DASHBOARD_LINKS`) and its other end (`linkFilters`), 64 texts in English, Hindi and Marathi.
- **T-13:** bills by bill date; the lists of bills, dues, payments, expenses and complaints open with the filters of a link; "Overdue dues (defaulters list)" with its line.
- **T-14, T-15:** dashboard S-59, reports S-60 and S-61. A part without its permission is not there and not asked for; an amount the server leaves out has no line; the screens add up nothing.
- **Found by opening the pages in a browser:** the five lists did not open at all, because Next.js refuses hooks on the server. Repaired (`bd4d33c`); no unit test had seen it.
- **CI:** 51931545096 on `806c049` green in all four jobs (1,404 unit, 1,897 of 1,898 integration with 1 skipped as before, 995 shared, 681 web, 397 mobile, 118 browser tests).

### Self-verification
- All ACs of T-12 to T-15 have evidence (`03-dev-notes.md` S2.7). ⚠️ AC-3.5 (phone, T-25), AC-3.9 (browser test over every link, T-27), AC-13.7 (pictures, T-27).
- Not run: Playwright tests of F-012 (T-27). The browser look used made-up answers, not a real server.

### Instructions for developer (slice 3)
1. **Read:** `02-design.md` 3.3, 4, 5.5, 5.6, 7, "Slice 3", "Order and traps"; `03-dev-notes.md` part "Slice 2".
2. **Do:** T-16 to T-21, one commit or more per task.
3. **Reuse:** the figures come from the services of `com.hsp.report` and from `DuesListService.all`, never from a new query.
4. **Watch out for:**
   - The export calls of the shared code and the texts `export.*`, `errors.EXPORT_*`, `validation.exportFormat` do not exist yet; they belong to this slice.
   - The heading and line of AC-6.4 on the dues list exist already (T-13); T-21 adds only the buttons.
   - A page that reads its address imports from `@hsp/shared/links`, never from `@hsp/shared/list`. Only `next build` or a browser shows the mistake.
   - For T-25: take `webOnly: true` away from "Dashboard" in `auth/menu.ts`.

### Open questions / blockers
- None blocks slice 3. No new business question.
- **For the product owner:** Q1 to Q23 have the default applied, product owner to review, none approved. The Hindi and Marathi texts are drafts (B-024).
- The untracked folder `Claude outputs/` was left as it is and is not committed.

Plan check: F-012 in scope ✅, deps F-005, F-007, F-009 Done ✅, branch `feature/F-012-admin-dashboard-reports` ✅, status → In development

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

## 2026-12-26 17:37 — developer → developer (slice 4)
**Feature:** F-012 Admin dashboard & reports  **Stage result:** DONE for slice 3 (T-16 to T-21); the developer stage goes on with slice 4
**Plan status set to:** In development
**Branch:** `feature/F-012-admin-dashboard-reports`  **Last commit:** code `933dade`; this note is in the documents commit after it  **Pushed:** yes

### What I did
- **T-16, T-17:** typed Excel cells (amounts without losing a paisa, days, counts); landscape PDF with header lines on every page. Receipt, bill and flat export are as before.
- **T-18:** `com.hsp.common.export`, the only way a file leaves HSP: one file per person at a time, two per server, 30 an hour, one snapshot, one audit row, nothing kept. V28 `export_attempt`.
- **T-19 to T-21:** Excel and PDF of the two reports and the dues list, with buttons on S-60, S-61 and S-27.
- **Found by the tests and repaired:** `inChunks` outside a repository call; a PDF of 2,000 rows took 20.8 s (limit 20 s), now 0.5 s. The limit was not changed.
- **CI:** 51943819818 on `933dade`, the last code commit: green in all four jobs; 51940700010 on `7c720db`, the last commit of product code: green in all four jobs.

### Self-verification
- Every AC of T-16 to T-21 has evidence (`03-dev-notes.md` S3.7). ⚠️ AC-11.9 (memory of the whole server) and ❌ AC-11.10 (15 minutes beside uploads) are open: T-26, not run.
- The three pages were opened in Chrome against a real server of my own, all buttons pressed, the 8 files opened and read. Not opened in Microsoft Excel (not on this computer).

### Instructions for developer (slice 4)
1. **Read:** `02-design.md` 3.1, 3.3, 5.5, 5.6, "Slice 4"; `03-dev-notes.md` part "Slice 3".
2. **Do:** T-22 to T-24, one commit or more per task.
3. **Reuse:** `DuesExportService` is the pattern; `ExportGate`, `ReportDocument`, `inChunks`, `ExportButtons`.
4. **Watch out for:**
   - Never call `ExportGate` inside a transaction; it refuses.
   - New: `ExportKind` values, `hsp.export.max-rows.payments` and `.expenses`, `EXPORT_PERIOD_REQUIRED`, texts in three languages, the contract, `ReportPermissionMatrixIT`.
   - A figure in `ReportDocument` that is known only after the rows were read (the total row) must be read after them: `theRowsAreReadWhileTheyAreWritten`.
   - Run wrong-code checks with an unchanged control first: my first two rounds "failed" only because Maven did not start.

### Open questions / blockers
- None blocks slice 4. No new business question.
- **For the product owner:** Q1 to Q23 have the default applied, product owner to review, none approved; look at Q11 before slice 4. The Hindi and Marathi texts are drafts (B-024).
- **For the tester and the Manager:** `PageLimitWalkIT` no longer walks over file addresses (`03-dev-notes.md` S3.4).
- The untracked folder `Claude outputs/` was left as it is and is not committed.

Plan check: F-012 in scope ✅, deps F-005, F-007, F-009 Done ✅, branch `feature/F-012-admin-dashboard-reports` ✅, status → In development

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

## 2026-12-26 18:48 — developer → developer (slice 5)
**Feature:** F-012 Admin dashboard & reports  **Stage result:** DONE for slice 4 (T-22 to T-24); the developer stage goes on with slice 5
**Plan status set to:** In development
**Branch:** `feature/F-012-admin-dashboard-reports`  **Last commit:** code `c535d30`; this note is in the documents commit after it  **Pushed:** yes

### What I did
- **T-22, T-23:** payments (both days, at most 366 apart, 50,000 rows) and expenses (a month or a financial year, 20,000 rows) as Excel only. Same filter and order as the lists; read in steps of 1,000; reversed payments and uncounted expenses are listed and not in the total.
- **T-24:** "Export" on S-30 and S-45; "Financial year" beside "Month" on S-45, one of the two at a time.
- **CI:** 51951485441 on `c535d30`: green in all four jobs.

### Self-verification
- AC-10.1 to 10.7 and US-11 have evidence for both files (`03-dev-notes.md` S4.7). ⚠️ AC-11.9 (memory of the whole server) and ❌ AC-11.10 stay open: T-26, not run.
- Both pages were used in Chrome against a server of my own; 5 files opened and added up again. Not opened in Microsoft Excel (not on this computer).

### Instructions for developer (slice 5)
1. **Read:** `02-design.md` section 6 (links, phone) and "Slice 5"; `03-dev-notes.md` parts "Slice 2" and "Slice 4".
2. **Do:** T-25, the dashboard on the phone.
3. **Reuse:** the calls and hooks of the web dashboard, `DASHBOARD_LINKS`, `pickFilters`, the list screens of the phone.
4. **Watch out for:** no export function in the phone app; "Reports" stays web only; a part without permission is not asked at all; DC-16 stays open.

### Open questions / blockers
- None blocks slice 5. No new business question.
- **For the product owner:** Q1 to Q23 have the default applied, product owner to review, none approved. Q11 is built on its default. The Hindi and Marathi texts are drafts (B-024).
- **For the Manager:** `NoticeTimingIT` was red once by chance in CI 51945493780 (one push of 6,001 timed out on a busy runner), green on the second try. Not changed here.
- The untracked folder `Claude outputs/` was left as it is and is not committed.

Plan check: F-012 in scope ✅, deps F-005, F-007, F-009 Done ✅, branch `feature/F-012-admin-dashboard-reports` ✅, status → In development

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

---
## 2026-12-26 19:29 — developer → developer (slice 6)
**Feature:** F-012 Admin dashboard & reports  **Stage result:** DONE for slice 5 (T-25); the developer stage goes on with slice 6
**Plan status set to:** In development
**Branch:** `feature/F-012-admin-dashboard-reports`  **Last commit:** code `eff985d`; this note is in the documents commit after it  **Pushed:** yes

### What I did
- **T-25:** "Dashboard" on the phone with the parts, requests and rules of the web, the month chooser, and links to the dues list and "All complaints" with their filters. No reports, no export; a test guards that.
- Texts around the figures and the dashboard test data moved to `packages/shared`, used by web and phone.
- **CI:** 51956174838 on `eff985d`: ✅ four jobs green on the first try: 1,451 unit, 1,933 of 1,934 integration with 1 skipped as before, 1,013 shared, 696 web, 434 mobile, 118 browser tests, 0 failed

### Self-verification
- AC-12.1 to 12.3 and AC-3.5 have evidence (`03-dev-notes.md` S5.7). ⚠️ AC-12.4: tests in three languages pass, a real phone was not tried, DC-16 is not passed.
- Nine wrong versions of the code each turned a test red.

### Instructions for developer (slice 6)
1. **Read:** `02-design.md` D-11, "Slice 6" and trap 13; the limitations of all slices in `03-dev-notes.md`.
2. **Do:** T-26 (load tool with exports, 15 minutes), T-27 (browser flow, screenshots), T-28 (registry, notes, CI times).
3. **Reuse:** `tools/load-test`, `win.py`, the Playwright helpers, `DASHBOARD_LINKS`.
4. **Watch out for:** the run needs mains power (was connected today) and about 4 GB of free memory (about 3 GB today). No mark and no memory figure is changed to pass.

### Open questions / blockers
- None blocks slice 6. No new business question.
- **For the product owner:** Q1 to Q23 have the default applied, product owner to review, none approved.
- **For the Manager, proposed backlog item:** `NoticeTimingIT` failed once in CI 51945493780 (one of 6,001 pushes timed out) and passed on the second try; not caused by F-012, not changed (`03-dev-notes.md` S5.6).
- **For the Manager:** the dues list on the phone keeps the title "Pending dues" with "Overdue only" (S5.6 no. 3).
- The untracked folder `Claude outputs/` was left as it is and is not committed.

Plan check: F-012 in scope ✅, deps F-005, F-007, F-009 Done ✅, branch `feature/F-012-admin-dashboard-reports` ✅, status → In development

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
## 2026-12-26 20:20 — developer → tester
**Feature:** F-012 Admin dashboard & reports  **Stage result:** DONE: slice 6, the last one; all 28 tasks are built
**Plan status set to:** Dev done
**Branch:** `feature/F-012-admin-dashboard-reports`  **Last commit:** code `61e557b`; this note is in the documents commit after it  **Pushed:** yes

### What I did
- **T-26:** the load tool asks for the largest file of every kind beside the uploads. One run of 15 minutes: P1, P2, P3 pass, highest 1,391.1 MB of 1,712 (mark 1,540.8 MB), 148 files, no 500. No mark changed.
- **T-27:** `reports.spec.ts` presses all 21 links of the dashboard and 11 of the statistics and finds the same number; a Treasurer's exported file is opened and added up; Committee member; Owner. `reports.screens.spec.ts`: 54 pictures.
- **T-28:** registry, table of all ACs, CI times (longest job 16.6 minutes), list of changed tests.
- One screen changed: the dues list names its amounts at 390 px.
- **CI:** 51961428767 on `61e557b`: green in all four jobs, 124 browser tests, 1,451 unit, 1,933 of 1,934 integration with 1 skipped as before.

### Self-verification
- 114 ACs (`03-dev-notes.md` S6.8): 111 met, 2 partly, 1 open.
- ⚠️ AC-1.4: a missing Hindi or Marathi key is found by `translations.test.ts`, not by `keys.test.ts`. ⚠️ AC-12.4: no real phone was used, DC-16 is not passed. ❌ AC-2.6 belongs to the security tester.

### Instructions for tester
1. **Read:** `01-requirements.md`, `02-design.md` section 10 ("For the tester and the security tester"), `03-dev-notes.md` S6.3, S6.7, S6.8.
2. **Do:** test all 114 ACs with cases of your own; write `04-test-report.md`.
3. **Reuse:** `report-world.ts` (people and figures), `xlsx.ts`, `ReportSupport`, `HarmlessCellsCheck`, `tools/load-test`.
4. **How to run:** `web/README.md` for the browser tests, "Run it" in each slice of the notes for the rest. Test people exist only while `reports.spec.ts` runs; the first admin is 9000000101.
5. **Least sure about:**
   - Large pictures beside large exports: 97 of 98 good pictures of 50 megapixels and 22 of 102 of 25 megapixels were refused with "cannot be read" in the load run (S6.3). The cause, the time limit of 6 seconds, is inferred, not seen in the log.
   - The files were never opened in Microsoft Excel.
   - `PageLimitWalkIT` no longer walks over file addresses (S3.4).
   - The dues list on the phone keeps the title "Pending dues" with "Overdue only" (S5.6 no. 3).

### Open questions / blockers
- None blocks testing. No new business question, no new default.
- **For the product owner:** Q1 to Q23 have the default applied, product owner to review, none approved. Hindi and Marathi texts are drafts (B-024).
- **For the Manager:** four backlog items proposed, all Low (S6.7).
- The untracked folder `Claude outputs/` was left as it is and is not committed.

Plan check: F-012 in scope ✅, deps F-005, F-007, F-009 Done ✅, branch `feature/F-012-admin-dashboard-reports` ✅, status → Dev done

## ▶ START NEXT AGENT
| | |
|---|---|
| **Next agent** | `tester` |
| **Feature** | F-012 Admin dashboard & reports, folder `docs/features/F-012-admin-dashboard-reports/` |
| **Branch** | `feature/F-012-admin-dashboard-reports` (base `housing_society_1`) |
| **Ready to start?** | ✅ Yes: status "Dev done", CI run 51961428767 on the last code commit `61e557b` is green |
| **Command** | `/next-step F-012` |
| **Waiting on you** | Nothing blocks. Q1 to Q23 have the default applied, product owner to review, none approved |

**Copy-paste prompt:**
> Use the **tester** agent for **F-012 Admin dashboard & reports** (`docs/features/F-012-admin-dashboard-reports/`).
> 1. Read first: `CLAUDE.md` → `docs/PROJECT_PLAN.md` (row F-012) → `01-requirements.md` → `02-design.md` (sections 3, 6, 7, 10) → `docs/decisions/ADR-018-reports-and-exports.md` → `03-dev-notes.md` (S6.8 = all 114 ACs, S6.3 = the load run, S6.7 = limitations, "Deviations" of each slice) → the latest note in `HANDOFF.md` (developer → tester).
> 2. Work on branch `feature/F-012-admin-dashboard-reports` (`git switch feature/F-012-admin-dashboard-reports`). Never commit to `housing_society_1`.
> 3. Check before starting: the plan status of F-012 is "Dev done", CI run 51961428767 is green, `03-dev-notes.md` has the part "Slice 6", no uncommitted change in tracked files (the untracked folder `Claude outputs/` belongs to another feature: leave it, never commit it). If any is false, stop and report BLOCKED.
> 4. Your task: test all 114 ACs with cases of your own → deliver `04-test-report.md`, committed and pushed on the feature branch.
> 5. Focus on: who sees what (AC-3.2 to 3.6, 11.5, 13.1 to 13.3), one figure one source (AC-3.9, 13.5), the files (US-8 to US-11), months and days at the turn of a month and a year in India (AC-3.8, 7.7), the phone by tests only (US-12). Reuse: `report-world.ts`, `xlsx.ts`, `ReportSupport`, `HarmlessCellsCheck`, `tools/load-test`. Watch out: AC-2.6 is the security tester's; DC-16 (a real phone) is open and never reported as passed; no mark of the load tool is changed; do not touch the user's containers and ports.
> 6. Business defaults Q1 to Q23 are applied, not approved. A new question gets the recommended default and the mark "Default applied, product owner to review".
> 7. Finish with `plan-check`, `handoff` and your own ▶ START NEXT AGENT block (next: `security-tester`, or `developer` when a Critical or Major defect is found).

---
## 2026-12-26 21:45 — tester → security-tester
**Feature:** F-012 Admin dashboard & reports  **Stage result:** PASS WITH MINOR ISSUES (`04-test-report.md`)
**Plan status set to:** Testing done
**Branch:** `feature/F-012-admin-dashboard-reports`  **Last commit:** tests `9228592`; this note is in the documents commit after it  **Pushed:** yes

### What I did
- Judged all 114 ACs: 110 pass, 3 partly (AC-1.4, 11.1, 11.10), 0 fail, 1 not run (AC-2.6, yours).
- Added `ReportTesterIT` (12 tests): figures against own sums of the tables, limits, roles, turn of the year.
- Tried a live server with 50,000 payments, 20,000 expenses and 10,000 flats, and ran the browser flow on own servers. All of these are stopped and removed.

### Defects (all Minor, none blocks)
- **BUG-1** (F-012, F-003): `_x003D_1+1` in a typed text is read as `=1+1` from the Excel file, without the quote prefix.
- **BUG-2** (F-010, older): a push or e-mail is sometimes given up at once and never sent again. This is why `NoticeTimingIT` failed twice in CI; it is not chance.
- **BUG-3** (F-008/F-009, older): a very large good picture is refused as "cannot be read" after 6 seconds.

### Self-verification
- CI 51966547012 on `9228592`: first try red in one test (`NoticeTimingIT`, BUG-2), the other three jobs green. Second try: 1,945 of 1,946 (1 skipped), failed: 0.
- Not run: AC-2.6, the 15-minute load run again (AC-11.10), a real phone (DC-16, not passed), Microsoft Excel.

### Instructions for security-tester
1. **Read:** `04-test-report.md` sections 2 and 5, ADR-010, ADR-018.
2. **Do:** AC-2.6 with your own files; judge BUG-1; try the access rules of every address and file; write `05-security-report.md`.
3. **Reuse:** `ReportSupport`, `HarmlessCellsCheck`, `PoisonedDocument`, `tools/load-test/seed.sql` for many rows.
4. **Watch out:** a red `NoticeTimingIT` in CI is BUG-2, not your change.

### Open questions / blockers
- None blocks. No new business question, no new default.
- **For the Manager, proposed backlog items:** BUG-1; BUG-2 (before F-025, which sends login codes by e-mail); BUG-3 (own text "please try again"); the time limit of a proxy above 120 s (add to B-004); the line of AC-6.4 on the phone's dues list (Low); decide whether AC-1.4 is accepted as it is.

Plan check: F-012 in scope ✅, deps F-005, F-007, F-009 Done ✅, branch `feature/F-012-admin-dashboard-reports` ✅, status → Testing done

## ▶ START NEXT AGENT
| | |
|---|---|
| **Next agent** | `security-tester` |
| **Feature** | F-012 Admin dashboard & reports, folder `docs/features/F-012-admin-dashboard-reports/` |
| **Branch** | `feature/F-012-admin-dashboard-reports` (base `housing_society_1`) |
| **Ready to start?** | ✅ Yes: verdict PASS WITH MINOR ISSUES, status "Testing done", no Critical or Major defect |
| **Command** | `/next-step F-012` |
| **Waiting on you** | Nothing blocks. Q1 to Q23 have the default applied, product owner to review, none approved |

**Copy-paste prompt:**
> Use the **security-tester** agent for **F-012 Admin dashboard & reports** (`docs/features/F-012-admin-dashboard-reports/`).
> 1. Read first: `CLAUDE.md` → `docs/PROJECT_PLAN.md` (row F-012) → `01-requirements.md` (section 4a, US-2, US-11, US-13) → `02-design.md` (sections 3, 7, 10) → `docs/decisions/ADR-010`, `ADR-018` → `04-test-report.md` (section 2, 5) → the latest note in `HANDOFF.md` (tester → security-tester).
> 2. Work on branch `feature/F-012-admin-dashboard-reports` (`git switch feature/F-012-admin-dashboard-reports`). Never commit to `housing_society_1`.
> 3. Check before starting: the plan status of F-012 is "Testing done", `04-test-report.md` exists, no uncommitted change in tracked files (the untracked folder `Claude outputs/` belongs to another feature: leave it, never commit it). If any is false, stop and report BLOCKED.
> 4. Your task: the security test of F-012, with AC-2.6 (repeat AC-2.1 and AC-2.2 with your own files) → deliver `05-security-report.md`, committed and pushed on the feature branch.
> 5. Focus on: AC-2.6; BUG-1 (`_x003D_...` in Excel files: judge the risk, also for the flat export of F-003); who sees what on every address and file (AC-3.2 to 3.6, 11.5, 13.1 to 13.3); limits of exports (AC-11.7 to 11.9); audit rows and log without names (AC-11.3, 11.11). Reuse: `ReportSupport`, `ReportTesterIT`, `HarmlessCellsCheck`, `PoisonedDocument`. Watch out: `NoticeTimingIT` can turn CI red by BUG-2 (F-010); DC-16 is never reported as passed; do not touch the user's containers and ports.
> 6. Business defaults Q1 to Q23 are applied, not approved. A new question gets the recommended default and the mark "Default applied, product owner to review".
> 7. Finish with `plan-check`, `handoff` and your own ▶ START NEXT AGENT block (next: `manager`, or `developer` when a Critical or High finding exists).

---
## 2026-12-26 22:20 — security-tester → manager
**Feature:** F-012 Admin dashboard & reports  **Stage result:** PASS WITH RISKS (`05-security-report.md`)
**Plan status set to:** Security done
**Branch:** `feature/F-012-admin-dashboard-reports`  **Last commit:** tests `544d180`; this note is in the documents commit after it  **Pushed:** yes

### What I did
- Repeated AC-2.1 and AC-2.2 with files built by hand against Apache POI 6.0.1: every guard holds, **AC-2.6 met**.
- Tried six roles on every address and file, an ended session, the limits, the table `export_attempt`, and the traces a dues file leaves.
- Opened real export files in LibreOffice (open, save again, save as CSV, open the CSV) to judge BUG-1.
- Checked the CI changes of B-078: the dependency scan still finds a bad library and still turns red.
- Added 20 tests in 3 classes. No product code changed.

### Findings: 0 Critical, 0 High, 0 Medium, 5 Low, 3 Info
- **SEC-1** (= BUG-1): `_x003D_1+1` is read as `=1+1` from Excel files, also in the flat export. Only the committee can type it.
- **SEC-2:** a file over 120 s ends in a general 500 and is not counted.
- **SEC-3:** the two export places of a server are shared by all societies.
- **SEC-4:** GitHub does not require the CI jobs for a merge. For the repository owner.
- **SEC-5** (F-003, older): the flat export with full mobile numbers has no limit for each hour.

### Self-verification
- 114 ACs: 111 pass, 3 partly (AC-1.4, 11.1, 11.10), 0 fail, 0 not run.
- CI 51975905371 on `544d180`: green in all four jobs on the first attempt.
- Not run: Microsoft Excel, a real phone (DC-16, not passed), the 15-minute load run, two real servers.

### Instructions for manager
1. **Read:** `05-security-report.md` sections 2 and 6, `04-test-report.md` sections 2 and 5.
2. **Do:** decide on the 3 partly met ACs and the sign-off; give BUG-1 to BUG-3 and SEC-1 to SEC-5 a planned phase.
3. **Reuse:** the proposed items in section 6 of the report.
4. **Watch out:** `knownGap_sec1_` (two tests), `knownGap_sec2_`, `knownGap_sec3_` turn red when the gap is closed; the developer then turns them round. A red `NoticeTimingIT` is BUG-2.

### Open questions / blockers
- None blocks. No new business question, no new default.

Plan check: F-012 in scope ✅, deps F-005, F-007, F-009 Done ✅, branch `feature/F-012-admin-dashboard-reports` ✅, status → Security done

## ▶ START NEXT AGENT
| | |
|---|---|
| **Next agent** | `manager` |
| **Feature** | F-012 Admin dashboard & reports, folder `docs/features/F-012-admin-dashboard-reports/` |
| **Branch** | `feature/F-012-admin-dashboard-reports` (base `housing_society_1`) |
| **Ready to start?** | ✅ Yes: `05-security-report.md` done, verdict PASS WITH RISKS, 0 Critical or High, status "Security done" |
| **Command** | `/next-step F-012` |
| **Waiting on you** | Nothing blocks. Q1 to Q23 have the default applied, product owner to review, none approved. Your action as repository owner, when it suits you: make the four CI jobs required for a merge (SEC-4) |

**Copy-paste prompt:**
> Use the **manager** agent for **F-012 Admin dashboard & reports** (`docs/features/F-012-admin-dashboard-reports/`).
> 1. Read first: `CLAUDE.md` → `docs/PROJECT_PLAN.md` (row F-012, Phase 1 phase-end checks) → `01-requirements.md` → `03-dev-notes.md` → `04-test-report.md` (sections 1, 2, 5) → `05-security-report.md` → the latest note in `HANDOFF.md` (security-tester → manager).
> 2. Work on branch `feature/F-012-admin-dashboard-reports` (`git switch feature/F-012-admin-dashboard-reports`). Never commit to `housing_society_1`.
> 3. Check before starting: the plan status of F-012 is "Security done", `05-security-report.md` exists, no uncommitted change in tracked files (the untracked folder `Claude outputs/` belongs to another feature: leave it, never commit it). If any is false, stop and report BLOCKED.
> 4. Your task: review the feature and decide on the sign-off → deliver `06-manager-review.md`, committed and pushed on the feature branch; on sign-off prepare the pull request to `housing_society_1`.
> 5. Focus on: the 3 ACs that are partly met (AC-1.4, 11.1, 11.10); a planned phase for BUG-1 to BUG-3 and SEC-1 to SEC-5 (BUG-2 before F-025); the proposed items in section 6 of the security report. Watch out: DC-16 is open and never reported as passed; `NoticeTimingIT` can turn CI red by BUG-2; Q1 to Q23 are applied, not approved.
> 6. Finish with `plan-check`, `handoff` and your own ▶ START NEXT AGENT block.

---
## 2026-12-26 22:46 — manager → developer
**Feature:** F-012 Admin dashboard & reports  **Stage result:** SENT BACK (one item, BUG-4)
**Plan status set to:** Rework – developer
**Branch:** `feature/F-012-admin-dashboard-reports`  **Last commit:** `3ff9544`; this note is in the documents commit after it  **Pushed:** yes

### What I did
- Final review, round 1: `06-manager-review.md`. 111 of 114 ACs met, 3 partly (AC-1.4, 11.1, 11.9), 0 not met. No blocking defect or finding in the product.
- **Not signed off:** `ReportSpeedIT` is red when an import test ran before it. CI 51978072673 on `3ff9544` is red for this reason, and my own run was too. The exported files are whole.
- Planned every open item: B-081 to B-088, B-004, B-007. Closed B-078 to B-080.
- No pull request.

### Self-verification
- Traceability: 13 of 13 stories, 114 of 114 ACs (review, section 2).
- Not run by me: browser tests, a server, a load run, a real phone (DC-16, not passed).

### Instructions for developer
1. **Read:** `06-manager-review.md` sections 3 and 7.
2. **Do:** BUG-4 only, test code only, with the proof section 7 asks for.
3. **Reuse:** `HarmlessCellsCheck`; `JvmTimeZone` as the pattern for "change a setting of the process and give it back".
4. **Watch out:** the limits in `SpreadsheetReader` protect the import and stay; no fixed order of tests; a red `NoticeTimingIT` is B-081.

### Open questions / blockers
- None blocks. For the product owner (review, section 6): public repository, F-012.1, required CI jobs, defaults Q1 to Q23 (none approved).

Plan check: F-012 in scope ✅, deps F-005, F-007, F-009 Done ✅, branch `feature/F-012-admin-dashboard-reports` ✅, status → Rework – developer

## ▶ START NEXT AGENT
| | |
|---|---|
| **Next agent** | `developer` (rework, BUG-4 only) |
| **Feature** | F-012 Admin dashboard & reports, folder `docs/features/F-012-admin-dashboard-reports/` |
| **Branch** | `feature/F-012-admin-dashboard-reports` (base `housing_society_1`) |
| **Ready to start?** | ✅ Yes: `06-manager-review.md` section 7 describes the one item, status "Rework – developer" |
| **Command** | `/next-step F-012` |
| **Waiting on you** | Nothing blocks. When it suits you: section 6 of the review (public repository, F-012.1, required CI jobs, defaults Q1 to Q23, none approved) |

**Copy-paste prompt:**
> Use the **developer** agent for **F-012 Admin dashboard & reports** (`docs/features/F-012-admin-dashboard-reports/`).
> 1. Read first: `CLAUDE.md` → `06-manager-review.md` (sections 3 and 7) → `backend/src/test/java/com/hsp/common/spreadsheet/HarmlessCellsCheck.java`, `backend/src/test/java/com/hsp/report/ReportSpeedIT.java`, `backend/src/main/java/com/hsp/common/spreadsheet/SpreadsheetReader.java` → the latest note in `HANDOFF.md` (manager → developer).
> 2. Work on branch `feature/F-012-admin-dashboard-reports` (`git switch feature/F-012-admin-dashboard-reports`). Never commit to `housing_society_1`.
> 3. Check before starting: the plan status of F-012 is "Rework – developer", no uncommitted change in tracked files (the untracked folder `Claude outputs/` belongs to another matter: leave it, never commit it). If any is false, stop and report BLOCKED.
> 4. Your task: repair BUG-4 as section 7 of the review says (test code only) → a new part "Rework 1" in `03-dev-notes.md`, committed and pushed on the feature branch, CI green in all four jobs.
> 5. Focus on: BUG-4 only. Watch out: do not change the limits in `SpreadsheetReader`, do not fix an order of the test classes, do not skip or shrink the test; show it red before and green after with an import test first. If you find that product code must change, stop and report to the Manager. A red `NoticeTimingIT` is B-081: run the failed job again once and say so.
> 6. Finish with `plan-check`, `handoff` and your own ▶ START NEXT AGENT block (next: `manager`, final review round 2, who then opens the pull request; no tester or security round when only test code changed).

---
## 2026-12-26 23:42 — developer → manager
**Feature:** F-012 Admin dashboard & reports  **Stage result:** DONE (rework 1, BUG-4 only)
**Plan status set to:** Dev done (rework 1)
**Branch:** `feature/F-012-admin-dashboard-reports`  **Last commit:** `1097669` (code); this note is in the documents commit after it  **Pushed:** yes

### What I did
- `HarmlessCellsCheck` lifts the size limits of Apache POI only while it opens a file and gives them back. Test code only.
- New `HarmlessCellsCheckTest` (3 tests): red before the repair, green after it.
- `FlatImportIT`, then `ReportSpeedIT` in one process: red before, green after. `ReportSpeedIT` alone: green.
- Looked at every test that opens an Excel file: no other one needed a repair.
- Registry row and ADR-010 updated.

### Self-verification
- Fix list of the review, section 7: all points done (`03-dev-notes.md`, R1.4).
- CI: 51985817628 on `1097669`: green in all four jobs, first attempt (1,466 unit; 1,953 of 1,954 integration, 1 skipped as before). **In this run `ReportSpeedIT` was number 21 of 322 and the import and export classes came later (111 to 132), so this run does not show the case of BUG-4 with `ReportSpeedIT`.** That case is shown by `HarmlessCellsCheckTest`, green in the same CI run, and by the local run with `FlatImportIT` first.
- Not run by me: tests of web, phone and shared code on this computer, a load run, a real phone (DC-16, not passed).

### Instructions for manager
1. **Read:** `03-dev-notes.md`, part "Rework 1".
2. **Do:** check BUG-4 and the CI run of the last commit; then sign-off and pull request.
3. **Reuse:** the CI log for the order of the classes ("Running com.hsp...").
4. **Watch out:** the documents commit starts a CI run of its own; a red `NoticeTimingIT` is B-081.

### Open questions / blockers
- None. No new business question, no new default.

Plan check: F-012 in scope ✅, deps F-005, F-007, F-009 Done ✅, branch `feature/F-012-admin-dashboard-reports` ✅, status → Dev done (rework 1)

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

---
## 2026-12-27 00:10 — manager → product owner (F-012 signed off), then business-analyst (F-025)
**Feature:** F-012 Admin dashboard & reports  **Stage result:** SIGNED OFF, DONE
**Plan status set to:** Done
**Branch:** `feature/F-012-admin-dashboard-reports`  **Last commit:** this one (`F-012: manager — final review round 2`)  **Pushed:** yes

### What I did
- Round 2 of `06-manager-review.md`: BUG-4 is repaired, in test code only. Product code unchanged since the tester and the security tester checked it.
- Own runs in a copy: the new test is red with the old helper and green with the new one; `FlatImportIT`, then `ReportSpeedIT` in one process: green.
- Plan: F-012 Done, risk BUG-4 closed, phase-end check updated.

### Self-verification
| Input item | Status | Evidence |
|---|---|---|
| BUG-4, all points of the fix list | ✅ | review R2.2 |
| CI of the developer's last two commits | ✅ | 51985817628, 51987962991: four jobs green, first attempt |
| 114 criteria | ⚠️ 111 met, 3 partly | AC-1.4 accepted, AC-11.1 → B-082, AC-11.9 → B-083 |
| No open Critical/Major defect, no Critical/High finding | ✅ | review R2.1 |
| Real phone (DC-16) | ❌ not run | B-007, not passed |

### Instructions for the next agent
1. **Product owner:** review the pull request (`gh pr list --head feature/F-012-admin-dashboard-reports`) and merge it when all four CI jobs are green.
2. **Business analyst, after the merge:** F-025 with the entry conditions in the plan row.
3. **Watch out:** a red `NoticeTimingIT` is B-081; the four `knownGap_` tests turn red when their gap is closed and are then turned round.

### Open questions / blockers
- For the product owner: public repository, F-012.1, required CI jobs (B-088), defaults Q1 to Q23 (none approved). Only the merge blocks F-025.
- No server that other people can reach before the list in the Phase 1 phase-end checks is done.

Plan check: F-012 in scope ✅, deps F-005, F-007, F-009 Done ✅, branch `feature/F-012-admin-dashboard-reports` ✅, status → Done

## ▶ START NEXT AGENT
| | |
|---|---|
| **Next agent** | **You, the product owner** (review and merge the pull request of F-012), then `business-analyst` for F-025 |
| **Feature** | F-025 Login codes by e-mail, folder `docs/features/F-025-login-codes-by-email/` (the business analyst creates it) |
| **Branch** | `feature/F-025-login-codes-by-email` (base `housing_society_1`) |
| **Ready to start?** | ❌ No: waiting on you to merge the pull request `feature/F-012-admin-dashboard-reports` → `housing_society_1` |
| **Command** | After the merge: `/feature F-025` (→ business-analyst) |
| **Waiting on you** | 1. Merge the pull request when all four CI jobs are green (only this blocks F-025). 2. Is `Claude outputs/F-012.1-requirements.md` (bank statement upload) planned, and before or after F-025? Without an answer F-025 stays next. 3. Public or private repository, and required CI jobs (B-088). 4. Review the defaults Q1 to Q23 of F-012, first Q1 to Q5, Q11 and Q13; none is approved. Points 3 and 4 are needed before the Phase 1 sign-off |

**Copy-paste prompt (after the merge):**
> Use the **business-analyst** agent for **F-025 Login codes by e-mail** (Phase 1).
> 1. Read first: `CLAUDE.md` → `docs/PROJECT_PLAN.md` (row F-025 with its 12 entry conditions, the Phase 1 phase-end checks, backlog B-010, B-014, B-017, B-045, B-081, B-086) → `docs/FEATURE_REGISTRY.md` → `docs/decisions/` ADR-006 and ADR-016 → `docs/features/F-002-authentication-roles/01-requirements.md` → `docs/features/F-012-admin-dashboard-reports/01-requirements.md` (model for the form) → the latest note in `docs/features/F-012-admin-dashboard-reports/HANDOFF.md` (manager → product owner, 2026-12-27).
> 2. Run `git fetch origin`, then `git switch -c feature/F-025-login-codes-by-email origin/housing_society_1`. Never commit to `housing_society_1`.
> 3. Check before starting: the pull request of F-012 is merged, F-012 is Done and F-025 is Not started in the plan, no uncommitted change in tracked files (the untracked folder `Claude outputs/` belongs to another matter: leave it, never commit it). If any is false, stop and report BLOCKED.
> 4. Your task: write the requirements of F-025 → deliver `docs/features/F-025-login-codes-by-email/01-requirements.md`, committed and pushed on the feature branch.
> 5. Focus on: an answer to each entry condition of the plan row, first people without an address (2), a shared address (4), and who may set or change an address without a takeover (6). The first story is the carry-over in this order: B-081, B-086. B-045 is built before the first login code goes to a real mail host. Watch out: decided by the product owner on 2026-12-26 are only the four points at the top of the plan; every other open question gets a safe default, and no default is called approved. SMS is F-026, out of scope. The repository is public: no personal data in documents.
> 6. Finish with `plan-check`, `handoff` and your own ▶ START NEXT AGENT block (next: `architect`).
