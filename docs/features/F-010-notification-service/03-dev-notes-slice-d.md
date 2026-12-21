# F-010 Notification service — Developer notes, slice D (settings, test message, log)

Branch: `feature/F-010-notification-service-slice-d` (from `feature/F-010-notification-service` at 458263d). Written 2026-12-21.
This file is separate from `03-dev-notes.md` on purpose (parallel slices). The integrator merges it into the main notes.

## 1. Task checklist

| Task | Status | Commit |
|---|---|---|
| T-D2 Society settings N13/N14, ReminderSettingsSection | done | bb2ffd9 |
| T-D1 My settings N6/N7 (PreferenceService), NotificationSettingsSection web + phone | done | c392adc |
| T-D3 Test message N10 (sync send, 3 an hour), TestMessageSection web + phone | done | 8413831, 47ca628 |
| T-D4 Log N15/N16, NotificationLogScreen (web), FlatAccount.lastReminder | done | 620a20c |

## 2. Files

Backend (`com.hsp.notification` unless said): `service/SocietyNotificationSettingsService` (extended), `service/PreferenceService`, `service/TestNotificationService`, `service/NotificationLogService`; controllers `SocietyNotificationSettingsController`, `MyNotificationPreferencesController`, `MyTestNotificationController`, `NotificationLogController`; DTOs `SocietyNotificationSettingsView/Update`, `MyNotificationSettings(+Update)`, `TestNotificationResult`, `NotificationLogItem/Page/Details`; repository methods (`PreferenceRepository.findByMemberId`, `DeliveryRepository.findByNotificationId(In)`, `DeliveryAttemptRepository.findByDeliveryIdInOrderByStartedAtAsc`, `NotificationRepository.findLog/findInLog`, `NotificationRequestRepository.findByTypeAndRequestedByMemberIdAndCreatedAtAfter/findLastReached`); `NotificationStore.deviceCount`; `NotificationService.lastRequest` (+ `DefaultNotificationService`); `people`: `NotificationContacts.memberIdsByName`, `MemberRepository.findIdsByNamePattern`; F-005: `FlatAccount.lastReminder`, `FlatAccountService` (reads `lastRequest`).
Tests: `SocietyNotificationSettingsIT`, `NotificationSettingsPermissionMatrixIT`, `PreferencesIT`, `TestNotificationIT`, `NotificationLogIT`, `FlatAccountLastReminderIT`, `PreferenceTestCategories` (test config).
Shared: `api/notificationSettings.ts`, `api/hooks/notificationSettings.ts`, `validation/notificationSettings.ts`, `auth/menu.ts` (+test), `constants` (`NOTIFICATION_TYPES`, `DELIVERY_STATUSES`), i18n en/hi/mr, `openapi.json`, `schema.d.ts`.
Web: `ReminderSettingsSection`, `NotificationSettingsSection`, `TestMessageSection`, `NotificationLogScreen`, `NotificationLogItemScreen`, pages `notification-log/` and `notification-log/[id]`, `BillingSettingsScreen` (2 lines), `ProfileScreen` (insert), `payments/FlatAccountScreen` (last reminder row).
Mobile: `NotificationSettingsSection`, `TestMessageSection`, `ProfileScreen` (insert), `payments/FlatAccountScreen` (last reminder row).

Shared with other slices (merge care): i18n bundles, `api/index.ts`, `validation/index.ts`, `auth/menu.ts`, `constants/index.ts`, `openapi.json`/`schema.d.ts` (regenerate with `pnpm api:sync`), both `ProfileScreen`s, `BillingSettingsScreen`, `NotificationStore`, `NotificationService` interface, the repositories, `notifications-test.properties`, `MemberRepository`, `NotificationContacts`, F-005 `FlatAccount`/`FlatAccountService`.

Reuse: `ListPage`, `FilterBar`, `DetailsList`, `RequirePermission`, `AdvisoryLock`, `CallerCheck`, `AuditLog`, `ChannelPlanner` (already honours Preferences), `DeliveryWorker.sendNow`, `RecordingSender` test beans. No new Flyway migration. FEATURE_REGISTRY.md not edited (integrator): new reusable pieces are `PreferenceService`, `TestNotificationService`, `NotificationLogService`, `NotificationService.lastRequest`, `DeliveryChips`.

## 3. Deviations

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

## 4. AC table (slice D)

| ID | Status | Evidence |
|---|---|---|
| AC-9.1 | ✅ | `PreferencesIT` (categories by role), web/mobile `NotificationSettingsSection.test` (In-app always on) |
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
| AC-13.1 | ✅ | `NotificationLogIT.filtersSearchPaging`, `pagingNewestFirst`, `NotificationLogScreen.test` |
| AC-13.2 | ✅ | `NotificationLogIT.treasurerSeesMoneyAndCommitteeOnly`, screen test (Treasurer category choices) |
| AC-13.3 | ✅ | `NotificationSettingsPermissionMatrixIT` log rows (committee, resident 403), `menu.test` |
| AC-13.4 | ✅ | `NotificationLogIT.detailMaskedNoToken`, `NotificationLogItemScreen` test |
| AC-13.5 | ⚠️ | Retention job is slice A; the log window is 90 days (`NotificationLogIT`). Not re-tested here |
| AC-13.6 | ✅ | `FlatAccountLastReminderIT`, web `FlatAccountScreen.test`, mobile `DuesAndReminder.test`; `PaymentIT` unchanged and green |
| AC-18.1/18.5/18.7 | ⚠️ | Texts in en/hi/mr, 390/1280 px only by component tests, no browser (rule: no servers) |

## 5. Self-check

1. Every viewer: log N15/N16 tested as Admin, Treasurer, committee, resident (403) and a person of another society (empty); preferences and test message tested as the person only, other members unreachable (no id in the request). Details never show a full address, token or 6-digit code (`detailMaskedNoToken`).
2. Traps: sentinel filters (all categories, any flat); LIKE escape for the name search (`%`, `_` return nothing); NUL and line breaks in `search` (400/escaped); `Retry-After` and `retryAt` on 429; lock per person against two parallel test messages.
3. Deviations above do not touch the permission table.
4. Inputs: ranges, negative, empty, hostile `search` text tested; floats on ints are a global Jackson behaviour (observation).
5. Screens: component tests only (390/1280 px, hi/mr not viewed in a browser). Hi/mr bundles checked by the shared parity test.
6. Nothing weakened: no test deleted or loosened; F-004/F-005 tests unchanged (`PaymentIT` 7/7).
7. Clean push: see section 6.

## 6. Results

- Per-task ITs: `SocietyNotificationSettingsIT` 4, `NotificationSettingsPermissionMatrixIT` 4+, `PreferencesIT` 9, `TestNotificationIT` 5, `NotificationLogIT` 4, `FlatAccountLastReminderIT` 1, `PaymentIT` 7: all green.
- `pnpm test`: shared 461, web 289, mobile 196 (29 suites) all pass. The first run had 8 mobile suites time out under load; the rerun passed. `pnpm lint`, `pnpm typecheck`, `pnpm format:check` clean.
- Full `mvn -q verify`: see the final line below.
- CI run id of the last push: see the final line below.

### Final numbers (2026-12-21)
- Full `mvn -q verify` in `backend/` after the last code commit (962e0e8): exit 0, 1406 tests, 0 failures, 0 errors. (First full run found `SqlNameRulesTest` failing because a comment named the purge function; fixed in 962e0e8.)
- CI run 50769837919 on 962e0e8: frontend green, e2e green (95 passed), backend job stopped at the gitleaks step ("5 leaks found"). My own commits (458263d..HEAD) scan clean with the pinned gitleaks 8.30.1. The 5 findings are test fixtures of slice C (`ApnsPushSenderTest`, `FcmPushSenderTest`, `mobile/src/lib/push.test.ts`, commits dfd60140, 84771427, c9bdd030), seen because CI fetches all branches. The backend tests did not run in CI for this reason; slice C needs a `.gitleaksignore` entry. Not touched here.
