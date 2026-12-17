# Handoff log — F-024 Row-level security

---
## 2026-12-17 — business-analyst → architect
**Feature:** F-024 Row-level security  **Stage result:** DONE
**Plan status set to:** Requirements done
**Branch:** `feature/F-024-row-level-security`  **Last commit:** not committed by the BA (no shell in this session); the main session commits `F-024: requirements — 01-requirements.md` and pushes  **Pushed:** no (main session does it)

### What I did
- Checked the precondition: F-003 is Done in `docs/PROJECT_PLAN.md` (signed off 2026-12-17; pull request #16 merged as `28b6a51`, confirmed by the main session).
- Wrote `01-requirements.md`: 10 stories, 56 ACs (Given/When/Then, each with its evidence: test class, command, CI job), 10 business rules, 16 edge cases, Definition of Done (15 items), traceability request → story and story → AC → evidence.
- Table inventory from the real migrations (`V1` to `V11`, test `V9000`): S tables with standard policy `society_member`, `wing`, `flat`, `tenancy`, `flat_link` (+ test-only `test_record`); P tables `society`, `person` (special rule, design question 1); T tables without policy `login_session` and `audit_log` (named exceptions: both have `society_id`), `refresh_token`, `login_code`, `login_failure`; F `flyway_schema_history`.
- Listed the eight cross-society reads in today's code (X-1 to X-8: login, per-request access, set-up "any society", set-up insert, "number in use", import known numbers, operator change-mobile, clean-up job) whose answers must not change.
- B-023 is US-1, first developer task, test code only. I found the same order-by-timestamp pattern in 4 more tests (`FlatHistoryAndListIT:91`, `OwnerLinkIT:172`, `FlatExportIT:181`, `WingIT:114`) and put them in the same task.
- Plan: F-024 status → Requirements done; new risk line (the "about 2 days" estimate is likely too low).

### Self-verification
- Input items covered: 22 / 22 request points (table 12.1 of `01-requirements.md`).
- No ⚠️ or ❌. AC-5.1, 5.3 and 6.1 are written for the recommended options (D-1 A, D-2 A, D-5 A); if the architect chooses otherwise, the design must give equally strong replacement ACs (AC-6.4 states the rule for D-5).

### Instructions for architect
1. Read: `01-requirements.md` (sections 5 and 10.3 first), ADR-007 (section 5 and all amendments), ADR-005, F-002 `05-security-report.md` R3.2 and R3.5, `ARCHITECTURE.md`.
2. Do: decide D-1 to D-11 with reasons; write the privilege matrix (AC-2.4); record the decisions in ADR-007 (amendment) or a new ADR-012; write `02-design.md` with a task list where T-1 is the B-023 test fix; map every AC to a test; give an honest estimate.
3. Reuse: `SocietyContext` / `SocietyTenantResolver` / `SocietyContextFilter`, `StartupSettingsGuard`, `GuardRails` with bad examples, `GlobalExceptionHandler`, `AbstractIntegrationTest`, the six direct-SQL classes, `compose.yaml` / `.env.example`.
4. Watch out for:
   - `SocietyStore.anyExists` must see every society. Under a plain policy on `society` it would see none, and set-up would create a second society (AC-5.2).
   - `current_setting('hsp.society_id', true)` reads back as an empty string on a connection that had the setting in an earlier transaction. `''::uuid` then fails, so the expression must treat empty as "no society" (AC-3.3).
   - `AccessDirectory` (login, and the access load before `SocietyContextFilter`) reads `society_member`, `person` and `society` before a society is known (X-1, X-2).
   - `refuseNumberInUse` and `knownNumbers` must still tell "own society" from "another society" without showing the other person (X-5, X-6, F-002 E-4).
   - 45 test files use plain JDBC for setup and inspection, for example `SecurityStructureIT` inserts rows of two societies. They need one owner helper (AC-8.2), and `@ServiceConnection` gives only one user today.
   - A compose init script runs only on a new volume, so existing local volumes need a README step (AC-8.3).
   - The e2e helpers (`web/e2e/db.ts`) use `psql -U hsp`, the owner. Keep that working.

### Open questions / blockers
- None for the product owner. Q17 stays a Phase 0 sign-off item, not F-024.
- Estimate vs "about 2 days" → for the Manager after the design (risk line of 2026-12-17).

## ▶ START NEXT AGENT
| | |
|---|---|
| **Next agent** | `architect` |
| **Feature** | F-024 Row-level security, folder `docs/features/F-024-row-level-security/` |
| **Branch** | `feature/F-024-row-level-security` (base `housing_society_1`) |
| **Ready to start?** | ✅ Yes, once the main session has committed and pushed `F-024: requirements — 01-requirements.md` on the feature branch: 01-requirements.md done, status Requirements done, no product-owner question open |
| **Command** | `/next-step F-024` |
| **Waiting on you** | none (Q17 stays open for the Phase 0 sign-off, not for F-024) |

**Copy-paste prompt:**
> Use the **architect** agent for **F-024 Row-level security** (`docs/features/F-024-row-level-security/`).
> 1. Read first: `CLAUDE.md` → `docs/features/F-024-row-level-security/01-requirements.md` (all of it; sections 5 and 10.3 first) → `docs/decisions/ADR-007-data-access-guards.md` (section 5 and every amendment) → `docs/decisions/ADR-005-tenancy-soft-delete-money-json.md` → `docs/features/F-002-authentication-roles/05-security-report.md` R3.2 and R3.5 → `docs/architecture/ARCHITECTURE.md` → the latest note in `docs/features/F-024-row-level-security/HANDOFF.md` (business-analyst → architect, 2026-12-17).
> 2. Work on branch `feature/F-024-row-level-security` (`git switch feature/F-024-row-level-security`). Never commit to `housing_society_1`.
> 3. Check before starting: `01-requirements.md` exists, F-024 status is Requirements done, F-003 is Done. If any is false, stop and report BLOCKED.
> 4. Your task: design F-024 → deliver `02-design.md` (decisions D-1 to D-11 with reasons, privilege matrix of AC-2.4, task list with T-1 = B-023 test fix first, estimates, AC → test mapping) and the ADR (amend ADR-007 or new ADR-012), committed and pushed on the feature branch.
> 5. Focus on: US-1 to US-10, 56 ACs. Reuse: `SocietyContext`, `StartupSettingsGuard`, `GuardRails`, `AbstractIntegrationTest`, the six direct-SQL classes. Watch out: (a) `SocietyStore.anyExists` must see every society or set-up can create a second one; (b) `current_setting(..., true)` returns an empty string on a reused connection, so `''::uuid` fails; (c) login (`AccessDirectory`) and the per-request access load run before a society is known; (d) 45 test files use plain JDBC for setup and inspection and need the owner helper; (e) the cross-society answers `MOBILE_IN_USE` / `MOBILE_NOT_AVAILABLE` and the import's neutral refusal must not change; (f) the plan says "about 2 days"; give an honest estimate.
> 6. Finish with `plan-check`, `handoff` and your own ▶ START NEXT AGENT block.
