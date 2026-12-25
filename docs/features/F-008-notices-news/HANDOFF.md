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

---
## 2026-12-24 05:57 — developer → security-tester
**Feature:** F-008 Notices & news  **Stage result:** DONE (slice 0 only)
**Plan status set to:** Design done, with the note "slice 0 built, waiting for the security re-check G-1"
**Branch:** `feature/F-008-notices-news`  **Last commit:** last code commit `0487c91`, then this documents commit  **Pushed:** yes

### What I did
- T-1 (B-056): `ImageHeader` reads samples and scans before a decoder is called: at most 75 million samples, 50 scans, 6 seconds.
- T-2 (B-056): measured on the real server. Heaviest picture 142 MB, two 284 to 290 MB outside the heap; default stays 2. A server needs **heap + 900 MB**: with heap + 300 MB it was stopped. ADR-017, README, `application.yml` and `ImageCleaner` say the same.
- T-3 (B-051): `RequestListGuard` before validation, `@NoNullElements`, a build rule over 62 request classes. 40,000 empty elements: 400 in 13 to 74 ms (before 109 s).
- T-4 (B-058): "Save" saves nothing while a file in the list was not uploaded; the rule is in the shared upload piece.
- Tests: 2,307 backend (1 old skip), 661 shared, 426 web, 246 mobile, 107 browser tests; CI `51469561731` green on `0487c91`.

### Self-verification
- 16 of 17 ACs done with evidence (`03-dev-notes.md` section 8). AC-1.16 ⚠️: the notice form does not exist yet (T-20). AC-1.18 is your gate.
- Nine deviations from the design, `03-dev-notes.md` section 6. The most important: the design's "last pass only" gave a blurred picture and was not built.

### Instructions for security-tester
1. Read: `03-dev-notes.md` (5.1, 5.2, 6, 7) → `02-design.md` 7.5 "G-1" → ADR-017 amendment A.
2. Do: the five points of G-1 on your own containers and ports; write `05-security-report.md`, section "G-1", with PASS or FAIL.
3. Reuse: `TestPhotos` (`fullDetailHuge`, `manyScans`, `tinyJpeg`, `interlacedPng`), `HeavyListRequestIT`, `web/e2e/expenses-tester.spec.ts`.
4. Watch out for:
   - The README memory is now heap + 900 MB, for example 1,412 MB with `-Xmx512m`. Fill the heap first (`-Xms512m -XX:+AlwaysPreTouch`), or heap growth is counted as picture memory.
   - A third picture usually gets **201 after about 4.5 seconds**, not 503: the first two are done before its 5 seconds of waiting end. 503 needs slower ones (50 scans).
   - A 4:2:0 picture just under the budget with 50 scans is **refused after about 6.2 seconds**. That is the time limit; AC-1.3 allows it.
   - A person may hold only a limited number of files without an expense: 409 after about 18 uploads is not a fault.
   - Least sure: whether `ImageHeader` can still be made to disagree with the decoder. 600,000 random files found one gap, which is closed; look there first. Also a progressive photo of 50 megapixels on a slow server (3.0 s here, limit 6 s).

### Open questions / blockers
- Confirm that all passes are decoded, and the memory of heap + 900 MB (design 5.2 points 3 and 6) → architect. Does not block G-1.
- 5,000 opening balances in one request take 224 s (F-005 code, Society Admin or Treasurer only; not changed) → manager, to rate and plan.
- Q1 to Q25: defaults applied, to review → product owner. None blocks.

## ▶ START NEXT AGENT
| | |
|---|---|
| **Next agent** | `security-tester` |
| **Feature** | F-008 Notices & news, folder `docs/features/F-008-notices-news/` |
| **Branch** | `feature/F-008-notices-news` (base `housing_society_1`) |
| **Ready to start?** | ✅ Yes: slice 0 (T-1 to T-4) is built, tested and pushed, `03-dev-notes.md` exists, CI 51469561731 green. This run is **gate G-1 only** (AC-1.18) |
| **Command** | `/next-step F-008` |
| **Waiting on you** | Nothing blocks. Q1 to Q25 have their defaults applied for your review |

**Copy-paste prompt:**
> Use the **security-tester** agent for **F-008 Notices & news** (`docs/features/F-008-notices-news/`), **gate G-1 only: the re-check of slice 0 (AC-1.18)**.
> 1. Read first: `CLAUDE.md` → `03-dev-notes.md` (sections 5 to 7) → `02-design.md` (7.5 "G-1", 5.1, 5.2) → `01-requirements.md` (US-1) → `docs/decisions/ADR-017-file-storage.md` (amendment A) → F-007 and F-006 `05-security-report.md` (section 2.1 of each) → the latest note in `HANDOFF.md` (developer → security-tester, 2026-12-24 05:57).
> 2. Work on branch `feature/F-008-notices-news` (`git switch feature/F-008-notices-news`). Never commit to `housing_society_1`.
> 3. Check before starting: `03-dev-notes.md` exists and the plan note of F-008 says "slice 0 built, waiting for the security re-check G-1". If any is false, stop and report BLOCKED.
> 4. Your task: re-check B-056, B-051 and B-058 on a running server → deliver `05-security-report.md`, section "G-1", with PASS or FAIL, committed and pushed on the feature branch.
> 5. Focus on: the five points of G-1. Reuse: `TestPhotos`, `HeavyListRequestIT`, `web/e2e/expenses-tester.spec.ts`. Watch out: the container gets heap + 900 MB (README), with the heap filled first; a third picture normally waits and gets 201, 503 only after 5 seconds; 50 scans end by the time limit after about 6.2 seconds; look for files where `ImageHeader` and the JDK decoder disagree; use your own containers and ports, never the product owner's (8080, 3000, 5432, 9000, 1025, 8025; `hsp-postgres-1`, `hsp-s3-1`, `hsp-mailpit-1`), nor `backend/target` or `web/.next`.
> 6. PASS → next is the developer with slice 1. FAIL → back to the developer with the finding IDs, then G-1 again. Finish with `plan-check`, `handoff` and your own ▶ START NEXT AGENT block.

---

## 2026-12-24 — security-tester → developer (gate G-1)

**Gate G-1 (re-check of slice 0, AC-1.18): PASS.** Overall `05-security-report.md` verdict: **PASS WITH RISKS** (0 Critical/High, 2 Medium carried forward, neither blocks — ADR-008).

### What I did (on a running server, my own copy and containers; the product owner's 8080/3000/5432/9000/1025/8025 and `backend/target`/`web/.next` were never touched; my containers removed afterwards)
- **B-056 → PASS.** F-007/SEC-1 crafted attacks refused on the live server in 40–50 ms, +0 MB (178-byte 50 MP 4:4:4 → 422 TOO_MANY_PIXELS; 10 KB 1,000-scan → 422 UNREADABLE). ~1.23 M randomly-mutated JPEGs fuzzed against both `ImageHeader` and the real JDK decoder → zero disagreements (no extra passes, no larger-than-header decode); ~90 hand-built edge files (multi-frame, marks w/o length, DRI+restart/5 MB padding, appended pictures/film, Exif/JFIF/JFXX thumbnails, ICC of every colour space, Adobe transforms, 12-bit, 4-component, CMYK, DNL h=0, PNG 4-GB bombs, 16-bit/interlaced, cut/corrupt) all refused fast or decoded bounded (≤160 MB, ≤6.3 s); an over-time decode is refused, never stored. Ordinary 12–50 MP photos (4:2:0/4:2:2/4:4:4, baseline/progressive, turned, PNG rgb/rgba/palette/grey/16-bit/interlaced) still pass, metadata stripped. Memory AC-1.4 burst passes (2 heaviest → +290 MB, container not stopped); third picture 201/503 and 50-scan refusal at 6.2 s as documented; single-account flood capped at 60/h.
- **B-051 → PASS.** All 7 named requests + expense refuse 40,000 `null` and 40,000 `{}` in 12–130 ms (400 VALIDATION_FAILED, one error at the list); anonymous → 401; 5,000 valid bounded; `RequestListRulesTest` (62 classes) + `HeavyListRequestIT` green (122-test IT run, 0 failures).
- **B-058 → PASS.** Server side: `FileStorageService.attach` → `FILE_NOT_FOUND` + transaction rollback for a never-uploaded/discarded id (code + green `HeavyListRequestIT` EXPENSE case); UI via CI-green `expenses-tester.spec.ts`/`expenses.spec.ts`.

### Carry-forward findings (for the Manager; NOT to fix in slice-0 product code now)
- **SEC-G1-1 (Medium → High for F-009):** README "heap + 900 MB" is a burst figure, not a sustained-load ceiling. The README-sized container (1,412 MB) was **OOM-killed (exit 137)** by 2 committee accounts uploading continuously (~66–79 s; RSS drifts 1,022→1,420 MB via glibc per-thread malloc arenas). `MALLOC_ARENA_MAX=2` holds rest RSS at ~896 MB and stops the OOM. Availability only, semi-trusted role, recoverable → Medium now; **High for F-009** (resident uploads). Fix (MALLOC_ARENA_MAX / sizing / max-concurrent=1) **before F-009 and before any internet-reachable server**; correct the README/ADR-017 sizing claim.
- **SEC-G1-2 (Medium, out of gate):** `PUT /opening-balances` with 5,000 real amounts ≈ 224 s inside one transaction holding the society billing lock (F-005 code, unchanged) → `BILLING_BUSY` for every other billing write meanwhile; `PAYMENTS_MANAGE` only, one society, no corruption. For the Manager to plan.

### For the developer (slice 1, T-5 to T-9)
- Gate PASS → build slices 1–3 (no file is stored). **Do not start slice 4 (stored notice files) until the Manager accepts the gate and plans SEC-G1-1.**
- CI green on HEAD `76d288b` (run 51473084940) and on code push `0487c91` (run 51469561731). Tree clean, in sync with origin.

## ▶ START NEXT AGENT
| | |
|---|---|
| **Next agent** | `developer` (slice 1, T-5 to T-9) |
| **Feature** | F-008 Notices & news, folder `docs/features/F-008-notices-news/` |
| **Branch** | `feature/F-008-notices-news` (base `housing_society_1`) |
| **Ready to start?** | ✅ Yes: gate G-1 PASS; `05-security-report.md` written, committed, pushed; CI green on HEAD |
| **Command** | `/next-step F-008` |
| **Waiting on you** | Nothing blocks slice 1. Before slice 4 and before F-009: Manager accepts G-1 and plans SEC-G1-1 (MALLOC_ARENA_MAX / README sizing). SEC-G1-2 for the Manager (out of gate). |

**Copy-paste prompt:**
> Use the **developer** agent for **F-008 Notices & news** (`docs/features/F-008-notices-news/`), **slice 1 (T-5 to T-9)**.
> 1. Read first: `03-dev-notes.md`, `02-design.md` (slice 1 tasks, section 9), `05-security-report.md` ("G-1": gate PASS; carry-forward SEC-G1-1 and SEC-G1-2), the latest `HANDOFF.md` note.
> 2. Gate G-1 PASS: B-056, B-051, B-058 are closed. Build slices 1–3 (no file is stored). **Slice 4 (stored notice files) must not start until the Manager accepts the gate and SEC-G1-1 is planned.**
> 3. Branch `feature/F-008-notices-news`; commit per task; never commit to `housing_society_1`.
> 4. Carry-forward for the Manager (do not fix in product code now): **SEC-G1-1** (Medium → High for F-009): README heap+900 MB OOMs under sustained concurrent committee uploads; fix with `MALLOC_ARENA_MAX`/sizing before F-009 and any reachable server. **SEC-G1-2** (Medium, out of gate): 5,000 opening balances ~224 s under the billing lock.

---

## 2026-12-24 10:38 — developer → developer (slice 1 → slice 2)
**Feature:** F-008 Notices & news  **Stage result:** DONE (slice 1 of 4; slice 0 was before)
**Plan status set to:** In development
**Branch:** `feature/F-008-notices-news`  **Last code commit:** `2c4098b F-008: dev — T-9 one visibility rule, feed, one notice with its read receipt, numbers before publishing`  **Pushed:** yes

### What I did
- T-5 to T-9, one commit each (`c929e77`, `5d56b81`, `aad86d4`, `52ed8af`, `2c4098b`): migration V23, text rules, drafts, publish, Urgent limit, pin, last day, change, withdraw, the visibility rule, feed, one notice with its read receipt, numbers before publishing. Endpoints N1 to N10.
- `NoticeVisibility` (one person) and `NoticeReaders` (many people) agree for 15 kinds of person (`NoticeReadersIT`).
- Two new build rules: only five classes read the status or the last day of a notice; no class of the module names a role.
- 2,506 backend tests local, 2,499 in CI, 819 shared, 248 mobile: all green (one shared test failed once and passed in two later runs, see 10.5); CI `51510114295` green (backend, frontend, e2e).

### Self-verification
- Table in `03-dev-notes.md` 10.8. Partial because a later task is needed: AC-2.6, 5.9, 9.1, 10.9 (files, T-19); AC-4.1, 4.4, 9.4 (message, Inbox, T-11); AC-7.1 ("Read by", T-12). Open: AC-6.6, 10.8, 10.11 and the timing ACs.
- Nine small deviations, 10.6; none widens who sees what.

### Instructions for developer (slice 2)
1. Read: `02-design.md` 2.2, 5.3, 8, 9 (T-10 to T-13, traps 13 to 16), 10.3, 10.4; `03-dev-notes.md` section 10.
2. Do: T-10 (F-010 gate and `markRead`), T-11 (types, Templates, audience, source access; the call in `NoticeCommandService` at both places that publish: `publish` and `create`; `markRead` in `NoticeQueryService.open`), T-12 (`summary`, `list`, `readCounts`, `read` in `NoticeListItem`), T-13 (matrix, timing, log test).
3. Reuse: `NoticeVisibility.maySee` for "Open", `NoticeReaders.among` for the audience, `Reader.roles` and `.flats` for the rows of the receipts, `NoticeApiSupport`.
4. Watch out for: `NoticeQueryService.open` is a write transaction, its other methods are read-only; `NoticeReadService.record` must stay without a write for a repeat; every endpoint needs `gen:api` and `openapi.json` in the same commit; the guard rail `NOTICE_STATE_ALLOWED` stops a new class that reads the status (ask `NoticeVisibility.isLive`); a token in a test lives 10 minutes, so use `again(...)` after moving the clock.

### Open questions / blockers
- None for slice 2. SEC-G1-1 and SEC-G1-2 → for the Manager (not touched). Slice 4 waits for the Manager's acceptance of G-1.

## ▶ START NEXT AGENT
| | |
|---|---|
| **Next agent** | `developer` (slice 2, T-10 to T-13) |
| **Feature** | F-008 Notices & news, folder `docs/features/F-008-notices-news/` |
| **Branch** | `feature/F-008-notices-news` (base `housing_society_1`) |
| **Ready to start?** | ✅ Yes: slice 1 (T-5 to T-9) is built, tested and pushed; CI 51510114295 green |
| **Command** | `/next-step F-008` |
| **Waiting on you** | Nothing blocks slice 2. Q1 to Q25 have their defaults applied for your review; the 9 new error texts in Hindi and Marathi are drafts for you to read. Before slice 4: the Manager accepts gate G-1 and plans SEC-G1-1 |

**Copy-paste prompt:**
> Use the **developer** agent for **F-008 Notices & news** (`docs/features/F-008-notices-news/`), **slice 2 only: T-10 to T-13** (messages and read receipts on the server).
> 1. Read first: `CLAUDE.md` → `01-requirements.md` (US-11, US-12, AC-10.11, AC-13.x) → `02-design.md` (2.2, 5.3, 8, slice 2 in section 9, traps 13 to 16, 10.3, 10.4) → `03-dev-notes.md` section 10 → `docs/FEATURE_REGISTRY.md` → the latest note in `HANDOFF.md` (developer → developer, slice 1 to slice 2).
> 2. Work on branch `feature/F-008-notices-news` (`git switch feature/F-008-notices-news`). Never commit to `housing_society_1`.
> 3. Check before starting: section 10 of `03-dev-notes.md` exists and the plan status of F-008 is "In development". If any is false, stop and report BLOCKED.
> 4. Your task: build T-10 to T-13, one commit per task with its named tests green, pushed on the feature branch; extend `03-dev-notes.md`, the registry and the plan row.
> 5. Focus on: `NotificationSourceGate` and `markRead` in F-010 without changing any existing notification test; the request in the publish transaction, once per notice; the audience through `NoticeReaders.among` minus the publisher; receipts for managers only; the matrix of 10.3 and the timing of N-1. Reuse: `NoticeVisibility.maySee`, `NoticeReaders`, `NoticeReadService`, `NoticeApiSupport`, `ExpenseNotificationTypes` as the example. Watch out: no `.flat(...)` or `.priority(...)` on the request, the Category is not relation-bound, both claim queries of `NotificationStore` need the new columns, no notice file code before T-19, no role named in `com.hsp.notice` (guard rail).
> 6. Finish with `plan-check`, `handoff` (developer → developer for slice 3, T-14 to T-18) and your own ▶ START NEXT AGENT block.

---

## 2026-12-24 12:09 — developer → developer (slice 2 → slice 3)
**Feature:** F-008 Notices & news  **Stage result:** DONE (slice 2 of 4)
**Plan status set to:** In development
**Branch:** `feature/F-008-notices-news`  **Last code commit:** `8f56f12 F-008: dev — T-13 timing test: own mobile numbers, no collision with other tests in one database`  **Pushed:** yes

### What I did
- T-10 to T-13 (`c5a59ff`, `e40db21`, `de33cf5`, `634bb06`, `8f56f12`): Source gate and `markRead` in F-010, one message to every reader but the publisher, read receipts for the committee (N15, N16, `read` in N3), matrix of 16 kinds of person × 4 states, permission matrix, log test, timing.
- Timing: every target met on CI; Inbox items for 6,001 people in 2.3 s. "All notices" first took 5.3 s; one old join in `FlatResidenceLookup` was the cause and was split into two queries.
- Tests: 2,593 + 11 backend local, 2,597 in CI, 819 shared, 248 mobile, 426 web, 107 browser: green. CI `51526849707` green; the run before was red because of test data (`03-dev-notes.md` 11.6).

### Self-verification
- Table in `03-dev-notes.md` 11.8. Partial: AC-10.11 (file door, T-19), AC-12.3 and 12.4 (labels and the way to the screen, T-14).

### Instructions for developer (slice 3)
1. Read: `02-design.md` section 6, section 9 (T-14 to T-18), 9.1, 10.5; `03-dev-notes.md` sections 10 and 11.
2. Do: T-14 to T-18 in order, one commit per task.
3. Reuse: `validation/notices.ts` and `notice-rules.json`, the texts of the nine error codes, the F-007 list and form screens. The contract in `packages/shared/api` is already up to date with N1 to N10, N15 and N16.
4. Watch out for: the Category `NOTICES`, the types `NOTICE_PUBLISHED` and `NOTICE_URGENT` and the Source kind `NOTICE` have no labels or target in the shared code yet; `read` in the list and `readAt` in a receipt row come as `null`, not as a missing key; a resident role without a flat gets 403 `NOTICES_NOT_LINKED` at every address and needs an own state; the Treasurer is a reader, not a manager; in a receipt row "Committee" is any role that is not a resident role.

### Open questions / blockers
- A held push of a person who stays Active but is no longer a reader is still sent; the gate asks per Source, not per person (`03-dev-notes.md` 11.7, point 1) → for the architect or Manager. Does not block slice 3.
- Hindi and Marathi message texts → for the product owner to read.
- SEC-G1-1, SEC-G1-2 and the acceptance of G-1 → for the Manager, before slice 4.

## ▶ START NEXT AGENT
| | |
|---|---|
| **Next agent** | `developer` (slice 3, T-14 to T-18) |
| **Feature** | F-008 Notices & news, folder `docs/features/F-008-notices-news/` |
| **Branch** | `feature/F-008-notices-news` (base `housing_society_1`) |
| **Ready to start?** | ✅ Yes: slice 2 (T-10 to T-13) is built, tested and pushed; CI 51526849707 green on the last code push |
| **Command** | `/next-step F-008` |
| **Waiting on you** | Nothing blocks slice 3. To read: the Hindi and Marathi message texts ("नया नोटिस", "नवीन नोटीस", …) and the log label "No longer available". Q1 to Q25 have their defaults applied for your review. For the architect or Manager: the held push of a person who is still Active but no longer a reader (`03-dev-notes.md` 11.7, point 1). Before slice 4: the Manager accepts gate G-1 and plans SEC-G1-1 |

**Copy-paste prompt:**
> Use the **developer** agent for **F-008 Notices & news** (`docs/features/F-008-notices-news/`), **slice 3 only: T-14 to T-18** (web and phone, without files).
> 1. Read first: `CLAUDE.md` → `01-requirements.md` (US-2, US-4 to US-9, US-11, AC-12.3, 12.4, 13.7, 13.8, the screens S-50 to S-54) → `02-design.md` (section 6, slice 3 in section 9, 9.1, 10.5) → `03-dev-notes.md` sections 10 and 11 → `docs/FEATURE_REGISTRY.md` → the latest note in `HANDOFF.md` (developer → developer, slice 2 to slice 3).
> 2. Work on branch `feature/F-008-notices-news` (`git switch feature/F-008-notices-news`). Never commit to `housing_society_1`.
> 3. Check before starting: section 11 of `03-dev-notes.md` exists and the plan status of F-008 is "In development". If any is false, stop and report BLOCKED.
> 4. Your task: build T-14 to T-18, one commit per task with its tests green, pushed on the feature branch; extend `03-dev-notes.md`, the registry and the plan row.
> 5. Focus on: the shared api, hooks, constants, menu and labels first (T-14), then the screens; the read-receipt line only for who has `NOTICE_READS_VIEW`; `NOTICES_NOT_LINKED` as its own state; a notice that is no longer available; every screen at 390 px and 1280 px in en, hi and mr. Reuse: `validation/notices.ts`, the F-007 list and form screens. Watch out: notice text is never put in as HTML, the feed of a manager has live notices only, no file upload or download of a notice before T-19 (slice 4 waits for the Manager on G-1).
> 6. Finish with `plan-check`, `handoff` (developer → security tester or developer for slice 4, as the Manager decides on G-1) and your own ▶ START NEXT AGENT block.

---

## 2026-12-24 12:53 — developer → manager (slice 3 → gate G-1, before slice 4)
**Feature:** F-008 Notices & news  **Stage result:** DONE (slice 3 of 4)
**Plan status set to:** In development
**Branch:** `feature/F-008-notices-news`  **Last code commit:** `ddce71d F-008: dev — T-18 phone: the feed, one notice and all notices, the read line, and a push leads to its notice`  **Pushed:** yes

### What I did
- T-14 to T-18 (`b03617a`, `3874885`, `927789b`, `db77ba4`, `ddce71d`): shared calls, hooks and texts; web S-50 to S-54; phone S-50 to S-52; "Open" and a push lead to the notice. No file code, no backend change.
- Tests, local: 846 shared, 493 web, 271 mobile, all green. CI `51532747647` green on `ddce71d` (backend, frontend, e2e).
- Every web screen was opened in Chrome on an own copy at 390 px and 1280 px in en, hi and mr. The phone screens were tested with Jest only.

### Self-verification
- Table in `03-dev-notes.md` 12.8. Partial, because files come with slice 4: AC-2.1, 7.3, 9.1; AC-8.8 (kept screenshots, T-22). Not in this slice: AC-9.6 to 9.9.
- Deviations: 12.5. The one that differs from the design: a push goes on to its target only for a notice; bills and payments keep F-010 AC-7.3.

### Instructions for manager
1. Read: `05-security-report.md` section "G-1"; `03-dev-notes.md` 11.7 and section 12.
2. Do: accept or refuse G-1; rate and plan SEC-G1-1 and SEC-G1-2; decide on the held push (below). Slice 4 (T-19 to T-22) starts only after that.
3. Reuse: nothing to build.
4. Watch out for: the feature is not finished. Tester and security tester still have to check it after slice 4.

### Open questions / blockers
- G-1, SEC-G1-1, SEC-G1-2 → for the manager. **They block slice 4.**
- A held push of a person who stays Active but is no longer a reader is still sent (`03-dev-notes.md` 11.7, point 1) → for the manager or architect. Does not block.
- Hindi and Marathi screen texts are drafts → for the product owner to read. Does not block.

## ▶ START NEXT AGENT
| | |
|---|---|
| **Next agent** | `manager` (gate G-1, before slice 4) |
| **Feature** | F-008 Notices & news, folder `docs/features/F-008-notices-news/` |
| **Branch** | `feature/F-008-notices-news` (base `housing_society_1`) |
| **Ready to start?** | ✅ Yes: slices 0 to 3 (T-1 to T-18) are built, tested and pushed; the result of gate G-1 is in `05-security-report.md`; CI 51532747647 green on the last code push |
| **Command** | `/next-step F-008` |
| **Waiting on you** | Nothing blocks the Manager. For you to read: the Hindi and Marathi texts of the notice screens (drafts). Q1 to Q25 have their defaults applied for your review |

**Copy-paste prompt:**
> Use the **manager** agent for **F-008 Notices & news** (`docs/features/F-008-notices-news/`), **decision before slice 4 only, no sign-off of the feature.**
> 1. Read first: `CLAUDE.md` → `05-security-report.md` (section "G-1") → `02-design.md` (section 9, slice 4, and 9.1) → `03-dev-notes.md` (11.7 and section 12) → the latest note in `HANDOFF.md` (developer → manager, slice 3).
> 2. Work on branch `feature/F-008-notices-news` (`git switch feature/F-008-notices-news`). Never commit to `housing_society_1`.
> 3. Check before starting: section 12 of `03-dev-notes.md` exists, `05-security-report.md` holds the G-1 result PASS, and the plan status of F-008 is "In development". If any is false, stop and report BLOCKED.
> 4. Your task: (a) accept or refuse gate G-1; (b) rate and plan SEC-G1-1 (memory of the server under continuous uploads) and SEC-G1-2 (5,000 opening balances hold the billing lock for about 224 s); (c) decide on the held push of a person who stays Active but is no longer a reader (`03-dev-notes.md` 11.7, point 1): accept, or send to the architect. Write the decisions into `docs/PROJECT_PLAN.md` and `HANDOFF.md`, committed and pushed on the feature branch.
> 5. Focus on: whether SEC-G1-1 is fixed before, in or after slice 4 (the security tester asks for it before F-009 and before any server that others can reach). Watch out: without your acceptance no task from T-19 on may start.
> 6. Finish with `plan-check`, `handoff` (manager → developer for slice 4, T-19 to T-22, if G-1 is accepted) and your own ▶ START NEXT AGENT block.


---
## 2026-12-24 12:57 — manager → developer (gate G-1 accepted, slice 4 may start)
**Feature:** F-008 Notices & news  **Stage result:** DONE (decision before slice 4; this is not the sign-off of the feature)
**Plan status set to:** In development (unchanged)
**Branch:** `feature/F-008-notices-news`  **Last commit before this note:** `1546412 F-008: dev — slice 3 notes, plan, registry and handoff to manager (gate G-1)`  **Pushed:** yes, with this note

### Decisions
| # | Subject | Decision | Reason |
|---|---|---|---|
| 1 | Gate G-1 (AC-1.18) | **Accepted.** B-051 and B-056 closed; B-058 closed for expenses (notice form: T-20) | The report covers all five points of design 7.5 on a running server; B-058 by code and green tests only, which is enough for a rule of the form. Read in the code: 75 million samples, 50 scans, 6 s, half pictures refused, size of the decoder compared with the header. The storage, request-guard and upload-form code has not changed since the tested build `76d288b` |
| 2 | SEC-G1-1, memory under continuous uploads | **Medium, B-061, task T-23 of slice 4, before T-19.** High once residents can upload | Slice 4 opens a second way to upload and lets every Committee member use it; today only Society Admin and Treasurer can (`RolePermissions`). AC-1.4 and AC-1.7 hold for a burst only and count as partial until T-23 is done |
| 3 | SEC-G1-2, 5,000 opening balances | **Medium, B-062, Phase 1 phase-end fix round.** Not part of slice 4 | Two trusted roles, one society, all or nothing, no wrong figure. Before the first real society enters its balances |
| 4 | New: refused pictures do not count towards 60 uploads an hour | **Medium, B-063, first developer task of F-009.** Not part of slice 4 | Read in `FileStorageService.upload`, not tried on a server: the row is written after the picture was worked on. The report's statement that one account is stopped at 60 holds for accepted pictures only |
| 5 | Held push to a person who is no longer a reader (`03-dev-notes.md` 11.7 point 1) | **Accepted for F-008, Low, B-064** (design question of F-009) | The title is in the person's Inbox already, "Open" is refused, who moves out gets nothing, and AC-12.8 does not ask for it |
| 6 | Deviations of slice 0 (`03-dev-notes.md` section 6, points 1 to 9) | **Accepted.** All passes are decoded: confirmed by the security tester, ADR-017 already says so. Heap + 900 MB: accepted as a burst figure only, see T-23. Very detailed or slow large photos are refused: accepted, the web app makes photos smaller first; F-009 must do that on the phone | Design 5.2 point 3 is replaced by ADR-017 amendment A point 3. No architect run is needed |
| 7 | Deviations of slice 3 (`03-dev-notes.md` 12.5, points 1 to 10) | **Accepted.** Point 1: a tapped push goes on only for a notice. Point 2 is the work of slice 4. The texts of point 10 stay drafts | Point 1: F-010 AC-7.3 (bills and payments open the Inbox item) is an agreed requirement and wins over the wording of design 6.4. A later feature that wants the forward asks for it in its own requirements |
| 8 | Backlog | DC-13 added to B-007; virus scan planned as B-065 | F-008 requirements section 3; Q7 |

The deviations of slices 1 and 2 (`03-dev-notes.md` 10.6, 11.5) are judged at the final review.

### Self-verification
- 6 of 6 questions of the task decided. By reading only: no test was run again and no server was started.
- The security report does not say how long the run with `MALLOC_ARENA_MAX=2` took, nor its highest memory. That is why T-23 has a load test of its own.
- CI of the docs-only commit `1546412` was still running when this was decided; the last code push `ddce71d` is green (51532747647).

### Instructions for developer (slice 4: T-23 first, then T-19 to T-22)
1. Read: `05-security-report.md` 2.1, `02-design.md` sections 9 (slice 4), 9.1 and 5.2, `03-dev-notes.md` 5.1.
2. **T-23 (new, first; commit `F-008: dev — T-23 ...`). No notice file code before it is pushed.**
   - a. **Setting:** `MALLOC_ARENA_MAX=2` as an environment variable of the server process. It cannot be set in `application.yml`; the repository has no container file, so the README is the place.
   - b. **Warning at the start:** in the strict profiles on Linux, one WARN line when `MALLOC_ARENA_MAX` is missing or above 2. A warning, not a refusal. One unit test.
   - c. **Load test,** in own containers and on own ports, as in T-2 (`eclipse-temurin:21-jre`, `-Xmx512m -Xms512m -XX:+AlwaysPreTouch`, limit 1,412 MB, `max-concurrent` 2):
      - Load: 6 upload threads without a pause next to about 200 GET threads. Mix: 4:2:0 and 4:4:4 pictures at the budget, ordinary phone photos, and pictures with 50 scans that are refused.
      - The limits of 60 uploads an hour and of unattached files must not end the load. In your own database use enough accounts, or make the rows of `stored_file` older. Do not change the limits in the code.
      - Run A, without the variable: the server should be stopped. This proves that the load is strong enough. If it survives 15 minutes, say so and make the load stronger.
      - Run B, with `MALLOC_ARENA_MAX=2`: 15 minutes and at least 1,000 pictures decoded.
      - **Pass mark for run B:** `oom_kill` is 0 in `memory.events`; the highest `anon` value of `memory.stat` (sampled every 5 s) stays at or below 90 % of the limit (1,270 MB); the highest value of the last 5 minutes is at most 30 MB above that of minutes 5 to 10.
   - d. **If run B fails,** in this order, with run B again after each step: default of `max-concurrent` 1; then a larger memory figure (steps of 150 MB). This note allows both. If heap + 1,200 MB with one picture at a time still fails: stop and report to the Manager.
   - e. **Correct the documents:** README "File storage" (the variable, the memory that passed, "heap + 900 MB was measured for a burst only"), the comments in `application.yml` and `ImageCleaner`, and ADR-017 amendment A as a **dated remark** under "Measured on the server". Keep the old figures and mark them as burst figures. This note is the Manager's approval of that remark (golden rule 7); the decision of the ADR does not change.
   - f. **Write down** in `03-dev-notes.md`, new section 13: both runs with duration, pictures decoded, highest `anon`, `memory.peak`, `oom_kill`; AC-1.4 and AC-1.7 again with this evidence.
3. **T-19 to T-22** as in design section 9, one commit per task. T-22 also covers AC-8.8 and the kept screenshots.
4. Reuse: `FileStorageService`, `useFileUploads` with `confirmSave`, `FileUploadList`, `AuthImage`, `DownloadButton`, `saveOrShareFile`, `FaultyObjectStore`, `TestPhotos`.
5. Watch out for:
   - `NoticeFiles.download` runs without a transaction; `NoticeVisibility.find` comes first (design 9.1 point 6).
   - An expense bill must not be readable through a notice address, nor the reverse. A file of a draft, an expired or a withdrawn notice follows the notice.
   - The texts about PDFs (AC-3.10, AC-9.6) are required while B-065 is open.
   - Do not build B-062, B-063, B-064 or B-065 in this slice.
   - Never touch the product owner's programs (ports 8080, 3000, 5432, 9000, 1025, 8025; `hsp-postgres-1`, `hsp-s3-1`, `hsp-mailpit-1`; `backend/target`, `web/.next`).
6. Afterwards: status "Dev done", handoff to the **tester**. The security tester's final run repeats run B and tries B-063 on a server.

### Open questions / blockers
None blocks slice 4. For the product owner, all still open, nothing approved:
- **Q7:** are PDFs without a virus scan acceptable until B-065 is built? Default: yes, with warnings, uploaded by managers only.
- **Q1 to Q6 and Q8 to Q25** of F-008: defaults applied, to be reviewed (first Q13, Q12, Q3, Q11, Q2).
- **B-052** and **B-060:** decisions from F-006 and F-007.
- The Hindi and Marathi texts of the notice screens are drafts, to be read.

Plan check: F-008 in scope ✅, deps F-003 and F-010 Done ✅, branch `feature/F-008-notices-news` ✅, status → In development (unchanged)

## ▶ START NEXT AGENT
| | |
|---|---|
| **Next agent** | `developer` (slice 4: T-23 first, then T-19 to T-22) |
| **Feature** | F-008 Notices & news, folder `docs/features/F-008-notices-news/` |
| **Branch** | `feature/F-008-notices-news` (base `housing_society_1`) |
| **Ready to start?** | ✅ Yes: gate G-1 accepted by the Manager on 2026-12-24; T-1 to T-18 are pushed |
| **Command** | `/next-step F-008` |
| **Waiting on you** | Nothing blocks. Open for you: Q7 (PDFs without a virus scan), the review of the other defaults Q1 to Q25, B-052, B-060, and the Hindi and Marathi texts of the notice screens |

**Copy-paste prompt:**
> Use the **developer** agent for **F-008 Notices & news** (`docs/features/F-008-notices-news/`), **slice 4: T-23 first, then T-19 to T-22.**
> 1. Read first: `CLAUDE.md` → the latest note in `HANDOFF.md` (manager → developer, 2026-12-24 12:57) → `05-security-report.md` (2.1) → `02-design.md` (sections 9 slice 4, 9.1, 5.2) → `03-dev-notes.md` (5.1, 11, 12).
> 2. Work on branch `feature/F-008-notices-news` (`git switch feature/F-008-notices-news`). Never commit to `housing_society_1`.
> 3. Check before starting: the Manager's note says that G-1 is accepted, the working tree is clean, and the plan status of F-008 is "In development". If any is false, stop and report BLOCKED.
> 4. Your task: T-23 (B-061: `MALLOC_ARENA_MAX=2`, a warning at the start, the 15-minute load test with its pass mark, the corrected README, comments and ADR-017 remark), pushed before any notice file code; then T-19 to T-22 (files of notices on server, web and phone, browser test, screenshots, registry) → `03-dev-notes.md` section 13, one commit per task, pushed on the feature branch.
> 5. Focus on: US-3, AC-1.4, 1.7, 1.16, 2.6, 5.9, 8.8, 9.1, 9.6 to 9.9, 10.8, 10.9, 13.7 to 13.9. Reuse: `FileStorageService`, `useFileUploads`, `AuthImage`, `DownloadButton`, `TestPhotos`, `FaultyObjectStore`. Watch out: ask `NoticeVisibility` before every file read; do not build B-062 to B-065; use your own containers and ports, never the product owner's (8080, 3000, 5432, 9000, 1025, 8025).
> 6. Finish with `plan-check`, `handoff` (developer → tester) and your own ▶ START NEXT AGENT block.

---
## 2026-12-24 14:09 — developer → manager (T-23 stopped, decision needed)
**Feature:** F-008 Notices & news  **Stage result:** BLOCKED (stop rule of the note of 2026-12-24 12:57, item 2d)
**Plan status set to:** Blocked
**Branch:** `feature/F-008-notices-news`  **Last commit before this note:** `a69e05a F-008: manager — gate G-1 accepted, slice 4 may start with T-23, backlog B-061 to B-065`  **Pushed:** yes, with this note

### What I did
- Load test of T-23 in own containers. Run A (without the variable) was stopped after about 40 s, as expected. **Run B with `MALLOC_ARENA_MAX=2` was stopped after about 90 s.**
- All three fallback steps with one picture at a time failed the mark of 90 %: 1,357 MB of 1,412; 1,430 MB of 1,562; **1,643 MB of 1,712 (heap + 1,200 MB)**.
- Found the cause: `MultipartFile.getBytes()` leaves a buffer as large as the file, outside the heap, in every request thread (up to 200). In the last step 42 uploads then failed with HTTP 500 (`Cannot reserve ... bytes of direct buffer memory`).
- Tried a correction in my own copy only (reading in pieces of 8 KB) at 1,412 MB with two pictures at a time: 1427 s, 1006 accepted pictures, `oom_kill` 0, no HTTP 500, highest `anon` 1334 MB. Much better, but **not a pass**: 64 MB over the mark of 1,270, and 47 MB growth at the end (allowed: 30).
- Changed nothing but documents. T-19 to T-22 are not in the repository.

### Self-verification
- T-23: 0 of 6 parts delivered (a, b, e wait for the decision; c, d run and failed; f is section 13). T-19 to T-22: 0 of 4.
- AC-1.4 ❌, AC-1.7 ⚠️ (`03-dev-notes.md` 13.4).
- The figures come from one run for each step, and the trial changed one class of the server.

### Instructions for manager
1. Read: `03-dev-notes.md` section 13.
2. Decide:
   - **A (recommended):** correct the code. One shared helper reads every upload in small pieces, used by the bill upload, the flat import (3 places) and later the notice upload, with a test; keep `MALLOC_ARENA_MAX=2` with the warning and `max-concurrent` 2; README heap + 1,050 MB. Then run B again, 15 minutes and 1,000 pictures, at 1,562 MB (mark 1,406). The trial suggests that the height passes there; the growth mark (30 MB) was missed by 17 MB, so please also say whether 30 MB stays or a longer run decides. Not run at that size.
   - **B:** no code, but the Java setting `-Djdk.nio.maxCachedBufferSize=262144` for the operator. Not tried; whoever forgets it has the fault again.
   - **C:** only more memory: about heap + 1,350 MB for one picture at a time (calculated from 1,643 MB). Uploads still fail with HTTP 500 after some hundred files. Not recommended.
   - Whether the HTTP 500 changes the rating of B-061 (Medium). The expense upload of F-007 has the fault today.
3. Watch out for: B-061, README and ADR-017 name the C library as the cause; that is only a part of it. The remark in ADR-017 must say so. The fix touches `com.hsp.flat` (Excel import), so its tests belong to the run.

### Open questions / blockers
- Which correction and which memory figure for T-23? → manager. T-19 waits for it.
- Unchanged for the product owner, nothing approved: Q7, Q1 to Q6 and Q8 to Q25, B-052, B-060, Hindi and Marathi texts.

Plan check: F-008 in scope ✅, deps F-003 and F-010 Done ✅, branch `feature/F-008-notices-news` ✅, status → Blocked

## ▶ START NEXT AGENT
| | |
|---|---|
| **Next agent** | `manager` (decision on T-23, then `developer`) |
| **Feature** | F-008 Notices & news, folder `docs/features/F-008-notices-news/` |
| **Branch** | `feature/F-008-notices-news` (base `housing_society_1`) |
| **Ready to start?** | ✅ Yes, for the decision: `03-dev-notes.md` section 13 holds the figures and the cause. ❌ Not for the tester: slice 4 is not built |
| **Command** | `/next-step F-008` |
| **Waiting on you** | Nothing blocks the Manager. Open for you as before: Q7 (PDFs without a virus scan), the defaults Q1 to Q25, B-052, B-060, and the Hindi and Marathi texts |

**Copy-paste prompt:**
> Use the **manager** agent for **F-008 Notices & news** (`docs/features/F-008-notices-news/`): **decision on T-23 (B-061), no sign-off.**
> 1. Read first: `CLAUDE.md` → the latest note in `HANDOFF.md` (developer → manager, 2026-12-24 14:09) → `03-dev-notes.md` section 13 → your own note of 2026-12-24 12:57 (item 2).
> 2. Work on branch `feature/F-008-notices-news` (`git switch feature/F-008-notices-news`). Never commit to `housing_society_1`.
> 3. Check before starting: section 13 of `03-dev-notes.md` exists and the plan status of F-008 is "Blocked". If any is false, stop and report BLOCKED.
> 4. Your task: choose the correction for the memory of uploads (options A to C in the note), the memory figure to prove, the default of `max-concurrent` and the pass mark; say whether the HTTP 500 after many uploads changes the rating of B-061. Write it into `docs/PROJECT_PLAN.md` and `HANDOFF.md`.
> 5. Focus on: AC-1.4, AC-1.7, B-061. Watch out: the last figure allowed so far (heap + 1,200 MB, one picture) failed; the trial of the correction was made in a copy only and missed the height and the growth mark at 1,412 MB.
> 6. Finish with `plan-check`, `handoff` (manager → developer: T-23 again, then T-19 to T-22) and your own ▶ START NEXT AGENT block.

---
## 2026-12-24 14:13 — manager → developer (decision on T-23, B-061; rework loop 1 of this stage)
**Feature:** F-008 Notices & news  **Stage result:** DONE (decision only; this is not the sign-off of the feature)
**Plan status set to:** In development
**Branch:** `feature/F-008-notices-news`  **Last commit before this note:** `53a0ddf F-008: dev — T-23 stopped: load test failed up to heap + 1,200 MB, cause found, decision of the manager needed`  **Pushed:** yes, with this note

Stopping was right. This note replaces item 2 (T-23) of the instructions of 2026-12-24 12:57; its other items stay.

### Decisions
| # | Subject | Decision | Reason |
|---|---|---|---|
| 1 | Correction | **Option A.** One shared helper reads every upload in pieces of 8 KB, and a build rule forbids the whole-file calls anywhere else. `MALLOC_ARENA_MAX=2` and its warning stay. **Option B is not required**; it is a fallback step only. Option C is refused | A removes the cause for every operator. The build rule is the second barrier: it cannot be forgotten, a Java setting can. B was never tried, and with A and B together a run would not show which of them works. C leaves the HTTP 500 in place |
| 2 | Memory to prove | **Heap + 1,050 MB: 1,562 MB with `-Xmx512m`** | Highest value of the trial: 1,334 MB, that is 72 MB below 90 % of 1,562 (1,406). At 1,412 MB the trial missed the mark |
| 3 | `max-concurrent` | **Stays 2** | One picture at a time did not help (fallback 1: 1,357 MB at 1,412). With the correction, two at a time survived 1,006 pictures |
| 4 | Height mark | **Stays 90 % of the limit** | It protects the distance to the stop. At 1,562 MB the 10 % are 156 MB, about one more of the heaviest pictures (145 MB). The figure goes up, the mark does not go down |
| 5 | Growth mark | **Replaced:** medians of 10-minute windows in a run of 60 minutes, not two highest values of 5 minutes | The mark must find a steady leak. In the trial the highest values of each 2 minutes went up and down by 48 MB (1,286 to 1,334), so a limit of 30 MB between two single highest values measures chance. A median of about 120 samples does not depend on one peak. The new mark allows 15 MB in 30 minutes; the old one allowed 30 MB in about 15 |
| 6 | Rating of B-061 with the HTTP 500 | **Stays Medium. High once residents can upload (F-009) or before any server other people can reach.** F-007 is not opened again | Seen only under continuous load, after about 8 minutes with 6 uploads and 200 readers at once. Only Society Admin and Treasurer (`EXPENSES_MANAGE`) can cause it, no data is lost or wrong, a restart repairs it, and no server is in use |
| 7 | Does it block F-008? | **By its rating no (ADR-008). By F-008's own criteria yes:** no handoff to the tester and no sign-off before the load test has passed | AC-1.4 and AC-1.7 are not met without it, and slice 4 opens a second upload address |
| 8 | T-19 to T-22 | **May start as soon as T-23a (code) is pushed and its CI run is green.** They do not wait for the long run | They use the public face of `FileStorageService` and the helper, which the load test does not change. Nothing is deployed, so a failed run costs time, not safety |
| 9 | F-009 and B-004 | F-009 needs no other figure, but new conditions; B-004 takes the figure that passed | The memory is bounded by the number of pictures at a time and the size of a file, not by the role. Both rows in the plan are changed |

### Self-verification
- 6 of 6 questions of the task decided. By reading only: I ran no load test and no server.
- Read in the code: `getBytes()` in `ExpenseFileController` line 45 and `FlatImportController` lines 47, 54, 60; no other whole-file read of an upload in `backend/src/main/java`.
- **Not proven:** that 1,562 MB passes. It is calculated from one trial of 24 minutes in which one class was changed.

### Instructions for developer
**T-23a, code (first; commit `F-008: dev — T-23a ...`)**
1. One helper in `com.hsp.common.web` (name is yours, for example `UploadBytes.read(MultipartFile)`), used in the four places above and later by the notice upload. It opens the stream, reads with `read(buffer, offset, length)` and a length of at most 8,192, and closes the stream. **Do not use `readAllBytes`, `readNBytes` or `transferTo` inside it:** they may read in one large piece again. Handle a file that is shorter or longer than its announced size. The size limits and error answers stay as they are.
2. Unit test with a **real file on disk** (`MockMultipartFile` is in memory and cannot show the fault): 5 MB read by at least 20 threads that stay alive; the `direct` pool of `BufferPoolMXBean` grows by less than 2 MB in total. Show once that the test fails with `readAllBytes()`, and write that down.
3. Rule in `ArchitectureRulesTest`: nobody except the helper calls `MultipartFile.getBytes`, `getInputStream`, `getResource` or `transferTo`; with a bad example, as for the other rules.
4. The WARN line at the start for `MALLOC_ARENA_MAX` (strict profiles, Linux, missing or above 2), with one unit test.
5. Run the tests of upload, expenses and flat import (`com.hsp.flat`, including the hostile files). Registry entry for the helper.
6. Push and wait for a green CI run. Then T-19 may start.

**T-23b, load test (jar of T-23a, copied to your own folder)**
7. Same load tool, mix, processors and Java settings as `03-dev-notes.md` 13.1, own containers and ports. Limit **1,562 MB**, `MALLOC_ARENA_MAX=2`, two pictures at a time, 60 minutes under load. `anon` every 5 s. Also record the number of server threads and, if you can read it without changing the product, the direct memory of Java.
8. You may write code for T-19 to T-22 meanwhile. Avoid full builds and browser tests during the run: they slow the load. Mark P5 decides whether the run counts.

| Mark | Run B passes when **all** are true |
|---|---|
| P1 | `oom_kill` is 0 and the container was not restarted |
| P2 | no HTTP 500 at all, and no `OutOfMemoryError` in the log |
| P3 | highest `anon` of the whole run at most **90 % of the limit** (1,406 MB at 1,562) |
| P4 | median `anon` of minutes 50 to 60 at most **15 MB** above the median of minutes 20 to 30 |
| P5 | at least 60 minutes under load and at least **2,000** accepted pictures (the trial made 1,006 in 24 minutes). Fewer: go on up to 90 minutes |

9. **P4 between 15 and 40 MB = undecided, not failed.** Let the same run go on to 120 minutes. It passes when the median of minutes 110 to 120 is at most 20 MB above that of minutes 50 to 60, and P1 to P3 still hold.
10. **Control run, not a mark:** the same without `MALLOC_ARENA_MAX`, at most 20 minutes. It only decides the words in the README: "must be set" (stopped, or over 90 %) or "should be set".

**Fallback, in this order. No question to the Manager is needed inside it.**

| Case | Do |
|---|---|
| F1: only P3 is missed | Take the smallest limit whose 90 % holds the highest value: **1,712 MB** (1,541) or **1,862 MB** (1,676). Confirm it there with 30 minutes and P1 to P3 |
| F2: P1, P2 or P4 is missed | **Measure first what grows:** direct memory, heap, threads, or the C library (a test image with the full JDK and `NativeMemoryTracking` is allowed for this). Then **one** correction that fits the measurement, and a new full run B |
| Corrections allowed in F2 | another place that reads or writes a whole file in one piece: use pieces there too; direct memory without such a place: `-Djdk.nio.maxCachedBufferSize=262144`; C library: `MALLOC_ARENA_MAX=1`. A setting that was needed goes into README and into the warning at the start, if the server can see it |

**Stop rule. T-23b stops and goes to the Manager when one of these is true:**
- S1: what grows cannot be named **with a measurement**. No further trying of settings.
- S2: two corrections under F2 did not lead to a pass.
- S3: more than 1,862 MB (heap + 1,350) would be needed.
- S4: the correction would change the public face of `FileStorageService`, the picture limits, `max-concurrent`, an API or the database, or need a new library or a second process.
- S5: more than 6 hours of load in total.

A stop does not throw away T-19 to T-22: finish and push the task in hand, then write the handoff to the Manager. A run that broke for an outside reason (computer asleep, Docker restarted) does not count as a failure; write it down and repeat it.

**T-23c, documents (after the pass; before the handoff to the tester)**
11. README "File storage", the comments in `application.yml` and `ImageCleaner`, and a dated remark in ADR-017 amendment A under "Measured on the server": the figure that passed, the settings, and **the real cause** (whole-file reading of uploads; the C library is only a part). Old figures stay, marked as burst figures. This note is the Manager's approval of the remark (golden rule 7).
12. `03-dev-notes.md` 13: all runs with duration, accepted pictures, highest `anon`, medians of all 10-minute windows, `memory.peak`, `oom_kill`, HTTP 500; AC-1.4 and AC-1.7 again.

**T-19 to T-22:** as in the note of 2026-12-24 12:57, items 3 to 5. The draft patch outside the repository counts as nothing done until it is built and tested. Afterwards: status "Dev done" and handoff to the **tester**, only when T-23b has passed and T-23c is pushed. The security tester's final run repeats run B with uploads to **both** addresses (expenses and notices).

### Open questions / blockers
None blocks. For the product owner, all still open, nothing approved: Q7 (PDFs without a virus scan), Q1 to Q6 and Q8 to Q25, B-052, B-060, and the Hindi and Marathi texts.

Plan check: F-008 in scope ✅, deps F-003 and F-010 Done ✅, branch `feature/F-008-notices-news` ✅, status → In development

## ▶ START NEXT AGENT
| | |
|---|---|
| **Next agent** | `developer` (slice 4: T-23a, then T-23b next to T-19 to T-22, then T-23c) |
| **Feature** | F-008 Notices & news, folder `docs/features/F-008-notices-news/` |
| **Branch** | `feature/F-008-notices-news` (base `housing_society_1`) |
| **Ready to start?** | ✅ Yes: the correction, the figure, the marks and the fallback are decided (this note); status "In development" |
| **Command** | `/next-step F-008` |
| **Waiting on you** | Nothing blocks. Open for you as before: Q7 (PDFs without a virus scan), the defaults Q1 to Q25, B-052, B-060, and the Hindi and Marathi texts |

**Copy-paste prompt:**
> Use the **developer** agent for **F-008 Notices & news** (`docs/features/F-008-notices-news/`), **slice 4: T-23 again, then T-19 to T-22.**
> 1. Read first: `CLAUDE.md` → the latest note in `HANDOFF.md` (manager → developer, 2026-12-24 14:13) → the manager note of 2026-12-24 12:57 (items 3 to 5) → `03-dev-notes.md` section 13 → `02-design.md` (sections 9 slice 4, 9.1, 5.2).
> 2. Work on branch `feature/F-008-notices-news` (`git switch feature/F-008-notices-news`). Never commit to `housing_society_1`.
> 3. Check before starting: the working tree is clean and the plan status of F-008 is "In development". If any is false, stop and report BLOCKED.
> 4. Your task: T-23a (one helper that reads uploads in pieces of 8 KB, used in 4 places, a test with a real file, a build rule, the warning at the start), pushed with green CI; then T-23b (load test at 1,562 MB, 60 minutes, marks P1 to P5) next to T-19 to T-22; then T-23c (README, comments, ADR-017 remark) → `03-dev-notes.md` section 13 onwards, one commit per task, pushed on the feature branch.
> 5. Focus on: AC-1.4, 1.7, 1.16, 2.6, US-3, 5.9, 8.8, 9.1, 9.6 to 9.9, 10.8, 10.9, 10.11, 13.7 to 13.9. Reuse: `FileStorageService`, `useFileUploads`, `AuthImage`, `DownloadButton`, `TestPhotos`, `FaultyObjectStore`. Watch out: follow the fallback F1 and F2 and the stop rule S1 to S5 of the note; ask `NoticeVisibility` before every file read; do not build B-062 to B-065; use your own containers and ports, never the product owner's (8080, 3000, 5432, 9000, 1025, 8025).
> 6. Hand over to the tester only when the load test has passed. Finish with `plan-check`, `handoff` (developer → tester) and your own ▶ START NEXT AGENT block.

---
## 2026-12-24 23:58 — developer → tester
**Feature:** F-008 Notices & news  **Stage result:** DONE
**Plan status set to:** Dev done
**Branch:** `feature/F-008-notices-news`  **Last commit before this note:** `39c8954 F-008: dev — T-23c memory of the server` (last code push, CI 51638752772 green)  **Pushed:** yes, with this note

### What I did
- **T-23a to T-23c (B-061):** every upload is read in pieces of 8 KB by `UploadBytes.read`, with a build rule and a start warning; load test passed at heap + 1,050 MB; README, ADR-017 and two comments corrected.
- **Load test, run B:** 60 minutes, 3,059 pictures, highest `anon` 1,352 MB (mark 1,406), growth +8.7 MB (mark 15), `oom_kill` 0, no HTTP 500, no `OutOfMemoryError`. **Control run without `MALLOC_ARENA_MAX`: stopped, out of memory, after about 40 seconds.** So the variable must be set.
- **T-19 to T-22:** files of notices on server (N11 to N14), web and phone; `web/e2e/notices.spec.ts`; 58 screenshots in `screenshots-dev/`; registry.
- **One fault of slice 3 found by the browser test and corrected (`968ed1a`):** right after publishing, the read line showed 0 instead of 1 reader.
- CI: 2,639 backend tests run (1 old one skipped), 1,632 front-end, 108 browser tests, all green.

### Self-verification
- 128 of 129 acceptance criteria done, **AC-9.7 partial**: the phone was not tried on a device (DC-13). Table: `03-dev-notes.md` 14.8, self-check list 14.9.
- Load test: the first start broke because the computer went to sleep, the second had an incomplete server log; neither is counted. 14.2.

### Instructions for tester
1. Read: `03-dev-notes.md` section 14, then 10 to 12; `02-design.md` sections 10 and 12.
2. Do: all 129 criteria; first those of slice 4 (US-3, AC-1.16, 2.6, 5.9, 8.8, 9.1, 9.6 to 9.9, 10.8, 10.9, 10.11, 13.7, 13.8).
3. Reuse: `NoticeApiSupport`, `NoticeVisibilityMatrixIT` (16 kinds of person), `TestPhotos`, `FaultyObjectStore`, `web/e2e/support.ts`. How to run: 14.6 and `web/README.md`; the browser test makes its own people (9000000801 to 803).
4. Watch out for, least sure first: (a) the real storage being down while a person is on the web page: the browser test replaces that answer, only the server test uses a failing storage; (b) two managers who change the files of one notice at the same moment; (c) the phone, only tested with Jest; (d) the phone test `PeopleScreen.test.tsx` failed once on a busy computer and passed twice after that.
5. **For the security tester later:** repeat run B with uploads to **both** addresses, expenses and notices; my load used the expense address only. Set `MALLOC_ARENA_MAX=2` and keep the complete server log (Docker's default log driver throws old lines away).

### Open questions / blockers
- **For the Manager:** a server without `MALLOC_ARENA_MAX=2` only writes a warning, although it can be stopped within a minute. Is a warning enough, or should a strict profile refuse to start? Not decided by me.
- **For the Manager:** please confirm the small addition `FileStorageService.countsByKind` (14.4). P3 has 54 MB of air left.
- **For the product owner,** nothing approved, defaults built: Q7 (PDFs without a virus scan), Q1 to Q6 and Q8 to Q25, B-052, B-060, the Hindi and Marathi texts.

Plan check: F-008 in scope ✅, deps F-003 and F-010 Done ✅, branch `feature/F-008-notices-news` ✅, status → Dev done

## ▶ START NEXT AGENT
| | |
|---|---|
| **Next agent** | `tester` |
| **Feature** | F-008 Notices & news, folder `docs/features/F-008-notices-news/` |
| **Branch** | `feature/F-008-notices-news` (base `housing_society_1`) |
| **Ready to start?** | ✅ Yes: all 23 tasks built, load test passed, CI 51638752772 green on the last code push, plan status "Dev done" |
| **Command** | `/next-step F-008` |
| **Waiting on you** | Nothing blocks the tester. Open, defaults are built: Q7 (PDFs without a virus scan), Q1 to Q6 and Q8 to Q25, B-052, B-060, the Hindi and Marathi texts |

**Copy-paste prompt:**
> Use the **tester** agent for **F-008 Notices & news** (`docs/features/F-008-notices-news/`).
> 1. Read first: `CLAUDE.md` → `01-requirements.md` → `02-design.md` (sections 10 and 12) → `03-dev-notes.md` (section 14, then 10 to 12) → the latest note in `HANDOFF.md` (developer → tester, 2026-12-24 23:58).
> 2. Work on branch `feature/F-008-notices-news` (`git switch feature/F-008-notices-news`). Never commit to `housing_society_1`.
> 3. Check before starting: section 14 of `03-dev-notes.md` exists, the plan status of F-008 is "Dev done" and the working tree is clean. If any is false, stop and report BLOCKED.
> 4. Your task: test all 129 acceptance criteria on server, web and phone → deliver `04-test-report.md`, committed and pushed on the feature branch.
> 5. Focus on: US-3, AC-1.16, 9.1 to 9.9, 10.1 to 10.11, 11.1. Reuse: `NoticeApiSupport`, `NoticeVisibilityMatrixIT`, `TestPhotos`, `FaultyObjectStore`, `web/e2e/support.ts`. Watch out: use your own containers and ports, never 8080, 3000, 5432, 9000, 1025, 8025; set all `E2E_*` variables; the phone cannot be tried on a device (DC-13); do not test B-062 to B-065 as defects.
> 6. Finish with `plan-check`, `handoff` (tester → security-tester) and your own ▶ START NEXT AGENT block.

---

## 2026-12-25 01:02 — tester → security-tester
**Feature:** F-008 Notices & news  **Stage result:** ✅ PASS WITH MINOR ISSUES  **Plan status:** Testing done
**Branch:** `feature/F-008-notices-news`  **Last commit before this note:** `d73acfd` (last push with tests, CI 51651309795 green)  **Pushed:** yes, with this note

### What I did
- Tested all 129 criteria against `01-requirements.md`: own server and browser tests, requests to my own running server, all suites once. Report: `04-test-report.md`.
- Added `NoticeTesterIT` (9 tests) and `web/e2e/notices-tester.spec.ts` (4 tests; people 9000000851 to 855).
- Read every changed old test: none was loosened.

### Self-verification
- 125 pass, 3 partial (AC-1.13, 3.8, 9.7), 0 fail, 1 not tested by me (AC-1.4). 0 Critical, 0 Major, 3 Minor.

### Instructions for security-tester
1. Read: `04-test-report.md` (sections 2 and 5), `05-security-report.md` (G-1), `02-design.md` 0.5, 7 and 10.
2. Do: the security test of the whole feature and the load test of T-23b with uploads to **both** addresses, expenses and notices, with `MALLOC_ARENA_MAX=2`. That also closes AC-1.4.
3. Reuse: `NoticeApiSupport`, `NoticeVisibilityMatrixIT`, `NoticeTesterIT`; the `t23` folder of the scratchpad was not touched.
4. Watch out for: Windows refuses ports 58927 to 59026; a browser run sets the administrator back to "invited" (then every request is 403 until the welcome step); BUG-3 writes a full stack trace to the log for each such request, on every list.

### Open questions / blockers
- **For the Manager:** when are BUG-1 to BUG-3 fixed? BUG-1 is small, in one shared place, and is the rest of B-058. The two questions of the developer (server without `MALLOC_ARENA_MAX=2`; `countsByKind`) are still open.
- **For the product owner:** nothing new and nothing approved. Defaults built: Q1 to Q25, B-052, B-060, the Hindi and Marathi texts.

Plan check: F-008 in scope ✅, deps F-003 and F-010 Done ✅, branch `feature/F-008-notices-news` ✅, status → Testing done

## ▶ START NEXT AGENT
| | |
|---|---|
| **Next agent** | `security-tester` |
| **Feature** | F-008 Notices & news, folder `docs/features/F-008-notices-news/` |
| **Branch** | `feature/F-008-notices-news` (base `housing_society_1`) |
| **Ready to start?** | ✅ Yes: 0 Critical and 0 Major defects, plan status "Testing done", CI 51651309795 green |
| **Command** | `/next-step F-008` |
| **Waiting on you** | Nothing blocks. Open, defaults are built: Q1 to Q25, B-052, B-060, the Hindi and Marathi texts. The Manager decides when BUG-1 to BUG-3 (Minor) are fixed |

**Copy-paste prompt:**
> Use the **security-tester** agent for **F-008 Notices & news** (`docs/features/F-008-notices-news/`).
> 1. Read first: `CLAUDE.md` → `01-requirements.md` → `02-design.md` (sections 0.5, 7, 10) → `03-dev-notes.md` (section 14) → `04-test-report.md` → `05-security-report.md` (gate G-1) → the latest note in `HANDOFF.md` (tester → security-tester, 2026-12-25).
> 2. Work on branch `feature/F-008-notices-news` (`git switch feature/F-008-notices-news`). Never commit to `housing_society_1`.
> 3. Check before starting: `04-test-report.md` exists with the verdict "PASS WITH MINOR ISSUES", the plan status of F-008 is "Testing done", the working tree is clean. If any is false, stop and report BLOCKED.
> 4. Your task: the security test of the whole feature, and the load test of T-23b again (AC-1.4) → extend `05-security-report.md`, committed and pushed on the feature branch.
> 5. Focus on: who can read notices and files (US-10), files of notices against expense bills, PDF downloads, read receipts, notice text as stored script, the 60-minute load test at the memory of the README. Reuse: `NoticeApiSupport`, `NoticeVisibilityMatrixIT`, `NoticeTesterIT`, the `t23` folder of the scratchpad. Watch out: own containers and ports, never 8080, 3000, 5432, 9000, 1025, 8025 (Windows also refuses 58927 to 59026); set all `E2E_*` variables; B-062 to B-065 and BUG-1 to BUG-3 are known.
> 6. Finish with `plan-check`, `handoff` (security-tester → manager) and your own ▶ START NEXT AGENT block.

---

## 2026-12-25 08:06 — security-tester → manager
**Feature:** F-008 Notices & news  **Stage result:** DONE, **PASS WITH RISKS**  **Plan status set to:** Security done
**Branch:** `feature/F-008-notices-news`  **Last commit before this note:** `267b32e` (last push with tests, CI 51702311905 green)  **Pushed:** yes, with this note

### What I did
- Security test of the whole feature on my own server: 314 checks of who reads what, writes by role, races, hostile text, uploads, database rights. Report: `05-security-report.md`.
- B-063 tried on a server: confirmed.
- Load test T-23b with uploads to both addresses: all marks P1 to P5 passed (60 minutes, 3,126 pictures, highest 1,310 of 1,406 MB, P4 +12.8 of 15 MB).
- One browser test added (`web/e2e/notices-security.spec.ts`). Statement in G-1 section 2.1 corrected: Committee members cannot upload expense files.

### Self-verification
- 7 of 7 points of the task done. 0 Critical, 0 High, 3 Medium, 1 Low.
- Not tested: phone on a device (DC-13), real pushes, the control run without `MALLOC_ARENA_MAX`, B-062 and B-064 again.

### Instructions for manager
1. Read: `05-security-report.md` sections 2 and 5, `04-test-report.md` section 2.
2. Decide and plan:
   - **SEC-1** (= B-063, Medium): the plan stands, first task of F-009.
   - **SEC-2** (= BUG-3, raised to Medium): every resident can write about 28 KB of log with each small request. Proposal: Phase 1 phase-end fix round.
   - **SEC-3** (new, Low): no limit for normal notices. Proposal: backlog, before the first real society.
   - A server without `MALLOC_ARENA_MAX=2` should refuse to start in strict profiles: my view is yes, reasons in 2.5.
3. AC-1.4 is met by this run; B-061 can be closed if you agree.
4. Watch out for: P4 passed with only 2.2 MB of air; F-009 must repeat the test.

### Open questions / blockers
- **For the Manager,** still open from before: when BUG-1 to BUG-3 are fixed; `FileStorageService.countsByKind`.
- **For the product owner:** nothing new. Q1 to Q25, B-052, B-060, Hindi and Marathi texts.

Plan check: F-008 in scope ✅, deps F-003 and F-010 Done ✅, branch `feature/F-008-notices-news` ✅, status → Security done

## ▶ START NEXT AGENT
| | |
|---|---|
| **Next agent** | `manager` |
| **Feature** | F-008 Notices & news, folder `docs/features/F-008-notices-news/` |
| **Branch** | `feature/F-008-notices-news` (base `housing_society_1`) |
| **Ready to start?** | ✅ Yes: `05-security-report.md` PASS WITH RISKS, 0 Critical and 0 High, load test passed, plan status "Security done", CI 51702311905 green on the last push that contains tests |
| **Command** | `/next-step F-008` |
| **Waiting on you** | Nothing blocks the Manager. Open, defaults are built: Q1 to Q25 (Q7: PDFs without a virus scan), B-052, B-060, the Hindi and Marathi texts |

**Copy-paste prompt:**
> Use the **manager** agent for **F-008 Notices & news** (`docs/features/F-008-notices-news/`).
> 1. Read first: `CLAUDE.md` → `01-requirements.md` → `02-design.md` → `03-dev-notes.md` (section 14) → `04-test-report.md` → `05-security-report.md` → the latest note in `HANDOFF.md` (security-tester → manager, 2026-12-25 08:06).
> 2. Work on branch `feature/F-008-notices-news` (`git switch feature/F-008-notices-news`). Never commit to `housing_society_1`.
> 3. Check before starting: `05-security-report.md` says "PASS WITH RISKS", the plan status of F-008 is "Security done", the working tree is clean. If any is false, stop and report BLOCKED.
> 4. Your task: the final review and sign-off of F-008 → deliver `06-manager-review.md`, committed and pushed on the feature branch, and prepare the pull request.
> 5. Focus on: the plan for SEC-1 (B-063), SEC-2 (BUG-3) and SEC-3; when BUG-1 to BUG-3 are fixed; whether a server without `MALLOC_ARENA_MAX=2` refuses to start (report 2.5); `countsByKind`; closing B-061 and AC-1.4.
> 6. Finish with `plan-check`, `handoff` and your own ▶ START NEXT AGENT block.

---
## 2026-12-25 08:30 — manager → product owner (F-008 signed off), then business-analyst (F-009)
**Feature:** F-008 Notices & news  **Stage result:** DONE, **signed off**  **Plan status set to:** Done
**Branch:** `feature/F-008-notices-news`  **Last commit before this note:** `40613c2` (docs; CI 51710630492 green)  **Pushed:** yes, with this note

### What I did
- Final review of all stages: `06-manager-review.md`. 126 of 129 ACs pass, 3 partial, 0 fail; nothing blocks (ADR-008).
- Ran the feature's own tests in separate copies: backend 840, shared 431, web 202, phone 86, 0 failed.
- Worked out the load test again from the raw samples; both passes are right, P4 has little air.
- Closed B-051, B-056, B-058, B-061. Raised and moved B-054. Added B-066 to B-070. Rewrote the entry conditions of F-009. Added the missing registry row of V23.

### Self-verification
- 6 of 6 points of the task decided, each with a backlog number and a phase.
- Not run by me: browser tests (CI only), a server, the load test, the full suites (phase end, ADR-011).
- Partial: AC-1.13 and AC-3.8 (B-068), AC-9.7 (DC-13).

### Instructions for business-analyst (after the merge)
1. Read: plan row F-009 with its entry conditions, `06-manager-review.md` section 4, ADR-017.
2. Do: `01-requirements.md` for F-009. First story: the carry-over B-063, B-054, B-066, B-068, B-070, in this order.
3. Reuse: the pieces named in the block below.
4. Watch out for: residents upload for the first time (JPEG and PNG only); who may see a complaint and its photos; the 120-minute load test of review 4.3 as an acceptance criterion.

### Open questions / blockers
- The merge of pull request #26 → product owner. It blocks F-009.
- Q1 to Q25 of F-008, Q1 to Q19 of F-007, Q1 to Q13 of F-006, B-052, B-060, B-067 (number), Hindi and Marathi texts → product owner. Nothing of it is approved.
- The load test tool lies only in the temporary folder `C:\Users\suraj.mane\AppData\Local\Temp\claude\s\990314158383\scratchpad\sec8b\load` → developer of F-009 (B-070).

Plan check: F-008 in scope ✅, deps F-003 and F-010 Done ✅, branch `feature/F-008-notices-news` ✅, status → Done ✅

## ▶ START NEXT AGENT
| | |
|---|---|
| **Next agent** | **You, the product owner** (review and merge pull request #26), then `business-analyst` for F-009 |
| **Feature** | F-009 Complaints / helpdesk, folder `docs/features/F-009-complaints/` (the BA creates it) |
| **Branch** | `feature/F-009-complaints` (base `housing_society_1`) |
| **Ready to start?** | ❌ No: waiting on you to merge pull request #26, so that F-009 starts from a main branch with notices, migration V23 and the corrected upload code |
| **Command** | After the merge: `/feature F-009` (→ business-analyst) |
| **Waiting on you** | 1. Merge https://github.com/surajmane24/housing_society_project/pull/26. 2. Review the defaults of F-008 (Q1 to Q25, first Q7: PDFs without a virus scan, then Q13, Q12, Q3, Q11, Q2), of F-007 (Q1 to Q19) and of F-006 (Q1 to Q13). 3. Decide B-052, B-060 and the number of normal notices in 24 hours (B-067, default 20). 4. Read the Hindi and Marathi drafts. Only point 1 blocks F-009; the others are needed before the Phase 1 sign-off |

**Copy-paste prompt (after the merge):**
> Use the **business-analyst** agent for **F-009 Complaints / helpdesk** (Phase 1).
> 1. Read first: `CLAUDE.md` → `docs/PROJECT_PLAN.md` (row F-009 with its entry conditions, backlog B-054, B-063 to B-068, B-070, Phase 1 phase-end checks) → `docs/FEATURE_REGISTRY.md` → `docs/decisions/ADR-017-file-storage.md` → `docs/features/F-010-notification-service/01-requirements.md` (section 1a, row F-009) → `docs/features/F-008-notices-news/06-manager-review.md` → the latest note in `docs/features/F-008-notices-news/HANDOFF.md` (manager → product owner, 2026-12-25).
> 2. Run `git fetch origin`, then `git switch -c feature/F-009-complaints origin/housing_society_1`. Never commit to `housing_society_1`.
> 3. Check before starting: pull request #26 is merged, F-008 is Done and F-009 is Not started in the plan, F-003 and F-010 are Done, the working tree is clean. If any is false, stop and report BLOCKED.
> 4. Your task: write the requirements of F-009 → deliver `docs/features/F-009-complaints/01-requirements.md`, committed and pushed on the feature branch.
> 5. Focus on: raising a complaint with a photo, status flow, comments, assignment, rating, SLA reminders; exactly who may see which complaint and its photos; and the carry-over as the first story, in this order: B-063 (refused pictures count), B-054 (page numbers), B-066 (refuse to start without `MALLOC_ARENA_MAX=2`), B-068 (failed files stay in the list), B-070 (README, load test tool). Reuse: `FileStorageService`, `useFileUploads`, `StoredFile`, `AuthImage`, `NotificationService`, `NotificationSourceGate`, `ListPage`, `ListScreen`. Watch out: residents upload for the first time, JPEG and PNG only, no PDF while B-065 is open; the phone has no photo chooser yet; the 120-minute load test before the tester is an acceptance criterion; give every open question a default.
> 6. Finish with `plan-check`, `handoff` and your own ▶ START NEXT AGENT block.
