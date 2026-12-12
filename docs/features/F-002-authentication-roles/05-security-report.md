# F-002 Authentication & roles, slice A "log in safely": Security report
**Author:** security-tester · **Date:** 2026-12-11 · **Build/commit:** `53a8978` plus two new test files (no product code changed) · **Round:** 1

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
| CI on my commit | See the latest note in `HANDOFF.md` (run id of my commit) |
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

## ▶ START NEXT AGENT
| | |
|---|---|
| **Next agent** | `developer` (fix SEC-22 before slice B; SEC-23 optional), then `security-tester` (re-check SEC-22 and SEC-23 only), then `developer` for slice B |
| **Feature** | F-002 Authentication & roles, folder `docs/features/F-002-authentication-roles/` |
| **Branch** | `feature/F-002-authentication-roles` (base `housing_society_1`) |
| **Ready to start?** | ✅ Yes: `05-security-report.md` has round 2 (PASS WITH RISKS, no Critical or High, SEC-22 Medium and SEC-23 Low open), the `knownGap_` tests are committed and pushed, CI green on my commit (run id in the latest `HANDOFF.md` note), plan status "Rework – developer (SEC-22 before slice B; slice A fix round re-checked)" |
| **Command** | `/next-step F-002` |
| **Waiting on you** | Nothing blocks the developer. If you or the Manager prefer to accept SEC-22 and start slice B, say so; my recommendation is to fix it first (same reason as SEC-15). Still open, not blocking: E-10 with real SMS (F-025), the iPhone check (Q7), AC-8.9, Q9 |

**Copy-paste prompt:**
> Use the **developer** agent for **F-002 Authentication & roles, slice A fix round, security findings SEC-22 (and SEC-23 if small)** (`docs/features/F-002-authentication-roles/`).
> 1. Read first: `CLAUDE.md` → `05-security-report.md` section "Round 2" (R2.2 SEC-22 and SEC-23, R2.4) → `docs/decisions/ADR-007-data-access-guards.md` (section "Amended") → `backend/src/test/java/com/hsp/GuardRails.java` → `backend/src/test/java/com/hsp/GuardRailKnownGapsTest.java`, `backend/src/test/java/com/hsp/knowngaps/Round2Examples.java`, `backend/src/test/java/com/hsp/people/knowngaps/Round2PeopleExamples.java`, `backend/src/test/java/com/hsp/auth/SecurityRound2IT.java` → the latest note in `HANDOFF.md` (security-tester → developer, 2026-12-12).
> 2. Work on branch `feature/F-002-authentication-roles` (`git switch feature/F-002-authentication-roles`, working tree must be clean). Never commit to `housing_society_1`. Never use the database `hsp`; use your own new database for any run.
> 3. Check before starting: `05-security-report.md` has the section "Round 2", the plan status of F-002 is "Rework – developer (SEC-22 before slice B; slice A fix round re-checked)", CI is green on the last commit. If any is false, stop and report BLOCKED.
> 4. Your task: extend `GuardRails` so that the 19 examples of SEC-22 fail the build, while all production classes still pass → for each caught example move it to `com.hsp.badexamples` (or `com.hsp.people.badexamples` for G14) with a test in `GuardRailBadExamplesTest` that expects the failure, and remove it from `GuardRailKnownGapsTest` (delete the known-gap files when the list is empty). Fix list in R2.2: nested, container and composed annotations (`@NamedNativeQueries`, `@JoinColumnOrFormula`, meta-annotated `@Query(nativeQuery = true)`), forbid `@SQLDeleteAll`, `@SQLOrder`, `@View`, `@Filter`, `@FilterDef`, `@Procedure`, `@NamedStoredProcedureQuery`; read `@NamedQuery` texts; Person/Society pattern also for `insert into` and a comma without a space; forbid `function(` and `sql(` in query texts and `queryRewriter` outside a list; find the domain type of a repository whatever the order of the generics; forbid `HttpServlet`, `@WebServlet`, the old `Controller` and `HttpRequestHandler` in production code. G11 (query rewriter) and G12 (implicit polymorphism) may instead be written into ADR-007 "Limits" if the architect agrees; say which you chose. SEC-23 (Low, optional in this round): cap the `SESSION_RENEWED_AGAIN` rows per token or per session, then turn `SecurityRound2IT.knownGap_oneSessionWritesAnAuditRowForNearlyEveryRenewal` round. Update ADR-007 "Amended" (lists), the registry, `03-dev-notes.md` (new section), commit `F-002: dev — SEC-22 ...`, push, CI green.
> 5. Focus on: SEC-22 only (and SEC-23 if you do it). Reuse: the structure of `GuardRails` and `GuardRailBadExamplesTest` (one bad example per case). Watch out: examples in test sources are seen by `ArchitectureRulesTest` (it includes test classes) and must never be created by Spring (no `@Entity`, no `@Component`, `@NoRepositoryBean`); a new rule must not catch production classes (run `GuardRailRulesTest`); run the whole backend `./mvnw.cmd -B verify` (Git Bash: `./mvnw` does not work). Do not mark DC-1 to DC-6 or AC-8.9 as passed. Slice B does not start in this task.
> 6. Finish with `plan-check`, `handoff` and your own ▶ START NEXT AGENT block (next: `security-tester`, re-check of SEC-22 and SEC-23 only).
