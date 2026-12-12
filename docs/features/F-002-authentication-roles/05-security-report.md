# F-002 Authentication & roles, slice A "log in safely": Security report
**Author:** security-tester · **Date:** 2026-12-11 · **Build/commit:** `53a8978` plus two new test files (no product code changed) · **Round:** 1

> **Slice B "people" (2026-12-12): PASS WITH RISKS.** No Critical or High. Society isolation, sessions, injection, mass assignment and S24-1 hold. New SEC-26 (Medium: a Committee member can guess a neighbour's full number through the search; recommended fix with BUG-4 before the sign-off) and SEC-27 to SEC-31 (Low: flat label not audited, full numbers in the log on a race, invite oracle and rate, time-based ids with the server address, no body-size limit). BUG-5 is Low from the security side. See the section "Slice B" at the end.
>
> **Round 3 (2026-12-12, re-check of SEC-22 and SEC-23): PASS WITH RISKS.** No Critical or High. SEC-22 and SEC-23 closed; the four deviations of the developer confirmed (the function list needs more standard functions before slice B). New SEC-24 (Medium, 17 variants plus query files outside the classes still pass the build rules; one short fix recommended, then no more hunting rounds) and SEC-25 (Low, the cap is per session). See the section "Round 3" at the end.
>
> **Round 2 (2026-12-12, re-check of SEC-12 to SEC-20 after the fix round): PASS WITH RISKS.** No Critical or High. SEC-13, 15 to 20 closed; SEC-12 and SEC-14 closed for this round with planned rests (E-10 in F-025, proxy in B-004); new SEC-22 (Medium, fix before slice B) and SEC-23 (Low). See the section "Round 2" at the end. Sections 1 to 8 below are round 1.

## Verdict: PASS WITH RISKS
- No Critical and no High finding. **4 Medium, 6 Low** (SEC-12 to SEC-21; the numbers continue after F-001).
- Nothing can be used against real people today: the system runs only on this PC and has no real residents.
- **Fix before slice B starts:** SEC-12, SEC-13, SEC-15. SEC-16 to SEC-20 are small and fit in the same round, together with BUG-1.
- **Fix before the first deployment:** SEC-14.

The core holds: I could not forge a token, use another person's session, get around the code limits with invented headers, read the renewal token from a page, send a person to another site after login, or start the server in an unsafe strict mode.

**How to read the results.** **Ran** = I ran it myself against a running system. **Test** = an automated test, which I ran. **Read** = only read in the code.

Set-up: backend jar of this commit, production build of the web app, Chrome, own database (dropped afterwards), about 1,500 invented people in two societies. Slice B is out of scope. DC-1 to DC-6 and AC-8.9 are not passed.

## 1. Checklist
| # | Area | Result | Notes |
|---|---|---|---|
| 1 | Access control / IDOR | Pass, with risk SEC-15 | Ran: ids of another person or society in query, body or headers change nothing. 30 path and method tricks give 401 or 400. People lists are slice B |
| 2 | Authentication | Pass, with risks SEC-12, 13, 16, 20 | Section 3 |
| 3 | Injection | Pass | Read: every direct SQL statement uses parameters. Ran: SQL text in tokens gives 401. A bad `X-Request-Id` is replaced (Test) |
| 4 | Input validation / mass assignment | Pass | Ran: `roles`, `status`, `societyId`, `mobile`, `personId` in the welcome step are ignored; the database row is unchanged |
| 5 | Sensitive data / secrets | Pass | Section 4 |
| 6 | Payments | N/A | F-005, F-013 |
| 7 | File uploads | N/A | F-007 |
| 8 | Rate limiting | **Pass with risks** SEC-12, 13, 14 | The limits on asking for codes hold, also with 60 requests at once. Entering codes has no limit per address |
| 9 | Headers, CORS, token storage | Pass, with risk SEC-19 | Section 3. Mobile storage: Read and Test only, no phone |
| 10 | Dependencies | Pass, with risk SEC-21 | Backend 122 packages: 0 known. npm 1,159 packages: 0 Critical, 0 High, 9 Moderate |
| 11 | Audit trail | Pass, with risks SEC-13, 16, 17 | Login, failed login, logout, set-up, activation and late reuse are recorded, without codes, tokens or full numbers |

## 2. Findings
| ID | Severity | Title | Proof | Recommended fix | When |
|---|---|---|---|---|---|
| SEC-12 | **Medium** | A stranger who knows a number can keep that person from logging in, for as long as they like | Ran: 5 wrong codes sent by anybody make the victim's correct code useless (`OTP_NOT_VALID`), 5 rounds out of 5. `/auth/login` has no limit: 2,000 calls from one address, about 180 per second, none refused. The answer changes from `OTP_NOT_VALID` to `OTP_INCORRECT` when the victim asks for a code, so a script knows when to act. Not covered by the accepted risk E-10, which assumes the limits slow the attacker down. Existing sessions keep working. Test: `knownGap_aStrangerUsesUpTheTriesOfEveryCodeOfAVictim` | Let `/auth/otp` return a random request id and require it in `/auth/login`. Without the right id: `OTP_NOT_VALID`, and no try is used up. This changes the API contract, so the architect confirms it. Both apps share `useLoginFlow`, so the client change is in one place | Before slice B |
| SEC-13 | **Medium** | Guessing over many numbers is not limited and not traceable | Ran: one address made 150 counted guesses on 30 known numbers in 1.6 s. Per number the risk is tiny (0.005 % a day), and the design accepts that. Over many numbers it adds up. Calculated: 300 known numbers and 5 addresses give 1.5 % a day, **36 % in 30 days**, to enter at least one account. The `LOGIN_FAILED` record has only the masked number, no address, so nobody could see it or trace it. Test: `knownGap_wrongCodesAreNotLimitedPerAddress` | Limit wrong codes per address, for example 20 an hour and 60 a day (a new number in BR-6, needs a decision). Store the address hash in `LOGIN_FAILED`. Write a warning to the log when failed logins pass a limit for the whole system | Before slice B |
| SEC-14 | **Medium** (at deployment) | Behind a proxy all users share one limit of 30 codes an hour, and the obvious fix can open the limit completely | Ran with a small test proxy; table in section 3.3. As shipped, 35 different users: 30 pass, 5 refused. The design mentions a trusted proxy, but no document names the setting, and B-004 covers only HSTS | Now: set `server.forward-headers-strategy: none` in `application.yml`, so a cloud platform does not switch it on silently, and let `StartupSettingsGuard` refuse `framework`. At deployment: `native`, the API port reachable only through the proxy, and a proxy that appends the real address. Add this to B-004 | Setting: with the fix round. Rest: first deployment |
| SEC-15 | **Medium** | The build rules for society isolation miss ordinary ways of writing the same mistake | Ran in a temporary copy: 18 new bad examples, **18 not caught**; the 2 control examples were caught. List in section 3.4. Production code uses only two of these forms, both correctly: `runAs` in the set-up and `set` in `SocietyContextFilter` (Read) | Extend `GuardRails` and add each case to the bad examples. Most important: `JdbcOperations` and the other `org.springframework.jdbc` types; method references; a fixed list of platform-level entities (`Society`, `Person`); `Person` used outside `com.hsp.people`; `SocietyContext.set` and `runAs` outside a list; `permitAll()` and `isAuthenticated()` in `@PreAuthorize` | **Before slice B**: it brings the first lists of people |
| SEC-16 | Low | A copied renewal token used within 30 seconds gives lasting access, and nothing is recorded | Ran in real time: owner renews, "thief" uses the same token 8 s later, both chains still work after the window; 0 audit rows. 50 more uses inside the window gave 50 valid tokens. Test: still alive after 60 days. ADR-006 accepts that this is not detected; it does not say that the access can last up to 90 days. Getting the token needs the device or its storage. "Log out of all devices" ends it (Ran) | Record a reuse inside the window (for example `SESSION_RENEWED_AGAIN`) and allow at most 3 per token. Add the 90 days to ADR-006 | Fix round |
| SEC-17 | Low | The append-only audit log can be emptied | Ran: `UPDATE` and `DELETE` are refused, `TRUNCATE audit_log` is accepted. V4 says "by any statement". Needs database access with the app's own user. Test: `knownGap_theAuditLogCanBeTruncated` | New migration with a `BEFORE TRUNCATE` trigger. The separate database user of the RLS item then closes the rest | Fix round |
| SEC-18 | Low | The start-up check does not notice limits that are switched off | Ran with the prod profile, 1,000,000 tries per code, a code valid for 365 days and a reuse window of 90 days: the check reported nothing. The start failed only because no SMS sender exists. Read: `hsp.security.public-paths` is not checked either | Add upper limits for strict mode (for example 10 tries, 15 minutes, 2 minutes) and refuse public paths other than health | Fix round |
| SEC-19 | Low | Web: two gaps that do no harm today | (a) Ran: every address that starts with `/api`, `/favicon.ico` or `/_next/static` has no content security policy, for example `/apix`. These are only 404 pages now; a later page such as `/api-keys` would have none. (b) `safeReturnPath` accepts `/..//evil.example`. Ran in Chrome: it stays on our site, but only because Next.js repairs the address | (a) Exclude `api/`, not `api`, and only exact file names. (b) Build the address with `new URL(next, origin)` and refuse another origin or a path that starts with `//`; add the cases to `returnPath.test.ts` | Fix round |
| SEC-20 | Low | An access token without an expiry is accepted | Ran: a token that I signed with the local key, without `exp`, gives 200 while the session lives. Not usable without the secret key | Require `exp` in `JwtConfig` | Fix round |
| SEC-21 | Low | Open Moderate npm advisories and one moving image tag | `pnpm audit` and osv-scanner: 9 Moderate in `glob` and `minimatch` (5 in F-001). The paths shown run through jest and the Expo command line. `postgres:16-alpine` is not a fixed version (rest of SEC-9) | Take the updates from Dependabot; pin `postgres:16.x-alpine` | Can wait |

## 3. What I tried
### 3.1 Tokens, sessions, cookie
| Attack | Result | How |
|---|---|---|
| Token with `alg none`, HS512, a wrong key, a changed person, a wrong or missing issuer, an unknown or missing session, expired by 1 s | 401 each | Ran |
| Correctly signed token for another person with my session | 401 | Ran |
| Logout, logout of all devices, deactivated person, soft-deleted society, role change | Work with the next request, old renewal tokens refused | Ran |
| Renewal with the cookie and no `Origin`, `null`, other site, other port, look-alike name, trailing slash | 403, session not touched | Ran |
| Web token in the body, mobile token as cookie | 401 | Ran |
| Login sent as `text/plain` or from another site | 415 / 403 | Ran |
| Logout with only the cookie | 401 | Ran |
| CORS with credentials | Only on `/api/v1/auth/**` for the allowed site; other sites 403 | Ran |
| Token used again after the window | 401, session ended, 1 audit row | Ran, real time |

**`Secure` flag: seen.** With the `dev` profile (settings as in production, without the local exception) the real answers of login, renewal and logout carry `Secure; HttpOnly; SameSite=Strict`, with no `Domain`. `ProductionCookieIT` proves the same for the prod profile. Not tested: a browser over real https.

### 3.2 Does the answer time reveal known numbers? No
| `/auth/otp`, median in ms | Known | Unknown | Deactivated | Invite expired |
|---|---|---|---|---|
| 300 each, back to back | 11.85 | 11.36 | 11.34 | 11.41 |
| 140 each, other numbers, back to back | 8.69 | 8.46 | 8.37 | 8.50 |
| 60 each, 1 s pause before each call | 12.72 | 12.97 | 13.54 | 13.15 |

- Mixed random order, mail sending switched on. Status and error code were the same for all four groups.
- Under load known numbers are 0.2 to 0.5 ms slower; with pauses the difference is reversed. Picking a known number from one measurement is right in 45 to 57 % of cases against an unknown one (50 % = pure guessing).
- An attacker gets at most 10 measurements per number and day, so this cannot be averaged out.
- `/auth/login` with wrong codes: medians within 0.2 ms, no pattern.
- Not measured: over a real network, and with a slow SMS provider. Sending runs on another thread.

### 3.3 Limits and `X-Forwarded-For`
Limits as shipped (Ran): one address gets 30 codes, then 429. 20 requests at once for one number: 1 passes. 60 at once from one address: 30 pass. 30 wrong codes at once: exactly 5 are counted. `X-Forwarded-For`, `Forwarded` and `X-Real-IP` make no difference.

35 requests each, behind a test proxy that appends the real address:

| `server.forward-headers-strategy` | 35 real users | One attacker with invented headers | Directly to the API port with invented headers |
|---|---|---|---|
| not set (as shipped) | ❌ 5 refused | ✅ limited | ✅ limited |
| `native` | ✅ all pass | ✅ limited | ❌ all pass |
| `framework` | ✅ all pass | ❌ **all pass** | ❌ all pass |
| not set, on Kubernetes or Heroku (detected from their variables) | same as `native` | ✅ limited | ❌ all pass |

The direct column was run from this PC. `native` trusts private addresses by default, so this means: from inside the same network.

**Locking a person out by asking for codes (E-10).** 10 requests block new logins for up to 24 hours, and one address can do that to 72 people a day (720 codes). Fine while codes go only to the local mailbox. With real SMS I do not find it acceptable unchanged: the person also gets 10 messages a day. The design already says "review with the SMS work"; this must become a plan item.

### 3.4 Build rules (SEC-1, SEC-11)
The rules work for what they list. These were not caught:
- **Direct SQL:** `JdbcOperations`, `NamedParameterJdbcOperations`, `SimpleJdbcInsert`, `JdbcDaoSupport`, Hibernate `createStoredProcedureCall`, a method reference such as `em::createNativeQuery`, `@Formula` with SQL.
- **Another society:** `SocietyContext.runAs(other)` and `set(other)`, the platform id written by hand, `SocietyContext::runAsPlatform`.
- **People of all societies:** a JPQL query on `Person` through the entity manager, or an own repository for `Person`.
- **Entities:** a society table that extends `AuditedEntity`, so it has no society filter; `@SQLRestriction` with a wrong text.
- **Permissions:** `@PreAuthorize("permitAll()")`, `isAuthenticated()`, a `RouterFunction`. A login is still needed in all three cases, because everything else is closed by default.

Some of these have good uses (`runAs` for jobs). They belong on a short list, as direct SQL does today.

### 3.5 Web
| Check | Result |
|---|---|
| Policy on `/login`, `/`, `/welcome`, `/profile`, `/people`, `/status` and unknown pages | Present, new nonce per request, all 16 script tags carry it, a nonce sent by the client is ignored. Exceptions: SEC-19 |
| Injected script, call to another host, our page inside another site | Blocked in Chrome |
| Another site calls the renewal with the cookie | Blocked in Chrome. The server refuses it too (3.1) |
| 19 forms of `?next=` | None left the site |
| Storage after login | Only `hsp.hadSession = 1`. It tells a later user of the same browser that somebody was logged in and did not log out; no name, no number. Accepted |
| Existing 21 browser tests | All pass (own run) |

### 3.6 Safe start (SEC-2, AC-8.2, AC-8.3)
Ran, nine attempts with a strict or mixed profile (mail catcher, cookie without `Secure`, `local` or `dev` together with `prod`, no sender, others): the server never started. Two remarks:
- Without a sender the message is a technical one ("required a bean of type LoginCodeSender"), not the clear text of `LoginCodeSenderGuard`, because Spring stops earlier.
- For the same reason the operator's `setup` command does not run in strict mode until the SMS sender exists.

## 4. Secrets, logs, supply chain (B-003)
| Check | Result |
|---|---|
| gitleaks 8.30.1, checksum verified, all branches and full history | 70 commits (merge commits are not counted), no leaks |
| gitleaks on the tracked files | No leaks. In the whole folder it reports 13 hits, all in the ignored build folder `web/.next` (keys that Next.js generates) |
| Saved browser logins `web/.e2e-state/` | Ignored, never committed in any branch |
| `.env` and key files in the history | Only `.env.example` |
| Backend log of my runs | No code, token or mobile number |
| Audit rows (2,236) | No full number |
| CI actions | All 5 pinned hashes are the official commits of the named version |
| Containers | All ports on `127.0.0.1` |

## 5. For later work
- **SMS sender:** set time limits for the provider call. The mail sender has none, so a hanging server would block the few sending threads. A full queue drops codes without a log line. Each request costs money: limit the total per day.
- **Slice B tests:** deactivation must end the sessions through `AccessEnded`. If only the status changes, old sessions work again after reactivation (the tester saw this with a direct database change).
- **First mobile build:** Read: without `EXPO_PUBLIC_API_BASE_URL` the app uses `http://`. A release build should refuse that. Also check on the iPhone whether a login survives deleting and reinstalling the app (DC-4).
- **Test data:** `explore.spec.ts` needs eight "QA" people who exist only in the old test database. On a fresh database the suite stops at its first test. Add them to the seed files.

## 6. Security tests added
- `backend/src/test/java/com/hsp/auth/LoginSecurityIT.java` (7): 2 prove protection (invented address headers, unsigned tokens and other algorithms); 5 named `knownGap_…` record SEC-12, 13, 16, 17, 20. They fail when the finding is fixed and must then be turned round.
- `backend/src/test/java/com/hsp/auth/ProductionCookieIT.java` (1): cookie flags and allowed origin with the prod profile.
- Full `mvnw.cmd -B verify`: **83 unit + 200 integration tests, 0 failed**. Shared, web and mobile unit tests were not re-run locally; nothing changed there, and CI runs them.
- **CI:** run `48829388534` on `6d83293` (this report and the new tests): green, backend and frontend. The commit after it changes documents only.

## 7. Not tested
Real https, a real proxy or cloud platform, a real phone, Safari, load attacks, OWASP ZAP. Slice B functions do not exist yet.

## 8. Self-verification
| Instruction | Status | Evidence |
|---|---|---|
| US-1, US-2, AC-2.6, BR-5 to BR-9, BR-14 | ✅ | 3.1, 3.3 |
| AC-2.8 | ✅ web, ⚠️ mobile (tests and reading only) | 3.1, 3.5 |
| AC-8.1 to 8.4 | ✅ with SEC-18, SEC-19 | 3.5, 3.6, 4 |
| SEC-1, SEC-11 (F-001) | ⚠️ rules exist, too narrow | SEC-15 |
| SEC-2, 4, 5, 6, 7, 8 (F-001) | ✅ closed | 3.5, 3.6, 4; CI runs the scans |
| SEC-9 (F-001) | ✅ except one image tag | SEC-21 |
| Timing, proxy, brute force, `Secure`, reuse window | ✅ | 3.1 to 3.3 |
| DC-1 to DC-6, AC-8.9 | ⛔ not passed | No phone, no clean machine |

## Round 2: re-check of SEC-12 to SEC-20 after the fix round (2026-12-12)
**Author:** security-tester · **Build:** `bd0ce16` (code of `4b216fd`, BUG-3 fix included), plus my test files · **Scope:** review section 5.3 only (SEC-12 to SEC-20) and the new attack surface of the fix round. Slice B is not judged. **DC-1 to DC-6 and AC-8.9 are not passed.**

### R2.0 Verdict of round 2: PASS WITH RISKS
- **No Critical, no High.** Of the nine findings, **SEC-13, 15, 16, 17 (as asked), 18, 19, 20 are closed**; **SEC-12 and SEC-14 are closed for what the fix round promised, and each keeps a planned rest** (E-10 in F-025, the proxy set-up in B-004).
- **Two new findings:** **SEC-22 (Medium)**: the build rules still let through 19 other ordinary ways to write direct SQL, a query over the people of all societies, or an endpoint without a permission rule. It is the same kind of gap as SEC-15, which the Manager made an entry condition for slice B, so **I recommend fixing SEC-22 before slice B**. **SEC-23 (Low)**: any logged-in person can write about one audit row per request through the new reuse record, without a limit.
- Database `hsp` untouched (still V1, checked at the end). My database `hsp_f002_sec2` was dropped.

**How to read the results.** **Ran** = I ran the attack myself against the running jar of this commit (local profile, own database, 40 invented residents, Chrome for the web). **Test** = an automated test that I ran. **Read** = only read in the code. Source addresses: the server sees `127.0.0.x` and `::1` as different addresses, so I used `127.0.0.5` to `127.0.0.60` as "different connections".

### R2.1 Status of SEC-12 to SEC-20
| ID | Round 1 | Round 2 | How | What I did and saw |
|---|---|---|---|---|
| SEC-12 | Medium | **Partly closed: the attack of round 1 is closed; E-10 stays open (F-025)** | Ran, Test | Victim asked for a code. A stranger then sent 5 rounds of wrong codes **without** the victim's id (random ids, no id): every call `OTP_NOT_VALID` or `VALIDATION_FAILED`, the victim's code row kept `attempts = 0`, no `login_failure` row, no audit row. The stranger then asked for an own code **for the victim's number** and used up all 5 tries of it: the victim's own code still logged in (200). Also 200 random ids (half with the **right** code): 200 × `OTP_NOT_VALID`. Swapping: the stranger's id with the victim's number, and the victim's id with another number: `OTP_NOT_VALID`, no try used. Malformed ids (number, array, braces, 32 hex characters, cut short): `BAD_REQUEST`; empty or missing: `VALIDATION_FAILED`; all answered before the number is looked at. The answer no longer changes when the victim asks for a code, so a script cannot tell when to strike. Ids of known and unknown numbers have the same shape (UUID version 4, same answer length and fields). **Where the id appears:** in no line of the backend log of my runs, in no audit row (searched for every code id), in no address; in Chrome not in `localStorage`, `sessionStorage`, cookies or any visited address, before or after login (only `hsp.hadSession = 1`, as in round 1); in the code it lives in a `useRef` only and both DTOs hide it in `toString()` (Read). **Still open, not to be read as closed:** a stranger who knows a number can still use up the 60-second wait, the 5 codes an hour and the 10 codes a day, and so block **new** logins of that number for up to 24 hours, and with real SMS send the person 10 messages a day. Each such request now also sends the person a second, useless code (seen in Mailpit). This is E-10 and belongs to **F-025**, before the first real user. Existing sessions keep working |
| SEC-13 | Medium | **Closed** | Ran, Test | From one address: 20 wrong codes counted (`OTP_INCORRECT` 4…0 on four codes), the 21st wrong code **and the right code of another person** both `429 TOO_MANY_WRONG_CODES`, `Retry-After: 3600` equal to `retryAfterSeconds`; the code request is refused too, with **byte-identical bodies for a known and an unknown number** (request id removed). **Parallel:** 65 wrong codes plus the right code at once from a fresh address: exactly 20 counted (`login_failure` +20), 45 refused, the right code refused. 19 wrong codes first, then 21 wrong plus the right code at once: exactly 1 more counted, total 20, the right code refused. **Invented headers** (`X-Forwarded-For`, `Forwarded`, `X-Real-IP`, `X-Client-IP`, `CF-Connecting-IP`, `True-Client-IP`, `X-Original-Forwarded-For`, a list in `X-Forwarded-For`): no effect, still 429. From another address the same right code logs in at once. `LOGIN_FAILED` has `{"mobile": "+91 ******0802", "addressHash": "<64 hex>"}`; no audit row contains an address or a full number; the hash is the one in `login_failure`. **Warning:** after 100 wrong codes from 7 addresses exactly one line `Many wrong login codes: 100 in 24 hours from 7 addresses`, no number, hash or address in it, not repeated by the next 16 wrong codes. Rest: somebody with many addresses (an IPv6 network counts per /64) is noticed, not stopped, as design 14.3 accepts |
| SEC-14 | Medium at deployment | **Closed for the setting; the proxy part stays in B-004, with one addition** | Ran | `application.yml` has `forward-headers-strategy: none`; the running server ignores all invented headers (SEC-13 row). The jar refuses to start with `framework` written as `SERVER_FORWARDHEADERSSTRATEGY`, `SERVER_FORWARD_HEADERS_STRATEGY=FRAMEWORK`, `SPRING_APPLICATION_JSON`, and even with the `local` profile; it refuses `remote-ip-header` or `protocol-header` alone, also with `none` and with `local`. **Addition for B-004:** strict mode accepts `native` together with `server.tomcat.remoteip.internal-proxies=.*` (or `trusted-proxies=.*`): the guard passed, the start stopped only at the missing SMS sender. With `native` the default trusted proxies are all private and loopback addresses: I started a second jar on `127.0.0.1:18082` with `native` and sent 30 wrong codes from **one** source address, each with another invented `X-Forwarded-For`: **30 counted, none refused** (with a fixed header: 20, then 429). So at deployment the API port must be reachable only through the proxy, and the guard should refuse `internal-proxies` or `trusted-proxies` that match everything. **Could not try on this PC:** a request from a source address that is not private or loopback; I did not open a port to the network for it |
| SEC-15 | Medium | **Closed for the 18 + 1 cases; see the new SEC-22** | Test, Ran | All 19 bad examples of the repository fail the build (`GuardRailBadExamplesTest`, in my full run). Then I wrote **22 new bad examples (plus 1 control) in a temporary copy of the backend outside the repository** and ran every rule of `GuardRails` on each one alone: the control and a composed `@NativeQuery` were caught, **21 were not**. Of these, reflection is a declared limit of ADR-007, and `delete Person p …` is caught by the older rule `ArchitectureRulesTest.noBulkDeleteQueries` (seen when my examples ran in the repository). The other 19 are SEC-22 |
| SEC-16 | Low | **Closed; one new Low, SEC-23** | Ran, Test | One renewal token used 13 times in a row (mobile body): uses 1 to 10 → 200, uses 11 to 13 → `429`, `Retry-After: 1`, **no `Set-Cookie`**; the newest token still renews and `/me` gives 200; the session lives. Audit: `SESSION_RENEWED_AGAIN` for uses 2 to 10 and **one** row with `refused: true` (none for uses 12 and 13). 30 parallel uses of a fresh token: exactly 10 × 200 and 20 × 429. **Locking an honest user out:** a thief who uses a copy 10 times makes the owner's next renewal 429 for that token, but the thief already has a session, so nothing is gained; after the 30 seconds the next use ends the session (AC-2.6), as before. **New way to fill the audit log:** yes, SEC-23 |
| SEC-17 | Low | **Closed (with the app's own user)** | Ran | As the app's database user: `TRUNCATE audit_log`, `TRUNCATE … CASCADE`, `TRUNCATE ONLY … RESTART IDENTITY`, `UPDATE`, `DELETE` → all `audit_log is append-only`; row count unchanged. **Rest, as said in round 1 (F-024):** the app's user `hsp` is a superuser and owns the table, so `SET session_replication_role = replica` or `ALTER TABLE … DISABLE TRIGGER` still empties it (tried inside a transaction and rolled back). The separate database role of F-024 closes this |
| SEC-18 | Low | **Closed** | Ran | Built jar, `prod` profile, otherwise valid settings, port 18081. Refused with a clear line each: tries 1,000,000 (as `HSP_AUTH_CODE_MAX_TRIES`, `HSP_AUTH_CODEMAXTRIES` and command line), code valid 365 days, reuse window 90 days, 1,000 reuses, 100,000 wrong codes an hour (`SPRING_APPLICATION_JSON`), a blank day limit, a hex value. Extra public paths refused in every form I tried: `HSP_SECURITY_PUBLICPATHS=…,/api/v1/**`, `HSP_SECURITY_PUBLICPATHS_0_`, an extra YAML file, `SPRING_APPLICATION_JSON` with `/**`; index 1 without index 0 does not start either (Spring refuses it). The valid baseline passed the settings check and stopped with the clear text "There is no login code sender that reaches real phones" (AC-8.3). Note: the upper limits apply only to strict mode; the `dev` profile (mail catcher, never real phones) is not limited, as designed |
| SEC-19 | Low | **Closed** | Ran | Production build, `next start`: `/apix`, `/api-keys`, `/api`, `/API/x`, `/api%2Fx`, `/favicon.icox`, `/_next/staticx`, `/_next/imagex` and 15 more have the policy. Without it only `/api/…`, `/_next/static/…`, `/_next/image`, `/favicon.ico` (as designed) and 308 redirects (`/api/`, `/apix/`, `//api/x`) that have no page. **`?next=`:** 54 new forms × 4 endings (216) through `safeReturnPath`: 148 accepted, **none leaves the site** after resolving like a browser. In Chrome, logged in, 21 forms including `/%252e%252e//`, `/%2fevil.example`, `/%5C%5C…`, `/..%2F%2F…`, `/;//`, `/..;//`, full-width dots, `/..//`, `/.//`, `/a/..//`, `/%2e%2e//`: every one stayed on `localhost:3000`. Mobile reuses the same function (Read) |
| SEC-20 | Low | **Closed** | Ran, Test | Tokens signed with the local key: no `exp`, `exp: null`, `exp` as text, as a list, `0`, `nbf` or `iat` in the future → 401; with `exp` → 200. Observation: a token with `exp` in the year 9999 is accepted while its session lives; only possible with the secret key, and the session checks still apply. Optional hardening: refuse `exp - iat` longer than `access-ttl` |

### R2.2 New findings
| ID | Severity | Title | Proof | Recommended fix | When |
|---|---|---|---|---|---|
| **SEC-22** | **Medium** | The build rules still miss 19 ordinary ways to write direct SQL, a query over the people of all societies, or an endpoint without a permission rule | Test: `GuardRailKnownGapsTest` (19 cases, named `knownGap_`) on `com.hsp.knowngaps.Round2Examples` and `com.hsp.people.knowngaps.Round2PeopleExamples`. Every rule of `GuardRails` passes each example. **Direct SQL** (the ADR forbids it; RLS of F-024 does not cover `Person` and `Society`): two Hibernate `@NamedNativeQuery` (wrapped by the compiler in `@NamedNativeQueries`, which is not listed); `@JoinFormula` inside `@JoinColumnOrFormula`; `@SQLDeleteAll`; `@View`; `@Filter`/`@FilterDef` with an SQL condition; `@SQLOrder`; Spring Data `@Procedure`; `@NamedStoredProcedureQuery`; a composed annotation that carries `@Query(nativeQuery = true)` (Spring Data reads it with `findMergedAnnotation`, Read); `function('set_config', …)` inside JPQL (after F-024 this sets the society of RLS). **People of all societies** (inside `com.hsp.people`, where slice B will list people, the type rule does not help, so the `@Query` text rule is the guard): `@NamedQuery("select p from Person p")` on an entity; `from Member m,Person p` (no space after the comma); `insert into Society …`; a `QueryRewriter` that returns a Person query; a query over `AuditedEntity` (implicit polymorphism; not run, Hibernate 7 may refuse it); a second `Person` repository whose type arguments are swapped (`Base<UUID, Person>`). **Endpoints without a permission rule** (each still needs a login, like `isAuthenticated()` in SEC-15): an `HttpServlet`, an old-style `Controller` and an `HttpRequestHandler` with a bean name that starts with `/` | Extend `GuardRails`: (a) check annotations also when nested or in containers or composed (`@NamedNativeQueries`, `@JoinColumnOrFormula(s)`, any annotation meta-annotated with a listed one, `@Query` found as merged annotation), and forbid `@SQLDeleteAll`, `@SQLOrder`, `@View`, `@Filter`, `@FilterDef`, `@Procedure`, `@NamedStoredProcedureQuery`, `@NamedStoredProcedureQueries`; (b) read the text of `@NamedQuery`/`@NamedQueries` too, and widen the Person/Society pattern to `insert into` and a comma without a space; forbid `function(` and `sql(` in query texts; forbid `queryRewriter` outside a list; (c) repositories: find the domain type through Spring Data's own resolution (or forbid repository interfaces with more than one level of generics); (d) forbid `HttpServlet`, `org.springframework.web.servlet.mvc.Controller`, `HttpRequestHandler` and `@WebServlet` in production code. Move each case to `com.hsp.badexamples` with a failing test; G11 and G12 may instead be named as limits in ADR-007 if the architect agrees | **Before slice B** (same reason as SEC-15: slice B is the first code that lists people) |
| **SEC-23** | **Low** | One session can write an audit row for nearly every request | Ran: a resident used their own token 10 times, took one of the new tokens, repeated: **300 requests → 270 `SESSION_RENEWED_AGAIN` rows in 11.5 s** (about 24 rows a second from one sequential client, about 230 bytes each), session still alive. Parallel calls are faster. `audit_log` is append-only and never cleaned, and these rows bury real events. Needs a valid session of one's own; every row carries the person's id, so it is traceable. Test: `SecurityRound2IT.knownGap_oneSessionWritesAnAuditRowForNearlyEveryRenewal` (100 renewals → 90 rows) | Record at most one `SESSION_RENEWED_AGAIN` per token (the first reuse) plus the refusal, or cap the rows per session and hour; or limit renewals per session (for example 30 a minute → 429). Then turn the test round | With slice B or B-004; not blocking |

### R2.3 New attack surface of the fix round
| Item | Result | How |
|---|---|---|
| New error codes | `TOO_MANY_WRONG_CODES` has the same body for known and unknown numbers and for a right or a wrong code; no "tries left", no number. `OTP_NOT_VALID` for an unknown id is answered before the address lock and writes nothing, so it cannot be used to fill tables. No 500 in the 895 requests of my runs on the main server | Ran |
| `/auth/login` without the right id | No limit per address (as in round 1, but now it writes nothing and uses no try). Only load; a limit belongs to the proxy (B-004) | Ran, Read |
| Table `login_failure` | Only the keyed hash and a time. At most 20 an hour and 60 a day per address, exact also in parallel. Many addresses can add more, but only by sending wrong codes for codes they asked for (30 codes an hour per address). The clean-up job deletes rows older than 48 hours (`AuthCleanupJob`, Read; `WrongCodeLimitIT` cleanup test, Test). Every wrong code also writes one `LOGIN_FAILED` audit row that is never deleted, as in round 1 | Ran, Read, Test |
| Migrations V5 to V7 | V5 table and indexes as designed; V6 adds `uses` (`smallint`, enough for the limit of at most 20); V7 the statement trigger. Applied on a new database without error; `hsp` untouched | Ran, Read |
| BUG-3 retry after 429 | Cannot loop: `renewOnce(true)` does not retry again; the wait is 1 to 5 s from the server's value; the timer is set only after a success; a 401 triggers at most one renewal per request (shared while running). The server writes the refused audit row only once per token, so client retries do not fill the log. `session.weblock429.test.ts` passes | Read, Test |
| O-4 (mobile retries with the same stored token) | **No security weakness:** it fails closed. Effect: after a phone lost 10 answers, it shows "Try again"; a press after the 30 seconds ends the session as `REUSED` and writes `SESSION_REUSED`, a false theft signal, and the person must log in again. Recommendation: read the stored token again before the retry (design decision), and keep in mind that `SESSION_REUSED` rows can be honest phones | Read |
| Test state files | `web/.e2e-state/` (2 files), `web/test-results/`, `web/playwright-report/` are ignored; none of them, and no `.env` or storage-state file, is in any commit of any branch | Ran (`git log --all`) |
| Secrets in the new commits | No key, token or password in the 111 changed files since `aeb38ed` (pattern search; the only hit is the Testcontainers password variable) | Ran |
| Logs | 0 mobile numbers, 0 addresses, 0 code ids in the backend log of all my runs | Ran |

### R2.4 Security tests added in round 2 (no developer test changed)
- `backend/src/test/java/com/hsp/GuardRailKnownGapsTest.java` + `backend/src/test/java/com/hsp/knowngaps/Round2Examples.java` + `backend/src/test/java/com/hsp/people/knowngaps/Round2PeopleExamples.java`: 19 `knownGap_` cases of SEC-22. None of the examples is ever created (no `@Entity`, no `@Component`, `@NoRepositoryBean`). When a rule catches a case, the test fails for it: move the example to `com.hsp.badexamples` with a test that expects the failure.
- `backend/src/test/java/com/hsp/auth/SecurityRound2IT.java`: `knownGap_oneSessionWritesAnAuditRowForNearlyEveryRenewal` (SEC-23) and `inventedRequestIdsUseNoTryAndRecordNothing` (SEC-12, protection).
- Attack scripts (Node) and the temporary backend copy stayed in a scratch folder outside the repository and were deleted.

### R2.5 Runs
| Run | Result |
|---|---|
| Backend `./mvnw.cmd -B verify` with my tests | BUILD SUCCESS: 155 unit tests (136 + my 19 known-gap cases) and 221 integration tests (219 + my 2), 0 failures, 0 skipped. A first run failed because of two mistakes in my own examples (G14 outside the people package; `delete Person` is caught by `ArchitectureRulesTest`); both corrected, see SEC-22 |
| CI on my commit `cc2423c` | Run `48922448991`: success, backend and frontend |
| Web production build | ok |

### R2.6 Not tested
A request from a non-private source address behind a real proxy; real https; a real phone (DC-1 to DC-6); real SMS (F-025); load attacks; OWASP ZAP. Slice B does not exist yet.

### R2.7 Self-verification
| Instruction | Status | Evidence |
|---|---|---|
| SEC-12 to SEC-20 re-checked, each Ran / Test / Read and Closed / Partly / Open | ✅ | R2.1 |
| SEC-12: guess, reuse, swap ids; ids not in logs, addresses, audit rows, browser storage; stranger's requests and wrong codes do not affect the person's code; rest named | ✅ | R2.1 SEC-12 |
| SEC-13: parallel at the limit, right code over the limit, invented headers, known vs unknown, warning, address hash | ✅ | R2.1 SEC-13 |
| SEC-15: new bad examples outside the repository, the ones that pass reported | ✅ 21 of 22 pass the build rules, 19 are real gaps | SEC-22 |
| SEC-16: window record, cap, use 11 without ending the session; new ways to fill the log or lock out | ✅ | R2.1 SEC-16, SEC-23 |
| SEC-17 / SEC-20 with the app's own user; token without `exp` | ✅ | R2.1 |
| SEC-18 / SEC-14: strict start with high limits, public paths, `framework`, `remoteip` | ✅, non-private source not tried | R2.1 |
| SEC-19: CSP paths, `?next=` with `/..//` and `/.//` | ✅ | R2.1 |
| New surface: error codes, `login_failure`, V5 to V7, BUG-3 retry, O-4 | ✅ | R2.3 |
| `web/.e2e-state` and test state never committed | ✅ | R2.3 |
| DC-1 to DC-6, AC-8.9 | ⛔ not passed | not tested |

## Round 3: re-check of SEC-22 and SEC-23 (2026-12-12)
**Author:** security-tester · **Build:** `c002f7f` (code of `0bf7b5b`), plus my test files · **Scope:** SEC-22 and SEC-23 only, and the four "Deviations" of `03-dev-notes.md` section 13. Slice B is not judged. **DC-1 to DC-6 and AC-8.9 are not passed.**

### R3.0 Verdict of round 3: PASS WITH RISKS
- **No Critical, no High.** **SEC-22 is closed:** all 19 cases fail the build, and so do all 21 of my 22 round-2 examples that are not reflection (reflection stays a declared limit). **SEC-23 is closed:** at most 20 rows per session and hour, no renewal refused or session ended because of the cap, the first reuse is always a row, and a theft cannot hide (R3.3).
- **Deviations 1 to 4 of the developer: all confirmed** (R3.4). Deviation 1 is proven on our Hibernate 7.4.15: an unknown function name such as `set_config(...)` goes straight to PostgreSQL. **But the fixed list refuses 10 of the 45 ordinary slice-B queries I wrote** (`year`, `month`, `day`, `left`, `position`, `truncate`, `greatest`, `array_contains`, `array_length`, `id`): extend the list before slice B (R3.4).
- **New SEC-24 (Medium):** 17 variants of the SEC-22 cases still pass every rule, plus query texts kept outside Java classes (`META-INF/orm.xml`, `META-INF/jpa-named-queries.properties`), which no rule reads. Seven of them are **ordinary code** (composed `@Query` with `@AliasFor`, a subclass of `AbstractController`, `@RepositoryDefinition`, a `Specification` with `cb.function` or a subquery over `Person`, the two resource files). The rest are tricks nobody writes by accident. **New SEC-25 (Low):** the cap is per session, and one person may hold many sessions.
- **My plain view on more rounds:** the text rules read texts with regular expressions; they cannot be made complete without parsing HQL, and every round so far found more. **One more short fix of the ordinary group is worth it** (about half a day, R3.5), because row-level security (F-024) will **not** cover `Person` and `Society`, and the function rule is what stops a query from switching the RLS society with `set_config`. **After that I recommend no further build-rule hunting rounds:** list the rest as "Limits" in ADR-007 and rely on review and F-024. Further rounds would give little extra safety compared with F-024.
- Database `hsp` untouched (still V1). My database `hsp_f002_sec3` was dropped. No product code changed.

**How to read the results.** **Ran** = I ran it myself (local jar of `c002f7f` on my own database, Mailpit for the codes, or a Testcontainers test against Hibernate 7.4.15 and the Spring Data JPA of this build). **Test** = an automated test, which I ran. **Read** = only read in the code.

### R3.1 SEC-22: my 22 round-2 examples against the new rules
Every rule of `GuardRails` and `ArchitectureRulesTest` run on each example alone, in a temporary copy of the backend outside the repository.

| Round 2 example | Result | Caught by |
|---|---|---|
| G01 two Hibernate `@NamedNativeQuery` (container) | ✅ fails the build | direct-SQL rule: `@NamedNativeQueries` and both `@NamedNativeQuery` |
| G02 `@JoinFormula` in `@JoinColumnOrFormula` | ✅ | direct-SQL rule (both) |
| G03 `@SQLDeleteAll`, G04 `@View`, G05 `@Filter`/`@FilterDef`, G06 `@SQLOrder`, G07 `@Procedure`, G08 `@NamedStoredProcedureQuery` | ✅ (6 of 6) | direct-SQL rule |
| G09 composed `@Query(nativeQuery = true)`, declared in another type | ✅ | direct-SQL rule ("has a native query") |
| Control of round 2: composed `@NativeQuery` | ✅ | direct-SQL rule |
| G11 `QueryRewriter` | ✅ | `QUERY_TEXTS_ARE_PLAIN_ENTITY_QUERIES` (rewriter class and `queryRewriter` attribute) |
| G12 query over `AuditedEntity` | ✅ | same rule ("not one entity") |
| G13 `function('set_config', …)` | ✅ | same rule |
| G14 second Person repository, swapped type arguments | ✅ | platform-repository rule |
| G15 servlet, G16 old `Controller`, G17 `HttpRequestHandler` | ✅ (3 of 3) | `NO_OTHER_ENDPOINT_TYPES` |
| G21 `@NamedQuery` on a class, G28 comma without space, G31 `insert into Society` | ✅ (3 of 3) | Person/Society text rule (G31 also by the function rule) |
| `delete Person p` | ✅ | Person/Society text rule and `noBulkDeleteQueries` |
| Reflection (`Class.forName` of `JdbcTemplate`) | not caught, **declared limit** (ADR-007) | — |

**Variants that are caught too (Ran, static):** hand-written Hibernate and JPA `@NamedNativeQueries` with the attributes in another order; a composed annotation of a composed native `@Query`; `@DialectOverride.Formula(override = @Formula(…))`; `@ColumnTransformers` container; **`@NamedNativeQuery`, Hibernate `@NamedQuery` and `@FilterDef` on a `package-info`** (ArchUnit sees the package class); hand-written Hibernate `@NamedQueries`; `FUNCTION(` in capitals; `SET_CONFIG` + newline + tab + `(`; `Person` after a comment, after `,` + comment, after a line break or tab, in a `countQuery`, in a text built from constants; `JOIN\tSociety`; `from Member m, AuditedEntity x`; `exists (select 1 from com.hsp.common.entity.BaseEntity b)`; `sql('…')` inside a `@NamedQueries` container; a second Person repository two levels deep through `JpaRepository`.

**SEC-22 is closed.** The new variants that pass are SEC-24 (R3.2).

### R3.2 New finding SEC-24: variants that still pass every rule
| ID | Variant | Passes the rules? | Reaches the database? | Kind |
|---|---|---|---|---|
| K01 | Composed `@Query` whose `nativeQuery` is set **where it is used**, through `@AliasFor` (the meta-annotation says `false`) | yes | **Ran:** Spring Data ran it as native SQL: `count(*) from person` gave **3 people of all societies** while the context was society A (1 person) | ordinary |
| K02 | Composed `@Query` whose text is given through `@AliasFor`: `@Jpql("select p.name from Person p")` | yes (the rules read the empty meta-annotation) | **Ran:** the names of all 3 people | ordinary |
| R1 | `META-INF/jpa-named-queries.properties`: `Member.fromProperties=select p.name from Person p` and a repository method `fromProperties()` without annotation | **no rule reads resources** | **Ran:** all 3 names | ordinary (standard Spring Data) |
| R2 | `META-INF/orm.xml` with `<named-native-query name="Member.fromOrmXml">select count(*) from person</named-native-query>` | no rule reads resources | **Ran:** 3 (Spring picks up `META-INF/orm.xml` by itself) | ordinary (standard JPA) |
| K03 | `@Generated(sql = "(select string_agg(mobile, ',') from person)")` | yes | Read (Hibernate puts the expression in the insert) | ordinary annotation, not on the list |
| K04 | `@HQLSelect(query = "select p from Person p …")` | yes (text not read) | Read | rare |
| K05 | `pg_catalog.set_config('hsp.society_id', :x, true)`: the rule skips a name after a dot | yes | **Ran:** value set in the database | trick |
| K06 | `` `set_config`(…) `` (HQL quoted name) | yes | **Ran** | trick |
| K07 | `set_config/**/(…)` (HQL skips comments) | yes | **Ran** | trick |
| K08 | `'#{'` … `'}'` as two string literals: the rule cuts everything between them as SpEL, Spring Data does not | yes | **Ran** through a real repository: `set_config` ran; a subquery over `Person` ran (the row came back only because all 3 people of all societies were counted) | trick |
| K09 | `"'"` (HQL accepts double-quoted strings): the rule sees a single-quoted literal up to the next `'` and skips the code between | yes | **Ran:** `set_config` ran and `Person` of all societies was counted | trick |
| K10 | A Hibernate `StatementInspector` that rewrites every SQL statement (needs one property line) | yes | Read | rare (SQL-level cousin of G11) |
| K11 | A `Specification` with `cb.function("set_config", …)` | yes | Read (JPA standard way to call a database function) | **ordinary** for list filters |
| K12 | `JpaSort.unsafe("set_config(…)")` | yes | Read | text built in code: candidate for "Limits" |
| K13 | Second Person repository by `@RepositoryDefinition(domainClass = Person.class)` (does not extend `Repository`) | yes | Read | ordinary, rare |
| K14 | Old-style controller through **`AbstractController`** (the usual way to write one) | yes (the rule looks only at direct use of the listed types) | **Ran:** bean `/api/v1/r3probe`: anonymous 401, a resident with role OWNER **200**, no permission rule | ordinary |
| K15 | Servlet through `HttpServletBean`; K16 `HttpRequestHandler` through `DefaultServletHttpRequestHandler` | yes | Read (same mechanism as K14) | ordinary |
| K17 | Inside `com.hsp.people`: a `Specification<Member>` with `query.subquery(…).from(Person.class)` | yes (the type rule allows `Person` in the people package; no text) | Read | **ordinary** in slice B |

**Not a gap (checked):** a backslash does not escape a quote in HQL (`'a\'` is the text `a\`), so `'\''` cannot hide code (Ran); HQL entity names are case-sensitive, `from person` is refused by Hibernate (Ran), so `from/**/person` is no gap; `delete AuditedEntity` needs `@Modifying` and is caught by `noBulkDeleteQueries`.

**Why Medium:** the same kind of gap as SEC-15 and SEC-22, with real proof against the database for the most important forms. Seven variants are ordinary code (K01, K02, R1, R2, K11, K14, K17); K17 and K11 are exactly what a generic list with filters in slice B may use. **Row-level security (F-024) does not cover `Person` and `Society`**, and after F-024 any of the function forms (K02, K05 to K09, K11) can switch the society of RLS inside a transaction, so F-024 does not make these harmless. Nothing in production uses any of these forms today (Read: no `@Query`, no resources, no `Specification`).

**Recommended fix (one short task, about half a day, R3.5).**
1. **Ordinary group (fix):** read `@Query` the way Spring Data does (for each method, `AnnotatedElementUtils.findMergedAnnotation(method, Query.class)` on the loaded class, then apply the native and text checks to the merged values; K01, K02); add `org.hibernate.annotations.Generated` (when `sql` is set) and `HQLSelect` to the lists (K03, K04); a repository is also any interface with `@RepositoryDefinition` (K13); endpoint types by `isAssignableTo` instead of the exact name (K14 to K16); refuse calls to `CriteriaBuilder.function` and `HibernateCriteriaBuilder.sql` (K11); refuse `from(…)` on a criteria query or subquery outside a list (K17), or name K17 as a limit for review; **a resource check:** no `META-INF/orm.xml`, `*.orm.xml`, `*.hbm.xml`, `META-INF/jpa-named-queries.properties`, and no `spring.jpa.mapping-resources`, `hibernate.session_factory.statement_inspector`, `namedQueriesLocation` in any `application*.yml` (R1, R2, K10).
2. **Trick group (cheap normalisation, or "Limits"):** before the text checks remove `/* … */` comments and back-ticks, treat double-quoted strings as literals, cut string literals **before** SpEL and SpEL only after `:#{` or `?#{`, and refuse any dotted name in front of a bracket other than `new X(` (K05 to K09). `JpaSort.unsafe` (K12) to "Limits".
3. Move each case from `GuardRailRound3KnownGapsTest` to `com.hsp.badexamples` with a failing-rule test, as before.

**When:** before slice B writes its first query or endpoint (it can be the first task of slice B on the same branch). In my view this does **not** need another security round: the bad examples prove each case, and the Manager can check them.

### R3.3 SEC-23: the cap (Ran against the local jar, and Test)
Set-up: jar of `c002f7f`, `local` profile, own database `hsp_f002_sec3` (V1 to V8), one society, three invented people, codes from Mailpit.

| Check | Result |
|---|---|
| **One mobile session, 10 uses per token, then the newest token, 30 rounds = 300 renewals** | **300 × 200**, in 4.7 s. Rows after the first reuse (use 2 of token 1): **1**. Reuse rows at the end: **20**, one with `"capped": true`. `/me` 200. Session row: `reuse_audit_count = 20`, not ended. The newest token still renews (200) and writes nothing more |
| **Web, 9 tabs present the same cookie at the same moment, 25 rounds = 225 renewals** | **225 × 200**; 8 rows after round 1 (the 8 reuses of that round), **20** at the end, 1 `capped`; `/me` 200 |
| **20 tabs at once on one cookie** | 10 × 200 and 10 × `429 RATE_LIMITED` (the existing limit of 10 uses per token, SEC-16, not the cap; it was so before the cap); rows stay 20; the newest cookie renews (200), `/me` 200; session not ended |
| **The hour** | Moved the session's window start back by 61 minutes in the database: the next two renewals 200, rows 20 → 21, `reuse_audit_count` back to 1. Test `SecurityRound2IT…EveryRenewalWorks` (developer) does the same with the test clock |
| **Can the cap hide a theft?** | With the cap of the hour used up: owner renews with token T (200); a "thief" uses T inside 30 s: **200, and no row** (rows stay at 40). 31 s later the thief uses T again: **401, `SESSION_REUSED` row written, session ended (`REUSED`)**, owner's and thief's chains both 401. Test: `SecurityRound3IT.aLateReuseStillEndsTheSessionAndIsRecordedWhenTheCapIsUsedUp` |
| **First reuse always recorded?** | Yes for each session and hour: row 1 of an hour is always written, and only the 21st and later reuses of the same session in the same hour are dropped. A thief's reuse can go unrecorded only when that session already wrote 20 reuse rows in the same hour, and then the 20 rows and the `capped` row of that hour are the trace. A theft used after the window is always recorded (`SESSION_REUSED` has no cap) |
| Migration V8 | Only adds two columns to `login_session` (`ALTER TABLE … ADD COLUMN`); V1 to V7 unchanged since round 2 (`git diff`), V1 unchanged against `housing_society_1`; V1 to V8 applied cleanly on my new database. `claimReuseAuditRow` is one `update … returning` under the session lock (Read) |
| Logs | 0 mobile numbers in the backend log of my runs |

**SEC-23 is closed.**

**New SEC-25 (Low): the cap is per session, and one person may hold many sessions.** Ran: a second session of the same person wrote 20 more rows at once (20 → 40). There is no limit on live sessions per person: with 10 codes a day and sessions that live up to 90 days, a person could in theory keep about 900 sessions and write about 18,000 rows an hour (about 100 MB a day at 230 bytes a row). That needs weeks of logins, every row carries the person's id, and it is about 5 times less than **one** session could write before the fix. **Fix (not blocking, with B-004 or F-010):** a second cap per person (for example 60 rows an hour over all sessions), or a limit of live sessions per person (for example 20, the oldest ends).

### R3.4 The developer's "Deviations" (03-dev-notes.md section 13)
| # | Deviation | My verdict | Evidence |
|---|---|---|---|
| 1 | Every name before a bracket that is not on a fixed list is refused, not only `function(` and `sql(` | **Confirmed, with one change before slice B** | **Ran on Hibernate 7.4.15:** `select set_config('hsp.probe', 'plain', true)` and the same in a `where` set the value in PostgreSQL; `sql('…')` and `column(m.society_id …)` are real Hibernate 7 functions that reach the database too. So refusing only `function(` and `sql(` would leave `set_config(` open; an allow-list is the right direction. **Cost for slice B:** of 45 ordinary queries for people lists (all valid HQL, Ran), 35 pass and **10 are refused**: `year(`, `month(`, `day(`, `left(`, `position(`, `truncate(`, `greatest(`, `array_contains(`, `array_length(`, `id(`. `array_contains` is what a filter by role on `roles` needs. **Change:** add Hibernate's standard functions to `QUERY_WORDS_BEFORE_BRACKET` now (at least `year month day hour minute second week quarter epoch left right position truncate trunc greatest least array_contains array_length array_position id fk local_date local_datetime instant format collate`), each a plain Hibernate function, so slice B is not stopped on its first query. Keep `function`, `sql`, `column`, `native` and unknown names out. Test: `HibernateQueryFactsIT` keeps the Hibernate facts |
| 2 | `Person` or `Society` as a capitalised word anywhere in a query text is refused | **Confirmed** | HQL entity names are case-sensitive (Ran: `from person` refused by Hibernate), so the capitalised word covers what Hibernate accepts; text in quotes is not counted (Ran: `m.flatLabel = 'from Person'` passes). Only a fully written package such as `from com.hsp.society.entity.X` is refused by mistake, which is rare and costs one look |
| 3 | G11 and G12 fixed by rules, not listed as limits | **Confirmed** | G12 is real on Hibernate 7 (Ran: `from com.hsp.common.entity.AuditedEntity` and `from java.lang.Object` return one count per entity, including people and societies of all societies), so a rule is right. G11's rule holds; its SQL-level cousin, a `StatementInspector`, is K10 of SEC-24 |
| 4 | The audit cap is a fixed rule, not a setting | **Confirmed** | Nothing to misconfigure; SEC-18's strict-mode check is not needed for it |

### R3.5 Advice to the Manager: how much more build-rule work?
- **What the build rules are good for:** finding ordinary mistakes early, and making every exception visible in review. They read compiled annotations and texts with regular expressions; they do not understand HQL. Each round so far found more ways around them (18, then 19, now 17 plus resources).
- **What F-024 (RLS) covers:** a forgotten society filter in any SQL on a society table, including every trick of SEC-24, **as long as nothing switches `hsp.society_id`**. It does not cover `Person` and `Society` (platform level), and it does not stop a statement that calls `set_config` itself.
- **So:** do the one short fix of R3.2 (ordinary group plus the cheap normalisation and the longer function list, about half a day), then **stop the hunting rounds**: name the rest (reflection, run-time text, `JpaSort.unsafe`, `StatementInspector` if not refused by the resource check) as "Limits", and add two review points to the slice B design: (a) every query that touches `Person` or `Society` is read by a second person, (b) no database function call outside the list. For F-024 I recommend that the architect decides how a statement that changes `hsp.society_id` is prevented or detected (for example the policy reads a value that only a `SECURITY DEFINER` function can set, or the app checks the value at the end of each transaction).

### R3.6 Security tests added in round 3 (no developer test changed)
- `backend/src/test/java/com/hsp/GuardRailRound3KnownGapsTest.java` with `knowngaps/Round3Examples.java` and `people/knowngaps/Round3PeopleExamples.java`: 17 `knownGap_` cases K01 to K17 of SEC-24. None is ever created (no `@Entity`, no `@Component`, `@NoRepositoryBean`, the interfaces do not extend `Repository`). When a rule catches one, the test fails for it: move it to `com.hsp.badexamples`.
- `backend/src/test/java/com/hsp/HibernateQueryFactsIT.java`: unknown function names, `pg_catalog.`, back-ticks, comments, `sql(`, double-quoted strings reach PostgreSQL; `from person` is refused; a backslash is no escape; a query over `AuditedEntity` reads every entity. Protects deviation 1 against a Hibernate update.
- `backend/src/test/java/com/hsp/auth/SecurityRound3IT.java`: SEC-23, a late reuse still ends the session and writes `SESSION_REUSED` when the cap is used up.
- Not in the repository (they would change every test): the Spring Data proofs K01, K02, K08 with a real repository, `META-INF/orm.xml` and `jpa-named-queries.properties`, and the `AbstractController` endpoint. They ran in a temporary copy of the backend outside the repository, which was deleted; R3.2 lists what they showed.

### R3.7 Runs
| Run | Result |
|---|---|
| Static probe: 22 round-2 examples + 38 new variants + 45 slice-B queries, each against every rule (temporary copy) | 21/21 non-reflection round-2 examples caught; 17 new variants + 2 resource forms pass (SEC-24); 10 slice-B queries refused (R3.4) |
| Runtime probes (temporary copy, Testcontainers, Hibernate 7.4.15) | as in R3.2 and R3.4 |
| SEC-23 against the jar of `c002f7f` (own database `hsp_f002_sec3`, dropped) | as in R3.3; about 660 renewals and logins, no 500 |
| Backend `./mvnw.cmd -B verify` with my tests | BUILD SUCCESS: 175 unit tests (158 + my 17 known-gap cases) and 225 integration tests (221 + my 4), 0 failures, 0 skipped |
| CI on my commit `ec82922` | Run `48928791207`: success, backend and frontend (the next commit adds only this run id) |

### R3.8 Not tested
Slice B (does not exist yet); `@Generated(sql)`, `@HQLSelect`, `StatementInspector`, `cb.function` and `JpaSort.unsafe` against the database (Read only; the mechanism of each is standard Hibernate or Spring Data); a real phone (DC-1 to DC-6); AC-8.9.

### R3.9 Self-verification
| Instruction | Status | Evidence |
|---|---|---|
| (a) 22 round-2 examples against the new rules, all except reflection fail | ✅ 21/21 fail, reflection is the declared limit | R3.1 |
| (a) new variants of each case (order of attributes, hand-written container, composed of composed, Hibernate `@NamedQuery`, upper/lower case, line breaks and tabs, function in capitals, `Person` after a comment, text from a constant, repository two levels deep, `JpaRepository`) | ✅ all tried; 17 + 2 pass → SEC-24 | R3.1, R3.2 |
| (b) ordinary queries not blocked in a way that stops slice B | ⚠️ `GoodQueries` passes, but 10 of 45 ordinary slice-B queries are refused; list extension recommended | R3.4 row 1 |
| (c) SEC-23: many renewals from one session and with many tabs; nobody refused or logged out by the cap; first reuse recorded; at most 20 rows an hour per session; the next hour again | ✅ | R3.3 |
| (c) the cap cannot hide a real theft; V8 does not edit earlier migrations | ✅ (with the precise limit stated) | R3.3 |
| (d) the deviations confirmed or rejected, Hibernate 7 checked | ✅ all four confirmed, 1 with a change | R3.4 |
| Rate the rest with F-024 in mind; say whether more rounds are worth it | ✅ | R3.0, R3.5 |
| DC-1 to DC-6, AC-8.9 | ⛔ not passed | not tested |


## Slice B "people" (2026-12-12)
**Author:** security-tester · **Build:** `1962a6d` (code of `a9d3aeb`), plus my test file `SecuritySliceBIT` · **Scope:** S24-1 and T-13 to T-19: `/people` (list, details, invite, edit, number, deactivate, reactivate, renew, cancel), `PUT /me`, the people queries, `forceIncrementVersion`, the `HspRepositoryImpl.delete` change. SEC-22 to SEC-25 stay as decided. **DC-1 to DC-6 and AC-8.9 are not passed.**

### B.0 Verdict, slice B: PASS WITH RISKS
- **No Critical, no High.** **1 Medium (SEC-26), 5 Low (SEC-27 to SEC-31).** Under ADR-008 none of them blocks the sign-off.
- **The core holds (Ran):** a second society never sees or changes anything of the first one: 7 actions × 3 people + a person id, both directions, all **404**, nothing changed; search by name, flat, full number and last digits finds nobody of the other society, also for a Committee member (O-B6 stays inside the own society). Residents get 403 on every people endpoint. The answer for a number of another society names nobody, for every state of that person. Sessions end at once on deactivation, number change and cancelled invite (access and renewal token 401); a role change works with the next request of the same token. No injection in search, filters, sort or names. No mass assignment (`status`, `societyId`, `id`, `version`, `inviteExpiresAt`, `email` in the body are ignored). Audit rows for every people write that BR-13 lists, with actor, society and request id, and only masked numbers.
- **SEC-26 (Medium), my recommendation: fix before the F-002 sign-off**, in the same few lines as BUG-4 (`PeopleQueryService.mobilePattern`): a Committee member gets the full number of any neighbour by guessing it through the search (the last four digits are shown, the search confirms a complete number, there is no limit): **Ran, found in 5 s** in a range of 1,500 guesses; the whole range for one person takes about 30 minutes. This defeats the design rule of section 0. If the product owner prefers to wait: Phase 1, before the first real user.
- **BUG-5 from the security side: Low, not a finding of its own.** The 400 comes from checks that use no data (field rules, UUID format, page size); with a well-formed request the answer is 403 before any lookup. So a person without the right learns the field rules and nothing else, and there is no "exists / does not exist" answer. Fix when convenient (backlog, Phase 1); it does not need to block.
- **S24-1:** every case of `Round3Examples`, `Round3PeopleExamples`, R1 and R2 is a failing bad example or named in ADR-007 "Limits" (B.5). Slice B's own new code opens no cross-society path (B.4).
- Database `hsp` untouched (Flyway V1). My database `hsp_f002_sec4` was created, used and dropped; I stopped only the server I started. No product code changed.

**How to read the results.** **Ran** = I ran it myself against the jar of `1962a6d` on my own database (`local` profile, Mailpit for the codes, two societies: "Green Meadows" with Admin, second Admin, Treasurer, Committee member, Tenant; "Blue Hills" with Admin and Owner; all invented). **Test** = an automated test, which I ran. **Read** = only read in the code.

### B.1 Checklist
| # | Item | Result | How |
|---|---|---|---|
| 1 | Access control, IDOR, society scope | ✅ with SEC-26 | Ran B.2; `@TenantId` on `Member` for every people query (Read B.4) |
| 2 | Authentication: sessions after deactivate, number change, cancel, role change | ✅ | Ran B.3 |
| 3 | Injection (JPQL, LIKE, sort, logs) | ✅ | Ran B.3 (search, `role`, `status`, `sort`, names with SQL, CR/LF, HTML) |
| 4 | Input validation, mass assignment | ✅ (observations O-S1, O-S2) | Ran B.3 |
| 5 | Sensitive data | ⚠️ SEC-26, SEC-28, SEC-30 | Ran |
| 6 | Payments | N/A | no money in F-002 |
| 7 | File uploads | N/A | no files in F-002 |
| 8 | Rate limiting and abuse | ⚠️ SEC-26, SEC-29, SEC-31 | Ran: invites and searches have no limit |
| 9 | Headers, CORS, token storage | ✅ unchanged | `Cache-Control: no-store` on `/people`; no new storage (web list state is not in the URL, no `dangerouslySetInnerHTML` in `web/src` or `mobile/src`) (Read) |
| 10 | Dependencies | ✅ no High/Critical | slice B adds no dependency (`git diff ec82922..HEAD`: only an `exports` entry in `packages/shared/package.json`); `pnpm audit`: 9 moderate, all in build/test tools (`minimatch`, `glob` under jest and expo), 0 high |
| 11 | Audit trail | ⚠️ SEC-27 | Ran B.3 |
| — | Secrets in the slice B diff | ✅ none | search of the diff `ec82922..HEAD` (190 files) |

### B.2 Access control and society isolation (Ran)
| Check | Result |
|---|---|
| Blue Admin on three Green members (Admin, Treasurer, Tenant): `GET`, `PUT`, `PUT …/mobile`, `deactivate`, `reactivate`, `invite/renew`, `invite/cancel` | **21 × 404**, same text as an unknown id; Green rows unchanged |
| Blue Admin with a Green **person** id (not a member id) | 404 |
| Blue Admin list and search (`Asha`, `QA`, `9000000101`, `0101`, `+919000000301`, `Green`) | only Blue people; 0 hits for each search |
| Green Committee member searches Blue numbers (full, last 4, last 3) | 0 hits (O-B6: the oracle stays inside the own society) |
| Invite or number change to a number of the other society (both directions) | 409 `MOBILE_NOT_AVAILABLE`, "This mobile number cannot be used here.", no name, no id; to a number of the own society: `MOBILE_IN_USE` with name and member id (as designed, admin only). **Test** `SecuritySliceBIT.theAnswerForANumberOfAnotherSocietyIsTheSameForEveryStateAndNamesNobody`: the same answer for an active, deactivated, invited, expired and admin person of the other society, on invite and on number change |
| Permission matrix | Tenant and Blue Owner 403 on list and details; Committee details: `mobile: null`, masked number; Treasurer: full number (as designed, AC-3.1). The tester's matrix (8 roles × 9 actions) was not repeated |
| Two admins of different societies invite the same number at the same moment (10 rounds) | always one 201 and one 409 `CONFLICT` (unique index; the society locks are different), never 500; one person per number, no half-made rows |
| Three requests of one admin for the same number at once (5 rounds) | always 201 + 2 × `MOBILE_IN_USE` (society lock) |
| **Number oracle of the Committee member (O-B6)** | **SEC-26** |

### B.3 Sessions, input, audit (Ran)
| Check | Result |
|---|---|
| Deactivate a logged-in Tenant | old access token 401 at once, renewal token 401; after reactivation the old token stays 401 (new login needed) |
| Number change of a logged-in Committee member | access 401, renewal 401; number changed back afterwards |
| Cancel the invite of an invited person who has logged in once | access 401, renewal 401 |
| Treasurer demoted to Owner, same token | list and details 403 on the next request |
| Search with `' or 1=1--`, `%`, `_`, `\`, `\%`, `a' \|\| (select mobile from person limit 1) \|\| '`, `${7*7}`, `#{7*7}`, right-to-left mark, full-width letters | 200 and 0 hits each: the text is a bound parameter, `%`, `_` and `\` are escaped |
| `role` / `status` with SQL or wrong case; `sort` = `person.mobile`, `id`, `mobile`, `person.name`, `name;drop table person`, `name,asc,x` | 400 each (allow-lists) |
| Names: `<img src=x onerror=alert(1)>`, `Robert"); DROP TABLE person;--`, `{{constructor…}}`, CR/LF, right-to-left override, zero-width spaces | stored as text, returned as JSON text; React and React Native render text only (no `dangerouslySetInnerHTML`). Names never reach the backend log (searched). See O-S2 |
| NUL character in name, flat label, `PUT /me` name, or search | 409 `CONFLICT` (PostgreSQL refuses `0x00`), no 500, nothing stored. See O-S1 |
| Mass assignment on invite (`status: ACTIVE`, other `societyId`, `id`, `version: 99`, `inviteExpiresAt: 2099`, `email`) | all ignored: row is INVITED, own society, version 0, 30 days, no email. Duplicate JSON keys: the last one wins (admin's own request, no effect on rights). 100,000 roles in the array: accepted as one role |
| `version` as text, as a number too large, negative | 400, 400, 409 |
| `PUT /me` with CR/LF in the email | 400 |
| Audit rows (every write above) | `INVITE`, `ROLES_CHANGED` (from, to), `PERSON_CHANGED` (`name` / `profile`), `INVITE_CANCELLED`, `DEACTIVATED`, `REACTIVATED`, `MOBILE_CHANGED` (masked old and new), each with actor (person id), society id and request id. **0 full numbers** in `audit_log.detail`. **Gap:** a change of the flat label (SEC-27) |
| Backend log of the whole run (577 lines) | no codes, no tokens, no searched numbers (the request log has no query string); **full numbers in 10 lines** of the race test (SEC-28) |

### B.4 Slice B's own queries and repository changes (Read, and Ran where stated)
| Item | Verdict |
|---|---|
| `MemberRepository.search` (`join m.person p`, `lower`, `coalesce`, `cast`, `array_contains`, LIKE with `escape '\\'`) | Bound parameters only; `Member` carries `@TenantId`, so the join cannot leave the society (Ran B.2). The patterns are built in `PeopleQueryService` and escaped |
| `countActiveWithRoleExcept`, `findByPerson_Id` | Derived from `Member`, filtered by the society |
| `PersonRepository.findByMobile` (platform level) | Used for `refuseNumberInUse` and the code path; the answer for another society is neutral (Ran, Test). This is the one-bit oracle accepted by E-4; its rate is SEC-29 |
| `PersonRepository.findAllById` for inviter names | ids come from `invited_by` of members of the own society; nothing a client sends |
| `SocietyRepository.findWithLockById` | Locks the caller's own society id from the session; no client input |
| Sort | Allow-list `name`, `flatLabel`, `invitedAt` mapped to entity paths in `PeopleQueryService.SORT_PATHS`; any other value 400 (Ran) |
| `HspRepository.forceIncrementVersion` | `EntityManager.lock(entity, PESSIMISTIC_FORCE_INCREMENT)` on an entity already loaded through the society filter; it cannot load or reach another row |
| `HspRepositoryImpl.delete` with `Hibernate.unproxy` | Marks the real object of an entity the caller already holds; it does not load by id, so no other society's row can be reached. Callers: `cancelInvite` (member and its person, both loaded through a member of the own society) |
| `Specification` / Criteria in production | none (Read; rule K17 would refuse one that names `Person`) |
| `AccessEnded` → `endAllSessions(personId)` | Runs inside the change's transaction, so the sessions end with the commit (Ran B.3) |

**Result: no cross-society path in slice B's new code.**

### B.5 S24-1: every case of round 3 is a failing bad example or a named limit (Read, and Test in the full run)
| Case of round 3 | Now | Where |
|---|---|---|
| K01, K02 (`@AliasFor` native flag, text) | failing bad example | `BadAliasForNative`, `BadAliasForText`; `sec24_k01`, `sec24_k02` |
| K03 `@Generated(sql)`, K04 `@HQLSelect` | failing bad example | `BadGeneratedSql`, `BadHqlSelect`; `sec24_k03`, `sec24_k04` |
| K05 to K09 (qualified name, back-ticks, comment, `'#{'`, `"'"`) | failing bad examples (9 queries) | `BadQueryTricks`; `sec24_k05_toK09…`, `sec24_normalise…` |
| K10 `StatementInspector` | failing bad example (by type) + resource check (setting); the Java-code variant is Limit 3 | `BadStatementInspector`; `ResourceRulesTest` |
| K11 `cb.function` | failing bad example | `BadCriteriaFunction`; `sec24_k11` |
| K12 `JpaSort.unsafe` | **named limit** (ADR-007 Limits 1), `knownGap_` kept | `GuardRailRound3KnownGapsTest` (1 case) |
| K13 `@RepositoryDefinition` (was in `Round3PeopleExamples`) | failing bad example | `people/badexamples/BadRepositoryDefinition`; `sec24_k13` |
| K14 to K16 (`AbstractController`, `HttpServletBean`, `DefaultServletHttpRequestHandler`) | failing bad examples | `BadAbstractController`, `BadServletBean`, `BadRequestHandlerSubclass`; `sec24_k14_toK16` |
| K17 `Specification` with `from(Person.class)` (was in `Round3PeopleExamples`) | failing bad example; the variant without the class name is Limit 4 | `people/badexamples/BadSpecificationOverPerson`; `sec24_k17` |
| R1 `META-INF/jpa-named-queries.properties`, R2 `META-INF/orm.xml` | failing resource check, each with its own failing example in a temporary folder | `ResourceRulesTest.aForbiddenFileIsFound` (5 files), `aForbiddenSettingIsFound` (4 settings) |

`knowngaps/Round3Examples` holds only K12; `people/knowngaps` no longer exists. **S24-1 is complete as decided (option A).** No new variants were hunted.

### B.6 Findings
| ID | Severity | Title | Proof | Fix | When |
|---|---|---|---|---|---|
| **SEC-26** | **Medium** | A Committee member can learn any neighbour's full mobile number by guessing through the search | Design section 0 lets a caller without `PEOPLE_VIEW_MOBILE` search by "the complete number or its last 4 digits". The list shows the last 4 digits to him, so only the first 6 digits are unknown (first digit 6 to 9: at most 400,000 guesses). The search confirms a right guess and has no limit. **Ran:** Committee member, 8 parallel requests, **219 guesses a second**, the Tenant's full number found in **4.9 s** in a window of 1,500 guesses; a full range takes about 30 minutes per person, a whole society of 500 people a few days, from one ordinary session. Searches are not audited and the request log has no query string, so only the number of requests shows it. **Test:** `SecuritySliceBIT.knownGap_aCommitteeMemberConfirmsAGuessedFullNumberAndSoLearnsIt` | (a, recommended) Without `PEOPLE_VIEW_MOBILE`, search the number **only by its last 4 digits or fewer** (drop the complete-number match in `PeopleQueryService.mobilePattern`); needs one line in design section 0 (Manager or architect note). (b) Or keep it and limit number searches per person (for example 30 an hour), which makes a full range take years. Turn the `knownGap_` test round | **Before the F-002 sign-off, together with BUG-4** (same method, under an hour). If deferred: Phase 1, before the first real user |
| **SEC-27** | Low | A change of the flat label is not recorded | `PUT /people/{id}` with only a new `flatLabel`: 200, no audit row (Ran: rows of the person before and after equal). With a role change in the same request the row says `ROLES_CHANGED` and nothing about the flat. Where a person lives will matter for bills (F-004). **Test:** `knownGap_aChangeOfTheFlatLabelAloneWritesNoAuditRow` | `PeopleCommandService.update`: when the flat label changes, record `PERSON_CHANGED` with `field: flatLabel`, `from`, `to` (flat labels are not secret) | Same fix round if there is one; else F-003 (flats replace the free label) |
| **SEC-28** | Low | Full mobile numbers in the backend log and the database log when two invites race | Two admins of two societies invite the same number at once: the loser gets 409 `CONFLICT` (correct), but Hibernate logs `WARN … Detail: Key (mobile)=(+91…) already exists.` with the **full number** (10 lines in my run), and PostgreSQL logs the same `DETAIL` with the statement. AC-8.4 says no full number in logs. The tester's log search found none because the race was not part of his run | Translate the violation of `ux_person_mobile` into the normal `MOBILE_NOT_AVAILABLE` / `MOBILE_IN_USE` answer, and set `logging.level.org.hibernate.orm.jdbc.error` (or `SqlExceptionHelper`) to `ERROR` so the `DETAIL` line is not written; on the server set PostgreSQL `log_error_verbosity = terse` | Application part: same fix round, else B-004. Database setting: B-004 (first deployment) |
| **SEC-29** | Low | Invites: a platform-wide "is this number in HSP?" answer, no limit, and numbers can be held | An admin gets `MOBILE_NOT_AVAILABLE` for a number of any other society and 201 for a free one (E-4 accepts the one bit, Ran). **No limit:** 200 invites by one admin in 9.6 s, all 201 (Ran). Each invited number can then be sent login codes by anybody (10 a day, F-025 cost). An invite never frees its number by itself (`INVITE_EXPIRED` is calculated), so an admin of one society can hold numbers that another society needs, until the operator acts. Needs the Society Admin role, which only the operator creates today | A limit of invites and number changes per admin (for example 50 an hour), counted in `login_failure`-style rows; an invite that expired more than N days ago frees its number (or the operator gets a list); review with F-025's SMS budget | Phase 1 with F-025 (before the first real SMS); the "hold" part when a second real society joins (Q4) |
| **SEC-30** | Low | Entity ids show the server's internal address and the order of creation (O-B10) | `@UuidGenerator(style = TIME)` in `AuditedEntity` gives version-1 ids: `c0a800a6-a269-…` = **192.168.0.166**, the LAN address of this PC, in every id the API returns; the last part counts up (person …0016, member …0017). Guessing ids opens nothing (every lookup is filtered by society, B.2), but the address and the creation rate are visible to every client. Session, code and audit ids are random (`UUID.randomUUID`, Read). **Test:** `knownGap_entityIdsAreTimeBasedAndShareTheServerPart` | `UuidGenerator.Style.RANDOM` (or `VERSION_7` for index order) in `AuditedEntity`; only new rows change, no migration | Before the first deployment (B-004); a one-line change, can go with the fix round |
| **SEC-31** | Low | No limit on the size of a request body | Anonymous `POST /auth/otp` with a 50 MB body: read and parsed (429/202 after 0.8 s); a logged-in Tenant's 50 MB `POST /people`: 400 after 1.3 s (BUG-5 order). 40 anonymous 90 MB requests at once (3.6 GB): all answered in 18 s, the server (2 GB heap) survived, health 200 (Ran). Bodies above Jackson's string limit get 400 and a closed connection. A larger burst or a smaller server may run out of memory | A body limit of about 64 KB for JSON in the proxy (B-004) and in the app (a filter that refuses `Content-Length` above the limit with 413, plus `StreamReadConstraints.maxStringLength`) | B-004 (first deployment) |

**Not findings (checked):** BUG-5 (Low, see B.0); `MOBILE_IN_USE` names a person of the own society to its admin (AC-5.4, by design); the Committee member's full-number answer for the own society (O-B6) is accepted by design, and its misuse is SEC-26; `LAST_ADMIN` unreachable through the API (tester's result, I agree: the acting admin is re-checked under the society lock, so at least he remains); invite texts carry no code or token and the invite creates no link with a secret (Read, `buildInviteText`).

### B.7 Observations (no finding)
- **O-S1** A NUL character in a name, flat label or search with other text gives 409 `CONFLICT` ("conflicts with the current state") instead of 400 on the field. Nothing is stored. A field rule that refuses control characters fixes it together with O-S2.
- **O-S2** Names and flat labels accept control and format characters (CR/LF, right-to-left override, zero-width space). Harmless in today's screens (text only) and logs (names are not logged), but **F-003** (bulk import and export: a name starting with `=`, `+`, `-` or `@` becomes a formula in a spreadsheet) and **F-010** (texts in SMS, e-mail, WhatsApp) should refuse or neutralise them. Proposed rule for `name` and `flatLabel`: no characters of the Unicode groups Cc and Cf.
- **O-S3** The request log records `path` without the query string, so a burst of searches (SEC-26) shows only as many `GET /api/v1/people` lines.
- **O-S4 (test, not security)** `PeopleTesterIT.withoutTheRightToSeeNumbersOnlyTheWholeNumberOrItsLastFourDigitsFindAPerson` fails at random: it expects the search "9" (first digit) to miss the person, but for a Committee member a search of 4 digits or fewer matches the **end** of the number, and `TestLogin.randomMobile()` ends in 9 about 1 time in 10. It failed in my first full run (number `…5589`) and passed in the second. Fix in the test (leave out one-digit pieces that the number ends with), by the tester or in the fix round.

### B.8 Security tests added (no developer or tester test changed)
`backend/src/test/java/com/hsp/people/SecuritySliceBIT.java` (5 tests):
- `knownGap_aCommitteeMemberConfirmsAGuessedFullNumberAndSoLearnsIt` (SEC-26), `knownGap_aChangeOfTheFlatLabelAloneWritesNoAuditRow` (SEC-27), `knownGap_entityIdsAreTimeBasedAndShareTheServerPart` (SEC-30): pass while the gap is open, turn red when it is fixed; then turn them round and drop the prefix.
- `theAnswerForANumberOfAnotherSocietyIsTheSameForEveryStateAndNamesNobody` and `aCommitteeMemberNeverFindsAPersonOfAnotherSocietyByTheFullNumberOrTheLastDigits`: protect E-4 and O-B6.
- The attack scripts (Node, bearer tokens through the MOBILE login, codes from Mailpit) stayed in my scratch folder outside the repository. No code, token or full number of a test person is in this report beyond the invented test numbers.

### B.9 Runs
| Run | Result |
|---|---|
| Live probes against the jar of `1962a6d` on `hsp_f002_sec4` | about 1,500 requests (B.2, B.3, SEC-26, SEC-29, SEC-31), no 500 |
| `SecuritySliceBIT` alone | 5 of 5 pass |
| Backend `./mvnw.cmd -B verify` with my test, run 1 | 190 unit tests pass; 273 integration tests, **1 failure** in the tester's `PeopleTesterIT` (random, O-S4), 2 skipped (BUG-4, BUG-5); my 5 pass |
| Backend `./mvnw.cmd -B verify`, run 2 | **BUILD SUCCESS**: 190 unit tests and 273 integration tests (268 + my 5), 0 failures, 2 skipped (the tester's switched-off BUG-4 and BUG-5 tests) |
| CI on my commit `4142b3c` | Run `48952421282`: success, backend and frontend (the next commit adds only this run id) |

### B.10 Not tested
A real phone (DC-1 to DC-6), AC-8.9; the web screens in a browser (the tester's 50 Playwright tests cover them; I read the code for HTML sinks only); the full role × action matrix again (tester, 0 wrong cells); timing differences between known and unknown numbers; OWASP ZAP; a non-private source address behind a proxy (B-004).

### B.11 Self-verification
| Instruction | Status | Evidence |
|---|---|---|
| Start conditions: test report "Slice B" without Critical or Major; plan status "Testing done, slice B"; CI green on the last commit | ✅ | `04-test-report.md` B.0; `PROJECT_PLAN.md` row F-002; run `48950667267` on `1962a6d` |
| People endpoints and `PUT /me`, permission matrix, masked numbers | ✅ | B.2, B.3 |
| Society isolation with a second society: ids, search, `MOBILE_IN_USE` vs `MOBILE_NOT_AVAILABLE` | ✅ | B.2; test |
| Society lock and versions | ✅ | B.2 (races), B.3 (versions); the tester's 5 + 3 rounds of mutual deactivate and demote not repeated |
| Last-admin and own-access rules | ✅ | B.6 "Not findings"; tester's TC-6.5 |
| Sessions end on deactivation, number change, cancel; role change | ✅ | B.3 |
| Injection in search and names | ✅ | B.3 |
| S24-1: each case of `Round3Examples`, `Round3PeopleExamples`, R1, R2 a failing bad example or a named limit; slice B's own code opens no cross-society path | ✅ | B.5, B.4 |
| Audit rows for every people write | ⚠️ SEC-27 | B.3 |
| O-B6, O-B10 | ✅ | SEC-26 (O-B6 misuse), SEC-30 (O-B10) |
| Invite texts and tokens not in logs or URLs; rate of invites | ✅ / ⚠️ SEC-29 | B.6 |
| Severity of BUG-5 | ✅ Low | B.0 |
| Per finding: before the sign-off or later, and where | ✅ | B.6 column "When" |
| New ids from SEC-26; SEC-22 to SEC-25 unchanged | ✅ | B.6 |
| DC-1 to DC-6, AC-8.9 | ⛔ not passed | not tested |

## ▶ START NEXT AGENT
| | |
|---|---|
| **Next agent** | `manager` (slice B review; decide whether a short fix round for SEC-26 with BUG-4, and the small ones, comes before the sign-off), then `developer` if a fix round is decided |
| **Feature** | F-002 Authentication & roles, folder `docs/features/F-002-authentication-roles/` |
| **Branch** | `feature/F-002-authentication-roles` (base `housing_society_1`) |
| **Ready to start?** | ✅ Yes: `05-security-report.md` has the section "Slice B" (PASS WITH RISKS, no Critical or High; SEC-26 Medium, SEC-27 to SEC-31 Low), my test `SecuritySliceBIT` is committed and pushed, plan status "Security done, slice B", CI green on `4142b3c` (run `48952421282`) |
| **Command** | `/next-step F-002` |
| **Waiting on you** | One decision for you and the Manager: (A, my recommendation) a short fix round before the sign-off: SEC-26 together with BUG-4 (same method; needs one line in design section 0: without the right to see numbers, search only by the last 4 digits), plus SEC-27, the application part of SEC-28 and SEC-30 (each a few lines), BUG-5 to BUG-7 as you decide; or (B) sign off and plan SEC-26 for Phase 1 before the first real user. SEC-29 (F-025), SEC-31 and the database part of SEC-28 (B-004) wait in any case. Still open, not blocking: DC-1 to DC-6, AC-8.9, iPhone check (Q7), Hindi and Marathi texts (Q9), E-10 (F-025) |

**Copy-paste prompt:**
> Use the **manager** agent for **F-002 Authentication & roles, review of slice B "people" after the security stage** (`docs/features/F-002-authentication-roles/`).
> 1. Read first: `CLAUDE.md` → `05-security-report.md` section "Slice B" (B.0 verdict, B.6 findings with "When", B.5 S24-1) → `04-test-report.md` section "Slice B" (BUG-4 to BUG-7) → `03-dev-notes.md` section 15 → `docs/decisions/ADR-008-phase-delivery-and-blocking-rule.md` → the latest note in `HANDOFF.md` (security-tester → manager, 2026-12-12).
> 2. Work on branch `feature/F-002-authentication-roles` (`git switch feature/F-002-authentication-roles`, working tree must be clean). Never commit to `housing_society_1`.
> 3. Check before starting: `05-security-report.md` has the section "Slice B" with no Critical or High; plan status of F-002 starts with "Security done, slice B"; CI is green on the last commit. If any is false, stop and report BLOCKED.
> 4. Your task: review slice B and decide, with the product owner, whether a short fix round comes before the F-002 sign-off: SEC-26 (Medium, recommended before the sign-off together with BUG-4, needs a note on design section 0), SEC-27, SEC-28 (application part), SEC-30, and BUG-4 to BUG-7; place everything not fixed now in `PROJECT_PLAN.md` with a phase (SEC-29 with F-025; SEC-31 and the database part of SEC-28 in B-004; O-S2 as a note for the F-003 and F-010 designs). Record the decision in `06-manager-review.md` and `PROJECT_PLAN.md`, then hand off (developer for the fix round, or the final sign-off steps).
> 5. Focus on: SEC-26 to SEC-31 and BUG-4 to BUG-7 only; SEC-22 to SEC-25 stay as decided; S24-1 is complete (B.5). Watch out: the tester's test `PeopleTesterIT.withoutTheRightToSeeNumbersOnlyTheWholeNumberOrItsLastFourDigitsFindAPerson` fails at random (about 1 run in 10: its search for "9" matches a random number that ends in 9); hand it to the tester or the developer of the fix round. Do not mark DC-1 to DC-6 or AC-8.9 as passed.
> 6. Finish with `plan-check`, `handoff` and your own ▶ START NEXT AGENT block (next: `developer` if a fix round is decided, else the sign-off steps).
