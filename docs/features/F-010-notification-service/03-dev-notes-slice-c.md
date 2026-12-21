# F-010 Notification service: developer notes, slice C (push)

| Item | Value |
|---|---|
| Slice | C: push (T-C1 to T-C5), built in parallel with slices B (e-mail) and D (settings, test, log) |
| Branch | `feature/F-010-notification-service-slice-c` (from `feature/F-010-notification-service` at 458263d) |
| Date | 2026-12-21 |
| Author | Developer |
| Status | Dev slice C done. Merging into `feature/F-010-notification-service` is the Manager's job, together with slices B and D |

These notes are a separate file because three slices are built at the same time. Merge them into `03-dev-notes.md` when the slices are merged. Following the parallel-work rules, `PROJECT_PLAN.md`, `HANDOFF.md` and `03-dev-notes.md` are not touched here.

## 1. Task checklist

| Task | Status | Commit |
|---|---|---|
| T-C1 Device registration (N11, N12), release elsewhere, max 10, `SessionsEnded` event + listener | ✅ | 3489f30 |
| T-C2 `PushChannelSender`, `RecordingPushSender`, `FcmPushSender` (nimbus JWT), fake-server tests | ✅ | c9bdd03 |
| T-C4 Quiet hours (Held until 07:00 IST), Already read, 10 per hour, Urgent bypass (`TEST_URGENT`) | ✅ | d4043f2 |
| T-C5 Mobile `expo-notifications`: plugin, registration, token refresh, tap → item (login first), logout unregister, Expo Go fallback, jest mock | ✅ | 8477142 |
| T-C3 `ApnsPushSender` (cut option): **built** | ✅ | dfd6014 |
| Notes, full runs | ✅ | (this commit) |

## 2. Files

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

## 3. Reuse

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

## 4. How to run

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

## 5. Build and test results

See the end of section 9.

## 6. Deviations from the design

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

## 7. Known limitations

- **No real phone check yet.** Push is proven by tests against fake FCM and APNs servers only. Phone checks need a Firebase project, an Apple membership and an EAS development build (DC-10, Q13).
- **Observation in slice A code, not fixed here:** `DeliveryWorker` computes `waitUntil` once per batch. With a slow provider, Deliveries still queued in the 4-thread pool can reach the backstop and be marked `INTERRUPTED` without being sent. They are lost, never duplicated. Suggestion for the tester or the Manager: compute the wait per Delivery from its own start.
- iOS has no Android-style notification channel. The Urgent/Normal priority is `apns-priority` 10/5 only.

## 8. AC table (slice C)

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
| AC-8.6 (push) | ✅ | `FcmPushSenderTest.noAnswerInTimeIsPermanentBecauseItMayHaveBeenSent`, `ApnsPushSenderTest` same; backstop in `PushChannelSender` (connect + read + 5 s). The causing action is not slowed: pushes go out from the worker only (slice A `SlowProviderIT`) |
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

## 9. Self-check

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

### Build and test results (full runs, 2026-12-21)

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
