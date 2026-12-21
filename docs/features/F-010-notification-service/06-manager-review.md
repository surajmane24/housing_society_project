# F-010 Notification service: Manager review
**Author:** manager · **Date:** 2026-12-21 · **Mode:** B (stage verification), slice A (core and inbox, T-A1 to T-A8), round 1 · **Build:** `93dab13` (CI run 50755148753 green)

**Round 2 (slices B to D), 2026-12-21: APPROVED, see the part "Slices B to D review" at the end of this file. F-010 is still NOT Done.**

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
