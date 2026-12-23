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
