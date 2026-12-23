# F-006 Extra / one-time charges: handoff notes

Newest note at the bottom.

---
## 2026-12-23 (time not recorded: the agent has no clock) — business-analyst → architect
**Feature:** F-006 Extra / one-time charges  **Stage result:** DONE
**Plan status set to:** Requirements done
**Branch:** `feature/F-006-extra-charges`  **Last commit:** committed by the main session (`F-006: requirements — 01-requirements.md`; this agent has no shell)  **Pushed:** by the main session

### What I did
- Wrote `01-requirements.md`: 8 stories, 58 ACs, 16 business rules, 17 edge cases, screens S-42 to S-44 and the extended bill screens, traceability table (section 12).
- Kept the scope to the plan row: charge all or selected flats once (repairs, events, fines) through the billing engine. Nothing recurring, no drafts, no approval, no per-flat amounts.
- Reuse check on the registry and the code: `ChargeService.issue`, `NumberSeries`, `DuesLedger`, `BillingLock`, `BillCancelService`, `ChargeCalculator`, `FlatPicker`, `BillingVisibility`, `DocumentService`, F-010 type recipe (section 11). Nine traps in the code and schema listed for the design (section 13).
- 13 product-owner questions, each with its default **applied** as the product owner instructed on 2026-12-23 ("use the recommended defaults, record them, list them at the end"). None blocks.
- Decided B-048 (F-010/SEC-10): not part of F-006, with the reason and the condition under which the architect pulls it in (section 13).
- Plan: F-006 row set to Requirements done. Plan check: F-006 in scope ✅, deps ✅ (F-004 Done; F-005 and F-010, which it also uses, Done), branch `feature/F-006-extra-charges` ✅, status → Requirements done.

### Self-verification
- Input items covered: 15 / 15 (table in `01-requirements.md` section 12: the five parts of the plan row, the reuse focus points of the task, F-015 reuse, B-048 decision).
- Partial or not done: none. Not verified by me: nothing was run (no shell); the facts about the code come from reading `com.hsp.billing` and `V15`, `V17`.

### Instructions for architect
1. Read: `CLAUDE.md` → `01-requirements.md` (sections 4, 10, 13 closely) → plan rows F-006, F-015, B-048 → ADR-013, ADR-015, ADR-016 → F-004, F-005, F-010 `02-design.md` (F-010: 2.3 and 5.8) → `docs/FEATURE_REGISTRY.md`.
2. Do: design US-1 to US-8 on the applied defaults; answer D-1 to D-7; keep C-1 to C-5; give an AC → task → test table for the 58 ACs and an estimate per slice (A issue, B view and cancel, C notification).
3. Reuse: the components of section 11. A one-time bill is a `bill` of a new kind with one line of a new source; no second bill table, no second writer, no second visibility rule.
4. Watch out for:
   - **Key business rules:** each flat gets its own bill at once in the same number series (BR-4); one amount rule per charge, same amount or per sq.ft (BR-2); due date 0 to 60 days after the charge date (BR-6); never edited, only cancelled, one bill or the whole charge, paid-directly bills protected (BR-10); late fee as for monthly bills, on the next monthly bill (BR-9, Q5); visibility exactly as for bills (BR-11, Q6); one-time charges must not touch the monthly set-up (BR-14).
   - **Riskiest parts:** AC-8.7 (today `latestMonth()` and `existsBy()` count every bill, and a `bill_run` row for a charge could stop the automatic run); the repeated request and parallel runs (AC-2.4, AC-2.5; no unique index protects one-time bills); every place that prints a month for a bill, above all tenant views and stored receipts (AC-3.8, AC-6.2); line source `PENALTY` is the late fee, not a fine; exactly one of `BILL_ISSUED` / `CHARGE_ISSUED` per bill (AC-7.4).
   - **B-048:** only if your design changes `FlatBillingFacts` or `FlatRecipients` (D-7); then a small own task and a line to the Manager.

### Open questions / blockers
- Q1 to Q13 (section 10): defaults applied, for the product owner's review; none blocks. Q5 (late fee on unpaid one-time bills) has a money effect on residents and Q6 (tenants see one-time bills from move-in) a privacy effect: the product owner should look at these two first → for user.
- DC-11 (new device check) to be added to B-007 → for manager.
- B-048 stays where the Manager planned it unless D-7 says the flat module changes → for architect, manager.

## ▶ START NEXT AGENT
| | |
|---|---|
| **Next agent** | `architect` |
| **Feature** | F-006 Extra / one-time charges, folder `docs/features/F-006-extra-charges/` |
| **Branch** | `feature/F-006-extra-charges` (base `housing_society_1`) |
| **Ready to start?** | ✅ Yes: `01-requirements.md` done (8 stories, 58 ACs), status Requirements done, no blocking question |
| **Command** | `/next-step F-006` |
| **Waiting on you** | Nothing blocks. Q1 to Q13 have their defaults applied for your review (section 10); look first at Q5 (late fee on unpaid one-time bills) and Q6 (tenants see one-time bills from move-in) |

**Copy-paste prompt:**
> Use the **architect** agent for **F-006 Extra / one-time charges** (`docs/features/F-006-extra-charges/`).
> 1. Read first: `CLAUDE.md` → `docs/features/F-006-extra-charges/01-requirements.md` (all; sections 4, 10 and 13 closely) → `docs/PROJECT_PLAN.md` (F-006 and F-015 rows, B-048, Phase 1 phase-end checks) → `docs/decisions/ADR-013-billing-engine.md`, `ADR-015-dues-ledger.md`, `ADR-016-notification-service.md` → F-004 `02-design.md`, F-005 `02-design.md`, F-010 `02-design.md` (sections 2.3 and 5.8) → `docs/FEATURE_REGISTRY.md` → the latest note in `HANDOFF.md` (business-analyst → architect, 2026-12-23).
> 2. Work on branch `feature/F-006-extra-charges` (`git switch feature/F-006-extra-charges`). Never commit to `housing_society_1`.
> 3. Check before starting: `01-requirements.md` exists and the plan status of F-006 is Requirements done. If any is false, stop and report BLOCKED.
> 4. Your task: design F-006 on the applied defaults Q1 to Q13 → deliver `02-design.md` (and an ADR-013 amendment if the bill model changes), committed and pushed on the feature branch.
> 5. Focus on: US-1 to US-8 (58 ACs) with an AC → task → test table; design questions D-1 to D-7, constraints C-1 to C-5 and the nine traps of section 13. Reuse: `ChargeService.issue`, `NumberSeries`, `DuesLedger`, `BillingLock`, `BillCancelService` and `BillCancellationPolicy`, `ChargeCalculator`, `FlatPicker`, `FlatBillingFacts`, `BillingVisibility`, `DocumentService`, `BillingNotificationTypes` (new type `CHARGE_ISSUED`). Watch out: one-time bills must not lock the first billing month, shift rate months or stop the automatic run (AC-8.7); line source `PENALTY` is the late fee, not a fine; exactly one of `BILL_ISSUED` / `CHARGE_ISSUED` per bill; B-048 only if you change the flat module (D-7).
> 6. Finish with `plan-check`, `handoff` and your own ▶ START NEXT AGENT block.

---
## 2026-12-23 01:35 — architect → developer
**Feature:** F-006 Extra / one-time charges  **Stage result:** DONE
**Plan status set to:** Design done
**Branch:** `feature/F-006-extra-charges`  **Last commit:** `a5f1fee F-006: design — 02-design.md, V20 design SQL, ADR-013 amended` (this note follows in its own commit)  **Pushed:** yes

### What I did
- Wrote `02-design.md`: decisions D-1 to D-7, constraints C-1 to C-5, the nine traps verified against the code (section 0.3), 12 endpoint rows (6 new), 5 new error codes, data model, backend classes, screens, security, 10 tasks, and the AC → task → place → test table with **58 rows** (section 12).
- Wrote `design-sql/V20__one_time_charges.sql` and applied it after V1 to V19 on PostgreSQL 16.16 in a throw-away database (removed): 16 probes of the new CHECKs, row-level security and grants behaved as designed. Speed and the late-fee amount of AC-3.5 were **not** checked; the developer's tests prove them.
- Amended ADR-013 (one-time bills have no bill run and no billing month; `IssueOrigin`; lock mode of issue; save once for charges). No new ADR.
- Updated `docs/architecture/ARCHITECTURE.md` (billing module row, "Save once" row) and the plan (F-006 row, one risk line).
- Reuse check on the registry and the code: everything of requirements section 11 is reused; new are only `one_time_charge`, the `OneTimeCharge*` classes, `RequestKeys` (extracted from `PaymentService`) and screens S-42 to S-44.
- Plan check: F-006 in scope ✅, deps ✅ (F-004, F-005, F-010 Done), branch `feature/F-006-extra-charges` ✅, status → Design done.

### Self-verification
- Input items covered: 58 / 58 ACs (`02-design.md` section 12), D-1 to D-7 (0.1), C-1 to C-5 (0.2), 9 / 9 traps (0.3).
- Partial or not done: none. Not verified by running: AC-1.7, AC-2.8, AC-7.7 (speed) and AC-3.5 (₹78.90); no test in the repository was run in this stage (documents only).

### Instructions for developer
1. Read: `CLAUDE.md` → `02-design.md` (section 9 first, then 0 to 8 and 12) → `design-sql/V20__one_time_charges.sql` → `01-requirements.md` → ADR-013 (amendment of 2026-12-23) → `docs/FEATURE_REGISTRY.md`.
2. Do, in this order, one commit per task: **T-1** schema and engine → **T-2** preview and issue API → **T-3** dues, late fee, speed → **T-4** reads (lists, details, PDFs, resident views) → **T-5** cancel → **T-6** `CHARGE_ISSUED` → **T-7** shared → **T-8** web → **T-9** mobile → **T-10** end (merge main, browser test, screenshots, registry, dev notes with the 58-row table). The test classes that prove each task are in 9.1 and section 12.
3. Reuse: `ChargeService.issue` (new `IssueOrigin`, old signature kept), `NumberSeries`, `DuesLedger`, `BillingLock`, `BillCancelService` (`cancelAll` for month and charge), `BillCancellationPolicy`, `ChargeCalculator`, `BillingPlanner.ruleOf`, `FlatBillingFacts` (read only), `BillingVisibility` (unchanged), `DocumentService`, `BillingNotificationTypes`, `FlatPicker`, `ListPage`, `CancelBillsDialog`, `dueLabel`.
4. Watch out for (all 16 traps are in 9.3):
   - A one-time bill has **no bill run and no billing month**. Never write a `bill_run` row or a month for it (AC-8.7).
   - Pass the late-fee rule in the `IssueRequest`, or the bill silently has no late fee (AC-3.5).
   - `PENALTY` is the late fee. A fine is a `ONE_TIME_CHARGE` line of category `FINE`.
   - Issue: lock first, then the repeat check, then the preview token. Keep the request key after `BILLING_BUSY`.
   - `BillCancelService.doCancel` calls `toMonth(b.getBillingMonth())` for the audit row: fix it in T-1, before any one-time bill can be cancelled.
   - Exactly one of `BILL_ISSUED` / `CHARGE_ISSUED` per bill. No change in `com.hsp.notification` and none in `com.hsp.flat`.
   - `oneTimeChargeId` never in a resident answer; the title of a bill a tenant may not see never leaves the server.
   - Old tests stay green without change, except the list in 9.4; each changed test goes into the dev notes.

### Open questions / blockers
- None blocks.
- Q5 (an unpaid one-time bill gets the society's late fee on the next monthly bill) and Q6 (tenants see one-time bills from move-in): built on the defaults; to change, say so before slice A is finished → for user.
- Refinements R-1 to R-7 (`02-design.md` 11.2): R-1 a repeated request during a long issue gets "Billing is busy" and the charge on the next try; R-2 bills lists are ordered by bill date; R-3 the month filter shows one-time bills by charge date; R-4 an amount of ₹0.00 is refused; R-5 no flats or repeated flats are field errors; R-6 an endpoint gives today and the proposed due date; R-7 selected flats are seen through "Show bills" → for manager.
- B-048 is **not** in F-006: the design does not change the flat module (D-7). It stays in the Phase 1 phase-end fix round → for manager.
- DC-11 to be added to B-007 → for manager.

## ▶ START NEXT AGENT
| | |
|---|---|
| **Next agent** | `developer` |
| **Feature** | F-006 Extra / one-time charges, folder `docs/features/F-006-extra-charges/` |
| **Branch** | `feature/F-006-extra-charges` (base `housing_society_1`) |
| **Ready to start?** | ✅ Yes: `02-design.md` and `design-sql/V20__one_time_charges.sql` done, status Design done, no blocking question |
| **Command** | `/next-step F-006` |
| **Waiting on you** | Nothing blocks. Q1 to Q13 are built on their defaults; look first at Q5 (late fee on unpaid one-time bills) and Q6 (tenants see one-time bills from move-in). Refinements R-1 to R-7 (section 11.2) are for the Manager |

**Copy-paste prompt:**
> Use the **developer** agent for **F-006 Extra / one-time charges** (`docs/features/F-006-extra-charges/`).
> 1. Read first: `CLAUDE.md` → `docs/features/F-006-extra-charges/02-design.md` (section 9 first, then 0 to 8 and 12) → `design-sql/V20__one_time_charges.sql` → `01-requirements.md` → `docs/decisions/ADR-013-billing-engine.md` (amendment of 2026-12-23) → `docs/FEATURE_REGISTRY.md` → the latest note in `HANDOFF.md` (architect → developer, 2026-12-23 01:35).
> 2. Work on branch `feature/F-006-extra-charges` (`git switch feature/F-006-extra-charges`). Never commit to `housing_society_1`.
> 3. Check before starting: `02-design.md` exists and the plan status of F-006 is Design done. If any is false, stop and report BLOCKED.
> 4. Your task: build T-1 to T-10 in order, one commit per task, web and mobile, with the tests of section 12 → deliver the code and `03-dev-notes.md` (58-row AC table, deviations, changed old tests), committed and pushed on the feature branch.
> 5. Focus on: US-1 to US-8 (58 ACs). Reuse: `ChargeService.issue` (new `IssueOrigin`), `NumberSeries`, `DuesLedger`, `BillingLock`, `BillCancelService`, `ChargeCalculator`, `FlatBillingFacts` (read only), `BillingVisibility` (unchanged), `DocumentService`, `BillingNotificationTypes`, `FlatPicker`, `ListPage`, `CancelBillsDialog`. Watch out: a one-time bill has no bill run and no billing month (never write either); pass the late-fee rule in the `IssueRequest`; a fine is never a `PENALTY` line; lock first, then the repeat check, then the preview token; exactly one of `BILL_ISSUED` / `CHARGE_ISSUED` per bill; no change in `com.hsp.flat` or `com.hsp.notification`.
> 6. Finish with `plan-check`, `handoff` and your own ▶ START NEXT AGENT block.

---
## 2026-12-23 10:47 — developer → developer
**Feature:** F-006 Extra / one-time charges  **Stage result:** DONE for the backend part (T-1 to T-6); T-7 to T-10 open
**Plan status set to:** In development
**Branch:** `feature/F-006-extra-charges`  **Last commit:** `3546bac F-006: dev — T-6 CHARGE_ISSUED notification for one-time bills` (code), then this documents commit  **Pushed:** yes

### What I did
- T-1 to T-6, one commit each: V20, one-time bills in `ChargeService`, preview, issue, lists, details, cancel (E1 to E6), one-time bills in dues, payments, resident views and PDFs, `CHARGE_ISSUED`.
- Backend run: 674 unit and 1,134 integration tests, 0 failed, 1 old skip. CI: run `51233311868` on `3546bac` (all code of T-1 to T-6): backend, frontend and e2e (102 browser tests) green.
- Speed with 2,000 flats: preview 3.6 s, issue 7.8 to 8.0 s, notification requests 7.0 % of the issue, 2,400 inbox items in 5.6 s
- `openapi.json`, `schema.d.ts`, the notification type and its label in shared are current. Nothing changed in web, mobile, `com.hsp.flat` or `com.hsp.notification`.

### Self-verification
- 58 ACs: 35 complete, 23 proven in the backend and waiting for a screen or shared part (`03-dev-notes.md` section 8).
- Not done: T-7, T-8, T-9, T-10.

### Instructions for developer
1. Read: `03-dev-notes.md` (6, 7, 8) → `02-design.md` (6, 9, 12) → `01-requirements.md`.
2. Do: T-7 shared → T-8 web → T-9 mobile → T-10 end tasks (merge `origin/housing_society_1`, browser test and seed, `reset.sql`, screenshots, registry, README note, complete the dev notes, status Dev done).
3. Reuse: generated types, `FlatPicker`, `ListPage`, `CancelBillsDialog`, `dueLabel`, `newRequestKey()`.
4. Watch out for: `billingMonth` is null and `title` is set for a one-time bill; field errors of the issue call start with `charge.`; use `validation.money`, there is no `validation.decimals`; the page type of E4 is `PageResponseOneTimeChargeListItem`; keep the request key after `BILLING_BUSY`; the five `errors.<CODE>` texts are still missing in the shared locale files.

### Open questions / blockers
- None blocks. Q5 and Q6 are built on their defaults → for user.
- A tenant can see the number of an earlier one-time bill in a late-fee breakdown, as for monthly bills today (`03-dev-notes.md` section 7) → for security-tester.
- Plan check: F-006 in scope ✅, deps ✅, branch ✅, status → In development.

## ▶ START NEXT AGENT
| | |
|---|---|
| **Next agent** | `developer` |
| **Feature** | F-006 Extra / one-time charges, folder `docs/features/F-006-extra-charges/` |
| **Branch** | `feature/F-006-extra-charges` (base `housing_society_1`) |
| **Ready to start?** | ✅ Yes: the backend (T-1 to T-6) is built, tested and pushed; `openapi.json` and `schema.d.ts` are current; `03-dev-notes.md` exists; no blocking question |
| **Command** | `/next-step F-006` |
| **Waiting on you** | Nothing blocks. Q1 to Q13 are built on their defaults; look first at Q5 (late fee on unpaid one-time bills) and Q6 (tenants see one-time bills from move-in) |

**Copy-paste prompt:**
> Use the **developer** agent for **F-006 Extra / one-time charges** (`docs/features/F-006-extra-charges/`), **T-7 to T-10 only**.
> 1. Read first: `CLAUDE.md` → `docs/features/F-006-extra-charges/03-dev-notes.md` (sections 6, 7 and 8 first) → `02-design.md` (sections 6, 9 and 12) → `01-requirements.md` → `docs/FEATURE_REGISTRY.md` → the latest note in `HANDOFF.md` (developer → developer, 2026-12-23).
> 2. Work on branch `feature/F-006-extra-charges` (`git switch feature/F-006-extra-charges`). Never commit to `housing_society_1`.
> 3. Check before starting: `03-dev-notes.md` shows T-1 to T-6 done and the plan status of F-006 is In development. If any is false, stop and report BLOCKED.
> 4. Your task: build T-7 shared → T-8 web → T-9 mobile → T-10 end tasks, one commit per task, with the tests of design section 12 → complete `03-dev-notes.md` (58-row table, screens, end-to-end results) and set the plan status to Dev done, committed and pushed on the feature branch.
> 5. Focus on: the ⚠️ rows of `03-dev-notes.md` section 8. Reuse: the generated types in `packages/shared/api/schema.d.ts`, `FlatPicker`, `ListPage`, `CancelBillsDialog`, `dueLabel`, `newRequestKey()`. Watch out: a one-time bill has a title and no month (never print an empty month); field errors of the issue call start with `charge.`; the money format key is `validation.money`; keep the request key after `BILLING_BUSY` or a lost connection; `web/e2e/reset.sql` must delete `one_time_charge` after `bill`.
> 6. Finish with `plan-check`, `handoff` and your own ▶ START NEXT AGENT block (next: tester).

---
## 2026-12-23 11:58 — developer → tester
**Feature:** F-006 Extra / one-time charges  **Stage result:** DONE
**Plan status set to:** Dev done
**Branch:** `feature/F-006-extra-charges`  **Last commit:** `7932019 F-006: dev — T-10 …` (CI run `51266180312` green), then the documents commit with this result  **Pushed:** yes

### What I did
- T-7 shared (`7a546f4`), T-8 web (`493861e`), T-9 mobile (`f4c9c13`), T-10 end tasks. The backend (T-1 to T-6) did not change.
- New web screens: list (S-42), form with preview and result (S-43), details with "Cancel whole charge" (S-44). One-time bills show their title in bills, My bills, My dues, payments and receipts, on web and phone.
- Tests: shared 530, web 345, mobile 226, browser 103, all passed. Screenshots in `screenshots-dev/` (en, hi, mr; 1280 and 390 px).

### Self-verification
- 58 of 58 ACs with evidence (`03-dev-notes.md` section 8); T-1 to T-10 done.
- Mobile was not seen on a device or emulator (unit tests and export only).

### Instructions for tester
1. Read: `01-requirements.md` → `03-dev-notes.md` (4 to 8) → `02-design.md` (3, 9, 12).
2. Do: test the 58 ACs; look hardest at who sees what, the request key of the form, and cancelling with payments.
3. Reuse: `ChargesApi`, `OneTimeSupport`, `one-time-charges.spec.ts`, `seed-billing.sql`, `logIn`, `setLanguage`, `checkScreen`.
4. Watch out for: own database and ports (`E2E_API_URL`, `E2E_WEB_URL`, `E2E_MAILPIT_URL`, `E2E_DATABASE`, `E2E_DB_CONTAINER`); use `API` and `WEB` in browser tests, never a fixed address; timing tests alone; `reset.sql` deletes `one_time_charge` after `bill`.

### Open questions / blockers
- None blocks. Q5 and Q6 are built on their defaults → for user.
- AC-7.8: the settings screen lists categories, not types, so the new type shows by name only in the log (`03-dev-notes.md` 6.1 item 13) → for tester, manager.
- My first browser run sent a few login-code requests for the invented number 9000000206 to the owner's local backend on 8080 (`03-dev-notes.md` section 7) → for user.
- A tenant can see the number of an earlier one-time bill in a late-fee breakdown, as for monthly bills today → for security-tester.
- Hindi and Marathi texts are drafts → for user.
- Plan check: F-006 in scope ✅, deps ✅, branch ✅, status → Dev done.

## ▶ START NEXT AGENT
| | |
|---|---|
| **Next agent** | `tester` |
| **Feature** | F-006 Extra / one-time charges, folder `docs/features/F-006-extra-charges/` |
| **Branch** | `feature/F-006-extra-charges` (base `housing_society_1`) |
| **Ready to start?** | ✅ Yes: T-1 to T-10 done, `03-dev-notes.md` complete, status Dev done, pushed, CI green |
| **Command** | `/next-step F-006` |
| **Waiting on you** | Nothing blocks. Q1 to Q13 are built on their defaults; look first at Q5 (late fee on unpaid one-time bills) and Q6 (tenants see one-time bills from move-in) |

**Copy-paste prompt:**
> Use the **tester** agent for **F-006 Extra / one-time charges** (`docs/features/F-006-extra-charges/`).
> 1. Read first: `CLAUDE.md` → `01-requirements.md` → `03-dev-notes.md` (sections 4 to 8) → `02-design.md` (sections 3, 9 and 12) → the latest note in `HANDOFF.md` (developer → tester, 2026-12-23 11:58).
> 2. Work on branch `feature/F-006-extra-charges` (`git switch feature/F-006-extra-charges`). Never commit to `housing_society_1`.
> 3. Check before starting: `03-dev-notes.md` shows T-1 to T-10 done and the plan status of F-006 is Dev done. If any is false, stop and report BLOCKED.
> 4. Your task: test all 58 acceptance criteria on backend, web and mobile → deliver `04-test-report.md`, committed and pushed on the feature branch.
> 5. Focus on: who sees what (owner with and without a date, tenant, family member, former owner), the request key of the form after "Billing is busy", a lost connection and an unexpected server error, cancel of one bill and of a whole charge with payments, late fee on the next monthly bill, Hindi and Marathi texts. Reuse: `ChargesApi`, `OneTimeSupport`, `web/e2e/one-time-charges.spec.ts`, `seed-billing.sql`, `logIn`, `checkScreen`. Watch out: use your own database and ports; the owner's local backend may run on 8080; in browser tests use `API` and `WEB`, never a fixed address; run timing tests alone.
> 6. Finish with `plan-check`, `handoff` and your own ▶ START NEXT AGENT block.

---
## 2026-12-23 13:25 — tester → security-tester
**Feature:** F-006 Extra / one-time charges  **Stage result:** DONE WITH ISSUES (2 Minor)
**Plan status set to:** Testing done
**Branch:** `feature/F-006-extra-charges`  **Last commit:** `5b8e18e F-006: test — own phone number ranges …` (tests), then the documents commit with this note  **Pushed:** yes

### What I did
- Tested the 58 ACs on my own database, backend and web server; read the developer's tests against the requirements. Report: `04-test-report.md`, verdict PASS WITH MINOR ISSUES.
- New tests: `OneTimeTesterIT` (10), `NotificationTimingTesterIT.oneTimeChargeWithSixThousandRecipients`, `web/e2e/one-time-charges-tester.spec.ts` (1).
- All suites green at the end: backend unit 674, integration 1,126 (1 old skip) + 10 + 9 timing, shared 530, web 345, mobile 226, browser 104. Two failures on the way are described in section 4 of the report.

### Self-verification
- 56 of 58 ACs pass. Partial: AC-6.4 (BUG-1, category words in the PDF) and AC-1.3 (BUG-2, two-character title with an emoji). Both Minor, in the backlog as B-049 and B-050.
- Not tested: phone or emulator (DC-11), real push (DC-10).

### Instructions for security-tester
1. Read: `01-requirements.md` → `02-design.md` → `03-dev-notes.md` → `04-test-report.md` (sections 2 and 5).
2. Do: the security check of F-006: E1 to E6, bills and PDFs by role and flat, row-level security of the new table (V20), Idempotency-Key and preview token, titles and descriptions as hostile text, logs and audit.
3. Reuse: `ChargesApi`, `OneTimeSupport`, `BillingPermissionMatrixIT`, `OneTimeRlsIT`, `OneTimeResidentIT`, `OneTimeTesterIT`.
4. Watch out for: the owner's servers on 8080 and 3000 and the `hsp-*` containers; timing tests alone; test phone numbers must be unique in the whole suite (starting with 61 to 68, 71 and 72 are used).

### Open questions / blockers
- Is it right that a tenant sees the number of a one-time bill from before his move-in in a late-fee breakdown (O-1)? As for monthly bills today → for security-tester.
- B-049 and B-050 need a phase → for manager.
- Hindi and Marathi texts are drafts (B-024) → for user.
- Plan check: F-006 in scope ✅, deps ✅, branch `feature/F-006-extra-charges` ✅, status → Testing done.

## ▶ START NEXT AGENT
| | |
|---|---|
| **Next agent** | `security-tester` |
| **Feature** | F-006 Extra / one-time charges, folder `docs/features/F-006-extra-charges/` |
| **Branch** | `feature/F-006-extra-charges` (base `housing_society_1`) |
| **Ready to start?** | ✅ Yes: `04-test-report.md` done (PASS WITH MINOR ISSUES), status Testing done, pushed |
| **Command** | `/next-step F-006` |
| **Waiting on you** | Nothing blocks. Q1 to Q13 are built on their defaults; look first at Q5 (late fee on unpaid one-time bills) and Q6 (tenants see one-time bills from move-in) |

**Copy-paste prompt:**
> Use the **security-tester** agent for **F-006 Extra / one-time charges** (`docs/features/F-006-extra-charges/`).
> 1. Read first: `CLAUDE.md` → `01-requirements.md` → `02-design.md` → `03-dev-notes.md` → `04-test-report.md` → the latest note in `HANDOFF.md` (tester → security-tester, 2026-12-23 13:25).
> 2. Work on branch `feature/F-006-extra-charges` (`git switch feature/F-006-extra-charges`). Never commit to `housing_society_1`.
> 3. Check before starting: `04-test-report.md` has no Critical or Major defect and the plan status of F-006 is Testing done. If any is false, stop and report BLOCKED.
> 4. Your task: security test of one-time charges on backend, web and mobile code → deliver `05-security-report.md`, committed and pushed on the feature branch.
> 5. Focus on: who can reach which charge, bill and PDF (roles, other flat, former owner, tenant before move-in, other society), row-level security of the new table, Idempotency-Key and preview token, hostile titles and descriptions in web, PDF and messages, logs and audit, and observation O-1 of the test report. Reuse: `ChargesApi`, `OneTimeSupport`, `BillingPermissionMatrixIT`, `OneTimeRlsIT`. Watch out: use your own database and ports; the owner's servers may run on 8080 and 3000; run timing tests alone.
> 6. Finish with `plan-check`, `handoff` and your own ▶ START NEXT AGENT block.

---
## 2026-12-23 14:03 — security-tester → manager
**Feature:** F-006 Extra / one-time charges  **Stage result:** DONE WITH ISSUES (1 Medium, 3 Low)
**Plan status set to:** Security done
**Branch:** `feature/F-006-extra-charges`  **Last commit:** `e68edcf F-006: security — security tests …` (tests), then the documents commit with this note  **Pushed:** yes

### What I did
- Security test of the F-006 code and the access rules it touches (ADR-011). Report: `05-security-report.md`, verdict PASS WITH RISKS.
- New `OneTimeSecurityTesterIT` (12 tests). 92 integration and 66 unit tests run, 0 failed.
- Broke the code eight ways in a copy; the tests caught every one.

### Self-verification
- Checklist items 1, 3, 4, 5, 8, 10, 11 done for F-006; 2 and 7 N/A; 9 only for the PDFs, the rest at phase end.
- Not tested: phone or emulator, real push, new browser cases.

### Instructions for manager
1. Read: `05-security-report.md` (verdict, 2.1, 2.2), then `04-test-report.md` section 2.
2. Do: confirm or change the rating of SEC-1 (Medium, upper end) and plan B-051 to B-054, B-049 and B-050.
3. Reuse: the fix tried for SEC-1 (report 2.1).
4. Watch out for: SEC-1 is also in three merged endpoints, so fixing only F-006 does not close it. The `_recorded` tests turn red with the fixes; that is intended.

### Open questions / blockers
- None blocks.
- SEC-2: may a tenant see an earlier bill in a late-fee breakdown? F-005 AC-11.1 and AC-15.4 disagree → for user, through the manager.
- My load test used all 12 cores of this computer for about 8 minutes (about 13:44 to 13:52); the owner's local servers may have been slow. Nothing was sent to them → for user.
- Plan check: F-006 in scope ✅, deps ✅, branch `feature/F-006-extra-charges` ✅, status → Security done.

## ▶ START NEXT AGENT
| | |
|---|---|
| **Next agent** | `manager` |
| **Feature** | F-006 Extra / one-time charges, folder `docs/features/F-006-extra-charges/` |
| **Branch** | `feature/F-006-extra-charges` (base `housing_society_1`) |
| **Ready to start?** | ✅ Yes: `05-security-report.md` done (PASS WITH RISKS, no Critical or High), status Security done, pushed |
| **Command** | `/next-step F-006` |
| **Waiting on you** | Nothing blocks. Q1 to Q13 are built on their defaults; look first at Q5 (late fee on unpaid one-time bills) and Q6 (tenants see one-time bills from move-in). Later: B-052, what a tenant may see in a late-fee breakdown |

**Copy-paste prompt:**
> Use the **manager** agent for **F-006 Extra / one-time charges** (`docs/features/F-006-extra-charges/`).
> 1. Read first: `CLAUDE.md` → `01-requirements.md` → `02-design.md` → `03-dev-notes.md` → `04-test-report.md` → `05-security-report.md` → the latest note in `HANDOFF.md` (security-tester → manager, 2026-12-23 14:03).
> 2. Work on branch `feature/F-006-extra-charges` (`git switch feature/F-006-extra-charges`). Never commit to `housing_society_1`.
> 3. Check before starting: `05-security-report.md` has no Critical or High finding and the plan status of F-006 is Security done. If any is false, stop and report BLOCKED.
> 4. Your task: final review and sign-off of F-006 → deliver `06-manager-review.md`, committed and pushed on the feature branch; if signed off, the pull request to `housing_society_1`.
> 5. Focus on: SEC-1 (B-051): confirm or change the rating Medium and its date; then plan B-049, B-050, B-052 to B-054. Watch out: SEC-1 is also in three endpoints that are already merged; use your own database and ports, the owner's servers may run on 8080 and 3000.
> 6. Finish with `plan-check`, `handoff` and your own ▶ START NEXT AGENT block.

---
## 2026-12-23 16:30 — manager → product owner, then business-analyst (F-007)
**Feature:** F-006 Extra / one-time charges  **Stage result:** DONE (signed off)
**Plan status set to:** Done
**Branch:** `feature/F-006-extra-charges`  **Last commit:** `1c5501d F-006: manager — final sign-off …`, then the commit with this note  **Pushed:** yes  **Pull request:** #23, open, not merged

### What I did
- Final review, `06-manager-review.md`: every stage checked against its input. 56 of 58 ACs pass, AC-1.3 and AC-6.4 partial (Minor); nothing blocks.
- Ran the feature's own tests: backend 201, shared 59, web 115, mobile 67, 0 failed. Late fee checked with my own numbers.
- SEC-1 measured again and confirmed Medium. B-051 is needed for the Phase 1 sign-off and before any server that other people can reach.
- Found BUG-3 (Minor): the server accepts a cancel reason of one letter with spaces around it (B-055).
- Dated B-049 to B-055, added DC-11 to B-007, extended the Phase 1 phase-end checks. R-1 to R-7 and the 13 deviations accepted.

### Self-verification
- Sign-off checklist of the design (10.5) done. Plan check: F-006 in scope ✅, deps ✅, branch `feature/F-006-extra-charges` ✅, status → Done.
- Not run by me: browser tests (CI ran them), the full suite (phase end), phone.

### Instructions for business-analyst (F-007)
1. Start only after pull request #23 is merged. Read the F-007 row of the plan and the registry.
2. Write `01-requirements.md` with a default for every open question.
3. Reuse: `ListPage`, `AuditLog`, `RequestKeys`, `SearchText`.
4. Watch out for: file storage for the bill photo; the B-051 rule for new requests.

### Open questions / blockers
- Defaults Q1 to Q13 are applied, not confirmed; Q5 and Q6 first → for user.
- B-052: what a tenant may see in a late-fee breakdown → for user.

## ▶ START NEXT AGENT
| | |
|---|---|
| **Next agent** | **You, the product owner** (review and merge pull request #23), then `business-analyst` for F-007 |
| **Feature** | F-007 Expense management, folder `docs/features/F-007-expense-management/` (the BA creates it) |
| **Branch** | `feature/F-007-expense-management` (base `housing_society_1`) |
| **Ready to start?** | ❌ No: waiting on you to merge pull request #23, so that F-007 starts from a main branch with F-006 and migration V20 |
| **Command** | After the merge: `/feature F-007` (→ business-analyst) |
| **Waiting on you** | 1. Merge https://github.com/surajmane24/housing_society_project/pull/23. 2. Review the F-006 defaults Q1 to Q13, first Q5 (late fee on unpaid one-time bills) and Q6 (tenants see them): does not block the merge. 3. B-052: may a tenant see an earlier bill in a late-fee breakdown? Recommended: only one amount, "Earlier dues of the flat"; needed before the Phase 1 sign-off |

**Copy-paste prompt (after the merge):**
> Use the **business-analyst** agent for **F-007 Expense management** (Phase 1).
> 1. Read first: `CLAUDE.md` → `docs/PROJECT_PLAN.md` (F-007 row, F-012 and F-022 rows, backlog B-051, Phase 1 phase-end checks) → `docs/FEATURE_REGISTRY.md` → `docs/features/F-006-extra-charges/06-manager-review.md` → the latest note in `docs/features/F-006-extra-charges/HANDOFF.md` (manager → product owner, 2026-12-23).
> 2. Run `git fetch origin`, then `git switch -c feature/F-007-expense-management origin/housing_society_1`. Never commit to `housing_society_1`.
> 3. Check before starting: pull request #23 is merged, F-006 is Done and F-007 is Not started in the plan, F-003 is Done, the working tree is clean. If any is false, stop and report BLOCKED.
> 4. Your task: write the requirements of F-007 → deliver `docs/features/F-007-expense-management/01-requirements.md`, committed and pushed on the feature branch.
> 5. Focus on: monthly expenses with category and vendor, bill photo upload, optional approval by a second admin, monthly summary. Reuse: `ListPage`, `AuditLog`, `RequestKeys`, `SearchText`. Watch out: this is the first file upload of a bill photo, so check in the registry what file storage exists; new requests put no `@NotNull` on list elements (B-051); give every open question a default.
> 6. Finish with `plan-check`, `handoff` and your own ▶ START NEXT AGENT block.
