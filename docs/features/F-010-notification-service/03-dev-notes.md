# F-010 Notification service: Developer notes
**Author:** developer · **Date:** 2026-12-21 · **Round:** 1 (slice A only: core and inbox)

Scope of this round: **slice A, T-A1 to T-A8** (design 9.1). Slices B (e-mail), C (push), D (settings, test message, log),
E (money types and F-004/F-005 hooks) and T-END are **not started**.

## 1. Task checklist
| Task | Status | Commit |
|---|---|---|
| T-A1 V18 tables, entities, repositories, RLS inventory, guard-rail lists, Flyway version list | ✅ done | `0ab1a09` |
| T-A2 `api` package, `NotificationCatalogue`, F-010 own types, `request`/`requestAll`, outbox insert `ON CONFLICT`, after-commit event, permissions, audit actions, error codes, `Role.COMMITTEE` | ✅ done | `b228b52` |
| T-A3 `RecipientFinder` + three resolvers, `NotificationContacts`, `FlatRecipients` (shared `visibleFrom`), switches, audience SPI | ✅ done | `a6fff1d` |
| T-A4 `TemplateCatalogue` + bundles (en, hi/mr drafts), `TemplateRenderer`, `ValueFormatter`, `DateText`, `TextRules.neutralise`, `SafeMessageText`, `PushText`, shared `format-cases.json` | ✅ done | `70e90b9` |
| T-A5 `NotificationProcessor`, `ChannelPlanner`, `DeliveryWorker` (lease, attempts, `RetryPolicy`, interruption, pool of 4), `ChannelSender` SPI, `NotificationWorker` (wake + poll + `runAs`), `requestNow`, `NotificationTestSupport` | ✅ done (dispatcher: see 6.6) | `c1764c2` |
| T-A6 Inbox API N1 to N5, BR-17 filter, `NotificationSourceAccess` SPI, `NotificationReadState`, OpenAPI sync | ✅ done | `2cfb4be` |
| T-A7 Shared api/hooks/format/menu/i18n; web bell + inbox + item pages; mobile inbox screens + count on home | ✅ done | `b135a97` |
| T-A8 `NotificationCleanupJob`, retention, isolation (two societies as `hsp_app`), log-content test | ✅ done | `51cb3ad` |
| Fixes after the first full run (test types only in the `test` profile; V18 functions in `PlatformTablesRlsIT`), registry | ✅ done | `08fca03` |
| T-B1 … T-END | not started (slices B to E) | — |

## 2. Files changed
- **Migrations:** `backend/src/main/resources/db/migration/V18__notifications.sql` (byte-identical copy of `design-sql/V18__notifications.sql`).
- **Backend, new module `com.hsp.notification`:**
  - `api`: `NotificationService`, `NotificationRequest`, `NotificationTypeDefinition`, `NotificationCategory`, `Categories`, `SourceKinds`, `Source`, `Priority`, `Channel`, `SocietySwitch`, `RecipientRule`, `Value`, `Recipient`, `DeliveryStatus`, `DeliveryReason`, SPIs `RecipientRuleResolver`, `NotificationAudience`, `ChannelSender`, `NotificationSourceAccess`, `NotificationReadState`.
  - `config`: `F010NotificationTypes`, `NotificationProperties`.
  - `service`: `DefaultNotificationService`, `NotificationCatalogue`, `RequestCodec`, `NotificationsRequested`, `RecipientFinder`, `PersonsResolver`, `FlatResidentsResolver`, `SocietyRolesResolver`, `SocietyNotificationSettingsService` (read side), `NotificationProcessor`, `ChannelPlanner`, `NotificationWorker`, `InboxService`, `NotificationCleanupJob`.
  - `delivery`: `DeliveryWorker`, `RetryPolicy`, `ChannelSenders`.
  - `template`: `TemplateCatalogue`, `Template`, `TemplateRenderer`, `ValueFormatter`, `SafeMessageText`, `PushText`, `TemplateException`.
  - `entity` (8) + `repository` (7), `store/NotificationStore`, `controller/MyInboxController`, `dto` (`InboxItemListItem` = schema `InboxItem`, `InboxItemDetails`, `InboxItemPage`, `InboxCount`).
  - Resources: `notifications.properties`, `notifications_hi.properties`, `notifications_mr.properties`; `application-test.yml` (`worker-enabled: false`, `cleanup-enabled: false`, test bundles, `approved-languages: en,hi,mr`).
- **Backend, other modules (on purpose, design 9.4):** `common/text/TextRules` (+`neutralise`), `common/time/DateText` (new; `DocumentService` now uses it), `common/security/Role` (+`COMMITTEE`), `Permission` (+5), `RolePermissions`, `AuditAction` (+3), `ErrorCode` (+7) and `messages*.properties`; `people/entity/Person` (+read-only `emailConfirmedAt`), `people/repository/MemberRepository` (+2 queries), `people/service/NotificationContacts` (new port); `flat/service/FlatRecipients` (new port, + `labels`), `flat/service/FlatBillingFacts` (`visibleFrom` extracted, no behaviour change).
- **Backend tests:** `notification/*` (`NotificationRequestIT`, `NotificationProcessingIT`, `RecipientFinderIT`, `DeliveryWorkerIT`, `DeliveryWorkerTwoServersIT`, `SlowProviderIT`, `InboxIT`, `NotificationPermissionMatrixIT`, `NotificationRetentionIT`, `NotificationIsolationIT`, `NotificationLogContentIT`, `template/*Test`), helpers `NotificationTestSupport`, `RecordingSender`, `NotificationWorld`, `NotificationTestTypes` (+ `notifications-test*.properties`); `common/time/FormatCasesTest`; extended: `GuardRails` (+2 rules, lists), `GuardRailRulesTest`, `GuardRailBadExamplesTest` (+`BadNotificationInternals`), `SqlNameRules`, `RlsInventoryIT`, `HealthAndFlywayIT`, `PlatformTablesRlsIT`, `RolePermissionsTest`, `I18nTranslationsTest` (now also the `notifications` bundles), `ProductionLikeConfig` (worker and clean-up off, 6.16).
- **Shared:** `api/notifications.ts`, `api/hooks/notifications.ts` (+ test), `format/notifications.ts` (+ test), `format/formatCases.test.ts`, `test-fixtures/format-cases.json`, `constants` (`NOTIFICATION_CATEGORIES`), `auth/menu.ts` (`menu.notifications`), `i18n/locales/{en,hi,mr}.json` (`notifications.*`, `notificationCategory.*`, error texts), `api/openapi.json` + `schema.d.ts` (sync).
- **Web:** `components/notifications/NotificationBell.tsx`, `InboxScreen.tsx`, `InboxItemScreen.tsx` (+ 3 tests, test data), `components/layout/AppShell.tsx` (bell), `app/(app)/notifications/page.tsx`, `[id]/page.tsx`.
- **Mobile:** `components/notifications/InboxScreen.tsx`, `InboxItemScreen.tsx` (+ 2 tests), `components/home/HomeScreen.tsx` (unread count), `app/(app)/notifications/index.tsx`, `[id].tsx`.
- **Docs:** `docs/decisions/ADR-007-data-access-guards.md` (one line: `DeliveryWorker` `runAs`), `docs/FEATURE_REGISTRY.md`, `docs/PROJECT_PLAN.md` (F-010 row), this file, `HANDOFF.md`.

## 3. Reuse
- **Reused:** `BaseEntity`/`HspRepository`, `SocietyContext.runAs` (worker, as `BillingAutoRunJob`), the RLS binding of `JdbcClient` inside a transaction, `AuditLog.currentActor`, `TextRules` (extended, same fixture `safe-text.json`), `InrFormat`, `BusinessTime`, `PageQuery` + `@PagingParameters`, `NotFoundException`, `CurrentUser`, `AbstractPermissionMatrixIT`, `AbstractIntegrationTest`, `OwnerJdbc`, `TestLogin`, `FlatApi`, `MutableClock`, `OutputCaptureExtension`; shared `formatDate`/`formatTime`/`formatDateOnly`/`formatInr`, `useListState`, `COMMITTEE_ROLES` (existing in `api/people.ts`, not duplicated); web `ListPage`, `FilterBar`/`SelectFilter`, `FormAlert`, `Badge`, `Card`, `RequirePermission`; mobile `ListScreen`, `ChoiceFilter`, `AppScreen`, `Button`, `FormAlert`. Pattern copies: `RecordingLoginCodeSender` → `RecordingSender` (test), `BillingAutoRunJob` → worker loop and clean-up job.
- **New reusable components (registry updated? yes):** new section "F-010 notification service (slice A)" in `docs/FEATURE_REGISTRY.md` (17 rows) and the planned `NotificationService` row replaced.

## 4. How to run and test locally
```
# backend (Docker for Testcontainers); use the installed Maven (the wrapper cannot write ~/.m2/wrapper in this sandbox)
cd backend
mvn -q verify                                                     # everything
mvn -q -Dtest=NoTest -Dit.test='Notification*IT,DeliveryWorker*IT,SlowProviderIT,InboxIT,RecipientFinderIT' \
    -Dsurefire.failIfNoSpecifiedTests=false -Dfailsafe.failIfNoSpecifiedTests=false verify    # slice A only
mvn -q -Dtest='TemplateCatalogueTest,TemplateRendererTest,SafeMessageTextTest,PushTextTest,FormatCasesTest,I18nTranslationsTest' verify

# front-end
pnpm test          # shared (vitest), mobile (jest-expo), web (vitest)
pnpm lint && pnpm typecheck && pnpm format:check
pnpm api:sync      # after a backend API change
```
**Test data:** the integration tests make their own societies and people (`NotificationWorld`, `TestLogin`). The worker is off in tests; after a request commits, call `NotificationTestSupport.process(society)` (or `expandOnly` / `sendOnly`). The test-only types `TEST_NOTICE` (in-app, push, e-mail; Placeholders of every kind), `TEST_INBOX_ONLY`, `TEST_BROKEN`, `TEST_TENANT_SWITCH`, `TEST_AUDIENCE` live in `src/test/.../NotificationTestTypes.java` with Templates in `src/test/resources/notifications-test*.properties` (profile `test` only). PUSH and EMAIL are sent by the test-only `RecordingSender` beans (`recordingPushSender`, `recordingEmailSender`: scripted answers, delay, "not set up", unreachable members, exceptions).

**Running the app by hand:** there is no real sender in slice A, so PUSH and EMAIL Deliveries are `SKIPPED NOT_SET_UP`, the inbox works. No production feature requests a notification yet (the money types and hooks are slice E); the only way to see items in a running app before slice D/E is a request from a test or an SQL insert of a `notification_request` row for `TEST_NOTIFICATION`.

## 5. Build and test results (2026-12-21, one full run per suite after slice A; the backend suite ran three times: the first run failed on the production-profile contexts (6.12), the second on the worker of a cached production context (6.16), the third (after both fixes) is the one in the table)
| Suite | Run | Passed | Failed |
|---|---|---|---|
| Backend unit (surefire, 3rd full run) | 514 | 514 | 0 |
| Backend integration (failsafe, Testcontainers PostgreSQL 16, 3rd full run) | 849 | 848 (+1 skipped: `PeopleTesterIT` BUG-5 of F-003, already `@Disabled` on the main branch) | 0 |
| Shared `vitest` (43 files) | 456 | 456 | 0 |
| Web `vitest` (47 files) | 270 | 270 | 0 |
| Mobile `jest-expo` (27 suites) | 190 | 190 | 0 |
| `pnpm lint` | — | clean | 0 |
| `pnpm typecheck` (shared, web, mobile) | — | clean | 0 |
| `pnpm format:check` | — | clean | 0 |

### 5.1 CI
| Commit | Run | Result |
|---|---|---|
| `51cb3ad` T-A8 | 50735355245 | failure (the production-profile contexts, fixed in `08fca03`, 6.12) |
| `08fca03` fixes + registry | 50737228043 | **success** (7 min 52 s) |
| last commit (`ProductionLikeConfig` 6.16, these notes, plan, handoff) | see `gh run list --branch feature/F-010-notification-service` | reported in the developer's final report; the tester checks it before starting |

Runs 50734159616 (T-A6) and 50734880827 (T-A7) were cancelled by the next push (concurrency group).

New slice A tests: backend 11 integration classes (43 tests) and 5 unit classes (82 tests incl. the 52 cases of `safe-text.json` and 14 format cases), plus the extended guard, RLS and translation tests; shared 3 files (13 + 3 + 2 tests); web 3 files (10 tests); mobile 2 files (7 tests).

## 6. Deviations from the design (and why)
1. **api enums in T-A1.** `Channel`, `Priority`, `DeliveryStatus`, `DeliveryReason` were made with the entities (they need them), not in T-A2.
2. **Template key fallback.** Besides the per-Channel keys of design 5.5, a type may give one `notification.<TYPE>.title`, `.body` or `.body.lines` for all its Channels (fewer duplicate texts); the e-mail subject is always its own key. Lookup order: Channel key, Channel `.body.lines`, type `.body`, type `.body.lines` (title: Channel key, type `.title`).
3. **Test Templates through a setting.** `hsp.notification.template-bundles` (default `notifications`) lets the test profile add `notifications-test`; the test types are `@Profile("test")` so the production-profile tests start without them.
4. **`ChannelSender` SPI shape** (the design only names it): `channel()`, `isSetUp()`, `unreachable(memberId)` (gives `NO_DEVICE` / `NO_CONFIRMED_EMAIL` at creation), `send(OutgoingMessage) → SendResult(Outcome, reason)`. `OutgoingMessage` carries ids and the stored texts only, never an address or a token. A sender that throws counts as permanent `PROVIDER_ERROR` (never retried, so nothing is sent twice); no answer within `hsp.notification.send-wait` (30 s) counts as `FAILED INTERRUPTED` for the same reason (R-1).
5. **Worker loop.** `NotificationWorker` runs one daemon thread that waits on the wake semaphore for at most `poll-interval` (5 s) instead of `@Scheduled(fixedDelay)` plus a semaphore: same behaviour, one place.
6. **`NotificationDispatcher` and secret Values moved to T-B2.** Their only user is the e-mail code (design 5.11). In slice A `requestNow` refuses types with `transientValues` (`UnsupportedOperationException`, "T-B2"); `request`/`requestAll` already refuse them. `DeliveryWorker.sendNow(notificationId)` and `NotificationStore.claimDeliveriesOf` (needed by T-B2 and T-D3) are built and used in a test.
7. **`DeliveryWorker` also uses `SocietyContext.runAs`**: the 4 sender threads run with the society of the claimed Deliveries (outside a transaction), so a sender can read its society's data (phones in slice C). Added to `GuardRails.SOCIETY_CONTEXT_ALLOWED` and one line in the ADR-007 amendment table.
8. **Quiet hours (`HELD`)** are not in `ChannelPlanner` yet: T-C4 (slice C) per the task table. The claim already takes `HELD` rows.
9. **Test class names.** Expansion tests (AC-1.1, 1.3, 1.4) are in `NotificationProcessingIT` (design: `NotificationRequestIT`, which keeps the request-level tests); the inbox permission rows are in `NotificationPermissionMatrixIT extends AbstractPermissionMatrixIT` (as `FlatPermissionMatrixIT`), not in `PermissionMatrixIT`; `ValueFormatterTest` is covered by `FormatCasesTest` + `TemplateRendererTest`; the AC-3.5 warning test is `NotificationProcessingIT.unsafeValueIsCleanedWithOneWarningWithoutTheText` (the warning is written by the processor, not by `SafeMessageText`).
10. **DTO name.** The list item record is `InboxItemListItem` with `@Schema(name = "InboxItem")` because the entity is `InboxItem`; the API contract name is as designed.
11. **Web header.** The bell (with the count) stands in the header instead of a plain "Notifications" menu link; the menu entry `menu.notifications` exists in the shared menu and shows on the home screens of both apps.
12. **Missed in T-A1, fixed after the first full run:** `PlatformTablesRlsIT` has a closed list of `hsp_rls` functions; the 4 V18 functions were added there (each now also checked for owner, `SECURITY DEFINER`, fixed search path and app `EXECUTE`). Extension, nothing loosened.
13. **Read times** are cut to microseconds before they are returned (`markRead`), so N4 gives the same `readAt` every time (the database keeps microseconds).
14. **`ReminderWordingParityTest`** is left for T-E3 as designed; the four `reminder.*` texts in `notifications*.properties` are copied from the F-005 locale texts.
15. **Hindi and Marathi** texts of the new Templates and UI keys are drafts (Q11). `hsp.notification.approved-languages` defaults to `en`; the test profile approves all three.
16. **Production-profile test contexts run without the notification worker.** The second full run failed once in `DeliveryWorkerTwoServersIT` (600 of 1,000 Notifications): the cached `@ProductionLikeConfig` context (profile `prod`, worker on by default, no test types) ran its own worker loop on the shared test database and failed the test requests as `UNKNOWN_TYPE`. `ProductionLikeConfig` now sets `hsp.notification.worker-enabled=false` and `cleanup-enabled=false` (test set-up only; the production default stays on). Production behaviour is unchanged: a server that does not know a type fails the request with `UNKNOWN_TYPE` (my choice; the design does not say what happens to an unknown type). For a rolling deployment it means a request of a new type must not be picked up by an old server, see limitations.

## 7. Known limitations
- No real sender yet (slices B, C): outside tests, PUSH and EMAIL Deliveries are `SKIPPED NOT_SET_UP`; only the inbox delivers.
- No feature requests notifications yet (slice E hooks); the dues reminder buttons of F-005 are unchanged.
- `NotificationSourceAccess` has no implementation yet (billing's comes with T-E1), so every Source shows "no longer available" until then.
- The Category filter of the inbox lists the Phase 1 Categories from `NOTIFICATION_CATEGORIES` (committee alerts only for committee roles); the per-role list from settings (N6) comes with slice D.
- During a rolling deployment an old server that does not yet know a new type fails its requests (`UNKNOWN_TYPE`); deploy new types with all servers updated, or (later) let an unknown type stay `PENDING`. Not a slice A issue (no production types are requested yet); noted for the Manager.
- Screens were checked by component tests only, not in a browser at 390 px / 1280 px (self-check 5).

## 8. Self-verification
### 8.1 Slice A acceptance criteria (design section 14, rows with a T-A task)
| ID | Status | Evidence |
|---|---|---|
| AC-1.1 one Notification per Recipient after the commit | ✅ | `NotificationProcessingIT.oneNotificationPerRecipientWithInboxAndDeliveries`, `theWorkerRoundFindsTheSocietyWithWork` |
| AC-1.2 rollback leaves nothing | ✅ | `NotificationRequestIT.rolledBackChangeLeavesNoRequest`, `NotificationProcessingIT.requestNowRolledBackLeavesNothing`, `requestOutsideATransactionIsRefused` |
| AC-1.3 same key = one request, one Notification each | ✅ | `NotificationRequestIT.sameKeyTwiceIsOneRequestAndTheCallerGoesOn`, `NotificationProcessingIT.sameKeyTwiceGivesOneNotificationEach`, `requestNowAnswersTheRecipientsAndTheSameKeyTheSameAnswer`, `DeliveryWorkerTwoServersIT` |
| AC-1.4 Template error fails only the request, log type + Source | ✅ | `NotificationProcessingIT.brokenTemplateKeepsFeatureChangeAndLogsTypeAndSource` |
| AC-1.5 Active members, current links, each once | ✅ | `RecipientFinderIT` (5 tests) |
| AC-2.1 every Channel has a Template in 3 languages, start check | ✅ | `TemplateCatalogueTest.theRealTypesHaveEveryChannelInThreeLanguages`, `aChannelWithoutTemplateStopsTheStart` (money types: their Templates are in the bundles, their definitions come with T-E1) |
| AC-2.2 Recipient's language, else English, never a key | ✅ | `TemplateRendererTest.recipientLanguageElseEnglishNeverAKey`, `TemplateCatalogueTest.anUnapprovedLanguageAndAMissingTextGiveEnglish` |
| AC-2.3 money and dates as on the screens | ✅ | `FormatCasesTest` + `formatCases.test.ts` (shared `format-cases.json`), `TemplateRendererTest.everyChannelGetsItsTextWithFormattedValues` |
| AC-2.4 Placeholder without Value / unknown Placeholder | ✅ | `TemplateRendererTest.placeholderWithoutValueIsATemplateError`, `TemplateCatalogueTest.aPlaceholderTheTypeDoesNotListStopsTheStart`, `NotificationRequestIT.programmingErrorsAreRefusedBeforeAnythingIsWritten` |
| AC-2.5 push 65 / 240, cut at a word | ✅ | `PushTextTest` (3), `TemplateRendererTest.longPushTextsAreCut` |
| AC-2.6 hi/mr keys and Placeholders equal | ✅ | `I18nTranslationsTest` (now 8 cases incl. `notifications`), `translations.test.ts` |
| AC-3.1 control/format characters removed, Devanagari joiner kept | ✅ | `SafeMessageTextTest` (52 cases); NUL in `request` and `requestAll` (BUG-1 rework): `NotificationTesterIT.nulInAValueMustNotBreakTheCallersTransaction`, `nulInABatchIsStoredAndEveryWrittenTextIsSafe` |
| AC-3.2 line breaks only in multi-line bodies | ✅ | `SafeMessageTextTest.lineBreaksOnlyInMultiLineBodies`, `TemplateRendererTest.unsafeValuesAreCleanedAndNamedOnce` |
| AC-3.5 one warning, no text | ✅ | `NotificationProcessingIT.unsafeValueIsCleanedWithOneWarningWithoutTheText` |
| AC-3.6 every case of `safe-text.json` | ✅ | `SafeMessageTextTest.theResultIsAlwaysSafeText` |
| AC-4.1 inbox newest first, 20 a page | ✅ | `InboxIT.newestFirstTwentyPerPage`; web and mobile `InboxScreen.test.tsx` |
| AC-4.2 unread count, 99+, every minute | ✅ | `InboxIT.newestFirstTwentyPerPage` (N2); `NotificationBell.test.tsx`; mobile `InboxScreen.test.tsx` (home count); `notifications.test.tsx` (`refetchInterval` 60 000, on focus) |
| AC-4.3 opening marks read once | ✅ | `InboxIT.openingMarksRead`; web/mobile `InboxItemScreen.test.tsx` |
| AC-4.4 mark all as read | ✅ | `InboxIT.markAllRead`; web/mobile `InboxScreen.test.tsx` |
| AC-4.5 unread only and Category filters | ✅ | `InboxIT.unreadOnlyAndCategory`; web/mobile `InboxScreen.test.tsx` |
| AC-4.6 "Open" only while available | ⚠️ | API + screens: `InboxIT.aSourceWithoutAccessIsNotAvailable`, `InboxItemScreen.test.tsx` (both apps). The billing `NotificationSourceAccess` is T-E1 (`InboxSourceIT`) |
| AC-4.7 items of an ended link hidden | ✅ | `InboxIT.itemsOfAnEndedLinkAreHidden` |
| AC-4.8 another person's item 404, also for the committee and another society | ✅ | `InboxIT.anotherPersonsItemIsNotFoundAlsoForTheCommittee`, `NotificationIsolationIT.theWorkerOfOneSocietyNeverTouchesAnother` |
| AC-4.9 empty inbox text | ✅ | web/mobile `InboxScreen.test.tsx` ("No notifications yet.") |
| AC-4.10 inbox 12 months | ✅ | `NotificationRetentionIT.inboxAfterTwelveMonths` |
| AC-8.1 statuses and reasons | ✅ | `DeliveryWorkerIT.statusesAndReasons` (Sent, Not set up, Off by you, No confirmed e-mail, No phone, Person no longer active) |
| AC-8.2 retries 1/5/30, Failed after the 4th | ✅ | `DeliveryWorkerIT.retriesAfter1_5_30ThenFailed` |
| AC-8.3 permanent failure, no retry | ✅ | `DeliveryWorkerIT.permanentFailureNoRetry` (provider-specific mapping: T-C2, T-B1) |
| AC-8.4 restart: Queued go out, interrupted never | ✅ | `DeliveryWorkerIT.afterRestartQueuedGoOutInterruptedNever` |
| AC-8.5 two servers, each Delivery once | ✅ | `DeliveryWorkerTwoServersIT.twoWorkersSendEveryDeliveryExactlyOnce` (1,000 requests, 500 push Deliveries, two concurrent workers) |
| AC-8.6 slow provider does not slow the feature; 4 at once | ⚠️ | `SlowProviderIT.featureNotSlowerWithStuckProviderAndSendsInParallel`; the 10 s connect/read limits are the real senders' (T-B1, T-C2) |
| AC-8.7 attempt rows without text, address, token | ✅ | `DeliveryWorkerIT.attemptHasNoTextAddressOrToken` |
| AC-8.8 inbox independent of push and e-mail | ✅ | `DeliveryWorkerIT.inboxStaysWhenBothFail` |
| AC-13.5 log 90 days | ✅ | `NotificationRetentionIT.logAfterNinetyDays` |
| AC-18.1 every endpoint role-checked | ✅ (slice A endpoints) | `NotificationPermissionMatrixIT` (6 roles, unions, no login, invited admin), `RolePermissionsTest.notificationPermissionsFollowTheF010Table`; `NotificationSecurityIT` is T-D* |
| AC-18.2 RLS on every table | ✅ | `RlsInventoryIT` (V18 tables added), `PlatformTablesRlsIT` (+4 functions), `NotificationIsolationIT.everyTableShowsOnlyTheBoundSociety` (7 tables; e-mail code and phone tables get rows in B, C) |
| AC-18.3 no name, address, text in logs | ✅ | `NotificationLogContentIT.aFullRunLogsNoNameAddressTextOrValue` |
| AC-18.4 retention | ✅ | `NotificationRetentionIT` (2) |

Summary: **36 ✅, 2 ⚠️ (AC-4.6, AC-8.6: the rest belongs to later slices by design), 0 ❌.** All other ACs of `01-requirements.md` belong to slices B to E and are **not started**.

### 8.2 Tasks
T-A1 to T-A8: ✅ (table in 1). T-B1 to T-END: not started.

### 8.3 Developer self-check list
1. **Every viewer.** Inbox: owner, tenant (`NotificationProcessingIT`), person of an ended link (`InboxIT.itemsOfAnEndedLinkAreHidden`), another person of the same society, the committee (admin, treasurer) and another society (`InboxIT.anotherPersonsItemIsNotFoundAlsoForTheCommittee`); Recipients: deactivated, invited, other society, owner-and-tenant, tenant switch (`RecipientFinderIT`). Money texts (owner "since", tenant amounts, family) are slice E (BR-5, BR-6, trap 4): no money type exists yet.
2. **Trap list (design 9.3).** 1 one insert in the caller's transaction: `NotificationRequestIT`, `SlowProviderIT`; 2 MANDATORY: `requestOutsideATransactionIsRefused`; 3 conflict target: `NotificationStore.INSERT`, `sameKeyInAnotherSocietyIsAnotherRequest`; 4 tenant amounts: slice E; 5 ports only: `GuardRails` `NOTIFICATION_DOES_NOT_USE_BILLING`, `ONLY_THE_NOTIFICATION_API_IS_USED`, `ArchitectureRulesTest`; 6 `runAs` outside a transaction: `SOCIETY_CONTEXT_ALLOWED` + `SocietyContext.runAs` check; 7 interrupted never retried: `afterRestartQueuedGoOutInterruptedNever`; 8 secrets never stored: `theStoredRowHasTheRuleAndTheValues`, secret types refused until T-B2; 9 push token: slice C; 10 quiet hours with the clock: slice C; 11 bill run in quiet hours: slice C/E; 12 lock order: slice E; 13 UTF-8 bundles read by `TemplateCatalogue`: `I18nTranslationsTest`, `TemplateRendererTest` (Hindi); 14 Expo Go: slice C; 15 F-004/F-005 tests not weakened: see 6.
3. **Refinements and deviations** (section 6) checked against the permission table (7.1) and the security section: none widens access; 6.4 and 6.7 are recorded (ADR-007 line).
4. **Inputs.** Hostile Values: control, format, bidi characters, line breaks in one-line fields, `$1`, `{flat}`, backslashes in Values (`TemplateRendererTest.aTemplateTextIsNeverReadAsAPatternOfItsValue`); amounts `-0`, `00012.30`, lakh grouping (`format-cases.json`); bad filter values (`?category=bad%20one`, `?sort=`) → 400 (`InboxIT`); unknown type, unknown Placeholder, bad key (`NotificationRequestIT`).
5. **Screens.** ⚠️ Component tests in en only; not opened in a browser at 390 px / 1280 px or in hi/mr. Left for the tester (section "Instructions" in HANDOFF).
6. **Nothing weakened.** No test deleted, disabled or loosened. Extended on purpose: `RolePermissionsTest` (exact sets incl. the 5 new permissions), `I18nTranslationsTest` (also `notifications`; `.lines` keys must equal English and are not counted as text), `PlatformTablesRlsIT` (+4 functions, count 11 → 15), `RlsInventoryIT`, `HealthAndFlywayIT`, `GuardRails` lists.
7. **Clean push.** `pnpm format:check` and `pnpm lint` clean; CI run: see 5.1.

## 9. Rework log (if sent back)
| Defect ID | Fix | Test proving the fix |
|---|---|---|
| BUG-1 (Major, AC-3.1) | `RequestCodec.storable`: a NUL in a text or multi-line Value is stored as U+0001 (JSON-safe) so PostgreSQL accepts the jsonb `placeholder_values` and the caller's transaction goes on; the Safe message text rule (`TextRules.neutralise` in `SafeMessageText`) removes it when the text is rendered, with the AC-3.5 warning (cleaning at render time stays, D-5). Other columns checked: request key, type, source kind are pattern-checked (`NotificationRequest.KEY`, `Source.KIND`, catalogue codes), Recipient rule is UUIDs and enums, `notification`, `inbox_item`, `delivery` title and body are rendered (cleaned) text, delivery attempt and Delivery `reason` are enums (no provider error text is stored), `address_masked` is derived from a confirmed e-mail address | `NotificationTesterIT.nulInAValueMustNotBreakTheCallersTransaction` (switched on), `nulInABatchIsStoredAndEveryWrittenTextIsSafe` (new: `requestAll`, multi-line, every written text column safe), `hostileValuesAreSafeInEveryChannelText` (NUL cases of safe-text.json now included, 45 inputs) |
