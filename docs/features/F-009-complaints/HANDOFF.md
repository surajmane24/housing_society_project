# Handoff log — F-009 Complaints / helpdesk

---
## 2026-12-25 (time not recorded: the agent has no clock) — business-analyst → architect
**Feature:** F-009 Complaints / helpdesk  **Stage result:** DONE
**Plan status set to:** Requirements done
**Branch:** `feature/F-009-complaints`  **Last commit:** `61cd22c Merge pull request #26 from surajmane24/feature/F-008-notices-news` (the base; this stage is not committed yet)  **Pushed:** no (the business analyst has no shell; the coordinator commits and pushes `F-009: requirements — 01-requirements.md`)

### What I did
- Wrote `01-requirements.md`: **17 stories, 175 ACs**, 22 business rules, the table of categories and target times, the permission table for six roles, 30 edge cases, 11 non-functional needs, 24 product-owner questions, 15 design questions, 11 constraints, 12 traps.
- US-1 is the carry-over, in the order of the plan: B-063 (refused pictures count, before decoding), B-054 (page numbers answer 400 in every list), B-066 (refuse to start without `MALLOC_ARENA_MAX=2`), B-068 (a failed file stays in the list), B-070 (release notes, load test tool). All before any upload address for complaints (AC-1.17).
- US-17 is the 120-minute load test with uploads to three addresses, the complaint address as residents, with the marks P1 to P6, before the handoff to the tester.
- Product owner's instruction followed: every question has its default applied and is marked "Default applied (product owner to review)". None is approved. None blocks; none is without a safe default.
- Reuse check done (requirements section 11): no complaint code exists; the phone has no photo library.
- Plan: status of F-009 set to Requirements done; one risk line added.

### Self-verification
- Input items covered: all points of the plan row, the six entry conditions and the eleven points of the task (requirements section 12, traceability table).
- Partial or not done: none in the requirements. Not checked by me: the state of git and CI (no shell); the inside of `FilePolicy`, `FileStorageService.upload` and the notification worker (read from the registry and the ADRs, not from the code).

### Instructions for architect
1. Read: `01-requirements.md` (all; sections 4, 4a, 7, 10, 13 closely) → plan row F-009 with its entry conditions and backlog B-054, B-063 to B-070 → ADR-017, ADR-016 → F-008 `02-design.md` (2.2, 5.2, 6.1), `06-manager-review.md` 4.1 to 4.4 and `HANDOFF.md` note of 2026-12-24 14:13 (marks, fallback, stop rule) → F-010 `02-design.md` 2.3 and R-6a.
2. Do: `02-design.md` with an AC → task → test table for all 175 ACs. First tasks: US-1 in the order B-063, B-054, B-066, B-068, B-070. A task for the load test (US-17) before the handoff to the tester. Answer D-1 to D-15. Write the dated ADR-017 amendment (phone photo, upload tries counted before decoding, refuse to start) and, if the held push needs it, an ADR-016 amendment.
3. Reuse: `FileStorageService` with an own policy (JPEG and PNG only), `UploadBytes.read`, `useFileUploads`, `StoredFile`, `AuthImage`, `NotificationService` with `societyRoles` and a `NotificationAudience`, `NotificationSourceGate`, `NotificationReadState.markRead`, the job pattern of `DuesReminderJob`, `ListPage`, `ListScreen`, `SearchText`, `RequestKeys`, `AuditLog`, `RlsInventoryIT`, `AbstractPermissionMatrixIT`, `NoticeApiSupport` as the model for test data.
4. Watch out for:
   - **Key business rules:** only the raiser and the handlers (Society Admin, Committee member) see a complaint; nobody else of the flat, no Treasurer (BR-4). Two views made on the server (BR-5). The committee resolves, the resident closes or HSP closes after 7 days; Closed is final (BR-6). Assignee is a committee person; staff do not exist (BR-12). Photos JPEG and PNG only, never PDF (BR-10). No text, name or flat in any message (BR-16).
   - **Riskiest parts:** the visibility rule and the resident view (US-5, AC-4.4); residents uploading for the first time (US-1, US-3, US-17); the phone photo library, which cannot be tried on a device now (AC-3.5 to AC-3.7, DC-14); the held push checked per person, which changes F-010 (AC-14.9, D-3); day and hour rules in Asia/Kolkata (US-13); texts really deleted while the history stays (US-11).
   - `NotificationSourceGate` asks per Source, not per person. `NumberSeries` sits behind the billing lock: do not use it. The Committee member has no right to see mobile numbers: no number on any complaint screen.
   - Where F-009 differs from the F-010 table and older documents: requirements section 13, "Differences". The sixth type `COMPLAINT_OVERDUE_SUMMARY` and "no e-mail" are choices of these requirements.
   - A new phone library is a stack addition: name it in the ADR and tell the Manager (golden rule 7).

### Open questions / blockers
- None blocks.
- Q1 to Q24 (requirements section 10), defaults applied, not approved → product owner. First: Q1 (only the raiser sees a complaint), Q2 (who handles and reads all), Q5 (assign to staff), Q6 (closing and reopening), Q9 (target times), Q16 (photos deleted 12 months after closing).
- DC-14 (phone check of complaints) to be added to B-007 → manager.
- Differences to the F-010 table (requirements section 13) to be noted → manager.
- Commit and push of this stage → coordinator.

Plan check: F-009 in scope ✅, deps F-003 and F-010 Done ✅, branch `feature/F-009-complaints` ✅ (as stated by the coordinator; not checked, no shell), status → Requirements done

## ▶ START NEXT AGENT
| | |
|---|---|
| **Next agent** | `architect` |
| **Feature** | F-009 Complaints / helpdesk, folder `docs/features/F-009-complaints/` |
| **Branch** | `feature/F-009-complaints` (base `housing_society_1`) |
| **Ready to start?** | ✅ Yes: `01-requirements.md` done (17 stories, 175 ACs), status Requirements done, no blocking question. The files are written but not committed: the coordinator commits and pushes them first |
| **Command** | `/next-step F-009` |
| **Waiting on you** | Nothing blocks. Q1 to Q24 have their defaults applied for your review (requirements section 10); look first at Q1, Q2, Q5, Q6, Q9, Q16. None is approved |

**Copy-paste prompt:**
> Use the **architect** agent for **F-009 Complaints / helpdesk** (`docs/features/F-009-complaints/`).
> 1. Read first: `CLAUDE.md` → `docs/features/F-009-complaints/01-requirements.md` (all; sections 4, 4a, 7, 10 and 13 closely) → `docs/PROJECT_PLAN.md` (row F-009 with its six entry conditions; backlog B-054, B-063 to B-070, B-004, B-007; Phase 1 phase-end checks) → `docs/decisions/ADR-017-file-storage.md`, `ADR-016-notification-service.md`, `ADR-012`, `ADR-007` → F-008 `02-design.md` (sections 2.2, 5.2, 6.1), `06-manager-review.md` (4.1 to 4.4) and `HANDOFF.md` (note of 2026-12-24 14:13: marks, fallback, stop rule) → F-010 `02-design.md` (2.3, R-6a) → `docs/FEATURE_REGISTRY.md` → the latest note in `docs/features/F-009-complaints/HANDOFF.md` (business-analyst → architect, 2026-12-25).
> 2. Work on branch `feature/F-009-complaints` (`git switch feature/F-009-complaints`). Never commit to `housing_society_1`.
> 3. Check before starting: `01-requirements.md` exists, is committed, and the plan status of F-009 is Requirements done. If any is false, stop and report BLOCKED.
> 4. Your task: design F-009 on the applied defaults Q1 to Q24 → deliver `02-design.md`, the dated ADR-017 amendment (phone photo, upload tries, refuse to start) and, if the held push needs it, an ADR-016 amendment, committed and pushed on the feature branch.
> 5. Focus on: US-1 to US-17 (175 ACs) with an AC → task → test table; US-1 (B-063, B-054, B-066, B-068, B-070, in this order) as the first developer tasks, before any task that adds an upload address for complaints; the 120-minute load test (US-17) as a task before the handoff to the tester; design questions D-1 to D-15, constraints C-1 to C-11 and the twelve traps of section 13. Reuse: `FileStorageService`, `UploadBytes.read`, `useFileUploads`, `StoredFile`, `AuthImage`, `NotificationService`, `NotificationSourceGate`, `ListPage`, `ListScreen`, `SearchText`, `RequestKeys`, `AuditLog`, `RlsInventoryIT`, `AbstractPermissionMatrixIT`. Watch out: one visibility rule with two views, made on the server (only the raiser and the handlers see a complaint; nobody else of the flat); residents upload JPEG and PNG only, never PDF; the phone has no photo library yet and must shrink before sending; a waiting push is checked per person; no text, name or flat in any message; staff do not exist (F-021), the assignee is a committee person; do not use `NumberSeries` or the billing lock.
> 6. Finish with `plan-check`, `handoff` and your own ▶ START NEXT AGENT block.

---

## architect → developer · 2026-12-25 10:40
**Status:** DONE (design)

### What I did
- `02-design.md`: decisions D-1 to D-15 and C-1 to C-11, API contract (10 resident, 13 handler, 2 upload addresses), data model, backend and front-end design, security design, job and notifications, **34 tasks in 8 slices**, and the table AC → task → test for all 175 criteria.
- ADR-017 amended (C upload tries and one file at a time, D refuse to start, E phone photo libraries), ADR-016 amended (Source gate per person), ADR-012 amended (two narrow functions). `ARCHITECTURE.md` and the plan row updated.
- Draft migrations in `design-sql/` (`V24__upload_attempts.sql`, `V25__complaints.sql`), applied after V1 to V23 on a throw-away PostgreSQL 16.16 and tried with 39 constraint cases, as the application role, and with 50,000 complaints (design 0.3). The container is removed.
- The load test tool is saved from the temporary folder into `design-load-tool/` (sources only; no picture, class, log or result; no secret; the personal path is replaced). T-5 moves it to `tools/load-test/`.
- Q25 to Q29 added to requirements section 10 with their defaults.

### Verification against my input
| Item | Status | Evidence |
|---|---|---|
| D-1 to D-15 settled | ✅ | design 0.1 |
| C-1 to C-11 kept | ✅ | design 0.2 |
| Twelve traps and the analyst's assumptions checked against the code | ✅ | design 0.6 (12 rows) |
| Slice 0 first, in the order B-063, B-054, B-066, B-068, B-070, own commits | ✅ | design 9, T-1 to T-6 |
| Load tool saved, no secret | ✅ | `design-load-tool/`; design 0.3 |
| Security gate for slice 0 decided | ✅ | design 7.5: no separate gate, a hard exit check T-6 |
| ADR-017 and ADR-016 amendments | ✅ | `docs/decisions/` |
| Draft SQL tried | ✅ | design 0.3 |
| Phone library chosen from the current documentation | ⚠️ | ADR-017 E: looked up through search results, the pages themselves not opened, nothing tried on a device |
| All 175 ACs mapped | ✅ | design 12 (175 rows, counted) |
| B-063 on a running server | ❌ not tried in the design | T-1 and T-6 do it |

### What the next agent must do
**This run: slice 0 only (T-1 to T-6). No complaint code, no upload address for complaints.**
1. T-1 **B-063**: copy `design-sql/V24__upload_attempts.sql` unchanged; `UploadTries` and `UploadTurns` in `com.hsp.common.storage.internal`; the try is the first step of `FileStorageService.upload`, in its own transaction, before anything looks at the bytes (design 5.1). Own commit.
2. T-2 **B-054**: one check in `PageQueryArgumentResolver`; `PageLimitWalkIT` finds every list from the API description and checks that it found all of them; turn `NoticeTesterIT.knownGap_aPageNumberBehindEveryListIsAServerError` round (design 5.2). Own commit.
3. T-3 **B-066**: `MallocArenaCheck` throws while the application is built up, not at "ready" (design 5.3). Own commit.
4. T-4 **B-068**: `useFileUploads.add` keeps failed files; one browser step in the expense and in the notice flow (design 6.1). Own commit.
5. T-5 **B-070**: README release notes for F-007 and F-008; `git mv` the tool to `tools/load-test/`, reading address `/api/v1/me/inbox-items`, no SQL that moves `stored_file.created_at`, a README. Own commit.
6. T-6 **exit check** on a server in your own containers (design 7.5): the scene of AC-1.4, the page overflow at three lists, a strict start without the variable. Write the result, the five commit ids in order and the CI run into `03-dev-notes.md`. **If a check fails, stop and hand to the Manager.**

Then slices 1 to 7 in the order of design 9, one slice per run.

### What to reuse
`FileStorageService`, `AdvisoryLock`, `FilePurgeJob`, `PageQuery` and its resolver, `StartupSettingsGuard.isStrict`, `useFileUploads`; later the table of design 1. New shared pieces: design 2.1.

### Traps
- Design 9, "Traps", 15 points. For slice 0: 1 to 4.
- Do not change `design-sql/` silently: if a draft must change, say so in the dev notes.
- Own containers and ports only. Never ports 8080, 3000, 5432, 9000, 1025, 8025, the containers `hsp-postgres-1`, `hsp-s3-1`, `hsp-mailpit-1`, `backend/target` or `web/.next` of the product owner.

### Open questions / blockers
- None blocks.
- Q1 to Q29, defaults applied, not approved → product owner. New in the design: Q25 (busy tries count), Q26 (Inbox items stay after a move-out), Q27 (removed photos do not count), Q28 (weekly summary only on Monday), Q29 (how days are counted).
- **For the Manager:** (1) stack addition `expo-image-picker` and `expo-image-manipulator` (ADR-017 E); (2) a small change inside `com.hsp.notification`, which is Done (design 2.2, T-19); (3) B-063 brings one more rule than planned: one file of a person at a time (ADR-017 C.4); (4) accepted rest: two accounts together (design 11 R-1); (5) the limit of 100 can tell a raiser that notes exist (design 11 R-8); (6) DC-14 into B-007; (7) no separate security gate for slice 0 (design 7.5): say so if you want one.

Plan check: F-009 in scope ✅, deps F-003 and F-010 Done ✅, branch `feature/F-009-complaints` ✅, status → Design done

## ▶ START NEXT AGENT
| | |
|---|---|
| **Next agent** | `developer` |
| **Feature** | F-009 Complaints / helpdesk, folder `docs/features/F-009-complaints/` |
| **Branch** | `feature/F-009-complaints` (base `housing_society_1`) |
| **Ready to start?** | ✅ Yes: `02-design.md` done, status Design done, committed and pushed; no blocking question |
| **Command** | `/next-step F-009` |
| **Waiting on you** | Nothing blocks. Q1 to Q29 have their defaults applied for your review (requirements section 10; design 0.5 for Q25 to Q29). None is approved |

**Copy-paste prompt:**
> Use the **developer** agent for **F-009 Complaints / helpdesk** (`docs/features/F-009-complaints/`), **slice 0 only (T-1 to T-6)**.
> 1. Read first: `CLAUDE.md` → `docs/features/F-009-complaints/01-requirements.md` (US-1) → `02-design.md` (sections 0, 5.1 to 5.3, 6.1, 7.5, 9 slice 0 and traps 1 to 4) → `docs/decisions/ADR-017-file-storage.md` (amendment 2026-12-25, parts C and D) → `design-sql/V24__upload_attempts.sql` → the latest note in `HANDOFF.md` (architect → developer, 2026-12-25).
> 2. Work on branch `feature/F-009-complaints` (`git switch feature/F-009-complaints`). Never commit to `housing_society_1`.
> 3. Check before starting: `02-design.md` exists and the plan status of F-009 is Design done; the tree is clean. If any is false, stop and report BLOCKED.
> 4. Your task: build the five fixes of US-1 in the order B-063, B-054, B-066, B-068, B-070, each with its own commit, then the exit check T-6 → deliver the code, the tests named in section 9 and the slice 0 part of `03-dev-notes.md`, committed and pushed on the feature branch, CI green.
> 5. Focus on: AC-1.1 to AC-1.19. Reuse: `FileStorageService`, `AdvisoryLock`, `FilePurgeJob`, `PageQueryArgumentResolver`, `MallocArenaCheck`, `useFileUploads`; the draft V24 unchanged; the load tool in `design-load-tool/` moves to `tools/load-test/`. Watch out: count a try before anything looks at the bytes and in its own transaction; no complaint code and no upload address for complaints in this slice; own containers and ports only (never 8080, 3000, 5432, 9000, 1025, 8025 or the `hsp-*` containers); if a check of T-6 fails, stop and hand to the Manager.
> 6. Finish with `plan-check`, `handoff` and your own ▶ START NEXT AGENT block (next: developer, slice 1).

---
## 2026-12-25 11:15 — developer → developer
**Feature:** F-009 Complaints / helpdesk  **Stage result:** DONE (slice 0 of 8)
**Plan status set to:** In development
**Branch:** `feature/F-009-complaints`  **Last commit:** `f2848f5` is the last with code; the commit of this note holds documents only  **Pushed:** yes

### What I did
- T-1 B-063 `3b09e65`, T-2 B-054 `c37c87a` and `f2848f5`, T-3 B-066 `be4748c`, T-4 B-068 `6acfc5c`, T-5 B-070 `44164bb`. Migration V24.
- T-6, exit check on a running server: **all three passed.** 13 of 13 uploads of the second person accepted in three runs, the attacker stopped after exactly 60 tries (about 19 s); page overflow 400 without a stack trace; strict start refused without `MALLOC_ARENA_MAX`.
- Tests: 1,085 unit and 1,611 integration (1 skipped, as before), 850 shared, 514 web, 273 phone, 113 browser. CI 51730605369 green.

### Self-verification
- US-1: 18 of 20 ACs met (`03-dev-notes.md` section 9).
- ⚠️ AC-1.1: a file above 5 MB is refused by the web server before HSP code runs and writes no try. ❌ AC-1.20: the security tester's part, later.

### Instructions for developer (slice 1)
1. Read: `02-design.md` 0 to 5, 7 and 9 slice 1; `design-sql/V25__complaints.sql`; `03-dev-notes.md`.
2. Do: T-7 to T-10, one commit each. No upload address before slice 3.
3. Reuse: the table of design 1; registry.
4. Watch out for:
   - Traps 5 to 7 of design 9.
   - `PageLimitWalkIT` finds new lists by itself. If it reports a list it cannot call, give the walk what the list needs, do not take the list out.
   - A test or browser clean-up that deletes a member must delete `upload_attempt` first.
   - A new table needs its line in `HealthAndFlywayIT`, `RlsInventoryIT` and `GuardRails`.
   - Run the integration tests also without a filter once: `TestNotificationIT` and `TesterSec4IT` count as unit tests.

### Open questions / blockers
- None blocks.
- **For the Manager:** (1) is it accepted that files above 5 MB do not count as tries (AC-1.1)? (2) A complete start in a strict profile cannot be shown before a login code sender for real phones exists; the new check was seen to refuse and to let pass.
- **For the product owner:** Q1 to Q29 (defaults applied, not approved); the Hindi and Marathi texts of `validation.page.max` are drafts.

Plan check: F-009 in scope ✅, deps F-003 and F-010 Done ✅, branch `feature/F-009-complaints` ✅, status → In development

## ▶ START NEXT AGENT
| | |
|---|---|
| **Next agent** | `developer` |
| **Feature** | F-009 Complaints / helpdesk, folder `docs/features/F-009-complaints/` |
| **Branch** | `feature/F-009-complaints` (base `housing_society_1`) |
| **Ready to start?** | ✅ Yes: slice 0 is built, the exit check T-6 passed, CI 51730605369 green, status "In development" |
| **Command** | `/next-step F-009` |
| **Waiting on you** | Nothing blocks. Q1 to Q29 have their defaults applied for your review; none is approved |

**Copy-paste prompt:**
> Use the **developer** agent for **F-009 Complaints / helpdesk** (`docs/features/F-009-complaints/`), **slice 1 only (T-7 to T-10)**.
> 1. Read first: `CLAUDE.md` → `01-requirements.md` → `02-design.md` (sections 0 to 5, 7, 9 slice 1 and traps 5 to 7) → `design-sql/V25__complaints.sql` → `03-dev-notes.md` (slice 0) → the latest note in `HANDOFF.md` (developer → developer, 2026-12-25).
> 2. Work on branch `feature/F-009-complaints` (`git switch feature/F-009-complaints`). Never commit to `housing_society_1`.
> 3. Check before starting: `03-dev-notes.md` section 6 says PASS three times, the plan status of F-009 is "In development", the tree is clean. If any is false, stop and report BLOCKED.
> 4. Your task: build T-7 to T-10, one commit per task → code, the tests named in design 9 and the slice 1 part of `03-dev-notes.md`, committed and pushed, CI green.
> 5. Focus on: the visibility rule (US-5), tests first. Reuse: `PageQuery`, `AdvisoryLock`, the table of design 1. Watch out: never build a resident answer from the full timeline; person lock before the complaint row; no upload address before slice 3; own containers and ports only.
> 6. Finish with `plan-check`, `handoff` and your own ▶ START NEXT AGENT block (next: developer, slice 2).

---
## 2026-12-25 12:21 — developer → developer
**Feature:** F-009 Complaints / helpdesk  **Stage result:** DONE (slice 1 of 8)
**Plan status set to:** In development
**Branch:** `feature/F-009-complaints`  **Last commit:** `3a17918` is the last with code; the commit of this note holds documents only  **Pushed:** yes

### What I did
- T-7 `9b8fde7` (V25, entities, permissions, error codes), T-8 `10dec8d` (pure rules), T-9 `e47b66f` (visibility, two views, lists, details), T-10 `3a17918` (raise a complaint).
- Residents with a flat can raise a complaint and read their own; Society Admin and Committee member read all. API only: no steps, messages, photos or screens yet.
- Tests: 1,362 unit and 1,663 integration (1 skipped, as before), 850 shared, 514 web, 273 phone, 113 browser. CI 51738056871 green.

### Self-verification
- The server part of the slice 1 ACs is met (`03-dev-notes.md` section 18). Marked ⚠️ where photos, messages or screens follow later.

### Instructions for developer (slice 2)
1. Read: `02-design.md` 3, 5.4.2, 5.4.3, 7, 9 slice 2; `03-dev-notes.md` 11 to 19.
2. Do: T-11 to T-15, one commit each.
3. Reuse: registry, module `complaint`. A step starts with `ComplaintVisibility.findForUpdate`.
4. Watch out for:
   - **`stateVersion`:** the raiser gets it, and by the design it also rises with assign, "Work given to" and category. Get an answer before T-11 (section 17).
   - The views are two classes. The resident one cannot reach anything internal; the build stops it.
   - Every new address needs a line in `ComplaintPermissionMatrixIT`; every new resident field one in `ResidentViewShapeTest`.
   - `openapi.json` and `schema.d.ts` must be generated again (section 19).

### Open questions / blockers
- None blocks slice 1.
- **For the architect or Manager:** (1) `stateVersion` as above. (2) The limit of 10 not closed complaints also counts complaints of a flat the person left and cannot see any more: intended? (3) The new code `COMPLAINT_ALREADY_SAVED`.
- **For the product owner:** Q1 to Q29 (defaults applied, not approved); the Hindi and Marathi texts are drafts.

Plan check: F-009 in scope ✅, deps F-003 and F-010 Done ✅, branch `feature/F-009-complaints` ✅, status stays In development

## ▶ START NEXT AGENT
| | |
|---|---|
| **Next agent** | `developer` |
| **Feature** | F-009 Complaints / helpdesk, folder `docs/features/F-009-complaints/` |
| **Branch** | `feature/F-009-complaints` (base `housing_society_1`) |
| **Ready to start?** | ✅ Yes: slice 1 is built, CI 51738056871 green, status "In development" |
| **Command** | `/next-step F-009` |
| **Waiting on you** | Nothing blocks. Q1 to Q29 have their defaults applied for your review; none is approved. For the Manager or architect: the question about `stateVersion` (`03-dev-notes.md` section 17), best answered before T-11 |

**Copy-paste prompt:**
> Use the **developer** agent for **F-009 Complaints / helpdesk** (`docs/features/F-009-complaints/`), **slice 2 only (T-11 to T-15)**.
> 1. Read first: `CLAUDE.md` → `01-requirements.md` (US-6 to US-13) → `02-design.md` (sections 3, 5.4.2, 5.4.3, 7, 9 slice 2 and traps 6 to 9) → `03-dev-notes.md` (sections 11 to 19) → the latest note in `HANDOFF.md` (developer → developer, slice 1).
> 2. Work on branch `feature/F-009-complaints` (`git switch feature/F-009-complaints`). Never commit to `housing_society_1`.
> 3. Check before starting: `com.hsp.complaint` exists with `ComplaintVisibility`, the plan status of F-009 is "In development", the tree is clean. If any is false, stop and report BLOCKED.
> 4. Your task: build T-11 to T-15, one commit per task → code, the tests named in design 9 and the slice 2 part of `03-dev-notes.md`, committed and pushed, CI green.
> 5. Focus on: a hidden step must not show in the resident view (`stateVersion`, ask first), tests first. Reuse: `ComplaintVisibility.findForUpdate`, `ComplaintStatusPolicy`, `ComplaintLock`, `ComplaintRules.require`, `ComplaintApiSupport`. Watch out: person lock before the complaint row; a note changes nothing the raiser gets; no upload address and no messages in this slice; own containers and ports only.
> 6. Finish with `plan-check`, `handoff` and your own ▶ START NEXT AGENT block (next: developer, slice 3).

---
## 2026-12-25 12:35 — architect → developer
**Feature:** F-009 Complaints / helpdesk  **Stage result:** DONE (design amendment, three answers before slice 2)
**Plan status set to:** In development (unchanged)
**Branch:** `feature/F-009-complaints`  **Last commit:** the commit of this note, `F-009: design — amendment 0.7` (documents only; the last code commit is `3a17918`)  **Pushed:** yes

### What I did
- `02-design.md`: new section **0.7** with the answers A-1 to A-3 and a table of everything in the resident answers that was checked for hidden steps; changed and marked "amended 2026-12-25": D-8, R-14, 3.1 to 3.4, 5.4.1, 5.4.2, 5.5, 7.3, 7.6, section 9 (new task **T-10a**, added tests in T-11 to T-15, traps 16 to 20), 11 (R-8, R-12, R-13), 12.
- `01-requirements.md`: **Q30** added to section 10 (default applied, product owner to review), named at AC-15.2.
- **No schema change:** `V25__complaints.sql` and its draft are untouched, there is no V26. No product code, no ADR (no decision of the stack, the schema or the scope changes).

### The three answers
1. **`stateVersion`:** stays for handlers only (H5 to H10). The raiser gets and sends **`statusVersion`**, worked out from status and round, so it says nothing the resident answer does not say already, and it changes exactly when the status changes. A hidden step never refuses a confirm, "not solved" or withdraw; a change of status always does.
2. **Limit of 10:** counts the complaints the person may see now as their raiser. The limit of 5 in 24 hours counts everything. The requirements do not settle it → Q30.
3. **`COMPLAINT_ALREADY_SAVED` (409):** accepted, for every write address; it follows the payment, expense and notice codes.

### Self-verification
- Questions answered: 3 / 3 (design 0.7). Each has a task and a named test: A-1 → T-10a, T-11, T-12 (`ComplaintHiddenStepsIT`, `ComplaintRaiserStepsIT`, `ComplaintStatusPolicyTest`); A-2 → T-10a (`ComplaintLimitsIT`); A-3 → T-10a, T-11, T-13.
- Not tried on a database or a server: this stage wrote documents only. The formula of `statusVersion` was checked by hand against every step of `ComplaintStatusPolicy`; T-10a proves it with a test.
- Other leaks looked for: `lastUpdateAt`, the order of "My complaints", row `updated_at` and `version`, ids, counts, `actions`, the limits, the answers of R5 to R7, the `Idempotency-Key`, waiting for a row. Result in the table of 0.7. Accepted rests: the texts of the limits of 100 and of 15 photos (R-8), and some milliseconds of waiting.

### Instructions for developer (slice 2)
1. Read: `02-design.md` **0.7 first**, then 3, 5.4.2, 5.4.3, 7, 9 slice 2; `03-dev-notes.md` 11 to 19.
2. Do: **T-10a** (the nine points in design 9, own commit), then T-11 to T-15, one commit each.
3. Reuse: `ComplaintVisibility.mine` for the count; `RequestKeys` for the hash; the static helpers of `ResidentComplaintViews` for both views.
4. Watch out for (traps 16 to 20):
   - Raiser steps compare `statusVersion`; handler steps `stateVersion`. Every change of status raises `state_version`, also the raiser's.
   - `last_public_at` moves only where an entry with audience `ALL` is written.
   - The key index is per society: read by key first, answer `COMPLAINT_ALREADY_SAVED`; never let the insert hit the index. The version number is not in the hash.
   - No count, `updatedAt`, row `version` or header from them in a resident answer; no new order of "My complaints".
   - Do not edit `V25__complaints.sql`. If a step seems to need a new column, stop and hand back.

### Open questions / blockers
- None blocks.
- **For the product owner:** Q30 (new), with Q1 to Q29: defaults applied, none approved.
- **For the Manager:** R-8 now also names `COMPLAINT_PHOTO_LIMIT` (slice 3); the deviations 1 and 3 to 8 of `03-dev-notes.md` section 16 were not part of this amendment.

Plan check: F-009 in scope ✅, deps F-003 and F-010 Done ✅, branch `feature/F-009-complaints` ✅, status stays In development

## ▶ START NEXT AGENT
| | |
|---|---|
| **Next agent** | `developer` |
| **Feature** | F-009 Complaints / helpdesk, folder `docs/features/F-009-complaints/` |
| **Branch** | `feature/F-009-complaints` (base `housing_society_1`) |
| **Ready to start?** | ✅ Yes: slice 1 is built (CI 51738056871 green on `3a17918`), the developer's three questions are answered in `02-design.md` section 0.7, committed and pushed; status "In development" |
| **Command** | `/next-step F-009` |
| **Waiting on you** | Nothing blocks. Q1 to Q30 have their defaults applied for your review; none is approved. New is Q30: the limit of 10 complaints that are not closed counts only the complaints the person may still see |

**Copy-paste prompt:**
> Use the **developer** agent for **F-009 Complaints / helpdesk** (`docs/features/F-009-complaints/`), **slice 2 only (T-10a first, then T-11 to T-15)**.
> 1. Read first: `CLAUDE.md` → `01-requirements.md` (US-4 to US-13, Q30) → `02-design.md` (**section 0.7 first**, then 3, 5.4.2, 5.4.3, 7, 9 slice 2 with T-10a, traps 6 to 9 and 16 to 20) → `03-dev-notes.md` (sections 11 to 19) → the latest note in `HANDOFF.md` (architect → developer, 2026-12-25, amendment).
> 2. Work on branch `feature/F-009-complaints` (`git switch feature/F-009-complaints`). Never commit to `housing_society_1`.
> 3. Check before starting: `02-design.md` has section 0.7, `com.hsp.complaint` exists with `ComplaintVisibility`, the plan status of F-009 is "In development", the tree is clean. If any is false, stop and report BLOCKED.
> 4. Your task: T-10a (the nine changes to the slice 1 code, own commit), then T-11 to T-15, one commit per task → code, the tests named in design 9 including those marked "(0.7)", and the slice 2 part of `03-dev-notes.md`, committed and pushed, CI green.
> 5. Focus on: no hidden step may show in a resident answer (`ComplaintHiddenStepsIT`, tests first). Reuse: `ComplaintVisibility.findForUpdate` and `mine`, `ComplaintStatusPolicy`, `ComplaintLock`, `ComplaintRules.require`, `RequestKeys`, `ComplaintApiSupport`. Watch out: raiser steps compare `statusVersion`, handler steps `stateVersion`, and every change of status raises `state_version`; `last_public_at` moves only with an entry the raiser sees; the key is unique in the society, so read by key first and answer `COMPLAINT_ALREADY_SAVED`; person lock before the complaint row; `V25__complaints.sql` is not edited and there is no V26; no upload address and no messages in this slice; own containers and ports only.
> 6. Finish with `plan-check`, `handoff` and your own ▶ START NEXT AGENT block (next: developer, slice 3).

---
## 2026-12-25 16:45 — developer → developer
**Feature:** F-009 Complaints / helpdesk  **Stage result:** DONE for slice 2 (T-10a, T-11 to T-15)
**Plan status set to:** In development (unchanged)
**Branch:** `feature/F-009-complaints`  **Last code commit:** `a6680fe`; after it documents only  **Pushed:** yes

### What I did
- T-10a `807eaee`, T-11 `4fb6829`, T-12 `2117c0e`, T-13 `7c66d2f` and `5e8f573`, T-14 `ad9b8c2` and `4def4d8`, T-15 `2407492` and `a6680fe`; tests that could fail by chance `00eb8fc`, `4335b67`.
- Works through the API: all steps of the committee and of the raiser, comments, replies, internal notes, rating, filters, search, sorting, figures, taking a text away. No migration, no upload address, no message, no screen.
- CI 51772894904 green: 1,364 unit, 1,755 integration, 113 Playwright. Details, timing, failures and deviations: `03-dev-notes.md` sections 20 to 28.

### Self-verification
- Per AC with evidence: `03-dev-notes.md` section 27. Partial by plan: photos (slice 3), messages and automatic closing (slice 4), screens (slices 5 and 6).
- No hidden step shows in an answer to a resident: `ComplaintHiddenStepsIT` compares byte for byte.

### Instructions for developer (slice 3)
1. Read: `02-design.md` 0.7, 5 (U1, U2, R9, R10, H12, H13), 9 slice 3; `03-dev-notes.md` 20 to 28.
2. Do: T-16, T-17, T-18, one commit each.
3. Reuse: `ComplaintSteps.open` for every write on an existing complaint, `ComplaintEntryService`, `ComplaintRemovalService` (add the target `PHOTO`), `FileStorageService`, `UploadBytes.read`, `FileResponses`, `ComplaintApiSupport`.
4. Watch out for:
   - JPEG and PNG only. The photo of an internal note must not show to the raiser anywhere: not in a count, a limit text beyond R-8, a status code or a time. Extend `ComplaintHiddenStepsIT` first.
   - `photoIds` belongs into the request hash of R2, R9 and H11, and into the photo columns of `ComplaintVisibilityTableIT`.
   - Test classes run in another order on CI than here. Use mobile numbers no other test has: `ComplaintTimingIT` has 77 and 78, `ComplaintListIT` 79_0000.
   - A timing class is only proven when it also runs first in a fresh database.

### Open questions / blockers
- None blocks.
- **Architect or Manager:** AC-10.10 says 403 for a note sent by the raiser, design 9 (T-13) says 400 at his own address. Built as designed (400 there, 403 at the handler address).
- **Manager:** a query of `com.hsp.people` was changed for speed (section 25 point 11).
- **Product owner:** Q1 to Q30 have their defaults applied, none is approved. The Hindi and Marathi texts are drafts.

Plan check: F-009 in scope ✅, deps F-003 and F-010 Done ✅, branch `feature/F-009-complaints` ✅, status stays In development

## ▶ START NEXT AGENT
| | |
|---|---|
| **Next agent** | `developer` |
| **Feature** | F-009 Complaints / helpdesk, folder `docs/features/F-009-complaints/` |
| **Branch** | `feature/F-009-complaints` (base `housing_society_1`) |
| **Ready to start?** | ✅ Yes: slice 2 is built and pushed, CI 51772894904 green on `a6680fe`, status "In development" |
| **Command** | `/next-step F-009` |
| **Waiting on you** | Nothing blocks. Q1 to Q30 have their defaults applied for your review; none is approved |

**Copy-paste prompt:**
> Use the **developer** agent for **F-009 Complaints / helpdesk** (`docs/features/F-009-complaints/`), **slice 3 only (T-16 to T-18, photos)**.
> 1. Read first: `CLAUDE.md` → `01-requirements.md` (US-3, US-10, US-11) → `02-design.md` (0.7, 5, 7, 9 slice 3 and the traps) → `03-dev-notes.md` (sections 20 to 28) → the latest note in `HANDOFF.md` (developer → developer, slice 2).
> 2. Work on branch `feature/F-009-complaints` (`git switch feature/F-009-complaints`). Never commit to `housing_society_1`.
> 3. Check before starting: `ComplaintSteps` and `ComplaintRemovalService` exist, the plan status of F-009 is "In development", the tree is clean. If any is false, stop and report BLOCKED.
> 4. Your task: T-16, T-17, T-18, one commit per task → code, the tests named in design 9, and the slice 3 part of `03-dev-notes.md`, committed and pushed, CI green.
> 5. Focus on: a photo of an internal note must not show to the raiser in any way (tests first); JPEG and PNG only; every upload through `UploadBytes.read`. Reuse: `ComplaintSteps.open`, `FileStorageService`, `FileResponses`, `ComplaintApiSupport`. Watch out: no messages (slice 4), no screens, `V25__complaints.sql` is not edited.
> 6. Finish with `plan-check`, `handoff` and your own ▶ START NEXT AGENT block (next: developer, slice 4).

---
## 2026-12-25 17:57 — developer → developer
**Feature:** F-009 Complaints / helpdesk  **Stage result:** DONE for slice 3 (T-16 to T-18)
**Plan status set to:** In development (unchanged)
**Branch:** `feature/F-009-complaints`  **Last code commit:** `548e431`; after it documents only  **Pushed:** yes

### What I did
- T-16 `ff6f428`, T-17 `022e041`, T-18 `548e431`.
- Works through the API: upload (JPEG and PNG) and take back, up to 3 photos on a complaint, 2 on a comment, reply or note, 15 in all; download at both addresses; the author takes his own photo away, a handler any with a reason. No migration, no message, no screen.
- CI 51780845797 green (`548e431`, the last code commit): 1,366 unit, 1,788 integration, 113 Playwright. The next run, 51785029559, with documents only, was red by a rare fault of F-008 (below). Details, failures and deviations: `03-dev-notes.md` sections 29 to 37.

### Self-verification
- Per AC with evidence: `03-dev-notes.md` section 36. Partial by plan: "Open" from the Inbox (slice 4), screens (slices 5 and 6).
- The photo of an internal note: "not found" for the raiser with the same answer as an unknown id, and no byte of his lists and details changes (`ComplaintEntryPhotoIT`, `ComplaintHiddenStepsIT`).

### Instructions for developer (slice 4)
1. Read: `02-design.md` 2.2, 8, 9 slice 4, traps 9 to 13; `03-dev-notes.md` 20 to 37.
2. Do: T-19 alone with green CI, then T-20 to T-23.
3. Reuse: `ComplaintVisibility.viewsOf`, `ComplaintHandlers`, `ComplaintSteps`, `ComplaintPhotos`, `FilePurgeJob` as the pattern for the job.
4. Watch out for:
   - T-22 (retention): `ComplaintPhotos.takeAway` writes no entry and no audit row, but it lowers `photo_count` and needs a member for `attach`. Read design D-12 before reusing it; `RemovedHow` tells why a photo is gone.
   - A note, a photo of a note and its removal send nothing to the raiser. Extend `ComplaintHiddenStepsIT` for the Inbox.
   - `ComplaintLogIT` and `ComplaintAuditIT` are the places for new messages and the closing by HSP.

### Open questions / blockers
- None blocks.
- **Manager (F-008, needs a backlog entry):** who opens a notice in the moment a change of it is being saved can get the old text and still count as a reader of the new one. `NoticeTesterIT.whoReadTheOldTextIsMarkedAlsoAtTheSameMoment` found it once (CI 51785029559, round 13). Cause and a possible fix: section 33. Until then this test can turn a CI run red; do not loosen it.
- **Architect:** the design asks for `hasAnyAuthority` at the two upload addresses, ADR-007 allows exactly one permission. Built with `PROFILE_OWN` plus a check in the service (section 34 point 1). Also: ADR-007 names only the counter for `ComplaintStore`; it inserts the photo rows too.
- **Architect or Manager, from slice 2:** AC-10.10 (403) and design T-13 (400) differ.
- **Product owner:** Q1 to Q30 have their defaults applied, none is approved.

Plan check: F-009 in scope ✅, deps F-003 and F-010 Done ✅, branch `feature/F-009-complaints` ✅, status stays In development

## ▶ START NEXT AGENT
| | |
|---|---|
| **Next agent** | `developer` |
| **Feature** | F-009 Complaints / helpdesk, folder `docs/features/F-009-complaints/` |
| **Branch** | `feature/F-009-complaints` (base `housing_society_1`) |
| **Ready to start?** | ✅ Yes: slice 3 is built and pushed, CI 51780845797 green on `548e431`, status "In development" |
| **Command** | `/next-step F-009` |
| **Waiting on you** | Nothing blocks. Q1 to Q30 have their defaults applied for your review; none is approved |

**Copy-paste prompt:**
> Use the **developer** agent for **F-009 Complaints / helpdesk** (`docs/features/F-009-complaints/`), **slice 4 only (T-19 to T-23, messages, reminders, automatic closing, retention)**.
> 1. Read first: `CLAUDE.md` → `01-requirements.md` (US-9, US-13, US-14, US-15) → `02-design.md` (0.7, 2.2, 8, 9 slice 4, traps 9 to 13 and 16 to 20) → `03-dev-notes.md` (sections 20 to 37) → ADR-016 with its amendment → the latest note in `HANDOFF.md` (developer → developer, slice 3).
> 2. Work on branch `feature/F-009-complaints` (`git switch feature/F-009-complaints`). Never commit to `housing_society_1`.
> 3. Check before starting: `ComplaintPhotos` and `ComplaintSteps` exist, the plan status of F-009 is "In development", the tree is clean. If any is false, stop and report BLOCKED.
> 4. Your task: T-19 alone with its own commit and green CI, then T-20 to T-23, one commit per task → code, the tests named in design 9, and the slice 4 part of `03-dev-notes.md`, committed and pushed, CI green.
> 5. Focus on: no message holds a text, a name, a flat or a hint of an internal note, and a waiting push is checked per person (tests first). Reuse: `ComplaintVisibility.viewsOf`, `ComplaintHandlers`, `ComplaintSteps`, `ComplaintStatusPolicy`, `NotificationService`, the pattern of `FilePurgeJob`, `FileStorageService.attach` with fewer ids. Watch out: `Clock` everywhere, never `now()`; every change of status raises `state_version`; existing notification and notice tests stay unchanged; `V25__complaints.sql` is not edited; no screens.
> 6. Finish with `plan-check`, `handoff` and your own ▶ START NEXT AGENT block (next: developer, slice 5).

---
## 2026-12-25 20:05 — developer → developer
**Feature:** F-009 Complaints / helpdesk  **Stage result:** DONE for slice 4 (T-19 to T-23)
**Plan status set to:** In development (unchanged)
**Branch:** `feature/F-009-complaints`  **Last code commit:** `4755a53`; after it documents only  **Pushed:** yes

### What I did
- T-19 `c8743f2` (alone, CI 51790743553 green), T-20 `0b44607` with fix `04ac85f`, T-21 `fdaad10`, T-22 `077ffcf`, T-23 `55ef12a`, two more tests `4755a53`.
- Works on the server: messages for every event of US-14, closing 7 days after Resolved, three reminders, the weekly summary, photos deleted 12 months after closing, and a waiting push asked per person just before it is sent (B-064). No migration, no change of the API, no screen.
- CI 51798724766 green on `4755a53`. One red run before it (51793111800): my own mistake, section 42.

### Self-verification
- Per AC with evidence: `03-dev-notes.md` section 45. Partial by plan: screens (slices 5 and 6).
- No row of the notification service, no push and no log line holds a text, a name, a flat or a place (`ComplaintMessageContentIT`, three languages).

### Instructions for developer (slice 5)
1. Read: `02-design.md` 6.1 to 6.3, 9 slice 5 and the traps; `03-dev-notes.md` 20 to 46.
2. Do: T-24 to T-27, one commit per task.
3. Already there from slice 4: the Category `COMPLAINTS` and the six types in `packages/shared/constants` with labels in three languages. Nothing else in web or phone.
4. Watch out for:
   - Two Source kinds for "Open": `COMPLAINT` (id = complaint) and `COMPLAINT_LIST` (id = society; leads to the list with "Past target only"). A handler who raised the complaint has two views; decide by the type of the message or by design 6.
   - The raiser's buttons send `statusVersion`, the handler's `stateVersion` (trap 16).
   - Opening a complaint marks the own Inbox items Read on the server; the screens only have to refresh the unread number.
   - A photo place can be `EXPIRED` now ("Photo deleted 12 months after closing"), and the history has `AUTO_CLOSED` and, for handlers, `PHOTOS_EXPIRED` with `removedCount`, both without an actor.

### Open questions / blockers
- None blocks.
- **Architect:** three points differ from design 8.1 (section 43, points 1 to 3), and ADR-007 needs `ComplaintClockJob` in its list for `runAs`. Still open from slice 3: the permission of the upload address and the sentence about `ComplaintStore` in ADR-007.
- **Manager:** the rare fault of F-008 (`NoticeTesterIT.whoReadTheOldTextIsMarkedAlsoAtTheSameMoment`) still needs a rating; it did not appear in this slice's runs. B-064 can be closed for complaints.
- **Product owner:** Q1 to Q30 have their defaults applied, none is approved. The Hindi and Marathi texts of the messages are drafts (Q22).

Plan check: F-009 in scope ✅, deps F-003 and F-010 Done ✅, branch `feature/F-009-complaints` ✅, status stays In development

## ▶ START NEXT AGENT
| | |
|---|---|
| **Next agent** | `developer` |
| **Feature** | F-009 Complaints / helpdesk, folder `docs/features/F-009-complaints/` |
| **Branch** | `feature/F-009-complaints` (base `housing_society_1`) |
| **Ready to start?** | ✅ Yes: slice 4 is built and pushed, CI 51798724766 green on `4755a53`, status "In development" |
| **Command** | `/next-step F-009` |
| **Waiting on you** | Nothing blocks. Q1 to Q30 have their defaults applied for your review; none is approved |

**Copy-paste prompt:**
> Use the **developer** agent for **F-009 Complaints / helpdesk** (`docs/features/F-009-complaints/`), **slice 5 only (T-24 to T-27, shared code and web)**.
> 1. Read first: `CLAUDE.md` → `01-requirements.md` (US-2 to US-12, US-16) → `02-design.md` (0.7, 3, 6.1 to 6.3, 9 slice 5, traps 16 and 20) → `03-dev-notes.md` (sections 20 to 46) → the latest note in `HANDOFF.md` (developer → developer, slice 4).
> 2. Work on branch `feature/F-009-complaints` (`git switch feature/F-009-complaints`). Never commit to `housing_society_1`.
> 3. Check before starting: `ComplaintClockJob` and `ComplaintSourceGate` exist, the plan status of F-009 is "In development", the tree is clean. If any is false, stop and report BLOCKED.
> 4. Your task: T-24, T-25, T-26, T-27, one commit per task → code, the tests named in design 9, and the slice 5 part of `03-dev-notes.md`, committed and pushed, CI green.
> 5. Focus on: the resident screen takes the resident type only; buttons follow `actions`; every text of a person is shown as characters, never as HTML; 390 px and 1280 px in three languages. Reuse: `useFileUploads`, `ListPage`, `FileUploadList`, `AuthImage`, the notice screens as the pattern. Watch out: API calls only through `packages/shared/api`; the raiser sends `statusVersion`, a handler `stateVersion`; no phone screens (slice 6).
> 6. Finish with `plan-check`, `handoff` and your own ▶ START NEXT AGENT block (next: developer, slice 6).

## 2026-12-25 21:35 — developer → developer
**Feature:** F-009 Complaints / helpdesk  **Stage result:** DONE for slice 5 (T-24 to T-27)
**Plan status set to:** In development (unchanged)
**Branch:** `feature/F-009-complaints`  **Last code commit:** `931591a`; after it documents only  **Pushed:** yes

### What I did
- T-24 `7e24b40`, T-25 `7e1dd22`, T-26 `4c40723`, T-27 `14ec5b1`, name of one test `931591a`.
- Works in the web app: a resident raises a complaint with photos, follows it, comments, confirms or says "not solved", withdraws, rates and takes own photos back; the committee has the list with numbers and filters, assigns, starts, resolves, reopens, changes the category, writes notes and replies, and takes texts and photos away. English, Hindi and Marathi, 390 and 1280 px.
- No change of the server, the API or a migration.
- CI 51808531388 green on `931591a`, with the whole browser suite.

### Self-verification
- Per AC with evidence: `03-dev-notes.md` section 54. Open by plan: every phone part (AC-3.5 to 3.7, slice 6).

### Instructions for developer (slice 6)
1. Read: `02-design.md` 6.4, 9 slice 6 and trap 16; ADR-017 amendment E; `03-dev-notes.md` 47 to 55.
2. Do: T-28 to T-31, one commit per task. T-28 starts with reading the two Expo pages for the installed SDK.
3. Already there for the phone: all calls, hooks, rules, texts and formats in `packages/shared`, `notificationTarget`, `PlainText` / `PlainLine` in `mobile/src/components/text`, and `noHtmlInComplaints.test.ts`.
4. Watch out for:
   - **The phone menu shows "My complaints" and "All complaints" already, without screens** (one shared menu). The routes must exist at the end of T-30.
   - The raiser's calls are `actAsRaiser` with `statusVersion`, the handler's `actAsHandler` with `stateVersion`; the cache keys `my-complaints` and `complaints` stay apart.
   - After "changed by someone else" the web dialog stays open with the text and is blocked until it is opened again; the new version is taken only then.
   - After every sent text the handler's choice goes back to "Internal note". Only the chosen choice has the strong border.
   - Look at the screens yourself: the three layout flaws of the web were found by no test.

### Open questions / blockers
- None blocks.
- **Business analyst / product owner:** AC-4.1 calls the menu item "Complaints", design and web say "My complaints" (section 52, point 1).
- **Architect, still open:** the three points of section 43, `ComplaintClockJob` in ADR-007, and from slice 3 the permission of the upload address and `ComplaintStore` in ADR-007.
- **Manager, still open:** rating of the rare fault `NoticeTesterIT.whoReadTheOldTextIsMarkedAlsoAtTheSameMoment` (F-008). B-068 for complaints is in the web form now.
- **Product owner:** Q1 to Q30 have their defaults applied, none is approved. The Hindi and Marathi texts are drafts (Q22).

Plan check: F-009 in scope ✅, deps F-003 and F-010 Done ✅, branch `feature/F-009-complaints` ✅, status stays In development

## ▶ START NEXT AGENT
| | |
|---|---|
| **Next agent** | `developer` |
| **Feature** | F-009 Complaints / helpdesk, folder `docs/features/F-009-complaints/` |
| **Branch** | `feature/F-009-complaints` (base `housing_society_1`) |
| **Ready to start?** | ✅ Yes: slice 5 is built and pushed, CI 51808531388 green on `931591a`, status "In development" |
| **Command** | `/next-step F-009` |
| **Waiting on you** | Nothing blocks. Q1 to Q30 have their defaults applied for your review; none is approved |

**Copy-paste prompt:**
> Use the **developer** agent for **F-009 Complaints / helpdesk** (`docs/features/F-009-complaints/`), **slice 6 only (T-28 to T-31, phone app)**.
> 1. Read first: `CLAUDE.md` → `01-requirements.md` (US-2 to US-10, US-12, US-16) → `02-design.md` (0.7, 6.2, 6.4, 9 slice 6, trap 16) → `docs/decisions/` ADR-017 amendment E → `03-dev-notes.md` (sections 47 to 55) → the latest note in `HANDOFF.md` (developer → developer, slice 5).
> 2. Work on branch `feature/F-009-complaints` (`git switch feature/F-009-complaints`). Never commit to `housing_society_1`.
> 3. Check before starting: `packages/shared/api/complaints.ts` and `mobile/src/components/text/PlainText.tsx` exist, the plan status of F-009 is "In development", the tree is clean. If any is false, stop and report BLOCKED.
> 4. Your task: T-28, T-29, T-30, T-31, one commit per task → code, the tests named in design 9, and the slice 6 part of `03-dev-notes.md`, committed and pushed, CI green.
> 5. Focus on: every photo goes through the manipulator and never the picker's own file is sent; the copies are deleted in all four situations; a refused camera permission does not stop the form; the resident screen takes the resident type only; "Internal note" is chosen at the start. Reuse: `ListScreen`, `ChoiceFilter`, `StoredFile`, `PlainText`, the phone screens of notices as the pattern. Watch out: only `expo-image-picker` and `expo-image-manipulator` are new; no category change and no removal of texts on the phone; a real phone is DC-14 and is not tested.
> 6. Finish with `plan-check`, `handoff` and your own ▶ START NEXT AGENT block (next: developer, slice 7).

## 2026-12-25 22:45 — developer → developer
**Feature:** F-009 Complaints / helpdesk  **Stage result:** DONE for slice 6 (T-28 to T-31); nothing was tried on a real phone (DC-14)
**Plan status set to:** In development (unchanged)
**Branch:** `feature/F-009-complaints`  **Last code commit:** `eed09f5`; after it documents only  **Pushed:** yes

### What I did
- T-28 `b031890`, T-29 `e2fbfba`, T-30 `fc6ce14`, T-31 `9bd11b1`, name of one test `eed09f5`.
- Phone, resident: list, raise with camera or gallery, one complaint with comment, confirm, "not solved", withdraw, rate, take an own photo back. Committee: all complaints with numbers and four filters, assign, start, resolve, reply, internal note. Both menu entries open a screen. A tap on the push of a complaint opens it, also after a login.
- New packages: `expo-image-picker` 58.0.10, `expo-image-manipulator` 58.0.16 (MIT). No change of the server, the API or a migration.
- CI 51818025408 green on `eed09f5`.

### Self-verification
- Per AC with evidence: `03-dev-notes.md` section 63. ⚠️ AC-3.6 only with stand-ins; AC-7.3 and AC-8.4 on the web only (section 61 point 8).

### Instructions for developer (slice 7)
1. Read: `02-design.md` 9 slice 7 (T-32 to T-34) and D-15; `01-requirements.md` US-17; `tools/load-test/README.md`; the F-008 handoff note of 2026-12-24 14:13 and F-008 `06-manager-review.md` 4.3; `03-dev-notes.md` 56 to 64.
2. Do: T-32 (third address, 10-minute rehearsal), T-33 (the 120-minute run), T-34 (close, handoff to the tester).
3. Watch out for:
   - **T-33 needs about two hours on mains power** with enough free memory. The computer was on battery earlier this evening and had about 3 GB free.
   - Own containers and ports only; the product owner's programs and folders are never touched.
   - The README memory figure is changed only by a passed run.
   - T-34: DC-14 list for B-007 (section 62), AC-3.15 option names (section 57), README, release note.
   - Phone builds made before `b031890` have to be built again (native code).

### Open questions / blockers
- **Architect:** are "Reopen" and changing "Work given to" web only? Section 6 of the requirements names them in neither list. Also open: the older points of slices 3 to 5.
- **Business analyst / product owner:** AC-4.1 "Complaints" against "My complaints" (section 52 point 1).
- **Manager:** rating of the rare fault `NoticeTesterIT.whoReadTheOldTextIsMarkedAlsoAtTheSameMoment` (F-008); it did not appear in this slice.
- **Product owner:** Q1 to Q30 have their defaults applied, none is approved. The Hindi and Marathi texts are drafts (Q22).

Plan check: F-009 in scope ✅, deps F-003 and F-010 Done ✅, branch `feature/F-009-complaints` ✅, status stays In development

## ▶ START NEXT AGENT
| | |
|---|---|
| **Next agent** | `developer` |
| **Feature** | F-009 Complaints / helpdesk, folder `docs/features/F-009-complaints/` |
| **Branch** | `feature/F-009-complaints` (base `housing_society_1`) |
| **Ready to start?** | ✅ Yes: slice 6 is built and pushed, CI 51818025408 green on `eed09f5`, status "In development". T-33 only with the computer on mains power |
| **Command** | `/next-step F-009` |
| **Waiting on you** | Nothing blocks. Please keep the computer plugged in for the 120-minute run. Q1 to Q30 have their defaults applied for your review; none is approved |

**Copy-paste prompt:**
> Use the **developer** agent for **F-009 Complaints / helpdesk** (`docs/features/F-009-complaints/`), **slice 7 only (T-32 to T-34, load run and close)**.
> 1. Read first: `CLAUDE.md` → `01-requirements.md` (US-17, section 3a DC-14) → `02-design.md` (D-15, 9 slice 7) → F-008 `06-manager-review.md` 4.3 and the F-008 handoff note of 2026-12-24 14:13 → `tools/load-test/` → `03-dev-notes.md` (sections 56 to 64) → the latest note in `HANDOFF.md`.
> 2. Work on branch `feature/F-009-complaints` (`git switch feature/F-009-complaints`). Never commit to `housing_society_1`.
> 3. Check before starting: the four phone routes under `mobile/app/(app)/my-complaints` and `mobile/app/(app)/complaints` exist, the plan status of F-009 is "In development", the tree is clean, the computer is on mains power. If any is false, stop and report BLOCKED.
> 4. Your task: T-32 with its 10-minute rehearsal, T-33 (120 minutes, marks P1 to P6, fallback F1 and F2, stop rules S1 to S5), T-34 (README, release note, registry, AC table with evidence, DC-14 list), committed and pushed, CI green.
> 5. Focus on: three upload addresses, the last one as residents; every value of AC-17.3 in the run record; own containers and ports only. Watch out: the README memory figure changes only after a passed run; nothing on a real phone was tested, say so.
> 6. Finish with `plan-check`, `handoff` and your own ▶ START NEXT AGENT block (next: **tester**).

---

## 2026-12-25 22:55 — architect → developer (design review after slice 6: the open points are settled, no code change)

### What I did
- Went through every deviation and open question of `03-dev-notes.md` sections 7, 8, 16, 17, 25, 26, 34, 35, 43, 44, 52, 53, 61, 62 against the design, the requirements, ADR-007, ADR-017 and the code at `eed09f5`.
- `02-design.md`: new section **0.8** (decisions A-4 to A-11, a table of every other deviation, the check "does it widen who sees what", points for the Manager and for the tester) and corrected lines in D-2, D-13, R-17, 3.1, 3.3, 6.2, 6.4, 7.2, 8.1, 8.2, section 9, 11, 12.
- ADR-007: dated amendment (`ComplaintClockJob` with `runAs`, the full text for `ComplaintStore`, and the named exception for the two upload addresses). ADR-017 E: dated amendment (limit when reading, bytes, the copies, the memory worked out). `ARCHITECTURE.md`: one sentence.
- `01-requirements.md`: AC-10.10 and AC-4.1 corrected, a note at AC-3.7, section 6, new defaults **Q31** and **Q32** ("Default applied, product owner to review").

### Decisions
| ID | Point | Decision |
|---|---|---|
| A-4 | Upload with `PROFILE_OWN` and a check in the service | Accepted as built; a named exception in ADR-007, no new permission |
| A-5 | ADR-007 lists | Entries added |
| A-6 | AC-10.10 | The criterion is corrected: 400 at the raiser's address, 403 at the handlers' |
| A-7 | "No answer yet" once per complaint; "past" is after the moment; summary only if something was past at Monday 10:00 | Accepted; 8.1 and 8.2 corrected; Q28 holds |
| A-8 | "Reopen" and "Work given to" on the phone | Web only (Q32) |
| A-9 | Menu name | "My complaints" (Q31) |
| A-10 | Phone photo as bytes, limit when reading | Accepted; 25 to 70 MB at the peak worked out, not measured |
| A-11 | Every other deviation | Accepted |

**None widens who sees what** (checked, 0.8).

### Self-verification
- Each of the eight points of the task has a decision with a reason in 0.8 ✅. Every deviation of the seven sections is in the second table of 0.8 ✅.
- A-4: read `ComplaintPhotoController`, `ComplaintPhotos`, `ComplaintVisibility`, `ComplaintApiShapeTest`, `ComplaintPhotoUploadIT.whoMayUpload` ✅. A-7: read `ComplaintClockWork`, `ComplaintStore`, `ComplaintSourceGate` ✅. A-10: read the installed sources of `expo-image-manipulator` 58.0.16 and `expo-image-loader` 58.0.3 and `shrinkPhoto.ts`, `usePhotoUploads.ts`, `photoCache.ts` ✅.
- ⚠️ Nothing was run: no test, no server, no phone. The memory figures are worked out.
- The AC mapping of section 12 is unchanged except AC-10.10; no criterion lost its task or test.

### Instructions for developer (slice 7)
1. **No task before T-32.** Go on with T-32, T-33, T-34 as in the note before this one.
2. In T-34: add `maxWidth` and `maxHeight` to the option names of AC-3.15, and the memory check of ADR-017 E (amended) to the DC-14 list for B-007. Name Q31 and Q32 with Q1 to Q30.
3. Read 0.8 "For the tester" and repeat it in the handoff to the tester.

### Open questions / blockers
- **Manager (none blocks):** the six points at the end of 0.8: the exception in ADR-007; AC-1.1 and files above 5 MB; code of Done features touched in slice 2; two criteria corrected and two defaults added by the architect, not seen by the business analyst; three Low points for the backlog; nothing tried on a phone.
- **Product owner:** Q31 and Q32 are new, with their defaults applied. Q1 to Q32: none is approved.

Plan check: F-009 in scope ✅, branch `feature/F-009-complaints` ✅, status stays In development (a design amendment during development, as 0.7)

## ▶ START NEXT AGENT
| | |
|---|---|
| **Next agent** | `developer` |
| **Feature** | F-009 Complaints / helpdesk, folder `docs/features/F-009-complaints/` |
| **Branch** | `feature/F-009-complaints` (base `housing_society_1`) |
| **Ready to start?** | ✅ Yes: slices 0 to 6 are built and pushed, CI 51818025408 green on `eed09f5`, the design is amended (0.8) and asks for no code change. T-33 only with the computer on mains power |
| **Command** | `/next-step F-009` |
| **Waiting on you** | Nothing blocks. Please keep the computer plugged in for the 120-minute run. Q1 to Q32 have their defaults applied for your review (new: Q31 menu name, Q32 two steps web only); none is approved |

**Copy-paste prompt:**
> Use the **developer** agent for **F-009 Complaints / helpdesk** (`docs/features/F-009-complaints/`), **slice 7 only (T-32 to T-34, load run and close)**.
> 1. Read first: `CLAUDE.md` → `01-requirements.md` (US-17, section 3a DC-14, Q31, Q32) → `02-design.md` (D-15, 0.8, 9 slice 7) → F-008 `06-manager-review.md` 4.3 and the F-008 handoff note of 2026-12-24 14:13 → `tools/load-test/` → `03-dev-notes.md` (sections 56 to 64) → the two latest notes in `HANDOFF.md`.
> 2. Work on branch `feature/F-009-complaints` (`git switch feature/F-009-complaints`). Never commit to `housing_society_1`.
> 3. Check before starting: `02-design.md` has section 0.8, the plan status of F-009 is "In development", the tree is clean, the computer is on mains power. If any is false, stop and report BLOCKED.
> 4. Your task: T-32 with its 10-minute rehearsal, T-33 (120 minutes, marks P1 to P6, fallback F1 and F2, stop rules S1 to S5), T-34 (README, release note, registry, AC table with evidence, DC-14 list with the memory check of ADR-017 E, option names `maxWidth` and `maxHeight`), committed and pushed, CI green. No code change comes from the design review.
> 5. Focus on: three upload addresses, the last one as residents; every value of AC-17.3 in the run record; own containers and ports only. Watch out: the README memory figure changes only after a passed run; nothing on a real phone was tested, say so; give the tester the list "For the tester" of design 0.8.
> 6. Finish with `plan-check`, `handoff` and your own ▶ START NEXT AGENT block (next: **tester**).

---

## 2026-12-26 02:43 — developer → manager (F-009, slice 7: the 120-minute load test did not pass, stop rule S1)
**Feature:** F-009 Complaints / helpdesk  **Stage result:** BLOCKED (one mark of the load test missed; everything else of slice 7 is done)
**Plan status set to:** Blocked
**Branch:** `feature/F-009-complaints`  **Last code commit:** `f2a1c33` (a test); after it documents only  **Pushed:** yes

### What I did
- **T-32 `b08ed87`:** the load tool uploads to three addresses, complaints as 50 residents with a flat; 10-minute rehearsal: 408 pictures, no HTTP 500, 0 % 429.
- **T-33 `631ff67`: the full run, 25-Dec 23:23 to 26-Dec 01:23 IST, 120 minutes on mains power.** 5,260 pictures (1,768 / 1,740 / 1,752), no HTTP 500, no 429, not stopped.

  | Mark | Limit | Measured | |
  |---|---|---|---|
  | P1, P2 | no stop, no HTTP 500, no `OutOfMemoryError` | 0, 0, 0 | ✅ |
  | P3 | highest 1,405.8 MB | 1,402.4 MB | ✅ by 3.4 MB |
  | P4 | +15 MB | −18.0 MB | ✅ |
  | P5 | 120 minutes, 2,000 pictures | 7,200 s, 5,260 | ✅ |
  | **P6** | **+20 MB** | **+44.2 MB** | ❌ |
- **I looked for what grows and found nothing:** trend −0.4 MB an hour from minute 20, lowest values flat, direct memory 1.6 MB, threads flat. So S1: no second run, no other setting, the mark not touched, the figure of README unchanged.
- **T-34 `f2a1c33`, `6f200e2`:** README, release note, registry, table of all 175 criteria, DC-14 list. The complete backend and all front-end suites ran after the load run.

### Self-verification
- 175 criteria: **169 met, 4 partly** (AC-1.1 files above 5 MB; AC-3.5 and 3.6 no phone; AC-17.5), **2 not met** (AC-17.2 this run; AC-1.20 is the security tester's part). Table with evidence: `03-dev-notes.md` section 69.
- One test failed in the local run and was corrected: it failed on every Saturday (section 68). No product fault.
- CI 51847131024 green on `6f200e2` (1,376 and 1,846 backend, 913 / 622 / 397 front-end, 115 browser tests, 0 failures, 1 skipped).
- **Nothing was tried on a real phone or an emulator** (DC-14, list in section 70).

### Instructions for manager
1. Read: `03-dev-notes.md` sections 66 and 67; F-008 `06-manager-review.md` 4.3.
2. Decide, before any new run:
   - **P6:** how growth is judged. The samples lie in groups about 50 to 100 MB apart, so the median of a window can jump. By drawing windows by chance from this run, P6 is missed in about one of five runs and by 44 MB in 3 to 6 of 100. So the miss proves no leak, and the run does not prove that there is none.
   - **P3 and the figure of README:** 3.4 MB of air. F1 would give 1,712 MB (heap + 1,200).
   - Which run then has to pass. 2 hours 12 minutes of the 6 hours of S5 are used.
3. Points of the feature for you, none blocks by itself (`03-dev-notes.md` section 71):
   - `NoticeTesterIT.whoReadTheOldTextIsMarkedAlsoAtTheSameMoment` (F-008) failed by chance a second time, CI 51821633208. Not changed. It needs a rating.
   - AC-1.1: files above 5 MB are refused before HSP code and are not counted as tries.
   - ADR-007 has a named exception for the two upload addresses of complaints (A-4).
   - The shared name search of the people module was changed in slice 2.
   - AC-4.1, AC-10.10, Q31 and Q32 came from the architect; the business analyst did not see them.
   - Low points of design 0.8: "1 complaints …"; only the log warns when a complaint fails in every run; a comment around a change of the assignee.
   - DC-14 is to be added to B-007, with the memory check of ADR-017 E.
4. Watch out for: the raw files are in a temporary folder of this computer, `C:\Users\suraj.mane\AppData\Local\Temp\claude\s\990314158383\scratchpad\f9s7\keep\`. They stay until you have signed off.

### For the tester, later
AC-10.10 is 400 at the address of the raiser and 403 at that of the handlers. AC-13.8 is once per complaint. A complaint is past its target one moment after it. The Monday summary needs something past at 10:00. On the phone a handler has no "Reopen" and cannot change "Work given to" (AC-7.3, AC-8.4: web). The menu item reads "My complaints". The upload addresses show `PROFILE_OWN` in the API description; who may upload is design 7.2.

### Open questions / blockers
- **Manager:** item 2 above. It blocks the handoff to the tester (AC-17.5).
- **Product owner:** nothing blocks. Q1 to Q32 have their defaults applied; **none is approved**. The Hindi and Marathi texts are drafts (Q22).

Plan check: F-009 in scope ✅, deps F-003 and F-010 Done ✅, branch `feature/F-009-complaints` ✅, status → Blocked

## ▶ START NEXT AGENT
| | |
|---|---|
| **Next agent** | `manager` (**not** the tester: AC-17.5) |
| **Feature** | F-009 Complaints / helpdesk, folder `docs/features/F-009-complaints/` |
| **Branch** | `feature/F-009-complaints` (base `housing_society_1`) |
| **Ready to start?** | ✅ Yes for the manager: the record of the run and the measurements are in `03-dev-notes.md` 66 and 67, status "Blocked". ❌ No for the tester: waiting on the manager's decision and a passed run |
| **Command** | `/next-step F-009` |
| **Waiting on you** | Nothing blocks. Q1 to Q32 have their defaults applied for your review; none is approved |

**Copy-paste prompt:**
> Use the **manager** agent for **F-009 Complaints / helpdesk** (`docs/features/F-009-complaints/`): **decision on T-33, the 120-minute load test** (no sign-off).
> 1. Read first: `CLAUDE.md` → the latest note in `HANDOFF.md` (developer → manager, 2026-12-26) → `03-dev-notes.md` sections 65 to 71 → `01-requirements.md` US-17 → F-008 `06-manager-review.md` 4.3 and the F-008 `HANDOFF.md` note of 2026-12-24 14:13 (F1, F2, S1 to S5).
> 2. Work on branch `feature/F-009-complaints` (`git switch feature/F-009-complaints`). Never commit to `housing_society_1`.
> 3. Check before starting: the plan status of F-009 is "Blocked", `03-dev-notes.md` has section 66, the raw files named there exist. If any is false, stop and report.
> 4. Your task: decide how growth is judged (P6 missed by 24.2 MB, no growth found), whether heap + 1,050 MB stays the figure to prove (P3 met by 3.4 MB only), and which run has to pass → a note in `HANDOFF.md` and the plan, committed and pushed on the feature branch.
> 5. Focus on: the rule is fixed before the next run starts and holds for it whatever comes out; F-009 does not go to the tester before a run has passed (AC-17.5). Also rate `NoticeTesterIT.whoReadTheOldTextIsMarkedAlsoAtTheSameMoment` and the points of section 71. Watch out: README, ADR-017 and B-004 were not changed; Q1 to Q32 are not approved.
> 6. Finish with `plan-check`, `handoff` and your own ▶ START NEXT AGENT block (next: developer for the run, or whoever your decision names).
