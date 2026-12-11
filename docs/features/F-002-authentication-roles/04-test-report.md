# F-002 Authentication & roles, slice A "log in safely" (T-1 to T-12): Test report
**Author:** tester · **Date:** 2026-12-11 · **Build/commit:** `7004c98` (code of `0424d3c`) plus the tester's new test file · **Round:** 1 · **CI on `7004c98`:** run `48814809539`, green

## Verdict, round 1 (2026-12-11): PASS WITH MINOR ISSUES
**Round 2 (fix round, 2026-12-12): PASS WITH MINOR ISSUES, one new Minor defect F-002/BUG-3. See "Round 2" at the end of this file.** BUG-1 is closed, BUG-2 is closed (web ✅, mobile tests only).

No Critical and no Major defect found. Two Minor defects (BUG-1, BUG-2). **BUG-2 needs a ruling by the Manager:** the AC text of AC-2.3 applies to web and mobile, and mobile does not do the second half of it. I rated it Minor because the person only lands on the home screen instead of the wanted page. If the Manager counts an AC that is not met as Major, the verdict becomes FAIL for that one point.

Scope: slice A only. Slice B ACs (5.1 to 5.5, 5.7, 5.8, 6.1 to 6.7, 7.2, 7.4, 7.5, 3.1, 3.4, admin side of 3.5, People screen of 4.5) are out of scope and not judged. **DC-1 to DC-6: deferred, not passed (no phone, no emulator was used). AC-8.9: open, not tested.**

## 0. How I tested
- Environment: `pnpm infra:up` first (containers re-created; see section 5, point 1), own database `hsp_f002_web` (dropped and created fresh, then the README steps for the first society), backend `spring-boot:run` with `DB_URL` pointing to it, production build of the web app (`next start`), Chrome 158 (installed), Mailpit for codes. Database `hsp` untouched: still at Flyway V1, no `society` or `person` table (checked at the end). `hsp_f002_dev` untouched. Throw-away database `hsp_f002_qa4` (for AC-4.3) dropped.
- Test people (invented): admin `9000000101` "Asha Patil", resident `9000000102` "Ravi Kulkarni" (developer's data), and my "QA" owners `9000000201` to `9000000206` plus one deactivated (`…207`) and one with an expired invite (`…208`).
- No code, token or secret is written in this report or the screenshots. Screenshots I took went to a temporary folder, not into the feature folder (the developer's 28 screenshots were looked at: S-1 login, code, wrong code, session ended, S-3, S-4, no access, S-8, logout-all dialog; no defect except a white strip below the dialog overlay in the full-page 390 px shot, a screenshot artefact).

## 1. AC coverage
Legend: ✅ proven by me; ⚠️ partly; ❌ not met. "Own run" = I ran it myself. Types: unit, API (real HTTP against the running backend), IT (backend integration test on Testcontainers), E2E (Playwright, Chrome), manual.

| AC | Test cases | Type | Result | Evidence |
|---|---|---|---|---|
| AC-1.1 | TC-1.1-1 code for a registered number answers 202 with masked number, 300 s, 60 s; TC-1.1-2 exactly one mail arrives | API, E2E, IT | ✅ | `POST /auth/otp` 202 `+91 ******0201`; Mailpit: 1 mail for 201, 0 for deactivated, expired invite, unknown; own run of E2E 1 and `LoginCodeIT` |
| AC-1.2 | TC-1.2-1 right code logs in on web and shows name, society, roles | E2E, API, IT | ✅ | E2E 1 (greeting, society, roles); `/me` 200 after login; `MeIT` |
| AC-1.3 | TC-1.3-1 `9000000201`, `+91 90000 00202`, `090000 00203` all give the right masked number (UI); TC-1.3-2 same person in another notation hits the same 60 s limit; TC-1.3-3 invalid: `12345`, `5000000000`, 11 digits, letters, `+44…`, empty, missing field give 400 with a field error and no mail | E2E (new), API | ✅ | `explore.spec.ts` "AC-1.3"; API checks, 400 `validation.mobile`; Mailpit unchanged |
| AC-1.4 | TC-1.4-1 known, deactivated, expired-invite and unknown numbers answer identically for `otp` (202, same body, same keys, 8 to 15 ms each); TC-1.4-2 wrong codes count down 4 to 0 for known and unknown numbers alike; TC-1.4-3 no mail for the non-registered ones | API, IT | ✅ | explore scripts; `LoginCodeIT.unknownDeactivated…` (whole bodies compared). Timing: 5 calls each, known 8 to 10 ms, unknown 8 to 9 ms |
| AC-1.5 | TC-1.5-1 five wrong codes in the screen show "Tries left: 4, 3, 2, 1, 0"; TC-1.5-2 then the right code is refused | E2E (new), API | ✅ | `explore.spec.ts` first test; API `OTP_INCORRECT` triesLeft 4..0, then `OTP_NOT_VALID` |
| AC-1.6 | TC-1.6-1 used code again refused; TC-1.6-2 replaced code refused, newest works; TC-1.6-3 code 6 min old refused, 4 min old works; TC-1.6-4 code after the 5th wrong try refused | API (own script, with the clock moved in the database), IT | ✅ | results `400 OTP_NOT_VALID` / `400` / `200`. Note: a replaced code answers "wrong code" (counts as a try), which keeps it indistinguishable; fine |
| AC-1.7 | TC-1.7-1 "Send again in 0:xx" disabled, then enabled after 60 s with text "Send again"; click gives a new countdown and a new code that logs in; TC-1.7-2 direct API second request within 60 s gives 429 | E2E (new, waits 60 s), API | ✅ | `explore.spec.ts` first test (1.0 min); API 429 `retryAfterSeconds` 60 and `Retry-After: 60` |
| AC-1.8 | TC-1.8-1 hourly limit (5), TC-1.8-2 daily limit (10), TC-1.8-3 address limit (30, hit at the 31st), TC-1.8-4 unknown number counted too, TC-1.8-5 screen text | API (own script, clock moved in the database), E2E (new) | ✅ with BUG-1 | 429 problem+json with `retryAfterSeconds` 3000 / 81419 / 3600; no mail sent; `X-Forwarded-For` did not bypass the address limit. Screen text: "Please wait 2999 seconds before you ask for a new code." (BUG-1) |
| AC-1.9 | TC-1.9-1 same code sent twice at the same moment | API, IT | ✅ | `[200, 400 OTP_NOT_VALID]`; `LoginCodeIT.theSameCodeAtTheSameMomentLogsInOnlyOnce` |
| AC-2.1 | TC-2.1-1 web: new browser context with the cookie is still logged in; TC-2.1-2 mobile | E2E, jest | ✅ web, ⚠️ mobile | Own run E2E 2. Mobile only `navigation.test` (mocked); real restart is DC-4, not passed |
| AC-2.2 | TC-2.2-1 two tabs, both get 401 once; TC-2.2-2 **overlap proof**: renewals of two tabs measured in time | E2E, IT | ✅ | Own run of the developer's two tests (pass). The developer's test counts `refresh` calls (at least 4) but does not show that they overlap. My new test slows the renewal by 400 ms and measures the intervals: **with Web Locks 2 calls, 0 overlap (serialised); without Web Locks 2 calls, 2 overlap**, both tabs stay logged in, no `SESSION_REUSED` entry. Without locks the 30 s window of the server carries it. Also Firefox (see TC-X-1) |
| AC-2.3 | TC-2.3-1 web: ended session shows "Please log in again.", after login the wanted page opens; TC-2.3-2 mobile | E2E, jest | ✅ web, ❌ mobile (BUG-2) | Own run E2E 6. Mobile: code read (`app/_layout.tsx`, `Stack.Protected`): after login the first screen (home) opens, no wanted page is kept; the developer says the same |
| AC-2.4 | TC-2.4-1 logout: old access token gives 401 at once, old cookie 401, cookie cleared; TC-2.4-2 Back button shows no name; TC-2.4-3 other tab leaves; TC-2.4-4 storage holds no login data after logout | API, E2E | ✅ | API: logout 204, `Max-Age=0`, `/me` with old token 401, refresh 401. Own run E2E 5; my keyboard test: after logout only the key `hsp.lang` (language) is in storage, `document.cookie` empty |
| AC-2.5 | TC-2.5-1 "Log out of all devices" asks first, then every session ends | E2E, IT | ✅ web, ⚠️ mobile (jest only) | Own run E2E 6; `RefreshAndLogoutIT`; dialog screenshot looked at |
| AC-2.6 | TC-2.6-1 old renewal token again within 30 s works; TC-2.6-2 after 32 s refused and the session ends (the newest token is refused too); TC-2.6-3 no false trigger by two tabs | API (own, real 32 s wait), E2E | ✅ | `200, 200, 401, 401`, audit `SESSION_REUSED` = 1 (only from this test); two-tab tests: 0 new entries |
| AC-2.7 | TC-2.7-1 no token, bad token, `Basic`, empty `Bearer` give 401 `application/problem+json`; TC-2.7-2 page without login leads to `/login?next=`; TC-2.7-3 unknown paths and `/actuator/env` also 401 | API, E2E | ✅ | API list; E2E 1. `/v3/api-docs` is open only in the local profile (expected, AC-8.2) |
| AC-2.8 | TC-2.8-1 web: cookie `HttpOnly; SameSite=Strict; Path=/api/v1/auth`, not in the JSON body, `document.cookie` empty, `localStorage`/`sessionStorage` without token; TC-2.8-2 mobile: refresh token in the body only for `MOBILE`, stored via secure store only | API, E2E, jest, code reading | ✅ web, ⚠️ mobile in tests only | Cookie flags read from the real response. `Secure` is absent locally because `cookie-secure` is off in the local profile and true in the base settings (code reading); not checked on https. Mobile: `secureTokenStore.ts` is the only user of `expo-secure-store` with `WHEN_UNLOCKED_THIS_DEVICE_ONLY` (read); jest only; secure store on a phone not proven (DC-4) |
| AC-3.2 | TC-3.2-1 resident: no "People" in the menu, `/people` shows "You do not have access"; TC-3.2-2 admin sees People; TC-3.2-3 mobile | E2E, jest | ✅ web, ⚠️ mobile (jest) | Own run E2E 1 and 7; screenshot `S-4-no-access`. Note: the People page itself is a placeholder |
| AC-3.3 | TC-3.3-1 two roles give the union | unit | ✅ | `RolePermissionsTest` (own backend run). The login with two roles by an admin is slice B |
| AC-3.5 | TC-3.5-1 deactivated person's still valid access token refused on the next request; TC-3.5-2 reactivated works again; TC-3.5-3 soft-deleted refused | API (own, direct database change) | ⚠️ | `401 / 200 / 401`. The change by an admin through the API is slice B |
| AC-3.6, 3.7 | build rules fail on bad examples | IT/unit | ✅ | own `mvnw verify`: `GuardRailRulesTest`, `ArchitectureRulesTest`, `GuardRailBadExamplesTest`, `PublicApiConsistencyIT` pass. I did not write new bad examples |
| AC-3.8 | record created by a logged-in person carries the person | IT | ✅ | `SessionAuthenticationIT` (own run). Not repeated by hand |
| AC-4.1 | TC-4.1-1 empty system, setup with the README steps | manual | ✅ | `pnpm setup:first-society` with `DB_URL` of my own database: "Set-up done… (+91 ******0101, status Invited)"; 1 society, audit `SETUP` |
| AC-4.2 | TC-4.2-1 run again, same and other data | manual | ✅ | "Already set up. Nothing was created or changed."; counts unchanged (also with the backend running on 8080: the command uses no port) |
| AC-4.3 | TC-4.3-1 invalid number (`12345`, `5876543210`), blank society name, one-character admin name | manual | ✅ | "NOT DONE. The admin mobile number is not a valid Indian mobile number…", "…society name must have 2 to 150 characters", "…admin name must have 2 to 100…"; 0 societies, 0 persons afterwards |
| AC-4.4 | TC-4.4-1 no endpoint, no page | API, IT | ✅ | `/api/v1/setup` 401 without login, not in the OpenAPI list (9 paths: actuator, 5 auth, 2 me); `FirstSetupIT` |
| AC-4.5 | TC-4.5-1 first admin sees society name and "People" | E2E | ⚠️ | Own run E2E 1. The People screen behind the item is a placeholder (slice B) |
| AC-5.6 | TC-5.6-1 first login shows welcome; other pages closed while Invited; TC-5.6-2 one-character name gives an error on the field, nothing saved; TC-5.6-3 name and language saved, status Active, welcome not shown again | E2E (new), IT | ✅ | `explore.spec.ts` "AC-5.6"; database checked after each step |
| AC-6.8 | TC-6.8-1 soft-deleted person's token refused; number frees | API, IT | ✅ | `401` for soft-deleted (own); ITs from own run |
| AC-7.1 | TC-7.1-1 profile shows name, number, email, language, society, roles, status; flat label | E2E, jest | ✅ | screenshot `S-8-profile` (admin, no flat label so the row is hidden, by design); the flat row for a resident is in `ProfileScreen.test` (mobile) and the code (web); not seen in a browser |
| AC-7.3 | TC-7.3-1 a person with language Marathi opens the app (new browser) in Marathi; texts without translation show English | E2E (new) | ⚠️ | Login page of a new browser is English, after login the stored language `mr` is applied (select shows "मराठी" after logout), all texts English because `hi.json`/`mr.json` lack the 91 new keys (Q9 default). So "opens in that language" is only true for the language select; no real Hindi or Marathi text exists to see. Mobile `AppLayout` effect has no test of its own (confirmed by reading) |
| AC-7.6 | TC-7.6-1 `/me?id=<other person>` returns the caller's own profile; `/me/<id>` 404 | API, IT | ✅ | `QA Person 201` returned when asking for the resident's id |
| AC-8.1 | TC-8.1-1 headers on `/login`, `/`, `/profile`; TC-8.1-2 console free of policy errors in production build; TC-8.1-3 `next dev` with console open | E2E, manual | ✅ | Own run E2E 8 (CSP with nonce, `frame-ancestors 'none'`, nosniff, Referrer-Policy, no `X-Powered-By`, `no-store`). `next dev`: login, code, home, profile, people, status, logout with console captured: no CSP violation and no page error. Only console errors: a 404 and a 401 (see observation 3) |
| AC-8.2 | TC-8.2-1 built jar with no settings; TC-8.2-2 with minimal settings but `http` addresses | manual, IT | ✅ (as designed: does not start) | Jar without any environment: exit 1, message lists each missing setting (JWT secret, hash key, code delivery, web app URL, CORS). With `http://` addresses: refused ("must start with https://"). The "starts and is safe" path is only in `ProductionAttackSurfaceIT` / `DocsDisabledIT` (own run, pass) |
| AC-8.3 | each bad setting is refused | unit | ✅ | `StartupSettingsGuardTest`, `LoginCodeSenderGuardTest` (own run); partly seen live (above) |
| AC-8.4 | TC-8.4-1 backend log after about 60 logins and 100 failures has no code, token or number; TC-8.4-2 audit rows hold no code or token; TC-8.4-3 no API answer holds a code | manual, IT | ✅ | log (492 lines) searched for 6-digit numbers, `eyJ…`, `refresh…=`, `9000000…`: none (the log has no numbers at all, even masked); audit `LOGIN_FAILED` detail holds only `+91 ******0101`; API answers read, no code |
| AC-8.5 | TC-8.5-1 code readable in Mailpit | manual, E2E | ✅ | mail: subject "HSP login code", to `91<number>@otp.hsp.local`, "XXXXXX is your HSP login code. Valid for 5 minutes…" as the README says |
| AC-8.6 | TC-8.6-1 screenshots exist at 1280 and 390 px, normal and error; TC-8.6-2 no sideways scroll at 390 px on login, home, profile, people, status | manual, E2E (new) | ✅ for slice A | 28 screenshots looked at (9 of them in detail); `explore.spec.ts` "AC-8.6" passes. Screenshots of the 429 message and of the "server cannot be reached" state do not exist (not required, not "main" states) |
| AC-8.7 | TC-8.7-1 tests cover login, session, home, profile; bundles build | jest, CI | ⚠️ | Own runs: mobile 39 jest tests pass; `expo export` Android and iOS bundles built (own run); CI green. People screens: slice B. Mobile screens never run on a device or emulator |
| AC-8.8 | TC-8.8-1 every key exists in English; TC-8.8-2 no raw keys on screen after switching to Hindi/Marathi | unit, E2E (new) | ✅ | `i18n/keys.test.ts` (own run: shared 141 pass); `explore.spec.ts` "Language switch" |
| AC-8.9 | – | – | ❌ open, not tested | The README steps for the first society and first login were followed on my machine (see section 5); that is **not** the timed clean-machine run |
| DC-1 to DC-6 | – | – | ⛔ deferred, **not passed** | no phone or emulator used |

Extra checks of my own (no AC number): TC-X-1 Firefox (the Playwright build, downloaded to a temporary folder only): login, `/profile` redirect, two tabs (Web Locks exist there: `navigator.locks` is an object; 2 calls, 0 overlap), cookie not readable, logout with the other tab leaving through `BroadcastChannel`, Back button shows no name: all fine (one console message, observation 2). Not tried: Safari, WebKit. E-2 network refused (clear message, number stays), E-8 session ended while the welcome form is open (login screen with "Please log in again.", nothing saved), E-9 login page while logged in goes home, and `?next=https://evil.example/` is ignored: all ✅ (E2E).

## 2. Defects
| ID | Severity | Title | Steps | Expected | Actual | Location |
|---|---|---|---|---|---|---|
| BUG-1 | Minor | The waiting time of the rate limit is shown in raw seconds | Ask for a code 5 times in an hour for one number (or 10 in a day), then on the login screen ask again | A message a person can read, for example "Please try again in 50 minutes" (AC-1.8 "says when to try again") | "Please wait 2999 seconds before you ask for a new code." For the daily limit the API says 81419 seconds, the screen would show "Please wait 81419 seconds" (about 22 hours) | `packages/shared/i18n/locales/en.json` `errors.RATE_LIMITED` with `{{retryAfterSeconds}}`; text built in `packages/shared/api/errors.ts` (`describeError`); same text on mobile. Fix idea: one shared formatter for minutes and hours |
| BUG-2 | Minor (proposed). **Manager ruling needed** | Mobile: after a session ended, login does not lead to the page that was wanted | Mobile app, logged in on the profile screen, session ends (for example "log out of all devices" on another device and the app renews), log in again | AC-2.3: "after login I land on the page I wanted" (the AC applies to web and mobile; section 3 of the requirements) | The mobile app shows "Please log in again" and after login always opens the home screen. The web app does it right. The developer lists this as deviation 4 and open point | `mobile/app/_layout.tsx` (`Stack.Protected` switches to the first screen); no return path in `mobile/src` . Options: fix (keep the wanted route), or the Manager accepts it and changes the AC text for mobile |

No Critical or Major defect. Not defects, but worth a look: see section 5, points 2, 3 and 4.

## 3. Automated tests added
- `web/e2e/explore.spec.ts` (new, 13 Playwright tests, run after `auth.spec.ts` on the same stack; each starts from its own data; formatted and linted, `pnpm lint`, `format:check` clean):
  - five wrong codes in the screen, then the right code refused, "Send again" after 60 s (AC-1.5, 1.6, 1.7)
  - three number notations and the shared limit (AC-1.3)
  - hourly limit text on screen (AC-1.8, records the message)
  - Hindi and Marathi fall back to English, no raw keys, choice survives reload (AC-8.8, 7.3)
  - session ended while the welcome form is open (E-8)
  - server not reachable (E-2)
  - keyboard only login and logout; no login data in storage after logout (AC-2.4)
  - login page while logged in, and unsafe `?next=` ignored (E-9)
  - 390 px no sideways scroll on five screens (AC-8.6)
  - two-tab renewal overlap proof, with and without Web Locks (AC-2.2)
  - language of the profile on a new browser (AC-7.3)
  - welcome step: validation, save, activation, shown once (AC-5.6)
- No backend test was added: the 192 integration tests already cover each endpoint, and my API checks (scripts in a temporary folder, not kept) found no gap. No developer test was changed or weakened.
- Run: `pnpm --filter @hsp/web e2e` (needs the stack of `web/README.md`). The test "five wrong codes" waits about 60 s, the developer's test 6 about 50 s; the whole suite takes about 2.6 minutes.

## 4. Regression
| Suite | Run | Passed | Failed |
|---|---|---|---|
| Backend `./mvnw.cmd -B verify` (own run) | 83 unit + 192 integration | 275 | 0 (BUILD SUCCESS) |
| Shared (vitest) | `pnpm test` | 141 | 0 |
| Web (vitest) | `pnpm test` | 36 | 0 |
| Mobile (jest-expo) | `pnpm test` | 39 | 0 |
| `pnpm lint`, `format:check`, `typecheck` | own run | clean | 0 |
| `next build` (7 routes, all dynamic) | own run | ok | 0 |
| `expo export` Android + iOS | own run | ok (3.8 MB bundle) | 0 |
| Playwright, developer's 8 tests (own run, twice) | production build, Chrome | 8 | 0 |
| Playwright, my 13 tests + the 8 together | own run | 21 | 0 |
| F-001 features reused (status screen `/status` "Connected", health, error format, security chain, Flyway V1 untouched in `hsp`) | E2E, IT | pass | 0 |
| CI on `7004c98` | `gh run list` | run `48814809539` green | 0 |

## 5. Notes / observations
1. **Local containers re-created.** The first `pnpm infra:up` re-created the three containers but failed once: "ports are not available… 127.0.0.1:9000" (a short Windows port release delay after the old container stopped; nothing else listened there). The second run worked. Afterwards: Postgres, SeaweedFS (`chrislusf/seaweedfs:4.57`) and Mailpit (`axllent/mailpit:v1.34.1`) are pinned, all ports on `127.0.0.1` only (SEC-8, SEC-9 proven locally for the first time); databases `hsp`, `hsp_f002_dev`, `hsp_f002_web` all still there; no `down -v`. `jolly_poitras` untouched. Worth a line in the README ("if `infra:up` complains about a port after an update, run it again").
2. Firefox: one console message `Failed to fetch RSC payload for …/login. Falling back to browser navigation` once around logout and Back. Behaviour was correct (page loaded, no personal data). Chrome shows nothing. Not rated a defect; the developer may look at it.
3. Every page makes a request for `/favicon.ico` and gets 404 (checked with curl on the dev and production servers), so Chrome writes "Failed to load resource: 404" to the console on each page. It is not a policy error (AC-8.1 is met), but the developer's console watcher hides every "Failed to load resource" line, so this and an unexpected 4xx would not be noticed. Suggest adding a favicon.
4. `pnpm setup:first-society`: with the values given as environment variables (which `scripts/setup-command.mjs` supports) it works as described. With the three questions answered through **piped** input it stops after the first answers ("unsettled top-level await", exit 13). I could not test the questions in a real terminal (no terminal available to me), so **the interactive prompts of the README are not tested**. The product owner's first run will show it.
5. README steps otherwise followed literally against my own database (`DB_URL` set before the command; it took effect: `hsp` unchanged, my database got V2 to V4): infra, set-up, backend, web in `next dev`, login with the code from Mailpit, welcome, home: all worked as written. `pnpm dev:web` opens on `localhost:3000` as written.
6. The developer's two-tab test depends on the 30-second window of the server and counts calls; it would also pass with a broken lock. My overlap test proves the lock itself (0 overlap with locks, overlap without). Web Locks is now proven in Chrome and Firefox; Safari not tried.
7. A replaced or exhausted code answers `OTP_INCORRECT` or `OTP_NOT_VALID`; both are in the same shape for known and unknown numbers (AC-1.4). Response times of known and unknown numbers are equal within 2 ms in 5 tries each (indication only; the security tester should measure properly).
8. AC statuses where the developer's ✅ rests only on mocked or unit tests and I could not raise it: mobile parts of AC-2.1, 2.3, 2.5, 2.8, 3.2, 5.6, 7.3 and 8.7 (jest with a mocked secure store and navigation; no device, no emulator). They stay ⚠️ until the device checks.
9. Left running: nothing. I stopped the backend, the production web server and the dev server that I started (by process id); ports 3000 and 8080 are free; the temporary Firefox download is in the scratch folder only.

## Round 2: re-test of the fix round FR-1 to FR-11 (2026-12-12)
**Author:** tester · **Tested commit:** `a38dae7` (code of `ab95d4e`), plus my new test files · **CI on `a38dae7`:** run `48849285794` green; on `ab95d4e`: run `48848639398` green · **CI on my test commit `bb4df14`:** run `48863139348`, success (backend and frontend)

### R2.0 Verdict of round 2: PASS WITH MINOR ISSUES
No Critical, no Major defect. **One new Minor defect: F-002/BUG-3** (web: after a 429 on the renewal the client does not wait and renew once more; it shows "cannot be reached" and the person must press "Try again"; nobody is logged out). BUG-1 (waiting time in seconds) is **closed**. BUG-2 (mobile wanted page) is **closed for the web side and proven in jest for mobile; no phone was used**, so for mobile AC-2.3 stays ⚠️ "tests only". **DC-1 to DC-6 and AC-8.9 are not marked as passed.** Slice B is not judged. Database `hsp` was not touched (Flyway V1 checked at the end).

Because a defect is open, the security tester (review section 5.3) should start after BUG-3 is fixed, as the Manager's order says "only if there are no open defects". BUG-3 is small (see below); it does not touch the security findings SEC-12 to SEC-20.

### R2.1 How I tested
- Own new database `hsp_f002_qa5` (created empty, README steps only: `infra:up`, `CREATE DATABASE`, `setup:first-society`, backend `spring-boot:run` with `DB_URL`, `next build`, `next start`, Playwright; the name was changed in every command because `hsp_f002_web` exists). Dropped at the end. The developer's scratch databases `hsp_f002_fix` and `hsp_f002_fix2` dropped; `hsp_f002_dev`, `hsp_f002_web` kept.
- Chrome (installed), Mailpit for codes, all invented numbers `90000002xx` to `90000004xx`. No code, token or secret is written in this report.
- Backend `./mvnw.cmd -B verify` three times (default order, **reversed order** with `-Dsurefire.runOrder=reversealphabetical -Dfailsafe.runOrder=reversealphabetical`, default order again after all other work): each time 136 unit + 219 integration tests, 0 failures, 0 skipped, BUILD SUCCESS. The reversed run did change the order (checked: `WrongCodeLimitIT` and `LoginSecurityIT` ran at other positions), so the order dependency found by CI is not present in these two orders. It does not prove every order.
- The address of the test calls: Node resolves `localhost` to the IPv6 loopback, Chrome and `127.0.0.1` use IPv4; the two are counted as two different network addresses. I used this to test "another connection".

### R2.2 AC coverage of the fix round
Legend as in section 1. "R2" evidence is from this round.

| AC / item | Test cases (R2) | Type | Result | Evidence |
|---|---|---|---|---|
| F-002/BUG-1, FR-8 waiting-time text | TC-R2-1: 59, 60, 61, 89, 90, 91 s; 89, 90 min (5340, 5400 s), 5401 s, 91 min, 23 h, 81419 s, negative; both messages (`RATE_LIMITED`, `TOO_MANY_WRONG_CODES`) | vitest (new), jest mobile (new, 9), Playwright web (new, 9 edge values × 2 messages, mocked 429) | ✅ web, ✅ mobile in jest | 59 and 60 s read "60 seconds"; 90 s "90 seconds"; 91 s "2 minutes"; 89 min "89 minutes"; 90 min "90 minutes"; 91 min (5460 s) "about 2 hours"; 23 h and 81419 s "about 23 hours". All match design 14.8 FR-8 (rounded up, steps of 5 s up to 90 s, never a singular). 2999 s: 50 minutes (developer's test and screenshot). Observation O-1 |
| AC-1.4 same answers for known and unknown numbers | TC-R2-2 `otp` and wrong code (known vs unknown): identical bodies; TC-R2-3 over the limit: right code of a known number and a made-up number: identical 429 bodies; `otp` over the limit for known, other known and unknown number: identical; dead id: identical `OTP_NOT_VALID`; unknown number gets no mail | API in Playwright (new), script | ✅ | Compared whole bodies without request id and wait. `{OTP_INCORRECT, triesLeft 4}` for both |
| AC-1.5 five wrong codes | TC-R2-4 tries 4,3,2,1,0, then the right code refused | API script, E2E (`explore.spec.ts`) | ✅ | `OTP_INCORRECT:4 … :0`, then `400 OTP_NOT_VALID` |
| AC-1.6 (changed text: the code belongs to its request) | TC-R2-5 used code again → refused; 6 min old → refused; 4 min old → works; right code after 5 wrong → refused; TC-R2-6 two windows each with own code both log in; code of the other window = one wrong try of this window only; TC-R2-7 "Send again" (clock fast-forwarded in the page): new code works, old code is one wrong try; TC-R2-8 stranger asks for a code between and sends 12 calls without id or with a made-up id: `VALIDATION_FAILED` / `OTP_NOT_VALID`, no wrong code recorded, the person's tries untouched (still "Tries left: 4" after a wrong try), own code still works; TC-R2-9 reload on the code screen: number screen, no id in storage or address, asking at once gives the 60 s text, after the wait a new code works | API script, Playwright (new, 4 person tests) | ✅ | Expected answers are those of design 14.2 case table. A malformed id gives `BAD_REQUEST`, a missing id `VALIDATION_FAILED` |
| AC-1.7 60 s between codes, "Send again" | TC-R2-7, 9; `explore.spec.ts` (waits 60 s) | E2E | ✅ | pass in both full runs |
| AC-1.8 limits and message | TC-R2-10 hourly limit text (explore); new wrong-code limit: 20 wrong codes from one address → the next call, with the **right** code too, is 429 `TOO_MANY_WRONG_CODES`, `Retry-After` equal to `retryAfterSeconds` (3000 to 3600); code request refused too; `OTP_NOT_VALID` answers (40 of them) are not counted (0 rows); a spoofed `X-Forwarded-For`, `Forwarded`, `X-Real-IP` does not help; after the hour (records aged) the same code logs in; from another address (IPv4 loopback while the 20 came from IPv6) the same code logs in at once ("mobile data") | Playwright (new), `fixround.spec.ts` | ✅ | what the honest person sees: "Too many wrong codes came from your internet connection, maybe from other people who share it. Please try again in 60 minutes, or use another connection, for example mobile data instead of Wi-Fi." No "Tries left", no "Before you ask for a new code" |
| AC-1.8 parallel | TC-R2-11 60 parallel wrong codes (12 numbers × 5) from one address | Playwright (new), `WrongCodeLimitIT` (40 parallel) | ✅ | exactly 20 answered 400 `OTP_INCORRECT`, 40 answered 429; 20 rows in `login_failure` |
| AC-1.9 same code twice at once | TC-R2-12 | script, IT | ✅ | `200` and `400 OTP_NOT_VALID` |
| AC-2.2 two tabs | TC-R2-13 both two-tab browser tests of the developer and mine of round 1 | E2E | ✅ | 43 of 43 in both runs. See also F-002/BUG-3 (the retry after a 429) |
| FR-4 reuse of the renewal token (touches AC-2.2, 2.6) | TC-R2-14 one token used 13 times (mobile body): 10 answers 200, uses 11 to 13 answer 429 `RATE_LIMITED`, `Retry-After: 1`, no `Set-Cookie`; the newest token still works, `/me` 200; audit has `SESSION_RENEWED_AGAIN` for uses 2 to 10 and **one** row with `refused: true` for use 11 (not for 12 and 13) | API script | ✅ | the session lives; first refusal only once in the audit log |
| FR-4 client after a 429 | TC-R2-15 web: one 429 on the renewal at page load; TC-R2-16 two 429 in a row; TC-R2-17 shared unit with a lock that behaves like `navigator.locks` | Playwright (new), vitest (new) | ❌ TC-R2-15 (F-002/BUG-3), ✅ TC-R2-16 (no logout, cookie unchanged, "Try again" brings the person back), ✅ never signed out | see F-002/BUG-3 |
| AC-2.3 wanted page after login | TC-R2-18 web: unchanged (E2E 6); TC-R2-19 mobile: the 5 new jest tests with the real navigation guards (Profile → session ends → login → Profile; start with `/profile` without session → Profile after login; normal logout → home; invited person: welcome step first, then Profile; memory only, `/..//evil.example` refused) | E2E, jest | ✅ web, ⚠️ mobile "tests only" | I ran the mobile jest suite (55 tests) and read `mobile/app/_layout.tsx`, `(app)/_layout.tsx`, `wantedPage.ts`. **No phone, no emulator was used.** Small remarks in O-3 |
| AC-2.4, 2.5 | regression | E2E, IT | ✅ web, ⚠️ mobile jest | no fix touched them; E2E 5 and 6 pass |
| AC-8.3 start-up message | TC-R2-20 the built jar with the prod profile and valid settings but no login code sender (and the real local database credentials, own database) | manual, IT | ✅ | exit 1 with "The server does not start because of its settings: - There is no login code sender that reaches real phones (needed outside local, test and dev)". Without any settings the same list as in round 1. `StartWithoutSenderIT` pass |
| AC-8.6 screenshots | TC-R2-21 all 10 `fr-*` screenshots of the developer, my `fr-tester-wait-hours-390` and `S-2-code-wrong-390` looked at | manual | ✅ | O-2 (a line break inside "Wi-Fi") |
| AC-8.x | regression only | all suites | ✅ | see R2.4 |
| DC-1 to DC-6, AC-8.9 | – | – | ⛔ not passed | not tested |

### R2.3 Defects
| ID | Severity | Title | Steps | Expected | Actual | Location |
|---|---|---|---|---|---|---|
| **F-002/BUG-3** | **Minor** | Web: after a 429 on the renewal the client does not wait and renew once more | Web, logged in. Make the first renewal answer 429 with `retryAfterSeconds: 1` (in my test with `page.route`; in real life the 11th use of one token) and reload the page | Design 14.4 point 5 and FR-4: wait what the server says, renew once more, the person stays on the page | The page shows "The server cannot be reached. You are not logged out. Please check your connection and try again." at once; **no second renewal call is made** (seen: one call in 12 seconds). The person is not logged out and the cookie is unchanged; "Try again" brings the person back | `packages/shared/auth/session.ts`: `renewOnce(afterRateLimit = false)` is passed to `options.lock(renewOnce)`, and the web lock is `navigator.locks.request(name, work)`, which calls `work(lock)` with the **Lock object** as first argument. So `afterRateLimit` is truthy on the web and the retry is skipped. The developer's unit test uses a lock that passes no argument, so it did not see this. Fix idea: `options.lock(() => renewOnce())`, and a test with a lock that passes an argument. Mobile has no lock, so mobile is not affected (but see O-4) |

Why Minor: it only happens when one token was used more than 10 times; with Web Locks (all supported browsers) tabs renew one after the other and the cookie is new each time, so it is rare. Nobody is logged out, and one press on "Try again" repairs it. It is still a deviation from the accepted check of design 14.8 FR-4 ("Shared test: 429 does not sign out" is met; "waits and renews again" is not).

Proof tests, both written so that the suite stays green while the bug exists and turns red when it is fixed: `packages/shared/auth/session.weblock429.test.ts` (`it.fails`) and the first test of the last block in `web/e2e/fixround-tester.spec.ts` (`test.fail`). **The developer removes the two markers when the bug is fixed.**

### R2.4 Regression and runs
| Suite | Result |
|---|---|
| Backend `./mvnw.cmd -B verify`, three runs (default, reversed, default) | 136 unit + 219 integration each time, 0 failures, 0 skipped, BUILD SUCCESS |
| `pnpm test` shared (vitest) | 188 passed + 1 expected failure (my `it.fails`); before my additions 170 |
| `pnpm test` web | 52 passed |
| `pnpm test` mobile (jest-expo) | 55 passed (46 + my 9) |
| `pnpm lint`, `pnpm format:check`, `pnpm typecheck` | clean (also after my new files) |
| `next build` | ok (production build used for the browser runs) |
| Playwright, **whole suite on a newly created database, twice in a row** (README steps only) | run 1: 43 of 43 passed (3.3 min); run 2 right after: 43 of 43 passed (3.3 min). The 43 are: 8 `auth.spec.ts`, 13 `explore.spec.ts`, 3 `fixround.spec.ts`, 19 my `fixround-tester.spec.ts` (one of them an expected failure for BUG-3, counted as passed by Playwright). The wrong-code limit did not trip the second run, because `global-setup.ts` (`reset.sql`) empties `login_failure` |
| Features reused from F-001 | status screen, health, error format, security chain: pass in E2E / IT |
| CI | `48849285794` on `a38dae7` green, `48848639398` on `ab95d4e` green, `48863139348` on my commit `bb4df14` green |

### R2.5 Automated tests added in round 2 (no developer test changed or weakened)
- `packages/shared/format/wait.edges.test.ts` (new): the edge values and both messages, from the design text.
- `packages/shared/auth/session.weblock429.test.ts` (new): the Lock-argument test for BUG-3 (`it.fails`) and "never signed out".
- `mobile/src/components/auth/LoginScreen.test.tsx` (9 tests added at the end): the same edge values on the real mobile screen and the 23-hour wrong-code text.
- `web/e2e/fixround-tester.spec.ts` (new, 19 tests): two windows, "Send again", stranger in between, reload on the code screen, the wrong-code limit (not counted, known vs unknown, spoofed headers, other address, 60 parallel, honest person), nine edge values on the web screen, and the 429 on the renewal.
- Two screenshots `fr-tester-wait-hours-1280.png`, `fr-tester-wait-hours-390.png`.

### R2.6 What the developer was least sure of
| Point | Result |
|---|---|
| Parallel timing | Backend three runs green; 60 parallel wrong codes against the live server: exactly 20 counted (also in `WrongCodeLimitIT`). The CI-only order dependency: reversed order green. Not proven for every order |
| `remoteip` | The running server ignores `X-Forwarded-For`, `Forwarded`, `X-Real-IP` (limit not bypassed). Behind a proxy with a non-internal source: still not tried (developer: same) |
| Mobile wanted page | Jest with real guards only, see AC-2.3. **No phone used** |
| Client wait on 429 | Found a real defect: F-002/BUG-3 |
| Test people and repeated runs | Run twice on a new database: 43/43 both times |

### R2.7 Observations (not defects)
- **O-1** A wait of 91 minutes is shown as "about 2 hours" (5401 s and up). This is what design 14.8 says (hours above 90 minutes, rounded up), but a person waiting 91 minutes sees nearly 30 minutes more than real. Product owner may want "about 1.5 hours" later; not a defect.
- **O-2** On a 1280 px screen the line breaks inside "Wi-Fi" ("Wi-" and "Fi"). Cosmetic. A non-breaking hyphen in the text would fix it.
- **O-3** Mobile wanted page: the remembered page is also opened by a different person who logs in on the same phone after an expired session (it is memory only and still within the app's own pages, so no data of the first person is shown; the second person just lands on, for example, Profile). Also a deep link to an unknown page at start is remembered as is (`router.replace` to a not-found screen); not tried. Both only on a phone.
- **O-4** Mobile after a 429 on the renewal: the retry uses the same stored token, which is already over its limit, so it will 429 again and the person sees "Try again". The mobile token is replaced only by a successful call; so a phone that lost 10 answers in a row would stay on "Try again" until the person logs in again. Not tried (needs a phone); design 14.4 point 5 says the same, so I note it only.
- **O-5** Honest person with a still valid code over the limit: the screen keeps showing the code field with the message; "Send again in 1:00" is shown disabled even though a new code would be refused as well. Fine.
- **O-6** In `LoginScreen`, the first screenshot after the limit says "60 minutes" while the real wait is 59 minutes and some seconds (rounded up, by design).
- **O-7** iPhone steps of `03-dev-notes.md` section 11: I found no step that cannot work as written. Remarks for the product owner: step 1 starts the backend on the database `hsp`, which Flyway then moves from V1 to V7 for good (the notes say so); `pnpm setup:first-society` asks three questions, and the questions were never tried in a real terminal (also open from round 1); if the prompts fail, the environment variables of `web/README.md` step 2 work. Step 5 reads the mail at `http://localhost:8025` on the PC, which is right. The Windows Firewall box is the likely stumbling block. Step 7 (Expo Go and SDK 58) is unproven, as the developer says.
- **O-8** The `fr-*` shots by the developer are exactly the five states asked for; none shows the iPhone.


## ▶ START NEXT AGENT
| | |
|---|---|
| **Next agent** | `developer` (fix F-002/BUG-3 only), then `security-tester` for review section 5.3 |
| **Feature** | F-002 Authentication & roles, folder `docs/features/F-002-authentication-roles/` |
| **Branch** | `feature/F-002-authentication-roles` (base `housing_society_1`) |
| **Ready to start?** | ✅ Yes: `04-test-report.md` has the round 2 section (PASS WITH MINOR ISSUES, no Critical or Major defect, one open Minor defect F-002/BUG-3), my tests are committed and pushed |
| **Command** | `/next-step F-002` |
| **Waiting on you** | Nothing blocks. Not blocking: the iPhone check (Q7, `03-dev-notes.md` section 11), AC-8.9 (timed run or your word that it stays open), Q9 |

**Copy-paste prompt:**
> Use the **developer** agent for **F-002 Authentication & roles, slice A fix round, defect F-002/BUG-3 only** (`docs/features/F-002-authentication-roles/`).
> 1. Read first: `CLAUDE.md` → `04-test-report.md` (section "Round 2", defect F-002/BUG-3 and R2.7 observations) → `02-design.md` section 14.4 point 5 → the latest note in `HANDOFF.md` (tester → developer, 2026-12-12).
> 2. Work on branch `feature/F-002-authentication-roles` (`git switch feature/F-002-authentication-roles`, working tree must be clean). Never commit to `housing_society_1`.
> 3. Check before starting: the status in `docs/PROJECT_PLAN.md` is "Testing done (slice A fix round), one Minor defect open". Docker Desktop is running. If either is false, stop and report BLOCKED.
> 4. Your task: fix F-002/BUG-3. In `packages/shared/auth/session.ts` the function `renewOnce(afterRateLimit = false)` is handed to `options.lock(...)`, and the web lock `navigator.locks.request(name, work)` calls `work(lock)` with the Lock object as first argument, so `afterRateLimit` is truthy on the web and the wait and second renewal after a 429 never happen. Make the lock call `renewOnce()` without an argument (and keep the mobile path as is). Then remove the two proof markers: `it.fails` in `packages/shared/auth/session.weblock429.test.ts` (make it a normal `it`) and `test.fail(...)` in the first test of the last block of `web/e2e/fixround-tester.spec.ts`. Do not weaken any other test.
> 5. Focus on: only BUG-3. Run `pnpm test`, `pnpm lint`, `pnpm format:check`, `pnpm typecheck`, and the browser test `fixround-tester` (README steps on a NEW database name; `hsp_f002_web` and `hsp_f002_dev` exist; never use `hsp`). Add a line to `03-dev-notes.md` and the registry if needed. Commit `F-002: dev — BUG-3 ...`, push, wait for CI green. Reuse: the `browserLikeLock` helper in the new unit test. Watch out: the observation O-4 (mobile retry uses the same token) is only to be noted, not fixed, unless you see a simple correct way.
> 6. Finish with `plan-check`, `handoff` and your own ▶ START NEXT AGENT block (next: `security-tester`, review section 5.3 only: SEC-12 to SEC-20, round 2 of `05-security-report.md`).
