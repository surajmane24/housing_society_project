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
| AC-8.6 slow provider does not slow the feature; 4 at once | ⚠️ | `SlowProviderIT.featureNotSlowerWithStuckProviderAndSendsInParallel`; the 10 s connect/read limits are the real senders' (T-B1, T-C2). Rework round 3 (BUG-2): the worker's wait counts per Delivery from its own start; `DeliveryWorkerWaitTesterIT` (on), `DeliveryWorkerWaitIT` (2), `DeliveryWorkerRequeueIT` (2) |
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
| BUG-2 (Major, AC-8.2, 8.6; round 3) | `DeliveryWorker.send`: each provider call is a `SendTask` with one state (waiting, started, withdrawn) so a call starts at most once and only before the batch's start limit (`lease - 2 x send-wait`: 60 s with the defaults); the wait (`send-wait`, 30 s) counts from the call's **own** start. Started without an answer in time: Failed `INTERRUPTED`, never retried (R-1 unchanged). Never started: `NotificationStore.requeueNotStarted` puts it back (lease freed only while this server still holds it, `attempt_count - 1`, the open attempt soft-deleted: it never happened; status and `next_attempt_at` unchanged), so a later round or another server claims it with `SKIP LOCKED` and sends it once. A round that re-queued stops (`sendDue`), so a busy pool is not spun. On a server stop (interrupt) the calls not started are withdrawn and re-queued; started ones keep the lease rule. `interruptExpired` ignores soft-deleted attempts | `DeliveryWorkerWaitTesterIT` (switched on: 12 x 1.5 s, wait 2 s, 4 threads, 0 INTERRUPTED); `DeliveryWorkerWaitIT.aSlowProviderGetsTwelvePushesSentOnceEach` (all 12 Sent, 1 call and 1 ACCEPTED attempt each), `aHangingCallCostsOnlyItsOwnDeliveryAndIsNeverRetried` (8 pushes, one hangs: it is Failed INTERRUPTED, the 7 others Sent, every call count 1, also after two more rounds); `DeliveryWorkerRequeueIT` (1 thread, lease 6 s, wait 2 s) `callsThatNeverStartedGoBackToTheQueueAndAreSentOnceLater` (round 1: the not-started ones are Queued, lease free, attempt count 0, no live attempt, never called; then all 4 Sent once), `twoServersWithRequeuedDeliveriesSendEachOnce` (two workers, 6 pushes: each Sent once, 6 ACCEPTED attempts). Unchanged and green: `DeliveryWorkerIT` (6), `DeliveryWorkerTwoServersIT`, `SlowProviderIT`, `NotificationTesterIT` (12), `EmailCodeDispatchIT` |
| BUG-3 (Major, AC-6.1 to 6.3; round 3) | The 14 `emailConfirm` texts of `hi.json` and `mr.json` were double-encoded and partly lost (bytes 0x81, 0x8D ... drop out in Windows-1252), so they were rewritten, not decoded: drafts for the product owner in the wording of the existing hi/mr texts ("पुष्टि" / "खात्री", "कोड भेजें" / "कोड पाठवा", Western digits as elsewhere). Every other F-010 text checked: all locale files and `messages*.properties`, `notifications*.properties` are clean (search for `Ã.`, `à¤`, `à¥`, `â€`, `Â`) | `textEncoding.tester.test.ts` switched on and widened (developer note in its header): every `locales/*.json` found on disk (every key), every backend `*.properties` (every line), the pattern proven on the BUG-3 text, the 14 hi/mr texts must be Devanagari |
| BUG-4 (Minor, AC-13.1 at 390 px; round 3) | `NotificationLogScreen`: on small screens the time is the only column; type (the link), flat, Recipient (with its label) and Channels are `stackOnSmall` lines under it, the pattern of the other lists. `DataTable` (generic): a stacked line always wraps (`whitespace-normal [overflow-wrap:anywhere]`), also inside a first cell that keeps its own value in one piece | `NotificationLogScreen.test` "BUG-4: on a phone ..." (header classes, the 4 stacked lines with the link and "Recipient: Asha Rao"). Adapted (not loosened): the first test looks the name up with `findAllByText` because it is now in the DOM twice (column and stacked line, one hidden by CSS), as the same test already does for the flat |
| BUG-5 (Minor, layout at 1280 px; round 3) | `NotificationSettingsSection`: every row is the same line (name left, switches right); the locked reason ("Needed for your account") is a line below the Account row instead of a third flex item | `NotificationSettingsSection.test` "BUG-5: every row has the same layout ..." |
| Flaky test (found in the BUG-2 run) | `TestNotificationIT.fourthInAnHourRefused` compared `retryAt` (microseconds, from the database) with a clock value with 100 ns digits (Windows): lower bound now in microseconds; the upper bound and every other check unchanged | the same test |
| BUG-7 (Major, AC-1.6 on CI; B-047 trigger; 2026-12-22) | Measured first (section 14.2): rendering was 0.7 of 33 s; the money audience did two queries per request (18 s) and the candidate link query was a join planned on fresh statistics (1 to 8 s per batch until autovacuum ran: the CI spread). Now: render once per distinct (language, Values) of a request; `NotificationAudience.refineAll` (one bills, payments and links read per batch); link reads from the link table alone. Same rows | `RenderOnceIT`, `FlatLinkRowsIT` (both green on old and new code), `ExpansionRowsIT` unchanged, `NotificationTimingTesterIT` alone 12.0 s, CI 4.3 s (section 14) |

### 9.1 Rework round 3 (slices B to D, 2026-12-21): results and self-check
Commits: `2323e3b` BUG-2, `23c3237` flaky-test precision fix, `5335dfb` BUG-3, `9595983` BUG-4, `8bb8c17` BUG-5, then this notes commit.

| Check | Result |
|---|---|
| Affected tests per bug | BUG-2: `GuardRail*Test` (98) + `DeliveryWorker*IT`, `SlowProviderIT`, `NotificationTesterIT`, `EmailCodeDispatchIT`, `TestNotificationIT`, `NotificationRetentionIT` (37 IT; the one failure was the clock-precision flake, fixed in `23c3237`). BUG-3: shared `i18n` 29 passed. BUG-4/5: web `components/notifications` + `components/list` 33 passed |
| Backend `mvn -q verify` (one full run on `8bb8c17`) | unit 612 run, 0 failed; IT 964 run, 0 failed, 1 skipped (the old `PeopleTesterIT` skip of F-003); `DeliveryWorkerWaitTesterIT` now runs and passes |
| `pnpm test` | shared 486, mobile 214 (31 suites), web 298: all passed (the first web run ended with an EPERM on `web/coverage/.tmp` after all tests had passed, a Windows file lock; rerun of web clean) |
| `pnpm typecheck`, `pnpm lint`, `pnpm format:check` | clean |
| Browser (BUG-4, BUG-5) | `tester-f010-bd.spec.ts` 4 of 4 on a new database `hsp_f010_dev4` (jar as `hsp_app`, `next start`): every page fits 390 px in en/hi/mr. Screenshots kept in `screenshots-dev/S-F010bd-rework-*` (log en/hi 390, log en/mr 1280, profile en/hi 390, profile mr 1280, profile with test message en 1280); the tester's `screenshots-qa` were restored unchanged. Servers stopped by PID (backend 25972, web 13716), the database dropped |
| CI | run `50787778569` on `8bb8c17` (see HANDOFF for the result and the run of the notes commit) |

Self-check list (developer agent):
1. **Every viewer.** No visibility rule changed. BUG-2 is worker-internal (no API); BUG-3 changes texts only; BUG-4 shows the same row fields in another layout (the log stays Admin/Treasurer only, `NotificationLogIT` unchanged); BUG-5 layout only.
2. **Trap list.** R-1 (never send twice): a call that started is never re-queued (one state per call, `compareAndSet`), re-queue only while the lease is still held (`claimed_until = :lease`), `DeliveryWorkerRequeueIT.twoServersWithRequeuedDeliveriesSendEachOnce`; AC-8.5 two servers: `DeliveryWorkerTwoServersIT` unchanged and green; AC-8.4 lease expiry: `DeliveryWorkerIT`, `NotificationTesterIT` lease tests green.
3. **Deviations** (checked against the security section; none widens access): (a) the start limit of a batch is `lease - 2 x send-wait` (60 s with the defaults) so a started call always has its full wait and the result is written before the lease runs out; (b) the open attempt of a re-queued Delivery is soft-deleted (the app role has no DELETE on `delivery_attempt`; the log reads attempts through the entity, which hides deleted rows); `attempt_count` goes back by one so the retry ladder (1/5/30 min, at most 4) is not used up by waiting for a thread; (c) a round that re-queued ends `sendDue` (the worker's next round takes them); (d) `DataTable` stacked lines now always wrap (generic, registry updated).
4. **Inputs.** Not touched by these fixes (no new input).
5. **Screens.** Log and profile at 390 and 1280 px in en, hi, mr (e2e above). The hi/mr `emailConfirm` texts read correctly in the screenshot ("ई-मेल की पुष्टि", "पुष्टि हो गई"); they are drafts for the product owner (Q11).
6. **Nothing weakened.** Tester tests switched on (`DeliveryWorkerWaitTesterIT`, `textEncoding.tester.test.ts`; the latter widened). Two adaptations with a reason: `NotificationLogScreen.test` first test uses `findAllByText` for the name (it is in the DOM twice now, one copy hidden by CSS); `TestNotificationIT.fourthInAnHourRefused` lower bound in microseconds (the database keeps microseconds; the check is as strict as before). `RecordingSender` got a `hangOnce` switch (test only).
7. **Clean push.** format:check and lint clean; CI in HANDOFF.

Unsure: the start limit (`lease - 2 x send-wait`) is my choice; the design only says "lease 2 minutes, a call at most 10 s". The hi/mr texts are drafts.

## 10. Slices B, C and D (built in parallel, merged 2026-12-21)

Built in parallel on the sub-branches `feature/F-010-notification-service-slice-b`, `-slice-c` and `-slice-d` (Manager review slice A, section 4f: one-time exception). Merged one at a time with merge commits by the main session (B: ca10364, C: 8ee3d97, D: this merge). Conflicts were additive (settings keys, guard lists, exports, test templates, two Java methods); `openapi.json` and `schema.d.ts` were regenerated with `pnpm api:sync` after each merge. Fixed at merge: slice B had added a second top-level `hsp:` key to `application-dev.yml` (folded into the existing block). Test setup fix 480ee18: the test PostgreSQL allows 300 connections (CI hit SQLSTATE 53300). The notes of each slice follow unchanged, with headings moved two levels down.

### 10.B Slice B

### F-010 slice B (e-mail) — developer notes

Branch `feature/F-010-notification-service-slice-b` (from `feature/F-010-notification-service` at 458263d). Developer: Claude Opus 5.5, 2026-12-21. The main session merges this file into `03-dev-notes.md`.

#### 1. Tasks
| Task | Status | Commit |
|---|---|---|
| T-B1 e-mail sender, composer, error mapping, daily cap, set-up line, strict-profile guard | ✅ | 8d6c2b5 |
| T-B2 e-mail confirmation code (N8, N9), `Person.emailConfirmedAt`, dispatcher for secret Values, `MeDto.emailConfirmed` | ✅ | c544ee0 |
| T-B3 confirmation section in the profile (web + mobile), shared api, hooks, zod rule, en/hi/mr texts, OpenAPI sync | ✅ | 18b888b |
| T-B4 Mailpit end-to-end IT, README e-mail settings, `.env.example`, registry | ✅ | 06ed051, 4e64c27 |

#### 2. Files
Backend: `notification/email/{EmailSender,EmailComposer,EmailErrors}`, `store/EmailStore`, `config/{NotificationEmailProperties,ChannelSetup,NotificationChannelGuard}`, `delivery/NotificationDispatcher`, `service/EmailConfirmationService`, `controller/MyEmailConfirmationController`, `repository/EmailConfirmationRepository`, 3 DTOs, `people/entity/Person`, `people/service/{NotificationContacts,ProfileService}`, `people/dto/MeDto`, pom (`angus-mail` compile scope), yml files, `notifications*.properties` (footer lines).
Web: `components/profile/EmailConfirmSection.tsx` (+test), `ProfileScreen.tsx`. Mobile: same. Shared: `api/emailConfirmation.ts`, `api/hooks/emailConfirmation.ts`, `validation/emailConfirmation.ts` (+test), locales en/hi/mr, `openapi.json`, `schema.d.ts`.

**Shared with other slices (merge planning, all small and append-only or one hook):** `ChannelSender.java` (two default methods), `ChannelSenders.java` (`statusOf`), `DeliveryWorker.java` (one `skipBeforeSend` call, `finish` package-private), `DefaultNotificationService.java` (transient branch + constructor takes `NotificationDispatcher`), `NotificationTypeDefinition.java` (flag), `RecipientFinder.java` (`emailUsable`), `F010NotificationTypes.java`, `application*.yml`, `notifications*.properties`, locales, `openapi.json`/`schema.d.ts` (regenerate after merge: `mvn -o -Dit.test=OpenApiSpecExportIT verify`, `pnpm --filter @hsp/shared gen:api`), `api/index.ts`, `validation/index.ts`, `GuardRails.java` (EmailStore allowed), `NotificationTestSupport.java` (recording sender gated on property), `MeDto`/`ME` test constants, `ProfileScreen` (web + mobile), `docs/FEATURE_REGISTRY.md`, README, `.env.example`.

#### 3. Run it
Local: `pnpm infra:up` (Mailpit at http://localhost:8025), `HSP_MAIL_ENABLED=true`, `HSP_MAIL_FROM=no-reply@hsp.local` (set in the `local` and `dev` profiles). Profile screen: "Confirm your e-mail" section. Tests: `mvn -o -Dtest=Email*Test,ChannelSetupTest,PersonEmailTest -Dit.test='Email*IT,NotificationMailpitIT,NotificationChannelsStartIT' -Dsurefire.failIfNoSpecifiedTests=false verify`.

#### 4. AC table (slice B)
| AC | Status | Evidence |
|---|---|---|
| 3.3, 3.4 (secret Values never stored, code only in memory) | ✅ | `EmailCodeDispatchIT` (5), `EmailConfirmationIT` (searches every table and the log for the code) |
| 5.1 text + HTML, language of the person | ✅ | `EmailDeliveryIT.textAndHtmlInRecipientLanguage` (hi, en), `EmailComposerTest` |
| 5.2 only confirmed addresses | ✅ | `EmailDeliveryIT`, `EmailSenderTest`, `RecipientFinder` change |
| 5.3 reason, plain link, no tracking | ✅ | `EmailDeliveryIT` (no img/script), `EmailComposerTest` |
| 5.4 hostile text escaped, headers one line | ✅ | `EmailComposerTest`, `EmailDeliveryIT` |
| 5.5 real mail lands in Mailpit | ✅ | `NotificationMailpitIT`, `EmailDeliveryIT` |
| 5.6 no mobile number in the mail | ✅ | `EmailDeliveryIT` |
| 6.1 to 6.7 confirmation code (15 min, 5 tries, 3 per hour, HMAC only, change clears) | ✅ | `EmailConfirmationIT` (11), `PersonEmailTest` (4), web/mobile `EmailConfirmSection.test` (7 + 6). Rework round 3 (BUG-3, AC-6.1 to 6.3 in hi/mr): the 14 `emailConfirm` texts of `hi.json`/`mr.json` rewritten in UTF-8; guard `packages/shared/i18n/textEncoding.tester.test.ts` (on; every locale key and every backend `.properties` line; the 14 texts must be Devanagari) |
| 18.5 audit of the confirmation | ✅ | `EmailConfirmationIT` (audit EMAIL_CONFIRMED, no detail) |
| 18.6 daily cap, masked address in the log, no address in app log | ✅ | `EmailDeliveryIT`, `EmailSenderTest`, `EmailStore` atomic upsert |
| 19.1 settings by environment, README, `.env.example` | ✅ | README "E-mail settings (F-010)", `.env.example` |
| 19.2 channel set-up line at start | ✅ | `ChannelSetupTest`, `NotificationChannelsStartIT` |
| 19.3 strict profile refuses the local catcher | ✅ | `NotificationChannelGuardTest` (4), `NotificationChannelsStartIT` |
| 19.4 Mailpit locally | ✅ | `NotificationMailpitIT`, `MailpitSupport` |
| Never double e-mail (R-1) | ✅ | `EmailNoDoubleSendIT` (3, with `FakeSmtpServer`), `EmailErrorsTest` |

#### 5. Self-check
1. Viewers: the e-mail goes only to the member's own confirmed address; Recipients are fixed by slice A rules; the N8/N9 endpoints work on the caller's own person only (`NOTIFICATIONS_OWN`). Other flat, committee, former resident: no access (own-person endpoints).
2. Traps: no double send (`EmailNoDoubleSendIT`), secrets not stored (`EmailCodeDispatchIT`), tries committed before the error (`EmailConfirmationIT`), address change clears the confirmation (`PersonEmailTest`), strict guard (`NotificationChannelGuardTest`).
3. Deviations: see section 7.
4. Inputs: code must match `^[0-9]{6}$` (zod + Bean Validation); hostile address and text in `EmailComposerTest` / `EmailSenderTest`.
5. Screens: component tests only (servers and Playwright were forbidden for this run). **Not checked at 390/1280 px in en/hi/mr in a browser: the tester must.**
6. No test deleted or loosened. Changed: `errors.EMAIL_CODE_WRONG` text (three languages) to the AC wording.
7. Clean push: `pnpm format:check`, `pnpm lint`, `pnpm typecheck` green; CI run id in the report.

#### 6. Results
Unit: EmailErrorsTest 7, EmailComposerTest 7, NotificationChannelGuardTest 4, EmailSenderTest 8, ChannelSetupTest 1, PersonEmailTest 4. IT: EmailDeliveryIT 4, EmailNoDoubleSendIT 3, EmailConfirmationIT 11, EmailCodeDispatchIT 5, NotificationChannelsStartIT 1, NotificationMailpitIT 1. Front-end: shared 467, web 277, mobile 196 passed; lint, typecheck, format:check clean. (An earlier mobile run under heavy parallel load showed 10 suites failing; a re-run alone was 28/28 green.) Full backend `mvn -q -o verify`: see section 8.

#### 7. Deviations and limits
- `ChannelSender` got two default methods (`skipBeforeSend`, `statusText`) and `DeliveryWorker` one hook: needed for the daily cap and the start-up line; no effect on other senders.
- Mid-send timeout is a permanent TIMEOUT, not INTERRUPTED (R-1: never retry a send that may have arrived).
- N8 answers 202 even when the e-mail Channel is not set up (the Delivery is SKIPPED NOT_SET_UP); the design has no error code for it.
- `hsp.notification.limits.email-codes-per-hour` read with `@Value` (no shared limits class, to avoid clashing with slice D).
- Needs `angus-mail` at compile scope (pom).

#### 8. Full backend run
Full `mvn -q -o verify` on the slice branch: 545 unit tests, 0 failed; 885 integration tests, 0 failed, 1 skipped (the skip was already there). A first run found one real failure: `GuardRailRulesTest.societyContextChangedOnlyInTheApprovedList` (the dispatcher's send thread calls `SocietyContext.runAs`); fixed by adding `NotificationDispatcher` to the approved list in `GuardRails.java` with the same `runAs` call as `DeliveryWorker` (commit "T-B2 allow the dispatcher ..."). No guard rail was loosened for any other class.

### 10.C Slice C

### F-010 Notification service: developer notes, slice C (push)

| Item | Value |
|---|---|
| Slice | C: push (T-C1 to T-C5), built in parallel with slices B (e-mail) and D (settings, test, log) |
| Branch | `feature/F-010-notification-service-slice-c` (from `feature/F-010-notification-service` at 458263d) |
| Date | 2026-12-21 |
| Author | Developer |
| Status | Dev slice C done. Merging into `feature/F-010-notification-service` is the Manager's job, together with slices B and D |

These notes are a separate file because three slices are built at the same time. Merge them into `03-dev-notes.md` when the slices are merged. Following the parallel-work rules, `PROJECT_PLAN.md`, `HANDOFF.md` and `03-dev-notes.md` are not touched here.

#### 1. Task checklist

| Task | Status | Commit |
|---|---|---|
| T-C1 Device registration (N11, N12), release elsewhere, max 10, `SessionsEnded` event + listener | ✅ | 3489f30 |
| T-C2 `PushChannelSender`, `RecordingPushSender`, `FcmPushSender` (nimbus JWT), fake-server tests | ✅ | c9bdd03 |
| T-C4 Quiet hours (Held until 07:00 IST), Already read, 10 per hour, Urgent bypass (`TEST_URGENT`) | ✅ | d4043f2 |
| T-C5 Mobile `expo-notifications`: plugin, registration, token refresh, tap → item (login first), logout unregister, Expo Go fallback, jest mock | ✅ | 8477142 |
| T-C3 `ApnsPushSender` (cut option): **built** | ✅ | dfd6014 |
| Notes, full runs | ✅ | (this commit) |

#### 2. Files

**Backend, auth (existing, small changes)**
- `auth/event/SessionsEnded.java` (new) + `package-info.java`: `record SessionsEnded(List<UUID> sessionIds)`.
- `auth/store/SessionStore.java`: `endAllOfPerson` returns the ended ids (`returning id`).
- `auth/service/SessionService.java`: publishes `SessionsEnded` from `endSession` / `endAllSessions`; new `isOpenMobileSession(UUID)`.

**Backend, notification (new)**
- `device/DeviceRegistration`, `DeviceStore`, `DeviceRegistrationService`, `SessionsEndedListener`.
- `dto/DeviceRegistrationRequest`, `controller/MyDeviceController` (PUT/DELETE `/api/v1/me/devices/{installationId}`, `NOTIFICATIONS_OWN`, 204).
- `delivery/PushProperties`, `PushSender`, `RecordingPushSender`, `PushChannelSender`, `FcmPushSender`, `ApnsPushSender`, `PushHttp`, `PushConfiguration`, `PushChannelGuard`, `QuietHours`, `PushChecks`.

**Backend, notification (shared with other slices, changes appended or kept separate)**
- `service/ChannelPlanner.java`: a separate step `quietHoursHold(...)` at the end of `plan`. `QuietHours` is injected through a setter, so the constructor (which slice D changes) is untouched.
- `delivery/DeliveryWorker.java`: `pushChecks` setter, one `PushChecks.Round` per claimed batch, one skip block after the Active check.
- `store/NotificationStore.java`: `heldPushesAlreadyRead`, `normalPushesSentSince` (appended at the end).

**Resources**
- `application.yml`: an `hsp.notification.push` block (mode, fcm, apns) is appended under `hsp.notification`.
- `application-local.yml` and `application-dev.yml`: `push.mode: ${HSP_PUSH_MODE:recording}`.
- `application-test.yml`: `push: mode: scripted, quiet-hours-enabled: false, max-per-hour: 1000000`.
- **YAML merge risk with slice B:** all four files get keys under `hsp.notification`. When merging, keep one `notification:` key.

**Backend tests**
- New: `DeviceRegistrationIT` (11), `PushDeliveryIT` (10), `QuietHoursIT` (5), `PushTest` (meta-annotation + clock helper), `delivery/FakeHttpServer`, `FcmPushSenderTest` (10), `ApnsPushSenderTest` (10), `PushChannelSenderTest` (4), `PushChannelGuardTest` (2), `QuietHoursTest` (3).
- Changed (shared):
  - `GuardRails` (DeviceStore direct SQL; narrow-path caller).
  - `NotificationPermissionMatrixIT` (+ DELETE /me/devices).
  - `NotificationTestSupport` (the scripted PUSH sender only when mode=scripted).
  - `NotificationTestTypes` + `notifications-test.properties` (+ `TEST_URGENT`).

**Shared front-end**
- `packages/shared/api/openapi.json`, `schema.d.ts` (regenerated).
- `packages/shared/api/notifications.ts`: `registerDevice`, `unregisterDevice` (appended).
- `packages/shared/api/hooks/auth.ts`: `useLogout` / `useLogoutAll` take `{ beforeEnd }` (best effort, before the logout call); + 1 test.

**Mobile**
- `package.json` (+ `expo-notifications ~58.1.11`), `pnpm-lock.yaml`.
- `app.config.ts`: plugin; `googleServicesFile` only from `GOOGLE_SERVICES_JSON`.
- `jest.setup.js`: mock.
- `src/lib/secureTokenStore.ts`: + `installationIdStore`.
- `src/lib/push.ts`, `src/lib/usePush.ts`, `src/lib/push.test.ts` (12).
- `app/_layout.tsx` (tap handler), `app/(app)/_layout.tsx` (registration).
- `src/components/profile/ProfileScreen.tsx` (logout unregisters first).

**Docs and config**
- `README.md`: "Push notifications (F-010)" with FCM and APNs settings.
- `.env.example`: push block.
- `.gitignore`: `*.p8`, `firebase-service-account*.json`, `google-services.json`, `GoogleService-Info.plist`.

#### 3. Reuse

| Reused | For |
|---|---|
| `ChannelSender` SPI, `DeliveryWorker`, `ChannelPlanner`, `NotificationStore` (slice A) | The PUSH Channel is one more `ChannelSender`; no second worker |
| `TokenHasher`, advisory locks, `SocietyContext` / RLS, `hsp_rls.release_push_token` (V-migration of slice A) | Token hash, serialisation per token and person, release in other societies |
| `SessionService` / `login_session` | Registration tied to the login session |
| `RecordingSender` pattern (F-002 `RecordingLoginCodeSender`) | `RecordingPushSender` |
| nimbus-jose-jwt (already a dependency through Spring Security) | FCM RS256 and APNs ES256 JWTs; no Google or Apple library |
| `secureTokenStore` (mobile) | Installation id stored next to the session (one secure-store file) |
| `wantedPage` (mobile) | Tap while logged out → login first, then the item |

New reusable pieces: `FakeHttpServer` (test-only, any HTTP provider), `PushHttp` (the "may it have been sent?" failure rule for HTTP providers), and the `SessionsEnded` event (any feature that holds per-session state). Registry: **not updated** in this slice. `FEATURE_REGISTRY.md` is shared by the three parallel slices. Please add these rows when merging: `SessionsEnded` (auth event), `PushSender` SPI, `FakeHttpServer` (test).

#### 4. How to run

- Local: `HSP_PUSH_MODE=recording` is the default of the `local` and `dev` profiles. No Firebase or Apple account is needed. Pushes are kept in memory by `RecordingPushSender`.
- Real providers: `HSP_PUSH_MODE=providers` plus the env settings in the README. Real phones need an EAS development build (DC-10).
- Tests (targeted):
  ```
  mvn -q -Dtest='FcmPushSenderTest,ApnsPushSenderTest,PushChannelSenderTest,PushChannelGuardTest,QuietHoursTest' \
      -Dit.test='DeviceRegistrationIT,PushDeliveryIT,QuietHoursIT,NotificationPermissionMatrixIT' \
      -Dsurefire.failIfNoSpecifiedTests=false verify
  pnpm --filter @hsp/mobile test -- src/lib/push.test.ts
  ```
- Push tests use `@PushTest` (own context: recording mode, quiet hours on, 10 per hour) and set the clock to noon IST with `PushTest.Clock.at(...)`. The normal test profile switches quiet hours off and raises the limit, so slice A tests do not fail at night. Strict profiles refuse both settings (`PushChannelGuard`).

#### 5. Build and test results

See the end of section 9.

#### 6. Deviations from the design

1. **One attempt row per Delivery**, not per phone. The phones' answers are combined into one result (`PushChannelSender.combine`):
   1. Any phone accepted → Sent.
   2. A permanent answer other than gone/not-set-up → that answer.
   3. Otherwise any temporary answer → retry.
   4. Otherwise gone/not set up.
2. **JDK `HttpClient` instead of `RestClient`** for FCM and APNs. APNs needs HTTP/2, and one client type keeps the timeout and failure rules in one place (`PushHttp`).
3. **A read timeout is permanent `TIMEOUT`**, not temporary. FCM and APNs have no idempotency key, so a push that may have arrived is never sent again (R-1, slice A test report observation 3). Only "could not connect" is temporary.
4. **Connect timeout 5 s, read timeout 10 s** (both configurable). The design says "about 10 s" per call.
5. `SessionsEnded` carries session ids only, not the person id.
6. **Setter injection** for `QuietHours` in `ChannelPlanner` and `PushChecks` in `DeliveryWorker`. This leaves the constructors, which slice D changes, untouched.
7. **Test profile:** quiet hours off and limit 1,000,000. Push tests turn both back on with `@PushTest`. `PushChannelGuard` refuses quiet hours off and recording mode in strict profiles.
8. `PushChannelGuard` is separate from slice B's `NotificationChannelGuard`. Merge them if slice B prefers one guard.
9. The start-up line `Notification channels: ...` (AC-19.2) belongs to slice B. Slice C logs `Push channel: <recording|FCM|FCM+APNs|off>` and offers `PushChannelSender.setUpLabel()` for slice B's line.
10. **NO_DEVICE at send time is FAILED.** At creation it is Skipped "No device", as in AC-7.6. A phone can log out between creation and send, and then the Delivery is Failed with NO_DEVICE.
11. **A gone phone plus a busy phone is retried** for the remaining phone. This is better than a flat "permanent beats temporary", and gone phones are deleted at once.
12. The hourly push limit (`maxPerHour`, 10) lives in `PushProperties`, not `NotificationLimits`.
13. **APNs:** the JWT is refreshed after 40 minutes (Apple allows 20 to 60). An `ExpiredProviderToken` or `InvalidProviderToken` answer drops it. 400 `Unregistered` is treated like 410.

#### 7. Known limitations

- **No real phone check yet.** Push is proven by tests against fake FCM and APNs servers only. Phone checks need a Firebase project, an Apple membership and an EAS development build (DC-10, Q13). After full development is done (product owner 2026-12-21); a free Firebase project may be created earlier if needed.
- **Observation in slice A code, not fixed here:** `DeliveryWorker` computes `waitUntil` once per batch. With a slow provider, Deliveries still queued in the 4-thread pool can reach the backstop and be marked `INTERRUPTED` without being sent. They are lost, never duplicated. Suggestion for the tester or the Manager: compute the wait per Delivery from its own start.
- iOS has no Android-style notification channel. The Urgent/Normal priority is `apns-priority` 10/5 only.

#### 8. AC table (slice C)

| ID | Status | Evidence |
|---|---|---|
| AC-7.1 | ✅ | `DeviceRegistrationIT.registers`, `aWebSessionCannotRegister`, `everyRoleMayRegisterItsPhoneAnInvitedPersonMayNot`; `push.test.ts` "asks for the permission; refused registers nothing", "allowed: sends the native Android token…" |
| AC-7.2 | ✅ | `PushDeliveryIT.everyPhoneInLanguage` (two phones, each in its language); `FcmPushSenderTest.payloadOnlyTitleBodyAndItemId`; `ApnsPushSenderTest.requestHasTheDocumentedHeadersAndOnlyTitleBodyAndItemId` (iOS) |
| AC-7.3 | ✅ | `push.test.ts` "tapOpensItemAfterLogin…", "the push that started the app is opened too", "only a valid Inbox item id opens something". Read on open: existing `InboxItemScreen` (`markRead` on load) |
| AC-7.4 | ✅ | `DeviceRegistrationIT.logoutAndLogoutEverywhereRemoveRegistrations`, `deactivationRemovesRegistrations`, `anotherPersonOnTheSamePhoneTakesItOver`, `theSameTokenInAnotherSocietyIsReleasedThere`; `PushDeliveryIT.aPhoneThatLoggedOutBeforeTheSendGetsNothing`, `aRegistrationOfAnEndedSessionIsNotUsed`; `push.test.ts` "removes this installation before the logout", "never blocks or breaks the logout"; `auth.test.tsx` beforeEnd test |
| AC-7.5 | ✅ | `PushDeliveryIT.unregisteredRemovesRegistration`; `FcmPushSenderTest.answersAreMapped…` (404/UNREGISTERED/400 token); `ApnsPushSenderTest.answersAreMapped…` (410, BadDeviceToken, DeviceTokenNotForTopic) |
| AC-7.6 | ✅ | `PushDeliveryIT.noPhoneIsSkipped` (Skipped "No device" at creation); see deviation 10 |
| AC-7.7 | ✅ | `DeviceRegistrationIT.eleventhRemovesOldest` |
| AC-7.8 | ✅ | `FcmPushSenderTest.payloadOnlyTitleBodyAndItemId`, `hostileTextsStayInsideTheirJsonStrings`; `ApnsPushSenderTest` same two |
| AC-8.3 (push) | ✅ | `PushDeliveryIT.unknownOnOnePhoneIsNeverTriedAgain`, `senderExceptionIsPermanent…`; `PushChannelSenderTest` |
| AC-8.6 (push) | ✅ | `FcmPushSenderTest.noAnswerInTimeIsPermanentBecauseItMayHaveBeenSent`, `ApnsPushSenderTest` same; backstop in `PushChannelSender` (connect + read + 5 s). The causing action is not slowed: pushes go out from the worker only (slice A `SlowProviderIT`). Rework round 3 (BUG-2): a slow but working provider loses nothing (`DeliveryWorkerWaitTesterIT`, `DeliveryWorkerWaitIT.aSlowProviderGetsTwelvePushesSentOnceEach`); a hanging call costs only its own Delivery (`aHangingCallCostsOnlyItsOwnDeliveryAndIsNeverRetried`); calls that never started are re-queued and sent once, also with two servers (`DeliveryWorkerRequeueIT`) |
| AC-10.1 | ✅ | `QuietHoursIT.heldUntilSeven`, `boundariesAndAccountCategory`; `QuietHoursTest.boundaries`, `heldUntilTheNextSevenInIndia` |
| AC-10.2 | ✅ | `QuietHoursIT.urgentGoesAtOnceEvenIfOff` (`TEST_URGENT`, at 23:30 IST, Preference Off) |
| AC-10.3 | ✅ | `QuietHoursIT.readBeforeSevenIsSkipped` |
| AC-10.4 | ✅ | `QuietHoursIT.eleventhNormalPushTooMany` (Inbox items still made; Urgent not counted) |
| AC-19.4 (push) | ✅ | `PushDeliveryIT.theRecordingSenderIsThePushChannel`; CI uses recording, no new secret; `PushChannelGuardTest` |

| Task | Status | Evidence |
|---|---|---|
| T-C1 | ✅ | `DeviceRegistrationIT` (11), `GuardRailRulesTest`, `SqlNameRulesTest`, `NotificationPermissionMatrixIT` |
| T-C2 | ✅ | `FcmPushSenderTest` (10), `PushChannelSenderTest` (4), `PushDeliveryIT` (10) |
| T-C3 | ✅ | `ApnsPushSenderTest` (10) |
| T-C4 | ✅ | `QuietHoursIT` (5), `QuietHoursTest` (3), `PushChannelGuardTest` (2) |
| T-C5 | ✅ | `push.test.ts` (12), `auth.test.tsx` (+1), mobile typecheck and lint |

#### 9. Self-check

1. **Every viewer.**
   - Registration and removal are always "own": the person comes from the session, never from the request. `unregisterOwnOnly` covers this.
   - A web session cannot register a phone.
   - Every role (owner, tenant, family member, committee) may register a phone; an invited person may not (`everyRoleMayRegister…`).
   - Another person or another society is covered by `rowsAreIsolatedBySociety` and `theSameTokenInAnotherSocietyIsReleasedThere`.
   - A former resident: deactivation removes the registrations.
   - Push content equals the Inbox item, which slice A scopes, and the payload carries only the title, the body and the item id.
2. **Trap list.**
   - No double push: `oneAcceptedOneBusyIsSentOnceAndNeverAgain`, `unknownOnOnePhoneIsNeverTriedAgain`, plus the read timeout counting as permanent.
   - The token is never in answers or logs: `registers(CapturedOutput)`, `badInputIsRefusedWithoutEchoingTheToken`, `senderExceptionIsPermanentAndTheTokenIsNeverLogged`, `theLogNeverHasTokenTextOrAnswer` (FCM), `theLogNeverHasTokenTextJwtOrAnswer` (APNs). `toString` hides the token. The request DTO is WRITE_ONLY.
   - Expo Go has no native token: covered by the "Expo Go…" test in push.test.ts (trap 14).
   - Credentials come only from env; the new `.gitignore` rules block key files.
3. **Deviations vs. permissions and security.** None widens access. Deviations 3, 10 and 11 make sending stricter: fewer sends, never more.
4. **Inputs.**
   - `pushToken` must match `[A-Za-z0-9:_\-.]{16,512}`; `appLanguage` must be en, hi or mr; `installationId` must be a UUID. All three are covered by `badInputIsRefusedWithoutEchoingTheToken`.
   - Hostile titles and bodies, including quotes, backslashes, line breaks, `</script>`, `{flat}`, `$1` and RLO, stay inside their JSON strings (FCM and APNs tests).
   - No amounts in this slice.
5. **Screens.** Slice C has no new screen. Push registration runs without UI, and the tap opens the existing Inbox item screen. Per the parallel-work rules, Expo was not started, so phone checks wait for DC-10.
6. **Nothing weakened.** No test was deleted or disabled. The test-profile push settings are explained in section 4 and guarded in strict profiles. `NotificationTestSupport`'s scripted PUSH sender is now conditional on mode=scripted, which is the test profile default, so slice A tests are unchanged.
7. **Clean push.** See the results below.

##### Build and test results (full runs, 2026-12-21)

| Check | Result |
|---|---|
| `mvn -q verify` (one full run, exit 0) | unit (surefire) 543 run, 0 failed, 0 errors; integration (failsafe) 886 run, 0 failed, 0 errors, 1 skipped (existing `PeopleTesterIT` skip from F-005) |
| JaCoCo, whole backend | unit 31 %, integration 92 % instruction coverage |
| `pnpm test` | web 457/457 (43 files); mobile 202/202 (28 suites); shared 270/270 (47 files) |
| `pnpm lint`, `pnpm typecheck`, `pnpm format:check` | exit 0 |
| `pnpm audit --prod` | no known vulnerabilities |
| New dependency | `expo-notifications ~58.1.11` (resolved 58.1.12, Expo SDK 58) |

Note: the first `pnpm test` ran while `mvn verify` was using the machine. Nine mobile suites hit the 120 s jest time limit while loading, not on an assertion. They passed alone (LoginScreen 21/21) and in the second full run above. No test was changed.

CI: the T-C5 run (50757587844) failed for two reasons:

- **gitleaks** flagged five test-only strings in this slice: the PEM header lines around a key pair made at test run time, and made-up phone tokens. They were confirmed as false positives with gitleaks v8.30.1 locally and added to `.gitleaksignore` with a reason, following the existing F-024 pattern. With that file, a local scan of all refs (360 commits) finds no leaks.
- **`PersonScreen.test`** failed once on a version race (expected 5, got 4). This is an F-005 test that slice C does not touch. It passed in the T-C1 CI run and in both local full runs. Treat it as flaky.

The CI run id of the final push is in the final report to the coordinator.

### 10.D Slice D

### F-010 Notification service — Developer notes, slice D (settings, test message, log)

Branch: `feature/F-010-notification-service-slice-d` (from `feature/F-010-notification-service` at 458263d). Written 2026-12-21.
This file is separate from `03-dev-notes.md` on purpose (parallel slices). The integrator merges it into the main notes.

#### 1. Task checklist

| Task | Status | Commit |
|---|---|---|
| T-D2 Society settings N13/N14, ReminderSettingsSection | done | bb2ffd9 |
| T-D1 My settings N6/N7 (PreferenceService), NotificationSettingsSection web + phone | done | c392adc |
| T-D3 Test message N10 (sync send, 3 an hour), TestMessageSection web + phone | done | 8413831, 47ca628 |
| T-D4 Log N15/N16, NotificationLogScreen (web), FlatAccount.lastReminder | done | 620a20c |

#### 2. Files

Backend (`com.hsp.notification` unless said): `service/SocietyNotificationSettingsService` (extended), `service/PreferenceService`, `service/TestNotificationService`, `service/NotificationLogService`; controllers `SocietyNotificationSettingsController`, `MyNotificationPreferencesController`, `MyTestNotificationController`, `NotificationLogController`; DTOs `SocietyNotificationSettingsView/Update`, `MyNotificationSettings(+Update)`, `TestNotificationResult`, `NotificationLogItem/Page/Details`; repository methods (`PreferenceRepository.findByMemberId`, `DeliveryRepository.findByNotificationId(In)`, `DeliveryAttemptRepository.findByDeliveryIdInOrderByStartedAtAsc`, `NotificationRepository.findLog/findInLog`, `NotificationRequestRepository.findByTypeAndRequestedByMemberIdAndCreatedAtAfter/findLastReached`); `NotificationStore.deviceCount`; `NotificationService.lastRequest` (+ `DefaultNotificationService`); `people`: `NotificationContacts.memberIdsByName`, `MemberRepository.findIdsByNamePattern`; F-005: `FlatAccount.lastReminder`, `FlatAccountService` (reads `lastRequest`).
Tests: `SocietyNotificationSettingsIT`, `NotificationSettingsPermissionMatrixIT`, `PreferencesIT`, `TestNotificationIT`, `NotificationLogIT`, `FlatAccountLastReminderIT`, `PreferenceTestCategories` (test config).
Shared: `api/notificationSettings.ts`, `api/hooks/notificationSettings.ts`, `validation/notificationSettings.ts`, `auth/menu.ts` (+test), `constants` (`NOTIFICATION_TYPES`, `DELIVERY_STATUSES`), i18n en/hi/mr, `openapi.json`, `schema.d.ts`.
Web: `ReminderSettingsSection`, `NotificationSettingsSection`, `TestMessageSection`, `NotificationLogScreen`, `NotificationLogItemScreen`, pages `notification-log/` and `notification-log/[id]`, `BillingSettingsScreen` (2 lines), `ProfileScreen` (insert), `payments/FlatAccountScreen` (last reminder row).
Mobile: `NotificationSettingsSection`, `TestMessageSection`, `ProfileScreen` (insert), `payments/FlatAccountScreen` (last reminder row).

Shared with other slices (merge care): i18n bundles, `api/index.ts`, `validation/index.ts`, `auth/menu.ts`, `constants/index.ts`, `openapi.json`/`schema.d.ts` (regenerate with `pnpm api:sync`), both `ProfileScreen`s, `BillingSettingsScreen`, `NotificationStore`, `NotificationService` interface, the repositories, `notifications-test.properties`, `MemberRepository`, `NotificationContacts`, F-005 `FlatAccount`/`FlatAccountService`.

Reuse: `ListPage`, `FilterBar`, `DetailsList`, `RequirePermission`, `AdvisoryLock`, `CallerCheck`, `AuditLog`, `ChannelPlanner` (already honours Preferences), `DeliveryWorker.sendNow`, `RecordingSender` test beans. No new Flyway migration. FEATURE_REGISTRY.md not edited (integrator): new reusable pieces are `PreferenceService`, `TestNotificationService`, `NotificationLogService`, `NotificationService.lastRequest`, `DeliveryChips`.

#### 3. Deviations

- Controller names `MyNotificationPreferencesController` and `MyTestNotificationController` instead of one `MyNotificationSettingsController` (avoids merge conflicts).
- Test message limit constants (3, 1 h, 12 s wait) live in `TestNotificationService`, not `NotificationProperties`.
- `deviceCount` is in `NotificationStore` (slice C owns a device store; the integrator may switch).
- N7 with a duplicate (category, channel): the last wins.
- The log status filter matches any external Delivery with that status; IN_APP is virtual (SENT, or SKIPPED/NO_INBOX).
- One audit row per changed field, target type `notification_settings`.
- A test Delivery still queued or held after 12 s is shown "Not sent / Timeout".
- Treasurer categories (`BILLS_PAYMENTS`, `COMMITTEE_ALERTS`) are string constants in `NotificationLogService`; slice E defines the real categories.
- `DUES_*` type codes in `FlatAccountService` are string constants until slice E adds `BillingNotificationTypes`.
- The log screen is web only (design); no phone log screen.
- hi/mr texts are drafts.
- Observation (not changed): Jackson accepts `"3\u0000"`, `1e1` and `3.5` for int fields globally (same as billing).

#### 4. AC table (slice D)

| ID | Status | Evidence |
|---|---|---|
| AC-9.1 | ✅ | `PreferencesIT` (categories by role), web/mobile `NotificationSettingsSection.test` (In-app always on). Rework round 3 (BUG-5): `NotificationSettingsSection.test` "BUG-5: every row has the same layout ..." |
| AC-9.2 | ✅ | `PreferencesIT` (push off gives Skipped OFF_BY_YOU, inbox item still made) |
| AC-9.3 | ✅ | `PreferencesIT` (PREFERENCE_LOCKED on Account), section tests (locked "Needed for your account") |
| AC-9.4 | ✅ | `PreferencesIT` (new person, all on) |
| AC-9.5 | ✅ | `PreferencesIT` (member from `CurrentUser`; committee cannot read others), matrix row |
| AC-9.6 | ✅ | `PreferencesIT` (Committee alerts only to Admin/Treasurer, Bills & payments by link or committee) |
| AC-11.1 | ✅ | `SocietyNotificationSettingsIT`, `ReminderSettingsSection.test` (defaults Off, ranges 1-15 and 3-30, tenants default On) |
| AC-11.2 | ✅ | `SocietyNotificationSettingsIT` (version conflict, audit row per field) |
| AC-11.3 | ✅ | `NotificationSettingsPermissionMatrixIT`, `BillingSettingsScreen.test` (section hidden), `menu.test` |
| AC-11.4 | ✅ | `SocietyNotificationSettingsIT` (setup state), section test |
| AC-12.1 | ✅ | `TestNotificationIT` (inbox, push, e-mail via recording senders) |
| AC-12.2 | ✅ | `TestNotificationIT` (reasons), `TestMessageSection.test` |
| AC-12.3 | ✅ | `TestNotificationIT` (4th gives 429 RATE_LIMITED with `retryAt`, window slides) |
| AC-13.1 | ✅ | `NotificationLogIT.filtersSearchPaging`, `pagingNewestFirst`, `NotificationLogScreen.test`. Rework round 3 (BUG-4, 390 px): `NotificationLogScreen.test` "BUG-4: on a phone the time is the only column ..."; e2e `tester-f010-bd.spec.ts` (fits 390 px) |
| AC-13.2 | ✅ | `NotificationLogIT.treasurerSeesMoneyAndCommitteeOnly`, screen test (Treasurer category choices) |
| AC-13.3 | ✅ | `NotificationSettingsPermissionMatrixIT` log rows (committee, resident 403), `menu.test` |
| AC-13.4 | ✅ | `NotificationLogIT.detailMaskedNoToken`, `NotificationLogItemScreen` test |
| AC-13.5 | ⚠️ | Retention job is slice A; the log window is 90 days (`NotificationLogIT`). Not re-tested here |
| AC-13.6 | ✅ | `FlatAccountLastReminderIT`, web `FlatAccountScreen.test`, mobile `DuesAndReminder.test`; `PaymentIT` unchanged and green |
| AC-18.1/18.5/18.7 | ⚠️ | Texts in en/hi/mr, 390/1280 px only by component tests, no browser (rule: no servers) |

#### 5. Self-check

1. Every viewer: log N15/N16 tested as Admin, Treasurer, committee, resident (403) and a person of another society (empty); preferences and test message tested as the person only, other members unreachable (no id in the request). Details never show a full address, token or 6-digit code (`detailMaskedNoToken`).
2. Traps: sentinel filters (all categories, any flat); LIKE escape for the name search (`%`, `_` return nothing); NUL and line breaks in `search` (400/escaped); `Retry-After` and `retryAt` on 429; lock per person against two parallel test messages.
3. Deviations above do not touch the permission table.
4. Inputs: ranges, negative, empty, hostile `search` text tested; floats on ints are a global Jackson behaviour (observation).
5. Screens: component tests only (390/1280 px, hi/mr not viewed in a browser). Hi/mr bundles checked by the shared parity test.
6. Nothing weakened: no test deleted or loosened; F-004/F-005 tests unchanged (`PaymentIT` 7/7).
7. Clean push: see section 6.

#### 6. Results

- Per-task ITs: `SocietyNotificationSettingsIT` 4, `NotificationSettingsPermissionMatrixIT` 4+, `PreferencesIT` 9, `TestNotificationIT` 5, `NotificationLogIT` 4, `FlatAccountLastReminderIT` 1, `PaymentIT` 7: all green.
- `pnpm test`: shared 461, web 289, mobile 196 (29 suites) all pass. The first run had 8 mobile suites time out under load; the rerun passed. `pnpm lint`, `pnpm typecheck`, `pnpm format:check` clean.
- Full `mvn -q verify`: see the final line below.
- CI run id of the last push: see the final line below.

##### Final numbers (2026-12-21)
- Full `mvn -q verify` in `backend/` after the last code commit (962e0e8): exit 0, 1406 tests, 0 failures, 0 errors. (First full run found `SqlNameRulesTest` failing because a comment named the purge function; fixed in 962e0e8.)
- CI run 50769837919 on 962e0e8: frontend green, e2e green (95 passed), backend job stopped at the gitleaks step ("5 leaks found"). My own commits (458263d..HEAD) scan clean with the pinned gitleaks 8.30.1. The 5 findings are test fixtures of slice C (`ApnsPushSenderTest`, `FcmPushSenderTest`, `mobile/src/lib/push.test.ts`, commits dfd60140, 84771427, c9bdd030), seen because CI fetches all branches. The backend tests did not run in CI for this reason; slice C needs a `.gitleaksignore` entry. Not touched here.

## 11. Slice E (money types), developer (Opus), 2026-12-21

### 11.1 Tasks and commits
| Task | Status | Commit |
|---|---|---|
| T-E0 V19 `audience_relations`, R-6a relation-bound inbox filter, UNKNOWN_TYPE stays PENDING with backoff (FAILED after 24 h), DONE requests keep no Values, README runbook; three tests turned round on purpose (11.4) | ✅ | `ac03f09` |
| T-E0b SEC-5 daily e-mail slot taken only inside a started call (repro test switched on, slow-SMTP test), SEC-4 STARTTLS required and server name checked in prod/staging, M-1 start check lease > 2 x send-wait | ✅ | `b201d63` |
| T-E1 money types, `BILLS_PAYMENTS` category (relation-bound), `BillingNotificationAudience` (each Recipient's own "My dues" figures), `BillingSourceAccess`, `MyDuesService.flatDues`, slice D string constants replaced | ✅ | `3cf8818` |
| Q-M1 recorded in requirements and manager review | ✅ | `b3c49bf` |
| T-E2 hooks of 8.1 in `BillRunService` and `PaymentService`, `NotificationTimingIT` (2,000 flats), one-query viewer links | ✅ | `c8b434e` |
| T-E3 `DuesReminderText` + `reminder-text.json` + parity tests, E1/E2 (preview, send one: lock, 24 h rule, NO_DUES / NOBODY, same form key = same answer, audit) | ✅ | `cc1e8bd` |
| T-E4 `DuesListService.flatIds`, E3/E4 (500 cap, skips with reason, no flat twice, one audit row) | ✅ | `09b2de5` |
| T-E5 `DuesReminderJob` (10:00 IST), `societies_with_auto_dues_reminders`, timing 2,000 flats; contract regenerated | ✅ | `bdca048` |
| T-E6 web `SendReminderDialog`, `BulkReminderDialog`, mobile `SendReminderSheet`, shared API/hooks/words, en/hi/mr | ✅ | `6965b3f`, `5416205` (base plural keys) |
| T-E6 screens in the browser (`dev-f010-e.spec.ts`) + e2e resets clear notification requests before flats (CI e2e was red since `c8b434e`) | ✅ | `a40e01f` |
| Hostile Values in every money text (`MoneyTextsHostileTest`), notes, registry, plan | ✅ | this notes commit |
| T-END | not in this run | — |

**Product owner 2026-12-21: Option A, keep as designed** (Q-M1, AC-7.8: money push texts show the amount on a locked phone).

**Product owner 2026-12-21: hi and mr texts approved (Q11)** (the texts on the branch before slice E: notification Templates and UI texts, incl. the rewritten `emailConfirm` texts). `hsp.notification.approved-languages` now defaults to `en,hi,mr` in `application.yml` (`HSP_NOTIFICATION_LANGUAGES`, README settings table, `.env.example`); the test profile is unchanged (`en,hi,mr`); the bundle headers no longer say DRAFT.

**Product owner 2026-12-21: free services only until full development is done.** The Apple Developer membership, the DLT registration and other paid items start after full development is done; a free Firebase project may be created earlier if needed (Q13, DC-10).

**hi/mr texts added in slice E (for the product owner):** the `sendReminder` block of `packages/shared/i18n/locales/hi.json` and `mr.json` (42 keys): `sendReminder.action`, `title`, `figures`, `willBeSentTo`, `relation.OWNER`, `relation.TENANT`, `channel.inbox`, `channel.push`, `channel.email`, `channelOff.OFF_BY_YOU`, `channelOff.NO_CONFIRMED_EMAIL`, `channelOff.NO_DEVICE`, `channelOff.NOT_SET_UP`, `textTitle`, `note`, `lastNone`, `last`, `last_one`, `last_other`, `cancel`, `confirm`, `sending`, `sent`, `sent_one`, `sent_other`, `blocked.REMINDED_RECENTLY`, `blocked.NOBODY`, `blocked.NO_DUES`, `loadFailed`, `bulk.action`, `bulk.title`, `bulk.flatsInList`, `bulk.toRemind`, `bulk.skippedRecently`, `bulk.skippedNobody`, `bulk.people`, `bulk.confirm`, `bulk.reminded`, `bulk.skipped`, `bulk.nothing`, `bulk.reason.REMINDED_RECENTLY`, `bulk.reason.NOBODY`. No backend Template text was added in slice E. All UTF-8 (`textEncoding.tester.test.ts` green). Screens: `screenshots-dev/S-F010e-*-hi-*`, `*-mr-*`.

### 11.2 Files (slice E)
- **Backend, billing:** `service/BillingNotificationTypes`, `BillingNotificationAudience`, `BillingSourceAccess`, `BillingNotifications` (hooks), `DuesReminderText`, `DuesReminderService`, `DuesReminderJob`; `controller/DuesReminderController` (E1 to E4); DTOs `FlatReminderPreview`, `ReminderRecipient`, `ChannelWill`, `ReminderSent`, `SendReminderRequest`, `BulkReminderFilter`, `BulkReminderPreview`, `ReminderSkips`, `BulkReminderResult`, `SkippedReminder`; changed (F-004/F-005, design 9.4): `BillRunService` (BILL_ISSUED after `charges.issue`; BILL_RUN_FAILED only for `trigger == SYSTEM`), `PaymentService` (PAYMENT_RECORDED on the created path only, PAYMENT_REVERSED with the kind), `MyDuesService.flatDues` (extracted body), `DuesListService` (private `rows` + public `flatIds`), `FlatAccountService` constants, `BillRepository.idsAndFlatsOfRun`, `FlatDueRepository.openBillDuesOn`, `BillingSocietyStore.societiesWithAutoDuesReminders`, `BillingFacts/FlatBillingFacts.billViewerLinks` + shared `visibleFrom`, `BillingVisibility.links(Collection)`, `FlatLinkRepository.findCurrentViewerLinks`.
- **Backend, notification (api additions):** `NotificationService.preview`, `previewText`, `recentRequests`, `find`, `reminderSettings`; `DefaultNotificationService`, `NotificationProcessor.preview/previewText`, `NotificationRequestRepository.findRecentPerFlat/findByTypeAndRequestKey`, `Categories.BILLS_PAYMENTS`; T-E0/T-E0b files as in the commits.
- **Backend, config/tests:** `GuardRails` (runAs for `DuesReminderJob`, narrow path), `application-test.yml` (`dues-reminder-enabled: false`), README (automatic reminders, runbook). Tests: `BillingNotificationAudienceIT` (5), `MoneyHooksIT` (3), `NotificationTimingIT` (2), `DuesReminderIT` (6), `BulkDuesReminderIT` (4), `DuesReminderJobIT` (4), `DuesReminderJobTest` (2), `DuesReminderTextTest` (15), `ReminderWordingParityTest` (3), `MoneyTextsHostileTest` (21), plus the T-E0/T-E0b tests. `BillingTimingIT.insertSociety` made static with a mobile-number start (F-004 test refactor only, no assertion changed).
- **Shared:** `api/dues.ts` (E1 to E4 + types), `api/hooks/dues.ts` (4 hooks), `format/reminderText.ts` (`reminderChannelText`, `reminderBlockedText`), `test-fixtures/reminder-text.json`, `i18n/locales/{en,hi,mr}.json` (`sendReminder` block), `api/openapi.json` + `schema.d.ts` (regenerated).
- **Web:** `components/payments/SendReminderDialog.tsx` (+test, 6), `BulkReminderDialog.tsx` (+test, 4), `FlatAccountScreen.tsx` (button for `DUES_REMIND` next to "Reminder text"), `DuesListScreen.tsx` (`action` "Send reminders", not on the advance view); e2e `dev-f010-e.spec.ts`; resets of 9 e2e specs.
- **Mobile:** `components/payments/SendReminderSheet.tsx` (+test, 5), `FlatAccountScreen.tsx`.
- **Docs:** `FEATURE_REGISTRY.md` slice E rows (T-E1 to T-E6), screenshots `screenshots-dev/S-F010e-*` (18).

### 11.3 Deviations from the design (and why)
1. **SEC-5 fix choice:** the daily e-mail slot is taken inside the started call (`skipBeforeSend` runs in the send thread), not "given back on requeue": one slot per call really made, no give-back path to get wrong.
2. **Test class names differ** from design 14: `MoneyNotificationsIT` → `MoneyHooksIT` (hooks) + `BillingNotificationAudienceIT` (audience, switches, visibility, family); `DuesReminderTenantIT` → `BillingNotificationAudienceIT.aTenantNeverSeesOpeningDuesAndNobodyWithNothingToPayGetsAReminder`. Mapping in 11.5.
3. **New `NotificationService` methods** (`preview`, `previewText`, `recentRequests`, `find`, `reminderSettings`): E1 needs the recipients and channels before sending, the 24 h rule needs the last request per flat, "same form key = same answer" needs the stored request; billing may only use `com.hsp.notification.api` (ArchUnit). All run inside the caller's transaction (`MANDATORY`).
4. **"Run ≤ +20 %" (AC-1.6)** is measured by timing the hook again on the same data and comparing it with the rest of the run (5.9 % alone, 7.6 % in an earlier run), not by two separate 2,000-flat runs (a second run would bill a new month and measure noise).
5. **Overdue cadence counted in days** (IST calendar days since the last `DUES_OVERDUE`, `today − (N−1)`), not in hours, so a job at 10:00 that ran a minute late does not skip a day.
6. **The S-40 English text** comes from the server (`textEn`, the real Template), not from `buildReminderText` on the client; the parity fixture proves both give the same words.
7. **Shared words** `reminderChannelText` / `reminderBlockedText` in `packages/shared/format` (web and phone use one source; not named in the design).
8. **E2E resets** (9 specs, F-002 to F-005 and F-010 B-D) now delete `inbox_item` and `notification_request` before the flats: since T-E2 a bill run writes requests that point at flats. Test data clean-up only; no assertion changed.
10. **`NotificationStore.insertAll` (slice A code, D-16)** writes many requests with one `insert ... select from unnest(arrays) on conflict do nothing` per 1,000 rows instead of a JDBC batch of single inserts: CI run `50837187792` measured the bill-run hook at 22.1 % of a fast (4.0 s) run, above the 20 % of AC-1.6. Same conflict target, exact count of new rows. Locally the hook went from 836 ms to 497 ms (4.2 %). Covered by `NotificationRequestIT`, `NotificationRequestRulesIT`, `NotificationTesterIT` (NUL in a batch), `DeliveryWorkerTwoServersIT`, `MoneyHooksIT`, `BulkDuesReminderIT`, `DuesReminderJobIT`, `NotificationTimingIT`, all green.
9. **429 / 409 on send** refresh the preview instead of showing the error text: the generic RATE_LIMITED text talks about login codes; the fresh preview shows "Last reminder sent <at>; you can send again after <next>" (AC-14.6).

### 11.4 Tests turned round on purpose (T-E0, Manager rulings 4a and 4b.3)
1. `NotificationSecurityTesterIT` R-6 test: a former owner now a tenant of the same flat no longer sees the money item of his owner time (R-6a).
2. `NotificationTesterIT` AC-4.7 test: an owner whose link ended sees the two notices and the tenant-time money item, never the owner-time money item (R-6a).
3. `NotificationSecurityTesterIT` unknown type: was "FAILED for good at once"; now 1 h old stays PENDING with a later `not_before`, 25 h old is FAILED `UNKNOWN_TYPE` and keeps its Values.
Plus `DeliveryRequeueSecurityTesterIT` SEC-5 repro switched **on** (was `@Disabled`). Nothing else weakened.

### 11.5 Slice E acceptance criteria
| AC | Status | Evidence |
|---|---|---|
| AC-1.6 | ⚠️ (CI ✅) | `NotificationTimingIT.twoThousandFlatsBillRunWithNotifications`: hook 836 ms = 5.9 % of the run (≤ 20 %), inbox 45.7 s for 2,400 items (≤ 60 s), 2,400 Deliveries left Queued in 10.3 s (≤ 15 min). Green alone and in CI; **failed once in the full local run (inbox 100.9 s) while a browser stack and `pnpm test` ran on the same machine** (11.7) |
| AC-4.6 | ✅ | `BillingNotificationAudienceIT.billsAndPaymentsReachOnlyThoseWhoMaySeeThem` (`source.available` true, false after the bill is gone), `BillingSourceAccess` |
| AC-10.5 | ✅ | `DuesReminderJobTest.cronIsTenIst`, `DuesReminderJobIT` |
| AC-14.1 | ✅ | `DuesReminderIT.onlyAdminAndTreasurerOfTheSocietyMayUseIt`; `SendReminderDialog.test` (DUES_REMIND only); `SendReminderSheet.test`; e2e `dev-f010-e.spec.ts` |
| AC-14.2 | ✅ | `DuesReminderIT.previewShowsCommitteeFiguresEnglishTextAndWhoGetsItOnWhichChannel`; `SendReminderDialog.test` (channels with reasons, text, note, "Last reminder: none"); screenshots `S-F010e-send-reminder-*` |
| AC-14.3 | ✅ | `DuesReminderIT.sendReachesEachPersonOnceAndTheSameFormAgainGivesTheSameAnswer`; e2e "Reminder sent to 2 people" |
| AC-14.4 | ✅ | `BillingNotificationAudienceIT.eachRecipientGetsTheFiguresOfHisOwnMyDues`, `aTenantNeverSeesOpeningDuesAndNobodyWithNothingToPayGetsAReminder` |
| AC-14.5 | ✅ | `BillingNotificationAudienceIT.aTenantNeverSeesOpeningDuesAndNobodyWithNothingToPayGetsAReminder` (no opening dues, advance, pre-move-in bill, no "other") |
| AC-14.6 | ✅ | `DuesReminderIT.aSecondReminderWithin24HoursIsRefusedWithTheNextTime`; `SendReminderDialog.test` (blocked text, 429 refresh), `SendReminderSheet.test`; e2e + `S-F010e-send-reminder-24h-*` |
| AC-14.7 | ✅ | `DuesReminderIT.nobodyToReceiveAndNoDues`; dialog and sheet tests |
| AC-14.8 | ✅ | `DuesReminderIT.sendReaches…` (one audit row, target flat, recipients 2, kind ONE, no text) |
| AC-15.1 | ✅ | `BulkDuesReminderIT.previewCountsFlatsSkipsAndPeople`; `BulkReminderDialog.test`; `S-F010e-bulk-reminder-*` |
| AC-15.2 | ✅ | `BulkDuesReminderIT.sendRemindsTheRestListsSkipsWritesOneAuditAndARepeatChangesNothing`; `BulkReminderDialog.test`; `S-F010e-bulk-reminder-result-en-*` |
| AC-15.3 | ✅ | `BulkDuesReminderIT.moreThan500FlatsAreRefused`; `BulkReminderDialog.test` (TOO_MANY_FLATS text) |
| AC-15.4 | ✅ | `BulkDuesReminderIT.twoPressesAtTheSameTimeRemindNoFlatTwice`, repeat in `sendRemindsTheRest…` |
| AC-15.5 | ✅ | `BulkDuesReminderIT.sendRemindsTheRest…` (one BULK audit row, none on repeat) |
| AC-16.1 | ✅ | `DuesReminderJobIT.dueSoonOncePerBillThreeDaysBefore` |
| AC-16.2 | ✅ | `DuesReminderJobIT.overdueOnTheFirstOverdueDayThenEvery7DaysNeverWithin24HoursOfAnother`; `BillingNotificationAudienceIT` (overdue as each person sees it) |
| AC-16.3 | ✅ | `DuesReminderJobIT.offSendsNothingAndSwitchingOnSendsNoPastDays` |
| AC-16.4 | ✅ | `DuesReminderJobIT.dueSoon…` / `overdue…` ("twice the same day writes nothing more") |
| AC-16.5 | ✅ | `DuesReminderJobTest.oneSocietyFailingDoesNotStopTheNext` |
| AC-16.6 | ✅ | `DuesReminderJobIT.paidBeforeProcessingMeansNoReminder` |
| AC-16.7 | ✅ | `NotificationTimingIT.twoThousandFlatsOverdueRemindersWithinFiveMinutes` (job 1.0 s, 2,400 inbox items after 44.1 s; limit 5 min) |
| AC-17.1 | ✅ | `MoneyHooksIT.aBillRunRequestsOneBillIssuedPerBillAndARepeatAddsNone` |
| AC-17.2 | ✅ | `MoneyHooksIT.aPaymentIsAnnouncedOnceAndItsReversalShowsTheKindNotTheReason` |
| AC-17.3 | ✅ | same test (kind as a label in the Recipient's language, never the reason) |
| AC-17.4 | ✅ | `MoneyHooksIT.onlyAnAutomaticRunThatFailsAlertsTheCommitteeOncePerDay` |
| AC-17.5 | ✅ | `BillingNotificationAudienceIT.theSocietySwitchesApply` |
| AC-17.6 | ✅ | `BillingNotificationAudienceIT.theSocietySwitchesApply`, `billsAndPaymentsReachOnlyThoseWhoMaySeeThem` |
| AC-17.7 | ✅ | `BillingNotificationAudienceIT` (family never gets money, even when the rule names FAMILY) |

### 11.6 Results (one full run, 2026-12-21)
| Check | Result |
|---|---|
| Backend `mvn -q verify` on `bdca048` code (+ T-E6, no backend change) | unit 641 run, 0 failed; IT 1010 run, **1 failed** (`NotificationTimingIT` inbox 100.9 s > 60 s, machine shared with the browser stack and `pnpm test`), 1 skipped (old `PeopleTesterIT` skip). Re-run of `NotificationTimingIT` alone: 2 of 2 green (inbox 45.7 s) |
| `MoneyTextsHostileTest` (added after the full run) | 21 of 21 |
| `pnpm test` | shared 503, mobile 219 (32 suites), web 308: all passed (the first run failed on `i18n/keys.test.ts`: `sendReminder.last`/`sent` had only plural forms, fixed in `5416205`; one later run had the slow key test time out under load, passed on the next run and alone) |
| `pnpm typecheck`, `pnpm lint`, `pnpm format:check` | clean |
| Browser | `dev-f010-e.spec.ts` 1 of 1 on a new database `hsp_f010_dev5` (jar as `hsp_app`, `next start`): S-40 and S-41 fit 390 and 1280 px in en, hi, mr; send once, 24 h rule, bulk with skips. Servers stopped by PID (web 16468, backend 21800), database dropped |
| After the product owner decisions (approved-languages default, NotificationLogIT settle) | all unit tests 662 of 662; `ProductionCookieIT`, `ProductionAttackSurfaceIT`, `ProductionProfileConfigIT`, `NotificationChannelsStartIT`, `NotificationLogIT`, `NotificationTesterIT` green; shared i18n 29 of 29 (incl. `textEncoding.tester.test.ts`) |
| AC-1.6 on CI | run `50837187792` on `06c0216`: `NotificationTimingIT` hook 730 ms = 22.1 % of a 4.0 s run (> 20 %); fixed by deviation 10; affected classes re-run green (hook 4.2 % locally); CI `50840445552` on `6cb520c` green: hook 246 ms = 8.8 %, inbox 11.3 s, Deliveries left Queued in 3.1 s |
| CI flake | run `50828196785` on `d8b2001`: backend red in `NotificationLogIT.treasurerSeesMoneyAndCommitteeOnly` (slice D test, `?status=SENT` expected 2, was 1): a Delivery was still Queued when the log was read (a background worker round claimed it in between). Fixed by waiting: new `NotificationTestSupport.processAndSettle(society, member)` processes, then sends until no Delivery of the member is Queued (at most 15 s); the assertions are unchanged (not a weakening). Green 4 of 4 locally (3 runs before the fix also green) |
| CI | `50824976730` on `5416205`: backend, frontend, e2e all green (the e2e job had been red since `c8b434e` because of the reset order, see 11.3 no. 8) |

### 11.7 Known limitations
- `NotificationTimingIT` (AC-1.6 inbox ≤ 1 min) has little room on a busy developer machine: 38 to 46 s alone, 100.9 s with a browser stack and front-end tests running at the same time. The slice A core expansion costs about 16 ms per request locally; CI is much faster. A tester running it should not run other suites at the same time.
- The bulk dialog is web only (design: mobile has `SendReminderSheet` for one flat).
- hi/mr texts of the `sendReminder` block are new drafts for the product owner to confirm at the final review (11.1); every other hi/mr text is approved (Q11).

### 11.8 Self-check
1. **Every viewer.** Recipients and amounts come from `MyDuesService.flatDues` per person: owner (all figures), owner with a "since" date (the bills of F-005 AC-16.1 plus the flat's opening dues and advance, AC-15.1 and AC-15.4; corrected at T-END, the code was right), tenant (only the bills from his move-in, never opening dues, advance or "Other dues"), family (never a money Notification), former resident and another flat (no link → no Recipient), committee (E1 to E4 need `DUES_REMIND`; the S-40 preview shows the committee's figures and is never shown to residents, R-11). Tests: `BillingNotificationAudienceIT` (5), `DuesReminderIT.onlyAdminAndTreasurerOfTheSocietyMayUseIt` (committee member and owner 403, the flat's own owner 403, another society not found), R-6a tests of T-E0. Inbox, push and e-mail texts are rendered from the same per-person Values.
2. **Trap list (design 9.3).** R-1 never twice: request keys + `ON CONFLICT`, lock `dues-reminder:<society>`, `BulkDuesReminderIT.twoPressesAtTheSameTime…`, `DuesReminderIT.sendReaches…` (same form key = same answer), `DuesReminderJobIT` twice a day; quiet hours hold `BILL_ISSUED` pushes (counted as left Queued, AC-1.6); `BILL_RUN_FAILED` automatic only (`MoneyHooksIT`); amounts at processing time (`paidBeforeProcessingMeansNoReminder`); bill-run budget (`NotificationTimingIT`); one source for wording (`reminder-text.json`, `DuesReminderTextTest`, `ReminderWordingParityTest`, `reminderText.test.ts`).
3. **Deviations** (11.3) checked against the permission table and security section: none widens access; 9 (429 refresh) shows only what the committee already sees.
4. **Inputs.** `requestKey` missing or not a UUID → 400 (`DuesReminderIT.aMissingOrBadFormKeyIsRefused`); bulk `search` max 30; band an enum; hostile Values (control and format characters, line breaks in one-line fields, `$1`, `{x}`, HTML) in every money text, every Channel, en/hi/mr: `MoneyTextsHostileTest` (21); a hostile name stays text in the dialog (`SendReminderDialog.test`). No amount is typed in slice E.
5. **Screens.** S-40 and S-41 at 390 and 1280 px in en, hi, mr (`dev-f010-e.spec.ts`, 18 screenshots); mobile sheet by component tests (phone device check with DC-10 later).
6. **Nothing weakened.** Only the three T-E0 tests (11.4), as ordered. F-004/F-005 tests: `BillingTimingIT.insertSociety` refactor (shared helper), e2e resets (11.3 no. 8); no assertion loosened.
7. **Clean push.** format:check and lint clean; CI `50824976730` green on `5416205`; CI `50832409802` green on `6fdde94` (attempt 2; attempt 1 stopped on a Maven Central HTTP 429 in the SBOM step); the run of this last notes commit is in the final report.

## 12. BUG-6 fix round (AC-1.6 with about 6,000 Recipients), developer (Opus), 2026-12-22

### 12.1 Commits
| Commit | What |
|---|---|
| `2d74bc2` | Test first: `ExpansionRowsIT` pins every column of the Notification, Inbox item and Delivery rows the expansion writes (written and green on the code before the change) |
| `aafbacc` | Rows of a batch written by one `insert ... select from unnest(arrays)` per table and 1,000 rows (`NotificationStore.insertExpansion(ExpansionRows)`, reusing the `inChunks` / `column` helper of deviation 10); the requests of a batch loaded with one query |
| `598a2bc` | `NotificationTimingTesterIT` (6,000 Recipients) switched on; numbers and limits unchanged |
| `7298710` | Recipients of a whole batch found together: `RecipientFinder.findAll` (candidates of rules of one kind from one resolver call, `FlatResidentsResolver.candidatesOfAll` = one `currentLinks` query for all flats; society switches read once; contact facts of all candidates with one query), Preferences (`ChannelPlanner.switches`) once per Category for the batch. The flush-mode change of `aafbacc` is taken out again (not needed after batching; one rule less to reason about): `ExpansionRowsIT` test renamed `aRoundInsideACallersTransactionWritesItsRowsThere` and now checks that the rows are written inside the caller's transaction and kept after its commit |

### 12.2 What did not change
- The rows written: same columns and values per Recipient (`ExpansionRowsIT`, unchanged expectations).
- Trap 1: the worker expands in its own transaction; `requestNow` still expands one request through `expand(request, values)` in the caller's transaction (by design).
- Failure handling: a Template error fails only its request (rendered per request before any row is added). Any other error fails the batch transaction, which is then tried one request at a time, as before.
- Each request gets the same Recipients as alone: rules are grouped by kind only to ask the resolver once; each rule keeps the links of its own flat and relations; Preferences are looked up per member, so sharing the lookup per Category gives each request the same answer.

### 12.3 Results (fix-round rule, product owner 2026-12-22: no local full run, CI is the full run)
| Check | Result |
|---|---|
| Notification package locally (`com/hsp/notification/**`, unit + IT, timing tests excluded) | 187 IT, 0 failed, 0 skipped; unit tests 0 failed |
| `NotificationTimingTesterIT` alone (6,000 Recipients, 2,000 flats) | hook 423 ms = 2.7 % (≤ 20 %), **inbox 53.1 s for 6,000 items (≤ 60 s; was 63.5 s and 66.4 s)**, 6,000 Deliveries left Queued in 25.2 s. 11.5 % under the limit, so run once (rule: repeat only within 10 %) |
| Full run | CI run `50956576148` cancelled by the next push; run `50956739718` stopped before the tests at the osv-scanner step: new Critical GHSA-hjgg-fgrg-v37h in `tomcat-embed-core` 11.0.27 (published overnight, not from this change). Fixed by Spring Boot 4.2.0 → 4.2.1 (patch, within ADR-003; brings Tomcat 11.0.30); locally 662 unit + `ProductionCookieIT`, `ProductionAttackSurfaceIT`, `ExpansionRowsIT`, `NotificationLogIT` (34 IT) green. Full run = CI of the Boot 4.2.1 commit |

### 12.4 AC-1.6 row (replaces the 11.5 row)
| AC | Status | Evidence |
|---|---|---|
| AC-1.6 | ✅ | `NotificationTimingTesterIT` 6,000 Recipients alone: inbox 53.1 s, hook 2.7 %, Deliveries 25.2 s; `NotificationTimingIT` (2,400) unchanged; CI as in 12.3 |

### 12.5 Known limitation
- 53.1 s of 60 s on the local machine with nothing else running: the margin is about 7 s. On a busy machine it will still go over (11.7); CI is much faster. Next cheaper step if ever needed: render Templates once per distinct Value set (most Recipients of a notice share theirs).

### 12.6 Self-check
1. BUG-6 (Major) addressed: ✅ (12.3). 2. Nothing weakened: `ExpansionRowsIT` pins the rows; the one renamed test checks the behaviour that still exists (rows inside the caller's transaction), the removed assertion was about the flush mode the fix no longer changes. No F-004, F-005 or slice A to E test changed. 3. Registry: `NotificationStore` row updated. 4. No migration, `com.hsp.common`, security config or `packages/shared` change: no local full run needed.

### 12.7 CI gates that turned red overnight (not from BUG-6)
| Run | Cause | Fix |
|---|---|---|
| `50956739718` | osv-scanner: Critical GHSA-hjgg-fgrg-v37h in `tomcat-embed-core` 11.0.27 | Spring Boot 4.2.0 → 4.2.1 (Tomcat 11.0.30), `d26b9ff` |
| `50959447429` | backend tests green (1,026 IT, 0 failed); `pnpm audit`: two new High advisories in build/test tooling: `plist` < 5.0.1 (GHSA-rwwr-mcmf-whxp, via Expo `xcode` / `simple-plist`) and `parse5` < 8.1.1 (GHSA-wp8c-jm64-5g84, via jsdom in jest); e2e: Maven Central HTTP 429 (temporary) | root `pnpm.overrides` `plist@<5.0.1` → `^5.0.1`, `parse5@>=7.0.0 <8.1.1` → `^8.1.1` (same way as the existing `glob` / `minimatch` overrides). Both are ESM with a `default` export, loaded by `require` on Node 24: `simple-plist` parses a plist, jsdom tests run. `pnpm audit` clean; `pnpm test` shared 503, web green, mobile 219 of 219 (one run had `RecordPaymentScreen.test` AC-3.1 fail on a payer name not yet filled under full load; alone 3 of 3 and the mobile suite again 219 of 219 green: timing, not the overrides) |

### 12.8 Final CI
CI `50961376465` on `c25eef5`: **backend, frontend, e2e green** (backend 1,026 IT, 0 failed, 1 old skip). On CI with the other ITs: `NotificationTimingTesterIT` (6,000) hook 4.2 %, **inbox 52.5 s** (≤ 60 s), Deliveries Queued 11.9 s; `NotificationTimingIT` (2,400) hook 10.1 %, inbox 40.5 s, reminder job 2,400 items after 12.2 s. Note: CI gave 52.5 s, about the same as the local 53.1 s, so the margin on CI is also about 7 s (12.5), not more as 11.7 expected.

## 13. T-END (with the slice E review additions E5), developer (Opus), 2026-12-22

### 13.1 Tasks and commits
| Task | Status | Commit |
|---|---|---|
| T-END-S7: SEC-7 fix, reason `NO_LONGER_LINKED`, one links query per claimed batch, push-held and retry cases, `sec7_…` turned round | ✅ | `7233902` |
| T-END-AC56: AC-5.6 over every money type and every Channel (inbox, push, e-mail), hostile Values | ✅ | `3ba3934` |
| OBS-2 catcher guard by address class (B4 e) | ✅ | `c5d6c61` |
| Log type cell as a visible, keyboard-usable link; T-END-S40 recipients column at 1280 px | ✅ | `3570caa` |
| One Playwright flow (Treasurer reminder → owner inbox → Open → My dues; tenant own amount) + 22 screenshots | ✅ | `5bc0056` |
| Registry, README, design 3.5 reason list, dev notes 11.8 no. 1 wording, `ExpansionRowsIT` reads inside the caller's transaction | ✅ | `a0f6185` |
| Notes, plan, handoff | ✅ | this commit |

### 13.2 Files
**Backend (main):** `flat/repository/FlatLinkRepository.java` (`findCurrentLinksBetween`, `CurrentLinkRow`), `flat/service/FlatRecipients.java` (`currentRelationsBetween`, `FlatMember`), `notification/store/NotificationStore.java` (`ClaimedDelivery` + `category`, `flatId`, `audienceRelations`), `notification/api/DeliveryReason.java` (+ `NO_LONGER_LINKED`), new `notification/delivery/LinkChecks.java`, `notification/delivery/DeliveryWorker.java`, `notification/delivery/NotificationDispatcher.java`, `notification/config/NotificationChannelGuard.java`.
**Backend (tests):** new `notification/delivery/LinkChecksTest.java` (5), new `billing/MoneyDeliveryLinkIT.java` (4), new `billing/MoneyContactFreeIT.java` (1), new `notification/config/NotificationChannelGuardAddressTest.java` (6), `notification/email/EmailComposerTest.java` (+ `noMobileNoOtherResidentName`, 21 cases), `billing/MoneySecurityTesterIT.java` (sec7 turned round), `notification/ExpansionRowsIT.java` (one more assertion).
**Shared:** `api/openapi.json`, `api/schema.d.ts` (`pnpm api:sync`), `i18n/locales/{en,hi,mr}.json` (`deliveryReason.NO_LONGER_LINKED`), new `i18n/deliveryReason.test.ts`.
**Web:** `components/notifications/NotificationLogScreen.tsx` (+ test, 2 new), `components/payments/SendReminderDialog.tsx` (+ test, 1 new), new `e2e/dev-f010-end.spec.ts`, `screenshots-dev/S-F010end-*.png` (22).
**Mobile:** none (the mobile reason labels come from the shared locale files; no exhaustive switch on the reason in mobile code).
**Docs:** `docs/FEATURE_REGISTRY.md`, `README.md`, `02-design.md` (3.5 reason list), this file (11.8 no. 1).
**No migration:** the `delivery.reason` check is the pattern `^[A-Z][A-Z0-9_]{1,29}$` (V-slice A), so `NO_LONGER_LINKED` needs no schema change.

### 13.3 Reuse
Reused: `FlatRecipients` port (extended, no new port), `NotificationCatalogue.isRelationBound`-style rule of `InboxItemRepository.VISIBLE` (empty `audience_relations` = any current link), `DeliveryWorker.finish(...)` skip path of E-17 `PERSON_NOT_ACTIVE`, `ResidentWorldSupport`, `@PushTest`, `ScriptedEmailSender` / recording push, `StartupSettingsGuard.isStrict`, e2e helpers of `dev-f005-*` specs. New reusable: `LinkChecks` (registry: yes), `FlatRecipients.currentRelationsBetween` (registry row extended), `deliveryReason.test.ts` (contract/locale completeness check, registry: yes).

### 13.4 SEC-7 behaviour
- For each claimed batch, `LinkChecks.round` collects the Deliveries whose Notification has a flat **and** a relation-bound Category (today `BILLS_PAYMENTS`). None → no query. Otherwise **one** query `flat_link where flat_id in (...) and member_id in (...) and moved_out_on is null`; results are keyed by the exact (flat, member) pair, so one batch never mixes flats, people or societies (`LinkChecksTest.eachDeliveryIsMatchedByItsOwnFlatAndMemberOnly`).
- A Delivery is skipped (`SKIPPED`, attempt `NOT_SENT`, reason `NO_LONGER_LINKED`) when the person has no current link to that flat, or, when the Notification stored `audience_relations`, none of the held relations is among them (owner → tenant of the same flat on an owner-only reminder). Same rule as `InboxItemRepository.VISIBLE`.
- Order: `PERSON_NOT_ACTIVE` (E-17) is checked first; a person with no link left anywhere becomes inactive and keeps that reason.
- Applies to e-mail and push, in the worker and in the dispatcher (`requestNow`) paths, to a push held in quiet hours (checked when released) and to a retry after a temporary failure (checked on every claim).
- Not affected: notices, `ACCOUNT`, `COMMITTEE_ALERTS`, every Notification without a flat (`MoneyDeliveryLinkIT.A`, `LinkChecksTest`).
- Shown in the log as "E-mail: Skipped (No longer linked to the flat)" / hi / mr labels.

### 13.5 Test turned round on purpose (Manager E4 a / E5)
Only `MoneySecurityTesterIT.sec7_aMoneyDeliveryQueuedBeforeTheOwnerLinkEndedIsStillSentAfterIt` → renamed `sec7_aMoneyDeliveryQueuedBeforeTheOwnerLinkEndedIsSkippedAfterIt`; it now expects `SKIPPED` / `NO_LONGER_LINKED` and no e-mail call. Its set-up is unchanged. No other test was deleted, disabled or loosened; F-004 / F-005 and slice A to E assertions untouched.

### 13.6 How to run
- Backend classes: `cd backend && mvn -q -Dtest=LinkChecksTest,EmailComposerTest,NotificationChannelGuard*Test -Dit.test=MoneyDeliveryLinkIT,MoneyContactFreeIT,MoneySecurityTesterIT,ExpansionRowsIT -Dsurefire.failIfNoSpecifiedTests=false verify`.
- Playwright flow (as the earlier dev specs): new empty database (e.g. `hsp_f010_end`), backend jar with `SPRING_PROFILES_ACTIVE=local`, `DB_USERNAME=hsp_app` after the setup command creates the schema, Mailpit on 8025, web `pnpm --filter web build && pnpm --filter web start`, then `pnpm --filter web exec playwright test e2e/dev-f010-end.spec.ts`. The spec resets in order `delivery_attempt, delivery, inbox_item, notification, notification_request` before billing and flats; seeds `seed-billing.sql` plus its own Treasurer `+919000000705`. Test users: Admin seed, Treasurer 9000000705, owner Bela 9000000702 (BL-102), tenant Vikram 9000000703; login codes from Mailpit / log as in earlier specs.

### 13.7 Results
| Run | Result |
|---|---|
| Classes per task | `LinkChecksTest` 5/5, `MoneyDeliveryLinkIT` 4/4, `MoneySecurityTesterIT` 5/5, `MoneyContactFreeIT` 1/1, `EmailComposerTest` 28/28, `NotificationChannelGuardAddressTest` 6/6 + `NotificationChannelGuardTest` 4/4, `ExpansionRowsIT` 2/2, shared i18n 33/33, web log + dialog 13/13 |
| Timing alone after SEC-7 (nothing else running) | `NotificationTimingIT`: hook 383 ms = 2.8 %, inbox 2,400 in 49.1 s, Deliveries 10.7 s, reminder job 585 ms (2,400 items after 39.7 s). `NotificationTimingTesterIT`: hook 2.8 %, **inbox 6,000 in 57.6 s** (within 10 % of 60 s, so repeated alone once: **51.6 s**, hook 2.7 %), Deliveries 25.2 s (same as before SEC-7). The inbox figure measures the expansion path, which SEC-7 does not touch; the noise is the machine (B-047 watch item) |
| Full backend `mvn verify` (15:45 min, nothing else running) | unit **661 run, 0 failed**; IT **1,036 run, 0 failed, 1 skipped** (old `PeopleTesterIT` skip); BUILD SUCCESS. In the suite: `NotificationTimingTesterIT` inbox 23.6 s, `NotificationTimingIT` inbox 16.1 s |
| `pnpm test` | shared 507 / 48 files, mobile 219 / 32 suites, web 311 / 54 files: all passed |
| `pnpm lint`, `pnpm typecheck`, `pnpm format:check` | 0 errors each |
| `pnpm audit --audit-level high` | no known vulnerabilities |
| Playwright `dev-f010-end.spec.ts` | 1/1 passed, three runs, on new DB `hsp_f010_end` (dropped afterwards) |
| CI | `50986653009` on `37413f9`: **backend, frontend, e2e green** (unit 661, IT 1,036, 0 failed, 1 old skip). On CI: `NotificationTimingTesterIT` inbox 15.7 s for 6,000 (hook 4.8 %), `NotificationTimingIT` inbox 32.8 s for 2,400 (hook 9.6 %), reminder job 2,400 items after 10.8 s |

Unit count note: 661 is the number of `*Test` classes' tests run by surefire. Earlier notes said 662 because 4 stale IT reports from 2026-12-21 were lying in `target/surefire-reports`; the 4 ITs (InboxIT, NotificationProcessingIT, NotificationRequestIT, NotificationTesterIT) run under failsafe and are in the 1,036.

### 13.8 T-END acceptance criteria
| ID | Status | Evidence |
|---|---|---|
| AC-5.6 (no mobile number, no other resident's name) over every money type and every Channel | ✅ | `EmailComposerTest.noMobileNoOtherResidentName` (7 money types × en/hi/mr, hostile Values, From / subject / text / HTML / inbox / push texts); `MoneyContactFreeIT` (BILL_ISSUED, DUES_DUE_SOON, DUES_OVERDUE, PAYMENT_RECORDED + reversal, DUES_REMINDER × IN_APP / PUSH / EMAIL for owner and tenant; BILL_RUN_FAILED to Treasurer / Admin) |
| AC-18.5 (audit `DUES_REMINDER_SENT`, `NOTIFICATION_SETTINGS_CHANGED`, `EMAIL_CONFIRMED` with who and when) | ✅ | `DuesReminderIT.sendReachesEachPersonOnceAndTheSameFormAgainGivesTheSameAnswer`; `SocietyNotificationSettingsIT.concurrentChangeAndAudit`; `EmailConfirmationIT.rightWrongAndFiveWrong` |
| AC-18.7 (429 with message and retry time for every limited action) | ✅ | `EmailConfirmationIT.fourthCodeInAnHourIs429WithRetryAt`; `TestNotificationIT.fourthInAnHourRefused`; `DuesReminderIT.aSecondReminderWithin24HoursIsRefusedWithTheNextTime` |
| AC-19.3 (strict profiles refuse the mail catcher), OBS-2 by address class | ✅ | `NotificationChannelGuardAddressTest` (loopback / any-local / link-local literals, names resolving there, `*.localhost`, prod / staging / no profile refuse, local / test / dev start, private relay allowed); `NotificationChannelGuardTest` unchanged |
| AC-13.1 log type cell as link (B4) | ✅ | `NotificationLogScreen.test.tsx` (underline, focus ring, href, Tab); Playwright focus + Enter → `/notification-log/<id>`; `S-F010end-S39-*` |
| AC-14.2 / T-END-S40 recipients column at 1280 px | ✅ | `SendReminderDialog.test.tsx` (layout test); `S-F010end-S40-{en,hi,mr}-{390,1280}.png` |
| AC-14.3 / AC-14.4 / AC-4.6 flow (Treasurer → owner inbox → Open → My dues; tenant own amount) | ✅ | `web/e2e/dev-f010-end.spec.ts` |
| SEC-7 (E5) | ✅ | `MoneyDeliveryLinkIT` A to D (e-mail, owner → tenant change, push held in quiet hours, retry after `PROVIDER_BUSY`, still-linked persons sent, notices and no-flat items sent); `LinkChecksTest`; `MoneySecurityTesterIT.sec7_…IsSkippedAfterIt` |
| `NO_LONGER_LINKED` in every reason list | ✅ | backend enum; contract (4 enums) via `pnpm api:sync`; `deliveryReason.test.ts` (contract = locales en / hi / mr); design 3.5; no DB change needed (pattern check) |
| Registry, README | ✅ | `docs/FEATURE_REGISTRY.md` (section "F-010 T-END" + rows 185, 216, 230, 266); `README.md` (catcher guard, NO_LONGER_LINKED runbook) |
| Dev notes 11.8 no. 1 wording | ✅ | 11.8 no. 1 |
| `ExpansionRowsIT` (E4 f) | ✅ | `aRoundInsideACallersTransactionWritesItsRowsThere` now reads the row inside the caller's transaction (2/2) |
| `NotificationTimingTesterIT` green | ✅ | 13.7 (51.6 to 57.6 s alone, 23.6 s in the suite) |

### 13.9 Deviations
1. The SEC-7 check is also applied in `NotificationDispatcher` (`requestNow` path), not only the worker, so no path sends a money message to an unlinked person.
2. Ending a person's **last** link makes them not Active (F-003), so `PERSON_NOT_ACTIVE` wins; the SEC-7 tests keep the seller Active through a second flat and show `PERSON_NOT_ACTIVE` separately (Fred in test C).
3. `NotificationChannelGuard` problem text changed to "local mail catcher or a local address"; a host that cannot be resolved at start does not stop the start (only names and addresses known to be local do). Never repeats the host in the message.
4. The log type column is `nowrap` (at 1280 px "Dues reminder" wrapped).
5. The e2e reason screenshots (S-39 with `NO_LONGER_LINKED`) mark one Delivery by SQL for display only; the behaviour itself is proved by `MoneyDeliveryLinkIT`.

### 13.10 Known limitations
- AC-1.6 margin unchanged (B-047): 51.6 to 57.6 s alone on this machine.
- The catcher guard resolves the mail host once at start; a DNS change later is not seen (same as before for names).
- hi / mr `NO_LONGER_LINKED` labels are drafts (Q-E1): hi "अब फ़्लैट से जुड़े नहीं", mr "आता फ्लॅटशी जोडलेले नाही".

### 13.11 Self-check
1. **Every viewer:** owner, owner with since date, tenant, family, R-6a former owner now tenant (`MoneyDeliveryLinkIT.B`, slice E tests), former resident (test C Fred, `PERSON_NOT_ACTIVE`), other flat (A: Otto's flat-2 reminder still sent), committee (Treasurer sends, BILL_RUN_FAILED); family gets no money messages (`MoneyContactFreeIT`). ✅
2. **Trap list (Manager E4/E5 "watch out"):** non-relation-bound Categories untouched (A, `LinkChecksTest`); one query per batch (`LinkChecksTest`); timing green (13.7). ✅
3. **Deviations vs permissions:** none widens what anyone sees; SEC-7 only removes sends. ✅
4. **Inputs:** hostile Values (control, format, HTML, mobile-like digits) in `EmailComposerTest` and `MoneyContactFreeIT`. ✅
5. **Screens:** S-39 and S-40 at 390 and 1280 px in en, hi, mr (`screenshots-dev/S-F010end-*`), no text cut off; link keyboard-usable. ✅
6. **Nothing weakened:** only `sec7_…` turned round (13.5). ✅
7. **Clean push:** format:check and lint 0; CI `50986653009` green on all three jobs (this notes-only push follows it; its run is named in the handoff). ✅

## 14. BUG-7 fix round (B-047 remedy, AC-1.6 inbox timing on CI), developer (Opus), 2026-12-22

### 14.1 Commits
| Commit | What |
|---|---|
| `ce9ffc5` | Test first: `RenderOnceIT` (one batch of five requests of two flats: own language and own Values per Recipient, the same text for the same language and Values, a hostile Value cleaned for all and warned about once per request, no Value of another request, a Template error fails only its own request) and `FlatLinkRowsIT` (the batched link reads give the same answer as the joined queries and as the one-member read). Both green on the code **before** the change (run with `src/main` stashed) |
| `ca9a958` | Render each Template set once per distinct (language, Values) of a request (`NotificationProcessor.RenderKey`, a map local to one request); the money audience reads bills, payments and viewer links once per batch (`NotificationAudience.refineAll`, default = `refine` one by one; `RecipientFinder.findAll` hands the requests of one audience over together) |
| `778ab03` | The two link reads of the expansion read the link table alone and add flats, wings and tenancies by id (`FlatRecipients.currentLinks`, `FlatBillingFacts.billViewerLinks(Collection)`; new `FlatLinkRepository.findCurrentOfFlatIds` / `findCurrentLinkRowsOfMembers`, `FlatRepository.findLiveIds` / `findLabelRows`, `TenancyRepository.findMoveInDates`; read-only `FlatLink.flatId` / `tenancyId`; the unused `findCurrentViewerLinks` removed) |
| this commit | Notes, registry, plan (F-010 status, B-047, risk row), handoff |

### 14.2 Where the time went (measured before changing anything)
Method: temporary nanosecond counters around every step of `NotificationProcessor.processBatch` / `expandClaimed` / `expandAll` / `expandOne`, `RecipientFinder.findAll`, `BillingNotificationAudience.refine`, the three inserts of `NotificationStore.insertExpansion` and the commit (a `TransactionSynchronization`), plus `EXPLAIN (ANALYZE, BUFFERS)` of the inserts and of the link query, the Hibernate SQL (`spring.jpa.show-sql`, one run) and `pg_stat_user_tables` at the start of the expansion. `NotificationTimingTesterIT` alone, nothing else running. All of it removed before the commits (`git grep tmpprof` empty; logs in `backend/target/bug7-prof-*.log`, not committed).

| Step (6,000 Recipients, 2,000 requests, 40 batches) | Before (old code) | Audience already batched, old link query, unlucky plan (two runs) | After |
|---|---|---|---|
| claim + load requests + read Values | 0.6 s | 0.4 s | 0.3 s |
| Recipients: candidates (`flat_link` ⋈ `flat`, one query per batch) | 0.4 s | **32.4 to 33.7 s** (about 1 s per batch, three batches 7.7 to 8.2 s, then 5 ms each once autovacuum had analysed `flat_link`) | **0.5 s** (stable) |
| Recipients: contact facts | 0.7 s | 0.4 s | 0.35 s |
| Money audience (`BillingNotificationAudience`): one `bills.findById` + one viewer-links join **per request** (4,000 queries) | **18.2 s** (bill 6.8 s, links 11.1 s) | (already batched in these runs) | **1.0 to 1.1 s** (one bills query + three one-table link queries per batch) |
| Preferences | 0.25 s | 0.2 s | 0.2 s |
| Rendering (6,000 renders before; 2,000 after: the Recipients of one flat share language and Values) | 0.7 s | 0.13 s | 0.17 s |
| Rows written (`insertExpansion`, 3 statements per batch) | 9.5 s | 6.4 s | 6.3 to 6.5 s |
| Flush (50 request updates) + commit | 2.1 s | 2.3 s | 2.3 s |
| **Inbox (the test's figure)** | **33.0 s** | **43.4 s / 45.5 s** | **11.5 s / 11.9 s** (profiled), **12.0 s** (clean code, see 14.6) |

Findings:
1. **Rendering was never the main cost** (0.7 s of 33 s). It is now done once per distinct (language, Values) of a request, as B-047 asked, but that saves well under a second.
2. **The money audience did two queries per request** (bill, viewer links), 4,000 round trips for 2,000 requests: 18 s alone. Now one query each per batch.
3. **The CI variance (15.7 to 64.0 s on the same code) is the query planner, not CI load.** The candidates query of `FlatResidentsResolver` (`FlatRecipients.currentLinks` → `select l from FlatLink l where l.flat.id in :flatIds`) is turned by Hibernate into `flat_link join flat ... where flat.id in (...)` (it joins because `Flat` has a `@SQLRestriction`). The test loads 6,000 links, 6,000 people and 2,000 flats moments before the expansion; until autovacuum analyses those tables (`last_autoanalyze` was null at the start of the expansion), the planner believes `society_id = <this society>` matches about one row and drives the join through `ix_flat_link_member (society_id, member_id)`, so each batch reads all 6,000 links of the society for each of its flats: 1 s per batch, 8 s with the generic plan of the prepared statement. Whether autovacuum runs before, during or after the expansion is chance, which is exactly the spread seen on CI (and the "alone is slower than in the suite" puzzle of 13.7). The same query by hand on the same data took 2.5 ms (custom plan) and 6.7 ms (generic plan) because it had no join. The viewer-links join of the audience (`flat_link ⋈ flat ⋈ wing ⟕ tenancy`) had the same exposure (inner `flat` via `ix_flat_society_wing`). Both are now one-table reads by id; with any statistics the worst plan is one scan of the society's own rows per batch. A big society right after a flat import (F-003) can hit the same planner state in production, so this is a product fix, not a test fix.
4. The remaining local cost is the three inserts (55 %) and the commit (20 %): per statement about 55 ms on the client against 12 to 24 ms on the server (`EXPLAIN ANALYZE` of a 150-row insert into `inbox_item`, four foreign-key checks per row included); the rest is Docker Desktop's network path on Windows (`select 1` about 1 ms). The rows themselves must stay exactly the same (`ExpansionRowsIT`), and the foreign keys are schema, so this is left as is. On CI (Linux) it is much cheaper (14.7).

### 14.3 CI isolation (checked, no change)
`.github/workflows/ci.yml` runs one `./mvnw -B verify` in the backend job; the frontend and e2e jobs run on their own runners. `backend/pom.xml` has no `forkCount`, `parallel` or `junit-platform.properties`: failsafe runs every IT class one after the other in one JVM. So nothing runs beside the timing tests; they only share the one PostgreSQL container with the rows of earlier tests, which is what made the planner state (14.2 no. 3) matter. An extra isolated failsafe execution or `@Isolated` would not change that (the planner problem was inside the test's own set-up), so I made no CI change. The numbers and limits of `NotificationTimingTesterIT` and `NotificationTimingIT` are unchanged; neither file was touched.

### 14.4 What did not change
- The rows written: `ExpansionRowsIT.theExpansionWritesTheseRows` unchanged and green (every column of every Notification, Inbox item and Delivery).
- Trap 1: the worker still expands in its own transaction; `requestNow` still expands its one request in the caller's transaction (`ExpansionRowsIT.aRoundInsideACallersTransactionWritesItsRowsThere` green).
- No mixing: the render map lives inside one request (`expandOne`), never across requests, flats or societies. Its key is the Recipient's stored language plus every Value he gets (the request's merged with his own per-person Values, compared by content); a stricter key can only cost an extra render, never give another person's text. `refineAll` decides each request only from its own flat, Source and candidates: viewer links are keyed by member and filtered to the request's flat (as before), the bill or payment is the one its own Source names. One batch is one society (worker per society, row-level security). `MoneySecurityTesterIT.oneBatchNeverMixesRecipientsRelationsFiguresContactsOrPreferences` (owner of one flat and tenant of another in the same batch, own figures per flat) green.
- Failure handling: a Template error still fails only its request (`RenderOnceIT`, `NotificationProcessingIT.brokenTemplate…`); any other error still fails the batch, which is then tried one request at a time.
- Same answers of the link reads: a link of a deleted flat (or wing, for viewer links) gives nothing, a Tenant link without its own date takes the tenancy's date, family and ended links are left out (`FlatLinkRowsIT`, green on the old and the new code).
- No migration, no `com.hsp.common`, no security config, no `packages/shared` change; no API change.
- No test changed, deleted, disabled or loosened (`git diff 695425b -- backend/src/test` shows only the two new files).

### 14.5 Tests added
- `backend/src/test/java/com/hsp/notification/RenderOnceIT.java` (1 test): see 14.1.
- `backend/src/test/java/com/hsp/flat/FlatLinkRowsIT.java` (1 test): see 14.1.

### 14.6 Results (fix-round rule: affected classes and packages locally, CI is the full run)
| Run | Result |
|---|---|
| New tests on the old code (`src/main` stashed) | `RenderOnceIT` 1/1, `FlatLinkRowsIT` 1/1 |
| Packages `com.hsp.notification`, `com.hsp.flat`, `com.hsp.billing` (IT, timing tests excluded) + unit `notification`, `flat`, `billing`, `common`, root | IT **648 run, 0 failed, 0 skipped** (incl. `MoneySecurityTesterIT` 5, `MoneyTypesTesterIT` 8, `NotificationStoreBulkTesterIT` 5, `MoneyDeliveryLinkIT` 4, `MoneyDeliveryLinkTesterIT` 2, `ExpansionRowsIT` 2, `RenderOnceIT` 1, `FlatLinkRowsIT` 1); unit 625, 0 failed |
| All unit tests | **661 run, 0 failed** |
| `NotificationTimingTesterIT` alone (nothing else running, JaCoCo on as in CI) | run 16.2 s, hook 455 ms = 2.9 %, **inbox 11,972 ms for 6,000** (was 37.0 to 57.6 s), 6,000 Deliveries out of Queued in 28.7 s. 80 % under the limit: not repeated |
| `NotificationTimingIT` alone | hook 3.4 %, **inbox 11,474 ms for 2,400** (was 49.1 s), Deliveries 11.9 s; reminder job 600 ms, 2,400 items after 23.2 s (was 39.7 s; limit 5 min). Not repeated |

### 14.7 CI
| Run | Commit | Result | `NotificationTimingTesterIT` (6,000) | `NotificationTimingIT` (2,400) |
|---|---|---|---|---|
| `51028522416` | `778ab03` (code) | **backend, frontend, e2e green**; unit 661, IT 1,040 (0 failed, 1 old skip), e2e 102 passed | hook 4.3 %, **inbox 4,252 ms**, Deliveries 11.7 s | hook 8.9 %, **inbox 2,466 ms**; reminder items after 8.4 s |
| `51031217518` | `0179995` (notes) | attempt 1: backend stopped at the osv-scanner step, Maven Central **HTTP 429** while fetching the CycloneDX plugin (outside cause, no test ran); failed job re-run: attempt 2 **backend, frontend, e2e green**; unit 661, IT 1,040 (0 failed, 1 old skip), e2e 102 passed | hook 4.3 %, **inbox 4,261 ms**, Deliveries 11.6 s | hook 7.6 %, **inbox 2,490 ms**; reminder items after 8.5 s |

Before, on CI with the same tests: 15.7, 49.1, 59.1, **64.0 (red)**, 55.9, 48.2, 50.4 s for 6,000 and 5.4 to 40.6 s for 2,400.

### 14.8 AC-1.6 row (replaces 12.4) and BUG-7
| ID | Status | Evidence |
|---|---|---|
| AC-1.6 | ✅ | `NotificationTimingTesterIT` (6,000 Recipients) alone: inbox 12.0 s, hook 2.9 %, Deliveries 28.7 s; CI `51028522416`: inbox 4.3 s, hook 4.3 %, Deliveries 11.7 s; CI `51031217518`: inbox 4.3 s, hook 4.3 %, Deliveries 11.6 s. `NotificationTimingIT` (2,400) alone 11.5 s, CI 2.5 s. Limits and numbers unchanged |
| BUG-7 (Major) / B-047 | ✅ | 14.2 (cause), 14.1 (fix), 14.7 (CI under 54 s on both runs, with wide margin), `RenderOnceIT`, `FlatLinkRowsIT`; no test weakened |

### 14.9 Deviations and known limitations
- Deviation (from the B-047 wording "render each Template once per distinct Value set"): done, but it was not the cause. The real causes (per-request audience queries, join plans on fresh statistics) are fixed too, writing the same rows. Recorded here for the Manager.
- `NotificationAudience` gained a default method `refineAll` (SPI addition, backwards compatible: an audience that only has `refine` works as before).
- `FlatLink` gained two read-only column copies (`flatId`, `tenancyId`), only used in queries; no schema change.
- The one-member `FlatBillingFacts.billViewerLinks(UUID)` (screens) still navigates the entity; a link of a deleted flat there throws as before (a flat with people cannot be deleted through the API). Not part of BUG-7, not changed.
- Remaining local cost is insert/commit transport on Docker Desktop (14.2 no. 4).

### 14.10 Self-check
1. **Every viewer:** unchanged rules; owner, owner with since date, tenant (own date and tenancy date), family, former (ended link), other flat, other society: `FlatLinkRowsIT`, `MoneySecurityTesterIT`, `MoneyTypesTesterIT`, `BillingNotificationAudienceIT`, `MoneyDeliveryLink*IT` green. ✅
2. **Trap list:** trap 1 (worker in its own transaction, `requestNow` in the caller's) ✅; no mixing of requests, flats, relations or societies ✅ (14.4); Template error alone ✅; same rows ✅.
3. **Deviations vs permissions:** none widens anything; the link reads give the same answers (proven on old and new code). ✅
4. **Inputs:** hostile Value (bidi override, zero-width space, markup) in `RenderOnceIT`; the existing hostile-Value tests green. ✅
5. **Screens:** none changed. n/a
6. **Nothing weakened:** no test file changed; two added. ✅
7. **Clean push:** pre-commit hook ran on each commit; `pnpm format:check` clean; CI `51028522416` and `51031217518` (attempt 2 after a Maven Central 429) green on all three jobs. ✅
