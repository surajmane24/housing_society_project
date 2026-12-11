# F-002 Authentication & roles, slice A "log in safely": Security report
**Author:** security-tester · **Date:** 2026-12-11 · **Build/commit:** `53a8978` plus two new test files (no product code changed) · **Round:** 1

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

## ▶ START NEXT AGENT
| | |
|---|---|
| **Next agent** | `manager` (check of slice A, not the sign-off of F-002) |
| **Feature** | F-002 Authentication & roles, folder `docs/features/F-002-authentication-roles/` |
| **Branch** | `feature/F-002-authentication-roles` (base `housing_society_1`) |
| **Ready to start?** | ✅ Yes: `05-security-report.md` is done (PASS WITH RISKS, no Critical or High), status Security done (slice A) |
| **Command** | `/next-step F-002` |
| **Waiting on you** | Nothing blocks the Manager. Before real users: the SMS work and the DLT registration (Q1), review of E-10. Q9 and Q13 stay open |

**Copy-paste prompt:**
> Use the **manager** agent for **F-002 Authentication & roles, slice A** (`docs/features/F-002-authentication-roles/`).
> 1. Read first: `CLAUDE.md` → `01-requirements.md` (sections 3, 4, 8) → `02-design.md` (sections 5.3, 7, 9) → `docs/decisions/ADR-006-login-sessions-and-tokens.md`, `ADR-007-data-access-guards.md` → `03-dev-notes.md` (section 7) → `04-test-report.md` (section 2) → `05-security-report.md` → the latest note in `HANDOFF.md` (security-tester → manager, 2026-12-11 22:20).
> 2. Work on branch `feature/F-002-authentication-roles` (`git switch feature/F-002-authentication-roles`). Never commit to `housing_society_1`.
> 3. Check before starting: `05-security-report.md` exists, the plan status is Security done (slice A), the working tree is clean, CI is green on the last commit. If any is false, stop and report BLOCKED.
> 4. Your task: decide on slice A and order one short fix round before slice B → deliver `06-manager-review.md` (slice A), the updated `docs/PROJECT_PLAN.md` and the handoff, committed and pushed on the feature branch. Do not mark F-002 Done.
> 5. Focus on: (a) ruling on BUG-2 (mobile opens the home screen after login, AC-2.3); (b) SEC-12 and SEC-13 change the API contract and BR-6: let the architect confirm the request id and the number for wrong codes per address, then the developer builds them; (c) fix round before slice B: SEC-12, SEC-13, SEC-15, BUG-1, and the small ones SEC-16 to SEC-20; (d) plan items: extend B-004 with SEC-14 (forwarded addresses), add the E-10 review and the sender points of section 5 to the SMS work, close B-003. Reuse: the `knownGap_` tests in `backend/src/test/java/com/hsp/auth/LoginSecurityIT.java`, which must be turned round by the fixes. Watch out: SEC-15 must be fixed before slice B, because slice B is the first code that lists people; after the fix round the tester and the security tester re-check only the fixed points; DC-1 to DC-6 and AC-8.9 are not passed.
> 6. Finish with `plan-check`, `handoff` and your own ▶ START NEXT AGENT block (next: architect for the short decision on SEC-12 and SEC-13, then developer for the fix round, then developer for slice B).
