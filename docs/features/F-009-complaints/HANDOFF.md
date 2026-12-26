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

---
## 2026-12-26 03:26 — manager → business-analyst, then developer (F-009, decision on T-33, the 120-minute load test)
**Feature:** F-009 Complaints / helpdesk  **Stage result:** SENT BACK (decision only; **this is not a sign-off of the feature**)
**Plan status set to:** Rework – Business Analyst (short: 4 criteria, 4 points to review), then Rework – Developer
**Branch:** `feature/F-009-complaints`  **Last commit before this note:** `43a7fd8`  **Pushed:** yes, with this note

Stopping under S1 was right. **The run of 25/26 December stays recorded as NOT passed.** The new rule below is not applied to it, although it would meet the new rule: I chose the rule after seeing that run, so that run cannot be its proof. One new run has to pass.

### What I worked out again from the raw samples (own script, `B.mem`, `B.load`, `B.server.log`, `B.smaps`)
| Figure | Developer | Manager | |
|---|---|---|---|
| P3 highest `anon` | 1,402.4 MB of 1,405.8 | 1,402.4 (next highest 1,378.5) | agree |
| P4, P6 | −18.0; +44.2 | −18.0; +44.2; by means +16.9 | agree, P6 missed |
| Pictures, HTTP 500, `OutOfMemoryError`, `oom_kill` | 5,260; 0; 0; 0 | the same; all 1,651 ERROR lines are "busy" | agree |
| Trend minutes 20 to 120 | −0.4 MB an hour | −0.4, **uncertain by about ±8** (two standard errors) | agree; the uncertainty was missing |
| P6 missed by chance without growth | 17 to 23 % | 17 to 22 %; by 44 MB 3 to 5 % | agree |
| P4 **or** P6 missed by chance | not given | **38 to 47 %** | new: the old pair of marks fails more than one good server in three |
| Lowest values "flat, no rise" | 1,111 to 1,118 | **They creep up:** 7 MB from window 2 to window 12, about 4 MB an hour. The 5 % value goes from 1,112 to 1,118.5 | **differ**: small, harmless at this size, cause unknown |
| C library after the load | about 355 MB | 356 MB | agree |

Two more remarks. (1) Samples are 5 seconds apart, so the true highest value lies between 1,402 and 1,437 MB (`memory.peak`, with file cache). (2) F-008 called its +62 MB an hour (security tester, 40 minutes) "noise". With the scatter of this run, 40-minute pieces go from −42 to +33, standard error about 17. So 62 is **not** easily explained by chance. This run did not repeat it (−7.6 in minutes 20 to 60). I did not read the F-008 samples; the new run has to settle it.

### Decision 1: how growth is judged (fixed now, before the next run; holds whatever comes out)
**P4 and P6 are replaced by G1 and G2.** What is allowed stays 20 MB an hour, as P6 meant; only the way of measuring changes. G1 is stricter: the trend **plus its uncertainty** must stay below.

| Mark | The run passes when **all** are true |
|---|---|
| P1 | `oom_kill` 0, container not restarted |
| P2 | no HTTP 500, no `OutOfMemoryError` in the complete log |
| P3 | highest `anon` of the whole run at most 90 % of the limit: **1,540.8 MB of 1,712** |
| P5 | at least 120 minutes and 2,000 accepted pictures, some at each of the three addresses in every 10 minutes; at most 1 % of the upload answers 429 (AC-17.4) |
| **G1** | straight line (least squares) through **all** `anon` samples of minutes 20 to 120: **slope + 2 × standard error at most +20.0 MB an hour** |
| **G2** | 5 % value of minutes 90 to 120 minus 5 % value of minutes 20 to 50: **at most +15.0 MB** |

- **Standard error in G1:** the larger of (a) the ordinary one of the line and (b) the one from blocks of 3 minutes: with x in hours, mean m, residual r, Sx = sum of (x−m)²: for each block the sum of (x−m)·r; (b) = square root of (sum of the squares of these sums × k / (k−2)) / Sx, k = number of blocks (block = whole part of x × 20).
- **5 % value in G2:** samples sorted upwards, the one at place `int(0.05 × (n − 1))`, counted from 0.
- MB = 1,048,576 bytes. Minute 0 is the `START` of the load. No sample is left out.
- P4 and P6 are still printed "for information, not a mark".

**What the pair finds** (2,000 simulated runs each, drawn in 1-minute pieces from this run's samples, plus an added leak; the first line is the range over pieces of 5 seconds, 1 and 3 minutes):
| Added leak | Old P4 or P6 misses | **G1 or G2 misses** |
|---|---|---|
| none (false alarm) | 38 to 47 % | **0.3 to 1.4 %** |
| 5 MB/h | 46 % | 5 % |
| 10 MB/h | 55 % | 34 % |
| 15 MB/h | 64 % | **95 %** |
| 20 MB/h | 76 % | **99.8 %** |
| 20 / 30 MB/h, only from minute 60 on | 62 / 81 % | 82 / 99.9 % |

**Limit, said openly:** a constant leak of 15 MB an hour or more is found (about 6 KB per accepted picture at 2,630 an hour). A smaller one can stay unseen. At 15 MB an hour the distance from 1,402 to 1,712 MB lasts about 20 hours of uploads without a pause by more than 60 people at their limit of 60 tries an hour. That is accepted; B-073 lets an operator see it. The simulation takes its scatter from one run; another run can scatter differently.

### Decision 2: the figure to prove is heap + 1,200 MB (1,712 MB with `-Xmx512m`)
1,562 MB was met by 3.4 MB, one sample of 1,418. A repeat can miss it by chance, and the true highest value may already have been above. 1,712 is the step F1 names. The mark stays 90 %. It costs an operator 150 MB. **A higher limit does not help a leak to pass:** G1 and G2 do not depend on it. README, `application.yml`, ADR-017 and B-004 keep heap + 1,050 MB until a run has passed.

### Decision 3: which run has to pass
**One** new full run, all marks, code of B-071 included.
- **Server:** container 1,712 MB, `-Xmx512m -Xms512m`, `MALLOC_ARENA_MAX=2`, 6 processors, `max-concurrent` 2, own containers and ports 48xxx. Same load: 6 upload and 200 reading threads, 150 accounts, complaints as residents. **7,200 s**, sample every 5 s. No build and no test next to it; mains power, power log.
- **Measured in addition:** direct memory at start and end; the complete server log; **every 10 minutes the raw `/proc/1/smaps`, kept as a file**, so growth can be assigned to an area. It changes no setting of the server.
- **No Java native memory tracking in this run:** it adds memory to every allocation and would falsify P3. It has its place only in the measuring run below.
- **Time (S5, 6 hours in all):** 2:12 used, 3:48 left. Rehearsal at most 0:10 (does not count), the run 2:00. Then 1:38 is left.
- **A run that breaks for an outside reason** (sleep, Docker, power) does not count and is repeated once if the time allows; write it down.

**If it misses any mark:** it is recorded as not passed, no second full run and no other setting. When G1, G2, P1 or P2 is missed: **one** measuring run of at most 60 minutes with Java's memory tracking (test image or start option, not a counted run), to name what grows. Then stop, handoff to the Manager. When only P3 is missed: stop at once. This replaces F1 and F2 for this run; S1 to S5 stay. **I will not change the marks a second time to make a run pass:** then the cause is corrected, or the architect changes the design.

### Decision 4: `NoticeTesterIT.whoReadTheOldTextIsMarkedAlsoAtTheSameMoment` → **B-071, Minor, fixed now on this branch, before the load run**
- **Real fault of the product, confirmed by reading the code** (not reproduced by me): `NoticeCommandService.change` takes its time before it commits, `NoticeQueryService.open` takes its time before it reads. Who opens in between gets the old text with a later time, and the committee sees him as a reader of the new one (F-008 AC-11.3). The receipt then never says "before the last update" for this change.
- **Minor:** some milliseconds, one line of the receipts, nobody sees what he may not see. ADR-008 would allow the backlog. **Fixed now anyway:** it turned 2 of the 26 finished CI runs of this branch red, it can do the same to the pull request and to the tester's runs, and the fix changes server code, so it belongs before the run that has to pass.
- **How:** compare versions, not times. The notice counts its content versions, the receipt keeps the version that was shown. **This note is the approval for a new migration V26 on the F-008 tables** and for touching a Done feature (golden rule 7). Not allowed: locking notices when they are read, an edit of V23, a looser or skipped test.

### Decision 5: the other points of section 71
| Point | Rating |
|---|---|
| Files above 5 MB are not counted as tries (AC-1.1) | **Accepted.** They reach no decoder and no picture place, which B-063 protects. The business analyst corrects the words of AC-1.1. The rest (reading up to 6 MB per request) goes to B-004 with the general request limits |
| ADR-007 exception for the two upload addresses | **Accepted** as in design 0.8 A-4: a list of two, pinned by three tests. The security tester tries every role on both |
| Shared name search changed in slice 2 | **Accepted afterwards**; same results, all tests of the message log green. It should have been asked first. The tester checks the search of the message log |
| Requirements written by the architect (AC-4.1, AC-10.10, Q31, Q32) | **Not accepted unseen:** the business analyst reviews them now. Q31 and Q32 stay defaults |
| "1 complaints are past their target date" | Low, **B-072**, Phase 1 phase-end fix round |
| Only the log shows a complaint that fails in every run | Low, **B-073**, before the first server other people can reach, with a warning about memory use |
| A comment around a change of the assignee | Accepted, no work: he has "assigned to you" and the complaint in his list |
| DC-14 | Added to **B-007**. **Nothing was tried on a real phone or an emulator** |

**Order of the stages:** unchanged. F-009 goes to the tester only after a passed run (AC-17.5). I see no reason to change that.

### Self-verification
- 4 of 4 parts of the task decided. Read-only on the raw files; `t23` and `sec8b` not opened, nothing deleted. I started no server, no load and no test.
- Not verified by me: the CI runs beyond their list, and the 175 criteria (that is the sign-off).

### Instructions for business-analyst (first, documents only)
1. `01-requirements.md`, US-17, each change dated and with "Manager 2026-12-26": **AC-17.1** (1,712 MB, heap + 1,200, is the figure to prove; README follows after the pass); **AC-17.2** (P3 at 1,712; G1 and G2 replace P4 and P6, copied word for word from decision 1; the old marks stay readable as replaced, with "the run of 25/26 December did not pass them"); **AC-17.3** (adds the slope, its standard error, both 5 % values, the smaps files); **AC-17.5** (what happens after a miss: decision 3).
2. AC-1.1: "too large" counts for files that reach the file store; above 5 MB the web server refuses before that.
3. Review AC-4.1, AC-10.10, Q31, Q32 against your own requirements: confirm, or correct and say what the code would have to change. Do not change code.
4. Q1 to Q32 stay "default applied, not approved". Then status "Rework – Developer" and handoff to the developer.

### Instructions for developer (after the business analyst)
1. **B-071** (`F-009: dev — B-071 ...`): V26 (existing receipts: "seen" when they are not before the last change, otherwise one version behind), entity, read service, summary, filter and list. A new test that **forces** the order (change has its time, reader opens, change commits) and is red without the fix; the old test unchanged, run at least 20 times. All tests of `com.hsp.notice`, then CI green.
2. **Tool** (`tools/load-test/`): `win.py` with G1, G2 and P4/P6 as information; smaps every 10 minutes in `run.sh`; `LOAD_MEMORY` 1712; `watch.py` and README of the tool. **Check `win.py` on the old `B.mem`:** slope −0.4, G1 value **+7.9**, G2 **+3.8**, P4 −18.0, P6 +44.2. If it gives something else, stop. Commit and push **before** the run.
3. Rehearsal, then the run of decision 3. Record in `03-dev-notes.md` (new section; 66 and 67 stay as they are), raw files into a new folder next to `keep\`.
4. **Passed:** README (File storage, Complaints, release note), the comments in `application.yml`, a dated remark in ADR-017, the note of B-004: heap + 1,200 MB with date and highest value. Then "Dev done" and handoff to the tester. **Missed:** as in decision 3, README unchanged.

### Open questions / blockers
- **Product owner:** nothing blocks. Q1 to Q32 have their defaults applied; **none is approved**.

Plan check: F-009 in scope ✅, deps F-003 and F-010 Done ✅, branch `feature/F-009-complaints` ✅, status → Rework – Business Analyst

## ▶ START NEXT AGENT
| | |
|---|---|
| **Next agent** | `business-analyst` (short, documents only), then `developer` |
| **Feature** | F-009 Complaints / helpdesk, folder `docs/features/F-009-complaints/` |
| **Branch** | `feature/F-009-complaints` (base `housing_society_1`) |
| **Ready to start?** | ✅ Yes for the business analyst: the decisions are in this note, status "Rework – Business Analyst". ❌ No for the developer until US-17 is changed; ❌ no for the tester until a run has passed |
| **Command** | `/next-step F-009` |
| **Waiting on you** | Nothing blocks. Q1 to Q32 have their defaults applied for your review; none is approved |

**Copy-paste prompt:**
> Use the **business-analyst** agent for **F-009 Complaints / helpdesk** (`docs/features/F-009-complaints/`): **change US-17 as the Manager decided and review four points of the architect** (short, documents only).
> 1. Read first: `CLAUDE.md` → the latest note in `HANDOFF.md` (manager → business-analyst, then developer, 2026-12-26 03:26) → `01-requirements.md` (US-17, AC-1.1, AC-4.1, AC-10.10, Q18, Q31, Q32, section 6) → `02-design.md` 0.8 (A-6, A-8, A-9).
> 2. Work on branch `feature/F-009-complaints` (`git switch feature/F-009-complaints`). Never commit to `housing_society_1`.
> 3. Check before starting: the plan status of F-009 is "Rework – Business Analyst", the tree is clean, and the note above exists. If any is false, stop and report BLOCKED.
> 4. Your task: AC-17.1, 17.2, 17.3 and 17.5 take over decisions 1 to 3 of the note (marks word for word, dated, old marks readable as replaced); correct AC-1.1 (files above 5 MB); confirm or correct AC-4.1, AC-10.10, Q31, Q32 → `01-requirements.md`, committed and pushed on the feature branch.
> 5. Watch out: do not change a figure of the marks; the run of 25/26 December stays "not passed"; README and ADR-017 are not changed now; Q1 to Q32 are not approved by the product owner; nothing was tried on a real phone; no code and no load run.
> 6. Finish with `plan-check` (status "Rework – Developer"), `handoff` and your own ▶ START NEXT AGENT block (next: **developer**, with "Instructions for developer" of the note: B-071, then the tool, then the run).

---
## 2026-12-26 (after 03:26; time not recorded: the agent has no clock) — business-analyst → developer (F-009, US-17 changed as the Manager decided; four points of the architect reviewed)
**Feature:** F-009 Complaints / helpdesk  **Stage result:** DONE (documents only; **this is not a sign-off and no run has passed**)
**Plan status set to:** Rework – Developer
**Branch:** `feature/F-009-complaints`  **Last commit before this note:** `f3dd592`  **Pushed:** **no. The business analyst has no shell: the three files below are changed in the working tree and are not committed.** The coordinator checks, commits (`F-009: requirements — US-17 as the Manager decided, AC-1.1 wording, review of AC-4.1, AC-10.10, Q31, Q32`) and pushes them.

### What I did (`01-requirements.md`, now version 2)
| Point | Result | Code has to change? |
|---|---|---|
| **AC-17.1** | The figure to prove is heap + 1,200 MB: container 1,712 MB, `-Xmx512m -Xms512m`, `MALLOC_ARENA_MAX=2`, 6 processors, `max-concurrent` 2, the same load, 7,200 s, B-071 in the code, one new full run. README, `application.yml`, ADR-017 and B-004 follow only after a pass | No product code. The tool: Manager's instruction 2 |
| **AC-17.2** | P1, P2, P3 (1,540.8 MB of 1,712), P5, **G1**, **G2** and the four lines under the table, **copied word for word** from decision 1. The old six marks stay in their own table as "Replaced", with "the run of 25/26 December did not pass them" and its figures | The tool (`win.py`): Manager's instruction 2 |
| **AC-17.3** | Adds: slope, standard error and "slope + 2 × standard error"; both 5 % values and their difference; P4 and P6 for information; the smaps files every 10 minutes | The tool (`run.sh`): Manager's instruction 2 |
| **AC-17.5** | After a miss: decision 3 (no second full run; one measuring run of at most 60 minutes when G1, G2, P1 or P2 is missed; stop at once when only P3 is missed; F1 and F2 replaced for this run, S1 to S5 stay). A run broken from outside is repeated once. After a pass the documents take heap + 1,200 MB | No |
| AC-17.4 | Unchanged | No |
| **AC-1.1** | Wording corrected: the 60 tries are files that reached the file store; a file above 5 MB is refused by the web server before that and is not counted | **No.** It describes the code as it is (`max-file-size: 5MB`, `max-request-size: 6MB` in `application.yml`) |
| **AC-4.1** | **Confirmed.** "Complaints" was a slip of version 1: AC-2.2, AC-2.8, AC-4.5, AC-4.7, section 4a and S-55 all said "My complaints" | No |
| **AC-10.10** | **Confirmed** (400 at the raiser's address, 403 at the handlers'). The business rule is "a resident never writes or reads an internal note, a refused try stores nothing"; both answers keep it, and the number is not a business rule. I added "a raiser **who is not a handler**": Q19 lets a handler handle his own complaint, so he writes notes as a handler | No (see "not verified" below) |
| **Q31** | **Confirmed** as the default | No |
| **Q32** | **Confirmed** as the safe default (web only). AC-7.3 and AC-8.4 now say "web" themselves, because the opening line of section 3 makes every AC valid for the phone unless it or section 6 says otherwise. Two things are written at Q32 for the product owner: a "Resolve" by mistake on the phone is taken back on the web only (a resident who answers "not solved" first uses one of his 2 answers); "Work given to" is the one more likely wanted on the phone | No. If the product owner wants it: two panels on the phone, about half a day, no server work |

Also: a "changes of version 2" list at the top of the file; a "State on 2026-12-26" paragraph under US-17; a remark at Q18 that points to Q32; a line above the old START NEXT AGENT block of the file (it is the one of version 1). **Still 17 stories and 175 ACs.**

### Self-verification
- Task of the Manager (instructions for business-analyst 1 to 4): 1 ✅ (four criteria, each dated, "Manager 2026-12-26", old text readable), 2 ✅, 3 ✅ (four points, each with a reason), 4 ✅ (Q1 to Q32 unchanged as defaults; status and this note).
- **No figure of a mark was changed.** I compared the table of AC-17.2 and its definitions with decision 1 line by line while writing; nobody else has compared them yet. **The coordinator or the developer should compare them once more before the tool is changed; where the two differ, the Manager's note wins.**
- The run of 25/26 December is "not passed" in every place I wrote. README, ADR-017, `application.yml`, B-004: not touched.
- **Not verified by me:** (1) that the phone really shows "Work given to" as text and offers no "Reopen": taken from design 0.8 A-8 and the developer's note, I did not read the phone code. (2) That a handler who raised the complaint can write an **internal note** on it: `ComplaintEntryIT.aHandlerWhoIsTheRaiser` shows a reply as handler, I saw no test with a note. (3) Which answer and message a file above 5 MB gets: I read the two settings only. (4) Nothing was tried on a real phone or an emulator (DC-14). I started no server, no test and no load.
- I changed no code and no file outside the three named below.

### Files changed (working tree, not committed)
1. `docs/features/F-009-complaints/01-requirements.md`
2. `docs/features/F-009-complaints/HANDOFF.md` (this note)
3. `docs/PROJECT_PLAN.md` (row F-009 only: status and one sentence at the front of its notes)

### Instructions for developer
The Manager's "Instructions for developer" of 2026-12-26 03:26 (above) hold unchanged, in this order. My review added no task.
1. **B-071** (`F-009: dev — B-071 ...`): V26 (existing receipts: "seen" when they are not before the last change, otherwise one version behind), entity, read service, summary, filter and list. A new test that **forces** the order (change has its time, reader opens, change commits) and is red without the fix; the old test unchanged, run at least 20 times. All tests of `com.hsp.notice`, then CI green. Not allowed: locking notices when they are read, an edit of V23, a looser or skipped test.
2. **Tool** (`tools/load-test/`): `win.py` with G1, G2 and P4/P6 as information; smaps every 10 minutes in `run.sh`; `LOAD_MEMORY` 1712; `watch.py` and README of the tool. **Check `win.py` on the old `B.mem`:** slope −0.4, G1 value **+7.9**, G2 **+3.8**, P4 −18.0, P6 +44.2. If it gives something else, stop. Commit and push **before** the run.
3. Rehearsal (at most 10 minutes), then the **one** run of AC-17.1. Record by AC-17.3 in a new section of `03-dev-notes.md` (66 and 67 stay as they are), raw files into a new folder next to `keep\`.
4. **Passed:** README (File storage, Complaints, release note), the comments in `application.yml`, a dated remark in ADR-017, the note of B-004: heap + 1,200 MB with date and highest value. Then "Dev done" and handoff to the tester. **Missed:** AC-17.5, README unchanged, handoff to the Manager.
5. From my review, nothing to build. Two small things for the table of the 175 criteria: AC-1.1 was "partly" because of the files above 5 MB; with the corrected wording it can be marked again against the new text (your evidence, not mine). AC-10.10: if no test shows a handler writing an internal note on a complaint he raised himself, say so; do not change code for it without asking.

### For the tester, later
AC-10.10: the raiser who is not a handler gets 400 at his own address and 403 at the handlers'; a handler who raised the complaint writes notes as a handler. AC-7.3 and AC-8.4: changing "Work given to" and "Reopen" are web only; on the phone their absence is correct (Q32). AC-1.1: a file above 5 MB is not a counted try.

### Open questions / blockers
- **Developer:** nothing blocks, once these three files are committed and pushed.
- **Product owner:** nothing blocks. **Q1 to Q32 have their defaults applied; none is approved.** New for your review: the two remarks at Q32 (mistaken "Resolve" on the phone; "Work given to" on the phone). The Hindi and Marathi texts are drafts (Q22).

Plan check: F-009 in scope ✅, deps F-003 and F-010 Done ✅, branch `feature/F-009-complaints` ✅ (as given at the start; I cannot run git), status → Rework – Developer

## ▶ START NEXT AGENT
| | |
|---|---|
| **Next agent** | `developer` |
| **Feature** | F-009 Complaints / helpdesk, folder `docs/features/F-009-complaints/` |
| **Branch** | `feature/F-009-complaints` (base `housing_society_1`) |
| **Ready to start?** | ❌ Not yet: `01-requirements.md`, `HANDOFF.md` and `docs/PROJECT_PLAN.md` are changed but **not committed**. ✅ Yes as soon as the coordinator has committed and pushed them and the tree is clean. ❌ No for the tester until a run has passed (AC-17.5) |
| **Command** | `/next-step F-009` |
| **Waiting on you** | Nothing blocks. Q1 to Q32 have their defaults applied for your review; none is approved. New at Q32: two remarks about the phone |

**Copy-paste prompt:**
> Use the **developer** agent for **F-009 Complaints / helpdesk** (`docs/features/F-009-complaints/`): **B-071, then the load tool, then the one 120-minute run** (rework after the Manager's decision of 2026-12-26).
> 1. Read first: `CLAUDE.md` → the two latest notes in `HANDOFF.md` (manager, 2026-12-26 03:26, all five decisions and "Instructions for developer"; business-analyst → developer, 2026-12-26) → `01-requirements.md` US-17 (AC-17.1 to AC-17.5) and AC-1.1 → `03-dev-notes.md` sections 65 to 71 → F-008 `HANDOFF.md` note of 2026-12-24 14:13 (S1 to S5) → the code of `com.hsp.notice` (`NoticeCommandService.change`, `NoticeQueryService.open`) and `tools/load-test/`.
> 2. Work on branch `feature/F-009-complaints` (`git switch feature/F-009-complaints`). Never commit to `housing_society_1`.
> 3. Check before starting: the plan status of F-009 is "Rework – Developer", the tree is clean, the business analyst's changes are committed, `01-requirements.md` is version 2 and its AC-17.2 has the marks G1 and G2 with the same words and figures as decision 1 of the Manager's note (if they differ, the Manager's note wins: stop and report). If any is false, stop and report BLOCKED.
> 4. Your task, in this order, each committed and pushed: (a) **B-071**: migration V26, compare content versions instead of times, a new test that forces the order and is red without the fix, the old test unchanged and run at least 20 times, all tests of `com.hsp.notice`, CI green; (b) **the tool**: `win.py` with G1 and G2 (P4 and P6 as information), smaps every 10 minutes in `run.sh`, `LOAD_MEMORY` 1712, `watch.py`, README of the tool; `win.py` on the old `B.mem` must give slope −0.4, G1 +7.9, G2 +3.8, P4 −18.0, P6 +44.2, otherwise stop; (c) a rehearsal of at most 10 minutes, then **one** full run by AC-17.1 → a new section in `03-dev-notes.md` by AC-17.3, raw files in a new folder next to `keep\`.
> 5. Focus on: AC-17.1 to AC-17.5. Watch out: do not change a mark or a figure; the run of 25/26 December stays "not passed" and sections 66 and 67 stay as they are; no second full run and no other setting after a miss (AC-17.5: one measuring run of at most 60 minutes only when G1, G2, P1 or P2 is missed; stop at once when only P3 is missed); no Java native memory tracking in the counted run; README, `application.yml`, ADR-017 and B-004 change only after a pass (then heap + 1,200 MB with date and highest value); not allowed for B-071: locking notices when they are read, an edit of V23, a looser or skipped test; Q1 to Q32 are defaults, not approved; nothing was tried on a real phone.
> 6. Finish with `plan-check`, `handoff` and your own ▶ START NEXT AGENT block (passed: status "Dev done", next **tester**; missed: next **manager**).

---
## 2026-12-26 07:08 — developer → tester (F-009, rework done: B-071 fixed, the new 120-minute load run passed)
**Feature:** F-009 Complaints / helpdesk  **Stage result:** DONE
**Plan status set to:** Dev done
**Branch:** `feature/F-009-complaints`  **Last commit before this note:** `bbfdb03 F-009: dev — T-33 new 120-minute load run at 1,712 MB passed all marks ...`  **Pushed:** yes, with this note

### What I did
- **B-071 (`b39c803`, migration V26):** the committee's read receipts compare content versions instead of times. The new test forces the order and was red without the fix (`$.readBeforeUpdate` expected 2, was 0). The old test is unchanged: 25 of 25 green, but it was also green 25 of 25 on the old code here, so the forced test is the proof.
- **Load tool (`e3fc4b0`):** G1 and G2 are the marks, P4 and P6 information; memory areas every 10 minutes; 1,712 MB. On the old samples it gives the Manager's figures (−0.4, +7.9, +3.8, −18.0, +44.2).
- **One new full run, 26 December 04:43 to 06:43 IST, passed all marks** (`03-dev-notes.md` section 77):

| P1 | P2 | P3 | P5 | G1 | G2 |
|---|---|---|---|---|---|
| 0 stops | 0 HTTP 500, 0 `OutOfMemoryError` | 1,363.4 of 1,540.8 MB | 120 min, 5,288 pictures, 0 % 429 | +1.5 + 2 × 4.6 = +10.8 of +20.0 MB an hour | +6.1 of +15.0 MB |

- **After the pass (`bbfdb03`):** README, `application.yml`, ADR-017 and B-004 say heap + 1,200 MB. The run of 25/26 December stays "not passed" (sections 66, 67 unchanged).
- **AC-1.1** tried on a running server: a file above 5 MB gets 413 and is no counted try.

### Self-verification
- 175 criteria (table in section 69): 172 met, 2 partly (AC-3.5, 3.6: no real phone), 1 not met by plan (AC-1.20, security tester).
- Backend: all 299 integration classes and all unit tests ran locally at `b39c803`, 0 failures, 1 skipped (the known one). Front-end suites and browser tests ran in CI only (nothing changed there).
- CI: 51856443018 (`b39c803`), 51858626306 (`e3fc4b0`) and 51876704407 (`bbfdb03`, last push with code) green, all three jobs. After it only documents.
- **Said openly:** the lowest memory values creep up by about 3 MB an hour, as in the first run; cause unknown, far below the marks. The last 60 minutes alone give +16.9 MB an hour with a standard error of 9.9; that is no mark. A steady leak below about 15 MB an hour can stay unseen (B-073). It is one run with one heap size.

### Instructions for tester
1. Read: `CLAUDE.md` → this note → `01-requirements.md` (version 2) → `02-design.md` with 0.8 → `03-dev-notes.md` sections 69 (all criteria), 70 (DC-14), 71 to 80; each slice has its own "How to run and test".
2. Do: test every AC and write `04-test-report.md`. **Do not repeat the 120-minute run;** check the record of section 77 against the raw files instead: `C:\Users\suraj.mane\AppData\Local\Temp\claude\s\990314158383\scratchpad\f9s7\keep-2026-12-26\` (run `python <repository>/tools/load-test/win.py B` in it).
3. **Where the code differs from an older line** (design 0.8, section 72):
   - AC-10.10: 400 at the raiser's address, 403 at the handlers'; a handler who is the raiser writes notes as a handler. No test looks for the **text** of such a note in his own view as raiser: please try it.
   - AC-13.8: "no answer yet" once per complaint, also after a change of category.
   - A complaint is past its target one moment after it, not at it. The Monday summary needs something that was past at Monday 10:00.
   - On the phone a handler has no "Reopen" and cannot change "Work given to" (Q32): AC-7.3 and AC-8.4 on the web.
   - The menu item reads "My complaints" (Q31). The upload addresses show `PROFILE_OWN` in the API description; who may upload is design 7.2.
   - AC-1.1: a file above 5 MB is not a counted try.
4. B-071 touches a Done feature (F-008): check the read receipts (AC-11.1 to 11.8 there), and V26 on a database that has notices and receipts already.
5. From the Manager: check the search of the message log (the shared name search changed in slice 2).
6. **Least sure about:** the phone (stand-ins only, DC-14), the receipts of old data after V26 (one test, invented rows), the Hindi and Marathi texts (drafts, Q22).
7. Test data: section "How to run and test" of slices 4 to 6; browser tests need every `E2E_*` value set. Never use the product owner's ports, containers, `backend/target` or `web/.next`.

### Open questions / blockers
- Nothing blocks. **Q1 to Q32 have their defaults applied; the product owner has approved none.** Nothing was tried on a real phone or an emulator.

Plan check: F-009 in scope ✅, deps F-003 and F-010 Done ✅, branch `feature/F-009-complaints` ✅, status → Dev done

## ▶ START NEXT AGENT
| | |
|---|---|
| **Next agent** | `tester` |
| **Feature** | F-009 Complaints / helpdesk, folder `docs/features/F-009-complaints/` |
| **Branch** | `feature/F-009-complaints` (base `housing_society_1`) |
| **Ready to start?** | ✅ Yes: all tasks are built, the 120-minute load run passed (AC-17.5), CI is green, status "Dev done" |
| **Command** | `/next-step F-009` |
| **Waiting on you** | Nothing blocks. Q1 to Q32 have their defaults applied for your review; none is approved. A real phone is needed for DC-14 (B-007) |

**Copy-paste prompt:**
> Use the **tester** agent for **F-009 Complaints / helpdesk** (`docs/features/F-009-complaints/`).
> 1. Read first: `CLAUDE.md` → the latest note in `HANDOFF.md` (developer → tester, 2026-12-26 07:08) → `01-requirements.md` (version 2, 17 stories, 175 ACs) → `02-design.md` with section 0.8 → `03-dev-notes.md` sections 69 to 80 and the "How to run and test" section of each slice.
> 2. Work on branch `feature/F-009-complaints` (`git switch feature/F-009-complaints`). Never commit to `housing_society_1`.
> 3. Check before starting: the plan status of F-009 is "Dev done", the tree is clean, the last CI run of the branch is green, and `03-dev-notes.md` section 77 records a passed load run. If any is false, stop and report BLOCKED.
> 4. Your task: test all 175 ACs on the server, the web app and the phone app (tests with stand-ins) → `04-test-report.md` with a result and evidence per AC and a defect list by severity, committed and pushed on the feature branch.
> 5. Focus on: who may see what (the two views, internal notes, other people of the same flat, former residents, Treasurer, other society), residents uploading photos, the time rules and reminders in Asia/Kolkata, messages without text, name or flat, taking texts and photos away; the fix of B-071 on the read receipts of F-008 (V26, also with old data); the search of the message log. Use the list "Where the code differs from an older line" of the handoff note: these are no defects. Try: a handler who raised the complaint himself writes an internal note; its text must not be in his view as raiser. Watch out: do not repeat the 120-minute load run, check its record against the raw files (`scratchpad\f9s7\keep-2026-12-26\`); the run of 25/26 December stays "not passed"; never touch the product owner's ports 8080, 3000, 5432, 9000, 1025, 8025, the containers `hsp-*`, `backend/target` or `web/.next`; unused mobile numbers in new tests; no skipped or loosened test; Q1 to Q32 are defaults, not approved; nothing was tried on a real phone (DC-14).
> 6. Finish with `plan-check` (status "Testing done", or "Rework – Developer" when a Critical or Major defect is found), `handoff` and your own ▶ START NEXT AGENT block (next: **security-tester**, or **developer** for rework).

---
## 2026-12-26 08:23 — tester → security-tester
**Feature:** F-009 Complaints / helpdesk  **Stage result:** DONE WITH ISSUES
**Plan status set to:** Testing done
**Branch:** `feature/F-009-complaints`  **Last commit before this note:** `800ed85 F-009: test — own note of a handler who raised the complaint, ...`  **Pushed:** yes, with this note

### What I did
- Verdict **PASS WITH MINOR ISSUES** (`04-test-report.md`): 0 Critical, 0 Major, 1 Minor (BUG-1).
- All suites in my own copies: backend 3,220 (0 failures; one error came from my incomplete copy), shared 913, web 622, phone 397, browser 117. 15 new tests (`800ed85`). CI 51884643458 green, all three jobs.
- Eight scenes on my own running server; V26 with real old rows made by the server before it: the receipts are byte for byte the same.
- A handler who raised the complaint himself: his internal note is in no part of his view as raiser, also on a closed complaint and after he lost the role.
- The load record was worked out again from the raw files: same figures. The run was not repeated; the run of 25/26 December stays "not passed".

### Self-verification
- 175 criteria: 172 pass, 2 partly (AC-3.5, 3.6: no real phone), 1 not tested here (AC-1.20, yours).
- Some front-end tests ran into their time limit while everything ran at once; green on a quiet computer and in CI (report 4.2, texts kept).

### Instructions for security-tester
1. Read: `CLAUDE.md` → this note → `01-requirements.md` → `02-design.md` 0.8 and 7 → `04-test-report.md`.
2. Do: AC-1.20 on a running server, then the points of the prompt below. Write `05-security-report.md`.
3. Reuse: the people and helpers of `ComplaintTesterIT`, `ComplaintVisibilityTableIT` and `web/e2e/complaint-world.ts`.
4. Watch out for: O-4 (`request_hash` stays after a text was removed), O-5 (R-8), two accounts that upload at once.

### Open questions / blockers
- BUG-1 (Minor): BR-18 says "any text", AC-11.2 does not name the place. Default used: no rework now → business analyst and Manager.
- O-1: the CI backend job took 17 of its 20 minutes once → Manager.
- Q1 to Q32: defaults, none approved. Nothing was tried on a real phone or an emulator.

Plan check: F-009 in scope ✅, deps F-003 and F-010 Done ✅, branch ✅, status → Testing done

## ▶ START NEXT AGENT
| | |
|---|---|
| **Next agent** | `security-tester` |
| **Feature** | F-009 Complaints / helpdesk, folder `docs/features/F-009-complaints/` |
| **Branch** | `feature/F-009-complaints` (base `housing_society_1`) |
| **Ready to start?** | ✅ Yes: `04-test-report.md` is done (PASS WITH MINOR ISSUES), CI is green on the last push with tests (`800ed85`), status "Testing done" |
| **Command** | `/next-step F-009` |
| **Waiting on you** | Nothing blocks. Q1 to Q32 have their defaults applied for your review; none is approved. A real phone is needed for DC-14 (B-007) |

**Copy-paste prompt:**
> Use the **security-tester** agent for **F-009 Complaints / helpdesk** (`docs/features/F-009-complaints/`).
> 1. Read first: `CLAUDE.md` → the latest note in `HANDOFF.md` (tester → security-tester, 2026-12-26) → `01-requirements.md` (version 2, 175 ACs; US-1, US-3, US-5, US-14, US-16) → `02-design.md` with sections 0.8 and 7 → `03-dev-notes.md` sections 69 to 80 → `04-test-report.md`.
> 2. Work on branch `feature/F-009-complaints` (`git switch feature/F-009-complaints`). Never commit to `housing_society_1`, never force-push, never rewrite history.
> 3. Check before starting: the plan status of F-009 is "Testing done", `04-test-report.md` exists with the verdict PASS WITH MINOR ISSUES, the tree is clean, CI 51884643458 on `800ed85` is green. If any is false, stop and report BLOCKED.
> 4. Your task: the security test of F-009 on a running server of your own → `05-security-report.md`, committed and pushed on the feature branch. AC-1.20 is yours: check AC-1.1 to 1.4, 1.6 and 1.9 on the running server.
> 5. Focus on: who may see what (the two address families `/my-complaints` and `/complaints`, internal notes and their photos, other people of the same flat, former residents, Treasurer, other society); residents uploading photos (limits, kinds, location data, two people at once at every upload address, two accounts together: ADR-017 amendment C); texts and photos that were taken away (tables, storage, search, audit log; `request_hash` stays, test report O-4); messages and held pushes per person (B-064); known rest R-8; V24 to V26 and row level security; the new phone packages. Watch out: do not repeat the 120-minute load run (the run of 25/26 December stays "not passed"); never touch the product owner's ports 8080, 3000, 5432, 9000, 1025, 8025, the containers `hsp-postgres-1`, `hsp-s3-1`, `hsp-mailpit-1`, `backend/target` or `web/.next`; own copies, ports and containers; unused mobile numbers; no skipped or loosened test; do not change product code; Q1 to Q32 are defaults, not approved; nothing was tried on a real phone (DC-14).
> 6. Finish with `plan-check` (status "Security done", or "Rework – Developer" when a Critical or High finding blocks, ADR-008), `handoff` and your own ▶ START NEXT AGENT block (next: **manager**, or **developer** for rework).

---
## 2026-12-26 09:45 — security-tester → manager
**Feature:** F-009 Complaints / helpdesk  **Stage result:** DONE WITH ISSUES
**Plan status set to:** Security done
**Branch:** `feature/F-009-complaints`  **Last commit before this note:** `ab0c8e4 F-009: security — tests: ...`  **Pushed:** yes, with this note

### What I did
- Verdict **PASS WITH RISKS** (`05-security-report.md`): 0 Critical, 0 High, 0 Medium, 4 Low. Nothing blocks.
- AC-1.20 met: AC-1.1 to 1.4, 1.6 and 1.9 tried on my own running server, at all three upload addresses.
- Who sees what: 5,055 checked answers, 0 wrong. Also wrong persons, swapped ids, messages, waiting pushes, removed texts and photos, row-level security.
- 3 new tests in 2 files (`ab0c8e4`), no product code changed. CI 51892697258 green at the second attempt (in the first, Maven Central refused a download with 429 before any test ran).

### Self-verification
- Checklist: 10 of 11 points covered, payments N/A. Every point of the START block of the tester covered; what was only read is marked "Read".
- ⚠️ No real phone and no built app: the phone parts are read only (DC-14).

### Instructions for manager
1. Read: `05-security-report.md` sections 5 and 8, then the files in the prompt below.
2. Do: final review (mode C); give B-074 to B-077 a phase.
3. Watch out for: SEC-1 is small to fix (overwrite the hash with the removal, no migration); SEC-2 is an accepted rest and has no backlog number of its own.

### Open questions / blockers
- Which phase for B-074 to B-077 → Manager. My proposal: Phase 1 phase-end fix round, B-076 together with B-067.
- Q1 to Q32: defaults, none approved → product owner.

Plan check: F-009 in scope ✅, deps F-003 and F-010 Done ✅, branch ✅, status → Security done

## ▶ START NEXT AGENT
| | |
|---|---|
| **Next agent** | `manager` (mode C, final review and sign-off) |
| **Feature** | F-009 Complaints / helpdesk, folder `docs/features/F-009-complaints/` |
| **Branch** | `feature/F-009-complaints` (base `housing_society_1`) |
| **Ready to start?** | ✅ Yes: `05-security-report.md` is done (PASS WITH RISKS, nothing blocks), CI is green on the last push with tests (`ab0c8e4`), status "Security done" |
| **Command** | `/next-step F-009` |
| **Waiting on you** | Nothing blocks. Q1 to Q32 have their defaults applied for your review; none is approved. A real phone is needed for DC-14 (B-007) |

**Copy-paste prompt:**
> Use the **manager** agent, mode C (final review and sign-off), for **F-009 Complaints / helpdesk** (`docs/features/F-009-complaints/`).
> 1. Read first: `CLAUDE.md` → the latest note in `HANDOFF.md` (security-tester → manager, 2026-12-26) → `05-security-report.md` → `04-test-report.md` → `01-requirements.md` (version 2, 175 ACs) → `02-design.md` with section 0.8 → `03-dev-notes.md` sections 69 to 80 → your own decisions of 2026-12-26 in `docs/PROJECT_PLAN.md`.
> 2. Work on branch `feature/F-009-complaints` (`git switch feature/F-009-complaints`). Never commit to `housing_society_1`, never force-push, never rewrite history.
> 3. Check before starting: the plan status of F-009 is "Security done", `05-security-report.md` exists with the verdict PASS WITH RISKS, the tree is clean, CI 51892697258 on `ab0c8e4` is green (second attempt), and `ab0c8e4` and later commits change tests and documents only. If any is false, stop and report BLOCKED.
> 4. Your task: check all stages against their input and decide on the sign-off → `06-manager-review.md`, committed and pushed on the feature branch. If you sign off: status "Done" and the pull request to `housing_society_1`, which the product owner merges.
> 5. Focus on: (a) 175 criteria: 173 met (AC-1.20 is new), AC-3.5 and 3.6 partly, because there was no real phone; (b) a phase for B-074 (Minor) and B-075 to B-077 (Low); SEC-2 is the accepted rest of ADR-017 C, now measured, to look at again with B-004; (c) the points of design 0.8 "For the Manager" (exception in ADR-007, code of Done features touched in slice 2), and O-1 and O-2 of the test report (CI time, a test close to its time limit); (d) say openly: the load run of 25/26 December stays "not passed", the one of 26 December 04:43 passed; nothing was tried on a real phone (DC-14); Q1 to Q32 are defaults, none approved. Do not repeat the 120-minute load run. Never touch the product owner's ports 8080, 3000, 5432, 9000, 1025, 8025, his containers `hsp-postgres-1`, `hsp-s3-1`, `hsp-mailpit-1`, `backend/target` or `web/.next`.
> 6. Finish with `plan-check`, `handoff` and your own ▶ START NEXT AGENT block (next: the product owner for the merge, then the next feature of the plan; or the agent for rework).

---
## 2026-12-26 10:27 — manager → product owner (F-009 signed off), then business-analyst (F-011)
**Feature:** F-009 · **Stage result:** SIGNED OFF, DONE · **Plan status set to:** Done
**Branch:** `feature/F-009-complaints` · **Last commit:** this one (`F-009: manager — final review`) · **Pushed:** yes

### What I did
- Checked all five stages against their input; compared the 175 criteria by script; read the product code that decides who sees what.
- Ran the feature's own tests. My first runs were not all green; the causes are in `06-manager-review.md` section 3 (a test that leaves UTC behind, now B-080; the wrong Node version on my side; the phone tests beside the backend tests).
- Worked out the load run of 26 December again from the raw samples: passed, same figures.
- Decided: B-074 to B-077 in the Phase 1 phase-end fix round; B-075 is wider than reported; SEC-2 with B-004; B-078 to B-080 are the first developer task of F-011. Closed: B-054, B-063, B-064, B-066, B-068, B-070, B-071.

### Self-verification
| Input item | Status | Evidence |
|---|---|---|
| Traceability from request to test | ✅ | review section 2 |
| No open Critical/Major defect, no Critical/High finding | ✅ | `04-test-report.md`, `05-security-report.md` |
| Feature's own tests green | ✅ | review section 3, with the first red runs |
| 175 criteria | ⚠️ 173 met, 2 partly | AC-3.5 and AC-3.6: no real phone (DC-14) |
| Registry, architecture, ADRs | ✅ | ADR-007, 012, 016, 017 amended |

### Instructions for the next agent
1. **Product owner:** review and merge the pull request (`gh pr list --head feature/F-009-complaints`), then look at the defaults in review section 6.
2. **Business analyst, after the merge:** F-011 with the entry conditions in the plan row.

### Open questions / blockers
- Q1 to Q32 are defaults, **none approved** by the product owner. B-052, B-060 and the numbers of B-067 and B-076 are open.
- Nothing was tried on a real phone or emulator (B-007, DC-14). The load run of 25/26 December stays not passed; the one of 26 December 04:43 passed. The lowest memory values creep up by about 3 MB an hour, cause unknown (B-073).
- No server that other people can reach before B-004 with B-017, B-028, B-030, B-045, and B-062, B-073 and F-025.

Plan check: F-009 in scope ✅, deps F-003 and F-010 Done ✅, branch ✅, status → Done ✅

## ▶ START NEXT AGENT
| | |
|---|---|
| **Next agent** | **You, the product owner** (review and merge the pull request of F-009), then `business-analyst` for F-011 |
| **Feature** | F-011 Advertisements, folder `docs/features/F-011-advertisements/` (the business analyst creates it) |
| **Branch** | `feature/F-011-advertisements` (base `housing_society_1`) |
| **Ready to start?** | ❌ No: waiting on you to merge the pull request `feature/F-009-complaints` → `housing_society_1` |
| **Command** | After the merge: `/feature F-011` (→ business-analyst) |
| **Waiting on you** | 1. Merge the pull request (only this blocks F-011). 2. Review the defaults of F-009 (first Q1, Q2, Q5, Q6, Q9, Q16, Q17), then of F-008, F-007 and F-006. 3. Decide B-052, B-060 and the numbers of B-067 (default 20) and B-076 (default 10). 4. Read the Hindi and Marathi drafts. Points 2 to 4 are needed before the Phase 1 sign-off |

**Copy-paste prompt (after the merge):**
> Use the **business-analyst** agent for **F-011 Advertisements** (Phase 1).
> 1. Read first: `CLAUDE.md` → `docs/PROJECT_PLAN.md` (row F-011 with its entry conditions, backlog B-065, B-078 to B-080) → `docs/FEATURE_REGISTRY.md` → `docs/decisions/ADR-017-file-storage.md` → `docs/features/F-008-notices-news/01-requirements.md` (model) → `docs/features/F-009-complaints/06-manager-review.md` → the latest note in `docs/features/F-009-complaints/HANDOFF.md` (manager → product owner, 2026-12-26).
> 2. Run `git fetch origin`, then `git switch -c feature/F-011-advertisements origin/housing_society_1`. Never commit to `housing_society_1`.
> 3. Check before starting: the pull request of F-009 is merged, F-008 and F-009 are Done and F-011 is Not started in the plan, the working tree is clean. If any is false, stop and report BLOCKED.
> 4. Your task: write the requirements of F-011 → deliver `docs/features/F-011-advertisements/01-requirements.md`, committed and pushed on the feature branch.
> 5. Focus on: picture, link, validity period and placement of an advertisement; who writes it and who sees it; where it appears in the feed and in the app; the first story is the carry-over B-078 to B-080. Reuse: `FileStorageService`, `useFileUploads`, `AuthImage`, `PlainText`, `ListPage`, `ListScreen`, the visibility and expiry pattern of notices. Watch out: JPEG and PNG only; links `https` only and shown honestly; no tracking of residents; no message to residents by default; nothing can be tried on a real phone now; give every open question a safe default, and call no default approved.
> 6. Finish with `plan-check`, `handoff` and your own ▶ START NEXT AGENT block.
