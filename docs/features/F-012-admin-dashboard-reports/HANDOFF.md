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
