# Handoff log — F-025 Login codes by e-mail

---
## 2026-12-27 (time not known: this agent has no shell and no clock) — business-analyst → architect
**Feature:** F-025 Login codes by e-mail  **Stage result:** DONE
**Plan status set to:** Requirements done
**Branch:** `feature/F-025-login-codes-by-email`  **Last commit:** none by this agent (no shell); the coordinator commits `F-025: requirements — 01-requirements.md, plan status, B-081 note, handoff`  **Pushed:** no (the coordinator commits and pushes)

### What I did
- `01-requirements.md`: **16 stories, 132 ACs**, 18 business rules, 18 edge cases, 19 product-owner questions, 8 open checks (OC-1 to OC-8) that need a real mail provider, 1 new screen (S-62), 1 new device check (DC-17).
- Answered each of the 12 entry conditions of the plan row (requirements section 12, first table).
- Described today's behaviour from the code (section 0 table; findings for you in section 13).
- `docs/PROJECT_PLAN.md`: F-025 → Requirements done; B-081 got the note about `EmailNoDoubleSendIT.connectionRefusedIsRetriedLater` (CI 51993262961); one new line in Risks & issues (2026-12-27).
- Nothing was run, measured or committed. Every figure for a limit or a time is a proposed default, not a test result.

### Self-verification
- Input items covered: 12 of 12 entry conditions, 15 of 15 further request points (requirements section 12 and section 14).
- Partial or not done: none in the document. **Not decided by the product owner:** Q1 to Q17 and Q19 have the default applied (to review, none approved); Q18 (mail provider and sender domain) is open and does not block design or development.
- New for the Manager: DC-17 into B-007; the README list "Before any server" (AC-13.6) must match the Phase 1 phase-end checks.

### Instructions for architect
1. Read: `CLAUDE.md` → `docs/PROJECT_PLAN.md` (the four decisions of 2026-12-26, row F-025, backlog B-004, B-010, B-014, B-017, B-045, B-081, B-086, the Phase 1 phase-end checks) → `docs/features/F-025-login-codes-by-email/01-requirements.md` (first section 0, then section 13 "Notes for the architect", then the stories) → ADR-006, ADR-016, ADR-012 → `docs/FEATURE_REGISTRY.md` → the code named in requirements section 13.
2. Do:
   1. Write the ADR changes **before any task list**: ADR-006 (what the second step proves, the mailbox as the key, 10 minutes, a code bound to the address, the known device, what ends sessions) and ADR-016 if the notification service sends the codes.
   2. Design US-1 to US-16 in `02-design.md`, with every AC mapped to a task and a test. Task order: **B-081, then B-086 (own commits), then US-2 (B-045), then the rest.** Proposed slices: requirements 13, point 14.
   3. Decide: codes through the notification service or beside it; how the three mail classes, the share per society and the limit per target address are counted; how "nothing kind-dependent before the answer" (AC-4.3) is kept with an address look-up; how the mail to the old address is addressed (requirements 13, point 6); whether the database refuses a new person without an address.
   4. Add dated remarks to the earlier documents this feature changes (requirements 13, point 12); do not rewrite them.
   5. Give an estimate, and say what the known device (AC-12.3, cut option, about 2 days by my rough view) really costs.
3. Reuse: `LoginCodeService` and its limit pattern, `HmacHasher`, `EmailSender` with `EmailComposer` and `EmailErrors`, `EmailConfirmationService` (make it the one "prove this address"), `Value.secret` and `NotificationDispatcher`, `TemplateCatalogue`, `SetupCommand`, `StartupSettingsGuard` with the two guards, `SessionService` and `SessionsEnded`, `AuditLog`, the shared validation and list kits. Table in requirements section 11.
4. Watch out for:
   - **The key business rules:** the same answer for every number and no part of an address anywhere (BR-5); a code goes to an unconfirmed address and the login confirms it (BR-6); own change = code from the old and from the new mailbox (BR-7); only the Society Admin and the operator change somebody else's address, with mails to both addresses, a record and ended sessions (BR-8, BR-9); at most 4 people per address, none for committee roles (BR-11); three mail classes that never use each other's share (BR-12).
   - **The riskiest parts:** (1) takeover through an address change: `PUT /me` sets the address without a check today; (2) telling "no address" from "unknown number" by the answer or its time; (3) the only Society Admin locked out; (4) E-10 and E-11: a stranger blocking logins or using up the login mails; (5) every test that logs in reads the code by number today, so AC-3.7 touches all of them and the browser tests; (6) the start-up guard is no longer a stop for a real server: F-025 is not a permission to start one.
   - A code and a full address must never be stored readable, logged, or shown in the notification log (US-14).
   - No real mail provider exists: design nothing that can only be tested with one; OC-1 to OC-8 are never passed without it.
   - The repository is public: no personal data and no secret in the design; only made-up names and `example.in`.
   - The untracked folder `Claude outputs/` (F-012.1) is another matter: take no scope from it, never commit it.

### Open questions / blockers
- Q1 to Q17, Q19: default applied, product owner to review, none approved → for the product owner; first Q1, Q3, Q4, Q2, Q5, Q9, Q7. None blocks the design.
- Q18 (mail provider, sender domain) → product owner; needed before the first real person logs in, not before development.
- DC-17 into B-007; the list "Before any server" in the README → Manager.
- No blocker.

Plan check: F-025 in scope ✅, deps F-002, F-003, F-010, F-012 Done ✅, branch `feature/F-025-login-codes-by-email` ✅ (as stated by the coordinator; not checked by me, no shell), status → Requirements done

## ▶ START NEXT AGENT
| | |
|---|---|
| **Next agent** | `architect` |
| **Feature** | F-025 Login codes by e-mail, folder `docs/features/F-025-login-codes-by-email/` |
| **Branch** | `feature/F-025-login-codes-by-email` (base `housing_society_1`) |
| **Ready to start?** | ✅ Yes: `01-requirements.md` exists and the plan status is "Requirements done". The files are not committed yet: the coordinator commits and pushes them first |
| **Command** | `/next-step F-025` |
| **Waiting on you** | Nothing blocks. To review, none approved: Q1 to Q17 and Q19 (first Q1, Q3, Q4, Q2, Q5, Q9, Q7); the defaults are in use. Q18: name the mail provider and the sender domain before the first real person logs in |

**Copy-paste prompt:**
> Use the **architect** agent for **F-025 Login codes by e-mail** (`docs/features/F-025-login-codes-by-email/`).
> 1. Read first: `CLAUDE.md` → `docs/PROJECT_PLAN.md` (the four decisions of 2026-12-26, row F-025 with its 12 entry conditions, backlog B-004, B-010, B-014, B-017, B-045, B-081, B-086, the Phase 1 phase-end checks) → `docs/features/F-025-login-codes-by-email/01-requirements.md` (section 0, section 13, then the stories) → `docs/decisions/` ADR-006, ADR-016, ADR-012 → `docs/FEATURE_REGISTRY.md` → the latest note in `HANDOFF.md` (business-analyst → architect, 2026-12-27).
> 2. Work on branch `feature/F-025-login-codes-by-email` (`git switch feature/F-025-login-codes-by-email`). Never commit to `housing_society_1`.
> 3. Check before starting: `01-requirements.md` exists and is committed on the branch, the plan status of F-025 is "Requirements done", no uncommitted change in tracked files (the untracked folder `Claude outputs/` belongs to another matter: leave it, never commit it). If any is false, stop and report BLOCKED.
> 4. Your task: design F-025 → deliver `02-design.md` and the ADR changes (ADR-006; ADR-016 if the notification service sends the codes), committed and pushed on the feature branch.
> 5. Focus on: US-1 to US-16, all 132 ACs mapped to a task and a test; task order B-081, then B-086 (own commits), then US-2 (B-045), then the rest. Reuse: `LoginCodeService`, `HmacHasher`, `EmailSender`, `EmailConfirmationService`, `Value.secret`, `TemplateCatalogue`, `SetupCommand`, the start-up guards, `SessionService`. Watch out: the same answer and the same time for every number (AC-4.1 to AC-4.3); no takeover through an address change (US-8, US-9; `PUT /me` sets the address without a check today); the only Society Admin must never be locked out (US-7, US-10); a code and a full address are never stored readable, logged or shown in the notification log (US-14); every test that logs in reads the code by number today (AC-3.7); no real mail provider exists, so OC-1 to OC-8 are never passed; the defaults Q1 to Q19 are applied, none is approved; SMS (F-026), F-012.1 and advertisements are out of scope; the repository is public.
> 6. Finish with `plan-check`, `handoff` and your own ▶ START NEXT AGENT block.
