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

---
## 2026-12-21 — developer → tester
**Feature:** F-010 Notification service  **Stage result:** PARTIAL (slice A of A to E, as asked: core and inbox)
**Plan status set to:** Dev slice A done
**Branch:** `feature/F-010-notification-service`  **Last commit:** `F-010: dev — slice A dev notes, plan status, handoff`  **Pushed:** yes

### What I did
- T-A1 to T-A8 built and committed one by one (`0ab1a09`, `b228b52`, `a6fff1d`, `70e90b9`, `c1764c2`, `2cfb4be`, `b135a97`, `51cb3ad`), then `08fca03` and the last commit (fixes after the full runs, see dev notes 6.12 and 6.16).
- V18 copied unchanged; outbox insert in the caller's transaction (`ON CONFLICT DO NOTHING`, `MANDATORY`), after-commit wake, expansion to one Notification per Recipient, Templates in en/hi/mr with `SafeMessageText`, Deliveries with lease, retries 1/5/30 min and "interrupted is never retried", two-server claims with `SKIP LOCKED`, inbox API N1 to N5 with the BR-17 filter, web bell + inbox pages, mobile inbox + count on home, clean-up job (inbox 12 months, log 90 days).
- `03-dev-notes.md` with the slice A AC table (36 ✅, 2 ⚠️, 0 ❌), 15 deviations + 1 test-set-up fix, limitations; registry updated (new F-010 section).

### Self-verification
- Slice A ACs: 36 ✅, 2 ⚠️ (AC-4.6: billing source access is T-E1; AC-8.6: the 10 s provider limits belong to the real senders, T-B1/T-C2), 0 ❌. ACs of slices B to E: not started.
- Results: backend 514 unit + 849 integration (1 skipped, F-003 BUG-5), 0 failed; shared 456/456, web 270/270, mobile 190/190; lint, typecheck, format:check clean. CI: run 50737228043 (`08fca03`) success; the run of the last commit is in the developer's final report (check `gh run list --branch feature/F-010-notification-service`).
- ⚠️ Screens checked by component tests only, not in a browser at 390 px / 1280 px and not in hi/mr.

### Instructions for tester (slice A only)
1. Read: `CLAUDE.md` → `03-dev-notes.md` (sections 4 to 8) → `02-design.md` sections 9.1 (slice A rows), 10.1 (tester plan) and 14 (AC rows with T-A tasks) → `01-requirements.md` US-1 to US-4, US-8, US-13 (AC-13.5), US-18.
2. Do: test slice A against its ACs (list in dev notes 8.1). Focus: exactly one Notification per Recipient and request key after commit (same key twice, two concurrent workers, restart with an open attempt, lease expiry); a rolled-back change leaves no request; a resident sees only his own inbox (another person, the committee, another society: 404; ended link hidden); hostile Values (control, bidi, line breaks, `$1`, `{x}`) in every Channel text; retention. Open the inbox in the web app at 390 px and 1280 px and in hi/mr (not done by me).
3. How to run: `cd backend && mvn -q verify` (Docker needed); slice A only: `mvn -q -Dtest=NoTest -Dit.test='Notification*IT,DeliveryWorker*IT,SlowProviderIT,InboxIT,RecipientFinderIT' -Dsurefire.failIfNoSpecifiedTests=false -Dfailsafe.failIfNoSpecifiedTests=false verify`; front-end `pnpm test`, `pnpm lint`, `pnpm typecheck`. Test data: tests build their own societies (`NotificationWorld`, `TestLogin`); the worker is off in tests, call `NotificationTestSupport.process(society)`; test types `TEST_NOTICE`, `TEST_INBOX_ONLY`, `TEST_BROKEN`, `TEST_TENANT_SWITCH`, `TEST_AUDIENCE` (`NotificationTestTypes`, profile `test`); PUSH/EMAIL go to `RecordingSender` beans. In a running app PUSH/EMAIL are `SKIPPED NOT_SET_UP` (no real sender before slices B, C) and no feature requests notifications yet (slice E).
4. Least sure about: (a) the worker-to-database timing under real load (the two-server test uses 1,000 requests in one society; many societies at once are untested); (b) the `ChannelSender` SPI shape I chose (dev notes 6.4: an exception = permanent `PROVIDER_ERROR`, no answer in 30 s = `INTERRUPTED`); (c) the inbox visibility rule for an owner whose link ended and who is again a tenant of the same flat (covered by the shared `visibleFrom`, one test); (d) the screens at small widths.

### Open questions / blockers
- None for slice A. hi/mr texts are drafts for the product owner (Q11). Refinements R-1 to R-12 and developer deviations → Manager.

## ▶ START NEXT AGENT
| | |
|---|---|
| **Next agent** | `tester` |
| **Feature** | F-010 Notification service, folder `docs/features/F-010-notification-service/` |
| **Branch** | `feature/F-010-notification-service` |
| **Ready to start?** | ✅ Yes, for slice A: code, tests and `03-dev-notes.md` committed and pushed; status Dev slice A done |
| **Command** | `/next-step F-010` |
| **Waiting on you** | Nothing for slice A testing. Decide whether the tester checks slice A now or the developer goes on with slice B first. Later: hi/mr Template texts (Q11), Firebase project and Apple membership before the phone checks (Q13, DC-10) |

**Copy-paste prompt:**
> Use the **tester** agent for **F-010 Notification service** (`docs/features/F-010-notification-service/`), **slice A only (core and inbox, T-A1 to T-A8)**.
> 1. Read first: `CLAUDE.md` → `docs/features/F-010-notification-service/03-dev-notes.md` (sections 4 to 8) → `02-design.md` sections 9.1 (slice A), 10.1 (tester plan) and 14 (rows with T-A tasks) → `01-requirements.md` US-1 to US-4, US-8, AC-13.5, US-18 → the latest note in `HANDOFF.md` (developer → tester, 2026-12-21).
> 2. Work on branch `feature/F-010-notification-service` (`git switch feature/F-010-notification-service`). Never commit to `housing_society_1`, never force-push, never use `--no-verify`.
> 3. Check before starting: `03-dev-notes.md` exists, the F-010 status is Dev slice A done, and the working tree is clean. If any is false, stop and report BLOCKED.
> 4. Your task: test slice A against its ACs (dev notes 8.1) → deliver `04-test-report.md` (round 1, slice A) with new tester tests where coverage is thin, committed and pushed on the feature branch.
> 5. Focus on: exactly one Notification per Recipient and request key after commit (same key twice, two concurrent workers, restart and lease expiry, an interrupted send never retried); a rolled-back change leaves no request; residents see only their own inbox (another person, the committee, another society, an ended link); hostile Values in every Channel text (`safe-text.json` cases, line breaks in one-line fields, `$1`, `{x}`); retention (12 months inbox, 90 days log); the inbox and bell on the web at 390 px and 1280 px and in hi/mr; mobile inbox and home count. One full run per testing round plus CI (lighter testing rule). Do not weaken any F-004 or F-005 test. Stop any servers you start. Slices B to E are not built: do not report their ACs as defects.
> 6. Finish with `plan-check`, `handoff` and your own ▶ START NEXT AGENT block.

---
## 2026-12-21 — tester → developer
**Feature:** F-010 Notification service  **Stage result:** FAIL (slice A round 1: 1 Major)
**Plan status set to:** Rework – dev (slice A)
**Branch:** `feature/F-010-notification-service`

### What I did
- Full backend run (514 + 849 green), front-end suites, lint, typecheck, format. New `NotificationTesterIT` (10 tests) and Playwright `tester-f010.spec.ts` (4 specs, en/hi/mr at 390 and 1280 px, screenshots in `screenshots-qa/`). Report: `04-test-report.md`.
- Double sends, rollback, own inbox, hostile text, retention, several societies: all pass except BUG-1.

### Defects to fix
- **BUG-1 (Major):** a NUL character in a Value makes `NotificationService.request` throw (jsonb refuses `\u0000`) and aborts the caller's transaction (AC-3.1). Strip NUL (or run the safe-text rule) before the request row is written. Then remove `@Disabled` from `NotificationTesterIT.nulInAValueMustNotBreakTheCallersTransaction` and run it.

### Open for the Manager
- Observation 2 (former owner, now tenant, sees owner-time items, design R-6) before slice E; `UNKNOWN_TYPE` in a rolling deployment.

## ▶ START NEXT AGENT
| | |
|---|---|
| **Next agent** | `developer` |
| **Feature** | F-010 Notification service, folder `docs/features/F-010-notification-service/` |
| **Branch** | `feature/F-010-notification-service` |
| **Ready to start?** | ✅ Yes: `04-test-report.md` committed and pushed; status Rework – dev (slice A) |
| **Command** | `/next-step F-010` |
| **Waiting on you** | Nothing. Tell the developer whether to go on with slice B after BUG-1 |

**Copy-paste prompt:**
> Use the **developer** agent for **F-010 Notification service** (`docs/features/F-010-notification-service/`), rework of slice A.
> 1. Read first: `CLAUDE.md` → `04-test-report.md` (section 2, BUG-1, and section 5) → the latest note in `HANDOFF.md` (tester → developer, 2026-12-21).
> 2. Work on branch `feature/F-010-notification-service`. Never commit to `housing_society_1`.
> 3. Check before starting: `04-test-report.md` exists and the working tree is clean.
> 4. Task: fix BUG-1 (NUL in a Value breaks `request`/`requestAll`), switch on `NotificationTesterIT.nulInAValueMustNotBreakTheCallersTransaction`, add a row to `03-dev-notes.md` section 9, push, report the CI run id. Then (if the product owner agrees) go on with slice B.
> 5. Do not weaken any test; run `mvn verify` once and `pnpm test`.
> 6. Finish with `plan-check`, `handoff` (next: tester for a short re-check, then security-tester slice A) and your own ▶ START NEXT AGENT block.


---
## 2026-12-21 — developer → tester (slice A rework, BUG-1)
**Branch:** `feature/F-010-notification-service`

### What I did
- BUG-1 fixed in `RequestCodec.storable`: a NUL in a text or multi-line Value is stored as U+0001 (JSON-safe), so the jsonb `placeholder_values` accepts it and the caller's transaction goes on (`request` and `requestAll`). The Safe message text rule (`TextRules.neutralise`) removes it at render time, with the AC-3.5 warning.
- Other columns checked: request key, type, source kind are pattern-checked; Recipient rule is UUIDs and enums; titles and bodies of notification, inbox item and delivery are rendered (cleaned) text; delivery and attempt `reason` are enums, so no provider error text is stored. Covered by the new test below.
- Tests: `nulInAValueMustNotBreakTheCallersTransaction` switched on; new `nulInABatchIsStoredAndEveryWrittenTextIsSafe`; the NUL cases of safe-text.json are back in `hostileValuesAreSafeInEveryChannelText`. No test weakened.
- Results: `mvn -q verify` green (539 unit, 860 IT, 1 skipped = F-003 `PeopleTesterIT` BUG-5, not mine); `pnpm test` green; slice B not started.

### For the tester (short re-check)
Run `NotificationTesterIT` (11 tests, 0 skipped), `NotificationProcessingIT`, `NotificationRequestIT`. Least sure: only Value text can carry a NUL today; if a later feature adds a free-text column to F-010, it needs the same check.

## ▶ START NEXT AGENT
| | |
|---|---|
| **Next agent** | `tester` (short re-check of BUG-1), then `security-tester` for slice A |
| **Feature** | F-010 Notification service, folder `docs/features/F-010-notification-service/` |
| **Branch** | `feature/F-010-notification-service` |
| **Ready to start?** | ✅ Yes: fix committed and pushed; status Rework done – slice A, tester re-check |
| **Command** | `/next-step F-010` |
| **Waiting on you** | Nothing. Slice B waits for the product owner's go |

**Copy-paste prompt:**
> Use the **tester** agent for **F-010 Notification service** (`docs/features/F-010-notification-service/`), short re-check of BUG-1 (slice A).
> 1. Read first: `CLAUDE.md` → `03-dev-notes.md` section 9 → `04-test-report.md` BUG-1 → latest note in `HANDOFF.md` (developer → tester, 2026-12-21).
> 2. Work on branch `feature/F-010-notification-service`. Never commit to `housing_society_1`, never force-push, never `--no-verify`.
> 3. Check before starting: status is "Rework done – slice A, tester re-check" and the working tree is clean.
> 4. Task: re-test BUG-1 (NUL in a Value, `request` and `requestAll`, every written text column, the warning without the text), close it in `04-test-report.md` (round 2), run the affected tests plus CI.
> 5. Finish with plan-check, handoff (next: security-tester for slice A) and your own ▶ START NEXT AGENT block.


---
## 2026-12-21 — tester → security-tester (slice A, round 2: BUG-1 closed)
**Branch:** `feature/F-010-notification-service`

### What I did
- Re-tested BUG-1 on `458263d` (CI run 50749508834 green). The NUL stored as U+0001 never shows: not in the inbox API JSON (list, item), not in the push and e-mail texts, not in any written column; the AC-3.5 warning names request, type and placeholder, not the text; the caller's transaction commits (`request` and `requestAll`). **BUG-1 closed, verdict PASS** (`04-test-report.md` section 9).
- New test `NotificationTesterIT.storedMarkerOfANulIsNeverSeenInAnyOutput`; `NotificationTesterIT` 12 of 12 green, other notification ITs green. `pnpm test`: shared 456, mobile 190, web 267 plus 3 timeouts of F-003 files under load (15 of 15 green alone). Typecheck and format green. `pnpm lint` fails only because of three untracked agent worktrees in `.claude/worktrees/`; project code is clean.

### For the security tester (slice A)
- Look at: the U+0001 marker idea (a reader of `placeholder_values` that does not render), own-inbox rules (BR-17), RLS of the V18 tables as `hsp_app`, log content (ids only), hostile text in every Channel text.
### For the Manager (from tester round 1, not defects)
- Observation 1: the developer's "least sure" items (several societies, `ChannelSender` SPI) checked, no objection. Observation 2 (design R-6): a former owner who is now a tenant of the same flat sees owner-time items; decide before slice E (money types). Also: `.claude/worktrees` should be git-ignored and eslint-ignored.

## ▶ START NEXT AGENT
| | |
|---|---|
| **Next agent** | `security-tester` (slice A) |
| **Feature** | F-010 Notification service, folder `docs/features/F-010-notification-service/` |
| **Branch** | `feature/F-010-notification-service` |
| **Ready to start?** | ✅ Yes: `04-test-report.md` (round 1 and round 2) committed and pushed; status Testing slice A done |
| **Command** | `/next-step F-010` |
| **Waiting on you** | Nothing. Slice B waits for the product owner's go |

**Copy-paste prompt:**
> Use the **security-tester** agent for **F-010 Notification service** (`docs/features/F-010-notification-service/`), slice A only (core and inbox, T-A1 to T-A8).
> 1. Read first: `CLAUDE.md` → `02-design.md` (security parts, section 14 rows with T-A tasks) → `03-dev-notes.md` sections 4 to 9 → `04-test-report.md` (sections 5 and 9) → the latest note in `HANDOFF.md` (tester → security-tester, 2026-12-21).
> 2. Work on branch `feature/F-010-notification-service`. Never commit to `housing_society_1`, never force-push, never `--no-verify`.
> 3. Check before starting: status is "Testing slice A done" and the working tree is clean.
> 4. Task: security review of slice A: own-inbox access (other person, committee, other society, ended link), RLS of the V18 tables as `hsp_app`, the U+0001 marker of BUG-1 (nothing that reads `placeholder_values` may show it), hostile text in every Channel text, log content (ids only, no texts or addresses), double sends, retention. Slices B to E are not built; do not report their ACs. Deliver `05-security-report.md` (slice A) with own tests, committed and pushed.
> 5. Stop any server you start, by process id. Do not weaken any test. One full run plus CI.
> 6. Finish with plan-check, handoff (next: manager, or developer if a Critical/High finding) and your own ▶ START NEXT AGENT block.


---
## 2026-12-21 — security-tester → manager (slice A)
**Feature:** F-010 Notification service  **Stage result:** DONE (PASS WITH RISKS)
**Plan status set to:** Security slice A done
**Branch:** `feature/F-010-notification-service`  **Last commit:** the commit "F-010: security — slice A ..." that carries this note  **Pushed:** yes

### What I did
- Security review of slice A (T-A1 to T-A8): own-inbox access for six roles, another society, ended link, guessed ids and extra parameters; V18 tables and the four functions as `hsp_app`; NUL marker; hostile and very long texts; logs; double sends and the lease; retention; permission matrix; dependencies. Report: `05-security-report.md`.
- Result: 0 Critical, 0 High, 0 Medium, 3 Low (SEC-1 R-6, SEC-2 UNKNOWN_TYPE, SEC-3 no DB guard against UPDATE of sent texts), 5 observations.
- 16 new tests in `NotificationSecurityTesterIT`, all green; the notification, inbox, delivery and RLS classes re-run green; `pnpm audit --prod` and `pnpm audit`: none. No existing test changed.

### Self-verification
- Checklist items 1, 3, 4, 5, 9, 10 covered; 2, 6, 7, 11 N/A with reason; 8 note (B-004). Slices B to E not reviewed, no AC of theirs reported.

### Instructions for manager
1. Read: `05-security-report.md` sections 2, 4, 5; `04-test-report.md` 5 and 9.
2. Rule on **R-6** (SEC-1): recommended R-6a = money items of a flat stay visible only while the person still holds the relation he was selected by (store `audience_relations`, built in T-E1); otherwise Medium gate for slice E.
3. Rule on **UNKNOWN_TYPE** (SEC-2): recommended = stay PENDING with a growing `not_before`, FAILED after 24 hours; until built, deploy new types only after all servers run the new version.
4. SEC-3: add to B-042 (database guard against UPDATE of payments and notification texts).
5. Hints for later slices: OBS-2 (clear `placeholder_values` of a DONE request when money types arrive), OBS-5 and OBS-1 (slice C: hash for `release_push_token` computed on the server, token never in answers or logs).
6. Watch out: the parallel slices B, C and D must keep every slice A test as it is; the two recorded-behaviour tests are changed only together with a ruling.

### Open questions / blockers
- R-6 rule and UNKNOWN_TYPE rule → for manager.

## ▶ START NEXT AGENT
| | |
|---|---|
| **Next agent** | `manager` (slice A review and the two rulings) |
| **Feature** | F-010 Notification service, folder `docs/features/F-010-notification-service/` |
| **Branch** | `feature/F-010-notification-service` (base `housing_society_1`) |
| **Ready to start?** | ✅ Yes: `05-security-report.md` (slice A) committed and pushed; status Security slice A done; no Critical or High finding |
| **Command** | `/next-step F-010` |
| **Waiting on you** | none (the Manager rules on R-6 and UNKNOWN_TYPE; slices B to E are built in parallel and wait for their own stages) |

**Copy-paste prompt:**
> Use the **manager** agent for **F-010 Notification service** (`docs/features/F-010-notification-service/`), review of slice A (core and inbox).
> 1. Read first: `CLAUDE.md` → `05-security-report.md` (sections 2, 4, 5) → `04-test-report.md` (sections 5 and 9) → `03-dev-notes.md` (sections 6 to 8) → the latest note in `HANDOFF.md` (security-tester → manager, 2026-12-21).
> 2. Work on branch `feature/F-010-notification-service`. Never commit to `housing_society_1`.
> 3. Check before starting: `05-security-report.md` exists and the status is Security slice A done. If not, stop and report BLOCKED.
> 4. Your task: review slice A against its ACs and decide (a) rule R-6a for money items before slice E (SEC-1), (b) the rule for an unknown type in a rolling deployment (SEC-2), (c) whether SEC-3 joins B-042. Write the ruling in `06-manager-review.md` (slice A part).
> 5. Focus on: SEC-1 to SEC-3 (all Low, none blocks), observations OBS-1 to OBS-5 (OBS-2 and OBS-5 are hints for slices E and C). Reuse: the tests `r6_formerOwnerNowTenantStillSeesTheItemsOfHisOwnerTime` and `aRequestOfANewerVersionFailsForGoodAndDoesNotPoisonTheRound` are turned round on purpose when a rule is built.
> 6. Finish with `plan-check`, `handoff` and your own ▶ START NEXT AGENT block.


---
## 2026-12-21 — manager → main session (merge B, C, D) → tester (slices B to D)
**Feature:** F-010 Notification service  **Stage result:** slice A APPROVED (mode B, round 1); F-010 not Done
**Plan status set to:** Manager slice A approved
**Branch:** `feature/F-010-notification-service`  **Last commit:** the commit "F-010: manager — slice A review ..." that carries this note  **Pushed:** yes

### What I did
- Reviewed slice A against its 38 ACs and every stage input (developer, tester rounds 1 and 2, developer rework, security). Re-ran the slice A classes on `93dab13`: 93 unit + 81 integration tests green; CI 50755148753 green. Wrote `06-manager-review.md`.
- Rulings: (a) R-6a accepted, V19 `audience_relations` reserved for slice E; (b) UNKNOWN_TYPE stays PENDING with backoff, FAILED after 24 h; interim deployment rule in the Phase 1 phase-end checks; (c) SEC-3 joins B-042; (d) 16 deviations and R-1 to R-12 accepted (R-6 changed by R-6a); (e) OBS-2 to T-E0, OBS-5 to slice C + B-044. New task **T-E0** (1.5 days) first in slice E.
- Recorded the parallel sub-branches for slices B, C, D as a one-time exception with conditions (review 4f), and the product owner's tooling changes (`1184fbf`, `7e35ada`, Opus for developer slices A, C, E).

### Instructions for the main session (merge) and then the tester
1. When the three slice developers report done: merge `-slice-b`, `-slice-c`, `-slice-d` into `feature/F-010-notification-service` one at a time with merge commits (review 4f.3). Hot spots: `RolePermissions`, `ErrorCode`, `messages*.properties`, locale JSON, `openapi.json` + `schema.d.ts` (`pnpm api:sync`), `FEATURE_REGISTRY.md`, `GuardRails`, `RlsInventoryIT`. No migration may come in (V19 is slice E's).
2. Fold `03-dev-notes-slice-B/C/D.md` into `03-dev-notes.md`; check T-B2 brings the `NotificationDispatcher` and secret Values (dev 6.6); check whether T-C3 (APNs) is built or cut (R-4: if cut, tell the Manager for a backlog item).
3. One full run (`mvn -q verify`, `pnpm test`, lint, typecheck, format:check) and green CI on the merged head; every slice A test unchanged. Then set the status "Dev slices B–D done" and start the tester.
4. Tester focus: see the prompt below.

### Open questions / blockers
- None for the product owner now. Slices B, C, D still being built.

## ▶ START NEXT AGENT
| | |
|---|---|
| **Next agent** | main session (merge of slices B, C, D), then `tester` (slices B to D) |
| **Feature** | F-010 Notification service, folder `docs/features/F-010-notification-service/` |
| **Branch** | `feature/F-010-notification-service` (sub-branches `-slice-b`, `-slice-c`, `-slice-d` merge into it) |
| **Ready to start?** | ❌ Not yet for the tester: slices B, C and D are still being built (slice B has T-B1 only, slice C has no T-C3/T-C5 yet, slice D has no T-D3/T-D4 yet). The merge starts when all three developers report done |
| **Command** | merge as in review 4f.3, then `/next-step F-010` |
| **Waiting on you** | Nothing now. Optional: decide whether T-C3 (APNs) is built or cut (R-4) if the slice C developer asks |

**Copy-paste prompt (for the tester, once the merge, full run and CI are green):**
> Use the **tester** agent for **F-010 Notification service** (`docs/features/F-010-notification-service/`), slices B, C and D (e-mail, push, settings / test message / log; T-B1 to T-B4, T-C1 to T-C5, T-D1 to T-D4).
> 1. Read first: `CLAUDE.md` → `06-manager-review.md` (sections 4d, 4e, 4f) → `03-dev-notes.md` (merged slices B to D) → `02-design.md` 9.1, 10 and the section 14 rows with T-B, T-C, T-D tasks → `01-requirements.md` US-5 to US-7, US-9 to US-13 → the latest note in `HANDOFF.md`.
> 2. Work on branch `feature/F-010-notification-service`. Never commit to `housing_society_1`, never force-push, never `--no-verify`.
> 3. Check before starting: the three slices are merged, the merged dev notes exist, the full run and the CI run of the merged head are green, the working tree is clean. If not, stop and report BLOCKED.
> 4. Task: test slices B to D against their ACs; deliver `04-test-report.md` (round 3: slices B to D) with new tester tests where coverage is thin, committed and pushed.
> 5. Focus on: a real sender returns TEMPORARY only when nothing was delivered (dev 6.4); secret Values (confirmation code) never stored; push token never in answers, logs, attempts, `toString` (OBS-5); quiet hours with the clock; preferences per role (AC-9.6); test message per-Channel result; log filtered by category for the Treasurer, addresses masked; every slice A test still green and unchanged. Screens at 390 / 1280 px in en, hi, mr. Slice E is not built: do not report its ACs.
> 6. Finish with plan-check, handoff and your own ▶ START NEXT AGENT block.


---
## main session -> tester (slices B to D merged, 2026-12-21)
Status: slices B (e-mail), C (push, incl. T-C3 APNs) and D (settings, test message, log) merged into `feature/F-010-notification-service` one at a time with merge commits (B ca10364, C 8ee3d97, D d64ba7b), as section 4f of the Manager review requires. `openapi.json` / `schema.d.ts` regenerated with `pnpm api:sync` after each merge. The three slice notes are folded into `03-dev-notes.md` section 10 (10.B, 10.C, 10.D); registry rows for C and D added.
Fixed at merge: slice B had a second top-level `hsp:` key in `application-dev.yml` (folded into the existing block); CI backend failed on SQLSTATE 53300 (too many connections): the test PostgreSQL now allows 300 connections and idle test pools shrink (480ee18, test-only); two `EmailConfirmSection` tests also found the alert of slice D's settings section: scoped to their own section (91b85cf, expected texts unchanged).
Evidence: full local `mvn verify` on d64ba7b: 579 unit + 955 IT, 0 failed, 1 old skip; CI 50774328318 green on 91b85cf (backend, frontend, e2e); `pnpm typecheck`, `lint`, `format:check` clean.
For the tester, beyond the prompt in the Manager note:
1. The screens of B, C and D were never seen in a browser (servers were forbidden during the parallel build). Check the profile (e-mail confirmation, notification settings, test message), the reminder section in billing settings, the notification log and "last reminder" on the flat account at 390 / 1280 px in en, hi and mr.
2. The slice C developer suspects a slice A issue: `DeliveryWorker` sets the wait limit once per batch, so with a slow provider, Deliveries still queued in the 4-thread pool may be marked INTERRUPTED without being sent (lost, never duplicated). Confirm or refute it with a test.
3. Mobile jest suites time out under heavy parallel load and pass on a rerun. Note it if it repeats.
4. The Treasurer categories and `DUES_*` codes of slice D are string constants until slice E.

▶ START NEXT AGENT
Next agent: tester (slices B to D). Ready: ✅. Command: /next-step F-010. Waiting on you: nothing.


---
## 2026-12-21 — tester → developer (slices B to D, round 3)
**Feature:** F-010 Notification service  **Stage result:** FAIL (2 Major, 2 Minor)  **Plan status set to:** Rework – dev (slices B to D)
**Branch:** `feature/F-010-notification-service`  **Last commit:** the commit "F-010: test — slices B to D round 3 ..." that carries this note  **Pushed:** yes

### What I did
- Tested the 55 ACs of slices B, C, D against the requirements: 49 ✅, 5 ⚠️, 1 ❌. Added 4 backend tests (token in no table, two persons one phone at once, log search by address, code mail with all switches Off), 1 disabled repro (BUG-2), 4 Playwright specs (real e-mail confirmation, test message, log, then all new screens in en/hi/mr at 1280 and 390 px, 30 screenshots) and one skipped i18n guard (BUG-3).
- One full run: backend 612 unit + 960 IT green (2 skipped), `pnpm test` 473 / 214 / 296, lint, typecheck, format clean. Servers stopped by PID, test database dropped.

### Defects (details in `04-test-report.md` section 10.2)
- **BUG-2 (Major)** `DeliveryWorker.send`: one `waitUntil` per batch; slow but working provider => Deliveries marked Failed INTERRUPTED, some never sent. Test `DeliveryWorkerWaitTesterIT` (`@Disabled`): switch on with the fix.
- **BUG-3 (Major)** `hi.json` and `mr.json` block `emailConfirm` (14 keys each) is mojibake. Test `packages/shared/i18n/textEncoding.tester.test.ts` (`it.skip`): switch on with the fix.
- BUG-4 (Minor) notification log table at 390 px; BUG-5 (Minor) settings row layout at 1280 px.

### Next steps
1. Developer fixes BUG-2 and BUG-3 (BUG-4, BUG-5 if cheap), switches on the two tests, one full run, CI.
2. Tester short re-check, then security-tester for slices B to D (not before: the Manager rule is that a Major blocks).

### Open questions / blockers
- None for the product owner. Observation for the Manager: a busy second phone is never retried (acceptable).

## ▶ START NEXT AGENT
| | |
|---|---|
| **Next agent** | `developer` (rework of slices B to D: BUG-2 and BUG-3; BUG-4 and BUG-5 if cheap) |
| **Feature** | F-010 Notification service, folder `docs/features/F-010-notification-service/` |
| **Branch** | `feature/F-010-notification-service` |
| **Ready to start?** | ✅ Yes: `04-test-report.md` section 10 committed and pushed |
| **Command** | `/next-step F-010` |
| **Waiting on you** | nothing |

**Copy-paste prompt:**
> Use the **developer** agent for **F-010 Notification service** (`docs/features/F-010-notification-service/`), rework of slices B to D.
> 1. Read first: `CLAUDE.md` → `04-test-report.md` section 10 (10.2, 10.3) → the latest note in `HANDOFF.md`.
> 2. Work on branch `feature/F-010-notification-service`. Never commit to `housing_society_1`, never force-push, never `--no-verify`.
> 3. Check before starting: `04-test-report.md` section 10 exists and the working tree is clean.
> 4. Task: fix BUG-2 (`DeliveryWorker.send`: wait per Delivery from its own start; Deliveries never started go back to Queued; switch on `DeliveryWorkerWaitTesterIT`) and BUG-3 (rewrite the 14 `emailConfirm` texts of hi.json and mr.json in UTF-8; switch on `textEncoding.tester.test.ts`); BUG-4 and BUG-5 if cheap. Add rows to `03-dev-notes.md` section 9, push, report the CI run id.
> 5. Do not weaken any test; one full `mvn verify` and `pnpm test`.
> 6. Finish with `plan-check`, `handoff` (next: tester short re-check, then security-tester slices B to D) and your own ▶ START NEXT AGENT block.


---
## 2026-12-21 — developer → tester (rework round 3, slices B to D: BUG-2 to BUG-5)
**Feature:** F-010 Notification service  **Stage result:** Rework done  **Plan status set to:** Rework done – slices B to D, tester re-check
**Branch:** `feature/F-010-notification-service`  **Commits:** `2323e3b` BUG-2, `23c3237` test precision fix, `5335dfb` BUG-3, `9595983` BUG-4, `8bb8c17` BUG-5, then the notes commit that carries this note  **Pushed:** yes

### What I did (details in `03-dev-notes.md` section 9 and 9.1)
- **BUG-2 (Major)** `DeliveryWorker.send`: every provider call is a `SendTask` (waiting / started / withdrawn, one atomic state). The wait (`send-wait`, 30 s) counts from the call's own start. Started without an answer → Failed INTERRUPTED, never retried (R-1). Never started before the batch's start limit (`lease - 2 x send-wait` = 60 s by default) → `NotificationStore.requeueNotStarted`: lease freed only while still held, `attempt_count - 1`, the open attempt soft-deleted; another round or server sends it once. A round that re-queued ends `sendDue`. Tests: `DeliveryWorkerWaitTesterIT` (switched on), `DeliveryWorkerWaitIT` (12 slow pushes all Sent once; a hanging call is the only INTERRUPTED one, call count 1, never retried), `DeliveryWorkerRequeueIT` (1 thread, lease 6 s: not-started ones Queued with attempt count 0 and no live attempt, then Sent once; two servers each Delivery once).
- **BUG-3 (Major)** the 14 `emailConfirm` texts of `hi.json`/`mr.json` rewritten in UTF-8 (drafts for the product owner; the old bytes were partly lost, so not decoded). All other locale keys and the backend `messages*`/`notifications*` bundles were clean. `textEncoding.tester.test.ts` switched on and widened to every locale file (found on disk) and every backend `.properties` file.
- **BUG-4 (Minor)** log at 390 px: time is the only column; type link, flat, Recipient and Channels stacked below (`stackOnSmall`); `DataTable` stacked lines now always wrap (registry row updated).
- **BUG-5 (Minor)** settings rows: one line per row; the Account reason on a line below.
- Flaky `TestNotificationIT.fourthInAnHourRefused` (100 ns clock vs microsecond `retryAt` on Windows): lower bound in microseconds.

### Evidence
- One full run on `8bb8c17`: backend unit 612 / 0 failed; IT 964 / 0 failed / 1 old skip. `pnpm test` shared 486, mobile 214, web 298 passed; typecheck, lint, format:check clean.
- Browser: your `tester-f010-bd.spec.ts` 4 of 4 on a new DB with the jar as `hsp_app`; screenshots in `screenshots-dev/S-F010bd-rework-*` (your `screenshots-qa` restored unchanged). Servers stopped by PID, DB dropped.
- CI run `50787778569` on `8bb8c17`: **success** (backend, frontend, e2e). The notes commit triggers one more run (docs only).

### What I am least sure about
1. The start limit `lease - 2 x send-wait` is my choice (design: lease 2 min, a call at most 10 s); with batch 50 and 4 threads a call may average up to 4.8 s before the rest of the batch is re-queued (re-queued ones are sent in the next round, not lost).
2. The soft-deleted attempt row of a re-queued Delivery: invisible in the log (entity filter), visible to an owner-level SQL query (`deleted_at` set).
3. hi/mr texts are drafts (Q11).

### Next steps
1. Tester: short re-check of BUG-2 to BUG-5 (prompt below).
2. Then security-tester for slices B to D.

### Open questions / blockers
- None. Product owner: the hi/mr e-mail confirmation texts are drafts to read.

## ▶ START NEXT AGENT
| | |
|---|---|
| **Next agent** | `tester` (short re-check of BUG-2 to BUG-5, slices B to D) |
| **Feature** | F-010 Notification service, folder `docs/features/F-010-notification-service/` |
| **Branch** | `feature/F-010-notification-service` |
| **Ready to start?** | ✅ Yes: fixes, notes and this note committed and pushed; CI `50787778569` green on the fix head |
| **Command** | `/next-step F-010` |
| **Waiting on you** | nothing (optional: read the hi/mr e-mail confirmation drafts) |

**Copy-paste prompt:**
> Use the **tester** agent for **F-010 Notification service** (`docs/features/F-010-notification-service/`), short re-check of rework round 3 (slices B to D: BUG-2 to BUG-5).
> 1. Read first: `CLAUDE.md` → `04-test-report.md` section 10.2 → `03-dev-notes.md` sections 9 (rows BUG-2 to BUG-5) and 9.1 → the latest note in `HANDOFF.md` (developer → tester, rework round 3).
> 2. Work on branch `feature/F-010-notification-service`. Never commit to `housing_society_1`, never force-push, never `--no-verify`.
> 3. Check before starting: the F-010 status is "Rework done – slices B to D, tester re-check", the working tree is clean, and the CI run of the head is green. If not, stop and report BLOCKED.
> 4. Task: re-test BUG-2 to BUG-5 and append round 4 (re-check) to `04-test-report.md`, committed and pushed.
> 5. Focus on: BUG-2: no double send ever (R-1) and no loss with a slow provider: `DeliveryWorkerWaitTesterIT` (now on), `DeliveryWorkerWaitIT`, `DeliveryWorkerRequeueIT`; try your own case of a re-queued Delivery with two workers and a lease expiry, and a hanging call next to slow ones. BUG-3: hi/mr profile e-mail confirmation section readable on web (and the shared bundle for the phone); `textEncoding.tester.test.ts` on. BUG-4: notification log at 390 px in en/hi/mr (type link, Recipient, Channels readable, nothing cut). BUG-5: settings rows at 1280 px. Every slice A test unchanged. One full run plus CI (lighter-testing rule). Stop any servers you start.
> 6. Finish with `plan-check`, `handoff` (next: security-tester slices B to D if PASS, else developer) and your own ▶ START NEXT AGENT block.


---
## 2026-12-21 — tester → security-tester (round 4, re-check of BUG-2 to BUG-5, slices B to D)
**Feature:** F-010 Notification service  **Stage result:** PASS  **Plan status set to:** Testing done (slices B to D, round 4 re-check)
**Branch:** `feature/F-010-notification-service`  **Pushed:** yes

### What I did (details in `04-test-report.md` section 11)
- BUG-2 to BUG-5 re-tested: all closed, no new defect. Own cases for BUG-2 (`DeliveryWorkerRound4TesterIT`, 2 tests): a hanging call next to slow ones with two workers; a server stop mid-batch, then lease expiry and two workers. Every provider call count is at most 1; never-started Deliveries are Queued unsent, started ones INTERRUPTED.
- The two adjusted dev tests (`findAllByText`, microsecond lower bound) are not weakenings; no slice A, F-004 or F-005 test changed beyond additions.
- Full run: backend unit 612, IT 966 (1 old skip), `pnpm test` 486 / 214 / 298, typecheck, lint, format clean; Playwright 4 of 4 on a new database as `hsp_app` (servers stopped by PID, database dropped).

### Open (details in 11.6)
- Soft-deleted attempt row of a re-queued Delivery (hidden by `@SQLRestriction`, purged with the request): please look at the RLS and rights of `requeueNotStarted`.
- Log type text is not visibly a link (styling, Minor observation). hi/mr e-mail confirmation texts are drafts for the product owner.

## ▶ START NEXT AGENT
| | |
|---|---|
| **Next agent** | `security-tester` (slices B to D) |
| **Feature** | F-010 Notification service, folder `docs/features/F-010-notification-service/` |
| **Branch** | `feature/F-010-notification-service` |
| **Ready to start?** | ✅ Yes: round 4 committed and pushed; status Testing done (slices B to D) |
| **Command** | `/next-step F-010` |
| **Waiting on you** | nothing (optional: read the hi/mr e-mail confirmation drafts) |

**Copy-paste prompt:**
> Use the **security-tester** agent for **F-010 Notification service** (`docs/features/F-010-notification-service/`), slices B to D (e-mail, push, settings / test message / log).
> 1. Read first: `CLAUDE.md` → `02-design.md` (security sections, 5.4, 9.2 to 9.4) → `03-dev-notes.md` sections 9, 9.1 and 10 → `04-test-report.md` sections 10 and 11 → `05-security-report.md` (slice A) → the latest note in `HANDOFF.md` (tester → security-tester).
> 2. Work on branch `feature/F-010-notification-service`. Never commit to `housing_society_1`, never force-push, never `--no-verify`.
> 3. Check before starting: status is "Testing done (slices B to D, round 4 re-check)", the working tree is clean, CI of the head is green. Otherwise stop and report BLOCKED.
> 4. Task: security review of slices B to D, append to `05-security-report.md`. Focus: secrets never stored or logged (push token, e-mail code, SMTP and FCM credentials), the e-mail confirmation (code hashing, 5 tries, 3 per hour, address change, two persons one address), header and text injection in e-mail and push, the strict-profile guards, device registration (other person, other society, logout), the notification log (masked addresses, Treasurer scope, 403 for the others, search never by address), test message limits, the new `requeueNotStarted` SQL and the soft-deleted attempt row (RLS, app role rights), dependency advisories (angus-mail, FCM and APNs clients). Tester tests `NotificationSlicesBDTesterIT` and `DeliveryWorkerRound4TesterIT` can be reused.
> 5. Slice E is not built: do not report its ACs. One full run plus CI (lighter testing); stop any servers you start.
> 6. Finish with `plan-check`, `handoff` (next: manager when PASS, else developer) and your own ▶ START NEXT AGENT block.


---
## 2026-12-21 — security-tester → manager (slices B to D)
**Feature:** F-010 Notification service  **Stage result:** PASS WITH RISKS (0 Critical, 0 High, 0 Medium, 3 Low)  **Plan status set to:** Security done (slices B to D)
**Branch:** `feature/F-010-notification-service`  **Pushed:** yes

### What I did (details in `05-security-report.md`, section "Slices B to D")
- Reviewed push token, e-mail code, SMTP / FCM / APNs secrets, confirmation, injection, guards, devices, log, settings, test message, `requeueNotStarted`, dependencies.
- Findings: SEC-4 (SMTP STARTTLS only optional), SEC-5 (Delivery put back unsent takes a second daily e-mail slot; repro disabled), SEC-6 (confirmation mail aim and shared daily cap). OBS-1 to OBS-5.
- OBS-5 (push token) and R-12 / OBS-1 (hash on the server) proven by test. `.gitleaksignore` additions are test fixtures only.
- Own tests: 15 (14 active, 1 disabled repro) in `NotificationSlicesBDSecurityTesterIT`, `DeliveryRequeueSecurityTesterIT`, `email/EmailHeaderSecurityTest`. pnpm audit and OSV clean.

### Open
- Manager rulings on SEC-4 to SEC-6 and the two observations to the backlog (see prompt).

## ▶ START NEXT AGENT
| | |
|---|---|
| **Next agent** | `manager` (slices B to D review) |
| **Feature** | F-010 Notification service, folder `docs/features/F-010-notification-service/` |
| **Branch** | `feature/F-010-notification-service` |
| **Ready to start?** | ✅ Yes: `05-security-report.md` (slices B to D) committed and pushed; status Security done (slices B to D); no Critical or High finding |
| **Command** | `/next-step F-010` |
| **Waiting on you** | nothing (optional: read the hi/mr e-mail confirmation drafts) |

**Copy-paste prompt:**
> Use the **manager** agent for **F-010 Notification service** (`docs/features/F-010-notification-service/`), review of slices B to D (e-mail, push, settings / test message / log).
> 1. Read first: `CLAUDE.md` → `05-security-report.md` (section "Slices B to D": verdict, findings SEC-4 to SEC-6, observations) → `04-test-report.md` (sections 10 and 11) → `03-dev-notes.md` (sections 9, 9.1, 10) → `06-manager-review.md` (slice A rulings) → the latest note in `HANDOFF.md` (security-tester → manager).
> 2. Work on branch `feature/F-010-notification-service`. Never commit to `housing_society_1`, never force-push, never `--no-verify`.
> 3. Check before starting: status is "Security done (slices B to D)", the working tree is clean, CI of the head is green. Otherwise stop and report BLOCKED.
> 4. Task: review slices B to D against their ACs and decide: (a) SEC-4 (two SMTP settings) before the first real mail host, (b) SEC-5 (daily e-mail slot counted for a Delivery put back unsent; disabled repro test `DeliveryRequeueSecurityTesterIT`) fix before e-mail goes live, (c) SEC-6 (confirmation mail aim and shared daily cap) with B-004 or sooner, (d) whether OBS-2 (catcher host list) and OBS-4 (bounded dispatcher queue) go to the backlog. Write the ruling in `06-manager-review.md` (slices B to D part).
> 5. Focus on: none of SEC-4 to SEC-6 blocks (all Low); OBS-5 of slice A (push token) is proven closed by test; B-044 (token at rest) stays in the backlog. Slice E is not built: do not review its ACs.
> 6. Finish with `plan-check`, `handoff` and your own ▶ START NEXT AGENT block.


---
## 2026-12-21 — manager → developer (slices B to D review; next: slice E, Opus)
**Feature:** F-010 Notification service  **Stage result:** slices B to D APPROVED (mode B, round 2); F-010 not Done
**Plan status set to:** Manager slices B to D approved
**Branch:** `feature/F-010-notification-service`  **Last commit:** the commit "F-010: manager — slices B to D review ..." that carries this note  **Pushed:** yes

### What I did
- Reviewed slices B, C, D against their 55 ACs and every stage input (three slice developers, merge, tester rounds 3 and 4, rework round 3, security). Re-ran the B to D classes on `06c1d40`: 63 unit + 108 IT green (1 skipped: the SEC-5 repro); CI 50800816069 green. Checked every section 4f condition by git (merge parents, empty migration diff, slice A test diff, sub-branches on `origin`, `.gitleaksignore`). Wrote the part "Slices B to D review" of `06-manager-review.md`.
- Rulings: (a) BUG-2 fix in slice A code accepted (start limit, soft-deleted attempt, `attempt_count − 1`) with condition M-1 (no start check for `lease ≤ 2 × send-wait`: nothing would ever be sent); (b) SEC-4 and (c) SEC-5 into new task **T-E0b** with M-1 (0.45 d, after T-E0, before T-E1); (d) SEC-6 → B-045 with B-004; (e) OBS-4 → B-046, OBS-2 and the log link style → T-END (0.2 d), OBS-5 → product owner question Q-M1 (default keep as designed); (f) all deviations of B, C, D and the merge fixes accepted; slice D string constants replaced in T-E1.
- Design 9.1 rows T-E0, T-E0b added; slice E 7.45 d, End 1.2 d, total 29.4 d. Phase 1 check added: no real mail host before T-E0b.

### Open questions / blockers
- Q-M1 (product owner, optional): money push bodies without an amount on a locked phone? Default before T-E2: keep as designed (AC-7.8).

## ▶ START NEXT AGENT
| | |
|---|---|
| **Next agent** | `developer` (slice E, money types), **Opus** |
| **Feature** | F-010 Notification service, folder `docs/features/F-010-notification-service/` |
| **Branch** | `feature/F-010-notification-service` |
| **Ready to start?** | ✅ Yes: slices A to D approved, this review committed and pushed, V19 free, working tree clean |
| **Command** | `/next-step F-010` (developer agent with the Opus model) |
| **Waiting on you** | Optional: Q-M1 (amounts in money push texts on a locked phone; default keep as designed). Do not merge anything: F-010 is not Done |

**Copy-paste prompt:**
> Use the **developer** agent (model **Opus**) for **F-010 Notification service** (`docs/features/F-010-notification-service/`), **slice E (money types)**: T-E0, T-E0b, then T-E1 to T-E6.
> 1. Read first: `CLAUDE.md` → `06-manager-review.md` (slice A sections 4a, 4b, 4e, 5; part "Slices B to D review" sections B4, B5) → `02-design.md` 9.1 (slice E rows incl. the Manager's T-E0 / T-E0b), 8.1, 10 and the section 14 rows with T-E tasks → `01-requirements.md` US-14 to US-17, AC-1.6, AC-4.6, AC-10.5 → `03-dev-notes.md` sections 6, 9, 10 → `05-security-report.md` (slice A sections 4, 5; slices B to D section 4) → the latest note in `HANDOFF.md` (manager → developer).
> 2. Work on branch `feature/F-010-notification-service`. Never commit to `housing_society_1`, never force-push, never `--no-verify`. Do not touch `.claude/worktrees` or the `-slice-b/-c/-d` branches.
> 3. Check before starting: status "Manager slices B to D approved", working tree clean, CI of the head green, no `V19__*` migration exists yet. Otherwise stop and report BLOCKED.
> 4. Tasks in this order, one commit per task (`F-010: dev — T-E0 ...`), test-first for the risky rules:
>    - **T-E0 (1.5 d, Manager slice A review 4a, 4b, 4e):** `V19__notification_audience_relations.sql` (`audience_relations` on `notification` and `inbox_item`; update `RlsInventoryIT` / `HealthAndFlywayIT` version lists); a generic relation-bound flag on `NotificationCategory` (`BILLS_PAYMENTS` on); `RecipientFinder` stores `Candidate.relations`; R-6a inbox filter on N1 to N5, the count and read-all (relation-bound item with a flat visible only while a current link to that flat with one of the stored relations exists; others keep BR-17; nothing deleted). UNKNOWN_TYPE: stay PENDING with `not_before` 5 min / 15 min / 1 h / 4 h (step from `created_at`, no new column), one log line per round, FAILED `UNKNOWN_TYPE` after 24 h, FAILED keeps its Values; a test that the worker does not spin. OBS-2: clear `placeholder_values` when a request becomes DONE (PENDING and FAILED keep them); test that a DONE money request holds no figure. Turn round **on purpose**, with a line in the dev notes: `r6_formerOwnerNowTenantStillSeesTheItemsOfHisOwnerTime`, `formerOwnerWhoIsNowTenantOfTheSameFlat` (money items hidden for the former owner now tenant, notices still visible), `aRequestOfANewerVersionFailsForGoodAndDoesNotPoisonTheRound` (1 h old → PENDING with later `not_before`; 25 h old → FAILED). README runbook line: set a FAILED request back to PENDING.
>    - **T-E0b (0.45 d, Manager slices B to D review B4 a to c):** (1) **SEC-5**: the daily e-mail slot (`email_daily_count`) is taken only for a call that really started, or given back by `requeueNotStarted` for today's row; cover both callers of `skipBeforeSend` (`DeliveryWorker`, `NotificationDispatcher`); say which way and why; remove `@Disabled` from `DeliveryRequeueSecurityTesterIT.aDeliveryPutBackUnsentDoesNotCountTwiceAgainstTheDailyLimit` (its label says "SEC-2"; it is SEC-5). (2) **SEC-4**: in `application-prod.yml` and `application-staging.yml` add `"[mail.smtp.starttls.required]": ${MAIL_SMTP_STARTTLS_REQUIRED:true}` and `"[mail.smtp.ssl.checkserveridentity]": true`; README mail table; a test that both strict profiles carry them. (3) **M-1**: refuse to start (all profiles) when `hsp.notification.lease ≤ 2 × send-wait` or `send-wait ≤ 0`, message names both settings; unit test.
>    - **T-E1 to T-E6** as in design 9.1 (types and audience, hooks + `NotificationTimingIT`, single reminder, bulk reminder with the 500 cap, reminder job, web and mobile dialogs). In T-E1 also replace slice D's string constants (Treasurer categories in `NotificationLogService`, `DUES_*` in `FlatAccountService`) with the real constants. No money type is requested before T-E0 is merged (ruling 4a.6).
>    - Not in this run: T-END (separate step after the slice E tester and security rounds; it carries OBS-2 and the log link style).
> 5. Focus: R-1 never send twice (bulk reminders, reminder job twice a day, two servers); amounts per Recipient equal `MyDuesService` (tenant sees his own amount, never another's); R-6a for the former owner now tenant; SEC-5 with a slow mail server during a bulk run; hostile Values in reminder texts; screens of T-E6 at 390 / 1280 px in en, hi, mr (and the mobile sheet by component tests). Q-M1 (amounts on a locked phone): keep as designed unless the product owner answers before T-E2.
> 6. Rules: per-task targeted tests, one full run at the end of the slice (`mvn -q verify`, `pnpm test`, `pnpm lint`, `pnpm typecheck`, `pnpm format:check`) plus green CI; do not weaken any test except the three named above; F-004 and F-005 tests unchanged; stop every server you start by PID; registry rows for new reusable pieces; dev notes section 11 (slice E) with AC table and self-check 1 to 7.
> 7. Finish with `plan-check` (status "Dev slice E done"), `handoff` (next: tester slice E) and your own ▶ START NEXT AGENT block.

---
## 2026-12-21 · developer (slice E, Opus) → tester (slice E)
**Status:** Dev slice E done (T-E0, T-E0b, T-E1 to T-E6). T-END not started.

### What was done
- T-E0 `ac03f09` (V19, R-6a, UNKNOWN_TYPE backoff, three tests turned round on purpose), T-E0b `b201d63` (SEC-5, SEC-4, M-1), T-E1 `3cf8818`, Q-M1 record `b3c49bf`, T-E2 `c8b434e`, T-E3 `cc1e8bd`, T-E4 `09b2de5`, T-E5 `bdca048`, T-E6 `6965b3f` + `5416205`, browser spec and e2e reset fix `a40e01f`, notes + `MoneyTextsHostileTest` (this commit).
- 31 slice E ACs: 30 ✅, 1 ⚠️ (AC-1.6 inbox timing, see below). Table in `03-dev-notes.md` 11.5; self-check 11.8.
- Product owner 2026-12-21: Q-M1 Option A, keep as designed (recorded in requirements, manager review, dev notes 11.1).
- Full run: backend 641 unit + 1010 IT (1 failure: `NotificationTimingIT` inbox 100.9 s under parallel load; alone 2 of 2 green, inbox 45.7 s), `pnpm test` 503 / 219 / 308, lint, typecheck, format:check clean. CI `50824976730` green on `5416205` (backend, frontend, e2e).

### How to run
- Backend slice E classes: `cd backend && mvn -q -o -Dtest='BillingNotificationTypes*,DuesReminder*Test,ReminderWordingParityTest,MoneyTextsHostileTest' -Dit.test='BillingNotificationAudienceIT,MoneyHooksIT,DuesReminderIT,BulkDuesReminderIT,DuesReminderJobIT,NotificationTimingIT' -Dsurefire.failIfNoSpecifiedTests=false -Dfailsafe.failIfNoSpecifiedTests=false verify` (run `NotificationTimingIT` with nothing else on the machine).
- Front-end: `pnpm --filter @hsp/web exec vitest run src/components/payments`, `pnpm --filter @hsp/mobile exec jest src/components/payments`, `pnpm --filter @hsp/shared exec vitest run format/reminderText.test.ts`.
- Browser: new empty database, `java -jar` setup + backend with `SPRING_PROFILES_ACTIVE=local` (runs as `hsp_app`), `next build` + `next start`, then `E2E_DATABASE=<db> pnpm --filter @hsp/web exec playwright test e2e/dev-f010-e.spec.ts`. Test data: `web/e2e/seed-billing.sql` (BL-102 has owner Bela Joshi and tenant Vikram Shah); the admin is +91 90000 00101.
- Screenshots: `screenshots-dev/S-F010e-*` (18).

### Least sure about
- AC-1.6 inbox ≤ 1 min on a loaded laptop (11.7): CI and a quiet run pass, a busy machine did not.
- The 24 h rule counts a reminder that reached 0 people only while PENDING (a request with `recipient_count = 0` after processing does not block); check that this matches AC-14.6 as you read it.
- hi/mr wording of the new `sendReminder` texts (drafts, Q11).
- Overdue cadence counted in IST calendar days (deviation 11.3 no. 5).

### Open questions / blockers
- None for the tester. T-END (OBS-2, log link style) comes after the slice E tester and security rounds.
- Product owner 2026-12-21: hi and mr texts approved (Q11); `approved-languages` default is now `en,hi,mr`. The 42 `sendReminder` hi/mr keys added in slice E are new drafts, listed in dev notes 11.1 for the final review.
- Product owner 2026-12-21: free services only until full development is done. Q13 (Firebase project, Apple membership before the phone checks): after full development is done (product owner 2026-12-21); a free Firebase project may be created earlier if needed.
- AC-1.6 budget: CI `50837187792` measured the bill-run hook at 22.1 %; `NotificationStore.insertAll` now writes one unnest statement per 1,000 rows (dev notes 11.3 no. 10); CI `50840445552`: 8.8 %. Please look at this slice A change too.
- CI flake fixed: `NotificationLogIT.treasurerSeesMoneyAndCommitteeOnly` now waits until no Delivery is Queued (dev notes 11.6).

## ▶ START NEXT AGENT
| | |
|---|---|
| **Next agent** | `tester` (slice E, money types) |
| **Feature** | F-010 Notification service, folder `docs/features/F-010-notification-service/` |
| **Branch** | `feature/F-010-notification-service` |
| **Ready to start?** | ✅ Yes: slice E built, notes section 11 committed and pushed, CI `50840445552` green on `6cb520c` (backend, frontend, e2e; `NotificationTimingIT` on CI: hook 246 ms = 8.8 %, inbox 11.3 s) |
| **Command** | `/next-step F-010` (tester agent) |
| **Waiting on you** | Nothing. Do not merge anything: F-010 is not Done |

**Copy-paste prompt:**
> Use the **tester** agent for **F-010 Notification service** (`docs/features/F-010-notification-service/`), **slice E (money types)**: T-E0, T-E0b, T-E1 to T-E6.
> 1. Read first: `CLAUDE.md` → `03-dev-notes.md` section 11 (all of it) → `02-design.md` 5.8, 8.1, 8.2, 9.1 (slice E rows), 9.3 traps, 10 (tester plan) and the section 14 rows with T-E tasks → `01-requirements.md` US-14 to US-17, AC-1.6, AC-4.6, AC-10.5, AC-7.8 (Q-M1: Option A kept) → `06-manager-review.md` rulings 4a, 4b, B4 → the latest note in `HANDOFF.md` (developer → tester, slice E).
> 2. Work on branch `feature/F-010-notification-service`. Never commit to `housing_society_1`, never force-push, never use `--no-verify`.
> 3. Check before starting: the F-010 status is "Dev slice E done", the working tree is clean and CI of the head is green. Otherwise stop and report BLOCKED.
> 4. Task: test slice E against its ACs (dev notes 11.5) and the T-E0 / T-E0b rulings (R-6a, UNKNOWN_TYPE backoff, SEC-5, SEC-4, M-1). Deliver `04-test-report.md` (slice E round) with your own tests where coverage is thin, committed and pushed.
> 5. Focus: amounts per Recipient equal that person's "My dues & payments" at that moment (owner with opening dues, tenant moved in later: never opening dues, advance or "Other dues", in inbox, push recording and Mailpit e-mail); never twice (double click, two tabs with one form key, bulk pressed twice in parallel, reminder job twice a day, two servers); 24 h rule and its message; 500-flat cap; automatic reminders (due soon once per bill, overdue every N days, Off sends nothing and no catch-up); `BILL_RUN_FAILED` only for automatic runs; R-6a former owner now tenant; hostile Values in every money text; the S-40 / S-41 screens at 390 and 1280 px in en, hi and mr and the phone sheet; `NotificationTimingIT` with nothing else running.
> 6. Rules: one full run plus CI; do not weaken any F-004, F-005 or slice A to D test; stop any server you start by PID. T-END is not built: do not report OBS-2 or the log link style as defects.
> 7. Finish with `plan-check`, `handoff` and your own ▶ START NEXT AGENT block.

## 2026-12-21 · tester (slice E, round 5) → developer (BUG-6)
**Status:** Rework – dev. Verdict **FAIL (1 Major, 0 Minor)**, `04-test-report.md` section 12.

### What was done
- Slice E tested against its 31 ACs and the T-E0 / T-E0b rulings: **30 ✅, 1 ❌ (AC-1.6)**. R-6a, UNKNOWN_TYPE backoff, OBS-2 (DONE keeps no Values), SEC-4, SEC-5, M-1: all hold.
- **BUG-6 (Major):** AC-1.6 says "about 6,000 Recipients"; `NotificationTimingIT` builds 2,400. My `NotificationTimingTesterIT` (6,000 Recipients) run alone: inbox **63.5 s and 66.4 s** (limit 60 s); hook 2.0 / 2.9 %, Deliveries 25 s (both fine). The test is `@Disabled` with the reason; switch it on with the fix.
- `NotificationTimingIT` alone (nothing else running): hook 540 ms = 4.0 %, inbox 47.0 s for 2,400, Deliveries 10.3 s; reminder job 569 ms, 2,400 items after 44.0 s. Green.
- `NotificationStore.insertAll` (deviation 10): no defect (`NotificationStoreBulkTesterIT`, 5 tests: 999/1,000/1,001/2,001, duplicates in and across chunks and calls, columns equal to the single insert, parallel callers ten rounds, 1,001 processed once each).
- `MoneyTypesTesterIT` (8, green): each person's own "My dues" in inbox, push and e-mail (owner with opening dues, tenant moved in later); R-6a with real money items; 100 parallel presses; bulk twice in parallel 20 rounds; job on two servers plus a manual press for 10 days; 24 h to the second; exactly 500 flats; hostile society name.
- Browser `tester-f010-e.spec.ts` (green, real Mailpit): two tabs and double clicks send once; Mailpit e-mails and push Deliveries carry each person's figures; tenant inbox at 390 px; S-40/S-41 at 1280 and 390 px in en, hi, mr; 18 screenshots `screenshots-qa/QA-F010e-*`.
- Full run: backend 662 unit + 1,024 IT, 0 failed, 2 skipped (old `PeopleTesterIT`, BUG-6 repro); `pnpm test` 503 / 219 / 308. CI 50856702430 on `c198450`: frontend and e2e green, backend red on my own test (barrier on the one-thread common pool of the runner), fixed with own thread pools; CI 50859291985 on `a2878a6`: **green** (backend 1,024 IT, frontend, e2e); on CI `NotificationTimingIT` hook 8.7 %, inbox 16.2 s for 2,400, Deliveries 4.3 s; 500-flat bulk send 20.2 s.

### Open
- BUG-6 (developer, or a Manager ruling on the hardware the AC means).
- Observations 12.5 (500-flat bulk holds the lock about 30 s; "e-mail" wraps at the hyphen on S-40 at 1280 px; dev-notes wording on since-date owners and opening dues; 24 h rule reading agreed; hi/mr `sendReminder` drafts; phone sheet by component tests only).
- T-END not built (OBS-2 catcher guard, log link style): not reported.

## ▶ START NEXT AGENT
| | |
|---|---|
| **Next agent** | `developer` (F-010 slice E rework: BUG-6) |
| **Feature** | F-010 Notification service, folder `docs/features/F-010-notification-service/` |
| **Branch** | `feature/F-010-notification-service` |
| **Ready to start?** | ✅ Yes: `04-test-report.md` section 12 and the tester tests are committed and pushed; status "Rework – dev" |
| **Command** | `/next-step F-010` (developer agent) |
| **Waiting on you** | Optional: the Manager or you may rule instead that the AC-1.6 inbox limit is meant for CI-class hardware; then BUG-6 closes by ruling, not by code |

**Copy-paste prompt:**
> Use the **developer** agent for **F-010 Notification service** (`docs/features/F-010-notification-service/`), slice E rework: **BUG-6** (Major).
> 1. Read first: `CLAUDE.md` → `04-test-report.md` section 12 (12.1 row AC-1.6, 12.3 BUG-6, 12.5) → `01-requirements.md` AC-1.6 → `02-design.md` 5.2, 5.3, D-16, 9.3 traps 1 and 11 → `03-dev-notes.md` 11.3 no. 4 and 10, 11.7 → the latest note in `HANDOFF.md` (tester → developer).
> 2. Work on branch `feature/F-010-notification-service`. Never commit to `housing_society_1`, never force-push, never `--no-verify`.
> 3. Task: AC-1.6 says "about 6,000 Recipients"; with 6,000 the inbox took 63.5 s and 66.4 s alone on the local set-up (limit 60 s). Make the expansion cheaper per Recipient (for example batch the `notification` / `inbox_item` / `delivery` inserts per request or per round, as was done for the requests) without changing what is written; keep trap 1 (no expansion in the caller's transaction). Then remove the `@Disabled` of `backend/src/test/java/com/hsp/billing/NotificationTimingTesterIT.java` (do not change its numbers or limits) or raise `NotificationTimingIT` to about 6,000 Recipients. Report the timing alone and in CI.
> 4. Do not weaken any F-004, F-005 or slice A to E test, including `MoneyTypesTesterIT` and `NotificationStoreBulkTesterIT`. One full run plus CI; run the timing tests with nothing else on the machine; stop any server you start by PID.
> 5. Finish with `plan-check`, `handoff` (next: tester, short re-check of BUG-6) and your own ▶ START NEXT AGENT block.

## 2026-12-22 · developer (BUG-6 fix round) → tester (short re-check)
**Status:** Dev slice E done (BUG-6 fixed). `03-dev-notes.md` section 12.

### What was done
- `2d74bc2` test first (`ExpansionRowsIT` pins every column of the written rows), `aafbacc` one unnest insert per table for a batch, `598a2bc` `NotificationTimingTesterIT` switched on (numbers and limits unchanged), `7298710` Recipients, contact facts and Preferences of a whole batch found together; the flush-mode change of `aafbacc` taken out again.
- `NotificationTimingTesterIT` alone: **inbox 53.1 s for 6,000** (limit 60 s; your runs were 63.5 / 66.4 s), hook 2.7 %, Deliveries Queued in 25.2 s.
- Notification package locally: 187 IT green. Full run = CI of the Boot 4.2.1 commit (fix-round rule). CI also needed Spring Boot 4.2.0 → 4.2.1: new Critical GHSA-hjgg-fgrg-v37h in Tomcat 11.0.27 stopped the osv-scanner step (dev notes 12.3).

### Least sure about
- Margin on the local machine is about 7 s (12.5). Run it with nothing else running.
- `ExpansionRowsIT.aRoundInsideACallersTransactionWritesItsRowsThere` replaces the flush-mode assertion (12.6 no. 2): please confirm it is not a weakening.

### Open
- Observations 12.5 of the test report (unchanged), T-END (OBS-2, log link style) not built: not defects.

## ▶ START NEXT AGENT
| | |
|---|---|
| **Next agent** | `tester` (F-010 slice E, BUG-6 short re-check) |
| **Feature** | F-010 Notification service, folder `docs/features/F-010-notification-service/` |
| **Branch** | `feature/F-010-notification-service` |
| **Ready to start?** | ✅ Yes: CI `50961376465` green on `c25eef5` (backend, frontend, e2e); check with `gh run list --branch feature/F-010-notification-service --limit 2` |
| **Command** | `/next-step F-010` (tester agent) |
| **Waiting on you** | Nothing. Do not merge anything: F-010 is not Done |

**Copy-paste prompt:**
> Use the **tester** agent for **F-010 Notification service** (`docs/features/F-010-notification-service/`), slice E **re-check round: BUG-6 only**.
> 1. Read first: `CLAUDE.md` → `04-test-report.md` section 12 (BUG-6) → `03-dev-notes.md` section 12 → `01-requirements.md` AC-1.6 → the latest note in `HANDOFF.md` (developer → tester, BUG-6).
> 2. Work on branch `feature/F-010-notification-service`. Never commit to `housing_society_1`, never force-push, never `--no-verify`.
> 3. Check before starting: status "Dev slice E done (BUG-6 fixed)", clean working tree, CI of the head green. Otherwise stop and report BLOCKED.
> 4. Task: re-test BUG-6: run `NotificationTimingTesterIT` (6,000 Recipients) once with nothing else on the machine (repeat only if within 10 % of a limit); run `ExpansionRowsIT`, `NotificationStoreBulkTesterIT`, `MoneyTypesTesterIT` and the notification package; confirm the `ExpansionRowsIT` test change is not a weakening. Re-check round rule: no local full run, CI is the regression run.
> 5. Write a short `04-test-report.md` section 13 while CI runs; finish when CI is green.
> 6. Finish with `plan-check`, `handoff` (next: security-tester, slice E) and your own ▶ START NEXT AGENT block.

**Addendum (developer, 2026-12-22):** CI `50961376465` green on `c25eef5`. On the way, two overnight advisories turned the gates red (dev notes 12.7): Spring Boot 4.2.0 → 4.2.1 (Tomcat, Critical) and pnpm overrides `plist` ^5.0.1 / `parse5` ^8.1.1 (High, test/build tooling). Please include in your re-check: `NotificationTimingTesterIT` inbox was 52.5 s on CI (12.8), so CI is not much faster than local. The security-tester should look at the two overrides.

---
## 2026-12-22 09:20 — tester (BUG-6 re-check, round 6) → security-tester (slice E)
**Feature:** F-010 Notification service  **Stage result:** DONE
**Plan status set to:** Testing done (slice E, BUG-6 closed)
**Branch:** `feature/F-010-notification-service`  **Last commit:** the commit "F-010: test — BUG-6 re-check PASS ..." that adds this note  **Pushed:** yes

### What I did
- Re-tested BUG-6 on `7a5eb4e` (code of `c25eef5`): `NotificationTimingTesterIT` (exactly 6,000 Recipients, limits unchanged) run once alone: **hook 821 ms = 2.7 %, inbox 38.0 s for 6,000 (limit 60 s; round 5 was 63.5 / 66.4 s), 6,000 Deliveries left Queued in 50.8 s**. Not repeated: 37 % under the limit. **BUG-6 closed, AC-1.6 ✅.**
- Notification package + named classes (`mvn -o verify`): 133 unit and 195 IT run, 0 failed, 0 skipped; `ExpansionRowsIT` 2/2, `NotificationStoreBulkTesterIT` 5/5, `MoneyTypesTesterIT` 8/8.
- `ExpansionRowsIT` change checked: **not a weakening** (the removed flush-mode test guarded a production change that `7298710` took out; the new test keeps the after-commit checks and adds that the rows stay invisible to another connection until the caller commits; the row-pinning test is unchanged). No other test changed in the fix round.
- `04-test-report.md` section 13 (verdict line updated), plan status updated. Re-check round: no local full run; regression = CI `50963296825` on `7a5eb4e` green, and CI of this commit (named in the final reply).

### Self-verification
- BUG-6: 1 / 1 closed (section 13.1). ExpansionRowsIT question answered (13.2). No ⚠️ or ❌ items.

### Instructions for security-tester
1. Read: see the prompt below.
2. Do: slice E security round, including the dependency changes of dev notes 12.7 (Spring Boot 4.2.0 → 4.2.1 / Tomcat 11.0.30; pnpm overrides `plist` ^5.0.1 and `parse5` ^8.1.1).
3. Reuse: tester classes `MoneyTypesTesterIT`, `NotificationStoreBulkTesterIT`, `NotificationTimingTesterIT`, `DeliveryRequeueSecurityTesterIT`; web `web/e2e/tester-f010-e.spec.ts`.
4. Watch out for: the BUG-6 batching finds Recipients, contact facts and Preferences for a whole batch at once; check that nothing crosses requests, flats or societies.

### Open questions / blockers
- Observation 13.4 no. 1 → for the Manager: the 6,000-Recipient inbox was 52.5 s on CI (7.5 s margin); the timing test may turn red on a slower runner without a code change.
- T-END (OBS-2, log link style) still to come after the security round; not defects.

## ▶ START NEXT AGENT
| | |
|---|---|
| **Next agent** | `security-tester` (F-010 slice E security round) |
| **Feature** | F-010 Notification service, folder `docs/features/F-010-notification-service/` |
| **Branch** | `feature/F-010-notification-service` (base `housing_society_1`) |
| **Ready to start?** | ✅ Yes: `04-test-report.md` sections 12 and 13 committed and pushed, status "Testing done (slice E, BUG-6 closed)", CI green |
| **Command** | `/next-step F-010` |
| **Waiting on you** | Nothing. Do not merge anything: F-010 is not Done |

**Copy-paste prompt:**
> Use the **security-tester** agent for **F-010 Notification service** (`docs/features/F-010-notification-service/`), **slice E (money types) security round**.
> 1. Read first: `CLAUDE.md` → `05-security-report.md` (slice A SEC-1 R-6 and SEC-2, OBS-2; slices B to D) → `06-manager-review.md` rulings 4a (R-6a), 4b (UNKNOWN_TYPE), 4e, B4 (SEC-4, SEC-5, M-1) → `03-dev-notes.md` sections 11 and 12 (incl. 12.7) → `04-test-report.md` sections 12 and 13 → `01-requirements.md` US-14 to US-17, AC-1.6, AC-4.6 → the latest note in `HANDOFF.md` (tester → security-tester, 2026-12-22).
> 2. Work on branch `feature/F-010-notification-service` (`git switch feature/F-010-notification-service`). Never commit to `housing_society_1`, never force-push, never use `--no-verify`.
> 3. Check before starting: the F-010 status is "Testing done (slice E, BUG-6 closed)", the working tree is clean and CI of the head is green (`gh run list --branch feature/F-010-notification-service --limit 2`). Otherwise stop and report BLOCKED.
> 4. Your task: security-test slice E (money types: dues reminders single and bulk, automatic reminders, `BILL_ISSUED`, `PAYMENT_RECORDED`, `BILL_RUN_FAILED`) → add the slice E part to `05-security-report.md`, committed and pushed on the feature branch.
> 5. Focus on: SEC-1 gate (R-6a: money items follow the person's current role; a former owner now tenant never sees owner-time figures), a tenant never sees opening dues, advance or other dues in any Channel (inbox, push, e-mail), Admin/Treasurer only for manual and bulk reminders (other roles, other society, other flat), the 500-flat cap and 24 h rule as abuse limits, hostile names in every Channel text, logs with ids and codes only, Values kept in DONE requests (OBS-2 is T-END, not a finding now). Also check the dependency changes of this round (dev notes 12.7): Spring Boot 4.2.0 → 4.2.1 (Tomcat 11.0.30 for GHSA-hjgg-fgrg-v37h) and the root `pnpm.overrides` `plist` ^5.0.1 / `parse5` ^8.1.1 (ESM packages loaded by `require` in build/test tooling). Watch out: the BUG-6 batching (`RecipientFinder.findAll`, `FlatResidentsResolver.candidatesOfAll`, `NotificationStore.insertExpansion`) must not mix Recipients, contact facts or Preferences between requests, flats or societies of one batch.
> 6. Finish with `plan-check`, `handoff` and your own ▶ START NEXT AGENT block.

---
## 2026-12-22 — security-tester (slice E, money types) → manager
**Feature:** F-010 Notification service  **Stage result:** DONE (PASS WITH RISKS)
**Plan status set to:** Security done (slice E)
**Branch:** `feature/F-010-notification-service`  **Last commit:** the commit "F-010: security — slice E ..." that adds this note  **Pushed:** yes

### What I did
- Security round on slice E (`892db81`, code of `c25eef5`): E1 to E4 access, R-6a with real money items, tenant figures in every Channel, mass assignment and filters, previews, hostile Values, logs, audit, abuse limits, the BUG-6 batching, and the dependency changes of dev notes 12.7.
- New `backend/src/test/java/com/hsp/billing/MoneySecurityTesterIT.java` (5 tests, green): access matrix incl. other society both ways; bodies and filters cannot steer flat, society, recipients, text or figures; previews carry no contact data or ids; one worker batch equals the single path per request (Recipients, relations, figures, contact facts, Preferences); SEC-7 current behaviour recorded.
- Affected classes re-run (`mvn -o verify`): 47 unit + 153 IT, 0 failed. Full suite = CI of my commit.
- `05-security-report.md` section "Slice E": **0 Critical, 0 High, 0 Medium, 3 Low** (SEC-7, SEC-8, SEC-9), observations OBS-E1 to OBS-E5. SEC-1 gate met; SEC-2, SEC-4, SEC-5, M-1, OBS-2 closed.

### Self-verification
- Focus items of the brief: R-6a ✅ (section 2); tenant never sees opening dues, advance or other dues in inbox, push or e-mail ✅ (3c); Admin/Treasurer only, other roles, other society, other flat ✅ (3a); 500 cap and 24 h rule ✅ (3f), with SEC-8 and SEC-9 as limits of the limits; hostile names ✅ (3e); logs ids and codes ✅ (3g); Values of DONE requests ✅ already cleared (OBS-2 closed, not T-END); Spring Boot 4.2.1 / Tomcat 11.0.30 and the plist / parse5 overrides ✅ (section 5); BUG-6 batching never mixes requests, flats or societies ✅ (3d).

### Instructions for manager
1. Read: see the prompt below.
2. Do: rule on SEC-7 (T-END or phase end), SEC-8 (join B-045), SEC-9 (B-004 / B-046), OBS-E1 to OBS-E5; write the slice E part of `06-manager-review.md`.
3. Reuse: `MoneySecurityTesterIT.sec7_aMoneyDeliveryQueuedBeforeTheOwnerLinkEndedIsStillSentAfterIt` is turned round on purpose when SEC-7 is fixed.
4. Watch out for: none of the findings blocks; T-END (OBS-2 catcher guard, log link style) is still open.

### Open questions / blockers
- None for the product owner.

## ▶ START NEXT AGENT
| | |
|---|---|
| **Next agent** | `manager` (slice E review) |
| **Feature** | F-010 Notification service, folder `docs/features/F-010-notification-service/` |
| **Branch** | `feature/F-010-notification-service` (base `housing_society_1`) |
| **Ready to start?** | ✅ Yes: `05-security-report.md` (section "Slice E") and `MoneySecurityTesterIT` committed and pushed; status "Security done (slice E)"; no Critical or High finding |
| **Command** | `/next-step F-010` |
| **Waiting on you** | Nothing. Do not merge anything: F-010 is not Done (T-END and the final review are still to come) |

**Copy-paste prompt:**
> Use the **manager** agent for **F-010 Notification service** (`docs/features/F-010-notification-service/`), review of **slice E (money types)**.
> 1. Read first: `CLAUDE.md` → `05-security-report.md` (section "Slice E": verdict, sections 2 and 4, observations OBS-E1 to OBS-E5) → `04-test-report.md` sections 12 and 13 → `03-dev-notes.md` sections 11 and 12 → `06-manager-review.md` rulings 4a, 4b, 4e, B4, B5 → the latest note in `HANDOFF.md` (security-tester → manager, 2026-12-22).
> 2. Work on branch `feature/F-010-notification-service`. Never commit to `housing_society_1`, never force-push, never use `--no-verify`.
> 3. Check before starting: the status is "Security done (slice E)", the working tree is clean and CI of the head is green (`gh run list --branch feature/F-010-notification-service --limit 2`). Otherwise stop and report BLOCKED.
> 4. Your task: review slice E against its 31 ACs and the rulings, and decide: (a) **SEC-7** (Low: a money Delivery queued before a link ended is still sent; recorded test `MoneySecurityTesterIT.sec7_…`, turned round when fixed): T-END or the phase end; (b) **SEC-8** (Low: one society can use up the installation-wide daily e-mail cap): join B-045; (c) **SEC-9** (Low: 30 s bulk transaction under a blocking lock, no lock or statement timeout, no per-person limit on E3 / E4): B-004 / B-046; (d) observations OBS-E1 to OBS-E5 (OBS-E1 = the 52.5 s CI margin of AC-1.6). Write the slice E part of `06-manager-review.md`.
> 5. Focus on: none of SEC-7 to SEC-9 blocks (all Low); the SEC-1 gate (R-6a) is met; SEC-2, SEC-4, SEC-5, M-1 and OBS-2 are closed; the dependency changes of dev notes 12.7 are sound.
> 6. Finish with `plan-check`, `handoff` and your own ▶ START NEXT AGENT block.

---
## 2026-12-22 — manager (slice E review) → developer
**Feature:** F-010 Notification service  **Stage result:** APPROVED (slice E); F-010 NOT Done
**Plan status set to:** Manager slice E approved (owner / stage: developer T-END)
**Branch:** `feature/F-010-notification-service`  **Last commit:** the commit "F-010: manager — slice E review ..." that adds this note  **Pushed:** yes

### What I did
- Reviewed slice E (`06-manager-review.md` part "Slice E review", sections E1 to E7) against the ACs, rulings 4a, 4b, 4e, B4, B5 and every stage input (developer, tester rounds 5 and 6, BUG-6 round, security).
- Re-ran the slice E classes on `ff486fe`: 47 unit + 50 IT, 0 failed (log `backend/target/mgr-slice-e.log`, not committed). CI 50970919696 green on `ff486fe`.
- Rulings: **SEC-7 → T-END** (new reason `NO_LONGER_LINKED`, turn round `MoneySecurityTesterIT.sec7_…` on purpose); **SEC-8 → B-045** (per-society share of the daily e-mail cap); **SEC-9 → B-004** (E3 / E4 per-person limit, bulk try-lock 409) **and B-046** (Hikari pool, statement timeout); **OBS-E1 → new B-047** (trigger-based AC-1.6 timing remedy) + risk row; OBS-E2, E3 accepted; OBS-E4 closed by Q-M1; OBS-E5 note on B-007. Developer deviations 1 to 10, the BUG-6 fix, the `ExpansionRowsIT` change and the dependency changes of 12.7 accepted.
- Plan: F-010 row, B-004, B-007, B-045, B-046 extended, B-047 new, risk row, status log. Design 9.1 T-END row 1.55 d, total 29.75 d.

### Instructions for developer (T-END)
1. Read: `CLAUDE.md` → `06-manager-review.md` sections E4 (a), (f), (g), (h) and E5, plus B4 (e) and B5 (earlier T-END items) → `02-design.md` 9.1 T-END row → `05-security-report.md` slice E SEC-7 row → `03-dev-notes.md` 11 and 12.
2. Do: all T-END items of design 9.1 (registry, README, OBS-2 catcher guard by address class, log type cell as a link, one Playwright flow) **plus E5**: T-END-S7 (SEC-7: skip money Deliveries whose person no longer holds a current link of a stored relation to the flat, reason `NO_LONGER_LINKED`, one links query per claimed batch, push-held case; turn round `sec7_…` on purpose with a dev-notes line), T-END-AC56 (`noMobileNoOtherResidentName` over every money type; AC table names AC-5.6, AC-18.5, AC-18.7), T-END-S40 (recipients column at 1280 px), docs fixes (dev notes 11.8 no. 1 wording, `ExpansionRowsIT` Javadoc or test).
3. Tests: full `./mvnw verify` and `pnpm test` once (T-END is the last dev stage) plus CI. Do not weaken any test; the only test turned round is `sec7_…`.
4. Watch out: SEC-7 must not hide or skip Deliveries of non-relation-bound Categories (notices, `ACCOUNT`, `COMMITTEE_ALERTS`); keep `NotificationTimingTesterIT` green (B-047 trigger).

### Open questions / blockers
- Product owner **Q-E1** (does not block): the 42 hi / mr `sendReminder` texts and the `NO_LONGER_LINKED` label are drafts; default if not answered by the final review: approved as written.

## ▶ START NEXT AGENT
| | |
|---|---|
| **Next agent** | `developer` (F-010 T-END, with the slice E additions of `06-manager-review.md` E5) |
| **Feature** | F-010 Notification service, folder `docs/features/F-010-notification-service/` |
| **Branch** | `feature/F-010-notification-service` (base `housing_society_1`) |
| **Ready to start?** | ✅ Yes: slice E review, plan and this note committed and pushed; status "Manager slice E approved" |
| **Command** | `/next-step F-010` |
| **Waiting on you** | Optional: Q-E1 (hi / mr drafts of the `sendReminder` block; default approved as written). Merge nothing: F-010 is not Done |

**Copy-paste prompt:**
> Use the **developer** agent for **F-010 Notification service** (`docs/features/F-010-notification-service/`), task **T-END** with the slice E review additions.
> 1. Read first: `CLAUDE.md` → `06-manager-review.md` part "Slice E review" (E4 a, f, g, h and E5) and B4 (e) / B5 → `02-design.md` 9.1 T-END row → `05-security-report.md` slice E, SEC-7 row → `03-dev-notes.md` sections 11 and 12 → the latest note in `HANDOFF.md` (manager → developer, 2026-12-22).
> 2. Work on branch `feature/F-010-notification-service`. Never commit to `housing_society_1`, never force-push, never use `--no-verify`.
> 3. Check before starting: the F-010 status is "Manager slice E approved", the working tree is clean and CI of the head is green (`gh run list --branch feature/F-010-notification-service --limit 2`). Otherwise stop and report BLOCKED.
> 4. Task: build T-END: registry, README, OBS-2 catcher guard by address class, log type cell as a link, one Playwright flow (Treasurer sends a reminder → owner sees it → Open → My dues; tenant sees his own amount), plus E5: SEC-7 fix (`NO_LONGER_LINKED`, one links query per claimed batch, turn round `MoneySecurityTesterIT.sec7_…` on purpose, push-held case), AC-5.6 over every money type, S-40 recipients column at 1280 px, dev notes 11.8 wording, `ExpansionRowsIT` Javadoc or test. Write the T-END AC table naming AC-5.6, AC-18.5 and AC-18.7.
> 5. Focus on: SEC-7 applies only to relation-bound Categories with a flat (same rule as `InboxItemRepository.VISIBLE`); no other test weakened; `NotificationTimingTesterIT` stays green. One full run (`./mvnw verify`, `pnpm test`) plus CI.
> 6. Finish with `plan-check`, `handoff` (next: tester short re-check of T-END, then security-tester short check of SEC-7) and your own ▶ START NEXT AGENT block.

---
## 2026-12-22 — developer (T-END) → tester
**Feature:** F-010 Notification service  **Stage result:** Dev done (T-END, with slice E review additions E5)
**Plan status set to:** Dev done (T-END) (owner / stage: tester short re-check, then security-tester short SEC-7 check)
**Branch:** `feature/F-010-notification-service`  **Last commit:** "F-010: dev — T-END notes, plan and handoff"  **Pushed:** yes

### What I did
- Commits `7233902` (SEC-7 fix), `3ba3934` (AC-5.6 all money types), `c5d6c61` (OBS-2 guard by address class), `3570caa` (log type link, S-40 column), `5bc0056` (Playwright flow + 22 screenshots), `a0f6185` (registry, README, design 3.5, 11.8 wording, `ExpansionRowsIT`), plus notes / plan / handoff. Details: `03-dev-notes.md` section 13 (AC table 13.8, self-check 13.11).
- SEC-7: money Deliveries (relation-bound Category with a flat) are skipped with `NO_LONGER_LINKED` when the person no longer holds a current link of a stored relation to the flat; one links query per claimed batch; worker and dispatcher paths; push held in quiet hours and retries are checked at send time. Only `MoneySecurityTesterIT.sec7_…` was turned round (renamed `…IsSkippedAfterIt`).
- CI `50986653009` on `37413f9`: backend, frontend, e2e green (AC-1.6 on CI: inbox 15.7 s for 6,000). Full run: backend unit 661, IT 1,036 (0 failed, 1 old skip); pnpm test (shared 507, mobile 219, web 311), lint, typecheck, format:check green. Timing alone: `NotificationTimingTesterIT` inbox 57.6 s then 51.6 s (6,000), Deliveries 25.2 s; `NotificationTimingIT` inbox 49.1 s (2,400).

### Instructions for tester (short re-check of T-END)
1. Read `03-dev-notes.md` section 13 and `06-manager-review.md` E5.
2. Run: `MoneyDeliveryLinkIT`, `LinkChecksTest`, `MoneySecurityTesterIT`, `MoneyContactFreeIT`, `EmailComposerTest`, `NotificationChannelGuard*Test`, `ExpansionRowsIT`; shared `deliveryReason.test.ts`; web `NotificationLogScreen.test.tsx`, `SendReminderDialog.test.tsx`; Playwright `web/e2e/dev-f010-end.spec.ts` (how to run: dev notes 13.6, new empty DB, backend as `hsp_app`, profile local).
3. Check the screenshots `screenshots-dev/S-F010end-*` (S-39, S-40 at 390 / 1280 in en / hi / mr) and the AC table 13.8 (AC-5.6, AC-18.5, AC-18.7 named).
4. After the tester: **security-tester short check of SEC-7** (one links query per batch never mixing flats / people / societies; non-relation-bound Categories untouched; push-held and retry cases).

### Least sure about
- AC-1.6 timing margin on this machine (57.6 s on the first alone run, 51.6 s repeated; B-047 watch item). SEC-7 does not touch the expansion path.
- The S-39 `NO_LONGER_LINKED` screenshots use one Delivery marked by SQL (display only); behaviour is proved by `MoneyDeliveryLinkIT`.
- The catcher guard resolves the mail host once at start; an unresolvable host does not stop the start.

### Open questions / blockers
- Product owner **Q-E1** (does not block): hi "अब फ़्लैट से जुड़े नहीं" / mr "आता फ्लॅटशी जोडलेले नाही" (`deliveryReason.NO_LONGER_LINKED`) are drafts, together with the 42 `sendReminder` texts; default approved as written.

## ▶ START NEXT AGENT
| | |
|---|---|
| **Next agent** | `tester` (short re-check of F-010 T-END); afterwards `security-tester` (short SEC-7 check) |
| **Feature** | F-010 Notification service, folder `docs/features/F-010-notification-service/` |
| **Branch** | `feature/F-010-notification-service` (base `housing_society_1`) |
| **Ready to start?** | ✅ Yes: T-END code, tests, notes section 13, plan and this note committed and pushed; status "Dev done (T-END)" |
| **Command** | `/next-step F-010` |
| **Waiting on you** | Optional: Q-E1 (hi / mr drafts incl. `NO_LONGER_LINKED`; default approved as written). Merge nothing: F-010 is not Done |

**Copy-paste prompt:**
> Use the **tester** agent for **F-010 Notification service** (`docs/features/F-010-notification-service/`), **short re-check of T-END** (with the slice E review additions E5).
> 1. Read first: `CLAUDE.md` → `03-dev-notes.md` section 13 → `06-manager-review.md` part "Slice E review" E4 and E5 → `05-security-report.md` slice E, SEC-7 row → the latest note in `HANDOFF.md` (developer → tester, 2026-12-22).
> 2. Work on branch `feature/F-010-notification-service`. Never commit to `housing_society_1`, never force-push, never use `--no-verify`.
> 3. Check before starting: the F-010 status is "Dev done (T-END)", the working tree is clean and CI of the head is green (`gh run list --branch feature/F-010-notification-service --limit 2`). Otherwise stop and report BLOCKED.
> 4. Task: re-check T-END: SEC-7 (`MoneyDeliveryLinkIT`, `LinkChecksTest`, turned-round `MoneySecurityTesterIT.sec7_…`), AC-5.6 over every money type (`EmailComposerTest`, `MoneyContactFreeIT`), OBS-2 guard (`NotificationChannelGuard*Test`), log type link and S-40 (web tests, screenshots `S-F010end-*`), Playwright `web/e2e/dev-f010-end.spec.ts` on a new empty DB (dev notes 13.6), AC table 13.8 (AC-5.6, AC-18.5, AC-18.7). Add the T-END part to `04-test-report.md`.
> 5. Focus on: SEC-7 only for relation-bound Categories with a flat; still-linked people, notices and items without a flat still sent; `NO_LONGER_LINKED` label in en / hi / mr; no test weakened except `sec7_…`; `NotificationTimingTesterIT` green. Fix-round rule: affected classes locally, CI is the full run.
> 6. Finish with `plan-check`, `handoff` (next: security-tester short SEC-7 check) and your own ▶ START NEXT AGENT block.

---
## 2026-12-22 — tester (T-END re-check) → developer
**Feature:** F-010 Notification service  **Stage result:** Testing FAIL (T-END re-check): **BUG-7 (Major)**, the B-047 trigger. BUG-8 (Minor, test-only race in `dev-f010-end.spec.ts`) fixed by me. Every T-END item itself passes
**Plan status set to:** Rework – dev (BUG-7) (owner / stage: developer, then tester short re-check, then security-tester short SEC-7 check)
**Branch:** `feature/F-010-notification-service`  **Last commit:** "F-010: test — T-END re-check: CI 51009379895 recorded, handoff final"  **Pushed:** yes

### What I did
- Re-checked T-END against `03-dev-notes.md` 13 and `06-manager-review.md` E4 / E5: `04-test-report.md` section 14 (table 14.1, all ✅).
- SEC-7: `MoneyDeliveryLinkIT` 4/4, `LinkChecksTest` 5/5, turned-round `MoneySecurityTesterIT.sec7_…IsSkippedAfterIt` (class 5/5); code read against `InboxItemRepository.VISIBLE`. Added `MoneyDeliveryLinkTesterIT` (2): co-owners of one flat on push and e-mail with `PAYMENT_RECORDED`; sell and buy back before the round → Sent.
- AC-5.6 over all 7 money types, OBS-2 guard, log link, S-40, `NO_LONGER_LINKED` in en / hi / mr, Playwright `dev-f010-end.spec.ts` 1/1 on a new DB (dropped; servers stopped by PID). Packages: unit 177, IT 386, 0 failed. No test weakened (only `sec7_…` turned round).
- `NotificationTimingTesterIT` alone locally: inbox 37.0 s for 6,000, hook 2.5 %.
- **CI:** `51000778626` on `905d065` green but `NotificationTimingTesterIT` inbox **59.1 s**; `51003087369` on `02d1fbb` (documents only) **red: the same test, inbox 64.0 s > 60 s** (everything else green). Earlier CI on the same expansion code: 15.7 s, 49.1 s. Both B-047 conditions met (over 54 s twice; failed once without a code change) → **BUG-7 (Major)**. I did not re-run the job to hide it.
- `51005655909` on `2b1df49` (documents only): backend green but `NotificationTimingTesterIT` inbox **55.9 s** (third run over 54 s); **e2e red** on `dev-f010-end.spec.ts` "the tenant figure": a race in the spec (checked `main` on the inbox list, read it while the details loaded) → **BUG-8**, fixed test-only (wait for the details URL and `inbox-item-body` with the amount; stricter, nothing loosened), 3 of 3 locally on a new DB. CI `51009379895` on `4143907` (with the fix): backend, frontend, e2e **green** (e2e 102 passed; `NotificationTimingTesterIT` 48.2 s).

### Instructions for developer (BUG-7)
1. Read `04-test-report.md` 14.6 and 14.7, `docs/PROJECT_PLAN.md` B-047, `06-manager-review.md` E4 (d), `03-dev-notes.md` 12.5 (the known remedy).
2. Do the B-047 remedy: render each Template once per distinct Value set in the expansion (same rows written: `ExpansionRowsIT.theExpansionWritesTheseRows` must stay unchanged and green; trap 1 kept; no mixing between requests, flats or societies of one batch, `MoneySecurityTesterIT.oneBatchNever…` green).
3. Do not change the numbers or limits of `NotificationTimingTesterIT` or `NotificationTimingIT`; do not weaken any other test.
4. Report the inbox time alone locally and on CI (two CI runs, both under 54 s, per B-047).

### Open questions / blockers
- For the Manager: B-047 has triggered; its backlog row can be marked as triggered when the fix lands.
- Product owner **Q-E1** (does not block): hi / mr drafts incl. `NO_LONGER_LINKED`; default approved as written.

## ▶ START NEXT AGENT
| | |
|---|---|
| **Next agent** | `developer` (F-010 BUG-7, the B-047 remedy); then `tester` (short re-check of BUG-7), then `security-tester` (short SEC-7 check) |
| **Feature** | F-010 Notification service, folder `docs/features/F-010-notification-service/` |
| **Branch** | `feature/F-010-notification-service` (base `housing_society_1`) |
| **Ready to start?** | ✅ Yes for the developer: report section 14, plan and this note committed and pushed; status "Rework – dev (BUG-7)". CI of the head may be green or red only on `NotificationTimingTesterIT` (BUG-7 is intermittent: 59.1, 64.0 red, 55.9, 48.2 s on the last four runs). ❌ for the security-tester until BUG-7 is fixed and CI is green |
| **Command** | `/next-step F-010` |
| **Waiting on you** | Optional: Q-E1 (hi / mr drafts incl. `NO_LONGER_LINKED`). Merge nothing: F-010 is not Done |

**Copy-paste prompt:**
> Use the **developer** agent for **F-010 Notification service** (`docs/features/F-010-notification-service/`), fix round **BUG-7** (Major): the B-047 remedy for the AC-1.6 inbox timing.
> 1. Read first: `CLAUDE.md` → `04-test-report.md` sections 14.6 and 14.7 → `docs/PROJECT_PLAN.md` backlog row B-047 → `06-manager-review.md` part "Slice E review" E4 (d) → `03-dev-notes.md` 12.5 (render each Template once per distinct Value set) and 13 → the latest note in `HANDOFF.md` (tester → developer, 2026-12-22).
> 2. Work on branch `feature/F-010-notification-service`. Never commit to `housing_society_1`, never force-push, never use `--no-verify`.
> 3. Check before starting: the F-010 status is "Rework – dev (BUG-7)" and the working tree is clean. CI of the head is green, or red on `NotificationTimingTesterIT` only (BUG-7 is intermittent; red run `51003087369`); any other red job means stop and report BLOCKED.
> 4. Task: make the 6,000-Recipient expansion cheaper by rendering each Template once per distinct Value set (dev notes 12.5), writing exactly the same rows (`ExpansionRowsIT.theExpansionWritesTheseRows` unchanged), keeping trap 1 and never mixing requests, flats, relations or societies of one batch. Do not change the numbers or limits of `NotificationTimingTesterIT` / `NotificationTimingIT`; do not weaken any test.
> 5. Focus on: inbox time alone locally and on two CI runs, both under 54 s (B-047); `MoneySecurityTesterIT`, `MoneyTypesTesterIT`, `NotificationStoreBulkTesterIT`, `MoneyDeliveryLinkIT` and `MoneyDeliveryLinkTesterIT` stay green. Fix-round rule: affected classes and their packages locally, CI is the full run.
> 6. Finish with `plan-check`, `handoff` (next: tester short re-check of BUG-7, then security-tester short SEC-7 check) and your own ▶ START NEXT AGENT block.

---
## 2026-12-22 — developer (BUG-7 fix round, B-047 remedy) → tester
**Feature:** F-010 Notification service  **Stage result:** Dev done (BUG-7)
**Plan status set to:** Dev done (BUG-7) (owner / stage: tester short re-check of BUG-7, then security-tester short SEC-7 check)
**Branch:** `feature/F-010-notification-service`  **Last commit:** "F-010: dev — BUG-7 second CI run recorded"  **Pushed:** yes

### What I did
- **Measured before changing** (`03-dev-notes.md` 14.2, temporary counters, `EXPLAIN ANALYZE`, Hibernate SQL; all removed): of the 33 s inbox for 6,000 Recipients, rendering was 0.7 s. The money audience did two queries per request (18 s), and the candidate link query (`flat_link` joined to `flat` by Hibernate) was planned on the statistics of tables the test loads moments before: 1 s per batch, 8 s with the generic plan, until autovacuum analysed them mid-run. That chance timing is the CI spread (15.7 to 64.0 s).
- **Fixed, same rows:** render once per distinct (language, Values) of a request (`NotificationProcessor.RenderKey`, local to the request); `NotificationAudience.refineAll` (money audience: bills, payments, viewer links once per batch, each request decided from its own flat, Source and candidates); `FlatRecipients.currentLinks` and `FlatBillingFacts.billViewerLinks(Collection)` read the link table alone and add flats, wings, tenancies by id.
- **Commits:** `ce9ffc5` (tests first: `RenderOnceIT`, `FlatLinkRowsIT`, green on the old code), `ca9a958` (render once + `refineAll`), `778ab03` (one-table link reads), then the notes commit.
- **Results:** `NotificationTimingTesterIT` alone **inbox 12.0 s** for 6,000 (hook 2.9 %); `NotificationTimingIT` alone 11.5 s for 2,400, reminder items after 23.2 s. Packages notification, flat, billing: 648 IT + 625 unit green; all unit 661 green. CI `51028522416` on `778ab03`: backend, frontend, e2e **green**, IT 1,040 (1 old skip), **inbox 4.3 s for 6,000, 2.5 s for 2,400**. Second CI run `51031217518` on `0179995` (notes): attempt 1 stopped at osv-scanner on a Maven Central HTTP 429 (no test ran), failed job re-run: **green**, IT 1,040, **inbox 4.3 s for 6,000, 2.5 s for 2,400**.
- **CI isolation:** checked, no change: failsafe runs one IT class at a time in one JVM (no fork or parallel settings); the spread came from the planner, not from neighbours.
- **No test changed, deleted or loosened** (`git diff 695425b -- backend/src/test`: only the two new files). Numbers and limits of both timing tests unchanged.

### Instructions for tester (short re-check of BUG-7)
1. Read `03-dev-notes.md` 14 (14.2 cause, 14.4 what did not change, 14.6 / 14.7 figures).
2. Run `NotificationTimingTesterIT` once alone and report the inbox time (dev 12.0 s); check CI figures of the two runs (`51028522416` and the notes-commit run).
3. Run `RenderOnceIT`, `FlatLinkRowsIT`, `ExpansionRowsIT`, `MoneySecurityTesterIT`, `MoneyTypesTesterIT`, `NotificationStoreBulkTesterIT`, `MoneyDeliveryLinkIT`, `MoneyDeliveryLinkTesterIT`, `BillingNotificationAudienceIT`, `FlatBillingFactsIT` and the notification / flat / billing packages (timing tests excluded); check that no existing test changed.
4. Command for the alone run: `cd backend && mvn -o -q -Dtest=none -Dit.test=NotificationTimingTesterIT -Dsurefire.failIfNoSpecifiedTests=false verify`.
5. What I am least sure about: the remaining local cost is the three inserts and the commit per batch (Docker Desktop transport, 14.2 no. 4); on a slow Windows machine the local figure may still vary (it was 11.5 to 12.0 s in four runs). The SPI addition `refineAll` and the two read-only `FlatLink` columns are new code paths the security-tester may want to look at (no mixing: 14.4).

### Open questions / blockers
- For the Manager: B-047 triggered and remedied; close it after the tester re-check. The B-047 wording named rendering, which was not the cause (deviation recorded in 14.9).
- Product owner **Q-E1** (does not block): hi / mr drafts incl. `NO_LONGER_LINKED`; default approved as written.

## ▶ START NEXT AGENT
| | |
|---|---|
| **Next agent** | `tester` (short re-check of F-010 BUG-7); afterwards `security-tester` (short SEC-7 check) |
| **Feature** | F-010 Notification service, folder `docs/features/F-010-notification-service/` |
| **Branch** | `feature/F-010-notification-service` (base `housing_society_1`) |
| **Ready to start?** | ✅ Yes: BUG-7 code, tests, notes section 14, registry, plan and this note committed and pushed; status "Dev done (BUG-7)" |
| **Command** | `/next-step F-010` |
| **Waiting on you** | Optional: Q-E1 (hi / mr drafts incl. `NO_LONGER_LINKED`; default approved as written). Merge nothing: F-010 is not Done |

**Copy-paste prompt:**
> Use the **tester** agent for **F-010 Notification service** (`docs/features/F-010-notification-service/`), **short re-check of BUG-7** (B-047 remedy, AC-1.6 inbox timing).
> 1. Read first: `CLAUDE.md` → `03-dev-notes.md` section 14 → `04-test-report.md` 14.6 and 14.7 → `docs/PROJECT_PLAN.md` B-047 → the latest note in `HANDOFF.md` (developer → tester, 2026-12-22).
> 2. Work on branch `feature/F-010-notification-service`. Never commit to `housing_society_1`, never force-push, never use `--no-verify`.
> 3. Check before starting: the F-010 status is "Dev done (BUG-7)", the working tree is clean and CI of the head is green (`gh run list --branch feature/F-010-notification-service --limit 3`). Otherwise stop and report BLOCKED.
> 4. Task: re-check BUG-7: `NotificationTimingTesterIT` once alone (inbox, hook, Deliveries), the CI figures of the developer's runs, `RenderOnceIT`, `FlatLinkRowsIT`, `ExpansionRowsIT` (unchanged), `MoneySecurityTesterIT`, `MoneyTypesTesterIT`, `NotificationStoreBulkTesterIT`, `MoneyDeliveryLinkIT`, `MoneyDeliveryLinkTesterIT`, and the notification / flat / billing packages; confirm no existing test changed. Add the BUG-7 part to `04-test-report.md`.
> 5. Focus: inbox under 54 s on CI on every run (B-047); same rows; no mixing of requests, flats, relations or societies in one batch; per-person Values and languages keep their own text; a Template error fails only its own request. Fix-round rule: affected classes locally, CI is the full run.
> 6. Finish with `plan-check`, `handoff` (next: security-tester short SEC-7 check, also a look at `NotificationAudience.refineAll` and the one-table link reads) and your own ▶ START NEXT AGENT block.

---
## 2026-12-22 — tester (BUG-7 short re-check) → security-tester
**Feature:** F-010 Notification service  **Stage result:** PASS (BUG-7 closed; 0 new defects; 0 Critical, 0 Major open)
**Plan status set to:** Testing done (BUG-7 closed) (owner / stage: security-tester short SEC-7 check)
**Branch:** `feature/F-010-notification-service`  **Last commit:** "F-010: test — BUG-7 re-check: CI recorded, handoff final"  **Pushed:** yes

### What I did
- Re-checked BUG-7 against `03-dev-notes.md` 14 and B-047: `04-test-report.md` section 15.
- **CI** `51047631721` on `93ff058`: backend, frontend, e2e **green** (unit 661, IT 1,041 with 1 old skip, e2e 102); `NotificationTimingTesterIT` inbox **3,588 ms** for 6,000.
- `NotificationTimingTesterIT` alone locally: **inbox 12.5 s for 6,000**, hook 3.2 %, Deliveries out of Queued in 27.5 s. CI figures read from the logs myself: `51028522416` 4,252 ms, `51031217518` 4,261 ms, `51035777619` 4,652 ms (6,000); `NotificationTimingIT` 2.5 to 2.7 s (2,400). All far under the 54 s line (was up to 64.0 s).
- Same rows (`ExpansionRowsIT` unchanged, 2/2); `RenderOnceIT`, `FlatLinkRowsIT`, `MoneySecurityTesterIT`, `MoneyTypesTesterIT`, `NotificationStoreBulkTesterIT`, `MoneyDeliveryLinkIT`, `MoneyDeliveryLinkTesterIT`, `BillingNotificationAudienceIT`, `FlatBillingFactsIT` green. Packages notification / flat / billing: unit 268, IT 652 (timing tests excluded), 0 failed.
- No existing test changed (`git diff 695425b..HEAD -- backend/src/test web/e2e`: only the developer's two new files).
- Added `backend/src/test/java/com/hsp/billing/MoneyBatchTesterIT.java`: one batch of 12 requests (bills of two months for three flats, a payment, reminders, an overdue reminder, a notice) checked against each person's own My bills / My payments / My dues (owner of one flat and tenant of another, owner since a later date, tenant with the tenancy's date, ended link, family, Hindi reader) plus a second society pending at the same time. Mutation-checked (flat filter of the audience removed temporarily: the test fails).

### Instructions for security-tester (short SEC-7 check)
1. Read `05-security-report.md` slice E (SEC-7 row), `03-dev-notes.md` 13.4 (SEC-7 behaviour) and 14 (BUG-7), `04-test-report.md` sections 14 and 15.
2. SEC-7: confirm the fix closes the finding (`LinkChecks`, `MoneyDeliveryLinkIT`, `MoneyDeliveryLinkTesterIT`, turned-round `MoneySecurityTesterIT.sec7_…`).
3. Also look at the BUG-7 code paths: `NotificationAudience.refineAll` (SPI default; `BillingNotificationAudience.refineAll` reads bills, payments and viewer links once per batch) and the one-table link reads (`FlatRecipients.currentLinks`, `FlatBillingFacts.billViewerLinks(Collection)`, new `FlatLinkRepository` / `FlatRepository` / `TenancyRepository` queries, read-only `FlatLink.flatId` / `tenancyId`): no widening, no cross-society read (row-level security), soft-deleted flats, wings, tenancies and links still excluded.

### Open questions / blockers
- For the Manager: B-047 remedied and re-checked (PASS); the backlog row can be closed.
- Product owner **Q-E1** (does not block): hi / mr drafts incl. `NO_LONGER_LINKED`; default approved as written.

## ▶ START NEXT AGENT
| | |
|---|---|
| **Next agent** | `security-tester` (F-010 short SEC-7 check, also `NotificationAudience.refineAll` and the one-table link reads) |
| **Feature** | F-010 Notification service, folder `docs/features/F-010-notification-service/` |
| **Branch** | `feature/F-010-notification-service` (base `housing_society_1`) |
| **Ready to start?** | ✅ Yes: report section 15, new test, plan and this note committed and pushed; status "Testing done (BUG-7 closed)"; CI of the head green |
| **Command** | `/next-step F-010` |
| **Waiting on you** | Optional: Q-E1 (hi / mr drafts incl. `NO_LONGER_LINKED`). Merge nothing: F-010 is not Done |

**Copy-paste prompt:**
> Use the **security-tester** agent for **F-010 Notification service** (`docs/features/F-010-notification-service/`), **short SEC-7 check** (plus the BUG-7 code paths).
> 1. Read first: `CLAUDE.md` → `05-security-report.md` slice E (SEC-7 row) → `06-manager-review.md` part "Slice E review" E4 (a) → `03-dev-notes.md` sections 13.4 and 14 → `04-test-report.md` sections 14 and 15 → the latest note in `HANDOFF.md` (tester → security-tester, 2026-12-22).
> 2. Work on branch `feature/F-010-notification-service`. Never commit to `housing_society_1`, never force-push, never use `--no-verify`.
> 3. Check before starting: the F-010 status is "Testing done (BUG-7 closed)", the working tree is clean and CI of the head is green (`gh run list --branch feature/F-010-notification-service --limit 3`). Otherwise stop and report BLOCKED.
> 4. Task: confirm SEC-7 is fixed (a money Delivery whose person no longer holds a current link of a stored relation to the flat is Skipped `NO_LONGER_LINKED`; still-linked people, notices and items without a flat still sent) and look at the BUG-7 code paths: `NotificationAudience.refineAll` / `BillingNotificationAudience.refineAll` and the one-table link reads (`FlatRecipients.currentLinks`, `FlatBillingFacts.billViewerLinks(Collection)`, new repository queries, read-only `FlatLink.flatId` / `tenancyId`). Add the short part to `05-security-report.md`.
> 5. Focus: no widening of who sees which money item or figure; no mixing of requests, flats, relations or societies in one batch; row-level security and soft deletes (flat, wing, tenancy, link) still apply to the new one-table queries. Fix-round rule: affected classes locally, CI is the full run.
> 6. Finish with `plan-check`, `handoff` (next: Manager review of T-END and BUG-7) and your own ▶ START NEXT AGENT block.

## 2026-12-22 — security-tester (short SEC-7 check, BUG-7 code paths) → manager
**Feature:** F-010 Notification service  **Stage result:** PASS WITH RISKS (SEC-7 closed; 0 Critical, 0 High, 0 Medium; 1 new Low SEC-10; 2 observations)
**Plan status set to:** Security done (SEC-7 closed, BUG-7 checked) (owner / stage: Manager review of T-END and BUG-7)
**Branch:** `feature/F-010-notification-service`  **Last commit:** "F-010: security — short SEC-7 check: report, two security tests, plan and handoff"  **Pushed:** yes

### What I did
- `05-security-report.md`, last section "Short SEC-7 check and BUG-7 code paths".
- **SEC-7 closed:** `LinkChecks` in `DeliveryWorker.send` (worker and `sendNow`) and `NotificationDispatcher.sendAll`; same rule as `InboxItemRepository.VISIBLE`. Bypass attempts fail: a retry, a push held in quiet hours (dev tests re-run), two servers at once and later rounds (my new `MoneyDeliveryLinkSecurityTesterIT`). Still-linked people, notices and items without a flat are still sent.
- **BUG-7 code paths:** `refineAll` decides each request only from its own flat, Source and candidates (Read; `MoneyBatchTesterIT` and the others re-run). One-table link reads as `hsp_app` (my new `LinkReadsSecurityTesterIT`, 4 tests):
  - only the bound society's rows, also when foreign ids are handed in; nothing when no society is bound; no society parameter in any new query;
  - a link removed by mistake and its tenancy (through the API) and a deleted flat never count;
  - `FlatLink.flatId` / `tenancyId` cannot be written through the entity (update or insert).
- Local: unit `LinkChecksTest` 5; IT 208 (whole `com.hsp.flat` package and the named money and notification classes): 0 failed. No main code changed, no server started, no database created.
- CI `51060047562` on `41532b1`: backend, frontend, e2e green (unit 661, IT 1,046 with 1 old skip; my 5 tests green; `NotificationTimingTesterIT` inbox 3.7 s).

### Findings for the Manager
- **SEC-10 (Low, F-010):** `FlatBillingFacts.billViewerLinks(Collection)` gives a tenant link with no own date whose tenancy is soft-deleted `visibleFrom = null`, which means "sees every bill". The screens' one-member read refuses the same data. The pre-BUG-7 join gave the same answer, and the API cannot reach this state (a tenancy is soft-deleted only when none of its links is left). Recorded by `LinkReadsSecurityTesterIT.sec10_…_recorded`; turn that test round when fixed. Proposed fix: fail closed for such a row. Proposed planning: Phase 1 phase end, backlog row to be added by the Manager.
- OBS-S1 (a link ending in the milliseconds between the check and the provider call), OBS-S2 (a soft-deleted wing under a live flat: unreachable, the same as before). No action needed.

### Open questions / blockers
- None blocking. Product owner Q-E1 (hi / mr drafts incl. `NO_LONGER_LINKED`) still open, does not block.

## ▶ START NEXT AGENT
| | |
|---|---|
| **Next agent** | `manager` (review of T-END and BUG-7 of F-010) |
| **Feature** | F-010 Notification service, folder `docs/features/F-010-notification-service/` |
| **Branch** | `feature/F-010-notification-service` (base `housing_society_1`) |
| **Ready to start?** | ✅ Yes: report section, two security tests, plan and this note committed and pushed; status "Security done (SEC-7 closed, BUG-7 checked)"; no Critical or High finding |
| **Command** | `/next-step F-010` |
| **Waiting on you** | Optional: Q-E1 (hi / mr drafts incl. `NO_LONGER_LINKED`). Merge nothing until the Manager's final sign-off |

**Copy-paste prompt:**
> Use the **manager** agent for **F-010 Notification service** (`docs/features/F-010-notification-service/`), **review of T-END and BUG-7** (final review of the feature).
> 1. Read first: `CLAUDE.md` → `05-security-report.md` last section ("Short SEC-7 check and BUG-7 code paths": verdict, findings SEC-10, OBS-S1, OBS-S2) → `04-test-report.md` sections 14 and 15 → `03-dev-notes.md` sections 13 and 14 → `06-manager-review.md` part "Slice E review" (E4, E5) → the latest note in `HANDOFF.md` (security-tester → manager, 2026-12-22).
> 2. Work on branch `feature/F-010-notification-service`. Never commit to `housing_society_1`, never force-push, never use `--no-verify`.
> 3. Check before starting: the F-010 status is "Security done (SEC-7 closed, BUG-7 checked)", the working tree is clean and CI of the head is green (`gh run list --branch feature/F-010-notification-service --limit 3`). Otherwise stop and report BLOCKED.
> 4. Task: review T-END (E5 tasks incl. SEC-7, AC-5.6, OBS-2 guard, S-39 / S-40) and BUG-7 (B-047 remedy, dev deviation 14.9), and decide: (a) close BUG-7 and B-047; (b) SEC-10 (Low, not reachable through the API): add a backlog row and pick its phase; (c) observations OBS-S1, OBS-S2. Then the final F-010 review and sign-off decision; if signed off, mark F-010 Done and prepare the pull request `feature/F-010-notification-service` → `housing_society_1`.
> 5. Focus: only Critical or High findings and Critical or Major defects block (ADR-008); SEC-7 closed; BUG-7 closed with no test weakened (`ExpansionRowsIT` unchanged); no widening of who sees which money item.
> 6. Finish with `plan-check`, `handoff` and your own ▶ START NEXT AGENT block.

---
## 2026-12-22 — manager (final review, mode C) → product owner (merge PR #22) → business-analyst (next feature)
**Feature:** F-010 Notification service  **Stage result:** SIGNED OFF, **DONE**
**Plan status set to:** Done
**Branch:** `feature/F-010-notification-service`  **Last commit:** the commit "F-010: manager — handoff, PR #22 ..." that carries this note  **Pushed:** yes  **Pull request:** #22 https://github.com/surajmane24/housing_society_project/pull/22 (not merged; the product owner merges)

### What I did
- Final review in `06-manager-review.md`, part "Final review (mode C)":
  - traceability of all 120 ACs (F3)
  - rulings (F4)
  - carried-forward items (F5)
  - my own evidence (F6)
- Pre-checks passed:
  - status "Security done (SEC-7 closed, BUG-7 checked)", tree clean
  - CI 51062238421 green on `8e8832a`
  - `housing_society_1` had not moved (`730a425` is the merge base), so no merge was needed
- My re-run on `8e8832a`, 0 failed:
  - 43 unit and 40 IT (T-END and BUG-7 classes)
  - `NotificationTimingTesterIT` alone: inbox 18.9 s for 6,000, hook 2.5 %
- Rulings:
  - BUG-7 and B-047 **closed**; dev deviation 14.9 accepted
  - T-END (E5) accepted
  - **SEC-10 → new B-048** (Low, Phase 1, before the Phase 1 sign-off)
  - OBS-S1 and OBS-S2 accepted, no item
  - **Q-E1: default applied, hi/mr drafts approved as written** (native-speaker review stays with B-024)
  - BUG-8 closed
- Plan updates:
  - F-010 **Done**
  - B-047 closed, B-048 added
  - AC-1.6 risk row closed
  - new Phase 1 phase-end bullet: T-E0 and T-E0b are merged with PR #22; record the inbox time; B-048 done
  - status log line
- Pull request #22 created to `housing_society_1`. Its body lists the deployment items: V18, V19, config keys, Spring Boot 4.2.1, pnpm overrides, husky.

### Open questions / blockers
- None blocking. The product owner merges PR #22 and chooses the next Phase 1 batch.

## ▶ START NEXT AGENT
| | |
|---|---|
| **Next agent** | **You, the product owner:** review and merge pull request #22 (`feature/F-010-notification-service` → `housing_society_1`). After that: `business-analyst` for the next Phase 1 feature (plan default **F-006 Extra / one-time charges**; F-007, F-008 and F-009 can also start now; you choose the batch, ADR-008) |
| **Feature** | F-010 Done. Next: F-006 (folder `docs/features/F-006-<slug>/`, created by the BA) |
| **Branch** | new `feature/F-006-<slug>` from the latest `origin/housing_society_1` **after** PR #22 is merged |
| **Ready to start?** | ❌ Not yet for the BA: PR #22 must be merged first (F-008 and F-009 build on F-010, and F-006 should branch from a main branch that has F-010). ✅ Yes for you: PR #22 is open, CI green |
| **Command** | merge https://github.com/surajmane24/housing_society_project/pull/22 on GitHub, then `/feature F-006` |
| **Waiting on you** | (1) Merge PR #22, then run `pnpm install` once (husky `prepare`). Migrations V18 and V19 run on the next backend start. (2) Choose the next Phase 1 batch (default F-006; F-007, F-008, F-009 possible). (3) Optional: native-speaker review of the hi/mr notification texts (B-024). Before any real mail host: B-045. Before real push: DC-10 (B-007, Firebase project, Apple membership) |

**Copy-paste prompt (after PR #22 is merged):**
> Use the **business-analyst** agent for **F-006 Extra / one-time charges** (Phase 1).
> 1. Read first: `CLAUDE.md` → `docs/PROJECT_PLAN.md` (Phase 1 table row F-006, backlog items naming F-006 or billing, the Phase 1 phase-end checks) → `docs/FEATURE_REGISTRY.md` (billing engine `ChargeService`, ADR-013) → `docs/features/F-004-maintenance-billing/` (01 and 02) and `docs/features/F-010-notification-service/02-design.md` (money notification types, if extra charges should notify residents).
> 2. Run `git fetch origin` and create `feature/F-006-<slug>` from the latest `origin/housing_society_1` (it must contain the F-010 merge). Never commit to `housing_society_1`, never force-push, never use `--no-verify`.
> 3. Check before starting: PR #22 (F-010) is merged and F-010 is Done in the plan. Otherwise stop and report BLOCKED.
> 4. Task: write `01-requirements.md` for F-006 (charge selected flats or all flats: repairs, events, penalties; reuses the billing engine), with user stories, acceptance criteria and open questions for the product owner.
> 5. Focus: reuse of `ChargeService` and the billing lock (ADR-013), resident visibility rules of F-005 (owner / tenant / family), whether an extra charge sends a notification through F-010, B-048 (SEC-10) touches the flat module and may join a flat-module feature.
> 6. Finish with `plan-check`, `handoff` and your own ▶ START NEXT AGENT block.
