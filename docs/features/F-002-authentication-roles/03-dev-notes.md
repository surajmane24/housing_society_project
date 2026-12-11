# F-002 Dev notes: slice A "log in safely" (T-1 to T-12 done)

**Developer:** developer · **Date:** 2026-12-11 · **Branch:** `feature/F-002-authentication-roles` · **Slice B (T-13 to T-19) is NOT started.**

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
