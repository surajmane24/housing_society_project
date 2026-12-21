# Handoff log — F-010 Notification service

---
## 2026-12-21 — business-analyst → architect
**Feature:** F-010 Notification service  **Stage result:** DONE
**Plan status set to:** Requirements done
**Branch:** `feature/F-010-notification-service`, **stacked on `feature/F-005-payments-dues`** (ADR-011: F-010 sends the F-005 dues reminders and F-005 PR #20 is not merged yet; **the F-010 pull request merges after PR #20**)  **Last commit:** made by the main session after this note (`F-010: requirements — 01-requirements.md`)  **Pushed:** by the main session (the BA had no shell)

### What I did
- Wrote `docs/features/F-010-notification-service/01-requirements.md`: **19 stories, 120 ACs**, 22 business rules, permission table, type catalogue (section 7), 18 edge cases, 20 product-owner questions with defaults, reuse table, traceability, and a section for you (section 13: 13 constraints C-1 to C-13, 20 design questions D-1 to D-20, BA risks).
- Fixed the names in a glossary (section 0); everybody uses exactly these names.
- Listed every dependent feature with the types it needs and what the contract must support (section 1a).
- Covered O-S2 as US-3 / BR-8 (Cc and Cf removed from every Value, Devanagari joiner exception as `TextRules`).
- Plan: F-010 row → Requirements done; one risk added (size, real push not checkable on phones now).

### Glossary (same names everywhere, section 0 of the requirements)
Notification request · Notification type (type catalogue) · Category · Priority (Normal / Urgent) · Channel (`IN_APP`, `PUSH`, `EMAIL`; later `SMS`, `WHATSAPP`) · Template · Placeholder / Value · Safe message text · Source · Recipient rule · Recipient · Notification · Inbox item (Unread / Read) · Delivery · Delivery attempt · Delivery status (`Queued`, `Held`, `Sent`, `Failed`, `Skipped`) · Preference · Society notification settings · Device registration · Quiet hours (22:00–07:00 IST) · Dues reminder (`DUES_REMINDER`, `DUES_DUE_SOON`, `DUES_OVERDUE`) · Committee.

### Dependent features (section 1a of the requirements)
| Feature | Types | Status |
|---|---|---|
| F-005 Payments & dues | `DUES_REMINDER`, `DUES_DUE_SOON`, `DUES_OVERDUE`, `PAYMENT_RECORDED`, `PAYMENT_REVERSED` | **Now** |
| F-004 Maintenance billing | `BILL_ISSUED`, `BILL_RUN_FAILED` | **Now** (F-004 Q17) |
| F-010 itself | `EMAIL_CONFIRMATION_CODE`, `TEST_NOTIFICATION` | **Now** |
| F-003 Society structure | `FAMILY_MEMBER_ADDED`, `TENANCY_ENDING`, `ACCESS_ENDED` | Later (Q15) |
| F-006 Extra charges | `CHARGE_ISSUED` | Later |
| F-007 Expenses | `EXPENSE_APPROVAL_NEEDED`, `EXPENSE_DECIDED` | Later |
| F-008 Notices | `NOTICE_PUBLISHED`, `NOTICE_URGENT` (all residents, wing; read state for read receipts) | Later |
| F-009 Complaints | `COMPLAINT_RAISED`, `_ASSIGNED`, `_STATUS_CHANGED`, `_COMMENT_ADDED`, `_SLA_DUE` (not-before time) | Later |
| F-011 Ads | none; no promotional push or e-mail (BR-19) | — |
| F-012 Dashboard | optional `MONTHLY_SUMMARY`; delivery counts | Later |
| F-025 SMS | `SMS` Channel; login codes stay on `LoginCodeSender` | Later |
| F-013 Online payments | `ONLINE_PAYMENT_RECEIVED`, `_FAILED` | Later |
| F-014 Visitors | `VISITOR_AT_GATE` (Urgent, action buttons), `VISITOR_ENTERED`, `DELIVERY_AT_GATE` | Later |
| F-015, F-016, F-017, F-018 | bookings, polls, NOC/documents, events (not-before time, one per flat) | Later |
| F-019 Emergency | `SOS_ALERT` (Urgent, mandatory) | Later |
| F-021, F-023, B-001, B-017 | AMC reminders; multi-society; WhatsApp; family confirm by code (review only) | Later |

### Self-verification
- Input items covered: 13 / 13 (traceability table, requirements section 12): generic service, push, e-mail, inbox, templates en/hi/mr, preferences, F-005 reminders, O-S2, SMS/WhatsApp out, glossary, dependent features, architect section, defaults for all questions.
- ⚠️ Note: the start prompt said F-025 is Phase 2. In the plan F-025 is in the **Phase 1** table (date open); WhatsApp (B-001) is Phase 2. Either way SMS is not in F-010.
- ⚠️ I changed the F-010 "Depends on" cell to "F-002 (sending reminders also uses F-005)" to show the stacking; the Manager may reword it.

### Instructions for architect
1. Read: `CLAUDE.md` → `01-requirements.md` (sections 0, 1a, 3, 4, 4a, 7, 10, 13 first) → F-005 `01-requirements.md` US-15 to US-17 and `06-manager-review.md` ruling 2 (tenant view) → ADR-012, ADR-011 → `FEATURE_REGISTRY.md` rows named in requirements section 11.
2. Do: write `02-design.md` (and ADR-016 for the notification design) answering D-1 to D-20, keeping C-1 to C-13; task list with an estimate per slice A to E; AC → task → test table for all 120 ACs.
3. Reuse: `JavaMailSender` + Mailpit, `LoginCodeSenderGuard` pattern, `RecordingLoginCodeSender` pattern, `TextRules`/`@SafeText` + `safe-text.json`, `BillingVisibility`, `FlatBillingFacts.billViewerLinks`, `DuesService`, `FlatAccountService`, `reminder.*` keys and `buildReminderText`, `BillingAutoRunJob` pattern, `AuditLog`, `HmacHasher`, `ListPage`/`DataTable`/`ListScreen`, `AppShell`, `ProfileScreen`, `newRequestKey()`.
4. Watch out for:
   - **Tenant amounts (BR-6, AC-14.5):** the same mistake as F-005 SEC-1 is easy here; check every refinement against section 4a and BR-5/BR-6 before handing off (risk rule of 2026-12-21).
   - **Exactly once per Recipient and request key, after commit** (BR-2, AC-1.2, AC-1.3, AC-8.4, AC-8.5), with two servers and after restarts.
   - **Bill run budget** (AC-1.6: at most +20 % on the 2,000-flat run).
   - **One source for the reminder wording** (D-4).
   - **Push cannot be proven on a phone now** (Q13: Expo Go no remote push on Android since SDK 53, no Android Studio, no Apple membership): design a stand-in sender; DC-10 stays open.
   - Stacked branch: do not rebase; if PR #20 merges first, merge `origin/housing_society_1` into this branch before testing (CLAUDE.md 3a rule 7).

### Open questions / blockers
- Q1 to Q20 for the product owner, all with defaults (requirements section 10). **Q1 to Q6 and Q9 change the design.** The architect starts on the defaults unless the product owner overrides them first ("defaults OK" accepts all). → product owner
- Not blocking: none.

## ▶ START NEXT AGENT
| | |
|---|---|
| **Next agent** | `architect` |
| **Feature** | F-010 Notification service, folder `docs/features/F-010-notification-service/` |
| **Branch** | `feature/F-010-notification-service` (stacked on `feature/F-005-payments-dues`, ADR-011; its PR merges after PR #20) |
| **Ready to start?** | ✅ Yes: `01-requirements.md` exists (19 stories, 120 ACs), status Requirements done, all questions have defaults (once the main session has committed and pushed this stage) |
| **Command** | `/next-step F-010` |
| **Waiting on you** | Q1 to Q20 (requirements section 10). Defaults apply unless you override; Q1 to Q6 and Q9 change the design, so override those before starting the architect if you disagree. "Defaults OK" accepts all. Q13 (Firebase project, Apple membership) is needed only before the phone checks |

**Copy-paste prompt:**
> Use the **architect** agent for **F-010 Notification service** (`docs/features/F-010-notification-service/`).
> 1. Read first: `CLAUDE.md` → `docs/features/F-010-notification-service/01-requirements.md` (sections 0 glossary, 1a dependent features, 3 stories, 4 rules, 4a permissions, 7 type catalogue, 10 questions with defaults, 13 "For the architect") → `docs/features/F-005-payments-dues/01-requirements.md` US-15 to US-17 and `06-manager-review.md` ruling 2 (tenant view) → ADR-011, ADR-012 → `docs/FEATURE_REGISTRY.md` (rows in requirements section 11) → the latest note in `docs/features/F-010-notification-service/HANDOFF.md` (business-analyst → architect, 2026-12-21).
> 2. Work on branch `feature/F-010-notification-service` (`git switch feature/F-010-notification-service`). It is stacked on `feature/F-005-payments-dues` (ADR-011); its pull request merges after PR #20. Never commit to `housing_society_1`.
> 3. Check before starting: `01-requirements.md` exists, the F-010 status is Requirements done, and the working tree is clean. If any is false, stop and report BLOCKED. Use the defaults of Q1 to Q20 unless the product owner has written other answers in section 10.
> 4. Your task: design one generic notification service (in-app inbox, push through FCM, e-mail; Templates in en, hi, mr; Preferences; Society notification settings) plus the F-004/F-005 types → deliver `02-design.md` and ADR-016, committed and pushed on the feature branch.
> 5. Focus on: answer D-1 to D-20 and keep constraints C-1 to C-13 (section 13); use exactly the glossary names (section 0); make the contract generic for the "Later" types of section 1a (Urgent priority, not-before time, recipient rules wing / all residents / one per flat / guards, SMS and WhatsApp Channels) without building them; tasks with an estimate per slice A to E and an AC → task → test table for all 120 ACs. Reuse: `JavaMailSender` + Mailpit, `LoginCodeSenderGuard` and `RecordingLoginCodeSender` patterns, `TextRules` / `@SafeText` + `safe-text.json`, `BillingVisibility`, `FlatBillingFacts.billViewerLinks`, `DuesService`, `FlatAccountService`, `reminder.*` keys, `BillingAutoRunJob` pattern, `AuditLog`, `HmacHasher`, list kits, `AppShell`, `ProfileScreen`, `newRequestKey()`. Watch out: tenant amounts (BR-6, AC-14.5, the F-005 SEC-1 lesson: check every refinement against section 4a), exactly one Notification per Recipient and request key after commit (two servers, restarts), the bill-run budget (AC-1.6), one source for the reminder wording (D-4), real push not checkable on phones now (Q13, stand-in sender, DC-10).
> 6. Finish with `plan-check`, `handoff` and your own ▶ START NEXT AGENT block.

---
## 2026-12-21 — architect → developer
**Feature:** F-010 Notification service  **Stage result:** DONE
**Plan status set to:** Design done
**Branch:** `feature/F-010-notification-service` (base `housing_society_1`; **no longer stacked**: PR #20 is merged and `origin/housing_society_1` is merged into this branch at `f2999bf`)  **Last commit:** this stage's commit `F-010: design — 02-design.md, ADR-016, V18 SQL, ADR-007/012 amended, DC-10 to B-007`  **Pushed:** yes

### What I did
- Wrote `02-design.md`: D-1 to D-20 answered (section 0.1), C-1 to C-13 kept (0.3), **name-mapping table glossary → Java / table / API / TS** (0.2), contract and **recipe "how a later feature adds a Notification type"** (2.2, 2.3), 16 + 5 endpoints (3.1), data model (4), backend (5), front-end (6), security (7), jobs (8), **28 tasks T-A1 to T-END, 27.25 developer days** (A 9.25, B 3.25, C 4.75, D 3.5, E 5.5, End 1.0; cut options about 3.4 days), tester and security-tester instructions, Manager checklist, refinements R-1 to R-12, **AC → task → test table for all 120 ACs** (section 14).
- `design-sql/V18__notifications.sql`: 8 society tables (RLS, grants, composite keys), 1 technical table, `person.email_confirmed_at`, 4 narrow functions; **applied after V1–V17 on a scratch PostgreSQL 16.16** and checked (ON CONFLICT, CHECKs, SKIP LOCKED, cascades, column-list SET NULL, functions as `hsp_app`, RLS empty without a society); scratch container removed.
- New **ADR-016** (outbox in PostgreSQL, types contributed as beans, per-recipient values from the owning feature, native push: FCM for Android, APNs for iOS). ADR-007 (lists) and ADR-012 (4 functions) amended; `ARCHITECTURE.md` updated (module row, diagram, notifications, jobs).
- Requirements: section 10 answers recorded ("defaults OK", product owner 2026-12-21) and a dated note that the branch is no longer stacked. Plan: F-010 row → Design done with estimate, stacking note corrected; one risk line (iOS push / at-most-once); **DC-10 added to B-007**. Registry planned row points to the design.

### Self-verification
- Input items covered: D-1 to D-20 20/20 (design 0.1), C-1 to C-13 13/13 (0.3; C-12 no longer applies), 120/120 ACs mapped to task, place and test (section 14, checked by script against `01-requirements.md`), every reuse item named in the prompt verified in code (section 1).
- ⚠️ Requirements name `DuesService`: no such class exists; the code has `DuesListService` (committee list) and `MyDuesService` (resident view). The design uses those; T-END fixes the registry row.
- ⚠️ R-4: iOS push needs APNs (FCM cannot send to the native iOS token); `ApnsPushSender` is T-C3, a cut option.

### Instructions for developer
1. Read: `CLAUDE.md` → `02-design.md` section 9 (tasks, order, traps) → sections 0 to 8 → `design-sql/V18__notifications.sql` → ADR-016 → `01-requirements.md` (glossary section 0, section 7 type catalogue) → F-005 `06-manager-review.md` ruling 2.
2. Do: tasks in the order of design 9.1 (slice A, B, then T-D2, then C, D, E, End); copy V18 unchanged as `backend/src/main/resources/db/migration/V18__notifications.sql`; one commit per task; deliver `03-dev-notes.md` with the 120-row AC table and the timing numbers of `NotificationTimingIT` and the reminder job.
3. Reuse: `JavaMailSender` + Mailpit, `LoginCodeSenderGuard` / `RecordingLoginCodeSender` / `LoginCodeDispatcher` patterns, `TextRules` (+ `neutralise`), `safe-text.json`, `BillingVisibility`, `FlatBillingFacts.billViewerLinks`, `MyDuesService` (extract `flatDues`), `DuesListService` (extract `flatIds`), `FlatAccountService`, `reminder.*` keys + `buildReminderText`, `BillingAutoRunJob` / `BillingSocietyStore` pattern, `AuditLog`, `HmacHasher`, `AdvisoryLock`, `InrFormat`, `ListPage`/`DataTable`/`FilterBar`/`ListScreen`/`useListState`, `AppShell`, `ProfileScreen`, `useCountdown`, `newRequestKey()`.
4. Watch out for (design 9.3): `request` only inside the caller's transaction and only one insert; tenant amounts only from `MyDuesService.flatDues(link)`, no "Other dues", opening or advance line anywhere (BR-6, F-005 SEC-1); never read `Person`/`FlatLink` from `com.hsp.notification` (ports only); `runAs` outside transactions; interrupted sends are never retried; the e-mail code is never stored readable (Delivery pre-claimed); push token never in answers or logs; quiet hours with the injected `Clock`; bill run at 06:00 IST is inside quiet hours; do not weaken F-004/F-005 tests.

### Open questions / blockers
- None blocking the build. Refinements R-1 to R-12 (design 13.1) → for the Manager. Firebase project and Apple Developer membership before DC-10 (Q13) → product owner, only for the phone checks.

## ▶ START NEXT AGENT
| | |
|---|---|
| **Next agent** | `developer` |
| **Feature** | F-010 Notification service, folder `docs/features/F-010-notification-service/` |
| **Branch** | `feature/F-010-notification-service` (base `housing_society_1`; no longer stacked) |
| **Ready to start?** | ✅ Yes: `02-design.md`, `design-sql/V18__notifications.sql` and ADR-016 exist, committed and pushed; status Design done; Q1 to Q20 answered "defaults OK" |
| **Command** | `/next-step F-010` |
| **Waiting on you** | none for the build. Later, before the phone checks (DC-10 in B-007): a Firebase project, and for the iPhone an Apple Developer membership (Q13). The Manager rules on refinements R-1 to R-12 at review |

**Copy-paste prompt:**
> Use the **developer** agent for **F-010 Notification service** (`docs/features/F-010-notification-service/`).
> 1. Read first: `CLAUDE.md` → `docs/features/F-010-notification-service/02-design.md` (section 9 tasks, order and traps first, then sections 0 to 8, the name-mapping table 0.2 and the recipe 2.3) → `design-sql/V18__notifications.sql` → `docs/decisions/ADR-016-notification-service.md` → `01-requirements.md` (glossary section 0, type catalogue section 7, business rules section 4) → `docs/features/F-005-payments-dues/06-manager-review.md` ruling 2 → the latest note in `HANDOFF.md` (architect → developer, 2026-12-21).
> 2. Work on branch `feature/F-010-notification-service` (`git switch feature/F-010-notification-service`). It is no longer stacked (PR #20 merged). Never commit to `housing_society_1`.
> 3. Check before starting: `02-design.md` exists, the F-010 status is Design done, and the working tree is clean. If any is false, stop and report BLOCKED.
> 4. Your task: build the notification service and the F-004/F-005 notification types as designed (tasks T-A1 to T-END, about 27 developer days, one commit per task, pushed) → deliver code, tests and `03-dev-notes.md` with all 120 ACs marked with evidence, committed and pushed on the feature branch.
> 5. Focus on: slice A first (V18 copied unchanged, RlsInventoryIT, GuardRails lists, `NotificationService.request` as one outbox insert in the caller's transaction, worker with `SKIP LOCKED`), then B, T-D2, C, D, E, End. Use exactly the glossary names of the name-mapping table (design 0.2). Reuse: `JavaMailSender` + Mailpit, the `LoginCodeSenderGuard` / `RecordingLoginCodeSender` / `LoginCodeDispatcher` patterns, `TextRules` (add `neutralise`), `safe-text.json`, `BillingVisibility`, `FlatBillingFacts.billViewerLinks`, `MyDuesService` (extract `flatDues`), `DuesListService` (extract `flatIds`), `FlatAccountService`, `reminder.*` keys and `buildReminderText`, the `BillingAutoRunJob` pattern, `AuditLog`, `HmacHasher`, `AdvisoryLock`, `InrFormat`, the list kits, `AppShell`, `ProfileScreen`, `newRequestKey()`. Watch out: tenant amounts only through `MyDuesService.flatDues(link)` (no "Other dues", opening or advance text in any tenant message: BR-6, F-005 SEC-1); exactly one Notification per Recipient and request key, after commit, with two servers and restarts; bill-run budget at most +20 % (`NotificationTimingIT`); one source for the reminder wording (`reminder-text.json` fixture + parity test); the e-mail code never stored readable; push token never in answers or logs; real push cannot be checked on a phone now (recording sender, fake FCM/APNs servers; DC-10 stays open in B-007); do not weaken any F-004/F-005 test; report the CI run id of your last push.
> 6. Finish with `plan-check`, `handoff` (next: tester) and your own ▶ START NEXT AGENT block.
