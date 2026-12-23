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

---
## 2026-12-24 04:20 — architect → developer
**Feature:** F-008 Notices & news  **Stage result:** DONE
**Plan status set to:** Design done
**Branch:** `feature/F-008-notices-news`  **Last commit:** `16322c4 F-008: design — 02-design.md, design-sql V23, ADR-017 and ADR-016 amended, architecture` (this note and the plan change follow in `F-008: design — plan status and handoff to developer`)  **Pushed:** yes

### What I did
- Wrote `02-design.md`: answers to D-1 to D-10, constraints C-1 to C-7, 13 refinements, 16 endpoints, the data model, the module `com.hsp.notice`, web and phone screens, security design with the re-check list G-1, **22 tasks in 5 slices (about 23 developer days)**, test hints with the table of AC-10.11, 11 risks, and the mapping of all **129 ACs** to task, endpoint or screen and test.
- Wrote `design-sql/V23__notices.sql` (`notice`, `notice_read`) and tried it on PostgreSQL 16.16 after V1 to V22: applies; 32 of 32 constraint cases as designed; the application role sees no row without a society and has no DELETE.
- Tried what the design rests on (design 0.3): the validator of the build with 40,000 `null` and 40,000 `{}` elements; the order "body read, then validation" in Spring Web MVC 7.1.1; the JDK JPEG reader (last pass only, `abort()` from a listener, not from another thread); the memory of the heaviest allowed picture in a container.
- Amended ADR-017 (A: budget of 75 million samples, 50 scans, last pass, 6 seconds, figures; B: PDFs reach residents, no content check, what a virus scan needs) and ADR-016 (gate for waiting Deliveries, `SOURCE_CLOSED`, `markRead`; no new rule kind). Updated `ARCHITECTURE.md` (module `notice`, rows "Text lengths", "Lists in requests", "Files", "Notifications").
- Plan: F-008 → Design done; two risks added.

### Self-verification
- Input items covered: 129 / 129 ACs (table in `02-design.md` section 12); D-1 to D-10 (0.1); C-1 to C-7 (0.2); the 13 traps (0.1, 5, 9.1).
- ⚠️ Not measured, only designed: AC-12.10 (6,000 Inbox items within 1 minute: `NoticeTimingIT` in T-13); AC-1.4 on the real server (T-2; the JDK alone was measured); the two crafted pictures of F-007/SEC-1 are not in the repository (T-1 builds them); nothing was tried on a phone.
- Deviations from the requirements, all in design 0.4: R-1 (the budget counts samples, so a 50-megapixel 4:2:0 photo stays accepted), R-2 (B-051 also covers `{}` and a seventh request), R-3 (opening a notice with GET writes the read receipt), R-4 (a storage failure shows at the upload, not at the save), R-5 (403 `NOTICES_NOT_LINKED` for a person who is no reader), R-6 (a push tap goes through the Inbox item).

### Instructions for developer (this run: slice 0 only)
1. Read: `CLAUDE.md` → `02-design.md` sections 0.1 (D-7, D-8), 0.3, 5.1, 5.2, 6.1, 9, 9.1, 9.2 → `01-requirements.md` US-1 → ADR-017 amendment part A → plan backlog B-051, B-056, B-058 → F-007 and F-006 `05-security-report.md` section 2.1.
2. Do, in this order, one commit per task:
   - **T-1** B-056 code: `ImageHeader`, budget, scan limit, last pass, time limit, the two crafted pictures in `TestPhotos`, the tests (AC-1.1, 1.2, 1.3, 1.5, 1.6).
   - **T-2** B-056 measurement in your own container and the same figures in the four places (AC-1.4, 1.7).
   - **T-3** B-051: `RequestListGuard`, `@NoNullElements`, the seven requests and the two expense requests, `RequestListRulesTest`, `HeavyListRequestIT`, `OneTimeSecurityTesterIT` turned round (AC-1.8 to 1.12).
   - **T-4** B-058: `useFileUploads.confirmSave`, `FileUploadList`, `ExpenseFormScreen`, the text in three languages, the E2E step turned round (AC-1.13 to 1.17; the notice half of AC-1.16 comes in T-20).
   - Then stop and hand over to the **security-tester** for the re-check G-1 (design 7.5). Slices 1 to 3 may be built while G-1 runs; **slice 4 (files of notices) only after G-1 says PASS**.
3. Reuse: `ImageCleaner`, `JpegSegments`, `TestPhotos`, `FileStorageServiceIT`; `GlobalExceptionHandler` and `FieldViolation` for the answer of the guard; `useFileUploads`, `FileUploadList`, `ExpenseFormScreen`, `web/e2e/expenses-tester.spec.ts`.
4. Watch out for (full list: design 9.1):
   - 40,000 `{}` are as slow as 40,000 `null`; a group sequence does not help; the size check runs before validation.
   - `HeadFlatsUpdate` and `OpeningBalancesUpdate` lose `@Valid` on their elements; the guard reports at most 20 bad elements with the usual paths. Check the two web forms.
   - `OneTimeChargeRules.hash()` reads the ids before the rules: it must accept an empty id.
   - `ImageReader.abort()` only from the progress listener; check the flag after `read`.
   - The four documents carry the **measured** figures; if two pictures need more than 300 MB beside the heap, the default of `max-concurrent` becomes 1.
   - Own containers and ports for every measurement; never the product owner's servers, `backend/target` or `web/.next`.
   - No notice code in this run.

### Open questions / blockers
- Q21 to Q25 (design 0.5) and Q1 to Q20 (requirements 10): defaults applied, to review → product owner. None blocks.
- A virus scan before the first real society (ADR-017 amendment B) → manager, to plan. DC-13 to B-007 → manager.
- B-060, B-052: still open → product owner (not part of F-008).

## ▶ START NEXT AGENT
| | |
|---|---|
| **Next agent** | `developer` |
| **Feature** | F-008 Notices & news, folder `docs/features/F-008-notices-news/` |
| **Branch** | `feature/F-008-notices-news` (base `housing_society_1`) |
| **Ready to start?** | ✅ Yes: `02-design.md` done (22 tasks in 5 slices, 129 ACs mapped), `design-sql/V23__notices.sql` tried, ADR-017 and ADR-016 amended, status Design done, committed and pushed. This run is **slice 0 only** (T-1 to T-4) |
| **Command** | `/next-step F-008` |
| **Waiting on you** | Nothing blocks. Q1 to Q20 (requirements section 10) and Q21 to Q25 (design 0.5) have their defaults applied for your review. B-060 and B-052 still wait for you; they are not part of F-008 |

**Copy-paste prompt:**
> Use the **developer** agent for **F-008 Notices & news** (`docs/features/F-008-notices-news/`), **slice 0 only: T-1, T-2, T-3, T-4**.
> 1. Read first: `CLAUDE.md` → `docs/features/F-008-notices-news/02-design.md` (sections 0.1 D-7 and D-8, 0.3, 5.1, 5.2, 6.1, 9, 9.1, 9.2; the rest for context) → `01-requirements.md` (US-1, section 13 traps 5, 6, 13) → `docs/decisions/ADR-017-file-storage.md` (amendment of 2026-12-24, part A) → `docs/PROJECT_PLAN.md` (backlog B-051, B-056, B-058) → F-007 `05-security-report.md` (section 2.1) and F-006 `05-security-report.md` (section 2.1) → `docs/FEATURE_REGISTRY.md` → the latest note in `HANDOFF.md` (architect → developer, 2026-12-24).
> 2. Work on branch `feature/F-008-notices-news` (`git switch feature/F-008-notices-news`). Never commit to `housing_society_1`.
> 3. Check before starting: `02-design.md` exists, is committed, and the plan status of F-008 is Design done. If any is false, stop and report BLOCKED.
> 4. Your task: build slice 0 (US-1: B-056 in T-1 and T-2, B-051 in T-3, B-058 in T-4) → deliver the code with its tests, `03-dev-notes.md` (AC-1.1 to AC-1.17 with evidence, the measured memory figures, the request classes checked, the old tests turned round), one commit per task, pushed on the feature branch.
> 5. Focus on: AC-1.1 to AC-1.17. Reuse: `ImageCleaner`, `JpegSegments`, `TestPhotos`, `FileStorageServiceIT`, `RequestBodyLimitFilter` (as a model for the problem answer), `GlobalExceptionHandler` field errors, `useFileUploads`, `FileUploadList`, `ExpenseFormScreen`. Watch out: a list of 40,000 `{}` is as slow as 40,000 `null`, so the size check must run before Bean Validation (`RequestListGuard`), and `HeadFlatsUpdate` with 5,000 valid flats must still pass; `ImageReader.abort()` works only from the listener on the decoding thread, and an aborted read returns a half picture without an exception; count the scans from the first real start of scan; write the measured memory into ADR-017, README, `application.yml` and `ImageCleaner` with the same figures; for the measurement use your own containers and ports, never the product owner's (8080, 3000, 5432, 9000, 1025, 8025; `hsp-postgres-1`, `hsp-s3-1`, `hsp-mailpit-1`), and never `backend/target` or `web/.next`. **Do not start any notice code and no notice file code in this run.**
> 6. Finish with `plan-check` (status stays "Design done" with the note "slice 0 built, waiting for the security re-check G-1"), `handoff` (developer → security-tester for the re-check G-1 of design 7.5, AC-1.18) and your own ▶ START NEXT AGENT block.
