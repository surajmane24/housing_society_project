# F-004 Maintenance billing: Manager review
**Author:** manager · **Date:** 2026-12-19 · **Mode:** B (stage verification of all five stages) and C (final sign-off) · **Head reviewed:** `de6f230` (security stage) · **Round:** 1

## Verdict: APPROVED, SIGNED OFF, DONE

All five stages followed their input. 82 of 82 ACs are met with evidence (tester: 81 ✅ and 1 ✅ partial accepted, AC-9.6). 0 Critical or Major defects, 0 Critical, High or Medium security findings. Open items are 3 Minor defects, 2 Low findings, 3 Info notes and 1 Manager note (M-1); none blocks under ADR-008, all are in the backlog with a planned phase (section 4). `housing_society_1` has not moved since the branch was made (merge base = `origin/housing_society_1` = `ed14234`), so no merge and no re-test is needed under CLAUDE.md §3a rule 7. The pull request is prepared; **the product owner merges it** after reading the B-032 note (section 6).

## 1. Instruction compliance
| Stage | Followed previous handoff? | Input fully covered? | Golden rules (reuse, generic, self-verify, registry, handoff) | Notes |
|---|---|---|---|---|
| Business analyst (`01-requirements.md`) | ✅ Phase 0 signed off first; the 8 carry-over items (B-020, B-026, B-027, B-029, B-032 to B-035) became US-1 to US-3 as the plan row asked | ✅ Plan scope (heads, per flat / per sq.ft rates, monthly auto-generation, due date) → US-4 to US-14; 82 ACs, BR-1 to BR-21, E-1 to E-18, DC-8 | ✅ Reuse notes (section 11), 18 questions with defaults (product owner "Defaults OK" 2026-12-18), D-1 to D-8 for the architect | Q14 (opening balances → F-005) and Q5 (GST later) needed Manager plan actions, done in this review |
| Architect (`02-design.md`, ADR-013, amendments of ADR-006/007/012, `ARCHITECTURE.md`) | ✅ D-1 to D-8 answered, D-9 to D-21 added with reasons | ✅ 82 of 82 ACs → task → named test (10.2); 23 endpoints (3.2 to 3.6); V14 and V15 checked on PostgreSQL 16.16 (section 13) | ✅ Reuse plan (section 1), one generic `ChargeService.issue` for every charge (ADR-013), 12 traps, sign-off checklist (10.6) | R-1 to R-4 ruled in 1a |
| Developer (`03-dev-notes.md`, code, 22 tasks) | ✅ Slice 0 first (T-1 to T-3), one commit per task, all pushed; stopped and handed back honestly at the partial stage (HANDOFF 2026-12-18) | ✅ T-1 to T-22 done; 82 AC rows with evidence (4 ⚠️ disclosed, then closed by the tester) | ✅ Reuse list (section 3), 23 F-004 registry rows, 10 deviations disclosed (ruled in 1b). ⚠️ BUG-2 (summary count wrong, stale lines) and M-1 (stale "planned ChargeService" registry row): documentation only | CI green on every code commit after the lint fix |
| Tester (`04-test-report.md`) | ✅ Backend suite twice, `pnpm test` ×3, Playwright 77/77 twice on new databases `hsp_f004_t1`, `hsp_f004_t2` as `hsp_app`, probes of 10.5, plus `web build` and `expo export` the developer had not run | ✅ 82 of 82 ACs checked independently, AC count settled (section 0); `BillingTesterIT` (5 tests) closed the dev's 4 ⚠️ (6.4, 9.5 ×10 rounds ×2 scenarios, 10.2 fixed day, 9.6 rerun) | ✅ No dev test weakened; defects with steps and location | Two-tab browser race not run; the API race (20 rounds) covers it: accepted |
| Security tester (`05-security-report.md`) | ✅ Every focus point of the handoff: RLS of the 9 tables as `hsp_app`, narrow function, 6 roles, cross-flat / cross-society, seal v2, spreadsheet limits, money, logs | ✅ OWASP checklist 11 areas; 19 hostile money values, injection probes, forged binding, 5,905 log lines scanned | ✅ `BillingSecurityTesterIT` (8 tests); existing security ITs re-run | 2 Low, 3 Info with fix proposals |

### 1a. Rulings on the architect's refinements (design 11.2)
| ID | AC | Ruling | Reason |
|---|---|---|---|
| R-1 | AC-13.4 | **Accepted.** A Family-only member gets 403 on `/my-bills` and "You do not have access"; Owners / Tenants get 404 for any bill outside their scope | Family members have no `MY_BILLS` (requirements 2, Q4); 403 for a missing permission matches AC-4.7 and the rest of the API. 403 tells nothing about a bill's existence (security: `MyBillsIT.familyOnlyAndUnlinkedPeople`, SEC-T3). The "not found" promise of AC-13.4 holds for everyone who has the permission |
| R-2 | AC-6.2 | **Accepted.** Message "Bills already exist up to <latest billed month>; choose <first month without bills> or later" | More exact than the AC text when the refused month itself has no bills but a later month has (D-10). Same rule, clearer words; `ChargeRateIT.rateForABilledMonthIsRefused` |
| R-3 | BR-21 | **Accepted.** 40 parts, 6 MiB per part, 8 MiB total | BR-21 said "about" and left the exact numbers to the architect (AC-2.2). Measured worst valid file 5.12 MB per part; 3 MB would have refused valid files. Security confirmed the real bytes are counted (05 section 1f) |
| R-4 | AC-11.3 | **Accepted.** The month to type is `Dec 2026` in every language | The AC itself gives `Dec 2026` as the example; one month format everywhere (F-001 rules). Screenshot `S-24-cancel-month-dialog-*` |

### 1b. Rulings on the developer's deviations (`03-dev-notes.md` section 6; backend items 1 to 5 from commit `347087b`)
| # | Deviation | Ruling | Reason |
|---|---|---|---|
| B1 | Guard-rail list lines for `BillingSocietyStore` / `BillingAutoRunJob` added in T-13, not T-4 | **Accepted** | The "listed classes must exist" rule would fail before the classes exist; end state as designed (`GuardRailRulesTest` green; security 1b) |
| B2 | Live total of the bills list by a second query with the same filters | **Accepted** | Same result, filters reused; correctness in `BillsQueryIT` (`liveTotal` excludes cancelled). Speed at 2,000 bills not measured separately; acceptable for Phase 1 (no finding) |
| B3 | Optional problem properties (e.g. `flatLabel`) omitted when null | **Accepted** | JSON clients treat absent and null alike; shared `describeBillingError` handles both |
| B4 | Generic `validation.max` for bill day / due days in zod | **Accepted** | Same key the backend uses; texts in en/hi/mr |
| B5 | `BillingPlannerTest`, `BillPreviewIT`, `BillRunConcurrencyIT`, `BillRunFailureIT` folded into `BillRunIT` | **Accepted with a backlog item** | Every planned case exists in `BillRunIT` / `BillingTesterIT` (tester section 3: concurrency 2 scenarios × 10 rounds, run 3 times; failure and rerun). The missing **unit** test of the planner and of the other failure codes goes to **B-039** (CLAUDE.md §6 asks for service unit tests; the IT coverage is complete, so Minor) |
| F2 | Generate button only in the preview panel | **Accepted** | Forces a preview before a run (safer); AC-9.1 flow in `billing.spec.ts` |
| F3 | My-bills browser flows inside `billing.spec.ts`, people +91 90000 00701 to 00704, seeding in the spec | **Accepted** | Other specs delete flats that bills reference; serial spec keeps it stable (77/77 ×4) |
| F4 | `BillingTabs` is a second `nav`; specs select the main menu by name | **Accepted** | Correct accessibility pattern (two named navigations) |
| F5 | First-month choice ±12 months; list filter 24 back (mobile 11) | **Accepted** | Equals the backend window; UI only |
| F6 | Mobile without cancel and print | **Accepted** | As Q12 / design 6.3 |

## 2. Traceability (mode C)
Per story; every AC row of the group is ✅ in `03-dev-notes.md` section 8 and in `04-test-report.md` section 1 (82 rows, all ✅).

| Request point (plan row F-004) | US | AC | Task | Code / endpoint | Test case | Result |
|---|---|---|---|---|---|---|
| B-035, B-033, B-034 carry-over | US-1 | 1.1 to 1.5 | T-1 | root `package.json`, `mobile/jest.config.js`, `FEATURE_REGISTRY.md`, `README.md`, `web/README.md` | `pnpm test` ×3 (dev) + ×3 (tester); CI `frontend` | PASS |
| B-020 carry-over | US-2 | 2.1 to 2.5 | T-2 | `SpreadsheetReader.checkZipLimits`, B-004 line | `SpreadsheetLimitsTest`, `SpreadsheetMany*SecTest`, `SecurityImportExportIT.zipBomb…` | PASS |
| B-026, B-027, B-029, B-032 carry-over | US-3 | 3.1 to 3.6 | T-3 | `V14`, `SessionService` seal v2, `DatabaseRoleCheck` | `RlsSecurityTesterIT.sec3/sec4/sec6` (turned round), `knownGap_sec5` unchanged, `SessionSealCoverageIT` | PASS |
| Due date, bill day, auto On/Off | US-4 | 4.1 to 4.7 | T-7, T-10, T-20 | `/api/v1/billing-settings`, S-19 | `BillingSettingsIT`, `BillingSettingsScreen.test`, `BillingPermissionMatrixIT`, `billing.spec.ts` | PASS |
| Charge heads (maintenance, sinking fund, parking, water…) | US-5 | 5.1 to 5.10 | T-8, T-10, T-11 | `/api/v1/charge-heads`, S-20, S-21 | `ChargeHeadIT`, `ChargeRulesTest`, `ChargeHeadsScreen.test` | PASS |
| Rate per flat / per sq.ft, rate from a month | US-6 | 6.1 to 6.4 | T-8, T-11 | `/charge-heads/{id}/rates`, `BillingPlanner` | `ChargeRateIT`, `BillingTesterIT.aScheduledRateIsUsedWhenItsMonthComes` | PASS |
| Selected flats with units (parking), rented-only heads | US-7 | 7.1 to 7.4 | T-6, T-8, T-10 | `/charge-heads/{id}/flats`, `FlatBillingFacts`, `FlatPicker` | `ChargeHeadFlatsIT`, `FlatBillingFactsIT`, `FlatPicker.test`, `billing.spec.ts` (BL-102 non-occupancy line) | PASS |
| Preview of a month | US-8 | 8.1 to 8.4 | T-11, T-15, T-16 | `GET /bill-runs/preview`, S-22 | `BillRunIT.previewSavesNothing`, `BillingTimingIT` (2,000 flats 4.3 to 4.9 s < 30 s) | PASS |
| Generation of bills | US-9 | 9.1 to 9.8 | T-12, T-15, T-16 | `POST /bill-runs`, `ChargeService.issue`, `bill_sequence` | `BillRunIT`, `BillingTesterIT` (10 rounds ×2), `ChargeCalculatorTest`, `BillingTimingIT` (generate 11.9 to 13.0 s < 60 s) | PASS (9.6: other failure codes untested, BUG-3 → B-039) |
| Monthly auto-generation | US-10 | 10.1 to 10.6 | T-13 | `BillingAutoRunJob`, `hsp_rls.societies_with_auto_billing()` | `BillingAutoRunJobIT`, `BillingTesterIT.catchUpOnAFixedDayOfTheMonth` | PASS |
| Cancel and re-run | US-11 | 11.1 to 11.5 | T-14, T-18 | `/bills/{id}/cancel`, `/bills/cancel-month`, `BillCancellationPolicy` | `BillCancelIT`, `BillScreen.test`, `BillsListScreen.test`, `billing.spec.ts` | PASS |
| Committee bills and runs (web, mobile, print) | US-12 | 12.1 to 12.5 | T-17, T-18, T-19 | `/bills`, `/bill-runs`, S-23 to S-25, print CSS | `BillsQueryIT`, web + mobile screen tests, `billing.spec.ts` (A4 print = 1 page) | PASS |
| Residents see their bills (web, mobile) | US-13 | 13.1 to 13.6 | T-9, T-17, T-18, T-19 | `/my-bills`, S-26 | `MyBillsIT`, `MyBillsScreen.test` (web, mobile), `menu.test.ts`, `billing.spec.ts`, `BillingSecurityTesterIT` SEC-T3 | PASS |
| Money data isolated and traceable | US-14 | 14.1 to 14.7 | T-4, T-5, T-13, T-17, T-20 | V15 RLS on 9 tables, `AuditAction` +13, `billing.*` en/hi/mr | `BillingRlsIT`, `RlsInventoryIT`, `BillsQueryIT.moneyIsAString`, `loaded-texts.spec.ts`, `BillingSecurityTesterIT` SEC-T1, T4 to T8 | PASS |

### 2a. Design 10.6 sign-off checklist
| # | Item | Result | Evidence |
|---|---|---|---|
| 1 | 82/82 ACs with evidence | ✅ | Dev notes section 8 (82 rows) and test report section 1 (82 rows: 78 ✅, 3 ✅ was ⚠️, 1 ✅ partial accepted). Dev summary count wrong (BUG-2, docs) |
| 2 | Backend twice, `pnpm test` ×3, Playwright twice as `hsp_app`, CI green on the last commit | ✅ | Tester: 367 + 608 IT and 367 + 613 IT; `pnpm test` ×3; Playwright 77/77 on `hsp_f004_t1`, `hsp_f004_t2`. CI: run 50428039047 on `de6f230` (security head, includes `BillingTesterIT` and `BillingSecurityTesterIT`): frontend, backend, e2e all green; earlier runs 50425954581 (`7eb261c`) and 50415699031 (`b2656e1`) green |
| 3 | `BillRunConcurrencyIT` and `BillingRlsIT` green; `RlsInventoryIT` 9 tables; `knownGap_sec3/4/6` turned round, `sec5` unchanged | ✅ | Concurrency lives in `BillRunIT` + `BillingTesterIT` (deviation B5); `RlsSecurityTesterIT` lines 241, 271, 303 are `sec3_`, `sec4_`, `sec6_`, line 283 still `knownGap_sec5_`; my run in section 3 |
| 4 | `BillingTimingIT` within 30 s / 60 s on CI | ✅ | Preview 4.3 to 4.9 s, generate 11.9 to 13.0 s (dev, tester, CI backend job green with the test inside) |
| 5 | No Critical/Major defect, no Critical/High finding | ✅ | Test report section 2 (3 Minor), security report section 2 (2 Low, 3 Info) |
| 6 | Hindi and Marathi texts; screenshots S-19 to S-26 | ✅ | `translations.test.ts`, `loaded-texts.spec.ts`; 56 screenshots in `screenshots/` (S-19 to S-26 at 1280 and 390, `F004-hi-*`, `F004-mr-*`); I opened `S-25-bill-1280.png` (850.00 sq.ft × ₹2.75 = ₹2,337.50, total ₹3,837.50) and `S-26-my-bills-390.png` (owner of two flats) |
| 7 | Registry updated; ADR-013 accepted; ADR-006, 007, 012 amendments present | ✅ | 23 F-004 rows in `FEATURE_REGISTRY.md` (stale "_(planned)_ ChargeService" row left: M-1 → B-040); ADR-013 "Accepted 2026-12-18"; "Amended 2026-12-18 (F-004 …)" sections in ADR-006 (line 72), ADR-007 (line 120), ADR-012 (line 57) |
| 8 | Product owner told of the forced re-login; DC-8 in B-007; B-004 line; R-1 to R-4 accepted | ✅ | B-032 note in README "Release notes", in this review, the PR body and the start block; DC-8 added to B-007 by me; B-004 F-004 line present (plus SEC-2 added by me); R-1 to R-4 in 1a |

## 3. Evidence I checked myself
- Branch: `feature/F-004-maintenance-billing`, clean, head `de6f230`; `git fetch origin`; merge base with `origin/housing_society_1` = `ed14234` = its head, so nothing to merge (§3a rule 7).
- Tests run (feature's own, ADR-011): backend `mvnw verify` with every `com.hsp.billing` test plus `SessionSealCoverageIT`, `RlsSecurityTesterIT`, `RlsInventoryIT`, `PlatformTablesRlsIT`, `SecurityImportExportIT`, `SpreadsheetLimitsTest`, `SpreadsheetMany*SecTest`: **24 unit + 109 IT, 0 failed, BUILD SUCCESS, 1:55 min**; `BillingTimingIT` 2,000 flats preview 4,551 ms, generate 11,962 ms, 2,000 bills. Front-end billing tests: shared 32/32 (5 files), web 68/68 (13 files incl. `FlatPicker`, `FlatScreen`), mobile 14/14 (3 suites). Full suite and Playwright not re-run by me (ADR-011: phase end; the tester ran both twice)
- CI: run 50428039047 on `de6f230` (security head, includes `BillingTesterIT` and `BillingSecurityTesterIT`): frontend, backend, e2e all green; earlier runs 50425954581 (`7eb261c`) and 50415699031 (`b2656e1`) green
- Files opened: `01-requirements.md` (sections 3, 10), `02-design.md` (0, 9, 10.5, 10.6, 11), `03-dev-notes.md` (current and `347087b`), `04-test-report.md`, `05-security-report.md`, `HANDOFF.md`, `RlsSecurityTesterIT.java` (test names), `FEATURE_REGISTRY.md` (F-004 rows), ADR-006/007/012/013 headers, `README.md` "Release notes", two screenshots.

## 4. Open items
| ID | Type | Decision |
|---|---|---|
| BUG-1 | bug, Minor (random test mobile collision) | Backlog **B-039**, Phase 1, F-005 first developer task |
| BUG-2 | bug, Minor (dev-notes counts, stale lines) | Backlog **B-040**, with B-039 |
| BUG-3 | bug, Minor (AC-9.6 other failure codes untested) | Backlog **B-039** |
| Deviation B5 | minor (no planner unit test) | Backlog **B-039** |
| M-1 | minor, Manager (stale "_(planned)_ ChargeService" registry row) | Backlog **B-040** |
| Tester note | minor (web README first-society step on a new database) | Backlog **B-040** |
| SEC-1 | sec, Low (owner sees bills before his ownership; accepted Q4) | Backlog **B-038**, decided in the F-005 design |
| SEC-2 | sec, Low (preview GET has no rate limit) | Added to **B-004** |
| OBS-1 | sec, Info (`<` `>` allowed in free text) | Carried into the F-005 row: the receipt PDF and any bill e-mail must escape text |
| OBS-2 | sec, Info (job logs during context shutdown) | Backlog **B-039** |
| OBS-3 | sec, Info (no caching) | No action |
| Q5 | scope (GST) | Backlog **B-037**, Phase 2 |
| Q14 | scope (opening balances) | Added to the F-005 key scope |
| DC-8 | device check | Added to **B-007** (after the web app is complete) |
| Two-tab Generate race | test gap | Accepted: API race 2 × 10 rounds, 3 runs, plus `BillRunsScreen.test` for the message |

## 5. Fix list
None (not sent back).

## 6. Plan update
Status set to: **Done** (F-004 row, 2026-12-19). Backlog: B-020, B-026, B-027, B-029, B-032, B-033, B-034, B-035 closed; B-004 and B-007 extended; B-037 to B-040 new. Risk "F-004 carries the whole Phase 1 first-batch carry-over" closed. Status log line added.
**For the product owner before merging:** deploying this branch (V14) logs every user out once (B-032, README "Release notes"). Nothing else is needed.
Next feature recommended: **F-005 Payments & dues** (next in the plan, depends only on F-004; now also holds opening balances, Q14), after this pull request is merged. F-006 also depends only on F-004; F-007 and F-010 have no open dependency. Which of them join F-005 in the second batch is the product owner's choice; the Manager default is F-005 alone first, then F-006 (reuses `ChargeService.issue`).

## ▶ START NEXT AGENT
| | |
|---|---|
| **Next agent** | **You, the product owner** (review and merge the pull request), then `business-analyst` for F-005 Payments & dues |
| **Feature** | F-005 Payments & dues (folder `docs/features/F-005-payments-dues/`, created by the business analyst) |
| **Branch** | `feature/F-005-payments-dues`, created from the latest `origin/housing_society_1` **after** the F-004 merge |
| **Ready to start?** | ❌ Not yet: the business analyst waits until the F-004 pull request (`feature/F-004-maintenance-billing` → `housing_society_1`) is merged. Then ✅ |
| **Command** | 1. You: review and merge the pull request on GitHub (do not let an agent merge it). 2. Then: `/feature F-005` |
| **Waiting on you** | (a) Merge the F-004 pull request. Deploying it logs every user out once (B-032, README "Release notes"); nothing else is needed. (b) Optional: name other features for the second batch of Phase 1 (Manager default: F-005 alone, then F-006) |

**Copy-paste prompt (after the merge):**
> Use the **business-analyst** agent for **F-005 Payments & dues**.
> 1. Read first: `CLAUDE.md` → `docs/PROJECT_PLAN.md` (F-005 row incl. the 2026-12-19 additions, backlog B-038, B-039, B-040) → `docs/features/F-004-maintenance-billing/01-requirements.md` (Q4, Q13, Q14, BR-16) and `06-manager-review.md` section 4 → `docs/decisions/ADR-013-billing-engine.md` → `docs/FEATURE_REGISTRY.md` (billing rows).
> 2. Branch: `git fetch origin` then `git switch -c feature/F-005-payments-dues origin/housing_society_1`. Never commit to `housing_society_1`.
> 3. Check before starting: F-004 is **Done** in `docs/PROJECT_PLAN.md` and `origin/housing_society_1` contains the F-004 merge (`git log origin/housing_society_1 --oneline | grep F-004`). If not, stop and report BLOCKED.
> 4. Your task: write `docs/features/F-005-payments-dues/01-requirements.md` for the F-005 row (payments, partial payments, pending dues, late fee, PDF receipt, resident history, reminders, **opening balances** from F-004 Q14), with B-039 and B-040 as the first developer task, and the B-038 question (owner view from `ownerSince`) for the product owner.
> 5. Focus on: reuse of `ChargeService.issue` and the billing lock for late fees (ADR-013); the `BillCancellationPolicy` hook (`BILL_HAS_PAYMENT`); the receipt PDF must escape free text (F-004/OBS-1); reminders need F-010 (not built): state the dependency.
> 6. Finish with `plan-check`, `handoff` and your own ▶ START NEXT AGENT block.
