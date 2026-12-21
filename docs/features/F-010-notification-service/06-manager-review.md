# F-010 Notification service: Manager review
**Author:** manager · **Date:** 2026-12-21 · **Mode:** B (stage verification), slice A (core and inbox, T-A1 to T-A8), round 1 · **Build:** `93dab13` (CI run 50755148753 green)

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
| Dev 6.15 hi / mr drafts, `approved-languages` default `en` | Accepted (= R-5, Q11) |
| Dev 6.16 production-profile test contexts without worker; UNKNOWN_TYPE fails at once | Test change accepted. The production behaviour is replaced by ruling 4b |
| R-1 interrupted send never retried | Accepted (security 3b, tester TC-8.4-T) |
| R-2 confirmation code retries in memory | Accepted (checked in slice B) |
| R-3 overdue wins on the same day | Accepted (slice E) |
| R-4 iOS through APNs (T-C3, or cut to a backlog item with DC-10) | Accepted. If T-C3 is cut, the slice C developer says so and the Manager opens the backlog item; the stack note goes in ADR-016 |
| R-5 hi / mr drafts until approved | Accepted |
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
