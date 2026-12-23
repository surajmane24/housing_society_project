# Handoff log — F-007 Expense management

---
## 2026-12-23 (time not recorded: the agent has no clock) — business-analyst → architect
**Feature:** F-007 Expense management  **Stage result:** DONE
**Plan status set to:** Requirements done
**Branch:** `feature/F-007-expense-management`  **Last commit:** committed by the main session (`F-007: requirements — 01-requirements.md, plan status, handoff`); the agent has no shell  **Pushed:** by the main session

### What I did
- Wrote `01-requirements.md`: **9 stories, 77 ACs**, 18 business rules, permission table (4a), 5 screens (S-45 to S-49), 20 edge cases, out of scope, traceability (section 12).
- Kept to the plan row: expenses with category and vendor, bill photo or PDF, optional approval by a second person, monthly summary. Added only the two Notification types that F-010 section 1a had planned for F-007.
- 19 product-owner questions (Q1 to Q19), **every one with its default applied** (instruction of 2026-12-23) and marked "Default applied (product owner to review)". **None is blocking.**
- Reuse check on the registry and the code. Verified: no expense code, **no file storage code, no S3 library, CI starts no S3 server**, upload limit 5 MB / 6 MB, content security policy `img-src 'self' data:`, no camera or image picker in the phone app (requirements 11 and 13).
- Plan: F-007 row set to Requirements done; one risk added (first file storage). New device check **DC-12** named for B-007 (the Manager adds it).

### Self-verification
- Input items covered: 7 of 7 parts of the plan row and 9 of 9 focus points of the task, plus B-051 and the F-010 notification types (table in `01-requirements.md` section 12).
- Plan check: F-007 in scope ✅, deps ✅ (F-003 Done), branch `feature/F-007-expense-management` ✅ (checked out by the main session), status → Requirements done.
- ⚠️ Not done by me: commit and push (no shell; the main session does both). The time of this note is not recorded.
- Not verified: whether the S3 server of `compose.yaml` starts (ADR-004 says it was never tried).

### Instructions for architect
1. Read: `CLAUDE.md` → `01-requirements.md` (all; sections 4, 10, 13 closely) → `docs/PROJECT_PLAN.md` (F-007, F-012, F-022 rows, B-041, B-051) → `docs/architecture/ARCHITECTURE.md` (row "Files") → ADR-004 (local S3), ADR-007, ADR-012, ADR-016 → F-010 `02-design.md` section 2.3 → `docs/FEATURE_REGISTRY.md`.
2. Do: design US-1 to US-9 on the defaults Q1 to Q19, with an AC → task → test table. Answer D-1 to D-8, keep C-1 to C-6, go through the twelve traps. Write an ADR for file storage. Estimate slice A (storage) apart from B (expenses) and C (approval).
3. Reuse: `ListPage`, `AuditLog`, `RequestKeys`, `SearchText`, `FileResponses`, `FileUpload`, `packages/shared/api/files.ts`, `CallerCheck`, `NotificationService` (two new types, Category "Committee alerts"), `RlsInventoryIT`, `AbstractPermissionMatrixIT`, `StartupSettingsGuard`. New and generic: `com.hsp.common.storage` (registry row "planned").
4. Watch out for:
   - **Key business rules:** nobody approves or rejects what he sent, whatever his roles (BR-4). The status after a save follows the setting at that moment; a change of a Recorded expense while approval is On waits for approval again (AC-4.2). An approved expense is never changed, only cancelled (BR-5). Only Recorded and Approved count (BR-11). Residents and Committee members see nothing (BR-2).
   - **Files:** kind decided by content, 5 files, 5 MB, photos stored without location and camera data and without the user's file name (AC-2.2 to AC-2.5); opened only with a login and the permission, no lasting link (AC-2.7 to AC-2.9); a removed or unattached file is really deleted within 24 hours (AC-2.10).
   - **Riskiest:** the first file storage (nothing has ever talked to S3 here; CI has no S3; the content security policy blocks `blob:` pictures); self-approval and two actions at once (AC-6.2, AC-6.4, AC-6.5); B-051: no `@NotNull` on list elements (C-5).
   - **Assumption I made:** D-1 recommends that files go in and out through HSP, although ARCHITECTURE.md says "signed URLs". AC-2.8 allows both and sets the limits.

### Open questions / blockers
- Q1 to Q19: defaults applied, not confirmed → for user. First Q1 and Q5 (who sees the spending), Q3 and Q4 (second-person rule), Q11 to Q14 (files and personal data). None blocks the design.
- DC-12 to be added to B-007 → for manager.
- D-1 to D-8 → for architect.

## ▶ START NEXT AGENT
| | |
|---|---|
| **Next agent** | `architect` |
| **Feature** | F-007 Expense management, folder `docs/features/F-007-expense-management/` |
| **Branch** | `feature/F-007-expense-management` (base `housing_society_1`) |
| **Ready to start?** | ✅ Yes: `01-requirements.md` done (9 stories, 77 ACs), status Requirements done, no blocking question |
| **Command** | `/next-step F-007` |
| **Waiting on you** | Nothing blocks. Q1 to Q19 have their defaults applied for your review (`01-requirements.md` section 10); look first at Q1 and Q5 (who sees the spending), Q3 and Q4 (second-person rule), Q11 to Q14 (bill files and personal data) |

**Copy-paste prompt:**
> Use the **architect** agent for **F-007 Expense management** (`docs/features/F-007-expense-management/`).
> 1. Read first: `CLAUDE.md` → `docs/features/F-007-expense-management/01-requirements.md` (all; sections 4, 10 and 13 closely) → `docs/PROJECT_PLAN.md` (F-007, F-012, F-022 rows, B-041, B-051, Phase 1 phase-end checks) → `docs/architecture/ARCHITECTURE.md` (row "Files") → `docs/decisions/ADR-004-monorepo-and-frontend-tooling.md` (local S3), `ADR-007`, `ADR-012`, `ADR-016` → F-010 `02-design.md` (section 2.3) → `docs/FEATURE_REGISTRY.md` → the latest note in `HANDOFF.md` (business-analyst → architect, 2026-12-23).
> 2. Work on branch `feature/F-007-expense-management` (`git switch feature/F-007-expense-management`). Never commit to `housing_society_1`.
> 3. Check before starting: `01-requirements.md` exists and the plan status of F-007 is Requirements done. If any is false, stop and report BLOCKED.
> 4. Your task: design F-007 on the applied defaults Q1 to Q19 → deliver `02-design.md` (and an ADR for file storage), committed and pushed on the feature branch.
> 5. Focus on: US-1 to US-9 (77 ACs) with an AC → task → test table; design questions D-1 to D-8, constraints C-1 to C-6 and the twelve traps of section 13. Reuse: `ListPage`, `AuditLog`, `RequestKeys`, `SearchText`, `FileResponses`, `FileUpload`, `CallerCheck`, `NotificationService`, `RlsInventoryIT`, `AbstractPermissionMatrixIT`. Watch out: no file storage code and no S3 library exist, and CI starts no S3 server; the content security policy blocks pictures from `blob:` and other hosts; nobody approves what he sent (BR-4); a change while approval is On must wait for approval again (AC-4.2); no `@NotNull` on list elements (B-051).
> 6. Finish with `plan-check`, `handoff` and your own ▶ START NEXT AGENT block.

---
## 2026-12-23 (time not recorded) — architect → developer
**Feature:** F-007 Expense management  **Stage result:** DONE
**Plan status set to:** Design done
**Branch:** `feature/F-007-expense-management`  **Last commit:** `F-007: design — 02-design.md, design-sql V21 V22, ADR-017 file storage, plan status, handoff`  **Pushed:** yes

### What I did
- Wrote `02-design.md`: answers to D-1 to D-8, C-1 to C-6 and the twelve traps; 13 endpoints (E1 to E13); 4 permissions; 21 tasks in slices A (file storage), B (expenses), C (approval) and T-END; AC → task → endpoint → test table with **77 of 77 ACs**.
- Wrote `design-sql/V21__file_storage.sql` and `V22__expenses.sql` and ran both on a throw-away PostgreSQL 16.16 after V1 to V20: constraints, row-level security, grants, the narrow function and the timing with 10,000 expenses checked.
- Wrote **ADR-017 (file storage)**; amended ADR-007 (lists, four new build rules) and ADR-012 (narrow function X-10); updated `ARCHITECTURE.md` (row "Files", module `expense`, jobs) and the planned registry row.
- Tried for real in my own throw-away containers (removed afterwards): SeaweedFS 4.57 as in `compose.yaml`, AWS SDK for Java 2.61.6 against it (put, get, head, list, delete, unsigned and wrong-key requests, storage stopped), and the picture cleaning with the JDK alone (metadata gone, upright, 50-megapixel pictures in a 64 MB heap). Results: design 0.3.
- Verified the BA's code claims: all true (design section 1).

### Self-verification
- Input items covered: 77 / 77 ACs (design section 12); D-1 to D-8 (0.1); C-1 to C-6 (0.2); twelve traps (design 1, 5, 9.4).
- Plan check: F-007 in scope ✅, deps ✅ (F-003 Done), branch `feature/F-007-expense-management` ✅, status → Design done.
- ⚠️ Not tried (first checks of the developer, design 0.3): the SDK inside the Spring Boot application, SeaweedFS under Testcontainers and in CI, the canvas shrink in a browser, a `data:` picture in React Native, EXIF orientations 5 and 7 against an independent sample, HEIC, a versioned bucket, real AWS S3.
- Nine deviations from the requirements are listed in design 11.1 for the product owner and the Manager.

### Instructions for developer
1. Read: `CLAUDE.md` → `01-requirements.md` → `02-design.md` (sections 0, 5 and 9 closely) → `design-sql/V21__file_storage.sql`, `V22__expenses.sql` → `docs/decisions/ADR-017-file-storage.md` → `docs/FEATURE_REGISTRY.md`.
2. Do: the tasks of design 9.1 in order, one commit per task with the tests named there: slice A (T-A0 to T-A6) first and complete, then slice B (T-B1 to T-B8), then slice C (T-C1 to T-C4), then T-END. Copy the two SQL files unchanged (check first that V21 is still free on `origin/housing_society_1`).
3. Reuse: `AdvisoryLock`, `CallerCheck`, `RequestKeys` (move it in T-A0), `AuditLog`, `SearchText`, `FileResponses`, `StartupSettingsGuard`, `NotificationService` with `RecipientRule.societyRoles` and a `NotificationAudience`, `RlsInventoryIT`, `AbstractPermissionMatrixIT`, `ListPage`, `FileUpload`, `CancelBillsDialog`, `ListScreen`, `saveOrShareFile`.
4. Watch out for (design 9.4):
   - The status after a save comes only from `ExpenseStatusPolicy.afterSave`, with the setting read inside `ExpenseLock`: a Recorded expense changed while approval is On waits again (AC-4.2).
   - Nobody approves or rejects what he sent: member ids compared in the service, and two database CHECKs behind it (BR-4).
   - Choose the picture reader by our own signature check; `ImageIO.read` also accepts GIF, BMP and TIFF.
   - No database transaction while a picture is decoded or the storage is called.
   - No `@NotNull` on the elements of `fileIds` (B-051); `web/src/lib/csp.ts` must not change.
   - Tests use their own S3 container (`TestStorage`); never the server on port 9000 or its bucket.
   - `FileResponses` gets two more headers: run the F-005 document tests.

### Open questions / blockers
- None blocking.
- Q1 to Q19 (defaults applied) and the nine deviations of design 11.1 → for user, for review.
- B-041 is closed by T-B8 (same function); DC-12 to be added to B-007 → for manager.

## ▶ START NEXT AGENT
| | |
|---|---|
| **Next agent** | `developer` |
| **Feature** | F-007 Expense management, folder `docs/features/F-007-expense-management/` |
| **Branch** | `feature/F-007-expense-management` (base `housing_society_1`) |
| **Ready to start?** | ✅ Yes: `02-design.md`, `design-sql/V21`, `V22` and ADR-017 done, status Design done, no blocking question |
| **Command** | `/next-step F-007` |
| **Waiting on you** | Nothing blocks. For review: Q1 to Q19 (requirements 10) and the nine deviations of design 11.1 |

**Copy-paste prompt:**
> Use the **developer** agent for **F-007 Expense management** (`docs/features/F-007-expense-management/`).
> 1. Read first: `CLAUDE.md` → `01-requirements.md` → `02-design.md` (all; sections 0, 5, 9 closely) → `design-sql/V21__file_storage.sql`, `V22__expenses.sql` → `docs/decisions/ADR-017-file-storage.md` → `docs/FEATURE_REGISTRY.md` → the latest note in `HANDOFF.md` (architect → developer, 2026-12-23).
> 2. Work on branch `feature/F-007-expense-management` (`git switch feature/F-007-expense-management`). Never commit to `housing_society_1`.
> 3. Check before starting: `02-design.md` exists and the plan status of F-007 is Design done; `git fetch origin` and V21 is still free on `origin/housing_society_1`. If any is false, stop and report BLOCKED.
> 4. Your task: build slice A (T-A0 to T-A6), then slice B, then slice C and T-END of design 9.1, one commit per task with its named tests green → deliver the code and `03-dev-notes.md`, committed and pushed on the feature branch.
> 5. Focus on: US-1 to US-9 (77 ACs, table in design 12). Reuse: `AdvisoryLock`, `CallerCheck`, `RequestKeys`, `AuditLog`, `SearchText`, `FileResponses`, `ListPage`, `FileUpload`, `NotificationService`, `RlsInventoryIT`, `AbstractPermissionMatrixIT`. Watch out: the fifteen traps of design 9.4, first AC-4.2 (status after a change), BR-4, GIF through ImageIO, no transaction around decode or storage calls, no `@NotNull` on list elements, `csp.ts` unchanged, tests never use the storage on port 9000.
> 6. Finish with `plan-check`, `handoff` and your own ▶ START NEXT AGENT block.

---
## 2026-12-23 21:23 — developer → developer (slice B)
**Feature:** F-007 Expense management  **Stage result:** DONE WITH ISSUES (slice A built and tested; T-A4 to T-A6 committed by the main session on 2026-12-23 after the product owner approved it)
**Plan status set to:** In development
**Branch:** `feature/F-007-expense-management`  **Last commit:** `0750346 F-007: dev — T-A3 kind by content, picture cleaning, file policy`  **Pushed:** yes up to `0750346`; the rest no (the permission system refused the commit and push)

### What I did
- Slice A, 7 of 7 tasks built: the generic file store `com.hsp.common.storage`, V21, purge job, start checks, build rules, README, registry.
- Full backend suite on the working tree: 2,039 tests, 0 failed, 1 skipped (old, F-002 BUG-5). Format and lint green.
- Proved the untried points of the architect: SDK inside Spring Boot, SeaweedFS under Testcontainers and in CI, Exif 5 and 7 with independent samples (`03-dev-notes.md` section 5).
- Found a gap in the design's V21: three CHECKs let NULL in; corrected in the migration (deviation 1).

### Self-verification
- Input items covered: 7 / 7 tasks; of the ACs AC-9.8 completely, 11 more in their server part (`03-dev-notes.md` section 8).
- Plan check: in scope, dependencies done, branch right, status In development.
- Not done: the commits of T-A4 to T-A6 and the `PlatformTablesRlsIT` fix; a green CI run.

### Instructions for developer (slice B)
1. Read: `03-dev-notes.md` sections 6 and 7, then design 2.2, 3, 5.2 to 5.4, 9.
2. Do: T-B1 to T-B8. Declare `@Bean RequestBodyLimit` for `/api/v1/expenses/**` and `/api/v1/expense-settings` (16 KB).
3. Reuse: `FileStorageService` (`upload` and `read` outside a transaction, `attach` inside the one of the save, after `ExpenseLock`), `FileStorageSupport`, `TestPhotos`, `FaultyObjectStore`.
4. Watch out for: the file error codes and backend texts exist already, the shared texts do not; `RATE_LIMITED` speaks of login codes, so the upload screen needs its own text; V22 may have the same NULL gap in its CHECKs.

### Open questions / blockers
- Commit and push of slice A → for user.
- Deviation 1 (V21 differs from `design-sql/V21__file_storage.sql`) and deviation 2 (no transaction around storage calls in the job) → for manager and architect, for review.

## ▶ START NEXT AGENT
| | |
|---|---|
| **Next agent** | **You, the product owner**, then `developer` (slice B) |
| **Feature** | F-007 Expense management, folder `docs/features/F-007-expense-management/` |
| **Branch** | `feature/F-007-expense-management` (base `housing_society_1`) |
| **Ready to start?** | ✅ Yes, when CI is green on the last push: slice A is committed (`be0cc29` T-A1 fix, `897ec31` T-A4, `2b46611` T-A5, `ba7e86f` T-A6) |
| **Command** | after that: `/next-step F-007` (→ developer, slice B) |
| **Waiting on you** | Nothing: the commit and push were approved on 2026-12-23. Q1 to Q19 and the deviations: for review, not blocking |

**Copy-paste prompt (use it when slice A is pushed and CI is green):**
> Use the **developer** agent for **F-007 Expense management** (`docs/features/F-007-expense-management/`), **slice B only: T-B1 to T-B8**.
> 1. Read first: `CLAUDE.md` → `01-requirements.md` → `02-design.md` (all; sections 2.2, 3, 5.2 to 5.4, 9 closely) → `03-dev-notes.md` (sections 6 and 7) → `design-sql/V22__expenses.sql` → `docs/FEATURE_REGISTRY.md` → the latest note in `HANDOFF.md` (developer → developer).
> 2. Work on branch `feature/F-007-expense-management` (`git switch feature/F-007-expense-management`). Never commit to `housing_society_1`.
> 3. Check before starting: the working tree is clean, T-A6 is committed, CI is green on it, and V22 is still free on `origin/housing_society_1`. If any is false, stop and report BLOCKED.
> 4. Your task: build T-B1 to T-B8 of design 9.1, one commit per task with its named tests green → deliver the code and slice B in `03-dev-notes.md`, committed and pushed on the feature branch.
> 5. Focus on: US-1 to US-4, US-7, US-9. Reuse: `FileStorageService`, `FilePolicy`, `RequestBodyLimit`, `RequestKeys`, `FileResponses`, `FinancialYear`, `AdvisoryLock`, `CallerCheck`, `AuditLog`, `TestPhotos`, `FaultyObjectStore`. Watch out: AC-4.2 (status after a change), check V22 for CHECKs that become NULL, add every new `hsp_rls` function to `PlatformTablesRlsIT`, no `@NotNull` on list elements, `csp.ts` unchanged.
> 6. Finish with `plan-check`, `handoff` and your own ▶ START NEXT AGENT block.

---
## 2026-12-23 22:42 — developer → developer (T-B6 to T-B8)
**Feature:** F-007 Expense management  **Stage result:** DONE (backend of slice B; the screens follow)
**Plan status set to:** In development
**Branch:** `feature/F-007-expense-management`  **Last code commit:** `7eeddc7 F-007: dev — T-B5 permission matrix, isolation, audit and log content of expenses`  **Pushed:** yes

### What I did
- T-B1 to T-B5, one commit each: V22, `com.hsp.expense` with E1 to E5, E8, E11 to E13, four permissions, six audit actions, eight error codes in three languages, generated contract (`openapi.json`, `schema.d.ts`).
- Full backend suite: 2,165 tests, 0 failed, 1 skipped (old, F-002). Format, lint and types green. CI 51386764196 green in all three jobs.
- Found the NULL gap of V21 in V22 too: two CHECKs let in a rejected or cancelled expense without a reason; corrected in the migration.

### Self-verification
- Input items covered: 5 / 5 tasks; AC table with evidence in `03-dev-notes.md` 10.6.
- Plan check: in scope, dependencies done, branch right, status In development.
- Not done: every screen (T-B6 to T-B8), slice C, T-END.

### Instructions for developer (T-B6 to T-B8)
1. Read: `03-dev-notes.md` section 10, first 10.4 and 10.5; design 3, 6, 9.4.
2. Do: T-B6 (shared), T-B7 (web), T-B8 (mobile), one commit each.
3. Reuse: the generated types; `FileUpload`, `saveDownload`, `newRequestKey`, `CancelBillsDialog`, `ListPage`, `ListScreen`.
4. Watch out for: no approval line, banner or decision buttons before slice C (E9 and `waitingForMe` do not exist); code points for lengths; own texts for `RATE_LIMITED`, `FILE_TOO_LARGE` and each `reason` of `FILE_REFUSED` at the upload; the 8 new error codes need shared texts; `csp.ts` unchanged, no `blob:` address.

### Open questions / blockers
- None blocking.
- AC-1.9 against BR-16: a vendor such as `=1+1` or `<script>…` is refused (BR-16), description and bill number take it → for business-analyst, for review.
- V22 differs from `design-sql/V22__expenses.sql` by two `IS NOT NULL` → for architect and manager, for review.

## ▶ START NEXT AGENT
| | |
|---|---|
| **Next agent** | `developer` (slice B, screens) |
| **Feature** | F-007 Expense management, folder `docs/features/F-007-expense-management/` |
| **Branch** | `feature/F-007-expense-management` (base `housing_society_1`) |
| **Ready to start?** | ✅ Yes: T-B1 to T-B5 are committed and pushed, CI 51386764196 is green on the last code push |
| **Command** | `/next-step F-007` (→ developer, T-B6 to T-B8) |
| **Waiting on you** | Nothing blocks. For review: Q1 to Q19 (requirements 10) and the deviations in `03-dev-notes.md` sections 6 and 10.4 |

**Copy-paste prompt:**
> Use the **developer** agent for **F-007 Expense management** (`docs/features/F-007-expense-management/`), **rest of slice B only: T-B6 to T-B8 (shared, web, mobile)**.
> 1. Read first: `CLAUDE.md` → `01-requirements.md` → `02-design.md` (all; sections 3, 6, 9 closely) → `03-dev-notes.md` (section 10, first 10.4 and 10.5) → `docs/FEATURE_REGISTRY.md` → the latest note in `HANDOFF.md` (developer → developer).
> 2. Work on branch `feature/F-007-expense-management` (`git switch feature/F-007-expense-management`). Never commit to `housing_society_1`.
> 3. Check before starting: the working tree is clean, `7eeddc7` (T-B5) is on the branch and CI is green on it. If any is false, stop and report BLOCKED.
> 4. Your task: build T-B6, T-B7 and T-B8 of design 9.1, one commit per task with its named tests green → deliver the code and an extended `03-dev-notes.md`, committed and pushed on the feature branch. Slice C (T-C1 to T-C4) and T-END follow in later runs.
> 5. Focus on: US-1 to US-4 and US-7 on the screens, AC-3.6, AC-9.9, B-041. Reuse: `ListPage`, `ListScreen`, `DetailsList`, `CancelBillsDialog`, `saveDownload`, `newRequestKey`, `FileUpload`, the generated types in `packages/shared/api/schema.d.ts`. Watch out: `web/src/lib/csp.ts` must not change and no `blob:` address; E9 (approval setting) and `waitingForMe`, `allowed.decide`, `waitingFor` do not exist before slice C; lengths are counted in code points; the texts of `RATE_LIMITED` and `FILE_TOO_LARGE` need their own words on the upload.
> 6. Finish with `plan-check`, `handoff` and your own ▶ START NEXT AGENT block.

---
## 2026-12-23 23:57 — developer → developer (slice C and T-END)
**Feature:** F-007 Expense management  **Stage result:** DONE (slice B complete; slice C and T-END follow)
**Plan status set to:** In development
**Branch:** `feature/F-007-expense-management`  **Last code commit:** `a968b09 F-007: dev — T-B8 mobile expenses list and details, shared files deleted after sharing`  **Pushed:** yes

### What I did
- T-B6 `d240cba` (shared), T-B7 `c239fa6` (web S-45 to S-48), T-B8 `a968b09` (mobile S-45, S-47, clean-up of shared files).
- shared 658, web 390, mobile 240 tests green; backend `ExpenseRulesTest` 21 green; lint, types, format, web production build green; CI 51403626327 backend, frontend and e2e (104 tests) green.
- Tried the web screens in Chrome on a separate stack, 1280 and 390 px, en, hi, mr.

### Self-verification
- Input items covered: 3 / 3 tasks; AC table with evidence in `03-dev-notes.md` 11.5.
- Plan check: in scope, dependencies done, branch right, status In development.
- Not done: slice C, T-END. Not tried: a real phone.

### Instructions for developer (slice C and T-END)
1. Read: `03-dev-notes.md` 10.4, 10.5, 11.3, 11.4; design 3, 5.3, 6, 8.
2. Do: T-C1 to T-C4, then T-END with the Playwright flow of design 9.1.
3. Reuse: see the prompt below; the details screens take their buttons from `allowed`.
4. Watch out for: left out on purpose until now: the approval line of S-46 (AC-1.1), the banner of S-45, S-49, Approve and Reject on web and phone, `notificationTarget` for `EXPENSE`.

### Open questions / blockers
- None blocking.
- B-041: built by T-B8 → for manager, to confirm; the phone check stays with DC-9 / DC-12. Watch on Android whether the copy is deleted too early (11.4).
- Until T-B8, "Download receipt" and "Download PDF" very likely failed on a real phone (11.3, item 8; read in the source) → for manager, to weigh in the phone check.
- Still open from slice B backend: AC-1.9 against BR-16 (business-analyst), V22 against `design-sql` (architect, manager).

## ▶ START NEXT AGENT
| | |
|---|---|
| **Next agent** | `developer` (slice C and T-END) |
| **Feature** | F-007 Expense management, folder `docs/features/F-007-expense-management/` |
| **Branch** | `feature/F-007-expense-management` (base `housing_society_1`) |
| **Ready to start?** | ✅ Yes: slices A and B are committed and pushed, CI 51403626327 is green on the last code push |
| **Command** | `/next-step F-007` (→ developer, T-C1 to T-C4 and T-END) |
| **Waiting on you** | Nothing blocks. For review: Q1 to Q19 (requirements 10) and the deviations in `03-dev-notes.md` sections 6, 10.4 and 11.3 |

**Copy-paste prompt:**
> Use the **developer** agent for **F-007 Expense management** (`docs/features/F-007-expense-management/`), **slice C (T-C1 to T-C4: approval and notifications) and T-END**.
> 1. Read first: `CLAUDE.md` → `01-requirements.md` → `02-design.md` (all; sections 3, 5.3, 6, 8, 9 closely) → `03-dev-notes.md` (first 10.4, 10.5, 11.3 and 11.4) → `docs/FEATURE_REGISTRY.md` → the latest note in `HANDOFF.md` (developer → developer).
> 2. Work on branch `feature/F-007-expense-management` (`git switch feature/F-007-expense-management`). Never commit to `housing_society_1`.
> 3. Check before starting: the working tree is clean, `a968b09` (T-B8) is on the branch and CI is green on it. If any is false, stop and report BLOCKED.
> 4. Your task: build T-C1 to T-C4 and T-END of design 9.1, one commit per task with its named tests green → deliver the code and an extended `03-dev-notes.md`, committed and pushed on the feature branch.
> 5. Focus on: US-5, US-6, US-8, the open parts of AC-1.1, 4.2, 4.3 and 9.9. Reuse: `ExpenseStatusPolicy`, `ExpenseLock`, `CancelBillsDialog` with `reasonSchema` for the rejection, `ConfirmDialog`, `useListState` with `base`, `expenseReasonSchema`, `COUNTED_FILTER`. Watch out: nobody decides on what he sent (BR-4); approve and reject send the version that was seen (AC-6.4); run `pnpm api:sync` after the new endpoints; `csp.ts` unchanged.
> 6. Finish with `plan-check`, `handoff` and your own ▶ START NEXT AGENT block (next: tester).

---
## 2026-12-24 01:09 — developer → tester
**Feature:** F-007 Expense management  **Stage result:** DONE
**Plan status set to:** Dev done
**Branch:** `feature/F-007-expense-management`  **Last code commit:** `9f3e7cd F-007: dev — T-END browser flow of expenses, screenshots, registry`  **Pushed:** yes

### What I did
- T-C1 `ae94dd5` (setting, S-49), T-C2 `dc898c5` (approve, reject), T-C3 `ec04e3a` (messages), T-C4 `40138b5` (web and phone), T-END `9f3e7cd` (browser flow, 68 screenshots, registry).
- Tests green: backend 2,206 of 2,207 (1 old skipped) and 10 timing, shared 661, web 409, mobile 246, `expenses.spec.ts`; CI 51419185738.

### Self-verification
- Input items covered: 21 / 21 tasks; 76 / 77 ACs ✅ (`03-dev-notes.md` 12.5).
- ⚠️ AC-1.9: a vendor that begins with `<` or `=` is refused, because BR-16 asks for a letter or digit.
- Plan check: in scope, dependency F-003 done, branch right, status Dev done.

### Instructions for tester
1. Read: `03-dev-notes.md` section 12 first; 12.2 says how to run it and who can log in.
2. Do: test the 77 ACs on your own stack; check the deviations in 12.4 against the requirements.
3. Reuse: `ExpenseApiSupport`, `NotificationTestSupport`, `TestPhotos`, `web/e2e/expenses.spec.ts`.
4. Watch out for, least sure first: the phone screens (Jest only, never on a device); messages when an expense is rejected and sent again quickly (12.4, limitations); a page that reads again behind an open dialog; real camera photos.

### Open questions / blockers
- None blocking.
- AC-1.9 against BR-16 → for business-analyst.
- V21 and V22 have more `IS NOT NULL` than `design-sql/` → for architect and manager, for review.
- B-041 built by T-B8, to confirm; on Android the shared copy may be deleted too early (DC-9, DC-12); until T-B8 "Download receipt" very likely failed on a real phone → for manager.

## ▶ START NEXT AGENT
| | |
|---|---|
| **Next agent** | `tester` |
| **Feature** | F-007 Expense management, folder `docs/features/F-007-expense-management/` |
| **Branch** | `feature/F-007-expense-management` (base `housing_society_1`) |
| **Ready to start?** | ✅ Yes: all tasks are committed and pushed, `03-dev-notes.md` is complete, status Dev done, CI 51419185738 is green on the last code push `9f3e7cd` |
| **Command** | `/next-step F-007` (→ tester) |
| **Waiting on you** | Nothing blocks. For review: Q1 to Q19 (requirements 10) and the deviations in `03-dev-notes.md` 12.4 |

**Copy-paste prompt:**
> Use the **tester** agent for **F-007 Expense management** (`docs/features/F-007-expense-management/`).
> 1. Read first: `CLAUDE.md` → `01-requirements.md` → `02-design.md` (sections 3, 5.3, 8, 9) → `03-dev-notes.md` (first section 12) → the latest note in `HANDOFF.md` (developer → tester).
> 2. Work on branch `feature/F-007-expense-management` (`git switch feature/F-007-expense-management`). Never commit to `housing_society_1`.
> 3. Check before starting: the working tree is clean, `9f3e7cd` (T-END) is on the branch, CI is green on it, status is Dev done. If any is false, stop and report BLOCKED.
> 4. Your task: test all 77 acceptance criteria independently → deliver `04-test-report.md`, committed and pushed on the feature branch.
> 5. Focus on: nobody decides on what he sent (BR-4), the version that was seen (AC-6.4), two people at once (AC-4.7, 6.5), status after a change when the setting is On (AC-4.2, 4.3), who gets which message (US-8), files (US-2), exact sums (US-7). Reuse: `ExpenseApiSupport`, `NotificationTestSupport`, `TestPhotos`, `web/e2e/expenses.spec.ts`. Watch out: use your own stack on other ports, never the product owner's (8080, 3000, 5432, 9000, 1025, 8025); run the front-end suites one after the other, not next to the backend timing classes; AC-1.9 disagrees with BR-16 for a vendor beginning with `<` or `=`.
> 6. Finish with `plan-check`, `handoff` and your own ▶ START NEXT AGENT block.

---
## 2026-12-24 02:12 — tester → security-tester
**Feature:** F-007 Expense management  **Stage result:** DONE WITH ISSUES
**Plan status set to:** Testing done
**Branch:** `feature/F-007-expense-management`  **Last code commit:** `2c2810d F-007: test — random history, four people at once, texts, files and access; two browser tests of failures`  **Pushed:** yes

### What I did
- Tested all 77 ACs on my own stack: 72 pass, 5 partial, 0 fail. Verdict **PASS WITH MINOR ISSUES** (`04-test-report.md`).
- Added `ExpenseTesterIT` (13 tests) and `web/e2e/expenses-tester.spec.ts` (2 browser tests).
- Green: backend 2,217 different tests (1 old one skipped), shared 661, web 409, mobile 246, Playwright 107; CI 51427039929 on `2c2810d`. The first run of shared and mobile was red here and green when repeated (report, section 4).

### Self-verification
- Input items covered: 77 / 77 (report, section 1).
- ⚠️ AC-4.5, 6.3: **BUG-1** (Minor), a reason padded with no-break spaces passes.
- ⚠️ AC-1.8, 2.12: **BUG-2** (Minor), after a failed upload "Save" saves the expense without its bill.
- ⚠️ AC-1.9: **BUG-3** (Minor), a vendor beginning with `<` or `=` is refused, as BR-16 asks.
- Plan check: in scope, dependency F-003 done, branch right, status Testing done.

### Instructions for security-tester
1. Read: `01-requirements.md` (4a, US-2, US-9) → `02-design.md` (3, 5.3, 8, 10.2) → `03-dev-notes.md` (section 12) → `04-test-report.md`.
2. Do: test uploads and downloads, roles, isolation between societies, approval, notifications, logs and start-up settings.
3. Reuse: `ExpenseTesterIT`, `ExpenseApiSupport`, `TestPhotos`, `ExpensePermissionMatrixIT`, `ExpenseIsolationIT`.
4. Watch out for: three 50-megapixel uploads at once were **not** tried by me (design 10.2); BR-4 has two guards (service and database), test them apart; description and bill number store `=1+1`, which matters for the export of F-012; O-3 of the report (one Society Admin can switch the approval Off and save his own waiting expense, as AC-5.5 allows).

### Open questions / blockers
- None blocking.
- BUG-1, BUG-2 → for manager (backlog and phase). BUG-3 → for business-analyst: I recommend correcting AC-1.9 and keeping BR-16.
- DC-12 (real phone) is open → for manager, B-007.

## ▶ START NEXT AGENT
| | |
|---|---|
| **Next agent** | `security-tester` |
| **Feature** | F-007 Expense management, folder `docs/features/F-007-expense-management/` |
| **Branch** | `feature/F-007-expense-management` (base `housing_society_1`) |
| **Ready to start?** | ✅ Yes: `04-test-report.md` is done (PASS WITH MINOR ISSUES), status Testing done, CI 51427039929 is green on the last code push `2c2810d` |
| **Command** | `/next-step F-007` (→ security-tester) |
| **Waiting on you** | Nothing blocks. For review: Q1 to Q19 (requirements 10) and O-3 of the test report |

**Copy-paste prompt:**
> Use the **security-tester** agent for **F-007 Expense management** (`docs/features/F-007-expense-management/`).
> 1. Read first: `CLAUDE.md` → `01-requirements.md` → `02-design.md` (sections 3, 5.3, 8, 10.2) → `03-dev-notes.md` (section 12) → `04-test-report.md` → the latest note in `HANDOFF.md` (tester → security-tester, 2026-12-24 02:12).
> 2. Work on branch `feature/F-007-expense-management` (`git switch feature/F-007-expense-management`). Never commit to `housing_society_1`.
> 3. Check before starting: the working tree is clean, `04-test-report.md` exists, status is Testing done, CI is green on `2c2810d`. If any is false, stop and report BLOCKED.
> 4. Your task: security test of the expenses, the file storage and the approval → deliver `05-security-report.md`, committed and pushed on the feature branch.
> 5. Focus on: uploads (three 50-megapixel pictures at once, harmful files, metadata), who may open a file, isolation between societies, nobody decides on what he sent (BR-4), roles, message and log content, start-up settings of the storage. Reuse: `ExpenseTesterIT`, `ExpenseApiSupport`, `TestPhotos`, `ExpensePermissionMatrixIT`. Watch out: use your own stack on other ports, never the product owner's (8080, 3000, 5432, 9000, 1025, 8025); BUG-1 to BUG-3 are known and Minor.
> 6. Finish with `plan-check`, `handoff` and your own ▶ START NEXT AGENT block.

---
## 2026-12-24 03:30 — security-tester → manager
**Feature:** F-007 Expense management  **Stage result:** DONE WITH ISSUES
**Plan status set to:** Security done
**Branch:** `feature/F-007-expense-management`  **Last code commit:** `2c2810d` (I pushed only docs)  **Pushed:** yes

### What I did
- Security test of uploads, download, approval, isolation, settings, start-up and the AWS SDK on my own throwaway stack (own containers, isolated network, own ports; a memory limit on the backend for the load checks). Verdict **PASS WITH RISKS**: 0 Critical/High, 1 Medium (SEC-1), 1 Low (SEC-2). `05-security-report.md`.
- Ran: cross-society and owner-match IDOR (all 404/403), BR-4 in service (409) and DB (check constraint blocks a direct UPDATE), download headers + server-made name (XSS name dropped), PDF stored verbatim + download-only, decompression bombs (zTXt/iCCP 2 GB, 16-bit PNG) bounded, 16 KB body limit (B-051 does **not** recur: 40,000 null `fileIds` → 413 in 0.01 s), no PII in logs, strict start-up guard refuses local/non-https storage keys (AC-9.8), purge narrow function refuses < 1 h, app role has no DELETE on `stored_file`, AWS SDK 2.61.6 (Netty/Apache excluded) no OSV advisory (method validated with log4j 2.14.1).

### Self-verification
- Checklist items 1–11 covered (6 N/A payments). Reused `ExpensePermissionMatrixIT`, `ExpenseIsolationIT`, `FileStorageIsolationIT`, `ExpenseTesterIT`, `TestPhotos`.
- ⚠️ **SEC-1 (Medium):** a committee user can OOM-kill the backend with a few small 4:4:4 ~50 MP progressive JPEGs (~330 MB native/decode, ~660 MB for two; README's ~300 MB undercounts it; scan count unbounded = 43 s CPU). Does not block (committee-gated, `max-concurrent`/sizing mitigate); **becomes High before F-009 resident uploads**.
- ⚠️ **SEC-2 (Low):** O-3 — one Society Admin alone can switch approval Off and record his own waiting expense (AC-5.5 as written, audited). Product decision.
- Added no test (existing IT classes already prove the access rules; SEC-1 is a sizing/limit fix for the developer, to ship with its own regression test).

### Instructions for manager
1. Read: `05-security-report.md` (SEC-1 section 2.1 has the measured numbers), then `04-test-report.md` and this note.
2. Do: rate SEC-1 and set its phase (with B-051, or Phase 2); it must be fixed before F-009. Rule on SEC-2/O-3 (Q2). Plan BUG-1/BUG-2 (backlog), BUG-3 (AC-1.9 vs BR-16 → BA), DC-12 (B-007). Then sign off and open the PR.
3. Watch out: use your own database/ports; the owner's servers run on 8080/3000/5432/9000/1025/8025.

### Open questions / blockers
- SEC-1 rating/phase → for manager (and forward risk for F-009). SEC-2/O-3 → for product owner (Q2).
- None blocking the sign-off.

## ▶ START NEXT AGENT
| | |
|---|---|
| **Next agent** | `manager` |
| **Feature** | F-007 Expense management, folder `docs/features/F-007-expense-management/` |
| **Branch** | `feature/F-007-expense-management` (base `housing_society_1`) |
| **Ready to start?** | ✅ Yes: `05-security-report.md` done (PASS WITH RISKS, no Critical/High), status Security done, pushed |
| **Command** | `/next-step F-007` |
| **Waiting on you** | Nothing blocks. SEC-1 rating/phase; SEC-2/O-3 (Q2); BUG-1/BUG-2 backlog; BUG-3 → BA; DC-12 → B-007 |

**Copy-paste prompt:**
> Use the **manager** agent for **F-007 Expense management** (`docs/features/F-007-expense-management/`).
> 1. Read first: `CLAUDE.md` → `01-requirements.md` → `02-design.md` → `03-dev-notes.md` → `04-test-report.md` → `05-security-report.md` → the latest note in `HANDOFF.md` (security-tester → manager).
> 2. Work on branch `feature/F-007-expense-management` (`git switch feature/F-007-expense-management`). Never commit to `housing_society_1`.
> 3. Check before starting: `05-security-report.md` has no Critical or High finding and the plan status of F-007 is Security done. If any is false, stop and report BLOCKED.
> 4. Your task: final review and sign-off of F-007 → deliver `06-manager-review.md`, committed and pushed; if signed off, the pull request to `housing_society_1`.
> 5. Focus on: rate SEC-1 (Medium; becomes High before F-009) and plan its fix; rule on SEC-2/O-3 (Q2); plan BUG-1/BUG-2, BUG-3 (→ BA), DC-12 (→ B-007). Watch out: your own database and ports.
> 6. Finish with `plan-check`, `handoff` and your own ▶ START NEXT AGENT block.

---
## 2026-12-24 03:05 — manager → product owner (then business-analyst for F-008)
**Feature:** F-007 Expense management  **Stage result:** DONE (signed off)
**Plan status set to:** Done
**Branch:** `feature/F-007-expense-management`  **Last commit:** `0a8be09` F-007: manager — 06-manager-review.md (this note comes in the commit after it)  **Pushed:** yes

### What I did
- Final review: `06-manager-review.md`. 72 of 77 ACs pass, 5 partial (Minor), 0 fail; nothing blocks (ADR-008).
- Ran the feature's own tests in separate copies: backend 611, shared 190, web 171, mobile 105, 0 failed. The first mobile run had one time limit in an older test; the repeat was green without a change.
- Measured SEC-1 again: Medium confirmed, **not fixed**. B-056, first developer task of F-008, in any case before F-009.
- Added B-056 to B-060, moved B-051 forward to F-008, added DC-12 to B-007, extended the rows F-008, F-009, F-012 and the Phase 1 phase-end checks.
- Opened pull request #24 to `housing_society_1`.

### Self-verification
- All five stages checked against their input; all deviations ruled on (review 4.4).
- Not passed: DC-9 to DC-12 (phone), real push, real AWS S3. B-041 stays open until the phone check.
- Plan check: F-007 in scope, dependency F-003 Done, branch right, status Done.

### Instructions for the product owner
1. Merge pull request #24.
2. Decide B-060, and review the defaults Q1 to Q19 (review section 6).

### Instructions for the business-analyst (F-008)
1. Read: the files in the prompt below.
2. Do: write the requirements of F-008, with B-056, B-051 and B-058 as the first story.
3. Reuse: `FileStorageService`, `useFileUploads`, `AuthImage`, `NotificationService`.
4. Watch out for: residents open stored files for the first time in F-008.

### Open questions / blockers
- Merge, B-060, B-052, defaults of F-006 and F-007 → for product owner.

## ▶ START NEXT AGENT
| | |
|---|---|
| **Next agent** | **You, the product owner** (review and merge pull request #24), then `business-analyst` for F-008 |
| **Feature** | F-008 Notices & news, folder `docs/features/F-008-notices-news/` (the BA creates it) |
| **Branch** | `feature/F-008-notices-news` (base `housing_society_1`) |
| **Ready to start?** | ❌ No: waiting on you to merge pull request #24, so that F-008 starts from a main branch with the file storage and migrations V21 and V22 |
| **Command** | After the merge: `/feature F-008` (→ business-analyst) |
| **Waiting on you** | 1. Merge https://github.com/surajmane24/housing_society_project/pull/24. 2. B-060: one Society Admin can switch the approval off and save his own waiting expense. Recommended: keep it, and send a message to all other Admins and Treasurers when the switch is changed. 3. Review the defaults of F-007 (Q1 to Q19, first Q1 to Q5 and Q14) and of F-006 (Q1 to Q13, first Q5 and Q6). 4. B-052 of F-006 is still open. Points 2 to 4 do not block the merge; they are needed before the Phase 1 sign-off |

**Copy-paste prompt (after the merge):**
> Use the **business-analyst** agent for **F-008 Notices & news** (Phase 1).
> 1. Read first: `CLAUDE.md` → `docs/PROJECT_PLAN.md` (rows F-008, F-009, F-011, backlog B-051, B-056, B-058, Phase 1 phase-end checks) → `docs/FEATURE_REGISTRY.md` → `docs/decisions/ADR-017-file-storage.md` → `docs/features/F-010-notification-service/01-requirements.md` (section 1a, row F-008) → `docs/features/F-007-expense-management/06-manager-review.md` → the latest note in `docs/features/F-007-expense-management/HANDOFF.md` (manager → product owner, 2026-12-24).
> 2. Run `git fetch origin`, then `git switch -c feature/F-008-notices-news origin/housing_society_1`. Never commit to `housing_society_1`.
> 3. Check before starting: pull request #24 is merged, F-007 is Done and F-008 is Not started in the plan, F-003 and F-010 are Done, the working tree is clean. If any is false, stop and report BLOCKED.
> 4. Your task: write the requirements of F-008 → deliver `docs/features/F-008-notices-news/01-requirements.md`, committed and pushed on the feature branch.
> 5. Focus on: notices and news with text, pictures and PDF, categories, pin and expiry, read receipts, news feed for residents; and the carry-over B-056, B-051 and B-058 as the first story (first developer task, with a security re-check). Reuse: `FileStorageService`, `useFileUploads`, `AuthImage`, `NotificationService` (`NOTICE_PUBLISHED`, `NOTICE_URGENT`), `ListPage`, `ListScreen`. Watch out: for the first time residents open stored files, so say exactly who may see which notice; a PDF is stored as it came, without a virus scan; residents upload nothing in F-008; give every open question a default.
> 6. Finish with `plan-check`, `handoff` and your own ▶ START NEXT AGENT block.
