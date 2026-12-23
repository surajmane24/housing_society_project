# F-006 Extra / one-time charges: Manager review
**Author:** manager · **Date:** 2026-12-23 · **Mode:** C (final sign-off), round 1 · **Build:** `d268ec1` (product code `60a1c4e`)

## Verdict: SIGNED OFF, F-006 DONE
- **ACs:** 56 of 58 pass, 2 are partial with a Minor defect each (AC-1.3, AC-6.4), 0 fail.
- **Blocking items (ADR-008):** none. 0 Critical or Major defects, 0 Critical or High security findings.
- **Open:** 1 Medium (SEC-1), 3 Low (SEC-2 to SEC-4) and 3 Minor defects, one of them found in this review (BUG-3). All have a backlog item and a date (section 4).
- **Not done:** phone (DC-11) and real push (DC-10) were not run and do not count as passed.
- **Not confirmed:** Q1 to Q13 are built on defaults that the product owner has not reviewed one by one (section 6).

## 1. Instruction compliance
| Stage | Followed previous handoff? | Input fully covered? | Golden rules | Notes |
|---|---|---|---|---|
| Business analyst | Yes | Yes: every part of the plan row, section 12 | Yes | 8 stories, 58 ACs. Defaults applied as the product owner asked. B-048 left out, with a reason |
| Architect | Yes | Yes: 58 ACs, D-1 to D-7, C-1 to C-5, nine traps | Yes | `V20` tried on a real PostgreSQL; ADR-013 amended |
| Developer | Yes: T-1 to T-10, one commit each | Yes, but two rows marked ✅ were not complete (AC-1.3, AC-6.4) | Yes: registry has 17 new rows | `V20` equals the design file; nothing changed in `com.hsp.flat` or `com.hsp.notification`. **Slip:** the first browser run sent a few login-code requests to the product owner's own backend on 8080 (dev notes 7); the test addresses are corrected |
| Tester | Yes | Yes: 58 rows | Yes | Found the two partial ACs and closed test gaps (6,000 Recipients, audit of one cancelled bill, day of moving in). **Slip:** pushed a test before running it (one red CI run) |
| Security tester | Yes | Yes, for the scope of ADR-011 | Yes | Broke the code eight ways in a copy; every change was caught. Named the length of the cancel reason as read but not tried: I tried it (BUG-3) |

## 2. Traceability
Test classes per AC are in `04-test-report.md` section 1.

| Request point | US | AC | Task | Code / endpoint | Tests | Result |
|---|---|---|---|---|---|---|
| Charge selected or all flats, seen before saving | US-1 | 1.1 to 1.7 | T-2, T-3, T-7, T-8 | `OneTimeChargePlanner`, `OneTimeChargeRules`; `/one-time-charges/defaults`, `/preview`; S-43 | `OneTimeChargePreviewIT`, `OneTimeChargePlannerTest`, `OneTimeChargeRulesTest`, `OneTimeTimingIT` | PASS, **AC-1.3 partial** (BUG-2) |
| Issue through the billing engine | US-2 | 2.1 to 2.8 | T-1 to T-3, T-8 | `OneTimeChargeIssuer`, `ChargeService.issue(IssueOrigin, …)`; `POST /one-time-charges` | `OneTimeChargeIssueIT`, `…IdempotencyIT`, `…ConcurrencyIT`, `OneTimeEngineIT`, `MonthlyUntouchedIT` | PASS |
| Dues, advances, late fee, reminders | US-3 | 3.1 to 3.8 | T-3, T-4, T-7 | `DuesLedger`, `LateFeeReader` (unchanged), `PaymentViews` | `OneTimeDuesIT`, `OneTimeLateFeeIT`, `LedgerRandomIT`, `DuesReminderIT`, `ReceiptPdfIT` | PASS |
| Committee sees what was charged | US-4 | 4.1 to 4.4 | T-4, T-8, T-9 | `GET /one-time-charges`, `/{id}`, `GET /bills?kind=&chargeId=`; S-42, S-44, S-24, S-25 | `OneTimeChargeQueryIT`, `OneTimeBillsQueryIT`, screen tests | PASS |
| Cancel one bill or the whole charge | US-5 | 5.1 to 5.8 | T-5, T-8 | `BillCancelService.cancelAll`, `cancelCharge`; `POST /one-time-charges/{id}/cancel` | `OneTimeCancelIT`, `OneTimeTesterIT`, `BillCancelIT` | PASS (BUG-3 outside the screens) |
| Residents see their charges | US-6 | 6.1 to 6.6 | T-4, T-8, T-9 | `BillingVisibility` (unchanged), `MyBillsService`, `DocumentService` | `OneTimeResidentIT`, `OneTimeBillPdfIT` | PASS, **AC-6.4 partial** (BUG-1) |
| Notification "new charge" | US-7 | 7.1 to 7.8 | T-6, T-7 | `CHARGE_ISSUED`, `BillingNotifications.chargeIssued` | `ChargeIssuedNotificationIT`, `NotificationTimingTesterIT`, `MoneyTextsHostileTest` | PASS (AC-7.8: note in 4.3) |
| Protection; monthly billing unchanged | US-8 | 8.1 to 8.9 | T-1 to T-10 | `V20`, row-level security | `RlsInventoryIT`, `OneTimeRlsIT`, `BillingPermissionMatrixIT`, `MonthlyUntouchedIT`, `OneTimeSecurityTesterIT` | PASS |

## 3. Evidence I checked myself
**Tests (ADR-011: the feature's own tests, not the full suite), in separate copies with their own databases:**

| Tests | Run | Failed |
|---|---|---|
| Backend unit, 5 classes | 53 | 0 |
| Backend integration, 27 classes | 145 | 0 |
| Timing, alone, 2 classes | 3 | 0 |
| Shared, 9 files | 59 | 0 |
| Web, 17 files (billing, dues, payment) | 115 | 0 |
| Mobile, 9 files (billing, payments, inbox item) | 67 | 0 |

- My first backend run failed at start (147 errors): my copies lacked the `infra` folder with the database role script. With complete copies everything passed; no code or test was changed.
- **Speed, 2,000 flats:** preview 4.2 s (limit 30 s), issue 7.1 s (limit 60 s). With 6,000 Recipients: issue 14.1 s, notification requests 4.5 % (limit 20 %), inbox 9.9 s (limit 60 s).
- **CI:** run `51289515802` on `d268ec1`, all three jobs green, browser tests included. I did not run browser tests myself.

**Own probes (not committed):**
- Late fee with my own numbers: ₹2,345.67, 18 %, due 07-Jan, run 01-Feb = 24 days → ₹27.76; February bill ₹527.76. Correct.
- SEC-1 measured again (4.1). Cancel reason of one letter after six spaces: accepted by the server (BUG-3).

**Read:** `V20` (same as the design file), `OneTimeChargeService`, `Issuer`, `Planner`, `Rules`, `ChargeService`, `BillCancelService`, the list filters, notification and PDF changes, `OneTimeChargeFormScreen`; the removed lines of every changed old test: no check was removed or loosened. Three screenshots seen (preview, cancel refused, bill in Marathi at 390 px): no raw key, nothing cut off.

## 4. Open items and decisions
### 4.1 SEC-1 (B-051): Medium confirmed
| Empty flat ids, sent by a tenant | Request | Preview | Issue |
|---|---|---|---|
| 10,000 | 50 KB | 2.7 s | 2.6 s |
| 20,000 | 100 KB | 17.8 s | 17.4 s |

- **Why not High:** it needs a login, reads and changes nothing, and no server exists that residents can reach. CVSS 3.1 is 6.5 (Medium), and F-003/SEC-5 of the same kind was Medium. Sending F-006 back would not close it, because three merged endpoints have it too.
- **Why it cannot wait longer:** one resident could stop the service for everyone. I would rate it High on a server with real residents.
- **Date:** Phase 1 phase-end fix round, all places in one change. **The Phase 1 sign-off needs it, and no server that other people can reach starts before it is merged.** If a first server comes earlier, B-051 goes first.
- **From now on:** no new request puts `@NotNull` on list elements; check after the size limit. This applies from F-007.
- A list of empty objects with `@Valid` (opening balances, 10,000 rows) took 0.3 s, so that form is not affected in the same way; its answer was 1 MB.

### 4.2 Backlog
| ID | Item | Rating | Decision |
|---|---|---|---|
| B-049 | BUG-1: category words in the bill PDF (AC-6.4) | Minor | Phase 1 phase-end fix round. Residents see this document, so before the Phase 1 sign-off |
| B-050 | BUG-2: two-character title with an emoji (AC-1.3) | Minor | Phase 1 phase-end fix round. Nothing is saved when it happens |
| B-051 | SEC-1 | Medium | See 4.1 |
| B-052 | SEC-2: earlier bill in a tenant's late-fee breakdown | Low | Product owner decides what a tenant may see; then Phase 1 phase-end fix round. Recommended: one row "Earlier dues of the flat" with the amount only |
| B-053 | SEC-3: the database does not stop a change of an issued charge or bill | Low | Phase 2, with B-042 (F-013) |
| B-054 | SEC-4: largest page number gives a 500 | Low | Phase 1 phase-end fix round |
| B-055 (new) | BUG-3: the server counts the spaces around a cancel reason, so one letter passes; one bill and whole charge tried; cancel month (F-004) has the same rule, read only | Minor | Phase 1 phase-end fix round. The web form trims first and refuses it, so AC-5.1 and AC-5.3, both "(web)", pass |
| B-048 | F-010/SEC-10 | Low | Stays in the Phase 1 phase-end fix round: F-006 does not change the flat module |
| B-007 | DC-11 (one-time bills on the phone) | — | Added; not passed until run |

### 4.3 Refinements and deviations
**R-1 to R-7: all accepted.**
- **R-1** differs a little from AC-2.4: a repeat during a long issue gets "Billing is busy" and gets the charge on the next try. There is never a second charge, and the form keeps its key.
- **R-2** changes what users see today: bills lists are ordered by bill date. It is in the release note.
- **R-3 to R-7:** no effect on access or money rules.

**Developer deviations 1 to 13 (dev notes 6.1): all accepted.** Deviation 13: the settings screen shows categories, so `CHARGE_ISSUED` appears by name only in the log. This meets AC-7.8, which asks for no change to the F-010 screens.

### 4.4 The two partial ACs
| AC | What is missing | Why it does not block |
|---|---|---|
| 1.3 | A title of two characters, one an emoji, passes the preview; the issue is then refused with a general message | Nothing is saved; rare |
| 6.4 | The PDF says "Fine", "Repairs", "Event"; the screen says "Fine / penalty", "Repairs and works", "Event or festival" | Same meaning; amounts, dates and texts are right |

They stay partial until B-050 and B-049 are done.

## 5. Fix list
None. Nothing is sent back.

## 6. For the product owner: defaults to review
All 13 are **"default applied, product owner to review"**, not approved.

| # | Built as |
|---|---|
| **Q5** | **An unpaid one-time bill, also a fine, gets the society's late fee on the next monthly bill. Look at this one first: it costs residents money** |
| **Q6** | **Tenants see one-time bills dated from their move-in, also repair charges meant for owners** |
| Q1 | Same amount per flat, or a rate per sq.ft; one rule per charge |
| Q2 | A separate bill at once, in the same number series as monthly bills |
| Q3 | Charge date is today; due date 0 to 60 days later |
| Q4 | Four fixed categories: Repairs and works, Event or festival, Fine / penalty, Other |
| Q7 | Message by inbox, push and e-mail; none on cancel |
| Q8 | Never edited: cancel and issue again; a bill paid directly cannot be cancelled until the payment is reversed |
| Q9 | Issue and cancel on the web only; view on web and phone |
| Q10 | Admin and Treasurer issue and cancel, without a second approval |
| Q11 | Works before monthly billing is set up |
| Q12 | Hindi and Marathi texts are drafts (B-024) |
| Q13 | No GST (B-037) |

A change after this sign-off is a change request. Q5 is a small change for new charges; bills already issued keep their rule.

## 7. Plan update
Status set to **Done** · backlog B-049 to B-055 dated, DC-11 in B-007 · Phase 1 phase-end checks extended · one risk added (unreviewed defaults) · next feature: **F-007 Expense management**, after the pull request is merged.

Pull request: https://github.com/surajmane24/housing_society_project/pull/23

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
