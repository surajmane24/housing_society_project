# F-010 Notification service: Manager review
**Author:** manager · **Date:** 2026-12-21 · **Mode:** B (stage verification), slice A (core and inbox, T-A1 to T-A8), round 1 · **Build:** `93dab13` (CI run 50755148753 green)

**Round 2 (slices B to D), 2026-12-21: APPROVED, see the part "Slices B to D review" at the end of this file. F-010 is still NOT Done.**

**Round 3 (slice E, money types), 2026-12-22: APPROVED, see the part "Slice E review" at the end of this file. F-010 is still NOT Done (T-END and the final review remain).**

**Round 4 (final review, mode C), 2026-12-22: SIGNED OFF, F-010 DONE. See the part "Final review (mode C)" at the end of this file.**

## Verdict: slice A APPROVED. F-010 is NOT Done
Slice A is accepted against its 38 ACs and its stage inputs. 0 Critical / Major defects open (BUG-1 Major fixed and closed in tester round 2), 0 Critical / High / Medium security findings (SEC-1 to SEC-3 Low). Nothing blocks (ADR-008). F-010 stays open: slices B, C, D (being built in parallel), slice E, T-END and the final manager review (mode C) remain. The rulings in section 4 change the slice E task list (section 5).

## 1. Instruction compliance
| Stage | Followed previous handoff? | Input fully covered? | Golden rules (reuse, generic, self-verify, registry, handoff) | Notes |
|---|---|---|---|---|
| Developer, slice A (T-A1 to T-A8, `0ab1a09` to `08fca03`, plus `ProductionLikeConfig` fix) | Yes: worked the T-A tasks of design 9.1 in order, one commit per task | Yes: 8 of 8 tasks; 38 slice A ACs in dev notes 8.1 (36 ✅, 2 ⚠️ partial by design: AC-4.6 billing Source access is T-E1, AC-8.6 the 10 s limits are the real senders' of B, C) | Reuse section 3 (registry, `SocietyContext.runAs`, `TextRules`, `ListPage`, `ListScreen` …); generic `ChannelSender` SPI, one `RecipientFinder`, one `TemplateRenderer`; self-verification table with test names; new self-check list 1 to 7 filled; registry section "F-010 notification service (slice A)" 17 rows; handoff written | Self-check 5 (screens in a browser at 390 / 1280 px, hi / mr) honestly marked ⚠️ and handed to the tester, who did it. 16 deviations recorded (section 4d) |
| Tester round 1 (`7c680d4`) | Yes: every focus item of the handoff (double sends, rollback, own inbox incl. former owner now tenant, hostile text, retention, screens 390 / 1280 in hi and mr, one full run + CI) | Yes: 38 of 38 slice A ACs with a row; slices B to E not reported | 9 new tester ITs + 4 Playwright specs; screenshots in `screenshots-qa/`; no test weakened | Found BUG-1 (Major, NUL breaks the caller's transaction) that the developer had marked ✅: good catch |
| Developer rework (`458263d`) | Yes: fixed BUG-1, switched the `@Disabled` test on, added `nulInABatchIsStoredAndEveryWrittenTextIsSafe`, rework log in dev notes 9 | Yes | CI 50749508834 green | Fix is in the codec (stored as U+0001, removed at render with the AC-3.5 warning) |
| Tester round 2 (`7ba1e5f`) | Yes: short re-check as asked | Yes: every place a text goes out checked for the marker | +1 test `storedMarkerOfANulIsNeverSeenInAnyOutput` | Raised the `.claude/worktrees` lint noise; fixed by `7e35ada` |
| Security tester (`93dab13`) | Yes: every focus item of the handoff | Yes: checklist 1 to 11, access matrix six roles + other society + ended link + guesses, V18 as `hsp_app`, four functions, hostile / very long texts, logs, lease, retention, dependencies | 16 new tests in `NotificationSecurityTesterIT`; no existing test changed; recommended rules for R-6 and UNKNOWN_TYPE (sections 4, 5) | Verdict PASS WITH RISKS, 3 Low, 5 observations |

## 2. Traceability (slice A part; the full table of 120 ACs is built at the final review)
| Request point | US | AC | Task | Code / endpoint | Test case (dev / tester / security) | Result |
|---|---|---|---|---|---|---|
| One generic service, outbox after commit | US-1 | 1.1 to 1.5 | T-A2, T-A3, T-A5 | `DefaultNotificationService`, `NotificationStore` (`ON CONFLICT`), `NotificationProcessor`, `RecipientFinder` | `NotificationRequestIT`, `NotificationProcessingIT`, `RecipientFinderIT` / `twoWorkersOnRequestsWithSeveralRecipients`, `rolledBackBatchLeavesNothingAndKeysStayFree`, `sameKeyFromParallelTransactionsIsOneNotification` | PASS |
| Templates in three languages | US-2 | 2.1 to 2.6 | T-A4 | `TemplateCatalogue`, `TemplateRenderer`, `PushText`, `notifications*.properties` | `TemplateCatalogueTest`, `TemplateRendererTest`, `PushTextTest`, `FormatCasesTest`, `I18nTranslationsTest` | PASS |
| Safe text (O-S2) | US-3 | 3.1, 3.2, 3.5, 3.6 | T-A4 | `SafeMessageText`, `TextRules.neutralise`, `RequestCodec.storable` | `SafeMessageTextTest` (52) / `hostileValuesAreSafeInEveryChannelText` (45 inputs), `nulInAValueMustNotBreakTheCallersTransaction`, `storedMarkerOfANulIsNeverSeenInAnyOutput` / `veryLongAndUnusualValuesAreCutSafelyInEveryChannelText` | PASS (BUG-1 fixed, round 2) |
| In-app inbox, own only | US-4 | 4.1 to 4.10 | T-A6, T-A7, T-A8 | N1 to N5 `MyInboxController`, `InboxService`, `InboxItemRepository`; web `NotificationBell`, `InboxScreen`, `InboxItemScreen`; mobile inbox + home count | `InboxIT` (7), web / mobile component tests / Playwright `tester-f010.spec.ts` (en, hi, mr, 390 and 1280 px), `formerOwnerWhoIsNowTenantOfTheSameFlat`, `noQueryParameterOpensAnotherInbox` / `everyRoleGuessingAnotherItemGetsTheSame404AsForAMadeUpId`, `anotherSocietyGetsNothingAndSameAnswer` | PASS; AC-4.6 ⚠️ partial by design (billing Source access T-E1) |
| Delivery, retries, no double send | US-8 | 8.1 to 8.8 | T-A5 | `DeliveryWorker`, `RetryPolicy`, `NotificationStore.claim/finish` (lease) | `DeliveryWorkerIT`, `DeliveryWorkerTwoServersIT` (1,000 requests), `SlowProviderIT` / `expiredLeaseSeenByTwoServersIsInterruptedOnceAndNeverSent`, `oneWorkerRoundServesSeveralSocietiesWithoutMixingThem` | PASS; AC-8.6 ⚠️ partial by design (10 s limits in B, C) |
| Log kept 90 days | US-13 | 13.5 | T-A8 | `NotificationCleanupJob`, `purge_old_notifications()` | `NotificationRetentionIT` / TC-13.5-T / `thePurgeFunctionCannotBeSteeredByTheCaller` | PASS |
| Security and privacy | US-18 | 18.1 to 18.4 | T-A1, T-A2, T-A8 | `RolePermissions`, V18 RLS, four narrow functions | `NotificationPermissionMatrixIT`, `RlsInventoryIT`, `PlatformTablesRlsIT`, `NotificationIsolationIT`, `NotificationLogContentIT` / `NotificationSecurityTesterIT` (16) | PASS |

## 3. Evidence I checked myself
- **CI:** run 50755148753 on `93dab13` (head of the branch): success, 9 min 32 s. Earlier green runs: 50749508834 (`458263d`), 50752330056 (`7e35ada`).
- **Tests run by me (slice A classes only, ADR-011), on `93dab13`: 93 unit tests (6 classes) and 81 integration tests (15 classes, Testcontainers PostgreSQL 16), 0 failures, 0 errors, 0 skipped.** Classes: backend unit: template, safe text, push text, format cases, role permissions; integration: `Notification*IT` incl. the tester's and security tester's classes, `DeliveryWorker*IT`, `SlowProviderIT`, `InboxIT`, `RecipientFinderIT`, `RlsInventoryIT`, `PlatformTablesRlsIT`.
- **Code opened:** `InboxItemRepository` (all four queries filter `recipientMemberId = :member and (flatId is null or flatId in :flats)`: confirms SEC-1, the filter is "any current link"); `RecipientFinder` (lines 80 to 105: `Candidate.relations` is computed and merged per member, so R-6a can store it without a new query); `NotificationProcessor` line 140 (`markFailed(UNKNOWN_TYPE)` at once: confirms SEC-2).
- **Parallel branches (read only, worktrees not touched):** `slice-b` `8d6c2b5` (T-B1), `slice-c` `d4043f2` (T-C1, T-C2, T-C4), `slice-d` `c392adc` (T-D2, T-D1). `git diff 93dab13 <branch> -- backend/src/main/resources/db/migration` is empty for all three: no parallel slice adds a migration. `slice-c` and `slice-d` are pushed to `origin`.
- **Tooling commits:** `1184fbf` (developer.md: test-first for risky rules, per-task test runs, full suites once per slice + CI, self-check list 1 to 7; `.husky/pre-commit`; `husky` 9.1.7 and `lint-staged` 17.7.1 as dev dependencies) and `7e35ada` (`.claude/worktrees` in `.gitignore` and the eslint ignore). `pnpm audit` clean per the security report section 6.

## 4. Rulings and open items
### 4a. SEC-1 / R-6: rule R-6a ACCEPTED, built in slice E (new task T-E0, before T-E1)
1. A category can be **relation-bound** (a flag on `NotificationCategory`, generic, not a billing special case). `BILLS_PAYMENTS` is relation-bound; `COMMITTEE_ALERTS`, `ACCOUNT` and later notice-type categories are not.
2. `notification` and `inbox_item` get a column `audience_relations` (the link relations `OWNER`, `TENANT`, `FAMILY` the person was selected by, taken from `Candidate.relations` in `RecipientFinder`; empty = "any link", used for rules that name persons and for rows written before V19).
3. Inbox filter (N1 to N5, count and read-all): an item of a relation-bound category with a flat is visible only while the person has a **current link to that flat with one of the stored relations**. Other items with a flat keep BR-17 (any current link). Items without a flat keep "own item". Nothing is deleted; the item comes back if the same link returns.
4. **Migration: `V19__notification_audience_relations.sql`**, written by the slice E developer in T-E0. V19 is reserved for it: slices B, C and D add no migration (checked, section 3). If a later merge needs a migration it takes the next free number after V19 and tells the Manager.
5. The security tester's test `r6_formerOwnerNowTenantStillSeesTheItemsOfHisOwnerTime` and the tester's `formerOwnerWhoIsNowTenantOfTheSameFlat` are **turned round on purpose** in T-E0 (money items hidden for the former owner now tenant; notices still visible), with a line in the dev notes. This is not "weakening a test".
6. Until T-E0 is done, slice E sends no money type (T-E2 hooks come after T-E0). Severity: Low now; a Medium gate for the slice E security review if missing.
Reason: it applies the F-005 SEC-1 principle (what a person sees follows his current role) to the inbox, and the alternative (hide all flat items on any change of relation) hides notices a family member still needs.

### 4b. SEC-2 / UNKNOWN_TYPE: recommended rule ACCEPTED, built in slice E (T-E0), interim deployment rule from today
1. A request whose type, Recipient rule kind or Value kind the server does not know stays **PENDING**; the server sets `not_before` to `now + 5 min`, then 15 min, 1 h, 4 h (step derived from `created_at`, no new column); one log line per round with id and type only. After **24 h** from `created_at` it becomes FAILED `UNKNOWN_TYPE`. FAILED rows keep their Values (see 4e) so an operator can set them back to PENDING (runbook line in the README at T-END, no endpoint).
2. The `not_before` step is mandatory (otherwise `societies_with_notification_work()` returns the society every round).
3. The test `aRequestOfANewerVersionFailsForGoodAndDoesNotPoisonTheRound` is **turned round on purpose** in T-E0 (1 h old → PENDING with a later `not_before`; 25 h old → FAILED); plus a test that the worker does not spin.
4. **Interim deployment rule (added to the Phase 1 phase-end checks and to the F-010 final sign-off checklist):** until T-E0 is merged, no build that requests a new Notification type goes to an environment unless every server of that environment runs the new version first (one server: no gap). The final F-010 review checks that T-E0 is in and the rule is in the README.
Built in slice E because the first asynchronous production types (`BILL_ISSUED`, `PAYMENT_RECORDED`, `PAYMENT_REVERSED`, `BILL_RUN_FAILED`, `DUES_DUE_SOON`, `DUES_OVERDUE`) arrive there; slice B and D types go through `requestNow` (synchronous, same server).

### 4c. SEC-3: joins B-042 (Phase 2, with F-013)
B-042 is widened: the same `BEFORE UPDATE` guard for `notification` (all text and recipient columns), `inbox_item` (everything except `read_at`, `version`, audit columns) and `delivery` (`title`, `body`, `recipient_member_id`, `channel`, `notification_id` never change). Test: an `UPDATE inbox_item SET body = ...` as `hsp_app` fails.

### 4d. Developer deviations 1 to 16 and refinements R-1 to R-12
| Item | Decision |
|---|---|
| Dev 6.1 enums in T-A1 | Accepted |
| Dev 6.2 type-level Template key fallback | Accepted. The architect's recipe (design 2.3) and the registry row get one line on the lookup order at T-END |
| Dev 6.3 test Templates by setting, test types `@Profile("test")` | Accepted |
| Dev 6.4 `ChannelSender` SPI shape (throw = permanent, 30 s without answer = INTERRUPTED, never retried) | Accepted. Condition for slices B and C: a real sender returns TEMPORARY only when the provider proves nothing was delivered (the tester's note 5.1b) |
| Dev 6.5 one worker thread with wake semaphore | Accepted |
| Dev 6.6 `NotificationDispatcher` and secret Values moved to T-B2 | Accepted. The slice B merge must contain T-B2 with them; checked at the merge (section 7) |
| Dev 6.7 `DeliveryWorker` uses `runAs`, ADR-007 line | Accepted (outside a transaction, restored in `finally`, read by security 1d) |
| Dev 6.8 quiet hours to T-C4 | Accepted (in slice C as planned; `slice-c` has T-C4) |
| Dev 6.9 test class names | Accepted |
| Dev 6.10 DTO name `InboxItemListItem` with `@Schema(name = "InboxItem")` | Accepted (contract name unchanged) |
| Dev 6.11 bell in the header instead of a menu link | Accepted (menu entry still exists; tester screenshots `S-34-*`) |
| Dev 6.12 V18 functions added to `PlatformTablesRlsIT` | Accepted (extension, nothing loosened) |
| Dev 6.13 `readAt` cut to microseconds | Accepted |
| Dev 6.14 `ReminderWordingParityTest` in T-E3 | Accepted (as designed) |
| Dev 6.15 hi / mr drafts, `approved-languages` default `en` | Accepted (= R-5, Q11). Product owner 2026-12-21: hi and mr texts approved (Q11) |
| Dev 6.16 production-profile test contexts without worker; UNKNOWN_TYPE fails at once | Test change accepted. The production behaviour is replaced by ruling 4b |
| R-1 interrupted send never retried | Accepted (security 3b, tester TC-8.4-T) |
| R-2 confirmation code retries in memory | Accepted (checked in slice B) |
| R-3 overdue wins on the same day | Accepted (slice E) |
| R-4 iOS through APNs (T-C3, or cut to a backlog item with DC-10) | Accepted. If T-C3 is cut, the slice C developer says so and the Manager opens the backlog item; the stack note goes in ADR-016 |
| R-5 hi / mr drafts until approved | Accepted. Product owner 2026-12-21: hi and mr texts approved (Q11); `approved-languages` default now `en,hi,mr` |
| R-6 BR-17 "any current link" | **Changed by R-6a** (4a) for relation-bound categories; unchanged for the others |
| R-7 daily e-mail limit per installation | Accepted |
| R-8 `BILL_RUN_FAILED` only for automatic runs | Accepted |
| R-9 Delivery texts kept 90 days for the log | Accepted (log readers have `DUES_VIEW`; Treasurer limited by category) |
| R-10 `requestNow` for reminder and test message | Accepted |
| R-11 S-40 preview with the committee's figures, English | Accepted (never shown to residents) |
| R-12 device registration per society, release elsewhere | Accepted, with OBS-1: the hash passed to `release_push_token` is computed on the server from the presented token, never taken from a request (slice C) |

### 4e. Observations
| ID | Decision |
|---|---|
| OBS-1 (function hash input) | Slice C condition (R-12 row). Checked by the slice C security tester |
| OBS-2 (`placeholder_values` kept 90 days) | **Slice E, T-E0:** when a request becomes DONE, its `placeholder_values` are cleared (empty object; the developer checks the column constraint and that no reader needs them after DONE). FAILED and PENDING keep them (needed for the 4b runbook). Test: a DONE money request has no figure left in `notification_request` |
| OBS-3 (U+0001 marker) | Rule for every later feature: nothing reads `placeholder_values` to show it; a new reader goes through `SafeMessageText`. The developer adds this line to the `NotificationService` registry row at T-END |
| OBS-4 (no per-user rate on inbox reads) | Already covered by B-004 |
| OBS-5 (push token stored readable) | **Slice C:** prove trap 9 / C-8 by test (token not in answers, `toString`, logs, attempts, audit). Encryption at rest of `device_registration.push_token`: new backlog item **B-044** (Low, Phase 3, or before the first production deployment if earlier) |

### 4f. Process deviation: slices B, C, D built in parallel on sub-branches (CLAUDE.md section 3a)
At the product owner's request ("in parallel start working on Slice B, C and D", 2026-12-21) three developers work in git worktrees under `.claude/worktrees/` on temporary sub-branches `feature/F-010-notification-service-slice-b`, `-slice-c`, `-slice-d`. Section 3a says one branch per feature. **Ruling: accepted as a one-time exception for F-010, not a precedent.** Conditions:
1. Each sub-branch starts from the slice A head and commits per task with `F-010: dev — T-X..` messages; no force-push, no `--no-verify`, no commit to `housing_society_1`.
2. Sub-branch developers do not edit `PROJECT_PLAN.md`, `HANDOFF.md` or `03-dev-notes.md`; each writes `03-dev-notes-slice-X.md`. No slice adds a migration (V19 is reserved for slice E, 4a).
3. The main session merges them into `feature/F-010-notification-service` with merge commits (no rebase of pushed history), one at a time, resolving the known hot spots (`RolePermissions`, `ErrorCode`, `messages*.properties`, locale JSON, `openapi.json` + `schema.d.ts` through `pnpm api:sync`, `FEATURE_REGISTRY.md`, `GuardRails` lists, `RlsInventoryIT`); folds the three slice notes into `03-dev-notes.md` (sections 1, 2, 5, 6, 8); then **one full run** (`mvn -q verify`, `pnpm test`, `pnpm lint`, `pnpm typecheck`, `pnpm format:check`) and a green CI on the merged head before the tester starts. Any test that a merge changes is named in the dev notes.
4. Every slice A test stays as it is (including the two recorded-behaviour tests, which only T-E0 turns round).
5. The sub-branches are not deleted by agents (section 3a rule 4); after the F-010 pull request is merged the product owner may delete them.
6. If parallel slices are wanted again, the architect writes an amendment to ADR-011 first.

### 4g. Product owner tooling changes of 2026-12-21 (recorded)
- `1184fbf`: `developer.md` gets test-first for risky rules, per-task targeted test runs with one full run per slice plus CI (matches ADR-011 and the "lighter testing" rule), and a 7-point self-check list; `husky` + `lint-staged` pre-commit hook runs Prettier on staged files (dev dependencies only, not shipped; `pnpm audit` clean).
- `7e35ada`: `.claude/worktrees` ignored by git and eslint.
- Model choice: Opus for the developer in slices A, C and E (Sonnet default otherwise).
Process changes, no stack change: no ADR needed. Effect seen in slice A: the self-check list made the developer flag the untested screens himself; BUG-1 still escaped to the tester.

## 5. Slice E task list additions (design 9.1, binding for the slice E developer)
| Task | Description | Satisfies | Est. (days) |
|---|---|---|---|
| **T-E0** (first in slice E, before T-E1) | `V19__notification_audience_relations.sql` (`audience_relations` on `notification` and `inbox_item`, `RlsInventoryIT` / `HealthAndFlywayIT` version list); relation-bound flag on `NotificationCategory` (`BILLS_PAYMENTS` on); `RecipientFinder` keeps `Candidate.relations`; inbox filter R-6a on N1 to N5 + count + read-all; UNKNOWN_TYPE rule 4b (PENDING with 5 min / 15 min / 1 h / 4 h `not_before`, FAILED after 24 h, no spin); clear `placeholder_values` of DONE requests (OBS-2); turn round `r6_formerOwnerNowTenantStillSeesTheItemsOfHisOwnerTime`, `formerOwnerWhoIsNowTenantOfTheSameFlat`, `aRequestOfANewerVersionFailsForGoodAndDoesNotPoisonTheRound` on purpose; README runbook line | SEC-1, SEC-2, OBS-2 (Manager rulings 4a, 4b, 4e) | 1.5 |
Slice E becomes 7.0 days (was 5.5); F-010 total 28.75 (28.0 without T-C3). Slice E is built with Opus (product owner).

## 6. Plan update
- Status set to: **Manager slice A approved** (F-010 row). F-010 not Done.
- Backlog: B-042 widened (SEC-3); new **B-044** (OBS-5, push token at rest).
- Phase 1 phase-end checks: interim deployment rule for new Notification types (4b.4).
- Manager re-run of the slice A classes: 93 unit + 81 integration tests green (section 3).
- Path to Done: (1) main session merges slices B, C, D into `feature/F-010-notification-service` (section 4f.3), full run + CI → (2) tester slices B to D → (3) security tester slices B to D → (4) Manager review slices B to D → (5) developer slice E (Opus) starting with T-E0 → (6) tester and security tester slice E → (7) developer T-END → (8) Manager final review (mode C) and pull request.

## ▶ START NEXT AGENT
| | |
|---|---|
| **Next agent** | main session (merge of slices B, C, D), then `tester` (slices B to D) |
| **Feature** | F-010 Notification service, folder `docs/features/F-010-notification-service/` |
| **Branch** | `feature/F-010-notification-service` (sub-branches `-slice-b`, `-slice-c`, `-slice-d` merge into it) |
| **Ready to start?** | ❌ Not yet for the tester: slices B, C and D are still being built (slice B has T-B1 only, slice C has no T-C3/T-C5 yet, slice D has no T-D3/T-D4 yet). The merge starts when all three developers report done |
| **Command** | merge as in 4f.3, then `/next-step F-010` |
| **Waiting on you** | Nothing now. Optional: say whether T-C3 (APNs) is built or cut (R-4) if the slice C developer asks |

**Copy-paste prompt (for the tester, once the merge, full run and CI are green):**
> Use the **tester** agent for **F-010 Notification service** (`docs/features/F-010-notification-service/`), slices B, C and D (e-mail, push, settings / test message / log; T-B1 to T-B4, T-C1 to T-C5, T-D1 to T-D4).
> 1. Read first: `CLAUDE.md` → `06-manager-review.md` (sections 4d, 4e, 4f) → `03-dev-notes.md` (merged slices B to D) → `02-design.md` 9.1, 10 and the section 14 rows with T-B, T-C, T-D tasks → `01-requirements.md` US-5 to US-7, US-9 to US-13 → the latest note in `HANDOFF.md`.
> 2. Work on branch `feature/F-010-notification-service`. Never commit to `housing_society_1`, never force-push, never `--no-verify`.
> 3. Check before starting: the three slices are merged, the merged dev notes exist, the full run and the CI run of the merged head are green, the working tree is clean. If not, stop and report BLOCKED.
> 4. Task: test slices B to D against their ACs; deliver `04-test-report.md` (round 3: slices B to D) with new tester tests where coverage is thin, committed and pushed.
> 5. Focus on: a real sender returns TEMPORARY only when nothing was delivered (4d, dev 6.4); secret Values (confirmation code) never stored; push token never in answers, logs, attempts, `toString` (OBS-5); quiet hours with the clock; preferences per role (AC-9.6); test message per-Channel result; log filtered by category for the Treasurer, addresses masked; every slice A test still green and unchanged. Screens at 390 / 1280 px in en, hi, mr. Slice E is not built: do not report its ACs.
> 6. Finish with plan-check, handoff and your own ▶ START NEXT AGENT block.


---
# Slices B to D review (e-mail, push, settings / test message / log)
**Author:** manager · **Date:** 2026-12-21 · **Mode:** B (stage verification), slices B, C, D (T-B1 to T-B4, T-C1 to T-C5 incl. T-C3 APNs, T-D1 to T-D4), round 2 · **Build:** `06c1d40` (CI run 50800816069 green, backend + frontend + e2e)

## B1. Verdict: slices B to D APPROVED. F-010 is NOT Done
55 ACs of slices B to D (tester round 3 table 10.1, re-checked in round 4): 55 met after the rework (BUG-3 closed AC-6.1 to 6.3 in hi/mr; BUG-2 closed AC-8.2 / 8.6 for real senders; BUG-4 closed AC-13.1 at 390 px). AC-7.3 (tap opens the item on a real phone) is ⚠️ by component test only until DC-10 (B-007), as planned. 0 Critical / Major defects open (BUG-2, BUG-3 Major and BUG-4, BUG-5 Minor closed in round 4). Security PASS WITH RISKS: 0 Critical, 0 High, 0 Medium, 3 Low (SEC-4 to SEC-6). Nothing blocks (ADR-008). F-010 stays open: slice E (with the items of section B5), its tester and security rounds, T-END and the final review (mode C) remain.

## B2. Instruction compliance
| Stage | Followed previous handoff? | Input fully covered? | Golden rules | Notes |
|---|---|---|---|---|
| Developers B, C, D (sub-branches, Opus for C) | Yes: tasks of design 9.1 in order, commit per task, own notes files `03-dev-notes-slice-b/-c/-d.md`, no edit of plan / HANDOFF / dev notes, no migration | Yes: B 4/4 tasks, C 5/5 (T-C3 APNs built, so R-4 cut not needed, no backlog item), D 4/4. AC tables per slice (dev notes 10.B §4, 10.C §8, 10.D §4) | Reuse sections present; generic `ChannelSender` SPI extended by two default methods instead of a second path; self-check lists 1 to 7 filled; registry rows (C and D added by the main session at the merge) | Each slice marked the browser check ⚠️ (servers forbidden during the parallel build) and handed it to the tester: honest. Slice C flagged the slice A `DeliveryWorker` suspicion itself (became BUG-2) |
| Main session (merge, 4f.3) | Yes, see B3 | Yes | Notes folded, registry, `api:sync` | Three merge fixes named in the HANDOFF note (B6) |
| Tester round 3 (`66eabb4` + tests) | Yes: every focus item (TEMPORARY only when nothing delivered, secret Values, OBS-5 token search over every table, quiet hours, per-role settings, per-Channel test result, Treasurer log scope, 390 / 1280 in en / hi / mr, slice A tests unchanged) | Yes: 55 of 55 ACs with a row; slice E not reported | 4 ITs, 4 Playwright specs, encoding guard test, 30 screenshots; no dev test changed | Confirmed the slice C suspicion with a repro (BUG-2) and found the double encoding the parity test missed (BUG-3): good catches |
| Developer rework round 3 (`2323e3b` .. `94d3319`) | Yes: BUG-2 to BUG-5, switched on both tester tests, rework log 9 and 9.1 | Yes | Self-check 1 to 7; two test adaptations explained | Two own choices flagged as "unsure" (start limit, soft-deleted attempt): ruled in B4 (a) |
| Tester round 4 (`66a6dd2`) | Yes: short re-check as asked, plus two own hostile cases | Yes | `DeliveryWorkerRound4TesterIT` (2) | Checked the two adapted tests are not weakenings (11.3) |
| Security tester (`402fd10`, `06c1d40`) | Yes: every focus item of the handoff | Yes: checklist 1 to 11, secrets table, 7 detailed areas, dependencies | 15 own tests (14 active, 1 `@Disabled` repro); no existing test changed | `06c1d40` rewords a sentence that quoted a made-up token and lists the pushed commit in `.gitleaksignore`: correct handling (no history rewrite) |

## B3. Section 4f conditions of the parallel work: all met
| # | Condition | Evidence I checked | Result |
|---|---|---|---|
| 1 | Sub-branches from the slice A head, commit per task, no force-push, no `--no-verify`, no commit to `housing_society_1` | Slice B notes: branched at `458263d`; per-task commits listed in 10.B §1, 10.C §1, 10.D §1; `origin/housing_society_1` untouched by F-010 | ✅ |
| 2 | Sub-branch developers did not edit plan / HANDOFF / dev notes; own notes files; no migration | `git log --all` shows `03-dev-notes-slice-b/-c/-d.md` only on the sub-branches (`edc6bd6`, `ae0b98e`, `5d0e30e`), removed by the fold in `d64ba7b`; `git diff --stat 93dab13 HEAD -- backend/src/main/resources/db/migration` is **empty**: V19 is still free for T-E0 | ✅ |
| 3a | Merged one at a time with merge commits, no rebase | `ca10364` (parents `c6c8bf6`, `edc6bd6`), `8ee3d97` (`ca10364`, `f9132d0`), `d64ba7b` (`480ee18`, `5d0e30e`): three two-parent commits in sequence | ✅ |
| 3b | `pnpm api:sync` after the merges | HANDOFF main-session note: `openapi.json` / `schema.d.ts` regenerated after each merge; CI frontend job (contract check) green | ✅ |
| 3c | Notes folded | `03-dev-notes.md` section 10 (10.B, 10.C, 10.D), headings moved down, slice files gone from the feature branch | ✅ |
| 3d | One full run and green CI before the tester | Full `mvn verify` on `d64ba7b` 579 unit + 955 IT green; CI 50774328318 green on `91b85cf` before tester round 3 started | ✅ |
| 3e | Any test changed by a merge named | `EmailConfirmSection.test.tsx` (scoped with `within(...)`, texts unchanged, `91b85cf`), `TestDatabase` (`max_connections=300`, `480ee18`) named in the HANDOFF note | ✅ |
| 4 | Every slice A test unchanged | `git diff --name-status 93dab13 HEAD -- backend/src/test`: modified are only `GuardRails` (3 approved-list entries for `EmailStore`, `DeviceStore`, `NotificationDispatcher.runAs`, `releaseTokenElsewhere`; no rule loosened), `NotificationPermissionMatrixIT` (+ N12 row), `RecordingSender`, `NotificationTestSupport`, `NotificationTestTypes`, `notifications-test.properties` (test doubles extended: `hangOnce`, gate on a property), `TestDatabase`. No slice A assertion removed. The two recorded-behaviour tests stay for T-E0 | ✅ |
| 5 | Sub-branches not deleted | `origin/feature/F-010-notification-service-slice-b/-c/-d` still present | ✅ |
| 6 | Repeat needs an ADR-011 amendment | No repeat requested | ✅ (still binding) |
One gap in the process, not in the result: the slice D CI run on its sub-branch (50769837919) stopped at gitleaks (10.D §6), because CI fetches all branches and saw slice C's test fixtures before slice C's `.gitleaksignore` entries (`f9132d0`) existed; slice D's backend tests therefore ran only locally and in the merged-head CI. Lesson for any later parallel work: one shared `.gitleaksignore` commit on the parent branch before the sub-branches push.

## B4. Rulings
### (a) BUG-2 fix in approved slice A code: ACCEPTED, with one condition (M-1, slice E T-E0b)
The change keeps the R-1 rule (a call that started is never re-sent): one state per call (`SendTask` waiting / started / withdrawn with `compareAndSet`), the wait counts from the call's own start, and only calls that never started go back via `NotificationStore.requeueNotStarted` (I read the SQL: `claimed_until = :lease and status in ('QUEUED','HELD') and attempt_count > 0`, attempt update only after the Delivery matched). Proven by `DeliveryWorkerWaitTesterIT`, `DeliveryWorkerWaitIT`, `DeliveryWorkerRequeueIT`, `DeliveryWorkerRound4TesterIT` (two workers, server stop with lease expiry: every call exactly once) and the security tester's RLS / lease test. Sub-decisions:
1. **Start limit = lease − 2 × send-wait (60 s with defaults): accepted.** A started call has its full wait and the result is written before the lease runs out.
2. **Soft-deleted unused attempt row: accepted.** Hidden by `@SQLRestriction`, ignored by `interruptExpired`, purged with its request by the 90-day retention; the app role keeps no DELETE.
3. **`attempt_count − 1`: accepted** (waiting for a thread does not use up the retry ladder).
4. **Condition M-1 (my finding, Low, slice E T-E0b):** `DeliveryWorker.startBy` uses `Math.max(0, lease − 2 × sendWait)`. With a setting where `lease ≤ 2 × send-wait` (for example `lease=1m`, `send-wait=30s`) every call is withdrawn before it starts: nothing is ever sent, every round re-queues, and (with SEC-5 still open) each round burns e-mail slots. `NotificationProperties` has no check. Fix: refuse to start (all profiles) when `lease ≤ 2 × send-wait` or `send-wait ≤ 0`, with a message naming the two settings; unit test. 0.1 day.
5. SEC-5 is a side effect of this fix and is ruled in (c).

### (b) SEC-4 (SMTP STARTTLS optional, server name not checked): slice E T-E0b
Two lines in `application-prod.yml` and `application-staging.yml`: `"[mail.smtp.starttls.required]": ${MAIL_SMTP_STARTTLS_REQUIRED:true}` and `"[mail.smtp.ssl.checkserveridentity]": true`, the README mail table updated, and a test that the strict profiles carry both (`NotificationChannelsStartIT` or a profile test). Built in T-E0b (0.1 day), not left for T-END, so the slice E security round checks it. **Gate:** no real mail host in any environment before this is merged (added to the Phase 1 phase-end checks).

### (c) SEC-5 (a Delivery put back unsent takes a second daily e-mail slot): slice E T-E0b
Fix as recommended: take the slot only when the call has started (inside `send`), or give it back in `requeueNotStarted` for today's `email_daily_count` row; the developer picks one and says why. Enable `DeliveryRequeueSecurityTesterIT.aDeliveryPutBackUnsentDoesNotCountTwiceAgainstTheDailyLimit` (its `@Disabled` reason says "SEC-2", it is SEC-5: remove the annotation, do not copy the label). Also check the dispatcher path (`NotificationDispatcher` line 160 calls `skipBeforeSend` too). Slice E bulk reminders (T-E4, up to 500 flats) and the reminder job (T-E5) make the slow-provider case likelier, so it goes in before T-E4. 0.25 day. **Gate:** before e-mail is switched on with a real mail host (Phase 1 phase-end checks).

### (d) SEC-6 (confirmation mail aimed at any address; shared daily cap): backlog B-045, with B-004
A per-target-address limit (3 an hour per `address_hash`, installation-wide) and a separate smaller daily cap for `ACCOUNT` mails. Planned with B-004 (Phase 1, before the first deployment to any server, at the latest with F-025). Not in slice E: no slice E story touches confirmation, and B-004 is the project's rate-limit work package. If a real mail host comes before B-004, B-045 goes first.

### (e) Observations
| Item | Ruling |
|---|---|
| OBS-1 (code guessing odds) | Accepted by design (D-17); B-045 also cuts it |
| OBS-2 (catcher host list) | **T-END** (0.15 day): `NotificationChannelGuard` also refuses any host that resolves to a loopback, any-local or link-local address (`InetAddress`), plus `mailhog` and `host.docker.internal` by name; message must not repeat the host; unit test with `localhost.`, `127.0.0.2`, `0.0.0.0`. Defence in depth, before the first real mail host |
| OBS-3 (token take-over needs the token) | Accepted; covered by B-044 (encryption at rest) |
| OBS-4 (unbounded dispatcher queue; test message in the request thread) | Backlog **B-046** (Low), with B-004: bounded dispatcher queue with a "busy, try later" answer, test message on the dispatcher. Per-person limits keep it bounded today |
| OBS-5 (lock-screen text) | Designed (AC-7.8). **Product owner question F-010 Q-M1** (does not block slice E): should money push bodies (bill issued, payment recorded, dues reminders) carry no amount, so nothing shows on a locked phone? Default if not answered before T-E2: **keep as designed** (amounts shown; the phone's own "hide content" setting is the person's) **Answered:** Product owner 2026-12-21: Option A, keep as designed. |
| Tester 11.6.1: log type text not visibly a link | **T-END** (0.05 day): link styling of the type cell in `NotificationLogScreen` (same link class as other lists); screenshot at 1280 / 390 |
| Tester 10.6.2: a busy second phone is not retried when another phone accepted | Accepted (never twice wins); for the product owner's information in the final review |
| Tester 11.6.2 / 11.6.3: soft-deleted attempt rows, slow provider waits a round | Accepted (ruling (a)) |
| hi / mr e-mail confirmation texts are drafts | Stays with Q11 / R-5. Product owner 2026-12-21: hi and mr texts approved (Q11) |

### (f) Deviations of slices B, C, D and the merge fixes
| Item | Ruling |
|---|---|
| B: two default methods on `ChannelSender`, one hook in `DeliveryWorker` | Accepted (generic, no effect on other senders) |
| B: mid-send timeout = permanent TIMEOUT | Accepted (R-1; matches the 4d condition "TEMPORARY only when nothing was delivered") |
| B: N8 answers 202 when e-mail is not set up (Delivery SKIPPED NOT_SET_UP) | Accepted; the log shows it |
| B: `email-codes-per-hour` by `@Value` | Accepted; T-END may move it into `NotificationLimits` if cheap (no estimate) |
| C 1: one attempt row per Delivery, phones combined | Accepted |
| C 2: JDK `HttpClient` for FCM and APNs | Accepted (HTTP/2 for APNs; one timeout rule in `PushHttp`) |
| C 3, 4: read timeout permanent; connect 5 s, read 10 s | Accepted (R-1) |
| C 5, 6, 7: session ids in `SessionsEnded`; setter injection; test profile quiet hours off with `@PushTest` | Accepted (strict profiles refuse quiet hours off, proven) |
| C 8: `PushChannelGuard` separate from `NotificationChannelGuard` | Accepted; merging them is optional at T-END, no estimate |
| C 9: push label offered to slice B's start-up line | Accepted |
| C 10: NO_DEVICE at send time is FAILED | Accepted |
| C 11: gone phone + busy phone retried for the remaining phone | Accepted |
| C 12: push hourly limit in `PushProperties` | Accepted |
| C 13: APNs JWT refreshed after 40 min; `Unregistered` like 410 | Accepted |
| D: two controllers instead of one | Accepted (contract paths unchanged) |
| D: test-message limit constants in `TestNotificationService`; `deviceCount` in `NotificationStore`; N7 duplicate last wins; log status filter; one audit row per field; queued test Delivery shown "Not sent / Timeout"; log web only | Accepted |
| D: Treasurer categories and `DUES_*` type codes as string constants | Accepted for now; **slice E T-E1 replaces them** with the real category and `BillingNotificationTypes` constants (no new estimate, inside T-E1) |
| D: Jackson accepts `"3\u0000"`, `1e1`, `3.5` for int fields | Same as billing; joins the general input rule work in B-004 (noted in B-046) |
| Merge fix: duplicate top-level `hsp:` key in `application-dev.yml` | Accepted (folded into the existing block) |
| Merge fix: test PostgreSQL `max_connections=300`, idle test pools shrink (`480ee18`, `TestDatabase`, `application-test.yml`) | Accepted: test-only, no production setting changed |
| Merge fix: `EmailConfirmSection` tests scoped with `within(...)` (`91b85cf`) | Accepted: expected texts unchanged, only the search scope; not a weakening |
| `.gitleaksignore`: 5 slice C entries (PEM lines of run-time key pairs, made-up tokens) and 1 security-report entry (`402fd10`) | Accepted: each entry is commit + file + rule + line, cannot hide a later line; checked by the security tester; history not rewritten |

## B5. Slice E task list additions (binding for the slice E developer; T-E0 from the slice A review stays as it is)
| Task | Description | Source | Est. (days) |
|---|---|---|---|
| T-E0 (slice A review 5) | V19 `audience_relations`, relation-bound categories, R-6a inbox filter; UNKNOWN_TYPE stays PENDING with backoff, FAILED after 24 h; clear `placeholder_values` of DONE requests; turn round the three named tests; README runbook line | SEC-1, SEC-2, OBS-2 (slice A) | 1.5 |
| **T-E0b** (after T-E0, before T-E1) | (1) **SEC-5**: daily e-mail slot taken only for a call that started (or given back on re-queue), both worker and dispatcher paths; enable the repro test. (2) **SEC-4**: `starttls.required` and `checkserveridentity` in the prod and staging profiles, README mail table, profile test. (3) **M-1**: start-up check `lease > 2 × send-wait` and `send-wait > 0`, unit test | Rulings B4 (a), (b), (c) | 0.45 |
| T-E1 (addition) | Replace slice D's string constants (Treasurer categories in `NotificationLogService`, `DUES_*` in `FlatAccountService`) with the real constants | Ruling B4 (f) | inside T-E1 |
| T-END (additions) | OBS-2 catcher guard by address class; log type cell styled as a link | Ruling B4 (e) | 0.2 |
**Slice E becomes 7.45 days** (was 7.0); **T-END 1.2** (was 1.0); **F-010 total 29.4 days** (was 28.75; T-C3 was built). Slice E is built with Opus (product owner).

## B6. Evidence I checked myself
- **CI:** run 50800816069 on `06c1d40` (head): success (backend, frontend, e2e), 9 min 48 s. The run before it (50798908902 on `402fd10`) failed at gitleaks on the quoted token; fixed by `06c1d40` as described.
- **Tests run by me (slices B to D classes only, ADR-011), on `06c1d40`, Testcontainers PostgreSQL 16:** 12 unit classes, 63 tests (`Email*Test` incl. `EmailHeaderSecurityTest`, `ChannelSetupTest`, `PersonEmailTest`, `NotificationChannelGuardTest`, `PushChannelGuardTest`, `FcmPushSenderTest`, `ApnsPushSenderTest`, `PushChannelSenderTest`, `QuietHoursTest`), 0 failures; 24 IT classes, 108 tests (`Email*IT`, `NotificationMailpitIT`, `NotificationChannelsStartIT`, `DeviceRegistrationIT`, `PushDeliveryIT`, `QuietHoursIT`, `PreferencesIT`, `SocietyNotificationSettingsIT`, `NotificationSettingsPermissionMatrixIT`, `TestNotificationIT`, `NotificationLogIT`, `FlatAccountLastReminderIT`, `DeliveryWorker*IT`, `NotificationSlicesBD*IT`, `DeliveryRequeueSecurityTesterIT`), 0 failures, 0 errors, 1 skipped (the SEC-5 repro, on purpose).
- **Code opened:** `DeliveryWorker.send`, `startBy`, `requeue`, `SendTask` (ruling (a), M-1); `NotificationStore.requeueNotStarted`; `NotificationProperties` (no lease / wait check); `application-prod.yml` / `-staging.yml` mail block (SEC-4 confirmed: only `starttls.enable`); `EmailStore` upsert and the `skipBeforeSend` callers (SEC-5 confirmed, two callers); `DeliveryRequeueSecurityTesterIT` line 135 (label "SEC-2").
- **Git checks:** section B3 (merge parents, migration diff empty, test diff, remote sub-branches, `.gitleaksignore` diff).

## B7. Plan update
- F-010 status: **Manager slices B to D approved**; F-010 not Done.
- Backlog: new **B-045** (SEC-6), **B-046** (OBS-4 and the lenient int parsing).
- Phase 1 phase-end checks: SEC-4 and SEC-5 (T-E0b) merged before any environment uses a real mail host.
- Design 9.1: T-E0 and T-E0b rows added, slice E and End totals updated (Manager note).
- Path to Done: (1) developer slice E (Opus): T-E0, T-E0b, T-E1 to T-E6 → (2) tester slice E → (3) security tester slice E (checks T-E0 / R-6a as the Medium gate, SEC-4, SEC-5 fixed) → (4) developer T-END (with OBS-2, link style) → (5) Manager final review (mode C), traceability of all 120 ACs, pull request.

## ▶ START NEXT AGENT
| | |
|---|---|
| **Next agent** | `developer` (slice E, money types, Opus) |
| **Feature** | F-010 Notification service, folder `docs/features/F-010-notification-service/` |
| **Branch** | `feature/F-010-notification-service` |
| **Ready to start?** | ✅ Yes: slices A to D approved, this review committed and pushed, V19 free, working tree clean |
| **Command** | `/next-step F-010` (run the developer with Opus) |
| **Waiting on you** | Optional: F-010 Q-M1 (amounts in money push texts on a locked phone; default keep as designed). Merge nothing yet: F-010 is not Done |

The copy-paste prompt is in `HANDOFF.md` (manager → developer, slices B to D review).


---
# Slice E review (money types: dues reminders single and bulk, automatic reminders, bill and payment notifications)
**Author:** manager · **Date:** 2026-12-22 · **Mode:** B (stage verification), slice E (T-E0, T-E0b, T-E1 to T-E6 and the BUG-6 fix round), round 3 · **Build:** `ff486fe` (CI run 50970919696 green: backend, frontend, e2e)

## E1. Verdict: slice E APPROVED. F-010 is NOT Done
Slice E is accepted against its ACs, the rulings 4a, 4b, 4e and B4, and its stage inputs. Tester: round 5 FAIL (BUG-6 Major, AC-1.6 at 6,000 Recipients), round 6 re-check PASS (BUG-6 closed; 0 Critical / Major open). Security: PASS WITH RISKS, 0 Critical, 0 High, 0 Medium, 3 Low (SEC-7 to SEC-9). **The SEC-1 gate (R-6a, ruling 4a.6) is met.** Nothing blocks (ADR-008). F-010 stays open: T-END (with the additions of section E5) and the final review (mode C, traceability of all 120 ACs, pull request) remain.

## E2. Instruction compliance
| Stage | Followed previous handoff? | Input fully covered? | Golden rules (reuse, generic, self-verify, registry, handoff) | Notes |
|---|---|---|---|---|
| Developer slice E (Opus, `ac03f09` .. `a40e01f` + notes) | Yes: T-E0 and T-E0b first (rulings 4a, 4b, 4e OBS-2, B4 a to c), then T-E1 to T-E6 in order, one commit per task (dev notes 11.1) | Yes: all tasks of design 9.1 and B5; 30 AC rows in 11.5 (29 ✅, AC-1.6 ⚠️ honestly marked); the three tests of 4a.5 / 4b.3 turned round and named (11.4); SEC-5 repro switched on | Reuse: `MyDuesService.flatDues` extracted (no copy), `DuesListService.flatIds`, one `BillingNotificationAudience` for every money type, `NotificationStore.insertAll` reuses the D-16 insert; generic relation-bound flag on the Category (not a billing special case); registry slice E rows; self-check 1 to 7 filled; handoff written | AC-1.6 test built only 2,400 Recipients (the AC says about 6,000): the gap the tester found (BUG-6). 10 deviations recorded (E4 g) |
| Tester round 5 (`74d0a27` + tests) | Yes: every focus item (own figures in every Channel, R-6a with real money items, parallel presses, 24 h to the second, 500 cap, hostile names, screens en/hi/mr 390/1280, `insertAll`) | Yes: every slice E AC with a row (12.1), rulings table, `insertAll` checked with its own class | 4 new tester classes (`MoneyTypesTesterIT` 8, `NotificationStoreBulkTesterIT` 5, `NotificationTimingTesterIT` 1, `tester-f010-e.spec.ts`), 18 screenshots; no dev test changed | Built the AC-1.6 load as written (6,000) and found BUG-6: good catch. Fixed its own CI-only test bug (fork-join pool) in the next commit |
| Developer BUG-6 round (`2d74bc2`, `aafbacc`, `598a2bc`, `7298710`; `d26b9ff`, `c25eef5`, `7a5eb4e`) | Yes: test first (`ExpansionRowsIT` pins every written column before the change), batched inserts and Recipient lookup, `NotificationTimingTesterIT` switched on with its numbers unchanged, trap 1 kept | Yes | Self-check 12.6; registry `NotificationStore` row updated; the two overnight CI gates (osv, `pnpm audit`) fixed and recorded (12.7) | The removed `ExpansionRowsIT` flush-mode test guarded code the round took out again; replaced by a stronger transaction check (tester 13.2, I agree) |
| Tester round 6 (`892db81`) | Yes: re-check rule (timing alone once, named classes, CI as regression) | Yes: BUG-6, `ExpansionRowsIT` weakening question, 12.7 changes handed on to security | Report section 13 | Honest about the CI margin (13.4 no. 1) |
| Security tester (`ff486fe`) | Yes: every focus item of the handoff, plus the BUG-6 batching question | Yes: checklist 1 to 11, rulings table (SEC-1/R-6a, SEC-2, SEC-4, SEC-5, M-1, OBS-2), dependencies | `MoneySecurityTesterIT` (5) incl. a recorded-behaviour test for SEC-7; no existing test changed | OBS-2 found already closed in T-E0 (Values cleared at DONE), correctly reported as closed rather than as T-END |

**AC count.** The handoffs say "31 ACs"; dev notes 11.5 and test report 12.1 list **30** distinct ACs (1.6, 4.6, 10.5, 14.1 to 14.8, 15.1 to 15.5, 16.1 to 16.7, 17.1 to 17.7). Design section 14 also gives a T-E task to three shared ACs that neither table names: **AC-5.6** (no mobile number, no other resident's name in any e-mail), **AC-18.5** (`DUES_REMINDER_SENT` audit) and **AC-18.7** (429 with the next time). Evidence for 18.5 and 18.7 exists under AC-14.8 and AC-14.6 (TC-14.6-T2: 429 with `retryAt` and `retryAfterSeconds`). For AC-5.6 the existing `EmailComposerTest.noMobileNoOtherResidentName` does not run the money types; the tester's Mailpit check and `MoneyTypesTesterIT` cover it in substance (each person gets only his own figures, previews carry no contact data). Not a send-back: T-END adds the money types to that test (E5) and the final traceability names all three rows.

## E3. Evidence I checked myself
- **CI:** run 50970919696 on `ff486fe` (head): success, 8 min 46 s. Before: 50965543082 (`892db81`), 50963296825 (`7a5eb4e`), 50961376465 (`c25eef5`, with the 52.5 s timing), all green.
- **Tests run by me (slice E classes only, ADR-011), on `ff486fe`, Testcontainers PostgreSQL 16, `mvn -o verify`, log `backend/target/mgr-slice-e.log`: 47 unit tests (6 classes: `MoneyTextsHostileTest` 21, `DuesReminderTextTest` 15, `ReminderWordingParityTest` 3, `DuesReminderJobTest` 2, `NotificationPropertiesTest` 4, `StrictMailProfilesTest` 2) and 50 integration tests (11 classes: `MoneySecurityTesterIT` 5, `MoneyTypesTesterIT` 8, `BillingNotificationAudienceIT` 5, `DuesReminderIT` 6, `BulkDuesReminderIT` 4, `DuesReminderJobIT` 4, `MoneyHooksIT` 3, `ExpansionRowsIT` 2, `NotificationStoreBulkTesterIT` 5, `DeliveryRequeueSecurityTesterIT` 2, `NotificationRequestRulesIT` 6): 0 failures, 0 errors, 0 skipped.** The timing tests were not re-run by me (the tester's alone-run and CI are the evidence; E4 d).
- **Code opened:** `InboxItemRepository` lines 20 to 33 (R-6a: relation-bound items need a current link of a stored relation; `audience_relations = ''` keeps "any link" for old rows and person rules); `NotificationRequestRecord.markDone` line 147 (`placeholderValues = "{}"`: OBS-2 closed); `DeliveryWorker` line 135 (only `isActive()` is checked before a send: confirms SEC-7); `MoneySecurityTesterIT` line 382 to 413 (SEC-7 recorded as current behaviour, assertion "still goes out").
- **Dependency diffs:** `d26b9ff` changes only the Spring Boot parent 4.2.0 → 4.2.1 in `backend/pom.xml` (patch inside ADR-003, no ADR needed); `c25eef5` adds two lines to root `pnpm.overrides` (`plist@<5.0.1` → `^5.0.1`, `parse5@>=7.0.0 <8.1.1` → `^8.1.1`), same pattern as the `glob` / `minimatch` overrides. `git diff c25eef5 HEAD` touches only docs and `MoneySecurityTesterIT`: no product code changed after the tested build.

## E4. Rulings
### (a) SEC-7 (Low): a money Delivery queued before the link ended is still sent: **T-END** (not the phase end)
It is the same principle gap R-6a closed for the inbox, now on push and e-mail; the inbox hides the item while the mail still goes out. The window is short in normal operation but reaches 9 h for a push Held in quiet hours (a night `BILL_ISSUED`). The fix is small and belongs to the same code the final review signs, so it ships inside the F-010 pull request instead of becoming phase-end debt. Task **T-END-S7** (0.25 day):
1. In `DeliveryWorker.send` (and any other path that sends a Delivery of a stored Notification), for a Notification of a **relation-bound Category with a flat**, skip the Delivery when the member no longer holds a current link to that flat with one of its stored `audience_relations` (empty = any current link, the BR-17 rule). Same rule as `InboxItemRepository.VISIBLE`; one `FlatRecipients.currentLinks` (or equivalent) query per claimed batch, not one per Delivery.
2. New reason **`NO_LONGER_LINKED`** (do not reuse `PERSON_NOT_ACTIVE`: the person is Active, and the log must say why). Log label in en, hi, mr; the hi/mr label is a draft for the product owner (with Q-E1 below).
3. Turn round `MoneySecurityTesterIT.sec7_aMoneyDeliveryQueuedBeforeTheOwnerLinkEndedIsStillSentAfterIt` on purpose (Delivery `SKIPPED NO_LONGER_LINKED`, nothing at the recording sender), with a line in the dev notes; add a push case Held in quiet hours (clock-driven, quiet hours on in that test only).
4. Non-relation-bound Categories (notices, `ACCOUNT`, `COMMITTEE_ALERTS`) keep today's behaviour.
The security tester re-checks it in a short round after T-END (or in the final review evidence if the Manager re-runs the turned-round test).

### (b) SEC-8 (Low): one society can use up the installation-wide daily e-mail cap: **joins B-045**
Same root as SEC-6 (one counter for the installation). B-045 is widened: a per-society share of the daily cap (for example cap ÷ active societies with a floor, or a per-society cap setting), plus the separate smaller cap for `ACCOUNT` mails already planned. Phase 1, with B-004; **before e-mail is switched on with a real mail host for more than one society** (the existing Phase 1 phase-end check "B-045 before a real mail host" covers it). Today there is one demo society and no real mail host.

### (c) SEC-9 (Low): 30 s bulk transaction under a blocking lock, no lock or statement timeout, no per-person limit on E3 / E4: **split between B-004 and B-046**
- **B-004** (rate limits, Phase 1, before the first deployment): per-person limit on E3 and E4 (about 6 a minute), and the bulk send takes the lock with `pg_try_advisory_xact_lock` (or a short `lock_timeout`) and answers 409 "Reminders are being sent, try again in a minute" (the dialog already refreshes on 409). The single send (E2) and the job may keep waiting.
- **B-046** (production resource settings, Phase 1, with B-004): Hikari `maximum-pool-size` and a statement timeout for production, chosen so a 500-flat bulk send (about 30 s, tester 12.5 no. 1) still fits.
Reason for not doing it in T-END: the role is trusted, the 24 h rule makes repeats cheap, no data is exposed, and pool and timeout sizes belong with the other production limits of B-004 / B-046, measured together.

### (d) Observations OBS-E1 to OBS-E5
| ID | Ruling |
|---|---|
| OBS-E1 (AC-1.6 CI margin: inbox 52.5 s of 60 s for 6,000 Recipients) | **AC-1.6 is met** (tester alone 38.0 s, developer alone 53.1 s, CI 52.5 s; hook 2.7 to 4.2 %, Deliveries 11.9 to 50.8 s). The AC names the "local set-up"; the limit is not changed and is not re-defined as "CI-class hardware". The margin is a known risk: new backlog item **B-047** (Low, Phase 1, trigger-based): if `NotificationTimingTesterIT` goes over 54 s (within 10 % of the limit) on CI twice, or fails once without a code change, the developer does the known remedy (render each Template once per distinct Value set, dev notes 12.5) before the next feature of the batch continues. The Phase 1 phase-end run records the inbox time. New risk row in the plan |
| OBS-E2 (previews E1 / E3 trust the token's permission) | Accepted: same pattern as every F-004 / F-005 read endpoint; sends (E2, E4) re-check after the lock; the preview shows committee figures and names only, never to residents (R-11). No item |
| OBS-E3 (404 `instance` echoes the caller's own path) | Accepted: the caller typed the id; the body is otherwise identical to a made-up id, so no oracle. No item |
| OBS-E4 (amounts on the lock screen) | Closed: product owner decision Q-M1, option A (2026-12-21) |
| OBS-E5 (`plist` override 3.1.1 → 5.2.2, a major jump) | Accepted: build-time only (`simple-plist` in `expo prebuild` for iOS), loads and parses (security Ran), `pnpm audit` clean. The iOS prebuild is first exercised with DC-10; a note is added to B-007: if the prebuild breaks on `plist` 5.x, the fix is an Expo update, not a revert to 3.x (the 3.x line has the High advisory) |

### (e) Rulings and earlier findings: all closed
| Item | Status | Evidence |
|---|---|---|
| SEC-1 / R-6a (4a, the Medium gate of 4a.6) | ✅ met | V19 `audience_relations`, relation-bound `BILLS_PAYMENTS`, `InboxItemRepository.VISIBLE` (read by me); TC-R6a-T1 and the turned-round `r6_…` test (security section 2); money types requested only after T-E0 (commit order `ac03f09` before `c8b434e`) |
| SEC-2 / UNKNOWN_TYPE (4b) | ✅ closed | `NotificationRequestRulesIT` (6, re-run by me); README runbook line (T-E0); the interim deployment rule (4b.4) can be ticked at phase end once F-010 is merged |
| SEC-4 (B4 b) | ✅ closed | `StrictMailProfilesTest` (re-run by me) |
| SEC-5 (B4 c) | ✅ closed | `DeliveryRequeueSecurityTesterIT` repro on and green (re-run by me); slot taken inside the started call (dev 11.3 no. 1) |
| M-1 (B4 a.4) | ✅ closed | `NotificationPropertiesTest` (re-run by me) |
| OBS-2 (4e, Values of DONE requests) | ✅ closed early in T-E0 | `markDone` clears the Values; FAILED / PENDING keep them for the runbook |
| B4 (f) slice D string constants | ✅ replaced in T-E1 | dev notes 11.1 T-E1 row |
| Dependencies of dev notes 12.7 | ✅ sound | Spring Boot 4.2.1 = patch inside ADR-003, Tomcat 11.0.30 (no known advisory), `ProductionAttackSurfaceIT` and `ProductionCookieIT` green after it; overrides limited to build / test tooling, `pnpm audit` clean, lock file pins hashes; range overrides may move inside 5.x / 8.x on the next lock update (normal) |

### (f) BUG-6 fix and the `ExpansionRowsIT` change
Accepted. The expansion writes the same rows (`theExpansionWritesTheseRows` pins every column, written before the change and unchanged); trap 1 is kept; the batching never mixes Recipients, relations, figures, contact facts or Preferences between requests or flats, and a batch never leaves its society (`MoneySecurityTesterIT.oneBatchNever…`, re-run by me; RLS `WITH CHECK` on `insertExpansion`). The `ExpansionRowsIT` change is not a weakening (tester 13.2): the removed assertion guarded a flush-mode change that `7298710` took out again; the new test checks the transaction behaviour that exists. The small gap the tester noted (Javadoc says "read there before the commit", the test does not read inside the caller's transaction) is fixed at T-END by changing either the Javadoc or the test (no estimate).

### (g) Developer deviations of slice E (dev notes 11.3)
| No. | Item | Ruling |
|---|---|---|
| 1 | SEC-5: slot taken inside the started call | Accepted (one slot per real call, no give-back path) |
| 2 | Test class names (`MoneyHooksIT`, `BillingNotificationAudienceIT`) | Accepted; mapping in 11.5 |
| 3 | New `NotificationService` api methods (`preview`, `previewText`, `recentRequests`, `find`, `reminderSettings`), all `MANDATORY` | Accepted: billing uses only `com.hsp.notification.api` (ArchUnit); the registry row is completed at T-END |
| 4 | AC-1.6 "≤ +20 %" measured by re-timing the hook on the same data | Accepted (a second run would bill another month) |
| 5 | Overdue cadence counted in IST calendar days | Accepted (a late job does not skip a day) |
| 6 | S-40 English text from the server Template, parity fixture | Accepted |
| 7 | `reminderChannelText` / `reminderBlockedText` in `packages/shared/format` | Accepted (one source for web and phone); registry at T-END if not yet there |
| 8 | E2E resets delete `inbox_item` / `notification_request` before flats (9 specs) | Accepted: test data clean-up only, no assertion changed |
| 9 | 429 / 409 on send refresh the preview | Accepted (shows only what the committee already sees; AC-14.6 text) |
| 10 | `NotificationStore.insertAll` with `unnest` (slice A code, D-16) | Accepted (tester 12.2, `NotificationStoreBulkTesterIT` 5) |
| — | Spring Boot 4.2.1, pnpm overrides (12.7) | Accepted (E4 e) |

### (h) Tester observations of round 5 (12.5)
| No. | Ruling |
|---|---|
| 1 Bulk 500 flats holds the lock about 30 s | = SEC-9, ruled in (c) |
| 2 S-40 at 1280 px: narrow recipients column ("e-mail" breaks, names wrap) | **T-END** (0.05 day): widen the column or keep "e-mail" and names on one line; screenshot at 1280 / 390 |
| 3 Dev notes 11.8 no. 1 wording (an owner with a since date does get opening dues) | **T-END**: correct the sentence in the dev notes (the code is right, F-005 AC-15.4) |
| 4 24 h rule counts only reminders that reached somebody (or are PENDING) | Accepted: matches AC-14.6 ("a Dues reminder went to the flat") |
| 5 42 new `sendReminder` hi / mr texts are drafts | Product owner question **Q-E1** (below) |
| 6 Phone sheet by component tests only | Stays with DC-10 / B-007 |

## E5. T-END additions (binding for the developer; design 9.1 T-END row updated)
| Task | Description | Source | Est. (days) |
|---|---|---|---|
| T-END-S7 | SEC-7 fix as in E4 (a), new reason `NO_LONGER_LINKED` (en/hi/mr label), turn round `sec7_…` on purpose, push-held case | E4 (a) | 0.25 |
| T-END-AC56 | Run `EmailComposerTest.noMobileNoOtherResidentName` (or an IT) over every money type (`BILL_ISSUED`, `PAYMENT_RECORDED`, `PAYMENT_REVERSED`, `BILL_RUN_FAILED`, `DUES_REMINDER`, `DUES_DUE_SOON`, `DUES_OVERDUE`); name AC-5.6, AC-18.5, AC-18.7 in the T-END AC table | E2 (AC count) | 0.05 |
| T-END-S40 | S-40 recipients column at 1280 px | E4 (h) 2 | 0.05 |
| T-END-docs | Dev notes 11.8 no. 1 wording; `ExpansionRowsIT` Javadoc or test (E4 f); registry rows for the new api methods and shared format helpers if missing | E4 (f), (g), (h) | inside T-END |
Earlier T-END items stay (OBS-2 catcher guard by address class, log type cell as a link, registry, README, one Playwright flow, full `./mvnw verify` and `pnpm test`). **T-END becomes 1.55 days** (was 1.2); **F-010 total 29.75 days** (was 29.4).

## E6. Questions for the product owner (none blocks T-END)
- **Q-E1:** the 42 new hi / mr texts of the `sendReminder` block (dev notes 11.1; screens `screenshots-dev/S-F010e-*-hi-*`, `*-mr-*`) and the hi / mr label of `NO_LONGER_LINKED` are drafts. **Default if not answered by the F-010 final review: approved as written** (the same way as the Q11 approval of 2026-12-21; `approved-languages` already includes hi and mr).

## E7. Plan update
- F-010 status: **Manager slice E approved** (owner / stage: developer T-END). F-010 not Done.
- Backlog: **B-045** widened (SEC-8, per-society share of the daily cap); **B-004** extended (SEC-9: E3 / E4 per-person limit, bulk try-lock 409); **B-046** extended (SEC-9: Hikari pool size and statement timeout for production); new **B-047** (OBS-E1, AC-1.6 timing margin, trigger-based); **B-007** note (OBS-E5, iOS prebuild with `plist` 5.x).
- Risks: new row for the AC-1.6 timing margin (B-047).
- Design 9.1: T-END row and total updated (Manager note).
- Path to Done: (1) developer T-END (with E5) → (2) tester short re-check of T-END (SEC-7 turned round, AC-5.6 money types, S-40, the Playwright flow) and security tester short check of SEC-7 → (3) Manager final review (mode C), traceability of all 120 ACs, pull request.

## ▶ START NEXT AGENT
| | |
|---|---|
| **Next agent** | `developer` (F-010 T-END, with the slice E additions of section E5) |
| **Feature** | F-010 Notification service, folder `docs/features/F-010-notification-service/` |
| **Branch** | `feature/F-010-notification-service` |
| **Ready to start?** | ✅ Yes: slice E approved, this review, plan and handoff committed and pushed |
| **Command** | `/next-step F-010` |
| **Waiting on you** | Optional: Q-E1 (hi / mr drafts of the `sendReminder` block; default approved as written). Merge nothing: F-010 is not Done |

The copy-paste prompt is in `HANDOFF.md` (manager → developer, slice E review).


---
# Final review (mode C): T-END, BUG-7 and the whole feature
**Author:** manager · **Date:** 2026-12-22 · **Mode:** C (final sign-off), round 4 · **Build:** `8e8832a` (CI run 51062238421 green: backend, frontend, e2e) · **Base:** `origin/housing_society_1` = `730a425` (merge of PR #20). It is the merge base of this branch and has no new commits, so no merge was needed

## F1. Verdict: SIGNED OFF. F-010 is DONE
All 120 ACs are met. 118 are fully passed. AC-7.3 and AC-4.6 have an accepted note, see F3. Open defects: 0 Critical, 0 Major. BUG-1 to BUG-8 are all closed. Security findings: 0 Critical, 0 High, 0 Medium are open. SEC-1, SEC-2, SEC-4, SEC-5 and SEC-7 are closed. The open Lows are SEC-3, SEC-6, SEC-8, SEC-9 and the new SEC-10, and each is in the backlog with a phase (F5). Nothing blocks (ADR-008).
T-END, with all the additions of E5, is accepted. BUG-7 and B-047 are closed. The fix did not weaken any test: `ExpansionRowsIT` has not changed since T-END, and BUG-7 only added test files. The BUG-7 code gives nobody a wider view of money items (security, last section).

## F2. Instruction compliance (T-END to now)
| Stage | Followed previous handoff? | Input fully covered? | Golden rules | Notes |
|---|---|---|---|---|
| Developer T-END (`7233902` .. `a0f6185` + notes) | Yes. Did every E5 task (T-END-S7, -AC56, -S40, -docs) and the earlier T-END items, one commit per task | Yes. AC table 13.8 names AC-5.6, 18.5, 18.7 and SEC-7. `sec7_…` was turned round as ruled (13.5) | Reuse 13.3 (`FlatRecipients` extended, skip path of E-17 reused). Registry and README updated. Self-check 1 to 7 | 5 deviations (F4). The timing margin is honestly marked as B-047 (13.10) |
| Tester round 7 (`905d065`, `4143907`) | Yes. Did all the T-END checks and one alone run of the timing test | Yes (14.1). Added two of its own SEC-7 cases (co-owners, buy-back) | Proved no test was weakened with a diff (14.2) | **Did not re-run the red CI job to make it pass, but raised BUG-7 under the B-047 trigger.** That is the right call. Fixed BUG-8 itself (spec race; the assertion is now stricter) |
| Developer BUG-7 (`ce9ffc5`, `ca9a958`, `778ab03` + notes) | Yes. Wrote the tests first (`RenderOnceIT` and `FlatLinkRowsIT` pass on the old code). Measured before changing anything | Yes. Did the B-047 remedy, and also fixed the measured cause (14.2) | No test changed. Registry and plan updated. Self-check 14.10 | Deviation 14.9: see F4 (b) |
| Tester round 8 (`93ff058`) | Yes, as a re-check round | Yes: same rows, no mixing, per-person Values and languages, a Template error stays in its own request | New `MoneyBatchTesterIT` (12 requests in one batch). Its mutation check (flat filter removed) fails as expected | — |
| Security tester (`41532b1`, `8e8832a`) | Yes: SEC-7, `refineAll`, the one-table reads | Yes, checklist items 1, 3, 4, 5, 11 | 2 new classes (5 tests). No existing test changed | Found SEC-10 (Low, existed before BUG-7, cannot be reached through the API) and proved it was there before BUG-7 |

## F3. Traceability (all 120 ACs)
Sources: design section 14, dev notes 8.1, 10, 11.5, 13.8 and 14.8, and test report 1, 9, 10.1, 11, 12.1, 13, 14.1 and 15.
| Request point | US | AC | Task | Code / endpoint | Test case (dev / tester / security) | Result |
|---|---|---|---|---|---|---|
| One generic service, outbox after commit | US-1 | 1.1 to 1.5 | T-A2, T-A3, T-A5 | `DefaultNotificationService`, `NotificationStore`, `NotificationProcessor`, `RecipientFinder` | `NotificationRequestIT`, `NotificationProcessingIT`, `RecipientFinderIT` / `rolledBackBatchLeavesNothingAndKeysStayFree`, `sameKeyFromParallelTransactionsIsOneNotification` | PASS |
| Bill run budget (about 6,000 Recipients) | US-1 | 1.6 | T-E1, BUG-6, BUG-7 | `NotificationStore.insertExpansion`, `RecipientFinder.findAll`, `NotificationAudience.refineAll`, one-table link reads | `NotificationTimingTesterIT` (6,000; numbers unchanged), `NotificationTimingIT`, `ExpansionRowsIT`, `RenderOnceIT`, `FlatLinkRowsIT` / CI inbox 3.6 to 4.7 s on 6 runs; Manager alone run 18.9 s | PASS (BUG-6, BUG-7 closed) |
| Templates in three languages | US-2 | 2.1 to 2.6 | T-A4 | `TemplateCatalogue`, `TemplateRenderer`, `PushText` | `TemplateCatalogueTest`, `TemplateRendererTest`, `PushTextTest`, `I18nTranslationsTest` | PASS (hi/mr drafts approved, Q11, Q-E1) |
| Safe text (O-S2) and secret Values | US-3 | 3.1 to 3.6 | T-A4, T-B2 | `SafeMessageText`, `RequestCodec`, `NotificationDispatcher` (secret Values) | `SafeMessageTextTest`, `storedMarkerOfANulIsNeverSeenInAnyOutput`, slice B secret-Value tests, `MoneyTextsHostileTest` | PASS (BUG-1 closed) |
| In-app inbox, own only | US-4 | 4.1 to 4.10 | T-A6 to T-A8, T-E0, T-E1 | N1 to N5, `InboxItemRepository.VISIBLE` (R-6a), web and phone inbox | `InboxIT`, `tester-f010.spec.ts`, `NotificationSecurityTesterIT`; AC-4.6 billing Source access through `MoneyTypesTesterIT`, `dev-f010-end.spec.ts` (Open → My dues) | PASS |
| E-mail | US-5 | 5.1 to 5.6 | T-B1 to T-B3, T-END-AC56 | `EmailComposer`, `EmailSender`, `EmailErrors` | `EmailDeliveryIT`, `EmailComposerTest` (28; `noMobileNoOtherResidentName` over 7 money types × en/hi/mr), `MoneyContactFreeIT` | PASS |
| Confirm my e-mail address | US-6 | 6.1 to 6.7 | T-B4 | N7, N8, `EmailConfirmation*` | `EmailConfirmationIT` (11), `textEncoding.tester.test.ts`, `tester-f010-bd.spec.ts` | PASS (BUG-3 closed) |
| Push on the phone | US-7 | 7.1 to 7.8 | T-C1 to T-C5 (T-C3 APNs built) | `FcmPushSender`, `ApnsPushSender`, `DeviceStore`, mobile registration | `PushDeliveryIT`, `ApnsPushSenderTest`, mobile component tests | PASS; **AC-7.3 on a real phone stays with DC-10 (B-007)**, as ruled in B1. It is not counted as passed until DC-10 runs |
| Delivery, retries, no double send | US-8 | 8.1 to 8.8 | T-A5, BUG-2 | `DeliveryWorker` (`SendTask`, `requeueNotStarted`), `RetryPolicy`, lease | `DeliveryWorkerIT`, `DeliveryWorkerTwoServersIT`, `SlowProviderIT`, `DeliveryWorkerRound4TesterIT` | PASS (BUG-2 closed) |
| My notification settings | US-9 | 9.1 to 9.6 | T-D1, T-D2 | N6 preferences | `PreferencesIT`, `S-F010bd-profile-*` | PASS (BUG-5 closed) |
| Quiet hours, priority, push limit | US-10 | 10.1 to 10.5 | T-C4, T-E5 | `QuietHours`, push limit, 10:00 IST job | `QuietHoursIT`, `DuesReminderJobIT` | PASS |
| Society notification settings | US-11 | 11.1 to 11.4 | T-D2 | society settings endpoint | `SocietyNotificationSettingsIT` | PASS |
| Test message | US-12 | 12.1 to 12.3 | T-D3 | N10 | `TestNotificationIT` | PASS |
| Notification log | US-13 | 13.1 to 13.6 | T-A8, T-D4, T-END | log endpoints, `NotificationLogScreen` (type cell is a link), retention | `NotificationLogIT`, `NotificationRetentionIT`, `NotificationLogScreen.test.tsx`, Playwright Tab/Enter | PASS (BUG-4 closed) |
| Dues reminder to one flat | US-14 | 14.1 to 14.8, 17.3 | T-E2, T-E3, T-END-S40 | E1, E2, `DuesReminderService`, `SendReminderDialog` | `DuesReminderIT`, `MoneyTypesTesterIT`, `tester-f010-e.spec.ts`, `dev-f010-end.spec.ts`, `SendReminderDialog.test.tsx` | PASS |
| Dues reminders to many flats | US-15 | 15.1 to 15.5 | T-E4 | E3, E4 | `BulkDuesReminderIT`, tester 500-cap and parallel tests | PASS (SEC-9 → B-004 / B-046) |
| Automatic dues reminders | US-16 | 16.1 to 16.7 | T-E5 | `DuesReminderJob` | `DuesReminderJobIT`, `DuesReminderJobTest`, two-server test, `NotificationTimingIT` (2,400 items) | PASS |
| Bill and payment notifications | US-17 | 17.1, 17.2, 17.4 to 17.7 | T-E1, T-E6, T-END-S7 | `BillingNotifications`, `BillingNotificationTypes`, `BillingNotificationAudience`, `LinkChecks` (SEC-7) | `MoneyHooksIT`, `BillingNotificationAudienceIT`, `MoneyDeliveryLinkIT`, `MoneyDeliveryLinkTesterIT`, `MoneyDeliveryLinkSecurityTesterIT`, `MoneyBatchTesterIT` | PASS (SEC-7 closed) |
| Security, privacy, audit, limits | US-18 | 18.1 to 18.7 | T-A1, T-A2, T-A8, T-B4, T-E2 | `RolePermissions`, V18 and V19 RLS, audit rows, 429 with `retryAt` | `NotificationPermissionMatrixIT`, `RlsInventoryIT`, `NotificationLogContentIT`, `DuesReminderIT`, `EmailConfirmationIT`, `TestNotificationIT`, `LinkReadsSecurityTesterIT` | PASS |
| Channels set up per server | US-19 | 19.1 to 19.5 | T-B1, T-C2, T-END (OBS-2) | `NotificationChannelGuard` (address class), `PushChannelGuard`, start-up line | `NotificationChannelGuardTest`, `NotificationChannelGuardAddressTest`, `StrictMailProfilesTest`, `NotificationChannelsStartIT` | PASS |
**Totals:** 120 of 120 ACs have a row with evidence. 119 pass outright, and AC-7.3 is passed for code and component tests, with the real phone part waiting for DC-10 (B-007, accepted in B1). AC-4.6 was partial in slice A by design and was closed in slice E.

## F4. Rulings
### (a) BUG-7 (Major) and B-047: **CLOSED**
- The trigger fired as the rule says (test report 14.6 and 14.7). The remedy is done. The measured cause was fixed: the money audience made 4,000 round trips, and the joins were planned on fresh statistics (dev notes 14.2).
- On CI the inbox time went from 15.7 to 64.0 s before the fix to 3.6 to 4.7 s on all six runs since. Every run is more than 10 times under the 54 s line. My alone run on this machine was 18.9 s. The tester's was 12.5 s, the developer's 12.0 s.
- Nothing weakened: `git diff 695425b..HEAD -- backend/src/test web/e2e` shows only 5 added files. `ExpansionRowsIT` is unchanged since T-END (`git log 30ef1f0..HEAD` on the file is empty), and both timing test files are unchanged.
- The risk row from 2026-12-22 is closed. The Phase 1 phase-end run still records the inbox time, as watch evidence only.
### (b) Dev deviation 14.9 (the remedy differs from the B-047 wording): **ACCEPTED**
Rendering once per (language, Values) was built as B-047 asked. The extra changes fix the measured cause and write the same rows (`ExpansionRowsIT`).
- `NotificationAudience.refineAll` is an SPI default that stays backward compatible. Its registry row has been updated.
- `FlatLink.flatId` and `tenancyId` are read-only copies of existing columns. They cannot be written through the entity (proved by the security tester). There is no schema change.
- I read `BillingNotificationAudience.refineAll` and `refineOne` and `FlatBillingFacts.billViewerLinks(Collection)` in the diff. Each request uses only the bill or payment its own Source names. Only the viewer link of the request's own flat is kept. `canSeeBill` and `canSeePayment` are unchanged. A link of a deleted flat or wing has no label and is skipped. Nobody sees more than before.
### (c) T-END (E5): **ACCEPTED**
- T-END-S7 (SEC-7) is closed: worker and dispatcher, retry, quiet-hours hold, two servers, later rounds. `sec7_…IsSkippedAfterIt` is the only test turned round. I checked the diff: the set-up is unchanged, and the assertion is now stricter (SKIPPED + reason + no sender call).
- T-END-AC56 is met.
- The OBS-2 guard checks the address class.
- The log type cell is a link.
- S-40 at 1280 px is fixed.
- The Playwright flow passes.
- Registry, README (runbook lines for UNKNOWN_TYPE, a FAILED request set back to PENDING, `NO_LONGER_LINKED`) and dev notes 11.8 no. 1 are updated.
- T-END deviations 1 to 5 (dev notes 13.9) are accepted. No. 1, the dispatcher check, is defensive (tester 14.5 no. 1). No. 5 is a display-only SQL mark in screenshots, while the behaviour is proved by ITs.
### (d) SEC-10 (Low, existed before BUG-7, cannot be reached through the API): **new backlog item B-048, Phase 1, before the Phase 1 sign-off**
Fix it with the next feature that changes the flat module, and at the latest in the Phase 1 phase-end fix round.
- **Fix:** fail closed for a `TENANT` row that has no date of its own and whose tenancy is soft-deleted, then turn `LinkReadsSecurityTesterIT.sec10_…_recorded` round.
- **Why it is not urgent:** `removeByMistake` soft-deletes a tenancy only when none of its links is left, and the candidate read throws first. A money request in that state fails and sends nothing.
- **Why not later than Phase 1:** a future code path or person-named money rule could reach it, and the fix is small.
### (e) OBS-S1 (milliseconds between the check and the send): **ACCEPTED, no item**
The window is inherent to any send. It is far shorter than the old window of up to 9 h, and the inbox hides the item at once.
### (f) OBS-S2 (soft-deleted wing under a live flat): **ACCEPTED, no item**
The API cannot create that state (`WingService.delete` requires no live flats). The behaviour is the same as before BUG-7, and the viewer read still gives no Recipient. The note is kept with B-048, in case the flat module ever allows it.
### (g) Q-E1 (hi/mr drafts of the `sendReminder` block and the `NO_LONGER_LINKED` label): **default applies: approved as written**
The product owner had not answered by this final review. As ruled in E6, the drafts are approved as written, the same way as Q11. The native-speaker wording review stays with B-024 (Phase 1, web screenshot checks).
### (h) BUG-8 (Minor, test only): **CLOSED** by the tester (14.4). The assertion is stricter, and 102 e2e tests pass on CI.

## F5. Open items carried forward (none blocks)
| ID | Type | Decision |
|---|---|---|
| SEC-3 | sec Low | B-042, Phase 2 with F-013 |
| SEC-6, SEC-8 | sec Low | B-045, Phase 1 with B-004, before a real mail host |
| SEC-9 | sec Low | B-004 (per-person limit, bulk try-lock 409) and B-046 (pool, statement timeout), Phase 1 before the first deployment |
| SEC-10 | sec Low | **new B-048**, Phase 1 before the Phase 1 sign-off |
| OBS-4 | obs | B-046, Phase 1 |
| OBS-5 | obs | B-044, Phase 3 or before production |
| AC-7.3 phone part, OBS-E5 (iOS prebuild with `plist` 5.x) | check | B-007 (DC-10), after the web app is complete |
| hi/mr wording | text | B-024, Phase 1 web screenshot checks |
**Phase 1 phase-end conditions from earlier rulings.** The phase-end review must confirm these:
1. SEC-2: T-E0 is in this branch, and the README runbook line (set a FAILED request back to PENDING) exists. The interim deployment rule can be ticked once this PR is merged.
2. SEC-4 and SEC-5: T-E0b is in this branch. No real mail host is used before this PR is merged, and B-045 comes before a real mail host for more than one society.
3. The inbox time of `NotificationTimingTesterIT` is recorded in the phase-end run.

## F6. Evidence I checked myself
- **Pre-checks:**
  - Branch `feature/F-010-notification-service`, tree clean.
  - Status "Security done (SEC-7 closed, BUG-7 checked)".
  - CI 51062238421 on `8e8832a` green on all three jobs; the two runs before it (51060047562, 51049648443) are green too.
  - `git log HEAD..origin/housing_society_1` is empty, so no merge was needed.
- **Tests I ran on `8e8832a`** (`mvn -o verify`, Testcontainers PostgreSQL 16, log `backend/target/mgr-final-classes.log`). Result: **43 unit tests (4 classes) and 40 integration tests (13 classes), 0 failed, 0 skipped**.
  - Unit: `LinkChecksTest` 5, `EmailComposerTest` 28, `NotificationChannelGuardAddressTest` 6, `NotificationChannelGuardTest` 4.
  - IT: `MoneyDeliveryLinkIT` 4, `MoneyDeliveryLinkTesterIT` 2, `MoneyDeliveryLinkSecurityTesterIT` 1, `MoneySecurityTesterIT` 5, `MoneyBatchTesterIT` 1, `MoneyContactFreeIT` 1, `MoneyTypesTesterIT` 8, `BillingNotificationAudienceIT` 5, `RenderOnceIT` 1, `FlatLinkRowsIT` 1, `ExpansionRowsIT` 2, `LinkReadsSecurityTesterIT` 4, `NotificationStoreBulkTesterIT` 5.
- **`NotificationTimingTesterIT` alone** (log `backend/target/mgr-final-timing.log`): run 28.7 s, hook 689 ms = 2.5 % (limit 20 %), **inbox 18.9 s for 6,000** (limit 60 s), 6,000 Deliveries out of Queued in 49.5 s (limit 15 min).
- **Diffs:**
  - `git diff 0e04ad1..30ef1f0` over test files: lines were removed only in `MoneySecurityTesterIT` (the ruled `sec7_` turn-round, checked line by line).
  - `git diff 695425b..HEAD` over tests: 5 new files, nothing modified.
  - `git diff 695425b..HEAD -- backend/src/main`: 10 files, read for the money audience and the link reads (F4 b).
- **Deployment facts** (`git diff origin/housing_society_1..HEAD`):
  - Migrations V18 (`notifications`) and V19 (`notification_audience_relations`).
  - Spring Boot 4.2.0 → 4.2.1, plus `angus-mail` at compile scope.
  - Root `pnpm.overrides` `plist` and `parse5`; `husky` and `lint-staged` dev dependencies with a `prepare` script.
  - ADR-016 is new. ADR-007 and ADR-012 are amended.

## F7. Plan update
- F-010 status: **Done**.
- Backlog: B-047 closed. New B-048 (SEC-10).
- Risk row of 2026-12-22 (AC-1.6 margin) closed.
- Phase 1 phase-end conditions noted (F5).
- Status log line added.
- Pull request `feature/F-010-notification-service` → `housing_society_1` created for the product owner. Its number is in the HANDOFF note.
- **Next feature in the plan:** Phase 1 has F-006 and F-007 ready (their dependencies are Done). F-008 and F-009 can start now that F-010 is Done. The order of the next batch is the product owner's choice (ADR-008). The plan's default is F-006, which reuses the billing engine.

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
