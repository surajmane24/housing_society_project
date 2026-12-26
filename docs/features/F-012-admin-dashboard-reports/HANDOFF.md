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
