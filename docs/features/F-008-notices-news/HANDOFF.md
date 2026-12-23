# Handoff log — F-008 Notices & news

---
## 2026-12-24 (time not recorded: the agent has no clock) — business-analyst → architect
**Feature:** F-008 Notices & news  **Stage result:** DONE
**Plan status set to:** Requirements done
**Branch:** `feature/F-008-notices-news`  **Last commit:** none by this stage (the agent has no shell; the coordinator commits `01-requirements.md`, this note and the plan change)  **Pushed:** no (the coordinator pushes)

### What I did
- Wrote `01-requirements.md`: 13 stories, 129 ACs, 22 business rules, permission table, data, screens S-50 to S-54, notifications, 22 edge cases, 9 non-functional needs, out of scope, 20 questions, reuse table, traceability, notes for the architect (7 constraints, 10 design questions, 13 traps).
- US-1 is the carry-over B-056 (7 ACs), B-051 (5 ACs), B-058 (5 ACs) and the gate AC-1.18: the security tester re-checks before any task that stores a notice file.
- Applied the default of all 20 questions, each with its reason and what another answer would change, status "Default applied (product owner to review)". None is blocking.
- Checked the code for the reuse notes: no notice code exists; the six B-051 requests confirmed; `RecipientRule`, `NotificationReadState`, `Categories`, `useFileUploads` read.
- Plan: F-008 row set to Requirements done; one risk added (PDFs without a virus scan reach residents; 20 defaults not reviewed).

### Self-verification
- Input items covered: 31 / 31 (table in `01-requirements.md` section 12). "Scheduled notices" is covered as not built (BR-6, Q8).
- Nothing partial. Not decided on purpose: B-060 and B-052 (product owner).
- Plan check: F-008 in scope, dependencies F-003 and F-010 Done, branch `feature/F-008-notices-news`, status → Requirements done.

### Instructions for architect
1. Read: `CLAUDE.md` → `01-requirements.md` (sections 4, 10 and 13 closely) → plan rows F-008, F-009, F-011 and backlog B-041, B-045, B-051, B-056, B-058 → ADR-017, ADR-016, ADR-012, ADR-007 → F-010 `02-design.md` section 2.3 → F-007 `02-design.md`, `05-security-report.md` (SEC-1) → F-006 `05-security-report.md` (SEC-1) → `docs/FEATURE_REGISTRY.md`.
2. Do: design US-1 to US-13 on the applied defaults, with an AC → task → test table for all 129 ACs. Make US-1 the first developer task and place the security re-check (AC-1.18) before any task that stores a notice file. Answer D-1 to D-10. Write the ADR-017 amendment (B-056 figures; residents now download PDFs).
3. Reuse: `FileStorageService`, `useFileUploads`, `AuthImage`, `NotificationService`, `ListPage`, `ListScreen`, `SearchText`, `RequestKeys`, `AuditLog`, `RlsInventoryIT`, `AbstractPermissionMatrixIT` (full table: requirements section 11).
4. Watch out for:
   - **Key business rules:** readers are Active persons with a current flat link or a committee role, checked at every request (BR-4); people who are not managers see live notices only (BR-5); only managers upload (BR-9); changes after publishing send no message and keep read receipts, with the "before the last update" mark (BR-12); read receipts with names for managers only (BR-15); quiet hours, switches and Urgent are F-010's (BR-16).
   - **Riskiest parts:** the one visibility rule used for every file (US-10); PDFs without a scan (Q7, D-4); read receipts as personal data (AC-11.6); the Urgent push past people's switches (AC-12.2, AC-4.6); US-1 changes shared code of F-007 and of four older requests.
   - **Findings against earlier documents:** no recipient rule "all residents" exists although F-010 section 1a promised it; `NotificationReadState` gives counts of Inbox items only; AC-12.8 probably needs a small extension of F-010; ADR-017's reason for not looking into PDFs no longer holds; a body limit alone does not close B-051 for `HeadFlatsUpdate` (5,000 flats).

### Open questions / blockers
- Q1 to Q20: defaults applied, to review → product owner. First Q7, Q13, Q12, Q3, Q11, Q2. None blocks.
- B-060, B-052: still open → product owner (not part of F-008).
- DC-13 to be added to B-007; a virus scan to be planned before the first real society → manager.

## ▶ START NEXT AGENT
| | |
|---|---|
| **Next agent** | `architect` |
| **Feature** | F-008 Notices & news, folder `docs/features/F-008-notices-news/` |
| **Branch** | `feature/F-008-notices-news` (base `housing_society_1`) |
| **Ready to start?** | ✅ Yes: `01-requirements.md` done (13 stories, 129 ACs), status Requirements done, no blocking question. The files are written but not committed: the coordinator commits and pushes them first |
| **Command** | `/next-step F-008` |
| **Waiting on you** | Nothing blocks. Q1 to Q20 have their defaults applied for your review (requirements section 10); look first at Q7 (PDFs without a virus scan), Q13 and Q12 (read receipts), Q3 (whole society only), Q11 (changes after publishing), Q2 (who publishes). B-060 and B-052 still wait for you; they are not part of F-008 |

**Copy-paste prompt:**
> Use the **architect** agent for **F-008 Notices & news** (`docs/features/F-008-notices-news/`).
> 1. Read first: `CLAUDE.md` → `docs/features/F-008-notices-news/01-requirements.md` (all; sections 4, 10 and 13 closely) → `docs/PROJECT_PLAN.md` (rows F-008, F-009, F-011; backlog B-041, B-045, B-051, B-056, B-058; Phase 1 phase-end checks) → `docs/decisions/ADR-017-file-storage.md`, `ADR-016`, `ADR-012`, `ADR-007` → F-010 `02-design.md` (section 2.3) and `01-requirements.md` (US-10, BR-10, BR-11, BR-13) → F-007 `02-design.md` (file storage), `05-security-report.md` (SEC-1) and F-006 `05-security-report.md` (SEC-1) → `docs/FEATURE_REGISTRY.md` → the latest note in `HANDOFF.md` (business-analyst → architect, 2026-12-24).
> 2. Work on branch `feature/F-008-notices-news` (`git switch feature/F-008-notices-news`). Never commit to `housing_society_1`.
> 3. Check before starting: `01-requirements.md` exists, is committed, and the plan status of F-008 is Requirements done. If any is false, stop and report BLOCKED.
> 4. Your task: design F-008 on the applied defaults Q1 to Q20 → deliver `02-design.md` and the ADR-017 amendment (B-056 figures; PDFs now downloaded by residents), committed and pushed on the feature branch.
> 5. Focus on: US-1 to US-13 (129 ACs) with an AC → task → test table; US-1 (B-056, B-051, B-058) as the first developer task, followed by the security re-check of AC-1.18 before any task that stores a notice file; design questions D-1 to D-10, constraints C-1 to C-7 and the thirteen traps of section 13. Reuse: `FileStorageService`, `useFileUploads`, `AuthImage`, `NotificationService` (`NOTICE_PUBLISHED`, `NOTICE_URGENT`), `ListPage`, `ListScreen`, `SearchText`, `RequestKeys`, `AuditLog`, `RlsInventoryIT`, `AbstractPermissionMatrixIT`. Watch out: one visibility rule for the feed, the details and every file (US-10); residents upload nothing; no recipient rule "all residents" exists and `NotificationReadState` gives counts only; the text is never treated as HTML; quiet hours, switches and Urgent stay as F-010 defines them; a body limit alone does not close B-051 for `HeadFlatsUpdate`; do not decide B-060 or B-052.
> 6. Finish with `plan-check`, `handoff` and your own ▶ START NEXT AGENT block.
