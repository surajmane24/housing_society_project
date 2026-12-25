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
