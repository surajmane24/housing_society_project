# F-002 Dev notes: slice A "log in safely" (T-1 to T-12 done)

**Developer:** developer · **Date:** 2026-12-11, fix round 2026-12-12 (section 11) · **Branch:** `feature/F-002-authentication-roles` · Slice B (T-13 to T-19): sections 14 and 15.

## 1. Task checklist
| Task | Status | Commit |
|---|---|---|
| T-1 B-003 hardening, merge of `housing_society_1`, M-8 | ✅ | 9f0b9b0, c817e6c, 915ea4a |
| T-2 guard rails (no default profile, `StartupSettingsGuard`, CORS check, ArchUnit rules with bad examples) | ✅ | e5d0579 |
| T-3 V2 society / person / member, roles, permissions, `MobileNumber` | ✅ | d7007a5, 008cf9f |
| T-4 sessions, JWT, society context, audit log (V3, V4) | ✅ | 4005ef5 |
| T-5 `/auth/otp`, `/auth/login`, limits, mail catcher, sender guard, clean-up job | ✅ | 12d31f5 |
| T-6 `/auth/refresh`, logout, logout-all | ✅ | 51fc7ff |
| T-7 `setup` and `change-mobile` commands | ✅ | c4d762e |
| T-8 `GET /me`, `POST /me/activation` | ✅ | 8697a70 |
| T-9 shared: session, client renewal, hooks, schemas, errors, return path | ✅ | d0009f0, fc0282e |
| T-10 web: headers and CSP, form kit, shell, login, welcome, home, profile, status, screenshots | ✅ | c1f47fb |
| T-11 mobile: secure store, navigation guards, the same screens | ✅ | defa939 |
| T-12 CI builds, Playwright set-up with Mailpit login helper, README, registry | ✅ | 0424d3c |

CI (read with `gh run view`, read only): the run of the previous session `48641990215` and the run of T-10 `48812288081` are green. The run of T-11 was cancelled by the push of T-12 (the workflow cancels older runs of a branch). **CI of the last code commit `0424d3c` (T-12): run `48814007466`, green** (backend, format, lint, typecheck, tests, `next build`, `expo export`).

## 2. What T-10 to T-12 added
**Shared (`packages/shared`)**
- `validation/zod.ts`: `z.config({ jitless: true })` now runs before any schema is built. **Bug found by the browser test:** the design put the call in `validation/index.ts`, but `export * from` lines are evaluated first, so `paging.ts` and `mobile.ts` built their schemas before it, and Chrome reported `script-src eval` (AC-8.1). All schema files import `z` from `./zod`; ESLint forbids `import … from 'zod'` in web and mobile. Test `validation/zod.test.ts` fails with the old layout (checked) and passes now.
- `api/hooks/auth.ts`: `useLoginFlow` (state of S-1 and S-2: step, ask for code, countdown, enter code), one implementation for web and mobile (not in the design; it avoids two copies of the same logic).
- `auth/useCountdown.ts` (resend countdown), `auth/menu.ts` (the one menu list `MENU` with permissions, `visibleMenu`, `hasPermission`).
- `api/errors.ts`: `fieldErrorTexts` (server field errors to texts).
- `en.json`: keys for the new screens. Test `i18n/keys.test.ts` (AC-8.8): every key used in web, mobile and shared exists in English, pattern keys have their group, no English text is hard-coded in the screens.

**Backend (small):** `MeDto.SocietyRef` fields are now marked required in the OpenAPI contract (they came out optional and the web code had to guard against `undefined`); `packages/shared/api/openapi.json` and `schema.d.ts` regenerated with `pnpm api:sync`. Full backend `mvnw.cmd verify` after the change: 83 unit + 192 integration tests, 0 failures.

**Web (`web/`)**
- `src/proxy.ts` + `src/lib/csp.ts`: CSP with a nonce per request; `next.config.ts`: `poweredByHeader: false`, `nosniff`, `Referrer-Policy`, `X-Frame-Options: DENY`; root layout calls `await connection()`.
- `src/app/providers.tsx`: session and client (cookie for auth paths only), Web Locks around renewal, `BroadcastChannel('hsp-auth')` for logout in other tabs, reload on `pageshow` from the browser's memory, reload when another person logged in in another tab, retry policy (no retry on 4xx).
- Screens: `/login`, `/welcome`, `/`, `/profile`, `/status`, `/people` (placeholder, see deviations). Form kit `components/form` (`FormField`, `TextField`, `FormAlert`, `LanguageSelect`, `ConfirmDialog`), layout `components/layout` (`AppShell`, `RequireSession`, `RequirePermission`), shadcn `button`, `input`, `label`, `alert-dialog`.
- Packages added: `react-hook-form`, `@hookform/resolvers`, `@playwright/test` (dev).

**Mobile (`mobile/`)**
- `src/lib/secureTokenStore.ts` (only user of `expo-secure-store`, `WHEN_UNLOCKED_THIS_DEVICE_ONLY`), `src/providers.tsx` (session, client), routes `app/(auth)/login`, `app/(app)/{index,welcome,profile,status,people/index}` with `Stack.Protected` in `app/_layout.tsx` and `app/(app)/_layout.tsx`; components in `src/components/{auth,home,profile,form,layout}`.
- Package added: `expo-secure-store ~58.0.4` (installed with `expo install`), `react-hook-form`, `@hookform/resolvers`. Plugin `expo-secure-store` in `app.config.ts`.

**T-12:** CI frontend job now also runs `next build` and `expo export` for Android and iOS. Playwright in `web/e2e` (`pnpm --filter @hsp/web e2e`): login helper that reads the code from Mailpit, `shot()` for 1280 and 390 px, a watcher that fails a test on any CSP violation or console error, reset of the test data. README: first society, first login, where the code appears; `web/README.md` and `mobile/README.md` rewritten.

Reused: `createHspClient`, `ApiError`, `createI18n`, `LANGUAGES`, `StarterStatus` (web and mobile, unchanged), shadcn `card`, `badge`, `select`, `useHealth` pattern, `Providers` of F-001 (extended), `SecurityConfig` and the rest of the backend as is. New reusable parts are in `docs/FEATURE_REGISTRY.md`: **registry updated: yes** (backend, shared, web, mobile, tables).

## 3. How to run and test
**Start the version yourself (product owner)**
1. Docker Desktop running, then from the repository root: `pnpm install` (new packages), `pnpm infra:up` (ports on `127.0.0.1`).
2. `pnpm setup:first-society`. It asks for the society name, the admin's name and the admin's mobile number (use a number you can type later, 10 digits starting with 6 to 9). It applies the new tables (V2 to V4) to the database `hsp` and prints "Set-up done". Run it only once.
3. Backend: `cd backend`, then `./mvnw.cmd spring-boot:run` (Git Bash) or `.\mvnw.cmd spring-boot:run` (PowerShell). Wait for "Started HspApplication".
4. Web: `pnpm dev:web`, open **http://localhost:3000** (write `localhost`, not `127.0.0.1`: the API only allows that origin).
5. Enter the admin's number, press **Send code**. **The code is not sent as an SMS: open http://localhost:8025 (Mailpit). The newest mail is addressed to `91<your number>@otp.hsp.local` and says "123456 is your HSP login code".** Type the six digits, **Log in**.
6. First login: the welcome step (check name, language, privacy note), **Continue**, then the home screen with society, roles and the menu. From **My profile** you can log out, log out of all devices, and open **System status** (the F-001 screen).
7. Limits while you try: one new code per minute, 5 per hour and 10 per day per number.
My own runs used the databases `hsp_f002_dev` and `hsp_f002_web` (not `hsp`); both can be dropped. The running processes of the product owner were not touched.

**Test data for the Tester:** database `hsp_f002_web` (invented): society "Green Meadows Society", admin "Asha Patil" `9000000101` (status Invited after `web/e2e/reset.sql`), resident "Ravi Kulkarni" `9000000102` (Owner, flat B-101, from `web/e2e/seed-resident.sql`). Step-by-step set-up of the stack is in `web/README.md`.

**Commands:** `pnpm lint`, `pnpm format:check`, `pnpm typecheck`, `pnpm test` (shared, web, mobile), `pnpm --filter @hsp/web build`, `pnpm --filter @hsp/mobile export`, `pnpm --filter @hsp/web e2e` (needs the running stack), `cd backend && ./mvnw.cmd -B verify`.

## 4. Build and test results (local, last run on the final code)
| Check | Result |
|---|---|
| Backend `mvnw.cmd -B verify` | 83 unit + 192 integration tests, 0 failures, BUILD SUCCESS |
| Shared (vitest) | 141 tests pass; statements 91.0 % |
| Web (vitest) | 36 tests pass (7 files); statements 77.8 % |
| Mobile (jest-expo) | 39 tests pass (10 suites), incl. the real navigation guards; statements 88.9 % |
| Browser tests (Playwright, Chrome 158, production build) | 8 of 8 pass, about 1.2 minutes; no CSP violation and no console error in any page |
| `next build` | passes; all 7 routes dynamic (`ƒ`) |
| `expo export` android + ios | passes (two 3.8 MB bundles) |
| `pnpm lint`, `format:check`, `typecheck` | clean |

## 5. Browser proofs (the three things the Manager asked for)
**Two tabs renew at the same moment** (`e2e/auth.spec.ts`, two tests): both tabs open `/profile` at the same moment with one cookie jar; each tab's first `/api/v1/me` answer is forced to 401, so each tab renews twice (at page load and after the 401), at least four `/auth/refresh` calls overlap in one browser. Both tabs show the profile, both stay logged in after a reload, and the audit log gets **no** `SESSION_REUSED` entry. This passes **with Web Locks** (`navigator.locks`, Chrome 158) **and without** (the property is removed before the page loads; then the 30-second window of the server carries it). Web Locks is tried in Chrome only; Firefox and Safari are not tried.
**Logout and Back:** log out in one tab, the second tab goes to `/login` through the `BroadcastChannel`; the Back button shows the login page and the person's name appears nowhere; the old cookie is refused by `/auth/refresh` with 401. Also "Log out of all devices" and "Please log in again" with the wanted page after login (AC-2.3).
**Console free of CSP errors:** every test runs with a watcher (`securitypolicyviolation` and `console.error`); a violation fails the test. The headers test checks CSP (nonce, `frame-ancestors 'none'`), `nosniff`, `Referrer-Policy`, no `X-Powered-By`, `Cache-Control: no-store` on `/login`, `/` and `/profile`.

Screenshots (all opened and looked at): `docs/features/F-002-authentication-roles/screenshots/`, 1280 and 390 px each: S-1 login, login error, after logout, after Back, session ended; S-2 code, wrong code; S-3 welcome; S-4 home (admin, resident), no access; S-8 profile, log-out-of-all question; S-9 status. Two things I fixed after looking: borders were black (Tailwind 4 default; now `--color-border`), and the "System status" link had too much left space.

## 6. Self-verification: acceptance criteria of slice A
Slice A covers the ACs below. Web screenshots and tests as named; device checks stay open (section 8).

| ID | Status | Evidence |
|---|---|---|
| AC-1.1 | ✅ | `LoginCodeIT.aRegisteredNumberGetsOneCodeAndSeesItsMaskedNumber`; web and mobile `LoginScreen.test` "sends the number in one notation…"; e2e test 1; screenshot `S-2-code` |
| AC-1.2 | ✅ | `LoginCodeIT.theRightCodeLogsInOnWeb…`, `MeIT.meShowsMyProfileSocietyRolesAndRights`; e2e test 1 (greeting, society, roles); `S-4-home`; `HomeScreen.test` (mobile) |
| AC-1.3 | ✅ | `LoginCodeIT.differentNotationsAreTheSameNumber`, `anInvalidNumberIsRefused…`; `MobileNumberTest` and `mobile.test.ts` on the same JSON file; web and mobile `LoginScreen.test`; `S-1-login-error` |
| AC-1.4 | ✅ | `LoginCodeIT.unknownDeactivatedExpiredAndCancelledNumbersAnswerLikeARegisteredOne`, `wrongCodesAnswerTheSameForKnownAndUnknownNumbers` |
| AC-1.5 | ✅ | `LoginCodeIT.wrongCodes…` (tries 4 to 0, then the right code is refused); UI tests "wrong code shows the tries left"; `S-2-code-wrong` |
| AC-1.6 | ✅ | `LoginCodeIT.aCodeWorksOnceOnly…`, `aCodeOlderThanFiveMinutesIsNotValid`; UI test "a code that cannot be used says to ask for a new one" (web) |
| AC-1.7 | ✅ | `LoginCodeIT.aSecondRequestWithin60SecondsIsRefusedWithTheWaitingTime`; `useCountdown.test`; web and mobile tests (button disabled with countdown); e2e (disabled "Send again in 0:xx") |
| AC-1.8 | ✅ | `LoginCodeIT.atMostFiveCodes…`, `atMostThirtyCodesPerAddress…`; UI tests "shows how long to wait" (web, mobile) |
| AC-1.9 | ✅ | `LoginCodeIT.theSameCodeAtTheSameMomentLogsInOnlyOnce` |
| AC-2.1 | ✅ web, ⚠️ mobile | Web: e2e "closing the browser and opening it again" (cookie in a new context). Mobile: `navigation.test` "with a token the renewal succeeds and the home screen opens"; real restart on a phone = DC-4, open |
| AC-2.2 | ✅ | `RefreshAndLogoutIT.twoRenewalsAtTheSameMomentBothSucceedAndTheSessionLives`; `session.test.ts` (one renewal for parallel callers); e2e two tabs, with and without Web Locks (section 5) |
| AC-2.3 | ✅ web, ⚠️ mobile | Web: e2e "an ended session shows Please log in again… the wanted page opens after login"; `S-1-session-ended`. Mobile: shows "Please log in again" (`navigation.test`, `LoginScreen.test`) but lands on the home screen, not on the page asked for (see deviations) |
| AC-2.4 | ✅ | `RefreshAndLogoutIT.logoutEndsTheSessionAtOnceAndClearsTheCookie`; e2e logout and Back (cookie refused with 401); `ProfileScreen.test` web and mobile (device keeps no token); `S-1-after-logout`, `S-1-after-back` |
| AC-2.5 | ✅ | `RefreshAndLogoutIT.logoutEverywhereEndsAllSessionsOfThePersonOnly`; e2e (dialog, then `/profile` leads to login); `S-8-logout-all-confirm`; mobile `ProfileScreen.test` |
| AC-2.6 | ✅ | `RefreshAndLogoutIT.aUsedTokenWorksAgainWithin30SecondsAndEndsTheSessionAfterwards`; two-tab e2e shows no false trigger |
| AC-2.7 | ✅ | `SessionAuthenticationIT.withoutATokenEverythingIs401InTheStandardFormat`; web `RequireSession.test`, e2e (`/profile` to `/login?next=`); mobile `navigation.test` "without a stored token only the login screen can be opened, whatever the address" |
| AC-2.8 | ✅ web, ✅ mobile in tests, ⚠️ on a phone | Web: e2e (cookie HttpOnly, `document.cookie` empty, `sessionStorage` empty, `localStorage` holds no token); `RefreshAndLogoutIT.tokensAreStoredOnlyAsHashes`. Mobile: `secureTokenStore.test`, `noOtherStorage.test` (no AsyncStorage, MMKV, localStorage, SQLite, file system; secure store imported in one file). **Secure store in Expo Go and on a phone: not proven (DC-4)** |
| AC-3.2 | ✅ | Web e2e resident: menu without People, `/people` shows "You do not have access" (`S-4-no-access`); `RequirePermission.test`, `menu.test`; mobile `HomeScreen.test` (menu, People screen "no access") |
| AC-3.3 | ✅ | `RolePermissionsTest.severalRolesGiveTheUnion` |
| AC-3.5 | ⚠️ | Backend part: `SessionAuthenticationIT.aRoleChangeAppliesWithTheNextRequestWithoutANewLogin`, `deactivatedAndDeletedPeople…`. The change by an admin through the API is slice B (T-14) |
| AC-3.6 / 3.7 | ✅ | `GuardRailRulesTest`, `ArchitectureRulesTest`, `GuardRailBadExamplesTest` (each rule fails on a bad example), `PublicApiConsistencyIT` |
| AC-3.8 | ✅ | `SessionAuthenticationIT.recordsCreatedByALoggedInPersonCarryThePersonNotSystem` |
| AC-4.1 to 4.3 | ✅ | `FirstSetupIT` (empty system, run again, invalid input, two operators at once); also run by hand: `pnpm setup:first-society` on an empty database |
| AC-4.4 | ✅ | `FirstSetupIT.thereIsNoEndpointAndNoPageForTheSetUp` |
| AC-4.5 | ⚠️ | Home shows society name and the menu item "People" (e2e, `S-4-home`; `FirstSetupIT.theFirstAdminSeesTheSocietyAndGetsPeopleRights…`). The People screen behind it is a placeholder until slice B |
| AC-5.6 | ✅ | `MeIT.theWelcomeStepMakesThePersonActiveAndGivesTheRightsOfTheRoles`; web `WelcomeScreen.test`, `RequireSession.test` (invited leads to welcome); e2e (first login shows welcome, then home); `S-3-welcome`; mobile `WelcomeScreen.test`, `navigation.test` |
| AC-6.8 | ✅ | `MemberPersistenceIT.aDeletedPersonFreesTheNumberAndIsInvisible`, `SessionAuthenticationIT.deactivatedAndDeleted…`, `LoginCodeIT.aPersonDeactivatedAfterTheCodeWasSent…`, `GuardRailBadExamplesTest.anAuditedEntityWithoutTheSoftDeleteFilterIsRefused` |
| AC-7.1 | ✅ | `MeIT`; web and mobile `ProfileScreen.test` "shows the own data"; `S-8-profile` |
| AC-7.3 | ⚠️ | Language of the profile wins after login: web `RequireSession.test` "the language of the profile wins", mobile `AppLayout` effect (no test of its own). Texts in Hindi and Marathi fall back to English because no translation was written (Q9 default, section 7) |
| AC-7.6 | ✅ | `MeIT.meNeedsALoginAndIgnoresAnyIdTheCallerAdds`, `aPersonOfAnotherSocietySeesOnlyTheirOwnSociety` |
| AC-8.1 | ✅ | Playwright headers test and the console watcher on every page (section 5); `csp.test.ts` |
| AC-8.2 | ✅ | `StartupSettingsGuardTest`, `ProductionProfileConfigIT`, `DocsDisabledIT`, `ProductionAttackSurfaceIT` |
| AC-8.3 | ✅ | `StartupSettingsGuardTest.eachBadSettingIsRefused`, `LoginCodeSenderGuardTest` |
| AC-8.4 | ✅ | `LoginCodeIT.aFullLoginLeavesNoSecretInTheLogOrTheAnswers`, `aFailingSenderIsLoggedWithoutTheCodeOrTheNumber`, `RefreshAndLogoutIT.renewalWritesNoTokenToTheLog` |
| AC-8.5 | ✅ | `MailCatcherIT`; the Playwright login helper reads the real Mailpit; README section "First society and first login" |
| AC-8.6 | ✅ for the slice A screens | 28 screenshots at 1280 and 390 px, normal and main error states (login error, wrong code, session ended, no access). Screens of slice B are not there yet |
| AC-8.7 | ⚠️ | CI builds `next build` and `expo export` for Android and iOS (CI run 48814007466 is green with both build steps). Mobile tests cover login, session, home and profile; people screens come in slice B |
| AC-8.8 | ✅ for slice A | `i18n/keys.test.ts`; English file complete for all keys used |
| AC-8.9 | ❌ open, not tested | README is written and checked by me step by step; the timed run on a clean machine (Q12) has not been done |
| DC-1 to DC-6 | ⛔ deferred, **not passed** | No phone was used |

**Slice B, not started:** AC-3.1, 3.4, 3.5 (admin side), 4.5 (People screen), 5.1 to 5.5, 5.7, 5.8, 6.1 to 6.7, 7.2, 7.4, 7.5.

### Design tasks
All 12 tasks of slice A are ✅ (section 1). T-13 to T-19 are slice B, not started.

## 7. Deviations from the design, and open points
1. **zod jitless in `validation/zod.ts`**, not `index.ts` (design 6.1 and trap 7): the design's placement does not work (section 2). Added an ESLint rule and a test. Architect: trap 7 should say "import `z` from the shared file".
2. **`useLoginFlow` in shared** (not designed): one login flow for both apps.
3. **People placeholder** (`/people` on web, `people/index` on mobile): a page that only shows the permission check ("You do not have access" for a resident, a short note for an admin). The menu has the "People" item because of AC-4.5; slice B replaces the placeholder. Visible text: `people.comingSoon`.
4. **Mobile AC-2.3**: after login the app opens the home screen; it does not remember the screen that was opened with a link. Design 6.3 did not ask for it and `Stack.Protected` redirects to the first screen. Open for the architect or the Manager.
5. **Hindi and Marathi:** `en.json` has 97 keys; `hi.json` and `mr.json` lack 91 of them (they hold only the F-001 lines). Requirements Q9 and AC-7.3 say: English now, Hindi and Marathi fall back to English until the product owner provides or approves texts. I did not write translations. **Open for the product owner (Q9).** A test shows that nothing is hard-coded and that hi and mr have no orphan key.
6. **Query retry policy** (not designed): no retry for a 4xx answer; two retries with a short delay for a broken connection, so "The server cannot be reached. Try again" shows after about 2 seconds, not after 7.
7. **Playwright** runs locally in the installed Chrome (`channel: 'chrome'`); it needs a running stack and uses `docker exec` for test data. It does not run in CI (design 11, a plan item for F-003).
8. **Web, after the welcome step** the person lands on the home screen, not on the `?next=` page (the first login is rare).
9. **Backend change in T-10:** `SocietyRef` required fields (section 2). No behaviour change.
10. Earlier notes still hold: an expired invite of the first admin has no renewal path (the operator uses the set-up commands); `Translate` is a loose type.

## 8. Known limitations
- Mobile was never run on a phone or in an emulator: keyboard, secure store in Expo Go and the real network address are unproven (DC-1 to DC-6). The mobile proofs are jest tests, the real navigation guards in jest, and `expo export`.
- Web Locks is proven in Chrome only. `next dev` (relaxed CSP) was not checked in a browser; the production build was.
- Playwright tests share one database state and run in order; one test waits about 50 seconds for the 60-second code interval.
- The status screen (S-9) needs a login (design decision), so it can no longer be opened without one.
- No SMS: staging and production cannot start until the SMS work (AC-8.3 as designed).

## 9. Maven wrapper check (asked by the Manager)
The earlier developer put Maven 3.10.3 by hand into `~/.m2/wrapper/dists/apache-maven-3.10.3/d66aee2d…`. I downloaded the official `apache-maven-3.10.3-bin.zip` from Maven Central into a temporary folder and compared:
- SHA-256 of the zip = `2de8fb0e…935d` = `distributionSha256Sum` in `backend/.mvn/wrapper/maven-wrapper.properties` ✅
- SHA-512 of the zip equals the `.sha512` file that Maven Central publishes ✅
- All 90 files of the unpacked official zip and of the hand-installed copy have identical SHA-256 (no file missing, none extra, none changed) ✅
Result: the copy is the genuine Maven 3.10.3. Defender settings were not touched. The temporary folder is deleted.

## 10. CI
Run `48814007466` on commit `0424d3c` (T-12): green, all steps including `next build` and `expo export`. Commits after it change documents only (this file, `HANDOFF.md`, `PROJECT_PLAN.md`); their runs are listed by `gh run list --branch feature/F-002-authentication-roles`.

## 11. Fix round (slice A, FR-1 to FR-11)

**Developer:** developer · **Date:** 2026-12-12 · Covers SEC-12 to SEC-20, F-002/BUG-1, F-002/BUG-2 only. **Slice B is not started. DC-1 to DC-6 and AC-8.9 are NOT marked as passed.** The database `hsp` of the product owner was not changed (still at version 1, checked at the end). Q14 was answered "Yes" and is recorded; so are Q13 ("People and Invite on mobile now"), Q7 ("yes to the iPhone check after the fix round"), Q9 ("Hindi and Marathi texts after part B", who writes them stays open) and the DLT organisation (the product owner's own company; registration not started), all word for word in `01-requirements.md`.

| Task | Acceptance check (review 5.2, as changed by design 14.8) | Status | Evidence |
|---|---|---|---|
| FR-1 code belongs to its request (`codeRequestId`), hint text | A stranger cannot use up tries or cancel the victim's code; two devices both work; unknown or foreign id gives `OTP_NOT_VALID` with no try used; the hint is on the code screen (web and mobile) | ✅ | commit a89d05b; `LoginSecurityIT.aStrangerCannotUseUpTheTriesOrTheCodeOfAVictim` (was `knownGap_`), `LoginCodeIT` (two devices, send again, unknown/foreign id, missing id, id not logged); `LoginScreen.test.tsx` web and mobile (`several-codes-hint`); browser test `fixround.spec.ts` FR-1 + screenshot `fr-code-screen-hint-*` |
| FR-2 wrong-code limit per address (V5) | 20 an hour and 60 a day per address, over the limit even the right code is refused (429 `TOO_MANY_WRONG_CODES`, Retry-After); known and unknown numbers give the same answers on the new paths; proved with parallel requests | ✅ | c3695ce; `WrongCodeLimitIT` (10 tests, among them 40 parallel wrong codes: exactly 20 counted and 20 refused; day limit; same answers for known and unknown number; `/auth/otp` refused and stores nothing; cleanup; warning line; audit holds the hash only); `LoginSecurityIT.wrongCodesAreLimitedPerAddress` (was `knownGap_`) |
| FR-3 build rules complete | Each rule of ADR-007 amended exists; every bad example fails the build; production passes with only the lists | ✅ | 614cf77; `GuardRails.java` (13 rules), 19 classes in `src/test/java/com/hsp/badexamples`, `GuardRailBadExamplesTest` (24 tests, includes "every listed class exists"), `GuardRailRulesTest` (13) |
| FR-4 reuse limit (V6) | 10 uses of one renewal token inside the window pass; use 11 gives 429 `RATE_LIMITED`, retry after 1 s, no Set-Cookie, the session lives; first refusal audited; later uses audited as `SESSION_RENEWED_AGAIN`; client waits and renews again, never signs out on 429 | ✅ | a9c87f7 (together with FR-5); `RefreshAndLogoutIT` (new tests), `LoginSecurityIT.aCopiedTokenUsedInsideTheWindowIsRecordedAndOneUseTooManyIsRefused` (was `knownGap_`); `packages/shared/auth/session.test.ts` (2 new tests) |
| FR-5 audit log cannot be truncated (V7), tokens need `exp` | TRUNCATE refused by the database; token without `exp` refused | ✅ | a9c87f7; `LoginSecurityIT.theAuditLogCannotBeTruncatedUpdatedOrDeleted`, `aSignedTokenWithoutExpiryIsRefused` (both were `knownGap_`); `FirstSetupIT` no longer truncates; `HealthAndFlywayIT` knows V5 to V7 |
| FR-6 start-up guard | Blank limits, too high limits, extra public paths and forwarded-header settings refused in strict profiles; no sender gives a clear message; `server.tomcat.remoteip` behaviour run, not only read | ✅ | 7f22332; `StartupSettingsGuardTest` (52), `StartWithoutSenderIT`, `ProductionProfileConfigIT`. **remoteip run:** see the result below |
| FR-7 CSP matcher and return path | `//` tricks through dot segments are refused; the CSP is also on `/apix`-like paths | ✅ | 4b71ae2; `web/src/proxy.test.ts`, `returnPath.test.ts` (new cases `/..//evil.example`, `/.//evil.example`, `/a/..//evil.example`, `/%2e%2e//…`, `/people/../login`); real server: `curl -I localhost:3000/apix` has `content-security-policy` |
| FR-8 waiting times, new text | One formatter (5 s steps, minutes, hours, always rounded up); new text for too many wrong codes | ✅ | 0891234; `format/wait.test.ts`, `describeError` tests, web and mobile `LoginScreen.test.tsx`; browser test `fixround.spec.ts` FR-8 and FR-2 + screenshots `fr-wait-seconds-*`, `fr-wait-minutes-*`, `fr-too-many-wrong-codes-*` |
| FR-9 mobile opens the wanted page after login | Session ended on Profile, login, Profile opens; after normal logout home; invited person sees the welcome step first; a page asked for at the start without a session opens | ✅ (jest, real navigation guards) | f806b06; `mobile/src/navigation/navigation.test.tsx` (4 new tests + existing 5), `wantedPage.ts`. **Not tried on a phone** |
| FR-10 browser tests on a new database | The whole Playwright suite (developer's and tester's) runs on a NEWLY created database following only `web/README.md` | ✅ | 8e0127d, 81adf5f; database `hsp_f002_fix2` created empty, only the README steps run, **24 of 24 tests passed (2.7 min)**; first run on `hsp_f002_fix` before the spec was added: 21 of 21. `seed-qa-people.sql` (new), `reset.sql` and `resetCodes()` also empty `login_failure`; new `web/e2e/fixround.spec.ts` |
| FR-11 notes, registry, plan, handoff, CI | This section, `docs/FEATURE_REGISTRY.md`, plan status "Dev done (slice A fix round)", handoff | ✅ | this file; registry (login_failure, limits, `WrongCodeWatch`, `codeRequestId`, build rules, `formatWait`, `wantedPage`, `AuthApi`, V5 to V7); `HANDOFF.md` |

### Results of the last full local run (after FR-10)
- Backend `./mvnw.cmd -B verify`: exit 0. Unit tests 136 run, 0 failed; integration tests 219 run, 0 failed (0 skipped).
- `pnpm test`: shared 170, web 52, mobile 46, all passed. `pnpm lint`, `pnpm format:check`, `pnpm typecheck`: clean. `next build` and `expo export` (Android and iOS): exit 0.
- Browser tests: 24 of 24 on a newly created database (see FR-10).
- `pnpm api:sync` changed the contract once (FR-1: `codeRequestId`); FR-2 changed nothing.
- CI: see the end of this section (run id is written after the last push).

### remoteip run result (FR-6)
Tried with a small Spring Boot echo app outside the repository (own ports, all stopped afterwards): `forward-headers-strategy: none` alone ignores `X-Forwarded-*`. `none` together with `server.tomcat.remoteip.remote-ip-header` and `protocol-header` DOES honour the header when the request comes from loopback or a private address (default internal proxies). So the statement of the design is right: setting `remoteip` alone switches forwarded headers on, and the guard refuses it unless the strategy is `native`. `framework` and `native` honour the headers as documented. **Not tried:** a request from a non-internal source address.

### Deviations
- FR-4 and FR-5 are in one commit (a9c87f7): both changed the same test files (`LoginSecurityIT`, `HealthAndFlywayIT`) and I could not split them cleanly. The same commit holds the Q7, Q9, Q13 records.
- FR-10: besides the asked changes I added `fixround.spec.ts` (browser proof of FR-1, FR-2, FR-8 and the screenshots) and `seed-qa-people.sql`, because the tester's people lived only in the old test database.
- The `knownGap_` tests of `NativeSqlTenancyIT` belong to F-024 and stay as they are. No `knownGap_` test of `LoginSecurityIT` is left (the word remains only in comments saying which ones were turned round).
- Weak spot, same as before the round: in the tests for unregistered numbers the "wrong" code is wrong with probability 1 minus 1e-6 (an unknown number has no real code to avoid).

### Not tested
- The mobile app on a phone or emulator (DC-1 to DC-6 open). FR-9 is proven in jest with real navigation guards only.
- A request to the backend from a non-internal address behind a proxy (`remoteip`).
- Hindi and Marathi texts (Q9: after slice B).
- Real SMS (F-025).
- CI on the last commit: see below.

### Start steps for the product owner (changed)
Same as section 3, with these changes: the next time the backend runs on `hsp`, Flyway applies V5, V6 and V7 (new table `login_failure`, column `uses`, a trigger on `audit_log`); nothing to do by hand, but `hsp` is then at V7 and cannot go back. In strict profiles (not `local`) every limit must be set and below its upper limit, otherwise the backend refuses to start with a message that says which setting. The local profile needs no new setting. The browser tests: see `web/README.md` (a new empty database is enough).

### iPhone check (Q7: "yes to the iPhone check after the fix round")
About 10 minutes, iPhone 13, **Expo Go** from the App Store, the phone on the **same Wi-Fi as the PC**. This is a check by you; I have not tried any of these steps on an iPhone.
1. On the PC: Docker Desktop running, then in the repository root `pnpm infra:up`, `pnpm install`, and (once) `pnpm setup:first-society` with a number you can type. Start the backend: `cd backend` then `./mvnw.cmd spring-boot:run` (wait for "Started HspApplication").
2. On the PC in a second terminal: `pnpm dev:mobile` (this is `expo start`). A QR code appears. Do not use the web app for this check.
3. **API address.** Nothing to set in the normal case: the app takes the PC's address from the Expo bundle (`hostUri`) and uses port 8080 (`mobile/src/config/apiBaseUrl.ts`). Only if the app says it cannot reach the server, start Expo with `EXPO_PUBLIC_API_BASE_URL=http://<PC address>:8080` (the PC address from `ipconfig`, the IPv4 line of the Wi-Fi adapter). The backend also has to be reachable from the phone: it listens on all addresses by default, but Windows may ask for permission the first time: when the Windows Firewall box appears for Java or Node, allow **private networks**. I have not tried this on your network.
4. Scan the QR code with the iPhone camera, open in Expo Go.
5. **The login code:** the app sends it as a mail to Mailpit, not as an SMS. Mailpit is only reachable on the PC: open http://localhost:8025 on the PC, the newest mail is addressed to `91<your number>@otp.hsp.local`; read the six digits there and type them on the phone.
6. What to look at (and the check number it belongs to, from `01-requirements.md` section 3a; **I do not mark any of them as passed**):
   - Open "My profile", then "System status": it shows "Connected" (DC-1). The Hindi and Marathi test lines on the status screen show with no boxes or broken characters (DC-2).
   - Log in with the number keypad, type the code, paste a code, check that the keyboard does not cover the Log in button; the welcome step on the first login; the home screen shows name, society and roles (DC-3).
   - Close Expo Go completely and open it again: you stay logged in. After "Log out" you stay logged out. Restarting the phone is part of DC-4 and takes longer; do it if you have time (DC-4).
   - Home, profile and status are readable and usable at the phone's width. People and Invite do not exist yet (slice B), so DC-5 can only be partly looked at now.
   - DC-6 (a real SMS) cannot be checked: no SMS provider exists yet (F-025, DLT).
   - Also worth a look from this round: the hint "Got more than one code? Use the one you asked for on this screen." under the code box (FR-1), and "Please wait N seconds" in steps of 5 when you ask for a second code within a minute (FR-8).
7. **Expo Go and SDK 58:** the project uses Expo SDK 58. I asked the Expo version service (api.expo.dev, today): SDK 58 is listed as current with Expo Go client 58.0.7 for iOS, and the newest Expo Go in the App Store is 2.25.1 (it also lists SDK 59 as beta). So an up-to-date Expo Go from the App Store should open SDK 58. Whether the App Store build on your phone is that version I cannot see; if Expo Go says the project needs a different SDK, update Expo Go and tell me. Also **unproven:** that all native modules of the app (`expo-secure-store` and the rest) work inside Expo Go; that is exactly what DC-3 checks. If the app does not start in Expo Go, write down the red error text: then a development build is needed, which is a decision for the architect, not part of this round.

### CI of the fix round
- Run `48848639398` on commit `ab95d4e` (last code commit): **success**, backend and frontend jobs green.
- Earlier runs of this round: `48845762960` (FR-9) and `48847006637` (FR-10) **failed in the backend job**: `WrongCodeLimitIT.theAuditRowHoldsTheAddressHashAndNotTheAddress` read all `LOGIN_FAILED` audit rows, and on CI the order of the tests left a row without detail from another test (null). It passed on my PC by luck of the order. Fixed in `ab95d4e` (the test reads only rows with a detail). Found by CI, not by my local run: the local run had been green, so I now know the full local run does not prove the order of tests.
- The commits after `ab95d4e` change documents only (plan status, handoff note); their CI runs are listed by `gh run list`.

## 12. Fix of F-002/BUG-3 (2026-12-12)
- Cause: `options.lock(renewOnce)` in `packages/shared/auth/session.ts`. `navigator.locks.request` calls the callback with the Lock object, which landed in `afterRateLimit` (truthy), so the wait and second renewal after a 429 were skipped on the web.
- Fix: `options.lock(() => renewOnce())`. Mobile path (no lock) unchanged.
- Markers removed: `it.fails` is now `it` in `packages/shared/auth/session.weblock429.test.ts`; `test.fail` removed in `web/e2e/fixround-tester.spec.ts`. No other test changed.
- Results: `pnpm test` shared 189/189, web 52/52, mobile 55 (no failures); lint, format:check, typecheck clean. Browser tests on the new database `hsp_f002_bug3` (README steps, dropped afterwards): 43 of 43, including "one 429: the client waits and renews once more". Backend untouched, not re-run.
- O-4 (mobile retry after a 429 sends the same stored token): only noted, not changed. The token is read once per attempt, a simple correct fix needs a design decision (re-read the store before the retry), so it stays open for the Manager.
- Registry: no new reusable piece. DC-1 to DC-6 and AC-8.9 stay open.
- CI on commit 4b216fd: run 48865737492, green.

## 13. SEC-22 and SEC-23 (2026-12-12, developer)
**Result:** all 19 examples of SEC-22 now fail the build, all production classes still pass, SEC-23 is fixed too. **G11 and G12 were fixed, not moved to "Limits"** (the product owner chose the full fix; the architect was not asked). ADR-007 has a new section "Amended 2026-12-12 (SEC-22)" with the lists and one **point to confirm by the security tester and the Manager** (see "Deviations").

### Tasks
| Task | Status | Evidence |
|---|---|---|
| S22-1 Read annotations nested, in containers and composed (`expand` in `GuardRails`) | ✅ | `sec22_g01`, `g02`, `g09` in `GuardRailBadExamplesTest` |
| S22-2 Forbid `@SQLDeleteAll`, `@SQLOrder`, `@View`, `@Filter(s)`, `@FilterDef(s)`, `@FilterJoinTable(s)`, `@SQLInserts/Updates/Deletes`, `@Procedure`, `@NamedStoredProcedureQuery/Queries`, hibernate `@NamedNativeQueries`, `@JoinColumnOrFormula`, `@JoinColumnsOrFormulas` | ✅ | `sec22_g03` to `g08` |
| S22-3 Read `@NamedQuery` texts (JPA and Hibernate); `Person`/`Society` also after `insert into` and a comma without a space | ✅ | `sec22_g21`, `g28`, `g31`; the old `case19_...` still passes |
| S22-4 `function(`, `sql(` and any other unlisted name before a bracket; supertype of an entity in `from` (G12); `queryRewriter` and `QueryRewriter` classes (G11) | ✅ | `sec22_g13`, `g12`, `g11`; new rule `QUERY_TEXTS_ARE_PLAIN_ENTITY_QUERIES` |
| S22-5 Repository domain type by `ResolvableType.as(Repository.class)` | ✅ | `sec22_g14` (example in `com.hsp.people.badexamples`) |
| S22-6 New rule `NO_OTHER_ENDPOINT_TYPES` (HttpServlet, `@WebServlet`, `Controller`, `HttpRequestHandler`, `ServletRegistrationBean`) | ✅ | `sec22_g15`, `g16`, `g17` |
| S22-7 Known-gap files deleted (`GuardRailKnownGapsTest`, `knowngaps/`, `people/knowngaps/`); 19 examples moved to `com.hsp.badexamples` (G14: `com.hsp.people.badexamples`) | ✅ | files gone, `git status` |
| S22-8 Control: ordinary queries must pass (`join m.person p`, `count`, `lower`, `concat`, `coalesce`, `size`, `select new ...(`, text in quotes) | ✅ | `GuardRailGoodExamplesTest` (checks that the example is imported, so it cannot pass empty) |
| S23-1 At most 20 `SESSION_RENEWED_AGAIN` rows per session and hour; V8 adds two columns to `login_session`; `SessionStore.claimReuseAuditRow` is one atomic `update ... returning`; the 20th row of an hour carries `"capped": true` | ✅ | `SecurityRound2IT.oneSessionWritesAtMostTwentyReuseRowsAnHourButEveryRenewalWorks` (was `knownGap_...`, 100 renewals gave 90 rows, now 20) |
| ADR-007 "Amended 2026-12-12", registry, this section, plan status | ✅ | files |

### Files
- **Backend main:** `auth/service/SessionService.java` (`recordReuse`), `auth/store/SessionStore.java` (`claimReuseAuditRow`), `db/migration/V8__session_reuse_audit_cap.sql`.
- **Backend test:** `GuardRails.java` (rules), `GuardRailBadExamplesTest.java` (+19 `sec22_` tests, 43 in all), `GuardRailRulesTest.java` (+2 rules), `GuardRailGoodExamplesTest.java` and `goodexamples/GoodQueries.java` (new), 20 new files in `badexamples/` and `people/badexamples/BadSecondPersonRepository.java`, `auth/SecurityRound2IT.java` (SEC-23 turned round), `common/db/HealthAndFlywayIT.java` (expects V8). Deleted: `GuardRailKnownGapsTest.java`, `knowngaps/Round2Examples.java`, `people/knowngaps/Round2PeopleExamples.java`.
- No web, mobile or shared change.

### How the rules work (short)
- `expand(annotation)` returns the annotation, the annotations inside its values (arrays too) and the annotations of its own type (composed), once per type. The direct-SQL rule, the native-query check and all query-text rules use it.
- Query texts: string literals and SpEL are cut out first. Rule 1 (`NO_QUERY_FROM_A_PLATFORM_ENTITY_OUTSIDE_ITS_REPOSITORY`): `Person` or `Society`. Rule 2 (`QUERY_TEXTS_ARE_PLAIN_ENTITY_QUERIES`): names before a bracket must be on `QUERY_WORDS_BEFORE_BRACKET`; no `Object`, `java.*`, `jakarta.*`, `org.*` or entity supertype after `from`/`join`/`update`/`into`/comma; no query rewriter. Production code has no `@Query` yet, so the control test (`GoodQueries`) is the proof that ordinary queries pass. **Slice B will meet these rules first**: a query that is refused by mistake needs one line in the list and a review.
- SEC-23: the audit decision is independent of the answer to the client: the renewal is never refused because the cap is reached (AC-2.2). The first reuse of a session is always recorded (it is row 1 of its hour); the refusal row of use 11 counts as one of the 20.

### Results
- `./mvnw.cmd -B verify` (whole backend): **BUILD SUCCESS**, unit tests 158 run, 0 failed; integration tests 221 run, 0 failed, 0 skipped (the 19 `knownGap_` cases are gone, 22 tests added in `GuardRail*`; the SEC-23 test replaced the old one). `GuardRailRulesTest` 15/15 on all production classes, `GuardRailBadExamplesTest` 43/43, `ArchitectureRulesTest` 7/7.
- Database `hsp` not used (Testcontainers only). No web or mobile change, so `pnpm` tests were not run again.
- CI on commit `0bf7b5b`: run `48924288835`, success (backend and frontend).

### Deviations from the task, and points to confirm
1. **Query rule wider than the report asked.** The report says "forbid `function(` and `sql(`". I refuse every name before a bracket that is not a keyword or a standard function on a list, because Hibernate is documented to pass an unknown function name on to the database, so `set_config(...)` without `function(` would be the next gap. I did not run this against Hibernate 7 here. **For the security tester and the Manager to confirm.** Cost: slice B may need to add a function name to the list.
2. The platform-entity text rule was also widened (capitalised word `Person` or `Society` anywhere in a query text, outside their repository), not only after `from`/`join`/`update`/`into`/comma.
3. No "Limits" entry was used for G11 or G12; no other case moved to "Limits".
4. The audit cap is a fixed rule (20 per hour), not a setting, so there is nothing for the strict-mode check of SEC-18 to guard.

### Known limitations (new or unchanged)
- Rules read compiled annotations and texts, not texts built at run time or reflection (ADR-007). RLS (F-024) stays the second guard.
- With the cap, a thief who reuses a copied token more than 20 times in an hour leaves 20 rows and the `capped` marker; the session is still ended by the normal rule (AC-2.6) when the token is used after the window.
- DC-1 to DC-6 and AC-8.9 are not passed; slice B did not start.

## 14. S24-1: SEC-24 guard rules (2026-12-12, developer, first task of slice B)
Time used: about half a day. Commit `F-002: dev — S24-1 SEC-24 guard rules`.

| Step of review round 2, section 5 | Status | Evidence |
|---|---|---|
| 1 Longer function list, proven in the repo | ✅ | `GuardRails.QUERY_WORDS_BEFORE_BRACKET` (+32 names); `goodexamples/GoodSliceBQueries` (people list with search and role filter, one query for each of `year month day left position truncate greatest array_contains array_length id`, plus `right least trunc array_position local_date`); `GuardRailGoodExamplesTest` (3 tests: query rules, **every** rule, the functions are really used). All 10 names stay allowed; none had to stay refused |
| 2 Ordinary group K01 to K04, K11, K13 to K17 | ✅ | `sec24_k01` ... `sec24_k17` in `GuardRailBadExamplesTest`; classes `BadAliasForNative`, `BadAliasForText`, `BadGeneratedSql`, `BadHqlSelect`, `BadCriteriaFunction`, `BadAbstractController`, `BadServletBean`, `BadRequestHandlerSubclass` in `com.hsp.badexamples`; `BadRepositoryDefinition`, `BadSpecificationOverPerson` in `com.hsp.people.badexamples` |
| 3 Resource check with its own failing example | ✅ | `ResourceRules` + `ResourceRulesTest` (11 tests: production resources clean; each of 5 forbidden files and 4 settings found in a temporary folder; an ordinary folder clean) |
| 4 Normalisation K05 to K09 | ✅ | `GuardRails.normalise`, test `sec24_normaliseReadsTextLikeTheQueryParser`, `BadQueryTricks` (9 queries incl. a double-quoted name and SpEL that writes text), `sec24_k05_toK09_...` |
| 5 Cases moved | ✅ | `knowngaps/Round3Examples` keeps only K12, `people/knowngaps` deleted; `GuardRailRound3KnownGapsTest` has the one case K12 |
| 6 ADR-007 "Amended 2026-12-12 (SEC-24)" with "Limits", registry, this section | ✅ | ADR-007; `FEATURE_REGISTRY.md` row GuardRails |
| 7 Full verify | ✅ | below |

- **K10 (StatementInspector):** refused by type (a class that implements or uses it) and by the resource check (the setting). `TenancyHibernateConfig` uses `HibernatePropertiesCustomizer`, so that type cannot be banned; it is the one customizer and is read in review (ADR-007 Limits, point 3).
- **K17:** refused when a class uses the Criteria API or `Specification` and names `Person` or `Society` (platform repositories exempt). Slice B builds its lists from `Member` and reaches the person through `join`/path, so no exception was needed and **no list entry was added**.
- **Reflection on class files:** two rules now call `JavaClass.reflect()` (`@Query` merged annotation, `@RepositoryDefinition`). They load the compiled class, as the platform-repository rule already did.
- **Not proven by a database run:** the good queries were checked by the rules only, not parsed by Hibernate (`GoodSliceBQueries` is never created). The people list of slice B is run against PostgreSQL in its integration tests, so the functions it really uses are proven there.
- **Results:** `./mvnw.cmd -B verify`: BUILD SUCCESS, unit tests 183 run, 0 failed; integration tests 225 run, 0 failed. `GuardRailBadExamplesTest` 54/54, `GuardRailRulesTest` 15/15, `GuardRailGoodExamplesTest` 3/3, `GuardRailRound3KnownGapsTest` 1/1, `ResourceRulesTest` 11/11, `ArchitectureRulesTest` 7/7.

## 15. Slice B "people" (T-13 to T-19, 2026-12-12, developer)

Branch `feature/F-002-authentication-roles`. F-002 is **not Done**: DC-1 to DC-6 and AC-8.9 are not passed (phone checks need a device; the Manager signs off).

### 15.1 Task checklist
| Task | Status | Commit |
|---|---|---|
| S24-1 SEC-24 guard rules (section 14) | ✅ | 0e1ad6e |
| T-13 people list and details (`GET /people`, `GET /people/{id}`) | ✅ | 6c88d36 |
| T-14 people write (invite, renew, cancel, edit, number, deactivate, reactivate), permission matrix | ✅ | ec8401f |
| T-15 `PUT /me` | ✅ | b3ad9b0 |
| T-16 shared: people hooks, schemas, list state, OpenAPI contract | ✅ | de95aea |
| T-17 web: `ListPage` kit, People, Invite, Person, profile edit, Playwright spec | ✅ | f90e5bd, 2621c46 |
| T-18 mobile: `ListScreen` kit, People, Invite, Person, profile edit | ✅ | cbde3c6 |
| T-19 registry, these notes, README check, all tests | ✅ | the last commit of this stage |

### 15.2 Files (main ones)
**Backend** `com.hsp.people`: `controller/PeopleController` (9 endpoints, `@PreAuthorize` on each), `MeController` (`PUT /me`); `service/PeopleQueryService`, `PeopleCommandService`, `ProfileService`; `repository/MemberRepository` (`search`, `countActiveWithRoleExcept`, `findByPerson_Id`); `dto/*`; `mapper/PeopleMapper`. `com.hsp.society`: `SocietyRepository.findWithLockById`, `SocietyService.lock`. `com.hsp.common`: `paging/PageQuery.toPageable`, `paging/PagingParameters`, `paging/PageResponse` (fields marked required in OpenAPI), `entity/HspRepository.forceIncrementVersion`.
**Shared** `packages/shared`: `api/people.ts`, `api/hooks/people.ts`, `validation/people.ts`, `list/*`, `api/openapi.json` and `schema.d.ts` (regenerated with `pnpm api:sync`), `i18n/locales/en.json` (the temporary key `people.comingSoon` is removed).
**Web**: `components/list/{ListPage,DataTable,FilterBar,Pagination}`, `components/form/{CheckboxGroup,NativeSelect}`, `components/ui/table`, `components/people/*`, `components/profile/ProfileEditForm`, routes `/people`, `/people/invite`, `/people/[id]`, `e2e/people.spec.ts`.
**Mobile**: `components/list/{ListScreen,Filters}`, `components/form/{CheckboxGroup,confirm}`, `components/home/PeopleScreen`, `components/people/*`, `components/profile/ProfileEditForm`, routes `people/invite`, `people/[id]`.

### 15.3 Every query and Specification that touches `Person` or `Society` (asked by the Manager)
No `Specification` or Criteria code touches them (rule K17 would fail the build). The list:
| Where | What | Society isolation |
|---|---|---|
| `MemberRepository.search` (JPQL `@Query`) | Lists people through `join m.person p`; no `from Person`. Functions used: `lower`, `coalesce`, `cast`, `array_contains` (all in the list of ADR-007) | `Member` has `@TenantId`; the join cannot leave the society |
| `MemberRepository.countActiveWithRoleExcept`, `findByPerson_Id` (derived) | Last-admin check; the member of a person in my society | `@TenantId` |
| `PersonRepository.findByMobile` (existing, platform-level) | Number in use? Used only by `PeopleCommandService.refuseNumberInUse` and the login code path | Platform-level on purpose: the number is unique across societies (BR-1). A person of another society answers `MOBILE_NOT_AVAILABLE` without name or id |
| `PersonRepository.findAllById` | Names of the inviters in `PeopleQueryService.inviterNames` (ids come from members of my society) | ids come from `@TenantId` rows |
| `persons.save`, `saveAndFlush`, `delete` (inherited) | Invite, edit, number change, cancel invite (soft delete), `PUT /me` | Reached only through a member of my society, loaded with `@TenantId` |
| `SocietyRepository.findWithLockById` (derived, `PESSIMISTIC_WRITE`) | `SocietyService.lock` takes the society row first in every admin function (last-admin rule, AC-6.5) | The id is the one of the caller's society |

### 15.4 How to run and test
- Backend: `cd backend && ./mvnw.cmd -B verify` (Git Bash cannot run `./mvnw`). New tests: `PeopleListIT` (8), `PeopleWriteIT` (16), `PermissionMatrixIT` (4), `ProfileUpdateIT` (5), `PeopleCommandServiceTest` (4), `PeopleQueryServiceTest` (3).
- Front-end: `pnpm test`, `pnpm lint`, `pnpm format:check`, `pnpm typecheck`.
- Browser: follow `web/README.md` (the spec `people.spec.ts` is new; it uses the invented people "QA Person 201" to "QA Person 206" and creates and cancels one invite with a new number per run). Screenshots in `docs/features/F-002-authentication-roles/screenshots/` (`S-5-*`, `S-6-*`, `S-7-*`, `S-8-*`, at 1280 and 390 px; I looked at the list, the invite error, the person edit and the error state).
- Mobile: automated tests only (jest-expo). **No phone check was done; no claim is made.**
- Test users: admin `9000000101` (Asha Patil), resident `9000000102`; codes via Mailpit `http://localhost:8025`.

### 15.5 Build and test results
Last run before the push (2026-12-12): backend `./mvnw.cmd -B verify` BUILD SUCCESS (190 unit tests and 258 integration tests, 0 failures); `pnpm --filter @hsp/shared test` 208 passed; web 76 passed; mobile 79 passed; `pnpm lint`, `pnpm format:check`, `pnpm typecheck` clean; Playwright 44 passed on a fresh database (3.4 minutes). CI: see section 15.9.

### 15.6 Self-verification: acceptance criteria
| ID | Status | Evidence |
|---|---|---|
| AC-3.1 | ✅ | `PermissionMatrixIT.everyRoleMayDoExactlyWhatTheTableSays` (every role x every action), `withoutALoginEveryActionIsAnswered401`, `aPersonWithSeveralRolesHasTheUnion` |
| AC-3.4 | ✅ | `PeopleListIT.anotherSocietyIsNeverVisible...`, `PeopleWriteIT.aPersonOfAnotherSocietyCannotBeChanged...` |
| AC-3.5 | ✅ | `PeopleWriteIT.rolesChangeAndTakeEffectWithTheNextRequestOfThePerson` |
| AC-4.5 | ✅ | web `e2e/auth.spec.ts` (home with People) and `people.spec.ts` (People opens the list) |
| AC-5.1 | ✅ | `PeopleWriteIT.anAdminInvitesAPerson...`; `InviteScreen.test` (web, mobile); `people.spec.ts` (list shows "Invited", "by Asha Patil") |
| AC-5.2 | ✅ | `PeopleWriteIT.aFlatLabelIsRequired...`; web and mobile `InviteScreen.test` "shows an error on the field"; `people.spec.ts` |
| AC-5.3 | ✅ | `PeopleWriteIT.onlyTheSixRolesExist...`; both `InviteScreen.test` "six roles only" |
| AC-5.4 | ✅ | `PeopleWriteIT.aNumberOfMySociety...`, `aNumberOfAnotherSociety...`; both `InviteScreen.test`; `people.spec.ts` screenshot `S-6-invite-number-in-use` |
| AC-5.5 | ✅ | both `InviteScreen.test` (text with society and address, copy on web, share sheet on phone); `buildInviteText` test in shared |
| AC-5.7 | ✅ | `PeopleWriteIT.anExpiredInviteIsRenewed...`; both `PersonScreen.test` "renews and cancels" |
| AC-5.8 | ✅ | `PeopleWriteIT.aCancelledInviteIsGone...`; both `PersonScreen.test` |
| AC-6.1 | ✅ | `PeopleListIT` (list, search, filters, paging, sorting, masked numbers); `PeopleListScreen.test`, mobile `PeopleScreen.test`; `people.spec.ts` |
| AC-6.2 | ✅ | `PeopleWriteIT.rolesChange...`, `onlyTheSixRoles...` (at least one role); both `PersonScreen.test` edit |
| AC-6.3 | ✅ | `PeopleWriteIT.aDeactivatedPersonIsRefusedAtOnce...`; both `PersonScreen.test` (question first) |
| AC-6.4 | ✅ | same test (comes back); `people.spec.ts` reactivate |
| AC-6.5 | ✅ | `PeopleWriteIT.anAdminCannotDeactivateHimself...`, `...anAdminCannotChangeHisOwnRoles...`, `twoAdminsWhoDeactivateEachOther...`; `PeopleCommandServiceTest` (LAST_ADMIN, lock order); screens hide the buttons for self |
| AC-6.6 | ✅ | `PeopleWriteIT.aNewNumberEndsTheSessions...`, `aNumberChangeIsRefused...`; both `PersonScreen.test` (bad number, taken number, question) |
| AC-6.7 | ✅ | `PeopleWriteIT.aChangeOfTheNameAloneRaisesTheVersion...`, `stateChangesNeedTheCurrentVersion`; both `PersonScreen.test` (stale message, version sent) |
| AC-6.8 | ✅ | `SessionAuthenticationIT` (slice A) and `GuardRailBadExamplesTest` (SEC-11 rule); the cancel-invite soft delete of a lazy Person proxy was a real bug fixed here (section 15.7) |
| AC-7.2 | ✅ | `ProfileUpdateIT.iChangeMyNameEmailAndLanguage...`; both `ProfileScreen.test` edit; `people.spec.ts` |
| AC-7.4 | ✅ | `ProfileUpdateIT.numberRolesFlatLabelStatusAndSociety...`; both `ProfileScreen.test` "no field for the number" |
| AC-7.5 | ✅ | `ProfileUpdateIT.anEmptyNameOrABadEmail...`; both `ProfileScreen.test`; `people.spec.ts` screenshot `S-8-profile-edit-error` |
| AC-8.7 | ⚠️ | Mobile tests cover login, session, home, people and profile (79 tests); the Android and iOS bundles are built by CI (`expo export`). Not checked on a phone |
| AC-8.8 | ✅ | `i18n/keys.test.ts` passes (every key used exists in English; no hard-coded text) |

| Task | Status | Evidence |
|---|---|---|
| S24-1 | ✅ | section 14, ADR-007 "Amended 2026-12-12 (SEC-24)" with "Limits" |
| T-13 to T-19 | ✅ | the checklist 15.1 and the tests above |

### 15.7 Deviations from the design, and findings
1. `existingPersonId` in the `MOBILE_IN_USE` problem is the **member id** (the id the screens open). `existingName` was added to the problem so the text names the person (AC-5.4).
2. LAST_ADMIN cannot be reached through the API (the actor is always another active admin after the society lock), so it is covered by `PeopleCommandServiceTest` only.
3. **Bug found and fixed:** `HspRepositoryImpl.delete` lost the package-private `markDeleted` on a lazy `Member.getPerson()` proxy, so a cancelled invite did not soft-delete the person. It now unproxies first.
4. Person-only changes would not raise the version of the member row; `HspRepository.forceIncrementVersion` (new) does it, used for the edit and `PUT /me`.
5. Search without the right to see numbers matches only the full number or its last 4 digits or fewer (design rule); the query uses empty-string sentinels instead of null parameters (PostgreSQL cannot type a null `lower()` argument).
6. The invite endpoint answers 201 with `Location`; the OpenAPI contract shows 200 because springdoc takes the default. Clients accept both.
7. The edit form disables the roles for the person's own entry and shows `OWN_ACCESS`.
8. On the phone the invitation text is shared with the system share sheet (`Share`) instead of a clipboard library (no new dependency); the text and the check are the same as on the web.
9. `ListPage` and `ListScreen` still use the key `people.loadFailed` for the failed list through a prop on the phone (`loadFailedText`) but not on the web (hard link to the key); F-003 should pass it as a prop on the web too.

### 15.8 Known limitations
- No phone check (DC-1 to DC-6 open). Mobile list is one page at a time with Previous and Next (not infinite scroll as the old registry line said).
- Hindi and Marathi texts of the new keys are missing (Q9, English only until after slice B).
- The Playwright spec needs the stack of `web/README.md` and about 20 seconds more.

### 15.9 CI
CI run `48945512536` on commit `a9d3aeb` (all slice B code and the handoff): completed, success (backend, format, lint, typecheck, tests, `next build`, `expo export`). The run of the T-19 commit was cancelled by the next push (the workflow cancels older runs).
